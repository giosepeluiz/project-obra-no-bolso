# Histórico de alterações (CHANGELOG)

Formato baseado em [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/), com versionamento `MAIOR.MENOR.CORREÇÃO`.

## [0.21.0] - 2026-12-22

### Adicionado
- **Nota desenhada em tela inteira (PC e Android):** a folha ocupa a tela toda e as ferramentas flutuam nos cantos. Traz vários pincéis, paleta suave, régua de espessura, pressão da caneta, formas, borracha, desfazer e refazer, e folha branca, quadriculada ou pautada. O desenho salvo continua de onde parou. No celular, as ferramentas giram com o aparelho e a folha não.
- **Nota escrita com formatação (PC e Android):** título, subtítulo, negrito, itálico, sublinhado, riscado, tamanhos, letras, cores, marca-texto e listas. Manter pressionada uma nota copia o texto sem formatação.
- **Enviar a obra inteira pelo WhatsApp (PC e Android):** quatro passos (desenho técnico, equipamentos, fotos da obra e acesso), com um anel de progresso. O que a obra não tem fica apagado, e muitos arquivos vão em partes. No PC, os arquivos ficam copiados para colar com Ctrl+V.
- **Etiqueta ao vivo (PC e Android):** toque nas palavras da etiqueta por cima da câmera para usar no equipamento. Se o modelo estiver na lista de encastres, o app preenche sozinho. No PC serve a webcam ou uma foto, e a leitura do texto só funciona no Windows.
- **Escolher a planilha dentro do app (PC e Android):** lista com busca, só com planilhas do Google. É uma permissão à parte, opcional e só de leitura, explicada antes de ser pedida: nada é gravado fora da pasta do app no Drive. Quem não quiser continua a escolher pela janela do Google.
- **Seleção com retângulo (PC):** arraste o mouse na galeria para marcar várias fotos.
- **Apartamentos dentro do prédio (PC e Android):** o prédio abre na lista de apartamentos, e cada apartamento é uma obra completa, com as suas fotos, equipamentos, checklist, notas, acesso e conferência. Dá para adicionar vários de uma vez, escrevendo os nomes ou preenchendo por andares e lados. Nome repetido, vazio ou longo demais é recusado com aviso, sem criar nada pela metade.
- **Autocompletar de apartamentos:** ao escrever, o app sugere o nome completo e o próximo da sequência, no padrão que o prédio já usa: bloco (letra ou número), andar e lado (ESQ, DTO, FRT, FRT-ESQ, FRT-DTO), letras (2A, 5B) ou números (101, 102). Um toque adiciona à lista e já sugere o seguinte.
- **O prédio vale para todos:** equipamentos, checklist, material, dados e localização postos no prédio aparecem em todos os apartamentos, e uma mudança no prédio chega a todos.
- **Diferente só neste apartamento:** em cada equipamento do prédio, **Diferente neste apartamento** cria uma cópia só dele e **Não tem neste apartamento** tira da lista. **Voltar ao do prédio** desfaz. No checklist e nos dados, basta mudar no apartamento; pôr o mesmo valor do prédio volta a segui-lo.
- **Resumo do prédio:** quantos apartamentos estão concluídos e, em cada um, o que tem de diferente. A busca da lista encontra o prédio pelo nome do apartamento.

### Mudado
- **Ícones próprios em todo o sistema (PC e Android):** um conjunto só, igual nos dois.
- **Barras laterais do PC:** podem ser recolhidas.
- **Baixar todos os anexos em pastas (PC):** escolha a pasta do projeto e o app separa tudo em FOTOS DE OBRA, EQUIPAMENTOS, ACESSO À OBRA, ENCOMENDA (projeto em obra), MEDIDAS (desenho técnico) e NOTAS. Cria as que faltam e nunca sobrescreve um arquivo. Num prédio, cada apartamento vai para a pasta dele: o app reconhece as que já existem, mesmo escritas de outro jeito ("1 Esquerdo", "Apto 1-ESQ", "BLOCO A/1 ESQ"), e cria as que faltam em maiúsculas ("1º ESQ", "RC DTO", "BLOCO A 2A").
- **Ordem dos apartamentos (PC e Android):** sempre crescente (bloco, andar e lado), mesmo medidos fora de ordem ou escritos de outro jeito ("2 ESQ", "2º Esquerdo"). Dá para trocar por decrescente, ordem de medição ou por concluir primeiro; a escolha vale no PC e no celular.
- **Datas da obra:** cada obra passa a guardar por dentro a data da medição (primeira foto, vídeo ou desenho), junto das de criação, alteração e conclusão, sempre em UTC e iguais no PC e no celular. Corrigida a data de conclusão, que não era lida ao vir do outro aparelho.
- **Correção dos nomes ao adicionar apartamentos (PC e Android):** erros de digitação são acertados ("2 esqerdo" vira "2º Esquerdo", "bolco a rc dto" vira "Bloco A R/C DTO"). A janela mostra o que mudou antes de adicionar.
- **Galeria do prédio por apartamento (PC e Android):** o filtro "Apartamento", na mesma linha do "Tipo de foto", mostra as fotos de todos, só as do prédio ou as de um apartamento. Em "Todos", cada miniatura diz de que apartamento é. Com um apartamento escolhido, as fotos novas vão para ele.
- **Fotos mais nítidas (Android):** a câmera espera o foco e a luz acertarem antes do clique e usa o tratamento de imagem do fabricante (automático ou HDR), quando o aparelho tem e ele não tira zoom, lente, exposição ou foco. Se ficar lento, o app volta sozinho ao modo normal. O som do clique sai no momento exato da foto.
- **Pasta no Drive:** a pasta de cada apartamento fica dentro da pasta do prédio.
- **Apartamentos já criados:** os que eram só um nome dentro do prédio viram obras completas ao abrir o app.
- **Arquivo e Lixeira:** os apartamentos acompanham o prédio. Restaurar um apartamento traz também o prédio; apagar o prédio de vez apaga os apartamentos dele.

