# Política de Segurança · Obra no Bolso

## Como relatar uma vulnerabilidade
Se você encontrar qualquer falha de segurança no **Obra no Bolso**, por favor envie um relato privado antes de abrir uma issue pública:

- **E-mail:** `contato@arqueirover.de`
- **Assunto sugerido:** `[Segurança] Obra no Bolso - resumo curto`

Inclua, se possível: versão do app, sistema operacional (Windows/Linux/macOS/Android), passos para reproduzir e impacto observado.

## Compromisso de resposta
- Confirmação do recebimento em até 72 horas.
- Correções críticas de segurança têm prioridade e saem em nova versão de correção com registro no `CHANGELOG.md`.

## Princípios adotados no projeto
- Escopo mínimo no Google Drive (`drive.file`), sem pedir acesso ao Drive inteiro. A lista de planilhas usa uma permissão opcional, só de leitura, com um token separado do da sincronização.
- Tokens de renovação no PC armazenados exclusivamente no cofre do sistema operacional (`keyring`), nunca em arquivos de texto ou logs.
- Logs locais redigidos automaticamente para não conter tokens, e-mails, telefones ou dados pessoais.
- Consultas SQL 100% parametrizadas e higienização estrita de arquivos SVG/JSON recebidos.
