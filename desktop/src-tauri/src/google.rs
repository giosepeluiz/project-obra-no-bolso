//! Autenticação OAuth 2.0 PKCE + integração Google Drive (`drive.file`) no Desktop.
//! Tokens de renovação ficam exclusivamente no cofre do sistema (`keyring`); nunca em arquivos ou SQLite.

use std::collections::HashMap;
use std::io::{BufRead, BufReader, Read, Write};
use std::net::TcpListener;
use std::path::Path;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{mpsc, Arc};
use std::time::{Duration, Instant};

use chrono::Local;
use obra_core::drive::{
    construir_url_autorizacao, gerar_pkce, validar_requisicao_callback, ClienteDrive,
    CofreCredenciais, CofreSistema, ErroDrive, PerfilConta, PlanilhaDrive, ESCOPOS_MINIMOS, ESCOPOS_PLANILHAS,
};
use obra_core::upload::md5_hex;
use obra_core::items::ItensObra;
use obra_core::model::{
    agora_utc_iso, Anexo, CampoVersionado, Conferencia, ConfigSincronizada,
    ContextoFoto, CoordenadaCapturada, DadosObra, DesenhoMeta, Equipamento, EstadoObra, Foto,
    Localizacao, MidiaNota, Nota, Obra, OrigemEquipamento, OrigemNota, OrigemPlanilhaObra,
    PlanilhaVinculada, TipoNota, TipoObra, VideoAcesso, ESQUEMA_ATUAL,
};
use obra_core::spreadsheet::{
    chave_canonica_planilha, extrair_obras_da_aba, filtrar_linhas_agenda,
    id_deterministico_planilha, inferir_ano_planilha, link_pasta_drive, selecionar_abas_atuais_e_futuras,
    validar_formato_planilha, ClientePlanilhaSomenteLeitura, TipoNotaPlanilha,
};
use obra_core::sync::{merge_obra, reconstruir_indice};
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use tauri::{Manager, State};

use crate::commands::{extrair_id_planilha, gravar_nova_obra, NovaObraInput};
use crate::state::{ErroDesktop, EstadoApp};

const SHEETS_BASE_URL: &str = "https://sheets.googleapis.com/v4";

const AUTH_ENDPOINT: &str = "https://accounts.google.com/o/oauth2/v2/auth";
const TOKEN_ENDPOINT: &str = "https://oauth2.googleapis.com/token";
const DRIVE_BASE_URL: &str = "https://www.googleapis.com/drive/v3";
const USERINFO_ENDPOINT: &str = "https://www.googleapis.com/oauth2/v3/userinfo";
const SERVICO_COFRE: &str = "de.arqueirover.obranobolso";
const CONTA_COFRE: &str = "google-drive";
const CONTA_COFRE_PLANILHAS: &str = "google-planilhas-leitura";
const TIMEOUT_LOGIN_SEGS: u64 = 180;
const ARQUIVO_PERFIL: &str = "perfil_google.json";
/// Foto de perfil até 512 KB, e só dos servidores de imagem do Google.
const MAX_FOTO_BYTES: usize = 512 * 1024;

/// Marcado quando o Google recusa a renovação do acesso (`invalid_grant`): a conta continua
/// ligada nas Configurações, mas é preciso tocar em "Reconectar". Os dados não são apagados.
static PRECISA_RECONECTAR: AtomicBool = AtomicBool::new(false);

/// Nome e foto da conta, guardados só neste computador (a foto vai em `data:` para a CSP).
#[derive(Debug, Clone, Default, Serialize, Deserialize, PartialEq, Eq)]
pub struct PerfilGoogle {
    #[serde(default)]
    pub nome: String,
    #[serde(default)]
    pub foto: Option<String>,
}

pub fn ler_perfil_google(estado: &EstadoApp) -> PerfilGoogle {
    std::fs::read(estado.dir_dados.join(ARQUIVO_PERFIL))
        .ok()
        .and_then(|b| serde_json::from_slice(&b).ok())
        .unwrap_or_default()
}

/// A conta está ligada mas o acesso caiu (o Google recusou a renovação ou o cofre do sistema não tem o token).
pub fn precisa_reconectar(conectado: bool) -> bool {
    if !conectado {
        return false;
    }
    PRECISA_RECONECTAR.load(Ordering::Relaxed) || !matches!(cofre_padrao().ler_refresh_token(), Ok(Some(_)))
}

/// Só aceita fotos servidas por HTTPS pelos domínios de imagem do Google.
pub(crate) fn url_foto_confiavel(url: &str) -> bool {
    reqwest::Url::parse(url).is_ok_and(|u| {
        u.scheme() == "https"
            && u.host_str().is_some_and(|h| h == "googleusercontent.com" || h.ends_with(".googleusercontent.com"))
    })
}

async fn baixar_foto_perfil(url: &str) -> Option<String> {
    use base64::Engine as _;
    if !url_foto_confiavel(url) {
        return None;
    }
    let cliente = reqwest::Client::builder().timeout(Duration::from_secs(10)).build().ok()?;
    let resp = cliente.get(url).send().await.ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let tipo = resp
        .headers()
        .get(reqwest::header::CONTENT_TYPE)
        .and_then(|v| v.to_str().ok())
        .unwrap_or("")
        .to_ascii_lowercase();
    let mime = ["image/jpeg", "image/png", "image/webp"].into_iter().find(|m| tipo.starts_with(m))?;
    let bytes = resp.bytes().await.ok()?;
    if bytes.is_empty() || bytes.len() > MAX_FOTO_BYTES {
        return None;
    }
    Some(format!("data:{mime};base64,{}", base64::engine::general_purpose::STANDARD.encode(&bytes)))
}

async fn gravar_perfil(estado: &EstadoApp, perfil: &PerfilConta) {
    let foto = if perfil.foto_url.is_empty() { None } else { baixar_foto_perfil(&perfil.foto_url).await };
    let dados = PerfilGoogle { nome: perfil.nome.chars().take(120).collect(), foto };
    if let Ok(json) = serde_json::to_vec(&dados) {
        let _ = std::fs::write(estado.dir_dados.join(ARQUIVO_PERFIL), json);
    }
}

