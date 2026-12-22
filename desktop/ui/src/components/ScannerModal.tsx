// Janela dedicada de digitalização no PC inspirada em `project-scanner`:
// seleção de scanner WIA, fonte, tamanho, modo de cor (alterável após digitalizar),
// resolução DPI, otimização automática e edição rápida (recortar, girar, inclinação, brilho, contraste e limiar P&B).
import { useCallback, useEffect, useRef, useState } from "react";
import {
  IcoCerto, IcoControles, IcoCopiar, IcoFechar, IcoGirarDir, IcoGirarEsq,
  IcoGuardar, IcoImprimir, IcoLixo, IcoRecortar, IcoSincronizar,
} from "../icons";
import type { CapturaScannerInput, IdiomaApp, ResultadoCapturaScanner, ScannerInfo } from "../types";
import { traduzir } from "../i18n";
import { Interruptor, botaoPrimario, botaoSecundario, campo } from "./ui";

type ModoCor = "cor" | "cinza" | "pb";

interface TamanhoDoc {
  id: string;
  nome: string;
  larguraCm: number;
  alturaCm: number;
}

const TAMANHOS: TamanhoDoc[] = [
  { id: "a4", nome: "A4 (21 × 29.7 cm)", larguraCm: 21.0, alturaCm: 29.7 },
  { id: "a5", nome: "A5 (14.8 × 21 cm)", larguraCm: 14.8, alturaCm: 21.0 },
  { id: "a6", nome: "A6 (10.5 × 14.8 cm)", larguraCm: 10.5, alturaCm: 14.8 },
  { id: "b5", nome: "B5 (17.6 × 25 cm)", larguraCm: 17.6, alturaCm: 25.0 },
  { id: "b6", nome: "B6 (12.5 × 17.6 cm)", larguraCm: 12.5, alturaCm: 17.6 },
  { id: "carta", nome: "Carta (21.59 × 27.94 cm)", larguraCm: 21.59, alturaCm: 27.94 },
  { id: "executivo", nome: "Executivo (18.42 × 26.67 cm)", larguraCm: 18.42, alturaCm: 26.67 },
  { id: "10x15", nome: "Foto 10 × 15 cm", larguraCm: 10.0, alturaCm: 15.0 },
  { id: "13x18", nome: "Foto 13 × 18 cm", larguraCm: 13.0, alturaCm: 18.0 },
  { id: "cartao", nome: "Cartão de visita (8.5 × 5.5 cm)", larguraCm: 8.5, alturaCm: 5.5 },
  { id: "maximo", nome: "", larguraCm: 0, alturaCm: 0 },
];

const RESOLUCOES = [75, 150, 300, 600, 1200];
const CHAVE_PREFS = "obra_no_bolso_scanner_prefs";

interface AjustesPagina {
  rotacao90: number; // 0 | 90 | 180 | 270
  inclinacao: number; // -15..15
  brilho: number; // -60..60
  contraste: number; // -60..60
  fatorPb: number; // 75..105 (% da média local; 90 padrão do project-scanner)
  recorte: { x: number; y: number; w: number; h: number } | null;
}

const AJUSTE_PADRAO: AjustesPagina = {
  rotacao90: 0,
  inclinacao: 0,
  brilho: 0,
  contraste: 0,
  fatorPb: 90,
  recorte: null,
};

interface PaginaScan {
  id: string;
  originalUrl: string;
  largura: number;
  altura: number;
  dpi: number;
  ajustes: AjustesPagina;
}

interface Props {
  aberto: boolean;
  idioma: IdiomaApp;
  vagasRestantes: number;
  onFechar: () => void;
  onListarScanners: () => Promise<ScannerInfo[]>;
  onCapturarScanner: (input: CapturaScannerInput) => Promise<ResultadoCapturaScanner>;
  onSalvarPaginas: (base64Jpegs: string[]) => Promise<void>;
}

