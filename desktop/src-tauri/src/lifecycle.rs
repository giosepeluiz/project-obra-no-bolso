//! Ciclo automático, apagar definitivamente e espaço em disco.
use std::path::Path;

use obra_core::lifecycle::{dias_na_lista, etapa_com, Etapa};
#[cfg(test)]
use obra_core::lifecycle::etapa;
use serde::Serialize;
use tauri::State;

use crate::commands::mover_obra_lixeira_impl;
use crate::state::{ErroDesktop, EstadoApp};
use obra_core::model::agora_utc_iso;

fn banco_erro(e: impl ToString) -> ErroDesktop {
    ErroDesktop::Banco(e.to_string())
}

/// Passa para a Lixeira o que já cumpriu o prazo. Obras antigas começam a contar agora.
pub fn aplicar_ciclo(estado: &EstadoApp) -> Result<(), ErroDesktop> {
    let agora = agora_utc_iso();
    // Prazo escolhido em Personalizar (ausente = 2 dias; 0 = nunca vai sozinha para o Arquivo).
    let dias = dias_na_lista(estado.garantir_config()?.dias_arquivo.map(|d| d.valor));
    let mut vencidas = Vec::new();
    {
        let banco = estado.banco.lock().map_err(|_| banco_erro("Falha ao travar banco"))?;
        for mut obra in banco.listar_obras().map_err(banco_erro)? {
            if obra.excluido_em.is_some() {
                continue;
            }
            match obra.ciclo_em.as_deref() {
                None => {
                    obra.ciclo_em = Some(agora.clone());
                    banco.salvar_obra(&obra, None).map_err(banco_erro)?;
                }
                Some(inicio) if etapa_com(inicio, &agora, dias, obra.arquivada_em.as_deref()) == Etapa::Lixeira => {
                    vencidas.push(obra.id.clone())
                }
                Some(_) => {}
            }
        }
    }
    for id in vencidas {
        mover_obra_lixeira_impl(estado, &id)?;
    }
    Ok(())
}

pub fn desarquivar_impl(estado: &EstadoApp, obra_id: &str) -> Result<(), ErroDesktop> {
    let agora = agora_utc_iso();
    let banco = estado.banco.lock().map_err(|_| banco_erro("Falha ao travar banco"))?;
    let mut obra = banco
        .ler_obra(obra_id)
        .map_err(banco_erro)?
        .filter(|o| o.excluido_em.is_none())
        .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
    obra.ciclo_em = Some(agora.clone());
    obra.arquivada_em = None;
    obra.atualizado_em = agora;
    obra.versao += 1;
    banco.salvar_obra(&obra, None).map_err(banco_erro)
}

/// Manda a obra para o Arquivo já, sem esperar o prazo; a contagem até a Lixeira começa agora.
pub fn arquivar_impl(estado: &EstadoApp, obra_id: &str) -> Result<(), ErroDesktop> {
    let agora = agora_utc_iso();
    let banco = estado.banco.lock().map_err(|_| banco_erro("Falha ao travar banco"))?;
    let mut obra = banco
        .ler_obra(obra_id)
        .map_err(banco_erro)?
        .filter(|o| o.excluido_em.is_none())
        .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
    obra.arquivada_em = Some(agora.clone());
    obra.atualizado_em = agora;
    obra.versao += 1;
    banco.salvar_obra(&obra, None).map_err(banco_erro)
}

fn bytes_de(caminho: &Path) -> u64 {
    let Ok(meta) = std::fs::symlink_metadata(caminho) else { return 0 };
    if meta.is_file() {
        return meta.len();
    }
    if !meta.is_dir() {
        return 0;
    }
    std::fs::read_dir(caminho).map(|it| it.flatten().map(|e| bytes_de(&e.path())).sum()).unwrap_or(0)
}

/// Quanto espaço os itens escolhidos da Lixeira libertam.
pub fn tamanho_lixeira_impl(estado: &EstadoApp, ids: &[String]) -> Result<u64, ErroDesktop> {
    let banco = estado.banco.lock().map_err(|_| banco_erro("Falha ao travar banco"))?;
    let lixeira = banco.ler_lixeira().map_err(banco_erro)?;
    let mut total = 0;
    for item in lixeira.itens.iter().filter(|i| ids.contains(&i.item_id)) {
        let Some(obra) = banco.ler_obra(&item.obra_id).map_err(banco_erro)? else { continue };
        let pasta = estado.dir_midia.join(&obra.id);
        if item.tipo == "obra" {
            total += bytes_de(&pasta) + serde_json::to_string(&obra).map(|j| j.len() as u64).unwrap_or(0);
        } else if let Some(foto) = obra.fotos.iter().find(|f| f.id == item.item_id) {
            // Se a obra inteira também foi escolhida, a foto já está contada na pasta.
            if !lixeira.itens.iter().any(|i| i.tipo == "obra" && i.obra_id == obra.id && ids.contains(&i.item_id)) {
                let nome_thumb = format!("{}.jpg", foto.id);
                total += bytes_de(&pasta.join(&foto.arquivo))
                    + bytes_de(&pasta.join("_thumbnails").join(&nome_thumb))
                    + bytes_de(&pasta.join("thumbs").join(&nome_thumb));
            }
        }
    }
    Ok(total)
}

