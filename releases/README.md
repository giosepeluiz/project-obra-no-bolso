# Releases · Obra no Bolso

Todas as builds finais de cada versão ficam organizadas nesta pasta por subpasta (`releases/vX.Y.Z/` e `releases/android-vX.Y.Z/`), fora do Git (conforme `.gitignore`).

Cada subpasta de release contém:
- Instalador personalizado e versão portátil do Windows
- Pacote portátil do Linux (`.AppImage` / `.tar.gz`)
- APK do Android (`android/`)
- `checksums.sha256`, SBOM, `NOTAS.md` e `PUBLICAR.md`

A build do **macOS** é a única gerada pelo GitHub Actions (`.github/workflows/mac.yml`) e anexada automaticamente após a publicação da release.
