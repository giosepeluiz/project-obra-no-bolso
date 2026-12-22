// Peças de interface usadas em várias telas.
import { useEffect, useRef, useState, type ReactNode } from "react";
import {
  IcoFechar, IcoLixo, IcoBarraDirExpandir, IcoBarraDirRecolher, IcoBarraEsqExpandir, IcoBarraEsqRecolher, IcoVDir, IcoVEsq,
  type Icone as TipoIcone,
} from "../icons";
import { notificarAviso } from "./Toast";
import type { Equipamento, Foto, Nota, Obra, VideoAcesso } from "../types";

export const cartao = "rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4";
export const campo =
  "h-10 w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] px-3 text-sm text-[var(--color-foreground)] placeholder:text-[var(--color-muted-foreground)] transition-colors focus:border-[var(--color-primary)] focus:outline-none";
export const campoArea =
  "w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm text-[var(--color-foreground)] placeholder:text-[var(--color-muted-foreground)] transition-colors focus:border-[var(--color-primary)] focus:outline-none";
export const botaoPrimario =
  "inline-flex h-10 cursor-pointer items-center justify-center gap-2 rounded-lg bg-[var(--color-primary)] px-4 text-sm font-semibold text-[var(--color-on-primary)] hover:opacity-95 disabled:cursor-default disabled:opacity-50";
export const botaoSecundario =
  "inline-flex h-10 cursor-pointer items-center justify-center gap-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] px-4 text-sm font-semibold text-[var(--color-foreground)] hover:bg-[var(--color-surface-muted)] disabled:cursor-default disabled:opacity-50";
export const botaoPerigo =
  "inline-flex h-10 cursor-pointer items-center justify-center gap-2 rounded-lg bg-[var(--status-err-fg)] px-4 text-sm font-semibold text-[var(--color-surface)] hover:opacity-95 disabled:cursor-default disabled:opacity-50";

/** Botão só com ícone; o rótulo vai para leitores de tela e para a dica do mouse. */
export function BotaoIcone({ rotulo, icone: Icone, onClick, ativo, perigo, contorno, suave, disabled }: {
  rotulo: string;
  icone: TipoIcone;
  onClick: () => void;
  ativo?: boolean;
  perigo?: boolean;
  /** Usa altura h-10 e borda sutil para alinhar ao lado de inputs e selects. */
  contorno?: boolean;
  /** Fundo tonal suave sem borda pesada (h-10). */
  suave?: boolean;
  disabled?: boolean;
}) {
  return (
    <button
      type="button"
      aria-label={rotulo}
      title={rotulo}
      aria-pressed={ativo}
      disabled={disabled}
      onClick={onClick}
      className={`inline-flex shrink-0 cursor-pointer items-center justify-center rounded-lg border disabled:cursor-default disabled:opacity-40 ${
        contorno || suave ? "h-10 w-10" : "h-9 w-9"
      } ${
        ativo
          ? "border-[var(--color-primary)] bg-[var(--status-info-bg)] text-[var(--color-primary)]"
          : suave
            ? "border-transparent bg-[var(--color-surface-muted)] text-[var(--color-foreground)] hover:border-[var(--color-border)]"
            : contorno
              ? "border-[var(--color-border)] bg-[var(--color-surface)] hover:bg-[var(--color-surface-muted)]"
              : "border-transparent hover:bg-[var(--color-surface-muted)]"
      } ${perigo ? "text-[var(--status-err-fg)]" : ""}`}
    >
      <Icone className="h-[18px] w-[18px]" aria-hidden="true" />
    </button>
  );
}

export function Vazio({ icone: Icone, texto }: { icone: TipoIcone; texto: string }) {
  return (
    <div className="flex min-h-56 flex-1 flex-col items-center justify-center gap-3 p-8 text-center text-[var(--color-muted-foreground)]">
      <Icone className="h-10 w-10 opacity-60" aria-hidden="true" />
      <p className="max-w-sm text-sm">{texto}</p>
    </div>
  );
}

