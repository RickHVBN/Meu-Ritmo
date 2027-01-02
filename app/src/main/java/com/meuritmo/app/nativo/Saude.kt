package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val corDoPai = Color(0xFFEF8B2A)
private val tintaDoPai = Color(0xFF2A1604)

private fun minutosLongos(m: Int) = if (m < 60) "$m min" else "${m / 60}h %02dmin".format(m % 60)

@Composable
internal fun CartaoDoPai(registros: Registros, dia: String, abrir: () -> Unit) {
    val cores = LocalCores.current
    val s = registros.calc.pai(dia)
    Cartao(cor = cores.tingido(corDoPai, 0.2f), forma = RoundedCornerShape(32.dp), abrir = abrir) {
        Texto(t("PAI · 7 dias"), Letra.cartao, corDoPai)
        Texto(
            buildAnnotatedString {
                append(s.total.toString())
                withStyle(SpanStyle(fontSize = 14.sp)) { append(" ${t("de 100")}") }
            },
            Letra.numero(44f)
        )
        Texto(
            if (s.comDados > 0) t(if (s.comDados > 1) "%d dias com batimentos nesta janela" else "%d dia com batimentos nesta janela", s.comDados)
            else t("Sem batimentos contínuos nestes 7 dias"),
            Letra.nota, cores.suave
        )
    }
}

