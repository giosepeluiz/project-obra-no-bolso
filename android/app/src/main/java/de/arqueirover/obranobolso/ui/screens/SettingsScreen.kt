package de.arqueirover.obranobolso.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import de.arqueirover.obranobolso.BuildConfig
import de.arqueirover.obranobolso.data.AppDatabase
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.runtime.LaunchedEffect
import de.arqueirover.obranobolso.core.AtualizadorApp
import de.arqueirover.obranobolso.core.InfoAtualizacaoAndroid
import de.arqueirover.obranobolso.core.GoogleDriveAuth
import de.arqueirover.obranobolso.core.GoogleDrivePicker
import de.arqueirover.obranobolso.core.LeitorPlanilha
import de.arqueirover.obranobolso.core.ObraRepository
import de.arqueirover.obranobolso.core.PlanilhasSync
import de.arqueirover.obranobolso.core.SincronizadorDrive
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.common.ToastBus
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.ConfigUsuario
import de.arqueirover.obranobolso.data.PreferenciasStore
import de.arqueirover.obranobolso.data.TecnicoEntity
import de.arqueirover.obranobolso.ui.common.CampoAutomatico
import de.arqueirover.obranobolso.ui.common.LinhaInterruptor
import de.arqueirover.obranobolso.ui.common.SecaoLogotipo
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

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
    db: AppDatabase,
    repository: ObraRepository,
    onAbrirGerenciarCategorias: () -> Unit,
) {
    val contexto = LocalContext.current
    var aba by rememberSaveable { mutableIntStateOf(0) }
    var novaPlanilha by remember { mutableStateOf("") }
    var erroGoogle by remember { mutableStateOf<String?>(null) }
    var erroPlanilha by remember { mutableStateOf<String?>(null) }
    var resumoPlanilha by remember { mutableStateOf<String?>(null) }
    var lendoPlanilha by remember { mutableStateOf(false) }
    var tokenPickerAberto by remember { mutableStateOf<String?>(null) }
    // Lista nativa de planilhas já liberadas (com o token usado para lê-las).
    var listaPlanilhasAberta by remember { mutableStateOf<Pair<String, List<GoogleDriveAuth.PlanilhaDriveAndroid>>?>(null) }
    var planilhaManualPendente by remember { mutableStateOf<String?>(null) }
    var conectandoGoogle by remember { mutableStateOf(false) }
    var confirmarDesconectar by remember { mutableStateOf(false) }
    var acaoAposToken by remember { mutableStateOf("conectar") }
    val naoConfiguradoTexto = stringResource(R.string.config_google_nao_configurado)
    val semChavePickerTexto = stringResource(R.string.drive_picker_sem_chave)
    val pickerCanceladoTexto = stringResource(R.string.drive_picker_cancelado)
    val escolhaTecnicoTexto = stringResource(R.string.planilha_escolha_tecnico)
    val estadoSync by SincronizadorDrive.estado.collectAsState()
    val tecnicoDao = remember { db.tecnicoDao() }
    val tecnicos by tecnicoDao.observar().collectAsState(initial = emptyList())
    var gerenciarTecnicos by remember { mutableStateOf(false) }

    fun adicionarPlanilhaConfig(idOuUrl: String, nome: String? = null) {
        val valor = idOuUrl.trim()
        if (valor.isEmpty()) return
        scope.launch {
            val atualJson = runCatching { prefs.configFlow.first().planilhasJson }.getOrDefault(config.planilhasJson)
            val arr = runCatching { org.json.JSONArray(atualJson) }.getOrElse { org.json.JSONArray() }
            var atualizou = false
            var achou = false
            for (idx in 0 until arr.length()) {
                val el = arr.opt(idx)
                val idExist = if (el is org.json.JSONObject) el.optString("id") else el?.toString().orEmpty()
                if (idExist == valor) {
                    achou = true
                    if (!nome.isNullOrBlank()) {
                        arr.put(idx, org.json.JSONObject().put("id", valor).put("name", nome))
                        atualizou = true
                    }
                    break
                }
            }
            if (!achou) {
                if (nome.isNullOrBlank()) {
                    arr.put(org.json.JSONObject().put("id", valor).put("name", valor))
                } else {
                    arr.put(org.json.JSONObject().put("id", valor).put("name", nome))
                }
                atualizou = true
            }
            if (atualizou) {
                prefs.atualizarPlanilhas(arr.toString())
            }
        }
    }

    fun listaPlanilhasIds(): List<Pair<String, String>> = PlanilhasSync.idsDaConfig(config.planilhasJson)

    fun validarEImportarComToken(token: String?, idOuUrl: String, nomeFallback: String? = null) {
        scope.launch {
            lendoPlanilha = true
            erroPlanilha = null
            resumoPlanilha = null
            runCatching {
                LeitorPlanilha.validarEImportarPlanilha(
                    contexto,
                    db,
                    repository,
                    idOuUrl,
                    token,
                    config.tecnicoAgenda,
                )
            }.onSuccess { res ->
                val tituloFinal = res.titulo.takeIf { it.isNotBlank() && it != res.spreadsheetId }
                    ?: nomeFallback?.takeIf { it.isNotBlank() }
                    ?: res.titulo
                adicionarPlanilhaConfig(res.spreadsheetId, tituloFinal)
                resumoPlanilha = if (config.tecnicoAgenda.isBlank()) {
                    "$tituloFinal validada (${res.abasLidas} aba(s)). $escolhaTecnicoTexto"
                } else {
                    "$tituloFinal: ${res.abasLidas} aba(s), ${res.obrasEncontradas} futura(s), ${res.obrasImportadas} importada(s)."
                }
            }.onFailure {
                erroPlanilha = it.message ?: it.javaClass.simpleName
            }
            lendoPlanilha = false
        }
    }

    fun sincronizarTodasPlanilhasComToken(token: String?) {
        scope.launch {
            lendoPlanilha = true
            erroPlanilha = null
            resumoPlanilha = null
            val lista = listaPlanilhasIds()
            if (lista.isEmpty()) {
                lendoPlanilha = false
                return@launch
            }
            var totalAbas = 0
            var totalEncontradas = 0
            var totalImportadas = 0
            var ultimoTitulo = ""
            runCatching {
                for ((pid, _) in lista) {
                    val res = LeitorPlanilha.validarEImportarPlanilha(
                        contexto,
                        db,
                        repository,
                        pid,
                        token,
                        config.tecnicoAgenda,
                    )
                    adicionarPlanilhaConfig(res.spreadsheetId, res.titulo)
                    ultimoTitulo = res.titulo
                    totalAbas += res.abasLidas
                    totalEncontradas += res.obrasEncontradas
                    totalImportadas += res.obrasImportadas
                }
            }.onSuccess {
                resumoPlanilha = if (config.tecnicoAgenda.isBlank()) {
                    "$ultimoTitulo validada ($totalAbas aba(s)). $escolhaTecnicoTexto"
                } else {
                    "$ultimoTitulo: $totalAbas aba(s), $totalEncontradas futura(s), $totalImportadas importada(s)."
                }
                ToastBus.sucesso(contexto.getString(R.string.toast_planilha_importada))
            }.onFailure {
                val msg = it.message ?: it.javaClass.simpleName
                erroPlanilha = msg
                ToastBus.erro(msg)
            }
            lendoPlanilha = false
        }
    }

    fun processarToken(token: String) {
        scope.launch {
            conectandoGoogle = true
            erroGoogle = null
            runCatching {
                when (acaoAposToken) {
                    "planilhas" -> {
                        // Primeiro a janela do app com as planilhas já liberadas; sem nenhuma, vai direto ao seletor.
                        val conhecidas = runCatching { GoogleDriveAuth.listarPlanilhas(token) }.getOrDefault(emptyList())
                        if (conhecidas.isNotEmpty()) {
                            listaPlanilhasAberta = token to conhecidas
                        } else if (GoogleDrivePicker.possuiChavePicker()) {
                            tokenPickerAberto = token
                        } else {
                            erroPlanilha = semChavePickerTexto
                        }
                    }
                    "validar_manual" -> {
                        val pendente = planilhaManualPendente
                        planilhaManualPendente = null
                        if (!pendente.isNullOrBlank()) {
                            validarEImportarComToken(token, pendente)
                        }
                    }
                    "ler_planilhas" -> {
                        sincronizarTodasPlanilhasComToken(token)
                    }
                    else -> {
                        val res = GoogleDriveAuth.conectarEAssociarPasta(token, config.pastaRaizDrive)
                        prefs.atualizarContaGoogle(res.email, res.pastaRaizId)
                        SincronizadorDrive.agendarAgora(contexto)
                    }
                }
            }.onFailure { erroGoogle = it.message ?: it.javaClass.simpleName }
            conectandoGoogle = false
        }
    }

    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode != Activity.RESULT_OK) {
            conectandoGoogle = false
            return@rememberLauncherForActivityResult
        }
        val token = runCatching { GoogleDriveAuth.extrairTokenRetorno(contexto, res.data) }.getOrNull()
        if (!token.isNullOrBlank()) {
            processarToken(token)
        } else {
            conectandoGoogle = false
        }
    }

    fun iniciarFluxoGoogle(acao: String) {
        erroGoogle = null
        if (!BuildConfig.GOOGLE_CONFIGURADO) {
            erroGoogle = naoConfiguradoTexto
            return
        }
        acaoAposToken = acao
        conectandoGoogle = true
        scope.launch {
            runCatching { GoogleDriveAuth.solicitarAutorizacao(contexto) }
                .onSuccess { res ->
                    when (res) {
                        is GoogleDriveAuth.ResultadoAutorizacao.Sucesso -> processarToken(res.accessToken)
                        is GoogleDriveAuth.ResultadoAutorizacao.PrecisaConsentimento -> {
                            conectandoGoogle = false
                            consentLauncher.launch(IntentSenderRequest.Builder(res.pendingIntent).build())
                        }
                    }
                }
                .onFailure {
                    conectandoGoogle = false
                    erroGoogle = it.message ?: it.javaClass.simpleName
                }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = aba) {
            listOf(
                Icons.Rounded.Palette to R.string.config_aparencia,
                Icons.Rounded.Edit to R.string.config_aba_personalizar,
                Icons.Rounded.Tune to R.string.config_opcoes_app,
                Icons.Rounded.PrivacyTip to R.string.config_privacidade,
                Icons.Rounded.Info to R.string.config_sobre,
            ).forEachIndexed { i, (icone, nome) ->
                // Só o ícone na barra; o nome da aba fica para o leitor de tela.
                Tab(
                    selected = aba == i,
                    onClick = { aba = i },
                    icon = { Icon(icone, contentDescription = stringResource(nome)) },
                )
            }
        }

        if (aba == 4) {
            SobreScreen {
                SecaoAtualizacoesAndroid(config = config, prefs = prefs, scope = scope)
            }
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

                Spacer(Modifier.height(4.dp))
                HorizontalDivider()
                Spacer(Modifier.height(4.dp))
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

                Spacer(Modifier.height(4.dp))
                HorizontalDivider()
                Spacer(Modifier.height(4.dp))
                Titulo(Icons.Rounded.Accessibility, stringResource(R.string.config_acessibilidade))
                LinhaInterruptor(stringResource(R.string.config_animacoes), config.animacoes, { v -> scope.launch { prefs.atualizarAnimacoes(v) } })

                Spacer(Modifier.height(4.dp))
                HorizontalDivider()
                Spacer(Modifier.height(4.dp))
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
            }

            if (aba == 1) {
                PersonalizarAba(config, prefs, scope, config.idioma)
            }

            if (aba == 2) {
                Titulo(Icons.Rounded.Storage, stringResource(R.string.espaco_titulo))
                EspacoEmDisco()
                Spacer(Modifier.height(4.dp))
                HorizontalDivider()
                Spacer(Modifier.height(4.dp))
                Titulo(Icons.Rounded.Storage, stringResource(R.string.base_titulo))
                BaseDeDados()
                Spacer(Modifier.height(4.dp))
                HorizontalDivider()
                Spacer(Modifier.height(4.dp))
                LinhaInterruptor("JPEG XL", config.usarJpegXl, { v -> scope.launch { prefs.atualizarJpegXl(v) } })
                LinhaInterruptor(
                    stringResource(R.string.config_dados_moveis),
                    config.usarDadosMoveis,
                    { v ->
                        scope.launch {
                            prefs.atualizarDadosMoveis(v)
                            if (v) {
                                SincronizadorDrive.agendarAgora(contexto)
                            }
                        }
                    },
                )

                HorizontalDivider()
                val conectadoEmail = config.contaGoogleEmail?.takeIf { it.isNotBlank() }
                Titulo(
                    if (conectadoEmail != null) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                    stringResource(R.string.config_conta_google_opcional),
                )
                Text(
                    text = stringResource(R.string.config_aviso_google_depois),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (conectadoEmail != null) {
                    Surface(
                        shape = FormaBotao,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(conectadoEmail, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                stringResource(R.string.config_google_pasta_associada, config.pastaRaizDrive),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            enabled = !estadoSync.sincronizando,
                            onClick = {
                                scope.launch {
                                    val ok = SincronizadorDrive.sincronizarAgora(contexto)
                                    if (ok) {
                                        ToastBus.sucesso(contexto.getString(R.string.toast_sync_concluida))
                                    } else {
                                        SincronizadorDrive.estado.value.ultimoErro?.let { ToastBus.erro(it) }
                                    }
                                }
                            },
                            shape = FormaBotao,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(
                                    if (estadoSync.sincronizando) R.string.drive_sincronizando else R.string.drive_sincronizar_agora,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = { confirmarDesconectar = true },
                            shape = FormaBotao,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) { Text(stringResource(R.string.config_google_desconectar)) }
                    }
                    estadoSync.ultimoErro?.let { errSync ->
                        Text(
                            text = errSync,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    Button(
                        enabled = !conectandoGoogle,
                        onClick = { iniciarFluxoGoogle("conectar") },
                        shape = FormaBotao,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(stringResource(if (conectandoGoogle) R.string.config_google_conectando else R.string.config_conectar_google))
                    }
                }
                erroGoogle?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (confirmarDesconectar) {
                    DuplaConfirmacao(
                        pergunta = stringResource(R.string.config_google_confirmar_desconectar),
                        onConfirmar = {
                            confirmarDesconectar = false
                            scope.launch { prefs.atualizarContaGoogle(null, null) }
                        },
                        onFechar = { confirmarDesconectar = false },
                    )
                }
                CampoAutomatico(
                    stringResource(R.string.config_drive_pasta_raiz),
                    config.pastaRaizDrive,
                    120,
                    { scope.launch { prefs.atualizarPastaRaiz(it) } },
                )

                Text(stringResource(R.string.config_planilhas_opcionais), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.config_tecnico_agenda), style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CampoEscolha(
                        rotulo = stringResource(R.string.config_tecnico_agenda),
                        valor = config.tecnicoAgenda,
                        opcoes = tecnicos.map { it.nome to it.nome },
                        onEscolher = { escolhido -> scope.launch { prefs.atualizarTecnicoAgenda(escolhido) } },
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { gerenciarTecnicos = true }) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.tecnicos_gerenciar),
                        )
                    }
                }
                val listaPlanilhas = remember(config.planilhasJson) { listaPlanilhasIds() }
                if (listaPlanilhas.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = novaPlanilha,
                            onValueChange = { novaPlanilha = it },
                            label = { Text(stringResource(R.string.config_planilha_placeholder)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            enabled = novaPlanilha.isNotBlank() && !lendoPlanilha,
                            onClick = {
                                val entrada = novaPlanilha.trim()
                                if (conectadoEmail != null) {
                                    planilhaManualPendente = entrada
                                    novaPlanilha = ""
                                    iniciarFluxoGoogle("validar_manual")
                                } else {
                                    novaPlanilha = ""
                                    validarEImportarComToken(null, entrada)
                                }
                            },
                        ) { Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.comum_adicionar)) }
                        if (conectadoEmail != null) {
                            IconButton(
                                enabled = !conectandoGoogle && !lendoPlanilha,
                                onClick = { iniciarFluxoGoogle("planilhas") },
                            ) {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.config_google_buscar_planilhas),
                                )
                            }
                        }
                    }
                } else {
                    listaPlanilhas.forEach { (idPl, nomePl) ->
                        Surface(
                            shape = FormaBotao,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = nomePl,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(
                                    enabled = !lendoPlanilha && !conectandoGoogle,
                                    onClick = {
                                        if (conectadoEmail != null) {
                                            iniciarFluxoGoogle("ler_planilhas")
                                        } else {
                                            sincronizarTodasPlanilhasComToken(null)
                                        }
                                    },
                                ) {
                                    if (lendoPlanilha) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(
                                            Icons.Rounded.Refresh,
                                            contentDescription = stringResource(R.string.planilha_ler_agora),
                                        )
                                    }
                                }
                                IconButton(
                                    enabled = !lendoPlanilha,
                                    onClick = {
                                        resumoPlanilha = null
                                        erroPlanilha = null
                                        val arr = org.json.JSONArray()
                                        listaPlanilhas.filter { it.first != idPl }.forEach { (pid, pnome) ->
                                            arr.put(org.json.JSONObject().put("id", pid).put("name", pnome))
                                        }
                                        scope.launch { prefs.atualizarPlanilhas(arr.toString()) }
                                    },
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.comum_excluir))
                                }
                            }
                        }
                    }
                }
                if (lendoPlanilha) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = stringResource(R.string.planilha_validando),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                resumoPlanilha?.let { msg ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = FormaBotao,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = msg,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                erroPlanilha?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (gerenciarTecnicos) {
                    GerenciarTecnicos(
                        tecnicos = tecnicos,
                        onFechar = { gerenciarTecnicos = false },
                        onSalvar = { atualizado ->
                            scope.launch {
                                tecnicoDao.salvar(atualizado)
                                if (atualizado.excluidoEm != null && config.tecnicoAgenda == atualizado.nome) {
                                    prefs.atualizarTecnicoAgenda("")
                                }
                            }
                        },
                        onNovo = { nome ->
                            scope.launch {
                                tecnicoDao.salvar(TecnicoEntity(UUID.randomUUID().toString(), nome))
                                prefs.atualizarTecnicoAgenda(nome)
                            }
                        },
                    )
                }

                listaPlanilhasAberta?.let { (tok, lista) ->
                    DialogoListaPlanilhas(
                        planilhas = lista,
                        onEscolher = { escolhida ->
                            listaPlanilhasAberta = null
                            validarEImportarComToken(tok, escolhida.id, escolhida.nome)
                        },
                        onProcurarOutra = {
                            listaPlanilhasAberta = null
                            if (GoogleDrivePicker.possuiChavePicker()) tokenPickerAberto = tok else erroPlanilha = semChavePickerTexto
                        },
                        onFechar = { listaPlanilhasAberta = null },
                    )
                }

                tokenPickerAberto?.let { tok ->
                    DialogoPickerPlanilha(
                        accessToken = tok,
                        onSelecionada = { escolhida ->
                            tokenPickerAberto = null
                            validarEImportarComToken(tok, escolhida.id, escolhida.nome)
                        },
                        onCancelar = {
                            tokenPickerAberto = null
                            erroPlanilha = pickerCanceladoTexto
                        },
                        onErro = { msg ->
                            tokenPickerAberto = null
                            erroPlanilha = msg
                        },
                    )
                }

                OutlinedButton(
                    onClick = onAbrirGerenciarCategorias,
                    shape = FormaBotao,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null)
                    androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.equipamentos_gerenciar_categorias))
                }
            }

            if (aba == 3) {
                SecaoPrivacidade()
            }
        }
    }
}

