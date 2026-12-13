//! Cliente Google OAuth PKCE + Drive REST v3 (`especificacao/05-GOOGLE.md`),
//! sempre opcional para o uso local e usando estritamente o escopo `drive.file`.

use std::collections::HashMap;
use std::io::{BufRead, BufReader, Write};
use std::net::TcpListener;
use std::time::Duration;

use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use base64::Engine;
use rand::rngs::OsRng;
use rand::RngCore;
use reqwest::Client;
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use thiserror::Error;
use url::Url;

/// Escopos mínimos não sensíveis (`T-130`). Nunca incluir `https://www.googleapis.com/auth/drive`.
pub const ESCOPOS_MINIMOS: &[&str] = &[
    "openid",
    "email",
    "profile",
    "https://www.googleapis.com/auth/drive.file",
];

#[derive(Debug, Error, PartialEq, Eq)]
pub enum ErroDrive {
    #[error("O acesso ao Drive foi retirado. Entre de novo com o Google.")]
    InvalidGrant,
    #[error("O seu Google Drive está cheio. Libere espaço e toque em Tentar de novo.")]
    StorageQuotaExceeded,
    #[error("Limite temporário de requisições (429/rateLimit). Aguarde alguns segundos.")]
    RateLimited,
    #[error("Pasta ou arquivo não encontrado no Drive (404).")]
    NaoEncontrado,
    #[error("Token expirado ou inválido (401).")]
    NaoAutorizado,
    #[error("Token de mudanças expirado (410/pageToken inválido). Necessária releitura completa.")]
    PageTokenExpirado,
    #[error("Falha no cofre de credenciais do sistema: {0}")]
    Cofre(String),
    #[error("Falha de validação OAuth: {0}")]
    Validacao(String),
    #[error("Erro HTTP ou de rede: {0}")]
    Rede(String),
}

#[derive(Debug, Clone)]
pub struct ParPkce {
    pub code_verifier: String,
    pub code_challenge: String,
    pub state: String,
}

pub fn gerar_pkce() -> ParPkce {
    let mut verifier_bytes = [0u8; 32];
    OsRng.fill_bytes(&mut verifier_bytes);
    let code_verifier = URL_SAFE_NO_PAD.encode(verifier_bytes);

    let mut state_bytes = [0u8; 24];
    OsRng.fill_bytes(&mut state_bytes);
    let state = URL_SAFE_NO_PAD.encode(state_bytes);

    let hash = Sha256::digest(code_verifier.as_bytes());
    let code_challenge = URL_SAFE_NO_PAD.encode(hash);

    ParPkce {
        code_verifier,
        code_challenge,
        state,
    }
}