/// Renova o acesso; se o Google recusar, marca que é preciso reconectar.
async fn renovar_ou_marcar(cliente: &mut ClienteDrive, cofre: &dyn CofreCredenciais) -> Result<String, ErroDrive> {
    let r = cliente.renovar_token(cofre).await;
    if matches!(r, Err(ErroDrive::InvalidGrant)) {
        PRECISA_RECONECTAR.store(true, Ordering::Relaxed);
    } else if r.is_ok() {
        PRECISA_RECONECTAR.store(false, Ordering::Relaxed);
    }
    r
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct CredenciaisGoogleDesktop {
    pub client_id: String,
    pub client_secret: String,
}

#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
pub struct StatusGoogleDrive {
    #[serde(rename = "connected")]
    pub conectado: bool,
    #[serde(rename = "configured")]
    pub configurado: bool,
    pub email: Option<String>,
    #[serde(rename = "rootFolderId")]
    pub pasta_raiz_id: Option<String>,
    #[serde(rename = "rootFolderName")]
    pub pasta_raiz_nome: String,
}

#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
pub struct ResumoSincroniaDrive {
    #[serde(rename = "syncedJobs")]
    pub obras_sincronizadas: usize,
    #[serde(rename = "uploadedFiles")]
    pub arquivos_enviados: usize,
    #[serde(rename = "error")]
    pub erro: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ConfigPickerDesktop {
    pub api_key: String,
    pub app_id: String,
}

#[derive(Debug, Deserialize)]
struct PayloadSelecaoPicker {
    #[serde(default)]
    state: String,
    #[serde(default)]
    cancelado: bool,
    #[serde(default)]
    id: String,
    #[serde(default)]
    name: String,
}

fn extrair_toml_simples(conteudo: &str, secao_alvo: &str, chave_alvo: &str) -> Option<String> {
    let mut secao_atual = "";
    for linha_bruta in conteudo.lines() {
        let linha = linha_bruta.split('#').next().unwrap_or("").trim();
        if linha.is_empty() {
            continue;
        }
        if linha.starts_with('[') && linha.ends_with(']') {
            secao_atual = &linha[1..linha.len() - 1];
            continue;
        }
        if secao_atual != secao_alvo {
            continue;
        }
        if let Some((k, v)) = linha.split_once('=') {
            if k.trim() == chave_alvo {
                let limpo = v.trim().trim_matches('"').trim_matches('\'').trim();
                if !limpo.is_empty() {
                    return Some(limpo.to_string());
                }
            }
        }
    }
    None
}

fn ler_toml_candidatos() -> Option<String> {
    let candidatos = [
        Path::new("config/google.local.toml").to_path_buf(),
        Path::new("../../config/google.local.toml").to_path_buf(),
    ];
    for c in candidatos {
        if let Ok(texto) = std::fs::read_to_string(&c) {
            return Some(texto);
        }
    }
    if let Ok(exe) = std::env::current_exe() {
        if let Some(dir) = exe.parent() {
            if let Ok(texto) = std::fs::read_to_string(dir.join("google.local.toml")) {
                return Some(texto);
            }
        }
    }
    None
}

pub fn credenciais_desktop() -> Option<CredenciaisGoogleDesktop> {
    let toml = ler_toml_candidatos();
    let client_id = std::env::var("OBRA_GOOGLE_DESKTOP_CLIENT_ID")
        .ok()
        .filter(|s| !s.trim().is_empty())
        .or_else(|| toml.as_deref().and_then(|t| extrair_toml_simples(t, "desktop", "client_id")))
        .or_else(|| option_env!("OBRA_GOOGLE_DESKTOP_CLIENT_ID").map(ToString::to_string))?;

    let client_secret = std::env::var("OBRA_GOOGLE_DESKTOP_CLIENT_SECRET")
        .ok()
        .filter(|s| !s.trim().is_empty())
        .or_else(|| toml.as_deref().and_then(|t| extrair_toml_simples(t, "desktop", "client_secret")))
        .or_else(|| option_env!("OBRA_GOOGLE_DESKTOP_CLIENT_SECRET").map(ToString::to_string))
        .unwrap_or_default();

    Some(CredenciaisGoogleDesktop {
        client_id,
        client_secret,
    })
}

pub(crate) fn resolver_app_id_numerico(numero_config: Option<&str>, client_id: Option<&str>) -> Option<String> {
    if let Some(num) = numero_config.map(str::trim).filter(|s| !s.is_empty() && s.bytes().all(|b| b.is_ascii_digit())) {
        return Some(num.to_string());
    }
    if let Some(cid) = client_id.map(str::trim).filter(|s| !s.is_empty()) {
        if let Some((prefixo, _)) = cid.split_once('-') {
            let limpo = prefixo.trim();
            if !limpo.is_empty() && limpo.bytes().all(|b| b.is_ascii_digit()) {
                return Some(limpo.to_string());
            }
        }
    }
    None
}

pub fn configuracao_picker_desktop() -> Option<ConfigPickerDesktop> {
    let toml = ler_toml_candidatos();
    let api_key = std::env::var("OBRA_GOOGLE_PICKER_API_KEY")
        .ok()
        .filter(|s| !s.trim().is_empty())
        .or_else(|| toml.as_deref().and_then(|t| extrair_toml_simples(t, "picker", "api_key")))
        .or_else(|| option_env!("OBRA_GOOGLE_PICKER_API_KEY").map(ToString::to_string))?;
    let numero_cfg = std::env::var("OBRA_GOOGLE_APP_ID")
        .ok()
        .filter(|s| !s.trim().is_empty())
        .or_else(|| toml.as_deref().and_then(|t| extrair_toml_simples(t, "projeto", "numero_do_projeto")))
        .or_else(|| option_env!("OBRA_GOOGLE_APP_ID").map(ToString::to_string));
    let client_id = credenciais_desktop().map(|c| c.client_id);
    let app_id = resolver_app_id_numerico(numero_cfg.as_deref(), client_id.as_deref())?;
    Some(ConfigPickerDesktop { api_key, app_id })
}

pub fn google_esta_configurado() -> bool {
    credenciais_desktop().is_some()
}

pub fn escopos_oauth() -> &'static [&'static str] {
    ESCOPOS_MINIMOS
}

fn cofre_padrao() -> CofreSistema {
    CofreSistema::new(SERVICO_COFRE, CONTA_COFRE)
}

/// Permissão de leitura das planilhas, separada da da sincronização.
fn cofre_planilhas() -> CofreSistema {
    CofreSistema::new(SERVICO_COFRE, CONTA_COFRE_PLANILHAS)
}

fn mapear_erro(e: ErroDrive) -> ErroDesktop {
    ErroDesktop::Validacao(e.to_string())
}

fn aguardar_callback_com_timeout(
    listener: TcpListener,
    estado_esperado: &str,
    timeout: Duration,
) -> Result<obra_core::drive::RetornoOAuth, ErroDrive> {
    listener
        .set_nonblocking(true)
        .map_err(|e| ErroDrive::Rede(format!("Falha ao configurar callback local: {e}")))?;
    let limite = Instant::now() + timeout;
    loop {
        match listener.accept() {
            Ok((mut stream, _)) => {
                let _ = stream.set_nonblocking(false);
                let _ = stream.set_read_timeout(Some(Duration::from_secs(15)));
                let mut reader = BufReader::new(&stream);
                let mut primeira_linha = String::new();
                reader
                    .read_line(&mut primeira_linha)
                    .map_err(|e| ErroDrive::Rede(format!("Falha ao ler requisição: {e}")))?;

                let resultado = validar_requisicao_callback(primeira_linha.trim(), estado_esperado);
                let (status, corpo) = match &resultado {
                    Ok(_) => (
                        "200 OK",
                        // Tenta fechar a aba sozinha; se o navegador não deixar, fica só o aviso curto.
                        "<!DOCTYPE html><html lang=\"pt-BR\"><meta charset=\"utf-8\"><title>Obra no Bolso</title><body style=\"font-family:system-ui;padding:2rem\"><h1>Login concluído</h1><p>O Obra no Bolso já está aberto de novo. Esta aba pode ser fechada.</p><script>window.close();setTimeout(function(){window.open('','_self');window.close();},150);</script></body></html>",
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
                return resultado;
            }
            Err(e) if e.kind() == std::io::ErrorKind::WouldBlock => {
                if Instant::now() >= limite {
                    return Err(ErroDrive::Validacao(
                        "Tempo esgotado aguardando a autorização no navegador.".into(),
                    ));
                }
                std::thread::sleep(Duration::from_millis(200));
            }
            Err(e) => return Err(ErroDrive::Rede(format!("Falha ao aceitar conexão: {e}"))),
        }
    }
}

pub fn status_google_drive_impl(estado: &EstadoApp) -> Result<StatusGoogleDrive, ErroDesktop> {
    let cfg = estado.garantir_config()?;
    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    let (email, pasta_raiz_id) = banco
        .ler_sincronia_google()
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    Ok(StatusGoogleDrive {
        conectado: email.as_ref().is_some_and(|e| !e.is_empty()),
        configurado: google_esta_configurado(),
        email,
        pasta_raiz_id,
        pasta_raiz_nome: cfg.nome_raiz.valor,
    })
}

/// Abre a tela do Google no navegador e espera a resposta neste computador.
async fn autorizar_no_navegador(
    creds: &CredenciaisGoogleDesktop,
    escopos: &[&str],
    conta: Option<&str>,
) -> Result<(obra_core::drive::RetornoOAuth, String, obra_core::drive::ParPkce), ErroDesktop> {
    let listener = TcpListener::bind("127.0.0.1:0")
        .map_err(|e| ErroDesktop::Validacao(format!("Não foi possível abrir retorno local OAuth: {e}")))?;
    let porta = listener
        .local_addr()
        .map_err(|e| ErroDesktop::Validacao(e.to_string()))?
        .port();
    let redirect_uri = format!("http://127.0.0.1:{porta}/callback");
    let pkce = gerar_pkce();
    let url = construir_url_autorizacao(AUTH_ENDPOINT, &creds.client_id, &redirect_uri, &pkce, escopos, conta)
        .map_err(mapear_erro)?;

    open::that(&url).map_err(|e| {
        ErroDesktop::Validacao(format!("Não foi possível abrir o navegador para entrar no Google: {e}"))
    })?;

    let state_esperado = pkce.state.clone();
    let retorno = tokio::task::spawn_blocking(move || {
        aguardar_callback_com_timeout(
            listener,
            &state_esperado,
            Duration::from_secs(TIMEOUT_LOGIN_SEGS),
        )
    })
    .await
    .map_err(|e| ErroDesktop::Validacao(format!("Falha ao aguardar navegador: {e}")))?
    .map_err(mapear_erro)?;
    Ok((retorno, redirect_uri, pkce))
}

pub async fn conectar_google_drive_impl(estado: &EstadoApp) -> Result<StatusGoogleDrive, ErroDesktop> {
    let creds = credenciais_desktop().ok_or_else(|| {
        ErroDesktop::Validacao(
            "O login Google ainda não foi configurado neste build. Copie config/google.example.toml para config/google.local.toml, preencha e compile de novo.".into(),
        )
    })?;
    let cfg = estado.garantir_config()?;
    let nome_raiz = if cfg.nome_raiz.valor.trim().is_empty() {
        "OBRA NO BOLSO".to_string()
    } else {
        cfg.nome_raiz.valor.trim().to_string()
    };

    let (retorno, redirect_uri, pkce) = autorizar_no_navegador(&creds, ESCOPOS_MINIMOS, None).await?;

    let cofre = cofre_padrao();
    let mut cliente = ClienteDrive::new(
        TOKEN_ENDPOINT,
        DRIVE_BASE_URL,
        &creds.client_id,
        &creds.client_secret,
    )
    .map_err(mapear_erro)?;
    cliente
        .trocar_codigo_pkce(&retorno.code, &redirect_uri, &pkce.code_verifier, &cofre)
        .await
        .map_err(mapear_erro)?;

    let perfil = cliente
        .obter_perfil_usuario(USERINFO_ENDPOINT, &cofre)
        .await
        .map_err(mapear_erro)?;
    let email = perfil.email.clone();
    gravar_perfil(estado, &perfil).await;
    PRECISA_RECONECTAR.store(false, Ordering::Relaxed);
    let pasta_raiz_id = cliente
        .garantir_pasta_raiz(&nome_raiz, &cofre)
        .await
        .map_err(mapear_erro)?;

    {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        banco
            .salvar_sincronia_google(Some(&email), Some(&pasta_raiz_id))
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    }

    Ok(StatusGoogleDrive {
        conectado: true,
        configurado: true,
        email: Some(email),
        pasta_raiz_id: Some(pasta_raiz_id),
        pasta_raiz_nome: nome_raiz,
    })
}

pub fn desconectar_google_drive_impl(estado: &EstadoApp) -> Result<StatusGoogleDrive, ErroDesktop> {
    let _ = cofre_padrao().apagar_refresh_token();
    let _ = cofre_planilhas().apagar_refresh_token();
    let _ = std::fs::remove_file(estado.dir_dados.join(ARQUIVO_PERFIL));
    PRECISA_RECONECTAR.store(false, Ordering::Relaxed);
    {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        banco
            .salvar_sincronia_google(None, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    }
    status_google_drive_impl(estado)
}

fn cliente_google() -> Result<(CredenciaisGoogleDesktop, ClienteDrive), ErroDesktop> {
    let creds = credenciais_desktop()
        .ok_or_else(|| ErroDesktop::Validacao("O login Google ainda não foi configurado neste build.".into()))?;
    let cliente = ClienteDrive::new(TOKEN_ENDPOINT, DRIVE_BASE_URL, &creds.client_id, &creds.client_secret).map_err(mapear_erro)?;
    Ok((creds, cliente))
}

/// Acesso só de leitura às planilhas, se a pessoa o deu. Permissão retirada no Google volta ao estado inicial.
async fn renovar_leitura(cliente: &mut ClienteDrive) -> Result<Option<String>, ErroDrive> {
    let cofre = cofre_planilhas();
    if cofre.ler_refresh_token()?.is_none() {
        return Ok(None);
    }
    match cliente.renovar_token(&cofre).await {
        Ok(t) => Ok(Some(t)),
        Err(ErroDrive::InvalidGrant) => {
            cofre.apagar_refresh_token()?;
            Ok(None)
        }
        Err(e) => Err(e),
    }
}

#[derive(Debug, Clone, Serialize)]
pub struct ListaPlanilhas {
    /// Falso: só as que já foram escolhidas antes (a leitura das outras não foi permitida).
    #[serde(rename = "all")]
    pub todas: bool,
    #[serde(rename = "files")]
    pub arquivos: Vec<PlanilhaDrive>,
}

pub async fn buscar_planilhas_drive_impl() -> Result<ListaPlanilhas, ErroDesktop> {
    let (_, mut cliente) = cliente_google()?;
    if renovar_leitura(&mut cliente).await.map_err(mapear_erro)?.is_some() {
        let arquivos = cliente.listar_planilhas(&cofre_planilhas()).await.map_err(mapear_erro)?;
        return Ok(ListaPlanilhas { todas: true, arquivos });
    }
    let cofre = cofre_padrao();
    renovar_ou_marcar(&mut cliente, &cofre).await.map_err(mapear_erro)?;
    let arquivos = cliente.listar_planilhas(&cofre).await.map_err(mapear_erro)?;
    Ok(ListaPlanilhas { todas: false, arquivos })
}

/// Pede ao Google a leitura das planilhas (e nada mais) e devolve a lista.
pub async fn permitir_planilhas_drive_impl(estado: &EstadoApp) -> Result<ListaPlanilhas, ErroDesktop> {
    let (creds, mut cliente) = cliente_google()?;
    let email = status_google_drive_impl(estado)?.email;
    let (retorno, redirect_uri, pkce) = autorizar_no_navegador(&creds, ESCOPOS_PLANILHAS, email.as_deref()).await?;
    let cofre = cofre_planilhas();
    let resp = cliente
        .trocar_codigo_pkce(&retorno.code, &redirect_uri, &pkce.code_verifier, &cofre)
        .await
        .map_err(mapear_erro)?;
    if !leitura_aceita(&resp.scope) {
        let _ = cofre.apagar_refresh_token();
        return Err(ErroDesktop::Validacao("planilhas_incompleta".into()));
    }
    let arquivos = cliente.listar_planilhas(&cofre).await.map_err(mapear_erro)?;
    Ok(ListaPlanilhas { todas: true, arquivos })
}

fn leitura_aceita(scope: &str) -> bool {
    ESCOPOS_PLANILHAS.iter().all(|e| scope.split_whitespace().any(|s| s == *e))
}

fn sha256_hex(bytes: &[u8]) -> String {
    let digest = Sha256::digest(bytes);
    format!("{digest:x}")
}

fn sanitizar_nome_drive(bruto: &str) -> String {
    bruto
        .trim()
        .replace(['/', '\\'], "-")
        .chars()
        .take(120)
        .collect()
}

// Subpastas que o app cria dentro da pasta de cada obra no Drive (iguais no Android).
pub(crate) const PASTA_FOTOS: &str = "FOTOS DA OBRA";
pub(crate) const PASTA_PROJETO: &str = "PROJETO DE OBRA";
pub(crate) const PASTA_RASCUNHO: &str = "RASCUNHO";
pub(crate) const PASTA_EQUIPAMENTOS: &str = "EQUIPAMENTOS";
pub(crate) const PASTA_ACESSO: &str = "ACESSO À OBRA";
pub(crate) const PASTA_NOTAS: &str = "NOTAS";

/// Chave guardada na pasta (appProperties). As pastas renomeadas mantêm a chave antiga,
/// assim a pasta que já existe no Drive é encontrada e só ganha o nome novo, sem mover arquivos.
pub(crate) fn chave_subpasta(nome: &str) -> &str {
    match nome {
        PASTA_PROJETO => "PROJETO EM OBRA",
        PASTA_RASCUNHO => "DESENHO TECNICO",
        PASTA_ACESSO => "ACESSO A OBRA",
        outro => outro,
    }
}

fn nome_subpasta_foto(ctx: ContextoFoto) -> &'static str {
    match ctx {
        ContextoFoto::DesenhoTecnico | ContextoFoto::Rascunho => PASTA_RASCUNHO,
        ContextoFoto::AcessoObra => PASTA_ACESSO,
        ContextoFoto::Equipamento => PASTA_EQUIPAMENTOS,
        ContextoFoto::Nota => PASTA_NOTAS,
        ContextoFoto::Obra | ContextoFoto::Fachada => PASTA_FOTOS,
    }
}

/// Subpasta de um anexo (PDF): projeto, equipamento ou o resto da obra.
pub(crate) fn nome_subpasta_anexo(tipo: Option<&str>, equipamento_id: Option<&str>) -> &'static str {
    if tipo == Some("project") {
        PASTA_PROJETO
    } else if equipamento_id.is_some_and(|e| !e.is_empty()) {
        PASTA_EQUIPAMENTOS
    } else {
        PASTA_FOTOS
    }
}

fn parse_tipo_nota_str(s: &str) -> TipoNota {
    match s {
        "request_client" | "solicitar_cliente" => TipoNota::SolicitarCliente,
        "alert" | "alerta" => TipoNota::Alerta,
        "drawing" | "desenho" => TipoNota::Desenho,
        "audio" => TipoNota::Audio,
        "video" => TipoNota::Video,
        _ => TipoNota::Nota,
    }
}

fn parse_contexto_foto_str(s: &str) -> ContextoFoto {
    match s {
        "technical_drawing" | "desenho_tecnico" => ContextoFoto::DesenhoTecnico,
        "facade" | "fachada" => ContextoFoto::Fachada,
        "draft" | "rascunho" => ContextoFoto::Rascunho,
        "appliance" | "equipamento" => ContextoFoto::Equipamento,
        "access" | "acesso_obra" => ContextoFoto::AcessoObra,
        "note" | "nota" => ContextoFoto::Nota,
        _ => ContextoFoto::Obra,
    }
}

pub fn parse_obra_remota(
    bytes: &[u8],
    pasta_id: &str,
    obra_json_id: &str,
) -> Result<Obra, ErroDesktop> {
    if let Ok(mut obra) = serde_json::from_slice::<Obra>(bytes) {
        obra.drive_pasta_id = Some(pasta_id.to_string());
        obra.drive_obra_json_id = Some(obra_json_id.to_string());
        return Ok(obra);
    }

    // Fallback tolerante para obra.json no formato plano anterior do Android
    let v: serde_json::Value = serde_json::from_slice(bytes)
        .map_err(|e| ErroDesktop::Validacao(format!("obra.json inválido no Drive: {e}")))?;
    let id = v
        .get("id")
        .and_then(|x| x.as_str())
        .filter(|s| !s.is_empty())
        .ok_or_else(|| ErroDesktop::Validacao("obra.json remoto sem id".into()))?
        .to_string();

    let s = |chave: &str| v.get(chave).and_then(|x| x.as_str()).unwrap_or("").to_string();
    let agora = agora_utc_iso();
    let criado_em = {
        let c = s("criadoEm");
        if c.is_empty() { agora.clone() } else { c }
    };
    let atualizado_em = {
        let a = s("atualizadoEm");
        if a.is_empty() { criado_em.clone() } else { a }
    };
    let versao = v.get("versao").and_then(|x| x.as_u64()).unwrap_or(1).max(1);
    let por = {
        let p = s("atualizadoPor");
        if p.is_empty() { "android".to_string() } else { p }
    };
    let campo = |chave: &str| CampoVersionado {
        valor: s(chave),
        criado_em: criado_em.clone(),
        atualizado_em: atualizado_em.clone(),
        atualizado_por: por.clone(),
        versao,
        historico: Vec::new(),
    };

    let tipo = if s("tipo") == "predio" { TipoObra::Predio } else { TipoObra::Obra };
    let estado = match s("estado").as_str() {
        "preparada" => EstadoObra::Preparada,
        "concluida" => EstadoObra::Concluida,
        _ => EstadoObra::EmObra,
    };

    let localizacao = {
        let link = v.get("localizacaoLink").and_then(|x| x.as_str()).map(ToString::to_string);
        let lat = v.get("localizacaoLat").and_then(|x| x.as_f64());
        let lon = v.get("localizacaoLon").and_then(|x| x.as_f64());
        match (link, lat, lon) {
            (Some(lnk), Some(la), Some(lo)) => Localizacao {
                capturada: Some(CoordenadaCapturada {
                    lat: la,
                    lon: lo,
                    precisao_m: 0.0,
                    leituras: 1,
                    ajustada_a_mao: false,
                    capturada_em: atualizado_em.clone(),
                    atualizado_em: atualizado_em.clone(),
                    endereco: String::new(),
                    codigo_postal: String::new(),
                    link: lnk,
                }),
                ..Default::default()
            },
            _ => Localizacao::default(),
        }
    };

    let fotos: Vec<Foto> = v
        .get("fotos")
        .and_then(|x| x.as_array())
        .map(|arr| {
            arr.iter()
                .filter_map(|f| {
                    let fid = f.get("id").and_then(|x| x.as_str())?.to_string();
                    let fmt = f.get("formato").and_then(|x| x.as_str()).unwrap_or("jpg").to_string();
                    let arquivo = f
                        .get("arquivo")
                        .and_then(|x| x.as_str())
                        .filter(|x| !x.is_empty())
                        .map(ToString::to_string)
                        .unwrap_or_else(|| format!("foto_{fid}.{fmt}"));
                    Some(Foto {
                        id: fid,
                        contexto: parse_contexto_foto_str(f.get("contexto").and_then(|x| x.as_str()).unwrap_or("obra")),
                        arquivo,
                        file_id: f.get("fileId").and_then(|x| x.as_str()).filter(|x| !x.is_empty()).map(ToString::to_string),
                        sha256: f.get("sha256").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        md5: f.get("md5").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        bytes: f.get("bytes").and_then(|x| x.as_u64()).unwrap_or(0),
                        formato: fmt,
                        jpeg_original_bytes: None,
                        capturada_em: f.get("capturadaEm").and_then(|x| x.as_str()).unwrap_or(&criado_em).to_string(),
                        atualizado_em: atualizado_em.clone(),
                        aparelho: por.clone(),
                        estado_envio: f.get("estadoEnvio").and_then(|x| x.as_str()).unwrap_or("confirmado").to_lowercase(),
                        excluido_em: None,
                    })
                })
                .collect()
        })
        .unwrap_or_default();

    let videos_acesso: Vec<VideoAcesso> = v
        .get("videosAcesso")
        .and_then(|x| x.as_array())
        .map(|arr| {
            arr.iter()
                .filter_map(|va| {
                    let vid = va.get("id").and_then(|x| x.as_str())?.to_string();
                    let arquivo = va
                        .get("arquivo")
                        .and_then(|x| x.as_str())
                        .filter(|x| !x.is_empty())
                        .map(ToString::to_string)
                        .unwrap_or_else(|| format!("acesso_{vid}.mp4"));
                    Some(VideoAcesso {
                        id: vid,
                        arquivo,
                        file_id: va.get("fileId").and_then(|x| x.as_str()).filter(|x| !x.is_empty()).map(ToString::to_string),
                        sha256: va.get("sha256").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        md5: va.get("md5").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        bytes: va.get("bytes").and_then(|x| x.as_u64()).unwrap_or(0),
                        duracao_ms: 0,
                        comprimido: va.get("comprimido").and_then(|x| x.as_bool()).unwrap_or(true),
                        audio_mutado: va.get("audioMutado").and_then(|x| x.as_bool()).unwrap_or(true),
                        criado_em: va.get("criadoEm").and_then(|x| x.as_str()).unwrap_or(&criado_em).to_string(),
                        atualizado_em: atualizado_em.clone(),
                        aparelho: por.clone(),
                        estado_envio: va.get("estadoEnvio").and_then(|x| x.as_str()).unwrap_or("confirmado").to_lowercase(),
                        excluido_em: None,
                    })
                })
                .collect()
        })
        .unwrap_or_default();

    let mut acesso_nota_ids = Vec::new();
    let notas: Vec<Nota> = v
        .get("notas")
        .and_then(|x| x.as_array())
        .map(|arr| {
            arr.iter()
                .filter_map(|n| {
                    let nid = n.get("id").and_then(|x| x.as_str())?.to_string();
                    let tipo_s = n.get("tipo").and_then(|x| x.as_str()).unwrap_or("nota");
                    let tipo_n = parse_tipo_nota_str(tipo_s);
                    let origem_s = n.get("origem").and_then(|x| x.as_str()).unwrap_or("obra");
                    let origem = if origem_s == "acesso_obra" {
                        acesso_nota_ids.push(nid.clone());
                        OrigemNota::AcessoObra
                    } else {
                        OrigemNota::Obra
                    };
                    let midia_id = n
                        .get("driveMidiaFileId")
                        .and_then(|x| x.as_str())
                        .filter(|x| !x.is_empty())
                        .map(ToString::to_string);
                    let desenho = if tipo_n == TipoNota::Desenho {
                        Some(DesenhoMeta {
                            png: format!("desenho_{nid}.png"),
                            tracos: "[]".into(),
                            fundo_foto_id: None,
                            quadriculado: false,
                        })
                    } else {
                        None
                    };
                    let midia = if tipo_n == TipoNota::Audio || tipo_n == TipoNota::Video {
                        let ext = if tipo_n == TipoNota::Video { "mp4" } else { "m4a" };
                        Some(MidiaNota {
                            arquivo: format!("nota_{nid}.{ext}"),
                            sha256: String::new(),
                            bytes: 0,
                            duracao_ms: 0,
                        })
                    } else {
                        None
                    };
                    let nv = n.get("versao").and_then(|x| x.as_u64()).unwrap_or(1);
                    Some(Nota {
                        id: nid,
                        tipo: tipo_n,
                        origem,
                        texto: n.get("texto").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        desenho,
                        midia,
                        drive_midia_file_id: midia_id,
                        ordem: n.get("order").or_else(|| n.get("ordem")).and_then(|x| x.as_i64()).unwrap_or(0) as i32,
                        criada_em: n.get("criadaEm").and_then(|x| x.as_str()).unwrap_or(&criado_em).to_string(),
                        atualizado_em: n.get("atualizadoEm").and_then(|x| x.as_str()).unwrap_or(&atualizado_em).to_string(),
                        atualizado_por: por.clone(),
                        versao: nv,
                        sincronizada_versao: nv,
                        historico: Vec::new(),
                        excluido_em: None,
                    })
                })
                .collect()
        })
        .unwrap_or_default();

    let equipamentos: Vec<Equipamento> = v
        .get("equipamentos")
        .and_then(|x| x.as_array())
        .map(|arr| {
            arr.iter()
                .filter_map(|e| {
                    let eid = e.get("id").and_then(|x| x.as_str())?.to_string();
                    let ev = e.get("versao").and_then(|x| x.as_u64()).unwrap_or(1);
                    Some(Equipamento {
                        id: eid,
                        categoria: e
                            .get("categoria")
                            .or_else(|| e.get("categoriaId"))
                            .and_then(|x| x.as_str())
                            .unwrap_or("")
                            .to_string(),
                        rotulo: e.get("rotulo").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        marca: e.get("marca").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        modelo: e.get("modelo").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        referencia: e.get("referencia").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        instalacao: e.get("instalacao").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        origem: if e.get("origem").and_then(|x| x.as_str()) == Some("fornecido") {
                            OrigemEquipamento::Fornecido
                        } else {
                            OrigemEquipamento::Cliente
                        },
                        medida_corte: e
                            .get("medidaCorte")
                            .or_else(|| e.get("medidaCorteCm"))
                            .and_then(|x| x.as_str())
                            .unwrap_or("")
                            .to_string(),
                        observacao: e.get("observacao").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        fotos: Vec::new(),
                        nota_id: e.get("noteId").and_then(|x| x.as_str()).map(ToString::to_string),
                        vinculo_de: None,
                        substitui_id: e.get("replacesApplianceId").and_then(|x| x.as_str()).map(ToString::to_string),
                        criado_em: e.get("criadoEm").and_then(|x| x.as_str()).unwrap_or(&criado_em).to_string(),
                        atualizado_em: e.get("atualizadoEm").and_then(|x| x.as_str()).unwrap_or(&atualizado_em).to_string(),
                        atualizado_por: por.clone(),
                        versao: ev,
                        sincronizada_versao: ev,
                        historico: Vec::new(),
                        excluido_em: None,
                    })
                })
                .collect()
        })
        .unwrap_or_default();

    let anexos: Vec<Anexo> = v
        .get("documentos")
        .and_then(|x| x.as_array())
        .map(|arr| {
            arr.iter()
                .filter_map(|d| {
                    let did = d.get("id").and_then(|x| x.as_str())?.to_string();
                    Some(Anexo {
                        id: did.clone(),
                        arquivo: format!("doc_{did}.pdf"),
                        nome_original: format!("doc_{did}.pdf"),
                        file_id: d.get("fileId").and_then(|x| x.as_str()).filter(|x| !x.is_empty()).map(ToString::to_string),
                        sha256: d.get("sha256").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        bytes: d.get("bytes").and_then(|x| x.as_u64()).unwrap_or(0),
                        criado_em: d.get("criadoEm").and_then(|x| x.as_str()).unwrap_or(&criado_em).to_string(),
                        atualizado_em: atualizado_em.clone(),
                        excluido_em: None,
                        tipo: d.get("kind").and_then(|x| x.as_str()).filter(|x| !x.is_empty()).map(ToString::to_string),
                        equipamento_id: d.get("applianceId").and_then(|x| x.as_str()).filter(|x| !x.is_empty()).map(ToString::to_string),
                    })
                })
                .collect()
        })
        .unwrap_or_default();

    let itens: ItensObra = v
        .get("itens")
        .cloned()
        .and_then(|x| serde_json::from_value(x).ok())
        .unwrap_or_default();
    let conferencia: Conferencia = v
        .get("conferencia")
        .cloned()
        .and_then(|x| serde_json::from_value(x).ok())
        .unwrap_or_default();

    let dados = DadosObra {
        nome: campo("nome"),
        fo: campo("fo"),
        orc: campo("orc"),
        cliente: campo("cliente"),
        dono_da_obra: campo("donoDaObra"),
        telefone: campo("telefone"),
        telefone_dono: campo("telefoneDono"),
        contato: campo("contato"),
        material: campo("material"),
        espessura: campo("espessura"),
        frentes: campo("frentes"),
        instalacao: CampoVersionado::novo(String::new(), &por, &criado_em),
        pormenores: campo("pormenores"),
        data_visita: campo("dataVisita"),
        tecnico: campo("tecnico"),
        morada: campo("morada"),
    };

    Ok(Obra {
        esquema: ESQUEMA_ATUAL,
        id,
        tipo,
        estado,
        origem: "android".into(),
        criado_em: criado_em.clone(),
        atualizado_em,
        atualizado_por: por,
        versao,
        dados,
        localizacao,
        fotos,
        videos_acesso,
        equipamentos,
        notas,
        acesso_nota_ids,
        conferencia,
        itens,
        predio: None,
        anexos,
        conclusao: v.get("completion").and_then(|x| serde_json::from_value(x.clone()).ok()).unwrap_or_default(),
        planilha: None,
        link_pasta_planilha: link_pasta_drive(&s("sheetFolderLink")),
        excluido_em: None,
        ciclo_em: Some(criado_em),
        arquivada_em: None,
        medida_em: v.get("measuredAt").and_then(|x| x.as_str()).filter(|x| obra_core::model::parse_utc(x).is_some()).map(ToString::to_string),
        drive_pasta_id: Some(pasta_id.to_string()),
        drive_obra_json_id: Some(obra_json_id.to_string()),
        sincronizada_versao: versao,
        so_planilha: false,
        spreadsheet_key: v.get("spreadsheetKey").and_then(|x| x.as_str()).map(ToString::to_string),
        predio_id: v.get("buildingId").and_then(|x| x.as_str()).filter(|x| !x.is_empty()).map(ToString::to_string),
        equipamentos_ocultos: v.get("hiddenAppliances").and_then(|x| serde_json::from_value(x.clone()).ok()),
    })
}

pub async fn processar_exclusoes_drive_pendentes(
    estado: &EstadoApp,
    cliente: &mut ClienteDrive,
    cofre: &dyn CofreCredenciais,
) -> usize {
    let pendentes = {
        let Ok(banco) = estado.banco.lock() else {
            return 0;
        };
        banco.listar_exclusoes_drive().unwrap_or_default()
    };
    let mut removidos = 0usize;
    for item in pendentes {
        let mut tudo_ok = true;
        // A pasta pode ser de outra obra com o mesmo nome (até à 0.20 partilhavam-na): essa não se apaga.
        let mut de_outra = false;
        if let (Some(fid), Some(oid)) = (&item.drive_file_id, &item.obra_id) {
            match cliente.consultar_arquivo_meta(fid, "id,appProperties", cofre).await {
                Ok(meta) => {
                    de_outra = meta
                        .as_ref()
                        .and_then(|m| m.pointer("/appProperties/obraId"))
                        .and_then(|v| v.as_str())
                        .is_some_and(|dona| dona != oid)
                }
                Err(_) => continue, // sem resposta do Drive: tenta na próxima
            }
        }
        if let Some(fid) = item.drive_file_id.as_ref().filter(|_| !de_outra) {
            if cliente.excluir_arquivo(fid, cofre).await.is_err() {
                tudo_ok = false;
            }
        }
        if let Some(ref oid) = item.obra_id {
            match cliente.buscar_pasta_por_obra_id(oid, cofre).await {
                Ok(Some(fid_encontrado)) => {
                    if item.drive_file_id.as_deref() != Some(fid_encontrado.as_str())
                        && cliente.excluir_arquivo(&fid_encontrado, cofre).await.is_err()
                    {
                        tudo_ok = false;
                    }
                }
                Ok(None) => {}
                Err(_) => tudo_ok = false,
            }
        }
        if tudo_ok {
            if let Ok(banco) = estado.banco.lock() {
                if banco.remover_exclusao_drive(&item.id).is_ok() {
                    removidos += 1;
                }
            }
        }
    }
    removidos
}

/// Cópia de um desenho (com os traços) numa nota nova, para nenhum dos dois se perder.
fn copiar_desenho(pasta: &Path, l: &Nota) -> Result<Option<Nota>, ErroDesktop> {
    let id = obra_core::model::novo_id_v7();
    let de = |ext: &str| pasta.join(format!("desenho_{}.{ext}", l.id));
    let para = |ext: &str| pasta.join(format!("desenho_{id}.{ext}"));
    if !de("png").is_file() {
        return Ok(None);
    }
    std::fs::copy(de("png"), para("png")).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    if de("json").is_file() {
        std::fs::copy(de("json"), para("json")).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    }
    let mut c = l.clone();
    if let Some(d) = &mut c.desenho {
        d.png = format!("desenho_{id}.png");
        d.tracos = format!("desenho_{id}.json");
    }
    (c.id, c.drive_midia_file_id, c.versao, c.sincronizada_versao, c.historico) = (id, None, 1, 0, Vec::new());
    c.texto = format!("{} (2)", l.texto);
    Ok(Some(c))
}

fn mime_do_anexo(nome: &str) -> &'static str {
    match Path::new(nome).extension().and_then(|e| e.to_str()).unwrap_or("").to_ascii_lowercase().as_str() {
        "pdf" => "application/pdf",
        "eml" => "message/rfc822",
        "txt" => "text/plain",
        _ => "application/octet-stream",
    }
}

/// O que a pessoa vê numa obra, sem versões nem datas de controle: serve para saber se o que está
/// no Drive ficou diferente do que resultou da junção dos dois aparelhos.
fn conteudo(o: &Obra) -> serde_json::Value {
    let d = &o.dados;
    let campos = [
        &d.nome, &d.fo, &d.orc, &d.cliente, &d.dono_da_obra, &d.telefone, &d.telefone_dono, &d.contato, &d.material,
        &d.espessura, &d.frentes, &d.instalacao, &d.pormenores, &d.data_visita, &d.tecnico, &d.morada,
    ]
    .map(|c| &c.valor);
    let mut partes: Vec<String> = Vec::new();
    partes.extend(o.fotos.iter().map(|x| format!("f{}{}{}", x.id, x.arquivo, x.excluido_em.is_some())));
    partes.extend(o.videos_acesso.iter().map(|x| format!("v{}{}", x.id, x.excluido_em.is_some())));
    partes.extend(o.notas.iter().map(|x| format!("n{}{}{}", x.id, x.texto, x.excluido_em.is_some())));
    partes.extend(o.equipamentos.iter().map(|x| format!("e{}{}{}", x.id, x.versao, x.excluido_em.is_some())));
    partes.extend(o.anexos.iter().map(|x| format!("a{}{:?}{}", x.id, x.equipamento_id, x.excluido_em.is_some())));
    partes.sort();
    serde_json::json!([campos, partes, o.itens.respostas, o.estado, o.tipo, o.conclusao.concluida_em, o.conferencia])
}

/// Tenta processar a fila de exclusões no Drive imediatamente caso haja conta Google conectada no PC.
pub async fn processar_exclusoes_drive_se_conectado(estado: &EstadoApp) {
    let Some(creds) = credenciais_desktop() else {
        return;
    };
    let email_salvo = {
        let Ok(banco) = estado.banco.lock() else {
            return;
        };
        let Ok((email, _)) = banco.ler_sincronia_google() else {
            return;
        };
        if banco.listar_exclusoes_drive().map(|v| v.is_empty()).unwrap_or(true) {
            return;
        }
        email
    };
    if email_salvo.as_deref().map(str::trim).unwrap_or("").is_empty() {
        return;
    }
    let cofre = cofre_padrao();
    let Ok(mut cliente) = ClienteDrive::new(
        TOKEN_ENDPOINT,
        DRIVE_BASE_URL,
        &creds.client_id,
        &creds.client_secret,
    ) else {
        return;
    };
    if renovar_ou_marcar(&mut cliente, &cofre).await.is_err() {
        return;
    }
    let _ = processar_exclusoes_drive_pendentes(estado, &mut cliente, &cofre).await;
}

pub async fn sincronizar_google_drive_impl(estado: &EstadoApp) -> Result<ResumoSincroniaDrive, ErroDesktop> {
    let Some(creds) = credenciais_desktop() else {
        return Ok(ResumoSincroniaDrive {
            obras_sincronizadas: 0,
            arquivos_enviados: 0,
            erro: None,
        });
    };

    if !tem_conta_google(estado)? {
        return Ok(ResumoSincroniaDrive {
            obras_sincronizadas: 0,
            arquivos_enviados: 0,
            erro: None,
        });
    }

    let cofre = cofre_padrao();
    let mut cliente = ClienteDrive::new(
        TOKEN_ENDPOINT,
        DRIVE_BASE_URL,
        &creds.client_id,
        &creds.client_secret,
    )
    .map_err(mapear_erro)?;
    renovar_ou_marcar(&mut cliente, &cofre).await.map_err(mapear_erro)?;
    sincronizar_com(estado, &mut cliente, &cofre).await
}

fn tem_conta_google(estado: &EstadoApp) -> Result<bool, ErroDesktop> {
    let banco = estado.banco.lock().map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    let (email, _) = banco.ler_sincronia_google().map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    Ok(email.is_some_and(|s| !s.is_empty()))
}

/// A sincronização em si, já com o acesso ao Drive pronto (os testes usam um Drive falso).
pub async fn sincronizar_com(
    estado: &EstadoApp,
    cliente: &mut ClienteDrive,
    cofre: &dyn CofreCredenciais,
) -> Result<ResumoSincroniaDrive, ErroDesktop> {
    let (email_salvo, raiz_salva, nome_raiz, cfg_atual) = {
        let cfg = estado.garantir_config()?;
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let (email, raiz_id) = banco
            .ler_sincronia_google()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        let nome = if cfg.nome_raiz.valor.trim().is_empty() {
            "OBRA NO BOLSO".to_string()
        } else {
            cfg.nome_raiz.valor.trim().to_string()
        };
        (email, raiz_id, nome, cfg)
    };

    let Some(email) = email_salvo.filter(|s| !s.is_empty()) else {
        return Ok(ResumoSincroniaDrive {
            obras_sincronizadas: 0,
            arquivos_enviados: 0,
            erro: None,
        });
    };

    let raiz_id = match raiz_salva.filter(|s| !s.is_empty()) {
        Some(id) => match cliente.consultar_arquivo_meta(&id, "id,trashed", cofre).await {
            Ok(Some(meta)) if !meta.get("trashed").and_then(|v| v.as_bool()).unwrap_or(false) => id,
            _ => cliente.garantir_pasta_raiz(&nome_raiz, cofre).await.map_err(mapear_erro)?,
        },
        None => cliente.garantir_pasta_raiz(&nome_raiz, cofre).await.map_err(mapear_erro)?,
    };

    {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        banco
            .salvar_sincronia_google(Some(&email), Some(&raiz_id))
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    }

    // Fase 0: Processa exclusões definitivas pendentes ANTES de puxar obras do Drive
    let _ = processar_exclusoes_drive_pendentes(estado, cliente, cofre).await;
    let pendentes_exclusao: std::collections::HashSet<String> = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        banco
            .listar_exclusoes_drive()
            .unwrap_or_default()
            .into_iter()
            .filter_map(|e| e.obra_id)
            .collect()
    };

    // Fase 1: PULL — puxa obras e mídias criadas ou atualizadas em outros aparelhos (ex.: Android)
    if let Ok(pastas) = cliente.listar_pastas_filhas(&raiz_id, false, cofre).await {
        // Os apartamentos ficam dentro da pasta do prédio e entram na fila quando ele é lido.
        let mut fila: std::collections::VecDeque<_> = pastas.into();
        'obras: while let Some((pasta_id, _nome_pasta)) = fila.pop_front() {
            let obra_json_id = match cliente.buscar_arquivo_por_nome(&pasta_id, "job.json", cofre).await {
                Ok(Some(id)) => id,
                _ => match cliente.buscar_arquivo_por_nome(&pasta_id, "obra.json", cofre).await {
                    Ok(Some(id)) => id,
                    _ => continue,
                },
            };
            let Ok(json_bytes) = cliente.baixar_arquivo_bytes(&obra_json_id, cofre).await else {
                continue;
            };
            let Ok(mut remota) = parse_obra_remota(&json_bytes, &pasta_id, &obra_json_id) else {
                continue;
            };
            if remota.excluido_em.is_some() || pendentes_exclusao.contains(&remota.id) {
                continue;
            }

            if remota.tipo == TipoObra::Predio {
                if let Ok(apartamentos) = cliente.listar_pastas_filhas(&pasta_id, true, cofre).await {
                    fila.extend(apartamentos);
                }
            }

            let dir_obra_local = estado.dir_midia.join(&remota.id);
            let _ = std::fs::create_dir_all(&dir_obra_local);

            // Baixa fotos ausentes localmente
            for foto in remota.fotos.iter_mut().filter(|f| f.excluido_em.is_none()) {
                if let Some(fid) = foto.file_id.clone().filter(|s| !s.is_empty()) {
                    let dst = dir_obra_local.join(&foto.arquivo);
                    if !dst.is_file() {
                        if let Ok(bytes) = cliente.baixar_arquivo_bytes(&fid, cofre).await {
                            if std::fs::write(&dst, &bytes).is_ok() {
                                foto.estado_envio = "confirmado".into();
                            }
                        }
                    } else {
                        foto.estado_envio = "confirmado".into();
                    }
                }
            }

            // Baixa vídeos de acesso ausentes localmente
            for vid in remota.videos_acesso.iter_mut().filter(|v| v.excluido_em.is_none()) {
                if let Some(fid) = vid.file_id.clone().filter(|s| !s.is_empty()) {
                    let dst = dir_obra_local.join(&vid.arquivo);
                    if !dst.is_file() {
                        if let Ok(bytes) = cliente.baixar_arquivo_bytes(&fid, cofre).await {
                            if std::fs::write(&dst, &bytes).is_ok() {
                                vid.estado_envio = "confirmado".into();
                            }
                        }
                    } else {
                        vid.estado_envio = "confirmado".into();
                    }
                }
            }

            let notas_daqui = estado
                .banco
                .lock()
                .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?
                .ler_obra(&remota.id)
                .map_err(|e| ErroDesktop::Banco(e.to_string()))?
                .map(|o| o.notas)
                .unwrap_or_default();
            // Desenho redesenhado nos dois aparelhos: o daqui vira uma nota nova e o do outro fica no lugar.
            let mut copias: Vec<(String, Nota)> = Vec::new();
            let mut desenho_daqui_vence: Vec<String> = Vec::new();
            for r in remota.notas.iter().filter(|n| n.excluido_em.is_none() && n.desenho.is_some()) {
                let Some(l) = notas_daqui.iter().find(|l| l.id == r.id && l.excluido_em.is_none() && l.desenho.is_some()) else {
                    continue;
                };
                // Só trocar a ordem das notas também sobe a versão, mas não deixa histórico.
                let desenhou_aqui = l.historico.iter().any(|h| h.versao >= l.sincronizada_versao);
                if !(desenhou_aqui && l.versao > l.sincronizada_versao && r.versao > l.sincronizada_versao) {
                    continue;
                }
                if r.drive_midia_file_id == l.drive_midia_file_id {
                    desenho_daqui_vence.push(l.id.clone()); // lá só mudou o título
                } else if let Some(copia) = copiar_desenho(&dir_obra_local.join("desenhos"), l)? {
                    copias.push((l.id.clone(), copia));
                }
            }
            // Baixa desenhos / mídias de notas ausentes localmente
            for nota in remota.notas.iter_mut().filter(|n| n.excluido_em.is_none()) {
                if let Some(fid) = nota.drive_midia_file_id.clone().filter(|s| !s.is_empty()) {
                    let destino = if let Some(d) = &nota.desenho {
                        let p = dir_obra_local.join("desenhos");
                        let _ = std::fs::create_dir_all(&p);
                        Some(p.join(&d.png))
                    } else if let Some(m) = &nota.midia {
                        let p = dir_obra_local.join("notas");
                        let _ = std::fs::create_dir_all(&p);
                        Some(p.join(&m.arquivo))
                    } else {
                        None
                    };
                    if let Some(dst) = destino {
                        // Desenho editado no outro aparelho: o nome é o mesmo, mas o arquivo é outro.
                        let mudou = notas_daqui.iter().any(|l| {
                            l.id == nota.id
                                && l.drive_midia_file_id.as_deref() != Some(fid.as_str())
                                && (obra_core::sync::nota_remota_vence(l, nota) || copias.iter().any(|(de, _)| *de == l.id))
                        });
                        if !dst.is_file() || mudou {
                            if let Ok(bytes) = cliente.baixar_arquivo_bytes(&fid, cofre).await {
                                if mudou && nota.desenho.is_some() {
                                    crate::commands::guardar_versao_desenho(&dir_obra_local.join("desenhos"), &nota.id)?;
                                }
                                let _ = std::fs::write(&dst, &bytes);
                            } else if mudou {
                                for (_, c) in &copias {
                                    for ext in ["png", "json"] {
                                        let _ = std::fs::remove_file(dir_obra_local.join("desenhos").join(format!("desenho_{}.{ext}", c.id)));
                                    }
                                }
                                continue 'obras; // sem o arquivo novo, a obra fica para a próxima
                            }
                        }
                    }
                }
                nota.sincronizada_versao = nota.versao;
            }

            // Baixa anexos ausentes localmente
            for ax in remota.anexos.iter_mut().filter(|a| a.excluido_em.is_none()) {
                if let Some(fid) = ax.file_id.clone().filter(|s| !s.is_empty()) {
                    let p = dir_obra_local.join("anexos");
                    let _ = std::fs::create_dir_all(&p);
                    let dst = p.join(&ax.arquivo);
                    if !dst.is_file() {
                        if let Ok(bytes) = cliente.baixar_arquivo_bytes(&fid, cofre).await {
                            let _ = std::fs::write(&dst, &bytes);
                        }
                    }
                }
            }

            for eq in &mut remota.equipamentos {
                if eq.excluido_em.is_none() {
                    eq.sincronizada_versao = eq.versao;
                }
            }
            remota.sincronizada_versao = remota.versao;

            let banco = estado
                .banco
                .lock()
                .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
            let existente = banco
                .ler_obra(&remota.id)
                .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
            if existente
                .as_ref()
                .is_some_and(|local| local.excluido_em.is_some())
            {
                continue;
            }
            // Fotos que trocaram de arquivo (giradas em outro aparelho): o arquivo velho e a
            // miniatura dele saem depois que a obra combinada for salva.
            let mut arquivos_velhos: Vec<(String, String)> = Vec::new();
            let combinada = match existente {
                Some(mut local) => {
                    for l in &mut local.notas {
                        let Some(r) = remota.notas.iter().find(|r| r.id == l.id) else { continue };
                        if desenho_daqui_vence.contains(&l.id) {
                            l.versao = l.versao.max(r.versao) + 1;
                        } else if copias.iter().any(|(de, _)| *de == l.id) {
                            *l = r.clone();
                        }
                    }
                    local.notas.extend(copias.into_iter().map(|(_, c)| c));
                    let mut combinada = merge_obra(&local, &remota);
                    // Os dois aparelhos mudaram a obra (ou um gravou por cima do outro): o resultado da
                    // junção é uma versão nova e volta ao Drive, senão cada um ficava com a sua.
                    if conteudo(&combinada) != conteudo(&remota) {
                        combinada.versao = local.versao.max(remota.versao) + 1;
                        combinada.atualizado_em = agora_utc_iso();
                        combinada.atualizado_por = estado.aparelho_id.clone();
                    }
                    for f in local.fotos.iter().chain(remota.fotos.iter()) {
                        if let Some(atual) = combinada.fotos.iter().find(|c| c.id == f.id) {
                            if atual.arquivo != f.arquivo && dir_obra_local.join(&atual.arquivo).is_file() {
                                arquivos_velhos.push((f.id.clone(), f.arquivo.clone()));
                            }
                        }
                    }
                    combinada
                }
                None => {
                    // Evita duplicação caso haja obra local da planilha (com UUID antigo ou chave equivalente)
                    if let Some(todas_locais) = banco.listar_obras().ok().filter(|_| remota.predio_id.is_none()) {
                        let fo_r = norm_dedup(&remota.dados.fo.valor);
                        let cli_r = norm_dedup(&remota.dados.cliente.valor);
                        let data_r = norm_dedup(&remota.dados.data_visita.valor);
                        for loc in todas_locais {
                            if loc.excluido_em.is_some() || !loc.so_planilha {
                                continue;
                            }
                            let mesma_chave = remota
                                .spreadsheet_key
                                .as_deref()
                                .zip(loc.spreadsheet_key.as_deref())
                                .is_some_and(|(a, b)| a == b);
                            let mesmo_fo = !fo_r.is_empty()
                                && norm_dedup(&loc.dados.fo.valor) == fo_r
                                && norm_dedup(&loc.dados.cliente.valor) == cli_r;
                            let mesma_data = !cli_r.is_empty()
                                && !data_r.is_empty()
                                && norm_dedup(&loc.dados.cliente.valor) == cli_r
                                && norm_dedup(&loc.dados.data_visita.valor) == data_r;
                            if mesma_chave || mesmo_fo || mesma_data {
                                let _ = banco.remover_obra_local(&loc.id);
                            }
                        }
                    }
                    remota
                }
            };
            banco
                .salvar_obra(&combinada, None)
                .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
            drop(banco);
            for (foto_id, velho) in arquivos_velhos {
                if Path::new(&velho).file_name().is_some_and(|n| n == velho.as_str()) {
                    let _ = std::fs::remove_file(dir_obra_local.join(&velho));
                }
                for sub in ["_thumbnails", "thumbs"] {
                    let _ = std::fs::remove_file(dir_obra_local.join(sub).join(format!("{foto_id}.jpg")));
                }
            }
        }
    }

    // Antes de enviar: a lista antiga de apartamentos não pode voltar ao Drive.
    crate::building::converter_apartamentos_antigos(estado)?;
    let mut obras_iniciais = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        banco
            .listar_obras()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
    };
    // Pasta partilhada por obras de mesmo nome (até à 0.20): reenvia, para cada uma ganhar a sua.
    let mut vistas = std::collections::HashSet::new();
    let partilhadas: std::collections::HashSet<String> =
        obras_iniciais.iter().filter_map(|o| o.drive_pasta_id.clone()).filter(|p| !p.is_empty() && !vistas.insert(p.clone())).collect();
    // Prédios primeiro: a pasta do apartamento é criada dentro da do prédio.
    obras_iniciais.sort_by_key(|o| o.predio_id.is_some());

    let mut obras_sincronizadas = 0usize;
    let mut arquivos_enviados = 0usize;

    for mut obra in obras_iniciais.into_iter().filter(|o| o.excluido_em.is_none()) {
        if obra.so_planilha {
            continue;
        }
        let ja_sincronizada = obra.drive_obra_json_id.as_ref().is_some_and(|s| !s.is_empty())
            && obra.sincronizada_versao >= obra.versao;
        let tem_midia_pendente = obra.fotos.iter().any(|f| {
            f.excluido_em.is_none()
                && !f.estado_envio.eq_ignore_ascii_case("confirmado")
                && !f.estado_envio.eq_ignore_ascii_case("local_limpo")
        }) || obra.videos_acesso.iter().any(|v| {
            v.excluido_em.is_none()
                && !v.estado_envio.eq_ignore_ascii_case("confirmado")
                && !v.estado_envio.eq_ignore_ascii_case("local_limpo")
        }) || obra.notas.iter().any(|n| {
            n.excluido_em.is_none()
                && (n.desenho.is_some() || n.midia.is_some())
                && n.drive_midia_file_id.as_ref().is_none_or(|s| s.is_empty())
        }) || obra.anexos.iter().any(|a| {
            a.excluido_em.is_none() && a.file_id.as_ref().is_none_or(|s| s.is_empty())
        });
        let pasta_partilhada = obra.drive_pasta_id.as_ref().is_some_and(|p| partilhadas.contains(p));
        if ja_sincronizada && !tem_midia_pendente && !pasta_partilhada {
            continue;
        }
        let pasta_pai = match &obra.predio_id {
            None => raiz_id.clone(),
            Some(predio_id) => {
                let predio = {
                    let banco = estado.banco.lock().map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
                    banco.ler_obra(predio_id).map_err(|e| ErroDesktop::Banco(e.to_string()))?
                };
                match predio {
                    Some(p) if p.excluido_em.is_some() => continue,
                    Some(p) => match p.drive_pasta_id.filter(|s| !s.is_empty()) {
                        Some(id) => id,
                        None => continue, // o prédio ainda não tem pasta: fica para a próxima sincronia
                    },
                    // Prédio desconhecido aqui: envia para a raiz, para não ficar só neste aparelho.
                    None => raiz_id.clone(),
                }
            }
        };
        let dir_obra_local = estado.dir_midia.join(&obra.id);
        let versao_alvo = obra.versao;
        let nome_pasta = sanitizar_nome_drive(if obra.dados.nome.valor.trim().is_empty() {
            &obra.id
        } else {
            &obra.dados.nome.valor
        })
        .to_uppercase();

        let pasta_obra_id = cliente
            .garantir_pasta_com_propriedade(
                &nome_pasta,
                &pasta_pai,
                obra.drive_pasta_id.as_deref(),
                Some(("obraId", &obra.id)),
                cofre,
            )
            .await
            .map_err(mapear_erro)?;

        if obra.drive_pasta_id.as_ref().is_some_and(|p| !p.is_empty() && *p != pasta_obra_id) {
            obra.drive_obra_json_id = None; // o job.json antigo ficou na outra pasta
        }

        let mut cache_subpastas: HashMap<&'static str, String> = HashMap::new();
        async fn obter_subpasta(
            cliente: &mut ClienteDrive,
            cache: &mut HashMap<&'static str, String>,
            nome: &'static str,
            pasta_obra_id: &str,
            obra_id: &str,
            cofre: &dyn CofreCredenciais,
        ) -> Result<String, ErroDesktop> {
            if let Some(id) = cache.get(nome) {
                return Ok(id.clone());
            }
            let prop_val = format!("{obra_id}:{}", chave_subpasta(nome));
            let id = cliente
                .garantir_pasta_com_propriedade(
                    nome,
                    pasta_obra_id,
                    None,
                    Some(("subpastaObra", &prop_val)),
                    cofre,
                )
                .await
                .map_err(mapear_erro)?;
            cache.insert(nome, id.clone());
            Ok(id)
        }

        // 1. Fotos pendentes
        for foto in obra.fotos.iter_mut().filter(|f| f.excluido_em.is_none()) {
            if foto.estado_envio.eq_ignore_ascii_case("confirmado")
                || foto.estado_envio.eq_ignore_ascii_case("local_limpo")
            {
                continue;
            }
            let caminho = dir_obra_local.join(&foto.arquivo);
            let Ok(bytes) = std::fs::read(&caminho) else {
                continue;
            };
            if bytes.is_empty() {
                continue;
            }
            let sub = nome_subpasta_foto(foto.contexto);
            let sub_id = obter_subpasta(cliente, &mut cache_subpastas, sub, &pasta_obra_id, &obra.id, cofre).await?;
            let mime = match foto.formato.to_lowercase().as_str() {
                "jxl" => "image/jxl",
                "png" => "image/png",
                _ => "image/jpeg",
            };
            let md5_local = if foto.md5.is_empty() { md5_hex(&bytes) } else { foto.md5.clone() };
            let sha_local = if foto.sha256.is_empty() { sha256_hex(&bytes) } else { foto.sha256.clone() };
            let file_id = cliente
                .enviar_arquivo_e_confirmar(
                    &sub_id,
                    &foto.arquivo,
                    mime,
                    &bytes,
                    &obra.id,
                    &foto.id,
                    &sha_local,
                    &md5_local,
                    cofre,
                )
                .await
                .map_err(mapear_erro)?;
            // Foto girada: o arquivo novo já está confirmado no Drive, então o antigo vai para a
            // lixeira do Drive (recuperável por 30 dias). Se falhar, o antigo só fica sobrando.
            if let Some(antigo) = foto.file_id.clone().filter(|a| !a.is_empty() && *a != file_id) {
                let _ = cliente.mandar_para_lixeira(&antigo, cofre).await;
            }
            foto.file_id = Some(file_id);
            foto.md5 = md5_local;
            foto.sha256 = sha_local;
            foto.estado_envio = "confirmado".to_string();
            foto.atualizado_em = agora_utc_iso();
            arquivos_enviados += 1;
        }

        // 2. Vídeos de acesso pendentes
        for video in obra.videos_acesso.iter_mut().filter(|v| v.excluido_em.is_none()) {
            if video.estado_envio.eq_ignore_ascii_case("confirmado")
                || video.estado_envio.eq_ignore_ascii_case("local_limpo")
            {
                continue;
            }
            let caminho = dir_obra_local.join(&video.arquivo);
            let Ok(bytes) = std::fs::read(&caminho) else {
                continue;
            };
            if bytes.is_empty() {
                continue;
            }
            let sub_id = obter_subpasta(cliente, &mut cache_subpastas, PASTA_ACESSO, &pasta_obra_id, &obra.id, cofre).await?;
            let md5_local = if video.md5.is_empty() { md5_hex(&bytes) } else { video.md5.clone() };
            let sha_local = if video.sha256.is_empty() { sha256_hex(&bytes) } else { video.sha256.clone() };
            let file_id = cliente
                .enviar_arquivo_e_confirmar(
                    &sub_id,
                    &video.arquivo,
                    "video/mp4",
                    &bytes,
                    &obra.id,
                    &video.id,
                    &sha_local,
                    &md5_local,
                    cofre,
                )
                .await
                .map_err(mapear_erro)?;
            video.file_id = Some(file_id);
            video.md5 = md5_local;
            video.sha256 = sha_local;
            video.estado_envio = "confirmado".to_string();
            video.atualizado_em = agora_utc_iso();
            arquivos_enviados += 1;
        }

        // 3. Notas com desenho ou gravação de mídia
        for nota in obra.notas.iter_mut().filter(|n| n.excluido_em.is_none()) {
            let ja_enviada = nota.drive_midia_file_id.as_ref().is_some_and(|s| !s.is_empty())
                && nota.sincronizada_versao >= nota.versao;
            if ja_enviada {
                continue;
            }
            let alvo_midia: Option<(std::path::PathBuf, String, &str)> = if let Some(d) = &nota.desenho {
                Some((dir_obra_local.join("desenhos").join(&d.png), d.png.clone(), "image/png"))
            } else if let Some(m) = &nota.midia {
                let mime = if m.arquivo.ends_with(".mp4") || m.arquivo.ends_with(".webm") {
                    "video/mp4"
                } else {
                    "audio/mp4"
                };
                Some((dir_obra_local.join("notas").join(&m.arquivo), m.arquivo.clone(), mime))
            } else {
                None
            };
            if let Some((caminho, nome_arq, mime)) = alvo_midia {
                if let Ok(bytes) = std::fs::read(&caminho) {
                    if !bytes.is_empty() {
                        let sub_id = obter_subpasta(cliente, &mut cache_subpastas, PASTA_NOTAS, &pasta_obra_id, &obra.id, cofre).await?;
                        let md5_local = md5_hex(&bytes);
                        let sha_local = sha256_hex(&bytes);
                        let item_chave = format!("{}_midia_v{}", nota.id, nota.versao);
                        let file_id = cliente
                            .enviar_arquivo_e_confirmar(
                                &sub_id,
                                &nome_arq,
                                mime,
                                &bytes,
                                &obra.id,
                                &item_chave,
                                &sha_local,
                                &md5_local,
                                cofre,
                            )
                            .await
                            .map_err(mapear_erro)?;
                        nota.drive_midia_file_id = Some(file_id);
                        arquivos_enviados += 1;
                    }
                }
            }
        }

        // 4. Anexos PDF / outros
        for anexo in obra.anexos.iter_mut().filter(|a| a.excluido_em.is_none()) {
            if anexo.file_id.as_ref().is_some_and(|s| !s.is_empty()) {
                continue;
            }
            let caminho = dir_obra_local.join("anexos").join(&anexo.arquivo);
            let Ok(bytes) = std::fs::read(&caminho) else {
                continue;
            };
            if bytes.is_empty() {
                continue;
            }
            let sub = nome_subpasta_anexo(anexo.tipo.as_deref(), anexo.equipamento_id.as_deref());
            let sub_id = obter_subpasta(cliente, &mut cache_subpastas, sub, &pasta_obra_id, &obra.id, cofre).await?;
            let md5_local = md5_hex(&bytes);
            let sha_local = if anexo.sha256.is_empty() { sha256_hex(&bytes) } else { anexo.sha256.clone() };
            let file_id = cliente
                .enviar_arquivo_e_confirmar(
                    &sub_id,
                    &anexo.nome_original,
                    mime_do_anexo(&anexo.nome_original),
                    &bytes,
                    &obra.id,
                    &anexo.id,
                    &sha_local,
                    &md5_local,
                    cofre,
                )
                .await
                .map_err(mapear_erro)?;
            anexo.file_id = Some(file_id);
            anexo.atualizado_em = agora_utc_iso();
            arquivos_enviados += 1;
        }

        // 5. Atualiza versões de sincronia de notas/equipamentos e envia obra.json
        obra.drive_pasta_id = Some(pasta_obra_id.clone());
        for nota in &mut obra.notas {
            if nota.excluido_em.is_none() && nota.sincronizada_versao < nota.versao {
                nota.sincronizada_versao = nota.versao;
            }
        }
        for eq in &mut obra.equipamentos {
            if eq.excluido_em.is_none() && eq.sincronizada_versao < eq.versao {
                eq.sincronizada_versao = eq.versao;
            }
        }
        obra.sincronizada_versao = versao_alvo;

        let obra_json = serde_json::to_vec_pretty(&obra)
            .map_err(|e| ErroDesktop::Validacao(e.to_string()))?;
        let obra_json_id = cliente
            .enviar_ou_atualizar_json(
                &pasta_obra_id,
                "job.json",
                &obra_json,
                obra.drive_obra_json_id.as_deref(),
                Some(serde_json::json!({ "obraId": obra.id, "tipo": "job_json" })),
                cofre,
            )
            .await
            .map_err(mapear_erro)?;
        obra.drive_obra_json_id = Some(obra_json_id);

        // Salva no SQLite preservando edições concorrentes posteriores a versao_alvo
        {
            let banco = estado
                .banco
                .lock()
                .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
            let lista = banco
                .listar_obras()
                .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
            let mut para_salvar: Obra = if let Some(mut atual) = lista.into_iter().find(|o| o.id == obra.id) {
                atual.drive_pasta_id = obra.drive_pasta_id.clone();
                atual.drive_obra_json_id = obra.drive_obra_json_id.clone();
                if atual.versao == versao_alvo {
                    atual.sincronizada_versao = versao_alvo;
                }
                for f in &mut atual.fotos {
                    // Só confirma se é o mesmo arquivo que subiu (a foto pode ter sido girada no meio).
                    if let Some(env) = obra.fotos.iter().find(|x| x.id == f.id && x.arquivo == f.arquivo) {
                        if env.estado_envio == "confirmado" {
                            f.estado_envio = env.estado_envio.clone();
                            f.file_id = env.file_id.clone();
                        }
                    }
                }
                for v in &mut atual.videos_acesso {
                    if let Some(env) = obra.videos_acesso.iter().find(|x| x.id == v.id) {
                        if env.estado_envio == "confirmado" {
                            v.estado_envio = env.estado_envio.clone();
                            v.file_id = env.file_id.clone();
                        }
                    }
                }
                for n in &mut atual.notas {
                    if let Some(env) = obra.notas.iter().find(|x| x.id == n.id) {
                        if env.drive_midia_file_id.is_some() {
                            n.drive_midia_file_id = env.drive_midia_file_id.clone();
                        }
                        if n.versao == env.versao {
                            n.sincronizada_versao = env.sincronizada_versao;
                        }
                    }
                }
                for eq in &mut atual.equipamentos {
                    if let Some(env) = obra.equipamentos.iter().find(|x| x.id == eq.id) {
                        if eq.versao == env.versao {
                            eq.sincronizada_versao = env.sincronizada_versao;
                        }
                    }
                }
                for ax in &mut atual.anexos {
                    if let Some(env) = obra.anexos.iter().find(|x| x.id == ax.id) {
                        if env.file_id.is_some() {
                            ax.file_id = env.file_id.clone();
                        }
                    }
                }
                atual
            } else {
                obra
            };
            para_salvar.drive_pasta_id = Some(pasta_obra_id);
            banco
                .salvar_obra(&para_salvar, None)
                .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        }
        obras_sincronizadas += 1;
    }

    // Atualiza index.json e _CONFIG/config.json na raiz
    let obras_finais = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        banco
            .listar_obras()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
    };
    let pares: Vec<_> = obras_finais
        .into_iter()
        .filter(|o| !o.so_planilha)
        .map(|o| {
            let pid = o.drive_pasta_id.clone();
            (o, pid)
        })
        .collect();
    let indice = reconstruir_indice(&pares);
    if let Ok(indice_bytes) = serde_json::to_vec_pretty(&indice) {
        let _ = cliente
            .enviar_ou_atualizar_json(
                &raiz_id,
                "index.json",
                &indice_bytes,
                None,
                Some(serde_json::json!({ "tipo": "general_index" })),
                cofre,
            )
            .await;
    }
    if let Ok(pasta_cfg_id) = cliente
        .garantir_pasta_com_propriedade("_CONFIG", &raiz_id, None, Some(("tipo", "pasta_config")), cofre)
        .await
    {
        // Preferências (tema, idioma, Personalizar...) num arquivo só delas, junto com o Android.
        let cfg_atual = sincronizar_preferencias(estado, cliente, &pasta_cfg_id, cofre)
            .await
            .unwrap_or(cfg_atual);
        if let Ok(cfg_bytes) = serde_json::to_vec_pretty(&cfg_atual) {
            let _ = cliente
                .enviar_ou_atualizar_json(
                    &pasta_cfg_id,
                    "config.json",
                    &cfg_bytes,
                    None,
                    Some(serde_json::json!({ "tipo": "config_sync" })),
                    cofre,
                )
                .await;
        }
    }

    let _ = estado.reconstruir_indice_local();
    Ok(ResumoSincroniaDrive {
        obras_sincronizadas,
        arquivos_enviados,
        erro: None,
    })
}

