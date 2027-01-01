package com.meuritmo.app.nativo

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import kotlin.math.roundToInt

internal class PlanoSamsung(
    val medidas: MutableMap<String, MutableMap<String, Any>> = mutableMapOf(),
    val treinos: MutableList<TreinoSamsung> = mutableListOf(),
    val jaTreinos: Int = 0,
    val caminhadas: Int = 0,
    val diasHr: List<String> = emptyList(),
    val arquivosHr: List<String> = emptyList(),
    val jaHr: Int = 0,
    val reconhecido: Boolean = false
)

internal data class TreinoSamsung(
    val dia: String, val hora: String, val nome: String, val minutos: Int, val kcal: Int,
    val km: Double, val vivo: String, val local: String
)

private val NOMES_SAMSUNG = mapOf(
    1002 to "Corrida", 8002 to "Dança", 10001 to "Alongamento", 10002 to "Trampolim",
    10007 to "Treino funcional", 11007 to "Ciclismo ao ar livre", 13001 to "Trilha",
    15002 to "Musculação (aparelhos)", 15003 to "Bicicleta indoor", 15005 to "Esteira",
    15006 to "Elíptico", 0 to "Outro exercício"
)

private fun instanteSamsung(texto: String): Long? {
    val t = texto.trim()
    if (t.isEmpty()) return null
    if (t.matches(Regex("\\d{12,}"))) return t.toLongOrNull()
    val iso = t.replace(' ', 'T').take(19) + "Z"
    return try { Instant.parse(iso).toEpochMilli() } catch (_: Exception) { null }
}

/** Datas do Samsung: com deslocamento do arquivo, ou o dia UTC quando br é falso. */
internal fun diaSamsung(texto: String, brasil: Boolean): String {
    val t = texto.trim()
    if (t.isEmpty()) return ""
    if (t.matches(Regex("\\d{12,}"))) return Instant.ofEpochMilli(t.toLong()).toString().take(10)
    if (!brasil && t.matches(Regex("\\d{4}-\\d{2}-\\d{2}.*"))) return t.take(10)
    val ms = instanteSamsung(t) ?: return if (t.matches(Regex("\\d{4}-\\d{2}-\\d{2}.*"))) t.take(10) else ""
    return if (brasil) diaDoArquivo(ms) else Instant.ofEpochMilli(ms).toString().take(10)
}

