package de.arqueirover.obranobolso.ui.telas

import android.app.DatePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedCard
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.dados.AppDatabase
import de.arqueirover.obranobolso.dados.TecnicoEntity
import de.arqueirover.obranobolso.nucleo.DadosNovaObra
import de.arqueirover.obranobolso.nucleo.RegrasLocal
import de.arqueirover.obranobolso.nucleo.RegrasObraNova
import de.arqueirover.obranobolso.ui.comum.DuplaConfirmacao
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID
import kotlinx.coroutines.launch
import org.json.JSONObject

private fun lerCatalogo(texto: String): Map<String, List<String>> {
    val json = JSONObject(texto)
    return json.keys().asSequence().associateWith { marca ->
        val cores = json.getJSONArray(marca)
        List(cores.length()) { cores.getString(it) }
    }
}

/** Lista suspensa simples; um valor fora da lista continua visível. */
@Composable
fun CampoEscolha(rotulo: String, valor: String, opcoes: List<Pair<String, String>>, onEscolher: (String) -> Unit, modifier: Modifier = Modifier, comVazio: Boolean = true) {
    var aberta by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { aberta = true }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)) {
            Text("$rotulo: ${opcoes.firstOrNull { it.first == valor }?.second ?: valor.ifEmpty { "—" }}")
        }
        DropdownMenu(expanded = aberta, onDismissRequest = { aberta = false }) {
            (if (comVazio) listOf("" to "—") + opcoes else opcoes).forEach { (v, nome) ->
                DropdownMenuItem(text = { Text(nome) }, onClick = { onEscolher(v); aberta = false })
            }
        }
    }
}

