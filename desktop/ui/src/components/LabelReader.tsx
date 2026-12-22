// Ler a etiqueta do equipamento: escolhe-se o texto em cima da própria imagem (foto ou câmera ao vivo).
// Se o modelo estiver na lista de encastres, preenche tudo sem perguntar.
import { useCallback, useEffect, useRef, useState, type PointerEvent as Ponteiro } from "react";
import { IcoCerto, IcoFechar, IcoLerTexto, IcoRefazer } from "../icons";
import type { ItemCatalogo, LeituraFoto, PalavraLida } from "../types";
import { BotaoIcone, botaoPrimario, botaoSecundario } from "./ui";

/** Palavras entre a primeira e a última tocadas, na ordem de leitura, somadas às que já estavam. */
export const intervalo = (base: number[], de: number, ate: number): number[] => {
  const [a, b] = de < ate ? [de, ate] : [ate, de];
  return [...new Set([...base, ...Array.from({ length: b - a + 1 }, (_, i) => a + i)])].sort((x, y) => x - y);
};

/** A palavra sob o ponto (0 a 1), ou a mais próxima quando se arrasta entre elas. */
export function palavraEm(palavras: PalavraLida[], x: number, y: number): number {
  let melhor = -1;
  let menor = Infinity;
  palavras.forEach((p, i) => {
    const dx = Math.max(p.x - x, 0, x - p.x - p.w);
    const dy = Math.max(p.y - y, 0, y - p.y - p.h);
    const d = dx * dx + dy * dy * 4;
    if (d < menor) { menor = d; melhor = i; }
  });
  return melhor;
}

function Palavras({ palavras, marcadas, onMarcar, onTocar }: { palavras: PalavraLida[]; marcadas: number[]; onMarcar: (m: number[]) => void; onTocar: () => void }) {
  const arraste = useRef<{ de: number; base: number[]; andou: boolean } | null>(null);
  const alternar = (i: number) => onMarcar(marcadas.includes(i) ? marcadas.filter((x) => x !== i) : intervalo(marcadas, i, i));
  const mover = (e: Ponteiro<HTMLDivElement>) => {
    const a = arraste.current;
    if (!a) return;
    const r = e.currentTarget.getBoundingClientRect();
    const i = palavraEm(palavras, (e.clientX - r.left) / r.width, (e.clientY - r.top) / r.height);
    if (i < 0 || (i === a.de && !a.andou)) return;
    a.andou = true;
    onMarcar(intervalo(a.base, a.de, i));
  };
  return (
    <div className="absolute inset-0 touch-none select-none" onPointerMove={mover} onPointerUp={() => { arraste.current = null; }} onPointerCancel={() => { arraste.current = null; }}>
      {palavras.map((p, i) => (
        <button
          key={i}
          type="button"
          aria-pressed={marcadas.includes(i)}
          aria-label={p.text}
          onPointerDown={(e) => {
            // O toque prende o ponteiro ao botão: solta-se para o arraste chegar às outras palavras.
            (e.target as HTMLElement).releasePointerCapture?.(e.pointerId);
            onTocar();
            arraste.current = { de: i, base: marcadas, andou: false };
          }}
          onClick={(e) => { if (e.detail === 0 || !arrastou(arraste)) alternar(i); }}
          style={{ left: `${p.x * 100}%`, top: `${p.y * 100}%`, width: `${p.w * 100}%`, height: `${p.h * 100}%` }}
          className={`absolute cursor-text rounded-[3px] ring-1 ${marcadas.includes(i) ? "bg-[#4C8DFF]/50 ring-[#4C8DFF]" : "bg-white/15 ring-white/60 hover:bg-[#4C8DFF]/30"}`}
        />
      ))}
    </div>
  );
}
const arrastou = (r: { current: { andou: boolean } | null }) => r.current?.andou ?? false;

const LADO_MAX = 1600;
const PAUSA_MS = 350;

