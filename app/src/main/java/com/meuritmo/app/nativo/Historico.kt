package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth

internal data class MedidaDoHistorico(val chave: String, val nome: String, val unidade: String, val casas: Int)

internal val medidasDoHistorico = listOf(
    MedidaDoHistorico("spo2", "Oxigênio no sangue", "%", 0),
    MedidaDoHistorico("energy", "Energia estimada", "de 100", 0),
    MedidaDoHistorico("steps", "Passos", "passos", 0),
    MedidaDoHistorico("sleep", "Sono", "h", 1),
    MedidaDoHistorico("hr", "Batimentos no sono", "bpm", 0),
    MedidaDoHistorico("fc", "Frequência cardíaca", "bpm", 0),
    MedidaDoHistorico("weight", "Peso", "kg", 1),
    MedidaDoHistorico("stress", "Estresse", "de 100", 0),
    MedidaDoHistorico("kcal", "Calorias ativas", "kcal", 0),
    MedidaDoHistorico("km", "Distância", "km", 1),
    MedidaDoHistorico("min", "Minutos ativos", "min", 0),
    MedidaDoHistorico("load", "Carga de cardio", "pontos", 0),
    MedidaDoHistorico("rest", "Frequência em repouso", "bpm", 0)
)

internal fun medidaDoHistorico(chave: String) = medidasDoHistorico.firstOrNull { it.chave == chave || (chave == "rep" && it.chave == "rest") }

internal fun chaveDaSerie(chave: String) = if (chave == "rep") "rest" else chave

@Composable
internal fun BotaoHistorico(abrir: () -> Unit) {
    BotaoTonal(t("Histórico"), Modifier.fillMaxWidth().padding(top = 8.dp), onClick = abrir)
}

@Composable
internal fun TelaMedida(registros: Registros, chave: String, dia: String, mudarDia: (String) -> Unit, voltar: () -> Unit, ir: (String) -> Unit) {
    val medida = medidaDoHistorico(chave) ?: return Aviso(t("Esta tela ainda abre no ícone Meu Ritmo."))
    val serie = registros.serie(chaveDaSerie(chave))
    val cores = LocalCores.current
    var periodo by rememberSaveable { mutableIntStateOf(30) }
    val fim = registros.ultimoDia
    val faixa = serie.filterKeys { periodo == 0 || it > diaMenos(fim, periodo) }
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t(medida.nome))
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
            BotaoHistorico { ir("historico/$chave") }
        }
        Cartao {
            val atual = registros.valor(chaveDaSerie(chave), dia)
            Texto(if (atual != null) t("Nesta data") else t("Sem registro nesta data"), Letra.nota, cores.suave)
            Texto("${num(atual, medida.casas)} ${t(medida.unidade)}".trim(), Letra.numero(36f))
        }
        Inteira {
            val opcoes = listOf(7 to t("7 dias"), 30 to t("30 dias"), 365 to t("1 ano"), 0 to t("Tudo"))
            Segmento(opcoes.map { it.second }, opcoes.indexOfFirst { it.first == periodo }) { periodo = opcoes[it].first }
        }
        if (faixa.isEmpty()) Aviso(t("Sem registros neste período."))
        else Cartao {
            Texto(t("Média do período"), Letra.nota, cores.suave)
            Texto("${num(faixa.values.average(), medida.casas)} ${t(medida.unidade)}".trim(), Letra.numero(32f))
            Linha(faixa.values.toList(), cores.primario, Modifier.fillMaxWidth().padding(vertical = 10.dp).height(120.dp))
            Linha2(t("Menor"), num(faixa.values.min(), medida.casas))
            Linha2(t("Maior"), num(faixa.values.max(), medida.casas))
            Linha2(t("Dias com registro"), faixa.size.toString())
        }
        if (periodo > 0) {
            val atual = serie.filterKeys { it > diaMenos(fim, periodo) && it <= fim }
            val anterior = serie.filterKeys { it > diaMenos(fim, periodo * 2) && it <= diaMenos(fim, periodo) }
            if (atual.isEmpty() || anterior.isEmpty()) Aviso(t("Sem dados suficientes para comparar com o período anterior."))
            else Cartao {
                val mediaA = atual.values.average()
                val mediaB = anterior.values.average()
                val dif = mediaA - mediaB
                val rotulo = if (periodo == 365) t("1 ano") else t("%d dias", periodo)
                Texto(t("Comparação de %s", rotulo), Letra.cartao)
                Texto("${if (dif > 0) "+" else ""}${num(dif, medida.casas)} ${t(medida.unidade)}".trim(), Letra.numero(28f))
                if (mediaB != 0.0) Texto("${if (dif > 0) "+" else ""}${num(dif / mediaB * 100)}%", Letra.apoio, cores.suave)
                Linha2(t("Últimos %s (%d registros)", rotulo, atual.size), num(mediaA, medida.casas))
                Linha2(t("%s anteriores (%d registros)", rotulo, anterior.size), num(mediaB, medida.casas))
            }
        }
    }
}