function carregarPrefs() {
  try {
    const raw = localStorage.getItem(CHAVE_PREFS);
    if (!raw) return null;
    return JSON.parse(raw) as Partial<{
      scannerNome: string;
      tamanhoId: string;
      modo: ModoCor;
      dpi: number;
      otimizar: boolean;
    }>;
  } catch {
    return null;
  }
}

function salvarPrefs(p: { scannerNome: string; tamanhoId: string; modo: ModoCor; dpi: number; otimizar: boolean }) {
  try {
    localStorage.setItem(CHAVE_PREFS, JSON.stringify(p));
  } catch {
    // armazenamento opcional
  }
}

function carregarImagem(url: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.onload = () => resolve(img);
    img.onerror = () => reject(new Error("Falha ao decodificar imagem digitalizada."));
    img.src = url;
  });
}

/**
 * Renderiza a página aplicando rotação, inclinação, recorte, brilho/contraste e o modo
 * de cor (Cor, Cinza ou P&B adaptativo por imagem integral de `project-scanner/src/Comum.cs`).
 */
function renderizarCanvasPagina(
  img: HTMLImageElement,
  modo: ModoCor,
  ajustes: AjustesPagina,
  maxLado: number,
  aplicarRecorte: boolean,
): HTMLCanvasElement {
  const rad90 = ((ajustes.rotacao90 % 360) * Math.PI) / 180;
  const trocouEixos = ajustes.rotacao90 === 90 || ajustes.rotacao90 === 270;
  const baseW = trocouEixos ? img.height : img.width;
  const baseH = trocouEixos ? img.width : img.height;
  const escala = maxLado > 0 ? Math.min(1, maxLado / Math.max(baseW, baseH)) : 1;
  const wRot = Math.max(1, Math.round(baseW * escala));
  const hRot = Math.max(1, Math.round(baseH * escala));

  const buf = document.createElement("canvas");
  buf.width = wRot;
  buf.height = hRot;
  const ctx = buf.getContext("2d", { willReadFrequently: true })!;
  ctx.fillStyle = "#ffffff";
  ctx.fillRect(0, 0, wRot, hRot);
  ctx.save();
  ctx.translate(wRot / 2, hRot / 2);
  ctx.rotate(rad90 + (ajustes.inclinacao * Math.PI) / 180);
  const drawW = Math.round(img.width * escala);
  const drawH = Math.round(img.height * escala);
  ctx.drawImage(img, -drawW / 2, -drawH / 2, drawW, drawH);
  ctx.restore();

  const imgData = ctx.getImageData(0, 0, wRot, hRot);
  const d = imgData.data;
  const fatorContraste = (259 * (ajustes.contraste + 255)) / (255 * (259 - ajustes.contraste));

  if (ajustes.brilho !== 0 || ajustes.contraste !== 0 || modo === "cinza") {
    for (let i = 0; i < d.length; i += 4) {
      let r = fatorContraste * (d[i] + ajustes.brilho - 128) + 128;
      let g = fatorContraste * (d[i + 1] + ajustes.brilho - 128) + 128;
      let b = fatorContraste * (d[i + 2] + ajustes.brilho - 128) + 128;
      r = r < 0 ? 0 : r > 255 ? 255 : r;
      g = g < 0 ? 0 : g > 255 ? 255 : g;
      b = b < 0 ? 0 : b > 255 ? 255 : b;
      if (modo === "cinza") {
        const lum = Math.round((r * 299 + g * 587 + b * 114) / 1000);
        d[i] = d[i + 1] = d[i + 2] = lum;
      } else {
        d[i] = r;
        d[i + 1] = g;
        d[i + 2] = b;
      }
    }
  }

  if (modo === "pb") {
    const lum = new Uint8Array(wRot * hRot);
    for (let p = 0, i = 0; p < lum.length; p++, i += 4) {
      lum[p] = Math.round((d[i] * 299 + d[i + 1] * 587 + d[i + 2] * 114) / 1000);
    }
    const W1 = wRot + 1;
    const integ = new Float64Array(W1 * (hRot + 1));
    for (let y = 0; y < hRot; y++) {
      let soma = 0;
      for (let x = 0; x < wRot; x++) {
        soma += lum[y * wRot + x];
        integ[(y + 1) * W1 + x + 1] = integ[y * W1 + x + 1] + soma;
      }
    }
    const raio = Math.max(12, Math.floor(Math.min(wRot, hRot) / 40));
    const pretoSeguro = 110;
    const fator = ajustes.fatorPb / 100;
    for (let y = 0; y < hRot; y++) {
      const y0 = Math.max(0, y - raio);
      const y1 = Math.min(hRot, y + raio + 1);
      for (let x = 0; x < wRot; x++) {
        const x0 = Math.max(0, x - raio);
        const x1 = Math.min(wRot, x + raio + 1);
        const s = integ[y1 * W1 + x1] - integ[y0 * W1 + x1] - integ[y1 * W1 + x0] + integ[y0 * W1 + x0];
        const media = s / ((x1 - x0) * (y1 - y0));
        const l = lum[y * wRot + x];
        const v = l < pretoSeguro || l < media * fator ? 0 : 255;
        const i = (y * wRot + x) * 4;
        d[i] = d[i + 1] = d[i + 2] = v;
      }
    }
  }
  ctx.putImageData(imgData, 0, 0);

  if (!aplicarRecorte || !ajustes.recorte) return buf;
  const rx = Math.round(ajustes.recorte.x * wRot);
  const ry = Math.round(ajustes.recorte.y * hRot);
  const rw = Math.max(8, Math.round(ajustes.recorte.w * wRot));
  const rh = Math.max(8, Math.round(ajustes.recorte.h * hRot));
  const out = document.createElement("canvas");
  out.width = rw;
  out.height = rh;
  out.getContext("2d")!.drawImage(buf, rx, ry, rw, rh, 0, 0, rw, rh);
  return out;
}

