package com.meuritmo.app.nativo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Lê e grava a mesma cópia em arquivo que a versão em HTML usa. */
class DadosNativos(context: Context) {
    private val pasta = File(context.filesDir, "dados")
    private val trava = Any()

    fun foto(): ByteArray? = synchronized(trava) {
        val arq = File(pasta, "foto.jpg")
        if (!arq.isFile) return null
        try { arq.readBytes() } catch (_: Exception) { null }
    }

    fun gravarFoto(bytes: ByteArray) = synchronized(trava) {
        if (!pasta.exists()) pasta.mkdirs()
        File(pasta, "foto.jpg").writeBytes(bytes)
    }

    fun apagarFoto() = synchronized(trava) {
        File(pasta, "foto.jpg").delete()
    }

    fun texto(chave: String): String? = synchronized(trava) {
        val arq = File(pasta, "$chave.json")
        if (!arq.isFile) return null
        try { arq.readText() } catch (_: Exception) { null }
    }

    fun objeto(chave: String): JSONObject {
        val texto = texto(chave) ?: return JSONObject()
        return try { JSONObject(texto) } catch (_: Exception) { JSONObject() }
    }

    private val lidos = HashMap<String, Pair<String, JSONObject>>()

    /** Para telas que só leem: reaproveita o objeto enquanto o arquivo não muda. */
    fun objetoParaLeitura(chave: String): JSONObject = synchronized(trava) {
        val arq = File(pasta, "$chave.json")
        val marca = "${arq.lastModified()} ${arq.length()}"
        lidos[chave]?.takeIf { it.first == marca }?.second ?: objeto(chave).also { lidos[chave] = marca to it }
    }

    fun gravar(chave: String, json: String) = synchronized(trava) {
        lidos.remove(chave)
        if (!pasta.exists()) pasta.mkdirs()
        val destino = File(pasta, "$chave.json")
        val temporario = File(pasta, "$chave.tmp")
        temporario.writeText(json)
        if (destino.exists()) destino.delete()
        if (!temporario.renameTo(destino)) {
            destino.writeText(json)
            temporario.delete()
        }
    }

    fun estado(): JSONObject = objeto("estado")

    fun gravarEstado(estado: JSONObject) {
        estado.put("origem", "nativo")
        estado.put("quando", System.currentTimeMillis())
        gravar("estado", estado.toString())
    }

