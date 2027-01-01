package com.meuritmo.app.nativo

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.time.LocalDate

private val areas = listOf("ativ", "sono", "vitais", "mente", "nutri")
private val abasDaBarra = listOf("home", "trend", "conq", "perfil", "cfg")

private fun lerRegistros(dados: DadosNativos) =
    Registros(dados.objetoParaLeitura("imp"), dados.objetoParaLeitura("extra"), dados.estado(), dados.lista("exames"))

@Composable
internal fun TelaNativa(
    dados: DadosNativos, versao: Int, aviso: String, pausado: Boolean, sistema: Sistema,
    aoAtualizar: () -> Unit, somarAgua: (Int) -> Unit, barras: (Boolean, Int) -> Unit,
    lendoSaude: Boolean = false
) {
    val registros = remember(versao) { lerRegistros(dados) }
    val prefs = registros.prefs
    Unidades.distancia = prefs.distancia
    Unidades.peso = prefs.peso
    Unidades.energia = prefs.energia

    val contexto = LocalContext.current
    val movimentoDoSistema = remember(versao) { Settings.Global.getFloat(contexto.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f }
    val ligada = when (prefs.animacoes) {
        "on" -> true
        "off" -> false
        else -> movimentoDoSistema
    }
    val fisica = Fisica(ligada, prefs.fisicaTipo, prefs.fisicaZ, prefs.fisicaK)
    val escuro = when (prefs.tema) {
        "claro" -> false
        "escuro" -> true
        else -> isSystemInDarkTheme()
    }
    val cores = coresDoApp(escuro, ajusteDeCor(registros.estado))
    SideEffect { barras(escuro, cores.fundo.toArgb()) }

    val densidade = LocalDensity.current
    val ampliada = Density(densidade.density * prefs.tamanhoTela, densidade.fontScale * prefs.fonte / 100f)

    CompositionLocalProvider(
        LocalCores provides cores,
        LocalFisica provides fisica,
        LocalBrotoAnima provides (ligada && prefs.brotoAnima && !pausado),
        LocalDensity provides ampliada
    ) {
        if (pausado && prefs.borraFora) Box(Modifier.fillMaxSize().background(cores.fundo))
        else AberturaNativa(dados, registros, sistema, aoAtualizar) {
            Navegacao(dados, registros, aviso, sistema, aoAtualizar, somarAgua, lendoSaude)
        }
    }
}

@Composable
private fun Navegacao(
    dados: DadosNativos, registros: Registros, aviso: String, sistema: Sistema,
    aoAtualizar: () -> Unit, somarAgua: (Int) -> Unit, lendoSaude: Boolean
) {
    val cores = LocalCores.current
    val prefs = registros.prefs
    val idioma = Idioma.escolha
    var aba by rememberSaveable { mutableStateOf("home") }
    var area by rememberSaveable { mutableStateOf("") }
    var treinosAbertos by rememberSaveable { mutableStateOf(false) }
    var pilha by rememberSaveable { mutableStateOf("") }
    var dia by rememberSaveable { mutableStateOf(registros.ultimoDia) }
    var diaDoUltimo by rememberSaveable { mutableStateOf(registros.ultimoDia) }
    if (diaDoUltimo != registros.ultimoDia) {
        if (dia == diaDoUltimo) dia = registros.ultimoDia
        diaDoUltimo = registros.ultimoDia
    }
    var todoPeriodo by rememberSaveable { mutableStateOf(true) }
    var atividade by rememberSaveable { mutableStateOf("") }
    var barraVisivel by remember { mutableStateOf(true) }
    val sessaoBroto = remember { SessaoBroto() }
    val sub = pilha.split('>').last()

    val mudarEstado: ((JSONObject) -> Unit) -> Unit = { mudar ->
        dados.mudarEstado(mudar)
        aoAtualizar()
    }

    fun irParaAba(nova: String) {
        aba = nova
        area = ""
        pilha = ""
        treinosAbertos = false
        barraVisivel = true
        if (nova == "home") dia = registros.ultimoDia
    }

    fun abrirTreinos() {
        treinosAbertos = true
        val favorita = prefs.favorita
        atividade = when (favorita) {
            "Todas" -> ""
            "__recente" -> registros.treinos.firstOrNull()?.optString(1).orEmpty()
            else -> favorita
        }
    }

    fun ir(destino: String) {
        barraVisivel = true
        when {
            destino in areas -> {
                aba = "home"
                area = destino
                pilha = ""
                treinosAbertos = false
                if (destino == "ativ") dia = registros.ultimoDia
            }
            destino == "treinos" -> {
                aba = "home"
                area = "ativ"
                pilha = ""
                abrirTreinos()
            }
            destino in abasDaBarra -> irParaAba(destino)
            else -> pilha = if (pilha.isEmpty()) destino else "$pilha>$destino"
        }
    }

    fun voltar() {
        if (pilha.isNotEmpty()) pilha = pilha.substringBeforeLast('>', "")
        else if (treinosAbertos) treinosAbertos = false
        else irParaAba("home")
        barraVisivel = true
    }

    BackHandler(enabled = pilha.isNotEmpty() || treinosAbertos || area.isNotEmpty() || aba != "home") { voltar() }

    val treinos = remember(registros, dia, todoPeriodo, atividade) {
        registros.treinos.filter { (todoPeriodo || it.optString(0) == dia) && (atividade.isEmpty() || it.optString(1) == atividade) }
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

    val camadaDoConteudo = rememberGraphicsLayer()
    val camadaDoDesfoque = rememberGraphicsLayer()
    val vidro = remember(camadaDoConteudo, camadaDoDesfoque) { Vidro(camadaDoConteudo, camadaDoDesfoque) }

    BoxWithConstraints(Modifier.fillMaxSize().background(cores.fundo)) {
        val largura = maxWidth
        val altura = maxHeight
        val deitado = altura <= 500.dp && largura >= 560.dp
        val tablet = largura >= 740.dp && altura >= 600.dp
        val colunas = if (deitado || tablet) 2 else 1
        val colunasDoInicio = if (largura >= 700.dp) 4 else 2
        val escondida = prefs.escondeBarra && !barraVisivel
        val fisica = LocalFisica.current
        val descida by animateDpAsState(if (escondida && !deitado) 140.dp else 0.dp, fisica.padrao(), label = "esconder")
        val recuo by animateDpAsState(if (escondida && deitado) (-140).dp else 0.dp, fisica.padrao(), label = "recolher")

        CompositionLocalProvider(LocalColunas provides colunas) {
            // Cada aba recomeça do topo; voltar de uma subtela mantém o lugar da tela de baixo.
            val listaDaAba = key(aba, area, treinosAbertos) { rememberLazyListState() }
            val listaDaSub = key(sub) { rememberLazyListState() }
            val lista = if (sub.isEmpty()) listaDaAba else listaDaSub
            Box(Modifier.fillMaxSize().gravaParaVidro(vidro)) {
                Box(
                    Modifier.fillMaxSize().background(cores.fundo)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .nestedScroll(rolagemDaBarra),
                    contentAlignment = Alignment.TopCenter
                ) {
                    key(idioma, aba, area, treinosAbertos, sub) {
                        if (sub == "boasvindas") TelaBoasVindas(dados, registros, aoAtualizar, ::voltar)
                        else LazyColumn(
                            Modifier.widthIn(max = if (treinosAbertos) 720.dp else 1100.dp).fillMaxSize().padding(start = if (deitado) 92.dp else 0.dp),
                            state = lista,
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 20.dp, bottom = if (deitado) 32.dp else 124.dp)
                        ) {
                            item {
                                Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                                    if (sub.isNotEmpty()) SubTela(sub, registros, sistema, dia, { dia = it }, ::voltar, ::ir, mudarEstado, dados, lendoSaude, aviso, aoAtualizar, sessaoBroto, somarAgua)
                                    else TelaDaAba(
                                        aba, area, registros, sistema, dia, { dia = it }, treinosAbertos,
                                        { if (it) abrirTreinos() else treinosAbertos = false }, todoPeriodo, { todoPeriodo = it },
                                        atividade, { atividade = it }, treinos.size, colunasDoInicio, ::ir, somarAgua, mudarEstado, dados
                                    )
                                    if (aviso.isNotEmpty() && !lendoSaude && sub != "cfg/conexao") Texto(aviso, Letra.nota, cores.suave, Modifier.padding(start = 4.dp, top = 8.dp), linhas = 3)
                                }
                            }
                            if (area == "ativ" && treinosAbertos && sub.isEmpty()) itemsIndexed(treinos) { i, treino ->
                                val mes = treino.optString(0).take(7)
                                val primeiro = i == 0 || treinos[i - 1].optString(0).take(7) != mes
                                val ultimo = i == treinos.lastIndex || treinos[i + 1].optString(0).take(7) != mes
                                LinhaDeTreino(treino, if (primeiro) mesAno(treino.optString(0)) else null, primeiro, ultimo)
                            }
                        }
                    }
                }
            }
            val rolagem = { lista.firstVisibleItemIndex * 10000 + lista.firstVisibleItemScrollOffset }
            if (sub == "boasvindas") Unit
            else if (deitado) Box(
                Modifier.align(Alignment.CenterStart).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
                    .padding(start = 10.dp, top = 6.dp, bottom = 6.dp).offset(x = recuo)
            ) {
                Barra(aba, prefs.barra, true, vidro, rolagem, Modifier, ::irParaAba)
            } else Box(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 8.dp, end = 8.dp, bottom = 16.dp).offset(y = descida)
            ) {
                Barra(aba, prefs.barra, false, vidro, rolagem, Modifier, ::irParaAba)
            }
        }
    }
}

