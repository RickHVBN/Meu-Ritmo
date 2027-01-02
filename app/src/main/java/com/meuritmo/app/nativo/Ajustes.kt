package com.meuritmo.app.nativo

import android.app.TimePickerDialog
import android.text.format.Formatter
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.meuritmo.app.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** O que os Ajustes precisam pedir ao Android. */
internal interface Sistema {
    fun lerSaude()
    fun gerirSaude()
    fun estadoDaSaude(resposta: (JSONObject) -> Unit)
    fun abrirNoApp(tela: String)
    fun lembretes(): JSONObject
    fun salvarLembretes(ajustes: JSONObject)
    fun categoriasDeNotificacao()
    fun notificacoesAoVivo()
    fun baixarBackup()
    fun baixarTexto(nome: String, texto: String)
    fun restaurarBackup()
    fun mudarIdioma(codigo: String)
    fun tamanhoDosArquivos(): Long
    fun escolherArquivo(tipos: Array<String>, resposta: (android.net.Uri?, String) -> Unit)
    fun version(): String = BuildConfig.VERSION_NAME
    fun fecharApp()
    fun pedirBackupEDepois(depois: () -> Unit)
}

private data class Pagina(val id: String, val icone: String, val titulo: String, val descricao: String)

private val gruposDeAjustes = listOf(
    "Aparência" to listOf(
        Pagina("aparencia", Simbolos.PALETTE, "Temas", "Modo claro/escuro e tamanho do texto"),
        Pagina("personalizacao", Simbolos.TUNE, "Personalização", "Tela, barra e preferências visuais"),
        Pagina("animacoes", Simbolos.ANIMATION, "Animações", "Movimento, velocidade e prévia"),
        Pagina("idioma", Simbolos.TRANSLATE, "Idioma", "Seguir o celular, Português, English ou Español")
    ),
    "Saúde e metas" to listOf(
        Pagina("metas", Simbolos.TARGET, "Metas diárias", "Passos, sono, minutos e calorias"),
        Pagina("saude", Simbolos.FAVORITE, "Informações de saúde", "Tipo sanguíneo, alergias, hábitos e contato"),
        Pagina("corpo", Simbolos.ACCESSIBILITY_NEW, "Perfil corporal", "Coração e metabolismo"),
        Pagina("recup", Simbolos.SONO, "Recuperação", "Horário da noite e alertas de batimentos"),
        Pagina("fav", Simbolos.STAR, "Atividade favorita", "Filtro que abre primeiro em Treinos")
    ),
    "Início e Broto" to listOf(
        Pagina("broto", Simbolos.SENTIMENT_SATISFIED, "Broto", "Ativar, sugestões e o que ele lê"),
        Pagina("privacidade", Simbolos.LOCK, "Privacidade", "O que aparece no Início")
    ),
    "Seus dados" to listOf(
        Pagina("conexao", Simbolos.MONITOR_HEART, "Conexão Saúde", "Ler passos, sono, coração e peso"),
        Pagina("dados", Simbolos.DOWNLOAD, "Importar dados", "Samsung Health, Xiaomi e OpenVitals"),
        Pagina("backup", Simbolos.CLOUD_UPLOAD, "Backup do app", "Salvar e restaurar"),
        Pagina("armaz", Simbolos.DATABASE, "Armazenamento e dados", "Espaço usado, registros e apagar dados")
    ),
    "Geral" to listOf(
        Pagina("lembretes", Simbolos.NOTIFICATIONS, "Notificações", "Lembretes e categorias do Android"),
        Pagina("unid", Simbolos.STRAIGHTEN, "Unidades de medida", "Distância, peso e energia"),
        Pagina("versao", Simbolos.INFO, "Sobre o app", "Versão e novidades")
    )
)

@Composable
internal fun Ajustes(abrir: (String) -> Unit) {
    val cores = LocalCores.current
    val tons = listOf(cores.tingido(cores.bom, 0.3f), cores.tingido(cores.atencao, 0.3f), cores.tingido(cores.terciario, 0.3f), cores.circuloConexao, cores.tingido(cores.bom, 0.3f))
    Colunas {
        Inteira { Titulo(t("Ajustes")) }
        gruposDeAjustes.forEachIndexed { g, (grupo, paginas) ->
            Bloco {
                Secao(t(grupo))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    paginas.forEachIndexed { i, p ->
                        ItemLista(p.icone, tons[g], t(p.titulo), t(p.descricao), cantoDeGrupo(i, paginas.size, 20.dp, 4.dp)) {
                            abrir(if (p.id == "saude") "saude" else "cfg/${p.id}")
                        }
                    }
                }
            }
        }
    }
}

private fun tituloDe(id: String) = when (id) {
    "politicas" -> "Política e licença"
    "termos" -> "Termos e privacidade"
    else -> gruposDeAjustes.flatMap { it.second }.firstOrNull { it.id == id }?.titulo ?: "Ajustes"
}

@Composable
internal fun PaginaDeAjuste(
    id: String, registros: Registros, sistema: Sistema, voltar: () -> Unit,
    mudarEstado: ((JSONObject) -> Unit) -> Unit, ir: (String) -> Unit,
    lendoSaude: Boolean = false, andamentoSaude: String = "", dados: DadosNativos? = null,
    aoImportar: () -> Unit = {}
) {
    var anterior by remember(id) { mutableStateOf<String?>(null) }
    var salvo by remember(id) { mutableStateOf(false) }
    val mudarComAviso: ((JSONObject) -> Unit) -> Unit = { mudar ->
        if (dados != null) anterior = dados.estado().toString()
        mudarEstado(mudar)
        salvo = dados != null
    }
    Colunas(colunas = 1) {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t(tituloDe(id)))
        }
        Bloco {
            when (id) {
                "aparencia" -> Temas(registros, mudarComAviso, ir)
                "personalizacao" -> Personalizacao(registros, mudarComAviso)
                "animacoes" -> Animacoes(registros, mudarComAviso)
                "idioma" -> Opcoes(listOf("sistema" to t("Seguir o celular"), "pt" to t("Português"), "en" to "English", "es" to "Español"), Idioma.escolha) { sistema.mudarIdioma(it) }
                "metas" -> Metas(registros, mudarComAviso)
                "corpo" -> PerfilCorporal(registros, mudarComAviso)
                "recup" -> Recuperacao(registros, mudarComAviso)
                "fav" -> Favorita(registros, mudarComAviso)
                "broto" -> AjustesDoBroto(registros, mudarComAviso, ir)
                "privacidade" -> Privacidade(registros, mudarComAviso, ir)
                "conexao" -> Conexao(registros, sistema, mudarComAviso, lendoSaude, andamentoSaude)
                "dados" -> if (dados != null) ImportarDados(dados, sistema, aoImportar) else Importar(sistema)
                "backup" -> Backup(sistema)
                "armaz" -> if (dados != null) Armazenamento(registros, dados, sistema, aoImportar) else Armazenamento(registros, null, sistema, aoImportar)
                "lembretes" -> Notificacoes(registros, sistema, mudarComAviso)
                "unid" -> UnidadesDeMedida(registros, mudarComAviso)
                "versao" -> Sobre(sistema) { ir("cfg/politicas") }
                "politicas" -> PoliticaELicenca()
                "termos" -> TermosAceitos()
                else -> ir("cfg")
            }
        }
        if (salvo && dados != null && anterior != null) Inteira {
            val cores = LocalCores.current
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp)).background(cores.texto).padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Texto(t("Alteração salva"), Letra.apoio, cores.fundo)
                Texto(t("Desfazer"), Letra.botao, cores.fundo, Modifier.clickable {
                    val copia = anterior ?: return@clickable
                    dados.gravarEstado(JSONObject(copia))
                    salvo = false
                    aoImportar()
                }.padding(horizontal = 12.dp, vertical = 10.dp))
            }
        }
    }
}