export function Modal({ titulo, fechar, onFechar, largo, children }: {
  titulo: string;
  fechar: string;
  onFechar: () => void;
  largo?: boolean;
  children: ReactNode;
}) {
  useEffect(() => {
    const tecla = (e: KeyboardEvent) => e.key === "Escape" && onFechar();
    window.addEventListener("keydown", tecla);
    return () => window.removeEventListener("keydown", tecla);
  }, [onFechar]);
  return (
    <div role="dialog" aria-modal="true" aria-label={titulo} className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
      <div className={`flex max-h-[90vh] w-full flex-col rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] shadow-xl ${largo ? "max-w-4xl" : "max-w-md"}`}>
        <div className="flex items-center justify-between gap-3 border-b border-[var(--color-border)] px-4 py-2">
          <h2 className="text-sm font-bold">{titulo}</h2>
          <BotaoIcone rotulo={fechar} icone={IcoFechar} onClick={onFechar} />
        </div>
        <div className="min-h-0 space-y-3 overflow-y-auto p-4">{children}</div>
      </div>
    </div>
  );
}

export interface Pedido {
  pergunta: string;
  agir: () => void | Promise<unknown>;
}

/** Apagar ou alterar algo já guardado pede duas confirmações seguidas. */
/** Tempo que a pessoa segura o botão para confirmar (os testes encurtam). */
export const tempoSegurar = { ms: 1200 };

/**
 * Botão de confirmação por pressão longa: a barra enche enquanto o mouse (ou Enter/Espaço) fica
 * pressionado e a ação só acontece quando chega ao fim. Soltar antes zera a barra e mostra um aviso.
 */
export function BotaoSegurar({ rotulo, aviso, onCompleto }: { rotulo: string; aviso: string; onCompleto: () => void }) {
  const [segurando, setSegurando] = useState(false);
  const timer = useRef<number | null>(null);
  const feito = useRef(false);
  useEffect(() => () => {
    if (timer.current !== null) window.clearTimeout(timer.current);
  }, []);

  function comecar() {
    if (timer.current !== null) return;
    feito.current = false;
    setSegurando(true);
    timer.current = window.setTimeout(() => {
      timer.current = null;
      feito.current = true;
      setSegurando(false);
      onCompleto();
    }, tempoSegurar.ms);
  }
  function soltar() {
    if (timer.current === null) return;
    window.clearTimeout(timer.current);
    timer.current = null;
    setSegurando(false);
    if (!feito.current) notificarAviso(aviso);
  }

  return (
    <button
      type="button"
      aria-label={rotulo}
      title={aviso}
      onPointerDown={(e) => {
        // Só o botão principal do mouse (ou toque); o direito abre menus.
        if (!(e.button > 0)) comecar();
      }}
      onPointerUp={soltar}
      onPointerLeave={soltar}
      onPointerCancel={soltar}
      onKeyDown={(e) => {
        if ((e.key === "Enter" || e.key === " ") && !e.repeat) {
          e.preventDefault();
          comecar();
        }
      }}
      onKeyUp={(e) => {
        if (e.key === "Enter" || e.key === " ") soltar();
      }}
      onBlur={soltar}
      className="relative inline-flex h-10 min-w-32 cursor-pointer touch-none items-center justify-center overflow-hidden rounded-lg border border-[var(--status-err-fg)] bg-[color-mix(in_srgb,var(--status-err-fg)_14%,transparent)] px-4 text-[var(--status-err-fg)] select-none"
    >
      <span
        aria-hidden="true"
        className="absolute inset-y-0 left-0 bg-[var(--status-err-fg)]"
        style={{ width: segurando ? "100%" : "0%", transition: segurando ? `width ${tempoSegurar.ms}ms linear` : "width 150ms ease-out" }}
      />
      <IcoLixo aria-hidden="true" className={`relative h-4 w-4 ${segurando ? "text-[var(--color-surface)]" : ""}`} />
    </button>
  );
}

/** Pergunta única antes de apagar ou alterar algo já guardado; confirma-se segurando o botão. */
export function DuplaConfirmacao({ pedido, t, onFechar }: {
  pedido: Pedido | null;
  t: (k: string) => string;
  onFechar: () => void;
}) {
  if (!pedido) return null;
  return (
    <Modal titulo={t("comum.confirmar")} fechar={t("comum.fechar")} onFechar={onFechar}>
      <p className="text-sm">{pedido.pergunta}</p>
      <div className="flex justify-end gap-2">
        <button type="button" autoFocus onClick={onFechar} className={botaoSecundario}>
          {t("comum.cancelar")}
        </button>
        <BotaoSegurar
          rotulo={t("comum.confirmar")}
          aviso={t("comum.segure_confirmar")}
          onCompleto={() => {
            void pedido.agir();
            onFechar();
          }}
        />
      </div>
    </Modal>
  );
}

