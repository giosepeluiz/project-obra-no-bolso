//! Primeira página de um PDF como PNG, com o leitor de PDF do próprio Windows.

use std::path::Path;

#[cfg(windows)]
pub fn primeira_pagina_png(caminho: &Path, largura: u32) -> Result<Vec<u8>, String> {
    use windows::{
        core::HSTRING,
        Data::Pdf::{PdfDocument, PdfPageRenderOptions},
        Storage::{
            StorageFile,
            Streams::{DataReader, InMemoryRandomAccessStream},
        },
    };
    let ler = || -> windows::core::Result<Vec<u8>> {
        let arquivo = StorageFile::GetFileFromPathAsync(&HSTRING::from(caminho.as_os_str()))?.join()?;
        let documento = PdfDocument::LoadFromFileAsync(&arquivo)?.join()?;
        let pagina = documento.GetPage(0)?;
        let opcoes = PdfPageRenderOptions::new()?;
        opcoes.SetDestinationWidth(largura)?;
        let fluxo = InMemoryRandomAccessStream::new()?;
        pagina.RenderWithOptionsToStreamAsync(&fluxo, &opcoes)?.join()?;
        let tamanho = fluxo.Size()? as u32;
        let leitor = DataReader::CreateDataReader(&fluxo.GetInputStreamAt(0)?)?;
        leitor.LoadAsync(tamanho)?.join()?;
        let mut bytes = vec![0u8; tamanho as usize];
        leitor.ReadBytes(&mut bytes)?;
        Ok(bytes)
    };
    ler().map_err(|_| "Não foi possível ler este PDF.".to_string())
}

#[cfg(not(windows))]
pub fn primeira_pagina_png(_caminho: &Path, _largura: u32) -> Result<Vec<u8>, String> {
    Err("A miniatura de PDF ainda só existe no Windows e no Android.".into())
}

#[cfg(all(test, windows))]
mod testes {
    use super::*;

    /// PDF mínimo de uma página, com a tabela de referências calculada.
    fn pdf_minimo() -> Vec<u8> {
        let objetos = [
            "<</Type/Catalog/Pages 2 0 R>>",
            "<</Type/Pages/Kids[3 0 R]/Count 1>>",
            "<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 300]>>",
        ];
        let mut s = String::from("%PDF-1.4\n");
        let mut posicoes = Vec::new();
        for (i, o) in objetos.iter().enumerate() {
            posicoes.push(s.len());
            s += &format!("{} 0 obj\n{o}\nendobj\n", i + 1);
        }
        let xref = s.len();
        s += "xref\n0 4\n0000000000 65535 f \n";
        for p in posicoes {
            s += &format!("{p:010} 00000 n \n");
        }
        s += &format!("trailer\n<</Size 4/Root 1 0 R>>\nstartxref\n{xref}\n%%EOF\n");
        s.into_bytes()
    }

    #[test]
    fn desenha_a_primeira_pagina_e_recusa_lixo() {
        let dir = std::env::temp_dir().join(format!("obra pdf ção {}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let bom = dir.join("um.pdf");
        std::fs::write(&bom, pdf_minimo()).unwrap();
        assert!(primeira_pagina_png(&bom, 160).unwrap().starts_with(b"\x89PNG"));
        let ruim = dir.join("lixo.pdf");
        std::fs::write(&ruim, "isto não é um PDF").unwrap();
        assert!(primeira_pagina_png(&ruim, 160).is_err());
        assert!(primeira_pagina_png(&dir.join("nao_existe.pdf"), 160).is_err());
        std::fs::remove_dir_all(&dir).unwrap();
    }
}

/// Grava a página em PDF com o motor do próprio WebView2 (usa o estilo de impressão).
#[tauri::command]
pub async fn exportar_pdf_cmd(janela: tauri::WebviewWindow, destino: String) -> Result<(), String> {
    let caminho = std::path::PathBuf::from(&destino);
    let e_pdf = caminho.extension().is_some_and(|e| e.eq_ignore_ascii_case("pdf"));
    if !caminho.is_absolute() || !e_pdf {
        return Err("Escolha um arquivo .pdf.".into());
    }
    imprimir_em_pdf(janela, caminho).await
}

#[cfg(windows)]
async fn imprimir_em_pdf(janela: tauri::WebviewWindow, destino: std::path::PathBuf) -> Result<(), String> {
    use webview2_com::{Microsoft::Web::WebView2::Win32::ICoreWebView2_7, PrintToPdfCompletedHandler};
    use windows_core::{Interface, HSTRING};

    let (envia, recebe) = std::sync::mpsc::channel::<bool>();
    janela
        .with_webview(move |w| {
            let falha = envia.clone();
            let pedir = || -> windows_core::Result<()> {
                // SAFETY: chamadas COM na linha da janela, onde o Tauri executa este fecho.
                unsafe {
                    let pagina: ICoreWebView2_7 = w.controller().CoreWebView2()?.cast()?;
                    let fim = PrintToPdfCompletedHandler::create(Box::new(move |erro, gravado| {
                        let _ = envia.send(erro.is_ok() && gravado);
                        Ok(())
                    }));
                    pagina.PrintToPdf(&HSTRING::from(destino.as_os_str()), None, &fim)
                }
            };
            if pedir().is_err() {
                let _ = falha.send(false);
            }
        })
        .map_err(|e| e.to_string())?;
    let gravado = tokio::task::spawn_blocking(move || recebe.recv_timeout(std::time::Duration::from_secs(120)))
        .await
        .map_err(|e| e.to_string())?;
    match gravado {
        Ok(true) => Ok(()),
        _ => Err("Não foi possível gravar o PDF. O arquivo pode estar aberto em outro programa.".into()),
    }
}

#[cfg(not(windows))]
async fn imprimir_em_pdf(_janela: tauri::WebviewWindow, _destino: std::path::PathBuf) -> Result<(), String> {
    Err("A exportação em PDF ainda só existe no Windows.".into())
}
