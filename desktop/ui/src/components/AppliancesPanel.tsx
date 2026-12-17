// Equipamentos da obra e o formulário para adicionar um.
import { useState, useEffect } from "react";
import { Check, Copy, Pencil, Settings, Trash2, Wrench, Paperclip, Image, FileText } from "lucide-react";
import type { CategoriaEquipamento, Equipamento, IdiomaApp, Obra, ItemCatalogo } from "../types";
import type { EquipamentoPayload } from "../api/tauri";
import { formatarDataHora, traduzir } from "../i18n";
import { INSTALACOES, chaveInstalacaoCategoria, instalacoesDaCategoria } from "./jobFields";
import { CampoEquipamento, type ApiCatalogo } from "./ApplianceField";
import { CampoSugestoes } from "./SuggestionsField";
import { CatalogoJanela } from "./CatalogDialog";
import { filtrar, marcasDe, normalizar, unicos } from "./catalogSearch";
import { CATEGORIA_APP, camposDoItem, nomeEquipamento } from "./applianceName";
import { Anexos } from "./Attachments";
import { SECOES, secaoDe } from "./applianceGroups";
import { BotaoIcone, DuplaConfirmacao, SeloDrive, estadoDriveEquipamento, Modal, Vazio, botaoPrimario, campo, cartao, type Pedido, MenuAcao } from "./ui";

interface Props {
  obra: Obra;
  idioma: IdiomaApp;
  driveConectado?: boolean;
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
  ocultarLista?: boolean;
}

const VAZIO = { nome: "", marca: "", modelo: "", referencia: "", medida: "", obs: "", fotos: [] as string[], instalacao: "", fornecido: false };

