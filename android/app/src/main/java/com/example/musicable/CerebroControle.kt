package com.example.musicable

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import java.util.Calendar

// Liga o cerebro neural (CerebroPet) ao celular: le a hora e a bateria, recebe os acontecimentos
// (musica, carinho, cutucada...), faz a rede "pensar" e avisa quando a emocao muda.
class CerebroControle(
    private val ctx: Context,
    private val aoMudarEmocao: (Int) -> Unit
) {

    private val cerebro = CerebroPet()
    private val fio = HandlerThread("cerebro").apply { start() }
    private val handler = Handler(fio.looper)
    private val prefs = ctx.getSharedPreferences("cerebro", Context.MODE_PRIVATE)

    @Volatile
    var ativo = true

    @Volatile
    var resumo = "Cerebro: iniciando"

    @Volatile
    var emocao = 0

    private var emocaoEnviada = -1
    private var ultimoPasso = 0L
    private var contador = 0

    private val ciclo = object : Runnable {
        override fun run() {
            val agora = SystemClock.elapsedRealtime()
            val dt = (agora - ultimoPasso).coerceIn(20L, 120_000L).toInt()
            ultimoPasso = agora

            if (contador % 300 == 0) atualizarAmbiente()
            cerebro.passo(dt)

            val nova = cerebro.emocao()
            emocao = nova
            if (nova != emocaoEnviada) {
                emocaoEnviada = nova
                if (ativo) aoMudarEmocao(nova)
            }
            resumo = cerebro.resumo()

            contador++
            if (contador % 600 == 0) salvar() // a cada uns 60 s
            handler.postDelayed(this, 100)
        }
    }

    init {
        prefs.getString("estado", null)?.let { cerebro.carregar(it) }
        ultimoPasso = SystemClock.elapsedRealtime()
        handler.post(ciclo)
    }

    fun parar() {
        handler.removeCallbacks(ciclo)
        handler.post { salvar() }
        fio.quitSafely()
    }

    // ---------- Sentidos ----------
    fun musica(tocando: Boolean) {
        handler.post {
            cerebro.entrada(CerebroPet.MUSICA, if (tocando) 1f else 0f)
            if (!tocando) cerebro.entrada(CerebroPet.ENERGIA, 0f)
        }
    }

    fun energia(valor: Float) {
        handler.post { cerebro.entrada(CerebroPet.ENERGIA, valor) }
    }

    fun novidade() {
        handler.post { cerebro.pulso(CerebroPet.NOVIDADE) }
    }

    fun pergunta() {
        handler.post { cerebro.pulso(CerebroPet.PERGUNTA) }
    }

    fun cutucar() {
        handler.post { cerebro.pulso(CerebroPet.CUTUCADA) }
    }

    fun carinho() {
        handler.post { cerebro.pulso(CerebroPet.CARINHO) }
    }

    // Faz a emocao atual ser enviada de novo (usado quando o modo volta para a rede neural)
    fun reenviar() {
        handler.post { emocaoEnviada = -1 }
    }

    // ---------- Ambiente: hora do dia e bateria ----------
    private fun atualizarAmbiente() {
        val hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val noite = when (hora) {
            22, 23, 0, 1, 2, 3, 4 -> 1f
            20, 21, 5, 6 -> 0.5f
            else -> 0f
        }
        cerebro.entrada(CerebroPet.NOITE, noite)

        val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (intent != null) {
            val nivel = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val escala = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val carregando = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            val pct = if (nivel >= 0 && escala > 0) nivel * 100 / escala else 100
            val baixa = when {
                carregando -> 0f
                pct <= 15 -> 1f
                pct <= 30 -> 0.5f
                else -> 0f
            }
            cerebro.entrada(CerebroPet.BAT_BAIXA, baixa)
        }
    }

    private fun salvar() {
        prefs.edit().putString("estado", cerebro.salvar()).apply()
    }
}
