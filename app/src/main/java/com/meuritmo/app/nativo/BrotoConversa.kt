package com.meuritmo.app.nativo

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.json.JSONObject

/** A conversa fica na memória do aparelho enquanto o app está aberto, e zera depois de 10 minutos fora. */
internal class SessaoBroto {
    val mensagens = mutableStateListOf<MensagemBroto>().also { it.addAll(BrotoMotor.abertura()) }
    var humor by mutableStateOf("neutro")
    var chips by mutableStateOf(BrotoMotor.BASE)
    var ocupado by mutableStateOf(false)
    var digitando by mutableStateOf(false)
    var saiuEm = 0L
    var vez = 0

    fun limpar() {
        vez++
        mensagens.clear()
        mensagens.addAll(BrotoMotor.abertura())
        humor = "neutro"
        chips = BrotoMotor.BASE
        ocupado = false
        digitando = false
        saiuEm = 0L
    }

    fun aoSair() {
        if (saiuEm == 0L) saiuEm = System.currentTimeMillis()
        vez++
        ocupado = false
        digitando = false
    }

    fun aoEntrar() {
        if (saiuEm != 0L && System.currentTimeMillis() - saiuEm > 600_000L) limpar()
        else saiuEm = 0L
    }
}

@Composable
internal fun TelaBroto(
    registros: Registros,
    dados: DadosNativos,
    sessao: SessaoBroto,
    voltar: () -> Unit
) {
    if (!registros.prefs.brotoAtivo) {
        Voltar(t("Resumo"), voltar)
        Spacer(Modifier.height(12.dp))
        Aviso(t("O Broto está desligado. Ligue em Ajustes para conversar."))
        return
    }
    val contexto = LocalContext.current
    val banco = remember {
        contexto.assets.open("broto-banco.json").bufferedReader().use { it.readText() }
    }
    val motor = remember(registros, banco) {
        BrotoMotor(
            registros,
            banco,
            ler = { dados.estado().optJSONObject("brotoMem") ?: JSONObject() },
            gravar = { memoria -> dados.mudarEstado { it.put("brotoMem", memoria) } }
        )
    }
    DisposableEffect(Unit) {
        sessao.aoEntrar()
        onDispose { sessao.aoSair() }
    }
    var pedido by remember { mutableIntStateOf(0) }
    var textoPedido by remember { mutableStateOf("") }
    var falasPedido by remember { mutableStateOf<List<FalaBroto>>(emptyList()) }
    var digitado by remember { mutableStateOf("") }
    val anima = LocalBrotoAnima.current
    val lista = rememberScrollState()

    LaunchedEffect(pedido) {
        if (pedido == 0) return@LaunchedEffect
        val minha = sessao.vez
        val texto = textoPedido
        val falas = falasPedido
        if (falas.isEmpty()) return@LaunchedEffect
        sessao.ocupado = true
        val porQue = Regex("^(por que|porque|explica|como assim)\\b").containsMatchIn(normBroto(texto))
        try {
            sessao.mensagens.add(MensagemBroto(true, texto))
            falas.forEachIndexed { i, fala ->
                delay(if (anima) 250 else 0)
                if (minha != sessao.vez) return@LaunchedEffect
                sessao.digitando = true
                delay(if (anima) minOf(900L, 420L + fala.texto.length * 6L) else 0)
                if (minha != sessao.vez) return@LaunchedEffect
                sessao.digitando = false
                sessao.humor = fala.humor
                val ficha = if (i == 0 && !porQue) motor.ficha(motor.ultimoTema) else null
                sessao.mensagens.add(MensagemBroto(false, fala.texto, ficha))
                delay(if (anima) minOf(1800L, fala.texto.length * 16L) else 0)
                if (minha != sessao.vez) return@LaunchedEffect
            }
        } finally {
            if (minha == sessao.vez) {
                sessao.digitando = false
                sessao.chips = motor.chipsDepois(motor.ultimoTema)
                sessao.ocupado = false
            }
        }
    }
    LaunchedEffect(sessao.mensagens.size, sessao.digitando) { lista.animateScrollTo(lista.maxValue) }

    fun enviar(texto: String, falas: List<FalaBroto>) {
        if (sessao.ocupado || texto.isBlank() || falas.isEmpty()) return
        textoPedido = texto.trim().take(160)
        falasPedido = falas
        pedido++
    }

    val fundo = corDoBroto(sessao.humor)
    Column(Modifier.fillMaxWidth().imePadding()) {
        Voltar(t("Resumo"), voltar)
        Spacer(Modifier.height(8.dp))
        Titulo(t("Broto"))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(fundo).animateContentSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Broto(sessao.humor, 92.dp, descricao = t(BrotoMotor.nomeDoHumor(sessao.humor)))
                Texto(t(BrotoMotor.nomeDoHumor(sessao.humor)), Letra(14f, 20f, 700), Color.White)
            }
            Column(
                Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 280.dp).verticalScroll(lista),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                sessao.mensagens.forEach { Balao(it) }
                if (sessao.digitando) Pontos()
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sessao.chips.forEach { chip ->
                    Chip(t(chip.rotulo), sessao.ocupado) {
                        if (chip.chave != null) {
                            val pronta = motor.respostaPronta(chip.chave) ?: return@Chip
                            enviar(pronta.first, pronta.second)
                        } else if (chip.pergunta != null) {
                            enviar(chip.pergunta, motor.pensa(chip.pergunta))
                        }
                    }
                }
                if (sessao.mensagens.size > 1) Chip(t("Limpar"), sessao.ocupado) { sessao.limpar() }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(
                    digitado,
                    { if (it.length <= 160) digitado = it },
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(999.dp)).background(Color(0x2BFFFFFF)).padding(horizontal = 16.dp, vertical = 12.dp),
                    enabled = !sessao.ocupado,
                    singleLine = true,
                    textStyle = Letra(14f, 20f, 500).estilo().copy(color = Color.White),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        val texto = digitado.trim()
                        if (texto.isNotEmpty()) {
                            digitado = ""
                            enviar(texto, motor.pensa(texto))
                        }
                    }),
                    decorationBox = { campo ->
                        if (digitado.isEmpty()) Texto(t("Pergunte sobre sono, treino, prontidão…"), Letra(14f, 20f, 500), Color(0xB0FFFFFF))
                        campo()
                    }
                )
                Box(
                    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(999.dp)).background(Color.White)
                        .clickable(enabled = !sessao.ocupado) {
                            val texto = digitado.trim()
                            if (texto.isNotEmpty()) {
                                digitado = ""
                                enviar(texto, motor.pensa(texto))
                            }
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) { Texto(t("Enviar"), Letra.botao, Color(0xFF1B1B1F)) }
            }
        }
    }
}