### Corrigido
- **Nota, equipamento ou desenho editado nos dois aparelhos ao mesmo tempo (PC e Android):** as mudanças são juntadas parte a parte, em vez de uma apagar a outra.
- **Alteração feita durante o envio ao Drive:** já não se perde nem fica por enviar.
- **Texto na câmera (Android):** ao deitar o celular, o texto gira junto e fica no mesmo canto em que vai sair na foto, também com a rotação automática desligada. Na foto deitada ele sai do mesmo tamanho que na foto em pé.
- **Equipamento excluído voltava no outro aparelho:** a exclusão feita no Android agora chega ao PC, e a feita no PC chega ao Android.
- **Blocos numerados fora de ordem:** o BLOCO 10 aparecia antes do BLOCO 2.
- **Duas obras com o mesmo nome misturavam-se no Drive (PC e Android):** usavam a mesma pasta e uma gravava por cima da outra. Agora cada obra tem a sua, e as que já estavam juntas separam-se sozinhas. Apagar uma nunca leva a pasta da outra.
- **PC e celular mexendo na mesma obra ao mesmo tempo:** perdia-se o que um dos dois tinha mudado. Agora os dados e o checklist juntam-se campo a campo; se os dois mudarem o mesmo campo, vale o mais recente. Uma obra concluída não volta a "em obra" por uma mudança feita no outro aparelho.
- **Foto ou nota apagada voltava do outro aparelho (PC e Android).**
- **Desenho editado num aparelho não mudava no outro (PC e Android).**
- **Dados do PC que o celular apagava ao enviar (Android):** o tipo de instalação e o nome original dos anexos.
- **E-mail anexado (.eml):** ia para o Drive e abria no celular como se fosse um PDF.
- **Apartamento com nome de pasta do app** (por exemplo "NOTAS"): ganha a sua própria pasta.

## [0.20.0] - 2026-12-22

### Adicionado
- **Conferência guiada (Android):** a tela diz o que fazer antes de sair da obra. Um anel mostra quanto falta, o **próximo passo** aparece em destaque com uma dica do que conferir e os botões **Conferido** e **Depois**, o resto vem por grupo com ícones e os já conferidos ficam recolhidos.
- **PDF na galeria (PC):** os PDFs da obra e dos equipamentos entram na galeria junto das fotos, com um selo **PDF** no canto. Abrem no visor (setas do teclado incluídas), têm menu no botão direito (Abrir PDF, Baixar, Copiar, Copiar endereço) e entram na seleção com Ctrl/Shift, no download e no ZIP. Duplo clique ou "Abrir PDF" abre no leitor do Windows.
- **Pasta da obra no Drive em Projeto (PC e Android):** quando a planilha tem o link da pasta da obra (coluna LINK), aparece em Projeto um botão **Abrir no Drive**. Sem planilha ou sem link, nada muda. Só links do Google Drive em https são aceitos.
- **Tela de processando nos downloads (PC):** enquanto prepara um download ou exportação, a tela fica desfocada com um carregando; volta ao normal quando aparece o aviso.

### Mudado
- **Tudo em dia ao abrir (PC e Android):** sempre que o app abre, ele procura atualização do app, a base de encastres, a planilha e o Google Drive. Se houver versão nova, aparece um aviso (no PC, com o botão **Ver atualização**). Sem internet ou sem conta, cada verificação falha em silêncio.
- **Menu em leque com desfoque (Android 12 ou mais novo):** o fundo fica desfocado em vez de escuro.
- **Pastas da obra no Drive:** FOTOS DA OBRA, PROJETO DE OBRA, RASCUNHO (desenhos técnicos), EQUIPAMENTOS, ACESSO À OBRA e NOTAS. A pasta ENCOMENDA deixou de ser criada: os PDFs vão para a pasta do projeto, do equipamento ou das fotos da obra. As pastas que já existem só trocam de nome, sem mover arquivos.
- **Bandeja sempre recolhida ao abrir uma obra (Android):** se a seção ativa estiver na linha escondida, a seta fica na cor de destaque.

### Corrigido
- **Base de encastres não atualizava:** o app continuava lendo a cópia do JSON antigo, que por ter menos de um dia nem deixava buscar a API. Agora só a API vale: a cópia antiga é descartada e, sem a API configurada, o app avisa em vez de voltar ao arquivo antigo.
- **Shift na galeria do PC:** marcava o intervalo só em alguns casos. Agora funciona a partir de qualquer foto, também pela caixinha e depois de abrir uma foto, como no Explorador do Windows.
- **PDF que não abria e sem menu no botão direito (PC):** os cartões de PDF (Projeto em obra e equipamentos) agora abrem no clique e têm menu.

## [0.19.0] - 2026-12-21

### Adicionado
- **Nova base de encastres (PC e Android):** a lista de medidas vem da nova API, só de leitura. Ganhou a categoria **torneiras**. A chave de acesso fica fora do código público e entra só na hora de compilar.
- **Botão flutuante no lugar do botão central (Android):** fica no canto inferior direito e muda conforme a seção. Quando há várias opções (Notas, Acesso), abre um menu em leque ao redor dele.
- **Barra inferior nova (Android):** até 10 seções em duas linhas de 5. Vem recolhida, mostrando só a linha de cima, e abre pela seta ou arrastando para cima. O item tocado dá um pulinho e acende, como uma aba.
- **Personalizar a barra (Android):** escolha por miniaturas entre duas linhas ou uma linha com rolagem, quais seções aparecem e a ordem, **arrastando e soltando**. A escolha sincroniza pelo Drive.
- **Checklist redesenhado (Android):** resumo "marcados / total", atalho para os equipamentos e cartões em duas colunas com ícone. Os itens com lado usam um seletor Esquerda/Direita.
- **Total da base padrão (PC e Android):** em Personalizar aparecem quantos equipamentos tem a base padrão e quantos você somou. Um ícone mostra se a base foi baixada, ainda não foi ou está atualizando.
- **Projeto em obra (Android e PC):** nova parte em Anexos para o projeto impresso que está na obra e não chegou por e-mail. No Android digitaliza em PDF; no PC aparece para consulta. No Drive fica na pasta PROJETO EM OBRA.
- **PDF digitalizado no equipamento fica no equipamento (Android e PC):** aparece junto das fotos dele, como uma miniatura. A contagem diz "1 foto", "3 fotos" ou, havendo PDF, "2 anexos".

