//! Motor de envio persistente (`especificacao/02-ARQUITETURA.md` §3):
//! - Funciona normalmente com a fila local mesmo sem conta Google conectada (modo 100% local);
//! - Quando conectado ao Drive, realiza upload retomável (`uploadType=resumable`),
//!   confirma `md5Checksum` + `size` e SÓ apaga o original local pela função única `limpar_arquivo_local_se_confirmado`.

use std::path::Path;
use std::time::Duration;

use md5::{Digest as Md5Digest, Md5};
use reqwest::Client;
use rusqlite::params;
use serde::Deserialize;
use sha2::Sha256;
use thiserror::Error;

use crate::banco::BancoLocal;
use crate::modelo::agora_utc_iso;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum EstadoEnvio {
    Capturado,
    Preparado,
    Enviando,
    Enviado,
    Confirmado,
    LocalLimpo,
}

impl EstadoEnvio {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Capturado => "CAPTURADO",
            Self::Preparado => "PREPARADO",
            Self::Enviando => "ENVIANDO",
            Self::Enviado => "ENVIADO",
            Self::Confirmado => "CONFIRMADO",
            Self::LocalLimpo => "LOCAL_LIMPO",
        }
    }
}

impl std::str::FromStr for EstadoEnvio {
    type Err = ErroEnvio;

    fn from_str(s: &str) -> Result<Self, Self::Err> {
        match s {
            "CAPTURADO" => Ok(Self::Capturado),
            "PREPARADO" => Ok(Self::Preparado),
            "ENVIANDO" => Ok(Self::Enviando),
            "ENVIADO" => Ok(Self::Enviado),
            "CONFIRMADO" => Ok(Self::Confirmado),
            "LOCAL_LIMPO" => Ok(Self::LocalLimpo),
            outro => Err(ErroEnvio::Banco(format!("Estado desconhecido: {outro}"))),
        }
    }
}

#[derive(Debug, Error, PartialEq, Eq)]
pub enum ErroEnvio {
    #[error("Erro no SQLite local: {0}")]
    Banco(String),
    #[error("Erro de arquivo local: {0}")]
    Arquivo(String),
    #[error("O seu Google Drive está cheio. Libere espaço e toque em Tentar de novo.")]
    StorageQuotaExceeded,
    #[error("O acesso ao Drive foi retirado. Entre de novo.")]
    InvalidGrant,
    #[error("Falha de integridade: MD5 ou tamanho no Drive divergiu do arquivo local.")]
    ChecksumDivergente,
    #[error("Recusa de segurança: só é permitido apagar arquivo local após estado CONFIRMADO.")]
    LimpezaNaoConfirmada,
    #[error("Erro temporário de envio (retentável): {0}")]
    Temporario(String),
}

#[derive(Debug, Clone)]
pub struct ItemFila {
    pub id: String,
    pub tipo: String,
    pub obra_id: String,
    pub item_id: String,
    pub nome_arquivo: String,
    pub pasta_drive_id: String,
    pub caminho_local: String,
    pub estado: EstadoEnvio,
    pub md5_hex: String,
    pub sha256_hex: String,
    pub tamanho_bytes: i64,
    pub sessao_upload: Option<String>,
    pub deslocamento: i64,
    pub file_id_drive: Option<String>,
    pub tentativas: i64,
    pub ultimo_erro: Option<String>,
    pub criado_em: String,
    pub atualizado_em: String,
}

pub struct NovoItemFila<'a> {
    pub id: &'a str,
    pub tipo: &'a str,
    pub obra_id: &'a str,
    pub item_id: &'a str,
    pub nome_arquivo: &'a str,
    pub pasta_drive_id: &'a str,
    pub caminho_local: &'a Path,
}

pub fn md5_hex(dados: &[u8]) -> String {
    format!("{:x}", Md5::digest(dados))
}

