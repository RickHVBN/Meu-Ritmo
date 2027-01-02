package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.text.Normalizer

private fun limpo(texto: String) = Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

@Composable
internal fun ListaDeExames(registros: Registros, dados: DadosNativos, ir: (String) -> Unit, aoSalvar: () -> Unit) {
    val cores = LocalCores.current
    val lista = marcadores(registros)
    val ruins = lista.filter { it.situacao == "baixo" || it.situacao == "alto" }
    val doses = vacinas(registros)
    var busca by remember { mutableStateOf("") }
    Cartao(cor = if (ruins.isNotEmpty()) cores.tingido(cores.erro, 0.16f) else cores.recipiente) {
        Texto(ruins.size.toString(), Letra.numero(44f))
        Texto(t("fora da referência"), Letra.cartao)
        Texto(t("de %d marcadores", lista.size), Letra.apoio)
        Texto(
            if (lista.isEmpty()) t("Nenhum exame registrado.") else if (ruins.isNotEmpty()) t("Vale conversar com um médico sobre eles. Isto não é diagnóstico.") else t("Isto não é diagnóstico."),
            Letra.apoio, modifier = Modifier.padding(top = 8.dp)
        )
    }
    BasicTextField(
        value = busca,
        onValueChange = { busca = it },
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        textStyle = TextStyle(color = cores.texto),
        decorationBox = { inner ->
            if (busca.isEmpty()) Texto(t("Buscar exame ou vacina"), Letra.apoio, cores.suave)
            inner()
        }
    )
    val q = limpo(busca.trim())
    if (q.length >= 2) {
        val achados = lista.filter { limpo(it.nome).contains(q) }.map { it.nome to it.categoria } +
            doses.filter { limpo(it.nome).contains(q) }.map { it.nome to "Vacinas" }
        if (achados.isEmpty()) Texto(t("Nada encontrado."), Letra.apoio, cores.suave)
        achados.take(20).forEach { (nome, cat) ->
            Cartao(abrir = { ir(if (cat == "Vacinas") "vacinas" else "exame/$cat") }) {
                Texto(nome, Letra.cartao)
                Texto(t(cat), Letra.apoio, cores.suave)
            }
        }
    } else {
        val categorias = nomesDeCategoria.mapNotNull { cat ->
            val itens = lista.filter { it.categoria == cat }
            val temEcg = cat == "Coração" && registros.ecgs().isNotEmpty()
            if (itens.isEmpty() && !temEcg) null else cat to itens
        }
        val atencao = categorias.filter { (_, itens) -> itens.any { it.situacao == "baixo" || it.situacao == "alto" } }
        val outros = categorias.filter { it !in atencao }
        if (atencao.isNotEmpty()) Secao(t("Precisam de atenção"))
        atencao.forEach { (cat, itens) -> LinhaCategoria(cat, itens, ir) }
        Secao(t("Outros registros"))
        outros.forEach { (cat, itens) -> LinhaCategoria(cat, itens, ir) }
        Cartao(abrir = { ir("vacinas") }) {
            Texto(t("Vacinas"), Letra.cartao)
            Texto(if (doses.isEmpty()) t("Nenhuma dose registrada") else t("%d doses registradas", doses.size), Letra.apoio, cores.suave)
            doses.maxByOrNull { it.dia }?.let { Texto(t("Última em %s", dataCompleta(it.dia)), Letra.nota, cores.suave) }
        }
    }
    AdicionarResultado(dados, registros, aoSalvar)
}

@Composable
private fun LinhaCategoria(cat: String, itens: List<Marcador>, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val fora = itens.count { it.situacao == "baixo" || it.situacao == "alto" }
    Cartao(abrir = { ir("exame/$cat") }) {
        Texto(t(cat), Letra.cartao)
        Texto(
            if (fora > 0) t("%d fora da referência", fora) else if (itens.any { it.situacao == "ok" }) t("Tudo na referência") else t("Ver resultados"),
            Letra.botao, if (fora > 0) cores.erro else cores.suave
        )
        val ultimo = itens.maxOfOrNull { it.dia }
        Texto(
            listOfNotNull(
                if (itens.isEmpty()) null else t("%d marcadores", itens.size),
                ultimo?.let { dataCompleta(it) }
            ).joinToString(" · "),
            Letra.nota, cores.suave
        )
    }
}

