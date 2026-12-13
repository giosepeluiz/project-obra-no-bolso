use image::{ImageBuffer, Rgb};
use obra_core::imagem::{
    gerar_miniatura_512, jxl_para_jpeg_original, preparar_imagem_segura, sha256_hex,
    ResultadoPreparoImagem,
};

fn gerar_jpeg_realista(largura: u32, altura: u32, qualidade: u8, seed: u32) -> Vec<u8> {
    let img = ImageBuffer::from_fn(largura, altura, |x, y| {
        let fx = (x as f64) * 0.015 + (seed as f64) * 0.1;
        let fy = (y as f64) * 0.015 + (seed as f64) * 0.07;
        let base = 128.0 + 70.0 * fx.sin() * fy.cos();
        let veios = 18.0 * ((fx * 3.1 + fy * 2.3).sin());
        let r = (base + veios + 10.0).clamp(0.0, 255.0) as u8;
        let g = (base + veios).clamp(0.0, 255.0) as u8;
        let b = (base - veios * 0.5 - 8.0).clamp(0.0, 255.0) as u8;
        Rgb([r, g, b])
    });

    let mut out = Vec::new();
    let mut enc = image::codecs::jpeg::JpegEncoder::new_with_quality(&mut out, qualidade);
    enc.encode_image(&img).unwrap();
    // Injeta segmento APP1 EXIF para testar preservação de metadados
    let payload = b"Exif\0\0MM\0*\0\0\0\x08\0\x01\x01\x12\0\x03\0\0\0\x01\0\x06\0\0\0\0\0\0";
    let len = (payload.len() + 2) as u16;
    let mut com_exif = Vec::with_capacity(out.len() + payload.len() + 4);
    com_exif.extend_from_slice(&[0xFF, 0xD8, 0xFF, 0xE1]);
    com_exif.extend_from_slice(&len.to_be_bytes());
    com_exif.extend_from_slice(payload);
    com_exif.extend_from_slice(&out[2..]);
    com_exif
}

#[test]
fn t040_t042_multi_thread_12mp_e_miniatura_512() {
    let jpeg_12mp = gerar_jpeg_realista(4000, 3000, 90, 2026);
    match preparar_imagem_segura(&jpeg_12mp) {
        ResultadoPreparoImagem::JpegXlVerificado {
            jxl_bytes,
            bytes_original,
            bytes_jxl,
            tempo_ms,
            ..
        } => {
            let rec = jxl_para_jpeg_original(&jxl_bytes).unwrap();
            assert_eq!(rec, jpeg_12mp);
            let economia = 100.0 * (1.0 - (bytes_jxl as f64 / bytes_original as f64));
            println!("core 12MP multi-thread: orig={bytes_original} B -> jxl={bytes_jxl} B ({economia:.2}% menor) em {tempo_ms} ms");
            assert!(economia >= 15.0);
        }
        ResultadoPreparoImagem::FallbackJpegOriginal { motivo_fallback, .. } => {
            panic!("Falha inesperada na foto 12MP: {motivo_fallback}");
        }
    }

    let (thumb, w, h) = gerar_miniatura_512(&jpeg_12mp).unwrap();
    assert!(!thumb.is_empty());
    assert!(w.max(h) == 512);
}

#[test]
fn t041_fallback_entradas_invalidas() {
    for entrada in [vec![], vec![0u8; 32], b"MZ_NAO_E_JPEG".to_vec()] {
        match preparar_imagem_segura(&entrada) {
            ResultadoPreparoImagem::FallbackJpegOriginal {
                jpeg_bytes,
                sha256_jpeg,
                ..
            } => {
                assert_eq!(jpeg_bytes, entrada);
                assert_eq!(sha256_jpeg, sha256_hex(&entrada));
            }
            ResultadoPreparoImagem::JpegXlVerificado { .. } => {
                panic!("Entrada inválida não deve virar JXL");
            }
        }
    }
}
