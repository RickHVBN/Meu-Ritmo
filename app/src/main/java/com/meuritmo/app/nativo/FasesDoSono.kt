package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val ordemDasFases = listOf('a', 'r', 'l', 'd')
private val nomes = mapOf('a' to "Acordado", 'r' to "REM", 'l' to "Leve", 'd' to "Profundo")
private val faixas = mapOf('a' to (0 to 9), 'r' to (20 to 30), 'l' to (40 to 60), 'd' to (10 to 20))
private val textos = mapOf(
    'a' to "Inclui despertares completos e os rápidos, como ao mudar de posição. Acordar durante a noite é comum, desde que você volte a dormir.",
    'r' to "Fase ligada aos sonhos e à memória. Ela se concentra na segunda metade da noite, então noites curtas costumam cortá-la.",
    'l' to "É a transição para um sono mais estável e costuma ocupar a maior parte da noite. Nela é mais fácil acordar.",
    'd' to "A respiração e os batimentos ficam mais lentos, e o corpo se recupera. Costuma diminuir com a idade."
)

private data class Bloco(val fase: Char, val inicio: Int, val minutos: Int)

private fun blocosDaNoite(noite: Noite): Pair<List<Bloco>, List<Bloco>> {
    val curtos = mutableListOf<Bloco>()
    val blocos = mutableListOf<Bloco>()
    var sobra: Int? = null
    var pos = 0
    noite.fases.forEach { (fase, minutos) ->
        val bloco = Bloco(fase, pos, minutos)
        pos += minutos
        if (minutos < 3) {
            if (fase == 'a') curtos.add(bloco)
            val ultimo = blocos.lastOrNull()
            if (ultimo != null) blocos[blocos.lastIndex] = ultimo.copy(minutos = bloco.inicio + bloco.minutos - ultimo.inicio)
            else if (sobra == null) sobra = bloco.inicio
        } else {
            val inicio = sobra ?: bloco.inicio
            sobra = null
            val ultimo = blocos.lastOrNull()
            if (ultimo != null && ultimo.fase == fase) blocos[blocos.lastIndex] = ultimo.copy(minutos = bloco.inicio + bloco.minutos - ultimo.inicio)
            else blocos.add(Bloco(fase, inicio, bloco.inicio + bloco.minutos - inicio))
        }
    }
    return blocos to curtos
}

