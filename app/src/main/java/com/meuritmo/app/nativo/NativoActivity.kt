package com.meuritmo.app.nativo

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.meuritmo.app.BuildConfig
import com.meuritmo.app.SaudeConnect
import org.json.JSONArray
import org.json.JSONObject
import org.woheller69.freeDroidWarn.FreeDroidWarn
import java.time.LocalDate

class NativoActivity : ComponentActivity() {
    private lateinit var dados: DadosNativos
    private lateinit var pedirSaude: ActivityResultLauncher<Set<String>>
    private var aoPermitir: (() -> Unit)? = null
    private var recarregar: (() -> Unit)? = null
    private var progresso: ((String) -> Unit)? = null
    private var lendo = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FreeDroidWarn.showWarningOnUpgrade(this, BuildConfig.VERSION_CODE)
        Idioma.iniciar(this)
        val escuro = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val fundo = if (escuro) 0xFF141218.toInt() else 0xFFFEF7FF.toInt()
        window.statusBarColor = fundo
        window.navigationBarColor = fundo
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !escuro
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = !escuro
        dados = DadosNativos(this)
        pedirSaude = registerForActivityResult(SaudeConnect.contrato()) {
            aoPermitir?.invoke()
            aoPermitir = null
        }
        setContent {
            TelaNativa(
                dados = dados,
                escuro = isSystemInDarkTheme(),
                ligar = { recarrega, aviso ->
                    recarregar = recarrega
                    progresso = aviso
                },
                ler = { pedirLeitura() },
                mudarIdioma = { Idioma.definir(this, it) }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        recarregar?.invoke()
    }

    private fun pedirLeitura() {
        if (lendo) return
        Thread {
            val estado = try { JSONObject(SaudeConnect(this).estadoBloqueante()) } catch (_: Exception) { JSONObject() }
            if (estado.optString("disponivel") != "sim") {
                runOnUiThread { progresso?.invoke(t("A Conexão Saúde não está disponível neste aparelho.")) }
                return@Thread
            }
            val concedidas = mutableSetOf<String>()
            val lista = estado.optJSONArray("permissoes") ?: JSONArray()
            for (i in 0 until lista.length()) concedidas.add(lista.optString(i))
            val falta = SaudeConnect.permissoes(this).any { it !in concedidas }
            runOnUiThread {
                if (falta) {
                    aoPermitir = { iniciarLeitura() }
                    try { pedirSaude.launch(SaudeConnect.permissoes(this)) }
                    catch (_: Exception) {
                        try { pedirSaude.launch(SaudeConnect.SO_DADOS) }
                        catch (_: Exception) { progresso?.invoke(t("Não consegui abrir as permissões da Conexão Saúde.")) }
                    }
                } else iniciarLeitura()
            }
        }.start()
    }

    private fun iniciarLeitura() {
        if (lendo) return
        lendo = true
        progresso?.invoke(t("Procurando o início do histórico…"))
        Thread {
            val saude = SaudeConnect(this)
            saude.definirAndamento { msg -> runOnUiThread { progresso?.invoke(traduzirAndamento(msg)) } }
            saude.definirParcial { json ->
                val aviso = dados.aplicarLeitura(json)
                runOnUiThread {
                    progresso?.invoke(aviso)
                    recarregar?.invoke()
                }
            }
            val json = try { saude.lerBloqueante() } catch (_: Throwable) {
                "{\"erro\":\"Não consegui ler a Conexão Saúde.\"}"
            }
            val aviso = dados.aplicarLeitura(json)
            runOnUiThread {
                lendo = false
                progresso?.invoke(aviso)
                recarregar?.invoke()
            }
        }.start()
    }
}

@Composable
private fun TelaNativa(dados: DadosNativos, escuro: Boolean, ligar: (() -> Unit, (String) -> Unit) -> Unit, ler: () -> Unit, mudarIdioma: (String) -> Unit) {
    val idioma = Idioma.escolha
    val cores = if (escuro) coresEscuras else coresClaras
    var aba by remember { mutableStateOf("home") }
    var area by remember { mutableStateOf<String?>(null) }
    var treinosAbertos by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf("") }
    var imp by remember { mutableStateOf(dados.objeto("imp")) }
    var extra by remember { mutableStateOf(dados.objeto("extra")) }
    var estado by remember { mutableStateOf(dados.estado()) }
    var dia by remember { mutableStateOf(diaInicial(dados.objeto("imp"))) }
    var todoPeriodo by remember { mutableStateOf(true) }
    var barraVisivel by remember { mutableStateOf(true) }
    fun recarregar() {
        imp = dados.objeto("imp")
        extra = dados.objeto("extra")
        estado = dados.estado()
        if (DadosNativos.dias(imp, "steps").none { it == dia }) dia = diaInicial(imp)
    }
    ligar({ recarregar() }, { aviso = it })
    fun ir(novaAba: String, novaArea: String? = null) {
        aba = novaAba
        area = novaArea
        treinosAbertos = false
        barraVisivel = true
    }
    BackHandler(enabled = area != null || aba != "home") { ir("home") }
    val registros = remember(imp, extra, estado) { Registros(imp, extra, estado) }
    val dias = remember(imp) { DadosNativos.dias(imp, "steps") }
    val treinos = remember(registros, dia, todoPeriodo) {
        registros.treinos.filter { todoPeriodo || it.optString(0) == dia }
    }
    val rolagemDaBarra = remember {
        object : NestedScrollConnection {
            var acumulado = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y * acumulado < 0) acumulado = 0f
                acumulado += consumed.y
                if (acumulado < -24f) barraVisivel = false
                else if (acumulado > 24f || available.y > 0f) barraVisivel = true
                return Offset.Zero
            }
        }
    }
    val descida by animateDpAsState(if (barraVisivel) 0.dp else 140.dp, label = "esconder")

    CompositionLocalProvider(LocalCores provides cores) {
        Box(Modifier.fillMaxSize().background(cores.fundo).statusBarsPadding().nestedScroll(rolagemDaBarra)) {
            key(idioma, aba, area, treinosAbertos) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 20.dp, bottom = 108.dp)
                ) {
                    item {
                        Column(Modifier.fillMaxWidth()) {
                            if (aviso.isNotEmpty()) {
                                Texto(aviso, Letra.nota, cores.suave, Modifier.padding(start = 4.dp, bottom = 8.dp), linhas = 1)
                            }
                            val atual = area
                            if (atual != null || aba == "home") Areas(atual) { ir("home", it) }
                            when {
                                atual == "ativ" -> {
                                    Segmento(treinosAbertos) { treinosAbertos = it }
                                    Titulo(if (treinosAbertos) t("Treinos") else t("Atividade diária"))
                                    SeletorDia(dia, dias) { dia = it }
                                    if (treinosAbertos) TopoDosTreinos(registros, dia, todoPeriodo, treinos.size) { todoPeriodo = it }
                                    else AtividadeDoDia(registros, dia) { treinosAbertos = true }
                                }
                                atual == "sono" -> {
                                    Titulo(t("Sono"))
                                    SeletorDia(dia, dias) { dia = it }
                                    Sono(registros, dia)
                                }
                                atual == "vitais" -> {
                                    Titulo(t("Informações Vitais"))
                                    SeletorDia(dia, dias) { dia = it }
                                    Vitais(registros, dia)
                                }
                                atual == "mente" -> {
                                    Titulo(t("Consciência Plena"))
                                    Aviso(t("Os registros de atenção plena continuam no ícone Meu Ritmo."))
                                }
                                atual == "nutri" -> {
                                    Titulo(t("Nutrição"))
                                    Nutricao(registros, dia) { dados.somarAgua(LocalDate.now().toString(), it); recarregar() }
                                }
                                aba == "perfil" -> Perfil(registros)
                                aba == "cfg" -> Ajustes(registros, ler, mudarIdioma)
                                aba == "trend" -> {
                                    Titulo(t("Tendências"))
                                    Aviso(t("Esta tela ainda abre no ícone Meu Ritmo."))
                                }
                                aba == "conq" -> {
                                    Titulo(t("Metas"))
                                    Aviso(t("Esta tela ainda abre no ícone Meu Ritmo."))
                                }
                                else -> Resumo(registros, diaInicial(imp)) { ir("home", it) }
                            }
                        }
                    }
                    if (area == "ativ" && treinosAbertos) {
                        itemsIndexed(treinos) { i, treino ->
                            val mes = treino.optString(0).take(7)
                            val primeiro = i == 0 || treinos[i - 1].optString(0).take(7) != mes
                            val ultimo = i == treinos.lastIndex || treinos[i + 1].optString(0).take(7) != mes
                            LinhaDeTreino(treino, if (primeiro) mesAno(treino.optString(0)) else null, primeiro, ultimo)
                        }
                    }
                }
            }
            Barra(aba, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp).offset(y = descida)) { ir(it) }
        }
    }
}

private fun diaInicial(imp: JSONObject): String = DadosNativos.dias(imp, "steps").lastOrNull() ?: LocalDate.now().toString()
