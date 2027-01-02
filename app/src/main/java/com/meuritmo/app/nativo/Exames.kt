package com.meuritmo.app.nativo

import org.json.JSONArray
import java.time.LocalDate

/** Faixas e categorias dos exames, as mesmas da versão em HTML. */

private data class Faixa(val minimo: Double?, val maximo: Double?, val nota: String)

internal val nomesDeExame = listOf(
    "Glicose em jejum", "Hemoglobina glicada", "Colesterol total", "Colesterol LDL", "Colesterol HDL",
    "Colesterol VLDL", "Triglicerídeos", "TGO (AST)", "TGP (ALT)", "Gama GT", "Fosfatase alcalina"
)

internal val nomesDeCategoria = listOf(
    "Colesterol e triglicerídeos", "Açúcar no sangue", "Fígado", "Rins e urina", "Tireoide",
    "Sangue (hemograma)", "Vitaminas e minerais", "Coração", "Outros"
)

private val faixas = mapOf(
    "Glicose em jejum" to Faixa(70.0, 99.0, "Açúcar no sangue após jejum."),
    "Hemoglobina glicada" to Faixa(null, 5.6, "Média da glicose nos últimos 3 meses. De 5,7 a 6,4% indica pré-diabetes."),
    "Colesterol total" to Faixa(null, 189.0, "Soma das frações de colesterol."),
    "Colesterol LDL" to Faixa(null, 115.0, "Colesterol que se acumula nas artérias. Meta da SBC 2025 para baixo risco: abaixo de 115."),
    "Colesterol HDL" to Faixa(40.1, null, "Ajuda a retirar colesterol das artérias. Atividade física regular e não fumar ajudam a subir."),
    "Colesterol VLDL" to Faixa(null, 30.0, "Fração ligada aos triglicerídeos."),
    "Triglicerídeos" to Faixa(null, 149.0, "Gordura no sangue, sensível a açúcar, álcool e peso."),
    "TGO (AST)" to Faixa(null, 38.0, "Enzima do fígado e dos músculos. Treino intenso pode elevar."),
    "TGP (ALT)" to Faixa(null, 41.0, "Enzima do fígado. Gordura no fígado é uma causa comum de alta."),
    "Gama GT" to Faixa(null, 59.0, "Enzima do fígado e das vias biliares. Álcool e alguns remédios elevam."),
    "Fosfatase alcalina" to Faixa(65.0, 300.0, "Enzima do fígado e dos ossos. Também vem dos ossos, por isso o médico pode pedir outros exames para saber a origem.")
)

private val faixasJovens = mapOf(
    "Colesterol total" to (null to 169.0),
    "Colesterol LDL" to (null to 109.0),
    "Colesterol HDL" to (45.1 to null),
    "Triglicerídeos" to (null to 89.0)
)

private val categorias = listOf(
    "Colesterol e triglicerídeos" to Regex("colesterol|triglic|apolipo|lipo", RegexOption.IGNORE_CASE),
    "Açúcar no sangue" to Regex("glicose|glicemia|glicada|insulina|homa", RegexOption.IGNORE_CASE),
    "Fígado" to Regex("\\btgo\\b|\\btgp\\b|\\bast\\b|\\balt\\b|gama|fosfatase|bilirrubina|albumina", RegexOption.IGNORE_CASE),
    "Rins e urina" to Regex("ureia|creatinina|urina|ácido úrico|tfg|microalbumin", RegexOption.IGNORE_CASE),
    "Tireoide" to Regex("\\btsh\\b|\\bt3\\b|\\bt4\\b|tireo|anti-tpo", RegexOption.IGNORE_CASE),
    "Sangue (hemograma)" to Regex("hemoglobina|hemat|hemácia|leucó|plaqueta|\\bvcm\\b|\\bhcm\\b|\\bchcm\\b|\\brdw\\b|neutró|eosin|basóf|linfó|monó|segmentado|bastonete", RegexOption.IGNORE_CASE),
    "Vitaminas e minerais" to Regex("vitamina|ferro|ferritina|zinco|magnésio|cálcio|potássio|sódio|b12|fólico", RegexOption.IGNORE_CASE),
    "Coração" to Regex("troponina|ck-mb|bnp", RegexOption.IGNORE_CASE)
)

