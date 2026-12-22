//! Cópia local da base de encastres. Uma base inválida nunca substitui a que já existe.
use std::time::{Duration, SystemTime};

use obra_core::catalog::{self, ItemCatalogo};
use serde::Serialize;
use tauri::State;

use crate::state::EstadoApp;

/// Cópia da API de encastres. O nome é novo de propósito: as cópias do JSON antigo
/// (arquivo público no Drive) nunca mais são lidas e são apagadas na primeira leitura.
const ARQUIVO: &str = "encastres_api.json";
const ARQUIVOS_ANTIGOS: [&str; 4] =
    ["cutouts_base.json", "cutouts_base.anterior.json", "base_encastres.json", "base_encastres.anterior.json"];
const VALIDADE: Duration = Duration::from_secs(24 * 3600);

#[derive(Debug, Serialize)]
pub struct InfoBase {
    pub total: usize,
    #[serde(rename = "updatedAt")]
    pub atualizada_em: Option<String>,
}

/// Só a cópia da API; as do JSON antigo são cache baixado (não são dados da pessoa) e saem.
fn arquivo_existente(estado: &EstadoApp) -> std::path::PathBuf {
    for antigo in ARQUIVOS_ANTIGOS {
        let _ = std::fs::remove_file(estado.dir_dados.join(antigo));
    }
    estado.dir_dados.join(ARQUIVO)
}

pub fn ler(estado: &EstadoApp) -> Vec<ItemCatalogo> {
    std::fs::read_to_string(arquivo_existente(estado))
        .ok()
        .and_then(|t| catalog::ler_base(&t).ok())
        .unwrap_or_default()
}

fn modificada(estado: &EstadoApp) -> Option<SystemTime> {
    std::fs::metadata(arquivo_existente(estado)).and_then(|m| m.modified()).ok()
}

pub fn info(estado: &EstadoApp) -> InfoBase {
    InfoBase {
        total: ler(estado).len(),
        atualizada_em: modificada(estado).map(|m| chrono::DateTime::<chrono::Utc>::from(m).to_rfc3339()),
    }
}

/// Grava num ficheiro à parte e só depois troca; a anterior fica ao lado.
pub fn guardar(estado: &EstadoApp, texto: &str) -> Result<InfoBase, String> {
    catalog::ler_base(texto)?;
    let destino = arquivo_existente(estado);
    let erro = |e: std::io::Error| format!("Não foi possível guardar a base: {e}");
    if std::fs::read_to_string(&destino).is_ok_and(|atual| atual != texto) {
        std::fs::copy(&destino, destino.with_extension("anterior.json")).map_err(erro)?;
    }
    let provisorio = destino.with_extension("tmp");
    std::fs::write(&provisorio, texto).map_err(erro)?;
    std::fs::rename(&provisorio, &destino).map_err(erro)?;
    Ok(info(estado))
}

#[tauri::command]
pub fn info_base_cmd(estado: State<'_, EstadoApp>) -> InfoBase {
    info(&estado)
}

/// API de encastres configurada no build. Sem ela não há base: o JSON antigo foi abandonado.
fn endereco_base() -> Result<String, String> {
    match (option_env!("OBRA_ENCASTRES_URL"), option_env!("OBRA_ENCASTRES_KEY")) {
        (Some(url), Some(chave)) if !url.trim().is_empty() && !chave.trim().is_empty() => catalog::url_api(url, chave),
        _ => Err("Esta versão foi compilada sem o endereço da base de encastres.".into()),
    }
}

/// Sem `forcar`, só vai à internet se a cópia for mais velha que `validade_min` (padrão: um dia).
#[tauri::command]
pub async fn atualizar_base_cmd(
    estado: State<'_, EstadoApp>,
    forcar: bool,
    validade_min: Option<u64>,
) -> Result<InfoBase, String> {
    let validade = validade_min.map_or(VALIDADE, |m| Duration::from_secs(m.clamp(1, 10_080) * 60));
    let recente = modificada(&estado).is_some_and(|m| m.elapsed().is_ok_and(|d| d < validade));
    if recente && !forcar {
        return Ok(info(&estado));
    }
    let texto = catalog::descarregar(&endereco_base()?).await?;
    guardar(&estado, &texto)
}

#[cfg(test)]
mod testes {
    use super::*;

