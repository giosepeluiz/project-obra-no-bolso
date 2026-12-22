// Notas da obra em blocos reordenáveis por arraste, com menu "Adicionar nota" e menu de contexto.
import { createPortal } from "react-dom";
import { useEffect, useState } from "react";
import {
  IcoCaixa, IcoCaixaCerta, IcoCaneta, IcoCerto, IcoCopiar, IcoFechar,
  IcoImagem, IcoImprimir, IcoLapis, IcoLixo, IcoMais, IcoMic,
  IcoNota, IcoSemFormato, IcoTexto, IcoVideo,
} from "../icons";
import type { IdiomaApp, Nota, Obra, TipoNota } from "../types";
import { formatarDataHora, traduzir } from "../i18n";
import { carregarComCache, obterMidiaCache } from "../photoCache";
import { MenuContexto, type EstadoMenuContexto } from "./ContextMenu";
import { Galeria, type AcoesFoto } from "./Gallery";
import { TocadorNota } from "./NoteMedia";
import { EditorNota, TextoFormatado, copiarFormatado } from "./RichText";
import { paraHtml, semFormato } from "../data/richText";
import { BotaoIcone, DuplaConfirmacao, SeloDrive, estadoDriveNota, MenuAcao, Vazio, type Pedido } from "./ui";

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
  w.document.write(`<!doctype html><html><head><title>${esc(titulo)}</title><style>body{font-family:system-ui,sans-serif;padding:24px;color:#111}.obra{font-size:18px;margin-bottom:12px}.nota{white-space:pre-wrap;line-height:1.5}.nota h1{font-size:22px;margin:0 0 6px}.nota h2{font-size:18px;margin:0 0 4px}.meta{margin-top:16px;font-size:12px;color:#555}</style></head><body><h1 class="obra">${esc(titulo)}</h1><div class="nota">${paraHtml(corpo)}</div><div class="meta">${esc(rodape)}</div></body></html>`);
  w.document.close();
  w.focus();
  w.print();
}

export function NotasPainel(props: Props) {
  const { obra, idioma, driveConectado = false } = props;
  const t = (k: string) => traduzir(idioma, k);
  const [escrevendo, setEscrevendo] = useState(false);
  const [editando, setEditando] = useState<Nota | null>(null);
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
      .map((n) => (n.origin === "access" ? `[${t("notas.ponteiro_acesso")}] ${semFormato(n.text)}` : semFormato(n.text)))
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
                rotulo: t("texto.copiar"),
                icone: IcoCopiar,
                agir: async () => {
                  await copiarFormatado(corpoNota);
                  props.onNotificar?.(t("menu_ctx.copiado"));
                },
              },
              {
                rotulo: t("texto.copiar_simples"),
                icone: IcoSemFormato,
                agir: async () => {
                  await navigator.clipboard?.writeText(semFormato(corpoNota)).catch(() => undefined);
                  props.onNotificar?.(t("menu_ctx.copiado"));
                },
              },
              {
                rotulo: t("menu_ctx.imprimir"),
                icone: IcoImprimir,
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
        <TextoFormatado texto={corpoNota} className="text-sm" />
        {n.type === "drawing" && n.drawing && (
          <PreviaDesenho
            obraId={obra.id}
            nomePng={n.drawing.png}
            versao={n.updatedAt}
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
              {marcada ? <IcoCaixaCerta className="h-4 w-4" /> : <IcoCaixa className="h-4 w-4 text-[var(--color-muted-foreground)]" />}
            </span>
          ) : (
            <div className="flex">
              {editavel && (
                <BotaoIcone
                  rotulo={t("comum.editar")}
                  icone={IcoLapis}
                  onClick={() => (n.type === "drawing" ? props.onEditarDesenho?.(n) : setEditando(n))}
                />
              )}
              <BotaoIcone
                rotulo={t("comum.excluir")}
                icone={IcoLixo}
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
                  icone={IcoLixo}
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
              <BotaoIcone rotulo={t("comum.cancelar")} icone={IcoFechar} onClick={() => { setSelecionando(false); setMarcadas([]); }} />
            </>
          ) : (
            <>
              <BotaoIcone
                rotulo={t("galeria.selecionar")}
                icone={IcoCaixaCerta}
                onClick={() => { setSelecionando(true); setMarcadas([]); }}
              />
              <BotaoIcone rotulo={t("notas.copiar_todas")} icone={copiado ? IcoCerto : IcoCopiar} onClick={() => void copiar()} />
            </>
          )
        )}
        {props.topo && createPortal(
          <MenuAcao
            rotulo={t("notas.adicionar_botao")}
            icone={IcoMais}
            itens={[
              { rotulo: t("notas.menu_texto"), icone: IcoTexto, agir: () => setEscrevendo(true) },
              { rotulo: t("notas.tipo_desenho"), icone: IcoCaneta, agir: props.onDesenhar },
              { rotulo: t("notas.gravar_audio"), icone: IcoMic, agir: () => props.onGravar("audio") },
              { rotulo: t("notas.gravar_video"), icone: IcoVideo, agir: () => props.onGravar("video") },
              { rotulo: t("notas.menu_foto"), icone: IcoImagem, agir: props.onFoto },
            ]}
          />,
          props.topo,
        )}
      </div>
      {notas.length === 0 && fotos.length === 0 ? (
        <Vazio icone={IcoNota} texto={t("notas.vazio")} />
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
        <EditorNota chave={`${obra.id}:nova`} comTipo rotulo={t("notas.menu_texto")} rotuloSalvar={t("comum.adicionar")} t={t} onSalvar={(novo, tipo) => props.onAdicionarNota(tipo, novo, false)} onFechar={() => setEscrevendo(false)} />
      )}
      {editando && (
        <EditorNota
          key={editando.id}
          chave={`${obra.id}:${editando.id}`}
          inicial={editando.text}
          rotulo={t("comum.editar")}
          rotuloSalvar={t("comum.salvar")}
          confirmar={t("notas.confirmar_editar")}
          t={t}
          onSalvar={(novo) => props.onEditarNota(editando.id, novo)}
          onFechar={() => setEditando(null)}
        />
      )}
      <MenuContexto estado={menuCtx} onFechar={() => setMenuCtx(null)} />
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}

function PreviaDesenho({ obraId, nomePng, versao, fotoId, titulo, lerDesenho, lerFoto }: {
  obraId: string;
  nomePng?: string;
  /** O arquivo mantém o nome quando o desenho é editado: a data evita mostrar o antigo. */
  versao: string;
  fotoId?: string;
  titulo: string;
  lerDesenho?: (obraId: string, nomePng: string) => Promise<string>;
  lerFoto: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
}) {
  const cacheKey = nomePng ? `drawing:${obraId}:${nomePng}:${versao}` : fotoId ? `thumb:${obraId}:${fotoId}` : "";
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
      <IcoCaneta className="mr-1.5 h-4 w-4 text-[#1F3A5F]" aria-hidden="true" />
      {titulo}
    </div>
  );
}
