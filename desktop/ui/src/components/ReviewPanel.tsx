import { useEffect, useRef, useState } from "react";
import { Check, Eraser, Info, PenTool, RotateCcw } from "lucide-react";
import type { Conferencia, EstadoConferencia, IdiomaApp, Obra } from "../types";
import { formatarDataHora, traduzir } from "../i18n";
import { DuplaConfirmacao, Modal, botaoPrimario, botaoSecundario, cartao, type Pedido } from "./ui";

interface Props {
  obra: Obra;
  idioma: IdiomaApp;
  onAtualizar: (conf: Conferencia) => Promise<void>;
}

/** Rótulo dinâmico de centro conforme os equipamentos ativos da obra. */
export function rotuloCentroConferencia(obra: Obra, t: (k: string, v?: Record<string, string | number>) => string): string {
  const ativos = new Set(obra.appliances.filter((e) => !e.deletedAt).map((e) => e.category));
  const encontrados: string[] = [];
  if (ativos.has("lava-loica")) encontrados.push(t("conferencia.centro_lava_loica"));
  if (ativos.has("tanque")) encontrados.push(t("conferencia.centro_tanque"));
  if (ativos.has("lavatorio-wc")) encontrados.push(t("conferencia.centro_lavatorio"));
  if (ativos.has("placa") || ativos.has("placa-extra")) encontrados.push(t("conferencia.centro_placa"));
  if (encontrados.length === 0) return t("conferencia.centro_padrao");
  const texto =
    encontrados.length === 1
      ? encontrados[0]
      : `${encontrados.slice(0, -1).join(", ")}${t("conferencia.centro_conector")}${encontrados[encontrados.length - 1]}`;
  return t("conferencia.centro_prefixo", { itens: texto });
}

export function legendaAssinaturaCliente(obra: Obra): string {
  const fo = obra.details.fo.value.trim().replace(/^FO\s*/i, "");
  const foTexto = fo ? `FO ${fo}` : "";
  const pessoas = [obra.details.client.value.trim(), obra.details.owner.value.trim()].filter(Boolean).join(" – ");
  return [foTexto, pessoas].filter(Boolean).join(" · ");
}

function estadoItem(conf: Conferencia, id: string): boolean {
  const mapa = conf.items ?? {};
  if (mapa[id] !== undefined) return mapa[id] === "yes";
  if (id === "medidas") return conf.ruler === "yes";
  if (id === "centro_equipamentos") return conf.centers === "yes";
  if (id === "rodatampos_forras") return conf.backsplashFiller === "yes";
  if (id === "equipamentos") return conf.appliances === "yes";
  if (id === "acesso_obra") return conf.access === "yes";
  return false;
}

