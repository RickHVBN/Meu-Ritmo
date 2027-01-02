package com.meuritmo.app.nativo

import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.roundToInt

internal fun Registros.perfilDoEstado(mudar: (JSONObject) -> Unit): (JSONObject) -> Unit = { estado ->
    val p = estado.optJSONObject("perfil") ?: JSONObject()
    mudar(p)
    estado.put("perfil", p)
}

@Composable
private fun Avatar(registros: Registros, forma: FormaM3, foto: ByteArray?, aoTocar: (() -> Unit)? = null) {
    val cores = LocalCores.current
    val nome = registros.campo("nome")
    val imagem = remember(foto) { foto?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) } }
    val rotulo = t(if (foto == null) "Adicionar foto" else "Trocar foto")
    Box(
        Modifier.size(136.dp).then(
            if (aoTocar != null) Modifier.clickable(onClick = aoTocar).semantics { contentDescription = rotulo } else Modifier
        )
    ) {
        if (imagem != null) Image(
            imagem.asImageBitmap(), contentDescription = t("Foto do perfil"),
            modifier = Modifier.fillMaxSize().clip(formaComoRecorte(forma)).then(
                if (registros.prefs.borraFoto) Modifier.blur(18.dp) else Modifier
            ), contentScale = ContentScale.Crop
        ) else {
            Forma(forma, cores.primario, Modifier.fillMaxSize())
            Texto(nome.take(1).uppercase().ifEmpty { "?" }, Letra(57f, 64f, 800), cores.sobrePrimario, Modifier.align(Alignment.Center))
        }
        if (aoTocar != null) Box(
            Modifier.align(Alignment.BottomEnd).size(44.dp).clip(RoundedCornerShape(16.dp))
                .background(cores.primario).border(4.dp, cores.recipiente, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) { Simbolo(Simbolos.FOTO, cores.sobrePrimario, 22.dp) }
    }
}

@Composable
private fun TopoDoPerfil(registros: Registros, editar: (() -> Unit)?, foto: ByteArray? = null, aoFoto: (() -> Unit)? = null) {
    val cores = LocalCores.current
    val nome = registros.campo("nome")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp, 32.dp, 20.dp, 20.dp)).background(cores.recipiente)
            .padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Avatar(registros, FormaM3.Cookie9, foto, aoFoto)
        Texto(nome.ifBlank { "–" }, Letra(32f, 37f, 850), modifier = Modifier.padding(top = 14.dp), alinhar = TextAlign.Center)
        registros.idade()?.let { Texto(t("%d anos", it), Letra(14f, 20f, 400)) }
        if (editar != null) BotaoTonal(t("Editar"), Modifier.padding(top = 12.dp), simbolo = Simbolos.EDIT, preenchido = true, onClick = editar)
    }
}

