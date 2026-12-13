//! Geração, extração e validação de coordenadas (`especificacao/01-PROJETO.md` §5.4,
//! `08-TESTES.md` T-033, e regras do site `coordenadas.arqueirover.de`).

use std::net::{IpAddr, ToSocketAddrs};
use std::time::Duration;

use regex::Regex;
use reqwest::redirect::Policy;
use reqwest::Client;
use thiserror::Error;
use url::Url;

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct ParCoordenadas {
    pub lat: f64,
    pub lng: f64,
}

#[derive(Debug, Clone, PartialEq)]
pub enum ResultadoExtracao {
    Coordenadas {
        par: ParCoordenadas,
        fonte: String,
    },
    LinkCurtoPendente {
        url_curta: String,
    },
}

#[derive(Debug, Clone, PartialEq)]
pub struct ValidacaoCoordenadas {
    pub valida: bool,
    pub aviso: Option<String>,
}

#[derive(Debug, Error, PartialEq, Eq)]
pub enum ErroCoordenadas {
    #[error("Não foi possível extrair coordenadas válidas do texto ou link informado.")]
    NaoReconhecido,
    #[error("Coordenadas fora da faixa permitida (-90..90, -180..180).")]
    ForaDaFaixa,
    #[error("URL bloqueada por política de segurança (somente HTTPS público é permitido).")]
    UrlInsegura,
    #[error("Falha ao resolver link curto: {0}")]
    Rede(String),
}

/// Gera sempre o link canônico de `coordenadas.arqueirover.de`:
/// `https://coordenadas.arqueirover.de/?c=LAT,LNG` com 6 casas decimais, ponto e vírgula sem espaço.
pub fn gerar_link_canonico(lat: f64, lng: f64) -> String {
    format!("https://coordenadas.arqueirover.de/?c={lat:.6},{lng:.6}")
}

/// Extrai latitude e longitude de qualquer um dos formatos suportados (`T-033`).
pub fn extrair_coordenadas(entrada: &str) -> Result<ResultadoExtracao, ErroCoordenadas> {
    let limpo = entrada.trim();
    if limpo.is_empty() {
        return Err(ErroCoordenadas::NaoReconhecido);
    }

    // Caso 4: URL colada logo após `https://coordenadas.arqueirover.de/`
    if let Some(aninhada) = extrair_url_aninhada_arqueirover(limpo) {
        return extrair_coordenadas(aninhada);
    }

    // Link curto do Google Maps (`maps.app.goo.gl` ou `goo.gl/maps`)
    if let Ok(u) = Url::parse(limpo) {
        let host = u.host_str().unwrap_or("").to_ascii_lowercase();
        if (u.scheme() == "https" || u.scheme() == "http")
            && (host == "maps.app.goo.gl" || host == "goo.gl")
        {
            let https_url = if u.scheme() == "http" {
                limpo.replacen("http://", "https://", 1)
            } else {
                limpo.to_string()
            };
            return Ok(ResultadoExtracao::LinkCurtoPendente {
                url_curta: https_url,
            });
        }
    }

    // Tenta parse de URL formal (parâmetros `?c=`, `?q=`, `?ll=`, ou caminho `/lat,lng`, `/c/lat,lng`, `/coord/lat,lng`, `@lat,lng`)
    if let Ok(u) = Url::parse(limpo) {
        // 1 & 5: query params `c`, `q`, `ll`
        for (chave, valor) in u.query_pairs() {
            if matches!(chave.as_ref(), "c" | "q" | "ll" | "query" | "center") {
                if let Some(par) = extrair_par_texto(&valor) {
                    return Ok(ResultadoExtracao::Coordenadas {
                        par,
                        fonte: format!("param_{chave}"),
                    });
                }
            }
        }
        // 2 & 3 & `@lat,lng` no path
        let path_decodificado = decodificar_porcentagem(u.path());
        if let Some(par) = extrair_par_texto(&path_decodificado) {
            return Ok(ResultadoExtracao::Coordenadas {
                par,
                fonte: "caminho".into(),
            });
        }
    }

    // Par simples no texto ("38.693292,9.2983144" ou similar)
    let decodificado = decodificar_porcentagem(limpo);
    if let Some(par) = extrair_par_texto(&decodificado) {
        return Ok(ResultadoExtracao::Coordenadas {
            par,
            fonte: "texto".into(),
        });
    }

    Err(ErroCoordenadas::NaoReconhecido)
}

