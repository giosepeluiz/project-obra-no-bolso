// Notas da obra em blocos reordenáveis por arraste, com menu "Adicionar nota" e menu de contexto.
import { createPortal } from "react-dom";
import { useEffect, useState } from "react";
import {
  Check, CheckSquare, Copy, Image, Mic, PenLine, Pencil, Plus, Printer,
  Square, StickyNote, Trash2, Type, Video, X,
} from "lucide-react";
import type { IdiomaApp, Nota, Obra, TipoNota } from "../types";
import { formatarDataHora, traduzir } from "../i18n";
import { carregarComCache, obterMidiaCache } from "../photoCache";
import { MenuContexto, type EstadoMenuContexto } from "./ContextMenu";
import { Galeria, type AcoesFoto } from "./Gallery";
import { TocadorNota } from "./NoteMedia";
import { Descartar } from "./DiscardDialog";
import { BotaoIcone, DuplaConfirmacao, SeloDrive, estadoDriveNota, MenuAcao, Modal, Vazio, botaoPrimario, campo, campoArea, type Pedido } from "./ui";

interface Props extends AcoesFoto {
  topo: HTMLElement | null;
  obra: Obra;
  idioma: IdiomaApp;
  driveConectado?: boolean;
  onAdicionarNota: (tipo: TipoNota, texto: string, comoAcesso: boolean) => Promise<void>;
  onEditarNota: (notaId: string, texto: string) => Promise<void>;
  onEditarDesenho?: (nota: Nota) => void;
  onLerDesenho?: (obraId: string, nomePng: string) => Promise<string>;
  onExcluirNota: (notaId: string) => Promise<void>;
  onReordenarNotas?: (notaIds: string[]) => Promise<void>;
  onNotificar?: (texto: string) => void;
  onLerGravacao: (notaId: string) => Promise<string>;
  onDesenhar: () => void;
  onGravar: (tipo: "audio" | "video") => void;
  onFoto: () => void;
}

function imprimirTextoNota(titulo: string, corpo: string, rodape: string) {
  const w = window.open("", "_blank", "width=720,height=540");
  if (!w) return;
  const esc = (s: string) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
  w.document.open();
  w.document.write(`<!doctype html><html><head><title>${esc(titulo)}</title><style>body{font-family:system-ui,sans-serif;padding:24px;color:#111}h1{font-size:18px;margin-bottom:12px}pre{white-space:pre-wrap;font:inherit;line-height:1.5}.meta{margin-top:16px;font-size:12px;color:#555}</style></head><body><h1>${esc(titulo)}</h1><pre>${esc(corpo)}</pre><div class="meta">${esc(rodape)}</div></body></html>`);
  w.document.close();
  w.focus();
  w.print();
}

