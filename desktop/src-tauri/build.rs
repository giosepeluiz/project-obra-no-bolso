use std::fs;
use std::path::Path;

fn extrair_valor_toml(conteudo: &str, secao_alvo: &str, chave_alvo: &str) -> Option<String> {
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

fn main() {
    let config_local = Path::new("../../config/google.local.toml");
    println!("cargo:rerun-if-changed={}", config_local.display());

    if let Ok(conteudo) = fs::read_to_string(config_local) {
        let campos = [
            ("OBRA_GOOGLE_DESKTOP_CLIENT_ID", "desktop", "client_id"),
            ("OBRA_GOOGLE_DESKTOP_CLIENT_SECRET", "desktop", "client_secret"),
            ("OBRA_GOOGLE_PICKER_API_KEY", "picker", "api_key"),
            ("OBRA_GOOGLE_APP_ID", "projeto", "numero_do_projeto"),
        ];
        for (env_nome, secao, chave) in campos {
            if let Some(val) = extrair_valor_toml(&conteudo, secao, chave) {
                println!("cargo:rustc-env={env_nome}={val}");
            }
        }
    }

    tauri_build::build();
}
