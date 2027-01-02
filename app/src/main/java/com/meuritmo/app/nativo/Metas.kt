package com.meuritmo.app.nativo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import kotlin.math.roundToInt

internal data class MetaDiaria(val chave: String, val nome: String, val unidade: String, val passo: Double, val casas: Int, val terciaria: Boolean)

internal val metasDiarias = listOf(
    MetaDiaria("steps", "Passos", "passos", 500.0, 0, false),
    MetaDiaria("sleep", "Sono", "h", 0.5, 1, false),
    MetaDiaria("min", "Minutos ativos", "min", 10.0, 0, true),
    MetaDiaria("kcal", "Calorias ativas", "kcal", 50.0, 0, true)
)

private data class Recorde(val nome: String, val detalhe: String, val valor: String, val dia: String, val treino: String = "")

private fun recordes(r: Registros): List<Recorde> {
    fun topo(chave: String) = r.serie(chave).entries.maxByOrNull { it.value }
    fun maior(medida: (JSONArray) -> Double) = r.treinos.maxByOrNull(medida)
    val lista = mutableListOf<Recorde>()
    fun noDia(nome: String, chave: String, formato: (Double) -> String) {
        val e = topo(chave)
        lista.add(Recorde(nome, e?.let { dataCompleta(it.key) } ?: t("sem registro"), e?.let { formato(it.value) } ?: "–", e?.key ?: ""))
    }
    noDia("Mais passos", "steps") { "${num(it)} ${t("passos")}" }
    noDia("Maior distância no dia", "km") { "${num(Unidades.km(it), 1)} ${Unidades.uKm}" }
    noDia("Mais calorias ativas", "kcal") { "${num(Unidades.kcal(it))} ${Unidades.uKcal}" }
    fun treino(nome: String, medida: (JSONArray) -> Double, formato: (Double) -> String) {
        val w = maior(medida)
        lista.add(Recorde(nome, w?.let { "${it.optString(1)}, ${dataCompleta(it.optString(0))}" } ?: t("sem registro"), w?.let { formato(medida(it)) } ?: "–", w?.optString(0) ?: "", w?.let { chaveDoTreino(it) } ?: ""))
    }
    treino("Treino mais longo", { it.optDouble(2, 0.0) }) { "${num(it)} min" }
    treino("Maior distância em um treino", { it.optJSONObject(5)?.optDouble("km", 0.0) ?: 0.0 }) { "${num(Unidades.km(it), 2)} ${Unidades.uKm}" }
    treino("Treino com mais calorias", { it.optDouble(3, 0.0) }) { "${num(Unidades.kcal(it))} ${Unidades.uKcal}" }
    return lista
}

private fun valorDaMeta(chave: String, v: Double?) = if (chave == "kcal") Unidades.kcal(v) else v
private fun unidadeDaMeta(m: MetaDiaria) = if (m.chave == "kcal") Unidades.uKcal else t(m.unidade)

@Composable
internal fun TelaMetas(registros: Registros, dia: String, mudarDia: (String) -> Unit, abrirTreino: (String) -> Unit = {}, ajustar: () -> Unit) {
    val cores = LocalCores.current
    val dias = seteDias(dia)
    Colunas {
        Inteira {
            Titulo(t("Metas"))
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
        }
        CartaoDeRecordes(registros, mudarDia, abrirTreino)
        metasDiarias.forEach { m ->
            val v = registros.valor(m.chave, dia)
            val alvo = registros.meta(m.chave)
            val p = if (v != null && alvo > 0) v / alvo * 100 else 0.0
            val serie = registros.serie(m.chave)
            val fim = registros.ultimoDia
            val batidos = serie.count { it.value >= alvo && it.key > diaMenos(fim, 30) }
            val (atual, melhor) = registros.sequencia(serie.filterValues { it >= alvo }.keys)
            val cor = if (m.terciaria) cores.terciario else cores.primario
            Cartao(cor = if (p >= 100) cores.tingido(cores.terciario, 0.16f) else cores.cartao) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Texto(t(m.nome), Letra.cartao, cor)
                    val rotulo = if (p >= 100) "✓ " + t("Meta batida") else if (v == null) t("Sem registro") else "${num(p)}%"
                    Texto(
                        rotulo, Letra(12f, 20f, 600), if (p >= 100) cores.fundo else cores.sobreRecipiente,
                        Modifier.background(if (p >= 100) cores.terciario else cores.recipiente, RoundedCornerShape(999.dp)).padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                }
                Texto(
                    buildAnnotatedString {
                        append(numFixo(valorDaMeta(m.chave, v), m.casas))
                        withStyle(SpanStyle(fontSize = 14.sp, color = cores.suave)) { append("  " + t("de %s", "${numFixo(valorDaMeta(m.chave, alvo), m.casas)} ${unidadeDaMeta(m)}")) }
                    },
                    Letra.numero(36f)
                )
                Onda((p / 100).toFloat(), if (p >= 100) cores.terciario else cor, Modifier.padding(vertical = 8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    dias.forEach { d ->
                        val ok = (registros.valor(m.chave, d) ?: -1.0) >= alvo
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "${dataCompleta(d)}: ${if (ok) t("Meta batida") else ""}" }
                        ) {
                            if (ok) SeloDeForma(FormaM3.Cookie9, cores.terciario, 28.dp) { Simbolo(Simbolos.CHECK, cores.cartao, 16.dp) }
                            else Box(Modifier.padding(1.dp).size(26.dp).background(cores.linha, CircleShape))
                            Texto(d.takeLast(2).toInt().toString(), Letra(12f, 16f, 400), alinhar = TextAlign.Center)
                        }
                    }
                }
                Texto(t("%d de 30 dias. Sequência atual: %d. Maior: %d.", batidos, atual, melhor), Letra.nota, cores.suave, Modifier.padding(top = 8.dp))
            }
        }
        val (atual, melhor) = registros.sequencia(registros.treinos.map { it.optString(0) }.toSortedSet())
        Cartao {
            Texto(t("Sequência de treinos"), Letra.cartao)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Texto(t("Atual %d dias", atual))
                Texto(t("maior %d dias", melhor))
            }
        }
        Inteira { BotaoTonal(t("Ajustar metas"), Modifier.fillMaxWidth(), onClick = ajustar) }
    }
}

