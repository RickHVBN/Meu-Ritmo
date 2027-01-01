package com.meuritmo.app.nativo

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

/** Novidades e os textos de política, lidos da mesma lista que a versão em HTML mostra. */
internal data class NovidadesDoApp(val versao: String, val mudancas: List<String>)

internal fun novidadesDoHtml(html: String): NovidadesDoApp {
    val marca = html.indexOf("const u={\"versao\"")
    if (marca < 0) return NovidadesDoApp("", emptyList())
    val inicio = html.indexOf('{', marca)
    val fim = html.indexOf("};const tela", inicio)
    if (inicio < 0 || fim < 0) return NovidadesDoApp("", emptyList())
    return try {
        val o = JSONObject(html.substring(inicio, fim + 1))
        val lista = o.optJSONArray("mudancas") ?: JSONArray()
        NovidadesDoApp(o.optString("versao"), (0 until lista.length()).map { lista.optString(it) }.filter { it.isNotBlank() })
    } catch (_: Exception) {
        NovidadesDoApp("", emptyList())
    }
}

internal fun politicasDoHtml(html: String): Map<String, String> {
    val marca = html.indexOf("id=\"politicas-docs\">")
    if (marca < 0) return emptyMap()
    val inicio = html.indexOf('{', marca)
    val fim = html.indexOf("</script>", inicio)
    if (inicio < 0 || fim < 0) return emptyMap()
    return try {
        val o = JSONObject(html.substring(inicio, fim))
        listOf("priv", "termos", "gpl").associateWith { o.optString(it) }
    } catch (_: Exception) {
        emptyMap()
    }
}

private fun htmlDoApp(contexto: android.content.Context) = try {
    contexto.assets.open("www/index.html").bufferedReader().use { it.readText() }
} catch (_: Exception) {
    ""
}

@Composable
internal fun Sobre(sistema: Sistema, abrirPoliticas: () -> Unit) {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    val novidades = remember { novidadesDoHtml(htmlDoApp(contexto)) }
    val versao = sistema.version().ifEmpty { novidades.versao }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cores.recipiente).padding(horizontal = 20.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                Forma(FormaM3.Cookie12, cores.primario, Modifier.size(112.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(16, 28, 40, 40, 28, 16).forEach {
                        Box(Modifier.size(6.dp, it.dp).background(cores.sobrePrimario, RoundedCornerShape(999.dp)))
                    }
                }
            }
            Texto("Meu Ritmo", Letra(28f, 36f, 800, 110f, 100f))
            Box(
                Modifier.clip(RoundedCornerShape(999.dp)).background(cores.cartao).padding(horizontal = 24.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) { Texto(t("Versão %s", versao), Letra.botao) }
        }
    }
    Secao(t("Novidades desta versão"))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val itens = novidades.mudancas
        if (itens.isEmpty()) Texto(t("As novidades desta versão não foram encontradas."), Letra.apoio, cores.suave, Modifier.padding(horizontal = 8.dp))
        else itens.forEachIndexed { i, texto ->
            Box(
                Modifier.fillMaxWidth().clip(cantoDeGrupo(i, itens.size, 16.dp, 4.dp)).background(cores.cartao)
                    .padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 56.dp),
                contentAlignment = Alignment.CenterStart
            ) { Texto(texto, Letra.apoio) }
        }
    }
    Texto(
        t("As alterações ficam salvas neste aparelho."),
        Letra.apoio, cores.suave,
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp),
        TextAlign.Center
    )
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cores.cartao)
            .clickable(onClick = abrirPoliticas).padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 72.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Texto(t("Política e licença"), Letra.botao.copy(peso = 700))
            Texto(t("Privacidade, termos de uso e GPL 3"), Letra.nota, cores.suave)
        }
        Simbolo(Simbolos.CHEVRON_RIGHT, cores.suave, 20.dp)
    }
}

