package de.arqueirover.obranobolso.core

import de.arqueirover.obranobolso.BuildConfig
import de.arqueirover.obranobolso.data.CategoriaEquipamentoEntity
import de.arqueirover.obranobolso.data.NotaEntity
import uniffi.obra_core_ffi.converterJpegParaJxlArquivoFfi
import uniffi.obra_core_ffi.gerarLinkCoordenadasFfi
import uniffi.obra_core_ffi.gerarMiniaturaJpegArquivoFfi
import uniffi.obra_core_ffi.gerarUuidV7Ffi
import uniffi.obra_core_ffi.interpretarEValidarCoordenadasFfi
import uniffi.obra_core_ffi.listarCategoriasIniciaisFfi
import uniffi.obra_core_ffi.normalizarMedidaCmFfi
import uniffi.obra_core_ffi.obterVersaoCore
import uniffi.obra_core_ffi.podeAdicionarFotoObraFfi
import uniffi.obra_core_ffi.reconstruirJxlParaJpegArquivoFfi
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.util.Locale

data class ResultadoCoordenadaAndroid(
    val encontrada: Boolean,
    val linkCurtoPendente: String?,
    val lat: Double?,
    val lng: Double?,
    val linkCanonico: String?,
    val aviso: String?,
)

data class ResultadoJxlAndroid(
    val formato: String,
    val sha256: String,
    val md5: String,
    val bytesJxl: Long,
    val bytesOriginal: Long,
)

interface CoreBridge {
    fun versaoCore(): Pair<String, Boolean>
    fun novoId(): String
    fun normalizarMedidaCm(entrada: String): String
    fun gerarLinkCanonico(lat: Double, lng: Double): String
    fun interpretarCoordenadas(entrada: String): ResultadoCoordenadaAndroid
    fun podeAdicionarFotoObra(atuais: Int): Boolean
    fun categoriasIniciais(agoraIso: String): List<CategoriaEquipamentoEntity>
    fun converterJpegParaJxl(origemJpeg: File, destinoJxl: File): ResultadoJxlAndroid
    fun gerarMiniaturaJpeg(origem: File, destinoThumb: File, ladoMax: Int): Long
    fun reconstruirJxlParaJpeg(origemJxl: File, destinoJpeg: File): Long
}

/** Implementação real ligada via UniFFI à biblioteca nativa `libobra_core_ffi.so`.
 *  Cada chamada tem fallback em Kotlin puro: se a biblioteca nativa não carregar
 *  (ABI não suportada, por exemplo), o app continua funcionando em vez de fechar. */
object CoreBridgeNativo : CoreBridge {
    override fun versaoCore(): Pair<String, Boolean> = runCatching {
        val v = obterVersaoCore()
        v.versao to v.beta
    }.getOrElse { BuildConfig.VERSION_NAME to true }

    override fun novoId(): String = runCatching { gerarUuidV7Ffi() }
        .getOrElse { java.util.UUID.randomUUID().toString() }

    override fun normalizarMedidaCm(entrada: String): String = runCatching { normalizarMedidaCmFfi(entrada) }
        .getOrElse { RegrasLocal.normalizarMedidaCm(entrada) }

    override fun gerarLinkCanonico(lat: Double, lng: Double): String = runCatching { gerarLinkCoordenadasFfi(lat, lng) }
        .getOrElse { RegrasLocal.gerarLinkCanonico(lat, lng) }

    override fun interpretarCoordenadas(entrada: String): ResultadoCoordenadaAndroid = runCatching {
        val r = interpretarEValidarCoordenadasFfi(entrada)
        ResultadoCoordenadaAndroid(
            encontrada = r.encontrada,
            linkCurtoPendente = r.linkCurtoPendente,
            lat = r.lat,
            lng = r.lng,
            linkCanonico = r.linkCanonico,
            aviso = r.aviso,
        )
    }.getOrElse {
        ResultadoCoordenadaAndroid(false, null, null, null, null, "Núcleo nativo indisponível neste aparelho.")
    }

