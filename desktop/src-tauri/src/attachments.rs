//! "Baixar todos os anexos": copia tudo o que a obra tem para a pasta do projeto escolhida, separado
//! em subpastas. A pasta que já existe é aproveitada e nenhum arquivo dela é sobrescrito.
use std::collections::{HashMap, HashSet};
use std::path::{Path, PathBuf};

use obra_core::model::{ContextoFoto, Obra};
use obra_core::rules::apartment_folder::{agrupa_apartamentos, pastas_dos_apartamentos};
use obra_core::rules::building::comparar_apartamentos;
use obra_core::rules::photo::{nome_base_foto, nomes_das_fotos};
use serde::Serialize;
use tauri::State;

use crate::commands::reconstruir_saida_foto;
use crate::state::{ErroDesktop, EstadoApp};

// Nomes pedidos pelo Giosepe para a pasta do projeto no PC (os do Drive são outros).
const FOTOS: &str = "FOTOS DE OBRA";
const EQUIPAMENTOS: &str = "EQUIPAMENTOS";
const ACESSO: &str = "ACESSO À OBRA";
const ENCOMENDA: &str = "ENCOMENDA";
const MEDIDAS: &str = "MEDIDAS";
const NOTAS: &str = "NOTAS";

#[derive(Debug, Default, PartialEq, Eq, Serialize)]
pub struct RespostaAnexos {
    #[serde(rename = "saved")]
    pub salvos: usize,
    /// Já estavam na pasta, iguais.
    #[serde(rename = "unchanged")]
    pub iguais: usize,
    /// Registrados na obra, mas sem o arquivo neste computador (ainda não desceram do Drive).
    #[serde(rename = "missing")]
    pub faltando: usize,
    /// Pastas de apartamento que a pessoa já tinha e foram aproveitadas.
    #[serde(rename = "foldersFound")]
    pub pastas_achadas: usize,
    #[serde(rename = "foldersCreated")]
    pub pastas_criadas: usize,
}

fn erro(e: impl ToString) -> ErroDesktop {
    ErroDesktop::Arquivo(e.to_string())
}

/// Subpasta com esse nome: a que já existe (com ou sem acento e maiúsculas) ou uma nova.
fn subpasta(raiz: &Path, nome: &str) -> Result<PathBuf, ErroDesktop> {
    let chave = |s: &str| s.trim().to_uppercase().replace('À', "A");
    let existente = std::fs::read_dir(raiz)
        .into_iter()
        .flatten()
        .flatten()
        .find(|e| e.path().is_dir() && e.file_name().to_str().is_some_and(|n| chave(n) == chave(nome)));
    let pasta = existente.map_or_else(|| raiz.join(nome), |e| e.path());
    std::fs::create_dir_all(&pasta).map_err(erro)?;
    Ok(pasta)
}

/// Nome sem pastas nem caracteres proibidos no Windows.
fn nome_seguro(nome: &str) -> String {
    let limpo: String = nome.chars().map(|c| if c.is_control() || "\\/:*?\"<>|".contains(c) { '-' } else { c }).collect();
    let limpo = limpo.trim().trim_matches('.').trim();
    if limpo.is_empty() { "anexo".into() } else { limpo.into() }
}

/// Grava sem sobrescrever: igual não se repete, diferente ganha " (2)", " (3)"…
/// Escreve num temporário e só depois dá o nome, para nunca ficar um arquivo pela metade.
fn guardar(pasta: &Path, nome: &str, dados: &[u8], r: &mut RespostaAnexos) -> Result<(), ErroDesktop> {
    let nome = nome_seguro(nome);
    let (raiz, ext) = match nome.rsplit_once('.') {
        Some((a, b)) if !a.is_empty() => (a.to_string(), format!(".{b}")),
        _ => (nome.clone(), String::new()),
    };
    let raiz: String = raiz.chars().take(120).collect();
    let mut n = 1;
    let alvo = loop {
        let alvo = pasta.join(if n == 1 { format!("{raiz}{ext}") } else { format!("{raiz} ({n}){ext}") });
        if !alvo.exists() {
            break alvo;
        }
        if alvo.metadata().is_ok_and(|m| m.len() == dados.len() as u64) && std::fs::read(&alvo).is_ok_and(|d| d == dados) {
            r.iguais += 1;
            return Ok(());
        }
        n += 1;
    };
    let temp = pasta.join(format!(".{}.tmp", obra_core::model::novo_id_v7()));
    let feito = std::fs::write(&temp, dados).and_then(|()| std::fs::rename(&temp, &alvo));
    if let Err(e) = feito {
        let _ = std::fs::remove_file(&temp);
        return Err(erro(e));
    }
    r.salvos += 1;
    Ok(())
}

