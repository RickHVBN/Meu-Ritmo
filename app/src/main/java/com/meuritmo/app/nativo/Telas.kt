package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun AtividadeDoDia(registros: Registros, dia: String, verTreinos: () -> Unit) {
    val cores = LocalCores.current
    val itens = listOf(Triple("steps", "Passos", cores.primario), Triple("min", "Tempo ativo", cores.terciario), Triple("kcal", "Calorias ativas", cores.primario))
    val unidades = mapOf("steps" to "", "min" to " min", "kcal" to " kcal")
    Cartao {
        Aneis(
            listOf("steps" to cores.primario, "min" to cores.terciario, "kcal" to cores.terciario).map { (chave, cor) ->
                val alvo = registros.meta(chave)
                (if (alvo > 0) ((registros.valor(chave, dia) ?: 0.0) / alvo).toFloat() else 0f) to cor
            },
            Modifier.align(Alignment.CenterHorizontally).size(170.dp), 42f, 11f, 9f, 100f
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itens.forEachIndexed { i, (chave, nome, cor) ->
                val forma = when (i) {
                    0 -> RoundedCornerShape(28.dp, 12.dp, 12.dp, 28.dp)
                    1 -> RoundedCornerShape(12.dp)
                    else -> RoundedCornerShape(12.dp, 28.dp, 28.dp, 12.dp)
                }
                Column(
                    Modifier.weight(1f).clip(forma).background(cores.tingido(cor, 0.18f)).padding(vertical = 14.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Texto(nome, Letra(12f, 20f, 600), linhas = 1)
                    Texto(num(registros.valor(chave, dia)), Letra(28f, 36f, 800), modifier = Modifier.padding(vertical = 2.dp))
                    Texto("de ${num(registros.meta(chave))}${unidades[chave]}", Letra.nota, cores.suave, linhas = 1)
                }
            }
        }
        LinhaDeValor("Distância", "${num(registros.valor("km", dia), 1)} km")
    }
    Spacer(Modifier.height(10.dp))
    val doDia = registros.treinos.filter { it.optString(0) == dia }
    Cartao {
        Texto("Treinos do dia", Letra.cartao)
        if (doDia.isEmpty()) Texto("Nenhum treino nesta data.", Letra.nota, cores.suave)
        else doDia.forEach { LinhaDeValor(it.optString(1), medidaDoTreino(it)) }
        Spacer(Modifier.height(8.dp))
        BotaoTonal("Ver tudo", onClick = verTreinos)
    }
}

@Composable
private fun LinhaDeValor(nome: String, valor: String) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Texto(nome, modifier = Modifier.weight(1f))
        Texto(valor, Letra.corpo.copy(peso = 700))
    }
}

private fun tempoCurto(minutos: Int) = if (minutos < 60) "$minutos min" else "${minutos / 60}h %02d".format(minutos % 60)

private fun medidaDoTreino(treino: JSONArray): String {
    val km = treino.optJSONObject(5)?.optDouble("km", 0.0) ?: 0.0
    return if (km > 0) "${num(km, 1)} km" else tempoCurto(treino.optInt(2))
}

/** Resumo de 7 dias e o filtro, acima da lista de treinos. */
@Composable
internal fun TopoDosTreinos(registros: Registros, dia: String, todoPeriodo: Boolean, quantos: Int, mudar: (Boolean) -> Unit) {
    val cores = LocalCores.current
    val semana = seteDias(dia)
    val recentes = registros.treinos.filter { it.optString(0) in semana }
    Cartao(cor = cores.tingido(cores.terciario)) {
        Texto("Últimos 7 dias", Letra.nota, cores.suave)
        Texto(tempoCurto(recentes.sumOf { it.optDouble(2, 0.0) }.roundToInt()), Letra.numero(32f).copy(peso = 850, largura = 115f), modifier = Modifier.padding(top = 8.dp))
        Texto("${recentes.size} ${if (recentes.size == 1) "treino" else "treinos"}", Letra.nota, cores.suave)
    }
    Spacer(Modifier.height(14.dp))
    Escolha(listOf("Todo o período", "Só este dia"), if (todoPeriodo) 0 else 1) { mudar(it == 0) }
    Texto(
        if (todoPeriodo) "$quantos treinos" else "$quantos treinos em ${dataCompleta(dia)}",
        Letra.nota, cores.suave, Modifier.padding(start = 4.dp, top = 10.dp)
    )
    if (quantos == 0) {
        Spacer(Modifier.height(10.dp))
        Aviso("Nenhum treino neste recorte.")
    }
}