export function NotasPainel(props: Props) {
  const { obra, idioma, driveConectado = false } = props;
  const t = (k: string) => traduzir(idioma, k);
  const [escrevendo, setEscrevendo] = useState(false);
  const [tipo, setTipo] = useState<TipoNota>("note");
  const [texto, setTexto] = useState("");
  const [editando, setEditando] = useState<{ id: string; texto: string; original: string } | null>(null);
  const [descartar, setDescartar] = useState<"nova" | "edicao" | null>(null);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [copiado, setCopiado] = useState(false);
  const [selecionando, setSelecionando] = useState(false);
  const [marcadas, setMarcadas] = useState<string[]>([]);
  const [arrastadaId, setArrastadaId] = useState<string | null>(null);
  const [alvoArrasteId, setAlvoArrasteId] = useState<string | null>(null);
  const [menuCtx, setMenuCtx] = useState<EstadoMenuContexto | null>(null);

  const notas = obra.notes
    .filter((n) => !n.deletedAt)
    .slice()
    .sort((a, b) => (a.order ?? 0) - (b.order ?? 0) || a.createdAt.localeCompare(b.createdAt));
  const fotos = obra.photos.filter((f) => !f.deletedAt && f.context === "note");

  useEffect(() => {
    if (!copiado) return;
    const id = window.setTimeout(() => setCopiado(false), 2000);
    return () => window.clearTimeout(id);
  }, [copiado]);

  const copiar = async () => {
    const tudo = notas
      .filter((n) => n.text)
      .map((n) => (n.origin === "access" ? `[${t("notas.ponteiro_acesso")}] ${n.text}` : n.text))
      .join("\n");
    await navigator.clipboard?.writeText(tudo).catch(() => undefined);
    setCopiado(true);
  };

  const reordenarAoSoltar = (destinoId: string) => {
    const origId = arrastadaId;
    setArrastadaId(null);
    setAlvoArrasteId(null);
    if (!origId || origId === destinoId || !props.onReordenarNotas) return;
    const ids = notas.map((n) => n.id);
    const de = ids.indexOf(origId);
    const para = ids.indexOf(destinoId);
    if (de < 0 || para < 0) return;
    ids.splice(de, 1);
    ids.splice(para, 0, origId);
    void props.onReordenarNotas(ids);
  };

  const selo = "rounded px-1.5 py-0.5";
  const alternarMarcacao = (id: string) =>
    setMarcadas((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));

  const bloco = (n: Nota) => {
    const editavel = n.type === "note" || n.type === "alert" || n.type === "request_client" || n.type === "drawing";
    const marcada = marcadas.includes(n.id);
    const rotuloMidia = n.type === "audio" ? t("notas.gravacao_audio") : n.type === "video" ? t("notas.gravacao_video") : "";
    const corpoNota = n.text || (n.media ? rotuloMidia : n.type === "drawing" ? t("notas.tipo_desenho") : "");
    return (
      <li
        key={n.id}
        draggable={!selecionando && Boolean(props.onReordenarNotas)}
        onDragStart={(e) => {
          if (selecionando) return;
          setArrastadaId(n.id);
          e.dataTransfer.effectAllowed = "move";
        }}
        onDragOver={(e) => {
          if (!arrastadaId || arrastadaId === n.id) return;
          e.preventDefault();
          if (alvoArrasteId !== n.id) setAlvoArrasteId(n.id);
        }}
        onDrop={(e) => {
          e.preventDefault();
          reordenarAoSoltar(n.id);
        }}
        onDragEnd={() => {
          setArrastadaId(null);
          setAlvoArrasteId(null);
        }}
        onContextMenu={(e) => {
          e.preventDefault();
          setMenuCtx({
            x: e.clientX,
            y: e.clientY,
            itens: [
              {
                rotulo: t("menu_ctx.copiar"),
                icone: Copy,
                agir: async () => {
                  await navigator.clipboard?.writeText(corpoNota).catch(() => undefined);
                  props.onNotificar?.(t("menu_ctx.copiado"));
                },
              },
              {
                rotulo: t("menu_ctx.imprimir"),
                icone: Printer,
                agir: () => imprimirTextoNota(obra.details.name.value, corpoNota, formatarDataHora(n.createdAt, idioma)),
              },
            ],
          });
        }}
        onClick={selecionando ? () => alternarMarcacao(n.id) : undefined}
        className={`flex flex-col gap-2 rounded-xl border bg-[var(--color-surface)] p-3 transition-colors ${
          selecionando ? "cursor-pointer" : props.onReordenarNotas ? "cursor-grab active:cursor-grabbing" : ""
        } ${
          alvoArrasteId === n.id
            ? "border-2 border-dashed border-[var(--color-primary)]"
            : marcada
              ? "border-2 border-[var(--color-primary)] bg-[var(--status-info-bg)]/40"
              : "border-[var(--color-border)]"
        } ${arrastadaId === n.id ? "opacity-60" : ""}`}
      >
        {(n.origin === "access" || n.type === "alert" || n.type === "request_client") && (
          <div className="flex flex-wrap gap-1.5 text-[11px] font-bold">
            {n.origin === "access" && <span className={`${selo} bg-[var(--status-info-bg)] text-[var(--status-info-fg)]`}>{t("notas.ponteiro_acesso")}</span>}
            {n.type === "alert" && <span className={`${selo} bg-[var(--status-err-bg)] text-[var(--status-err-fg)]`}>{t("notas.tipo_alerta")}</span>}
            {n.type === "request_client" && <span className={`${selo} bg-[var(--status-warn-bg)] text-[var(--status-warn-fg)]`}>{t("notas.tipo_solicitar")}</span>}
          </div>
        )}
        <p className="text-sm break-words whitespace-pre-wrap">{corpoNota}</p>
        {n.type === "drawing" && n.drawing && (
          <PreviaDesenho
            obraId={obra.id}
            nomePng={n.drawing.png}
            fotoId={n.drawing.backgroundPhotoId ?? undefined}
            titulo={n.text || t("notas.tipo_desenho")}
            lerDesenho={props.onLerDesenho}
            lerFoto={props.onLerFotoUrl}
          />
        )}
        {n.media && (n.type === "audio" || n.type === "video") && (
          <TocadorNota idioma={idioma} tipo={n.type} carregar={() => props.onLerGravacao(n.id)} />
        )}
        <div className="mt-auto flex items-center justify-between gap-1">
          <span className="flex items-center gap-1.5 text-[11px] text-[var(--color-muted-foreground)]">
            <span>{formatarDataHora(n.createdAt, idioma)}</span>
            {driveConectado && <SeloDrive estado={estadoDriveNota(n)} t={t} />}
          </span>
          {selecionando ? (
            <span className="text-[var(--color-primary)]">
              {marcada ? <CheckSquare className="h-4 w-4" /> : <Square className="h-4 w-4 text-[var(--color-muted-foreground)]" />}
            </span>
          ) : (
            <div className="flex">
              {editavel && (
                <BotaoIcone
                  rotulo={t("comum.editar")}
                  icone={Pencil}
                  onClick={() => (n.type === "drawing" ? props.onEditarDesenho?.(n) : setEditando({ id: n.id, texto: n.text, original: n.text }))}
                />
              )}
              <BotaoIcone
                rotulo={t("comum.excluir")}
                icone={Trash2}
                perigo
                onClick={() => setPedido({ pergunta: t("notas.confirmar_excluir"), agir: () => props.onExcluirNota(n.id) })}
              />
            </div>
          )}
        </div>
      </li>
    );
  };

  return (
    <div className="flex flex-1 flex-col gap-4">
      <div className="flex flex-wrap items-center justify-end gap-2">
        {notas.length > 0 && (
          selecionando ? (
            <>
              <span className="mr-auto text-xs font-semibold text-[var(--color-primary)]">{marcadas.length}</span>
              {marcadas.length > 0 && (
                <BotaoIcone
                  rotulo={t("comum.excluir")}
                  icone={Trash2}
                  perigo
                  onClick={() =>
                    setPedido({
                      pergunta: t("notas.confirmar_excluir"),
                      agir: async () => {
                        for (const id of marcadas) await props.onExcluirNota(id);
                        setMarcadas([]);
                        setSelecionando(false);
                      },
                    })
                  }
                />
              )}
              <BotaoIcone rotulo={t("comum.cancelar")} icone={X} onClick={() => { setSelecionando(false); setMarcadas([]); }} />
            </>
          ) : (
            <>
              <BotaoIcone
                rotulo={t("galeria.selecionar")}
                icone={CheckSquare}
                onClick={() => { setSelecionando(true); setMarcadas([]); }}
              />
              <BotaoIcone rotulo={t("notas.copiar_todas")} icone={copiado ? Check : Copy} onClick={() => void copiar()} />
            </>
          )
        )}
        {props.topo && createPortal(
          <MenuAcao
            rotulo={t("notas.adicionar_botao")}
            icone={Plus}
            itens={[
              { rotulo: t("notas.menu_texto"), icone: Type, agir: () => setEscrevendo(true) },
              { rotulo: t("notas.tipo_desenho"), icone: PenLine, agir: props.onDesenhar },
              { rotulo: t("notas.gravar_audio"), icone: Mic, agir: () => props.onGravar("audio") },
              { rotulo: t("notas.gravar_video"), icone: Video, agir: () => props.onGravar("video") },
              { rotulo: t("notas.menu_foto"), icone: Image, agir: props.onFoto },
            ]}
          />,
          props.topo,
        )}
      </div>
      {notas.length === 0 && fotos.length === 0 ? (
        <Vazio icone={StickyNote} texto={t("notas.vazio")} />
      ) : (
        <>
          <ul className="grid grid-cols-[repeat(auto-fill,minmax(240px,1fr))] gap-3">{notas.map(bloco)}</ul>
          <Galeria
            obra={obra}
            fotos={fotos}
            idioma={idioma}
            driveConectado={driveConectado}
            onLerFotoUrl={props.onLerFotoUrl}
            onExportarFotos={props.onExportarFotos}
            onMoverFotoLixeira={props.onMoverFotoLixeira}
            onCopiarArquivo={props.onCopiarArquivo}
            onCompartilharArquivo={props.onCompartilharArquivo}
            onImprimirFoto={props.onImprimirFoto}
            onCopiarEnderecoDrive={props.onCopiarEnderecoDrive}
          />
        </>
      )}

      {escrevendo && (
        <Modal titulo={t("notas.menu_texto")} fechar={t("comum.fechar")} onFechar={() => (texto.trim() ? setDescartar("nova") : setEscrevendo(false))}>
          <select aria-label={t("notas.titulo")} value={tipo} onChange={(e) => setTipo(e.target.value as TipoNota)} className={campo}>
            <option value="note">{t("notas.tipo_nota")}</option>
            <option value="request_client">{t("notas.tipo_solicitar")}</option>
            <option value="alert">{t("notas.tipo_alerta")}</option>
          </select>
          <textarea autoFocus rows={5} maxLength={5000} aria-label={t("notas.placeholder")} placeholder={t("notas.placeholder")} value={texto} onChange={(e) => setTexto(e.target.value)} className={campoArea} />
          <button
            type="button"
            disabled={!texto.trim()}
            onClick={async () => {
              await props.onAdicionarNota(tipo, texto, false);
              setTexto("");
              setEscrevendo(false);
            }}
            className={`w-full ${botaoPrimario}`}
          >
            {t("comum.adicionar")}
          </button>
        </Modal>
      )}

      {editando && (
        <Modal titulo={t("comum.editar")} fechar={t("comum.fechar")} onFechar={() => (editando.texto !== editando.original ? setDescartar("edicao") : setEditando(null))}>
          <textarea autoFocus rows={5} maxLength={5000} aria-label={t("comum.editar")} value={editando.texto} onChange={(e) => setEditando({ ...editando, texto: e.target.value })} className={campoArea} />
          <button
            type="button"
            onClick={() => {
              const { id, texto: novo } = editando;
              setEditando(null);
              setPedido({ pergunta: t("notas.confirmar_editar"), agir: () => props.onEditarNota(id, novo) });
            }}
            className={`w-full ${botaoPrimario}`}
          >
            {t("comum.confirmar")}
          </button>
        </Modal>
      )}
      <MenuContexto estado={menuCtx} onFechar={() => setMenuCtx(null)} />
      <Descartar
        aberto={descartar !== null}
        t={t}
        onContinuar={() => setDescartar(null)}
        onDescartar={() => {
          if (descartar === "nova") {
            setTexto("");
            setEscrevendo(false);
          } else setEditando(null);
          setDescartar(null);
        }}
      />
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}

function PreviaDesenho({ obraId, nomePng, fotoId, titulo, lerDesenho, lerFoto }: {
  obraId: string;
  nomePng?: string;
  fotoId?: string;
  titulo: string;
  lerDesenho?: (obraId: string, nomePng: string) => Promise<string>;
  lerFoto: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
}) {
  const cacheKey = nomePng ? `drawing:${obraId}:${nomePng}` : fotoId ? `thumb:${obraId}:${fotoId}` : "";
  const [url, setUrl] = useState(() => (cacheKey ? obterMidiaCache(cacheKey) ?? "" : ""));
  useEffect(() => {
    if (!cacheKey) return;
    const hit = obterMidiaCache(cacheKey);
    if (hit) {
      setUrl(hit);
      return;
    }
    let ativo = true;
    const carregador = nomePng && lerDesenho
      ? () => lerDesenho(obraId, nomePng)
      : fotoId
        ? () => lerFoto(obraId, fotoId, true)
        : null;
    if (carregador) {
      void carregarComCache(cacheKey, carregador).then((u) => { if (ativo && u) setUrl(u); }, () => {});
    }
    return () => { ativo = false; };
  }, [obraId, nomePng, fotoId, cacheKey]);
  if (url) {
    return (
      <div className="overflow-hidden rounded-lg border border-[var(--color-border)] bg-white">
        <img src={url} alt={titulo} className="max-h-40 w-full object-contain" />
      </div>
    );
  }
  return (
    <div
      className="flex h-24 items-center justify-center rounded-lg border border-[var(--color-border)] bg-white text-xs font-semibold text-[#525A66]"
      style={{ backgroundImage: "linear-gradient(to right, #e7eaee 1px, transparent 1px), linear-gradient(to bottom, #e7eaee 1px, transparent 1px)", backgroundSize: "16px 16px" }}
    >
      <PenLine className="mr-1.5 h-4 w-4 text-[#1F3A5F]" aria-hidden="true" />
      {titulo}
    </div>
  );
}
