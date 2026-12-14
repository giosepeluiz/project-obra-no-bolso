import { useCallback, useEffect, useState } from "react";
import {
  AlertTriangle,
  Archive,
  Building2,
  Camera,
  Check,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Copy,
  Download,
  ExternalLink,
  FolderOutput,
  History,
  MapPin,
  Pencil,
  Plus,
  Settings,
  Trash2,
  Upload,
  Video,
  Wrench,
  X,
} from "lucide-react";
import type {
  CategoriaEquipamento,
  Conferencia,
  ContextoFoto,
  EstadoConferencia,
  IdiomaApp,
  ItemChecklist,
  Resposta,
  ModoEquipamentosPredio,
  Obra,
  RespostaCoordenada,
  TipoNota,
} from "../tipos";
import type { EquipamentoPayload, NotaDesenhoPayload, NovaObraPayload } from "../api/tauri";
import { formatarDataHora, traduzir } from "../i18n";
import { DesenhoCanvas } from "./DesenhoCanvas";
import { GravadorNota, TocadorNota } from "./NotaMidia";
import { CampoEquipamento, type ApiCatalogo } from "./CampoEquipamento";
import { ItensObraPainel } from "./ItensObraPainel";

type AbaDetalhe = "fotos" | "acesso" | "desenho" | "itens" | "conferencia" | "dados" | "predio";

interface Props {
  obra: Obra;
  idioma: IdiomaApp;
  categorias: CategoriaEquipamento[];
  usoCategorias: Record<string, number>;
  onEnviarArquivos: (contexto: ContextoFoto, caminhos: string[], mutarAudio: boolean) => Promise<void>;
  onEscolherArquivos: (contexto: ContextoFoto, mutarAudio: boolean) => Promise<void>;
  onLerFotoUrl: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  onExportarFotos: (fotoIds: string[], emZip: boolean) => Promise<void>;
  onExportarPastaObra: () => Promise<void>;
  onMoverFotoLixeira: (fotoId: string) => Promise<void>;
  onMoverObraLixeira: () => Promise<void>;
  onConcluirObra: () => Promise<void>;
  onAtualizarDados: (patch: Partial<NovaObraPayload>) => Promise<void>;
  onInterpretarCoordenadas: (entrada: string) => Promise<RespostaCoordenada>;
  onAdicionarNota: (tipo: TipoNota, texto: string, comoAcesso: boolean) => Promise<void>;
  onEditarNota: (notaId: string, texto: string) => Promise<void>;
  onExcluirNota: (notaId: string) => Promise<void>;
  onSalvarEquipamento: (payload: EquipamentoPayload, foto?: string) => Promise<void>;
  catalogo: ApiCatalogo;
  onExcluirEquipamento: (eqId: string) => Promise<void>;
  onAbrirGerenciarCategorias: () => void;
  onAtualizarConferencia: (conf: Conferencia) => Promise<void>;
  itensChecklist: ItemChecklist[];
  onResponderItem: (itemId: string, resposta: Resposta) => Promise<void>;
  onGerenciarItens: () => void;
  onFotosEquipamento: (equipamentoId: string) => Promise<void>;
  onAdicionarApartamento: (nome: string) => Promise<void>;
  onAtualizarModoPredio: (modo: ModoEquipamentosPredio) => Promise<void>;
  onSalvarDesenho: (payload: NotaDesenhoPayload) => Promise<void>;
  onGravacao: (tipo: "audio" | "video", titulo: string, base64: string, duracaoMs: number) => Promise<void>;
  onLerGravacao: (notaId: string) => Promise<string>;
  onAbrirLink: (url: string) => void;
}

