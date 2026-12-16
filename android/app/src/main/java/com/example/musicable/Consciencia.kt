package com.example.musicable

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.text.Normalizer
import java.util.Calendar

// A "consciencia" do robozinho: a IA local olha o que esta acontecendo de tempos em tempos,
// decide o humor e manda a emocao para os olhos da ESP32.
class Consciencia(
    private val ctx: Context,
    private val enviar: (Int) -> Unit
) {

    companion object {
        // A posicao na lista e o codigo enviado para a ESP32 (0..9)
        val EMOCOES = listOf(
            "neutro", "feliz", "triste", "bravo", "surpreso",
            "sonolento", "curioso", "brincalhao", "tonto", "apaixonado"
        )
        private const val INTERVALO_MS = 30_000L
    }

    @Volatile
    var ativa = true

    @Volatile
    var humor = "neutro"

    @Volatile
    var status = "Aguardando"

    private val handler = Handler(Looper.getMainLooper())
    private val eventos = ArrayDeque<String>()
    private var ultimaInteracao = System.currentTimeMillis()
    private var decidindo = false

    private val ciclo = object : Runnable {
        override fun run() {
            decidir()
            handler.postDelayed(this, INTERVALO_MS)
        }
    }

    fun iniciar() {
        handler.removeCallbacks(ciclo)
        handler.postDelayed(ciclo, 5000)
    }

    fun parar() {
        handler.removeCallbacks(ciclo)
    }

    // Anota algo que aconteceu (musica, pergunta...). interacao = true quando o usuario fez algo.
    fun registrar(evento: String, interacao: Boolean = false) {
        synchronized(eventos) {
            eventos.addLast(evento)
            while (eventos.size > 5) eventos.removeFirst()
        }
        if (interacao) ultimaInteracao = System.currentTimeMillis()
    }

    fun decidirAgora() {
        handler.post { decidir() }
    }

    private fun decidir() {
        if (!ativa) {
            status = "Desligada"
            return
        }
        val ia = IaLocal.obter(ctx)
        if (!ia.temModelo()) {
            status = "Sem modelo da IA"
            return
        }
        if (decidindo || ia.ocupada) return

        decidindo = true
        status = "Pensando no humor..."
        ia.decidirEmocao(montarContexto()) { resposta ->
            handler.post {
                decidindo = false
                val codigo = interpretar(resposta)
                if (codigo != null) {
                    humor = EMOCOES[codigo]
                    status = "Humor: $humor"
                    enviar(codigo)
                } else {
                    status = "A IA nao escolheu uma emocao valida"
                }
            }
        }
    }

    private fun montarContexto(): String {
        val hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val periodo = when (hora) {
            in 0..4 -> "madrugada"
            in 5..11 -> "manha"
            in 12..17 -> "tarde"
            else -> "noite"
        }
        val minutosSemFalar = (System.currentTimeMillis() - ultimaInteracao) / 60000
        val lista = synchronized(eventos) { eventos.toList() }
        val historico = if (lista.isEmpty()) "nada de novo" else lista.joinToString("; ")
        return "Agora e " + periodo + " (" + hora + "h). Meu humor atual e " + humor + ". " +
            "Faz " + minutosSemFalar + " minutos que alguem interagiu comigo. " +
            "Ultimos acontecimentos: " + historico + ". Qual emocao meus olhos devem mostrar agora?"
    }

    // Procura na resposta a primeira palavra de emocao conhecida
    private fun interpretar(resposta: String?): Int? {
        if (resposta == null) return null
        val limpo = Normalizer.normalize(resposta.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        var melhor: Int? = null
        var melhorPosicao = Int.MAX_VALUE
        for ((codigo, palavra) in EMOCOES.withIndex()) {
            val posicao = limpo.indexOf(palavra)
            if (posicao in 0 until melhorPosicao) {
                melhorPosicao = posicao
                melhor = codigo
            }
        }
        return melhor
    }
}
