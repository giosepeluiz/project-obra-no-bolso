package de.arqueirover.obranobolso.ui.comum

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Um destino da barra inferior. */
data class ItemBarra(
    val icone: ImageVector,
    val rotulo: String,
    val selecionado: Boolean,
    val contador: Int = 0,
    val onClick: () -> Unit,
)

/** Ação principal, em destaque no centro da barra. */
data class AcaoCentral(val icone: ImageVector, val rotulo: String, val onClick: () -> Unit)

/** Barra inferior no estilo de rede social: destinos dos lados e a ação principal no meio. */
@Composable
fun BarraInferior(itens: List<ItemBarra>, central: AcaoCentral?) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().height(68.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val meio = itens.size / 2
            itens.forEachIndexed { i, item ->
                if (i == meio && central != null) {
                    FilledIconButton(onClick = central.onClick, modifier = Modifier.padding(horizontal = 6.dp).size(56.dp)) {
                        Icon(central.icone, contentDescription = central.rotulo, modifier = Modifier.size(30.dp))
                    }
                }
                val cor = if (item.selecionado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .selectable(selected = item.selecionado, role = Role.Tab, onClick = item.onClick)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BadgedBox(badge = { if (item.contador > 0) Badge { Text("${item.contador}") } }) {
                        Icon(item.icone, contentDescription = null, tint = cor)
                    }
                    Text(
                        item.rotulo,
                        style = MaterialTheme.typography.labelSmall,
                        color = cor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Aviso de "ainda não há nada", no meio do espaço disponível. */
@Composable
fun Vazio(icone: ImageVector, texto: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icone, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/** Duas perguntas seguidas antes de apagar ou alterar algo já guardado. */
@Composable
fun DuplaConfirmacao(pergunta: String, onConfirmar: () -> Unit, onFechar: () -> Unit) {
    var segunda by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onFechar,
        icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
        text = { Text(if (segunda) stringResource(R.string.comum_dupla_confirmacao) else pergunta) },
        confirmButton = {
            Button(
                onClick = {
                    if (segunda) {
                        onConfirmar()
                        onFechar()
                    } else {
                        segunda = true
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(R.string.comum_confirmar)) }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text(stringResource(R.string.comum_cancelar)) } },
    )
}

/** Linha com interruptor liga/desliga; `extra` fica ao lado do nome (ex.: lado esquerdo ou direito). */
@Composable
fun LinhaInterruptor(
    rotulo: String,
    ligado: Boolean,
    onMudar: (Boolean) -> Unit,
    apoio: String? = null,
    extra: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(rotulo)
            apoio?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        extra()
        Spacer(Modifier.width(8.dp))
        Switch(checked = ligado, onCheckedChange = onMudar)
    }
}

/** Campo que grava sozinho: ao concluir no teclado, ao perder o foco ou ao sair da tela. */
@Composable
fun CampoAutomatico(rotulo: String, inicial: String, limite: Int, onGravar: (String) -> Unit, modifier: Modifier = Modifier) {
    var texto by remember(inicial) { mutableStateOf(inicial) }
    var focado by remember { mutableStateOf(false) }
    val foco = LocalFocusManager.current
    val atual by rememberUpdatedState(texto)
    val gravar by rememberUpdatedState(onGravar)
    var gravado by remember(inicial) { mutableStateOf(inicial) }
    fun guardar() {
        val novo = atual.trim()
        if (novo != gravado) {
            gravado = novo
            gravar(novo)
        }
    }
    DisposableEffect(Unit) { onDispose { guardar() } }
    OutlinedTextField(
        value = texto,
        onValueChange = { texto = it.take(limite) },
        label = { Text(rotulo) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { foco.clearFocus() }),
        modifier = modifier.fillMaxWidth().onFocusChanged {
            if (focado && !it.isFocused) guardar()
            focado = it.isFocused
        },
    )
}

/** Data e hora legíveis, no fuso do aparelho e no idioma do app. */
@Composable
fun dataLegivel(iso: String): String {
    val idioma = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return remember(iso, idioma) {
        runCatching {
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                .withLocale(idioma)
                .withZone(ZoneId.systemDefault())
                .format(Instant.parse(iso))
        }.getOrDefault(iso)
    }
}
