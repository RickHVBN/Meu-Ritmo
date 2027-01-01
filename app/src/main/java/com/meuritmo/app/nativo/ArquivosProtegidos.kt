package com.meuritmo.app.nativo

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.roundToInt

internal class SenhaErrada : Exception("senha")

private fun pbkdf2(senha: String, sal: ByteArray, voltas: Int, algoritmo: String, bits: Int): ByteArray {
    val chave = SecretKeyFactory.getInstance(algoritmo)
    return chave.generateSecret(PBEKeySpec(senha.toCharArray(), sal, voltas, bits)).encoded
}

/** Lê o zip com senha do Zepp Life / Mi Band, no mesmo formato da versão em HTML. */
internal fun lerZepp(arquivo: File, senha: String, dados: DadosNativos): String {
    val bytes = arquivo.readBytes()
    val tabelas = zipComSenha(bytes, senha)
    val atividade = tabelas["ACTIVITY"] ?: throw Exception("vazio")
    val medidas = mutableMapOf<String, MutableMap<String, Any>>()
    fun por(chave: String, dia: String, valor: Double) {
        if (valor > 0 && diaOk(dia)) medidas.getOrPut(chave) { mutableMapOf() }[dia] = r2(valor)
    }
    atividade.forEach { linha ->
        val dia = linha["date"].orEmpty().take(10)
        por("steps", dia, linha["steps"]?.toDoubleOrNull() ?: 0.0)
        por("km", dia, (linha["distance"]?.toDoubleOrNull() ?: 0.0) / 1000)
        por("kcal", dia, linha["calories"]?.toDoubleOrNull() ?: 0.0)
    }
    val fases = mapOf("WAKE" to "a", "LIGHT" to "l", "DEEP" to "d", "REM" to "r")
    val minutos = mutableMapOf<Long, String>()
    tabelas["SLEEP_MINUTE"].orEmpty().forEach { linha ->
        val ms = instanteLocal(linha["date"].orEmpty(), linha["time"].orEmpty()) - 86400000
        fases[linha["stage"]]?.let { minutos[ms] = it }
    }
    val noites = mutableMapOf<String, JSONArray>()
    tabelas["SLEEP"].orEmpty().forEach { linha ->
        val a = instanteUtc(linha["start"].orEmpty()) ?: return@forEach
        val b = instanteUtc(linha["stop"].orEmpty()) ?: return@forEach
        if (b <= a) return@forEach
        val trechos = mutableListOf<Triple<Long, Long, String>>()
        var t = a
        while (t < b) {
            minutos[t]?.let { trechos.add(Triple(t, t + 60000, it)) }
            t += 60000
        }
        val noite = noiteDe(a, b, trechos) ?: return@forEach
        val dia = diaDoArquivo(b)
        val atual = noites[dia]
        if (atual == null || noite.optInt(1) > atual.optInt(1)) noites[dia] = noite
        if (noite.optInt(1) >= 240) {
            val acordado = Regex("a(\\d+)").findAll(noite.optString(2)).sumOf { it.groupValues[1].toInt() }
            por("sleep", dia, (noite.optInt(1) - acordado) / 60.0)
        }
    }
    if (noites.isNotEmpty()) medidas["night"] = noites.mapValues { it.value as Any }.toMutableMap()
    tabelas["BODY"].orEmpty().forEach { linha ->
        val ms = instanteUtc(linha["time"].orEmpty()) ?: return@forEach
        por("weight", diaDoArquivo(ms), linha["weight"]?.toDoubleOrNull() ?: 0.0)
    }
    val nomes = mapOf(
        "1" to "Corrida", "6" to "Caminhada", "8" to "Esteira", "9" to "Ciclismo ao ar livre",
        "10" to "Ciclismo indoor", "16" to "Treino livre", "24" to "Treino funcional na areia",
        "49" to "Treino funcional na areia", "52" to "Treino de braço com halteres", "53" to "Alongamento",
        "76" to "Dança (Just Dance Now)", "167" to "Corda naval"
    )
    val treinos = mutableListOf<JSONArray>()
    tabelas["SPORT"].orEmpty().forEach { linha ->
        val ms = instanteUtc(linha["startTime"].orEmpty()) ?: return@forEach
        val dia = diaDoArquivo(ms)
        val hora = "%02d:%02d".format(minutoDoDia(ms) / 60, minutoDoDia(ms) % 60)
        val tipo = linha["type"].orEmpty()
        treinos.add(JSONArray().put(dia).put(nomes[tipo] ?: "Treino $tipo")
            .put(((linha["sportTime(s)"]?.toDoubleOrNull() ?: 0.0) / 60).roundToInt())
            .put((linha["calories(kcal)"]?.toDoubleOrNull() ?: 0.0).roundToInt())
            .put("Mi Band 7")
            .put(JSONObject().put("at", hora).put("km", r2((linha["distance(m)"]?.toDoubleOrNull() ?: 0.0) / 1000))))
    }
    val amostras = mutableMapOf<String, MutableList<Pair<Int, Double>>>()
    tabelas["HEARTRATE_AUTO"].orEmpty().forEach { linha ->
        val utc = instanteUtc(linha["date"].orEmpty() + " " + linha["time"].orEmpty()) ?: return@forEach
        val v = linha["heartRate"]?.toDoubleOrNull() ?: return@forEach
        if (v <= 0) return@forEach
        val dia = java.time.Instant.ofEpochMilli(utc).toString().take(10)
        val minuto = java.time.Instant.ofEpochMilli(utc).atOffset(java.time.ZoneOffset.UTC).let { it.hour * 60 + it.minute }
        amostras.getOrPut(dia) { mutableListOf() }.add(minuto to v)
    }
    val perfil = dados.estado().optJSONObject("perfil") ?: JSONObject()
    val coracao = montarCoracao(amostras, noites, treinos, perfil, "Xiaomi")
    coracao.fc.forEach { (d, v) -> medidas.getOrPut("fc") { mutableMapOf() }[d] = v }
    coracao.hr.forEach { (d, v) -> medidas.getOrPut("hr") { mutableMapOf() }[d] = v }
    coracao.load.forEach { (d, v) -> medidas.getOrPut("load") { mutableMapOf() }[d] = v }
    if (coracao.leit.isNotEmpty()) medidas["leit"] = coracao.leit.mapValues { it.value as Any }.toMutableMap()
    if (coracao.p5.isNotEmpty()) medidas["p5"] = coracao.p5.mapValues { it.value as Any }.toMutableMap()
    gravarImportacao(dados, medidas.mapValues { it.value }, treinos, coracao.hrday)
    return "Importado: ${medidas["steps"]?.size ?: 0} dias de passos, ${noites.size} noites, ${treinos.size} treinos."
}

