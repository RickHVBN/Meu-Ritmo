package com.meuritmo.app.nativo

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.roundToInt

internal data class TelaHc(val id: String, val nome: String, val area: String, val medidas: List<Triple<String, String, String>>)

internal val telasHc = listOf(
    TelaHc("hc-sinais", "Sinais", "vitais", listOf(
        Triple("glicemia", "Glicemia", "mg/dL"), Triple("pressao", "Pressão arterial", "mmHg"), Triple("respiracao", "Ritmo respiratório", "rpm"),
        Triple("temperatura", "Temperatura corporal", "°C"), Triple("temperaturaBasal", "Temperatura basal", "°C"), Triple("pele", "Temperatura da pele", "°C")
    )),
    TelaHc("hc-corpo", "Medidas", "vitais", listOf(
        Triple("gordura", "Gordura corporal", "%"), Triple("massaMagra", "Massa magra", "kg"), Triple("osso", "Massa óssea", "kg"),
        Triple("aguaCorporal", "Água corporal", "kg"), Triple("metabolica", "Taxa metabólica basal", "kcal/dia")
    )),
    TelaHc("hc-mov", "Desempenho", "ativ", listOf(
        Triple("elevacao", "Ganho de elevação", "m"), Triple("velocidade", "Velocidade", "km/h"), Triple("potencia", "Potência", "W"),
        Triple("vo2", "VO₂ máx.", "ml/kg/min"), Triple("cadeira", "Impulsos na cadeira de rodas", "impulsos"), Triple("plano", "Planos de treino", ""),
        Triple("cadenciaPassos", "Cadência de passos", "passos/min"), Triple("cadenciaPedal", "Cadência de pedal", "rpm")
    )),
    TelaHc("hc-nutri", "Refeições", "nutri", listOf(Triple("nutricao", "Registros", ""))),
    TelaHc("hc-mente", "Meditação", "mente", listOf(Triple("mindfulness", "Sessões", ""))),
    TelaHc("hc-ciclo", "Ciclo", "vitais", listOf(
        Triple("menstruacao", "Menstruação", ""), Triple("fluxo", "Fluxo", ""), Triple("escape", "Escape", ""),
        Triple("muco", "Muco cervical", ""), Triple("ovulacao", "Teste de ovulação", ""), Triple("atividadeSexual", "Atividade sexual", "")
    ))
)

internal fun telaHcDe(id: String) = telasHc.firstOrNull { it.id == id }

private val fluxo = mapOf(1 to "Leve", 2 to "Médio", 3 to "Intenso")
private val muco = mapOf(1 to "Seco", 2 to "Pegajoso", 3 to "Cremoso", 4 to "Aquoso", 5 to "Clara de ovo", 6 to "Incomum")
private val ovulacao = mapOf(0 to "Inconclusivo", 1 to "Positivo", 2 to "Alto", 3 to "Negativo")
private val protecao = mapOf(1 to "Com proteção", 2 to "Sem proteção")

internal data class LeituraHc(val valor: String, val unidade: String, val apoio: String, val nome: String)

