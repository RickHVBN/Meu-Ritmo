package com.meuritmo.app.nativo

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.util.zip.ZipFile
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** O mesmo fuso fixo que a versão em HTML usa ao ler os arquivos exportados. */
internal val FUSO_DO_ARQUIVO: ZoneOffset = ZoneOffset.ofHours(-3)

internal fun diaDoArquivo(ms: Long): String = Instant.ofEpochMilli(ms).atOffset(FUSO_DO_ARQUIVO).toLocalDate().toString()

internal fun minutoDoDia(ms: Long): Int {
    val hora = Instant.ofEpochMilli(ms).atOffset(FUSO_DO_ARQUIVO)
    return hora.hour * 60 + hora.minute
}

internal fun hojeDoArquivo(): String = diaDoArquivo(System.currentTimeMillis())

internal fun diaOk(dia: String) = dia.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && dia >= "2018-01-01" && dia <= hojeDoArquivo()

internal fun r1(v: Double) = (v * 10).roundToInt() / 10.0
internal fun r2(v: Double) = (v * 100).roundToInt() / 100.0

internal class ZipAberto(arquivo: File) : AutoCloseable {
    private val zip = ZipFile(arquivo)
    val nomes: List<String> = zip.entries().asSequence().filter { !it.isDirectory }.map { it.name }.toList()

    fun texto(nome: String): String = zip.getInputStream(zip.getEntry(nome)).bufferedReader().use { it.readText() }

    fun ultimo(regex: Regex): String? = nomes.filter { regex.containsMatchIn(it) }.maxOrNull()

    fun porNome(nome: String): String? {
        val curto = nome.substringAfterLast('/')
        return nomes.firstOrNull { it.substringAfterLast('/') == curto }
    }

    override fun close() = zip.close()
}

internal fun csv(linha: String): List<String> {
    val saida = mutableListOf<String>()
    val atual = StringBuilder()
    var aspas = false
    for (c in linha) {
        when {
            c == '"' -> aspas = !aspas
            c == ',' && !aspas -> { saida.add(atual.toString()); atual.clear() }
            else -> atual.append(c)
        }
    }
    saida.add(atual.toString())
    return saida
}

internal class Tabela(val cabeca: List<String>, val linhas: List<List<String>>) {
    fun col(nome: String): Int {
        val i = cabeca.indexOf(nome)
        if (i >= 0) return i
        return cabeca.indexOfFirst { it.endsWith(".$nome") }
    }
    fun cel(linha: List<String>, i: Int) = if (i >= 0 && i < linha.size) linha[i] else ""
}

internal fun tabelaSamsung(zip: ZipAberto, regex: Regex): Tabela? {
    val nome = zip.ultimo(regex) ?: return null
    val linhas = zip.texto(nome).removePrefix("\uFEFF").split(Regex("\\r?\\n"))
    if (linhas.size < 2) return null
    return Tabela(csv(linhas[1]), linhas.drop(2).filter { it.isNotBlank() }.map(::csv))
}

/** Junta o que o arquivo trouxe com o que já está no aparelho, sem apagar o que a pessoa já tinha. */
internal fun gravarImportacao(
    dados: DadosNativos,
    medidas: Map<String, Map<String, Any>>,
    treinos: List<JSONArray>,
    hrday: Map<String, JSONArray>,
    soSeMaior: Set<String> = emptySet(),
    tolerancia: Map<String, Double> = emptyMap(),
    soSeFaltar: Boolean = false
) {
    val imp = dados.objeto("imp")
    medidas.forEach { (chave, mapa) ->
        val destino = imp.optJSONObject(chave) ?: JSONObject()
        mapa.forEach { (dia, valor) ->
            if (!destino.has(dia) || destino.isNull(dia)) {
                destino.put(dia, valor)
            } else if (chave in soSeMaior) {
                val velho = destino.optDouble(dia, 0.0)
                val novo = (valor as? Number)?.toDouble() ?: return@forEach
                if (novo > velho + (tolerancia[chave] ?: 0.0)) destino.put(dia, valor)
            } else if (!soSeFaltar) {
                destino.put(dia, valor)
            }
        }
        imp.put(chave, destino)
    }
    dados.gravar("imp", imp.toString())

    val extra = dados.objeto("extra")
    val atuais = extra.optJSONArray("w") ?: JSONArray()
    val mapa = linkedMapOf<String, JSONArray>()
    for (i in 0 until atuais.length()) {
        val treino = atuais.optJSONArray(i) ?: continue
        mapa[DadosNativos.chaveTreino(treino)] = treino
    }
    treinos.forEach { treino ->
        val chave = DadosNativos.chaveTreino(treino)
        if (chave !in mapa) mapa[chave] = treino
    }
    val juntos = JSONArray()
    mapa.values.forEach { juntos.put(it) }
    extra.put("w", juntos)
    if (hrday.isNotEmpty()) {
        val curvas = extra.optJSONObject("hrday") ?: JSONObject()
        hrday.forEach { (dia, curva) -> if (!curvas.has(dia)) curvas.put(dia, curva) }
        extra.put("hrday", curvas)
    }
    dados.gravar("extra", extra.toString())
}

