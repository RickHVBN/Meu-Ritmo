package com.meuritmo.app.nativo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/** Os ajustes que a versão em HTML guarda e que passam pelo arquivo "estado". */
internal class Preferencias(private val estado: JSONObject) {
    private fun grupo(nome: String) = estado.optJSONObject(nome) ?: JSONObject()
    private fun texto(nome: String, padrao: String) = (estado.opt(nome) as? String)?.trim('"')?.ifEmpty { padrao } ?: padrao

    private val broto = grupo("brotoCfg")
    val brotoAtivo = broto.optBoolean("ativo", true)
    private fun broto(chave: String) = brotoAtivo && broto.optBoolean(chave, true)
    val brotoDia get() = broto("dia")
    val brotoSono get() = broto("sono")
    val brotoTendencias get() = broto("tend")
    val brotoRecordes get() = broto("rec")
    val brotoSemana get() = broto("sem")
    val brotoFala get() = broto("fala")
    val brotoAnima = broto.optBoolean("anima", true)
    val brotoTom = if (broto.optString("tom") == "direto") "direto" else "acolhedor"
    fun brotoMarcado(chave: String) = broto.optBoolean(chave, true)

    private val visual = grupo("visual")
    val tema = visual.optString("tema", "auto").ifEmpty { "auto" }
    val tamanhoTela = visual.optDouble("texto", 1.0).toFloat().coerceIn(1f, 1.2f)
    val ocultaPeso = visual.optBoolean("oculta", false)
    val gestoVoltar = visual.opt("gesto")?.toString() != "false"
    val fonte = (estado.opt("fonte")?.toString()?.toIntOrNull() ?: 100).coerceIn(90, 115)

    val animacoes = texto("anim", "auto")
    private val fisicaJson = grupo("fisica")
    val fisicaTipo = fisicaJson.optString("esq", "exp").ifEmpty { "exp" }
    val fisicaZ = fisicaJson.optDouble("z", 1.0).toFloat()
    val fisicaK = fisicaJson.optDouble("k", 1.0).toFloat()

    val barra = texto("barra", "icones")
    val escondeBarra = estado.opt("navEsconde")?.toString() != "0"

    private val recup = grupo("recup")
    val noiteInicio = recup.optInt("ini", 18)
    val noiteFim = recup.optInt("fim", 10)
    val alertaAlto = recup.optInt("alta", 120)
    val alertaBaixo = recup.optInt("baixa", 50)

    val favorita = texto("fav", "Todas")

    private val unid = grupo("unid")
    val distancia = unid.optString("dist", "km").ifEmpty { "km" }
    val peso = unid.optString("peso", "kg").ifEmpty { "kg" }
    val energia = unid.optString("energia", "kcal").ifEmpty { "kcal" }

    private val priv = grupo("priv")
    val borraNumeros = priv.optBoolean("num", false)
    val escondeNome = priv.optBoolean("nome", false)
    val borraFora = priv.optBoolean("fora", false)
    val borraFoto = priv.optBoolean("foto", false)
    fun privado(chave: String) = priv.optBoolean(chave, false)
}

/** Conversões de exibição da tela Unidades de medida, as mesmas do HTML. */
internal object Unidades {
    var distancia by mutableStateOf("km")
    var peso by mutableStateOf("kg")
    var energia by mutableStateOf("kcal")

    fun km(v: Double?) = v?.let { if (distancia == "mi") it * 0.621371 else it }
    fun kg(v: Double?) = v?.let { if (peso == "lb") it * 2.204623 else it }
    fun kcal(v: Double?) = v?.let { if (energia == "kJ") it * 4.184 else it }
    val uKm get() = if (distancia == "mi") "mi" else "km"
    val uKg get() = if (peso == "lb") "lb" else "kg"
    val uKcal get() = if (energia == "kJ") "kJ" else "kcal"
}
