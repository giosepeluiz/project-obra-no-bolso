//! Verificador e aplicador seguro de atualizações:
//! fonte única do repositório de releases, comparação SemVer anti-downgrade,
//! conferência obrigatória de SHA-256 e transporte estritamente HTTPS.

use std::path::{Path, PathBuf};
use std::time::Duration;

use sha2::{Digest, Sha256};

/// Fonte única do repositório de releases publicadas.
pub const REPOSITORIO_RELEASES: &str = "giosepeluiz/project-obra-no-bolso";
pub const API_RELEASES_GITHUB: &str =
    "https://api.github.com/repos/giosepeluiz/project-obra-no-bolso/releases/latest";

#[derive(Debug, Clone, serde::Serialize, PartialEq, Eq)]
pub struct ResultadoValidacaoAtualizacao {
    #[serde(rename = "canUpdate")]
    pub pode_atualizar: bool,
    #[serde(rename = "currentVersion")]
    pub versao_atual: String,
    #[serde(rename = "candidateVersion")]
    pub versao_candidata: String,
    #[serde(rename = "computedSha256")]
    pub sha256_calculado: String,
    #[serde(rename = "reason")]
    pub motivo: String,
}

#[derive(Debug, Clone, serde::Serialize, serde::Deserialize, PartialEq, Eq)]
pub struct AssetRelease {
    #[serde(rename = "name", alias = "nome")]
    pub nome: String,
    #[serde(rename = "downloadUrl", alias = "urlDownload")]
    pub url_download: String,
}

#[derive(Debug, Clone, serde::Serialize, serde::Deserialize, PartialEq, Eq)]
pub struct ReleasePublicada {
    #[serde(rename = "version", alias = "versao")]
    pub versao: String,
    #[serde(rename = "notes", alias = "notas")]
    pub notas: String,
    #[serde(rename = "pageUrl", alias = "urlPagina")]
    pub url_pagina: String,
    pub assets: Vec<AssetRelease>,
}

#[derive(Debug, Clone, serde::Serialize, PartialEq, Eq)]
pub struct EstadoVerificacaoAtualizacao {
    #[serde(rename = "currentVersion")]
    pub versao_atual: String,
    #[serde(rename = "available")]
    pub disponivel: bool,
    #[serde(rename = "noRelease")]
    pub sem_release: bool,
    #[serde(rename = "newVersion")]
    pub versao_nova: Option<String>,
    #[serde(rename = "notes")]
    pub notas: String,
    #[serde(rename = "pageUrl")]
    pub url_pagina: Option<String>,
    #[serde(rename = "assetName")]
    pub nome_asset: Option<String>,
    #[serde(rename = "assetUrl")]
    pub url_asset: Option<String>,
    #[serde(rename = "expectedSha256")]
    pub sha256_esperado: Option<String>,
    #[serde(rename = "checkedAt")]
    pub verificada_em: String,
}

#[derive(Debug, Clone, serde::Serialize, PartialEq, Eq)]
pub struct ResultadoAplicacaoAtualizacao {
    #[serde(rename = "applied")]
    pub aplicada: bool,
    #[serde(rename = "filePath")]
    pub caminho_arquivo: String,
    #[serde(rename = "computedSha256")]
    pub sha256_calculado: String,
    #[serde(rename = "message")]
    pub mensagem: String,
}

fn parse_semver_simples(v: &str) -> Option<(u64, u64, u64)> {
    let limpo = v.trim().trim_start_matches('v').split('-').next()?;
    let mut partes = limpo.split('.');
    let maior = partes.next()?.parse::<u64>().ok()?;
    let menor = partes.next()?.parse::<u64>().ok()?;
    let correcao = partes.next()?.parse::<u64>().ok()?;
    if partes.next().is_some() {
        return None;
    }
    Some((maior, menor, correcao))
}

/// Compara duas versões SemVer e informa se `versao_candidata` é estritamente mais nova.
pub fn eh_versao_mais_nova(versao_atual: &str, versao_candidata: &str) -> bool {
    match (
        parse_semver_simples(versao_atual),
        parse_semver_simples(versao_candidata),
    ) {
        (Some(a), Some(c)) => c > a,
        _ => false,
    }
}

