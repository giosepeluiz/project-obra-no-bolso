// "Acesso à obra": localização, logística, notas, fotos e vídeos do acesso.
import { useEffect, useState, type ReactNode } from "react";
import { AlertTriangle, Check, Copy, ExternalLink, Image, MapPin, Plus, StickyNote, Video } from "lucide-react";
import type { IdiomaApp, Obra, RespostaCoordenada, TipoNota } from "../tipos";
import type { NovaObraPayload } from "../api/tauri";
import { formatarDataHora, traduzir } from "../i18n";
import { Galeria, type AcoesFoto } from "./Galeria";
import { BotaoGps } from "./camposObra";
import { BotaoIcone, MenuAcao, Modal, botaoPrimario, campo, cartao } from "./ui";

interface Props extends AcoesFoto {
  obra: Obra;
  idioma: IdiomaApp;
  logistica: ReactNode;
  onAtualizarDados: (patch: Partial<NovaObraPayload>) => Promise<void>;
  onInterpretarCoordenadas: (entrada: string) => Promise<RespostaCoordenada>;
  onAbrirLink: (url: string) => void;
  onAdicionarNota: (tipo: TipoNota, texto: string, comoAcesso: boolean) => Promise<void>;
  onFoto: () => void;
  onVideo: (mutar: boolean) => void;
}

