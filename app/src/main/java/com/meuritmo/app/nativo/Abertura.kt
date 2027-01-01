package com.meuritmo.app.nativo

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

private val termosDoApp = listOf(
    "Sobre o aplicativo" to "O Meu Ritmo é um aplicativo de saúde pessoal para Android. Ele reúne e apresenta, no próprio aparelho, informações sobre passos, movimento, calorias, sono, frequência cardíaca, peso, altura, saturação de oxigênio e hidratação, além dos lembretes configurados pelo usuário. Mediante autorização, lê dados da Conexão Saúde, e permite importar arquivos do Samsung Health, do Zepp Life e do OpenVitals. Esta é uma versão beta, sujeita a falhas.",
    "Finalidade informativa" to "O aplicativo não é um dispositivo médico. As informações, os avisos e as mensagens do Broto têm caráter exclusivamente informativo, não se destinam a diagnóstico ou tratamento e não substituem a orientação de um profissional de saúde. Em caso de emergência, ligue para o SAMU (192).",
    "Tratamento dos dados" to "Os dados registrados ou importados permanecem armazenados no aparelho. Não há criação de conta nem servidor mantido pelo autor, que não recebe essas informações. Caso o backup do Android esteja ativado, o sistema poderá manter uma cópia na conta Google do próprio usuário.",
    "Permissões" to "O acesso à Conexão Saúde, a arquivos, a fotos e vídeos e às notificações depende de autorização do usuário, que pode revogá-la a qualquer momento nas configurações do Android.",
    "Uso da internet" to "Para exibir o mapa de um treino, o aplicativo obtém imagens do OpenStreetMap ou da CARTO, que recebem o endereço IP do aparelho e a região exibida. Links externos estão sujeitos às políticas dos respectivos sites.",
    "Controle e responsabilidade" to "O usuário pode apagar os dados nos Ajustes ou desinstalar o aplicativo. As cópias de segurança exportadas podem conter dados de saúde, e sua guarda é de responsabilidade do usuário.",
    "Licença e comunidade" to "O código-fonte é distribuído sob a licença GPL 3. O nome, o ícone e o personagem Broto seguem os termos do projeto."
)

private fun aceitouTermos(estado: JSONObject) = estado.opt("termos")?.toString()?.trim('"') == "1"
private fun mostrarBoasVindas(estado: JSONObject): Boolean {
    val bruto = estado.opt("boasvindas")?.toString()?.trim('"')
    return bruto == null || bruto == "1"
}

@Composable
internal fun AberturaNativa(
    dados: DadosNativos, registros: Registros, sistema: Sistema, aoAtualizar: () -> Unit, conteudo: @Composable () -> Unit
) {
    var termos by remember(registros) { mutableStateOf(aceitouTermos(registros.estado)) }
    var boas by remember(registros) { mutableStateOf(mostrarBoasVindas(registros.estado)) }
    var recusou by remember { mutableStateOf(false) }
    when {
        !termos && recusou -> TelaRecusa(sistema) { recusou = false }
        !termos -> TelaTermos(leitura = false, aoConcordar = {
            dados.mudarEstado { it.put("termos", "1") }
            termos = true
            aoAtualizar()
        }, aoDiscordar = { recusou = true })
        boas -> TelaBoasVindas(dados, registros, aoAtualizar) { boas = false }
        else -> conteudo()
    }
}

@Composable
internal fun TermosAceitos() {
    TelaTermos(leitura = true, aoConcordar = {}, aoDiscordar = {})
}

@Composable
private fun TextoDosTermos(leitura: Boolean) {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    Texto(t(if (leitura) "Estes são os termos que você aceitou." else "Leia o texto até o final para prosseguir."), Letra.apoio, cores.suave, Modifier.padding(top = 8.dp, bottom = 12.dp))
    termosDoApp.forEachIndexed { i, (titulo, texto) ->
        Column(
            Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else 4.dp).clip(cantoDeGrupo(i, termosDoApp.size, 24.dp, 4.dp)).background(cores.cartao).padding(16.dp)
        ) {
            Texto(t(titulo), Letra.botao)
            Texto(t(texto), Letra.apoio, modifier = Modifier.padding(top = 6.dp))
        }
    }
    Texto(
        t("Comunidade no Telegram"),
        Letra.botao, cores.sobreRecipiente,
        Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cores.recipiente)
            .clickable { contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/+i6vsd1YOv3w3MWI5"))) }
            .padding(horizontal = 20.dp, vertical = 16.dp)
    )
}

