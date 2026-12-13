#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use std::fs::{self, File};
use std::io::Cursor;
use std::path::{Path, PathBuf};
use tauri::Emitter;
use zip::ZipArchive;

static PAYLOAD_ZIP: &[u8] = include_bytes!("../payload/app.zip");

#[derive(Clone, serde::Serialize)]
#[serde(rename_all = "camelCase")]
struct InfoInstalador {
    versao: String,
    pasta_padrao: String,
}

#[derive(Clone, serde::Serialize)]
#[serde(rename_all = "camelCase")]
struct ProgressoInstalacao {
    porcentagem: u8,
    etapa: String,
}

#[tauri::command]
fn obter_info_instalador() -> InfoInstalador {
    let base = directories::BaseDirs::new()
        .map(|b| b.data_local_dir().join("Programs").join("ObraNoBolso"))
        .unwrap_or_else(|| PathBuf::from(r"C:\ObraNoBolso"));
    InfoInstalador {
        versao: env!("CARGO_PKG_VERSION").to_string(),
        pasta_padrao: base.to_string_lossy().to_string(),
    }
}

#[tauri::command]
fn executar_instalacao(
    window: tauri::Window,
    destino: String,
    atalho_desktop: bool,
) -> Result<String, String> {
    let dir_destino = resolver_destino(&destino)?;
    fs::create_dir_all(&dir_destino).map_err(|e| format!("Falha ao criar pasta: {e}"))?;

    let _ = window.emit(
        "progresso",
        ProgressoInstalacao {
            porcentagem: 10,
            etapa: "Preparando arquivos…".into(),
        },
    );

    let reader = Cursor::new(PAYLOAD_ZIP);
    let mut archive = ZipArchive::new(reader).map_err(|e| format!("Pacote inválido: {e}"))?;
    let total = archive.len().max(1);

    // Só o que for gravado aqui poderá ser apagado pelo desinstalador.
    let mut arquivos: Vec<PathBuf> = Vec::new();

    for i in 0..total {
        let mut entry = archive
            .by_index(i)
            .map_err(|e| format!("Erro ao ler pacote: {e}"))?;
        let Some(nome_seguro) = entry.enclosed_name().map(|p| p.to_path_buf()) else {
            continue;
        };
        // O marcador de modo portátil não pertence à instalação fixa.
        if nome_seguro == Path::new(".portable") {
            continue;
        }
        let saida = dir_destino.join(&nome_seguro);
        if entry.is_dir() {
            fs::create_dir_all(&saida).map_err(|e| e.to_string())?;
        } else {
            if let Some(pai) = saida.parent() {
                fs::create_dir_all(pai).map_err(|e| e.to_string())?;
            }
            let mut out = File::create(&saida).map_err(|e| e.to_string())?;
            std::io::copy(&mut entry, &mut out).map_err(|e| e.to_string())?;
            arquivos.push(nome_seguro.clone());
        }
        let pct = 15 + (((i + 1) * 65) / total) as u8;
        let _ = window.emit(
            "progresso",
            ProgressoInstalacao {
                porcentagem: pct.min(85),
                etapa: format!("Copiando {}", nome_seguro.display()),
            },
        );
    }

    let exe_path = dir_destino.join("obra-no-bolso-desktop.exe");
    let desinst_path = dir_destino.join("desinstalar.cmd");
    let script = script_desinstalacao(&arquivos, true);
    fs::write(&desinst_path, script).map_err(|e| e.to_string())?;

    let _ = window.emit(
        "progresso",
        ProgressoInstalacao {
            porcentagem: 90,
            etapa: "Criando atalhos e registro…".into(),
        },
    );

    registrar_desinstalador(&dir_destino, &exe_path, &desinst_path);
    criar_atalho_windows(&exe_path, &dir_destino, atalho_desktop);

    let _ = window.emit(
        "progresso",
        ProgressoInstalacao {
            porcentagem: 100,
            etapa: "Instalação concluída!".into(),
        },
    );

    Ok(exe_path.to_string_lossy().to_string())
}

/// Abre o seletor nativo de pastas do Windows (FolderBrowserDialog) e devolve o caminho escolhido.
#[tauri::command]
fn escolher_pasta_instalacao(inicial: String) -> Result<Option<String>, String> {
    let ps = "
Add-Type -AssemblyName System.Windows.Forms;
$d = New-Object System.Windows.Forms.FolderBrowserDialog;
$d.Description = 'Escolha a pasta onde o Obra no Bolso será instalado';
$d.ShowNewFolderButton = $true;
if ($env:OBRA_INICIAL -and (Test-Path $env:OBRA_INICIAL)) { $d.SelectedPath = $env:OBRA_INICIAL }
if ($d.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK) { [Console]::Out.Write($d.SelectedPath) }
";
    let saida = std::process::Command::new("powershell")
        .args(["-NoProfile", "-NonInteractive", "-STA", "-Command", ps])
        .env("OBRA_INICIAL", &inicial)
        .output()
        .map_err(|e| format!("Não foi possível abrir o seletor de pastas: {e}"))?;
    let texto = String::from_utf8_lossy(&saida.stdout).trim().to_string();
    if texto.is_empty() {
        Ok(None)
    } else {
        Ok(Some(texto))
    }
}