export function LeitorEtiqueta({ foto, t, lerQuadro, guardarQuadro, onAchou, onTexto, onFechar }: {
  /** Foto já lida; sem ela, abre a câmera do computador. */
  foto?: LeituraFoto;
  t: (k: string, v?: Record<string, string | number>) => string;
  lerQuadro: (base64: string) => Promise<LeituraFoto>;
  guardarQuadro: (base64: string) => Promise<string>;
  onAchou: (item: ItemCatalogo, caminho: string) => void;
  onTexto: (texto: string, caminho: string) => void;
  onFechar: () => void;
}) {
  const video = useRef<HTMLVideoElement>(null);
  const [palavras, setPalavras] = useState<PalavraLida[]>(foto?.words ?? []);
  const [marcadas, setMarcadas] = useState<number[]>([]);
  /** Quadro da última leitura; ao começar a escolher, a imagem para nele. */
  const ultimo = useRef<string | null>(null);
  const [parado, setParado] = useState<string | null>(null);
  const [erro, setErro] = useState("");
  const aoVivo = !foto && !parado;

  // Os avisos mudam a cada desenho do pai: a leitura contínua usa sempre os atuais.
  const agir = useRef({ lerQuadro, guardarQuadro, onAchou });
  agir.current = { lerQuadro, guardarQuadro, onAchou };

  useEffect(() => {
    if (foto) return;
    let fluxo: MediaStream | null = null;
    let vivo = true;
    navigator.mediaDevices
      .getUserMedia({ audio: false, video: { facingMode: "environment", width: { ideal: 1920 }, height: { ideal: 1080 } } })
      .then((f) => {
        fluxo = f;
        if (!vivo) return f.getTracks().forEach((x) => x.stop());
        if (video.current) {
          video.current.srcObject = f;
          void video.current.play().catch(() => undefined);
        }
      })
      .catch(() => vivo && setErro(t("etiqueta.sem_camera")));
    return () => {
      vivo = false;
      fluxo?.getTracks().forEach((x) => x.stop());
    };
  }, [foto]);

  useEffect(() => {
    if (!aoVivo) return;
    let vivo = true;
    let anterior = "";
    const tela = document.createElement("canvas");
    const ciclo = async () => {
      while (vivo) {
        const v = video.current;
        if (v && v.videoWidth > 0) {
          const escala = Math.min(1, LADO_MAX / Math.max(v.videoWidth, v.videoHeight));
          tela.width = Math.round(v.videoWidth * escala);
          tela.height = Math.round(v.videoHeight * escala);
          tela.getContext("2d")!.drawImage(v, 0, 0, tela.width, tela.height);
          const url = tela.toDataURL("image/jpeg", 0.88);
          const base64 = url.slice(url.indexOf(",") + 1);
          try {
            const r = await agir.current.lerQuadro(base64);
            if (!vivo) return;
            ultimo.current = url;
            setPalavras(r.words);
            // Duas leituras seguidas iguais: um quadro tremido não preenche nada sozinho.
            const achado = r.match ? `${r.match.brand}|${r.match.model}` : "";
            if (r.match && achado === anterior) {
              const caminho = await agir.current.guardarQuadro(base64).catch(() => "");
              if (vivo) agir.current.onAchou(r.match, caminho);
              return;
            }
            anterior = achado;
          } catch (e) {
            if (vivo) setErro(typeof e === "string" ? e : t("equipamentos.sem_texto"));
            return;
          }
        }
        await new Promise((ok) => window.setTimeout(ok, PAUSA_MS));
      }
    };
    void ciclo();
    return () => { vivo = false; };
  }, [aoVivo]);

  const parar = useCallback(() => {
    if (!foto && ultimo.current) setParado((p) => p ?? ultimo.current);
  }, [foto]);

  useEffect(() => {
    const tecla = (e: KeyboardEvent) => {
      if (e.key !== "Escape") return;
      e.stopPropagation();
      onFechar();
    };
    window.addEventListener("keydown", tecla, true);
    return () => window.removeEventListener("keydown", tecla, true);
  });

  const escolhido = marcadas.map((i) => palavras[i]?.text ?? "").join(" ").trim().slice(0, 120);
  const usar = async () => {
    const caminho = foto ? foto.path : parado ? await guardarQuadro(parado.slice(parado.indexOf(",") + 1)).catch(() => "") : "";
    onTexto(escolhido, caminho);
  };
  const imagem = foto?.image ?? parado;

  return (
    <div role="dialog" aria-modal="true" aria-label={t("etiqueta.titulo")} className="visor fixed inset-0 z-[60] flex flex-col bg-[#0E1114] text-white">
      <header className="flex items-center gap-3 px-4 py-3">
        <IcoLerTexto className="h-5 w-5" aria-hidden="true" />
        <p className="min-w-0 flex-1 text-sm font-semibold">{t(aoVivo ? "etiqueta.apontar" : "etiqueta.escolher")}</p>
        <button type="button" onClick={onFechar} aria-label={t("comum.fechar")} title={t("comum.fechar")} className="inline-flex h-10 w-10 cursor-pointer items-center justify-center rounded-lg hover:bg-white/15">
          <IcoFechar className="h-5 w-5" aria-hidden="true" />
        </button>
      </header>
      <div className="flex min-h-0 flex-1 items-center justify-center p-3">
        <div className="relative inline-block max-h-full max-w-full">
          {!foto && <video ref={video} muted playsInline className={`max-h-[calc(100vh-11rem)] max-w-full rounded-lg ${parado ? "hidden" : ""}`} />}
          {imagem && <img src={imagem} alt={t("etiqueta.titulo")} draggable={false} className="max-h-[calc(100vh-11rem)] max-w-full rounded-lg" />}
          <Palavras palavras={palavras} marcadas={marcadas} onMarcar={setMarcadas} onTocar={parar} />
        </div>
      </div>
      <footer className="flex min-h-16 flex-wrap items-center justify-center gap-2 px-4 py-3">
        <p role="status" className="min-w-0 truncate text-sm">
          {erro || (escolhido ? `“${escolhido}”` : palavras.length === 0 ? t(aoVivo ? "etiqueta.procurando" : "equipamentos.sem_texto") : "")}
        </p>
        {marcadas.length > 0 && (
          <>
            <button type="button" onClick={() => setMarcadas([])} className={botaoSecundario}>{t("comum.limpar_selecao")}</button>
            <button type="button" onClick={() => void usar()} className={botaoPrimario}><IcoCerto className="h-4 w-4" aria-hidden="true" />{t("catalogo.usar")}</button>
          </>
        )}
        {parado && <BotaoIcone rotulo={t("etiqueta.continuar")} icone={IcoRefazer} onClick={() => { setMarcadas([]); setPalavras([]); setParado(null); }} />}
      </footer>
    </div>
  );
}