@Composable
internal fun TelaFasesDoSono(registros: Registros, dia: String, voltar: () -> Unit) {
    val cores = LocalCores.current
    val noite = registros.noite(dia)
    val fases = registros.calc.fases(dia)
    if (noite == null || fases == null) {
        Colunas {
            Inteira { Voltar(voltar = voltar); Titulo(t("Fases do sono")) }
            Aviso(t("Esta noite não tem fases registradas."))
        }
        return
    }
    var aba by rememberSaveable { mutableStateOf("tempo") }
    var zoom by rememberSaveable { mutableStateOf(false) }
    var escolhido by rememberSaveable { mutableStateOf(-1) }
    val dormiu = noite.duracao - fases.minutos.getValue('a')
    val eficiencia = if (noite.duracao > 0) (dormiu * 100.0 / noite.duracao).roundToInt() else 0
    val (blocos, curtos) = blocosDaNoite(noite)
    val referencia = dormiu >= 240
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Fases do sono"))
            Texto(dataCompleta(dia), Letra.apoio, cores.suave, Modifier.padding(start = 4.dp))
        }
        Cartao(cor = cores.tingido(cores.primario, 0.14f)) {
            Texto(duracao(dormiu), Letra.numero(36f))
            Texto(t("dormindo, de %s registrados · %d%% de eficiência", duracao(noite.duracao), eficiencia), Letra.apoio, cores.suave)
        }
        Inteira {
            Segmento(listOf(t("Linha do tempo"), t("Comparação")), if (aba == "tempo") 0 else 1) { aba = if (it == 0) "tempo" else "comp" }
        }
        if (aba == "tempo") {
            Cartao {
                if (zoom) BotaoTonal(t("Reduzir a linha do tempo")) { zoom = false }
                else BotaoTonal(t("Ampliar a linha do tempo")) { zoom = true }
                val largura = if (zoom) 960.dp else 320.dp
                Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp)) {
                    Canvas(
                        Modifier.width(largura).height(200.dp).pointerInput(blocos, noite.duracao) {
                            detectTapGestures { toque ->
                                val len = noite.duracao.coerceAtLeast(1).toFloat()
                                val minuto = (toque.x / size.width * len).toInt()
                                escolhido = blocos.indexOfFirst { minuto >= it.inicio && minuto < it.inicio + it.minutos }
                            }
                        }
                    ) {
                        val len = noite.duracao.coerceAtLeast(1).toFloat()
                        fun x(minuto: Int) = minuto / len * size.width
                        blocos.forEachIndexed { i, bloco ->
                            if (i > 0) {
                                val a = ordemDasFases.indexOf(blocos[i - 1].fase)
                                val b = ordemDasFases.indexOf(bloco.fase)
                                val topo = minOf(a, b) * 44f + 28f
                                drawRect(coresDasFases.getValue(bloco.fase).copy(alpha = 0.5f), Offset(x(bloco.inicio) - 1f, topo), Size(2f, kotlin.math.abs(a - b) * 44f))
                            }
                            val y = ordemDasFases.indexOf(bloco.fase) * 44f + 8f
                            drawRoundRect(
                                coresDasFases.getValue(bloco.fase),
                                Offset(x(bloco.inicio), y),
                                Size((x(bloco.minutos)).coerceAtLeast(4f), 28f),
                                androidx.compose.ui.geometry.CornerRadius(8f, 8f)
                            )
                        }
                        curtos.forEach { curto ->
                            drawRect(coresDasFases.getValue('a'), Offset(x(curto.inicio), 8f), Size(2f, 28f))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Texto(relogio(noite.inicio), Letra.nota, cores.suave)
                    Texto(relogio(noite.inicio + noite.duracao), Letra.nota, cores.suave)
                }
                blocos.forEachIndexed { i, bloco ->
                    val on = escolhido == i
                    Texto(
                        "${t(nomes.getValue(bloco.fase))} · ${relogio(noite.inicio + bloco.inicio)} ${t("às")} ${relogio(noite.inicio + bloco.inicio + bloco.minutos)} · ${duracao(bloco.minutos)}",
                        Letra.nota,
                        if (on) cores.primario else cores.suave,
                        Modifier.fillMaxWidth().clickable { escolhido = i }.padding(vertical = 6.dp)
                    )
                }
                Texto(
                    if (escolhido in blocos.indices) {
                        val bloco = blocos[escolhido]
                        "${t(nomes.getValue(bloco.fase))} · ${relogio(noite.inicio + bloco.inicio)} ${t("às")} ${relogio(noite.inicio + bloco.inicio + bloco.minutos)} · ${duracao(bloco.minutos)}"
                    } else t("Toque em um bloco para ver o horário e a duração."),
                    Letra.apoio, modifier = Modifier.padding(top = 8.dp)
                )
            }
            ordemDasFases.forEach { fase ->
                val minutos = fases.minutos.getValue(fase)
                val pct = if (noite.duracao > 0) (minutos * 100.0 / noite.duracao).roundToInt() else 0
                Cartao {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Texto("${t(nomes.getValue(fase))} $pct%", Letra.cartao, coresDasFases.getValue(fase))
                        Texto(duracao(minutos), Letra.botao)
                    }
                    BarraDaFase(pct, fase, referencia)
                }
            }
            if (referencia) Texto(t("Faixa de referência"), Letra.nota, cores.suave, Modifier.padding(horizontal = 8.dp))
            Inteira { Secao(t("Sobre os seus resultados")) }
            ordemDasFases.forEach { fase ->
                val minutos = fases.minutos.getValue(fase)
                val pct = if (noite.duracao > 0) (minutos * 100.0 / noite.duracao).roundToInt() else 0
                val faixa = faixas.getValue(fase)
                val situa = if (pct < faixa.first) t("abaixo da") else if (pct > faixa.second) t("acima da") else t("dentro da")
                Cartao {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Texto(t(nomes.getValue(fase)), Letra.cartao)
                        Texto(duracao(minutos), Letra.botao)
                    }
                    BarraDaFase(pct, fase, referencia)
                    if (referencia) Texto(t("%d%%, %s faixa de %d a %d%%.", pct, situa, faixa.first, faixa.second), Letra.botao, modifier = Modifier.padding(top = 6.dp))
                    Paragrafo(t(textos.getValue(fase)))
                }
            }
            Paragrafo(
                if (referencia) t("As faixas são uma referência geral para adultos; a sua necessidade pode ser diferente. Isto não é uma avaliação médica.")
                else t("A comparação com a faixa de referência aparece a partir de 4 horas de sono. Isto não é uma avaliação médica.")
            )
        } else {
            val anteriores = registros.diasComNoite.filter { it < dia }.takeLast(30).mapNotNull { d ->
                registros.calc.fases(d)?.let { d to it }
            }
            if (anteriores.isEmpty()) Aviso(t("Ainda não há noites anteriores com fases para comparar."))
            else {
                val medias = ordemDasFases.associateWith { fase -> anteriores.map { it.second.minutos.getValue(fase) }.average().roundToInt() }
                val topo = ordemDasFases.maxOf { fase -> maxOf(fases.minutos.getValue(fase), medias.getValue(fase)) }.coerceAtLeast(1)
                ordemDasFases.forEach { fase ->
                    val atual = fases.minutos.getValue(fase)
                    val media = medias.getValue(fase)
                    val dif = atual - media
                    Cartao {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Texto(t(nomes.getValue(fase)), Letra.cartao)
                            Texto(
                                if (dif == 0) t("igual à média") else t("%s %s", duracao(kotlin.math.abs(dif)), if (dif > 0) t("a mais") else t("a menos")),
                                Letra.nota, cores.suave
                            )
                        }
                        Box(Modifier.padding(top = 8.dp).fillMaxWidth(atual / topo.toFloat()).height(12.dp).clip(RoundedCornerShape(99.dp)).background(coresDasFases.getValue(fase)))
                        Texto(t("Esta noite: %s", duracao(atual)), Letra.nota, cores.suave)
                        Box(Modifier.padding(top = 4.dp).fillMaxWidth(media / topo.toFloat()).height(12.dp).clip(RoundedCornerShape(99.dp)).background(cores.linha))
                        Texto(t("Sua média: %s", duracao(media)), Letra.nota, cores.suave)
                    }
                }
                Paragrafo(t("Média das %d noites anteriores com fases registradas.", anteriores.size))
            }
        }
        Paragrafo(t("No desenho, trechos com menos de 3 minutos se juntam ao vizinho, e os despertares curtos aparecem como riscos na altura de Acordado. Os totais usam todos os registros. As fases são estimativas da pulseira."))
    }
}

@Composable
private fun BarraDaFase(pct: Int, fase: Char, referencia: Boolean) {
    val cores = LocalCores.current
    val faixa = faixas.getValue(fase)
    Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(18.dp).clip(RoundedCornerShape(99.dp)).background(cores.linha)) {
        Box(Modifier.fillMaxWidth((pct / 100f).coerceIn(0f, 1f)).height(18.dp).background(coresDasFases.getValue(fase)))
        if (referencia) Box(
            Modifier.padding(start = 0.dp).fillMaxWidth()
        ) {
            Box(
                Modifier.align(Alignment.CenterStart).padding(start = 0.dp)
                    .fillMaxWidth()
                    .height(18.dp)
            ) {
                Canvas(Modifier.fillMaxWidth().height(18.dp)) {
                    val a = size.width * faixa.first / 100f
                    val b = size.width * faixa.second / 100f
                    drawRect(cores.texto.copy(alpha = 0.35f), Offset(a, 0f), Size((b - a).coerceAtLeast(2f), size.height), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
                }
            }
        }
    }
}