/// `quais`: só estas pastas (nenhuma = todas).
fn baixar_uma(estado: &EstadoApp, obra: &Obra, raiz: &Path, quais: &[&str], r: &mut RespostaAnexos) -> Result<(), ErroDesktop> {
    let entra = |pasta: &str| quais.is_empty() || quais.contains(&pasta);
    let midia = estado.dir_midia.join(&obra.id);
    let nomes: HashMap<String, String> = nomes_das_fotos(obra);
    let base = |quando: &str| nome_base_foto(&obra.dados.nome.valor, &obra.dados.cliente.valor, quando);
    let de_equipamento: HashSet<&String> = obra.equipamentos.iter().filter(|e| e.excluido_em.is_none()).flat_map(|e| &e.fotos).collect();
    // `None` = o arquivo não está neste computador.
    let ler = |caminho: PathBuf| if caminho.is_file() { std::fs::read(caminho).map(Some).map_err(erro) } else { Ok(None) };

    for f in obra.fotos.iter().filter(|f| f.excluido_em.is_none()) {
        let pasta = match f.contexto {
            ContextoFoto::Equipamento => EQUIPAMENTOS,
            _ if de_equipamento.contains(&f.id) => EQUIPAMENTOS,
            ContextoFoto::AcessoObra => ACESSO,
            ContextoFoto::DesenhoTecnico | ContextoFoto::Rascunho => MEDIDAS,
            ContextoFoto::Nota => NOTAS,
            ContextoFoto::Obra | ContextoFoto::Fachada => FOTOS,
        };
        if !entra(pasta) {
            continue;
        }
        let Some(dados) = ler(midia.join(&f.arquivo))? else {
            r.faltando += 1;
            continue;
        };
        let (nome, bytes) = reconstruir_saida_foto(f, dados, &nomes)?;
        guardar(&subpasta(raiz, pasta)?, &nome, &bytes, r)?;
    }

    // Vídeos, PDFs, desenhos e gravações: (arquivo no app, pasta, nome de saída).
    let extensao = |a: &str| Path::new(a).extension().and_then(|e| e.to_str()).unwrap_or("bin").to_string();
    let mut outros: Vec<(PathBuf, &str, String)> = Vec::new();
    for v in obra.videos_acesso.iter().filter(|v| v.excluido_em.is_none()) {
        outros.push((midia.join(&v.arquivo), ACESSO, format!("{}.{}", base(&v.criado_em), extensao(&v.arquivo))));
    }
    for a in obra.anexos.iter().filter(|a| a.excluido_em.is_none()) {
        let pasta = match (a.tipo.as_deref(), a.equipamento_id.as_deref()) {
            (Some("project"), _) => ENCOMENDA,
            (_, Some(e)) if !e.is_empty() => EQUIPAMENTOS,
            _ => FOTOS,
        };
        let nome = if a.nome_original.trim().is_empty() { a.arquivo.clone() } else { a.nome_original.clone() };
        outros.push((midia.join("anexos").join(&a.arquivo), pasta, nome));
    }
    for n in obra.notas.iter().filter(|n| n.excluido_em.is_none()) {
        if let Some(d) = &n.desenho {
            outros.push((midia.join("desenhos").join(&d.png), NOTAS, format!("{}.png", base(&n.criada_em))));
        }
        if let Some(m) = &n.midia {
            outros.push((midia.join("notas").join(&m.arquivo), NOTAS, format!("{}.{}", base(&n.criada_em), extensao(&m.arquivo))));
        }
    }
    for (origem, pasta, nome) in outros.into_iter().filter(|(_, p, _)| entra(p)) {
        match ler(origem)? {
            Some(dados) => guardar(&subpasta(raiz, pasta)?, &nome, &dados, r)?,
            None => r.faltando += 1,
        }
    }
    Ok(())
}

