package de.arqueirover.obranobolso.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.Desenho
import de.arqueirover.obranobolso.core.ItemDesenho
import de.arqueirover.obranobolso.core.Midia
import de.arqueirover.obranobolso.core.RegrasDesenho
import de.arqueirover.obranobolso.data.FotoEntity
import de.arqueirover.obranobolso.data.NotaEntity
import de.arqueirover.obranobolso.ui.common.Bolinha
import de.arqueirover.obranobolso.ui.common.BotaoDock
import de.arqueirover.obranobolso.ui.common.BotaoFerramenta
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.common.EditorCheio
import de.arqueirover.obranobolso.ui.common.GradeOpcoes
import de.arqueirover.obranobolso.ui.common.Icones
import de.arqueirover.obranobolso.ui.common.OpcaoFerramenta
import de.arqueirover.obranobolso.ui.common.Paleta
import de.arqueirover.obranobolso.ui.common.ToastBus
import de.arqueirover.obranobolso.ui.common.atividade
import de.arqueirover.obranobolso.ui.common.corDe
import de.arqueirover.obranobolso.ui.common.rememberQuartos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val ICONES: Map<String, Pair<ImageVector, Int>> = mapOf(
    "lapis" to (Icones.Lapis to R.string.desenho_f_lapis), "caneta" to (Icones.Caneta to R.string.desenho_f_caneta),
    "tinteiro" to (Icones.Tinteiro to R.string.desenho_f_tinteiro), "pincel" to (Icones.Pincel to R.string.desenho_f_pincel),
    "aquarela" to (Icones.Aquarela to R.string.desenho_f_aquarela), "canetao" to (Icones.Marcador to R.string.desenho_f_canetao),
    "marca_texto" to (Icones.MarcaTexto to R.string.desenho_f_marca_texto), "giz" to (Icones.Giz to R.string.desenho_f_giz),
    "spray" to (Icones.Spray to R.string.desenho_f_spray), "linha" to (Icones.Linha to R.string.desenho_f_linha),
    "seta" to (Icones.Seta to R.string.desenho_f_seta), "retangulo" to (Icones.Retangulo to R.string.desenho_f_retangulo),
    "elipse" to (Icones.Elipse to R.string.desenho_f_elipse),
)
private val ICONES_FOLHA: Map<String, Pair<ImageVector, Int>> = mapOf(
    "branca" to (Icones.FolhaBranca to R.string.desenho_folha_branca), "quadriculada" to (Icones.Grade to R.string.desenho_folha_quadriculada),
    "pautada" to (Icones.FolhaPautada to R.string.desenho_folha_pautada), "pontilhada" to (Icones.FolhaPontilhada to R.string.desenho_folha_pontilhada),
    "isometrica" to (Icones.FolhaIsometrica to R.string.desenho_folha_isometrica),
)

/** Rascunho no aparelho: se o app fechar a meio, a nota volta ao abrir de novo. */
object Rascunhos {
    private fun arquivo(context: Context, chave: String) =
        File(File(context.filesDir, "rascunhos").apply { mkdirs() }, chave.filter { it.isLetterOrDigit() || it in "_-" } + ".txt")

    fun ler(context: Context, chave: String): String = runCatching { arquivo(context, chave).takeIf { it.isFile }?.readText() }.getOrNull().orEmpty()

    fun gravar(context: Context, chave: String, texto: String) {
        runCatching {
            val f = arquivo(context, chave)
            val temp = File(f.path + ".tmp")
            temp.writeText(texto)
            temp.renameTo(f)
        }
    }

    fun apagar(context: Context, chave: String) {
        runCatching { arquivo(context, chave).delete() }
    }
}