export function ObraDetalhe({
  obra,
  idioma,
  categorias,
  usoCategorias,
  onEnviarArquivos,
  onEscolherArquivos,
  onLerFotoUrl,
  onExportarFotos,
  onExportarPastaObra,
  onMoverFotoLixeira,
  onMoverObraLixeira,
  onConcluirObra,
  onAtualizarDados,
  onInterpretarCoordenadas,
  onAdicionarNota,
  onEditarNota,
  onExcluirNota,
  onSalvarEquipamento,
  catalogo,
  onExcluirEquipamento,
  onAbrirGerenciarCategorias,
  onAtualizarConferencia,
  itensChecklist,
  onResponderItem,
  onGerenciarItens,
  onFotosEquipamento,
  onAdicionarApartamento,
  onAtualizarModoPredio,
  onSalvarDesenho,
  onGravacao,
  onLerGravacao,
  onAbrirLink,
}: Props) {
  const [aba, setAba] = useState<AbaDetalhe>("fotos");
  const [selecionadas, setSelecionadas] = useState<string[]>([]);
  const [thumbs, setThumbs] = useState<Record<string, string>>({});
  const [viewerFotoId, setViewerFotoId] = useState<string | null>(null);
  const [viewerUrl, setViewerUrl] = useState<string | null>(null);

  const [mutarAudioVideo, setMutarAudioVideo] = useState(true);
  const [notaTexto, setNotaTexto] = useState("");
  const [notaTipo, setNotaTipo] = useState<TipoNota>("nota");
  const [notaAcessoTexto, setNotaAcessoTexto] = useState("");
  const [editandoNotaId, setEditandoNotaId] = useState<string | null>(null);
  const [editNotaTexto, setEditNotaTexto] = useState("");
  const [copiadoKey, setCopiadoKey] = useState<string | null>(null);

  const [coordInput, setCoordInput] = useState("");
  const [coordAviso, setCoordAviso] = useState<string | null>(null);

  const [eqAberto, setEqAberto] = useState(false);
  const [eqCat, setEqCat] = useState("lava-loica");
  const [eqMarca, setEqMarca] = useState("");
  const [eqModelo, setEqModelo] = useState("");
  const [eqNome, setEqNome] = useState("");
  const [eqFoto, setEqFoto] = useState("");
  const [eqMedida, setEqMedida] = useState("");
  const [eqFornecido, setEqFornecido] = useState(false);
  const [eqObs, setEqObs] = useState("");

  const [novoAptNome, setNovoAptNome] = useState("");
  const [campoEdicaoChave, setCampoEdicaoChave] = useState<string | null>(null);
  const [campoEdicaoValor, setCampoEdicaoValor] = useState("");
  const [confirmarEdicaoCampo, setConfirmarEdicaoCampo] = useState(false);

  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);

  const fotosObra = obra.fotos.filter((f) => !f.excluidoEm && f.contexto !== "acesso_obra");
  const fotosAcesso = obra.fotos.filter((f) => !f.excluidoEm && f.contexto === "acesso_obra");
  const videosAcesso = obra.videosAcesso.filter((v) => !v.excluidoEm);
  const notasAtivas = obra.notas.filter((n) => !n.excluidoEm);
  const notasAcessoPonteiro = notasAtivas.filter((n) => obra.acessoNotaIds.includes(n.id));
  const equipamentosAtivos = obra.equipamentos.filter((e) => !e.excluidoEm);
  const categoriasAtivas = categorias.filter((c) => !c.excluidoEm);

  const maisUsadas = [...categoriasAtivas]
    .sort((a, b) => (usoCategorias[b.id] ?? 0) - (usoCategorias[a.id] ?? 0))
    .slice(0, 4);

  useEffect(() => {
    setSelecionadas([]);
    setViewerFotoId(null);
    setThumbs({});
  }, [obra.id]);

  useEffect(() => {
    let cancelado = false;
    const ativas = obra.fotos.filter((f) => !f.excluidoEm);
    for (const f of ativas) {
      if (thumbs[f.id]) continue;
      void onLerFotoUrl(obra.id, f.id, true).then((url) => {
        if (!cancelado && url) {
          setThumbs((prev) => ({ ...prev, [f.id]: url }));
        }
      });
    }
    return () => {
      cancelado = true;
    };
  }, [obra.id, obra.fotos, onLerFotoUrl, thumbs]);

  useEffect(() => {
    if (!viewerFotoId) {
      setViewerUrl(null);
      return;
    }
    let ativo = true;
    void onLerFotoUrl(obra.id, viewerFotoId, false).then((url) => {
      if (ativo) setViewerUrl(url);
    });
    return () => {
      ativo = false;
    };
  }, [obra.id, viewerFotoId, onLerFotoUrl]);

  const copiarTexto = useCallback(async (chave: string, texto: string) => {
    try {
      await navigator.clipboard.writeText(texto);
    } catch {
      // Sem erro fatal em headless/JSDOM
    }
    setCopiadoKey(chave);
    window.setTimeout(() => setCopiadoKey(null), 2000);
  }, []);

  // Atalhos de teclado da grade e visualizador (Ctrl+A, Esc, setas, Delete)
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      const alvo = e.target as HTMLElement | null;
      if (alvo && ["INPUT", "TEXTAREA", "SELECT"].includes(alvo.tagName)) return;

      if (viewerFotoId) {
        const idx = fotosObra.findIndex((f) => f.id === viewerFotoId);
        if (e.key === "Escape") setViewerFotoId(null);
        if (e.key === "ArrowRight" && idx >= 0 && idx < fotosObra.length - 1) {
          setViewerFotoId(fotosObra[idx + 1].id);
        }
        if (e.key === "ArrowLeft" && idx > 0) {
          setViewerFotoId(fotosObra[idx - 1].id);
        }
        return;
      }

      if (aba === "fotos" && (e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "a") {
        e.preventDefault();
        setSelecionadas(fotosObra.map((f) => f.id));
      } else if (e.key === "Escape") {
        setSelecionadas([]);
      } else if (e.key === "Delete" && selecionadas.length > 0) {
        void Promise.all(selecionadas.map((id) => onMoverFotoLixeira(id)));
        setSelecionadas([]);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [aba, fotosObra, onMoverFotoLixeira, selecionadas, viewerFotoId]);

  const statusInfo = (() => {
    switch (obra.estado) {
      case "preparada":
        return {
          rotulo: t("retificacao.estado_preparada"),
          bg: "var(--color-accent-warm)",
          fg: "var(--color-on-accent-warm)",
        };
      case "concluida":
        return {
          rotulo: t("retificacao.estado_concluida"),
          bg: "var(--status-ok-bg)",
          fg: "var(--status-ok-fg)",
        };
      default:
        return {
          rotulo: t("retificacao.estado_em_obra"),
          bg: "var(--status-info-bg)",
          fg: "var(--status-info-fg)",
        };
    }
  })();

  const linkCanonicoAtual =
    obra.localizacao.capturada?.link ?? obra.localizacao.prevista?.link ?? null;

  async function salvarCoordenadaManual() {
    if (!coordInput.trim()) return;
    const r = await onInterpretarCoordenadas(coordInput);
    setCoordAviso(r.aviso ?? null);
    if (r.encontrada || r.linkCurtoPendente) {
      await onAtualizarDados({ coordenadaOuLink: coordInput });
      setCoordInput("");
    }
  }

  function formatarNotasParaCopia(): string {
    return notasAtivas
      .filter((n) => n.texto)
      .map((n) => {
        const tag = n.origem === "acesso_obra" ? `[${t("notas.ponteiro_acesso")}] ` : "";
        return `${tag}${n.texto}`;
      })
      .join("\n");
  }

  function formatarEquipamentosParaCopia(): string {
    return equipamentosAtivos
      .map((eq) => `${eq.rotulo} | ${eq.marca} ${eq.modelo} | ${eq.medidaCorte} cm | ${eq.observacao}`)
      .join("\n");
  }

  const dadosCampos = [
    ["nome", t("campo.nome"), obra.dados.nome],
    ["fo", t("campo.fo"), obra.dados.fo],
    ["orc", t("campo.orc"), obra.dados.orc],
    ["cliente", t("campo.cliente"), obra.dados.cliente],
    ["telefone", t("campo.telefone"), obra.dados.telefone],
    ["contato", t("campo.contato"), obra.dados.contato],
    ["material", t("campo.material"), obra.dados.material],
    ["espessura", t("campo.espessura"), obra.dados.espessura],
    ["instalacao", t("campo.instalacao"), obra.dados.instalacao],
    ["dataVisita", t("campo.data_visita"), obra.dados.dataVisita],
    ["tecnico", t("campo.tecnico"), obra.dados.tecnico],
    ["morada", t("campo.morada"), obra.dados.morada],
    ["pormenores", t("campo.pormenores"), obra.dados.pormenores],
  ] as const;

  const itensConferencia: [keyof Omit<Conferencia, "atualizadoEm">, string][] = [
    ["regua", t("conferencia.regua")],
    ["centros", t("conferencia.centros")],
    ["rtForra", t("conferencia.rt_forra")],
    ["equipamentos", t("conferencia.equipamentos")],
    ["acesso", t("conferencia.acesso")],
    ["solicitar", t("conferencia.solicitar")],
  ];

  return (
    <div className="flex h-full min-h-0 flex-col">
      {/* Cabeçalho da obra */}
      <header className="flex flex-wrap items-center justify-between gap-3 border-b border-[var(--color-border)] bg-[var(--color-surface)] px-6 py-4">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="truncate text-xl font-bold text-[var(--color-foreground)]">
              {obra.dados.nome.valor}
            </h1>
            <span
              className="rounded-md px-2.5 py-0.5 text-xs font-bold"
              style={{ backgroundColor: statusInfo.bg, color: statusInfo.fg }}
            >
              {statusInfo.rotulo}
            </span>
            {obra.tipo === "predio" && (
              <span className="inline-flex items-center gap-1 rounded-md bg-[var(--color-surface-muted)] px-2 py-0.5 text-xs font-semibold">
                <Building2 className="h-3.5 w-3.5" />
                {t("aba.predio")}
              </span>
            )}
          </div>
          <p className="mt-1 text-xs text-[var(--color-muted-foreground)]">
            {obra.dados.fo.valor ? `FO ${obra.dados.fo.valor.replace(/^FO\s*/i, "")} · ` : ""}
            {t("comum.criado_em")}: {formatarDataHora(obra.criadoEm, idioma)} ·{" "}
            {t("comum.atualizado_em")}: {formatarDataHora(obra.atualizadoEm, idioma)}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => void onEscolherArquivos("obra", false)}
            className="inline-flex items-center gap-1.5 rounded-md bg-[var(--color-primary)] px-3.5 py-2 text-xs font-semibold text-[var(--color-on-primary)]"
          >
            <Upload className="h-3.5 w-3.5" />
            <span>{t("retificacao.enviar_arquivos_pc")}</span>
          </button>
          <button
            type="button"
            onClick={() => void onExportarPastaObra()}
            className="inline-flex items-center gap-1.5 rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-xs font-semibold hover:border-[var(--color-primary)]"
          >
            <FolderOutput className="h-3.5 w-3.5" />
            <span>{t("retificacao.exportar_pasta_pc")}</span>
          </button>
          {obra.estado !== "concluida" && (
            <button
              type="button"
              onClick={() => void onConcluirObra()}
              className="inline-flex items-center gap-1.5 rounded-md border border-[var(--status-ok-fg)] px-3 py-2 text-xs font-semibold text-[var(--status-ok-fg)]"
            >
              <CheckCircle2 className="h-3.5 w-3.5" />
              <span>{t("retificacao.concluir")}</span>
            </button>
          )}
          <button
            type="button"
            onClick={() => void onMoverObraLixeira()}
            aria-label={t("retificacao.mover_lixeira")}
            className="inline-flex items-center gap-1 rounded-md border border-[var(--color-border)] p-2 text-[var(--status-err-fg)] hover:border-[var(--status-err-fg)]"
          >
            <Trash2 className="h-4 w-4" />
          </button>
        </div>
      </header>

      {/* Corpo principal: conteúdo à esquerda + painel Notas/Equipamentos/Localização à direita */}
      <div className="grid min-h-0 flex-1 grid-cols-1 overflow-y-auto lg:grid-cols-12">
        <div className="flex min-h-0 flex-col border-b border-[var(--color-border)] p-5 lg:col-span-8 lg:border-r lg:border-b-0">
          {/* Abas */}
          <div role="tablist" className="mb-4 flex flex-wrap gap-1.5 border-b border-[var(--color-border)] pb-3">
            {(
              [
                ["fotos", `${t("aba.fotos")} (${fotosObra.length})`],
                ["acesso", t("aba.acesso_obra")],
                ["desenho", t("aba.desenho")],
                ["itens", t("aba.itens")],
                ["conferencia", t("aba.conferencia")],
                ...(obra.tipo === "predio" ? ([["predio", t("aba.predio")]] as [AbaDetalhe, string][]) : []),
                ["dados", t("aba.dados_historico")],
              ] as [AbaDetalhe, string][]
            ).map(([id, rotulo]) => (
              <button
                key={id}
                role="tab"
                aria-selected={aba === id}
                type="button"
                onClick={() => setAba(id)}
                className={`rounded-md px-3.5 py-2 text-xs font-semibold transition-colors ${
                  aba === id
                    ? "bg-[var(--color-primary)] text-[var(--color-on-primary)]"
                    : "bg-[var(--color-surface)] text-[var(--color-foreground)] border border-[var(--color-border)]"
                }`}
              >
                {rotulo}
              </button>
            ))}
          </div>

          {aba === "fotos" && (
            <div
              className="space-y-4"
              onDragOver={(e) => e.preventDefault()}
              onDrop={(e) => {
                e.preventDefault();
                const files = Array.from(e.dataTransfer.files)
                  .map((f) => (f as File & { path?: string }).path)
                  .filter((p): p is string => Boolean(p));
                if (files.length > 0) {
                  void onEnviarArquivos("obra", files, false);
                }
              }}
            >
              <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-dashed border-[var(--color-border)] bg-[var(--color-surface)] px-4 py-3 text-xs text-[var(--color-muted-foreground)]">
                <span>{t("fotos.enviar_ou_arrastar")}</span>
                <div className="flex flex-wrap items-center gap-2">
                  {fotosObra.length > 0 && (
                    <>
                      <button
                        type="button"
                        onClick={() =>
                          setSelecionadas(
                            selecionadas.length === fotosObra.length ? [] : fotosObra.map((f) => f.id)
                          )
                        }
                        className="rounded border border-[var(--color-border)] px-2.5 py-1 font-semibold text-[var(--color-foreground)]"
                      >
                        {selecionadas.length === fotosObra.length
                          ? t("fotos.limpar_selecao")
                          : t("fotos.selecionar_todas")}
                      </button>
                      <button
                        type="button"
                        onClick={() => void onExportarFotos(selecionadas, true)}
                        className="inline-flex items-center gap-1 rounded border border-[var(--color-border)] px-2.5 py-1 font-semibold text-[var(--color-foreground)]"
                      >
                        <Archive className="h-3.5 w-3.5" />
                        <span>{t("fotos.baixar_zip")}</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => void onExportarFotos(selecionadas, false)}
                        className="inline-flex items-center gap-1 rounded border border-[var(--color-border)] px-2.5 py-1 font-semibold text-[var(--color-foreground)]"
                      >
                        <Download className="h-3.5 w-3.5" />
                        <span>{t("fotos.baixar_originais")}</span>
                      </button>
                    </>
                  )}
                  {selecionadas.length > 0 && (
                    <button
                      type="button"
                      onClick={async () => {
                        for (const id of selecionadas) {
                          await onMoverFotoLixeira(id);
                        }
                        setSelecionadas([]);
                      }}
                      className="rounded bg-[var(--status-err-fg)] px-2.5 py-1 font-semibold text-white"
                    >
                      {t("fotos.mover_lixeira")} ({selecionadas.length})
                    </button>
                  )}
                </div>
              </div>

              {fotosObra.length === 0 ? (
                <div className="rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-10 text-center text-sm text-[var(--color-muted-foreground)]">
                  {t("fotos.vazio")}
                </div>
              ) : (
                <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4">
                  {fotosObra.map((f) => {
                    const sel = selecionadas.includes(f.id);
                    return (
                      <div
                        key={f.id}
                        className={`group relative overflow-hidden rounded-lg border bg-[var(--color-surface)] ${
                          sel ? "border-2 border-[var(--color-primary)]" : "border-[var(--color-border)]"
                        }`}
                      >
                        <button
                          type="button"
                          onClick={() => setViewerFotoId(f.id)}
                          className="block aspect-square w-full bg-[var(--color-surface-muted)]"
                        >
                          {thumbs[f.id] ? (
                            <img
                              src={thumbs[f.id]}
                              alt={f.arquivo}
                              className="h-full w-full object-cover"
                            />
                          ) : (
                            <div className="flex h-full w-full items-center justify-center">
                              <Camera className="h-6 w-6 text-[var(--color-muted-foreground)]" />
                            </div>
                          )}
                        </button>
                        <div className="flex items-center justify-between gap-1 px-2.5 py-2 text-[11px]">
                          <label className="flex min-w-0 flex-1 items-center gap-1.5">
                            <input
                              type="checkbox"
                              checked={sel}
                              onChange={() =>
                                setSelecionadas((prev) =>
                                  prev.includes(f.id)
                                    ? prev.filter((x) => x !== f.id)
                                    : [...prev, f.id]
                                )
                              }
                            />
                            <span className="truncate font-medium">{f.arquivo}</span>
                          </label>
                          <span className="uppercase text-[var(--color-muted-foreground)]">{f.formato}</span>
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}

              {obra.anexos.filter((a) => !a.excluidoEm).length > 0 && (
                <div className="rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] p-3">
                  <p className="mb-2 text-xs font-bold uppercase text-[var(--color-muted-foreground)]">
                    Anexos
                  </p>
                  <ul className="space-y-1 text-xs">
                    {obra.anexos
                      .filter((a) => !a.excluidoEm)
                      .map((ax) => (
                        <li key={ax.id} className="flex items-center justify-between">
                          <span>{ax.nomeOriginal}</span>
                          <span className="text-[var(--color-muted-foreground)]">
                            {formatarDataHora(ax.criadoEm, idioma)}
                          </span>
                        </li>
                      ))}
                  </ul>
                </div>
              )}
            </div>
          )}

          {aba === "acesso" && (
            <div className="space-y-5">
              {/* Fotos + Vídeo do acesso com opção de mutar áudio */}
              <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4">
                <label className="inline-flex items-center gap-2 text-sm font-medium">
                  <input
                    type="checkbox"
                    checked={mutarAudioVideo}
                    onChange={(e) => setMutarAudioVideo(e.target.checked)}
                  />
                  <span>{t("acesso.mutar_audio")}</span>
                </label>
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={() => void onEscolherArquivos("acesso_obra", false)}
                    className="inline-flex items-center gap-1.5 rounded-md border border-[var(--color-border)] px-3 py-2 text-xs font-semibold"
                  >
                    <Camera className="h-3.5 w-3.5" />
                    <span>{t("acesso.fotos")}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => void onEscolherArquivos("acesso_obra", mutarAudioVideo)}
                    className="inline-flex items-center gap-1.5 rounded-md bg-[var(--color-primary)] px-3 py-2 text-xs font-semibold text-[var(--color-on-primary)]"
                  >
                    <Video className="h-3.5 w-3.5" />
                    <span>{t("acesso.enviar_video_pc")}</span>
                  </button>
                </div>
              </div>

              {/* Nota de acesso registrada como ponteiro único nas Notas */}
              <div className="space-y-2 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4">
                <label htmlFor="nota-acesso-input" className="block text-sm font-semibold">
                  {t("acesso.nota_ponteiro")}
                </label>
                <div className="flex gap-2">
                  <input
                    id="nota-acesso-input"
                    value={notaAcessoTexto}
                    onChange={(e) => setNotaAcessoTexto(e.target.value)}
                    placeholder={t("notas.placeholder")}
                    className="flex-1 rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
                  />
                  <button
                    type="button"
                    disabled={!notaAcessoTexto.trim()}
                    onClick={async () => {
                      await onAdicionarNota("nota", notaAcessoTexto, true);
                      setNotaAcessoTexto("");
                    }}
                    className="rounded-md bg-[var(--color-primary)] px-4 py-2 text-xs font-semibold text-[var(--color-on-primary)] disabled:opacity-50"
                  >
                    {t("comum.adicionar")}
                  </button>
                </div>
                {notasAcessoPonteiro.length > 0 && (
                  <ul className="space-y-1.5 pt-2">
                    {notasAcessoPonteiro.map((n) => (
                      <li
                        key={n.id}
                        className="rounded-md border border-[var(--color-border)] bg-[var(--color-surface-muted)] px-3 py-2 text-xs"
                      >
                        <p className="font-medium">{n.texto}</p>
                        <p className="mt-0.5 text-[11px] text-[var(--color-muted-foreground)]">
                          {formatarDataHora(n.criadaEm, idioma)}
                        </p>
                      </li>
                    ))}
                  </ul>
                )}
              </div>

              <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
                <div className="rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4">
                  <h3 className="mb-2 text-sm font-bold">{t("acesso.fotos")}</h3>
                  {fotosAcesso.length === 0 ? (
                    <p className="text-xs text-[var(--color-muted-foreground)]">{t("acesso.vazio_fotos")}</p>
                  ) : (
                    <div className="grid grid-cols-2 gap-2">
                      {fotosAcesso.map((f) => (
                        <img
                          key={f.id}
                          src={thumbs[f.id]}
                          alt={f.arquivo}
                          className="h-28 w-full rounded object-cover"
                        />
                      ))}
                    </div>
                  )}
                </div>
                <div className="rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4">
                  <h3 className="mb-2 text-sm font-bold">{t("acesso.videos")}</h3>
                  {videosAcesso.length === 0 ? (
                    <p className="text-xs text-[var(--color-muted-foreground)]">{t("acesso.vazio_videos")}</p>
                  ) : (
                    <ul className="space-y-2 text-xs">
                      {videosAcesso.map((v) => (
                        <li key={v.id} className="rounded border border-[var(--color-border)] p-2">
                          <p className="font-semibold">{v.arquivo}</p>
                          <p className="text-[var(--color-muted-foreground)]">
                            {Math.round(v.bytes / 1024)} KB · {v.audioMutado ? t("acesso.mutar_audio") : "Audio"} ·{" "}
                            {formatarDataHora(v.criadoEm, idioma)}
                          </p>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              </div>
            </div>
          )}

          {aba === "desenho" && (
            <DesenhoCanvas
              obraId={obra.id}
              idioma={idioma}
              fotos={fotosObra}
              carregarFotoUrl={onLerFotoUrl}
              onSalvarDesenho={onSalvarDesenho}
            />
          )}

          {aba === "conferencia" && (
            <div className="space-y-3 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4">
              <h2 className="text-base font-bold">{t("conferencia.titulo")}</h2>
              <div className="divide-y divide-[var(--color-border)]">
                {itensConferencia.map(([chave, rotulo]) => {
                  const atual = obra.conferencia[chave] ?? null;
                  const opcoes: [EstadoConferencia, string][] = [
                    ["sim", t("conferencia.sim")],
                    ["falta", t("conferencia.falta")],
                    ["na", t("conferencia.na")],
                  ];
                  return (
                    <div key={chave} className="flex flex-wrap items-center justify-between gap-2 py-2.5">
                      <span className="text-sm font-medium">{rotulo}</span>
                      <div className="flex gap-1.5">
                        {opcoes.map(([val, lbl]) => (
                          <button
                            key={val}
                            type="button"
                            onClick={() =>
                              void onAtualizarConferencia({
                                ...obra.conferencia,
                                [chave]: val,
                              })
                            }
                            className={`rounded border px-3 py-1.5 text-xs font-semibold ${
                              atual === val
                                ? "border-[var(--color-primary)] bg-[var(--color-primary)] text-[var(--color-on-primary)]"
                                : "border-[var(--color-border)]"
                            }`}
                          >
                            {lbl}
                          </button>
                        ))}
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          {aba === "itens" && (
            <ItensObraPainel
              key={obra.id}
              obra={obra}
              idioma={idioma}
              itens={itensChecklist}
              onResponder={onResponderItem}
              onGerenciar={onGerenciarItens}
              onSalvarModelo={(eq, modelo) =>
                onSalvarEquipamento({
                  obraId: obra.id,
                  equipamentoId: eq.id,
                  categoria: eq.categoria,
                  rotulo: eq.rotulo,
                  marca: eq.marca,
                  modelo,
                  referencia: eq.referencia,
                  instalacao: eq.instalacao,
                  origemFornecido: eq.origem === "fornecido",
                  medidaCorte: eq.medidaCorte,
                  observacao: eq.observacao,
                })
              }
              onFotos={onFotosEquipamento}
              onLerFotoUrl={onLerFotoUrl}
            />
          )}

          {aba === "predio" && obra.predio && (
            <div className="space-y-4 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="text-sm font-bold">{t("predio.modo_equipamentos")}</span>
                <div className="flex gap-2">
                  {(["predio", "apartamento"] as ModoEquipamentosPredio[]).map((m) => (
                    <button
                      key={m}
                      type="button"
                      onClick={() => void onAtualizarModoPredio(m)}
                      className={`rounded border px-3 py-1.5 text-xs font-semibold ${
                        obra.predio?.equipamentosNo === m
                          ? "border-[var(--color-primary)] bg-[var(--status-info-bg)] text-[var(--color-primary)]"
                          : "border-[var(--color-border)]"
                      }`}
                    >
                      {m === "predio" ? t("predio.no_predio") : t("predio.por_apartamento")}
                    </button>
                  ))}
                </div>
              </div>

              <div className="flex gap-2">
                <input
                  aria-label={t("predio.adicionar_apartamento")}
                  placeholder={t("predio.apartamento_placeholder")}
                  value={novoAptNome}
                  onChange={(e) => setNovoAptNome(e.target.value)}
                  className="flex-1 rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
                />
                <button
                  type="button"
                  disabled={!novoAptNome.trim()}
                  onClick={async () => {
                    await onAdicionarApartamento(novoAptNome);
                    setNovoAptNome("");
                  }}
                  className="rounded bg-[var(--color-primary)] px-3.5 py-2 text-xs font-semibold text-[var(--color-on-primary)] disabled:opacity-50"
                >
                  {t("predio.adicionar_apartamento")}
                </button>
              </div>

              <ul className="divide-y divide-[var(--color-border)] rounded border border-[var(--color-border)]">
                {obra.predio.apartamentos
                  .filter((a) => !a.excluidoEm)
                  .map((apt) => (
                    <li key={apt.id} className="flex items-center justify-between px-3 py-2.5 text-sm">
                      <span className="font-semibold">{apt.nome}</span>
                      <span className="text-xs text-[var(--color-muted-foreground)]">
                        {formatarDataHora(apt.criadoEm, idioma)}
                      </span>
                    </li>
                  ))}
              </ul>
            </div>
          )}

          {aba === "dados" && (
            <div className="space-y-3">
              {dadosCampos.map(([chave, rotulo, campo]) => (
                <div
                  key={chave}
                  className="rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] p-3"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-semibold text-[var(--color-muted-foreground)]">{rotulo}</p>
                      {campoEdicaoChave === chave ? (
                        <div className="mt-1.5 space-y-2">
                          <input
                            aria-label={rotulo}
                            value={campoEdicaoValor}
                            onChange={(e) => setCampoEdicaoValor(e.target.value)}
                            className="w-full rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2.5 py-1.5 text-sm"
                          />
                          {campo.valor && !confirmarEdicaoCampo ? (
                            <div className="flex items-center gap-2 text-xs">
                              <button
                                type="button"
                                onClick={() => setConfirmarEdicaoCampo(true)}
                                className="rounded bg-[var(--color-primary)] px-3 py-1 font-semibold text-[var(--color-on-primary)]"
                              >
                                {t("comum.salvar")}
                              </button>
                              <button
                                type="button"
                                onClick={() => setCampoEdicaoChave(null)}
                                className="rounded border border-[var(--color-border)] px-3 py-1"
                              >
                                {t("comum.cancelar")}
                              </button>
                            </div>
                          ) : (
                            <div className="flex items-center gap-2 text-xs">
                              {campo.valor && (
                                <span className="font-semibold text-[var(--status-warn-fg)]">
                                  {t("comum.dupla_confirmacao")}
                                </span>
                              )}
                              <button
                                type="button"
                                onClick={async () => {
                                  await onAtualizarDados({ [chave]: campoEdicaoValor });
                                  setCampoEdicaoChave(null);
                                  setConfirmarEdicaoCampo(false);
                                }}
                                className="rounded bg-[var(--color-primary)] px-3 py-1 font-semibold text-[var(--color-on-primary)]"
                              >
                                {t("comum.confirmar")}
                              </button>
                              <button
                                type="button"
                                onClick={() => {
                                  setCampoEdicaoChave(null);
                                  setConfirmarEdicaoCampo(false);
                                }}
                                className="rounded border border-[var(--color-border)] px-3 py-1"
                              >
                                {t("comum.cancelar")}
                              </button>
                            </div>
                          )}
                        </div>
                      ) : (
                        <p className="mt-0.5 text-sm text-[var(--color-foreground)]">
                          {campo.valor || "—"}
                        </p>
                      )}
                    </div>
                    <button
                      type="button"
                      aria-label={`${t("comum.editar")} ${rotulo}`}
                      onClick={() => {
                        setCampoEdicaoChave(chave);
                        setCampoEdicaoValor(campo.valor);
                        setConfirmarEdicaoCampo(false);
                      }}
                      className="rounded border border-[var(--color-border)] p-1.5 text-[var(--color-muted-foreground)] hover:border-[var(--color-primary)]"
                    >
                      <Pencil className="h-3.5 w-3.5" />
                    </button>
                  </div>
                  {campo.historico.length > 0 && (
                    <div className="mt-2 border-t border-[var(--color-border)] pt-2 text-[11px] text-[var(--color-muted-foreground)]">
                      <p className="mb-1 inline-flex items-center gap-1 font-semibold">
                        <History className="h-3 w-3" />
                        <span>{t("retificacao.historico")}</span>
                      </p>
                      {campo.historico.map((h) => (
                        <p key={`${h.versao}-${h.atualizadoEm}`}>
                          v{h.versao}: {h.valor || "—"} ({formatarDataHora(h.atualizadoEm, idioma)})
                        </p>
                      ))}
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Coluna direita: Localização, Notas (com ponteiro do Acesso), Equipamentos */}
        <aside className="space-y-5 p-5 lg:col-span-4">
          {/* Localização */}
          <section className="space-y-2.5 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4">
            <div className="flex items-center justify-between">
              <h2 className="flex items-center gap-1.5 text-sm font-bold">
                <MapPin className="h-4 w-4 text-[var(--color-primary)]" />
                <span>{t("localizacao.titulo")}</span>
              </h2>
              {linkCanonicoAtual && (
                <div className="flex gap-1">
                  <button
                    type="button"
                    onClick={() => void copiarTexto("loc", linkCanonicoAtual)}
                    aria-label={t("comum.copiar")}
                    className="rounded border border-[var(--color-border)] p-1.5"
                  >
                    {copiadoKey === "loc" ? (
                      <Check className="h-3.5 w-3.5 text-[var(--status-ok-fg)]" />
                    ) : (
                      <Copy className="h-3.5 w-3.5" />
                    )}
                  </button>
                  <button
                    type="button"
                    onClick={() => onAbrirLink(linkCanonicoAtual)}
                    aria-label={t("localizacao.abrir_mapa")}
                    className="rounded border border-[var(--color-border)] p-1.5"
                  >
                    <ExternalLink className="h-3.5 w-3.5" />
                  </button>
                </div>
              )}
            </div>
            {linkCanonicoAtual ? (
              <p className="break-all rounded bg-[var(--color-surface-muted)] px-2.5 py-1.5 font-mono text-[11px]">
                {linkCanonicoAtual}
              </p>
            ) : (
              <p className="text-xs text-[var(--color-muted-foreground)]">{t("localizacao.nenhuma")}</p>
            )}
            {obra.localizacao.linkPendenteResolucao && (
              <p className="text-xs text-[var(--status-warn-fg)]">
                {t("localizacao.link_curto_pendente")}
              </p>
            )}
            <div className="flex gap-1.5">
              <input
                aria-label={t("localizacao.colar_link")}
                placeholder={t("localizacao.colar_link")}
                value={coordInput}
                onChange={(e) => setCoordInput(e.target.value)}
                className="min-w-0 flex-1 rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2.5 py-1.5 text-xs"
              />
              <button
                type="button"
                onClick={() => void salvarCoordenadaManual()}
                className="rounded bg-[var(--color-primary)] px-2.5 py-1.5 text-xs font-semibold text-[var(--color-on-primary)]"
              >
                {t("comum.salvar")}
              </button>
            </div>
            {coordAviso && (
              <p className="flex items-start gap-1.5 rounded bg-[var(--status-warn-bg)] p-2 text-xs font-semibold text-[var(--status-warn-fg)]">
                <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                <span>{coordAviso}</span>
              </p>
            )}
          </section>

          {/* Notas (com destaque ponteiro para Acesso à obra) */}
          <section className="space-y-3 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4">
            <div className="flex items-center justify-between gap-2">
              <h2 className="text-sm font-bold">{t("notas.titulo")}</h2>
              {notasAtivas.length > 0 && (
                <button
                  type="button"
                  onClick={() => void copiarTexto("notas", formatarNotasParaCopia())}
                  className="inline-flex items-center gap-1 rounded border border-[var(--color-border)] px-2.5 py-1 text-xs font-semibold"
                >
                  {copiadoKey === "notas" ? (
                    <Check className="h-3.5 w-3.5 text-[var(--status-ok-fg)]" />
                  ) : (
                    <Copy className="h-3.5 w-3.5" />
                  )}
                  <span>{t("notas.copiar_todas")}</span>
                </button>
              )}
            </div>

            <div className="space-y-2">
              <div className="flex gap-1.5">
                <select
                  aria-label={t("notas.titulo")}
                  value={notaTipo}
                  onChange={(e) => setNotaTipo(e.target.value as TipoNota)}
                  className="rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2 py-1.5 text-xs"
                >
                  <option value="nota">{t("notas.tipo_nota")}</option>
                  <option value="solicitar_cliente">{t("notas.tipo_solicitar")}</option>
                  <option value="alerta">{t("notas.tipo_alerta")}</option>
                </select>
                <input
                  aria-label={t("notas.placeholder")}
                  placeholder={t("notas.placeholder")}
                  value={notaTexto}
                  onChange={(e) => setNotaTexto(e.target.value)}
                  className="min-w-0 flex-1 rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2.5 py-1.5 text-xs"
                />
                <button
                  type="button"
                  disabled={!notaTexto.trim()}
                  onClick={async () => {
                    await onAdicionarNota(notaTipo, notaTexto, false);
                    setNotaTexto("");
                  }}
                  className="rounded bg-[var(--color-primary)] px-2.5 py-1.5 text-xs font-semibold text-[var(--color-on-primary)] disabled:opacity-50"
                >
                  +
                </button>
              </div>
              {/* O texto digitado vira o título da gravação */}
              <GravadorNota
                key={obra.id}
                idioma={idioma}
                onGravado={async (tipo, base64, ms) => {
                  await onGravacao(tipo, notaTexto, base64, ms);
                  setNotaTexto("");
                }}
              />
            </div>

            {notasAtivas.length === 0 ? (
              <p className="text-xs text-[var(--color-muted-foreground)]">{t("notas.vazio")}</p>
            ) : (
              <ul className="space-y-2">
                {notasAtivas.map((n) => (
                  <li
                    key={n.id}
                    className="rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)] p-2.5 text-xs"
                  >
                    <div className="mb-1 flex flex-wrap items-center justify-between gap-1">
                      <div className="flex flex-wrap items-center gap-1.5">
                        {n.origem === "acesso_obra" && (
                          <span className="rounded bg-[var(--status-info-bg)] px-1.5 py-0.5 text-[10px] font-bold text-[var(--status-info-fg)]">
                            {t("notas.ponteiro_acesso")}
                          </span>
                        )}
                        {n.tipo === "alerta" && (
                          <span className="rounded bg-[var(--status-err-bg)] px-1.5 py-0.5 text-[10px] font-bold text-[var(--status-err-fg)]">
                            {t("notas.tipo_alerta")}
                          </span>
                        )}
                      </div>
                      <div className="flex gap-1">
                        <button
                          type="button"
                          aria-label={t("comum.editar")}
                          onClick={() => {
                            setEditandoNotaId(n.id);
                            setEditNotaTexto(n.texto);
                          }}
                          className="p-0.5 text-[var(--color-muted-foreground)]"
                        >
                          <Pencil className="h-3 w-3" />
                        </button>
                        <button
                          type="button"
                          aria-label={t("comum.excluir")}
                          onClick={() => {
                            // Gravação só sai com confirmação.
                            if (!n.midia || window.confirm(t("notas.confirmar_excluir_gravacao"))) void onExcluirNota(n.id);
                          }}
                          className="p-0.5 text-[var(--status-err-fg)]"
                        >
                          <Trash2 className="h-3 w-3" />
                        </button>
                      </div>
                    </div>

                    {editandoNotaId === n.id ? (
                      <div className="flex gap-1">
                        <input
                          value={editNotaTexto}
                          onChange={(e) => setEditNotaTexto(e.target.value)}
                          className="min-w-0 flex-1 rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2 py-1 text-xs"
                        />
                        <button
                          type="button"
                          onClick={async () => {
                            await onEditarNota(n.id, editNotaTexto);
                            setEditandoNotaId(null);
                          }}
                          className="rounded bg-[var(--color-primary)] px-2 py-1 text-[11px] font-semibold text-white"
                        >
                          {t("comum.salvar")}
                        </button>
                      </div>
                    ) : (
                      <p className="text-[var(--color-foreground)]">{n.texto || (n.midia ? t(`notas.gravacao_${n.tipo}`) : "")}</p>
                    )}
                    {n.midia && (n.tipo === "audio" || n.tipo === "video") && (
                      <TocadorNota idioma={idioma} tipo={n.tipo} carregar={() => onLerGravacao(n.id)} />
                    )}
                    <p className="mt-1 text-[10px] text-[var(--color-muted-foreground)]">
                      {formatarDataHora(n.criadaEm, idioma)}
                    </p>
                  </li>
                ))}
              </ul>
            )}
          </section>

          {/* Equipamentos + Mais usadas + Gerenciar categorias */}
          <section className="space-y-3 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="flex items-center gap-1.5 text-sm font-bold">
                <Wrench className="h-4 w-4 text-[var(--color-primary)]" />
                <span>{t("equipamentos.titulo")}</span>
              </h2>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={onAbrirGerenciarCategorias}
                  title={t("equipamentos.gerenciar_categorias")}
                  aria-label={t("equipamentos.gerenciar_categorias")}
                  className="inline-flex items-center gap-1 rounded border border-[var(--color-border)] px-2 py-1 text-xs font-semibold"
                >
                  <Settings className="h-3.5 w-3.5" />
                  <span>{t("equipamentos.gerenciar_categorias")}</span>
                </button>
                {equipamentosAtivos.length > 0 && (
                  <button
                    type="button"
                    onClick={() => void copiarTexto("eq", formatarEquipamentosParaCopia())}
                    aria-label={t("equipamentos.copiar_todos")}
                    className="rounded border border-[var(--color-border)] p-1.5"
                  >
                    {copiadoKey === "eq" ? (
                      <Check className="h-3.5 w-3.5 text-[var(--status-ok-fg)]" />
                    ) : (
                      <Copy className="h-3.5 w-3.5" />
                    )}
                  </button>
                )}
              </div>
            </div>

            {/* Atalhos Mais usadas */}
            <div className="flex flex-wrap gap-1">
              {maisUsadas.map((c) => (
                <button
                  key={c.id}
                  type="button"
                  onClick={() => {
                    setEqCat(c.id);
                    setEqAberto(true);
                  }}
                  className="rounded-full border border-[var(--color-border)] bg-[var(--color-surface-muted)] px-2.5 py-1 text-[11px] font-medium hover:border-[var(--color-primary)]"
                >
                  + {c.rotulo}
                </button>
              ))}
              <button
                type="button"
                onClick={() => setEqAberto((v) => !v)}
                className="inline-flex items-center gap-1 rounded-full bg-[var(--color-primary)] px-2.5 py-1 text-[11px] font-semibold text-[var(--color-on-primary)]"
              >
                <Plus className="h-3 w-3" />
                <span>{t("comum.adicionar")}</span>
              </button>
            </div>

            {eqAberto && (
              <div className="space-y-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)] p-3 text-xs">
                <select
                  aria-label={t("equipamentos.rotulo")}
                  value={eqCat}
                  onChange={(e) => setEqCat(e.target.value)}
                  className="w-full rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2 py-1.5"
                >
                  {categoriasAtivas.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.rotulo} ({c.grupo})
                    </option>
                  ))}
                </select>
                <CampoEquipamento
                  idioma={idioma}
                  api={catalogo}
                  nome={eqNome}
                  onNome={setEqNome}
                  onFoto={setEqFoto}
                  onEscolhido={(item) => {
                    if (!item) return;
                    setEqMarca(item.marca);
                    setEqModelo(item.modelo);
                  }}
                />
                <div className="grid grid-cols-2 gap-1.5">
                  <input
                    placeholder={t("equipamentos.marca")}
                    value={eqMarca}
                    onChange={(e) => setEqMarca(e.target.value)}
                    className="rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2 py-1.5"
                  />
                  <input
                    placeholder={t("equipamentos.modelo")}
                    value={eqModelo}
                    onChange={(e) => setEqModelo(e.target.value)}
                    className="rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2 py-1.5"
                  />
                </div>
                <input
                  placeholder={t("equipamentos.medida_corte_cm")}
                  value={eqMedida}
                  onChange={(e) => setEqMedida(e.target.value)}
                  className="w-full rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2 py-1.5"
                />
                <input
                  placeholder={t("equipamentos.observacao")}
                  value={eqObs}
                  onChange={(e) => setEqObs(e.target.value)}
                  className="w-full rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2 py-1.5"
                />
                <label className="flex items-center gap-2">
                  <input
                    type="checkbox"
                    checked={eqFornecido}
                    onChange={(e) => setEqFornecido(e.target.checked)}
                  />
                  <span>{t("equipamentos.origem_fornecido")}</span>
                </label>
                <button
                  type="button"
                  onClick={async () => {
                    const cat = categoriasAtivas.find((c) => c.id === eqCat);
                    await onSalvarEquipamento({
                      obraId: obra.id,
                      categoria: eqCat,
                      rotulo: cat?.rotulo ?? eqCat,
                      marca: eqMarca,
                      // Texto livre fora do catálogo não se perde: vira o modelo.
                      modelo: eqModelo.trim() || (eqNome.startsWith(eqMarca) ? eqNome.slice(eqMarca.length) : eqNome).trim(),
                      referencia: "",
                      instalacao: "",
                      origemFornecido: eqFornecido,
                      medidaCorte: eqMedida,
                      observacao: eqObs,
                    }, eqFoto || undefined);
                    setEqMarca("");
                    setEqModelo("");
                    setEqNome("");
                    setEqFoto("");
                    setEqMedida("");
                    setEqObs("");
                    setEqAberto(false);
                  }}
                  className="w-full rounded bg-[var(--color-primary)] py-1.5 font-semibold text-[var(--color-on-primary)]"
                >
                  {t("comum.salvar")}
                </button>
              </div>
            )}

            {equipamentosAtivos.length === 0 ? (
              <p className="text-xs text-[var(--color-muted-foreground)]">{t("equipamentos.vazio")}</p>
            ) : (
              <ul className="space-y-2">
                {equipamentosAtivos.map((eq) => (
                  <li
                    key={eq.id}
                    className="flex items-start justify-between gap-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)] p-2.5 text-xs"
                  >
                    <div>
                      <p className="font-bold">
                        {eq.rotulo} · {eq.marca} {eq.modelo}
                      </p>
                      {eq.medidaCorte && (
                        <p className="text-[var(--color-foreground)]">{eq.medidaCorte} cm</p>
                      )}
                      {eq.observacao && (
                        <p className="text-[var(--color-muted-foreground)]">{eq.observacao}</p>
                      )}
                      <p className="mt-0.5 text-[10px] text-[var(--color-muted-foreground)]">
                        {formatarDataHora(eq.criadoEm, idioma)}
                      </p>
                    </div>
                    <button
                      type="button"
                      aria-label={t("comum.excluir")}
                      onClick={() => void onExcluirEquipamento(eq.id)}
                      className="text-[var(--status-err-fg)]"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </aside>
      </div>

      {/* Visualizador lightbox com setas e reconstrução JPEG lossless */}
      {viewerFotoId && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 flex flex-col bg-black/85 p-4 text-white"
        >
          <div className="flex items-center justify-between pb-3">
            <span className="text-xs font-semibold">{t("fotos.original_jxl")}</span>
            <button
              type="button"
              onClick={() => setViewerFotoId(null)}
              aria-label={t("comum.fechar")}
              className="rounded p-2 hover:bg-white/10"
            >
              <X className="h-5 w-5" />
            </button>
          </div>
          <div className="flex min-h-0 flex-1 items-center justify-center gap-3">
            <button
              type="button"
              aria-label={t("fotos.anterior")}
              onClick={() => {
                const idx = fotosObra.findIndex((f) => f.id === viewerFotoId);
                if (idx > 0) setViewerFotoId(fotosObra[idx - 1].id);
              }}
              className="rounded-full bg-white/10 p-2.5 hover:bg-white/20"
            >
              <ChevronLeft className="h-6 w-6" />
            </button>
            <div className="flex max-h-full max-w-4xl items-center justify-center">
              {viewerUrl ? (
                <img src={viewerUrl} alt="" className="max-h-[78vh] rounded object-contain" />
              ) : (
                <span className="text-sm">{t("comum.carregando")}</span>
              )}
            </div>
            <button
              type="button"
              aria-label={t("fotos.proxima")}
              onClick={() => {
                const idx = fotosObra.findIndex((f) => f.id === viewerFotoId);
                if (idx >= 0 && idx < fotosObra.length - 1) setViewerFotoId(fotosObra[idx + 1].id);
              }}
              className="rounded-full bg-white/10 p-2.5 hover:bg-white/20"
            >
              <ChevronRight className="h-6 w-6" />
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
