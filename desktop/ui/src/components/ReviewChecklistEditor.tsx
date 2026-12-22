// Editor do checklist de conferência: renomear, ocultar, reordenar e adicionar itens.
import { useState } from "react";
import { IcoBaixo, IcoCima, IcoGirarEsq, IcoLixo, IcoMais, IcoOlho, IcoOlhoNao } from "../icons";
import type { IdiomaApp, ItemConferenciaConfig } from "../types";
import { traduzir } from "../i18n";
import { itensConferenciaPadrao, tituloGrupoConferencia } from "../reviewItems";
import { BotaoIcone, DuplaConfirmacao, Modal, botaoPrimario, botaoSecundario, campo, type Pedido } from "./ui";

const MAX_ITENS = 120;
const MAX_TEXTO = 120;
const MAX_GRUPO = 60;

const novoId = () => `x_${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`;
/** Mantém a numeração 1..n na ordem atual da lista. */
const renumerar = (lista: ItemConferenciaConfig[]) => lista.map((it, i) => ({ ...it, order: i + 1 }));

export function ChecklistConferenciaEditor({ idioma, itens, onFechar, onSalvar }: {
  idioma: IdiomaApp;
  itens: ItemConferenciaConfig[] | null;
  onFechar: () => void;
  onSalvar: (lista: ItemConferenciaConfig[]) => Promise<void>;
}) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [lista, setLista] = useState<ItemConferenciaConfig[]>(() =>
    renumerar([...(itens && itens.length ? itens : itensConferenciaPadrao())].sort((a, b) => (a.order ?? 0) - (b.order ?? 0)))
  );
  const grupos = [...new Set(lista.map((i) => i.group))];
  const [novoTexto, setNovoTexto] = useState("");
  const [novoGrupo, setNovoGrupo] = useState(grupos[0] ?? "countertop");
  const [grupoLivre, setGrupoLivre] = useState("");
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [salvando, setSalvando] = useState(false);

  const mudar = (id: string, patch: Partial<ItemConferenciaConfig>) =>
    setLista((l) => l.map((i) => (i.id === id ? { ...i, ...patch } : i)));
  const mover = (indice: number, delta: number) =>
    setLista((l) => {
      const destino = indice + delta;
      if (destino < 0 || destino >= l.length) return l;
      const copia = [...l];
      [copia[indice], copia[destino]] = [copia[destino], copia[indice]];
      return renumerar(copia);
    });
  const padrao = (it: ItemConferenciaConfig) => t(it.id === "centro_equipamentos" ? "conferencia.centro_padrao" : `conferencia.${it.id}`);

  function adicionar() {
    const texto = novoTexto.trim().slice(0, MAX_TEXTO);
    const grupo = (grupoLivre.trim() || novoGrupo).slice(0, MAX_GRUPO);
    if (!texto || lista.length >= MAX_ITENS) return;
    setLista((l) => renumerar([...l, { id: novoId(), group: grupo, label: texto, builtIn: false, order: l.length + 1, deletedAt: null }]));
    setNovoTexto("");
    setGrupoLivre("");
  }

  return (
    <Modal largo titulo={t("personalizar.check_titulo_modal")} fechar={t("comum.fechar")} onFechar={onFechar}>
      <ul className="space-y-2">
        {lista.map((it, i) => {
          const oculto = Boolean(it.deletedAt);
          return (
            <li key={it.id} className={`flex flex-wrap items-center gap-2 rounded-lg border border-[var(--color-border)] p-2 ${oculto ? "opacity-60" : ""}`}>
              <div className="min-w-0 flex-1 basis-56">
                <input
                  aria-label={t("personalizar.check_texto_item")}
                  value={it.label}
                  maxLength={MAX_TEXTO}
                  placeholder={it.builtIn ? padrao(it) : t("personalizar.check_texto_item")}
                  onChange={(e) => mudar(it.id, { label: e.target.value })}
                  className={campo}
                />
                <p className="mt-0.5 truncate text-[11px] text-[var(--color-muted-foreground)]">
                  {tituloGrupoConferencia(it.group, t)}
                  {it.builtIn ? ` · ${t("personalizar.check_texto_padrao")}` : ""}
                  {oculto ? ` · ${t("personalizar.check_oculto")}` : ""}
                </p>
              </div>
              <BotaoIcone rotulo={t("personalizar.check_subir")} icone={IcoCima} disabled={i === 0} onClick={() => mover(i, -1)} />
              <BotaoIcone rotulo={t("personalizar.check_descer")} icone={IcoBaixo} disabled={i === lista.length - 1} onClick={() => mover(i, 1)} />
              <BotaoIcone
                rotulo={oculto ? t("personalizar.check_mostrar") : t("personalizar.check_ocultar")}
                icone={oculto ? IcoOlho : IcoOlhoNao}
                onClick={() => mudar(it.id, { deletedAt: oculto ? null : new Date().toISOString() })}
              />
              {!it.builtIn && (
                <BotaoIcone rotulo={t("comum.excluir")} icone={IcoLixo} perigo onClick={() => setLista((l) => renumerar(l.filter((x) => x.id !== it.id)))} />
              )}
            </li>
          );
        })}
      </ul>

      <div className="space-y-2 rounded-lg border border-dashed border-[var(--color-border)] p-3">
        <div className="flex flex-wrap items-end gap-2">
          <div className="min-w-0 flex-1 basis-56">
            <label htmlFor="novo-item-conf" className="mb-1 block text-xs font-semibold">{t("personalizar.check_novo_item")}</label>
            <input id="novo-item-conf" value={novoTexto} maxLength={MAX_TEXTO} onChange={(e) => setNovoTexto(e.target.value)} onKeyDown={(e) => e.key === "Enter" && adicionar()} className={campo} />
          </div>
          <div>
            <label htmlFor="novo-item-grupo" className="mb-1 block text-xs font-semibold">{t("personalizar.check_grupo")}</label>
            <select id="novo-item-grupo" value={novoGrupo} onChange={(e) => setNovoGrupo(e.target.value)} className={`${campo} !w-48`}>
              {grupos.map((g) => (
                <option key={g} value={g}>{tituloGrupoConferencia(g, t)}</option>
              ))}
            </select>
          </div>
          <input aria-label={t("personalizar.check_grupo")} value={grupoLivre} maxLength={MAX_GRUPO} placeholder={`+ ${t("personalizar.check_grupo")}`} onChange={(e) => setGrupoLivre(e.target.value)} className={`${campo} !w-40`} />
          <button type="button" disabled={!novoTexto.trim() || lista.length >= MAX_ITENS} onClick={adicionar} className={botaoSecundario}>
            <IcoMais className="h-4 w-4" aria-hidden="true" />
            {t("personalizar.check_adicionar")}
          </button>
        </div>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2">
        <button
          type="button"
          onClick={() => setPedido({ pergunta: t("personalizar.check_restaurar_confirmar"), agir: () => setLista(renumerar(itensConferenciaPadrao())) })}
          className={botaoSecundario}
        >
          <IcoGirarEsq className="h-4 w-4" aria-hidden="true" />
          {t("personalizar.check_restaurar")}
        </button>
        <div className="flex gap-2">
          <button type="button" onClick={onFechar} className={botaoSecundario}>{t("comum.cancelar")}</button>
          <button
            type="button"
            disabled={salvando}
            onClick={async () => {
              setSalvando(true);
              try {
                await onSalvar(renumerar(lista));
              } finally {
                setSalvando(false);
              }
            }}
            className={botaoPrimario}
          >
            {t("comum.salvar")}
          </button>
        </div>
      </div>
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </Modal>
  );
}
