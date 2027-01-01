package com.meuritmo.app.nativo

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Guarda o desenho da tela para a barra poder desfocar o que passa atrás dela. */
internal class Vidro(val conteudo: GraphicsLayer, val desfoque: GraphicsLayer) {
    var origem by mutableStateOf(Offset.Zero)
}

internal fun Modifier.gravaParaVidro(vidro: Vidro): Modifier = onGloballyPositioned { vidro.origem = it.positionInRoot() }
    .drawWithContent {
        vidro.conteudo.record { this@drawWithContent.drawContent() }
        drawLayer(vidro.conteudo)
    }

/**
 * Transparência com desfoque do HTML: color-mix(--hi 82%) e backdrop-filter de 18px.
 * O desfoque usa RenderEffect, que só existe a partir do Android 12; antes disso fica quase opaco.
 */
internal fun Modifier.vidro(vidro: Vidro?, forma: Shape, rolagem: () -> Int): Modifier = composed {
    val cores = LocalCores.current
    var posicao by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { posicao = it.positionInRoot() }.drawBehind {
        rolagem()
        val contorno = forma.createOutline(size, layoutDirection, this)
        val desfocar = vidro != null && Build.VERSION.SDK_INT >= 31
        if (desfocar) {
            val camada = vidro!!.desfoque
            val raio = 30.dp.toPx()
            camada.renderEffect = BlurEffect(raio, raio, TileMode.Clamp)
            val deslocamento = posicao - vidro.origem
            camada.record { translate(-deslocamento.x, -deslocamento.y) { drawLayer(vidro.conteudo) } }
            val recorte = Path().apply { addOutline(contorno) }
            clipPath(recorte) { drawLayer(camada) }
        }
        drawOutline(contorno, cores.alto.copy(alpha = if (desfocar) 0.82f else 0.95f))
    }
}

private val curvaDoIcone = CubicBezierEasing(0.34f, 0.8f, 0.34f, 1f)

/** Giro e escala do ícone tocado na barra (--ter nas molas rápidas do HTML). */
@Composable
internal fun Modifier.animaAoEscolher(escolhido: Boolean, casa: Boolean = false): Modifier {
    val fisica = LocalFisica.current
    var anterior by remember { mutableStateOf<Boolean?>(null) }
    val giro = remember { Animatable(1f) }
    val pulo = remember { Animatable(0f) }
    LaunchedEffect(escolhido, fisica.ligada) {
        val antes = anterior
        anterior = escolhido
        if (antes != false || !escolhido || !fisica.ligada) {
            giro.snapTo(1f)
            pulo.snapTo(0f)
            return@LaunchedEffect
        }
        giro.snapTo(0f)
        delay(60)
        giro.animateTo(1f, fisica.rapida())
        if (casa) {
            pulo.snapTo(0f)
            pulo.animateTo(4f, keyframes {
                durationMillis = 750
                0f at 0 using curvaDoIcone
                1f at 188 using curvaDoIcone
                2f at 375 using curvaDoIcone
                3f at 563 using curvaDoIcone
                4f at 750 using curvaDoIcone
            })
            pulo.snapTo(0f)
        }
    }
    return graphicsLayer {
        val g = giro.value
        rotationZ = -30f * (1 - g)
        var sx = 0.6f + 0.4f * g
        var sy = sx
        val p = if (escolhido) pulo.value else 0f
        if (p > 0f && p < 4f) {
            val quadros = listOf(Triple(0f, 1f, 1f), Triple(3f, 1.25f, 0.72f), Triple(-9f, 0.85f, 1.2f), Triple(1f, 1.12f, 0.9f), Triple(0f, 1f, 1f))
            val i = p.toInt().coerceIn(0, 3)
            val f = p - i
            val a = quadros[i]
            val b = quadros[i + 1]
            translationY = (a.first + (b.first - a.first) * f).dp.toPx()
            sx *= a.second + (b.second - a.second) * f
            sy *= a.third + (b.third - a.third) * f
            transformOrigin = TransformOrigin(0.5f, 0.6f)
        }
        scaleX = sx
        scaleY = sy
    }
}

/** A forma que surge girando no ícone da área escolhida (pfforma). */
@Composable
internal fun Modifier.surgeDaForma(escolhido: Boolean): Modifier {
    val fisica = LocalFisica.current
    val p = remember { Animatable(if (escolhido && fisica.ligada) 0f else 1f) }
    LaunchedEffect(escolhido) {
        if (escolhido && fisica.ligada) {
            p.snapTo(0f)
            p.animateTo(1f, fisica.rapida())
        } else p.snapTo(1f)
    }
    return graphicsLayer {
        val v = p.value
        alpha = v.coerceIn(0f, 1f)
        rotationZ = -40f * (1 - v)
        scaleX = 0.5f + 0.5f * v
        scaleY = scaleX
    }
}

private fun abas() = listOf(
    Triple("home", Simbolos.CASA, t("Resumo")),
    Triple("trend", Simbolos.TENDENCIA, t("Tendências")),
    Triple("conq", Simbolos.ESTRELA, t("Metas")),
    Triple("perfil", Simbolos.PESSOA, t("Perfil")),
    Triple("cfg", Simbolos.AJUSTES, t("Ajustes"))
)

