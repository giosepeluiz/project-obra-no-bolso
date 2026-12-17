<div align="center">

<img src="assets/brand/symbol-256.png" alt="Ícone do Obra no Bolso" width="120" />

# Obra no Bolso

**Fotos, medidas, equipamentos e notas das visitas de obra, num só lugar, no celular e no computador.**

[![Versão](https://img.shields.io/badge/vers%C3%A3o-0.13.1%20BETA-blue)](CHANGELOG.md)
[![Licença](https://img.shields.io/badge/licen%C3%A7a-MIT-green)](LICENSE)
[![Windows](https://img.shields.io/badge/Windows-10%2F11-0078D6)](#-download)
[![Linux](https://img.shields.io/badge/Linux-x64-FCC624)](#-download)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84)](#-download)
[![Privacidade](https://img.shields.io/badge/telemetria-nenhuma-lightgrey)](PRIVACY.md)

[Download](#-download) · [Passo a passo](#-passo-a-passo) · [Histórico](#-histórico) · [Autor](#-autor)

</div>

---

## 👋 Olá!

### Por que ele existe

O **Obra no Bolso** foi criado para **marmoraria**, mas pode ser adaptado para qualquer profissão parecida. Ele é para o **medidor**: quem vai à casa do cliente tirar as medidas e, de quebra, precisa registrar informações, fotos, vídeos e tudo o mais que a obra exigir.

Na prática, muita gente (eu inclusive) usa o WhatsApp, o Telegram ou só a câmera do telefone para isso. Só que essas ferramentas não foram feitas para esse trabalho. Às vezes o servidor do Telegram ou do WhatsApp oscila e a informação se perde. Quando eu mesmo era medidor, usava muito o Telegram para registrar dados e já perdi informação por causa de instabilidade na rede. Outras vezes o problema é simples: esqueci de medir ou fotografar alguma coisa.

Por isso o app:

- **Guarda tudo no próprio aparelho**, sem depender de rede, de servidor ou de conta, para nada se perder no meio do caminho.
- **Traz um checklist**, para o medidor não sair da obra esquecendo nada.
- **Sincroniza o PC com o Android** (opcional, pelo seu Google Drive), para passar as informações do celular para o computador e seguir para o projeto final sem retrabalho.

Você abre a visita, tira as fotos, anota o que precisa e volta para casa com tudo organizado por obra.

Ainda está em **BETA**. Use, estranhe, me conte o que achou. Mas guarde cópia dos seus dados importantes.

---

## 📸 Como é

<div align="center">

| | |
|:--:|:--:|
| <img src="docs/screenshots/01-fotos.png" alt="Fotos da obra" width="420" /><br/>**Fotos** | <img src="docs/screenshots/05-equipamentos.png" alt="Equipamentos" width="420" /><br/>**Equipamentos** |
| <img src="docs/screenshots/04-notas.png" alt="Notas" width="420" /><br/>**Notas e alertas** | <img src="docs/screenshots/03-acesso.png" alt="Acesso à obra" width="420" /><br/>**Acesso à obra** |
| <img src="docs/screenshots/07-conferencia.png" alt="Conferência" width="420" /><br/>**Conferência** | <img src="docs/screenshots/08-relatorio.png" alt="Relatório" width="420" /><br/>**Relatório em PDF** |

</div>

> Os dados das imagens são inventados, só para mostrar a tela. Mais capturas em [`docs/screenshots`](docs/screenshots).

---

## 🛠️ O que ele faz

- **Funciona no seu aparelho, sem internet:** dados em SQLite (PC) e Room (Android). Nada de servidor próprio, anúncio ou telemetria.
- **Google Drive opcional:** conecte sua conta nas Configurações para sincronizar obras, fotos, notas e configurações entre PC e Android. O app só pede acesso aos arquivos que ele mesmo cria (`drive.file`), nunca ao seu Drive inteiro.
- **Agenda das suas planilhas Google (somente leitura):** importa as visitas de hoje e futuras do técnico escolhido. O app nunca escreve na planilha.
- **Fotos leves e sem perda:** guarda as fotos em JPEG XL e devolve o JPEG original, idêntico byte a byte, quando você exporta.
- **Acesso à obra:** fotos e vídeo do caminho até a porta, com opção de silenciar o áudio, e um aviso que aparece nas notas.
- **Desenho técnico:** até 3 croquis ou plantas por obra, por foto, câmera/scanner de documentos (Android) ou scanner WIA (PC).
- **Equipamentos:** base de encastres para placas, pias e fornos, sugestão por marca/modelo/referência, leitura da etiqueta por foto e medidas sempre em `cm` com ponto decimal.
- **Bancada e conferência:** rodatampos, rasgos, escorrimento, doseador, triturador, tomada de bancada, mais um checklist de conferência com assinatura do cliente.
- **Prédios com apartamentos:** ordenação natural (`R/C`, `1º ESQ`, `2º DTO`…) e equipamentos por prédio ou por apartamento.
- **Coordenadas sem susto:** lê links do Google Maps, Waze e Apple Maps, e avisa quando a coordenada parece estar sem o sinal de menos.
- **Nada some de primeira:** apagar manda para a Lixeira, e esvaziar pede confirmação digitando `LIMPAR`. Arquivo automático das obras antigas.
- **Do seu jeito:** 3 temas, tamanho de fonte ajustável e 4 idiomas (português do Brasil e de Portugal, inglês e espanhol).
- **Relatório em PDF** e **exportação para pasta** com tudo organizado e um resumo em texto.

### 🖥️ PC × 📱 Android

| | PC (Windows e Linux) | Android |
|---|:--:|:--:|
| Cadastro de obras, notas e equipamentos | ✅ | ✅ |
| Câmera em sequência, zoom e lanterna | ➖ | ✅ |
| Scanner de documentos / desenho técnico | WIA (scanner) | câmera |
| Exportação para pasta da obra | ✅ | ➖ |
| Envio para o WhatsApp | ➖ | ✅ |
| Google Drive e planilhas | ✅ | ✅ |
| Funciona sem internet | ✅ | ✅ |

---

## ⬇️ Download

Os arquivos prontos ficam na aba **[Releases](../../releases)**. PC e Android usam o mesmo número de versão.

| Sistema | Arquivo | Observação |
|---|---|---|
| Windows 10/11 (x64) | `ObraNoBolso-0.13.1-windows-x64-setup.exe` | Instalador com assistente. |
| Windows 10/11 (x64) | `ObraNoBolso-0.13.1-windows-x64-portatil.zip` | Extraia e execute, sem instalar. |
| Linux (x64) | `ObraNoBolso-0.13.1-linux-x64.tar.gz` | Pacote portátil, veja abaixo. |
| Android 8.0 ou superior | `ObraNoBolso-0.13.1-android-debug.apk` | Precisa permitir a instalação de fontes desconhecidas. |

Cada release traz também `checksums.sha256` e a lista de componentes (`sbom-cyclonedx.json`).

> **Aviso do Windows:** nesta fase beta os programas ainda não têm assinatura digital paga. Se aparecer "O Windows protegeu o computador", clique em **Mais informações → Executar assim mesmo**.

### 🐧 No Linux

1. Instale as dependências (Debian/Ubuntu):

   ```bash
   sudo apt install libwebkit2gtk-4.1-0 libgtk-3-0 libayatana-appindicator3-1
   ```

2. Extraia e execute:

   ```bash
   tar xzf ObraNoBolso-0.13.1-linux-x64.tar.gz
   cd ObraNoBolso-0.13.1-linux-x64
   ./obra-no-bolso
   ```

No Fedora, use `sudo dnf install webkit2gtk4.1 gtk3 libayatana-appindicator-gtk3`. Os dados ficam na pasta `data` ao lado do programa; para guardá-los no perfil do usuário, apague o arquivo `.portable`. A digitalização com scanner (WIA) é só do Windows.

### Conferir o arquivo baixado

```powershell
Get-FileHash .\ObraNoBolso-0.13.1-windows-x64-setup.exe -Algorithm SHA256
```

No Linux: `sha256sum -c checksums.sha256`.

---

## 🚀 Passo a passo

1. **No PC:** clique em **Adicionar Retificação**, preencha cliente, FO e morada. Se usar planilha, importe a agenda em **Configurações → Opções do app**.
2. **Na obra (Android):** abra a visita, tire as fotos, registre o acesso, adicione os equipamentos e as medidas em `cm`, digitalize o desenho técnico, passe pela conferência, marque a localização em frente à porta e conclua.
3. **De volta à oficina (PC):** sincronize, revise notas e fotos, gere o relatório em PDF ou use **Exportar para pasta da obra**.

---

## 🧑‍💻 Para desenvolvedores

Projeto em Rust (núcleo compartilhado, `core/`), Tauri 2 com React e Tailwind no PC (`desktop/`) e Kotlin com Jetpack Compose no Android (`android/`).

```bash
# núcleo e testes
cargo test --workspace --release

# interface do PC
cd desktop/ui && npm ci && npm test && npm run build
```

O núcleo usa o [libjxl](https://github.com/libjxl/libjxl) v0.11.1. Baixe o código-fonte e aponte para ele antes de compilar:

```bash
git clone --depth 1 --branch v0.11.1 --recursive https://github.com/libjxl/libjxl third_party/libjxl
```

(ou defina `LIBJXL_SRC_DIR` com outra pasta). Para o login Google, copie `config/google.example.toml` para `config/google.local.toml` e preencha com os seus clientes OAuth. Esse arquivo não vai para o Git. O Android é compilado com `android/gradlew assembleDebug`.

Notas de segurança em [`SECURITY.md`](SECURITY.md) e [`docs/security.md`](docs/security.md).

## 🤝 Contribua

Achou um erro ou tem uma ideia? Abra uma *issue*. Veja [`CONTRIBUTING.md`](CONTRIBUTING.md). Falhas de segurança devem ser enviadas em privado, como descrito em [`SECURITY.md`](SECURITY.md).

---

## 📜 Histórico

O registro completo de mudanças está em [`CHANGELOG.md`](CHANGELOG.md).

---

## ✍️ Autor

Desenvolvido por **Giosepe Luiz dos Santos**, com colaboração de Claude Opus, Claude Sonnet 5.5 (Claude Code) e Gemini e ferramentas de criação.

| | |
|---|---|
| Instagram | [@giosepeluiz](https://instagram.com/giosepeluiz) |
| GitHub | [giosepeluiz](https://github.com/giosepeluiz) |
| Facebook | [giosepeluiz](https://facebook.com/giosepeluiz) |
| E-mail | contato@arqueirover.de |

---

## 🏁 Para terminar

- **Licença:** MIT ([`LICENSE`](LICENSE)). Uso livre e código aberto, com os créditos preservados.
- **Privacidade:** sem servidor próprio, sem telemetria e sem anúncios. Detalhes em [`PRIVACY.md`](PRIVACY.md), conforme LGPD e GDPR.
- Se o app te poupou uma volta até a obra, já valeu. 🙂
