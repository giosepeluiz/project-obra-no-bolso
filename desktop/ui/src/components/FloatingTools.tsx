// Editor em janela inteira com ferramentas flutuantes: serve à nota desenhada e à escrita.
import { useEffect, useRef, useState, type ReactNode } from "react";
import { IcoCerto, IcoFechar, IcoRefazer, IcoDesfazer, type Icone } from "../icons";
import { CORES } from "../data/drawing";
import { BotaoIcone, botaoPrimario } from "./ui";

export interface BotaoDock {
  id: string;
  rotulo: string;
  conteudo: ReactNode;
  ativo?: boolean;
  /** Sem painel, o clique age logo; com painel, ele abre por cima do botão. */
  agir?: () => void;
  painel?: (fechar: () => void) => ReactNode;
  separar?: boolean;
}

export function EditorCheio({ rotulo, rotuloSalvar, titulo, dicaTitulo, onTitulo, onFechar, onSalvar, podeSalvar, onDesfazer, onRefazer, extra, botoes, apagado, t, children }: {
  rotulo: string;
  rotuloSalvar?: string;
  titulo?: string;
  dicaTitulo?: string;
  onTitulo?: (v: string) => void;
  onFechar: () => void;
  onSalvar: () => void;
  podeSalvar: boolean;
  onDesfazer?: () => void;
  onRefazer?: () => void;
  extra?: ReactNode;
  botoes: BotaoDock[];
  /** Enquanto se desenha, as ferramentas saem da frente. */
  apagado?: boolean;
  t: (k: string) => string;
  children: ReactNode;
}) {
  const [aberto, setAberto] = useState<string | null>(null);
  const dock = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!aberto) return;
    const fora = (e: PointerEvent) => !dock.current?.contains(e.target as Node) && setAberto(null);
    document.addEventListener("pointerdown", fora);
    return () => document.removeEventListener("pointerdown", fora);
  }, [aberto]);
  useEffect(() => {
    const tecla = (e: KeyboardEvent) => {
      if (e.key !== "Escape" || (e.target as HTMLElement | null)?.dataset?.escape) return;
      if (aberto) setAberto(null);
      else if (document.querySelectorAll('[role="dialog"]').length <= 1) onFechar();
    };
    // Na captura: decide antes de uma janela por cima se fechar com a mesma tecla.
    window.addEventListener("keydown", tecla, true);
    return () => window.removeEventListener("keydown", tecla, true);
  });
  const some = apagado ? "pointer-events-none opacity-25" : "";
  const caixa = "pointer-events-auto rounded-2xl border border-[var(--color-border)] bg-[var(--color-surface)] shadow-lg";
  return (
    <div role="dialog" aria-modal="true" aria-label={rotulo} className="visor fixed inset-0 z-50 flex flex-col bg-[var(--color-surface-muted)]">
      {children}
      <div className={`pointer-events-none absolute inset-x-3 top-3 z-10 flex items-start justify-between gap-3 transition-opacity duration-150 ${some}`}>
        <div className={`${caixa} flex min-w-0 items-center gap-1 p-1`}>
          <BotaoIcone rotulo={t("comum.fechar")} icone={IcoFechar} onClick={onFechar} />
          {onTitulo && (
            <input
              aria-label={dicaTitulo}
              placeholder={dicaTitulo}
              value={titulo}
              maxLength={120}
              onChange={(e) => onTitulo(e.target.value)}
              className="w-64 min-w-0 rounded-lg bg-transparent px-2 py-1.5 text-sm font-semibold outline-none focus-visible:ring-2 focus-visible:ring-[var(--color-primary)]"
            />
          )}
        </div>
        <div className={`${caixa} flex items-center gap-1 p-1`}>
          {extra}
          <button type="button" aria-label={t("desenho.desfazer")} title={t("desenho.desfazer")} disabled={!onDesfazer} onClick={onDesfazer} className={botaoDock}><IcoDesfazer className="h-5 w-5" /></button>
          <button type="button" aria-label={t("desenho.refazer")} title={t("desenho.refazer")} disabled={!onRefazer} onClick={onRefazer} className={botaoDock}><IcoRefazer className="h-5 w-5" /></button>
          <button type="button" disabled={!podeSalvar} onClick={onSalvar} className={`${botaoPrimario} disabled:opacity-50`}>
            <IcoCerto className="h-4 w-4" />
            {rotuloSalvar ?? t("comum.salvar")}
          </button>
        </div>
      </div>
      <div ref={dock} className={`pointer-events-none absolute inset-x-3 bottom-4 z-10 flex flex-col items-center gap-2 transition-opacity duration-150 ${some}`}>
        {botoes.map((b) => aberto === b.id && b.painel && (
          <div key={b.id} role="group" aria-label={b.rotulo} className={`${caixa} painel-dock max-h-[60vh] max-w-full overflow-y-auto p-3`}>
            {b.painel(() => setAberto(null))}
          </div>
        ))}
        <div role="toolbar" aria-label={t("desenho.ferramenta")} className={`${caixa} flex flex-wrap items-center justify-center gap-1 p-1.5`}>
          {botoes.map((b) => (
            <span key={b.id} className="flex items-center gap-1">
              {b.separar && <span className="mx-1 h-6 w-px bg-[var(--color-border)]" />}
              <button
                type="button"
                aria-label={b.rotulo}
                title={b.rotulo}
                aria-pressed={b.painel ? undefined : Boolean(b.ativo)}
                aria-expanded={b.painel ? aberto === b.id : undefined}
                // O texto selecionado não perde a seleção ao clicar na ferramenta.
                onMouseDown={(e) => e.preventDefault()}
                onClick={() => {
                  b.agir?.();
                  setAberto(b.painel && aberto !== b.id ? b.id : null);
                }}
                className={`${botaoDock} ${b.ativo ? "bg-[var(--color-primary)] text-[var(--color-on-primary)] hover:bg-[var(--color-primary)]" : ""}`}
              >
                {b.conteudo}
              </button>
            </span>
          ))}
        </div>
      </div>
    </div>
  );
}

