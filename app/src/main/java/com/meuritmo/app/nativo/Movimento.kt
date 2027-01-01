package com.meuritmo.app.nativo

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp

/** Molas espaciais do esquema expressivo (banco M3_MOLAS). */
internal object Molas {
    fun <T> espacialRapida() = spring<T>(dampingRatio = 0.6f, stiffness = 800f)
    fun <T> espacialPadrao() = spring<T>(dampingRatio = 0.8f, stiffness = 380f)
}

internal data class Cantos(val cimaEsquerda: Dp, val cimaDireita: Dp, val baixoDireita: Dp, val baixoEsquerda: Dp) {
    constructor(todos: Dp) : this(todos, todos, todos, todos)
}

/** Troca os cantos enquanto o dedo está no controle, como o :active do HTML. */
@Composable
internal fun formaDeToque(apertado: Boolean, repouso: Cantos, pressionado: Dp): RoundedCornerShape {
    val alvo = if (apertado) Cantos(pressionado) else repouso
    val a by animateDpAsState(alvo.cimaEsquerda, Molas.espacialRapida(), label = "canto")
    val b by animateDpAsState(alvo.cimaDireita, Molas.espacialRapida(), label = "canto")
    val c by animateDpAsState(alvo.baixoDireita, Molas.espacialRapida(), label = "canto")
    val d by animateDpAsState(alvo.baixoEsquerda, Molas.espacialRapida(), label = "canto")
    return RoundedCornerShape(a, b, c, d)
}

@Composable
internal fun Modifier.encolhe(apertado: Boolean, escala: Float): Modifier {
    val atual by animateFloatAsState(if (apertado) escala else 1f, Molas.espacialRapida(), label = "toque")
    return graphicsLayer {
        scaleX = atual
        scaleY = atual
    }
}