fn extrair_url_aninhada_arqueirover(entrada: &str) -> Option<&str> {
    let lower = entrada.to_ascii_lowercase();
    for prefixo in [
        "https://coordenadas.arqueirover.de/",
        "http://coordenadas.arqueirover.de/",
        "https://www.coordenadas.arqueirover.de/",
        "http://www.coordenadas.arqueirover.de/",
    ] {
        if lower.starts_with(prefixo) {
            let resto = &entrada[prefixo.len()..];
            let resto_lower = resto.to_ascii_lowercase();
            if resto_lower.starts_with("https://") || resto_lower.starts_with("http://") {
                return Some(resto);
            }
        }
    }
    None
}

fn decodificar_porcentagem(s: &str) -> String {
    s.replace("%2C", ",")
        .replace("%2c", ",")
        .replace("%20", " ")
}

fn extrair_par_texto(texto: &str) -> Option<ParCoordenadas> {
    let dec = decodificar_porcentagem(texto);
    let re = Regex::new(r"(-?\d{1,2}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)").unwrap();
    let cap = re.captures(&dec)?;
    let lat = cap[1].parse::<f64>().ok()?;
    let lng = cap[2].parse::<f64>().ok()?;
    if (-90.0..=90.0).contains(&lat) && (-180.0..=180.0).contains(&lng) {
        Some(ParCoordenadas { lat, lng })
    } else {
        None
    }
}

/// Segue redirecionamentos de link curto (ex.: `maps.app.goo.gl`) com segurança:
/// - apenas `https://`;
/// - no máximo `max_saltos` (padrão 5);
/// - sem cookie store;
/// - bloqueia SSRF para IPs privados, loopback ou metadados.
pub async fn resolver_link_curto_https(
    url_curta: &str,
    max_saltos: usize,
) -> Result<ResultadoExtracao, ErroCoordenadas> {
    let saltos = max_saltos.min(5);
    let cliente = Client::builder()
        .timeout(Duration::from_secs(10))
        .redirect(Policy::none())
        .build()
        .map_err(|e| ErroCoordenadas::Rede(e.to_string()))?;

    let mut atual = url_curta.to_string();
    for _ in 0..=saltos {
        validar_url_publica_https(&atual)?;

        if let Ok(extraido @ ResultadoExtracao::Coordenadas { .. }) = extrair_coordenadas(&atual) {
            // Se não for o próprio link curto inicial sem coordenadas, retorna
            if !atual.contains("maps.app.goo.gl") && !atual.contains("goo.gl/maps") {
                return Ok(extraido);
            }
        }

        let resp = cliente
            .get(&atual)
            .send()
            .await
            .map_err(|e| ErroCoordenadas::Rede(e.to_string()))?;

        if resp.status().is_redirection() {
            if let Some(loc) = resp.headers().get("location").and_then(|v| v.to_str().ok()) {
                let destino = Url::parse(&atual)
                    .and_then(|base| base.join(loc))
                    .map_err(|_| ErroCoordenadas::UrlInsegura)?
                    .to_string();
                validar_url_publica_https(&destino)?;
                if let Ok(res @ ResultadoExtracao::Coordenadas { .. }) = extrair_coordenadas(&destino)
                {
                    return Ok(res);
                }
                atual = destino;
                continue;
            }
        }

        let url_final = resp.url().to_string();
        if let Ok(res @ ResultadoExtracao::Coordenadas { .. }) = extrair_coordenadas(&url_final) {
            return Ok(res);
        }
        break;
    }

    Err(ErroCoordenadas::NaoReconhecido)
}