@Composable
private fun TelaTermos(leitura: Boolean, aoConcordar: () -> Unit, aoDiscordar: () -> Unit) {
    val cores = LocalCores.current
    if (leitura) {
        TextoDosTermos(leitura = true)
        return
    }
    val rolagem = rememberScrollState()
    val noFim = rolagem.maxValue == 0 || rolagem.value + 24 >= rolagem.maxValue
    Column(Modifier.fillMaxSize().background(cores.fundo).padding(16.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rolagem)) {
            Texto(t("Termos e privacidade"), Letra.titulo)
            TextoDosTermos(leitura = false)
        }
        BotaoTonal(t("Concordar"), Modifier.fillMaxWidth().padding(top = 12.dp).alpha(if (noFim) 1f else 0.4f), preenchido = true) {
            if (noFim) aoConcordar()
        }
        if (!noFim) Texto(t("Leia o texto até o final para prosseguir."), Letra.nota, cores.suave, modifier = Modifier.padding(top = 6.dp))
        BotaoTonal(t("Discordar e fechar o aplicativo"), Modifier.fillMaxWidth().padding(top = 8.dp), onClick = aoDiscordar)
    }
}

@Composable
private fun TelaRecusa(sistema: Sistema, voltar: () -> Unit) {
    val cores = LocalCores.current
    Column(Modifier.fillMaxSize().background(cores.fundo).padding(24.dp), verticalArrangement = Arrangement.Center) {
        Texto(t("Você não aceitou os termos"), Letra.titulo)
        Texto(t("O uso do Meu Ritmo depende da aceitação dos termos. Encerre o aplicativo pela tela de aplicativos recentes."), Letra.apoio, modifier = Modifier.padding(top = 12.dp))
        Espaco()
        BotaoTonal(t("Ler os termos novamente"), Modifier.fillMaxWidth(), preenchido = true, onClick = voltar)
        Espaco(8.dp)
        BotaoTonal(t("Fechar o aplicativo"), Modifier.fillMaxWidth()) { sistema.fecharApp() }
    }
}

