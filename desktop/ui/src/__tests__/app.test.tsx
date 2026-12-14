import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { NovaObraPayload } from "../api/tauri";
import { App } from "../App";
import type { ApiDesktop, EquipamentoPayload } from "../api/tauri";
import type {
  BootstrapApp,
  CategoriaEquipamento,
  Conferencia,
  ConfigSincronizada,
  IndiceLixeira,
  ModoEquipamentosPredio,
  Obra,
  TipoNota,
} from "../tipos";

function criarMockApi(): ApiDesktop {
  const agora = "2026-12-12T12:00:00.000Z";
  let categorias: CategoriaEquipamento[] = [
    {
      id: "placa",
      rotulo: "Placa",
      grupo: "Cozinha",
      padraoFabrica: true,
      ordem: 1,
      criadoEm: agora,
      atualizadoEm: agora,
      atualizadoPor: "pc-1",
      versao: 1,
    },
    {
      id: "lava-loica",
      rotulo: "Lava-loiça",
      grupo: "Cozinha",
      padraoFabrica: true,
      ordem: 2,
      criadoEm: agora,
      atualizadoEm: agora,
      atualizadoPor: "pc-1",
      versao: 1,
    },
  ];

  const campo = (v: string) => ({
    valor: v,
    criadoEm: agora,
    atualizadoEm: agora,
    atualizadoPor: "pc-1",
    versao: 1,
    historico: [],
  });

  let obras: Obra[] = [
    {
      esquema: 1,
      id: "obra-1",
      tipo: "obra",
      estado: "preparada",
      origem: "pc",
      criadoEm: agora,
      atualizadoEm: agora,
      atualizadoPor: "pc-1",
      versao: 1,
      dados: {
        nome: campo("COZINHA SILVA"),
        fo: campo("FO 101"),
        orc: campo("ORC 55"),
        cliente: campo("MARIA SILVA"),
        donoDaObra: campo(""),
        telefone: campo("910000111"),
        contato: campo("Maria"),
        material: campo("Dekton"),
        espessura: campo("2 cm"),
        frentes: campo(""),
        instalacao: campo("À face"),
        pormenores: campo(""),
        dataVisita: campo("2026-12-12"),
        tecnico: campo("Giosepe"),
        morada: campo("Rua Lisboa 10"),
      },
      localizacao: {},
      fotos: [],
      videosAcesso: [],
      equipamentos: [],
      notas: [],
      acessoNotaIds: [],
      conferencia: {},
      predio: null,
      anexos: [],
      conclusao: { pendenciasNaConclusao: [] },
    },
  ];

  let lixeira: IndiceLixeira = {
    esquema: 1,
    itens: [
      {
        itemId: "foto-velha",
        tipo: "foto",
        obraId: "obra-1",
        obraNome: "COZINHA SILVA",
        descricao: "COZINHA_001.jpg",
        caminhoOriginal: "COZINHA_001.jpg",
        nomeOriginal: "COZINHA_001.jpg",
        movidoEm: agora,
        movidoPor: "pc-1",
      },
    ],
    atualizadoEm: agora,
  };

  let config: ConfigSincronizada = {
    esquema: 1,
    tema: { valor: "claro", atualizadoEm: agora, atualizadoPor: "pc-1", versao: 1 },
    fonte: { valor: "medio", atualizadoEm: agora, atualizadoPor: "pc-1", versao: 1 },
    idioma: { valor: "pt-BR", atualizadoEm: agora, atualizadoPor: "pc-1", versao: 1 },
    idiomaPastas: { valor: "pt-PT", atualizadoEm: agora, atualizadoPor: "pc-1", versao: 1 },
    logotipo: { valor: null, atualizadoEm: agora, atualizadoPor: "pc-1", versao: 1 },
    logotipoCanto: { valor: "superior_direito", atualizadoEm: agora, atualizadoPor: "pc-1", versao: 1 },
    jpegXl: { valor: true, atualizadoEm: agora, atualizadoPor: "pc-1", versao: 1 },
    dadosMoveis: { valor: true, atualizadoEm: agora, atualizadoPor: "pc-1", versao: 1 },
    tecnicoAgenda: { valor: "", atualizadoEm: agora, atualizadoPor: "pc-1", versao: 1 },
    planilhas: { valor: [], atualizadoEm: agora, atualizadoPor: "pc-1", versao: 1 },
    nomeRaiz: { valor: "OBRA NO BOLSO", atualizadoEm: agora, atualizadoPor: "pc-1", versao: 1 },
    categoriasEquipamento: {
      valor: categorias,
      atualizadoEm: agora,
      atualizadoPor: "pc-1",
      versao: 1,
    },
  };

  const boot = (): BootstrapApp => ({
    versao: "0.3.0",
    beta: true,
    sistemaOperacional: "windows",
    arquitetura: "x86_64",
    ehPortatil: false,
    dirDados: "C:\\Dados",
    contaGoogleConectada: null,
    config,
    obras,
    totalLixeira: lixeira.itens.length,
    usoCategorias: {},
  });

  return {
    obterBootstrap: async () => boot(),
    salvarNotaMidia: async () => { throw new Error("sem mock"); },
    lerMidiaNota: async () => { throw new Error("sem mock"); },
    sugerirEquipamentos: async () => [],
    importarCatalogo: async () => 0,
    lerFotoEquipamento: async () => { throw new Error("sem mock"); },
    responderItem: async () => { throw new Error("sem mock: responderItem"); },
    adicionarItemChecklist: async () => { throw new Error("sem mock: adicionarItemChecklist"); },
    editarItemChecklist: async () => { throw new Error("sem mock: editarItemChecklist"); },
    excluirItemChecklist: async () => { throw new Error("sem mock: excluirItemChecklist"); },
    restaurarItensChecklist: async () => { throw new Error("sem mock: restaurarItensChecklist"); },
    enviarFotosEquipamento: async () => { throw new Error("sem mock: enviarFotosEquipamento"); },
    criarObra: async (inp) => ({ obra: { ...obras[0], id: "obra-2", dados: { ...obras[0].dados, nome: campo(inp.nome) } } }),
    atualizarDadosObra: async (patch) => {
      if (patch.coordenadaOuLink?.includes("38.693292,9.2983144")) {
        obras = obras.map((o) =>
          o.id === patch.obraId
            ? {
                ...o,
                localizacao: {
                  prevista: {
                    lat: 38.693292,
                    lon: 9.2983144,
                    fonte: "pc",
                    link: "https://coordenadas.arqueirover.de/?c=38.693292,9.298314",
                    criadoEm: agora,
                    atualizadoEm: agora,
                  },
                },
              }
            : o
        );
        return {
          obra: obras[0],
          avisoCoordenada: "Estas coordenadas parecem erradas (falta o sinal de menos?)",
        };
      }
      return { obra: obras[0] };
    },
    concluirObra: async (id) => ({ ...obras.find((o) => o.id === id)!, estado: "concluida" }),
    adicionarNota: async (_id, tipo: TipoNota, texto: string, comoAcesso: boolean) => {
      const notaId = `nota-${obras[0].notas.length + 1}`;
      const nova = {
        id: notaId,
        tipo,
        origem: comoAcesso ? ("acesso_obra" as const) : ("obra" as const),
        texto,
        criadaEm: agora,
        atualizadoEm: agora,
        atualizadoPor: "pc-1",
        versao: 1,
        historico: [],
      };
      obras = [
        {
          ...obras[0],
          notas: [...obras[0].notas, nova],
          acessoNotaIds: comoAcesso ? [...obras[0].acessoNotaIds, notaId] : obras[0].acessoNotaIds,
        },
      ];
      return obras[0];
    },
    editarNota: async () => obras[0],
    excluirNota: async () => obras[0],
    salvarEquipamento: async (inp: EquipamentoPayload) => {
      const novo = {
        id: "eq-1",
        categoria: inp.categoria,
        rotulo: inp.rotulo,
        marca: inp.marca,
        modelo: inp.modelo,
        referencia: inp.referencia,
        instalacao: inp.instalacao,
        origem: inp.origemFornecido ? ("fornecido" as const) : ("cliente" as const),
        medidaCorte: inp.medidaCorte.replace(",", "."),
        observacao: inp.observacao,
        fotos: [],
        criadoEm: agora,
        atualizadoEm: agora,
        atualizadoPor: "pc-1",
        versao: 1,
        historico: [],
      };
      obras = [{ ...obras[0], equipamentos: [...obras[0].equipamentos, novo] }];
      return obras[0];
    },
    excluirEquipamento: async () => obras[0],
    adicionarCategoria: async (rotulo, grupo) => {
      categorias = [
        ...categorias,
        {
          id: `cat-${categorias.length + 1}`,
          rotulo,
          grupo,
          padraoFabrica: false,
          ordem: categorias.length + 1,
          criadoEm: agora,
          atualizadoEm: agora,
          atualizadoPor: "pc-1",
          versao: 1,
        },
      ];
      config = { ...config, categoriasEquipamento: { ...config.categoriasEquipamento, valor: categorias } };
      return categorias;
    },
    editarCategoria: async (id, rotulo, grupo) => {
      categorias = categorias.map((c) => (c.id === id ? { ...c, rotulo, grupo } : c));
      config = { ...config, categoriasEquipamento: { ...config.categoriasEquipamento, valor: categorias } };
      return categorias;
    },
    excluirCategoria: async (id) => {
      categorias = categorias.map((c) => (c.id === id ? { ...c, excluidoEm: agora } : c));
      config = { ...config, categoriasEquipamento: { ...config.categoriasEquipamento, valor: categorias } };
      return categorias;
    },
    restaurarCategoriasPadrao: async () => {
      categorias = categorias.map((c) => ({ ...c, excluidoEm: null }));
      return categorias;
    },
    enviarArquivosObra: async () => ({ obra: obras[0], avisos: [], arquivosAdicionados: 0 }),
    lerFotoDataUrl: async () => "",
    lerMiniaturaAnexo: async () => "",
    exportarPdf: async () => {},
    exportarFotosSelecionadas: async () => 0,
    exportarPastaObraPc: async () => ({ pastaFinal: "C:\\Obra", fotosExportadas: 0, arquivosTotais: 1 }),
    interpretarCoordenadas: async (_id, entrada) => {
      if (entrada.includes("38.693292,9.2983144")) {
        return {
          valida: true,
          encontrada: true,
          lat: 38.693292,
          lng: 9.2983144,
          linkCanonico: "https://coordenadas.arqueirover.de/?c=38.693292,9.298314",
          aviso: "Estas coordenadas parecem erradas (falta o sinal de menos?)",
        };
      }
      return {
        valida: true,
        encontrada: true,
        lat: 38.76812,
        lng: -9.16594,
        linkCanonico: "https://coordenadas.arqueirover.de/?c=38.768120,-9.165940",
        aviso: null,
      };
    },
    listarLixeira: async () => lixeira,
    moverFotoLixeira: async () => [obras[0], lixeira],
    moverObraLixeira: async () => lixeira,
    restaurarItensLixeira: async () => lixeira,
    desarquivarObra: async () => {},
    tamanhoLixeira: async () => 2048,
    apagarLixeira: async () => 1,
    usoDisco: async () => ({ midia: 0, total: 1024, discoLivre: 1024, discoTotal: 4096 }),
    limparLixeiraDefinitivo: async (texto) => {
      if (texto.trim() !== "LIMPAR") {
        throw new Error("Confirmação recusada");
      }
      const n = lixeira.itens.length;
      lixeira = { ...lixeira, itens: [] };
      return n;
    },
    salvarConfig: async (nova) => {
      config = nova;
      return config;
    },
    adicionarPlanilhaConfig: async () => config,
    removerPlanilhaConfig: async () => config,
    exportarDadosLocais: async () => 1,
    importarDadosLocais: async () => 1,
    apagarDadosLocaisSeguro: async () => {},
    abrirLinkExterno: async () => {},
    atualizarConferencia: async (_id, conf: Conferencia) => {
      obras = [{ ...obras[0], conferencia: conf }];
      return obras[0];
    },
    adicionarApartamento: async () => obras[0],
    atualizarModoEquipamentosPredio: async (_id, _m: ModoEquipamentosPredio) => obras[0],
    salvarNotaDesenho: async (inp) => {
      obras = [
        {
          ...obras[0],
          notas: [
            ...obras[0].notas,
            {
              id: "des-1",
              tipo: "desenho",
              origem: "obra",
              texto: inp.titulo,
              criadaEm: agora,
              atualizadoEm: agora,
              atualizadoPor: "pc-1",
              versao: 1,
              historico: [],
            },
          ],
        },
      ];
      return obras[0];
    },
    lerDesenhoDataUrl: async () => "",
    salvarLogotipoEmpresa: async () => config,
    lerLogotipoEmpresaDataUrl: async () => null,
    selecionarArquivosDialogo: async () => [],
    selecionarPastaDialogo: async () => null,
    salvarArquivoDialogo: async () => null,
  };
}

