import { useState } from "react";
import { ICONES_ITEM, IcoAjustes, IcoCertoCheio, IcoCertoCirc, IcoLapis, IcoNota, IcoTomadab } from "../icons";
import type { IdiomaApp, ItemChecklist, Obra, Resposta } from "../types";
import { traduzir } from "../i18n";
import { nomeDoItem } from "../checklist";
import { semFormato } from "../data/richText";
import { DicaHeranca, MarcaDiferente } from "./InheritanceMark";
import { BotaoIcone, DuplaConfirmacao, Interruptor, Modal, botaoPrimario, campoArea, cartao, type Pedido } from "./ui";

const SEM_RESPOSTA: Resposta = { has: null, side: null, level: null, notes: "" };
const LADO_I18N: Record<"left" | "right", string> = { left: "itens.esquerda", right: "itens.direita" };

interface Props {
  obra: Obra;
  /** Num apartamento: as respostas só dele (as de `obra` já incluem as do prédio). */
  proprias?: Record<string, Resposta>;
  idioma: IdiomaApp;
  itens: ItemChecklist[];
  onResponder: (itemId: string, resposta: Resposta) => Promise<void>;
  onGerenciar: () => void;
  onAdicionarTomada?: () => void;
  onAdicionarNota?: (texto: string, comoAcesso: boolean) => Promise<void>;
  onEditarNota?: (notaId: string, texto: string) => Promise<void>;
  onExcluirNota?: (notaId: string) => Promise<void>;
  grupos: ("bancada" | "logistica")[];
}

