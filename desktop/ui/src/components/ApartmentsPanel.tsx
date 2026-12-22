// Apartamentos do prédio: progresso, cartões e janela de adicionar vários de uma vez.
import { useRef, useState } from "react";
import { aplicarSugestao, corrigirNome, sugerirApartamentos } from "../data/apartmentSuggestions";
import { IcoCamera, IcoCertoCheio, IcoPredio, IcoVDir } from "../icons";
import type { EstadoObra, IdiomaApp, ItemChecklist, Obra } from "../types";
import { traduzir } from "../i18n";
import { ORDENS_APARTAMENTOS, diferencas, gerarNomes, separarNomes, type OrdemApartamentos } from "../data/building";
import { Modal, Vazio, botaoPrimario, botaoSecundario, campo, campoArea } from "./ui";

const ESTADO: Record<EstadoObra, string> = {
  prepared: "retificacao.estado_preparada",
  in_progress: "retificacao.estado_em_obra",
  completed: "retificacao.estado_concluida",
};

const ORDEM: Record<OrdemApartamentos, string> = {
  asc: "predio.ordem_asc",
  desc: "predio.ordem_desc",
  measured: "predio.ordem_medicao",
  pending: "predio.ordem_pendentes",
};

export function ApartamentosPainel({ predio, apartamentos, itens, idioma, ordem = "asc", onOrdem, onAbrir }: {
  predio: Obra;
  apartamentos: Obra[];
  itens: ItemChecklist[];
  idioma: IdiomaApp;
  ordem?: OrdemApartamentos;
  onOrdem?: (ordem: OrdemApartamentos) => void;
  onAbrir: (id: string) => void;
}) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  if (apartamentos.length === 0) return <Vazio icone={IcoPredio} texto={t("predio.vazio_novo")} />;
  const prontos = apartamentos.filter((a) => a.status === "completed").length;
  return (
    <div className="space-y-4">
      <div className="space-y-2">
        <p className="text-sm font-semibold">{t("predio.progresso", { n: prontos, total: apartamentos.length })}</p>
        <div className="h-1.5 overflow-hidden rounded-full bg-[var(--color-surface-muted)]" aria-hidden="true">
          <div className="h-full rounded-full bg-[var(--color-primary)]" style={{ width: `${(prontos / apartamentos.length) * 100}%` }} />
        </div>
        <p className="text-xs text-[var(--color-muted-foreground)]">{t("predio.explicacao")}</p>
      </div>
      {onOrdem && apartamentos.length > 1 && (
        <label className="flex items-center gap-2 text-sm font-medium">
          {t("lista.ordenar")}
          <select value={ordem} onChange={(e) => onOrdem(e.target.value as OrdemApartamentos)} className={`${campo} !w-auto min-w-44`}>
            {ORDENS_APARTAMENTOS.map((o) => <option key={o} value={o}>{t(ORDEM[o])}</option>)}
          </select>
        </label>
      )}
      <ul className="grid grid-cols-[repeat(auto-fill,minmax(240px,1fr))] gap-3">
        {apartamentos.map((a) => {
          const dif = diferencas(a, predio, itens, t).join(" · ");
          const fotos = a.photos.filter((f) => !f.deletedAt).length;
          return (
            <li key={a.id}>
              <button
                type="button"
                onClick={() => onAbrir(a.id)}
                className="flex h-full w-full cursor-pointer items-center gap-3 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4 text-left hover:border-[var(--color-primary)] hover:bg-[var(--color-surface-muted)]"
              >
                <span className="min-w-0 flex-1 space-y-1">
                  <span className="block truncate font-bold" title={a.details.name.value}>{a.details.name.value}</span>
                  <span className="flex items-center gap-2.5 text-xs text-[var(--color-muted-foreground)]">
                    <span className={`inline-flex items-center gap-1 ${a.status === "completed" ? "font-semibold text-[var(--status-ok-fg)]" : ""}`}>
                      {a.status === "completed" && <IcoCertoCheio className="h-3.5 w-3.5" aria-hidden="true" />}
                      {t(ESTADO[a.status])}
                    </span>
                    {fotos > 0 && (
                      <span className="inline-flex items-center gap-1">
                        <IcoCamera className="h-3.5 w-3.5" aria-hidden="true" />
                        {t(fotos === 1 ? "equip.qtd_foto_um" : "equip.qtd_fotos", { n: fotos })}
                      </span>
                    )}
                  </span>
                  <span title={dif || undefined} className={`line-clamp-2 text-xs ${dif ? "font-medium" : "text-[var(--color-muted-foreground)]"}`}>
                    {dif || t("predio.igual")}
                  </span>
                </span>
                <IcoVDir className="h-4 w-4 shrink-0 text-[var(--color-muted-foreground)]" aria-hidden="true" />
              </button>
            </li>
          );
        })}
      </ul>
    </div>
  );
}