export function Interruptor({ rotulo, icone: IconeItem, ligado, onMudar, extra }: {
  rotulo: string;
  icone?: TipoIcone;
  ligado: boolean;
  onMudar: (v: boolean) => void;
  extra?: ReactNode;
}) {
  return (
    // A linha toda liga e desliga; o botão continua a ser o controle para o teclado.
    <div onClick={() => onMudar(!ligado)} className="-mx-2 flex cursor-pointer flex-wrap items-center justify-between gap-2 rounded-lg px-2 py-1.5 hover:bg-[var(--color-surface-muted)]">
      {IconeItem && <IconeItem className={`h-5 w-5 shrink-0 ${ligado ? "text-[var(--color-primary)]" : "text-[var(--color-muted-foreground)]"}`} />}
      <span className="min-w-0 flex-1 text-sm select-none">{rotulo}</span>
      {extra && <span onClick={(e) => e.stopPropagation()}>{extra}</span>}
      <button
        type="button"
        role="switch"
        aria-checked={ligado}
        aria-label={rotulo}
        className={`relative h-6 w-11 shrink-0 cursor-pointer rounded-full border transition-colors ${
          ligado ? "border-[var(--color-primary)] bg-[var(--color-primary)]" : "border-[var(--color-muted-foreground)] bg-[var(--color-surface)]"
        }`}
      >
        <span
          className={`absolute top-1/2 left-0.5 h-[1.125rem] w-[1.125rem] -translate-y-1/2 rounded-full transition-all duration-200 ease-[cubic-bezier(.3,1.4,.6,1)] ${
            ligado ? "translate-x-5 bg-[var(--color-on-primary)]" : "bg-[var(--color-muted-foreground)]"
          }`}
        />
      </button>
    </div>
  );
}

/** Botão principal do canto superior, com um pequeno menu de opções. */
export function MenuAcao({ rotulo, icone: Icone, itens, estreito, paraBaixo, semBorda, desabilitado = false }: {
  rotulo: string;
  icone: TipoIcone;
  /** Só o ícone, sem cor de destaque, com o menu a abrir para cima. */
  estreito?: boolean;
  paraBaixo?: boolean;
  semBorda?: boolean;
  desabilitado?: boolean;
  itens: { rotulo: string; icone: TipoIcone; agir: () => void }[];
}) {
  const [aberto, setAberto] = useState(false);
  useEffect(() => {
    if (!aberto) return;
    const tecla = (e: KeyboardEvent) => e.key === "Escape" && setAberto(false);
    window.addEventListener("keydown", tecla);
    return () => window.removeEventListener("keydown", tecla);
  }, [aberto]);
  return (
    <div className="relative">
      <button type="button" disabled={desabilitado} aria-haspopup="menu" aria-expanded={aberto} onClick={() => setAberto((v) => !v)} aria-label={rotulo} title={estreito ? rotulo : undefined} className={`relative z-20 ${estreito ? "inline-flex h-10 w-10 shrink-0 cursor-pointer items-center justify-center rounded-lg text-[var(--color-foreground)] hover:bg-[var(--color-surface-muted)]" + (semBorda ? "" : " border border-[var(--color-border)] bg-[var(--color-surface)]") : botaoPrimario}`}>
        <Icone className="h-4 w-4" aria-hidden="true" />
        {!estreito && rotulo}
      </button>
      {aberto && (
        <>
          <div className="fixed inset-0 z-10" onClick={() => setAberto(false)} />
          <ul role="menu" className={`absolute right-0 z-30 w-52 ${estreito && !paraBaixo ? "bottom-full mb-1" : "top-full mt-1"} rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-1.5 shadow-lg`}>
            {itens.map((i) => (
              <li key={i.rotulo} role="none">
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => {
                    setAberto(false);
                    i.agir();
                  }}
                  className="flex w-full cursor-pointer items-center gap-2.5 rounded-lg px-3 py-2 text-left text-sm hover:bg-[var(--color-surface-muted)]"
                >
                  <i.icone className="h-4 w-4 text-[var(--color-primary)]" aria-hidden="true" />
                  {i.rotulo}
                </button>
              </li>
            ))}
          </ul>
        </>
      )}
    </div>
  );
}

/** Abas no topo da área de trabalho. */
export interface ItemAba { id: string; rotulo: string; icone: TipoIcone; selo?: number }

