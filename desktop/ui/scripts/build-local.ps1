$ErrorActionPreference = "Stop"
$root = "g:\My Drive\Desenvolvimento\Aplicativos\project-obra-no-bolso"
$uiDir = "$root\desktop\ui"
$tempUi = "C:\Users\giosepeluiz\AppData\Local\Temp\obra-no-bolso-ui"

if (Test-Path "$uiDir\node_modules") {
    Remove-Item -Recurse -Force "$uiDir\node_modules" -ErrorAction SilentlyContinue
}

# Sincroniza JSONs gerados de i18n para dentro de src/i18n/locales
New-Item -ItemType Directory -Force -Path "$uiDir\src\i18n\locales" | Out-Null
Copy-Item "$root\i18n\dist\desktop\*.json" "$uiDir\src\i18n\locales\" -Force

# Copia projeto UI para disco local (NTFS) para evitar bloqueio do Google Drive em node_modules
New-Item -ItemType Directory -Force -Path $tempUi | Out-Null
robocopy $uiDir $tempUi /MIR /XD node_modules dist /NFL /NDL /NJH /NJS /NC /NS | Out-Null
if ($LASTEXITCODE -ge 8) { throw "robocopy falhou com código $LASTEXITCODE" }

Push-Location $tempUi
try {
    npm install --no-audit --no-fund
    if ($LASTEXITCODE -ne 0) { throw "npm install falhou" }

    npm test
    if ($LASTEXITCODE -ne 0) { throw "npm test falhou" }

    npm run build
    if ($LASTEXITCODE -ne 0) { throw "npm run build falhou" }

    npm audit --omit=dev --audit-level=high
    if ($LASTEXITCODE -ne 0) { throw "npm audit produção falhou" }
    Write-Output "NPM_AUDIT_PROD_EXIT=0"
}
finally {
    Pop-Location
}

# Copia dist/ e package-lock.json de volta para o workspace
New-Item -ItemType Directory -Force -Path "$uiDir\dist" | Out-Null
robocopy "$tempUi\dist" "$uiDir\dist" /MIR /NFL /NDL /NJH /NJS /NC /NS | Out-Null
if ($LASTEXITCODE -ge 8) { throw "robocopy dist falhou com código $LASTEXITCODE" }
if (Test-Path "$tempUi\package-lock.json") {
    Copy-Item "$tempUi\package-lock.json" "$uiDir\package-lock.json" -Force
}
Write-Output "UI_BUILD_COMPLETO=OK"
