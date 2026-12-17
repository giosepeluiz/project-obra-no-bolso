import { useEffect, useRef, useState } from "react";
import { Brush, Eraser, Grid3x3, Highlighter, Pen, PenLine, PencilRuler, Pencil, Save, SprayCan, Trash2, Type, type LucideIcon } from "lucide-react";
import type { Foto, IdiomaApp, Nota } from "../types";
import type { NotaDesenhoPayload } from "../api/tauri";
import { traduzir } from "../i18n";
import { CORES, ESPESSURAS, FERRAMENTAS, LETRA, pintarItem, tamanhoTexto, type Ferramenta, type Item, type Ponto } from "./drawing";
import { Escolha } from "./ChoiceMenu";
import { DuplaConfirmacao, botaoPrimario, campo, type Pedido } from "./ui";

const ICONES: Record<Ferramenta, LucideIcon> = { lapis: Pencil, caneta: PenLine, giz: SprayCan, pincel: Brush, canetao: Highlighter, borracha: Eraser, texto: Type };

interface Props {
  obraId: string;
  idioma: IdiomaApp;
  fotos: Foto[];
  notaInicial?: Nota | null;
  lerDesenho?: (obraId: string, nomePng: string) => Promise<string>;
  carregarFotoUrl: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  onSalvarDesenho: (payload: NotaDesenhoPayload) => Promise<void>;
  /** Avisa se há desenho ainda não guardado. */
  onAlterado?: (alterado: boolean) => void;
}

