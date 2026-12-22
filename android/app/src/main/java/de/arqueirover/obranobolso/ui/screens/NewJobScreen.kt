package de.arqueirover.obranobolso.ui.screens

import de.arqueirover.obranobolso.ui.common.Icones
import de.arqueirover.obranobolso.ui.common.MenuSuspenso
import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.data.TecnicoEntity
import de.arqueirover.obranobolso.core.DadosNovaObra
import de.arqueirover.obranobolso.core.LeitorPlanilha
import de.arqueirover.obranobolso.core.ErroPredio
import de.arqueirover.obranobolso.core.RegrasLocal
import de.arqueirover.obranobolso.core.RegrasPredio
import de.arqueirover.obranobolso.core.CodigoObra
import de.arqueirover.obranobolso.core.RegrasObraNova
import de.arqueirover.obranobolso.data.PreferenciasStore
import kotlinx.coroutines.flow.map
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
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

/** Select box alinhado aos demais campos: mostra rótulo + seta à direita quando vazio e substitui pelo item escolhido. */
@Composable
fun CampoEscolha(rotulo: String, valor: String, opcoes: List<Pair<String, String>>, onEscolher: (String) -> Unit, modifier: Modifier = Modifier, comVazio: Boolean = true) {
    var aberta by remember { mutableStateOf(false) }
    val selecionado = opcoes.firstOrNull { it.first == valor }?.second ?: valor
    Box(modifier) {
        Surface(
            shape = FormaBotao,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .clickable { aberta = true },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selecionado.isEmpty()) {
                    Text(
                        rotulo,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        Icones.VBaixo,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        selecionado,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        MenuSuspenso(expanded = aberta, onDismissRequest = { aberta = false }) {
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
    /** Quando preenchido, vale no lugar do texto do recurso (nome do código escolhido pela pessoa). */
    rotuloTexto: String? = null,
    /** Num apartamento: o que está no prédio. Diferente disso, a tela avisa; vazio volta a segui-lo. */
    doPredio: String? = null,
) {
    val difere = doPredio != null && valor.trim() != doPredio.trim()
    OutlinedTextField(
        value = valor,
        onValueChange = { onMudar(it.take(if (linhas == 1) 200 else 2000)) },
        label = { Text(rotuloTexto ?: stringResource(rotulo)) },
        supportingText = if (difere) { { AvisoDiferente(valor, doPredio, 0.dp) } } else null,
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

/** O mesmo aviso dos campos de texto, para os que são de escolher. */
@Composable
private fun AvisoDiferente(valor: String, doPredio: String?, recuo: androidx.compose.ui.unit.Dp = 16.dp) {
    if (doPredio == null || valor.trim() == doPredio.trim()) return
    Text(
        (if (valor.isBlank()) "" else stringResource(R.string.predio_diferente) + ". ") +
            stringResource(R.string.predio_valor_predio).replace("{valor}", doPredio.trim().ifEmpty { "—" }),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = recuo),
    )
}

@Composable
private fun Secao(titulo: Int) {
    HorizontalDivider(Modifier.padding(top = 8.dp))
    Text(stringResource(titulo), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

/** Nova retificação em tela cheia. O nome é montado a partir do FO, cliente e dono. */
@Composable
fun NovaObraDialog(onFechar: () -> Unit, onCriar: (DadosNovaObra) -> Unit) {
    FormularioObraDialog(
        chaveEstado = "nova",
        tituloRes = R.string.retificacao_nova,
        inicial = null,
        onFechar = onFechar,
        onConfirmar = onCriar,
    )
}

/** Edição completa de uma retificação existente a partir da tela principal ou detalhe. */
@Composable
fun EditarObraDialog(
    obra: ObraEntity,
    onFechar: () -> Unit,
    onSalvar: (DadosNovaObra) -> Unit,
    /** Num apartamento: o prédio dele e os nomes já usados pelos outros. */
    predio: ObraEntity? = null,
    irmaos: List<String> = emptyList(),
    /** Prédio com apartamentos não pode deixar de ser prédio. */
    temApartamentos: Boolean = false,
) {
    FormularioObraDialog(
        chaveEstado = "editar_${obra.id}",
        tituloRes = R.string.lista_editar_obra,
        inicial = predio?.let { RegrasPredio.obraEfetiva(obra, it) } ?: obra,
        onFechar = onFechar,
        onConfirmar = onSalvar,
        predio = predio,
        irmaos = irmaos,
        temApartamentos = temApartamentos,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormularioObraDialog(
    chaveEstado: String,
    tituloRes: Int,
    inicial: ObraEntity?,
    onFechar: () -> Unit,
    onConfirmar: (DadosNovaObra) -> Unit,
    predio: ObraEntity? = null,
    irmaos: List<String> = emptyList(),
    temApartamentos: Boolean = false,
) {
    val ehApartamento = inicial?.predioId != null
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { AppDatabase.obter(context).tecnicoDao() }
    val tecnicos by dao.observar().collectAsState(initial = emptyList())
    // Nome do código escolhido em Personalizar (padrão FO).
    val rotuloCodigo by remember { PreferenciasStore(context).configFlow.map { it.rotuloCodigo } }
        .collectAsState(initial = CodigoObra.PADRAO)
    val materiais = remember {
        runCatching {
            RegrasObraNova.materiais(lerCatalogo(context.resources.openRawResource(R.raw.materials).bufferedReader().use { it.readText() }))
        }.getOrDefault(emptyList())
    }
    val prefixoOrc = remember { "${LocalDate.now().year % 100}C/" }
    val dataInicial = remember(inicial?.id, inicial?.dataVisita) {
        val hoje = LocalDate.now()
        if (inicial == null) {
            hoje.toString()
        } else {
            (LeitorPlanilha.interpretarDataDiaBloco(inicial.dataVisita, hoje.year) ?: hoje).toString()
        }
    }

    var ehPredio by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.tipo == "predio") }
    var fo by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.fo.orEmpty()) }
    var orc by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.orc?.ifBlank { "" } ?: prefixoOrc) }
    var cliente by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.cliente.orEmpty()) }
    var telefone by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.telefone.orEmpty()) }
    var dono by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.donoDaObra.orEmpty()) }
    var telefoneDono by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.telefoneDono.orEmpty()) }
    var material by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.material.orEmpty()) }
    var espessura by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.espessura.orEmpty()) }
    var frentes by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.frentes.orEmpty()) }
    var data by rememberSaveable(chaveEstado) { mutableStateOf(dataInicial) }
    var tecnico by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.tecnico.orEmpty()) }
    var morada by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.morada.orEmpty()) }
    var coord by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.localizacaoLink.orEmpty()) }
    var observacoes by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.pormenores.orEmpty()) }
    var nomeApto by rememberSaveable(chaveEstado) { mutableStateOf(inicial?.nome.orEmpty()) }
    var gerenciar by rememberSaveable { mutableStateOf(false) }
    var descartar by rememberSaveable { mutableStateOf(false) }
    val gps = rememberCapturaGps { lat, lon -> coord = RegrasLocal.gerarLinkCanonico(lat, lon) }

    val orcLimpo = if (inicial == null && orc.trim() == prefixoOrc) "" else orc
    val erroNome = if (!ehApartamento || nomeApto.isBlank()) null else try {
        RegrasPredio.validarNomes(listOf(nomeApto), irmaos)
        null
    } catch (e: ErroPredio) {
        e
    }
    // No apartamento, a data em que não se mexeu fica como estava (pode ser a do prédio, escrita de outra forma).
    val dataFinal = when {
        !ehApartamento -> data
        data == dataInicial -> inicial?.dataVisita.orEmpty()
        predio != null && data == LeitorPlanilha.interpretarDataDiaBloco(predio.dataVisita, LocalDate.now().year)?.toString() -> predio.dataVisita
        else -> data
    }
    val dados = DadosNovaObra(
        ehPredio = ehPredio, fo = fo, orc = orcLimpo, cliente = cliente,
        donoDaObra = dono, telefone = telefone, telefoneDono = telefoneDono, material = material,
        espessura = espessura, frentes = frentes, dataVisita = dataFinal, tecnico = tecnico, morada = morada,
        coordenada = coord, observacoes = observacoes, rotuloCodigo = rotuloCodigo,
        nomeApartamento = nomeApto.takeIf { ehApartamento },
    )

    val houveAlteracao = if (inicial == null) {
        listOf(fo, cliente, telefone, dono, telefoneDono, material, espessura, frentes, tecnico, morada, coord, observacoes)
            .any { it.isNotBlank() } || orc.trim() != prefixoOrc
    } else {
        dados != DadosNovaObra(
            ehPredio = inicial.tipo == "predio",
            fo = inicial.fo,
            orc = inicial.orc,
            cliente = inicial.cliente,
            donoDaObra = inicial.donoDaObra,
            telefone = inicial.telefone,
            telefoneDono = inicial.telefoneDono,
            material = inicial.material,
            espessura = inicial.espessura,
            frentes = inicial.frentes,
            dataVisita = if (ehApartamento) inicial.dataVisita else dataInicial,
            tecnico = inicial.tecnico,
            morada = inicial.morada,
            coordenada = inicial.localizacaoLink.orEmpty(),
            observacoes = inicial.pormenores,
            rotuloCodigo = rotuloCodigo,
            nomeApartamento = inicial.nome.takeIf { ehApartamento },
        )
    }
    val fechar = { if (houveAlteracao) descartar = true else onFechar() }

    BackHandler(enabled = !descartar && !gerenciar, onBack = fechar)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = fechar) {
                        Icon(Icones.Fechar, contentDescription = stringResource(R.string.comum_fechar))
                    }
                    Text(stringResource(tituloRes), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (ehApartamento) {
                        OutlinedTextField(
                            value = nomeApto,
                            onValueChange = { nomeApto = it.take(RegrasPredio.MAX_NOME) },
                            label = { Text(stringResource(R.string.predio_nome_apartamento)) },
                            isError = nomeApto.isBlank() || erroNome != null,
                            supportingText = erroNome?.let { e -> { Text(textoErroPredio(e)) } },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        DicaHeranca(R.string.predio_segue)
                    } else OutlinedTextField(
                        value = dados.nome,
                        onValueChange = {},
                        enabled = false,
                        label = { Text(stringResource(R.string.campo_nome)) },
                        placeholder = { Text(stringResource(R.string.campo_nome_automatico)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Secao(R.string.secao_identificacao)
                    if (!ehApartamento) Text(stringResource(R.string.campo_tipologia), style = MaterialTheme.typography.labelLarge)
                    if (!ehApartamento) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !ehPredio, enabled = !temApartamentos, onClick = { ehPredio = false }, label = { Text(stringResource(R.string.lista_tipo_obra)) })
                        FilterChip(selected = ehPredio, onClick = { ehPredio = true }, label = { Text(stringResource(R.string.campo_predio)) })
                    }
                    if (ehPredio && !temApartamentos) DicaHeranca(R.string.predio_novo_dica)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Texto(
                            R.string.campo_fo, fo, { fo = RegrasObraNova.limparFo(it, rotuloCodigo) }, Modifier.weight(2f),
                            if (rotuloCodigo == CodigoObra.PADRAO) KeyboardType.Number else KeyboardType.Ascii,
                            rotuloTexto = rotuloCodigo.ifEmpty { stringResource(R.string.campo_codigo) },
                            doPredio = predio?.fo,
                        )
                        Texto(R.string.campo_orc, orc, { orc = it }, Modifier.weight(3f), KeyboardType.Ascii, doPredio = predio?.orc)
                    }
                    Secao(R.string.secao_pessoas)
                    Texto(R.string.campo_cliente, cliente, { cliente = it }, doPredio = predio?.cliente)
                    Texto(R.string.campo_telefone, telefone, { telefone = it }, teclado = KeyboardType.Phone, doPredio = predio?.telefone)
                    Texto(R.string.campo_dono_obra, dono, { dono = it }, doPredio = predio?.donoDaObra)
                    Texto(R.string.campo_telefone_dono, telefoneDono, { telefoneDono = it }, teclado = KeyboardType.Phone, doPredio = predio?.telefoneDono)

                    Secao(R.string.secao_pedra)
                    Texto(R.string.campo_material, material, { material = it }, doPredio = predio?.material)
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
                    AvisoDiferente(espessura, predio?.espessura)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { frentes = RegrasObraNova.passoFrentes(frentes, -0.5) }) {
                            Icon(Icones.Menos, contentDescription = stringResource(R.string.frentes_menos))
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
                            Icon(Icones.Mais, contentDescription = stringResource(R.string.frentes_mais))
                        }
                    }
                    AvisoDiferente(frentes, predio?.frentes)

                    Secao(R.string.secao_visita)
                    val idioma = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                    val dia = LocalDate.parse(data)
                    OutlinedButton(
                        onClick = {
                            DatePickerDialog(context, { _, a, m, d -> data = LocalDate.of(a, m + 1, d).toString() }, dia.year, dia.monthValue - 1, dia.dayOfMonth).show()
                        },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp),
                    ) {
                        Icon(Icones.Calendario, contentDescription = null)
                        Text("  ${stringResource(R.string.campo_data_visita)}: ${DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(idioma).format(dia)}")
                    }
                    AvisoDiferente(dataFinal, predio?.dataVisita)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CampoEscolha(
                            stringResource(R.string.campo_tecnico),
                            tecnico,
                            tecnicos.map { it.nome to it.nome },
                            { tecnico = it },
                            Modifier.weight(1f),
                        )
                        IconButton(onClick = { gerenciar = true }) {
                            Icon(Icones.Ajustes, contentDescription = stringResource(R.string.tecnicos_gerenciar))
                        }
                    }
                    AvisoDiferente(tecnico, predio?.tecnico)

                    Texto(R.string.campo_morada, morada, { morada = it }, doPredio = predio?.morada)
                    Texto(R.string.localizacao_colar_link, coord, { coord = it }, teclado = KeyboardType.Uri, doPredio = predio?.let { it.localizacaoLink.orEmpty() })
                    OutlinedButton(enabled = !gps.buscando, onClick = gps.capturar, shape = FormaBotao, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
                        Icon(Icones.Mira, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (gps.buscando) R.string.comum_carregando else if (coord.isBlank()) R.string.localizacao_capturar_agora else R.string.localizacao_capturar_novamente))
                    }
                    if (gps.falha) Text(stringResource(R.string.localizacao_falhou), color = MaterialTheme.colorScheme.error)
                    Texto(R.string.campo_pormenores, observacoes, { observacoes = it }, linhas = 3, doPredio = predio?.pormenores)
                }
                Surface(tonalElevation = 2.dp) {
                    Column(Modifier.fillMaxWidth()) {
                        HorizontalDivider()
                        Button(
                            enabled = dados.nome.isNotBlank() && erroNome == null,
                            shape = FormaBotao,
                            onClick = { onConfirmar(dados) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .defaultMinSize(minHeight = 52.dp),
                        ) { Text(stringResource(R.string.comum_confirmar)) }
                    }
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
internal fun GerenciarTecnicos(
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
                        Icon(Icones.Mais, contentDescription = stringResource(R.string.comum_adicionar))
                    }
                }
                if (tecnicos.isEmpty()) Text(stringResource(R.string.tecnicos_vazio), Modifier.padding(top = 8.dp))
                tecnicos.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t.nome, Modifier.weight(1f))
                        IconButton(onClick = { editando = t }) {
                            Icon(Icones.Lapis, contentDescription = "${stringResource(R.string.comum_editar)} ${t.nome}")
                        }
                        IconButton(onClick = { confirmar = R.string.tecnicos_confirmar_excluir to t.copy(excluidoEm = RegrasLocal.agoraIsoUtc()) }) {
                            Icon(Icones.Lixo, contentDescription = "${stringResource(R.string.comum_excluir)} ${t.nome}")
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
