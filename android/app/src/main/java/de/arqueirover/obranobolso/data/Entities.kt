package de.arqueirover.obranobolso.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "obras")
data class ObraEntity(
    @PrimaryKey val id: String,
    val nome: String,
    val fo: String,
    val cliente: String,
    val telefone: String,
    val contato: String,
    val material: String,
    val espessura: String,
    val morada: String,
    val dataVisita: String,
    val tecnico: String,
    val pormenores: String,
    val tipo: String, // "obra" | "predio"
    val estado: String, // "preparada" | "em_obra" | "concluida"
    val localizacaoLink: String?,
    val localizacaoLat: Double?,
    val localizacaoLon: Double?,
    val localizacaoAviso: String?,
    val conferenciaRegua: String?,
    val conferenciaCentros: String?,
    val conferenciaRtForra: String?,
    val conferenciaEquipamentos: String?,
    val conferenciaAcesso: String?,
    val conferenciaSolicitar: String?,
    val predioModoEquipamentos: String, // "predio" | "apartamento"
    val editadaAposConclusaoEm: String?,
    val concluidaEm: String?,
    val criadoEm: String,
    val atualizadoEm: String,
    val versao: Long,
    val excluidoEm: String?,
    @ColumnInfo(defaultValue = "{}") val itensJson: String = "{}",
    @ColumnInfo(defaultValue = "") val orc: String = "",
    @ColumnInfo(defaultValue = "") val donoDaObra: String = "",
    @ColumnInfo(defaultValue = "") val telefoneDono: String = "",
    @ColumnInfo(defaultValue = "") val frentes: String = "",
    /** Início do ciclo Obras → Arquivo → Lixeira (criação ou última restauração). */
    val cicloEm: String? = null,
    /** Arquivada à mão no PC (vale mesmo com "nunca arquivar"); nula = segue o prazo. */
    val arquivadaEm: String? = null,
    @ColumnInfo(defaultValue = "{}") val conferenciaJson: String = "{}",
    @ColumnInfo(defaultValue = "") val drivePastaId: String = "",
    @ColumnInfo(defaultValue = "") val driveObraJsonId: String = "",
    @ColumnInfo(defaultValue = "0") val sincronizadaVersao: Long = 0L,
    @ColumnInfo(defaultValue = "") val origem: String = "",
    @ColumnInfo(defaultValue = "0") val soPlanilha: Boolean = false,
    /** Link da pasta da obra no Google Drive, lido da coluna LINK da planilha (vazio = não há). */
    @ColumnInfo(defaultValue = "") val linkPastaPlanilha: String = "",
    /** Apartamento: id da obra do prédio a que pertence (nulo = obra solta ou o próprio prédio). */
    val predioId: String? = null,
    /** Apartamento: ids dos equipamentos do prédio que ele não tem (lista JSON). */
    @ColumnInfo(defaultValue = "[]") val equipamentosOcultosJson: String = "[]",
    /**
     * Quando foi medida: a primeira foto, vídeo ou desenho. Fica guardada mesmo que eles sejam apagados.
     * Só uso interno (ordem de medição); em UTC, como as outras datas da obra.
     */
    val medidaEm: String? = null,
    /** Tipo de instalação escrito no PC: aqui só se guarda, para não se perder ao enviar. */
    @ColumnInfo(defaultValue = "") val instalacao: String = "",
    /** Campos como estavam no Drive na última sincronização (ver [de.arqueirover.obranobolso.core.JuncaoDrive]). */
    @ColumnInfo(defaultValue = "{}") val baseDriveJson: String = "{}",
)

@Entity(tableName = "fotos")
data class FotoEntity(
    @PrimaryKey val id: String,
    val obraId: String,
    val apartamentoId: String?,
    val contexto: String, // "obra" | "fachada" | "rascunho" | "equipamento" | "acesso_obra"
    val caminhoLocal: String,
    val caminhoMiniatura: String?,
    val formato: String, // "jxl" | "jpg" | "png"
    val sha256: String,
    val md5: String,
    val bytes: Long,
    val bytesOriginal: Long?,
    val estadoEnvio: String, // "CAPTURADO" | "PREPARADO" | "ENVIANDO" | "ENVIADO" | "CONFIRMADO" | "LOCAL_LIMPO"
    val capturadaEm: String,
    val atualizadoEm: String,
    val excluidoEm: String?,
    /** Texto sobre a foto (JSON de `Legenda`); a imagem em si não muda. */
    @ColumnInfo(defaultValue = "") val legendaJson: String = "",
    @ColumnInfo(defaultValue = "") val driveFileId: String = "",
    val equipamentoId: String? = null,
)

/** PDF digitalizado na obra. */
@Entity(tableName = "documentos")
data class DocumentoEntity(
    @PrimaryKey val id: String,
    val obraId: String,
    val caminhoLocal: String,
    val sha256: String,
    val bytes: Long,
    val criadoEm: String,
    val excluidoEm: String? = null,
    @ColumnInfo(defaultValue = "") val driveFileId: String = "",
    /** "" = documento da obra; "project" = projeto em obra (entregue na obra, não por e-mail). */
    @ColumnInfo(defaultValue = "") val tipo: String = "",
    /** Equipamento a que o documento pertence (digitalizado no próprio equipamento). */
    val equipamentoId: String? = null,
    /** Nome que o arquivo tinha no PC (ex.: "Projeto cozinha.pdf"); vazio = digitalizado aqui. */
    @ColumnInfo(defaultValue = "") val nomeOriginal: String = "",
)

