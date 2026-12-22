// Desenho técnico da obra: mesmo visual da aba Fotos, com até 3 fotos enviadas ou digitalizadas pelo scanner (PC).
import { createPortal } from "react-dom";
import { useState } from "react";
import { IcoClipe, IcoEsquadro, IcoImagemMais, IcoImprimir, IcoSubir } from "../icons";
import type { CapturaScannerInput, IdiomaApp, Obra, ResultadoCapturaScanner, ScannerInfo } from "../types";
import { traduzir } from "../i18n";
import { Galeria, type AcoesFoto } from "./Gallery";
import { ScannerModal } from "./ScannerModal";
import { MenuAcao, Vazio } from "./ui";

export const LIMITE_DESENHOS = 3;

export interface ApiScannerObra {
  onListarScanners: () => Promise<ScannerInfo[]>;
  onCapturarScanner: (input: CapturaScannerInput) => Promise<ResultadoCapturaScanner>;
  onSalvarPaginas: (base64Jpegs: string[]) => Promise<void>;
}

interface Props extends AcoesFoto {
  topo: HTMLElement | null;
  obra: Obra;
  idioma: IdiomaApp;
  driveConectado?: boolean;
  onEnviar: () => void;
  scanner?: ApiScannerObra;
}

export function DesenhoTecnico({ topo, obra, idioma, driveConectado = false, onEnviar, scanner, ...acoes }: Props) {
  const t = (k: string) => traduzir(idioma, k);
  const [scannerAberto, setScannerAberto] = useState(false);
  const fotos = obra.photos.filter((f) => !f.deletedAt && f.context === "technical_drawing");
  const cheio = fotos.length >= LIMITE_DESENHOS;

  const itensMenu = [
    {
      rotulo: t("desenho_tecnico.enviar"),
      icone: IcoImagemMais,
      agir: onEnviar,
    },
    ...(scanner
      ? [
          {
            rotulo: t("desenho_tecnico.digitalizar"),
            icone: IcoImprimir,
            agir: () => setScannerAberto(true),
          },
        ]
      : []),
  ];

  return (
    <>
      {topo &&
        createPortal(
          <MenuAcao
            rotulo={t("desenho_tecnico.anexar")}
            icone={IcoClipe}
            desabilitado={cheio}
            itens={itensMenu}
          />,
          topo,
        )}

      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <h3 className="text-sm font-bold">{t("desenho_tecnico.titulo")}</h3>
          <span className="rounded-md bg-[var(--color-surface-muted)] px-2 py-0.5 text-xs font-semibold text-[var(--color-muted-foreground)]">
            {fotos.length}/{LIMITE_DESENHOS}
          </span>
        </div>
      </div>

      {fotos.length === 0 ? (
        <Vazio icone={IcoEsquadro} texto={t("desenho_tecnico.vazio")} />
      ) : (
        <Galeria obra={obra} fotos={fotos} idioma={idioma} driveConectado={driveConectado} {...acoes} />
      )}

      <p className="flex items-center justify-center gap-1.5 text-xs text-[var(--color-muted-foreground)]">
        <IcoSubir className="h-3.5 w-3.5" aria-hidden="true" />
        {t("fotos.enviar_ou_arrastar")}
      </p>

      {scanner && (
        <ScannerModal
          aberto={scannerAberto}
          idioma={idioma}
          vagasRestantes={LIMITE_DESENHOS - fotos.length}
          onFechar={() => setScannerAberto(false)}
          onListarScanners={scanner.onListarScanners}
          onCapturarScanner={scanner.onCapturarScanner}
          onSalvarPaginas={scanner.onSalvarPaginas}
        />
      )}
    </>
  );
}