@Composable
internal fun TelaBoasVindas(dados: DadosNativos, registros: Registros, aoAtualizar: () -> Unit, fechar: () -> Unit) {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    var passo by remember { mutableIntStateOf(0) }
    val perfil = registros.perfil
    var nome by remember { mutableStateOf(perfil.optString("nome")) }
    var sobrenome by remember { mutableStateOf(perfil.optString("sobrenome")) }
    fun gravarPerfil() = dados.mudarEstado {
        val p = it.optJSONObject("perfil") ?: JSONObject()
        p.put("nome", nome.trim())
        p.put("sobrenome", sobrenome.trim())
        it.put("perfil", p)
    }
    fun encerrar() {
        gravarPerfil()
        dados.mudarEstado { it.put("boasvindas", "0") }
        aoAtualizar()
        fechar()
    }
    val hora = LocalTime.now().hour
    val saudacao = t(if (hora < 12) "Bom dia" else if (hora < 18) "Boa tarde" else "Boa noite")
    Column(Modifier.fillMaxSize().background(cores.fundo).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(5) { i ->
                Box(Modifier.weight(if (i == passo) 2f else 1f).height(8.dp).clip(RoundedCornerShape(8.dp)).background(if (i == passo) cores.primario else cores.recipiente))
            }
            Texto(t("Pular"), Letra.botao, cores.primario, Modifier.clickable { if (passo == 0) passo = 1 else encerrar() }.padding(8.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp)) {
            when (passo) {
                0 -> {
                    Texto(saudacao + if (nome.isBlank()) "!" else ", $nome!", Letra.titulo)
                    Campo(t("Nome"), nome, dica = t("Seu nome")) { nome = it }
                    Campo(t("Sobrenome"), sobrenome, dica = t("Seu sobrenome")) { sobrenome = it }
                }
                1 -> {
                    Texto(t("Obrigado por baixar o Meu Ritmo!"), Letra.titulo)
                    Texto(t("O aplicativo ainda está em desenvolvimento e pode apresentar erros e falhas."), Letra.apoio, modifier = Modifier.padding(top = 8.dp))
                    Cartao(modifier = Modifier.padding(top = 16.dp)) {
                        Texto(t("Já conhece a nossa comunidade no Telegram?"), Letra.cartao)
                        Texto(t("Lá você pode acompanhar o desenvolvimento do aplicativo, relatar erros e contribuir com o projeto. Sua ajuda é muito importante."), Letra.apoio, modifier = Modifier.padding(top = 8.dp))
                        BotaoTonal(t("Comunidade no Telegram"), Modifier.fillMaxWidth().padding(top = 12.dp)) {
                            contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/+i6vsd1YOv3w3MWI5")))
                        }
                    }
                }
                2 -> {
                    Texto(t("Tela e texto"), Letra.titulo)
                    Secao(t("Tema"))
                    Opcoes(listOf("auto" to t("Automático"), "claro" to t("Claro"), "escuro" to t("Escuro")), registros.prefs.tema) { v ->
                        dados.mudarEstado { val g = it.optJSONObject("visual") ?: JSONObject(); g.put("tema", v); it.put("visual", g) }
                        aoAtualizar()
                    }
                    Secao(t("Tamanho da tela"))
                    Opcoes(listOf("1.0" to t("Normal"), "1.1" to t("Grande"), "1.2" to t("Muito grande")), "%.1f".format(java.util.Locale.US, registros.prefs.tamanhoTela)) { v ->
                        dados.mudarEstado { val g = it.optJSONObject("visual") ?: JSONObject(); g.put("texto", v.toDouble()); it.put("visual", g) }
                        aoAtualizar()
                    }
                    Secao(t("Tamanho do texto"))
                    Opcoes(listOf("90" to t("Menor"), "100" to t("Normal"), "115" to t("Maior")), registros.prefs.fonte.toString()) { v ->
                        dados.mudarEstado { it.put("fonte", v.toInt()) }
                        aoAtualizar()
                    }
                    Texto(t("Este é um exemplo do texto com o tamanho escolhido."), Letra.apoio, modifier = Modifier.padding(top = 12.dp))
                }
                3 -> {
                    Texto(t("Suas cores"), Letra.titulo)
                    Texto(t("A escolha vale para o app todo."), Letra.apoio, modifier = Modifier.padding(top = 8.dp))
                    val ajuste = ajusteDeCor(registros.estado)
                    val escolha = if (!ajuste.ligada) "" else ajuste.cor
                    val coresBoas = listOf("" to "Padrão do app", "#0b57d0" to "Azul", "#006a6a" to "Verde-água", "#2e7d32" to "Verde", "#c8a000" to "Amarelo", "#e8710a" to "Laranja", "#c62828" to "Vermelho", "#d81b60" to "Rosa")
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        coresBoas.take(4).forEach { (cor, nomeCor) -> Bolinha(cor.ifEmpty { "#6750a4" }, t(nomeCor), escolha == cor) {
                            dados.mudarEstado { gravarAjusteDeCor(it, if (cor.isEmpty()) ajuste.copy(ligada = false) else ajuste.copy(ligada = true, cor = cor)) }
                            aoAtualizar()
                        } }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        coresBoas.drop(4).forEach { (cor, nomeCor) -> Bolinha(cor, t(nomeCor), escolha == cor) {
                            dados.mudarEstado { gravarAjusteDeCor(it, ajuste.copy(ligada = true, cor = cor)) }
                            aoAtualizar()
                        } }
                    }
                }
                else -> {
                    Texto(t("Preferências"), Letra.titulo)
                    Secao(t("Distância"))
                    Opcoes(listOf("km" to t("Quilômetros"), "mi" to t("Milhas")), registros.prefs.distancia) { v ->
                        dados.mudarEstado { val g = it.optJSONObject("unid") ?: JSONObject(); g.put("dist", v); it.put("unid", g) }
                        aoAtualizar()
                    }
                    Secao(t("Peso"))
                    Opcoes(listOf("kg" to "kg", "lb" to t("Libras")), registros.prefs.peso) { v ->
                        dados.mudarEstado { val g = it.optJSONObject("unid") ?: JSONObject(); g.put("peso", v); it.put("unid", g) }
                        aoAtualizar()
                    }
                    Secao(t("Energia"))
                    Opcoes(listOf("kcal" to "kcal", "kJ" to "kJ"), registros.prefs.energia) { v ->
                        dados.mudarEstado { val g = it.optJSONObject("unid") ?: JSONObject(); g.put("energia", v); it.put("unid", g) }
                        aoAtualizar()
                    }
                    Secao(t("Metas diárias"))
                    MetaPasso(t("passos"), registros.meta("steps"), 500.0, 1000.0, 0) { v ->
                        dados.mudarEstado { val g = it.optJSONObject("goal") ?: JSONObject(); g.put("steps", v); it.put("goal", g) }
                        aoAtualizar()
                    }
                    MetaPasso(t("h de sono"), registros.meta("sleep"), 0.5, 4.0, 1) { v ->
                        dados.mudarEstado { val g = it.optJSONObject("goal") ?: JSONObject(); g.put("sleep", v); it.put("goal", g) }
                        aoAtualizar()
                    }
                    Secao(t("Barra de navegação"))
                    Opcoes(listOf("icones" to t("Ícones"), "ambos" to t("Nome na aba ativa"), "nomes" to t("Só nomes")), registros.prefs.barra) { v ->
                        dados.mudarEstado { it.put("barra", v) }
                        aoAtualizar()
                    }
                    Secao(t("Ao rolar a tela"))
                    Opcoes(listOf("0" to t("Manter a barra"), "1" to t("Esconder")), if (registros.prefs.escondeBarra) "1" else "0") { v ->
                        dados.mudarEstado { it.put("navEsconde", v.toInt()) }
                        aoAtualizar()
                    }
                    Secao(t("Animações"))
                    Opcoes(listOf("auto" to t("Seguir o aparelho"), "off" to t("Desligadas")), if (registros.prefs.animacoes == "off") "off" else "auto") { v ->
                        dados.mudarEstado { it.put("anim", v) }
                        aoAtualizar()
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (passo > 0) BotaoTonal(t("Voltar"), Modifier.weight(1f)) { passo-- }
            BotaoTonal(t(if (passo == 1) "Próximo" else if (passo == 4) "Concluir" else "Continuar"), Modifier.weight(1f), preenchido = true) {
                if (passo == 0) gravarPerfil()
                if (passo >= 4) encerrar() else passo++
                aoAtualizar()
            }
        }
    }
}

@Composable
private fun Bolinha(cor: String, nome: String, marcada: Boolean, tocar: () -> Unit) {
    Column(Modifier.clickable(onClick = tocar), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(if (marcada) 16.dp else 24.dp)).background(Color(argbDeHex(cor))))
        Texto(nome, Letra.nota, alinhar = TextAlign.Center)
    }
}