@Composable
internal fun Perfil(registros: Registros, dados: DadosNativos, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val foto = dados.foto()
    val medalhas = remember(registros) { registros.calc.medalhas() }
    val feitas = medalhas.sumOf { m -> m.alvos.count { m.valor >= it } }
    val total = medalhas.sumOf { it.alvos.size }
    val exames = marcadores(registros)
    val fora = exames.count { it.situacao == "baixo" || it.situacao == "alto" }
    Colunas {
        Inteira { Titulo(t("Perfil pessoal"), Simbolos.PESSOA) }
        Bloco {
            TopoDoPerfil(registros, { ir("pessoais") }, foto)
            Espaco(8.dp)
            val peso = registros.ultimos("weight", registros.ultimoDia, 1).lastOrNull()
            val imc = peso?.let { registros.imc(it.second) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Dado(t("Peso"), num(Unidades.kg(peso?.second), 1), Unidades.uKg, peso?.let { diaMes(it.first) } ?: t("sem registro"), RoundedCornerShape(12.dp, 12.dp, 12.dp, 28.dp), Modifier.weight(1f))
                Dado(t("Altura"), num(registros.altura()), "cm", t("informada"), RoundedCornerShape(12.dp), Modifier.weight(1f))
                Dado(t("IMC"), num(imc, 1), "", "kg/m²", RoundedCornerShape(12.dp, 12.dp, 28.dp, 12.dp), Modifier.weight(1f))
            }
        }
        Cartao(cor = cores.tingido(cores.primario, 0.2f), abrir = { ir("conquistas") }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SeloDeForma(FormaM3.Cookie9, cores.primario, 56.dp) { Simbolo(Simbolos.STAR, cores.sobrePrimario, 26.dp) }
                Column(Modifier.weight(1f)) {
                    Texto(t("Conquistas"), Letra.cartao)
                    Texto(t("%d de %d medalhas", feitas, total), Letra.apoio, cores.suave)
                    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(cores.linha)) {
                        Box(Modifier.fillMaxWidth(if (total > 0) feitas.toFloat() / total else 0f).fillMaxHeight().background(cores.primario))
                    }
                }
                Simbolo(Simbolos.CHEVRON_RIGHT, cores.suave, 24.dp)
            }
        }
        Cartao(cor = cores.tingido(cores.primario, 0.2f), abrir = { ir("exames") }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SeloDeForma(FormaM3.Cookie9, cores.primario, 56.dp) { Simbolo(Simbolos.DESCRIPTION, cores.sobrePrimario, 26.dp) }
                Column(Modifier.weight(1f)) {
                    Texto(t("Exames"), Letra.cartao)
                    Texto(
                        if (exames.isEmpty()) t("Nenhum exame registrado") else t("%d marcadores, %d fora da referência", exames.size, fora),
                        Letra.apoio, cores.suave
                    )
                }
                Simbolo(Simbolos.CHEVRON_RIGHT, cores.suave, 24.dp)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ItemLista(Simbolos.FAVORITE, cores.recipiente, t("Informações de saúde"), t("Tipo sanguíneo, alergias, hábitos e contato"), cantoDeGrupo(0, 2, 28.dp, 4.dp)) { ir("saude") }
            ItemLista(Simbolos.MONITOR_HEART, cores.recipiente, t("Perfil corporal"), t("Coração e metabolismo"), cantoDeGrupo(1, 2, 28.dp, 4.dp)) { ir("cfg/corpo") }
        }
    }
}

@Composable
private fun Dado(nome: String, valor: String, unidade: String, apoio: String, forma: RoundedCornerShape, modifier: Modifier) {
    val cores = LocalCores.current
    Column(modifier.clip(forma).background(cores.primario.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 14.dp)) {
        Texto(nome, Letra(12f, 20f, 400), linhas = 1)
        Texto(
            buildAnnotatedString {
                append(valor)
                withStyle(SpanStyle(fontSize = 12.sp)) { append(" $unidade") }
            },
            Letra(22f, 26f, 700)
        )
        Texto(apoio, Letra(12f, 20f, 400), linhas = 1)
    }
}

