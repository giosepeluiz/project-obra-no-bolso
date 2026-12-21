//! Motor de imagens:
//! binding C FFI direto para `libjxl` v0.11.1 (BSD-3-Clause) com `JxlResizableParallelRunner`
//! multi-thread, transcodificação JPEG -> JPEG XL sem perda, reconstrução byte a byte e miniaturas 512 px.

use std::ffi::c_void;
use std::io::Cursor;
use std::ptr;
use std::time::Instant;

use image::imageops::FilterType;
use image::metadata::Orientation;
use image::{DynamicImage as ImagemDinamica, ImageDecoder};
use image::ImageReader;
use sha2::{Digest, Sha256};
use thiserror::Error;

const JXL_TRUE: i32 = 1;
const JXL_ENC_SUCCESS: i32 = 0;
const JXL_ENC_NEED_MORE_OUTPUT: i32 = 2;

const JXL_DEC_SUCCESS: i32 = 0;
const JXL_DEC_NEED_MORE_INPUT: i32 = 2;
const JXL_DEC_JPEG_NEED_MORE_OUTPUT: i32 = 6;
const JXL_DEC_FULL_IMAGE: i32 = 0x1000;
const JXL_DEC_JPEG_RECONSTRUCTION: i32 = 0x2000;

type JxlParallelRunner = unsafe extern "C" fn(
    runner_opaque: *mut c_void,
    jpegxl_opaque: *mut c_void,
    init: *mut c_void,
    func: *mut c_void,
    start_range: u32,
    end_range: u32,
) -> i32;

#[repr(C)]
struct JxlEncoder {
    _private: [u8; 0],
}
#[repr(C)]
struct JxlEncoderFrameSettings {
    _private: [u8; 0],
}
#[repr(C)]
struct JxlDecoder {
    _private: [u8; 0],
}

extern "C" {
    fn JxlResizableParallelRunnerCreate(memory_manager: *const c_void) -> *mut c_void;
    fn JxlResizableParallelRunnerSetThreads(runner_opaque: *mut c_void, num_threads: usize);
    fn JxlResizableParallelRunnerDestroy(runner_opaque: *mut c_void);
    fn JxlResizableParallelRunner(
        runner_opaque: *mut c_void,
        jpegxl_opaque: *mut c_void,
        init: *mut c_void,
        func: *mut c_void,
        start_range: u32,
        end_range: u32,
    ) -> i32;

    fn JxlEncoderCreate(memory_manager: *const c_void) -> *mut JxlEncoder;
    fn JxlEncoderDestroy(enc: *mut JxlEncoder);
    fn JxlEncoderSetParallelRunner(
        enc: *mut JxlEncoder,
        parallel_runner: JxlParallelRunner,
        parallel_runner_opaque: *mut c_void,
    ) -> i32;
    fn JxlEncoderUseContainer(enc: *mut JxlEncoder, use_container: i32) -> i32;
    fn JxlEncoderStoreJPEGMetadata(enc: *mut JxlEncoder, store_jpeg_metadata: i32) -> i32;
    fn JxlEncoderFrameSettingsCreate(
        enc: *mut JxlEncoder,
        source: *const JxlEncoderFrameSettings,
    ) -> *mut JxlEncoderFrameSettings;
    fn JxlEncoderAddJPEGFrame(
        frame_settings: *const JxlEncoderFrameSettings,
        buffer: *const u8,
        size: usize,
    ) -> i32;
    fn JxlEncoderCloseInput(enc: *mut JxlEncoder);
    fn JxlEncoderProcessOutput(
        enc: *mut JxlEncoder,
        next_out: *mut *mut u8,
        avail_out: *mut usize,
    ) -> i32;

    fn JxlDecoderCreate(memory_manager: *const c_void) -> *mut JxlDecoder;
    fn JxlDecoderDestroy(dec: *mut JxlDecoder);
    fn JxlDecoderSetParallelRunner(
        dec: *mut JxlDecoder,
        parallel_runner: JxlParallelRunner,
        parallel_runner_opaque: *mut c_void,
    ) -> i32;
    fn JxlDecoderSubscribeEvents(dec: *mut JxlDecoder, events_wanted: i32) -> i32;
    fn JxlDecoderSetInput(dec: *mut JxlDecoder, data: *const u8, size: usize) -> i32;
    fn JxlDecoderCloseInput(dec: *mut JxlDecoder);
    fn JxlDecoderProcessInput(dec: *mut JxlDecoder) -> i32;
    fn JxlDecoderSetJPEGBuffer(dec: *mut JxlDecoder, data: *mut u8, size: usize) -> i32;
    fn JxlDecoderReleaseJPEGBuffer(dec: *mut JxlDecoder) -> usize;
}

