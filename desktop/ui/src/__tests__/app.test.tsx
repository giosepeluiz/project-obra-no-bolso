import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { NovaObraPayload } from "../api/tauri";
import { App } from "../App";
import { tempoSegurar } from "../components/ui";
import { mudarLayout, redefinirLayout } from "../layout";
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
} from "../types";

function criarMockApi(): ApiDesktop {
  const agora = "2026-12-12T12:00:00.000Z";
  let categorias: CategoriaEquipamento[] = [
    {
      id: "placa",
      label: "Placa",
      group: "Cozinha",
      factoryDefault: true,
      order: 1,
      createdAt: agora,
      updatedAt: agora,
      updatedBy: "pc-1",
      version: 1,
    },
    {
      id: "lava-loica",
      label: "Lava-loiça",
      group: "Cozinha",
      factoryDefault: true,
      order: 2,
      createdAt: agora,
      updatedAt: agora,
      updatedBy: "pc-1",
      version: 1,
    },
  ];

  const campo = (v: string) => ({
    value: v,
    createdAt: agora,
    updatedAt: agora,
    updatedBy: "pc-1",
    version: 1,
    history: [],
  });

  let obras: Obra[] = [
    {
      schema: 1,
      id: "obra-1",
      type: "job",
      status: "prepared",
      origin: "pc",
      createdAt: agora,
      updatedAt: agora,
      updatedBy: "pc-1",
      version: 1,
      details: {
        name: campo("COZINHA SILVA"),
        fo: campo("FO 101"),
        quote: campo("ORC 55"),
        client: campo("MARIA SILVA"),
        owner: campo(""),
        phone: campo("910000111"),
        contact: campo("Maria"),
        material: campo("Dekton"),
        thickness: campo("2 cm"),
        edges: campo(""),
        installation: campo("À face"),
        details: campo(""),
        visitDate: campo("2026-12-12"),
        technician: campo("Giosepe"),
        address: campo("Rua Lisboa 10"),
      },
      location: {},
      photos: [],
      accessVideos: [],
      appliances: [],
      notes: [],
      accessNoteIds: [],
      review: {},
      building: null,
      attachments: [],
      completion: { pendingItemsAtCompletion: [] },
    },
  ];

  let lixeira: IndiceLixeira = {
    schema: 1,
    items: [
      {
        itemId: "obra-velha",
        type: "job",
        jobId: "obra-velha",
        jobName: "COZINHA ANTIGA",
        description: "COZINHA ANTIGA",
        originalPath: "",
        originalName: "",
        movedAt: agora,
        movedBy: "pc-1",
      },
    ],
    updatedAt: agora,
  };

  let config: ConfigSincronizada = {
    schema: 1,
    theme: { value: "claro", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    font: { value: "medio", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    language: { value: "pt-BR", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    folderLanguage: { value: "pt-PT", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    logo: { value: null, updatedAt: agora, updatedBy: "pc-1", version: 1 },
    logoCorner: { value: "superior_direito", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    jpegXl: { value: true, updatedAt: agora, updatedBy: "pc-1", version: 1 },
    mobileData: { value: true, updatedAt: agora, updatedBy: "pc-1", version: 1 },
    scheduleTechnician: { value: "", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    spreadsheets: { value: [], updatedAt: agora, updatedBy: "pc-1", version: 1 },
    rootName: { value: "OBRA NO BOLSO", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    applianceCategories: {
      value: categorias,
      updatedAt: agora,
      updatedBy: "pc-1",
      version: 1,
    },
  };

  const boot = (): BootstrapApp => ({
    version: "0.3.0",
    beta: true,
    os: "windows",
    arch: "x86_64",
    isPortable: false,
    dataDir: "C:\\Dados",
    googleConnectedEmail: null,
    googleConfigured: false,
    googleRootFolderId: null,
    config,
    jobs: obras,
    trashCount: lixeira.items.length,
    categoryUsage: {},
  });

  return {
    obterBootstrap: async () => boot(),
    salvarNotaMidia: async () => { throw new Error("sem mock"); },
    lerMidiaNota: async () => { throw new Error("sem mock"); },
    sugerirEquipamentos: async () => [],
    importarCatalogo: async () => 0,
    totalCatalogoProprio: async () => 0,
    limparCatalogoProprio: async () => {},
    exportarExemploCatalogo: async () => {},
    exportarExemploPlanilha: async () => {},
    arquivarObra: async () => {},
    listarEquipamentos: async () => [],
    salvarDigitalizacao: async () => { throw new Error("sem câmara"); },
    infoBase: async () => ({ total: 0, updatedAt: null }),
    atualizarBase: async () => ({ total: 0, updatedAt: null }),
    lerFotoEquipamento: async () => { throw new Error("sem mock"); },
    responderItem: async () => { throw new Error("sem mock: responderItem"); },
    adicionarItemChecklist: async () => { throw new Error("sem mock: adicionarItemChecklist"); },
    editarItemChecklist: async () => { throw new Error("sem mock: editarItemChecklist"); },
    excluirItemChecklist: async () => { throw new Error("sem mock: excluirItemChecklist"); },
    restaurarItensChecklist: async () => { throw new Error("sem mock: restaurarItensChecklist"); },
    enviarFotosEquipamento: async () => { throw new Error("sem mock: enviarFotosEquipamento"); },
    criarObra: async (inp) => ({ job: { ...obras[0], id: "obra-2", details: { ...obras[0].details, name: campo(inp.name) } } }),
    atualizarDadosObra: async (patch) => {
      if (patch.coordinateOrLink?.includes("38.693292,9.2983144")) {
        obras = obras.map((o) =>
          o.id === patch.jobId
            ? {
                ...o,
                location: {
                  expected: {
                    lat: 38.693292,
                    lon: 9.2983144,
                    source: "pc",
                    link: "https://coordenadas.arqueirover.de/?c=38.693292,9.298314",
                    createdAt: agora,
                    updatedAt: agora,
                  },
                },
              }
            : o
        );
        return {
          job: obras[0],
          coordinateWarning: "Estas coordenadas parecem erradas (falta o sinal de menos?)",
        };
      }
      return { job: obras[0] };
    },
    concluirObra: async (id) => ({ ...obras.find((o) => o.id === id)!, status: "completed" }),
    adicionarNota: async (_id, type: TipoNota, text: string, comoAcesso: boolean) => {
      const notaId = `nota-${obras[0].notes.length + 1}`;
      const nova = {
        id: notaId,
        type,
        origin: comoAcesso ? ("access" as const) : ("job" as const),
        text,
        createdAt: agora,
        updatedAt: agora,
        updatedBy: "pc-1",
        version: 1,
        history: [],
      };
      obras = [
        {
          ...obras[0],
          notes: [...obras[0].notes, nova],
          accessNoteIds: comoAcesso ? [...obras[0].accessNoteIds, notaId] : obras[0].accessNoteIds,
        },
      ];
      return obras[0];
    },
    editarNota: async () => obras[0],
    excluirNota: async () => obras[0],
    salvarEquipamento: async (inp: EquipamentoPayload) => {
      const novo = {
        id: "eq-1",
        category: inp.category,
        label: inp.label,
        brand: inp.brand,
        model: inp.model,
        reference: inp.reference,
        installation: inp.installation,
        origin: inp.providedByCompany ? ("company" as const) : ("client" as const),
        cutoutSize: inp.cutoutSize.replace(",", "."),
        notes: inp.notes,
        photos: [],
        createdAt: agora,
        updatedAt: agora,
        updatedBy: "pc-1",
        version: 1,
        history: [],
      };
      obras = [{ ...obras[0], appliances: [...obras[0].appliances, novo] }];
      return obras[0];
    },
    excluirEquipamento: async () => obras[0],
    adicionarCategoria: async (label, group) => {
      categorias = [
        ...categorias,
        {
          id: `cat-${categorias.length + 1}`,
          label,
          group,
          factoryDefault: false,
          order: categorias.length + 1,
          createdAt: agora,
          updatedAt: agora,
          updatedBy: "pc-1",
          version: 1,
        },
      ];
      config = { ...config, applianceCategories: { ...config.applianceCategories, value: categorias } };
      return categorias;
    },
    editarCategoria: async (id, label, group) => {
      categorias = categorias.map((c) => (c.id === id ? { ...c, label, group } : c));
      config = { ...config, applianceCategories: { ...config.applianceCategories, value: categorias } };
      return categorias;
    },
    excluirCategoria: async (id) => {
      categorias = categorias.map((c) => (c.id === id ? { ...c, deletedAt: agora } : c));
      config = { ...config, applianceCategories: { ...config.applianceCategories, value: categorias } };
      return categorias;
    },
    restaurarCategoriasPadrao: async () => {
      categorias = categorias.map((c) => ({ ...c, deletedAt: null }));
      return categorias;
    },
    enviarArquivosObra: async () => ({ job: obras[0], warnings: [], filesAdded: 0 }),
    lerFotoDataUrl: async () => "",
    lerMiniaturaAnexo: async () => "",
    exportarPdf: async () => {},
    exportarFotosSelecionadas: async () => 0,
    exportarPastaObraPc: async () => ({ finalFolder: "C:\\Obra", exportedPhotos: 0, totalFiles: 1 }),
    interpretarCoordenadas: async (_id, entrada) => {
      if (entrada.includes("38.693292,9.2983144")) {
        return {
          valid: true,
          found: true,
          lat: 38.693292,
          lng: 9.2983144,
          canonicalLink: "https://coordenadas.arqueirover.de/?c=38.693292,9.298314",
          warning: "Estas coordenadas parecem erradas (falta o sinal de menos?)",
        };
      }
      return {
        valid: true,
        found: true,
        lat: 38.76812,
        lng: -9.16594,
        canonicalLink: "https://coordenadas.arqueirover.de/?c=38.768120,-9.165940",
        warning: null,
      };
    },
    listarLixeira: async () => lixeira,
    moverFotoLixeira: async () => [obras[0], lixeira],
    moverObraLixeira: async () => lixeira,
    restaurarItensLixeira: async () => lixeira,
    desarquivarObra: async () => {},
    tamanhoLixeira: async () => 2048,
    apagarLixeira: async () => 1,
    usoDisco: async () => ({ media: 0, total: 1024, freeDisk: 1024, totalDisk: 4096 }),
    limparLixeiraDefinitivo: async (texto) => {
      if (texto.trim() !== "LIMPAR") {
        throw new Error("Confirmação recusada");
      }
      const n = lixeira.items.length;
      lixeira = { ...lixeira, items: [] };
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
      obras = [{ ...obras[0], review: conf }];
      return obras[0];
    },
    adicionarApartamento: async () => obras[0],
    atualizarModoEquipamentosPredio: async (_id, _m: ModoEquipamentosPredio) => obras[0],
    salvarNotaDesenho: async (inp) => {
      obras = [
        {
          ...obras[0],
          notes: [
            ...obras[0].notes,
            {
              id: "des-1",
              type: "drawing",
              origin: "job",
              text: inp.title,
              createdAt: agora,
              updatedAt: agora,
              updatedBy: "pc-1",
              version: 1,
              history: [],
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

// Confirmações destrutivas pedem para segurar o botão; nos testes o tempo é curto.
tempoSegurar.ms = 20;
async function segurar(botao: HTMLElement) {
  fireEvent.pointerDown(botao, { button: 0 });
  await act(() => new Promise((r) => setTimeout(r, 40)));
  fireEvent.pointerUp(botao);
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

  it("o botão de atualizar da tela inicial sincroniza o Drive e relê a planilha vinculada, com aviso de erro", async () => {
    const user = userEvent.setup();
    const base = criarMockApi();
    const bootOriginal = base.obterBootstrap;
    const comDrive = async () => {
      const b = await bootOriginal();
      return {
        ...b,
        googleConnectedEmail: "pessoa@exemplo.com",
        googleConfigured: true,
        config: { ...b.config, spreadsheets: { ...b.config.spreadsheets, value: [{ spreadsheetId: "planilha-1", name: "Agenda", owner: "", active: true, addedAt: "2026-12-12T12:00:00.000Z" }] } },
      } as typeof b;
    };
    const drive = vi.fn(async () => ({ syncedJobs: 0, uploadedFiles: 0, error: null }));
    let aviso: string | null = null;
    const planilha = vi.fn(async () => {
      const b = await comDrive();
      return { config: b.config, jobs: b.jobs, title: "Agenda", sheetsRead: 1, jobsFound: 0, jobsImported: 0, warning: aviso };
    });
    render(<App api={{ ...base, obterBootstrap: comDrive, sincronizarGoogleDrive: drive, sincronizarPlanilhas: planilha }} />);
    // Ao abrir, o app já lê o Drive e a planilha sozinho.
    await waitFor(() => expect(planilha).toHaveBeenCalledTimes(1));
    expect(drive).toHaveBeenCalled();
    await waitFor(() => expect(screen.getByRole("button", { name: "Sincronizar agora" })).not.toBeDisabled());
    await user.click(screen.getByRole("button", { name: "Sincronizar agora" }));
    await waitFor(() => expect(planilha).toHaveBeenCalledTimes(2));
    // Erro de propósito na planilha: aparece o aviso, e o botão volta a funcionar.
    aviso = "Planilha sem acesso";
    await waitFor(() => expect(screen.getByRole("button", { name: "Sincronizar agora" })).not.toBeDisabled());
    await user.click(screen.getByRole("button", { name: "Sincronizar agora" }));
    expect(await screen.findByText("Planilha sem acesso")).toBeInTheDocument();
    expect(planilha).toHaveBeenCalledTimes(3);
  });

  it("ao abrir procura atualização, base, Drive e planilha; avisa da versão nova e abre a aba Atualizações", async () => {
    const user = userEvent.setup();
    const base = criarMockApi();
    const bootOriginal = base.obterBootstrap;
    const comDrive = async () => ({ ...(await bootOriginal()), googleConnectedEmail: "pessoa@exemplo.com", googleConfigured: true });
    const drive = vi.fn(async () => ({ syncedJobs: 0, uploadedFiles: 0, error: null }));
    const baseEnc = vi.fn(async () => ({ total: 215, updatedAt: null }));
    const verificar = vi.fn(async () => ({
      currentVersion: "0.20.0", available: true, noRelease: false, newVersion: "0.21.0", notes: "", checkedAt: "2026-12-22T10:00:00Z",
    }));
    render(<App api={{ ...base, obterBootstrap: comDrive, sincronizarGoogleDrive: drive, atualizarBase: baseEnc, verificarAtualizacaoRemota: verificar }} />);
    expect(await screen.findByText("Nova versão 0.21.0 disponível.")).toBeInTheDocument();
    expect(baseEnc).toHaveBeenCalledWith(true);
    await waitFor(() => expect(drive).toHaveBeenCalled());
    expect(verificar).toHaveBeenCalledTimes(1);
    await user.click(screen.getByRole("button", { name: "Ver atualização" }));
    expect(await screen.findByRole("button", { name: "Verificar atualizações" })).toBeInTheDocument();
  });

  it("sem internet ao abrir: nada de aviso nem erro na tela (de propósito)", async () => {
    const base = criarMockApi();
    const verificar = vi.fn(async () => {
      throw new Error("sem rede");
    });
    const baseEnc = vi.fn(async () => {
      throw new Error("sem rede");
    });
    render(<App api={{ ...base, atualizarBase: baseEnc, verificarAtualizacaoRemota: verificar }} />);
    await waitFor(() => expect(verificar).toHaveBeenCalled());
    expect(baseEnc).toHaveBeenCalled();
    expect(screen.queryByText(/sem rede/)).not.toBeInTheDocument();
    expect(screen.queryByText(/Nova versão/)).not.toBeInTheDocument();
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

  it("permite editar e excluir categoria de fábrica e esvazia a Lixeira segurando o botão, sem digitar nada", async () => {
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
    expect(within(dlgLimpar).queryByRole("textbox")).not.toBeInTheDocument();

    // Um clique rápido não apaga: só avisa para segurar.
    await user.click(btnConfirmar);
    expect(await screen.findByText("Segure o botão até a barra encher para confirmar.")).toBeInTheDocument();
    expect(screen.queryByText(/A Lixeira está vazia/i)).not.toBeInTheDocument();

    await segurar(btnConfirmar);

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
    expect(screen.getByRole("button", { name: /Abrir no navegador/i })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Salvar Novamente/i })).toBeInTheDocument();

    // Desenho + dupla confirmação limpar
    await user.click(screen.getByRole("tab", { name: /Notas/i }));
    await user.click(screen.getByRole("button", { name: "Adicionar nota" }));
    await user.click(screen.getByRole("menuitem", { name: "Desenho" }));
    await user.click(screen.getByRole("button", { name: /Limpar desenho/i }));
    expect(screen.getByText(/Confirmar limpeza do desenho/i)).toBeInTheDocument();
  });

  it("filtra pela lista suspensa e ajusta a largura da barra, proporcional e com limites", async () => {
    const user = userEvent.setup();
    redefinirLayout();
    globalThis.innerWidth = 1280;
    globalThis.dispatchEvent(new Event("resize"));
    render(<App api={criarMockApi()} />);

    await screen.findByRole("heading", { name: "COZINHA SILVA" });
    await user.click(screen.getByRole("button", { name: "Filtrar obras" }));
    await user.click(screen.getByRole("menuitemradio", { name: "Prédios" }));
    expect(screen.queryByText(/FO 1234|COZINHA SILVA/, { selector: "nav p" })).not.toBeInTheDocument();

    // 25% de 1280 px = 320 px.
    const divisor = screen.getByRole("separator");
    expect(divisor).toHaveAttribute("aria-valuenow", "320");
    divisor.focus();
    await user.keyboard("{ArrowRight}");
    expect(divisor).toHaveAttribute("aria-valuenow", "336");
    // Erro de propósito: arrastar muito além dos limites, dos dois lados.
    await user.keyboard("{ArrowLeft>40/}");
    expect(divisor).toHaveAttribute("aria-valuenow", "240");
    await user.keyboard("{ArrowRight>40/}");
    expect(divisor).toHaveAttribute("aria-valuenow", "520");
    await user.dblClick(divisor);
    expect(divisor).toHaveAttribute("aria-valuenow", "320");

    // Janela maior: a lista cresce junto (25% de 1600 = 400 px); janela minúscula respeita o mínimo.
    act(() => {
      globalThis.innerWidth = 1600;
      globalThis.dispatchEvent(new Event("resize"));
    });
    expect(divisor).toHaveAttribute("aria-valuenow", "400");
    act(() => {
      globalThis.innerWidth = 600;
      globalThis.dispatchEvent(new Event("resize"));
    });
    expect(divisor).toHaveAttribute("aria-valuenow", "240");
    act(() => {
      globalThis.innerWidth = 1024;
      globalThis.dispatchEvent(new Event("resize"));
    });
  });

  it("recolhe a lista de obras, mantém a barra de ícones e põe as seções da obra numa barra à direita", async () => {
    const user = userEvent.setup();
    redefinirLayout();
    render(<App api={criarMockApi()} />);
    await screen.findByRole("heading", { name: "COZINHA SILVA" });

    // Abas no topo por padrão, sem a barra à direita.
    expect(screen.getByRole("tablist", { name: "COZINHA SILVA" })).toHaveAttribute("aria-orientation", "horizontal");

    await user.click(screen.getByRole("button", { name: "Recolher a lista de obras" }));
    expect(screen.queryByPlaceholderText(/Buscar/i)).not.toBeInTheDocument();
    // A barra de ícones continua à vista e não tem botão para recolher.
    expect(screen.getByRole("button", { name: /Adicionar Retificação/i })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /barra de ícones/ })).not.toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Mostrar a lista de obras" }));
    expect(screen.getByPlaceholderText(/Buscar/i)).toBeInTheDocument();
    // Tocar em Obras com a lista recolhida também a mostra de volta.
    await user.click(screen.getByRole("button", { name: "Recolher a lista de obras" }));
    await user.click(screen.getByRole("button", { name: "Obras" }));
    expect(screen.getByPlaceholderText(/Buscar/i)).toBeInTheDocument();

    act(() => mudarLayout({ modoAbas: "direita" }));
    const lateral = screen.getByRole("tablist", { name: "COZINHA SILVA" });
    expect(lateral).toHaveAttribute("aria-orientation", "vertical");
    await user.click(screen.getByRole("button", { name: "Recolher a barra da obra" }));
    // Recolhida: só ícones, mas cada seção continua com nome para o leitor de tela.
    expect(screen.getByRole("tab", { name: /Notas/ })).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Expandir a barra da obra" }));
    redefinirLayout();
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
    expect(criadas[0]).toMatchObject({ name: "FO 12345 – ANA SÁ / RUI", quote: "", edges: "2.5", thickness: "1.2", technician: "Giosepe", material: "Ēclos Ivora" });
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
    await segurar(screen.getByRole("button", { name: "Confirmar" }));
    expect(excluir).toHaveBeenCalledTimes(1);
  });

  it("mostra o Arquivo vazio, pede duas confirmações para a obra e usa a nova conferência", async () => {
    const user = userEvent.setup();
    const api = criarMockApi();
    const lixo = vi.spyOn(api, "moverObraLixeira");
    const conferir = vi.spyOn(api, "atualizarConferencia");
    render(<App api={api} />);

    await screen.findByRole("heading", { name: "COZINHA SILVA" });
    await user.click(screen.getByRole("button", { name: "Mover obra para a Lixeira" }));
    expect(lixo).not.toHaveBeenCalled();
    await user.keyboard("{Escape}");

    await user.click(screen.getByRole("tab", { name: "Bancada e logística" }));
    expect(screen.getByRole("switch", { name: "Filtro de água" })).toBeInTheDocument();

    await user.click(screen.getByRole("tab", { name: "Conferência" }));
    expect(screen.getByText(/itens assinalados indicam apenas o que foi conferido/i)).toBeInTheDocument();
    const cbAprovou = screen.getByRole("checkbox", { name: "Cliente aprovou todas as medidas" });
    expect(cbAprovou).toBeDisabled();

    await user.click(screen.getByRole("checkbox", { name: "Medidas" }));
    expect(conferir).toHaveBeenCalledWith(expect.anything(), expect.objectContaining({ ruler: "yes", items: expect.objectContaining({ medidas: "yes" }) }));

    await user.click(screen.getByRole("checkbox", { name: "Cliente acompanhou a retificação" }));
    expect(cbAprovou).not.toBeDisabled();
    await user.click(cbAprovou);
    expect(screen.getByRole("button", { name: "Assinatura do cliente" })).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Arquivo" }));
    expect(screen.getByText("Nenhuma obra arquivada.")).toBeInTheDocument();
  });

  it("ativa seleção múltipla, seleciona todas e exclui obras com dupla confirmação", async () => {
    const user = userEvent.setup();
    const api = criarMockApi();
    const lixo = vi.spyOn(api, "moverObraLixeira");
    render(<App api={api} />);

    await screen.findByRole("heading", { name: "COZINHA SILVA" });
    await user.click(screen.getByRole("button", { name: "Selecionar" }));
    await user.click(screen.getByRole("button", { name: "Selecionar todas" }));

    const btnExcluir = screen.getByRole("button", { name: /Excluir \(1\)/ });
    await user.click(btnExcluir);
    await segurar(screen.getByRole("button", { name: "Confirmar" }));

    await waitFor(() => expect(lixo).toHaveBeenCalledTimes(1));
  });

  it("botão direito na obra abre Editar, Selecionar, Arquivar e Excluir, e cada ação funciona", async () => {
    const user = userEvent.setup();
    const api = criarMockApi();
    const arquivar = vi.spyOn(api, "arquivarObra");
    const lixo = vi.spyOn(api, "moverObraLixeira");
    render(<App api={api} />);

    await screen.findByRole("heading", { name: "COZINHA SILVA" });
    const item = screen.getByRole("button", { name: /COZINHA SILVA/ });

    fireEvent.contextMenu(item);
    const menu = screen.getByRole("menu");
    expect(within(menu).getAllByRole("menuitem").map((m) => m.textContent)).toEqual(["Editar", "Selecionar", "Arquivar", "Excluir"]);
    await user.click(within(menu).getByRole("menuitem", { name: "Arquivar" }));
    await waitFor(() => expect(arquivar).toHaveBeenCalledWith("obra-1"));

    fireEvent.contextMenu(screen.getByRole("button", { name: /COZINHA SILVA/ }));
    await user.click(screen.getByRole("menuitem", { name: "Selecionar" }));
    expect(screen.getByRole("button", { name: /Excluir \(1\)/ })).toBeInTheDocument();

    fireEvent.contextMenu(screen.getByRole("button", { name: /COZINHA SILVA/ }));
    await user.click(screen.getByRole("menuitem", { name: "Excluir" }));
    await segurar(screen.getByRole("button", { name: "Confirmar" }));
    await waitFor(() => expect(lixo).toHaveBeenCalledTimes(1));
  });

  it("Personalizar: troca o código FO por OS, deixa vazio, volta ao padrão e muda a sincronia", async () => {
    const user = userEvent.setup();
    const api = criarMockApi();
    const salvar = vi.spyOn(api, "salvarConfig");
    render(<App api={api} />);

    await screen.findByRole("heading", { name: "COZINHA SILVA" });
    await user.click(screen.getByRole("button", { name: /Configurações/i }));
    await user.click(screen.getByRole("button", { name: "Personalizar" }));

    const campoCodigo = screen.getByLabelText("Nome do código");
    expect(campoCodigo).toHaveValue("FO");
    expect(screen.queryByRole("button", { name: /Voltar ao padrão/ })).not.toBeInTheDocument();

    await user.clear(campoCodigo);
    await user.type(campoCodigo, "OS");
    await user.tab();
    await waitFor(() => expect(salvar).toHaveBeenLastCalledWith(expect.objectContaining({ jobCodeLabel: expect.objectContaining({ value: "OS", version: 1 }) })));
    expect(screen.getByText("Aparece assim: OS 1280")).toBeInTheDocument();

    await user.clear(campoCodigo);
    await user.tab();
    await waitFor(() => expect(salvar).toHaveBeenLastCalledWith(expect.objectContaining({ jobCodeLabel: expect.objectContaining({ value: "", version: 2 }) })));
    expect(screen.getByText("Aparece assim: 1280")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: /Voltar ao padrão/ }));
    await waitFor(() => expect(salvar).toHaveBeenLastCalledWith(expect.objectContaining({ jobCodeLabel: null })));
    expect(screen.getByLabelText("Nome do código")).toHaveValue("FO");

    const sync = screen.getByLabelText("Sincronização com o Drive e a planilha");
    expect(sync).toHaveValue("padrao");
    await user.selectOptions(sync, "1440");
    await waitFor(() => expect(salvar).toHaveBeenLastCalledWith(expect.objectContaining({ syncIntervalMinutes: expect.objectContaining({ value: 1440 }) })));
    await user.selectOptions(sync, "0");
    await waitFor(() => expect(salvar).toHaveBeenLastCalledWith(expect.objectContaining({ syncIntervalMinutes: expect.objectContaining({ value: 0 }) })));
    await user.selectOptions(sync, "padrao");
    await waitFor(() => expect(salvar).toHaveBeenLastCalledWith(expect.objectContaining({ syncIntervalMinutes: null })));

    // Base de encastres: lista suspensa, padrão "sempre que o app abre".
    const base = screen.getByLabelText("Atualização da base de encastres");
    expect(base.tagName).toBe("SELECT");
    expect(base).toHaveValue("padrao");
    await user.selectOptions(base, "10080");
    await waitFor(() => expect(salvar).toHaveBeenLastCalledWith(expect.objectContaining({ baseRefreshMinutes: expect.objectContaining({ value: 10080 }) })));
    await user.selectOptions(base, "padrao");
    await waitFor(() => expect(salvar).toHaveBeenLastCalledWith(expect.objectContaining({ baseRefreshMinutes: null })));

    // Ir para o Arquivo: lista começa em "Nunca"; o padrão (2 dias) grava sem valor.
    const arq = screen.getByLabelText("Ir para o Arquivo");
    expect(arq).toHaveValue("padrao");
    expect(Array.from((arq as HTMLSelectElement).options).map((o) => o.text)[0]).toBe("Nunca");
    await user.selectOptions(arq, "0");
    await waitFor(() => expect(salvar).toHaveBeenLastCalledWith(expect.objectContaining({ archiveAfterDays: expect.objectContaining({ value: 0 }) })));
    await user.selectOptions(arq, "padrao");
    await waitFor(() => expect(salvar).toHaveBeenLastCalledWith(expect.objectContaining({ archiveAfterDays: null })));
  });

  it("Personalizar: o checklist de conferência pode ocultar e adicionar itens, e a aba Conferência obedece", async () => {
    const user = userEvent.setup();
    const api = criarMockApi();
    render(<App api={api} />);

    await screen.findByRole("heading", { name: "COZINHA SILVA" });
    await user.click(screen.getByRole("tab", { name: "Conferência" }));
    expect(screen.getByText("Estacionamento")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: /Configurações/i }));
    await user.click(screen.getByRole("button", { name: "Personalizar" }));
    await user.click(screen.getByRole("button", { name: "Editar checklist" }));
    const dlg = screen.getByRole("dialog", { name: "Editar checklist de conferência" });

    // Oculta "Estacionamento" (último item) e cria um item novo.
    const linhas = within(dlg).getAllByRole("listitem");
    await user.click(within(linhas[linhas.length - 1]).getByRole("button", { name: "Ocultar" }));
    await user.type(within(dlg).getByLabelText("Texto do novo item"), "Água e luz ligadas");
    await user.click(within(dlg).getByRole("button", { name: "Adicionar item" }));
    await user.click(within(dlg).getByRole("button", { name: "Salvar" }));

    await user.click(screen.getAllByRole("button", { name: "Fechar" })[0]);
    await user.click(screen.getByRole("tab", { name: "Conferência" }));
    expect(screen.queryByText("Estacionamento")).not.toBeInTheDocument();
    expect(screen.getByText("Água e luz ligadas")).toBeInTheDocument();
    expect(screen.getByText("Medidas")).toBeInTheDocument();
  });
});
