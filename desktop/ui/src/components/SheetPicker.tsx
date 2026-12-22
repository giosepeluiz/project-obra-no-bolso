// Lista das planilhas Google da pessoa, dentro do app. A leitura de todas é opcional e pedida à parte.
import { useEffect, useMemo, useState } from "react";
import type { ListaPlanilhas, PlanilhaDrive } from "../types";
import { IcoBusca, IcoEscudo, IcoTabela } from "../icons";
import { Modal, botaoPrimario, botaoSecundario, campo } from "./ui";

const simples = (s: string) => s.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase();

export function EscolherPlanilha({ t, buscar, permitir, onJanelaGoogle, onEscolher, onFechar }: {
  t: (k: string, v?: Record<string, string | number>) => string;
  buscar: () => Promise<ListaPlanilhas>;
  permitir: () => Promise<ListaPlanilhas>;
  onJanelaGoogle?: () => void;
  onEscolher: (p: PlanilhaDrive) => void;
  onFechar: () => void;
}) {
  const [lista, setLista] = useState<ListaPlanilhas | null>(null);
  const [ocupado, setOcupado] = useState<"lista" | "google" | null>("lista");
  const [erro, setErro] = useState<string | null>(null);
  const [filtro, setFiltro] = useState("");

  const ler = async (qual: "lista" | "google") => {
    setOcupado(qual);
    setErro(null);
    try {
      setLista(await (qual === "lista" ? buscar() : permitir()));
    } catch (e) {
      const msg = e instanceof Error ? e.message : String(e);
      setErro(msg.includes("planilhas_incompleta") ? t("planilha.permitir_incompleta") : msg);
    } finally {
      setOcupado(null);
    }
  };
  useEffect(() => {
    void ler("lista");
    // Só ao abrir.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const visiveis = useMemo(() => {
    const f = simples(filtro.trim());
    return (lista?.files ?? []).filter((p) => simples(p.name).includes(f));
  }, [lista, filtro]);

  return (
    <Modal titulo={t("planilha.lista_titulo")} fechar={t("comum.fechar")} onFechar={onFechar}>
      {lista && !lista.all && (
        <div className="space-y-2 rounded-lg bg-[var(--color-surface-muted)] p-3 text-sm">
          <p className="flex items-center gap-2 font-semibold">
            <IcoEscudo className="h-4 w-4 shrink-0" aria-hidden="true" />
            {t("planilha.permitir_titulo")}
          </p>
          <p>{t("planilha.permitir_desc")}</p>
          <p className="font-semibold">{t("planilha.permitir_garantia")}</p>
          <p className="text-xs text-[var(--color-muted-foreground)]">{t("planilha.permitir_google")}</p>
          <button type="button" disabled={ocupado !== null} onClick={() => void ler("google")} className={botaoPrimario}>
            {t("planilha.permitir_botao")}
          </button>
        </div>
      )}
      {ocupado && (
        <p role="status" className="text-sm text-[var(--color-muted-foreground)]">
          {t(ocupado === "google" ? "planilha.permitir_aguardando" : "planilha.lista_carregando")}
        </p>
      )}
      {erro && <p role="alert" className="text-sm font-medium text-[var(--status-err-fg)]">{erro}</p>}
      {lista && (lista.all || lista.files.length > 0) && (
        <>
          <p className="text-xs text-[var(--color-muted-foreground)]">{t(lista.all ? "planilha.lista_todas" : "planilha.lista_desc")}</p>
          {lista.files.length > 5 && (
            <input
              type="search"
              aria-label={t("planilha.filtrar")}
              placeholder={t("planilha.filtrar")}
              value={filtro}
              onChange={(e) => setFiltro(e.target.value)}
              className={campo}
            />
          )}
          {visiveis.length === 0 ? (
            <p className="py-4 text-center text-sm text-[var(--color-muted-foreground)]">{t("planilha.nenhuma")}</p>
          ) : (
            <ul className="divide-y divide-[var(--color-border)] rounded-lg border border-[var(--color-border)]">
              {visiveis.map((p) => (
                <li key={p.id}>
                  <button
                    type="button"
                    disabled={ocupado !== null}
                    onClick={() => onEscolher(p)}
                    className="flex w-full cursor-pointer items-center gap-3 px-3 py-2.5 text-left text-sm hover:bg-[var(--color-surface-muted)]"
                  >
                    <IcoTabela className="h-4 w-4 shrink-0 text-[var(--color-primary)]" aria-hidden="true" />
                    <span className="min-w-0 break-words">{p.name}</span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
      {onJanelaGoogle && !lista?.all && (
        <button type="button" disabled={ocupado !== null} onClick={onJanelaGoogle} className={botaoSecundario}>
          <IcoBusca className="h-4 w-4" aria-hidden="true" />
          {t("planilha.procurar_outra")}
        </button>
      )}
    </Modal>
  );
}