/// Apaga de vez só os itens escolhidos, que têm de estar na Lixeira.
pub fn apagar_lixeira_impl(estado: &EstadoApp, ids: &[String], confirmacao: &str) -> Result<usize, ErroDesktop> {
    if confirmacao.trim() != "LIMPAR" {
        return Err(ErroDesktop::Validacao("Confirmação recusada: digite exatamente LIMPAR para apagar definitivamente.".into()));
    }
    let mut apagados = 0;
    {
        let banco = estado.banco.lock().map_err(|_| banco_erro("Falha ao travar banco"))?;
        let mut lixeira = banco.ler_lixeira().map_err(banco_erro)?;
        let escolhidos: Vec<_> = lixeira.itens.iter().filter(|i| ids.contains(&i.item_id)).cloned().collect();
        for item in escolhidos {
            if !lixeira.itens.iter().any(|i| i.item_id == item.item_id) {
                continue; // já saiu junto com a obra
            }
            let obra = banco.ler_obra(&item.obra_id).map_err(banco_erro)?;
            let pasta = estado.dir_midia.join(&item.obra_id);
            match obra {
                Some(obra) if item.tipo == "obra" && obra.excluido_em.is_some() => {
                    if !obra.so_planilha || obra.drive_pasta_id.is_some() {
                        banco
                            .enfileirar_exclusao_drive(
                                obra.drive_pasta_id.as_deref(),
                                Some(&obra.id),
                                &agora_utc_iso(),
                            )
                            .map_err(banco_erro)?;
                    }
                    for sql in [
                        "DELETE FROM obra_cache WHERE obra_id = ?1",
                        "DELETE FROM rascunho_edicao WHERE obra_id = ?1",
                        "DELETE FROM fila_envio WHERE obra_id = ?1",
                    ] {
                        banco.conexao().execute(sql, [&obra.id]).map_err(banco_erro)?;
                    }
                    if pasta.exists() {
                        std::fs::remove_dir_all(&pasta).map_err(|e| ErroDesktop::Midia(e.to_string()))?;
                    }
                    lixeira.itens.retain(|i| i.obra_id != obra.id);
                }
                Some(mut obra) if item.tipo == "foto" => {
                    if let Some(pos) = obra.fotos.iter().position(|f| f.id == item.item_id && f.excluido_em.is_some()) {
                        let foto = obra.fotos.remove(pos);
                        if foto.file_id.is_some() {
                            banco
                                .enfileirar_exclusao_drive(foto.file_id.as_deref(), None, &agora_utc_iso())
                                .map_err(banco_erro)?;
                        }
                        let _ = std::fs::remove_file(pasta.join(&foto.arquivo));
                        let nome_thumb = format!("{}.jpg", foto.id);
                        let _ = std::fs::remove_file(pasta.join("_thumbnails").join(&nome_thumb));
                        let _ = std::fs::remove_file(pasta.join("thumbs").join(&nome_thumb));
                        banco.salvar_obra(&obra, None).map_err(banco_erro)?;
                    }
                    lixeira.itens.retain(|i| i.item_id != item.item_id);
                }
                // Registo sem obra correspondente: só sai da lista.
                None => lixeira.itens.retain(|i| i.item_id != item.item_id),
                Some(_) => continue,
            }
            apagados += 1;
        }
        lixeira.atualizado_em = agora_utc_iso();
        banco.salvar_lixeira(&lixeira).map_err(banco_erro)?;
    }
    let _ = estado.reconstruir_indice_local()?;
    Ok(apagados)
}

#[derive(Serialize)]
pub struct UsoDisco {
    #[serde(rename = "media")]
    pub midia: u64,
    pub total: u64,
    #[serde(rename = "freeDisk")]
    pub disco_livre: u64,
    #[serde(rename = "totalDisk")]
    pub disco_total: u64,
}

#[cfg(windows)]
fn espaco_do_disco(caminho: &Path) -> (u64, u64) {
    use windows::{core::HSTRING, Win32::Storage::FileSystem::GetDiskFreeSpaceExW};
    let (mut livre, mut total) = (0u64, 0u64);
    // SAFETY: os ponteiros apontam para variáveis locais vivas durante a chamada.
    let _ = unsafe { GetDiskFreeSpaceExW(&HSTRING::from(caminho.as_os_str()), Some(&mut livre), Some(&mut total), None) };
    (livre, total)
}

