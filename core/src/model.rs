//! Tipos de dados e versionamento de esquema
//! com timestamps obrigatórios (`criado_em` e `atualizado_em`) em todos os registros.

use std::collections::BTreeMap;

use chrono::{DateTime, Utc};
use serde::{Deserialize, Serialize};
use uuid::Uuid;

pub const ESQUEMA_ATUAL: u32 = 1;

/// Gera um ID ordenável pelo tempo (`UUIDv7`).
pub fn novo_id_v7() -> String {
    Uuid::now_v7().to_string()
}

/// Retorna o timestamp UTC atual em ISO 8601 (`2026-12-12T19:00:00.000Z`).
pub fn agora_utc_iso() -> String {
    Utc::now().to_rfc3339_opts(chrono::SecondsFormat::Millis, true)
}

/// Analisa uma data ISO 8601 UTC.
pub fn parse_utc(iso: &str) -> Option<DateTime<Utc>> {
    DateTime::parse_from_rfc3339(iso)
        .ok()
        .map(|d| d.with_timezone(&Utc))
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum TipoObra {
    #[serde(rename = "job", alias = "obra")]
    Obra,
    #[serde(rename = "building", alias = "predio")]
    Predio,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum EstadoObra {
    #[serde(rename = "prepared", alias = "preparada")]
    Preparada,
    #[serde(rename = "in_progress", alias = "em_obra")]
    EmObra,
    #[serde(rename = "completed", alias = "concluida")]
    Concluida,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum MotivoHistorico {
    #[serde(rename = "edit", alias = "edicao")]
    Edicao,
    #[serde(rename = "conflict", alias = "conflito")]
    Conflito,
    #[serde(rename = "restore", alias = "restauracao")]
    Restauracao,
    #[serde(rename = "clear_drawing", alias = "limpeza_desenho")]
    LimpezaDesenho,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct EntradaHistorico<T> {
    #[serde(rename = "version", alias = "versao")]
    pub versao: u64,
    #[serde(rename = "value", alias = "valor")]
    pub valor: T,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(rename = "updatedBy", alias = "atualizadoPor")]
    pub atualizado_por: String,
    #[serde(rename = "reason", alias = "motivo")]
    pub motivo: MotivoHistorico,
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct CampoVersionado<T> {
    #[serde(rename = "value", alias = "valor")]
    pub valor: T,
    #[serde(rename = "createdAt", alias = "criadoEm")]
    pub criado_em: String,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(rename = "updatedBy", alias = "atualizadoPor")]
    pub atualizado_por: String,
    #[serde(rename = "version", alias = "versao")]
    pub versao: u64,
    #[serde(default, rename = "history", alias = "historico")]
    pub historico: Vec<EntradaHistorico<T>>,
}

impl<T: Clone> CampoVersionado<T> {
    pub fn novo(valor: T, aparelho_id: &str, agora: &str) -> Self {
        Self {
            valor,
            criado_em: agora.to_string(),
            atualizado_em: agora.to_string(),
            atualizado_por: aparelho_id.to_string(),
            versao: 1,
            historico: Vec::new(),
        }
    }

    /// Atualiza o campo mantendo no máximo 3 versões no histórico.
    pub fn atualizar(&mut self, novo_valor: T, aparelho_id: &str, agora: &str, motivo: MotivoHistorico) {
        self.historico.insert(
            0,
            EntradaHistorico {
                versao: self.versao,
                valor: self.valor.clone(),
                atualizado_em: self.atualizado_em.clone(),
                atualizado_por: self.atualizado_por.clone(),
                motivo,
            },
        );
        self.historico.truncate(3);
        self.valor = novo_valor;
        self.versao = self.versao.saturating_add(1);
        self.atualizado_em = agora.to_string();
        self.atualizado_por = aparelho_id.to_string();
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct DadosObra {
    #[serde(rename = "name", alias = "nome")]
    pub nome: CampoVersionado<String>,
    pub fo: CampoVersionado<String>,
    #[serde(rename = "quote", alias = "orc")]
    pub orc: CampoVersionado<String>,
    #[serde(rename = "client", alias = "cliente")]
    pub cliente: CampoVersionado<String>,
    #[serde(rename = "owner", alias = "donoDaObra")]
    pub dono_da_obra: CampoVersionado<String>,
    #[serde(rename = "phone", alias = "telefone")]
    pub telefone: CampoVersionado<String>,
    /// Telefone do dono da obra. Ausente em obras antigas.
    #[serde(default, rename = "ownerPhone", alias = "telefoneDono")]
    pub telefone_dono: CampoVersionado<String>,
    #[serde(rename = "contact", alias = "contato")]
    pub contato: CampoVersionado<String>,
    pub material: CampoVersionado<String>,
    #[serde(rename = "thickness", alias = "espessura")]
    pub espessura: CampoVersionado<String>,
    #[serde(rename = "edges", alias = "frentes")]
    pub frentes: CampoVersionado<String>,
    #[serde(rename = "installation", alias = "instalacao")]
    pub instalacao: CampoVersionado<String>,
    #[serde(rename = "details", alias = "pormenores")]
    pub pormenores: CampoVersionado<String>,
    #[serde(rename = "visitDate", alias = "dataVisita")]
    pub data_visita: CampoVersionado<String>,
    #[serde(rename = "technician", alias = "tecnico")]
    pub tecnico: CampoVersionado<String>,
    #[serde(rename = "address", alias = "morada")]
    pub morada: CampoVersionado<String>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct CoordenadaPrevista {
    pub lat: f64,
    pub lon: f64,
    #[serde(rename = "source", alias = "fonte")]
    pub fonte: String,
    pub link: String,
    #[serde(rename = "createdAt", alias = "criadoEm")]
    pub criado_em: String,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct CoordenadaCapturada {
    pub lat: f64,
    pub lon: f64,
    #[serde(rename = "accuracyMeters", alias = "precisaoM")]
    pub precisao_m: f64,
    #[serde(rename = "readings", alias = "leituras")]
    pub leituras: u32,
    #[serde(rename = "manuallyAdjusted", alias = "ajustadaAMao")]
    pub ajustada_a_mao: bool,
    #[serde(rename = "capturedAt", alias = "capturadaEm")]
    pub capturada_em: String,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(rename = "address", alias = "endereco")]
    pub endereco: String,
    #[serde(rename = "postalCode", alias = "codigoPostal")]
    pub codigo_postal: String,
    pub link: String,
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct Localizacao {
    #[serde(default, rename = "expected", alias = "prevista")]
    pub prevista: Option<CoordenadaPrevista>,
    #[serde(default, rename = "captured", alias = "capturada")]
    pub capturada: Option<CoordenadaCapturada>,
    #[serde(default, rename = "pendingShortLink", alias = "linkPendenteResolucao")]
    pub link_pendente_resolucao: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ContextoFoto {
    /// Desenho técnico fotografado ou digitalizado.
    #[serde(rename = "technical_drawing", alias = "desenho_tecnico")]
    DesenhoTecnico,
    #[serde(rename = "job", alias = "obra")]
    Obra,
    #[serde(rename = "facade", alias = "fachada")]
    Fachada,
    #[serde(rename = "draft", alias = "rascunho")]
    Rascunho,
    #[serde(rename = "appliance", alias = "equipamento")]
    Equipamento,
    #[serde(rename = "access", alias = "acesso_obra")]
    AcessoObra,
    /// Foto anexada como nota da obra.
    #[serde(rename = "note", alias = "nota")]
    Nota,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct Foto {
    pub id: String,
    #[serde(rename = "context", alias = "contexto")]
    pub contexto: ContextoFoto,
    #[serde(rename = "file", alias = "arquivo")]
    pub arquivo: String,
    #[serde(default, rename = "fileId")]
    pub file_id: Option<String>,
    pub sha256: String,
    pub md5: String,
    pub bytes: u64,
    #[serde(rename = "format", alias = "formato")]
    pub formato: String,
    #[serde(default, rename = "originalJpegBytes", alias = "jpegOriginalBytes")]
    pub jpeg_original_bytes: Option<u64>,
    #[serde(rename = "capturedAt", alias = "capturadaEm")]
    pub capturada_em: String,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(rename = "device", alias = "aparelho")]
    pub aparelho: String,
    #[serde(rename = "uploadStatus", alias = "estadoEnvio")]
    pub estado_envio: String,
    #[serde(default, rename = "deletedAt", alias = "excluidoEm")]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct VideoAcesso {
    pub id: String,
    #[serde(rename = "file", alias = "arquivo")]
    pub arquivo: String,
    #[serde(default, rename = "fileId")]
    pub file_id: Option<String>,
    pub sha256: String,
    pub md5: String,
    pub bytes: u64,
    #[serde(rename = "durationMs", alias = "duracaoMs")]
    pub duracao_ms: u64,
    #[serde(rename = "compressed", alias = "comprimido")]
    pub comprimido: bool,
    #[serde(rename = "audioMuted", alias = "audioMutado")]
    pub audio_mutado: bool,
    #[serde(rename = "createdAt", alias = "criadoEm")]
    pub criado_em: String,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(rename = "device", alias = "aparelho")]
    pub aparelho: String,
    #[serde(rename = "uploadStatus", alias = "estadoEnvio")]
    pub estado_envio: String,
    #[serde(default, rename = "deletedAt", alias = "excluidoEm")]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum OrigemEquipamento {
    #[serde(rename = "client", alias = "cliente")]
    Cliente,
    #[serde(rename = "company", alias = "fornecido")]
    Fornecido,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct VinculoEquipamento {
    #[serde(rename = "apartmentId", alias = "apartamentoId")]
    pub apartamento_id: String,
    #[serde(rename = "applianceId", alias = "equipamentoId")]
    pub equipamento_id: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct EquipamentoSnapshot {
    #[serde(rename = "category", alias = "categoria")]
    pub categoria: String,
    #[serde(rename = "label", alias = "rotulo")]
    pub rotulo: String,
    #[serde(rename = "brand", alias = "marca")]
    pub marca: String,
    #[serde(rename = "model", alias = "modelo")]
    pub modelo: String,
    #[serde(rename = "reference", alias = "referencia")]
    pub referencia: String,
    #[serde(rename = "installation", alias = "instalacao")]
    pub instalacao: String,
    #[serde(rename = "origin", alias = "origem")]
    pub origem: OrigemEquipamento,
    #[serde(rename = "cutoutSize", alias = "medidaCorte")]
    pub medida_corte: String,
    #[serde(rename = "notes", alias = "observacao")]
    pub observacao: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct Equipamento {
    pub id: String,
    #[serde(rename = "category", alias = "categoria")]
    pub categoria: String,
    #[serde(rename = "label", alias = "rotulo")]
    pub rotulo: String,
    #[serde(rename = "brand", alias = "marca")]
    pub marca: String,
    #[serde(rename = "model", alias = "modelo")]
    pub modelo: String,
    #[serde(rename = "reference", alias = "referencia")]
    pub referencia: String,
    #[serde(rename = "installation", alias = "instalacao")]
    pub instalacao: String,
    #[serde(rename = "origin", alias = "origem")]
    pub origem: OrigemEquipamento,
    #[serde(rename = "cutoutSize", alias = "medidaCorte")]
    pub medida_corte: String,
    #[serde(rename = "notes", alias = "observacao")]
    pub observacao: String,
    #[serde(default, rename = "photos", alias = "fotos")]
    pub fotos: Vec<String>,
    #[serde(default, rename = "noteId")]
    pub nota_id: Option<String>,
    #[serde(default, rename = "linkedFrom", alias = "vinculoDe")]
    pub vinculo_de: Option<VinculoEquipamento>,
    /// Num apartamento: equipamento do prédio que este próprio substitui ("diferente neste apartamento").
    #[serde(default, rename = "replacesApplianceId", skip_serializing_if = "Option::is_none")]
    pub substitui_id: Option<String>,
    #[serde(rename = "createdAt", alias = "criadoEm")]
    pub criado_em: String,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(rename = "updatedBy", alias = "atualizadoPor")]
    pub atualizado_por: String,
    #[serde(rename = "version", alias = "versao")]
    pub versao: u64,
    #[serde(default, rename = "syncedVersion", alias = "sincronizadaVersao")]
    pub sincronizada_versao: u64,
    #[serde(default, rename = "history", alias = "historico")]
    pub historico: Vec<EntradaHistorico<EquipamentoSnapshot>>,
    #[serde(default, rename = "deletedAt", alias = "excluidoEm")]
    pub excluido_em: Option<String>,
}

/// Categoria editável de equipamentos (inclusive as categorias iniciais de fábrica).
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct CategoriaEquipamento {
    pub id: String,
    #[serde(rename = "label", alias = "rotulo")]
    pub rotulo: String,
    #[serde(rename = "group", alias = "grupo")]
    pub grupo: String,
    #[serde(rename = "factoryDefault", alias = "padraoFabrica")]
    pub padrao_fabrica: bool,
    #[serde(rename = "order", alias = "ordem")]
    pub ordem: u32,
    #[serde(rename = "createdAt", alias = "criadoEm")]
    pub criado_em: String,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(rename = "updatedBy", alias = "atualizadoPor")]
    pub atualizado_por: String,
    #[serde(rename = "version", alias = "versao")]
    pub versao: u64,
    #[serde(default, rename = "deletedAt", alias = "excluidoEm")]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum TipoNota {
    #[serde(rename = "note", alias = "nota")]
    Nota,
    #[serde(rename = "request_client", alias = "solicitar_cliente")]
    SolicitarCliente,
    #[serde(rename = "alert", alias = "alerta")]
    Alerta,
    #[serde(rename = "drawing", alias = "desenho")]
    Desenho,
    #[serde(rename = "audio")]
    Audio,
    #[serde(rename = "video")]
    Video,
}

/// Gravação de áudio ou vídeo presa a uma nota.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct MidiaNota {
    #[serde(rename = "file", alias = "arquivo")]
    pub arquivo: String,
    pub sha256: String,
    pub bytes: u64,
    #[serde(rename = "durationMs", alias = "duracaoMs")]
    pub duracao_ms: u64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum OrigemNota {
    #[serde(rename = "job", alias = "obra")]
    Obra,
    #[serde(rename = "access", alias = "acesso_obra")]
    AcessoObra,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct DesenhoMeta {
    pub png: String,
    #[serde(rename = "strokes", alias = "tracos")]
    pub tracos: String,
    #[serde(default, rename = "backgroundPhotoId", alias = "fundoFotoId")]
    pub fundo_foto_id: Option<String>,
    #[serde(rename = "grid", alias = "quadriculado")]
    pub quadriculado: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct Nota {
    pub id: String,
    #[serde(rename = "type", alias = "tipo")]
    pub tipo: TipoNota,
    #[serde(rename = "origin", alias = "origem")]
    pub origem: OrigemNota,
    #[serde(rename = "text", alias = "texto")]
    pub texto: String,
    #[serde(default, rename = "drawing", alias = "desenho")]
    pub desenho: Option<DesenhoMeta>,
    #[serde(default, rename = "media", alias = "midia")]
    pub midia: Option<MidiaNota>,
    #[serde(default, rename = "driveMediaFileId", alias = "driveMidiaFileId")]
    pub drive_midia_file_id: Option<String>,
    #[serde(default, rename = "order")]
    pub ordem: i32,
    #[serde(rename = "createdAt", alias = "criadaEm")]
    pub criada_em: String,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(rename = "updatedBy", alias = "atualizadoPor")]
    pub atualizado_por: String,
    #[serde(rename = "version", alias = "versao")]
    pub versao: u64,
    #[serde(default, rename = "syncedVersion", alias = "sincronizadaVersao")]
    pub sincronizada_versao: u64,
    #[serde(default, rename = "history", alias = "historico")]
    pub historico: Vec<EntradaHistorico<String>>,
    #[serde(default, rename = "deletedAt", alias = "excluidoEm")]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum EstadoConferencia {
    #[serde(rename = "yes", alias = "sim")]
    Sim,
    #[serde(rename = "missing", alias = "falta")]
    Falta,
    #[serde(rename = "na")]
    Na,
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct Conferencia {
    #[serde(default, rename = "ruler", alias = "regua")]
    pub regua: Option<EstadoConferencia>,
    #[serde(default, rename = "centers", alias = "centros")]
    pub centros: Option<EstadoConferencia>,
    #[serde(default, rename = "backsplashFiller", alias = "rtForra")]
    pub rt_forra: Option<EstadoConferencia>,
    #[serde(default, rename = "appliances", alias = "equipamentos")]
    pub equipamentos: Option<EstadoConferencia>,
    #[serde(default, rename = "access", alias = "acesso")]
    pub acesso: Option<EstadoConferencia>,
    #[serde(default, rename = "request", alias = "solicitar")]
    pub solicitar: Option<EstadoConferencia>,
    #[serde(default, rename = "items", alias = "itens")]
    pub itens: BTreeMap<String, EstadoConferencia>,
    #[serde(default, rename = "clientSignature", alias = "assinaturaCliente")]
    pub assinatura_cliente: Option<String>,
    #[serde(default, rename = "signedAt", alias = "assinaturaEm")]
    pub assinatura_em: Option<String>,
    #[serde(default, rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct Anexo {
    pub id: String,
    #[serde(rename = "file", alias = "arquivo")]
    pub arquivo: String,
    #[serde(rename = "originalName", alias = "nomeOriginal")]
    pub nome_original: String,
    #[serde(default, rename = "fileId")]
    pub file_id: Option<String>,
    pub sha256: String,
    pub bytes: u64,
    #[serde(rename = "createdAt", alias = "criadoEm")]
    pub criado_em: String,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(default, rename = "deletedAt", alias = "excluidoEm")]
    pub excluido_em: Option<String>,
    /// `Some("project")` = projeto em obra (entregue na obra, não por e-mail); vazio = documento da obra.
    #[serde(default, rename = "kind", skip_serializing_if = "Option::is_none")]
    pub tipo: Option<String>,
    /// Equipamento a que o documento pertence (digitalizado no próprio equipamento).
    #[serde(default, rename = "applianceId", skip_serializing_if = "Option::is_none")]
    pub equipamento_id: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ModoEquipamentosPredio {
    #[serde(rename = "building", alias = "predio")]
    Predio,
    #[serde(rename = "apartment", alias = "apartamento")]
    Apartamento,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct Apartamento {
    pub id: String,
    #[serde(rename = "name", alias = "nome")]
    pub nome: String,
    #[serde(rename = "order", alias = "ordem")]
    pub ordem: String,
    #[serde(default, rename = "folderId", alias = "pastaId")]
    pub pasta_id: Option<String>,
    #[serde(default, rename = "photos", alias = "fotos")]
    pub fotos: Vec<Foto>,
    #[serde(default, rename = "notes", alias = "notas")]
    pub notas: Vec<Nota>,
    #[serde(default, rename = "review", alias = "conferencia")]
    pub conferencia: Conferencia,
    #[serde(default, rename = "appliances", alias = "equipamentos")]
    pub equipamentos: Vec<Equipamento>,
    #[serde(rename = "createdAt", alias = "criadoEm")]
    pub criado_em: String,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(default, rename = "deletedAt", alias = "excluidoEm")]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct Predio {
    #[serde(rename = "appliancesAt", alias = "equipamentosNo")]
    pub equipamentos_no: ModoEquipamentosPredio,
    #[serde(default, rename = "apartments", alias = "apartamentos")]
    pub apartamentos: Vec<Apartamento>,
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct ConclusaoObra {
    #[serde(default, rename = "completedAt", alias = "concluidaEm")]
    pub concluida_em: Option<String>,
    #[serde(default, rename = "pendingItemsAtCompletion", alias = "pendenciasNaConclusao")]
    pub pendencias_na_conclusao: Vec<String>,
    #[serde(default, rename = "editedAfterCompletionAt", alias = "editadaAposConclusaoEm")]
    pub editada_apos_conclusao_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct OrigemPlanilhaObra {
    #[serde(rename = "spreadsheetId")]
    pub spreadsheet_id: String,
    #[serde(rename = "sheetName", alias = "aba")]
    pub aba: String,
    #[serde(rename = "row", alias = "linha")]
    pub linha: usize,
    #[serde(rename = "importedAt", alias = "importadaEm")]
    pub importada_em: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Obra {
    #[serde(rename = "schema", alias = "esquema")]
    pub esquema: u32,
    pub id: String,
    #[serde(rename = "type", alias = "tipo")]
    pub tipo: TipoObra,
    #[serde(rename = "status", alias = "estado")]
    pub estado: EstadoObra,
    #[serde(rename = "origin", alias = "origem")]
    pub origem: String,
    #[serde(rename = "createdAt", alias = "criadoEm")]
    pub criado_em: String,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(rename = "updatedBy", alias = "atualizadoPor")]
    pub atualizado_por: String,
    #[serde(rename = "version", alias = "versao")]
    pub versao: u64,
    #[serde(rename = "details", alias = "dados")]
    pub dados: DadosObra,
    #[serde(default, rename = "location", alias = "localizacao")]
    pub localizacao: Localizacao,
    #[serde(default, rename = "photos", alias = "fotos")]
    pub fotos: Vec<Foto>,
    #[serde(default, rename = "accessVideos", alias = "videosAcesso")]
    pub videos_acesso: Vec<VideoAcesso>,
    #[serde(default, rename = "appliances", alias = "equipamentos")]
    pub equipamentos: Vec<Equipamento>,
    #[serde(default, rename = "notes", alias = "notas")]
    pub notas: Vec<Nota>,
    /// Ponteiros para notas em `obra.notas` pertencentes à seção Acesso à obra (sem duplicação).
    #[serde(default, rename = "accessNoteIds", alias = "acessoNotaIds")]
    pub acesso_nota_ids: Vec<String>,
    #[serde(default, rename = "review", alias = "conferencia")]
    pub conferencia: Conferencia,
    #[serde(default, rename = "items", alias = "itens")]
    pub itens: crate::items::ItensObra,
    #[serde(default, rename = "building", alias = "predio")]
    pub predio: Option<Predio>,
    #[serde(default, rename = "attachments", alias = "anexos")]
    pub anexos: Vec<Anexo>,
    #[serde(default, rename = "completion", alias = "conclusao")]
    pub conclusao: ConclusaoObra,
    #[serde(default, rename = "spreadsheet", alias = "planilha")]
    pub planilha: Option<OrigemPlanilhaObra>,
    /// Link da pasta da obra no Google Drive, lido da coluna LINK da planilha (só leitura).
    #[serde(default, rename = "sheetFolderLink", skip_serializing_if = "Option::is_none")]
    pub link_pasta_planilha: Option<String>,
    #[serde(default, rename = "deletedAt", alias = "excluidoEm")]
    pub excluido_em: Option<String>,
    /// Início do ciclo Obras → Arquivo → Lixeira (criação ou última restauração).
    #[serde(default, rename = "cycleAt", alias = "cicloEm")]
    pub ciclo_em: Option<String>,
    /// Quando a pessoa mandou a obra para o Arquivo à mão (vale mesmo com "nunca arquivar").
    #[serde(default, rename = "archivedAt", alias = "arquivadaEm", skip_serializing_if = "Option::is_none")]
    pub arquivada_em: Option<String>,
    /// Quando foi medida: a primeira foto, vídeo ou desenho. Fica guardada mesmo que eles sejam apagados.
    /// Só uso interno (ordem de medição); datas sempre em UTC, como as outras da obra.
    #[serde(default, rename = "measuredAt", skip_serializing_if = "Option::is_none")]
    pub medida_em: Option<String>,
    #[serde(default, rename = "driveFolderId", alias = "drivePastaId")]
    pub drive_pasta_id: Option<String>,
    #[serde(default, rename = "driveJobJsonId", alias = "driveObraJsonId")]
    pub drive_obra_json_id: Option<String>,
    #[serde(default, rename = "syncedVersion", alias = "sincronizadaVersao")]
    pub sincronizada_versao: u64,
    #[serde(default, rename = "spreadsheetOnly", alias = "soPlanilha")]
    pub so_planilha: bool,
    #[serde(default, rename = "spreadsheetKey")]
    pub spreadsheet_key: Option<String>,
    /// Num apartamento: id da obra do prédio a que ele pertence. Ver `rules::building`.
    #[serde(default, rename = "buildingId", skip_serializing_if = "Option::is_none")]
    pub predio_id: Option<String>,
    /// Num apartamento: equipamentos do prédio que ele não tem. Ausente = gravado por um app antigo.
    #[serde(default, rename = "hiddenAppliances", skip_serializing_if = "Option::is_none")]
    pub equipamentos_ocultos: Option<Vec<String>>,
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct ContagensObra {
    #[serde(rename = "photos", alias = "fotos")]
    pub fotos: u32,
    #[serde(rename = "appliances", alias = "equipamentos")]
    pub equipamentos: u32,
    #[serde(rename = "notes", alias = "notas")]
    pub notas: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ResumoObraIndice {
    pub id: String,
    #[serde(rename = "name", alias = "nome")]
    pub nome: String,
    #[serde(default, rename = "folderId", alias = "pastaId")]
    pub pasta_id: Option<String>,
    #[serde(rename = "status", alias = "estado")]
    pub estado: EstadoObra,
    #[serde(rename = "type", alias = "tipo")]
    pub tipo: TipoObra,
    #[serde(rename = "visitDate", alias = "dataVisita")]
    pub data_visita: String,
    #[serde(rename = "counts", alias = "contagens")]
    pub contagens: ContagensObra,
    #[serde(rename = "createdAt", alias = "criadoEm")]
    pub criado_em: String,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(rename = "updatedBy", alias = "atualizadoPor")]
    pub atualizado_por: String,
    #[serde(rename = "version", alias = "versao")]
    pub versao: u64,
    #[serde(default, rename = "deletedAt", alias = "excluidoEm")]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct IndiceGeral {
    #[serde(rename = "schema", alias = "esquema")]
    pub esquema: u32,
    #[serde(default, rename = "jobs", alias = "obras")]
    pub obras: Vec<ResumoObraIndice>,
    #[serde(default, rename = "categoryUsage", alias = "usoCategorias")]
    pub uso_categorias: BTreeMap<String, u64>,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
}

impl Default for IndiceGeral {
    fn default() -> Self {
        Self {
            esquema: ESQUEMA_ATUAL,
            obras: Vec::new(),
            uso_categorias: BTreeMap::new(),
            atualizado_em: agora_utc_iso(),
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ChaveConfig<T> {
    #[serde(rename = "value", alias = "valor")]
    pub valor: T,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
    #[serde(rename = "updatedBy", alias = "atualizadoPor")]
    pub atualizado_por: String,
    #[serde(rename = "version", alias = "versao")]
    pub versao: u64,
}

impl<T> ChaveConfig<T> {
    pub fn nova(valor: T, aparelho_id: &str, agora: &str) -> Self {
        Self {
            valor,
            atualizado_em: agora.to_string(),
            atualizado_por: aparelho_id.to_string(),
            versao: 1,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct PlanilhaVinculada {
    #[serde(rename = "spreadsheetId")]
    pub spreadsheet_id: String,
    #[serde(rename = "name", alias = "nome")]
    pub nome: String,
    #[serde(rename = "owner", alias = "dono")]
    pub dono: String,
    #[serde(rename = "active", alias = "ativa")]
    pub ativa: bool,
    #[serde(rename = "addedAt", alias = "adicionadaEm")]
    pub adicionada_em: String,
    #[serde(default, rename = "lastReadAt", alias = "ultimaLeituraEm")]
    pub ultima_leitura_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct LogotipoConfig {
    #[serde(rename = "file", alias = "arquivo")]
    pub arquivo: String,
    #[serde(default, rename = "fileId")]
    pub file_id: Option<String>,
    pub sha256: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct Tecnico {
    pub id: String,
    #[serde(rename = "name", alias = "nome")]
    pub nome: String,
    #[serde(default, rename = "deletedAt", alias = "excluidoEm")]
    pub excluido_em: Option<String>,
}

/// Item configurável do checklist de conferência (separado do bloco especial do cliente).
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ItemConferenciaConfig {
    pub id: String,
    #[serde(rename = "group", alias = "grupo")]
    pub grupo: String,
    #[serde(rename = "label", alias = "rotulo")]
    pub rotulo: String,
    #[serde(default, rename = "builtIn", alias = "deFabrica")]
    pub de_fabrica: bool,
    #[serde(default, rename = "order", alias = "ordem")]
    pub ordem: i32,
    #[serde(default, rename = "deletedAt", alias = "excluidoEm")]
    pub excluido_em: Option<String>,
}

/// Lista padrão de itens do checklist de conferência (equivalente aos grupos originais).
/// `rotulo` vazio em item de fábrica = usar o texto traduzido do app (muda com o idioma).
pub fn itens_conferencia_padrao() -> Vec<ItemConferenciaConfig> {
    let base = [
        ("medidas", "countertop", "", 1),
        ("modulos_moveis", "countertop", "", 2),
        ("centro_equipamentos", "countertop", "", 3),
        ("rodatampos_forras", "finishes", "", 4),
        ("rasgos_rebaixo", "finishes", "", 5),
        ("acessorios_bancada", "finishes", "", 6),
        ("tomadas", "finishes", "", 7),
        ("equipamentos", "finishes", "", 8),
        ("fotos_obra", "finishes", "", 9),
        ("acesso_obra", "logistics", "", 10),
        ("elevadores_escadas", "logistics", "", 11),
        ("estacionamento", "logistics", "", 12),
    ];
    base.into_iter()
        .map(|(id, grupo, rotulo, ordem)| ItemConferenciaConfig {
            id: id.to_string(),
            grupo: grupo.to_string(),
            rotulo: rotulo.to_string(),
            de_fabrica: true,
            ordem,
            excluido_em: None,
        })
        .collect()
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ConfigSincronizada {
    #[serde(rename = "schema", alias = "esquema")]
    pub esquema: u32,
    #[serde(rename = "theme", alias = "tema")]
    pub tema: ChaveConfig<String>,
    #[serde(rename = "font", alias = "fonte")]
    pub fonte: ChaveConfig<String>,
    #[serde(rename = "language", alias = "idioma")]
    pub idioma: ChaveConfig<String>,
    #[serde(rename = "folderLanguage", alias = "idiomaPastas")]
    pub idioma_pastas: ChaveConfig<String>,
    #[serde(rename = "logo", alias = "logotipo")]
    pub logotipo: ChaveConfig<Option<LogotipoConfig>>,
    #[serde(rename = "logoCorner", alias = "logotipoCanto")]
    pub logotipo_canto: ChaveConfig<String>,
    #[serde(rename = "jpegXl")]
    pub jpeg_xl: ChaveConfig<bool>,
    #[serde(rename = "mobileData", alias = "dadosMoveis")]
    pub dados_moveis: ChaveConfig<bool>,
    /// Ausente = animações ligadas.
    #[serde(default, rename = "animations", alias = "animacoes")]
    pub animacoes: Option<ChaveConfig<bool>>,
    #[serde(rename = "scheduleTechnician", alias = "tecnicoAgenda")]
    pub tecnico_agenda: ChaveConfig<String>,
    #[serde(rename = "spreadsheets", alias = "planilhas")]
    pub planilhas: ChaveConfig<Vec<PlanilhaVinculada>>,
    #[serde(rename = "rootName", alias = "nomeRaiz")]
    pub nome_raiz: ChaveConfig<String>,
    #[serde(rename = "applianceCategories", alias = "categoriasEquipamento")]
    pub categorias_equipamento: ChaveConfig<Vec<CategoriaEquipamento>>,
    /// Nomes para o campo Técnico, geridos pelo usuário.
    #[serde(default, rename = "technicians", alias = "tecnicos")]
    pub tecnicos: Option<ChaveConfig<Vec<Tecnico>>>,
    /// Ausente em configurações antigas: vale a lista de fábrica.
    #[serde(default, rename = "checklistItems", alias = "itensChecklist")]
    pub itens_checklist: Option<ChaveConfig<Vec<crate::items::ItemChecklist>>>,
    /// Rótulo personalizado de identificação da obra (padrão "FO"; vazio omite o prefixo).
    #[serde(default, rename = "jobCodeLabel", alias = "rotuloFo")]
    pub rotulo_fo: Option<ChaveConfig<String>>,
    /// Checklist de conferência personalizável (ausente = lista padrão de fábrica).
    #[serde(default, rename = "reviewChecklist", alias = "itensConferencia")]
    pub itens_conferencia: Option<ChaveConfig<Vec<ItemConferenciaConfig>>>,
    /// Intervalo automático de sincronização entre Drive/Planilhas em minutos (`0` = manual).
    #[serde(default, rename = "syncIntervalMinutes", alias = "intervaloSincroniaMin")]
    pub intervalo_sincronia_min: Option<ChaveConfig<u32>>,
    /// Quando atualizar a base de encastres: ausente = sempre que o app abre; `0` = só a pedido;
    /// `1440` = uma vez por dia; `10080` = uma vez por semana.
    #[serde(default, rename = "baseRefreshMinutes", alias = "intervaloBaseMin")]
    pub intervalo_base_min: Option<ChaveConfig<u32>>,
    /// Depois de quantos dias a obra vai sozinha para o Arquivo: ausente = 2; `0` = nunca.
    #[serde(default, rename = "archiveAfterDays", alias = "diasArquivo")]
    pub dias_arquivo: Option<ChaveConfig<u32>>,
    /// Ordem dos apartamentos na tela do prédio: ausente = crescente; `desc`, `measured` ou `pending`.
    #[serde(default, rename = "apartmentOrder")]
    pub ordem_apartamentos: Option<ChaveConfig<String>>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ItemLixeira {
    #[serde(rename = "itemId")]
    pub item_id: String,
    #[serde(rename = "type", alias = "tipo")]
    pub tipo: String,
    #[serde(rename = "jobId", alias = "obraId")]
    pub obra_id: String,
    #[serde(rename = "jobName", alias = "obraNome")]
    pub obra_nome: String,
    #[serde(rename = "description", alias = "descricao")]
    pub descricao: String,
    #[serde(rename = "originalPath", alias = "caminhoOriginal")]
    pub caminho_original: String,
    #[serde(default, rename = "originalFolderId", alias = "pastaOriginalId")]
    pub pasta_original_id: Option<String>,
    #[serde(rename = "originalName", alias = "nomeOriginal")]
    pub nome_original: String,
    #[serde(rename = "movedAt", alias = "movidoEm")]
    pub movido_em: String,
    #[serde(rename = "movedBy", alias = "movidoPor")]
    pub movido_por: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct IndiceLixeira {
    #[serde(rename = "schema", alias = "esquema")]
    pub esquema: u32,
    #[serde(default, rename = "items", alias = "itens")]
    pub itens: Vec<ItemLixeira>,
    #[serde(rename = "updatedAt", alias = "atualizadoEm")]
    pub atualizado_em: String,
}
