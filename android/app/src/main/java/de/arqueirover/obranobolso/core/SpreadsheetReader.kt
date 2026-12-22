package de.arqueirover.obranobolso.core

import android.content.Context
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.ItensObra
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

/** Regras puras da planilha, testáveis sem Android. */
object RegrasPlanilha {
    /** Aceita só um link https do Google Drive (pasta da obra na coluna LINK); devolve nulo para o resto. */
    fun linkPastaDrive(url: String?): String? {
        val bruto = url?.trim().orEmpty()
        if (bruto.isEmpty()) return null
        val uri = runCatching { java.net.URI(bruto) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        val ok = uri.scheme.equals("https", ignoreCase = true) &&
            (host == "drive.google.com" || host == "docs.google.com") &&
            uri.rawUserInfo == null
        return if (ok) bruto else null
    }
}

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
    val placaTexto: String = "",
    val lavaLoicaTexto: String = "",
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
    /** Pasta da obra no Google Drive (coluna LINK). */
    val linkPasta: String? = null,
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
        "LOCALIZACAO",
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

    /** Chave canônica compartilhada com o app PC para evitar duplicatas de planilha no Drive. */
    fun chaveCanonicaPlanilha(
        spreadsheetId: String,
        fo: String,
        cliente: String,
        dataVisita: String,
    ): String {
        val sp = spreadsheetId.trim()
        val foN = removerAcentosMaiusculo(fo)
        val cliN = removerAcentosMaiusculo(cliente)
        return if (foN.isNotEmpty()) {
            "$sp|$foN|$cliN"
        } else {
            val dataN = removerAcentosMaiusculo(dataVisita)
            "$sp||$cliN|$dataN"
        }
    }

    /** ID determinístico (`sheet-<24 hex SHA-256>`) idêntico ao gerado no app PC. */
    /** Id fixo do que nasce da planilha: o mesmo no PC e no Android, para o Drive juntar em vez de duplicar. */
    fun idItemPlanilha(obraId: String, tipo: String, indice: Int = 0): String = "$obraId-$tipo-$indice"