@Composable
private fun CartaoDeRecordes(registros: Registros, irAoDia: (String) -> Unit, abrirTreino: (String) -> Unit) {
    val cores = LocalCores.current
    val lista = recordes(registros)
    val passos = registros.serie("steps").entries.maxByOrNull { it.value }
    val longo = registros.treinos.maxByOrNull { it.optDouble(2, 0.0) }?.optDouble(2, 0.0) ?: 0.0
    var aberto by rememberSaveable { mutableStateOf(false) }

    @Composable
    fun linhas(fundo: Color, tinta: Color) {
        Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            lista.forEachIndexed { i, rec ->
                Row(
                    Modifier.fillMaxWidth().clip(cantoDeGrupo(i, lista.size, 20.dp, 8.dp)).background(fundo)
                        .clickable(enabled = rec.dia.isNotEmpty() || rec.treino.isNotEmpty()) {
                            if (rec.treino.isNotEmpty()) abrirTreino(rec.treino) else irAoDia(rec.dia)
                        }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Texto(t(rec.nome), Letra.corpo, tinta)
                        Texto(rec.detalhe, Letra.nota, tinta.copy(alpha = 0.84f))
                    }
                    Texto(rec.valor, Letra.corpo.copy(peso = 700), tinta)
                }
            }
        }
    }

    if (!registros.prefs.brotoRecordes) {
        Cartao {
            Texto(t("Recordes"), Letra.cartao)
            linhas(cores.alto, cores.texto)
        }
        return
    }
    val temDado = passos != null && passos.value > 0
    val outros = lista.filter { it.nome != "Mais passos" && it.valor != "–" && it.valor.isNotEmpty() }
    val fala = if (temDado) t("Seu recorde de passos é %s, no dia %s.", num(passos!!.value), dataCompleta(passos.key)) + "|" + when {
        outros.size >= 2 -> t("%s: %s, em %s. %s: %s.", t(outros[0].nome), outros[0].valor, outros[0].detalhe, t(outros[1].nome), outros[1].valor)
        outros.size == 1 -> t("%s: %s, em %s.", t(outros[0].nome), outros[0].valor, outros[0].detalhe)
        else -> t("Os outros recordes aparecem quando houver mais dias e treinos.")
    }
    else t("Ainda não tenho recordes seus.") + "|" + t("Com o tempo, eles aparecem aqui.")
    CartaoFalante(if (temDado || longo > 0) "coach" else "neutro", fala) {
        Texto(t("Seus recordes de atividade e treino"), Letra.apoio, Color.White)
        Column {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(999.dp)).background(Color(0x24FFFFFF))
                    .clickable { aberto = !aberto }.semantics { stateDescription = if (aberto) "aberto" else "fechado" }
                    .padding(start = 18.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Texto(t(if (aberto) "Ver menos" else "Ver recordes"), Letra.botao, Color.White, Modifier.weight(1f))
                Box(Modifier.size(28.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    Texto(lista.size.toString(), Letra(12f, 16f, 700), Color(0xFF1D1B20))
                }
                Simbolo(Simbolos.KEYBOARD_ARROW_DOWN, Color.White, 24.dp)
            }
            AnimatedVisibility(aberto, enter = expandVertically(tween(220)), exit = shrinkVertically(tween(180))) {
                linhas(Color(0x1CFFFFFF), Color.White)
            }
        }
    }
}