#[derive(Debug, Clone, Serialize)]
pub struct ResumoPlanilhaSync {
    pub config: ConfigSincronizada,
    #[serde(rename = "jobs")]
    pub obras: Vec<Obra>,
    #[serde(rename = "title")]
    pub titulo: String,
    #[serde(rename = "sheetsRead")]
    pub abas_lidas: usize,
    #[serde(rename = "jobsFound")]
    pub obras_encontradas: usize,
    #[serde(rename = "jobsImported")]
    pub obras_importadas: usize,
    #[serde(rename = "warning")]
    pub aviso: Option<String>,
}

fn construir_html_picker(
    access_token: &str,
    api_key: &str,
    app_id: &str,
    state: &str,
    origem: &str,
) -> String {
    let token_js = serde_json::to_string(access_token).unwrap_or_else(|_| "\"\"".into());
    let key_js = serde_json::to_string(api_key).unwrap_or_else(|_| "\"\"".into());
    let app_js = serde_json::to_string(app_id).unwrap_or_else(|_| "\"\"".into());
    let state_js = serde_json::to_string(state).unwrap_or_else(|_| "\"\"".into());
    let origem_js = serde_json::to_string(origem).unwrap_or_else(|_| "\"\"".into());
    format!(
        r#"<!DOCTYPE html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Obra no Bolso · Selecionar planilha</title>
<style>
  html, body {{ height: 100%; margin: 0; padding: 0; overflow: hidden; background: #f8fafc; color: #0f172a; font-family: system-ui, -apple-system, sans-serif; }}
  .wrap {{ display: flex; align-items: center; justify-content: center; height: 100%; padding: 16px; box-sizing: border-box; }}
  .card {{ max-width: 460px; width: 100%; background: #fff; border: 1px solid #cbd5e1; border-radius: 10px; padding: 20px; box-sizing: border-box; }}
  h1 {{ margin: 0 0 8px; font-size: 17px; }}
  p {{ margin: 0 0 12px; color: #475569; font-size: 13px; line-height: 1.5; }}
  .err {{ color: #b91c1c; font-weight: 600; }}
  button {{ background: #1d4ed8; color: #fff; border: 0; border-radius: 8px; padding: 10px 16px; font-size: 13px; font-weight: 600; cursor: pointer; }}
  .picker-dialog-bg {{ display: none !important; }}
  .picker-dialog {{ top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; border: 0 !important; box-shadow: none !important; margin: 0 !important; border-radius: 0 !important; }}
  .picker-dialog-content {{ width: 100% !important; height: 100% !important; padding: 0 !important; }}
</style>
</head>
<body>
<div class="wrap">
  <div class="card">
    <h1>Selecionar planilha no Google Drive</h1>
    <p id="status">Abrindo o seletor do Google Drive…</p>
    <p id="erro" class="err" style="display:none"></p>
    <button id="btn" type="button" style="display:none" onclick="abrirPicker()">Abrir seletor</button>
  </div>
</div>
<script>
const TOKEN = {token_js};
const API_KEY = {key_js};
const APP_ID = {app_js};
const STATE = {state_js};
const ORIGEM = {origem_js};
let jaEnviou = false;

function mostrarErro(msg) {{
  const el = document.getElementById('erro');
  el.textContent = msg;
  el.style.display = 'block';
}}

async function enviar(payload) {{
  if (jaEnviou) return;
  jaEnviou = true;
  try {{
    const resp = await fetch(ORIGEM + '/selecao', {{
      method: 'POST',
      headers: {{ 'Content-Type': 'application/json' }},
      keepalive: true,
      body: JSON.stringify({{ ...payload, state: STATE }})
    }});
    if (!resp.ok) mostrarErro('Falha ao retornar seleção (' + resp.status + ').');
  }} catch (e) {{
    jaEnviou = false;
    mostrarErro('Não foi possível enviar seleção ao aplicativo: ' + (e && e.message ? e.message : String(e)));
  }}
}}

function abrirPicker() {{
  try {{
    if (!window.google || !google.picker) {{
      mostrarErro('API do Google Picker não carregada.');
      return;
    }}
    const viewMinhas = new google.picker.DocsView(google.picker.ViewId.SPREADSHEETS)
      .setMimeTypes('application/vnd.google-apps.spreadsheet')
      .setIncludeFolders(false)
      .setSelectFolderEnabled(false)
      .setMode(google.picker.DocsViewMode.LIST);
    const viewCompartilhadas = new google.picker.DocsView(google.picker.ViewId.SPREADSHEETS)
      .setMimeTypes('application/vnd.google-apps.spreadsheet')
      .setOwnedByMe(false)
      .setIncludeFolders(false)
      .setSelectFolderEnabled(false)
      .setMode(google.picker.DocsViewMode.LIST);

    const largura = Math.max(480, document.documentElement.clientWidth || window.innerWidth || 920);
    const altura = Math.max(400, document.documentElement.clientHeight || window.innerHeight || 640);

    let pickerRef = null;
    const picker = new google.picker.PickerBuilder()
      .setOrigin(ORIGEM)
      .setSize(largura, altura)
      .setOAuthToken(TOKEN)
      .setDeveloperKey(API_KEY)
      .setAppId(APP_ID)
      .enableFeature(google.picker.Feature.SUPPORT_DRIVES)
      .enableFeature(google.picker.Feature.SIMPLE_UPLOAD_DISABLED)
      .addView(viewMinhas)
      .addView(viewCompartilhadas)
      .setCallback(async (data) => {{
        if (data.action === google.picker.Action.PICKED && data.docs && data.docs.length > 0) {{
          const doc = data.docs[0];
          const id = doc[google.picker.Document.ID] || doc.id || '';
          const name = doc[google.picker.Document.NAME] || doc.name || '';
          document.getElementById('status').textContent = 'Planilha selecionada: ' + (name || id);
          if (pickerRef) {{ try {{ pickerRef.setVisible(false); }} catch (_) {{}} }}
          await enviar({{ id, name }});
          try {{ window.close(); }} catch (_) {{}}
        }} else if (data.action === google.picker.Action.CANCEL) {{
          document.getElementById('status').textContent = 'Seleção cancelada.';
          if (pickerRef) {{ try {{ pickerRef.setVisible(false); }} catch (_) {{}} }}
          await enviar({{ cancelado: true }});
          try {{ window.close(); }} catch (_) {{}}
        }}
      }})
      .build();
    pickerRef = picker;
    picker.setVisible(true);
  }} catch (e) {{
    mostrarErro('Erro ao abrir seletor: ' + (e && e.message ? e.message : String(e)));
  }}
}}

function onApiLoad() {{
  gapi.load('picker', {{
    callback: () => {{
      document.getElementById('btn').style.display = 'inline-block';
      abrirPicker();
    }},
    onerror: () => mostrarErro('Não foi possível inicializar o Google Picker. Confira se a Google Picker API está ativa e a chave permite esta origem.')
  }});
}}
</script>
<script async defer src="https://apis.google.com/js/api.js" onload="onApiLoad()" onerror="mostrarErro('Sem ligação ao servidor Google Picker (apis.google.com).')"></script>
</body>
</html>"#
    )
}

fn interpretar_payload_selecao_picker(corpo: &str, state_esperado: &str) -> Result<Option<PlanilhaDrive>, ErroDesktop> {
    let payload: PayloadSelecaoPicker = serde_json::from_str(corpo)
        .map_err(|e| ErroDesktop::Validacao(format!("Payload do seletor inválido: {e}")))?;
    if payload.state != state_esperado {
        return Err(ErroDesktop::Validacao("State divergente no retorno do Google Picker.".into()));
    }
    if payload.cancelado {
        return Ok(None);
    }
    let id = payload.id.trim().to_string();
    if id.is_empty() {
        return Err(ErroDesktop::Validacao("ID da planilha ausente no retorno do Picker.".into()));
    }
    let nome = payload.name.trim().to_string();
    Ok(Some(PlanilhaDrive {
        id: id.clone(),
        nome: if nome.is_empty() { id } else { nome },
    }))
}

fn atender_conexao_picker(
    mut stream: std::net::TcpStream,
    html: &str,
    state: &str,
    origem: &str,
    tx: &mpsc::Sender<Result<Option<PlanilhaDrive>, ErroDesktop>>,
) {
    let _ = stream.set_nonblocking(false);
    let _ = stream.set_read_timeout(Some(Duration::from_secs(5)));
    let Ok(cloned) = stream.try_clone() else { return };
    let mut reader = BufReader::new(cloned);
    let mut request_line = String::new();
    if reader.read_line(&mut request_line).unwrap_or(0) == 0 {
        return;
    }
    let mut content_len = 0usize;
    loop {
        let mut h = String::new();
        if reader.read_line(&mut h).unwrap_or(0) == 0 {
            break;
        }
        let trimmed = h.trim();
        if trimmed.is_empty() {
            break;
        }
        if let Some((k, v)) = trimmed.split_once(':') {
            if k.trim().eq_ignore_ascii_case("content-length") {
                content_len = v.trim().parse::<usize>().unwrap_or(0).min(65_536);
            }
        }
    }
    let mut partes = request_line.split_whitespace();
    let metodo = partes.next().unwrap_or("");
    let caminho = partes.next().unwrap_or("");

    if metodo == "OPTIONS" {
        let resp = format!(
            "HTTP/1.1 204 No Content\r\nAccess-Control-Allow-Origin: {origem}\r\nAccess-Control-Allow-Methods: GET, POST, OPTIONS\r\nAccess-Control-Allow-Headers: Content-Type\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        );
        let _ = stream.write_all(resp.as_bytes());
        let _ = stream.flush();
    } else if metodo == "GET" && caminho.starts_with("/picker") {
        let ok_state = caminho
            .split_once('?')
            .and_then(|(_, q)| q.split('&').find_map(|p| p.strip_prefix("state=")))
            == Some(state);
        if ok_state {
            let resp = format!(
                "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: {}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n{html}",
                html.len()
            );
            let _ = stream.write_all(resp.as_bytes());
        } else {
            let body = "State inválido";
            let resp = format!(
                "HTTP/1.1 403 Forbidden\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
                body.len()
            );
            let _ = stream.write_all(resp.as_bytes());
        }
        let _ = stream.flush();
    } else if metodo == "POST" && caminho.starts_with("/selecao") {
        let mut buf = vec![0u8; content_len];
        let _ = reader.read_exact(&mut buf);
        let corpo = String::from_utf8_lossy(&buf);
        let parsed = interpretar_payload_selecao_picker(&corpo, state);
        let body = "{\"ok\":true}";
        let resp = format!(
            "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nAccess-Control-Allow-Origin: {origem}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
            body.len()
        );
        let _ = stream.write_all(resp.as_bytes());
        let _ = stream.flush();
        if let Ok(sel) = parsed {
            let _ = tx.send(Ok(sel));
        }
    } else {
        let resp = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";
        let _ = stream.write_all(resp.as_bytes());
        let _ = stream.flush();
    }
}

fn aguardar_selecao_picker_com_sinal(
    listener: TcpListener,
    html: String,
    state: String,
    origem: String,
    timeout: Duration,
    rx_externo: Option<mpsc::Receiver<()>>,
) -> Result<Option<PlanilhaDrive>, ErroDesktop> {
    listener
        .set_nonblocking(true)
        .map_err(|e| ErroDesktop::Validacao(e.to_string()))?;
    let (tx, rx) = mpsc::channel::<Result<Option<PlanilhaDrive>, ErroDesktop>>();
    let encerrado = Arc::new(AtomicBool::new(false));
    let html_arc = Arc::new(html);
    let state_arc = Arc::new(state);
    let origem_arc = Arc::new(origem);
    let limite = Instant::now() + timeout;

    loop {
        if let Ok(res) = rx.try_recv() {
            encerrado.store(true, Ordering::Relaxed);
            return res;
        }
        if let Some(ref ext) = rx_externo {
            if ext.try_recv().is_ok() {
                encerrado.store(true, Ordering::Relaxed);
                return Ok(None);
            }
        }
        match listener.accept() {
            Ok((stream, _)) => {
                let tx_c = tx.clone();
                let html_c = Arc::clone(&html_arc);
                let state_c = Arc::clone(&state_arc);
                let origem_c = Arc::clone(&origem_arc);
                let enc_c = Arc::clone(&encerrado);
                std::thread::spawn(move || {
                    if !enc_c.load(Ordering::Relaxed) {
                        atender_conexao_picker(stream, &html_c, &state_c, &origem_c, &tx_c);
                    }
                });
            }
            Err(e) if e.kind() == std::io::ErrorKind::WouldBlock => {
                if Instant::now() >= limite {
                    encerrado.store(true, Ordering::Relaxed);
                    return Ok(None);
                }
                std::thread::sleep(Duration::from_millis(60));
            }
            Err(e) => {
                encerrado.store(true, Ordering::Relaxed);
                return Err(ErroDesktop::Validacao(e.to_string()));
            }
        }
    }
}

#[cfg(test)]
#[allow(dead_code)]
fn aguardar_selecao_picker(
    listener: TcpListener,
    html: String,
    state: String,
    origem: String,
    timeout: Duration,
) -> Result<Option<PlanilhaDrive>, ErroDesktop> {
    aguardar_selecao_picker_com_sinal(listener, html, state, origem, timeout, None)
}

pub async fn escolher_planilha_drive_impl(
    app: Option<&tauri::AppHandle>,
    _estado: &EstadoApp,
) -> Result<Option<PlanilhaDrive>, ErroDesktop> {
    let creds = credenciais_desktop().ok_or_else(|| {
        ErroDesktop::Validacao("O login Google ainda não foi configurado neste build.".into())
    })?;
    let picker = configuracao_picker_desktop().ok_or_else(|| {
        ErroDesktop::Validacao(
            "Configure a chave do Google Picker (picker.api_key em config/google.local.toml) para navegar nos arquivos do Drive.".into(),
        )
    })?;

    let cofre = cofre_padrao();
    let mut cliente = ClienteDrive::new(
        TOKEN_ENDPOINT,
        DRIVE_BASE_URL,
        &creds.client_id,
        &creds.client_secret,
    )
    .map_err(mapear_erro)?;
    let token = renovar_ou_marcar(&mut cliente, &cofre).await.map_err(mapear_erro)?;

    let state = gerar_pkce().state;

    let listener = TcpListener::bind("127.0.0.1:0")
        .map_err(|e| ErroDesktop::Validacao(format!("Não foi possível abrir porta local do Picker: {e}")))?;
    let porta = listener
        .local_addr()
        .map_err(|e| ErroDesktop::Validacao(e.to_string()))?
        .port();
    let origem = format!("http://127.0.0.1:{porta}");
    let url = format!("{origem}/picker?state={state}");
    let html = construir_html_picker(&token, &picker.api_key, &picker.app_id, &state, &origem);

    let (tx_fechou, rx_fechou) = mpsc::channel::<()>();
    let mut janela_aberta_no_app = false;
    if let Some(app_handle) = app {
        if let Some(antiga) = app_handle.get_webview_window("google-picker") {
            let _ = antiga.close();
        }
        if let Ok(parsed_url) = tauri::Url::parse(&url) {
            if let Ok(win) = tauri::WebviewWindowBuilder::new(
                app_handle,
                "google-picker",
                tauri::WebviewUrl::External(parsed_url),
            )
            .title("Selecionar planilha · Obra no Bolso")
            .inner_size(940.0, 660.0)
            .center()
            .build()
            {
                let tx_ev = tx_fechou.clone();
                win.on_window_event(move |ev| {
                    if matches!(ev, tauri::WindowEvent::Destroyed) {
                        let _ = tx_ev.send(());
                    }
                });
                janela_aberta_no_app = true;
            }
        }
    }
    if !janela_aberta_no_app {
        open::that(&url).map_err(|e| {
            ErroDesktop::Validacao(format!("Não foi possível abrir o seletor para escolher a planilha: {e}"))
        })?;
    }

    let res = tokio::task::spawn_blocking(move || {
        aguardar_selecao_picker_com_sinal(
            listener,
            html,
            state,
            origem,
            Duration::from_secs(TIMEOUT_LOGIN_SEGS),
            Some(rx_fechou),
        )
    })
    .await
    .map_err(|e| ErroDesktop::Validacao(format!("Falha ao aguardar Google Picker: {e}")))?;

    if let Some(app_handle) = app {
        if let Some(win) = app_handle.get_webview_window("google-picker") {
            let _ = win.close();
            let _ = win.destroy();
        }
    }
    res
}

fn norm_dedup(s: &str) -> String {
    s.trim().to_uppercase().split_whitespace().collect::<Vec<_>>().join(" ")
}

async fn validar_e_ler_planilha_com_token(
    estado: &EstadoApp,
    token: Option<&str>,
    spreadsheet_id: &str,
    tecnico_agenda: &str,
) -> Result<(String, usize, usize, usize), ErroDesktop> {
    let hoje = Local::now().date_naive();
    let (meta, resp, ano_padrao) = match token {
        Some(tok) => {
            let cliente = ClientePlanilhaSomenteLeitura::new(SHEETS_BASE_URL);
            match cliente.obter_metadados(spreadsheet_id, tok).await {
                Ok(meta) => {
                    let ano_padrao = inferir_ano_planilha(&meta.titulo, hoje);
                    let mut abas_leitura =
                        selecionar_abas_atuais_e_futuras(&meta.abas, &meta.titulo, hoje);
                    if abas_leitura.is_empty() {
                        abas_leitura = meta
                            .abas
                            .iter()
                            .filter(|a| !a.trim().eq_ignore_ascii_case("MODELO"))
                            .take(2)
                            .cloned()
                            .collect();
                    }
                    match cliente.ler_abas(spreadsheet_id, &abas_leitura, tok).await {
                        Ok(resp) => (meta, resp, ano_padrao),
                        Err(obra_core::spreadsheet::ErroPlanilha::SemAcesso) => {
                            let (titulo_pub, bytes) =
                                obra_core::spreadsheet::baixar_xlsx_publico(spreadsheet_id)
                                    .await
                                    .map_err(|_| ErroDesktop::Validacao(
                                        "Sem acesso à planilha (HTTP 404). Se ela for privada ou compartilhada só com sua conta, clique na lupa (Google Picker) para autorizar; se for pública, verifique se está liberada para quem tem o link.".into(),
                                    ))?;
                            let (meta_pub, resp_pub) = crate::public_xlsx::ler_xlsx_para_planilha(
                                &bytes,
                                titulo_pub.as_deref(),
                                spreadsheet_id,
                                hoje,
                            )
                            .map_err(|e| ErroDesktop::Validacao(e.to_string()))?;
                            let ano_pub = inferir_ano_planilha(&meta_pub.titulo, hoje);
                            (meta_pub, resp_pub, ano_pub)
                        }
                        Err(e) => return Err(ErroDesktop::Validacao(e.to_string())),
                    }
                }
                Err(obra_core::spreadsheet::ErroPlanilha::SemAcesso) => {
                    let (titulo_pub, bytes) =
                        obra_core::spreadsheet::baixar_xlsx_publico(spreadsheet_id)
                            .await
                            .map_err(|_| ErroDesktop::Validacao(
                                "Sem acesso à planilha (HTTP 404). Se ela for privada ou compartilhada só com sua conta, clique na lupa (Google Picker) para autorizar; se for pública, verifique se está liberada para quem tem o link.".into(),
                            ))?;
                    let (meta_pub, resp_pub) = crate::public_xlsx::ler_xlsx_para_planilha(
                        &bytes,
                        titulo_pub.as_deref(),
                        spreadsheet_id,
                        hoje,
                    )
                    .map_err(|e| ErroDesktop::Validacao(e.to_string()))?;
                    let ano_pub = inferir_ano_planilha(&meta_pub.titulo, hoje);
                    (meta_pub, resp_pub, ano_pub)
                }
                Err(e) => return Err(ErroDesktop::Validacao(e.to_string())),
            }
        }
        None => {
            let (titulo_pub, bytes) = obra_core::spreadsheet::baixar_xlsx_publico(spreadsheet_id)
                .await
                .map_err(|_| ErroDesktop::Validacao(
                    "Sem acesso à planilha sem conta Google conectada. Conecte sua conta Google e use a lupa (Google Picker), ou libere a planilha para 'Qualquer pessoa com o link'.".into(),
                ))?;
            let (meta_pub, resp_pub) = crate::public_xlsx::ler_xlsx_para_planilha(
                &bytes,
                titulo_pub.as_deref(),
                spreadsheet_id,
                hoje,
            )
            .map_err(|e| ErroDesktop::Validacao(e.to_string()))?;
            let ano_pub = inferir_ano_planilha(&meta_pub.titulo, hoje);
            (meta_pub, resp_pub, ano_pub)
        }
    };

    validar_formato_planilha(&resp).map_err(|e| ErroDesktop::Validacao(e.to_string()))?;

    let abas_lidas = resp.sheets.len();
    if tecnico_agenda.trim().is_empty() {
        return Ok((meta.titulo, abas_lidas, 0, 0));
    }

    let mut todas_linhas = Vec::new();
    for aba in &resp.sheets {
        todas_linhas.extend(extrair_obras_da_aba(aba));
    }
    let filtradas = filtrar_linhas_agenda(&todas_linhas, hoje, tecnico_agenda, ano_padrao);
    let encontradas = filtradas.len();
    let mut importadas = 0usize;

    let existentes = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        banco
            .listar_obras()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
    };

    for linha in filtradas {
        let chave_canon = chave_canonica_planilha(spreadsheet_id, &linha.fo, &linha.cliente, &linha.dia_bloco);
        let id_det = id_deterministico_planilha(spreadsheet_id, &linha.fo, &linha.cliente, &linha.dia_bloco);
        let ja_existe = existentes.iter().find(|o| {
            o.excluido_em.is_none()
                && o.predio_id.is_none()
                && (o.id == id_det
                    || o.spreadsheet_key.as_deref() == Some(chave_canon.as_str())
                    || o.planilha.as_ref().is_some_and(|p| {
                        p.spreadsheet_id == spreadsheet_id
                            && p.aba == linha.aba
                            && p.linha == linha.linha_numero
                    })
                    || (!linha.fo.trim().is_empty()
                        && norm_dedup(&o.dados.fo.valor) == norm_dedup(&linha.fo)
                        && norm_dedup(&o.dados.cliente.valor) == norm_dedup(&linha.cliente))
                    || (norm_dedup(&o.dados.cliente.valor) == norm_dedup(&linha.cliente)
                        && !linha.dia_bloco.trim().is_empty()
                        && norm_dedup(&o.dados.data_visita.valor) == norm_dedup(&linha.dia_bloco)))
        });
        if let Some(existente) = ja_existe {
            // Obra já importada: só acompanha o link da pasta, que pode ter sido posto depois na planilha.
            let link = linha.link_pasta_planilha.as_deref().and_then(link_pasta_drive);
            if link.is_some() && existente.link_pasta_planilha != link {
                let mut obra = existente.clone();
                obra.link_pasta_planilha = link;
                let banco = estado
                    .banco
                    .lock()
                    .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
                banco
                    .salvar_obra(&obra, None)
                    .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
            }
            continue;
        }

        let nome_base = if !linha.cliente.trim().is_empty() {
            linha.cliente.clone()
        } else if !linha.fo.trim().is_empty() {
            linha.fo.clone()
        } else {
            format!("Linha {}", linha.linha_numero)
        };
        let input = NovaObraInput {
            nome: nome_base,
            eh_predio: linha.apartamento_negrito.is_some(),
            fo: linha.fo.clone(),
            orc: linha.orc.clone(),
            cliente: linha.cliente.clone(),
            dono_da_obra: String::new(),
            telefone: linha.telefone.clone(),
            telefone_dono: String::new(),
            contato: linha.contato.clone(),
            material: linha.material.clone(),
            espessura: linha.espessura.clone(),
            frentes: String::new(),
            instalacao: linha.instalacao.clone(),
            pormenores: linha.pormenores.clone(),
            data_visita: linha.dia_bloco.clone(),
            tecnico: linha.tecnico.clone(),
            morada: linha.morada.clone(),
            coordenada_ou_link: linha.link_morada.clone().unwrap_or_default(),
        };
        let mut res = gravar_nova_obra(estado, input)?;
        let id_tmp = std::mem::replace(&mut res.obra.id, id_det);
        res.obra.spreadsheet_key = Some(chave_canon);
        let agora = agora_utc_iso();
        for (i, np) in linha.notas.iter().enumerate() {
            res.obra.notas.push(Nota {
                id: crate::commands::id_item_planilha(&res.obra.id, "nota", i),
                tipo: match np.tipo {
                    TipoNotaPlanilha::Nota => TipoNota::Nota,
                    TipoNotaPlanilha::SolicitarCliente => TipoNota::SolicitarCliente,
                    TipoNotaPlanilha::Alerta => TipoNota::Alerta,
                },
                origem: OrigemNota::Obra,
                texto: np.texto.clone(),
                desenho: None,
                midia: None,
                drive_midia_file_id: None,
                ordem: 0,
                criada_em: agora.clone(),
                atualizado_em: agora.clone(),
                atualizado_por: estado.aparelho_id.clone(),
                versao: 1,
                sincronizada_versao: 0,
                historico: Vec::new(),
                excluido_em: None,
            });
        }
        crate::commands::preencher_equipamentos_planilha(&mut res.obra, &linha, &estado.aparelho_id, &agora);
        res.obra.origem = "planilha".into();
        res.obra.so_planilha = true;
        res.obra.link_pasta_planilha = linha.link_pasta_planilha.as_deref().and_then(link_pasta_drive);
        res.obra.planilha = Some(OrigemPlanilhaObra {
            spreadsheet_id: spreadsheet_id.to_string(),
            aba: linha.aba,
            linha: linha.linha_numero,
            importada_em: agora,
        });
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let _ = banco.remover_obra_local(&id_tmp);
        banco
            .salvar_obra(&res.obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        importadas += 1;
    }

    Ok((meta.titulo, abas_lidas, encontradas, importadas))
}

async fn obter_token_opcional() -> Option<String> {
    let (_, mut cliente) = cliente_google().ok()?;
    if let Ok(Some(t)) = renovar_leitura(&mut cliente).await {
        return Some(t);
    }
    renovar_ou_marcar(&mut cliente, &cofre_padrao()).await.ok()
}

pub async fn validar_e_vincular_planilha_impl(
    estado: &EstadoApp,
    spreadsheet_id_ou_url: &str,
    nome_manual: &str,
) -> Result<ResumoPlanilhaSync, ErroDesktop> {
    let spreadsheet_id = extrair_id_planilha(spreadsheet_id_ou_url).ok_or_else(|| {
        ErroDesktop::Validacao("Informe um ID ou URL válida do Google Sheets.".into())
    })?;
    let token = obter_token_opcional().await;

    let mut cfg = estado.garantir_config()?;
    let tecnico = cfg.tecnico_agenda.valor.trim().to_string();
    let (titulo, abas_lidas, encontradas, importadas) =
        validar_e_ler_planilha_com_token(estado, token.as_deref(), &spreadsheet_id, &tecnico).await?;

    let agora = agora_utc_iso();
    let nome_final = if !titulo.trim().is_empty() {
        titulo.clone()
    } else if !nome_manual.trim().is_empty() {
        nome_manual.trim().to_string()
    } else {
        format!("Planilha {spreadsheet_id}")
    };

    if let Some(ex) = cfg
        .planilhas
        .valor
        .iter_mut()
        .find(|p| p.spreadsheet_id == spreadsheet_id)
    {
        ex.nome = nome_final.clone();
        ex.ultima_leitura_em = Some(agora.clone());
    } else {
        cfg.planilhas.valor.push(PlanilhaVinculada {
            spreadsheet_id: spreadsheet_id.clone(),
            nome: nome_final.clone(),
            dono: "conta_google".into(),
            ativa: true,
            adicionada_em: agora.clone(),
            ultima_leitura_em: Some(agora.clone()),
        });
    }
    cfg.planilhas.atualizado_em = agora.clone();
    cfg.planilhas.atualizado_por = estado.aparelho_id.clone();
    cfg.planilhas.versao += 1;

    let obras = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        banco
            .salvar_config(&cfg, &agora)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        banco
            .listar_obras()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
    };

    Ok(ResumoPlanilhaSync {
        config: cfg,
        obras,
        titulo: nome_final,
        abas_lidas,
        obras_encontradas: encontradas,
        obras_importadas: importadas,
        aviso: if tecnico.is_empty() {
            Some("Informe o Técnico da agenda nas Opções para importar suas obras futuras.".into())
        } else {
            None
        },
    })
}

pub async fn sincronizar_planilhas_impl(estado: &EstadoApp) -> Result<ResumoPlanilhaSync, ErroDesktop> {
    let token = obter_token_opcional().await;

    let mut cfg = estado.garantir_config()?;
    let tecnico = cfg.tecnico_agenda.valor.trim().to_string();
    let mut total_abas = 0usize;
    let mut total_encontradas = 0usize;
    let mut total_importadas = 0usize;
    let mut ultimo_titulo = String::new();
    let agora = agora_utc_iso();

    for pl in cfg.planilhas.valor.iter_mut().filter(|p| p.ativa) {
        let (titulo, abas, enc, imp) =
            validar_e_ler_planilha_com_token(estado, token.as_deref(), &pl.spreadsheet_id, &tecnico).await?;
        if !titulo.trim().is_empty() {
            pl.nome = titulo.clone();
            ultimo_titulo = titulo;
        }
        pl.ultima_leitura_em = Some(agora.clone());
        total_abas += abas;
        total_encontradas += enc;
        total_importadas += imp;
    }

    if total_abas > 0 {
        cfg.planilhas.atualizado_em = agora.clone();
        cfg.planilhas.atualizado_por = estado.aparelho_id.clone();
        cfg.planilhas.versao += 1;
    }

    let obras = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        banco
            .salvar_config(&cfg, &agora)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        banco
            .listar_obras()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
    };

    Ok(ResumoPlanilhaSync {
        config: cfg,
        obras,
        titulo: ultimo_titulo,
        abas_lidas: total_abas,
        obras_encontradas: total_encontradas,
        obras_importadas: total_importadas,
        aviso: if tecnico.is_empty() {
            Some("Informe o Técnico da agenda nas Opções para importar suas obras futuras.".into())
        } else {
            None
        },
    })
}

/// Baixa `_CONFIG/preferences.json`, aplica o que chegou mais novo e envia a junção.
/// Devolve a configuração já atualizada. Falha de rede não apaga nada: fica para a próxima.
async fn sincronizar_preferencias(
    estado: &EstadoApp,
    cliente: &mut ClienteDrive,
    pasta_cfg_id: &str,
    cofre: &dyn CofreCredenciais,
) -> Result<ConfigSincronizada, ErroDesktop> {
    use obra_core::preferences::{ler_arquivo, mesclar, ARQUIVO_PREFERENCIAS};
    let arquivo_id = cliente
        .buscar_arquivo_por_nome(pasta_cfg_id, ARQUIVO_PREFERENCIAS, cofre)
        .await
        .map_err(mapear_erro)?;
    let remoto = match &arquivo_id {
        Some(id) => ler_arquivo(&cliente.baixar_arquivo_bytes(id, cofre).await.map_err(mapear_erro)?),
        None => None,
    };
    // Lê de novo agora: a pessoa pode ter mudado algo enquanto as obras sincronizavam.
    let cfg = estado.garantir_config()?;
    let local = crate::preferencias::entradas_locais(estado, &cfg);
    let r = mesclar(&local, remoto.as_ref());
    let (nova, aplicadas) = crate::preferencias::aplicar(&cfg, &r.aplicar, |c| {
        crate::commands::validar_personalizacao(c).is_ok()
    });
    if !aplicadas.is_empty() {
        {
            let banco = estado
                .banco
                .lock()
                .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
            banco
                .salvar_config(&nova, &agora_utc_iso())
                .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        }
        crate::preferencias::anotar_datas_recebidas(estado, &r.aplicar, &aplicadas);
    }
    if remoto.as_ref() != Some(&r.arquivo) {
        let bytes = serde_json::to_vec_pretty(&r.arquivo).map_err(|e| ErroDesktop::Validacao(e.to_string()))?;
        cliente
            .enviar_ou_atualizar_json(
                pasta_cfg_id,
                ARQUIVO_PREFERENCIAS,
                &bytes,
                arquivo_id.as_deref(),
                Some(serde_json::json!({ "tipo": "preferences_sync" })),
                cofre,
            )
            .await
            .map_err(mapear_erro)?;
    }
    Ok(nova)
}

#[tauri::command]
pub fn status_google_drive_cmd(estado: State<'_, EstadoApp>) -> Result<StatusGoogleDrive, String> {
    status_google_drive_impl(&estado).map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn conectar_google_drive_cmd(app: tauri::AppHandle, estado: State<'_, EstadoApp>) -> Result<StatusGoogleDrive, String> {
    let res = conectar_google_drive_impl(&estado).await.map_err(|e| e.to_string());
    // Depois do login no navegador, traz a janela do app de volta para a frente.
    trazer_app_para_frente(&app);
    res
}

/// Mostra, restaura e foca a janela principal. Se o Windows não deixar roubar o foco,
/// ao menos pisca o ícone na barra de tarefas.
fn trazer_app_para_frente(app: &tauri::AppHandle) {
    let Some(janela) = app.webview_windows().into_values().find(|w| w.label() != "google-picker") else {
        return;
    };
    let _ = janela.unminimize();
    let _ = janela.show();
    // Truque comum no Windows: ficar "sempre no topo" por um instante traz a janela à frente.
    let _ = janela.set_always_on_top(true);
    let _ = janela.set_always_on_top(false);
    if janela.set_focus().is_err() {
        let _ = janela.request_user_attention(Some(tauri::UserAttentionType::Informational));
    }
}

#[tauri::command]
pub fn desconectar_google_drive_cmd(estado: State<'_, EstadoApp>) -> Result<StatusGoogleDrive, String> {
    desconectar_google_drive_impl(&estado).map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn permitir_planilhas_drive_cmd(estado: State<'_, EstadoApp>) -> Result<ListaPlanilhas, String> {
    permitir_planilhas_drive_impl(&estado).await.map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn buscar_planilhas_drive_cmd() -> Result<ListaPlanilhas, String> {
    buscar_planilhas_drive_impl().await.map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn sincronizar_google_drive_cmd(estado: State<'_, EstadoApp>) -> Result<ResumoSincroniaDrive, String> {
    sincronizar_google_drive_impl(&estado).await.map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn escolher_planilha_drive_cmd(app: tauri::AppHandle, estado: State<'_, EstadoApp>) -> Result<Option<PlanilhaDrive>, String> {
    escolher_planilha_drive_impl(Some(&app), &estado).await.map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn validar_e_vincular_planilha_cmd(
    estado: State<'_, EstadoApp>,
    spreadsheet_id_ou_url: String,
    nome: String,
) -> Result<ResumoPlanilhaSync, String> {
    validar_e_vincular_planilha_impl(&estado, &spreadsheet_id_ou_url, &nome)
        .await
        .map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn sincronizar_planilhas_cmd(estado: State<'_, EstadoApp>) -> Result<ResumoPlanilhaSync, String> {
    sincronizar_planilhas_impl(&estado).await.map_err(|e| e.to_string())
}

#[cfg(test)]
mod testes {
    use super::*;
    use tempfile::tempdir;

    #[test]
    fn foto_de_perfil_so_dos_servidores_do_google() {
        assert!(url_foto_confiavel("https://lh3.googleusercontent.com/a/abc=s96-c"));
        // Erros de propósito: http, outro domínio, domínio parecido, esquema estranho.
        assert!(!url_foto_confiavel("http://lh3.googleusercontent.com/a/abc"));
        assert!(!url_foto_confiavel("https://exemplo.com/foto.jpg"));
        assert!(!url_foto_confiavel("https://googleusercontent.com.mal.com/x"));
        assert!(!url_foto_confiavel("https://malgoogleusercontent.com/x"));
        assert!(!url_foto_confiavel("file:///C:/Windows/win.ini"));
        assert!(!url_foto_confiavel(""));
    }

    #[test]
    fn perfil_ilegivel_ou_ausente_vira_vazio_e_desligado_nao_pede_reconectar() {
        let dir = tempdir().unwrap();
        let estado = EstadoApp::abrir_em(dir.path(), true).unwrap();
        assert_eq!(ler_perfil_google(&estado), PerfilGoogle::default());
        std::fs::write(dir.path().join(ARQUIVO_PERFIL), b"{lixo").unwrap();
        assert_eq!(ler_perfil_google(&estado), PerfilGoogle::default());
        assert!(!precisa_reconectar(false));
    }

    #[test]
    fn extrai_credenciais_toml_e_mantem_escopo_nao_sensivel() {
        let exemplo = r#"
[desktop]
client_id = "12345-abc.apps.googleusercontent.com"
client_secret = "segredo-publico-desktop"
"#;
        assert_eq!(
            extrair_toml_simples(exemplo, "desktop", "client_id").as_deref(),
            Some("12345-abc.apps.googleusercontent.com")
        );
        assert_eq!(
            extrair_toml_simples(exemplo, "desktop", "client_secret").as_deref(),
            Some("segredo-publico-desktop")
        );
        assert!(escopos_oauth().contains(&"https://www.googleapis.com/auth/drive.file"));
        assert!(!escopos_oauth().contains(&"https://www.googleapis.com/auth/drive"));
        // A leitura das planilhas é outra permissão: só leitura, e nunca junto da sincronização.
        assert!(ESCOPOS_PLANILHAS.iter().all(|e| e.ends_with(".readonly") && !escopos_oauth().contains(e)));
        assert!(leitura_aceita(&format!("openid {}", ESCOPOS_PLANILHAS.join(" "))));
        assert!(!leitura_aceita(ESCOPOS_PLANILHAS[0]) && !leitura_aceita(""));
    }

    #[test]
    fn status_e_desconexao_funcionam_localmente_sem_configurar_google() {
        let dir = tempdir().unwrap();
        let estado = EstadoApp::abrir_em(dir.path(), false).unwrap();
        let status = status_google_drive_impl(&estado).unwrap();
        assert!(!status.conectado);
        assert_eq!(status.pasta_raiz_nome, "OBRA NO BOLSO");

        {
            let banco = estado.banco.lock().unwrap();
            banco
                .salvar_sincronia_google(Some("giosepe@exemplo.com"), Some("pasta-1"))
                .unwrap();
        }
        let conectado = status_google_drive_impl(&estado).unwrap();
        assert!(conectado.conectado);
        assert_eq!(conectado.email.as_deref(), Some("giosepe@exemplo.com"));
        assert_eq!(conectado.pasta_raiz_id.as_deref(), Some("pasta-1"));

        let desconectado = desconectar_google_drive_impl(&estado).unwrap();
        assert!(!desconectado.conectado);
        assert!(desconectado.email.is_none());
    }

    #[test]
    fn picker_valida_state_e_aceita_planilha_ou_cancelamento() {
        let rej = interpretar_payload_selecao_picker(
            r#"{"id":"abc","name":"Agenda","state":"errado"}"#,
            "certo",
        );
        assert!(rej.is_err());

        let ok = interpretar_payload_selecao_picker(
            r#"{"id":"123","name":"RECTIFICAÇÃO 2027","state":"st1"}"#,
            "st1",
        )
        .unwrap()
        .unwrap();
        assert_eq!(ok.id, "123");
        assert_eq!(ok.nome, "RECTIFICAÇÃO 2027");

        let cancel = interpretar_payload_selecao_picker(
            r#"{"cancelado":true,"state":"st1"}"#,
            "st1",
        )
        .unwrap();
        assert!(cancel.is_none());

        let html = construir_html_picker("tok", "key", "999", "st1", "http://127.0.0.1:4321");
        assert!(html.contains("SUPPORT_DRIVES"));
        assert!(html.contains("SIMPLE_UPLOAD_DISABLED"));
        assert!(html.contains("application/vnd.google-apps.spreadsheet"));
        assert!(html.contains("setOwnedByMe(false)"));
        assert!(html.contains("setIncludeFolders(false)"));

        assert_eq!(
            resolver_app_id_numerico(Some("123456789"), Some("999-abc.apps.googleusercontent.com")).as_deref(),
            Some("123456789")
        );
        assert_eq!(
            resolver_app_id_numerico(Some("obra-no-bolso-abcdef"), Some("987654321-xyz.apps.googleusercontent.com")).as_deref(),
            Some("987654321")
        );
        assert_eq!(
            resolver_app_id_numerico(Some("invalido"), Some("tambem-invalido")),
            None
        );
    }

    #[test]
    fn parse_obra_remota_aceita_formato_plano_android_e_oficial() {
        let plano = serde_json::json!({
            "id": "obra-and-1",
            "nome": "OBRA TESTE ANDROID",
            "fo": "123",
            "cliente": "JOAO",
            "tipo": "obra",
            "estado": "em_obra",
            "criadoEm": "2026-12-15T10:00:00Z",
            "atualizadoEm": "2026-12-15T10:05:00Z",
            "versao": 2,
            "fotos": [
                { "id": "f1", "contexto": "obra", "formato": "jpg", "fileId": "drv-f1", "bytes": 1234, "estadoEnvio": "CONFIRMADO" }
            ],
            "equipamentos": [
                { "id": "eq1", "categoriaId": "placa", "rotulo": "Placa", "marca": "Bosch", "modelo": "PUE", "origem": "cliente", "medidaCorteCm": "56.0", "versao": 1 }
            ],
            "notas": [
                { "id": "n1", "tipo": "nota", "origem": "obra", "texto": "Nota vinda do Android", "versao": 1 }
            ]
        });
        let parseada = parse_obra_remota(&serde_json::to_vec(&plano).unwrap(), "pasta-drv", "json-drv").unwrap();
        assert_eq!(parseada.id, "obra-and-1");
        assert_eq!(parseada.dados.nome.valor, "OBRA TESTE ANDROID");
        assert_eq!(parseada.drive_pasta_id.as_deref(), Some("pasta-drv"));
        assert_eq!(parseada.drive_obra_json_id.as_deref(), Some("json-drv"));
        assert_eq!(parseada.fotos[0].file_id.as_deref(), Some("drv-f1"));
        assert_eq!(parseada.equipamentos[0].categoria, "placa");
        assert_eq!(parseada.notas[0].texto, "Nota vinda do Android");

        let oficial_bytes = serde_json::to_vec(&parseada).unwrap();
        let reparse = parse_obra_remota(&oficial_bytes, "pasta-2", "json-2").unwrap();
        assert_eq!(reparse.dados.nome.valor, "OBRA TESTE ANDROID");
        assert_eq!(reparse.drive_pasta_id.as_deref(), Some("pasta-2"));
        assert!(!reparse.so_planilha);
    }

    #[test]
    fn registrar_edicao_limpa_so_planilha() {
        let mut obra = obra_core::rules::job::criar_obra("SILVA", TipoObra::Obra, "planilha", "pc-1", "2026-12-16T08:00:00Z");
        obra.so_planilha = true;
        obra_core::rules::job::registrar_edicao_obra(&mut obra, "pc-1", "2026-12-16T08:05:00Z");
        assert!(!obra.so_planilha);
    }

    #[tokio::test]
    #[ignore = "Executa limpeza pontual das pastas e arquivos de clientes em OBRA NO BOLSO no Drive real"]
    async fn limpar_clientes_drive_pontual() {
        let Some(creds) = credenciais_desktop() else {
            println!("SEM_CREDS_GOOGLE");
            return;
        };
        let cofre = cofre_padrao();
        let mut cliente = ClienteDrive::new(
            TOKEN_ENDPOINT,
            DRIVE_BASE_URL,
            &creds.client_id,
            &creds.client_secret,
        )
        .unwrap();
        if renovar_ou_marcar(&mut cliente, &cofre).await.is_err() {
            println!("TOKEN_DRIVE_AUSENTE_OU_EXPIRADO");
            return;
        }
        let raiz_id = cliente.garantir_pasta_raiz("OBRA NO BOLSO", &cofre).await.unwrap();
        let filhos = cliente.listar_filhos_limpeza_drive(&raiz_id, &cofre).await.unwrap();
        let mut removidos = 0usize;
        for (fid, nome) in filhos {
            if cliente.excluir_arquivo(&fid, &cofre).await.is_ok() {
                println!("REMOVIDO_DRIVE: {nome} ({fid})");
                removidos += 1;
            }
        }
        println!("DRIVE_LIMPO_TOTAL={removidos}");
    }
}

#[cfg(test)]
mod testes_subpastas_drive {
    use super::*;

    #[test]
    fn pastas_renomeadas_guardam_a_chave_antiga() {
        // A chave antiga faz a pasta que já existe no Drive ser achada e só renomeada.
        assert_eq!(chave_subpasta(PASTA_PROJETO), "PROJETO EM OBRA");
        assert_eq!(chave_subpasta(PASTA_RASCUNHO), "DESENHO TECNICO");
        assert_eq!(chave_subpasta(PASTA_ACESSO), "ACESSO A OBRA");
        assert_eq!(chave_subpasta(PASTA_FOTOS), PASTA_FOTOS);
        assert_eq!(chave_subpasta(PASTA_EQUIPAMENTOS), PASTA_EQUIPAMENTOS);
    }

    #[test]
    fn cada_contexto_vai_para_a_sua_pasta_e_nenhum_para_encomenda() {
        assert_eq!(nome_subpasta_foto(ContextoFoto::DesenhoTecnico), "RASCUNHO");
        assert_eq!(nome_subpasta_foto(ContextoFoto::Rascunho), "RASCUNHO");
        assert_eq!(nome_subpasta_foto(ContextoFoto::AcessoObra), "ACESSO À OBRA");
        assert_eq!(nome_subpasta_foto(ContextoFoto::Equipamento), "EQUIPAMENTOS");
        assert_eq!(nome_subpasta_foto(ContextoFoto::Obra), "FOTOS DA OBRA");
        assert_eq!(nome_subpasta_anexo(Some("project"), None), "PROJETO DE OBRA");
        assert_eq!(nome_subpasta_anexo(None, Some("eq1")), "EQUIPAMENTOS");
        assert_eq!(nome_subpasta_anexo(None, Some("")), "FOTOS DA OBRA");
        assert_eq!(nome_subpasta_anexo(Some("outro"), None), "FOTOS DA OBRA");
        assert_eq!(nome_subpasta_anexo(None, None), "FOTOS DA OBRA");
    }

    #[test]
    fn link_da_planilha_vai_e_volta_no_job_json() {
        let mut obra = obra_core::rules::job::criar_obra(
            "Teste",
            obra_core::model::TipoObra::Obra,
            "pc",
            "pc-1",
            "2026-12-22T10:00:00Z",
        );
        obra.link_pasta_planilha = Some("https://drive.google.com/drive/folders/abc".into());
        let json = serde_json::to_string(&obra).unwrap();
        assert!(json.contains("\"sheetFolderLink\":\"https://drive.google.com/drive/folders/abc\""));
        let volta: Obra = serde_json::from_str(&json).unwrap();
        assert_eq!(volta.link_pasta_planilha, obra.link_pasta_planilha);
        // Sem link, o campo nem aparece (job.json antigo continua igual).
        obra.link_pasta_planilha = None;
        assert!(!serde_json::to_string(&obra).unwrap().contains("sheetFolderLink"));
    }
}
