//! Digitalização direta de documentos pelo scanner físico no Windows via WIA (`WIA.DeviceManager`),
//! inspirada em `project-scanner`: detecção de dispositivos, parâmetros de tamanho/DPI/área e
//! transferência direta sem depender de caixas modais ocultas do Windows.

use base64::{engine::general_purpose::STANDARD as BASE64, Engine as _};
use obra_core::model::novo_id_v7;
use serde::{Deserialize, Serialize};
use tauri::State;

use crate::state::{ErroDesktop, EstadoApp};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct ScannerInfo {
    pub id: String,
    #[serde(rename = "name", alias = "nome")]
    pub nome: String,
}

#[derive(Debug, Clone, Deserialize)]
pub struct CapturaScannerInput {
    #[serde(rename = "deviceId")]
    pub device_id: String,
    pub dpi: u32,
    #[serde(rename = "widthCm", alias = "larguraCm")]
    pub largura_cm: f64,
    #[serde(rename = "heightCm", alias = "alturaCm")]
    pub altura_cm: f64,
    #[serde(rename = "optimize", alias = "otimizar")]
    pub otimizar: bool,
}

#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
pub struct ResultadoCapturaScanner {
    #[serde(rename = "dataUrl")]
    pub data_url: String,
    #[serde(rename = "width")]
    pub largura: u32,
    #[serde(rename = "height")]
    pub altura: u32,
    pub dpi: u32,
}

pub fn mapear_erro_wia_hresult(hex: &str, mensagem_fallback: &str) -> String {
    match hex.trim().to_ascii_uppercase().as_str() {
        "0X80210006" => "O scanner está ocupado. Aguarde e tente de novo.".into(),
        "0X80210005" => "O scanner está desligado ou desconectado.".into(),
        "0X80210001" => "Erro geral ao comunicar com o scanner.".into(),
        "0X8021000C" => "O scanner está em modo de aviso (tampa aberta?).".into(),
        "0X80210015" => "Nenhum scanner encontrado.".into(),
        "0X80210064" => "Digitalização cancelada.".into(),
        "0X80210009" => "O scanner está ocupado por outro programa.".into(),
        _ => {
            let limpo = mensagem_fallback.trim();
            if limpo.is_empty() {
                format!("Erro do scanner (código {hex}).")
            } else {
                format!("Falha no scanner ({hex}): {limpo}")
            }
        }
    }
}

#[cfg(target_os = "windows")]
const SCRIPT_LISTAR_SCANNERS: &str = r#"
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$dm = New-Object -ComObject WIA.DeviceManager
$lista = @()
foreach ($info in $dm.DeviceInfos) {
    if ([int]$info.Type -ne 1) { continue }
    $nome = 'Scanner'
    foreach ($p in $info.Properties) {
        if ([string]$p.Name -eq 'Name') {
            $v = [string]$p.Value
            if (-not [string]::IsNullOrWhiteSpace($v)) { $nome = $v }
            break
        }
    }
    $lista += [PSCustomObject]@{ id = [string]$info.DeviceID; nome = $nome }
}
if ($lista.Count -eq 0) {
    Write-Output '[]'
} elseif ($lista.Count -eq 1) {
    Write-Output ('[' + ($lista[0] | ConvertTo-Json -Compress) + ']')
} else {
    Write-Output ($lista | ConvertTo-Json -Compress)
}
"#;

#[cfg(target_os = "windows")]
const SCRIPT_CAPTURAR_WIA: &str = r#"
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.Drawing

function Find-Prop($props, [int]$propId) {
    foreach ($p in $props) {
        if ([int]$p.PropertyID -eq $propId) { return $p }
    }
    return $null
}

function Set-Prop($props, [int]$propId, $val) {
    $p = Find-Prop $props $propId
    if ($null -eq $p) { return }
    try { $p.Value = $val; return } catch {}
}

function Limit-Prop($props, [int]$propId, [int]$val) {
    $p = Find-Prop $props $propId
    if ($null -eq $p) { return }
    $v = $val
    try {
        $max = [int]$p.SubTypeMax
        if ($max -gt 0 -and $v -gt $max) { $v = $max }
    } catch {}
    Set-Prop $props $propId $v
}

function Max-Prop($props, [int]$propId) {
    $p = Find-Prop $props $propId
    if ($null -eq $p) { return }
    try {
        $max = $p.SubTypeMax
        if ($null -ne $max) { Set-Prop $props $propId $max }
    } catch {}
}

