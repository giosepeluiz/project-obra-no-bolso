import { useCallback, useEffect, useMemo, useState } from "react";
import { Archive, ClipboardList, HardDrive, Plus, Search, Settings, Trash2 } from "lucide-react";
import { Vazio, botaoPrimario } from "./componentes/ui";
import { Divisor, useLarguraLateral } from "./componentes/Divisor";
import type { ApiDesktop, EquipamentoPayload, NotaDesenhoPayload, NovaObraPayload } from "./api/tauri";
import type {
  ItemChecklist,
  BootstrapApp,
  Conferencia,
  ConfigSincronizada,
  ContextoFoto,
  FonteApp,
  IndiceLixeira,
  ModoEquipamentosPredio,
  Obra,
  TemaApp,
  TipoNota,
  Tecnico
} from "./tipos";
import { resolverIdioma, traduzir } from "./i18n";
import { ObraDetalhe } from "./componentes/ObraDetalhe";
import { NovaObraModal } from "./componentes/NovaObraModal";
import { LixeiraView } from "./componentes/LixeiraView";
import { ArquivoView } from "./componentes/ArquivoView";
import { arquivada } from "./ciclo";
import { ConfiguracoesModal } from "./componentes/ConfiguracoesModal";
import { GerenciarCategoriasModal } from "./componentes/GerenciarCategoriasModal";
import { ITENS_FABRICA, atualizarItens, nomeDoItem } from "./checklist";

type FiltroLista = "todas" | "preparada" | "em_obra" | "concluida" | "predio" | "hoje";

const ESCALAS_FONTE: Record<FonteApp, string> = {
  pequeno: "0.875",
  medio: "1",
  grande: "1.15",
  muito_grande: "1.3",
};

interface AppProps {
  api: ApiDesktop;
}

