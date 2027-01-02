package com.meuritmo.app.nativo

import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.TreeMap

/** Consultas de leitura sobre os arquivos já gravados, no formato que a tela desenha. */
internal class Registros(
    val imp: JSONObject,
    val extra: JSONObject,
    val estado: JSONObject,
    val exames: JSONArray = JSONArray(),
    val hc: JSONObject = JSONObject()
) {
    val perfil: JSONObject = estado.optJSONObject("perfil") ?: JSONObject()
    val prefs = Preferencias(estado)
    val calc by lazy { Calculos(this) }

    private val apagados: List<String> = estado.optJSONArray("del")?.let { l -> (0 until l.length()).map { l.optString(it) } }.orEmpty()
    fun apagado(dia: String) = apagados.any { dia.startsWith(it) }

    private val series = HashMap<String, TreeMap<String, Double>>()

    /** Dias de uma medida, em ordem. "energy" e "rest" são calculados como no HTML. */
    fun serie(chave: String): TreeMap<String, Double> = series.getOrPut(chave) {
        val mapa = TreeMap<String, Double>()
        when (chave) {
            "energy" -> calc.energia.forEach { (d, v) -> mapa[d] = v.toDouble() }
            "rest" -> calc.referencia.forEach { (d, v) -> mapa[d] = v.first.toDouble() }
            else -> imp.optJSONObject(chave)?.let { grupo ->
                grupo.keys().forEach { d ->
                    val bruto = grupo.opt(d)
                    val v = when (bruto) {
                        is Number -> bruto.toDouble()
                        is String -> bruto.replace(',', '.').toDoubleOrNull() ?: Double.NaN
                        else -> grupo.optDouble(d, Double.NaN)
                    }
                    if (!v.isNaN() && !apagado(d)) mapa[d] = v
                }
            }
        }
        if (chave == "weight") estado.optJSONObject("pesos")?.let { pesos ->
            pesos.keys().forEach { d ->
                val v = pesos.optDouble(d, Double.NaN)
                if (!v.isNaN() && !apagado(d)) mapa[d] = v
            }
        }
        mapa
    }

    fun numero(grupo: String, dia: String): Double? {
        if (apagado(dia)) return null
        val bruto = imp.optJSONObject(grupo)?.opt(dia) ?: return null
        val v = when (bruto) {
            is Number -> bruto.toDouble()
            is String -> bruto.replace(',', '.').toDoubleOrNull()
            else -> null
        }
        return v?.takeIf { it.isFinite() }
    }

    fun hora(dia: String): JSONObject? = if (apagado(dia)) null else imp.optJSONObject("hora")?.optJSONObject(dia)

    fun numerosDaHora(dia: String, campo: String): List<Double>? {
        val lista = hora(dia)?.optJSONArray(campo) ?: return null
        return (0 until lista.length()).map { lista.optDouble(it, 0.0) }
    }

    fun referencia(dia: String): Pair<Int, Int>? {
        val bruto = if (apagado(dia)) null else imp.optJSONObject("ref")?.optJSONArray(dia)
        if (bruto == null || bruto.length() < 1) return null
        return bruto.optInt(0) to bruto.optInt(1, 194)
    }

    fun leiturasDoDia(dia: String): Pair<String, List<Pair<Int, Int>>>? {
        val bruto = if (apagado(dia)) null else imp.optJSONObject("leit")?.optJSONArray(dia)
        if (bruto == null) return null
        val fonte = bruto.optString(0)
        val lista = bruto.optJSONArray(1) ?: return null
        val itens = (0 until lista.length()).mapNotNull { i ->
            val par = lista.optJSONArray(i) ?: return@mapNotNull null
            par.optInt(0) to par.optInt(1)
        }
        return fonte to itens
    }

    fun gps(chave: String): List<Pair<Double, Double>> {
        val lista = imp.optJSONObject("gps")?.optJSONArray(chave) ?: return emptyList()
        return (0 until lista.length()).mapNotNull { i ->
            val p = lista.optJSONArray(i) ?: return@mapNotNull null
            if (p.length() < 2) null else p.optDouble(0) to p.optDouble(1)
        }
    }

    fun diasComHrday(): Int = extra.optJSONObject("hrday")?.keys()?.asSequence()?.count { !apagado(it) } ?: 0

    fun ecgs(): List<Pair<String, String>> {
        val lista = imp.optJSONArray("ecg") ?: return emptyList()
        return (0 until lista.length()).mapNotNull { i ->
            val item = lista.optJSONArray(i) ?: return@mapNotNull null
            val dia = item.optString(0)
            if (dia.isEmpty() || apagado(dia)) null else dia to item.optString(1)
        }.sortedBy { it.first }
    }

    fun tracoEcg(dia: String): JSONObject? = if (apagado(dia)) null else imp.optJSONObject("ecgt")?.optJSONObject(dia)

    fun itensHc(medida: String): List<Pair<String, Any>> {
        val lista = hc.optJSONObject(medida)?.optJSONArray("itens") ?: return emptyList()
        return (0 until lista.length()).mapNotNull { i ->
            val par = lista.optJSONArray(i) ?: return@mapNotNull null
            val quando = par.optString(0)
            if (quando.isEmpty()) null else quando to (par.opt(1) ?: "")
        }.sortedBy { it.first }
    }

    fun quantosHc(medida: String): Int {
        val grupo = hc.optJSONObject(medida) ?: return itensHc(medida).size
        return maxOf(grupo.optInt("n", 0), itensHc(medida).size)
    }

    fun pesoManual(dia: String): Double? {
        val v = estado.optJSONObject("pesos")?.optDouble(dia, Double.NaN) ?: return null
        return v.takeIf { it.isFinite() }
    }

    fun valor(chave: String, dia: String): Double? = serie(chave)[dia]

    fun semana(chave: String, dia: String): List<Double?> = seteDias(dia).map { valor(chave, it) }

    /** Os últimos registros da medida até o dia, do mais antigo ao mais novo. */
    fun ultimos(chave: String, dia: String, quantos: Int): List<Pair<String, Double>> =
        serie(chave).headMap(dia, true).entries.toList().takeLast(quantos).map { it.key to it.value }

    fun meta(nome: String): Double {
        val padrao = when (nome) {
            "steps" -> 8000.0
            "sleep" -> 7.0
            "min" -> 90.0
            "kcal" -> 500.0
            else -> 0.0
        }
        val bruto = estado.optJSONObject("goal")?.opt(nome)
        val lido = when (bruto) {
            is Number -> bruto.toDouble()
            is String -> bruto.replace(',', '.').toDoubleOrNull()
            else -> null
        }
        return lido?.takeIf { it.isFinite() && it > 0 } ?: padrao
    }

    fun metaAgua(): Int = estado.optJSONObject("agua")?.optInt("meta", 2000) ?: 2000

    fun agua(dia: String): Int = estado.optJSONObject("agua")?.optJSONObject("d")?.optInt(dia, 0) ?: 0

    fun diasComAgua(): List<String> {
        val dias = estado.optJSONObject("agua")?.optJSONObject("d") ?: return emptyList()
        return dias.keys().asSequence().filter { dias.optInt(it) > 0 }.sortedDescending().toList()
    }

    fun campo(nome: String): String = if (perfil.isNull(nome)) "" else perfil.optString(nome)

    fun altura(): Double? = campo("altura").replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }

    fun imc(kg: Double): Double? = altura()?.let { kg / (it / 100) / (it / 100) }

    fun feminino() = campo("sexo").startsWith("f", ignoreCase = true)

    fun idade(em: LocalDate = LocalDate.now()): Int? {
        val nascimento = data(campo("nasc")) ?: return null
        val anos = em.year - nascimento.year
        return if (em.monthValue < nascimento.monthValue || (em.monthValue == nascimento.monthValue && em.dayOfMonth < nascimento.dayOfMonth)) anos - 1 else anos
    }

    /** Nome usado nas saudações: apelido quando ativado, ou o primeiro nome. */
    fun nomeDeTratamento(): String {
        if (prefs.escondeNome) return ""
        val apelido = campo("apelido").trim()
        return if (perfil.optBoolean("usaApelido") && apelido.isNotEmpty()) apelido else campo("nome")
    }

    private fun arrayDe(grupo: String, dia: String): JSONArray? =
        if (apagado(dia)) null else imp.optJSONObject(grupo)?.optJSONArray(dia)

    private val noites = HashMap<String, Noite?>()

    /** Fases da noite: letra a, r, l, d ou x seguida dos minutos. */
    fun noite(dia: String): Noite? = noites.getOrPut(dia) {
        val bruto = arrayDe("night", dia)
        if (bruto == null || bruto.length() < 2) null
        else Noite(
            bruto.optInt(0), bruto.optInt(1),
            Regex("([a-z])(\\d+)").findAll(bruto.optString(2)).map { it.groupValues[1][0] to it.groupValues[2].toInt() }.toList()
        )
    }

    val diasComNoite: List<String> by lazy {
        imp.optJSONObject("night")?.keys()?.asSequence()?.filter { !apagado(it) }?.sorted()?.toList().orEmpty()
    }

    /** Séries da noite: "h" batimentos, "o" oxigênio e "low" segundos abaixo de 90%. */
    fun serieDaNoite(dia: String): JSONObject? = if (apagado(dia)) null else imp.optJSONObject("sn")?.optJSONObject(dia)

    fun leituras(grupo: JSONObject?, chave: String): List<Int> {
        val lista = grupo?.optJSONArray(chave) ?: return emptyList()
        return (0 until lista.length()).map { lista.optInt(it) }
    }

    private val coracoes = HashMap<String, CoracaoDia?>()

    fun coracaoDoDia(dia: String): CoracaoDia? = coracoes.getOrPut(dia) {
        val bruto = if (apagado(dia)) null else extra.optJSONObject("hrday")?.optJSONArray(dia)
        val amostras = bruto?.optString(2)?.split(',')?.map { it.trim().toDoubleOrNull()?.takeIf { v -> v > 0 } }
        if (bruto == null || amostras == null || amostras.none { it != null }) null
        else CoracaoDia(bruto.optDouble(0), bruto.optDouble(1), amostras)
    }

    /** Do mais novo para o mais antigo, já com as regras da tela Treinos do HTML. */
    val treinos: List<JSONArray> by lazy {
        val todos = extra.optJSONArray("w") ?: JSONArray()
        val gravados = (0 until todos.length()).mapNotNull { todos.optJSONArray(it) }.filter { !apagado(it.optString(0)) }
        montarTreinos(gravados, estado.optJSONObject("treinoCfg") ?: JSONObject(), extra.optJSONArray("base"))
            .map { estimarPelaRota(it) }
            .sortedByDescending { DadosNativos.chaveTreino(it) }
    }

    fun treinosDoDia(dia: String) = treinos.filter { it.optString(0) == dia }

    /** Se o treino não traz distância e há rota GPS, estima os km como o HTML. */
    private fun estimarPelaRota(treino: JSONArray): JSONArray {
        val meta = treino.optJSONObject(5) ?: return treino
        if (meta.optDouble("km", 0.0) > 0) return treino
        val pontos = gps(treino.optString(0) + " " + meta.optString("at"))
        if (pontos.size < 2) return treino
        fun rad(g: Double) = g * Math.PI / 180.0
        var total = 0.0
        for (i in 1 until pontos.size) {
            val (a, b) = pontos[i - 1]
            val (c, d) = pontos[i]
            val h = kotlin.math.sin(rad(c - a) / 2).let { it * it } +
                kotlin.math.cos(rad(a)) * kotlin.math.cos(rad(c)) * kotlin.math.sin(rad(d - b) / 2).let { it * it }
            total += 12742 * kotlin.math.asin(kotlin.math.sqrt(h))
        }
        val novo = JSONObject(meta.toString()).put("km", Math.round(total * 100) / 100.0).put("est", true)
        return JSONArray().put(treino.opt(0)).put(treino.opt(1)).put(treino.opt(2)).put(treino.opt(3)).put(treino.opt(4)).put(novo)
    }

    fun cochilos(dia: String): List<Pair<Int, Int>> {
        if (apagado(dia)) return emptyList()
        val lista = estado.optJSONObject("cochilos")?.optJSONArray(dia) ?: return emptyList()
        return (0 until lista.length()).mapNotNull { lista.optJSONArray(it) }.map { it.optInt(0) to it.optInt(1) }
    }

    /** Primeiro e último dia com algum registro, como o MIN e o MAX do HTML. */
    private val medidas = listOf("spo2", "energy", "steps", "sleep", "hr", "fc", "weight", "stress", "kcal", "km", "min", "load")
    val primeiroDia: String by lazy { medidas.mapNotNull { serie(it).keys.firstOrNull() }.minOrNull() ?: LocalDate.now().toString() }
    val ultimoDia: String by lazy { medidas.mapNotNull { serie(it).keys.lastOrNull() }.maxOrNull() ?: LocalDate.now().toString() }

    /** Dias que o seletor de data percorre. */
    val diasNavegaveis: List<String> by lazy {
        val fim = data(ultimoDia) ?: LocalDate.now()
        var d = data(primeiroDia) ?: fim
        buildList {
            while (!d.isAfter(fim)) {
                add(d.toString())
                d = d.plusDays(1)
            }
        }
    }

    /** Dias seguidos: a sequência que chega ao último dia e a maior. */
    fun sequencia(dias: Collection<String>, fim: String = ultimoDia): Pair<Int, Int> {
        var maior = 0
        var atual = 0
        var anterior: LocalDate? = null
        dias.forEach { dia ->
            val d = data(dia) ?: return@forEach
            atual = if (anterior?.plusDays(1) == d) atual + 1 else 1
            anterior = d
            maior = maxOf(maior, atual)
        }
        val limite = data(fim)
        val emCurso = anterior != null && limite != null && !anterior!!.isBefore(limite.minusDays(1))
        return (if (emCurso) atual else 0) to maior
    }

    fun sequenciaDePassos(ate: String) = meta("steps").let { alvo ->
        sequencia(serie("steps").headMap(ate, true).filterValues { it >= alvo }.keys, ate)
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

internal fun diaMenos(dia: String, n: Int): String = (data(dia) ?: LocalDate.now()).minusDays(n.toLong()).toString()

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

/** Com casas fixas, como o toLocaleString do HTML com o mínimo igual ao máximo. */
internal fun numFixo(valor: Double?, casas: Int): String {
    if (valor == null || valor.isNaN() || valor.isInfinite()) return "–"
    val formato = NumberFormat.getNumberInstance(Idioma.locale())
    formato.maximumFractionDigits = casas
    formato.minimumFractionDigits = casas
    return formato.format(valor)
}

internal fun relogio(minutos: Int): String {
    val m = ((minutos % 1440) + 1440) % 1440
    return "%02d:%02d".format(m / 60, m % 60)
}

internal fun duracao(minutos: Int): String =
    if (minutos < 60) "${minutos}min" else "${minutos / 60}h %02dmin".format(minutos % 60)
