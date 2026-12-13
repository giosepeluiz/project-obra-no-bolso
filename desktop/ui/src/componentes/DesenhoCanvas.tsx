import { useEffect, useRef, useState } from "react";
import { Eraser, Grid3x3, Pen, Save } from "lucide-react";
import type { Foto, IdiomaApp } from "../tipos";
import type { NotaDesenhoPayload } from "../api/tauri";
import { traduzir } from "../i18n";

interface Props {
  obraId: string;
  idioma: IdiomaApp;
  fotos: Foto[];
  carregarFotoUrl: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  onSalvarDesenho: (payload: NotaDesenhoPayload) => Promise<void>;
}

interface Ponto {
  x: number;
  y: number;
}

interface Traco {
  cor: string;
  largura: number;
  pontos: Ponto[];
}

export function DesenhoCanvas({
  obraId,
  idioma,
  fotos,
  carregarFotoUrl,
  onSalvarDesenho,
}: Props) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const [titulo, setTitulo] = useState("");
  const [quadriculado, setQuadriculado] = useState(true);
  const [cor, setCor] = useState("#15191E");
  const [fundoFotoId, setFundoFotoId] = useState<string>("");
  const [fundoDataUrl, setFundoDataUrl] = useState<string | null>(null);
  const [tracos, setTracos] = useState<Traco[]>([]);
  const [desenhando, setDesenhando] = useState(false);
  const [confirmarLimpar, setConfirmarLimpar] = useState(false);
  const [notaAtualId, setNotaAtualId] = useState<string | null>(null);

  const t = (k: string) => traduzir(idioma, k);

  useEffect(() => {
    let ativo = true;
    if (!fundoFotoId) {
      setFundoDataUrl(null);
      return;
    }
    void carregarFotoUrl(obraId, fundoFotoId, false).then((url) => {
      if (ativo) setFundoDataUrl(url);
    });
    return () => {
      ativo = false;
    };
  }, [obraId, fundoFotoId, carregarFotoUrl]);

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

      for (const tr of tracos) {
        if (tr.pontos.length < 2) continue;
        ctx.strokeStyle = tr.cor;
        ctx.lineWidth = tr.largura;
        ctx.lineCap = "round";
        ctx.lineJoin = "round";
        ctx.beginPath();
        ctx.moveTo(tr.pontos[0].x, tr.pontos[0].y);
        for (let i = 1; i < tr.pontos.length; i++) {
          ctx.lineTo(tr.pontos[i].x, tr.pontos[i].y);
        }
        ctx.stroke();
      }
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
    e.currentTarget.setPointerCapture(e.pointerId);
    setDesenhando(true);
    setTracos((prev) => [...prev, { cor, largura: 3, pontos: [posCanvas(e)] }]);
  }

  function aoMoverPonteiro(e: React.PointerEvent<HTMLCanvasElement>) {
    if (!desenhando) return;
    const p = posCanvas(e);
    setTracos((prev) => {
      if (prev.length === 0) return prev;
      const copia = [...prev];
      const ultimo = copia[copia.length - 1];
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
      obraId,
      notaId: notaAtualId,
      titulo: titulo.trim() || "Desenho da obra",
      pngBase64,
      tracosJson: JSON.stringify(limparAntes ? [] : tracos),
      fundoFotoId: fundoFotoId || null,
      quadriculado,
      limparComHistorico: limparAntes,
    });
    if (limparAntes) {
      setTracos([]);
      setConfirmarLimpar(false);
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
            className="w-full rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-1.5 text-sm"
          />
        </div>

        <div className="flex items-center gap-1.5">
          {["#15191E", "#1F3A5F", "#B42318"].map((c) => (
            <button
              key={c}
              type="button"
              aria-label={`Cor ${c}`}
              onClick={() => setCor(c)}
              className={`h-7 w-7 rounded-full border-2 ${
                cor === c ? "border-[var(--color-accent-warm)]" : "border-transparent"
              }`}
              style={{ backgroundColor: c }}
            />
          ))}
        </div>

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
            .filter((f) => !f.excluidoEm)
            .map((f) => (
              <option key={f.id} value={f.id}>
                {f.arquivo}
              </option>
            ))}
        </select>

        {confirmarLimpar ? (
          <div className="flex items-center gap-1.5 rounded bg-[var(--status-warn-bg)] px-2.5 py-1 text-xs">
            <span className="font-semibold text-[var(--status-warn-fg)]">
              {t("notas.confirmar_limpar_desenho")}
            </span>
            <button
              type="button"
              onClick={() => void salvar(true)}
              className="rounded bg-[var(--status-err-fg)] px-2 py-1 font-semibold text-white"
            >
              {t("comum.confirmar")}
            </button>
            <button
              type="button"
              onClick={() => setConfirmarLimpar(false)}
              className="rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2 py-1"
            >
              {t("comum.cancelar")}
            </button>
          </div>
        ) : (
          <button
            type="button"
            onClick={() => setConfirmarLimpar(true)}
            className="inline-flex items-center gap-1 rounded border border-[var(--color-border)] px-2.5 py-1.5 text-xs font-semibold text-[var(--status-err-fg)]"
          >
            <Eraser className="h-3.5 w-3.5" />
            <span>{t("notas.limpar_desenho")}</span>
          </button>
        )}

        <button
          type="button"
          onClick={() => void salvar(false)}
          className="inline-flex items-center gap-1.5 rounded bg-[var(--color-primary)] px-3 py-1.5 text-xs font-semibold text-[var(--color-on-primary)]"
        >
          <Save className="h-3.5 w-3.5" />
          <span>{t("desenho.salvar")}</span>
        </button>
      </div>

      <div className="overflow-hidden rounded-xl border border-[var(--color-border)] bg-white p-2">
        <div className="mb-1 flex items-center gap-1.5 text-[11px] text-[var(--color-muted-foreground)]">
          <Pen className="h-3 w-3" />
          <span>{t("aba.desenho")}</span>
        </div>
        <canvas
          ref={canvasRef}
          width={860}
          height={440}
          onPointerDown={aoBaixarPonteiro}
          onPointerMove={aoMoverPonteiro}
          onPointerUp={() => setDesenhando(false)}
          onPointerCancel={() => setDesenhando(false)}
          className="w-full cursor-crosshair touch-none rounded border border-[var(--color-border)]"
        />
      </div>
    </div>
  );
}
