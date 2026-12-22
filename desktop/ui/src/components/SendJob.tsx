// Tela "Enviar a obra pelo WhatsApp": quatro passos, com o anel que mostra quantos já foram.
import { useState } from "react";
import { IcoBancadaEquip, IcoCertoCheio, IcoFechar, IcoGaleria, IcoMandar, IcoPlanta, IcoPorta, type Icone } from "../icons";
import type { Obra } from "../types";
import { useRotuloCodigo } from "../jobLabel";
import { passosDoEnvio, type Passo, type PassoEnvio } from "../data/jobSend";
import { BotaoIcone, botaoPrimario, botaoSecundario } from "./ui";

const ICONES: Record<Passo, Icone> = { desenho: IcoPlanta, equipamentos: IcoBancadaEquip, fotos: IcoGaleria, acesso: IcoPorta };

export function EnviarObra({ obra, efetiva, apartamentos, t, onEnviar, onFechar }: {
  obra: Obra;
  efetiva: Obra;
  apartamentos: Obra[];
  t: (k: string, v?: Record<string, string | number>) => string;
  onEnviar: (passo: Passo, parte: number, texto: string) => Promise<{ files: number; missing: number }>;
  onFechar: () => void;
}) {
  const passos = passosDoEnvio(obra, efetiva, apartamentos, useRotuloCodigo(), {
    item: t("envio.item"), corte: t("envio.corte"),
    titulos: { desenho: t("envio.desenho"), equipamentos: t("envio.equipamentos"), fotos: t("envio.fotos"), acesso: t("envio.acesso") },
  });
  // Quantas partes de cada passo já foram.
  const [idas, setIdas] = useState<Partial<Record<Passo, number>>>({});
  const [ocupado, setOcupado] = useState<Passo | null>(null);
  const [aviso, setAviso] = useState<{ erro: boolean; texto: string } | null>(null);
  const validos = passos.filter((p) => p.existe);
  const feito = (p: PassoEnvio) => (idas[p.id] ?? 0) >= p.partes;
  const feitos = validos.filter(feito).length;
  const proximo = validos.find((p) => !feito(p));

  const enviar = async (p: PassoEnvio) => {
    const parte = feito(p) ? 0 : idas[p.id] ?? 0;
    setOcupado(p.id);
    setAviso(null);
    try {
      const r = await onEnviar(p.id, parte, parte === 0 ? p.texto : "");
      setIdas((a) => ({ ...a, [p.id]: parte + 1 }));
      setAviso({ erro: false, texto: [r.files > 0 ? t("envio.cole") : "", r.missing > 0 ? t("envio.faltando", { n: r.missing }) : ""].filter(Boolean).join(" ") });
    } catch (e) {
      setAviso({ erro: true, texto: typeof e === "string" && e ? e : t("envio.erro") });
    } finally {
      setOcupado(null);
    }
  };

  const raio = 34;
  const volta = 2 * Math.PI * raio;
  const cor = validos.length > 0 && feitos === validos.length ? "var(--status-ok-fg)" : "var(--color-primary)";
  return (
    <div role="dialog" aria-modal="true" aria-label={t("envio.titulo")} className="visor fixed inset-0 z-50 overflow-y-auto bg-[var(--color-background)]">
      <div className="mx-auto flex max-w-2xl flex-col gap-4 p-6">
        <header className="flex items-center justify-between gap-3">
          <h2 className="text-lg font-bold">{t("envio.titulo")}</h2>
          <BotaoIcone rotulo={t("comum.fechar")} icone={IcoFechar} onClick={onFechar} />
        </header>
        <div className="flex items-center gap-4 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-4">
          <svg viewBox="0 0 80 80" className="h-20 w-20 shrink-0" role="img" aria-label={`${feitos} / ${validos.length}`}>
            <circle cx={40} cy={40} r={raio} fill="none" stroke="var(--color-border)" strokeWidth={8} />
            <circle cx={40} cy={40} r={raio} fill="none" stroke={cor} strokeWidth={8} strokeLinecap="round" strokeDasharray={volta} strokeDashoffset={volta * (1 - (validos.length ? feitos / validos.length : 0))} opacity={feitos ? 1 : 0} transform="rotate(-90 40 40)" style={{ transition: "stroke-dashoffset .4s" }} />
            <text x={40} y={46} textAnchor="middle" className="fill-[var(--color-foreground)] text-lg font-bold">{feitos}/{validos.length}</text>
          </svg>
          <div className="min-w-0">
            <p className="text-base font-bold">{validos.length === 0 ? t("envio.nada") : proximo ? t("envio.passo", { n: feitos + 1, t: validos.length }) : t("envio.tudo")}</p>
            <p className="text-sm text-[var(--color-muted-foreground)]">{t("envio.explica")}</p>
          </div>
        </div>
        <ol className="flex flex-col gap-2">
          {passos.map((p) => {
            const Ico = ICONES[p.id];
            const ok = p.existe && feito(p);
            const n = idas[p.id] ?? 0;
            return (
              <li key={p.id} aria-disabled={!p.existe} className={`flex items-center gap-3 rounded-xl border bg-[var(--color-surface)] p-3 ${p === proximo ? "border-[var(--color-primary)]" : "border-[var(--color-border)]"} ${p.existe ? "" : "opacity-50"}`}>
                <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-[var(--color-surface-muted)] text-[var(--color-primary)]">
                  {ok ? <IcoCertoCheio className="h-6 w-6 text-[var(--status-ok-fg)]" /> : <Ico className="h-6 w-6" />}
                </span>
                <div className="min-w-0 flex-1">
                  <p className="text-sm font-bold">{t(`envio.${p.id}`)}</p>
                  <p className="text-xs text-[var(--color-muted-foreground)]">
                    {!p.existe ? t("envio.nao_tem") : `${p.arquivos === 0 ? t("envio.so_texto") : p.arquivos === 1 ? t("envio.um_arquivo") : t("envio.n_arquivos", { n: p.arquivos })}${ok ? ` · ${t("envio.enviado")}` : ""}`}
                  </p>
                </div>
                {p.existe && (
                  <button type="button" disabled={ocupado !== null} onClick={() => void enviar(p)} aria-label={`${t(ok ? "envio.de_novo" : "envio.enviar")}: ${t(`envio.${p.id}`)}`} className={p === proximo ? botaoPrimario : botaoSecundario}>
                    <IcoMandar className="h-4 w-4" aria-hidden="true" />
                    {ocupado === p.id ? t("envio.preparando") : ok ? t("envio.de_novo") : p.partes > 1 ? t("envio.enviar_parte", { n: n + 1, t: p.partes }) : t("envio.enviar")}
                  </button>
                )}
              </li>
            );
          })}
        </ol>
        {aviso?.texto && <p role={aviso.erro ? "alert" : "status"} className={`rounded-lg p-3 text-sm font-medium ${aviso.erro ? "bg-[var(--status-err-bg)] text-[var(--status-err-fg)]" : "bg-[var(--status-info-bg)] text-[var(--status-info-fg)]"}`}>{aviso.texto}</p>}
      </div>
    </div>
  );
}
