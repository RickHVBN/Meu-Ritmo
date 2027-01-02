package com.meuritmo.app.nativo

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.roundToInt
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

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
    doZero: Boolean = true,
    cor2: ((Double) -> Color)? = null,
    maximo: Double? = null
) {
    val cores = LocalCores.current
    val conhecidos = valores.filterNotNull()
    val topo = maximo ?: maxOf(alvo, conhecidos.maxOrNull() ?: 0.0, 1.0)
    val base = if (doZero) 0.0 else (conhecidos.minOrNull() ?: 0.0) * 0.92
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        valores.forEachIndexed { i, v ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    val temValor = v != null && v > 0
                    val parte = if (temValor) maxOf(0.14, (v!! - base) / (topo - base).coerceAtLeast(1.0)) else 0.08
                    val tinta = when {
                        !temValor -> cores.linha
                        cor2 != null -> cor2(v!!)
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

/** Linha suave com área, dos cartões de sinais vitais. Toque mostra o valor do ponto. */
@Composable
internal fun Linha(valores: List<Double>, cor: Color, modifier: Modifier) {
    var tocado by remember(valores) { mutableStateOf<Int?>(null) }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize().pointerInput(valores) {
            detectTapGestures { toque ->
                if (valores.size < 2) tocado = 0
                else tocado = ((toque.x / size.width) * (valores.size - 1)).roundToInt().coerceIn(0, valores.lastIndex)
            }
        }) {
            val validos = valores.mapIndexedNotNull { i, v -> if (v.isNaN()) null else i to v }
            if (validos.isEmpty()) return@Canvas
            val menor = validos.minOf { it.second }
            val maior = validos.maxOf { it.second }
            val sx = size.width / 300f
            val sy = size.height / 74f
            fun ponto(i: Int, v: Double): Offset {
                val x = if (valores.size > 1) 8f + i * 280f / (valores.size - 1) else 150f
                val y = if (maior == menor) 35f else (62 - (v - menor) / (maior - menor) * 52).toFloat()
                return Offset(x * sx, y * sy)
            }
            val grupos = mutableListOf<MutableList<Pair<Int, Double>>>()
            validos.forEach { item ->
                val atual = grupos.lastOrNull()
                if (atual == null || item.first != atual.last().first + 1) grupos.add(mutableListOf(item))
                else atual.add(item)
            }
            grupos.forEach { grupo ->
                val pontos = grupo.map { ponto(it.first, it.second) }
                if (pontos.size == 1) {
                    drawCircle(cor, 4.5.dp.toPx(), pontos[0])
                    return@forEach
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
            tocado?.let { i -> if (!valores[i].isNaN()) drawCircle(cor, 6.dp.toPx(), ponto(i, valores[i])) }
        }
        tocado?.let { i ->
            if (!valores[i].isNaN()) Texto(num(valores[i], 1), Letra.nota, cor, Modifier.align(Alignment.BottomStart))
        }
    }
}

/** Barra de progresso com a trilha comum de 4 das regras e o ponto no fim. */
@Composable
internal fun Progresso(parte: Float, cor: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(4.dp)) {
        val raio = CornerRadius(size.height / 2)
        drawRoundRect(cor.copy(alpha = 0.22f), cornerRadius = raio)
        if (parte > 0f) drawRoundRect(cor, size = Size(size.width * parte.coerceAtMost(1f), size.height), cornerRadius = raio)
        drawCircle(cor, size.height / 2, Offset(size.width - size.height / 2, size.height / 2))
    }
}

/** Progresso em onda (ondaM3 do HTML): a parte feita ondula e corre; o resto é a trilha. */
@Composable
internal fun Onda(parte: Float, cor: Color, modifier: Modifier = Modifier) {
    val fisica = LocalFisica.current
    val cheio by animateFloatAsState(parte.coerceIn(0f, 1f), fisica.lenta(), label = "onda")
    var tempo by remember { mutableLongStateOf(0L) }
    LaunchedEffect(fisica.ligada) {
        if (fisica.ligada) while (true) withFrameMillis { tempo = it }
    }
    Canvas(modifier.fillMaxWidth().height(16.dp).graphicsLayer().semantics { progressBarRangeInfo = ProgressBarRangeInfo(parte.coerceIn(0f, 1f), 0f..1f) }) {
        val meio = size.height / 2
        val periodo = 28.dp.toPx()
        val fim = maxOf(14.dp.toPx(), size.width * cheio.coerceIn(0f, 1f))
        val fase = (tempo % 2400) / 2400f * periodo
        val onda = Path()
        var x = 2.5.dp.toPx()
        var primeiro = true
        while (x <= fim - 2.5.dp.toPx()) {
            val y = meio + 4.dp.toPx() * sin(2 * PI.toFloat() * (x - fase) / periodo)
            if (primeiro) onda.moveTo(x, y) else onda.lineTo(x, y)
            primeiro = false
            x += 1.dp.toPx()
        }
        drawPath(onda, cor, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
        val inicio = fim + 6.dp.toPx()
        if (inicio < size.width) drawRoundRect(cor.copy(alpha = 0.24f), Offset(inicio, meio - 2.5.dp.toPx()), Size(size.width - inicio, 5.dp.toPx()), CornerRadius(4.dp.toPx()))
        drawCircle(cor, 2.5.dp.toPx(), Offset(size.width - 2.5.dp.toPx(), meio))
    }
}

/** Faixas coloridas com o marcador da posição, dos widgets de carga e estresse. */
@Composable
internal fun Escala(posicao: Float?, faixas: List<Pair<Float, Color>>, modifier: Modifier = Modifier) {
    val cores = LocalCores.current
    Canvas(modifier.fillMaxWidth().height(28.dp)) {
        val vao = 3.dp.toPx()
        val total = faixas.sumOf { it.first.toDouble() }.toFloat()
        val util = size.width - vao * (faixas.size - 1)
        var x = 0f
        val alto = 16.dp.toPx()
        val topo = (size.height - alto) / 2
        faixas.forEachIndexed { i, (peso, cor) ->
            val w = util * peso / total
            val pontas = CornerRadius(alto / 2)
            val miolo = CornerRadius(4.dp.toPx())
            val caminho = Path().apply {
                addRoundRect(
                    RoundRect(
                        x, topo, x + w, topo + alto,
                        topLeftCornerRadius = if (i == 0) pontas else miolo, bottomLeftCornerRadius = if (i == 0) pontas else miolo,
                        topRightCornerRadius = if (i == faixas.lastIndex) pontas else miolo, bottomRightCornerRadius = if (i == faixas.lastIndex) pontas else miolo
                    )
                )
            }
            drawPath(caminho, cor)
            x += w + vao
        }
        if (posicao != null) {
            val px = size.width * posicao.coerceIn(0.02f, 0.98f)
            drawRoundRect(cores.cartao, Offset(px - 6.dp.toPx(), 0f), Size(12.dp.toPx(), size.height), CornerRadius(6.dp.toPx()))
            drawRoundRect(cores.texto, Offset(px - 3.dp.toPx(), 0f), Size(6.dp.toPx(), size.height), CornerRadius(3.dp.toPx()))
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
            for (terco in 0..3) Texto(relogio(noite.inicio + (noite.duracao * terco / 3f).roundToInt()), Letra.nota, cores.suave)
        }
    }
}

/** Curva com área das leituras da noite (oxigênio e batimentos), com a linha de referência de 90%. */
@Composable
internal fun GraficoDaNoite(leituras: List<Int>, cor: Color, oxigenio: Boolean, modifier: Modifier = Modifier) {
    val cores = LocalCores.current
    Canvas(modifier.fillMaxWidth().height(116.dp)) {
        val validos = leituras.filter { it > 0 }
        if (validos.isEmpty()) return@Canvas
        val menor = validos.min()
        val maior = validos.max()
        val baixo = if (oxigenio) minOf(88, menor - 2) else menor - 6
        val alto = if (oxigenio) 101 else maior + 4
        fun x(i: Int) = i * size.width / maxOf(leituras.size - 1, 1)
        fun y(v: Int) = (112 - (v - baixo).toFloat() / (alto - baixo) * 108) / 116f * size.height
        val pontos = leituras.mapIndexedNotNull { i, v -> if (v > 0) Offset(x(i), y(v)) else null }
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
        drawPath(area, Brush.verticalGradient(listOf(cor.copy(alpha = 0.45f), cor.copy(alpha = 0f))))
        if (oxigenio) drawLine(
            cores.texto.copy(alpha = 0.35f), Offset(0f, y(90)), Offset(size.width, y(90)), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))
        )
        drawPath(curva, cor, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Colunas em pílula com rótulo, para semanas e histórico. Toque escolhe o dia. */
@Composable
internal fun Colunas(
    valores: List<Double?>, rotulos: List<String>, modifier: Modifier = Modifier, cor: Color, destaque: Int = -1,
    altura: Dp = 96.dp, maximo: Double? = null, descricoes: List<String> = emptyList(), escolher: ((Int) -> Unit)? = null
) {
    val cores = LocalCores.current
    val topo = maximo ?: maxOf(valores.filterNotNull().maxOrNull() ?: 0.0, 1.0)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        valores.forEachIndexed { i, v ->
            val toque = if (escolher != null) Modifier.clickable { escolher(i) } else Modifier
            Column(
                Modifier.weight(1f).then(toque).semantics(mergeDescendants = true) { contentDescription = descricoes.getOrElse(i) { "" } },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.height(altura).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    val parte = if (v == null) 0f else (v / topo).toFloat().coerceIn(0f, 1f)
                    Box(
                        Modifier.widthIn(max = 28.dp).fillMaxWidth().height(maxOf(6.dp, altura * parte))
                            .background(if (v == null) cores.linha else if (destaque < 0 || i == destaque) cor else cor.copy(alpha = 0.4f), pilula)
                    )
                }
                val forte = i == destaque
                Texto(rotulos.getOrElse(i) { "" }, Letra(11f, 16f, if (forte) 800 else 400), if (forte) cores.texto else cores.suave, Modifier.padding(top = 4.dp), TextAlign.Center, 1)
            }
        }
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
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
        )
    }
}