@Composable
internal fun TelaPai(registros: Registros, dia: String, mudarDia: (String) -> Unit, voltar: () -> Unit) {
    val cores = LocalCores.current
    val contexto = androidx.compose.ui.platform.LocalContext.current
    val prefsPai = remember { contexto.getSharedPreferences("nativo", android.content.Context.MODE_PRIVATE) }
    var slides by remember { mutableStateOf(!prefsPai.getBoolean("paiVisto", false)) }
    var passo by remember { mutableIntStateOf(0) }
    val textos = listOf(
        "Como ganhar PAI?" to "Qualquer coisa que sobe a frequência conta: corrida, bike, escada, brincadeira, faxina. Não é só passo contado.",
        "A meta cabe em 7 dias" to "A referência é 100 em 7 dias. Dá para ir aos poucos ou em duas sessões mais fortes. Não precisa treinar todo dia.",
        "O que expira" to "Toda manhã, o que foi ganho 7 dias atrás sai da conta. Por isso o número de hoje pode ser menor que o de ontem.",
        "A conta é sua" to "Entram idade, sexo, repouso e máxima. A mesma corrida não vale igual para outra pessoa. Com a semana já alta, o mesmo esforço soma menos. O teto é 75 por dia.",
        "O que dá para afirmar" to "Na NTNU, cerca de 100 PAI em 7 dias se associou a menor risco cardiovascular nos estudos deles. A fórmula oficial não é pública. Este número é uma estimativa do app e não promete anos de vida."
    )
    if (slides) androidx.compose.material3.AlertDialog(
        onDismissRequest = { slides = false; prefsPai.edit().putBoolean("paiVisto", true).apply() },
        title = { Texto(t(textos[passo].first), Letra.cartao) },
        text = { Texto(t(textos[passo].second)) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                if (passo < textos.lastIndex) passo++
                else { slides = false; prefsPai.edit().putBoolean("paiVisto", true).apply() }
            }) { Texto(t(if (passo < textos.lastIndex) "Continuar" else "Entendi"), Letra.botao, cores.primario) }
        },
        dismissButton = {
            if (passo > 0) androidx.compose.material3.TextButton(onClick = { passo-- }) { Texto(t("Voltar"), Letra.botao, cores.primario) }
        }
    )
    val calc = registros.calc
    val s = calc.pai(dia)
    val (repouso, maxima) = calc.basesDoPai(dia)
    val hoje = s.dias.last()
    val p = hoje.detalhe
    val meta = if (s.total >= 100) null else if (s.total >= 50) 100 else if (s.total >= 30) 50 else 30
    val falta = meta?.let { maxOf(0, it - s.total) } ?: 0
    val alvo = (repouso + 0.75 * (maxima - repouso)).roundToInt()
    val por = calc.taxaDoPai(0.75) * hoje.fator
    val espaco = maxOf(0, 75 - hoje.pontos)
    val noDia = minOf(falta, espaco)
    val minutos = if (por > 0 && noDia > 0) maxOf(1, (noDia / por).roundToInt()) else null
    val ehUltimo = dia == registros.ultimoDia
    fun rotulo(d: String) = if (d == dia && ehUltimo) t("Hoje") else diaMes(d)
    val aviso = if (meta != null && falta > espaco && espaco <= 0) t("Hoje já chegou no teto de 75. O que falta fica para outro dia destes 7.")
    else if (meta != null && falta > espaco) t("Hoje ainda cabem cerca de %d PAI; o resto fica para outro dia.", espaco) else ""

    Colunas {
        Inteira {
            Voltar(t("Atividade"), voltar)
            Titulo("PAI")
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
        }
        Bloco {
            Cartao(cor = cores.tingido(corDoPai, 0.18f), forma = RoundedCornerShape(32.dp, 32.dp, 16.dp, 16.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(200.dp).semantics { contentDescription = t("%d PAI em 7 dias", s.total) }, contentAlignment = Alignment.Center) {
                    AnelOndulado(minOf(s.total, 100) / 100f, corDoPai)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Texto(s.total.toString(), Letra.numero(57f), corDoPai)
                        Texto(t("de 100"), Letra.apoio)
                    }
                }
                Texto(t("7 dias até %s", dataCompleta(dia)), Letra.nota, cores.suave, Modifier.fillMaxWidth().padding(top = 8.dp), TextAlign.Center)
            }
            Espaco(3.dp)
            Cartao(forma = RoundedCornerShape(16.dp, 16.dp, 32.dp, 32.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    s.dias.forEach { x ->
                        val tem = x.detalhe?.vazio == false
                        val on = x.dia == dia
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Texto(if (tem) x.pontos.toString() else "–", Letra(14f, 20f, 700))
                            Box(Modifier.padding(vertical = 4.dp).widthIn(max = 22.dp).fillMaxWidth().height(64.dp).clip(RoundedCornerShape(999.dp)).background(cores.alto), contentAlignment = Alignment.BottomCenter) {
                                if (tem && x.pontos > 0) Box(Modifier.fillMaxWidth().fillMaxHeight((x.pontos / 75f).coerceIn(0.12f, 1f)).background(corDoPai, RoundedCornerShape(999.dp)))
                            }
                            Texto(
                                rotulo(x.dia), Letra(11f, 16f, if (on) 700 else 400), if (on) tintaDoPai else cores.suave,
                                if (on) Modifier.background(corDoPai, RoundedCornerShape(999.dp)).padding(horizontal = 4.dp) else Modifier, linhas = 1
                            )
                        }
                    }
                }
            }
        }
        Cartao {
            Texto(if (meta != null) t("Faltam %d PAI para %d", falta, meta) else t("Referência de 100 alcançada"), Letra(22f, 28f, 800, 110f, 100f))
            if (meta != null && minutos != null) {
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Alvo("$minutos min", t("de atividade"), Modifier.weight(1f))
                    Alvo("$alvo bpm", t("ou acima"), Modifier.weight(1f))
                }
                Paragrafo(t("Vale corrida, bike, escada ou qualquer coisa que suba o coração. Não precisa ser tudo num dia só.") + if (aviso.isNotEmpty()) " $aviso" else "")
            } else {
                Paragrafo(if (meta != null) aviso.ifEmpty { t("Siga se movimentando nos próximos dias.") } else t("O número pode passar de 100. A referência da pesquisa é manter cerca de 100, não acumular o máximo."))
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(30, 50, 100).forEachIndexed { i, v ->
                    if (i > 0) Box(Modifier.weight(1f).height(4.dp).background(if (s.total >= v) corDoPai else cores.linha))
                    val on = s.total >= v
                    Column(Modifier.width(52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(44.dp).background(if (on) corDoPai else cores.alto, if (on) CircleShape else RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            if (on) Simbolo(Simbolos.CHECK, tintaDoPai, 20.dp)
                        }
                        Texto(v.toString(), Letra(12f, 16f, 700))
                    }
                }
            }
        }
        Bloco {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Texto(t(if (ehUltimo) "PAI de hoje" else "PAI do dia"), Letra.cartao)
                Texto(if (p != null && !p.vazio) hoje.pontos.toString() else if (p != null) "0" else "–", Letra(22f, 28f, 800), corDoPai)
            }
            if (p != null && !p.vazio) {
                val zonas = listOf(
                    Triple("Baixa" to "45 a 60%", p.baixa, Color(0xFF3D8BFD)),
                    Triple("Moderada" to "60 a 80%", p.moderada, Color(0xFF7B61FF)),
                    Triple("Intensa" to "acima de 80%", p.alta, Color(0xFFE0475B))
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    zonas.forEachIndexed { i, (nomes, min, cor) ->
                        Column(Modifier.fillMaxWidth().clip(cantoDeGrupo(i, 3, 24.dp, 8.dp)).background(cores.tingido(cor, 0.2f)).padding(14.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Texto(t(nomes.first), Letra.botao, cor)
                                Texto(t(nomes.second), Letra.nota, cores.suave, Modifier.weight(1f))
                                Texto(minutosLongos(min), Letra.botao)
                            }
                            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(cores.linha)) {
                                Box(Modifier.fillMaxWidth(minOf(1f, min / 90f)).fillMaxHeight().background(cor, RoundedCornerShape(4.dp)))
                            }
                        }
                    }
                }
                Texto(t("Porcentagens da sua reserva cardíaca, contadas em blocos de 15 minutos. O teto do dia é 75."), Letra.nota, cores.suave, Modifier.padding(8.dp))
            } else Aviso(
                if (p != null) t("Há batimentos neste dia, mas abaixo de 45%% da reserva. Isso não soma PAI.")
                else t("Sem batimentos ao longo deste dia. O PAI usa a frequência de 15 em 15 minutos, fora do sono.")
            )
        }
        Inteira {
            Secao(t("O que é o PAI"))
            val slides = listOf(
                "Como ganhar PAI?" to "Qualquer coisa que sobe a frequência conta: corrida, bike, escada, brincadeira, faxina. Não é só passo contado.",
                "A meta cabe em 7 dias" to "A referência é 100 em 7 dias. Dá para ir aos poucos ou em duas sessões mais fortes. Não precisa treinar todo dia.",
                "O que expira" to "Toda manhã, o que foi ganho 7 dias atrás sai da conta. Por isso o número de hoje pode ser menor que o de ontem.",
                "A conta é sua" to "Entram idade, sexo, repouso e máxima. A mesma corrida não vale igual para outra pessoa. Com a semana já alta, o mesmo esforço soma menos. O teto é 75 por dia.",
                "O que dá para afirmar" to "Na NTNU, cerca de 100 PAI em 7 dias se associou a menor risco cardiovascular nos estudos deles. A fórmula oficial não é pública. Este número é uma estimativa do app e não promete anos de vida."
            )
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                slides.forEachIndexed { i, (titulo, texto) ->
                    Column(Modifier.width(240.dp).clip(RoundedCornerShape(28.dp)).background(cores.tingido(corDoPai, 0.14f)).padding(16.dp)) {
                        Box(Modifier.size(32.dp).background(corDoPai, CircleShape), contentAlignment = Alignment.Center) { Texto("${i + 1}", Letra.botao, tintaDoPai) }
                        Texto(t(titulo), Letra.cartao, modifier = Modifier.padding(top = 10.dp))
                        Texto(t(texto), Letra.apoio)
                    }
                }
            }
        }
        Bloco {
            Secao(t("Perguntas e respostas"))
            val sexo = if (registros.campo("sexo").isEmpty()) "A fórmula de máxima usada no automático é a masculina, porque o sexo não está no perfil."
            else if (registros.feminino()) "Fórmula de máxima feminina no automático." else "Fórmula de máxima masculina no automático."
            val idade = data(dia)?.let { registros.idade(it) }
            val perguntas = listOf(
                t("O que é?") to t("Uma leitura de 7 dias. Sobe quando a frequência sobe. O que foi ganho 7 dias atrás sai da conta na manhã seguinte."),
                t("Por que 7 dias?") to t("Dá para chegar na referência sem treinar todo dia. Duas sessões fortes na semana já podem bastar. Descansar no meio não zera a conta."),
                t("Por que hoje pode ser menor que ontem?") to t("Porque um dia antigo saiu da janela, ou porque o mesmo esforço vale menos quando a semana já está alta."),
                t("Por que no máximo 75 num dia?") to t("Para o 100 não caber numa sessão só. A NTNU publica esse teto. Passar muito de um dia não é o objetivo."),
                t("Por que a mesma corrida vale diferente?") to t("A conta usa a sua idade, o seu sexo, o repouso e a máxima, e o PAI que você já tem na semana. Outra pessoa tem outros números."),
                t("Isso é o PAI da NTNU?") to t("Não. A fórmula oficial não é pública. Aqui é uma estimativa com as mesmas regras visíveis: 7 dias, teto de 75, referência de 100, e menos pontos quando a semana já subiu.") +
                    " ${t(sexo)} " + t("Repouso usado: %d bpm. Máxima usada: %d bpm.", repouso, maxima) + (idade?.let { " " + t("Idade: %d anos.", it) } ?: "") + " " + t("Dá para ajustar em Ajustes, Perfil corporal."),
                t("O que a pesquisa mostrou?") to t("No material do CERG, na NTNU, manter cerca de 100 PAI em 7 dias aparece associado a menor risco cardiovascular naquelas populações. Isso não prevê o seu caso e este app não soma anos de vida.")
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                perguntas.forEachIndexed { i, (q, resposta) -> Pergunta(q, resposta, cantoDeGrupo(i, perguntas.size, 20.dp, 6.dp)) }
            }
            val contextoPai = androidx.compose.ui.platform.LocalContext.current
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Texto(t("PAI na NTNU"), Letra.botao, cores.primario, Modifier.clickable {
                    contextoPai.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.ntnu.edu/cerg/personal-activity-intelligence")))
                })
                Texto(t("Calculadora de aptidão"), Letra.botao, cores.primario, Modifier.clickable {
                    contextoPai.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.ntnu.edu/cerg/vo2max")))
                })
            }
            Espaco()
            Alerta(t("Dor no peito, falta de ar ou desmaio: ligue 192."))
        }
    }
}