private fun JSONObject.grupo(nome: String) = optJSONObject(nome) ?: JSONObject()

private fun mudarGrupo(mudarEstado: ((JSONObject) -> Unit) -> Unit, grupo: String, chave: String, valor: Any) = mudarEstado { e ->
    val g = e.grupo(grupo)
    g.put(chave, valor)
    e.put(grupo, g)
}

@Composable
private fun Temas(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit, ir: (String) -> Unit) {
    val prefs = registros.prefs
    val ajuste = ajusteDeCor(registros.estado)
    val escuro = LocalCores.current.fundo.luminance() < 0.5f
    Secao(t("Tema"))
    Opcoes(listOf("auto" to t("Automático (do aparelho)"), "claro" to t("Claro"), "escuro" to t("Escuro")), prefs.tema) {
        mudarGrupo(mudarEstado, "visual", "tema", it)
    }
    Secao(t("Tamanho do texto"))
    Opcoes(listOf("90" to t("Menor"), "100" to t("Normal"), "115" to t("Maior")), prefs.fonte.toString()) { v -> mudarEstado { it.put("fonte", v.toInt()) } }
    PaletaDeCores(ajuste, escuro) { novo -> mudarEstado { gravarAjusteDeCor(it, novo) } }
    Espaco()
    BotaoTonal(t("Abrir a tela de boas-vindas"), Modifier.fillMaxWidth()) { ir("boasvindas") }
}

@Composable
private fun Personalizacao(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val prefs = registros.prefs
    Secao(t("Tamanho do texto"))
    Opcoes(listOf("1.0" to t("Normal"), "1.1" to t("Grande"), "1.2" to t("Muito grande")), "%.1f".format(java.util.Locale.US, prefs.tamanhoTela)) {
        mudarGrupo(mudarEstado, "visual", "texto", it.toDouble())
    }
    Secao(t("Gestos"))
    Chave(t("Deslizar para voltar"), t("Deslize para a direita nas telas internas."), prefs.gestoVoltar, RoundedCornerShape(20.dp)) { ligado ->
        mudarGrupo(mudarEstado, "visual", "gesto", ligado)
    }
    Secao(t("Barra de navegação"))
    Opcoes(listOf("icones" to t("Só ícones"), "ambos" to t("Nome na aba ativa"), "nomes" to t("Só nomes (desliza para o lado)")), prefs.barra) { v -> mudarEstado { it.put("barra", v) } }
    Secao(t("Ao rolar a tela"))
    Opcoes(listOf("0" to t("Manter a barra visível"), "1" to t("Esconder ao descer, mostrar ao subir")), if (prefs.escondeBarra) "1" else "0") { v ->
        mudarEstado { it.put("navEsconde", v.toInt()) }
    }
    Secao(t("Atualização dos widgets"))
    val intervalo = registros.estado.opt("motorWidgets")?.toString()?.toIntOrNull()?.takeIf { it == 30 || it == 60 || it == 300 } ?: 30
    Opcoes(listOf("30" to t("A cada 30 segundos"), "60" to t("A cada 1 minuto"), "300" to t("A cada 5 minutos")), intervalo.toString()) { v ->
        mudarEstado { it.put("motorWidgets", v.toInt()) }
    }
    Paragrafo(t("O Resumo atualiza os cartões quando entra dado novo, no intervalo escolhido. Se nenhum dado novo entrou, a atualização para e só volta quando entrar algo novo."))
    val ritmo = when (intervalo) {
        60 -> t("1 minuto")
        300 -> t("5 minutos")
        else -> t("30 segundos")
    }
    Paragrafo(t("Conferindo a cada %s.", ritmo))
}

@Composable
private fun Animacoes(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val cores = LocalCores.current
    val prefs = registros.prefs
    val fisica = LocalFisica.current
    Secao(t("Prévia"))
    var repetir by remember { mutableIntStateOf(0) }
    val p = remember { Animatable(1f) }
    LaunchedEffect(repetir, fisica) {
        p.snapTo(0f)
        p.animateTo(1f, fisica.padrao())
    }
    Cartao(abrir = { repetir++ }) {
        Box(Modifier.fillMaxWidth().height(96.dp).background(cores.alto, RoundedCornerShape(20.dp)), contentAlignment = Alignment.CenterEnd) {
            Forma(FormaM3.Cookie9, cores.primario, Modifier.offset(x = (-240 * (1 - p.value)).dp - 12.dp).size(56.dp))
        }
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Texto(
                t(if (!fisica.ligada) "Sem movimento" else if (prefs.fisicaTipo == "pad") "Firme e rápida" else if (prefs.fisicaTipo == "meu") "Do seu jeito" else "Com quique"),
                Letra.cartao, modifier = Modifier.weight(1f)
            )
            BotaoTonal(t("Repetir"), preenchido = true) { repetir++ }
        }
    }
    Secao(t("Quando animar"))
    Opcoes(listOf("auto" to t("Automático"), "on" to t("Ativadas"), "off" to t("Desativadas")), prefs.animacoes) { v -> mudarEstado { it.put("anim", v) } }
    Secao(t("Tipo de movimento"))
    Opcoes(
        listOf("exp" to t("Expressiva"), "pad" to t("Padrão"), "meu" to t("Minha")), prefs.fisicaTipo,
        mapOf("exp" to t("Com quique, do Material 3"), "pad" to t("Firme e rápida"), "meu" to t("Você ajusta"))
    ) { mudarGrupo(mudarEstado, "fisica", "esq", it) }
    if (prefs.fisicaTipo == "meu") Cartao {
        listOf(Triple("Quique", "z", 2 - prefs.fisicaZ), Triple("Velocidade", "k", prefs.fisicaK)).forEach { (nome, chave, valor) ->
            var v by remember(valor) { mutableStateOf(valor) }
            Texto(t(nome), Letra.botao)
            Slider(
                v, { v = it }, valueRange = if (chave == "z") 0.5f..1.5f else 0.4f..2f,
                onValueChangeFinished = { mudarGrupo(mudarEstado, "fisica", chave, if (chave == "z") 2.0 - v else v.toDouble()) },
                colors = SliderDefaults.colors(thumbColor = cores.primario, activeTrackColor = cores.primario, inactiveTrackColor = cores.recipiente)
            )
        }
    }
}

