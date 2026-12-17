import { useEffect, useRef, useState } from "react";
import { RotateCcw, Trash2 } from "lucide-react";
import type { IdiomaApp, IndiceLixeira } from "../types";
import { formatarDataHora, traduzir } from "../i18n";
import { tamanhoLegivel } from "../lifecycle";
import { Confirmar } from "./ConfirmDialog";
import { DuplaConfirmacao, type Pedido } from "./ui";

interface Props {
  lixeira: IndiceLixeira;
  idioma: IdiomaApp;
  onRestaurar: (ids: string[]) => Promise<void>;
  onLimparDefinitivo: (confirmacaoTexto: string) => Promise<void>;
  onApagar: (ids: string[]) => Promise<void>;
  onTamanho: (ids: string[]) => Promise<number>;
}

export function LixeiraView({ lixeira, idioma, onRestaurar, onLimparDefinitivo, onApagar, onTamanho }: Props) {
  const [selecionados, setSelecionados] = useState<string[]>([]);
  const [modalLimpar, setModalLimpar] = useState(false);
  const [textoConfirmacao, setTextoConfirmacao] = useState("");
  const [erro, setErro] = useState<string | null>(null);
  const inputRef = useRef<HTMLInputElement>(null);

  const [restaurar, setRestaurar] = useState<Pedido | null>(null);
  const [apagar, setApagar] = useState<Pedido | null>(null);
  const [tamanhoTotal, setTamanhoTotal] = useState<number | null>(null);

  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const todos = lixeira.items.map((i) => i.itemId);
  const marcados = selecionados.filter((id) => todos.includes(id));

  const pedirRestauro = (ids: string[]) =>
    setRestaurar({
      pergunta: t("lixeira.confirmar_restaurar", { n: ids.length }),
      agir: async () => {
        await onRestaurar(ids);
        setSelecionados([]);
      },
    });

  // O tamanho é medido antes de perguntar, para a pessoa saber o que ganha.
  const pedirApagar = async (ids: string[]) => {
    const espaco = tamanhoLegivel(await onTamanho(ids));
    setApagar({
      pergunta: t("lixeira.confirmar_apagar", { n: ids.length, espaco }),
      agir: async () => {
        await onApagar(ids);
        setSelecionados([]);
      },
    });
  };

  useEffect(() => {
    if (modalLimpar) {
      setTamanhoTotal(null);
      void onTamanho(lixeira.items.map((i) => i.itemId)).then(setTamanhoTotal, () => {});
      setTextoConfirmacao("");
      setErro(null);
      window.setTimeout(() => inputRef.current?.focus(), 0);
    }
  }, [modalLimpar]);

  function alternar(id: string) {
    setSelecionados((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]
    );
  }

  async function confirmarLimpar() {
    try {
      await onLimparDefinitivo(textoConfirmacao);
      setModalLimpar(false);
      setSelecionados([]);
    } catch (e) {
      setErro(e instanceof Error ? e.message : String(e));
    }
  }

  return (
    <div className="flex h-full flex-col gap-4 p-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-bold text-[var(--color-foreground)]">{t("lixeira.titulo")}</h1>
        <div className="flex items-center gap-2">
          <button type="button" disabled={marcados.length === 0} onClick={() => pedirRestauro(marcados)} className="inline-flex cursor-pointer items-center gap-1.5 rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3.5 py-2 text-xs font-semibold disabled:opacity-50">
            <RotateCcw className="h-3.5 w-3.5" />
            <span>{t("lixeira.restaurar_selecionados")}</span>
          </button>
          <button type="button" disabled={marcados.length === 0} onClick={() => void pedirApagar(marcados)} className="inline-flex cursor-pointer items-center gap-1.5 rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3.5 py-2 text-xs font-semibold disabled:opacity-50">
            <Trash2 className="h-3.5 w-3.5" />
            <span>{t("lixeira.apagar_selecionados")}</span>
          </button>
          <button
            type="button"
            disabled={lixeira.items.length === 0}
            onClick={() => setModalLimpar(true)}
            className="inline-flex items-center gap-1.5 rounded-md bg-[var(--status-err-fg)] px-3.5 py-2 text-xs font-semibold text-white disabled:opacity-50"
          >
            <Trash2 className="h-3.5 w-3.5" />
            <span>{t("lixeira.limpar")}</span>
          </button>
        </div>
      </div>

      {lixeira.items.length === 0 ? (
        <div className="flex flex-1 items-center justify-center rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-8 text-sm text-[var(--color-muted-foreground)]">
          {t("lixeira.vazia")}
        </div>
      ) : (
        <div className="overflow-auto rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)]">
          <table className="w-full border-collapse text-left text-sm">
            <thead className="border-b border-[var(--color-border)] bg-[var(--color-surface-muted)] text-xs uppercase text-[var(--color-muted-foreground)]">
              <tr>
                <th className="w-10 px-4 py-3">
                  <input type="checkbox" aria-label={t("lixeira.selecionar_todos")} checked={marcados.length === todos.length} onChange={(e) => setSelecionados(e.target.checked ? todos : [])} />
                </th>
                <th className="px-4 py-3">{t("lixeira.col_item")}</th>
                <th className="px-4 py-3">{t("lixeira.col_tipo")}</th>
                <th className="px-4 py-3">{t("lixeira.col_obra")}</th>
                <th className="px-4 py-3">{t("lixeira.col_data")}</th>
                <th className="px-4 py-3"></th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[var(--color-border)]">
              {lixeira.items.map((item) => (
                <tr key={item.itemId} className="hover:bg-[var(--color-surface-muted)]/60">
                  <td className="px-4 py-3">
                    <input
                      type="checkbox"
                      aria-label={item.description}
                      checked={selecionados.includes(item.itemId)}
                      onChange={() => alternar(item.itemId)}
                    />
                  </td>
                  <td className="px-4 py-3 font-medium">{item.description}</td>
                  <td className="px-4 py-3">{item.type}</td>
                  <td className="px-4 py-3">{item.jobName}</td>
                  <td className="px-4 py-3 text-xs text-[var(--color-muted-foreground)]">
                    {formatarDataHora(item.movedAt, idioma)}
                  </td>
                  <td className="px-4 py-3 text-right whitespace-nowrap">
                    <button type="button" aria-label={`${t("comum.restaurar")} ${item.description}`} title={t("comum.restaurar")} onClick={() => pedirRestauro([item.itemId])} className="cursor-pointer rounded p-1.5 hover:bg-[var(--color-surface-muted)]">
                      <RotateCcw className="h-4 w-4" />
                    </button>
                    <button type="button" aria-label={`${t("lixeira.apagar")} ${item.description}`} title={t("lixeira.apagar")} onClick={() => void pedirApagar([item.itemId])} className="cursor-pointer rounded p-1.5 text-[var(--status-err-fg)] hover:bg-[var(--color-surface-muted)]">
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {modalLimpar && (
        <div
          role="dialog"
          aria-modal="true"
          aria-labelledby="titulo-confirmar-limpar"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
        >
          <div className="w-full max-w-md space-y-4 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-5 shadow-xl">
            <h2 id="titulo-confirmar-limpar" className="text-base font-bold">
              {t("lixeira.limpar")}
            </h2>
            <p className="text-sm text-[var(--color-muted-foreground)]">
              {t("lixeira.confirmar_limpar")}
            </p>
            {tamanhoTotal !== null && <p className="text-sm font-semibold">{t("lixeira.espaco", { espaco: tamanhoLegivel(tamanhoTotal) })}</p>}
            <input
              ref={inputRef}
              type="text"
              aria-label={t("lixeira.confirmar_limpar")}
              value={textoConfirmacao}
              onChange={(e) => setTextoConfirmacao(e.target.value)}
              placeholder="LIMPAR"
              className="w-full rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm font-mono uppercase"
            />
            {erro && (
              <p className="text-xs font-medium text-[var(--status-err-fg)]">{erro}</p>
            )}
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setModalLimpar(false)}
                className="rounded-md border border-[var(--color-border)] px-4 py-2 text-xs font-semibold"
              >
                {t("comum.cancelar")}
              </button>
              <button
                type="button"
                disabled={textoConfirmacao.trim() !== "LIMPAR"}
                onClick={confirmarLimpar}
                className="rounded-md bg-[var(--status-err-fg)] px-4 py-2 text-xs font-semibold text-white disabled:opacity-50"
              >
                {t("comum.confirmar")}
              </button>
            </div>
          </div>
        </div>
      )}
      <Confirmar pedido={restaurar} t={t} onFechar={() => setRestaurar(null)} />
      <DuplaConfirmacao pedido={apagar} t={t} onFechar={() => setApagar(null)} />
    </div>
  );
}