    #[test]
    fn base_invalida_nao_substitui_a_boa() {
        let dir = tempfile::tempdir().unwrap();
        let estado = EstadoApp::abrir_em(dir.path(), false).unwrap();
        let boa = r#"{"categories":{"hobs":{"Bosch":[{"model":"PIE611BB5E","cutout":"56.2×49.2","type":"superior"}]}}}"#;
        assert_eq!(guardar(&estado, boa).unwrap().total, 1);
        assert!(guardar(&estado, "<html>").is_err());
        assert!(guardar(&estado, "{\"categories\":{}}").is_err());
        assert_eq!(ler(&estado)[0].medida, "56.2×49.2");
    }

    #[test]
    fn copia_do_json_antigo_e_ignorada_e_apagada() {
        let dir = tempfile::tempdir().unwrap();
        let estado = EstadoApp::abrir_em(dir.path(), false).unwrap();
        let velha = r#"{"categories":{"hobs":{"Velha":[{"model":"X1","cutout":"50×40","type":"superior"}]}}}"#;
        for nome in ARQUIVOS_ANTIGOS {
            std::fs::write(estado.dir_dados.join(nome), velha).unwrap();
        }
        assert!(ler(&estado).is_empty(), "a cópia antiga não pode ser lida");
        assert_eq!(info(&estado).atualizada_em, None, "sem cópia nova, a próxima abertura vai à API");
        for nome in ARQUIVOS_ANTIGOS {
            assert!(!estado.dir_dados.join(nome).exists(), "{nome}");
        }
    }
}

#[cfg(test)]
mod testes_api_real {
    /// Vai à API de verdade com a chave do build (rodar com `--ignored`).
    #[tokio::test]
    #[ignore = "Usa a internet e a chave de config/google.local.toml"]
    async fn api_real_devolve_base_legivel() {
        let url = super::endereco_base().expect("build sem a API");
        let texto = obra_core::catalog::descarregar(&url).await.expect("download");
        let itens = obra_core::catalog::ler_base(&texto).expect("leitura");
        assert!(itens.len() > 100, "só {} itens", itens.len());
        println!("API_REAL_ITENS={}", itens.len());
    }
}

#[cfg(test)]
mod testes_desenho {
    use obra_core::model::TipoObra;

    use crate::commands::{criar_obra_impl, salvar_digitalizacao_impl};
    use crate::state::EstadoApp;
    use crate::commands::NovaObraInput;

    #[test]
    fn desenho_tecnico_para_em_tres_e_recusa_o_que_nao_e_jpeg() {
        let dir = tempfile::tempdir().unwrap();
        let estado = EstadoApp::abrir_em(dir.path(), false).unwrap();
        let t = String::new;
        let obra = criar_obra_impl(&estado, NovaObraInput {
            nome: "Obra".into(), eh_predio: false, fo: t(), orc: t(), cliente: t(), dono_da_obra: t(), telefone: t(),
            telefone_dono: t(), contato: t(), material: t(), espessura: t(), frentes: t(), instalacao: t(),
            pormenores: t(), data_visita: t(), tecnico: t(), morada: t(), coordenada_ou_link: t(),
        }).unwrap().obra;
        assert_eq!(obra.tipo, TipoObra::Obra);
        let b64 = "/9j/4AAQSkZJRgABAQEAYABgAAD/2wBDAAMCAgMCAgMDAwMEAwMEBQgFBQQEBQoHBwYIDAoMDAsKCwsNDhIQDQ4RDgsLEBYQERMUFRUVDA8XGBYUGBIUFRT/2wBDAQMEBAUEBQkFBQkUDQsNFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBT/wAARCAAwAEADASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwDEooor9dPyQKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigD/9k=";
        for _ in 0..3 {
            assert_eq!(salvar_digitalizacao_impl(&estado, &obra.id, b64).unwrap().arquivos_adicionados, 1);
        }
        assert!(salvar_digitalizacao_impl(&estado, &obra.id, b64).is_err(), "o quarto tem de ser recusado");
        assert!(salvar_digitalizacao_impl(&estado, &obra.id, "aGVsbG8=").is_err());
        assert!(salvar_digitalizacao_impl(&estado, &obra.id, "%%%").is_err());
    }
}

#[cfg(test)]
mod testes_anexo_pdf {
    use obra_core::model::Anexo;