internal fun noiteDe(inicio: Long, fim: Long, fases: List<Triple<Long, Long, String>>): JSONArray? {
    val duracao = ((fim - inicio) / 60000.0).roundToInt()
    if (duracao <= 0 || duracao > 960) return null
    val texto = StringBuilder()
    var pos = inicio
    fases.sortedBy { it.first }.forEach { (s, e, c) ->
        if (e <= pos) return@forEach
        val a = max(s, pos)
        if (a > pos) texto.append('x').append(((a - pos) / 60000.0).roundToInt())
        texto.append(c).append(((e - a) / 60000.0).roundToInt())
        pos = e
    }
    return JSONArray().put(minutoDoDia(inicio)).put(duracao).put(texto.toString())
}

internal class CoracaoMontado(
    val fc: MutableMap<String, Double> = mutableMapOf(),
    val hr: MutableMap<String, Double> = mutableMapOf(),
    val load: MutableMap<String, Double> = mutableMapOf(),
    val hrday: MutableMap<String, JSONArray> = mutableMapOf(),
    val leit: MutableMap<String, JSONArray> = mutableMapOf(),
    val p5: MutableMap<String, JSONArray> = mutableMapOf()
)

/** Mesma montagem de coração, sono e carga que a importação em HTML faz. */
internal fun montarCoracao(
    porDia: Map<String, List<Pair<Int, Double>>>,
    noites: Map<String, JSONArray>,
    treinos: List<JSONArray>,
    perfil: JSONObject,
    fonte: String
): CoracaoMontado {
    val saida = CoracaoMontado()
    val feminino = perfil.optString("sexo").startsWith("f", ignoreCase = true)
    porDia.toSortedMap().forEach { (dia, lista) ->
        if (lista.isEmpty() || !diaOk(dia)) return@forEach
        val noite = noites[dia]
        val inicioNoite = noite?.optInt(0)
        val duracaoNoite = noite?.optInt(1) ?: 0
        fun dormindo(minuto: Int) = inicioNoite != null && ((minuto - inicioNoite + 1440) % 1440) < duracaoNoite
        val sono = lista.filter { dormindo(it.first) }.map { it.second }
        val acordado = lista.filter { !dormindo(it.first) }
        val ordenada = lista.sortedBy { it.first }
        val leituras = JSONArray().put(fonte)
        ordenada.forEach { (m, v) -> leituras.put(JSONArray().put(m).put(v)) }
        saida.leit[dia] = leituras
        if (sono.size >= 60) {
            val ordenados = sono.sorted()
            saida.p5[dia] = JSONArray().put(ordenados[(ordenados.size * 0.05).toInt()]).put(0)
            saida.hr[dia] = sono.average().roundToInt().toDouble()
        }
        val carga = trimp(dia, lista, treinos, perfil, feminino, lista.map { it.second })
        if (carga != null) saida.load[dia] = if (carga == 0) 0.01 else carga.toDouble()
        if (acordado.size < 10) return@forEach
        val valores = acordado.map { it.second }
        saida.fc[dia] = valores.average().roundToInt().toDouble()
        val faixas = Array(96) { mutableListOf<Double>() }
        acordado.forEach { (m, v) -> faixas[(m / 15).coerceIn(0, 95)].add(v) }
        val curva = faixas.joinToString(",") { if (it.isEmpty()) "" else it.average().roundToInt().toString() }
        saida.hrday[dia] = JSONArray().put(valores.min()).put(valores.max()).put(curva)
    }
    val recentes = saida.leit.keys.sorted()
    recentes.dropLast(14).forEach { saida.leit.remove(it) }
    return saida
}

private fun trimp(
    dia: String, lista: List<Pair<Int, Double>>, treinos: List<JSONArray>,
    perfil: JSONObject, feminino: Boolean, valores: List<Double>
): Int? {
    val idade = dia.take(4).toInt() - (perfil.optString("nasc").take(4).toIntOrNull() ?: 2000)
    val estimada = if (feminino) 206 - 0.88 * idade else 208 - 0.7 * idade
    val ordenados = valores.sorted()
    val topo = ordenados.asReversed().firstOrNull { it < 210 } ?: 0.0
    val repouso = perfil.optString("fcrep").toDoubleOrNull()
        ?: ordenados.getOrNull(ordenados.size / 20)
        ?: return null
    val maxima = perfil.optString("fcmax").toDoubleOrNull()
        ?: if (topo >= 0.9 * estimada) topo else estimada.roundToInt().toDouble()
    val janelas = treinos.filter { it.optString(0) == dia }.mapNotNull { treino ->
        val at = treino.optJSONObject(5)?.optString("at").orEmpty()
        if (at.length < 5) null else {
            val inicio = at.take(2).toInt() * 60 + at.substring(3, 5).toInt()
            inicio to inicio + treino.optInt(2)
        }
    }
    if (lista.size < 60 && janelas.isEmpty()) return null
    var soma = 0.0
    var n = 0
    lista.forEach { (minuto, valor) ->
        val reserva = min(1.0, max(0.0, (valor - repouso) / (maxima - repouso).coerceAtLeast(1.0)))
        val conta = if (janelas.isNotEmpty()) janelas.any { minuto >= it.first && minuto < it.second } else reserva >= 0.4
        if (conta) {
            soma += reserva * (if (feminino) 0.86 else 0.64) * exp((if (feminino) 1.67 else 1.92) * reserva)
            n++
        }
    }
    if (janelas.isNotEmpty() && n == 0) return null
    return soma.roundToInt()
}
