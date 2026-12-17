package de.arqueirover.obranobolso.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentoDao {
    @Query("SELECT * FROM documentos WHERE obraId = :obraId AND excluidoEm IS NULL ORDER BY criadoEm DESC")
    fun observar(obraId: String): Flow<List<DocumentoEntity>>

    @Query("SELECT * FROM documentos WHERE obraId = :obraId AND excluidoEm IS NULL ORDER BY criadoEm DESC")
    suspend fun listarDaObra(obraId: String): List<DocumentoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvar(documento: DocumentoEntity)
}

@Dao
interface TecnicoDao {
    @Query("SELECT * FROM tecnicos WHERE excluidoEm IS NULL ORDER BY nome COLLATE NOCASE")
    fun observar(): Flow<List<TecnicoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvar(tecnico: TecnicoEntity)
}

@Dao
interface ObraDao {
    @Query("SELECT * FROM obras WHERE excluidoEm IS NULL ORDER BY atualizadoEm DESC")
    fun observarAtivas(): Flow<List<ObraEntity>>

    @Query("SELECT * FROM obras WHERE excluidoEm IS NULL")
    suspend fun listarAtivas(): List<ObraEntity>

    @Query("DELETE FROM notas WHERE obraId = :obraId")
    suspend fun removerNotasDaObra(obraId: String)

    @Query("DELETE FROM equipamentos WHERE obraId = :obraId")
    suspend fun removerEquipamentosDaObra(obraId: String)

    @Query("DELETE FROM videos_acesso WHERE obraId = :obraId")
    suspend fun removerVideosDaObra(obraId: String)

    @Query("DELETE FROM apartamentos WHERE obraId = :obraId")
    suspend fun removerApartamentosDaObra(obraId: String)

    @Query("DELETE FROM documentos WHERE obraId = :obraId")
    suspend fun removerDocumentosDaObra(obraId: String)

    @Query("DELETE FROM fila_envio WHERE obraId = :obraId")
    suspend fun removerFilaDaObra(obraId: String)

    @Query("SELECT * FROM obras WHERE id = :id")
    suspend fun buscarPorId(id: String): ObraEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvar(obra: ObraEntity)

    @Query("DELETE FROM obras WHERE id = :id")
    suspend fun removerDefinitivo(id: String)

    @Query("DELETE FROM obras WHERE id = :id")
    suspend fun removerPorId(id: String)

    @Query("SELECT * FROM fotos WHERE obraId = :obraId AND excluidoEm IS NULL ORDER BY capturadaEm DESC")
    fun observarFotos(obraId: String): Flow<List<FotoEntity>>

    @Query("SELECT * FROM fotos WHERE obraId = :obraId AND excluidoEm IS NULL ORDER BY capturadaEm DESC")
    suspend fun listarFotosDaObra(obraId: String): List<FotoEntity>

    @Query("SELECT * FROM videos_acesso WHERE obraId = :obraId AND excluidoEm IS NULL ORDER BY criadoEm DESC")
    suspend fun listarVideosDaObra(obraId: String): List<VideoAcessoEntity>

    @Query("SELECT * FROM notas WHERE obraId = :obraId AND excluidoEm IS NULL ORDER BY ordem ASC, criadaEm DESC")
    suspend fun listarNotasDaObra(obraId: String): List<NotaEntity>

    @Query("SELECT * FROM equipamentos WHERE obraId = :obraId AND excluidoEm IS NULL ORDER BY criadoEm DESC")
    suspend fun listarEquipamentosDaObra(obraId: String): List<EquipamentoEntity>