fn validar_url_publica_https(raw: &str) -> Result<(), ErroCoordenadas> {
    let u = Url::parse(raw).map_err(|_| ErroCoordenadas::UrlInsegura)?;
    if u.scheme() != "https" {
        return Err(ErroCoordenadas::UrlInsegura);
    }
    let host = u.host_str().ok_or(ErroCoordenadas::UrlInsegura)?;
    let lower = host.to_ascii_lowercase();
    if lower == "localhost" || lower.ends_with(".local") || lower == "metadata.google.internal" {
        return Err(ErroCoordenadas::UrlInsegura);
    }
    if let Ok(ip) = host.parse::<IpAddr>() {
        if ip_nao_publico(ip) {
            return Err(ErroCoordenadas::UrlInsegura);
        }
    } else if let Ok(addrs) = (host, 443).to_socket_addrs() {
        for addr in addrs {
            if ip_nao_publico(addr.ip()) {
                return Err(ErroCoordenadas::UrlInsegura);
            }
        }
    }
    Ok(())
}

fn ip_nao_publico(ip: IpAddr) -> bool {
    match ip {
        IpAddr::V4(v4) => {
            v4.is_loopback()
                || v4.is_private()
                || v4.is_link_local()
                || v4.is_unspecified()
                || v4.is_broadcast()
        }
        IpAddr::V6(v6) => {
            v6.is_loopback()
                || v6.is_unspecified()
                || v6.is_unicast_link_local()
                || v6.is_unique_local()
        }
    }
}

/// Valida faixa (-90..90, -180..180) e detecta coordenadas suspeitas (> 300 km da mediana das outras
/// obras do usuário OU ponto no mar / sinal invertido em Portugal como `38.693292, 9.2983144`).
pub fn validar_coordenadas(
    lat: f64,
    lng: f64,
    outras_obras: &[ParCoordenadas],
) -> ValidacaoCoordenadas {
    if !(-90.0..=90.0).contains(&lat) || !(-180.0..=180.0).contains(&lng) {
        return ValidacaoCoordenadas {
            valida: false,
            aviso: Some("Coordenadas fora da faixa válida (-90..90, -180..180).".into()),
        };
    }

    // Caso específico: sinal negativo esquecido na longitude em Portugal (ex.: 38.693292, 9.2983144 cai no mar a oeste da Itália)
    if (36.8..=42.2).contains(&lat) && (6.0..=10.5).contains(&lng) {
        return ValidacaoCoordenadas {
            valida: true,
            aviso: Some("Estas coordenadas parecem erradas (falta o sinal de menos?)".into()),
        };
    }

    // Heurística conservadora para mar aberto no Atlântico em volta da Península Ibérica
    if (36.5..=42.5).contains(&lat) && (-15.0..-9.55).contains(&lng) {
        return ValidacaoCoordenadas {
            valida: true,
            aviso: Some("Estas coordenadas parecem erradas (falta o sinal de menos?)".into()),
        };
    }

    if let Some(mediana) = mediana_coordenadas(outras_obras) {
        let dist_km = distancia_haversine_km(lat, lng, mediana.lat, mediana.lng);
        if dist_km > 300.0 {
            return ValidacaoCoordenadas {
                valida: true,
                aviso: Some("Estas coordenadas parecem erradas (falta o sinal de menos?)".into()),
            };
        }
    }

    ValidacaoCoordenadas {
        valida: true,
        aviso: None,
    }
}

fn mediana_coordenadas(lista: &[ParCoordenadas]) -> Option<ParCoordenadas> {
    if lista.is_empty() {
        return None;
    }
    let mut lats: Vec<f64> = lista.iter().map(|p| p.lat).collect();
    let mut lngs: Vec<f64> = lista.iter().map(|p| p.lng).collect();
    lats.sort_by(|a, b| a.total_cmp(b));
    lngs.sort_by(|a, b| a.total_cmp(b));
    let mid = lista.len() / 2;
    Some(ParCoordenadas {
        lat: lats[mid],
        lng: lngs[mid],
    })
}

pub fn distancia_haversine_km(lat1: f64, lon1: f64, lat2: f64, lon2: f64) -> f64 {
    let r = 6371.0_f64;
    let d_lat = (lat2 - lat1).to_radians();
    let d_lon = (lon2 - lon1).to_radians();
    let a = (d_lat / 2.0).sin().powi(2)
        + lat1.to_radians().cos() * lat2.to_radians().cos() * (d_lon / 2.0).sin().powi(2);
    let c = 2.0 * a.sqrt().atan2((1.0 - a).sqrt());
    r * c
}