@Composable
internal fun TelaPessoais(registros: Registros, dados: DadosNativos, sistema: Sistema, voltar: () -> Unit, mudarEstado: ((JSONObject) -> Unit) -> Unit, aoAtualizar: () -> Unit) {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    var foto by remember { mutableStateOf(dados.foto()) }
    fun gravar(chave: String, valor: Any) = mudarEstado(registros.perfilDoEstado { it.put(chave, valor) })
    fun escolherFoto() = sistema.escolherArquivo(arrayOf("image/*")) { uri, _ ->
        if (uri == null) return@escolherArquivo
        val bytes = fotoQuadrada(contexto, uri)
        if (bytes == null) {
            Toast.makeText(contexto, t("Não consegui abrir essa imagem."), Toast.LENGTH_SHORT).show()
            return@escolherArquivo
        }
        dados.gravarFoto(bytes)
        foto = bytes
        aoAtualizar()
    }
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Dados pessoais"))
        }
        Bloco {
            TopoDoPerfil(registros, null, foto, ::escolherFoto)
            if (foto != null) Texto(t("Remover foto"), Letra.botao, cores.primario, Modifier.clickable {
                dados.apagarFoto()
                foto = null
                aoAtualizar()
            }.padding(12.dp), alinhar = TextAlign.Center)
        }
        Bloco {
            Secao(t("Identificação"))
            Cartao {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Campo(t("Nome"), registros.campo("nome"), t("Seu primeiro nome."), t("Seu nome")) { gravar("nome", it) }
                    Campo(t("Sobrenome"), registros.campo("sobrenome"), t("Aparece no cartão de emergência."), t("Seu sobrenome")) { gravar("sobrenome", it) }
                    Campo(t("Apelido (opcional)"), registros.campo("apelido"), t("Um jeito mais curto de te chamar."), t("Ex.: Rique")) { gravar("apelido", it) }
                    val temApelido = registros.campo("apelido").isNotBlank()
                    Chave(
                        t("Broto me chama pelo apelido"),
                        t(if (temApelido) "Vale para as falas e saudações." else "Digite um apelido para ativar."),
                        registros.perfil.optBoolean("usaApelido") && temApelido, RoundedCornerShape(16.dp), ativa = temApelido
                    ) { gravar("usaApelido", it) }
                }
            }
        }
        Bloco {
            Secao(t("Corpo"))
            Cartao {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Texto(t("Data de nascimento"), Letra.botao)
                    Texto(t("Usada para calcular a idade."), Letra.nota, cores.suave)
                    val nasc = data(registros.campo("nasc"))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cores.alto).clickable {
                            val inicio = nasc ?: LocalDate.of(1990, 1, 1)
                            DatePickerDialog(contexto, { _, a, m, d -> gravar("nasc", LocalDate.of(a, m + 1, d).toString()) }, inicio.year, inicio.monthValue - 1, inicio.dayOfMonth)
                                .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
                        }.padding(16.dp)
                    ) {
                        Texto(nasc?.let { dataCompleta(it.toString()) } ?: t("Não informado"), modifier = Modifier.weight(1f))
                        Simbolo(Simbolos.AGENDA, cores.primario, 20.dp)
                    }
                    Campo(t("Altura (cm)"), registros.campo("altura"), t("Em centímetros."), t("Ex.: 173"), KeyboardType.Number) { v ->
                        if (v.isEmpty() || v.toIntOrNull() in 50..250) gravar("altura", v)
                    }
                    Texto(t("Sexo biológico"), Letra.botao)
                    val sexos = listOf("Masculino", "Feminino")
                    Segmento(sexos.map { t(it) }, sexos.indexOf(registros.campo("sexo"))) { gravar("sexo", sexos[it]) }
                    Paragrafo(t("As alterações ficam salvas neste aparelho."))
                }
            }
        }
    }
}

@Composable
internal fun TelaConquistas(registros: Registros, voltar: () -> Unit) {
    val cores = LocalCores.current
    val medalhas = remember(registros) { registros.calc.medalhas() }
    val feitas = medalhas.sumOf { m -> m.alvos.count { m.valor >= it } }
    val total = medalhas.sumOf { it.alvos.size }
    val icones = listOf(Simbolos.FOOTPRINT, Simbolos.BOLT, Simbolos.LOCAL_FIRE_DEPARTMENT, Simbolos.HALTERE, Simbolos.AIR, Simbolos.SONO)
    val proxima = medalhas.mapNotNull { m -> m.alvos.firstOrNull { m.valor < it }?.let { m to it } }.maxByOrNull { it.first.valor / it.second }
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Conquistas"))
        }
        Bloco {
            Cartao(cor = cores.recipiente, forma = RoundedCornerShape(32.dp, 32.dp, 12.dp, 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    SeloDeForma(FormaM3.Cookie9, cores.primario, 88.dp) { Texto(feitas.toString(), Letra.numero(32f), cores.sobrePrimario) }
                    Column(Modifier.weight(1f)) {
                        Texto(t("de %d medalhas", total), Letra.cartao)
                        Onda(if (total > 0) feitas.toFloat() / total else 0f, cores.primario)
                    }
                }
            }
            if (proxima != null) {
                Espaco(3.dp)
                val (m, alvo) = proxima
                Cartao(cor = cores.primario, forma = RoundedCornerShape(12.dp, 12.dp, 32.dp, 32.dp)) {
                    Texto(t("Mais perto de conquistar"), Letra.nota, cores.sobrePrimario)
                    Texto(t(m.nome), Letra.cartao, cores.sobrePrimario)
                    Texto(t("Faltam %s %s para %s", valorDaMedalha(m, kotlin.math.ceil(alvo - m.valor)), unidadeDaMedalha(m), valorDaMedalha(m, alvo.toDouble())), Letra.apoio, cores.sobrePrimario)
                }
            }
        }
        medalhas.forEachIndexed { i, m ->
            Cartao {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(44.dp).background(cores.recipiente, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        Simbolo(icones[i], cores.sobreRecipiente, 22.dp)
                    }
                    Column {
                        Texto(t(m.nome), Letra.botao)
                        Texto("${valorDaMedalha(m, m.valor)} ${unidadeDaMedalha(m)}", Letra(18f, 24f, 800))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    m.alvos.forEach { a ->
                        val ok = m.valor >= a
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            SeloDeForma(FormaM3.Cookie9, if (ok) cores.primario else cores.alto, 40.dp) {
                                Texto(if (ok) "★" else "☆", Letra(18f, 20f, 700), if (ok) cores.sobrePrimario else cores.suave)
                            }
                            Texto(valorDaMedalha(m, a.toDouble()), Letra(11f, 16f, 600))
                        }
                    }
                }
                val alvo = m.alvos.firstOrNull { m.valor < it }
                if (alvo != null) {
                    Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(cores.linha)) {
                        Box(Modifier.fillMaxWidth((m.valor / alvo).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(cores.primario))
                    }
                    Texto(t("Faltam %s para a próxima", valorDaMedalha(m, kotlin.math.ceil(alvo - m.valor))), Letra.nota, cores.suave, Modifier.padding(top = 4.dp))
                } else Texto(t("Todas conquistadas"), Letra.nota, cores.suave, Modifier.padding(top = 8.dp))
            }
        }
        Inteira { Paragrafo(t("As medalhas de meta usam as suas metas atuais.")) }
    }
}