private fun instanteUtc(texto: String): Long? {
    val t = texto.trim().replace(' ', 'T').take(19)
    if (t.length < 19) return null
    return try { java.time.Instant.parse(t + "Z").toEpochMilli() } catch (_: Exception) { null }
}

private fun instanteLocal(dia: String, hora: String): Long {
    val t = dia.take(10) + "T" + hora.take(8).padEnd(8, '0')
    return try { java.time.Instant.parse(t + "Z").toEpochMilli() + 3 * 3600_000 } catch (_: Exception) { 0L }
}

private fun zipComSenha(bytes: ByteArray, senha: String): Map<String, List<Map<String, String>>> {
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    var i = bytes.size - 22
    while (i >= 0 && buf.getInt(i) != 0x06054b50) i--
    if (i < 0) throw Exception("zip")
    var p = buf.getInt(i + 16)
    val total = buf.getShort(i + 10).toInt() and 0xffff
    val saida = mutableMapOf<String, List<Map<String, String>>>()
    repeat(total) {
        var metodo = buf.getShort(p + 10).toInt() and 0xffff
        val comprimido = buf.getInt(p + 20)
        val nomeLen = buf.getShort(p + 28).toInt() and 0xffff
        val extraLen = buf.getShort(p + 30).toInt() and 0xffff
        val comentario = buf.getShort(p + 32).toInt() and 0xffff
        val offset = buf.getInt(p + 42)
        val nome = String(bytes, p + 46, nomeLen)
        val chave = Regex("^(ACTIVITY|SLEEP|SLEEP_MINUTE|HEARTRATE_AUTO|BODY|SPORT)/").find(nome)?.groupValues?.get(1)
        if (chave != null && nome.endsWith(".csv")) {
            val localNome = buf.getShort(offset + 26).toInt() and 0xffff
            val localExtra = buf.getShort(offset + 28).toInt() and 0xffff
            var inicio = offset + 30 + localNome + localExtra
            var dados = bytes.copyOfRange(inicio, inicio + comprimido)
            if (metodo == 99) {
                var e = p + 46 + nomeLen
                while (e + 4 <= bytes.size && (buf.getShort(e).toInt() and 0xffff) != 0x9901) {
                    e += 4 + (buf.getShort(e + 2).toInt() and 0xffff)
                }
                if (e + 11 > bytes.size || bytes[e + 8].toInt() != 3) throw Exception("AES")
                metodo = buf.getShort(e + 9).toInt() and 0xffff
                val derivada = pbkdf2(senha, dados.copyOfRange(0, 16), 1000, "PBKDF2WithHmacSHA1", 528)
                if (derivada[64] != dados[16] || derivada[65] != dados[17]) throw SenhaErrada()
                dados = aesCtr(derivada.copyOfRange(0, 32), dados.copyOfRange(18, dados.size - 10))
            }
            val claro = if (metodo == 8) inflar(dados) else dados
            saida[chave] = csvMapa(String(claro).removePrefix("\uFEFF"))
        }
        p += 46 + nomeLen + extraLen + comentario
    }
    return saida
}

