$ErrorActionPreference = "Stop"
$root = "g:\My Drive\Desenvolvimento\Aplicativos\project-obra-no-bolso"
$wsTemp = "C:\Users\giosepeluiz\AppData\Local\Temp\obra-android-ws"
$andTemp = "$wsTemp\android"
$apkOut = "C:\Users\giosepeluiz\AppData\Local\Temp\obra-no-bolso-android-build\app\outputs\apk"

New-Item -ItemType Directory -Force -Path "$wsTemp\provas\keys", "$wsTemp\config", $andTemp | Out-Null
Copy-Item "$root\Cargo.toml" "$wsTemp\Cargo.toml" -Force
if (Test-Path "$root\config\google.local.toml") {
    Copy-Item "$root\config\google.local.toml" "$wsTemp\config\google.local.toml" -Force
}
if (Test-Path "$root\provas\keys\debug.keystore") {
    Copy-Item "$root\provas\keys\debug.keystore" "$wsTemp\provas\keys\debug.keystore" -Force
}

robocopy "$root\android" $andTemp /MIR /XD .gradle app\build build /NFL /NDL /NJH /NJS /NC /NS | Out-Null
if ($LASTEXITCODE -ge 8) { throw "robocopy android falhou com código $LASTEXITCODE" }

$env:ANDROID_HOME = "C:\Users\giosepeluiz\AppData\Local\Android\Sdk"
$env:GRADLE_USER_HOME = "C:\Users\giosepeluiz\.gradle"

Push-Location $andTemp
try {
    .\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --no-daemon
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}
finally {
    Pop-Location
}

New-Item -ItemType Directory -Force -Path $apkOut | Out-Null
robocopy "$andTemp\app\build\outputs\apk" $apkOut /MIR /NFL /NDL /NJH /NJS /NC /NS | Out-Null
if ($LASTEXITCODE -ge 8) { throw "robocopy apk falhou com código $LASTEXITCODE" }
Write-Output "ANDROID_BUILD_OK"
