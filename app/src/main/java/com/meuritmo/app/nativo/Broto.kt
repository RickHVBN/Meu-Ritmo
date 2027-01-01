package com.meuritmo.app.nativo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Falso quando o Broto não deve se mexer: movimento reduzido ou desligado nos Ajustes. */
internal val LocalBrotoAnima = staticCompositionLocalOf { true }

private class Humor(val c1: Color, val c2: Color, val c3: Color, val lobos: Int, val amp: Float)

private val humores = mapOf(
    "feliz" to Humor(Color(0xFFFFE98A), Color(0xFFFFC43D), Color(0xFFB9F27C), 9, 3.6f),
    "calmo" to Humor(Color(0xFF5FF0E8), Color(0xFF3CC2C4), Color(0xFF8FE05A), 0, 0f),
    "sono" to Humor(Color(0xFFD9CCFF), Color(0xFF9A96E8), Color(0xFF7FC4FF), 5, 2.6f),
    "alerta" to Humor(Color(0xFFFFC58A), Color(0xFFF28B45), Color(0xFFFF7F9D), 14, 2.4f),
    "coach" to Humor(Color(0xFFFFE36A), Color(0xFFFF7A3C), Color(0xFFB6FF6A), 8, 3.4f),
    "neutro" to Humor(Color(0xFFF7F9FC), Color(0xFFB7C6D8), Color(0xFFE7EDF4), 0, 0f),
    "medita" to Humor(Color(0xFFEFE7FF), Color(0xFF8B78E6), Color(0xFFC8F5D4), 0, 0f)
)

private val tintaDoRosto = Color(0xFF14244A)

private sealed class Traco {
    class Linha(val caminho: Path, val espessura: Float) : Traco()
    class Cheio(val caminho: Path) : Traco()
    class Ret(val x: Float, val y: Float, val w: Float, val h: Float, val r: Float) : Traco()
    class Bola(val cx: Float, val cy: Float, val r: Float) : Traco()
    class Elipse(val cx: Float, val cy: Float, val rx: Float, val ry: Float) : Traco()
    class Bochecha(val cx: Float, val cy: Float) : Traco()
}

private fun caminho(d: String) = PathParser().parsePathString(d).toPath()

private fun rosto(humor: String): List<Traco> {
    fun olho(x: Int): Traco = when (humor) {
        "feliz" -> Traco.Linha(caminho("M${x - 7} 56q7-10 14 0"), 4f)
        "sono" -> Traco.Linha(caminho("M${x - 7} 55q7 6 14 0"), 4f)
        "medita" -> Traco.Linha(caminho("M${x - 7} 53q7 5 14 0"), 4.8f)
        "calmo" -> Traco.Ret(x - 4.5f, 45f, 9f, 16f, 4.5f)
        "alerta" -> Traco.Ret(x - 4.5f, 47f, 9f, 14f, 4.5f)
        "coach" -> Traco.Ret(x - 5f, 46f, 10f, 13f, 5f)
        else -> Traco.Bola(x.toFloat(), 53f, 5.2f)
    }
    val boca: List<Traco> = when (humor) {
        "feliz" -> listOf(Traco.Cheio(caminho("M49 67q11 15 22 0z")))
        "calmo" -> listOf(Traco.Linha(caminho("M53 70q7 6 14 0"), 4f))
        "sono" -> listOf(Traco.Elipse(60f, 72f, 4f, 5f))
        "medita" -> listOf(Traco.Bochecha(40f, 66f), Traco.Bochecha(80f, 66f), Traco.Linha(caminho("M52 72q8 6 16 0"), 4.8f))
        "alerta" -> listOf(Traco.Linha(caminho("M50 73q5-6 10 0t10 0"), 4f), Traco.Linha(caminho("M39 43l12-5M81 43l-12-5"), 4f))
        "coach" -> listOf(Traco.Linha(caminho("M40 44l8 4M80 44l-8 4"), 4f), Traco.Cheio(caminho("M46 66q14 14 28 0z")))
        else -> listOf(Traco.Linha(caminho("M54 70q6 5 12 0"), 4f))
    }
    return listOf(olho(48), olho(72)) + boca
}