@Composable
private fun SubTela(
    sub: String, registros: Registros, sistema: Sistema, dia: String, mudarDia: (String) -> Unit,
    voltar: () -> Unit, ir: (String) -> Unit, mudarEstado: ((JSONObject) -> Unit) -> Unit,
    dados: DadosNativos, lendoSaude: Boolean, andamento: String, aoAtualizar: () -> Unit,
    sessaoBroto: SessaoBroto, somarAgua: (Int) -> Unit
) {
    when {
        sub == "broto" -> TelaBroto(registros, dados, sessaoBroto, voltar)
        sub == "agua" -> TelaHidratacao(registros, voltar, somarAgua, mudarEstado)
        sub == "widgets" -> EditorDeWidgets(registros, mudarEstado, voltar)
        sub == "pessoais" -> TelaPessoais(registros, dados, sistema, voltar, mudarEstado, aoAtualizar)
        sub == "conquistas" -> TelaConquistas(registros, voltar)
        sub == "saude" -> TelaSaude(registros, voltar, mudarEstado)
        sub == "exames" -> TelaExames(registros, dados, voltar, aoAtualizar)
        sub == "pai" -> TelaPai(registros, dia, mudarDia, voltar)
        sub == "respiracao" -> TelaRespiracao(registros, dia, mudarDia, voltar)
        sub == "regularidade" -> TelaRegularidade(registros, dia, voltar)
        sub == "energia" -> TelaEnergia(registros, dia, mudarDia, voltar)
        sub == "carga" -> TelaCarga(registros, dia, mudarDia, voltar)
        sub == "estresse" -> TelaEstresse(registros, dia, mudarDia, voltar)
        sub == "mente/humor" -> TelaHumor(registros, dia, voltar, ir, mudarEstado)
        sub == "mente/resp" -> TelaExercicios(registros, dia, voltar, ir, mudarEstado)
        sub == "mente/livre" -> TelaRitmoLivre(registros, voltar, ir, mudarEstado)
        sub.startsWith("mente/player/") -> TelaRespirar(registros, dia, sub.removePrefix("mente/player/"), voltar, mudarEstado)
        sub.startsWith("cfg/") -> PaginaDeAjuste(sub.removePrefix("cfg/"), registros, sistema, voltar, mudarEstado, ir, lendoSaude, andamento, dados, aoAtualizar)
        else -> Aviso(t("Esta tela ainda abre no ícone Meu Ritmo."))
    }
}