@Composable
private fun MetaPasso(unidade: String, valor: Double, passo: Double, minimo: Double, casas: Int, mudar: (Double) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        BotaoTonal("−") { mudar(maxOf(minimo, valor - passo)) }
        Texto("${num(valor, casas)} $unidade", Letra.cartao)
        BotaoTonal("+") { mudar(valor + passo) }
    }
}

@Composable
internal fun PaletaDeCores(ajuste: AjusteDeCor, escuro: Boolean, mudar: (AjusteDeCor) -> Unit) {
    val cores = LocalCores.current
    var escolher by remember { mutableStateOf(false) }
    Secao(t("Paleta de cores"))
    Opcoes(listOf("padrao" to t("Padrão do app"), "aparelho" to t("Cor do aparelho")), if (!ajuste.ligada) "padrao" else if (ajuste.cor == "aparelho") "aparelho" else "") {
        mudar(if (it == "padrao") ajuste.copy(ligada = false) else ajuste.copy(ligada = true, cor = "aparelho"))
    }
    val livre = ajuste.ligada && ajuste.cor != "aparelho" && ajuste.cor !in sementesDeCor
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        sementesDeCor.chunked(5).forEach { linha ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                linha.forEach { cor ->
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(if (ajuste.ligada && ajuste.cor == cor) 16.dp else 24.dp))
                            .background(Color(argbDeHex(cor))).clickable { mudar(ajuste.copy(ligada = true, cor = cor)) }
                    )
                }
                if (linha.size < 5) Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(if (livre) 16.dp else 24.dp))
                        .background(if (livre) Color(argbDeHex(ajuste.cor)) else cores.alto)
                        .clickable { escolher = true },
                    contentAlignment = Alignment.Center
                ) { Texto(if (livre) "✎" else "+", Letra.cartao) }
            }
        }
    }
    Secao(t("Estilo das cores"))
    estilosDeCor.forEach { (id, nome) ->
        val amostra = amostraDeEstilo(if (ajuste.cor == "aparelho") "#6750a4" else ajuste.cor, id, escuro, ajuste.contraste)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (ajuste.ligada && ajuste.estilo == id) cores.recipiente else cores.cartao)
                .clickable { mudar(ajuste.copy(ligada = true, estilo = id)) }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(end = 12.dp)) {
                listOf(amostra.first, amostra.second, amostra.third).forEach { Box(Modifier.size(18.dp).clip(RoundedCornerShape(999.dp)).background(it)) }
            }
            Texto(t(nome), modifier = Modifier.weight(1f))
            if (ajuste.ligada && ajuste.estilo == id) Texto("✓", Letra.botao)
        }
    }
    Secao(t("Contraste"))
    Opcoes(listOf("0.0" to t("Padrão"), "0.5" to t("Médio"), "1.0" to t("Alto")), ajuste.contraste.toString()) {
        mudar(ajuste.copy(ligada = true, contraste = it.toDouble()))
    }
    if (escolher) EscolherCor(ajuste.cor.takeIf { it.startsWith("#") } ?: "#6750a4", ajuste, escuro, { escolher = false }) {
        mudar(ajuste.copy(ligada = true, cor = it))
        escolher = false
    }
}