internal fun analisarSamsung(arquivo: File, dados: DadosNativos): PlanoSamsung {
    ZipAberto(arquivo).use { zip ->
        val plano = PlanoSamsung()
        val imp = dados.objeto("imp")
        val extra = dados.objeto("extra")
        fun guardar(chave: String, dia: String, valor: Any) {
            if (!diaOk(dia)) return
            plano.medidas.getOrPut(chave) { mutableMapOf() }[dia] = valor
        }

        tabelaSamsung(zip, Regex("activity\\.day_summary\\.\\d+\\.csv$"))?.let { tab ->
            val passos = mutableMapOf<String, Double>()
            val kcal = mutableMapOf<String, Double>()
            val km = mutableMapOf<String, Double>()
            val min = mutableMapOf<String, Double>()
            val it = tab.col("day_time")
            tab.linhas.forEach { linha ->
                val dia = tab.cel(linha, it).take(10)
                if (!diaOk(dia)) return@forEach
                val s = tab.cel(linha, tab.col("step_count")).toDoubleOrNull() ?: 0.0
                val k = tab.cel(linha, tab.col("calorie")).toDoubleOrNull() ?: 0.0
                val d = tab.cel(linha, tab.col("distance")).toDoubleOrNull() ?: 0.0
                val m = tab.cel(linha, tab.col("active_time")).toDoubleOrNull() ?: 0.0
                if (s > 0) passos[dia] = maxOf(passos[dia] ?: 0.0, s.roundToInt().toDouble())
                if (k > 0) kcal[dia] = maxOf(kcal[dia] ?: 0.0, r1(k))
                if (d > 0) km[dia] = maxOf(km[dia] ?: 0.0, r2(d / 1000))
                if (m > 0) min[dia] = maxOf(min[dia] ?: 0.0, (m / 60000).roundToInt().toDouble())
            }
            if (passos.isNotEmpty()) plano.medidas["steps"] = passos.mapValues { it.value as Any }.toMutableMap()
            if (kcal.isNotEmpty()) plano.medidas["kcal"] = kcal.mapValues { it.value as Any }.toMutableMap()
            if (km.isNotEmpty()) plano.medidas["km"] = km.mapValues { it.value as Any }.toMutableMap()
            if (min.isNotEmpty()) plano.medidas["min"] = min.mapValues { it.value as Any }.toMutableMap()
        }

        tabelaSamsung(zip, Regex("shealth\\.sleep\\.\\d+\\.csv$"))?.let { tab ->
            val sono = mutableMapOf<String, Double>()
            val noites = mutableMapOf<String, JSONArray>()
            tab.linhas.forEach { linha ->
                val inicio = tab.cel(linha, tab.col("start_time"))
                val fim = tab.cel(linha, tab.col("end_time"))
                val dia = diaSamsung(fim, true)
                if (!diaOk(dia)) return@forEach
                val dur = tab.cel(linha, tab.col("sleep_duration")).toDoubleOrNull() ?: 0.0
                val ef = tab.cel(linha, tab.col("efficiency")).toDoubleOrNull() ?: 100.0
                if (dur > 0) sono[dia] = r2((sono[dia] ?: 0.0) + dur * (ef / 100) / 60)
                val a = instanteSamsung(inicio)
                val b = instanteSamsung(fim)
                if (a != null && b != null && b > a) {
                    val len = ((b - a) / 60000.0).roundToInt()
                    val atual = noites[dia]
                    if (len > 0 && (atual == null || len > atual.optInt(1))) {
                        noites[dia] = JSONArray().put(minutoDoDia(a)).put(len).put("")
                    }
                }
            }
            if (sono.isNotEmpty()) plano.medidas["sleep"] = sono.mapValues { it.value as Any }.toMutableMap()
            if (noites.isNotEmpty()) plano.medidas["night"] = noites.mapValues { it.value as Any }.toMutableMap()
        }

        tabelaSamsung(zip, Regex("health\\.weight\\.\\d+\\.csv$"))?.let { tab ->
            tab.linhas.forEach { linha ->
                val dia = diaSamsung(tab.cel(linha, tab.col("start_time")), true)
                val peso = tab.cel(linha, tab.col("weight")).toDoubleOrNull() ?: 0.0
                if (peso > 0) guardar("weight", dia, r1(peso))
            }
        }

        tabelaSamsung(zip, Regex("shealth\\.stress\\.\\d+\\.csv$"))?.let { tab ->
            val acum = mutableMapOf<String, MutableList<Double>>()
            tab.linhas.forEach { linha ->
                val bruto = tab.cel(linha, tab.col("start_time"))
                val nota = tab.cel(linha, tab.col("score")).toDoubleOrNull() ?: 0.0
                if (bruto.isBlank() || nota <= 0) return@forEach
                val dia = diaSamsung(bruto, true)
                if (diaOk(dia)) acum.getOrPut(dia) { mutableListOf() }.add(nota)
            }
            acum.forEach { (dia, notas) -> guardar("stress", dia, notas.average().roundToInt()) }
        }

        tabelaSamsung(zip, Regex("tracker\\.oxygen_saturation\\.\\d+\\.csv$"))?.let { tab ->
            val acum = mutableMapOf<String, MutableList<Double>>()
            tab.linhas.forEach { linha ->
                val dia = diaSamsung(tab.cel(linha, tab.col("start_time")), true)
                val v = tab.cel(linha, tab.col("spo2")).toDoubleOrNull() ?: 0.0
                if (diaOk(dia) && v in 70.0..100.0) acum.getOrPut(dia) { mutableListOf() }.add(v)
            }
            acum.forEach { (dia, vs) -> guardar("spo2", dia, vs.average().roundToInt()) }
        }

        tabelaSamsung(zip, Regex("tracker\\.pedometer_step_count\\.\\d+\\.csv$"))?.let { tab ->
            val caixas = mutableMapOf<String, MutableMap<String, Array<DoubleArray>>>()
            tab.linhas.forEach { linha ->
                val ms = instanteSamsung(tab.cel(linha, tab.col("start_time"))) ?: return@forEach
                val dia = diaDoArquivo(ms)
                val conta = tab.cel(linha, tab.col("count")).toDoubleOrNull() ?: 0.0
                if (!diaOk(dia) || conta <= 0) return@forEach
                val aparelho = tab.cel(linha, tab.col("deviceuuid"))
                val hora = minutoDoDia(ms) / 60
                val bloco = caixas.getOrPut(dia) { mutableMapOf() }.getOrPut(aparelho) {
                    arrayOf(DoubleArray(24), DoubleArray(24), DoubleArray(24), doubleArrayOf(0.0))
                }
                bloco[0][hora] += conta
                bloco[3][0] += conta
                bloco[2][hora] += tab.cel(linha, tab.col("calorie")).toDoubleOrNull() ?: 0.0
                if (conta >= 60) bloco[1][hora] += 1
            }
            caixas.forEach { (dia, porAparelho) ->
                val melhor = porAparelho.values.maxBy { it[3][0] }
                guardar("hora", dia, JSONObject()
                    .put("s", JSONArray(melhor[0].map { it }))
                    .put("m", JSONArray(melhor[1].map { minOf(it, 60.0) }))
                    .put("c", JSONArray(melhor[2].map { it.roundToInt() })))
            }
        }

        tabelaSamsung(zip, Regex("health\\.floors_climbed\\.\\d+\\.csv$"))?.let { tab ->
            val andares = mutableMapOf<String, Double>()
            tab.linhas.forEach { linha ->
                val dia = diaSamsung(tab.cel(linha, tab.col("start_time")), true)
                val v = tab.cel(linha, tab.col("floor")).toDoubleOrNull() ?: 0.0
                if (diaOk(dia) && v > 0) andares[dia] = (andares[dia] ?: 0.0) + v
            }
            andares.forEach { (dia, v) -> guardar("andar", dia, v.roundToInt()) }
        }

        tabelaSamsung(zip, Regex("calories_burned\\.details\\.\\d+\\.csv$"))?.let { tab ->
            tab.linhas.forEach { linha ->
                val dia = diaSamsung(tab.cel(linha, tab.col("day_time")), false)
                val v = tab.cel(linha, tab.col("rest_calorie")).toDoubleOrNull() ?: 0.0
                if (diaOk(dia) && v > 500) {
                    val atual = plano.medidas["basal"]?.get(dia) as? Number
                    if (atual == null || v > atual.toDouble()) guardar("basal", dia, v.roundToInt())
                }
            }
        }

        val chaves = mutableSetOf<String>()
        val atuais = extra.optJSONArray("w") ?: JSONArray()
        for (i in 0 until atuais.length()) {
            val treino = atuais.optJSONArray(i) ?: continue
            chaves.add(DadosNativos.chaveTreino(treino))
        }
        var ja = 0
        var caminhadas = 0
        val treinos = mutableListOf<TreinoSamsung>()
        tabelaSamsung(zip, Regex("shealth\\.exercise\\.\\d+\\.csv$"))?.let { tab ->
            tab.linhas.forEach { linha ->
                val ms = instanteSamsung(tab.cel(linha, tab.col("start_time"))) ?: return@forEach
                val dia = diaDoArquivo(ms)
                if (!diaOk(dia)) return@forEach
                val tipo = tab.cel(linha, tab.col("exercise_type")).toIntOrNull() ?: -1
                if (tipo == 1001) { caminhadas++; return@forEach }
                val hora = "%02d:%02d".format(minutoDoDia(ms) / 60, minutoDoDia(ms) % 60)
                val chave = "$dia $hora"
                if (!chaves.add(chave)) { ja++; return@forEach }
                val nome = NOMES_SAMSUNG[tipo] ?: "Exercício $tipo"
                val titulo = tab.cel(linha, tab.col("title")).replace(Regex("[<>\"&]"), "").trim().take(60)
                treinos.add(TreinoSamsung(
                    dia, hora, if (titulo.isEmpty()) nome else "$nome · $titulo",
                    ((tab.cel(linha, tab.col("duration")).toDoubleOrNull() ?: 0.0) / 60000).roundToInt(),
                    (tab.cel(linha, tab.col("calorie")).toDoubleOrNull() ?: 0.0).roundToInt(),
                    r2((tab.cel(linha, tab.col("distance")).toDoubleOrNull() ?: 0.0) / 1000),
                    tab.cel(linha, tab.col("live_data")),
                    tab.cel(linha, tab.col("location_data"))
                ))
            }
        }

        val diasHr = linkedSetOf<String>()
        val arquivos = linkedSetOf<String>()
        var jaHr = 0
        val hrday = extra.optJSONObject("hrday") ?: JSONObject()
        tabelaSamsung(zip, Regex("tracker\\.heart_rate\\.\\d+\\.csv$"))?.let { tab ->
            tab.linhas.forEach { linha ->
                if (tab.cel(linha, tab.col("heart_rate")).isBlank()) return@forEach
                val dia = diaSamsung(tab.cel(linha, tab.col("start_time")), true)
                if (!diaOk(dia)) return@forEach
                val curva = tab.cel(linha, tab.col("binning_data"))
                if (curva.isBlank()) return@forEach
                if (hrday.has(dia)) { jaHr++; return@forEach }
                diasHr.add(dia)
                arquivos.add(curva)
            }
        }

        fasesDoSono(zip, plano)

        val reconhecido = plano.medidas.isNotEmpty() || treinos.isNotEmpty() || ja > 0 || diasHr.isNotEmpty() || jaHr > 0
        return PlanoSamsung(plano.medidas, treinos, ja, caminhadas, diasHr.toList(), arquivos.toList(), jaHr, reconhecido).also {
            // medidas already filled on plano
        }
    }
}