private fun imagemDe(base64: String?): Bitmap? = base64?.let { b ->
    runCatching { Base64.decode(b, Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull()
}

/** O traço que está na mão; fora do estado do Compose para não refazer a tela a cada ponto. */
private class TracoVivo(val f: String, val cor: String, val e: Float) {
    var p = FloatArray(384)
        private set
    var n = 0
        private set
    private val curva = RegrasDesenho.Curva(f, e)
    val traco get() = curva.traco
    val forma = f in RegrasDesenho.FORMAS

    fun por(x: Float, y: Float, pressao: Float) {
        if (forma && n == 2) n = 1
        if ((n + 1) * 3 > p.size) p = p.copyOf(p.size * 2)
        p[n * 3] = x
        p[n * 3 + 1] = y
        p[n * 3 + 2] = pressao
        n++
        if (!forma && f != "spray") curva.seguir(p, n, fechar = false)
    }

    fun item() = ItemDesenho(f, cor, e, p.copyOf(n * 3))
}

/** Onde a folha está na tela: tamanho, posição e quantos quartos de volta. */
private class Vista {
    private val m = Matrix()
    private val volta = Matrix()
    var z = 1f
        private set
    private var x = 0f
    private var y = 0f
    var giro = 0
        private set
    private var w = 1f
    private var h = 1f

    private fun montar() {
        m.reset()
        m.postTranslate(-w / 2, -h / 2)
        m.postRotate(90f * giro)
        m.postScale(z, z)
        m.postTranslate(x, y)
        m.invert(volta)
    }

    private var tela = IntSize.Zero

    /** Põe a folha inteira à vista. Se nada mudou, fica onde a pessoa a deixou. */
    fun ajustar(w: Float, h: Float, giro: Int, tela: IntSize) {
        if (tela == this.tela && giro == this.giro && w == this.w && h == this.h) return
        this.tela = tela
        this.w = w
        this.h = h
        this.giro = giro
        val deitada = giro % 2 != 0
        z = min(tela.width / (if (deitada) h else w), tela.height / (if (deitada) w else h))
        x = tela.width / 2f
        y = tela.height / 2f
        montar()
    }

    fun mexer(centro: Offset, zoom: Float, desvio: Offset) {
        val novo = (z * zoom).coerceIn(0.2f, 12f)
        x = centro.x - (centro.x - x) * novo / z + desvio.x
        y = centro.y - (centro.y - y) * novo / z + desvio.y
        z = novo
        montar()
    }

    val matriz: Matrix get() = m

    fun naFolha(o: Offset): Offset = floatArrayOf(o.x, o.y).let { volta.mapPoints(it); Offset(it[0], it[1]) }
}

/**
 * Nota desenhada em tela inteira: continua um desenho salvo, com pincéis, cores, régua, folhas e caneta
 * com pressão. A tela não gira; as ferramentas acompanham o aparelho.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TelaDesenho(
    obraId: String,
    nota: NotaEntity?,
    fotos: List<FotoEntity>,
    onSalvar: suspend (titulo: String, png: ByteArray, quadriculado: Boolean) -> Unit,
    onFechar: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val densidade = LocalDensity.current.density
    val quartos = rememberQuartos()
    val msgRascunho = stringResource(R.string.desenho_rascunho)
    val chave = "desenho_${obraId}_${nota?.id ?: "novo"}"

    var tela by remember { mutableStateOf(IntSize.Zero) }
    var desenho by remember { mutableStateOf<Desenho?>(null) }
    var passado by remember { mutableStateOf<List<Desenho>>(emptyList()) }
    var futuro by remember { mutableStateOf<List<Desenho>>(emptyList()) }
    var titulo by remember { mutableStateOf(nota?.texto.orEmpty()) }
    var ferramenta by remember { mutableStateOf("caneta") }
    var cor by remember { mutableStateOf("#15191E") }
    var espessuras by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var recuperado by remember { mutableStateOf(false) }
    var falhou by remember { mutableStateOf(false) }
    var salvando by remember { mutableStateOf(false) }
    var desenhando by remember { mutableStateOf(false) }
    var descartar by remember { mutableStateOf(false) }
    var limpar by remember { mutableStateOf(false) }
    var confirmar by remember { mutableStateOf(false) }
    var escrita by remember { mutableStateOf<Pair<Offset, String>?>(null) }
    /** Muda a cada ponto novo: só a área de desenho o lê, e só ela é repintada. */
    var quadro by remember { mutableIntStateOf(0) }
    var camada by remember { mutableStateOf<CamadaDesenho?>(null) }
    var imagemFundo by remember { mutableStateOf<Bitmap?>(null) }
    val vista = remember { Vista() }
    val vivo = remember { arrayOfNulls<TracoVivo>(1) }
    val espessura = espessuras[ferramenta] ?: 4
    val alterado = passado.isNotEmpty() || recuperado || titulo != nota?.texto.orEmpty()

    // Sem as barras do sistema a folha ocupa tudo, e um traço na borda não fecha a tela sem querer.
    val view = LocalView.current
    DisposableEffect(Unit) {
        val janela = context.atividade()?.window
        val barras = janela?.let { WindowCompat.getInsetsController(it, view) }
        barras?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        barras?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { barras?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    // Abre: o rascunho que ficou por salvar, os traços guardados no PNG, a imagem antiga ou uma folha nova.
    LaunchedEffect(tela != IntSize.Zero) {
        if (tela == IntSize.Zero || desenho != null) return@LaunchedEffect
        val rascunho = withContext(Dispatchers.IO) { RegrasDesenho.ler(Rascunhos.ler(context, chave)) }
        val guardado = if (nota == null) null else withContext(Dispatchers.IO) { abrirNota(nota) }
        if (nota != null && guardado == null && rascunho == null) {
            // Sem o arquivo não se abre em branco: salvar assim apagava o desenho.
            falhou = true
            return@LaunchedEffect
        }
        recuperado = rascunho != null
        if (recuperado) ToastBus.aviso(msgRascunho)
        val (w, h) = (tela.width / densidade to tela.height / densidade).let { if (quartos % 2 != 0) it.second to it.first else it }
        desenho = rascunho ?: guardado ?: Desenho(w, h, "quadriculada")
    }

    // A folha vazia acompanha o aparelho; uma já desenhada só vira se assim couber melhor. Depois fica quieta, como papel.
    val vazia = nota == null && desenho?.vazio == true
    LaunchedEffect(tela, quartos, desenho == null, vazia) {
        val d = desenho ?: return@LaunchedEffect
        if (tela == IntSize.Zero) return@LaunchedEffect
        val telaDeitada = tela.width > tela.height
        val paraCaber = (d.w > d.h) != telaDeitada
        if (vazia) {
            val (w, h) = (tela.width / densidade to tela.height / densidade).let { if (quartos % 2 != 0) it.second to it.first else it }
            if (d.w != w || d.h != h) desenho = d.com(w = w, h = h)
            vista.ajustar(w, h, quartos, tela)
        } else {
            val cabe = (vista.giro % 2 != 0) == paraCaber
            vista.ajustar(d.w, d.h, if (!cabe && (quartos % 2 != 0) == paraCaber) quartos else vista.giro, tela)
        }
        quadro++
    }

    LaunchedEffect(desenho?.fundo) {
        val fundo = desenho?.fundo
        imagemFundo = withContext(Dispatchers.IO) { imagemDe(fundo) }
        quadro++
    }
    // Um de cada vez, na ordem: o que é novo pinta-se por cima; desfazer e limpar refazem.
    LaunchedEffect(Unit) {
        var baseTexto: String? = null
        var base: Bitmap? = null
        snapshotFlow { desenho }.collect { d ->
            d ?: return@collect
            withContext(Dispatchers.Default) {
                if (d.base != baseTexto) {
                    baseTexto = d.base
                    base = imagemDe(d.base)
                }
                val atual = camada
                if (atual == null || atual.w != d.w || atual.h != d.h || !atual.acompanhar(d.itens, base)) {
                    camada = CamadaDesenho(d.w, d.h).comecar(base).apply { acompanhar(d.itens, base) }
                }
            }
            quadro++
        }
    }
    LaunchedEffect(desenho, passado.isEmpty()) {
        val d = desenho ?: return@LaunchedEffect
        if (passado.isEmpty()) return@LaunchedEffect
        delay(600)
        withContext(Dispatchers.IO) { Rascunhos.gravar(context, chave, RegrasDesenho.escrever(d)) }
    }

    fun mudar(novo: Desenho) {
        val d = desenho ?: return
        passado = (passado + d).takeLast(200)
        futuro = emptyList()
        desenho = novo
    }

    fun gravarTexto() {
        val (onde, texto) = escrita ?: return
        escrita = null
        val d = desenho ?: return
        if (texto.isNotBlank()) mudar(d.com(itens = d.itens + ItemDesenho("texto", cor, (espessuras["texto"] ?: 4).toFloat(), floatArrayOf(onde.x, onde.y, 0.5f), texto.trim())))
    }

    fun soltar(cancelou: Boolean) {
        val v = vivo[0]
        vivo[0] = null
        desenhando = false
        val d = desenho
        if (!cancelou && v != null && d != null && (!v.forma || v.n >= 2)) mudar(d.com(itens = d.itens + v.item()))
        quadro++
    }

    fun salvar() {
        val d = desenho ?: return
        if (salvando) return
        salvando = true
        scope.launch {
            try {
                val png = withContext(Dispatchers.Default) {
                    // Pinta outra vez do zero: a imagem guardada nunca depende do que estava na tela.
                    val base = imagemDe(d.base)
                    val final = CamadaDesenho(d.w, d.h).comecar(base).apply { acompanhar(d.itens, base) }
                        .imagemFinal(d.folha, imagemDe(d.fundo))
                    val saida = ByteArrayOutputStream()
                    final.compress(Bitmap.CompressFormat.PNG, 100, saida)
                    RegrasDesenho.guardarNoPng(saida.toByteArray(), RegrasDesenho.escrever(d))
                }
                onSalvar(titulo, png, d.folha == "quadriculada")
                withContext(Dispatchers.IO) { Rascunhos.apagar(context, chave) }
                onFechar()
            } finally {
                salvando = false
            }
        }
    }

    fun porFundo(foto: FotoEntity?) {
        if (foto == null) {
            desenho?.let { mudar(it.com(fundo = null)) }
            return
        }
        scope.launch {
            // A foto vai dentro do desenho, reduzida, para aparecer igual no PC.
            val dados = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = Midia.jpegDaFoto(context, foto)?.let { Midia.decodificar(it, 1600) } ?: return@runCatching null
                    val saida = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 85, saida)
                    Base64.encodeToString(saida.toByteArray(), Base64.NO_WRAP)
                }.getOrNull()
            }
            if (dados != null) desenho?.let { mudar(it.com(fundo = dados)) }
        }
    }

    val nomeDe: @Composable (String) -> String = { stringResource(ICONES.getValue(it).second) }
    @Composable
    fun opcoes(lista: List<String>) = lista.map { OpcaoFerramenta(it, nomeDe(it), ICONES.getValue(it).first) }
    val pincel = ferramenta in RegrasDesenho.PINCEIS
    val forma = ferramenta in RegrasDesenho.FORMAS
    fun escolher(f: String) {
        gravarTexto()
        ferramenta = f
    }

    EditorCheio(
        quartos = quartos,
        titulo = titulo,
        onTitulo = { titulo = it },
        apagado = desenhando,
        onFechar = { if (alterado) descartar = true else onFechar() },
        podeSalvar = !salvando && desenho?.let { !it.vazio || nota != null } == true,
        onSalvar = {
            gravarTexto()
            if (nota != null) confirmar = true else salvar()
        },
        onDesfazer = if (passado.isEmpty()) null else ({
            desenho?.let { futuro = listOf(it) + futuro }
            desenho = passado.last()
            passado = passado.dropLast(1)
        }),
        onRefazer = if (futuro.isEmpty()) null else ({
            desenho?.let { passado = passado + it }
            desenho = futuro.first()
            futuro = futuro.drop(1)
        }),
        extra = { angulo ->
            BotaoFerramenta(Icones.Lixo, stringResource(R.string.notas_limpar_desenho), angulo, cor = MaterialTheme.colorScheme.error, ligado = desenho?.vazio == false) { limpar = true }
        },
        botoes = listOfNotNull(
            BotaoDock("pinceis", stringResource(R.string.desenho_pinceis), ICONES.getValue(if (pincel) ferramenta else "pincel").first, pincel) { fechar ->
                GradeOpcoes(opcoes(RegrasDesenho.PINCEIS), ferramenta, 3) { escolher(it); fechar() }
            },
            BotaoDock("formas", stringResource(R.string.desenho_formas), if (forma) ICONES.getValue(ferramenta).first else Icones.Formas, forma) { fechar ->
                GradeOpcoes(opcoes(RegrasDesenho.FORMAS), ferramenta, 4) { escolher(it); fechar() }
            },
            BotaoDock("texto", stringResource(R.string.desenho_f_texto), Icones.Texto, ferramenta == "texto", agir = { escolher("texto") }),
            BotaoDock("borracha", stringResource(R.string.desenho_f_borracha), Icones.Borracha, ferramenta == "borracha", agir = { escolher("borracha") }),
            BotaoDock("cor", stringResource(R.string.desenho_cor), conteudo = { Bolinha(cor, 26.dp) }) { fechar -> Paleta(cor) { cor = it; fechar() } },
            BotaoDock(
                "espessura", stringResource(R.string.desenho_espessura),
                conteudo = {
                    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.width(26.dp).height(espessura.coerceIn(1, 18).dp).background(MaterialTheme.colorScheme.onSurface, CircleShape))
                    }
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(espessura.dp).background(corDe(if (ferramenta == "borracha") "#A9B0B8" else cor), CircleShape))
                    }
                    Slider(
                        value = espessura.toFloat(),
                        onValueChange = { espessuras = espessuras + (ferramenta to it.roundToInt()) },
                        valueRange = 1f..RegrasDesenho.ESPESSURA_MAX.toFloat(),
                        modifier = Modifier.weight(1f).testTag("regua"),
                    )
                    Text("$espessura", Modifier.width(28.dp), fontWeight = FontWeight.SemiBold)
                }
            },
            BotaoDock("folha", stringResource(R.string.desenho_folha), ICONES_FOLHA.getValue(desenho?.folha ?: "branca").first) { fechar ->
                GradeOpcoes(RegrasDesenho.FOLHAS.map { OpcaoFerramenta(it, stringResource(ICONES_FOLHA.getValue(it).second), ICONES_FOLHA.getValue(it).first) }, desenho?.folha, 3) { f ->
                    desenho?.let { if (it.folha != f) mudar(it.com(folha = f)) }
                    fechar()
                }
            },
            if (fotos.isEmpty()) null else BotaoDock("foto", stringResource(R.string.desenho_foto_fundo), Icones.Imagem, desenho?.fundo != null) { fechar ->
                EscolherFoto(fotos) { porFundo(it); fechar() }
            },
        ),
    ) {
        val corMesa = MaterialTheme.colorScheme.surfaceVariant
        Canvas(
            Modifier
                .fillMaxSize()
                .background(corMesa)
                .testTag("folha")
                .onSizeChanged { tela = it }
                .pointerInput(Unit) {
                    // Depois de usar a caneta, o dedo só mexe a folha: a mão pousada não risca.
                    var temCaneta = false
                    awaitEachGesture {
                        val primeiro = awaitFirstDown(requireUnconsumed = false)
                        if (desenho == null) return@awaitEachGesture
                        val caneta = primeiro.type == PointerType.Stylus || primeiro.type == PointerType.Eraser
                        if (caneta) temCaneta = true
                        val apagar = primeiro.type == PointerType.Eraser || (primeiro.type == PointerType.Stylus && currentEvent.buttons.isSecondaryPressed)
                        var mexendo = temCaneta && !caneta
                        var velocidade = 0.5f
                        var antes: Offset = primeiro.position
                        var antesMs = primeiro.uptimeMillis

                        fun pressao(c: PointerInputChange, dist: Float, ms: Long): Float {
                            if (caneta && c.pressure > 0f) return c.pressure.coerceIn(0.02f, 1f)
                            // Com o dedo não há pressão: o traço rápido sai mais fino.
                            if (vivo[0]?.f != "pincel" && vivo[0]?.f != "tinteiro") return 0.5f
                            val v = dist / densidade / max(1L, ms)
                            velocidade = velocidade * 0.75f + (0.85f - v * 0.35f).coerceIn(0.15f, 0.9f) * 0.25f
                            return velocidade
                        }

                        if (ferramenta == "texto" && !apagar && !mexendo) {
                            val onde = primeiro.position
                            var moveu = false
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.changes.count { it.pressed } > 1) { mexendo = true; break }
                                if (ev.changes.any { (it.position - onde).getDistance() > viewConfiguration.touchSlop }) moveu = true
                                if (ev.changes.none { it.pressed }) break
                            }
                            if (!mexendo) {
                                if (!moveu) {
                                    gravarTexto()
                                    escrita = vista.naFolha(onde) to ""
                                }
                                return@awaitEachGesture
                            }
                        }
                        if (!mexendo) {
                            val f = if (apagar) "borracha" else ferramenta
                            val o = vista.naFolha(primeiro.position)
                            vivo[0] = TracoVivo(f, cor, (espessuras[f] ?: 4).toFloat())
                            vivo[0]?.por(o.x, o.y, pressao(primeiro, 0f, 0))
                            desenhando = true
                            quadro++
                        }
                        try {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val dedos = ev.changes.filter { it.pressed }
                                if (!mexendo && !caneta && dedos.size > 1) {
                                    // O segundo dedo troca o traço por aproximar e mover.
                                    soltar(cancelou = true)
                                    mexendo = true
                                }
                                if (mexendo) {
                                    if (dedos.isEmpty()) break
                                    val centro = ev.calculateCentroid(useCurrent = false)
                                    if (centro != Offset.Unspecified) {
                                        vista.mexer(centro, ev.calculateZoom(), ev.calculatePan())
                                        quadro++
                                    }
                                    ev.changes.forEach { it.consume() }
                                    continue
                                }
                                val c = ev.changes.firstOrNull { it.id == primeiro.id } ?: break
                                val v = vivo[0] ?: break
                                if (c.positionChanged()) {
                                    val pontos = c.historical.map { it.position to it.uptimeMillis } + (c.position to c.uptimeMillis)
                                    for ((onde, ms) in pontos) {
                                        val dist = hypot(onde.x - antes.x, onde.y - antes.y)
                                        if (!v.forma && dist < 1.2f * densidade) continue
                                        val o = vista.naFolha(onde)
                                        val (x, y) = if (v.f == "linha" || v.f == "seta") RegrasDesenho.endireitar(v.p[0], v.p[1], o.x, o.y) else o.x to o.y
                                        v.por(x, y, pressao(c, dist, ms - antesMs))
                                        antes = onde
                                        antesMs = ms
                                    }
                                    quadro++
                                }
                                c.consume()
                                if (!c.pressed) {
                                    soltar(cancelou = false)
                                    break
                                }
                            }
                        } finally {
                            if (vivo[0] != null) soltar(cancelou = true)
                        }
                    }
                },
        ) {
            quadro
            val d = desenho ?: return@Canvas
            drawIntoCanvas { c ->
                val tl = c.nativeCanvas
                tl.save()
                tl.concat(vista.matriz)
                PinturaDesenho.folha(tl, d.folha, d.w, d.h)
                tl.clipRect(0f, 0f, d.w, d.h)
                imagemFundo?.let { PinturaDesenho.fundo(tl, it, d.w, d.h) }
                val feita = camada
                val falta = feita?.let { f -> if (f.pintados.size <= d.itens.size) d.itens.drop(f.pintados.size) else emptyList() }.orEmpty()
                val v = vivo[0]
                // Numa camada à parte, a borracha apaga o desenho e não a folha.
                val n = tl.saveLayer(0f, 0f, d.w, d.h, null)
                feita?.let { PinturaDesenho.imagem(tl, it.bmp, d.w, d.h) }
                falta.takeLast(3).forEach { PinturaDesenho.item(tl, it, d.w) }
                when {
                    v == null -> Unit
                    v.forma || v.f == "spray" -> PinturaDesenho.item(tl, v.item(), d.w)
                    else -> PinturaDesenho.vivo(tl, v.f, android.graphics.Color.parseColor(v.cor), v.traco)
                }
                escrita?.let { (onde, texto) ->
                    PinturaDesenho.item(tl, ItemDesenho("texto", cor, espessura.toFloat(), floatArrayOf(onde.x, onde.y, 0.5f), texto.ifEmpty { "|" }), d.w)
                }
                tl.restoreToCount(n)
                tl.restore()
            }
        }
        if (falhou) {
            Surface(Modifier.align(Alignment.Center).padding(32.dp), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
                Text(stringResource(R.string.desenho_falha_abrir), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        escrita?.let { (onde, texto) ->
            val foco = remember { FocusRequester() }
            LaunchedEffect(onde) { foco.requestFocus() }
            Surface(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 12.dp,
            ) {
                Row(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = texto,
                        onValueChange = { escrita = onde to it.take(120) },
                        singleLine = true,
                        label = { Text(stringResource(R.string.desenho_f_texto)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { gravarTexto() }),
                        modifier = Modifier.weight(1f).focusRequester(foco),
                    )
                    IconButton(onClick = { gravarTexto() }) { Icon(Icones.Certo, stringResource(R.string.comum_confirmar), tint = MaterialTheme.colorScheme.primary) }
                }
            }
        }
    }

    if (descartar) DialogoDescartar({ descartar = false }) {
        Rascunhos.apagar(context, chave)
        onFechar()
    }
    if (limpar) DuplaConfirmacao(
        pergunta = stringResource(R.string.notas_confirmar_limpar_desenho),
        onConfirmar = { desenho?.let { mudar(it.com(base = null, fundo = null, itens = emptyList())) } },
        onFechar = { limpar = false },
    )
    if (confirmar) DuplaConfirmacao(
        pergunta = stringResource(R.string.notas_confirmar_editar),
        icone = Icones.Lapis,
        onConfirmar = { salvar() },
        onFechar = { confirmar = false },
    )
}

/** Traços guardados no PNG; num desenho antigo, a própria imagem serve de base. */
internal fun abrirNota(nota: NotaEntity): Desenho? = runCatching {
    val png = nota.desenhoCaminhoPng?.let(::File)?.takeIf { it.isFile && it.length() > 0 }?.readBytes() ?: return null
    RegrasDesenho.lerDoPng(png)?.let { return it }
    val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(png, 0, png.size, medidas)
    if (medidas.outWidth <= 0) return null
    val z = if (medidas.outWidth > 1400) 2f else 1f
    Desenho(medidas.outWidth / z, medidas.outHeight / z, "branca", base = Base64.encodeToString(png, Base64.NO_WRAP))
}.getOrNull()

@Composable
private fun EscolherFoto(fotos: List<FotoEntity>, onEscolher: (FotoEntity?) -> Unit) {
    val context = LocalContext.current
    (listOf<FotoEntity?>(null) + fotos.take(60)).chunked(4).forEach { linha ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            linha.forEach { f ->
                Box(
                    Modifier.size(72.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)).clickable { onEscolher(f) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (f == null) {
                        Text(stringResource(R.string.desenho_sem_foto_fundo), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(4.dp))
                    } else {
                        val mini by produceState<Bitmap?>(null, f.id) { value = withContext(Dispatchers.IO) { runCatching { Midia.miniatura(context, f) }.getOrNull() } }
                        mini?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                }
            }
        }
    }
}
