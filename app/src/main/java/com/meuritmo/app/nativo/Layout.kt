package com.meuritmo.app.nativo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Quantas colunas a tela usa: uma em pé, duas deitada ou no tablet. */
internal val LocalColunas = staticCompositionLocalOf { 1 }

private const val INTEIRA = "inteira"

/**
 * Cada filho é um bloco. Com mais de uma coluna, o bloco vai para a coluna mais curta;
 * [Inteira] atravessa a tela e alinha as colunas de novo.
 */
@Composable
internal fun Colunas(modifier: Modifier = Modifier, colunas: Int = LocalColunas.current, vao: Dp = 10.dp, conteudo: @Composable () -> Unit) {
    Layout(conteudo, modifier.fillMaxWidth()) { medidas, limites ->
        val largura = limites.maxWidth
        val n = colunas.coerceAtLeast(1)
        val entre = vao.roundToPx()
        val lado = 16.dp.roundToPx()
        val larguraDaColuna = (largura - lado * (n - 1)) / n
        val alturas = IntArray(n)
        val postos = medidas.map { m ->
            if (m.layoutId == INTEIRA || n == 1) {
                val p = m.measure(Constraints.fixedWidth(largura))
                val y = alturas.max().let { if (it > 0 && p.height > 0) it + entre else it }
                alturas.fill(y + p.height)
                Triple(p, 0, y)
            } else {
                val p = m.measure(Constraints.fixedWidth(larguraDaColuna))
                val i = alturas.indices.minBy { alturas[it] }
                val y = alturas[i] + if (alturas[i] > 0 && p.height > 0) entre else 0
                alturas[i] = y + p.height
                Triple(p, i * (larguraDaColuna + lado), y)
            }
        }
        layout(largura, alturas.max()) { postos.forEach { (p, x, y) -> p.placeRelative(x, y) } }
    }
}

@Composable
internal fun Inteira(conteudo: @Composable () -> Unit) {
    Box(Modifier.layoutId(INTEIRA).fillMaxWidth()) { Column(Modifier.fillMaxWidth()) { conteudo() } }
}

/** Um bloco com vários elementos empilhados. */
@Composable
internal fun Bloco(modifier: Modifier = Modifier, conteudo: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth()) { conteudo() }
}
