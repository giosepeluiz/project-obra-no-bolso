// Peças de interface usadas em várias telas.
import { useEffect, useState, type ReactNode } from "react";
import { X, type LucideIcon } from "lucide-react";

export const cartao = "rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4";
export const campo =
  "w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm";
export const botaoPrimario =
  "inline-flex cursor-pointer items-center justify-center gap-1.5 rounded-lg bg-[var(--color-primary)] px-3.5 py-2 text-xs font-semibold text-[var(--color-on-primary)] disabled:opacity-50";

/** Botão só com ícone; o rótulo vai para leitores de tela e para a dica do mouse. */
export function BotaoIcone({ rotulo, icone: Icone, onClick, ativo, perigo, disabled }: {
  rotulo: string;
  icone: LucideIcon;
  onClick: () => void;
  ativo?: boolean;
  perigo?: boolean;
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
      className={`inline-flex h-9 w-9 shrink-0 cursor-pointer items-center justify-center rounded-lg border disabled:cursor-default disabled:opacity-40 ${
        ativo
          ? "border-[var(--color-primary)] bg-[var(--status-info-bg)] text-[var(--color-primary)]"
          : "border-transparent hover:bg-[var(--color-surface-muted)]"
      } ${perigo ? "text-[var(--status-err-fg)]" : ""}`}
    >
      <Icone className="h-[18px] w-[18px]" aria-hidden="true" />
    </button>
  );
}

export function Vazio({ icone: Icone, texto }: { icone: LucideIcon; texto: string }) {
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
          <BotaoIcone rotulo={fechar} icone={X} onClick={onFechar} />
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
export function DuplaConfirmacao({ pedido, t, onFechar }: {
  pedido: Pedido | null;
  t: (k: string) => string;
  onFechar: () => void;
}) {
  const [segunda, setSegunda] = useState(false);
  useEffect(() => setSegunda(false), [pedido]);
  if (!pedido) return null;
  return (
    <Modal titulo={t("comum.confirmar")} fechar={t("comum.fechar")} onFechar={onFechar}>
      <p className="text-sm">{segunda ? t("comum.dupla_confirmacao") : pedido.pergunta}</p>
      <div className="flex justify-end gap-2">
        <button type="button" autoFocus onClick={onFechar} className="cursor-pointer rounded-lg border border-[var(--color-border)] px-3.5 py-2 text-xs font-semibold">
          {t("comum.cancelar")}
        </button>
        <button
          type="button"
          onClick={() => {
            if (!segunda) return setSegunda(true);
            void pedido.agir();
            onFechar();
          }}
          className="cursor-pointer rounded-lg bg-[var(--status-err-fg)] px-3.5 py-2 text-xs font-semibold text-[var(--color-surface)]"
        >
          {t("comum.confirmar")}
        </button>
      </div>
    </Modal>
  );
}

export function Interruptor({ rotulo, ligado, onMudar, extra }: {
  rotulo: string;
  ligado: boolean;
  onMudar: (v: boolean) => void;
  extra?: ReactNode;
}) {
  return (
    // A linha toda liga e desliga; o botão continua a ser o controle para o teclado.
    <div onClick={() => onMudar(!ligado)} className="-mx-2 flex cursor-pointer flex-wrap items-center justify-between gap-2 rounded-lg px-2 py-1.5 hover:bg-[var(--color-surface-muted)]">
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
          className={`absolute top-0.5 h-[18px] w-[18px] rounded-full transition-all ${
            ligado ? "left-[22px] bg-[var(--color-on-primary)]" : "left-0.5 bg-[var(--color-muted-foreground)]"
          }`}
        />
      </button>
    </div>
  );
}

/** Botão principal do canto superior, com um pequeno menu de opções. */
export function MenuAcao({ rotulo, icone: Icone, itens }: {
  rotulo: string;
  icone: LucideIcon;
  itens: { rotulo: string; icone: LucideIcon; agir: () => void }[];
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
      <button type="button" aria-haspopup="menu" aria-expanded={aberto} onClick={() => setAberto((v) => !v)} className={`relative z-20 ${botaoPrimario}`}>
        <Icone className="h-4 w-4" aria-hidden="true" />
        {rotulo}
      </button>
      {aberto && (
        <>
          <div className="fixed inset-0 z-10" onClick={() => setAberto(false)} />
          <ul role="menu" className="absolute top-full right-0 z-30 mt-1 w-52 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-1.5 shadow-lg">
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
export function Abas({ nome, itens, ativo, onIr }: {
  nome: string;
  itens: { id: string; rotulo: string; icone: LucideIcon; selo?: number }[];
  ativo: string;
  onIr: (id: string) => void;
}) {
  return (
    <div role="tablist" aria-label={nome} className="flex shrink-0 gap-1 overflow-x-auto border-b border-[var(--color-border)] bg-[var(--color-surface)] px-3">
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
  );
}