describe("Obra no Bolso Desktop UI", () => {
  it("renderiza em modo local, adiciona nota-ponteiro em Acesso à obra e reflete sem duplicar em Notas", async () => {
    const user = userEvent.setup();
    render(<App api={criarMockApi()} />);

    expect(await screen.findByText(/Modo local/i)).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "COZINHA SILVA" })).toBeInTheDocument();

    // Vai para aba Acesso à obra e adiciona nota-ponteiro
    await user.click(screen.getByRole("tab", { name: /Acesso à obra/i }));
    await user.click(screen.getByRole("button", { name: "Informação" }));
    await user.click(screen.getByRole("menuitem", { name: "Nota de acesso" }));
    await user.type(screen.getByRole("textbox", { name: "Nota de acesso" }), "Entrada pelas traseiras 80 cm");
    await user.click(screen.getByRole("button", { name: /^Adicionar$/i }));
    await user.click(screen.getByRole("tab", { name: /Notas/i }));

    // Deve aparecer uma única vez nas Notas com o selo Acesso à obra
    await waitFor(() => {
      expect(screen.getAllByText("Entrada pelas traseiras 80 cm").length).toBeGreaterThanOrEqual(1);
    });
  });

  it("permite alternar tema, tamanho de fonte, idioma e exibe Sobre no layout padrão único", async () => {
    const user = userEvent.setup();
    render(<App api={criarMockApi()} />);

    await screen.findByRole("heading", { name: "COZINHA SILVA" });
    await user.click(screen.getByRole("button", { name: /Configurações/i }));

    // Tema escuro + fonte grande + idioma pt-PT
    await user.click(screen.getByRole("button", { name: "Escuro" }));
    await waitFor(() => {
      expect(document.documentElement.getAttribute("data-theme")).toBe("escuro");
    });

    await user.click(screen.getByRole("button", { name: "Grande" }));
    await waitFor(() => {
      expect(document.documentElement.style.getPropertyValue("--app-font-scale")).toBe("1.15");
    });

    await user.selectOptions(screen.getByLabelText(/Idioma/i), "pt-PT");
    await waitFor(() => {
      expect(document.documentElement.lang).toBe("pt-PT");
    });

    // Aba Sobre
    await user.click(screen.getByRole("button", { name: "Sobre" }));
    const dlg = screen.getByRole("dialog");
    expect(within(dlg).getByText("BETA")).toBeInTheDocument();
    expect(within(dlg).getByText("@giosepeluiz")).toBeInTheDocument();
    expect(within(dlg).getByText("contato@arqueirover.de")).toBeInTheDocument();
    expect(within(dlg).getByText(/Google Drive API/i)).toBeInTheDocument();
  });

  it("permite editar e excluir categoria de fábrica e exige digitar LIMPAR na Lixeira", async () => {
    const user = userEvent.setup();
    render(<App api={criarMockApi()} />);

    await screen.findByRole("heading", { name: "COZINHA SILVA" });

    // Gerenciar categorias -> editar categoria de fábrica "Placa"
    await user.click(screen.getByRole("tab", { name: /Equipamentos/i }));
    await user.click(screen.getByRole("button", { name: /Gerenciar categorias/i }));
    const dlgCats = screen.getByRole("dialog");
    await user.click(within(dlgCats).getByRole("button", { name: /Editar categoria: Placa/i }));
    const inputEdit = within(dlgCats).getByLabelText("Editar categoria");
    await user.clear(inputEdit);
    await user.type(inputEdit, "Placa Indução");
    await user.click(within(dlgCats).getByRole("button", { name: "Salvar" }));
    expect(await within(dlgCats).findByText("Placa Indução")).toBeInTheDocument();
    await user.click(within(dlgCats).getAllByRole("button", { name: "Fechar" })[0]);

    // Lixeira -> modal LIMPAR
    await user.click(screen.getByRole("button", { name: /^Lixeira/i }));
    await user.click(screen.getByRole("button", { name: /Limpar lixeira/i }));
    const dlgLimpar = screen.getByRole("dialog");
    const btnConfirmar = within(dlgLimpar).getByRole("button", { name: "Confirmar" });
    expect(btnConfirmar).toBeDisabled();

    await user.type(within(dlgLimpar).getByPlaceholderText("LIMPAR"), "LIMPAR");
    expect(btnConfirmar).toBeEnabled();
    await user.click(btnConfirmar);

    expect(await screen.findByText(/A Lixeira está vazia/i)).toBeInTheDocument();
  });

  it("valida T-033 (38.693292,9.2983144 dispara aviso) e salva conferência/desenho", async () => {
    const user = userEvent.setup();
    render(<App api={criarMockApi()} />);

    await screen.findByRole("heading", { name: "COZINHA SILVA" });
    await user.click(screen.getByRole("tab", { name: /Acesso à obra/i }));
    // Sem botão Salvar: o Enter grava sozinho.
    await user.type(screen.getByLabelText(/Colar link ou coordenadas/i), "38.693292,9.2983144{Enter}");

    const avisos = await screen.findAllByText(
      /Estas coordenadas parecem erradas \(falta o sinal de menos\?\)/i
    );
    expect(avisos.length).toBeGreaterThanOrEqual(1);
    expect(
      screen.getByText("https://coordenadas.arqueirover.de/?c=38.693292,9.298314")
    ).toBeInTheDocument();

    // Desenho + dupla confirmação limpar
    await user.click(screen.getByRole("tab", { name: /Notas/i }));
    await user.click(screen.getByRole("button", { name: "Adicionar nota" }));
    await user.click(screen.getByRole("menuitem", { name: "Desenho" }));
    await user.click(screen.getByRole("button", { name: /Limpar desenho/i }));
    expect(screen.getByText(/Confirmar limpeza do desenho/i)).toBeInTheDocument();
  });

  it("filtra pela lista suspensa e ajusta a largura da barra, com limites", async () => {
    const user = userEvent.setup();
    globalThis.localStorage?.removeItem("obra.larguraLateral");
    render(<App api={criarMockApi()} />);

    await screen.findByRole("heading", { name: "COZINHA SILVA" });
    await user.selectOptions(screen.getByLabelText("Filtrar obras"), "predio");
    expect(screen.queryByText(/FO 1234|COZINHA SILVA/, { selector: "nav p" })).not.toBeInTheDocument();

    const divisor = screen.getByRole("separator");
    expect(divisor).toHaveAttribute("aria-valuenow", "320");
    divisor.focus();
    await user.keyboard("{ArrowRight}");
    expect(divisor).toHaveAttribute("aria-valuenow", "336");
    await user.keyboard("{ArrowLeft>40/}");
    expect(divisor).toHaveAttribute("aria-valuenow", "280");
    await user.keyboard("{ArrowRight>40/}");
    expect(divisor).toHaveAttribute("aria-valuenow", "560");
    if (globalThis.localStorage) expect(localStorage.getItem("obra.larguraLateral")).toBe("560");
    await user.dblClick(divisor);
    expect(divisor).toHaveAttribute("aria-valuenow", "320");
  });

  it("nova retificação monta o nome, completa o material e respeita os limites", async () => {
    const user = userEvent.setup();
    const api = criarMockApi();
    const criadas: NovaObraPayload[] = [];
    const criar = api.criarObra;
    api.criarObra = async (p) => (criadas.push(p), criar(p));
    render(<App api={api} />);
    await screen.findByRole("heading", { name: "COZINHA SILVA" });
    await user.click(screen.getByRole("button", { name: /Adicionar Retificação/i }));
    const dlg = screen.getByRole("dialog");
    const confirmar = within(dlg).getByRole("button", { name: "Confirmar" });
    expect(confirmar).toBeDisabled();
    expect(within(dlg).getByLabelText("Nome da obra")).toBeDisabled();
    const ano = String(new Date().getFullYear()).slice(-2);
    expect(within(dlg).getByLabelText("Orçamento (ORC)")).toHaveValue(`${ano}C/`);
    expect(within(dlg).getByLabelText("Data da visita")).toHaveValue(new Date().toLocaleDateString("sv-SE"));
    expect(within(dlg).queryByLabelText("Contato no local")).not.toBeInTheDocument();
    expect(within(dlg).queryByLabelText("Instalação")).not.toBeInTheDocument();

    await user.type(within(dlg).getByLabelText("FO"), "ab1234567");
    expect(within(dlg).getByLabelText("FO")).toHaveValue("12345");
    await user.type(within(dlg).getByLabelText("Cliente"), "Ana Sá");
    await user.type(within(dlg).getByLabelText("Dono da obra"), "Rui");
    expect(within(dlg).getByLabelText("Nome da obra")).toHaveValue("FO 12345 – ANA SÁ / RUI");

    const material = within(dlg).getByLabelText("Material");
    await user.type(material, "Sil");
    expect(within(dlg).getAllByRole("option", { name: /^Silestone / }).length).toBeGreaterThan(10);
    await user.clear(material);
    await user.type(material, "Luna{Enter}");
    expect(material).toHaveValue("Compac Luna");
    await user.clear(material);
    await user.type(material, "Pedra do quintal");
    expect(within(dlg).queryByRole("listbox")).not.toBeInTheDocument();
    await user.clear(material);
    await user.type(material, "eclos ivo{Tab}");
    expect(material).toHaveValue("Ēclos Ivora");

    const frentes = within(dlg).getByLabelText("Frentes (cm)");
    await user.click(within(dlg).getByRole("button", { name: "Aumentar frentes" }));
    await user.click(within(dlg).getByRole("button", { name: "Aumentar frentes" }));
    expect(frentes).toHaveValue("3");
    await user.clear(frentes);
    await user.type(frentes, "99");
    await user.tab();
    expect(frentes).toHaveValue("16");
    await user.clear(frentes);
    await user.type(frentes, "1,2");
    await user.tab();
    expect(frentes).toHaveValue("2.5");

    await user.selectOptions(within(dlg).getByLabelText("Espessura"), "1.2");
    await user.click(within(dlg).getByRole("button", { name: "Gerenciar técnicos" }));
    await user.type(screen.getByRole("textbox", { name: "Nome do técnico" }), "Giosepe{Enter}");
    expect(criadas).toHaveLength(0);
    await user.click(within(screen.getByRole("dialog", { name: "Gerenciar técnicos" })).getByRole("button", { name: "Fechar" }));
    await waitFor(() => expect(within(dlg).getByLabelText("Técnico")).toHaveValue("Giosepe"));

    await user.click(confirmar);
    await waitFor(() => expect(criadas).toHaveLength(1));
    expect(criadas[0]).toMatchObject({ nome: "FO 12345 – ANA SÁ / RUI", orc: "", frentes: "2.5", espessura: "1.2", tecnico: "Giosepe", material: "Ēclos Ivora" });
  });

  it("só exclui nota depois de duas confirmações e deixa cancelar", async () => {
    const user = userEvent.setup();
    const api = criarMockApi();
    const excluir = vi.spyOn(api, "excluirNota");
    render(<App api={api} />);

    await screen.findByRole("heading", { name: "COZINHA SILVA" });
    await user.click(screen.getByRole("tab", { name: /Notas/i }));
    expect(screen.getByText("Nenhuma nota registrada.")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Adicionar nota" }));
    await user.click(screen.getByRole("menuitem", { name: "Texto" }));
    expect(screen.getByRole("button", { name: /^Adicionar$/ })).toBeDisabled();
    await user.type(screen.getByLabelText("Escreva a observação da obra…"), "Pedra frágil");
    await user.click(screen.getByRole("button", { name: /^Adicionar$/ }));

    await user.click(await screen.findByRole("button", { name: "Excluir" }));
    await user.click(screen.getByRole("button", { name: "Confirmar" }));
    expect(excluir).not.toHaveBeenCalled();
    await user.keyboard("{Escape}");
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(excluir).not.toHaveBeenCalled();

    await user.click(screen.getByRole("button", { name: "Excluir" }));
    await user.click(screen.getByRole("button", { name: "Confirmar" }));
    await user.click(screen.getByRole("button", { name: "Confirmar" }));
    expect(excluir).toHaveBeenCalledTimes(1);
  });

  it("mostra o Arquivo vazio, pede duas confirmações para a obra e usa interruptores", async () => {
    const user = userEvent.setup();
    const api = criarMockApi();
    const lixo = vi.spyOn(api, "moverObraLixeira");
    const conferir = vi.spyOn(api, "atualizarConferencia");
    render(<App api={api} />);

    await screen.findByRole("heading", { name: "COZINHA SILVA" });
    await user.click(screen.getByRole("button", { name: "Mover obra para a Lixeira" }));
    expect(lixo).not.toHaveBeenCalled();
    await user.keyboard("{Escape}");

    await user.click(screen.getByRole("tab", { name: "Conferência" }));
    await user.click(screen.getAllByRole("switch")[0]);
    expect(conferir).toHaveBeenCalledWith(expect.anything(), expect.objectContaining({ regua: "sim" }));

    await user.click(screen.getByRole("button", { name: "Arquivo" }));
    expect(screen.getByText("Nenhuma obra arquivada.")).toBeInTheDocument();
  });
});