internal data class Marcador(
    val nome: String, val dia: String, val valor: Any, val unidade: String, val referencia: String,
    val categoria: String, val minimo: Double?, val maximo: Double?, val nota: String, val situacao: String,
    val idade: Int? = null, val anteriorDia: String = "", val anteriorValor: Any? = null, val anteriorSituacao: String = ""
)

internal data class Vacina(val dia: String, val nome: String, val dose: String, val lote: String, val local: String = "")

private fun limites(nome: String, referencia: String, idade: Int?): Faixa? {
    val jovem = faixasJovens[nome]
    if (idade != null && idade < 20 && jovem != null) return Faixa(jovem.first, jovem.second, "Faixa para 10 a 19 anos (SBC), com jejum.")
    faixas[nome]?.let { return it }
    val texto = referencia.replace("Referência: ", "").replace(".", "").replace(",", ".")
    val n = Regex("\\d+(\\.\\d+)?").findAll(texto).map { it.value.toDouble() }.toList()
    if (n.isEmpty()) return null
    if (texto.startsWith("<") || texto.startsWith("Até")) return Faixa(null, n[0], "")
    if (texto.startsWith(">")) return Faixa(n[0], null, "")
    return if (n.size > 1) Faixa(n[0], n[1], "") else null
}

internal fun marcadores(registros: Registros): List<Marcador> {
    data class Lancamento(val dia: String, val nome: String, val valor: Any, val unidade: String, val referencia: String, val categoria: String)
    val lista = registros.exames
    val lancamentos = (0 until lista.length()).mapNotNull { lista.optJSONArray(it) }.map { e: JSONArray ->
        Lancamento(
            e.optString(0), e.optString(1), e.opt(2) ?: "", if (e.isNull(3)) "" else e.optString(3),
            if (e.isNull(4)) "" else e.optString(4), if (e.isNull(5)) "" else e.optString(5)
        )
    }.filter { it.nome.isNotBlank() && !registros.apagado(it.dia) }
    val escolhidas = lancamentos.filter { it.categoria.isNotBlank() }.associate { it.nome to it.categoria }
    return lancamentos.sortedBy { it.dia }.groupBy { it.nome }.map { (nome, historico) ->
        val ultimo = historico.last()
        val idade = registros.idade(data(ultimo.dia) ?: LocalDate.now())
        val faixa = limites(nome, ultimo.referencia, idade)
        val v = ultimo.valor as? Number
        val situacao = when {
            faixa == null || v == null -> ""
            faixa.minimo != null && v.toDouble() < faixa.minimo -> "baixo"
            faixa.maximo != null && v.toDouble() > faixa.maximo -> "alto"
            else -> "ok"
        }
        val anterior = historico.dropLast(1).lastOrNull()
        val idadeAnterior = anterior?.let { registros.idade(data(it.dia) ?: LocalDate.now()) }
        val faixaAnterior = anterior?.let { limites(nome, it.referencia, idadeAnterior) }
        val valorAnterior = anterior?.valor as? Number
        val situacaoAnterior = when {
            anterior == null || faixaAnterior == null || valorAnterior == null -> ""
            faixaAnterior.minimo != null && valorAnterior.toDouble() < faixaAnterior.minimo -> "baixo"
            faixaAnterior.maximo != null && valorAnterior.toDouble() > faixaAnterior.maximo -> "alto"
            else -> "ok"
        }
        Marcador(
            nome, ultimo.dia, ultimo.valor, ultimo.unidade, ultimo.referencia,
            escolhidas[nome] ?: categorias.firstOrNull { it.second.containsMatchIn(nome) }?.first ?: "Outros",
            faixa?.minimo, faixa?.maximo, faixa?.nota.orEmpty(), situacao,
            idade, anterior?.dia.orEmpty(), anterior?.valor, situacaoAnterior
        )
    }
}

internal fun foraDaReferencia(registros: Registros) = marcadores(registros).count { it.situacao == "baixo" || it.situacao == "alto" }

internal fun vacinas(registros: Registros): List<Vacina> {
    val grupo = registros.imp.optJSONObject("vac") ?: return emptyList()
    return grupo.keys().asSequence().mapNotNull { chave ->
        val v = grupo.optJSONArray(chave) ?: return@mapNotNull null
        Vacina(chave.take(10), v.optString(0), v.optString(1), v.optString(2), v.optString(3).replace(Regex(" \\(CNES.*\\)"), ""))
    }.filter { !registros.apagado(it.dia) }.sortedByDescending { it.dia }.toList()
}
