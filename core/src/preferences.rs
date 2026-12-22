//! Preferências sincronizadas entre PC e Android num arquivo só delas no Drive
//! (`_CONFIG/preferences.json`). Cada opção leva a data em que foi mudada; na junção,
//! vale a mudança mais recente, opção por opção. `value: null` = padrão do app.
//!
//! A mesma regra está no Android (`core/SincPreferencias.kt`); os dois lados gravam o
//! mesmo formato.

use std::collections::BTreeMap;

use chrono::DateTime;
use serde::{Deserialize, Serialize};
use serde_json::Value;

/// Nome do arquivo dentro de `_CONFIG`.
pub const ARQUIVO_PREFERENCIAS: &str = "preferences.json";

/// Opções que andam entre os aparelhos. O que só faz sentido num aparelho (layout do PC,
/// dados móveis, conta Google, pasta raiz) fica de fora.
pub const CHAVES_SINCRONIZADAS: [&str; 11] = [
    "theme",
    "font",
    "language",
    "animations",
    "scheduleTechnician",
    "jobCodeLabel",
    "reviewChecklist",
    "syncIntervalMinutes",
    "baseRefreshMinutes",
    "archiveAfterDays",
    "apartmentOrder",
];

/// Data usada quando a opção nunca foi mudada neste aparelho: perde para qualquer mudança real.
pub const DATA_NUNCA_MUDADA: &str = "1970-01-01T00:00:00Z";

