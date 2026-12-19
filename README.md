<div align="center">

<img src="assets/brand/symbol-256.png" width="128" alt="Ícone do Obra no Bolso">

# Obra no Bolso

### Fotos, medidas, equipamentos e notas das visitas de obra, no celular e no computador, sem perder nada.

[![Versão](https://img.shields.io/badge/versão-0.15.0%20BETA-f59e0b?style=for-the-badge)](https://github.com/giosepeluiz/project-obra-no-bolso/releases/tag/v0.15.0)
[![Windows](https://img.shields.io/badge/Windows-10%20%7C%2011-0078d4?style=for-the-badge&logo=windows&logoColor=white)](https://github.com/giosepeluiz/project-obra-no-bolso/releases/tag/v0.15.0)
[![Linux](https://img.shields.io/badge/Linux-x64-fcc624?style=for-the-badge&logo=linux&logoColor=black)](https://github.com/giosepeluiz/project-obra-no-bolso/releases/tag/v0.15.0)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/giosepeluiz/project-obra-no-bolso/releases/tag/v0.15.0)
[![Rust](https://img.shields.io/badge/Rust-núcleo-dea584?style=for-the-badge&logo=rust&logoColor=black)](https://www.rust-lang.org)
[![Licença MIT](https://img.shields.io/badge/licença-MIT-6ccb5f?style=for-the-badge)](LICENSE)

**[⬇️ Baixar](#️-download)** · **[📖 Como usar](#-como-funciona-passo-a-passo)** · **[🕰️ Versões](#️-histórico-de-versões)** · **[🤝 Contribuir](#-código-aberto-contribua)**

<img src="docs/screenshots/01-fotos.png" width="860" alt="Tela principal do Obra no Bolso no computador">

</div>

> 🇬🇧 **English summary:** *Obra no Bolso* ("Job Site in Your Pocket") is a free, offline-first app for Windows, Linux and Android, made for stone countertop fabricators (and similar trades). Field measurers register photos, videos, measurements, appliances (with cutout sizes), notes, drawings and a checklist on each customer visit, then optionally sync Android and PC through their own Google Drive. No server, no telemetry. The interface is in Portuguese (Brazil and Portugal), English and Spanish.

---

## 👋 Olá!

O **Obra no Bolso** foi criado para **marmoraria**, mas pode ser adaptado para qualquer profissão parecida. Ele é para o **medidor**: quem vai à casa do cliente tirar as medidas e, de quebra, precisa registrar informações, fotos, vídeos e tudo o mais que a obra exigir.

Na prática, muita gente usa o WhatsApp, o Telegram ou só a câmera do telefone para isso. Só que essas ferramentas não foram feitas para esse trabalho. Às vezes o servidor do Telegram ou do WhatsApp oscila e a informação se perde. Eu mesmo sou medidor e uso muito o Telegram para registrar dados; já perdi informação por causa de instabilidade na rede. Outras vezes o problema é simples: esqueci de medir ou fotografar alguma coisa.

Por isso o app foi pensado assim:

- **Guarda tudo no próprio aparelho**, sem depender de rede, de servidor ou de conta, para nada se perder no meio do caminho.
- **Traz um checklist**, para o medidor não sair da obra esquecendo nada.
- **Sincroniza o PC com o Android** (opcional, pelo seu Google Drive), para passar as informações do celular para o computador e seguir para o projeto final sem retrabalho.

Você abre a visita, tira as fotos, anota o que precisa e volta para casa com tudo organizado por obra.

> [!NOTE]
> O app ainda está em **BETA**. Use, estranhe e me conte o que achou, mas mantenha cópia dos dados importantes. O Android foi testado só em computador (compilação e testes automáticos), ainda não em aparelhos reais.

## ✨ O que ele faz

| | |
|---|---|
| 📴 **Funciona sem internet** | Os dados ficam no aparelho (SQLite no PC, Room no Android). Sem servidor próprio, anúncios ou telemetria |
| ☁️ **Google Drive opcional** | Sincroniza obras, fotos, notas e configurações entre PC e Android. O app só acessa os arquivos que ele mesmo cria (`drive.file`), nunca o seu Drive inteiro |
| 📅 **Agenda das suas planilhas** | Importa as visitas de hoje e futuras do técnico escolhido. A planilha é só lida, nunca alterada |
| ✅ **Checklist de obra** | Itens editáveis em grupos, com conferência no fim da visita e assinatura do cliente |
| 📸 **Fotos, vídeos e áudio** | Galeria em miniaturas, detalhes ou lista; vídeo de acesso com opção de silenciar o áudio; notas de áudio e vídeo |
| 🗜️ **Fotos leves e sem perda** | Guarda em JPEG XL e devolve o JPEG original, idêntico byte a byte, ao exportar |
| 🚪 **Acesso à obra** | Fotos e vídeo do caminho até a porta, com um aviso que aparece nas notas |
| 📐 **Desenho técnico** | Até 3 croquis ou plantas por obra, por foto, câmera, scanner de documentos (Android) ou scanner WIA (PC) |
| 🍳 **Equipamentos e encastres** | Base de medidas de encastre, sugestão por marca, modelo e referência, leitura da etiqueta por foto e catálogo com busca |
| 🪨 **Bancada e logística** | Rodatampos, rasgos, escorrimento, doseador, triturador, filtro de água e tomada de bancada |
| 🏢 **Prédios com apartamentos** | Ordenação natural (`R/C`, `1º ESQ`, `2º DTO`…) e equipamentos por prédio ou por apartamento |
| 📍 **Coordenadas sem susto** | Lê links do Google Maps, Waze e Apple Maps e avisa quando a coordenada parece estar sem o sinal de menos |
| 🗑️ **Nada some de primeira** | Apagar manda para a Lixeira; para apagar de vez, segure o botão vermelho até a barra encher. Obras antigas vão para o Arquivo |
| 🧾 **Relatório e exportação** | Relatório em PDF no PC e exportação para a pasta da obra, com resumo em texto |
| 💬 **WhatsApp** | No Android, envie fotos e notas da visita direto para o WhatsApp |
| 🧩 **Adapte ao seu trabalho** | Aba **Personalizar**: troque o "FO" por OS, Pedido ou o que quiser, some a sua própria base de equipamentos (JSON, CSV ou Excel), edite o checklist de conferência, escolha de quanto em quanto tempo sincronizar e baixe a planilha modelo |
| 🌗 **Do seu jeito** | 3 temas, tamanho de fonte ajustável e 4 idiomas: português (Brasil e Portugal), inglês e espanhol |
| 🔄 **Atualização no app** | Procura versões novas no GitHub e confere o SHA-256 antes de instalar |
| 🔒 **Privado** | Sem coleta de dados, conforme LGPD e GDPR |

## ⬇️ Download

Pegue a versão mais recente em **[Releases](https://github.com/giosepeluiz/project-obra-no-bolso/releases/latest)**. PC e Android usam o mesmo número de versão:

| Sistema | Arquivo | Como usar |
|---|---|---|
| 🪟 **Windows 10/11** | [`ObraNoBolso-0.15.0-windows-x64-setup.exe`](https://github.com/giosepeluiz/project-obra-no-bolso/releases/download/v0.15.0/ObraNoBolso-0.15.0-windows-x64-setup.exe) | Instalador com assistente. Abra e siga os passos |
| 🪟 **Windows 10/11** | [`ObraNoBolso-0.15.0-windows-x64-portatil.zip`](https://github.com/giosepeluiz/project-obra-no-bolso/releases/download/v0.15.0/ObraNoBolso-0.15.0-windows-x64-portatil.zip) | Descompacte e abra o programa, sem instalar |
| 🐧 **Linux (x64)** | [`ObraNoBolso-0.15.0-linux-x64.tar.gz`](https://github.com/giosepeluiz/project-obra-no-bolso/releases/download/v0.15.0/ObraNoBolso-0.15.0-linux-x64.tar.gz) | Descompacte e rode `./obra-no-bolso` (veja abaixo) |
| 📱 **Android 8.0+** | [`ObraNoBolso-0.15.0-android-debug.apk`](https://github.com/giosepeluiz/project-obra-no-bolso/releases/download/v0.15.0/ObraNoBolso-0.15.0-android-debug.apk) | Baixe no celular e toque para instalar |

> [!WARNING]
> **Na primeira vez, o Windows pode mostrar um aviso azul ("O Windows protegeu o computador").** Isso acontece com todo programa sem assinatura digital paga, e nesta fase beta os arquivos ainda não têm uma. Clique em **Mais informações → Executar assim mesmo**.
>
> No Android, o sistema pede para permitir a instalação de **fontes desconhecidas** para o navegador ou gerenciador de arquivos que você usou. O APK é assinado com a chave de depuração.
>
> 💡 **Para conferir o arquivo:** compare o hash com o `checksums.sha256` dos anexos da release.
> ```powershell
> Get-FileHash .\ObraNoBolso-0.15.0-windows-x64-setup.exe -Algorithm SHA256
> ```

### 🐧 No Linux

Instale as bibliotecas de janela e extraia o pacote:

```bash
sudo apt install libwebkit2gtk-4.1-0 libgtk-3-0 libayatana-appindicator3-1   # Debian / Ubuntu / Mint
sudo dnf install webkit2gtk4.1 gtk3 libayatana-appindicator-gtk3             # Fedora

tar -xzf ObraNoBolso-0.15.0-linux-x64.tar.gz
cd ObraNoBolso-0.15.0-linux-x64
./obra-no-bolso                                                              # abre o programa
sha256sum -c checksums.sha256 --ignore-missing                               # (opcional) confere o arquivo
```

Há também um `obra-no-bolso.desktop` na pasta, para criar um atalho no menu. Os dados ficam na pasta `data` ao lado do programa; para guardá-los no perfil do usuário, apague o arquivo `.portable`.

> A digitalização com scanner (WIA) é só do Windows. No Linux e no Android, use foto ou câmera.

## 📱 Versão para Android

O app de Android é o que vai com você para a obra: câmera em sequência (zoom, lanterna e troca de lente), scanner de documentos para o desenho técnico, GPS e envio ao WhatsApp. O PC é onde você organiza, revisa e gera o relatório.

<p align="center">
<img src="docs/screenshots/android-01-lista.png" width="200" alt="Lista de obras no Android">
<img src="docs/screenshots/android-02-fotos.png" width="200" alt="Fotos da obra no Android">
<img src="docs/screenshots/android-03-notas.png" width="200" alt="Notas da obra no Android">
<img src="docs/screenshots/android-04-equipamentos.png" width="200" alt="Equipamentos no Android">
</p>
<p align="center">
<img src="docs/screenshots/android-05-nova-retificacao.png" width="200" alt="Nova retificação no Android">
<img src="docs/screenshots/android-06-tema-escuro.png" width="200" alt="Lista de obras no tema escuro">
<img src="docs/screenshots/android-07-sobre.png" width="200" alt="Tela Sobre no Android">
</p>

O botão **+** no meio da barra de baixo muda conforme a tela: nova obra na lista, câmera nas fotos, nova nota nas notas e novo equipamento nos equipamentos.

| | 🖥️ PC (Windows e Linux) | 📱 Android |
|---|---|---|
| Cadastro de obras, notas e equipamentos | ✅ | ✅ |
| Câmera em sequência, zoom e lanterna | ➖ | ✅ |
| Desenho técnico | Foto ou scanner WIA (Windows) | Foto, câmera ou scanner de documentos |
| Exportação para a pasta da obra | ✅ | ➖ |
| Envio para o WhatsApp | ➖ | ✅ |
| Google Drive e planilhas | ✅ | ✅ |
| Funciona sem internet | ✅ | ✅ |
| Atualização | Dentro do programa, pelo GitHub | Dentro do app, pelo GitHub |
| Tecnologia | Tauri 2, React e Rust | Kotlin, Jetpack Compose e Rust |

## 📖 Como funciona, passo a passo

### 1. Cadastrar a visita

<img src="docs/screenshots/12-nova-retificacao.png" width="760" alt="Nova retificação no computador">

1. Clique em **Adicionar Retificação** e preencha cliente, FO (ou o nome de código que você escolheu), orçamento, material, espessura, frente e morada. Se usa planilha, importe a agenda em **Configurações → Opções do app**.
2. Cole a localização (coordenada ou link do Maps) ou grave pelo GPS no celular. O app mostra o link no padrão `coordenadas.arqueirover.de` e avisa se faltar o sinal de menos.

### 2. Na obra

<img src="docs/screenshots/01-fotos.png" width="760" alt="Fotos da obra">

- **Fotos:** tire em sequência pela câmera ou arraste arquivos no PC. Troque a visualização entre miniaturas, detalhes e lista, e selecione várias para exportar.

<img src="docs/screenshots/03-acesso.png" width="760" alt="Acesso à obra">

- **Acesso à obra:** registre como chegar até a porta, com fotos e vídeo, e silencie o áudio se quiser.

<img src="docs/screenshots/04-notas.png" width="760" alt="Notas e alertas">

- **Notas:** texto, alerta, pedido ao cliente, áudio, vídeo ou desenho à mão.

<img src="docs/screenshots/05-equipamentos.png" width="760" alt="Equipamentos">

- **Equipamentos:** digite a marca e o modelo (ou a referência) e o app sugere da base de encastres. Dá para fotografar a etiqueta, anexar PDF ou foto e abrir o catálogo completo com busca. Informe se o fornecimento é do **cliente** ou da **nossa empresa**.

<img src="docs/screenshots/06-bancada.png" width="760" alt="Bancada e logística">

- **Bancada e logística:** rodatampos, rasgos, escorrimento, doseador, triturador, filtro de água e tomada de bancada.

<img src="docs/screenshots/02-desenho-tecnico.png" width="760" alt="Desenho técnico">

- **Desenho técnico:** até 3 croquis ou plantas, por foto ou digitalização em preto e branco ou colorida.

### 3. Antes de sair

<img src="docs/screenshots/07-conferencia.png" width="760" alt="Conferência">

- **Conferência:** o checklist em grupos para garantir que nada foi esquecido, com a assinatura do cliente. Os itens são editáveis nas configurações.

### 4. Na oficina (PC)

<img src="docs/screenshots/08-relatorio.png" width="760" alt="Relatório">

- Sincronize com o Drive, revise notas e fotos, imprima ou salve o **relatório em PDF** e use **Exportar para pasta da obra** para levar tudo organizado ao projeto final.

### 5. Personalizar

<img src="docs/screenshots/10-personalizar.png" width="760" alt="Aba Personalizar">

A ideia é que a empresa ou a pessoa adapte o app ao próprio trabalho. **Se você não mudar nada, tudo continua como sempre foi.** Em **⚙ Configurações → Personalizar**:

- **Nome do código:** o "FO" pode virar OS, Pedido ou qualquer nome de até 16 letras, ou ficar vazio e mostrar só o número.
- **Minha base de equipamentos:** importe um arquivo **JSON, CSV ou Excel**; ele é **somado** à base oficial, nunca a substitui. Os botões **Baixar exemplo JSON** e **Baixar exemplo Excel** trazem um modelo no idioma do app.
- **Checklist de conferência:** renomeie, oculte, reordene ou adicione itens e grupos; dá para voltar à lista padrão.
- **Sincronização:** automática (padrão), de 5 em 5, 15, 30 ou 60 minutos, **1 vez por dia ao abrir o app** ou só quando você pedir.
- **Base de encastres:** baixada **sempre que o app abre** (padrão), 1 vez por dia, 1 vez por semana ou só quando você pedir.
- **Planilha modelo:** baixe a planilha de retificações crua (semanas, dias e colunas que o app lê) para usar no Google Sheets.
- **Logotipo da empresa:** aparece nos relatórios.
- **Seções da obra (PC):** abas no topo (padrão) ou numa barra à direita. As barras laterais podem ser recolhidas e as divisórias mudam a largura de cada bloco, que acompanha o tamanho da janela.

<img src="docs/screenshots/13-barra-direita.png" width="760" alt="Seções da obra numa barra à direita">

<img src="docs/screenshots/11-menu-direito.png" width="760" alt="Menu do botão direito na lista de obras">

No PC, clique com o **botão direito** numa obra da lista para **editar, selecionar, arquivar ou excluir**.

<img src="docs/screenshots/09-configuracoes.png" width="760" alt="Configurações">

- **⚙ Configurações:** tema (sistema, claro ou escuro), tamanho da fonte, idioma, animações, Google Drive, planilhas, atualizações e a tela **Sobre**.

<img src="docs/screenshots/14-tema-escuro.png" width="760" alt="Tema escuro no computador">

> 💾 **Nada se perde de primeira:** apagar manda a obra ou a foto para a **Lixeira**, e só esvaziá-la (segurando o botão vermelho até a barra encher) apaga de verdade. As edições guardam versões anteriores.

## 🕰️ Histórico de versões

### ✋ Versão 0.15: "Segure para apagar" · 0.15.0
**Release: [v0.15.0](https://github.com/giosepeluiz/project-obra-no-bolso/releases/tag/v0.15.0)** · 🪟 Windows · 🐧 Linux · 📱 Android

- **Apagar segurando o botão:** sem confirmação dupla e sem digitar `LIMPAR`; um toque rápido só avisa.
- **Excluir equipamento no Android**, na edição ou segurando o item na lista.
- **A planilha não cria mais equipamento vazio** a partir de "OBRA" ou "DO CLIENTE".
- **Base de encastres atualizada sempre que o app abre**, com outras opções em Personalizar.
- **Android mais limpo:** barra do topo da obra, abas de Ajustes só com ícones, atualização em Sobre e uma página de Privacidade nova.
- **Visual novo:** no Android, barra de baixo com o **+** em destaque; no PC, barra de ícones à esquerda, painéis arredondados, barras recolhíveis e opção de seções à direita. Menus com fundo bem separado nos dois.

### 🧩 Versão 0.14: "Do seu jeito" · 0.14.0
**Release: [v0.14.0](https://github.com/giosepeluiz/project-obra-no-bolso/releases/tag/v0.14.0)** · 🪟 Windows · 🐧 Linux · 📱 Android

- **Aba Personalizar:** nome do código da obra (em vez de FO), base própria de equipamentos (JSON, CSV ou Excel, com exemplos para baixar), checklist de conferência editável, tempo de sincronização e planilha modelo.
- **Botão direito na lista de obras (PC):** editar, selecionar, arquivar e excluir.
- **Galeria única de fotos e vídeos**, câmera do Android melhorada, tela de equipamentos e navegação com seta Voltar.
- **Menu de botão direito na galeria e nas notas (PC):** copiar, compartilhar e imprimir.
- Leitura de planilha mais esperta e correção de obras duplicadas entre aparelhos.

### 🚀 Versão 0.13: "Pronto para o Linux" · 0.13.1
**Release: [v0.13.1](https://github.com/giosepeluiz/project-obra-no-bolso/releases/tag/v0.13.1)** · 🪟 Windows · 🐧 Linux · 📱 Android

- **Pacote para Linux**, com Windows e Android na mesma versão e na mesma release.
- **Atualizador mais seguro:** só baixa arquivos de release deste repositório, por HTTPS, com limite de tamanho e conferência de SHA-256.
- **Dependências atualizadas** (`zip`, `rusqlite`, `vitest`); `cargo audit` e `npm audit` sem vulnerabilidades conhecidas.
- Código e dados padronizados em inglês, com leitura dos dados antigos em português.

### ☁️ Versões 0.11 e 0.12: "Sincronizado" + "Câmera de campo"
- **Google Drive** (`drive.file`) entre PC e Android, com exclusão definitiva também sincronizada.
- **Planilhas Google** (somente leitura), digitalização **WIA** no PC e barra lateral com filtros, agrupamento por data e seleção em lote.
- **Câmera em sequência** no Android com zoom, lanterna e troca de lente.
- Avisos (*toasts*), atualização dentro do app e uso pela rede móvel.

### 🍳 Versões 0.9 e 0.10: "Equipamentos de verdade"
- Sugestão por marca, modelo e referência, catálogo com busca e menu de anexos (foto ou PDF).
- Localização em campo único, menus de desenho mais claros e fornecimento por **Cliente** ou **Nossa empresa**.

### 🎨 Versões 0.6 a 0.8: "Cara nova"
- Nova aparência, galeria, câmera com texto sobre a foto e envio ao WhatsApp.
- Retificação nova, equipamento com câmera e PDF, instalador refeito.
- Arquivo automático, relatório, desenho completo e equipamentos por categoria.

### ✅ Versões 0.4 e 0.5: "Checklist e leitura de fotos"
- Checklist de obra editável e gravação de áudio e vídeo nas notas.
- Catálogo de equipamentos e leitura de fotos.

📜 O histórico completo, com todos os detalhes técnicos, está no **[CHANGELOG](CHANGELOG.md)**.

## 🛠️ Para desenvolvedores

O núcleo é escrito em **Rust** (`core/`), compartilhado entre o PC e o Android. O PC usa **Tauri 2** com **React**, **TypeScript** e **Tailwind** (`desktop/`), e o Android usa **Kotlin** com **Jetpack Compose** e **Room** (`android/`).

```bash
# núcleo e testes
cargo test --workspace --release

# interface do PC
cd desktop/ui && npm ci && npm test && npm run build
```

O núcleo usa o [libjxl](https://github.com/libjxl/libjxl) v0.11.1 (JPEG XL). Baixe o código-fonte antes de compilar:

```bash
git clone --depth 1 --branch v0.11.1 --recursive https://github.com/libjxl/libjxl third_party/libjxl
```

(ou aponte `LIBJXL_SRC_DIR` para outra pasta). Para o login Google, copie `config/google.example.toml` para `config/google.local.toml` e preencha com os seus clientes OAuth; esse arquivo nunca vai para o Git. O Android compila com `android/gradlew assembleDebug`.

| Pasta | O que tem |
|---|---|
| `core/` | Núcleo em Rust: banco SQLite, regras, imagens (JPEG XL), Google Drive, planilhas e sincronização |
| `core-ffi/` | Ponte (UniFFI) do núcleo para o Android |
| `desktop/src-tauri/` | Programa do PC (comandos, Google, scanner, atualização, PDF) |
| `desktop/ui/` | Interface do PC em React e Tailwind, com os 4 idiomas |
| `android/` | App Android em Kotlin e Jetpack Compose |
| `installer/` | Instalador personalizado do Windows |
| `i18n/` | Textos nos 4 idiomas, para PC e Android |
| `docs/` | Decisões técnicas, segurança e capturas de tela |

Notas de segurança em [`SECURITY.md`](SECURITY.md) e [`docs/security.md`](docs/security.md). Não usamos GitHub Actions: as releases são geradas na máquina de quem mantém o projeto.

## 🤝 Código aberto: contribua!

Este projeto é de **código aberto**, sob a **[licença MIT](LICENSE)**. Você pode usar, estudar, modificar e distribuir à vontade, inclusive em projetos comerciais, desde que mantenha o aviso de direitos autorais.

Encontrou um bug? Tem uma ideia? Quer adaptar para outra profissão? **Toda contribuição é bem-vinda!**

1. Faça um **fork** do projeto.
2. Crie uma branch para a sua alteração: `git checkout -b minha-melhoria`
3. Faça o commit: `git commit -m "Adiciona tal coisa"`
4. Envie para o seu fork: `git push origin minha-melhoria`
5. Abra um **Pull Request** contando o que mudou.

Prefere só avisar? Abra uma **[Issue](https://github.com/giosepeluiz/project-obra-no-bolso/issues)**. Mais detalhes em **[CONTRIBUTING](CONTRIBUTING.md)**. Falhas de segurança devem ser enviadas em privado, como descrito em **[SECURITY](SECURITY.md)**.

## 👤 Autor

<table>
<tr>
<td>

Criado por **Giosepe Luiz dos Santos**, com a ajuda do **Anthropic Claude Opus 5.5**, do **Claude Sonnet 5.5** (Claude Code) e do **Google Gemini Neon**.

[![Instagram](https://img.shields.io/badge/Instagram-giosepeluiz-E4405F?style=flat-square&logo=instagram&logoColor=white)](https://instagram.com/giosepeluiz)
[![GitHub](https://img.shields.io/badge/GitHub-giosepeluiz-181717?style=flat-square&logo=github&logoColor=white)](https://github.com/giosepeluiz)
[![Facebook](https://img.shields.io/badge/Facebook-giosepeluiz-1877F2?style=flat-square&logo=facebook&logoColor=white)](https://facebook.com/giosepeluiz)
[![E-mail](https://img.shields.io/badge/E--mail-contato%40arqueirover.de-6ccb5f?style=flat-square&logo=maildotru&logoColor=white)](mailto:contato@arqueirover.de)

</td>
</tr>
</table>

## 💬 Para terminar

Se o Obra no Bolso te poupou uma volta até a obra (ou uma medida esquecida), deixe uma ⭐ no repositório: isso ajuda outras pessoas a encontrá-lo. **Privacidade:** sem servidor próprio, sem telemetria e sem anúncios; detalhes em [`PRIVACY.md`](PRIVACY.md). E se adaptar para a sua profissão, me conta!

<div align="center">

*Feito com ☕ entre o Brasil e Portugal.*

</div>