@Composable
internal fun LinhaDeTreino(treino: JSONArray, mes: String?, primeiro: Boolean, ultimo: Boolean) {
    val cores = LocalCores.current
    val nome = treino.optString(1)
    val simbolo = when {
        nome.contains("Ciclismo", true) || nome.contains("Bicicleta", true) -> Simbolos.BICICLETA
        nome.contains("Caminhada", true) -> Simbolos.CAMINHADA
        nome.contains("Corrida", true) -> Simbolos.CORRIDA
        nome.contains("Academia", true) -> Simbolos.ACADEMIA
        else -> Simbolos.HALTERE
    }
    Column(Modifier.padding(bottom = 3.dp)) {
        if (mes != null) Texto(mes, Letra(16f, 24f, 500, 110f, 100f), modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
        val forma = RoundedCornerShape(
            topStart = if (primeiro) 16.dp else 4.dp, topEnd = if (primeiro) 16.dp else 4.dp,
            bottomStart = if (ultimo) 16.dp else 4.dp, bottomEnd = if (ultimo) 16.dp else 4.dp
        )
        Row(
            Modifier.fillMaxWidth().clip(forma).background(cores.cartao).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Forma(FormaM3.Cookie9, cores.recipiente, Modifier.fillMaxSize())
                Simbolo(simbolo, cores.sobreRecipiente, 20.dp)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Texto(nome)
                Texto(listOf(diaMes(treino.optString(0)), treino.optJSONObject(5)?.optString("at").orEmpty()).filter { it.isNotBlank() }.joinToString(" · "), Letra.apoio, cores.suave)
            }
            Spacer(Modifier.width(12.dp))
            Texto(medidaDoTreino(treino), Letra.corpo.copy(peso = 700))
        }
    }
}

@Composable
internal fun Sono(registros: Registros, dia: String) {
    val cores = LocalCores.current
    val horas = registros.valor("sleep", dia)
    val noite = registros.noite(dia)
    if (horas == null && noite == null) Aviso("Sem sono registrado nesta data.")
    else Cartao(cor = cores.recipiente, forma = RoundedCornerShape(32.dp)) {
        Texto(horas?.let { duracao((it * 60).roundToInt()) } ?: "–", Letra.numero(44f), cores.sobreRecipiente)
        if (noite != null) Texto("${relogio(noite.inicio)} às ${relogio(noite.inicio + noite.duracao)}", Letra.apoio, cores.sobreRecipiente)
        if (horas != null && registros.meta("sleep") > 0) {
            Texto("${(horas / registros.meta("sleep") * 100).roundToInt()}% da meta", Letra.botao, cores.primario, Modifier.padding(top = 8.dp))
        }
    }
    if (noite != null && noite.fases.isNotEmpty() && noite.duracao > 0) {
        Spacer(Modifier.height(10.dp))
        Cartao {
            Texto("Fases do sono", Letra.cartao)
            Texto(
                buildAnnotatedString {
                    append(duracao(noite.duracao - noite.minutos('a')))
                    withStyle(SpanStyle(fontSize = 12.sp, color = cores.suave)) { append(" dormindo") }
                },
                Letra.numero(28f)
            )
            FasesDaNoite(noite, Modifier.padding(top = 12.dp))
            val percentual = Letra(14f, 20f, 700).estilo().toSpanStyle()
            listOf('a' to "Acordado", 'r' to "REM", 'l' to "Leve", 'd' to "Profundo").forEach { (fase, nome) ->
                val minutos = noite.minutos(fase)
                val parte = minutos.toFloat() / noite.duracao
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Texto(
                        buildAnnotatedString {
                            append("$nome ")
                            withStyle(percentual.copy(color = coresDasFases.getValue(fase))) { append("${(parte * 100).roundToInt()}%") }
                        },
                        Letra(14f, 20f, 400)
                    )
                    Texto(duracao(minutos), Letra(14f, 20f, 400))
                }
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)).background(cores.linha)) {
                    Box(Modifier.fillMaxWidth(parte.coerceIn(0f, 1f)).fillMaxHeight().background(coresDasFases.getValue(fase)))
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    val oxigenio = registros.valor("spo2", dia)
    Cartao {
        Texto("Oxigênio no sangue", Letra.cartao)
        if (oxigenio == null) Texto("Sem medições nesta noite.", Letra.nota, cores.suave)
        else Texto("${num(oxigenio)}%", Letra.numero(32f))
    }
    Spacer(Modifier.height(10.dp))
    val batimentos = registros.valor("hr", dia)
    Cartao {
        Texto("Frequência cardíaca", Letra.cartao)
        if (batimentos == null) Texto("Sem medições nesta noite.", Letra.nota, cores.suave)
        else Texto(
            buildAnnotatedString {
                append(num(batimentos))
                withStyle(SpanStyle(fontSize = 14.sp)) { append(" bpm média da noite") }
            },
            Letra.numero(32f), cores.terciario
        )
    }
    Spacer(Modifier.height(10.dp))
    SonoDaSemana(registros, dia)
}