#[tauri::command]
fn abrir_aplicativo_instalado(exe_path: String) -> Result<(), String> {
    let p = PathBuf::from(&exe_path);
    if !p.exists() {
        return Err("Executável não encontrado.".into());
    }
    open::that_detached(p).map_err(|e| e.to_string())
}

/// Decide onde instalar. Exige caminho completo e, se a pasta escolhida já tiver
/// arquivos que não são do app (ou for a raiz de um disco), usa a subpasta `ObraNoBolso`.
fn resolver_destino(destino: &str) -> Result<PathBuf, String> {
    let dir = PathBuf::from(destino.trim());
    if !dir.is_absolute() {
        return Err("Informe o caminho completo da pasta de instalação.".into());
    }
    let instalacao_anterior = dir.join("obra-no-bolso-desktop.exe").is_file()
        && dir.join("desinstalar.cmd").is_file();
    let ocupada = fs::read_dir(&dir)
        .map(|mut itens| itens.next().is_some())
        .unwrap_or(false);
    if dir.parent().is_none() || (ocupada && !instalacao_anterior) {
        return Ok(dir.join("ObraNoBolso"));
    }
    Ok(dir)
}

/// Gera o desinstalador. Apaga somente os arquivos instalados, um a um, e remove
/// pastas apenas se ficarem vazias: nunca usa exclusão recursiva.
/// Os caminhos são relativos a `%~dp0`, para não depender de acentos no caminho.
/// `limpar_sistema` também remove os atalhos e o registro no Windows.
fn script_desinstalacao(arquivos: &[PathBuf], limpar_sistema: bool) -> String {
    let mut linhas = vec!["@echo off".to_string(), "cd /d \"%TEMP%\"".to_string()];
    if limpar_sistema {
        linhas.push(
            r#"reg delete "HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ObraNoBolso" /f >nul 2>&1"#
                .to_string(),
        );
        linhas.push(
            r#"powershell -NoProfile -NonInteractive -Command "foreach ($p in 'Programs','DesktopDirectory') { Remove-Item -LiteralPath (Join-Path ([Environment]::GetFolderPath($p)) 'Obra no Bolso.lnk') -ErrorAction SilentlyContinue }""#
                .to_string(),
        );
    }
    let mut pastas: Vec<String> = Vec::new();
    for arquivo in arquivos {
        let relativo = arquivo.to_string_lossy().replace('/', "\\").replace('%', "%%");
        linhas.push(format!("del /f /q \"%~dp0{relativo}\" >nul 2>&1"));
        let mut pai = arquivo.parent();
        while let Some(p) = pai.filter(|p| !p.as_os_str().is_empty()) {
            let nome = p.to_string_lossy().replace('/', "\\").replace('%', "%%");
            if !pastas.contains(&nome) {
                pastas.push(nome);
            }
            pai = p.parent();
        }
    }
    // Mais fundas primeiro, para que as de cima possam ficar vazias.
    pastas.sort_by_key(|p| std::cmp::Reverse(p.matches('\\').count()));
    for pasta in pastas {
        linhas.push(format!("rmdir \"%~dp0{pasta}\" >nul 2>&1"));
    }
    // O próprio script sai por último; a pasta só cai se não sobrar nada do usuário.
    linhas.push("(goto) 2>nul & del /f /q \"%~f0\" & rmdir \"%~dp0.\" >nul 2>&1".to_string());
    linhas.join("\r\n") + "\r\n"
}

fn registrar_desinstalador(dir: &Path, exe: &Path, desinst: &Path) {
    let chave = r"HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ObraNoBolso";
    let versao = env!("CARGO_PKG_VERSION");
    let pares = [
        ("DisplayName", "Obra no Bolso (BETA)"),
        ("DisplayVersion", versao),
        ("Publisher", "Giosepe Luiz dos Santos"),
        ("InstallLocation", &dir.to_string_lossy()),
        ("DisplayIcon", &exe.to_string_lossy()),
        ("UninstallString", &format!("\"{}\"", desinst.display())),
    ];
    for (nome, valor) in pares {
        let _ = std::process::Command::new("reg")
            .args(["add", chave, "/v", nome, "/t", "REG_SZ", "/d", valor, "/f"])
            .output();
    }
}

fn criar_atalho_windows(exe: &Path, dir: &Path, desktop: bool) {
    let ps = "
$ws = New-Object -ComObject WScript.Shell;
$start = [Environment]::GetFolderPath('Programs');
$lnk1 = $ws.CreateShortcut((Join-Path $start 'Obra no Bolso.lnk'));
$lnk1.TargetPath = $env:OBRA_EXE;
$lnk1.WorkingDirectory = $env:OBRA_DIR;
$lnk1.Save();
if ($env:OBRA_DESK -eq '1') {
  $d = [Environment]::GetFolderPath('DesktopDirectory');
  $lnk2 = $ws.CreateShortcut((Join-Path $d 'Obra no Bolso.lnk'));
  $lnk2.TargetPath = $env:OBRA_EXE;
  $lnk2.WorkingDirectory = $env:OBRA_DIR;
  $lnk2.Save();
}
";
    let _ = std::process::Command::new("powershell")
        .args(["-NoProfile", "-NonInteractive", "-Command", ps])
        .env("OBRA_EXE", exe)
        .env("OBRA_DIR", dir)
        .env("OBRA_DESK", if desktop { "1" } else { "0" })
        .output();
}

