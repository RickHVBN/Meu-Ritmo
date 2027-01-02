package com.meuritmo.app.nativo

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

/** Widgets do início, com os mesmos números e gráficos da versão em HTML. */
internal val nomesDosWidgets = mapOf(
    "energy" to "Energia",
    "sono" to "Sono",
    "pai" to "PAI",
    "ativ" to "Atividade diária",
    "fc" to "Frequência cardíaca",
    "treino" to "Treinos da semana",
    "carga" to "Carga de cardio",
    "weight" to "Composição corporal",
    "stress" to "Estresse",
    "hr" to "Batimentos no sono",
    "spo2" to "Oxigênio no sangue",
    "exame" to "Exames",
    "passos" to "Passos",
    "agua" to "Água",
    "km" to "Distância",
    "kcal" to "Calorias ativas",
    "min" to "Minutos ativos",
    "rep" to "Em repouso",
    "regul" to "Regularidade",
    "seq" to "Sequência de passos",
    "hc-sinais" to "Sinais",
    "hc-corpo" to "Medidas",
    "hc-mov" to "Desempenho",
    "hc-nutri" to "Refeições",
    "hc-mente" to "Meditação",
    "hc-ciclo" to "Ciclo"
)

internal val widgetsPadrao = listOf(
    "energy" to "s", "sono" to "s", "pai" to "w", "ativ" to "w", "fc" to "w", "treino" to "w",
    "carga" to "s", "weight" to "s", "stress" to "w", "hr" to "s", "spo2" to "s", "exame" to "s"
)

internal data class Peca(val id: String, val largo: Boolean)

internal fun widgetsEscolhidos(registros: Registros): List<Pair<String, String>> {
    val salvos = registros.estado.optJSONArray("widgets")
    val lista = if (salvos == null) widgetsPadrao else (0 until salvos.length()).mapNotNull { i ->
        val item = salvos.optJSONArray(i) ?: return@mapNotNull null
        item.optString(0) to item.optString(1)
    }
    val oculta = registros.prefs.ocultaPeso
    return lista.filter { it.first in nomesDosWidgets && !(oculta && (it.first == "weight" || it.first == "exame")) }
}

private fun escolhidos(registros: Registros): List<Peca> {
    val salvos = registros.estado.optJSONArray("widgets")
    val lista = if (salvos == null) widgetsPadrao else (0 until salvos.length()).mapNotNull { i ->
        val item = salvos.optJSONArray(i) ?: return@mapNotNull null
        item.optString(0) to item.optString(1)
    }
    val oculta = registros.prefs.ocultaPeso
    return lista.filter { it.first in nomesDosWidgets && !(oculta && (it.first == "weight" || it.first == "exame")) }
        .map { Peca(it.first, it.second == "w") }
}

private fun largura(p: Peca) = if (p.largo) 2 else 1

/** Mesma ordem de preenchimento do grid-auto-flow dense, em duas ou quatro colunas. */
private fun linhas(pecas: List<Peca>, colunas: Int): List<List<Peca>> {
    val linhas = mutableListOf<MutableList<Peca>>()
    pecas.forEach { peca ->
        val vaga = linhas.firstOrNull { l -> l.sumOf(::largura) + largura(peca) <= colunas }
        if (vaga != null) vaga.add(peca) else linhas.add(mutableListOf(peca))
    }
    return linhas
}

private fun saudacaoAgora() = when (LocalTime.now().hour) {
    in 5..11 -> t("Bom dia")
    in 12..17 -> t("Boa tarde")
    else -> t("Boa noite")
}

