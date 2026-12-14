// Relatório da obra: só leitura. O que está vazio não aparece.
import { useEffect, useState, type ReactNode } from "react";
import { createPortal } from "react-dom";
import { FileDown, Printer } from "lucide-react";
import type { CategoriaEquipamento, IdiomaApp, ItemChecklist, Obra } from "../tipos";
import { formatarDataHora, traduzir } from "../i18n";
import { nomeDoItem } from "../checklist";
import { SECOES, secaoDe } from "./equipamentoGrupos";
import { INSTALACOES, chaveInstalacao } from "./camposObra";
import { botaoPrimario } from "./ui";

interface Props {
  obra: Obra;
  idioma: IdiomaApp;
  categorias: CategoriaEquipamento[];
  itens: ItemChecklist[];
  logoEmpresaUrl?: string | null;
  onLerFotoUrl: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  onLerDesenho: (obraId: string, nomePng: string) => Promise<string>;
  onExportarPdf: (nome: string) => Promise<void>;
}

const CONFERENCIAS = [["regua", "regua"], ["centros", "centros"], ["rtForra", "rt_forra"], ["equipamentos", "equipamentos"], ["acesso", "acesso"], ["solicitar", "solicitar"]] as const;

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
  const t = (k: string) => traduzir(idioma, k);
  const [imagens, setImagens] = useState<Record<string, string>>({});
  const [pronto, setPronto] = useState(false);
  const [aviso, setAviso] = useState("");
  const d = obra.dados;

  const data = (v: string) => (/^\d{4}-\d{2}-\d{2}$/.test(v) ? new Intl.DateTimeFormat(idioma, { dateStyle: "short" }).format(new Date(`${v}T12:00:00`)) : v);
  const cm = (v: string) => (v && !/cm\s*$/i.test(v) ? `${v} cm` : v);
  const instalacao = (v: string) => (INSTALACOES.includes(v) ? t(chaveInstalacao(v)) : v);

  const notas = obra.notas.filter((n) => !n.excluidoEm);
  const fotos = obra.fotos.filter((f) => !f.excluidoEm);
  const equipamentos = obra.equipamentos.filter((e) => !e.excluidoEm);
  const anexos = obra.anexos.filter((a) => !a.excluidoEm);
  const respostas = obra.itens?.respostas ?? {};
  const conferencia = CONFERENCIAS.filter(([chave]) => obra.conferencia[chave]);
  const chave = [...fotos.map((f) => f.id), ...notas.map((n) => n.desenho?.png ?? "")].join();

  useEffect(() => {
    let atual = true;
    setPronto(false);
    const pedidos = [
      ...fotos.map((f) => [f.id, p.onLerFotoUrl(obra.id, f.id, true)] as const),
      ...notas.flatMap((n) => (n.desenho ? [[n.desenho.png, p.onLerDesenho(obra.id, n.desenho.png)] as const] : [])),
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
    const lista = p.itens.filter((i) => i.grupo === grupo && respostas[i.id]);
    if (lista.length === 0) return null;
    return (
      <Secao titulo={t(`itens.${grupo}`)}>
        <ul className="space-y-1">
          {lista.map((i) => {
            const r = respostas[i.id];
            const partes = [
              r.tem === null || r.tem === undefined ? "" : t(r.tem ? "comum.sim" : "comum.nao"),
              r.lado ? t(`itens.${r.lado}`) : "",
              r.obs,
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
        <img src={p.logoEmpresaUrl || "/brand/logo-escrito-transparente.png"} alt={p.logoEmpresaUrl ? t("logo.empresa") : "Obra no Bolso"} className="max-h-16 max-w-[220px] object-contain" />
        <div className="text-right">
          <h1 className="text-lg font-bold break-words">{d.nome.valor}</h1>
          <p className="text-[11px] text-[#5B6675]">
            {t("relatorio.emitido")}: {formatarDataHora(new Date().toISOString(), idioma)}
          </p>
        </div>
      </header>

      <Campos
        titulo={t("relatorio.identificacao")}
        linhas={[
          [t("lixeira.col_tipo"), t(obra.tipo === "predio" ? "campo.predio" : "lista.tipo_obra")],
          [t("campo.fo"), d.fo.valor],
          [t("campo.orc"), /^\d{2}C\/$/.test(d.orc.valor) ? "" : d.orc.valor],
          [t("campo.data_visita"), data(d.dataVisita.valor)],
          [t("campo.tecnico"), d.tecnico.valor],
        ]}
      />
      <Campos
        titulo={t("relatorio.cliente")}
        linhas={[
          [t("campo.cliente"), d.cliente.valor],
          [t("campo.telefone"), d.telefone.valor],
          [t("campo.dono_obra"), d.donoDaObra.valor],
          [t("campo.telefone_dono"), d.telefoneDono?.valor],
          [t("campo.contato"), d.contato.valor],
          [t("campo.morada"), d.morada.valor],
          [t("localizacao.titulo"), obra.localizacao.capturada?.link ?? obra.localizacao.prevista?.link ?? ""],
        ]}
      />
      <Campos
        titulo={t("campo.material")}
        linhas={[
          [t("campo.material"), d.material.valor],
          [t("campo.espessura"), cm(d.espessura.valor)],
          [t("campo.frentes"), cm(d.frentes.valor)],
          [t("campo.instalacao"), instalacao(d.instalacao.valor)],
        ]}
      />
      <Campos titulo={t("campo.pormenores")} linhas={[[t("campo.pormenores"), d.pormenores.valor]]} />

      {equipamentos.length > 0 && (
        <Secao titulo={t("equipamentos.titulo")}>
          {SECOES.map((secao) => {
            const daSecao = equipamentos.filter((e) => secaoDe(e.categoria, p.categorias) === secao);
            if (daSecao.length === 0) return null;
            return (
              <div key={secao} className="break-inside-avoid">
                <h3 className="text-xs font-bold">{t(`equipamentos.secao_${secao}`)}</h3>
                <ul>
                  {daSecao.map((e) => (
                    <li key={e.id} className="border-b border-[#E7EAEE] py-1 text-[13px]">
                      <span className="font-semibold">{e.rotulo}:</span>{" "}
                      {[`${e.marca} ${e.modelo}`.trim(), cm(e.medidaCorte), instalacao(e.instalacao), e.origem === "fornecido" ? t("equipamentos.origem_fornecido") : "", e.observacao].filter(Boolean).join(" · ")}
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

      {conferencia.length > 0 && (
        <Secao titulo={t("conferencia.titulo")}>
          <ul className="space-y-1">
            {conferencia.map(([campo, texto]) => (
              <li key={campo} className="flex justify-between gap-4 border-b border-[#E7EAEE] pb-1 text-[13px]">
                <span>{t(`conferencia.${texto}`)}</span>
                <span className="font-semibold">{t(obra.conferencia[campo] === "sim" ? "comum.sim" : obra.conferencia[campo] === "na" ? "relatorio.nao_se_aplica" : "comum.nao")}</span>
              </li>
            ))}
          </ul>
        </Secao>
      )}

      {notas.length > 0 && (
        <Secao titulo={t("notas.titulo")}>
          {notas.map((n) => (
            <div key={n.id} className="break-inside-avoid border-b border-[#E7EAEE] pb-2">
              <p className="text-[13px] whitespace-pre-line">
                {n.tipo === "alerta" && <strong>{t("notas.tipo_alerta")}: </strong>}
                {n.tipo === "solicitar_cliente" && <strong>{t("notas.tipo_solicitar")}: </strong>}
                {n.texto || (n.midia ? t(`notas.gravacao_${n.tipo}`) : n.tipo === "desenho" ? t("notas.tipo_desenho") : "")}
              </p>
              {n.desenho && imagens[n.desenho.png] && <img src={imagens[n.desenho.png]} alt={n.texto} className="mt-1 max-h-80 rounded border border-[#D6DAE0]" />}
              <p className="text-[10px] text-[#5B6675]">{formatarDataHora(n.criadaEm, idioma)}</p>
            </div>
          ))}
        </Secao>
      )}

      {grelha(t("aba.fotos"), fotos.filter((f) => f.contexto !== "acesso_obra").map((f) => f.id))}
      {grelha(t("aba.acesso_obra"), fotos.filter((f) => f.contexto === "acesso_obra").map((f) => f.id))}

      {anexos.length > 0 && (
        <Secao titulo={t("relatorio.anexos")}>
          <ul className="list-inside list-disc text-[13px]">
            {anexos.map((a) => (
              <li key={a.id}>{a.nomeOriginal}</li>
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
          <Printer className="h-4 w-4" aria-hidden="true" />
          {t("relatorio.imprimir")}
        </button>
        <button
          type="button"
          disabled={!pronto}
          onClick={() => {
            setAviso("");
            void p.onExportarPdf(d.nome.valor).catch((e) => setAviso(String(e)));
          }}
          className={botao}
        >
          <FileDown className="h-4 w-4" aria-hidden="true" />
          {t("relatorio.exportar_pdf")}
        </button>
      </div>
      <div className="mx-auto w-full max-w-3xl overflow-hidden rounded-lg border border-[var(--color-border)] shadow">{documento}</div>
      {/* Cópia fora da janela da app: é a única coisa que sai na impressão e no PDF. */}
      {createPortal(<div className="so-impressao">{documento}</div>, document.body)}
    </div>
  );
}
