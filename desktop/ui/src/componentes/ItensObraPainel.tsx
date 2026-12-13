import { useEffect, useState } from "react";
import { Camera, Settings } from "lucide-react";
import type { Equipamento, IdiomaApp, ItemChecklist, Obra, Resposta } from "../tipos";
import { traduzir } from "../i18n";
import { nomeDoItem } from "../checklist";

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
}

/** Botões de escolha única; tocar de novo na escolhida volta a "sem resposta". */
function Escolha<T>({ rotulo, valor, opcoes, onEscolher }: {
  rotulo: string;
  valor: T | null;
  opcoes: [T, string][];
  onEscolher: (v: T | null) => void;
}) {
  return (
    <div role="group" aria-label={rotulo} className="flex flex-wrap items-center justify-between gap-2">
      <span className="text-sm">{rotulo}</span>
      <div className="flex gap-1.5">
        {opcoes.map(([v, texto]) => (
          <button
            key={String(v)}
            type="button"
            aria-pressed={valor === v}
            onClick={() => onEscolher(valor === v ? null : v)}
            className={`rounded border px-3 py-1.5 text-xs font-semibold ${
              valor === v
                ? "border-[var(--color-primary)] bg-[var(--color-primary)] text-[var(--color-on-primary)]"
                : "border-[var(--color-border)]"
            }`}
          >
            {texto}
          </button>
        ))}
      </div>
    </div>
  );
}

export function ItensObraPainel({ obra, idioma, itens, onResponder, onGerenciar, onSalvarModelo, onFotos, onLerFotoUrl }: Props) {
  const t = (k: string) => traduzir(idioma, k);
  const respostas = obra.itens?.respostas ?? {};
  const simNao: [boolean, string][] = [[true, t("itens.sim")], [false, t("itens.nao")]];
  const tomada = obra.equipamentos.find((e) => !e.excluidoEm && e.categoria === "tomada-bancada");
  const fotos = (tomada?.fotos ?? []).filter((id) => obra.fotos.some((f) => f.id === id && !f.excluidoEm));
  const [urls, setUrls] = useState<Record<string, string>>({});
  const chaveFotos = fotos.join(",");

  useEffect(() => {
    for (const id of chaveFotos ? chaveFotos.split(",") : []) {
      void onLerFotoUrl(obra.id, id, true).then((u) => setUrls((a) => ({ ...a, [id]: u })));
    }
  }, [chaveFotos, obra.id]);

  const cartao = "space-y-3 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4";
  const campo = "w-full rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm";
  // Item excluído continua visível na obra onde já foi respondido.
  const visiveis = itens.filter((i) => !i.excluidoEm || respostas[i.id]);

  const desenhar = (item: ItemChecklist) => {
    const nome = nomeDoItem(item, t);
    const r = respostas[item.id] ?? SEM_RESPOSTA;
    const responder = (parte: Partial<Resposta>) => void onResponder(item.id, { ...r, ...parte });
    if (item.tipo === "nivel") {
      return (
        <div key={item.id} className="space-y-1.5">
          <Escolha
            rotulo={nome}
            valor={r.nivel}
            opcoes={[["facil", t("itens.facil")], ["medio", t("itens.medio")], ["dificil", t("itens.dificil")]]}
            onEscolher={(v) => responder({ nivel: v as Resposta["nivel"] })}
          />
          <input
            key={r.obs}
            aria-label={`${nome}: ${t("itens.observacao")}`}
            placeholder={t("itens.observacao")}
            defaultValue={r.obs}
            maxLength={500}
            onBlur={(e) => e.target.value.trim() !== r.obs && responder({ obs: e.target.value })}
            className={campo}
          />
        </div>
      );
    }
    return (
      <div key={item.id} className="space-y-1.5">
        <Escolha rotulo={nome} valor={r.tem} opcoes={simNao} onEscolher={(v) => responder({ tem: v })} />
        {item.tipo === "lado" && r.tem && (
          <Escolha
            rotulo={`${nome}: ${t("itens.lado")}`}
            valor={r.lado}
            opcoes={[["esquerda", t("itens.esquerda")], ["direita", t("itens.direita")]]}
            onEscolher={(v) => responder({ lado: v as Resposta["lado"] })}
          />
        )}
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
      <button type="button" onClick={onGerenciar} className="ml-auto flex items-center gap-2 rounded border border-[var(--color-border)] px-3 py-1.5 text-xs font-semibold">
        <Settings className="h-4 w-4" />
        {t("itens.gerenciar")}
      </button>
      {(["bancada", "logistica"] as const).map((grupo) => (
        <section key={grupo} className={cartao}>
          <h3 className="text-sm font-bold">{t(`itens.${grupo}`)}</h3>
          {visiveis.filter((i) => i.grupo === grupo).map(desenhar)}
        </section>
      ))}
    </div>
  );
}