struct RunnerGuard(*mut c_void);
impl Drop for RunnerGuard {
    fn drop(&mut self) {
        if !self.0.is_null() {
            unsafe { JxlResizableParallelRunnerDestroy(self.0) };
        }
    }
}

struct EncoderGuard(*mut JxlEncoder);
impl Drop for EncoderGuard {
    fn drop(&mut self) {
        if !self.0.is_null() {
            unsafe { JxlEncoderDestroy(self.0) };
        }
    }
}

struct DecoderGuard(*mut JxlDecoder);
impl Drop for DecoderGuard {
    fn drop(&mut self) {
        if !self.0.is_null() {
            unsafe { JxlDecoderDestroy(self.0) };
        }
    }
}

#[derive(Debug, Error)]
pub enum ErroImagem {
    #[error("Falha ao codificar JPEG XL sem perda: {0}")]
    Codificacao(String),
    #[error("Falha ao reconstruir JPEG a partir do JXL: {0}")]
    Reconstrucao(String),
    #[error("Reconstrução divergente do JPEG original")]
    DivergenciaByteAByte,
    #[error("Falha ao gerar miniatura: {0}")]
    Miniatura(String),
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum ResultadoPreparoImagem {
    JpegXlVerificado {
        jxl_bytes: Vec<u8>,
        sha256_jxl: String,
        sha256_jpeg_original: String,
        bytes_original: usize,
        bytes_jxl: usize,
        tempo_ms: u128,
    },
    FallbackJpegOriginal {
        jpeg_bytes: Vec<u8>,
        sha256_jpeg: String,
        motivo_fallback: String,
        tempo_ms: u128,
    },
}

/// Converte um JPEG para JPEG XL sem perda (multi-thread) e valida byte a byte com o original.
pub fn preparar_imagem_segura(jpeg_original: &[u8]) -> ResultadoPreparoImagem {
    let inicio = Instant::now();
    let sha_orig = sha256_hex(jpeg_original);

    if jpeg_original.len() < 4 || jpeg_original[0..2] != [0xFF, 0xD8] {
        return ResultadoPreparoImagem::FallbackJpegOriginal {
            jpeg_bytes: jpeg_original.to_vec(),
            sha256_jpeg: sha_orig,
            motivo_fallback: "Assinatura JPEG (FFD8) ausente ou arquivo vazio".into(),
            tempo_ms: inicio.elapsed().as_millis(),
        };
    }

    match transcodificar_e_verificar(jpeg_original) {
        Ok(jxl_bytes) => ResultadoPreparoImagem::JpegXlVerificado {
            bytes_original: jpeg_original.len(),
            bytes_jxl: jxl_bytes.len(),
            sha256_jxl: sha256_hex(&jxl_bytes),
            sha256_jpeg_original: sha_orig,
            jxl_bytes,
            tempo_ms: inicio.elapsed().as_millis(),
        },
        Err(erro) => ResultadoPreparoImagem::FallbackJpegOriginal {
            jpeg_bytes: jpeg_original.to_vec(),
            sha256_jpeg: sha_orig,
            motivo_fallback: erro.to_string(),
            tempo_ms: inicio.elapsed().as_millis(),
        },
    }
}

pub fn transcodificar_e_verificar(jpeg_original: &[u8]) -> Result<Vec<u8>, ErroImagem> {
    let jxl_bytes = jpeg_para_jxl_sem_perda(jpeg_original)?;
    let reconstruido = jxl_para_jpeg_original(&jxl_bytes)?;
    if reconstruido != jpeg_original {
        return Err(ErroImagem::DivergenciaByteAByte);
    }
    Ok(jxl_bytes)
}

fn criar_parallel_runner() -> Option<RunnerGuard> {
    let ptr = unsafe { JxlResizableParallelRunnerCreate(ptr::null()) };
    if ptr.is_null() {
        return None;
    }
    let threads = std::thread::available_parallelism()
        .map(|n| n.get())
        .unwrap_or(4);
    unsafe { JxlResizableParallelRunnerSetThreads(ptr, threads) };
    Some(RunnerGuard(ptr))
}

pub fn jpeg_para_jxl_sem_perda(jpeg_original: &[u8]) -> Result<Vec<u8>, ErroImagem> {
    if jpeg_original.is_empty() {
        return Err(ErroImagem::Codificacao("JPEG vazio".into()));
    }

    let enc = unsafe { JxlEncoderCreate(ptr::null()) };
    if enc.is_null() {
        return Err(ErroImagem::Codificacao("JxlEncoderCreate retornou NULL".into()));
    }
    let _guard = EncoderGuard(enc);

    let runner = criar_parallel_runner();
    if let Some(ref r) = runner {
        let _ = unsafe { JxlEncoderSetParallelRunner(enc, JxlResizableParallelRunner, r.0) };
    }

    if unsafe { JxlEncoderUseContainer(enc, JXL_TRUE) } != JXL_ENC_SUCCESS {
        return Err(ErroImagem::Codificacao("JxlEncoderUseContainer falhou".into()));
    }
    if unsafe { JxlEncoderStoreJPEGMetadata(enc, JXL_TRUE) } != JXL_ENC_SUCCESS {
        return Err(ErroImagem::Codificacao("JxlEncoderStoreJPEGMetadata falhou".into()));
    }

    let settings = unsafe { JxlEncoderFrameSettingsCreate(enc, ptr::null()) };
    if settings.is_null() {
        return Err(ErroImagem::Codificacao("JxlEncoderFrameSettingsCreate retornou NULL".into()));
    }

    if unsafe { JxlEncoderAddJPEGFrame(settings, jpeg_original.as_ptr(), jpeg_original.len()) }
        != JXL_ENC_SUCCESS
    {
        return Err(ErroImagem::Codificacao("JxlEncoderAddJPEGFrame rejeitou o JPEG".into()));
    }
    unsafe { JxlEncoderCloseInput(enc) };

    let mut saida = Vec::with_capacity(jpeg_original.len());
    let mut bloco = vec![0u8; 64 * 1024];

    loop {
        let mut next_out = bloco.as_mut_ptr();
        let mut avail_out = bloco.len();
        let status = unsafe { JxlEncoderProcessOutput(enc, &mut next_out, &mut avail_out) };
        let escritos = bloco.len() - avail_out;
        saida.extend_from_slice(&bloco[..escritos]);

        match status {
            JXL_ENC_SUCCESS => break,
            JXL_ENC_NEED_MORE_OUTPUT => continue,
            outro => {
                return Err(ErroImagem::Codificacao(format!(
                    "JxlEncoderProcessOutput retornou status {outro}"
                )));
            }
        }
    }

    Ok(saida)
}

pub fn jxl_para_jpeg_original(jxl_bytes: &[u8]) -> Result<Vec<u8>, ErroImagem> {
    if jxl_bytes.is_empty() {
        return Err(ErroImagem::Reconstrucao("JXL vazio".into()));
    }

    let dec = unsafe { JxlDecoderCreate(ptr::null()) };
    if dec.is_null() {
        return Err(ErroImagem::Reconstrucao("JxlDecoderCreate retornou NULL".into()));
    }
    let _guard = DecoderGuard(dec);

    let runner = criar_parallel_runner();
    if let Some(ref r) = runner {
        let _ = unsafe { JxlDecoderSetParallelRunner(dec, JxlResizableParallelRunner, r.0) };
    }

    let eventos = JXL_DEC_JPEG_RECONSTRUCTION | JXL_DEC_FULL_IMAGE;
    if unsafe { JxlDecoderSubscribeEvents(dec, eventos) } != JXL_DEC_SUCCESS {
        return Err(ErroImagem::Reconstrucao("JxlDecoderSubscribeEvents falhou".into()));
    }

    if unsafe { JxlDecoderSetInput(dec, jxl_bytes.as_ptr(), jxl_bytes.len()) } != JXL_DEC_SUCCESS {
        return Err(ErroImagem::Reconstrucao("JxlDecoderSetInput falhou".into()));
    }
    unsafe { JxlDecoderCloseInput(dec) };

    let mut jpeg_out = Vec::new();
    let mut scratch = vec![0u8; 64 * 1024];
    let mut buffer_ativo = false;
    let mut reconstrucao_habilitada = false;

    for _ in 0..100_000 {
        let status = unsafe { JxlDecoderProcessInput(dec) };
        match status {
            JXL_DEC_JPEG_RECONSTRUCTION => {
                reconstrucao_habilitada = true;
                if unsafe {
                    JxlDecoderSetJPEGBuffer(dec, scratch.as_mut_ptr(), scratch.len())
                } != JXL_DEC_SUCCESS
                {
                    return Err(ErroImagem::Reconstrucao("JxlDecoderSetJPEGBuffer falhou".into()));
                }
                buffer_ativo = true;
            }
            JXL_DEC_JPEG_NEED_MORE_OUTPUT => {
                let restante = unsafe { JxlDecoderReleaseJPEGBuffer(dec) };
                let escritos = scratch.len() - restante;
                if escritos > 0 {
                    jpeg_out.extend_from_slice(&scratch[..escritos]);
                } else {
                    let novo = scratch.len().saturating_mul(2).min(64 * 1024 * 1024);
                    if novo <= scratch.len() {
                        return Err(ErroImagem::Reconstrucao(
                            "Buffer máximo (64 MiB) insuficiente para reconstrução JPEG".into(),
                        ));
                    }
                    scratch.resize(novo, 0);
                }
                if unsafe {
                    JxlDecoderSetJPEGBuffer(dec, scratch.as_mut_ptr(), scratch.len())
                } != JXL_DEC_SUCCESS
                {
                    return Err(ErroImagem::Reconstrucao("JxlDecoderSetJPEGBuffer falhou no loop".into()));
                }
            }
            JXL_DEC_FULL_IMAGE => {
                if buffer_ativo {
                    let restante = unsafe { JxlDecoderReleaseJPEGBuffer(dec) };
                    let escritos = scratch.len() - restante;
                    jpeg_out.extend_from_slice(&scratch[..escritos]);
                    buffer_ativo = false;
                }
            }
            JXL_DEC_SUCCESS => {
                if buffer_ativo {
                    let restante = unsafe { JxlDecoderReleaseJPEGBuffer(dec) };
                    let escritos = scratch.len() - restante;
                    jpeg_out.extend_from_slice(&scratch[..escritos]);
                }
                break;
            }
            JXL_DEC_NEED_MORE_INPUT => {
                return Err(ErroImagem::Reconstrucao("Arquivo JXL truncado".into()));
            }
            outro => {
                return Err(ErroImagem::Reconstrucao(format!(
                    "JxlDecoderProcessInput retornou status {outro}"
                )));
            }
        }
    }

    if !reconstrucao_habilitada || jpeg_out.is_empty() {
        return Err(ErroImagem::Reconstrucao(
            "Arquivo JXL não contém caixa de reconstrução JPEG (jbrd)".into(),
        ));
    }

    Ok(jpeg_out)
}

/// Gera miniatura JPEG com lado maior máximo de 512 px.
pub fn gerar_miniatura_512(jpeg_bytes: &[u8]) -> Result<(Vec<u8>, u32, u32), ErroImagem> {
    gerar_miniatura_com_lado(jpeg_bytes, 512)
}

/// Gera miniatura JPEG com lado maior limitado a `lado_max` pixels.
pub fn gerar_miniatura_com_lado(
    imagem_bytes: &[u8],
    lado_max: u32,
) -> Result<(Vec<u8>, u32, u32), ErroImagem> {
    let limite = lado_max.clamp(64, 2048);
    let mut leitor = ImageReader::new(Cursor::new(imagem_bytes))
        .with_guessed_format()
        .map_err(|e| ErroImagem::Miniatura(e.to_string()))?
        .into_decoder()
        .map_err(|e| ErroImagem::Miniatura(e.to_string()))?;
    // Fotos de celular guardam a rotação no EXIF; a miniatura já sai em pé.
    let orientacao = leitor.orientation().unwrap_or(Orientation::NoTransforms);
    let mut img = ImagemDinamica::from_decoder(leitor).map_err(|e| ErroImagem::Miniatura(e.to_string()))?;
    img.apply_orientation(orientacao);

    let thumb = if img.width() > limite || img.height() > limite {
        img.resize(limite, limite, FilterType::Triangle)
    } else {
        img
    };
    let (w, h) = (thumb.width(), thumb.height());
    let mut out = Vec::new();
    let mut enc = image::codecs::jpeg::JpegEncoder::new_with_quality(&mut out, 80);
    enc.encode_image(&thumb.to_rgb8())
        .map_err(|e| ErroImagem::Miniatura(e.to_string()))?;
    Ok((out, w, h))
}

pub fn sha256_hex(dados: &[u8]) -> String {
    Sha256::digest(dados)
        .iter()
        .map(|b| format!("{b:02x}"))
        .collect()
}

/// Normaliza um giro qualquer para 0, 90, 180 ou 270 graus (sentido horário).
pub fn normalizar_giro(graus: i32) -> u16 {
    let g = graus.rem_euclid(360);
    // Arredonda para o quarto de volta mais próximo; só giros retos são aceitos.
    (((g + 45) / 90 % 4) * 90) as u16
}

/// Valor da tag EXIF Orientation para um giro horário sem espelhamento.
fn orientacao_exif_de_giro(graus: u16) -> u16 {
    match graus % 360 {
        90 => 6,
        180 => 3,
        270 => 8,
        _ => 1,
    }
}

/// Giro horário de uma tag EXIF Orientation sem espelhamento; `None` para as espelhadas.
fn giro_de_orientacao_exif(valor: u16) -> Option<u16> {
    match valor {
        1 => Some(0),
        6 => Some(90),
        3 => Some(180),
        8 => Some(270),
        _ => None,
    }
}

/// Onde está o valor da tag Orientation (0x0112) dentro do JPEG e se o TIFF é big-endian.
/// Devolve `Ok(None)` quando há EXIF sem a tag e `Err(())` quando não há EXIF.
fn achar_orientacao_jpeg(jpeg: &[u8]) -> Result<Option<(usize, bool)>, ()> {
    if jpeg.len() < 4 || jpeg[0] != 0xFF || jpeg[1] != 0xD8 {
        return Err(());
    }
    let mut i = 2usize;
    while i + 4 <= jpeg.len() {
        if jpeg[i] != 0xFF {
            return Err(());
        }
        let marcador = jpeg[i + 1];
        // Início dos dados da imagem: não há mais cabeçalhos para ler.
        if marcador == 0xDA || marcador == 0xD9 {
            return Err(());
        }
        let tam = u16::from_be_bytes([jpeg[i + 2], jpeg[i + 3]]) as usize;
        if tam < 2 || i + 2 + tam > jpeg.len() {
            return Err(());
        }
        let seg = &jpeg[i + 4..i + 2 + tam];
        if marcador == 0xE1 && seg.len() >= 14 && &seg[..6] == b"Exif\0\0" {
            let tiff = &seg[6..];
            let be = match &tiff[..2] {
                b"MM" => true,
                b"II" => false,
                _ => return Err(()),
            };
            let le16 = |p: usize| -> Option<u16> {
                let b = tiff.get(p..p + 2)?;
                Some(if be { u16::from_be_bytes([b[0], b[1]]) } else { u16::from_le_bytes([b[0], b[1]]) })
            };
            let le32 = |p: usize| -> Option<u32> {
                let b = tiff.get(p..p + 4)?;
                Some(if be {
                    u32::from_be_bytes([b[0], b[1], b[2], b[3]])
                } else {
                    u32::from_le_bytes([b[0], b[1], b[2], b[3]])
                })
            };
            let ifd = le32(4).ok_or(())? as usize;
            let n = le16(ifd).ok_or(())? as usize;
            for k in 0..n {
                let e = ifd + 2 + k * 12;
                if le16(e).ok_or(())? == 0x0112 {
                    // Tipo SHORT (3), 1 valor: os 2 primeiros bytes do campo de valor.
                    if le16(e + 2) != Some(3) {
                        return Err(());
                    }
                    let pos = i + 4 + 6 + e + 8;
                    return Ok(Some((pos, be)));
                }
            }
            return Ok(None);
        }
        i += 2 + tam;
    }
    Err(())
}

/// Segmento APP1 mínimo com só a tag Orientation (TIFF little-endian).
fn segmento_exif_orientacao(valor: u16) -> Vec<u8> {
    let mut tiff = Vec::new();
    tiff.extend_from_slice(b"II");
    tiff.extend_from_slice(&42u16.to_le_bytes());
    tiff.extend_from_slice(&8u32.to_le_bytes());
    tiff.extend_from_slice(&1u16.to_le_bytes());
    tiff.extend_from_slice(&0x0112u16.to_le_bytes());
    tiff.extend_from_slice(&3u16.to_le_bytes());
    tiff.extend_from_slice(&1u32.to_le_bytes());
    tiff.extend_from_slice(&valor.to_le_bytes());
    tiff.extend_from_slice(&[0, 0]);
    tiff.extend_from_slice(&0u32.to_le_bytes());
    let mut seg = vec![0xFF, 0xE1];
    let tam = (2 + 6 + tiff.len()) as u16;
    seg.extend_from_slice(&tam.to_be_bytes());
    seg.extend_from_slice(b"Exif\0\0");
    seg.extend_from_slice(&tiff);
    seg
}

/// Último recurso: decodifica, gira e grava de novo (qualidade alta). Só para casos raros
/// (EXIF espelhado ou sem lugar para a tag) e para PNG, que não tem tag de orientação.
fn girar_recodificando(bytes: &[u8], graus: u16, png: bool) -> Result<Vec<u8>, ErroImagem> {
    let mut leitor = ImageReader::new(Cursor::new(bytes))
        .with_guessed_format()
        .map_err(|e| ErroImagem::Miniatura(e.to_string()))?
        .into_decoder()
        .map_err(|e| ErroImagem::Miniatura(e.to_string()))?;
    let orientacao = leitor.orientation().unwrap_or(Orientation::NoTransforms);
    let mut img = ImagemDinamica::from_decoder(leitor).map_err(|e| ErroImagem::Miniatura(e.to_string()))?;
    img.apply_orientation(orientacao);
    let img = match graus % 360 {
        90 => img.rotate90(),
        180 => img.rotate180(),
        270 => img.rotate270(),
        _ => img,
    };
    let mut out = Vec::new();
    if png {
        img.write_to(&mut Cursor::new(&mut out), image::ImageFormat::Png)
            .map_err(|e| ErroImagem::Miniatura(e.to_string()))?;
    } else {
        let mut enc = image::codecs::jpeg::JpegEncoder::new_with_quality(&mut out, 95);
        enc.encode_image(&img.to_rgb8()).map_err(|e| ErroImagem::Miniatura(e.to_string()))?;
    }
    Ok(out)
}

/// Aplica um giro horário extra numa cópia da imagem. Em JPEG só a tag EXIF Orientation
/// muda (sem perda nenhuma de qualidade); com giro 0 devolve os bytes como vieram.
pub fn aplicar_giro(bytes: &[u8], graus: u16) -> Result<Vec<u8>, ErroImagem> {
    let graus = graus % 360;
    if graus == 0 {
        return Ok(bytes.to_vec());
    }
    let eh_png = bytes.starts_with(&[0x89, b'P', b'N', b'G']);
    if eh_png {
        return girar_recodificando(bytes, graus, true);
    }
    match achar_orientacao_jpeg(bytes) {
        Ok(Some((pos, be))) => {
            let atual = if be {
                u16::from_be_bytes([bytes[pos], bytes[pos + 1]])
            } else {
                u16::from_le_bytes([bytes[pos], bytes[pos + 1]])
            };
            let Some(giro_atual) = giro_de_orientacao_exif(atual) else {
                return girar_recodificando(bytes, graus, false);
            };
            let novo = orientacao_exif_de_giro((giro_atual + graus) % 360);
            let mut out = bytes.to_vec();
            let b = if be { novo.to_be_bytes() } else { novo.to_le_bytes() };
            out[pos] = b[0];
            out[pos + 1] = b[1];
            Ok(out)
        }
        // JPEG com EXIF mas sem a tag: refazer o diretório EXIF seria arriscado; regrava.
        Ok(None) => girar_recodificando(bytes, graus, false),
        Err(()) => {
            if !bytes.starts_with(&[0xFF, 0xD8]) {
                return girar_recodificando(bytes, graus, false);
            }
            // Só mexe no cabeçalho de um JPEG que de fato abre.
            ImageReader::new(Cursor::new(bytes))
                .with_guessed_format()
                .map_err(|e| ErroImagem::Miniatura(e.to_string()))?
                .into_dimensions()
                .map_err(|e| ErroImagem::Miniatura(e.to_string()))?;
            // Sem EXIF: insere um APP1 só com a orientação, logo depois do SOI (e do APP0 JFIF, se houver).
            let mut corte = 2usize;
            if bytes.len() > 6 && bytes[2] == 0xFF && bytes[3] == 0xE0 {
                corte = 4 + u16::from_be_bytes([bytes[4], bytes[5]]) as usize;
                if corte > bytes.len() {
                    corte = 2;
                }
            }
            let mut out = Vec::with_capacity(bytes.len() + 40);
            out.extend_from_slice(&bytes[..corte]);
            out.extend_from_slice(&segmento_exif_orientacao(orientacao_exif_de_giro(graus)));
            out.extend_from_slice(&bytes[corte..]);
            Ok(out)
        }
    }
}

#[cfg(test)]
mod testes_giro {
    use super::*;