private fun valorDaMedalha(m: Medalhas, v: Double): String =
    num(kotlin.math.floor(if (m.unidade == "km") Unidades.km(v)!! else v))

private fun unidadeDaMedalha(m: Medalhas) = if (m.unidade == "km") Unidades.uKm else t(m.unidade)

private fun fotoQuadrada(contexto: Context, uri: Uri): ByteArray? = try { fotoQuadradaOuNulo(contexto, uri) } catch (_: Exception) { null }

private fun fotoQuadradaOuNulo(contexto: Context, uri: Uri): ByteArray? {
    val resolver = contexto.contentResolver
    val limites = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, limites) }
    var amostra = 1
    val menor = minOf(limites.outWidth, limites.outHeight)
    while (menor > 0 && menor / amostra > 768) amostra *= 2
    val bruto = resolver.openInputStream(uri)?.use {
        android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = amostra })
    } ?: return null
    val graus = resolver.openInputStream(uri)?.use { fluxo ->
        when (android.media.ExifInterface(fluxo).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } ?: 0f
    val orientado = if (graus == 0f) bruto else android.graphics.Bitmap.createBitmap(
        bruto, 0, 0, bruto.width, bruto.height, android.graphics.Matrix().apply { postRotate(graus) }, true
    )
    val lado = minOf(orientado.width, orientado.height)
    if (lado <= 0) return null
    val corte = android.graphics.Bitmap.createBitmap(orientado, (orientado.width - lado) / 2, (orientado.height - lado) / 2, lado, lado)
    val saida = android.graphics.Bitmap.createScaledBitmap(corte, 384, 384, true)
    val bytes = java.io.ByteArrayOutputStream()
    if (!saida.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, bytes)) return null
    return bytes.toByteArray()
}

private val habitos = listOf(
    Triple("alcool", "Consumo de álcool", listOf("Nenhum", "Ocasional", "Frequente")),
    Triple("fumo", "Fuma", listOf("Não", "Sim")),
    Triple("figado", "Problema no fígado", listOf("Não", "Sim", "Não sei")),
    Triple("interacao", "Remédio que exige atenção", listOf("Não", "Sim", "Não sei"))
)

private val chaves = listOf("sangue", "alergias", "remedios", "condicoes", "contato", "alcool", "fumo", "figado", "interacao")

private fun itensDe(texto: String) = texto.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }

