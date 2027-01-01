package com.meuritmo.app.nativo

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Uma fala do Broto: o humor do rosto e o texto. */
internal data class FalaBroto(val humor: String, val texto: String)

/** O número que aparece na primeira resposta de um tema. */
internal data class FichaBroto(val rotulo: String, val valor: String, val apoio: String)

/** Um atalho da conversa. [pergunta] nula usa a resposta pronta de [chave]. */
internal data class ChipBroto(val chave: String?, val pergunta: String?, val rotulo: String)

private data class ItemBanco(val intent: String, val mood: String, val reply: String, val triggers: List<String>)

private data class Gatilho(val intent: String, val texto: String, val mood: String)

private data class BancoBroto(val porIntent: Map<String, List<ItemBanco>>, val gatilhos: List<Gatilho>, val total: Int)

private val PT = Locale("pt", "BR")

/**
 * O motor da conversa do HTML: as mesmas contas, os mesmos cortes e as mesmas frases.
 * A memória (dicas, rodízio das falas e atenção) fica em [ler] e [gravar].
 */
internal class BrotoMotor(
    private val r: Registros,
    bancoJson: String,
    private val ler: () -> JSONObject,
    private val gravar: (JSONObject) -> Unit
) {
    private val banco = lerBanco(bancoJson)
    var ultimoTema: String? = null
        private set
    private var ultimoComo = ""

    val totalDeFalas: Int get() = banco.total

    fun pensa(pergunta: String): List<FalaBroto> = agente(pergunta)

    fun respostaPronta(chave: String): Pair<String, List<FalaBroto>>? {
        val item = PRONTAS[chave] ?: return null
        return item.first to item.second(this)
    }

    fun ficha(tema: String?): FichaBroto? = when (tema) {
        "sono" -> janela("sleep", 0, 7)?.let { FichaBroto("Sono · 7 dias", hs(it), "por noite") }
        "passos" -> janela("steps", 0, 7)?.let { FichaBroto("Passos · 7 dias", f(it, 0), "por dia") }
        "estresse" -> janela("stress", 0, 7)?.let { FichaBroto("Estresse · 7 dias", f(it, 0), "de 100") }
        "repouso", "coracao" -> ultimoRepouso()?.let { FichaBroto("Repouso", it.second.roundToInt().toString(), "bpm") }
        "carga" -> r.calc.carga(r.ultimoDia)?.let { FichaBroto("Carga", f(it.razao, 2), "vezes a média") }
        "peso" -> r.serie("weight").entries.lastOrNull()?.let { FichaBroto("Peso", f(it.value, 1), "kg") }
        "pronto" -> Regex("(\\d+) de 100").find(falaTreino().firstOrNull()?.texto.orEmpty())?.let { FichaBroto("Prontidão", it.groupValues[1], "de 100") }
        "dia" -> agora()?.nota?.takeIf { it.isNotEmpty() }?.let { FichaBroto("Energia", it, "hoje") }
        "metas" -> Regex("(\\d+) de (\\d+)").find(falaMetas().firstOrNull()?.texto.orEmpty())?.let { FichaBroto("Metas na semana", it.groupValues[1], "de ${it.groupValues[2]}") }
        "conquista" -> Regex("(\\d+) de (\\d+)").find(falaConquistas().firstOrNull()?.texto.orEmpty())?.let { FichaBroto("Medalhas", it.groupValues[1], "de ${it.groupValues[2]}") }
        else -> null
    }

    fun chipsDepois(tema: String?): List<ChipBroto> = DEPOIS[tema] ?: BASE

    private fun agente(pergunta: String): List<FalaBroto> {
        val falas = nucleo(pergunta).toMutableList()
        val t = norm(pergunta)
        val humores = humores()
        val ultimo = humores.lastOrNull()
        if (ultimo != null && ultimo.optInt("nota") == 1 && Regex("triste|muito mal|ansio|deprim|chore|nao aguento").containsMatchIn(t)) {
            falas.add(FalaBroto("alerta", "Se estiver difícil demais, o CVV atende de graça no 188, a qualquer hora."))
        }
        return aplicaTom(falas)
    }

    private fun nucleo(pergunta: String): List<FalaBroto> {
        val t = norm(pergunta)
        if (Regex("^(por que|porque|explica|como assim)\\b").containsMatchIn(t) && ultimoComo.isNotEmpty()) {
            return listOf(FalaBroto("neutro", ultimoComo))
        }
        if (Regex("^(e |compara|na semana|e a semana|e isso|de novo)\\b").containsMatchIn(t) && ultimoTema != null) {
            val temasComSemana = setOf("sono", "passos", "estresse", "minutos", "calorias", "peso", "coracao", "carga", "repouso", "energia", "pronto", "melhora", "metas", "conquista")
            val frase = if (Regex("\\bsemana\\b").containsMatchIn(t) && ultimoTema !in temasComSemana) "como foi a semana"
            else ROTAS.firstOrNull { it.id == ultimoTema }?.frase
            if (frase != null) return pensaUm(frase)
        }
        val ids = ROTAS.filter { it.padrao.containsMatchIn(t) }.map { it.id }.toMutableList()
        ids.removeAll { id ->
            (id == "treino" && ids.any { it == "pronto" || it == "avalia" || it == "dor" }) ||
                (id == "ola" && ids.size > 1) ||
                (id == "quem" && ids.size > 1) ||
                (id in setOf("sono", "passos", "minutos", "metas") && "melhora" in ids) ||
                (id == "sono" && ids.any { it == "insonia" || it == "soneca" || it == "profundo" }) ||
                (id == "repouso" && "descanso" in ids) ||
                (id == "estresse" && "ansiedade" in ids)
        }
        if (ids.isNotEmpty()) ultimoTema = ids[0]
        ultimoComo = EXPLICA[ids.firstOrNull()] ?: "Eu uso a média dos últimos 7 dias e comparo com os 7 anteriores. Se faltam dias, eu aviso."
        if (ids.size >= 2) {
            val a = pensaUm(ROTAS.first { it.id == ids[0] }.frase)
            val b = pensaUm(ROTAS.first { it.id == ids[1] }.frase)
            val c = cruza(ids)
            return listOfNotNull(a.firstOrNull(), b.firstOrNull(), c)
        }
        val base = comBase(ids.firstOrNull(), pensaUm(pergunta))
        val extra = if (ids.size == 1) aoLado(ids[0]) else null
        return if (extra != null) base.take(2) + extra else base
    }

    private fun pensaUm(pergunta: String): List<FalaBroto> {
        val t = norm(pergunta)
        fun tem(p: String) = Regex(p).containsMatchIn(t)
        if (ehOla(t)) return saudacao()
        if (tem("quem (e )?voce|quem e vc|qual (e )?o seu nome|qual seu nome|como voce se chama|o que voce e|voce e (um |o )?broto")) return falaQuem()
        if (tem("dor no peito|falta de ar|febre|emergenc")) return listOf(
            FalaBroto("alerta", "Não sou médico e não avalio sintomas nem indico remédio."),
            FalaBroto("alerta", "Dor no peito, falta de ar ou um sintoma que não passa pede atendimento. Se for emergência, procure ajuda agora.")
        )
        if (tem("melhor|dica|como (eu )?(posso|faco|consigo)|quero (dormir|andar)|bater a meta|chegar na meta|andar mais|dormir mais|dormir melhor")) return falaMelhora(t)
        if (tem("nao consigo dormir|insonia|acordei no meio|nao pego no sono")) {
            val ult = ultimoBom("sleep")
            return listOfNotNull(ult?.let { FalaBroto("sono", "A última noite, ${dt(it.first)}, foi ${hs(it.second)}.") }) +
                falaSocial("sono_insonia", "sono", "Sem pressão para dormir na hora. Forçar o sono costuma deixar mais alerta.")
        }
        if (tem("cansad|exaust|esgotad|sem energia")) return falaSocial("cansaco_energia", "alerta", "Dia com a bateria mais baixa acontece. Respeitar isso também faz parte.")
        if (tem("preguica|sem animo|desmotiv|nao quero treinar")) return falaSocial("preguica_motivacao", "coach", "Faz só 10 minutos leves. Se não encaixar, para sem culpa.")
        if (tem("pouco tempo|sem tempo|correria|dia corrido")) return falaSocial("pouco_tempo", "coach", "15 minutos bem feitos valem mais do que esperar o dia perfeito.")
        if (tem("\\bagua\\b|beber agua|sede|hidrat")) return falaSocial("hidratacao_pausa", "calmo", "Bebe um copo de água e levanta por 2 minutos.")
        if (tem("obrigad|valeu|mandou bem|gostei de voce")) return falaSocial("elogio_agradecimento", "feliz", "Valeu. Eu continuo por aqui.")
        if (tem("\\btchau\\b|ate mais|ate logo|ate amanha|bom descanso|falou")) return falaSocial("despedida", "calmo", "Até mais. Eu fico neste aparelho.")
        if (tem("respiracao|respirar|expiracao")) return falaSocial("respiracao_tecnicas", "calmo", "Solta o ar devagar. A expiração longa acalma mais do que forçar.") +
            FalaBroto("calmo", "Os ritmos estão na tela de respiração: em caixa, expiração longa, igual e personalizado.")
        if (tem("alimenta|cafeina|lanche|\\bdieta\\b")) return falaSocial("habitos_alimentacao_geral", "neutro", "Eu não faço dieta. Horário regular de refeição ajuda o ritmo, e cafeína no fim da tarde atrapalha o sono.")
        if (tem("dor muscular|musculo dolor|dolorido|dores no corpo|dor tardia")) return falaSocial("dor_muscular", "alerta", "Dor muscular tardia costuma aparecer entre 24 e 48 horas depois de um estímulo novo. Se for aguda ou na articulação, reduz a carga.")
        if (tem("soneca|cochilo|\\bnap\\b|dormir de tarde")) return falaSocial("sono_soneca", "sono", "Soneca de 20 a 30 minutos recarrega. Depois das 15 h ela pode empurrar o sono da noite.")
        if (tem("sono profundo|\\brem\\b|fases do sono|ciclo do sono")) return falaSocial("sono_rem_profundo", "sono", "O sono profundo recupera o corpo. Cafeína no fim da tarde atrapalha essa fase.")
        if (tem("cabeca nao desliga|sono agitado|nao desliga a cabeca")) {
            val ult = ultimoBom("sleep")
            return listOfNotNull(ult?.let { FalaBroto("sono", "A última noite, ${dt(it.first)}, foi ${hs(it.second)}.") }) +
                falaSocial("sono_insonia", "sono", "Quando a cabeça não desliga, a expiração longa ajuda mais do que forçar o sono.")
        }
        if (tem("fuso|jet lag|\\bviagem\\b|viajando")) return falaSocial("viagem_fuso", "neutro", "Em viagem, luz natural pela manhã ajuda a acertar o relógio. Caminhar um pouco e beber água compensam o deslocamento.")
        if (tem("pausa no trabalho|tempo sentado|postura|muito tempo parado|pausa curta")) return falaSocial("pausa_trabalho", "calmo", "Levanta por dois minutos, gira os ombros e olha para longe da tela.")
        if (tem("dia de descanso|dias de descanso|dia off")) return falaSocial("dias_descanso", "calmo", "Descanso também é treino. Aproveita para hidratar e dormir cedo.")
        if (tem("ansied|panico")) return falaSocial("consciencia_estresse", "calmo", "Inspira e solta o ar mais devagar. Baixar os ombros já alivia um pouco.") +
            FalaBroto("alerta", "Se estiver difícil demais, o CVV atende de graça no 188, a qualquer hora.")
        if (tem("treino leve|treino suave|recuperacao ativa")) return (listOf(falaTreino().first()) + falaSocial("treino_leve", "coach", "Uma caminhada ou 10 minutos de mobilidade mantêm o hábito sem somar fadiga.")).take(2)
        if (tem("treino intenso|treino forte|puxar forte")) return (listOf(falaTreino().first()) + falaSocial("treino_intenso", "coach", "Treino intenso pede sono em dia, aquecimento e cinco minutos de volta à calma.")).take(2)
        if (tem("que horas.*(dorm|deit)|horario.*(dorm|deit|sono)|hora de (dorm|deit)|hora ideal")) return falaHorario()
        if (tem("banco|memoria|consome|consumindo|armazen|o que voce le|o que le")) return listOf(
            FalaBroto("neutro", "Eu leio os registros daqui do aparelho, mas a memória que eu ocupo é a das falas, do motor e das telas. Os registros de saúde não entram nessa conta."),
            FalaBroto("neutro", "Nada disso sai deste aparelho.")
        )
        if (tem("medico|diagnost|doenca|remedio")) return listOf(
            FalaBroto("alerta", "Não. O que eu digo é uma conta em cima dos seus registros, não uma avaliação médica."),
            FalaBroto("neutro", "Se algo te preocupa, fale com um profissional de saúde.")
        )
        if (tem("recorde|maior marca|meu pico|mais andei|treino mais longo")) return falaRecordes()
        if (tem("carga|acwr|\\bcardio\\b")) return falaCarga()
        if (tem("semana|7 dias|sete dias") && !tem("sono|dorm|passo|minuto|calor|peso|estress|coracao|batiment")) return falaSemana()
        if (tem("como (eu )?estou|como (foi|esta) (o |meu )?dia|^meu dia")) {
            val a = agora() ?: return listOf(FalaBroto("neutro", "Ainda não tenho registros suficientes para dizer como você está."))
            return listOf(FalaBroto(a.humor, "Olhei ${a.data}. ${a.frase}")) +
                listOfNotNull(a.achados.firstOrNull()?.let { FalaBroto(a.humor, it) }) +
                FalaBroto(a.humor, a.acao)
        }
        if (tem("sono|dorm")) {
            recorte(t, "o sono", "sleep", "h", 1, true)?.let { return listOf(FalaBroto("sono", it)) }
            val ult = ultimoBom("sleep")
            val velho = ult != null && diasAteMax(ult.first) > 1
            return listOf(
                FalaBroto("sono", compara("o sono", "sleep", "h", 1, true)),
                FalaBroto("sono", if (ult != null) "A última noite registrada, ${dt(ult.first)}, foi ${hs(ult.second)}. Sua meta é ${metaTexto("sleep")} h." else "Ainda não tenho uma noite para detalhar.")
            ) + listOfNotNull(if (velho) FalaBroto("alerta", "A última noite no banco é de ${dt(ult!!.first)}. Se o relógio não sincronizou, isso é falta de dado, não uma noite ruim.") else null)
        }
        if (tem("passo|caminh")) {
            recorte(t, "os passos", "steps", "passos", 0, false)?.let { return listOf(FalaBroto("feliz", it)) }
            val ult = r.serie("steps").entries.lastOrNull()
            return listOf(
                FalaBroto("feliz", compara("os passos", "steps", "passos", 0, false)),
                FalaBroto("calmo", if (ult != null) "No último dia, ${dt(ult.key)}, foram ${f(ult.value)} passos. A meta é ${f(r.meta("steps"))}." else "Ainda não tenho um dia de passos.")
            )
        }
        if (tem("minuto|ativo")) return listOf(
            FalaBroto("coach", compara("os minutos ativos", "min", "min", 0, false)),
            FalaBroto("calmo", "A meta é ${f(r.meta("min"))} minutos por dia.")
        )
        if (tem("calor")) return listOf(FalaBroto("coach", compara("as calorias ativas", "kcal", "kcal", 0, false)))
        if (tem("peso|balanca|\\bkg\\b")) {
            val ws = r.serie("weight").entries.toList()
            if (ws.isEmpty()) return listOf(FalaBroto("neutro", "Ainda não tenho peso registrado."))
            val ult = ws.last()
            val ant = ws.filter { diasEntre(it.key, ult.key) >= 21 }.lastOrNull()
            val dif = ant?.let { ult.value - it.value }
            val extra = if (dif != null && ant != null) " São ${f(abs(dif), 1)} kg ${if (dif > 0) "a mais" else "a menos"} do que em ${dt(ant.key)}." else ""
            return listOf(FalaBroto("neutro", "Seu último peso foi ${f(ult.value, 1)} kg, em ${dt(ult.key)}.$extra"))
        }
        if (tem("estress")) return listOf(FalaBroto("calmo", compara("o estresse", "stress", "de 100", 0, false)))
        if (tem("repouso|descanso")) {
            val datas = datasDeRepouso()
            if (datas.size < 3) return listOf(FalaBroto("neutro", "Ainda não tenho batimentos em repouso suficientes."))
            val v = r.calc.referencia.getValue(datas.last()).first.toDouble()
            val base = datas.dropLast(1).takeLast(21).map { r.calc.referencia.getValue(it).first.toDouble() }
            val m = if (base.size >= 7) base.average() else null
            val d = m?.let { (v - it).roundToInt() }
            val humor = if (d != null && d > 3) "alerta" else "calmo"
            val extra = if (d != null) ", ${abs(d)} bpm ${if (d > 0) "acima" else "abaixo"} da sua média de ${base.size} dias" else ""
            return listOf(FalaBroto(humor, "Em ${dt(datas.last())}, sua frequência em repouso foi ${v.roundToInt()} bpm$extra."))
        }
        if (tem("coracao|batiment|cardiaca?|frequenc|\\bbpm\\b|\\bfc\\b")) return falaCoracao()
        if (tem("prontid|posso treinar|treino hoje|devo treinar")) return falaTreino()
        if (tem("avaliar treino|como foi (o |meu )?treino|pos treino|depois do treino")) return avaliaTreino()
        if (tem("treino|academia|corrida|muscul")) {
            val treinos = treinosBrutos()
            val semana = treinos.count { diasAteMax(it.optString(0)) < 7 }
            return listOf(
                FalaBroto(
                    "coach",
                    if (treinos.isNotEmpty()) "Você tem ${f(treinos.size.toDouble())} treinos registrados. Nos últimos 7 dias, ${if (semana == 1) "foi 1 treino" else "foram $semana treinos"}."
                    else "Ainda não tenho treino registrado."
                )
            )
        }
        if (tem("conquista|medalha|emblema")) return falaConquistas()
        if (tem("\\bmetas?\\b")) return falaMetas()
        if (tem("energia")) {
            val e = r.serie("energy").entries.lastOrNull()
            return listOf(
                if (e != null) FalaBroto("calmo", "A última energia estimada foi ${e.value.roundToInt()} de 100, em ${dt(e.key)}.")
                else FalaBroto("neutro", "Ainda não calculei a energia de nenhum dia.")
            )
        }
        val achado = melhorIntencao(t)
        if (achado != null) {
            val texto = escolheBanco(achado.first)
            if (texto != null) return listOf(FalaBroto(HUM_BANCO[achado.second] ?: "neutro", texto))
        }
        return listOf(FalaBroto("neutro", "Essa eu ainda não sei calcular. Pode dizer oi, perguntar quem eu sou, como melhorar o sono ou os passos, como estão as metas, as conquistas ou a frequência cardíaca."))
    }

    private fun saudacao(): List<FalaBroto> {
        val h = LocalTime.now().hour
        val intent = if (h < 12) "saudacao_manha" else if (h < 18) "saudacao_tarde" else "saudacao_noite"
        val nome = nome()
        val linha = escolheBanco(intent) ?: "${if (h < 12) "Bom dia" else if (h < 18) "Boa tarde" else "Boa noite"}${if (nome.isNotEmpty()) ", $nome" else ""}."
        val a = agora()
        val at = atencaoAgora()
        val segunda = when {
            at.first && at.second >= 2 -> FalaBroto("alerta", "Seu repouso está ${at.second} bpm acima da sua média. Eu fico em atenção até isso baixar.")
            a != null -> FalaBroto(a.humor, "Pelo último dia com registro, ${a.data}: ${a.frase}")
            else -> FalaBroto("neutro", "Pode perguntar do sono, dos passos, das metas ou se dá para treinar.")
        }
        return listOf(FalaBroto("neutro", linha), segunda)
    }

    private fun falaQuem() = listOf(
        FalaBroto("neutro", "Eu sou o Broto."),
        FalaBroto("neutro", "Tenho ${f((banco.total.takeIf { it > 0 } ?: 1648).toDouble())} jeitos de falar, neste aparelho. Quando a pergunta tem conta, eu uso o seu número. O texto pronto não inventa um valor.")
    )

    private fun falaMelhora(t: String): List<FalaBroto> {
        if (Regex("sono|dorm").containsMatchIn(t)) return dicaSono()
        if (Regex("passo|caminh|andar").containsMatchIn(t)) return dicaPassos()
        val sono = janela("sleep", 0, 7)
        val passos = janela("steps", 0, 7)
        val faltas = mutableListOf<Pair<String, Double>>()
        if (sono != null && sono < r.meta("sleep")) faltas.add("sono" to (r.meta("sleep") - sono) / r.meta("sleep"))
        if (passos != null && r.meta("steps") > 0 && passos < r.meta("steps")) faltas.add("passos" to (r.meta("steps") - passos) / r.meta("steps"))
        faltas.sortByDescending { it.second }
        return when (faltas.firstOrNull()?.first) {
            "sono" -> dicaSono()
            "passos" -> dicaPassos()
            else -> listOf(FalaBroto("neutro", "Diz se é o sono ou os passos. Eu olho a meta e a média da semana, sem inventar um plano."))
        }
    }

    private fun dicaSono(): List<FalaBroto> {
        val x = janela("sleep", 0, 7)
        val meta = r.meta("sleep").takeIf { it > 0 } ?: 7.0
        val n = diasDe("sleep", 0, 7)
        if (x == null) return listOf(FalaBroto("sono", "Ainda não tenho sono nesta semana. Sem essa média eu não aponto o que mudar."))
        val falta = meta - x
        val id = if (falta > 0.2) "sono-curto" else "sono-ok"
        val dica = if (!podeDica(id)) FalaBroto("calmo", "Eu já falei dessa dica nas últimas 24 h. O número da semana continua o mesmo.")
        else if (falta > 0.2) FalaBroto("sono", "Para a meta de ${virgula(meta)} h, faltam cerca de ${hs(falta)} por noite. Eu deitaria ${hs(min(falta, 0.5))} mais cedo, sem cortar a hora de acordar.")
        else FalaBroto("calmo", "A média da semana já cobre a meta de ${virgula(meta)} h. O passo útil é repetir o horário de deitar, não aumentar a meta.")
        return (listOf(FalaBroto("sono", compara("o sono", "sleep", "h", 1, true)), dica) +
            listOfNotNull(if (n in 1..2) FalaBroto("alerta", "São poucos dias. A dica fica fraca até a semana encher.") else null)).take(3)
    }

    private fun dicaPassos(): List<FalaBroto> {
        val x = janela("steps", 0, 7)
        val meta = r.meta("steps")
        val n = diasDe("steps", 0, 7)
        if (x == null) return listOf(FalaBroto("neutro", "Ainda não tenho passos nesta semana. Sem essa média eu não aponto o que mudar."))
        val falta = meta - x
        val dica = if (meta > 0 && falta > 300) FalaBroto("coach", "Faltam cerca de ${f(falta, 0)} passos por dia para a meta de ${f(meta, 0)}. Uma caminhada curta, no mesmo horário, cobre isso sem mudar o treino.")
        else FalaBroto("feliz", "A média da semana está na meta de ${f(meta, 0)} passos. Manter o mesmo horário de caminhada segura o número.")
        return (listOf(FalaBroto("feliz", compara("os passos", "steps", "passos", 0, false)), dica) +
            listOfNotNull(if (n in 1..2) FalaBroto("alerta", "São poucos dias. A dica fica fraca até a semana encher.") else null)).take(3)
    }

    private fun falaMetas(): List<FalaBroto> {
        val itens = listOf(
            MetaLida("passos", janela("steps", 0, 7), r.meta("steps"), 0),
            MetaLida("sono", janela("sleep", 0, 7), r.meta("sleep"), 1),
            MetaLida("minutos", janela("min", 0, 7), r.meta("min"), 0),
            MetaLida("calorias", janela("kcal", 0, 7), r.meta("kcal"), 0)
        ).filter { it.valor != null }
        if (itens.isEmpty()) return listOf(FalaBroto("neutro", "Ainda não tenho uma semana para comparar com as metas."))
        val baixo = itens.filter { it.valor!! < it.meta * 0.98 }
        fun fmt(x: MetaLida) = if (x.nome == "sono") hs(x.valor!!) else f(x.valor!!, x.casas)
        fun meta(x: MetaLida) = if (x.nome == "sono") "${virgula(x.meta)} h" else f(x.meta, x.casas)
        return listOf(
            FalaBroto("calmo", "Nesta semana, ${itens.size - baixo.size} de ${itens.size} médias estão na meta."),
            FalaBroto("calmo", if (baixo.isNotEmpty()) "Abaixo: ${baixo.joinToString("; ") { "${it.nome} em ${fmt(it)}, meta ${meta(it)}" }}." else "As médias de ${itens.joinToString(", ") { it.nome }} ficaram na meta.")
        )
    }

    private fun falaConquistas(): List<FalaBroto> {
        var seq = 0
        var maior = 0
        var anterior: LocalDate? = null
        val metaMin = r.meta("min")
        r.serie("min").forEach { (dia, v) ->
            val d = data(dia)
            seq = if (v >= metaMin) (if (anterior != null && d != null && anterior!!.plusDays(1) == d) seq + 1 else 1) else 0
            anterior = if (v >= metaMin) d else null
            maior = max(maior, seq)
        }
        val treinos = treinosBrutos()
        val faixas = listOf(
            FaixaMedalha("dias na meta de passos", r.serie("steps").values.count { it >= r.meta("steps") }.toDouble(), listOf(10, 50, 100, 365), "dias"),
            FaixaMedalha("recorde de passos", r.serie("steps").values.maxOrNull() ?: 0.0, listOf(10000, 15000, 20000, 30000), "passos"),
            FaixaMedalha("sequência de minutos", maior.toDouble(), listOf(3, 7, 14, 30), "dias"),
            FaixaMedalha("treinos", treinos.size.toDouble(), listOf(10, 50, 100, 500), "treinos"),
            FaixaMedalha("distância em treinos", treinos.sumOf { it.optJSONObject(5)?.optDouble("km", 0.0) ?: 0.0 }, listOf(50, 100, 500, 1000), "km"),
            FaixaMedalha("noites na meta", r.serie("sleep").values.count { it >= r.meta("sleep") }.toDouble(), listOf(10, 50, 100, 365), "noites")
        )
        val feitos = faixas.sumOf { f -> f.alvos.count { f.valor >= it } }
        val total = faixas.sumOf { it.alvos.size }
        val perto = faixas.mapNotNull { f ->
            val p = f.alvos.firstOrNull { f.valor < it } ?: return@mapNotNull null
            Perto(f.nome, p - f.valor, f.unidade, f.valor, p)
        }.minByOrNull { it.falta / it.alvo }
        return listOf(
            FalaBroto("coach", "Você tem $feitos de $total medalhas, contadas com as metas de agora."),
            if (perto != null) FalaBroto("coach", "A mais perto é ${perto.nome}: ${f(perto.valor, 0)} de ${f(perto.alvo.toDouble(), 0)} ${perto.unidade}. Faltam ${f(ceil(perto.falta), 0)}.")
            else FalaBroto("feliz", "As faixas que eu conto já estão completas.")
        )
    }

    private fun falaCoracao(): List<FalaBroto> {
        val datas = datasDeRepouso()
        val linhas = mutableListOf<FalaBroto>()
        if (datas.isNotEmpty()) {
            val v = r.calc.referencia.getValue(datas.last()).first
            val base = datas.dropLast(1).takeLast(21).map { r.calc.referencia.getValue(it).first }
            val m = if (base.size >= 7) base.average().roundToInt() else null
            val extra = if (m != null) ". São ${abs(v - m)} bpm ${if (v >= m) "acima" else "abaixo"} da sua média de ${base.size} dias" else ""
            linhas.add(FalaBroto("calmo", "O repouso mais recente, em ${dt(datas.last())}, foi $v bpm$extra."))
        }
        val sono = janela("hr", 0, 7)
        if (sono != null) linhas.add(FalaBroto("calmo", "No sono, a média dos últimos 7 dias foi ${f(sono, 0)} bpm."))
        return if (linhas.isNotEmpty()) linhas.take(2) else listOf(FalaBroto("neutro", "Ainda não tenho frequência cardíaca registrada."))
    }

    private fun falaTreino(): List<FalaBroto> {
        val sinais = mutableListOf<Triple<Int, Double, String>>()
        val falta = mutableListOf<String>()
        val notaSono = notaDoHtml(r.ultimoDia)
        if (notaSono != null) sinais.add(Triple(50, notaSono.toDouble(), "sono")) else falta.add("sono")
        val datas = datasDeRepouso()
        val ultimo = datas.lastOrNull()
        val base = datas.dropLast(1).takeLast(21).map { r.calc.referencia.getValue(it).first.toDouble() }
        val media = if (base.size >= 7) base.average() else null
        val dif = if (ultimo != null && media != null) (r.calc.referencia.getValue(ultimo).first - media).roundToInt() else null
        if (ultimo != null && media != null && diasAteMax(ultimo) <= 3) {
            sinais.add(Triple(25, (100 - max(0, dif ?: 0) * 8).coerceIn(0, 100).toDouble(), "repouso"))
        } else falta.add("repouso")
        val carga = r.calc.carga(r.ultimoDia)
        if (carga != null) sinais.add(Triple(25, (100 - max(0.0, carga.razao - 1.1) * 100).coerceIn(0.0, 100.0), "carga")) else falta.add("carga")
        val porDia = linkedMapOf<String, JSONObject>()
        humores().forEach { if (it.optString("d").isNotEmpty()) porDia[it.optString("d")] = it }
        val baixos = porDia.keys.sorted().takeLast(2).count { porDia.getValue(it).optInt("nota") <= 2 }
        val estresse = janela("stress", 0, 3)
        if (sinais.size < 2) return listOf(FalaBroto("neutro", "Ainda não calculo a prontidão. Falta ${falta.joinToString(" e ")}. Sem esses registros eu não digo que você está cansado."))
        val nota = min(if (carga != null && carga.razao > 1.3) 79 else 100, (sinais.sumOf { it.first * it.second } / sinais.sumOf { it.first }).roundToInt())
        val limite = sinais.minBy { it.second }
        val faixa = if (nota >= 80) "treino intenso" else if (nota >= 60) "treino controlado" else if (nota >= 40) "treino leve" else "descanso"
        val linhas = mutableListOf(
            FalaBroto("coach", "A prontidão de hoje é $nota de 100, na faixa de $faixa. O que mais puxa a nota para baixo é o ${limite.third}, em ${limite.second.roundToInt()}.")
        )
        if (dif != null && dif > 3 && media != null) linhas.add(FalaBroto("alerta", "O repouso está $dif bpm acima da sua média de ${base.size} dias (${media.roundToInt()} bpm)."))
        if (falta.isNotEmpty()) linhas.add(FalaBroto("neutro", "A confiança é baixa porque falta ${falta.joinToString(" e ")}. Falta de registro não é a mesma coisa que um dia ruim."))
        if (nota >= 80 && (baixos >= 2 || (estresse != null && estresse >= 55))) linhas.add(FalaBroto("coach", "O corpo daria para um treino intenso, mas o humor ou o estresse recente pedem cuidado. Eu deixaria em treino controlado."))
        else if (nota >= 80) linhas.add(FalaBroto("coach", "Se você se sentir bem, dá para treinar forte. Aqueça antes."))
        else if (nota < 40) linhas.add(FalaBroto("sono", "Hoje a conta pede descanso: alongar e dormir cedo, sem treino intenso."))
        return linhas.take(3)
    }

    private fun avaliaTreino(): List<FalaBroto> {
        val w = treinosBrutos().maxByOrNull { it.optString(0) } ?: return listOf(FalaBroto("neutro", "Ainda não tenho um treino para avaliar."))
        val min = w.optDouble(2, 0.0)
        val nome = w.optString(1).ifEmpty { "treino" }
        val nota = Regex("(\\d+) de 100").find(falaTreino().firstOrNull()?.texto.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
        val sono = ultimoBom("sleep")
        val riscos = mutableListOf<String>()
        val carga = r.calc.carga(r.ultimoDia)
        if (carga != null && carga.razao >= 1.25) riscos.add("A carga da semana está ${f(carga.razao, 2)} vezes a sua média.")
        if (sono != null && sono.second < 6 && min >= 40) riscos.add("Esse treino tem ${f(min)} min e a última noite foi ${hs(sono.second)}.")
        val at = atencaoAgora()
        if (at.second >= 5) riscos.add("O repouso está ${at.second} bpm acima da sua média.")
        var frase = "O último treino foi ${nome.replaceFirstChar { it.lowercase(PT) }}, com ${f(min)} min${if (nota != null) ", e a prontidão de hoje está em $nota de 100" else ""}."
        if (nota != null && nota < 60 && min >= 45) frase += " Foi longo para um dia de prontidão baixa."
        else if (nota != null && nota >= 80 && riscos.isEmpty()) frase += " O dia aguenta um treino forte, se você se sentir bem."
        return listOf(
            FalaBroto(if (riscos.isNotEmpty()) "alerta" else "coach", frase),
            if (riscos.isNotEmpty()) FalaBroto("alerta", riscos[0]) else FalaBroto("coach", "Não vi sobrecarga nem noite curta demais nesse encaixe.")
        )
    }

    private fun falaRecordes(): List<FalaBroto> {
        val passos = r.serie("steps").maxByOrNull { it.value }
        val longo = treinosBrutos().maxByOrNull { it.optDouble(2, 0.0) }
        if (passos == null || passos.value <= 0) return listOf(FalaBroto("neutro", "Ainda não tenho recordes. Quando os dias forem se acumulando, eu mostro os picos."))
        val linhas = mutableListOf(FalaBroto("coach", "O dia em que você mais andou foi ${dt(passos.key)}, com ${f(passos.value)} passos."))
        val minutos = longo?.optDouble(2, 0.0) ?: 0.0
        if (longo != null && minutos > 0) {
            val nome = longo.optString(1).ifEmpty { "um treino" }
            linhas.add(FalaBroto("coach", "O treino mais longo foi ${nome.replaceFirstChar { it.lowercase(PT) }}, com ${f(minutos)} minutos."))
        } else linhas.add(FalaBroto("neutro", "Ainda não tenho um treino longo para comparar."))
        return linhas
    }

    private fun falaCarga(): List<FalaBroto> {
        val x = r.calc.carga(r.ultimoDia) ?: return listOf(FalaBroto("neutro", "Ainda não tenho quatro semanas de carga para comparar com o seu normal."))
        val humor = if (x.razao > 1.5) "alerta" else if (x.razao < 0.8) "calmo" else "coach"
        val faixa = if (x.razao < 0.8) "abaixo do seu normal" else if (x.razao <= 1.5) "dentro do seu normal" else "acima do seu normal"
        val conselho = if (x.razao > 1.5) "Eu seguraria a intensidade e priorizaria sono." else if (x.razao < 0.8) "Dá para subir aos poucos, sem pular etapa." else "Pode manter o ritmo e cuidar da recuperação."
        return listOf(
            FalaBroto(humor, "Sua carga recente está $faixa: ${f(x.razao, 2)} vezes a média. Nos últimos 7 dias foram ${f(x.semana)} pontos."),
            FalaBroto(humor, conselho)
        )
    }

    private fun falaSemana(): List<FalaBroto> {
        data class Cmp(val nome: String, val x: Double?, val y: Double?, val texto: String)
        val medidas = listOf(
            Triple("sleep", "Sono", 1), Triple("steps", "Passos", 0), Triple("min", "Minutos ativos", 0),
            Triple("hr", "Coração no sono", 0), Triple("weight", "Peso", 1)
        )
        val unidades = mapOf("sleep" to "h", "steps" to "", "min" to "min", "hr" to "bpm", "weight" to "kg")
        val lista = medidas.map { (chave, nome, casas) ->
            val x = mediaBruta(chave, 0, 7)
            val y = mediaBruta(chave, 7, 14)
            val ok = x != null && y != null
            val d = if (ok) x!! - y!! else 0.0
            val plano = abs(d) < abs(y ?: 0.0) * 0.03
            val texto = if (!ok) "sem comparação" else if (plano) "→ estável" else "${if (d > 0) "▲ " else "▼ "}${f(abs(d), casas)} ${unidades.getValue(chave)}".trim()
            Cmp(nome, x, y, texto)
        }.filter { it.x != null && it.texto != "sem comparação" && !it.texto.contains("estável") }
        val top = lista.maxByOrNull { abs(((it.x ?: 0.0) - (it.y ?: 0.0)) / (it.y ?: 1.0)) }
        val texto = if (top != null) "Na semana, a maior mudança foi em ${top.nome.lowercase(PT)}: ${top.texto.replace(Regex("[▲▼]"), "").trim()} em relação aos 7 dias anteriores."
        else "A semana ficou parecida com a anterior. Nenhuma medida se mexeu o bastante."
        return listOf(FalaBroto("calmo", texto))
    }

    private fun falaHorario(): List<FalaBroto> {
        val h = r.calc.horarioIdeal()
        val linhas = mutableListOf(FalaBroto("sono", "Para a sua idade, o recomendado é de ${h.faixaDe} a ${h.faixaAte} horas por noite."))
        if (h.dormir == null || h.acordar == null || h.desacelerar == null) {
            linhas.add(FalaBroto("neutro", "Ainda preciso de pelo menos 3 noites registradas para calcular o seu horário."))
        } else {
            linhas.add(FalaBroto("sono", "Você costuma acordar perto de ${relogio(h.acordar)}. Para dormir ${virgula(h.horas)} h, esteja dormindo até ${relogio(h.dormir)} e comece a desacelerar às ${relogio(h.desacelerar)}."))
            if (h.dormir < 1320 || h.dormir >= 1380) linhas.add(FalaBroto("calmo", "Um estudo ligou adormecer entre 22h e 23h a menos doenças do coração. Ele não prova causa, e manter um horário fixo importa muito."))
        }
        linhas.add(FalaBroto("calmo", "Ajuda: luz do sol de manhã, menos telas 30 a 60 min antes, sem cafeína 4 a 5 h antes e sem refeição pesada 3 h antes."))
        return linhas
    }

    private fun cruza(ids: List<String>): FalaBroto? {
        val s = ids.toSet()
        val sono = janela("sleep", 0, 7)
        val est = janela("stress", 0, 7)
        val pas = janela("steps", 0, 7)
        val meta = r.meta("sleep").takeIf { it > 0 } ?: 7.0
        val metaP = r.meta("steps")
        if ("sono" in s && "estresse" in s && sono != null && est != null) {
            val curto = sono < meta * 0.9
            val alto = est >= 50
            return when {
                curto && alto -> FalaBroto("alerta", "Os dois saíram do comum juntos: noite curta e estresse alto. Não dá para dizer que um causou o outro.")
                curto -> FalaBroto("sono", "Entre os dois, o que destoa é o sono, abaixo da meta. O estresse não está alto.")
                alto -> FalaBroto("alerta", "Entre os dois, o que destoa é o estresse. O sono da semana não ficou curto.")
                else -> null
            }
        }
        if ("sono" in s && "passos" in s && sono != null && pas != null && metaP > 0 && pas < metaP * 0.7 && sono < meta) {
            return FalaBroto("coach", "Passos e sono ficaram abaixo do que você definiu como meta nesta semana.")
        }
        if ("carga" in s && "sono" in s) {
            val x = r.calc.carga(r.ultimoDia)
            if (x != null && sono != null && x.razao > 1.3 && sono < meta) return FalaBroto("coach", "A carga está alta (${f(x.razao, 2)}) e o sono da semana ficou em ${hs(sono)}. Eu não subiria o treino agora.")
        }
        if ("passos" in s && "treino" in s && pas != null) {
            val n = treinosBrutos().count { diasAteMax(it.optString(0)) < 7 }
            if (n == 0 && metaP > 0 && pas < metaP * 0.7) return FalaBroto("coach", "Quase não houve treino e os passos também ficaram abaixo da meta. O movimento da semana foi pouco.")
        }
        return null
    }

    private fun aoLado(id: String): FalaBroto? {
        val sono = janela("sleep", 0, 7)
        val est = janela("stress", 0, 7)
        val pas = janela("steps", 0, 7)
        val meta = r.meta("sleep").takeIf { it > 0 } ?: 7.0
        val metaP = r.meta("steps")
        val n7 = treinosBrutos().count { diasAteMax(it.optString(0)) < 7 }
        if (id == "sono" && est != null && est >= 50 && sono != null && sono < meta) return FalaBroto("alerta", "O estresse desta semana também está alto. Os dois aparecem juntos. Não dá para dizer que um causou o outro.")
        if (id == "estresse" && sono != null && sono < meta * 0.9) return FalaBroto("sono", "O sono da semana ficou em ${hs(sono)}, abaixo da meta de ${virgula(meta)} h.")
        if (id == "passos" && pas != null && metaP > 0 && pas < metaP * 0.6 && n7 == 0) return FalaBroto("coach", "Nesta semana também não teve treino. O movimento ficou quase todo por conta dos passos.")
        if (id == "carga") {
            val x = r.calc.carga(r.ultimoDia)
            if (x != null && x.razao > 1.3 && sono != null && sono < meta) return FalaBroto("coach", "O sono da semana está em ${hs(sono)}, abaixo da meta. Eu não subiria a carga agora.")
        }
        if (id == "treino" && n7 >= 4 && sono != null && sono < meta) return FalaBroto("coach", "Foram vários treinos e o sono ficou em ${hs(sono)}. Vale olhar a recuperação.")
        return null
    }

    private fun comBase(id: String?, pares: List<FalaBroto>): List<FalaBroto> {
        val chave = mapOf("sono" to "sleep", "passos" to "steps", "estresse" to "stress", "minutos" to "min", "calorias" to "kcal", "coracao" to "hr")[id] ?: return pares
        if (pares.isEmpty()) return pares
        val n = diasDe(chave, 0, 7)
        if (n in 1..2) {
            val primeira = pares[0]
            val dias = if (n == 1) " dia" else " dias"
            return listOf(FalaBroto(primeira.humor, primeira.texto + " Só tenho $n$dias nesta conta, então é uma leitura fraca.")) + pares.drop(1)
        }
        return pares
    }

    private fun aplicaTom(pares: List<FalaBroto>): List<FalaBroto> {
        if (r.prefs.brotoTom != "direto") return pares
        return pares.map { fala ->
            val frases = fala.texto.split(Regex("(?<=[.!])\\s+")).filter { it.isNotBlank() }
            val numero = frases.firstOrNull { it.any(Char::isDigit) }
            FalaBroto(fala.humor, (numero ?: frases.firstOrNull() ?: fala.texto).trim())
        }.take(2)
    }

    private fun falaSocial(intent: String, humor: String, reserva: String) = listOf(FalaBroto(humor, escolheBanco(intent) ?: reserva))

    private fun escolheBanco(intent: String): String? {
        val pool = (banco.porIntent[intent] ?: emptyList()).filter { !inventa(it.reply) }
        if (pool.isEmpty()) return null
        val m = memoria()
        val falas = m.optJSONObject("fala") ?: JSONObject()
        val i = ((falas.optInt(intent, -1)) + 1) % pool.size
        falas.put(intent, i)
        m.put("fala", falas)
        salvar(m)
        return interpola(pool[i].reply)
    }

    private fun interpola(texto: String): String {
        if (!texto.contains('{')) return texto
        val nome = nome().ifEmpty { "você" }
        val sono = janela("sleep", 0, 7)
        val passos = janela("steps", 0, 7)
        val nota = Regex("(\\d+) de 100").find(falaTreino().firstOrNull()?.texto.orEmpty())?.groupValues?.get(1) ?: "—"
        return texto.replace("{nome}", nome)
            .replace("{sono}", if (sono == null) "—" else hs(sono))
            .replace("{passos}", if (passos == null) "—" else f(passos, 0))
            .replace("{readiness}", nota)
            .replace("{hora}", LocalTime.now().hour.toString())
    }

    private fun melhorIntencao(t: String): Pair<String, String>? {
        var melhor: Triple<String, String, Int>? = null
        for (g in banco.gatilhos) {
            if (g.intent.endsWith("_extra")) continue
            var s = 0
            if (t == g.texto) s = 100
            else if (g.texto.length >= 6 && t.contains(g.texto)) s = 60 + min(30, g.texto.length)
            if (s > 0 && (melhor == null || s > melhor.third)) melhor = Triple(g.intent, g.mood, s)
        }
        return if (melhor != null && melhor.third >= 60) melhor.first to melhor.second else null
    }

    private fun podeDica(id: String): Boolean {
        val m = memoria()
        val dicas = m.optJSONObject("dicas") ?: JSONObject()
        val quando = dicas.optLong(id, 0L)
        if (quando > 0 && System.currentTimeMillis() - quando < 86_400_000L) return false
        dicas.put(id, System.currentTimeMillis())
        m.put("dicas", dicas)
        salvar(m)
        return true
    }

    private fun atencaoAgora(): Pair<Boolean, Int> {
        val datas = datasDeRepouso()
        var dif = 0.0
        if (datas.isNotEmpty()) {
            val v = r.calc.referencia.getValue(datas.last()).first
            if (v in 30..160) {
                val base = datas.dropLast(1).takeLast(21).map { r.calc.referencia.getValue(it).first }.filter { it in 30..160 }
                if (base.size >= 7) dif = v - base.average()
            }
        }
        val carga = r.calc.carga(r.ultimoDia)
        val subida = if (carga != null) (carga.razao - 1) * 100 else 0.0
        val m = memoria()
        val at = if (m.optBoolean("atencao")) dif >= 2 || subida >= 10 else dif >= 5 || subida >= 20
        m.put("atencao", at)
        salvar(m)
        return at to dif.roundToInt()
    }

    private data class Agora(val humor: String, val nota: String, val frase: String, val achados: List<String>, val acao: String, val data: String)

    private fun agora(): Agora? {
        val resumo = r.calc.resumo(r.ultimoDia) ?: return null
        val data = data(r.ultimoDia)?.format(DateTimeFormatter.ofPattern("d 'de' MMMM", PT)) ?: r.ultimoDia
        return Agora(resumo.humor, resumo.energia?.toString().orEmpty(), resumo.frase, resumo.achados.map { it.texto }, resumo.acao, data)
    }

    private fun compara(nome: String, chave: String, unidade: String, casas: Int, emHora: Boolean): String {
        val x = janela(chave, 0, 7) ?: return "Ainda não tenho $nome nestes 7 dias."
        fun txt(v: Double) = if (emHora) hs(v) else f(v, casas) + if (unidade.isNotEmpty()) " $unidade" else ""
        val y = janela(chave, 7, 14) ?: return "Nos últimos 7 dias, a média de $nome foi ${txt(x)}."
        val verbo = if (nome.startsWith("os ") || nome.startsWith("as ")) "ficaram" else "ficou"
        if (abs(x - y) < abs(y) * 0.03) return "Nos últimos 7 dias, $nome $verbo em ${txt(x)}, parecido com a semana anterior (${txt(y)})."
        return "Nos últimos 7 dias, $nome $verbo em ${txt(x)}, ${txt(abs(x - y))} ${if (x > y) "acima" else "abaixo"} da semana anterior (${txt(y)})."
    }

    private fun recorte(t: String, nome: String, chave: String, unidade: String, casas: Int, emHora: Boolean): String? {
        val p = when {
            Regex("\\bontem\\b").containsMatchIn(t) -> Triple(1, 2, "Ontem")
            Regex("\\bhoje\\b|\\bagora\\b").containsMatchIn(t) -> Triple(0, 1, "Hoje")
            Regex("\\bmes\\b|30 dias").containsMatchIn(t) -> Triple(0, 30, "Nos últimos 30 dias")
            else -> return null
        }
        val x = janela(chave, p.first, p.second) ?: return "${p.third} eu não tenho $nome."
        val txt = if (emHora) hs(x) else f(x, casas) + if (unidade.isNotEmpty()) " $unidade" else ""
        return "${p.third}, $nome ficou em $txt."
    }

    private fun janela(chave: String, a: Int, b: Int): Double? {
        val v = valores(chave, a, b)
        return if (v.isEmpty()) null else v.average()
    }

    private fun diasDe(chave: String, a: Int, b: Int) = valores(chave, a, b).size

    private fun valores(chave: String, a: Int, b: Int): List<Double> =
        r.serie(chave).mapNotNull { (dia, n) ->
            val g = diasAteMax(dia)
            if (g >= a && g < b && vale(chave, n)) n else null
        }

    private fun mediaBruta(chave: String, a: Int, b: Int): Double? {
        val v = r.serie(chave).mapNotNull { (dia, n) ->
            val g = diasAteMax(dia)
            if (g >= a && g < b) n else null
        }
        return if (v.isEmpty()) null else v.average()
    }

    private fun ultimoBom(chave: String): Pair<String, Double>? =
        r.serie(chave).entries.reversed().firstOrNull { vale(chave, it.value) }?.let { it.key to it.value }

    private fun vale(chave: String, n: Double): Boolean {
        val faixa = PLAUS[chave] ?: return true
        return n >= faixa.first && n <= faixa.second
    }

    private fun diasAteMax(dia: String): Long {
        val d = data(dia) ?: return Long.MAX_VALUE
        val fim = data(r.ultimoDia) ?: return Long.MAX_VALUE
        return ChronoUnit.DAYS.between(d, fim)
    }

    private fun diasEntre(a: String, b: String): Long {
        val da = data(a) ?: return 0
        val db = data(b) ?: return 0
        return ChronoUnit.DAYS.between(da, db)
    }

    private fun datasDeRepouso() = r.calc.referencia.filterValues { it.first > 0 }.keys.sorted()

    private fun ultimoRepouso(): Pair<String, Double>? {
        val dia = datasDeRepouso().lastOrNull() ?: return null
        return dia to r.calc.referencia.getValue(dia).first.toDouble()
    }

    /** A nota de sono do HTML, sem o bônus de cochilo. */
    private fun notaDoHtml(dia: String): Int? = r.calc.nota(dia)?.let { it.total - it.bonus }

    private fun treinosBrutos(): List<JSONArray> {
        val todos = r.extra.optJSONArray("w") ?: return emptyList()
        return (0 until todos.length()).mapNotNull { todos.optJSONArray(it) }.filter { !r.apagado(it.optString(0)) }
    }

    private fun humores(): List<JSONObject> {
        val lista = r.estado.optJSONObject("mente")?.optJSONArray("h") ?: return emptyList()
        return (0 until lista.length()).mapNotNull { lista.optJSONObject(it) }
    }

    private fun nome(): String {
        if (r.prefs.escondeNome) return ""
        val apelido = r.campo("apelido").trim()
        return if (r.perfil.optBoolean("usaApelido") && apelido.isNotEmpty()) apelido else r.campo("nome")
    }

    private fun metaTexto(chave: String) = virgula(r.meta(chave))

    private fun memoria() = try { JSONObject(ler().toString()) } catch (_: Exception) { JSONObject() }

    private fun salvar(m: JSONObject) = gravar(m)

    private fun respostaSono(): List<FalaBroto> {
        val dia = r.diasComNoite.lastOrNull() ?: return pensa("meu sono")
        val dicas = r.calc.dicasDoSono(dia) ?: return pensa("meu sono")
        val data = data(dia)?.format(DateTimeFormatter.ofPattern("d 'de' MMMM", PT)) ?: dia
        return if (dicas.dicas.isNotEmpty()) listOf(FalaBroto(dicas.humor, "Sobre a noite de $data:")) + dicas.dicas.map { FalaBroto(dicas.humor, "${it.titulo}: ${it.texto}") }
        else listOf(FalaBroto(dicas.humor, "A noite de $data ficou boa. Pode repetir o que funcionou."))
    }

    private fun respostaHumor(): List<FalaBroto> {
        val a = agora()
        val nomes = mapOf("calmo" to "tranquilo", "feliz" to "feliz", "sono" to "com sono", "alerta" to "atenção", "coach" to "treinador", "neutro" to "neutro")
        return listOf(
            FalaBroto("neutro", "Meu rosto acompanha o que os seus registros estão dizendo."),
            FalaBroto("alerta", "Eu fico em atenção quando os batimentos em repouso sobem ou a carga de treino cresce rápido."),
            FalaBroto("sono", "Eu fico com sono quando a noite é bem curta ou o sono está em falta."),
            FalaBroto("feliz", "Eu fico feliz quando você bate a meta de passos ou de minutos ativos."),
            FalaBroto("calmo", "Eu fico tranquilo quando o dia está dentro do que é comum para você."),
            FalaBroto("coach", "Eu viro coach quando o assunto é treino: recordes, carga e o que muda depois de um treino.")
        ) + listOfNotNull(a?.let { FalaBroto(it.humor, "Pelos registros de ${it.data}, estou ${nomes[it.humor] ?: it.humor}.") })
    }

    companion object {
        val BASE = listOf(
            ChipBroto(null, "posso treinar hoje", "Treino de hoje"),
            ChipBroto(null, "meu sono", "Meu sono"),
            ChipBroto("como", null, "Como estou?"),
            ChipBroto(null, "repouso", "Repouso"),
            ChipBroto("semana", null, "A semana")
        )

        private val DEPOIS = mapOf(
            "pronto" to listOf(ChipBroto(null, "por quê", "Por quê?"), ChipBroto(null, "meu sono", "Ver o sono"), ChipBroto(null, "minha carga", "Ver a carga")),
            "sono" to listOf(ChipBroto(null, "por quê", "Por quê?"), ChipBroto(null, "como posso melhorar meu sono", "Como melhorar?"), ChipBroto("horario", null, "Que horas dormir?")),
            "estresse" to listOf(ChipBroto(null, "por quê", "Por quê?"), ChipBroto(null, "meu sono", "E o sono?")),
            "repouso" to listOf(ChipBroto(null, "por quê", "Por quê?"), ChipBroto(null, "posso treinar hoje", "Posso treinar?")),
            "carga" to listOf(ChipBroto(null, "por quê", "Por quê?"), ChipBroto(null, "posso treinar hoje", "Posso treinar?")),
            "passos" to listOf(ChipBroto(null, "por quê", "Por quê?"), ChipBroto(null, "como posso melhorar meus passos", "Como melhorar?"), ChipBroto(null, "como foi a semana", "E a semana?")),
            "dia" to listOf(ChipBroto(null, "posso treinar hoje", "Posso treinar?"), ChipBroto(null, "meu sono", "Meu sono")),
            "semana" to listOf(ChipBroto(null, "meu sono", "Meu sono"), ChipBroto(null, "posso treinar hoje", "Posso treinar?")),
            "peso" to listOf(ChipBroto(null, "por quê", "Por quê?")),
            "treino" to listOf(ChipBroto(null, "posso treinar hoje", "Posso treinar?"), ChipBroto(null, "minha carga", "Minha carga"))
        )

        private val PRONTAS: Map<String, Pair<String, (BrotoMotor) -> List<FalaBroto>>> = mapOf(
            "quem" to ("Quem é você?" to { m -> m.pensa("quem é você") }),
            "como" to ("Como você está?" to { m -> m.pensa("como estou") }),
            "humor" to ("Seu humor muda?" to { m -> m.respostaHumor() }),
            "faz" to ("O que faz?" to { _ ->
                listOf(
                    FalaBroto("neutro", "No início, eu conto como foi o seu dia, o que eu notei e o que eu sugiro."),
                    FalaBroto("sono", "No sono, eu olho a noite e deixo até três sugestões."),
                    FalaBroto("coach", "Nos recordes, na carga e nos padrões de treino, eu entro como coach."),
                    FalaBroto("neutro", "Na conversa, você pode escrever. Eu cruzo a pergunta com o banco daqui.")
                )
            }),
            "sono" to ("Dica de sono?" to { m -> m.respostaSono() }),
            "semana" to ("Como foi a semana?" to { m -> m.pensa("como foi a semana") }),
            "recorde" to ("Meus recordes" to { m -> m.pensa("meus recordes") }),
            "carga" to ("Minha carga" to { m -> m.pensa("minha carga") }),
            "banco" to ("O que você lê?" to { m -> m.pensa("o que você lê") }),
            "funciona" to ("Como funciona?" to { _ ->
                listOf(
                    FalaBroto("neutro", "A prontidão usa sono 50%, repouso 25% e carga 25%, sempre contra a sua média."),
                    FalaBroto("neutro", "O tom acolhedor conta a frase inteira. O direto fica na frase que tem o número. Nada sai deste aparelho.")
                )
            }),
            "medico" to ("É um médico?" to { m -> m.pensa("você é médico?") }),
            "horario" to ("Que horas dormir?" to { m -> m.pensa("que horas devo dormir") })
        )

        fun abertura() = listOf(MensagemBroto(false, "Oi. Sou o Broto. Pergunta do treino, do sono ou de como você está. Eu mostro o número e, se quiser, explico a conta."))

        fun nomeDoHumor(humor: String) = when (humor) {
            "calmo" -> "Tranquilo"
            "feliz" -> "Feliz"
            "sono" -> "Com sono"
            "alerta" -> "Atenção"
            "coach" -> "Treinador"
            else -> "Neutro"
        }
    }
}

internal data class MensagemBroto(val eu: Boolean, val texto: String, val ficha: FichaBroto? = null)

private data class Rota(val id: String, val padrao: Regex, val frase: String)
private data class MetaLida(val nome: String, val valor: Double?, val meta: Double, val casas: Int)
private data class FaixaMedalha(val nome: String, val valor: Double, val alvos: List<Int>, val unidade: String)
private data class Perto(val nome: String, val falta: Double, val unidade: String, val valor: Double, val alvo: Int)

private val PLAUS = mapOf("sleep" to (0.0 to 18.0), "hr" to (30.0 to 160.0), "stress" to (0.0 to 100.0), "spo2" to (50.0 to 100.0), "fc" to (30.0 to 220.0))
private val HUM_BANCO = mapOf("atencao" to "alerta", "meditacao" to "calmo", "com_sono" to "sono", "treinador" to "coach", "feliz" to "feliz", "neutro" to "neutro", "tranquilo" to "calmo")

private val ROTAS = listOf(
    Rota("ola", Regex("^(oi+|ola+|hey|eai|e ai|salve|opa|bom dia|boa tarde|boa noite|tudo bem|td bem|como vai)"), "oi"),
    Rota("quem", Regex("quem (e )?voce|quem e vc|qual (e )?o seu nome|qual seu nome|como voce se chama|o que voce e|voce e (um |o )?broto"), "quem é você"),
    Rota("soneca", Regex("soneca|cochilo|\\bnap\\b|dormir de tarde"), "soneca"),
    Rota("profundo", Regex("sono profundo|\\brem\\b|fases do sono|ciclo do sono"), "sono profundo"),
    Rota("dor", Regex("dor muscular|dolorido|dores no corpo|dor tardia"), "dor muscular"),
    Rota("descanso", Regex("dia de descanso|dias de descanso|dia off"), "dia de descanso"),
    Rota("viagem", Regex("fuso|jet lag|\\bviagem\\b|viajando"), "viagem"),
    Rota("pausa", Regex("pausa no trabalho|tempo sentado|postura|muito tempo parado|pausa curta"), "pausa"),
    Rota("ansiedade", Regex("ansied|panico"), "ansiedade"),
    Rota("melhora", Regex("melhor|dica|como (eu )?(posso|faco|consigo)|quero (dormir|andar)|bater a meta|chegar na meta|andar mais|dormir mais|dormir melhor"), "como melhorar"),
    Rota("insonia", Regex("nao consigo dormir|insonia|acordei no meio|nao pego no sono"), "não consigo dormir"),
    Rota("cansaco", Regex("cansad|exaust|esgotad|sem energia"), "estou cansado"),
    Rota("avalia", Regex("avaliar treino|como foi (o |meu )?treino|pos treino|depois do treino"), "como foi meu treino"),
    Rota("horario", Regex("que horas.*(dorm|deit)|horario.*(dorm|deit|sono)|hora de (dorm|deit)|hora ideal"), "que horas devo dormir"),
    Rota("banco", Regex("banco|memoria|consome|consumindo|armazen|o que voce le|o que le"), "o que você lê"),
    Rota("medico", Regex("medico|diagnost|doenca|remedio"), "você é médico"),
    Rota("recorde", Regex("recorde|maior marca|meu pico|mais andei|treino mais longo"), "meus recordes"),
    Rota("carga", Regex("carga|acwr|\\bcardio\\b"), "minha carga"),
    Rota("semana", Regex("semana|7 dias|sete dias"), "como foi a semana"),
    Rota("dia", Regex("como (eu )?estou|como (foi|esta) (o |meu )?dia|^meu dia"), "como estou"),
    Rota("sono", Regex("sono|dorm"), "meu sono"),
    Rota("passos", Regex("passo|caminh"), "meus passos"),
    Rota("minutos", Regex("\\bminutos?\\b"), "minutos ativos"),
    Rota("calorias", Regex("calor"), "calorias"),
    Rota("peso", Regex("peso|balanca|\\bkg\\b"), "meu peso"),
    Rota("estresse", Regex("estress"), "meu estresse"),
    Rota("repouso", Regex("repouso|descanso"), "repouso"),
    Rota("coracao", Regex("coracao|batiment|cardiaca?|frequenc|\\bbpm\\b|\\bfc\\b"), "frequência cardíaca"),
    Rota("pronto", Regex("prontid|posso treinar|treino hoje|devo treinar"), "posso treinar hoje"),
    Rota("treino", Regex("treino|academia|corrida|muscul"), "treino"),
    Rota("conquista", Regex("conquista|medalha|emblema"), "minhas conquistas"),
    Rota("metas", Regex("\\bmetas?\\b"), "minhas metas"),
    Rota("energia", Regex("energia"), "energia")
)

private val EXPLICA = mapOf(
    "ola" to "Respondi ao cumprimento com uma fala local e, se havia um dia com registro, contei o resumo dele.",
    "quem" to "Me apresentei e disse que as falas locais não substituem uma conta.",
    "soneca" to "Falei da soneca curta e de evitar cochilo depois das 15 h.",
    "profundo" to "Falei do sono profundo e da cafeína no fim do dia.",
    "dor" to "Falei da dor muscular tardia, sem tratar isso como lesão.",
    "descanso" to "Tratei o dia de descanso como parte do treino, não como batimento em repouso.",
    "viagem" to "Falei de luz da manhã, caminhada e água em viagem.",
    "pausa" to "Sugeri levantar por dois minutos e sair da tela.",
    "ansiedade" to "Indiquei uma expiração mais longa e o CVV 188. Não é diagnóstico.",
    "insonia" to "Usei a última noite registrada e uma fala local sobre não forçar o sono.",
    "cansaco" to "Respondi ao cansaço sem transformar isso em diagnóstico.",
    "avalia" to "Olhei o último treino, a prontidão de hoje, a carga e a última noite.",
    "melhora" to "Olhei a média dos últimos 7 dias contra a sua meta e sugeri um passo só, do tamanho da diferença. Se faltam dias, a dica é fraca.",
    "conquista" to "Contei as medalhas com as mesmas faixas da tela de Conquistas e apontei a que está mais perto.",
    "metas" to "Comparei a média dos últimos 7 dias com cada meta. Abaixo significa que a média não chegou no número definido.",
    "sono" to "Comparei a média das últimas 7 noites com as 7 anteriores, e a última noite com a sua meta.",
    "passos" to "Comparei a média de passos dos últimos 7 dias com os 7 anteriores, e o último dia com a meta.",
    "estresse" to "Comparei a média de estresse dos últimos 7 dias com os 7 anteriores. A escala vai até 100.",
    "carga" to "A carga recente é a soma dos últimos 7 dias dividida pela média das quatro semanas anteriores.",
    "semana" to "Procurei a medida que mais mudou entre esta semana e a anterior.",
    "dia" to "Li o resumo do último dia com registros.",
    "repouso" to "Comparei o último batimento em repouso com a média dos dias anteriores.",
    "peso" to "Usei o último peso e, se existe, um registro de pelo menos 21 dias antes.",
    "treino" to "Contei os treinos guardados e separei os dos últimos 7 dias.",
    "pronto" to "A prontidão junta sono (50%), repouso contra a sua média de 21 dias (25%) e carga (25%). O fator limitante é o sinal com a nota mais baixa. Se falta um dado, a confiança cai e eu não trato isso como cansaço.",
    "minutos" to "Comparei a média de minutos ativos dos últimos 7 dias com os 7 anteriores.",
    "calorias" to "Comparei a média de calorias ativas dos últimos 7 dias com os 7 anteriores.",
    "coracao" to "Separei o repouso recente, contra a sua média, da média dos batimentos durante o sono. Não usei a carga.",
    "energia" to "Usei a última energia estimada, de 0 a 100.",
    "horario" to "Calculei o horário a partir da hora em que você costuma acordar e da duração de sono da sua idade.",
    "recorde" to "Procurei o maior número de passos e o treino com mais minutos."
)

private fun ehOla(t: String) =
    Regex("^(oi+|ola+|hey|eai|e ai|salve|opa|bom dia|boa tarde|boa noite|tudo bem|td bem|como vai|como voce vai|como vc vai|como voce esta|como voce ta|beleza)( broto| com voce| contigo| ai| voce| vc)?$").matches(t) ||
        Regex("^(oi+|ola+)( broto)?( tudo bem| td bem)?( com voce| contigo)?$").matches(t)

private fun inventa(s: String) = Regex("prontid\\w*\\s*\\d|\\d+\\s*bpm|\\d+\\s*%|\\d+\\s*h\\b|\\d+\\s*passos", RegexOption.IGNORE_CASE).containsMatchIn(s)

internal fun normBroto(s: String): String {
    val semAcento = Normalizer.normalize(s.lowercase(PT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    return semAcento.replace(Regex("[^\\p{L}\\p{N}\\s]"), " ").replace(Regex("\\s+"), " ").trim()
}

private fun norm(s: String) = normBroto(s)

private fun dt(dia: String) = dia.split("-").reversed().joinToString("/")

private fun hs(x: Double): String {
    val m = (abs(x) * 60).roundToInt()
    return if (m < 60) "$m min" else "${m / 60}h${(m % 60).toString().padStart(2, '0')}"
}

private fun f(x: Double, casas: Int = 0): String {
    val formato = NumberFormat.getNumberInstance(PT)
    formato.maximumFractionDigits = casas
    formato.minimumFractionDigits = casas
    return formato.format(x)
}

private fun virgula(x: Double): String {
    val texto = if (x == x.toLong().toDouble()) x.toLong().toString() else x.toString()
    return texto.replace('.', ',')
}

private fun lerBanco(json: String): BancoBroto {
    val lista = try { JSONObject(json).optJSONArray("interactions") ?: JSONArray() } catch (_: Exception) { JSONArray() }
    val itens = (0 until lista.length()).mapNotNull { i ->
        val o = lista.optJSONObject(i) ?: return@mapNotNull null
        val gatilhos = o.optJSONArray("triggers") ?: JSONArray()
        ItemBanco(o.optString("intent"), o.optString("mood"), o.optString("reply"), (0 until gatilhos.length()).map { gatilhos.optString(it) })
    }
    val gatilhos = itens.flatMap { item -> item.triggers.mapNotNull { t -> norm(t).takeIf { it.isNotEmpty() }?.let { Gatilho(item.intent, it, item.mood) } } }
    return BancoBroto(itens.groupBy { it.intent }, gatilhos, itens.size)
}