    fun idDeterministicoPlanilha(
        spreadsheetId: String,
        fo: String,
        cliente: String,
        dataVisita: String,
    ): String {
        val chave = chaveCanonicaPlanilha(spreadsheetId, fo, cliente, dataVisita)
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(chave.toByteArray(Charsets.UTF_8))
        val hex = digest.take(12).joinToString("") { "%02x".format(it) }
        return "sheet-$hex"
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
            "ESPESSURA" -> "ESP"
            "CONTACTO TELEFONICO", "CONTATO TELEFONICO" -> "TELEFONE"
            "ENDERECO", "MORADA / LOCALIZACAO" -> "MORADA"
            "LOCALIZACAO GPS", "GPS", "MAPA", "COORDENADAS" -> "LOCALIZACAO"
            "MENSAGEM 1" -> "NOTA 1"
            "MENSAGEM 2" -> "NOTA 2"
            "OBS", "OBS.", "OBSERVACAO", "OBSERVACOES", "DETALHES" -> "PORMENORES"
            "PLACAS", "FOGAO" -> "PLACA"
            "LAVA-LOICA", "LAVA LOICA", "LAVA LOICAS", "CUBA" -> "LAVA-LOICAS"
            "MEDIDAS", "MEDIDA CORTE", "ENCASTRE", "MEDIDA DE ENCASTRE" -> "MEDIDA DE CORTE"
            "TOMADAS", "TOMADA DE BANCADA" -> "TOMADA"
            else -> compact
        }
    }

    data class EquipamentoPlanilhaInfo(
        /** A célula menciona o equipamento (qualquer coisa que não seja "não", "-" ou vazio). */
        val presente: Boolean,
        /** Há modelo ou medida de verdade. "OBRA", "DO CLIENTE" etc. não contam e não criam item. */
        val temInformacao: Boolean,
        val fornecidoEmpresa: Boolean,
        val modelo: String,
        val medidaCorte: String,
        val instalacao: String,
    )

    fun normalizarInstalacao(bruto: String): String {
        val norm = removerAcentosMaiusculo(bruto)
        if (norm.isEmpty()) return ""
        return when {
            norm.contains("BAIXO") || norm.contains("INFERIOR") || norm.contains("SUBMONT") || norm.contains("UNDERMOUNT") -> "INFERIOR"
            norm.contains("CIMA") || norm.contains("SUPERIOR") || norm.contains("SOBREPOST") || norm.contains("OVERMOUNT") -> "SUPERIOR"
            norm.contains("FACE") || norm.contains("FLUSH") || norm == "RAS" -> "À FACE"
            norm.contains("POUS") -> "POUSADO"
            norm.contains("PEDRA") -> "EM PEDRA"
            else -> ""
        }
    }

    fun interpretarEquipamentoPlanilha(
        valor: String,
        instalacaoCol: String,
        medidaCol: String,
    ): EquipamentoPlanilhaInfo {
        val limpo = valor.trim()
        val norm = removerAcentosMaiusculo(limpo)
        val instDaCelula = normalizarInstalacao(limpo)
        val instFinal = instDaCelula.ifEmpty { normalizarInstalacao(instalacaoCol) }
        val negativos = setOf("", "-", "--", "NAO", "N/A", "NA", "NENHUM", "NENHUMA", "SEM", "0", "FALSE", "NO")
        if (norm in negativos) {
            return EquipamentoPlanilhaInfo(false, false, false, "", "", instFinal)
        }
        val tokens = norm.split(Regex("[^A-Z0-9]+")).filter { it.isNotEmpty() }
        val fornecidoEmpresa = tokens.any { it in setOf("NOSSA", "NOSSO", "EMPRESA", "FORNECIDO", "FORNECIDA", "FABRICA", "STOCK") }

        val reMed = Regex("\\b(\\d{2,3}(?:[.,]\\d{1,2})?)\\s*[xX×]\\s*(\\d{2,3}(?:[.,]\\d{1,2})?)\\b")
        val medCel = reMed.find(limpo)?.let { m ->
            "${m.groupValues[1].replace(',', '.')}×${m.groupValues[2].replace(',', '.')}"
        }
        val medidaFinal = medCel ?: run {
            val mCol = medidaCol.trim().replace(',', '.')
            reMed.find(mCol)?.let { m -> "${m.groupValues[1]}×${m.groupValues[2]}" } ?: mCol
        }

        // Palavras que só dizem "de quem é" ou "onde fica", sem identificar o equipamento.
        val genericas = setOf(
            "OBRA", "SIM", "S", "X", "OK", "TRUE", "CLIENTE", "DO", "DA", "DE", "NO", "NA", "PELO",
            "PELA", "A", "E", "EM", "CARGO", "NOSSA", "NOSSO", "EMPRESA", "FORNECIDO", "FORNECIDA",
            "FORNECE", "FORNECER", "FABRICA", "STOCK", "BANCADA", "1", "2",
        )
        val soGenerico = tokens.all { it in genericas || normalizarInstalacao(it).isNotEmpty() }
        val modelo = if (soGenerico) "" else limpo
        val temInformacao = modelo.isNotEmpty() || medidaFinal.isNotBlank()
        return EquipamentoPlanilhaInfo(true, temInformacao, fornecidoEmpresa, modelo, medidaFinal, instFinal)
    }

    private fun extrairLinkOuCoordNoTexto(bruto: String): Pair<String, String?> {
        val mUrl = Regex("https?://\\S+").find(bruto)
        if (mUrl != null) {
            val url = mUrl.value.trimEnd(',', ';', ')')
            val limpo = (bruto.substring(0, mUrl.range.first) + bruto.substring(mUrl.range.last + 1))
                .trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
            return limpo to url
        }
        val mCoord = Regex("(-?\\d{1,2}\\.\\d{3,})\\s*,\\s*(-?\\d{1,3}\\.\\d{3,})").find(bruto)
        if (mCoord != null) {
            val lat = mCoord.groupValues[1].toDoubleOrNull()
            val lon = mCoord.groupValues[2].toDoubleOrNull()
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                val url = String.format(Locale.US, "https://coordenadas.arqueirover.de/?c=%.6f,%.6f", lat, lon)
                val limpo = (bruto.substring(0, mCoord.range.first) + bruto.substring(mCoord.range.last + 1))
                    .trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
                return limpo to url
            }
        }
        return bruto.trim() to null
    }

    private fun linkPareceMapa(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val low = url.lowercase(Locale.ROOT)
        return low.contains("coordenadas.arqueirover") ||
            low.contains("maps.google") ||
            low.contains("goo.gl") ||
            low.contains("waze.com") ||
            low.contains("maps.apple") ||
            low.contains("tomtom") ||
            low.contains("openstreetmap")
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
            val locCell = mapa["LOCALIZACAO"]?.let { row.getOrNull(it) }
            val linkCell = mapa["LINK"]?.let { row.getOrNull(it) }
            val (moradaLimpa, linkTextoMorada) = extrairLinkOuCoordNoTexto(ler("MORADA"))
            val (_, linkTextoLoc) = extrairLinkOuCoordNoTexto(ler("LOCALIZACAO"))
            val linkColMapa = linkCell?.hiperlink?.takeIf(::linkPareceMapa)
            val linkMoradaFinal = locCell?.hiperlink
                ?: moradaCell?.hiperlink
                ?: linkTextoLoc
                ?: linkTextoMorada
                ?: linkColMapa

            val pormenoresTexto = ler("PORMENORES")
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
                if (pormenoresTexto.isNotEmpty() && none { it.texto.equals(pormenoresTexto, ignoreCase = true) }) {
                    add(NotaPlanilha("nota", pormenoresTexto))
                }
            }

            val instRaw = ler("INSTALACAO")
            val instFinal = normalizarInstalacao(instRaw).ifEmpty { instRaw }
            val placaRaw = ler("PLACA")
            val lavaRaw = ler("LAVA-LOICAS")
            val medRaw = ler("MEDIDA DE CORTE")
            val placaInfo = interpretarEquipamentoPlanilha(placaRaw, "", "")
            val lavaInfo = interpretarEquipamentoPlanilha(lavaRaw, instFinal, medRaw)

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
                    pormenores = pormenoresTexto,
                    placaCliente = placaInfo.presente,
                    lavaLoicaCliente = lavaInfo.presente,
                    placaTexto = placaRaw,
                    lavaLoicaTexto = lavaRaw,
                    instalacao = instFinal,
                    medidaCorte = medRaw,
                    tomada = ler("TOMADA"),
                    tecnico = ler("TECNICO"),
                    estado = ler("ESTADO"),
                    telefone = telefone,
                    contato = contato,
                    morada = moradaLimpa,
                    apartamentoNegrito = moradaCell?.negritoTrecho,
                    linkMorada = linkMoradaFinal,
                    linkPasta = RegrasPlanilha.linkPastaDrive(linkCell?.hiperlink),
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
        // Os apartamentos ficam de fora: a linha da planilha é do prédio.
        val existentes = db.obraDao().listarAtivas().filter { it.predioId == null }
        var importadas = 0

        for (linha in filtradas) {
            val idDet = idDeterministicoPlanilha(spreadsheetId, linha.fo, linha.cliente, linha.diaBloco)
            val foNorm = removerAcentosMaiusculo(linha.fo)
            val cliNorm = removerAcentosMaiusculo(linha.cliente)
            val dataNorm = removerAcentosMaiusculo(linha.diaBloco)
            val jaExiste = existentes.firstOrNull { o ->
                o.id == idDet ||
                    (foNorm.isNotEmpty() && removerAcentosMaiusculo(o.fo) == foNorm && removerAcentosMaiusculo(o.cliente) == cliNorm) ||
                    (cliNorm.isNotEmpty() && dataNorm.isNotEmpty() && removerAcentosMaiusculo(o.cliente) == cliNorm && removerAcentosMaiusculo(o.dataVisita) == dataNorm)
            }
            if (jaExiste != null) {
                // Obra já importada: só acompanha o link da pasta, que pode ter sido posto depois na planilha.
                val link = linha.linkPasta.orEmpty()
                if (link.isNotEmpty() && jaExiste.linkPastaPlanilha != link) {
                    db.obraDao().salvar(jaExiste.copy(linkPastaPlanilha = link))
                }
                continue
            }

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
                idFixo = idDet,
            )
            linha.linkPasta?.let { db.obraDao().salvar(criada.copy(linkPastaPlanilha = it)) }
            val agora = RegrasLocal.agoraIsoUtc()
            for ((i, np) in linha.notas.withIndex()) {
                db.obraDao().salvarNota(
                    NotaEntity(
                        id = idItemPlanilha(criada.id, "nota", i),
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
            val placaInfo = interpretarEquipamentoPlanilha(
                linha.placaTexto.ifBlank { if (linha.placaCliente) "OBRA" else "" },
                "",
                "",
            )
            if (placaInfo.temInformacao) {
                db.obraDao().salvarEquipamento(
                    EquipamentoEntity(
                        id = idItemPlanilha(criada.id, "placa"),
                        obraId = criada.id,
                        apartamentoId = null,
                        categoriaId = "placa",
                        rotulo = "Placa",
                        marca = "",
                        modelo = placaInfo.modelo,
                        referencia = "",
                        origem = if (placaInfo.fornecidoEmpresa) "fornecido" else "cliente",
                        medidaCorteCm = placaInfo.medidaCorte,
                        observacao = "",
                        criadoEm = agora,
                        atualizadoEm = agora,
                        versao = 1L,
                        excluidoEm = null,
                        instalacao = placaInfo.instalacao,
                    ),
                )
            }
            val lavaInfo = interpretarEquipamentoPlanilha(
                linha.lavaLoicaTexto.ifBlank { if (linha.lavaLoicaCliente) "OBRA" else "" },
                linha.instalacao,
                linha.medidaCorte,
            )
            if (lavaInfo.temInformacao) {
                db.obraDao().salvarEquipamento(
                    EquipamentoEntity(
                        id = idItemPlanilha(criada.id, "lava-loica"),
                        obraId = criada.id,
                        apartamentoId = null,
                        categoriaId = "lava-loica",
                        rotulo = "Lava-loiça",
                        marca = "",
                        modelo = lavaInfo.modelo,
                        referencia = "",
                        origem = if (lavaInfo.fornecidoEmpresa) "fornecido" else "cliente",
                        medidaCorteCm = lavaInfo.medidaCorte,
                        observacao = "",
                        criadoEm = agora,
                        atualizadoEm = agora,
                        versao = 1L,
                        excluidoEm = null,
                        instalacao = lavaInfo.instalacao,
                    ),
                )
            }
            val tomadaInfo = interpretarEquipamentoPlanilha(linha.tomada, "", "")
            if (tomadaInfo.presente) {
                // "SIM" marca que há tomada; o item só nasce se houver dado de verdade.
                if (tomadaInfo.temInformacao) db.obraDao().salvarEquipamento(
                    EquipamentoEntity(
                        id = idItemPlanilha(criada.id, "tomada-bancada"),
                        obraId = criada.id,
                        apartamentoId = null,
                        categoriaId = "tomada-bancada",
                        rotulo = "Tomada de bancada",
                        marca = "",
                        modelo = tomadaInfo.modelo,
                        referencia = "",
                        origem = if (tomadaInfo.fornecidoEmpresa) "fornecido" else "cliente",
                        medidaCorteCm = tomadaInfo.medidaCorte,
                        observacao = "",
                        criadoEm = agora,
                        atualizadoEm = agora,
                        versao = 1L,
                        excluidoEm = null,
                        instalacao = tomadaInfo.instalacao,
                    ),
                )
                val itensAtualizado = ItensObra(criada.itensJson).let { itens ->
                    val resp = itens.resposta("tomada-bancada")
                    itens.responder("tomada-bancada", resp.copy(tem = true))
                }
                db.obraDao().salvar(criada.copy(itensJson = itensAtualizado))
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
