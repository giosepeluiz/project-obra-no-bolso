import { useState } from "react";
import { IcoFechar, IcoGirarEsq, IcoLapis, IcoLixo, IcoMais } from "../icons";
import type { CategoriaEquipamento, IdiomaApp } from "../types";
import { traduzir } from "../i18n";

interface Props {
  aberto: boolean;
  idioma: IdiomaApp;
  categorias: Pick<CategoriaEquipamento, "id" | "label" | "group" | "deletedAt">[];
  /** Título e rótulo do campo novo; sem eles, os das categorias de equipamento. */
  titulo?: string;
  rotuloNovo?: string;
  rotuloRestaurar?: string;
  /** Com grupos fixos [valor, nome], o grupo vira lista de escolha. */
  grupos?: [string, string][];
  /** Tipos de resposta, só na criação. */
  tipos?: [string, string][];
  onFechar: () => void;
  onAdicionar: (rotulo: string, grupo: string, tipo?: string) => Promise<void>;
  onEditar: (id: string, rotulo: string, grupo: string) => Promise<void>;
  onExcluir: (id: string) => Promise<void>;
  onRestaurarPadroes: () => Promise<void>;
}

function Selecao({ id, rotulo, valor, opcoes, onMudar }: {
  id?: string;
  rotulo?: string;
  valor: string;
  opcoes: [string, string][];
  onMudar: (v: string) => void;
}) {
  return (
    <select
      id={id}
      aria-label={rotulo}
      value={valor}
      onChange={(e) => onMudar(e.target.value)}
      className="w-full rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
    >
      {opcoes.map(([v, n]) => (
        <option key={v} value={v}>{n}</option>
      ))}
    </select>
  );
}

