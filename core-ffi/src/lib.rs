//! Camada FFI (`UniFFI`) que expõe o núcleo `obra_core` ao Kotlin/Android.

use std::path::Path;

use obra_core::envio::md5_hex;
use obra_core::imagem::{
    gerar_miniatura_com_lado, jxl_para_jpeg_original, preparar_imagem_segura, sha256_hex,
    ResultadoPreparoImagem,
};
use obra_core::modelo::{agora_utc_iso, novo_id_v7, TipoObra};
use obra_core::regras::coordenadas::{
    extrair_coordenadas, gerar_link_canonico, validar_coordenadas, ParCoordenadas,
    ResultadoExtracao,
};
use obra_core::regras::obra::{
    categorias_iniciais, criar_obra, normalizar_medida_cm, validar_adicao_foto,
};
use obra_core::regras::pasta::normalizar_nome_pasta;
use obra_core::{APP_BETA, VERSAO_APP};

uniffi::setup_scaffolding!();

#[derive(Debug, Clone, uniffi::Record, PartialEq, Eq)]
pub struct InfoVersaoCore {
    pub versao: String,
    pub beta: bool,
}

#[derive(Debug, Clone, uniffi::Record, PartialEq, Eq)]
pub struct PastaNormalizadaFfi {
    pub nome: String,
    pub truncado: bool,
}

#[derive(Debug, Clone, uniffi::Record, PartialEq)]
pub struct ResultadoCoordenadaFfi {
    pub encontrada: bool,
    pub link_curto_pendente: Option<String>,
    pub lat: Option<f64>,
    pub lng: Option<f64>,
    pub link_canonico: Option<String>,
    pub aviso: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record, PartialEq, Eq)]
pub struct CategoriaFfi {
    pub id: String,
    pub rotulo: String,
    pub grupo: String,
    pub padrao_fabrica: bool,
}

#[derive(Debug, Clone, uniffi::Record, PartialEq)]
pub struct ResumoJxlFfi {
    pub formato: String,
    pub sha256: String,
    pub md5: String,
    pub bytes_jxl: u64,
    pub bytes_jpeg_original: u64,
    pub economia_pct: f64,
    pub motivo_fallback: Option<String>,
}

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum ErroFfi {
    #[error("Erro de arquivo: {msg}")]
    Arquivo { msg: String },
    #[error("Erro ao processar imagem: {msg}")]
    Imagem { msg: String },
}

#[uniffi::export]
pub fn obter_versao_core() -> InfoVersaoCore {
    InfoVersaoCore {
        versao: VERSAO_APP.to_string(),
        beta: APP_BETA,
    }
}

#[uniffi::export]
pub fn normalizar_nome_pasta_ffi(
    fo: Option<String>,
    cliente: Option<String>,
    dono_ou_nome: String,
) -> PastaNormalizadaFfi {
    let r = normalizar_nome_pasta(fo.as_deref(), cliente.as_deref(), &dono_ou_nome);
    PastaNormalizadaFfi {
        nome: r.nome,
        truncado: r.truncado,
    }
}

#[uniffi::export]
pub fn normalizar_medida_cm_ffi(entrada: String) -> String {
    normalizar_medida_cm(&entrada)
}

#[uniffi::export]
pub fn gerar_link_coordenadas_ffi(lat: f64, lng: f64) -> String {
    gerar_link_canonico(lat, lng)
}

#[uniffi::export]
pub fn interpretar_e_validar_coordenadas_ffi(entrada: String) -> ResultadoCoordenadaFfi {
    match extrair_coordenadas(&entrada) {
        Ok(ResultadoExtracao::Coordenadas { par, .. }) => {
            let val = validar_coordenadas(par.lat, par.lng, &[] as &[ParCoordenadas]);
            ResultadoCoordenadaFfi {
                encontrada: val.valida,
                link_curto_pendente: None,
                lat: Some(par.lat),
                lng: Some(par.lng),
                link_canonico: Some(gerar_link_canonico(par.lat, par.lng)),
                aviso: val.aviso,
            }
        }
        Ok(ResultadoExtracao::LinkCurtoPendente { url_curta }) => ResultadoCoordenadaFfi {
            encontrada: false,
            link_curto_pendente: Some(url_curta),
            lat: None,
            lng: None,
            link_canonico: None,
            aviso: None,
        },
        Err(e) => ResultadoCoordenadaFfi {
            encontrada: false,
            link_curto_pendente: None,
            lat: None,
            lng: None,
            link_canonico: None,
            aviso: Some(e.to_string()),
        },
    }
}

#[uniffi::export]
pub fn listar_categorias_iniciais_ffi() -> Vec<CategoriaFfi> {
    let agora = agora_utc_iso();
    categorias_iniciais("android", &agora)
        .into_iter()
        .map(|c| CategoriaFfi {
            id: c.id,
            rotulo: c.rotulo,
            grupo: c.grupo,
            padrao_fabrica: c.padrao_fabrica,
        })
        .collect()
}

