package com.meuritmo.app.nativo

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private val nomesDasFases = listOf('a' to "Acordado", 'r' to "REM", 'l' to "Leve", 'd' to "Profundo")

private fun horasEMinutos(horas: Double): String = (horas * 60).roundToInt().let { "%dh%02d".format(it / 60, it % 60) }

@Composable
internal fun TelaSono(registros: Registros, dia: String, mudarDia: (String) -> Unit, ir: (String) -> Unit, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val cores = LocalCores.current
    val calc = registros.calc
    val noite = registros.noite(dia)
    val horas = registros.valor("sleep", dia)
    val nota = remember(registros, dia) { calc.nota(dia) }
    Colunas {
        Inteira {
            Titulo(t("Sono"))
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
            BotaoTonal(t("Ver histórico do sono"), Modifier.fillMaxWidth().padding(bottom = 8.dp)) { ir("historico/sleep") }
        }
        Bloco {
            if (noite == null && horas == null) {
                Aviso(t("Sem sono registrado nesta data."))
                Espaco()
            } else TopoDoSono(registros, dia, nota, ir)
            LinhaDeRespiracao(registros, dia, ir)
        }
        calc.sonoDeDia(dia)?.let { inicio ->
            Cartao {
                Texto(t("Cochilo"), Letra.cartao)
                Paragrafo(t("Este sono começou às %s, fora do horário da noite.", relogio(inicio)))
            }
        }
        if (registros.prefs.brotoSono) {
            val dicas = remember(registros, dia, Idioma.escolha) { calc.dicasDoSono(dia) }
            if (dicas != null) CartaoFalante(dicas.humor, dicas.fala) {
                dicas.dicas.forEachIndexed { i, d -> DicaDoBroto(d.titulo, d.texto, cantoDeGrupo(i, dicas.dicas.size, 20.dp, 8.dp)) }
            }
        }
        Cochilos(registros, dia, mudarEstado)
        if (nota != null) Fatores(nota)
        if (noite != null) CartaoDasFases(registros, dia, noite, ir)
        if (noite != null) CartoesDaNoite(registros, dia, noite)
        Orientacao(registros, dia)
        SonoDaSemana(registros, dia)
        if (nota != null && nota.total >= 85) Cartao {
            Texto(t("Conquistas"), Letra.cartao)
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SeloDeForma(FormaM3.Cookie9, cores.recipiente, 56.dp) { Simbolo(Simbolos.SONO, cores.sobreRecipiente, 24.dp) }
                Texto(t("Excelente sono"))
            }
        }
    }
}

@Composable
private fun TopoDoSono(registros: Registros, dia: String, nota: Nota?, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val noite = registros.noite(dia)
    val horas = registros.valor("sleep", dia)
    Cartao(cor = cores.recipiente, forma = RoundedCornerShape(32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            if (nota != null) {
                val (faixa, _) = faixaDeNota(nota.total)
                AnelDeNota(nota.total / 100f, tomDaPalavra(faixa), 124.dp) {
                    Texto(nota.total.toString(), Letra.numero(36f), cores.sobreRecipiente, Modifier.semantics { contentDescription = t("Pontuação de sono %d de 100", nota.total) })
                }
            }
            Column {
                if (nota != null) {
                    val (faixa, _) = faixaDeNota(nota.total)
                    Texto(t(faixa), Letra(20f, 24f, 800, 110f, 100f), tomDaPalavra(faixa))
                }
                if (noite != null) {
                    Texto(duracao(noite.duracao), Letra.numero(28f), cores.sobreRecipiente)
                    Texto(t("%s às %s", relogio(noite.inicio), relogio(noite.inicio + noite.duracao)), Letra.apoio, cores.sobreRecipiente)
                    val fases = registros.calc.fases(dia)
                    val real = if (fases != null) noite.duracao - fases.minutos.getValue('a') else horas?.let { (it * 60).roundToInt() }
                    Texto(t("%s dormindo de fato", real?.let { duracao(it) } ?: "–"), Letra.apoio, cores.sobreRecipiente)
                } else if (horas != null) {
                    Texto(horasEMinutos(horas), Letra.numero(44f), cores.sobreRecipiente)
                }
                if (horas != null && registros.meta("sleep") > 0) {
                    Texto(t("%d%% da meta", (horas / registros.meta("sleep") * 100).roundToInt()), Letra.botao, cores.primario, Modifier.padding(top = 4.dp))
                }
            }
        }
        val regularidade = registros.calc.regularidade(dia)
        if (regularidade != null) {
            val (nome, cor) = nivelDeRegularidade(regularidade.nivel)
            LinhaDoTopo(t("Regularidade do sono"), t(nome), "", cor) { ir("regularidade") }
        }
    }
    Espaco()
}

