package de.arqueirover.obranobolso.ui.screens

import android.os.StatFs
import android.text.format.Formatter
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Espaço ocupado pelo app neste telemóvel. */
@Composable
fun EspacoEmDisco() {
    val contexto = LocalContext.current
    val uso by produceState<Triple<Long, Long, Long>?>(null) {
        value = withContext(Dispatchers.IO) {
            fun bytes(pasta: File) = pasta.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
            val total = bytes(contexto.filesDir) + bytes(File(contexto.applicationInfo.dataDir, "databases"))
            val disco = StatFs(contexto.filesDir.path)
            Triple(total, disco.availableBytes, disco.totalBytes)
        }
    }
    val (ocupado, livre, total) = uso ?: return
    fun legivel(b: Long) = Formatter.formatShortFileSize(contexto, b)
    Text(stringResource(R.string.espaco_neste_aparelho, legivel(ocupado)))
    // Largura mínima para o pouco espaço continuar visível.
    val fracao = if (ocupado == 0L || total == 0L) 0f else (ocupado.toFloat() / total).coerceAtLeast(0.01f)
    LinearProgressIndicator(progress = { fracao }, modifier = Modifier.fillMaxWidth().height(10.dp))
    Text(
        stringResource(R.string.espaco_livre, legivel(livre), legivel(total)),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