/** Barras da semana com meta: a noite que bate a meta muda de cor e ganha a flor com a marca. */
@Composable
private fun SonoDaSemana(registros: Registros, dia: String) {
    val cores = LocalCores.current
    val dias = seteDias(dia)
    val valores = registros.semana("sleep", dia)
    val conhecidos = valores.filterNotNull()
    val alvo = registros.meta("sleep")
    val topo = maxOf(alvo, conhecidos.maxOrNull() ?: 0.0, 1.0)
    Cartao {
        Texto("Tempo de sono nos últimos 7 dias", Letra.cartao)
        Row(
            Modifier.padding(top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Texto(if (conhecidos.isEmpty()) "–" else duracao((conhecidos.average() * 60).roundToInt()), Letra.numero(36f), cores.primario)
            Texto("média por noite\nlinha: meta ${horasEMinutos(alvo)}", Letra.nota, cores.suave)
        }
        Box(Modifier.fillMaxWidth().height(204.dp)) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                dias.forEachIndexed { i, d ->
                    val v = valores[i] ?: 0.0
                    val bateu = v > 0 && v >= alvo
                    val descricao = "Dia ${d.takeLast(2).toInt()}: ${if (v > 0) horasEMinutos(v) else "sem registro"}${if (bateu) ", meta batida" else ""}"
                    Column(
                        Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) { contentDescription = descricao },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Texto(if (v > 0) horasEMinutos(v) else "", Letra(11f, 16f, 400), cores.suave, linhas = 1)
                        Spacer(Modifier.weight(1f))
                        if (bateu) Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                            Forma(FormaM3.Flor, cores.terciario, Modifier.fillMaxSize())
                            Simbolo(Simbolos.CONFIRMA, cores.cartao, 14.dp)
                        }
                        ColunaDaNoite(registros.noite(d), bateu, Modifier.widthIn(max = 30.dp).fillMaxWidth().height((v / topo * 130).toFloat().dp))
                        val escolhido = d == dia
                        Box(
                            Modifier.size(26.dp, 22.dp).background(if (escolhido) cores.primario else Color.Transparent, RoundedCornerShape(999.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Texto(d.takeLast(2).toInt().toString(), Letra(12f, 16f, if (escolhido) 700 else 400), if (escolhido) cores.sobrePrimario else cores.texto)
                        }
                    }
                }
            }
            LinhaDaMeta(
                cores.texto.copy(alpha = 0.3f),
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = (24 + alvo / topo * 130 - 1).toFloat().coerceAtLeast(0f).dp).height(2.dp)
            )
        }
    }
}