private fun limites(t: Traco): Rect = when (t) {
    is Traco.Linha -> t.caminho.getBounds()
    is Traco.Cheio -> t.caminho.getBounds()
    is Traco.Ret -> Rect(t.x, t.y, t.x + t.w, t.y + t.h)
    is Traco.Bola -> Rect(t.cx - t.r, t.cy - t.r, t.cx + t.r, t.cy + t.r)
    is Traco.Elipse -> Rect(t.cx - t.rx, t.cy - t.ry, t.cx + t.rx, t.cy + t.ry)
    is Traco.Bochecha -> Rect(t.cx - 8, t.cy - 8, t.cx + 8, t.cy + 8)
}

private val suave = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val aquecimento = CubicBezierEasing(0.45f, 0f, 0.35f, 1f)
private val pulo = CubicBezierEasing(0.42f, 1.67f, 0.21f, 0.9f)

private class Pose(val x: Float = 0f, val y: Float = 0f, val giro: Float = 0f, val sx: Float = 1f, val sy: Float = 1f)

private fun entre(a: Float, b: Float, p: Float) = a + (b - a) * p

private fun quadros(fase: Float, curva: Easing, vararg q: Pair<Float, Pose>): Pose {
    val i = q.indexOfLast { it.first <= fase }.coerceIn(0, q.size - 2)
    val (t0, a) = q[i]
    val (t1, b) = q[i + 1]
    val p = curva.transform(((fase - t0) / (t1 - t0).coerceAtLeast(0.0001f)).coerceIn(0f, 1f))
    return Pose(entre(a.x, b.x, p), entre(a.y, b.y, p), entre(a.giro, b.giro, p), entre(a.sx, b.sx, p), entre(a.sy, b.sy, p))
}

private fun fase(ms: Long, periodo: Int) = (ms % periodo) / periodo.toFloat()

private val parado = Pose()

private fun poseDoCorpo(humor: String, contexto: String, ms: Long): Pose = when {
    humor == "coach" -> quadros(
        fase(ms, 3600), aquecimento,
        0f to parado, 0.06f to Pose(x = -5f, giro = -9f), 0.13f to Pose(x = 5f, giro = 9f), 0.20f to Pose(x = -5f, giro = -9f),
        0.27f to Pose(x = 5f, giro = 9f), 0.34f to Pose(x = -3f, giro = -5f), 0.42f to parado, 0.52f to Pose(sx = 1.14f, sy = 0.82f),
        0.62f to Pose(sx = 0.95f, sy = 1.06f), 0.72f to Pose(sx = 1.14f, sy = 0.82f), 0.82f to Pose(sx = 0.97f, sy = 1.04f), 0.90f to parado, 1f to parado
    )
    contexto == "feliz" || contexto == "coach" -> quadros(
        fase(ms, if (contexto == "coach") 1150 else 1600), pulo,
        0f to parado, 0.10f to Pose(sx = 1.1f, sy = 0.88f), 0.28f to Pose(y = -14f, sx = 0.94f, sy = 1.08f),
        0.45f to Pose(sx = 1.08f, sy = 0.92f), 0.55f to parado, 1f to parado
    )
    contexto == "alerta" -> quadros(
        fase(ms, 2400), suave,
        0f to parado, 0.70f to parado, 0.75f to Pose(giro = -4f), 0.80f to Pose(giro = 4f), 0.85f to Pose(giro = -4f), 0.90f to Pose(giro = 4f), 1f to parado
    )
    else -> quadros(fase(ms, if (contexto == "sono") 5000 else 3000), suave, 0f to parado, 0.5f to Pose(sx = 1.04f, sy = 0.96f), 1f to parado)
}