    fn jpeg_teste(w: u32, h: u32) -> Vec<u8> {
        let img = ImagemDinamica::new_rgb8(w, h);
        let mut out = Vec::new();
        image::codecs::jpeg::JpegEncoder::new_with_quality(&mut out, 90)
            .encode_image(&img.to_rgb8())
            .unwrap();
        out
    }

    fn dimensoes_em_pe(bytes: &[u8]) -> (u32, u32) {
        let mut leitor = ImageReader::new(Cursor::new(bytes)).with_guessed_format().unwrap().into_decoder().unwrap();
        let o = leitor.orientation().unwrap_or(Orientation::NoTransforms);
        let mut img = ImagemDinamica::from_decoder(leitor).unwrap();
        img.apply_orientation(o);
        (img.width(), img.height())
    }

    #[test]
    fn giro_zero_nao_muda_nada() {
        let j = jpeg_teste(40, 20);
        assert_eq!(aplicar_giro(&j, 0).unwrap(), j);
        assert_eq!(aplicar_giro(&j, 360).unwrap(), j);
    }

    #[test]
    fn jpeg_sem_exif_ganha_tag_e_mantem_os_pixels() {
        let j = jpeg_teste(40, 20);
        let g = aplicar_giro(&j, 90).unwrap();
        assert_eq!(dimensoes_em_pe(&g), (20, 40));
        // Os dados da imagem continuam idênticos: só entrou o cabeçalho EXIF.
        let dados = |b: &[u8]| b.windows(2).position(|w| w == [0xFF, 0xDA]).map(|p| b[p..].to_vec());
        assert_eq!(dados(&g), dados(&j));
        // Girar de novo soma: 90 + 90 = 180, a foto volta a ficar deitada.
        let g2 = aplicar_giro(&g, 90).unwrap();
        assert_eq!(g2.len(), g.len());
        assert_eq!(dimensoes_em_pe(&g2), (40, 20));
        let g4 = aplicar_giro(&aplicar_giro(&g2, 90).unwrap(), 90).unwrap();
        assert_eq!(dimensoes_em_pe(&g4), (40, 20));
    }

    #[test]
    fn png_e_girado_recodificando() {
        let img = ImagemDinamica::new_rgb8(30, 10);
        let mut png = Vec::new();
        img.write_to(&mut Cursor::new(&mut png), image::ImageFormat::Png).unwrap();
        let g = aplicar_giro(&png, 270).unwrap();
        assert!(g.starts_with(&[0x89, b'P', b'N', b'G']));
        assert_eq!(dimensoes_em_pe(&g), (10, 30));
    }

    #[test]
    fn lixo_da_erro_sem_travar() {
        assert!(aplicar_giro(b"nao sou imagem", 90).is_err());
        assert!(aplicar_giro(&[0xFF, 0xD8, 0xFF], 90).is_err());
    }

    #[test]
    fn giros_sao_normalizados() {
        assert_eq!(normalizar_giro(-90), 270);
        assert_eq!(normalizar_giro(450), 90);
        assert_eq!(normalizar_giro(100), 90);
    }
}
