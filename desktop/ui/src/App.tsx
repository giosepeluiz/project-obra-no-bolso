import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { invalidarCacheObra } from "./photoCache";
import {
  IcoAjustes, IcoArquivo, IcoBusca, IcoCaixa, IcoCaixaCerta, IcoCertoDuplo,
  IcoDisco, IcoLapis, IcoLixo, IcoMais, IcoCasaPredio, IcoPrancheta,
  IcoPredio, IcoSincronizar,
} from "./icons";
import { MenuContexto, type EstadoMenuContexto } from "./components/ContextMenu";
import { RotuloCodigoContext, codigoComRotulo, rotuloDaConfig } from "./jobLabel";
import { BotaoBarra, DuplaConfirmacao, type Pedido, SeloDrive, estadoDriveObra, Vazio } from "./components/ui";
import { CamadaProcessando, processando } from "./components/Processing";
import { notificar, notificarAviso, notificarErro, notificarSucesso, ToastContainer } from "./components/Toast";
import { Divisor } from "./components/Divider";
import { LAYOUT_PADRAO, LIMITES, larguraEmPx, limitar, mudarLayout, useLarguraJanela, useLayout } from "./layout";
import type { ApiDesktop, EquipamentoPayload, NotaDesenhoPayload, NovaObraPayload } from "./api/tauri";
import type {
  ItemChecklist,
  BootstrapApp,
  Conferencia,
  ConfigSincronizada,
  ContextoFoto,
  EstadoObra,
  FonteApp,
  IndiceLixeira,
  Obra,
  TemaApp,
  TipoNota,
  Tecnico
} from "./types";
import { resolverIdioma, traduzir } from "./i18n";
import { ObraDetalhe } from "./components/JobDetail";
import { NovaObraModal } from "./components/NewJobModal";
import { LixeiraView } from "./components/TrashView";
import { ArquivoView } from "./components/ArchiveView";
import { ControlesLista } from "./components/ListControls";
import { selecionarComTeclas } from "./data/selection";
import { arquivada, diasNaLista } from "./lifecycle";
import { ConfiguracoesModal } from "./components/SettingsModal";
import { GerenciarCategoriasModal } from "./components/ManageCategoriesModal";
import { ITENS_FABRICA, atualizarItens, nomeDoItem } from "./checklist";
import { lerOrdem, apartamentosDe, donoDoArquivo, obrasSoltas, predioDe } from "./data/building";
import { organizarObras, type AgrupamentoLista, type FiltroLista, type OrdemLista } from "./data/jobList";

const ESCALAS_FONTE: Record<FonteApp, string> = {
  pequeno: "0.875",
  medio: "1",
  grande: "1.15",
  muito_grande: "1.3",
};

const ESTADO_OBRA_I18N: Record<EstadoObra, string> = {
  prepared: "retificacao.estado_preparada",
  in_progress: "retificacao.estado_em_obra",
  completed: "retificacao.estado_concluida",
};

interface AppProps {
  api: ApiDesktop;
}

