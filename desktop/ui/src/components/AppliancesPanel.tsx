// Equipamentos da obra: lista com indicador de fotos, edição com base editável, grupo colapsável e nota vinculada.
import { useEffect, useRef, useState } from "react";
import {
  ICONES_EQUIPAMENTO, IcoAjustes, IcoBancadaEquip, IcoCamera, IcoCerto, IcoClipe, IcoCopiar,
  IcoDesfazer, IcoDocumento, IcoImagem, IcoLapis, IcoLixo, IcoNota,
  IcoProibido, IcoVBaixo, IcoVDir,
} from "../icons";
import type { CategoriaEquipamento, Equipamento, EquipamentoNoApartamento, IdiomaApp, ItemCatalogo, Obra, TipoNota } from "../types";
import type { EquipamentoPayload } from "../api/tauri";
import { formatarDataHora, traduzir } from "../i18n";
import { INSTALACOES, chaveInstalacaoCategoria, instalacoesDaCategoria } from "./jobFields";
import { CampoEquipamento, type ApiCatalogo } from "./ApplianceField";
import { CampoSugestoes } from "./SuggestionsField";
import { CatalogoJanela } from "./CatalogDialog";
import { filtrar, marcasDe, normalizar, unicos } from "./catalogSearch";
import { CATEGORIA_APP, camposDoItem, nomeEquipamento } from "./applianceName";
import { Anexos, type AcoesAnexo } from "./Attachments";
import { SECOES, secaoDe } from "./applianceGroups";
import { equipamentosDoApartamento } from "../data/building";
import { DicaHeranca, Selo } from "./InheritanceMark";
import {
  BotaoIcone, DuplaConfirmacao, MenuAcao, Modal, SeloDrive, Vazio,
  botaoPrimario, botaoSecundario, campo, campoArea, cartao, estadoDriveEquipamento, type Pedido,
} from "./ui";

/** Ícone do tipo de equipamento; os tipos criados pela pessoa usam o da bancada. */
function IconeTipo({ id, className }: { id: string; className: string }) {
  const Desenho = ICONES_EQUIPAMENTO[id] ?? IcoBancadaEquip;
  return <Desenho className={className} />;
}

interface Props {
  obra: Obra;
  /** Preenchido num apartamento: os equipamentos do prédio também valem aqui. */
  predio?: Obra | null;
  /** Prédio com apartamentos: avisa que a lista vale para todos. */
  valeParaTodos?: boolean;
  onMarcarNoApartamento?: (equipamentoId: string, modo: EquipamentoNoApartamento) => Promise<Obra>;
  idioma: IdiomaApp;
  driveConectado?: boolean;
  categorias: CategoriaEquipamento[];
  usoCategorias: Record<string, number>;
  /** Categoria pré-escolhida do formulário aberto ("" = a primeira); null = fechado. */
  nova: string | null;
  onNova: (categoria: string | null) => void;
  onSalvarEquipamento: (payload: EquipamentoPayload, fotos?: string[]) => Promise<void>;
  onLerFotoUrl?: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  onVerFotosCategoria?: (categoriaId: string) => void;
  onAdicionarNota?: (tipo: TipoNota, texto: string, comoAcesso: boolean) => Promise<Obra | void>;
  onEditarNota?: (notaId: string, texto: string) => Promise<void>;
  onLerMiniaturaAnexo: (obraId: string, anexoId: string) => Promise<string>;
  /** Abrir, baixar e copiar os PDFs digitalizados nos equipamentos. */
  acoesAnexo?: AcoesAnexo;
  catalogo: ApiCatalogo;
  onExcluirEquipamento: (eqId: string) => Promise<void>;
  onAbrirGerenciarCategorias: () => void;
  ocultarLista?: boolean;
}

const VAZIO = {
  nome: "",
  marca: "",
  modelo: "",
  referencia: "",
  medida: "",
  obs: "",
  notaId: "" as string,
  fotos: [] as string[],
  instalacao: "",
  fornecido: false,
};

