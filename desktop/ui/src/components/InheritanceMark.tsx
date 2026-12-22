// Avisos de herança: o que vem do prédio e o que é diferente neste apartamento.
import { IcoDesfazer, IcoPredio } from "../icons";

type Tr = (k: string) => string;

export function DicaHeranca({ texto }: { texto: string }) {
  return (
    <p className="flex items-start gap-2 rounded-lg bg-[var(--color-surface-muted)] px-3 py-2 text-xs text-[var(--color-muted-foreground)]">
      <IcoPredio className="mt-px h-3.5 w-3.5 shrink-0" aria-hidden="true" />
      {texto}
    </p>
  );
}

export function Selo({ destaque, children }: { destaque?: boolean; children: string }) {
  return (
    <span
      className={`inline-flex items-center rounded-md px-1.5 py-0.5 text-[11px] font-semibold ${
        destaque ? "bg-[var(--color-accent-warm)] text-[var(--color-on-accent-warm)]" : "bg-[var(--color-surface-muted)] text-[var(--color-muted-foreground)]"
      }`}
    >
      {children}
    </span>
  );
}

/** "Diferente do prédio" com o botão que volta a seguir o prédio. */
export function MarcaDiferente({ t, de, onVoltar }: { t: Tr; de: string; onVoltar: () => void }) {
  return (
    <span className="flex flex-wrap items-center gap-2">
      <Selo destaque>{t("predio.diferente")}</Selo>
      <button
        type="button"
        aria-label={`${t("predio.voltar_igual")}: ${de}`}
        onClick={onVoltar}
        className="inline-flex cursor-pointer items-center gap-1 rounded-md px-1.5 py-1 text-xs font-semibold text-[var(--color-primary)] hover:bg-[var(--color-surface-muted)]"
      >
        <IcoDesfazer className="h-3.5 w-3.5" aria-hidden="true" />
        {t("predio.voltar_igual")}
      </button>
    </span>
  );
}
