// Equipamentos da obra e o formulário para adicionar um.
import { useState } from "react";
import { Check, Copy, Settings, Trash2, Wrench } from "lucide-react";
import type { CategoriaEquipamento, IdiomaApp, Obra } from "../tipos";
import type { EquipamentoPayload } from "../api/tauri";
import { formatarDataHora, traduzir } from "../i18n";
import { INSTALACOES, chaveInstalacao } from "./camposObra";
import { CampoEquipamento, type ApiCatalogo } from "./CampoEquipamento";
import { BotaoIcone, DuplaConfirmacao, Modal, Vazio, botaoPrimario, campo, cartao, type Pedido } from "./ui";

interface Props {
  obra: Obra;
  idioma: IdiomaApp;
  categorias: CategoriaEquipamento[];
  usoCategorias: Record<string, number>;
  /** Categoria pré-escolhida do formulário aberto ("" = a primeira); null = fechado. */
  nova: string | null;
  onNova: (categoria: string | null) => void;
  onSalvarEquipamento: (payload: EquipamentoPayload, foto?: string) => Promise<void>;
  catalogo: ApiCatalogo;
  onExcluirEquipamento: (eqId: string) => Promise<void>;
  onAbrirGerenciarCategorias: () => void;
}

const VAZIO = { nome: "", marca: "", modelo: "", medida: "", obs: "", foto: "", instalacao: "", fornecido: false };