internal fun nivelDeRegularidade(nivel: Int): Pair<String, Color> = listOf(
    "Excelente" to Color(0xFF4DA3FF), "Boa" to Color(0xFF3FBF62), "Razoável" to Color(0xFFD9A81C), "Irregular" to Color(0xFFF08A2C)
)[nivel]

@Composable
private fun LinhaDoTopo(titulo: String, valor: String, apoio: String, cor: Color, abrir: () -> Unit) {
    val cores = LocalCores.current
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).toque(0.96f, aoTocar = abrir).clip(RoundedCornerShape(16.dp))
            .background(cores.cartao.copy(alpha = 0.6f)).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Texto(titulo, Letra.apoio)
            Texto(valor, Letra(16f, 24f, 700), cor)
            if (apoio.isNotEmpty()) Texto(apoio, Letra.nota, cores.suave)
        }
        Simbolo(Simbolos.CHEVRON_RIGHT, cores.suave, 20.dp)
    }
}

@Composable
private fun LinhaDeRespiracao(registros: Registros, dia: String, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val r = registros.calc.respiracao(dia)
    val (faixa, cor) = faixaDaRespiracao(r?.nota)
    Cartao(cor = cores.recipiente, forma = RoundedCornerShape(28.dp), abrir = { ir("respiracao") }) {
        Texto(t("Respiração no sono"), Letra.cartao, cores.sobreRecipiente)
        Texto(if (r != null) t("%d pontos", r.nota) else "–", Letra(24f, 32f, 800, 110f, 100f), cores.sobreRecipiente)
        Texto(
            if (r != null) "${t(faixa)} · ${num(r.media, if (r.daNoite) 1 else 0)}%" else t("Sem oxigênio nesta noite"),
            Letra.apoio, if (r != null) cor else cores.suave
        )
    }
}

@Composable
internal fun faixaDaRespiracao(nota: Int?): Pair<String, Color> = when {
    nota == null -> "Sem leitura nesta noite" to LocalCores.current.primario
    nota >= 90 -> "Continue assim" to corPar(0xFF1F9D63, 0xFF6DDE9A)
    nota >= 75 -> "Vale observar" to corPar(0xFFA36B00, 0xFFFFB95C)
    else -> "Atenção" to corPar(0xFFC62828, 0xFFFFB4AB)
}

@Composable
private fun Cochilos(registros: Registros, dia: String, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    val (bonus, itens) = registros.calc.cochilos(dia)
    var inicio by remember(dia) { mutableIntStateOf(13 * 60) }
    var minutos by remember(dia) { mutableIntStateOf(25) }
    Cartao {
        Texto(t("Cochilos"), Letra.cartao)
        if (itens.isEmpty()) Texto(t("Nenhum cochilo nesta data."), Letra.apoio, cores.suave, Modifier.padding(top = 4.dp))
        else {
            itens.forEach { c ->
                Texto(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = cores.texto)) { append("${relogio(c.inicio)}, ${c.minutos} min ") }
                        append((if (c.pontos > 0) t("+%d pontos", c.pontos) else t("sem pontos")) + ": " + t(c.motivo))
                    },
                    Letra.apoio, cores.suave, Modifier.padding(top = 8.dp), linhas = 3
                )
            }
            Texto(t("Bônus do dia: %d (máximo 5).", bonus), Letra.apoio, cores.suave, Modifier.padding(top = 8.dp))
        }
        SaibaMais(t("Adicionar cochilo")) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cores.alto).clickable {
                    TimePickerDialog(contexto, { _, h, m -> inicio = h * 60 + m }, inicio / 60, inicio % 60, true).show()
                }.padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Texto(t("Início"))
                Texto(relogio(inicio), Letra.corpo.copy(peso = 700), cores.primario)
            }
            Texto(t("Duração em minutos"), Letra.nota, cores.suave)
            Passo("$minutos min", t("Duração em minutos"), { minutos = (minutos - 5).coerceAtLeast(1) }, { minutos = (minutos + 5).coerceAtMost(240) })
            BotaoTonal(t("Salvar cochilo"), preenchido = true) {
                mudarEstado { estado ->
                    val todos = estado.optJSONObject("cochilos") ?: JSONObject()
                    val lista = todos.optJSONArray(dia) ?: JSONArray()
                    val existe = (0 until lista.length()).any { lista.optJSONArray(it)?.optInt(0) == inicio }
                    if (!existe) lista.put(JSONArray().put(inicio).put(minutos))
                    todos.put(dia, lista)
                    estado.put("cochilos", todos)
                }
            }
        }
        Paragrafo(t("Regra do nosso app: só soma quando a noite ficou abaixo da meta, para cochilos de 10 a 90 min iniciados antes das 15:00."))
    }
}