/// Pastas que já existem no destino; dentro das que só agrupam (bloco, andar) olha também.
fn pastas_existentes(raiz: &Path, dentro: &[String], saida: &mut Vec<Vec<String>>) {
    let mut nomes: Vec<String> = std::fs::read_dir(raiz)
        .into_iter()
        .flatten()
        .flatten()
        .filter(|e| e.file_type().is_ok_and(|t| t.is_dir()))
        .filter_map(|e| e.file_name().into_string().ok())
        .filter(|n| !n.starts_with('.'))
        .collect();
    nomes.sort();
    for nome in nomes {
        let caminho: Vec<String> = dentro.iter().cloned().chain([nome.clone()]).collect();
        if caminho.len() < 4 && agrupa_apartamentos(&nome) {
            pastas_existentes(&raiz.join(&nome), &caminho, saida);
        }
        saida.push(caminho);
    }
}

pub fn baixar_anexos_impl(estado: &EstadoApp, obra_id: &str, destino: &Path) -> Result<RespostaAnexos, ErroDesktop> {
    if !destino.is_dir() {
        return Err(ErroDesktop::Validacao("Pasta de destino inválida.".into()));
    }
    let (obra, mut apartamentos) = {
        let banco = estado.banco.lock().map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        (obra, crate::building::apartamentos_de(&banco, obra_id)?)
    };
    let mut r = RespostaAnexos::default();
    let mut existentes = Vec::new();
    if obra.predio_id.is_some() || !apartamentos.is_empty() {
        pastas_existentes(destino, &[], &mut existentes);
    }
    if obra.predio_id.is_some() {
        // Um apartamento só: se a pasta escolhida é a do prédio e já tem a dele, vai para ela.
        let pasta = pastas_dos_apartamentos(std::slice::from_ref(&obra.dados.nome.valor), &existentes).remove(0);
        let raiz = if pasta.existia { pasta.caminho.iter().fold(destino.to_path_buf(), |p, n| p.join(n)) } else { destino.to_path_buf() };
        baixar_uma(estado, &obra, &raiz, &[], &mut r)?;
        r.pastas_achadas = usize::from(pasta.existia && r.salvos + r.iguais > 0);
        return Ok(r);
    }
    baixar_uma(estado, &obra, destino, &[], &mut r)?;

    // Prédio: cada apartamento na sua pasta, com as mesmas subpastas dentro.
    apartamentos.retain(|a| a.excluido_em.is_none());
    apartamentos.sort_by(|a, b| comparar_apartamentos(&a.dados.nome.valor, &b.dados.nome.valor));
    let nomes: Vec<String> = apartamentos.iter().map(|a| a.dados.nome.valor.clone()).collect();
    for (apto, pasta) in apartamentos.iter().zip(pastas_dos_apartamentos(&nomes, &existentes)) {
        let antes = r.salvos + r.iguais;
        baixar_uma(estado, apto, &pasta.caminho.iter().fold(destino.to_path_buf(), |p, n| p.join(n)), &[], &mut r)?;
        if r.salvos + r.iguais > antes {
            if pasta.existia { r.pastas_achadas += 1 } else { r.pastas_criadas += 1 }
        }
    }
    Ok(r)
}

#[tauri::command(async)]
pub fn baixar_anexos_cmd(estado: State<'_, EstadoApp>, obra_id: String, destino: String) -> Result<RespostaAnexos, String> {
    baixar_anexos_impl(&estado, &obra_id, Path::new(&destino)).map_err(|e| e.to_string())
}

#[cfg(test)]
mod testes {
    use super::*;
    use crate::building::adicionar_apartamentos_impl;
    use crate::commands::exportar_fotos_selecionadas_impl;
    use obra_core::model::{agora_utc_iso, TipoObra};
    use obra_core::rules::job::criar_obra;