/**
 * O mascote, no mesmo desenho, nas mesmas cores e com o mesmo movimento do SVG da versão em HTML
 * (viewBox 120). [contexto] é o humor do cartão em volta, que muda o jeito de se mexer.
 */
@Composable
internal fun Broto(humor: String, tamanho: Dp, modifier: Modifier = Modifier, contexto: String = humor, descricao: String = "") {
    val nome = if (humor in humores) humor else "neutro"
    val h = humores.getValue(nome)
    val anima = LocalBrotoAnima.current
    var tempo by remember { mutableLongStateOf(0L) }
    LaunchedEffect(anima) {
        if (anima) {
            var inicio = -1L
            while (true) withFrameMillis {
                if (inicio < 0) inicio = it
                tempo = it - inicio
            }
        } else tempo = 0L
    }
    val aperto = remember { Animatable(0f) }
    var apertando by remember { mutableStateOf(false) }
    val escopo = rememberCoroutineScope()
    val traços = remember(nome) { rosto(nome) }
    val caixaDoRosto = remember(traços) {
        traços.map(::limites).reduce { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }
    }
    val anel = remember(nome) {
        Path().apply {
            for (i in 0 until 144) {
                val a = i / 72f * PI.toFloat()
                val r = 55f + h.amp * cos(h.lobos * a)
                val x = 60f + r * cos(a)
                val y = 60f + r * sin(a)
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }
    val comprimento = remember(anel) { PathMeasure().apply { setPath(anel, false) }.length }
    val viseira = remember { caminho("M28 42q32-22 64 0") }
    val recorte = remember { Path().apply { addOval(Rect(20f, 20f, 100f, 100f)) } }
    val medidor = rememberTextMeasurer()
    val interacao = remember { MutableInteractionSource() }

    Canvas(
        modifier.size(tamanho)
            .graphicsLayer()
            .semantics { contentDescription = if (descricao.isEmpty()) "Broto" else "Broto: $descricao" }
            .clickable(interacao, null) {
                if (anima && !apertando) escopo.launch {
                    apertando = true
                    aperto.snapTo(0f)
                    aperto.animateTo(1f, tween(600, easing = LinearEasing))
                    apertando = false
                }
            }
    ) {
        val ms = tempo
        val escala = size.width / 120f
        val toque = if (apertando) {
            val sair = CubicBezierEasing(0f, 0f, 0.58f, 1f)
            quadros(sair.transform(aperto.value), LinearEasing, 0f to parado, 0.333f to Pose(sx = 1.2f, sy = 0.8f), 0.667f to Pose(sx = 0.85f, sy = 1.2f, giro = -8f), 1f to parado)
        } else parado
        withTransform({
            scale(escala, escala, Offset.Zero)
            scale(toque.sx, toque.sy, Offset(60f, 60f))
            rotate(toque.giro, Offset(60f, 60f))
        }) {
            withTransform({ if (anima) rotate(360f * fase(ms, 28000), Offset(60f, 60f)) }) {
                drawPath(anel, Color.White.copy(alpha = 0.45f), style = Stroke(7f, join = StrokeJoin.Round))
                val periodoLuz = if (contexto == "sono") 9000 else if (contexto == "alerta") 1800 else 4000
                val andou = if (anima) fase(ms, periodoLuz) else 0f
                drawPath(
                    anel, h.c3,
                    style = Stroke(
                        7f, cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(comprimento * 0.22f, comprimento * 0.78f), comprimento * (1f - andou))
                    )
                )
            }
            val corpo = if (anima) poseDoCorpo(nome, contexto, ms) else parado
            withTransform({
                translate(corpo.x, corpo.y)
                rotate(corpo.giro, Offset(60f, 100f))
                scale(corpo.sx, corpo.sy, Offset(60f, 100f))
            }) {
                drawCircle(Brush.radialGradient(listOf(h.c1, h.c2), center = Offset(56f, 44f), radius = 64f), 40f, Offset(60f, 60f))
                clipPath(recorte) {
                    val m1 = if (anima) quadros(fase(ms, 7000), suave, 0f to parado, 0.5f to Pose(x = 22f, y = -16f), 1f to parado) else parado
                    val m2 = if (anima) quadros(1f - fase(ms, 9000), suave, 0f to parado, 0.5f to Pose(x = 22f, y = -16f), 1f to parado) else parado
                    mancha(h.c3, Offset(34f + m1.x, 78f + m1.y), 26f)
                    mancha(h.c3, Offset(88f + m2.x, 42f + m2.y), 22f)
                    val olhar = if (anima) quadros(
                        fase(ms, 8000), suave,
                        0f to parado, 0.35f to parado, 0.45f to Pose(x = 5f, y = -2f), 0.60f to Pose(x = 5f, y = -2f),
                        0.72f to Pose(x = -5f, y = 1f), 0.85f to Pose(x = -5f, y = 1f), 1f to parado
                    ) else parado
                    val pisca = if (anima) quadros(fase(ms, 4500), suave, 0f to parado, 0.93f to parado, 0.96f to Pose(sy = 0.1f), 1f to parado) else parado
                    withTransform({
                        translate(olhar.x, olhar.y)
                        scale(1f, pisca.sy, caixaDoRosto.center)
                    }) {
                        traços.forEach { desenhaTraco(it) }
                    }
                }
                if (nome == "coach") drawPath(viseira, Color.White, style = Stroke(5f, cap = StrokeCap.Round))
            }
            if (nome == "sono") {
                listOf(Triple(100f, 20f, 0L), Triple(112f, 8f, 1300L)).forEach { (x, y, atraso) ->
                    val f = if (anima) fase(ms + 2600 - atraso, 2600) else 0.4f
                    val alfa = if (anima) (if (f < 0.4f) f / 0.4f else 1f - (f - 0.4f) / 0.6f) else 1f
                    val dx = if (anima) entre(0f, 8f, f) else 0f
                    val dy = if (anima) entre(8f, -12f, f) else 0f
                    val letra = medidor.measure("z", Letra(16f, 20f, 800).estilo().copy(color = Color.White, fontSize = (16f / fontScale / density).sp))
                    drawText(letra, topLeft = Offset(x + dx, y + dy - letra.firstBaseline), alpha = alfa.coerceIn(0f, 1f))
                }
            }
        }
    }
}

private fun DrawScope.mancha(cor: Color, centro: Offset, raio: Float) {
    drawCircle(Brush.radialGradient(listOf(cor, cor.copy(alpha = 0f)), center = centro, radius = raio), raio, centro)
}

private fun DrawScope.desenhaTraco(t: Traco) {
    when (t) {
        is Traco.Linha -> drawPath(t.caminho, tintaDoRosto, style = Stroke(t.espessura, cap = StrokeCap.Round))
        is Traco.Cheio -> drawPath(t.caminho, tintaDoRosto)
        is Traco.Ret -> drawRoundRect(tintaDoRosto, Offset(t.x, t.y), Size(t.w, t.h), CornerRadius(t.r))
        is Traco.Bola -> drawCircle(tintaDoRosto, t.r, Offset(t.cx, t.cy))
        is Traco.Elipse -> drawOval(tintaDoRosto, Offset(t.cx - t.rx, t.cy - t.ry), Size(t.rx * 2, t.ry * 2))
        is Traco.Bochecha -> drawCircle(
            Brush.radialGradient(
                0f to Color(0xF2FF7FA8), 0.45f to Color(0x99FF8FB4), 1f to Color(0x00FFB3C7),
                center = Offset(t.cx, t.cy), radius = 8f
            ),
            8f, Offset(t.cx, t.cy), alpha = 0.85f
        )
    }
}
