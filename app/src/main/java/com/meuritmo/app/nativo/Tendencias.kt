package com.meuritmo.app.nativo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private data class Medida(val chave: String, val nome: String, val unidade: String, val casas: Int, val terciaria: Boolean, val sentido: Int, val corte: Int)

private val grupos = listOf(
    "Atividade" to listOf(
        Medida("steps", "Passos", "passos", 0, false, 1, 3),
        Medida("min", "Minutos ativos", "min", 0, true, 1, 3),
        Medida("kcal", "Calorias ativas", "kcal", 0, false, 1, 3),
        Medida("km", "Distância", "km", 1, true, 1, 3),
        Medida("load", "Carga de cardio", "pontos", 0, true, 0, 3)
    ),
    "Sono" to listOf(Medida("sleep", "Duração do sono", "h", 1, false, 1, 3)),
    "Coração" to listOf(
        Medida("rest", "Frequência em repouso", "bpm", 0, true, -1, 3),
        Medida("hr", "Batimentos no sono", "bpm", 0, true, -1, 3),
        Medida("fc", "Frequência fora do sono", "bpm", 0, true, 0, 3),
        Medida("spo2", "Oxigênio no sangue", "%", 0, false, 1, 1)
    ),
    "Corpo" to listOf(
        Medida("weight", "Peso", "kg", 1, false, 0, 1),
        Medida("stress", "Estresse", "de 100", 0, true, -1, 3),
        Medida("energy", "Energia estimada", "de 100", 0, false, 1, 3)
    )
)

private fun converte(chave: String, v: Double?) = when (chave) {
    "km" -> Unidades.km(v)
    "kcal" -> Unidades.kcal(v)
    "weight" -> Unidades.kg(v)
    else -> v
}

private fun unidadeDe(chave: String, unidade: String) = when (chave) {
    "km" -> Unidades.uKm
    "kcal" -> Unidades.uKcal
    "weight" -> Unidades.uKg
    else -> t(unidade)
}

private val plural = Regex("^(passos|minutos|batimentos|calorias|treinos)")
private val feminino = Regex("^(distância|duração|frequência|carga|energia|variabilidade|regularidade|temperatura|pressão)")

/** O artigo só existe em português; nos outros idiomas vai o nome. */
private fun comArtigo(nome: String): String {
    if (Idioma.codigo() != "pt") return t(nome).lowercase()
    val x = nome.lowercase()
    val artigo = if (x.startsWith("calorias")) "as " else if (plural.containsMatchIn(x)) "os " else if (feminino.containsMatchIn(x)) "a " else "o "
    return artigo + x
}

private fun maiuscula(s: String) = s.replaceFirstChar { it.uppercase() }

private fun percentual(texto: String) = texto.filter { it.isDigit() || it == '-' || it == ',' || it == '.' }.replace(',', '.').toDoubleOrNull() ?: 0.0

private fun media(v: Double?, item: Tendencia) = "${numFixo(converte(item.chave, v), item.casas)} ${unidadeDe(item.chave, item.unidade)}".trim()

private fun mediaSemana(item: Comparacao) = "${numFixo(converte(item.chave, item.x), item.casas)} ${unidadeDe(item.chave, item.unidade)}".trim()

private fun mediaAntes(item: Comparacao) = "${numFixo(converte(item.chave, item.y), item.casas)} ${unidadeDe(item.chave, item.unidade)}".trim()

private fun mudou(texto: String): String {
    val resto = texto.drop(1).trim()
    return when {
        texto.startsWith("▲") -> t("alta de %s", resto)
        texto.startsWith("▼") -> t("queda de %s", resto)
        else -> texto
    }
}

private fun verbo(nome: String) = t(if (Idioma.codigo() == "pt" && plural.containsMatchIn(nome.lowercase())) "foram" else "foi")

private class Slide(val rotulo: String, val fala: String, val treino: Boolean, val conteudo: @Composable () -> Unit)

