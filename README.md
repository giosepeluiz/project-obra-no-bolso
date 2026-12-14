# Obra no Bolso (BETA)

> **Olá!** O **Obra no Bolso** é um aplicativo para quem vai a campo medir cozinhas, casas de banho e espaços de obra — e precisa voltar para a oficina com todas as fotos, medidas, equipamentos, notas, croquis e localização certa no mapa, sem perder nada pelo caminho.

---

> [!WARNING]
> Versão beta em construção: **o envio ao Google Drive, a sincronização entre PC e Android, e a leitura de planilha ainda não funcionam.** Hoje os dados ficam só no aparelho.

## O que ele faz

- **Funciona 100% no seu aparelho:** você não precisa de internet nem de conta Google para usar no dia a dia. Tudo fica salvo localmente em banco SQLite.
- **Sincronização opcional com o Google Drive:** se quiser conectar sua conta Google nas Configurações, o app usa apenas a permissão mínima `drive.file` para guardar e sincronizar obras, configurações e anexos no seu próprio Drive — e só apaga mídia temporária local depois de confirmar checksum MD5 + tamanho.
- **Fotos em JPEG XL sem perda:** comprime fotos no aparelho usando `libjxl` mantendo reconstrução byte a byte idêntica ao JPEG original quando você baixa ou exporta no PC.
- **Acesso à obra (fotos, vídeo e nota-ponteiro):** registre fotos e vídeos comprimidos do acesso (com botão para **silenciar o áudio antes de enviar**) e anote observações que aparecem automaticamente nas Notas sem duplicar registro.
- **Equipamentos e categorias do seu jeito:** catálogo inicial pronto para uso, com atalhos para as mais usadas, medidas sempre em `cm` com ponto decimal (`.`) e criação/edição/exclusão de **qualquer** categoria (inclusive as iniciais). Escreva o modelo com sugestões da sua lista, ou tire uma foto da etiqueta para o app preencher.
- **Bancada e logística:** rodatampos, rasgos e rebaixo de escorrimento, doseador, triturador, tomada de bancada (com modelo e fotos), estacionamento, mais pessoas, transporte, grua, elevador e escadas. A lista de itens é sua: dá para criar, renomear e excluir.
- **Notas, desenhos e conferência:** texto livre, gravação de áudio e vídeo, solicitações ao cliente, alertas, croquis em canvas (com fundo quadriculado ou sobre foto da obra e dupla confirmação antes de limpar) e checklist de conferência antes de sair.
- **Prédios com apartamentos:** cadastre unidades com ordenação natural (`CV`, `R/C`, `1º ESQ`, `2º DTO`…) e gerencie equipamentos por prédio ou por apartamento.
- **Coordenadas sem susto:** gera sempre links no padrão `https://coordenadas.arqueirover.de/?c=LAT,LNG` (6 casas decimais), lê links do Google Maps, Waze, Apple Maps e links curtos, e avisa se alguma coordenada parecer sem o sinal de menos.
- **Arquivo e Lixeira automáticos:** a obra fica 2 dias na tela principal, passa para o Arquivo e, 15 dias depois, vai para a Lixeira. Desarquivar ou restaurar recomeça a contagem.
- **Lixeira com dupla confirmação:** nada é apagado de primeira; antes de apagar para sempre o app avisa quanto espaço será libertado (e para limpar tudo é preciso digitar `LIMPAR`).
- **Relatório, desenho e espaço em disco:** relatório da obra para imprimir ou exportar em PDF (no PC), desenho com vários tipos de caneta, borracha e texto, e o espaço ocupado nas Configurações.

---

## Download

As compilações prontas ficam disponíveis na aba **Releases** deste repositório:

- **Windows (x64):** instalador personalizado (`ObraNoBolso-0.8.0-windows-x64-setup.exe`) e versão portátil em `.zip` (`ObraNoBolso-0.8.0-windows-x64-portatil.zip`).
- **Android (APK):** `ObraNoBolso-0.8.0-android-debug.apk` (Android 8.0 / API 26 ou superior).
- **macOS:** workflow pronto em `.github/workflows/mac.yml` para geração da build Apple em runner macOS.

---

## Passo a passo

1. **No PC:** abra uma nova retificação (`+ Adicionar Retificação`), preencha cliente/FO/morada, anexe PDFs ou encomendas e — se usar planilhas Google — vincule uma ou mais planilhas somente leitura em **Configurações → Opções do app**.
2. **Na obra (Android):** abra a retificação, tire fotos em sequência pela câmera, grave ou anexe o vídeo de acesso, adicione equipamentos e medidas em `cm`, faça croquis, marque a localização na rua em frente à porta e conclua a visita.
3. **De volta à oficina (PC):** filtre ou procure a obra, visualize/exporte fotos em `.zip` ou clique em **Exportar para pasta da obra** para salvar tudo organizado com o resumo em texto.

---

## Histórico

O registro completo de mudanças está em [`CHANGELOG.md`](CHANGELOG.md).

---

## Autor

Desenvolvido por **Giosepe Luiz dos Santos**, com colaboração de Claude Opus, Claude Sonnet 5.5 (Claude Code) e Gemini e ferramentas de criação.

- Instagram: [@giosepeluiz](https://instagram.com/giosepeluiz)
- GitHub: [giosepeluiz](https://github.com/giosepeluiz)
- Facebook: [giosepeluiz](https://facebook.com/giosepeluiz)
- E-mail: contato@arqueirover.de

---

## Para terminar

- **Licença:** MIT (`LICENSE`) — uso livre e código aberto, com créditos preservados.
- **Privacidade:** sem servidor próprio, sem telemetria e sem anúncios. Leia [`PRIVACY.md`](PRIVACY.md) para detalhes de conformidade com LGPD e GDPR.
