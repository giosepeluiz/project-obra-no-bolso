package de.arqueirover.obranobolso.ui.comum

import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.nucleo.Compartilhar
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Botão "Enviar para o WhatsApp". `preparar` roda fora da tela principal e devolve
 * os arquivos a enviar; uma lista vazia com `texto` vazio é tratada como erro.
 */
@Composable
fun BotaoWhatsApp(
    texto: String = "",
    modifier: Modifier = Modifier,
    cor: Color = LocalContentColor.current,
    preparar: (Context) -> List<File> = { emptyList() },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val erro = stringResource(R.string.whatsapp_erro)
    IconButton(
        modifier = modifier,
        onClick = {
            scope.launch {
                val arquivos = withContext(Dispatchers.IO) { runCatching { preparar(context) }.getOrDefault(emptyList()) }
                if (!Compartilhar.enviar(context, arquivos, texto)) Toast.makeText(context, erro, Toast.LENGTH_LONG).show()
            }
        },
    ) {
        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = stringResource(R.string.whatsapp_enviar), tint = cor)
    }
}
