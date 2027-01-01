package com.meuritmo.app.nativo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Convite do Broto para calcular a meta de água, igual ao HTML. */
@Composable
internal fun ConviteDaAgua(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit, abrirCalculo: () -> Unit) {
    if (!registros.prefs.brotoAtivo) return
    val estado = registros.estado.optJSONObject("aguaBroto") ?: JSONObject()
    if (estado.optBoolean("ok") || System.currentTimeMillis() < estado.optLong("adiar")) return
    val cores = LocalCores.current
    Spacer(Modifier.height(12.dp))
    Cartao {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Broto("calmo", 72.dp)
            Column(Modifier.weight(1f)) {
                Texto(t("Quer descobrir quanta água beber por dia?"), Letra.botao)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotaoTonal(t("Quero"), preenchido = true) {
                        mudarEstado { it.put("aguaBroto", JSONObject().put("ok", true)) }
                        abrirCalculo()
                    }
                    BotaoTonal(t("Agora não")) {
                        mudarEstado { it.put("aguaBroto", JSONObject().put("adiar", System.currentTimeMillis() + 3 * 86_400_000L)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TelaHidratacao(
    registros: Registros,
    voltar: () -> Unit,
    agua: (Int) -> Unit,
    mudarEstado: ((JSONObject) -> Unit) -> Unit
) {
    val hoje = LocalDate.now()
    var dia by remember { mutableStateOf(hoje.toString()) }
    var calculo by remember { mutableStateOf(false) }
    val bebida = registros.agua(dia)
    val meta = registros.metaAgua()
    val dias = (0..6).map { hoje.minusDays(it.toLong()).toString() }
    val valores = dias.map { registros.agua(it) }
    val com = valores.filter { it > 0 }
    val media = if (com.isEmpty()) 0.0 else com.average()
    val naMeta = com.count { it >= meta }
    val humor = if (com.isEmpty()) "calmo" else if (media >= meta * 0.9) "feliz" else "calmo"
    val fala = when {
        com.isEmpty() -> t("Nenhum registro nesses dias. Que tal começar com um copo?")
        media >= meta * 0.9 -> t("Sua semana está muito boa. Siga bebendo aos poucos.")
        else -> t("Dá para melhorar um pouco. Deixe uma garrafa por perto.")
    }
    Voltar(texto = t("Nutrição"), voltar = voltar)
    Spacer(Modifier.height(8.dp))
    Titulo(t("Hidratação"))
    Cartao {
        Texto("${num(bebida.toDouble())} ml", Letra(36f, 44f, 800))
        Texto(t("de %s ml", num(meta.toDouble())), Letra.apoio, LocalCores.current.suave)
        if (bebida >= meta) Texto(t("Meta batida"), Letra.botao, LocalCores.current.bom, Modifier.padding(top = 6.dp))
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotaoTonal("+200 ml", Modifier.weight(1f)) { agua(200) }
            BotaoTonal("+500 ml", Modifier.weight(1f)) { agua(500) }
        }
    }
    Spacer(Modifier.height(12.dp))
    if (registros.prefs.brotoAtivo) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(corDoBroto(humor)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Broto(humor, 84.dp, descricao = fala)
            Texto(fala, Letra(16f, 22f, 700), Color.White, Modifier.padding(top = 8.dp), alinhar = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            BotaoTonal(t("Calcular minha meta")) { calculo = true }
        }
        Spacer(Modifier.height(12.dp))
        CartaoDaSemanaDeAgua(registros, agua, calculo = { calculo = true })
        Spacer(Modifier.height(12.dp))
    }
    Cartao {
        Texto(t("7 dias"), Letra.cartao)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("${com.size}/7" to t("com registro"), num(media) to t("ml em média"), naMeta.toString() to t("na meta")).forEach { (valor, rotulo) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Texto(valor, Letra(22f, 28f, 800))
                    Texto(rotulo, Letra.nota, LocalCores.current.suave)
                }
            }
        }
        Texto(t("Dia"), Letra.nota, LocalCores.current.suave, Modifier.padding(top = 12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            dias.reversed().forEach { d ->
                val marcado = d == dia
                Texto(
                    d.takeLast(2),
                    Letra.botao,
                    if (marcado) Color.White else LocalCores.current.texto,
                    Modifier.clip(RoundedCornerShape(999.dp)).background(if (marcado) LocalCores.current.primario else LocalCores.current.alto)
                        .clickable { dia = d }.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Aviso(t("Exagerar também faz mal. Quem tem doença renal ou cardíaca deve seguir o limite indicado pelo médico."))
    if (calculo) {
        Spacer(Modifier.height(12.dp))
        CalculoDaAgua(registros, mudarEstado) { calculo = false }
    }
}

/** O cartão de semana que o HTML guarda em brotoAgua. */
@Composable
private fun CartaoDaSemanaDeAgua(registros: Registros, agua: (Int) -> Unit, calculo: () -> Unit) {
    val hoje = LocalDate.now()
    val meta = registros.metaAgua()
    val dias = (0..6).map { registros.agua(hoje.minusDays(it.toLong()).toString()) }
    val com = dias.filter { it > 0 }
    val media = if (com.isEmpty()) 0.0 else com.average()
    val naMeta = com.count { it >= meta }
    val humor = if (com.isEmpty()) "calmo" else if (media >= meta * 0.9) "feliz" else "calmo"
    val fala = when {
        com.isEmpty() -> t("Ainda não tenho registro seu nesta semana. Que tal começar com um copo agora?")
        media >= meta * 0.9 -> t("Sua semana está muito boa. Continue bebendo aos poucos ao longo do dia.")
        else -> t("Dá para melhorar um pouco. Deixe uma garrafa por perto e beba ao longo do dia.")
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Color(0xFF1C5FA8)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Broto(humor, 112.dp, descricao = fala)
        Texto(fala, Letra(16f, 22f, 700), Color.White, Modifier.padding(top = 12.dp), alinhar = androidx.compose.ui.text.style.TextAlign.Center)
        if (com.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("${com.size}/7" to t("dias com registro"), num(media) to t("ml em média"), naMeta.toString() to t(if (naMeta == 1) "dia na meta" else "dias na meta")).forEach { (v, r) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Texto(v, Letra(20f, 24f, 800), Color.White)
                        Texto(r, Letra.nota, Color.White.copy(alpha = 0.84f))
                    }
                }
            }
        }
        Texto(
            t("Água é a melhor escolha. Distribua ao longo do dia, aumente no calor e no treino, e evite beber muito de uma vez."),
            Letra.apoio, Color.White, Modifier.padding(top = 12.dp), alinhar = androidx.compose.ui.text.style.TextAlign.Center
        )
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (com.isEmpty()) BotaoTonal(t("Registrar 200 ml")) { agua(200) }
            BotaoTonal(t("Calcular minha meta")) { calculo() }
        }
    }
}

@Composable
internal fun CalculoDaAgua(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit, fechar: () -> Unit) {
    val hoje = LocalDate.now().toString()
    val pesoInicial = registros.serie("weight").entries.lastOrNull()?.value ?: 70.0
    val idadeInicial = registros.idade() ?: 30
    var peso by remember { mutableStateOf(pesoInicial.toString().replace('.', ',')) }
    var idade by remember { mutableStateOf(idadeInicial.toString()) }
    var minutos by remember { mutableIntStateOf(30) }
    var calor by remember { mutableStateOf(false) }
    var saude by remember { mutableStateOf(false) }
    val pesoN = peso.replace(',', '.').toDoubleOrNull()
    val idadeN = idade.toIntOrNull()
    val motivo = when {
        saude -> t("Nesse caso, a quantidade certa deve ser definida pelo seu médico. Não vou sugerir uma meta.")
        pesoN == null || pesoN < 30 || pesoN > 300 -> t("Informe um peso entre 30 e 300 kg.")
        idadeN == null || idadeN < 14 -> t("Para menores de 14 anos, fale com o pediatra.")
        else -> ""
    }
    val conta = if (motivo.isEmpty() && pesoN != null && idadeN != null) calculaAgua(registros, pesoN, idadeN, minutos, calor) else null
    Cartao {
        Texto(t("Sua água do dia"), Letra.cartao)
        CampoNumero(t("Peso (kg)"), peso) { peso = it }
        CampoNumero(t("Idade"), idade) { idade = it }
        Texto(t("Exercício por dia"), Letra.apoio, LocalCores.current.suave, Modifier.padding(top = 10.dp))
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "Nada", 30 to "30 min", 60 to "1 h", 90 to "1 h 30").forEach { (m, rotulo) ->
                val marcado = minutos == m
                Texto(
                    t(rotulo), Letra.botao, if (marcado) Color.White else LocalCores.current.texto,
                    Modifier.clip(RoundedCornerShape(999.dp)).background(if (marcado) LocalCores.current.primario else LocalCores.current.alto)
                        .clickable { minutos = m }.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
        Texto(
            t(if (calor) "Faz muito calor onde passo o dia ✓" else "Faz muito calor onde passo o dia"),
            Letra.corpo, modifier = Modifier.padding(top = 10.dp).clickable { calor = !calor }.padding(vertical = 6.dp)
        )
        Texto(
            t(if (saude) "Tenho doença nos rins, coração ou fígado, estou grávida ou amamentando ✓" else "Tenho doença nos rins, coração ou fígado, estou grávida ou amamentando"),
            Letra.corpo, modifier = Modifier.clickable { saude = !saude }.padding(vertical = 6.dp)
        )
        if (motivo.isNotEmpty()) Texto(motivo, Letra.apoio, LocalCores.current.suave, Modifier.padding(top = 8.dp))
        if (conta != null) {
            Texto("${num(conta.total.toDouble())} ml", Letra(28f, 34f, 800), modifier = Modifier.padding(top = 8.dp))
            Texto(t("cerca de %d copos de 200 ml", conta.total / 200), Letra.apoio, LocalCores.current.suave)
            val extra = buildString {
                append(t("Base %s ml", num(conta.base.toDouble())))
                if (conta.treino > 0) append(t(" + treino %s ml", num(conta.treino.toDouble())))
                if (conta.extra > 0) append(t(" + calor %s ml", num(conta.extra.toDouble())))
            }
            Texto(extra, Letra.nota, LocalCores.current.suave)
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotaoTonal(t("Fechar"), Modifier.weight(1f), onClick = fechar)
            if (conta != null) BotaoTonal(t("Usar como meta"), Modifier.weight(1f), preenchido = true) {
                mudarEstado { e ->
                    val agua = e.optJSONObject("agua") ?: JSONObject().put("d", JSONObject())
                    agua.put("meta", conta.total)
                    e.put("agua", agua)
                    e.put("aguaBroto", JSONObject().put("ok", true))
                }
                fechar()
            }
        }
    }
}

private data class ContaAgua(val base: Int, val treino: Int, val extra: Int, val total: Int)

private fun calculaAgua(registros: Registros, peso: Double, idade: Int, minutos: Int, calor: Boolean): ContaAgua {
    val altura = registros.altura() ?: 170.0
    val h = altura / 100
    val ideal = 25 * h * h
    val usado = if (peso / (h * h) >= 30) ideal + 0.25 * (peso - ideal) else peso
    val fator = if (idade <= 55) 35 else if (idade <= 65) 30 else 25
    val bruto = usado * fator
    val faixa = if (registros.feminino()) 1600 to 2200 else 2000 to 3000
    val base = ((min(faixa.second.toDouble(), max(faixa.first.toDouble(), bruto)) / 100).roundToInt()) * 100
    val treino = ((minutos / 60.0 * 500) / 100).roundToInt() * 100
    val extra = if (calor) 500 else 0
    return ContaAgua(base, treino, extra, min(4500, base + treino + extra))
}

@Composable
private fun CampoNumero(rotulo: String, valor: String, mudar: (String) -> Unit) {
    val cores = LocalCores.current
    Column(Modifier.padding(top = 8.dp)) {
        Texto(rotulo, Letra.nota, cores.suave)
        BasicTextField(
            valor, mudar,
            Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(cores.alto).padding(horizontal = 14.dp, vertical = 12.dp),
            singleLine = true,
            textStyle = Letra.corpo.estilo().copy(color = cores.texto),
            cursorBrush = SolidColor(cores.primario),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )
    }
}