const botaoDock = "flex h-11 min-w-11 cursor-pointer items-center justify-center gap-1.5 rounded-xl px-2 hover:bg-[var(--color-surface-muted)] disabled:cursor-default disabled:opacity-35 focus-visible:outline-2 focus-visible:outline-[var(--color-primary)]";

/** Opções com ícone (ou amostra) e nome. */
export function GradeOpcoes<T extends string>({ opcoes, valor, onEscolher, colunas = 5 }: {
  opcoes: { valor: T; nome: string; icone?: Icone; amostra?: ReactNode }[];
  valor?: T;
  onEscolher: (v: T) => void;
  colunas?: number;
}) {
  return (
    <div className="grid gap-1" style={{ gridTemplateColumns: `repeat(${colunas}, minmax(5.5rem, 1fr))` }}>
      {opcoes.map((o) => (
        <button
          key={o.valor}
          type="button"
          aria-pressed={o.valor === valor}
          onMouseDown={(e) => e.preventDefault()}
          onClick={() => onEscolher(o.valor)}
          className={`flex cursor-pointer flex-col items-center gap-1 rounded-xl px-2 py-2 text-center text-[11px] font-medium hover:bg-[var(--color-surface-muted)] ${o.valor === valor ? "bg-[var(--status-info-bg)] text-[var(--color-primary)]" : ""}`}
        >
          {o.icone ? <o.icone className="h-6 w-6" /> : o.amostra}
          {o.nome}
        </button>
      ))}
    </div>
  );
}

export const Bolinha = ({ cor, grande }: { cor: string; grande?: boolean }) => (
  <span className={`block rounded-full border border-[var(--color-muted-foreground)] ${grande ? "h-8 w-8" : "h-5 w-5"}`} style={{ backgroundColor: cor }} />
);

export function Paleta({ valor, onEscolher, t, livre }: { valor?: string; onEscolher: (cor: string) => void; t: (k: string) => string; livre?: boolean }) {
  return (
    <div className="flex flex-col gap-2">
      <div className="grid grid-cols-[repeat(12,2.25rem)] gap-1.5 max-sm:grid-cols-[repeat(6,2.25rem)]">
        {CORES.map(([nome, cor]) => (
          <button
            key={cor}
            type="button"
            aria-label={t(`desenho.cor_${nome}`)}
            title={t(`desenho.cor_${nome}`)}
            aria-pressed={cor === valor}
            onMouseDown={(e) => e.preventDefault()}
            onClick={() => onEscolher(cor)}
            className={`cursor-pointer rounded-full p-0.5 ${cor === valor ? "ring-2 ring-[var(--color-primary)]" : ""}`}
          >
            <Bolinha cor={cor} grande />
          </button>
        ))}
      </div>
      {livre && (
        <label className="flex items-center gap-2 text-xs font-medium">
          <input type="color" value={valor ?? "#15191E"} onChange={(e) => onEscolher(e.target.value.toUpperCase())} className="h-7 w-10 cursor-pointer" />
          {t("desenho.outra_cor")}
        </label>
      )}
    </div>
  );
}