@Composable
private fun Fatores(nota: Nota) {
    val cores = LocalCores.current
    Column {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Fator(t("Tempo de sono"), duracao((nota.horas * 60).roundToInt()), "", nota.tempo)
            Fator(t("Recuperação física"), num(nota.profundo), "%", nota.profundo)
            Fator(t("Descanso"), num(100 - nota.fases.parte.getValue('a')), "%", nota.descanso)
            Fator(t("Recuperação mental"), num(nota.rem), "%", nota.rem)
            Fator(t("Ciclos do sono"), nota.fases.ciclos.toString(), t("vezes"), nota.ciclos)
        }
        SaibaMais(t("Saiba mais sobre o cálculo"), Modifier.padding(horizontal = 4.dp)) {
            Paragrafo(t("A nota é uma estimativa do app, diferente da Samsung, e não é uma avaliação médica. Cada fator vale de 0 a 100 e entra na nota com um peso."))
            Paragrafo(t("Tempo de sono (40%%): 8 h ou mais vale 100. Cada hora a menos tira 22 pontos."))
            Paragrafo(t("Descanso (20%%): até 5%% do tempo acordado vale 100. Cada ponto acima tira 5. O cartão mostra o tempo que não foi acordado."))
            Paragrafo(t("Recuperação física (15%%): sono profundo. Vale 100 quando chega a 16%% da noite."))
            Paragrafo(t("Recuperação mental (15%%): sono REM. Vale 100 quando chega a 22%% da noite."))
            Paragrafo(t("Ciclos do sono (10%%): conta os blocos de REM. Cinco ou mais vale 100."))
            Paragrafo(t("Nota: soma de cada fator multiplicado pelo seu peso. 85 ou mais é Excelente, 70 a 84 Boa, 60 a 69 Razoável e abaixo de 60 Precisa de atenção. Nos fatores, 80 ou mais é Bom e 60 a 79 Razoável."))
        }
    }
}