@Composable
private fun Alvo(valor: String, apoio: String, modifier: Modifier) {
    val cores = LocalCores.current
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(cores.alto).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Texto(valor, Letra(22f, 28f, 800, 110f, 100f))
        Texto(apoio, Letra.nota, cores.suave)
    }
}

@Composable
private fun Pergunta(pergunta: String, resposta: String, forma: RoundedCornerShape) {
    val cores = LocalCores.current
    var aberta by rememberSaveable(pergunta) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(forma).background(cores.cartao).clickable { aberta = !aberta }
            .semantics { stateDescription = if (aberta) "aberto" else "fechado" }.padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Texto(pergunta, Letra.botao, modifier = Modifier.weight(1f))
            Simbolo(if (aberta) Simbolos.REMOVE else Simbolos.ADD, cores.primario, 20.dp)
        }
        if (aberta) Texto(resposta, Letra.apoio, cores.suave, Modifier.padding(top = 10.dp))
    }
}

@Composable
internal fun Alerta(texto: String) {
    val erro = corPar(0xFFF9DEDC, 0xFF8C1D18)
    val sobre = corPar(0xFF410E0B, 0xFFF9DEDC)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(erro).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Simbolo(Simbolos.WARNING, sobre, 22.dp)
        Texto(texto, Letra.apoio, sobre, Modifier.weight(1f))
    }
}