    fn foto(id: &str, ctx: &str) -> serde_json::Value {
        serde_json::json!({ "id": id, "context": ctx, "file": format!("foto_{id}.jpg"), "sha256": "", "md5": "", "bytes": 1, "format": "jpg",
            "capturedAt": "2026-12-22T10:00:00.000Z", "updatedAt": "2026-12-22T10:00:00.000Z", "device": "a", "uploadStatus": "preparado" })
    }
    fn anexo(id: &str, nome: &str, tipo: Option<&str>, equip: Option<&str>) -> serde_json::Value {
        serde_json::json!({ "id": id, "file": format!("{id}.pdf"), "originalName": nome, "sha256": "", "bytes": 1, "createdAt": "", "updatedAt": "", "kind": tipo, "applianceId": equip })
    }
    /// Põe na obra as fotos e PDFs dados e grava os arquivos (menos os que começam por "falta").
    fn encher(estado: &EstadoApp, id: &str, fotos: &[(&str, &str)], pdfs: Vec<serde_json::Value>) {
        let mut o = estado.banco.lock().unwrap().ler_obra(id).unwrap().unwrap();
        o.fotos = fotos.iter().map(|(i, c)| serde_json::from_value(foto(i, c)).unwrap()).collect();
        o.anexos = pdfs.into_iter().map(|p| serde_json::from_value(p).unwrap()).collect();
        let dir = estado.dir_midia.join(id);
        std::fs::create_dir_all(dir.join("anexos")).unwrap();
        for f in o.fotos.iter().filter(|f| !f.id.starts_with("falta")) {
            std::fs::write(dir.join(&f.arquivo), format!("foto {}", f.id)).unwrap();
        }
        for a in &o.anexos {
            std::fs::write(dir.join("anexos").join(&a.arquivo), format!("pdf {}", a.id)).unwrap();
        }
        estado.banco.lock().unwrap().salvar_obra(&o, None).unwrap();
    }
    fn arquivos(p: &Path) -> Vec<String> {
        let mut v: Vec<String> = std::fs::read_dir(p).map(|d| d.flatten().map(|e| e.file_name().to_string_lossy().into_owned()).collect()).unwrap_or_default();
        v.sort();
        v
    }

    #[test]
    fn separa_em_pastas_sem_sobrescrever_nada() {
        let dir = tempfile::tempdir().unwrap();
        let estado = EstadoApp::abrir_em(dir.path(), false).unwrap();
        let obra = criar_obra("CASA", TipoObra::Obra, "pc", "a", &agora_utc_iso());
        estado.banco.lock().unwrap().salvar_obra(&obra, None).unwrap();
        encher(
            &estado,
            &obra.id,
            &[("f1", "job"), ("f2", "job"), ("e", "appliance"), ("a", "access"), ("m", "technical_drawing"), ("n", "note"), ("falta1", "job")],
            vec![anexo("p1", "Planta.pdf", Some("project"), None), anexo("p2", "Placa.pdf", None, Some("eq")), anexo("p3", "../../fora:da.pdf", None, None)],
        );
        let destino = dir.path().join("projeto");
        assert!(baixar_anexos_impl(&estado, &obra.id, &destino).is_err(), "pasta que não existe é recusada");
        // Pastas e arquivos que a pessoa já tinha.
        std::fs::create_dir_all(destino.join("Acesso a Obra")).unwrap();
        std::fs::create_dir_all(destino.join("ENCOMENDA")).unwrap();
        std::fs::write(destino.join("ENCOMENDA").join("Planta.pdf"), "da pessoa").unwrap();

        let r = baixar_anexos_impl(&estado, &obra.id, &destino).unwrap();
        assert_eq!(r, RespostaAnexos { salvos: 9, iguais: 0, faltando: 1, ..Default::default() });
        assert_eq!(arquivos(&destino), ["Acesso a Obra", "ENCOMENDA", "EQUIPAMENTOS", "FOTOS DE OBRA", "MEDIDAS", "NOTAS"]);
        assert_eq!(arquivos(&destino.join("ENCOMENDA")), ["Planta (2).pdf", "Planta.pdf"]);
        assert_eq!(std::fs::read_to_string(destino.join("ENCOMENDA").join("Planta.pdf")).unwrap(), "da pessoa");
        assert_eq!(arquivos(&destino.join("EQUIPAMENTOS")).len(), 2);
        assert_eq!(arquivos(&destino.join("Acesso a Obra")).len(), 1);
        assert_eq!(arquivos(&destino.join("MEDIDAS")).len(), 1);
        assert_eq!(arquivos(&destino.join("FOTOS DE OBRA")).len(), 3);
        assert!(!dir.path().join("fora-da.pdf").exists(), "nome malicioso não sai da pasta");

        // De novo: nada se repete.
        assert_eq!(baixar_anexos_impl(&estado, &obra.id, &destino).unwrap(), RespostaAnexos { salvos: 0, iguais: 9, faltando: 1, ..Default::default() });
        assert!(baixar_anexos_impl(&estado, "nao-existe", &destino).is_err());
    }