@Composable
private fun Metas(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val cores = LocalCores.current
    val minimos = mapOf("sleep" to 4.0, "steps" to 1000.0, "min" to 10.0, "kcal" to 100.0)
    val icones = mapOf("steps" to Simbolos.FOOTPRINT, "sleep" to Simbolos.SONO, "min" to Simbolos.TIMER, "kcal" to Simbolos.LOCAL_FIRE_DEPARTMENT)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        metasDiarias.forEachIndexed { i, m ->
            val v = registros.meta(m.chave)
            Column(Modifier.fillMaxWidth().clip(cantoDeGrupo(i, metasDiarias.size, 20.dp, 4.dp)).background(cores.cartao).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(48.dp).background(cores.primario, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        Simbolo(icones.getValue(m.chave), cores.sobrePrimario, 24.dp)
                    }
                    Texto(t("%s por dia", t(m.nome)), Letra.botao)
                }
                val unidade = if (m.chave == "kcal") "kcal" else t(m.unidade)
                fun gravar(novo: Double) = mudarGrupo(mudarEstado, "goal", m.chave, if (m.casas == 0) novo.roundToInt() else novo)
                Passo("${numFixo(v, m.casas)} $unidade", t(m.nome), { gravar(maxOf(minimos.getValue(m.chave), v - m.passo)) }, { gravar(v + m.passo) })
            }
        }
    }
    Paragrafo(t("As alterações ficam salvas neste aparelho."))
}

@Composable
private fun PerfilCorporal(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val cores = LocalCores.current
    val peso = registros.serie("weight").lastEntry()?.value
    val altura = registros.altura()
    val idade = registros.idade()
    val sexo = registros.campo("sexo")
    val basal = if (peso != null && altura != null && idade != null && sexo.isNotEmpty())
        (10 * peso + 6.25 * altura - 5 * idade + if (registros.feminino()) -161 else 5).roundToInt() else null
    Cartao(cor = cores.recipiente) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            SeloDeForma(FormaM3.Cookie9, cores.primario, 72.dp) { Simbolo(Simbolos.LOCAL_FIRE_DEPARTMENT, cores.sobrePrimario, 32.dp) }
            Texto("${basal?.let { num(Unidades.kcal(it.toDouble())) } ?: "–"} ${Unidades.uKcal}", Letra.numero(36f), modifier = Modifier.padding(top = 8.dp))
            Texto(t("Taxa metabólica basal"), Letra.cartao)
            Texto(t("Estimativa de Mifflin-St Jeor com peso, altura, idade e sexo do Perfil."), Letra.apoio, cores.suave, alinhar = TextAlign.Center)
        }
    }
    Secao(t("Frequência cardíaca"))
    val repouso = registros.calc.referencia.lastEntry()?.value?.first
    Cartao {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Campo(t("Em repouso (bpm)"), registros.campo("fcrep"), "", repouso?.toString() ?: t("automática"), KeyboardType.Number) { v ->
                if (v.isEmpty() || v.toIntOrNull() in 30..120) mudarEstado(registros.perfilDoEstado { it.put("fcrep", v) })
            }
            Campo(t("Máxima (bpm)"), registros.campo("fcmax"), "", idade?.let { (208 - 0.7 * it).roundToInt().toString() } ?: t("automática"), KeyboardType.Number) { v ->
                if (v.isEmpty() || v.toIntOrNull() in 120..230) mudarEstado(registros.perfilDoEstado { it.put("fcmax", v) })
            }
        }
    }
    Paragrafo(t("Vazio usa o valor automático."))
}

@Composable
private fun Recuperacao(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val cores = LocalCores.current
    val prefs = registros.prefs
    data class Ajuste(val chave: String, val titulo: String, val descricao: String, val valor: Int, val min: Int, val max: Int, val passo: Int)
    val ajustes = listOf(
        Ajuste("ini", "A noite começa às", "O sono iniciado a partir desta hora conta como noite.", prefs.noiteInicio, 12, 23, 1),
        Ajuste("fim", "A noite termina às", "O sono iniciado depois desta hora, até a noite começar, conta como cochilo.", prefs.noiteFim, 1, 11, 1),
        Ajuste("alta", "Alerta de batimentos altos", "Aviso quando a frequência em repouso passar deste valor.", prefs.alertaAlto, 80, 160, 5),
        Ajuste("baixa", "Alerta de batimentos baixos", "Aviso quando a frequência em repouso ficar abaixo deste valor.", prefs.alertaBaixo, 30, 70, 5)
    )
    ajustes.forEachIndexed { i, a ->
        if (i == 0) Secao(t("Janela da noite"))
        if (i == 2) Secao(t("Alertas em repouso"))
        Column(Modifier.padding(bottom = 3.dp).fillMaxWidth().clip(cantoDeGrupo(i % 2, 2, 20.dp, 4.dp)).background(cores.cartao).padding(16.dp)) {
            Texto(t(a.titulo), Letra.botao)
            Texto(t(a.descricao), Letra.nota, cores.suave)
            val texto = if (a.chave == "ini" || a.chave == "fim") "%02d:00".format(a.valor) else "${a.valor} bpm"
            fun gravar(v: Int) = mudarGrupo(mudarEstado, "recup", a.chave, v.coerceIn(a.min, a.max))
            Passo(texto, t(a.titulo), { gravar(a.valor - a.passo) }, { gravar(a.valor + a.passo) })
        }
    }
}

@Composable
private fun Favorita(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val nomes = registros.treinos.map { it.optString(1) }.distinct().sorted()
    Opcoes(
        listOf("Todas" to t("Todas as atividades"), "__recente" to t("A mais recente")) + nomes.map { it to it },
        registros.prefs.favorita
    ) { v -> mudarEstado { it.put("fav", v) } }
}