/// Interpreta o JSON oficial de uma GitHub Release, recusando rascunhos, pré-lançamentos e URLs não HTTPS.
pub fn interpretar_release_github(json_texto: &str) -> Result<ReleasePublicada, String> {
    let val: serde_json::Value =
        serde_json::from_str(json_texto).map_err(|e| format!("JSON inválido da release: {e}"))?;

    if val.get("draft").and_then(|v| v.as_bool()).unwrap_or(false)
        || val
            .get("prerelease")
            .and_then(|v| v.as_bool())
            .unwrap_or(false)
    {
        return Err("Rascunhos e pré-lançamentos não são considerados atualizações.".into());
    }

    let tag = val
        .get("tag_name")
        .and_then(|v| v.as_str())
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| "Release sem tag_name.".to_string())?;
    let versao = tag.trim_start_matches('v').to_string();
    if parse_semver_simples(&versao).is_none() {
        return Err("Release com formato de versão inválido.".into());
    }

    let notas = val
        .get("body")
        .and_then(|v| v.as_str())
        .unwrap_or("")
        .trim()
        .to_string();

    let url_pagina = val
        .get("html_url")
        .and_then(|v| v.as_str())
        .filter(|u| u.starts_with("https://"))
        .unwrap_or("")
        .to_string();

    let mut assets = Vec::new();
    if let Some(arr) = val.get("assets").and_then(|v| v.as_array()) {
        for item in arr {
            let nome = item
                .get("name")
                .and_then(|v| v.as_str())
                .map(str::trim)
                .unwrap_or("");
            let url = item
                .get("browser_download_url")
                .and_then(|v| v.as_str())
                .map(str::trim)
                .unwrap_or("");
            if !nome.is_empty() && url.starts_with("https://") {
                assets.push(AssetRelease {
                    nome: nome.to_string(),
                    url_download: url.to_string(),
                });
            }
        }
    }

    Ok(ReleasePublicada {
        versao,
        notas,
        url_pagina,
        assets,
    })
}

/// Extrai o hash SHA-256 (64 hex) referente ao arquivo informado em `checksums.sha256`.
pub fn extrair_sha256_de_checksums(texto: &str, nome_arquivo: &str) -> Option<String> {
    let alvo = nome_arquivo.trim().to_ascii_lowercase();
    if alvo.is_empty() {
        return None;
    }
    for linha in texto.lines() {
        let limpa = linha.trim();
        if limpa.is_empty() || limpa.starts_with('#') {
            continue;
        }
        let mut partes = limpa.split_whitespace();
        let hash = partes.next()?;
        let resto = partes.next()?;
        let nome = resto
            .trim_start_matches('*')
            .trim_start_matches("./")
            .trim_start_matches(".\\")
            .rsplit(['/', '\\'])
            .next()
            .unwrap_or("")
            .to_ascii_lowercase();
        if nome == alvo && hash.len() == 64 && hash.bytes().all(|b| b.is_ascii_hexdigit()) {
            return Some(hash.to_ascii_lowercase());
        }
    }
    None
}

/// Seleciona o pacote compatível com o sistema operacional e modo (portátil vs instalado).
pub fn selecionar_asset_para_so<'a>(
    assets: &'a [AssetRelease],
    os: &str,
    modo_portatil: bool,
) -> Option<&'a AssetRelease> {
    match os {
        "windows" => {
            if modo_portatil {
                assets.iter().find(|a| {
                    let n = a.nome.to_ascii_lowercase();
                    (n.contains("portable") || n.contains("portatil"))
                        && (n.ends_with(".zip") || n.ends_with(".exe"))
                })
            } else {
                assets.iter().find(|a| {
                    let n = a.nome.to_ascii_lowercase();
                    (n.contains("setup") || n.contains("instalador")) && n.ends_with(".exe")
                })
            }
        }
        "linux" => assets.iter().find(|a| {
            let n = a.nome.to_ascii_lowercase();
            n.ends_with(".appimage") || (n.contains("linux") && n.ends_with(".tar.gz"))
        }),
        _ => None,
    }
}

pub fn selecionar_asset_desktop(
    assets: &[AssetRelease],
    modo_portatil: bool,
) -> Option<&AssetRelease> {
    selecionar_asset_para_so(assets, std::env::consts::OS, modo_portatil)
}

