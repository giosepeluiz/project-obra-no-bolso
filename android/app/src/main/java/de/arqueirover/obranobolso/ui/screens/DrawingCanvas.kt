package de.arqueirover.obranobolso.ui.screens

import de.arqueirover.obranobolso.ui.common.MenuSuspenso
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.LaunchedEffect
import android.graphics.Bitmap
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import java.io.ByteArrayOutputStream

/** Largura de referência: as espessuras ficam iguais às do PC em qualquer ecrã. */
private const val LARGURA_BASE = 860f
private const val GRADE = 36f

private enum class Ferramenta(
    val nome: Int, val icone: ImageVector, val escala: Float, val opacidade: Float, val ponta: Paint.Cap, val granulado: Boolean = false,
) {
    Lapis(R.string.desenho_f_lapis, Icons.Rounded.Edit, 0.7f, 0.75f, Paint.Cap.ROUND),
    Caneta(R.string.desenho_f_caneta, Icons.Rounded.Create, 1f, 1f, Paint.Cap.ROUND),
    Giz(R.string.desenho_f_giz, Icons.Rounded.Gesture, 2.2f, 0.8f, Paint.Cap.ROUND, true),
    Pincel(R.string.desenho_f_pincel, Icons.Rounded.Brush, 3f, 0.5f, Paint.Cap.ROUND),
    Canetao(R.string.desenho_f_canetao, Icons.Rounded.BorderColor, 4f, 0.85f, Paint.Cap.SQUARE),
    Borracha(R.string.desenho_f_borracha, Icons.Rounded.AutoFixNormal, 5f, 1f, Paint.Cap.ROUND),
    Texto(R.string.desenho_f_texto, Icons.Rounded.TextFields, 1f, 1f, Paint.Cap.ROUND),
}

private data class Item(val ferramenta: Ferramenta, val cor: Int, val largura: Int, val pontos: List<Offset>, val texto: String = "")

private val CORES = listOf(
    R.string.desenho_cor_preto to Color(0xFF15191E), R.string.desenho_cor_marinho to Color(0xFF1F3A5F),
    R.string.desenho_cor_azul to Color(0xFF1D6FD1), R.string.desenho_cor_verde to Color(0xFF1E7F4F),
    R.string.desenho_cor_vermelho to Color(0xFFB42318), R.string.desenho_cor_laranja to Color(0xFFD9680A),
    R.string.desenho_cor_amarelo to Color(0xFFE3B23C), R.string.desenho_cor_roxo to Color(0xFF6B3FA0),
    R.string.desenho_cor_castanho to Color(0xFF7A4A21), R.string.desenho_cor_cinza to Color(0xFF6B7280),
)
private val ESPESSURAS = listOf(2, 4, 6, 10, 16)

