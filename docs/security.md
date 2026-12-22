# Modelo de Ameaças e Arquitetura de Segurança

## 1. O que há de valioso
- Fotos da visita de medição em obra, vídeos de acesso, desenhos/croquis, coordenadas e dados de contato das obras (armazenados no aparelho do usuário e, opcionalmente, no Google Drive próprio).
- Tokens OAuth 2.0 do usuário no PC (armazenados exclusivamente no cofre do sistema operacional via `keyring`) e no Android (gerenciados pelo Google Play Services / Credential Manager).

## 2. Superfícies de chegada (vetores)
- JSONs lidos do Google Drive (`job.json`, `index.json`, `config.json`, `trash.json`).
- Células, links e hiperlinks importados da planilha Google Sheets (somente leitura).
- Links colados pelo usuário no campo de localização (incluindo links curtos `maps.app.goo.gl`).
- Upload de logotipo da empresa (PNG, JPG ou SVG até 5 MB).
- Nomes de obras usados na criação de pastas locais de exportação e no Google Drive.

## 3. Atores possíveis
- Planilha ou JSON adulterado manualmente com fórmulas, payloads XSS/SVG malicioso ou caminhos `../`.
- Redirecionamentos abertos ou SSRF em links curtos apontando para `localhost`, redes privadas ou metadados de nuvem.
- Falha de rede, queda de bateria ou servidor retornando erro no meio de um envio de foto.

## 4. Proteções aplicadas no núcleo (`obra_core`)
- **Zero perda de dados:** remoção local só ocorre na função única `limpar_arquivo_local_se_confirmado`, que exige estado `CONFIRMADO` após conferência remota de `md5Checksum` + `size`.
- **Escopo mínimo:** somente `openid`, `email`, `profile` e `https://www.googleapis.com/auth/drive.file` (nunca `auth/drive`). Só se a pessoa pedir a lista das suas planilhas: `drive.metadata.readonly` e `spreadsheets.readonly`, num token próprio que a sincronização não usa.
- **Logs sem PII:** `redigir_log_sem_pii` mascara tokens `Bearer`, e-mails, telefones e quebras de linha.
- **SQL parametrizado:** 100% das consultas SQLite em `core/src/database.rs` e `core/src/upload.rs` usam parâmetros vinculados (`params![]`).
- **Sanitização de entradas:** verificação por magic bytes + higienização de SVG (`<script>`, `foreignObject`, `on*`, `href`, `javascript:`), esquema estrito no JSON, bloqueio SSRF/HTTP em resolução de links curtos (máx. 5 saltos HTTPS sem cookies) e normalização de caminhos de exportação (`T-134`).


## Atualizações e dependências (0.13.1)
- O download de atualização só aceita arquivos de `github.com/giosepeluiz/project-obra-no-bolso/releases/download/` por HTTPS (sem credenciais na URL, sem porta), segue redirecionamentos apenas para hosts do GitHub e recusa pacotes acima de 400 MB. Depois confere o SHA-256 e bloqueia downgrade. Os pacotes ainda não têm assinatura de código; o SHA-256 vem da própria release.
- Dependências auditadas com `cargo audit` e `npm audit` a cada versão; as de teste (`vitest`) também ficam sem avisos. Avisos de "sem manutenção" em dependências transitivas do Tauri no Linux (GTK3, `zbus`) dependem do próprio Tauri.
