package de.arqueirover.obranobolso.nucleo

import android.content.Context
import android.net.Uri
import de.arqueirover.obranobolso.dados.DocumentoEntity
import de.arqueirover.obranobolso.dados.ApartamentoEntity
import de.arqueirover.obranobolso.dados.ItemChecklistEntity
import de.arqueirover.obranobolso.dados.ItensObra
import de.arqueirover.obranobolso.dados.Resposta
import de.arqueirover.obranobolso.dados.itensDeFabrica
import de.arqueirover.obranobolso.dados.APOSENTADO_EM
import de.arqueirover.obranobolso.dados.AppDatabase
import de.arqueirover.obranobolso.dados.CategoriaEquipamentoEntity
import de.arqueirover.obranobolso.dados.EquipamentoEntity
import de.arqueirover.obranobolso.dados.FotoEntity
import de.arqueirover.obranobolso.dados.ItemLixeiraEntity
import de.arqueirover.obranobolso.dados.NotaEntity
import de.arqueirover.obranobolso.dados.ObraEntity
import de.arqueirover.obranobolso.dados.VideoAcessoEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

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
        } else if (db.itemChecklistDao().buscar("dificuldade-escadas") == null) {
            // Quem renomeou ou excluiu o item antigo das escadas fica como está.
            val antigo = db.itemChecklistDao().buscar("escadas")
            if (antigo == null || (antigo.excluidoEm == null && antigo.rotulo.isEmpty())) {
                val novo = itensDeFabrica().first { it.id == "dificuldade-escadas" }
                db.itemChecklistDao().salvar(novo.copy(ordem = antigo?.ordem ?: novo.ordem))
                antigo?.let { db.itemChecklistDao().salvar(it.copy(excluidoEm = APOSENTADO_EM)) }
            }
        }
    }

    suspend fun criarObra(dados: DadosNovaObra): ObraEntity {
        require(dados.nome.isNotBlank()) { "Informe o FO, o cliente ou o dono da obra." }
        require(dados.espessura.isEmpty() || dados.espessura in RegrasObraNova.ESPESSURAS)
        val agora = RegrasLocal.agoraIsoUtc()
        val id = bridge.novoId()
        val resCoord = if (dados.coordenada.isNotBlank()) bridge.interpretarCoordenadas(dados.coordenada) else null
        fun limpo(s: String) = s.trim().take(200)

        val obra = ObraEntity(
            cicloEm = RegrasLocal.agoraIsoUtc(),
            id = id,
            nome = dados.nome.take(200),
            fo = RegrasObraNova.limparFo(dados.fo),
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
            estado = "em_obra",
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
        )
        db.obraDao().salvar(obra)
        return obra
    }

    suspend fun atualizarLocalizacao(obra: ObraEntity, entrada: String): ObraEntity {
        val res = bridge.interpretarCoordenadas(entrada)
        val agora = RegrasLocal.agoraIsoUtc()
        val atualizada = obra.copy(
            localizacaoLink = res.linkCanonico ?: res.linkCurtoPendente ?: obra.localizacaoLink,
            localizacaoLat = res.lat ?: obra.localizacaoLat,
            localizacaoLon = res.lng ?: obra.localizacaoLon,
            localizacaoAviso = res.aviso,
            atualizadoEm = agora,
            versao = obra.versao + 1,
        )
        db.obraDao().salvar(atualizada)
        return atualizada
    }

    suspend fun atualizarLocalizacaoGps(obra: ObraEntity, lat: Double, lng: Double): ObraEntity {
        val link = bridge.gerarLinkCanonico(lat, lng)
        val aviso = RegrasLocal.validarCoordenadaPortugalOuSinal(lat, lng)
        val agora = RegrasLocal.agoraIsoUtc()
        val atualizada = obra.copy(
            localizacaoLink = link,
            localizacaoLat = lat,
            localizacaoLon = lng,
            localizacaoAviso = aviso,
            atualizadoEm = agora,
            versao = obra.versao + 1,
        )
        db.obraDao().salvar(atualizada)
        return atualizada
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
    ): FotoEntity = withContext(Dispatchers.IO) {
        val atuais = db.obraDao().contarFotosContexto(obraId, contexto)
        if (contexto == "obra" && !bridge.podeAdicionarFotoObra(atuais)) {
            error("Limite máximo de fotos atingido para esta obra.")
        }

        val fotoId = bridge.novoId()
        val dirObra = File(dirMidia, obraId).apply { mkdirs() }
        val dirThumbs = File(dirObra, "thumbs").apply { mkdirs() }
        val thumbFile = File(dirThumbs, "$fotoId.jpg")
        runCatching { bridge.gerarMiniaturaJpeg(arquivoJpegTemp, thumbFile, 512) }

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
        val comLegenda = foto.copy(legendaJson = legendaJson)
        db.obraDao().salvarFoto(comLegenda)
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
        return entidade
    }

    suspend fun adicionarNota(
        obraId: String,
        tipo: String,
        texto: String,
        comoAcessoPonteiro: Boolean,
    ) {
        val agora = RegrasLocal.agoraIsoUtc()
        val id = bridge.novoId()
        val nota = if (comoAcessoPonteiro) {
            RegrasLocal.criarNotaAcessoPonteiro(id, obraId, texto, agora)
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
            )
        }
        db.obraDao().salvarNota(nota)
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
    }

    /** Copia o PDF digitalizado para a obra e só depois o regista. */
    suspend fun guardarDocumento(obraId: String, origem: Uri) = withContext(Dispatchers.IO) {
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
        db.documentoDao().salvar(DocumentoEntity(id, obraId, destino.absolutePath, sha, destino.length(), RegrasLocal.agoraIsoUtc()))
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
    ) {
        val agora = RegrasLocal.agoraIsoUtc()
        val eq = EquipamentoEntity(
            id = bridge.novoId(),
            obraId = obraId,
            apartamentoId = null,
            categoriaId = categoriaId,
            rotulo = rotulo,
            marca = marca.trim(),
            modelo = modelo.trim(),
            referencia = "",
            origem = if (fornecido) "fornecido" else "cliente",
            medidaCorteCm = bridge.normalizarMedidaCm(medidaCorte),
            observacao = observacao.trim(),
            criadoEm = agora,
            atualizadoEm = agora,
            versao = 1L,
            excluidoEm = null,
            instalacao = instalacao.takeIf { it in RegrasObraNova.INSTALACOES }.orEmpty(),
        )
        db.obraDao().salvarEquipamento(eq)
    }

    /** Grava o checklist; "tomada de bancada" também entra nos equipamentos (nunca é apagada sozinha). */
    /** Grava a resposta de um item. Marcar a tomada de bancada também a coloca nos equipamentos. */
    suspend fun responderItem(obraId: String, itemId: String, resposta: Resposta) {
        val obra = db.obraDao().buscarPorId(obraId) ?: return
        val json = ItensObra(obra.itensJson).responder(itemId, resposta)
        if (json == obra.itensJson) return
        db.obraDao().salvar(
            obra.copy(itensJson = json, atualizadoEm = RegrasLocal.agoraIsoUtc(), versao = obra.versao + 1)
        )
        if (itemId != "tomada-bancada" || resposta.tem != true) return
        val equipamentos = db.obraDao().observarEquipamentos(obraId).first()
        if (equipamentos.none { it.categoriaId == "tomada-bancada" }) {
            salvarEquipamento(obraId, "tomada-bancada", "Tomada de bancada", "", "", "", false, "")
        }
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

    suspend fun adicionarApartamento(obraId: String, nome: String) {
        // Não repete apartamento no mesmo prédio.
        val existentes = db.obraDao().observarApartamentos(obraId).first()
        if (existentes.any { it.nome.equals(nome.trim(), ignoreCase = true) }) return
        val agora = RegrasLocal.agoraIsoUtc()
        db.obraDao().salvarApartamento(
            ApartamentoEntity(
                id = bridge.novoId(),
                obraId = obraId,
                nome = nome.trim(),
                criadoEm = agora,
                atualizadoEm = agora,
                excluidoEm = null,
            )
        )
    }

    suspend fun atualizarLegenda(fotoId: String, legenda: Legenda) {
        val foto = db.obraDao().buscarFoto(fotoId) ?: return
        val json = legenda.gravarSobre(foto.legendaJson)
        if (json != foto.legendaJson) {
            db.obraDao().salvarFoto(foto.copy(legendaJson = json, atualizadoEm = RegrasLocal.agoraIsoUtc()))
        }
    }

    suspend fun moverFotoParaLixeira(foto: FotoEntity, obraNome: String) {
        val agora = RegrasLocal.agoraIsoUtc()
        db.obraDao().salvarFoto(foto.copy(excluidoEm = agora, atualizadoEm = agora))
        db.lixeiraDao().salvar(
            ItemLixeiraEntity(
                itemId = foto.id,
                tipo = "foto",
                obraId = foto.obraId,
                obraNome = obraNome,
                descricao = File(foto.caminhoLocal).name,
                movidoEm = agora,
            )
        )
    }

    suspend fun moverObraParaLixeira(obra: ObraEntity) {
        val agora = RegrasLocal.agoraIsoUtc()
        db.obraDao().salvar(obra.copy(excluidoEm = agora, atualizadoEm = agora, versao = obra.versao + 1))
        db.lixeiraDao().salvar(
            ItemLixeiraEntity(
                itemId = obra.id,
                tipo = "obra",
                obraId = obra.id,
                obraNome = obra.nome,
                descricao = obra.nome,
                movidoEm = agora,
            )
        )
    }

    suspend fun restaurarItemLixeira(item: ItemLixeiraEntity) {
        val agora = RegrasLocal.agoraIsoUtc()
        if (item.tipo == "obra") {
            db.obraDao().buscarPorId(item.obraId)?.let {
                db.obraDao().salvar(it.copy(excluidoEm = null, atualizadoEm = agora, cicloEm = agora))
            }
        } else {
            db.obraDao().buscarFoto(item.itemId)?.let {
                db.obraDao().salvarFoto(it.copy(excluidoEm = null, atualizadoEm = agora))
            }
        }
        db.lixeiraDao().remover(item.itemId)
    }

    /** Passa para a Lixeira o que já cumpriu o prazo. Obras antigas começam a contar agora. */
    suspend fun aplicarCiclo() {
        db.obraDao().listarAtivas().forEach { obra ->
            when {
                obra.cicloEm == null -> db.obraDao().salvar(obra.copy(cicloEm = RegrasLocal.agoraIsoUtc()))
                RegrasLocal.vencida(obra.cicloEm) -> moverObraParaLixeira(obra)
            }
        }
    }

    suspend fun desarquivar(obraId: String) {
        val obra = db.obraDao().buscarPorId(obraId)?.takeIf { it.excluidoEm == null } ?: return
        val agora = RegrasLocal.agoraIsoUtc()
        db.obraDao().salvar(obra.copy(cicloEm = agora, atualizadoEm = agora, versao = obra.versao + 1))
    }

    private fun bytesDe(arquivo: File): Long = arquivo.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    /** Quanto espaço os itens escolhidos da Lixeira libertam. */
    suspend fun tamanhoNaLixeira(itens: List<ItemLixeiraEntity>): Long = withContext(Dispatchers.IO) {
        val obrasInteiras = itens.filter { it.tipo == "obra" }.map { it.obraId }.toSet()
        obrasInteiras.sumOf { bytesDe(File(dirMidia, it)) } +
            itens.filter { it.tipo != "obra" && it.obraId !in obrasInteiras }.sumOf { item ->
                val foto = db.obraDao().buscarFoto(item.itemId)
                listOfNotNull(foto?.caminhoLocal, foto?.caminhoMiniatura).sumOf { File(it).length() }
            }
    }

    /** Apaga de vez: arquivos, registos da base de dados e entradas da Lixeira. */
    suspend fun apagarDaLixeira(itens: List<ItemLixeiraEntity>, confirmacao: String): Boolean {
        if (!RegrasLocal.validarConfirmacaoLimpar(confirmacao)) return false
        withContext(Dispatchers.IO) {
            for (item in itens) {
                if (item.tipo == "obra") {
                    // Só apaga uma obra que continue na Lixeira.
                    if (db.obraDao().buscarPorId(item.obraId)?.excluidoEm != null) {
                        File(dirMidia, item.obraId).deleteRecursively()
                        with(db.obraDao()) {
                            removerFotosDaObra(item.obraId)
                            removerNotasDaObra(item.obraId)
                            removerEquipamentosDaObra(item.obraId)
                            removerVideosDaObra(item.obraId)
                            removerApartamentosDaObra(item.obraId)
                            removerDocumentosDaObra(item.obraId)
                            removerFilaDaObra(item.obraId)
                            removerDefinitivo(item.obraId)
                        }
                    }
                    db.lixeiraDao().removerDaObra(item.obraId)
                } else {
                    db.obraDao().buscarFoto(item.itemId)?.takeIf { it.excluidoEm != null }?.let { f ->
                        File(f.caminhoLocal).delete()
                        f.caminhoMiniatura?.let { File(it).delete() }
                        db.obraDao().removerFotoDefinitiva(item.itemId)
                    }
                    db.lixeiraDao().remover(item.itemId)
                }
            }
        }
        return true
    }

    suspend fun limparLixeiraDefinitivo(confirmacao: String): Boolean =
        apagarDaLixeira(db.lixeiraDao().listarTodos(), confirmacao)
}
