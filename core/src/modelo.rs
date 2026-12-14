//! Tipos de dados e versionamento de esquema (`especificacao/03-DADOS.md`)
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
#[serde(rename_all = "snake_case")]
pub enum TipoObra {
    Obra,
    Predio,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EstadoObra {
    Preparada,
    EmObra,
    Concluida,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum MotivoHistorico {
    Edicao,
    Conflito,
    Restauracao,
    LimpezaDesenho,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct EntradaHistorico<T> {
    pub versao: u64,
    pub valor: T,
    pub atualizado_em: String,
    pub atualizado_por: String,
    pub motivo: MotivoHistorico,
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CampoVersionado<T> {
    pub valor: T,
    pub criado_em: String,
    pub atualizado_em: String,
    pub atualizado_por: String,
    pub versao: u64,
    #[serde(default)]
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
#[serde(rename_all = "camelCase")]
pub struct DadosObra {
    pub nome: CampoVersionado<String>,
    pub fo: CampoVersionado<String>,
    pub orc: CampoVersionado<String>,
    pub cliente: CampoVersionado<String>,
    pub dono_da_obra: CampoVersionado<String>,
    pub telefone: CampoVersionado<String>,
    /// Telefone do dono da obra. Ausente em obras antigas.
    #[serde(default)]
    pub telefone_dono: CampoVersionado<String>,
    pub contato: CampoVersionado<String>,
    pub material: CampoVersionado<String>,
    pub espessura: CampoVersionado<String>,
    pub frentes: CampoVersionado<String>,
    pub instalacao: CampoVersionado<String>,
    pub pormenores: CampoVersionado<String>,
    pub data_visita: CampoVersionado<String>,
    pub tecnico: CampoVersionado<String>,
    pub morada: CampoVersionado<String>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CoordenadaPrevista {
    pub lat: f64,
    pub lon: f64,
    pub fonte: String,
    pub link: String,
    pub criado_em: String,
    pub atualizado_em: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CoordenadaCapturada {
    pub lat: f64,
    pub lon: f64,
    pub precisao_m: f64,
    pub leituras: u32,
    pub ajustada_a_mao: bool,
    pub capturada_em: String,
    pub atualizado_em: String,
    pub endereco: String,
    pub codigo_postal: String,
    pub link: String,
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Localizacao {
    #[serde(default)]
    pub prevista: Option<CoordenadaPrevista>,
    #[serde(default)]
    pub capturada: Option<CoordenadaCapturada>,
    #[serde(default)]
    pub link_pendente_resolucao: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ContextoFoto {
    Obra,
    Fachada,
    Rascunho,
    Equipamento,
    AcessoObra,
    /// Foto anexada como nota da obra.
    Nota,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Foto {
    pub id: String,
    pub contexto: ContextoFoto,
    pub arquivo: String,
    #[serde(default)]
    pub file_id: Option<String>,
    pub sha256: String,
    pub md5: String,
    pub bytes: u64,
    pub formato: String,
    #[serde(default)]
    pub jpeg_original_bytes: Option<u64>,
    pub capturada_em: String,
    pub atualizado_em: String,
    pub aparelho: String,
    pub estado_envio: String,
    #[serde(default)]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct VideoAcesso {
    pub id: String,
    pub arquivo: String,
    #[serde(default)]
    pub file_id: Option<String>,
    pub sha256: String,
    pub md5: String,
    pub bytes: u64,
    pub duracao_ms: u64,
    pub comprimido: bool,
    pub audio_mutado: bool,
    pub criado_em: String,
    pub atualizado_em: String,
    pub aparelho: String,
    pub estado_envio: String,
    #[serde(default)]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum OrigemEquipamento {
    Cliente,
    Fornecido,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct VinculoEquipamento {
    pub apartamento_id: String,
    pub equipamento_id: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct EquipamentoSnapshot {
    pub categoria: String,
    pub rotulo: String,
    pub marca: String,
    pub modelo: String,
    pub referencia: String,
    pub instalacao: String,
    pub origem: OrigemEquipamento,
    pub medida_corte: String,
    pub observacao: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Equipamento {
    pub id: String,
    pub categoria: String,
    pub rotulo: String,
    pub marca: String,
    pub modelo: String,
    pub referencia: String,
    pub instalacao: String,
    pub origem: OrigemEquipamento,
    pub medida_corte: String,
    pub observacao: String,
    #[serde(default)]
    pub fotos: Vec<String>,
    #[serde(default)]
    pub vinculo_de: Option<VinculoEquipamento>,
    pub criado_em: String,
    pub atualizado_em: String,
    pub atualizado_por: String,
    pub versao: u64,
    #[serde(default)]
    pub historico: Vec<EntradaHistorico<EquipamentoSnapshot>>,
    #[serde(default)]
    pub excluido_em: Option<String>,
}

/// Categoria editável de equipamentos (inclusive as categorias iniciais de fábrica).
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CategoriaEquipamento {
    pub id: String,
    pub rotulo: String,
    pub grupo: String,
    pub padrao_fabrica: bool,
    pub ordem: u32,
    pub criado_em: String,
    pub atualizado_em: String,
    pub atualizado_por: String,
    pub versao: u64,
    #[serde(default)]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum TipoNota {
    Nota,
    SolicitarCliente,
    Alerta,
    Desenho,
    Audio,
    Video,
}

/// Gravação de áudio ou vídeo presa a uma nota.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MidiaNota {
    pub arquivo: String,
    pub sha256: String,
    pub bytes: u64,
    pub duracao_ms: u64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum OrigemNota {
    Obra,
    AcessoObra,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DesenhoMeta {
    pub png: String,
    pub tracos: String,
    #[serde(default)]
    pub fundo_foto_id: Option<String>,
    pub quadriculado: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Nota {
    pub id: String,
    pub tipo: TipoNota,
    pub origem: OrigemNota,
    pub texto: String,
    #[serde(default)]
    pub desenho: Option<DesenhoMeta>,
    #[serde(default)]
    pub midia: Option<MidiaNota>,
    pub criada_em: String,
    pub atualizado_em: String,
    pub atualizado_por: String,
    pub versao: u64,
    #[serde(default)]
    pub historico: Vec<EntradaHistorico<String>>,
    #[serde(default)]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EstadoConferencia {
    Sim,
    Falta,
    Na,
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Conferencia {
    pub regua: Option<EstadoConferencia>,
    pub centros: Option<EstadoConferencia>,
    pub rt_forra: Option<EstadoConferencia>,
    pub equipamentos: Option<EstadoConferencia>,
    pub acesso: Option<EstadoConferencia>,
    pub solicitar: Option<EstadoConferencia>,
    #[serde(default)]
    pub atualizado_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Anexo {
    pub id: String,
    pub arquivo: String,
    pub nome_original: String,
    #[serde(default)]
    pub file_id: Option<String>,
    pub sha256: String,
    pub bytes: u64,
    pub criado_em: String,
    pub atualizado_em: String,
    #[serde(default)]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ModoEquipamentosPredio {
    Predio,
    Apartamento,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Apartamento {
    pub id: String,
    pub nome: String,
    pub ordem: String,
    #[serde(default)]
    pub pasta_id: Option<String>,
    #[serde(default)]
    pub fotos: Vec<Foto>,
    #[serde(default)]
    pub notas: Vec<Nota>,
    #[serde(default)]
    pub conferencia: Conferencia,
    #[serde(default)]
    pub equipamentos: Vec<Equipamento>,
    pub criado_em: String,
    pub atualizado_em: String,
    #[serde(default)]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Predio {
    pub equipamentos_no: ModoEquipamentosPredio,
    #[serde(default)]
    pub apartamentos: Vec<Apartamento>,
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ConclusaoObra {
    #[serde(default)]
    pub concluida_em: Option<String>,
    #[serde(default)]
    pub pendencias_na_conclusao: Vec<String>,
    #[serde(default)]
    pub editada_apos_conclusao_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct OrigemPlanilhaObra {
    pub spreadsheet_id: String,
    pub aba: String,
    pub linha: usize,
    pub importada_em: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Obra {
    pub esquema: u32,
    pub id: String,
    pub tipo: TipoObra,
    pub estado: EstadoObra,
    pub origem: String,
    pub criado_em: String,
    pub atualizado_em: String,
    pub atualizado_por: String,
    pub versao: u64,
    pub dados: DadosObra,
    #[serde(default)]
    pub localizacao: Localizacao,
    #[serde(default)]
    pub fotos: Vec<Foto>,
    #[serde(default)]
    pub videos_acesso: Vec<VideoAcesso>,
    #[serde(default)]
    pub equipamentos: Vec<Equipamento>,
    #[serde(default)]
    pub notas: Vec<Nota>,
    /// Ponteiros para notas em `obra.notas` pertencentes à seção Acesso à obra (sem duplicação).
    #[serde(default)]
    pub acesso_nota_ids: Vec<String>,
    #[serde(default)]
    pub conferencia: Conferencia,
    #[serde(default)]
    pub itens: crate::itens::ItensObra,
    #[serde(default)]
    pub predio: Option<Predio>,
    #[serde(default)]
    pub anexos: Vec<Anexo>,
    #[serde(default)]
    pub conclusao: ConclusaoObra,
    #[serde(default)]
    pub planilha: Option<OrigemPlanilhaObra>,
    #[serde(default)]
    pub excluido_em: Option<String>,
    /// Início do ciclo Obras → Arquivo → Lixeira (criação ou última restauração).
    #[serde(default)]
    pub ciclo_em: Option<String>,
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ContagensObra {
    pub fotos: u32,
    pub equipamentos: u32,
    pub notas: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ResumoObraIndice {
    pub id: String,
    pub nome: String,
    #[serde(default)]
    pub pasta_id: Option<String>,
    pub estado: EstadoObra,
    pub tipo: TipoObra,
    pub data_visita: String,
    pub contagens: ContagensObra,
    pub criado_em: String,
    pub atualizado_em: String,
    pub atualizado_por: String,
    pub versao: u64,
    #[serde(default)]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct IndiceGeral {
    pub esquema: u32,
    #[serde(default)]
    pub obras: Vec<ResumoObraIndice>,
    #[serde(default)]
    pub uso_categorias: BTreeMap<String, u64>,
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
#[serde(rename_all = "camelCase")]
pub struct ChaveConfig<T> {
    pub valor: T,
    pub atualizado_em: String,
    pub atualizado_por: String,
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
#[serde(rename_all = "camelCase")]
pub struct PlanilhaVinculada {
    pub spreadsheet_id: String,
    pub nome: String,
    pub dono: String,
    pub ativa: bool,
    pub adicionada_em: String,
    #[serde(default)]
    pub ultima_leitura_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LogotipoConfig {
    pub arquivo: String,
    #[serde(default)]
    pub file_id: Option<String>,
    pub sha256: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Tecnico {
    pub id: String,
    pub nome: String,
    #[serde(default)]
    pub excluido_em: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ConfigSincronizada {
    pub esquema: u32,
    pub tema: ChaveConfig<String>,
    pub fonte: ChaveConfig<String>,
    pub idioma: ChaveConfig<String>,
    pub idioma_pastas: ChaveConfig<String>,
    pub logotipo: ChaveConfig<Option<LogotipoConfig>>,
    pub logotipo_canto: ChaveConfig<String>,
    pub jpeg_xl: ChaveConfig<bool>,
    pub dados_moveis: ChaveConfig<bool>,
    pub tecnico_agenda: ChaveConfig<String>,
    pub planilhas: ChaveConfig<Vec<PlanilhaVinculada>>,
    pub nome_raiz: ChaveConfig<String>,
    pub categorias_equipamento: ChaveConfig<Vec<CategoriaEquipamento>>,
    /// Nomes para o campo Técnico, geridos pelo usuário.
    #[serde(default)]
    pub tecnicos: Option<ChaveConfig<Vec<Tecnico>>>,
    /// Ausente em configurações antigas: vale a lista de fábrica.
    #[serde(default)]
    pub itens_checklist: Option<ChaveConfig<Vec<crate::itens::ItemChecklist>>>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ItemLixeira {
    pub item_id: String,
    pub tipo: String,
    pub obra_id: String,
    pub obra_nome: String,
    pub descricao: String,
    pub caminho_original: String,
    #[serde(default)]
    pub pasta_original_id: Option<String>,
    pub nome_original: String,
    pub movido_em: String,
    pub movido_por: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct IndiceLixeira {
    pub esquema: u32,
    #[serde(default)]
    pub itens: Vec<ItemLixeira>,
    pub atualizado_em: String,
}
