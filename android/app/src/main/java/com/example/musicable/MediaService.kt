package com.example.musicable

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService

// Servico que le a musica tocando no celular e manda para a ESP32 por BLE.
// Ele so roda depois que o usuario liberar o "acesso as notificacoes" para o app.
class MediaService : NotificationListenerService() {

    companion object {
        @Volatile
        var instancia: MediaService? = null
    }

    private val handler = Handler(Looper.getMainLooper())
    private var ble: BleClient? = null
    private var gerente: MediaSessionManager? = null
    private var controles: List<MediaController> = emptyList()
    private var espectro: EspectroAudio? = null
    var consciencia: Consciencia? = null
        private set
    private var cerebro: CerebroControle? = null
    private val prefs by lazy { getSharedPreferences("cerebro", Context.MODE_PRIVATE) }

    enum class ModoHumor { REDE, IA, DESLIGADO }

    var modo = ModoHumor.REDE
        private set
    private var ultimoTocando = false
    private var ultimaMusica = ""
    private var tocandoAgora = false

    val statusBle: String
        get() = ble?.status ?: "Servico parado"

    val statusEspectro: String
        get() = espectro?.status ?: "inativo"

    private val aoMudarSessoes = MediaSessionManager.OnActiveSessionsChangedListener { lista ->
        atualizarSessoes(lista ?: emptyList())
    }

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            enviarEstado()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            enviarEstado()
        }

        override fun onSessionDestroyed() {
            enviarEstado()
        }
    }

    override fun onListenerConnected() {
        instancia = this
        ble = BleClient(this)
        ble?.iniciar()
        cerebro = CerebroControle(this) { codigo -> ble?.enviarEmocao(codigo) }
        espectro = EspectroAudio(this) { barras ->
            ble?.enviarBarras(barras)
            // A energia do som (mais forte nos graves) alimenta o cerebro
            var soma = 0f
            for (i in 0 until 12) soma += (barras[i].toInt() and 0xFF) - 1
            val media = soma / (12 * 249f)
            cerebro?.energia(((media - 0.1f) / 0.5f).coerceIn(0f, 1f))
        }
        consciencia = Consciencia(this) { codigo -> ble?.enviarEmocao(codigo) }
        consciencia?.iniciar()
        modo = ModoHumor.values()[prefs.getInt("modo", 0).coerceIn(0, 2)]
        aplicarModo()

        gerente = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val componente = ComponentName(this, MediaService::class.java)
        try {
            gerente?.addOnActiveSessionsChangedListener(aoMudarSessoes, componente, handler)
            atualizarSessoes(gerente?.getActiveSessions(componente) ?: emptyList())
        } catch (e: SecurityException) {
            // Acesso as notificacoes ainda nao liberado
        }
    }

    override fun onListenerDisconnected() {
        limpar()
    }

    override fun onDestroy() {
        limpar()
        super.onDestroy()
    }

    private fun limpar() {
        controles.forEach { it.unregisterCallback(callback) }
        controles = emptyList()
        try {
            gerente?.removeOnActiveSessionsChangedListener(aoMudarSessoes)
        } catch (e: Exception) {
        }
        cerebro?.parar()
        cerebro = null
        consciencia?.parar()
        consciencia = null
        espectro?.liberar()
        espectro = null
        ble?.parar()
        ble = null
        instancia = null
    }

    fun iniciarBle() {
        ble?.iniciar()
    }

    // ---------- Humor dos olhos: rede neural, IA local ou desligado ----------
    fun alternarModo() {
        modo = when (modo) {
            ModoHumor.REDE -> ModoHumor.IA
            ModoHumor.IA -> ModoHumor.DESLIGADO
            ModoHumor.DESLIGADO -> ModoHumor.REDE
        }
        prefs.edit().putInt("modo", modo.ordinal).apply()
        aplicarModo()
    }

    private fun aplicarModo() {
        consciencia?.ativa = (modo == ModoHumor.IA)
        cerebro?.ativo = (modo == ModoHumor.REDE)
        when (modo) {
            ModoHumor.REDE -> cerebro?.reenviar()
            ModoHumor.IA -> consciencia?.decidirAgora()
            ModoHumor.DESLIGADO -> ble?.enviarEmocao(-1)
        }
    }

    fun definirModo(novo: ModoHumor) {
        if (novo == modo) return
        modo = novo
        prefs.edit().putInt("modo", modo.ordinal).apply()
        aplicarModo()
    }

    // Emocao que os olhos devem estar mostrando agora (0..9), para a previa no app
    fun emocaoAtual(): Int = when (modo) {
        ModoHumor.REDE -> cerebro?.emocao ?: 0
        ModoHumor.IA -> Consciencia.EMOCOES.indexOf(consciencia?.humor ?: "neutro").coerceAtLeast(0)
        ModoHumor.DESLIGADO -> 0
    }

    fun textoModo(): String = when (modo) {
        ModoHumor.REDE -> "REDE NEURAL"
        ModoHumor.IA -> "IA LOCAL"
        ModoHumor.DESLIGADO -> "DESLIGADO"
    }

    fun statusHumor(): String = when (modo) {
        ModoHumor.REDE -> cerebro?.resumo ?: "Cerebro: parado"
        ModoHumor.IA -> "Consciencia (IA): " + (consciencia?.status ?: "inativa")
        ModoHumor.DESLIGADO -> "Humor desligado: os olhos trocam sozinhos"
    }

    fun cutucar() {
        cerebro?.cutucar()
    }

    fun carinho() {
        cerebro?.carinho()
    }

    fun perguntou() {
        cerebro?.pergunta()
    }

    fun avisarIaPensando() {
        ble?.avisarPensando()
    }

    fun enviarRespostaIa(texto: String) {
        ble?.enviarResposta(texto)
    }

    fun iniciarEspectro() {
        espectro?.ativar(tocandoAgora)
    }

    private fun atualizarSessoes(novas: List<MediaController>) {
        controles.forEach { it.unregisterCallback(callback) }
        controles = novas
        novas.forEach { it.registerCallback(callback, handler) }
        enviarEstado()
    }

    private fun enviarEstado() {
        val tocando = controles.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        val controle = tocando ?: controles.firstOrNull()
        val meta = controle?.metadata
        val titulo = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: ""
        val artista = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""

        // Duracao total (0 = o player nao informa)
        val duracao = (meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)

        // Posicao atual: a do player + o tempo que passou desde que ela foi anotada
        val estado = controle?.playbackState
        var posicao = 0L
        if (estado != null && estado.position >= 0) {
            posicao = estado.position
            if (estado.state == PlaybackState.STATE_PLAYING) {
                val passado = SystemClock.elapsedRealtime() - estado.lastPositionUpdateTime
                posicao += (passado * estado.playbackSpeed).toLong()
            }
        }
        if (duracao > 0 && posicao > duracao) posicao = duracao
        if (posicao < 0) posicao = 0

        // A consciencia fica sabendo quando a musica comeca, muda ou para
        val musica = if (titulo.isEmpty()) "" else (titulo + (if (artista.isEmpty()) "" else " de $artista"))
        if (tocando != null && (!ultimoTocando || musica != ultimaMusica)) {
            cerebro?.novidade()
            consciencia?.registrar("comecou a tocar a musica " + (if (musica.isEmpty()) "desconhecida" else musica))
        } else if (tocando == null && ultimoTocando) {
            consciencia?.registrar("a musica parou")
            consciencia?.decidirAgora()
        }
        ultimoTocando = tocando != null
        cerebro?.musica(tocando != null)
        ultimaMusica = musica
        tocandoAgora = tocando != null
        espectro?.ativar(tocandoAgora)
        ble?.enviar(tocando != null, posicao, duracao, titulo, artista)
    }
}
