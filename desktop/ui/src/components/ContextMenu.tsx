import { useEffect } from "react";
import type { LucideIcon } from "lucide-react";

export interface ItemMenuContexto {
  rotulo: string;
  icone: LucideIcon;
  agir: () => void | Promise<unknown>;
  perigo?: boolean;
}

export interface EstadoMenuContexto {
  x: number;
  y: number;
  itens: ItemMenuContexto[];
}

/** Menu de contexto personalizado para clique direito no Desktop. */
export function MenuContexto({ estado, onFechar }: {
  estado: EstadoMenuContexto | null;
  onFechar: () => void;
}) {
  useEffect(() => {
    if (!estado) return;
    const fechar = () => onFechar();
    const tecla = (e: KeyboardEvent) => {
      if (e.key === "Escape") onFechar();
    };
    window.addEventListener("click", fechar);
    window.addEventListener("keydown", tecla);
    window.addEventListener("blur", fechar);
    return () => {
      window.removeEventListener("click", fechar);
      window.removeEventListener("keydown", tecla);
      window.removeEventListener("blur", fechar);
    };
  }, [estado, onFechar]);

  if (!estado) return null;
  const left = Math.max(8, Math.min(estado.x, (window.innerWidth || 1024) - 220));
  const top = Math.max(8, Math.min(estado.y, (window.innerHeight || 768) - estado.itens.length * 40 - 16));

  return (
    <div
      role="menu"
      aria-label="Ações"
      style={{ left, top }}
      onClick={(e) => e.stopPropagation()}
      className="fixed z-50 min-w-48 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] py-1 shadow-xl"
    >
      {estado.itens.map((item) => (
        <button
          key={item.rotulo}
          type="button"
          role="menuitem"
          onClick={() => {
            onFechar();
            void item.agir();
          }}
          className={`flex w-full cursor-pointer items-center gap-2.5 px-3 py-2 text-left text-sm transition-colors hover:bg-[var(--color-surface-muted)] focus-visible:bg-[var(--color-surface-muted)] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[var(--color-primary)] ${
            item.perigo ? "text-[var(--status-err-fg)]" : "text-[var(--color-foreground)]"
          }`}
        >
          <item.icone className="h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{item.rotulo}</span>
        </button>
      ))}
    </div>
  );
}