@Composable
internal fun PoliticaELicenca() {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    val docs = remember { politicasDoHtml(htmlDoApp(contexto)) }
    var aba by rememberSaveable { mutableStateOf("priv") }
    val abas = listOf("priv" to t("Privacidade"), "termos" to t("Termos"), "gpl" to t("GPL 3"))
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        abas.forEachIndexed { i, (id, nome) ->
            val marcada = aba == id
            val forma = when {
                marcada -> RoundedCornerShape(24.dp)
                i == 0 -> RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp, topEnd = 8.dp, bottomEnd = 8.dp)
                i == abas.lastIndex -> RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 24.dp, bottomEnd = 24.dp)
                else -> RoundedCornerShape(8.dp)
            }
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(forma)
                    .background(if (marcada) cores.primario else cores.recipiente)
                    .clickable { aba = id },
                contentAlignment = Alignment.Center
            ) { Texto(nome, Letra.botao.copy(peso = 700), if (marcada) cores.sobrePrimario else cores.sobreRecipiente) }
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cores.cartao).padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        val html = docs[aba].orEmpty()
        if (html.isBlank()) Texto(t("Este texto não foi encontrado."), Letra.apoio, cores.suave, Modifier.padding(vertical = 12.dp))
        else DocumentoHtml(html)
    }
}

@Composable
private fun DocumentoHtml(html: String) {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    val blocos = remember(html) { blocosDoHtml(html) }
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        blocos.forEach { bloco ->
            when (bloco.tipo) {
                "h2" -> Texto(bloco.texto, Letra(16f, 24f, 700), modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                "li" -> Row(Modifier.padding(start = 4.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Texto("•", Letra.apoio, cores.suave)
                    TextoComLinks(bloco, Modifier.weight(1f)) {
                        contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)))
                    }
                }
                else -> TextoComLinks(bloco, Modifier.padding(vertical = 6.dp)) {
                    contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)))
                }
            }
        }
    }
}

@Composable
private fun TextoComLinks(bloco: BlocoHtml, modifier: Modifier, abrir: (String) -> Unit) {
    val cores = LocalCores.current
    if (bloco.links.isEmpty()) {
        Texto(bloco.texto, if (bloco.forte) Letra.apoio.copy(peso = 700) else Letra.apoio, modifier = modifier)
        return
    }
    val anotado = buildAnnotatedString {
        append(bloco.texto)
        bloco.links.forEach { (faixa, url) ->
            addStyle(SpanStyle(color = cores.primario, textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Medium), faixa.first, faixa.last + 1)
            addStringAnnotation("url", url, faixa.first, faixa.last + 1)
        }
    }
    ClickableText(anotado, modifier, style = Letra.apoio.estilo().copy(color = cores.texto)) { pos ->
        anotado.getStringAnnotations("url", pos, pos).firstOrNull()?.let { abrir(it.item) }
    }
}

private data class BlocoHtml(val tipo: String, val texto: String, val forte: Boolean = false, val links: List<Pair<IntRange, String>> = emptyList())

private fun blocosDoHtml(html: String): List<BlocoHtml> {
    val saida = mutableListOf<BlocoHtml>()
    val re = Regex("""<(h2|p|li)>(.*?)</\1>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    re.findAll(html).forEach { m ->
        val tipo = m.groupValues[1].lowercase()
        val bruto = m.groupValues[2]
        val forte = bruto.contains("<b>", ignoreCase = true)
        val links = mutableListOf<Pair<IntRange, String>>()
        val semTags = StringBuilder()
        var i = 0
        val linkRe = Regex("""<a href="([^"]+)">(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        linkRe.findAll(bruto).forEach { a ->
            semTags.append(textoLimpo(bruto.substring(i, a.range.first)))
            val rotulo = textoLimpo(a.groupValues[2])
            val inicio = semTags.length
            semTags.append(rotulo)
            if (rotulo.isNotEmpty()) links.add((inicio until inicio + rotulo.length) to a.groupValues[1])
            i = a.range.last + 1
        }
        semTags.append(textoLimpo(bruto.substring(i)))
        val texto = semTags.toString().trim()
        if (texto.isNotEmpty()) saida.add(BlocoHtml(tipo, texto, forte, links))
    }
    return saida
}

private fun textoLimpo(html: String) = html
    .replace(Regex("<[^>]+>"), "")
    .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("&quot;", "\"")
    .replace("&#39;", "'")
