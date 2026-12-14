package de.arqueirover.obranobolso.ui.telas

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.dados.AppDatabase
import de.arqueirover.obranobolso.dados.ItensObra
import de.arqueirover.obranobolso.dados.CategoriaEquipamentoEntity
import de.arqueirover.obranobolso.dados.ObraEntity
import de.arqueirover.obranobolso.nucleo.ObraRepository
import de.arqueirover.obranobolso.nucleo.RegrasLocal
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import java.io.ByteArrayOutputStream
import java.io.File

@Composable
fun CanvasDesenhoAndroid(
    onSalvar: (titulo: String, pngBytes: ByteArray, quadriculado: Boolean) -> Unit,
) {
    var titulo by remember { mutableStateOf("") }
    var quadriculado by remember { mutableStateOf(true) }
    var confirmarLimpar by remember { mutableStateOf(false) }
    val tracos = remember { mutableStateListOf<List<Offset>>() }
    var area by remember { mutableStateOf(IntSize.Zero) }
    var atual by remember { mutableStateOf<List<Offset>>(emptyList()) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = titulo,
            onValueChange = { titulo = it },
            label = { Text(stringResource(R.string.desenho_titulo_campo)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
            Checkbox(checked = quadriculado, onCheckedChange = { quadriculado = it })
            Text(stringResource(R.string.desenho_quadriculado))
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .onSizeChanged { area = it }
                .background(Color.White, RoundedCornerShape(8.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { p -> atual = listOf(p) },
                        onDrag = { change, _ -> atual = atual + change.position },
                        onDragEnd = {
                            if (atual.isNotEmpty()) tracos.add(atual)
                            atual = emptyList()
                        },
                    )
                },
        ) {
            if (quadriculado) {
                var x = 36f
                while (x < size.width) {
                    drawLine(Color(0x221F3A5F), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += 36f
                }
                var y = 36f
                while (y < size.height) {
                    drawLine(Color(0x221F3A5F), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += 36f
                }
            }
            (tracos + listOf(atual)).forEach { pts ->
                if (pts.size >= 2) {
                    val p = Path().apply {
                        moveTo(pts.first().x, pts.first().y)
                        pts.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(p, Color(0xFF15191E), style = Stroke(width = 6f, cap = StrokeCap.Round))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    if (confirmarLimpar) {
                        tracos.clear()
                        confirmarLimpar = false
                    } else {
                        confirmarLimpar = true
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
            ) {
                Text(
                    if (confirmarLimpar) {
                        stringResource(R.string.comum_confirmar)
                    } else {
                        stringResource(R.string.notas_limpar_desenho)
                    }
                )
            }
            Button(
                enabled = tracos.isNotEmpty(),
                onClick = {
                    val largura = area.width.coerceAtLeast(1)
                    val altura = area.height.coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888)
                    val tela = android.graphics.Canvas(bmp)
                    tela.drawColor(android.graphics.Color.WHITE)
                    val grade = android.graphics.Paint().apply { color = 0x221F3A5F; strokeWidth = 1f }
                    if (quadriculado) {
                        var x = 36f
                        while (x < largura) { tela.drawLine(x, 0f, x, altura.toFloat(), grade); x += 36f }
                        var y = 36f
                        while (y < altura) { tela.drawLine(0f, y, largura.toFloat(), y, grade); y += 36f }
                    }
                    val tinta = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFF15191E.toInt()
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = 6f
                        strokeCap = android.graphics.Paint.Cap.ROUND
                    }
                    tracos.forEach { pts ->
                        for (i in 1 until pts.size) tela.drawLine(pts[i - 1].x, pts[i - 1].y, pts[i].x, pts[i].y, tinta)
                    }
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
                    onSalvar(titulo, baos.toByteArray(), quadriculado)
                },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
            ) { Text(stringResource(R.string.desenho_salvar)) }
        }
    }
}

