use std::fs;
use std::path::Path;

/// Corta o comentário (`#`) que estiver fora de aspas: valores podem conter `#`.
fn sem_comentario(linha: &str) -> String {
    let mut aspas: Option<char> = None;
    let mut saida = String::new();
    for c in linha.chars() {
        match (aspas, c) {
            (None, '#') => break,
            (None, '"' | '\'') => aspas = Some(c),
            (Some(a), _) if c == a => aspas = None,
            _ => {}
        }
        saida.push(c);
    }
    saida
}

fn extrair_valor_toml(conteudo: &str, secao_alvo: &str, chave_alvo: &str) -> Option<String> {
    let mut secao_atual = String::new();
    for linha_bruta in conteudo.lines() {
        let linha = sem_comentario(linha_bruta);
        let linha = linha.trim();
        if linha.is_empty() {
            continue;
        }
        if linha.starts_with('[') && linha.ends_with(']') {
            secao_atual = linha[1..linha.len() - 1].to_string();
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

fn main() {
    let config_local = Path::new("../../config/google.local.toml");
    println!("cargo:rerun-if-changed={}", config_local.display());

    if let Ok(conteudo) = fs::read_to_string(config_local) {
        let campos = [
            ("OBRA_GOOGLE_DESKTOP_CLIENT_ID", "desktop", "client_id"),
            ("OBRA_GOOGLE_DESKTOP_CLIENT_SECRET", "desktop", "client_secret"),
            ("OBRA_GOOGLE_PICKER_API_KEY", "picker", "api_key"),
            ("OBRA_GOOGLE_APP_ID", "projeto", "numero_do_projeto"),
            ("OBRA_ENCASTRES_URL", "encastres", "url"),
            ("OBRA_ENCASTRES_KEY", "encastres", "api_key"),
        ];
        for (env_nome, secao, chave) in campos {
            if let Some(val) = extrair_valor_toml(&conteudo, secao, chave) {
                println!("cargo:rustc-env={env_nome}={val}");
            }
        }
    }

    tauri_build::build();
}
