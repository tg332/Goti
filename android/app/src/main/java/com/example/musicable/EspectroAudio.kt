package com.example.musicable

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

// Analisa o audio que o celular esta tocando e calcula a altura de 25 barras (grave -> agudo).
// Usa a classe Visualizer do Android, que precisa da permissao de gravar audio.
class EspectroAudio(
    private val ctx: Context,
    private val aoCalcular: (ByteArray) -> Unit
) {

    @Volatile
    var status: String = "Parado"

    private val total = 25
    private val barras = FloatArray(total)
    private var maximo = 1.0f
    private var visualizer: Visualizer? = null

    fun ativar(ligar: Boolean) {
        if (ligar) iniciar() else parar()
    }

    fun liberar() {
        parar()
    }

    private fun iniciar() {
        if (visualizer != null) return
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status = "Falta permissao de audio"
            return
        }
        try {
            val v = Visualizer(0) // 0 = mistura de tudo o que o celular toca
            v.enabled = false
            v.captureSize = Visualizer.getCaptureSizeRange()[1]
            v.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}

                    override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                        if (fft != null) processar(fft, samplingRate)
                    }
                },
                min(Visualizer.getMaxCaptureRate(), 20000), // no maximo 20 vezes por segundo
                false,
                true
            )
            v.enabled = true
            visualizer = v
            status = "Ativo"
        } catch (e: Exception) {
            visualizer = null
            status = "Erro: " + (e.message ?: e.javaClass.simpleName)
        }
    }

    private fun parar() {
        val v = visualizer
        if (v != null) {
            try {
                v.enabled = false
                v.release()
            } catch (e: Exception) {
            }
        }
        visualizer = null
        if (status == "Ativo") status = "Parado"
    }

    private fun processar(fft: ByteArray, taxaMilliHz: Int) {
        val tamanho = fft.size                  // igual ao captureSize
        val taxa = taxaMilliHz / 1000.0         // Hz
        val bins = tamanho / 2
        val hzPorBin = taxa / tamanho
        val fMin = 40.0
        val fMax = min(12000.0, taxa / 2.0 - 1.0)

        val niveis = FloatArray(total)
        for (i in 0 until total) {
            val f0 = fMin * (fMax / fMin).pow(i.toDouble() / total)
            val f1 = fMin * (fMax / fMin).pow((i + 1).toDouble() / total)
            var k0 = max(1, (f0 / hzPorBin).roundToInt())
            var k1 = (f1 / hzPorBin).roundToInt()
            if (k1 > bins) k1 = bins
            if (k0 >= bins) k0 = bins - 1
            if (k1 <= k0) k1 = k0 + 1

            // Pico de magnitude nessa faixa
            var pico = 0f
            for (k in k0 until min(k1, bins)) {
                val re = fft[2 * k].toInt().toFloat()
                val im = fft[2 * k + 1].toInt().toFloat()
                pico = max(pico, hypot(re, im))
            }
            // Os agudos tem menos energia: pequeno reforco para equilibrar
            val peso = 1f + 2f * i / (total - 1)
            niveis[i] = ln(1f + pico * peso)
        }

        // Ajuste automatico de volume (o maximo vai caindo devagar)
        maximo = max(maximo * 0.995f, max(niveis.maxOrNull() ?: 0f, 1f))

        val dados = ByteArray(total)
        for (i in 0 until total) {
            val normal = (niveis[i] / maximo).coerceIn(0f, 1f)
            barras[i] = max(normal, barras[i] * 0.85f) // sobe rapido, desce devagar
            dados[i] = (1 + (barras[i] * 249).toInt()).toByte() // nunca 0
        }
        aoCalcular(dados)
    }
}