pub fn construir_url_autorizacao(
    auth_endpoint: &str,
    client_id: &str,
    redirect_uri: &str,
    pkce: &ParPkce,
) -> Result<String, ErroDrive> {
    let mut url = Url::parse(auth_endpoint)
        .map_err(|e| ErroDrive::Validacao(format!("URL inválida: {e}")))?;
    let scope = ESCOPOS_MINIMOS.join(" ");
    url.query_pairs_mut()
        .append_pair("client_id", client_id)
        .append_pair("redirect_uri", redirect_uri)
        .append_pair("response_type", "code")
        .append_pair("scope", &scope)
        .append_pair("code_challenge", &pkce.code_challenge)
        .append_pair("code_challenge_method", "S256")
        .append_pair("state", &pkce.state)
        .append_pair("access_type", "offline")
        .append_pair("prompt", "consent");
    Ok(url.to_string())
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct RetornoOAuth {
    pub code: String,
    pub state: String,
}

pub fn validar_requisicao_callback(
    request_line: &str,
    estado_esperado: &str,
) -> Result<RetornoOAuth, ErroDrive> {
    let mut partes = request_line.split_whitespace();
    let metodo = partes.next().unwrap_or("");
    let alvo = partes.next().unwrap_or("");
    if metodo != "GET" {
        return Err(ErroDrive::Validacao("Método HTTP inválido".into()));
    }
    let url = Url::parse(&format!("http://127.0.0.1{alvo}"))
        .map_err(|_| ErroDrive::Validacao("Caminho de retorno inválido".into()))?;
    let params: HashMap<String, String> = url.query_pairs().into_owned().collect();

    if let Some(err) = params.get("error") {
        return Err(ErroDrive::Validacao(format!("Autorização negada: {err}")));
    }
    let state = params
        .get("state")
        .ok_or_else(|| ErroDrive::Validacao("Parâmetro state ausente".into()))?;
    if state != estado_esperado {
        return Err(ErroDrive::Validacao("Parâmetro state divergente (CSRF)".into()));
    }
    let code = params
        .get("code")
        .filter(|c| !c.is_empty() && c.len() <= 1024)
        .ok_or_else(|| ErroDrive::Validacao("Código de autorização ausente".into()))?;

    Ok(RetornoOAuth {
        code: code.clone(),
        state: state.clone(),
    })
}

pub fn aguardar_callback_local(
    listener: TcpListener,
    estado_esperado: &str,
) -> Result<RetornoOAuth, ErroDrive> {
    let (mut stream, _) = listener
        .accept()
        .map_err(|e| ErroDrive::Rede(format!("Falha ao aceitar conexão: {e}")))?;
    let mut reader = BufReader::new(&stream);
    let mut primeira_linha = String::new();
    reader
        .read_line(&mut primeira_linha)
        .map_err(|e| ErroDrive::Rede(format!("Falha ao ler requisição: {e}")))?;

    let resultado = validar_requisicao_callback(primeira_linha.trim(), estado_esperado);
    let (status, corpo) = match &resultado {
        Ok(_) => (
            "200 OK",
            "<!DOCTYPE html><html lang=\"pt-BR\"><meta charset=\"utf-8\"><title>Obra no Bolso</title><body style=\"font-family:system-ui;padding:2rem\"><h1>Login concluído</h1><p>Você já pode fechar esta aba e voltar ao Obra no Bolso.</p></body></html>",
        ),
        Err(_) => (
            "400 Bad Request",
            "<!DOCTYPE html><html lang=\"pt-BR\"><meta charset=\"utf-8\"><title>Obra no Bolso</title><body style=\"font-family:system-ui;padding:2rem\"><h1>Autorização inválida</h1><p>Feche esta aba e tente novamente pelo aplicativo.</p></body></html>",
        ),
    };
    let resposta = format!(
        "HTTP/1.1 {status}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{corpo}",
        corpo.len()
    );
    let _ = stream.write_all(resposta.as_bytes());
    let _ = stream.flush();
    resultado
}

pub trait CofreCredenciais {
    fn salvar_refresh_token(&self, token: &str) -> Result<(), ErroDrive>;
    fn ler_refresh_token(&self) -> Result<Option<String>, ErroDrive>;
    fn apagar_refresh_token(&self) -> Result<(), ErroDrive>;
}

#[cfg(not(target_os = "android"))]
pub struct CofreSistema {
    pub servico: String,
    pub conta: String,
}

#[cfg(not(target_os = "android"))]
impl CofreSistema {
    pub fn new(servico: impl Into<String>, conta: impl Into<String>) -> Self {
        Self {
            servico: servico.into(),
            conta: conta.into(),
        }
    }
}

#[cfg(not(target_os = "android"))]
impl CofreCredenciais for CofreSistema {
    fn salvar_refresh_token(&self, token: &str) -> Result<(), ErroDrive> {
        let entry = keyring::Entry::new(&self.servico, &self.conta)
            .map_err(|e| ErroDrive::Cofre(e.to_string()))?;
        entry
            .set_password(token)
            .map_err(|e| ErroDrive::Cofre(e.to_string()))
    }

    fn ler_refresh_token(&self) -> Result<Option<String>, ErroDrive> {
        let entry = keyring::Entry::new(&self.servico, &self.conta)
            .map_err(|e| ErroDrive::Cofre(e.to_string()))?;
        match entry.get_password() {
            Ok(v) => Ok(Some(v)),
            Err(keyring::Error::NoEntry) => Ok(None),
            Err(e) => Err(ErroDrive::Cofre(e.to_string())),
        }
    }

    fn apagar_refresh_token(&self) -> Result<(), ErroDrive> {
        let entry = keyring::Entry::new(&self.servico, &self.conta)
            .map_err(|e| ErroDrive::Cofre(e.to_string()))?;
        match entry.delete_credential() {
            Ok(()) | Err(keyring::Error::NoEntry) => Ok(()),
            Err(e) => Err(ErroDrive::Cofre(e.to_string())),
        }
    }
}

#[derive(Debug, Deserialize, Serialize)]
pub struct RespostaToken {
    pub access_token: String,
    #[serde(default)]
    pub refresh_token: Option<String>,
    #[serde(default)]
    pub expires_in: u64,
    #[serde(default)]
    pub token_type: String,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RespostaChanges {
    #[serde(default)]
    pub next_page_token: Option<String>,
    #[serde(default)]
    pub new_start_page_token: Option<String>,
    #[serde(default)]
    pub changes: Vec<ItemChangeDrive>,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ItemChangeDrive {
    #[serde(default)]
    pub file_id: Option<String>,
    #[serde(default)]
    pub removed: bool,
}

#[derive(Debug, Deserialize)]
struct ErroOAuthJson {
    #[serde(default)]
    error: String,
    #[serde(default)]
    error_description: String,
}

#[derive(Debug, Deserialize)]
struct ErroDriveEnvelope {
    error: ErroDriveCorpo,
}

#[derive(Debug, Deserialize)]
struct ErroDriveCorpo {
    #[serde(default)]
    errors: Vec<ErroDriveItem>,
}

#[derive(Debug, Deserialize)]
struct ErroDriveItem {
    #[serde(default)]
    reason: String,
}

pub struct ClienteDrive {
    http: Client,
    pub token_url: String,
    pub drive_base_url: String,
    pub client_id: String,
    pub client_secret: String,
    pub access_token: String,
}

impl ClienteDrive {
    pub fn new(
        token_url: impl Into<String>,
        drive_base_url: impl Into<String>,
        client_id: impl Into<String>,
        client_secret: impl Into<String>,
    ) -> Result<Self, ErroDrive> {
        let http = Client::builder()
            .timeout(Duration::from_secs(30))
            .build()
            .map_err(|e| ErroDrive::Rede(e.to_string()))?;
        Ok(Self {
            http,
            token_url: token_url.into(),
            drive_base_url: drive_base_url.into(),
            client_id: client_id.into(),
            client_secret: client_secret.into(),
            access_token: String::new(),
        })
    }

    pub async fn trocar_codigo_pkce(
        &mut self,
        code: &str,
        redirect_uri: &str,
        code_verifier: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<RespostaToken, ErroDrive> {
        let form = [
            ("client_id", self.client_id.as_str()),
            ("client_secret", self.client_secret.as_str()),
            ("code", code),
            ("code_verifier", code_verifier),
            ("redirect_uri", redirect_uri),
            ("grant_type", "authorization_code"),
        ];
        let resp = self
            .http
            .post(&self.token_url)
            .form(&form)
            .send()
            .await
            .map_err(|e| ErroDrive::Rede(e.to_string()))?;

        let tokens = interpretar_resposta_token(resp).await?;
        self.access_token = tokens.access_token.clone();
        if let Some(rt) = &tokens.refresh_token {
            cofre.salvar_refresh_token(rt)?;
        }
        Ok(tokens)
    }

    pub async fn renovar_token(&mut self, cofre: &dyn CofreCredenciais) -> Result<String, ErroDrive> {
        let refresh = cofre.ler_refresh_token()?.ok_or(ErroDrive::InvalidGrant)?;
        let form = [
            ("client_id", self.client_id.as_str()),
            ("client_secret", self.client_secret.as_str()),
            ("refresh_token", refresh.as_str()),
            ("grant_type", "refresh_token"),
        ];
        let resp = self
            .http
            .post(&self.token_url)
            .form(&form)
            .send()
            .await
            .map_err(|e| ErroDrive::Rede(e.to_string()))?;

        let tokens = interpretar_resposta_token(resp).await?;
        self.access_token = tokens.access_token.clone();
        if let Some(novo_rt) = &tokens.refresh_token {
            cofre.salvar_refresh_token(novo_rt)?;
        }
        Ok(self.access_token.clone())
    }

    /// Garante a existência da pasta raiz padrão ao conectar a conta Google (`OBRA NO BOLSO`).
    pub async fn garantir_pasta_raiz(
        &mut self,
        nome_raiz: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<String, ErroDrive> {
        let url = format!("{}/files", self.drive_base_url.trim_end_matches('/'));
        let q = format!(
            "name='{}' and mimeType='application/vnd.google-apps.folder' and 'root' in parents and trashed=false",
            nome_raiz.replace('\'', "\\'")
        );
        let resp = self
            .http
            .get(&url)
            .bearer_auth(&self.access_token)
            .query(&[("q", q.as_str()), ("fields", "files(id,name)")])
            .send()
            .await
            .map_err(|e| ErroDrive::Rede(e.to_string()))?;

        if let Ok(json) = mapear_erro_drive(resp).await {
            if let Some(id) = json
                .get("files")
                .and_then(|v| v.as_array())
                .and_then(|arr| arr.first())
                .and_then(|f| f.get("id"))
                .and_then(|v| v.as_str())
            {
                return Ok(id.to_string());
            }
        }
        self.criar_pasta(nome_raiz, None, cofre).await
    }

    pub async fn criar_pasta(
        &mut self,
        nome: &str,
        pai_id: Option<&str>,
        cofre: &dyn CofreCredenciais,
    ) -> Result<String, ErroDrive> {
        for tentativa in 0..2 {
            let mut corpo = serde_json::json!({
                "name": nome,
                "mimeType": "application/vnd.google-apps.folder",
            });
            if let Some(pid) = pai_id {
                corpo["parents"] = serde_json::json!([pid]);
            }

            let url = format!("{}/files", self.drive_base_url.trim_end_matches('/'));
            let resp = self
                .http
                .post(&url)
                .bearer_auth(&self.access_token)
                .json(&corpo)
                .send()
                .await
                .map_err(|e| ErroDrive::Rede(e.to_string()))?;

            match mapear_erro_drive(resp).await {
                Ok(json) => {
                    let id = json
                        .get("id")
                        .and_then(|v| v.as_str())
                        .ok_or_else(|| ErroDrive::Rede("Resposta sem id".into()))?;
                    return Ok(id.to_string());
                }
                Err(ErroDrive::NaoAutorizado) if tentativa == 0 => {
                    self.renovar_token(cofre).await?;
                    continue;
                }
                Err(e) => return Err(e),
            }
        }
        Err(ErroDrive::NaoAutorizado)
    }

    /// Consulta a Changes API do Drive tratando `pageToken` expirado (410 Gone) sem perder dados (`T-058`).
    pub async fn listar_mudancas(&self, page_token: &str) -> Result<RespostaChanges, ErroDrive> {
        let url = format!("{}/changes", self.drive_base_url.trim_end_matches('/'));
        let resp = self
            .http
            .get(&url)
            .bearer_auth(&self.access_token)
            .query(&[
                ("pageToken", page_token),
                ("fields", "nextPageToken,newStartPageToken,changes(fileId,removed)"),
            ])
            .send()
            .await
            .map_err(|e| ErroDrive::Rede(e.to_string()))?;

        let status = resp.status().as_u16();
        if status == 410 || status == 400 {
            return Err(ErroDrive::PageTokenExpirado);
        }
        let val = mapear_erro_drive(resp).await?;
        serde_json::from_value(val).map_err(|e| ErroDrive::Rede(e.to_string()))
    }

    pub async fn obter_start_page_token(&self) -> Result<String, ErroDrive> {
        let url = format!("{}/changes/startPageToken", self.drive_base_url.trim_end_matches('/'));
        let resp = self
            .http
            .get(&url)
            .bearer_auth(&self.access_token)
            .send()
            .await
            .map_err(|e| ErroDrive::Rede(e.to_string()))?;
        let val = mapear_erro_drive(resp).await?;
        val.get("startPageToken")
            .and_then(|v| v.as_str())
            .map(ToString::to_string)
            .ok_or_else(|| ErroDrive::Rede("startPageToken ausente".into()))
    }
}

async fn interpretar_resposta_token(resp: reqwest::Response) -> Result<RespostaToken, ErroDrive> {
    let status = resp.status();
    let texto = resp
        .text()
        .await
        .map_err(|e| ErroDrive::Rede(e.to_string()))?;
    if status.is_success() {
        return serde_json::from_str(&texto)
            .map_err(|e| ErroDrive::Rede(format!("JSON de token inválido: {e}")));
    }
    if let Ok(err) = serde_json::from_str::<ErroOAuthJson>(&texto) {
        if err.error == "invalid_grant" {
            return Err(ErroDrive::InvalidGrant);
        }
        return Err(ErroDrive::Rede(format!(
            "{}: {}",
            err.error, err.error_description
        )));
    }
    Err(ErroDrive::Rede(format!("Status {status}")))
}

async fn mapear_erro_drive(resp: reqwest::Response) -> Result<serde_json::Value, ErroDrive> {
    let status = resp.status();
    let texto = resp
        .text()
        .await
        .map_err(|e| ErroDrive::Rede(e.to_string()))?;
    if status.is_success() {
        return serde_json::from_str(&texto)
            .map_err(|e| ErroDrive::Rede(format!("JSON inválido: {e}")));
    }
    if status.as_u16() == 401 {
        return Err(ErroDrive::NaoAutorizado);
    }
    if status.as_u16() == 404 {
        return Err(ErroDrive::NaoEncontrado);
    }
    if status.as_u16() == 429 {
        return Err(ErroDrive::RateLimited);
    }
    if status.as_u16() == 403 {
        if let Ok(env) = serde_json::from_str::<ErroDriveEnvelope>(&texto) {
            for item in env.error.errors {
                if item.reason == "storageQuotaExceeded" {
                    return Err(ErroDrive::StorageQuotaExceeded);
                }
                if item.reason == "userRateLimitExceeded" || item.reason == "rateLimitExceeded" {
                    return Err(ErroDrive::RateLimited);
                }
            }
        }
    }
    Err(ErroDrive::Rede(format!("Status HTTP {status}")))
}
