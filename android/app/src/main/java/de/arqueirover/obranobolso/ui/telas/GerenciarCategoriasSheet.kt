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
import java.io.ByteArrayOutputStream
import java.io.File

/** Linha do gerenciador, comum a categorias e itens do checklist. */
data class LinhaGerenciador(val id: String, val rotulo: String, val grupo: String)

/** Escolha única em botões empilhados; sem opções, não desenha nada. */
@Composable
private fun Escolhas(opcoes: List<Pair<String, String>>, valor: String, onEscolher: (String) -> Unit) {
    opcoes.forEach { (v, nome) ->
        OutlinedButton(
            onClick = { onEscolher(v) },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        ) { Text((if (v == valor) "✓ " else "") + nome) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GerenciarCategoriasSheet(
    categorias: List<LinhaGerenciador>,
    onFechar: () -> Unit,
    onAdicionar: (rotulo: String, grupo: String, tipo: String) -> Unit,
    onEditar: (String, String, String) -> Unit,
    onExcluir: (String) -> Unit,
    onRestaurarPadroes: () -> Unit,
    titulo: Int = R.string.equipamentos_gerenciar_categorias,
    rotuloNovo: Int = R.string.equipamentos_nova_categoria,
    tituloEditar: Int = R.string.equipamentos_editar_categoria,
    tituloExcluir: Int = R.string.equipamentos_excluir_categoria,
    perguntaExcluir: Int = R.string.equipamentos_confirmar_excluir_cat,
    rotuloRestaurar: Int = R.string.equipamentos_restaurar_padroes,
    grupos: List<Pair<String, String>> = emptyList(),
    tipos: List<Pair<String, String>> = emptyList(),
) {
    var novoTipo by remember { mutableStateOf("simNao") }
    var editGrupo by remember { mutableStateOf("") }
    var novoRotulo by remember { mutableStateOf("") }
    var novoGrupo by remember { mutableStateOf(grupos.firstOrNull()?.first ?: "Cozinha") }
    var editId by remember { mutableStateOf<String?>(null) }
    var editRotulo by remember { mutableStateOf("") }
    var excluirId by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onFechar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(titulo), style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = novoRotulo,
                    onValueChange = { novoRotulo = it },
                    label = { Text(stringResource(rotuloNovo)) },
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = novoRotulo.isNotBlank(),
                    onClick = {
                        onAdicionar(novoRotulo, novoGrupo, novoTipo)
                        novoRotulo = ""
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) { Text(stringResource(R.string.comum_adicionar)) }
            }

            Escolhas(grupos, novoGrupo) { novoGrupo = it }
            Escolhas(tipos, novoTipo) { novoTipo = it }

            categorias.forEach { cat ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val grupo = grupos.firstOrNull { it.first == cat.grupo }?.second ?: cat.grupo
                    Text("${cat.rotulo} ($grupo)", modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            editId = cat.id
                            editRotulo = cat.rotulo
                            editGrupo = cat.grupo
                        },
                        modifier = Modifier.defaultMinSize(48.dp, 48.dp),
                    ) { Icon(Icons.Rounded.Edit, contentDescription = stringResource(tituloEditar)) }
                    IconButton(
                        onClick = { excluirId = cat.id },
                        modifier = Modifier.defaultMinSize(48.dp, 48.dp),
                    ) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(tituloExcluir)) }
                }
            }

            OutlinedButton(
                onClick = onRestaurarPadroes,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
            ) { Text(stringResource(rotuloRestaurar)) }
        }
    }

    editId?.let { id ->
        AlertDialog(
            onDismissRequest = { editId = null },
            title = { Text(stringResource(tituloEditar)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editRotulo, onValueChange = { editRotulo = it }, singleLine = true)
                    Escolhas(grupos, editGrupo) { editGrupo = it }
                }
            },
            confirmButton = {
                Button(
                    enabled = editRotulo.isNotBlank(),
                    onClick = {
                        onEditar(id, editRotulo, editGrupo)
                        editId = null
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) { Text(stringResource(R.string.comum_salvar)) }
            },
            dismissButton = {
                TextButton(onClick = { editId = null }) { Text(stringResource(R.string.comum_cancelar)) }
            },
        )
    }

    excluirId?.let { id ->
        AlertDialog(
            onDismissRequest = { excluirId = null },
            title = { Text(stringResource(tituloExcluir)) },
            text = { Text(stringResource(perguntaExcluir)) },
            confirmButton = {
                Button(
                    onClick = {
                        onExcluir(id)
                        excluirId = null
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) { Text(stringResource(R.string.comum_confirmar)) }
            },
            dismissButton = {
                TextButton(onClick = { excluirId = null }) { Text(stringResource(R.string.comum_cancelar)) }
            },
        )
    }
}