    override fun podeAdicionarFotoObra(atuais: Int): Boolean = runCatching { podeAdicionarFotoObraFfi(atuais.toUInt()) }
        .getOrElse { atuais < 50 }

    override fun categoriasIniciais(agoraIso: String): List<CategoriaEquipamentoEntity> = runCatching {
        listarCategoriasIniciaisFfi().mapIndexed { index, cat ->
            CategoriaEquipamentoEntity(
                id = cat.id,
                rotulo = cat.rotulo,
                grupo = cat.grupo,
                padraoFabrica = cat.padraoFabrica,
                ordem = index + 1,
                criadoEm = agoraIso,
                atualizadoEm = agoraIso,
                versao = 1L,
                excluidoEm = null,
            )
        }
    }.getOrElse { RegrasLocal.categoriasIniciaisFallback(agoraIso) }

    override fun converterJpegParaJxl(origemJpeg: File, destinoJxl: File): ResultadoJxlAndroid = runCatching {
        val r = converterJpegParaJxlArquivoFfi(origemJpeg.absolutePath, destinoJxl.absolutePath)
        ResultadoJxlAndroid(
            formato = r.formato,
            sha256 = r.sha256,
            md5 = r.md5,
            bytesJxl = r.bytesJxl.toLong(),
            bytesOriginal = r.bytesJpegOriginal.toLong(),
        )
    }.getOrElse {
        // Fallback seguro: mantém o JPEG original sem perder a foto.
        val bytes = origemJpeg.readBytes()
        destinoJxl.writeBytes(bytes)
        ResultadoJxlAndroid(
            formato = "jpg",
            sha256 = RegrasLocal.hashHex(bytes, "SHA-256"),
            md5 = RegrasLocal.hashHex(bytes, "MD5"),
            bytesJxl = bytes.size.toLong(),
            bytesOriginal = bytes.size.toLong(),
        )
    }

    override fun gerarMiniaturaJpeg(origem: File, destinoThumb: File, ladoMax: Int): Long = runCatching {
        gerarMiniaturaJpegArquivoFfi(origem.absolutePath, destinoThumb.absolutePath, ladoMax.toUInt()).toLong()
    }.getOrElse { 0L }

    override fun reconstruirJxlParaJpeg(origemJxl: File, destinoJpeg: File): Long = runCatching {
        reconstruirJxlParaJpegArquivoFfi(origemJxl.absolutePath, destinoJpeg.absolutePath).toLong()
    }.getOrElse {
        origemJxl.copyTo(destinoJpeg, overwrite = true)
        destinoJpeg.length()
    }
}

/** Regras puras em Kotlin reutilizadas pela UI e verificáveis em testes unitários JVM sem `.so`. */
object RegrasLocal {
    fun agoraIsoUtc(): String = Instant.now().toString()

    // Mesmos prazos do núcleo (core/src/ciclo.rs).
    const val DIAS_NA_LISTA = 2L
    const val DIAS_NO_ARQUIVO = 15L

    /** Último evento do ciclo (criar/restaurar/desarquivar ou arquivar), em ms; ilegível = mais antigo. */
    fun eventoDeCiclo(cicloEm: String?, arquivadaEm: String?): Long =
        maxOf(instante(cicloEm)?.toEpochMilli() ?: Long.MIN_VALUE, instante(arquivadaEm)?.toEpochMilli() ?: Long.MIN_VALUE)

    /** Ciclo e arquivamento vêm juntos do lado com o evento mais recente (mesma regra do PC). */
    fun cicloVencedor(local: Pair<String?, String?>, remoto: Pair<String?, String?>): Pair<String?, String?> =
        if (eventoDeCiclo(remoto.first, remoto.second) > eventoDeCiclo(local.first, local.second)) remoto else local

    /** Opções de "ir para o Arquivo depois de" (dias; 0 = nunca), iguais às do PC. */
    val OPCOES_DIAS_ARQUIVO = listOf(0, 1, 2, 7, 15, 30)

    /** Escolha de Personalizar em prazo: 0 = nunca (null); fora da lista = padrão de 2 dias. */
    fun diasNaLista(escolha: Int): Long? = when {
        escolha == 0 -> null
        escolha in OPCOES_DIAS_ARQUIVO -> escolha.toLong()
        else -> DIAS_NA_LISTA
    }

