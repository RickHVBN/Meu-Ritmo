package com.meuritmo.app.nativo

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
import kotlin.math.roundToInt

/** Widgets do HTML que saem direto dos registros. Os calculados só pela versão atual ficam fora. */
private val nomes = mapOf(
    "sono" to "Sono",
    "ativ" to "Atividade diária",
    "fc" to "Frequência cardíaca",
    "treino" to "Treinos da semana",
    "weight" to "Composição corporal",
    "hr" to "Batimentos no sono",
    "spo2" to "Oxigênio no sangue",
    "seq" to "Sequência de passos",
    "passos" to "Passos",
    "agua" to "Água",
    "km" to "Distância",
    "kcal" to "Calorias ativas",
    "min" to "Minutos ativos"
)

private val padrao = listOf("sono" to "s", "ativ" to "w", "fc" to "w", "treino" to "w", "weight" to "s", "hr" to "s", "spo2" to "s", "passos" to "w", "agua" to "w")

private val areaDoWidget = mapOf("sono" to "sono", "hr" to "sono", "fc" to "vitais", "spo2" to "vitais", "weight" to "nutri", "agua" to "nutri")

private data class Peca(val id: String, val largo: Boolean)

private fun escolhidos(registros: Registros): List<Peca> {
    val salvos = registros.estado.optJSONArray("widgets")
    val lista = if (salvos == null) emptyList() else (0 until salvos.length()).mapNotNull { i ->
        val item = salvos.optJSONArray(i) ?: return@mapNotNull null
        item.optString(0) to item.optString(1)
    }
    return lista.ifEmpty { padrao }.filter { it.first in nomes }.map { Peca(it.first, it.second == "w") }
}

/** Mesma ordem de preenchimento do grid-auto-flow dense. */
private fun linhas(pecas: List<Peca>): List<List<Peca>> {
    val linhas = mutableListOf<MutableList<Peca>>()
    pecas.forEach { peca ->
        val vaga = if (peca.largo) null else linhas.firstOrNull { it.size == 1 && !it[0].largo }
        if (vaga != null) vaga.add(peca) else linhas.add(mutableListOf(peca))
    }
    return linhas
}