internal fun lerHc(medida: String, unidade: String, quando: String, bruto: Any): LeituraHc {
    val numero = (bruto as? Number)?.toDouble()
    return when (medida) {
        "pele" -> if (numero == null) LeituraHc("–", "", "", "Temperatura da pele")
        else if (kotlin.math.abs(numero) < 15) LeituraHc((if (numero > 0) "+" else "") + num(numero, 1), "°C", t("Variação em relação à sua base"), t("Variação na pele"))
        else LeituraHc(num(numero, 1), "°C", t("Temperatura de base da pele"), t("Base da pele"))
        "nutricao" -> {
            val m = Regex("^(?:(.*) · )?(\\d+) kcal$").find(bruto.toString())
            if (m != null) LeituraHc(m.groupValues[2], "kcal", m.groupValues[1].ifBlank { t("Refeição") }, m.groupValues[1].ifBlank { t("Refeição") })
            else LeituraHc(bruto.toString().ifBlank { t("Refeição") }, "", "", t("Refeição"))
        }
        "mindfulness" -> {
            val m = Regex("^(?:(.*) · )?(\\d+) min$").find(bruto.toString())
            if (m != null) LeituraHc(m.groupValues[2], "min", m.groupValues[1].ifBlank { t("Sessão") }, m.groupValues[1].ifBlank { t("Sessão") })
            else LeituraHc(bruto.toString().ifBlank { t("Sessão") }, "", "", t("Sessão"))
        }
        "plano" -> LeituraHc(if (bruto.toString().matches(Regex("\\d*"))) t("Treino planejado") else bruto.toString(), "", "", t("Planos de treino"))
        "menstruacao" -> {
            val horas = numero ?: 0.0
            if (horas <= 0) LeituraHc(t("Registrada"), "", "", t("Menstruação"))
            else {
                val dias = maxOf(1, (horas / 24).roundToInt())
                val inicio = quando.take(10)
                val fim = runCatching {
                    java.time.LocalDateTime.parse(quando.take(16)).plusHours(horas.toLong()).minusMinutes(1).toLocalDate().toString()
                }.getOrNull()
                val quandoTexto = if (fim != null && fim != inicio) t("De %s a %s", dataCompleta(inicio), dataCompleta(fim)) else t("Em %s", dataCompleta(inicio))
                LeituraHc(dias.toString(), t(if (dias == 1) "dia" else "dias"), quandoTexto, t("Menstruação"))
            }
        }
        "fluxo" -> LeituraHc(t(fluxo[numero?.toInt()] ?: "Não informado"), "", "", t("Fluxo"))
        "escape" -> LeituraHc(t("Registrado"), "", "", t("Escape"))
        "muco" -> LeituraHc(t(muco[numero?.toInt()] ?: "Não informado"), "", "", t("Muco cervical"))
        "ovulacao" -> LeituraHc(t(ovulacao[numero?.toInt()] ?: "Inconclusivo"), "", "", t("Teste de ovulação"))
        "atividadeSexual" -> LeituraHc(t(protecao[numero?.toInt()] ?: "Proteção não informada"), "", "", t("Atividade sexual"))
        else -> LeituraHc(if (numero != null) num(numero, 1) else bruto.toString(), unidade, "", medidaNome(medida))
    }
}

private fun medidaNome(chave: String) = telasHc.flatMap { it.medidas }.firstOrNull { it.first == chave }?.second ?: chave

internal fun ultimoHc(registros: Registros, id: String): Pair<Triple<String, String, String>, Pair<String, Any>>? {
    val tela = telaHcDe(id) ?: return null
    return tela.medidas.mapNotNull { medida -> registros.itensHc(medida.first).lastOrNull()?.let { medida to it } }.maxByOrNull { it.second.first }
}

@Composable
internal fun TelaDaConexao(registros: Registros, id: String, voltar: () -> Unit) {
    val tela = telaHcDe(id)
    val cores = LocalCores.current
    if (tela == null) {
        Colunas { Inteira { Voltar(voltar = voltar); Aviso(t("Sem tela para este dado.")) } }
        return
    }
    val com = tela.medidas.map { it to registros.itensHc(it.first) }.filter { it.second.isNotEmpty() }
    val sem = tela.medidas.filter { registros.itensHc(it.first).isEmpty() }
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t(tela.nome))
            Texto(
                if (com.isEmpty()) t("Leituras da Conexão Saúde neste aparelho. Atualize a Conexão Saúde em Ajustes.")
                else t("Leituras da Conexão Saúde neste aparelho."),
                Letra.apoio, cores.suave, Modifier.padding(start = 4.dp, bottom = 8.dp)
            )
        }
        com.forEach { (medida, itens) ->
            val recentes = itens.takeLast(12).reversed()
            val topo = lerHc(medida.first, medida.third, recentes.first().first, recentes.first().second)
            val total = registros.quantosHc(medida.first)
            Texto(t(medida.second), Letra.cartao, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
            Cartao {
                Texto(listOf(topo.valor, topo.unidade).filter { it.isNotEmpty() }.joinToString(" "), Letra.numero(28f))
                if (topo.apoio.isNotEmpty()) Texto(topo.apoio, Letra.apoio, cores.suave)
                Texto(t("Último em %s · %d registros", dataHc(recentes.first().first), total), Letra.nota, cores.suave)
            }
            recentes.drop(1).forEach { (quando, bruto) ->
                val lido = lerHc(medida.first, medida.third, quando, bruto)
                Cartao {
                    Texto(listOf(lido.valor, lido.unidade).filter { it.isNotEmpty() }.joinToString(" "), Letra.botao)
                    if (lido.apoio.isNotEmpty()) Texto(lido.apoio, Letra.apoio, cores.suave)
                    Texto(dataHc(quando), Letra.nota, cores.suave)
                }
            }
            if (total > recentes.size) Texto(t("Mostrando os %d mais recentes.", recentes.size), Letra.nota, cores.suave, Modifier.padding(start = 4.dp))
        }
        if (sem.isNotEmpty()) {
            Texto(t("Sem registros"), Letra.cartao, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
            sem.forEach { medida ->
                Cartao {
                    Texto(t(medida.second), Letra.botao)
                    Texto(t("Nada registrado ainda"), Letra.nota, cores.suave)
                }
            }
        }
    }
}