@Composable
internal fun TelaCategoriaDeExame(registros: Registros, categoria: String, voltar: () -> Unit) {
    val cores = LocalCores.current
    val lista = marcadores(registros).filter { it.categoria == categoria }
    val fora = lista.count { it.situacao == "baixo" || it.situacao == "alto" }
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t(categoria))
            Texto(t("%d de %d fora da referência", fora, lista.size), Letra.apoio, cores.suave, Modifier.padding(start = 4.dp, bottom = 8.dp))
        }
        if (lista.isEmpty() && !(categoria == "Coração" && registros.ecgs().isNotEmpty())) Aviso(t("Nenhum exame nesta categoria."))
        (lista.filter { it.situacao == "baixo" || it.situacao == "alto" } + lista.filter { it.situacao != "baixo" && it.situacao != "alto" }).forEach { x ->
            CartaoDeMarcador(registros, x)
        }
        if (categoria == "Coração") registros.ecgs().forEach { (dia, laudo) ->
            Cartao {
                Texto(t("Eletrocardiograma"), Letra.cartao)
                Texto(laudo)
                Texto(t("exame de %s", dataCompleta(dia)), Letra.nota, cores.suave)
            }
            registros.tracoEcg(dia)?.let { TracoDoEcg(it) }
        }
        EvolucaoDaCategoria(registros, categoria)
        Paragrafo(
            if (categoria == "Colesterol e triglicerídeos") t("Faixas da Diretriz Brasileira de Dislipidemias (SBC, 2025), conforme sua idade na data de cada exame e considerando baixo risco.")
            else t("Faixas de referência do app ou do laudo.")
        )
    }
}

@Composable
private fun CartaoDeMarcador(registros: Registros, x: Marcador) {
    val cores = LocalCores.current
    Cartao {
        Texto(t(x.categoria), Letra.nota, cores.primario)
        Texto(x.nome, Letra.cartao)
        val situacao = when (x.situacao) {
            "ok" -> t("Na referência") to cores.bom
            "baixo" -> t("Baixo") to cores.erro
            "alto" -> t("Alto") to cores.erro
            else -> t("Sem classificação") to cores.suave
        }
        Texto(situacao.first, Letra.botao, situacao.second)
        val v = (x.valor as? Number)?.toDouble()
        Texto("${v?.let { num(it, 2) } ?: x.valor} ${x.unidade}", Letra.numero(28f))
        if (v != null && (x.minimo != null || x.maximo != null)) {
            val lo = x.minimo
            val hi = x.maximo
            var a = if (lo != null && hi != null) maxOf(0.0, lo - (hi - lo) / 2) else 0.0
            var b = when {
                hi == null && lo != null -> lo * 2
                lo == null && hi != null -> hi * 1.6
                hi != null && lo != null -> hi + (hi - lo) / 2
                else -> v * 1.2
            }
            a = minOf(a, v)
            b = maxOf(b, v * 1.05)
            fun p(n: Double) = ((n - a) / (b - a).coerceAtLeast(0.0001)).toFloat().coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(10.dp)) {
                Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                    drawRoundRect(cores.linha, cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f))
                    val inicio = p(lo ?: a)
                    val fim = p(hi ?: b)
                    drawRect(cores.bom, Offset(size.width * inicio, 0f), androidx.compose.ui.geometry.Size(size.width * (fim - inicio), size.height))
                    drawRect(cores.texto, Offset(size.width * p(v) - 2f, -2f), androidx.compose.ui.geometry.Size(4f, size.height + 4f))
                }
            }
        }
        Texto(t("Referência: %s", x.referencia), Letra.nota, cores.suave)
        val idade = x.idade?.let { t(" (aos %d anos)", it) }.orEmpty()
        val antes = if (x.anteriorDia.isEmpty()) "" else {
            val valorAntes = (x.anteriorValor as? Number)?.toDouble()?.let { num(it, 2) } ?: x.anteriorValor.toString()
            val situacaoAntes = if (x.anteriorSituacao.isNotEmpty() && x.anteriorSituacao != "ok") t(", %s para a idade na época", t(if (x.anteriorSituacao == "baixo") "Baixo" else "Alto")) else ""
            t(" · antes %s em %s%s", valorAntes, dataCompleta(x.anteriorDia), situacaoAntes)
        }
        Texto(t("Exame de %s", dataCompleta(x.dia)) + idade + antes, Letra.nota, cores.suave)
        SaibaMais(t("Entenda")) {
            Paragrafo(x.nota.ifBlank { t("Comparado com a faixa informada no laudo do laboratório.") })
        }
    }
}