@Composable
internal fun TelaTendencias(registros: Registros, ir: (String) -> Unit = {}) {
    val cores = LocalCores.current
    var periodo by rememberSaveable { mutableIntStateOf(30) }
    val todas = remember(registros, periodo, Idioma.escolha) {
        grupos.map { (nome, medidas) ->
            nome to medidas.map { m -> m to registros.calc.tendencia(m.chave, m.nome, m.unidade, m.casas, m.terciaria, m.sentido, m.corte, periodo) }
        }
    }
    val planas = todas.flatMap { it.second }.map { it.second }
    Colunas {
        Inteira {
            Titulo(t("Tendências"))
            val opcoes = listOf(30, 90, 365)
            Segmento(listOf(t("30 dias"), t("90 dias"), t("1 ano")), opcoes.indexOf(periodo)) { periodo = opcoes[it] }
        }
        Inteira {
            if (registros.prefs.brotoTendencias) BrotoDasTendencias(registros, planas, periodo) else ResumoDasTendencias(registros, planas, periodo)
        }
        todas.forEach { (nomeDoGrupo, medidas) ->
            Inteira { Secao(t(nomeDoGrupo)) }
            medidas.forEach { (m, x) -> CartaoDaTendencia(m, x, periodo, registros.ultimoDia, ir) }
        }
        Inteira { CartoesDaSemana(registros, ir) }
        Inteira { Texto(t("A linha é a média móvel de 7 dias e os pontos são os valores diários. Cor neutra indica mudança que sozinha não é boa nem ruim."), Letra.nota, cores.suave, Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) }
    }
}

@Composable
private fun CartaoDaTendencia(m: Medida, x: Tendencia, periodo: Int, ultimo: String, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val cor = if (m.terciaria) cores.terciario else cores.primario
    val corDoTexto = when (x.bom) {
        true -> cores.bom
        false -> cores.erro
        null -> cores.suave
    }
    Cartao(abrir = { ir(if (m.chave == "rest" || m.chave == "fc") "fc" else if (m.chave == "weight") "weight" else if (m.chave == "energy") "energia" else if (m.chave == "load") "carga" else if (m.chave == "stress") "estresse" else if (m.chave == "sleep") "sono" else "medida/${m.chave}") }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Texto(t(m.nome), Letra.cartao, cor, Modifier.weight(1f))
            Texto(x.texto, Letra.botao, corDoTexto)
        }
        Texto(
            buildAnnotatedString {
                append(numFixo(converte(m.chave, x.x), m.casas))
                withStyle(SpanStyle(fontSize = 14.sp)) { append(" " + t("%s em média", unidadeDe(m.chave, m.unidade))) }
            },
            Letra.numero(32f)
        )
        Texto(
            if (x.grupo == "sem") t("Registros: %d no período e %d no anterior", x.atual.size, x.anterior.size)
            else t("Antes: %s %s", numFixo(converte(m.chave, x.y), m.casas), unidadeDe(m.chave, m.unidade)),
            Letra.nota, cores.suave
        )
        GraficoDaTendencia(x.serie, t(m.nome), cor, periodo, ultimo)
    }
}

/** Pontos diários e média móvel de 7 dias. */
@Composable
private fun GraficoDaTendencia(serie: Map<String, Double>, nome: String, cor: Color, periodo: Int, ultimo: String) {
    val fim = data(ultimo) ?: LocalDate.now()
    val ini = fim.minusDays(periodo.toLong())
    val (pontos, medias) = remember(serie, periodo, ultimo) {
        val ordenada = java.util.TreeMap(serie)
        val recentes = ordenada.tailMap(ini.toString(), false).entries.mapNotNull { (d, v) -> data(d)?.let { it to v } }
        recentes to recentes.map { (d, _) -> d to ordenada.subMap(d.minusDays(6).toString(), true, d.toString(), true).values.average() }
    }
    if (pontos.size < 2) return
    val lo = pontos.minOf { it.second }
    val hi = pontos.maxOf { it.second }
    val descricao = t("%s: valores diários e média móvel de 7 dias", nome)
    Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(70.dp).semantics { contentDescription = descricao }) {
        fun ponto(d: LocalDate, v: Double): Offset {
            val x = (ChronoUnit.DAYS.between(ini, d).toFloat() / periodo * 296 + 2) / 300 * size.width
            val y = (66 - ((v - lo) / (hi - lo).let { if (it == 0.0) 1.0 else it } * 60).toFloat()) / 70 * size.height
            return Offset(x, y)
        }
        pontos.forEach { (d, v) -> drawCircle(cor.copy(alpha = 0.3f), (if (periodo > 90) 1f else 2f).dp.toPx(), ponto(d, v)) }
        val caminho = Path()
        medias.forEachIndexed { i, (d, v) ->
            val p = ponto(d, v)
            if (i > 0 && ChronoUnit.DAYS.between(medias[i - 1].first, d) <= 7) caminho.lineTo(p.x, p.y) else caminho.moveTo(p.x, p.y)
        }
        drawPath(caminho, cor, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
    }
}