private fun dataHc(quando: String): String {
    val dia = dataCompleta(quando.take(10))
    val hora = quando.drop(11).take(5)
    return if (hora.length == 5) "$dia · $hora" else dia
}

@Composable
internal fun AtalhosDaConexao(registros: Registros, area: String, ir: (String) -> Unit) {
    val lista = telasHc.filter { it.area == area || (area == "ativ" && it.id == "hc-mov") }
    if (lista.isEmpty()) return
    Secao(t("Da Conexão Saúde"))
    lista.forEach { tela ->
        val ultimo = ultimoHc(registros, tela.id)
        Cartao(abrir = { ir(tela.id) }) {
            Texto(t(tela.nome), Letra.cartao)
            Texto(if (ultimo == null) t("Sem registros") else t("Último em %s", dataCompleta(ultimo.second.first.take(10))), Letra.apoio, LocalCores.current.suave)
        }
    }
}

@Composable
internal fun TelaSemana(registros: Registros, voltar: () -> Unit) {
    val cores = LocalCores.current
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Resumo da semana"))
            Texto(t("7 dias até %s, comparados aos 7 anteriores", dataCompleta(registros.ultimoDia)), Letra.apoio, cores.suave, Modifier.padding(start = 4.dp, bottom = 8.dp))
        }
        registros.calc.comparacoes().forEach { item ->
            Cartao {
                Texto(t(item.nome), Letra.cartao)
                Texto("${num(item.x, item.casas)} ${t(item.unidade)}".trim(), Letra.numero(28f))
                Texto(item.texto.ifEmpty { t("sem comparação") }, Letra.botao, cores.suave)
                Texto(t("Semana anterior: %s %s", num(item.y, item.casas), t(item.unidade)).trim(), Letra.nota, cores.suave)
            }
        }
    }
}

@Composable
internal fun TelaPadroes(registros: Registros, voltar: () -> Unit) {
    val padroes = registros.calc.padroes()
    Colunas {
        Inteira { Voltar(voltar = voltar); Titulo(t("Padrões")) }
        if (padroes.isEmpty()) Aviso(t("Sem base suficiente"))
        padroes.forEach { p ->
            Cartao {
                Texto(t(p.nome), Letra.cartao)
                Linha2(t("Com treino · %d dias", p.dias[0]), "${num(p.medias[0], p.casas)} ${t(p.unidade)}".trim())
                Linha2(t("Sem treino · %d dias", p.dias[1]), "${num(p.medias[1], p.casas)} ${t(p.unidade)}".trim())
            }
        }
        Paragrafo(t("Médias dos últimos 12 meses. Mostram associação, não causa."))
    }
}

@Composable
internal fun CartoesDaSemana(registros: Registros, ir: (String) -> Unit) {
    if (registros.prefs.brotoAtivo && registros.prefs.brotoTendencias && registros.prefs.brotoSemana) return
    val comparacoes = registros.calc.comparacoes()
    Cartao(abrir = { ir("semana") }) {
        Texto(t("Resumo da semana ›"), Letra.cartao)
        comparacoes.take(4).forEach { Linha2(t(it.nome), "${num(it.x, it.casas)} ${t(it.unidade)}".trim()) }
    }
    val padrao = registros.calc.padroes().firstOrNull() ?: return
    Cartao(abrir = { ir("padroes") }) {
        Texto(t("Padrões ›"), Letra.cartao)
        Texto(t(padrao.nome), Letra.apoio, LocalCores.current.suave)
        Linha2(t("Com treino"), "${num(padrao.medias[0], padrao.casas)} ${t(padrao.unidade)}".trim())
        Linha2(t("Sem treino"), "${num(padrao.medias[1], padrao.casas)} ${t(padrao.unidade)}".trim())
    }
}
