package com.meuritmo.app.nativo

import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import dynamiccolor.DynamicScheme
import dynamiccolor.MaterialDynamicColors
import hct.Hct
import org.json.JSONObject
import scheme.SchemeExpressive
import scheme.SchemeFidelity
import scheme.SchemeFruitSalad
import scheme.SchemeMonochrome
import scheme.SchemeNeutral
import scheme.SchemeTonalSpot
import scheme.SchemeVibrant

/** Paleta do HTML: padrão do app, ou a cor, o estilo e o contraste guardados em mcu. */
internal data class AjusteDeCor(
    val ligada: Boolean,
    val cor: String,
    val estilo: String,
    val contraste: Double
)

internal val estilosDeCor = listOf(
    "tonal" to "Tonal (suave)",
    "vibrante" to "Vibrante",
    "expressivo" to "Expressivo",
    "fiel" to "Fiel à cor",
    "neutro" to "Neutro",
    "frutas" to "Divertido",
    "mono" to "Preto e branco"
)

internal val sementesDeCor = listOf("#6750a4", "#0b57d0", "#00897b", "#2e7d32", "#c8a000", "#e8710a", "#c62828", "#d81b60")

internal fun ajusteDeCor(estado: JSONObject): AjusteDeCor {
    val mcu = estado.optJSONObject("mcu") ?: JSONObject()
    val estilo = mcu.optString("estilo", "tonal").ifEmpty { "tonal" }
    val contraste = mcu.optDouble("contraste", 0.0).let { if (it == 0.5 || it == 1.0) it else 0.0 }
    val estiloOk = if (estilosDeCor.any { it.first == estilo }) estilo else "tonal"
    return AjusteDeCor(mcu.optBoolean("on", false), mcu.optString("cor", "#6750a4").ifEmpty { "#6750a4" }, estiloOk, contraste)
}

internal fun gravarAjusteDeCor(estado: JSONObject, ajuste: AjusteDeCor) {
    estado.put(
        "mcu",
        JSONObject().put("on", ajuste.ligada).put("cor", ajuste.cor).put("estilo", ajuste.estilo).put("contraste", ajuste.contraste)
    )
}

@Composable
internal fun coresDoApp(escuro: Boolean, ajuste: AjusteDeCor): Cores {
    val base = if (escuro) coresEscuras else coresClaras
    if (!ajuste.ligada) return base
    val contexto = LocalContext.current
    if (ajuste.cor == "aparelho" && Build.VERSION.SDK_INT >= 31) {
        val esquema = if (escuro) dynamicDarkColorScheme(contexto) else dynamicLightColorScheme(contexto)
        return base.copy(
            fundo = esquema.surface,
            cartao = esquema.surfaceContainer,
            texto = esquema.onSurface,
            suave = esquema.onSurfaceVariant,
            linha = esquema.outlineVariant,
            primario = esquema.primary,
            sobrePrimario = esquema.onPrimary,
            recipiente = esquema.secondaryContainer,
            sobreRecipiente = esquema.onSecondaryContainer,
            alto = esquema.surfaceContainerHigh,
            terciario = esquema.tertiary,
            circuloConexao = esquema.secondaryContainer
        )
    }
    val semente = if (ajuste.cor == "aparelho") "#6750a4" else ajuste.cor
    return coresDoEsquema(esquema(semente, ajuste.estilo, escuro, ajuste.contraste), base)
}

internal fun amostraDeEstilo(cor: String, estilo: String, escuro: Boolean, contraste: Double): Triple<Color, Color, Color> {
    val esquema = esquema(if (cor == "aparelho") "#6750a4" else cor, estilo, escuro, contraste)
    val papeis = MaterialDynamicColors()
    return Triple(
        Color(papeis.primary().getArgb(esquema)),
        Color(papeis.secondary().getArgb(esquema)),
        Color(papeis.tertiary().getArgb(esquema))
    )
}

internal fun argbDeHex(hex: String): Int {
    val limpo = hex.removePrefix("#")
    if (limpo.length != 6 || limpo.any { it !in "0123456789abcdefABCDEF" }) return 0xFF6750A4.toInt()
    return (0xFF000000 or limpo.toLong(16)).toInt()
}

internal fun hexDeArgb(argb: Int) = "#%06x".format(argb and 0xFFFFFF)

internal fun hctDeHex(hex: String): Triple<Double, Double, Double> {
    val hct = Hct.fromInt(argbDeHex(hex))
    return Triple(hct.hue, hct.chroma, hct.tone)
}

internal fun hexDeHct(matiz: Double, croma: Double, tom: Double) = hexDeArgb(Hct.from(matiz, croma, tom).toInt())

private fun esquema(hex: String, estilo: String, escuro: Boolean, contraste: Double): DynamicScheme {
    val fonte = Hct.fromInt(argbDeHex(hex))
    return when (estilo) {
        "vibrante" -> SchemeVibrant(fonte, escuro, contraste)
        "expressivo" -> SchemeExpressive(fonte, escuro, contraste)
        "fiel" -> SchemeFidelity(fonte, escuro, contraste)
        "neutro" -> SchemeNeutral(fonte, escuro, contraste)
        "frutas" -> SchemeFruitSalad(fonte, escuro, contraste)
        "mono" -> SchemeMonochrome(fonte, escuro, contraste)
        else -> SchemeTonalSpot(fonte, escuro, contraste)
    }
}

private fun coresDoEsquema(esquema: DynamicScheme, base: Cores): Cores {
    val papeis = MaterialDynamicColors()
    fun cor(papel: dynamiccolor.DynamicColor) = Color(papel.getArgb(esquema))
    return base.copy(
        fundo = cor(papeis.surface()),
        cartao = cor(papeis.surfaceContainer()),
        texto = cor(papeis.onSurface()),
        suave = cor(papeis.onSurfaceVariant()),
        linha = cor(papeis.outlineVariant()),
        primario = cor(papeis.primary()),
        sobrePrimario = cor(papeis.onPrimary()),
        recipiente = cor(papeis.secondaryContainer()),
        sobreRecipiente = cor(papeis.onSecondaryContainer()),
        alto = cor(papeis.surfaceContainerHigh()),
        terciario = cor(papeis.tertiary()),
        circuloConexao = cor(papeis.secondaryContainer())
    )
}