    use crate::commands::{criar_obra_impl, exportar_anexo_impl, NovaObraInput};
    use crate::state::EstadoApp;

    #[test]
    fn pdf_baixa_com_o_nome_original_sem_sobrescrever_e_recusa_caminho_estranho() {
        let dir = tempfile::tempdir().unwrap();
        let estado = EstadoApp::abrir_em(dir.path(), false).unwrap();
        let t = String::new;
        let obra = criar_obra_impl(&estado, NovaObraInput {
            nome: "Obra".into(), eh_predio: false, fo: t(), orc: t(), cliente: t(), dono_da_obra: t(), telefone: t(),
            telefone_dono: t(), contato: t(), material: t(), espessura: t(), frentes: t(), instalacao: t(),
            pormenores: t(), data_visita: t(), tecnico: t(), morada: t(), coordenada_ou_link: t(),
        }).unwrap().obra;
        let pasta = estado.dir_midia.join(&obra.id).join("anexos");
        std::fs::create_dir_all(&pasta).unwrap();
        std::fs::write(pasta.join("a1_scan.pdf"), b"%PDF-1.4 teste").unwrap();
        let anexo = |id: &str, arquivo: &str, nome: &str| Anexo {
            id: id.into(), arquivo: arquivo.into(), nome_original: nome.into(), file_id: None, sha256: String::new(), bytes: 14,
            criado_em: String::new(), atualizado_em: String::new(), excluido_em: None, tipo: None, equipamento_id: None,
        };
        {
            let banco = estado.banco.lock().unwrap();
            let mut o = banco.ler_obra(&obra.id).unwrap().unwrap();
            o.anexos.push(anexo("a1", "a1_scan.pdf", "Projeto: cozinha?.pdf"));
            o.anexos.push(anexo("a2", "../fora.pdf", "fora.pdf"));
            o.anexos.push(anexo("a3", "a3_falta.pdf", "falta.pdf"));
            banco.salvar_obra(&o, None).unwrap();
        }
        let destino = tempfile::tempdir().unwrap();
        let p1 = exportar_anexo_impl(&estado, &obra.id, "a1", destino.path()).unwrap();
        assert_eq!(p1.file_name().unwrap(), "Projeto- cozinha-.pdf");
        let p2 = exportar_anexo_impl(&estado, &obra.id, "a1", destino.path()).unwrap();
        assert_eq!(p2.file_name().unwrap(), "Projeto- cozinha- (2).pdf");
        assert_eq!(std::fs::read(&p2).unwrap(), b"%PDF-1.4 teste");
        // De propósito: caminho com pasta, PDF que ainda não veio do Drive, id inexistente e destino inválido.
        assert!(exportar_anexo_impl(&estado, &obra.id, "a2", destino.path()).is_err());
        assert!(exportar_anexo_impl(&estado, &obra.id, "a3", destino.path()).is_err());
        assert!(exportar_anexo_impl(&estado, &obra.id, "zzz", destino.path()).is_err());
        assert!(exportar_anexo_impl(&estado, &obra.id, "a1", &destino.path().join("nao-existe")).is_err());

        // Seleção da galeria com o PDF: na pasta (sem sobrescrever) e no ZIP.
        let pasta2 = tempfile::tempdir().unwrap();
        let ids = vec!["pdf:a1".to_string()];
        assert_eq!(crate::commands::exportar_fotos_selecionadas_impl(&estado, &obra.id, &ids, pasta2.path(), false).unwrap(), 1);
        assert_eq!(crate::commands::exportar_fotos_selecionadas_impl(&estado, &obra.id, &ids, pasta2.path(), false).unwrap(), 1);
        assert!(pasta2.path().join("Projeto- cozinha- (2).pdf").exists());
        let zip = pasta2.path().join("tudo.zip");
        assert_eq!(crate::commands::exportar_fotos_selecionadas_impl(&estado, &obra.id, &ids, &zip, true).unwrap(), 1);
        // PDF que ainda não veio do Drive não gera ZIP pela metade.
        let falta = vec!["pdf:a1".to_string(), "pdf:a3".to_string()];
        assert!(crate::commands::exportar_fotos_selecionadas_impl(&estado, &obra.id, &falta, &pasta2.path().join("x.zip"), true).is_err());
        assert!(!pasta2.path().join("x.zip").exists());
    }
}