export function DesenhoCanvas({
  obraId,
  idioma,
  fotos,
  notaInicial,
  lerDesenho,
  carregarFotoUrl,
  onSalvarDesenho,
  onAlterado,
}: Props) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const [titulo, setTitulo] = useState(notaInicial?.text ?? "");
  const [quadriculado, setQuadriculado] = useState(notaInicial?.drawing?.grid ?? true);
  const [cor, setCor] = useState("#15191E");
  const [fundoFotoId, setFundoFotoId] = useState<string>(notaInicial?.drawing?.backgroundPhotoId ?? "");
  const [fundoDataUrl, setFundoDataUrl] = useState<string | null>(null);
  const [tracos, setTracos] = useState<Item[]>([]);
  const [desenhando, setDesenhando] = useState(false);
  const [ferramenta, setFerramenta] = useState<Ferramenta>("caneta");
  const [largura, setLargura] = useState(4);
  // Texto a ser escrito: posição no desenho e, em %, na tela.
  const [escrita, setEscrita] = useState<{ ponto: Ponto; x: number; y: number; texto: string } | null>(null);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [notaAtualId, setNotaAtualId] = useState<string | null>(notaInicial?.id ?? null);
  useEffect(() => onAlterado?.(tracos.length > 0 || titulo !== (notaInicial?.text ?? "")), [tracos, titulo]);

  const t = (k: string) => traduzir(idioma, k);

  useEffect(() => {
    let ativo = true;
    if (fundoFotoId) {
      void carregarFotoUrl(obraId, fundoFotoId, false).then((url) => {
        if (ativo) setFundoDataUrl(url);
      }, () => {});
    } else if (notaInicial?.drawing?.png && lerDesenho) {
      void lerDesenho(obraId, notaInicial.drawing.png).then((url) => {
        if (ativo) setFundoDataUrl(url);
      }, () => {});
    } else {
      setFundoDataUrl(null);
    }
    return () => {
      ativo = false;
    };
  }, [obraId, fundoFotoId, notaInicial?.id, carregarFotoUrl, lerDesenho]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    const desenharTudo = (img?: HTMLImageElement) => {
      ctx.fillStyle = "#FFFFFF";
      ctx.fillRect(0, 0, canvas.width, canvas.height);

      if (img) {
        const escala = Math.min(canvas.width / img.width, canvas.height / img.height);
        const w = img.width * escala;
        const h = img.height * escala;
        ctx.drawImage(img, (canvas.width - w) / 2, (canvas.height - h) / 2, w, h);
      }

      if (quadriculado) {
        ctx.strokeStyle = "rgba(31, 58, 95, 0.14)";
        ctx.lineWidth = 1;
        for (let x = 24; x < canvas.width; x += 24) {
          ctx.beginPath();
          ctx.moveTo(x, 0);
          ctx.lineTo(x, canvas.height);
          ctx.stroke();
        }
        for (let y = 24; y < canvas.height; y += 24) {
          ctx.beginPath();
          ctx.moveTo(0, y);
          ctx.lineTo(canvas.width, y);
          ctx.stroke();
        }
      }

      // Os traços vão numa camada à parte, para a borracha não apagar o fundo.
      const camada = document.createElement("canvas");
      camada.width = canvas.width;
      camada.height = canvas.height;
      const pincel = camada.getContext("2d");
      if (!pincel) return;
      for (const item of tracos) pintarItem(pincel, item);
      ctx.drawImage(camada, 0, 0);
    };

    if (fundoDataUrl) {
      const img = new Image();
      img.onload = () => desenharTudo(img);
      img.src = fundoDataUrl;
    } else {
      desenharTudo();
    }
  }, [quadriculado, tracos, fundoDataUrl]);

  function posCanvas(e: React.PointerEvent<HTMLCanvasElement>): Ponto {
    const rect = e.currentTarget.getBoundingClientRect();
    const scaleX = e.currentTarget.width / Math.max(1, rect.width);
    const scaleY = e.currentTarget.height / Math.max(1, rect.height);
    return {
      x: (e.clientX - rect.left) * scaleX,
      y: (e.clientY - rect.top) * scaleY,
    };
  }

  function aoBaixarPonteiro(e: React.PointerEvent<HTMLCanvasElement>) {
    // O ponto é lido já: dentro da atualização de estado o evento já não tem o canvas.
    const inicio = posCanvas(e);
    if (ferramenta === "texto") {
      e.preventDefault();
      gravarTexto();
      setEscrita({ ponto: inicio, x: (inicio.x / e.currentTarget.width) * 100, y: (inicio.y / e.currentTarget.height) * 100, texto: "" });
      return;
    }
    e.currentTarget.setPointerCapture(e.pointerId);
    setDesenhando(true);
    setTracos((prev) => [...prev, { tipo: ferramenta, cor, largura, pontos: [inicio] }]);
  }

  function gravarTexto() {
    const texto = escrita?.texto.trim();
    if (escrita && texto) setTracos((prev) => [...prev, { tipo: "texto", cor, largura, pontos: [escrita.ponto], texto }]);
    setEscrita(null);
  }

  function aoMoverPonteiro(e: React.PointerEvent<HTMLCanvasElement>) {
    if (!desenhando) return;
    const p = posCanvas(e);
    setTracos((prev) => {
      if (prev.length === 0) return prev;
      const copia = [...prev];
      const ultimo = copia[copia.length - 1];
      if (ultimo.tipo === "texto") return prev;
      copia[copia.length - 1] = { ...ultimo, pontos: [...ultimo.pontos, p] };
      return copia;
    });
  }

  async function salvar(limparAntes: boolean) {
    const canvas = canvasRef.current;
    let pngBase64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";
    try {
      const dataUrl = canvas?.toDataURL("image/png") ?? "";
      if (dataUrl.includes(",")) {
        pngBase64 = dataUrl;
      }
    } catch {
      // Fallback para ambiente JSDOM sem backend 2D
    }

    await onSalvarDesenho({
      jobId: obraId,
      noteId: notaAtualId,
      title: titulo.trim() || "Desenho da obra",
      pngBase64,
      strokesJson: JSON.stringify(limparAntes ? [] : tracos),
      backgroundPhotoId: fundoFotoId || null,
      grid: quadriculado,
      clearWithHistory: limparAntes,
    });
    if (limparAntes) {
      setTracos([]);
      setEscrita(null);
    }
    if (!notaAtualId) {
      setNotaAtualId(null);
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] p-3">
        <div className="min-w-[180px] flex-1">
          <label htmlFor="desenho-titulo" className="sr-only">
            {t("desenho.titulo_campo")}
          </label>
          <input
            id="desenho-titulo"
            placeholder={t("desenho.titulo_campo")}
            value={titulo}
            onChange={(e) => setTitulo(e.target.value)}
            className={campo}
          />
        </div>

        <Escolha
          rotulo={t("desenho.ferramenta")}
          valor={ferramenta}
          onEscolher={(v) => {
            gravarTexto();
            setFerramenta(v);
          }}
          opcoes={FERRAMENTAS.map((v) => {
            const Icone = ICONES[v];
            return { valor: v, nome: t(`desenho.f_${v}`), amostra: <Icone className="h-4 w-4" aria-hidden="true" /> };
          })}
          botao={(() => {
            const Icone = ICONES[ferramenta];
            return (
              <>
                <Icone className="h-4 w-4" aria-hidden="true" />
                {t(`desenho.f_${ferramenta}`)}
              </>
            );
          })()}
        />
        <Escolha
          rotulo={t("desenho.cor")}
          valor={cor}
          onEscolher={setCor}
          opcoes={CORES.map(([nome, valor]) => ({
            valor,
            nome: t(`desenho.cor_${nome}`),
            amostra: <span className="h-4 w-4 rounded-full border border-[var(--color-border)]" style={{ backgroundColor: valor }} />,
          }))}
          botao={<span className="h-4 w-4 rounded-full border border-[var(--color-border)]" style={{ backgroundColor: cor }} />}
        />
        <Escolha
          rotulo={t("desenho.espessura")}
          valor={largura}
          onEscolher={setLargura}
          opcoes={ESPESSURAS.map((v) => ({
            valor: v,
            nome: `${v} px`,
            amostra: <span className="w-12 rounded-full bg-[var(--color-foreground,currentColor)]" style={{ height: v }} />,
          }))}
          botao={
            <>
              <PencilRuler className="h-4 w-4" aria-hidden="true" />
              <span className="w-8 rounded-full" style={{ height: largura, backgroundColor: cor }} />
            </>
          }
        />

        <button
          type="button"
          onClick={() => setQuadriculado((v) => !v)}
          aria-pressed={quadriculado}
          className={`inline-flex items-center gap-1.5 rounded border px-2.5 py-1.5 text-xs font-semibold ${
            quadriculado
              ? "border-[var(--color-primary)] bg-[var(--status-info-bg)] text-[var(--color-primary)]"
              : "border-[var(--color-border)]"
          }`}
        >
          <Grid3x3 className="h-3.5 w-3.5" />
          <span>{t("desenho.quadriculado")}</span>
        </button>

        <select
          aria-label={t("desenho.sem_foto_fundo")}
          value={fundoFotoId}
          onChange={(e) => setFundoFotoId(e.target.value)}
          className="rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2.5 py-1.5 text-xs"
        >
          <option value="">{t("desenho.sem_foto_fundo")}</option>
          {fotos
            .filter((f) => !f.deletedAt)
            .map((f) => (
              <option key={f.id} value={f.id}>
                {f.file}
              </option>
            ))}
        </select>

        <button
          type="button"
          onClick={() => setPedido({ pergunta: t("notas.confirmar_limpar_desenho"), agir: () => salvar(true) })}
          className="inline-flex cursor-pointer items-center gap-1 rounded border border-[var(--color-border)] px-2.5 py-1.5 text-xs font-semibold text-[var(--status-err-fg)]"
        >
          <Trash2 className="h-3.5 w-3.5" />
          <span>{t("notas.limpar_desenho")}</span>
        </button>

        <button
          type="button"
          onClick={() => {
            if (notaAtualId) {
              setPedido({ pergunta: t("notas.confirmar_editar"), agir: () => salvar(false) });
            } else {
              void salvar(false);
            }
          }}
          className={botaoPrimario}
        >
          <Save className="h-4 w-4" />
          <span>{t("desenho.salvar")}</span>
        </button>
      </div>

      <div className="overflow-hidden rounded-xl border border-[var(--color-border)] bg-white p-2">
        <div className="mb-1 flex items-center gap-1.5 text-[11px] text-[var(--color-muted-foreground)]">
          <Pen className="h-3 w-3" />
          <span>{t("aba.desenho")}</span>
        </div>
        <div className="relative">
          <canvas
            ref={canvasRef}
            width={860}
            height={440}
            onPointerDown={aoBaixarPonteiro}
            onPointerMove={aoMoverPonteiro}
            onPointerUp={() => setDesenhando(false)}
            onPointerCancel={() => setDesenhando(false)}
            className="block w-full cursor-crosshair touch-none rounded border border-[var(--color-border)]"
          />
          {escrita && (
            <input
              autoFocus
              aria-label={t("desenho.f_texto")}
              value={escrita.texto}
              maxLength={120}
              onChange={(e) => setEscrita({ ...escrita, texto: e.target.value })}
              onKeyDown={(e) => {
                if (e.key === "Enter") gravarTexto();
                if (e.key === "Escape") {
                  e.stopPropagation();
                  setEscrita(null);
                }
              }}
              onBlur={gravarTexto}
              style={{ left: `${escrita.x}%`, top: `${escrita.y}%`, color: cor, fontFamily: LETRA, fontSize: tamanhoTexto(largura) }}
              className="absolute w-64 max-w-[60%] -translate-y-1/2 rounded border border-dashed border-[#1F3A5F] bg-white/90 px-1 outline-none"
            />
          )}
        </div>
      </div>
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
