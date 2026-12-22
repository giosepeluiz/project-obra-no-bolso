//! Leitura de texto em fotos com o OCR do próprio Windows: nada sai do computador.

use serde::Serialize;

/// Uma palavra lida e onde está na imagem (de 0 a 1), para se poder escolher em cima da foto.
#[derive(Debug, Clone, Serialize)]
pub struct Palavra {
    #[serde(rename = "text")]
    pub texto: String,
    #[serde(rename = "line")]
    pub linha: usize,
    pub x: f64,
    pub y: f64,
    pub w: f64,
    pub h: f64,
}

/// O texto corrido, uma linha da etiqueta em cada linha.
pub fn em_linhas(palavras: &[Palavra]) -> String {
    let mut saida = String::new();
    let mut linha = 0;
    for p in palavras {
        if !saida.is_empty() {
            saida.push(if p.linha == linha { ' ' } else { '\n' });
        }
        linha = p.linha;
        saida.push_str(&p.texto);
    }
    saida
}

#[cfg(windows)]
pub fn ler_palavras(imagem: &[u8]) -> Result<Vec<Palavra>, String> {
    use windows::{
        Graphics::Imaging::{BitmapDecoder, BitmapTransform, ColorManagementMode, ExifOrientationMode},
        Media::Ocr::OcrEngine,
        Storage::Streams::{DataWriter, InMemoryRandomAccessStream},
    };
    let ler = || -> windows::core::Result<Vec<Palavra>> {
        let motor = OcrEngine::TryCreateFromUserProfileLanguages()?;
        let fluxo = InMemoryRandomAccessStream::new()?;
        let escritor = DataWriter::CreateDataWriter(&fluxo)?;
        escritor.WriteBytes(imagem)?;
        escritor.StoreAsync()?.join()?;
        escritor.DetachStream()?;
        fluxo.Seek(0)?;
        let imagem = BitmapDecoder::CreateAsync(&fluxo)?.join()?;
        // O motor tem um lado máximo; fotos maiores são reduzidas só para a leitura.
        let (largura, altura) = (imagem.PixelWidth()?, imagem.PixelHeight()?);
        let escala = (f64::from(OcrEngine::MaxImageDimension()?) / f64::from(largura.max(altura))).min(1.0);
        let ajuste = BitmapTransform::new()?;
        ajuste.SetScaledWidth((f64::from(largura) * escala) as u32)?;
        ajuste.SetScaledHeight((f64::from(altura) * escala) as u32)?;
        let bitmap = imagem
            .GetSoftwareBitmapTransformedAsync(
                imagem.BitmapPixelFormat()?,
                imagem.BitmapAlphaMode()?,
                &ajuste,
                ExifOrientationMode::RespectExifOrientation,
                ColorManagementMode::DoNotColorManage,
            )?
            .join()?;
        let (w, h) = (f64::from(bitmap.PixelWidth()?), f64::from(bitmap.PixelHeight()?));
        let mut palavras = Vec::new();
        for (linha, l) in motor.RecognizeAsync(&bitmap)?.join()?.Lines()?.into_iter().enumerate() {
            for p in l.Words()? {
                let r = p.BoundingRect()?;
                palavras.push(Palavra {
                    texto: p.Text()?.to_string_lossy(),
                    linha,
                    x: f64::from(r.X) / w,
                    y: f64::from(r.Y) / h,
                    w: f64::from(r.Width) / w,
                    h: f64::from(r.Height) / h,
                });
            }
        }
        Ok(palavras)
    };
    ler().map_err(|_| "Não foi possível ler texto nesta imagem.".to_string())
}

#[cfg(not(windows))]
pub fn ler_palavras(_imagem: &[u8]) -> Result<Vec<Palavra>, String> {
    Err("A leitura de texto em fotos ainda só existe no Windows e no Android.".into())
}

#[cfg(all(test, windows))]
mod testes {
    /// Leitor do próprio Windows, com uma foto real: `ETIQUETA=foto.jpg cargo test etiqueta_real -- --ignored --nocapture`.
    #[test]
    #[ignore = "precisa de uma foto e do idioma de leitura instalado"]
    fn etiqueta_real() {
        let foto = std::fs::read(std::env::var("ETIQUETA").unwrap()).unwrap();
        let palavras = super::ler_palavras(&foto).unwrap();
        println!("{}", super::em_linhas(&palavras));
        assert!(!palavras.is_empty());
        assert!(palavras.iter().all(|p| p.x >= 0.0 && p.y >= 0.0 && p.x + p.w <= 1.01 && p.y + p.h <= 1.01));
        assert!(super::ler_palavras(b"isto nao e uma imagem").is_err());
    }
}