    #[test]
    fn predio_separa_por_apartamento_e_a_galeria_exporta_de_varios() {
        let dir = tempfile::tempdir().unwrap();
        let estado = EstadoApp::abrir_em(dir.path(), false).unwrap();
        let predio = criar_obra("PREDIO", TipoObra::Predio, "pc", "a", &agora_utc_iso());
        estado.banco.lock().unwrap().salvar_obra(&predio, None).unwrap();
        let v = adicionar_apartamentos_impl(&estado, &predio.id, &["R/C".into(), "1A".into(), "2A".into()]).unwrap();
        encher(&estado, &predio.id, &[("p", "job")], vec![]);
        for (o, f) in [(&v[1], "x"), (&v[2], "y")] {
            encher(&estado, &o.id, &[(f, "job")], vec![]);
        }
        let destino = dir.path().join("projeto");
        std::fs::create_dir_all(&destino).unwrap();
        // A pasta do 1A já existia, com outro jeito de escrever e um arquivo da pessoa.
        std::fs::create_dir_all(destino.join("Apto 1-a").join("Fotos de Obra")).unwrap();
        std::fs::write(destino.join("Apto 1-a").join("meu.txt"), "da pessoa").unwrap();
        let r = baixar_anexos_impl(&estado, &predio.id, &destino).unwrap();
        assert_eq!((r.salvos, r.pastas_achadas, r.pastas_criadas), (3, 1, 1));
        assert_eq!(arquivos(&destino), ["Apto 1-a", "FOTOS DE OBRA", "RC"], "apartamento sem anexos não cria pasta");
        assert_eq!(arquivos(&destino.join("Apto 1-a")), ["Fotos de Obra", "meu.txt"]);
        assert_eq!(arquivos(&destino.join("RC").join("FOTOS DE OBRA")).len(), 1);
        // De novo: a pasta criada é reconhecida e nada se repete.
        let r = baixar_anexos_impl(&estado, &predio.id, &destino).unwrap();
        assert_eq!((r.salvos, r.iguais, r.pastas_achadas, r.pastas_criadas), (0, 3, 2, 0));
        // Só o 1A, escolhendo a pasta do prédio: vai para a dele; noutra pasta, direto nela.
        assert_eq!(baixar_anexos_impl(&estado, &v[2].id, &destino).unwrap().iguais, 1);
        let outra = dir.path().join("so-1a");
        std::fs::create_dir_all(&outra).unwrap();
        baixar_anexos_impl(&estado, &v[2].id, &outra).unwrap();
        assert_eq!(arquivos(&outra), ["FOTOS DE OBRA"]);

        // Galeria do prédio: um ZIP só com fotos do prédio e de dois apartamentos.
        let zip = dir.path().join("t.zip");
        let ids: Vec<String> = ["p", "x", "y"].map(String::from).to_vec();
        assert_eq!(exportar_fotos_selecionadas_impl(&estado, &predio.id, &ids, &zip, true).unwrap(), 3);
        // Sem escolha, só as do próprio prédio.
        assert_eq!(exportar_fotos_selecionadas_impl(&estado, &predio.id, &[], &zip, true).unwrap(), 1);
    }
}

// ---------- Enviar pelo WhatsApp ----------

/// Muitos arquivos de uma vez travam o WhatsApp (o mesmo número da tela, em data/jobSend.ts).
const POR_PARTE: usize = 30;

#[derive(Debug, Default, PartialEq, Eq, Serialize)]
pub struct RespostaEnvio {
    #[serde(rename = "files")]
    pub arquivos: usize,
    #[serde(rename = "missing")]
    pub faltando: usize,
}