export function EquipamentosPainel(props: Props) {
  const { obra, idioma, nova, onNova, driveConectado = false } = props;
  const t = (k: string) => traduzir(idioma, k);
  const [f, setF] = useState(VAZIO);
  const [editandoId, setEditandoId] = useState<string | null>(null);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [copiado, setCopiado] = useState(false);
  const [base, setBase] = useState<ItemCatalogo[]>([]);
  const [procurando, setProcurando] = useState(false);
  const [pdfs, setPdfs] = useState(0);
  const [avisoAnexo, setAvisoAnexo] = useState("");
  // A base é lida uma vez ao abrir a janela; escrever só filtra o que está em memória.
  useEffect(() => {
    if (nova === null) {
      setF(VAZIO);
      setEditandoId(null);
      setProcurando(false);
      setPdfs(0);
      setAvisoAnexo("");
      return;
    }
    void props.catalogo.listar().then((l) => setBase(unicos(l)), () => {});
  }, [nova === null]);
  const anexar = async (acao: () => Promise<void>) => {
    setAvisoAnexo("");
    try {
      await acao();
    } catch (e) {
      setAvisoAnexo(String(e));
    }
  };
  const mudar = (parte: Partial<typeof VAZIO>) => setF((a) => ({ ...a, ...parte }));

  const lista = obra.appliances.filter((e) => !e.deletedAt);
  const categoriasAtivas = props.categorias.filter((c) => !c.deletedAt);
  // Se "tomada-bancada" tiver sido removida das categorias mas for aberta pelo atalho, garante a opção selecionada.
  const categorias =
    nova === "tomada-bancada" && !categoriasAtivas.some((c) => c.id === "tomada-bancada")
      ? [
          ...categoriasAtivas,
          {
            id: "tomada-bancada",
            label: t("itens.f.tomada-bancada"),
            group: "Elétrica e instalações",
            factoryDefault: true,
            order: categoriasAtivas.length + 1,
            createdAt: "",
            updatedAt: "",
            updatedBy: "",
            version: 1,
            deletedAt: null,
          },
        ]
      : categoriasAtivas;
  // Dentro de cada secção, as mais usadas primeiro.
  // Os 5 tipos mais adicionados. Sem equipamentos ainda, não há atalhos.
  const maisUsadas = categorias
    .filter((c) => props.usoCategorias[c.id])
    .sort((a, b) => props.usoCategorias[b.id] - props.usoCategorias[a.id])
    .slice(0, 5);
  const categoria = categorias.find((c) => c.id === nova);
  const nomeMostrado = nomeEquipamento(f.marca, f.modelo, f.medida, f.referencia, categoria?.id ?? "") || f.nome;

  // A escolha de uma sugestão preenche tudo o que a base sabe, incluindo o tipo.
  const escolher = (item: ItemCatalogo) => {
    mudar(camposDoItem(item));
    const id = CATEGORIA_APP[item.category ?? ""];
    if (id && categorias.some((c) => c.id === id)) onNova(id);
  };

  const copiar = async () => {
    await navigator.clipboard
      ?.writeText(lista.map((e) => `${e.label} | ${e.brand} ${e.model} | ${e.reference} | ${e.cutoutSize} cm | ${e.notes}`).join("\n"))
      .catch(() => undefined);
    setCopiado(true);
    window.setTimeout(() => setCopiado(false), 2000);
  };

  const opcoesMarca = marcasDe(base)
    .filter((m) => normalizar(m).startsWith(normalizar(f.marca)))
    .map((m) => ({ id: m, titulo: m, escolher: () => mudar({ marca: m }) }));
  const opcoesItem = (consulta: string, marca: string, porReferencia = false) =>
    !consulta && !marca
      ? []
      : filtrar(base, consulta, marca)
          .filter((i) => !porReferencia || i.reference)
          .map((i) => ({
            id: `${i.brand}|${i.model}`,
            titulo: porReferencia ? (i.reference ?? "") : i.model,
            detalhe: [porReferencia ? `${i.brand} ${i.model}` : i.brand, i.cutout].filter(Boolean).join(" · "),
            escolher: () => escolher(i),
          }));
  const nomeCategoria = (id: string) => categorias.find((c) => c.id === CATEGORIA_APP[id])?.label ?? id;

  const abrirEdicao = (e: Equipamento) => {
    setEditandoId(e.id);
    setF({
      nome: "",
      marca: e.brand,
      modelo: e.model,
      referencia: e.reference,
      medida: e.cutoutSize,
      obs: e.notes,
      fotos: [],
      instalacao: e.installation,
      fornecido: e.origin === "company",
    });
    onNova(e.category);
  };

  const opcoesInstalacao = instalacoesDaCategoria(categoria?.id ?? "");

  async function salvarAgora() {
    await props.onSalvarEquipamento(
      {
        jobId: obra.id,
        applianceId: editandoId ?? undefined,
        category: categoria?.id ?? "",
        label: categoria?.label ?? "",
        brand: f.marca,
        // Texto livre fora do catálogo não se perde: vira o modelo.
        model: f.modelo.trim() || (f.nome.startsWith(f.marca) ? f.nome.slice(f.marca.length) : f.nome).trim(),
        reference: f.referencia,
        installation: f.instalacao,
        providedByCompany: f.fornecido,
        cutoutSize: f.medida,
        notes: f.obs,
      },
      f.fotos.length > 0 ? f.fotos : undefined
    );
    setF(VAZIO);
    setEditandoId(null);
    onNova(null);
  }

  function adicionar() {
    if (editandoId) {
      setPedido({
        pergunta: `${t("comum.editar")}: ${nomeMostrado}?`,
        agir: () => salvarAgora(),
      });
      return;
    }
    void salvarAgora();
  }

  return (
    <div className={props.ocultarLista ? "contents" : "flex flex-1 flex-col gap-3"}>
      {!props.ocultarLista && (
        <>
          <div className="flex justify-end">
            <BotaoIcone rotulo={t("equipamentos.gerenciar_categorias")} icone={Settings} onClick={props.onAbrirGerenciarCategorias} />
            {lista.length > 0 && <BotaoIcone rotulo={t("equipamentos.copiar_todos")} icone={copiado ? Check : Copy} onClick={() => void copiar()} />}
          </div>

          {maisUsadas.length > 0 && (
            <div className="flex flex-wrap items-center gap-1.5">
              {maisUsadas.map((c) => (
                <button key={c.id} type="button" onClick={() => onNova(c.id)} className="cursor-pointer rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-1.5 text-xs font-semibold hover:border-[var(--color-primary)] hover:bg-[var(--color-surface-muted)]">
                  + {c.label}
                </button>
              ))}
            </div>
          )}

          {SECOES.map((secao) => {
            const daSecao = lista.filter((e) => secaoDe(e.category, props.categorias) === secao);
            if (daSecao.length === 0) return null;
            return (
              <section key={secao} aria-label={t(`equipamentos.secao_${secao}`)} className="space-y-2">
                <h3 className="border-b border-[var(--color-border)] pb-1.5 text-sm font-bold">{t(`equipamentos.secao_${secao}`)}</h3>
                {daSecao.length > 0 && (
                  <ul className="grid grid-cols-[repeat(auto-fill,minmax(240px,1fr))] gap-3">
                    {daSecao.map((e) => (
                    <li key={e.id} className={`${cartao} flex items-start justify-between gap-2`}>
                      <div className="min-w-0 text-sm">
                        <p className="text-xs font-semibold text-[var(--color-muted-foreground)]">{e.label}</p>
                        <p className="font-bold break-words">{nomeEquipamento(e.brand, e.model, e.cutoutSize, e.reference, e.category) || "—"}</p>
                        {e.installation && <p>{INSTALACOES.includes(e.installation) ? t(chaveInstalacaoCategoria(e.installation, e.category)) : e.installation}</p>}
                        <p>{t(e.origin === "company" ? "equipamentos.fornecido_nos" : "equipamentos.fornecido_cliente")}</p>
                        {e.notes && <p className="text-[var(--color-muted-foreground)]">{e.notes}</p>}
                        <div className="mt-1 flex items-center gap-1.5">
                          <span className="text-[11px] text-[var(--color-muted-foreground)]">{formatarDataHora(e.createdAt, idioma)}</span>
                          {driveConectado && <SeloDrive estado={estadoDriveEquipamento(e)} t={t} />}
                        </div>
                      </div>
                      <div className="flex shrink-0 items-center">
                        <BotaoIcone rotulo={t("comum.editar")} icone={Pencil} onClick={() => abrirEdicao(e)} />
                        <BotaoIcone
                          rotulo={t("comum.excluir")}
                          icone={Trash2}
                          perigo
                          onClick={() => setPedido({ pergunta: t("equipamentos.confirmar_excluir"), agir: () => props.onExcluirEquipamento(e.id) })}
                        />
                      </div>
                    </li>
                    ))}
                  </ul>
                )}
              </section>
            );
          })}
          {lista.length === 0 && <Vazio icone={Wrench} texto={t("equipamentos.vazio")} />}
          <Anexos obraId={obra.id} anexos={obra.attachments.filter((a) => !a.deletedAt && /\.pdf$/i.test(a.originalName))} idioma={idioma} ler={props.onLerMiniaturaAnexo} />
        </>
      )}

      {nova !== null && (
        <Modal titulo={editandoId ? t("comum.editar") : t("equipamentos.titulo")} fechar={t("comum.fechar")} onFechar={() => (procurando ? setProcurando(false) : onNova(null))}>
          <div className="space-y-4 pt-1">
            <select
              aria-label={t("equipamentos.tipo")}
              value={categoria?.id ?? ""}
              onChange={(e) => {
                const novaCat = e.target.value;
                onNova(novaCat);
                if (f.instalacao && !instalacoesDaCategoria(novaCat).includes(f.instalacao)) {
                  mudar({ instalacao: "" });
                }
              }}
              className={campo}
            >
              <option value="">{t("equipamentos.tipo")}</option>
              {SECOES.map((secao) => (
                <optgroup key={secao} label={t(`equipamentos.secao_${secao}`)}>
                  {categorias
                    .filter((c) => secaoDe(c.id, categorias) === secao)
                    .map((c) => (
                      <option key={c.id} value={c.id}>{c.label}</option>
                    ))}
                </optgroup>
              ))}
            </select>
            <CampoEquipamento
              idioma={idioma}
              api={props.catalogo}
              nome={nomeMostrado}
              onProcurar={() => setProcurando(true)}
              onNomeLido={(nome) => mudar({ nome })}
              onReconhecido={(item) => (f.marca || f.modelo ? undefined : escolher(item))}
              onFotos={(caminhos) => setF((a) => ({ ...a, fotos: [...a.fotos, ...caminhos] }))}
            />
            <div className="grid grid-cols-2 gap-3">
              <CampoSugestoes rotulo={t("equipamentos.marca")} valor={f.marca} onMudar={(marca) => mudar({ marca })} opcoes={opcoesMarca} />
              <CampoSugestoes rotulo={t("equipamentos.modelo")} valor={f.modelo} onMudar={(modelo) => mudar({ modelo })} opcoes={opcoesItem(f.modelo, f.marca)} />
            </div>
            <CampoSugestoes rotulo={t("equipamentos.referencia")} valor={f.referencia} onMudar={(referencia) => mudar({ referencia })} opcoes={opcoesItem(f.referencia, "", true)} />
            <input aria-label={t("equipamentos.medida_corte_cm")} placeholder={t("equipamentos.medida_corte_cm")} value={f.medida} onChange={(e) => mudar({ medida: e.target.value })} className={campo} />
            <select aria-label={t("campo.instalacao")} value={f.instalacao} onChange={(e) => mudar({ instalacao: e.target.value })} className={campo}>
              <option value="">{t("campo.instalacao")}</option>
              {f.instalacao && !opcoesInstalacao.includes(f.instalacao) && (
                <option value={f.instalacao}>{INSTALACOES.includes(f.instalacao) ? t(chaveInstalacaoCategoria(f.instalacao, categoria?.id ?? "")) : f.instalacao}</option>
              )}
              {opcoesInstalacao.map((i) => (
                <option key={i} value={i}>{t(chaveInstalacaoCategoria(i, categoria?.id ?? ""))}</option>
              ))}
            </select>
            <input aria-label={t("equipamentos.observacao")} placeholder={t("equipamentos.observacao")} value={f.obs} onChange={(e) => mudar({ obs: e.target.value })} className={campo} />
            <fieldset className="flex flex-wrap items-center gap-x-5 gap-y-2 pt-1 text-sm">
              <legend className="mb-2 font-semibold">{t("equipamentos.quem_fornece")}</legend>
              {[false, true].map((nos) => (
                <label key={String(nos)} className="flex cursor-pointer items-center gap-1.5">
                  <input type="radio" name="quem-fornece" checked={f.fornecido === nos} onChange={() => mudar({ fornecido: nos })} />
                  {t(nos ? "equipamentos.fornece_nos" : "equipamentos.fornece_cliente")}
                </label>
              ))}
            </fieldset>
            {(f.fotos.length > 0 || pdfs > 0) && (
              <p className="text-xs text-[var(--color-muted-foreground)]">
                {f.fotos.length > 0 && `${t("equipamentos.fotos_n")}: ${f.fotos.length} `}
                {pdfs > 0 && `PDF: ${pdfs}`}
              </p>
            )}
            {avisoAnexo && <p role="alert" className="text-xs text-[var(--status-err-fg)]">{avisoAnexo}</p>}
            <div className="flex gap-2 pt-2">
              <button type="button" disabled={!nomeMostrado || !categoria} onClick={() => adicionar()} className={`flex-1 ${botaoPrimario} disabled:opacity-50`}>
                {t(editandoId ? "comum.confirmar" : "comum.adicionar")}
              </button>
              <MenuAcao
                estreito
                rotulo={t("anexo.anexar")}
                icone={Paperclip}
                itens={[
                  { rotulo: t("anexo.fotos"), icone: Image, agir: () => void anexar(async () => { const c = await props.catalogo.escolherFotos(); setF((a) => ({ ...a, fotos: [...a.fotos, ...c] })); }) },
                  { rotulo: t("anexo.pdf"), icone: FileText, agir: () => void anexar(async () => { const n = await props.catalogo.anexarPdf(); setPdfs((v) => v + n); }) },
                ]}
              />
            </div>
          </div>
        </Modal>
      )}
      {nova !== null && procurando && (
        <CatalogoJanela
          idioma={idioma}
          lista={base}
          nomeCategoria={nomeCategoria}
          onFechar={() => setProcurando(false)}
          onEscolher={(item) => {
            escolher(item);
            setProcurando(false);
          }}
        />
      )}
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
