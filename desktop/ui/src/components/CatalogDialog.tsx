// Todos os equipamentos da base, com pesquisa e filtros.
import { useState } from "react";
import type { IdiomaApp, ItemCatalogo } from "../types";
import { traduzir } from "../i18n";
import { filtrar, marcasDe } from "./catalogSearch";
import { Modal, campo } from "./ui";

export function CatalogoJanela({ idioma, lista, nomeCategoria, onEscolher, onFechar }: {
  idioma: IdiomaApp;
  lista: ItemCatalogo[];
  nomeCategoria: (id: string) => string;
  onEscolher: (item: ItemCatalogo) => void;
  onFechar: () => void;
}) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [consulta, setConsulta] = useState("");
  const [categoria, setCategoria] = useState("");
  const [marca, setMarca] = useState("");
  const categorias = [...new Set(lista.map((i) => i.category ?? "").filter(Boolean))];
  const daCategoria = lista.filter((i) => !categoria || i.category === categoria);
  const itens = filtrar(daCategoria, consulta).filter((i) => !marca || i.brand === marca);

  return (
    <Modal largo titulo={t("catalogo.titulo")} fechar={t("comum.fechar")} onFechar={onFechar}>
      <div className="flex flex-wrap gap-2">
        <input autoFocus type="search" maxLength={120} aria-label={t("catalogo.pesquisar")} placeholder={t("catalogo.pesquisar")} value={consulta} onChange={(e) => setConsulta(e.target.value)} className={`${campo} min-w-48 flex-1`} />
        <select aria-label={t("catalogo.todas_categorias")} value={categoria} onChange={(e) => { setCategoria(e.target.value); setMarca(""); }} className={campo}>
          <option value="">{t("catalogo.todas_categorias")}</option>
          {categorias.map((c) => (
            <option key={c} value={c}>{nomeCategoria(c)}</option>
          ))}
        </select>
        <select aria-label={t("catalogo.todas_marcas")} value={marca} onChange={(e) => setMarca(e.target.value)} className={campo}>
          <option value="">{t("catalogo.todas_marcas")}</option>
          {marcasDe(daCategoria).map((m) => (
            <option key={m} value={m}>{m}</option>
          ))}
        </select>
      </div>
      <p role="status" className="text-xs text-[var(--color-muted-foreground)]">
        {lista.length === 0 ? t("base.nunca") : itens.length === 0 ? t("catalogo.nada") : t("catalogo.total", { n: itens.length })}
      </p>
      <ul className="h-[50vh] divide-y divide-[var(--color-border)] overflow-auto">
        {itens.map((i) => (
          <li key={`${i.brand}|${i.model}`}>
            <button type="button" onClick={() => onEscolher(i)} className="flex w-full cursor-pointer flex-wrap items-baseline justify-between gap-x-3 px-2 py-2 text-left hover:bg-[var(--color-surface-muted)]">
              <span className="text-sm font-semibold">{`${i.brand} ${i.model}`}</span>
              <span className="text-xs text-[var(--color-muted-foreground)]">
                {[nomeCategoria(i.category ?? ""), i.cutout, i.reference].filter(Boolean).join(" · ")}
              </span>
            </button>
          </li>
        ))}
      </ul>
    </Modal>
  );
}
