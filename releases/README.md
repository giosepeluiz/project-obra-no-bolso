# Releases · Obra no Bolso

Os arquivos finais de cada versão ficam nesta pasta, uma subpasta por versão (`releases/vX.Y.Z/`), fora do Git (conforme `.gitignore`). PC e Android usam o **mesmo número de versão** e saem na **mesma release** do GitHub, porque o atualizador de cada app procura o arquivo da sua plataforma na última release.

Cada subpasta contém:
- Instalador personalizado e versão portátil do Windows
- Pacote portátil do Linux (`.tar.gz`)
- APK do Android
- `checksums.sha256`, SBOM, `NOTAS.md` e `PUBLICAR.md`

Não há build automática no GitHub: os arquivos são gerados na máquina de quem mantém o projeto e enviados à mão para a release. Não existe build oficial para macOS; o código também compila lá, mas fica por conta de quem quiser.