/** O mesmo desenho serve para o ecrã e para o PNG guardado. */
private fun pintar(tela: android.graphics.Canvas, itens: List<Item>, largura: Int, altura: Int, grade: Boolean) {
    tela.drawColor(android.graphics.Color.WHITE)
    if (grade) {
        val linha = Paint().apply { color = 0x221F3A5F; strokeWidth = 1f }
        var x = GRADE
        while (x < largura) { tela.drawLine(x, 0f, x, altura.toFloat(), linha); x += GRADE }
        var y = GRADE
        while (y < altura) { tela.drawLine(0f, y, largura.toFloat(), y, linha); y += GRADE }
    }
    val escalaTela = largura / LARGURA_BASE
    // Camada própria: a borracha apaga só o que foi desenhado.
    val camada = tela.saveLayer(0f, 0f, largura.toFloat(), altura.toFloat(), null)
    itens.forEach { item ->
        val f = item.ferramenta
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = item.cor }
        if (f == Ferramenta.Texto) {
            p.textSize = (16 + item.largura * 2) * escalaTela
            // Letra manuscrita do próprio Android.
            p.typeface = Typeface.create("casual", Typeface.NORMAL)
            // Texto junto à margem recua para caber; se for maior que o desenho, é comprimido.
            val livre = largura - 8f
            val medida = p.measureText(item.texto)
            if (medida > livre) p.textScaleX = livre / medida
            val x = item.pontos[0].x.coerceAtMost(largura - 4f - p.measureText(item.texto)).coerceAtLeast(4f)
            tela.drawText(item.texto, x, item.pontos[0].y + p.textSize / 3, p)
            return@forEach
        }
        val espessura = item.largura * f.escala * escalaTela
        p.style = Paint.Style.STROKE
        p.strokeCap = f.ponta
        p.strokeJoin = Paint.Join.ROUND
        p.strokeWidth = espessura
        p.alpha = (f.opacidade * 255).toInt()
        if (f == Ferramenta.Borracha) p.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        val passagens = if (f.granulado) listOf(-0.3f, 0f, 0.3f) else listOf(0f)
        passagens.forEachIndexed { n, desvio ->
            val d = desvio * espessura
            if (f.granulado) {
                val u = item.largura * escalaTela
                p.strokeWidth = espessura * 0.45f
                p.pathEffect = DashPathEffect(floatArrayOf(0.5f * u, 2.5f * u), n * u)
            }
            val caminho = android.graphics.Path()
            caminho.moveTo(item.pontos[0].x + d, item.pontos[0].y + d)
            val resto = if (item.pontos.size > 1) item.pontos.drop(1) else item.pontos
            resto.forEach { caminho.lineTo(it.x + d + 0.01f, it.y + d) }
            tela.drawPath(caminho, p)
        }
    }
    tela.restoreToCount(camada)
}

/** Botão com lista suspensa; cada opção mostra um exemplo. */
@Composable
private fun <T> Menu(rotulo: String, opcoes: List<T>, botao: @Composable () -> Unit, linha: @Composable (T) -> Unit, onEscolher: (T) -> Unit) {
    var aberto by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { aberto = true }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { botao() }
        MenuSuspenso(expanded = aberto, onDismissRequest = { aberto = false }) {
            opcoes.forEach { o -> DropdownMenuItem(text = { linha(o) }, onClick = { onEscolher(o); aberto = false }) }
        }
    }
}

@Composable
private fun Bolinha(cor: Color) = Box(Modifier.size(20.dp).background(cor, CircleShape))

@Composable
private fun Amostra(espessura: Int, cor: Color) =
    Box(Modifier.width(40.dp).height((espessura / 1.5f).dp.coerceAtLeast(1.dp)).background(cor, CircleShape))

