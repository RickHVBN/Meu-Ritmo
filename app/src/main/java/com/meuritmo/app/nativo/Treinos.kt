package com.meuritmo.app.nativo

import org.json.JSONArray
import org.json.JSONObject

private val musculacao = Regex("muscula|força|outro \\(código|^exercício$", RegexOption.IGNORE_CASE)

private fun minutoDeInicio(w: JSONArray): Int {
    val at = w.optJSONObject(5)?.optString("at").orEmpty()
    return (at.take(2).toIntOrNull() ?: 0) * 60 + (at.drop(3).take(2).toIntOrNull() ?: 0)
}

/** Junta os registros de musculação próximos num treino de academia. */
private fun junta(grupo: List<JSONArray>): JSONArray {
    val a = grupo.sortedBy(::minutoDeInicio)
    val batimentos = JSONArray()
    a.forEach { w -> w.optJSONObject(5)?.optJSONArray("hr")?.let { hr -> for (i in 0 until hr.length()) batimentos.put(hr.get(i)) } }
    val partes = JSONArray()
    a.forEach { partes.put(it) }
    val meta = JSONObject().put("at", a.first().optJSONObject(5)?.optString("at").orEmpty()).put("km", 0).put("hr", batimentos).put("parts", partes)
    return JSONArray().put(a.first().optString(0)).put("Academia").put(a.sumOf { it.optDouble(2, 0.0) })
        .put(a.sumOf { it.optDouble(3, 0.0) }).put(a.first().optString(4)).put(meta)
}

/**
 * A mesma montagem da versão em HTML: caminhadas importadas ficam fora, a não ser que o ajuste
 * "Mostrar caminhadas" esteja ligado, musculações com até 20 minutos de intervalo viram "Academia",
 * e os nomes dados pelo usuário valem.
 */
internal fun montarTreinos(gravados: List<JSONArray>, cfg: JSONObject, base: JSONArray?): List<JSONArray> {
    val automatico = cfg.optBoolean("auto", true)
    val caminhadas = cfg.optBoolean("walks", false)
    val nomes = cfg.optJSONObject("nomes") ?: JSONObject()
    val parte = cfg.optJSONObject("parte") ?: JSONObject()
    val grupos = cfg.optJSONObject("grupos") ?: JSONObject()
    val daBase = base?.let { b -> (0 until b.length()).map { b.optString(it) }.toSet() }.orEmpty()
    fun chave(w: JSONArray) = DadosNativos.chaveTreino(w)
    val visiveis = gravados.filter { caminhadas || !(it.optString(1) == "Caminhada" && chave(it) !in daBase) }
    val saida = mutableListOf<JSONArray>()
    visiveis.groupBy { it.optString(0) }.forEach { (dia, lista) ->
        val juntar = mutableListOf<List<JSONArray>>()
        val escolhidos = grupos.optJSONArray(dia)
        if (escolhidos != null) {
            for (i in 0 until escolhidos.length()) {
                val chaves = escolhidos.optJSONArray(i) ?: continue
                val conjunto = (0 until chaves.length()).map { chaves.optString(it) }.toSet()
                juntar.add(lista.filter { chave(it) in conjunto })
            }
        } else if (automatico) {
            var atual = mutableListOf<JSONArray>()
            var fim = 0.0
            lista.filter { musculacao.containsMatchIn(it.optString(1)) }.sortedBy(::minutoDeInicio).forEach { w ->
                if (atual.isNotEmpty() && minutoDeInicio(w) - fim > 20) {
                    juntar.add(atual)
                    atual = mutableListOf()
                }
                atual.add(w)
                fim = maxOf(fim, minutoDeInicio(w) + w.optDouble(2, 0.0))
            }
            juntar.add(atual)
        }
        val usados = mutableSetOf<JSONArray>()
        juntar.filter { it.size > 1 }.forEach { g ->
            saida.add(junta(g))
            usados.addAll(g)
        }
        lista.filter { it !in usados }.forEach { w ->
            val novo = parte.optString(chave(w)).ifEmpty { nomes.optString(w.optString(1)) }
            saida.add(if (novo.isEmpty()) w else JSONArray().put(w.opt(0)).put(novo).put(w.opt(2)).put(w.opt(3)).put(w.opt(4)).put(w.opt(5)))
        }
    }
    return saida
}