export function EquipamentosPainel(props: Props) {
  const { obra, predio = null, idioma, nova, onNova, driveConectado = false } = props;
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [f, setF] = useState(VAZIO);
  const [editandoId, setEditandoId] = useState<string | null>(null);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [copiado, setCopiado] = useState(false);
  const [base, setBase] = useState<ItemCatalogo[]>([]);
  const [procurando, setProcurando] = useState(false);
  const [infoAberta, setInfoAberta] = useState(false);
  const [modalNota, setModalNota] = useState(false);
  const [textoNota, setTextoNota] = useState("");
  const [pdfs, setPdfs] = useState(0);
  const [avisoAnexo, setAvisoAnexo] = useState("");
  const [thumbs, setThumbs] = useState<Record<string, string>>({});

  useEffect(() => {
    if (nova === null) {
      setF(VAZIO);
      setEditandoId(null);
      setProcurando(false);
      setInfoAberta(false);
      setModalNota(false);
      setTextoNota("");
      setPdfs(0);
      setAvisoAnexo("");
      return;
    }
    void props.catalogo.listar().then((l) => setBase(unicos(l)), () => {});
  }, [nova === null]);

  const equipAtual = editandoId ? obra.appliances.find((e) => e.id === editandoId && !e.deletedAt) : undefined;
  // Se chegar uma mudança do outro aparelho com o formulário aberto, o programa junta as duas.
  const versaoAberta = useRef<number | undefined>(undefined);
  useEffect(() => {
    versaoAberta.current = equipAtual?.version;
  }, [editandoId]);
  const fotosDoEquipamento = (equipAtual?.photos ?? []).filter((pid) =>
    obra.photos.some((p) => p.id === pid && !p.deletedAt)
  );

  useEffect(() => {
    if (!props.onLerFotoUrl || fotosDoEquipamento.length === 0) return;
    let vivo = true;
    for (const pid of fotosDoEquipamento.slice(0, 4)) {
      void props.onLerFotoUrl(obra.id, pid, true).then(
        (u) => vivo && u && setThumbs((prev) => ({ ...prev, [pid]: u })),
        () => {}
      );
    }
    return () => {
      vivo = false;
    };
  }, [obra.id, fotosDoEquipamento.join(",")]);

  const anexar = async (acao: () => Promise<void>) => {
    setAvisoAnexo("");
    try {
      await acao();
    } catch (e) {
      setAvisoAnexo(String(e));
    }
  };
  const mudar = (parte: Partial<typeof VAZIO>) => setF((a) => ({ ...a, ...parte }));

  const lista = predio ? equipamentosDoApartamento(obra, predio) : obra.appliances.filter((e) => !e.deletedAt);
  // Do prédio, sem nada próprio aqui: só se vê, até ser marcado como diferente.
  const herdado = (e: Equipamento) => Boolean(predio) && !obra.appliances.some((p) => p.id === e.id);
  const trocaDoPredio = (e: Equipamento) =>
    Boolean(e.replacesApplianceId && predio?.appliances.some((p) => p.id === e.replacesApplianceId && !p.deletedAt));
  const ausentes = predio ? predio.appliances.filter((e) => !e.deletedAt && obra.hiddenAppliances?.includes(e.id)) : [];
  const categoriasAtivas = props.categorias.filter((c) => !c.deletedAt);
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

  const maisUsadas = categorias
    .filter((c) => props.usoCategorias[c.id])
    .sort((a, b) => props.usoCategorias[b.id] - props.usoCategorias[a.id])
    .slice(0, 5);
  const categoria = categorias.find((c) => c.id === nova);
  const nomeBaseCalculado = nomeEquipamento(f.marca, f.modelo, f.medida, f.referencia, categoria?.id ?? "");
  const nomeMostrado = f.nome || nomeBaseCalculado;

  const escolher = (item: ItemCatalogo) => {
    const campos = camposDoItem(item);
    mudar({
      ...campos,
      nome: nomeEquipamento(campos.marca, campos.modelo, campos.medida, campos.referencia, CATEGORIA_APP[item.category ?? ""] ?? categoria?.id ?? ""),
    });
    const id = CATEGORIA_APP[item.category ?? ""];
    if (id && categorias.some((c) => c.id === id)) onNova(id);
  };

  const opcoesNomeBase = !nomeMostrado.trim()
    ? []
    : filtrar(base, nomeMostrado, "").slice(0, 10).map((item) => ({
        id: `${item.brand}|${item.model}|${item.reference}`,
        titulo: `${item.brand} ${item.model}`.trim(),
        detalhe: [item.cutout, item.reference].filter(Boolean).join(" · "),
        item,
      }));

  const copiar = async () => {
    await navigator.clipboard
      ?.writeText(lista.map((e) => `${e.label} | ${e.brand} ${e.model} | ${e.reference} | ${e.cutoutSize} cm | ${e.notes}`).join("\n"))
      .catch(() => undefined);
    setCopiado(true);
    window.setTimeout(() => setCopiado(false), 2000);
  };

  const opcoesMarca = marcasDe(base)
    .filter((m) => normalizar(m).startsWith(normalizar(f.marca)))
    .map((m) => ({ id: m, titulo: m, escolher: () => mudar({ marca: m, nome: "" }) }));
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
    const notaVinculada = e.noteId ? obra.notes.find((n) => n.id === e.noteId && !n.deletedAt) : undefined;
    setEditandoId(e.id);
    setF({
      nome: nomeEquipamento(e.brand, e.model, e.cutoutSize, e.reference, e.category),
      marca: e.brand,
      modelo: e.model,
      referencia: e.reference,
      medida: e.cutoutSize,
      obs: notaVinculada?.text ?? e.notes,
      notaId: e.noteId ?? "",
      fotos: [],
      instalacao: e.installation,
      fornecido: e.origin === "company",
    });
    setInfoAberta(Boolean(e.brand || e.model || e.reference));
    onNova(e.category);
  };

  /** Copia o do prédio para um próprio deste apartamento e abre-o para editar. */
  const tornarDiferente = async (e: Equipamento) => {
    const nova = await props.onMarcarNoApartamento?.(e.id, "different");
    const proprio = nova?.appliances.find((p) => !p.deletedAt && p.replacesApplianceId === e.id);
    if (proprio) abrirEdicao(proprio);
  };

  const opcoesInstalacao = instalacoesDaCategoria(categoria?.id ?? "");

  async function salvarNotaEquipamento() {
    const limpo = textoNota.trim();
    if (!limpo) return;
    if (f.notaId && props.onEditarNota) {
      await props.onEditarNota(f.notaId, limpo);
      mudar({ obs: limpo });
    } else if (props.onAdicionarNota) {
      const prefixo = categoria?.label || nomeMostrado || t("equipamentos.titulo");
      const textoFinal = limpo.startsWith(prefixo) ? limpo : `${prefixo}: ${limpo}`;
      const obraAtualizada = await props.onAdicionarNota("note", textoFinal, false);
      const novaNota = obraAtualizada?.notes
        .filter((n) => !n.deletedAt)
        .slice()
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt))[0];
      mudar({ obs: limpo, notaId: novaNota?.id ?? f.notaId });
    } else {
      mudar({ obs: limpo });
    }
    setModalNota(false);
  }

  async function salvarAgora() {
    await props.onSalvarEquipamento(
      {
        jobId: obra.id,
        applianceId: editandoId ?? undefined,
        openedVersion: editandoId ? versaoAberta.current : undefined,
        category: categoria?.id ?? "",
        label: categoria?.label ?? "",
        brand: f.marca,
        model: f.modelo.trim() || (f.nome.startsWith(f.marca) ? f.nome.slice(f.marca.length) : f.nome).trim(),
        reference: f.referencia,
        installation: f.instalacao,
        providedByCompany: f.fornecido,
        cutoutSize: f.medida,
        notes: f.obs,
        noteId: f.notaId || undefined,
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
            <BotaoIcone rotulo={t("equipamentos.gerenciar_categorias")} icone={IcoAjustes} onClick={props.onAbrirGerenciarCategorias} />
            {lista.length > 0 && <BotaoIcone rotulo={t("equipamentos.copiar_todos")} icone={copiado ? IcoCerto : IcoCopiar} onClick={() => void copiar()} />}
          </div>

          {(predio || props.valeParaTodos) && <DicaHeranca texto={t(predio ? "predio.segue" : "predio.vale_todos")} />}

          {maisUsadas.length > 0 && (
            <div className="flex flex-wrap items-center gap-1.5">
              {maisUsadas.map((c) => (
                <button key={c.id} type="button" onClick={() => onNova(c.id)} className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-1.5 text-xs font-semibold hover:border-[var(--color-primary)] hover:bg-[var(--color-surface-muted)]">
                  <IconeTipo id={c.id} className="h-4 w-4 text-[var(--color-primary)]" />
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
                <ul className="grid grid-cols-[repeat(auto-fill,minmax(250px,1fr))] gap-3">
                  {daSecao.map((e) => {
                    const doPredio = herdado(e);
                    const dona = doPredio && predio ? predio : obra; // onde estão as fotos e os PDFs
                    const qtdFotos = (e.photos ?? []).filter((pid) => dona.photos.some((p) => p.id === pid && !p.deletedAt)).length;
                    const pdfsEq = dona.attachments.filter((a) => !a.deletedAt && a.applianceId === e.id);
                    return (
                      <li key={e.id} className={`${cartao} flex items-start justify-between gap-2`}>
                        <span className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-[var(--color-surface-muted)] text-[var(--color-primary)]">
                          <IconeTipo id={e.category} className="h-6 w-6" />
                        </span>
                        <div className="min-w-0 flex-1 text-sm">
                          <p className="text-xs font-semibold text-[var(--color-muted-foreground)]">{e.label}</p>
                          <p className="font-bold break-words">{nomeEquipamento(e.brand, e.model, e.cutoutSize, e.reference, e.category) || "—"}</p>
                          {predio && (
                            <Selo destaque={!doPredio}>{t(doPredio ? "predio.igual" : e.replacesApplianceId ? "predio.diferente" : "predio.so_aqui")}</Selo>
                          )}
                          {e.installation && <p>{INSTALACOES.includes(e.installation) ? t(chaveInstalacaoCategoria(e.installation, e.category)) : e.installation}</p>}
                          <p>{t(e.origin === "company" ? "equipamentos.fornecido_nos" : "equipamentos.fornecido_cliente")}</p>
                          {e.notes && <p className="text-[var(--color-muted-foreground)]">{e.notes}</p>}
                          <div className="mt-1.5 flex flex-wrap items-center gap-2">
                            <span className="text-[11px] text-[var(--color-muted-foreground)]">{formatarDataHora(e.createdAt, idioma)}</span>
                            {qtdFotos + pdfsEq.length > 0 && (
                              <button
                                type="button"
                                disabled={doPredio}
                                onClick={() => props.onVerFotosCategoria?.(e.category)}
                                className="inline-flex cursor-pointer disabled:cursor-default items-center gap-1 rounded-md bg-[var(--status-info-bg)] px-2 py-0.5 text-[11px] font-semibold text-[var(--status-info-fg)] hover:opacity-90"
                              >
                                {pdfsEq.length > 0 ? <IcoClipe className="h-3 w-3" aria-hidden="true" /> : <IcoCamera className="h-3 w-3" aria-hidden="true" />}
                                <span>{rotuloAnexosEquipamento(qtdFotos, pdfsEq.length, t)}</span>
                              </button>
                            )}
                            {driveConectado && <SeloDrive estado={estadoDriveEquipamento(e)} t={t} />}
                          </div>
                        </div>
                        <div className="flex shrink-0 items-center">
                          {doPredio ? (
                            <>
                              <BotaoIcone rotulo={t("predio.marcar_diferente")} icone={IcoLapis} onClick={() => void tornarDiferente(e)} />
                              <BotaoIcone rotulo={t("predio.nao_tem")} icone={IcoProibido} onClick={() => void props.onMarcarNoApartamento?.(e.id, "none")} />
                            </>
                          ) : (
                            <>
                              <BotaoIcone rotulo={t("comum.editar")} icone={IcoLapis} onClick={() => abrirEdicao(e)} />
                              {trocaDoPredio(e) ? (
                                <BotaoIcone
                                  rotulo={t("predio.voltar_igual")}
                                  icone={IcoDesfazer}
                                  onClick={() => setPedido({ pergunta: t("predio.confirmar_igual"), agir: async () => void (await props.onMarcarNoApartamento?.(e.replacesApplianceId!, "same")) })}
                                />
                              ) : (
                                <BotaoIcone
                                  rotulo={t("comum.excluir")}
                                  icone={IcoLixo}
                                  perigo
                                  onClick={() => setPedido({ pergunta: t("equipamentos.confirmar_excluir"), agir: () => props.onExcluirEquipamento(e.id) })}
                                />
                              )}
                            </>
                          )}
                        </div>
                      </li>
                    );
                  })}
                </ul>
              </section>
            );
          })}
          {lista.length === 0 && ausentes.length === 0 && <Vazio icone={IcoBancadaEquip} texto={t("equipamentos.vazio")} />}
          {ausentes.length > 0 && (
            <section aria-label={t("predio.nao_tem")} className="space-y-2">
              <h3 className="border-b border-[var(--color-border)] pb-1.5 text-sm font-bold">{t("predio.nao_tem")}</h3>
              <ul className="space-y-1">
                {ausentes.map((e) => (
                  <li key={e.id} className="flex flex-wrap items-center justify-between gap-2 text-sm">
                    <span className="min-w-0 text-[var(--color-muted-foreground)] line-through">
                      {e.label}: {nomeEquipamento(e.brand, e.model, e.cutoutSize, e.reference, e.category) || "—"}
                    </span>
                    <button
                      type="button"
                      aria-label={`${t("predio.voltar_igual")}: ${e.label}`}
                      onClick={() => void props.onMarcarNoApartamento?.(e.id, "same")}
                      className={`${botaoSecundario} inline-flex items-center gap-1.5`}
                    >
                      <IcoDesfazer className="h-3.5 w-3.5" aria-hidden="true" />
                      {t("predio.voltar_igual")}
                    </button>
                  </li>
                ))}
              </ul>
            </section>
          )}
          {/* PDFs digitalizados nos equipamentos, como fotos de cada um. */}
          {lista.map((e) => {
            const pdfs = obra.attachments.filter((a) => !a.deletedAt && a.applianceId === e.id);
            if (pdfs.length === 0) return null;
            return (
              <section key={`pdf-${e.id}`} className="space-y-1.5">
                <h4 className="text-xs font-semibold text-[var(--color-muted-foreground)]">{nomeEquipamento(e.brand, e.model, e.cutoutSize, e.reference, e.category) || e.label}</h4>
                <Anexos obraId={obra.id} anexos={pdfs} idioma={idioma} ler={props.onLerMiniaturaAnexo} {...props.acoesAnexo} />
              </section>
            );
          })}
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
              opcoes={opcoesNomeBase}
              onMudarNome={(nome) => mudar({ nome })}
              onEscolherBase={(item) => escolher(item)}
              onProcurar={() => setProcurando(true)}
              onNomeLido={(nome) => mudar({ nome })}
              onReconhecido={escolher}
              onFotos={(caminhos) => setF((a) => ({ ...a, fotos: [...a.fotos, ...caminhos] }))}
            />

            <div className="rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)]/35">
              <button
                type="button"
                aria-expanded={infoAberta}
                onClick={() => setInfoAberta((v) => !v)}
                className="flex w-full cursor-pointer items-center justify-between px-3 py-2 text-xs font-semibold text-[var(--color-foreground)]"
              >
                <span>{t("equipamentos.adicionar_informacoes")}</span>
                {infoAberta ? <IcoVBaixo className="h-4 w-4" aria-hidden="true" /> : <IcoVDir className="h-4 w-4" aria-hidden="true" />}
              </button>
              {infoAberta && (
                <div className="space-y-3 border-t border-[var(--color-border)] p-3">
                  <div className="grid grid-cols-2 gap-3">
                    <CampoSugestoes rotulo={t("equipamentos.marca")} valor={f.marca} onMudar={(marca) => mudar({ marca, nome: "" })} opcoes={opcoesMarca} />
                    <CampoSugestoes rotulo={t("equipamentos.modelo")} valor={f.modelo} onMudar={(modelo) => mudar({ modelo, nome: "" })} opcoes={opcoesItem(f.modelo, f.marca)} />
                  </div>
                  <CampoSugestoes rotulo={t("equipamentos.referencia")} valor={f.referencia} onMudar={(referencia) => mudar({ referencia, nome: "" })} opcoes={opcoesItem(f.referencia, "", true)} />
                </div>
              )}
            </div>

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

            <div className="flex items-center justify-between gap-2 rounded-lg border border-[var(--color-border)] px-3 py-2">
              <div className="min-w-0 flex-1">
                <p className="text-xs font-semibold text-[var(--color-muted-foreground)]">{t("notas.tipo_nota")}</p>
                <p className="truncate text-sm">{f.obs || t("notas.placeholder")}</p>
              </div>
              <BotaoIcone
                suave
                ativo={Boolean(f.obs)}
                rotulo={t("notas.tipo_nota")}
                icone={IcoNota}
                onClick={() => {
                  setTextoNota(f.obs);
                  setModalNota(true);
                }}
              />
            </div>

            <fieldset className="flex flex-wrap items-center gap-x-5 gap-y-2 pt-1 text-sm">
              <legend className="mb-2 font-semibold">{t("equipamentos.quem_fornece")}</legend>
              {[false, true].map((nos) => (
                <label key={String(nos)} className="flex cursor-pointer items-center gap-1.5">
                  <input type="radio" name="quem-fornece" checked={f.fornecido === nos} onChange={() => mudar({ fornecido: nos })} />
                  {t(nos ? "equipamentos.fornece_nos" : "equipamentos.fornece_cliente")}
                </label>
              ))}
            </fieldset>

            {fotosDoEquipamento.length > 0 && (
              <div className="space-y-1.5">
                <div className="flex items-center justify-between text-xs text-[var(--color-muted-foreground)]">
                  <span>{t("equipamentos.fotos_qtd", { n: fotosDoEquipamento.length })}</span>
                  <button
                    type="button"
                    onClick={() => {
                      const catId = categoria?.id ?? equipAtual?.category ?? "";
                      onNova(null);
                      if (catId) props.onVerFotosCategoria?.(catId);
                    }}
                    className="cursor-pointer font-semibold text-[var(--color-primary)] hover:underline"
                  >
                    {t("equipamentos.ver_fotos")}
                  </button>
                </div>
                <div className="grid grid-cols-4 gap-2">
                  {fotosDoEquipamento.slice(0, 4).map((pid, idx) => {
                    const extras = idx === 3 ? fotosDoEquipamento.length - 4 : 0;
                    const thumb = thumbs[pid];
                    return (
                      <button
                        key={pid}
                        type="button"
                        onClick={() => {
                          const catId = categoria?.id ?? equipAtual?.category ?? "";
                          onNova(null);
                          if (catId) props.onVerFotosCategoria?.(catId);
                        }}
                        className="relative aspect-square cursor-pointer overflow-hidden rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)]"
                      >
                        {thumb && <img src={thumb} alt="" className="h-full w-full object-cover" />}
                        {extras > 0 && (
                          <span className="absolute inset-0 flex items-center justify-center bg-black/60 text-sm font-bold text-white">
                            +{extras}
                          </span>
                        )}
                      </button>
                    );
                  })}
                </div>
              </div>
            )}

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
                icone={IcoClipe}
                itens={[
                  { rotulo: t("anexo.fotos"), icone: IcoImagem, agir: () => void anexar(async () => { const c = await props.catalogo.escolherFotos(); setF((a) => ({ ...a, fotos: [...a.fotos, ...c] })); }) },
                  { rotulo: t("anexo.pdf"), icone: IcoDocumento, agir: () => void anexar(async () => { const n = await props.catalogo.anexarPdf(); setPdfs((v) => v + n); }) },
                ]}
              />
            </div>
          </div>
        </Modal>
      )}

      {modalNota && (
        <Modal titulo={t("notas.tipo_nota")} fechar={t("comum.fechar")} onFechar={() => setModalNota(false)}>
          <textarea
            autoFocus
            rows={4}
            maxLength={2000}
            aria-label={t("notas.tipo_nota")}
            placeholder={t("notas.placeholder")}
            value={textoNota}
            onChange={(e) => setTextoNota(e.target.value)}
            className={campoArea}
          />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setModalNota(false)} className={botaoSecundario}>{t("comum.cancelar")}</button>
            <button type="button" disabled={!textoNota.trim()} onClick={() => void salvarNotaEquipamento()} className={botaoPrimario}>{t("comum.salvar")}</button>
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

/** "1 foto", "3 fotos"; havendo PDF, tudo conta como anexo ("2 anexos" para uma foto e um PDF). */
export function rotuloAnexosEquipamento(fotos: number, pdfs: number, t: (k: string, v?: Record<string, string | number>) => string) {
  const n = fotos + pdfs;
  if (pdfs === 0) return t(n === 1 ? "equip.qtd_foto_um" : "equip.qtd_fotos", { n });
  return t(n === 1 ? "equip.qtd_anexo_um" : "equip.qtd_anexos", { n });
}
