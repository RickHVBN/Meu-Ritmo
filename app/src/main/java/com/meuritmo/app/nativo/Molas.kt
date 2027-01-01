package com.meuritmo.app.nativo

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp

/** Escolha de movimento dos Ajustes, na mesma conta da FM() do HTML. */
internal data class Fisica(val ligada: Boolean = true, val tipo: String = "exp", val z: Float = 1f, val k: Float = 1f) {
    private fun <T> mola(rigidez: Float, amortecimento: Float): FiniteAnimationSpec<T> {
        if (!ligada) return snap()
        var r = rigidez
        var a = amortecimento
        if (a < 1f) {
            if (tipo == "pad") {
                a = 0.9f
                r = when (rigidez) { 800f -> 1400f; 380f -> 700f; 200f -> 300f; else -> rigidez * 1.75f }
            } else if (tipo == "meu") {
                a = (1 - (1.5f - z) * 0.75f).coerceIn(0.2f, 1f)
                r *= k * k
            }
        }
        return spring(dampingRatio = a, stiffness = r)
    }

    fun <T> rapida(): FiniteAnimationSpec<T> = mola(800f, 0.6f)
    fun <T> padrao(): FiniteAnimationSpec<T> = mola(380f, 0.8f)
    fun <T> lenta(): FiniteAnimationSpec<T> = mola(200f, 0.8f)
    fun <T> efeito(): FiniteAnimationSpec<T> = mola(1600f, 1f)
}

internal val LocalFisica = staticCompositionLocalOf { Fisica() }

internal data class Cantos(val cimaEsquerda: Dp, val cimaDireita: Dp, val baixoDireita: Dp, val baixoEsquerda: Dp) {
    constructor(todos: Dp) : this(todos, todos, todos, todos)
}

/** Troca os cantos enquanto o dedo está no controle, como o :active do HTML. */
@Composable
internal fun formaDeToque(apertado: Boolean, repouso: Cantos, pressionado: Dp): RoundedCornerShape {
    val alvo = if (apertado) Cantos(pressionado) else repouso
    val fisica = LocalFisica.current
    val a by animateDpAsState(alvo.cimaEsquerda, fisica.rapida(), label = "canto")
    val b by animateDpAsState(alvo.cimaDireita, fisica.rapida(), label = "canto")
    val c by animateDpAsState(alvo.baixoDireita, fisica.rapida(), label = "canto")
    val d by animateDpAsState(alvo.baixoEsquerda, fisica.rapida(), label = "canto")
    return RoundedCornerShape(a.coerceAtLeast(Dp(0f)), b.coerceAtLeast(Dp(0f)), c.coerceAtLeast(Dp(0f)), d.coerceAtLeast(Dp(0f)))
}

@Composable
internal fun Modifier.encolhe(apertado: Boolean, escala: Float): Modifier {
    val atual by animateFloatAsState(if (apertado) escala else 1f, LocalFisica.current.rapida(), label = "toque")
    return graphicsLayer {
        scaleX = atual
        scaleY = atual
    }
}

/** Toque com a resposta de escala das regras: 0,92 no botão e 0,96 no cartão. */
internal fun Modifier.toque(escala: Float = 0.96f, ligado: Boolean = true, aoTocar: () -> Unit): Modifier = composed {
    val fonte = remember { MutableInteractionSource() }
    val apertado by fonte.collectIsPressedAsState()
    this.encolhe(apertado, escala).clickable(fonte, LocalIndication.current, enabled = ligado, onClick = aoTocar)
}
