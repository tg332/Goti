package com.example.musicable

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Cores do app
private val FUNDO = Color.parseColor("#0E1014")
private val CARTAO = Color.parseColor("#171A21")
private val BORDA = Color.parseColor("#262B36")
private val CAMPO = Color.parseColor("#0F1217")
private val TEXTO = Color.parseColor("#F2F4F8")
private val TEXTO2 = Color.parseColor("#8E97A8")
private val DESTAQUE = Color.parseColor("#7C5CFF")
private val NEUTRO = Color.parseColor("#2B2F3B")
private val ROSA = Color.parseColor("#E5508F")
private val VERDE = Color.parseColor("#34D399")
private val AMARELO = Color.parseColor("#FBBF24")
private val VERMELHO = Color.parseColor("#F87171")

class MainActivity : Activity() {

    private val CODIGO_MODELO = 77

    private lateinit var olhos: OlhosView
    private lateinit var legendaEmocao: TextView
    private lateinit var textoHumor: TextView
    private lateinit var chipNotificacoes: TextView
    private lateinit var chipBluetooth: TextView
    private lateinit var chipEsp: TextView
    private lateinit var chipAudio: TextView
    private lateinit var segmentos: Array<Button>
    private lateinit var statusIa: TextView
    private lateinit var campoPergunta: EditText
    private lateinit var caixaResposta: LinearLayout
    private lateinit var resposta: TextView

    private val handler = Handler(Looper.getMainLooper())

    private val atualizar = object : Runnable {
        override fun run() {
            atualizarTela()
            handler.postDelayed(this, 1000)
        }
    }

    // ---------------------------------------------------------------------------------
    // Construcao da tela
    // ---------------------------------------------------------------------------------
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = FUNDO
        window.navigationBarColor = FUNDO

        val raiz = LinearLayout(this)
        raiz.orientation = LinearLayout.VERTICAL
        raiz.setPadding(dp(16), dp(16), dp(16), dp(24))

        // ---------- Cabecalho e previa dos olhos ----------
        raiz.addView(texto("Goti", 28f, TEXTO, true))
        raiz.addView(texto("O robozinho dos olhos e da musica", 14f, TEXTO2), params(2, 14))