### Mudado
- **Interruptores elásticos (Android):** a bolinha estica e volta ao mudar, em todo o app.
- **Cores iguais às do PC (Android):** seleções e chips usam o azul claro do app, e não mais o roxo padrão do Android.
- **Configurações com mais respiro (Android):** seções mais separadas, títulos maiores e botões de exemplo lado a lado.

### Corrigido
- **Equipamento duplicado ao editar (Android):** voltar da câmara ou do digitalizador abria o formulário como equipamento novo e o Confirmar criava uma cópia.
- **Notas e equipamentos da planilha duplicados entre PC e Android:** o que nasce da planilha passa a ter o mesmo id nos dois aparelhos, e o Drive junta em vez de duplicar.
- **Medida repetida no nome** ("(encastre 56×49) … (encastre 56×49)") quando o texto da planilha já trazia a medida ou a referência.
- **Envio travado (Android):** um erro numa obra parava o envio de todas; agora as outras seguem e o aviso diz qual obra falhou.
- **Confirmação "vazia" ao editar um equipamento (Android):** tinha só "Editar?" e o ícone de lixeira. Agora diz o que vai ser guardado, usa o lápis e nem aparece quando nada mudou.

## [0.18.0] - 2026-12-21

### Adicionado
- **Atualizar também a planilha (PC e Android):** o botão de atualizar da tela inicial sincroniza o Drive e, se houver planilha vinculada, relê a agenda dela. Se a planilha der erro, aparece o aviso.
- **Arquivo com Lixeira, filtrar, agrupar, ordenar e selecionar (PC e Android):** cada obra arquivada tem **Desarquivar** e o ícone da **Lixeira** (com confirmação de segurar). O Arquivo ganhou os mesmos botões de filtrar, agrupar, ordenar e selecionar da lista principal, com Desarquivar e Lixeira para as marcadas. No Android, segurar uma obra liga a seleção.
- **Ctrl e Shift como no Windows (PC):** no Arquivo, na lista de obras e na galeria de fotos, Ctrl + clique marca ou desmarca o item e Shift + clique marca todo o intervalo desde o último clicado. Na lista de obras, isso liga a seleção sem precisar do botão.
- **Escolher planilha numa janela do app (Android):** a lista mostra as planilhas do seu Drive que o app já pode ler, com a conta Google que você já conectou. O seletor do Google só abre para procurar uma planilha nova (é o único jeito de liberar uma planilha sem pedir acesso ao Drive inteiro).

### Mudado
- **Login no PC volta para o app:** depois de entrar com a conta Google no navegador, o Obra no Bolso vem para a frente e mostra "Login feito com sucesso". A aba do navegador tenta se fechar sozinha; se o navegador não deixar, ela só diz que pode ser fechada.
- **APK de lançamento (Android):** o arquivo distribuído deixa de ser de depuração. É assinado com a mesma chave de antes (atualiza por cima, sem desinstalar e sem perder nada) e não é mais depurável, o que diminui o aviso do Play Protect. Vale para todas as próximas versões.

## [0.17.0] - 2026-12-21

### Adicionado
- **Girar fotos pelo botão direito (PC):** "Girar para a direita" e "Girar para a esquerda" na galeria. Com fotos marcadas, gira todas de uma vez. O próprio arquivo da foto e a miniatura giram, sem perder qualidade: no JPEG e no JPEG XL só muda a marcação de orientação, e o JPEG XL é refeito e conferido byte a byte. Baixar, copiar, compartilhar e imprimir já saem na posição nova.
- **Foto girada vai para o Drive e para o Android:** o arquivo girado sobe na próxima sincronização e a versão antiga só vai para a lixeira do Drive (recuperável por 30 dias) depois de a nova ser confirmada. O Android baixa a versão nova, confere o checksum e só então troca a foto que tinha.

### Corrigido
- **Foto tirada com o celular deitado saía virada (Android):** a câmera agora usa o sensor de orientação do aparelho, e não a posição da tela. Com a rotação automática da tela desligada, a foto (e o vídeo) sai na posição em que o celular estava. Perto da diagonal, a posição só troca depois de uma folga, para não ficar alternando.

## [0.16.0] - 2026-12-19

### Adicionado
- **Prazo do Arquivo (PC e Android):** em Personalizar, escolha depois de quanto tempo a obra sai da lista e vai sozinha para o Arquivo: **nunca**, 1 dia, 2 dias (padrão), 7, 15 ou 30 dias. No Arquivo ela continua 15 dias antes da Lixeira. Arquivar à mão no PC vale mesmo com "nunca", e a contagem até a Lixeira começa nesse momento.
- **Baixar pelo botão direito na galeria (PC):** "Baixar" para a foto ou o vídeo clicado e, com fotos marcadas, "Baixar selecionadas" e "Baixar ZIP".
- **Ctrl + roda do mouse na galeria (PC):** aumenta ou diminui as miniaturas, e o tamanho fica guardado.
- **Preferências sincronizadas entre PC e Android:** tema, tamanho da fonte, idioma, animações, técnico da agenda e tudo de Personalizar (nome do código, checklist de conferência, sincronização, base de encastres e prazo do Arquivo) passam a andar entre os aparelhos por um arquivo próprio no Drive (`_CONFIG/preferences.json`). Cada opção guarda quando foi mudada, e vale a mudança mais recente. O que é de um aparelho só (layout do PC, dados móveis, conta Google) continua local. Na primeira sincronização, as opções que já tinham sido mudadas no PC prevalecem; as que estão no padrão no PC e foram mudadas só no Android ficam como estão em cada aparelho até a próxima mudança.
- **Conta Google com nome, e-mail e foto (PC):** as Configurações mostram a conta ligada com a foto de perfil, e o botão **Reconectar à conta Google** refaz o login sem apagar nada. Se o Google pedir para entrar de novo, aparece um aviso e a barra mostra "Drive: reconectar".

