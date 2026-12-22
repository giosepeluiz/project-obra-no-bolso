// "Acesso à obra": localização, logística, notas, fotos e vídeos do acesso.
import { createPortal } from "react-dom";
import { useEffect, useState, type ReactNode } from "react";
import { IcoAlfinete, IcoAviso, IcoFora, IcoImagem, IcoLixo, IcoMais, IcoNota, IcoVideo } from "../icons";
import type { IdiomaApp, Obra, RespostaCoordenada, TipoNota } from "../types";
import type { NovaObraPayload } from "../api/tauri";
import { formatarDataHora, traduzir } from "../i18n";
import { EditorNota, TextoFormatado } from "./RichText";
import { Galeria, type AcoesFoto } from "./Gallery";
import { ListaVideos } from "./VideoCard";
import { BotaoGps } from "./jobFields";
import { BotaoIcone, MenuAcao, Modal, SeloDrive, estadoDriveNota, botaoPrimario, campo, cartao } from "./ui";

interface Props extends AcoesFoto {
  topo: HTMLElement | null;
  obra: Obra;
  /** Apartamento sem localização própria: a que aparece é a do prédio. */
  localDoPredio?: boolean;
  idioma: IdiomaApp;
  driveConectado?: boolean;
  logistica: ReactNode;
  onAtualizarDados: (patch: Partial<NovaObraPayload>) => Promise<void>;
  onInterpretarCoordenadas: (entrada: string) => Promise<RespostaCoordenada>;
  onAbrirLink: (url: string) => void;
  onAdicionarNota: (tipo: TipoNota, texto: string, comoAcesso: boolean) => Promise<void>;
  onFoto: () => void;
  onVideo: (mutar: boolean) => void;
}

export function AcessoPainel(props: Props) {
  const { obra, idioma, driveConectado = false } = props;
  const t = (k: string) => traduzir(idioma, k);
  const [aviso, setAviso] = useState<string | null>(null);
  const [janela, setJanela] = useState<"nota" | "video" | null>(null);
  const [mutar, setMutar] = useState(true);

  const link = obra.location.captured?.link ?? obra.location.expected?.link ?? null;
  const notas = obra.notes.filter((n) => !n.deletedAt && obra.accessNoteIds.includes(n.id));
  const fotos = obra.photos.filter((f) => !f.deletedAt && f.context === "access");
  const videos = obra.accessVideos.filter((v) => !v.deletedAt);
  // O campo mostra o link guardado; colar outro por cima substitui.
  const [entrada, setEntrada] = useState(link ?? "");
  useEffect(() => setEntrada(link ?? ""), [link]);

  /** Grava sozinho ao sair do campo, com Enter ou depois da captura. */
  async function gravarLocal(texto = entrada) {
    const valor = texto.trim();
    if (!valor || valor === link) return setEntrada(link ?? "");
    const r = await props.onInterpretarCoordenadas(valor);
    setAviso(r.warning ?? null);
    if (r.found || r.pendingShortLink) {
      await props.onAtualizarDados({ coordinateOrLink: valor });
      setEntrada(r.canonicalLink ?? valor);
    }
  }

  return (
    <div className="flex flex-col gap-4">
      {props.topo && createPortal(
          <MenuAcao
          rotulo={t("acesso.informacao")}
          icone={IcoMais}
          itens={[
            { rotulo: t("acesso.menu_nota"), icone: IcoNota, agir: () => setJanela("nota") },
            { rotulo: t("notas.menu_foto"), icone: IcoImagem, agir: props.onFoto },
            { rotulo: t("acesso.menu_video"), icone: IcoVideo, agir: () => setJanela("video") },
          ]}
        />,
          props.topo,
      )}

      <section className={`${cartao} space-y-2`}>
        <h2 className="flex items-center gap-1.5 text-sm font-bold">
          <IcoAlfinete className="h-4 w-4 text-[var(--color-primary)]" aria-hidden="true" />
          {t(props.localDoPredio && link ? "predio.localizacao" : "localizacao.titulo")}
        </h2>
        {obra.location.pendingShortLink && <p className="text-xs text-[var(--status-warn-fg)]">{t("localizacao.link_curto_pendente")}</p>}
        {link ? (
          <div className="flex items-center gap-2">
            <BotaoGps t={t} jaTem onPosicao={(c) => void gravarLocal(c)} />
            <BotaoIcone suave rotulo={t("localizacao.abrir_mapa")} icone={IcoFora} onClick={() => props.onAbrirLink(link)} />
            {!props.localDoPredio && (
              <BotaoIcone
                suave
                rotulo={t("comum.excluir")}
                icone={IcoLixo}
                onClick={() => {
                  setEntrada("");
                  setAviso(null);
                  void props.onAtualizarDados({ coordinateOrLink: "" });
                }}
              />
            )}
          </div>
        ) : (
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
            <BotaoGps t={t} jaTem={false} onPosicao={(c) => void gravarLocal(c)} />
          </div>
        )}
        {aviso && (
          <p role="alert" className="flex items-start gap-1.5 rounded-lg bg-[var(--status-warn-bg)] p-2 text-xs font-semibold text-[var(--status-warn-fg)]">
            <IcoAviso className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span>{aviso}</span>
          </p>
        )}
      </section>

      {props.logistica}

      {notas.length > 0 && (
        <ul className="grid grid-cols-[repeat(auto-fill,minmax(240px,1fr))] gap-3">
          {notas.map((n) => (
            <li key={n.id} className={cartao}>
              <TextoFormatado texto={n.text} className="text-sm" />
              <div className="mt-2 flex items-center justify-between gap-2">
                <p className="text-[11px] text-[var(--color-muted-foreground)]">{formatarDataHora(n.createdAt, idioma)}</p>
                {driveConectado && <SeloDrive estado={estadoDriveNota(n)} t={t} />}
              </div>
            </li>
          ))}
        </ul>
      )}

      {fotos.length > 0 && (
        <section className="space-y-2">
          <h3 className="text-sm font-bold">{t("acesso.fotos")}</h3>
          <Galeria obra={obra} fotos={fotos} idioma={idioma} driveConectado={driveConectado} onLerFotoUrl={props.onLerFotoUrl} onExportarFotos={props.onExportarFotos} onMoverFotoLixeira={props.onMoverFotoLixeira} />
        </section>
      )}

      {videos.length > 0 && (
        <section className={`${cartao} space-y-2`}>
          <h3 className="text-sm font-bold">{t("acesso.videos")}</h3>
          <ListaVideos
            obraId={obra.id}
            videos={videos}
            idioma={idioma}
            driveConectado={driveConectado}
            onLerVideoUrl={props.onLerVideoUrl}
            onCopiarArquivo={props.onCopiarArquivo}
            onCompartilharArquivo={props.onCompartilharArquivo}
            onCopiarEnderecoDrive={props.onCopiarEnderecoDrive}
          />
        </section>
      )}


      {janela === "nota" && (
        <EditorNota chave={`${obra.id}:acesso`} rotulo={t("acesso.menu_nota")} dica={t("acesso.menu_nota")} rotuloSalvar={t("comum.adicionar")} t={t} onSalvar={(novo) => props.onAdicionarNota("note", novo, true)} onFechar={() => setJanela(null)} />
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