    private fun instante(iso: String?): Instant? = iso?.let { runCatching { Instant.parse(it) }.getOrNull() }

    /**
     * A foto do Drive trocou de arquivo (foi girada em outro aparelho) e deve substituir a daqui?
     * Só quando o arquivo é outro, a mudança de lá é mais nova e a foto daqui já foi enviada:
     * uma foto local que ainda vai subir nunca é trocada.
     */
    fun fotoRemotaSubstitui(
        arquivoLocal: String,
        fileIdLocal: String,
        estadoLocal: String,
        atualizadaLocal: String?,
        arquivoRemoto: String,
        fileIdRemoto: String,
        atualizadaRemota: String?,
    ): Boolean {
        if (arquivoRemoto.isBlank() || fileIdRemoto.isBlank()) return false
        if (arquivoRemoto == arquivoLocal || fileIdRemoto == fileIdLocal) return false
        if (estadoLocal != "CONFIRMADO" && estadoLocal != "LOCAL_LIMPO") return false
        val remota = instante(atualizadaRemota) ?: return false
        val local = instante(atualizadaLocal) ?: return true
        return remota.isAfter(local)
    }

    /** Quando a obra entrou (ou entra) no Arquivo: arquivada à mão, ou início + prazo; null = não entra sozinha. */
    private fun entradaNoArquivo(inicio: String?, diasNaLista: Long?, arquivadaEm: String?): Instant? =
        instante(arquivadaEm) ?: diasNaLista?.let { d -> instante(inicio)?.plusSeconds(d * 86_400) }

    fun arquivada(inicio: String?, agora: Instant = Instant.now(), diasNaLista: Long? = DIAS_NA_LISTA, arquivadaEm: String? = null): Boolean =
        entradaNoArquivo(inicio, diasNaLista, arquivadaEm)?.let { !agora.isBefore(it) } ?: false

    fun vencida(inicio: String?, agora: Instant = Instant.now(), diasNaLista: Long? = DIAS_NA_LISTA, arquivadaEm: String? = null): Boolean =
        entradaNoArquivo(inicio, diasNaLista, arquivadaEm)?.let { agora.epochSecond - it.epochSecond >= DIAS_NO_ARQUIVO * 86_400 } ?: false

    fun diasAteLixeira(inicio: String?, agora: Instant = Instant.now(), diasNaLista: Long? = DIAS_NA_LISTA, arquivadaEm: String? = null): Long {
        val entrada = entradaNoArquivo(inicio, diasNaLista, arquivadaEm) ?: agora
        return ((DIAS_NO_ARQUIVO * 86_400 - (agora.epochSecond - entrada.epochSecond) + 86_399) / 86_400).coerceAtLeast(1)
    }

    /** Catálogo inicial em Kotlin puro, usado quando a biblioteca nativa não está disponível. */
    fun categoriasIniciaisFallback(agoraIso: String): List<CategoriaEquipamentoEntity> {
        val lista = listOf(
            Triple("lava-loica", "Lava-loiça", "Cozinha"),
            Triple("placa", "Placa", "Cozinha"),
            Triple("placa-extra", "Placa extra (dominó)", "Cozinha"),
            Triple("exaustor-bancada", "Exaustor de bancada", "Cozinha"),
            Triple("torneira", "Torneira", "Cozinha"),
            Triple("doseador", "Doseador", "Cozinha"),
            Triple("triturador", "Triturador", "Cozinha"),
            Triple("filtro-agua", "Filtro de água", "Cozinha"),
            Triple("escorredor", "Escorredor", "Cozinha"),
            Triple("maquina-loica", "Máquina de lavar loiça", "Cozinha"),
            Triple("forno-coluna", "Forno / coluna", "Cozinha"),
            Triple("tomada-bancada", "Tomada de bancada", "Elétrica e instalações"),
            Triple("tomadas-forra", "Tomadas na forra", "Elétrica e instalações"),
            Triple("tubo-gas-agua", "Tubo de gás / água", "Elétrica e instalações"),
            Triple("janela-parapeito", "Janela / parapeito", "Elétrica e instalações"),
            Triple("lavatorio-wc", "Lavatório / cuba WC", "WC, lavandaria e outros"),
            Triple("tanque", "Tanque", "WC, lavandaria e outros"),
            Triple("base-duche", "Base de duche", "WC, lavandaria e outros"),
            Triple("lareira", "Lareira / recuperador", "WC, lavandaria e outros"),
            Triple("acesso-obra", "Acesso à obra", "WC, lavandaria e outros"),
        )
        return lista.mapIndexed { i, (id, rotulo, grupo) ->
            CategoriaEquipamentoEntity(
                id = id, rotulo = rotulo, grupo = grupo, padraoFabrica = true, ordem = i + 1,
                criadoEm = agoraIso, atualizadoEm = agoraIso, versao = 1L, excluidoEm = null,
            )
        }
    }

