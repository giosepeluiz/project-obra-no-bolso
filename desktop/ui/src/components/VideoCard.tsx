import { useEffect, useState } from "react";
import { IcoBaixar, IcoCopiar, IcoElo, IcoMudo, IcoPartilhar, IcoTocar, IcoVideo } from "../icons";
import type { IdiomaApp, VideoAcesso } from "../types";
import { formatarDataHora, traduzir } from "../i18n";
import { carregarComCache, chaveVideoCache, obterMidiaCache } from "../photoCache";
import { MenuContexto, type EstadoMenuContexto, type ItemMenuContexto } from "./ContextMenu";
import { Modal, SeloDrive, estadoDriveVideo } from "./ui";

export interface AcoesVideo {
  onLerVideoUrl?: (obraId: string, videoId: string) => Promise<string>;
  onCopiarArquivo?: (tipo: "photo" | "video" | "attachment", id: string) => Promise<void>;
  onCompartilharArquivo?: (tipo: "photo" | "video", id: string) => Promise<void>;
  onCopiarEnderecoDrive?: (fileId?: string | null) => void;
  onBaixarVideo?: (videoId: string) => Promise<void>;
}

export function ListaVideos({ obraId, videos, idioma, driveConectado = false, onLerVideoUrl, onCopiarArquivo, onCompartilharArquivo, onCopiarEnderecoDrive, onBaixarVideo }: AcoesVideo & {
  obraId: string;
  videos: VideoAcesso[];
  idioma: IdiomaApp;
  driveConectado?: boolean;
}) {
  const t = (k: string) => traduzir(idioma, k);
  const [urls, setUrls] = useState<Record<string, string>>(() => {
    const ini: Record<string, string> = {};
    for (const v of videos) {
      const hit = obterMidiaCache(chaveVideoCache(obraId, v.id));
      if (hit) ini[v.id] = hit;
    }
    return ini;
  });
  const [aberto, setAberto] = useState<VideoAcesso | null>(null);
  const [menuCtx, setMenuCtx] = useState<EstadoMenuContexto | null>(null);

  const chaveVideos = videos.map((v) => v.id).join(",");

  useEffect(() => {
    if (!onLerVideoUrl || !chaveVideos) return;
    let vivo = true;
    for (const v of videos) {
      const chave = chaveVideoCache(obraId, v.id);
      const hit = obterMidiaCache(chave);
      if (hit) {
        if (urls[v.id] !== hit) setUrls((a) => ({ ...a, [v.id]: hit }));
        continue;
      }
      void carregarComCache(chave, () => onLerVideoUrl(obraId, v.id))
        .then((u) => {
          if (vivo && u) setUrls((a) => ({ ...a, [v.id]: u }));
        })
        .catch(() => {});
    }
    return () => {
      vivo = false;
    };
  }, [obraId, chaveVideos, onLerVideoUrl]);

  if (videos.length === 0) return null;
  const unico = videos.length === 1;

  const itensMenu = (v: VideoAcesso): ItemMenuContexto[] => {
    const itens: ItemMenuContexto[] = [];
    if (onBaixarVideo) {
      itens.push({ rotulo: t("comum.baixar"), icone: IcoBaixar, agir: () => onBaixarVideo(v.id) });
    }
    if (onCopiarArquivo) {
      itens.push({ rotulo: t("menu_ctx.copiar"), icone: IcoCopiar, agir: () => onCopiarArquivo("video", v.id) });
    }
    if (onCopiarEnderecoDrive) {
      itens.push({ rotulo: t("menu_ctx.copiar_endereco"), icone: IcoElo, agir: () => onCopiarEnderecoDrive(v.fileId) });
    }
    if (onCompartilharArquivo) {
      itens.push({ rotulo: t("menu_ctx.compartilhar"), icone: IcoPartilhar, agir: () => onCompartilharArquivo("video", v.id) });
    }
    return itens;
  };

  return (
    <>
      <ul className={unico ? "space-y-3" : "grid grid-cols-[repeat(auto-fill,minmax(220px,1fr))] gap-3"}>
        {videos.map((v) => {
          const url = urls[v.id] ?? obterMidiaCache(chaveVideoCache(obraId, v.id));
          return (
            <li
              key={v.id}
              onContextMenu={(e) => {
                const itens = itensMenu(v);
                if (itens.length === 0) return;
                e.preventDefault();
                setMenuCtx({ x: e.clientX, y: e.clientY, itens });
              }}
              className={`overflow-hidden rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] ${unico ? "max-w-2xl" : ""}`}
            >
              <button
                type="button"
                onClick={() => setAberto(v)}
                aria-label={v.file}
                className="group relative block aspect-video w-full cursor-pointer overflow-hidden bg-black focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[var(--color-primary)]"
              >
                {url ? (
                  <video src={url} preload="metadata" muted playsInline className="h-full w-full object-cover opacity-90 transition-opacity group-hover:opacity-75" />
                ) : (
                  <span className="flex h-full w-full items-center justify-center text-white/60">
                    <IcoVideo className="h-10 w-10" aria-hidden="true" />
                  </span>
                )}
                <span className="absolute inset-0 flex items-center justify-center">
                  <span className="flex h-14 w-14 items-center justify-center rounded-full bg-black/65 text-white ring-2 ring-white/80 transition-transform group-hover:scale-105">
                    <IcoTocar className="ml-0.5 h-7 w-7 fill-current" aria-hidden="true" />
                  </span>
                </span>
                {driveConectado && (
                  <span className="pointer-events-none absolute right-2 bottom-2 flex">
                    <SeloDrive estado={estadoDriveVideo(v)} t={t} emMiniatura />
                  </span>
                )}
              </button>
              <div className="flex items-center justify-between gap-2 px-3 py-2 text-xs">
                <span className="flex min-w-0 items-center gap-1.5 font-medium">
                  <span className="truncate">{v.file}</span>
                  {v.audioMuted && <IcoMudo className="h-3.5 w-3.5 shrink-0 text-[var(--color-muted-foreground)]" aria-label={t("acesso.sem_audio")} />}
                </span>
                <span className="shrink-0 text-[var(--color-muted-foreground)]">
                  {Math.max(1, Math.round(v.bytes / 1024))} KB · {formatarDataHora(v.createdAt, idioma)}
                </span>
              </div>
            </li>
          );
        })}
      </ul>

      {aberto && (
        <Modal largo titulo={aberto.file} fechar={t("comum.fechar")} onFechar={() => setAberto(null)}>
          {urls[aberto.id] ? (
            <video src={urls[aberto.id]} controls autoPlay className="max-h-[70vh] w-full rounded-lg bg-black" />
          ) : (
            <p className="py-12 text-center text-sm text-[var(--color-muted-foreground)]">{t("comum.carregando")}</p>
          )}
        </Modal>
      )}
      <MenuContexto estado={menuCtx} onFechar={() => setMenuCtx(null)} />
    </>
  );
}