@Composable
private fun TelaDaAba(
    aba: String, area: String, registros: Registros, sistema: Sistema, dia: String, mudarDia: (String) -> Unit,
    treinosAbertos: Boolean, abrirTreinos: (Boolean) -> Unit, todoPeriodo: Boolean, mudarPeriodo: (Boolean) -> Unit,
    atividade: String, mudarAtividade: (String) -> Unit, quantosTreinos: Int, colunasDoInicio: Int,
    ir: (String) -> Unit, somarAgua: (Int) -> Unit, mudarEstado: ((JSONObject) -> Unit) -> Unit,
    dados: DadosNativos
) {
    if (area.isNotEmpty() || aba == "home") Areas(area.ifEmpty { null }) { ir(it) }
    when {
        area == "ativ" -> Atividade(registros, dia, mudarDia, treinosAbertos, abrirTreinos, todoPeriodo, mudarPeriodo, atividade, mudarAtividade, quantosTreinos, ir)
        area == "sono" -> TelaSono(registros, dia, mudarDia, ir, mudarEstado)
        area == "vitais" -> Vitais(registros, dia, mudarDia, ir)
        area == "mente" -> Mente(registros, dia, mudarDia, ir, mudarEstado)
        area == "nutri" -> Nutricao(registros, dia, somarAgua, mudarEstado, ir)
        aba == "perfil" -> Perfil(registros, dados, ir)
        aba == "cfg" -> Ajustes(ir)
        aba == "trend" -> TelaTendencias(registros)
        aba == "conq" -> TelaMetas(registros, dia, mudarDia) { ir("cfg/metas") }
        else -> Resumo(registros, colunasDoInicio, ir, { ir("widgets") }) { ir("broto") }
    }
}
