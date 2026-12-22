// Obras arquivadas: ficam 15 dias antes de irem para a Lixeira.
// Tem os mesmos filtrar, agrupar, ordenar e selecionar da lista principal, com Ctrl e Shift como no Windows.
import { useMemo, useState } from "react";
import { IcoArquivo, IcoArquivoVolta, IcoCaixa, IcoCaixaCerta, IcoCertoDuplo, IcoLixo } from "../icons";
import type { IdiomaApp, Obra } from "../types";
import { traduzir } from "../i18n";
import { diasAteLixeira } from "../lifecycle";
import { organizarObras, type AgrupamentoLista, type FiltroLista, type OrdemLista } from "../data/jobList";
import { selecionarComTeclas } from "../data/selection";
import { Confirmar } from "./ConfirmDialog";
import { ControlesLista } from "./ListControls";
import { DuplaConfirmacao, Vazio, cartao, type Pedido } from "./ui";

export function ArquivoView({
  obras,
  idioma,
  diasNaLista,
  onDesarquivar,
  onLixeira,
}: {
  obras: Obra[];
  idioma: IdiomaApp;
  diasNaLista: number | null;
  onDesarquivar: (ids: string[]) => Promise<void>;
  onLixeira: (ids: string[]) => Promise<void>;
}) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [pedidoLixeira, setPedidoLixeira] = useState<Pedido | null>(null);
  const [filtro, setFiltro] = useState<FiltroLista>("todas");
  const [agrupamento, setAgrupamento] = useState<AgrupamentoLista>("data");
  const [ordem, setOrdem] = useState<OrdemLista>("data_asc");
  const [modoSelecao, setModoSelecao] = useState(false);
  const [selecionadas, setSelecionadas] = useState<string[]>([]);
  const [ancora, setAncora] = useState<string | null>(null);

  const grupos = useMemo(
    () =>
      organizarObras(obras, {
        busca: "",
        filtro,
        agrupamento,
        ordem,
        hojeIso: new Date().toLocaleDateString("sv-SE"),
        idioma,
        rotulos: {
          hoje: t("lista.grupo_hoje"),
          semData: t("lista.grupo_sem_data"),
          anteriores: t("lista.grupo_anteriores"),
          planilha: t("lista.filtro_planilha"),
          preparada: t("retificacao.estado_preparada"),
          emObra: t("retificacao.estado_em_obra"),
          concluida: t("retificacao.estado_concluida"),
        },
      }),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [obras, filtro, agrupamento, ordem, idioma],
  );
  const visiveis = useMemo(() => grupos.flatMap((g) => g.itens.map((o) => o.id)), [grupos]);
  // Só conta as marcadas que ainda estão na tela (uma obra pode ter saído do Arquivo).
  const marcadas = selecionadas.filter((id) => visiveis.includes(id));
  const todasMarcadas = visiveis.length > 0 && visiveis.every((id) => marcadas.includes(id));
  const nomeDe = (id: string) => obras.find((o) => o.id === id)?.details.name.value ?? "";

  const limparSelecao = () => {
    setSelecionadas([]);
    setModoSelecao(false);
    setAncora(null);
  };

  const pedirDesarquivar = (ids: string[]) =>
    setPedido({
      pergunta: ids.length === 1 ? t("arquivo.confirmar", { nome: nomeDe(ids[0]) }) : t("arquivo.confirmar_n", { n: ids.length }),
      agir: async () => {
        await onDesarquivar(ids);
        limparSelecao();
      },
    });

  const pedirLixeira = (ids: string[]) =>
    setPedidoLixeira({
      pergunta: ids.length === 1 ? `${t("retificacao.confirmar_lixeira")} (${nomeDe(ids[0])})` : t("arquivo.confirmar_lixeira_n", { n: ids.length }),
      agir: async () => {
        await onLixeira(ids);
        limparSelecao();
      },
    });

  return (
    <div className="flex h-full flex-col gap-3 overflow-y-auto p-6">
      <h1 className="text-2xl font-bold">{t("nav.arquivo")}</h1>
      <p className="text-sm text-[var(--color-muted-foreground)]">{t("arquivo.explicacao")}</p>
      {obras.length === 0 ? (
        <Vazio icone={IcoArquivo} texto={t("arquivo.vazio")} />
      ) : (
        <>
          <div className="sticky top-0 z-20 -mx-1 space-y-2 bg-[var(--color-surface)] px-1 pb-1">
            <ControlesLista
              t={t}
              filtro={filtro}
              onFiltro={setFiltro}
              agrupamento={agrupamento}
              onAgrupamento={setAgrupamento}
              ordem={ordem}
              onOrdem={setOrdem}
              modoSelecao={modoSelecao}
              onAlternarSelecao={() => (modoSelecao ? limparSelecao() : setModoSelecao(true))}
            />
            {modoSelecao && (
              <div className="flex flex-wrap items-center justify-between gap-1.5 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)] px-2 py-1.5">
                <button
                  type="button"
                  onClick={() => setSelecionadas(todasMarcadas ? [] : visiveis)}
                  className="inline-flex cursor-pointer items-center gap-1.5 rounded-md px-2 py-1 text-xs font-semibold hover:bg-[var(--color-surface)]"
                >
                  <IcoCertoDuplo className="h-3.5 w-3.5" aria-hidden="true" />
                  {todasMarcadas ? t("fotos.limpar_selecao") : t("fotos.selecionar_todas")}
                </button>
                {marcadas.length > 0 && (
                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => pedirDesarquivar(marcadas)}
                      className="inline-flex cursor-pointer items-center gap-1.5 rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-2.5 py-1 text-xs font-semibold hover:bg-[var(--color-surface-muted)]"
                    >
                      <IcoArquivoVolta className="h-3.5 w-3.5" aria-hidden="true" />
                      {t("arquivo.desarquivar_n", { n: marcadas.length })}
                    </button>
                    <button
                      type="button"
                      onClick={() => pedirLixeira(marcadas)}
                      className="inline-flex cursor-pointer items-center gap-1.5 rounded-md bg-[var(--status-err-fg)] px-2.5 py-1 text-xs font-semibold text-[var(--color-surface)] hover:opacity-90"
                    >
                      <IcoLixo className="h-3.5 w-3.5" aria-hidden="true" />
                      {t("arquivo.lixeira_n", { n: marcadas.length })}
                    </button>
                  </div>
                )}
              </div>
            )}
          </div>

          {visiveis.length === 0 ? (
            <Vazio icone={IcoArquivo} texto={t("lista.vazio")} />
          ) : (
            <div className="space-y-3">
              {grupos.map((grupo) => (
                <div key={grupo.chave} className="space-y-2">
                  {grupo.titulo && (
                    <div className="flex items-center justify-between px-1 text-[11px] font-bold tracking-wide text-[var(--color-muted-foreground)] uppercase">
                      <span className="truncate">{grupo.titulo}</span>
                      <span>{grupo.itens.length}</span>
                    </div>
                  )}
                  <ul className="space-y-2">
                    {grupo.itens.map((o) => {
                      const marcada = modoSelecao && marcadas.includes(o.id);
                      return (
                        <li
                          key={o.id}
                          aria-selected={modoSelecao ? marcada : undefined}
                          onMouseDown={(e) => {
                            if (e.shiftKey) e.preventDefault(); // Shift + clique não seleciona texto.
                          }}
                          onClick={(e) => {
                            const teclas = { ctrl: e.ctrlKey || e.metaKey, shift: e.shiftKey };
                            if (!modoSelecao && !teclas.ctrl && !teclas.shift) return;
                            const res = selecionarComTeclas(visiveis, modoSelecao ? marcadas : [], ancora, o.id, teclas);
                            setModoSelecao(true);
                            setSelecionadas(res.selecionadas);
                            setAncora(res.ancora);
                          }}
                          className={`${cartao} flex items-center justify-between gap-3 ${modoSelecao ? "cursor-pointer" : ""} ${
                            marcada ? "border-[var(--color-primary)] bg-[var(--status-info-bg)]" : ""
                          }`}
                        >
                          <div className="flex min-w-0 items-center gap-2">
                            {modoSelecao &&
                              (marcada ? (
                                <IcoCaixaCerta className="h-4 w-4 shrink-0 text-[var(--color-primary)]" aria-hidden="true" />
                              ) : (
                                <IcoCaixa className="h-4 w-4 shrink-0 text-[var(--color-muted-foreground)]" aria-hidden="true" />
                              ))}
                            <div className="min-w-0">
                              <p className="truncate text-sm font-semibold">{o.details.name.value}</p>
                              <p className="text-xs text-[var(--color-muted-foreground)]">
                                {t("arquivo.vai_para_lixeira", { n: diasAteLixeira(o, diasNaLista) })}
                              </p>
                            </div>
                          </div>
                          {!modoSelecao && (
                            <div className="flex shrink-0 items-center gap-1.5">
                              <button
                                type="button"
                                onClick={(e) => {
                                  e.stopPropagation();
                                  pedirDesarquivar([o.id]);
                                }}
                                className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-[var(--color-border)] px-3 py-2 text-xs font-semibold hover:bg-[var(--color-surface-muted)]"
                              >
                                <IcoArquivoVolta className="h-4 w-4" aria-hidden="true" />
                                {t("arquivo.desarquivar")}
                              </button>
                              <button
                                type="button"
                                aria-label={t("retificacao.mover_lixeira")}
                                title={t("retificacao.mover_lixeira")}
                                onClick={(e) => {
                                  e.stopPropagation();
                                  pedirLixeira([o.id]);
                                }}
                                className="inline-flex h-9 w-9 cursor-pointer items-center justify-center rounded-lg border border-[var(--color-border)] text-[var(--status-err-fg)] hover:bg-[var(--color-surface-muted)]"
                              >
                                <IcoLixo className="h-4 w-4" aria-hidden="true" />
                              </button>
                            </div>
                          )}
                        </li>
                      );
                    })}
                  </ul>
                </div>
              ))}
            </div>
          )}
        </>
      )}
      <Confirmar pedido={pedido} t={t} onFechar={() => setPedido(null)} />
      <DuplaConfirmacao pedido={pedidoLixeira} t={t} onFechar={() => setPedidoLixeira(null)} />
    </div>
  );
}