/// Consulta a última release publicada no GitHub, validando versão e SHA-256.
pub async fn verificar_atualizacao_remota(
    versao_atual: &str,
    modo_portatil: bool,
) -> Result<EstadoVerificacaoAtualizacao, String> {
    let client = reqwest::Client::builder()
        .timeout(Duration::from_secs(20))
        .user_agent(format!("ObraNoBolso/{versao_atual}"))
        .build()
        .map_err(|e| format!("Falha ao preparar cliente HTTPS: {e}"))?;

    let verificada_em = chrono::Utc::now().to_rfc3339();
    let resp = client
        .get(API_RELEASES_GITHUB)
        .header("Accept", "application/vnd.github+json")
        .send()
        .await
        .map_err(|e| format!("Não foi possível verificar atualizações: {e}"))?;

    if resp.status() == reqwest::StatusCode::NOT_FOUND {
        return Ok(EstadoVerificacaoAtualizacao {
            versao_atual: versao_atual.to_string(),
            disponivel: false,
            sem_release: true,
            versao_nova: None,
            notas: String::new(),
            url_pagina: Some(format!(
                "https://github.com/{REPOSITORIO_RELEASES}/releases"
            )),
            nome_asset: None,
            url_asset: None,
            sha256_esperado: None,
            verificada_em,
        });
    }

    if !resp.status().is_success() {
        return Err(format!(
            "Servidor de releases respondeu HTTP {}.",
            resp.status().as_u16()
        ));
    }

    let body = resp
        .text()
        .await
        .map_err(|e| format!("Falha ao ler resposta da release: {e}"))?;
    let release = interpretar_release_github(&body)?;
    let mais_nova = eh_versao_mais_nova(versao_atual, &release.versao);

    let asset = selecionar_asset_desktop(&release.assets, modo_portatil).cloned();
    let mut sha256_esperado = None;
    if mais_nova {
        if let Some(ref alvo) = asset {
            if let Some(chk) = release
                .assets
                .iter()
                .find(|a| a.nome.eq_ignore_ascii_case("checksums.sha256"))
            {
                if chk.url_download.starts_with("https://") {
                    if let Ok(r_chk) = client.get(&chk.url_download).send().await {
                        if r_chk.status().is_success() {
                            if let Ok(txt_chk) = r_chk.text().await {
                                sha256_esperado = extrair_sha256_de_checksums(&txt_chk, &alvo.nome);
                            }
                        }
                    }
                }
            }
        }
    }

    Ok(EstadoVerificacaoAtualizacao {
        versao_atual: versao_atual.to_string(),
        disponivel: mais_nova && asset.is_some(),
        sem_release: false,
        versao_nova: Some(release.versao),
        notas: release.notas,
        url_pagina: if release.url_pagina.is_empty() {
            None
        } else {
            Some(release.url_pagina)
        },
        nome_asset: asset.as_ref().map(|a| a.nome.clone()),
        url_asset: asset.map(|a| a.url_download),
        sha256_esperado,
        verificada_em,
    })
}

fn sanitizar_nome_arquivo_atualizacao(nome: &str) -> Result<String, String> {
    let limpo = nome.trim();
    if limpo.is_empty()
        || limpo.contains("..")
        || limpo.contains('/')
        || limpo.contains('\\')
    {
        return Err("Nome de arquivo de atualização inválido.".into());
    }
    Ok(limpo.to_string())
}

/// Tamanho máximo aceito para um pacote de atualização (evita encher o disco ou a memória).
const LIMITE_BYTES_ATUALIZACAO: u64 = 400 * 1024 * 1024;

/// Só aceita downloads dos arquivos de release deste repositório no GitHub, por HTTPS.
/// A interface passa a URL ao backend; sem esta checagem, ela poderia mandar baixar e abrir
/// qualquer arquivo de qualquer servidor.
pub fn url_de_release_oficial(url: &str) -> bool {
    let Ok(u) = reqwest::Url::parse(url) else {
        return false;
    };
    u.scheme() == "https"
        && u.host_str() == Some("github.com")
        && u.port().is_none()
        && u.username().is_empty()
        && u.path().starts_with(&format!("/{REPOSITORIO_RELEASES}/releases/download/"))
}

/// Redirecionamentos do download: só continuam em HTTPS e nos hosts do próprio GitHub.
fn politica_redirecionamento() -> reqwest::redirect::Policy {
    reqwest::redirect::Policy::custom(|tentativa| {
        let ok = tentativa.previous().len() < 5
            && tentativa.url().scheme() == "https"
            && tentativa.url().host_str().is_some_and(|h| {
                h == "github.com" || h.ends_with(".githubusercontent.com")
            });
        if ok {
            tentativa.follow()
        } else {
            tentativa.error("redirecionamento para fora do GitHub recusado")
        }
    })
}

