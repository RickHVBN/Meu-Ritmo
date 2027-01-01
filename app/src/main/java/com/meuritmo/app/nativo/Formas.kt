package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Formas radiais do banco m3-formas, com os mesmos parâmetros da função onda() do HTML. */
internal enum class FormaM3(val ondas: Int, val fundo: Float, val curva: Float) {
    Cookie9(9, 0.09f, 1f),
    Flor(8, 0.42f, 1.3f)
}

@Composable
internal fun Forma(forma: FormaM3, cor: Color, modifier: Modifier) {
    Canvas(modifier) {
        val unidade = size.minDimension / 100f
        val caminho = Path()
        val meiaVolta = PI.toFloat() / 2
        for (i in 0 until 240) {
            val a = i / 240f * 2 * PI.toFloat() - meiaVolta
            val c = (1 + cos(forma.ondas * (a + meiaVolta))) / 2
            val r = 48f * (1 - forma.fundo + forma.fundo * c.pow(forma.curva)) * unidade
            val x = center.x + r * cos(a)
            val y = center.y + r * sin(a)
            if (i == 0) caminho.moveTo(x, y) else caminho.lineTo(x, y)
        }
        caminho.close()
        drawPath(caminho, cor)
    }
}