@Composable
private fun Texto(
    rotulo: Int,
    valor: String,
    onMudar: (String) -> Unit,
    modifier: Modifier = Modifier,
    teclado: KeyboardType = KeyboardType.Text,
    linhas: Int = 1,
) {
    OutlinedTextField(
        value = valor,
        onValueChange = { onMudar(it.take(if (linhas == 1) 200 else 2000)) },
        label = { Text(stringResource(rotulo)) },
        singleLine = linhas == 1,
        minLines = linhas,
        keyboardOptions = KeyboardOptions(
            keyboardType = teclado,
            imeAction = if (linhas == 1) ImeAction.Next else ImeAction.Default,
            capitalization = if (teclado == KeyboardType.Text) KeyboardCapitalization.Words else KeyboardCapitalization.None,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun Secao(titulo: Int) {
    HorizontalDivider(Modifier.padding(top = 8.dp))
    Text(stringResource(titulo), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

/** Nova retificação em tela cheia. O nome é montado a partir do FO, cliente e dono. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NovaObraDialog(onFechar: () -> Unit, onCriar: (DadosNovaObra) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { AppDatabase.obter(context).tecnicoDao() }
    val tecnicos by dao.observar().collectAsState(initial = emptyList())
    val materiais = remember {
        runCatching {
            RegrasObraNova.materiais(lerCatalogo(context.resources.openRawResource(R.raw.materiais).bufferedReader().use { it.readText() }))
        }.getOrDefault(emptyList())
    }
    val prefixoOrc = remember { "${LocalDate.now().year % 100}C/" }

    var ehPredio by rememberSaveable { mutableStateOf(false) }
    var fo by rememberSaveable { mutableStateOf("") }
    var orc by rememberSaveable { mutableStateOf(prefixoOrc) }
    var cliente by rememberSaveable { mutableStateOf("") }
    var telefone by rememberSaveable { mutableStateOf("") }
    var dono by rememberSaveable { mutableStateOf("") }
    var telefoneDono by rememberSaveable { mutableStateOf("") }
    var material by rememberSaveable { mutableStateOf("") }
    var espessura by rememberSaveable { mutableStateOf("") }
    var frentes by rememberSaveable { mutableStateOf("") }
    var data by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var tecnico by rememberSaveable { mutableStateOf("") }
    var morada by rememberSaveable { mutableStateOf("") }
    var coord by rememberSaveable { mutableStateOf("") }
    var observacoes by rememberSaveable { mutableStateOf("") }
    var gerenciar by rememberSaveable { mutableStateOf(false) }
    var descartar by rememberSaveable { mutableStateOf(false) }
    val gps = rememberCapturaGps { lat, lon -> coord = String.format(java.util.Locale.ROOT, "%.6f,%.6f", lat, lon) }

    val dados = DadosNovaObra(
        ehPredio = ehPredio, fo = fo, orc = if (orc.trim() == prefixoOrc) "" else orc, cliente = cliente,
        donoDaObra = dono, telefone = telefone, telefoneDono = telefoneDono, material = material,
        espessura = espessura, frentes = frentes, dataVisita = data, tecnico = tecnico, morada = morada,
        coordenada = coord, observacoes = observacoes,
    )

    val preenchido = listOf(fo, cliente, telefone, dono, telefoneDono, material, espessura, frentes, tecnico, morada, coord, observacoes)
        .any { it.isNotBlank() } || orc.trim() != prefixoOrc
    val fechar = { if (preenchido) descartar = true else onFechar() }

    Dialog(onDismissRequest = fechar, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().imePadding()) {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = fechar) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.comum_fechar))
                    }
                    Text(stringResource(R.string.retificacao_nova), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = dados.nome,
                        onValueChange = {},
                        enabled = false,
                        label = { Text(stringResource(R.string.campo_nome)) },
                        placeholder = { Text(stringResource(R.string.campo_nome_automatico)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Secao(R.string.secao_identificacao)
                    Text(stringResource(R.string.campo_tipologia), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !ehPredio, onClick = { ehPredio = false }, label = { Text(stringResource(R.string.lista_tipo_obra)) })
                        FilterChip(selected = ehPredio, onClick = { ehPredio = true }, label = { Text(stringResource(R.string.campo_predio)) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Texto(R.string.campo_fo, fo, { fo = RegrasObraNova.limparFo(it) }, Modifier.weight(2f), KeyboardType.Number)
                        Texto(R.string.campo_orc, orc, { orc = it }, Modifier.weight(3f), KeyboardType.Ascii)
                    }
                    Secao(R.string.secao_pessoas)
                    Texto(R.string.campo_cliente, cliente, { cliente = it })
                    Texto(R.string.campo_telefone, telefone, { telefone = it }, teclado = KeyboardType.Phone)
                    Texto(R.string.campo_dono_obra, dono, { dono = it })
                    Texto(R.string.campo_telefone_dono, telefoneDono, { telefoneDono = it }, teclado = KeyboardType.Phone)

                    Secao(R.string.secao_pedra)
                    Texto(R.string.campo_material, material, { material = it })
                    // As sugestões somem quando o texto já é um material completo.
                    val sugestoes = RegrasObraNova.sugerirMateriais(materiais, material).filter { it != material }
                    if (sugestoes.isNotEmpty()) {
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            sugestoes.forEach { nome ->
                                Text(
                                    nome,
                                    Modifier.fillMaxWidth().clickable { material = nome }.padding(horizontal = 16.dp, vertical = 14.dp),
                                )
                            }
                        }
                    }

                    Text("${stringResource(R.string.campo_espessura)} (cm)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RegrasObraNova.ESPESSURAS.forEach { e ->
                            // Tocar de novo na escolhida limpa o campo.
                            FilterChip(selected = espessura == e, onClick = { espessura = if (espessura == e) "" else e }, label = { Text(e) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { frentes = RegrasObraNova.passoFrentes(frentes, -0.5) }) {
                            Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.frentes_menos))
                        }
                        OutlinedTextField(
                            value = frentes,
                            onValueChange = { v -> frentes = v.replace(',', '.').filter { it.isDigit() || it == '.' }.take(4) },
                            label = { Text("${stringResource(R.string.campo_frentes)} (cm)") },
                            placeholder = { Text("2.5 – 16") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { frentes = RegrasObraNova.passoFrentes(frentes, 0.5) }) {
                            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.frentes_mais))
                        }
                    }

                    Secao(R.string.secao_visita)
                    val idioma = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                    val dia = LocalDate.parse(data)
                    OutlinedButton(
                        onClick = {
                            DatePickerDialog(context, { _, a, m, d -> data = LocalDate.of(a, m + 1, d).toString() }, dia.year, dia.monthValue - 1, dia.dayOfMonth).show()
                        },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp),
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                        Text("  ${stringResource(R.string.campo_data_visita)}: ${DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(idioma).format(dia)}")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CampoEscolha(
                            stringResource(R.string.campo_tecnico),
                            tecnico,
                            tecnicos.map { it.nome to it.nome },
                            { tecnico = it },
                            Modifier.weight(1f),
                        )
                        IconButton(onClick = { gerenciar = true }) {
                            Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.tecnicos_gerenciar))
                        }
                    }

                    Texto(R.string.campo_morada, morada, { morada = it })
                    Texto(R.string.localizacao_colar_link, coord, { coord = it }, teclado = KeyboardType.Uri)
                    OutlinedButton(enabled = !gps.buscando, onClick = gps.capturar, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null)
                        Text("  ${stringResource(if (gps.buscando) R.string.comum_carregando else R.string.localizacao_capturar_agora)}")
                    }
                    if (gps.falha) Text(stringResource(R.string.localizacao_falhou), color = MaterialTheme.colorScheme.error)
                    Texto(R.string.campo_pormenores, observacoes, { observacoes = it }, linhas = 3)
                }
                Button(
                    enabled = dados.nome.isNotBlank(),
                    onClick = { onCriar(dados) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).defaultMinSize(minHeight = 52.dp),
                ) { Text(stringResource(R.string.comum_confirmar)) }
            }
        }
    }

    if (descartar) {
        AlertDialog(
            onDismissRequest = { descartar = false },
            text = { Text(stringResource(R.string.retificacao_descartar)) },
            confirmButton = { TextButton(onClick = onFechar) { Text(stringResource(R.string.comum_descartar)) } },
            dismissButton = { TextButton(onClick = { descartar = false }) { Text(stringResource(R.string.comum_cancelar)) } },
        )
    }

    if (gerenciar) {
        GerenciarTecnicos(
            tecnicos = tecnicos,
            onFechar = { gerenciar = false },
            onSalvar = { scope.launch { dao.salvar(it) } },
            onNovo = { nome ->
                scope.launch { dao.salvar(TecnicoEntity(UUID.randomUUID().toString(), nome)) }
                tecnico = nome
            },
        )
    }
}

/** Criar, renomear e excluir os nomes; renomear e excluir pedem dupla confirmação. */
@Composable
private fun GerenciarTecnicos(
    tecnicos: List<TecnicoEntity>,
    onFechar: () -> Unit,
    onSalvar: (TecnicoEntity) -> Unit,
    onNovo: (String) -> Unit,
) {
    var nome by remember { mutableStateOf("") }
    var editando by remember { mutableStateOf<TecnicoEntity?>(null) }
    var confirmar by remember { mutableStateOf<Pair<Int, TecnicoEntity>?>(null) }

    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(stringResource(R.string.tecnicos_gerenciar)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = nome,
                        onValueChange = { nome = it.take(80) },
                        label = { Text(stringResource(R.string.tecnicos_nome)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(enabled = nome.isNotBlank(), onClick = { onNovo(nome.trim()); nome = "" }) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.comum_adicionar))
                    }
                }
                if (tecnicos.isEmpty()) Text(stringResource(R.string.tecnicos_vazio), Modifier.padding(top = 8.dp))
                tecnicos.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t.nome, Modifier.weight(1f))
                        IconButton(onClick = { editando = t }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "${stringResource(R.string.comum_editar)} ${t.nome}")
                        }
                        IconButton(onClick = { confirmar = R.string.tecnicos_confirmar_excluir to t.copy(excluidoEm = RegrasLocal.agoraIsoUtc()) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "${stringResource(R.string.comum_excluir)} ${t.nome}")
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onFechar) { Text(stringResource(R.string.comum_fechar)) } },
    )

    editando?.let { atual ->
        var novo by remember(atual.id) { mutableStateOf(atual.nome) }
        AlertDialog(
            onDismissRequest = { editando = null },
            text = { OutlinedTextField(value = novo, onValueChange = { novo = it.take(80) }, singleLine = true) },
            confirmButton = {
                Button(
                    enabled = novo.isNotBlank(),
                    onClick = {
                        confirmar = R.string.tecnicos_confirmar_editar to atual.copy(nome = novo.trim())
                        editando = null
                    },
                ) { Text(stringResource(R.string.comum_confirmar)) }
            },
            dismissButton = { TextButton(onClick = { editando = null }) { Text(stringResource(R.string.comum_cancelar)) } },
        )
    }
    confirmar?.let { (pergunta, mudado) ->
        DuplaConfirmacao(stringResource(pergunta), onConfirmar = { onSalvar(mudado) }, onFechar = { confirmar = null })
    }
}
