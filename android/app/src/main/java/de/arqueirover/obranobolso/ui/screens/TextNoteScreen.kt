package de.arqueirover.obranobolso.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.DocRico
import de.arqueirover.obranobolso.core.TextoRico
import de.arqueirover.obranobolso.ui.common.Bolinha
import de.arqueirover.obranobolso.ui.common.BotaoDock
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.common.EditorCheio
import de.arqueirover.obranobolso.ui.common.GradeOpcoes
import de.arqueirover.obranobolso.ui.common.Icones
import de.arqueirover.obranobolso.ui.common.OpcaoFerramenta
import de.arqueirover.obranobolso.ui.common.Paleta
import de.arqueirover.obranobolso.ui.common.ToastBus
import de.arqueirover.obranobolso.ui.common.corDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Letra manuscrita que já vem com o Android. */
private val MANUSCRITA = FontFamily(Font(DeviceFontFamilyName("casual")))
private fun familia(f: String?): FontFamily? = when (f) {
    "mao" -> MANUSCRITA
    "serif" -> FontFamily.Serif
    "mono" -> FontFamily.Monospace
    else -> null
}

/** A cor mistura-se com a do texto, para se ler também no tema escuro. */
private fun estiloDe(a: String, corTexto: Color): SpanStyle {
    val m = TextoRico.atributos(a)
    val riscos = listOfNotNull(TextDecoration.Underline.takeIf { "s" in m }, TextDecoration.LineThrough.takeIf { "r" in m })
    return SpanStyle(
        fontWeight = FontWeight.Bold.takeIf { "n" in m },
        fontStyle = FontStyle.Italic.takeIf { "i" in m },
        textDecoration = if (riscos.isEmpty()) null else TextDecoration.combine(riscos),
        color = m["c"]?.let { lerp(corTexto, corDe(it), 0.6f) } ?: Color.Unspecified,
        background = m["m"]?.let { corDe(it).copy(alpha = 0.45f) } ?: Color.Unspecified,
        fontSize = when (m["t"]) { "p" -> 0.82.em; "g" -> 1.3.em; "e" -> 1.7.em; else -> TextUnit.Unspecified },
        fontFamily = familia(m["f"]),
    )
}

private fun estiloLinha(e: String): SpanStyle? = when (e) {
    "T" -> SpanStyle(fontSize = 1.6.em, fontWeight = FontWeight.Bold)
    "S" -> SpanStyle(fontSize = 1.25.em, fontWeight = FontWeight.SemiBold)
    else -> null
}

/** O texto tal como é, letra por letra (as posições têm de bater certo com as do teclado). */
private fun pintado(doc: DocRico, corTexto: Color): AnnotatedString = buildAnnotatedString {
    append(doc.t)
    TextoRico.linhas(doc).forEach { l ->
        estiloLinha(l.estilo)?.let { addStyle(it, l.inicio, l.inicio + l.texto.length) }
        var p = l.inicio
        l.trechos.forEach { r ->
            if (r.a.isNotEmpty()) addStyle(estiloDe(r.a, corTexto), p, p + r.t.length)
            p += r.t.length
        }
    }
}

/** Nota escrita para ler: títulos, listas com recuo e cores. */
@Composable
fun TextoFormatado(texto: String, modifier: Modifier = Modifier, estilo: TextStyle = MaterialTheme.typography.bodyMedium, maxLinhas: Int = Int.MAX_VALUE) {
    if ('⟦' !in texto && !Regex("(?m)^\\s*[-–*•] ").containsMatchIn(texto)) {
        Text(texto, modifier, style = estilo, maxLines = maxLinhas)
        return
    }
    val cor = LocalContentColor.current
    val linhas = remember(texto) { TextoRico.linhas(TextoRico.ler(texto)) }
    Column(modifier) {
        linhas.take(maxLinhas).forEach { l ->
            val m = TextoRico.marcaDeLista(l.texto)
            var pular = m?.tamanho ?: 0
            val corpo = buildAnnotatedString {
                val inicio = length
                l.trechos.forEach { r ->
                    val t = r.t.drop(pular)
                    pular -= minOf(pular, r.t.length)
                    pushStyle(estiloDe(r.a, cor))
                    append(t)
                    pop()
                }
                estiloLinha(l.estilo)?.let { addStyle(it, inicio, length) }
            }
            when {
                l.texto.isEmpty() -> Text("", style = estilo)
                m != null -> Row(Modifier.padding(start = (6 + m.recuo.length * 6).dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (m.ordenada) m.marca else "•", style = estilo)
                    Text(corpo, style = estilo)
                }
                else -> Text(corpo, Modifier.padding(bottom = if (l.estilo.isEmpty()) 0.dp else 4.dp), style = if (l.estilo.isEmpty()) estilo else estilo.copy(lineHeight = TextUnit.Unspecified))
            }
        }
    }
}