        olhos = OlhosView(this)
        raiz.addView(olhos, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(170)))

        legendaEmocao = texto("", 17f, TEXTO, true)
        legendaEmocao.gravity = Gravity.CENTER
        raiz.addView(legendaEmocao, params(10, 0))

        textoHumor = texto("", 13f, TEXTO2)
        textoHumor.gravity = Gravity.CENTER
        raiz.addView(textoHumor, params(2, 16))

        // ---------- Cartao: conexao ----------
        val conexao = cartao("Conexao", "Tudo precisa estar OK para a musica aparecer nos olhos.")
        chipNotificacoes = novoChip()
        chipBluetooth = novoChip()
        chipEsp = novoChip()
        chipAudio = novoChip()
        conexao.addView(linha("Acesso as notificacoes", chipNotificacoes))
        conexao.addView(linha("Bluetooth", chipBluetooth))
        conexao.addView(linha("ESP32", chipEsp))
        conexao.addView(linha("Analise de audio", chipAudio))

        val botaoNotificacoes = botao("Liberar acesso as notificacoes", NEUTRO)
        botaoNotificacoes.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        conexao.addView(botaoNotificacoes, params(12, 0))

        val botaoBluetooth = botao("Permitir Bluetooth e audio", NEUTRO)
        botaoBluetooth.setOnClickListener { requestPermissions(permissoesNecessarias(), 1) }
        conexao.addView(botaoBluetooth, params(8, 0))

        val botaoConectar = botao("Procurar a ESP32 agora", DESTAQUE)
        botaoConectar.setOnClickListener { MediaService.instancia?.iniciarBle() }
        conexao.addView(botaoConectar, params(8, 0))
        raiz.addView(conexao, params(0, 12))

        // ---------- Cartao: humor dos olhos ----------
        val humor = cartao("Humor dos olhos", "Quem decide a emocao do robozinho.")
        val nomesModos = arrayOf("Rede neural", "IA local", "Desligado")
        val faixa = LinearLayout(this)
        faixa.orientation = LinearLayout.HORIZONTAL
        segmentos = Array(3) { i ->
            val b = botao(nomesModos[i], NEUTRO, TEXTO2)
            b.textSize = 13f
            b.setOnClickListener {
                MediaService.instancia?.definirModo(MediaService.ModoHumor.values()[i])
            }
            val p = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            p.marginStart = if (i == 0) 0 else dp(6)
            faixa.addView(b, p)
            b
        }
        humor.addView(faixa, params(0, 12))

        val carinhos = LinearLayout(this)
        carinhos.orientation = LinearLayout.HORIZONTAL
        val botaoCarinho = botao("Fazer carinho", ROSA)
        botaoCarinho.setOnClickListener { MediaService.instancia?.carinho() }
        val botaoCutucar = botao("Cutucar", NEUTRO)
        botaoCutucar.setOnClickListener { MediaService.instancia?.cutucar() }
        val pCarinho = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val pCutucar = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        pCutucar.marginStart = dp(8)
        carinhos.addView(botaoCarinho, pCarinho)
        carinhos.addView(botaoCutucar, pCutucar)
        humor.addView(carinhos)
        raiz.addView(humor, params(0, 12))

        // ---------- Cartao: IA local ----------
        val ia = cartao("IA local", "Pergunte algo: a resposta aparece nos olhos da ESP32.")
        statusIa = texto("", 13f, TEXTO2)
        ia.addView(statusIa, params(0, 10))

        val botaoModelo = botao("Escolher o modelo da IA (.litertlm)", NEUTRO)
        botaoModelo.setOnClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            intent.addCategory(Intent.CATEGORY_OPENABLE)
            intent.type = "*/*"
            startActivityForResult(intent, CODIGO_MODELO)
        }
        ia.addView(botaoModelo)

        campoPergunta = EditText(this)
        campoPergunta.hint = "Digite sua pergunta"
        campoPergunta.setHintTextColor(TEXTO2)
        campoPergunta.setTextColor(TEXTO)
        campoPergunta.textSize = 15f
        campoPergunta.minLines = 2
        campoPergunta.gravity = Gravity.TOP
        campoPergunta.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        campoPergunta.background = fundoArredondado(CAMPO, 14, BORDA)
        campoPergunta.setPadding(dp(14), dp(12), dp(14), dp(12))
        ia.addView(campoPergunta, params(12, 0))

        val botaoPerguntar = botao("Perguntar a IA", DESTAQUE)
        botaoPerguntar.setOnClickListener { perguntar() }
        ia.addView(botaoPerguntar, params(8, 0))

        caixaResposta = LinearLayout(this)
        caixaResposta.orientation = LinearLayout.VERTICAL
        caixaResposta.background = fundoArredondado(CAMPO, 14, BORDA)
        caixaResposta.setPadding(dp(14), dp(12), dp(14), dp(12))
        caixaResposta.visibility = View.GONE
        resposta = texto("", 15f, TEXTO)
        resposta.setLineSpacing(0f, 1.15f)
        caixaResposta.addView(resposta)
        ia.addView(caixaResposta, params(12, 0))
        raiz.addView(ia, params(0, 12))

        // ---------- Rolagem e margens das barras do sistema ----------
        val rolagem = ScrollView(this)
        rolagem.setBackgroundColor(FUNDO)
        rolagem.isFillViewport = true
        rolagem.clipToPadding = false
        rolagem.addView(raiz)
        rolagem.setOnApplyWindowInsetsListener { _, insets ->
            val topo: Int
            val base: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val barras = insets.getInsets(WindowInsets.Type.systemBars())
                topo = barras.top
                base = barras.bottom
            } else {
                @Suppress("DEPRECATION")
                topo = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                base = insets.systemWindowInsetBottom
            }
            raiz.setPadding(dp(16), topo + dp(16), dp(16), base + dp(24))
            insets
        }
        setContentView(rolagem)
        iconesClarosNasBarras() // so depois de setContentView: antes disso a janela ainda nao existe
    }

    // ---------------------------------------------------------------------------------
    // Ciclo de vida
    // ---------------------------------------------------------------------------------
    override fun onResume() {
        super.onResume()
        MediaService.instancia?.iniciarBle()
        handler.post(atualizar)
    }

    override fun onPause() {
        handler.removeCallbacks(atualizar)
        super.onPause()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        MediaService.instancia?.iniciarBle()
        MediaService.instancia?.iniciarEspectro()
    }

    @Deprecated("Usado para escolher o arquivo do modelo")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == CODIGO_MODELO && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            IaLocal.obter(this).importarModelo(uri) { texto ->
                runOnUiThread { mostrarResposta(texto) }
            }
        }
    }

    // ---------------------------------------------------------------------------------
    // Acoes
    // ---------------------------------------------------------------------------------
    private fun perguntar() {
        val pergunta = campoPergunta.text.toString().trim()
        if (pergunta.isEmpty()) return

        mostrarResposta("Pensando...")
        val servico = MediaService.instancia
        servico?.avisarIaPensando()
        servico?.consciencia?.registrar("alguem me perguntou: " + pergunta.take(80), true)
        servico?.perguntou()

        IaLocal.obter(this).perguntar(pergunta) { deuCerto, texto ->
            runOnUiThread { mostrarResposta(texto) }
            MediaService.instancia?.enviarRespostaIa(texto)
            if (deuCerto) {
                MediaService.instancia?.consciencia?.registrar("eu respondi: " + texto.take(80))
                MediaService.instancia?.consciencia?.decidirAgora()
            }
        }
    }

    private fun mostrarResposta(texto: String) {
        resposta.text = texto
        caixaResposta.visibility = if (texto.isBlank()) View.GONE else View.VISIBLE
    }

    private fun permissoesNecessarias(): Array<String> {
        return if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.RECORD_AUDIO
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.RECORD_AUDIO)
        }
    }

    // ---------------------------------------------------------------------------------
    // Atualizacao da tela (a cada segundo)
    // ---------------------------------------------------------------------------------
    private fun atualizarTela() {
        val servico = MediaService.instancia

        val lista = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
        if (lista.contains(packageName)) pintarChip(chipNotificacoes, "OK", VERDE)
        else pintarChip(chipNotificacoes, "Liberar", AMARELO)

        if (BleClient.temPermissao(this)) pintarChip(chipBluetooth, "OK", VERDE)
        else pintarChip(chipBluetooth, "Permitir", AMARELO)

        val esp = servico?.statusBle
        if (esp == null) {
            pintarChip(chipEsp, "Servico inativo", VERMELHO)
        } else {
            val baixo = esp.lowercase()
            val cor = when {
                baixo == "conectado" -> VERDE
                baixo == "parado" -> TEXTO2
                baixo.contains("procurando") || baixo.contains("conectando") ||
                    baixo.contains("preparando") -> AMARELO
                else -> VERMELHO
            }
            pintarChip(chipEsp, esp, cor)
        }

        val audio = servico?.statusEspectro ?: "inativo"
        val corAudio = when {
            audio == "Ativo" -> VERDE
            audio.startsWith("Erro") || audio.startsWith("Falta") -> AMARELO
            else -> TEXTO2
        }
        pintarChip(chipAudio, audio, corAudio)

        // Previa dos olhos e humor
        val codigo = (servico?.emocaoAtual() ?: 0).coerceIn(0, CerebroPet.N_MOTORES - 1)
        olhos.emocao = codigo
        legendaEmocao.text = CerebroPet.NOMES_EMOCOES[codigo].replaceFirstChar { it.uppercase() }
        textoHumor.text = servico?.statusHumor() ?: "Servico inativo: libere o acesso as notificacoes"

        val modoAtual = servico?.modo?.ordinal ?: -1
        for (i in segmentos.indices) {
            if (i == modoAtual) pintarBotao(segmentos[i], DESTAQUE, Color.WHITE)
            else pintarBotao(segmentos[i], NEUTRO, TEXTO2)
        }

        val ia = IaLocal.obter(this)
        statusIa.text = (if (ia.temModelo()) "Modelo instalado. " else "Nenhum modelo instalado. ") + ia.status
    }

    // ---------------------------------------------------------------------------------
    // Pecas visuais
    // ---------------------------------------------------------------------------------
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun fundoArredondado(cor: Int, raio: Int, borda: Int? = null): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(cor)
        g.cornerRadius = dp(raio).toFloat()
        if (borda != null) g.setStroke(dp(1), borda)
        return g
    }

    private fun texto(t: String, tamanho: Float, cor: Int, negrito: Boolean = false): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = tamanho
        v.setTextColor(cor)
        if (negrito) v.typeface = Typeface.DEFAULT_BOLD
        return v
    }

    private fun params(topo: Int = 0, base: Int = 0): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        p.topMargin = dp(topo)
        p.bottomMargin = dp(base)
        return p
    }

    private fun cartao(titulo: String, subtitulo: String): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = fundoArredondado(CARTAO, 22, BORDA)
        c.setPadding(dp(18), dp(16), dp(18), dp(18))
        c.addView(texto(titulo, 18f, TEXTO, true))
        c.addView(texto(subtitulo, 13f, TEXTO2), params(2, 12))
        return c
    }

    private fun pintarBotao(b: Button, cor: Int, corTexto: Int) {
        b.setTextColor(corTexto)
        b.background = RippleDrawable(
            ColorStateList.valueOf(Color.argb(60, 255, 255, 255)),
            fundoArredondado(cor, 14),
            null
        )
    }

    private fun botao(rotulo: String, cor: Int, corTexto: Int = Color.WHITE): Button {
        val b = Button(this)
        b.text = rotulo
        b.setAllCaps(false)
        b.textSize = 15f
        b.typeface = Typeface.DEFAULT_BOLD
        b.stateListAnimator = null
        b.minHeight = dp(48)
        b.minimumHeight = dp(48)
        pintarBotao(b, cor, corTexto)
        return b
    }

    private fun novoChip(): TextView {
        val t = TextView(this)
        t.textSize = 12f
        t.typeface = Typeface.DEFAULT_BOLD
        t.gravity = Gravity.CENTER
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.maxWidth = dp(210)
        t.setPadding(dp(12), dp(5), dp(12), dp(5))
        return t
    }

    private fun pintarChip(t: TextView, texto: String, cor: Int) {
        t.text = texto
        t.setTextColor(cor)
        t.background = fundoArredondado((cor and 0x00FFFFFF) or (0x26 shl 24), 20)
    }

    private fun linha(rotulo: String, chip: TextView): LinearLayout {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.HORIZONTAL
        l.gravity = Gravity.CENTER_VERTICAL
        l.setPadding(0, dp(6), 0, dp(6))
        l.addView(texto(rotulo, 15f, TEXTO), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        l.addView(chip)
        return l
    }

    @Suppress("DEPRECATION")
    private fun iconesClarosNasBarras() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                window.insetsController?.setSystemBarsAppearance(
                    0,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                )
            } else {
                var flags = window.decorView.systemUiVisibility
                flags = flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
                if (Build.VERSION.SDK_INT >= 26) flags = flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
                window.decorView.systemUiVisibility = flags
            }
        } catch (e: Exception) {
            // So muda a cor dos icones das barras; se falhar, o app segue normalmente
        }
    }
}
