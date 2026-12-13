//! Controles de segurança do núcleo (`especificacao/07-SEGURANCA-PRIVACIDADE.md`, `08-TESTES.md` §8).

use regex::Regex;
use thiserror::Error;

use crate::modelo::{Obra, ESQUEMA_ATUAL};

pub const TAMANHO_MAX_LOGOTIPO_BYTES: usize = 5 * 1024 * 1024;
pub const TAMANHO_MAX_TEXTO_NOTA: usize = 10_000;

#[derive(Debug, Error, PartialEq, Eq)]
pub enum ErroSeguranca {
    #[error("Arquivo excede o tamanho máximo permitido de 5 MB.")]
    ArquivoMuitoGrande,
    #[error("Formato inválido. Envie apenas PNG, JPG ou SVG válido.")]
    FormatoNaoSuportado,
    #[error("O JSON possui versão de esquema mais nova ({0}). Atualize o aplicativo para editar.")]
    EsquemaMaisNovo(u32),
    #[error("JSON corrompido ou ilegível.")]
    JsonInvalido,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum TipoLogotipo {
    Png,
    Jpeg,
    Svg,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct LogotipoValidado {
    pub tipo: TipoLogotipo,
    pub bytes: Vec<u8>,
}

/// Valida o logotipo pelos bytes iniciais (*magic bytes*), nunca apenas pela extensão (`T-132`),
/// e higieniza arquivos SVG removendo scripts, `foreignObject`, `on*`, `javascript:` e referências externas (`T-131`).
pub fn validar_e_higienizar_logotipo(dados: &[u8]) -> Result<LogotipoValidado, ErroSeguranca> {
    if dados.is_empty() || dados.len() > TAMANHO_MAX_LOGOTIPO_BYTES {
        return Err(if dados.len() > TAMANHO_MAX_LOGOTIPO_BYTES {
            ErroSeguranca::ArquivoMuitoGrande
        } else {
            ErroSeguranca::FormatoNaoSuportado
        });
    }

    // PNG: 89 50 4E 47 0D 0A 1A 0A
    if dados.starts_with(&[0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]) {
        return Ok(LogotipoValidado {
            tipo: TipoLogotipo::Png,
            bytes: dados.to_vec(),
        });
    }

    // JPEG: FF D8 FF
    if dados.starts_with(&[0xFF, 0xD8, 0xFF]) {
        return Ok(LogotipoValidado {
            tipo: TipoLogotipo::Jpeg,
            bytes: dados.to_vec(),
        });
    }

    // SVG: XML textual contendo <svg ...>
    if let Ok(texto) = std::str::from_utf8(dados) {
        let trim = texto.trim_start_matches('\u{FEFF}').trim();
        let lower = trim.to_ascii_lowercase();
        if (lower.starts_with("<svg") || (lower.starts_with("<?xml") && lower.contains("<svg")))
            && !lower.contains("<!entity")
        {
            let limpo = higienizar_svg(trim);
            return Ok(LogotipoValidado {
                tipo: TipoLogotipo::Svg,
                bytes: limpo.into_bytes(),
            });
        }
    }

    Err(ErroSeguranca::FormatoNaoSuportado)
}

/// Remove elementos e atributos perigosos de um SVG (`T-131`).
pub fn higienizar_svg(svg: &str) -> String {
    let mut out = svg.to_string();
    for tag in ["script", "foreignObject", "iframe", "object", "embed"] {
        let re_bloco = Regex::new(&format!(r"(?is)<{tag}\b[^>]*>.*?</{tag}>")).unwrap();
        out = re_bloco.replace_all(&out, "").to_string();
        let re_self = Regex::new(&format!(r"(?is)<{tag}\b[^>]*/>")).unwrap();
        out = re_self.replace_all(&out, "").to_string();
    }
    let re_on_duplo = Regex::new(r#"(?is)\s+on[a-z]+\s*=\s*"[^"]*""#).unwrap();
    out = re_on_duplo.replace_all(&out, "").to_string();
    let re_on_simples = Regex::new(r#"(?is)\s+on[a-z]+\s*=\s*'[^']*'"#).unwrap();
    out = re_on_simples.replace_all(&out, "").to_string();
    let re_on_sem_aspas = Regex::new(r"(?is)\s+on[a-z]+\s*=\s*[^\s>]+").unwrap();
    out = re_on_sem_aspas.replace_all(&out, "").to_string();

    let re_href = Regex::new(r#"(?is)\s+(?:xlink:)?href\s*=\s*["'][^"']*["']"#).unwrap();
    out = re_href.replace_all(&out, "").to_string();

    let re_style_url = Regex::new(r"(?is)url\s*\([^)]*\)").unwrap();
    out = re_style_url.replace_all(&out, "none").to_string();

    let re_js = Regex::new(r"(?is)javascript\s*:").unwrap();
    out = re_js.replace_all(&out, "").to_string();
    out
}

#[derive(Debug, Clone, PartialEq)]
pub enum LeituraObraSegura {
    Editavel(Box<Obra>),
    SomenteLeituraEsquemaNovo { obra_bruta: serde_json::Value, esquema: u32 },
}

/// Lê e valida `obra.json` com tolerância segura contra JSON editado à mão (`T-030`, `T-133`).
pub fn ler_obra_json_seguro(raw: &str) -> Result<LeituraObraSegura, ErroSeguranca> {
    let val: serde_json::Value =
        serde_json::from_str(raw).map_err(|_| ErroSeguranca::JsonInvalido)?;
    let esquema = val
        .get("esquema")
        .and_then(|v| v.as_u64())
        .ok_or(ErroSeguranca::JsonInvalido)? as u32;

    if esquema > ESQUEMA_ATUAL {
        return Ok(LeituraObraSegura::SomenteLeituraEsquemaNovo {
            obra_bruta: val,
            esquema,
        });
    }

    let mut obra: Obra =
        serde_json::from_value(val).map_err(|_| ErroSeguranca::JsonInvalido)?;
    // Limita textos excessivos para evitar abuso de memória/UI
    for nota in &mut obra.notas {
        if nota.texto.chars().count() > TAMANHO_MAX_TEXTO_NOTA {
            nota.texto = nota.texto.chars().take(TAMANHO_MAX_TEXTO_NOTA).collect();
        }
    }
    if obra.dados.nome.valor.chars().count() > 120 {
        obra.dados.nome.valor = obra.dados.nome.valor.chars().take(120).collect();
    }
    Ok(LeituraObraSegura::Editavel(Box::new(obra)))
}

/// Mascara tokens, e-mails, telefones e quebras de linha em logs (`T-135`, `PADROES.md` §21.11).
pub fn redigir_log_sem_pii(msg: &str) -> String {
    let sem_quebras = msg.replace(['\r', '\n'], " ");
    let re_bearer = Regex::new(r"(?i)(Bearer\s+)[A-Za-z0-9._-]+").unwrap();
    let s1 = re_bearer.replace_all(&sem_quebras, "$1[REDACTED]");
    let re_email = Regex::new(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}").unwrap();
    let s2 = re_email.replace_all(&s1, "[EMAIL]");
    let re_tel = Regex::new(r"\b\d{3}[\s.-]?\d{3}[\s.-]?\d{3,4}\b").unwrap();
    re_tel.replace_all(&s2, "[TEL]").to_string()
}

/// Valida URLs externas antes de abrir no navegador do sistema (aceita apenas `https://`
/// ou `mailto:` simples, bloqueando `file://`, `javascript:`, `http://`, caracteres de controle).
pub fn validar_url_externa_segura(raw: &str) -> Result<String, ErroSeguranca> {
    let limpo = raw.trim();
    if limpo.is_empty() || limpo.chars().any(|c| c.is_control()) {
        return Err(ErroSeguranca::JsonInvalido);
    }
    let lower = limpo.to_ascii_lowercase();
    if lower.starts_with("https://") {
        let u = url::Url::parse(limpo).map_err(|_| ErroSeguranca::JsonInvalido)?;
        if u.scheme() == "https" && u.host_str().is_some() {
            return Ok(u.to_string());
        }
        return Err(ErroSeguranca::JsonInvalido);
    }
    if lower.starts_with("mailto:") {
        let u = url::Url::parse(limpo).map_err(|_| ErroSeguranca::JsonInvalido)?;
        if u.scheme() == "mailto" && u.path().contains('@') && !u.path().contains(' ') {
            return Ok(u.to_string());
        }
    }
    Err(ErroSeguranca::FormatoNaoSuportado)
}
