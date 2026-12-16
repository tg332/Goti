package com.example.musicable

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Previa dos olhos do robozinho: mostra na tela do celular a mesma emocao que esta na ESP32.
class OlhosView(ctx: Context) : View(ctx) {

    // Emocao (0..9), mesma ordem da ESP32 e do CerebroPet
    var emocao = 0

    private val corFundo = Color.parseColor("#090B0F")
    private val branco = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F4F6FA") }
    private val fundo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = corFundo }
    private val oval = Path()
    private val palpebra = Path()

    // Estado atual (suavizado) e alvo da expressao
    private var olharX = 0f
    private var olharY = 0f
    private var escala = 1f
    private var tremor = 0f
    private val esc = floatArrayOf(1f, 1f)
    private val tampa = floatArrayOf(0f, 0f)
    private val incl = floatArrayOf(0f, 0f)
    private val feliz = floatArrayOf(0f, 0f)

    private var aOlharX = 0f
    private var aOlharY = 0f
    private var aEscala = 1f
    private var aTremor = 0f
    private val aEsc = floatArrayOf(1f, 1f)
    private val aTampa = floatArrayOf(0f, 0f)
    private val aIncl = floatArrayOf(0f, 0f)
    private val aFeliz = floatArrayOf(0f, 0f)

    private val inicio = SystemClock.uptimeMillis()
    private var proximaPiscada = inicio + 2500
    private var inicioPiscada = -1L
    private var piscada = 0f

    private val ciclo = object : Runnable {
        override fun run() {
            passo()
            invalidate()
            postDelayed(this, 33)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(ciclo)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(ciclo)
        super.onDetachedFromWindow()
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    // ---------- Alvo de cada emocao ----------
    private fun calcularAlvo(t: Float) {
        aOlharX = 0f; aOlharY = 0f; aEscala = 1f; aTremor = 0f
        for (i in 0..1) { aEsc[i] = 1f; aTampa[i] = 0f; aIncl[i] = 0f; aFeliz[i] = 0f }
        when (emocao) {
            0 -> { // neutro: olha para os lados
                aOlharX = 12f * sin(t * 0.9f)
                aOlharY = -3f * sin(t * 0.5f)
            }
            1 -> { // feliz: olhos em arco, pulando
                aFeliz[0] = 1f; aFeliz[1] = 1f
                aEscala = 1.05f
                aOlharY = -3f + 3f * sin(t * 10f)
            }
            2 -> { // triste: palpebras caidas, olhando para baixo
                aIncl[0] = -0.6f; aIncl[1] = -0.6f
                aTampa[0] = 0.15f; aTampa[1] = 0.15f
                aOlharY = 6f
                aOlharX = 5f * sin(t * 2f)
                aEscala = 0.95f
            }
            3 -> { // bravo: palpebras inclinadas e tremendo
                aIncl[0] = 0.6f; aIncl[1] = 0.6f
                aTampa[0] = 0.12f; aTampa[1] = 0.12f
                aOlharY = 2f
                aTremor = 1.2f
            }
            4 -> { // surpreso
                aEscala = 1.3f
                aOlharY = -2f
            }
            5 -> { // sonolento: fecha devagar e acorda
                val ciclo = (t % 5.5f) / 5.5f
                val tp = if (ciclo < 0.6f) 0.25f + 0.55f * (ciclo / 0.6f) else if (ciclo < 0.7f) 0f else 0.2f
                aTampa[0] = tp; aTampa[1] = tp
                aOlharY = -8f * tp
            }
            6 -> { // curioso: um olho maior que o outro
                aEsc[0] = 1.2f; aEsc[1] = 0.8f
                aTampa[1] = 0.2f; aIncl[1] = 0.3f
                aOlharY = -6f
                aOlharX = if (sin(t * 1.2f) > 0) 8f else -8f
            }
            7 -> { // brincalhao: pisca um olho so
                aEscala = 1.05f
                if (sin(t * 2f) > 0.2f) { aTampa[1] = 0.97f; aFeliz[0] = 0.5f }
            }
            8 -> { // tonto: olhos girando
                aOlharX = 12f * cos(t * 7f)
                aOlharY = 6f * sin(t * 7f)
                aEscala = 1.1f
            }
            9 -> { // apaixonado: olhos pulsando
                aEscala = 1.12f + 0.12f * sin(t * 9f)
                aFeliz[0] = 0.3f; aFeliz[1] = 0.3f
                aOlharY = -1f
            }
        }
    }

    private fun suave(atual: Float, alvo: Float) = atual + (alvo - atual) * 0.14f

    private fun passo() {
        val agora = SystemClock.uptimeMillis()
        calcularAlvo((agora - inicio) / 1000f)

        olharX = suave(olharX, aOlharX)
        olharY = suave(olharY, aOlharY)
        escala = suave(escala, aEscala)
        tremor = suave(tremor, aTremor)
        for (i in 0..1) {
            esc[i] = suave(esc[i], aEsc[i])
            tampa[i] = suave(tampa[i], aTampa[i])
            incl[i] = suave(incl[i], aIncl[i])
            feliz[i] = suave(feliz[i], aFeliz[i])
        }

        // Piscada de tempos em tempos
        if (inicioPiscada < 0 && agora >= proximaPiscada) inicioPiscada = agora
        if (inicioPiscada >= 0) {
            val p = (agora - inicioPiscada) / 180f
            if (p >= 1f) {
                inicioPiscada = -1
                piscada = 0f
                proximaPiscada = agora + 2200 + (Math.random() * 3000).toLong()
            } else {
                piscada = sin(p * Math.PI.toFloat())
            }
        }
    }

    // ---------- Desenho ----------
    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.drawRoundRect(0f, 0f, w, h, dp(20f), dp(20f), fundo)

        val r = min(w * 0.19f, h * 0.34f)
        val tremorX = tremor * sin(SystemClock.uptimeMillis() * 0.09f) * r / 16f

        for (lado in 0..1) {
            val cx = w * (if (lado == 0) 0.31f else 0.69f) + olharX * r / 16f + tremorX
            val cy = h / 2f + olharY * r / 16f
            val rx = r * escala * esc[lado]
            val ry = maxOf(rx * (1f - 0.92f * piscada), dp(2f))

            oval.reset()
            oval.addOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), Path.Direction.CW)
            c.save()
            c.clipPath(oval)
            c.drawPath(oval, branco)

            // Palpebra de cima (reta inclinada)
            val base = (cy - ry) + tampa[lado] * 2f * ry
            val k = (if (lado == 0) 1f else -1f) * incl[lado]
            palpebra.reset()
            palpebra.moveTo(cx - rx - 4f, cy - ry - 8f)
            palpebra.lineTo(cx + rx + 4f, cy - ry - 8f)
            palpebra.lineTo(cx + rx + 4f, base + k * (rx + 4f))
            palpebra.lineTo(cx - rx - 4f, base - k * (rx + 4f))
            palpebra.close()
            c.drawPath(palpebra, fundo)

            // Olho feliz: tira a parte de baixo e deixa um arco
            if (feliz[lado] > 0.01f) {
                val d = 2f * ry * (1f - feliz[lado]) + 0.65f * ry * feliz[lado]
                c.drawOval(RectF(cx - rx, cy + d - ry, cx + rx, cy + d + ry), fundo)
            }
            c.restore()
        }
    }
}
