//! Motor de imagens (`especificacao/02-ARQUITETURA.md` §5):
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

/// Gera miniatura JPEG com lado maior máximo de 512 px (`especificacao/02-ARQUITETURA.md` §3.1).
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