@Composable
private fun Balao(m: MensagemBroto) {
    val forma = if (m.eu) RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp) else RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (m.eu) Alignment.End else Alignment.Start
    ) {
        Column(
            Modifier.widthIn(max = 320.dp).clip(forma).background(if (m.eu) Color.White else Color(0x2BFFFFFF)).padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            m.ficha?.let { ficha ->
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Texto(ficha.valor, Letra(24f, 28f, 800), Color.White)
                    Texto(t(ficha.rotulo), Letra(12f, 16f, 500), Color.White.copy(alpha = 0.8f), Modifier.weight(1f))
                    Texto(t(ficha.apoio), Letra(12f, 16f, 500), Color.White.copy(alpha = 0.8f))
                }
            }
            Texto(m.texto, Letra(14f, 20f, if (m.eu) 700 else 500), if (m.eu) Color(0xFF1B1B1F) else Color.White)
        }
    }
}

@Composable
private fun Pontos() {
    Row(
        Modifier.clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)).background(Color(0x2BFFFFFF)).padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        repeat(3) { Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White)) }
    }
}

@Composable
private fun Chip(texto: String, ocupado: Boolean, acao: () -> Unit) {
    Texto(
        texto,
        Letra(14f, 20f, 700),
        Color.White,
        Modifier.clip(RoundedCornerShape(999.dp)).border(1.dp, Color(0x80FFFFFF), RoundedCornerShape(999.dp))
            .clickable(enabled = !ocupado, onClick = acao)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .heightIn(min = 36.dp)
    )
}
