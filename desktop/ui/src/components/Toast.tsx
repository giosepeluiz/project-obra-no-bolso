import { useEffect, useState } from "react";
import { IcoAviso, IcoCertoCheio, IcoErro, IcoFechar, IcoInfo } from "../icons";

export type TipoToast = "sucesso" | "info" | "aviso" | "erro";

export interface ItemToast {
  id: string;
  mensagem: string;
  tipo: TipoToast;
  duracaoMs: number;
  /** Botão opcional no aviso (ex.: "Ver atualização"); fecha o aviso ao clicar. */
  acao?: { rotulo: string; aoClicar: () => void };
}

const DURACAO_PADRAO_MS = 4500;
const LIMITE_TOASTS = 3;

let listaAtual: ItemToast[] = [];
const ouvintes = new Set<() => void>();

function emitir() {
  for (const fn of ouvintes) fn();
}

export function notificar(
  mensagem: string,
  tipo: TipoToast = "info",
  duracaoMs = DURACAO_PADRAO_MS,
  acao?: ItemToast["acao"],
): string {
  const texto = mensagem.trim();
  if (!texto) return "";
  const id = `toast-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
  listaAtual = [...listaAtual.slice(-(LIMITE_TOASTS - 1)), { id, mensagem: texto, tipo, duracaoMs, acao }];
  emitir();
  return id;
}

export const notificarSucesso = (mensagem: string, duracaoMs = DURACAO_PADRAO_MS) =>
  notificar(mensagem, "sucesso", duracaoMs);
export const notificarInfo = (mensagem: string, duracaoMs = DURACAO_PADRAO_MS) =>
  notificar(mensagem, "info", duracaoMs);
export const notificarAviso = (mensagem: string, duracaoMs = 6000) =>
  notificar(mensagem, "aviso", duracaoMs);
export const notificarErro = (mensagem: string, duracaoMs = 6500) =>
  notificar(mensagem, "erro", duracaoMs);

export function fecharToast(id: string) {
  const proxima = listaAtual.filter((t) => t.id !== id);
  if (proxima.length !== listaAtual.length) {
    listaAtual = proxima;
    emitir();
  }
}

export function limparToasts() {
  if (listaAtual.length > 0) {
    listaAtual = [];
    emitir();
  }
}

function obterEstilo(tipo: TipoToast) {
  switch (tipo) {
    case "sucesso":
      return {
        Icone: IcoCertoCheio,
        borda: "border-[var(--status-ok-fg)]/40",
        corIcone: "text-[var(--status-ok-fg)]",
        corBarra: "bg-[var(--status-ok-fg)]",
      };
    case "aviso":
      return {
        Icone: IcoAviso,
        borda: "border-[var(--status-warn-fg)]/45",
        corIcone: "text-[var(--status-warn-fg)]",
        corBarra: "bg-[var(--status-warn-fg)]",
      };
    case "erro":
      return {
        Icone: IcoErro,
        borda: "border-[var(--status-err-fg)]/45",
        corIcone: "text-[var(--status-err-fg)]",
        corBarra: "bg-[var(--status-err-fg)]",
      };
    default:
      return {
        Icone: IcoInfo,
        borda: "border-[var(--color-primary)]/40",
        corIcone: "text-[var(--color-primary)]",
        corBarra: "bg-[var(--color-primary)]",
      };
  }
}

function ToastCartao({ item, fecharLabel }: { item: ItemToast; fecharLabel: string }) {
  const [restanteMs, setRestanteMs] = useState(item.duracaoMs);
  const [pausado, setPausado] = useState(false);

  useEffect(() => {
    setRestanteMs(item.duracaoMs);
  }, [item.id, item.duracaoMs]);

  useEffect(() => {
    if (pausado) return;
    const passoMs = 50;
    const timer = window.setInterval(() => {
      setRestanteMs((atual) => Math.max(0, atual - passoMs));
    }, passoMs);
    return () => window.clearInterval(timer);
  }, [item.id, pausado]);

  useEffect(() => {
    if (restanteMs <= 0) {
      fecharToast(item.id);
    }
  }, [item.id, restanteMs]);

  const { Icone, borda, corIcone, corBarra } = obterEstilo(item.tipo);
  const percentual = Math.max(0, Math.min(100, (restanteMs / Math.max(1, item.duracaoMs)) * 100));
  const segundos = Math.max(1, Math.ceil(restanteMs / 1000));

  return (
    <div
      role="status"
      aria-live={item.tipo === "erro" ? "assertive" : "polite"}
      onMouseEnter={() => setPausado(true)}
      onMouseLeave={() => setPausado(false)}
      className={`pointer-events-auto relative overflow-hidden rounded-xl border bg-[var(--color-surface)] text-[var(--color-foreground)] shadow-lg ${borda}`}
    >
      <div className="flex items-start gap-2.5 px-3.5 py-2.5">
        <Icone className={`mt-0.5 h-4 w-4 shrink-0 ${corIcone}`} aria-hidden="true" />
        <div className="min-w-0 flex-1">
          <p className="text-xs leading-relaxed font-medium break-words">{item.mensagem}</p>
          {item.acao && (
            <button
              type="button"
              onClick={() => {
                item.acao?.aoClicar();
                fecharToast(item.id);
              }}
              className="mt-1.5 cursor-pointer rounded-md bg-[var(--color-primary)] px-2.5 py-1 text-xs font-semibold text-[var(--color-on-primary)] hover:opacity-90"
            >
              {item.acao.rotulo}
            </button>
          )}
        </div>
        <span className="mt-0.5 shrink-0 text-[11px] font-medium tabular-nums text-[var(--color-muted-foreground)]">
          {segundos}s
        </span>
        <button
          type="button"
          aria-label={fecharLabel}
          title={fecharLabel}
          onClick={() => fecharToast(item.id)}
          className="-mr-1 inline-flex h-6 w-6 shrink-0 cursor-pointer items-center justify-center rounded-md text-[var(--color-muted-foreground)] transition-colors hover:bg-[var(--color-surface-muted)] hover:text-[var(--color-foreground)]"
        >
          <IcoFechar className="h-3.5 w-3.5" aria-hidden="true" />
        </button>
      </div>
      <div className="h-1 w-full bg-[var(--color-surface-muted)]">
        <div
          data-testid="toast-progresso"
          className={`h-full transition-[width] duration-75 ease-linear ${corBarra}`}
          style={{ width: `${percentual}%` }}
        />
      </div>
    </div>
  );
}

export function ToastContainer({ fecharLabel }: { fecharLabel: string }) {
  const [itens, setItens] = useState<ItemToast[]>(() => listaAtual);

  useEffect(() => {
    const atualizar = () => setItens(listaAtual);
    ouvintes.add(atualizar);
    atualizar();
    return () => {
      ouvintes.delete(atualizar);
    };
  }, []);

  if (itens.length === 0) return null;

  return (
    <div className="pointer-events-none fixed right-4 bottom-4 z-50 flex w-[min(24rem,calc(100vw-2rem))] flex-col gap-2">
      {itens.map((item) => (
        <ToastCartao key={item.id} item={item} fecharLabel={fecharLabel} />
      ))}
    </div>
  );
}
