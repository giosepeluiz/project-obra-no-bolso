// Equipamentos da obra e o formulário para adicionar um.
import { useState } from "react";
import { Check, Copy, Settings, Trash2, Wrench } from "lucide-react";
import type { CategoriaEquipamento, IdiomaApp, Obra } from "../tipos";
import type { EquipamentoPayload } from "../api/tauri";
import { formatarDataHora, traduzir } from "../i18n";
import { INSTALACOES, chaveInstalacao } from "./camposObra";
import { CampoEquipamento, type ApiCatalogo } from "./CampoEquipamento";
import { Anexos } from "./Anexos";
import { SECOES, secaoDe } from "./equipamentoGrupos";
import { BotaoIcone, DuplaConfirmacao, Modal, Vazio, botaoPrimario, campo, cartao, type Pedido } from "./ui";

interface Props {
  obra: Obra;
  idioma: IdiomaApp;
  categorias: CategoriaEquipamento[];
  usoCategorias: Record<string, number>;
  /** Categoria pré-escolhida do formulário aberto ("" = a primeira); null = fechado. */
  nova: string | null;
  onNova: (categoria: string | null) => void;
  onSalvarEquipamento: (payload: EquipamentoPayload, fotos?: string[]) => Promise<void>;
  onLerMiniaturaAnexo: (obraId: string, anexoId: string) => Promise<string>;
  catalogo: ApiCatalogo;
  onExcluirEquipamento: (eqId: string) => Promise<void>;
  onAbrirGerenciarCategorias: () => void;
}

const VAZIO = { nome: "", marca: "", modelo: "", medida: "", obs: "", fotos: [] as string[], instalacao: "", fornecido: false };

export function EquipamentosPainel(props: Props) {
  const { obra, idioma, nova, onNova } = props;
  const t = (k: string) => traduzir(idioma, k);
  const [f, setF] = useState(VAZIO);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [copiado, setCopiado] = useState(false);
  const mudar = (parte: Partial<typeof VAZIO>) => setF((a) => ({ ...a, ...parte }));

  const lista = obra.equipamentos.filter((e) => !e.excluidoEm);
  const categorias = props.categorias.filter((c) => !c.excluidoEm);
  // Dentro de cada secção, as mais usadas primeiro.
  const porUso = [...categorias].sort((a, b) => (props.usoCategorias[b.id] ?? 0) - (props.usoCategorias[a.id] ?? 0));
  const categoria = categorias.find((c) => c.id === nova) ?? categorias[0];
  const nomeMostrado = `${f.marca} ${f.modelo}`.trim() || f.nome;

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
      f.fotos.length > 0 ? f.fotos : undefined
    );
    setF(VAZIO);
    onNova(null);
  }

  return (
    <div className="flex flex-1 flex-col gap-3">
      <div className="flex justify-end">
        <BotaoIcone rotulo={t("equipamentos.gerenciar_categorias")} icone={Settings} onClick={props.onAbrirGerenciarCategorias} />
        {lista.length > 0 && <BotaoIcone rotulo={t("equipamentos.copiar_todos")} icone={copiado ? Check : Copy} onClick={() => void copiar()} />}
      </div>

      {SECOES.map((secao) => {
        const daSecao = lista.filter((e) => secaoDe(e.categoria, props.categorias) === secao);
        const sugeridas = porUso.filter((c) => secaoDe(c.id, props.categorias) === secao).slice(0, 4);
        return (
          <section key={secao} aria-label={t(`equipamentos.secao_${secao}`)} className="space-y-2">
            <div className="flex flex-wrap items-center gap-1.5 border-b border-[var(--color-border)] pb-1.5">
              <h3 className="mr-2 text-sm font-bold">{t(`equipamentos.secao_${secao}`)}</h3>
              {sugeridas.map((c) => (
                <button key={c.id} type="button" onClick={() => onNova(c.id)} className="cursor-pointer rounded-full border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-1 text-xs font-medium hover:border-[var(--color-primary)]">
                  + {c.rotulo}
                </button>
              ))}
            </div>
            {daSecao.length > 0 && (
              <ul className="grid grid-cols-[repeat(auto-fill,minmax(240px,1fr))] gap-3">
                {daSecao.map((e) => (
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
          </section>
        );
      })}
      {lista.length === 0 && <Vazio icone={Wrench} texto={t("equipamentos.vazio")} />}
      <Anexos obraId={obra.id} anexos={obra.anexos.filter((a) => !a.excluidoEm && /\.pdf$/i.test(a.nomeOriginal))} idioma={idioma} ler={props.onLerMiniaturaAnexo} />

      {nova !== null && (
        <Modal titulo={t("equipamentos.titulo")} fechar={t("comum.fechar")} onFechar={() => onNova(null)}>
          <select aria-label={t("equipamentos.tipo")} value={categoria?.id ?? ""} onChange={(e) => onNova(e.target.value)} className={campo}>
            {SECOES.map((secao) => (
              <optgroup key={secao} label={t(`equipamentos.secao_${secao}`)}>
                {categorias
                  .filter((c) => secaoDe(c.id, props.categorias) === secao)
                  .map((c) => (
                    <option key={c.id} value={c.id}>{c.rotulo}</option>
                  ))}
              </optgroup>
            ))}
          </select>
          <CampoEquipamento
            idioma={idioma}
            api={props.catalogo}
            nome={nomeMostrado}
            fotos={f.fotos.length}
            onNomeLido={(nome) => mudar({ nome })}
            onReconhecido={(item) => setF((a) => ({ ...a, marca: a.marca || item.marca, modelo: a.modelo || item.modelo }))}
            onFotos={(caminhos) => setF((a) => ({ ...a, fotos: [...a.fotos, ...caminhos] }))}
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
          <button type="button" disabled={!nomeMostrado} onClick={() => void adicionar()} className={`w-full ${botaoPrimario} disabled:opacity-50`}>
            {t("comum.adicionar")}
          </button>
        </Modal>
      )}
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
