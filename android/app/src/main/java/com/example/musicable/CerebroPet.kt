package com.example.musicable

import java.util.Random
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Cerebro do robozinho: uma rede neural pulsada pequena (neuronios LIF) que decide a emocao dos olhos.
 *
 * sentidos (12 canais, cada um com 8 neuronios que disparam ao acaso conforme o valor do canal)
 *   -> interneuronios (8 populacoes de 20 neuronios: alerta, curioso, alegre, calmo, sonolento, irritado, triste, brincalhao)
 *   -> motores (10 populacoes de 14 neuronios, uma para cada emocao dos olhos)
 *
 * Funcionalidades: habituacao dos sentidos, homeostase (tedio, carencia, cansaco, frustracao) e aprendizado por
 * recompensa (carinho reforca o que estava acontecendo antes; cutucadas demais enfraquecem).
 * Nao usa nada do Android, so Kotlin puro.
 */
class CerebroPet(semente: Long = 20260101L) {

    companion object {
        // Canais sensoriais
        const val MUSICA = 0
        const val ENERGIA = 1
        const val NOVIDADE = 2
        const val NOITE = 3
        const val BAT_BAIXA = 4
        const val CUTUCADA = 5
        const val CARINHO = 6
        const val PERGUNTA = 7
        const val TEDIO = 8
        const val CARENCIA = 9
        const val CANSACO = 10
        const val FRUSTRACAO = 11
        const val N_CANAIS = 12

        // Interneuronios
        const val ALERTA = 0
        const val CURIOSO = 1
        const val ALEGRE = 2
        const val CALMO = 3
        const val SONOLENTO = 4
        const val IRRITADO = 5
        const val TRISTE = 6
        const val BRINCALHAO = 7
        const val N_INTER = 8

        // Motores = emocoes dos olhos (0..9), mesma ordem da ESP32 e da classe Consciencia
        const val N_MOTORES = 10

        val NOMES_EMOCOES = listOf(
            "neutro", "feliz", "triste", "bravo", "surpreso",
            "sonolento", "curioso", "brincalhao", "tonto", "apaixonado"
        )
        val NOMES_CANAIS = listOf(
            "musica", "energia", "novidade", "noite", "bateria baixa", "cutucada",
            "carinho", "pergunta", "tedio", "carencia", "cansaco", "frustracao"
        )

        private const val POR_CANAL = 8
        private const val POR_INTER = 20
        private const val POR_MOTOR = 14
        private const val INI_INTER = N_CANAIS * POR_CANAL
        private const val INI_MOTOR = INI_INTER + N_INTER * POR_INTER
        private const val TOTAL = INI_MOTOR + N_MOTORES * POR_MOTOR

        private const val PASSO_MS = 10          // passo interno da simulacao
        private const val DT = PASSO_MS / 1000f
        private const val TAU_M = 0.020f         // constante de tempo da membrana
        private const val TAU_S = 0.010f         // constante de tempo da sinapse
        private const val F_MAX = 40f            // taxa maxima de disparo dos neuronios sensoriais (Hz)
        private const val REFRATARIO = 2         // passos sem disparar depois de um disparo

        // Quanto cada canal excita (+) ou inibe (-) cada interneuronio
        //                 ALERTA CURIOSO ALEGRE  CALMO SONOLENTO IRRITADO TRISTE BRINCALHAO
        private val W_SI = arrayOf(
            floatArrayOf(0.0f, 0.2f, 0.5f, 0.5f, -0.3f, 0.0f, -0.3f, 0.2f),   // MUSICA
            floatArrayOf(0.5f, 0.0f, 0.1f, -0.7f, -0.3f, 0.0f, -0.2f, 1.0f),  // ENERGIA
            floatArrayOf(0.6f, 0.6f, 0.0f, 0.0f, -0.2f, 0.0f, 0.0f, 0.0f),    // NOVIDADE
            floatArrayOf(-0.3f, -0.2f, -0.1f, 0.3f, 0.7f, 0.0f, 0.0f, -0.4f), // NOITE
            floatArrayOf(0.0f, -0.1f, -0.2f, 0.0f, 0.4f, 0.2f, 0.2f, -0.2f),  // BAT_BAIXA
            floatArrayOf(0.8f, 0.0f, 0.0f, -0.3f, -0.4f, 0.4f, 0.0f, 0.2f),   // CUTUCADA
            floatArrayOf(0.0f, 0.0f, 1.0f, 0.9f, 0.0f, -0.8f, -0.8f, 0.0f),   // CARINHO
            floatArrayOf(0.3f, 1.0f, 0.0f, 0.0f, -0.3f, 0.0f, 0.0f, 0.0f),    // PERGUNTA
            floatArrayOf(0.0f, 0.4f, -0.1f, 0.0f, 0.05f, 0.3f, 0.0f, 0.3f),   // TEDIO
            floatArrayOf(0.0f, 0.0f, -0.3f, 0.0f, 0.0f, 0.0f, 0.6f, 0.0f),    // CARENCIA
            floatArrayOf(-0.4f, -0.2f, -0.2f, 0.0f, 0.7f, 0.0f, 0.0f, -0.4f), // CANSACO
            floatArrayOf(0.0f, 0.0f, -0.3f, -0.4f, 0.0f, 0.8f, 0.0f, 0.0f)    // FRUSTRACAO
        )

        // Quanto cada interneuronio excita cada motor (emocao)
        //                          neutro feliz triste bravo surpreso sonolento curioso brinc tonto apaixonado
        private val W_IM = arrayOf(
            floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f, 0.2f, 0.0f, 0.6f, 0.0f),   // ALERTA
            floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 0.2f, 0.0f, 1.0f, 0.0f, 0.0f, 0.0f),   // CURIOSO
            floatArrayOf(0.0f, 1.0f, -0.4f, -0.4f, 0.0f, -0.2f, 0.0f, 0.3f, 0.0f, 0.5f), // ALEGRE
            floatArrayOf(0.1f, 0.0f, 0.0f, -0.3f, -0.2f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f),  // CALMO
            floatArrayOf(-0.2f, -0.2f, 0.0f, -0.2f, -0.2f, 1.0f, -0.2f, -0.3f, -0.3f, 0.0f), // SONOLENTO
            floatArrayOf(0.0f, -0.4f, 0.0f, 1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, -0.4f),  // IRRITADO
            floatArrayOf(0.0f, -0.4f, 1.0f, 0.0f, 0.0f, 0.0f, 0.0f, -0.2f, 0.0f, -0.3f), // TRISTE
            floatArrayOf(0.0f, 0.2f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.7f, 0.0f)     // BRINCALHAO
        )

        // Constantes de ajuste (calibradas por simulacao)
        private const val GANHO_SI = 1.5f   // escala dos pesos sentidos -> interneuronios
        private const val GANHO_IM = 0.55f   // escala dos pesos interneuronios -> motores
        private const val INIBICAO_MOTORES = 0.012f
        private const val CORRENTE_NEUTRO = 1.06f   // corrente constante dos motores do "neutro"
        private const val CORRENTE_BASE = 0.30f     // corrente constante dos interneuronios
        private const val RUIDO = 0.10f
        private const val FADIGA = 0.9f        // quanto a fadiga reduz a corrente de um motor muito ativo
        private const val TAU_FADIGA = 45f    // segundos
    }

    // ---------------- Estado da rede ----------------
    private val rng = Random(semente)
    private val v = FloatArray(TOTAL)
    private val corrente = FloatArray(TOTAL)
    private val refratario = IntArray(TOTAL)
    private val vies = FloatArray(TOTAL)

    // Sinapses em formato compacto: para cada neuronio de origem, uma faixa de destinos
    private val inicioSin = IntArray(TOTAL + 1)
    private lateinit var destino: IntArray
    private lateinit var peso: FloatArray
    private lateinit var par: IntArray     // indice do par (canal, interneuronio) para o aprendizado, ou -1

    // Aprendizado: ganho de cada par (canal, interneuronio) e rastro de elegibilidade
    private val ganho = FloatArray(N_CANAIS * N_INTER) { 1f }
    private val rastro = FloatArray(N_CANAIS * N_INTER)

    // ---------------- Sentidos ----------------
    private val valor = FloatArray(N_CANAIS)          // valor atual de cada canal (0..1)
    private val eficacia = FloatArray(N_CANAIS) { 1f } // habituacao: 1 = forca total
    private val persistente = BooleanArray(N_CANAIS)  // canais que o app atualiza direto (nao decaem sozinhos)
    private val decaimento = FloatArray(N_CANAIS)     // segundos para o pulso cair (0 = nao decai)
    private val habituacao = FloatArray(N_CANAIS)     // quanto o canal se acostuma (0 = nunca)
    private val recuperacao = FloatArray(N_CANAIS)    // segundos para recuperar a forca

    // ---------------- Saida ----------------
    private val taxaMotor = FloatArray(N_MOTORES)     // taxa de disparo suavizada de cada motor (Hz)
    private val taxaInter = FloatArray(N_INTER)
    private val adaptacao = FloatArray(N_MOTORES)   // fadiga lenta: quem esta ativo ha muito tempo cansa um pouco
    private val contaMotor = IntArray(N_MOTORES)
    private val contaInter = IntArray(N_INTER)
    private var emocaoAtual = 0
    private var tempoSim = 0L
    private var desdeMs = 0L

    // ---------------- Homeostase ----------------
    private var tedio = 0f
    private var carencia = 0f
    private var cansaco = 0.1f
    private var frustracao = 0f
    private var ultimaRecompensaMs = -100000L

    init {
        // Tipos de canal
        for (c in intArrayOf(MUSICA, ENERGIA, NOITE, BAT_BAIXA)) persistente[c] = true
        decaimento[NOVIDADE] = 5f; habituacao[NOVIDADE] = 0.6f; recuperacao[NOVIDADE] = 20f
        decaimento[CUTUCADA] = 1f; habituacao[CUTUCADA] = 0.8f; recuperacao[CUTUCADA] = 25f
        decaimento[CARINHO] = 10f; habituacao[CARINHO] = 0.1f; recuperacao[CARINHO] = 15f
        decaimento[PERGUNTA] = 8f; habituacao[PERGUNTA] = 0.2f; recuperacao[PERGUNTA] = 20f
        for (c in intArrayOf(TEDIO, CARENCIA, CANSACO, FRUSTRACAO)) persistente[c] = true

        construirSinapses()
        for (n in 0 until TOTAL) {
            v[n] = rng.nextFloat() * 0.5f
            vies[n] = when {
                n < INI_INTER -> 0f
                n < INI_MOTOR -> CORRENTE_BASE
                else -> if ((n - INI_MOTOR) / POR_MOTOR == 0) CORRENTE_NEUTRO else 0f
            }
        }
    }

    private fun construirSinapses() {
        val dest = ArrayList<Int>()
        val pes = ArrayList<Float>()
        val pr = ArrayList<Int>()
        for (n in 0 until TOTAL) {
            inicioSin[n] = dest.size
            when {
                n < INI_INTER -> {
                    // sentido -> interneuronios
                    val canal = n / POR_CANAL
                    for (j in 0 until N_INTER) {
                        val w = W_SI[canal][j]
                        if (w == 0f) continue
                        for (k in 0 until POR_INTER) {
                            if (rng.nextFloat() < 0.4f) {
                                dest.add(INI_INTER + j * POR_INTER + k)
                                pes.add(w * GANHO_SI)
                                pr.add(canal * N_INTER + j)
                            }
                        }
                    }
                }
                n < INI_MOTOR -> {
                    // interneuronio -> motores
                    val j = (n - INI_INTER) / POR_INTER
                    for (m in 0 until N_MOTORES) {
                        val w = W_IM[j][m]
                        if (w == 0f) continue
                        for (k in 0 until POR_MOTOR) {
                            if (rng.nextFloat() < 0.4f) {
                                dest.add(INI_MOTOR + m * POR_MOTOR + k)
                                pes.add(w * GANHO_IM)
                                pr.add(-1)
                            }
                        }
                    }
                }
                else -> {
                    // motor -> outros motores (competicao: quem dispara forte silencia os demais)
                    val m = (n - INI_MOTOR) / POR_MOTOR
                    for (o in 0 until N_MOTORES) {
                        if (o == m) continue
                        for (k in 0 until POR_MOTOR) {
                            if (rng.nextFloat() < 0.4f) {
                                dest.add(INI_MOTOR + o * POR_MOTOR + k)
                                pes.add(-INIBICAO_MOTORES * 10f)
                                pr.add(-1)
                            }
                        }
                    }
                }
            }
        }
        inicioSin[TOTAL] = dest.size
        destino = dest.toIntArray()
        peso = pes.toFloatArray()
        par = pr.toIntArray()
    }

    // ---------------- Entradas ----------------
    /** Define o valor (0..1) de um canal continuo, como musica ou noite. */
    fun entrada(canal: Int, v: Float) {
        valor[canal] = v.coerceIn(0f, 1f)
    }

    /** Um estimulo curto (cutucada, carinho, pergunta, novidade). Decai sozinho. */
    fun pulso(canal: Int, forca: Float = 1f) {
        valor[canal] = max(valor[canal], forca.coerceIn(0f, 1f))
        when (canal) {
            CUTUCADA -> {
                frustracao = min(1f, frustracao + 0.22f)
                carencia *= 0.7f
                if (frustracao > 0.5f) recompensa(-0.3f)
            }
            CARINHO -> {
                frustracao *= 0.4f
                carencia *= 0.3f
                recompensa(1f)
            }
            PERGUNTA -> carencia *= 0.3f
        }
    }

    /** Aprendizado: reforca (+) ou enfraquece (-) o que estava acontecendo pouco antes. */
    fun recompensa(r: Float) {
        if (tempoSim - ultimaRecompensaMs < 1500) return
        ultimaRecompensaMs = tempoSim
        for (i in ganho.indices) {
            val w = W_SI[i / N_INTER][i % N_INTER]
            if (w == 0f) continue
            val novo = ganho[i] + 0.02f * r * rastro[i]
            ganho[i] = novo.coerceIn(0.4f, 2.5f)
        }
    }

    // ---------------- Simulacao ----------------
    /** Avanca a simulacao por dtMs milissegundos. */
    fun passo(dtMs: Int) {
        var restante = dtMs
        while (restante > 0) {
            val d = min(restante, PASSO_MS)
            if (d == PASSO_MS) passoInterno() else homeostase(d / 1000f)
            restante -= d
        }
        decidir()
    }

    private fun passoInterno() {
        homeostase(DT)

        // 1) neuronios sensoriais disparam ao acaso, conforme o valor do canal
        for (c in 0 until N_CANAIS) {
            val p = valor[c] * eficacia[c] * F_MAX * DT
            if (p <= 0f) continue
            for (k in 0 until POR_CANAL) {
                if (rng.nextFloat() < p) entregar(c * POR_CANAL + k)
            }
        }

        // 2) neuronios internos integram a corrente e disparam
        val decaiSin = exp(-DT / TAU_S)
        for (n in INI_INTER until TOTAL) {
            val fadiga = if (n >= INI_MOTOR) FADIGA * adaptacao[(n - INI_MOTOR) / POR_MOTOR] else 0f
            val i = corrente[n] + vies[n] - fadiga + (rng.nextFloat() - 0.5f) * 2f * RUIDO
            if (refratario[n] > 0) {
                refratario[n]--
                v[n] = 0f
            } else {
                v[n] += DT / TAU_M * (-v[n] + i)
                if (v[n] >= 1f) {
                    v[n] = 0f
                    refratario[n] = REFRATARIO
                    if (n < INI_MOTOR) contaInter[(n - INI_INTER) / POR_INTER]++
                    else contaMotor[(n - INI_MOTOR) / POR_MOTOR]++
                    entregar(n)
                }
            }
            corrente[n] *= decaiSin
        }

        // 3) taxas suavizadas e rastro de aprendizado
        val a = DT / 1.0f
        for (m in 0 until N_MOTORES) {
            val inst = contaMotor[m] / (POR_MOTOR * DT)
            taxaMotor[m] += (inst - taxaMotor[m]) * a
            adaptacao[m] += (taxaMotor[m] / 30f - adaptacao[m]) * DT / TAU_FADIGA
            contaMotor[m] = 0
        }
        for (j in 0 until N_INTER) {
            val inst = contaInter[j] / (POR_INTER * DT)
            taxaInter[j] += (inst - taxaInter[j]) * a
            contaInter[j] = 0
        }
        val decaiRastro = exp(-DT / 4f)
        for (c in 0 until N_CANAIS) {
            val pre = valor[c] * eficacia[c]
            for (j in 0 until N_INTER) {
                val idx = c * N_INTER + j
                rastro[idx] = rastro[idx] * decaiRastro + pre * (taxaInter[j] / 30f) * DT
            }
        }
        tempoSim += PASSO_MS
    }

    private fun entregar(origem: Int) {
        for (s in inicioSin[origem] until inicioSin[origem + 1]) {
            val p = par[s]
            val w = if (p >= 0) peso[s] * ganho[p] else peso[s]
            corrente[destino[s]] += w
        }
    }

    // ---------------- Homeostase e habituacao ----------------
    private fun homeostase(dt: Float) {
        // Pulsos decaem; habituacao se acumula com o estimulo e recupera com o tempo
        for (c in 0 until N_CANAIS) {
            if (decaimento[c] > 0f) valor[c] *= exp(-dt / decaimento[c])
            if (habituacao[c] > 0f) {
                val e = eficacia[c]
                eficacia[c] = (e + (1f - e) * dt / recuperacao[c] - habituacao[c] * valor[c] * e * dt)
                    .coerceIn(0.05f, 1f)
            }
        }

        // Tedio: cresce quando nada acontece, some com estimulos
        val estimulo = max(
            max(valor[MUSICA] * 0.8f, valor[NOVIDADE]),
            max(max(valor[PERGUNTA], valor[CARINHO]), valor[CUTUCADA])
        )
        if (estimulo < 0.2f) tedio += (1f - tedio) * dt / 600f
        else tedio -= tedio * dt / 30f

        // Carencia: cresce com o tempo sem ninguem interagir
        carencia += (1f - carencia) * dt / 1800f

        // Cansaco: sobe a noite e com bateria baixa
        val alvoCansaco = (0.1f + 0.8f * valor[NOITE] + 0.4f * valor[BAT_BAIXA]).coerceIn(0f, 1f)
        cansaco += (alvoCansaco - cansaco) * dt / 300f

        // Frustracao: passa com o tempo
        frustracao -= frustracao * dt / 120f

        valor[TEDIO] = tedio.coerceIn(0f, 1f)
        valor[CARENCIA] = carencia.coerceIn(0f, 1f)
        valor[CANSACO] = cansaco.coerceIn(0f, 1f)
        valor[FRUSTRACAO] = frustracao.coerceIn(0f, 1f)

        // O ganho aprendido volta devagar para 1 (esquece aos poucos)
        val esquece = dt / 10800f
        for (i in ganho.indices) ganho[i] += (1f - ganho[i]) * esquece
    }

    // ---------------- Decisao ----------------
    private fun decidir() {
        var melhor = 0
        for (m in 1 until N_MOTORES) if (taxaMotor[m] > taxaMotor[melhor]) melhor = m
        if (melhor != emocaoAtual) {
            val naEmocao = tempoSim - desdeMs
            val bastaMudar = taxaMotor[melhor] > taxaMotor[emocaoAtual] * 1.3f + 1.5f
            if (naEmocao >= 8000 && bastaMudar) {
                emocaoAtual = melhor
                desdeMs = tempoSim
            }
        }
    }

    /** Emocao atual dos olhos (0..9). */
    fun emocao(): Int = emocaoAtual

    fun nomeEmocao(): String = NOMES_EMOCOES[emocaoAtual]

    fun taxasMotores(): FloatArray = taxaMotor.copyOf()

    fun taxasInter(): FloatArray = taxaInter.copyOf()

    fun estadoInterno(): FloatArray = floatArrayOf(tedio, carencia, cansaco, frustracao)

    /** Texto curto para mostrar no app. */
    fun resumo(): String {
        return "Cerebro: " + nomeEmocao() +
            " | tedio " + pct(tedio) + " carencia " + pct(carencia) +
            " cansaco " + pct(cansaco) + " frustracao " + pct(frustracao)
    }

    private fun pct(x: Float) = (x * 100).toInt().toString() + "%"

    // ---------------- Memoria ----------------
    /** Guarda o que o cerebro aprendeu e o estado interno em um texto. */
    fun salvar(): String {
        val sb = StringBuilder()
        for (g in ganho) sb.append(g).append(',')
        sb.append(tedio).append(',').append(carencia).append(',').append(cansaco).append(',').append(frustracao)
        return sb.toString()
    }

    fun carregar(texto: String) {
        try {
            val partes = texto.split(',')
            if (partes.size != ganho.size + 4) return
            val novos = FloatArray(ganho.size) { partes[it].toFloat() }
            if (novos.any { it.isNaN() || it < 0.3f || it > 2.6f }) return
            for (i in novos.indices) ganho[i] = novos[i]
            tedio = partes[ganho.size].toFloat().coerceIn(0f, 1f)
            carencia = partes[ganho.size + 1].toFloat().coerceIn(0f, 1f)
            cansaco = partes[ganho.size + 2].toFloat().coerceIn(0f, 1f)
            frustracao = partes[ganho.size + 3].toFloat().coerceIn(0f, 1f)
        } catch (e: Exception) {
            // texto invalido: ignora e continua com o cerebro novo
        }
    }
}