private fun fasesDoSono(zip: ZipAberto, plano: PlanoSamsung) {
    val sessoes = mutableMapOf<String, Triple<Long, Long, String>>()
    tabelaSamsung(zip, Regex("shealth\\.sleep\\.\\d+\\.csv$"))?.linhas?.forEach { linha ->
        // rebuilt below from table helper
    }
    val sono = tabelaSamsung(zip, Regex("shealth\\.sleep\\.\\d+\\.csv$")) ?: return
    sono.linhas.forEach { linha ->
        val a = instanteSamsung(sono.cel(linha, sono.col("start_time"))) ?: return@forEach
        val b = instanteSamsung(sono.cel(linha, sono.col("end_time"))) ?: return@forEach
        if (b <= a) return@forEach
        val dia = diaDoArquivo(b)
        val atual = sessoes[dia]
        if (atual == null || b - a > atual.second - atual.first) sessoes[dia] = Triple(a, b, sono.cel(linha, sono.col("datauuid")))
    }
    val estagios = mutableMapOf<String, MutableList<Triple<Long, Long, String>>>()
    tabelaSamsung(zip, Regex("health\\.sleep_stage\\.\\d+\\.csv$"))?.let { tab ->
        tab.linhas.forEach { linha ->
            val codigo = when (tab.cel(linha, tab.col("stage"))) {
                "40001" -> "a"; "40002" -> "l"; "40003" -> "d"; "40004" -> "r"; else -> return@forEach
            }
            val a = instanteSamsung(tab.cel(linha, tab.col("start_time"))) ?: return@forEach
            val b = instanteSamsung(tab.cel(linha, tab.col("end_time"))) ?: return@forEach
            estagios.getOrPut(tab.cel(linha, tab.col("sleep_id"))) { mutableListOf() }.add(Triple(a, b, codigo))
        }
    }
    val oxigenio = mutableListOf<JSONObject>()
    zip.nomes.filter { Regex("oxygen_saturation/.*binning\\.json$").containsMatchIn(it) }.forEach { nome ->
        try {
            val arr = JSONArray(zip.texto(nome))
            for (i in 0 until arr.length()) {
                val q = arr.optJSONObject(i) ?: continue
                val spo = q.optDouble("spo2")
                if (spo in 70.0..100.0) oxigenio.add(q)
            }
        } catch (_: Exception) {}
    }
    val noites = plano.medidas["night"] ?: mutableMapOf()
    sessoes.forEach { (dia, sessao) ->
        val noite = noites[dia] as? JSONArray ?: return@forEach
        val fases = estagios[sessao.third].orEmpty().sortedBy { it.first }
        if (fases.isNotEmpty() && noite.optString(2).isEmpty()) {
            val montada = noiteDe(sessao.first, sessao.second, fases)
            if (montada != null) noites[dia] = montada
        }
        val amostras = oxigenio.filter { it.optLong("start_time") >= sessao.first - 60000 && it.optLong("start_time") < sessao.second }
        if (amostras.size >= 5) {
            val faixas = Array(48) { mutableListOf<Double>() }
            amostras.forEach { q ->
                val i = (((q.optLong("start_time") - sessao.first).toDouble() / (sessao.second - sessao.first)) * 48).toInt().coerceIn(0, 47)
                faixas[i].add(q.optDouble("spo2"))
            }
            plano.medidas.getOrPut("sn") { mutableMapOf() }[dia] = JSONObject()
                .put("o", JSONArray(faixas.map { if (it.isEmpty()) 0 else it.average().roundToInt() }))
                .put("om", amostras.map { it.optDouble("spo2") }.average().roundToInt())
                .put("low", amostras.filter { it.optDouble("spo2") < 90 }.sumOf { ((it.optLong("end_time") - it.optLong("start_time") + 1000) / 1000.0).roundToInt() })
        }
    }
    if (noites.isNotEmpty()) plano.medidas["night"] = noites
}