@Composable
private fun AjustesDoBroto(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val prefs = registros.prefs
    val humores = listOf("neutro" to "Neutro", "feliz" to "Feliz", "calmo" to "Calmo", "sono" to "Com sono", "alerta" to "Alerta", "coach" to "Treinador", "medita" to "Meditando")
    var humor by remember { mutableIntStateOf(0) }
    val anima = LocalBrotoAnima.current
    LaunchedEffect(anima) {
        while (anima) {
            kotlinx.coroutines.delay(2400)
            humor = (humor + 1) % humores.size
        }
    }
    fun alterna(chave: String) = mudarGrupo(mudarEstado, "brotoCfg", chave, !prefs.brotoMarcado(chave))
    Cartao(cor = cores.recipiente, forma = RoundedCornerShape(32.dp, 32.dp, 16.dp, 32.dp)) {
        Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Broto(humores[humor].first, 104.dp)
                Texto(t(humores[humor].second), Letra(12f, 16f, 700), modifier = Modifier.padding(top = 6.dp))
            }
            Column {
                Texto(t("Agente local"), Letra(24f, 32f, 800, 125f, 100f))
                Texto(t("Roda neste aparelho"), Letra.apoio, cores.suave)
            }
        }
        Chave(t("Ativar o Broto"), t("Liga ou desliga o mascote no app todo"), prefs.brotoAtivo, RoundedCornerShape(999.dp)) { alterna("ativo") }
    }
    val itens = listOf(
        Triple("dia", Simbolos.BROTO_DIA, "Cartão do dia" to "O Broto conta seu dia; desligado, fica o resumo simples"),
        Triple("sono", Simbolos.BROTO_SONO, "Sugestões no sono" to "Cartão com dicas na tela de Sono"),
        Triple("tend", Simbolos.BROTO_TEND, "Tendências" to "Explica melhora e piora na tela de Tendências"),
        Triple("rec", Simbolos.BROTO_REC, "Recordes" to "Comenta os recordes na tela de Metas"),
        Triple("sem", Simbolos.BROTO_SEM, "Semana e padrões" to "Entram no Broto do topo de Tendências")
    )
    val ligados = itens.count { prefs.brotoAtivo && prefs.brotoMarcado(it.first) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Secao(t("Onde ele aparece"), Modifier.weight(1f))
        Texto(t("%d de 5 ligados", ligados), Letra.nota, cores.suave)
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        itens.forEachIndexed { i, (chave, icone, textos) ->
            Chave(t(textos.first), t(textos.second), prefs.brotoAtivo && prefs.brotoMarcado(chave), cantoDeGrupo(i, itens.size, 28.dp, 4.dp), icone, prefs.brotoAtivo) { alterna(chave) }
        }
    }
    Secao(t("Jeito dele"))
    Cartao {
        Texto(t("Tom das falas"), Letra.botao)
        val tons = listOf("acolhedor" to "Acolhedor", "direto" to "Direto")
        Segmento(tons.map { t(it.second) }, tons.indexOfFirst { it.first == prefs.brotoTom }, Modifier.padding(top = 10.dp), 56.dp) {
            mudarGrupo(mudarEstado, "brotoCfg", "tom", tons[it].first)
        }
        Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cores.recipiente).padding(14.dp)) {
            Texto(t("Exemplo"), Letra.nota, cores.suave)
            Texto(t(if (prefs.brotoTom == "direto") "Você dormiu 6 h 10. Faltaram 50 min." else "Sua noite teve 6 h 10. Tudo bem, hoje dá para deitar um pouco mais cedo."))
        }
        Paragrafo(t(if (prefs.brotoTom == "direto") "A frase que tem o número, sem o enfeite." else "Frases completas, com o cuidado de não culpar."))
    }
    Espaco(3.dp)
    Chave(t("Animações"), t("Movimento e reação ao toque"), prefs.brotoAtivo && prefs.brotoMarcado("anima"), RoundedCornerShape(28.dp), Simbolos.BROTO_ANIMA, prefs.brotoAtivo) { alterna("anima") }
    Secao(t("Banco que ele lê"))
    val fontes = listOf(
        "steps" to "Passos", "min" to "Minutos ativos", "kcal" to "Calorias ativas", "km" to "Distância",
        "sleep" to "Sono", "hr" to "Batimentos no sono", "fc" to "Frequência cardíaca", "load" to "Carga de cardio",
        "stress" to "Estresse", "weight" to "Peso", "spo2" to "Oxigênio no sangue", "energy" to "Energia estimada"
    ).filter { registros.serie(it.first).isNotEmpty() }
    val registrosLidos = fontes.sumOf { registros.serie(it.first).size } + registros.treinos.size + registros.diasComNoite.size
    val contexto = androidx.compose.ui.platform.LocalContext.current
    val totalFalas = remember(contexto) {
        runCatching {
            org.json.JSONObject(contexto.assets.open("broto-banco.json").bufferedReader().use { it.readText() }).optJSONArray("interactions")?.length() ?: 1648
        }.getOrDefault(1648)
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Dado(t("Registros"), num(registrosLidos.toDouble()), cantoDeGrupo(0, 5, 28.dp, 4.dp))
        Dado(t("Falas locais"), num(totalFalas.toDouble()), cantoDeGrupo(1, 5, 28.dp, 4.dp))
        Dado(t("Período"), if (registrosLidos == 0) t("Sem registros") else t("%s a %s", dataCompleta(registros.primeiroDia), dataCompleta(registros.ultimoDia)), cantoDeGrupo(2, 5, 28.dp, 4.dp))
        Dado(t("Origem"), t("Neste aparelho"), cantoDeGrupo(3, 5, 28.dp, 4.dp))
        Dado(t("Base pessoal"), t("21 dias"), cantoDeGrupo(4, 5, 28.dp, 4.dp))
    }
    Espaco()
    val consulta = buildList {
        fontes.forEach { add(t(it.second)) }
        if (registros.treinos.isNotEmpty()) add(t("Treinos") + " · " + num(registros.treinos.size.toDouble()))
        if (registros.diasComNoite.isNotEmpty()) add(t("Noites detalhadas") + " · " + num(registros.diasComNoite.size.toDouble()))
    }
    Texto(t("O que ele consulta"), Letra.botao, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
    Texto(if (consulta.isEmpty()) t("Sem registros") else consulta.joinToString(" · "), Letra.apoio, cores.suave)
    Espaco()
    Texto(t("Como ele funciona"), Letra.botao, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
    Paragrafo(t("Quando a pergunta tem número, a conta ganha. Um dado impossível é ignorado, e a mesma dica não se repete por 24 h."))
    Espaco()
    BotaoTonal(t("Conversar com o Broto"), Modifier.fillMaxWidth(), preenchido = true) { ir("broto") }
}

@Composable
private fun Dado(nome: String, valor: String, forma: RoundedCornerShape) {
    val cores = LocalCores.current
    Column(Modifier.fillMaxWidth().clip(forma).background(cores.cartao).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Texto(nome, Letra.nota, cores.suave)
        Texto(valor, Letra(20f, 28f, 800, 120f, 100f))
    }
}

@Composable
private fun Privacidade(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val prefs = registros.prefs
    Cartao(cor = cores.recipiente) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            SeloDeForma(FormaM3.Cookie9, cores.primario, 64.dp) { Simbolo(Simbolos.LOCK, cores.sobrePrimario, 28.dp) }
            Texto(t("Seus dados, neste aparelho"), Letra.cartao, modifier = Modifier.padding(top = 8.dp))
            Texto(t("Escolha o que aparece no Início."), Letra.apoio, cores.suave)
        }
    }
    Espaco()
    Chave(t("Ocultar peso e exames no Início"), "", prefs.ocultaPeso, RoundedCornerShape(20.dp)) { mudarGrupo(mudarEstado, "visual", "oculta", it) }
    Secao(t("Mais proteção"))
    val opcoes = listOf(
        Triple("num", "Borrar números no Início", "Segure o cartão para ver"),
        Triple("nome", "Não mostrar meu nome", "Nas saudações e falas do Broto"),
        Triple("foto", "Borrar foto do perfil", "A foto fica irreconhecível"),
        Triple("fora", "Borrar ao trocar de app", "Esconde a tela quando você sai")
    )
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        opcoes.forEachIndexed { i, (chave, titulo, descricao) ->
            Chave(t(titulo), t(descricao), prefs.privado(chave), cantoDeGrupo(i, opcoes.size, 20.dp, 4.dp)) { mudarGrupo(mudarEstado, "priv", chave, it) }
        }
    }
    var confirmar by remember { mutableStateOf(false) }
    var apagado by remember { mutableStateOf(false) }
    Espaco()
    BotaoTonal(if (apagado) t("Histórico apagado") else if (confirmar) t("Toque de novo para apagar") else t("Apagar histórico de importações"), Modifier.fillMaxWidth()) {
        if (!confirmar) confirmar = true
        else {
            mudarEstado { it.remove("implog") }
            apagado = true
        }
    }
    Texto(t("Os dados importados continuam"), Letra.nota, cores.suave, Modifier.padding(start = 4.dp, top = 4.dp))
    Secao(t("Bom saber"))
    Aviso(t("Ocultar só esconde os cartões. Os dados continuam no arquivo, sem proteção por senha."))
    Espaco()
    BotaoTonal(t("Termos e privacidade"), Modifier.fillMaxWidth()) { ir("cfg/termos") }
}