export function NovosApartamentosModal({ idioma, existentes, onAdicionar, onFechar }: {
  idioma: IdiomaApp;
  /** Nomes que o prédio já tem: ensinam o padrão às sugestões. */
  existentes: string[];
  onAdicionar: (nomes: string[]) => Promise<void>;
  onFechar: () => void;
}) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [texto, setTexto] = useState("");
  const [de, setDe] = useState("1");
  const [ate, setAte] = useState("");
  const [lados, setLados] = useState("");
  const [erro, setErro] = useState("");
  const [salvando, setSalvando] = useState(false);
  const escritos = separarNomes(texto);
  const nomes = escritos.map(corrigirNome);
  const corrigidos = escritos.flatMap((e, i) => (e === nomes[i] ? [] : [`${e} → ${nomes[i]}`]));
  const sugestoes = sugerirApartamentos(texto, existentes);
  const area = useRef<HTMLTextAreaElement>(null);
  const gerados = de && ate ? gerarNomes(Number(de), Number(ate), lados) : [];

  async function enviar(e: React.FormEvent) {
    e.preventDefault();
    if (nomes.length === 0 || salvando) return;
    setSalvando(true);
    setErro("");
    try {
      await onAdicionar(nomes);
      onFechar();
    } catch (falha) {
      setErro(falha instanceof Error ? falha.message : String(falha));
    } finally {
      setSalvando(false);
    }
  }

  const numero = (rotulo: string, valor: string, mudar: (v: string) => void) => (
    <label className="w-20 text-xs font-medium text-[var(--color-muted-foreground)]">
      {rotulo}
      <input inputMode="numeric" value={valor} maxLength={3} onChange={(e) => mudar(e.target.value.replace(/\D/g, ""))} className={`${campo} mt-1`} />
    </label>
  );

  return (
    <Modal titulo={t("predio.adicionar")} fechar={t("comum.fechar")} onFechar={onFechar}>
      <form onSubmit={enviar} className="space-y-4">
        <div>
          <label htmlFor="nomes-apartamentos" className="mb-1 block text-xs font-medium text-[var(--color-muted-foreground)]">{t("predio.nomes_rotulo")}</label>
          <textarea
            ref={area}
            id="nomes-apartamentos"
            autoFocus
            rows={5}
            value={texto}
            placeholder={t("predio.apartamento_placeholder")}
            aria-describedby="nomes-apartamentos-dica"
            onChange={(e) => setTexto(e.target.value)}
            className={campoArea}
          />
          <p id="nomes-apartamentos-dica" className="mt-1 text-xs text-[var(--color-muted-foreground)]">{t("predio.nomes_dica")}</p>
          {sugestoes.length > 0 && (
            <div role="group" aria-label={t("predio.sugestoes")} className="mt-2 flex flex-wrap gap-1.5">
              {sugestoes.map((s) => (
                <button
                  key={s}
                  type="button"
                  onClick={() => {
                    setTexto(aplicarSugestao(texto, s));
                    area.current?.focus();
                  }}
                  className={botaoSecundario}
                >
                  {s.trim()}
                </button>
              ))}
            </div>
          )}
        </div>
        {corrigidos.length > 0 && <p role="status" className="text-sm font-medium">{t("predio.corrigido", { nomes: corrigidos.join(", ") })}</p>}
        <fieldset className="rounded-lg border border-[var(--color-border)] p-3">
          <legend className="px-1 text-xs font-semibold">{t("predio.gerar")}</legend>
          <div className="flex flex-wrap items-end gap-2">
            {numero(t("predio.andar_de"), de, setDe)}
            {numero(t("predio.andar_ate"), ate, setAte)}
            <label className="min-w-32 flex-1 text-xs font-medium text-[var(--color-muted-foreground)]">
              {t("predio.lados")}
              <input value={lados} maxLength={60} onChange={(e) => setLados(e.target.value)} className={`${campo} mt-1`} />
            </label>
            <button type="button" disabled={gerados.length === 0} onClick={() => setTexto([...nomes, ...gerados.filter((g) => !nomes.includes(g))].join("\n"))} className={`${botaoSecundario} disabled:opacity-50`}>
              {t("predio.gerar_botao")}
            </button>
          </div>
        </fieldset>
        {erro && <p role="alert" className="text-sm font-semibold text-[var(--status-err-fg)]">{erro}</p>}
        <button type="submit" disabled={nomes.length === 0 || salvando} className={`w-full ${botaoPrimario} disabled:opacity-50`}>
          {t("comum.adicionar")}{nomes.length > 1 ? ` (${nomes.length})` : ""}
        </button>
      </form>
    </Modal>
  );
}