private fun ficha(registros: Registros): String {
    val idade = registros.idade()
    val informado = { k: String -> registros.campo(k).trim().ifEmpty { t("Não informado") } }
    val linhas = mutableListOf(t("FICHA MÉDICA — MEU RITMO"))
    if (registros.campo("nome").isNotEmpty()) linhas.add(
        t("Nome: %s", listOf(registros.campo("nome"), registros.campo("sobrenome")).filter { it.isNotBlank() }.joinToString(" ")) +
            (idade?.let { " (${t("%d anos", it)})" } ?: "")
    )
    linhas.add(t("Tipo sanguíneo: %s", informado("sangue")))
    linhas.add(t("Alergias: %s", informado("alergias")))
    linhas.add(t("Medicamentos em uso: %s", informado("remedios")))
    linhas.add(t("Condições de saúde: %s", informado("condicoes")))
    linhas.add(t("Contato de emergência: %s", informado("contato")))
    val hab = habitos.filter { registros.campo(it.first).isNotEmpty() }.map { "${t(it.second)}: ${t(registros.campo(it.first))}" }
    if (hab.isNotEmpty()) {
        linhas.add("")
        linhas.add(t("Hábitos e atenção médica:"))
        linhas.addAll(hab)
    }
    return linhas.joinToString("\n")
}

private fun telefone(contato: String): String {
    val d = contato.filter { it.isDigit() || it == '+' }
    return if (d.count { it.isDigit() } >= 8) d else ""
}

