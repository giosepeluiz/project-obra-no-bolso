//! Leitura de texto em fotos com o OCR do próprio Windows: nada sai do computador.

use std::path::Path;

#[cfg(windows)]
pub fn ler_texto(caminho: &Path) -> Result<String, String> {
    use windows::{
        core::HSTRING,
        Graphics::Imaging::{BitmapDecoder, BitmapTransform, ColorManagementMode, ExifOrientationMode},
        Media::Ocr::OcrEngine,
        Storage::{FileAccessMode, StorageFile},
    };
    let ler = || -> windows::core::Result<String> {
        let motor = OcrEngine::TryCreateFromUserProfileLanguages()?;
        let arquivo = StorageFile::GetFileFromPathAsync(&HSTRING::from(caminho.as_os_str()))?.join()?;
        let fluxo = arquivo.OpenAsync(FileAccessMode::Read)?.join()?;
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
        let linhas = motor.RecognizeAsync(&bitmap)?.join()?.Lines()?;
        let mut texto = Vec::new();
        for linha in linhas {
            texto.push(linha.Text()?.to_string_lossy());
        }
        Ok(texto.join("\n"))
    };
    ler().map_err(|_| "Não foi possível ler texto nesta imagem.".to_string())
}

#[cfg(not(windows))]
pub fn ler_texto(_caminho: &Path) -> Result<String, String> {
    Err("A leitura de texto em fotos ainda só existe no Windows e no Android.".into())
}