/** Coluna de uma noite: as fases empilhadas, ou uma cor só quando a meta foi batida. */
@Composable
private fun ColunaDaNoite(noite: Noite?, bateu: Boolean, modifier: Modifier) {
    val cores = LocalCores.current
    val fases = if (bateu) emptyList() else listOf('a', 'r', 'l', 'd').mapNotNull { fase ->
        val minutos = noite?.minutos(fase) ?: 0
        if (minutos > 0) fase to minutos else null
    }
    Column(modifier.clip(RoundedCornerShape(999.dp)).background(if (bateu) cores.terciario else cores.primario)) {
        fases.forEach { (fase, minutos) ->
            Box(Modifier.fillMaxWidth().weight(minutos.toFloat()).background(coresDasFases.getValue(fase)))
        }
    }
}

private fun horasEMinutos(horas: Double): String = (horas * 60).roundToInt().let { "%dh%02d".format(it / 60, it % 60) }

@Composable
internal fun Vitais(registros: Registros, dia: String) {
    val cores = LocalCores.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CartaoVital(registros, dia, "fc", "Frequência cardíaca", "bpm", cores.terciario, Modifier.weight(1f))
            CartaoVital(registros, dia, "hr", "Batimentos no sono", "bpm", cores.terciario, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CartaoVital(registros, dia, "spo2", "Oxigênio no sangue", "%", cores.primario, Modifier.weight(1f))
            CartaoVital(registros, dia, "weight", "Peso", "kg", cores.primario, Modifier.weight(1f), 1)
        }
    }
}

@Composable
private fun CartaoVital(registros: Registros, dia: String, chave: String, titulo: String, unidade: String, cor: Color, modifier: Modifier, casas: Int = 0) {
    val cores = LocalCores.current
    val serie = registros.ultimos(chave, dia, 14)
    val atual = registros.valor(chave, dia)
    val anteriores = serie.dropLast(1).map { it.second }
    val comparacao = when {
        atual == null -> "Sem registro"
        anteriores.isEmpty() -> "Primeiro registro"
        else -> {
            val diferenca = atual - anteriores.average()
            if (abs(diferenca) < if (casas > 0) 0.05 else 0.5) "Na sua média"
            else "${if (diferenca > 0) "↑" else "↓"} ${num(abs(diferenca), casas)} ${if (diferenca > 0) "acima" else "abaixo"}"
        }
    }
    Column(
        modifier.height(236.dp).clip(RoundedCornerShape(28.dp)).background(cores.tingido(cor))
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 14.dp)
    ) {
        Texto(titulo, Letra.widget.copy(linha = 20f), cor, Modifier.height(40.dp), linhas = 2)
        Texto(
            buildAnnotatedString {
                append(num(atual, casas))
                withStyle(SpanStyle(fontSize = 14.sp)) { append(" $unidade") }
            },
            Letra(36f, 40f, 800), modifier = Modifier.padding(top = 6.dp)
        )
        Texto(
            comparacao, Letra(11f, 20f, 600),
            modifier = Modifier.padding(top = 6.dp).background(cor.copy(alpha = 0.18f), RoundedCornerShape(999.dp)).padding(horizontal = 9.dp, vertical = 4.dp),
            linhas = 1
        )
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            Linha(serie.map { it.second }, cor, Modifier.fillMaxWidth().height(52.dp))
        }
        Texto(serie.lastOrNull()?.let { dataMedia(it.first) }.orEmpty(), Letra(11f, 20f, 400), modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
internal fun Nutricao(registros: Registros, dia: String, agua: (Int) -> Unit) {
    val cores = LocalCores.current
    val hoje = LocalDate.now().toString()
    val bebida = registros.agua(hoje)
    val alvo = registros.metaAgua()
    val parte = if (alvo > 0) bebida.toFloat() / alvo else 0f
    Cartao {
        Texto("Hidratação", Letra.cartao, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(132.dp, 172.dp), contentAlignment = Alignment.BottomCenter) {
                Gota(parte, cores.primario, Modifier.fillMaxSize())
                Texto(
                    "${(parte * 100).roundToInt()}%", Letra(20f, 24f, 800),
                    modifier = Modifier.padding(bottom = 40.dp).background(cores.cartao, RoundedCornerShape(999.dp)).padding(horizontal = 12.dp, vertical = 2.dp)
                )
            }
            Column(Modifier.weight(1f).padding(start = 20.dp)) {
                Texto(num(bebida.toDouble()), Letra(57f, 60f, 850), cores.primario)
                Texto("ml hoje", cor = cores.sobreRecipiente)
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Texto("Meta", cor = cores.sobreRecipiente)
                    Spacer(Modifier.width(8.dp))
                    Texto(
                        "${num(alvo.toDouble())} ml", Letra.corpo.copy(peso = 850), cores.sobreRecipiente,
                        Modifier.background(cores.recipiente, RoundedCornerShape(999.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                        linhas = 1
                    )
                }
            }
        }
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotaoTonal("Copo", Modifier.weight(1f), "200 ml", Simbolos.MAIS) { agua(200) }
            BotaoTonal("Garrafa", Modifier.weight(1f), "500 ml", Simbolos.MAIS) { agua(500) }
        }
    }
    val dias = registros.diasComAgua().take(5)
    if (dias.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Cartao {
            Texto("Últimos registros", Letra.cartao)
            dias.forEachIndexed { i, d ->
                Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Texto(dataCompleta(d))
                    Texto("${num(registros.agua(d).toDouble())} ml")
                }
                if (i < dias.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(cores.linha))
            }
        }
    }
    val peso = registros.ultimos("weight", hoje, 1).lastOrNull()
    if (peso != null) {
        Spacer(Modifier.height(10.dp))
        Composicao(registros, peso.first, peso.second)
    }
    Spacer(Modifier.height(10.dp))
    Cartao {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Texto("Gasto de energia", Letra.cartao)
            Texto(dataCompleta(dia), Letra.nota, cores.suave)
        }
        Row(
            Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cores.alto).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(44.dp).background(cores.recipiente, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                Simbolo(Simbolos.CHAMA, cores.sobreRecipiente, 24.dp)
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Texto("Ativas", Letra.botao)
                Texto("Movimento e exercícios", Letra.nota, cores.suave)
            }
            Texto(registros.valor("kcal", dia)?.let { "${num(it)} kcal" } ?: "–", Letra.botao)
        }
    }
}