private class Passo(val doc: DocRico, val sel: TextRange)

/**
 * Nota escrita em tela inteira, nos mesmos moldes da desenhada: as ferramentas ficam no botão flutuante
 * e o rascunho sobrevive ao app fechar.
 */
@Composable
fun TelaNotaTexto(
    chave: String,
    inicial: String,
    rotulo: String,
    /** Pergunta ao alterar uma nota que já existe. */
    confirmar: String?,
    onSalvar: suspend (String) -> Unit,
    onFechar: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val msgRascunho = stringResource(R.string.texto_rascunho)
    val rascunho = remember { Rascunhos.ler(context, chave) }
    var doc by remember { mutableStateOf(TextoRico.ler(rascunho.ifEmpty { inicial })) }
    var campo by remember { mutableStateOf(TextFieldValue(doc.t, TextRange(doc.t.length))) }
    var pendente by remember { mutableStateOf<String?>(null) }
    var passado by remember { mutableStateOf<List<Passo>>(emptyList()) }
    var futuro by remember { mutableStateOf<List<Passo>>(emptyList()) }
    var ultimaVez by remember { mutableLongStateOf(0L) }
    var descartar by remember { mutableStateOf(false) }
    var perguntar by remember { mutableStateOf(false) }
    var salvando by remember { mutableStateOf(false) }
    val foco = remember { FocusRequester() }
    val original = remember { TextoRico.escrever(TextoRico.ler(inicial)) }
    val texto = remember(doc) { TextoRico.escrever(doc) }
    val alterado = texto != original
    val ini = campo.selection.min
    val fim = campo.selection.max

    LaunchedEffect(Unit) {
        if (rascunho.isNotEmpty()) ToastBus.aviso(msgRascunho)
        foco.requestFocus()
    }
    LaunchedEffect(texto) {
        if (!alterado || salvando) return@LaunchedEffect
        delay(400)
        withContext(Dispatchers.IO) { Rascunhos.gravar(context, chave, texto) }
    }

    /** [seguida]: letras digitadas de seguida desfazem-se juntas. */
    fun mudar(novo: DocRico, valor: TextFieldValue, seguida: Boolean = false) {
        val agora = System.currentTimeMillis()
        if (!seguida || agora - ultimaVez > 900 || passado.isEmpty()) passado = (passado + Passo(doc, campo.selection)).takeLast(200)
        ultimaVez = if (seguida) agora else 0L
        futuro = emptyList()
        doc = novo
        campo = valor
    }

    fun formato(novo: DocRico, sel: TextRange = campo.selection) = mudar(novo, TextFieldValue(novo.t, sel))

    fun atributoAqui(): String {
        pendente?.let { return it }
        val p = if (ini == fim && ini > 0 && doc.t[ini - 1] != '\n') ini - 1 else ini
        return doc.a.getOrElse(p) { "" }
    }

    fun aoDigitar(v: TextFieldValue) {
        if (v.text == doc.t) {
            if (v.selection != campo.selection) pendente = null
            campo = v
            return
        }
        val (i, f, novo) = TextoRico.digitado(doc.t, v.text, v.selection.end)
        if (novo == "\n") {
            val (d, pos) = TextoRico.quebrar(doc, i, f)
            mudar(d, TextFieldValue(d.t, TextRange(pos)))
            return
        }
        val d = TextoRico.substituir(doc, i, f, novo, pendente ?: atributoAqui())
        if (novo.isNotEmpty()) pendente = null
        // Passou do limite ou trazia marcas: vale o que ficou no texto, não o que o teclado mostrou.
        val valor = if (d.t == v.text) v else TextFieldValue(d.t, TextRange((i + d.t.length - (doc.t.length - (f - i))).coerceIn(0, d.t.length)))
        mudar(d, valor, seguida = true)
    }

    val marcas = TextoRico.atributos(atributoAqui())
    fun ligado(k: String) = if (ini == fim) k in marcas else TextoRico.temEmTudo(doc, ini, fim, k)
    fun aplicar(k: String, valor: String?) {
        if (ini == fim) pendente = TextoRico.mudarAtributo(atributoAqui(), k, valor) else formato(TextoRico.formatar(doc, ini, fim, k, valor))
    }
    fun andar(volta: Boolean) {
        val alvo = (if (volta) passado.lastOrNull() else futuro.firstOrNull()) ?: return
        val agora = Passo(doc, campo.selection)
        if (volta) { passado = passado.dropLast(1); futuro = listOf(agora) + futuro } else { futuro = futuro.drop(1); passado = passado + agora }
        doc = alvo.doc
        campo = TextFieldValue(alvo.doc.t, alvo.sel)
        pendente = null
    }
    fun limparFormato() {
        val (a, b) = if (ini == fim) {
            (doc.t.lastIndexOf('\n', ini - 1) + 1) to (doc.t.indexOf('\n', ini).let { if (it < 0) doc.t.length else it })
        } else {
            ini to fim
        }
        var d = TextoRico.estilizar(doc, ini, fim, "")
        for (k in "nisrcmtf") d = TextoRico.formatar(d, a, b, "$k", null)
        pendente = null
        formato(d)
    }
    fun salvar() {
        if (salvando) return
        salvando = true
        scope.launch {
            try {
                onSalvar(texto.trim())
                withContext(Dispatchers.IO) { Rascunhos.apagar(context, chave) }
                onFechar()
            } finally {
                salvando = false
            }
        }
    }

    val estilo = TextoRico.estiloEm(doc, ini)
    val corTexto = MaterialTheme.colorScheme.onSurface
    val base = MaterialTheme.typography.bodyLarge.copy(color = corTexto, fontSize = 17.sp, lineHeight = TextUnit.Unspecified)
    val pintar = remember(doc, corTexto) { VisualTransformation { t -> TransformedText(if (t.text == doc.t) pintado(doc, corTexto) else t, OffsetMapping.Identity) } }

    EditorCheio(
        onFechar = { if (alterado) descartar = true else onFechar() },
        onSalvar = { if (confirmar != null && alterado) perguntar = true else if (confirmar != null) onFechar() else salvar() },
        podeSalvar = doc.t.isNotBlank() && !salvando,
        onDesfazer = if (passado.isEmpty()) null else ({ andar(true) }),
        onRefazer = if (futuro.isEmpty()) null else ({ andar(false) }),
        botoes = listOf(
            BotaoDock("estilo", stringResource(R.string.texto_estilo), when (estilo) { "T" -> Icones.Titulo; "S" -> Icones.Subtitulo; else -> Icones.Texto }, estilo.isNotEmpty()) { fechar ->
                GradeOpcoes(
                    listOf(
                        OpcaoFerramenta("T", stringResource(R.string.texto_titulo), Icones.Titulo),
                        OpcaoFerramenta("S", stringResource(R.string.texto_subtitulo), Icones.Subtitulo),
                        OpcaoFerramenta("", stringResource(R.string.texto_corpo), Icones.Texto),
                    ),
                    estilo, 3,
                ) { formato(TextoRico.estilizar(doc, ini, fim, it)); fechar() }
            },
            BotaoDock("formato", stringResource(R.string.texto_negrito), Icones.Negrito, "nisr".any { ligado("$it") }) {
                GradeOpcoes(
                    listOf(
                        OpcaoFerramenta("n", stringResource(R.string.texto_negrito), Icones.Negrito, ligado("n")),
                        OpcaoFerramenta("i", stringResource(R.string.texto_italico), Icones.Italico, ligado("i")),
                        OpcaoFerramenta("s", stringResource(R.string.texto_sublinhado), Icones.Sublinhado, ligado("s")),
                        OpcaoFerramenta("r", stringResource(R.string.texto_riscado), Icones.Riscado, ligado("r")),
                        OpcaoFerramenta("x", stringResource(R.string.texto_limpar), Icones.SemFormato),
                    ),
                    null, 5,
                ) { if (it == "x") limparFormato() else aplicar(it, if (ligado(it)) null else "") }
            },
            BotaoDock("tam", stringResource(R.string.texto_tamanho), Icones.TamanhoTexto, ligado("t")) { fechar ->
                GradeOpcoes(
                    listOf("p" to R.string.texto_tam_p, "" to R.string.texto_tam_n, "g" to R.string.texto_tam_g, "e" to R.string.texto_tam_e).mapIndexed { i, (v, n) ->
                        OpcaoFerramenta(v, stringResource(n)) { Box(Modifier.size(34.dp), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) { Text("A", fontSize = listOf(14, 18, 23, 28)[i].sp) } }
                    },
                    marcas["t"].orEmpty(), 4,
                ) { aplicar("t", it.ifEmpty { null }); fechar() }
            },
            BotaoDock("fonte", stringResource(R.string.texto_fonte), Icones.Fonte, ligado("f")) { fechar ->
                GradeOpcoes(
                    listOf("" to R.string.texto_fonte_padrao, "mao" to R.string.texto_fonte_mao, "serif" to R.string.texto_fonte_serifa, "mono" to R.string.texto_fonte_maquina).map { (v, n) ->
                        OpcaoFerramenta(v, stringResource(n)) { Text("Aa", fontSize = 22.sp, fontFamily = familia(v)) }
                    },
                    marcas["f"].orEmpty(), 4,
                ) { aplicar("f", it.ifEmpty { null }); fechar() }
            },
            BotaoDock("cor", stringResource(R.string.texto_cor), conteudo = {
                Icon(Icones.CorTexto, null, Modifier.size(24.dp), tint = marcas["c"]?.let(::corDe) ?: corTexto)
            }) { fechar ->
                Paleta(marcas["c"]) { aplicar("c", it); fechar() }
                TextButton(onClick = { aplicar("c", null); fechar() }) { Text(stringResource(R.string.texto_corpo)) }
            },
            BotaoDock("realce", stringResource(R.string.texto_realce), Icones.MarcaTexto, conteudo = marcas["m"]?.let { c -> { Bolinha(c, 26.dp) } }) { fechar ->
                Paleta(marcas["m"]) { aplicar("m", it); fechar() }
                TextButton(onClick = { aplicar("m", null); fechar() }) { Text(stringResource(R.string.texto_sem_realce)) }
            },
            BotaoDock("lista", stringResource(R.string.texto_lista), Icones.Lista) { fechar ->
                GradeOpcoes(
                    listOf(OpcaoFerramenta("-", stringResource(R.string.texto_lista), Icones.Lista), OpcaoFerramenta("1", stringResource(R.string.texto_lista_numerada), Icones.ListaNumerada)),
                    null, 2,
                ) {
                    val (d, i, f) = TextoRico.alternarLista(doc, ini, fim, it == "1")
                    formato(d, TextRange(i, f))
                    fechar()
                }
            },
        ),
    ) {
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
                .clickable(remember { MutableInteractionSource() }, indication = null) { foco.requestFocus() },
        ) {
            BasicTextField(
                value = campo,
                onValueChange = ::aoDigitar,
                visualTransformation = pintar,
                textStyle = base,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 80.dp, bottom = 88.dp)
                    .focusRequester(foco)
                    .testTag("textoNota")
                    .semantics { contentDescription = rotulo },
                decorationBox = { interno ->
                    Box(Modifier.fillMaxWidth()) {
                        if (doc.t.isEmpty() && estilo.isEmpty()) Text(rotulo, style = base, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        interno()
                    }
                },
            )
        }
    }

    if (descartar) DialogoDescartar({ descartar = false }) {
        Rascunhos.apagar(context, chave)
        onFechar()
    }
    if (perguntar) DuplaConfirmacao(
        pergunta = confirmar.orEmpty(),
        icone = Icones.Lapis,
        onConfirmar = { salvar() },
        onFechar = { perguntar = false },
    )
}