pub fn enfileirar_arquivo_preparado(
    banco: &BancoLocal,
    novo: NovoItemFila<'_>,
) -> Result<(), ErroEnvio> {
    let bytes = std::fs::read(novo.caminho_local).map_err(|e| ErroEnvio::Arquivo(e.to_string()))?;
    let md5_hex = md5_hex(&bytes);
    let sha256_hex: String = Sha256::digest(&bytes)
        .iter()
        .map(|b| format!("{b:02x}"))
        .collect();
    let tamanho = bytes.len() as i64;
    let agora = agora_utc_iso();

    banco
        .conexao()
        .execute(
            "INSERT INTO fila_envio (
                id, tipo, obra_id, item_id, nome_arquivo, pasta_drive_id, caminho_local,
                estado, md5_hex, sha256_hex, tamanho_bytes, deslocamento, tentativas,
                criado_em, atualizado_em
            ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, 0, 0, ?12, ?12)",
            params![
                novo.id,
                novo.tipo,
                novo.obra_id,
                novo.item_id,
                novo.nome_arquivo,
                novo.pasta_drive_id,
                novo.caminho_local.to_string_lossy().as_ref(),
                EstadoEnvio::Preparado.as_str(),
                md5_hex,
                sha256_hex,
                tamanho,
                agora,
            ],
        )
        .map_err(|e| ErroEnvio::Banco(e.to_string()))?;
    Ok(())
}

pub fn buscar_item_fila(banco: &BancoLocal, id: &str) -> Result<ItemFila, ErroEnvio> {
    banco
        .conexao()
        .query_row(
            "SELECT id, tipo, obra_id, item_id, nome_arquivo, pasta_drive_id, caminho_local,
                    estado, md5_hex, sha256_hex, tamanho_bytes, sessao_upload,
                    deslocamento, file_id_drive, tentativas, ultimo_erro, criado_em, atualizado_em
             FROM fila_envio WHERE id = ?1",
            params![id],
            |row| {
                Ok((
                    row.get::<_, String>(0)?,
                    row.get::<_, String>(1)?,
                    row.get::<_, String>(2)?,
                    row.get::<_, String>(3)?,
                    row.get::<_, String>(4)?,
                    row.get::<_, String>(5)?,
                    row.get::<_, String>(6)?,
                    row.get::<_, String>(7)?,
                    row.get::<_, String>(8)?,
                    row.get::<_, String>(9)?,
                    row.get::<_, i64>(10)?,
                    row.get::<_, Option<String>>(11)?,
                    row.get::<_, i64>(12)?,
                    row.get::<_, Option<String>>(13)?,
                    row.get::<_, i64>(14)?,
                    row.get::<_, Option<String>>(15)?,
                    row.get::<_, String>(16)?,
                    row.get::<_, String>(17)?,
                ))
            },
        )
        .map_err(|e| ErroEnvio::Banco(e.to_string()))
        .and_then(|t| {
            Ok(ItemFila {
                id: t.0,
                tipo: t.1,
                obra_id: t.2,
                item_id: t.3,
                nome_arquivo: t.4,
                pasta_drive_id: t.5,
                caminho_local: t.6,
                estado: t.7.parse()?,
                md5_hex: t.8,
                sha256_hex: t.9,
                tamanho_bytes: t.10,
                sessao_upload: t.11,
                deslocamento: t.12,
                file_id_drive: t.13,
                tentativas: t.14,
                ultimo_erro: t.15,
                criado_em: t.16,
                atualizado_em: t.17,
            })
        })
}

/// Função ÚNICA em todo o núcleo autorizada a apagar o arquivo original local (`T-008`).
pub fn limpar_arquivo_local_se_confirmado(banco: &BancoLocal, id_fila: &str) -> Result<(), ErroEnvio> {
    let item = buscar_item_fila(banco, id_fila)?;
    if item.estado != EstadoEnvio::Confirmado {
        return Err(ErroEnvio::LimpezaNaoConfirmada);
    }
    let caminho = Path::new(&item.caminho_local);
    if caminho.exists() {
        std::fs::remove_file(caminho).map_err(|e| ErroEnvio::Arquivo(e.to_string()))?;
    }
    banco
        .conexao()
        .execute(
            "UPDATE fila_envio SET estado = ?1, atualizado_em = ?2 WHERE id = ?3",
            params![EstadoEnvio::LocalLimpo.as_str(), agora_utc_iso(), id_fila],
        )
        .map_err(|e| ErroEnvio::Banco(e.to_string()))?;
    Ok(())
}