@Entity(tableName = "videos_acesso")
data class VideoAcessoEntity(
    @PrimaryKey val id: String,
    val obraId: String,
    val caminhoLocal: String,
    val sha256: String,
    val bytes: Long,
    val comprimido: Boolean,
    val audioMutado: Boolean,
    val estadoEnvio: String,
    val criadoEm: String,
    val atualizadoEm: String,
    val excluidoEm: String?,
    @ColumnInfo(defaultValue = "") val driveFileId: String = "",
)

@Entity(tableName = "notas")
data class NotaEntity(
    @PrimaryKey val id: String,
    val obraId: String,
    val tipo: String, // "nota" | "solicitar_cliente" | "alerta" | "desenho"
    val origem: String, // "obra" | "acesso_obra" — ponteiro único quando Acesso à obra
    val texto: String,
    val desenhoCaminhoPng: String?,
    val desenhoQuadriculado: Boolean,
    val historicoJson: String, // até 3 versões anteriores
    val criadaEm: String,
    val atualizadoEm: String,
    val versao: Long,
    val excluidoEm: String?,
    val midiaCaminho: String? = null, // gravação das notas "audio" e "video"
    @ColumnInfo(defaultValue = "") val driveMidiaFileId: String = "",
    @ColumnInfo(defaultValue = "0") val sincronizadaVersao: Long = 0L,
    @ColumnInfo(defaultValue = "0") val ordem: Int = 0,
    /** Texto e arquivo como estavam no Drive na última sincronização (ver JuncaoDrive). */
    @ColumnInfo(defaultValue = "") val baseJson: String = "",
)

@Entity(tableName = "categorias_equipamento")
data class CategoriaEquipamentoEntity(
    @PrimaryKey val id: String,
    val rotulo: String,
    val grupo: String,
    val padraoFabrica: Boolean,
    val ordem: Int,
    val criadoEm: String,
    val atualizadoEm: String,
    val versao: Long,
    val excluidoEm: String?
)

/** Item do checklist da obra; `rotulo` vazio usa o nome traduzido de fábrica. */
@Entity(tableName = "itens_checklist")
data class ItemChecklistEntity(
    @PrimaryKey val id: String,
    val rotulo: String,
    val grupo: String,
    val tipo: String,
    val padraoFabrica: Boolean,
    val ordem: Int,
    val excluidoEm: String?,
)

@Entity(tableName = "equipamentos")
data class EquipamentoEntity(
    @PrimaryKey val id: String,
    val obraId: String,
    val apartamentoId: String?,
    val categoriaId: String,
    val rotulo: String,
    val marca: String,
    val modelo: String,
    val referencia: String,
    val origem: String, // "cliente" | "fornecido"
    val medidaCorteCm: String, // sempre ponto decimal .
    val observacao: String,
    val criadoEm: String,
    val atualizadoEm: String,
    val versao: Long,
    val excluidoEm: String?,
    @ColumnInfo(defaultValue = "") val instalacao: String = "",
    @ColumnInfo(defaultValue = "0") val sincronizadaVersao: Long = 0L,
    val notaId: String? = null,
    /** Num apartamento: o equipamento do prédio que este substitui. */
    val substituiId: String? = null,
    /** Campos como estavam no Drive na última sincronização (ver JuncaoDrive). */
    @ColumnInfo(defaultValue = "") val baseJson: String = "",
)

/** Nomes para o campo Técnico, geridos pelo usuário. */
@Entity(tableName = "tecnicos")
data class TecnicoEntity(
    @PrimaryKey val id: String,
    val nome: String,
    val excluidoEm: String? = null,
)

/** Formato até à 0.20 (só o nome). Hoje o apartamento é uma obra com `predioId`; ver `converterApartamentosAntigos`. */
@Entity(tableName = "apartamentos")
data class ApartamentoEntity(
    @PrimaryKey val id: String,
    val obraId: String,
    val nome: String,
    val criadoEm: String,
    val atualizadoEm: String,
    val excluidoEm: String?
)

@Entity(tableName = "fila_envio")
data class FilaEnvioEntity(
    @PrimaryKey val id: String,
    val obraId: String,
    val itemId: String,
    val tipo: String,
    val caminhoLocal: String,
    val md5Hex: String,
    val sha256Hex: String,
    val tamanhoBytes: Long,
    val estado: String, // "CAPTURADO" | "PREPARADO" | "ENVIANDO" | "ENVIADO" | "CONFIRMADO" | "LOCAL_LIMPO"
    val tentativas: Int,
    val ultimoErro: String?,
    val criadoEm: String,
    val atualizadoEm: String
)

@Entity(tableName = "lixeira")
data class ItemLixeiraEntity(
    @PrimaryKey val itemId: String,
    val tipo: String, // "foto" | "obra"
    val obraId: String,
    val obraNome: String,
    val descricao: String,
    val movidoEm: String
)

@Entity(tableName = "exclusoes_drive")
data class ExclusaoDriveEntity(
    @PrimaryKey val id: String,
    val driveFileId: String?,
    val obraId: String?,
    val criadoEm: String,
)