internal fun gravarSamsung(arquivo: File, dados: DadosNativos, plano: PlanoSamsung): String {
    val medidas = plano.medidas.mapValues { it.value.toMap() }.toMutableMap()
    val treinos = mutableListOf<JSONArray>()
    ZipAberto(arquivo).use { zip ->
        plano.treinos.forEach { treino ->
            val meta = JSONObject().put("at", treino.hora).put("km", treino.km)
            zip.porNome(treino.vivo)?.let { nome ->
                val batidas = jsonLista(zip.texto(nome)).mapNotNull { it.optDouble("heart_rate").takeIf { v -> v > 0 } }
                if (batidas.isNotEmpty()) {
                    val passo = kotlin.math.ceil(batidas.size / 60.0).toInt().coerceAtLeast(1)
                    meta.put("hr", JSONArray(batidas.filterIndexed { i, _ -> i % passo == 0 }))
                }
            }
            zip.porNome(treino.local)?.let { nome ->
                val pontos = jsonLista(zip.texto(nome)).filter { it.has("latitude") }
                if (pontos.size > 1) meta.put("rota", pontos.size)
            }
            treinos.add(JSONArray().put(treino.dia).put(treino.nome.substringBefore(" · ")).put(treino.minutos).put(treino.kcal).put("Galaxy Fit 3").put(meta))
        }
        val porDia = mutableMapOf<String, MutableMap<Int, Double>>()
        val querer = plano.diasHr.toSet()
        plano.arquivosHr.forEach { arquivoHr ->
            val nome = zip.porNome(arquivoHr) ?: return@forEach
            jsonLista(zip.texto(nome)).forEach { q ->
                val batida = q.optDouble("heart_rate", 0.0)
                val inicio = q.optLong("start_time")
                if (batida <= 0 || inicio <= 0) return@forEach
                val dia = diaDoArquivo(inicio)
                if (dia !in querer) return@forEach
                porDia.getOrPut(dia) { mutableMapOf() }[minutoDoDia(inicio)] = batida
            }
        }
        val noites = (medidas["night"] ?: emptyMap()).mapNotNull { (d, v) -> (v as? JSONArray)?.let { d to it } }.toMap()
        val perfil = dados.estado().optJSONObject("perfil") ?: JSONObject()
        val coracao = montarCoracao(porDia.mapValues { it.value.map { p -> p.key to p.value } }, noites, treinos, perfil, "Samsung Health")
        fun juntar(chave: String, mapa: Map<String, Double>) {
            if (mapa.isEmpty()) return
            val destino = (medidas[chave] ?: emptyMap()).toMutableMap()
            mapa.forEach { (d, v) -> if (d !in destino) destino[d] = v }
            medidas[chave] = destino
        }
        juntar("fc", coracao.fc)
        juntar("hr", coracao.hr)
        juntar("load", coracao.load)
        if (coracao.leit.isNotEmpty()) medidas["leit"] = coracao.leit.mapValues { it.value as Any }
        if (coracao.p5.isNotEmpty()) medidas["p5"] = coracao.p5.mapValues { it.value as Any }
        gravarImportacao(
            dados, medidas, treinos, coracao.hrday,
            soSeMaior = setOf("steps", "kcal", "km", "min"),
            tolerancia = mapOf("kcal" to 0.95, "km" to 0.1),
            soSeFaltar = true
        )
        return "Importado: ${plano.treinos.size} treinos novos e ${coracao.hrday.size} dias de batimentos."
    }
}

private fun jsonLista(texto: String): List<JSONObject> = try {
    val arr = JSONArray(texto)
    (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
} catch (_: Exception) { emptyList() }
