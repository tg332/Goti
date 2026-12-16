package com.example.musicable

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.ParcelUuid
import java.util.ArrayDeque
import java.util.UUID

// Mesmos UUIDs do firmware da ESP32-C3
val SERVICE_UUID: UUID = UUID.fromString("7a3b0001-5c2e-4d9a-9b1f-0e2d6c4a8f10")
val CHAR_UUID: UUID = UUID.fromString("7a3b0002-5c2e-4d9a-9b1f-0e2d6c4a8f10")
val CHAR_BARRAS_UUID: UUID = UUID.fromString("7a3b0003-5c2e-4d9a-9b1f-0e2d6c4a8f10")
val CHAR_IA_UUID: UUID = UUID.fromString("7a3b0004-5c2e-4d9a-9b1f-0e2d6c4a8f10")

@SuppressLint("MissingPermission")
class BleClient(private val ctx: Context) {

    @Volatile
    var status: String = "Parado"

    private val handler = Handler(Looper.getMainLooper())
    private val adapter: BluetoothAdapter? =
        (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter

    private var gatt: BluetoothGatt? = null
    private var caract: BluetoothGattCharacteristic? = null
    private var caractBarras: BluetoothGattCharacteristic? = null
    private var caractIa: BluetoothGattCharacteristic? = null
    private val filaIa = ArrayDeque<ByteArray>()
    private var ultimaEmocao: Int? = null
    private var inicioEscrita = 0L
    private var mtu = 23
    private var procurando = false
    private var pronto = false
    private var escrevendo = false
    private var ativo = false
    private var pendente: ByteArray? = null
    private var ultimoTexto: String? = null

    companion object {
        fun temPermissao(ctx: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= 31) {
                ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                    ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            } else {
                ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            }
        }
    }

    // ---------- Conexao ----------
    fun iniciar() {
        handler.post {
            ativo = true
            if (!temPermissao(ctx)) {
                status = "Falta permissao de Bluetooth"
                return@post
            }
            if (adapter == null || !adapter.isEnabled) {
                status = "Bluetooth desligado"
                handler.postDelayed({ if (ativo) iniciar() }, 3000)
                return@post
            }
            if (gatt != null || procurando) return@post
            procurar()
        }
    }

    fun parar() {
        handler.post {
            ativo = false
            pararBusca()
            gatt?.close()
            gatt = null
            pronto = false
            escrevendo = false
            status = "Parado"
        }
    }