@Composable
private fun AnelOndulado(parte: Float, cor: Color) {
    val cores = LocalCores.current
    Canvas(Modifier.fillMaxSize()) {
        val escala = size.minDimension / 200f
        val centro = Offset(size.width / 2, size.height / 2)
        drawCircle(cores.alto, 86f * escala, centro, style = Stroke(9f * escala))
        if (parte <= 0f) return@Canvas
        val caminho = Path()
        for (k in 0..240) {
            val a = k / 240f * parte * 2 * PI.toFloat() - PI.toFloat() / 2
            val r = (86f + 4.5f * sin(14 * (a + PI.toFloat() / 2))) * escala
            val x = centro.x + r * cos(a)
            val y = centro.y + r * sin(a)
            if (k == 0) caminho.moveTo(x, y) else caminho.lineTo(x, y)
        }
        drawPath(caminho, cor, style = Stroke(9f * escala, cap = StrokeCap.Round))
    }
}

@Composable
internal fun TelaRespiracao(registros: Registros, dia: String, mudarDia: (String) -> Unit, voltar: () -> Unit) {
    val cores = LocalCores.current
    val n = registros.calc.respiracao(dia)
    val (faixa, tom) = faixaDaRespiracao(n?.nota)
    val alcool = registros.campo("alcool").contains("freq", true)
    Colunas {
        Inteira {
            Voltar(t("Sono"), voltar)
            Espaco()
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
        }
        Bloco {
            Cartao(cor = cores.tingido(cores.primario, 0.18f), forma = RoundedCornerShape(32.dp, 32.dp, 16.dp, 16.dp)) {
                Texto(t("Respiração no sono"), Letra(24f, 28f, 800, 110f, 100f), modifier = Modifier.fillMaxWidth(), alinhar = TextAlign.Center)
                Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    SeloDeForma(FormaM3.Cookie12, cores.primario, 160.dp) {
                        Texto(n?.nota?.toString() ?: "–", Letra.numero(44f), cores.sobrePrimario)
                        Texto(t("pontos"), Letra.apoio, cores.sobrePrimario)
                    }
                }
                Texto(
                    t(faixa), Letra.botao, if (n == null) cores.sobrePrimario else cores.fundo,
                    Modifier.align(Alignment.CenterHorizontally).background(tom, RoundedCornerShape(999.dp)).padding(horizontal = 18.dp, vertical = 6.dp)
                )
                Texto(t("Referência: 90 a 100 pontos"), Letra.apoio, cores.suave, Modifier.fillMaxWidth().padding(top = 8.dp), TextAlign.Center)
            }
            Espaco(3.dp)
            val ativa = n?.let { if (it.nota >= 90) 2 else if (it.nota >= 80) 1 else 0 } ?: -1
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf("0 a 79" to Color(0xFFE0475B), "80 a 89" to Color(0xFFE0B000), "90 a 100" to Color(0xFF1F9D63)).forEachIndexed { i, (texto, cor) ->
                    Column(Modifier.weight(1f).clip(cantoDeGrupo(i, 3, 16.dp, 6.dp)).background(cores.cartao).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(12.dp).background(cor.copy(alpha = if (i == ativa) 1f else 0.45f), RoundedCornerShape(999.dp)))
                        Texto(t(texto), Letra(12f, 16f, if (i == ativa) 800 else 400), modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            Espaco(3.dp)
            if (n != null && n.daNoite) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Medida(num(n.media, 1) + "%", t("média da noite"), Modifier.weight(1f))
                Medida("${n.minimo}%", t("mínimo"), Modifier.weight(1f))
                Medida(t("%d de %d", n.baixo, n.total), t("abaixo de 90%"), Modifier.weight(1f))
            } else Aviso(
                if (n != null) t("Oxigênio médio do dia: %s%%. Não há série da noite nesta data, então a nota é mais fraca.", num(n.media))
                else t("A nota usa o oxigênio medido durante a noite. Troque o dia se quiser ver outra noite.")
            )
        }
        Cartao {
            Texto(t("Sono e respiração"), Letra.cartao)
            Texto(t("Uma noite com o oxigênio caindo pode coincidir com cansaço no dia seguinte. Postura, peso, álcool e o próprio nariz mudam o caminho do ar. A nota olha as leituras desta noite. Ela não diz se existe apneia."), modifier = Modifier.padding(top = 8.dp))
        }
        Bloco {
            Secao(t("O que costuma ajudar"))
            val dicas = listOf(
                t("Dormir de lado") to t("A língua e a garganta fecham menos o caminho do ar do que de barriga para cima."),
                t("Álcool longe da hora de deitar") to t("Ele relaxa a garganta.") + if (alcool) " " + t("No perfil, o álcool está como frequente.") else "",
                t("Peso") to t("Mais peso no pescoço e na barriga aperta a via aérea. Isso se conversa com um profissional. A nota não manda emagrecer."),
                t("Movimento na semana") to t("Atividade regular ajuda o fôlego. Não precisa ser no mesmo dia.")
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                dicas.forEachIndexed { i, (a, b) -> ItemNumerado(i + 1, a, b, cantoDeGrupo(i, dicas.size, 24.dp, 8.dp)) }
            }
            Espaco()
            Alerta(
                (if (n != null && n.nota < 75) t("Esta nota está abaixo da referência.") + " " else "") +
                    t("Procure avaliação se houver ronco forte, sonolência de dia ou alguém te ver parar de respirar. Mal-estar com falta de ar: ligue 192. Nada disso é enviado para fora do aparelho.")
            )
        }
    }
}