@Composable
private fun EscolherCor(inicial: String, ajuste: AjusteDeCor, escuro: Boolean, fechar: () -> Unit, aplicar: (String) -> Unit) {
    val inicio = hctDeHex(inicial)
    var matiz by remember { mutableDoubleStateOf(inicio.first) }
    var croma by remember { mutableDoubleStateOf(inicio.second) }
    var tom by remember { mutableDoubleStateOf(inicio.third) }
    var hex by remember { mutableStateOf(inicial.uppercase()) }
    val atual = hexDeHct(matiz, croma, tom)
    AlertDialog(
        onDismissRequest = fechar,
        title = { Texto(t("Escolher cor"), Letra.cartao) },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(24.dp)).background(Color(argbDeHex(atual))))
                Campo(t("Código da cor"), hex) {
                    hex = it
                    if (Regex("^#?[0-9a-fA-F]{6}$").matches(it)) {
                        val lido = hctDeHex(if (it.startsWith("#")) it else "#$it")
                        matiz = lido.first; croma = lido.second; tom = lido.third
                    }
                }
                Texto(t("Matiz"), Letra.nota)
                Slider(matiz.toFloat(), { matiz = it.toDouble(); hex = hexDeHct(matiz, croma, tom).uppercase() }, valueRange = 0f..360f)
                Texto(t("Intensidade"), Letra.nota)
                Slider(croma.toFloat(), { croma = it.toDouble(); hex = hexDeHct(matiz, croma, tom).uppercase() }, valueRange = 0f..100f)
                Texto(t("Brilho"), Letra.nota)
                Slider(tom.toFloat(), { tom = it.toDouble(); hex = hexDeHct(matiz, croma, tom).uppercase() }, valueRange = 15f..85f)
                val amostra = amostraDeEstilo(atual, ajuste.estilo, escuro, ajuste.contraste)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(amostra.first, amostra.second, amostra.third).forEach { Box(Modifier.size(22.dp).clip(RoundedCornerShape(999.dp)).background(it)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { aplicar(atual) }) { Texto(t("Aplicar"), Letra.botao) } },
        dismissButton = { TextButton(onClick = fechar) { Texto(t("Cancelar"), Letra.botao) } }
    )
}