@Composable
fun CanvasDesenhoAndroid(
    onSalvar: (titulo: String, pngBytes: ByteArray, quadriculado: Boolean) -> Unit,
    onAlterado: (Boolean) -> Unit = {},
    tituloInicial: String = "",
    quadriculadoInicial: Boolean = true,
    fundoInicial: Bitmap? = null,
) {
    var titulo by remember { mutableStateOf(tituloInicial) }
    var quadriculado by remember { mutableStateOf(quadriculadoInicial) }
    var confirmarLimpar by remember { mutableStateOf(false) }
    var ferramenta by remember { mutableStateOf(Ferramenta.Caneta) }
    var cor by remember { mutableStateOf(CORES[0].second) }
    var espessura by remember { mutableIntStateOf(4) }
    var escreverEm by remember { mutableStateOf<Offset?>(null) }
    var texto by remember { mutableStateOf("") }
    val itens = remember { mutableStateListOf<Item>() }
    LaunchedEffect(itens.size, titulo) { onAlterado(itens.isNotEmpty() || titulo != tituloInicial) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    var atual by remember { mutableStateOf<Item?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = titulo,
            onValueChange = { titulo = it },
            label = { Text(stringResource(R.string.desenho_titulo_campo)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Menu(
                stringResource(R.string.desenho_ferramenta),
                Ferramenta.entries,
                botao = { Icon(ferramenta.icone, contentDescription = stringResource(ferramenta.nome)) },
                linha = {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(it.icone, contentDescription = null)
                        Text(stringResource(it.nome))
                    }
                },
            ) { ferramenta = it }
            Menu(
                stringResource(R.string.desenho_cor),
                CORES,
                botao = { Bolinha(cor) },
                linha = {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Bolinha(it.second)
                        Text(stringResource(it.first))
                    }
                },
            ) { cor = it.second }
            Menu(
                stringResource(R.string.desenho_espessura),
                ESPESSURAS,
                botao = {
                    Icon(Icons.Rounded.Straighten, contentDescription = stringResource(R.string.desenho_espessura))
                    Box(Modifier.width(8.dp))
                    Amostra(espessura, cor)
                },
                linha = {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Amostra(it, MaterialTheme.colorScheme.onSurface)
                        Text("$it px")
                    }
                },
            ) { espessura = it }
            IconButton(onClick = { confirmarLimpar = true }, enabled = itens.isNotEmpty()) {
                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.notas_limpar_desenho))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
            Checkbox(checked = quadriculado, onCheckedChange = { quadriculado = it })
            Text(stringResource(R.string.desenho_quadriculado))
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                // Sem o recorte, o fundo branco pintava por cima das ferramentas.
                .clipToBounds()
                .onSizeChanged { area = it }
                .background(Color.White, RoundedCornerShape(8.dp))
                .pointerInput(ferramenta, cor, espessura) {
                    if (ferramenta == Ferramenta.Texto) {
                        detectTapGestures { p -> texto = ""; escreverEm = p }
                    } else {
                        detectDragGestures(
                            onDragStart = { p -> atual = Item(ferramenta, cor.toArgb(), espessura, listOf(p)) },
                            onDrag = { change, _ ->
                                change.consume()
                                atual = atual?.let { it.copy(pontos = it.pontos + change.position) }
                            },
                            onDragEnd = {
                                atual?.let(itens::add)
                                atual = null
                            },
                            onDragCancel = { atual = null },
                        )
                    }
                },
        ) {
            val todos = itens.toList() + listOfNotNull(atual)
            drawIntoCanvas {
                val c = it.nativeCanvas
                if (fundoInicial != null) {
                    c.drawColor(Color.White.toArgb())
                    c.drawBitmap(fundoInicial, null, android.graphics.Rect(0, 0, size.width.toInt(), size.height.toInt()), null)
                    pintar(c, todos, size.width.toInt(), size.height.toInt(), false)
                } else {
                    pintar(c, todos, size.width.toInt(), size.height.toInt(), quadriculado)
                }
            }
        }
        Button(
            enabled = itens.isNotEmpty() || fundoInicial != null,
            onClick = {
                val largura = area.width.coerceAtLeast(1)
                val altura = area.height.coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(bmp)
                if (fundoInicial != null) {
                    c.drawColor(Color.White.toArgb())
                    c.drawBitmap(fundoInicial, null, android.graphics.Rect(0, 0, largura, altura), null)
                    pintar(c, itens, largura, altura, false)
                } else {
                    pintar(c, itens, largura, altura, quadriculado)
                }
                val bytes = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 100, bytes)
                onSalvar(titulo, bytes.toByteArray(), quadriculado)
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        ) { Text(stringResource(R.string.desenho_salvar)) }
    }

    escreverEm?.let { ponto ->
        AlertDialog(
            onDismissRequest = { escreverEm = null },
            title = { Text(stringResource(R.string.desenho_f_texto)) },
            text = { OutlinedTextField(value = texto, onValueChange = { texto = it.take(120) }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                Button(
                    enabled = texto.isNotBlank(),
                    onClick = {
                        itens.add(Item(Ferramenta.Texto, cor.toArgb(), espessura, listOf(ponto), texto.trim()))
                        escreverEm = null
                    },
                ) { Text(stringResource(R.string.comum_adicionar)) }
            },
            dismissButton = { TextButton(onClick = { escreverEm = null }) { Text(stringResource(R.string.comum_cancelar)) } },
        )
    }
    if (confirmarLimpar) {
        DuplaConfirmacao(
            pergunta = stringResource(R.string.desenho_confirmar_limpar),
            onConfirmar = { itens.clear() },
            onFechar = { confirmarLimpar = false },
        )
    }
}
