// Base de encastres: estado da cópia local e atualização manual.
import { useEffect, useState } from "react";
import { IcoBase, IcoSincronizar } from "../icons";
import type { IdiomaApp, InfoBase } from "../types";
import { formatarDataHora, traduzir } from "../i18n";
import { botaoSecundario } from "./ui";

export function BaseDados({ idioma, ler, atualizar }: { idioma: IdiomaApp; ler: () => Promise<InfoBase>; atualizar: () => Promise<InfoBase> }) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [info, setInfo] = useState<InfoBase | null>(null);
  const [aviso, setAviso] = useState("");
  const [ocupado, setOcupado] = useState(false);
  useEffect(() => {
    void ler().then(setInfo, () => {});
  }, []);
  return (
    <div className="space-y-2 rounded-xl border border-[var(--color-border)] p-4">
      <h3 className="flex items-center gap-2 text-sm font-bold">
        <IcoBase className="h-4 w-4" aria-hidden="true" />
        {t("base.titulo")}
      </h3>
      <p className="text-sm">
        {info?.updatedAt ? t("base.estado", { n: info.total, data: formatarDataHora(info.updatedAt, idioma) }) : t("base.nunca")}
      </p>
      <p className="text-xs text-[var(--color-muted-foreground)]">{t("base.explicacao")}</p>
      <button
        type="button"
        disabled={ocupado}
        onClick={async () => {
          setOcupado(true);
          setAviso("");
          try {
            setInfo(await atualizar());
            setAviso(t("base.atualizada"));
          } catch (e) {
            setAviso(String(e));
          } finally {
            setOcupado(false);
          }
        }}
        className={botaoSecundario}
      >
        <IcoSincronizar className={`h-4 w-4 ${ocupado ? "animate-spin" : ""}`} aria-hidden="true" />
        {t("base.atualizar")}
      </button>
      {aviso && <p role="status" className="text-xs">{aviso}</p>}
    </div>
  );
}
