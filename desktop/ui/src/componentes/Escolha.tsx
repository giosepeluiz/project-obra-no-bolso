// Lista suspensa com desenho em cada opção.
import { useEffect, useRef, useState, type ReactNode } from "react";
import { ChevronDown } from "lucide-react";

export function Escolha<T extends string | number>({ rotulo, valor, opcoes, onEscolher, botao }: {
  rotulo: string;
  valor: T;
  opcoes: { valor: T; nome: string; amostra: ReactNode }[];
  onEscolher: (v: T) => void;
  botao: ReactNode;
}) {
  const [aberta, setAberta] = useState(false);
  const caixa = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!aberta) return;
    const fora = (e: PointerEvent) => !caixa.current?.contains(e.target as Node) && setAberta(false);
    document.addEventListener("pointerdown", fora);
    return () => document.removeEventListener("pointerdown", fora);
  }, [aberta]);

  return (
    <div ref={caixa} className="relative" onKeyDown={(e) => e.key === "Escape" && aberta && (e.stopPropagation(), setAberta(false))}>
      <button
        type="button"
        aria-haspopup="listbox"
        aria-expanded={aberta}
        aria-label={rotulo}
        title={rotulo}
        onClick={() => setAberta((v) => !v)}
        className="inline-flex cursor-pointer items-center gap-1.5 rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2.5 py-1.5 text-xs font-semibold"
      >
        {botao}
        <ChevronDown className="h-3 w-3" aria-hidden="true" />
      </button>
      {aberta && (
        <ul role="listbox" aria-label={rotulo} className="absolute left-0 top-full z-20 mt-1 min-w-44 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] p-1 shadow-lg">
          {opcoes.map((o) => (
            <li key={o.valor}>
              <button
                type="button"
                role="option"
                aria-selected={o.valor === valor}
                onClick={() => {
                  onEscolher(o.valor);
                  setAberta(false);
                }}
                className={`flex w-full cursor-pointer items-center gap-2 rounded px-2 py-1.5 text-left text-xs hover:bg-[var(--color-surface-muted)] ${o.valor === valor ? "font-bold" : ""}`}
              >
                {o.amostra}
                <span>{o.nome}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
