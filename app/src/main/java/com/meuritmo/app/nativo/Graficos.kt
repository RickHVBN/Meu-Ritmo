package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

private val pilula = RoundedCornerShape(999.dp)

internal val coresDasFases = mapOf(
    'a' to Color(0xFFF0A63A),
    'r' to Color(0xFF35C3D8),
    'l' to Color(0xFF5C9DFF),
    'd' to Color(0xFF6757D9)
)

/** Barras em pílula dos widgets. Sem valor fica um toco na cor da linha. */
@Composable
internal fun Barras(
    valores: List<Double?>,
    cor: Color,
    modifier: Modifier,
    rotulos: List<String>? = null,
    alvo: Double = 0.0,
    doZero: Boolean = true
) {
    val cores = LocalCores.current
    val conhecidos = valores.filterNotNull()
    val topo = maxOf(alvo, conhecidos.maxOrNull() ?: 0.0, 1.0)
    val base = if (doZero) 0.0 else (conhecidos.minOrNull() ?: 0.0) * 0.92
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        valores.forEachIndexed { i, v ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    val temValor = v != null && v > 0
                    val parte = if (temValor) maxOf(0.14, (v!! - base) / (topo - base).coerceAtLeast(1.0)) else 0.08
                    val tinta = when {
                        !temValor -> cores.linha
                        alvo > 0 && v!! < alvo -> cor.copy(alpha = 0.45f)
                        else -> cor
                    }
                    Box(Modifier.fillMaxWidth().height(maxOf(6.dp, maxHeight * parte.toFloat().coerceAtMost(1f))).background(tinta, pilula))
                }
                if (rotulos != null) {
                    Texto(rotulos.getOrElse(i) { "" }, Letra(11f, 11f, 400), cores.suave, Modifier.padding(top = 4.dp), TextAlign.Center, 1)
                }
            }
        }
    }
}

/** Anéis de passos, minutos e calorias. */
@Composable
internal fun Aneis(aneis: List<Pair<Float, Color>>, modifier: Modifier, raioExterno: Float, passo: Float, espessura: Float, caixa: Float) {
    Canvas(modifier) {
        val escala = size.minDimension / caixa
        aneis.forEachIndexed { i, (parte, cor) ->
            val raio = (raioExterno - i * passo) * escala
            val canto = Offset(center.x - raio, center.y - raio)
            val lado = Size(raio * 2, raio * 2)
            drawArc(cor.copy(alpha = 0.22f), 0f, 360f, false, canto, lado, style = Stroke(espessura * escala))
            if (parte > 0f) {
                drawArc(cor, -90f, 360f * parte.coerceAtMost(1f), false, canto, lado, style = Stroke(espessura * escala, cap = StrokeCap.Round))
            }
        }
    }
}