export function GerenciarCategoriasModal({
  aberto,
  idioma,
  categorias,
  onFechar,
  onAdicionar,
  onEditar,
  onExcluir,
  onRestaurarPadroes,
  titulo,
  rotuloNovo,
  rotuloRestaurar,
  grupos,
  tipos,
}: Props) {
  const [novoTipo, setNovoTipo] = useState("simNao");
  const [novoRotulo, setNovoRotulo] = useState("");
  const [novoGrupo, setNovoGrupo] = useState(grupos ? grupos[0][0] : "Cozinha");
  const [editandoId, setEditandoId] = useState<string | null>(null);
  const [editRotulo, setEditRotulo] = useState("");
  const [editGrupo, setEditGrupo] = useState("");
  const [confirmandoExcluirId, setConfirmandoExcluirId] = useState<string | null>(null);
  const [ocupado, setOcupado] = useState(false);

  if (!aberto) return null;
  const t = (k: string) => traduzir(idioma, k);
  const ativas = categorias.filter((c) => !c.deletedAt);

  async function adicionar() {
    if (!novoRotulo.trim()) return;
    setOcupado(true);
    try {
      await onAdicionar(novoRotulo.trim(), novoGrupo.trim() || "Outros", tipos ? novoTipo : undefined);
      setNovoRotulo("");
    } finally {
      setOcupado(false);
    }
  }

  async function salvarEdicao() {
    if (!editandoId || !editRotulo.trim()) return;
    setOcupado(true);
    try {
      await onEditar(editandoId, editRotulo.trim(), editGrupo.trim() || "Outros");
      setEditandoId(null);
    } finally {
      setOcupado(false);
    }
  }

  async function confirmarExclusao(id: string) {
    setOcupado(true);
    try {
      await onExcluir(id);
      setConfirmandoExcluirId(null);
    } finally {
      setOcupado(false);
    }
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="titulo-gerenciar-cats"
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
    >
      <div className="flex max-h-[85vh] w-full max-w-2xl flex-col rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] shadow-xl">
        <div className="flex items-center justify-between border-b border-[var(--color-border)] px-5 py-4">
          <h2 id="titulo-gerenciar-cats" className="text-lg font-bold text-[var(--color-foreground)]">
            {titulo ?? t("equipamentos.gerenciar_categorias")}
          </h2>
          <button
            type="button"
            onClick={onFechar}
            aria-label={t("comum.fechar")}
            className="rounded-md p-2 text-[var(--color-muted-foreground)] hover:bg-[var(--color-surface-muted)]"
          >
            <IcoFechar className="h-4 w-4" />
          </button>
        </div>

        <div className="flex-1 space-y-4 overflow-y-auto p-5">
          {/* Nova categoria */}
          <div className="grid grid-cols-1 gap-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)] p-3 sm:grid-cols-12">
            <div className="sm:col-span-5">
              <label htmlFor="nova-cat-rotulo" className="mb-1 block text-xs font-medium text-[var(--color-muted-foreground)]">
                {rotuloNovo ?? t("equipamentos.nova_categoria")}
              </label>
              <input
                id="nova-cat-rotulo"
                type="text"
                value={novoRotulo}
                onChange={(e) => setNovoRotulo(e.target.value)}
                className="w-full rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
              />
            </div>
            <div className="sm:col-span-4">
              <label htmlFor="nova-cat-grupo" className="mb-1 block text-xs font-medium text-[var(--color-muted-foreground)]">
                {t("equipamentos.grupo")}
              </label>
              {grupos ? (
                <Selecao id="nova-cat-grupo" valor={novoGrupo} opcoes={grupos} onMudar={setNovoGrupo} />
              ) : (
                <input
                  id="nova-cat-grupo"
                  type="text"
                  value={novoGrupo}
                  onChange={(e) => setNovoGrupo(e.target.value)}
                  className="w-full rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
                />
              )}
            </div>
            {tipos && (
              <div className="sm:col-span-9">
                <label htmlFor="nova-cat-tipo" className="mb-1 block text-xs font-medium text-[var(--color-muted-foreground)]">
                  {t("itens.tipo_resposta")}
                </label>
                <Selecao id="nova-cat-tipo" valor={novoTipo} opcoes={tipos} onMudar={setNovoTipo} />
              </div>
            )}
            <div className="flex items-end sm:col-span-3">
              <button
                type="button"
                disabled={ocupado || !novoRotulo.trim()}
                onClick={adicionar}
                className="inline-flex w-full items-center justify-center gap-1.5 rounded-md bg-[var(--color-primary)] px-3 py-2 text-sm font-semibold text-[var(--color-on-primary)] disabled:opacity-50"
              >
                <IcoMais className="h-4 w-4" />
                <span>{t("comum.adicionar")}</span>
              </button>
            </div>
          </div>

          {/* Lista completa (editável/excluível inclusive padrão de fábrica) */}
          <ul className="divide-y divide-[var(--color-border)] rounded-lg border border-[var(--color-border)]">
            {ativas.map((cat) => (
              <li key={cat.id} className="p-3">
                {editandoId === cat.id ? (
                  <div className="flex flex-wrap items-center gap-2">
                    <input
                      aria-label={t("equipamentos.editar_categoria")}
                      type="text"
                      value={editRotulo}
                      onChange={(e) => setEditRotulo(e.target.value)}
                      className="min-w-[160px] flex-1 rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2.5 py-1.5 text-sm"
                    />
                    {grupos ? (
                      <Selecao rotulo={t("equipamentos.grupo")} valor={editGrupo} opcoes={grupos} onMudar={setEditGrupo} />
                    ) : (
                      <input
                        aria-label={t("equipamentos.grupo")}
                        type="text"
                        value={editGrupo}
                        onChange={(e) => setEditGrupo(e.target.value)}
                        className="min-w-[120px] rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2.5 py-1.5 text-sm"
                      />
                    )}
                    <button
                      type="button"
                      onClick={salvarEdicao}
                      className="rounded bg-[var(--color-primary)] px-3 py-1.5 text-xs font-semibold text-[var(--color-on-primary)]"
                    >
                      {t("comum.salvar")}
                    </button>
                    <button
                      type="button"
                      onClick={() => setEditandoId(null)}
                      className="rounded border border-[var(--color-border)] px-3 py-1.5 text-xs"
                    >
                      {t("comum.cancelar")}
                    </button>
                  </div>
                ) : (
                  <div className="flex items-center justify-between gap-2">
                    <div>
                      <p className="text-sm font-semibold text-[var(--color-foreground)]">
                        {cat.label}
                      </p>
                      <p className="text-xs text-[var(--color-muted-foreground)]">{grupos?.find((g) => g[0] === cat.group)?.[1] ?? cat.group}</p>
                    </div>
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        aria-label={`${t("equipamentos.editar_categoria")}: ${cat.label}`}
                        onClick={() => {
                          setEditandoId(cat.id);
                          setEditRotulo(cat.label);
                          setEditGrupo(cat.group);
                          setConfirmandoExcluirId(null);
                        }}
                        className="rounded border border-[var(--color-border)] p-1.5 text-[var(--color-foreground)] hover:border-[var(--color-primary)]"
                      >
                        <IcoLapis className="h-3.5 w-3.5" />
                      </button>
                      {confirmandoExcluirId === cat.id ? (
                        <div className="flex items-center gap-1">
                          <button
                            type="button"
                            onClick={() => confirmarExclusao(cat.id)}
                            className="rounded bg-[var(--status-err-fg)] px-2.5 py-1 text-xs font-semibold text-white"
                          >
                            {t("comum.confirmar")}
                          </button>
                          <button
                            type="button"
                            onClick={() => setConfirmandoExcluirId(null)}
                            className="rounded border border-[var(--color-border)] px-2 py-1 text-xs"
                          >
                            {t("comum.cancelar")}
                          </button>
                        </div>
                      ) : (
                        <button
                          type="button"
                          aria-label={`${t("equipamentos.excluir_categoria")}: ${cat.label}`}
                          onClick={() => setConfirmandoExcluirId(cat.id)}
                          className="rounded border border-[var(--color-border)] p-1.5 text-[var(--status-err-fg)] hover:border-[var(--status-err-fg)]"
                        >
                          <IcoLixo className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>
                  </div>
                )}
              </li>
            ))}
          </ul>
        </div>

        <div className="flex items-center justify-between border-t border-[var(--color-border)] px-5 py-3">
          <button
            type="button"
            onClick={onRestaurarPadroes}
            className="inline-flex items-center gap-1.5 rounded-md border border-[var(--color-border)] px-3 py-2 text-xs font-medium text-[var(--color-foreground)] hover:border-[var(--color-primary)]"
          >
            <IcoGirarEsq className="h-3.5 w-3.5" />
            <span>{rotuloRestaurar ?? t("equipamentos.restaurar_padroes")}</span>
          </button>
          <button
            type="button"
            onClick={onFechar}
            className="rounded-md bg-[var(--color-primary)] px-4 py-2 text-sm font-semibold text-[var(--color-on-primary)]"
          >
            {t("comum.fechar")}
          </button>
        </div>
      </div>
    </div>
  );
}