#[derive(Debug, Deserialize)]
struct ListaDriveResp {
    #[serde(default)]
    files: Vec<ArquivoDriveMeta>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct ArquivoDriveMeta {
    id: String,
    #[serde(default)]
    md5_checksum: Option<String>,
    #[serde(default)]
    size: Option<String>,
}

pub struct MotorUpload {
    http: Client,
    pub drive_base_url: String,
    pub upload_base_url: String,
    pub tamanho_bloco: usize,
}

impl MotorUpload {
    pub fn new(
        drive_base_url: impl Into<String>,
        upload_base_url: impl Into<String>,
        tamanho_bloco: usize,
    ) -> Self {
        let http = Client::builder()
            .timeout(Duration::from_secs(30))
            .build()
            .expect("Cliente HTTP deve inicializar");
        Self {
            http,
            drive_base_url: drive_base_url.into(),
            upload_base_url: upload_base_url.into(),
            tamanho_bloco: tamanho_bloco.max(256 * 1024),
        }
    }

    pub async fn processar_item(
        &self,
        banco: &BancoLocal,
        id_fila: &str,
        token: &str,
        interromper_apos_bytes: Option<i64>,
    ) -> Result<EstadoEnvio, ErroEnvio> {
        let mut item = buscar_item_fila(banco, id_fila)?;

        if item.file_id_drive.is_none() {
            if let Some(existente) = self.procurar_existente(&item, token).await? {
                if self.validar_integridade_remota(&item, &existente) {
                    marcar_confirmado(banco, &item.id, &existente.id)?;
                    limpar_arquivo_local_se_confirmado(banco, &item.id)?;
                    return Ok(EstadoEnvio::LocalLimpo);
                }
            }
        }

        if item.estado != EstadoEnvio::Enviado && item.estado != EstadoEnvio::Confirmado {
            let sessao = match &item.sessao_upload {
                Some(uri) => {
                    let offset_remoto =
                        self.consultar_offset_remoto(uri, item.tamanho_bytes, token).await?;
                    atualizar_deslocamento(banco, &item.id, offset_remoto)?;
                    item.deslocamento = offset_remoto;
                    uri.clone()
                }
                None => {
                    let uri = self.iniciar_sessao_resumable(&item, token).await?;
                    atualizar_sessao(banco, &item.id, &uri, 0)?;
                    item.deslocamento = 0;
                    uri
                }
            };

            let dados = std::fs::read(&item.caminho_local)
                .map_err(|e| ErroEnvio::Arquivo(e.to_string()))?;
            let total = dados.len() as i64;
            let mut offset = item.deslocamento;
            let mut enviado_nesta_execucao = 0i64;

            while offset < total {
                if let Some(limite) = interromper_apos_bytes {
                    if enviado_nesta_execucao >= limite {
                        return Ok(EstadoEnvio::Enviando);
                    }
                }
                let fim = ((offset as usize) + self.tamanho_bloco).min(dados.len());
                let fatia = &dados[(offset as usize)..fim];
                let range = format!("bytes {offset}-{}/{total}", fim - 1);

                let resp = self
                    .http
                    .put(&sessao)
                    .bearer_auth(token)
                    .header("Content-Range", range)
                    .header("Content-Type", "application/octet-stream")
                    .body(fatia.to_vec())
                    .send()
                    .await
                    .map_err(|e| ErroEnvio::Temporario(e.to_string()))?;

                let status = resp.status().as_u16();
                if status == 308 {
                    let novo_offset = fim as i64;
                    atualizar_deslocamento(banco, &item.id, novo_offset)?;
                    enviado_nesta_execucao += novo_offset - offset;
                    offset = novo_offset;
                    continue;
                }
                if status == 200 || status == 201 {
                    let meta: ArquivoDriveMeta = resp
                        .json()
                        .await
                        .map_err(|e| ErroEnvio::Temporario(e.to_string()))?;
                    marcar_enviado(banco, &item.id, &meta.id)?;
                    item.file_id_drive = Some(meta.id);
                    break;
                }
                Self::classificar_erro_http(
                    status,
                    &resp.text().await.unwrap_or_default(),
                    banco,
                    &item.id,
                )?;
            }
        }

        let item_atual = buscar_item_fila(banco, id_fila)?;
        let file_id = item_atual
            .file_id_drive
            .as_deref()
            .ok_or_else(|| ErroEnvio::Temporario("Sem fileId após upload".into()))?;
        let meta = self.ler_metadados(file_id, token).await?;

        if !self.validar_integridade_remota(&item_atual, &meta) {
            registrar_falha(banco, &item_atual.id, "Checksum MD5 ou tamanho divergente")?;
            return Err(ErroEnvio::ChecksumDivergente);
        }

        marcar_confirmado(banco, &item_atual.id, &meta.id)?;
        limpar_arquivo_local_se_confirmado(banco, &item_atual.id)?;
        Ok(EstadoEnvio::LocalLimpo)
    }

