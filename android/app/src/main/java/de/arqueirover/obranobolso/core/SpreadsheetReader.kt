package de.arqueirover.obranobolso.core

import android.content.Context
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.NotaEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.time.LocalDate
import java.util.Locale

data class MetadadosPlanilha(val titulo: String, val abas: List<String>)

data class NotaPlanilha(val tipo: String, val texto: String)

data class CelulaPlanilha(
    val texto: String = "",
    val hiperlink: String? = null,
    val negritoTrecho: String? = null,
    val ehAlertaVermelho: Boolean = false,
    val textoSemVermelho: String? = null,
)

data class AbaPlanilha(val titulo: String, val linhas: List<List<CelulaPlanilha>>)

data class LinhaObraPlanilha(
    val aba: String,
    val linhaNumero: Int,
    val diaBloco: String,
    val fo: String,
    val cliente: String,
    val orc: String,
    val material: String,
    val espessura: String,
    val pormenores: String,
    val placaCliente: Boolean,
    val lavaLoicaCliente: Boolean,
    val instalacao: String,
    val medidaCorte: String,
    val tomada: String,
    val tecnico: String,
    val estado: String,
    val telefone: String,
    val contato: String,
    val morada: String,
    val apartamentoNegrito: String?,
    val linkMorada: String?,
    val notas: List<NotaPlanilha>,
)

data class ResumoLeituraPlanilha(
    val spreadsheetId: String,
    val titulo: String,
    val abasLidas: Int,
    val obrasEncontradas: Int,
    val obrasImportadas: Int,
)

/**
 * Leitor estritamente somente leitura da planilha Google Sheets.
 * Valida o cabeçalho (>= 12 das 19 colunas canônicas) e importa somente obras de hoje em diante,
 * do técnico configurado em Opções e cujo ESTADO seja "Agendado com o Cliente" ou "Por Agendar com o Cliente".
 */
object LeitorPlanilha {
    private val COLUNAS_CANONICAS = setOf(
        "FO",
        "CLIENTE",
        "ORC / FP",
        "MATERIAL",
        "ESP",
        "PORMENORES",
        "LINK",
        "PLACA",
        "LAVA-LOICAS",
        "INSTALACAO",
        "MEDIDA DE CORTE",
        "TOMADA",
        "TECNICO",
        "ESTADO",
        "TELEFONE",
        "MORADA",
        "PREVISAO DE ENTREGA",
        "NOTA 1",
        "NOTA 2",
    )

    private val ESTADOS_PERMITIDOS = setOf(
        "AGENDADO COM O CLIENTE",
        "AGENDADA COM O CLIENTE",
        "POR AGENDAR COM O CLIENTE",
        "AGENDADO C/ CLIENTE",
        "POR AGENDAR C/ CLIENTE",
        "AGENDADO C/ O CLIENTE",
        "POR AGENDAR C/ O CLIENTE",
    )

    private fun removerAcentosMaiusculo(s: String): String {
        val norm = Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .uppercase(Locale.ROOT)
        return norm.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun extrairIdPlanilha(entrada: String): String? {
        val s = entrada.trim()
        if (s.isEmpty()) return null
        val marcador = "/spreadsheets/d/"
        val idx = s.indexOf(marcador)
        if (idx >= 0) {
            val resto = s.substring(idx + marcador.length)
            val id = resto.split('/', '?', '#').firstOrNull()?.trim().orEmpty()
            if (id.isNotEmpty()) return id
        }
        if (s.length >= 10 && s.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }) {
            return s
        }
        return null
    }

    fun normalizarCabecalho(s: String): String {
        val compact = removerAcentosMaiusculo(s)
        return when (compact) {
            "OBRA" -> "FO"
            "PEDRA" -> "MATERIAL"
            "CONTACTO TELEFONICO", "CONTATO TELEFONICO" -> "TELEFONE"
            "MENSAGEM 1" -> "NOTA 1"
            "MENSAGEM 2" -> "NOTA 2"
            "OBS" -> "PORMENORES"
            "LAVA-LOICA", "LAVA LOICA", "LAVA LOICAS" -> "LAVA-LOICAS"
            else -> compact
        }
    }

    private fun mapearCabecalho(linha: List<CelulaPlanilha>): Map<String, Int> {
        val mapa = LinkedHashMap<String, Int>()
        linha.forEachIndexed { idx, cel ->
            val norm = normalizarCabecalho(cel.texto)
            if (norm in COLUNAS_CANONICAS && norm !in mapa) {
                mapa[norm] = idx
            }
        }
        return mapa
    }

