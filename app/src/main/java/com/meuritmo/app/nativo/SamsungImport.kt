package com.meuritmo.app.nativo

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import kotlin.math.roundToInt

internal data class ExemploImportacao(val dia: String, val antes: Double, val depois: Double)

internal data class ItemImportacao(
    val id: String,
    val nome: String,
    val noArquivo: Int,
    val jaEstavam: Int,
    val novos: Int,
    val maior: Int,
    val exemplos: List<ExemploImportacao>,
    val unidade: String,
    val decimais: Int,
    val nota: String = ""
)

internal class PlanoSamsung(
    val medidas: MutableMap<String, MutableMap<String, Any>> = mutableMapOf(),
    val treinos: MutableList<TreinoSamsung> = mutableListOf(),
    val jaTreinos: Int = 0,
    val caminhadas: Int = 0,
    val diasHr: List<String> = emptyList(),
    val arquivosHr: List<String> = emptyList(),
    val jaHr: Int = 0,
    val reconhecido: Boolean = false,
    val itens: List<ItemImportacao> = emptyList(),
    val invalidosEstresse: Int = 0,
    val invalidosBatimentos: Int = 0,
    val soltos: Int = 0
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

        var invalidosEstresse = 0
        tabelaSamsung(zip, Regex("shealth\\.stress\\.\\d+\\.csv$"))?.let { tab ->
            val acum = mutableMapOf<String, MutableList<Double>>()
            tab.linhas.forEach { linha ->
                val bruto = tab.cel(linha, tab.col("start_time"))
                val nota = tab.cel(linha, tab.col("score")).toDoubleOrNull() ?: 0.0
                if (bruto.isBlank() || nota <= 0) return@forEach
                val dia = diaSamsung(bruto, true)
                if (!diaOk(dia)) { invalidosEstresse++; return@forEach }
                acum.getOrPut(dia) { mutableListOf() }.add(nota)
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
        val jaDias = linkedSetOf<String>()
        val semCurva = mutableMapOf<String, Int>()
        var invalidosBatimentos = 0
        val hrday = extra.optJSONObject("hrday") ?: JSONObject()
        tabelaSamsung(zip, Regex("tracker\\.heart_rate\\.\\d+\\.csv$"))?.let { tab ->
            tab.linhas.forEach { linha ->
                if (tab.cel(linha, tab.col("heart_rate")).isBlank()) return@forEach
                val dia = diaSamsung(tab.cel(linha, tab.col("start_time")), true)
                if (dia.isEmpty()) return@forEach
                if (!diaOk(dia)) { invalidosBatimentos++; return@forEach }
                val curva = tab.cel(linha, tab.col("binning_data"))
                if (curva.isBlank()) {
                    if (!hrday.has(dia)) semCurva[dia] = (semCurva[dia] ?: 0) + 1
                    return@forEach
                }
                if (hrday.has(dia)) { jaDias.add(dia); return@forEach }
                diasHr.add(dia)
                arquivos.add(curva)
            }
        }
        diasHr.forEach { semCurva.remove(it) }
        val soltos = semCurva.values.sum()
        val jaHr = jaDias.size

        fasesDoSono(zip, plano)
        val itens = classificarImportacao(dados, plano)

        val reconhecido = plano.medidas.isNotEmpty() || treinos.isNotEmpty() || ja > 0 || diasHr.isNotEmpty() || jaHr > 0
        return PlanoSamsung(
            plano.medidas, treinos, ja, caminhadas, diasHr.toList(), arquivos.toList(), jaHr, reconhecido,
            itens, invalidosEstresse, invalidosBatimentos, soltos
        )
    }
}

private fun classificarImportacao(dados: DadosNativos, plano: PlanoSamsung): List<ItemImportacao> {
    val imp = dados.objeto("imp")
    fun numero(chave: String, dia: String): Double? {
        val bloco = imp.optJSONObject(chave) ?: return null
        if (!bloco.has(dia) || bloco.isNull(dia)) return null
        return bloco.optDouble(dia).takeIf { !it.isNaN() }
    }
    fun objetoExiste(chave: String, dia: String): Boolean {
        val bloco = imp.optJSONObject(chave) ?: return false
        return bloco.has(dia) && !bloco.isNull(dia)
    }
    fun numerico(id: String, nome: String, unidade: String, decimais: Int, acumulado: Boolean, tolerancia: Double): ItemImportacao? {
        val mapa = plano.medidas[id] ?: return null
        var noArquivo = 0
        var ja = 0
        var novos = 0
        var maior = 0
        val exemplos = mutableListOf<ExemploImportacao>()
        mapa.forEach { (dia, bruto) ->
            if (!diaOk(dia)) return@forEach
            val valor = (bruto as? Number)?.toDouble() ?: return@forEach
            if (!(valor > 0)) return@forEach
            noArquivo++
            val velho = numero(id, dia)
            when {
                velho == null -> novos++
                acumulado && valor > velho + tolerancia -> {
                    maior++
                    exemplos.add(ExemploImportacao(dia, velho, valor))
                }
                else -> ja++
            }
        }
        if (noArquivo == 0) return null
        return ItemImportacao(id, nome, noArquivo, ja, novos, maior, exemplos.sortedByDescending { it.depois - it.antes }.take(3), unidade, decimais)
    }
    fun objeto(id: String, nome: String, nota: String = ""): ItemImportacao? {
        val mapa = plano.medidas[id] ?: return null
        var noArquivo = 0
        var ja = 0
        var novos = 0
        mapa.keys.forEach { dia ->
            if (!diaOk(dia)) return@forEach
            noArquivo++
            if (objetoExiste(id, dia)) ja++ else novos++
        }
        if (noArquivo == 0) return null
        return ItemImportacao(id, nome, noArquivo, ja, novos, 0, emptyList(), "", 0, nota)
    }
    val itens = mutableListOf<ItemImportacao>()
    numerico("steps", "Passos", "passos", 0, true, 0.0)?.let(itens::add)
    numerico("kcal", "Calorias ativas", "kcal", 1, true, 0.95)?.let(itens::add)
    numerico("km", "Distância", "km", 1, true, 0.1)?.let(itens::add)
    numerico("min", "Minutos ativos", "min", 0, true, 0.0)?.let(itens::add)
    numerico("sleep", "Sono", "h", 1, false, 0.0)?.let(itens::add)
    objeto("night", "Noites", "horário e duração")?.let(itens::add)
    numerico("weight", "Peso", "kg", 1, false, 0.0)?.let(itens::add)
    numerico("stress", "Estresse", "", 0, false, 0.0)?.let(itens::add)
    numerico("spo2", "Oxigênio no sangue", "%", 0, false, 0.0)?.let(itens::add)
    objeto("hora", "Passos por hora", "o app ainda não guardava essa divisão")?.let(itens::add)
    objeto("andar", "Andares")?.let(itens::add)
    objeto("basal", "Calorias em repouso")?.let(itens::add)

    var fasesNovas = 0
    var fasesJa = 0
    plano.medidas["night"]?.forEach { (dia, bruto) ->
        val fases = (bruto as? JSONArray)?.optString(2).orEmpty()
        if (fases.isEmpty()) return@forEach
        val antiga = imp.optJSONObject("night")?.optJSONArray(dia)?.optString(2).orEmpty()
        if (antiga.isNotEmpty()) fasesJa++ else fasesNovas++
    }
    if (fasesNovas + fasesJa > 0) {
        itens.add(ItemImportacao("fases", "Estágios do sono", fasesNovas + fasesJa, fasesJa, fasesNovas, 0, emptyList(), "", 0))
    }
    var oxigenioNovo = 0
    var oxigenioJa = 0
    plano.medidas["sn"]?.forEach { (dia, bruto) ->
        if ((bruto as? JSONObject)?.has("o") != true) return@forEach
        val antigo = imp.optJSONObject("sn")?.optJSONObject(dia)
        if (antigo?.has("o") == true) oxigenioJa++ else oxigenioNovo++
    }
    if (oxigenioNovo + oxigenioJa > 0) {
        itens.add(ItemImportacao("sn", "Oxigênio durante o sono", oxigenioNovo + oxigenioJa, oxigenioJa, oxigenioNovo, 0, emptyList(), "", 0))
    }
    return itens
}

internal fun textoDoRegistro(plano: PlanoSamsung, nomeArquivo: String, curvas: Int, derivados: Int): String {
    val linhas = mutableListOf<String>()
    linhas.add("Meu Ritmo — registro da importação do Samsung Health")
    linhas.add("Arquivo: $nomeArquivo")
    linhas.add("Quando: " + java.time.LocalDateTime.now().toString().replace('T', ' ').take(16))
    linhas.add("")
    linhas.add("Um dia que já existia não foi substituído nem empilhado.")
    linhas.add("Passos, calorias, distância e minutos só subiram quando o total do arquivo era maior.")
    linhas.add("Caminhadas automáticas não entraram como treino.")
    linhas.add("")
    plano.itens.forEach { item ->
        linhas.add(item.nome)
        linhas.add("  No arquivo: ${item.noArquivo}")
        linhas.add("  Já estavam: ${item.jaEstavam}")
        linhas.add("  Novos: ${item.novos}")
        if (item.maior > 0) linhas.add("  Total maior: ${item.maior}")
        item.exemplos.forEach { exemplo ->
            linhas.add("  ${dataCompleta(exemplo.dia)}: ${num(exemplo.antes, item.decimais)} → ${num(exemplo.depois, item.decimais)} ${item.unidade}".trimEnd())
        }
        linhas.add("")
    }
    linhas.add("Treinos")
    linhas.add("  Novos: ${plano.treinos.size}")
    linhas.add("  Já estavam: ${plano.jaTreinos}")
    linhas.add("  Caminhadas automáticas deixadas de fora: ${plano.caminhadas}")
    plano.treinos.forEach { treino ->
        linhas.add("  ${dataCompleta(treino.dia)} ${treino.hora} · ${treino.nome} · ${treino.minutos} min · ${treino.kcal} kcal")
    }
    linhas.add("")
    linhas.add("Batimentos")
    linhas.add("  Dias novos com curva: ${plano.diasHr.size}")
    linhas.add("  Dias que já estavam: ${plano.jaHr}")
    linhas.add("  Curvas gravadas: $curvas")
    linhas.add("  Médias, coração no sono e carga calculados para dias novos: $derivados")
    if (plano.diasHr.isNotEmpty()) linhas.add("  Dias: " + plano.diasHr.joinToString(", ") { dataCompleta(it) })
    linhas.add("")
    if (plano.invalidosEstresse > 0 || plano.invalidosBatimentos > 0) {
        linhas.add("Datas impossíveis ignoradas: estresse ${plano.invalidosEstresse}, batimentos ${plano.invalidosBatimentos}.")
    }
    return linhas.joinToString("\n")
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
                if (pontos.size > 1) {
                    meta.put("rota", pontos.size)
                    val passo = kotlin.math.ceil(pontos.size / 120.0).toInt().coerceAtLeast(1)
                    val amostra = pontos.filterIndexed { i, _ -> i % passo == 0 }
                    val cos = kotlin.math.cos(amostra.first().optDouble("latitude") * Math.PI / 180.0)
                    val xs = amostra.map { it.optDouble("longitude") * cos }
                    val ys = amostra.map { -it.optDouble("latitude") }
                    val minX = xs.min(); val minY = ys.min()
                    val escala = maxOf((xs.max() - minX) / 300.0, (ys.max() - minY) / 200.0, 0.000001)
                    meta.put("rt", JSONArray(xs.mapIndexed { i, x -> "${Math.round((x - minX) / escala)},${Math.round((ys[i] - minY) / escala)}" }))
                    val gps = medidas.getOrPut("gps") { mutableMapOf() }.toMutableMap()
                    gps["${treino.dia} ${treino.hora}"] = JSONArray(amostra.map { JSONArray().put(it.optDouble("latitude")).put(it.optDouble("longitude")) })
                    medidas["gps"] = gps
                }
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
        val sn = (medidas["sn"] ?: emptyMap()).toMutableMap()
        noites.forEach { (diaNoite, noite) ->
            val lista = porDia[diaNoite] ?: return@forEach
            val inicioNoite = noite.optInt(0)
            val duracaoNoite = noite.optInt(1)
            if (duracaoNoite <= 0) return@forEach
            val faixas = Array(48) { mutableListOf<Double>() }
            lista.forEach { (minuto, batida) ->
                val decorrido = (minuto - inicioNoite + 1440) % 1440
                if (decorrido < duracaoNoite) faixas[(decorrido.toDouble() / duracaoNoite * 48).toInt().coerceIn(0, 47)].add(batida)
            }
            if (faixas.count { it.isNotEmpty() } < 5) return@forEach
            val atual = (sn[diaNoite] as? JSONObject) ?: JSONObject()
            if (!atual.has("h")) {
                atual.put("h", JSONArray(faixas.map { if (it.isEmpty()) 0 else it.average().roundToInt() }))
                val todos = faixas.flatMap { it }
                atual.put("hm", todos.average().roundToInt())
                sn[diaNoite] = atual
            }
        }
        if (sn.isNotEmpty()) medidas["sn"] = sn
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
