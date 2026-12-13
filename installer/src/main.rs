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
    let dir_destino = PathBuf::from(destino.trim());
    if destino.trim().is_empty() {
        return Err("Informe uma pasta de instalação válida.".into());
    }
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

    for i in 0..total {
        let mut entry = archive
            .by_index(i)
            .map_err(|e| format!("Erro ao ler pacote: {e}"))?;
        let Some(nome_seguro) = entry.enclosed_name().map(|p| p.to_path_buf()) else {
            continue;
        };
        let saida = dir_destino.join(&nome_seguro);
        if entry.is_dir() {
            fs::create_dir_all(&saida).map_err(|e| e.to_string())?;
        } else {
            if let Some(pai) = saida.parent() {
                fs::create_dir_all(pai).map_err(|e| e.to_string())?;
            }
            let mut out = File::create(&saida).map_err(|e| e.to_string())?;
            std::io::copy(&mut entry, &mut out).map_err(|e| e.to_string())?;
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

    // Remove marcador portátil se veio no zip, pois instalação fixa usa %LOCALAPPDATA%\ObraNoBolso
    let marcador_portatil = dir_destino.join(".portable");
    if marcador_portatil.exists() {
        let _ = fs::remove_file(&marcador_portatil);
    }

    let exe_path = dir_destino.join("obra-no-bolso-desktop.exe");
    let desinst_path = dir_destino.join("desinstalar.cmd");
    let script_desinst = format!(
        "@echo off\r\nreg delete \"HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\ObraNoBolso\" /f >nul 2>&1\r\nrd /s /q \"{}\"\r\n",
        dir_destino.display()
    );
    fs::write(&desinst_path, script_desinst).map_err(|e| e.to_string())?;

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

fn registrar_desinstalador(dir: &Path, exe: &Path, desinst: &Path) {
    let chave = r"HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\ObraNoBolso";
    let versao = env!("CARGO_PKG_VERSION");
    let pares = [
        ("DisplayName", "Obra no Bolso (BETA)"),
        ("DisplayVersion", versao),
        ("Publisher", "Giosepe Luiz dos Santos"),
        ("InstallLocation", &dir.to_string_lossy()),
        ("DisplayIcon", &exe.to_string_lossy()),
        ("UninstallString", &desinst.to_string_lossy()),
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