@Composable
private fun Medida(valor: String, apoio: String, modifier: Modifier) {
    val cores = LocalCores.current
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(cores.cartao).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Texto(valor, Letra(20f, 28f, 800, 110f, 100f), linhas = 1)
        Texto(apoio, Letra.nota, cores.suave, alinhar = TextAlign.Center)
    }
}

private val explicaFator = mapOf(
    "Sono da noite" to ("Perde pontos com menos de 8 h ou mais de 9 h 30." to "Reserve mais tempo na cama na próxima noite."),
    "Média de sono em 7 dias" to ("Perde pontos quando a média da semana fica abaixo de 8 h." to "Somar um pouco de sono em várias noites melhora a média."),
    "Consistência da duração" to ("Compara quanto as noites da semana variam entre si." to "Tente dormir uma quantidade parecida todos os dias."),
    "Regularidade dos horários" to ("Compara os horários de deitar e acordar nos últimos 7 dias." to "Deite e acorde em horários mais próximos, também no fim de semana."),
    "Horário do sono" to ("Compara o meio desta noite com o seu habitual de 4 semanas." to "Volte ao seu horário de costume."),
    "Atividade do dia anterior" to ("Compara o dia anterior com o seu habitual de 4 semanas." to "Um dia muito acima ou muito abaixo do habitual reduz a nota."),
    "Consistência da atividade" to ("Conta os dias da última semana com 30 minutos ativos ou mais." to "Distribua a atividade em mais dias."),
    "Batimentos no sono" to ("Compara com a sua média das 4 semanas anteriores." to "Acima do habitual pode vir de cansaço, álcool, calor ou doença.")
)