@Composable
internal fun TelaHistorico(registros: Registros, chave: String, mudarDia: (String) -> Unit, voltar: () -> Unit) {
    val medida = medidaDoHistorico(chave)
    val serie = registros.serie(chaveDaSerie(chave))
    val cores = LocalCores.current
    if (medida == null) return Aviso(t("Esta tela ainda abre no ícone Meu Ritmo."))
    if (serie.isEmpty()) {
        Colunas {
            Inteira { Voltar(voltar = voltar); Titulo(t("Histórico")) }
            Aviso(t("Nenhum registro ainda."))
        }
        return
    }
    val ultimo = serie.lastKey()
    val primeiro = serie.firstKey()
    var mes by rememberSaveable { mutableStateOf(ultimo.take(7)) }
    var escolhido by rememberSaveable { mutableStateOf(serie.keys.lastOrNull { it.startsWith(mes) } ?: ultimo) }
    var dias by rememberSaveable { mutableIntStateOf(30) }
    var deTexto by rememberSaveable { mutableStateOf("") }
    var ateTexto by rememberSaveable { mutableStateOf("") }
    var agrupar by rememberSaveable { mutableStateOf("d") }
    var verTodos by rememberSaveable { mutableStateOf(false) }
    val ym = runCatching { YearMonth.parse(mes) }.getOrDefault(YearMonth.from(LocalDate.parse(ultimo)))
    val doMes = serie.filterKeys { it.startsWith(ym.toString()) }
    val atePadrao = ultimo
    val dePadrao = if (dias == 0) primeiro else diaMenos(atePadrao, dias - 1)
    val de = deTexto.ifBlank { dePadrao }
    val ate = ateTexto.ifBlank { atePadrao }
    val faixa = serie.filterKeys { it >= de && it <= ate }
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Histórico"))
            Texto(t(medida.nome), Letra.apoio, cores.suave, Modifier.padding(start = 4.dp, bottom = 8.dp))
        }
        Cartao {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Texto("‹", Letra.botao, cores.primario, Modifier.clickable {
                    val ant = ym.minusMonths(1)
                    if (ant.toString() >= primeiro.take(7)) { mes = ant.toString(); escolhido = serie.keys.lastOrNull { it.startsWith(mes) } ?: escolhido }
                }.padding(8.dp))
                val contextoMes = androidx.compose.ui.platform.LocalContext.current
                Texto(mesAno(ym.atDay(1).toString()), Letra.cartao, modifier = Modifier.clickable {
                    android.app.DatePickerDialog(contextoMes, { _, ano, mesEscolhido, _ ->
                        val novo = "%04d-%02d".format(ano, mesEscolhido + 1)
                        if (novo >= primeiro.take(7) && novo <= ultimo.take(7)) {
                            mes = novo
                            escolhido = serie.keys.lastOrNull { it.startsWith(mes) } ?: escolhido
                        }
                    }, ym.year, ym.monthValue - 1, 1).show()
                })
                Texto("›", Letra.botao, cores.primario, Modifier.clickable {
                    val prox = ym.plusMonths(1)
                    if (prox.toString() <= ultimo.take(7)) { mes = prox.toString(); escolhido = serie.keys.lastOrNull { it.startsWith(mes) } ?: escolhido }
                }.padding(8.dp))
            }
            val inicio = ym.atDay(1).dayOfWeek.value % 7
            val lo = doMes.values.minOrNull() ?: 0.0
            val hi = doMes.values.maxOrNull() ?: 1.0
            Column {
                Row(Modifier.fillMaxWidth()) {
                    listOf("D", "S", "T", "Q", "Q", "S", "S").forEach { Texto(it, Letra.nota, cores.suave, Modifier.weight(1f), alinhar = androidx.compose.ui.text.style.TextAlign.Center) }
                }
                val celulas = List(inicio) { null } + (1..ym.lengthOfMonth()).map { ym.atDay(it).toString() }
                celulas.chunked(7).forEach { semana ->
                    Row(Modifier.fillMaxWidth()) {
                        semana.forEach { d ->
                            val v = d?.let { serie[it] }
                            val peso = if (v != null && hi > lo) ((v - lo) / (hi - lo)).toFloat() else 0.4f
                            Box(
                                Modifier.weight(1f).height(40.dp).padding(2.dp).clip(RoundedCornerShape(10.dp))
                                    .background(if (d == escolhido) cores.primario else if (v != null) cores.primario.copy(alpha = 0.18f + 0.5f * peso) else cores.alto)
                                    .clickable(enabled = v != null) { if (d != null) escolhido = d },
                                contentAlignment = Alignment.Center
                            ) { Texto(d?.takeLast(2)?.trimStart('0').orEmpty(), Letra.nota, if (d == escolhido) cores.sobrePrimario else cores.texto) }
                        }
                        repeat(7 - semana.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
            Texto(t("Cor mais forte indica valor mais alto no mês."), Letra.nota, cores.suave, Modifier.padding(top = 8.dp))
        }
        val valor = serie[escolhido]
        if (valor != null) Cartao {
            Texto(dataCompleta(escolhido), Letra.nota, cores.suave)
            Texto("${num(valor, medida.casas)} ${t(medida.unidade)}".trim(), Letra.numero(32f))
            val ordenada = serie.entries.toList()
            val indice = ordenada.indexOfFirst { it.key == escolhido }
            val anterior = if (indice > 0) ordenada[indice - 1] else null
            if (anterior != null) {
                val dif = valor - anterior.value
                Texto(t("%s%s em relação a %s", if (dif > 0) "+" else "", num(dif, medida.casas), dataMedia(anterior.key)), Letra.apoio, cores.suave)
            }
            val mediaMes = if (doMes.isEmpty()) null else doMes.values.average()
            Texto(t("Média do mês: %s %s, em %d registros", num(mediaMes, medida.casas), t(medida.unidade), doMes.size), Letra.apoio, cores.suave)
            BotaoTonal(t("Abrir este dia"), Modifier.padding(top = 8.dp)) { mudarDia(escolhido); voltar() }
        }
        Inteira { Secao(t("Período")) }
        Inteira {
            val opcoes = listOf(7 to t("7 dias"), 30 to t("30 dias"), 90 to t("90 dias"), 365 to t("1 ano"), 0 to t("Tudo"))
            Segmento(opcoes.map { it.second }, opcoes.indexOfFirst { it.first == dias }.coerceAtLeast(0)) {
                dias = opcoes[it].first
                deTexto = ""
                ateTexto = ""
            }
        }
        Cartao {
            CampoHistorico(de, { deTexto = it }, t("De"))
            CampoHistorico(ate, { ateTexto = it }, t("Até"))
        }
        Cartao {
            Texto(t("Média do período"), Letra.nota, cores.suave)
            Texto("${num(if (faixa.isEmpty()) null else faixa.values.average(), medida.casas)} ${t(medida.unidade)}".trim(), Letra.numero(32f))
            val duracaoDias = runCatching {
                java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(de), LocalDate.parse(ate)).toInt() + 1
            }.getOrDefault(0)
            val antes = if (duracaoDias > 0) serie.filterKeys { it >= diaMenos(de, duracaoDias) && it < de } else emptyMap()
            if (faixa.isNotEmpty() && antes.isNotEmpty()) {
                val dif = faixa.values.average() - antes.values.average()
                Texto(t("%s%s em relação ao período anterior", if (dif > 0) "+" else "", num(dif, medida.casas)), Letra.apoio, cores.suave)
            }
            if (faixa.size > 1) Linha(faixa.values.toList(), cores.primario, Modifier.fillMaxWidth().padding(vertical = 8.dp).height(100.dp))
            Linha2(t("Menor"), num(faixa.values.minOrNull(), medida.casas))
            Linha2(t("Maior"), num(faixa.values.maxOrNull(), medida.casas))
            Linha2(t("Dias com registro"), faixa.size.toString())
        }
        Cartao {
            Texto(t("Registros"), Letra.cartao)
            Segmento(listOf(t("Por dia"), t("Por semana"), t("Por mês")), listOf("d", "s", "m").indexOf(agrupar)) { agrupar = listOf("d", "s", "m")[it] }
            val grupos = faixa.entries.groupBy { (d, _) ->
                when (agrupar) {
                    "m" -> d.take(7)
                    "s" -> {
                        val data = LocalDate.parse(d)
                        data.minusDays((data.dayOfWeek.value % 7).toLong()).toString()
                    }
                    else -> d
                }
            }.toList().reversed()
            if (grupos.isEmpty()) Texto(t("Sem registros neste período."), Letra.nota, cores.suave, Modifier.padding(top = 8.dp))
            val visiveis = if (verTodos) grupos else grupos.take(15)
            visiveis.forEach { (chaveGrupo, itens) ->
                val rotulo = when (agrupar) {
                    "m" -> mesAno(chaveGrupo + "-01")
                    "s" -> t("Semana de %s", dataMedia(chaveGrupo))
                    else -> dataCompleta(chaveGrupo)
                }
                val extra = if (agrupar != "d") " · ${itens.size} d" else ""
                Linha2(rotulo, "${num(itens.map { it.value }.average(), medida.casas)} ${t(medida.unidade)}$extra".trim())
            }
            if (grupos.size > 15 && !verTodos) BotaoTonal(t("Ver os outros %d", grupos.size - 15), Modifier.padding(top = 8.dp)) { verTodos = true }
        }
    }
}

@Composable
private fun CampoHistorico(valor: String, mudar: (String) -> Unit, rotulo: String) {
    val cores = LocalCores.current
    androidx.compose.foundation.text.BasicTextField(
        value = valor,
        onValueChange = mudar,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        textStyle = androidx.compose.ui.text.TextStyle(color = cores.texto),
        decorationBox = { inner ->
            Column {
                Texto(rotulo, Letra.nota, cores.suave)
                inner()
            }
        }
    )
}

@Composable
internal fun GraficoDeHoras(valores: List<Double>, cor: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(84.dp)) {
        val topo = valores.maxOrNull()?.takeIf { it > 0 } ?: return@Canvas
        val largura = size.width / 24f
        valores.forEachIndexed { i, v ->
            if (v > 0) {
                val h = (v / topo * size.height * 0.82f).toFloat().coerceAtLeast(3f)
                drawRoundRect(cor, Offset(i * largura + 2f, size.height - h - 8f), androidx.compose.ui.geometry.Size(largura * 0.55f, h), androidx.compose.ui.geometry.CornerRadius(4f, 4f))
            }
        }
    }
}