@Composable
private fun Fator(titulo: String, valor: String, unidade: String, pontos: Double) {
    val cores = LocalCores.current
    val rotulo = if (pontos >= 80) "Bom" else if (pontos >= 60) "Razoável" else "Atenção"
    Column(Modifier.width(164.dp).clip(RoundedCornerShape(24.dp)).background(cores.cartao).padding(16.dp)) {
        Texto(titulo, Letra.apoio, linhas = 2, modifier = Modifier.height(40.dp))
        Texto(
            buildAnnotatedString {
                append(valor)
                withStyle(SpanStyle(fontSize = 12.sp)) { append(" $unidade") }
            },
            Letra(22f, 32f, 800, 100f, 100f)
        )
        val corBarra = if (pontos >= 80) cores.primario else if (pontos >= 60) cores.terciario else cores.erro
        Canvas(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(12.dp)) {
            fun onda(ate: Float, tinta: Color) {
                val caminho = Path()
                var x = 0f
                val fim = size.width * ate
                var primeiro = true
                while (x <= fim) {
                    val y = size.height / 2 + 3.dp.toPx() * sin(x / 10.dp.toPx() * Math.PI.toFloat())
                    if (primeiro) caminho.moveTo(x, y) else caminho.lineTo(x, y)
                    primeiro = false
                    x += 1.5f
                }
                drawPath(caminho, tinta, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            }
            onda(1f, cores.linha)
            onda((pontos / 100).toFloat().coerceIn(0f, 1f), corBarra)
        }
        Texto(t(rotulo), Letra.nota, tomDaPalavra(rotulo))
    }
}

@Composable
private fun CartaoDasFases(registros: Registros, dia: String, noite: Noite, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val x = registros.calc.fases(dia)
    Cartao(abrir = if (x != null) ({ ir("fases") }) else null) {
        Texto(t("Fases do sono"), Letra.cartao)
        if (x == null) {
            Paragrafo(t("Esta noite não tem fases registradas."))
            return@Cartao
        }
        Texto(
            buildAnnotatedString {
                append(duracao(noite.duracao - x.minutos.getValue('a')))
                withStyle(SpanStyle(fontSize = 12.sp, color = cores.suave)) { append(t(" dormindo")) }
            },
            Letra.numero(28f)
        )
        FasesDaNoite(noite, Modifier.padding(top = 12.dp))
        val antigas = registros.diasComNoite.filter { it < dia }.takeLast(30).mapNotNull { registros.calc.fases(it) }
        nomesDasFases.forEach { (fase, nome) ->
            val minutos = x.minutos.getValue(fase)
            val parte = x.parte.getValue(fase)
            val valores = antigas.map { it.parte.getValue(fase) }.sorted()
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Texto(
                    buildAnnotatedString {
                        append("${t(nome)} ")
                        withStyle(Letra(14f, 20f, 700).estilo().toSpanStyle().copy(color = coresDasFases.getValue(fase))) { append("${num(parte)}%") }
                    },
                    Letra(14f, 20f, 400)
                )
                Texto(duracao(minutos), Letra(14f, 20f, 400))
            }
            Canvas(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
                drawRect(cores.linha)
                drawRect(coresDasFases.getValue(fase), size = Size(size.width * (parte / 100).toFloat(), size.height))
                if (valores.size > 6) {
                    val baixo = valores[(valores.size * 0.25).toInt()].toFloat() / 100 * size.width
                    val alto = valores[(valores.size * 0.75).toInt()].toFloat() / 100 * size.width
                    clipRect(left = baixo, right = alto) {
                        var px = baixo - size.height
                        while (px < alto) {
                            drawLine(Color(0x99888888), Offset(px, size.height), Offset(px + size.height, 0f), 2.dp.toPx())
                            px += 5.dp.toPx()
                        }
                    }
                }
            }
        }
        if (antigas.size > 6) Texto(t("Área riscada: sua variação típica nas 30 noites anteriores."), Letra.nota, cores.suave, Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun CartoesDaNoite(registros: Registros, dia: String, noite: Noite) {
    val cores = LocalCores.current
    val serie = registros.serieDaNoite(dia)
    val oxigenio = registros.leituras(serie, "o")
    val batimentos = registros.leituras(serie, "h")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Cartao {
            Texto(t("Oxigênio no sangue"), Letra.cartao)
            if (oxigenio.any { it > 0 }) {
                Medidas(oxigenio, "%", cores.primario)
                GraficoDaNoite(oxigenio, cores.primario, true)
                Eixo(noite)
                val abaixo = serie?.optInt("low") ?: 0
                Texto(
                    t("Abaixo de 90%%: %s", if (abaixo > 0) "${abaixo / 60} min ${abaixo % 60} s" else t("nenhum registro")),
                    Letra.apoio, cores.suave, Modifier.padding(top = 8.dp)
                )
            } else {
                val media = registros.valor("spo2", dia)
                if (media != null) Texto("${num(media)}%", Letra.numero(32f))
                else Paragrafo(t("Sem medições nesta noite."))
            }
        }
        Cartao {
            Texto(t("Frequência cardíaca"), Letra.cartao)
            if (batimentos.any { it > 0 }) {
                Medidas(batimentos, "bpm", cores.terciario)
                GraficoDaNoite(batimentos, cores.terciario, false)
                Eixo(noite)
            } else {
                val media = serie?.optInt("hm")?.takeIf { it > 0 }?.toDouble() ?: registros.valor("hr", dia)
                if (media != null) Texto(t("Média: %s bpm", num(media)))
                else Paragrafo(t("Sem medições nesta noite."))
            }
        }
    }
}

@Composable
private fun Medidas(leituras: List<Int>, unidade: String, cor: Color) {
    val cores = LocalCores.current
    val validos = leituras.filter { it > 0 }
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Texto(
            buildAnnotatedString {
                append(validos.average().roundToInt().toString())
                withStyle(SpanStyle(fontSize = 14.sp)) { append(" $unidade") }
            },
            Letra.numero(32f), cor
        )
        Texto(t("média\nda noite"), Letra.nota, cores.suave, Modifier.weight(1f))
        Ficha(t("Mín. %d", validos.min()))
        Ficha(t("Máx. %d", validos.max()))
    }
}

@Composable
private fun Ficha(texto: String) {
    val cores = LocalCores.current
    Texto(texto, Letra(12f, 16f, 600), modifier = Modifier.background(cores.alto, RoundedCornerShape(999.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
}

@Composable
private fun Eixo(noite: Noite) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        for (terco in 0..3) Texto(relogio(noite.inicio + (noite.duracao * terco / 3f).roundToInt()), Letra.nota, LocalCores.current.suave)
    }
}

@Composable
private fun Orientacao(registros: Registros, dia: String) {
    val noites = registros.diasComNoite.filter { it <= dia }.takeLast(14).mapNotNull { registros.noite(it) }
    if (noites.size < 5) return
    fun mediana(l: List<Int>) = l.sorted()[l.size / 2]
    val deita = (mediana(noites.map { (it.inicio + 720) % 1440 }) + 720) % 1440
    val alvo = (mediana(noites.map { (it.inicio + it.duracao + 720) % 1440 }) + 720 - 495 + 1440) % 1440
    Cartao {
        Texto(t("Orientação para hora de dormir"), Letra.cartao)
        Texto(t("Para dormir cerca de 8 horas e acordar no seu horário habitual, deite por volta das %s.", relogio(alvo)), modifier = Modifier.padding(top = 6.dp))
        Paragrafo(t("Seu horário habitual recente é %s.", relogio(deita)))
    }
}

/** Barras da semana com meta: a noite que bate a meta muda de cor e ganha a flor com a marca. */
@Composable
private fun SonoDaSemana(registros: Registros, dia: String) {
    val cores = LocalCores.current
    val dias = seteDias(dia)
    val valores = registros.semana("sleep", dia)
    val conhecidos = valores.filterNotNull()
    val alvo = registros.meta("sleep")
    val topo = maxOf(alvo, conhecidos.maxOrNull() ?: 0.0, 9.0)
    Cartao {
        Texto(t("Tempo de sono nos últimos 7 dias"), Letra.cartao)
        Row(
            Modifier.padding(top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Texto(if (conhecidos.isEmpty()) "–" else duracao((conhecidos.average() * 60).roundToInt()), Letra.numero(36f), cores.primario)
            Texto("${t("média por noite")}\n${t("linha: meta %s", horasEMinutos(alvo))}", Letra.nota, cores.suave)
        }
        Box(Modifier.fillMaxWidth().height(204.dp)) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                dias.forEachIndexed { i, d ->
                    val v = valores[i] ?: 0.0
                    val bateu = v > 0 && v >= alvo
                    val descricao = t("Dia %d: %s", d.takeLast(2).toInt(), if (v > 0) horasEMinutos(v) else t("sem registro")) + if (bateu) ", " + t("Meta batida") else ""
                    Column(
                        Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) { contentDescription = descricao },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Texto(if (v > 0) horasEMinutos(v) else "", Letra(11f, 16f, 400), cores.suave, linhas = 1)
                        Spacer(Modifier.weight(1f))
                        if (bateu) Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                            Forma(FormaM3.Flor, cores.terciario, Modifier.fillMaxSize())
                            Simbolo(Simbolos.CHECK, cores.cartao, 14.dp)
                        }
                        ColunaDaNoite(registros.calc.fases(d), bateu, Modifier.widthIn(max = 30.dp).fillMaxWidth().height((v / topo * 130).toFloat().dp))
                        val escolhido = d == dia
                        Box(
                            Modifier.size(26.dp, 22.dp).background(if (escolhido) cores.primario else Color.Transparent, RoundedCornerShape(999.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Texto(d.takeLast(2).toInt().toString(), Letra(12f, 16f, if (escolhido) 700 else 400), if (escolhido) cores.sobrePrimario else cores.texto, alinhar = TextAlign.Center)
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
private fun ColunaDaNoite(x: Fases?, bateu: Boolean, modifier: Modifier) {
    val cores = LocalCores.current
    Column(modifier.clip(RoundedCornerShape(999.dp)).background(if (bateu) cores.terciario else cores.primario)) {
        if (!bateu && x != null) listOf('a', 'r', 'l', 'd').forEach { fase ->
            val minutos = x.minutos.getValue(fase)
            if (minutos > 0) Box(Modifier.fillMaxWidth().weight(minutos.toFloat()).background(coresDasFases.getValue(fase)))
        }
    }
}

/** Gráfico dos horários dos últimos sete dias, do botão Regularidade do sono. */
@Composable
internal fun TelaRegularidade(registros: Registros, dia: String, voltar: () -> Unit) {
    val cores = LocalCores.current
    val g = registros.calc.regularidade(dia)
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Regularidade do sono"))
        }
        if (g == null) Aviso(t("São precisas 3 noites"))
        else {
            val (nome, cor) = nivelDeRegularidade(g.nivel)
            Cartao {
                Texto(t(nome), Letra.numero(36f), cor)
                val menor = g.noites.minOf { it.second } / 60 * 60
                val maior = (g.noites.maxOf { it.third } + 59) / 60 * 60
                Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    g.dias.forEach { d ->
                        val n = g.noites.firstOrNull { it.first == d }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Texto(d.takeLast(2), Letra(12f, 16f, if (d == dia) 700 else 400), modifier = Modifier.width(28.dp))
                            Canvas(
                                Modifier.weight(1f).height(14.dp).semantics {
                                    contentDescription = n?.let { t("%s às %s", relogio(it.second - 720), relogio(it.third - 720)) } ?: t("sem registro")
                                }
                            ) {
                                if (n != null) {
                                    fun x(v: Int) = (v - menor).toFloat() / (maior - menor) * size.width
                                    val anterior = g.noites.lastOrNull { it.first < d }
                                    if (anterior != null) {
                                        val inicio = maxOf(anterior.second, n.second)
                                        val fim = minOf(anterior.third, n.third)
                                        if (fim > inicio) drawRect(cores.primario.copy(alpha = 0.18f), Offset(x(inicio), 0f), Size(x(fim) - x(inicio), size.height))
                                    }
                                    drawRoundRect(cores.primario, Offset(x(n.second), 0f), Size(x(n.third) - x(n.second), size.height), androidx.compose.ui.geometry.CornerRadius(size.height / 2))
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start = 28.dp, top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Texto(relogio(menor - 720), Letra.nota, cores.suave)
                    Texto(relogio(maior - 720), Letra.nota, cores.suave)
                }
                Texto(t("A faixa clara mostra o período em que uma noite coincidiu com a anterior. %d de 7 noites consideradas; cochilos não entram nos horários.", g.noites.size), Letra.apoio, cores.suave, Modifier.padding(top = 10.dp))
            }
            Cartao {
                fun media(l: List<Int>) = (l.average()).roundToInt()
                Linha2(t("Hora média de dormir"), relogio(media(g.noites.map { it.second }) - 720))
                Paragrafo(t("variação média de %d min", g.variacaoDeitar.roundToInt()))
                Linha2(t("Hora média de acordar"), relogio(media(g.noites.map { it.third }) - 720))
                Paragrafo(t("variação média de %d min", g.variacaoAcordar.roundToInt()))
            }
            Cartao {
                Texto(t("O que os dados mostram"), Letra.cartao)
                val parecido = kotlin.math.abs(g.variacaoDeitar - g.variacaoAcordar) < 10
                Texto(
                    t(
                        if (parecido) "Os horários de dormir e de acordar variaram de forma parecida."
                        else if (g.variacaoDeitar > g.variacaoAcordar) "O horário de dormir variou mais que o de acordar. Uma rotina antes de deitar pode ajudar."
                        else "O horário de acordar variou mais que o de dormir. Manter o despertador no mesmo horário pode ajudar."
                    ) + " " + t("A classificação usa a variação média: até 30 min é excelente, até 60 boa, até 90 razoável.") + " " +
                        if (g.compensados.isNotEmpty()) t("Caiu um nível porque houve sono longo de dia depois de noites ruins (dia %s).", g.compensados.joinToString(", ") { it.takeLast(2) })
                        else t("Um sono de dia só pesa se durar 90 min ou mais e vier depois de noites curtas ou fora do horário. Nestes 7 dias, isso não aconteceu."),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Cartao {
                Texto(t("Por que acordar no mesmo horário?"), Letra.cartao)
                Texto(t("Um horário constante ajuda o relógio do corpo a saber quando ficar alerta e quando sentir sono. Isso tende a facilitar o adormecer e a melhorar o descanso ao longo das semanas, inclusive nos fins de semana."), modifier = Modifier.padding(top = 8.dp))
                Paragrafo(t("Se você trabalha em turnos ou tem dificuldade persistente para dormir, converse com um profissional de saúde."))
            }
        }
    }
}