/**
 * Abas da obra no topo: uma linha só, sem barra de rolagem. Quando não cabem, aparecem setas
 * nas pontas, e a roda do mouse também anda para os lados. A aba ativa fica sempre à vista.
 */
export function Abas({ nome, itens, ativo, onIr, rotuloAnterior, rotuloSeguinte }: {
  nome: string;
  itens: ItemAba[];
  ativo: string;
  onIr: (id: string) => void;
  rotuloAnterior: string;
  rotuloSeguinte: string;
}) {
  const ref = useRef<HTMLDivElement>(null);
  const [pontas, setPontas] = useState({ esq: false, dir: false });

  const medir = () => {
    const el = ref.current;
    if (!el) return;
    setPontas({ esq: el.scrollLeft > 2, dir: el.scrollLeft + el.clientWidth < el.scrollWidth - 2 });
  };

  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    medir();
    const obs = typeof ResizeObserver === "undefined" ? null : new ResizeObserver(medir);
    obs?.observe(el);
    // Roda vertical do mouse vira rolagem lateral (sem precisar de Shift).
    const roda = (e: WheelEvent) => {
      if (Math.abs(e.deltaY) <= Math.abs(e.deltaX) || el.scrollWidth <= el.clientWidth) return;
      e.preventDefault();
      el.scrollLeft += e.deltaY;
    };
    el.addEventListener("wheel", roda, { passive: false });
    return () => {
      obs?.disconnect();
      el.removeEventListener("wheel", roda);
    };
  }, []);

  useEffect(() => {
    ref.current?.querySelector<HTMLElement>('[aria-selected="true"]')?.scrollIntoView?.({ block: "nearest", inline: "nearest" });
  }, [ativo]);

  const andar = (dir: 1 | -1) => {
    const el = ref.current;
    if (el) el.scrollBy({ left: dir * el.clientWidth * 0.7, behavior: "smooth" });
  };

  const seta = (dir: 1 | -1, rotulo: string) => (
    <button
      type="button"
      tabIndex={-1}
      aria-label={rotulo}
      title={rotulo}
      onClick={() => andar(dir)}
      className={`absolute top-0 bottom-0 z-10 flex w-9 cursor-pointer items-center justify-center text-[var(--color-muted-foreground)] hover:text-[var(--color-foreground)] ${
        dir < 0
          ? "left-0 bg-[var(--color-surface)] shadow-[6px_0_8px_-6px_rgb(0_0_0_/_0.3)]"
          : "right-0 bg-[var(--color-surface)] shadow-[-6px_0_8px_-6px_rgb(0_0_0_/_0.3)]"
      }`}
    >
      {dir < 0 ? <IcoVEsq className="h-4 w-4" aria-hidden="true" /> : <IcoVDir className="h-4 w-4" aria-hidden="true" />}
    </button>
  );

  return (
    <div className="relative shrink-0 border-b border-[var(--color-border)] bg-[var(--color-surface)]">
      {pontas.esq && seta(-1, rotuloAnterior)}
      <div ref={ref} role="tablist" aria-label={nome} aria-orientation="horizontal" onScroll={medir} className="sem-barra flex gap-1 overflow-x-auto px-3">
        {itens.map((i) => (
          <button
            key={i.id}
            type="button"
            role="tab"
            aria-selected={ativo === i.id}
            onClick={() => onIr(i.id)}
            className={`flex shrink-0 cursor-pointer items-center gap-1.5 border-b-2 px-3 py-2.5 text-xs font-semibold ${
              ativo === i.id
                ? "border-[var(--color-primary)] text-[var(--color-primary)]"
                : "border-transparent text-[var(--color-muted-foreground)] hover:text-[var(--color-foreground)]"
            }`}
          >
            <i.icone className="h-4 w-4" aria-hidden="true" />
            {i.rotulo}
            {!!i.selo && <span className="rounded-full bg-[var(--color-surface-muted)] px-1.5 text-[10px] leading-4">{i.selo}</span>}
          </button>
        ))}
      </div>
      {pontas.dir && seta(1, rotuloSeguinte)}
    </div>
  );
}

/**
 * Abas da obra numa barra à direita. Aberta mostra ícone e nome; recolhida, só os ícones
 * (o nome aparece ao passar o mouse e é lido pelo leitor de tela).
 */