@Composable
internal fun TelaEnergia(registros: Registros, dia: String, mudarDia: (String) -> Unit, voltar: () -> Unit, ir: (String) -> Unit = {}) {
    val cores = LocalCores.current
    val energia = registros.calc.energia
    val v = energia[dia]
    val fatores = registros.calc.fatores(dia)
    val anterior = energia.lowerEntry(dia)
    val trinta = energia.headMap(dia, false).filterKeys { it >= diaMenos(dia, 30) }.values
    val media30 = if (trinta.size >= 7) trinta.average().roundToInt() else null
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Energia estimada"))
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
            BotaoHistorico { ir("historico/energy") }
        }
        Bloco {
            if (v != null && fatores != null) {
                val (faixa, cor) = faixaDeNota(v)
                Cartao(cor = cores.tingido(cor, 0.14f), forma = RoundedCornerShape(48.dp, 48.dp, 16.dp, 48.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        SeloDeForma(FormaM3.Cookie9, cores.tingido(cor, 0.38f), 132.dp) { Texto(v.toString(), Letra(57f, 60f, 900, 118f, 100f)) }
                        Column {
                            Texto(t(faixa), Letra(28f, 32f, 850, 118f, 100f))
                            Texto(t("de 100 pontos"), Letra.apoio, cores.suave)
                        }
                    }
                    Onda(v / 100f, cor, Modifier.padding(vertical = 14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        anterior?.let {
                            val dif = v - it.value
                            Selo(if (it.key == diaMenos(dia, 1)) t("vs. ontem") else t("vs. %s", diaMes(it.key)), (if (dif > 0) "+" else "") + dif)
                        }
                        media30?.let { Selo(t("Média de 30 dias"), it.toString()) }
                    }
                }
                Espaco()
                val total = fatores.sumOf { it.peso }.toDouble()
                val piores = fatores.map { it to it.peso * (100 - it.nota) / total }.sortedByDescending { it.second }.filter { it.second >= 2 }.take(2)
                Cartao {
                    Texto(t("O que mais pesou hoje"), Letra.cartao)
                    if (piores.isEmpty()) Paragrafo(t("Nenhum fator tirou pontos de forma relevante."))
                    else piores.forEach { (f, perde) ->
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Texto(t(f.nome), Letra.corpo.copy(peso = 700), modifier = Modifier.weight(1f))
                            Texto(t("−%d pontos", perde.roundToInt()), Letra.corpo.copy(peso = 700), cores.terciario)
                        }
                        Paragrafo(t(explicaFator.getValue(f.nome).second))
                    }
                }
            } else Aviso(t("Sem dados suficientes nesta data."))
        }
        if (v != null && fatores != null) {
            val total = fatores.sumOf { it.peso }.toDouble()
            listOf("Sono" to cores.primario, "Atividade" to cores.terciario, "Batimentos" to cores.terciario).forEach { (grupo, cor) ->
                val doGrupo = fatores.filter { it.grupo == grupo }
                if (doGrupo.isNotEmpty()) {
                    val peso = doGrupo.sumOf { it.peso }
                    val nota = (doGrupo.sumOf { it.peso * it.nota }.toDouble() / peso).roundToInt()
                    Cartao {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                            Texto(t(grupo), Letra.cartao, cor)
                            Texto(
                                buildAnnotatedString {
                                    append(nota.toString())
                                    withStyle(SpanStyle(fontSize = 12.sp, color = cores.suave)) { append(" · " + t("%d%% da nota", (peso / total * 100).roundToInt())) }
                                },
                                Letra(24f, 32f, 800)
                            )
                        }
                        doGrupo.forEach { f ->
                            var aberto by rememberSaveable(f.nome) { mutableStateOf(false) }
                            Column(Modifier.fillMaxWidth().clickable { aberto = !aberto }.padding(top = 12.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Texto(t(f.nome), modifier = Modifier.weight(1f))
                                    Texto(f.nota.toString(), Letra.corpo.copy(peso = 700))
                                }
                                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(cores.linha)) {
                                    Box(Modifier.fillMaxWidth(maxOf(f.nota, 3) / 100f).fillMaxHeight().background(cor, RoundedCornerShape(4.dp)))
                                }
                                if (aberto) Paragrafo(t(explicaFator.getValue(f.nome).first))
                            }
                        }
                    }
                }
            }
        }
        Cartao {
            val dias = (13 downTo 0).map { diaMenos(dia, it) }
            Texto(t("Últimos 14 dias"), Letra.cartao)
            Texto(t("Toque em um dia para abrir"), Letra.nota, cores.suave)
            Colunas(
                dias.map { energia[it]?.toDouble() }, dias.map { it.takeLast(2).toInt().toString() }, Modifier.padding(top = 10.dp),
                cores.primario, destaque = 13, maximo = 100.0,
                descricoes = dias.map { "${dataCompleta(it)}: ${energia[it] ?: t("sem dados")}" }
            ) { mudarDia(dias[it]) }
        }
        Bloco {
            val ate = energia.headMap(dia, true).entries.map { it.key to it.value }
            Agrupado(t("Por dia"), ate.groupBy { it.first }, 7) { dataCompleta(it) }
            Agrupado(t("Por semana (início no domingo)"), ate.groupBy { semanaDeDomingo(it.first).first() }, 6) { dataCompleta(it) }
            Agrupado(t("Por mês"), ate.groupBy { it.first.take(7) }, 6) { it.split('-').reversed().joinToString("/") }
            val semBatimento = v != null && !(registros.valor("hr", dia).let { it != null && it != 0.0 } && fatores?.any { it.grupo == "Batimentos" } == true)
            Texto(
                (if (semBatimento) t("Sem comparação de batimentos nesta noite: a nota usa os demais fatores.") + " " else "") +
                    t("Estimativa nossa, sem validação científica e diferente da Samsung. Pesos: sono 55%%, atividade 30%%, batimentos 15%%."),
                Letra.nota, cores.suave, Modifier.padding(8.dp)
            )
        }
    }
}

@Composable
private fun Agrupado(titulo: String, grupos: Map<String, List<Pair<String, Int>>>, n: Int, nome: (String) -> String) {
    val cores = LocalCores.current
    var aberto by rememberSaveable(titulo) { mutableStateOf(false) }
    Column(Modifier.padding(bottom = 3.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cores.cartao).clickable { aberto = !aberto }.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Texto(titulo, Letra.botao, modifier = Modifier.weight(1f))
            Simbolo(if (aberto) Simbolos.REMOVE else Simbolos.ADD, cores.primario, 20.dp)
        }
        if (aberto) grupos.entries.toList().takeLast(n).reversed().forEach { (chave, lista) ->
            val m = lista.map { it.second }.average().roundToInt()
            Linha2(nome(chave), "$m · ${t(faixaDeNota(m).first)}")
        }
    }
}

