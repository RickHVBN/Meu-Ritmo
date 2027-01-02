package com.meuritmo.app.nativo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
internal fun TelaTreino(
    registros: Registros, chave: String, voltar: () -> Unit, mudarEstado: ((JSONObject) -> Unit) -> Unit
) {
    val cores = LocalCores.current
    val treino = registros.treinos.firstOrNull { chaveDoTreino(it) == chave }
    if (treino == null) {
        Colunas { Inteira { Voltar(voltar = voltar); Aviso(t("Nenhum treino nesta data.")) } }
        return
    }
    val meta = treino.optJSONObject(5) ?: JSONObject()
    val km = meta.optDouble("km", 0.0)
    val minutos = treino.optDouble(2)
    val hr = meta.optJSONArray("hr")
    val batidas = if (hr == null) emptyList() else (0 until hr.length()).map { hr.optDouble(it) }
    val gps = registros.gps(chaveDoTreino(treino))
    val rota = meta.optJSONArray("rt")?.let { lista -> (0 until lista.length()).map { lista.optString(it) } }.orEmpty()
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(treino.optString(1))
            Texto(t("%s às %s · %s", dataCompleta(treino.optString(0)), meta.optString("at"), treino.optString(4)), Letra.apoio, cores.suave, Modifier.padding(start = 4.dp, bottom = 8.dp))
        }
        Cartao {
            Linha2(t("Duração"), t("%s min", num(minutos)))
            Linha2(t("Calorias"), "${num(Unidades.kcal(treino.optDouble(3)))} ${Unidades.uKcal}")
            if (meta.optDouble("passos") > 0) Linha2(t("Passos"), num(meta.optDouble("passos")))
            if (km > 0) {
                Linha2(t("Distância"), "${num(Unidades.km(km), 2)} ${Unidades.uKm}")
                val distancia = Unidades.km(km) ?: km
                val ritmo = if (distancia > 0.1) minutos / distancia else 0.0
                if (ritmo > 0) {
                    if (Regex("Caminhada|Corrida|Trilha").containsMatchIn(treino.optString(1))) {
                        Linha2(t("Ritmo médio"), "${ritmo.toInt()}:${"%02d".format(((ritmo % 1) * 60).roundToInt())} /${Unidades.uKm}")
                    } else Linha2(t("Velocidade média"), "${num(60 / ritmo, 1)} ${Unidades.uKm}/h")
                }
            }
            if (meta.optBoolean("est")) Paragrafo(t("Distância estimada pela rota GPS."))
        }
        if (batidas.size > 1) Cartao {
            Linha2(t("Batimento médio"), "${num(batidas.average())} bpm")
            Linha2(t("Máximo no gráfico"), "${num(batidas.max())} bpm")
            Texto(t("Batimentos"), Letra.cartao, cores.terciario)
            Linha(batidas, cores.terciario, Modifier.fillMaxWidth().height(120.dp))
        } else Aviso(t("Sem batimentos registrados neste treino."))
        if (gps.size > 1) Cartao {
            Texto(t("Mapa do percurso"), Letra.cartao, cores.terciario)
            MapaDoPercurso(gps)
        } else if (rota.size > 1) Cartao {
            Texto(t("Percurso"), Letra.cartao, cores.terciario)
            DesenhoDaRota(rota, cores.terciario)
        }
        EditorDaAcademia(registros, treino, mudarEstado)
    }
}

