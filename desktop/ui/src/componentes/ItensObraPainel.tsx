import { useEffect, useState } from "react";
import { Camera, Settings } from "lucide-react";
import type { Equipamento, IdiomaApp, ItemChecklist, Obra, Resposta } from "../tipos";
import { traduzir } from "../i18n";
import { nomeDoItem } from "../checklist";
import { BotaoIcone, Interruptor, campo, cartao } from "./ui";

const SEM_RESPOSTA: Resposta = { tem: null, lado: null, nivel: null, obs: "" };

interface Props {
  obra: Obra;
  idioma: IdiomaApp;
  itens: ItemChecklist[];
  onResponder: (itemId: string, resposta: Resposta) => Promise<void>;
  onGerenciar: () => void;
  onSalvarModelo: (eq: Equipamento, modelo: string) => Promise<void>;
  onFotos: (equipamentoId: string) => Promise<void>;
  onLerFotoUrl: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  grupos: ("bancada" | "logistica")[];
}

export function ItensObraPainel({ obra, idioma, itens, onResponder, onGerenciar, onSalvarModelo, onFotos, onLerFotoUrl, grupos }: Props) {
  const t = (k: string) => traduzir(idioma, k);
  const respostas = obra.itens?.respostas ?? {};
  const tomada = obra.equipamentos.find((e) => !e.excluidoEm && e.categoria === "tomada-bancada");
  const fotos = (tomada?.fotos ?? []).filter((id) => obra.fotos.some((f) => f.id === id && !f.excluidoEm));
  const [urls, setUrls] = useState<Record<string, string>>({});
  const chaveFotos = fotos.join(",");

  useEffect(() => {
    for (const id of chaveFotos ? chaveFotos.split(",") : []) {
      void onLerFotoUrl(obra.id, id, true).then((u) => setUrls((a) => ({ ...a, [id]: u })));
    }
  }, [chaveFotos, obra.id]);

  // Item excluído continua visível na obra onde já foi respondido.
  const visiveis = itens.filter((i) => !i.excluidoEm || respostas[i.id]);

  const desenhar = (item: ItemChecklist) => {
    const nome = nomeDoItem(item, t);
    const r = respostas[item.id] ?? SEM_RESPOSTA;
    const responder = (parte: Partial<Resposta>) => void onResponder(item.id, { ...r, ...parte });
    if (item.tipo === "nivel") {
      // Respostas antigas em "médio" ou "difícil" contam como ligadas.
      const ligado = r.tem ?? (r.nivel === "medio" || r.nivel === "dificil");
      return (
        <div key={item.id} className="space-y-1.5">
          <Interruptor rotulo={nome} ligado={ligado} onMudar={(v) => responder({ tem: v, nivel: null })} />
          {ligado && (
            <input
              key={r.obs}
              aria-label={`${nome}: ${t("itens.observacao")}`}
              placeholder={t("itens.observacao")}
              defaultValue={r.obs}
              maxLength={500}
              onBlur={(e) => e.target.value.trim() !== r.obs && responder({ tem: true, nivel: null, obs: e.target.value })}
              className={campo}
            />
          )}
        </div>
      );
    }
    return (
      <div key={item.id} className="space-y-1.5">
        <Interruptor
          rotulo={nome}
          ligado={r.tem === true}
          onMudar={(v) => responder({ tem: v })}
          extra={
            item.tipo === "lado" && r.tem ? (
              <div role="group" aria-label={`${nome}: ${t("itens.lado")}`} className="flex gap-1">
                {(["esquerda", "direita"] as const).map((lado) => (
                  <button
                    key={lado}
                    type="button"
                    aria-pressed={r.lado === lado}
                    onClick={() => responder({ lado: r.lado === lado ? null : lado })}
                    className={`cursor-pointer rounded-full border px-2.5 py-1 text-xs font-semibold ${
                      r.lado === lado
                        ? "border-[var(--color-primary)] bg-[var(--color-primary)] text-[var(--color-on-primary)]"
                        : "border-[var(--color-border)]"
                    }`}
                  >
                    {t(`itens.${lado}`)}
                  </button>
                ))}
              </div>
            ) : undefined
          }
        />
        {item.id === "tomada-bancada" && r.tem && tomada && (
          <div className="space-y-2">
            <input
              key={tomada.id + tomada.modelo}
              aria-label={t("itens.modelo_tomada")}
              placeholder={t("itens.modelo_tomada")}
              defaultValue={tomada.modelo}
              maxLength={200}
              onBlur={(e) => e.target.value.trim() !== tomada.modelo && void onSalvarModelo(tomada, e.target.value.trim())}
              className={campo}
            />
            <button type="button" onClick={() => void onFotos(tomada.id)} className="flex items-center gap-2 rounded border border-[var(--color-border)] px-3 py-1.5 text-xs font-semibold">
              <Camera className="h-4 w-4" />
              {t("itens.fotos_tomada")} ({fotos.length})
            </button>
            <div className="flex flex-wrap gap-2">
              {fotos.map((id) => urls[id] && <img key={id} src={urls[id]} alt={nome} className="h-20 w-20 rounded object-cover" />)}
            </div>
          </div>
        )}
      </div>
    );
  };

  return (
    <div className="space-y-4">
      {grupos.map((grupo) => (
        <section key={grupo} className={`${cartao} space-y-2`}>
          {/* Faixa do título: separa o grupo das linhas clicáveis. */}
          <div className="flex items-center justify-between gap-2 border-b-2 border-[var(--color-primary)] pb-2">
            <h3 className="text-base font-bold tracking-wide text-[var(--color-primary)] uppercase">{t(`itens.${grupo}`)}</h3>
            <BotaoIcone rotulo={`${t("itens.gerenciar")}: ${t(`itens.${grupo}`)}`} icone={Settings} onClick={onGerenciar} />
          </div>
          {visiveis.filter((i) => i.grupo === grupo).map(desenhar)}
        </section>
      ))}
    </div>
  );
}