/// Tamanho máximo aceito para o arquivo baixado (evita abrir lixo gigante).
pub const MAX_BYTES_ARQUIVO: usize = 256 * 1024;

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct EntradaPreferencia {
    pub value: Value,
    #[serde(rename = "updatedAt")]
    pub atualizado_em: String,
    #[serde(rename = "updatedBy", default)]
    pub atualizado_por: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ArquivoPreferencias {
    #[serde(default = "esquema_um")]
    pub schema: u32,
    #[serde(default)]
    pub settings: BTreeMap<String, EntradaPreferencia>,
}

fn esquema_um() -> u32 {
    1
}

impl Default for ArquivoPreferencias {
    fn default() -> Self {
        Self { schema: 1, settings: BTreeMap::new() }
    }
}

/// Resultado da junção: o que este aparelho deve aplicar e o arquivo a enviar ao Drive.
#[derive(Debug, Clone, PartialEq)]
pub struct ResultadoMescla {
    pub aplicar: BTreeMap<String, EntradaPreferencia>,
    pub arquivo: ArquivoPreferencias,
}

/// Instante em milissegundos; data ilegível conta como a mais antiga possível.
fn instante(iso: &str) -> i64 {
    DateTime::parse_from_rfc3339(iso).map(|d| d.timestamp_millis()).unwrap_or(i64::MIN)
}

/// Lê o arquivo do Drive; conteúdo grande demais ou ilegível vira "nenhum arquivo".
pub fn ler_arquivo(bytes: &[u8]) -> Option<ArquivoPreferencias> {
    if bytes.len() > MAX_BYTES_ARQUIVO {
        return None;
    }
    serde_json::from_slice(bytes).ok()
}

/// Junta opção por opção: a remota só ganha se for mais nova que a local.
/// Opções desconhecidas que vieram do Drive (de uma versão mais nova) são mantidas no arquivo.
pub fn mesclar(local: &BTreeMap<String, EntradaPreferencia>, remoto: Option<&ArquivoPreferencias>) -> ResultadoMescla {
    let mut arquivo = remoto.cloned().unwrap_or_default();
    arquivo.schema = arquivo.schema.max(1);
    let mut aplicar = BTreeMap::new();
    for chave in CHAVES_SINCRONIZADAS {
        let l = local.get(chave);
        let r = remoto.and_then(|a| a.settings.get(chave));
        match (l, r) {
            (Some(l), Some(r)) if instante(&r.atualizado_em) > instante(&l.atualizado_em) => {
                if r.value != l.value {
                    aplicar.insert(chave.to_string(), r.clone());
                }
            }
            (None, Some(r)) => {
                aplicar.insert(chave.to_string(), r.clone());
            }
            (Some(l), _) => {
                arquivo.settings.insert(chave.to_string(), l.clone());
            }
            (None, None) => {}
        }
    }
    ResultadoMescla { aplicar, arquivo }
}

#[cfg(test)]
mod testes {
    use super::*;
    use serde_json::json;

    fn e(v: Value, quando: &str, quem: &str) -> EntradaPreferencia {
        EntradaPreferencia { value: v, atualizado_em: quando.into(), atualizado_por: quem.into() }
    }

    #[test]
    fn sem_arquivo_no_drive_envia_o_local_e_nao_aplica_nada() {
        let mut local = BTreeMap::new();
        local.insert("theme".into(), e(json!("escuro"), "2026-12-19T10:00:00Z", "pc"));
        let r = mesclar(&local, None);
        assert!(r.aplicar.is_empty());
        assert_eq!(r.arquivo.settings["theme"].value, json!("escuro"));
    }

    #[test]
    fn vale_a_mudanca_mais_recente_opcao_por_opcao() {
        let mut local = BTreeMap::new();
        local.insert("theme".into(), e(json!("escuro"), "2026-12-19T10:00:00Z", "pc"));
        local.insert("archiveAfterDays".into(), e(json!(7), "2026-12-19T12:00:00.123Z", "pc"));
        let mut remoto = ArquivoPreferencias::default();
        // Formatos de data diferentes (com e sem milissegundos) comparam pelo instante.
        remoto.settings.insert("theme".into(), e(json!("claro"), "2026-12-19T11:00:00Z", "android"));
        remoto.settings.insert("archiveAfterDays".into(), e(json!(0), "2026-12-19T12:00:00Z", "android"));
        let r = mesclar(&local, Some(&remoto));
        assert_eq!(r.aplicar.len(), 1);
        assert_eq!(r.aplicar["theme"].value, json!("claro"));
        assert_eq!(r.arquivo.settings["theme"].value, json!("claro"));
        assert_eq!(r.arquivo.settings["archiveAfterDays"].value, json!(7));
    }

    #[test]
    fn voltar_ao_padrao_tambem_sincroniza() {
        let mut local = BTreeMap::new();
        local.insert("jobCodeLabel".into(), e(json!("OS"), "2026-12-19T10:00:00Z", "pc"));
        let mut remoto = ArquivoPreferencias::default();
        remoto.settings.insert("jobCodeLabel".into(), e(Value::Null, "2026-12-19T10:05:00Z", "android"));
        let r = mesclar(&local, Some(&remoto));
        assert_eq!(r.aplicar["jobCodeLabel"].value, Value::Null);
    }

    #[test]
    fn empate_ou_data_ilegivel_no_drive_nao_sobrescreve_o_local() {
        let mut local = BTreeMap::new();
        local.insert("font".into(), e(json!("grande"), "2026-12-19T10:00:00Z", "pc"));
        local.insert("language".into(), e(json!("pt-PT"), DATA_NUNCA_MUDADA, "pc"));
        let mut remoto = ArquivoPreferencias::default();
        remoto.settings.insert("font".into(), e(json!("pequeno"), "2026-12-19T10:00:00Z", "android"));
        remoto.settings.insert("language".into(), e(json!("en-GB"), "ontem à tarde", "android"));
        let r = mesclar(&local, Some(&remoto));
        assert!(r.aplicar.is_empty());
        assert_eq!(r.arquivo.settings["font"].value, json!("grande"));
        assert_eq!(r.arquivo.settings["language"].value, json!("pt-PT"));
    }

    #[test]
    fn chaves_desconhecidas_ficam_no_arquivo_e_nao_sao_aplicadas() {
        let mut remoto = ArquivoPreferencias::default();
        remoto.settings.insert("opcaoDoFuturo".into(), e(json!(true), "2027-01-01T00:00:00Z", "android"));
        let r = mesclar(&BTreeMap::new(), Some(&remoto));
        assert!(r.aplicar.is_empty());
        assert!(r.arquivo.settings.contains_key("opcaoDoFuturo"));
    }

    #[test]
    fn arquivo_corrompido_ou_grande_demais_e_ignorado() {
        assert!(ler_arquivo(b"{lixo").is_none());
        assert!(ler_arquivo(&vec![b' '; MAX_BYTES_ARQUIVO + 1]).is_none());
        let ok = ler_arquivo(br#"{"settings":{"theme":{"value":"claro","updatedAt":"2026-12-19T10:00:00Z"}}}"#).unwrap();
        assert_eq!(ok.schema, 1);
        assert_eq!(ok.settings["theme"].atualizado_por, "");
    }
}