### Mudado
- **Barra de ações da galeria fixa (PC):** selecionar todas, filtro, contagem, baixar, ZIP, excluir e modos de visualização ficam presos no topo ao rolar.
- **Com uma foto marcada, clicar marca (PC):** a partir da primeira foto selecionada, clicar em outra marca ou desmarca em vez de abrir. No Android já era assim.
- **Barra de ícones sempre visível (PC):** só a lista de obras recolhe, pelo botão « no topo dela; para reabrir, use o botão no fim da barra de ícones ou clique em Obras, Arquivo ou Lixeira.

### Corrigido
- **Desarquivar (e arquivar) vale em todos os aparelhos:** antes, desarquivar no PC não chegava ao celular e, no sentido contrário, o PC podia manter a obra no Arquivo. Agora vale o que foi feito por último, em qualquer aparelho.
- **Configurações entre aparelhos:** PC e Android gravavam o `config.json` do Drive em formatos diferentes, um por cima do outro, e nenhum dos dois lia o arquivo. As preferências agora usam o arquivo novo, que os dois leem.
- **Copiar o arquivo original no PC:** o programa não trava mais nem pisca uma janela de terminal. O mesmo vale para compartilhar e imprimir.

## [0.15.0] - 2026-12-19

### Mudado
- **Confirmar segurando o botão (PC e Android):** acabou a confirmação dupla e a escrita de "LIMPAR" para esvaziar a Lixeira. Para apagar (ou confirmar uma alteração em algo já guardado), segure o botão vermelho até a barra encher. Um toque rápido não apaga nada e mostra um aviso "segure para confirmar". No teclado do PC, segurar Enter ou Espaço também funciona; no Android, o leitor de tela aceita o toque longo.
- **Barra do topo da obra (Android) mais limpa:** o nome da obra ocupa a largura toda, com a origem e o estado do Drive numa linha pequena embaixo. Início e Conferência foram para o menu ⋮.
- **Ajustes no Android:** as abas mostram só os ícones (o nome continua para o leitor de tela). A atualização do app passou para **Sobre** e a aba **Privacidade** ganhou um texto novo, mais claro, em blocos: o que o app não faz, o que fica no aparelho, quando usa a internet, permissões, o que sai do app só por você e os seus direitos.
- **Personalizar:** o tempo de sincronização passou a ser uma lista suspensa no Android (como no PC).
- **Visual novo no Android:** barra de baixo mais limpa, com cantos arredondados, um traço sobre o destino ativo e o botão **+** central maior e em destaque (sem texto). O botão **Início** voltou para a barra do topo da obra. Cartões brancos no tema claro, bem separados do fundo.
- **Visual novo no PC:** barra de ícones à esquerda (logotipo, **+** em destaque, Obras, Arquivo, Lixeira e Configurações), com a lista e a obra em painéis arredondados.
- **Menus e submenus (PC e Android):** fundo elevado, borda e sombra, para não se misturarem com a tela atrás, sobretudo no tema escuro.
- **Abas da obra no PC sem barra de rolagem:** quando não cabem, aparecem setas nas pontas e a roda do mouse anda para os lados.
- **Tela Sobre:** créditos atualizados (Claude Opus 5.5, Claude Sonnet 5.5 e Google Gemini Neon).

### Adicionado
- **Excluir equipamento no Android:** pelo ícone de lixeira na edição do equipamento ou segurando o equipamento na lista (menu Editar/Excluir). As fotos dele continuam na galeria e a exclusão segue para o Drive sem voltar na sincronização.
- **Atualização da base de encastres (PC e Android):** em Personalizar, escolha quando baixar a lista de medidas: **sempre que o app abre (padrão)**, 1 vez por dia, 1 vez por semana ou só quando pedir.
- **Seções da obra numa barra à direita (PC):** em Personalizar, escolha com miniaturas entre abas no topo (padrão) ou barra à direita, que também recolhe para só ícones.
- **Barras recolhíveis e tamanho proporcional (PC):** a barra de ícones e a lista de obras podem ser recolhidas. As larguras acompanham o tamanho da janela e as divisórias ajustam cada bloco dentro de um mínimo e um máximo (duplo clique volta ao padrão). Essas escolhas valem só para o computador.

### Corrigido
- **Planilha:** células como "OBRA", "DO CLIENTE", "SIM" ou "X" não criam mais um equipamento vazio. O equipamento só é criado quando a planilha traz um dado real (modelo ou medida de corte); a tomada continua marcada quando a célula indica que há tomada.
- **Formulário de equipamento (Android):** ao trocar a categoria à mão (por exemplo, de lava-loiça para placa), os dados que tinham vindo da base para a outra categoria são limpos, e as fotos tiradas no formulário ficam ligadas a esse equipamento, sem se misturarem com as de outra categoria.

## [0.14.0] - 2026-12-17

### Adicionado — Personalizar (PC e Android)
Nova aba **Personalizar** nas Configurações: a pessoa ou a empresa adapta o app ao próprio trabalho. **Quem não mudar nada continua com o comportamento de sempre.**
- **Nome do código da obra:** o "FO" pode virar OS, Pedido ou qualquer outro nome de até 16 caracteres, ou ficar vazio (aparece só o número). Com outro nome, o código aceita letras e `. - / _` (até 12 caracteres); no padrão "FO" continua só número. Vale no nome automático da obra, nos formulários, na lista, no relatório e na legenda da assinatura.
- **Base própria de equipamentos:** importe JSON, CSV ou Excel (.xlsx). O que for importado é **somado** à base oficial, nunca a substitui (se repetir categoria, marca e modelo, vale o importado). Há download de **exemplo em JSON e em Excel, no idioma do app**, e um botão para remover só a base própria.
- **Checklist de conferência editável:** renomear, ocultar/mostrar, reordenar, adicionar itens e grupos próprios e restaurar a lista padrão. A aba Conferência e o relatório seguem a lista escolhida.
- **Tempo de sincronização:** automático (padrão), 5, 15, 30 ou 60 minutos, **1 vez por dia ao abrir o app** ou só quando a pessoa pedir.
- **Planilha modelo para baixar:** a planilha de retificações crua (semanas, dias, colunas e aba MODELO), com o logotipo do app, sem scripts e sem nomes de técnicos.
- **Logotipo da empresa** passou da aba Aparência para a aba Personalizar.
- **Botão direito na lista de obras (PC):** Editar, Selecionar, Arquivar e Excluir (com dupla confirmação); em seleção múltipla vale para todas as marcadas.