/// Baixa o pacote via HTTPS, valida anti-downgrade + SHA-256 e salva/inicia aplicação segura.
pub async fn baixar_e_aplicar_atualizacao(
    versao_atual: &str,
    versao_candidata: &str,
    url_asset: &str,
    nome_asset: &str,
    sha256_esperado: &str,
    modo_portatil: bool,
    pasta_base: &Path,
) -> Result<ResultadoAplicacaoAtualizacao, String> {
    if !url_asset.starts_with("https://") {
        return Err("Atualização recusada: apenas downloads HTTPS são aceitos.".into());
    }
    if !url_de_release_oficial(url_asset) {
        return Err("Atualização recusada: o arquivo não é uma release oficial do projeto.".into());
    }
    let nome_seguro = sanitizar_nome_arquivo_atualizacao(nome_asset)?;

    let client = reqwest::Client::builder()
        .timeout(Duration::from_secs(180))
        .redirect(politica_redirecionamento())
        .user_agent(format!("ObraNoBolso/{versao_atual}"))
        .build()
        .map_err(|e| format!("Falha ao preparar download HTTPS: {e}"))?;

    let resp = client
        .get(url_asset)
        .send()
        .await
        .map_err(|e| format!("Falha ao baixar atualização: {e}"))?;
    if !resp.status().is_success() {
        return Err(format!(
            "Falha ao baixar atualização (HTTP {}).",
            resp.status().as_u16()
        ));
    }

    if resp.content_length().is_some_and(|n| n > LIMITE_BYTES_ATUALIZACAO) {
        return Err("Atualização recusada: o arquivo é maior que o limite permitido.".into());
    }
    let bytes = resp
        .bytes()
        .await
        .map_err(|e| format!("Falha ao receber dados da atualização: {e}"))?;
    if bytes.len() as u64 > LIMITE_BYTES_ATUALIZACAO {
        return Err("Atualização recusada: o arquivo é maior que o limite permitido.".into());
    }

    let validacao =
        validar_atualizacao_segura(versao_atual, versao_candidata, sha256_esperado, &bytes);
    if !validacao.pode_atualizar {
        return Err(validacao.motivo);
    }

    let dir_updates: PathBuf = pasta_base.join("updates");
    std::fs::create_dir_all(&dir_updates)
        .map_err(|e| format!("Falha ao preparar pasta de atualização: {e}"))?;
    let destino = dir_updates.join(&nome_seguro);
    std::fs::write(&destino, &bytes)
        .map_err(|e| format!("Falha ao gravar atualização verificada: {e}"))?;

    let eh_instalador_windows = cfg!(target_os = "windows")
        && !modo_portatil
        && nome_seguro.to_ascii_lowercase().ends_with(".exe");

    let mensagem = if eh_instalador_windows {
        std::process::Command::new(&destino)
            .spawn()
            .map_err(|e| format!("Falha ao iniciar o instalador da nova versão: {e}"))?;
        "Instalador verificado iniciado.".to_string()
    } else {
        let _ = open::that_detached(&dir_updates);
        "Pacote verificado (SHA-256) e guardado na pasta updates para substituição segura."
            .to_string()
    };

    Ok(ResultadoAplicacaoAtualizacao {
        aplicada: true,
        caminho_arquivo: destino.display().to_string(),
        sha256_calculado: validacao.sha256_calculado,
        mensagem,
    })
}

/// Valida que a versão candidata é estritamente maior que a atual (anti-downgrade)
/// e que os bytes fornecidos batem exatamente com `sha256_esperado`.
pub fn validar_atualizacao_segura(
    versao_atual: &str,
    versao_candidata: &str,
    sha256_esperado: &str,
    bytes_pacote: &[u8],
) -> ResultadoValidacaoAtualizacao {
    let sha256_calculado: String = Sha256::digest(bytes_pacote)
        .iter()
        .map(|b| format!("{b:02x}"))
        .collect();

    let Some(atual) = parse_semver_simples(versao_atual) else {
        return ResultadoValidacaoAtualizacao {
            pode_atualizar: false,
            versao_atual: versao_atual.to_string(),
            versao_candidata: versao_candidata.to_string(),
            sha256_calculado,
            motivo: "Versão atual com formato inválido.".into(),
        };
    };

    let Some(cand) = parse_semver_simples(versao_candidata) else {
        return ResultadoValidacaoAtualizacao {
            pode_atualizar: false,
            versao_atual: versao_atual.to_string(),
            versao_candidata: versao_candidata.to_string(),
            sha256_calculado,
            motivo: "Versão candidata com formato inválido.".into(),
        };
    };

    if cand <= atual {
        return ResultadoValidacaoAtualizacao {
            pode_atualizar: false,
            versao_atual: versao_atual.to_string(),
            versao_candidata: versao_candidata.to_string(),
            sha256_calculado,
            motivo: "Downgrade bloqueado: a versão candidata não é mais nova que a instalada.".into(),
        };
    }

    let esperado = sha256_esperado.trim().to_ascii_lowercase();
    if esperado.len() != 64 || !esperado.eq_ignore_ascii_case(&sha256_calculado) {
        return ResultadoValidacaoAtualizacao {
            pode_atualizar: false,
            versao_atual: versao_atual.to_string(),
            versao_candidata: versao_candidata.to_string(),
            sha256_calculado,
            motivo: "Checksum SHA-256 divergente ou inválido.".into(),
        };
    }

    ResultadoValidacaoAtualizacao {
        pode_atualizar: true,
        versao_atual: versao_atual.to_string(),
        versao_candidata: versao_candidata.to_string(),
        sha256_calculado,
        motivo: "Atualização válida (versão superior e checksum SHA-256 conferido).".into(),
    }
}