    fun validarFormato(abas: List<AbaPlanilha>): List<String> {
        var menorFaltantes: List<String>? = null
        for (aba in abas) {
            if (aba.titulo.trim().equals("MODELO", ignoreCase = true)) continue
            for (row in aba.linhas) {
                val mapa = mapearCabecalho(row)
                if (mapa.size >= 12) return emptyList()
                val faltantes = COLUNAS_CANONICAS.filter { it !in mapa }
                if (menorFaltantes == null || faltantes.size < menorFaltantes.size) {
                    menorFaltantes = faltantes
                }
            }
        }
        return menorFaltantes ?: COLUNAS_CANONICAS.toList()
    }

    fun inferirAnoPlanilha(titulo: String, hoje: LocalDate): Int {
        val m = Regex("\\b(20\\d{2})\\b").find(titulo)
        return m?.groupValues?.get(1)?.toIntOrNull() ?: hoje.year
    }

    fun interpretarDataDiaBloco(diaBloco: String, anoPadrao: Int): LocalDate? {
        val txt = diaBloco.trim()
        if (txt.isEmpty()) return null
        Regex("\\b(20\\d{2})[-/.](\\d{1,2})[-/.](\\d{1,2})\\b").find(txt)?.let { m ->
            val a = m.groupValues[1].toIntOrNull() ?: return@let
            val mes = m.groupValues[2].toIntOrNull() ?: return@let
            val dia = m.groupValues[3].toIntOrNull() ?: return@let
            runCatching { return LocalDate.of(a, mes, dia) }
        }
        Regex("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](20\\d{2}|\\d{2})\\b").find(txt)?.let { m ->
            val dia = m.groupValues[1].toIntOrNull() ?: return@let
            val mes = m.groupValues[2].toIntOrNull() ?: return@let
            val br = m.groupValues[3].toIntOrNull() ?: return@let
            val a = if (br < 100) 2000 + br else br
            runCatching { return LocalDate.of(a, mes, dia) }
        }
        Regex("\\b(\\d{1,2})[./-](\\d{1,2})\\b").find(txt)?.let { m ->
            val dia = m.groupValues[1].toIntOrNull() ?: return@let
            val mes = m.groupValues[2].toIntOrNull() ?: return@let
            runCatching { return LocalDate.of(anoPadrao, mes, dia) }
        }
        return null
    }

    fun selecionarAbasAtuaisEFuturas(abas: List<String>, tituloPlanilha: String, hoje: LocalDate): List<String> {
        val anoBase = inferirAnoPlanilha(tituloPlanilha, hoje)
        val reInt = Regex("(\\d{1,2})[./](\\d{1,2})\\s*[Aa\\-–]\\s*(\\d{1,2})[./](\\d{1,2})")
        val candidatas = mutableListOf<String>()
        var reconheceuAlgum = false

        for (aba in abas) {
            if (aba.trim().equals("MODELO", ignoreCase = true)) continue
            val m = reInt.find(aba) ?: continue
            reconheceuAlgum = true
            val d1 = m.groupValues[1].toIntOrNull() ?: continue
            val m1 = m.groupValues[2].toIntOrNull() ?: continue
            val d2 = m.groupValues[3].toIntOrNull() ?: continue
            val m2 = m.groupValues[4].toIntOrNull() ?: continue
            val anoFim = if (m2 < m1 || (m2 == m1 && d2 < d1)) anoBase + 1 else anoBase
            val fim = runCatching { LocalDate.of(anoFim, m2, d2) }.getOrNull() ?: continue
            if (!fim.isBefore(hoje)) {
                candidatas.add(aba)
            }
        }
        if (reconheceuAlgum) return candidatas.take(6)
        return abas.filterNot { it.trim().equals("MODELO", ignoreCase = true) }.take(3)
    }

    fun estadoAgendaPermitido(estado: String): Boolean =
        removerAcentosMaiusculo(estado) in ESTADOS_PERMITIDOS

    fun tecnicoCorresponde(tecnicoLinha: String, tecnicoFiltro: String): Boolean {
        val filtroNorm = removerAcentosMaiusculo(tecnicoFiltro)
        if (filtroNorm.isEmpty()) return false
        val linhaNorm = removerAcentosMaiusculo(tecnicoLinha)
        if (linhaNorm.isEmpty()) return false
        if (linhaNorm == filtroNorm) return true
        val sep = Regex("[\\s/,;&+\\-()]+")
        val tokensLinha = linhaNorm.split(sep).filter { it.isNotEmpty() }.toSet()
        val tokensFiltro = filtroNorm.split(sep).filter { it.isNotEmpty() }
        return tokensFiltro.isNotEmpty() && tokensFiltro.all { it in tokensLinha }
    }

