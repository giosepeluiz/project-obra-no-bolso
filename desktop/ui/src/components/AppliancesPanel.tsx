// Equipamentos da obra: lista com indicador de fotos, edição com base editável, grupo colapsável e nota vinculada.
import { useEffect, useState } from "react";
import {
  Camera, Check, ChevronDown, ChevronRight, Copy, FileText, Image,
  Paperclip, Pencil, Settings, StickyNote, Trash2, Wrench,
} from "lucide-react";
import type { CategoriaEquipamento, Equipamento, IdiomaApp, ItemCatalogo, Obra, TipoNota } from "../types";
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
import {
  BotaoIcone, DuplaConfirmacao, MenuAcao, Modal, SeloDrive, Vazio,
  botaoPrimario, botaoSecundario, campo, campoArea, cartao, estadoDriveEquipamento, type Pedido,
} from "./ui";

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
  const { obra, idioma, nova, onNova, driveConectado = false } = props;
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

  const lista = obra.appliances.filter((e) => !e.deletedAt);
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
                <ul className="grid grid-cols-[repeat(auto-fill,minmax(250px,1fr))] gap-3">
                  {daSecao.map((e) => {
                    const qtdFotos = (e.photos ?? []).filter((pid) => obra.photos.some((p) => p.id === pid && !p.deletedAt)).length;
                    const pdfsEq = obra.attachments.filter((a) => !a.deletedAt && a.applianceId === e.id);
                    return (
                      <li key={e.id} className={`${cartao} flex items-start justify-between gap-2`}>
                        <div className="min-w-0 text-sm">
                          <p className="text-xs font-semibold text-[var(--color-muted-foreground)]">{e.label}</p>
                          <p className="font-bold break-words">{nomeEquipamento(e.brand, e.model, e.cutoutSize, e.reference, e.category) || "—"}</p>
                          {e.installation && <p>{INSTALACOES.includes(e.installation) ? t(chaveInstalacaoCategoria(e.installation, e.category)) : e.installation}</p>}
                          <p>{t(e.origin === "company" ? "equipamentos.fornecido_nos" : "equipamentos.fornecido_cliente")}</p>
                          {e.notes && <p className="text-[var(--color-muted-foreground)]">{e.notes}</p>}
                          <div className="mt-1.5 flex flex-wrap items-center gap-2">
                            <span className="text-[11px] text-[var(--color-muted-foreground)]">{formatarDataHora(e.createdAt, idioma)}</span>
                            {qtdFotos + pdfsEq.length > 0 && (
                              <button
                                type="button"
                                onClick={() => props.onVerFotosCategoria?.(e.category)}
                                className="inline-flex cursor-pointer items-center gap-1 rounded-md bg-[var(--status-info-bg)] px-2 py-0.5 text-[11px] font-semibold text-[var(--status-info-fg)] hover:opacity-90"
                              >
                                {pdfsEq.length > 0 ? <Paperclip className="h-3 w-3" aria-hidden="true" /> : <Camera className="h-3 w-3" aria-hidden="true" />}
                                <span>{rotuloAnexosEquipamento(qtdFotos, pdfsEq.length, t)}</span>
                              </button>
                            )}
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
                    );
                  })}
                </ul>
              </section>
            );
          })}
          {lista.length === 0 && <Vazio icone={Wrench} texto={t("equipamentos.vazio")} />}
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
              onReconhecido={(item) => (f.marca || f.modelo ? undefined : escolher(item))}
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
                {infoAberta ? <ChevronDown className="h-4 w-4" aria-hidden="true" /> : <ChevronRight className="h-4 w-4" aria-hidden="true" />}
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
                icone={StickyNote}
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