export function EquipamentosPainel(props: Props) {
  const { obra, idioma, nova, onNova } = props;
  const t = (k: string) => traduzir(idioma, k);
  const [f, setF] = useState(VAZIO);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [copiado, setCopiado] = useState(false);
  const mudar = (parte: Partial<typeof VAZIO>) => setF((a) => ({ ...a, ...parte }));

  const lista = obra.equipamentos.filter((e) => !e.excluidoEm);
  const categorias = props.categorias.filter((c) => !c.excluidoEm);
  const maisUsadas = [...categorias]
    .sort((a, b) => (props.usoCategorias[b.id] ?? 0) - (props.usoCategorias[a.id] ?? 0))
    .slice(0, 4);
  const categoria = categorias.find((c) => c.id === nova) ?? categorias[0];

  const copiar = async () => {
    await navigator.clipboard
      ?.writeText(lista.map((e) => `${e.rotulo} | ${e.marca} ${e.modelo} | ${e.medidaCorte} cm | ${e.observacao}`).join("\n"))
      .catch(() => undefined);
    setCopiado(true);
    window.setTimeout(() => setCopiado(false), 2000);
  };

  async function adicionar() {
    await props.onSalvarEquipamento(
      {
        obraId: obra.id,
        categoria: categoria?.id ?? "",
        rotulo: categoria?.rotulo ?? "",
        marca: f.marca,
        // Texto livre fora do catálogo não se perde: vira o modelo.
        modelo: f.modelo.trim() || (f.nome.startsWith(f.marca) ? f.nome.slice(f.marca.length) : f.nome).trim(),
        referencia: "",
        instalacao: f.instalacao,
        origemFornecido: f.fornecido,
        medidaCorte: f.medida,
        observacao: f.obs,
      },
      f.foto || undefined
    );
    setF(VAZIO);
    onNova(null);
  }

  return (
    <div className="flex flex-1 flex-col gap-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap gap-1.5">
          {maisUsadas.map((c) => (
            <button key={c.id} type="button" onClick={() => onNova(c.id)} className="cursor-pointer rounded-full border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-1.5 text-xs font-medium hover:border-[var(--color-primary)]">
              + {c.rotulo}
            </button>
          ))}
        </div>
        <div className="flex">
          <BotaoIcone rotulo={t("equipamentos.gerenciar_categorias")} icone={Settings} onClick={props.onAbrirGerenciarCategorias} />
          {lista.length > 0 && <BotaoIcone rotulo={t("equipamentos.copiar_todos")} icone={copiado ? Check : Copy} onClick={() => void copiar()} />}
        </div>
      </div>

      {lista.length === 0 ? (
        <Vazio icone={Wrench} texto={t("equipamentos.vazio")} />
      ) : (
        <ul className="grid grid-cols-[repeat(auto-fill,minmax(240px,1fr))] gap-3">
          {lista.map((e) => (
            <li key={e.id} className={`${cartao} flex items-start justify-between gap-2`}>
              <div className="min-w-0 text-sm">
                <p className="text-xs font-semibold text-[var(--color-muted-foreground)]">{e.rotulo}</p>
                <p className="font-bold break-words">{`${e.marca} ${e.modelo}`.trim() || "—"}</p>
                {e.medidaCorte && <p>{e.medidaCorte} cm</p>}
                {e.instalacao && <p>{INSTALACOES.includes(e.instalacao) ? t(chaveInstalacao(e.instalacao)) : e.instalacao}</p>}
                {e.observacao && <p className="text-[var(--color-muted-foreground)]">{e.observacao}</p>}
                <p className="mt-1 text-[11px] text-[var(--color-muted-foreground)]">{formatarDataHora(e.criadoEm, idioma)}</p>
              </div>
              <BotaoIcone
                rotulo={t("comum.excluir")}
                icone={Trash2}
                perigo
                onClick={() => setPedido({ pergunta: t("equipamentos.confirmar_excluir"), agir: () => props.onExcluirEquipamento(e.id) })}
              />
            </li>
          ))}
        </ul>
      )}

      {nova !== null && (
        <Modal titulo={t("equipamentos.titulo")} fechar={t("comum.fechar")} onFechar={() => onNova(null)}>
          <select aria-label={t("equipamentos.rotulo")} value={categoria?.id ?? ""} onChange={(e) => onNova(e.target.value)} className={campo}>
            {categorias.map((c) => (
              <option key={c.id} value={c.id}>
                {c.rotulo} ({c.grupo})
              </option>
            ))}
          </select>
          <CampoEquipamento
            idioma={idioma}
            api={props.catalogo}
            nome={f.nome}
            onNome={(nome) => mudar({ nome })}
            onFoto={(foto) => mudar({ foto })}
            onEscolhido={(item) => item && mudar({ marca: item.marca, modelo: item.modelo })}
          />
          <div className="grid grid-cols-2 gap-2">
            <input aria-label={t("equipamentos.marca")} placeholder={t("equipamentos.marca")} value={f.marca} onChange={(e) => mudar({ marca: e.target.value })} className={campo} />
            <input aria-label={t("equipamentos.modelo")} placeholder={t("equipamentos.modelo")} value={f.modelo} onChange={(e) => mudar({ modelo: e.target.value })} className={campo} />
          </div>
          <input aria-label={t("equipamentos.medida_corte_cm")} placeholder={t("equipamentos.medida_corte_cm")} inputMode="decimal" value={f.medida} onChange={(e) => mudar({ medida: e.target.value })} className={campo} />
          <select aria-label={t("campo.instalacao")} value={f.instalacao} onChange={(e) => mudar({ instalacao: e.target.value })} className={campo}>
            <option value="">{t("campo.instalacao")}: —</option>
            {INSTALACOES.map((i) => (
              <option key={i} value={i}>{t(chaveInstalacao(i))}</option>
            ))}
          </select>
          <input aria-label={t("equipamentos.observacao")} placeholder={t("equipamentos.observacao")} value={f.obs} onChange={(e) => mudar({ obs: e.target.value })} className={campo} />
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={f.fornecido} onChange={(e) => mudar({ fornecido: e.target.checked })} />
            {t("equipamentos.origem_fornecido")}
          </label>
          <button type="button" onClick={() => void adicionar()} className={`w-full ${botaoPrimario}`}>
            {t("comum.adicionar")}
          </button>
        </Modal>
      )}
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