    fun aplicarLeitura(json: String): String {
        val lido = try { JSONObject(json) } catch (_: Exception) {
            return t("Não consegui ler a Conexão Saúde.")
        }
        if (lido.has("erro")) return lido.optString("erro")
        synchronized(trava) {
            val imp = objeto("imp")
            val dias = lido.optJSONObject("dias") ?: JSONObject()
            dias.keys().forEach { chave ->
                val origem = dias.optJSONObject(chave) ?: return@forEach
                val destino = imp.optJSONObject(chave) ?: JSONObject()
                origem.keys().forEach { dia -> destino.put(dia, origem.get(dia)) }
                imp.put(chave, destino)
            }
            if (lido.has("gps")) {
                val gps = imp.optJSONObject("gps") ?: JSONObject()
                val novo = lido.optJSONObject("gps") ?: JSONObject()
                novo.keys().forEach { chave -> gps.put(chave, novo.get(chave)) }
                imp.put("gps", gps)
            }
            gravar("imp", imp.toString())

            val extra = objeto("extra")
            val atuais = extra.optJSONArray("w") ?: JSONArray()
            val mapa = linkedMapOf<String, JSONArray>()
            for (i in 0 until atuais.length()) {
                val treino = atuais.optJSONArray(i) ?: continue
                mapa[chaveTreino(treino)] = treino
            }
            val novos = lido.optJSONArray("treinos") ?: JSONArray()
            for (i in 0 until novos.length()) {
                val treino = novos.optJSONArray(i) ?: continue
                val meta = treino.optJSONObject(5) ?: continue
                if (!meta.has("at")) continue
                val chave = chaveTreino(treino)
                val velho = mapa[chave]
                if (velho == null) {
                    mapa[chave] = treino
                    continue
                }
                if (velho.optDouble(3) <= 0 && treino.optDouble(3) > 0) velho.put(3, treino.get(3))
                val metaVelha = velho.optJSONObject(5) ?: JSONObject().also { velho.put(5, it) }
                if (metaVelha.optDouble("km") <= 0 && meta.optDouble("km") > 0) metaVelha.put("km", meta.get("km"))
                if ((metaVelha.optJSONArray("hr")?.length() ?: 0) == 0 && meta.has("hr")) metaVelha.put("hr", meta.get("hr"))
                if (treino.optString(1).isNotEmpty() && velho.optString(1) == "Exercício") velho.put(1, treino.getString(1))
            }
            val juntos = JSONArray()
            mapa.values.forEach { juntos.put(it) }
            extra.put("w", juntos)
            if (lido.has("hrday")) {
                val hr = extra.optJSONObject("hrday") ?: JSONObject()
                val novo = lido.optJSONObject("hrday") ?: JSONObject()
                novo.keys().forEach { dia -> hr.put(dia, novo.get(dia)) }
                extra.put("hrday", hr)
            }
            gravar("extra", extra.toString())
            if (lido.has("outros")) gravar("hc-outros", lido.getJSONObject("outros").toString())

            val estado = estado()
            if (lido.has("agua")) {
                val agua = estado.optJSONObject("agua") ?: JSONObject().put("meta", 2000).put("d", JSONObject())
                val diasAgua = agua.optJSONObject("d") ?: JSONObject()
                val lida = lido.optJSONObject("agua") ?: JSONObject()
                lida.keys().forEach { dia ->
                    val atual = diasAgua.optInt(dia, 0)
                    val valor = lida.optInt(dia, 0)
                    diasAgua.put(dia, maxOf(atual, valor))
                }
                agua.put("d", diasAgua)
                estado.put("agua", agua)
            }
            if (!lido.optBoolean("parcial")) {
                val hc = estado.optJSONObject("hc") ?: JSONObject()
                hc.put("quando", System.currentTimeMillis())
                hc.put("regs", lido.optInt("regs"))
                hc.put("janela", lido.optInt("janela"))
                hc.put("todo", lido.optBoolean("todo"))
                hc.put("de", lido.optString("de"))
                hc.put("ate", lido.optString("ate"))
                hc.put("vfc", lido.optInt("vfc"))
                hc.put("erro", "")
                hc.put("ligado", true)
                estado.put("hc", hc)
                val altura = lido.optInt("altura")
                if (altura in 50..250) {
                    val perfil = estado.optJSONObject("perfil") ?: JSONObject()
                    if (perfil.optString("altura").toDoubleOrNull()?.let { it > 0 } != true) {
                        perfil.put("altura", altura.toString())
                        estado.put("perfil", perfil)
                    }
                }
            }
            gravarEstado(estado)
        }
        val regs = lido.optInt("regs")
        return if (lido.optBoolean("parcial")) t("Salvei %d registros até agora.", regs)
        else t("Leitura gravada: %d registros.", regs)
    }

    /** Lê, muda e grava o estado de uma vez, sem perder o que a outra versão escreveu. */
    fun mudarEstado(mudar: (JSONObject) -> Unit) = synchronized(trava) {
        val estado = estado()
        mudar(estado)
        gravarEstado(estado)
    }

    /** Soma sobre o maior entre o arquivo e o que veio da Now Bar, e devolve o total do dia e a meta. */
    fun somarAgua(dia: String, ml: Int, jaNaNowBar: Int): Pair<Int, Int> {
        var resultado = 0 to 2000
        mudarEstado { estado ->
            val agua = estado.optJSONObject("agua") ?: JSONObject().put("meta", 2000).put("d", JSONObject())
            val dias = agua.optJSONObject("d") ?: JSONObject()
            val total = (maxOf(dias.optInt(dia, 0), jaNaNowBar) + ml).coerceAtLeast(0)
            dias.put(dia, total)
            agua.put("d", dias)
            estado.put("agua", agua)
            resultado = total to agua.optInt("meta", 2000)
        }
        return resultado
    }

    fun lista(chave: String): JSONArray = texto(chave)?.let { try { JSONArray(it) } catch (_: Exception) { null } } ?: JSONArray()

    fun gravarExame(dia: String, nome: String, valor: Double, unidade: String, referencia: String, categoria: String) = synchronized(trava) {
        val atuais = lista("exames")
        val saida = JSONArray()
        for (i in 0 until atuais.length()) {
            val item = atuais.optJSONArray(i) ?: continue
            if (item.optString(0) == dia && item.optString(1) == nome) continue
            saida.put(item)
        }
        val ref = if (referencia.startsWith("Referência:")) referencia else "Referência: $referencia"
        saida.put(JSONArray().put(dia).put(nome).put(valor).put(unidade).put(ref).put(categoria))
        gravar("exames", saida.toString())
    }