export function App({ api }: AppProps) {
  const [bootstrap, setBootstrap] = useState<BootstrapApp | null>(null);
  const [lixeira, setLixeira] = useState<IndiceLixeira>({ esquema: 1, itens: [], atualizadoEm: "" });
  const [obraSelecionadaId, setObraSelecionadaId] = useState<string | null>(null);
  const [visao, setVisao] = useState<"obras" | "arquivo" | "lixeira">("obras");
  const [busca, setBusca] = useState("");
  const lateral = useLarguraLateral();
  const [filtro, setFiltro] = useState<FiltroLista>("todas");
  const [avisoGlobal, setAvisoGlobal] = useState<string | null>(null);

  const [modalNovaObra, setModalNovaObra] = useState(false);
  const [modalConfig, setModalConfig] = useState(false);
  const [modalCategorias, setModalCategorias] = useState(false);
  const [modalItens, setModalItens] = useState(false);
  const guardarItens = (valor: ItemChecklist[]) =>
    setBootstrap((prev) => (prev ? { ...prev, config: { ...prev.config, itensChecklist: { valor } } } : prev));
  const [logotipoEmpresaUrl, setLogotipoEmpresaUrl] = useState<string | null>(null);

  const carregarTudo = useCallback(async () => {
    const boot = await api.obterBootstrap();
    setBootstrap(boot);
    const lix = await api.listarLixeira();
    setLixeira(lix);
    setObraSelecionadaId((atual) =>
      atual && boot.obras.some((o) => o.id === atual) ? atual : boot.obras[0]?.id ?? null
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

  const idioma = resolverIdioma(bootstrap?.config.idioma.valor ?? "pt-BR");
  const t = useCallback(
    (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v),
    [idioma]
  );

  // Aplicar tema, idioma e escala de fonte em tempo real
  useEffect(() => {
    if (!bootstrap) return;
    const cfg = bootstrap.config;
    const fonte = (cfg.fonte.valor as FonteApp) || "medio";
    document.documentElement.style.setProperty("--app-font-scale", ESCALAS_FONTE[fonte] ?? "1");
    document.documentElement.lang = idioma;

    const temaCfg = (cfg.tema.valor as TemaApp) || "sistema";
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

  const obrasFiltradas = useMemo(() => {
    if (!bootstrap) return [];
    const q = busca.trim().toLowerCase();
    const hojeIso = new Date().toISOString().slice(0, 10);

    return bootstrap.obras.filter((o) => !arquivada(o.cicloEm)).filter((o) => {
      if (filtro === "preparada" && o.estado !== "preparada") return false;
      if (filtro === "em_obra" && o.estado !== "em_obra") return false;
      if (filtro === "concluida" && o.estado !== "concluida") return false;
      if (filtro === "predio" && o.tipo !== "predio") return false;
      if (filtro === "hoje" && !o.dados.dataVisita.valor.includes(hojeIso)) return false;

      if (!q) return true;
      const texto = [
        o.dados.nome.valor,
        o.dados.fo.valor,
        o.dados.cliente.valor,
        o.dados.morada.valor,
      ]
        .join(" ")
        .toLowerCase();
      return texto.includes(q);
    });
  }, [bootstrap, busca, filtro]);

  const obraAtual: Obra | null = useMemo(() => {
    if (!bootstrap || !obraSelecionadaId) return null;
    return bootstrap.obras.find((o) => o.id === obraSelecionadaId && !arquivada(o.cicloEm)) ?? null;
  }, [bootstrap, obraSelecionadaId]);

  const substituirObraLocal = useCallback((atualizada: Obra) => {
    setBootstrap((prev) =>
      prev
        ? {
            ...prev,
            obras: prev.obras.map((o) => (o.id === atualizada.id ? atualizada : o)),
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

  const filtrosLista: [FiltroLista, string][] = [
    ["todas", t("lista.filtro_todas")],
    ["preparada", t("lista.filtro_preparada")],
    ["em_obra", t("lista.filtro_em_obra")],
    ["concluida", t("lista.filtro_concluida")],
    ["predio", t("lista.filtro_predio")],
    ["hoje", t("lista.agenda_hoje")],
  ];

  const listaAtual = bootstrap.config.tecnicos;
  const tecnicos = {
    lista: listaAtual?.valor ?? [],
    onMudar: async (valor: Tecnico[]) => {
      const config = await api.salvarConfig({
        ...bootstrap.config,
        tecnicos: { valor, atualizadoEm: new Date().toISOString(), atualizadoPor: "pc", versao: (listaAtual?.versao ?? 0) + 1 },
      });
      setBootstrap((prev) => (prev ? { ...prev, config } : prev));
    },
  };

  return (
    <div className="relative flex h-screen w-screen overflow-hidden bg-[var(--color-background)] text-[var(--color-foreground)]">
      {/* Barra lateral fixa Fluent */}
      <aside style={{ width: lateral.largura }} className="flex max-w-[60vw] shrink-0 flex-col bg-[var(--color-surface)]">
        <div className="border-b border-[var(--color-border)] p-4">
          <div className="flex items-center gap-2.5">
            {logotipoEmpresaUrl ? (
              <img src={logotipoEmpresaUrl} alt={t("logo.empresa")} className="logo-empresa h-9 max-w-[96px]" />
            ) : (
              <img src="/brand/simbolo-128.png" alt={t("app.nome")} className="h-9 w-9 object-contain" />
            )}
            <div className="min-w-0 flex-1">
              <p className="font-marca truncate text-base text-[var(--color-foreground)]">
                <span className="font-bold">Obra</span>{" "}
                <span className="font-normal">no</span>{" "}
                <span className="font-bold">Bolso</span>
              </p>
              <p className="mt-0.5 flex items-center gap-1 text-[11px] font-medium text-[var(--color-muted-foreground)]">
                <HardDrive className="h-3 w-3 shrink-0" />
                <span className="truncate">
                  {bootstrap.contaGoogleConectada
                    ? t("armazenamento.drive_ligado")
                    : t("armazenamento.modo_local")}
                </span>
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={() => setModalNovaObra(true)}
            className={`mt-3 w-full py-2.5 ${botaoPrimario}`}
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            {t("lista.adicionar_retificacao")}
          </button>

          <div className="relative mt-3">
            <Search className="pointer-events-none absolute top-2.5 left-2.5 h-3.5 w-3.5 text-[var(--color-muted-foreground)]" />
            <input
              type="search"
              aria-label={t("lista.buscar_placeholder")}
              placeholder={t("lista.buscar_placeholder")}
              value={busca}
              onChange={(e) => setBusca(e.target.value)}
              className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)] py-2 pr-3 pl-8 text-xs"
            />
          </div>

          <select
            aria-label={t("lista.filtrar")}
            value={filtro}
            onChange={(e) => {
              setFiltro(e.target.value as FiltroLista);
              setVisao("obras");
            }}
            className="mt-2 w-full cursor-pointer rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] px-2.5 py-2 text-xs font-semibold"
          >
            {filtrosLista.map(([id, rot]) => (
              <option key={id} value={id}>
                {rot}
              </option>
            ))}
          </select>
        </div>

        <nav aria-label={t("lista.titulo")} className="flex min-h-0 flex-1 flex-col overflow-y-auto p-2">
          {obrasFiltradas.length === 0 ? (
            <Vazio icone={ClipboardList} texto={bootstrap.obras.length === 0 ? t("lista.sem_retificacoes") : t("lista.vazio")} />
          ) : (
            <ul className="space-y-1">
              {obrasFiltradas.map((o) => {
                const ativa = visao === "obras" && o.id === obraSelecionadaId;
                return (
                  <li key={o.id}>
                    <button
                      type="button"
                      onClick={() => {
                        setVisao("obras");
                        setObraSelecionadaId(o.id);
                      }}
                      className={`w-full cursor-pointer rounded-lg border px-3 py-2.5 text-left transition-colors ${
                        ativa
                          ? "border-[var(--color-primary)] bg-[var(--status-info-bg)]"
                          : "border-transparent hover:bg-[var(--color-surface-muted)]"
                      }`}
                    >
                      <p className="truncate text-sm font-semibold">{o.dados.nome.valor}</p>
                      <p className="mt-0.5 truncate text-[11px] text-[var(--color-muted-foreground)]">
                        {o.dados.fo.valor ? `FO ${o.dados.fo.valor.replace(/^FO\s*/i, "")} · ` : ""}
                        {o.dados.cliente.valor || o.dados.morada.valor || t(`retificacao.estado_${o.estado}`)}
                      </p>
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </nav>

        <div role="navigation" aria-label={t("app.nome")} className="flex shrink-0 items-center justify-around border-t border-[var(--color-border)] p-2">
          {(
            [
              ["obras", t("nav.obras"), ClipboardList, 0],
              ["arquivo", t("nav.arquivo"), Archive, bootstrap.obras.filter((o) => arquivada(o.cicloEm)).length],
              ["lixeira", t("lixeira.titulo"), Trash2, lixeira.itens.length],
              ["config", t("config.titulo"), Settings, 0],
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
                onClick={() => (id === "config" ? setModalConfig(true) : setVisao(id))}
                className={`relative inline-flex h-9 w-12 cursor-pointer items-center justify-center rounded-lg ${
                  ativo ? "bg-[var(--status-info-bg)] text-[var(--color-primary)]" : "text-[var(--color-muted-foreground)] hover:bg-[var(--color-surface-muted)]"
                }`}
              >
                <Icone className="h-[18px] w-[18px]" aria-hidden="true" />
                {!!quantos && (
                  <span className="absolute -top-0.5 right-0.5 rounded-full bg-[var(--color-accent-warm)] px-1.5 text-[10px] leading-4 font-bold text-[var(--color-on-accent-warm)]">
                    {quantos}
                  </span>
                )}
              </button>
            );
          })}
        </div>
      </aside>
      <Divisor rotulo={t("lista.redimensionar")} {...lateral} />

      {/* Área principal */}
      <main className="flex min-w-0 flex-1 flex-col">
        {avisoGlobal && (
          <div
            role="status"
            className="flex items-center justify-between border-b border-[var(--color-border)] bg-[var(--status-info-bg)] px-5 py-2 text-xs font-medium text-[var(--status-info-fg)]"
          >
            <span>{avisoGlobal}</span>
            <button type="button" onClick={() => setAvisoGlobal(null)} className="underline">
              {t("comum.fechar")}
            </button>
          </div>
        )}

        {visao === "lixeira" ? (
          <LixeiraView
            lixeira={lixeira}
            idioma={idioma}
            onRestaurar={async (ids) => {
              const novaLix = await api.restaurarItensLixeira(ids);
              setLixeira(novaLix);
              await carregarTudo();
            }}
            onTamanho={(ids) => api.tamanhoLixeira(ids)}
            onApagar={async (ids) => {
              await api.apagarLixeira(ids, "LIMPAR");
              await carregarTudo();
            }}
            onLimparDefinitivo={async (texto) => {
              await api.limparLixeiraDefinitivo(texto);
              await carregarTudo();
            }}
          />
        ) : visao === "arquivo" ? (
          <ArquivoView
            obras={bootstrap.obras.filter((o) => arquivada(o.cicloEm))}
            idioma={idioma}
            onDesarquivar={async (id) => {
              await api.desarquivarObra(id);
              await carregarTudo();
              setObraSelecionadaId(id);
              setVisao("obras");
            }}
          />
        ) : obraAtual ? (
          <ObraDetalhe
            obra={obraAtual}
            idioma={idioma}
            categorias={bootstrap.config.categoriasEquipamento.valor}
            usoCategorias={bootstrap.usoCategorias}
            onEnviarArquivos={async (ctx: ContextoFoto, caminhos: string[], mutar: boolean) => {
              const res = await api.enviarArquivosObra(obraAtual.id, ctx, caminhos, mutar);
              substituirObraLocal(res.obra);
              if (res.avisos.length > 0) setAvisoGlobal(res.avisos.join(" · "));
            }}
            onEscolherArquivos={async (ctx: ContextoFoto, mutar: boolean) => {
              const paths = await api.selecionarArquivosDialogo(true);
              if (paths.length === 0) return;
              const res = await api.enviarArquivosObra(obraAtual.id, ctx, paths, mutar);
              substituirObraLocal(res.obra);
              if (res.avisos.length > 0) setAvisoGlobal(res.avisos.join(" · "));
            }}
            onLerFotoUrl={(oId, fId, min) => api.lerFotoDataUrl(oId, fId, min)}
            onLerMiniaturaAnexo={(oId, aId) => api.lerMiniaturaAnexo(oId, aId)}
            logoEmpresaUrl={logotipoEmpresaUrl}
            onLerDesenho={(oId, png) => api.lerDesenhoDataUrl(oId, png)}
            onExportarPdf={async (nome) => {
              const destino = await api.salvarArquivoDialogo(`${nome.replace(/[\\/:*?"<>|]/g, "-")}.pdf`, ["pdf"]);
              if (!destino) return;
              await api.exportarPdf(destino);
              setAvisoGlobal(`PDF -> ${destino}`);
            }}
            onExportarFotos={async (fotoIds, emZip) => {
              if (emZip) {
                const dest = await api.salvarArquivoDialogo(`${obraAtual.dados.nome.valor}.zip`, ["zip"]);
                if (!dest) return;
                const n = await api.exportarFotosSelecionadas(obraAtual.id, fotoIds, dest, true);
                setAvisoGlobal(`${n} -> ${dest}`);
              } else {
                const pasta = await api.selecionarPastaDialogo();
                if (!pasta) return;
                const n = await api.exportarFotosSelecionadas(obraAtual.id, fotoIds, pasta, false);
                setAvisoGlobal(`${n} -> ${pasta}`);
              }
            }}
            onExportarPastaObra={async () => {
              const pasta = await api.selecionarPastaDialogo();
              if (!pasta) return;
              const res = await api.exportarPastaObraPc(obraAtual.id, pasta);
              setAvisoGlobal(`${res.arquivosTotais} -> ${res.pastaFinal}`);
            }}
            onMoverFotoLixeira={async (fotoId) => {
              const [atualizada, novaLix] = await api.moverFotoLixeira(obraAtual.id, fotoId);
              substituirObraLocal(atualizada);
              setLixeira(novaLix);
            }}
            onMoverObraLixeira={async () => {
              await api.moverObraLixeira(obraAtual.id);
              await carregarTudo();
            }}
            onConcluirObra={async () => {
              const atualizada = await api.concluirObra(obraAtual.id, []);
              substituirObraLocal(atualizada);
            }}
            onAtualizarDados={async (patch) => {
              const res = await api.atualizarDadosObra({ obraId: obraAtual.id, ...patch });
              substituirObraLocal(res.obra);
              if (res.avisoCoordenada) setAvisoGlobal(res.avisoCoordenada);
            }}
            onInterpretarCoordenadas={(entrada) => api.interpretarCoordenadas(obraAtual.id, entrada)}
            onAdicionarNota={async (tipo: TipoNota, texto: string, comoAcesso: boolean) => {
              const atualizada = await api.adicionarNota(obraAtual.id, tipo, texto, comoAcesso);
              substituirObraLocal(atualizada);
            }}
            onGravacao={async (tipo, titulo, base64, ms) => {
              substituirObraLocal(await api.salvarNotaMidia(obraAtual.id, tipo, titulo, base64, ms));
            }}
            onLerGravacao={(notaId) => api.lerMidiaNota(obraAtual.id, notaId)}
            onEditarNota={async (notaId, texto) => {
              const atualizada = await api.editarNota(obraAtual.id, notaId, texto);
              substituirObraLocal(atualizada);
            }}
            onExcluirNota={async (notaId) => {
              const atualizada = await api.excluirNota(obraAtual.id, notaId);
              substituirObraLocal(atualizada);
            }}
            tecnicos={tecnicos}
            catalogo={{
              lerFoto: async () => {
                const [caminho] = await api.selecionarArquivosDialogo(false, [{ name: "JPG, PNG", extensions: ["jpg", "jpeg", "png"] }]);
                return caminho ? api.lerFotoEquipamento(caminho) : null;
              },
              escolherFotos: () => api.selecionarArquivosDialogo(true, [{ name: "JPG, PNG", extensions: ["jpg", "jpeg", "png"] }]),
              anexarPdf: async () => {
                const caminhos = await api.selecionarArquivosDialogo(true, [{ name: "PDF", extensions: ["pdf"] }]);
                if (caminhos.length === 0) return 0;
                const res = await api.enviarArquivosObra(obraAtual.id, "equipamento", caminhos, false);
                substituirObraLocal(res.obra);
                if (res.avisos.length > 0) setAvisoGlobal(res.avisos.join(" · "));
                return res.arquivosAdicionados;
              },
            }}
            onSalvarEquipamento={async (payload: EquipamentoPayload, fotos?: string[]) => {
              let atualizada = await api.salvarEquipamento(payload);
              if (fotos) {
                const antes = obraAtual.equipamentos.map((e) => e.id);
                const criado = atualizada.equipamentos.find((e) => !antes.includes(e.id));
                if (criado) {
                  const res = await api.enviarFotosEquipamento(atualizada.id, criado.id, fotos);
                  atualizada = res.obra;
                  if (res.avisos.length > 0) setAvisoGlobal(res.avisos.join(" · "));
                }
              }
              substituirObraLocal(atualizada);
            }}
            onExcluirEquipamento={async (eqId) => {
              const atualizada = await api.excluirEquipamento(obraAtual.id, eqId);
              substituirObraLocal(atualizada);
            }}
            onAbrirGerenciarCategorias={() => setModalCategorias(true)}
            itensChecklist={atualizarItens(bootstrap.config.itensChecklist?.valor ?? ITENS_FABRICA)}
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
              substituirObraLocal(res.obra);
              if (res.avisos.length > 0) setAvisoGlobal(res.avisos.join(" · "));
            }}
            onAtualizarConferencia={async (conf: Conferencia) => {
              const atualizada = await api.atualizarConferencia(obraAtual.id, conf);
              substituirObraLocal(atualizada);
            }}
            onAdicionarApartamento={async (nome: string) => {
              const atualizada = await api.adicionarApartamento(obraAtual.id, nome);
              substituirObraLocal(atualizada);
            }}
            onAtualizarModoPredio={async (modo: ModoEquipamentosPredio) => {
              const atualizada = await api.atualizarModoEquipamentosPredio(obraAtual.id, modo);
              substituirObraLocal(atualizada);
            }}
            onSalvarDesenho={async (payload: NotaDesenhoPayload) => {
              const atualizada = await api.salvarNotaDesenho(payload);
              substituirObraLocal(atualizada);
            }}
            onAbrirLink={(url) => void api.abrirLinkExterno(url)}
          />
        ) : (
          <div className="flex flex-1 flex-col items-center justify-center gap-3 p-8 text-center">
            {logotipoEmpresaUrl ? (
              <img src={logotipoEmpresaUrl} alt={t("logo.empresa")} className="logo-empresa max-h-64 w-full max-w-lg" />
            ) : (
              <>
                <img src="/brand/logo-escrito-transparente.png" alt={t("app.nome")} className="logo-tema-claro w-full max-w-2xl object-contain" />
                <img src="/brand/logo-escrito-transparente-claro.png" alt={t("app.nome")} className="logo-tema-escuro w-full max-w-2xl object-contain" />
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
          if (res.avisoCoordenada) setAvisoGlobal(res.avisoCoordenada);
          await carregarTudo();
          setObraSelecionadaId(res.obra.id);
          setVisao("obras");
        }}
      />

      <ConfiguracoesModal
        aberto={modalConfig}
        usoDisco={() => api.usoDisco()}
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
          const atual = bootstrap.config.logotipo;
          const salva = await api.salvarConfig({
            ...bootstrap.config,
            logotipo: { valor: null, atualizadoEm: new Date().toISOString(), atualizadoPor: "pc", versao: atual.versao + 1 },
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
          const n = await api.exportarDadosLocais(dest);
          setAvisoGlobal(`${n} -> ${dest}`);
        }}
        onImportarDados={async () => {
          const files = await api.selecionarArquivosDialogo(false, [
            { name: "JSON", extensions: ["json"] },
          ]);
          if (files.length === 0) return;
          await api.importarDadosLocais(files[0]);
          await carregarTudo();
        }}
        onApagarDadosLocais={async () => {
          await api.apagarDadosLocaisSeguro();
          await carregarTudo();
        }}
        onAbrirLink={(url) => void api.abrirLinkExterno(url)}
      />

      <GerenciarCategoriasModal
        aberto={modalItens}
        idioma={idioma}
        titulo={traduzir(idioma, "itens.gerenciar")}
        rotuloNovo={traduzir(idioma, "itens.novo")}
        rotuloRestaurar={traduzir(idioma, "itens.restaurar")}
        categorias={(atualizarItens(bootstrap.config.itensChecklist?.valor ?? ITENS_FABRICA)).map((i) => ({
          ...i,
          rotulo: nomeDoItem(i, (k) => traduzir(idioma, k)),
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
        categorias={bootstrap.config.categoriasEquipamento.valor}
        onFechar={() => setModalCategorias(false)}
        onAdicionar={async (rot, grp) => {
          const cats = await api.adicionarCategoria(rot, grp);
          setBootstrap((prev) =>
            prev
              ? {
                  ...prev,
                  config: {
                    ...prev.config,
                    categoriasEquipamento: { ...prev.config.categoriasEquipamento, valor: cats },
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
                    categoriasEquipamento: { ...prev.config.categoriasEquipamento, valor: cats },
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
                    categoriasEquipamento: { ...prev.config.categoriasEquipamento, valor: cats },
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
                    categoriasEquipamento: { ...prev.config.categoriasEquipamento, valor: cats },
                  },
                }
              : prev
          );
        }}
      />
    </div>
  );
}