private fun csvMapa(texto: String): List<Map<String, String>> {
    val linhas = texto.split(Regex("\\r?\\n")).filter { it.isNotBlank() }
    if (linhas.isEmpty()) return emptyList()
    val cabeca = csv(linhas[0])
    return linhas.drop(1).map { linha ->
        val cols = csv(linha)
        cabeca.mapIndexed { i, nome -> nome to cols.getOrElse(i) { "" } }.toMap()
    }
}

/** AES-CTR do zip com senha: o contador começa em 1 e cresce pelo byte menos significativo. */
private fun aesCtr(chave: ByteArray, dados: ByteArray): ByteArray {
    val cifra = Cipher.getInstance("AES/ECB/NoPadding")
    cifra.init(Cipher.ENCRYPT_MODE, SecretKeySpec(chave, "AES"))
    val saida = ByteArray(dados.size)
    val contador = ByteArray(16)
    var o = 0
    while (o < dados.size) {
        var i = 0
        while (i < 16) {
            contador[i] = (contador[i] + 1).toByte()
            if (contador[i] != 0.toByte()) break
            i++
        }
        val bloco = cifra.doFinal(contador)
        val n = minOf(16, dados.size - o)
        for (k in 0 until n) saida[o + k] = (dados[o + k].toInt() xor bloco[k].toInt()).toByte()
        o += 16
    }
    return saida
}

private fun inflar(dados: ByteArray): ByteArray {
    val inflater = Inflater(true)
    inflater.setInput(dados)
    val saida = java.io.ByteArrayOutputStream()
    val bloco = ByteArray(8192)
    while (!inflater.finished()) {
        val n = inflater.inflate(bloco)
        if (n == 0 && inflater.needsInput()) break
        saida.write(bloco, 0, n)
    }
    inflater.end()
    return saida.toByteArray()
}