export function ScannerModal({
  aberto,
  idioma,
  vagasRestantes,
  onFechar,
  onListarScanners,
  onCapturarScanner,
  onSalvarPaginas,
}: Props) {
  const t = useCallback((k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v), [idioma]);
  const prefsIniciais = carregarPrefs();

  const [scanners, setScanners] = useState<ScannerInfo[]>([]);
  const [scannerId, setScannerId] = useState("");
  const [detectando, setDetectando] = useState(false);
  const [tamanhoId, setTamanhoId] = useState(prefsIniciais?.tamanhoId ?? "a4");
  const [modo, setModo] = useState<ModoCor>(prefsIniciais?.modo ?? "pb");
  const [dpi, setDpi] = useState<number>(prefsIniciais?.dpi ?? 300);
  const [otimizar, setOtimizar] = useState<boolean>(prefsIniciais?.otimizar ?? true);

  const [digitalizando, setDigitalizando] = useState(false);
  const [salvando, setSalvando] = useState(false);
  const [erro, setErro] = useState<string | null>(null);
  const [copiado, setCopiado] = useState(false);
  const [paginas, setPaginas] = useState<PaginaScan[]>([]);
  const [indiceAtual, setIndiceAtual] = useState(0);
  const [mostrarEditor, setMostrarEditor] = useState(false);
  const [modoRecorte, setModoRecorte] = useState(false);
  const [recorteIni, setRecorteIni] = useState<{ x: number; y: number } | null>(null);

  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const onListarScannersRef = useRef(onListarScanners);
  onListarScannersRef.current = onListarScanners;
  const abertoAnteriorRef = useRef(false);
  const paginaAtual = paginas[indiceAtual] ?? null;

  const detectar = useCallback(async () => {
    setDetectando(true);
    setErro(null);
    try {
      const lista = await onListarScannersRef.current();
      setScanners(lista);
      if (lista.length > 0) {
        const prefNome = carregarPrefs()?.scannerNome;
        const achado = lista.find((s) => s.name === prefNome) ?? lista[0];
        setScannerId((prev) => (prev && lista.some((s) => s.id === prev) ? prev : achado.id));
      } else {
        setScannerId("");
      }
    } catch (e) {
      setErro(e instanceof Error ? e.message : String(e));
    } finally {
      setDetectando(false);
    }
  }, []);

  useEffect(() => {
    const abriuAgora = aberto && !abertoAnteriorRef.current;
    abertoAnteriorRef.current = aberto;
    if (!abriuAgora) return;
    setErro(null);
    setPaginas([]);
    setIndiceAtual(0);
    setMostrarEditor(false);
    setModoRecorte(false);
    void detectar();
  }, [aberto, detectar]);

  useEffect(() => {
    if (!aberto) return;
    const scannerNome = scanners.find((s) => s.id === scannerId)?.name ?? "";
    salvarPrefs({ scannerNome, tamanhoId, modo, dpi, otimizar });
  }, [aberto, scanners, scannerId, tamanhoId, modo, dpi, otimizar]);

  useEffect(() => {
    if (!aberto) return;
    const tecla = (e: KeyboardEvent) => {
      if (e.key === "Escape" && !digitalizando && !salvando) onFechar();
    };
    window.addEventListener("keydown", tecla);
    return () => window.removeEventListener("keydown", tecla);
  }, [aberto, digitalizando, salvando, onFechar]);

  useEffect(() => {
    let ativo = true;
    const canvas = canvasRef.current;
    if (!canvas || !paginaAtual) return;
    void carregarImagem(paginaAtual.originalUrl).then((img) => {
      if (!ativo || !canvasRef.current) return;
      const rendered = renderizarCanvasPagina(img, modo, paginaAtual.ajustes, 1100, !modoRecorte);
      const out = canvasRef.current;
      out.width = rendered.width;
      out.height = rendered.height;
      const c = out.getContext("2d")!;
      c.drawImage(rendered, 0, 0);

      if (modoRecorte) {
        const rec = paginaAtual.ajustes.recorte ?? { x: 0.05, y: 0.05, w: 0.9, h: 0.9 };
        const rx = rec.x * out.width;
        const ry = rec.y * out.height;
        const rw = rec.w * out.width;
        const rh = rec.h * out.height;
        c.fillStyle = "rgba(0,0,0,0.45)";
        c.fillRect(0, 0, out.width, ry);
        c.fillRect(0, ry + rh, out.width, out.height - (ry + rh));
        c.fillRect(0, ry, rx, rh);
        c.fillRect(rx + rw, ry, out.width - (rx + rw), rh);
        c.strokeStyle = "#ffffff";
        c.lineWidth = Math.max(2, out.width / 320);
        c.strokeRect(rx, ry, rw, rh);
        c.strokeStyle = "rgba(255,255,255,0.4)";
        c.lineWidth = 1;
        for (let i = 1; i <= 2; i++) {
          c.beginPath();
          c.moveTo(rx + (rw * i) / 3, ry);
          c.lineTo(rx + (rw * i) / 3, ry + rh);
          c.moveTo(rx, ry + (rh * i) / 3);
          c.lineTo(rx + rw, ry + (rh * i) / 3);
          c.stroke();
        }
      }
    });
    return () => {
      ativo = false;
    };
  }, [paginaAtual, modo, modoRecorte]);

  if (!aberto) return null;

  const vagasDisponiveis = Math.max(0, vagasRestantes - paginas.length);
  const tamanhoObj = TAMANHOS.find((x) => x.id === tamanhoId) ?? TAMANHOS[0];

  function atualizarAjuste(patch: Partial<AjustesPagina>) {
    setPaginas((prev) =>
      prev.map((p, idx) => (idx === indiceAtual ? { ...p, ajustes: { ...p.ajustes, ...patch } } : p)),
    );
  }

  async function iniciarDigitalizacao() {
    if (!scannerId || vagasDisponiveis <= 0) return;
    setErro(null);
    setDigitalizando(true);
    try {
      const res = await onCapturarScanner({
        deviceId: scannerId,
        dpi,
        widthCm: tamanhoObj.larguraCm,
        heightCm: tamanhoObj.alturaCm,
        optimize: otimizar,
      });
      const nova: PaginaScan = {
        id: `${Date.now()}-${Math.random()}`,
        originalUrl: res.dataUrl,
        largura: res.width,
        altura: res.height,
        dpi: res.dpi,
        ajustes: { ...AJUSTE_PADRAO },
      };
      setPaginas((prev) => {
        const prox = [...prev, nova];
        setIndiceAtual(prox.length - 1);
        return prox;
      });
    } catch (e) {
      setErro(e instanceof Error ? e.message : String(e));
    } finally {
      setDigitalizando(false);
    }
  }

  async function copiarImagem() {
    if (!paginaAtual) return;
    try {
      const img = await carregarImagem(paginaAtual.originalUrl);
      const rendered = renderizarCanvasPagina(img, modo, paginaAtual.ajustes, 0, true);
      const blob = await new Promise<Blob | null>((resolve) => rendered.toBlob(resolve, "image/png"));
      if (blob && navigator.clipboard && "ClipboardItem" in window) {
        await navigator.clipboard.write([new ClipboardItem({ "image/png": blob })]);
        setCopiado(true);
        setTimeout(() => setCopiado(false), 1800);
      }
    } catch (e) {
      setErro(e instanceof Error ? e.message : String(e));
    }
  }

  async function salvarTodasNaObra() {
    if (paginas.length === 0) return;
    setErro(null);
    setSalvando(true);
    try {
      const saidas: string[] = [];
      for (const pag of paginas) {
        const img = await carregarImagem(pag.originalUrl);
        const rendered = renderizarCanvasPagina(img, modo, pag.ajustes, 0, true);
        const dataUrl = rendered.toDataURL("image/jpeg", 0.92);
        const base64 = dataUrl.split(",")[1] ?? "";
        if (base64) saidas.push(base64);
      }
      await onSalvarPaginas(saidas);
      onFechar();
    } catch (e) {
      setErro(e instanceof Error ? e.message : String(e));
    } finally {
      setSalvando(false);
    }
  }

  function pontoNormalizado(e: React.PointerEvent<HTMLCanvasElement>) {
    const rect = e.currentTarget.getBoundingClientRect();
    const x = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
    const y = Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height));
    return { x, y };
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="titulo-scanner-modal"
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/55 p-4"
    >
      <div className="flex h-[88vh] w-full max-w-6xl flex-col overflow-hidden rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] shadow-2xl">
        <div className="flex items-center justify-between border-b border-[var(--color-border)] px-5 py-3">
          <div className="flex items-center gap-2.5">
            <IcoImprimir className="h-5 w-5 text-[var(--color-primary)]" aria-hidden="true" />
            <h2 id="titulo-scanner-modal" className="text-base font-bold text-[var(--color-foreground)]">
              {t("scanner.titulo")}
            </h2>
          </div>
          <button
            type="button"
            disabled={digitalizando || salvando}
            onClick={onFechar}
            aria-label={t("comum.fechar")}
            className="rounded-md p-2 text-[var(--color-muted-foreground)] hover:bg-[var(--color-surface-muted)]"
          >
            <IcoFechar className="h-4 w-4" />
          </button>
        </div>

        <div className="flex min-h-0 flex-1 flex-col md:flex-row">
          {/* Painel esquerdo: configurações do scanner (igual project-scanner) */}
          <aside className="w-full shrink-0 space-y-3 overflow-y-auto border-b border-[var(--color-border)] bg-[var(--color-surface)] p-4 md:w-80 md:border-r md:border-b-0">
            <div>
              <div className="mb-1 flex items-center justify-between">
                <label htmlFor="sel-scanner" className="text-xs font-semibold">
                  {t("scanner.dispositivo")}
                </label>
                <button
                  type="button"
                  disabled={detectando || digitalizando}
                  onClick={() => void detectar()}
                  className="inline-flex cursor-pointer items-center gap-1 text-xs font-semibold text-[var(--color-primary)] hover:underline"
                >
                  <IcoSincronizar className={`h-3 w-3 ${detectando ? "animate-spin" : ""}`} aria-hidden="true" />
                  <span>{detectando ? t("scanner.detectando") : t("scanner.detectar")}</span>
                </button>
              </div>
              <select
                id="sel-scanner"
                value={scannerId}
                disabled={scanners.length === 0 || digitalizando}
                onChange={(e) => setScannerId(e.target.value)}
                className={campo}
              >
                {scanners.length === 0 ? (
                  <option value="">{detectando ? t("scanner.detectando") : t("scanner.nenhum")}</option>
                ) : (
                  scanners.map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.name}
                    </option>
                  ))
                )}
              </select>
            </div>

            <div>
              <label htmlFor="sel-fonte" className="mb-1 block text-xs font-semibold">
                {t("scanner.fonte")}
              </label>
              <select id="sel-fonte" disabled value="vidro" className={campo}>
                <option value="vidro">{t("scanner.fonte_vidro")}</option>
              </select>
            </div>

            <div>
              <label htmlFor="sel-tamanho" className="mb-1 block text-xs font-semibold">
                {t("scanner.tamanho")}
              </label>
              <select
                id="sel-tamanho"
                value={tamanhoId}
                disabled={digitalizando}
                onChange={(e) => setTamanhoId(e.target.value)}
                className={campo}
              >
                {TAMANHOS.map((tm) => (
                  <option key={tm.id} value={tm.id}>
                    {tm.id === "maximo" ? t("scanner.tamanho_maximo") : tm.nome}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label htmlFor="sel-modo" className="mb-1 block text-xs font-semibold">
                {t("scanner.modo")}
              </label>
              <select
                id="sel-modo"
                value={modo}
                disabled={digitalizando}
                onChange={(e) => setModo(e.target.value as ModoCor)}
                className={campo}
              >
                <option value="cor">{t("scanner.modo_cor")}</option>
                <option value="cinza">{t("scanner.modo_cinza")}</option>
                <option value="pb">{t("scanner.modo_pb")}</option>
              </select>
            </div>

            <div>
              <label htmlFor="sel-dpi" className="mb-1 block text-xs font-semibold">
                {t("scanner.dpi")}
              </label>
              <select
                id="sel-dpi"
                value={dpi}
                disabled={digitalizando}
                onChange={(e) => setDpi(Number(e.target.value))}
                className={campo}
              >
                {RESOLUCOES.map((r) => (
                  <option key={r} value={r}>
                    {r} DPI
                  </option>
                ))}
              </select>
            </div>

            <Interruptor rotulo={t("scanner.otimizar")} ligado={otimizar} onMudar={setOtimizar} />

            <button
              type="button"
              disabled={!scannerId || digitalizando || salvando || vagasDisponiveis <= 0}
              onClick={() => void iniciarDigitalizacao()}
              className={`w-full ${botaoPrimario}`}
            >
              <IcoImprimir className="h-4 w-4" aria-hidden="true" />
              <span>{digitalizando ? t("scanner.digitalizando") : t("scanner.digitalizar_btn")}</span>
            </button>

            <p className="text-xs text-[var(--color-muted-foreground)]">
              {t("scanner.limite_paginas", { n: vagasDisponiveis })}
            </p>

            {erro && (
              <p role="alert" className="rounded-md bg-[var(--status-err-bg)] px-2.5 py-2 text-xs font-medium text-[var(--status-err-fg)]">
                {erro}
              </p>
            )}
          </aside>

          {/* Painel direito: pré-visualização, faixa de páginas, edição rápida e salvar */}
          <div className="flex min-h-0 flex-1 flex-col bg-[var(--color-surface-muted)]">
            <div className="relative flex min-h-0 flex-1 items-center justify-center overflow-auto p-4">
              {!paginaAtual ? (
                <div className="text-center text-sm text-[var(--color-muted-foreground)]">
                  <IcoImprimir className="mx-auto mb-2 h-10 w-10 opacity-40" aria-hidden="true" />
                  <p>{t("scanner.previa_vazia")}</p>
                </div>
              ) : (
                <canvas
                  ref={canvasRef}
                  onPointerDown={(e) => {
                    if (!modoRecorte) return;
                    e.currentTarget.setPointerCapture(e.pointerId);
                    const p = pontoNormalizado(e);
                    setRecorteIni(p);
                    atualizarAjuste({ recorte: { x: p.x, y: p.y, w: 0.01, h: 0.01 } });
                  }}
                  onPointerMove={(e) => {
                    if (!modoRecorte || !recorteIni) return;
                    const p = pontoNormalizado(e);
                    const x = Math.min(recorteIni.x, p.x);
                    const y = Math.min(recorteIni.y, p.y);
                    const w = Math.max(0.02, Math.abs(p.x - recorteIni.x));
                    const h = Math.max(0.02, Math.abs(p.y - recorteIni.y));
                    atualizarAjuste({ recorte: { x, y, w, h } });
                  }}
                  onPointerUp={() => setRecorteIni(null)}
                  className={`max-h-full max-w-full rounded border border-[var(--color-border)] bg-white shadow-md ${
                    modoRecorte ? "cursor-crosshair" : ""
                  }`}
                />
              )}
            </div>

            {mostrarEditor && paginaAtual && (
              <div className="flex flex-wrap items-center gap-4 border-t border-[var(--color-border)] bg-[var(--color-surface)] px-4 py-2.5 text-xs">
                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    onClick={() => atualizarAjuste({ rotacao90: (paginaAtual.ajustes.rotacao90 + 270) % 360 })}
                    className={`${botaoSecundario} !h-8 !px-2.5 !text-xs`}
                  >
                    <IcoGirarEsq className="h-3.5 w-3.5" aria-hidden="true" />
                    {t("scanner.girar_esq")}
                  </button>
                  <button
                    type="button"
                    onClick={() => atualizarAjuste({ rotacao90: (paginaAtual.ajustes.rotacao90 + 90) % 360 })}
                    className={`${botaoSecundario} !h-8 !px-2.5 !text-xs`}
                  >
                    <IcoGirarDir className="h-3.5 w-3.5" aria-hidden="true" />
                    {t("scanner.girar_dir")}
                  </button>
                  <button
                    type="button"
                    onClick={() => setModoRecorte((v) => !v)}
                    className={`${modoRecorte ? botaoPrimario : botaoSecundario} !h-8 !px-2.5 !text-xs`}
                  >
                    <IcoRecortar className="h-3.5 w-3.5" aria-hidden="true" />
                    {t("scanner.recortar")}
                  </button>
                  {paginaAtual.ajustes.recorte && (
                    <button
                      type="button"
                      onClick={() => atualizarAjuste({ recorte: null })}
                      className={`${botaoSecundario} !h-8 !px-2.5 !text-xs`}
                    >
                      {t("scanner.limpar_recorte")}
                    </button>
                  )}
                </div>

                <label className="flex items-center gap-2">
                  <span>{t("scanner.inclinacao")}</span>
                  <input
                    type="range"
                    min={-15}
                    max={15}
                    step={0.5}
                    value={paginaAtual.ajustes.inclinacao}
                    onChange={(e) => atualizarAjuste({ inclinacao: Number(e.target.value) })}
                  />
                  <span className="w-10 text-right tabular-nums">{paginaAtual.ajustes.inclinacao}°</span>
                </label>

                <label className="flex items-center gap-2">
                  <span>{t("scanner.brilho")}</span>
                  <input
                    type="range"
                    min={-50}
                    max={50}
                    value={paginaAtual.ajustes.brilho}
                    onChange={(e) => atualizarAjuste({ brilho: Number(e.target.value) })}
                  />
                </label>

                <label className="flex items-center gap-2">
                  <span>{t("scanner.contraste")}</span>
                  <input
                    type="range"
                    min={-50}
                    max={50}
                    value={paginaAtual.ajustes.contraste}
                    onChange={(e) => atualizarAjuste({ contraste: Number(e.target.value) })}
                  />
                </label>

                {modo === "pb" && (
                  <label className="flex items-center gap-2">
                    <span>{t("scanner.limiar")}</span>
                    <input
                      type="range"
                      min={75}
                      max={105}
                      value={paginaAtual.ajustes.fatorPb}
                      onChange={(e) => atualizarAjuste({ fatorPb: Number(e.target.value) })}
                    />
                  </label>
                )}

                <button
                  type="button"
                  onClick={() => {
                    setModoRecorte(false);
                    atualizarAjuste({ ...AJUSTE_PADRAO });
                  }}
                  className={`${botaoSecundario} !h-8 !px-2.5 !text-xs`}
                >
                  {t("scanner.redefinir")}
                </button>
              </div>
            )}

            {paginas.length > 0 && (
              <div className="flex items-center gap-2 overflow-x-auto border-t border-[var(--color-border)] bg-[var(--color-surface)] px-4 py-2">
                {paginas.map((p, i) => (
                  <div
                    key={p.id}
                    className={`relative flex shrink-0 items-center gap-1.5 rounded-lg border p-1 ${
                      i === indiceAtual ? "border-[var(--color-primary)] bg-[var(--status-info-bg)]" : "border-[var(--color-border)]"
                    }`}
                  >
                    <button type="button" onClick={() => setIndiceAtual(i)} className="cursor-pointer">
                      <img src={p.originalUrl} alt={`Página ${i + 1}`} className="h-12 w-10 rounded object-cover" />
                    </button>
                    <button
                      type="button"
                      aria-label={t("comum.excluir")}
                      onClick={() => {
                        setPaginas((prev) => prev.filter((_, idx) => idx !== i));
                        setIndiceAtual((prev) => Math.max(0, prev - (i <= prev ? 1 : 0)));
                      }}
                      className="rounded p-1 text-[var(--color-muted-foreground)] hover:text-[var(--status-err-fg)]"
                    >
                      <IcoLixo className="h-3.5 w-3.5" aria-hidden="true" />
                    </button>
                  </div>
                ))}
              </div>
            )}

            <div className="flex flex-wrap items-center justify-between gap-2 border-t border-[var(--color-border)] bg-[var(--color-surface)] px-4 py-3">
              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  disabled={!paginaAtual}
                  onClick={() => setMostrarEditor((v) => !v)}
                  className={`${mostrarEditor ? botaoPrimario : botaoSecundario} !h-9 !px-3 !text-xs`}
                >
                  <IcoControles className="h-4 w-4" aria-hidden="true" />
                  <span>{t("scanner.edicao_rapida")}</span>
                </button>
                <button
                  type="button"
                  disabled={!paginaAtual}
                  onClick={() => void copiarImagem()}
                  className={`${botaoSecundario} !h-9 !px-3 !text-xs`}
                >
                  {copiado ? <IcoCerto className="h-4 w-4 text-emerald-600" aria-hidden="true" /> : <IcoCopiar className="h-4 w-4" aria-hidden="true" />}
                  <span>{copiado ? t("comum.copiado") : t("scanner.copiar")}</span>
                </button>
              </div>
              <button
                type="button"
                disabled={paginas.length === 0 || salvando || digitalizando}
                onClick={() => void salvarTodasNaObra()}
                className={botaoPrimario}
              >
                <IcoGuardar className="h-4 w-4" aria-hidden="true" />
                <span>{salvando ? t("scanner.salvando") : t("scanner.salvar_obra")}</span>
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
