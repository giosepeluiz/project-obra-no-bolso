// Relatório da obra: só leitura. O que está vazio não aparece.
import { useEffect, useState, type CSSProperties, type ReactNode } from "react";
import { createPortal } from "react-dom";
import { IcoDocumentoBaixa, IcoImprimir } from "../icons";
import type { CategoriaEquipamento, IdiomaApp, ItemChecklist, ItemConferenciaConfig, Obra } from "../types";
import { formatarDataHora, traduzir } from "../i18n";
import { nomeDoItem } from "../checklist";
import { SECOES, secaoDe } from "./applianceGroups";
import { INSTALACOES, chaveInstalacao } from "./jobFields";
import { nomeEquipamento } from "./applianceName";
import { diferencas } from "../data/building";
import { legendaAssinaturaCliente } from "./ReviewPanel";
import { itensConferenciaVisiveis } from "../reviewItems";
import { nomeDoCampo, useRotuloCodigo } from "../jobLabel";
import { TextoFormatado } from "./RichText";
import { botaoPrimario } from "./ui";

interface Props {
  obra: Obra;
  /** Num prédio: os apartamentos e o que cada um tem de diferente. */
  apartamentos?: Obra[];
  idioma: IdiomaApp;
  categorias: CategoriaEquipamento[];
  itens: ItemChecklist[];
  /** Checklist de conferência personalizado; ausente = padrão. */
  itensConferencia?: ItemConferenciaConfig[] | null;
  logoEmpresaUrl?: string | null;
  onLerFotoUrl: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  onLerDesenho: (obraId: string, nomePng: string) => Promise<string>;
  onExportarPdf: (nome: string) => Promise<void>;
}

const CONFERENCIAS = [["ruler", "regua"], ["centers", "centros"], ["backsplashFiller", "rt_forra"], ["appliances", "equipamentos"], ["access", "acesso"], ["request", "solicitar"]] as const;
const LADO_I18N: Record<"left" | "right", string> = { left: "itens.esquerda", right: "itens.direita" };

function Secao({ titulo, children }: { titulo: string; children: ReactNode }) {
  return (
    <section className="space-y-2">
      <h2 className="break-after-avoid border-b-2 border-[#1F3A5F] pb-1 text-sm font-bold tracking-wide text-[#1F3A5F] uppercase">{titulo}</h2>
      {children}
    </section>
  );
}

/** Pares "rótulo: valor"; sem nenhum valor, a secção não sai. */
function Campos({ titulo, linhas }: { titulo: string; linhas: [string, string | undefined][] }) {
  const cheias = linhas.filter(([, v]) => v?.trim());
  if (cheias.length === 0) return null;
  return (
    <Secao titulo={titulo}>
      <dl className="grid grid-cols-2 gap-x-6 gap-y-1.5">
        {cheias.map(([rotulo, valor]) => (
          <div key={rotulo} className="break-inside-avoid">
            <dt className="text-[10px] font-semibold text-[#5B6675] uppercase">{rotulo}</dt>
            <dd className="text-[13px] break-words whitespace-pre-line">{valor}</dd>
          </div>
        ))}
      </dl>
    </Secao>
  );
}