@Composable
internal fun Resumo(registros: Registros, colunas: Int, ir: (String) -> Unit, editar: () -> Unit, conversar: () -> Unit) {
    val prefs = registros.prefs
    val dia = registros.ultimoDia
    val nome = registros.nomeDeTratamento()
    val resumo = remember(registros, dia, Idioma.escolha) { registros.calc.resumo(dia) }
    val prontidao = remember(registros, dia) { registros.calc.prontidao(dia) }
    var diaAberto by rememberSaveable { mutableStateOf(false) }
    var treinoAberto by rememberSaveable { mutableStateOf(false) }

    val comCartao = resumo != null && prefs.brotoDia
    if (!comCartao) {
        Spacer(Modifier.height(30.dp))
        Texto(if (nome.isBlank()) saudacaoAgora() else "${saudacaoAgora()},\n$nome", Letra.titulo, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(18.dp))
    } else Spacer(Modifier.height(12.dp))

    val diaCartao: (@Composable (Boolean) -> Unit)? = resumo?.let { r ->
        { _ ->
            CartaoDoDia(
                r, if (comCartao) "${saudacaoAgora()}${if (nome.isBlank()) "" else ", $nome"}!" else "",
                prefs.brotoFala, prefs.brotoDia, prefs.borraNumeros, diaAberto, { diaAberto = !diaAberto }, ir, conversar
            )
        }
    }
    val treino: (@Composable (Boolean) -> Unit)? = if (prontidao.nota == null) null else { visivel ->
        CartaoTreinador(prontidao, prefs.brotoAtivo, prefs.borraNumeros, treinoAberto, visivel, { treinoAberto = !treinoAberto })
    }
    when {
        diaCartao != null && treino != null -> Duo(listOf("Seu dia" to diaCartao, "Treino" to treino), diaAberto || treinoAberto)
        diaCartao != null -> diaCartao(true)
        treino != null -> treino(true)
    }
    Spacer(Modifier.height(12.dp))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        linhas(escolhidos(registros), colunas).forEach { linha ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                linha.forEach { peca ->
                    val peso = if (peca.largo) 2f else 1f
                    val forma = if (peca.largo) Modifier.weight(peso).heightIn(min = 178.dp).height(178.dp)
                    else Modifier.weight(peso).height(173.dp)
                    Widget(peca, registros, dia, forma, ir)
                }
                val sobra = colunas - linha.sumOf(::largura)
                if (sobra > 0) Spacer(Modifier.weight(sobra.toFloat()))
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    BotaoTonal(t("Editar tela inicial"), Modifier.fillMaxWidth(), preenchido = false, onClick = editar)
}

private class Conteudo(
    val valor: AnnotatedString,
    val apoio: String,
    val cor: Color,
    val palavra: Boolean = false,
    val grafico: (@Composable (Modifier) -> Unit)? = null
)

private fun medida(valor: String, unidade: String? = null) = buildAnnotatedString {
    append(valor)
    if (!unidade.isNullOrEmpty()) withStyle(SpanStyle(fontSize = 14.sp)) { append(" $unidade") }
}

private fun horas(horas: Int, minutos: Int) = buildAnnotatedString {
    append(horas.toString())
    withStyle(SpanStyle(fontSize = 14.sp)) { append("h ") }
    append("%02d".format(minutos))
}

private fun meta(valor: Double?, alvo: Double) =
    if (alvo > 0) t("%d%% da meta", ((valor ?: 0.0) / alvo * 100).roundToInt()) else t("Últimos 7 dias")

private fun abreAo(id: String) = when (id) {
    "sono", "regul" -> "sono"
    "fc" -> "fc"
    "spo2" -> "medida/spo2"
    "hr" -> "medida/hr"
    "rep" -> "fc"
    "weight" -> "weight"
    "agua" -> "agua"
    "ativ" -> "ativ"
    "passos" -> "medida/steps"
    "min" -> "medida/min"
    "kcal" -> "medida/kcal"
    "km" -> "medida/km"
    "treino" -> "treinos"
    "energy" -> "energia"
    "carga" -> "carga"
    "stress" -> "estresse"
    "pai" -> "pai"
    "exame" -> "exames"
    "seq" -> "conq"
    "hc-sinais", "hc-corpo", "hc-mov", "hc-nutri", "hc-mente", "hc-ciclo" -> id
    else -> "ativ"
}

@Composable
internal fun Widget(peca: Peca, registros: Registros, dia: String, modifier: Modifier, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val sono = peca.id == "sono"
    val fonte = remember { MutableInteractionSource() }
    val apertado by fonte.collectIsPressedAsState()
    val borrar = registros.prefs.borraNumeros && !apertado
    Cartao(modifier, if (sono) cores.recipiente else cores.cartao, abrir = { ir(abreAo(peca.id)) }) {
        Texto(t(nomesDosWidgets.getValue(peca.id)), Letra.widget, linhas = 2)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth().borrado(borrar)) {
            val corDoValor = if (sono) cores.sobreRecipiente else cores.texto
            if (peca.id == "ativ") Atividade(registros, dia, peca.largo)
            else {
                val c = conteudo(peca, registros, dia)
                val letraDoValor = if (c.palavra) Letra(22f, 28f, 800, 110f, 100f) else Letra.numero(if (peca.largo) 44f else 31f)
                val corValor = if (c.palavra) c.cor else corDoValor
                if (peca.largo && c.grafico != null) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.weight(0.46f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                            Texto(c.valor, letraDoValor, corValor)
                            Texto(c.apoio, Letra(12f, 16f, 600), c.cor, Modifier.padding(top = 2.dp))
                        }
                        Box(Modifier.weight(0.54f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                            c.grafico.invoke(Modifier.fillMaxSize())
                        }
                    }
                } else Column(Modifier.fillMaxSize()) {
                    Texto(c.valor, letraDoValor, corValor)
                    Texto(c.apoio, Letra(12f, 16f, 600), c.cor, Modifier.padding(top = 2.dp), linhas = 2)
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        c.grafico?.invoke(Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

@Composable
private fun Atividade(registros: Registros, dia: String, largo: Boolean) {
    val cores = LocalCores.current
    val itens = listOf(Triple("steps", "passos", cores.primario), Triple("min", "min", cores.terciario), Triple("kcal", "kcal", cores.terciario))
    val aneis = itens.map { (chave, _, cor) ->
        val alvo = registros.meta(chave)
        (if (alvo > 0) ((registros.valor(chave, dia) ?: 0.0) / alvo).toFloat() else 0f) to cor
    }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (largo) Column(Modifier.weight(0.46f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
            itens.forEach { (chave, unidade, cor) ->
                val v = registros.valor(chave, dia)
                Texto(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontSize = 24.sp)) { append(num(if (chave == "kcal") Unidades.kcal(v) else v)) }
                        append(" ${if (chave == "kcal") Unidades.uKcal else t(unidade)}")
                    },
                    Letra(12f, 30f, 800), cor, Modifier.padding(top = 2.dp)
                )
            }
        }
        Aneis(aneis, Modifier.weight(0.54f).fillMaxHeight(), 19f, 5.6f, 4.4f, 44f)
    }
}

@Composable
private fun conteudo(peca: Peca, registros: Registros, dia: String): Conteudo {
    val cores = LocalCores.current
    val largo = peca.largo
    val semana = seteDias(dia)
    val letras = if (largo) semana.map(::letraDoDia) else null
    fun semDado(texto: String = t("Sem dados nesta data")) = Conteudo(medida("–"), texto, cores.suave)
    return when (peca.id) {
        "energy" -> {
            val v = registros.valor("energy", dia)?.roundToInt()
            val faixa = v?.let { faixaDeNota(it) }
            Conteudo(medida(v?.toString() ?: "–"), faixa?.let { t(it.first) } ?: t("Sem dados"), faixa?.second ?: cores.suave) { m ->
                Barras(registros.semana("energy", dia), cores.primario, m, letras, cor2 = { faixaDeNota(it.roundToInt()).second }, maximo = 100.0)
            }
        }
        "sono" -> {
            val v = registros.valor("sleep", dia)
            val noite = registros.noite(dia)?.takeIf { it.fases.isNotEmpty() }
            val minutos = v?.let { (it * 60).roundToInt() }
            Conteudo(
                if (minutos == null) medida("–") else horas(minutos / 60, minutos % 60),
                if (v == null) t("Sem dados") else meta(v, registros.meta("sleep")),
                cores.primario
            ) { m ->
                if (noite != null) Box(m, contentAlignment = Alignment.BottomCenter) { Hipnograma(noite, Modifier.fillMaxWidth().heightIn(max = 96.dp).fillMaxHeight()) }
                else Barras(registros.semana("sleep", dia), cores.primario, m, letras, registros.meta("sleep"))
            }
        }
        "pai" -> {
            val s = registros.calc.pai(dia)
            if (s.comDados == 0) semDado()
            else Conteudo(medida(s.total.toString(), "/100"), if (s.total >= 100) t("Meta alcançada") else t("Faltam %d", 100 - s.total), cores.terciario) { m ->
                if (largo) Barras(s.dias.map { it.pontos.toDouble() }, cores.terciario, m, s.dias.map { letraDoDia(it.dia) })
                else Box(m, contentAlignment = Alignment.BottomCenter) { Progresso(s.total / 100f, cores.terciario) }
            }
        }
        "fc" -> {
            val coracao = registros.coracaoDoDia(dia)
            if (coracao == null) {
                val v = registros.valor("fc", dia)
                Conteudo(medida(num(v), "bpm"), if (v != null) t("Média do dia") else t("Sem dados nesta data"), cores.terciario)
            } else {
                val i = coracao.amostras.indexOfLast { it != null }
                val horario = "%02d:%02d".format(i / 4, i % 4 * 15)
                val faixa = if (largo) "${num(coracao.minimo)}–${num(coracao.maximo)} · " else ""
                Conteudo(medida(num(coracao.amostras[i]), "bpm"), faixa + horario, cores.terciario) { m ->
                    FaixasDeCoracao(coracao, if (largo) 24 else 12, cores.terciario, m)
                }
            }
        }
        "treino" -> {
            val dias = semanaDeDomingo(dia)
            val lista = registros.treinos.filter { it.optString(0) in dias }
            val total = lista.sumOf { it.optDouble(2, 0.0) }.roundToInt()
            Conteudo(
                horas(total / 60, total % 60),
                "${lista.size} ${if (lista.size == 1) t("sessão") else t("sessões")}",
                cores.terciario
            ) { m ->
                val porDia = dias.map { d -> lista.filter { it.optString(0) == d }.sumOf { it.optDouble(2, 0.0) }.takeIf { it > 0 } }
                Barras(porDia, cores.terciario, m, if (largo) dias.map(::letraDoDia) else null)
            }
        }
        "carga" -> {
            val x = registros.calc.carga(dia)
            val (texto, cor) = situacaoDaCarga(x)
            val v = registros.valor("load", dia)
            Conteudo(medida(t(texto)), if (registros.serie("load").isEmpty()) t("Sem registro de carga") else t("%s pontos no dia", num(v)), cor, palavra = true) { m ->
                Box(m, contentAlignment = Alignment.BottomCenter) {
                    Escala(x?.let { (it.razao / 2).toFloat() }, listOf(8f to corPar(0xFF0A5FB0, 0xFF8EC5FF), 7f to corPar(0xFF006D3B, 0xFF63D98A), 5f to corPar(0xFF9A4A00, 0xFFFF9D4D)))
                }
            }
        }
        "stress" -> {
            val v = registros.valor("stress", dia)
            val (nivel, cor) = situacaoDoEstresse(v)
            Conteudo(medida(num(v)), t(nivel), cor) { m ->
                Box(m, contentAlignment = Alignment.BottomCenter) {
                    Escala(v?.let { (it / 100).toFloat() }, listOf(40f to corPar(0xFF006D3B, 0xFF63D98A), 30f to corPar(0xFF7A5900, 0xFFF0C24B), 30f to corPar(0xFF9A4A00, 0xFFFF9D4D)))
                }
            }
        }
        "weight" -> {
            val pesos = registros.ultimos("weight", dia, 7)
            val ultimo = pesos.lastOrNull()
            if (ultimo == null) semDado()
            else {
                val imc = registros.imc(ultimo.second)?.let { "${t("IMC")} ${num(it, 1)} · " }.orEmpty()
                Conteudo(medida(num(Unidades.kg(ultimo.second), 1), Unidades.uKg), imc + dataCompleta(ultimo.first), cores.primario) { m ->
                    Barras(pesos.map { it.second }, cores.primario, m, if (largo) pesos.map { it.first.takeLast(2) } else null, doZero = false)
                }
            }
        }
        "spo2" -> {
            val leituras = registros.ultimos("spo2", dia, 7)
            val ultima = leituras.lastOrNull()
            if (ultima == null) semDado()
            else Conteudo(medida(num(ultima.second), "%"), dataCompleta(ultima.first), cores.primario) { m ->
                Barras(leituras.map { it.second }, cores.primario, m, if (largo) leituras.map { it.first.takeLast(2) } else null, doZero = false)
            }
        }
        "hr" -> Conteudo(medida(num(registros.valor("hr", dia)), "bpm"), t("Dormindo"), cores.primario) { m ->
            Barras(registros.semana("hr", dia), cores.primario, m, letras, doZero = false)
        }
        "rep" -> {
            val s = registros.semana("rest", dia)
            val conhecidos = s.filterNotNull()
            Conteudo(medida(num(registros.valor("rest", dia)), "bpm"), if (conhecidos.isEmpty()) t("Sem dados") else t("Média %s", num(conhecidos.average())), cores.terciario) { m ->
                Barras(s, cores.terciario, m, letras, doZero = false)
            }
        }
        "regul" -> {
            val noites = semana.mapNotNull { registros.noite(it) }
            if (noites.size < 3) semDado(t("São precisas 3 noites"))
            else {
                val inicios = noites.map { ((it.inicio + 720) % 1440).toDouble() }
                val m = inicios.average()
                val variacao = inicios.map { abs(it - m) }.average().roundToInt()
                val hora = (m.roundToInt() + 720) % 1440
                Conteudo(medida("±$variacao", "min"), t(if (largo) "Deita %s" else "Deita por volta de %s", relogio(hora)), cores.primario) { mod ->
                    Barras(semana.map { d -> registros.noite(d)?.let { maxOf(8.0, 120 - abs((it.inicio + 720) % 1440 - m)) } }, cores.primario, mod, letras)
                }
            }
        }
        "exame" -> {
            val n = foraDaReferencia(registros)
            Conteudo(medida(n.toString()), t("marcadores fora da referência"), if (n > 0) cores.terciario else cores.suave)
        }
        "seq" -> {
            val (atual, maior) = registros.sequenciaDePassos(dia)
            Conteudo(medida(atual.toString(), if (atual == 1) t("dia") else t("dias")), t("Recorde: %s", maior.toString()), cores.primario) { _ ->
                Pontos(semana.map { (registros.valor("steps", it) ?: 0.0) >= registros.meta("steps") }, cores.primario)
            }
        }
        "agua" -> {
            val bebida = registros.agua(LocalDate.now().toString())
            val alvo = registros.metaAgua()
            Conteudo(medida(num(bebida.toDouble()), "ml"), if (bebida >= alvo) t("Meta batida") else t("Faltam %s ml", num((alvo - bebida).toDouble())), cores.primario) { _ ->
                Progresso(if (alvo > 0) bebida.toFloat() / alvo else 0f, cores.primario)
            }
        }
        "passos" -> {
            val v = registros.valor("steps", dia)
            Conteudo(medida(num(v)), meta(v, registros.meta("steps")), cores.primario) { m ->
                Barras(registros.semana("steps", dia), cores.primario, m, letras, registros.meta("steps"))
            }
        }
        in setOf("hc-sinais", "hc-corpo", "hc-mov", "hc-nutri", "hc-mente", "hc-ciclo") -> {
            val ultimo = ultimoHc(registros, peca.id)
            if (ultimo == null) semDado(t("Sem registro"))
            else {
                val lido = lerHc(ultimo.first.first, ultimo.first.third, ultimo.second.first, ultimo.second.second)
                Conteudo(medida(lido.valor, lido.unidade.ifEmpty { null }), lido.nome + " · " + dataCompleta(ultimo.second.first.take(10)), cores.terciario, palavra = lido.valor.length > 8)
            }
        }
        else -> {
            val v = registros.valor(peca.id, dia)
            val cor = cores.terciario
            val (texto, unidade) = when (peca.id) {
                "km" -> num(Unidades.km(v), 1) to Unidades.uKm
                "kcal" -> num(Unidades.kcal(v)) to Unidades.uKcal
                else -> num(v) to "min"
            }
            Conteudo(medida(texto, unidade), meta(v, registros.meta(peca.id)), cor) { m ->
                Barras(registros.semana(peca.id, dia), cor, m, letras, registros.meta(peca.id))
            }
        }
    }
}