@Composable
internal fun ApagarDados(dados: DadosNativos, sistema: Sistema, aoAtualizar: () -> Unit) {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    var modo by remember { mutableStateOf("ad") }
    var dia by remember { mutableStateOf("") }
    var mes by remember { mutableStateOf("") }
    var ano by remember { mutableStateOf("") }
    var dialogo by remember { mutableStateOf<String?>(null) }
    var detalhe by remember { mutableStateOf("") }
    var prefixoPendente by remember { mutableStateOf("") }
    var nomePendente by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("ad" to t("Um dia"), "am" to t("Um mês"), "ay" to t("Um ano")).forEach { (id, nome) ->
            BotaoTonal(nome, Modifier.weight(1f), preenchido = modo == id) { modo = id }
        }
    }
    Espaco()
    when (modo) {
        "am" -> Campo(t("Mês a apagar"), mes, dica = "2024-01") { mes = it }
        "ay" -> Campo(t("Ano a apagar"), ano, dica = t("Ano, por exemplo 2024"), teclado = KeyboardType.Number) { ano = it }
        else -> BotaoTonal(if (dia.isEmpty()) t("Dia a apagar") else dia, Modifier.fillMaxWidth()) {
            val hoje = LocalDate.now()
            DatePickerDialog(contexto, { _, a, m, d -> dia = "%04d-%02d-%02d".format(a, m + 1, d) }, hoje.year, hoje.monthValue - 1, hoje.dayOfMonth).show()
        }
    }
    Espaco()
    BotaoTonal(t("Apagar período"), Modifier.fillMaxWidth(), preenchido = true) {
        val info = lerPeriodo(modo, dia, mes, ano)
        if (info.first != null) { dialogo = "erro"; detalhe = info.first!! }
        else pedirApagar(dados, info.second!!, info.third!!, false) {
            dialogo = it.first
            detalhe = it.second
            prefixoPendente = info.second!!
            nomePendente = info.third!!
        }
    }
    Espaco()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cores.cartao).clickable {
            pedirApagar(dados, "", t("todos os dados"), true) {
                dialogo = it.first
                detalhe = it.second
                prefixoPendente = ""
                nomePendente = t("todos os dados")
            }
        }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Texto(t("Apagar todos os dados"), Letra.botao)
            Texto(t("Pede confirmação antes"), Letra.nota, cores.suave)
        }
        Texto("›", Letra.cartao, cores.suave)
    }
    dialogo?.let { tipo ->
        AlertDialog(
            onDismissRequest = { dialogo = null },
            title = { Texto(t(if (tipo == "tudo") "Apagar tudo" else if (tipo == "nada" || tipo == "erro" || tipo == "ok") if (tipo == "erro") "Falta a data" else if (tipo == "nada") "Nada para apagar" else "Apagado" else "Apagar dados"), Letra.cartao) },
            text = { Texto(if (tipo == "erro") t(detalhe) else detalhe, Letra.apoio) },
            confirmButton = {
                if (tipo == "periodo" || tipo == "tudo") TextButton(onClick = {
                    val prefixo = if (tipo == "tudo") "" else prefixoPendente
                    val nome = nomePendente
                    dialogo = null
                    val apagar = {
                        dados.apagarPeriodo(prefixo)
                        aoAtualizar()
                        dialogo = "ok"
                        detalhe = if (prefixo.isEmpty()) t("Todos os dados saíram deste aparelho.") else t("Os registros de %s saíram deste aparelho.", nome)
                    }
                    if (tipo == "tudo") sistema.pedirBackupEDepois(apagar) else apagar()
                }) { Texto(t("Apagar"), Letra.botao, cores.erro) }
                else TextButton(onClick = { dialogo = null }) { Texto(t("Entendi"), Letra.botao) }
            },
            dismissButton = {
                if (tipo == "periodo" || tipo == "tudo") TextButton(onClick = { dialogo = null }) { Texto(t("Cancelar"), Letra.botao) }
            }
        )
    }
}

private fun lerPeriodo(modo: String, dia: String, mes: String, ano: String): Triple<String?, String?, String?> = when (modo) {
    "ay" -> if (!Regex("^\\d{4}$").matches(ano)) Triple("Escolha o ano primeiro. Use quatro dígitos, por exemplo 2024.", null, null) else Triple(null, ano, ano)
    "am" -> if (!Regex("^\\d{4}-\\d{2}$").matches(mes)) Triple("Escolha o mês primeiro.", null, null) else Triple(null, mes, nomeDoMes(mes))
    else -> if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dia)) Triple("Escolha o dia primeiro.", null, null) else Triple(null, dia, dia.split("-").let { "${it[2]}/${it[1]}/${it[0]}" })
}

private val mesesDoAno = listOf("janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro")

private fun nomeDoMes(mes: String): String {
    val indice = mes.drop(5).toIntOrNull()?.minus(1) ?: return mes
    val nome = mesesDoAno.getOrNull(indice) ?: return mes
    return t("%s de %s", t(nome), mes.take(4))
}

