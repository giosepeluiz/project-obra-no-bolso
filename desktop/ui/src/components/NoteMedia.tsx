import { useEffect, useRef, useState } from "react";
import { IcoParar, IcoTocar, IcoVideo } from "../icons";
import type { IdiomaApp } from "../types";
import { traduzir } from "../i18n";

const LIMITE_S = 300;
const botao = "inline-flex items-center gap-1.5 rounded border border-[var(--color-border)] px-2.5 py-1.5 text-xs font-semibold";

type Tipo = "audio" | "video";

interface GravadorProps {
  idioma: IdiomaApp;
  /** Pedido vindo do menu; é consumido assim que a gravação começa. */
  pedido: { tipo: Tipo } | null;
  onPedidoAtendido: () => void;
  onGravado: (tipo: Tipo, base64: string, duracaoMs: number) => Promise<void>;
}

const paraBase64 = (blob: Blob) =>
  new Promise<string>((ok, erro) => {
    const leitor = new FileReader();
    leitor.onload = () => ok(String(leitor.result).split(",")[1] ?? "");
    leitor.onerror = () => erro(leitor.error);
    leitor.readAsDataURL(blob);
  });

/** Grava áudio ou vídeo; ao parar (ou sair da tela), a gravação é guardada sozinha. */
export function GravadorNota({ idioma, pedido, onPedidoAtendido, onGravado }: GravadorProps) {
  const t = (k: string) => traduzir(idioma, k);
  const [gravando, setGravando] = useState<Tipo | null>(null);
  const [segundos, setSegundos] = useState(0);
  const [erro, setErro] = useState("");
  const gravador = useRef<MediaRecorder | null>(null);
  const previa = useRef<HTMLVideoElement>(null);
  const ocupado = useRef(false);

  const parar = () => {
    if (gravador.current?.state === "recording") gravador.current.stop();
  };
  useEffect(() => parar, []);

  useEffect(() => {
    if (!gravando) return;
    if (previa.current && gravador.current) previa.current.srcObject = gravador.current.stream;
    const inicio = Date.now();
    const relogio = setInterval(() => {
      const s = Math.floor((Date.now() - inicio) / 1000);
      setSegundos(s);
      if (s >= LIMITE_S) parar();
    }, 500);
    return () => clearInterval(relogio);
  }, [gravando]);

  async function gravar(tipo: Tipo) {
    if (ocupado.current) return;
    ocupado.current = true;
    setErro("");
    try {
      const fluxo = await navigator.mediaDevices.getUserMedia({ audio: true, video: tipo === "video" });
      const partes: Blob[] = [];
      const rec = new MediaRecorder(fluxo, {
        mimeType: tipo === "video" ? "video/webm" : "audio/webm",
        videoBitsPerSecond: 1_000_000,
      });
      const inicio = Date.now();
      rec.ondataavailable = (e) => partes.push(e.data);
      rec.onstop = async () => {
        fluxo.getTracks().forEach((faixa) => faixa.stop());
        setGravando(null);
        try {
          await onGravado(tipo, await paraBase64(new Blob(partes)), Date.now() - inicio);
        } catch (e) {
          setErro(String(e));
        } finally {
          ocupado.current = false;
        }
      };
      rec.start(1000);
      gravador.current = rec;
      setSegundos(0);
      setGravando(tipo);
    } catch {
      ocupado.current = false;
      setErro(t("notas.erro_midia"));
    }
  }

  useEffect(() => {
    if (!pedido) return;
    onPedidoAtendido();
    void gravar(pedido.tipo);
  }, [pedido]);

  const tempo = `${Math.floor(segundos / 60)}:${String(segundos % 60).padStart(2, "0")}`;
  if (!gravando && !erro) return null;
  return (
    <div className="space-y-2 rounded-xl border border-[var(--status-err-fg)] bg-[var(--color-surface)] p-3">
      {gravando && (
        <div className="flex flex-wrap items-center gap-2">
          <button type="button" onClick={parar} className={botao}>
            <IcoParar className="h-3.5 w-3.5 text-[var(--status-err-fg)]" />
            {t("notas.parar")}
          </button>
          <span role="status" className="text-xs">{t("notas.gravando")} {tempo}</span>
          {gravando === "video" && <video ref={previa} autoPlay muted className="w-full max-w-md rounded" />}
        </div>
      )}
      {erro && <p role="alert" className="text-xs text-[var(--status-err-fg)]">{erro}</p>}
    </div>
  );
}

