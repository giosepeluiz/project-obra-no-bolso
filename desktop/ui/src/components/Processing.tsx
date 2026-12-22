import { useEffect, useState } from "react";
import { IcoCarregando } from "../icons";

/**
 * Camada de "processando" para downloads e exportações: desfoca a tela e mostra um
 * carregando até a tarefa terminar. Ela sai antes do toast aparecer, então a tela
 * volta ao normal junto com o aviso de que terminou (ou do erro).
 */
let mensagemAtual: string | null = null;
let pendentes = 0;
const ouvintes = new Set<(m: string | null) => void>();

function publicar(m: string | null) {
  mensagemAtual = m;
  ouvintes.forEach((f) => f(m));
}

/** Roda a tarefa com a tela bloqueada; tarefas sobrepostas mantêm a camada até a última. */
export async function processando<T>(mensagem: string, tarefa: () => Promise<T>): Promise<T> {
  pendentes += 1;
  publicar(mensagem);
  try {
    return await tarefa();
  } finally {
    pendentes -= 1;
    if (pendentes === 0) publicar(null);
  }
}

export function CamadaProcessando() {
  const [mensagem, setMensagem] = useState<string | null>(mensagemAtual);
  useEffect(() => {
    ouvintes.add(setMensagem);
    return () => {
      ouvintes.delete(setMensagem);
    };
  }, []);
  if (!mensagem) return null;
  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-[var(--color-background)]/30 backdrop-blur-sm"
      role="alertdialog"
      aria-modal="true"
      aria-busy="true"
      aria-live="assertive"
      data-testid="camada-processando"
    >
      <div className="flex items-center gap-3 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] px-5 py-4 shadow-xl">
        <IcoCarregando className="h-5 w-5 animate-spin text-[var(--color-primary)]" aria-hidden="true" />
        <span className="text-sm font-medium text-[var(--color-foreground)]">{mensagem}</span>
      </div>
    </div>
  );
}