private val gruposDaSaude = listOf(
    Triple("Acompanhamento do ciclo", Simbolos.FAVORITE, listOf("READ_SEXUAL_ACTIVITY" to "Atividade sexual", "READ_INTERMENSTRUAL_BLEEDING" to "Escape", "READ_MENSTRUATION" to "Menstruação", "READ_CERVICAL_MUCUS" to "Muco cervical", "READ_OVULATION_TEST" to "Teste de ovulação")),
    Triple("Atividade", Simbolos.CORRIDA, listOf("READ_FLOORS_CLIMBED" to "Andares subidos", "READ_ACTIVE_CALORIES_BURNED" to "Calorias ativas queimadas", "READ_TOTAL_CALORIES_BURNED" to "Calorias totais queimadas", "READ_DISTANCE" to "Distância", "READ_EXERCISE" to "Exercícios", "READ_ELEVATION_GAINED" to "Ganho de elevação", "READ_WHEELCHAIR_PUSHES" to "Impulsos na cadeira de rodas", "READ_STEPS" to "Passos", "READ_PLANNED_EXERCISE" to "Planos de treino", "READ_POWER" to "Potência", "READ_EXERCISE_ROUTE" to "Trajeto do exercício", "READ_SPEED" to "Velocidade", "READ_VO2_MAX" to "VO₂ máx.")),
    Triple("Bem-estar", Simbolos.SELF_IMPROVEMENT, listOf("READ_MINDFULNESS_SESSION" to "Mindfulness")),
    Triple("Medidas corporais", Simbolos.PESSOA, listOf("READ_BODY_WATER_MASS" to "Água corporal", "READ_HEIGHT" to "Altura", "READ_BODY_FAT" to "Gordura corporal", "READ_LEAN_BODY_MASS" to "Massa corporal magra", "READ_BONE_MASS" to "Massa óssea", "READ_WEIGHT" to "Peso", "READ_BASAL_METABOLIC_RATE" to "Taxa metabólica basal")),
    Triple("Nutrição", Simbolos.MACA, listOf("READ_HYDRATION" to "Hidratação", "READ_NUTRITION" to "Nutrição")),
    Triple("Sinais vitais", Simbolos.MONITOR_HEART, listOf("READ_HEART_RATE" to "Frequência cardíaca", "READ_RESTING_HEART_RATE" to "Frequência cardíaca em repouso", "READ_BLOOD_GLUCOSE" to "Glicemia", "READ_BLOOD_PRESSURE" to "Pressão arterial", "READ_RESPIRATORY_RATE" to "Ritmo respiratório", "READ_OXYGEN_SATURATION" to "Saturação de oxigênio", "READ_BODY_TEMPERATURE" to "Temperatura corporal", "READ_BASAL_BODY_TEMPERATURE" to "Temperatura corporal basal", "READ_SKIN_TEMPERATURE" to "Temperatura da pele", "READ_HEART_RATE_VARIABILITY" to "Variabilidade da frequência cardíaca")),
    Triple("Sono", Simbolos.SONO, listOf("READ_SLEEP" to "Sono")),
    Triple("Acesso adicional", Simbolos.LOCK, listOf("READ_HEALTH_DATA_HISTORY" to "Acessar dados anteriores", "READ_HEALTH_DATA_IN_BACKGROUND" to "Acessar todos os dados em segundo plano", "READ_EXERCISE_ROUTE" to "Acessar trajetos de exercícios"))
)