### Adicionado
- **Galeria unificada "Fotos e vídeos" com filtros dinâmicos (PC e Android):** filtro padrão **Todas** com seletor para **Fotos da obra**, **Acesso à obra**, **Vídeos** (quando houver) e filtros dinâmicos por categoria de equipamento adicionada (ex.: Lava-loiça, Placa).
- **Vídeos na galeria e gravação direta pela câmera:** alternância **Foto | Vídeo** na câmera do Android (com timer e controle de áudio) e miniaturas grandes com player integrado dentro do programa no PC.
- **Câmera Android aprimorada:** som ao capturar foto (`SHUTTER_CLICK`), contador de fotos maior e destacado com miniatura deslocada, e adaptação por `WindowInsets.safeDrawing` removendo o diálogo modal da câmera de equipamentos (corrige controles ocultos na borda inferior).
- **Tela dedicada de Equipamentos no Android e melhorias em PC/Android:** formulário em tela cheia no Android; campo **Equipamento** editável com sugestões da base; seção colapsável **Adicionar informações** agrupando Marca, Modelo e Referência; **Observação** convertida em Nota vinculada em **Notas**; indicador de quantidade de fotos nos cartões e até 4 miniaturas clicáveis (a 4ª exibindo `+N` e abrindo a galeria filtrada na categoria).
- **Navegação aprimorada no Android:** seta **Voltar** retorna à tela anterior (pilha de histórico de seções), novo ícone **Início** na barra superior volta à lista de obras e título longo exibe reticências (`...`) em uma linha.
- **Swipe na galeria e reordenação de Notas (PC e Android):** arrastar para os lados navega entre fotos no visor e arrastar blocos de notas permite reordenar sem poluição visual (sincronizado via campo `order`).
- **Menu de contexto no PC (botão direito):** opções personalizadas para **Copiar** (imagem original, arquivo de vídeo ou texto da nota), **Copiar endereço** do Drive (com aviso de acesso privado), **Compartilhar** via Windows e **Imprimir** (fotos e notas), além de conversão interna de miniaturas na pasta `_thumbnails` (320px/360px) e cache em memória apenas das imagens abertas unitariamente.
- **Detecção otimizada nas colunas da planilha (PC e Android):** reconhecimento ampliado de colunas/aliases (`OBS`/`OBSERVAÇÕES`, `LOCALIZAÇÃO`/`GPS`, `ENDEREÇO`, `LAVA LOICA`/`CUBA`, `TOMADAS`, `MEDIDAS`, `ESPESSURA`), pré-preenchimento inteligente de **Placa**, **Lava-loiça** e **Tomada de bancada** (modelo, origem cliente/empresa, medida de corte, instalação normalizada e ativação automática do item Tomada), extração de URLs/coordenadas do texto da morada e envio automático de observações/pormenores para **Notas**.

### Corrigido
- **Android:** o app travava ao atualizar da 0.13.1 ("Migration didn't properly handle: fotos"): o banco novo esperava um valor padrão que a migração não criava nas colunas `equipamentoId` e `notaId`. Corrigido; os dados existentes são mantidos.
- **Textos do Android:** recuperados os textos próprios do Android que a geração automática de idiomas tinha trocado por textos do PC (`localização do Windows`, espaços do conector "e") e os marcadores `%1$d` que tinham virado `{n}` e apareciam literalmente na tela.
- **Deduplicação de obras vindas da planilha entre dispositivos:** PC e Android passaram a gerar ID canônico determinístico (`sheet-<hash>`) e a remover rascunhos locais duplicados (`soPlanilha`) quando outro aparelho edita e envia a obra para o Google Drive (Room v11 com migração automática `10 -> 11`).

## [0.13.1] - 2026-12-17

### Segurança
- **Atualização no PC e no Android:** só baixa arquivos de release do próprio repositório no GitHub (HTTPS, sem credenciais na URL, redirecionamentos só para hosts do GitHub) e recusa pacotes acima de 400 MB.
- **Dependências:** `zip` 2 → 9 (corrige 6 avisos, entre eles links simbólicos e bits SUID na extração) e `rusqlite` 0.32 → 0.41 (SQLite embutido corrigido, CVE-2026-119375). Ferramenta de testes `vitest` 5 (zera os avisos do `npm audit`).

### Corrigido
- Teste de atualização dependia do armazenamento local do ambiente de teste; agora define o valor explicitamente.

## [0.13.0] - 2026-12-17

### Alterado
- **Padronização integral de código e JSON em inglês (com compatibilidade retroativa):** todos os arquivos, pastas, módulos Rust (`core/src/*`, `desktop/src-tauri/src/*`), componentes e utilitários TypeScript (`desktop/ui/src/*`), pacotes e classes Android (`data`, `core`, `ui.common`, `ui.screens`, `ui.theme`), recursos (`materials.json`, `assets/brand/*`), instalador, i18n, configurações de exemplo e documentação interna passaram a adotar nomes e chaves JSON canônicas em inglês (`job.json`, `index.json`, `config.json`, `trash.json`).
- **Migração transparente de dados legados:** leitura e sincronização aceitam chaves e valores antigos em português via `serde(alias = ...)` no Rust e fallback duplo no Android (`ItensObra`, `Legenda`, `Catalogo`, `SincronizadorDrive`), incluindo normalização completa do histórico ao gravar.

## [0.12.0] - 2026-12-16

### Adicionado
- **Android — Câmera em sequência com recursos completos do aparelho:** seletor rápido de lentes/zoom conforme o hardware (`0.6x` ultra-angular lógica ou física, `1x`, `2x`, `3x`, `5x`), barra de zoom contínuo, gestos no visor (pinça com 2 dedos para zoom, toque simples para foco e exposição com anel visual e duplo toque para alternar câmera traseira/frontal), ajuste de exposição EV, modo **Lanterna ligada** no botão de flash e **Grade 3×3** em todos os pontos de captura no app (Fotos da obra, Acesso à obra, Notas e Equipamentos).