@Composable
private fun EditorDaAcademia(registros: Registros, treino: JSONArray, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val dia = treino.optString(0)
    val crus = run {
        val todos = registros.extra.optJSONArray("w") ?: JSONArray()
        val caminhadas = registros.estado.optJSONObject("treinoCfg")?.optBoolean("walks", false) == true
        val base = registros.extra.optJSONArray("base")?.let { b -> (0 until b.length()).map { b.optString(it) }.toSet() }.orEmpty()
        (0 until todos.length()).mapNotNull { todos.optJSONArray(it) }.filter {
            it.optString(0) == dia && !registros.apagado(dia) &&
                (caminhadas || !(it.optString(1) == "Caminhada" && DadosNativos.chaveTreino(it) !in base))
        }
    }
    if (crus.size < 2 && treino.optJSONObject(5)?.optJSONArray("parts") == null && !treino.optString(1).contains("Muscula", true) && treino.optString(1) != "Academia") return
    val cores = LocalCores.current
    val partes = treino.optJSONObject(5)?.optJSONArray("parts")
    var marcados by remember(treino) {
        mutableStateOf(
            if (partes != null) (0 until partes.length()).mapNotNull { partes.optJSONArray(it)?.let(::chaveDoTreino) }.toSet()
            else crus.filter { Regex("muscula|força|outro \\(código|^exercício$", RegexOption.IGNORE_CASE).containsMatchIn(it.optString(1)) }.map(::chaveDoTreino).toSet()
        )
    }
    val cfgNomes = registros.estado.optJSONObject("treinoCfg")
    var nomes by remember(treino) {
        mutableStateOf(crus.associate { item ->
            val chave = chaveDoTreino(item)
            chave to (cfgNomes?.optJSONObject("parte")?.optString(chave).orEmpty().ifEmpty {
                cfgNomes?.optJSONObject("nomes")?.optString(item.optString(1)).orEmpty().ifEmpty { item.optString(1) }
            })
        })
    }
    var aviso by remember { mutableStateOf("") }
    Cartao {
        Texto(t(if (partes != null) "Exercícios deste treino" else "Treino de academia"), Letra.cartao)
        Paragrafo(t("Marque os registros que fazem parte do mesmo treino e dê o nome do aparelho ou exercício."))
        crus.sortedBy { it.optJSONObject(5)?.optString("at") }.forEach { item ->
            val chave = chaveDoTreino(item)
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Texto(if (chave in marcados) "●" else "○", Letra.botao, cores.primario, Modifier.padding(8.dp))
                Texto("${item.optJSONObject(5)?.optString("at")} · ${num(item.optDouble(2))} min · ${item.optString(1)}", modifier = Modifier.weight(1f).padding(top = 8.dp))
            }
            BotaoTonal(if (chave in marcados) t("Tirar do treino") else t("Incluir no treino"), Modifier.fillMaxWidth()) {
                marcados = if (chave in marcados) marcados - chave else marcados + chave
            }
            CampoTexto(nomes[chave].orEmpty(), { nomes = nomes + (chave to it) }, t("Nome do exercício"))
        }
        if (aviso.isNotEmpty()) Texto(aviso, Letra.nota, cores.erro)
        BotaoTonal(t("Salvar como treino de academia"), Modifier.fillMaxWidth().padding(top = 8.dp), preenchido = true) {
            if (marcados.size < 2) aviso = t("Marque pelo menos dois registros.")
            else {
                mudarEstado { estado ->
                    val cfg = estado.optJSONObject("treinoCfg") ?: JSONObject()
                    val grupos = cfg.optJSONObject("grupos") ?: JSONObject()
                    val lista = grupos.optJSONArray(dia) ?: JSONArray()
                    val novo = JSONArray()
                    for (i in 0 until lista.length()) {
                        val g = lista.optJSONArray(i) ?: continue
                        val chaves = (0 until g.length()).map { g.optString(it) }
                        if (chaves.none { it in marcados }) novo.put(g)
                    }
                    novo.put(JSONArray(marcados.toList()))
                    grupos.put(dia, novo)
                    cfg.put("grupos", grupos)
                    val parte = cfg.optJSONObject("parte") ?: JSONObject()
                    nomes.forEach { (chave, nome) ->
                        val original = crus.firstOrNull { chaveDoTreino(it) == chave }?.optString(1).orEmpty()
                        if (nome.isNotBlank() && nome != original) parte.put(chave, nome.trim()) else parte.remove(chave)
                    }
                    cfg.put("parte", parte)
                    estado.put("treinoCfg", cfg)
                }
                aviso = ""
            }
        }
        if (partes != null) BotaoTonal(t("Separar"), Modifier.fillMaxWidth().padding(top = 8.dp)) {
            mudarEstado { estado ->
                val cfg = estado.optJSONObject("treinoCfg") ?: JSONObject()
                val grupos = cfg.optJSONObject("grupos") ?: JSONObject()
                grupos.put(dia, JSONArray())
                cfg.put("grupos", grupos)
                estado.put("treinoCfg", cfg)
            }
        }
    }
}