@Composable
private fun Conexao(
    registros: Registros, sistema: Sistema, mudarEstado: ((JSONObject) -> Unit) -> Unit,
    lendo: Boolean, andamento: String
) {
    val cores = LocalCores.current
    var estado by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(registros, lendo) { sistema.estadoDaSaude { estado = it } }
    val hc = registros.estado.grupo("hc")
    val ligada = hc.optBoolean("ligado")
    val disponivel = estado?.optString("disponivel") ?: "…"
    val permissoes = estado?.optJSONArray("permissoes")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
    fun tem(s: String) = permissoes.any { it.endsWith(s) }
    val total = gruposDaSaude.sumOf { it.third.size }
    val concedidas = gruposDaSaude.sumOf { g -> g.third.count { tem(it.first) } }
    val falta = disponivel == "nao" || disponivel == "atualizar"
    val erro = hc.optString("erro")
    val titulo = when {
        lendo -> "Lendo seus dados"
        falta -> if (disponivel == "nao") "Não instalada" else "Precisa atualizar"
        erro.isNotEmpty() -> "Não deu para ler"
        !ligada -> "Sincronização pausada"
        estado != null && concedidas == 0 -> "Falta permitir o acesso"
        else -> "Conectado"
    }
    val quando = hc.optLong("quando")
    val regs = hc.optInt("regs")
    val subtitulo = when {
        lendo -> andamento.ifEmpty { t("Pode levar alguns minutos. Deixe esta tela aberta.") }
        disponivel == "nao" -> t("A Conexão Saúde não está neste celular. Toque em Gerir acesso para instalar.")
        disponivel == "atualizar" -> t("A Conexão Saúde precisa de atualização. Toque em Gerir acesso.")
        erro.isNotEmpty() -> erro
        else -> t("Última leitura: %s", ha(quando)) + if (regs > 0) " · " + t("%s registros", num(regs.toDouble())) else ""
    }
    val precisaGerir = falta || (!lendo && concedidas == 0 && ligada)
    Cartao(cor = cores.tingido(cores.primario, 0.18f), forma = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp, bottomStart = 12.dp, bottomEnd = 12.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            SeloDeForma(FormaM3.Cookie9, if (titulo == "Conectado") cores.primario else cores.recipiente, 88.dp) {
                Simbolo(if (titulo == "Conectado") Simbolos.CHECK else Simbolos.FAVORITE, if (titulo == "Conectado") cores.sobrePrimario else cores.sobreRecipiente, 36.dp)
            }
            Texto(t(titulo), Letra(24f, 30f, 750, 112f, 100f), modifier = Modifier.padding(top = 8.dp))
            Texto(subtitulo, Letra.apoio, cores.suave, alinhar = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            if (lendo) {
                Spacer(Modifier.height(12.dp))
                BarraDeLeitura()
            }
        }
        BotaoTonal(
            t(if (lendo) "Lendo…" else if (precisaGerir) "Gerir acesso" else "Atualizar agora"),
            Modifier.fillMaxWidth().padding(top = 12.dp),
            simbolo = if (precisaGerir) Simbolos.OPEN_IN_NEW else Simbolos.SYNC,
            preenchido = true
        ) { if (!lendo) { if (precisaGerir) sistema.gerirSaude() else sistema.lerSaude() } }
    }
    Espaco(4.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        NumeroDaConexao(num(regs.toDouble()), t("registros"), Modifier.weight(1f), inicio = true)
        NumeroDaConexao("$concedidas/$total", t("permissões concedidas"), Modifier.weight(1f), inicio = false)
    }
    Espaco(16.dp)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Chave(t("Sincronizar"), t("Atualiza quando você abre o app"), ligada, cantoDeGrupo(0, 2, 28.dp, 6.dp)) { mudarGrupo(mudarEstado, "hc", "ligado", it) }
        ItemLista(Simbolos.OPEN_IN_NEW, cores.circuloConexao, t("Gerir acesso"), t("Abre as permissões da Conexão Saúde"), cantoDeGrupo(1, 2, 28.dp, 6.dp)) { sistema.gerirSaude() }
    }
    Secao(t("O que o app lê"))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        gruposDaSaude.forEachIndexed { i, (grupo, icone, itens) ->
            GrupoDePermissao(grupo, icone, itens, ::tem, cantoDeGrupo(i, gruposDaSaude.size, 28.dp, 6.dp), grupo == "Acesso adicional")
        }
    }
    Paragrafo(t("A Conexão Saúde não tem um tipo de estresse, então essa nota continua vindo só do arquivo do Samsung Health. O Meu Ritmo só lê e guarda uma cópia neste celular. Nada do que você anota volta para a Conexão Saúde."))
}

@Composable
private fun NumeroDaConexao(valor: String, legenda: String, modifier: Modifier, inicio: Boolean) {
    val cores = LocalCores.current
    Column(
        modifier.clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = if (inicio) 28.dp else 12.dp, bottomEnd = if (inicio) 12.dp else 28.dp))
            .background(cores.cartao).padding(16.dp)
    ) {
        Texto(valor, Letra.numero(28f))
        Texto(legenda, Letra.nota, cores.suave)
    }
}

@Composable
private fun BarraDeLeitura() {
    val cores = LocalCores.current
    val fisica = LocalFisica.current
    val passo = remember { Animatable(0f) }
    LaunchedEffect(fisica.ligada) {
        if (!fisica.ligada) { passo.snapTo(0.4f); return@LaunchedEffect }
        while (true) {
            passo.snapTo(0f)
            passo.animateTo(1f, androidx.compose.animation.core.tween(1300))
        }
    }
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(9.dp)).background(cores.primario.copy(alpha = 0.24f))) {
        Box(
            Modifier.fillMaxWidth(0.4f).height(8.dp).offset(x = (passo.value * 280).dp)
                .clip(RoundedCornerShape(9.dp)).background(cores.primario)
        )
    }
}

