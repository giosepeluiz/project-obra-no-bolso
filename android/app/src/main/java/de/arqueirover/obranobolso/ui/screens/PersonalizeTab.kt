package de.arqueirover.obranobolso.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import de.arqueirover.obranobolso.core.BaseEncastres
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.ViewAgenda
import de.arqueirover.obranobolso.core.Bandeja
import de.arqueirover.obranobolso.ui.common.InterruptorElastico
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.CatalogoProprio
import de.arqueirover.obranobolso.core.ChecklistConferencia
import de.arqueirover.obranobolso.core.CodigoObra
import de.arqueirover.obranobolso.core.IntervaloBase
import de.arqueirover.obranobolso.core.IntervaloSincronia
import de.arqueirover.obranobolso.core.ItemConferenciaCfg
import de.arqueirover.obranobolso.core.RegrasLocal
import de.arqueirover.obranobolso.data.ConfigUsuario
import de.arqueirover.obranobolso.data.PreferenciasStore
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.common.SecaoLogotipo
import de.arqueirover.obranobolso.ui.common.ToastBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

@Composable
private fun TituloSecao(icone: ImageVector, texto: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(texto, style = MaterialTheme.typography.titleMedium)
    }
}

/** Texto explicativo de uma seção, um pouco mais leve que o título. */
@Composable
private fun Descricao(texto: String) {
    Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private enum class EstadoBase { NAO_BAIXADA, BAIXADA, ATUALIZANDO }

/** Cartão pequeno com um número grande, o que ele conta e, à direita, o estado da base (quando houver). */
@Composable
private fun ContadorBase(numero: String, rotulo: String, estado: EstadoBase?, modifier: Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(numero, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Text(rotulo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (estado != null) IconeEstadoBase(estado)
    }
}

/** Nuvem riscada (não baixada), nuvem com visto (baixada) ou setas girando (atualizando). */
@Composable
private fun IconeEstadoBase(estado: EstadoBase) {
    val giro = rememberInfiniteTransition(label = "giroBase")
    val angulo by giro.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "anguloBase",
    )
    androidx.compose.animation.Crossfade(estado, label = "estadoBase") { e ->
        when (e) {
            EstadoBase.ATUALIZANDO -> Icon(
                Icons.Rounded.Sync, stringResource(R.string.personalizar_equip_base_atualizando),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = -angulo },
            )
            EstadoBase.BAIXADA -> Icon(
                Icons.Rounded.CloudDone, stringResource(R.string.personalizar_equip_base_baixada),
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp),
            )
            EstadoBase.NAO_BAIXADA -> Icon(
                Icons.Rounded.CloudOff, stringResource(R.string.personalizar_equip_base_vazia),
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Separador entre seções com folga em cima e embaixo, para as seções não ficarem coladas. */
@Composable
private fun DivisorSecao() {
    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** Lê o arquivo escolhido com o limite de tamanho; devolve nulo se passar do limite ou der erro. */
private fun lerLimitado(context: android.content.Context, uri: Uri, limite: Int): ByteArray? = runCatching {
    context.contentResolver.openInputStream(uri)!!.use { entrada ->
        val saida = ByteArrayOutputStream()
        val bloco = ByteArray(16 * 1024)
        while (true) {
            val n = entrada.read(bloco)
            if (n < 0) break
            saida.write(bloco, 0, n)
            if (saida.size() > limite) return@runCatching null
        }
        saida.toByteArray()
    }
}.getOrNull()

private fun nomeDoArquivo(context: android.content.Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

/** Aba Personalizar: a pessoa ou a empresa adapta o app ao próprio trabalho. O padrão continua o de sempre. */
@Composable
fun PersonalizarAba(config: ConfigUsuario, prefs: PreferenciasStore, scope: CoroutineScope, idioma: String) {
    val contexto = LocalContext.current
    var rotulo by remember(config.rotuloCodigo) { mutableStateOf(config.rotuloCodigo) }
    var totalProprio by remember { mutableIntStateOf(CatalogoProprio.total(contexto)) }
    var pedido by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var editandoChecklist by remember { mutableStateOf(false) }
    var ocupado by remember { mutableStateOf(false) }
    val salvo = stringResource(R.string.personalizar_exemplo_salvo)
    val importadoModelo = stringResource(R.string.personalizar_equip_importado)

    // Arquivos de exemplo: a pessoa escolhe onde salvar e o app copia o recurso para lá.
    var assetPendente by remember { mutableStateOf<String?>(null) }
    fun salvarExemplo(uri: Uri?) {
        val asset = assetPendente
        assetPendente = null
        if (uri == null || asset == null) return
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    contexto.assets.open("exemplos/$asset").use { e ->
                        contexto.contentResolver.openOutputStream(uri, "wt")!!.use { s -> e.copyTo(s) }
                    }
                }.isSuccess
            }
            if (ok) ToastBus.sucesso(salvo) else ToastBus.erro(contexto.getString(R.string.personalizar_exemplo_erro))
        }
    }
    val salvarJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { salvarExemplo(it) }
    val salvarXlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MIME_XLSX)) { salvarExemplo(it) }
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            ocupado = true
            val resultado = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = lerLimitado(contexto, uri, 5 * 1024 * 1024)
                        ?: throw IllegalArgumentException("O arquivo é grande demais (máximo 5 MB).")
                    CatalogoProprio.importar(contexto, nomeDoArquivo(contexto, uri), bytes)
                }
            }
            resultado.onSuccess {
                ToastBus.sucesso(importadoModelo.replace("{n}", it.toString()))
                totalProprio = CatalogoProprio.total(contexto)
            }.onFailure { ToastBus.erro(it.message ?: it.javaClass.simpleName) }
            ocupado = false
        }
    }

    TituloSecao(Icons.Rounded.Business, stringResource(R.string.logo_empresa))
    SecaoLogotipo(config.logotipoEmpresa, prefs, scope)
    DivisorSecao()

    // 1. Nome do código da obra
    TituloSecao(Icons.Rounded.Tag, stringResource(R.string.personalizar_codigo_titulo))
    Descricao(stringResource(R.string.personalizar_codigo_desc))
    OutlinedTextField(
        value = rotulo,
        onValueChange = { rotulo = it.filterNot { c -> c.isISOControl() }.take(CodigoObra.MAX_ROTULO) },
        label = { Text(stringResource(R.string.personalizar_codigo_rotulo)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { scope.launch { prefs.atualizarRotuloCodigo(rotulo) } }),
        modifier = Modifier.fillMaxWidth(),
    )
    val exemplo = CodigoObra.comRotulo("1280", rotulo.trim()).ifEmpty { "1280" }
    Text(stringResource(R.string.personalizar_codigo_exemplo).replace("{exemplo}", exemplo), style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { scope.launch { prefs.atualizarRotuloCodigo(rotulo) } },
            enabled = CodigoObra.limparRotulo(rotulo) != config.rotuloCodigo,
        ) { Text(stringResource(R.string.comum_salvar)) }
        if (config.rotuloCodigo != CodigoObra.PADRAO) {
            OutlinedButton(onClick = { scope.launch { prefs.atualizarRotuloCodigo(CodigoObra.PADRAO) } }) {
                Text(stringResource(R.string.personalizar_codigo_restaurar))
            }
        }
    }
    DivisorSecao()

    // 2. Intervalo de sincronização
    TituloSecao(Icons.Rounded.Sync, stringResource(R.string.personalizar_sync_titulo))
    Descricao(stringResource(R.string.personalizar_sync_desc))
    val nomesSinc = IntervaloSincronia.OPCOES.map { min ->
        min.toString() to when (min) {
            IntervaloSincronia.AUTOMATICO -> stringResource(R.string.personalizar_sync_padrao)
            IntervaloSincronia.MANUAL -> stringResource(R.string.personalizar_sync_manual)
            IntervaloSincronia.UMA_VEZ_POR_DIA -> stringResource(R.string.personalizar_sync_dia)
            60 -> stringResource(R.string.personalizar_sync_hora)
            else -> stringResource(R.string.personalizar_sync_min).replace("{n}", min.toString())
        }
    }
    CampoEscolha(
        rotulo = stringResource(R.string.personalizar_sync_titulo),
        valor = config.intervaloSincMin.toString(),
        opcoes = nomesSinc,
        onEscolher = { v -> v.toIntOrNull()?.let { scope.launch { prefs.atualizarIntervaloSinc(it) } } },
        comVazio = false,
    )
    DivisorSecao()

    // 2b. Atualização da base de encastres
    TituloSecao(Icons.Rounded.Sync, stringResource(R.string.personalizar_base_titulo))
    Descricao(stringResource(R.string.personalizar_base_desc))
    val nomesBase = IntervaloBase.OPCOES.map { min ->
        min.toString() to when (min) {
            IntervaloBase.AO_ABRIR -> stringResource(R.string.personalizar_base_padrao)
            IntervaloBase.POR_DIA -> stringResource(R.string.personalizar_base_dia)
            IntervaloBase.POR_SEMANA -> stringResource(R.string.personalizar_base_semana)
            else -> stringResource(R.string.personalizar_base_manual)
        }
    }
    CampoEscolha(
        rotulo = stringResource(R.string.personalizar_base_titulo),
        valor = config.intervaloBaseMin.toString(),
        opcoes = nomesBase,
        onEscolher = { v -> v.toIntOrNull()?.let { scope.launch { prefs.atualizarIntervaloBase(it) } } },
        comVazio = false,
    )
    DivisorSecao()

    // 2c. Depois de quanto tempo a obra vai sozinha para o Arquivo (começa em "nunca").
    TituloSecao(Icons.Rounded.Archive, stringResource(R.string.personalizar_arquivo_titulo))
    Descricao(stringResource(R.string.personalizar_arquivo_desc))
    val nomesArquivo = RegrasLocal.OPCOES_DIAS_ARQUIVO.map { d ->
        d.toString() to when (d) {
            0 -> stringResource(R.string.personalizar_arquivo_nunca)
            1 -> stringResource(R.string.personalizar_arquivo_1dia)
            RegrasLocal.DIAS_NA_LISTA.toInt() -> stringResource(R.string.personalizar_arquivo_padrao)
            else -> stringResource(R.string.personalizar_arquivo_dias).replace("{n}", d.toString())
        }
    }
    CampoEscolha(
        rotulo = stringResource(R.string.personalizar_arquivo_titulo),
        valor = config.diasArquivo.toString(),
        opcoes = nomesArquivo,
        onEscolher = { v -> v.toIntOrNull()?.let { scope.launch { prefs.atualizarDiasArquivo(it) } } },
        comVazio = false,
    )
    DivisorSecao()

    // 3. Base própria de equipamentos
    TituloSecao(Icons.Rounded.Upload, stringResource(R.string.personalizar_equip_titulo))
    Descricao(stringResource(R.string.personalizar_equip_desc))
    // Quantos equipamentos há na base padrão (cópia no aparelho) e quantos a pessoa somou.
    val baixando by BaseEncastres.atualizando.collectAsState()
    val versaoBase by BaseEncastres.versao.collectAsState()
    var totalBase by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(versaoBase) {
        totalBase = withContext(Dispatchers.IO) { runCatching { BaseEncastres.total(contexto) }.getOrNull() }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ContadorBase(
            numero = totalBase?.takeIf { it > 0 }?.toString() ?: "—",
            rotulo = stringResource(R.string.personalizar_equip_base_rotulo),
            estado = when {
                baixando -> EstadoBase.ATUALIZANDO
                (totalBase ?: 0) > 0 -> EstadoBase.BAIXADA
                else -> EstadoBase.NAO_BAIXADA
            },
            modifier = Modifier.weight(1f),
        )
        ContadorBase(totalProprio.toString(), stringResource(R.string.personalizar_equip_seus_rotulo), null, Modifier.weight(1f))
    }
    Button(onClick = { importar.launch("*/*") }, enabled = !ocupado) {
        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.personalizar_equip_importar), Modifier.padding(start = 8.dp))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { assetPendente = "equipamentos_$idioma.json"; salvarJson.launch("equipamentos-exemplo.json") }, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.personalizar_equip_exemplo_json), Modifier.padding(start = 6.dp))
        }
        OutlinedButton(onClick = { assetPendente = "equipamentos_$idioma.xlsx"; salvarXlsx.launch("equipamentos-exemplo.xlsx") }, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.personalizar_equip_exemplo_xlsx), Modifier.padding(start = 6.dp))
        }
    }
    if (totalProprio > 0) {
        OutlinedButton(onClick = {
            pedido = contexto.getString(R.string.personalizar_equip_remover_confirmar) to {
                CatalogoProprio.limpar(contexto)
                totalProprio = 0
            }
        }) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.personalizar_equip_remover), Modifier.padding(start = 6.dp))
        }
    }
    DivisorSecao()

    // 4. Checklist de conferência
    TituloSecao(Icons.Rounded.Checklist, stringResource(R.string.personalizar_check_titulo))
    Descricao(stringResource(R.string.personalizar_check_desc))
    OutlinedButton(onClick = { editandoChecklist = true }) { Text(stringResource(R.string.personalizar_check_editar)) }
    DivisorSecao()

    // 4b. Bandeja inferior da obra
    TituloSecao(Icons.Rounded.ViewAgenda, stringResource(R.string.bandeja_titulo))
    Descricao(stringResource(R.string.bandeja_desc))
    EditorBandeja(config.bandeja) { nova -> scope.launch { prefs.atualizarBandeja(nova) } }
    DivisorSecao()

    // 5. Planilha modelo
    TituloSecao(Icons.Rounded.TableChart, stringResource(R.string.personalizar_planilha_titulo))
    Descricao(stringResource(R.string.personalizar_planilha_desc))
    OutlinedButton(onClick = { assetPendente = "retificacoes_modelo.xlsx"; salvarXlsx.launch("retificacoes-modelo.xlsx") }) {
        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.personalizar_planilha_baixar), Modifier.padding(start = 6.dp))
    }

    pedido?.let { (pergunta, agir) ->
        DuplaConfirmacao(pergunta, onConfirmar = agir, onFechar = { pedido = null })
    }
    if (editandoChecklist) {
        EditorChecklistConferencia(
            jsonAtual = config.checklistConferenciaJson,
            onFechar = { editandoChecklist = false },
            onSalvar = { json ->
                scope.launch { prefs.atualizarChecklistConferencia(json) }
                editandoChecklist = false
            },
        )
    }
}

