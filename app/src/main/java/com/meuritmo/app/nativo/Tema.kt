package com.meuritmo.app.nativo

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.meuritmo.app.R

/** Os mesmos papéis de cor do :root do HTML, nos temas claro e escuro. */
internal data class Cores(
    val fundo: Color,
    val cartao: Color,
    val texto: Color,
    val suave: Color,
    val linha: Color,
    val primario: Color,
    val sobrePrimario: Color,
    val recipiente: Color,
    val sobreRecipiente: Color,
    val alto: Color,
    val terciario: Color,
    val bom: Color,
    val atencao: Color,
    val erro: Color,
    val circuloConexao: Color
) {
    /** Equivale a color-mix(in srgb, cor parte%, cartao). */
    fun tingido(cor: Color, parte: Float = 0.11f) = Color(
        red = cor.red * parte + cartao.red * (1 - parte),
        green = cor.green * parte + cartao.green * (1 - parte),
        blue = cor.blue * parte + cartao.blue * (1 - parte)
    )
}

internal val coresClaras = Cores(
    fundo = Color(0xFFFEF7FF), cartao = Color(0xFFF3EDF7), texto = Color(0xFF1D1B20), suave = Color(0xFF49454F),
    linha = Color(0xFFCAC4D0), primario = Color(0xFF6750A4), sobrePrimario = Color.White,
    recipiente = Color(0xFFE8DEF8), sobreRecipiente = Color(0xFF1D192B), alto = Color(0xFFE6E0E9),
    terciario = Color(0xFF983D67), bom = Color(0xFF006D3B), atencao = Color(0xFF8A5000), erro = Color(0xFFB3261E),
    circuloConexao = Color(0xFFD2C4EE)
)

internal val coresEscuras = Cores(
    fundo = Color(0xFF141218), cartao = Color(0xFF211F26), texto = Color(0xFFE6E0E9), suave = Color(0xFFCAC4D0),
    linha = Color(0xFF49454F), primario = Color(0xFFD0BCFF), sobrePrimario = Color(0xFF381E72),
    recipiente = Color(0xFF4A4458), sobreRecipiente = Color(0xFFE8DEF8), alto = Color(0xFF36343B),
    terciario = Color(0xFFFCAFC8), bom = Color(0xFF6DDE9A), atencao = Color(0xFFFFB95C), erro = Color(0xFFFFB4AB),
    circuloConexao = Color(0xFF3A3057)
)

internal val LocalCores = staticCompositionLocalOf { coresEscuras }

private val familias = HashMap<Triple<Int, Float, Float>, FontFamily>()

@OptIn(ExperimentalTextApi::class)
private fun familia(peso: Int, largura: Float, rond: Float): FontFamily = familias.getOrPut(Triple(peso, largura, rond)) {
    FontFamily(
        Font(
            R.font.gsflex,
            weight = FontWeight(peso),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(peso),
                FontVariation.width(largura),
                FontVariation.Setting("ROND", rond)
            )
        )
    )
}

/** Eixos da Google Sans Flex usados em cada papel do HTML. */
internal data class Letra(val tamanho: Float, val linha: Float, val peso: Int, val largura: Float = 100f, val rond: Float = 50f) {
    fun estilo() = TextStyle(
        fontFamily = familia(peso, largura, rond),
        fontWeight = FontWeight(peso),
        fontSize = tamanho.sp,
        lineHeight = linha.sp,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
    )

    companion object {
        val titulo = Letra(32f, 40f, 800, 110f, 100f)
        val cartao = Letra(16f, 24f, 720, 118f, 100f)
        val widget = Letra(14f, 18f, 720, 118f, 100f)
        val corpo = Letra(16f, 24f, 400)
        val apoio = Letra(14f, 20f, 400, 96f)
        val nota = Letra(12f, 16f, 400, 96f)
        val botao = Letra(14f, 20f, 700)
        fun numero(tamanho: Float) = Letra(tamanho, tamanho * 1.2f, 800, 110f, 100f)
    }
}

@Composable
internal fun Texto(
    texto: String,
    letra: Letra = Letra.corpo,
    cor: Color = LocalCores.current.texto,
    modifier: Modifier = Modifier,
    alinhar: TextAlign? = null,
    linhas: Int = Int.MAX_VALUE
) {
    Text(texto, style = letra.estilo(), color = cor, modifier = modifier, textAlign = alinhar, maxLines = linhas, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun Texto(
    texto: AnnotatedString,
    letra: Letra,
    cor: Color = LocalCores.current.texto,
    modifier: Modifier = Modifier,
    linhas: Int = 1
) {
    Text(texto, style = letra.estilo(), color = cor, modifier = modifier, maxLines = linhas, overflow = TextOverflow.Ellipsis)
}