internal fun lerOpenVitals(arquivo: File, senha: String, dados: DadosNativos): String {
    val bytes = arquivo.readBytes()
    if (bytes.size < 8 || String(bytes, 0, 4) != "OVBK") throw Exception("vazio")
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val cabecaLen = buf.getShort(5).toInt() and 0xffff
    val fimCabeca = 7 + cabecaLen
    val cabeca = bytes.copyOfRange(0, fimCabeca)
    val json = JSONObject(String(bytes, 7, cabecaLen))
    val chave = pbkdf2(senha, android.util.Base64.decode(json.getString("salt"), android.util.Base64.DEFAULT), json.getInt("rounds"), "PBKDF2WithHmacSHA256", 256)
    val aad = MessageDigest.getInstance("SHA-256").digest(cabeca)
    val nonce = android.util.Base64.decode(json.getString("nonce"), android.util.Base64.DEFAULT)
    val medidas = mutableMapOf<String, MutableMap<String, Any>>()
    val somas = mutableMapOf<String, MutableMap<String, Double>>()
    val noitesBrutas = mutableListOf<JSONObject>()
    val amostras = mutableMapOf<Int, Double>()
    val treinos = mutableListOf<JSONArray>()
    val dist = mutableListOf<JSONObject>()
    val kcalR = mutableListOf<JSONObject>()
    val totR = mutableListOf<JSONObject>()
    var o = fimCabeca
    var indice = 0
    while (o + 5 <= bytes.size) {
        val tipo = bytes[o].toInt() and 0xff
        val tamanho = buf.getInt(o + 1)
        val iv = nonce.copyOf(12)
        ByteBuffer.wrap(iv).order(ByteOrder.BIG_ENDIAN).putInt(7, indice)
        iv[11] = tipo.toByte()
        val claro = try {
            val cifra = Cipher.getInstance("AES/GCM/NoPadding")
            cifra.init(Cipher.DECRYPT_MODE, SecretKeySpec(chave, "AES"), GCMParameterSpec(128, iv))
            cifra.updateAAD(aad)
            cifra.doFinal(bytes, o + 5, tamanho)
        } catch (_: Exception) { throw SenhaErrada() }
        o += 5 + tamanho
        indice++
        if (tipo != 2) continue
        val texto = GZIPInputStream(ByteArrayInputStream(claro)).bufferedReader().readText()
        val itens = JSONObject(texto).optJSONArray("items") ?: continue
        for (i in 0 until itens.length()) {
            val item = itens.optJSONObject(i) ?: continue
            lerItemOpenVitals(item, medidas, somas, noitesBrutas, amostras, treinos, dist, kcalR, totR)
        }
    }
    somas.forEach { (chaveMedida, dias) ->
        dias.forEach { (dia, valor) -> if (valor > 0 && diaOk(dia)) medidas.getOrPut(chaveMedida) { mutableMapOf() }[dia] = r2(valor) }
    }
    val noites = mutableMapOf<String, JSONArray>()
    noitesBrutas.forEach { sessao ->
        val a = sessao.optLong("s")
        val b = sessao.optLong("e")
        val fases = sessao.optJSONArray("stages") ?: JSONArray()
        val trechos = (0 until fases.length()).mapNotNull { i ->
            val f = fases.optJSONObject(i) ?: return@mapNotNull null
            val letra = when (f.optInt("stage")) { 1 -> "a"; 4 -> "l"; 5 -> "d"; 6 -> "r"; else -> "x" }
            Triple(f.optLong("s"), f.optLong("e"), letra)
        }
        val noite = noiteDe(a, b, trechos) ?: return@forEach
        val dia = diaDoArquivo(b)
        val atual = noites[dia]
        if (atual == null || noite.optInt(1) > atual.optInt(1)) noites[dia] = noite
        if (noite.optInt(1) >= 240) {
            val acordado = trechos.filter { it.third == "a" }.sumOf { ((it.second - it.first) / 60000.0) }
            if (diaOk(dia)) medidas.getOrPut("sleep") { mutableMapOf() }[dia] = r2((noite.optInt(1) - acordado) / 60.0)
        }
    }
    if (noites.isNotEmpty()) medidas["night"] = noites.mapValues { it.value as Any }.toMutableMap()
    treinos.forEach { treino ->
        val meta = treino.optJSONObject(5) ?: return@forEach
        val a = meta.optLong("s")
        val b = meta.optLong("e")
        if (b > a) {
            if (meta.optDouble("km") <= 0) {
                val metros = sobrepor(dist, a, b, "meters")
                if (metros > 0) meta.put("km", r2(metros / 1000))
            }
            if (treino.optDouble(3) <= 0) {
                val kcal = sobrepor(kcalR, a, b, "kcal").takeIf { it > 0 } ?: sobrepor(totR, a, b, "kcal")
                if (kcal > 0) treino.put(3, kcal.roundToInt())
            }
            val batidas = amostras.filter { (m, _) -> m * 60000L in a..b }.values.filter { it > 0 }
            if (batidas.isNotEmpty()) {
                val passo = kotlin.math.ceil(batidas.size / 60.0).toInt().coerceAtLeast(1)
                meta.put("hr", JSONArray(batidas.filterIndexed { i, _ -> i % passo == 0 }))
            }
        }
        meta.remove("s"); meta.remove("e")
    }
    val porDia = amostras.entries.groupBy { diaDoArquivo(it.key * 60000L) }
        .mapValues { (_, lista) -> lista.map { minutoDoDia(it.key * 60000L) to it.value } }
    val perfil = dados.estado().optJSONObject("perfil") ?: JSONObject()
    val coracao = montarCoracao(porDia, noites, treinos, perfil, "OpenVitals")
    coracao.fc.forEach { (d, v) -> medidas.getOrPut("fc") { mutableMapOf() }[d] = v }
    coracao.hr.forEach { (d, v) -> medidas.getOrPut("hr") { mutableMapOf() }[d] = v }
    coracao.load.forEach { (d, v) -> medidas.getOrPut("load") { mutableMapOf() }[d] = v }
    gravarImportacao(dados, medidas.mapValues { it.value }, treinos, coracao.hrday)
    return "Importado: ${medidas["steps"]?.size ?: 0} dias de passos, ${noites.size} noites, ${treinos.size} treinos."
}

private fun sobrepor(lista: List<JSONObject>, a: Long, b: Long, campo: String): Double = lista.sumOf { p ->
    val s = p.optLong("s")
    val e = p.optLong("e").takeIf { it > 0 } ?: s
    if (e <= a || s >= b) 0.0
    else {
        val dur = maxOf(1L, e - s)
        p.optDouble(campo) * ((minOf(e, b) - maxOf(s, a)).toDouble() / dur)
    }
}