    async fn procurar_existente(
        &self,
        item: &ItemFila,
        token: &str,
    ) -> Result<Option<ArquivoDriveMeta>, ErroEnvio> {
        let q = format!(
            "appProperties has {{ key='itemId' and value='{}' }} and appProperties has {{ key='sha256' and value='{}' }} and trashed=false",
            item.item_id, item.sha256_hex
        );
        let url = format!("{}/files", self.drive_base_url.trim_end_matches('/'));
        let resp = self
            .http
            .get(&url)
            .bearer_auth(token)
            .query(&[("q", q.as_str()), ("fields", "files(id,md5Checksum,size)")])
            .send()
            .await
            .map_err(|e| ErroEnvio::Temporario(e.to_string()))?;

        let status = resp.status().as_u16();
        let texto = resp.text().await.unwrap_or_default();
        if status >= 400 {
            return Err(Self::mapear_erro_http(status, &texto));
        }
        let lista: ListaDriveResp =
            serde_json::from_str(&texto).map_err(|e| ErroEnvio::Temporario(e.to_string()))?;
        Ok(lista.files.into_iter().next())
    }

    async fn iniciar_sessao_resumable(
        &self,
        item: &ItemFila,
        token: &str,
    ) -> Result<String, ErroEnvio> {
        let url = format!(
            "{}/files?uploadType=resumable",
            self.upload_base_url.trim_end_matches('/')
        );
        let body = serde_json::json!({
            "name": item.nome_arquivo,
            "parents": [item.pasta_drive_id],
            "appProperties": {
                "obraId": item.obra_id,
                "itemId": item.item_id,
                "sha256": item.sha256_hex,
            }
        });
        let resp = self
            .http
            .post(&url)
            .bearer_auth(token)
            .header("X-Upload-Content-Length", item.tamanho_bytes.to_string())
            .json(&body)
            .send()
            .await
            .map_err(|e| ErroEnvio::Temporario(e.to_string()))?;

        let status = resp.status().as_u16();
        if status == 200 {
            let loc = resp
                .headers()
                .get("location")
                .and_then(|v| v.to_str().ok())
                .ok_or_else(|| ErroEnvio::Temporario("Sessão sem Location".into()))?;
            return Ok(loc.to_string());
        }
        let texto = resp.text().await.unwrap_or_default();
        Err(Self::mapear_erro_http(status, &texto))
    }

    async fn consultar_offset_remoto(
        &self,
        sessao_uri: &str,
        total_bytes: i64,
        token: &str,
    ) -> Result<i64, ErroEnvio> {
        let resp = self
            .http
            .put(sessao_uri)
            .bearer_auth(token)
            .header("Content-Range", format!("bytes */{total_bytes}"))
            .header("Content-Length", "0")
            .send()
            .await
            .map_err(|e| ErroEnvio::Temporario(e.to_string()))?;

        if resp.status().as_u16() == 308 {
            if let Some(range) = resp.headers().get("range").and_then(|v| v.to_str().ok()) {
                if let Some((_, fim_str)) = range.split_once('-') {
                    if let Ok(fim) = fim_str.trim().parse::<i64>() {
                        return Ok(fim + 1);
                    }
                }
            }
            return Ok(0);
        }
        if resp.status().as_u16() == 401 {
            return Err(ErroEnvio::InvalidGrant);
        }
        Ok(0)
    }

    async fn ler_metadados(&self, file_id: &str, token: &str) -> Result<ArquivoDriveMeta, ErroEnvio> {
        let url = format!("{}/files/{file_id}", self.drive_base_url.trim_end_matches('/'));
        let resp = self
            .http
            .get(&url)
            .bearer_auth(token)
            .query(&[("fields", "id,md5Checksum,size")])
            .send()
            .await
            .map_err(|e| ErroEnvio::Temporario(e.to_string()))?;

        let status = resp.status().as_u16();
        let texto = resp.text().await.unwrap_or_default();
        if status >= 400 {
            return Err(Self::mapear_erro_http(status, &texto));
        }
        serde_json::from_str(&texto).map_err(|e| ErroEnvio::Temporario(e.to_string()))
    }