@Composable
private fun Composicao(registros: Registros, dia: String, kg: Double) {
    val cores = LocalCores.current
    val imc = registros.imc(kg)
    val adulto = registros.idade(data(dia) ?: LocalDate.now())?.let { it in 20..59 } == true
    val classe = if (imc == null || !adulto) null else when {
        imc < 18.5 -> "Baixo peso" to cores.atencao
        imc < 25 -> "Peso adequado" to cores.bom
        imc < 30 -> "Sobrepeso" to cores.atencao
        else -> "Obesidade" to cores.erro
    }
    Cartao {
        Texto("Composição corporal", Letra.cartao)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Texto("Peso em ${dataCompleta(dia)}", Letra.nota, cores.suave)
                Texto("${num(kg, 1)} kg", Letra.numero(32f).copy(peso = 850, largura = 115f))
            }
            if (imc != null) Column(horizontalAlignment = Alignment.End) {
                Texto("IMC deste peso", Letra.nota, cores.suave)
                Texto(num(imc, 1), Letra.numero(32f).copy(peso = 850, largura = 115f), classe?.second ?: cores.texto)
            }
        }
        if (classe != null) Texto(classe.first, Letra.botao, classe.second)
        if (imc != null) {
            Canvas(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp).height(16.dp)) {
                val vao = 3.dp.toPx()
                val faixas = listOf(3.5f to Color(0xFFC9960C), 6.5f to Color(0xFF2EA043), 5f to Color(0xFFE8710A), 5f to Color(0xFFD92D45))
                var x = 0f
                faixas.forEachIndexed { i, (largura, cor) ->
                    val w = largura / 20f * size.width
                    val sobra = if (i < faixas.lastIndex) vao else 0f
                    drawRoundRect(cor, Offset(x, 3.dp.toPx()), Size(w - sobra, 10.dp.toPx()), CornerRadius(4.dp.toPx()))
                    x += w
                }
                val marca = ((imc - 15) / 20).toFloat().coerceIn(0f, 1f) * size.width
                drawRoundRect(cores.texto, Offset(marca - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), size.height), CornerRadius(1.5.dp.toPx()))
            }
        }
    }
}

