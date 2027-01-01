package com.meuritmo.app.nativo

import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Consultas de leitura sobre os arquivos já gravados, no formato que a tela desenha. */
internal class Registros(val imp: JSONObject, val extra: JSONObject, val estado: JSONObject) {
    val perfil: JSONObject = estado.optJSONObject("perfil") ?: JSONObject()

    fun valor(chave: String, dia: String): Double? =
        imp.optJSONObject(chave)?.optDouble(dia, Double.NaN)?.takeIf { !it.isNaN() }

    fun semana(chave: String, dia: String): List<Double?> = seteDias(dia).map { valor(chave, it) }

    /** Os últimos registros da medida até o dia, do mais antigo ao mais novo. */
    fun ultimos(chave: String, dia: String, quantos: Int): List<Pair<String, Double>> {
        val grupo = imp.optJSONObject(chave) ?: return emptyList()
        return grupo.keys().asSequence().filter { it <= dia }.sorted().toList().takeLast(quantos)
            .mapNotNull { d -> valor(chave, d)?.let { d to it } }
    }

    fun meta(nome: String): Double {
        val padrao = when (nome) {
            "steps" -> 8000.0
            "sleep" -> 7.0
            "min" -> 90.0
            "kcal" -> 500.0
            else -> 0.0
        }
        return estado.optJSONObject("goal")?.optDouble(nome, padrao) ?: padrao
    }

    fun metaAgua(): Int = estado.optJSONObject("agua")?.optInt("meta", 2000) ?: 2000

    fun agua(dia: String): Int = estado.optJSONObject("agua")?.optJSONObject("d")?.optInt(dia, 0) ?: 0

    fun diasComAgua(): List<String> {
        val dias = estado.optJSONObject("agua")?.optJSONObject("d") ?: return emptyList()
        return dias.keys().asSequence().filter { dias.optInt(it) > 0 }.sortedDescending().toList()
    }

    fun altura(): Double? = perfil.optString("altura").replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }

    fun imc(kg: Double): Double? = altura()?.let { kg / (it / 100) / (it / 100) }

    fun idade(em: LocalDate = LocalDate.now()): Int? {
        val nascimento = data(perfil.optString("nasc")) ?: return null
        val anos = em.year - nascimento.year
        return if (em.dayOfYear < nascimento.withYear(em.year).dayOfYear) anos - 1 else anos
    }

    /** Fases da noite: letra a, r, l ou d seguida dos minutos. */
    fun noite(dia: String): Noite? {
        val bruto = imp.optJSONObject("night")?.optJSONArray(dia) ?: return null
        if (bruto.length() < 2) return null
        val fases = Regex("([a-z])(\\d+)").findAll(bruto.optString(2)).map { it.groupValues[1][0] to it.groupValues[2].toInt() }.toList()
        return Noite(bruto.optInt(0), bruto.optInt(1), fases)
    }

    fun coracaoDoDia(dia: String): CoracaoDia? {
        val bruto = extra.optJSONObject("hrday")?.optJSONArray(dia) ?: return null
        val amostras = bruto.optString(2).split(',').map { it.trim().toDoubleOrNull()?.takeIf { v -> v > 0 } }
        if (amostras.none { it != null }) return null
        return CoracaoDia(bruto.optDouble(0), bruto.optDouble(1), amostras)
    }

    /** Do mais novo para o mais antigo. */
    val treinos: List<JSONArray> by lazy {
        val todos = extra.optJSONArray("w") ?: JSONArray()
        (0 until todos.length()).mapNotNull { todos.optJSONArray(it) }.sortedByDescending { DadosNativos.chaveTreino(it) }
    }

    /** Dias seguidos com a meta de passos: a sequência atual e a maior. */
    fun sequencia(ate: String): Pair<Int, Int> {
        val grupo = imp.optJSONObject("steps") ?: return 0 to 0
        val alvo = meta("steps")
        var maior = 0
        var atual = 0
        var anterior: LocalDate? = null
        grupo.keys().asSequence().filter { it <= ate && (valor("steps", it) ?: 0.0) >= alvo }.sorted().forEach { dia ->
            val d = data(dia) ?: return@forEach
            atual = if (anterior?.plusDays(1) == d) atual + 1 else 1
            anterior = d
            maior = maxOf(maior, atual)
        }
        val fim = data(ate)
        val emCurso = anterior != null && fim != null && !anterior!!.isBefore(fim.minusDays(1))
        return (if (emCurso) atual else 0) to maior
    }
}

internal data class Noite(val inicio: Int, val duracao: Int, val fases: List<Pair<Char, Int>>) {
    fun minutos(fase: Char) = fases.filter { it.first == fase }.sumOf { it.second }
}

internal data class CoracaoDia(val minimo: Double, val maximo: Double, val amostras: List<Double?>)

internal fun seteDias(ate: String): List<String> {
    val fim = data(ate) ?: LocalDate.now()
    return (6 downTo 0).map { fim.minusDays(it.toLong()).toString() }
}

internal fun semanaDeDomingo(dia: String): List<String> {
    val inicio = (data(dia) ?: LocalDate.now()).with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    return (0..6).map { inicio.plusDays(it.toLong()).toString() }
}

internal fun letraDoDia(dia: String): String = data(dia)?.let {
    val letras = when (Idioma.codigo()) {
        "en" -> "MTWTFSS"
        "es" -> "LMXJVSD"
        else -> "STQQSSD"
    }
    letras[it.dayOfWeek.value - 1].toString()
} ?: ""

internal fun num(valor: Double?, casas: Int = 0): String {
    if (valor == null || valor.isNaN() || valor.isInfinite()) return "–"
    val formato = NumberFormat.getNumberInstance(Idioma.locale())
    formato.maximumFractionDigits = casas
    return formato.format(valor)
}

internal fun relogio(minutos: Int): String {
    val m = ((minutos % 1440) + 1440) % 1440
    return "%02d:%02d".format(m / 60, m % 60)
}

internal fun duracao(minutos: Int): String =
    if (minutos < 60) "${minutos}min" else "${minutos / 60}h %02dmin".format(minutos % 60)
