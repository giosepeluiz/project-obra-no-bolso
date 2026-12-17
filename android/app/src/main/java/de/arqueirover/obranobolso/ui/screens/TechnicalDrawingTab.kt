package de.arqueirover.obranobolso.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.FotoEntity
import de.arqueirover.obranobolso.ui.common.Vazio
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LIMITE = 3

private tailrec fun Context.atividadeAtual(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.atividadeAtual()
    else -> null
}

/** Copia a imagem para um JPEG próprio, já na orientação correta. */
private suspend fun prepararImagem(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
    val original = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { leitor, info, _ ->
            leitor.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            leitor.setTargetSampleSize((maxOf(info.size.width, info.size.height) / 4096).coerceAtLeast(1))
        }
    } else {
        requireNotNull(context.contentResolver.openInputStream(uri)?.use(BitmapFactory::decodeStream))
    }
    try {
        val destino = File.createTempFile("desenho_", ".jpg", context.cacheDir)
        destino.outputStream().use { original.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        destino
    } finally {
        original.recycle()
    }
}

/** Tela de desenhos técnicos (até 3 por obra), com o mesmo visual da tela de Fotos. */
@Composable
fun DesenhoTecnico(
    fotos: List<FotoEntity>,
    nomes: Map<String, String>,
    acoes: AcoesGaleria,
    acaoExterna: String? = null,
    onAcaoConsumida: () -> Unit = {},
    onFoto: suspend (File) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ocupado by remember { mutableStateOf(false) }
    var aviso by rememberSaveable { mutableStateOf("") }
    val restantes = (LIMITE - fotos.size).coerceAtLeast(0)
    val falha = stringResource(R.string.desenho_tecnico_falha)
    val semDigitalizador = stringResource(R.string.equip_sem_digitalizador)
    val limiteAtingido = stringResource(R.string.camera_limite_atingido).replace("{max}", "$LIMITE")

    fun guardar(imagens: List<Uri>) {
        if (ocupado || imagens.isEmpty()) return
        aviso = ""
        ocupado = true
        scope.launch {
            try {
                imagens.take(restantes).forEach { uri ->
                    val temp = prepararImagem(context, uri)
                    runCatching { onFoto(temp) }.onFailure {
                        temp.delete()
                        throw it
                    }
                }
            } catch (_: Throwable) {
                aviso = falha
            } finally {
                ocupado = false
            }
        }
    }

    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { guardar(it) }
    val digitalizador = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { resultado ->
        val paginas = GmsDocumentScanningResult.fromActivityResultIntent(resultado.data)?.pages ?: return@rememberLauncherForActivityResult
        guardar(paginas.map { it.imageUri })
    }
    fun digitalizar() {
        aviso = ""
        val atividade = context.atividadeAtual() ?: return
        val opcoes = GmsDocumentScannerOptions.Builder()
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setGalleryImportAllowed(false)
            .setPageLimit(restantes)
            .build()
        GmsDocumentScanning.getClient(opcoes).getStartScanIntent(atividade)
            .addOnSuccessListener { digitalizador.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { aviso = semDigitalizador }
    }

    LaunchedEffect(acaoExterna) {
        if (acaoExterna == null) return@LaunchedEffect
        val acao = acaoExterna
        onAcaoConsumida()
        if (restantes <= 0) {
            aviso = limiteAtingido
            return@LaunchedEffect
        }
        if (!ocupado) {
            when (acao) {
                "enviar" -> escolher.launch("image/*")
                "digitalizar" -> digitalizar()
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.desenho_tecnico_titulo),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    "${fotos.size}/$LIMITE",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        if (ocupado) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (aviso.isNotEmpty()) {
            Text(aviso, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (fotos.isEmpty()) {
            Vazio(Icons.Rounded.Architecture, stringResource(R.string.desenho_tecnico_vazio))
        } else {
            Galeria(fotos, nomes, acoes)
        }
    }
}