## [0.11.1] - 2026-12-16

### Adicionado
- **Android — Organização e seleção em lote na lista principal:** barra compacta por ícones para **Filtrar**, **Agrupar** e **Ordenar**, além do modo **Selecionar** com "Selecionar todas / Limpar seleção" e exclusão em lote para a Lixeira com dupla confirmação.

### Corrigido
- **Android — Botão Confirmar em Criar/Editar obra:** formulário (`FormularioObraDialog`) renderizado diretamente na janela da `Activity` com `BackHandler` e `systemBarsPadding().imePadding()`, evitando que o botão fique parcialmente oculto sob a barra de navegação do sistema.

## [0.11.0] - 2026-12-16

### Adicionado
- **Sincronização bidirecional com o Google Drive (`drive.file`):** login OAuth no PC e Android, criação e sincronia automática de obras, fotos, vídeos, notas, desenhos, equipamentos, anexos e configurações entre PC e celular.
- **Exclusão definitiva sincronizada:** fila persistente (`exclusoes_drive`) que remove pastas e arquivos definitivos também no Google Drive ao esvaziar a Lixeira ou excluir mídias, impedindo ressurreição após sincronizar.
- **Planilhas Google integradas:** seletor integrado no próprio app (sem abrir navegador externo), listagem apenas de planilhas do Drive, vínculo com o dropdown de técnicos da obra (com gerenciador de nomes), limpeza de observações em vermelho/parênteses (como `(TARDE)` e `(9H/9H30)`) e status visual de nuvem tracejada para obras ainda não editadas (`so_planilha`).
- **Digitalização no PC (WIA):** janela dedicada inspirada no `project-scanner` com seleção de dispositivo, resolução (DPI), modos de cor, rotação, recorte, ajuste de brilho/contraste/limiar e salvamento direto no Desenho Técnico.
- **Organização e ações em lote na tela principal:** agrupamento por data de visita (com **Hoje** sempre primeiro), estado ou sem agrupamento; ordenação e filtros por estado/planilha/prédio; edição direta nos cartões no Android; barra lateral compacta por ícones no PC com seleção múltipla ("Selecionar todas") e exclusão em lote com dupla confirmação.
- **Sistema unificado de Toasts:** notificações amigáveis nos 4 idiomas (`pt-BR`, `pt-PT`, `en-GB`, `es-ES`) no PC e no Android, com contador em segundos, barra regressiva no rodapé e botão fechar (`X`).
- **Atualização segura dentro do app:** verificação de releases oficiais com proteção anti-downgrade, transporte HTTPS e conferência obrigatória de SHA-256 no PC e no Android.

### Alterado
- Tela dedicada de **Desenho Técnico** no PC e na navegação inferior do Android, e acesso rápido à **Conferência** com checklist visual em grupo e assinatura do cliente na tela de detalhe.
- Logotipo escrito junto ao ícone principal na tela inicial e botão **Sincronizar** compacto em ícone nos dois apps.

### Corrigido
- Funcionamento completo em internet móvel (4G/5G) no Android quando "Enviar com dados móveis" está ativado, eliminando o bloqueio silencioso e ampliando timeouts de rede.
- Seleção do local de instalação com padrão automático e servidor embutido na versão portátil do Windows.

## [0.10.0] - 2026-12-14

### Adicionado
- Janela com **todos os equipamentos da base** (lupa), com pesquisa e filtros por categoria e marca.
- Sugestão de **marcas** ao escrever a marca.

### Alterado
- Sugestões filtradas em memória, sem reler o arquivo a cada letra.
- Equipamento: fotos e PDF passam para um **clipe** ao lado de Adicionar; "Fornecido por" passa a ser Cliente ou Nossa empresa.
- PC: o botão de adicionar de cada aba fica sempre no cabeçalho.
- Android: desenho técnico com título em destaque e um botão **Anexar**.
- Localização: **Salvar Localização** / **Salvar Novamente**, com o link no próprio campo.

### Corrigido
- Android: o fundo branco do desenho tapava o menu de ferramentas.

## [0.9.0] - 2026-12-14

### Adicionado
- **Base de encastres (PC e Android):** cópia local, atualizada uma vez por dia ou em "Atualizar bases de dados" nas opções.
- **Preenchimento automático:** ao escrever o modelo ou a referência, a sugestão preenche marca, modelo, referência, medida de encastre, tipo de instalação, categoria e observações.
- **Nome do equipamento** no formato `Marca MODELO (encastre) – Ref. REFERÊNCIA`.
- Campo **Referência** no equipamento.
- **Desenho técnico** em cada obra: até 3 fotos enviadas ou digitalizadas pela câmara, a cores ou a preto e branco.
- **Quem fornece** o equipamento (cliente ou marmoraria), no formulário, no cartão e no relatório.
- Confirmação ao fechar uma nota ou desenho com alterações não salvas.
- **Animações** nas trocas de abas, janelas, menus, botões e switches, com opção em Configurações → Aparência → Acessibilidade para desligar.

### Alterado
- Equipamentos: no lugar das linhas de categorias, só os 5 tipos mais adicionados; o campo Tipo começa vazio.

### Corrigido
- Bolinha dos switches descentrada no PC quando o tamanho da letra não era o médio.

## [0.8.0] — 2026-12-14 (BETA)

### Mudado
- **PC:** "Capturar localização" fica ao lado do campo.
- **PC, logística, bancada e conferência:** a linha inteira liga o interruptor e destaca-se ao passar o rato.
- **PC:** os títulos dos grupos "Detalhes da bancada" e "Logística e entrega" ficaram em destaque.
- "Passa pelas escadas" passou a **"Dificuldade com as escadas"**, com observação. As respostas antigas continuam nas obras onde foram dadas.
- **PC, equipamentos:** separados em Cozinha, WC, Lavandaria e Outros; tipo em lista; nome preenchido pela marca e modelo ou lido numa foto, escolhendo o texto; fotos e anexar PDF. "Importar lista" saiu do ecrã.