@Composable
internal fun Resumo(registros: Registros, dia: String, abrir: (String) -> Unit) {
    val nome = registros.perfil.optString("apelido").takeIf { registros.perfil.optBoolean("usaApelido") && it.isNotBlank() }
        ?: registros.perfil.optString("nome")
    val hora = LocalTime.now().hour
    val saudacao = when (hora) {
        in 5..11 -> "Bom dia"
        in 12..17 -> "Boa tarde"
        else -> "Boa noite"
    }
    Spacer(Modifier.height(30.dp))
    Texto(if (nome.isBlank()) saudacao else "$saudacao,\n$nome", Letra.titulo, modifier = Modifier.padding(horizontal = 4.dp))
    Spacer(Modifier.height(32.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        linhas(escolhidos(registros)).forEach { linha ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                linha.forEach { peca ->
                    val forma = if (peca.largo) Modifier.weight(1f).heightIn(min = 178.dp).height(178.dp)
                    else Modifier.weight(1f).height(173.dp)
                    Widget(peca, registros, dia, forma) { abrir(areaDoWidget[peca.id] ?: "ativ") }
                }
                if (linha.size == 1 && !linha[0].largo) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private class Conteudo(
    val valor: AnnotatedString,
    val apoio: String,
    val cor: Color,
    val grafico: (@Composable (Modifier) -> Unit)? = null
)

private val unidadeDoWidget by lazy { Letra(14f, 14f, 600, rond = 0f).estilo().toSpanStyle() }

private fun medida(valor: String, unidade: String? = null) = buildAnnotatedString {
    append(valor)
    if (unidade != null) withStyle(unidadeDoWidget) { append(" $unidade") }
}

private fun horas(horas: Int, minutos: Int) = buildAnnotatedString {
    append(horas.toString())
    withStyle(unidadeDoWidget) { append("h ") }
    append("%02d".format(minutos))
}

private fun meta(valor: Double?, alvo: Double) =
    if (alvo > 0) "${((valor ?: 0.0) / alvo * 100).roundToInt()}% da meta" else "Últimos 7 dias"

@Composable
private fun Widget(peca: Peca, registros: Registros, dia: String, modifier: Modifier, abrir: () -> Unit) {
    val cores = LocalCores.current
    val sono = peca.id == "sono"
    Cartao(modifier, if (sono) cores.recipiente else cores.cartao, abrir = abrir) {
        Texto(nomes.getValue(peca.id), Letra.widget, linhas = 2)
        Spacer(Modifier.height(8.dp))
        val corDoValor = if (sono) cores.sobreRecipiente else cores.texto
        if (peca.id == "ativ") Atividade(registros, dia, peca.largo)
        else {
            val c = conteudo(peca, registros, dia)
            if (peca.largo && c.grafico != null) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(0.46f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                        Texto(c.valor, Letra.numero(44f), corDoValor)
                        Texto(c.apoio, Letra(12f, 16f, 600), c.cor, Modifier.padding(top = 2.dp))
                    }
                    Box(Modifier.weight(0.54f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                        c.grafico.invoke(Modifier.fillMaxSize())
                    }
                }
            } else {
                Texto(c.valor, Letra.numero(if (peca.largo) 44f else 31f), corDoValor)
                Texto(c.apoio, Letra(12f, 16f, 600), c.cor, Modifier.padding(top = 2.dp), linhas = 1)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    c.grafico?.invoke(Modifier.fillMaxSize())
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
                Texto(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontSize = 24.sp)) { append(num(registros.valor(chave, dia))) }
                        append(" $unidade")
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
    return when (peca.id) {
        "sono" -> {
            val v = registros.valor("sleep", dia)
            val noite = registros.noite(dia)?.takeIf { it.fases.isNotEmpty() }
            val minutos = v?.let { (it * 60).roundToInt() }
            Conteudo(
                if (minutos == null) medida("–") else horas(minutos / 60, minutos % 60),
                if (v == null) "Sem dados" else meta(v, registros.meta("sleep")),
                cores.primario
            ) { m ->
                if (noite != null) Box(m, contentAlignment = Alignment.BottomCenter) { Hipnograma(noite, Modifier.fillMaxWidth().heightIn(max = 96.dp).fillMaxHeight()) }
                else Barras(registros.semana("sleep", dia), cores.primario, m, letras, registros.meta("sleep"))
            }
        }
        "fc" -> {
            val coracao = registros.coracaoDoDia(dia)
            if (coracao == null) Conteudo(medida(num(registros.valor("fc", dia)), "bpm"), "Média do dia", cores.terciario)
            else {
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
                "${lista.size} ${if (lista.size == 1) "sessão" else "sessões"}",
                cores.terciario
            ) { m ->
                val porDia = dias.map { d -> lista.filter { it.optString(0) == d }.sumOf { it.optDouble(2, 0.0) }.takeIf { it > 0 } }
                Barras(porDia, cores.terciario, m, if (largo) dias.map(::letraDoDia) else null)
            }
        }
        "weight" -> {
            val pesos = registros.ultimos("weight", dia, 7)
            val ultimo = pesos.lastOrNull()
            if (ultimo == null) Conteudo(medida("–"), "Sem dados nesta data", cores.suave)
            else {
                val imc = registros.imc(ultimo.second)?.let { "IMC ${num(it, 1)} · " }.orEmpty()
                Conteudo(medida(num(ultimo.second, 1), "kg"), imc + dataCompleta(ultimo.first), cores.primario) { m ->
                    Barras(pesos.map { it.second }, cores.primario, m, if (largo) pesos.map { it.first.takeLast(2) } else null, doZero = false)
                }
            }
        }
        "spo2" -> {
            val leituras = registros.ultimos("spo2", dia, 7)
            val ultima = leituras.lastOrNull()
            if (ultima == null) Conteudo(medida("–"), "Sem dados nesta data", cores.suave)
            else Conteudo(medida(num(ultima.second), "%"), dataCompleta(ultima.first), cores.primario) { m ->
                Barras(leituras.map { it.second }, cores.primario, m, if (largo) leituras.map { it.first.takeLast(2) } else null, doZero = false)
            }
        }
        "hr" -> Conteudo(medida(num(registros.valor("hr", dia)), "bpm"), "Dormindo", cores.primario) { m ->
            Barras(registros.semana("hr", dia), cores.primario, m, letras, doZero = false)
        }
        "seq" -> {
            val (atual, maior) = registros.sequencia(dia)
            Conteudo(medida(atual.toString(), if (atual == 1) "dia" else "dias"), "Recorde: $maior", cores.primario) { _ ->
                Pontos(semana.map { (registros.valor("steps", it) ?: 0.0) >= registros.meta("steps") }, cores.primario)
            }
        }
        "agua" -> {
            val bebida = registros.agua(LocalDate.now().toString())
            val alvo = registros.metaAgua()
            Conteudo(medida(num(bebida.toDouble()), "ml"), if (bebida >= alvo) "Meta batida" else "Faltam ${num((alvo - bebida).toDouble())} ml", cores.primario) { _ ->
                Progresso(if (alvo > 0) bebida.toFloat() / alvo else 0f, cores.primario)
            }
        }
        "passos" -> {
            val v = registros.valor("steps", dia)
            Conteudo(medida(num(v)), meta(v, registros.meta("steps")), cores.primario) { m ->
                Barras(registros.semana("steps", dia), cores.primario, m, letras, registros.meta("steps"))
            }
        }
        else -> {
            val v = registros.valor(peca.id, dia)
            val cor = cores.terciario
            val unidade = peca.id
            Conteudo(medida(num(v, if (peca.id == "km") 1 else 0), unidade), meta(v, registros.meta(peca.id)), cor) { m ->
                Barras(registros.semana(peca.id, dia), cor, m, letras, registros.meta(peca.id))
            }
        }
    }
}