/** Barra flutuante em pílula, de pé embaixo ou deitada na lateral. */
@Composable
internal fun Barra(
    atual: String, modo: String, vertical: Boolean, vidro: Vidro?, rolagem: () -> Int,
    modifier: Modifier, escolher: (String) -> Unit
) {
    val forma = RoundedCornerShape(if (vertical) 28.dp else 999.dp)
    val base = modifier.shadow(6.dp, forma, clip = false).vidro(vidro, forma, rolagem).clip(forma)
    when {
        vertical -> Column(base.verticalScroll(rememberScrollState()).padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            abas().forEach { (id, simbolo, nome) -> BotaoDaBarra(atual == id, simbolo, nome, modo, true, id == "home") { escolher(id) } }
        }
        modo == "icones" -> BarraDeIcones(atual, base, escolher)
        else -> Row(base.horizontalScroll(rememberScrollState()).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            abas().forEach { (id, simbolo, nome) -> BotaoDaBarra(atual == id, simbolo, nome, modo, false, id == "home") { escolher(id) } }
        }
    }
}

@Composable
private fun BotaoDaBarra(on: Boolean, simbolo: String, nome: String, modo: String, vertical: Boolean, casa: Boolean, escolher: () -> Unit) {
    val cores = LocalCores.current
    val fonte = remember { MutableInteractionSource() }
    val apertado by fonte.collectIsPressedAsState()
    val forma = RoundedCornerShape(if (vertical) 20.dp else 999.dp)
    val tinta = if (on) cores.sobrePrimario else cores.suave
    val toque = Modifier.encolhe(apertado, 0.95f).clip(forma).background(if (on) cores.primario else cores.alto.copy(alpha = 0f))
        .clickable(fonte, LocalIndication.current, onClick = escolher).semantics {
            contentDescription = nome
            stateDescription = if (on) "✓" else ""
        }
    if (vertical) Column(toque.size(64.dp, 52.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (modo != "nomes") Box(Modifier.animaAoEscolher(on, casa).encolhe(apertado, 0.75f)) { Simbolo(simbolo, tinta, 24.dp) }
        if (modo == "nomes" || (modo == "ambos" && on)) Texto(nome, Letra(11f, 14f, 600), tinta, linhas = 1)
    } else Row(toque.padding(horizontal = if (modo == "nomes") 14.dp else 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (modo != "nomes") Box(Modifier.animaAoEscolher(on, casa).encolhe(apertado, 0.75f)) { Simbolo(simbolo, tinta, 24.dp) }
        if (modo == "nomes" || (modo == "ambos" && on)) Texto(nome, Letra(14f, 20f, 600), tinta, linhas = 1)
    }
}

/** Só ícones: o destaque desliza esticando até o item escolhido, como a pílula do HTML. */
@Composable
private fun BarraDeIcones(atual: String, modifier: Modifier, escolher: (String) -> Unit) {
    val cores = LocalCores.current
    val itens = abas()
    val indice = itens.indexOfFirst { it.first == atual }.coerceAtLeast(0)
    val fisica = LocalFisica.current
    val posicao = remember { Animatable(indice.toFloat()) }
    var origem by remember { mutableStateOf(indice.toFloat()) }
    LaunchedEffect(indice) {
        origem = posicao.value
        posicao.animateTo(indice.toFloat(), fisica.padrao())
        origem = indice.toFloat()
    }
    Box(modifier.padding(8.dp)) {
        val distancia = abs(indice - origem)
        val percurso = if (distancia > 0.01f) (abs(posicao.value - origem) / distancia).coerceIn(0f, 1f) else 1f
        val estica = if (percurso < 0.3f) percurso / 0.3f else 1f - (percurso - 0.3f) / 0.7f
        val largura = 56 + min(distancia * 60 * 0.45f, 90f) * estica.coerceIn(0f, 1f)
        Box(
            Modifier.offset { IntOffset(((posicao.value * 60 - (largura - 56) / 2).dp.toPx()).roundToInt(), 0) }
                .size(largura.dp, 48.dp)
                .graphicsLayer { scaleY = 1f - 0.2f * estica.coerceIn(0f, 1f) * if (distancia > 0.01f) 1f else 0f }
                .background(cores.primario, RoundedCornerShape(999.dp))
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            itens.forEach { (id, simbolo, nome) ->
                val fonte = remember { MutableInteractionSource() }
                val apertado by fonte.collectIsPressedAsState()
                val on = atual == id
                Box(
                    Modifier.size(56.dp, 48.dp).encolhe(apertado, 0.95f).clip(RoundedCornerShape(999.dp))
                        .clickable(fonte, LocalIndication.current) { escolher(id) }.semantics {
                            contentDescription = nome
                            stateDescription = if (on) "✓" else ""
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.animaAoEscolher(on, id == "home").encolhe(apertado, 0.75f)) {
                        Simbolo(simbolo, if (on) cores.sobrePrimario else cores.suave, 24.dp)
                    }
                }
            }
        }
    }
}