### Adicionado
- **Arquivo automático (PC e Android):** a obra fica 2 dias na tela principal, passa para o Arquivo e, 15 dias depois, vai para a Lixeira. Desarquivar ou restaurar pede confirmação e recomeça a contagem. Nas obras que já existiam, a contagem começa nesta atualização.
- **Lixeira:** selecionar vários para restaurar ou apagar, ações obra por obra e, ao apagar para sempre, aviso com o espaço que será libertado.
- **Configurações:** espaço em disco ocupado pelo app.
- **PC, aba Relatório** (substitui "Dados e Histórico"): todos os dados preenchidos da obra, só para leitura, com imprimir e exportar PDF com o logotipo da empresa ou do app. A edição dos dados e o histórico passaram para o botão "Editar dados", no topo.
- **Desenho (PC e Android):** tipos de caneta (lápis, caneta, giz, pincel, canetão), borracha, texto com letra manuscrita, cores e espessuras em listas com exemplo. Limpar o desenho pede duas confirmações.

### Corrigido
- **PC:** o ecrã ficava em branco ao começar um desenho nas notas.

## [0.7.0] — 2026-12-14 (BETA)

### Mudado
- **Nova retificação (PC e Android):** o nome é montado sozinho (`FO 000 – CLIENTE / DONO`); Tipologia; FO com até 5 algarismos; orçamento já começa com o ano (`26C/`); telefone do cliente e do dono; material com sugestões; espessura em lista; frentes de 2.5 a 16 cm de 0.5 em 0.5; data de hoje; técnico escolhido numa lista própria. O campo Contato saiu e "Pormenores" passou a "Observações" no pt-BR.
- **Instalação** (lava-loiça) saiu do formulário e passou para o equipamento.
- **PC, tema escuro:** logotipo claro, maior, ao centro.
- **Android:** nomes dos temas, fontes e idiomas por extenso.
- **Android, equipamento:** tipo em lista; nome preenchido pela marca e modelo ou lido pela câmera, escolhendo o texto; botões para tirar fotos e digitalizar em PDF. "Importar lista" saiu deste ecrã.

### Adicionado
- Logotipo da própria empresa no lugar do logotipo do app.
- Captura da localização por GPS também no PC.
- Miniaturas dos PDFs (PC e Android).
- **Android:** botão "Selecionar" na galeria, para marcar várias ou todas as fotos e enviar de uma vez ao WhatsApp.
- **Android:** aviso antes de usar dados móveis (passa a agir quando o envio ao Drive existir).
- **Instalador do Windows:** telas explicativas com imagens e dicas, licença, escolha de pasta e 4 idiomas.

### Corrigido
- **Instalador do Windows:** os botões Instalar, Procurar, Cancelar e Abrir não respondiam ao clique.
- A união de dados de dois aparelhos podia perder os itens de logística e conferência.

## [0.6.0] — 2026-12-14 (BETA)

### Mudado
- **Aparência nova, com ícones no lugar de textos e menos informação por tela.** "Arquivo" está reservado para uma função futura.
- **Android:** botão para enviar ao WhatsApp cada foto (ou várias), nota, desenho, áudio e vídeo.
- **Android:** barra inferior com o botão principal ao centro (Obras, Arquivo, +, Lixeira, Configurações; dentro da obra, Fotos, Acesso, Notas e Equipamentos).
- **PC:** "Adicionar Retificação" no topo da lista, filtros numa lista suspensa, barra lateral com largura ajustável por arrasto, abas no topo da obra e ações no canto superior direito.
- **Galeria** com miniaturas, detalhes ou lista, seleção de várias fotos e download.
- As fotos são mostradas e baixadas com o nome da obra (ou do cliente), data e hora.
- **Notas** em blocos, com o botão "Adicionar nota" (texto, desenho, áudio, vídeo, foto).
- "Acesso à obra" e "Localização" passaram a ser uma só tela, com a logística junto.
- Bancada e logística e Conferência usam interruptores liga/desliga. Estacionamento: "Dificuldade no estacionamento", com observação quando ligado.
- Datas no formato do idioma escolhido.
- **PC:** localização e formulários sem botão "Salvar"; excluir ou alterar pede duas confirmações.

### Adicionado
- **Android:** câmera com flash, contador e última foto; texto sobre a foto (posição, fonte, peso e tamanho), gravado na cópia baixada.
- **Android:** captura da localização por GPS.

### Corrigido
- **Android:** o desenho era guardado em branco. Desenhos feitos em versões anteriores continuam em branco.
- **Android:** mover uma obra para a Lixeira não pedia confirmação; equipamentos novos entravam sempre na primeira categoria; o botão voltar não respondia; "Gerenciar categorias" nas Configurações abria a primeira obra.
- **PC:** miniaturas de fotos de celular apareciam deitadas (vale para fotos adicionadas a partir desta versão).

### Limitações
- O texto sobre a foto existe só no Android.
- No PC não há captura por GPS: cole o link ou as coordenadas.
- A conferência deixou de ter a opção "N/A": respostas antigas aparecem desligadas.
- No Android ainda não dá para excluir notas.
- As telas do Android foram compiladas, mas não testadas num aparelho.

## [0.5.0] — 2026-12-13 (BETA)

### Adicionado
- **PC e Android:** campo "Equipamento (marca e modelo)" com sugestões de uma lista importada (CSV `marca;modelo` ou JSON). Aceita também texto que não está na lista.
- **PC e Android:** "Ler de uma foto": o texto é lido no próprio aparelho e, reconhecido o equipamento, o campo é preenchido. Não apaga o que já estiver escrito.

### Limitações
- A API de dados de equipamentos ainda não existe; por agora a lista é um arquivo.
- A leitura de foto no PC usa o OCR do Windows.
- O OCR pode trocar letras parecidas (1 e I, 0 e O). Com o modelo na lista, isso é corrigido; fora dela, confira o que foi preenchido.

## [0.4.0] — 2026-12-13 (BETA)