    /** Obras que ainda possuem mídia ou item local pendente de confirmação no Google Drive. */
    @Query(
        "SELECT DISTINCT obraId FROM fotos WHERE excluidoEm IS NULL AND estadoEnvio NOT IN ('CONFIRMADO', 'LOCAL_LIMPO') " +
            "UNION SELECT DISTINCT obraId FROM videos_acesso WHERE excluidoEm IS NULL AND estadoEnvio NOT IN ('CONFIRMADO', 'LOCAL_LIMPO') " +
            "UNION SELECT DISTINCT obraId FROM notas WHERE excluidoEm IS NULL AND (sincronizadaVersao < versao OR ((desenhoCaminhoPng IS NOT NULL OR midiaCaminho IS NOT NULL) AND driveMidiaFileId = '')) " +
            "UNION SELECT DISTINCT obraId FROM equipamentos WHERE excluidoEm IS NULL AND sincronizadaVersao < versao " +
            "UNION SELECT DISTINCT obraId FROM documentos WHERE excluidoEm IS NULL AND driveFileId = ''"
    )
    fun observarObrasComPendenciaMidia(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM fotos WHERE obraId = :obraId AND contexto = :contexto AND excluidoEm IS NULL")
    suspend fun contarFotosContexto(obraId: String, contexto: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarFoto(foto: FotoEntity)

    @Query("SELECT * FROM fotos WHERE id = :fotoId")
    suspend fun buscarFoto(fotoId: String): FotoEntity?

    @Query("DELETE FROM fotos WHERE obraId = :obraId")
    suspend fun removerFotosDaObra(obraId: String)

    @Query("DELETE FROM fotos WHERE id = :fotoId")
    suspend fun removerFotoDefinitiva(fotoId: String)

    @Query("SELECT * FROM videos_acesso WHERE obraId = :obraId AND excluidoEm IS NULL ORDER BY criadoEm DESC")
    fun observarVideos(obraId: String): Flow<List<VideoAcessoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarVideo(video: VideoAcessoEntity)

    @Query("SELECT * FROM notas WHERE obraId = :obraId AND excluidoEm IS NULL ORDER BY ordem ASC, criadaEm DESC")
    fun observarNotas(obraId: String): Flow<List<NotaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarNota(nota: NotaEntity)

    @Query("SELECT * FROM notas WHERE id = :id")
    suspend fun buscarNota(id: String): NotaEntity?

    @Query("DELETE FROM notas WHERE id = :id")
    suspend fun removerNotaDefinitiva(id: String)

    @Query("DELETE FROM equipamentos WHERE id = :id")
    suspend fun removerEquipamentoDefinitivo(id: String)

    /** Os 5 tipos de equipamento mais adicionados em todas as obras. */
    @Query("SELECT categoriaId FROM equipamentos WHERE excluidoEm IS NULL GROUP BY categoriaId ORDER BY COUNT(*) DESC LIMIT 5")
    fun observarCategoriasMaisUsadas(): Flow<List<String>>

    @Query("SELECT * FROM equipamentos WHERE obraId = :obraId AND excluidoEm IS NULL ORDER BY criadoEm DESC")
    fun observarEquipamentos(obraId: String): Flow<List<EquipamentoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarEquipamento(eq: EquipamentoEntity)

    @Query("SELECT * FROM equipamentos WHERE id = :id")
    suspend fun buscarEquipamento(id: String): EquipamentoEntity?

    @Query("SELECT * FROM apartamentos WHERE obraId = :obraId AND excluidoEm IS NULL")
    fun observarApartamentos(obraId: String): Flow<List<ApartamentoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarApartamento(apt: ApartamentoEntity)
}

@Dao
interface CategoriaDao {
    @Query("SELECT * FROM categorias_equipamento WHERE excluidoEm IS NULL ORDER BY ordem ASC")
    fun observarAtivas(): Flow<List<CategoriaEquipamentoEntity>>

    @Query("SELECT COUNT(*) FROM categorias_equipamento")
    suspend fun contarTodas(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarTodas(lista: List<CategoriaEquipamentoEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvar(cat: CategoriaEquipamentoEntity)

    @Query("SELECT * FROM categorias_equipamento WHERE id = :id")
    suspend fun buscar(id: String): CategoriaEquipamentoEntity?
}

@Dao
interface ItemChecklistDao {
    /** Inclui os excluídos: eles continuam visíveis nas obras onde já foram respondidos. */
    @Query("SELECT * FROM itens_checklist ORDER BY ordem ASC, id ASC")
    fun observarTodos(): Flow<List<ItemChecklistEntity>>

    @Query("SELECT COUNT(*) FROM itens_checklist")
    suspend fun contarTodos(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvar(item: ItemChecklistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvarTodos(itens: List<ItemChecklistEntity>)

    @Query("SELECT * FROM itens_checklist WHERE id = :id")
    suspend fun buscar(id: String): ItemChecklistEntity?
}

@Dao
interface FilaEnvioDao {
    @Query("SELECT * FROM fila_envio WHERE estado != 'LOCAL_LIMPO'")
    suspend fun listarPendentes(): List<FilaEnvioEntity>

    @Query("SELECT COUNT(*) FROM fila_envio WHERE estado != 'LOCAL_LIMPO'")
    fun observarTotalPendentes(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvar(item: FilaEnvioEntity)

    @Query("SELECT * FROM fila_envio WHERE id = :id")
    suspend fun buscar(id: String): FilaEnvioEntity?
}

@Dao
interface LixeiraDao {
    @Query("SELECT * FROM lixeira ORDER BY movidoEm DESC")
    fun observarTodos(): Flow<List<ItemLixeiraEntity>>

    @Query("SELECT * FROM lixeira")
    suspend fun listarTodos(): List<ItemLixeiraEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun salvar(item: ItemLixeiraEntity)

    @Query("DELETE FROM lixeira WHERE itemId = :itemId")
    suspend fun remover(itemId: String)

    @Query("DELETE FROM lixeira WHERE obraId = :obraId")
    suspend fun removerDaObra(obraId: String)

    @Query("DELETE FROM lixeira WHERE tipo != 'obra'")
    suspend fun removerNaoObras()

    @Query("DELETE FROM lixeira")
    suspend fun limparTudo()
}

@Dao
interface ExclusaoDriveDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun inserir(item: ExclusaoDriveEntity)

    @Query("SELECT * FROM exclusoes_drive ORDER BY criadoEm ASC")
    suspend fun listarTodas(): List<ExclusaoDriveEntity>

    @Query("DELETE FROM exclusoes_drive WHERE id = :id")
    suspend fun removerPorId(id: String)
}
