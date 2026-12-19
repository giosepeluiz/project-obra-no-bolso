// Obras arquivadas: ficam 15 dias antes de irem para a Lixeira.
import { useState } from "react";
import { Archive, ArchiveRestore } from "lucide-react";
import type { IdiomaApp, Obra } from "../types";
import { traduzir } from "../i18n";
import { diasAteLixeira } from "../lifecycle";
import { Confirmar } from "./ConfirmDialog";
import { Vazio, cartao, type Pedido } from "./ui";

export function ArquivoView({ obras, idioma, diasNaLista, onDesarquivar }: { obras: Obra[]; idioma: IdiomaApp; diasNaLista: number | null; onDesarquivar: (id: string) => Promise<void> }) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  return (
    <div className="flex h-full flex-col gap-3 overflow-y-auto p-6">
      <h1 className="text-2xl font-bold">{t("nav.arquivo")}</h1>
      <p className="text-sm text-[var(--color-muted-foreground)]">{t("arquivo.explicacao")}</p>
      {obras.length === 0 ? (
        <Vazio icone={Archive} texto={t("arquivo.vazio")} />
      ) : (
        <ul className="space-y-2">
          {obras.map((o) => (
            <li key={o.id} className={`${cartao} flex items-center justify-between gap-3`}>
              <div className="min-w-0">
                <p className="truncate text-sm font-semibold">{o.details.name.value}</p>
                <p className="text-xs text-[var(--color-muted-foreground)]">{t("arquivo.vai_para_lixeira", { n: diasAteLixeira(o, diasNaLista) })}</p>
              </div>
              <button
                type="button"
                onClick={() => setPedido({ pergunta: t("arquivo.confirmar", { nome: o.details.name.value }), agir: () => onDesarquivar(o.id) })}
                className="inline-flex shrink-0 cursor-pointer items-center gap-1.5 rounded-lg border border-[var(--color-border)] px-3 py-2 text-xs font-semibold hover:bg-[var(--color-surface-muted)]"
              >
                <ArchiveRestore className="h-4 w-4" aria-hidden="true" />
                {t("arquivo.desarquivar")}
              </button>
            </li>
          ))}
        </ul>
      )}
      <Confirmar pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
