# Política de Privacidade · Obra no Bolso

**Última atualização:** 2026-12-19

Esta política explica de forma direta como o **Obra no Bolso** trata os dados no aplicativo para computador (Windows, Linux e macOS) e Android, em conformidade com a **LGPD** (Brasil) e o **GDPR** (Portugal e União Europeia).

## 1. Responsável e contato
- **Desenvolvedor responsável:** Giosepe Luiz dos Santos
- **E-mail para contato:** `contato@arqueirover.de`

## 2. O que o aplicativo NÃO coleta
- O Obra no Bolso **não possui servidor próprio**.
- **Não** exige conta própria do aplicativo, **não** exibe anúncios, **não** inclui rastreadores e **não** coleta telemetria ou estatísticas de uso.

## 3. O que fica guardado no aparelho
- Obras, retificações, notas, desenhos, equipamentos, categorias, fotos, vídeos de acesso, gravações de áudio e vídeo das notas, documentos digitalizados em PDF, nomes dos técnicos, lista de equipamentos importada, miniaturas e preferências (tema, tamanho de fonte, idioma, logotipo da empresa) ficam guardados localmente neste aparelho em banco SQLite / Room e pastas privadas do aplicativo.
- Você pode funcionar **100% em modo local**, exportar seus dados ou apagar todos os dados locais em **Configurações**.

## 4. Conexões de rede (opcionais ou acionadas por você)
1. **Google Drive, Google Sheets e Google Picker (opcionais):** se você optar por conectar sua conta Google em Configurações, o aplicativo usa a permissão mínima `drive.file` para sincronizar suas obras e ler as planilhas selecionadas por você (somente leitura). Ver a lista de todas as suas planilhas é uma permissão à parte e opcional, só de leitura (`drive.metadata.readonly` e `spreadsheets.readonly`): o aplicativo pede ao Google apenas arquivos do tipo planilha, mostra os nomes na tela e lê somente a planilha escolhida. Essa permissão nunca é usada para gravar: nada é escrito fora da pasta do aplicativo. O acesso ocorre diretamente entre o seu aparelho e os servidores do Google.
2. **OpenStreetMap / Nominatim e mapas:** apenas quando você solicita a captura ou visualização de endereço/mapa na tela de Localização, enviando somente as coordenadas geográficas para obter o endereço aproximado ou blocos do mapa.
3. **Resolução de links curtos de mapa:** apenas quando você cola um link curto (ex.: `maps.app.goo.gl`), seguindo redirecionamentos HTTPS sem cookies para ler as coordenadas finais.
4. **Verificação de atualizações (builds publicadas):** consulta as releases oficiais no GitHub. O GitHub pode registrar o endereço IP da requisição conforme a política própria do serviço.
5. **Base de encastres:** sempre que o aplicativo abre (ou no intervalo escolhido em **Personalizar**: 1 vez por dia, 1 vez por semana ou só a pedido), e quando você toca em "Atualizar bases de dados", o aplicativo descarrega do Google Drive da marmoraria uma lista pública de medidas de equipamentos. Nada seu é enviado; como em qualquer descarga, o Google recebe o endereço IP do pedido. A cópia fica no aparelho e funciona sem internet.

## 5. Permissões no Android e no Windows
- **Câmera e armazenamento local:** usadas somente quando você abre a câmera para registrar fotos ou vídeos ou digitalizar um desenho técnico (no PC e no Android).
- **Microfone:** usado somente quando você grava uma nota de áudio ou de vídeo (ou um vídeo com áudio ativo). A gravação fica no aparelho.
- **Localização (GPS):** usada somente quando você toca em capturar localização na obra; nunca em segundo plano.
- **Localização no PC:** só quando você toca em capturar. Usa o serviço de localização do Windows, que pode consultar a Microsoft (por exemplo, com as redes Wi-Fi próximas) conforme as configurações do seu Windows.
- **Digitalizar em PDF (Android):** usa o digitalizador dos serviços do Google Play, que é baixado na primeira utilização. A imagem é tratada no aparelho; o módulo segue a política de privacidade do Google.
- **Fotos baixadas:** quando você toca em baixar, uma cópia vai para a pasta `Imagens/Obra no Bolso` (com o nome da obra ou do cliente). Essa cópia fica visível para outros aplicativos com acesso às suas fotos.
- **Enviar para o WhatsApp (Android):** só quando você toca no botão. O app entrega uma cópia do item ao WhatsApp; o contato é escolhido por você e, a partir daí, valem as regras do WhatsApp.

## 6. Serviços de terceiros
- **Leitura de texto em fotos:** feita no próprio aparelho (ML Kit no Android, OCR do Windows no PC). A foto e o texto não são enviados. No Android, o serviço de envio de métricas do ML Kit foi removido do aplicativo.
- **Google (Drive, Sheets, Picker, Sign-In):** https://policies.google.com/privacy
- **OpenStreetMap / Nominatim:** https://osmfoundation.org/wiki/Privacy_Policy

## 7. Dados de terceiros nas suas obras
Nomes de clientes, telefones e endereços cadastrados nas suas fichas ficam sob seu controle exclusivo neste aparelho e, caso conecte o Drive, na sua própria conta Google Drive. Como controlador desses dados profissionais, você pode editá-los, movê-los para a Lixeira ou excluí-los definitivamente a qualquer momento.

## 8. Direitos do usuário (LGPD e GDPR)
Como não mantemos cópias dos seus dados em servidores nossos, você exerce diretamente no próprio aplicativo (e na sua conta Google Drive, se conectada) os direitos de acesso, retificação, exportação (portabilidade) e eliminação.

## 9. Crianças
Aplicativo de uso profissional para medição em obra; não coleta dados de crianças nem de menores de idade.

## 10. Alterações nesta política
Qualquer mudança no tratamento de dados atualizará este arquivo e o texto exibido dentro de **Configurações › Privacidade** na mesma versão do aplicativo.