export function AcessoPainel(props: Props) {
  const { obra, idioma } = props;
  const t = (k: string) => traduzir(idioma, k);
  const [entrada, setEntrada] = useState("");
  const [aviso, setAviso] = useState<string | null>(null);
  const [copiado, setCopiado] = useState(false);
  const [janela, setJanela] = useState<"nota" | "video" | null>(null);
  const [texto, setTexto] = useState("");
  const [mutar, setMutar] = useState(true);

  const link = obra.localizacao.capturada?.link ?? obra.localizacao.prevista?.link ?? null;
  const notas = obra.notas.filter((n) => !n.excluidoEm && obra.acessoNotaIds.includes(n.id));
  const fotos = obra.fotos.filter((f) => !f.excluidoEm && f.contexto === "acesso_obra");
  const videos = obra.videosAcesso.filter((v) => !v.excluidoEm);

  useEffect(() => {
    if (!copiado) return;
    const id = window.setTimeout(() => setCopiado(false), 2000);
    return () => window.clearTimeout(id);
  }, [copiado]);

  /** Grava sozinho ao sair do campo, com Enter ou depois da captura. */
  async function gravarLocal(texto = entrada) {
    const valor = texto.trim();
    if (!valor) return;
    const r = await props.onInterpretarCoordenadas(valor);
    setAviso(r.aviso ?? null);
    if (r.encontrada || r.linkCurtoPendente) {
      await props.onAtualizarDados({ coordenadaOuLink: valor });
      setEntrada("");
    }
  }

  return (
    <div className="flex flex-col gap-4">
      <div className="flex justify-end">
        <MenuAcao
          rotulo={t("acesso.informacao")}
          icone={Plus}
          itens={[
            { rotulo: t("acesso.menu_nota"), icone: StickyNote, agir: () => setJanela("nota") },
            { rotulo: t("notas.menu_foto"), icone: Image, agir: props.onFoto },
            { rotulo: t("acesso.menu_video"), icone: Video, agir: () => setJanela("video") },
          ]}
        />
      </div>

      <section className={`${cartao} space-y-2`}>
        <div className="flex items-center justify-between gap-2">
          <h2 className="flex items-center gap-1.5 text-sm font-bold">
            <MapPin className="h-4 w-4 text-[var(--color-primary)]" aria-hidden="true" />
            {t("localizacao.titulo")}
          </h2>
          {link && (
            <div className="flex">
              <BotaoIcone
                rotulo={t("comum.copiar")}
                icone={copiado ? Check : Copy}
                onClick={() => void navigator.clipboard?.writeText(link).then(() => setCopiado(true), () => undefined)}
              />
              <BotaoIcone rotulo={t("localizacao.abrir_mapa")} icone={ExternalLink} onClick={() => props.onAbrirLink(link)} />
            </div>
          )}
        </div>
        <p className={link ? "rounded-lg bg-[var(--color-surface-muted)] px-3 py-2 font-mono text-xs break-all" : "text-xs text-[var(--color-muted-foreground)]"}>
          {link ?? t("localizacao.nenhuma")}
        </p>
        {obra.localizacao.linkPendenteResolucao && <p className="text-xs text-[var(--status-warn-fg)]">{t("localizacao.link_curto_pendente")}</p>}
        <div className="flex items-start gap-2">
          <input
            aria-label={t("localizacao.colar_link")}
            placeholder={t("localizacao.colar_link")}
            value={entrada}
            maxLength={2000}
            onChange={(e) => setEntrada(e.target.value)}
            onBlur={() => void gravarLocal()}
            onKeyDown={(e) => e.key === "Enter" && void gravarLocal()}
            className={`${campo} min-w-0 flex-1`}
          />
          <BotaoGps t={t} onPosicao={(c) => void gravarLocal(c)} />
        </div>
        {aviso && (
          <p role="alert" className="flex items-start gap-1.5 rounded-lg bg-[var(--status-warn-bg)] p-2 text-xs font-semibold text-[var(--status-warn-fg)]">
            <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span>{aviso}</span>
          </p>
        )}
      </section>

      {props.logistica}

      {notas.length > 0 && (
        <ul className="grid grid-cols-[repeat(auto-fill,minmax(240px,1fr))] gap-3">
          {notas.map((n) => (
            <li key={n.id} className={cartao}>
              <p className="text-sm break-words whitespace-pre-wrap">{n.texto}</p>
              <p className="mt-2 text-[11px] text-[var(--color-muted-foreground)]">{formatarDataHora(n.criadaEm, idioma)}</p>
            </li>
          ))}
        </ul>
      )}

      {fotos.length > 0 && (
        <section className="space-y-2">
          <h3 className="text-sm font-bold">{t("acesso.fotos")}</h3>
          <Galeria obra={obra} fotos={fotos} idioma={idioma} onLerFotoUrl={props.onLerFotoUrl} onExportarFotos={props.onExportarFotos} onMoverFotoLixeira={props.onMoverFotoLixeira} />
        </section>
      )}

      {videos.length > 0 && (
        <section className={`${cartao} space-y-2`}>
          <h3 className="text-sm font-bold">{t("acesso.videos")}</h3>
          <ul className="space-y-2 text-xs">
            {videos.map((v) => (
              <li key={v.id} className="flex items-center gap-2">
                <Video className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span className="min-w-0 flex-1 truncate">{v.arquivo}</span>
                <span className="text-[var(--color-muted-foreground)]">
                  {Math.round(v.bytes / 1024)} KB · {formatarDataHora(v.criadoEm, idioma)}
                </span>
              </li>
            ))}
          </ul>
        </section>
      )}


      {janela === "nota" && (
        <Modal titulo={t("acesso.menu_nota")} fechar={t("comum.fechar")} onFechar={() => setJanela(null)}>
          <textarea autoFocus rows={4} maxLength={5000} aria-label={t("acesso.menu_nota")} placeholder={t("notas.placeholder")} value={texto} onChange={(e) => setTexto(e.target.value)} className={campo} />
          <button
            type="button"
            disabled={!texto.trim()}
            onClick={async () => {
              await props.onAdicionarNota("nota", texto, true);
              setTexto("");
              setJanela(null);
            }}
            className={`w-full ${botaoPrimario}`}
          >
            {t("comum.adicionar")}
          </button>
        </Modal>
      )}
      {janela === "video" && (
        <Modal titulo={t("acesso.menu_video")} fechar={t("comum.fechar")} onFechar={() => setJanela(null)}>
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={mutar} onChange={(e) => setMutar(e.target.checked)} />
            {t("acesso.mutar_audio")}
          </label>
          <button
            type="button"
            onClick={() => {
              setJanela(null);
              props.onVideo(mutar);
            }}
            className={`w-full ${botaoPrimario}`}
          >
            {t("acesso.enviar_video_pc")}
          </button>
        </Modal>
      )}
    </div>
  );
}