private fun pedirApagar(dados: DadosNativos, prefixo: String, nome: String, tudo: Boolean, mostrar: (Pair<String, String>) -> Unit) {
    val n = dados.registrosDoPeriodo(prefixo)
    if (n == 0) {
        mostrar("nada" to t("Não há registros em %s.", nome))
        return
    }
    val conta = if (n == 1) t("É 1 registro.") else t("São %s registros.", num(n.toDouble()))
    val msg = if (tudo) t("Apagar todos os dados deste aparelho? %s Um backup será baixado antes. Não dá para desfazer no app.", conta)
    else t("Apagar os registros de %s? %s Não dá para desfazer.", nome, conta)
    mostrar((if (tudo) "tudo" else "periodo") to msg)
}

@Composable
private fun CampoImediato(rotulo: String, valor: String, teclado: KeyboardType = KeyboardType.Text, mudar: (String) -> Unit) {
    val cores = LocalCores.current
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Texto(rotulo, Letra.botao)
        BasicTextField(
            valor, mudar,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(cores.cartao).padding(16.dp),
            textStyle = Letra.corpo.estilo().copy(color = cores.texto),
            keyboardOptions = KeyboardOptions(keyboardType = teclado),
            singleLine = true,
            cursorBrush = SolidColor(cores.primario)
        )
    }
}

@Composable
internal fun AdicionarResultado(dados: DadosNativos, registros: Registros, aoSalvar: () -> Unit) {
    var dia by remember { mutableStateOf(LocalDate.now().toString()) }
    var exame by remember { mutableStateOf("") }
    var resultado by remember { mutableStateOf("") }
    var unidade by remember { mutableStateOf("") }
    var referencia by remember { mutableStateOf("") }
    var categoria by remember { mutableStateOf("") }
    var aviso by remember { mutableStateOf("") }
    val contexto = LocalContext.current
    val nomes = remember(registros) {
        (0 until registros.exames.length()).mapNotNull { registros.exames.optJSONArray(it)?.optString(1) }.filter { it.isNotBlank() }.distinct()
    }
    SaibaMais(t("Adicionar resultado")) {
        BotaoTonal(if (dia.isEmpty()) t("Data") else dia, Modifier.fillMaxWidth()) {
            val atual = runCatching { LocalDate.parse(dia) }.getOrElse { LocalDate.now() }
            DatePickerDialog(contexto, { _, a, m, d -> dia = "%04d-%02d-%02d".format(a, m + 1, d) }, atual.year, atual.monthValue - 1, atual.dayOfMonth).show()
        }
        CampoImediato(t("Exame"), exame) { exame = it }
        nomes.filter { exame.isNotBlank() && it.contains(exame, ignoreCase = true) && it != exame }.take(4).forEach { nome ->
            Texto(nome, Letra.apoio, LocalCores.current.primario, Modifier.fillMaxWidth().clickable { exame = nome }.padding(vertical = 6.dp))
        }
        CampoImediato(t("Resultado"), resultado, KeyboardType.Decimal) { resultado = it }
        CampoImediato(t("Unidade (exame novo)"), unidade) { unidade = it }
        CampoImediato(t("Referência (exame novo)"), referencia) { referencia = it }
        Secao(t("Categoria"))
        Opcoes(listOf("" to t("Automática")) + nomesDeCategoria.map { it to t(it) }, categoria) { categoria = it }
        if (aviso.isNotEmpty()) Texto(aviso, Letra.apoio, LocalCores.current.erro)
        BotaoTonal(t("Salvar resultado"), Modifier.fillMaxWidth().padding(top = 8.dp), preenchido = true) {
            val nome = exame.trim().replace(Regex("[<>\"]"), "")
            val valor = resultado.trim().replace(',', '.').toDoubleOrNull()
            if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dia) || nome.isBlank() || valor == null) {
                aviso = t("Preencha data, exame e resultado.")
                return@BotaoTonal
            }
            val antigo = marcadores(registros).firstOrNull { it.nome == nome }
            val categoriaAnterior = (0 until registros.exames.length()).mapNotNull { registros.exames.optJSONArray(it) }
                .lastOrNull { it.optString(1) == nome && it.optString(5).isNotBlank() }?.optString(5).orEmpty()
            dados.gravarExame(
                dia, nome, valor,
                antigo?.unidade ?: unidade.trim(),
                antigo?.referencia ?: referencia.trim(),
                categoria.ifEmpty { categoriaAnterior }
            )
            exame = ""
            resultado = ""
            unidade = ""
            referencia = ""
            categoria = ""
            aviso = ""
            aoSalvar()
        }
    }
}