/** Fases da noite em quatro alturas, como no cartão de sono. */
@Composable
internal fun Hipnograma(noite: Noite, modifier: Modifier) {
    Canvas(modifier) {
        val total = noite.duracao.coerceAtLeast(1).toFloat()
        var passado = 0
        noite.fases.forEach { (fase, minutos) ->
            val x = passado / total * size.width
            passado += minutos
            val nivel = "arld".indexOf(fase)
            if (nivel < 0) return@forEach
            drawRoundRect(
                coresDasFases.getValue(fase),
                topLeft = Offset(x, nivel * 0.25f * size.height),
                size = Size(maxOf(minutos / total, 0.008f) * size.width, 0.22f * size.height),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
        }
    }
}

/** Gráfico de fases da tela de sono: pílulas por fase, ligadas na troca, com os horários. */
@Composable
internal fun FasesDaNoite(noite: Noite, modifier: Modifier = Modifier) {
    val cores = LocalCores.current
    Column(
        modifier.fillMaxWidth().background(cores.primario.copy(alpha = 0.07f), RoundedCornerShape(28.dp))
            .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 8.dp)
    ) {
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val total = noite.duracao.coerceAtLeast(1).toFloat()
            var passado = 0
            var anterior = -1
            noite.fases.forEach { (fase, minutos) ->
                val x = passado / total * size.width
                passado += minutos
                val nivel = "arld".indexOf(fase)
                if (nivel < 0) return@forEach
                if (anterior >= 0 && anterior != nivel) {
                    drawRect(
                        cores.texto.copy(alpha = 0.5f),
                        topLeft = Offset(x - 1.dp.toPx(), (minOf(anterior, nivel) * 40 + 15).dp.toPx()),
                        size = Size(2.dp.toPx(), (abs(anterior - nivel) * 40).dp.toPx())
                    )
                }
                anterior = nivel
                drawRoundRect(
                    coresDasFases.getValue(fase),
                    topLeft = Offset(x, (nivel * 40).dp.toPx()),
                    size = Size(maxOf(minutos / total * size.width, 4.dp.toPx()), 30.dp.toPx()),
                    cornerRadius = CornerRadius(15.dp.toPx())
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for (terco in 0..3) {
                Texto(relogio(noite.inicio + (noite.duracao * terco / 3f).roundToInt()), Letra.nota, cores.suave)
            }
        }
    }
}

/** Faixa de mínima a máxima da frequência, em blocos de horário. */
@Composable
internal fun FaixasDeCoracao(dia: CoracaoDia, blocos: Int, cor: Color, modifier: Modifier) {
    Canvas(modifier) {
        val porBloco = dia.amostras.size / blocos
        if (porBloco == 0) return@Canvas
        val alcance = (dia.maximo - dia.minimo).takeIf { it > 0 } ?: 1.0
        val vao = 3.dp.toPx()
        val largura = (size.width - vao * (blocos - 1)) / blocos
        for (i in 0 until blocos) {
            val valores = dia.amostras.subList(i * porBloco, (i + 1) * porBloco).filterNotNull()
            if (valores.isEmpty()) continue
            val alto = maxOf((valores.max() - valores.min()) / alcance, 0.12)
            val baixo = minOf((valores.min() - dia.minimo) / alcance, 1 - alto)
            val altura = maxOf(6.dp.toPx(), (alto * size.height).toFloat())
            drawRoundRect(
                cor,
                topLeft = Offset(i * (largura + vao), (size.height - baixo * size.height).toFloat() - altura),
                size = Size(largura, altura),
                cornerRadius = CornerRadius(largura / 2)
            )
        }
    }
}

/** Linha suave com área, dos cartões de sinais vitais. */
@Composable
internal fun Linha(valores: List<Double>, cor: Color, modifier: Modifier) {
    Canvas(modifier) {
        if (valores.isEmpty()) return@Canvas
        val menor = valores.min()
        val maior = valores.max()
        val sx = size.width / 300f
        val sy = size.height / 74f
        val pontos = valores.mapIndexed { i, v ->
            val x = if (valores.size > 1) 8f + i * 280f / (valores.size - 1) else 150f
            val y = if (maior == menor) 35f else (62 - (v - menor) / (maior - menor) * 52).toFloat()
            Offset(x * sx, y * sy)
        }
        val curva = Path().apply {
            moveTo(pontos[0].x, pontos[0].y)
            for (i in 1 until pontos.size) {
                val meio = (pontos[i - 1].x + pontos[i].x) / 2
                cubicTo(meio, pontos[i - 1].y, meio, pontos[i].y, pontos[i].x, pontos[i].y)
            }
        }
        val area = Path().apply {
            addPath(curva)
            lineTo(pontos.last().x, size.height)
            lineTo(pontos[0].x, size.height)
            close()
        }
        drawPath(area, cor.copy(alpha = 0.18f))
        drawPath(curva, cor, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(cor, 4.5.dp.toPx(), pontos.last())
    }
}

/** Barra de progresso grossa com o ponto no fim da trilha. */
@Composable
internal fun Progresso(parte: Float, cor: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(16.dp)) {
        val raio = CornerRadius(size.height / 2)
        drawRoundRect(cor.copy(alpha = 0.22f), cornerRadius = raio)
        if (parte > 0f) drawRoundRect(cor, size = Size(size.width * parte.coerceAtMost(1f), size.height), cornerRadius = raio)
        drawCircle(cor, 2.dp.toPx(), Offset(size.width - 8.dp.toPx(), size.height / 2))
    }
}

@Composable
internal fun Pontos(feitos: List<Boolean>, cor: Color) {
    val cores = LocalCores.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        feitos.forEach { feito ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(Modifier.size(18.dp).background(if (feito) cor else cores.linha, if (feito) RoundedCornerShape(35) else CircleShape))
            }
        }
    }
}

@Composable
internal fun LinhaDaMeta(cor: Color, modifier: Modifier) {
    Canvas(modifier) {
        drawLine(
            cor, Offset(0f, size.height / 2), Offset(size.width, size.height / 2),
            strokeWidth = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
        )
    }
}