@Composable
private fun Selo(rotulo: String, valor: String) {
    val cores = LocalCores.current
    Texto(
        buildAnnotatedString {
            append("$rotulo ")
            withStyle(Letra(14f, 20f, 800).estilo().toSpanStyle()) { append(valor) }
        },
        Letra(14f, 20f, 400), cores.sobreRecipiente, Modifier.background(cores.recipiente, RoundedCornerShape(999.dp)).padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

@Composable
internal fun TelaCarga(registros: Registros, dia: String, mudarDia: (String) -> Unit, voltar: () -> Unit, ir: (String) -> Unit = {}) {
    val cores = LocalCores.current
    val x = registros.calc.carga(dia)
    val v = registros.valor("load", dia)
    val z = if (x == null) -1 else if (x.razao < 0.8) 0 else if (x.razao <= 1.5) 1 else 2
    val zonas = listOf(
        Triple("Abaixo", Color(0xFF1F8FFF), "Semana mais leve que o seu costume. Volte a subir aos poucos."),
        Triple("Dentro", Color(0xFF3CB82E), "Semana parecida com o seu costume. Mantenha a recuperação."),
        Triple("Acima", Color(0xFFFF7A1A), "Subida rápida de carga. Reduza a intensidade e priorize sono e descanso.")
    )
    val cor = if (z < 0) cores.suave else zonas[z].second
    var tocada by remember(dia) { mutableStateOf(-1) }
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Carga de cardio"))
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
            BotaoHistorico { ir("historico/load") }
        }
        if (registros.serie("load").isEmpty()) Aviso(t("Não há registro de carga. A Conexão Saúde não entrega essa nota; ela vem dos batimentos importados de um arquivo no Meu Ritmo."))
        else Cartao(forma = RoundedCornerShape(32.dp)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                SeloDeForma(if (z == 2) FormaM3.EstouroSuave else FormaM3.Cookie9, cores.tingido(cor, 0.32f), 168.dp) {
                    Texto(x?.let { numFixo(it.razao, 2) } ?: "–", Letra.numero(44f), cor)
                    Texto(t("7 dias ÷ normal"), Letra.nota)
                }
            }
            Texto(if (z < 0) t("Sem base suficiente") else t("%s do seu normal", t(zonas[z].first)), Letra(20f, 28f, 800, 110f, 100f), modifier = Modifier.fillMaxWidth().padding(top = 8.dp), alinhar = TextAlign.Center)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                zonas.forEachIndexed { i, (nome, c, _) ->
                    val on = i == z
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(if (on) RoundedCornerShape(24.dp) else cantoDeGrupo(i, 3, 24.dp, 8.dp))
                            .background(if (on) c else cores.tingido(c, 0.28f)).clickable { tocada = i }
                            .then(if (tocada == i && !on) Modifier.border(2.dp, c, RoundedCornerShape(12.dp)) else Modifier),
                        contentAlignment = Alignment.Center
                    ) { Texto(t(nome), Letra.botao, if (on) Color.Black else cores.texto) }
                }
            }
            val explica = if (tocada >= 0) zonas[tocada].third else if (z >= 0) zonas[z].third else "Toque em uma faixa para entender."
            Texto(t(explica), Letra.apoio, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), alinhar = TextAlign.Center)
            if (x != null) {
                Linha2(t("Últimos 7 dias"), num(x.semana))
                Linha2(t("Média semanal (28 dias)"), num(x.normal))
            }
        }
        val semBatimentos = v == null && ((registros.valor("min", dia) ?: 0.0) > 0 || (registros.valor("kcal", dia) ?: 0.0) > 0)
        if (semBatimentos) Cartao {
            Texto(t("Sem batimentos úteis"), Letra.cartao)
            Linha2(t("Minutos ativos"), num(registros.valor("min", dia)))
            Linha2(t("Calorias ativas"), "${num(Unidades.kcal(registros.valor("kcal", dia)))} ${Unidades.uKcal}")
            Paragrafo(t("Alternativa de baixa confiança, sem pontuação."))
        }
        Cartao {
            val dias = seteDias(dia)
            Texto(
                buildAnnotatedString {
                    append(num(v))
                    withStyle(SpanStyle(fontSize = 14.sp, color = cores.suave)) { append(" " + t("pontos")) }
                },
                Letra.numero(36f), cores.terciario
            )
            Texto(if (v == null) t("Sem registro nesta data.") else dataCompleta(dia), Letra.nota, cores.suave)
            Colunas(
                dias.map { registros.valor("load", it) }, dias.map { it.takeLast(2) }, Modifier.padding(top = 10.dp),
                cores.terciario, destaque = 6, maximo = maxOf(10.0, dias.mapNotNull { registros.valor("load", it) }.maxOrNull() ?: 10.0),
                descricoes = dias.map { "${dataCompleta(it)}: ${registros.valor("load", it)?.let { p -> t("%s pontos", num(p)) } ?: t("sem registro")}" }
            ) { mudarDia(dias[it]) }
        }
        Cartao(cor = cores.cartao) {
            Texto(t("Quando o treino passa do limite"), Letra.cartao)
            Paragrafo(t("Aumentos rápidos de carga pedem atenção a quatro pontos."))
            val riscos = listOf(
                Triple(Simbolos.PERSONAL_INJURY, "Lesões", "Músculos, tendões e ossos podem não se adaptar a tempo."),
                Triple(Simbolos.SICK, "Infecções", "Carga mal dosada está ligada a mais resfriados e outras doenças."),
                Triple(Simbolos.BATTERY_ALERT, "Overtraining", "Cansaço que não passa, queda de rendimento e sono ruim."),
                Triple(Simbolos.MONITOR_HEART, "Coração", "Esforço intenso sem costume pode ser perigoso para quem tem predisposição.")
            )
            Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                riscos.forEachIndexed { i, (s, titulo, texto) ->
                    Row(Modifier.fillMaxWidth().clip(cantoDeGrupo(i, 4, 16.dp, 4.dp)).background(cores.alto).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(40.dp).background(cores.recipiente, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Simbolo(s, cores.sobreRecipiente, 22.dp) }
                        Column(Modifier.weight(1f)) {
                            Texto(t(titulo), Letra.botao)
                            Texto(t(texto), Letra.nota, cores.suave)
                        }
                    }
                }
            }
            Alerta(t("Dor no peito, falta de ar, tontura ou palpitação? Pare e procure atendimento. Emergência: 192."))
            SaibaMais(t("Saiba mais e fontes")) {
                Paragrafo(t("O consenso do Comitê Olímpico Internacional (2016) liga carga mal administrada e mudanças rápidas a lesão, doença (como infecções) e síndrome de overtraining. Ele foi feito para atletas de elite."))
                Paragrafo(t("A American Heart Association (2020) afirma que o exercício vigoroso sem costume pode elevar na hora o risco de infarto e morte súbita em pessoas suscetíveis. Para a maioria, os benefícios superam os riscos."))
                Paragrafo(t("A razão entre 7 e 28 dias e suas faixas são um indicador do app, debatido na ciência. Não são um limite médico oficial nem preveem lesão."))
            }
            SaibaMais(t("Como é calculado")) {
                registros.calc.referencia[dia]?.let {
                    Linha2(t("FC de repouso usada"), "${it.first} bpm")
                    Linha2(t("FC máxima usada"), "${it.second} bpm")
                }
                Paragrafo(t("A carga usa o TRIMP de Banister: minutos × reserva × 0,64 × e^(1,92 × reserva). Para mulheres, 0,86 e 1,67."))
                Paragrafo(t("A reserva é (FC − repouso) ÷ (máxima − repouso). Em dia com treino, contam os batimentos dos treinos; sem treino, só os com 40% ou mais da reserva."))
                Paragrafo(t("Repouso: mediana, em 30 dias, dos 5% mais baixos do sono. Máxima: a maior FC medida (repetida em 5 minutos), se chegar a 90% da estimativa por idade."))
                Paragrafo(t("São critérios deste app. A comparação entre 7 e 28 dias não prevê lesão."))
            }
        }
    }
}

