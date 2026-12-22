// Botões de filtrar, agrupar, ordenar e selecionar das listas de obras (lista principal e Arquivo).
import { type ReactNode, useEffect, useRef, useState } from "react";
import { IcoCamadas, IcoCerto, IcoFiltrar, IcoListaCerta, IcoOrdenar } from "../icons";
import type { AgrupamentoLista, FiltroLista, OrdemLista } from "../data/jobList";
import { BotaoIcone } from "./ui";

type Traduzir = (k: string) => string;

export function opcoesFiltro(t: Traduzir): [FiltroLista, string][] {
  return [
    ["todas", t("lista.filtro_todas")],
    ["hoje", t("lista.agenda_hoje")],
    ["futuras", t("lista.filtro_futuras")],
    ["planilha", t("lista.filtro_planilha")],
    ["prepared", t("lista.filtro_preparada")],
    ["in_progress", t("lista.filtro_em_obra")],
    ["completed", t("lista.filtro_concluida")],
    ["building", t("lista.filtro_predio")],
  ];
}

export function opcoesAgrupar(t: Traduzir): [AgrupamentoLista, string][] {
  return [
    ["data", t("lista.agrupar_data")],
    ["estado", t("lista.agrupar_estado")],
    ["nenhum", t("lista.agrupar_nenhum")],
  ];
}

export function opcoesOrdenar(t: Traduzir): [OrdemLista, string][] {
  return [
    ["data_asc", t("lista.ordenar_data_asc")],
    ["data_desc", t("lista.ordenar_data_desc")],
    ["nome_asc", t("lista.ordenar_nome_asc")],
    ["nome_desc", t("lista.ordenar_nome_desc")],
    ["recente", t("lista.ordenar_recente")],
  ];
}

export function ControlesLista({
  t,
  filtro,
  onFiltro,
  agrupamento,
  onAgrupamento,
  ordem,
  onOrdem,
  modoSelecao,
  onAlternarSelecao,
  extra,
}: {
  t: Traduzir;
  filtro: FiltroLista;
  onFiltro: (f: FiltroLista) => void;
  agrupamento: AgrupamentoLista;
  onAgrupamento: (a: AgrupamentoLista) => void;
  ordem: OrdemLista;
  onOrdem: (o: OrdemLista) => void;
  modoSelecao: boolean;
  onAlternarSelecao: () => void;
  /** Botões extras ao lado (ex.: sincronizar). */
  extra?: ReactNode;
}) {
  const [menu, setMenu] = useState<"filtro" | "agrupar" | "ordenar" | null>(null);
  const ref = useRef<HTMLDivElement>(null);

  // Fecha o menu ao clicar fora ou com Esc.
  useEffect(() => {
    if (!menu) return;
    const aoClicarFora = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setMenu(null);
    };
    const aoTeclar = (e: KeyboardEvent) => {
      if (e.key === "Escape") setMenu(null);
    };
    document.addEventListener("mousedown", aoClicarFora);
    window.addEventListener("keydown", aoTeclar);
    return () => {
      document.removeEventListener("mousedown", aoClicarFora);
      window.removeEventListener("keydown", aoTeclar);
    };
  }, [menu]);

  const opcoes =
    menu === "filtro"
      ? opcoesFiltro(t).map(([id, rot]) => ({ id, rot, sel: filtro === id, escolher: () => onFiltro(id) }))
      : menu === "agrupar"
        ? opcoesAgrupar(t).map(([id, rot]) => ({ id, rot, sel: agrupamento === id, escolher: () => onAgrupamento(id) }))
        : opcoesOrdenar(t).map(([id, rot]) => ({ id, rot, sel: ordem === id, escolher: () => onOrdem(id) }));

  return (
    <div ref={ref} className="relative">
      <div className="flex items-center justify-between gap-1.5">
        <div className="flex items-center gap-1.5">
          {(
            [
              ["filtro", t("lista.filtrar"), IcoFiltrar, filtro !== "todas"],
              ["agrupar", t("lista.agrupar"), IcoCamadas, agrupamento !== "data"],
              ["ordenar", t("lista.ordenar"), IcoOrdenar, ordem !== "data_asc"],
            ] as const
          ).map(([id, rotulo, Icone, alterado]) => (
            <BotaoIcone
              key={id}
              rotulo={rotulo}
              icone={Icone}
              contorno
              ativo={menu === id || alterado}
              onClick={() => setMenu((atual) => (atual === id ? null : id))}
            />
          ))}
          {extra}
        </div>
        <BotaoIcone
          rotulo={t("galeria.selecionar")}
          icone={IcoListaCerta}
          contorno
          ativo={modoSelecao}
          onClick={() => {
            onAlternarSelecao();
            setMenu(null);
          }}
        />
      </div>

      {menu && (
        <div
          role="menu"
          aria-label={menu === "filtro" ? t("lista.filtrar") : menu === "agrupar" ? t("lista.agrupar") : t("lista.ordenar")}
          className="absolute right-0 left-0 z-30 mt-1.5 max-h-64 overflow-y-auto rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] p-1 shadow-xl"
        >
          {opcoes.map((op) => (
            <button
              key={op.id}
              type="button"
              role="menuitemradio"
              aria-checked={op.sel}
              onClick={() => {
                op.escolher();
                setMenu(null);
              }}
              className={`flex w-full cursor-pointer items-center justify-between gap-2 rounded-md px-2.5 py-1.5 text-left text-xs transition-colors ${
                op.sel
                  ? "bg-[var(--status-info-bg)] font-semibold text-[var(--color-primary)]"
                  : "text-[var(--color-foreground)] hover:bg-[var(--color-surface-muted)]"
              }`}
            >
              <span className="truncate">{op.rot}</span>
              {op.sel && <IcoCerto className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