/** Nome de cada seção da bandeja, igual ao que aparece nela. */
@Composable
fun nomeSecaoBandeja(id: String): String = stringResource(
    when (id) {
        "fotos" -> R.string.bandeja_fotos
        "equipamentos" -> R.string.aba_equipamentos_curto
        "bancada" -> R.string.bandeja_checklist
        "notas" -> R.string.aba_notas
        "acesso" -> R.string.bandeja_acesso
        "desenho_tecnico" -> R.string.bandeja_desenho
        "projeto" -> R.string.bandeja_projeto
        "conferencia" -> R.string.aba_conferencia
        else -> R.string.aba_predio
    },
)

/**
 * Escolha do formato (duas linhas ou uma com rolagem), de quais seções aparecem e da ordem.
 * Grava a cada toque; ao menos uma seção fica sempre ligada.
 */
/** Editor do checklist: renomear, ocultar, reordenar, adicionar e voltar ao padrão. */
@Composable
private fun EditorChecklistConferencia(jsonAtual: String, onFechar: () -> Unit, onSalvar: (String?) -> Unit) {
    val itens = remember {
        mutableStateListOf<ItemConferenciaCfg>().also { it.addAll(ChecklistConferencia.efetiva(ChecklistConferencia.deJson(jsonAtual))) }
    }
    var novoTexto by remember { mutableStateOf("") }
    var novoGrupo by remember { mutableStateOf("") }
    var restaurar by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }

    @Composable
    fun nomeDoGrupo(g: String) = when (g) {
        "countertop" -> stringResource(R.string.conferencia_grupo_bancada)
        "finishes" -> stringResource(R.string.conferencia_grupo_acabamentos)
        "logistics" -> stringResource(R.string.conferencia_grupo_logistica)
        else -> g
    }

    @Composable
    fun textoPadrao(id: String) = stringResource(
        when (id) {
            "medidas" -> R.string.conferencia_medidas
            "modulos_moveis" -> R.string.conferencia_modulos_moveis
            "centro_equipamentos" -> R.string.conferencia_centro_padrao
            "rodatampos_forras" -> R.string.conferencia_rodatampos_forras
            "rasgos_rebaixo" -> R.string.conferencia_rasgos_rebaixo
            "acessorios_bancada" -> R.string.conferencia_acessorios_bancada
            "tomadas" -> R.string.conferencia_tomadas
            "equipamentos" -> R.string.conferencia_equipamentos
            "fotos_obra" -> R.string.conferencia_fotos_obra
            "acesso_obra" -> R.string.conferencia_acesso_obra
            "elevadores_escadas" -> R.string.conferencia_elevadores_escadas
            else -> R.string.conferencia_estacionamento
        },
    )

    fun mover(i: Int, d: Int) {
        val j = i + d
        if (j !in itens.indices) return
        val a = itens[i]; itens[i] = itens[j]; itens[j] = a
    }

    Dialog(onDismissRequest = onFechar) {
        androidx.compose.material3.Surface(shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.personalizar_check_titulo_modal), style = MaterialTheme.typography.titleMedium)
                LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(itens, key = { _, it -> it.id }) { i, it ->
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(8.dp)) {
                                OutlinedTextField(
                                    value = it.rotulo,
                                    onValueChange = { v -> itens[i] = it.copy(rotulo = v.take(ChecklistConferencia.MAX_TEXTO)) },
                                    placeholder = { if (it.deFabrica) Text(textoPadrao(it.id)) },
                                    label = { Text(stringResource(R.string.personalizar_check_texto_item)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        nomeDoGrupo(it.grupo) + if (it.oculto) " · " + stringResource(R.string.personalizar_check_oculto) else "",
                                        Modifier.weight(1f),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                    IconButton(onClick = { mover(i, -1) }, enabled = i > 0) {
                                        Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.personalizar_check_subir))
                                    }
                                    IconButton(onClick = { mover(i, 1) }, enabled = i < itens.lastIndex) {
                                        Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.personalizar_check_descer))
                                    }
                                    IconButton(onClick = { itens[i] = it.copy(oculto = !it.oculto) }) {
                                        Icon(
                                            if (it.oculto) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                            stringResource(if (it.oculto) R.string.personalizar_check_mostrar else R.string.personalizar_check_ocultar),
                                        )
                                    }
                                    if (!it.deFabrica) {
                                        IconButton(onClick = { itens.removeAt(i) }) {
                                            Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.comum_excluir))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = novoTexto,
                    onValueChange = { novoTexto = it.take(ChecklistConferencia.MAX_TEXTO) },
                    label = { Text(stringResource(R.string.personalizar_check_novo_item)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = novoGrupo,
                    onValueChange = { novoGrupo = it.take(ChecklistConferencia.MAX_GRUPO) },
                    label = { Text(stringResource(R.string.personalizar_check_grupo)) },
                    placeholder = { Text(nomeDoGrupo(itens.lastOrNull()?.grupo ?: "countertop")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    enabled = novoTexto.isNotBlank() && itens.size < ChecklistConferencia.MAX_ITENS,
                    onClick = {
                        itens += ItemConferenciaCfg(
                            id = ChecklistConferencia.idNovo(),
                            grupo = novoGrupo.trim().ifEmpty { itens.lastOrNull()?.grupo ?: "countertop" },
                            rotulo = novoTexto.trim(),
                        )
                        novoTexto = ""
                        novoGrupo = ""
                    },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.personalizar_check_adicionar), Modifier.padding(start = 6.dp))
                }
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { restaurar = true }) { Text(stringResource(R.string.personalizar_check_restaurar)) }
                    Row {
                        TextButton(onClick = onFechar) { Text(stringResource(R.string.comum_cancelar)) }
                        Button(onClick = {
                            val lista = itens.mapIndexed { i, x -> x.copy(ordem = i + 1) }
                            val problema = ChecklistConferencia.validar(lista)
                            if (problema != null) {
                                erro = problema
                            } else {
                                onSalvar(ChecklistConferencia.paraJson(lista, RegrasLocal.agoraIsoUtc()))
                            }
                        }) { Text(stringResource(R.string.comum_salvar)) }
                    }
                }
            }
        }
    }
    if (restaurar) {
        DuplaConfirmacao(
            stringResource(R.string.personalizar_check_restaurar_confirmar),
            onConfirmar = { onSalvar(null) },
            onFechar = { restaurar = false },
        )
    }
}