#[uniffi::export]
pub fn criar_obra_local_json_ffi(nome: String, eh_predio: bool, aparelho_id: String) -> String {
    let agora = agora_utc_iso();
    let tipo = if eh_predio {
        TipoObra::Predio
    } else {
        TipoObra::Obra
    };
    let obra = criar_obra(&nome, tipo, "android", &aparelho_id, &agora);
    serde_json::to_string(&obra).unwrap_or_default()
}

#[uniffi::export]
pub fn gerar_uuid_v7_ffi() -> String {
    novo_id_v7()
}

#[uniffi::export]
pub fn pode_adicionar_foto_obra_ffi(atuais: u32) -> bool {
    validar_adicao_foto(atuais as usize, obra_core::modelo::ContextoFoto::Obra).is_ok()
}

/// Converte um JPEG em `origem_jpeg` para JPEG XL sem perda em `destino_jxl`
/// (com fallback seguro para JPEG original se a verificação byte a byte falhar).
#[uniffi::export]
pub fn converter_jpeg_para_jxl_arquivo_ffi(
    origem_jpeg: String,
    destino_jxl: String,
) -> Result<ResumoJxlFfi, ErroFfi> {
    let jpeg_bytes =
        std::fs::read(&origem_jpeg).map_err(|e| ErroFfi::Arquivo { msg: e.to_string() })?;
    let bytes_orig = jpeg_bytes.len() as u64;

    if let Some(pai) = Path::new(&destino_jxl).parent() {
        std::fs::create_dir_all(pai).map_err(|e| ErroFfi::Arquivo { msg: e.to_string() })?;
    }

    match preparar_imagem_segura(&jpeg_bytes) {
        ResultadoPreparoImagem::JpegXlVerificado {
            jxl_bytes,
            sha256_jxl,
            bytes_jxl,
            ..
        } => {
            let md5 = md5_hex(&jxl_bytes);
            std::fs::write(&destino_jxl, &jxl_bytes)
                .map_err(|e| ErroFfi::Arquivo { msg: e.to_string() })?;
            let econ = if bytes_orig > 0 {
                ((bytes_orig as f64 - bytes_jxl as f64) / bytes_orig as f64) * 100.0
            } else {
                0.0
            };
            Ok(ResumoJxlFfi {
                formato: "jxl".to_string(),
                sha256: sha256_jxl,
                md5,
                bytes_jxl: bytes_jxl as u64,
                bytes_jpeg_original: bytes_orig,
                economia_pct: econ,
                motivo_fallback: None,
            })
        }
        ResultadoPreparoImagem::FallbackJpegOriginal {
            jpeg_bytes: orig,
            sha256_jpeg,
            motivo_fallback,
            ..
        } => {
            let md5 = md5_hex(&orig);
            std::fs::write(&destino_jxl, &orig)
                .map_err(|e| ErroFfi::Arquivo { msg: e.to_string() })?;
            Ok(ResumoJxlFfi {
                formato: "jpg".to_string(),
                sha256: sha256_jpeg,
                md5,
                bytes_jxl: orig.len() as u64,
                bytes_jpeg_original: bytes_orig,
                economia_pct: 0.0,
                motivo_fallback: Some(motivo_fallback),
            })
        }
    }
}

/// Gera miniatura JPEG a partir de imagem em disco.
#[uniffi::export]
pub fn gerar_miniatura_jpeg_arquivo_ffi(
    origem_jpeg: String,
    destino_thumb: String,
    lado_max: u32,
) -> Result<u64, ErroFfi> {
    let bytes =
        std::fs::read(&origem_jpeg).map_err(|e| ErroFfi::Arquivo { msg: e.to_string() })?;
    let (thumb, _, _) =
        gerar_miniatura_com_lado(&bytes, lado_max).map_err(|e| ErroFfi::Imagem {
            msg: e.to_string(),
        })?;
    if let Some(pai) = Path::new(&destino_thumb).parent() {
        std::fs::create_dir_all(pai).map_err(|e| ErroFfi::Arquivo { msg: e.to_string() })?;
    }
    std::fs::write(&destino_thumb, &thumb).map_err(|e| ErroFfi::Arquivo { msg: e.to_string() })?;
    Ok(thumb.len() as u64)
}

/// Reconstrói o JPEG original bit a bit a partir de um `.jxl` (ou copia se já for JPEG).
#[uniffi::export]
pub fn reconstruir_jxl_para_jpeg_arquivo_ffi(
    origem_jxl: String,
    destino_jpeg: String,
) -> Result<u64, ErroFfi> {
    let dados = std::fs::read(&origem_jxl).map_err(|e| ErroFfi::Arquivo { msg: e.to_string() })?;
    let jpeg = if dados.len() >= 2 && dados[0..2] == [0xFF, 0xD8] {
        dados
    } else {
        jxl_para_jpeg_original(&dados).map_err(|e| ErroFfi::Imagem { msg: e.to_string() })?
    };
    if let Some(pai) = Path::new(&destino_jpeg).parent() {
        std::fs::create_dir_all(pai).map_err(|e| ErroFfi::Arquivo { msg: e.to_string() })?;
    }
    let _ = sha256_hex(&jpeg);
    std::fs::write(&destino_jpeg, &jpeg).map_err(|e| ErroFfi::Arquivo { msg: e.to_string() })?;
    Ok(jpeg.len() as u64)
}