@Composable
private fun GrupoDePermissao(
    grupo: String, icone: String, itens: List<Pair<String, String>>, tem: (String) -> Boolean,
    forma: androidx.compose.ui.graphics.Shape, nota: Boolean
) {
    val cores = LocalCores.current
    var aberto by remember { mutableStateOf(false) }
    val n = itens.count { tem(it.first) }
    val ok = n == itens.size
    Column(Modifier.fillMaxWidth().clip(forma).background(cores.cartao)) {
        Row(
            Modifier.fillMaxWidth().clickable { aberto = !aberto }.padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 72.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(cores.recipiente), contentAlignment = Alignment.Center) {
                Simbolo(icone, cores.sobreRecipiente, 22.dp)
            }
            Column(Modifier.weight(1f)) {
                Texto(t(grupo), Letra.corpo.copy(peso = 600))
                Texto(itens.take(2).joinToString(", ") { t(it.second) } + if (itens.size > 2) " " + t("e mais") else "", Letra.nota, cores.suave)
            }
            Texto(
                if (ok) "✓" else t("%d de %d", n, itens.size),
                Letra.nota.copy(peso = 700),
                if (ok) cores.sobrePrimario else cores.sobreRecipiente,
                Modifier.clip(RoundedCornerShape(999.dp)).background(if (ok) cores.primario else if (n > 0) cores.recipiente else cores.alto).padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        if (aberto) {
            itens.forEach { (chave, nome) ->
                Row(Modifier.fillMaxWidth().padding(start = 70.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Texto(t(nome), Letra.apoio)
                    Texto(t(if (tem(chave)) "Concedido" else "Pendente"), Letra.nota.copy(peso = 700), if (tem(chave)) cores.primario else cores.suave)
                }
            }
            if (nota) Texto(
                t("Sem os dados anteriores, a leitura vai só até os últimos 30 dias. Em segundo plano, o app pode ler quando não estiver em uso. O trajeto do exercício fica em Sempre permitir."),
                Letra.nota, cores.suave, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
            )
        }
    }
}

private fun ha(ms: Long): String {
    if (ms <= 0) return t("Ainda não")
    val s = maxOf(0.0, (System.currentTimeMillis() - ms) / 1000.0)
    return when {
        s < 45 -> t("Agora mesmo")
        s < 3600 -> t("Há %d min", (s / 60).roundToInt())
        s < 86400 -> t("Há %d h", (s / 3600).roundToInt())
        else -> t("Há %d dias", (s / 86400).roundToInt())
    }
}

@Composable
private fun Importar(sistema: Sistema) {
    Aviso(t("A leitura dos arquivos do Samsung Health, do Xiaomi e do OpenVitals continua no ícone Meu Ritmo. O que for importado lá aparece aqui."))
    Espaco()
    BotaoTonal(t("Abrir no Meu Ritmo"), Modifier.fillMaxWidth(), simbolo = Simbolos.OPEN_IN_NEW, preenchido = true) { sistema.abrirNoApp("dados") }
}

@Composable
private fun Backup(sistema: Sistema) {
    val cores = LocalCores.current
    Cartao(cor = cores.recipiente) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            SeloDeForma(FormaM3.Cookie9, cores.primario, 64.dp) { Simbolo(Simbolos.CLOUD_UPLOAD, cores.sobrePrimario, 28.dp) }
            Texto(t("Guarde uma cópia"), Letra.cartao, modifier = Modifier.padding(top = 8.dp))
            Texto(t("O arquivo do backup não tem senha."), Letra.apoio, cores.suave)
        }
    }
    Espaco()
    BotaoTonal(t("Baixar cópia"), Modifier.fillMaxWidth(), simbolo = Simbolos.DOWNLOAD, preenchido = true) { sistema.baixarBackup() }
    Espaco(8.dp)
    BotaoTonal(t("Restaurar"), Modifier.fillMaxWidth(), simbolo = Simbolos.UPLOAD) { sistema.restaurarBackup() }
    Secao(t("O que vai na cópia"))
    Fichas(listOf("Perfil", "Metas", "Widgets", "Exames", "Dados importados", "Conexão Saúde").map { t(it) }, cor = cores.cartao, tinta = cores.texto)
}

@Composable
private fun Armazenamento(registros: Registros, dados: DadosNativos?, sistema: Sistema, aoAtualizar: () -> Unit) {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    val bytes = remember(registros) { sistema.tamanhoDosArquivos() }
    val medidas = listOf(
        "spo2" to "Oxigênio no sangue", "energy" to "Energia estimada", "steps" to "Passos", "sleep" to "Sono", "hr" to "Batimentos no sono",
        "fc" to "Frequência cardíaca", "weight" to "Peso", "stress" to "Estresse", "kcal" to "Calorias ativas", "km" to "Distância",
        "min" to "Minutos ativos", "load" to "Carga de cardio", "rest" to "Frequência em repouso"
    ).map { it.second to registros.serie(it.first).size }.filter { it.second > 0 }
    Cartao(cor = cores.recipiente) {
        Texto(t("Arquivos com os registros"), Letra.nota, cores.suave)
        Texto(Formatter.formatShortFileSize(contexto, bytes), Letra.numero(44f), cores.primario)
        val datasExame = (0 until registros.exames.length()).mapNotNull { registros.exames.optJSONArray(it)?.optString(0) }.filter { it.isNotEmpty() }.toSet().size
        val outros = listOf(
            "Noites de sono com detalhes" to registros.diasComNoite.size,
            "Dias com batimentos ao longo do dia" to registros.diasComHrday(),
            "Treinos" to registros.treinos.size,
            "Datas de exames" to datasExame,
            "Resultados de exames" to registros.exames.length(),
            "Eletrocardiogramas" to registros.ecgs().size,
            "Vacinas" to vacinas(registros).size
        ).filter { it.second > 0 }
        val total = medidas.sumOf { it.second } + outros.sumOf { it.second }
        Linha2(t("Registros"), num(total.toDouble()))
        Texto(if (medidas.isEmpty()) t("Sem registros") else t("De %s a %s", dataCompleta(registros.primeiroDia), dataCompleta(registros.ultimoDia)), Letra.apoio)
        Paragrafo(t("Tamanhos aproximados. Os ajustes e os dados importados ficam neste aparelho."))
    }
    Secao(t("Registros por medida"))
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (medidas.isEmpty()) Texto(t("Nenhum registro."), Letra.apoio, cores.suave)
        medidas.forEachIndexed { i, (nome, n) ->
            Row(Modifier.fillMaxWidth().clip(cantoDeGrupo(i, medidas.size, 20.dp, 4.dp)).background(cores.cartao).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Texto(t(nome), modifier = Modifier.weight(1f))
                Texto(num(n.toDouble()), Letra.corpo.copy(peso = 700))
            }
        }
    }
    Secao(t("Outros registros"))
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        val datasExame = (0 until registros.exames.length()).mapNotNull { registros.exames.optJSONArray(it)?.optString(0) }.filter { it.isNotEmpty() }.toSet().size
        val outros = listOf(
            "Noites de sono com detalhes" to registros.diasComNoite.size,
            "Dias com batimentos ao longo do dia" to registros.diasComHrday(),
            "Treinos" to registros.treinos.size,
            "Datas de exames" to datasExame,
            "Resultados de exames" to registros.exames.length(),
            "Eletrocardiogramas" to registros.ecgs().size,
            "Vacinas" to vacinas(registros).size
        ).filter { it.second > 0 }
        if (outros.isEmpty()) Texto(t("Nenhum registro."), Letra.apoio, cores.suave)
        outros.forEachIndexed { i, (nome, n) ->
            Row(Modifier.fillMaxWidth().clip(cantoDeGrupo(i, outros.size, 20.dp, 4.dp)).background(cores.cartao).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Texto(t(nome), modifier = Modifier.weight(1f))
                Texto(num(n.toDouble()), Letra.corpo.copy(peso = 700))
            }
        }
    }
    Secao(t("Apagar dados"))
    if (dados != null) ApagarDados(dados, sistema, aoAtualizar)
}