    fun limparNomeCliente(celula: CelulaPlanilha?, textoBruto: String): String {
        val base = celula?.textoSemVermelho?.takeIf { it.isNotBlank() } ?: textoBruto
        return base
            .replace(Regex("\\([^)]*\\)"), " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    fun extrairObrasDaAba(aba: AbaPlanilha): List<LinhaObraPlanilha> {
        if (aba.titulo.trim().equals("MODELO", ignoreCase = true)) return emptyList()
        var mapaAtual: Map<String, Int>? = null
        var diaAtual = ""
        val saida = mutableListOf<LinhaObraPlanilha>()

        aba.linhas.forEachIndexed { idx, row ->
            val colA = row.getOrNull(0)?.texto.orEmpty()
            val colB = row.getOrNull(1)?.texto.orEmpty()
            if (colA.trim().equals("DIA:", ignoreCase = true)) {
                diaAtual = colB.trim()
                return@forEachIndexed
            }
            val cand = mapearCabecalho(row)
            if (cand.size >= 12) {
                mapaAtual = cand
                return@forEachIndexed
            }
            val mapa = mapaAtual ?: return@forEachIndexed
            fun ler(col: String): String =
                mapa[col]?.let { row.getOrNull(it)?.texto }?.trim()?.take(10_000).orEmpty()

            val clienteBruto = ler("CLIENTE")
            val fo = ler("FO")
            if (clienteBruto.isEmpty() && fo.isEmpty()) return@forEachIndexed
            if (clienteBruto.equals("GIOSEPE", ignoreCase = true) ||
                clienteBruto.equals("ALADINO", ignoreCase = true) ||
                clienteBruto.startsWith("AGENDA -")
            ) {
                return@forEachIndexed
            }

            val clienteCell = mapa["CLIENTE"]?.let { row.getOrNull(it) }
            val cliente = limparNomeCliente(clienteCell, clienteBruto)
            val telLinhas = ler("TELEFONE").lines().map { it.trim() }.filter { it.isNotEmpty() }
            val telefone = telLinhas.firstOrNull().orEmpty()
            val contato = telLinhas.drop(1).joinToString(" ")
            val moradaCell = mapa["MORADA"]?.let { row.getOrNull(it) }

            val notas = buildList {
                for (colNota in listOf("NOTA 1", "NOTA 2")) {
                    val cel = mapa[colNota]?.let { row.getOrNull(it) } ?: continue
                    val txt = cel.texto.trim()
                    if (txt.isEmpty()) continue
                    val tipo = when {
                        cel.ehAlertaVermelho -> "alerta"
                        txt.lowercase(Locale.ROOT).contains("solicitar ao cliente") -> "solicitar_cliente"
                        else -> "nota"
                    }
                    add(NotaPlanilha(tipo, txt))
                }
            }

            saida.add(
                LinhaObraPlanilha(
                    aba = aba.titulo,
                    linhaNumero = idx + 1,
                    diaBloco = diaAtual,
                    fo = fo,
                    cliente = cliente,
                    orc = ler("ORC / FP"),
                    material = ler("MATERIAL"),
                    espessura = ler("ESP"),
                    pormenores = ler("PORMENORES"),
                    placaCliente = ler("PLACA").equals("OBRA", ignoreCase = true),
                    lavaLoicaCliente = ler("LAVA-LOICAS").equals("OBRA", ignoreCase = true),
                    instalacao = ler("INSTALACAO"),
                    medidaCorte = ler("MEDIDA DE CORTE"),
                    tomada = ler("TOMADA"),
                    tecnico = ler("TECNICO"),
                    estado = ler("ESTADO"),
                    telefone = telefone,
                    contato = contato,
                    morada = ler("MORADA"),
                    apartamentoNegrito = moradaCell?.negritoTrecho,
                    linkMorada = moradaCell?.hiperlink,
                    notas = notas,
                ),
            )
        }
        return saida
    }

    fun filtrarLinhasAgenda(
        linhas: List<LinhaObraPlanilha>,
        hoje: LocalDate,
        tecnicoFiltro: String,
        anoPadrao: Int,
    ): List<LinhaObraPlanilha> {
        if (tecnicoFiltro.isBlank()) return emptyList()
        return linhas.filter { l ->
            val data = interpretarDataDiaBloco(l.diaBloco, anoPadrao) ?: return@filter false
            !data.isBefore(hoje) &&
                tecnicoCorresponde(l.tecnico, tecnicoFiltro) &&
                estadoAgendaPermitido(l.estado)
        }
    }

    private fun ehVermelho(cor: JSONObject?): Boolean {
        if (cor == null) return false
        val r = cor.optDouble("red", 0.0)
        val g = cor.optDouble("green", 0.0)
        val b = cor.optDouble("blue", 0.0)
        return r > 0.65 && g < 0.35 && b < 0.35
    }

    private fun parseCelula(cell: JSONObject): CelulaPlanilha {
        val txt = cell.optString("formattedValue")
        var link = cell.optString("hyperlink").takeIf { it.startsWith("http://") || it.startsWith("https://") }
        var negrito: String? = null
        var vermelho = false

        val tfCell = cell.optJSONObject("userEnteredFormat")?.optJSONObject("textFormat")
        if (tfCell != null) {
            val cor = tfCell.optJSONObject("foregroundColorStyle")?.optJSONObject("rgbColor")
                ?: tfCell.optJSONObject("foregroundColor")
            if (ehVermelho(cor)) vermelho = true
        }

        val runs = cell.optJSONArray("textFormatRuns")
        var temRunVermelho = false
        val semVermelho = if (runs != null && runs.length() > 0) StringBuilder() else null
        if (runs != null) {
            for (i in 0 until runs.length()) {
                val run = runs.optJSONObject(i) ?: continue
                val fmt = run.optJSONObject("format")
                val ini = run.optInt("startIndex", 0).coerceIn(0, txt.length)
                val fim = runs.optJSONObject(i + 1)?.optInt("startIndex", txt.length)?.coerceIn(ini, txt.length) ?: txt.length
                val trecho = txt.substring(ini, fim)

                var runVermelho = false
                if (fmt != null) {
                    if (link == null) {
                        val uri = fmt.optJSONObject("link")?.optString("uri").orEmpty()
                        if (uri.startsWith("http://") || uri.startsWith("https://")) link = uri
                    }
                    val corRun = fmt.optJSONObject("foregroundColorStyle")?.optJSONObject("rgbColor")
                        ?: fmt.optJSONObject("foregroundColor")
                    if (ehVermelho(corRun)) {
                        vermelho = true
                        temRunVermelho = true
                        runVermelho = true
                    }
                    if (negrito == null && fmt.optBoolean("bold", false)) {
                        val tNegrito = trecho.trim()
                        if (tNegrito.isNotEmpty()) negrito = tNegrito
                    }
                }
                if (!runVermelho) semVermelho?.append(trecho)
            }
        }
        val txtSemVermelho = if (temRunVermelho) semVermelho?.toString()?.takeIf { it.isNotBlank() } else null

        if (link == null) {
            val chips = cell.optJSONArray("chipRuns")
            if (chips != null) {
                for (i in 0 until chips.length()) {
                    val uri = chips.optJSONObject(i)
                        ?.optJSONObject("chip")
                        ?.optJSONObject("richLinkProperties")
                        ?.optString("uri")
                        .orEmpty()
                    if (uri.startsWith("http://") || uri.startsWith("https://")) {
                        link = uri
                        break
                    }
                }
            }
        }

        return CelulaPlanilha(
            texto = txt,
            hiperlink = link,
            negritoTrecho = negrito,
            ehAlertaVermelho = vermelho,
            textoSemVermelho = txtSemVermelho,
        )
    }

    private class SemAcessoPlanilhaException(val statusCode: Int, message: String) : IllegalStateException(message)

    private fun httpGetJson(urlStr: String, token: String): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $token")
        }
        return try {
            val code = conn.responseCode
            if (code == 403 || code == 404) {
                throw SemAcessoPlanilhaException(
                    code,
                    "Sem acesso à planilha (HTTP $code). Se ela for privada ou compartilhada só com sua conta, clique na lupa (Google Picker) para autorizar; se for pública, confira o link.",
                )
            }
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty().take(240)
                error("Erro HTTP $code ao ler planilha: $err")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    fun obterMetadados(spreadsheetId: String, token: String): MetadadosPlanilha {
        val fields = URLEncoder.encode("properties.title,sheets.properties.title", "UTF-8")
        val json = httpGetJson("https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId?fields=$fields", token)
        val titulo = json.optJSONObject("properties")?.optString("title").orEmpty().ifBlank { spreadsheetId }
        val sheetsArr = json.optJSONArray("sheets") ?: JSONArray()
        val abas = buildList {
            for (i in 0 until sheetsArr.length()) {
                val t = sheetsArr.optJSONObject(i)?.optJSONObject("properties")?.optString("title").orEmpty()
                if (t.isNotBlank()) add(t)
            }
        }
        return MetadadosPlanilha(titulo, abas)
    }

    fun lerAbas(spreadsheetId: String, abas: List<String>, token: String): List<AbaPlanilha> {
        if (abas.isEmpty()) return emptyList()
        val fields = URLEncoder.encode(
            "sheets(properties.title,data.rowData.values(formattedValue,hyperlink,textFormatRuns,chipRuns,userEnteredFormat.textFormat))",
            "UTF-8",
        )
        val ranges = abas.joinToString("&") { "ranges=${URLEncoder.encode(it, "UTF-8")}" }
        val json = httpGetJson(
            "https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId?includeGridData=true&fields=$fields&$ranges",
            token,
        )
        val sheetsArr = json.optJSONArray("sheets") ?: return emptyList()
        return buildList {
            for (sIdx in 0 until sheetsArr.length()) {
                val sObj = sheetsArr.optJSONObject(sIdx) ?: continue
                val title = sObj.optJSONObject("properties")?.optString("title").orEmpty()
                val rowData = sObj.optJSONArray("data")?.optJSONObject(0)?.optJSONArray("rowData") ?: JSONArray()
                val linhas = buildList {
                    for (rIdx in 0 until rowData.length()) {
                        val values = rowData.optJSONObject(rIdx)?.optJSONArray("values") ?: JSONArray()
                        val cells = buildList {
                            for (cIdx in 0 until values.length()) {
                                add(parseCelula(values.optJSONObject(cIdx) ?: JSONObject()))
                            }
                        }
                        add(cells)
                    }
                }
                add(AbaPlanilha(title, linhas))
            }
        }
    }

    suspend fun validarEImportarPlanilha(
        context: Context,
        db: AppDatabase,
        repository: ObraRepository,
        idOuUrl: String,
        token: String?,
        tecnicoAgenda: String,
    ): ResumoLeituraPlanilha = withContext(Dispatchers.IO) {
        val spreadsheetId = extrairIdPlanilha(idOuUrl)
            ?: error("Informe um ID ou URL válida do Google Sheets.")
        val hoje = LocalDate.now()
        val (meta, abasLidas) = if (!token.isNullOrBlank()) {
            try {
                val m = obterMetadados(spreadsheetId, token)
                var abasParaLer = selecionarAbasAtuaisEFuturas(m.abas, m.titulo, hoje)
                if (abasParaLer.isEmpty()) {
                    abasParaLer = m.abas.filterNot { it.trim().equals("MODELO", ignoreCase = true) }.take(2)
                }
                m to lerAbas(spreadsheetId, abasParaLer, token)
            } catch (semAcesso: SemAcessoPlanilhaException) {
                try {
                    LeitorXlsxPublico.baixarELer(spreadsheetId, hoje)
                } catch (_: PlanilhaSemAcessoPublicoException) {
                    throw semAcesso
                }
            }
        } else {
            try {
                LeitorXlsxPublico.baixarELer(spreadsheetId, hoje)
            } catch (_: PlanilhaSemAcessoPublicoException) {
                error("Planilha privada ou sem acesso público. Conecte sua conta Google e selecione pela lupa (Google Picker), ou libere para 'Qualquer pessoa com o link'.")
            }
        }
        val anoPadrao = inferirAnoPlanilha(meta.titulo, hoje)
        val faltantes = validarFormato(abasLidas)
        if (faltantes.isNotEmpty()) {
            error("Esta planilha não tem o formato esperado (faltam colunas: ${faltantes.take(5).joinToString(", ")}).")
        }

        val tecnicoLimpo = tecnicoAgenda.trim()
        if (tecnicoLimpo.isEmpty()) {
            return@withContext ResumoLeituraPlanilha(
                spreadsheetId = spreadsheetId,
                titulo = meta.titulo,
                abasLidas = abasLidas.size,
                obrasEncontradas = 0,
                obrasImportadas = 0,
            )
        }

        val linhas = abasLidas.flatMap { extrairObrasDaAba(it) }
        val filtradas = filtrarLinhasAgenda(linhas, hoje, tecnicoLimpo, anoPadrao)
        val existentes = db.obraDao().listarAtivas()
        var importadas = 0

        for (linha in filtradas) {
            val foNorm = removerAcentosMaiusculo(linha.fo)
            val cliNorm = removerAcentosMaiusculo(linha.cliente)
            val dataNorm = removerAcentosMaiusculo(linha.diaBloco)
            val jaExiste = existentes.any { o ->
                (foNorm.isNotEmpty() && removerAcentosMaiusculo(o.fo) == foNorm && removerAcentosMaiusculo(o.cliente) == cliNorm) ||
                    (cliNorm.isNotEmpty() && dataNorm.isNotEmpty() && removerAcentosMaiusculo(o.cliente) == cliNorm && removerAcentosMaiusculo(o.dataVisita) == dataNorm)
            }
            if (jaExiste) continue

            val clienteSeguro = if (linha.cliente.isBlank() && linha.fo.isBlank()) {
                "Linha ${linha.linhaNumero}"
            } else {
                linha.cliente
            }
            val criada = repository.criarObra(
                DadosNovaObra(
                    ehPredio = linha.apartamentoNegrito != null,
                    fo = linha.fo,
                    orc = linha.orc,
                    cliente = clienteSeguro,
                    donoDaObra = "",
                    telefone = linha.telefone,
                    telefoneDono = "",
                    material = linha.material,
                    espessura = if (linha.espessura in RegrasObraNova.ESPESSURAS) linha.espessura else "",
                    frentes = "",
                    morada = linha.morada,
                    coordenada = linha.linkMorada.orEmpty(),
                    dataVisita = linha.diaBloco,
                    tecnico = linha.tecnico,
                    observacoes = linha.pormenores,
                ),
                soPlanilha = true,
            )
            val agora = RegrasLocal.agoraIsoUtc()
            for (np in linha.notas) {
                db.obraDao().salvarNota(
                    NotaEntity(
                        id = CoreBridgeNativo.novoId(),
                        obraId = criada.id,
                        tipo = np.tipo,
                        origem = "obra",
                        texto = np.texto,
                        desenhoCaminhoPng = null,
                        desenhoQuadriculado = false,
                        historicoJson = "[]",
                        criadaEm = agora,
                        atualizadoEm = agora,
                        versao = 1L,
                        excluidoEm = null,
                    ),
                )
            }
            if (linha.placaCliente) {
                db.obraDao().salvarEquipamento(
                    EquipamentoEntity(
                        id = CoreBridgeNativo.novoId(),
                        obraId = criada.id,
                        apartamentoId = null,
                        categoriaId = "placa",
                        rotulo = "Placa",
                        marca = "",
                        modelo = "",
                        referencia = "",
                        origem = "cliente",
                        medidaCorteCm = "",
                        observacao = "",
                        criadoEm = agora,
                        atualizadoEm = agora,
                        versao = 1L,
                        excluidoEm = null,
                    ),
                )
            }
            if (linha.lavaLoicaCliente) {
                db.obraDao().salvarEquipamento(
                    EquipamentoEntity(
                        id = CoreBridgeNativo.novoId(),
                        obraId = criada.id,
                        apartamentoId = null,
                        categoriaId = "lava-loica",
                        rotulo = "Lava-loiça",
                        marca = "",
                        modelo = "",
                        referencia = "",
                        origem = "cliente",
                        medidaCorteCm = linha.medidaCorte,
                        observacao = "",
                        criadoEm = agora,
                        atualizadoEm = agora,
                        versao = 1L,
                        excluidoEm = null,
                        instalacao = linha.instalacao,
                    ),
                )
            }
            if (linha.tomada.isNotBlank()) {
                db.obraDao().salvarEquipamento(
                    EquipamentoEntity(
                        id = CoreBridgeNativo.novoId(),
                        obraId = criada.id,
                        apartamentoId = null,
                        categoriaId = "tomada-bancada",
                        rotulo = "Tomada de bancada",
                        marca = "",
                        modelo = "",
                        referencia = "",
                        origem = "cliente",
                        medidaCorteCm = "",
                        observacao = "",
                        criadoEm = agora,
                        atualizadoEm = agora,
                        versao = 1L,
                        excluidoEm = null,
                    ),
                )
            }
            importadas++
        }

        ResumoLeituraPlanilha(
            spreadsheetId = spreadsheetId,
            titulo = meta.titulo,
            abasLidas = abasLidas.size,
            obrasEncontradas = filtradas.size,
            obrasImportadas = importadas,
        )
    }
}
