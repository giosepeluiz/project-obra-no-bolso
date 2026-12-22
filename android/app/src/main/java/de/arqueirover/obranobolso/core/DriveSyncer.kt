package de.arqueirover.obranobolso.core

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import de.arqueirover.obranobolso.BuildConfig
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.data.ConfigUsuario
import de.arqueirover.obranobolso.data.DocumentoEntity
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.FotoEntity
import de.arqueirover.obranobolso.data.NotaEntity
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.data.PreferenciasStore
import de.arqueirover.obranobolso.data.VideoAcessoEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

data class EstadoSincroniaDrive(
    val sincronizando: Boolean = false,
    val ultimaSincroniaEm: String? = null,
    val ultimoErro: String? = null,
    val obrasEnviando: Set<String> = emptySet(),
)

/** Exceção para falhas transitórias de rede/limite que pedem nova tentativa no WorkManager. */
internal class ErroTransitorioDrive(msg: String, cause: Throwable? = null) : RuntimeException(msg, cause)

/**
 * Motor real de envio e sincronização ao Google Drive.
 * Regra absoluta: grava local -> envia ao Drive -> valida MD5 + tamanho -> marca CONFIRMADO.
 */
/** Subpastas que o app cria dentro da pasta de cada obra no Drive (iguais no PC). */
object PastasObraDrive {
    const val FOTOS = "FOTOS DA OBRA"
    const val PROJETO = "PROJETO DE OBRA"
    const val RASCUNHO = "RASCUNHO"
    const val EQUIPAMENTOS = "EQUIPAMENTOS"
    const val ACESSO = "ACESSO À OBRA"
    const val NOTAS = "NOTAS"

    /** As pastas renomeadas mantêm a chave antiga: a pasta que já existe só ganha o nome novo. */
    fun chave(nome: String): String = when (nome) {
        PROJETO -> "PROJETO EM OBRA"
        RASCUNHO -> "DESENHO TECNICO"
        ACESSO -> "ACESSO A OBRA"
        else -> nome
    }

    /** Subpasta de um PDF: projeto, equipamento ou o resto da obra. */
    fun deDocumento(tipo: String, equipamentoId: String?): String = when {
        tipo == "project" -> PROJETO
        !equipamentoId.isNullOrBlank() -> EQUIPAMENTOS
        else -> FOTOS
    }
}

object SincronizadorDrive {
    private const val NOME_TRABALHO = "obra_sync_drive"
    private const val LIMITE_MULTIPART_BYTES = 4L * 1024L * 1024L

    private val trava = Mutex()
    private val _estado = MutableStateFlow(EstadoSincroniaDrive())
    val estado: StateFlow<EstadoSincroniaDrive> = _estado.asStateFlow()

    /**
     * Intervalo escolhido em Personalizar (ver [IntervaloSincronia]); a tela principal mantém este valor em dia.
     * Nos modos "só manual" e "1 vez por dia" as alterações não disparam envio por conta própria.
     */
    @Volatile
    var intervaloMin: Int = IntervaloSincronia.AUTOMATICO