private val gruposDoResumo = listOf("mel" to "Melhorando", "pio" to "Piorando", "est" to "Estável", "out" to "Outras mudanças", "sem" to "Sem base suficiente")

@Composable
private fun ResumoDasTendencias(registros: Registros, todas: List<Tendencia>, periodo: Int) {
    val cores = LocalCores.current
    Cartao {
        Texto(t("Últimos %s até %s, comparados ao período anterior", if (periodo == 365) t("12 meses") else t("%d dias", periodo), dataCompleta(registros.ultimoDia)), Letra.nota, cores.suave)
        gruposDoResumo.forEach { (grupo, titulo) ->
            val l = todas.filter { it.grupo == grupo }
            if (l.isNotEmpty() || grupo == "mel" || grupo == "pio" || grupo == "est") {
                Texto(t(titulo), Letra.botao, when (grupo) { "mel" -> cores.bom; "pio" -> cores.erro; else -> cores.texto }, Modifier.padding(top = 10.dp))
                Texto(
                    if (l.isEmpty()) t("Nenhuma") else l.joinToString(", ") { if (grupo == "est" || grupo == "sem") t(it.nome) else "${t(it.nome)} ${it.texto}" },
                    Letra.apoio, cores.suave
                )
            }
        }
    }
}

@Composable
private fun LinhaDoSlide(nome: String, apoio: String, valor: String, bom: Boolean?) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x1CFFFFFF))
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Texto(nome, Letra.corpo, Color.White)
            if (apoio.isNotEmpty()) Texto(apoio, Letra.nota, Color.White.copy(alpha = 0.85f))
        }
        if (valor.isNotEmpty()) Texto(
            valor, Letra.botao,
            when (bom) { true -> Color(0xFF14301A); false -> Color(0xFF5C1A12); null -> Color(0xFF1D1B20) },
            Modifier.background(when (bom) { true -> Color(0xFFD8F5C4); false -> Color(0xFFFFD8CC); null -> Color.White }, RoundedCornerShape(999.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

private val explicaPadrao = mapOf(
    "Sono na noite seguinte" to "É a média do sono na noite depois de um dia com treino, comparada com as noites sem treino, nos últimos 12 meses. Mostra uma associação, não uma causa.",
    "Coração na noite seguinte" to "É a média dos batimentos na noite seguinte a um treino, comparada com as noites sem treino, nos últimos 12 meses. Associação, não causa.",
    "Passos no dia" to "É a média de passos nos dias em que você treinou, comparada com os dias sem treino, nos últimos 12 meses.",
    "Estresse no dia" to "É a média de estresse nos dias de treino, comparada com os dias sem, nos últimos 12 meses. Associação, não causa."
)

private val rotuloDoPadrao = mapOf("Sono na noite seguinte" to "Sono", "Coração na noite seguinte" to "Coração", "Passos no dia" to "Passos", "Estresse no dia" to "Estresse")

@Composable
private fun BrotoDasTendencias(registros: Registros, todas: List<Tendencia>, periodo: Int) {
    val mel = todas.filter { it.grupo == "mel" }.map { it.nome }
    val pio = todas.filter { it.grupo == "pio" }.map { it.nome }
    val quando = t(if (periodo == 365) "No último ano" else if (periodo == 90) "Nos últimos 90 dias" else "Nos últimos 30 dias")
    val melhor = todas.filter { it.grupo == "mel" }.maxByOrNull { kotlin.math.abs(percentual(it.texto)) }
    val pior = todas.filter { it.grupo == "pio" }.maxByOrNull { kotlin.math.abs(percentual(it.texto)) }
    val outraMelhor = todas.filter { it.grupo == "mel" && it.chave != melhor?.chave }.maxByOrNull { kotlin.math.abs(percentual(it.texto)) }
    val falaDoPeriodo = when {
        melhor != null && pior != null -> t("%s, %s e %s.", quando, if (mel.size == 1) t("1 medida melhorou") else t("%d medidas melhoraram", mel.size), if (pio.size == 1) t("1 pede atenção") else t("%d pedem atenção", pio.size)) + "|" +
            t("%s %s de %s para %s, %s. %s %s de %s para %s, %s.", maiuscula(comArtigo(melhor.nome)), verbo(melhor.nome), media(melhor.y, melhor), media(melhor.x, melhor), mudou(melhor.texto), maiuscula(comArtigo(pior.nome)), verbo(pior.nome), media(pior.y, pior), media(pior.x, pior), mudou(pior.texto))
        melhor != null && outraMelhor != null -> t("%s, %s.", quando, if (mel.size == 1) t("1 medida melhorou") else t("%d medidas melhoraram", mel.size)) + "|" +
            t("%s %s de %s para %s, %s. %s %s de %s para %s, %s.", maiuscula(comArtigo(melhor.nome)), verbo(melhor.nome), media(melhor.y, melhor), media(melhor.x, melhor), mudou(melhor.texto), maiuscula(comArtigo(outraMelhor.nome)), verbo(outraMelhor.nome), media(outraMelhor.y, outraMelhor), media(outraMelhor.x, outraMelhor), mudou(outraMelhor.texto))
        melhor != null -> t("%s, %s %s de %s para %s, %s.", quando, comArtigo(melhor.nome), verbo(melhor.nome), media(melhor.y, melhor), media(melhor.x, melhor), mudou(melhor.texto)) + "|" + t("Continue assim.")
        pior != null -> t("%s, %s.", quando, if (pio.size == 1) t("1 medida pede atenção") else t("%d medidas pedem atenção", pio.size)) + "|" +
            t("%s %s de %s para %s, %s.", maiuscula(comArtigo(pior.nome)), verbo(pior.nome), media(pior.y, pior), media(pior.x, pior), mudou(pior.texto))
        else -> t("%s, as medidas ficaram parecidas com o período anterior.", quando) + "|" + t("Manter a constância também conta.")
    }
    val slides = mutableListOf(
        Slide("Período", falaDoPeriodo, false) {
            val blocos = gruposDoResumo.mapNotNull { (g, titulo) -> todas.filter { it.grupo == g }.takeIf { it.isNotEmpty() }?.let { Triple(g, titulo, it) } }
            if (blocos.isEmpty()) Texto(t("Ainda não tenho base para comparar este período."), Letra.apoio, Color.White)
            blocos.forEach { (g, titulo, l) ->
                Texto(t(titulo), Letra(12f, 16f, 700), Color.White, Modifier.padding(start = 8.dp, top = 10.dp))
                l.forEach { LinhaDoSlide(t(it.nome), "", if (g == "est" || g == "sem") "" else it.texto, when (g) { "mel" -> true; "pio" -> false; else -> null }) }
            }
        }
    )
    val comparacoes = remember(registros) { registros.calc.comparacoes() }
    val padroes = remember(registros) { registros.calc.padroes() }
    if (registros.prefs.brotoSemana) {
        val itens = comparacoes
        val com = itens.filter { it.x != null && it.y != null }
        val melS = com.filter { it.sentido > 0 }.map { it.nome }
        val pioS = com.filter { it.sentido < 0 }.map { it.nome }
        val melhorS = com.filter { it.sentido > 0 }.maxByOrNull { kotlin.math.abs(percentual(it.texto)) }
        val piorS = com.filter { it.sentido < 0 }.maxByOrNull { kotlin.math.abs(percentual(it.texto)) }
        val falaS = when {
            melhorS != null && piorS != null -> t("Nesta semana, %s %s de %s para %s, %s.", comArtigo(melhorS.nome), verbo(melhorS.nome), mediaAntes(melhorS), mediaSemana(melhorS), mudou(melhorS.texto)) + "|" + t("%s %s de %s para %s, %s.", maiuscula(comArtigo(piorS.nome)), verbo(piorS.nome), mediaAntes(piorS), mediaSemana(piorS), mudou(piorS.texto))
            melhorS != null -> t("Nesta semana, %s %s de %s para %s, %s.", comArtigo(melhorS.nome), verbo(melhorS.nome), mediaAntes(melhorS), mediaSemana(melhorS), mudou(melhorS.texto)) + "|" + t("%d medidas melhoraram nesta comparação.", com.count { it.sentido > 0 })
            piorS != null -> t("Nesta semana, %s %s de %s para %s, %s.", comArtigo(piorS.nome), verbo(piorS.nome), mediaAntes(piorS), mediaSemana(piorS), mudou(piorS.texto)) + "|" + t("%d medidas pedem atenção nesta comparação.", com.count { it.sentido < 0 })
            else -> t("Sua semana ficou parecida com a anterior.") + "|" + t("Seguimos no ritmo.")
        }
        slides.add(
            Slide("Semana", falaS, false) {
                itens.forEach { c ->
                    val unidade = unidadeDe(c.chave, c.unidade)
                    LinhaDoSlide(
                        t(c.nome), if (c.x == null) t("sem dados") else "${numFixo(converte(c.chave, c.x), c.casas)} $unidade".trim(),
                        c.texto, if (c.sentido > 0) true else if (c.sentido < 0) false else null
                    )
                }
                Texto(t("7 dias até %s, comparados com os 7 anteriores.", dataCompleta(registros.ultimoDia)), Letra.nota, Color.White.copy(alpha = 0.85f), Modifier.padding(top = 12.dp))
            }
        )
        padroes.forEach { q ->
            val un = { v: Double -> "${numFixo(v, q.casas)} ${t(q.unidade)}".trim() }
            val fala = t("Nos dias com treino, %s ficou em %s, com %d dias.", t(q.nome).lowercase(), un(q.medias[0]), q.dias[0]) + "|" + t("Nos dias sem treino, ficou em %s, com %d dias.", un(q.medias[1]), q.dias[1])
            slides.add(
                Slide(rotuloDoPadrao[q.nome] ?: q.nome, fala, true) {
                    Texto(t(q.nome), Letra(12f, 16f, 700), Color.White, Modifier.padding(start = 8.dp, top = 10.dp))
                    LinhaDoSlide(t("Com treino"), t("%d dias", q.dias[0]), un(q.medias[0]), null)
                    LinhaDoSlide(t("Sem treino"), t("%d dias", q.dias[1]), un(q.medias[1]), null)
                    Texto(t(explicaPadrao.getValue(q.nome)), Letra.nota, Color.White.copy(alpha = 0.85f), Modifier.padding(top = 12.dp))
                }
            )
        }
    }
    var escolhido by rememberSaveable { mutableIntStateOf(0) }
    var aberto by rememberSaveable { mutableStateOf(false) }
    val i = escolhido.coerceIn(0, slides.lastIndex)
    val slide = slides[i]
    val humor = if (slide.treino) "coach" else if (pio.size > mel.size) "alerta" else if (mel.isNotEmpty() && pio.isEmpty()) "feliz" else "calmo"
    CartaoFalante(humor, slide.fala) {
        Texto(
            t("Últimos %s até %s, comparados ao período anterior", if (periodo == 365) t("12 meses") else t("%d dias", periodo), dataCompleta(registros.ultimoDia)),
            Letra.apoio, Color.White.copy(alpha = 0.9f), Modifier.padding(bottom = 8.dp)
        )
        Column {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)).background(Color(0x24FFFFFF)).clickable { aberto = !aberto }
                    .semantics { stateDescription = if (aberto) "aberto" else "fechado" }.padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Texto(t(if (aberto) "Ver menos" else "Ver mais"), Letra.botao, Color.White, Modifier.weight(1f))
                Box(Modifier.size(24.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) { Texto(slides.size.toString(), Letra(12f, 16f, 700), Color(0xFF1D1B20)) }
                Simbolo(Simbolos.KEYBOARD_ARROW_DOWN, Color.White, 24.dp)
            }
            AnimatedVisibility(aberto, enter = expandVertically(tween(220)), exit = shrinkVertically(tween(180))) {
                Column {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        slides.forEachIndexed { k, s ->
                            val on = k == i
                            Box(
                                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(999.dp)).background(if (on) Color.White else Color(0x24FFFFFF))
                                    .clickable { escolhido = k }.semantics { stateDescription = if (on) "✓" else "" }.padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) { Texto(t(s.rotulo), Letra.botao, if (on) Color(0xFF1D1B20) else Color.White) }
                        }
                    }
                    slide.conteudo()
                }
            }
        }
    }
}