    /** Conta os registros do período, como a confirmação do HTML. Prefixo vazio é tudo. */
    fun registrosDoPeriodo(prefixo: String): Int {
        var n = 0
        fun bate(dia: String) = dia.isNotEmpty() && (prefixo.isEmpty() || dia.startsWith(prefixo))
        val imp = objeto("imp")
        imp.keys().forEach { chave ->
            val grupo = imp.optJSONObject(chave) ?: return@forEach
            grupo.keys().forEach { if (bate(it)) n++ }
        }
        val extra = objeto("extra")
        extra.optJSONArray("w")?.let { treinos ->
            for (i in 0 until treinos.length()) if (bate(treinos.optJSONArray(i)?.optString(0).orEmpty())) n++
        }
        extra.optJSONObject("hrday")?.keys()?.forEach { if (bate(it)) n++ }
        val exames = lista("exames")
        for (i in 0 until exames.length()) if (bate(exames.optJSONArray(i)?.optString(0).orEmpty())) n++
        return n
    }

    fun apagarPeriodo(prefixo: String) = synchronized(trava) {
        fun fica(dia: String) = prefixo.isNotEmpty() && !dia.startsWith(prefixo)
        fun limpar(grupo: JSONObject): JSONObject {
            val saida = JSONObject()
            grupo.keys().forEach { dia -> if (fica(dia)) saida.put(dia, grupo.get(dia)) }
            return saida
        }
        val imp = objeto("imp")
        imp.keys().asSequence().toList().forEach { chave ->
            imp.optJSONObject(chave)?.let { imp.put(chave, limpar(it)) }
        }
        gravar("imp", imp.toString())
        val extra = objeto("extra")
        val treinos = extra.optJSONArray("w") ?: JSONArray()
        val mantidos = JSONArray()
        for (i in 0 until treinos.length()) {
            val treino = treinos.optJSONArray(i) ?: continue
            if (fica(treino.optString(0))) mantidos.put(treino)
        }
        extra.put("w", mantidos)
        extra.put("hrday", limpar(extra.optJSONObject("hrday") ?: JSONObject()))
        gravar("extra", extra.toString())
        val exames = lista("exames")
        val examesMantidos = JSONArray()
        for (i in 0 until exames.length()) {
            val item = exames.optJSONArray(i) ?: continue
            if (fica(item.optString(0))) examesMantidos.put(item)
        }
        gravar("exames", examesMantidos.toString())
        val estado = estado()
        val del = estado.optJSONArray("del") ?: JSONArray()
        var ja = false
        for (i in 0 until del.length()) if (del.optString(i) == prefixo) ja = true
        if (!ja) del.put(prefixo)
        estado.put("del", del)
        gravarEstado(estado)
    }

    fun tamanho(): Long = pasta.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

    /** O mesmo formato do backup da versão em HTML: uma chave por grupo de registros. */
    fun backup(): String = synchronized(trava) {
        val saida = JSONObject()
        val estado = estado()
        estado.keys().forEach { if (it != "origem" && it != "quando") saida.put(it, estado.get(it)) }
        for (chave in listOf("imp", "extra", "hc-outros")) if (texto(chave) != null) saida.put(chave, objeto(chave))
        if (texto("exames") != null) saida.put("exames", lista("exames"))
        saida.toString()
    }

    /** Devolve falso quando o arquivo não é um backup do app. */
    fun restaurar(json: String): Boolean = synchronized(trava) {
        val copia = try { JSONObject(json) } catch (_: Exception) { return false }
        val conhecidas = listOf("imp", "extra", "perfil", "goal", "widgets", "exames")
        if (conhecidas.none { copia.has(it) && !copia.isNull(it) }) return false
        val estado = estado()
        copia.keys().forEach { chave ->
            if (copia.isNull(chave) || chave == "origem" || chave == "quando") return@forEach
            if (chave == "imp" || chave == "extra" || chave == "hc-outros" || chave == "exames") gravar(chave, copia.get(chave).toString())
            else estado.put(chave, copia.get(chave))
        }
        gravarEstado(estado)
        true
    }

    companion object {
        fun chaveTreino(treino: JSONArray): String {
            val meta = treino.optJSONObject(5)
            return treino.optString(0) + " " + (meta?.optString("at") ?: "")
        }

        fun numero(mapa: JSONObject, chave: String, dia: String): String {
            val grupo = mapa.optJSONObject(chave) ?: return "–"
            if (!grupo.has(dia) || grupo.isNull(dia)) return "–"
            val valor = grupo.optDouble(dia, Double.NaN)
            if (valor.isNaN()) return grupo.optString(dia, "–")
            return if (valor % 1.0 == 0.0) valor.toInt().toString() else String.format("%.1f", valor)
        }

        fun dias(mapa: JSONObject, chave: String): List<String> {
            val grupo = mapa.optJSONObject(chave) ?: return emptyList()
            return grupo.keys().asSequence().sorted().toList()
        }
    }
}