/** Recolhe ou expande uma barra lateral: o mesmo botão, no mesmo lugar, nos dois estados. */
export function BotaoBarra({ lado, aberta, rotulo, onClick, className = "" }: { lado: "esq" | "dir"; aberta: boolean; rotulo: string; onClick: () => void; className?: string }) {
  const Icone = lado === "esq" ? (aberta ? IcoBarraEsqRecolher : IcoBarraEsqExpandir) : aberta ? IcoBarraDirRecolher : IcoBarraDirExpandir;
  return (
    <button
      type="button"
      aria-label={rotulo}
      title={rotulo}
      aria-expanded={aberta}
      onClick={onClick}
      className={`inline-flex h-11 w-11 shrink-0 cursor-pointer items-center justify-center rounded-xl text-[var(--color-muted-foreground)] hover:bg-[var(--color-surface-muted)] hover:text-[var(--color-foreground)] ${className}`}
    >
      <Icone className="h-5 w-5" aria-hidden="true" />
    </button>
  );
}

export function AbasLaterais({ nome, itens, ativo, onIr, aberta, largura, onAlternar, rotuloAlternar }: {
  nome: string;
  itens: ItemAba[];
  ativo: string;
  onIr: (id: string) => void;
  aberta: boolean;
  largura: number;
  onAlternar: () => void;
  rotuloAlternar: string;
}) {
  return (
    <aside
      style={{ width: aberta ? largura : 60 }}
      className="painel barra-lateral flex shrink-0 flex-col overflow-hidden"
    >
      {/* Tudo encostado à esquerda: a barra encolhe e os ícones ficam na mesma coluna. */}
      <BotaoBarra lado="dir" aberta={aberta} rotulo={rotuloAlternar} onClick={onAlternar} className="m-[7px]" />
      <div role="tablist" aria-label={nome} aria-orientation="vertical" className="sem-barra flex min-h-0 flex-1 flex-col gap-1 overflow-x-hidden overflow-y-auto px-2 pb-3">
        {itens.map((i) => {
          const sel = ativo === i.id;
          return (
            <button
              key={i.id}
              type="button"
              role="tab"
              aria-selected={sel}
              aria-label={aberta ? undefined : i.rotulo}
              title={aberta ? undefined : i.rotulo}
              onClick={() => onIr(i.id)}
              className={`relative flex min-h-10 shrink-0 cursor-pointer items-center gap-2.5 rounded-lg px-[13px] text-left text-[13px] font-semibold ${
                sel
                  ? "bg-[var(--color-surface-muted)] text-[var(--color-primary)] shadow-[inset_3px_0_0_var(--color-primary)]"
                  : "text-[var(--color-muted-foreground)] hover:bg-[var(--color-surface-muted)] hover:text-[var(--color-foreground)]"
              }`}
            >
              <i.icone className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span aria-hidden={!aberta} className={`min-w-0 flex-1 truncate transition-opacity duration-200 ${aberta ? "" : "opacity-0"}`}>{i.rotulo}</span>
              {!!i.selo &&
                (aberta ? (
                  <span className="rounded-full bg-[var(--color-background)] px-1.5 text-[10px] leading-4">{i.selo}</span>
                ) : (
                  <span className="absolute top-1 right-1 rounded-full bg-[var(--color-primary)] px-1 text-[9px] leading-3.5 text-[var(--color-on-primary)]">{i.selo}</span>
                ))}
            </button>
          );
        })}
      </div>
    </aside>
  );
}

export type EstadoDriveItem = "enviado" | "enviando" | "pendente" | "planilha";

export function estadoDriveFoto(f: Foto): EstadoDriveItem {
  const est = (f.uploadStatus || "").toLowerCase();
  if (est === "confirmado" || est === "confirmed" || est === "local_limpo" || est === "local_cleaned") return "enviado";
  if (est === "enviando" || est === "uploading") return "enviando";
  return "pendente";
}

export function estadoDriveVideo(v: VideoAcesso): EstadoDriveItem {
  const est = (v.uploadStatus || "").toLowerCase();
  if (est === "confirmado" || est === "confirmed" || est === "local_limpo" || est === "local_cleaned") return "enviado";
  if (est === "enviando" || est === "uploading") return "enviando";
  return "pendente";
}