#[cfg(test)]
mod testes {
    use super::*;

    #[test]
    fn bloqueia_downgrade_e_checksum_divergente() {
        let dados = b"pacote-release";
        let hash: String = Sha256::digest(dados)
            .iter()
            .map(|b| format!("{b:02x}"))
            .collect();

        let ok = validar_atualizacao_segura("0.10.0", "0.11.0", &hash, dados);
        assert!(ok.pode_atualizar);

        let downgrade = validar_atualizacao_segura("0.10.0", "0.10.0", &hash, dados);
        assert!(!downgrade.pode_atualizar);

        let hash_errado = validar_atualizacao_segura("0.10.0", "0.11.0", &"0".repeat(64), dados);
        assert!(!hash_errado.pode_atualizar);
    }

    #[test]
    fn interpreta_release_e_rejeita_draft_ou_prerelease() {
        let draft = r#"{"tag_name":"v0.11.0","draft":true,"prerelease":false,"assets":[]}"#;
        assert!(interpretar_release_github(draft).is_err());

        let pre = r#"{"tag_name":"v0.11.0","draft":false,"prerelease":true,"assets":[]}"#;
        assert!(interpretar_release_github(pre).is_err());

        let ok_json = r#"{
            "tag_name": "v0.11.0",
            "draft": false,
            "prerelease": false,
            "body": "Melhorias em rede móvel",
            "html_url": "https://github.com/giosepeluiz/project-obra-no-bolso/releases/tag/v0.11.0",
            "assets": [
                {"name": "ObraNoBolso-0.11.0-Windows-Portable.zip", "browser_download_url": "https://github.com/a/b.zip"},
                {"name": "ObraNoBolso-0.11.0-Windows-Setup.exe", "browser_download_url": "https://github.com/a/setup.exe"},
                {"name": "inseguro.exe", "browser_download_url": "http://inseguro.local/a.exe"}
            ]
        }"#;
        let rel = interpretar_release_github(ok_json).unwrap();
        assert_eq!(rel.versao, "0.11.0");
        assert_eq!(rel.assets.len(), 2);
        assert_eq!(
            selecionar_asset_para_so(&rel.assets, "windows", true).map(|a| a.nome.as_str()),
            Some("ObraNoBolso-0.11.0-Windows-Portable.zip")
        );
        assert_eq!(
            selecionar_asset_para_so(&rel.assets, "windows", false).map(|a| a.nome.as_str()),
            Some("ObraNoBolso-0.11.0-Windows-Setup.exe")
        );
    }

    #[test]
    fn so_aceita_download_de_release_do_repositorio() {
        let base = "https://github.com/giosepeluiz/project-obra-no-bolso/releases/download/v1.0.0/a.zip";
        assert!(url_de_release_oficial(base));
        for ruim in [
            "http://github.com/giosepeluiz/project-obra-no-bolso/releases/download/v1/a.zip",
            "https://github.com.evil.com/giosepeluiz/project-obra-no-bolso/releases/download/v1/a.zip",
            "https://evil.com/giosepeluiz/project-obra-no-bolso/releases/download/v1/a.zip",
            "https://github.com/outro/repo/releases/download/v1/a.zip",
            "https://github.com@evil.com/giosepeluiz/project-obra-no-bolso/releases/download/v1/a.zip",
            "https://github.com:444/giosepeluiz/project-obra-no-bolso/releases/download/v1/a.zip",
            "file:///C:/x.exe",
            "",
        ] {
            assert!(!url_de_release_oficial(ruim), "{ruim}");
        }
    }

    #[test]
    fn extrai_sha256_do_arquivo_de_checksums() {
        let h = "a".repeat(64);
        let txt = format!("{h}  ./ObraNoBolso-0.11.0-Windows-Portable.zip\n");
        assert_eq!(
            extrair_sha256_de_checksums(&txt, "ObraNoBolso-0.11.0-Windows-Portable.zip"),
            Some(h)
        );
        assert_eq!(extrair_sha256_de_checksums(&txt, "outro.zip"), None);
    }
}