private fun lerItemOpenVitals(
    item: JSONObject,
    medidas: MutableMap<String, MutableMap<String, Any>>,
    somas: MutableMap<String, MutableMap<String, Double>>,
    noites: MutableList<JSONObject>,
    amostras: MutableMap<Int, Double>,
    treinos: MutableList<JSONArray>,
    dist: MutableList<JSONObject>,
    kcalR: MutableList<JSONObject>,
    totR: MutableList<JSONObject>
) {
    val tipo = item.optString("t")
    val bruto = try { JSONObject(String(android.util.Base64.decode(item.optString("p"), android.util.Base64.DEFAULT))) } catch (_: Exception) { return }
    if (tipo == "MedicalRecord") {
        val recurso = bruto.optJSONObject("resource") ?: return
        if (recurso.optString("resourceType") == "Immunization" && recurso.optString("status") == "completed") {
            val quando = recurso.optString("occurrenceDateTime").take(10)
            val nome = recurso.optJSONObject("vaccineCode")?.optString("text").orEmpty().ifEmpty { "Vacina" }.replace(Regex("[<>\"]"), "")
            if (quando.isNotEmpty()) {
                val dose = recurso.optJSONArray("protocolApplied")?.optJSONObject(0)?.optString("doseNumberString").orEmpty()
                medidas.getOrPut("vac") { mutableMapOf() }["$quando|$nome"] = JSONArray().put(nome).put(dose)
                    .put(recurso.optString("lotNumber")).put(recurso.optJSONArray("performer")?.optJSONObject(0)?.optJSONObject("actor")?.optString("display").orEmpty())
            }
        }
        return
    }
    val inicio = bruto.optLong("s").takeIf { it > 0 } ?: bruto.optLong("i")
    if (inicio <= 0 && tipo != "HeartRateRecord") return
    val dia = if (inicio > 0) diaDoArquivo(inicio) else ""
    when (tipo) {
        "StepsRecord" -> somar(somas, "steps", dia, bruto.optDouble("count"))
        "DistanceRecord" -> { dist.add(bruto); somar(somas, "km", dia, bruto.optDouble("meters") / 1000) }
        "ActiveCaloriesBurnedRecord" -> { kcalR.add(bruto); somar(somas, "kcal", dia, bruto.optDouble("kcal")) }
        "TotalCaloriesBurnedRecord" -> { totR.add(bruto); somar(somas, "gasto", dia, bruto.optDouble("kcal")) }
        "HeartRateRecord" -> {
            val lista = bruto.optJSONArray("samples") ?: return
            for (i in 0 until lista.length()) {
                val q = lista.optJSONObject(i) ?: continue
                amostras[(q.optLong("t") / 60000).toInt()] = q.optDouble("v")
            }
        }
        "WeightRecord" -> if (diaOk(dia)) medidas.getOrPut("weight") { mutableMapOf() }[dia] = r2(bruto.optDouble("kg"))
        "SleepSessionRecord" -> noites.add(bruto)
        "ExerciseSessionRecord" -> {
            val nomes = mapOf(8 to "Ciclismo", 9 to "Bicicleta indoor", 37 to "Trilha", 56 to "Corrida", 57 to "Esteira", 70 to "Musculação", 74 to "Natação", 79 to "Caminhada", 83 to "Yoga", 0 to "Exercício")
            val notas = bruto.optString("notes")
            val km = Regex("([\\d,]+) km").find(notas)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
            val kcal = Regex("(\\d+) kcal").find(notas)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val hora = "%02d:%02d".format(minutoDoDia(inicio) / 60, minutoDoDia(inicio) % 60)
            val fim = bruto.optLong("e")
            treinos.add(JSONArray().put(dia).put(bruto.optString("title").ifEmpty { nomes[bruto.optInt("exerciseType")] ?: "Exercício" })
                .put(((fim - inicio) / 60000.0).roundToInt()).put(kcal).put("OpenVitals")
                .put(JSONObject().put("at", hora).put("km", km).put("s", inicio).put("e", fim)))
        }
    }
}

private fun somar(somas: MutableMap<String, MutableMap<String, Double>>, chave: String, dia: String, valor: Double) {
    if (dia.isEmpty() || valor <= 0) return
    val mapa = somas.getOrPut(chave) { mutableMapOf() }
    mapa[dia] = (mapa[dia] ?: 0.0) + valor
}
