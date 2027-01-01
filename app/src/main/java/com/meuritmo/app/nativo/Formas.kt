package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Formas radiais do banco m3-formas, com os mesmos parâmetros da função onda() do HTML. */
internal enum class FormaM3(val ondas: Int, val fundo: Float, val curva: Float = 1f, val giro: Float = 0f) {
    Circulo(1, 0f),
    Cookie4(4, 0.24f, 0.8f, (PI / 4).toFloat()),
    Cookie6(6, 0.11f),
    Cookie7(7, 0.11f),
    Cookie9(9, 0.09f),
    Cookie12(12, 0.09f),
    Ensolarado(8, 0.17f, 2f),
    EstouroSuave(16, 0.5f, 2.4f),
    Flor(8, 0.42f, 1.3f)
}

private fun caminhoDaForma(forma: FormaM3, size: Size, caminho: Path) {
    val unidade = size.minDimension / 100f
    val cx = size.width / 2
    val cy = size.height / 2
    val quarto = (PI / 2).toFloat()
    for (i in 0 until 240) {
        val a = i / 240f * 2 * PI.toFloat() - quarto
        val c = (1 + cos(forma.ondas * (a + quarto + forma.giro))) / 2
        val r = 48f * (1 - forma.fundo + forma.fundo * c.pow(forma.curva)) * unidade
        val x = cx + r * cos(a)
        val y = cy + r * sin(a)
        if (i == 0) caminho.moveTo(x, y) else caminho.lineTo(x, y)
    }
    caminho.close()
}

internal fun formaComoRecorte(forma: FormaM3): Shape = GenericShape { size, _ -> caminhoDaForma(forma, size, this) }

@Composable
internal fun Forma(forma: FormaM3, cor: Color, modifier: Modifier) {
    Canvas(modifier) {
        val caminho = Path()
        caminhoDaForma(forma, size, caminho)
        drawPath(caminho, cor)
    }
}

/** Coração do banco m3-formas. */
internal const val CAMINHO_CORACAO = "M50 94L8 46C-8 26 4 6 24 6C36 6 42 14 50 24C58 14 64 6 76 6C96 6 108 26 92 46Z"