export function Relatorio(p: Props) {
  const { obra, idioma } = p;
  const rotuloCodigo = useRotuloCodigo();
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [imagens, setImagens] = useState<Record<string, string>>({});
  const [pronto, setPronto] = useState(false);
  const [aviso, setAviso] = useState("");
  const d = obra.details;

  const data = (v: string) => (/^\d{4}-\d{2}-\d{2}$/.test(v) ? new Intl.DateTimeFormat(idioma, { dateStyle: "short" }).format(new Date(`${v}T12:00:00`)) : v);
  const cm = (v: string) => (v && !/cm\s*$/i.test(v) ? `${v} cm` : v);
  const instalacao = (v: string) => (INSTALACOES.includes(v) ? t(chaveInstalacao(v)) : v);

  const notas = obra.notes.filter((n) => !n.deletedAt);
  const fotos = obra.photos.filter((f) => !f.deletedAt);
  const equipamentos = obra.appliances.filter((e) => !e.deletedAt);
  const anexos = obra.attachments.filter((a) => !a.deletedAt);
  const respostas = obra.items?.answers ?? {};
  const itensNovaConf = [
    ...itensConferenciaVisiveis(obra, p.itensConferencia, t).map((i) => [i.id, i.rotulo] as const),
    ["cliente_acompanhou", t("conferencia.cliente_acompanhou")] as const,
    ["cliente_aprovou_medidas", t("conferencia.cliente_aprovou_medidas")] as const,
    ["cliente_forneceu_projeto", t("conferencia.cliente_forneceu_projeto")] as const,
  ];
  const confMapa = obra.review.items ?? {};
  const confNovosPreenchidos = itensNovaConf.filter(([id]) => confMapa[id] !== undefined);
  const conferencia = CONFERENCIAS.filter(([chave]) => obra.review[chave]);
  const assinaturaUrl = obra.review.clientSignature ?? null;
  const chave = [...fotos.map((f) => f.id), ...notas.map((n) => (n.drawing ? n.drawing.png + n.updatedAt : ""))].join();

  useEffect(() => {
    let atual = true;
    setPronto(false);
    const pedidos = [
      ...fotos.map((f) => [f.id, p.onLerFotoUrl(obra.id, f.id, true)] as const),
      ...notas.flatMap((n) => (n.drawing ? [[n.drawing.png, p.onLerDesenho(obra.id, n.drawing.png)] as const] : [])),
    ];
    void Promise.all(pedidos.map(([id, pedido]) => pedido.then((url) => [id, url] as const, () => [id, ""] as const))).then((lidas) => {
      if (!atual) return;
      setImagens(Object.fromEntries(lidas));
      setPronto(true);
    });
    return () => {
      atual = false;
    };
  }, [obra.id, chave]);

  const grelha = (titulo: string, ids: string[]) =>
    ids.length > 0 && (
      <Secao titulo={titulo}>
        <div className="grid grid-cols-3 gap-2">
          {ids.map((id) => imagens[id] && <img key={id} src={imagens[id]} alt={titulo} className="aspect-[4/3] w-full break-inside-avoid rounded border border-[#D6DAE0] object-cover" />)}
        </div>
      </Secao>
    );

  const itensRespondidos = (grupo: "bancada" | "logistica") => {
    const lista = p.itens.filter((i) => i.group === grupo && respostas[i.id]);
    if (lista.length === 0) return null;
    return (
      <Secao titulo={t(`itens.${grupo}`)}>
        <ul className="space-y-1">
          {lista.map((i) => {
            const r = respostas[i.id];
            const partes = [
              r.has === null || r.has === undefined ? "" : t(r.has ? "comum.sim" : "comum.nao"),
              r.side ? t(LADO_I18N[r.side]) : "",
              r.notes,
            ].filter(Boolean);
            return (
              <li key={i.id} className="flex break-inside-avoid justify-between gap-4 border-b border-[#E7EAEE] pb-1 text-[13px]">
                <span>{nomeDoItem(i, t)}</span>
                <span className="text-right font-semibold">{partes.join(" · ")}</span>
              </li>
            );
          })}
        </ul>
      </Secao>
    );
  };

  const documento = (
    <article aria-label={t("aba.relatorio")} className="space-y-5 bg-white p-8 text-[#15191E]">
      <header className="flex items-center justify-between gap-6 border-b-4 border-[#1F3A5F] pb-3">
        <img src={p.logoEmpresaUrl || "/brand/wordmark-transparent.png"} alt={p.logoEmpresaUrl ? t("logo.empresa") : "Obra no Bolso"} className="max-h-16 max-w-[220px] object-contain" />
        <div className="text-right">
          <h1 className="text-lg font-bold break-words">{d.name.value}</h1>
          <p className="text-[11px] text-[#5B6675]">
            {t("relatorio.emitido")}: {formatarDataHora(new Date().toISOString(), idioma)}
          </p>
        </div>
      </header>

      <Campos
        titulo={t("relatorio.identificacao")}
        linhas={[
          [t("lixeira.col_tipo"), t(obra.type === "building" ? "campo.predio" : "lista.tipo_obra")],
          [nomeDoCampo(rotuloCodigo, t("campo.codigo")), d.fo.value],
          [t("campo.orc"), /^\d{2}C\/$/.test(d.quote.value) ? "" : d.quote.value],
          [t("campo.data_visita"), data(d.visitDate.value)],
          [t("campo.tecnico"), d.technician.value],
        ]}
      />
      <Campos
        titulo={t("relatorio.cliente")}
        linhas={[
          [t("campo.cliente"), d.client.value],
          [t("campo.telefone"), d.phone.value],
          [t("campo.dono_obra"), d.owner.value],
          [t("campo.telefone_dono"), d.ownerPhone?.value],
          [t("campo.contato"), d.contact.value],
          [t("campo.morada"), d.address.value],
          [t("localizacao.titulo"), obra.location.captured?.link ?? obra.location.expected?.link ?? ""],
        ]}
      />
      <Campos
        titulo={t("campo.material")}
        linhas={[
          [t("campo.material"), d.material.value],
          [t("campo.espessura"), cm(d.thickness.value)],
          [t("campo.frentes"), cm(d.edges.value)],
          [t("campo.instalacao"), instalacao(d.installation.value)],
        ]}
      />
      <Campos titulo={t("campo.pormenores")} linhas={[[t("campo.pormenores"), d.details.value]]} />

      {equipamentos.length > 0 && (
        <Secao titulo={t("equipamentos.titulo")}>
          {SECOES.map((secao) => {
            const daSecao = equipamentos.filter((e) => secaoDe(e.category, p.categorias) === secao);
            if (daSecao.length === 0) return null;
            return (
              <div key={secao} className="break-inside-avoid">
                <h3 className="text-xs font-bold">{t(`equipamentos.secao_${secao}`)}</h3>
                <ul>
                  {daSecao.map((e) => (
                    <li key={e.id} className="border-b border-[#E7EAEE] py-1 text-[13px]">
                      <span className="font-semibold">{e.label}:</span>{" "}
                      {[nomeEquipamento(e.brand, e.model, e.cutoutSize, e.reference, e.category), instalacao(e.installation), t(e.origin === "company" ? "equipamentos.fornecido_nos" : "equipamentos.fornecido_cliente"), e.notes].filter(Boolean).join(" · ")}
                    </li>
                  ))}
                </ul>
              </div>
            );
          })}
        </Secao>
      )}

      {itensRespondidos("bancada")}
      {itensRespondidos("logistica")}

      {p.apartamentos && p.apartamentos.length > 0 && (
        <Secao titulo={t("aba.predio")}>
          <ul className="space-y-1">
            {p.apartamentos.map((a) => (
              <li key={a.id} className="flex break-inside-avoid gap-4 border-b border-[#E7EAEE] pb-1 text-[13px]">
                <span className="w-32 shrink-0 font-semibold break-words">{a.details.name.value}</span>
                <span className="min-w-0 break-words">{diferencas(a, obra, p.itens, t).join(" · ") || t("predio.igual")}</span>
              </li>
            ))}
          </ul>
        </Secao>
      )}

      {(confNovosPreenchidos.length > 0 || conferencia.length > 0 || assinaturaUrl) && (
        <Secao titulo={t("conferencia.titulo")}>
          {confNovosPreenchidos.length > 0 ? (
            <ul className="space-y-1">
              {confNovosPreenchidos.map(([id, rotulo]) => (
                <li key={id} className="flex justify-between gap-4 border-b border-[#E7EAEE] pb-1 text-[13px]">
                  <span>{rotulo}</span>
                  <span className="font-semibold">{t(confMapa[id] === "yes" ? "comum.sim" : confMapa[id] === "na" ? "relatorio.nao_se_aplica" : "comum.nao")}</span>
                </li>
              ))}
            </ul>
          ) : (
            <ul className="space-y-1">
              {conferencia.map(([campo, texto]) => (
                <li key={campo} className="flex justify-between gap-4 border-b border-[#E7EAEE] pb-1 text-[13px]">
                  <span>{t(`conferencia.${texto}`)}</span>
                  <span className="font-semibold">{t(obra.review[campo] === "yes" ? "comum.sim" : obra.review[campo] === "na" ? "relatorio.nao_se_aplica" : "comum.nao")}</span>
                </li>
              ))}
            </ul>
          )}
          {assinaturaUrl && (
            <div className="mt-3 break-inside-avoid rounded border border-[#D6DAE0] bg-white p-3 text-center">
              <img src={assinaturaUrl} alt={t("conferencia.assinatura_titulo")} className="mx-auto max-h-32 object-contain" />
              <div className="mt-1.5 border-t border-[#94A3B8] pt-1 text-[11px] font-semibold text-[#334155]">
                {legendaAssinaturaCliente(obra, rotuloCodigo) || t("conferencia.assinatura_titulo")}
              </div>
              {obra.review.signedAt && (
                <p className="mt-0.5 text-[10px] text-[#5B6675]">{formatarDataHora(obra.review.signedAt, idioma)}</p>
              )}
            </div>
          )}
        </Secao>
      )}

      {notas.length > 0 && (
        <Secao titulo={t("notas.titulo")}>
          {notas.map((n) => (
            <div key={n.id} className="break-inside-avoid border-b border-[#E7EAEE] pb-2">
              <div className="text-[13px]" style={{ "--color-foreground": "#15191E" } as CSSProperties}>
                {n.type === "alert" && <strong>{t("notas.tipo_alerta")}: </strong>}
                {n.type === "request_client" && <strong>{t("notas.tipo_solicitar")}: </strong>}
                <TextoFormatado texto={n.text || (n.media ? t(n.type === "audio" ? "notas.gravacao_audio" : "notas.gravacao_video") : n.type === "drawing" ? t("notas.tipo_desenho") : "")} />
              </div>
              {n.drawing && imagens[n.drawing.png] && <img src={imagens[n.drawing.png]} alt={n.text} className="mt-1 max-h-80 rounded border border-[#D6DAE0]" />}
              <p className="text-[10px] text-[#5B6675]">{formatarDataHora(n.createdAt, idioma)}</p>
            </div>
          ))}
        </Secao>
      )}

      {grelha(t("desenho_tecnico.titulo"), fotos.filter((f) => f.context === "technical_drawing").map((f) => f.id))}
      {grelha(t("aba.fotos"), fotos.filter((f) => f.context !== "access" && f.context !== "technical_drawing").map((f) => f.id))}
      {grelha(t("aba.acesso_obra"), fotos.filter((f) => f.context === "access").map((f) => f.id))}

      {anexos.length > 0 && (
        <Secao titulo={t("relatorio.anexos")}>
          <ul className="list-inside list-disc text-[13px]">
            {anexos.map((a) => (
              <li key={a.id}>{a.originalName}</li>
            ))}
          </ul>
        </Secao>
      )}
    </article>
  );

  const botao = `${botaoPrimario} disabled:opacity-50`;
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-end gap-2">
        {aviso && <p role="status" className="mr-auto text-xs text-[var(--color-muted-foreground)]">{aviso}</p>}
        <button type="button" disabled={!pronto} onClick={() => window.print()} className={botao}>
          <IcoImprimir className="h-4 w-4" aria-hidden="true" />
          {t("relatorio.imprimir")}
        </button>
        <button
          type="button"
          disabled={!pronto}
          onClick={() => {
            setAviso("");
            void p.onExportarPdf(d.name.value).catch((e) => setAviso(String(e)));
          }}
          className={botao}
        >
          <IcoDocumentoBaixa className="h-4 w-4" aria-hidden="true" />
          {t("relatorio.exportar_pdf")}
        </button>
      </div>
      <div className="mx-auto w-full max-w-3xl overflow-hidden rounded-lg border border-[var(--color-border)] shadow">{documento}</div>
      {/* Cópia fora da janela da app: é a única coisa que sai na impressão e no PDF. */}
      {createPortal(<div className="so-impressao">{documento}</div>, document.body)}
    </div>
  );
}