@Composable
private fun Gota(parte: Float, cor: Color, modifier: Modifier) {
    Canvas(modifier) {
        val gota = PathParser().parsePathString("M66 0C92 36 132 74 132 108a66 64 0 0 1-132 0C0 74 40 36 66 0Z").toPath()
        scale(size.width / 132f, size.height / 172f, pivot = Offset.Zero) {
            drawPath(gota, cor.copy(alpha = 0.16f))
            clipPath(gota) {
                val nivel = 172f * parte.coerceIn(0f, 1f)
                drawRect(cor, Offset(0f, 172f - nivel), Size(132f, nivel))
            }
        }
    }
}

@Composable
internal fun Perfil(registros: Registros) {
    val cores = LocalCores.current
    val perfil = registros.perfil
    Titulo("Perfil pessoal", Simbolos.PESSOA)
    if (perfil.length() == 0) {
        Aviso("O perfil aparece depois que o Meu Ritmo abrir uma vez.")
        return
    }
    val nome = perfil.optString("nome")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp, 32.dp, 20.dp, 20.dp)).background(cores.recipiente)
            .padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(136.dp), contentAlignment = Alignment.Center) {
            Forma(FormaM3.Cookie9, cores.primario, Modifier.fillMaxSize())
            Texto(nome.take(1).uppercase().ifEmpty { "?" }, Letra(57f, 64f, 800), cores.sobrePrimario)
        }
        Texto(nome.ifBlank { "–" }, Letra(32f, 37f, 850), modifier = Modifier.padding(top = 14.dp), alinhar = TextAlign.Center)
        registros.idade()?.let { Texto("$it anos", Letra(14f, 20f, 400)) }
    }
    Spacer(Modifier.height(8.dp))
    val peso = registros.ultimos("weight", LocalDate.now().toString(), 1).lastOrNull()
    val imc = peso?.let { registros.imc(it.second) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Dado("Peso", num(peso?.second, 1), "kg", peso?.let { diaMes(it.first) }.orEmpty(), RoundedCornerShape(12.dp, 12.dp, 12.dp, 28.dp), Modifier.weight(1f))
        Dado("Altura", num(registros.altura()), "cm", "informada", RoundedCornerShape(12.dp), Modifier.weight(1f))
        Dado("IMC", num(imc, 1), "", "kg/m²", RoundedCornerShape(12.dp, 12.dp, 28.dp, 12.dp), Modifier.weight(1f))
    }
}

@Composable
private fun Dado(nome: String, valor: String, unidade: String, apoio: String, forma: RoundedCornerShape, modifier: Modifier) {
    val cores = LocalCores.current
    val menor = Letra(12f, 20f, 500, 96f).estilo().toSpanStyle()
    Column(modifier.clip(forma).background(cores.primario.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 14.dp)) {
        Texto(nome, Letra(12f, 20f, 400), linhas = 1)
        Texto(
            buildAnnotatedString {
                append(valor)
                withStyle(menor) { append(" $unidade") }
            },
            Letra(22f, 26f, 700)
        )
        Texto(apoio, Letra(12f, 20f, 400), linhas = 1)
    }
}

@Composable
internal fun Ajustes(registros: Registros, ler: () -> Unit) {
    val cores = LocalCores.current
    Titulo("Ajustes", topo = 24.dp, base = 16.dp)
    Texto("Seus dados", Letra(14f, 20f, 500, 110f, 100f), cores.primario, Modifier.padding(start = 16.dp, bottom = 8.dp))
    ItemLista(Simbolos.CONEXAO, cores.circuloConexao, "Conexão Saúde", "Ler passos, sono, coração e peso", cantoDeGrupo(0, 1), ler)
    val regs = registros.estado.optJSONObject("hc")?.optInt("regs") ?: 0
    Texto(
        if (regs > 0) "Última leitura: ${num(regs.toDouble())} registros. Os lembretes continuam os mesmos."
        else "Os registros ficam neste aparelho. Os lembretes continuam os mesmos.",
        Letra.nota, cores.suave, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
    )
}