private fun ligar(contexto: Context, numero: String) {
    try { contexto.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$numero"))) } catch (_: Exception) {}
}

@Composable
internal fun TelaSaude(registros: Registros, voltar: () -> Unit, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    var emergencia by remember { mutableStateOf(false) }
    fun gravar(chave: String, valor: String) = mudarEstado(registros.perfilDoEstado { it.put(chave, valor) })
    val sangue = registros.campo("sangue")
    val preenchidos = chaves.count { registros.campo(it).isNotBlank() }
    val pct = preenchidos * 100 / chaves.size
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Informações de saúde"))
        }
        Bloco {
            Cartao(cor = cores.recipiente, forma = RoundedCornerShape(28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    SeloDeForma(FormaM3.Cookie9, cores.primario, 84.dp) {
                        if (sangue.isNotEmpty()) Texto(sangue, Letra(24f, 28f, 800), cores.sobrePrimario)
                        else Simbolo(Simbolos.WATER_DROP, cores.sobrePrimario, 32.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Texto(if (sangue.isNotEmpty()) t("Tipo %s", sangue) else t("Ficha médica"), Letra(22f, 28f, 800, 110f, 100f))
                        val nome = registros.campo("nome")
                        Texto(
                            if (nome.isNotEmpty()) listOfNotNull(nome, registros.idade()?.let { t("%d anos", it) }, t("%d de %d preenchidos", preenchidos, chaves.size)).joinToString(" · ")
                            else t("%d de %d informações preenchidas", preenchidos, chaves.size),
                            Letra.apoio, cores.suave
                        )
                        Onda(pct / 100f, if (pct == 100) cores.terciario else cores.primario)
                        Texto(if (pct == 100) "✓ " + t("Completa") else t("%d%% pronta", pct), Letra.botao)
                    }
                }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotaoTonal(t("Emergência"), Modifier.weight(1f), simbolo = Simbolos.EMERGENCY, preenchido = true) { emergencia = true }
                    BotaoTonal(t("Copiar ficha"), Modifier.weight(1f), simbolo = Simbolos.CONTENT_COPY) {
                        val area = contexto.getSystemService(ClipboardManager::class.java)
                        area?.setPrimaryClip(ClipData.newPlainText(t("Ficha médica"), ficha(registros)))
                        Toast.makeText(contexto, t("Ficha copiada."), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            Espaco()
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    Triple("alergias", "Alergias", "registrada" to "registradas"),
                    Triple("remedios", "Remédios", "em uso" to "em uso"),
                    Triple("condicoes", "Condições", "registrada" to "registradas")
                ).forEach { (chave, nome, formas) ->
                    val n = itensDe(registros.campo(chave)).size
                    val alerta = chave == "alergias" && n > 0
                    val fundo = if (alerta) corPar(0xFFF9DEDC, 0xFF8C1D18) else cores.cartao
                    val sobre = if (alerta) corPar(0xFF410E0B, 0xFFF9DEDC) else cores.texto
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(fundo).padding(12.dp)) {
                        Texto(t(nome), Letra.nota, sobre)
                        Texto(if (n > 0) n.toString() else "–", Letra(24f, 32f, 800), sobre)
                        Texto(t(if (n == 0) "não informado" else if (n == 1) formas.first else formas.second), Letra.nota, sobre)
                    }
                }
            }
        }
        Bloco {
            Secao(t("Emergência e sangue"))
            Cartao {
                Texto(t("Tipo sanguíneo"), Letra.botao)
                listOf(listOf("A+", "A−", "B+", "B−"), listOf("AB+", "AB−", "O+", "O−")).forEach { linha ->
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        linha.forEach { s ->
                            val on = s == sangue
                            Box(
                                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(if (on) 24.dp else 12.dp))
                                    .background(if (on) cores.primario else cores.alto).clickable { gravar("sangue", if (on) "" else s) },
                                contentAlignment = Alignment.Center
                            ) { Texto(s, Letra.botao, if (on) cores.sobrePrimario else cores.texto) }
                        }
                    }
                }
                Espaco(14.dp)
                Campo(t("Contato de emergência"), registros.campo("contato"), t("Nome, parentesco e telefone."), t("Ex.: Maria (11) 90000-0000"), KeyboardType.Text) { gravar("contato", it) }
                val tel = telefone(registros.campo("contato"))
                if (tel.isNotEmpty()) BotaoTonal(t("Ligar para contato"), Modifier.padding(top = 10.dp), simbolo = Simbolos.CALL) { ligar(contexto, tel) }
            }
        }
        Bloco {
            Secao(t("Histórico médico"))
            Cartao {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Campo(t("Alergias"), registros.campo("alergias"), t("Separe por vírgula. Ex.: Penicilina, camarão"), t("Nenhum registrado"), linhas = 2) { gravar("alergias", it) }
                    Campo(t("Medicamentos em uso"), registros.campo("remedios"), t("Nome e dose, separados por vírgula."), t("Nenhum registrado"), linhas = 2) { gravar("remedios", it) }
                    Campo(t("Condições de saúde"), registros.campo("condicoes"), t("Diagnósticos relevantes, separados por vírgula."), t("Nenhuma registrada"), linhas = 2) { gravar("condicoes", it) }
                }
            }
        }
        Bloco {
            Secao(t("Hábitos e atenção médica"))
            Cartao {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    habitos.forEach { (chave, nome, opcoes) ->
                        val atual = registros.campo(chave)
                        Column {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Texto(t(nome), Letra.botao)
                                Texto(if (atual.isEmpty()) t("Não informado") else t(atual), Letra.nota, cores.suave)
                            }
                            Segmento(opcoes.map { t(it) }, opcoes.indexOf(atual), Modifier.padding(top = 6.dp)) { gravar(chave, opcoes[it]) }
                        }
                    }
                    Paragrafo(t("Informações para levar ao médico. Não mudam a classificação dos exames."))
                }
            }
        }
        Inteira { Paragrafo(t("As alterações ficam salvas só neste aparelho.")) }
    }
    if (emergencia) AlertDialog(
        onDismissRequest = { emergencia = false },
        containerColor = cores.cartao,
        title = { Texto(t("Cartão de emergência"), Letra(24f, 28f, 800)) },
        text = {
            Column {
                val nome = listOf(registros.campo("nome"), registros.campo("sobrenome")).filter { it.isNotBlank() }.joinToString(" ").ifBlank { t("Paciente") }
                val idade = registros.idade()
                Texto(nome + (idade?.let { " · " + t("%d anos", it) } ?: ""), Letra.apoio, cores.suave)
                Texto(t("Tipo sanguíneo"), Letra.nota, cores.suave, Modifier.padding(top = 12.dp))
                Texto(sangue.ifBlank { t("Não informado") }, Letra.numero(32f), if (sangue.isBlank()) cores.suave else cores.erro)
                SecaoEmergencia(t("Alergias"), itensDe(registros.campo("alergias")), t("Nenhuma alergia registrada."), true)
                SecaoEmergencia(t("Medicamentos em uso"), itensDe(registros.campo("remedios")), t("Nenhum medicamento registrado."), false)
                SecaoEmergencia(t("Condições de saúde"), itensDe(registros.campo("condicoes")), t("Nenhuma condição registrada."), false)
                val habitosInformados = habitos.filter { registros.campo(it.first).isNotEmpty() }
                if (habitosInformados.isNotEmpty()) {
                    Texto(t("Hábitos e atenção"), Letra.cartao, modifier = Modifier.padding(top = 10.dp))
                    habitosInformados.forEach { Linha2(t(it.second), t(registros.campo(it.first))) }
                }
                Texto(t("Contato de emergência"), Letra.cartao, modifier = Modifier.padding(top = 10.dp))
                Texto(registros.campo("contato").ifBlank { t("Nenhum contato informado.") })
            }
        },
        confirmButton = {
            val tel = telefone(registros.campo("contato"))
            TextButton(onClick = { ligar(contexto, tel.ifEmpty { "192" }) }) { Texto(if (tel.isEmpty()) t("Ligar 192") else t("Ligar agora"), Letra.botao, cores.primario) }
        },
        dismissButton = { TextButton(onClick = { emergencia = false }) { Texto(t("Fechar"), Letra.botao, cores.primario) } }
    )
}

