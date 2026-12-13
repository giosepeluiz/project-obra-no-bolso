import { useEffect, useRef, useState } from "react";
import { Mic, Play, Square, Video } from "lucide-react";
import type { IdiomaApp } from "../tipos";
import { traduzir } from "../i18n";

const LIMITE_S = 300;
const botao = "inline-flex items-center gap-1.5 rounded border border-[var(--color-border)] px-2.5 py-1.5 text-xs font-semibold";

type Tipo = "audio" | "video";

interface GravadorProps {
  idioma: IdiomaApp;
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
export function GravadorNota({ idioma, onGravado }: GravadorProps) {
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

  const tempo = `${Math.floor(segundos / 60)}:${String(segundos % 60).padStart(2, "0")}`;
  return (
    <div className="space-y-2">
      {gravando ? (
        <div className="flex flex-wrap items-center gap-2">
          <button type="button" onClick={parar} className={botao}>
            <Square className="h-3.5 w-3.5 text-[var(--status-err-fg)]" />
            {t("notas.parar")}
          </button>
          <span role="status" className="text-xs">{t("notas.gravando")} {tempo}</span>
          {gravando === "video" && <video ref={previa} autoPlay muted className="w-full rounded" />}
        </div>
      ) : (
        <div className="flex flex-wrap gap-2">
          <button type="button" onClick={() => void gravar("audio")} className={botao}>
            <Mic className="h-3.5 w-3.5" />
            {t("notas.gravar_audio")}
          </button>
          <button type="button" onClick={() => void gravar("video")} className={botao}>
            <Video className="h-3.5 w-3.5" />
            {t("notas.gravar_video")}
          </button>
        </div>
      )}
      {erro && <p role="alert" className="text-xs text-[var(--status-err-fg)]">{erro}</p>}
    </div>
  );
}

/** Carrega a gravação só quando a pessoa pede para ouvir ou ver. */
export function TocadorNota({ idioma, tipo, carregar }: { idioma: IdiomaApp; tipo: Tipo; carregar: () => Promise<string> }) {
  const [url, setUrl] = useState("");
  const [erro, setErro] = useState("");
  if (url) {
    return tipo === "audio" ? <audio controls autoPlay src={url} className="w-full" /> : <video controls autoPlay src={url} className="w-full rounded" />;
  }
  return (
    <>
      <button type="button" onClick={() => void carregar().then(setUrl, (e) => setErro(String(e)))} className={botao}>
        <Play className="h-3.5 w-3.5" />
        {traduzir(idioma, tipo === "audio" ? "notas.ouvir" : "notas.ver_video")}
      </button>
      {erro && <p role="alert" className="text-xs text-[var(--status-err-fg)]">{erro}</p>}
    </>
  );
}