@Composable
internal fun CartaoDoEstresse(registros: Registros, dia: String, abrir: (() -> Unit)? = null) {
    val cores = LocalCores.current
    val v = registros.valor("stress", dia)
    val (nivel, cor) = situacaoDoEstresse(v)
    Cartao(cor = cores.tingido(cores.terciario), abrir = abrir) {
        Texto(t("Estresse"), Letra.cartao, cores.terciario)
        if (v == null) Paragrafo(t("Não há registro de estresse nesta data."))
        else {
            Texto(
                buildAnnotatedString {
                    append(num(v))
                    withStyle(SpanStyle(fontSize = 14.sp)) { append(" " + t("de 100")) }
                },
                Letra.numero(36f)
            )
            Texto(t(nivel), Letra.botao, cor)
        }
        val serie = registros.ultimos("stress", dia, 14).map { it.second }
        if (serie.size > 1) Linha(serie, cores.terciario, Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp))
    }
}

@Composable
internal fun TelaEstresse(registros: Registros, dia: String, mudarDia: (String) -> Unit, voltar: () -> Unit, ir: (String) -> Unit = {}) {
    val cores = LocalCores.current
    var periodo by rememberSaveable { mutableStateOf(30) }
    val serie = registros.serie("stress")
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Estresse"))
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
            BotaoHistorico { ir("historico/stress") }
        }
        CartaoDoEstresse(registros, dia)
        Bloco {
            val opcoes = listOf(7 to t("7 dias"), 30 to t("30 dias"), 365 to t("1 ano"), 0 to t("Tudo"))
            Segmento(opcoes.map { it.second }, opcoes.indexOfFirst { it.first == periodo }) { periodo = opcoes[it].first }
            Espaco()
            val fim = registros.ultimoDia
            val faixa = serie.filterKeys { periodo == 0 || it > diaMenos(fim, periodo) }
            if (faixa.isEmpty()) Aviso(t("Não há registro de estresse neste período."))
            else Cartao {
                Texto(t("Média do período"), Letra.nota, cores.suave)
                Texto(
                    buildAnnotatedString {
                        append(num(faixa.values.average()))
                        withStyle(SpanStyle(fontSize = 14.sp)) { append(" " + t("de 100")) }
                    },
                    Letra.numero(36f)
                )
                Linha(faixa.values.toList(), cores.terciario, Modifier.fillMaxWidth().padding(vertical = 10.dp).height(120.dp))
                Linha2(t("Menor"), num(faixa.values.min()))
                Linha2(t("Maior"), num(faixa.values.max()))
                Linha2(t("Dias com registro"), faixa.size.toString())
            }
            Paragrafo(t("A Conexão Saúde não entrega estresse. O número aparece quando já está gravado, vindo do arquivo do Samsung Health."))
        }
    }
}
