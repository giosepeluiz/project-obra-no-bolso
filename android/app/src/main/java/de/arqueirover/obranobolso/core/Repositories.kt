package de.arqueirover.obranobolso.core

import android.content.Context
import android.net.Uri
import de.arqueirover.obranobolso.data.DocumentoEntity
import de.arqueirover.obranobolso.data.ItemChecklistEntity
import de.arqueirover.obranobolso.data.ItensObra
import de.arqueirover.obranobolso.data.Resposta
import de.arqueirover.obranobolso.data.itensDeFabrica
import de.arqueirover.obranobolso.data.APOSENTADO_EM
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.data.CategoriaEquipamentoEntity
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.ExclusaoDriveEntity
import de.arqueirover.obranobolso.data.FotoEntity
import de.arqueirover.obranobolso.data.ItemLixeiraEntity
import de.arqueirover.obranobolso.data.NotaEntity
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.data.VideoAcessoEntity
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class ObraRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val bridge: CoreBridge = CoreBridgeNativo,
) {
    private val dirMidia = File(context.filesDir, "midia").apply { mkdirs() }

    suspend fun garantirCategoriasIniciais() = withContext(Dispatchers.IO) {
        if (db.categoriaDao().contarTodas() == 0) {
            val iniciais = bridge.categoriasIniciais(RegrasLocal.agoraIsoUtc())
            db.categoriaDao().salvarTodas(iniciais)
        }
        if (db.itemChecklistDao().contarTodos() == 0) {
            db.itemChecklistDao().salvarTodos(itensDeFabrica())
        } else {
            if (db.itemChecklistDao().buscar("filtro-agua") == null) {
                itensDeFabrica().firstOrNull { it.id == "filtro-agua" }?.let { filtro ->
                    db.itemChecklistDao().salvar(filtro)
                }
            }
            if (db.itemChecklistDao().buscar("dificuldade-escadas") == null) {
                // Quem renomeou ou excluiu o item antigo das escadas fica como está.
                val antigo = db.itemChecklistDao().buscar("escadas")
                if (antigo == null || (antigo.excluidoEm == null && antigo.rotulo.isEmpty())) {
                    val novo = itensDeFabrica().first { it.id == "dificuldade-escadas" }
                    db.itemChecklistDao().salvar(novo.copy(ordem = antigo?.ordem ?: novo.ordem))
                    antigo?.let { db.itemChecklistDao().salvar(it.copy(excluidoEm = APOSENTADO_EM)) }
                }
            }
        }
    }

    suspend fun criarObra(
        dados: DadosNovaObra,
        soPlanilha: Boolean = false,
        idFixo: String? = null,
    ): ObraEntity {
        require(dados.nome.isNotBlank()) { "Informe o FO, o cliente ou o dono da obra." }
        require(dados.espessura.isEmpty() || dados.espessura in RegrasObraNova.ESPESSURAS)
        val agora = RegrasLocal.agoraIsoUtc()
        val id = idFixo?.takeIf { it.isNotBlank() } ?: bridge.novoId()
        val resCoord = if (dados.coordenada.isNotBlank()) bridge.interpretarCoordenadas(dados.coordenada) else null
        fun limpo(s: String) = s.trim().take(200)

        val obra = ObraEntity(
            cicloEm = RegrasLocal.agoraIsoUtc(),
            id = id,
            nome = dados.nome.take(200),
            fo = RegrasObraNova.limparFo(dados.fo, dados.rotuloCodigo),
            cliente = limpo(dados.cliente),
            telefone = limpo(dados.telefone),
            contato = "",
            material = limpo(dados.material),
            espessura = dados.espessura,
            morada = limpo(dados.morada),
            dataVisita = dados.dataVisita,
            tecnico = limpo(dados.tecnico),
            pormenores = dados.observacoes.trim().take(2000),
            tipo = if (dados.ehPredio) "predio" else "obra",
            orc = limpo(dados.orc),
            donoDaObra = limpo(dados.donoDaObra),
            telefoneDono = limpo(dados.telefoneDono),
            frentes = RegrasObraNova.ajustarFrentes(dados.frentes),
            estado = if (soPlanilha) "preparada" else "em_obra",
            localizacaoLink = resCoord?.linkCanonico ?: resCoord?.linkCurtoPendente,
            localizacaoLat = resCoord?.lat,
            localizacaoLon = resCoord?.lng,
            localizacaoAviso = resCoord?.aviso,
            conferenciaRegua = null,
            conferenciaCentros = null,
            conferenciaRtForra = null,
            conferenciaEquipamentos = null,
            conferenciaAcesso = null,
            conferenciaSolicitar = null,
            predioModoEquipamentos = "apartamento",
            editadaAposConclusaoEm = null,
            concluidaEm = null,
            criadoEm = agora,
            atualizadoEm = agora,
            versao = 1L,
            excluidoEm = null,
            origem = if (soPlanilha) "planilha" else "android",
            soPlanilha = soPlanilha,
        )
        db.obraDao().salvar(obra)
        if (!soPlanilha) {
            SincronizadorDrive.agendarAgora(context)
        }
        return obra
    }

    /** Marca a obra vinda da planilha como editada/salva pelo técnico para liberar envio ao Drive. */
    private suspend fun materializarSePlanilha(obraId: String) {
        val obra = db.obraDao().buscarPorId(obraId) ?: return
        if (obra.soPlanilha) {
            db.obraDao().salvar(
                obra.copy(
                    soPlanilha = false,
                    estado = if (obra.estado == "preparada") "em_obra" else obra.estado,
                    atualizadoEm = RegrasLocal.agoraIsoUtc(),
                    versao = obra.versao + 1L,
                ),
            )
        }
    }

    /** Edita os metadados da obra a partir da tela principal ou detalhe, promovendo obras de planilha. */
    suspend fun atualizarDadosObra(obra: ObraEntity, dados: DadosNovaObra): ObraEntity {
        predioDe(obra)?.let { return atualizarDadosApartamento(obra, it, dados) }
        require(dados.nome.isNotBlank()) { "Informe o FO, o cliente ou o dono da obra." }
        require(dados.espessura.isEmpty() || dados.espessura in RegrasObraNova.ESPESSURAS)
        val agora = RegrasLocal.agoraIsoUtc()
        val mudouCoord = dados.coordenada.trim() != obra.localizacaoLink.orEmpty().trim()
        val resCoord = if (mudouCoord && dados.coordenada.isNotBlank()) bridge.interpretarCoordenadas(dados.coordenada) else null
        fun limpo(s: String) = s.trim().take(200)
        val temApartamentos = db.obraDao().listarApartamentosDoPredio(obra.id).isNotEmpty()

        val atualizada = obra.copy(
            nome = dados.nome.take(200),
            fo = RegrasObraNova.limparFo(dados.fo, dados.rotuloCodigo),
            cliente = limpo(dados.cliente),
            telefone = limpo(dados.telefone),
            material = limpo(dados.material),
            espessura = dados.espessura,
            morada = limpo(dados.morada),
            dataVisita = dados.dataVisita,
            tecnico = limpo(dados.tecnico),
            pormenores = dados.observacoes.trim().take(2000),
            tipo = if (dados.ehPredio || temApartamentos) "predio" else "obra",
            orc = limpo(dados.orc),
            donoDaObra = limpo(dados.donoDaObra),
            telefoneDono = limpo(dados.telefoneDono),
            frentes = RegrasObraNova.ajustarFrentes(dados.frentes),
            estado = if (obra.soPlanilha && obra.estado == "preparada") "em_obra" else obra.estado,
            soPlanilha = false,
            localizacaoLink = when {
                !mudouCoord -> obra.localizacaoLink
                dados.coordenada.isBlank() -> null
                else -> resCoord?.linkCanonico ?: resCoord?.linkCurtoPendente
            },
            localizacaoLat = if (!mudouCoord) obra.localizacaoLat else if (dados.coordenada.isBlank()) null else resCoord?.lat,
            localizacaoLon = if (!mudouCoord) obra.localizacaoLon else if (dados.coordenada.isBlank()) null else resCoord?.lng,
            localizacaoAviso = if (!mudouCoord) obra.localizacaoAviso else resCoord?.aviso,
            editadaAposConclusaoEm = if (obra.estado == "concluida") agora else obra.editadaAposConclusaoEm,
            atualizadoEm = agora,
            versao = obra.versao + 1L,
        )
        return gravarSobreAtual(obra, atualizada)
    }

    /** A obra pode ter mudado (outro aparelho) com o formulário aberto: grava só o que a pessoa mudou. */
    private suspend fun gravarSobreAtual(aberta: ObraEntity, editada: ObraEntity): ObraEntity {
        val nova = db.withTransaction {
            val atual = db.obraDao().buscarPorId(aberta.id)
            (if (atual == null) editada else JuncaoDrive.sobreAtual(aberta, editada, atual)).also { db.obraDao().salvar(it) }
        }
        SincronizadorDrive.agendarAgora(context)
        return nova
    }

    private suspend fun predioDe(obra: ObraEntity): ObraEntity? = obra.predioId?.let { db.obraDao().buscarPorId(it) }

    /** O que ficar igual ao prédio grava-se vazio, para o apartamento continuar a segui-lo. */
    private suspend fun atualizarDadosApartamento(apto: ObraEntity, predio: ObraEntity, dados: DadosNovaObra): ObraEntity {
        val irmaos = db.obraDao().listarApartamentosDoPredio(predio.id).filter { it.id != apto.id && it.excluidoEm == null }
        val nome = RegrasPredio.validarNomes(listOf(dados.nome), irmaos.map { it.nome }).single()
        fun p(novo: String, doPredio: String) = RegrasPredio.valorProprio(novo, doPredio).take(200)
        val espessura = p(dados.espessura, predio.espessura)
        require(espessura.isEmpty() || espessura == apto.espessura || espessura in RegrasObraNova.ESPESSURAS)
        val mostrado = RegrasPredio.obraEfetiva(apto, predio)
        val coord = dados.coordenada.trim()
        val mudouCoord = coord != mostrado.localizacaoLink.orEmpty().trim()
        // Limpar a localização, ou pôr a do prédio, é voltar à do prédio.
        val propria = coord.isNotEmpty() && coord != predio.localizacaoLink.orEmpty().trim()
        val res = if (mudouCoord && propria) bridge.interpretarCoordenadas(coord) else null
        val agora = RegrasLocal.agoraIsoUtc()
        val atualizada = apto.copy(
            nome = nome,
            fo = RegrasObraNova.limparFo(p(dados.fo, predio.fo), dados.rotuloCodigo),
            cliente = p(dados.cliente, predio.cliente),
            telefone = p(dados.telefone, predio.telefone),
            material = p(dados.material, predio.material),
            espessura = espessura,
            morada = p(dados.morada, predio.morada),
            dataVisita = p(dados.dataVisita, predio.dataVisita),
            tecnico = p(dados.tecnico, predio.tecnico),
            pormenores = RegrasPredio.valorProprio(dados.observacoes, predio.pormenores).take(2000),
            orc = p(dados.orc, predio.orc),
            donoDaObra = p(dados.donoDaObra, predio.donoDaObra),
            telefoneDono = p(dados.telefoneDono, predio.telefoneDono),
            frentes = p(dados.frentes, predio.frentes).let { if (it.isEmpty()) "" else p(RegrasObraNova.ajustarFrentes(it), predio.frentes) },
            localizacaoLink = if (!mudouCoord) apto.localizacaoLink else res?.linkCanonico ?: res?.linkCurtoPendente,
            localizacaoLat = if (!mudouCoord) apto.localizacaoLat else res?.lat,
            localizacaoLon = if (!mudouCoord) apto.localizacaoLon else res?.lng,
            localizacaoAviso = if (!mudouCoord) apto.localizacaoAviso else res?.aviso,
            editadaAposConclusaoEm = if (apto.estado == "concluida") agora else apto.editadaAposConclusaoEm,
            atualizadoEm = agora,
            versao = apto.versao + 1L,
        )
        return gravarSobreAtual(apto, atualizada)
    }

    suspend fun atualizarLocalizacao(obra: ObraEntity, entrada: String): ObraEntity {
        val res = bridge.interpretarCoordenadas(entrada)
        val agora = RegrasLocal.agoraIsoUtc()
        val atualizada = obra.copy(
            soPlanilha = false,
            localizacaoLink = res.linkCanonico ?: res.linkCurtoPendente ?: obra.localizacaoLink,
            localizacaoLat = res.lat ?: obra.localizacaoLat,
            localizacaoLon = res.lng ?: obra.localizacaoLon,
            localizacaoAviso = res.aviso,
            atualizadoEm = agora,
            versao = obra.versao + 1,
        )
        return gravarSobreAtual(obra, atualizada)
    }

    suspend fun atualizarLocalizacaoGps(obra: ObraEntity, lat: Double, lng: Double): ObraEntity {
        val link = bridge.gerarLinkCanonico(lat, lng)
        val aviso = RegrasLocal.validarCoordenadaPortugalOuSinal(lat, lng)
        val agora = RegrasLocal.agoraIsoUtc()
        val atualizada = obra.copy(
            soPlanilha = false,
            localizacaoLink = link,
            localizacaoLat = lat,
            localizacaoLon = lng,
            localizacaoAviso = aviso,
            atualizadoEm = agora,
            versao = obra.versao + 1,
        )
        return gravarSobreAtual(obra, atualizada)
    }

    suspend fun limparLocalizacao(obra: ObraEntity): ObraEntity {
        val agora = RegrasLocal.agoraIsoUtc()
        val atualizada = obra.copy(
            soPlanilha = false,
            localizacaoLink = null,
            localizacaoLat = null,
            localizacaoLon = null,
            localizacaoAviso = null,
            atualizadoEm = agora,
            versao = obra.versao + 1,
        )
        return gravarSobreAtual(obra, atualizada)
    }

    /**
     * Registra uma foto capturada com `fd.sync()`, transcodificação JPEG -> JXL sem perda
     * (quando habilitada) e geração de miniatura 512 px.
     */
    suspend fun registrarFotoJpeg(
        obraId: String,
        contexto: String,
        arquivoJpegTemp: File,
        usarJxl: Boolean,
        legendaJson: String = "",
        equipamentoId: String? = null,
    ): FotoEntity = withContext(Dispatchers.IO) {
        val atuais = db.obraDao().contarFotosContexto(obraId, contexto)
        if (contexto == "desenho_tecnico" && atuais >= 3) error("Limite de 3 desenhos técnicos por obra.")
        if (contexto == "obra" && !bridge.podeAdicionarFotoObra(atuais)) {
            error("Limite máximo de fotos atingido para esta obra.")
        }

        val fotoId = bridge.novoId()
        val dirObra = File(dirMidia, obraId).apply { mkdirs() }
        val dirThumbs = File(dirObra, "_thumbnails").apply { mkdirs() }
        val thumbFile = File(dirThumbs, "$fotoId.jpg")
        runCatching { bridge.gerarMiniaturaJpeg(arquivoJpegTemp, thumbFile, 360) }

        val agora = RegrasLocal.agoraIsoUtc()
        val foto = if (usarJxl) {
            val destinoJxl = File(dirObra, "foto_$fotoId.jxl")
            val res = bridge.converterJpegParaJxl(arquivoJpegTemp, destinoJxl)
            if (res.formato == "jpg") {
                val destinoJpg = File(dirObra, "foto_$fotoId.jpg")
                destinoJxl.renameTo(destinoJpg)
            }
            val finalFile = File(dirObra, "foto_$fotoId.${res.formato}")
            arquivoJpegTemp.delete()
            FotoEntity(
                id = fotoId,
                obraId = obraId,
                apartamentoId = null,
                contexto = contexto,
                caminhoLocal = finalFile.absolutePath,
                caminhoMiniatura = thumbFile.takeIf { it.exists() }?.absolutePath,
                formato = res.formato,
                sha256 = res.sha256,
                md5 = res.md5,
                bytes = res.bytesJxl,
                bytesOriginal = res.bytesOriginal,
                estadoEnvio = "PREPARADO",
                capturadaEm = agora,
                atualizadoEm = agora,
                excluidoEm = null,
            )
        } else {
            val destinoJpg = File(dirObra, "foto_$fotoId.jpg")
            FileOutputStream(destinoJpg).use { fos ->
                arquivoJpegTemp.inputStream().use { it.copyTo(fos) }
                fos.fd.sync()
            }
            val bytes = destinoJpg.readBytes()
            arquivoJpegTemp.delete()
            FotoEntity(
                id = fotoId,
                obraId = obraId,
                apartamentoId = null,
                contexto = contexto,
                caminhoLocal = destinoJpg.absolutePath,
                caminhoMiniatura = thumbFile.takeIf { it.exists() }?.absolutePath,
                formato = "jpg",
                sha256 = RegrasLocal.hashHex(bytes, "SHA-256"),
                md5 = RegrasLocal.hashHex(bytes, "MD5"),
                bytes = bytes.size.toLong(),
                bytesOriginal = bytes.size.toLong(),
                estadoEnvio = "PREPARADO",
                capturadaEm = agora,
                atualizadoEm = agora,
                excluidoEm = null,
            )
        }
        val comLegenda = foto.copy(legendaJson = legendaJson, equipamentoId = equipamentoId)
        db.obraDao().salvarFoto(comLegenda)
        materializarSePlanilha(obraId)
        db.obraDao().anotarMedicao(obraId, comLegenda.capturadaEm)
        SincronizadorDrive.agendarAgora(context)
        comLegenda
    }

    suspend fun anexarVideoAcessoComprimido(
        obraId: String,
        origemUri: Uri,
        mutarAudio: Boolean,
        aoProgresso: (Int) -> Unit,
    ): VideoAcessoEntity {
        val videoId = bridge.novoId()
        val dirObra = File(dirMidia, obraId).apply { mkdirs() }
        val destino = File(dirObra, "acesso_$videoId.mp4")

        val comprimido = runCatching {
            VideoAcessoCompressor.comprimirVideo(context, origemUri, destino, mutarAudio, aoProgresso)
            true
        }.getOrElse {
            withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(origemUri)?.use { input ->
                    FileOutputStream(destino).use { out ->
                        input.copyTo(out)
                        out.fd.sync()
                    }
                }
            }
            false
        }

        val bytes = withContext(Dispatchers.IO) { destino.readBytes() }
        val agora = RegrasLocal.agoraIsoUtc()
        val entidade = VideoAcessoEntity(
            id = videoId,
            obraId = obraId,
            caminhoLocal = destino.absolutePath,
            sha256 = RegrasLocal.hashHex(bytes, "SHA-256"),
            bytes = bytes.size.toLong(),
            comprimido = comprimido,
            audioMutado = mutarAudio,
            estadoEnvio = "PREPARADO",
            criadoEm = agora,
            atualizadoEm = agora,
            excluidoEm = null,
        )
        db.obraDao().salvarVideo(entidade)
        materializarSePlanilha(obraId)
        db.obraDao().anotarMedicao(obraId, entidade.criadoEm)
        SincronizadorDrive.agendarAgora(context)
        return entidade
    }

    /** Regista e comprime um vídeo gravado diretamente pela câmera do aplicativo. */
    suspend fun registrarVideoCamera(
        obraId: String,
        arquivoMp4Temp: File,
        mutarAudio: Boolean,
        aoProgresso: (Int) -> Unit = {},
    ): VideoAcessoEntity {
        return try {
            anexarVideoAcessoComprimido(
                obraId = obraId,
                origemUri = android.net.Uri.fromFile(arquivoMp4Temp),
                mutarAudio = mutarAudio,
                aoProgresso = aoProgresso,
            )
        } finally {
            arquivoMp4Temp.delete()
        }
    }

    suspend fun adicionarNota(
        obraId: String,
        tipo: String,
        texto: String,
        comoAcessoPonteiro: Boolean,
    ): String {
        val agora = RegrasLocal.agoraIsoUtc()
        val id = bridge.novoId()
        val proximaOrdem = (db.obraDao().listarNotasDaObra(obraId).maxOfOrNull { it.ordem } ?: -1) + 1
        val nota = if (comoAcessoPonteiro) {
            RegrasLocal.criarNotaAcessoPonteiro(id, obraId, texto, agora).copy(ordem = proximaOrdem)
        } else {
            NotaEntity(
                id = id,
                obraId = obraId,
                tipo = tipo,
                origem = "obra",
                texto = texto.trim(),
                desenhoCaminhoPng = null,
                desenhoQuadriculado = false,
                historicoJson = "[]",
                criadaEm = agora,
                atualizadoEm = agora,
                versao = 1L,
                excluidoEm = null,
                ordem = proximaOrdem,
            )
        }
        db.obraDao().salvarNota(nota)
        materializarSePlanilha(obraId)
        SincronizadorDrive.agendarAgora(context)
        return id
    }

    /** Reordena as notas ativas da obra pela ordem arrastada e agenda sincronia. */
    suspend fun reordenarNotas(obraId: String, notaIdsOrdenadas: List<String>) {
        val atuais = db.obraDao().listarNotasDaObra(obraId).associateBy { it.id }
        val agora = RegrasLocal.agoraIsoUtc()
        var alterou = false
        notaIdsOrdenadas.forEachIndexed { idx, id ->
            val nota = atuais[id] ?: return@forEachIndexed
            if (nota.ordem != idx) {
                db.obraDao().salvarNota(
                    nota.copy(
                        ordem = idx,
                        atualizadoEm = agora,
                        versao = nota.versao + 1L,
                    )
                )
                alterou = true
            }
        }
        if (alterou) {
            materializarSePlanilha(obraId)
            SincronizadorDrive.agendarAgora(context)
        }
    }

    /** Edita o texto de uma nota existente mantendo criação e incrementando versão. */
    suspend fun editarNota(notaId: String, novoTexto: String) {
        val atual = db.obraDao().buscarNota(notaId) ?: return
        val limpo = novoTexto.trim().take(TextoRico.MAX_GUARDADO)
        if (limpo.isEmpty() || limpo == atual.texto) return
        db.obraDao().salvarNota(
            atual.copy(
                texto = limpo,
                atualizadoEm = RegrasLocal.agoraIsoUtc(),
                versao = atual.versao + 1L,
            )
        )
        materializarSePlanilha(atual.obraId)
        SincronizadorDrive.agendarAgora(context)
    }

    /** Cria a nota de uma gravação já escrita no aparelho; arquivo vazio não vira nota. */
    suspend fun salvarNotaMidia(obraId: String, tipo: String, titulo: String, arquivo: File) {
        if (!arquivo.isFile || arquivo.length() == 0L) return
        val agora = RegrasLocal.agoraIsoUtc()
        db.obraDao().salvarNota(
            NotaEntity(
                id = bridge.novoId(),
                obraId = obraId,
                tipo = tipo,
                origem = "obra",
                texto = titulo.trim().take(200),
                desenhoCaminhoPng = null,
                desenhoQuadriculado = false,
                historicoJson = "[]",
                criadaEm = agora,
                atualizadoEm = agora,
                versao = 1L,
                excluidoEm = null,
                midiaCaminho = arquivo.absolutePath,
            )
        )
        materializarSePlanilha(obraId)
        SincronizadorDrive.agendarAgora(context)
    }

    suspend fun salvarNotaDesenho(
        obraId: String,
        titulo: String,
        pngBytes: ByteArray,
        quadriculado: Boolean,
    ) = withContext(Dispatchers.IO) {
        val id = bridge.novoId()
        val dirDesenhos = File(File(dirMidia, obraId), "desenhos").apply { mkdirs() }
        val arq = File(dirDesenhos, "desenho_$id.png")
        FileOutputStream(arq).use {
            it.write(pngBytes)
            it.fd.sync()
        }
        val agora = RegrasLocal.agoraIsoUtc()
        db.obraDao().salvarNota(
            NotaEntity(
                id = id,
                obraId = obraId,
                tipo = "desenho",
                origem = "obra",
                texto = titulo.trim().ifEmpty { "Desenho da obra" },
                desenhoCaminhoPng = arq.absolutePath,
                desenhoQuadriculado = quadriculado,
                historicoJson = "[]",
                criadaEm = agora,
                atualizadoEm = agora,
                versao = 1L,
                excluidoEm = null,
            )
        )
        materializarSePlanilha(obraId)
        db.obraDao().anotarMedicao(obraId, agora)
        SincronizadorDrive.agendarAgora(context)
    }

    /** As 3 versões anteriores ficam ao lado do arquivo (.v1 é a mais recente). Cópia: o original só sai na troca. */
    private fun guardarVersaoAnterior(arq: File) {
        if (!arq.isFile) return
        fun v(n: Int) = File("${arq.path}.v$n")
        for (n in 2 downTo 1) if (v(n).isFile) v(n).copyTo(v(n + 1), overwrite = true)
        arq.copyTo(v(1), overwrite = true)
    }

    /** Atualiza o desenho e o título de uma nota de desenho existente, gravando o PNG com fsync. */
    suspend fun editarNotaDesenho(
        nota: NotaEntity,
        titulo: String,
        pngBytes: ByteArray,
        quadriculado: Boolean,
    ) = withContext(Dispatchers.IO) {
        // A linha de agora, não a de quando o editor abriu: a sincronização pode tê-la mudado entretanto.
        val atual = db.obraDao().buscarNota(nota.id) ?: nota
        val arq = atual.desenhoCaminhoPng?.let(::File) ?: run {
            val dirDesenhos = File(File(dirMidia, atual.obraId), "desenhos").apply { mkdirs() }
            File(dirDesenhos, "desenho_${atual.id}.png")
        }
        arq.parentFile?.mkdirs()
        val novo = File(arq.path + ".tmp")
        FileOutputStream(novo).use {
            it.write(pngBytes)
            it.fd.sync()
        }
        guardarVersaoAnterior(arq)
        java.nio.file.Files.move(novo.toPath(), arq.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        val agora = RegrasLocal.agoraIsoUtc()
        db.obraDao().salvarNota(
            atual.copy(
                texto = titulo.trim().ifEmpty { atual.texto },
                desenhoCaminhoPng = arq.absolutePath,
                desenhoQuadriculado = quadriculado,
                atualizadoEm = agora,
                versao = atual.versao + 1L,
                driveMidiaFileId = "",
            )
        )
        materializarSePlanilha(nota.obraId)
        SincronizadorDrive.agendarAgora(context)
    }

    /**
     * Copia o PDF digitalizado para a obra e só depois o regista. Devolve o id do documento.
     * [tipo] "project" = projeto em obra; [equipamentoId] = digitalizado no próprio equipamento.
     */
    suspend fun guardarDocumento(obraId: String, origem: Uri, tipo: String = "", equipamentoId: String? = null): String = withContext(Dispatchers.IO) {
        val id = bridge.novoId()
        val dir = File(File(dirMidia, obraId), "documentos").apply { mkdirs() }
        val destino = File(dir, "doc_$id.pdf")
        val resumo = java.security.MessageDigest.getInstance("SHA-256")
        checkNotNull(context.contentResolver.openInputStream(origem)) { "PDF ilegível." }.use { entrada ->
            java.io.FileOutputStream(destino).use { saida ->
                val bloco = ByteArray(64 * 1024)
                while (true) {
                    val n = entrada.read(bloco)
                    if (n < 0) break
                    saida.write(bloco, 0, n)
                    resumo.update(bloco, 0, n)
                }
                saida.fd.sync()
            }
        }
        check(destino.length() > 0) { "PDF vazio." }
        val sha = resumo.digest().joinToString("") { "%02x".format(it) }
        val agora = RegrasLocal.agoraIsoUtc()
        db.documentoDao().salvar(
            DocumentoEntity(id, obraId, destino.absolutePath, sha, destino.length(), agora, tipo = tipo, equipamentoId = equipamentoId),
        )
        tocarObra(obraId, agora)
        materializarSePlanilha(obraId)
        SincronizadorDrive.agendarAgora(context)
        id
    }

    /** Documentos digitalizados com o formulário de um equipamento novo aberto passam a ser dele. */
    private suspend fun vincularDocumentos(obraId: String, ids: List<String>, equipamentoId: String) {
        if (ids.isEmpty()) return
        val docs = db.documentoDao().listarDaObra(obraId).associateBy { it.id }
        for (id in ids) {
            val d = docs[id] ?: continue
            if (d.equipamentoId == null) db.documentoDao().salvar(d.copy(equipamentoId = equipamentoId))
        }
        tocarObra(obraId, RegrasLocal.agoraIsoUtc())
    }

    /** Sobe a versão da obra para o job.json ser enviado de novo (documentos não têm versão própria). */
    private suspend fun tocarObra(obraId: String, agora: String) {
        db.obraDao().buscarPorId(obraId)?.let { obra ->
            db.obraDao().salvar(obra.copy(atualizadoEm = agora, versao = obra.versao + 1L))
        }
    }

    suspend fun salvarEquipamento(
        obraId: String,
        categoriaId: String,
        rotulo: String,
        marca: String,
        modelo: String,
        medidaCorte: String,
        fornecido: Boolean,
        observacao: String,
        instalacao: String = "",
        referencia: String = "",
        notaId: String? = null,
        fotoIds: List<String> = emptyList(),
        docIds: List<String> = emptyList(),
    ): String {
        val agora = RegrasLocal.agoraIsoUtc()
        val eq = EquipamentoEntity(
            id = bridge.novoId(),
            obraId = obraId,
            apartamentoId = null,
            categoriaId = categoriaId,
            rotulo = rotulo,
            marca = marca.trim(),
            modelo = modelo.trim(),
            referencia = referencia.trim(),
            origem = if (fornecido) "fornecido" else "cliente",
            medidaCorteCm = bridge.normalizarMedidaCm(medidaCorte),
            observacao = observacao.trim(),
            criadoEm = agora,
            atualizadoEm = agora,
            versao = 1L,
            excluidoEm = null,
            instalacao = instalacao.takeIf { it in RegrasObraNova.INSTALACOES }.orEmpty(),
            notaId = notaId,
        )
        db.obraDao().salvarEquipamento(eq)
        // Fotos tiradas com o formulário aberto: passam a pertencer a este equipamento.
        for (fid in fotoIds) {
            val foto = db.obraDao().buscarFoto(fid) ?: continue
            if (foto.obraId == obraId && foto.equipamentoId == null) {
                db.obraDao().salvarFoto(foto.copy(equipamentoId = eq.id, atualizadoEm = agora))
            }
        }
        vincularDocumentos(obraId, docIds, eq.id)
        if (categoriaId == "tomada-bancada") {
            garantirTomadaSelecionadaECategoria(obraId, agora)
        }
        materializarSePlanilha(obraId)
        SincronizadorDrive.agendarAgora(context)
        return eq.id
    }

    /** Atualiza um equipamento já salvo preservando ID e criação, incrementando versão e timestamp. */
    suspend fun atualizarEquipamento(
        existente: EquipamentoEntity,
        categoriaId: String,
        rotulo: String,
        marca: String,
        modelo: String,
        medidaCorte: String,
        fornecido: Boolean,
        observacao: String,
        instalacao: String = "",
        referencia: String = "",
        notaId: String? = existente.notaId,
    ) {
        val agora = RegrasLocal.agoraIsoUtc()
        val editado = existente.copy(
            categoriaId = categoriaId,
            rotulo = rotulo,
            marca = marca.trim(),
            modelo = modelo.trim(),
            referencia = referencia.trim(),
            origem = if (fornecido) "fornecido" else "cliente",
            medidaCorteCm = bridge.normalizarMedidaCm(medidaCorte),
            observacao = observacao.trim(),
            instalacao = instalacao.takeIf { it in RegrasObraNova.INSTALACOES || it == existente.instalacao }.orEmpty(),
            notaId = notaId,
            atualizadoEm = agora,
            versao = existente.versao + 1L,
        )
        // Chegou uma mudança do outro aparelho com o formulário aberto: junta as duas.
        val atual = db.obraDao().buscarEquipamento(existente.id)
        db.obraDao().salvarEquipamento(
            if (atual == null || atual.versao == existente.versao) {
                editado.copy(sincronizadaVersao = atual?.sincronizadaVersao ?: existente.sincronizadaVersao, baseJson = atual?.baseJson ?: existente.baseJson)
            } else {
                JuncaoDrive.juntarEquipamento(JuncaoDrive.baseDoEquipamento(existente), editado, atual)
                    .copy(versao = atual.versao + 1L, sincronizadaVersao = atual.sincronizadaVersao, baseJson = atual.baseJson)
            },
        )
        if (categoriaId == "tomada-bancada") {
            garantirTomadaSelecionadaECategoria(existente.obraId, agora)
        }
        materializarSePlanilha(existente.obraId)
        SincronizadorDrive.agendarAgora(context)
    }

    /**
     * Exclui o equipamento da obra. Fica só uma marca de exclusão (assim a sincronização não o traz
     * de volta) e as fotos dele continuam na galeria, soltas: nenhuma foto se perde.
     */
    suspend fun excluirEquipamento(equipamento: EquipamentoEntity) {
        val agora = RegrasLocal.agoraIsoUtc()
        db.obraDao().salvarEquipamento(
            equipamento.copy(excluidoEm = agora, atualizadoEm = agora, versao = equipamento.versao + 1L),
        )
        db.obraDao().listarFotosDaObra(equipamento.obraId)
            .filter { it.equipamentoId == equipamento.id }
            .forEach { db.obraDao().salvarFoto(it.copy(equipamentoId = null, atualizadoEm = agora)) }
        db.obraDao().buscarPorId(equipamento.obraId)?.let { obra ->
            db.obraDao().salvar(obra.copy(atualizadoEm = agora, versao = obra.versao + 1L))
        }
        materializarSePlanilha(equipamento.obraId)
        SincronizadorDrive.agendarAgora(context)
    }

    private suspend fun garantirTomadaSelecionadaECategoria(obraId: String, agora: String) {
        val cat = db.categoriaDao().buscar("tomada-bancada")
        if (cat == null) {
            val padrao = bridge.categoriasIniciais(agora).firstOrNull { it.id == "tomada-bancada" }
                ?: RegrasLocal.categoriasIniciaisFallback(agora).first { it.id == "tomada-bancada" }
            db.categoriaDao().salvar(padrao)
        } else if (cat.excluidoEm != null) {
            db.categoriaDao().salvar(cat.copy(excluidoEm = null, atualizadoEm = agora, versao = cat.versao + 1))
        }
        val obra = db.obraDao().buscarPorId(obraId) ?: return
        val vale = predioDe(obra)?.let { RegrasPredio.obraEfetiva(obra, it) } ?: obra
        val atual = ItensObra(vale.itensJson).resposta("tomada-bancada")
        if (atual.tem != true) responderItem(obraId, "tomada-bancada", atual.copy(tem = true))
    }

    /** Grava a resposta de um item do checklist. */
    suspend fun responderItem(obraId: String, itemId: String, resposta: Resposta) {
        val obra = db.obraDao().buscarPorId(obraId) ?: return
        // No apartamento, responder o mesmo que o prédio volta a segui-lo.
        val propria = predioDe(obra)?.let { RegrasPredio.respostaPropria(resposta, ItensObra(it.itensJson).resposta(itemId)) } ?: resposta
        val json = ItensObra(obra.itensJson).responder(itemId, propria)
        if (json == obra.itensJson) return
        db.obraDao().salvar(
            obra.copy(itensJson = json, soPlanilha = false, atualizadoEm = RegrasLocal.agoraIsoUtc(), versao = obra.versao + 1)
        )
        SincronizadorDrive.agendarAgora(context)
    }

    suspend fun adicionarItem(rotulo: String, grupo: String, tipo: String) {
        val nome = rotulo.trim().take(80)
        if (nome.isEmpty()) return
        db.itemChecklistDao().salvar(
            ItemChecklistEntity("item-${bridge.novoId()}", nome, grupo, tipo, false, 99, null)
        )
    }

    /** `nomeAtual` é o que a tela mostrava: sem mudança, o item de fábrica continua traduzido. */
    suspend fun editarItem(id: String, nomeAtual: String, rotulo: String, grupo: String) {
        val item = db.itemChecklistDao().buscar(id) ?: return
        val nome = rotulo.trim().take(80)
        if (nome.isEmpty()) return
        db.itemChecklistDao().salvar(
            item.copy(rotulo = if (nome == nomeAtual) item.rotulo else nome, grupo = grupo)
        )
    }

    /** Exclusão lógica: as respostas das obras não são apagadas. */
    suspend fun excluirItem(id: String) {
        val item = db.itemChecklistDao().buscar(id) ?: return
        db.itemChecklistDao().salvar(item.copy(excluidoEm = RegrasLocal.agoraIsoUtc()))
    }

    suspend fun restaurarItensPadrao() {
        for (padrao in itensDeFabrica()) {
            val atual = db.itemChecklistDao().buscar(padrao.id)
            db.itemChecklistDao().salvar(atual?.copy(excluidoEm = padrao.excluidoEm?.let { atual.excluidoEm }) ?: padrao)
        }
    }

    suspend fun atualizarModeloEquipamento(equipamentoId: String, modelo: String) {
        val eq = db.obraDao().buscarEquipamento(equipamentoId) ?: return
        db.obraDao().salvarEquipamento(
            eq.copy(modelo = modelo.trim(), atualizadoEm = RegrasLocal.agoraIsoUtc(), versao = eq.versao + 1)
        )
    }

    suspend fun adicionarCategoria(rotulo: String, grupo: String) {
        val agora = RegrasLocal.agoraIsoUtc()
        db.categoriaDao().salvar(
            CategoriaEquipamentoEntity(
                id = "cat-${bridge.novoId()}",
                rotulo = rotulo.trim(),
                grupo = grupo.trim().ifEmpty { "Outros" },
                padraoFabrica = false,
                ordem = 99,
                criadoEm = agora,
                atualizadoEm = agora,
                versao = 1L,
                excluidoEm = null,
            )
        )
    }

    suspend fun editarCategoria(id: String, novoRotulo: String, novoGrupo: String) {
        val atual = db.categoriaDao().buscar(id) ?: return
        db.categoriaDao().salvar(
            atual.copy(
                rotulo = novoRotulo.trim(),
                grupo = novoGrupo.trim().ifEmpty { "Outros" },
                atualizadoEm = RegrasLocal.agoraIsoUtc(),
                versao = atual.versao + 1,
            )
        )
    }

    suspend fun excluirCategoria(id: String) {
        val atual = db.categoriaDao().buscar(id) ?: return
        val agora = RegrasLocal.agoraIsoUtc()
        db.categoriaDao().salvar(
            atual.copy(
                excluidoEm = agora,
                atualizadoEm = agora,
                versao = atual.versao + 1,
            )
        )
    }

    suspend fun restaurarCategoriasPadrao() {
        val agora = RegrasLocal.agoraIsoUtc()
        db.categoriaDao().salvarTodas(bridge.categoriasIniciais(agora))
    }

    /** Cria vários apartamentos de uma vez; lança `ErroPredio` sem criar nenhum se um nome não servir. */
    suspend fun adicionarApartamentos(predioId: String, nomes: List<String>): List<ObraEntity> {
        val dao = db.obraDao()
        val predio = requireNotNull(dao.buscarPorId(predioId)?.takeIf { it.excluidoEm == null && it.tipo == "predio" && it.predioId == null }) {
            "Esta obra não é um prédio."
        }
        val existentes = dao.listarApartamentosDoPredio(predioId).filter { it.excluidoEm == null }.map { it.nome }
        val validos = RegrasPredio.validarNomes(nomes, existentes)
        // Prédio que só existia na planilha passa a ser obra de verdade: é na pasta dele que ficam os apartamentos.
        materializarSePlanilha(predio.id)
        val novos = db.withTransaction { validos.map { novoApartamento(bridge.novoId(), predioId, it).also { a -> dao.salvar(a) } } }
        SincronizadorDrive.agendarAgora(context)
        return novos
    }

    /** Apartamento novo: uma obra sem nada próprio, ou seja, toda igual ao prédio. */
    private fun novoApartamento(id: String, predioId: String, nome: String, criadoEm: String = RegrasLocal.agoraIsoUtc()) = ObraEntity(
        id = id, nome = nome, fo = "", cliente = "", telefone = "", contato = "", material = "", espessura = "", morada = "",
        dataVisita = "", tecnico = "", pormenores = "", tipo = "obra", estado = "em_obra", localizacaoLink = null, localizacaoLat = null,
        localizacaoLon = null, localizacaoAviso = null, conferenciaRegua = null, conferenciaCentros = null, conferenciaRtForra = null,
        conferenciaEquipamentos = null, conferenciaAcesso = null, conferenciaSolicitar = null, predioModoEquipamentos = "apartamento",
        editadaAposConclusaoEm = null, concluidaEm = null, criadoEm = criadoEm, atualizadoEm = criadoEm, versao = 1L, excluidoEm = null,
        cicloEm = criadoEm, origem = "android", predioId = predioId,
    )

    /** Até à 0.20 o apartamento era só um nome guardado no prédio: vira obra completa. Pode correr sempre. */
    suspend fun converterApartamentosAntigos() {
        val dao = db.obraDao()
        for (a in dao.listarApartamentosAntigos()) {
            db.withTransaction {
                if (dao.buscarPorId(a.id) == null) dao.salvar(novoApartamento(a.id, a.obraId, a.nome, a.criadoEm))
                // Só depois de existir a obra é que a linha antiga sai de cena (fica marcada, não apagada).
                dao.salvarApartamento(a.copy(excluidoEm = RegrasLocal.agoraIsoUtc()))
            }
        }
    }

    /** Igual ao prédio, diferente (devolve o id da cópia própria, para editar) ou sem o equipamento. */
    suspend fun marcarEquipamentoNoApartamento(aptoId: String, equipamentoId: String, modo: EquipamentoNoApartamento): String? {
        val dao = db.obraDao()
        val apto = dao.buscarPorId(aptoId) ?: return null
        val original = dao.buscarEquipamento(equipamentoId)?.takeIf { it.excluidoEm == null && it.obraId == apto.predioId } ?: return null
        val proprio = dao.listarEquipamentosDaObra(aptoId).firstOrNull { it.substituiId == equipamentoId }
        val agora = RegrasLocal.agoraIsoUtc()
        val ocultos = RegrasPredio.ocultos(apto).filter { it != equipamentoId } +
            if (modo == EquipamentoNoApartamento.SEM_ELE) listOf(equipamentoId) else emptyList()
        if (modo != EquipamentoNoApartamento.DIFERENTE) proprio?.let { excluirEquipamento(it) }
        val copia = if (modo == EquipamentoNoApartamento.DIFERENTE && proprio == null) {
            // Fotos e nota são do equipamento do prédio; o deste apartamento terá as suas.
            original.copy(
                id = bridge.novoId(), obraId = aptoId, substituiId = equipamentoId, notaId = null,
                criadoEm = agora, atualizadoEm = agora, versao = 1L, sincronizadaVersao = 0L,
            ).also { dao.salvarEquipamento(it) }
        } else {
            proprio
        }
        // Lê de novo: excluir o próprio já subiu a versão da obra.
        dao.buscarPorId(aptoId)?.let {
            dao.salvar(it.copy(equipamentosOcultosJson = org.json.JSONArray(ocultos).toString(), atualizadoEm = agora, versao = it.versao + 1L))
        }
        SincronizadorDrive.agendarAgora(context)
        return copia?.id.takeIf { modo == EquipamentoNoApartamento.DIFERENTE }
    }

    suspend fun atualizarLegenda(fotoId: String, legenda: Legenda) {
        val foto = db.obraDao().buscarFoto(fotoId) ?: return
        val json = legenda.gravarSobre(foto.legendaJson)
        if (json != foto.legendaJson) {
            db.obraDao().salvarFoto(foto.copy(legendaJson = json, atualizadoEm = RegrasLocal.agoraIsoUtc()))
        }
    }

    /** Fotos são excluídas diretamente sem passar pela Lixeira. */
    suspend fun moverFotoParaLixeira(foto: FotoEntity, @Suppress("UNUSED_PARAMETER") obraNome: String) {
        withContext(Dispatchers.IO) {
            runCatching { File(foto.caminhoLocal).delete() }
            foto.caminhoMiniatura?.let { runCatching { File(it).delete() } }
        }
        val agora = RegrasLocal.agoraIsoUtc()
        if (foto.driveFileId.isNotBlank()) {
            db.exclusaoDriveDao().inserir(
                ExclusaoDriveEntity(
                    id = UUID.randomUUID().toString(),
                    driveFileId = foto.driveFileId,
                    obraId = null,
                    criadoEm = agora,
                )
            )
        }
        // Fica só a marca de excluída: sem ela, a foto voltava dos outros aparelhos.
        db.obraDao().salvarFoto(foto.copy(excluidoEm = agora, atualizadoEm = agora))
        tocarObra(foto.obraId, agora)
        SincronizadorDrive.agendarAgora(context)
    }

    /** Notas são excluídas diretamente sem passar pela Lixeira. */
    suspend fun moverNotaParaLixeira(notaId: String, @Suppress("UNUSED_PARAMETER") obraNome: String) {
        val atual = db.obraDao().buscarNota(notaId) ?: return
        withContext(Dispatchers.IO) {
            atual.midiaCaminho?.takeIf { it.isNotBlank() }?.let { runCatching { File(it).delete() } }
        }
        val agora = RegrasLocal.agoraIsoUtc()
        if (atual.driveMidiaFileId.isNotBlank()) {
            db.exclusaoDriveDao().inserir(
                ExclusaoDriveEntity(
                    id = UUID.randomUUID().toString(),
                    driveFileId = atual.driveMidiaFileId,
                    obraId = null,
                    criadoEm = agora,
                )
            )
        }
        // Fica só a marca de excluída: sem ela, a nota voltava dos outros aparelhos.
        db.obraDao().salvarNota(atual.copy(excluidoEm = agora, atualizadoEm = agora, versao = atual.versao + 1L))
        tocarObra(atual.obraId, agora)
        SincronizadorDrive.agendarAgora(context)
    }

    suspend fun moverObraParaLixeira(obra: ObraEntity) {
        val agora = RegrasLocal.agoraIsoUtc()
        val rotulo = predioDe(obra)?.let { "${it.nome} · ${obra.nome}" } ?: obra.nome
        db.obraDao().salvar(obra.copy(excluidoEm = agora, atualizadoEm = agora, versao = obra.versao + 1))
        db.lixeiraDao().salvar(
            ItemLixeiraEntity(
                itemId = obra.id,
                tipo = "obra",
                obraId = obra.id,
                obraNome = rotulo,
                descricao = rotulo,
                movidoEm = agora,
            )
        )
    }

    suspend fun restaurarItemLixeira(item: ItemLixeiraEntity) {
        val agora = RegrasLocal.agoraIsoUtc()
        if (item.tipo == "obra") {
            val obra = db.obraDao().buscarPorId(item.obraId)
            // Restaurar um apartamento traz também o prédio, senão ficaria sem lugar.
            for (o in listOfNotNull(obra?.let { predioDe(it) }?.takeIf { it.excluidoEm != null }, obra)) {
                db.obraDao().salvar(o.copy(excluidoEm = null, atualizadoEm = agora, cicloEm = agora, arquivadaEm = null))
                db.lixeiraDao().remover(o.id)
            }
        }
        db.lixeiraDao().remover(item.itemId)
    }

    /** Passa para a Lixeira somente obras inteiras que cumpriram o prazo e limpa resíduos não-obra. */
    suspend fun aplicarCiclo(diasNaLista: Long? = RegrasLocal.DIAS_NA_LISTA) {
        db.lixeiraDao().removerNaoObras()
        // O apartamento segue o prazo do prédio: nunca é arquivado nem vai para a Lixeira sozinho.
        RegrasPredio.obrasSoltas(db.obraDao().listarAtivas()).forEach { obra ->
            when {
                obra.cicloEm == null -> db.obraDao().salvar(obra.copy(cicloEm = RegrasLocal.agoraIsoUtc()))
                RegrasLocal.vencida(obra.cicloEm, diasNaLista = diasNaLista, arquivadaEm = obra.arquivadaEm) -> moverObraParaLixeira(obra)
            }
        }
    }

    suspend fun desarquivar(obraId: String) {
        val obra = db.obraDao().buscarPorId(obraId)?.takeIf { it.excluidoEm == null } ?: return
        val agora = RegrasLocal.agoraIsoUtc()
        db.obraDao().salvar(obra.copy(cicloEm = agora, arquivadaEm = null, atualizadoEm = agora, versao = obra.versao + 1))
        // Envia já, para o desarquivar chegar aos outros aparelhos.
        SincronizadorDrive.agendarAgora(context)
    }

    private fun bytesDe(arquivo: File): Long = arquivo.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    /** Quanto espaço os itens escolhidos da Lixeira libertam. */
    suspend fun tamanhoNaLixeira(itens: List<ItemLixeiraEntity>): Long = withContext(Dispatchers.IO) {
        val obrasInteiras = itens.filter { it.tipo == "obra" }
            .flatMap { i -> listOf(i.obraId) + db.obraDao().listarApartamentosDoPredio(i.obraId).map { it.id } }.toSet()
        obrasInteiras.sumOf { bytesDe(File(dirMidia, it)) } +
            itens.filter { it.tipo != "obra" && it.obraId !in obrasInteiras }.sumOf { item ->
                val foto = db.obraDao().buscarFoto(item.itemId)
                listOfNotNull(foto?.caminhoLocal, foto?.caminhoMiniatura).sumOf { File(it).length() }
            }
    }

    /** Apaga de vez: arquivos, registos da base de dados, entradas da Lixeira e enfileira exclusão no Drive. */
    suspend fun apagarDaLixeira(itens: List<ItemLixeiraEntity>, confirmacao: String): Boolean {
        if (!RegrasLocal.validarConfirmacaoLimpar(confirmacao)) return false
        var agendouDrive = false
        withContext(Dispatchers.IO) {
            for (item in itens) {
                if (item.tipo == "obra") {
                    // Só apaga uma obra que continue na Lixeira.
                    val escolhida = db.obraDao().buscarPorId(item.obraId)
                    // Num prédio vão também os apartamentos: sem ele, não teriam onde aparecer.
                    val alvos = if (escolhida?.excluidoEm == null) emptyList() else db.obraDao().listarApartamentosDoPredio(escolhida.id) + escolhida
                    for (alvo in alvos) {
                        if (!alvo.soPlanilha || alvo.drivePastaId.isNotBlank()) {
                            db.exclusaoDriveDao().inserir(
                                ExclusaoDriveEntity(
                                    id = UUID.randomUUID().toString(),
                                    driveFileId = alvo.drivePastaId.takeIf { it.isNotBlank() },
                                    obraId = alvo.id,
                                    criadoEm = RegrasLocal.agoraIsoUtc(),
                                )
                            )
                            agendouDrive = true
                        }
                        File(dirMidia, alvo.id).deleteRecursively()
                        with(db.obraDao()) {
                            removerFotosDaObra(alvo.id)
                            removerNotasDaObra(alvo.id)
                            removerEquipamentosDaObra(alvo.id)
                            removerVideosDaObra(alvo.id)
                            removerApartamentosDaObra(alvo.id)
                            removerDocumentosDaObra(alvo.id)
                            removerFilaDaObra(alvo.id)
                            removerDefinitivo(alvo.id)
                        }
                        db.lixeiraDao().removerDaObra(alvo.id)
                    }
                    db.lixeiraDao().removerDaObra(item.obraId)
                } else {
                    db.obraDao().buscarFoto(item.itemId)?.takeIf { it.excluidoEm != null }?.let { f ->
                        if (f.driveFileId.isNotBlank()) {
                            db.exclusaoDriveDao().inserir(
                                ExclusaoDriveEntity(
                                    id = UUID.randomUUID().toString(),
                                    driveFileId = f.driveFileId,
                                    obraId = null,
                                    criadoEm = RegrasLocal.agoraIsoUtc(),
                                )
                            )
                            agendouDrive = true
                        }
                        File(f.caminhoLocal).delete()
                        f.caminhoMiniatura?.let { File(it).delete() }
                        db.obraDao().removerFotoDefinitiva(item.itemId)
                    }
                    db.lixeiraDao().remover(item.itemId)
                }
            }
        }
        if (agendouDrive) {
            SincronizadorDrive.agendarAgora(context)
        }
        return true
    }

    suspend fun limparLixeiraDefinitivo(confirmacao: String): Boolean =
        apagarDaLixeira(db.lixeiraDao().listarTodos(), confirmacao)
}