    fn validar_integridade_remota(&self, item: &ItemFila, meta: &ArquivoDriveMeta) -> bool {
        let md5_ok = meta
            .md5_checksum
            .as_deref()
            .map(|m| m.eq_ignore_ascii_case(&item.md5_hex))
            .unwrap_or(false);
        let size_ok = meta
            .size
            .as_deref()
            .and_then(|s| s.parse::<i64>().ok())
            .map(|sz| sz == item.tamanho_bytes)
            .unwrap_or(false);
        md5_ok && size_ok
    }

    fn mapear_erro_http(status: u16, corpo: &str) -> ErroEnvio {
        if status == 401 || corpo.contains("invalid_grant") {
            return ErroEnvio::InvalidGrant;
        }
        if status == 403 && corpo.contains("storageQuotaExceeded") {
            return ErroEnvio::StorageQuotaExceeded;
        }
        ErroEnvio::Temporario(format!("HTTP {status}"))
    }

    fn classificar_erro_http(
        status: u16,
        corpo: &str,
        banco: &BancoLocal,
        id_fila: &str,
    ) -> Result<(), ErroEnvio> {
        let erro = Self::mapear_erro_http(status, corpo);
        let _ = registrar_falha(banco, id_fila, &erro.to_string());
        Err(erro)
    }
}

fn atualizar_sessao(
    banco: &BancoLocal,
    id: &str,
    sessao_upload: &str,
    deslocamento: i64,
) -> Result<(), ErroEnvio> {
    banco
        .conexao()
        .execute(
            "UPDATE fila_envio SET estado = ?1, sessao_upload = ?2, deslocamento = ?3, atualizado_em = ?4 WHERE id = ?5",
            params![
                EstadoEnvio::Enviando.as_str(),
                sessao_upload,
                deslocamento,
                agora_utc_iso(),
                id
            ],
        )
        .map_err(|e| ErroEnvio::Banco(e.to_string()))?;
    Ok(())
}

fn atualizar_deslocamento(banco: &BancoLocal, id: &str, deslocamento: i64) -> Result<(), ErroEnvio> {
    banco
        .conexao()
        .execute(
            "UPDATE fila_envio SET deslocamento = ?1, atualizado_em = ?2 WHERE id = ?3",
            params![deslocamento, agora_utc_iso(), id],
        )
        .map_err(|e| ErroEnvio::Banco(e.to_string()))?;
    Ok(())
}

fn marcar_enviado(banco: &BancoLocal, id: &str, file_id: &str) -> Result<(), ErroEnvio> {
    banco
        .conexao()
        .execute(
            "UPDATE fila_envio SET estado = ?1, file_id_drive = ?2, atualizado_em = ?3 WHERE id = ?4",
            params![EstadoEnvio::Enviado.as_str(), file_id, agora_utc_iso(), id],
        )
        .map_err(|e| ErroEnvio::Banco(e.to_string()))?;
    Ok(())
}

fn marcar_confirmado(banco: &BancoLocal, id: &str, file_id: &str) -> Result<(), ErroEnvio> {
    banco
        .conexao()
        .execute(
            "UPDATE fila_envio SET estado = ?1, file_id_drive = ?2, ultimo_erro = NULL, atualizado_em = ?3 WHERE id = ?4",
            params![EstadoEnvio::Confirmado.as_str(), file_id, agora_utc_iso(), id],
        )
        .map_err(|e| ErroEnvio::Banco(e.to_string()))?;
    Ok(())
}

fn registrar_falha(banco: &BancoLocal, id: &str, msg: &str) -> Result<(), ErroEnvio> {
    banco
        .conexao()
        .execute(
            "UPDATE fila_envio SET tentativas = tentativas + 1, ultimo_erro = ?1, atualizado_em = ?2 WHERE id = ?3",
            params![msg, agora_utc_iso(), id],
        )
        .map_err(|e| ErroEnvio::Banco(e.to_string()))?;
    Ok(())
}