export function App({ api }: AppProps) {
  const [bootstrap, setBootstrap] = useState<BootstrapApp | null>(null);
  const [lixeira, setLixeira] = useState<IndiceLixeira>({ schema: 1, items: [], updatedAt: "" });
  const [obraSelecionadaId, setObraSelecionadaId] = useState<string | null>(null);
  const [visao, setVisao] = useState<"obras" | "arquivo" | "lixeira">("obras");
  const [busca, setBusca] = useState("");
  // Barras recolhíveis e largura da lista proporcional à janela (com mínimo e máximo).
  const layout = useLayout();
  const janela = useLarguraJanela();
  const larguraLista = larguraEmPx(layout.listaFracao, janela, LIMITES.lista);
  const [filtro, setFiltro] = useState<FiltroLista>("todas");
  const [agrupamento, setAgrupamento] = useState<AgrupamentoLista>("data");
  const [ordem, setOrdem] = useState<OrdemLista>("data_asc");
  const [modoSelecaoObras, setModoSelecaoObras] = useState(false);
  const [obrasSelecionadasIds, setObrasSelecionadasIds] = useState<string[]>([]);
  // Última obra clicada na seleção: ponto de partida do Shift + clique.
  const [ancoraObras, setAncoraObras] = useState<string | null>(null);
  const [pedidoExcluirLote, setPedidoExcluirLote] = useState<Pedido | null>(null);
  const [menuObra, setMenuObra] = useState<EstadoMenuContexto | null>(null);
  const [editarSolicitado, setEditarSolicitado] = useState<{ id: string; n: number } | null>(null);

  const [modalNovaObra, setModalNovaObra] = useState(false);
  const [modalConfig, setModalConfig] = useState(false);
  const [abaConfig, setAbaConfig] = useState<"aparencia" | "atualizacoes">("aparencia");
  const [modalCategorias, setModalCategorias] = useState(false);
  const [modalItens, setModalItens] = useState(false);
  const [sincronizandoDrive, setSincronizandoDrive] = useState(false);
  // Leitura da planilha disparada pelo botão de atualizar (gira o mesmo ícone).
  const [lendoPlanilha, setLendoPlanilha] = useState(false);
  const planilhaEmCursoRef = useRef(false);
  const [erroDrive, setErroDrive] = useState<string | null>(null);
  const syncEmCursoRef = useRef(false);
  const guardarItens = (value: ItemChecklist[]) =>
    setBootstrap((prev) => (prev ? { ...prev, config: { ...prev.config, checklistItems: { value } } } : prev));
  const [logotipoEmpresaUrl, setLogotipoEmpresaUrl] = useState<string | null>(null);

  const carregarTudo = useCallback(async () => {
    const boot = await api.obterBootstrap();
    setBootstrap(boot);
    const lix = await api.listarLixeira();
    setLixeira(lix);
    setObraSelecionadaId((atual) =>
      atual && boot.jobs.some((o) => o.id === atual) ? atual : obrasSoltas(boot.jobs)[0]?.id ?? null
    );
    try {
      const logo = await api.lerLogotipoEmpresaDataUrl();
      setLogotipoEmpresaUrl(logo);
    } catch {
      setLogotipoEmpresaUrl(null);
    }
  }, [api]);

  useEffect(() => {
    void carregarTudo();
  }, [carregarTudo]);

  const sincronizarDrive = useCallback(async (manual = false) => {
    if (!api.sincronizarGoogleDrive || syncEmCursoRef.current) return;
    syncEmCursoRef.current = true;
    setSincronizandoDrive(true);
    setErroDrive(null);
    try {
      const res = await api.sincronizarGoogleDrive();
      if (res.error) {
        setErroDrive(res.error);
        if (manual) notificarErro(res.error);
      } else if (manual) {
        notificarSucesso(traduzir(resolverIdioma(bootstrap?.config.language.value ?? "pt-BR"), "toast.sync_concluida"));
      }
      const bootAtualizado = await api.obterBootstrap();
      setBootstrap(bootAtualizado);
    } catch (e) {
      const msg = e instanceof Error ? e.message : String(e);
      setErroDrive(msg);
      if (manual) notificarErro(msg);
    } finally {
      syncEmCursoRef.current = false;
      setSincronizandoDrive(false);
    }
  }, [api, bootstrap?.config.language.value]);

  const chaveAlteracoesObras = useMemo(() => {
    if (!bootstrap) return "";
    return bootstrap.jobs
      .filter((o) => !o.deletedAt)
      .map((o) => `${o.id}:${o.version}:${o.photos.length}:${o.accessVideos.length}:${o.notes.length}:${o.appliances.length}:${o.attachments.length}`)
      .join("|");
  }, [bootstrap]);

  // Intervalo escolhido em Personalizar: ausente = automático (padrão), 0 = manual, 1440 = 1 vez por dia ao abrir.
  const intervaloSync = bootstrap?.config.syncIntervalMinutes?.value;
  const temPlanilhas = (bootstrap?.config.spreadsheets.value.length ?? 0) > 0;

  /**
   * Drive e, se houver planilhas vinculadas, a planilha também. No botão de atualizar (manual),
   * o aviso de erro da planilha aparece; no automático ela é opcional e falha em silêncio.
   */
  const sincronizarTudo = useCallback(async (manual = false) => {
    await sincronizarDrive(manual);
    if (api.sincronizarPlanilhas && temPlanilhas && !planilhaEmCursoRef.current) {
      planilhaEmCursoRef.current = true;
      setLendoPlanilha(true);
      try {
        const res = await api.sincronizarPlanilhas();
        setBootstrap(await api.obterBootstrap());
        if (manual && res.warning) notificarErro(res.warning);
      } catch (e) {
        if (manual) notificarErro(e instanceof Error ? e.message : String(e));
      } finally {
        planilhaEmCursoRef.current = false;
        setLendoPlanilha(false);
      }
    }
    try {
      localStorage.setItem("obra_ultima_sync", String(Date.now()));
    } catch {
      // Sem armazenamento (testes): só deixa de lembrar a hora.
    }
  }, [api, sincronizarDrive, temPlanilhas]);

  // Alterações locais seguem para o Drive logo depois, exceto no modo manual e no diário.
  useEffect(() => {
    if (!bootstrap?.googleConnectedEmail || intervaloSync === 0 || intervaloSync === 1440) return;
    const idTimer = window.setTimeout(() => {
      void sincronizarDrive();
    }, 2500);
    return () => window.clearTimeout(idTimer);
  }, [bootstrap?.googleConnectedEmail, chaveAlteracoesObras, sincronizarDrive, intervaloSync]);

  useEffect(() => {
    if (!bootstrap?.googleConnectedEmail || intervaloSync === 0) return;
    const ultima = () => {
      try {
        return Number(localStorage.getItem("obra_ultima_sync") ?? 0);
      } catch {
        return 0;
      }
    };
    if (intervaloSync === undefined) {
      const aoFocar = () => void sincronizarDrive();
      window.addEventListener("focus", aoFocar);
      const idIntervalo = window.setInterval(() => void sincronizarDrive(), 45_000);
      return () => {
        window.removeEventListener("focus", aoFocar);
        window.clearInterval(idIntervalo);
      };
    }
    if (intervaloSync === 1440) {
      const hojeIso = new Date().toLocaleDateString("sv-SE");
      try {
        if (localStorage.getItem("obra_sync_dia") !== hojeIso) {
          localStorage.setItem("obra_sync_dia", hojeIso);
          void sincronizarTudo();
        }
      } catch {
        void sincronizarTudo();
      }
      return;
    }
    const ms = intervaloSync * 60_000;
    const seVencido = () => {
      if (Date.now() - ultima() >= ms) void sincronizarTudo();
    };
    seVencido();
    window.addEventListener("focus", seVencido);
    const idIntervalo = window.setInterval(() => void sincronizarTudo(), ms);
    return () => {
      window.removeEventListener("focus", seVencido);
      window.clearInterval(idIntervalo);
    };
  }, [bootstrap?.googleConnectedEmail, intervaloSync, sincronizarDrive, sincronizarTudo]);

  const idioma = resolverIdioma(bootstrap?.config.language.value ?? "pt-BR");
  const t = useCallback(
    (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v),
    [idioma]
  );

  // Aplicar tema, idioma e escala de fonte em tempo real
  useEffect(() => {
    if (!bootstrap) return;
    const cfg = bootstrap.config;
    const fonte = (cfg.font.value as FonteApp) || "medio";
    document.documentElement.style.setProperty("--app-font-scale", ESCALAS_FONTE[fonte] ?? "1");
    document.documentElement.lang = idioma;
    document.documentElement.setAttribute("data-animacoes", cfg.animations?.value === false ? "nao" : "sim");

    const temaCfg = (cfg.theme.value as TemaApp) || "sistema";
    const prefereEscuro =
      typeof window.matchMedia === "function" &&
      window.matchMedia("(prefers-color-scheme: dark)").matches;
    const efetivo = temaCfg === "sistema" ? (prefereEscuro ? "escuro" : "claro") : temaCfg;
    document.documentElement.setAttribute("data-theme", efetivo);
  }, [bootstrap, idioma]);

  useEffect(() => {
    const relogio = window.setInterval(() => void carregarTudo(), 3_600_000);
    return () => window.clearInterval(relogio);
  }, []);

  // Base de encastres, conforme Personalizar: sem escolha = sempre que o app abre; 1440 = uma vez
  // por dia; 10080 = uma vez por semana; 0 = só quando a pessoa pedir.
  const intervaloBase = bootstrap?.config.baseRefreshMinutes?.value;
  // Prazo até a obra ir sozinha para o Arquivo (Personalizar); null = nunca.
  const diasArquivo = diasNaLista(bootstrap?.config.archiveAfterDays?.value);
  const configCarregada = bootstrap !== null;
  // Sempre que o app abre: procura atualização do app, a base de encastres, a planilha e o Google Drive.
  // Cada um falha em silêncio (sem internet, sem conta); os prazos de Personalizar valem depois disso.
  const verificacaoAoAbrir = useRef(false);
  useEffect(() => {
    if (!configCarregada || verificacaoAoAbrir.current) return;
    verificacaoAoAbrir.current = true;
    void api.atualizarBase(true).catch(() => {});
    if (bootstrap?.googleConnectedEmail) void sincronizarTudo();
    void api.verificarAtualizacaoRemota?.()
      .then((res) => {
        if (!res.available || !res.newVersion) return;
        notificar(t("atualizacao.aviso_nova", { v: res.newVersion }), "info", 15_000, {
          rotulo: t("atualizacao.ver"),
          aoClicar: () => {
            setAbaConfig("atualizacoes");
            setModalConfig(true);
          },
        });
      })
      .catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [configCarregada]);
  useEffect(() => {
    if (!configCarregada || !intervaloBase) return;
    const relogio = window.setInterval(() => void api.atualizarBase(false, intervaloBase).catch(() => {}), 3_600_000);
    return () => window.clearInterval(relogio);
  }, [configCarregada, intervaloBase, api]);

  const gruposObras = useMemo(() => {
    if (!bootstrap) return [];
    const hojeIso = new Date().toLocaleDateString("sv-SE");
    return organizarObras(
      obrasSoltas(bootstrap.jobs).filter((o) => !arquivada(o, diasArquivo)),
      {
        textoExtra: (o) => (o.type === "building" ? apartamentosDe(bootstrap.jobs, o.id).map((a) => a.details.name.value).join(" ") : ""),
        busca,
        filtro,
        agrupamento,
        ordem,
        hojeIso,
        idioma,
        rotulos: {
          hoje: t("lista.grupo_hoje"),
          semData: t("lista.grupo_sem_data"),
          anteriores: t("lista.grupo_anteriores"),
          planilha: t("lista.filtro_planilha"),
          preparada: t("retificacao.estado_preparada"),
          emObra: t("retificacao.estado_em_obra"),
          concluida: t("retificacao.estado_concluida"),
        },
      },
    );
  }, [bootstrap, busca, filtro, agrupamento, ordem, idioma]);

  const totalObrasVisiveis = useMemo(
    () => gruposObras.reduce((soma, g) => soma + g.itens.length, 0),
    [gruposObras],
  );

  const obrasVisiveisIds = useMemo(
    () => gruposObras.flatMap((g) => g.itens.map((o) => o.id)),
    [gruposObras],
  );


  const obraAtual: Obra | null = useMemo(() => {
    if (!bootstrap || !obraSelecionadaId) return null;
    // O apartamento vai para o Arquivo com o prédio.
    return bootstrap.jobs.find((o) => o.id === obraSelecionadaId && !arquivada(predioDe(bootstrap.jobs, o) ?? o, diasArquivo)) ?? null;
  }, [bootstrap, obraSelecionadaId]);
  const predioAtual = useMemo(() => (bootstrap && obraAtual ? predioDe(bootstrap.jobs, obraAtual) : null), [bootstrap, obraAtual]);
  const apartamentosAtuais = useMemo(
    () => (bootstrap && obraAtual?.type === "building" ? apartamentosDe(bootstrap.jobs, obraAtual.id) : []),
    [bootstrap, obraAtual],
  );

  /** De quem é a foto, o vídeo ou o PDF: a galeria do prédio mistura os dos apartamentos. */
  const donoDe = (id: string, padrao = obraAtual?.id ?? ""): string =>
    donoDoArquivo(obraAtual ? [obraAtual, ...apartamentosAtuais] : [], id) ?? padrao;

  const substituirObraLocal = useCallback((atualizada: Obra) => {
    setBootstrap((prev) =>
      prev
        ? {
            ...prev,
            jobs: prev.jobs.map((o) => (o.id === atualizada.id ? atualizada : o)),
          }
        : prev
    );
  }, []);

  if (!bootstrap) {
    return (
      <div className="flex h-screen items-center justify-center bg-[var(--color-background)] text-sm text-[var(--color-muted-foreground)]">
        {traduzir("pt-BR", "comum.carregando")}
      </div>
    );
  }

  const listaAtual = bootstrap.config.technicians;
  const tecnicos = {
    lista: listaAtual?.value ?? [],
    onMudar: async (value: Tecnico[]) => {
      const config = await api.salvarConfig({
        ...bootstrap.config,
        technicians: { value, updatedAt: new Date().toISOString(), updatedBy: "pc", version: (listaAtual?.version ?? 0) + 1 },
      });
      setBootstrap((prev) => (prev ? { ...prev, config } : prev));
    },
  };

  const rotuloCodigo = rotuloDaConfig(bootstrap.config);

  /** Menu de botão direito de uma obra da lista. */
  const abrirMenuObra = (e: React.MouseEvent, o: Obra) => {
    e.preventDefault();
    setMenuObra({
      x: e.clientX,
      y: e.clientY,
      itens: [
        {
          rotulo: t("lista.menu_editar"),
          icone: IcoLapis,
          agir: () => {
            setModoSelecaoObras(false);
            setVisao("obras");
            setObraSelecionadaId(o.id);
            setEditarSolicitado({ id: o.id, n: Date.now() });
          },
        },
        {
          rotulo: t("lista.menu_selecionar"),
          icone: IcoCaixaCerta,
          agir: () => {
            setModoSelecaoObras(true);
            setObrasSelecionadasIds((prev) => (prev.includes(o.id) ? prev : [...prev, o.id]));
          },
        },
        {
          rotulo: t("lista.menu_arquivar"),
          icone: IcoArquivo,
          agir: async () => {
            const ids = modoSelecaoObras && obrasSelecionadasIds.includes(o.id) ? [...obrasSelecionadasIds] : [o.id];
            for (const id of ids) await api.arquivarObra(id);
            setObrasSelecionadasIds([]);
            setModoSelecaoObras(false);
            await carregarTudo();
            notificarSucesso(t("toast.obra_arquivada"));
          },
        },
        {
          rotulo: t("comum.excluir"),
          icone: IcoLixo,
          perigo: true,
          agir: () => {
            const ids = modoSelecaoObras && obrasSelecionadasIds.includes(o.id) ? [...obrasSelecionadasIds] : [o.id];
            setPedidoExcluirLote({
              pergunta: `${t("comum.excluir")} (${ids.length})?`,
              agir: async () => {
                for (const id of ids) await api.moverObraLixeira(id);
                setObrasSelecionadasIds([]);
                setModoSelecaoObras(false);
                await carregarTudo();
                notificarSucesso(t("toast.obras_lixeira", { n: ids.length }));
              },
            });
          },
        },
      ],
    });
  };

  return (
    <RotuloCodigoContext.Provider value={rotuloCodigo}>
    <div className="relative flex h-screen w-screen gap-3 overflow-hidden bg-[var(--color-background)] p-3 text-[var(--color-foreground)]">
      {/* Barra de ícones: logotipo, ação principal em destaque e destinos (igual à barra do Android). Nunca é recolhida. */}
      <nav aria-label={t("app.nome")} className="painel anim-entrar flex w-[72px] shrink-0 flex-col items-center gap-2 py-4">
        {logotipoEmpresaUrl ? (
          <img src={logotipoEmpresaUrl} alt={t("logo.empresa")} className="logo-empresa mb-2 h-10 w-12 object-contain" />
        ) : (
          <img src="/brand/symbol-128.png" alt={t("app.nome")} className="mb-2 h-10 w-10 object-contain" />
        )}
        <button
          type="button"
          aria-label={t("lista.adicionar_retificacao")}
          title={t("lista.adicionar_retificacao")}
          onClick={() => setModalNovaObra(true)}
          className="mb-3 inline-flex h-12 w-12 cursor-pointer items-center justify-center rounded-full bg-[var(--color-primary)] text-[var(--color-on-primary)] shadow-[0_6px_16px_rgb(31_58_95_/_0.35)] ring-4 ring-[var(--color-surface)] hover:opacity-95"
        >
          <IcoMais className="h-6 w-6" strokeWidth={2.5} aria-hidden="true" />
        </button>
        {(
          [
            ["obras", t("nav.obras"), IcoCasaPredio, 0],
            ["arquivo", t("nav.arquivo"), IcoArquivo, obrasSoltas(bootstrap.jobs).filter((o) => arquivada(o, diasArquivo)).length],
            ["lixeira", t("lixeira.titulo"), IcoLixo, lixeira.items.length],
            ["config", t("config.titulo"), IcoAjustes, 0],
          ] as const
        ).map(([id, rotulo, Icone, quantos]) => {
          const ativo = id === (modalConfig ? "config" : visao);
          return (
            <button
              key={id}
              type="button"
              aria-label={rotulo}
              title={rotulo}
              aria-current={ativo ? "page" : undefined}
              onClick={() => {
                if (id === "config") {
                  setAbaConfig("aparencia");
                  return setModalConfig(true);
                }
                setVisao(id);
                // Com a lista recolhida, tocar em Obras/Arquivo/Lixeira volta a mostrá-la.
                if (!layout.listaAberta) mudarLayout({ listaAberta: true });
              }}
              className={`relative inline-flex h-11 w-11 cursor-pointer items-center justify-center rounded-xl ${id === "config" ? "order-last" : ""} ${
                ativo ? "bg-[#1F3A5F] text-[#F2B705] shadow-sm" : "text-[var(--color-muted-foreground)] hover:bg-[var(--color-surface-muted)] hover:text-[var(--color-foreground)]"
              }`}
            >
              <Icone className="h-5 w-5" aria-hidden="true" />
              {!!quantos && (
                <span className="absolute -top-1 -right-1 rounded-full bg-[var(--color-accent-warm)] px-1.5 text-[10px] leading-4 font-bold text-[var(--color-on-accent-warm)]">
                  {quantos}
                </span>
              )}
            </button>
          );
        })}
        {/* Sempre aqui, aberta ou recolhida: a lista desliza e o botão não sai do lugar. */}
        <BotaoBarra
          lado="esq"
          aberta={layout.listaAberta}
          rotulo={t(layout.listaAberta ? "layout.ocultar_lista" : "layout.mostrar_lista")}
          onClick={() => mudarLayout({ listaAberta: !layout.listaAberta })}
          className="mt-auto"
        />
      </nav>

      {/* Lista de obras num painel próprio */}
      <aside
        inert={!layout.listaAberta}
        aria-hidden={!layout.listaAberta}
        // Recolhida, a margem negativa engole também o espaço entre os painéis.
        style={{ width: layout.listaAberta ? larguraLista : 0, marginLeft: layout.listaAberta ? 0 : -12, opacity: layout.listaAberta ? 1 : 0, borderWidth: layout.listaAberta ? undefined : 0 }}
        className="painel barra-lateral flex shrink-0 flex-col overflow-hidden"
      >
       <div style={{ width: larguraLista - 2 }} className="flex min-h-0 flex-1 flex-col">
        <div className="border-b border-[var(--color-border)] p-4">
          <div className="flex items-center gap-2.5">
            <div className="min-w-0 flex-1">
              <p className="font-marca truncate text-lg text-[var(--color-foreground)]">
                <span className="font-bold">Obra</span>{" "}
                <span className="font-normal">no</span>{" "}
                <span className="font-bold">Bolso</span>
              </p>
              <p className="mt-0.5 flex items-center gap-1 text-[11px] font-medium text-[var(--color-muted-foreground)]">
                <IcoDisco className="h-3 w-3 shrink-0" />
                <span className="truncate">
                  {bootstrap.googleNeedsReconnect
                    ? t("armazenamento.drive_reconectar")
                    : bootstrap.googleConnectedEmail
                      ? t("armazenamento.drive_ligado")
                      : t("armazenamento.modo_local")}
                </span>
              </p>
            </div>
          </div>

          <div className="relative mt-3">
            <IcoBusca className="pointer-events-none absolute top-2.5 left-2.5 h-3.5 w-3.5 text-[var(--color-muted-foreground)]" />
            <input
              type="search"
              aria-label={t("lista.buscar_placeholder")}
              placeholder={t("lista.buscar_placeholder")}
              value={busca}
              onChange={(e) => setBusca(e.target.value)}
              className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)] py-2 pr-3 pl-8 text-xs"
            />
          </div>

          <div className="relative mt-2">
            <ControlesLista
              t={t}
              filtro={filtro}
              onFiltro={(f) => {
                setFiltro(f);
                setVisao("obras");
              }}
              agrupamento={agrupamento}
              onAgrupamento={setAgrupamento}
              ordem={ordem}
              onOrdem={setOrdem}
              modoSelecao={modoSelecaoObras}
              onAlternarSelecao={() => {
                setModoSelecaoObras((v) => !v);
                setObrasSelecionadasIds([]);
              }}
              extra={
                <>
                {bootstrap.googleConnectedEmail && api.sincronizarGoogleDrive && (
                  <button
                    type="button"
                    aria-label={sincronizandoDrive || lendoPlanilha ? t("drive.sincronizando") : t("drive.sincronizar_agora")}
                    title={sincronizandoDrive || lendoPlanilha ? t("drive.sincronizando") : t("drive.sincronizar_agora")}
                    disabled={sincronizandoDrive || lendoPlanilha}
                    onClick={() => void sincronizarTudo(true)}
                    className={`inline-flex h-10 w-10 shrink-0 cursor-pointer items-center justify-center rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] hover:bg-[var(--color-surface-muted)] disabled:cursor-default disabled:opacity-40 ${
                      erroDrive ? "border-[var(--status-err-fg)] text-[var(--status-err-fg)]" : ""
                    }`}
                  >
                    <IcoSincronizar
                      className={`h-[18px] w-[18px] ${sincronizandoDrive || lendoPlanilha ? "animate-spin text-[var(--color-primary)]" : ""}`}
                      aria-hidden="true"
                    />
                  </button>
                )}
                </>
              }
            />

            {modoSelecaoObras && (
              <div className="mt-2 flex flex-wrap items-center justify-between gap-1.5 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)] px-2 py-1.5">
                <button
                  type="button"
                  onClick={() => {
                    const todasMarcadas =
                      obrasVisiveisIds.length > 0 &&
                      obrasVisiveisIds.every((id) => obrasSelecionadasIds.includes(id));
                    setObrasSelecionadasIds(todasMarcadas ? [] : obrasVisiveisIds);
                  }}
                  className="inline-flex cursor-pointer items-center gap-1.5 rounded-md px-2 py-1 text-xs font-semibold text-[var(--color-foreground)] hover:bg-[var(--color-surface)]"
                >
                  <IcoCertoDuplo className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>
                    {obrasVisiveisIds.length > 0 &&
                    obrasVisiveisIds.every((id) => obrasSelecionadasIds.includes(id))
                      ? t("fotos.limpar_selecao")
                      : t("fotos.selecionar_todas")}
                  </span>
                </button>
                {obrasSelecionadasIds.length > 0 && (
                  <button
                    type="button"
                    onClick={() => {
                      const selecionadas = [...obrasSelecionadasIds];
                      setPedidoExcluirLote({
                        pergunta: `${t("comum.excluir")} (${selecionadas.length})?`,
                        agir: async () => {
                          for (const id of selecionadas) {
                            await api.moverObraLixeira(id);
                          }
                          setObrasSelecionadasIds([]);
                          setModoSelecaoObras(false);
                          await carregarTudo();
                          notificarSucesso(t("toast.obras_lixeira", { n: selecionadas.length }));
                        },
                      });
                    }}
                    className="inline-flex cursor-pointer items-center gap-1.5 rounded-md bg-[var(--status-err-fg)] px-2.5 py-1 text-xs font-semibold text-[var(--color-surface)] hover:opacity-90"
                  >
                    <IcoLixo className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>
                      {t("comum.excluir")} ({obrasSelecionadasIds.length})
                    </span>
                  </button>
                )}
              </div>
            )}
          </div>
        </div>

        <nav aria-label={t("lista.titulo")} className="flex min-h-0 flex-1 flex-col overflow-y-auto p-2">
          {totalObrasVisiveis === 0 ? (
            <Vazio icone={IcoPrancheta} texto={bootstrap.jobs.length === 0 ? t("lista.sem_retificacoes") : t("lista.vazio")} />
          ) : (
            <div className="space-y-3">
              {gruposObras.map((grupo) => (
                <div key={grupo.chave} className="space-y-1">
                  {grupo.titulo && (
                    <div className="flex items-center justify-between px-2 pt-1 text-[11px] font-bold tracking-wide text-[var(--color-muted-foreground)] uppercase">
                      <span className="truncate">{grupo.titulo}</span>
                      <span>{grupo.itens.length}</span>
                    </div>
                  )}
                  <ul className="space-y-1">
                    {grupo.itens.map((o) => {
                      const marcada = obrasSelecionadasIds.includes(o.id);
                      const ativa = modoSelecaoObras ? marcada : visao === "obras" && o.id === (predioAtual?.id ?? obraSelecionadaId);
                      const apts = o.type === "building" ? apartamentosDe(bootstrap.jobs, o.id) : [];
                      return (
                        <li key={o.id}>
                          <button
                            type="button"
                            onContextMenu={(e) => abrirMenuObra(e, o)}
                            onMouseDown={(e) => {
                              if (e.shiftKey) e.preventDefault(); // Shift + clique não seleciona texto.
                            }}
                            onClick={(e) => {
                              // Ctrl ou Shift + clique marcam como no Windows, mesmo com a seleção desligada.
                              const teclas = { ctrl: e.ctrlKey || e.metaKey, shift: e.shiftKey };
                              if (modoSelecaoObras || teclas.ctrl || teclas.shift) {
                                // Fora da seleção, a obra aberta entra junto (como o item já selecionado no Windows).
                                const aberta = visao === "obras" && obraSelecionadaId && obraSelecionadaId !== o.id ? [obraSelecionadaId] : [];
                                const base = modoSelecaoObras ? obrasSelecionadasIds : teclas.shift ? [] : aberta;
                                const ancora = modoSelecaoObras ? ancoraObras : visao === "obras" ? obraSelecionadaId : null;
                                const res = selecionarComTeclas(obrasVisiveisIds, base, ancora, o.id, teclas);
                                setModoSelecaoObras(true);
                                setObrasSelecionadasIds(res.selecionadas);
                                setAncoraObras(res.ancora);
                              } else {
                                setVisao("obras");
                                setObraSelecionadaId(o.id);
                              }
                            }}
                            className={`w-full cursor-pointer rounded-xl border px-3 py-2.5 text-left transition-colors ${
                              ativa
                                ? "border-transparent bg-[var(--status-info-bg)] shadow-[inset_3px_0_0_var(--color-primary)]"
                                : "border-transparent hover:bg-[var(--color-surface-muted)]"
                            }`}
                          >
                            <div className="flex items-center justify-between gap-2">
                              {modoSelecaoObras &&
                                (marcada ? (
                                  <IcoCaixaCerta className="h-4 w-4 shrink-0 text-[var(--color-primary)]" aria-hidden="true" />
                                ) : (
                                  <IcoCaixa className="h-4 w-4 shrink-0 text-[var(--color-muted-foreground)]" aria-hidden="true" />
                                ))}
                              {o.type === "building" && <IcoPredio className="h-4 w-4 shrink-0 text-[var(--color-primary)]" aria-label={t("campo.predio")} />}
                              <p className="min-w-0 flex-1 truncate text-sm font-semibold">{o.details.name.value}</p>
                              {(Boolean(bootstrap.googleConnectedEmail) || Boolean(o.spreadsheetOnly)) && (
                                <SeloDrive estado={estadoDriveObra(o, sincronizandoDrive)} t={t} />
                              )}
                            </div>
                            <p className="mt-0.5 truncate text-[11px] text-[var(--color-muted-foreground)]">
                              {o.details.fo.value ? `${codigoComRotulo(o.details.fo.value, rotuloCodigo)} · ` : ""}
                              {o.details.client.value || o.details.address.value || t(ESTADO_OBRA_I18N[o.status])}
                            </p>
                            {apts.length > 0 && (
                              <p className="mt-0.5 truncate text-[11px] font-medium">
                                {t(apts.length === 1 ? "predio.um_apartamento" : "predio.n_apartamentos", { n: apts.length })} ·{" "}
                                {t("predio.progresso", { n: apts.filter((a) => a.status === "completed").length, total: apts.length })}
                              </p>
                            )}
                          </button>
                        </li>
                      );
                    })}
                  </ul>
                </div>
              ))}
            </div>
          )}
        </nav>

       </div>
      </aside>
      {layout.listaAberta && <Divisor
        rotulo={t("lista.redimensionar")}
        largura={larguraLista}
        min={LIMITES.lista.min}
        max={LIMITES.lista.max}
        mudar={(px) => mudarLayout({ listaFracao: limitar(px, LIMITES.lista.min, LIMITES.lista.max) / janela })}
        redefinir={() => mudarLayout({ listaFracao: LAYOUT_PADRAO.listaFracao })}
      />}

      {/* Área principal */}
      <main className={`flex min-w-0 flex-1 flex-col ${visao === "obras" && obraAtual ? "" : "painel overflow-hidden"}`}>
        {visao === "lixeira" ? (
          <LixeiraView
            lixeira={lixeira}
            idioma={idioma}
            onRestaurar={async (ids) => {
              const novaLix = await api.restaurarItensLixeira(ids);
              setLixeira(novaLix);
              await carregarTudo();
              notificarSucesso(t("toast.lixeira_restaurada"));
            }}
            onTamanho={(ids) => api.tamanhoLixeira(ids)}
            onApagar={async (ids) => {
              await api.apagarLixeira(ids, "LIMPAR");
              await carregarTudo();
              notificarSucesso(t("toast.lixeira_limpa"));
            }}
            onLimparDefinitivo={async (texto) => {
              await api.limparLixeiraDefinitivo(texto);
              await carregarTudo();
              notificarSucesso(t("toast.lixeira_limpa"));
            }}
          />
        ) : visao === "arquivo" ? (
          <ArquivoView
            obras={obrasSoltas(bootstrap.jobs).filter((o) => arquivada(o, diasArquivo))}
            diasNaLista={diasArquivo}
            idioma={idioma}
            onDesarquivar={async (ids) => {
              for (const id of ids) await api.desarquivarObra(id);
              await carregarTudo();
              // Uma só: abre a obra na lista; várias: continua no Arquivo.
              if (ids.length === 1) {
                setObraSelecionadaId(ids[0]);
                setVisao("obras");
                notificarSucesso(t("toast.obra_desarquivada"));
              } else {
                notificarSucesso(t("toast.obras_desarquivadas", { n: ids.length }));
              }
            }}
            onLixeira={async (ids) => {
              for (const id of ids) await api.moverObraLixeira(id);
              await carregarTudo();
              notificarSucesso(ids.length === 1 ? t("toast.obra_lixeira") : t("toast.obras_lixeira", { n: ids.length }));
            }}
          />
        ) : obraAtual ? (
          <ObraDetalhe
            obra={obraAtual}
            predio={predioAtual}
            apartamentos={apartamentosAtuais}
            ordemApartamentos={lerOrdem(bootstrap.config.apartmentOrder?.value)}
            onOrdemApartamentos={async (ordem) => {
              const cfg = bootstrap.config;
              try {
                const config = await api.salvarConfig({
                  ...cfg,
                  apartmentOrder: ordem === "asc" ? null : { value: ordem, updatedAt: new Date().toISOString(), updatedBy: cfg.language.updatedBy, version: (cfg.apartmentOrder?.version ?? 0) + 1 },
                });
                setBootstrap((prev) => (prev ? { ...prev, config } : prev));
              } catch (e) {
                notificarErro(String(e));
              }
            }}
            onAbrirObra={setObraSelecionadaId}
            idioma={idioma}
            driveConectado={Boolean(bootstrap.googleConnectedEmail)}
            sincronizandoDrive={sincronizandoDrive}
            categorias={bootstrap.config.applianceCategories.value}
            scanner={
              api.listarScanners && api.capturarPaginaScanner
                ? {
                    onListarScanners: () => api.listarScanners!(),
                    onCapturarScanner: (inp) => api.capturarPaginaScanner!(inp),
                    onSalvarPaginas: async (base64s) => {
                      let ultima = obraAtual;
                      for (const b64 of base64s) {
                        ultima = await api.salvarDigitalizacao(obraAtual.id, b64);
                      }
                      substituirObraLocal(ultima);
                    },
                  }
                : undefined
            }
            usoCategorias={bootstrap.jobs
              .flatMap((o) => o.appliances)
              .filter((e) => !e.deletedAt)
              .reduce<Record<string, number>>((soma, e) => ({ ...soma, [e.category]: (soma[e.category] ?? 0) + 1 }), {})}
            onEnviarArquivos={async (ctx: ContextoFoto, caminhos: string[], mutar: boolean, destinoId = obraAtual.id) => {
              const res = await api.enviarArquivosObra(destinoId, ctx, caminhos, mutar);
              substituirObraLocal(res.job);
              if (res.filesAdded > 0) notificarSucesso(t("toast.arquivos_enviados", { n: res.filesAdded }));
              if (res.warnings.length > 0) notificarAviso(res.warnings.join(" · "));
            }}
            onEscolherArquivos={async (ctx: ContextoFoto, mutar: boolean, destinoId = obraAtual.id) => {
              const paths = await api.selecionarArquivosDialogo(true);
              if (paths.length === 0) return;
              const res = await api.enviarArquivosObra(destinoId, ctx, paths, mutar);
              substituirObraLocal(res.job);
              if (res.filesAdded > 0) notificarSucesso(t("toast.arquivos_enviados", { n: res.filesAdded }));
              if (res.warnings.length > 0) notificarAviso(res.warnings.join(" · "));
            }}
            onLerFotoUrl={(oId, fId, min) => api.lerFotoDataUrl(donoDe(fId, oId), fId, min)}
            onLerVideoUrl={(oId, vId) =>
              api.lerVideoAcesso ? api.lerVideoAcesso(donoDe(vId, oId), vId) : Promise.resolve("")
            }
            onCopiarArquivo={async (tipo, id) => {
              if (!api.copiarArquivoClipboard) return;
              await api.copiarArquivoClipboard(donoDe(id), tipo, id);
              notificarSucesso(t("menu_ctx.copiado"));
            }}
            onCompartilharArquivo={async (tipo, id) => {
              if (!api.compartilharArquivoWindows) return;
              await api.compartilharArquivoWindows(donoDe(id), tipo, id);
            }}
            onImprimirFoto={async (id) => {
              if (!api.imprimirArquivoWindows) return;
              await api.imprimirArquivoWindows(donoDe(id), "photo", id);
            }}
            onCopiarEnderecoDrive={(fileId) => {
              if (!fileId) {
                notificarAviso(t("menu_ctx.sem_link_drive"));
                return;
              }
              const url = `https://drive.google.com/file/d/${fileId}/view`;
              void navigator.clipboard?.writeText(url).catch(() => undefined);
              notificarAviso(t("menu_ctx.aviso_privado"));
            }}
            onNotificar={(msg) => notificarSucesso(msg)}
            onLerMiniaturaAnexo={(oId, aId) => api.lerMiniaturaAnexo(donoDe(aId, oId), aId)}
            onLerPaginaAnexo={api.lerPaginaAnexo ? (oId, aId, largura) => api.lerPaginaAnexo!(donoDe(aId, oId), aId, largura) : undefined}
            onAbrirAnexo={
              api.abrirAnexo
                ? async (anexoId) => {
                    try {
                      await api.abrirAnexo!(donoDe(anexoId), anexoId);
                    } catch (e) {
                      notificarErro(String(e));
                    }
                  }
                : undefined
            }
            logoEmpresaUrl={logotipoEmpresaUrl}
            onLerDesenho={(oId, png) => api.lerDesenhoDataUrl(oId, png)}
            onExportarPdf={async (nome) => {
              const destino = await api.salvarArquivoDialogo(`${nome.replace(/[\\/:*?"<>|]/g, "-")}.pdf`, ["pdf"]);
              if (!destino) return;
              await processando(t("processando.download"), () => api.exportarPdf(destino));
              notificarSucesso(t("toast.pdf_salvo", { destino }));
            }}
            onExportarFotos={async (fotoIds, emZip) => {
              if (emZip) {
                const dest = await api.salvarArquivoDialogo(`${obraAtual.details.name.value}.zip`, ["zip"]);
                if (!dest) return;
                const n = await processando(t("processando.download"), () => api.exportarFotosSelecionadas(obraAtual.id, fotoIds, dest, true));
                notificarSucesso(t("toast.zip_baixado", { n, destino: dest }));
              } else {
                const pasta = await api.selecionarPastaDialogo();
                if (!pasta) return;
                const n = await processando(t("processando.download"), () => api.exportarFotosSelecionadas(obraAtual.id, fotoIds, pasta, false));
                notificarSucesso(t("toast.fotos_baixadas", { n, destino: pasta }));
              }
            }}
            onBaixarVideo={async (videoId) => {
              if (!api.exportarVideo) return;
              const pasta = await api.selecionarPastaDialogo();
              if (!pasta) return;
              const exportarVideo = api.exportarVideo;
              const final = await processando(t("processando.download"), () => exportarVideo(donoDe(videoId), videoId, pasta));
              notificarSucesso(t("toast.video_baixado", { destino: final }));
            }}
            onBaixarAnexos={
              api.baixarAnexos
                ? async () => {
                    const pasta = await api.selecionarPastaDialogo();
                    if (!pasta) return;
                    try {
                      const r = await processando(t("processando.download"), () => api.baixarAnexos!(obraAtual.id, pasta));
                      const pastas = r.foldersFound + r.foldersCreated > 0 && !obraAtual.buildingId
                        ? ` ${t("toast.pastas_apartamentos", { n: r.foldersFound, m: r.foldersCreated })}`
                        : "";
                      if (r.saved > 0) notificarSucesso(t("toast.anexos_baixados", { n: r.saved, destino: pasta }) + pastas);
                      else if (r.unchanged > 0) notificarSucesso(t("toast.anexos_ja_estavam", { n: r.unchanged }));
                      else if (r.missing === 0) notificarAviso(t("toast.sem_anexos"));
                      if (r.missing > 0) notificarAviso(t("toast.anexos_faltando", { n: r.missing }));
                    } catch (e) {
                      notificarErro(String(e));
                    }
                  }
                : undefined
            }
            onEnviarWhatsApp={api.enviarWhatsApp ? (passo, parte, texto) => api.enviarWhatsApp!(obraAtual.id, passo, parte, texto) : undefined}
            onExportarPastaObra={async () => {
              const pasta = await api.selecionarPastaDialogo();
              if (!pasta) return;
              const res = await processando(t("processando.download"), () => api.exportarPastaObraPc(obraAtual.id, pasta));
              notificarSucesso(t("toast.pasta_obra_exportada", { n: res.totalFiles, destino: res.finalFolder }));
            }}
            onGirarFotos={
              api.girarFotos
                ? async (fotoIds, graus) => {
                    // Na galeria do prédio, a seleção pode juntar fotos de vários apartamentos.
                    for (const dono of new Set(fotoIds.map((id) => donoDe(id)))) {
                      const atualizada = await api.girarFotos!(dono, fotoIds.filter((id) => donoDe(id) === dono), graus);
                      substituirObraLocal(atualizada);
                    }
                    invalidarCacheObra(obraAtual.id);
                    notificarSucesso(t("toast.fotos_giradas", { n: fotoIds.length }));
                  }
                : undefined
            }
            onMoverFotoLixeira={async (fotoId) => {
              const [atualizada, novaLix] = await api.moverFotoLixeira(donoDe(fotoId), fotoId);
              invalidarCacheObra(obraAtual.id);
              substituirObraLocal(atualizada);
              setLixeira(novaLix);
              notificarSucesso(t("toast.foto_excluida"));
            }}
            onMoverObraLixeira={async () => {
              await api.moverObraLixeira(obraAtual.id);
              if (predioAtual) setObraSelecionadaId(predioAtual.id);
              await carregarTudo();
              notificarSucesso(t("toast.obra_lixeira"));
            }}
            onConcluirObra={async () => {
              const atualizada = await api.concluirObra(obraAtual.id, []);
              substituirObraLocal(atualizada);
              notificarSucesso(t("toast.obra_concluida"));
            }}
            onAtualizarDados={async (patch) => {
              const res = await api.atualizarDadosObra({ jobId: obraAtual.id, ...patch });
              substituirObraLocal(res.job);
              if (res.coordinateWarning) notificarAviso(res.coordinateWarning);
            }}
            onInterpretarCoordenadas={(entrada) => api.interpretarCoordenadas(obraAtual.id, entrada)}
            onAdicionarNota={async (tipo: TipoNota, texto: string, comoAcesso: boolean) => {
              const atualizada = await api.adicionarNota(obraAtual.id, tipo, texto, comoAcesso);
              substituirObraLocal(atualizada);
              notificarSucesso(t("toast.nota_salva"));
              return atualizada;
            }}
            onGravacao={async (tipo, titulo, base64, ms) => {
              substituirObraLocal(await api.salvarNotaMidia(obraAtual.id, tipo, titulo, base64, ms));
              notificarSucesso(t("toast.nota_salva"));
            }}
            onLerGravacao={(notaId) => api.lerMidiaNota(obraAtual.id, notaId)}
            onEditarNota={async (notaId, texto) => {
              const atualizada = await api.editarNota(obraAtual.id, notaId, texto);
              substituirObraLocal(atualizada);
              notificarSucesso(t("toast.nota_salva"));
            }}
            onExcluirNota={async (notaId) => {
              const atualizada = await api.excluirNota(obraAtual.id, notaId);
              substituirObraLocal(atualizada);
              notificarSucesso(t("toast.nota_excluida"));
            }}
            onReordenarNotas={async (notaIds) => {
              if (!api.reordenarNotas) return;
              const atualizada = await api.reordenarNotas(obraAtual.id, notaIds);
              substituirObraLocal(atualizada);
            }}
            tecnicos={tecnicos}
            catalogo={{
              listar: async () => {
                const lista = await api.listarEquipamentos();
                if (lista.length > 0) return lista;
                await api.atualizarBase(false).catch(() => {});
                return api.listarEquipamentos();
              },
              lerFoto: async () => {
                const [caminho] = await api.selecionarArquivosDialogo(false, [{ name: "JPG, PNG", extensions: ["jpg", "jpeg", "png"] }]);
                return caminho ? api.lerFotoEquipamento(caminho) : null;
              },
              lerQuadro: api.lerQuadroEtiqueta,
              guardarQuadro: api.guardarQuadroEtiqueta,
              escolherFotos: () => api.selecionarArquivosDialogo(true, [{ name: "JPG, PNG", extensions: ["jpg", "jpeg", "png"] }]),
              anexarPdf: async () => {
                const caminhos = await api.selecionarArquivosDialogo(true, [{ name: "PDF", extensions: ["pdf"] }]);
                if (caminhos.length === 0) return 0;
                const res = await api.enviarArquivosObra(obraAtual.id, "appliance", caminhos, false);
                substituirObraLocal(res.job);
                if (res.filesAdded > 0) notificarSucesso(t("toast.arquivos_enviados", { n: res.filesAdded }));
                if (res.warnings.length > 0) notificarAviso(res.warnings.join(" · "));
                return res.filesAdded;
              },
            }}
            onSalvarEquipamento={async (payload: EquipamentoPayload, fotos?: string[]) => {
              let atualizada = await api.salvarEquipamento(payload);
              if (fotos && fotos.length > 0) {
                const alvoId =
                  payload.applianceId ||
                  atualizada.appliances.find((e) => !obraAtual.appliances.some((a) => a.id === e.id))?.id;
                if (alvoId) {
                  const res = await api.enviarFotosEquipamento(atualizada.id, alvoId, fotos);
                  atualizada = res.job;
                  const avisos = res.warnings ?? res.avisos ?? [];
                  if (avisos.length > 0) notificarAviso(avisos.join(" · "));
                }
              }
              substituirObraLocal(atualizada);
              notificarSucesso(t("toast.equipamento_salvo"));
            }}
            onExcluirEquipamento={async (eqId) => {
              const atualizada = await api.excluirEquipamento(obraAtual.id, eqId);
              substituirObraLocal(atualizada);
              notificarSucesso(t("toast.equipamento_excluido"));
            }}
            onAbrirGerenciarCategorias={() => setModalCategorias(true)}
            itensChecklist={atualizarItens(bootstrap.config.checklistItems?.value ?? ITENS_FABRICA)}
            itensConferencia={bootstrap.config.reviewChecklist?.value}
            editarSolicitado={editarSolicitado}
            onGerenciarItens={() => setModalItens(true)}
            onResponderItem={async (itemId, resposta) => {
              const atualizada = await api.responderItem(obraAtual.id, itemId, resposta);
              substituirObraLocal(atualizada);
            }}
            onFotosEquipamento={async (equipamentoId) => {
              const caminhos = await api.selecionarArquivosDialogo(true, [
                { name: "JPG / PNG", extensions: ["jpg", "jpeg", "png"] },
              ]);
              if (caminhos.length === 0) return;
              const res = await api.enviarFotosEquipamento(obraAtual.id, equipamentoId, caminhos);
              substituirObraLocal(res.job);
              notificarSucesso(t("toast.arquivos_enviados", { n: caminhos.length }));
              const avisos = res.warnings ?? res.avisos ?? [];
              if (avisos.length > 0) notificarAviso(avisos.join(" · "));
            }}
            onAtualizarConferencia={async (conf: Conferencia) => {
              const atualizada = await api.atualizarConferencia(obraAtual.id, conf);
              substituirObraLocal(atualizada);
            }}
            onAdicionarApartamentos={async (nomes) => {
              const [predio, ...novos] = await api.adicionarApartamentos(obraAtual.id, nomes);
              setBootstrap((prev) => (prev ? { ...prev, jobs: [...prev.jobs.map((o) => (o.id === predio.id ? predio : o)), ...novos] } : prev));
              notificarSucesso(t("predio.adicionados", { n: novos.length }));
            }}
            onMarcarEquipamento={async (equipamentoId, modo) => {
              const atualizada = await api.marcarEquipamentoApartamento(obraAtual.id, equipamentoId, modo);
              substituirObraLocal(atualizada);
              return atualizada;
            }}
            onSalvarDesenho={async (payload: NotaDesenhoPayload) => {
              const atualizada = await api.salvarNotaDesenho(payload);
              substituirObraLocal(atualizada);
              notificarSucesso(t("toast.nota_salva"));
            }}
            onAbrirLink={(url) => void api.abrirLinkExterno(url)}
          />
        ) : (
          <div className="flex flex-1 flex-col items-center justify-center gap-3 p-8 text-center">
            {logotipoEmpresaUrl ? (
              <img src={logotipoEmpresaUrl} alt={t("logo.empresa")} className="logo-empresa max-h-64 w-full max-w-lg" />
            ) : (
              <>
                <img src="/brand/wordmark-transparent.png" alt={t("app.nome")} className="logo-tema-claro w-full max-w-2xl object-contain" />
                <img src="/brand/wordmark-transparent-light.png" alt={t("app.nome")} className="logo-tema-escuro w-full max-w-2xl object-contain" />
              </>
            )}
            <p className="max-w-md text-sm text-[var(--color-muted-foreground)]">
              {t("lista.selecione_uma_obra")}
            </p>
          </div>
        )}
      </main>

      <NovaObraModal
        aberto={modalNovaObra}
        tecnicos={tecnicos}
        idioma={idioma}
        onFechar={() => setModalNovaObra(false)}
        onInterpretarCoordenadas={(ent) => api.interpretarCoordenadas(null, ent)}
        onCriar={async (payload: NovaObraPayload) => {
          const res = await api.criarObra(payload);
          await carregarTudo();
          setObraSelecionadaId(res.job.id);
          setVisao("obras");
          notificarSucesso(t("toast.obra_criada"));
          if (res.coordinateWarning) notificarAviso(res.coordinateWarning);
        }}
      />

      <ConfiguracoesModal
        aberto={modalConfig}
        abaInicial={abaConfig}
        tecnicos={tecnicos}
        usoDisco={() => api.usoDisco()}
        lerBase={() => api.infoBase()}
        atualizarBase={() => api.atualizarBase(true)}
        bootstrap={bootstrap}
        idioma={idioma}
        logotipoEmpresaUrl={logotipoEmpresaUrl}
        onFechar={() => setModalConfig(false)}
        onSalvarConfig={async (cfg: ConfigSincronizada) => {
          const salva = await api.salvarConfig(cfg);
          setBootstrap((prev) => (prev ? { ...prev, config: salva } : prev));
        }}
        onAdicionarPlanilha={async (idOuUrl, nome) => {
          const salva = await api.adicionarPlanilhaConfig(idOuUrl, nome);
          setBootstrap((prev) => (prev ? { ...prev, config: salva } : prev));
        }}
        onRemoverPlanilha={async (id) => {
          const salva = await api.removerPlanilhaConfig(id);
          setBootstrap((prev) => (prev ? { ...prev, config: salva } : prev));
        }}
        onRemoverLogotipoEmpresa={async () => {
          const atual = bootstrap.config.logo;
          const salva = await api.salvarConfig({
            ...bootstrap.config,
            logo: { value: null, updatedAt: new Date().toISOString(), updatedBy: "pc", version: atual.version + 1 },
          });
          setBootstrap((prev) => (prev ? { ...prev, config: salva } : prev));
          setLogotipoEmpresaUrl(null);
        }}
        onSelecionarLogotipoEmpresa={async () => {
          const files = await api.selecionarArquivosDialogo(false, [
            { name: "Imagens", extensions: ["png", "jpg", "jpeg", "svg"] },
          ]);
          if (files.length === 0) return;
          const salva = await api.salvarLogotipoEmpresa(files[0]);
          setBootstrap((prev) => (prev ? { ...prev, config: salva } : prev));
          const logo = await api.lerLogotipoEmpresaDataUrl();
          setLogotipoEmpresaUrl(logo);
        }}
        onAbrirGerenciarCategorias={() => {
          setModalConfig(false);
          setModalCategorias(true);
        }}
        onExportarDados={async () => {
          const dest = await api.salvarArquivoDialogo("obra-no-bolso-backup.json", ["json"]);
          if (!dest) return;
          const n = await processando(t("processando.download"), () => api.exportarDadosLocais(dest));
          notificarSucesso(t("toast.backup_exportado", { n, destino: dest }));
        }}
        onImportarDados={async () => {
          const files = await api.selecionarArquivosDialogo(false, [
            { name: "JSON", extensions: ["json"] },
          ]);
          if (files.length === 0) return;
          const n = await api.importarDadosLocais(files[0]);
          await carregarTudo();
          notificarSucesso(t("toast.backup_importado", { n }));
        }}
        onApagarDadosLocais={async () => {
          await api.apagarDadosLocaisSeguro();
          await carregarTudo();
        }}
        onAbrirLink={(url) => void api.abrirLinkExterno(url)}
        onConectarGoogle={async () => {
          const st = await api.conectarGoogleDrive?.();
          if (st) {
            setBootstrap((prev) =>
              prev
                ? { ...prev, googleConnectedEmail: st.email ?? null, googleRootFolderId: st.rootFolderId ?? null, googleConfigured: st.configured }
                : prev
            );
            if (st.email) notificarSucesso(t("toast.google_conectado", { email: st.email }));
            void sincronizarDrive();
          }
        }}
        onDesconectarGoogle={async () => {
          const st = await api.desconectarGoogleDrive?.();
          if (st) {
            setBootstrap((prev) =>
              prev
                ? { ...prev, googleConnectedEmail: null, googleRootFolderId: null, googleConfigured: st.configured }
                : prev
            );
          }
        }}
        buscarPlanilhas={api.buscarPlanilhasDrive}
        permitirPlanilhas={api.permitirPlanilhasDrive}
        onEscolherPlanilhaDrive={api.escolherPlanilhaDrive ? () => api.escolherPlanilhaDrive!() : undefined}
        onValidarEVincularPlanilha={
          api.validarEVincularPlanilha
            ? async (idOuUrl, nome) => {
                const res = await api.validarEVincularPlanilha!(idOuUrl, nome);
                setBootstrap((prev) => (prev ? { ...prev, config: res.config, jobs: res.jobs } : prev));
                return res;
              }
            : undefined
        }
        onSincronizarPlanilhas={
          api.sincronizarPlanilhas
            ? async () => {
                const res = await api.sincronizarPlanilhas!();
                setBootstrap((prev) => (prev ? { ...prev, config: res.config, jobs: res.jobs } : prev));
                return res;
              }
            : undefined
        }
        onSincronizarDrive={api.sincronizarGoogleDrive ? sincronizarDrive : undefined}
        sincronizandoDrive={sincronizandoDrive}
        erroDrive={erroDrive}
      />

      <GerenciarCategoriasModal
        aberto={modalItens}
        idioma={idioma}
        titulo={traduzir(idioma, "itens.gerenciar")}
        rotuloNovo={traduzir(idioma, "itens.novo")}
        rotuloRestaurar={traduzir(idioma, "itens.restaurar")}
        categorias={(atualizarItens(bootstrap.config.checklistItems?.value ?? ITENS_FABRICA)).map((i) => ({
          ...i,
          label: nomeDoItem(i, (k) => traduzir(idioma, k)),
        }))}
        grupos={["bancada", "logistica"].map((g) => [g, traduzir(idioma, `itens.${g}`)] as [string, string])}
        tipos={["simNao", "lado", "nivel"].map((v) => [v, traduzir(idioma, `itens.tipo.${v}`)] as [string, string])}
        onFechar={() => setModalItens(false)}
        onAdicionar={async (r, g, tipo) => guardarItens(await api.adicionarItemChecklist(r, g, tipo!))}
        onEditar={async (id, r, g) => guardarItens(await api.editarItemChecklist(id, r, g))}
        onExcluir={async (id) => guardarItens(await api.excluirItemChecklist(id))}
        onRestaurarPadroes={async () => guardarItens(await api.restaurarItensChecklist())}
      />

      <GerenciarCategoriasModal
        aberto={modalCategorias}
        idioma={idioma}
        categorias={bootstrap.config.applianceCategories.value}
        onFechar={() => setModalCategorias(false)}
        onAdicionar={async (rot, grp) => {
          const cats = await api.adicionarCategoria(rot, grp);
          setBootstrap((prev) =>
            prev
              ? {
                  ...prev,
                  config: {
                    ...prev.config,
                    applianceCategories: { ...prev.config.applianceCategories, value: cats },
                  },
                }
              : prev
          );
        }}
        onEditar={async (id, rot, grp) => {
          const cats = await api.editarCategoria(id, rot, grp);
          setBootstrap((prev) =>
            prev
              ? {
                  ...prev,
                  config: {
                    ...prev.config,
                    applianceCategories: { ...prev.config.applianceCategories, value: cats },
                  },
                }
              : prev
          );
        }}
        onExcluir={async (id) => {
          const cats = await api.excluirCategoria(id);
          setBootstrap((prev) =>
            prev
              ? {
                  ...prev,
                  config: {
                    ...prev.config,
                    applianceCategories: { ...prev.config.applianceCategories, value: cats },
                  },
                }
              : prev
          );
        }}
        onRestaurarPadroes={async () => {
          const cats = await api.restaurarCategoriasPadrao();
          setBootstrap((prev) =>
            prev
              ? {
                  ...prev,
                  config: {
                    ...prev.config,
                    applianceCategories: { ...prev.config.applianceCategories, value: cats },
                  },
                }
              : prev
          );
        }}
      />
      <DuplaConfirmacao pedido={pedidoExcluirLote} t={t} onFechar={() => setPedidoExcluirLote(null)} />
      <MenuContexto estado={menuObra} onFechar={() => setMenuObra(null)} />
      <CamadaProcessando />
      <ToastContainer fecharLabel={t("comum.fechar")} />
    </div>
    </RotuloCodigoContext.Provider>
  );
}
