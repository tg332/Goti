package com.example.musicable

import android.content.Context
import android.net.Uri
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

// IA local: roda um modelo (.litertlm) dentro do proprio celular, sem internet.
class IaLocal private constructor(private val ctx: Context) {

    @Volatile
    var status: String = "Sem modelo"

    private val executor = Executors.newSingleThreadExecutor()
    private var engine: Engine? = null
    private val emUso = AtomicInteger(0)

    // true enquanto uma pergunta ou uma decisao de humor esta na fila ou rodando
    val ocupada: Boolean
        get() = emUso.get() > 0

    companion object {
        private const val NOME_MODELO = "modelo.litertlm"
        private const val INSTRUCAO_HUMOR =
            "Voce e a consciencia de um pequeno robo que tem apenas dois olhos redondos. " +
                "Seu humor muda conforme o que acontece ao redor. Escolha a emocao que os olhos devem " +
                "mostrar agora. Responda SOMENTE com uma destas palavras, sem mais nada: neutro, feliz, " +
                "triste, bravo, surpreso, sonolento, curioso, brincalhao, tonto, apaixonado."

        private const val INSTRUCAO =
            "Voce responde em um mini display de 128x64 pixels. Responda sempre em portugues do Brasil, " +
                "em no maximo duas frases curtas (ate 200 caracteres), sem emojis, sem listas " +
                "e sem formatacao markdown."

        @Volatile
        private var instancia: IaLocal? = null

        fun obter(ctx: Context): IaLocal {
            return instancia ?: synchronized(this) {
                instancia ?: IaLocal(ctx.applicationContext).also { instancia = it }
            }
        }
    }

    private fun arquivoModelo() = File(ctx.filesDir, NOME_MODELO)

    fun temModelo(): Boolean = arquivoModelo().exists()

    init {
        status = if (temModelo()) "Modelo pronto (carrega na primeira pergunta)" else "Sem modelo"
    }

    // Copia o modelo escolhido pelo usuario para a pasta privada do app
    fun importarModelo(uri: Uri, aoProgresso: (String) -> Unit) {
        executor.execute {
            try {
                status = "Copiando o modelo..."
                fecharMotor()
                val destino = arquivoModelo()
                val entrada = ctx.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Nao consegui abrir o arquivo")
                entrada.use { origem ->
                    destino.outputStream().use { saida ->
                        val bloco = ByteArray(1 shl 20)
                        var total = 0L
                        while (true) {
                            val lidos = origem.read(bloco)
                            if (lidos < 0) break
                            saida.write(bloco, 0, lidos)
                            total += lidos
                            aoProgresso("Copiando o modelo... " + (total / (1024 * 1024)) + " MB")
                        }
                    }
                }
                status = "Modelo pronto (carrega na primeira pergunta)"
                aoProgresso(status)
            } catch (e: Throwable) {
                status = "Erro ao copiar: " + (e.message ?: e.javaClass.simpleName)
                aoProgresso(status)
            }
        }
    }

    // Faz a pergunta e devolve (deu certo?, texto). O texto ja vem limpo e curto.
    fun perguntar(pergunta: String, aoTerminar: (Boolean, String) -> Unit) {
        emUso.incrementAndGet()
        executor.execute {
            try {
                val motor = garantirMotor()
                status = "Pensando..."
                val config = ConversationConfig(systemInstruction = Contents.of(INSTRUCAO))
                val bruto = motor.createConversation(config).use { conversa ->
                    conversa.sendMessage(pergunta).toString()
                }
                status = "Pronto"
                aoTerminar(true, limpar(bruto))
            } catch (e: Throwable) {
                status = "Erro: " + (e.message ?: e.javaClass.simpleName)
                aoTerminar(false, status)
            } finally {
                emUso.decrementAndGet()
            }
        }
    }

    // Pede para a IA escolher uma emocao (usado pela consciencia). Devolve a resposta crua ou null.
    fun decidirEmocao(contexto: String, aoTerminar: (String?) -> Unit) {
        emUso.incrementAndGet()
        executor.execute {
            var resposta: String? = null
            try {
                val motor = garantirMotor()
                val config = ConversationConfig(systemInstruction = Contents.of(INSTRUCAO_HUMOR))
                resposta = motor.createConversation(config).use { conversa ->
                    conversa.sendMessage(contexto).toString()
                }
            } catch (e: Throwable) {
                resposta = null
            } finally {
                emUso.decrementAndGet()
            }
            aoTerminar(resposta)
        }
    }

    private fun garantirMotor(): Engine {
        engine?.let { return it }
        if (!temModelo()) throw IllegalStateException("Escolha o arquivo do modelo (.litertlm) primeiro")
        status = "Carregando o modelo..."
        val config = EngineConfig(
            modelPath = arquivoModelo().absolutePath,
            backend = Backend.CPU(),
            cacheDir = ctx.cacheDir.path
        )
        val novo = Engine(config)
        novo.initialize() // pode demorar alguns segundos
        engine = novo
        return novo
    }

    private fun fecharMotor() {
        try {
            engine?.close()
        } catch (e: Throwable) {
        }
        engine = null
    }

    // Tira formatacao, junta as linhas e corta em ate 400 letras sem partir palavras
    private fun limpar(texto: String): String {
        var t = texto.replace("*", "").replace("#", "").replace("`", "")
        t = t.replace('\n', ' ').replace('\r', ' ')
        t = t.replace(Regex("\\s+"), " ").trim()
        if (t.length > 400) {
            val corte = t.lastIndexOf(' ', 400)
            t = t.substring(0, if (corte > 200) corte else 400).trim()
        }
        return t
    }
}