@Composable
internal fun AnaliseDosTreinos(registros: Registros, lista: List<JSONArray>, atividade: String, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val cores = LocalCores.current
    val cfg = registros.estado.optJSONObject("treinoCfg") ?: JSONObject()
    Cartao {
        Linha2(t("Treinos"), lista.size.toString())
        Linha2(t("Tempo"), "${num(lista.sumOf { it.optDouble(2) } / 60, 1)} h")
        Linha2(t("Distância"), "${num(Unidades.km(lista.sumOf { it.optJSONObject(5)?.optDouble("km") ?: 0.0 }))} ${Unidades.uKm}")
        Linha2(t("Calorias"), "${num(Unidades.kcal(lista.sumOf { it.optDouble(3) }))} ${Unidades.uKcal}")
    }
    val fim = data(registros.ultimoDia) ?: LocalDate.now()
    val meses = (11 downTo 0).map { fim.minusMonths(it.toLong()).toString().take(7) }
    val horas = meses.map { mes -> lista.filter { it.optString(0).startsWith(mes) }.sumOf { it.optDouble(2) } / 60.0 }
    Cartao {
        Texto(t("Horas nos últimos 12 meses"), Letra.cartao)
        val topo = horas.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        Row(Modifier.fillMaxWidth().height(110.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
            horas.forEachIndexed { i, h ->
                Column(Modifier.weight(1f), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height((h / topo * 84).dp.coerceAtLeast(2.dp)).background(cores.terciario, androidx.compose.foundation.shape.RoundedCornerShape(4.dp)))
                    Texto(meses[i].takeLast(2), Letra.nota, cores.suave)
                }
            }
        }
    }
    if (atividade.isEmpty()) {
        val tipos = lista.groupBy { it.optString(1) }.map { (n, l) -> n to (l.size to l.sumOf { it.optDouble(2) }) }.sortedByDescending { it.second.first }
        if (tipos.isNotEmpty()) Cartao {
            Texto(t("Por atividade"), Letra.cartao)
            tipos.forEach { (nome, par) -> Linha2(nome, "${par.first} · ${num(par.second)} min") }
        }
    }
    val crus = registros.extra.optJSONArray("w")
    val caminhadas = if (crus == null) 0 else (0 until crus.length()).count { crus.optJSONArray(it)?.optString(1) == "Caminhada" }
    val codigos = if (crus == null) emptyList() else (0 until crus.length()).mapNotNull { crus.optJSONArray(it)?.optString(1) }.filter { it.contains("código") }.distinct()
    Cartao {
        Texto(t("Ajustes dos treinos"), Letra.cartao)
        Chave(t("Juntar musculação próxima"), "", cfg.optBoolean("auto", true), androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) { ligado ->
            mudarEstado { estado ->
                val novo = estado.optJSONObject("treinoCfg") ?: JSONObject()
                novo.put("auto", ligado)
                estado.put("treinoCfg", novo)
            }
        }
        if (caminhadas > 0) Chave(t("Mostrar %d caminhadas importadas", caminhadas), "", cfg.optBoolean("walks", false), androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) { ligado ->
            mudarEstado { estado ->
                val novo = estado.optJSONObject("treinoCfg") ?: JSONObject()
                novo.put("walks", ligado)
                estado.put("treinoCfg", novo)
            }
        }
        codigos.forEach { codigo ->
            val atual = cfg.optJSONObject("nomes")?.optString(codigo).orEmpty()
            CampoTexto(atual, { nome ->
                mudarEstado { estado ->
                    val novo = estado.optJSONObject("treinoCfg") ?: JSONObject()
                    val nomes = novo.optJSONObject("nomes") ?: JSONObject()
                    if (nome.isBlank()) nomes.remove(codigo) else nomes.put(codigo, nome.trim())
                    novo.put("nomes", nomes)
                    estado.put("treinoCfg", novo)
                }
            }, codigo)
        }
    }
}

@Composable
private fun CampoTexto(valor: String, mudar: (String) -> Unit, rotulo: String) {
    val cores = LocalCores.current
    androidx.compose.foundation.text.BasicTextField(
        value = valor,
        onValueChange = mudar,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        textStyle = androidx.compose.ui.text.TextStyle(color = cores.texto),
        decorationBox = { inner ->
            androidx.compose.foundation.layout.Column {
                Texto(rotulo, Letra.nota, cores.suave)
                inner()
            }
        }
    )
}