/** Política de privacidade em blocos curtos, do mais importante para o detalhe. */
@Composable
private fun SecaoPrivacidade() {
    Titulo(Icons.Rounded.PrivacyTip, stringResource(R.string.config_privacidade))
    Text(stringResource(R.string.priv_intro), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    val blocos = listOf(
        R.string.priv_nada_titulo to listOf(R.string.priv_nada_texto),
        R.string.priv_aparelho_titulo to listOf(R.string.priv_aparelho_texto),
        R.string.priv_rede_titulo to listOf(
            R.string.priv_rede_drive, R.string.priv_rede_mapas, R.string.priv_rede_links,
            R.string.priv_rede_atualizacoes, R.string.priv_rede_base,
        ),
        R.string.priv_permissoes_titulo to listOf(R.string.priv_permissoes_texto),
        R.string.priv_saida_titulo to listOf(R.string.priv_saida_texto),
        R.string.priv_controle_titulo to listOf(R.string.priv_controle_texto),
        R.string.priv_contato_titulo to listOf(R.string.priv_contato_texto),
    )
    blocos.forEach { (titulo, textos) ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = FormaBotao,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(titulo),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() },
                )
                textos.forEach { id ->
                    Text(
                        (if (textos.size > 1) "• " else "") + stringResource(id),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SecaoAtualizacoesAndroid(
    config: ConfigUsuario,
    prefs: PreferenciasStore,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    var verificando by remember { mutableStateOf(false) }
    var baixando by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<InfoAtualizacaoAndroid?>(null) }
    var mensagem by remember { mutableStateOf<String?>(null) }
    var erro by remember { mutableStateOf<String?>(null) }

    val txtSemRelease = stringResource(R.string.atualizacao_sem_release)
    val txtAtualizada = stringResource(R.string.atualizacao_atualizada)
    val txtInstaladorAberto = stringResource(R.string.atualizacao_instalador_aberto)
    val txtErroChecksum = stringResource(R.string.atualizacao_erro_checksum)

    fun verificarAgora() {
        if (verificando || baixando) return
        scope.launch {
            verificando = true
            erro = null
            mensagem = null
            runCatching { AtualizadorApp.verificarAgora(BuildConfig.VERSION_NAME) }
                .onSuccess { res ->
                    info = res
                    prefs.atualizarUltimaVerificacaoAtualizacao(res.verificadaEm)
                    when {
                        res.semRelease -> mensagem = txtSemRelease
                        !res.disponivel -> mensagem = txtAtualizada
                    }
                }
                .onFailure { e ->
                    erro = e.message ?: e.javaClass.simpleName
                }
            verificando = false
        }
    }

    LaunchedEffect(config.atualizacaoAutomatica) {
        if (config.atualizacaoAutomatica && info == null && !verificando) {
            verificarAgora()
        }
    }

    Titulo(Icons.Rounded.SystemUpdate, stringResource(R.string.config_atualizacoes))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = FormaBotao,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "${stringResource(R.string.app_nome)} · ${BuildConfig.VERSION_NAME} (${stringResource(R.string.app_beta)})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.config_atualizacao_info),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinhaInterruptor(
                stringResource(R.string.atualizacao_automatica),
                config.atualizacaoAutomatica,
                { v -> scope.launch { prefs.atualizarAtualizacaoAutomatica(v) } },
            )
            if (config.ultimaVerificacaoAtualizacao.isNotBlank()) {
                Text(
                    text = "${stringResource(R.string.atualizacao_ultima_verificacao)}: ${config.ultimaVerificacaoAtualizacao}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = { verificarAgora() },
                enabled = !verificando && !baixando,
                shape = FormaBotao,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            ) {
                if (verificando) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.atualizacao_verificando))
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.atualizacao_verificar))
                }
            }
            erro?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            mensagem?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            val alvo = info
            if (alvo != null && alvo.disponivel && alvo.versaoNova != null) {
                HorizontalDivider()
                Text(
                    text = "${stringResource(R.string.atualizacao_disponivel)}: ${alvo.versaoNova}",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (alvo.notas.isNotBlank()) {
                    Text(
                        text = "${stringResource(R.string.atualizacao_notas)}:\n${alvo.notas}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (!alvo.urlAsset.isNullOrBlank() && !alvo.sha256Esperado.isNullOrBlank()) {
                    Button(
                        onClick = {
                            scope.launch {
                                baixando = true
                                erro = null
                                mensagem = null
                                runCatching {
                                    val apk = AtualizadorApp.baixarEValidarApk(context, BuildConfig.VERSION_NAME, alvo)
                                    AtualizadorApp.abrirInstaladorApk(context, apk)
                                }
                                    .onSuccess { mensagem = txtInstaladorAberto }
                                    .onFailure { e -> erro = e.message ?: txtErroChecksum }
                                baixando = false
                            }
                        },
                        enabled = !baixando,
                        shape = FormaBotao,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                    ) {
                        if (baixando) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.atualizacao_baixando))
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.atualizacao_baixar_instalar))
                        }
                    }
                }
            }
        }
    }
}