    /** Agenda sincronização em segundo plano sempre que houver alterações ou conexão. */
    fun agendarAgora(context: Context, forcar: Boolean = false) {
        if (!BuildConfig.GOOGLE_CONFIGURADO) return
        if (!forcar && (intervaloMin == IntervaloSincronia.MANUAL || intervaloMin == IntervaloSincronia.UMA_VEZ_POR_DIA)) return
        val appCtx = context.applicationContext
        val req = OneTimeWorkRequestBuilder<FilaEnvioWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 20, TimeUnit.SECONDS)
            .build()
        runCatching {
            WorkManager.getInstance(appCtx)
                .enqueueUniqueWork(NOME_TRABALHO, ExistingWorkPolicy.REPLACE, req)
        }
    }

    /** Executa imediatamente a sincronização completa das obras ativas e mídias pendentes. */
    suspend fun sincronizarAgora(context: Context): Boolean = trava.withLock {
        withContext(Dispatchers.IO) {
            if (!BuildConfig.GOOGLE_CONFIGURADO) return@withContext true

            val appCtx = context.applicationContext
            val prefs = PreferenciasStore(appCtx)
            val cfg = prefs.configFlow.first()
            if (cfg.contaGoogleEmail.isNullOrBlank()) {
                _estado.update { it.copy(sincronizando = false, obrasEnviando = emptySet(), ultimoErro = null) }
                return@withContext true
            }

            if (!RedeMovel.podeEnviar(RedeMovel.emDadosMoveis(appCtx), cfg.usarDadosMoveis, cfg.avisoDadosOculto)) {
                _estado.update {
                    it.copy(
                        sincronizando = false,
                        obrasEnviando = emptySet(),
                        ultimoErro = appCtx.getString(R.string.drive_bloqueado_dados_moveis),
                    )
                }
                return@withContext false
            }

            _estado.update { it.copy(sincronizando = true, ultimoErro = null) }
            try {
                val token = when (val auth = GoogleDriveAuth.solicitarAutorizacao(appCtx)) {
                    is GoogleDriveAuth.ResultadoAutorizacao.Sucesso -> auth.accessToken
                    is GoogleDriveAuth.ResultadoAutorizacao.PrecisaConsentimento -> {
                        _estado.update {
                            it.copy(
                                sincronizando = false,
                                obrasEnviando = emptySet(),
                                ultimoErro = "Autorize novamente a conta Google nas Configurações.",
                            )
                        }
                        return@withContext false
                    }
                }

                val db = AppDatabase.obter(appCtx)
                val nomeRaiz = cfg.pastaRaizDrive.trim().ifEmpty { "OBRA NO BOLSO" }
                val raizId = garantirPastaRaizExistente(token, nomeRaiz, cfg.pastaRaizDriveId)
                if (raizId != cfg.pastaRaizDriveId) {
                    prefs.atualizarContaGoogle(cfg.contaGoogleEmail, raizId)
                }

                processarExclusoesPendentes(token, db)
                puxarObrasDoDrive(appCtx, token, raizId, db)

                // Prédios primeiro: a pasta do apartamento é criada dentro da do prédio.
                val obrasAtivas = db.obraDao().listarAtivas().filter { !it.soPlanilha }.sortedBy { it.predioId != null }
                // Um problema numa obra não trava as outras: segue em frente e avisa no fim.
                var falhaObra: String? = null
                for (obra in obrasAtivas) {
                    _estado.update { it.copy(obrasEnviando = it.obrasEnviando + obra.id) }
                    try {
                        sincronizarObra(token, raizId, db, obra)
                    } catch (e: ErroTransitorioDrive) {
                        throw e
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        android.util.Log.w("SincronizadorDrive", "Falha ao enviar a obra ${obra.id}", t)
                        if (falhaObra == null) falhaObra = "${obra.nome}: ${t.message ?: t.javaClass.simpleName}"
                    } finally {
                        _estado.update { it.copy(obrasEnviando = it.obrasEnviando - obra.id) }
                    }
                }

                atualizarIndiceEConfig(token, raizId, db, cfg, prefs)
                _estado.update {
                    it.copy(
                        sincronizando = false,
                        ultimaSincroniaEm = RegrasLocal.agoraIsoUtc(),
                        ultimoErro = falhaObra,
                        obrasEnviando = emptySet(),
                    )
                }
                falhaObra == null
            } catch (e: ErroTransitorioDrive) {
                _estado.update {
                    it.copy(
                        sincronizando = false,
                        ultimoErro = e.message,
                        obrasEnviando = emptySet(),
                    )
                }
                throw e
            } catch (t: Throwable) {
                _estado.update {
                    it.copy(
                        sincronizando = false,
                        ultimoErro = t.message ?: t.javaClass.simpleName,
                        obrasEnviando = emptySet(),
                    )
                }
                false
            }
        }
    }

    private val TIPOS_DE_TEXTO = setOf("nota", "alerta", "solicitar_cliente")

    internal fun deveAtualizarLocal(
        versaoLocal: Long,
        atualizadoLocal: String,
        versaoRemota: Long,
        atualizadoRemoto: String,
    ): Boolean = when {
        versaoRemota != versaoLocal -> versaoRemota > versaoLocal
        else -> atualizadoRemoto > atualizadoLocal
    }

    internal fun precisaEnviarObra(
        driveObraJsonId: String,
        sincronizadaVersao: Long,
        versao: Long,
        temFotoPendente: Boolean,
        temVideoPendente: Boolean,
        temNotaPendente: Boolean,
        temEquipPendente: Boolean,
        temDocPendente: Boolean,
    ): Boolean =
        driveObraJsonId.isBlank() ||
            sincronizadaVersao < versao ||
            temFotoPendente ||
            temVideoPendente ||
            temNotaPendente ||
            temEquipPendente ||
            temDocPendente

    /** Nomes dos campos de `details` em inglês e nos arquivos antigos. */
    private val CAMPOS_DETALHES = listOf(
        "name" to "nome", "fo" to "fo", "quote" to "orc", "client" to "cliente", "owner" to "donoDaObra", "phone" to "telefone",
        "ownerPhone" to "telefoneDono", "contact" to "contato", "material" to "material", "thickness" to "espessura",
        "edges" to "frentes", "installation" to "instalacao", "details" to "pormenores", "visitDate" to "dataVisita",
        "technician" to "tecnico", "address" to "morada",
    )

    private suspend fun puxarObrasDoDrive(
        context: Context,
        token: String,
        raizId: String,
        db: AppDatabase,
    ) {
        // Os apartamentos ficam dentro da pasta do prédio e entram na fila quando ele é lido.
        val fila = ArrayDeque(runCatching { listarPastasFilhas(token, raizId, false) }.getOrNull() ?: return)
        val dao = db.obraDao()
        val bloqueadosPorExclusao = db.exclusaoDriveDao().listarTodas().mapNotNull { it.obraId }.toSet()
        val dirMidiaRaiz = File(context.filesDir, "midia").apply { mkdirs() }

        while (fila.isNotEmpty()) {
            val (pastaId, _) = fila.removeFirst()
            val obraJsonId = runCatching {
                buscarArquivoPorNome(token, pastaId, "job.json")
                    ?: buscarArquivoPorNome(token, pastaId, "obra.json")
            }.getOrNull() ?: continue
            val bytesJson = runCatching { baixarArquivoBytes(token, obraJsonId) }.getOrNull() ?: continue
            val root = runCatching { JSONObject(String(bytesJson, Charsets.UTF_8)) }.getOrNull() ?: continue
            val obraId = root.optString("id").trim()
            if (obraId.isEmpty() || obraId in bloqueadosPorExclusao) continue
            val excluidoRoot = jsonStr(root, "deletedAt", "excluidoEm")
            if (excluidoRoot.isNotBlank()) continue

            fun lerCampoDados(en: String, pt: String): String {
                val dadosObj = jsonObj(root, "details", "dados")
                if (dadosObj != null) {
                    val campo = jsonObj(dadosObj, en, pt)
                    if (campo != null) return jsonStr(campo, "value", "valor")
                }
                return jsonStr(root, en, pt)
            }

            val criadoEm = jsonStr(root, "createdAt", "criadoEm").ifBlank { RegrasLocal.agoraIsoUtc() }
            val atualizadoEm = jsonStr(root, "updatedAt", "atualizadoEm").ifBlank { criadoEm }
            val versaoRemota = jsonLong(root, "version", "versao", 1L).coerceAtLeast(1L)
            // Ciclo da obra no Drive: (início do ciclo, arquivada à mão em).
            val remotoCiclo: Pair<String?, String?> =
                jsonStr(root, "cycleAt", "cicloEm").ifBlank { null } to jsonStr(root, "archivedAt", "arquivadaEm").ifBlank { null }

            val linkPastaRemoto = RegrasPlanilha.linkPastaDrive(jsonStr(root, "sheetFolderLink", "sheetFolderLink")).orEmpty()
            val locObj = jsonObj(root, "location", "localizacao")
            val capObj = locObj?.let { jsonObj(it, "captured", "capturada") ?: jsonObj(it, "expected", "prevista") }
            val locLink = capObj?.optString("link")?.takeIf { it.isNotBlank() }
                ?: root.optString("localizacaoLink").takeIf { it.isNotBlank() && !root.isNull("localizacaoLink") }
            val locLat = capObj?.let { jsonDoubleOrNull(it, "lat", "lat") }
                ?: jsonDoubleOrNull(root, "localizacaoLat", "localizacaoLat")
            val locLon = capObj?.let { jsonDoubleOrNull(it, "lon", "lon") }
                ?: jsonDoubleOrNull(root, "localizacaoLon", "localizacaoLon")

            val itensObj = jsonObj(root, "items", "itens")
            val itensJson = itensObj?.let { normalizarItensParaIngles(it).toString() } ?: "{}"
            val confObj = jsonObj(root, "review", "conferencia")
            val confJson = confObj?.let { normalizarConferenciaParaIngles(it).toString() } ?: "{}"
            val estadoRemoto = enumParaLocalEstado(jsonStr(root, "status", "estado").ifBlank { "in_progress" })
            val origemRemota = jsonStr(root, "origin", "origem").ifBlank { if (estadoRemoto == "preparada") "pc" else "android" }
            val tipoLocal = enumParaLocalTipo(jsonStr(root, "type", "tipo").ifBlank { "job" })

            val foRemoto = lerCampoDados("fo", "fo")
            val cliRemoto = lerCampoDados("client", "cliente")
            val dataRemota = lerCampoDados("visitDate", "dataVisita")
            fun normChave(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .uppercase(java.util.Locale.ROOT)
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .joinToString(" ")

            val local = dao.buscarPorId(obraId)
            if (local?.excluidoEm != null) continue
            val predioId = root.optString("buildingId").takeIf { it.isNotBlank() && !root.isNull("buildingId") } ?: local?.predioId
            if (predioId != null && dao.buscarPorId(predioId)?.excluidoEm != null) continue
            if (tipoLocal == "predio") {
                runCatching { listarPastasFilhas(token, pastaId, true) }.getOrNull()?.let { fila.addAll(it) }
            }
            // Os campos com as chaves em inglês, venham como vierem.
            val detalhes = JSONObject()
            jsonObj(root, "details", "dados")?.let { d ->
                for ((en, pt) in CAMPOS_DETALHES) {
                    val c = jsonObj(d, en, pt) ?: continue
                    detalhes.put(
                        en,
                        JSONObject().put("value", jsonStr(c, "value", "valor"))
                            .put("createdAt", jsonStr(c, "createdAt", "criadoEm").ifBlank { criadoEm })
                            .put("updatedAt", jsonStr(c, "updatedAt", "atualizadoEm").ifBlank { atualizadoEm })
                            .put("updatedBy", jsonStr(c, "updatedBy", "atualizadoPor"))
                            .put("version", jsonLong(c, "version", "versao", 1L))
                            .put("history", jsonArr(c, "history", "historico") ?: JSONArray()),
                    )
                }
            }
            // Um app antigo regrava a obra sem este campo: ausente nunca apaga o que já se sabe.
            val ocultosJson = root.optJSONArray("hiddenAppliances")?.toString() ?: local?.equipamentosOcultosJson ?: "[]"
            if (local == null) {
                val foN = normChave(foRemoto)
                val cliN = normChave(cliRemoto)
                val dataN = normChave(dataRemota)
                for (stub in dao.listarAtivas().filter { predioId == null && it.soPlanilha && it.excluidoEm == null && it.id != obraId }) {
                    val bateFo = foN.isNotEmpty() && normChave(stub.fo) == foN && normChave(stub.cliente) == cliN
                    val bateSemFo = cliN.isNotEmpty() && dataN.isNotEmpty() && normChave(stub.cliente) == cliN && normChave(stub.dataVisita) == dataN
                    if (bateFo || bateSemFo) {
                        dao.removerPorId(stub.id)
                    }
                }
                val conclusaoObj = jsonObj(root, "completion", "conclusao")
                val buildingObj = jsonObj(root, "building", "predio")
                val modoPredio = enumParaLocalModoPredio(buildingObj?.let { jsonStr(it, "appliancesAt", "equipamentosNo") }.orEmpty())
                fun confEstado(en: String, pt: String): String? =
                    confObj?.let { enumParaLocalEstadoConf(jsonStr(it, en, pt)).takeIf { v -> v.isNotBlank() } }
                dao.salvar(
                    ObraEntity(
                        id = obraId,
                        nome = lerCampoDados("name", "nome").ifBlank { obraId },
                        fo = lerCampoDados("fo", "fo"),
                        cliente = lerCampoDados("client", "cliente"),
                        telefone = lerCampoDados("phone", "telefone"),
                        contato = lerCampoDados("contact", "contato"),
                        material = lerCampoDados("material", "material"),
                        espessura = lerCampoDados("thickness", "espessura"),
                        morada = lerCampoDados("address", "morada"),
                        dataVisita = lerCampoDados("visitDate", "dataVisita"),
                        tecnico = lerCampoDados("technician", "tecnico"),
                        pormenores = lerCampoDados("details", "pormenores"),
                        tipo = tipoLocal,
                        estado = estadoRemoto,
                        localizacaoLink = locLink,
                        localizacaoLat = locLat,
                        localizacaoLon = locLon,
                        localizacaoAviso = null,
                        conferenciaRegua = confEstado("ruler", "regua"),
                        conferenciaCentros = confEstado("centers", "centros"),
                        conferenciaRtForra = confEstado("backsplashFiller", "rtForra"),
                        conferenciaEquipamentos = confEstado("appliances", "equipamentos"),
                        conferenciaAcesso = confEstado("access", "acesso"),
                        conferenciaSolicitar = confEstado("request", "solicitar"),
                        predioModoEquipamentos = modoPredio,
                        editadaAposConclusaoEm = conclusaoObj?.let { jsonStr(it, "editedAfterCompletionAt", "editadaAposConclusaoEm") }?.takeIf { it.isNotBlank() },
                        concluidaEm = conclusaoObj?.let { jsonStr(it, "completedAt", "concluidaEm") }?.takeIf { it.isNotBlank() },
                        criadoEm = criadoEm,
                        atualizadoEm = atualizadoEm,
                        versao = versaoRemota,
                        excluidoEm = null,
                        itensJson = itensJson,
                        orc = lerCampoDados("quote", "orc"),
                        donoDaObra = lerCampoDados("owner", "donoDaObra"),
                        telefoneDono = lerCampoDados("ownerPhone", "telefoneDono"),
                        frentes = lerCampoDados("edges", "frentes"),
                        cicloEm = jsonStr(root, "cycleAt", "cicloEm").ifBlank { criadoEm },
                        arquivadaEm = jsonStr(root, "archivedAt", "arquivadaEm").takeIf { it.isNotBlank() },
                        linkPastaPlanilha = linkPastaRemoto,
                        conferenciaJson = confJson,
                        drivePastaId = pastaId,
                        driveObraJsonId = obraJsonId,
                        sincronizadaVersao = versaoRemota,
                        origem = origemRemota,
                        predioId = predioId,
                        equipamentosOcultosJson = ocultosJson,
                        instalacao = lerCampoDados("installation", "instalacao"),
                        baseDriveJson = detalhes.toString(),
                    ),
                )
            } else {
                val remotoMaisNovo = local.soPlanilha || deveAtualizarLocal(local.versao, local.atualizadoEm, versaoRemota, atualizadoEm)
                val conclusao = jsonObj(root, "completion", "conclusao")
                val (ciclo, arquivada) = RegrasLocal.cicloVencedor(local.cicloEm to local.arquivadaEm, remotoCiclo)
                fun <T> novo(remoto: T, atual: T): T = if (remotoMaisNovo) remoto else atual
                val historicoAntes = detalhes.toString()
                val campos = JuncaoDrive.juntarCampos(local, detalhes, remotoMaisNovo, predioId != null)
                val confLocal = local.conferenciaJson.takeIf { it.isNotBlank() } ?: "{}"
                val confLocalEm = runCatching { JSONObject(confLocal).optString("updatedAt") }.getOrDefault("")
                val confRemotaEm = confObj?.let { jsonStr(it, "updatedAt", "atualizadoEm") }.orEmpty()
                val confVence = if (confLocalEm.isBlank() && confRemotaEm.isBlank()) remotoMaisNovo else confRemotaEm > confLocalEm
                var junta = campos.copy(
                    estado = if (jsonStr(root, "status", "estado").isBlank()) local.estado else JuncaoDrive.estado(local.estado, estadoRemoto),
                    concluidaEm = conclusao?.let { jsonStr(it, "completedAt", "concluidaEm") }?.ifBlank { null }
                        ?.let { if (remotoMaisNovo || local.concluidaEm == null) it else local.concluidaEm } ?: local.concluidaEm,
                    editadaAposConclusaoEm = listOfNotNull(
                        local.editadaAposConclusaoEm,
                        conclusao?.let { jsonStr(it, "editedAfterCompletionAt", "editadaAposConclusaoEm") }?.ifBlank { null },
                    ).maxOrNull(),
                    // Obra que virou prédio no outro aparelho.
                    tipo = if (jsonStr(root, "type", "tipo").isNotBlank()) novo(tipoLocal, local.tipo) else local.tipo,
                    predioId = predioId,
                    equipamentosOcultosJson = novo(ocultosJson, local.equipamentosOcultosJson),
                    soPlanilha = false,
                    localizacaoLink = novo(if (predioId != null) locLink else locLink ?: local.localizacaoLink, local.localizacaoLink),
                    localizacaoLat = novo(if (predioId != null) locLat else locLat ?: local.localizacaoLat, local.localizacaoLat),
                    localizacaoLon = novo(if (predioId != null) locLon else locLon ?: local.localizacaoLon, local.localizacaoLon),
                    itensJson = JuncaoDrive.juntarItens(local.itensJson, itensJson, remotoMaisNovo && (itensJson != "{}" || predioId != null)),
                    conferenciaJson = if (confVence && confJson != "{}") confJson else local.conferenciaJson,
                    drivePastaId = pastaId,
                    driveObraJsonId = obraJsonId,
                    origem = novo(jsonStr(root, "origin", "origem").ifBlank { local.origem }, local.origem.ifBlank { origemRemota }),
                    linkPastaPlanilha = novo(linkPastaRemoto.ifBlank { local.linkPastaPlanilha }, local.linkPastaPlanilha),
                    cicloEm = ciclo ?: local.cicloEm,
                    arquivadaEm = arquivada,
                )
                val igualAoDrive = JuncaoDrive.campos(junta).all { (k, v) -> detalhes.optJSONObject(k)?.optString("value").orEmpty() == v } &&
                    JuncaoDrive.mesmasRespostas(junta.itensJson, itensJson) && junta.estado == estadoRemoto &&
                    (confVence || confLocal == "{}" || runCatching { JuncaoDrive.iguais(normalizarConferenciaParaIngles(JSONObject(confLocal)), JSONObject(confJson)) }.getOrDefault(false)) && !faltaNoDrive(root, db, obraId)
                junta = when {
                    // Tudo o que há aqui já está no Drive.
                    igualAoDrive && versaoRemota >= local.versao && detalhes.toString() == historicoAntes ->
                        junta.copy(versao = versaoRemota, atualizadoEm = maxOf(atualizadoEm, novo("", local.atualizadoEm)), sincronizadaVersao = versaoRemota)
                    // Mudou aqui e não lá: segue para envio como está.
                    versaoRemota <= local.sincronizadaVersao && local.versao > local.sincronizadaVersao -> junta
                    // Mudaram os dois (ou um gravou por cima do outro): o resultado é uma versão nova.
                    else -> junta.copy(versao = maxOf(local.versao, versaoRemota) + 1L, atualizadoEm = RegrasLocal.agoraIsoUtc(), sincronizadaVersao = versaoRemota)
                }.copy(baseDriveJson = detalhes.toString())
                if (junta != local) dao.salvar(junta)
            }
            jsonStr(root, "measuredAt", "medidaEm").takeIf { it.isNotBlank() }?.let { dao.anotarMedicao(obraId, it) }

            val dirObra = File(dirMidiaRaiz, obraId).apply { mkdirs() }

            val mapaFotoEquipamento = mutableMapOf<String, String>()
            jsonArr(root, "appliances", "equipamentos")?.let { eqPreArr ->
                for (i in 0 until eqPreArr.length()) {
                    val eObj = eqPreArr.optJSONObject(i) ?: continue
                    if (jsonStr(eObj, "deletedAt", "excluidoEm").isNotBlank()) continue
                    val eidPre = eObj.optString("id").trim()
                    if (eidPre.isEmpty()) continue
                    val fIds = jsonArr(eObj, "photos", "fotos") ?: continue
                    for (j in 0 until fIds.length()) {
                        val pid = fIds.optString(j).trim()
                        if (pid.isNotEmpty()) mapaFotoEquipamento[pid] = eidPre
                    }
                }
            }

            // Fotos remotas
            val fotosArr = jsonArr(root, "photos", "fotos")
            if (fotosArr != null) {
                for (i in 0 until fotosArr.length()) {
                    val fObj = fotosArr.optJSONObject(i) ?: continue
                    val fid = fObj.optString("id").trim()
                    val excluidaLa = jsonStr(fObj, "deletedAt", "excluidoEm")
                    if (excluidaLa.isNotBlank()) {
                        // Apagada no outro aparelho: sai daqui também.
                        dao.buscarFoto(fid)?.takeIf { it.excluidoEm == null }?.let { f ->
                            dao.salvarFoto(f.copy(excluidoEm = excluidaLa, atualizadoEm = excluidaLa))
                            File(f.caminhoLocal).delete()
                            f.caminhoMiniatura?.let { File(it).delete() }
                        }
                        continue
                    }
                    val fileId = fObj.optString("fileId").trim()
                    if (fid.isEmpty() || fileId.isEmpty()) continue
                    val eqIdFoto = mapaFotoEquipamento[fid]
                        ?: jsonStr(fObj, "applianceId", "equipamentoId").takeIf { it.isNotBlank() }
                    val formato = jsonStr(fObj, "format", "formato").ifBlank { "jpg" }
                    val nomeArq = jsonStr(fObj, "file", "arquivo").ifBlank { "foto_$fid.$formato" }
                    val dst = File(dirObra, nomeArq)
                    val fotoExist = dao.buscarFoto(fid)
                    if (fotoExist?.excluidoEm != null) continue // apagada aqui: não volta
                    if (fotoExist == null || !File(fotoExist.caminhoLocal).isFile) {
                        val bytes = runCatching { baixarArquivoBytes(token, fileId) }.getOrNull() ?: continue
                        FileOutputStream(dst).use { it.write(bytes); it.fd.sync() }
                        dao.salvarFoto(
                            FotoEntity(
                                id = fid,
                                obraId = obraId,
                                apartamentoId = null,
                                contexto = enumParaLocalContextoFoto(jsonStr(fObj, "context", "contexto")),
                                caminhoLocal = dst.absolutePath,
                                caminhoMiniatura = null,
                                formato = formato,
                                sha256 = fObj.optString("sha256"),
                                md5 = fObj.optString("md5"),
                                bytes = bytes.size.toLong(),
                                bytesOriginal = null,
                                estadoEnvio = "CONFIRMADO",
                                capturadaEm = jsonStr(fObj, "capturedAt", "capturadaEm").ifBlank { criadoEm },
                                atualizadoEm = jsonStr(fObj, "updatedAt", "atualizadoEm").ifBlank { atualizadoEm },
                                excluidoEm = null,
                                legendaJson = fotoExist?.legendaJson.orEmpty(),
                                driveFileId = fileId,
                                equipamentoId = eqIdFoto ?: fotoExist?.equipamentoId,
                            ),
                        )
                    } else if (RegrasLocal.fotoRemotaSubstitui(
                            arquivoLocal = File(fotoExist.caminhoLocal).name,
                            fileIdLocal = fotoExist.driveFileId,
                            estadoLocal = fotoExist.estadoEnvio,
                            atualizadaLocal = fotoExist.atualizadoEm,
                            arquivoRemoto = nomeArq,
                            fileIdRemoto = fileId,
                            atualizadaRemota = jsonStr(fObj, "updatedAt", "atualizadoEm"),
                        )
                    ) {
                        // Foto girada no PC: baixa o arquivo novo, confere e só então troca o antigo.
                        val bytes = runCatching { baixarArquivoBytes(token, fileId) }.getOrNull() ?: continue
                        val shaRemoto = fObj.optString("sha256")
                        val shaBaixado = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
                            .joinToString("") { "%02x".format(it) }
                        if (shaRemoto.isNotBlank() && !shaRemoto.equals(shaBaixado, ignoreCase = true)) continue
                        val temp = File(dirObra, "$nomeArq.tmp")
                        FileOutputStream(temp).use { it.write(bytes); it.fd.sync() }
                        if (!temp.renameTo(dst)) {
                            temp.delete()
                            continue
                        }
                        dao.salvarFoto(
                            fotoExist.copy(
                                caminhoLocal = dst.absolutePath,
                                caminhoMiniatura = null,
                                formato = formato,
                                sha256 = shaRemoto.ifBlank { shaBaixado },
                                md5 = fObj.optString("md5"),
                                bytes = bytes.size.toLong(),
                                driveFileId = fileId,
                                estadoEnvio = "CONFIRMADO",
                                atualizadoEm = jsonStr(fObj, "updatedAt", "atualizadoEm").ifBlank { fotoExist.atualizadoEm },
                                equipamentoId = eqIdFoto ?: fotoExist.equipamentoId,
                            ),
                        )
                        // Só depois de a foto nova estar no banco sai o arquivo velho e as miniaturas dele.
                        val velho = File(fotoExist.caminhoLocal)
                        if (velho.absolutePath != dst.absolutePath) velho.delete()
                        File(velho.parentFile, "_thumbnails/${fid}.jpg").delete()
                        File(velho.parentFile, "thumbs/${fid}.r.jpg").delete()
                    } else if (fotoExist.driveFileId.isBlank() || fotoExist.estadoEnvio != "CONFIRMADO" || (fotoExist.equipamentoId == null && eqIdFoto != null)) {
                        dao.salvarFoto(
                            fotoExist.copy(
                                driveFileId = fileId,
                                estadoEnvio = "CONFIRMADO",
                                equipamentoId = eqIdFoto ?: fotoExist.equipamentoId,
                            ),
                        )
                    }
                }
            }

            // Vídeos de acesso remotos
            val vidArr = jsonArr(root, "accessVideos", "videosAcesso")
            if (vidArr != null) {
                val locaisVid = dao.listarVideosDaObra(obraId).associateBy { it.id }
                for (i in 0 until vidArr.length()) {
                    val vObj = vidArr.optJSONObject(i) ?: continue
                    if (jsonStr(vObj, "deletedAt", "excluidoEm").isNotBlank()) continue
                    val vid = vObj.optString("id").trim()
                    val fileId = vObj.optString("fileId").trim()
                    if (vid.isEmpty() || fileId.isEmpty()) continue
                    val vExist = locaisVid[vid]
                    val nomeArq = jsonStr(vObj, "file", "arquivo").ifBlank { "acesso_$vid.mp4" }
                    val dst = File(dirObra, nomeArq)
                    if (vExist == null || !File(vExist.caminhoLocal).isFile) {
                        val bytes = runCatching { baixarArquivoBytes(token, fileId) }.getOrNull() ?: continue
                        FileOutputStream(dst).use { it.write(bytes); it.fd.sync() }
                        dao.salvarVideo(
                            VideoAcessoEntity(
                                id = vid,
                                obraId = obraId,
                                caminhoLocal = dst.absolutePath,
                                sha256 = vObj.optString("sha256"),
                                bytes = bytes.size.toLong(),
                                comprimido = jsonBool(vObj, "compressed", "comprimido", true),
                                audioMutado = jsonBool(vObj, "audioMuted", "audioMutado", true),
                                estadoEnvio = "CONFIRMADO",
                                criadoEm = jsonStr(vObj, "createdAt", "criadoEm").ifBlank { criadoEm },
                                atualizadoEm = jsonStr(vObj, "updatedAt", "atualizadoEm").ifBlank { atualizadoEm },
                                excluidoEm = null,
                                driveFileId = fileId,
                            ),
                        )
                    }
                }
            }

            // Notas remotas
            val notasArr = jsonArr(root, "notes", "notas")
            if (notasArr != null) {
                for (i in 0 until notasArr.length()) {
                    val nObj = notasArr.optJSONObject(i) ?: continue
                    val nid = nObj.optString("id").trim()
                    if (nid.isEmpty()) continue
                    val excluidaLa = jsonStr(nObj, "deletedAt", "excluidoEm")
                    if (excluidaLa.isNotBlank()) {
                        dao.buscarNota(nid)?.takeIf { it.excluidoEm == null }?.let { n ->
                            val v = maxOf(n.versao, jsonLong(nObj, "version", "versao", 1L))
                            dao.salvarNota(n.copy(excluidoEm = excluidaLa, atualizadoEm = excluidaLa, versao = v, sincronizadaVersao = v))
                        }
                        continue
                    }
                    val tipo = enumParaLocalTipoNota(jsonStr(nObj, "type", "tipo"))
                    val nv = jsonLong(nObj, "version", "versao", 1L).coerceAtLeast(1L)
                    val driveMidiaId = jsonStr(nObj, "driveMediaFileId", "driveMidiaFileId").trim()
                    val localNota = dao.buscarNota(nid)
                    if (localNota?.excluidoEm != null) continue // apagada aqui: não volta
                    val textoRemoto = jsonStr(nObj, "text", "texto")
                    var notaMaisNova = localNota == null ||
                        deveAtualizarLocal(localNota.versao, localNota.atualizadoEm, nv, jsonStr(nObj, "updatedAt", "atualizadoEm"))
                    val conflito = localNota != null && JuncaoDrive.mudaramOsDois(localNota.versao, localNota.sincronizadaVersao, nv, localNota.baseJson)
                    val baseRemota = JuncaoDrive.baseDaNota(textoRemoto, driveMidiaId)
                    // Desenho redesenhado nos dois aparelhos: o daqui vira uma nota nova e o do outro fica no lugar.
                    var copiaDaqui: NotaEntity? = null
                    if (conflito && localNota != null && tipo == "desenho" && driveMidiaId.isNotEmpty()) {
                        val midiaBase = JSONObject(localNota.baseJson).optString("media")
                        val desenhouAqui = localNota.driveMidiaFileId != midiaBase
                        if (desenhouAqui && driveMidiaId == midiaBase) {
                            // Lá só mudou o título ou a ordem.
                            dao.salvarNota(localNota.copy(versao = maxOf(nv, localNota.versao) + 1L, sincronizadaVersao = nv, baseJson = baseRemota))
                            continue
                        }
                        val daqui = localNota.desenhoCaminhoPng?.let(::File)?.takeIf { it.isFile }
                        if (desenhouAqui && daqui != null) {
                            val id = java.util.UUID.randomUUID().toString()
                            val copia = File(daqui.parentFile, "desenho_$id.png")
                            daqui.copyTo(copia, overwrite = true)
                            copiaDaqui = localNota.copy(
                                id = id, texto = "${localNota.texto} (2)", desenhoCaminhoPng = copia.absolutePath,
                                versao = 1L, sincronizadaVersao = 0L, driveMidiaFileId = "", baseJson = "",
                            )
                        }
                        notaMaisNova = true
                    }
                    // Desenho editado no outro aparelho: o arquivo tem o mesmo nome, mas é outro.
                    val trocarArquivo = localNota != null && notaMaisNova && driveMidiaId.isNotEmpty() && driveMidiaId != localNota.driveMidiaFileId
                    val drawingObj = jsonObj(nObj, "drawing", "desenho")
                    val mediaObj = jsonObj(nObj, "media", "midia")

                    var faltouBaixar = false
                    var desenhoPngLocal: String? = localNota?.desenhoCaminhoPng
                    var midiaLocal: String? = localNota?.midiaCaminho
                    if (driveMidiaId.isNotEmpty()) {
                        if (tipo == "desenho") {
                            val dirD = File(dirObra, "desenhos").apply { mkdirs() }
                            val nomePng = drawingObj?.optString("png")?.ifBlank { "desenho_$nid.png" } ?: "desenho_$nid.png"
                            val dst = File(dirD, nomePng)
                            if (!dst.isFile || trocarArquivo) {
                                runCatching { baixarArquivoBytes(token, driveMidiaId) }.getOrNull()?.let { bytes ->
                                    FileOutputStream(dst).use { it.write(bytes); it.fd.sync() }
                                } ?: run { faltouBaixar = true }
                            }
                            if (dst.isFile) desenhoPngLocal = dst.absolutePath
                        } else if (tipo == "audio" || tipo == "video") {
                            val dirN = File(dirObra, "notas").apply { mkdirs() }
                            val extPadrao = if (tipo == "video") "mp4" else "m4a"
                            val nomeM = mediaObj?.let { jsonStr(it, "file", "arquivo") }?.ifBlank { "nota_$nid.$extPadrao" }
                                ?: "nota_$nid.$extPadrao"
                            val dst = File(dirN, nomeM)
                            if (!dst.isFile || trocarArquivo) {
                                runCatching { baixarArquivoBytes(token, driveMidiaId) }.getOrNull()?.let { bytes ->
                                    FileOutputStream(dst).use { it.write(bytes); it.fd.sync() }
                                } ?: run { faltouBaixar = true }
                            }
                            if (dst.isFile) midiaLocal = dst.absolutePath
                        }
                    }

                    if (trocarArquivo && faltouBaixar) {
                        copiaDaqui?.desenhoCaminhoPng?.let { File(it).delete() }
                        continue // sem o arquivo novo, tenta na próxima
                    }
                    copiaDaqui?.let { dao.salvarNota(it) }
                    if (conflito && localNota != null && tipo in TIPOS_DE_TEXTO) {
                        val junto = JuncaoDrive.juntarNota(localNota, textoRemoto, notaMaisNova)
                        if (junto != textoRemoto) {
                            dao.salvarNota(
                                localNota.copy(
                                    texto = junto, atualizadoEm = RegrasLocal.agoraIsoUtc(),
                                    versao = maxOf(nv, localNota.versao) + 1L, sincronizadaVersao = nv, baseJson = baseRemota,
                                ),
                            )
                            continue
                        }
                        notaMaisNova = true
                    }
                    if (!notaMaisNova && localNota != null && localNota.baseJson.isBlank() && localNota.versao == nv && localNota.sincronizadaVersao == nv) {
                        dao.marcarNotaSincronizada(nid, nv, baseRemota)
                    }
                    if (notaMaisNova) {
                        dao.salvarNota(
                            NotaEntity(
                                id = nid,
                                obraId = obraId,
                                tipo = tipo,
                                origem = enumParaLocalOrigemNota(jsonStr(nObj, "origin", "origem")),
                                texto = textoRemoto,
                                desenhoCaminhoPng = desenhoPngLocal,
                                desenhoQuadriculado = drawingObj?.let { jsonBool(it, "grid", "quadriculado", false) } ?: false,
                                historicoJson = localNota?.historicoJson ?: "[]",
                                criadaEm = jsonStr(nObj, "createdAt", "criadaEm").ifBlank { criadoEm },
                                atualizadoEm = jsonStr(nObj, "updatedAt", "atualizadoEm").ifBlank { atualizadoEm },
                                versao = nv,
                                excluidoEm = null,
                                midiaCaminho = midiaLocal,
                                driveMidiaFileId = driveMidiaId.ifEmpty { localNota?.driveMidiaFileId.orEmpty() },
                                sincronizadaVersao = nv,
                                ordem = nObj.optInt("order", localNota?.ordem ?: 0),
                                baseJson = baseRemota,
                            ),
                        )
                    }
                }
            }

            // Equipamentos remotos
            val eqArr = jsonArr(root, "appliances", "equipamentos")
            if (eqArr != null) {
                for (i in 0 until eqArr.length()) {
                    val eObj = eqArr.optJSONObject(i) ?: continue
                    val eid = eObj.optString("id").trim()
                    if (eid.isEmpty()) continue
                    val ev = jsonLong(eObj, "version", "versao", 1L).coerceAtLeast(1L)
                    val localEq = dao.buscarEquipamento(eid)
                    val excluidoLa = jsonStr(eObj, "deletedAt", "excluidoEm")
                    if (excluidoLa.isNotBlank()) {
                        // Excluído no outro aparelho depois da última mudança daqui: vale a exclusão. As fotos ficam na galeria.
                        if (localEq != null && localEq.excluidoEm == null) {
                            val v = maxOf(ev, localEq.versao)
                            dao.salvarEquipamento(localEq.copy(excluidoEm = excluidoLa, atualizadoEm = excluidoLa, versao = v, sincronizadaVersao = v))
                            dao.listarFotosDaObra(obraId).filter { it.equipamentoId == eid }.forEach { dao.salvarFoto(it.copy(equipamentoId = null)) }
                        }
                        continue
                    }
                    // Equipamento excluído aqui não volta.
                    if (localEq?.excluidoEm != null) continue
                    val remotoVence = localEq == null || deveAtualizarLocal(localEq.versao, localEq.atualizadoEm, ev, jsonStr(eObj, "updatedAt", "atualizadoEm"))
                    val conflito = localEq != null && JuncaoDrive.mudaramOsDois(localEq.versao, localEq.sincronizadaVersao, ev, localEq.baseJson)
                    val semBase = localEq != null && localEq.baseJson.isBlank() && localEq.versao == ev && localEq.sincronizadaVersao == ev
                    if (remotoVence || conflito || semBase) {
                        val catId = jsonStr(eObj, "category", "categoria").ifBlank { eObj.optString("categoriaId") }
                        val medida = jsonStr(eObj, "cutoutSize", "medidaCorte").ifBlank { eObj.optString("medidaCorteCm") }
                        val doDrive =
                            EquipamentoEntity(
                                id = eid,
                                obraId = obraId,
                                apartamentoId = null,
                                categoriaId = catId,
                                rotulo = jsonStr(eObj, "label", "rotulo"),
                                marca = jsonStr(eObj, "brand", "marca"),
                                modelo = jsonStr(eObj, "model", "modelo"),
                                referencia = jsonStr(eObj, "reference", "referencia"),
                                origem = enumParaLocalOrigemEquip(jsonStr(eObj, "origin", "origem")),
                                medidaCorteCm = medida,
                                observacao = jsonStr(eObj, "notes", "observacao"),
                                criadoEm = jsonStr(eObj, "createdAt", "criadoEm").ifBlank { criadoEm },
                                atualizadoEm = jsonStr(eObj, "updatedAt", "atualizadoEm").ifBlank { atualizadoEm },
                                versao = ev,
                                excluidoEm = null,
                                instalacao = jsonStr(eObj, "installation", "instalacao"),
                                sincronizadaVersao = ev,
                                notaId = jsonStr(eObj, "noteId", "notaId").takeIf { it.isNotBlank() },
                                substituiId = eObj.optString("replacesApplianceId").takeIf { it.isNotBlank() && !eObj.isNull("replacesApplianceId") }
                                    ?: localEq?.substituiId,
                            ).let { it.copy(baseJson = JuncaoDrive.baseDoEquipamento(it)) }
                        if (conflito && localEq != null) {
                            val junto = if (remotoVence) JuncaoDrive.juntarEquipamento(localEq.baseJson, doDrive, localEq) else JuncaoDrive.juntarEquipamento(localEq.baseJson, localEq, doDrive)
                            val igual = JuncaoDrive.baseDoEquipamento(junto) == doDrive.baseJson
                            dao.salvarEquipamento(
                                if (igual) doDrive else junto.copy(
                                    versao = maxOf(ev, localEq.versao) + 1L, sincronizadaVersao = ev,
                                    atualizadoEm = RegrasLocal.agoraIsoUtc(), baseJson = doDrive.baseJson,
                                ),
                            )
                        } else if (remotoVence) {
                            dao.salvarEquipamento(doDrive)
                        } else {
                            dao.marcarEquipamentoSincronizado(eid, ev, doDrive.baseJson)
                        }
                    }
                }
            }

            // Documentos / Anexos PDF remotos
            val docsArr = jsonArr(root, "attachments", "anexos") ?: root.optJSONArray("documentos")
            if (docsArr != null) {
                val locaisDocs = db.documentoDao().listarDaObra(obraId).associateBy { it.id }
                for (i in 0 until docsArr.length()) {
                    val dObj = docsArr.optJSONObject(i) ?: continue
                    if (jsonStr(dObj, "deletedAt", "excluidoEm").isNotBlank()) continue
                    val did = dObj.optString("id").trim()
                    val fileId = dObj.optString("fileId").trim()
                    if (did.isEmpty() || fileId.isEmpty()) continue
                    val docExist = locaisDocs[did]
                    if (docExist == null || !File(docExist.caminhoLocal).isFile) {
                        val dirDocs = File(dirObra, "documentos").apply { mkdirs() }
                        val nomeDoc = jsonStr(dObj, "file", "arquivo").ifBlank { "doc_$did.pdf" }
                        val dst = File(dirDocs, nomeDoc)
                        val bytes = runCatching { baixarArquivoBytes(token, fileId) }.getOrNull() ?: continue
                        FileOutputStream(dst).use { it.write(bytes); it.fd.sync() }
                        db.documentoDao().salvar(
                            DocumentoEntity(
                                id = did,
                                obraId = obraId,
                                caminhoLocal = dst.absolutePath,
                                sha256 = dObj.optString("sha256"),
                                bytes = bytes.size.toLong(),
                                criadoEm = jsonStr(dObj, "createdAt", "criadoEm").ifBlank { criadoEm },
                                excluidoEm = null,
                                driveFileId = fileId,
                                tipo = if (dObj.isNull("kind")) "" else dObj.optString("kind").trim(),
                                equipamentoId = dObj.optString("applianceId").trim().takeIf { it.isNotEmpty() && !dObj.isNull("applianceId") },
                                nomeOriginal = jsonStr(dObj, "originalName", "nomeOriginal"),
                            ),
                        )
                    } else {
                        // Já existe: só completa o que falta aqui (um vínculo feito no outro aparelho).
                        // Nunca apaga o que já está preenchido: um documento não muda de dono.
                        val tipoR = if (dObj.isNull("kind")) "" else dObj.optString("kind").trim()
                        val eqR = dObj.optString("applianceId").trim().takeIf { it.isNotEmpty() && !dObj.isNull("applianceId") }
                        val novoTipo = docExist.tipo.ifEmpty { tipoR }
                        val novoEq = docExist.equipamentoId ?: eqR
                        if (novoTipo != docExist.tipo || novoEq != docExist.equipamentoId) {
                            db.documentoDao().salvar(docExist.copy(tipo = novoTipo, equipamentoId = novoEq))
                        }
                    }
                }
            }
        }
    }

    /** Há aqui algo que o job.json do Drive não tem? Acontece quando dois aparelhos enviam ao mesmo tempo. */
    private suspend fun faltaNoDrive(root: JSONObject, db: AppDatabase, obraId: String): Boolean {
        fun ids(en: String, pt: String): Set<String> =
            jsonArr(root, en, pt)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("id") }.toSet() }.orEmpty()
        val dao = db.obraDao()
        val fotos = ids("photos", "fotos")
        val notas = ids("notes", "notas")
        val equips = ids("appliances", "equipamentos")
        val videos = ids("accessVideos", "videosAcesso")
        val docs = ids("attachments", "anexos")
        return dao.listarFotosComExcluidas(obraId).any { it.id !in fotos } || dao.listarNotasComExcluidas(obraId).any { it.id !in notas } ||
            dao.listarEquipamentosComExcluidos(obraId).any { it.id !in equips } || dao.listarVideosDaObra(obraId).any { it.id !in videos } ||
            db.documentoDao().listarDaObra(obraId).any { it.id !in docs }
    }

    private suspend fun sincronizarObra(
        token: String,
        raizId: String,
        db: AppDatabase,
        obraInicial: ObraEntity,
    ) {
        val dao = db.obraDao()
        val fotosPre = dao.listarFotosDaObra(obraInicial.id)
        val videosPre = dao.listarVideosDaObra(obraInicial.id)
        val notasPre = dao.listarNotasDaObra(obraInicial.id)
        val equipPre = dao.listarEquipamentosDaObra(obraInicial.id)
        val docsPre = db.documentoDao().listarDaObra(obraInicial.id)

        val precisaEnviar = precisaEnviarObra(
            driveObraJsonId = obraInicial.driveObraJsonId,
            sincronizadaVersao = obraInicial.sincronizadaVersao,
            versao = obraInicial.versao,
            temFotoPendente = fotosPre.any { it.estadoEnvio != "CONFIRMADO" && it.estadoEnvio != "LOCAL_LIMPO" },
            temVideoPendente = videosPre.any { it.estadoEnvio != "CONFIRMADO" && it.estadoEnvio != "LOCAL_LIMPO" },
            temNotaPendente = notasPre.any {
                it.sincronizadaVersao < it.versao ||
                    ((!it.desenhoCaminhoPng.isNullOrBlank() || !it.midiaCaminho.isNullOrBlank()) && it.driveMidiaFileId.isBlank())
            },
            temEquipPendente = equipPre.any { it.sincronizadaVersao < it.versao },
            temDocPendente = docsPre.any { it.driveFileId.isBlank() },
        )
        // Pasta partilhada por obras de mesmo nome (até à 0.20): reenvia, para cada uma ganhar a sua.
        val pastaPartilhada = obraInicial.drivePastaId.isNotBlank() &&
            dao.listarAtivas().any { it.id != obraInicial.id && it.drivePastaId == obraInicial.drivePastaId }
        if (!precisaEnviar && !pastaPartilhada) return
        val pastaPaiId = when (val predio = obraInicial.predioId?.let { dao.buscarPorId(it) }) {
            // Obra solta, ou prédio desconhecido aqui: vai para a raiz, para não ficar só neste aparelho.
            null -> raizId
            // Prédio ainda sem pasta (o envio dele falhou): fica para a próxima sincronia.
            else -> predio.drivePastaId.ifBlank { return }
        }
        val nomePastaObra = sanitizarNomeDrive(obraInicial.nome.ifBlank { obraInicial.id }).uppercase()
        val pastaObraId = garantirPastaComPropriedade(
            token = token,
            nome = nomePastaObra,
            paiId = pastaPaiId,
            idConhecido = obraInicial.drivePastaId.takeIf { it.isNotBlank() },
            propChave = "obraId",
            propValor = obraInicial.id,
            // Pasta com o mesmo nome pode ser de outra obra (ou a "NOTAS" do prédio): nunca se ocupa.
            reaproveitarPorNome = false,
        )
        // Pasta trocada: o job.json antigo é o da outra obra.
        val jsonIdAnterior = obraInicial.driveObraJsonId.takeIf { it.isNotBlank() && pastaObraId == obraInicial.drivePastaId }

        val subpastas = mutableMapOf<String, String>()
        fun pastaContexto(nome: String): String = subpastas.getOrPut(nome) {
            garantirPastaComPropriedade(
                token = token,
                nome = nome,
                paiId = pastaObraId,
                idConhecido = null,
                propChave = "subpastaObra",
                propValor = "${obraInicial.id}:${PastasObraDrive.chave(nome)}",
            )
        }

        // 1. Fotos (galeria, fachada, acesso, equipamento, desenho técnico)
        val fotos = dao.listarFotosDaObra(obraInicial.id)
        for (foto in fotos) {
            if (foto.estadoEnvio == "CONFIRMADO" || foto.estadoEnvio == "LOCAL_LIMPO") continue
            val arq = File(foto.caminhoLocal)
            if (!arq.isFile || arq.length() <= 0L) continue

            dao.marcarFotoEnviando(foto.id, RegrasLocal.agoraIsoUtc())
            val pastaDestino = when (foto.contexto) {
                "desenho_tecnico", "rascunho" -> pastaContexto(PastasObraDrive.RASCUNHO)
                "acesso_obra" -> pastaContexto(PastasObraDrive.ACESSO)
                "equipamento" -> pastaContexto(PastasObraDrive.EQUIPAMENTOS)
                "nota" -> pastaContexto(PastasObraDrive.NOTAS)
                else -> pastaContexto(PastasObraDrive.FOTOS)
            }
            val mime = when (foto.formato.lowercase()) {
                "jxl" -> "image/jxl"
                "png" -> "image/png"
                else -> "image/jpeg"
            }
            val md5Local = foto.md5.ifBlank { calcularHashHex(arq, "MD5") }
            val shaLocal = foto.sha256.ifBlank { calcularHashHex(arq, "SHA-256") }

            val fileId = enviarEConfirmarArquivo(
                token = token,
                pastaPaiId = pastaDestino,
                nomeArquivo = arq.name,
                mimeType = mime,
                arquivo = arq,
                obraId = obraInicial.id,
                itemId = foto.id,
                sha256 = shaLocal,
                md5Local = md5Local,
            )
            dao.marcarFotoEnviada(foto.id, foto.caminhoLocal, fileId, md5Local, shaLocal, RegrasLocal.agoraIsoUtc())
        }

        // 2. Vídeos de acesso à obra
        val videos = dao.listarVideosDaObra(obraInicial.id)
        for (video in videos) {
            if (video.estadoEnvio == "CONFIRMADO" || video.estadoEnvio == "LOCAL_LIMPO") continue
            val arq = File(video.caminhoLocal)
            if (!arq.isFile || arq.length() <= 0L) continue

            dao.marcarVideoEnviando(video.id, RegrasLocal.agoraIsoUtc())
            val pastaAcesso = pastaContexto(PastasObraDrive.ACESSO)
            val md5Local = calcularHashHex(arq, "MD5")
            val shaLocal = video.sha256.ifBlank { calcularHashHex(arq, "SHA-256") }

            val fileId = enviarEConfirmarArquivo(
                token = token,
                pastaPaiId = pastaAcesso,
                nomeArquivo = arq.name,
                mimeType = "video/mp4",
                arquivo = arq,
                obraId = obraInicial.id,
                itemId = video.id,
                sha256 = shaLocal,
                md5Local = md5Local,
            )
            dao.marcarVideoEnviado(video.id, fileId, shaLocal, RegrasLocal.agoraIsoUtc())
        }

        // 3. Notas com desenho PNG ou mídia áudio/vídeo
        val notas = dao.listarNotasDaObra(obraInicial.id)
        for (nota in notas) {
            val caminhoMidia = nota.desenhoCaminhoPng?.takeIf { it.isNotBlank() }
                ?: nota.midiaCaminho?.takeIf { it.isNotBlank() }
                ?: continue
            if (nota.driveMidiaFileId.isNotBlank() && nota.sincronizadaVersao >= nota.versao) continue
            val arq = File(caminhoMidia)
            if (!arq.isFile || arq.length() <= 0L) continue

            val pastaNotas = pastaContexto(PastasObraDrive.NOTAS)
            val mime = when (arq.extension.lowercase()) {
                "png" -> "image/png"
                "mp4" -> "video/mp4"
                "m4a", "mp3", "aac", "ogg" -> "audio/mp4"
                else -> "application/octet-stream"
            }
            val md5Local = calcularHashHex(arq, "MD5")
            val shaLocal = calcularHashHex(arq, "SHA-256")
            val fileId = enviarEConfirmarArquivo(
                token = token,
                pastaPaiId = pastaNotas,
                nomeArquivo = arq.name,
                mimeType = mime,
                arquivo = arq,
                obraId = obraInicial.id,
                itemId = "${nota.id}_midia_v${nota.versao}",
                sha256 = shaLocal,
                md5Local = md5Local,
            )
            dao.marcarMidiaNotaEnviada(nota.id, nota.versao, fileId)
        }

        // 4. Documentos PDF digitalizados
        val docs = db.documentoDao().listarDaObra(obraInicial.id)
        for (doc in docs) {
            if (doc.driveFileId.isNotBlank()) continue
            val arq = File(doc.caminhoLocal)
            if (!arq.isFile || arq.length() <= 0L) continue

            val pastaDocumento = pastaContexto(PastasObraDrive.deDocumento(doc.tipo, doc.equipamentoId))
            val md5Local = calcularHashHex(arq, "MD5")
            val shaLocal = doc.sha256.ifBlank { calcularHashHex(arq, "SHA-256") }
            val fileId = enviarEConfirmarArquivo(
                token = token,
                pastaPaiId = pastaDocumento,
                nomeArquivo = arq.name,
                mimeType = "application/pdf",
                arquivo = arq,
                obraId = obraInicial.id,
                itemId = doc.id,
                sha256 = shaLocal,
                md5Local = md5Local,
            )
            db.documentoDao().marcarEnviado(doc.id, fileId)
        }

        // 5. Envia/atualiza job.json após mídias atualizadas
        val versaoAlvo = obraInicial.versao
        val fotosFinais = dao.listarFotosComExcluidas(obraInicial.id)
        val videosFinais = dao.listarVideosDaObra(obraInicial.id)
        val notasFinais = dao.listarNotasComExcluidas(obraInicial.id)
        val equipFinais = dao.listarEquipamentosComExcluidos(obraInicial.id)
        val docsFinais = db.documentoDao().listarDaObra(obraInicial.id)

        val obraJsonTexto = montarObraJson(obraInicial, pastaObraId, fotosFinais, videosFinais, notasFinais, equipFinais, docsFinais)
        val obraJsonId = enviarOuAtualizarJson(
            token = token,
            pastaPaiId = pastaObraId,
            nomeArquivo = "job.json",
            jsonTexto = obraJsonTexto,
            fileIdExistente = jsonIdAnterior,
            appProps = mapOf("obraId" to obraInicial.id, "tipo" to "job_json"),
        )

        val atualNoBanco = dao.buscarPorId(obraInicial.id)
        if (atualNoBanco != null) {
            dao.salvar(
                atualNoBanco.copy(
                    drivePastaId = pastaObraId,
                    driveObraJsonId = obraJsonId,
                    baseDriveJson = JuncaoDrive.detalhesParaEnviar(obraInicial).toString(),
                    sincronizadaVersao = if (atualNoBanco.versao == versaoAlvo) versaoAlvo else atualNoBanco.sincronizadaVersao,
                ),
            )
        }
        for (n in notasFinais) {
            if (n.sincronizadaVersao < n.versao) {
                dao.marcarNotaSincronizada(n.id, n.versao, JuncaoDrive.baseDaNota(n.texto, n.driveMidiaFileId))
            }
        }
        for (eq in equipFinais) {
            if (eq.sincronizadaVersao < eq.versao) {
                dao.marcarEquipamentoSincronizado(eq.id, eq.versao, JuncaoDrive.baseDoEquipamento(eq))
            }
        }
    }

    private suspend fun atualizarIndiceEConfig(
        token: String,
        raizId: String,
        db: AppDatabase,
        cfg: ConfigUsuario,
        prefs: PreferenciasStore,
    ) {
        val obras = db.obraDao().listarAtivas().filter { !it.soPlanilha }
        val arrObras = JSONArray()
        for (o in obras) {
            arrObras.put(
                JSONObject()
                    .put("id", o.id)
                    .put("name", o.nome)
                    .put("folderId", o.drivePastaId.ifBlank { JSONObject.NULL })
                    .put("status", enumParaJsonEstado(o.estado))
                    .put("type", enumParaJsonTipo(o.tipo))
                    .put("visitDate", o.dataVisita)
                    .put("createdAt", o.criadoEm)
                    .put("updatedAt", o.atualizadoEm)
                    .put("version", o.versao)
                    .apply { o.predioId?.let { put("buildingId", it) } },
            )
        }
        val indiceJson = JSONObject()
            .put("schema", 1)
            .put("jobs", arrObras)
            .put("updatedAt", RegrasLocal.agoraIsoUtc())
            .toString()
        enviarOuAtualizarJson(
            token = token,
            pastaPaiId = raizId,
            nomeArquivo = "index.json",
            jsonTexto = indiceJson,
            fileIdExistente = null,
            appProps = mapOf("tipo" to "general_index"),
        )

        val pastaConfigId = garantirPastaComPropriedade(
            token = token,
            nome = "_CONFIG",
            paiId = raizId,
            idConhecido = null,
            propChave = "tipo",
            propValor = "pasta_config",
        )
        // Preferências (tema, idioma, Personalizar...) num arquivo só delas, junto com o PC.
        runCatching { sincronizarPreferencias(token, pastaConfigId, prefs) }

        val configJson = JSONObject()
            .put("schema", 1)
            .put("theme", cfg.tema)
            .put("font", cfg.fonte)
            .put("language", cfg.idioma)
            .put("jpegXl", cfg.usarJpegXl)
            .put("mobileData", cfg.usarDadosMoveis)
            .put("rootName", cfg.pastaRaizDrive)
            .put("scheduleTechnician", cfg.tecnicoAgenda)
            .put("updatedAt", RegrasLocal.agoraIsoUtc())
            .toString()
        enviarOuAtualizarJson(
            token = token,
            pastaPaiId = pastaConfigId,
            nomeArquivo = "config.json",
            jsonTexto = configJson,
            fileIdExistente = null,
            appProps = mapOf("tipo" to "config_sync"),
        )
    }

    /** Baixa `_CONFIG/preferences.json`, aplica o que chegou mais novo e envia a junção. */
    private suspend fun sincronizarPreferencias(token: String, pastaConfigId: String, prefs: PreferenciasStore) {
        val arquivoId = buscarArquivoPorNome(token, pastaConfigId, SincPreferencias.ARQUIVO)
        val remoto = arquivoId?.let { SincPreferencias.lerArquivo(baixarArquivoBytes(token, it)) }
        // Lê de novo agora: a pessoa pode ter mudado algo enquanto as obras sincronizavam.
        val local = SincPreferencias.entradasLocais(prefs.configFlow.first(), prefs.datasPreferencias())
        val r = SincPreferencias.mesclar(local, remoto)
        if (r.aplicar.isNotEmpty()) prefs.aplicarRecebidas(r.aplicar)
        if (remoto == null || remoto.toString() != r.arquivo.toString()) {
            enviarOuAtualizarJson(
                token = token,
                pastaPaiId = pastaConfigId,
                nomeArquivo = SincPreferencias.ARQUIVO,
                jsonTexto = r.arquivo.toString(2),
                fileIdExistente = arquivoId,
                appProps = mapOf("tipo" to "preferences_sync"),
            )
        }
    }

    /** Monta `job.json` no esquema oficial unificado em inglês (`core/src/model.rs::Obra`). */
    internal fun montarObraJson(
        obra: ObraEntity,
        pastaObraId: String,
        fotos: List<FotoEntity>,
        videos: List<VideoAcessoEntity>,
        notas: List<NotaEntity>,
        equipamentos: List<EquipamentoEntity>,
        docs: List<DocumentoEntity>,
    ): String {
        val dadosObj = JuncaoDrive.detalhesParaEnviar(obra)

        val locObj = JSONObject()
        if (!obra.localizacaoLink.isNullOrBlank() && obra.localizacaoLat != null && obra.localizacaoLon != null) {
            locObj.put(
                "captured",
                JSONObject()
                    .put("lat", obra.localizacaoLat)
                    .put("lon", obra.localizacaoLon)
                    .put("accuracyMeters", 0.0)
                    .put("readings", 1)
                    .put("manuallyAdjusted", false)
                    .put("capturedAt", obra.atualizadoEm)
                    .put("updatedAt", obra.atualizadoEm)
                    .put("address", "")
                    .put("postalCode", "")
                    .put("link", obra.localizacaoLink),
            )
        }

        val itensObj = runCatching { normalizarItensParaIngles(JSONObject(obra.itensJson)) }.getOrElse { JSONObject() }
        val confObj = runCatching { normalizarConferenciaParaIngles(JSONObject(obra.conferenciaJson)) }.getOrElse { JSONObject() }

        val obj = JSONObject()
            .put("schema", 1)
            .put("id", obra.id)
            .put("type", enumParaJsonTipo(obra.tipo))
            .put("status", enumParaJsonEstado(obra.estado))
            .put("origin", obra.origem.ifBlank { if (obra.estado == "preparada") "pc" else "android" })
            .put("createdAt", obra.criadoEm)
            .put("updatedAt", obra.atualizadoEm)
            .put("updatedBy", "android")
            .put("version", obra.versao)
            .put("details", dadosObj)
            .put("location", locObj)
            .put("items", itensObj)
            .put("review", confObj)
            .put(
                "completion",
                JSONObject().put("completedAt", obra.concluidaEm ?: JSONObject.NULL)
                    .put("editedAfterCompletionAt", obra.editadaAposConclusaoEm ?: JSONObject.NULL),
            )
            .put("cycleAt", obra.cicloEm ?: obra.criadoEm)
            .apply { obra.arquivadaEm?.let { put("archivedAt", it) } }
            .apply { RegrasPredio.quandoMedida(obra, fotos.filter { it.excluidoEm == null }, videos, notas.filter { it.excluidoEm == null })?.let { put("measuredAt", it) } }
            .apply { if (obra.linkPastaPlanilha.isNotBlank()) put("sheetFolderLink", obra.linkPastaPlanilha) }
            .put("driveFolderId", pastaObraId)
            .apply {
                obra.predioId?.let {
                    put("buildingId", it)
                    put("hiddenAppliances", JSONArray(RegrasPredio.ocultos(obra)))
                }
            }

        val arrFotos = JSONArray()
        for (f in fotos) {
            arrFotos.put(
                JSONObject()
                    .put("id", f.id)
                    .put("context", enumParaJsonContextoFoto(f.contexto))
                    .put("file", File(f.caminhoLocal).name)
                    .put("fileId", f.driveFileId.ifBlank { JSONObject.NULL })
                    .put("sha256", f.sha256)
                    .put("md5", f.md5)
                    .put("bytes", f.bytes)
                    .put("format", f.formato)
                    .put("capturedAt", f.capturadaEm)
                    .put("updatedAt", f.atualizadoEm)
                    .put("device", "android")
                    .put("uploadStatus", f.estadoEnvio.lowercase())
                    .apply { f.excluidoEm?.let { put("deletedAt", it) } },
            )
        }
        obj.put("photos", arrFotos)

        val arrVideos = JSONArray()
        for (v in videos) {
            arrVideos.put(
                JSONObject()
                    .put("id", v.id)
                    .put("file", File(v.caminhoLocal).name)
                    .put("fileId", v.driveFileId.ifBlank { JSONObject.NULL })
                    .put("sha256", v.sha256)
                    .put("md5", "")
                    .put("bytes", v.bytes)
                    .put("durationMs", 0)
                    .put("compressed", v.comprimido)
                    .put("audioMuted", v.audioMutado)
                    .put("createdAt", v.criadoEm)
                    .put("updatedAt", v.atualizadoEm)
                    .put("device", "android")
                    .put("uploadStatus", v.estadoEnvio.lowercase()),
            )
        }
        obj.put("accessVideos", arrVideos)

        val arrNotas = JSONArray()
        val arrAcessoIds = JSONArray()
        for (n in notas) {
            if (n.excluidoEm == null && (n.origem == "acesso_obra" || n.origem == "access")) arrAcessoIds.put(n.id)
            val nObj = JSONObject()
                .put("id", n.id)
                .put("type", enumParaJsonTipoNota(n.tipo))
                .put("origin", enumParaJsonOrigemNota(n.origem))
                .put("text", n.texto)
                .put("driveMediaFileId", n.driveMidiaFileId.ifBlank { JSONObject.NULL })
                .put("createdAt", n.criadaEm)
                .put("updatedAt", n.atualizadoEm)
                .put("updatedBy", "android")
                .put("version", n.versao)
                .put("order", n.ordem)
                .apply { n.excluidoEm?.let { put("deletedAt", it) } }
            if ((n.tipo == "desenho" || n.tipo == "drawing") && !n.desenhoCaminhoPng.isNullOrBlank()) {
                nObj.put(
                    "drawing",
                    JSONObject()
                        .put("png", File(n.desenhoCaminhoPng).name)
                        .put("strokes", "[]")
                        .put("grid", n.desenhoQuadriculado),
                )
            }
            if ((n.tipo == "audio" || n.tipo == "video") && !n.midiaCaminho.isNullOrBlank()) {
                val arqM = File(n.midiaCaminho)
                nObj.put(
                    "media",
                    JSONObject()
                        .put("file", arqM.name)
                        .put("sha256", "")
                        .put("bytes", if (arqM.isFile) arqM.length() else 0L)
                        .put("durationMs", 0L),
                )
            }
            arrNotas.put(nObj)
        }
        obj.put("notes", arrNotas)
        obj.put("accessNoteIds", arrAcessoIds)

        val arrEq = JSONArray()
        for (e in equipamentos) {
            arrEq.put(
                JSONObject()
                    .put("id", e.id)
                    .put("category", e.categoriaId)
                    .put("label", e.rotulo)
                    .put("brand", e.marca)
                    .put("model", e.modelo)
                    .put("reference", e.referencia)
                    .put("installation", e.instalacao)
                    .put("origin", enumParaJsonOrigemEquip(e.origem))
                    .put("cutoutSize", e.medidaCorteCm)
                    .put("notes", e.observacao)
                    .put("noteId", e.notaId ?: JSONObject.NULL)
                    .put("photos", JSONArray(fotos.filter { it.equipamentoId == e.id && it.excluidoEm == null }.map { it.id }))
                    .put("createdAt", e.criadoEm)
                    .put("updatedAt", e.atualizadoEm)
                    .put("updatedBy", "android")
                    .put("version", e.versao)
                    .apply { e.substituiId?.let { put("replacesApplianceId", it) } }
                    .apply { e.excluidoEm?.let { put("deletedAt", it) } },
            )
        }
        obj.put("appliances", arrEq)

        val arrAnexos = JSONArray()
        for (d in docs) {
            val nomeD = File(d.caminhoLocal).name
            arrAnexos.put(
                JSONObject()
                    .put("id", d.id)
                    .put("file", nomeD)
                    .put("originalName", d.nomeOriginal.ifBlank { nomeD })
                    .put("fileId", d.driveFileId.ifBlank { JSONObject.NULL })
                    .put("sha256", d.sha256)
                    .put("bytes", d.bytes)
                    .put("createdAt", d.criadoEm)
                    .put("updatedAt", d.criadoEm)
                    .put("kind", d.tipo.ifBlank { JSONObject.NULL })
                    .put("applianceId", d.equipamentoId ?: JSONObject.NULL),
            )
        }
        obj.put("attachments", arrAnexos)
        return obj.toString()
    }

    private fun jsonStr(o: JSONObject, en: String, pt: String): String = when {
        o.has(en) && !o.isNull(en) -> o.optString(en)
        o.has(pt) && !o.isNull(pt) -> o.optString(pt)
        else -> ""
    }

    private fun jsonObj(o: JSONObject, en: String, pt: String): JSONObject? =
        o.optJSONObject(en) ?: o.optJSONObject(pt)

    private fun jsonArr(o: JSONObject, en: String, pt: String): JSONArray? =
        o.optJSONArray(en) ?: o.optJSONArray(pt)

    private fun jsonBool(o: JSONObject, en: String, pt: String, padrao: Boolean): Boolean = when {
        o.has(en) && !o.isNull(en) -> o.optBoolean(en, padrao)
        o.has(pt) && !o.isNull(pt) -> o.optBoolean(pt, padrao)
        else -> padrao
    }

    private fun jsonLong(o: JSONObject, en: String, pt: String, padrao: Long): Long = when {
        o.has(en) && !o.isNull(en) -> o.optLong(en, padrao)
        o.has(pt) && !o.isNull(pt) -> o.optLong(pt, padrao)
        else -> padrao
    }

    private fun jsonDoubleOrNull(o: JSONObject, en: String, pt: String): Double? = when {
        o.has(en) && !o.isNull(en) -> o.optDouble(en)
        o.has(pt) && !o.isNull(pt) -> o.optDouble(pt)
        else -> null
    }

    private fun enumParaJsonTipo(v: String) = if (v == "predio" || v == "building") "building" else "job"
    private fun enumParaLocalTipo(v: String) = if (v == "building" || v == "predio") "predio" else "obra"

    private fun enumParaJsonEstado(v: String) = when (v) {
        "preparada", "prepared" -> "prepared"
        "concluida", "completed" -> "completed"
        else -> "in_progress"
    }

    private fun enumParaLocalEstado(v: String) = when (v) {
        "prepared", "preparada" -> "preparada"
        "completed", "concluida" -> "concluida"
        else -> "em_obra"
    }

    private fun enumParaJsonContextoFoto(v: String) = when (v) {
        "desenho_tecnico", "technical_drawing" -> "technical_drawing"
        "fachada", "facade" -> "facade"
        "rascunho", "draft" -> "draft"
        "equipamento", "appliance" -> "appliance"
        "acesso_obra", "access" -> "access"
        "nota", "note" -> "note"
        else -> "job"
    }

    private fun enumParaLocalContextoFoto(v: String) = when (v) {
        "technical_drawing", "desenho_tecnico" -> "desenho_tecnico"
        "facade", "fachada" -> "fachada"
        "draft", "rascunho" -> "rascunho"
        "appliance", "equipamento" -> "equipamento"
        "access", "acesso_obra" -> "acesso_obra"
        "note", "nota" -> "nota"
        else -> "obra"
    }

    private fun enumParaJsonTipoNota(v: String) = when (v) {
        "solicitar_cliente", "request_client" -> "request_client"
        "alerta", "alert" -> "alert"
        "desenho", "drawing" -> "drawing"
        "audio" -> "audio"
        "video" -> "video"
        else -> "note"
    }

    private fun enumParaLocalTipoNota(v: String) = when (v) {
        "request_client", "solicitar_cliente" -> "solicitar_cliente"
        "alert", "alerta" -> "alerta"
        "drawing", "desenho" -> "desenho"
        "audio" -> "audio"
        "video" -> "video"
        else -> "nota"
    }

    private fun enumParaJsonOrigemNota(v: String) =
        if (v == "acesso_obra" || v == "access") "access" else "job"

    private fun enumParaLocalOrigemNota(v: String) =
        if (v == "access" || v == "acesso_obra") "acesso_obra" else "obra"

    private fun enumParaJsonOrigemEquip(v: String) =
        if (v == "fornecido" || v == "company") "company" else "client"

    private fun enumParaLocalOrigemEquip(v: String) =
        if (v == "company" || v == "fornecido") "fornecido" else "cliente"

    private fun enumParaLocalModoPredio(v: String) =
        if (v == "building" || v == "predio") "predio" else "apartamento"

    private fun enumParaJsonEstadoConf(v: String) = when (v) {
        "sim", "yes" -> "yes"
        "falta", "missing" -> "missing"
        "na" -> "na"
        else -> ""
    }

    private fun enumParaLocalEstadoConf(v: String) = when (v) {
        "yes", "sim" -> "sim"
        "missing", "falta" -> "falta"
        "na" -> "na"
        else -> ""
    }

    private fun normalizarItensParaIngles(src: JSONObject): JSONObject {
        fun normMapa(m: JSONObject): JSONObject {
            val out = JSONObject()
            for (k in m.keys()) {
                val r = m.optJSONObject(k) ?: continue
                val hasVal = when {
                    r.has("has") -> if (r.isNull("has")) JSONObject.NULL else r.optBoolean("has")
                    r.has("tem") -> if (r.isNull("tem")) JSONObject.NULL else r.optBoolean("tem")
                    else -> JSONObject.NULL
                }
                val sideRaw = if (r.has("side") && !r.isNull("side")) r.optString("side") else r.optString("lado")
                val sideVal: Any = when (sideRaw) {
                    "left", "esquerda" -> "left"
                    "right", "direita" -> "right"
                    else -> JSONObject.NULL
                }
                val levelRaw = if (r.has("level") && !r.isNull("level")) r.optString("level") else r.optString("nivel")
                val levelVal: Any = when (levelRaw) {
                    "easy", "facil" -> "easy"
                    "medium", "medio" -> "medium"
                    "hard", "dificil" -> "hard"
                    else -> JSONObject.NULL
                }
                val notesVal = if (r.has("notes") && !r.isNull("notes")) r.optString("notes") else r.optString("obs")
                out.put(
                    k,
                    JSONObject()
                        .put("has", hasVal)
                        .put("side", sideVal)
                        .put("level", levelVal)
                        .put("notes", notesVal),
                )
            }
            return out
        }
        val ans = src.optJSONObject("answers") ?: src.optJSONObject("respostas") ?: JSONObject()
        val hist = src.optJSONArray("history") ?: src.optJSONArray("historico") ?: JSONArray()
        val histOut = JSONArray()
        for (i in 0 until hist.length()) {
            hist.optJSONObject(i)?.let { histOut.put(normMapa(it)) }
        }
        return JSONObject().put("answers", normMapa(ans)).put("history", histOut)
            .apply { src.optJSONObject(JuncaoDrive.HORAS)?.let { put(JuncaoDrive.HORAS, it) } }
    }

    private fun normalizarConferenciaParaIngles(src: JSONObject): JSONObject {
        val out = JSONObject()
        listOf(
            "ruler" to "regua",
            "centers" to "centros",
            "backsplashFiller" to "rtForra",
            "appliances" to "equipamentos",
            "access" to "acesso",
            "request" to "solicitar",
        ).forEach { (en, pt) ->
            val v = enumParaJsonEstadoConf(jsonStr(src, en, pt))
            if (v.isNotEmpty()) out.put(en, v)
        }
        val itensSrc = src.optJSONObject("items") ?: src.optJSONObject("itens")
        if (itensSrc != null) {
            val itensOut = JSONObject()
            for (k in itensSrc.keys()) {
                val ev = enumParaJsonEstadoConf(itensSrc.optString(k))
                if (ev.isNotEmpty()) itensOut.put(k, ev)
            }
            out.put("items", itensOut)
        }
        val ass = jsonStr(src, "clientSignature", "assinaturaCliente")
        if (ass.isNotEmpty()) out.put("clientSignature", ass)
        val assEm = jsonStr(src, "signedAt", "assinaturaEm")
        if (assEm.isNotEmpty()) out.put("signedAt", assEm)
        val upd = jsonStr(src, "updatedAt", "atualizadoEm")
        if (upd.isNotEmpty()) out.put("updatedAt", upd)
        return out
    }

    private fun garantirPastaRaizExistente(token: String, nome: String, idSalvo: String?): String {
        if (!idSalvo.isNullOrBlank()) {
            val meta = consultarArquivoPorId(token, idSalvo, "id,name,trashed")
            if (meta != null && !meta.optBoolean("trashed", false)) {
                return idSalvo
            }
        }
        val escapado = nome.replace("'", "\\'")
        val q = URLEncoder.encode(
            "name='$escapado' and mimeType='application/vnd.google-apps.folder' and 'root' in parents and trashed=false",
            "UTF-8",
        )
        val busca = requisicaoJson(
            "https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id,name)",
            "GET",
            token,
            null,
        )
        val existente = busca.optJSONArray("files")?.optJSONObject(0)?.optString("id").orEmpty()
        if (existente.isNotEmpty()) return existente

        val corpo = JSONObject()
            .put("name", nome)
            .put("mimeType", "application/vnd.google-apps.folder")
            .toString()
        val criada = requisicaoJson("https://www.googleapis.com/drive/v3/files?fields=id", "POST", token, corpo)
        return criada.optString("id").ifBlank { error("Falha ao criar pasta raiz no Drive.") }
    }

    private fun garantirPastaComPropriedade(
        token: String,
        nome: String,
        paiId: String,
        idConhecido: String?,
        propChave: String,
        propValor: String,
        reaproveitarPorNome: Boolean = true,
    ): String {
        if (!idConhecido.isNullOrBlank()) {
            val meta = consultarArquivoPorId(token, idConhecido, "id,name,trashed,appProperties")
            // Até à 0.20 duas obras com o mesmo nome podiam partilhar a pasta: fica com ela só a dona.
            val dona = meta?.optJSONObject("appProperties")?.optString(propChave).orEmpty()
            if (meta != null && (dona.isBlank() || dona == propValor) && !meta.optBoolean("trashed", false)) {
                if (meta.optString("name") != nome) {
                    runCatching {
                        requisicaoJson(
                            "https://www.googleapis.com/drive/v3/files/$idConhecido?fields=id",
                            "PATCH",
                            token,
                            JSONObject().put("name", nome).toString(),
                        )
                    }
                }
                return idConhecido
            }
        }

        val escapadoProp = propValor.replace("'", "\\'")
        val qProp = URLEncoder.encode(
            "'$paiId' in parents and mimeType='application/vnd.google-apps.folder' and trashed=false and appProperties has { key='$propChave' and value='$escapadoProp' }",
            "UTF-8",
        )
        val porProp = requisicaoJson(
            "https://www.googleapis.com/drive/v3/files?q=$qProp&fields=files(id,name)",
            "GET",
            token,
            null,
        ).optJSONArray("files")?.optJSONObject(0)
        if (porProp != null) {
            val id = porProp.optString("id")
            if (id.isNotBlank()) {
                if (porProp.optString("name") != nome) {
                    runCatching {
                        requisicaoJson(
                            "https://www.googleapis.com/drive/v3/files/$id?fields=id",
                            "PATCH",
                            token,
                            JSONObject().put("name", nome).toString(),
                        )
                    }
                }
                return id
            }
        }

        val escapadoNome = nome.replace("'", "\\'")
        val qNome = URLEncoder.encode(
            "'$paiId' in parents and name='$escapadoNome' and mimeType='application/vnd.google-apps.folder' and trashed=false",
            "UTF-8",
        )
        val porNome = if (!reaproveitarPorNome) "" else requisicaoJson(
            "https://www.googleapis.com/drive/v3/files?q=$qNome&fields=files(id,appProperties)",
            "GET",
            token,
            null,
        ).optJSONArray("files")?.optJSONObject(0)
            // Só se aproveita pasta que não seja de ninguém (um apartamento pode chamar-se "NOTAS").
            ?.takeIf { f -> f.optJSONObject("appProperties").let { it == null || !(it.has("obraId") || it.has("subpastaObra")) } }
            ?.optString("id").orEmpty()
        if (porNome.isNotBlank()) return porNome

        val corpo = JSONObject()
            .put("name", nome)
            .put("mimeType", "application/vnd.google-apps.folder")
            .put("parents", JSONArray().put(paiId))
            .put("appProperties", JSONObject().put(propChave, propValor))
            .toString()
        val criada = requisicaoJson("https://www.googleapis.com/drive/v3/files?fields=id", "POST", token, corpo)
        return criada.optString("id").ifBlank { error("Falha ao criar pasta $nome no Drive.") }
    }

    private fun buscarArquivoPorItemId(token: String, pastaPaiId: String, itemId: String): JSONObject? {
        val esc = itemId.replace("'", "\\'")
        val q = URLEncoder.encode(
            "'$pastaPaiId' in parents and trashed=false and appProperties has { key='itemId' and value='$esc' }",
            "UTF-8",
        )
        val res = requisicaoJson(
            "https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id,md5Checksum,size)",
            "GET",
            token,
            null,
        )
        return res.optJSONArray("files")?.optJSONObject(0)
    }

    private suspend fun processarExclusoesPendentes(token: String, db: AppDatabase) {
        val pendentes = db.exclusaoDriveDao().listarTodas()
        for (item in pendentes) {
            var tudoOk = true
            // A pasta pode ser de outra obra com o mesmo nome (até à 0.20 partilhavam-na): essa não se apaga.
            val dona = if (item.driveFileId.isNullOrBlank() || item.obraId.isNullOrBlank()) {
                null
            } else {
                val meta = runCatching { consultarArquivoPorId(token, item.driveFileId, "id,appProperties") }
                if (meta.isFailure) continue
                meta.getOrNull()?.optJSONObject("appProperties")?.optString("obraId")?.ifBlank { null }
            }
            item.driveFileId?.takeIf { it.isNotBlank() && (dona == null || dona == item.obraId) }?.let { fid ->
                if (runCatching { excluirArquivoDrive(token, fid) }.isFailure) {
                    tudoOk = false
                }
            }
            item.obraId?.takeIf { it.isNotBlank() }?.let { oid ->
                val encontrado = runCatching { buscarPastaPorObraId(token, oid) }
                    .onFailure { tudoOk = false }
                    .getOrNull()
                if (!encontrado.isNullOrBlank() && encontrado != item.driveFileId) {
                    if (runCatching { excluirArquivoDrive(token, encontrado) }.isFailure) {
                        tudoOk = false
                    }
                }
            }
            if (tudoOk) {
                db.exclusaoDriveDao().removerPorId(item.id)
            }
        }
    }

    /** Procura em tudo o que a app criou (o id é único): a pasta pode estar dentro da de um prédio. */
    private fun buscarPastaPorObraId(token: String, obraId: String): String? {
        val esc = obraId.replace("'", "\\'")
        val q = URLEncoder.encode(
            "mimeType='application/vnd.google-apps.folder' and trashed=false and appProperties has { key='obraId' and value='$esc' }",
            "UTF-8",
        )
        val res = requisicaoJson(
            "https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id)",
            "GET",
            token,
            null,
        )
        return res.optJSONArray("files")?.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
    }

    private fun excluirArquivoDrive(token: String, fileId: String) {
        val conn = (URL("https://www.googleapis.com/drive/v3/files/$fileId").openConnection() as HttpURLConnection).apply {
            requestMethod = "DELETE"
            connectTimeout = 25_000
            readTimeout = 45_000
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            val code = conn.responseCode
            if (code in 200..299 || code == 404) return
            val err = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty()
            tratarCodigoErroHttp(code, err)
        } finally {
            conn.disconnect()
        }
    }

    private fun enviarEConfirmarArquivo(
        token: String,
        pastaPaiId: String,
        nomeArquivo: String,
        mimeType: String,
        arquivo: File,
        obraId: String,
        itemId: String,
        sha256: String,
        md5Local: String,
    ): String {
        val tamanhoLocal = arquivo.length()
        val existente = buscarArquivoPorItemId(token, pastaPaiId, itemId)
        if (existente != null) {
            val idExist = existente.optString("id")
            val md5Rem = existente.optString("md5Checksum")
            val sizeRem = existente.optString("size").toLongOrNull()
            if (idExist.isNotBlank() && md5Rem.equals(md5Local, ignoreCase = true) && sizeRem == tamanhoLocal) {
                return idExist
            }
        }

        val metadata = JSONObject()
            .put("name", nomeArquivo)
            .put("parents", JSONArray().put(pastaPaiId))
            .put(
                "appProperties",
                JSONObject()
                    .put("obraId", obraId)
                    .put("itemId", itemId)
                    .put("sha256", sha256),
            )
            .toString()

        val idEnviado = if (tamanhoLocal <= LIMITE_MULTIPART_BYTES) {
            uploadMultipart(token, metadata, mimeType, arquivo.readBytes(), null)
        } else {
            uploadResumable(token, metadata, mimeType, arquivo)
        }

        val metaRemota = consultarArquivoPorId(token, idEnviado, "id,md5Checksum,size")
            ?: error("Falha ao confirmar envio de $nomeArquivo no Drive.")
        val md5Remoto = metaRemota.optString("md5Checksum")
        val sizeRemoto = metaRemota.optString("size").toLongOrNull()
        if (!md5Remoto.equals(md5Local, ignoreCase = true) || sizeRemoto != tamanhoLocal) {
            error("Checksum divergente ao confirmar $nomeArquivo no Drive (esperado $md5Local/$tamanhoLocal, recebido $md5Remoto/$sizeRemoto).")
        }
        return idEnviado
    }

    private fun enviarOuAtualizarJson(
        token: String,
        pastaPaiId: String,
        nomeArquivo: String,
        jsonTexto: String,
        fileIdExistente: String?,
        appProps: Map<String, String>,
    ): String {
        val bytes = jsonTexto.toByteArray(Charsets.UTF_8)
        val propsJson = JSONObject().apply {
            appProps.forEach { (k, v) -> put(k, v) }
        }

        val alvoId = fileIdExistente?.takeIf { it.isNotBlank() } ?: run {
            val esc = nomeArquivo.replace("'", "\\'")
            val q = URLEncoder.encode(
                "'$pastaPaiId' in parents and name='$esc' and trashed=false",
                "UTF-8",
            )
            requisicaoJson(
                "https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id)",
                "GET",
                token,
                null,
            ).optJSONArray("files")?.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
        }

        val meta = JSONObject()
            .put("name", nomeArquivo)
            .put("appProperties", propsJson)
        if (alvoId == null) {
            meta.put("parents", JSONArray().put(pastaPaiId))
        }
        return uploadMultipart(token, meta.toString(), "application/json", bytes, alvoId)
    }

    private fun uploadMultipart(
        token: String,
        metadataJson: String,
        mimeType: String,
        bytes: ByteArray,
        atualizarFileId: String?,
    ): String {
        val boundary = "obra_${UUID.randomUUID()}"
        val urlStr = if (atualizarFileId != null) {
            "https://www.googleapis.com/upload/drive/v3/files/$atualizarFileId?uploadType=multipart&fields=id"
        } else {
            "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"
        }
        val metodo = if (atualizarFileId != null) "PATCH" else "POST"
        val headerParte1 = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadataJson\r\n"
        val headerParte2 = "--$boundary\r\nContent-Type: $mimeType\r\n\r\n"
        val rodape = "\r\n--$boundary--"

        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = metodo
            connectTimeout = 25_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        }
        try {
            conn.outputStream.use { out ->
                out.write(headerParte1.toByteArray(Charsets.UTF_8))
                out.write(headerParte2.toByteArray(Charsets.UTF_8))
                out.write(bytes)
                out.write(rodape.toByteArray(Charsets.UTF_8))
            }
            val obj = lerRespostaJson(conn)
            return obj.optString("id").ifBlank { error("Resposta sem id do Drive no upload.") }
        } finally {
            conn.disconnect()
        }
    }

    private fun uploadResumable(
        token: String,
        metadataJson: String,
        mimeType: String,
        arquivo: File,
    ): String {
        val initUrl = "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id"
        val initConn = (URL(initUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 25_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("X-Upload-Content-Type", mimeType)
            setRequestProperty("X-Upload-Content-Length", arquivo.length().toString())
        }
        val sessionUrl = try {
            initConn.outputStream.use { it.write(metadataJson.toByteArray(Charsets.UTF_8)) }
            val code = initConn.responseCode
            if (code !in 200..299) {
                val err = initConn.errorStream?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty()
                tratarCodigoErroHttp(code, err)
            }
            initConn.getHeaderField("Location")?.takeIf { it.isNotBlank() }
                ?: error("Cabeçalho Location ausente ao iniciar upload resumível.")
        } finally {
            initConn.disconnect()
        }

        val total = arquivo.length()
        val putConn = (URL(sessionUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = 25_000
            readTimeout = 120_000
            doOutput = true
            setFixedLengthStreamingMode(total)
            setRequestProperty("Content-Type", mimeType)
        }
        try {
            putConn.outputStream.use { out ->
                arquivo.inputStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                    }
                }
            }
            val obj = lerRespostaJson(putConn)
            return obj.optString("id").ifBlank { error("Resposta sem id do Drive no upload resumível.") }
        } finally {
            putConn.disconnect()
        }
    }

    /** `soObras`: só as marcadas com `obraId` (os apartamentos dentro da pasta do prédio). */
    private fun listarPastasFilhas(token: String, paiId: String, soObras: Boolean): List<Pair<String, String>> {
        val q = URLEncoder.encode(
            "'$paiId' in parents and mimeType='application/vnd.google-apps.folder' and trashed=false",
            "UTF-8",
        )
        val saida = mutableListOf<Pair<String, String>>()
        var pageToken: String? = null
        do {
            val ptParam = pageToken?.let { "&pageToken=${URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
            val res = requisicaoJson(
                "https://www.googleapis.com/drive/v3/files?q=$q&fields=nextPageToken,files(id,name,appProperties)&pageSize=200$ptParam",
                "GET",
                token,
                null,
            )
            val arr = res.optJSONArray("files")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optString("id")
                    val nome = item.optString("name")
                    val serve = !soObras || item.optJSONObject("appProperties")?.has("obraId") == true
                    if (serve && id.isNotBlank() && nome.isNotBlank() && nome != "_CONFIG" && nome != "_LIXEIRA") {
                        saida.add(id to nome)
                    }
                }
            }
            pageToken = res.optString("nextPageToken").takeIf { it.isNotBlank() }
        } while (pageToken != null)
        return saida
    }

    private fun buscarArquivoPorNome(token: String, paiId: String, nome: String): String? {
        val esc = nome.replace("'", "\\'")
        val q = URLEncoder.encode(
            "'$paiId' in parents and name='$esc' and trashed=false",
            "UTF-8",
        )
        val res = requisicaoJson(
            "https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id)",
            "GET",
            token,
            null,
        )
        return res.optJSONArray("files")?.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
    }

    private fun baixarArquivoBytes(token: String, fileId: String): ByteArray {
        val url = "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 25_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $token")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty()
                tratarCodigoErroHttp(code, err)
            }
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private fun consultarArquivoPorId(token: String, fileId: String, fields: String): JSONObject? {
        val url = "https://www.googleapis.com/drive/v3/files/$fileId?fields=${URLEncoder.encode(fields, "UTF-8")}"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 25_000
            readTimeout = 45_000
            setRequestProperty("Authorization", "Bearer $token")
        }
        return try {
            val code = conn.responseCode
            if (code == 404) return null
            lerRespostaJson(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun requisicaoJson(urlStr: String, metodo: String, token: String, corpoJson: String?): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = metodo
            connectTimeout = 25_000
            readTimeout = 45_000
            setRequestProperty("Authorization", "Bearer $token")
            if (corpoJson != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
        }
        try {
            if (corpoJson != null) {
                conn.outputStream.use { it.write(corpoJson.toByteArray(Charsets.UTF_8)) }
            }
            return lerRespostaJson(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun lerRespostaJson(conn: HttpURLConnection): JSONObject {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val texto = stream?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty()
        if (code !in 200..299) {
            tratarCodigoErroHttp(code, texto)
        }
        return if (texto.isBlank()) JSONObject() else JSONObject(texto)
    }

    private fun tratarCodigoErroHttp(code: Int, corpo: String): Nothing {
        if (code == 429 || code >= 500) {
            throw ErroTransitorioDrive("Erro temporário do Drive (HTTP $code).")
        }
        if (code == 403 && corpo.contains("storageQuotaExceeded")) {
            error("O seu Google Drive está cheio. Libere espaço e tente de novo.")
        }
        if (code == 403 && (corpo.contains("rateLimitExceeded") || corpo.contains("userRateLimitExceeded"))) {
            throw ErroTransitorioDrive("Limite temporário de requisições do Drive (403).")
        }
        error("Erro HTTP $code ao enviar ao Google Drive.")
    }

    private fun calcularHashHex(arquivo: File, algoritmo: String): String {
        val md = MessageDigest.getInstance(algoritmo)
        arquivo.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sanitizarNomeDrive(bruto: String): String =
        bruto.trim().replace('/', '-').replace('\\', '-').take(120)
}