    private fun procurar() {
        val scanner = adapter?.bluetoothLeScanner ?: return
        val filtros = listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE_UUID)).build())
        val config = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
        procurando = true
        status = "Procurando a ESP32..."
        scanner.startScan(filtros, config, scanCallback)
        // Se nao achar em 20 s, para e tenta de novo
        handler.postDelayed({
            if (procurando) {
                pararBusca()
                if (ativo) handler.postDelayed({ if (ativo) iniciar() }, 3000)
            }
        }, 20000)
    }

    private fun pararBusca() {
        if (procurando) {
            procurando = false
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handler.post {
                if (!procurando) return@post
                pararBusca()
                status = "Conectando..."
                gatt = result.device.connectGatt(ctx, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            handler.post {
                procurando = false
                status = "Falha na busca ($errorCode)"
                if (ativo) handler.postDelayed({ if (ativo) iniciar() }, 5000)
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, st: Int, novoEstado: Int) {
            handler.post {
                if (novoEstado == BluetoothProfile.STATE_CONNECTED && st == BluetoothGatt.GATT_SUCCESS) {
                    status = "Conectado, preparando..."
                    if (!g.requestMtu(185)) g.discoverServices()
                } else {
                    pronto = false
                    escrevendo = false
                    caract = null
                    caractBarras = null
                    caractIa = null
                    filaIa.clear()
                    g.close()
                    if (gatt === g) gatt = null
                    status = "Desconectado"
                    if (ativo) handler.postDelayed({ if (ativo) iniciar() }, 2000)
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, novoMtu: Int, st: Int) {
            handler.post {
                if (st == BluetoothGatt.GATT_SUCCESS) mtu = novoMtu
                g.discoverServices()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, st: Int) {
            handler.post {
                val c = g.getService(SERVICE_UUID)?.getCharacteristic(CHAR_UUID)
                if (c == null) {
                    status = "Servico da ESP32 nao encontrado"
                    g.disconnect()
                } else {
                    caract = c
                    caractBarras = g.getService(SERVICE_UUID)?.getCharacteristic(CHAR_BARRAS_UUID)
                    caractIa = g.getService(SERVICE_UUID)?.getCharacteristic(CHAR_IA_UUID)
                    pronto = true
                    status = "Conectado"
                    ultimoTexto?.let { pendente = montar(it) }
                    ultimaEmocao?.let { filaIa.add(("M" + it).toByteArray()) }
                    tentarEscrever()
                }
            }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, st: Int) {
            handler.post {
                escrevendo = false
                tentarEscrever()
            }
        }
    }

    // ---------- Envio ----------
    // Formato: "estado|posicaoMs|duracaoMs|titulo|artista"
    // Os numeros vao primeiro para nao serem cortados se o texto for grande
    fun enviar(tocando: Boolean, posicaoMs: Long, duracaoMs: Long, titulo: String, artista: String) {
        val limpar = { s: String -> s.replace('|', '/').replace('\n', ' ') }
        val texto = (if (tocando) "1" else "0") + "|" + posicaoMs + "|" + duracaoMs + "|" +
            limpar(titulo) + "|" + limpar(artista)
        handler.post {
            ultimoTexto = texto
            pendente = montar(texto)
            tentarEscrever()
        }
    }

    // Envia as 25 alturas das barras (sem resposta, descarta se o canal estiver ocupado)
    fun enviarBarras(dados: ByteArray) {
        handler.post {
            val g = gatt
            val c = caractBarras
            if (escrevendo && SystemClock.elapsedRealtime() - inicioEscrita > 1000) escrevendo = false
            if (!pronto || g == null || c == null || escrevendo || pendente != null || filaIa.isNotEmpty()) return@post
            escrevendo = true
            inicioEscrita = SystemClock.elapsedRealtime()
            val ok = if (Build.VERSION.SDK_INT >= 33) {
                g.writeCharacteristic(c, dados, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) ==
                    BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                run {
                    c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    c.value = dados
                    g.writeCharacteristic(c)
                }
            }
            if (!ok) escrevendo = false
        }
    }

    // ---------- IA ----------
    // Manda a emocao (0..9) que os olhos da ESP32 devem mostrar
    // codigo negativo = a ESP32 volta a trocar de emocao sozinha
    fun enviarEmocao(codigo: Int) {
        handler.post {
            ultimaEmocao = if (codigo >= 0) codigo else null
            if (!pronto || caractIa == null) return@post
            filaIa.add((if (codigo >= 0) "M" + codigo else "MX").toByteArray())
            tentarEscrever()
        }
    }

    // Avisa a ESP32 que a IA esta pensando
    fun avisarPensando() {
        handler.post {
            if (!pronto || caractIa == null) return@post
            filaIa.clear()
            filaIa.add("P".toByteArray())
            tentarEscrever()
        }
    }

    // Envia a resposta em pedacos que cabem no MTU: 'S' = inicio, 'A' = continuacao, 'E' = fim
    fun enviarResposta(texto: String) {
        handler.post {
            if (!pronto || caractIa == null) return@post
            filaIa.clear()
            val maximo = (mtu - 3 - 1).coerceAtLeast(19)
            val bytes = texto.toByteArray(Charsets.UTF_8)
            var inicio = 0
            var primeiro = true
            while (inicio < bytes.size) {
                var fim = minOf(inicio + maximo, bytes.size)
                if (fim < bytes.size) {
                    while (fim > inicio && (bytes[fim].toInt() and 0xC0) == 0x80) fim--
                }
                val pedaco = ByteArray(1 + fim - inicio)
                pedaco[0] = (if (primeiro) 'S' else 'A').code.toByte()
                System.arraycopy(bytes, inicio, pedaco, 1, fim - inicio)
                filaIa.add(pedaco)
                primeiro = false
                inicio = fim
            }
            if (primeiro) filaIa.add("S".toByteArray()) // resposta vazia
            filaIa.add("E".toByteArray())
            tentarEscrever()
        }
    }

    // Corta o texto para caber no MTU, sem partir um caractere UTF-8 no meio
    private fun montar(texto: String): ByteArray {
        val maximo = (mtu - 3).coerceAtLeast(20)
        val bytes = texto.toByteArray(Charsets.UTF_8)
        if (bytes.size <= maximo) return bytes
        var n = maximo
        while (n > 0 && (bytes[n].toInt() and 0xC0) == 0x80) n--
        return bytes.copyOf(n)
    }

    private fun tentarEscrever() {
        val g = gatt
        if (!pronto || g == null) return
        if (escrevendo && SystemClock.elapsedRealtime() - inicioEscrita > 1000) escrevendo = false
        if (escrevendo) return

        // Primeiro o texto da musica
        val c = caract
        val dados = pendente
        if (c != null && dados != null) {
            pendente = null
            if (!escrever(g, c, dados)) pendente = dados
            return
        }

        // Depois os pedacos da resposta da IA
        val ci = caractIa
        val proximo = filaIa.peekFirst()
        if (ci != null && proximo != null) {
            filaIa.pollFirst()
            if (!escrever(g, ci, proximo)) filaIa.addFirst(proximo)
        }
    }

    private fun escrever(g: BluetoothGatt, c: BluetoothGattCharacteristic, dados: ByteArray): Boolean {
        escrevendo = true
        inicioEscrita = SystemClock.elapsedRealtime()
        val ok = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, dados, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            run {
                c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                c.value = dados
                g.writeCharacteristic(c)
            }
        }
        if (!ok) escrevendo = false
        return ok
    }
}