const ALTURAS_ONDA = [28, 52, 36, 78, 62, 92, 45, 70, 85, 40, 65, 95, 55, 74, 38, 60, 44, 26];

/** Pré-visualização visual: ondas sonoras com play funcional no meio (áudio) ou quadro de vídeo com play no meio. */
export function TocadorNota({ idioma, tipo, carregar }: { idioma: IdiomaApp; tipo: Tipo; carregar: () => Promise<string> }) {
  const [url, setUrl] = useState("");
  const [tocando, setTocando] = useState(false);
  const [erro, setErro] = useState("");
  const audioRef = useRef<HTMLAudioElement | null>(null);

  useEffect(() => () => {
    audioRef.current?.pause();
    audioRef.current = null;
  }, []);

  if (tipo === "video" && url) {
    return <video controls autoPlay src={url} className="w-full rounded-lg border border-[var(--color-border)]" />;
  }

  async function alternarAudio() {
    setErro("");
    if (tocando && audioRef.current) {
      audioRef.current.pause();
      audioRef.current.currentTime = 0;
      setTocando(false);
      return;
    }
    try {
      const fonte = url || (await carregar());
      if (!url) setUrl(fonte);
      const el = audioRef.current ?? new Audio(fonte);
      el.onended = () => setTocando(false);
      audioRef.current = el;
      await el.play();
      setTocando(true);
    } catch (e) {
      setErro(String(e));
      setTocando(false);
    }
  }

  if (tipo === "audio") {
    const rotulo = traduzir(idioma, tocando ? "notas.parar_ouvir" : "notas.ouvir");
    return (
      <div className="space-y-1">
        <button
          type="button"
          onClick={() => void alternarAudio()}
          aria-label={rotulo}
          title={rotulo}
          className="relative flex h-20 w-full cursor-pointer items-center justify-center overflow-hidden rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)] px-3"
        >
          <svg viewBox="0 0 180 60" className="h-full w-full" aria-hidden="true">
            {ALTURAS_ONDA.map((h, i) => {
              const bh = (h / 100) * 44;
              return (
                <rect
                  key={i}
                  x={i * 10 + 3}
                  y={(60 - bh) / 2}
                  width="4.5"
                  height={bh}
                  rx="2.25"
                  fill={tocando ? "var(--color-primary)" : "var(--color-muted-foreground)"}
                  opacity={tocando ? 0.9 : 0.45}
                />
              );
            })}
          </svg>
          <span className="absolute flex h-10 w-10 items-center justify-center rounded-full bg-[var(--color-primary)] text-[var(--color-on-primary)] shadow">
            {tocando ? <IcoParar className="h-4 w-4 fill-current" /> : <IcoTocar className="h-4 w-4 translate-x-0.5 fill-current" />}
          </span>
        </button>
        {erro && <p role="alert" className="text-xs text-[var(--status-err-fg)]">{erro}</p>}
      </div>
    );
  }

  const rotuloVideo = traduzir(idioma, "notas.ver_video");
  return (
    <div className="space-y-1">
      <button
        type="button"
        onClick={() => void carregar().then(setUrl, (e) => setErro(String(e)))}
        aria-label={rotuloVideo}
        title={rotuloVideo}
        className="relative flex aspect-video w-full cursor-pointer items-center justify-center overflow-hidden rounded-lg border border-[var(--color-border)] bg-[#15191E]"
      >
        <IcoVideo className="h-8 w-8 text-white/30" aria-hidden="true" />
        <span className="absolute flex h-11 w-11 items-center justify-center rounded-full bg-black/65 text-white shadow">
          <IcoTocar className="h-5 w-5 translate-x-0.5 fill-current" />
        </span>
      </button>
      {erro && <p role="alert" className="text-xs text-[var(--status-err-fg)]">{erro}</p>}
    </div>
  );
}
