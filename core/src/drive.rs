//! Cliente Google OAuth PKCE + Drive REST v3,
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

/// Permissão à parte, só de leitura e só se a pessoa a pedir: ver a lista das suas planilhas e lê-las.
/// Fica num token próprio. O da sincronização continua a ver apenas o que o app criou, por isso nada
/// fora da pasta do app pode ser gravado nem confundido com a pasta dele.
pub const ESCOPOS_PLANILHAS: &[&str] = &[
    "https://www.googleapis.com/auth/drive.metadata.readonly",
    "https://www.googleapis.com/auth/spreadsheets.readonly",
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

/// Dados públicos da conta Google mostrados nas Configurações.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PerfilConta {
    pub email: String,
    pub nome: String,
    pub foto_url: String,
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
    escopos: &[&str],
    conta: Option<&str>,
) -> Result<String, ErroDrive> {
    let mut url = Url::parse(auth_endpoint)
        .map_err(|e| ErroDrive::Validacao(format!("URL inválida: {e}")))?;
    let scope = escopos.join(" ");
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
    if let Some(email) = conta {
        url.query_pairs_mut().append_pair("login_hint", email);
    }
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

pub trait CofreCredenciais: Send + Sync {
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
    /// O que a pessoa aceitou de verdade: ela pode desmarcar permissões na tela do Google.
    #[serde(default)]
    pub scope: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct PlanilhaDrive {
    pub id: String,
    #[serde(rename = "name", alias = "nome")]
    pub nome: String,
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
    pub upload_base_url: String,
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
            .timeout(Duration::from_secs(60))
            .build()
            .map_err(|e| ErroDrive::Rede(e.to_string()))?;
        let base_str: String = drive_base_url.into();
        let upload_base_url = if base_str.contains("googleapis.com/drive/v3") {
            base_str.replace("googleapis.com/drive/v3", "googleapis.com/upload/drive/v3")
        } else {
            format!("{}/upload", base_str.trim_end_matches('/'))
        };
        Ok(Self {
            http,
            token_url: token_url.into(),
            drive_base_url: base_str,
            upload_base_url,
            client_id: client_id.into(),
            client_secret: client_secret.into(),
            access_token: String::new(),
        })
    }

    pub fn com_upload_base_url(mut self, upload_base_url: impl Into<String>) -> Self {
        self.upload_base_url = upload_base_url.into();
        self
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

    /// Consulta o e-mail da conta Google autenticada no endpoint `userinfo`.
    pub async fn obter_email_usuario(
        &mut self,
        userinfo_url: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<String, ErroDrive> {
        Ok(self.obter_perfil_usuario(userinfo_url, cofre).await?.email)
    }

    /// Nome, e-mail e endereço da foto da conta (escopos `openid email profile`, não sensíveis).
    pub async fn obter_perfil_usuario(
        &mut self,
        userinfo_url: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<PerfilConta, ErroDrive> {
        for tentativa in 0..2 {
            let resp = self
                .http
                .get(userinfo_url)
                .bearer_auth(&self.access_token)
                .send()
                .await
                .map_err(|e| ErroDrive::Rede(e.to_string()))?;
            match mapear_erro_drive(resp).await {
                Ok(json) => {
                    let texto = |k: &str| json.get(k).and_then(|v| v.as_str()).map(str::trim).unwrap_or("").to_string();
                    let email = texto("email");
                    if email.is_empty() {
                        return Err(ErroDrive::Rede("E-mail da conta ausente na resposta.".into()));
                    }
                    return Ok(PerfilConta { email, nome: texto("name"), foto_url: texto("picture") });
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

    /// Planilhas Google que o token deixa ver, da mais recente à mais antiga: com `drive.file`, só as já
    /// escolhidas; com [`ESCOPOS_PLANILHAS`], todas. O filtro é feito no Google: outros arquivos nem chegam aqui.
    pub async fn listar_planilhas(&mut self, cofre: &dyn CofreCredenciais) -> Result<Vec<PlanilhaDrive>, ErroDrive> {
        const MAX_PAGINAS: usize = 10;
        let url = format!("{}/files", self.drive_base_url.trim_end_matches('/'));
        let mut lista = Vec::new();
        let mut pagina: Option<String> = None;
        let mut renovou = false;
        for _ in 0..=MAX_PAGINAS {
            let mut pedido = self.http.get(&url).bearer_auth(&self.access_token).query(&[
                ("q", "mimeType='application/vnd.google-apps.spreadsheet' and trashed=false"),
                ("fields", "nextPageToken,files(id,name)"),
                ("orderBy", "modifiedTime desc"),
                ("pageSize", "200"),
                ("supportsAllDrives", "true"),
                ("includeItemsFromAllDrives", "true"),
            ]);
            if let Some(p) = &pagina {
                pedido = pedido.query(&[("pageToken", p)]);
            }
            let resp = pedido.send().await.map_err(|e| ErroDrive::Rede(e.to_string()))?;
            match mapear_erro_drive(resp).await {
                Ok(json) => {
                    lista.extend(json.get("files").and_then(|v| v.as_array()).into_iter().flatten().filter_map(|item| {
                        Some(PlanilhaDrive {
                            id: item.get("id")?.as_str()?.to_string(),
                            nome: item.get("name")?.as_str()?.to_string(),
                        })
                    }));
                    pagina = json.get("nextPageToken").and_then(|v| v.as_str()).map(ToString::to_string);
                    if pagina.is_none() {
                        break;
                    }
                }
                Err(ErroDrive::NaoAutorizado) if !renovou => {
                    renovou = true;
                    self.renovar_token(cofre).await?;
                }
                Err(e) => return Err(e),
            }
        }
        Ok(lista)
    }

    /// Garante uma pasta dentro de `pai_id` identificando primeiro por `id_conhecido` ou `appProperties`.
    pub async fn garantir_pasta_com_propriedade(
        &mut self,
        nome: &str,
        pai_id: &str,
        id_conhecido: Option<&str>,
        prop_chave: Option<(&str, &str)>,
        cofre: &dyn CofreCredenciais,
    ) -> Result<String, ErroDrive> {
        if let Some(id_ant) = id_conhecido.filter(|s| !s.is_empty()) {
            if let Ok(Some(meta)) = self
                .consultar_arquivo_meta(id_ant, "id,name,trashed,appProperties", cofre)
                .await
            {
                // Até à 0.20 duas obras com o mesmo nome podiam partilhar a pasta: fica com ela só a dona.
                let de_outra = prop_chave.is_some_and(|(k, v)| {
                    meta.pointer(&format!("/appProperties/{k}")).and_then(|x| x.as_str()).is_some_and(|x| x != v)
                });
                if !de_outra && !meta.get("trashed").and_then(|v| v.as_bool()).unwrap_or(false) {
                    if meta.get("name").and_then(|v| v.as_str()) != Some(nome) {
                        let _ = self.renomear_arquivo(id_ant, nome, cofre).await;
                    }
                    return Ok(id_ant.to_string());
                }
            }
        }

        let files_url = format!("{}/files", self.drive_base_url.trim_end_matches('/'));
        if let Some((pk, pv)) = prop_chave {
            let q_prop = format!(
                "'{}' in parents and mimeType='application/vnd.google-apps.folder' and trashed=false and appProperties has {{ key='{}' and value='{}' }}",
                pai_id,
                pk.replace('\'', "\\'"),
                pv.replace('\'', "\\'")
            );
            if let Some(arq) = self.buscar_primeiro_arquivo(&files_url, &q_prop, "files(id,name)", cofre).await? {
                if let Some(id) = arq.get("id").and_then(|v| v.as_str()) {
                    if arq.get("name").and_then(|v| v.as_str()) != Some(nome) {
                        let _ = self.renomear_arquivo(id, nome, cofre).await;
                    }
                    return Ok(id.to_string());
                }
            }
        }

        let q_nome = format!(
            "'{}' in parents and name='{}' and mimeType='application/vnd.google-apps.folder' and trashed=false",
            pai_id,
            nome.replace('\'', "\\'")
        );
        // Uma obra nunca ocupa uma pasta só por ter o mesmo nome (pode ser de outra obra), nem uma
        // subpasta ocupa a de um apartamento: só se aproveita pasta que não seja de ninguém.
        let de_obra = prop_chave.is_some_and(|(k, _)| k == "obraId");
        if !de_obra {
            if let Some(arq) = self.buscar_primeiro_arquivo(&files_url, &q_nome, "files(id,name,appProperties)", cofre).await? {
                let livre = ["obraId", "subpastaObra"].iter().all(|k| arq.pointer(&format!("/appProperties/{k}")).is_none());
                if let Some(id) = arq.get("id").and_then(|v| v.as_str()).filter(|_| livre) {
                    return Ok(id.to_string());
                }
            }
        }

        for tentativa in 0..2 {
            let mut corpo = serde_json::json!({
                "name": nome,
                "mimeType": "application/vnd.google-apps.folder",
                "parents": [pai_id],
            });
            if let Some((pk, pv)) = prop_chave {
                corpo["appProperties"] = serde_json::json!({ pk: pv });
            }
            let resp = self
                .http
                .post(format!("{files_url}?fields=id"))
                .bearer_auth(&self.access_token)
                .json(&corpo)
                .send()
                .await
                .map_err(|e| ErroDrive::Rede(e.to_string()))?;
            match mapear_erro_drive(resp).await {
                Ok(json) => {
                    return json
                        .get("id")
                        .and_then(|v| v.as_str())
                        .map(ToString::to_string)
                        .ok_or_else(|| ErroDrive::Rede("Resposta sem id ao criar pasta".into()));
                }
                Err(ErroDrive::NaoAutorizado) if tentativa == 0 => {
                    self.renovar_token(cofre).await?;
                }
                Err(e) => return Err(e),
            }
        }
        Err(ErroDrive::NaoAutorizado)
    }

    pub async fn consultar_arquivo_meta(
        &mut self,
        file_id: &str,
        fields: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<Option<serde_json::Value>, ErroDrive> {
        let url = format!("{}/files/{file_id}", self.drive_base_url.trim_end_matches('/'));
        for tentativa in 0..2 {
            let resp = self
                .http
                .get(&url)
                .bearer_auth(&self.access_token)
                .query(&[("fields", fields)])
                .send()
                .await
                .map_err(|e| ErroDrive::Rede(e.to_string()))?;
            if resp.status().as_u16() == 404 {
                return Ok(None);
            }
            match mapear_erro_drive(resp).await {
                Ok(v) => return Ok(Some(v)),
                Err(ErroDrive::NaoAutorizado) if tentativa == 0 => {
                    self.renovar_token(cofre).await?;
                }
                Err(e) => return Err(e),
            }
        }
        Err(ErroDrive::NaoAutorizado)
    }

    async fn renomear_arquivo(
        &mut self,
        file_id: &str,
        novo_nome: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<(), ErroDrive> {
        let url = format!("{}/files/{file_id}", self.drive_base_url.trim_end_matches('/'));
        let corpo = serde_json::json!({ "name": novo_nome });
        for tentativa in 0..2 {
            let resp = self
                .http
                .patch(&url)
                .bearer_auth(&self.access_token)
                .json(&corpo)
                .send()
                .await
                .map_err(|e| ErroDrive::Rede(e.to_string()))?;
            match mapear_erro_drive(resp).await {
                Ok(_) => return Ok(()),
                Err(ErroDrive::NaoAutorizado) if tentativa == 0 => {
                    self.renovar_token(cofre).await?;
                }
                Err(e) => return Err(e),
            }
        }
        Err(ErroDrive::NaoAutorizado)
    }

    async fn buscar_primeiro_arquivo(
        &mut self,
        files_url: &str,
        q: &str,
        fields: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<Option<serde_json::Value>, ErroDrive> {
        for tentativa in 0..2 {
            let resp = self
                .http
                .get(files_url)
                .bearer_auth(&self.access_token)
                .query(&[("q", q), ("fields", fields)])
                .send()
                .await
                .map_err(|e| ErroDrive::Rede(e.to_string()))?;
            match mapear_erro_drive(resp).await {
                Ok(json) => {
                    return Ok(json
                        .get("files")
                        .and_then(|v| v.as_array())
                        .and_then(|arr| arr.first())
                        .cloned());
                }
                Err(ErroDrive::NaoAutorizado) if tentativa == 0 => {
                    self.renovar_token(cofre).await?;
                }
                Err(e) => return Err(e),
            }
        }
        Err(ErroDrive::NaoAutorizado)
    }

    /// Envia um arquivo binário para o Drive e só retorna `Ok(file_id)` depois de confirmar `md5Checksum` + `size`.
    #[allow(clippy::too_many_arguments)]
    pub async fn enviar_arquivo_e_confirmar(
        &mut self,
        pasta_pai_id: &str,
        nome_arquivo: &str,
        mime: &str,
        bytes: &[u8],
        obra_id: &str,
        item_id: &str,
        sha256: &str,
        md5_local: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<String, ErroDrive> {
        let files_url = format!("{}/files", self.drive_base_url.trim_end_matches('/'));
        let q_dup = format!(
            "'{}' in parents and trashed=false and appProperties has {{ key='itemId' and value='{}' }}",
            pasta_pai_id,
            item_id.replace('\'', "\\'")
        );
        if let Some(exist) = self
            .buscar_primeiro_arquivo(&files_url, &q_dup, "files(id,md5Checksum,size)", cofre)
            .await?
        {
            let id = exist.get("id").and_then(|v| v.as_str()).unwrap_or("");
            let md5_rem = exist.get("md5Checksum").and_then(|v| v.as_str()).unwrap_or("");
            let size_rem = exist
                .get("size")
                .and_then(|v| v.as_str())
                .and_then(|s| s.parse::<u64>().ok());
            if !id.is_empty()
                && md5_rem.eq_ignore_ascii_case(md5_local)
                && size_rem == Some(bytes.len() as u64)
            {
                return Ok(id.to_string());
            }
        }

        let meta_json = serde_json::json!({
            "name": nome_arquivo,
            "parents": [pasta_pai_id],
            "appProperties": {
                "obraId": obra_id,
                "itemId": item_id,
                "sha256": sha256,
            }
        })
        .to_string();

        const LIMITE_MULTIPART: usize = 4 * 1024 * 1024;
        let id_enviado = if bytes.len() <= LIMITE_MULTIPART {
            self.upload_multipart(&meta_json, mime, bytes, None, cofre)
                .await?
        } else {
            self.upload_resumable(&meta_json, mime, bytes, cofre).await?
        };

        let meta_remota = self
            .consultar_arquivo_meta(&id_enviado, "id,md5Checksum,size", cofre)
            .await?
            .ok_or_else(|| ErroDrive::Rede("Arquivo não encontrado ao confirmar upload no Drive.".into()))?;
        let md5_remoto = meta_remota
            .get("md5Checksum")
            .and_then(|v| v.as_str())
            .unwrap_or("");
        let size_remoto = meta_remota
            .get("size")
            .and_then(|v| v.as_str())
            .and_then(|s| s.parse::<u64>().ok());
        if !md5_remoto.eq_ignore_ascii_case(md5_local) || size_remoto != Some(bytes.len() as u64) {
            return Err(ErroDrive::Validacao(format!(
                "Checksum ou tamanho divergente ao confirmar {nome_arquivo} no Drive."
            )));
        }
        Ok(id_enviado)
    }

    pub async fn enviar_ou_atualizar_json(
        &mut self,
        pasta_pai_id: &str,
        nome_arquivo: &str,
        json_bytes: &[u8],
        file_id_existente: Option<&str>,
        app_props: Option<serde_json::Value>,
        cofre: &dyn CofreCredenciais,
    ) -> Result<String, ErroDrive> {
        let files_url = format!("{}/files", self.drive_base_url.trim_end_matches('/'));
        let alvo = if let Some(id) = file_id_existente.filter(|s| !s.is_empty()) {
            Some(id.to_string())
        } else {
            let q = format!(
                "'{}' in parents and name='{}' and trashed=false",
                pasta_pai_id,
                nome_arquivo.replace('\'', "\\'")
            );
            self.buscar_primeiro_arquivo(&files_url, &q, "files(id)", cofre)
                .await?
                .and_then(|v| v.get("id").and_then(|s| s.as_str()).map(ToString::to_string))
        };

        let mut meta = serde_json::json!({ "name": nome_arquivo });
        if alvo.is_none() {
            meta["parents"] = serde_json::json!([pasta_pai_id]);
        }
        if let Some(props) = app_props {
            meta["appProperties"] = props;
        }
        self.upload_multipart(&meta.to_string(), "application/json", json_bytes, alvo.as_deref(), cofre)
            .await
    }

    async fn upload_multipart(
        &mut self,
        metadata_json: &str,
        mime: &str,
        bytes: &[u8],
        atualizar_file_id: Option<&str>,
        cofre: &dyn CofreCredenciais,
    ) -> Result<String, ErroDrive> {
        let base = self.upload_base_url.trim_end_matches('/');
        let url = match atualizar_file_id {
            Some(id) => format!("{base}/files/{id}?uploadType=multipart&fields=id"),
            None => format!("{base}/files?uploadType=multipart&fields=id"),
        };
        let boundary = format!("obra_{}", uuid::Uuid::new_v4());
        let mut corpo = Vec::with_capacity(metadata_json.len() + bytes.len() + 256);
        corpo.extend_from_slice(
            format!("--{boundary}\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n{metadata_json}\r\n")
                .as_bytes(),
        );
        corpo.extend_from_slice(
            format!("--{boundary}\r\nContent-Type: {mime}\r\n\r\n").as_bytes(),
        );
        corpo.extend_from_slice(bytes);
        corpo.extend_from_slice(format!("\r\n--{boundary}--").as_bytes());
        let content_type = format!("multipart/related; boundary={boundary}");

        for tentativa in 0..2 {
            let req = if atualizar_file_id.is_some() {
                self.http.patch(&url)
            } else {
                self.http.post(&url)
            };
            let resp = req
                .bearer_auth(&self.access_token)
                .header("Content-Type", &content_type)
                .body(corpo.clone())
                .send()
                .await
                .map_err(|e| ErroDrive::Rede(e.to_string()))?;
            match mapear_erro_drive(resp).await {
                Ok(json) => {
                    return json
                        .get("id")
                        .and_then(|v| v.as_str())
                        .map(ToString::to_string)
                        .ok_or_else(|| ErroDrive::Rede("Resposta sem id no upload multipart".into()));
                }
                Err(ErroDrive::NaoAutorizado) if tentativa == 0 => {
                    self.renovar_token(cofre).await?;
                }
                Err(e) => return Err(e),
            }
        }
        Err(ErroDrive::NaoAutorizado)
    }

    async fn upload_resumable(
        &mut self,
        metadata_json: &str,
        mime: &str,
        bytes: &[u8],
        cofre: &dyn CofreCredenciais,
    ) -> Result<String, ErroDrive> {
        let base = self.upload_base_url.trim_end_matches('/');
        let init_url = format!("{base}/files?uploadType=resumable&fields=id");
        let mut session_url = None;
        for tentativa in 0..2 {
            let resp = self
                .http
                .post(&init_url)
                .bearer_auth(&self.access_token)
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("X-Upload-Content-Type", mime)
                .header("X-Upload-Content-Length", bytes.len().to_string())
                .body(metadata_json.to_string())
                .send()
                .await
                .map_err(|e| ErroDrive::Rede(e.to_string()))?;
            let status = resp.status().as_u16();
            if status == 401 && tentativa == 0 {
                self.renovar_token(cofre).await?;
                continue;
            }
            if !resp.status().is_success() {
                return Err(mapear_erro_drive(resp).await.unwrap_err());
            }
            session_url = resp
                .headers()
                .get("location")
                .and_then(|v| v.to_str().ok())
                .map(ToString::to_string);
            break;
        }
        let session_url = session_url.ok_or_else(|| ErroDrive::Rede("Cabeçalho Location ausente no upload resumível".into()))?;
        let resp = self
            .http
            .put(&session_url)
            .header("Content-Type", mime)
            .body(bytes.to_vec())
            .send()
            .await
            .map_err(|e| ErroDrive::Rede(e.to_string()))?;
        let json = mapear_erro_drive(resp).await?;
        json.get("id")
            .and_then(|v| v.as_str())
            .map(ToString::to_string)
            .ok_or_else(|| ErroDrive::Rede("Resposta sem id no upload resumível".into()))
    }

    /// Lista subpastas de `pai_id` no Drive ignorando `_CONFIG` e `_LIXEIRA`.
    /// `so_obras`: só as marcadas com `obraId` (os apartamentos dentro da pasta do prédio).
    pub async fn listar_pastas_filhas(
        &mut self,
        pai_id: &str,
        so_obras: bool,
        cofre: &dyn CofreCredenciais,
    ) -> Result<Vec<(String, String)>, ErroDrive> {
        let files_url = format!("{}/files", self.drive_base_url.trim_end_matches('/'));
        let q = format!(
            "'{pai_id}' in parents and mimeType='application/vnd.google-apps.folder' and trashed=false"
        );
        let mut saida = Vec::new();
        let mut page_token: Option<String> = None;

        loop {
            let mut sucesso = None;
            for tentativa in 0..2 {
                let mut req = self
                    .http
                    .get(&files_url)
                    .bearer_auth(&self.access_token)
                    .query(&[
                        ("q", q.as_str()),
                        ("fields", "nextPageToken,files(id,name,appProperties)"),
                        ("pageSize", "200"),
                    ]);
                if let Some(pt) = page_token.as_deref() {
                    req = req.query(&[("pageToken", pt)]);
                }
                let resp = req.send().await.map_err(|e| ErroDrive::Rede(e.to_string()))?;
                match mapear_erro_drive(resp).await {
                    Ok(json) => {
                        sucesso = Some(json);
                        break;
                    }
                    Err(ErroDrive::NaoAutorizado) if tentativa == 0 => {
                        self.renovar_token(cofre).await?;
                    }
                    Err(e) => return Err(e),
                }
            }
            let json = sucesso.ok_or(ErroDrive::NaoAutorizado)?;
            if let Some(arr) = json.get("files").and_then(|v| v.as_array()) {
                for item in arr {
                    let id = item.get("id").and_then(|v| v.as_str()).unwrap_or("");
                    let nome = item.get("name").and_then(|v| v.as_str()).unwrap_or("");
                    let serve = !so_obras || item.pointer("/appProperties/obraId").is_some();
                    if serve && !id.is_empty() && !nome.is_empty() && nome != "_CONFIG" && nome != "_LIXEIRA" {
                        saida.push((id.to_string(), nome.to_string()));
                    }
                }
            }
            page_token = json
                .get("nextPageToken")
                .and_then(|v| v.as_str())
                .filter(|s| !s.is_empty())
                .map(ToString::to_string);
            if page_token.is_none() {
                break;
            }
        }
        Ok(saida)
    }

    pub async fn buscar_arquivo_por_nome(
        &mut self,
        pai_id: &str,
        nome: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<Option<String>, ErroDrive> {
        let files_url = format!("{}/files", self.drive_base_url.trim_end_matches('/'));
        let q = format!(
            "'{pai_id}' in parents and name='{}' and trashed=false",
            nome.replace('\'', "\\'")
        );
        Ok(self
            .buscar_primeiro_arquivo(&files_url, &q, "files(id)", cofre)
            .await?
            .and_then(|v| v.get("id").and_then(|s| s.as_str()).map(ToString::to_string)))
    }

    pub async fn baixar_arquivo_bytes(
        &mut self,
        file_id: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<Vec<u8>, ErroDrive> {
        let url = format!("{}/files/{file_id}", self.drive_base_url.trim_end_matches('/'));
        for tentativa in 0..2 {
            let resp = self
                .http
                .get(&url)
                .bearer_auth(&self.access_token)
                .query(&[("alt", "media")])
                .send()
                .await
                .map_err(|e| ErroDrive::Rede(e.to_string()))?;
            let status = resp.status().as_u16();
            if status == 401 && tentativa == 0 {
                self.renovar_token(cofre).await?;
                continue;
            }
            if status == 404 {
                return Err(ErroDrive::NaoEncontrado);
            }
            if status == 429 {
                return Err(ErroDrive::RateLimited);
            }
            if !resp.status().is_success() {
                return Err(ErroDrive::Rede(format!("Status HTTP {status} ao baixar arquivo")));
            }
            let bytes = resp.bytes().await.map_err(|e| ErroDrive::Rede(e.to_string()))?;
            return Ok(bytes.to_vec());
        }
        Err(ErroDrive::NaoAutorizado)
    }

    /// Lista todos os filhos diretos de uma pasta no Drive exceto `_CONFIG`.
    pub async fn listar_filhos_limpeza_drive(
        &mut self,
        pai_id: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<Vec<(String, String)>, ErroDrive> {
        let files_url = format!("{}/files", self.drive_base_url.trim_end_matches('/'));
        let q = format!("'{pai_id}' in parents and trashed=false");
        let mut saida = Vec::new();
        let mut page_token: Option<String> = None;

        loop {
            let mut sucesso = None;
            for tentativa in 0..2 {
                let mut req = self
                    .http
                    .get(&files_url)
                    .bearer_auth(&self.access_token)
                    .query(&[
                        ("q", q.as_str()),
                        ("fields", "nextPageToken,files(id,name)"),
                        ("pageSize", "200"),
                    ]);
                if let Some(pt) = page_token.as_deref() {
                    req = req.query(&[("pageToken", pt)]);
                }
                let resp = req.send().await.map_err(|e| ErroDrive::Rede(e.to_string()))?;
                match mapear_erro_drive(resp).await {
                    Ok(json) => {
                        sucesso = Some(json);
                        break;
                    }
                    Err(ErroDrive::NaoAutorizado) if tentativa == 0 => {
                        self.renovar_token(cofre).await?;
                    }
                    Err(e) => return Err(e),
                }
            }
            let json = sucesso.ok_or(ErroDrive::NaoAutorizado)?;
            if let Some(arr) = json.get("files").and_then(|v| v.as_array()) {
                for item in arr {
                    let id = item.get("id").and_then(|v| v.as_str()).unwrap_or("");
                    let nome = item.get("name").and_then(|v| v.as_str()).unwrap_or("");
                    if !id.is_empty() && !nome.is_empty() && nome != "_CONFIG" {
                        saida.push((id.to_string(), nome.to_string()));
                    }
                }
            }
            page_token = json
                .get("nextPageToken")
                .and_then(|v| v.as_str())
                .filter(|s| !s.is_empty())
                .map(ToString::to_string);
            if page_token.is_none() {
                break;
            }
        }
        Ok(saida)
    }

    /// Exclui um arquivo ou pasta no Drive pelo `file_id` (escopo `drive.file`).
    pub async fn excluir_arquivo(
        &mut self,
        file_id: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<(), ErroDrive> {
        let url = format!("{}/files/{file_id}", self.drive_base_url.trim_end_matches('/'));
        for tentativa in 0..2 {
            let resp = self
                .http
                .delete(&url)
                .bearer_auth(&self.access_token)
                .send()
                .await
                .map_err(|e| ErroDrive::Rede(e.to_string()))?;
            let status = resp.status().as_u16();
            if status == 401 && tentativa == 0 {
                self.renovar_token(cofre).await?;
                continue;
            }
            if status == 200 || status == 204 || status == 404 {
                return Ok(());
            }
            return Err(mapear_erro_drive(resp).await.unwrap_err());
        }
        Err(ErroDrive::NaoAutorizado)
    }

    /// Põe um arquivo na lixeira do Drive (recuperável por 30 dias), em vez de apagar de vez.
    pub async fn mandar_para_lixeira(
        &mut self,
        file_id: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<(), ErroDrive> {
        let url = format!("{}/files/{file_id}", self.drive_base_url.trim_end_matches('/'));
        for tentativa in 0..2 {
            let resp = self
                .http
                .patch(&url)
                .bearer_auth(&self.access_token)
                .json(&serde_json::json!({ "trashed": true }))
                .send()
                .await
                .map_err(|e| ErroDrive::Rede(e.to_string()))?;
            let status = resp.status().as_u16();
            if status == 401 && tentativa == 0 {
                self.renovar_token(cofre).await?;
                continue;
            }
            if status == 200 || status == 404 {
                return Ok(());
            }
            return Err(mapear_erro_drive(resp).await.unwrap_err());
        }
        Err(ErroDrive::NaoAutorizado)
    }

    /// Procura em todo o Drive da app (o id da obra é único): a pasta pode estar dentro da de um prédio.
    pub async fn buscar_pasta_por_obra_id(
        &mut self,
        obra_id: &str,
        cofre: &dyn CofreCredenciais,
    ) -> Result<Option<String>, ErroDrive> {
        let files_url = format!("{}/files", self.drive_base_url.trim_end_matches('/'));
        let q = format!(
            "mimeType='application/vnd.google-apps.folder' and trashed=false and appProperties has {{ key='obraId' and value='{}' }}",
            obra_id.replace('\'', "\\'")
        );
        let encontrado = self
            .buscar_primeiro_arquivo(&files_url, &q, "files(id)", cofre)
            .await?;
        Ok(encontrado
            .and_then(|v| v.get("id").and_then(|x| x.as_str()).map(ToString::to_string)))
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
