package de.arqueirover.obranobolso.ui.telas

import androidx.compose.material.icons.rounded.Storage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.dados.ConfigUsuario
import de.arqueirover.obranobolso.dados.PreferenciasStore
import de.arqueirover.obranobolso.ui.comum.CampoAutomatico
import de.arqueirover.obranobolso.ui.comum.LinhaInterruptor
import de.arqueirover.obranobolso.ui.comum.SecaoLogotipo
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Título de um grupo de opções, com ícone. */
@Composable
private fun Titulo(icone: ImageVector, texto: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(texto, style = MaterialTheme.typography.titleSmall)
    }
}

/** Escolha única numa só linha; `nome` é lido por leitores de tela. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Segmentos(
    opcoes: List<Pair<String, String>>,
    valor: String,
    onEscolher: (String) -> Unit,
    conteudo: @Composable (String, String) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        opcoes.forEachIndexed { i, (id, nome) ->
            SegmentedButton(
                selected = valor == id,
                onClick = { onEscolher(id) },
                shape = SegmentedButtonDefaults.itemShape(i, opcoes.size),
                icon = {},
                modifier = Modifier.semantics { contentDescription = nome },
            ) { conteudo(id, nome) }
        }
    }
}

@Composable
fun ConfiguracoesScreen(
    config: ConfigUsuario,
    prefs: PreferenciasStore,
    scope: CoroutineScope,
    onAbrirGerenciarCategorias: () -> Unit,
) {
    var aba by rememberSaveable { mutableIntStateOf(0) }
    var novaPlanilha by remember { mutableStateOf("") }
    var avisoGoogle by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = aba) {
            listOf(
                Icons.Rounded.Palette to R.string.config_aparencia,
                Icons.Rounded.Tune to R.string.config_opcoes_app,
                Icons.Rounded.PrivacyTip to R.string.config_privacidade,
                Icons.Rounded.Info to R.string.config_sobre,
            ).forEachIndexed { i, (icone, nome) ->
                Tab(
                    selected = aba == i,
                    onClick = { aba = i },
                    icon = { Icon(icone, contentDescription = null) },
                    text = { Text(stringResource(nome), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }

        if (aba == 3) {
            SobreScreen()
            return@Column
        }

        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (aba == 0) {
                Titulo(Icons.Rounded.Palette, stringResource(R.string.config_tema))
                val temas = mapOf(
                    "sistema" to Icons.Rounded.BrightnessAuto,
                    "claro" to Icons.Rounded.LightMode,
                    "escuro" to Icons.Rounded.DarkMode,
                )
                Segmentos(
                    listOf(
                        "sistema" to stringResource(R.string.config_tema_sistema),
                        "claro" to stringResource(R.string.config_tema_claro),
                        "escuro" to stringResource(R.string.config_tema_escuro),
                    ),
                    config.tema,
                    { scope.launch { prefs.atualizarTema(it) } },
                ) { id, nome ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(temas.getValue(id), contentDescription = null)
                        Text(nome, style = MaterialTheme.typography.labelMedium)
                    }
                }

                Titulo(Icons.Rounded.FormatSize, stringResource(R.string.config_fonte))
                val tamanhos = mapOf("pequeno" to 12.sp, "medio" to 15.sp, "grande" to 18.sp, "muito_grande" to 22.sp)
                Segmentos(
                    listOf(
                        "pequeno" to stringResource(R.string.config_fonte_pequeno),
                        "medio" to stringResource(R.string.config_fonte_medio),
                        "grande" to stringResource(R.string.config_fonte_grande),
                        "muito_grande" to stringResource(R.string.config_fonte_muito_grande),
                    ),
                    config.fonte,
                    { scope.launch { prefs.atualizarFonte(it) } },
                ) { id, nome ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("A", fontSize = tamanhos.getValue(id))
                        Text(nome, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }

                Titulo(Icons.Rounded.Language, stringResource(R.string.config_idioma))
                // Cada idioma escrito na própria língua, um por linha.
                Column(Modifier.selectableGroup()) {
                    listOf(
                        "pt-BR" to "Português (Brasil)",
                        "pt-PT" to "Português (Portugal)",
                        "en-GB" to "English (UK)",
                        "es-ES" to "Español (España)",
                    ).forEach { (id, nome) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(selected = config.idioma == id, role = Role.RadioButton) { scope.launch { prefs.atualizarIdioma(id) } }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = config.idioma == id, onClick = null)
                            Text(nome)
                        }
                    }
                }

                HorizontalDivider()
                Titulo(Icons.Rounded.Business, stringResource(R.string.logo_empresa))
                SecaoLogotipo(config.logotipoEmpresa, prefs, scope)
            }

            if (aba == 1) {
                Titulo(Icons.Rounded.Storage, stringResource(R.string.espaco_titulo))
                EspacoEmDisco()
                HorizontalDivider()
                LinhaInterruptor("JPEG XL", config.usarJpegXl, { v -> scope.launch { prefs.atualizarJpegXl(v) } })
                LinhaInterruptor(
                    stringResource(R.string.config_dados_moveis),
                    config.usarDadosMoveis,
                    { v -> scope.launch { prefs.atualizarDadosMoveis(v) } },
                )

                HorizontalDivider()
                Titulo(Icons.Rounded.CloudOff, stringResource(R.string.config_conta_google_opcional))
                OutlinedButton(onClick = { avisoGoogle = true }) { Text(stringResource(R.string.config_conectar_google)) }
                if (avisoGoogle) {
                    Text(
                        text = stringResource(R.string.config_aviso_google_depois),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CampoAutomatico(
                    stringResource(R.string.config_drive_pasta_raiz),
                    config.pastaRaizDrive,
                    120,
                    { scope.launch { prefs.atualizarPastaRaiz(it) } },
                )

                Text(stringResource(R.string.config_planilhas_opcionais), style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = novaPlanilha,
                        onValueChange = { novaPlanilha = it },
                        label = { Text(stringResource(R.string.config_planilha_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        enabled = novaPlanilha.isNotBlank(),
                        onClick = {
                            val atual = config.planilhasJson
                            val atualizado = if (atual == "[]") "[\"${novaPlanilha.trim()}\"]" else atual.dropLast(1) + ",\"${novaPlanilha.trim()}\"]"
                            scope.launch { prefs.atualizarPlanilhas(atualizado) }
                            novaPlanilha = ""
                        },
                    ) { Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.comum_adicionar)) }
                }

                OutlinedButton(onClick = onAbrirGerenciarCategorias) {
                    Icon(Icons.Rounded.Tune, contentDescription = null)
                    Text(" ${stringResource(R.string.equipamentos_gerenciar_categorias)}")
                }
            }

            if (aba == 2) {
                Text(stringResource(R.string.privacidade_resumo), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.config_atualizacao_info), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