@Composable
private fun SecaoEmergencia(titulo: String, itens: List<String>, vazio: String, alerta: Boolean) {
    val cores = LocalCores.current
    Texto(titulo, Letra.cartao, if (alerta && itens.isNotEmpty()) cores.erro else cores.texto, Modifier.padding(top = 10.dp))
    if (itens.isEmpty()) Texto(vazio, Letra.apoio, cores.suave)
    else itens.forEach { Texto(it, Letra.botao, modifier = Modifier.padding(top = 4.dp)) }
}

@Composable
internal fun TelaExames(registros: Registros, dados: DadosNativos, voltar: () -> Unit, aoSalvar: () -> Unit) {
    val cores = LocalCores.current
    val lista = marcadores(registros)
    val ruins = lista.filter { it.situacao == "baixo" || it.situacao == "alto" }
    val doses = vacinas(registros)
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Exames"))
            Cartao(cor = if (ruins.isNotEmpty()) corPar(0xFFF9DEDC, 0xFF5C1512) else cores.recipiente) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Texto(ruins.size.toString(), Letra.numero(57f))
                    Column {
                        Texto(t("fora da referência"), Letra.cartao)
                        Texto(t("de %d marcadores", lista.size), Letra.apoio)
                    }
                }
                Texto(
                    if (lista.isEmpty()) t("Nenhum exame registrado.") else if (ruins.isNotEmpty()) t("Vale conversar com um médico sobre eles. Isto não é diagnóstico.") else t("Isto não é diagnóstico."),
                    Letra.apoio, modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        lista.sortedWith(compareByDescending<Marcador> { it.situacao == "baixo" || it.situacao == "alto" }.thenBy { it.categoria }).forEach { x ->
            Cartao {
                Texto(t(x.categoria), Letra.nota, cores.primario)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Texto(x.nome, Letra.cartao, modifier = Modifier.weight(1f))
                    val situacao = when (x.situacao) {
                        "ok" -> t("Na referência") to cores.bom
                        "baixo" -> t("Baixo") to cores.erro
                        "alto" -> t("Alto") to cores.erro
                        else -> t("Sem classificação") to cores.suave
                    }
                    Texto(situacao.first, Letra.botao, situacao.second)
                }
                val v = (x.valor as? Number)?.toDouble()
                Texto("${v?.let { num(it, 2) } ?: x.valor} ${x.unidade}", Letra.numero(28f))
                val referencia = when {
                    x.minimo == null && x.maximo == null -> x.referencia
                    x.minimo == null -> t("até %s", num(x.maximo, 2))
                    x.maximo == null -> t("acima de %s", num(kotlin.math.floor(x.minimo), 2))
                    else -> t("%s a %s", num(x.minimo, 2), num(x.maximo, 2))
                }
                Texto(t("Referência: %s", referencia), Letra.nota, cores.suave)
                Texto(t("Exame de %s", dataCompleta(x.dia)), Letra.nota, cores.suave)
                if (x.nota.isNotEmpty()) SaibaMais(t("Entenda")) { Paragrafo(t(x.nota)) }
            }
        }
        if (doses.isNotEmpty()) Cartao {
            Texto(t("Vacinas"), Letra.cartao)
            doses.forEach { Linha2("${it.nome} · ${t("dose %s", it.dose.ifEmpty { "–" })}", dataCompleta(it.dia)) }
        }
        Inteira { AdicionarResultado(dados, registros, aoSalvar) }
    }
}