export function ItensObraPainel({ obra, proprias, idioma, itens, onResponder, onGerenciar, onAdicionarTomada, onAdicionarNota, onEditarNota, onExcluirNota, grupos }: Props) {
  const t = (k: string) => traduzir(idioma, k);
  const respostas = obra.items?.answers ?? {};
  const tomadaAdicionada = obra.appliances.some((e) => !e.deletedAt && e.category === "tomada-bancada");
  const [notaItem, setNotaItem] = useState<{ nome: string; comoAcesso: boolean; existenteId: string | null } | null>(null);
  const [textoNota, setTextoNota] = useState("");
  const [pedido, setPedido] = useState<Pedido | null>(null);

  // Item excluído continua visível na obra onde já foi respondido.
  const visiveis = itens.filter((i) => !i.deletedAt || respostas[i.id]);

  const marca = (item: ItemChecklist) =>
    proprias?.[item.id] && <MarcaDiferente t={t} de={nomeDoItem(item, t)} onVoltar={() => void onResponder(item.id, SEM_RESPOSTA)} />;

  const desenhar = (item: ItemChecklist) => {
    const nome = nomeDoItem(item, t);
    const r = respostas[item.id] ?? SEM_RESPOSTA;
    const responder = (parte: Partial<Resposta>) => void onResponder(item.id, { ...r, ...parte });
    if (item.type === "nivel") {
      // Itens com observação: ícone só aparece quando o switch está ligado; se já houver nota, abre em edição.
      const ligado = r.has ?? (r.level === "medium" || r.level === "hard");
      const existente = obra.notes.find((n) => !n.deletedAt && n.type === "note" && semFormato(n.text).startsWith(`${nome}: `));
      return (
        <div key={item.id} className="space-y-1.5">
          <Interruptor
            rotulo={nome}
            ligado={ligado}
            onMudar={(v) => {
              responder({ has: v, level: null });
              if (!v && existente) {
                void onExcluirNota?.(existente.id);
              }
            }}
            extra={
              ligado ? (
                <BotaoIcone
                  rotulo={`${t(existente ? "comum.editar" : "notas.adicionar_botao")}: ${nome}`}
                  icone={existente ? IcoLapis : IcoNota}
                  onClick={() => {
                    setTextoNota(existente ? semFormato(existente.text).slice(nome.length + 2) : "");
                    setNotaItem({ nome, comoAcesso: item.group === "logistica", existenteId: existente?.id ?? null });
                  }}
                />
              ) : undefined
            }
          />
          {marca(item)}
        </div>
      );
    }
    return (
      <div key={item.id} className="space-y-1.5">
        <Interruptor
          rotulo={nome}
          icone={ICONES_ITEM[item.id] ?? IcoCertoCirc}
          ligado={r.has === true}
          onMudar={(v) => responder({ has: v })}
          extra={
            item.id === "tomada-bancada" && r.has ? (
              <div className="flex items-center gap-1">
                {tomadaAdicionada && (
                  <span
                    title={t("itens.tomada_adicionada")}
                    aria-label={t("itens.tomada_adicionada")}
                    className="inline-flex h-8 w-8 items-center justify-center text-emerald-600 dark:text-emerald-400"
                  >
                    <IcoCertoCheio className="h-5 w-5" aria-hidden="true" />
                  </span>
                )}
                <BotaoIcone
                  suave
                  rotulo={t("itens.adicionar_tomada")}
                  icone={IcoTomadab}
                  onClick={() => onAdicionarTomada?.()}
                />
              </div>
            ) : item.type === "lado" && r.has ? (
              <div role="group" aria-label={`${nome}: ${t("itens.lado")}`} className="flex gap-1">
                {(["left", "right"] as const).map((lado) => (
                  <button
                    key={lado}
                    type="button"
                    aria-pressed={r.side === lado}
                    onClick={() => responder({ side: r.side === lado ? null : lado })}
                    className={`cursor-pointer rounded-lg border px-3 py-1 text-xs font-semibold ${
                      r.side === lado
                        ? "border-[var(--color-primary)] bg-[var(--color-primary)] text-[var(--color-on-primary)]"
                        : "border-[var(--color-border)] bg-[var(--color-surface)]"
                    }`}
                  >
                    {t(LADO_I18N[lado])}
                  </button>
                ))}
              </div>
            ) : undefined
          }
        />
        {marca(item)}
      </div>
    );
  };

  return (
    <div className="space-y-4">
      {proprias && <DicaHeranca texto={t("predio.segue")} />}
      {grupos.map((grupo) => (
        <section key={grupo} className={`${cartao} space-y-2`}>
          {/* Faixa do título: separa o grupo das linhas clicáveis. */}
          <div className="flex items-center justify-between gap-2 border-b-2 border-[var(--color-primary)] pb-2">
            <h3 className="text-base font-bold tracking-wide text-[var(--color-primary)] uppercase">{t(`itens.${grupo}`)}</h3>
            <BotaoIcone rotulo={`${t("itens.gerenciar")}: ${t(`itens.${grupo}`)}`} icone={IcoAjustes} onClick={onGerenciar} />
          </div>
          {visiveis.filter((i) => i.group === grupo).map(desenhar)}
        </section>
      ))}
      {notaItem && (
        <Modal titulo={notaItem.nome} fechar={t("comum.fechar")} onFechar={() => setNotaItem(null)}>
          <textarea
            autoFocus
            rows={4}
            maxLength={5000}
            aria-label={t("notas.placeholder")}
            placeholder={t("notas.placeholder")}
            value={textoNota}
            onChange={(e) => setTextoNota(e.target.value)}
            className={campoArea}
          />
          <button
            type="button"
            disabled={!textoNota.trim()}
            onClick={async () => {
              const limpo = textoNota.trim();
              if (!limpo) return;
              if (notaItem.existenteId) {
                const id = notaItem.existenteId;
                const novoTexto = `${notaItem.nome}: ${limpo}`;
                setPedido({
                  pergunta: `${t("comum.editar")}: ${notaItem.nome}?`,
                  agir: async () => {
                    await onEditarNota?.(id, novoTexto);
                    setTextoNota("");
                    setNotaItem(null);
                  },
                });
              } else {
                await onAdicionarNota?.(`${notaItem.nome}: ${limpo}`, notaItem.comoAcesso);
                setTextoNota("");
                setNotaItem(null);
              }
            }}
            className={`w-full ${botaoPrimario}`}
          >
            {t(notaItem.existenteId ? "comum.confirmar" : "comum.adicionar")}
          </button>
        </Modal>
      )}
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
