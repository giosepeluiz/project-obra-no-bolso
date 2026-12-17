package de.arqueirover.obranobolso.ui.common

import androidx.compose.runtime.LaunchedEffect
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.PreferenciasStore
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_BYTES = 5 * 1024 * 1024
private const val MAX_LADO = 1024

private fun pasta(context: Context) = File(context.filesDir, "logotipos")

/**
 * Copia a imagem para o app, regravada como PNG: assim só entra o que o Android
 * consegue ler como imagem. Devolve o nome do ficheiro, ou nulo se for recusada.
 */
private fun importar(context: Context, uri: Uri): String? = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)!!.use { entrada ->
        val saida = ByteArrayOutputStream()
        val bloco = ByteArray(16 * 1024)
        while (saida.size() <= MAX_BYTES) {
            val n = entrada.read(bloco)
            if (n < 0) break
            saida.write(bloco, 0, n)
        }
        saida.toByteArray()
    }
    if (bytes.size > MAX_BYTES) return null
    val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, medidas)
    if (medidas.outWidth <= 0 || medidas.outHeight <= 0) return null
    var amostra = 1
    while (maxOf(medidas.outWidth, medidas.outHeight) / amostra > MAX_LADO) amostra *= 2
    val imagem = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = amostra })
        ?: return null
    val dir = pasta(context).apply { mkdirs() }
    val nome = "logo-${System.currentTimeMillis()}.png"
    File(dir, nome).outputStream().use { imagem.compress(Bitmap.CompressFormat.PNG, 100, it) }
    // Ficam o atual e os 3 anteriores.
    dir.listFiles().orEmpty().sortedByDescending { it.name }.drop(4).forEach { it.delete() }
    nome
}.getOrNull()

/** O logotipo da empresa, ou `original` quando não há (ou o ficheiro sumiu). */
@Composable
fun LogotipoOu(nome: String, altura: Int, original: @Composable () -> Unit) {
    val context = LocalContext.current
    var imagem by remember(nome) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(nome) {
        imagem = if (nome.isEmpty()) null else withContext(Dispatchers.IO) { BitmapFactory.decodeFile(File(pasta(context), nome).path) }
    }
    val atual = imagem ?: return original()
    Image(
        bitmap = atual.asImageBitmap(),
        contentDescription = stringResource(R.string.logo_empresa),
        contentScale = ContentScale.Fit,
        // Fundo branco: um logotipo escuro continua visível no tema escuro.
        modifier = Modifier
            .height(altura.dp)
            .widthIn(min = altura.dp, max = (altura * 3).dp)
            .background(Color.White, RoundedCornerShape(8.dp))
            .padding(4.dp),
    )
}

/** Enviar, trocar ou remover o logotipo; trocar e remover pedem dupla confirmação. */
@Composable
fun SecaoLogotipo(atual: String, prefs: PreferenciasStore, scope: CoroutineScope) {
    val context = LocalContext.current
    var recusado by remember { mutableStateOf(false) }
    var escolhido by remember { mutableStateOf<Uri?>(null) }
    var remover by remember { mutableStateOf(false) }

    fun gravar(uri: Uri) {
        scope.launch {
            val nome = withContext(Dispatchers.IO) { importar(context, uri) }
            recusado = nome == null
            if (nome != null) prefs.atualizarLogotipoEmpresa(nome)
        }
    }
    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) if (atual.isEmpty()) gravar(uri) else escolhido = uri
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.logo_apoio), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LogotipoOu(atual, 72) {}
        Button(onClick = { escolher.launch("image/*") }) {
            Text(stringResource(if (atual.isEmpty()) R.string.logo_enviar else R.string.logo_trocar))
        }
        if (atual.isNotEmpty()) {
            OutlinedButton(onClick = { remover = true }) { Text(stringResource(R.string.logo_remover)) }
        }
        if (recusado) Text(stringResource(R.string.logo_recusado), color = MaterialTheme.colorScheme.error)
    }

    escolhido?.let { uri ->
        DuplaConfirmacao(stringResource(R.string.logo_confirmar_trocar), onConfirmar = { gravar(uri) }, onFechar = { escolhido = null })
    }
    if (remover) {
        DuplaConfirmacao(
            stringResource(R.string.logo_confirmar_remover),
            onConfirmar = { scope.launch { prefs.atualizarLogotipoEmpresa("") } },
            onFechar = { remover = false },
        )
    }
}