#[cfg(not(windows))]
fn espaco_do_disco(_caminho: &Path) -> (u64, u64) {
    (0, 0)
}

pub fn uso_disco_impl(estado: &EstadoApp) -> UsoDisco {
    let raiz = Path::new(&estado.dir_dados);
    let midia = bytes_de(&estado.dir_midia);
    let mut total = bytes_de(raiz);
    if !estado.dir_midia.starts_with(raiz) {
        total += midia;
    }
    let (disco_livre, disco_total) = espaco_do_disco(raiz);
    UsoDisco { midia, total, disco_livre, disco_total }
}

#[tauri::command]
pub fn desarquivar_obra_cmd(estado: State<'_, EstadoApp>, obra_id: String) -> Result<(), String> {
    desarquivar_impl(&estado, &obra_id).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn arquivar_obra_cmd(estado: State<'_, EstadoApp>, obra_id: String) -> Result<(), String> {
    arquivar_impl(&estado, &obra_id).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn tamanho_lixeira_cmd(estado: State<'_, EstadoApp>, item_ids: Vec<String>) -> Result<u64, String> {
    tamanho_lixeira_impl(&estado, &item_ids).map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn apagar_lixeira_cmd(estado: State<'_, EstadoApp>, item_ids: Vec<String>, confirmacao_texto: String) -> Result<usize, String> {
    let removidos = apagar_lixeira_impl(&estado, &item_ids, &confirmacao_texto).map_err(|e| e.to_string())?;
    crate::google::processar_exclusoes_drive_se_conectado(&estado).await;
    Ok(removidos)
}

#[tauri::command(async)]
pub fn uso_disco_cmd(estado: State<'_, EstadoApp>) -> UsoDisco {
    uso_disco_impl(&estado)
}

#[cfg(test)]
mod testes {
    use super::*;
    use obra_core::model::TipoObra;
    use obra_core::rules::job::criar_obra;

    #[test]
    fn ciclo_desarquivar_e_apagar_de_vez() {
        let dir = tempfile::tempdir().unwrap();
        let estado = EstadoApp::abrir_em(dir.path(), false).unwrap();
        let antiga = |nome: &str, dias: i64| {
            let quando = (chrono::Utc::now() - chrono::Duration::days(dias)).to_rfc3339();
            criar_obra(nome, TipoObra::Obra, "pc", "a", &quando)
        };
        let (nova, mut sem_ciclo, arquivada, mut vencida) = (antiga("nova", 0), antiga("sem", 40), antiga("arq", 3), antiga("venc", 20));
        sem_ciclo.ciclo_em = None;
        vencida.drive_pasta_id = Some("drv-pasta-venc".into());
        for o in [&nova, &sem_ciclo, &arquivada, &vencida] {
            estado.banco.lock().unwrap().salvar_obra(o, None).unwrap();
        }
        std::fs::create_dir_all(estado.dir_midia.join(&vencida.id)).unwrap();
        std::fs::write(estado.dir_midia.join(&vencida.id).join("f.jpg"), [0u8; 5000]).unwrap();

        aplicar_ciclo(&estado).unwrap();
        let ler = |id: &str| estado.banco.lock().unwrap().ler_obra(id).unwrap();
        assert!(ler(&vencida.id).unwrap().excluido_em.is_some(), "vencida vai para a Lixeira");
        assert!(ler(&sem_ciclo.id).unwrap().excluido_em.is_none(), "obra antiga começa a contar agora");
        assert!(ler(&sem_ciclo.id).unwrap().ciclo_em.is_some());
        assert!(ler(&arquivada.id).unwrap().excluido_em.is_none());

        desarquivar_impl(&estado, &arquivada.id).unwrap();
        assert_eq!(etapa(&ler(&arquivada.id).unwrap().ciclo_em.unwrap(), &agora_utc_iso()), Etapa::Obras);
        assert!(desarquivar_impl(&estado, &vencida.id).is_err(), "da Lixeira só se restaura");

        let ids = vec![vencida.id.clone(), nova.id.clone()];
        assert!(tamanho_lixeira_impl(&estado, &ids).unwrap() >= 5000);
        assert!(apagar_lixeira_impl(&estado, &ids, "sim").is_err());
        assert!(ler(&vencida.id).is_some());
        assert_eq!(apagar_lixeira_impl(&estado, &ids, "LIMPAR").unwrap(), 1);
        assert!(ler(&vencida.id).is_none() && ler(&nova.id).is_some(), "só apaga o que está na Lixeira");
        assert!(!estado.dir_midia.join(&vencida.id).exists());
        assert!(uso_disco_impl(&estado).total > 0);

        let pend = estado.banco.lock().unwrap().listar_exclusoes_drive().unwrap();
        assert!(pend.iter().any(|p| p.drive_file_id.as_deref() == Some("drv-pasta-venc") && p.obra_id.as_deref() == Some(vencida.id.as_str())));
    }
}
