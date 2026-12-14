// Espaço ocupado pelo app neste computador.
import { useEffect, useState } from "react";
import { HardDrive } from "lucide-react";
import type { IdiomaApp } from "../tipos";
import type { UsoDisco as Uso } from "../api/tauri";
import { traduzir } from "../i18n";
import { tamanhoLegivel } from "../ciclo";

export function UsoDisco({ idioma, medir }: { idioma: IdiomaApp; medir: () => Promise<Uso> }) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [uso, setUso] = useState<Uso | null>(null);
  useEffect(() => {
    void medir().then(setUso, () => {});
  }, []);
  if (!uso) return null;
  const percentagem = uso.discoTotal ? (uso.total / uso.discoTotal) * 100 : 0;
  return (
    <div className="space-y-2 rounded-xl border border-[var(--color-border)] p-4">
      <h3 className="flex items-center gap-2 text-sm font-bold">
        <HardDrive className="h-4 w-4" aria-hidden="true" />
        {t("espaco.titulo")}
      </h3>
      <p className="text-sm">{t("espaco.neste_pc", { espaco: tamanhoLegivel(uso.total) })}</p>
      <div role="progressbar" aria-label={t("espaco.titulo")} aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(percentagem)} className="h-3 overflow-hidden rounded-full bg-[var(--color-surface-muted)]">
        {/* Largura mínima para o pouco espaço continuar visível. */}
        <div className="h-full rounded-full bg-[var(--color-primary)]" style={{ width: `${uso.total ? Math.max(percentagem, 1) : 0}%` }} />
      </div>
      <p className="text-xs text-[var(--color-muted-foreground)]">
        {t("espaco.midia", { espaco: tamanhoLegivel(uso.midia) })}
        {uso.discoTotal > 0 && ` · ${t("espaco.livre", { livre: tamanhoLegivel(uso.discoLivre), total: tamanhoLegivel(uso.discoTotal) })}`}
      </p>
    </div>
  );
}
