package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.time.LocalDate

@Composable
internal fun TelaComposicao(
    registros: Registros, dia: String, mudarDia: (String) -> Unit, voltar: () -> Unit, ir: (String) -> Unit,
    mudarEstado: ((JSONObject) -> Unit) -> Unit
) {
    val cores = LocalCores.current
    val serie = registros.serie("weight").headMap(dia, true)
    val ultimo = serie.entries.lastOrNull()
    val anterior = serie.entries.toList().dropLast(1).lastOrNull()
    var dataPeso by remember { mutableStateOf(LocalDate.now().toString()) }
    var kgTexto by remember { mutableStateOf("") }
    var aviso by remember { mutableStateOf("") }
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Composição corporal"))
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
            BotaoHistorico { ir("historico/weight") }
        }
        if (ultimo == null) Aviso(t("Sem peso registrado até esta data."))
        else {
            val kg = ultimo.value
            val imc = registros.imc(kg)
            Cartao {
                Texto("${num(Unidades.kg(kg), 1)} ${Unidades.uKg}", Letra.numero(44f))
                if (anterior != null) {
                    val dif = Unidades.kg(kg - anterior.value) ?: 0.0
                    Texto(t("%s desde %s", "${if (dif > 0) "+" else ""}${num(dif, 1)} ${Unidades.uKg}", dataCompleta(anterior.key)), Letra.apoio, cores.suave)
                }
                Texto(t("Medido em %s", dataCompleta(ultimo.key)), Letra.apoio, cores.suave)
                if (imc != null) {
                    Linha2(t("IMC"), num(imc, 1))
                    val adulto = registros.idade(data(ultimo.key) ?: LocalDate.now())?.let { it in 20..59 } == true
                    if (adulto) Texto(
                        t(when {
                            imc < 18.5 -> "Baixo"
                            imc < 25 -> "Adequado"
                            imc < 30 -> "Sobrepeso"
                            else -> "Obesidade"
                        }),
                        Letra.botao
                    )
                }
            }
            val altura = registros.altura()?.div(100.0)
            if (imc != null && altura != null && altura > 0) Cartao {
                Texto(t("Peso"), Letra.cartao)
                Texto("${num(Unidades.kg(kg), 1)} ${Unidades.uKg}", Letra.numero(28f))
                BarraDaFaixa(kg, 18.5 * altura * altura, 24.9 * altura * altura, 15 * altura * altura, 35 * altura * altura)
                Texto(t("IMC"), Letra.cartao, modifier = Modifier.padding(top = 12.dp))
                Texto(num(imc, 1), Letra.numero(28f))
                BarraDaFaixa(imc, 18.5, 24.9, 15.0, 35.0)
                SaibaMais(t("Saiba mais")) {
                    Paragrafo(t("Verde: adequado para adultos de 20 a 59 anos (IMC de 18,5 a 24,9). Para %s m, isso equivale a %s a %s kg.", num(altura, 2), num(18.5 * altura * altura, 1), num(24.9 * altura * altura, 1)))
                    Paragrafo(t("O IMC é uma triagem: não separa músculo de gordura e não é diagnóstico. Cintura e percentual de gordura completam a avaliação."))
                }
            }
            Cartao {
                Texto(t("Peso nos últimos 7 dias"), Letra.cartao)
                val dias = seteDias(dia)
                val valores = dias.map { registros.valor("weight", it) }
                if (valores.all { it == null }) Texto(t("Sem registros neste período."), Letra.nota, cores.suave)
                else Linha(valores.map { it ?: valores.filterNotNull().average() }, cores.terciario, Modifier.fillMaxWidth().padding(top = 8.dp).height(72.dp))
                dias.forEachIndexed { i, d -> if (valores[i] != null) Linha2(dataMedia(d), "${num(Unidades.kg(valores[i]), 1)} ${Unidades.uKg}") }
            }
        }
        Cartao {
            Texto(t("Inserir dados"), Letra.cartao)
            CampoTexto(dataPeso, { dataPeso = it }, t("Data"))
            CampoTexto(kgTexto, { kgTexto = it }, t("Peso (kg)"), KeyboardOptions(keyboardType = KeyboardType.Decimal))
            if (aviso.isNotEmpty()) Texto(aviso, Letra.nota, cores.erro)
            BotaoTonal(t("Salvar"), Modifier.padding(top = 8.dp), preenchido = true) {
                val kg = kgTexto.replace(',', '.').toDoubleOrNull()
                val dataOk = runCatching { LocalDate.parse(dataPeso) }.getOrNull()?.let { !it.isAfter(LocalDate.now()) } == true
                if (!dataOk || kg == null || kg < 20 || kg > 350) aviso = t("Informe a data e um peso entre 20 e 350 kg.")
                else {
                    mudarEstado { estado ->
                        val pesos = estado.optJSONObject("pesos") ?: JSONObject()
                        pesos.put(dataPeso, Math.round(kg * 10) / 10.0)
                        estado.put("pesos", pesos)
                    }
                    mudarDia(dataPeso)
                    aviso = ""
                    kgTexto = ""
                }
            }
            if (registros.pesoManual(dia) != null) BotaoTonal(t("Apagar o registro manual deste dia"), Modifier.padding(top = 8.dp)) {
                mudarEstado { estado ->
                    val pesos = estado.optJSONObject("pesos") ?: JSONObject()
                    pesos.remove(dia)
                    estado.put("pesos", pesos)
                }
            }
        }
    }
}

@Composable
private fun BarraDaFaixa(valor: Double, baixo: Double, alto: Double, minimo: Double, maximo: Double) {
    val cores = LocalCores.current
    fun p(v: Double) = ((v - minimo) / (maximo - minimo)).toFloat().coerceIn(0f, 1f)
    Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(16.dp)) {
        drawRoundRect(cores.linha, cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f))
        val x0 = size.width * p(baixo)
        val x1 = size.width * p(alto)
        drawRect(androidx.compose.ui.graphics.Color(0xFF2EA043), androidx.compose.ui.geometry.Offset(x0, 0f), androidx.compose.ui.geometry.Size((x1 - x0).coerceAtLeast(2f), size.height))
        val x = size.width * p(valor)
        drawRect(cores.texto, androidx.compose.ui.geometry.Offset(x - 2f, -2f), androidx.compose.ui.geometry.Size(4f, size.height + 4f))
    }
    Box(Modifier.fillMaxWidth()) {
        Texto(num(baixo, 1), Letra.nota, cores.suave)
        Texto(num(alto, 1), Letra.nota, cores.suave, Modifier.align(androidx.compose.ui.Alignment.CenterEnd))
    }
}

@Composable
private fun CampoTexto(valor: String, mudar: (String) -> Unit, rotulo: String, teclado: KeyboardOptions = KeyboardOptions.Default) {
    val cores = LocalCores.current
    androidx.compose.foundation.text.BasicTextField(
        value = valor,
        onValueChange = mudar,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        keyboardOptions = teclado,
        textStyle = androidx.compose.ui.text.TextStyle(color = cores.texto),
        decorationBox = { inner ->
            androidx.compose.foundation.layout.Column {
                Texto(rotulo, Letra.nota, cores.suave)
                inner()
            }
        }
    )
}