    fun normalizarMedidaCm(entrada: String): String =
        entrada.trim().replace(Regex("""(\d+),(\d+)"""), "$1.$2")

    fun gerarLinkCanonico(lat: Double, lng: Double): String =
        String.format(Locale.US, "https://coordenadas.arqueirover.de/?c=%.6f,%.6f", lat, lng)

    fun validarCoordenadaPortugalOuSinal(lat: Double, lng: Double): String? {
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) {
            return "Coordenadas fora da faixa permitida."
        }
        if (lat in 36.8..42.2 && lng in 6.0..10.5) {
            return "Estas coordenadas parecem erradas (falta o sinal de menos?)"
        }
        return null
    }

    /** Regra de ouro T-008: arquivo local SÓ pode ser apagado quando estado == CONFIRMADO. */
    fun podeApagarArquivoLocal(estadoEnvio: String): Boolean = estadoEnvio == "CONFIRMADO"

    /** Guarda de dupla confirmação da Lixeira. */
    /** Valor interno que o código envia ao apagar de vez; a pessoa não digita nada (confirma segurando o botão). */
    const val CONFIRMACAO_LIMPAR = "LIMPAR"

    fun validarConfirmacaoLimpar(texto: String): Boolean = texto.trim() == CONFIRMACAO_LIMPAR

    /** Cria nota do Acesso à obra guardando registro único marcado com `origem = "acesso_obra"`. */
    fun criarNotaAcessoPonteiro(
        id: String,
        obraId: String,
        texto: String,
        agoraIso: String,
    ): NotaEntity = NotaEntity(
        id = id,
        obraId = obraId,
        tipo = "nota",
        origem = "acesso_obra",
        texto = texto.trim(),
        desenhoCaminhoPng = null,
        desenhoQuadriculado = false,
        historicoJson = "[]",
        criadaEm = agoraIso,
        atualizadoEm = agoraIso,
        versao = 1L,
        excluidoEm = null,
    )

    /** Ordenação natural de apartamentos de prédio (bloco, andar, lado). */
    fun chaveOrdemApartamento(nome: String): Triple<String, Int, String> {
        val up = nome.uppercase(Locale.ROOT)
        val bloco = Regex("""BLOCO\s+([A-Z0-9]+)""").find(up)?.groupValues?.get(1) ?: ""
        val andar = when {
            up.contains("CV") || up.contains("CAVE") -> -1
            up.contains("R/C") || up.contains("RC") || up.contains("TÉRREO") -> 0
            else -> Regex("""(\d{1,3})\s*[º°]""").find(up)?.groupValues?.get(1)?.toIntOrNull() ?: 9999
        }
        val lado = when {
            up.contains("ESQ") -> "1_ESQ"
            up.contains("FRT") || up.contains("FRENTE") -> "2_FRT"
            up.contains("DTO") || up.contains("DIREITO") -> "3_DTO"
            else -> "4_$up"
        }
        return Triple(bloco, andar, lado)
    }

    fun hashHex(bytes: ByteArray, algoritmo: String): String {
        val md = MessageDigest.getInstance(algoritmo)
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
