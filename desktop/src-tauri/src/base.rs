//! Cópia local da base de encastres. Uma base inválida nunca substitui a que já existe.
use std::time::{Duration, SystemTime};

use obra_core::catalog::{self, ItemCatalogo};
use serde::Serialize;
use tauri::State;

use crate::state::EstadoApp;

const ARQUIVO: &str = "cutouts_base.json";
const ARQUIVO_LEGADO: &str = "base_encastres.json";
const VALIDADE: Duration = Duration::from_secs(24 * 3600);

#[derive(Debug, Serialize)]
pub struct InfoBase {
    pub total: usize,
    #[serde(rename = "updatedAt")]
    pub atualizada_em: Option<String>,
}

fn arquivo_existente(estado: &EstadoApp) -> std::path::PathBuf {
    let novo = estado.dir_dados.join(ARQUIVO);
    if novo.exists() {
        novo
    } else {
        let legado = estado.dir_dados.join(ARQUIVO_LEGADO);
        if legado.exists() { legado } else { novo }
    }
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
    let destino = estado.dir_dados.join(ARQUIVO);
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

/// API de encastres configurada no build; sem ela, o arquivo público antigo.
fn endereco_base() -> Result<String, String> {
    match (option_env!("OBRA_ENCASTRES_URL"), option_env!("OBRA_ENCASTRES_KEY")) {
        (Some(url), Some(chave)) => catalog::url_api(url, chave),
        _ => Ok(catalog::URL_BASE.to_string()),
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