### Adicionado
- **PC e Android:** aba "Bancada e logística": rodatampos; rasgos e rebaixo de escorrimento, doseador e triturador (com lado); tomada de bancada (entra em Equipamentos, com modelo e fotos); estacionamento; mais pessoas; carro de transporte; grua ou plataforma; elevador; escadas.
- As respostas entram no resumo exportado da obra e guardam as 3 versões anteriores.
- **PC e Android:** "Gerenciar itens" para criar, renomear, mover de grupo, excluir e restaurar os itens do checklist. Excluir um item não apaga as respostas já dadas.
- **PC e Android:** gravação de áudio e vídeo nas Notas. A gravação é guardada sozinha ao parar. No PC, o limite é de 5 minutos e a exportação da obra leva a pasta `GRAVACOES`.

### Corrigido
- **Android:** editar uma categoria de equipamento deixava de a mover para o grupo "Cozinha".

### Limitações
- Num prédio, as respostas valem para a obra inteira, ainda não por apartamento.
- A lista de itens ainda não sincroniza entre PC e Android (a sincronização com o Drive não está ligada).

## [0.3.3] — 2026-12-13 (BETA)

### Corrigido
- **PC:** ficheiro vazio ou que não é imagem deixa de ser aceite como foto.
- **PC:** anexos com o mesmo nome já não se sobrescrevem na exportação.
- **PC:** limpar ou refazer um desenho guarda as 3 versões anteriores (ainda sem botão para as restaurar).
- **PC e Android:** apartamento repetido é recusado; nomes têm limite de 200 letras.
- **PC e Android:** o botão "Adicionar Retificação" mostrava dois sinais de "+"; no PC, a lista mostrava "FO FO".

## [0.3.2] — 2026-12-13 (BETA)

### Adicionado
- **Android:** depois de um fechamento inesperado, o app mostra o registro do erro e permite compartilhá-lo. O registro fica só no aparelho.

### Em aberto
- No Android o app ainda fecha alguns segundos após abrir; esta versão serve para descobrir a causa.

## [0.3.1] — 2026-12-13 (BETA)

### Corrigido
- **Desinstalador (Windows):** apaga apenas os arquivos que o instalador gravou. Antes, removia a pasta de instalação inteira, com o que houvesse dentro.
- **Instalador (Windows):** se a pasta escolhida já tiver outros arquivos, ou for a raiz do disco, instala na subpasta `ObraNoBolso`. Permite escolher a pasta e mostra o local padrão.
- **Portátil e instalador:** a interface é embutida no executável (antes aparecia "página indisponível").
- **Android:** o app deixa de fechar ao abrir (biblioteca nativa ligada corretamente) e a biblioteca passa a ter alinhamento de 16 KB.

### Limitações conhecidas
- Ainda não há login Google, envio ao Drive, sincronização entre PC e Android, leitura de planilha nem captura de localização por GPS, apesar do que as versões anteriores descreveram.

## [0.3.0] — 2026-12-12 (BETA)

### Novo (Fase 3 · Conforto e entrega)
- **Exportar para a pasta da obra no PC:** cria subpasta com nome normalizado, reconstrói todas as fotos JPEG XL para o `.jpg` original bit a bit e gera `RESUMO-OBRA.txt` com notas, equipamentos e link canônico.
- **Instalador personalizado para Windows (`880×620`):** interface com paleta da marca, fonte `Space Grotesk`, dicas rotativas, escolha da pasta de destino, criação de atalhos e registro limpo de desinstalador no Windows.
- **Verificador seguro de atualizações:** proteção anti-downgrade e conferência obrigatória de checksum SHA-256 antes de aceitar qualquer pacote.
- **Acesso à obra completo (PC e Android):** fotos do acesso, vídeo comprimido (Media3 Transformer no Android / FFmpeg opcional no PC) com opção de silenciar áudio antes de enviar e nota registrada por ponteiro único nas Notas.

## [0.2.0] — 2026-12-12 (BETA)

### Novo (Fase 2 · Preparação, planilha, prédio e desenho)
- **Agendar retificação no PC** com suporte a anexos de encomenda (PDFs e documentos), múltiplas planilhas Google Sheets opcionais somente leitura e filtro **Agenda de hoje**.
- **Prédios e apartamentos:** ordenação natural de unidades, escolha de escopo de equipamentos (no prédio ou por apartamento) e conversão automática de vínculos antes de exclusão.
- **Nota de desenho:** canvas no PC e no Android com fundo quadriculado alternável, desenho sobre foto da obra e dupla confirmação ao limpar mantendo histórico das 3 versões anteriores.
- **Logotipo personalizado da empresa:** validação por *magic bytes*, higienização de SVG e posicionamento em qualquer um dos 4 cantos.
- **Conferência antes de sair:** checklist de 6 pontos (`Régua e medidas`, `Centros e pontos`, `RT e forra`, `Equipamentos`, `Acesso à obra`, `Solicitar ao cliente`) com registro de data e hora.

## [0.1.0] — 2026-12-12 (BETA)

### Novo (Fase 1 · Núcleo, Desktop e Android MVP)
- **Núcleo comum em Rust (`obra_core` + `core-ffi` UniFFI):** modelo completo com `criado_em`/`atualizado_em` obrigatórios, SQLite WAL com backup automático, operação 100% local sem exigir login Google, motor de upload retomável (`CONFIRMADO` antes de qualquer limpeza local) e JPEG XL sem perda (`libjxl` BSD-3-Clause).
- **App Desktop (`Tauri 2 + React + TypeScript + Tailwind`):** estilo Fluent nativo, 3 temas (Sistema, Claro, Escuro), 4 tamanhos de fonte, 4 idiomas (`pt-BR`, `pt-PT`, `en-GB`, `es-ES`), upload de arquivos e arrastar-e-soltar, grade de fotos com visualizador e exportação ZIP, CRUD completo de categorias de equipamentos (inclusive categorias de fábrica), Lixeira com dupla confirmação (`LIMPAR`) e tela Sobre padrão.
- **App Android (`Kotlin + Jetpack Compose + Material 3`):** alvos de toque mínimos de 48 dp, câmera contínua com CameraX e `fd.sync()`, localização com link canônico `https://coordenadas.arqueirover.de/?c=LAT,LNG` (6 casas) e alerta de coordenada suspeita (`38.693292,9.2983144`), Lixeira e Sobre no layout padrão.