export function estadoDriveNota(n: Nota): EstadoDriveItem {
  if ((n.syncedVersion ?? 0) >= n.version && (!(n.drawing || n.media) || Boolean(n.driveMediaFileId))) {
    return "enviado";
  }
  return "pendente";
}

export function estadoDriveEquipamento(e: Equipamento): EstadoDriveItem {
  return (e.syncedVersion ?? 0) >= e.version ? "enviado" : "pendente";
}

export function estadoDriveObra(obra: Obra, sincronizando: boolean): EstadoDriveItem {
  if (obra.spreadsheetOnly) return "planilha";
  const temPendenteFoto = obra.photos.some((f) => !f.deletedAt && estadoDriveFoto(f) !== "enviado");
  const temPendenteVideo = obra.accessVideos.some((v) => !v.deletedAt && estadoDriveVideo(v) !== "enviado");
  const temPendenteNota = obra.notes.some((n) => !n.deletedAt && estadoDriveNota(n) !== "enviado");
  const temPendenteEq = obra.appliances.some((e) => !e.deletedAt && estadoDriveEquipamento(e) !== "enviado");
  const temPendenteAnexo = obra.attachments.some((a) => !a.deletedAt && !a.fileId);
  const jsonOk = Boolean(obra.driveJobJsonId) && (obra.syncedVersion ?? 0) >= obra.version;
  if (jsonOk && !temPendenteFoto && !temPendenteVideo && !temPendenteNota && !temPendenteEq && !temPendenteAnexo) {
    return "enviado";
  }
  return sincronizando ? "enviando" : "pendente";
}

/** Indicador discreto de sincronização com o Google Drive (inclui nuvem pontilhada para obras só da planilha). */
export function SeloDrive({ estado, t, emMiniatura }: {
  estado: EstadoDriveItem;
  t: (k: string) => string;
  emMiniatura?: boolean;
}) {
  const rotulo =
    estado === "planilha"
      ? t("drive.status_planilha")
      : estado === "enviado"
        ? t("drive.status_enviado")
        : estado === "enviando"
          ? t("drive.status_enviando")
          : t("drive.status_pendente");
  const cor =
    estado === "planilha"
      ? emMiniatura ? "text-slate-300" : "text-slate-500 dark:text-slate-400"
      : estado === "enviado"
        ? emMiniatura ? "text-emerald-400" : "text-emerald-600 dark:text-emerald-400"
        : estado === "enviando"
          ? emMiniatura ? "text-sky-300" : "text-[var(--color-primary)]"
          : emMiniatura ? "text-amber-300" : "text-amber-600 dark:text-amber-400";
  const pathSvg =
    estado === "enviado"
      ? "M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 10.91 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96zM10.71 16.29c-.39.39-1.02.39-1.41 0L7.2 14.2a.9959.9959 0 0 1 0-1.41c.39-.39 1.02-.39 1.41 0L10 14.18l4.48-4.48c.39-.39 1.02-.39 1.41 0 .39.39.39 1.02 0 1.41l-5.18 5.18z"
      : estado === "enviando"
        ? "M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 10.91 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96zM14 13v4h-4v-4H7l4.65-4.65c.2-.2.51-.2.71 0L17 13h-3z"
        : "M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 10.91 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96zM19 18H6c-2.21 0-4-1.79-4-4s1.79-4 4-4h.71C7.37 7.69 9.48 6 12 6c3.04 0 5.5 2.46 5.5 5.5v.5H19c1.66 0 3 1.34 3 3s-1.34 3-3 3z";

  return (
    <span
      title={rotulo}
      aria-label={rotulo}
      className={`inline-flex shrink-0 items-center justify-center ${
        emMiniatura ? "rounded-md bg-black/60 px-1.5 py-1 backdrop-blur-[1px]" : ""
      } ${cor}`}
    >
      {estado === "planilha" ? (
        <svg
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="1.9"
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeDasharray="2.4 2.2"
          className="h-4 w-4"
          aria-hidden="true"
        >
          <path d="M17.5 19H7a5 5 0 0 1-.4-9.98A6 6 0 0 1 18.2 10.2 4.5 4.5 0 0 1 17.5 19Z" />
        </svg>
      ) : (
        <svg
          viewBox="0 0 24 24"
          fill="currentColor"
          className={`h-4 w-4 ${estado === "enviando" ? "animate-pulse" : ""}`}
          aria-hidden="true"
        >
          <path d={pathSvg} />
        </svg>
      )}
    </span>
  );
}