@Composable
private fun Notificacoes(registros: Registros, sistema: Sistema, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    val salvos = registros.estado.grupo("lembretes")
    var sistemaDiz by remember { mutableStateOf(sistema.lembretes()) }
    val ajustes = JSONObject().put("bebidas", false).put("inicio", 8).put("fim", 22).put("atencao", false).put("horaAtencao", 20)
        .put("backup", false).put("ciclo", false).put("remedios", false).put("consultas", false)
    salvos.keys().forEach { ajustes.put(it, salvos.get(it)) }
    listOf("bebidas", "atencao", "backup", "ciclo", "remedios", "consultas").forEach { if (sistemaDiz.has(it)) ajustes.put(it, sistemaDiz.optBoolean(it)) }

    fun salvar(novo: JSONObject) {
        mudarEstado { it.put("lembretes", novo) }
        sistema.salvarLembretes(novo)
        sistemaDiz = JSONObject()
    }
    fun copia() = JSONObject(ajustes.toString())
    fun padraoDeHorario(chave: String) = when (chave) {
        "bebidas" -> "%02d:00".format(ajustes.optInt("inicio", 8))
        "atencao" -> "%02d:00".format(ajustes.optInt("horaAtencao", 20))
        "remedios" -> "08:00"
        else -> "09:00"
    }
    fun horarios(chave: String): List<String> {
        val a = ajustes.optJSONObject("horarios")?.optJSONArray(chave)
        return if (a != null && a.length() > 0) (0 until a.length()).map { a.get(it).toString() } else listOf(padraoDeHorario(chave))
    }
    fun gravarHorarios(chave: String, lista: List<String>) {
        val o = copia()
        val h = o.optJSONObject("horarios") ?: JSONObject()
        val ordenada = lista.distinct().sorted()
        h.put(chave, JSONArray(ordenada))
        o.put("horarios", h)
        if (chave == "bebidas") {
            val primeiro = ordenada.first().take(2).toInt()
            o.put("inicio", primeiro)
            o.put("fim", minOf(24, maxOf(o.optInt("fim", 22), ordenada.last().take(2).toInt() + 1)))
        }
        if (chave == "atencao") o.put("horaAtencao", ordenada.first().take(2).toInt())
        salvar(o)
    }

    val saude = listOf(
        listOf("bebidas", "Água e bebidas", "Até bater a meta do dia"),
        listOf("atencao", "Atenção plena", "Uma pausa por dia"),
        listOf("ciclo", "Lembretes do ciclo", "O calendário de ciclo ainda não faz parte do Meu Ritmo, então este aviso não dispara. A preferência fica só neste aparelho."),
        listOf("remedios", "Medicamentos", "Nenhum horário de remédio."),
        listOf("consultas", "Consultas", "Nenhuma com lembrete")
    )
    val app = listOf(listOf("backup", "Backup", "Se passar 7 dias sem cópia"))
    val ligados = (saude + app).count { ajustes.optBoolean(it[0]) }
    Cartao(cor = cores.recipiente) {
        Texto(
            if (ligados == 0) t("Nenhum aviso ligado") else if (ligados == 1) t("1 aviso ligado") else t("%d avisos ligados", ligados),
            Letra.cartao
        )
        Texto(t("de %d disponíveis", saude.size + app.size), Letra.nota, cores.suave)
    }
    listOf("Saúde" to saude, "App" to app).forEach { (nome, itens) ->
        Secao(t(nome))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            itens.forEachIndexed { i, (chave, titulo, descricao) ->
                val forma = cantoDeGrupo(i, itens.size, 20.dp, 4.dp)
                Column(Modifier.clip(forma).background(cores.cartao)) {
                    Chave(t(titulo), t(descricao), ajustes.optBoolean(chave), RoundedCornerShape(4.dp)) { v -> salvar(copia().put(chave, v)) }
                    if (ajustes.optBoolean(chave) && chave != "backup" && chave != "ciclo") Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
                    ) {
                        val lista = horarios(chave)
                        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                        androidx.compose.foundation.layout.FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            lista.forEach { h ->
                                Texto(
                                    if (lista.size > 1) "$h ×" else h, Letra.botao, cores.sobreRecipiente,
                                    Modifier.clip(RoundedCornerShape(999.dp)).background(cores.recipiente)
                                        .clickable(enabled = lista.size > 1) { gravarHorarios(chave, lista - h) }.padding(horizontal = 16.dp, vertical = 14.dp)
                                )
                            }
                        }
                        BotaoTonal(t("Adicionar"), simbolo = Simbolos.ADD) {
                            TimePickerDialog(contexto, { _, h, m -> gravarHorarios(chave, lista + "%02d:%02d".format(h, m)) }, 12, 0, true).show()
                        }
                    }
                }
            }
        }
    }
    Secao(t("No Android"))
    ItemLista(Simbolos.NOTIFICATIONS, cores.recipiente, t("Categorias"), t("Som e prioridade de cada aviso"), cantoDeGrupo(0, 2)) { sistema.categoriasDeNotificacao() }
    Espaco(3.dp)
    ItemLista(Simbolos.TIMER, cores.recipiente, t("Ao vivo"), t("Água na Now Bar da Samsung"), cantoDeGrupo(1, 2)) { sistema.notificacoesAoVivo() }
    Paragrafo(t("Os avisos podem atrasar alguns minutos."))
    Paragrafo(t("A Now Bar lista o Meu Ritmo quando a notificação ao vivo da água está ativa. Ligue os lembretes de bebidas, fique no horário e ainda abaixo da meta. O nome na lista é Meu Ritmo."))
}

@Composable
private fun UnidadesDeMedida(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val prefs = registros.prefs
    Secao(t("Distância e velocidade"))
    Opcoes(listOf("km" to t("Quilômetros (km)"), "mi" to t("Milhas (mi)")), prefs.distancia) { mudarGrupo(mudarEstado, "unid", "dist", it) }
    Secao(t("Peso"))
    Opcoes(listOf("kg" to t("Quilogramas (kg)"), "lb" to t("Libras (lb)")), prefs.peso) { mudarGrupo(mudarEstado, "unid", "peso", it) }
    Secao(t("Energia"))
    Opcoes(listOf("kcal" to t("Quilocalorias (kcal)"), "kJ" to t("Quilojoules (kJ)")), prefs.energia) { mudarGrupo(mudarEstado, "unid", "energia", it) }
    Paragrafo(t("Os campos em que você digita valores continuam em km, kg e kcal."))
}