fn main() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![
            obter_info_instalador,
            executar_instalacao,
            escolher_pasta_instalacao,
            abrir_aplicativo_instalado,
        ])
        .run(tauri::generate_context!())
        .expect("Erro ao iniciar instalador do Obra no Bolso");
}

#[cfg(test)]
mod testes {
    use super::*;

    /// Impede publicar um instalador com o pacote interno cortado ou corrompido.
    #[test]
    fn pacote_interno_esta_integro() {
        let mut zip = zip::ZipArchive::new(std::io::Cursor::new(PAYLOAD_ZIP)).expect("pacote inválido");
        let mut nomes = Vec::new();
        for i in 0..zip.len() {
            let mut entrada = zip.by_index(i).unwrap();
            // Ler até ao fim confere o CRC de cada arquivo.
            std::io::copy(&mut entrada, &mut std::io::sink()).unwrap();
            nomes.push(entrada.name().to_string());
        }
        assert!(nomes.iter().any(|n| n == "obra-no-bolso-desktop.exe"), "{nomes:?}");
    }

    /// Pasta temporária exclusiva do teste, com acento e espaço de propósito.
    fn pasta_teste(nome: &str) -> PathBuf {
        let p = std::env::temp_dir().join(format!("obra instalação {nome} {}", std::process::id()));
        let _ = fs::remove_dir_all(&p);
        fs::create_dir_all(&p).unwrap();
        p
    }

    #[test]
    fn destino_recusa_vazio_e_relativo() {
        for ruim in ["", "   ", "pasta", r"..\x", r"%LOCALAPPDATA%\Programs"] {
            assert!(resolver_destino(ruim).is_err(), "aceitou {ruim:?}");
        }
    }

    #[test]
    fn destino_protege_pasta_com_arquivos_e_raiz_do_disco() {
        let p = pasta_teste("destino");
        assert_eq!(resolver_destino(p.to_str().unwrap()).unwrap(), p);
        fs::write(p.join("meu.txt"), "x").unwrap();
        assert_eq!(resolver_destino(p.to_str().unwrap()).unwrap(), p.join("ObraNoBolso"));
        assert_eq!(resolver_destino(r"C:\").unwrap(), PathBuf::from(r"C:\ObraNoBolso"));
        // Atualização por cima de uma instalação anterior mantém a mesma pasta.
        fs::write(p.join("obra-no-bolso-desktop.exe"), "x").unwrap();
        fs::write(p.join("desinstalar.cmd"), "x").unwrap();
        assert_eq!(resolver_destino(p.to_str().unwrap()).unwrap(), p);
        fs::remove_dir_all(&p).unwrap();
    }

    #[test]
    fn desinstalador_apaga_so_o_que_instalou() {
        let p = pasta_teste("remove");
        let arquivos: Vec<PathBuf> = ["app.exe", "LICENSE", "docs/a/b.txt"].iter().map(PathBuf::from).collect();
        for a in &arquivos {
            fs::create_dir_all(p.join(a).parent().unwrap()).unwrap();
            fs::write(p.join(a), "x").unwrap();
        }
        fs::write(p.join("foto do usuário.jpg"), "x").unwrap();
        fs::write(p.join("desinstalar.cmd"), script_desinstalacao(&arquivos, false)).unwrap();
        std::process::Command::new("cmd").arg("/c").arg(p.join("desinstalar.cmd")).output().unwrap();
        assert!(p.join("foto do usuário.jpg").is_file(), "apagou arquivo do usuário");
        for a in &arquivos {
            assert!(!p.join(a).exists(), "sobrou {a:?}");
        }
        assert!(!p.join("docs").exists() && !p.join("desinstalar.cmd").exists());
        fs::remove_dir_all(&p).unwrap();
    }

    #[test]
    fn desinstalador_remove_a_pasta_vazia() {
        let p = pasta_teste("vazia");
        fs::write(p.join("app.exe"), "x").unwrap();
        fs::write(p.join("desinstalar.cmd"), script_desinstalacao(&[PathBuf::from("app.exe")], false)).unwrap();
        std::process::Command::new("cmd").arg("/c").arg(p.join("desinstalar.cmd")).output().unwrap();
        assert!(!p.exists());
    }

    #[test]
    fn desinstalador_nunca_usa_exclusao_recursiva() {
        let s = script_desinstalacao(&[PathBuf::from("a/b.txt")], true);
        assert!(!s.to_lowercase().contains("/s ") && !s.contains("-Recurse"));
    }
}