function Trim-DarkBorders([System.Drawing.Bitmap]$bmp) {
    $w = $bmp.Width
    $h = $bmp.Height
    if ($w -lt 80 -or $h -lt 80) { return $bmp }
    $stepX = [Math]::Max(1, [int]($w / 180))
    $stepY = [Math]::Max(1, [int]($h / 180))
    $maxCutX = [int]($w * 0.14)
    $maxCutY = [int]($h * 0.14)

    $isDarkRow = {
        param([int]$y)
        $dark = 0; $tot = 0
        for ($x = 0; $x -lt $w; $x += $stepX) {
            $c = $bmp.GetPixel($x, $y)
            $lum = ($c.R * 299 + $c.G * 587 + $c.B * 114) / 1000
            if ($lum -lt 48) { $dark++ }
            $tot++
        }
        return ($tot -gt 0 -and ($dark / $tot) -ge 0.88)
    }
    $isDarkCol = {
        param([int]$x)
        $dark = 0; $tot = 0
        for ($y = 0; $y -lt $h; $y += $stepY) {
            $c = $bmp.GetPixel($x, $y)
            $lum = ($c.R * 299 + $c.G * 587 + $c.B * 114) / 1000
            if ($lum -lt 48) { $dark++ }
            $tot++
        }
        return ($tot -gt 0 -and ($dark / $tot) -ge 0.88)
    }

    $top = 0
    while ($top -lt $maxCutY -and (& $isDarkRow $top)) { $top += $stepY }
    $bot = $h - 1
    while ($bot -gt ($h - $maxCutY) -and (& $isDarkRow $bot)) { $bot -= $stepY }
    $left = 0
    while ($left -lt $maxCutX -and (& $isDarkCol $left)) { $left += $stepX }
    $right = $w - 1
    while ($right -gt ($w - $maxCutX) -and (& $isDarkCol $right)) { $right -= $stepX }

    if ($top -eq 0 -and $left -eq 0 -and $bot -eq ($h - 1) -and $right -eq ($w - 1)) {
        return $bmp
    }
    $nw = $right - $left + 1
    $nh = $bot - $top + 1
    if ($nw -lt 40 -or $nh -lt 40) { return $bmp }
    $rect = New-Object System.Drawing.Rectangle($left, $top, $nw, $nh)
    $cropped = $bmp.Clone($rect, [System.Drawing.Imaging.PixelFormat]::Format24bppRgb)
    $bmp.Dispose()
    return $cropped
}