/// Cópias dos arquivos de um passo do envio, numa pasta temporária; `parte` começa em 0.
pub fn arquivos_do_envio(estado: &EstadoApp, obra_id: &str, passo: &str, parte: usize) -> Result<(Vec<PathBuf>, usize), ErroDesktop> {
    let quais: &[&str] = match passo {
        "desenho" => &[MEDIDAS],
        "equipamentos" => &[EQUIPAMENTOS],
        "fotos" => &[FOTOS, NOTAS, ENCOMENDA],
        "acesso" => &[ACESSO],
        _ => return Err(ErroDesktop::Validacao("Passo de envio inválido.".into())),
    };
    let obras = {
        let banco = estado.banco.lock().map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        let mut aptos = if obra.predio_id.is_some() { Vec::new() } else { crate::building::apartamentos_de(&banco, obra_id)? };
        aptos.retain(|a| a.excluido_em.is_none());
        aptos.sort_by(|a, b| comparar_apartamentos(&a.dados.nome.valor, &b.dados.nome.valor));
        std::iter::once(obra).chain(aptos).collect::<Vec<_>>()
    };
    let raiz = std::env::temp_dir().join("obra-no-bolso-envio");
    // As cópias de ontem já não servem; as de hoje ficam, porque podem ainda não ter sido coladas.
    for velha in std::fs::read_dir(&raiz).into_iter().flatten().flatten() {
        let antiga = velha.metadata().and_then(|m| m.modified()).ok().and_then(|m| m.elapsed().ok());
        if antiga.is_some_and(|d| d.as_secs() > 24 * 60 * 60) {
            let _ = std::fs::remove_dir_all(velha.path());
        }
    }
    let destino = raiz.join(obra_core::model::novo_id_v7());
    std::fs::create_dir_all(&destino).map_err(erro)?;
    let mut r = RespostaAnexos::default();
    let mut todos = Vec::new();
    for (i, obra) in obras.iter().enumerate() {
        let pasta = destino.join(i.to_string());
        std::fs::create_dir_all(&pasta).map_err(erro)?;
        baixar_uma(estado, obra, &pasta, quais, &mut r)?;
        let mut achados: Vec<PathBuf> = std::fs::read_dir(&pasta)
            .map_err(erro)?
            .flatten()
            .flat_map(|sub| std::fs::read_dir(sub.path()).into_iter().flatten().flatten())
            .map(|a| a.path())
            .collect();
        achados.sort();
        todos.extend(achados);
    }
    Ok((todos.into_iter().skip(parte.saturating_mul(POR_PARTE)).take(POR_PARTE).collect(), r.faltando))
}

/// Endereço que abre o WhatsApp com a mensagem escrita; quem escolhe o contato e envia é a pessoa.
pub fn endereco_whatsapp(texto: &str, instalado: bool) -> String {
    let codificado: String = texto
        .chars()
        .take(3000)
        .collect::<String>()
        .bytes()
        .map(|b| if b.is_ascii_alphanumeric() || b"-_.~".contains(&b) { (b as char).to_string() } else { format!("%{b:02X}") })
        .collect();
    let base = if instalado { "whatsapp://send" } else { "https://web.whatsapp.com/send" };
    if codificado.is_empty() { base.into() } else { format!("{base}?text={codificado}") }
}

/// Fora da thread da janela: copiar os arquivos e carregar o PowerShell demoram.
#[tauri::command(async)]
pub fn enviar_whatsapp_cmd(estado: State<'_, EstadoApp>, obra_id: String, passo: String, parte: usize, texto: String) -> Result<RespostaEnvio, String> {
    let (arquivos, faltando) = arquivos_do_envio(&estado, &obra_id, &passo, parte).map_err(|e| e.to_string())?;
    if arquivos.is_empty() && texto.trim().is_empty() {
        return Err("Os arquivos ainda não estão neste PC. Aguarde a sincronização.".into());
    }
    #[cfg(target_os = "windows")]
    let instalado = {
        use crate::commands::powershell_oculto;
        if !arquivos.is_empty() {
            let lista = arquivos.iter().map(|a| a.to_string_lossy()).collect::<Vec<_>>().join("\n");
            let script = "Add-Type -AssemblyName System.Windows.Forms; $sc = New-Object System.Collections.Specialized.StringCollection; $env:OBRA_ENVIO -split \"`n\" | ForEach-Object { $null = $sc.Add($_) }; [System.Windows.Forms.Clipboard]::SetFileDropList($sc)";
            if !powershell_oculto(script, true, &[("OBRA_ENVIO", std::ffi::OsStr::new(&lista))]).map_err(|e| e.to_string())? {
                return Err("Não foi possível copiar os arquivos.".into());
            }
        }
        powershell_oculto("if (-not (Test-Path 'Registry::HKEY_CLASSES_ROOT\\whatsapp')) { exit 1 }", false, &[]).unwrap_or(false)
    };
    #[cfg(not(target_os = "windows"))]
    let instalado = false;
    open::that_detached(endereco_whatsapp(texto.trim(), instalado)).map_err(|e| format!("Não foi possível abrir o WhatsApp: {e}"))?;
    Ok(RespostaEnvio { arquivos: arquivos.len(), faltando })
}
