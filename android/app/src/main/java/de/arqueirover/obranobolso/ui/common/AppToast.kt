package de.arqueirover.obranobolso.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import kotlin.math.ceil

enum class TipoToast {
    SUCESSO,
    INFO,
    AVISO,
    ERRO,
}

data class ToastItem(
    val id: String,
    val mensagem: String,
    val tipo: TipoToast,
    val duracaoMs: Long = 4_500L,
)

/** Barramento global de notificações amigáveis por Toast no Android. */
object ToastBus {
    private const val LIMITE = 3
    private val _itens = MutableStateFlow<List<ToastItem>>(emptyList())
    val itens: StateFlow<List<ToastItem>> = _itens.asStateFlow()

    fun mostrar(mensagem: String, tipo: TipoToast = TipoToast.INFO, duracaoMs: Long = 4_500L): String {
        val limpo = mensagem.trim()
        if (limpo.isEmpty()) return ""
        val id = UUID.randomUUID().toString()
        _itens.update { atual -> (atual + ToastItem(id, limpo, tipo, duracaoMs)).takeLast(LIMITE) }
        return id
    }

    fun sucesso(mensagem: String, duracaoMs: Long = 4_500L) = mostrar(mensagem, TipoToast.SUCESSO, duracaoMs)
    fun info(mensagem: String, duracaoMs: Long = 4_500L) = mostrar(mensagem, TipoToast.INFO, duracaoMs)
    fun aviso(mensagem: String, duracaoMs: Long = 6_000L) = mostrar(mensagem, TipoToast.AVISO, duracaoMs)
    fun erro(mensagem: String, duracaoMs: Long = 6_500L) = mostrar(mensagem, TipoToast.ERRO, duracaoMs)

    fun fechar(id: String) {
        _itens.update { atual -> atual.filterNot { it.id == id } }
    }
}

@Composable
fun ToastOverlay(modifier: Modifier = Modifier) {
    val itens by ToastBus.itens.collectAsState()
    if (itens.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 84.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        itens.forEach { item ->
            ToastCartaoAndroid(item = item)
        }
    }
}

@Composable
private fun ToastCartaoAndroid(item: ToastItem) {
    var restanteMs by remember(item.id) { mutableLongStateOf(item.duracaoMs) }

    LaunchedEffect(item.id) {
        val passo = 50L
        while (restanteMs > 0L) {
            delay(passo)
            restanteMs = (restanteMs - passo).coerceAtLeast(0L)
        }
        ToastBus.fechar(item.id)
    }

    val (icone, corDestaque) = when (item.tipo) {
        TipoToast.SUCESSO -> Icons.Rounded.CheckCircle to MaterialTheme.colorScheme.primary
        TipoToast.AVISO -> Icons.Rounded.Warning to MaterialTheme.colorScheme.tertiary
        TipoToast.ERRO -> Icons.Rounded.Error to MaterialTheme.colorScheme.error
        TipoToast.INFO -> Icons.Rounded.Info to MaterialTheme.colorScheme.secondary
    }
    val progresso = (restanteMs.toFloat() / item.duracaoMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    val segundos = ceil(restanteMs / 1000.0).toInt().coerceAtLeast(1)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, corDestaque.copy(alpha = 0.35f)),
    ) {
        Box {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = icone,
                        contentDescription = null,
                        tint = corDestaque,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = item.mensagem,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${segundos}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton(
                        onClick = { ToastBus.fechar(item.id) },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.comum_fechar),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { progresso },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)),
                    color = corDestaque,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }
    }
}