@Composable
private fun EvolucaoDaCategoria(registros: Registros, categoria: String) {
    val historico = linkedMapOf<String, MutableList<Pair<String, Double>>>()
    val exames = registros.exames
    for (i in 0 until exames.length()) {
        val linha = exames.optJSONArray(i) ?: continue
        val nome = linha.optString(1)
        val valor = linha.optDouble(2, Double.NaN)
        if (valor.isNaN()) continue
        val cat = linha.optString(5).ifBlank { marcadores(registros).firstOrNull { it.nome == nome }?.categoria ?: "Outros" }
        if (cat != categoria) continue
        historico.getOrPut(nome) { mutableListOf() }.add(linha.optString(0) to valor)
    }
    val series = historico.filter { it.value.size > 1 }
    if (series.isEmpty()) return
    Titulo(t("Evolução"))
    series.forEach { (nome, pontos) ->
        Cartao {
            Texto(nome, Letra.cartao)
            val ordenados = pontos.sortedBy { it.first }
            Linha(ordenados.map { it.second }, LocalCores.current.terciario, Modifier.fillMaxWidth().height(80.dp))
            ordenados.forEach { Linha2(dataCompleta(it.first), num(it.second, 1)) }
        }
    }
}

@Composable
private fun TracoDoEcg(traco: JSONObject) {
    val cores = LocalCores.current
    Cartao {
        Texto(t("Traçado do ECG"), Letra.cartao)
        Texto(t("25 mm/s · 10 mm/mV"), Letra.nota, cores.suave)
        Texto(t("Quadrado grande: 0,2 s na horizontal e 0,5 mV na vertical"), Letra.nota, cores.suave)
        val nomes = buildList {
            if (traco.has("DII longo")) add("DII longo")
            traco.keys().forEach { if (it != "DII longo") add(it) }
        }
        nomes.forEach { nome ->
            val amostras = traco.optJSONArray(nome) ?: return@forEach
            val valores = (0 until amostras.length()).map { amostras.optDouble(it) }
            if (valores.size < 2) return@forEach
            val longo = nome.contains("longo")
            Texto(if (longo) t("DII longo (arraste para o lado)") else t(nome), Letra.botao, modifier = Modifier.padding(top = 8.dp))
            Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Canvas(Modifier.width(if (longo) (valores.size / 2.2f).dp else 320.dp).height(if (longo) 140.dp else 110.dp)) {
                    var i = 0
                    while (i * 8.8f <= size.width) {
                        drawLine(cores.terciario.copy(alpha = if (i % 5 == 0) 0.35f else 0.12f), Offset(i * 8.8f, 0f), Offset(i * 8.8f, size.height))
                        i++
                    }
                    i = 0
                    while (i * 8.8f <= size.height) {
                        drawLine(cores.terciario.copy(alpha = if (i % 5 == 0) 0.35f else 0.12f), Offset(0f, i * 8.8f), Offset(size.width, i * 8.8f))
                        i++
                    }
                    val caminho = Path()
                    valores.forEachIndexed { indice, v ->
                        val x = indice / (valores.size - 1f) * size.width
                        val y = ((176.0 - v * 0.088) / 308.0 * size.height).toFloat()
                        if (indice == 0) caminho.moveTo(x, y) else caminho.lineTo(x, y)
                    }
                    drawPath(caminho, cores.texto, style = Stroke(if (longo) 2.2f else 1.8f))
                }
            }
        }
        Paragrafo(t("Cópia aproximada, feita a partir de uma foto do papel. Não serve para medir intervalos nem para diagnóstico: use o exame original."))
    }
}

@Composable
internal fun TelaVacinas(registros: Registros, voltar: () -> Unit) {
    val cores = LocalCores.current
    val doses = vacinas(registros)
    val tetano = doses.filter { Regex("t[ée]tano", RegexOption.IGNORE_CASE).containsMatchIn(it.nome) }.maxByOrNull { it.dia }
    val proximo = tetano?.let { data(it.dia)?.plusYears(10)?.toString() }
    Colunas {
        Inteira { Voltar(voltar = voltar); Titulo(t("Vacinas")) }
        if (proximo != null) Cartao {
            Texto(t("Próximo reforço de tétano e difteria"), Letra.apoio, cores.suave)
            Texto(dataCompleta(proximo), Letra.numero(28f))
            Paragrafo(t("10 anos após a última dose. Em caso de ferimento, procure uma unidade de saúde: o reforço pode ser antecipado."))
        }
        if (doses.isEmpty()) Aviso(t("Nenhuma vacina registrada."))
        doses.groupBy { it.dia.take(4) }.toList().sortedByDescending { it.first }.forEach { (ano, lista) ->
            Secao(ano)
            lista.forEach { dose ->
                Cartao {
                    Texto(dose.nome, Letra.cartao)
                    Texto(t("%s · dose %s", dataCompleta(dose.dia), dose.dose.ifEmpty { "–" }), Letra.apoio, cores.suave)
                    Texto(t("Lote: %s", dose.lote.ifEmpty { "–" }), Letra.nota, cores.suave)
                    if (dose.local.isNotEmpty()) Texto(dose.local, Letra.nota, cores.suave)
                }
            }
        }
        Paragrafo(t("Registros vindos do backup do OpenVitals. Vacinas antigas podem estar só na caderneta de papel."))
    }
}