function LinhaCheckVerde({
  rotulo,
  marcado,
  desabilitado = false,
  onAlternar,
  extra,
}: {
  rotulo: string;
  marcado: boolean;
  desabilitado?: boolean;
  onAlternar: (novo: boolean) => void;
  extra?: React.ReactNode;
}) {
  return (
    <div className="flex min-h-[44px] items-center justify-between gap-3 py-1.5">
      <button
        type="button"
        role="checkbox"
        aria-checked={marcado}
        disabled={desabilitado}
        onClick={() => onAlternar(!marcado)}
        className={`flex flex-1 items-center gap-3 rounded-lg px-1 py-1 text-left text-sm transition-colors ${
          desabilitado ? "cursor-not-allowed opacity-45" : "cursor-pointer hover:bg-[var(--color-surface-muted)]"
        }`}
      >
        <span
          aria-hidden="true"
          className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-md border transition-colors ${
            marcado
              ? "border-emerald-600 bg-emerald-600 text-white"
              : "border-[var(--color-border-strong)] bg-[var(--color-surface)] text-transparent"
          }`}
        >
          <Check className="h-4 w-4 stroke-[3]" />
        </span>
        <span className={marcado ? "font-medium text-[var(--color-foreground)]" : "text-[var(--color-foreground)]"}>
          {rotulo}
        </span>
      </button>
      {extra}
    </div>
  );
}

export function ConferenciaPainel({ obra, idioma, onAtualizar }: Props) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [assinando, setAssinando] = useState(false);
  const [temTraco, setTemTraco] = useState(false);
  const [pedidoRefazer, setPedidoRefazer] = useState<Pedido | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const desenhandoRef = useRef(false);

  const conf = obra.review ?? {};
  const centroRotulo = rotuloCentroConferencia(obra, t);
  const legenda = legendaAssinaturaCliente(obra);

  const grupos: { titulo: string; itens: { id: string; rotulo: string }[] }[] = [
    {
      titulo: t("conferencia.grupo_bancada"),
      itens: [
        { id: "medidas", rotulo: t("conferencia.medidas") },
        { id: "modulos_moveis", rotulo: t("conferencia.modulos_moveis") },
        { id: "centro_equipamentos", rotulo: centroRotulo },
      ],
    },
    {
      titulo: t("conferencia.grupo_acabamentos"),
      itens: [
        { id: "rodatampos_forras", rotulo: t("conferencia.rodatampos_forras") },
        { id: "rasgos_rebaixo", rotulo: t("conferencia.rasgos_rebaixo") },
        { id: "acessorios_bancada", rotulo: t("conferencia.acessorios_bancada") },
        { id: "tomadas", rotulo: t("conferencia.tomadas") },
        { id: "equipamentos", rotulo: t("conferencia.equipamentos") },
        { id: "fotos_obra", rotulo: t("conferencia.fotos_obra") },
      ],
    },
    {
      titulo: t("conferencia.grupo_logistica"),
      itens: [
        { id: "acesso_obra", rotulo: t("conferencia.acesso_obra") },
        { id: "elevadores_escadas", rotulo: t("conferencia.elevadores_escadas") },
        { id: "estacionamento", rotulo: t("conferencia.estacionamento") },
      ],
    },
  ];

  const atualizarItem = (id: string, marcado: boolean) => {
    const val: EstadoConferencia = marcado ? "yes" : "missing";
    const itens: Record<string, EstadoConferencia> = { ...(conf.items ?? {}), [id]: val };
    if (id === "cliente_acompanhou" && !marcado) {
      itens.cliente_aprovou_medidas = "missing";
    }
    const proximo: Conferencia = { ...conf, items: itens };
    if (id === "medidas") proximo.ruler = val;
    if (id === "centro_equipamentos") proximo.centers = val;
    if (id === "rodatampos_forras") proximo.backsplashFiller = val;
    if (id === "equipamentos") proximo.appliances = val;
    if (id === "acesso_obra") proximo.access = val;
    void onAtualizar(proximo);
  };

  const limparCanvas = () => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    setTemTraco(false);
  };

  useEffect(() => {
    if (!assinando) return;
    setTemTraco(false);
    desenhandoRef.current = false;
  }, [assinando]);

  const pontoNoCanvas = (e: React.PointerEvent<HTMLCanvasElement>) => {
    const canvas = canvasRef.current!;
    const rect = canvas.getBoundingClientRect();
    return {
      x: ((e.clientX - rect.left) / rect.width) * canvas.width,
      y: ((e.clientY - rect.top) / rect.height) * canvas.height,
    };
  };

  const salvarAssinatura = async () => {
    const canvas = canvasRef.current;
    if (!canvas || !temTraco) return;
    // Exporta fundo branco com o traço em preto para legibilidade no relatório e tema escuro.
    const exportacao = document.createElement("canvas");
    exportacao.width = canvas.width;
    exportacao.height = canvas.height;
    const ctx = exportacao.getContext("2d");
    if (!ctx) return;
    ctx.fillStyle = "#FFFFFF";
    ctx.fillRect(0, 0, exportacao.width, exportacao.height);
    ctx.drawImage(canvas, 0, 0);
    const dataUrl = exportacao.toDataURL("image/png");
    await onAtualizar({
      ...conf,
      clientSignature: dataUrl,
      signedAt: new Date().toISOString(),
    });
    setAssinando(false);
  };

  const acompanhou = estadoItem(conf, "cliente_acompanhou");
  const aprovou = acompanhou && estadoItem(conf, "cliente_aprovou_medidas");
  const forneceu = estadoItem(conf, "cliente_forneceu_projeto");
  const temAssinatura = Boolean(conf.clientSignature);

  return (
    <div className="space-y-4">
      <div className="flex items-start gap-2.5 rounded-xl border border-[var(--color-border)] bg-[var(--status-info-bg)] px-4 py-3 text-xs text-[var(--status-info-fg)]">
        <Info className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
        <p className="leading-relaxed">{t("conferencia.aviso_checklist")}</p>
      </div>

      {grupos.map((g) => (
        <section key={g.titulo} className={`${cartao} space-y-1`}>
          <h3 className="border-b-2 border-[var(--color-primary)] pb-2 text-sm font-bold tracking-wide text-[var(--color-primary)] uppercase">
            {g.titulo}
          </h3>
          <div className="divide-y divide-[var(--color-border)]">
            {g.itens.map((item) => (
              <LinhaCheckVerde
                key={item.id}
                rotulo={item.rotulo}
                marcado={estadoItem(conf, item.id)}
                onAlternar={(v) => atualizarItem(item.id, v)}
              />
            ))}
          </div>
        </section>
      ))}

      {/* Bloco à parte para confirmação e assinatura do cliente */}
      <section className={`${cartao} space-y-1 border-2 border-[var(--color-border-strong)]`}>
        <h3 className="border-b-2 border-[var(--color-primary)] pb-2 text-sm font-bold tracking-wide text-[var(--color-primary)] uppercase">
          {t("conferencia.grupo_cliente")}
        </h3>
        <div className="divide-y divide-[var(--color-border)]">
          <LinhaCheckVerde
            rotulo={t("conferencia.cliente_acompanhou")}
            marcado={acompanhou}
            onAlternar={(v) => atualizarItem("cliente_acompanhou", v)}
          />
          <LinhaCheckVerde
            rotulo={t("conferencia.cliente_aprovou_medidas")}
            marcado={aprovou}
            desabilitado={!acompanhou}
            onAlternar={(v) => atualizarItem("cliente_aprovou_medidas", v)}
            extra={
              aprovou ? (
                <button
                  type="button"
                  title={t("conferencia.assinar_cliente")}
                  aria-label={t("conferencia.assinar_cliente")}
                  onClick={() => setAssinando(true)}
                  className={`inline-flex h-9 items-center gap-1.5 rounded-lg border px-2.5 text-xs font-semibold cursor-pointer ${
                    temAssinatura
                      ? "border-emerald-600/40 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300"
                      : "border-[var(--color-border)] bg-[var(--color-surface-muted)] text-[var(--color-primary)] hover:border-[var(--color-primary)]"
                  }`}
                >
                  <PenTool className="h-4 w-4" aria-hidden="true" />
                  {temAssinatura && <span>{t("conferencia.assinatura_confirmada")}</span>}
                </button>
              ) : undefined
            }
          />
          <LinhaCheckVerde
            rotulo={t("conferencia.cliente_forneceu_projeto")}
            marcado={forneceu}
            onAlternar={(v) => atualizarItem("cliente_forneceu_projeto", v)}
          />
        </div>
      </section>

      {assinando && (
        <Modal largo titulo={t("conferencia.assinatura_titulo")} fechar={t("comum.fechar")} onFechar={() => setAssinando(false)}>
          {temAssinatura ? (
            <div className="space-y-4">
              <div className="rounded-xl border border-[var(--color-border)] bg-white p-4">
                <img src={conf.clientSignature!} alt={t("conferencia.assinatura_titulo")} className="mx-auto max-h-48 object-contain" />
                <div className="mt-2 border-t border-slate-400 pt-2 text-center text-xs font-medium text-slate-700">
                  {legenda || t("conferencia.assinatura_titulo")}
                </div>
              </div>
              {conf.signedAt && (
                <p className="text-center text-xs text-[var(--color-muted-foreground)]">
                  {formatarDataHora(conf.signedAt, idioma)}
                </p>
              )}
              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() =>
                    setPedidoRefazer({
                      pergunta: `${t("conferencia.assinatura_refazer")}?`,
                      agir: async () => {
                        await onAtualizar({ ...conf, clientSignature: null, signedAt: null });
                      },
                    })
                  }
                  className={botaoSecundario}
                >
                  <RotateCcw className="h-4 w-4" aria-hidden="true" />
                  {t("conferencia.assinatura_refazer")}
                </button>
                <button type="button" onClick={() => setAssinando(false)} className={botaoPrimario}>
                  {t("comum.fechar")}
                </button>
              </div>
            </div>
          ) : (
            <div className="space-y-4">
              <p className="text-xs text-[var(--color-muted-foreground)]">{t("conferencia.assinatura_instrucao")}</p>
              <div className="rounded-xl border border-[var(--color-border)] bg-white p-3">
                <div className="relative">
                  <canvas
                    ref={canvasRef}
                    width={640}
                    height={220}
                    className="h-52 w-full touch-none rounded border border-dashed border-slate-200 bg-white"
                    onPointerDown={(e) => {
                      const ctx = canvasRef.current?.getContext("2d");
                      if (!ctx) return;
                      e.currentTarget.setPointerCapture(e.pointerId);
                      desenhandoRef.current = true;
                      const pt = pontoNoCanvas(e);
                      ctx.strokeStyle = "#111827";
                      ctx.lineWidth = 3;
                      ctx.lineCap = "round";
                      ctx.lineJoin = "round";
                      ctx.beginPath();
                      ctx.moveTo(pt.x, pt.y);
                    }}
                    onPointerMove={(e) => {
                      if (!desenhandoRef.current) return;
                      const ctx = canvasRef.current?.getContext("2d");
                      if (!ctx) return;
                      const pt = pontoNoCanvas(e);
                      ctx.lineTo(pt.x, pt.y);
                      ctx.stroke();
                      setTemTraco(true);
                    }}
                    onPointerUp={() => {
                      desenhandoRef.current = false;
                    }}
                    onPointerCancel={() => {
                      desenhandoRef.current = false;
                    }}
                  />
                  {/* Linha guia visual para o cliente assinar acima dela */}
                  <div className="pointer-events-none absolute right-6 bottom-8 left-6 border-b border-slate-500" />
                </div>
                <p className="mt-2 text-center text-xs font-semibold text-slate-700">
                  {legenda || t("conferencia.assinatura_titulo")}
                </p>
              </div>
              <div className="flex flex-wrap items-center justify-between gap-2">
                <button type="button" onClick={limparCanvas} className={botaoSecundario}>
                  <Eraser className="h-4 w-4" aria-hidden="true" />
                  {t("conferencia.assinatura_limpar")}
                </button>
                <div className="flex gap-2">
                  <button type="button" onClick={() => setAssinando(false)} className={botaoSecundario}>
                    {t("comum.cancelar")}
                  </button>
                  <button type="button" disabled={!temTraco} onClick={() => void salvarAssinatura()} className={`${botaoPrimario} disabled:opacity-50`}>
                    {t("comum.confirmar")}
                  </button>
                </div>
              </div>
            </div>
          )}
        </Modal>
      )}

      <DuplaConfirmacao pedido={pedidoRefazer} t={t} onFechar={() => setPedidoRefazer(null)} />
    </div>
  );
}