$tmpBmp = $env:OBRA_SCAN_DEST + '.bmp'
try {
    $dm = New-Object -ComObject WIA.DeviceManager
    $alvo = $null
    foreach ($info in $dm.DeviceInfos) {
        if ([int]$info.Type -ne 1) { continue }
        if ([string]$info.DeviceID -eq $env:OBRA_SCAN_ID) {
            $alvo = $info
            break
        }
    }
    if ($null -eq $alvo) {
        Write-Output 'WIA_ERR|0X80210015|Scanner não encontrado. Clique em Detectar.'
        exit 0
    }

    $dev = $alvo.Connect()
    Set-Prop $dev.Properties 3088 2

    $item = $dev.Items.Item(1)
    $props = $item.Properties
    $dpi = [int]$env:OBRA_SCAN_DPI
    $lcm = [double]::Parse($env:OBRA_SCAN_LCM, [System.Globalization.CultureInfo]::InvariantCulture)
    $acm = [double]::Parse($env:OBRA_SCAN_ACM, [System.Globalization.CultureInfo]::InvariantCulture)

    # Captura sempre em Cor (1 / 3) para o modal permitir alternar Cor / Cinza / P&B ao vivo depois
    Set-Prop $props 6146 1
    Set-Prop $props 4103 3
    Set-Prop $props 6147 $dpi
    Set-Prop $props 6148 $dpi
    Set-Prop $props 6149 0
    Set-Prop $props 6150 0

    $wPx = 0; $hPx = 0
    if ($lcm -gt 0 -and $acm -gt 0) {
        $wPx = [int][Math]::Round($lcm / 2.54 * $dpi)
        $hPx = [int][Math]::Round($acm / 2.54 * $dpi)
        Limit-Prop $props 6151 $wPx
        Limit-Prop $props 6152 $hPx
    } else {
        Max-Prop $props 6151
        Max-Prop $props 6152
    }

    $fmtBmp = '{B96B3CAB-0728-11D3-9D7B-0000F81EF32E}'
    $wiaImg = $item.Transfer($fmtBmp)
    if (Test-Path $tmpBmp) { Remove-Item $tmpBmp -Force }
    $wiaImg.SaveFile($tmpBmp)

    $fs = [System.IO.File]::OpenRead($tmpBmp)
    $orig = [System.Drawing.Bitmap]::FromStream($fs)
    $bmp = New-Object System.Drawing.Bitmap($orig.Width, $orig.Height, [System.Drawing.Imaging.PixelFormat]::Format24bppRgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.Clear([System.Drawing.Color]::White)
    $g.DrawImage($orig, 0, 0, $orig.Width, $orig.Height)
    $g.Dispose()
    $orig.Dispose()
    $fs.Dispose()

    if ($wPx -gt 0 -and ($bmp.Width -gt ($wPx + 2) -or $bmp.Height -gt ($hPx + 2))) {
        $cw = [Math]::Min($wPx, $bmp.Width)
        $ch = [Math]::Min($hPx, $bmp.Height)
        $rect = New-Object System.Drawing.Rectangle(0, 0, $cw, $ch)
        $cut = $bmp.Clone($rect, [System.Drawing.Imaging.PixelFormat]::Format24bppRgb)
        $bmp.Dispose()
        $bmp = $cut
    }

    if ($env:OBRA_SCAN_OTIMIZAR -eq '1') {
        $bmp = Trim-DarkBorders $bmp
    }
    $bmp.SetResolution($dpi, $dpi)

    $jpegCodec = [System.Drawing.Imaging.ImageCodecInfo]::GetImageEncoders() | Where-Object { $_.MimeType -eq 'image/jpeg' } | Select-Object -First 1
    $encParams = New-Object System.Drawing.Imaging.EncoderParameters(1)
    $encParams.Param[0] = New-Object System.Drawing.Imaging.EncoderParameter([System.Drawing.Imaging.Encoder]::Quality, 92L)
    $bmp.Save($env:OBRA_SCAN_DEST, $jpegCodec, $encParams)
    $outW = $bmp.Width
    $outH = $bmp.Height
    $bmp.Dispose()
    Write-Output ("OK|" + $outW + "|" + $outH)
} catch {
    $ex = $_.Exception
    while ($null -ne $ex.InnerException) { $ex = $ex.InnerException }
    $com = $ex -as [System.Runtime.InteropServices.COMException]
    if ($null -ne $com) {
        $hex = ('0x{0:X8}' -f ($com.ErrorCode -band 0xFFFFFFFFL))
        Write-Output ("WIA_ERR|" + $hex + "|" + ($com.Message -replace '[\r\n]+',' '))
    } else {
        Write-Output ("WIA_ERR|0X00000000|" + ($ex.Message -replace '[\r\n]+',' '))
    }
} finally {
    if (Test-Path $tmpBmp) { Remove-Item $tmpBmp -Force -ErrorAction SilentlyContinue }
}
"#;

#[cfg(target_os = "windows")]
pub fn listar_scanners_windows() -> Result<Vec<ScannerInfo>, ErroDesktop> {
    use std::os::windows::process::CommandExt;
    const CREATE_NO_WINDOW: u32 = 0x0800_0000;

    let saida = std::process::Command::new("powershell.exe")
        .args(["-NoProfile", "-NonInteractive", "-STA", "-Command", SCRIPT_LISTAR_SCANNERS])
        .creation_flags(CREATE_NO_WINDOW)
        .output()
        .map_err(|e| ErroDesktop::Arquivo(format!("Falha ao consultar scanners WIA: {e}")))?;

    if !saida.status.success() {
        let err = String::from_utf8_lossy(&saida.stderr);
        return Err(ErroDesktop::Arquivo(format!("Falha ao listar scanners: {}", err.trim())));
    }
    let json = String::from_utf8_lossy(&saida.stdout);
    parsear_scanners_json(&json)
}

pub fn parsear_scanners_json(bruto: &str) -> Result<Vec<ScannerInfo>, ErroDesktop> {
    let limpo = bruto.trim();
    if limpo.is_empty() {
        return Ok(Vec::new());
    }
    serde_json::from_str::<Vec<ScannerInfo>>(limpo)
        .map_err(|e| ErroDesktop::Validacao(format!("Lista de scanners inválida: {e}")))
}

#[cfg(target_os = "windows")]
fn executar_captura_windows(
    destino: &std::path::Path,
    input: &CapturaScannerInput,
) -> Result<(u32, u32), ErroDesktop> {
    use std::os::windows::process::CommandExt;
    const CREATE_NO_WINDOW: u32 = 0x0800_0000;

    let saida = std::process::Command::new("powershell.exe")
        .args(["-NoProfile", "-NonInteractive", "-STA", "-Command", SCRIPT_CAPTURAR_WIA])
        .env("OBRA_SCAN_DEST", destino)
        .env("OBRA_SCAN_ID", &input.device_id)
        .env("OBRA_SCAN_DPI", input.dpi.to_string())
        .env("OBRA_SCAN_LCM", format!("{:.4}", input.largura_cm))
        .env("OBRA_SCAN_ACM", format!("{:.4}", input.altura_cm))
        .env("OBRA_SCAN_OTIMIZAR", if input.otimizar { "1" } else { "0" })
        .creation_flags(CREATE_NO_WINDOW)
        .output()
        .map_err(|e| ErroDesktop::Arquivo(format!("Falha ao acionar o scanner WIA: {e}")))?;

    let stdout = String::from_utf8_lossy(&saida.stdout);
    for linha in stdout.lines().map(str::trim) {
        if let Some(resto) = linha.strip_prefix("WIA_ERR|") {
            let mut partes = resto.splitn(2, '|');
            let hex = partes.next().unwrap_or("");
            let msg = partes.next().unwrap_or("");
            return Err(ErroDesktop::Validacao(mapear_erro_wia_hresult(hex, msg)));
        }
        if let Some(resto) = linha.strip_prefix("OK|") {
            let mut partes = resto.split('|');
            let w = partes.next().and_then(|s| s.parse::<u32>().ok()).unwrap_or(0);
            let h = partes.next().and_then(|s| s.parse::<u32>().ok()).unwrap_or(0);
            if destino.is_file() && w > 0 && h > 0 {
                return Ok((w, h));
            }
        }
    }

    let stderr = String::from_utf8_lossy(&saida.stderr);
    let detalhe = stderr.trim();
    Err(ErroDesktop::Arquivo(if detalhe.is_empty() {
        "Não foi possível concluir a digitalização pelo scanner.".to_string()
    } else {
        format!("Falha no scanner: {detalhe}")
    }))
}

pub async fn listar_scanners_impl() -> Result<Vec<ScannerInfo>, ErroDesktop> {
    #[cfg(target_os = "windows")]
    {
        tokio::task::spawn_blocking(listar_scanners_windows)
            .await
            .map_err(|e| ErroDesktop::Arquivo(format!("Falha ao aguardar detecção: {e}")))?
    }
    #[cfg(not(target_os = "windows"))]
    {
        Ok(Vec::new())
    }
}

pub async fn capturar_pagina_scanner_impl(
    estado: &EstadoApp,
    input: CapturaScannerInput,
) -> Result<ResultadoCapturaScanner, ErroDesktop> {
    if input.device_id.trim().is_empty() {
        return Err(ErroDesktop::Validacao("Selecione um scanner antes de digitalizar.".into()));
    }
    if !(75..=1200).contains(&input.dpi) {
        return Err(ErroDesktop::Validacao("Resolução DPI inválida (use entre 75 e 1200).".into()));
    }

    #[cfg(not(target_os = "windows"))]
    {
        let _ = estado;
        return Err(ErroDesktop::Validacao(
            "Digitalização direta por scanner disponível no Windows. Use Enviar foto.".into(),
        ));
    }

    #[cfg(target_os = "windows")]
    {
        let dpi = input.dpi;
        let destino = estado
            .dir_dados
            .join(format!("scanner_{}.jpg", novo_id_v7()));
        let destino_clone = destino.clone();
        let (largura, altura) = tokio::task::spawn_blocking(move || {
            executar_captura_windows(&destino_clone, &input)
        })
        .await
        .map_err(|e| ErroDesktop::Arquivo(format!("Falha ao aguardar o scanner: {e}")))??;

        let bytes = std::fs::read(&destino).map_err(|e| ErroDesktop::Arquivo(e.to_string()));
        let _ = std::fs::remove_file(&destino);
        let bytes = bytes?;
        let data_url = format!("data:image/jpeg;base64,{}", BASE64.encode(bytes));
        Ok(ResultadoCapturaScanner {
            data_url,
            largura,
            altura,
            dpi,
        })
    }
}

#[tauri::command]
pub async fn listar_scanners_cmd() -> Result<Vec<ScannerInfo>, String> {
    listar_scanners_impl().await.map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn capturar_pagina_scanner_cmd(
    estado: State<'_, EstadoApp>,
    input: CapturaScannerInput,
) -> Result<ResultadoCapturaScanner, String> {
    capturar_pagina_scanner_impl(&estado, input)
        .await
        .map_err(|e| e.to_string())
}

#[cfg(test)]
mod testes {
    use super::*;

    #[test]
    fn mapeia_erros_wia_e_lista_scanners() {
        assert_eq!(
            mapear_erro_wia_hresult("0x80210006", ""),
            "O scanner está ocupado. Aguarde e tente de novo."
        );
        assert_eq!(
            mapear_erro_wia_hresult("0x8021000C", ""),
            "O scanner está em modo de aviso (tampa aberta?)."
        );
        let parsed = parsear_scanners_json(r#"[{"id":"dev1","nome":"HP DeskJet"}]"#).unwrap();
        assert_eq!(parsed.len(), 1);
        assert_eq!(parsed[0].nome, "HP DeskJet");
        assert!(parsear_scanners_json("").unwrap().is_empty());
    }
}
