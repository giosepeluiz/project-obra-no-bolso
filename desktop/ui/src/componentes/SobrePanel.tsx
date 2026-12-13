import { useState } from "react";
import { Check, Copy } from "lucide-react";
import { IconeEmail, IconeFacebook, IconeGitHub, IconeInstagram } from "./IconesMarca";
import type { BootstrapApp, IdiomaApp } from "../tipos";
import { traduzir } from "../i18n";

interface Props {
  bootstrap: BootstrapApp;
  idioma: IdiomaApp;
  onAbrirLink: (url: string) => void;
}

export function SobrePanel({ bootstrap, idioma, onAbrirLink }: Props) {
  const [copiado, setCopiado] = useState(false);
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);

  const versaoLinha = bootstrap.beta
    ? t("app.versao_beta_fmt", { versao: bootstrap.versao })
    : t("app.versao_fmt", { versao: bootstrap.versao });

  const infoTecnicaTexto = [
    `${t("app.nome")} — ${versaoLinha}`,
    `SO: ${bootstrap.sistemaOperacional} (${bootstrap.arquitetura})`,
    `Modo: ${bootstrap.ehPortatil ? "Portátil" : "Instalado"}`,
    `Dados: ${bootstrap.dirDados}`,
    `Licença: MIT`,
  ].join("\n");

  async function copiarTecnicas() {
    try {
      await navigator.clipboard.writeText(infoTecnicaTexto);
    } catch {
      // Silencioso em ambientes sem clipboard nativo
    }
    setCopiado(true);
    window.setTimeout(() => setCopiado(false), 2000);
  }

  const contatos = [
    {
      rotulo: t("sobre.contato_instagram"),
      valor: "@giosepeluiz",
      url: "https://instagram.com/giosepeluiz",
      icone: <IconeInstagram />,
    },
    {
      rotulo: t("sobre.contato_github"),
      valor: "giosepeluiz",
      url: "https://github.com/giosepeluiz",
      icone: <IconeGitHub />,
    },
    {
      rotulo: t("sobre.contato_facebook"),
      valor: "giosepeluiz",
      url: "https://facebook.com/giosepeluiz",
      icone: <IconeEmailFallback />,
      customIcon: <IconeFacebook />,
    },
    {
      rotulo: t("sobre.contato_email"),
      valor: "contato@arqueirover.de",
      url: "mailto:contato@arqueirover.de",
      icone: <IconeEmail />,
    },
  ];

  const servicos = [
    { nome: "Google Drive API (drive.file)", desc: t("sobre.servico_drive_desc") },
    { nome: "Google Sheets API (readonly)", desc: t("sobre.servico_sheets_desc") },
    { nome: "Google Picker", desc: t("sobre.servico_picker_desc") },
    { nome: "OpenStreetMap / Nominatim", desc: t("sobre.servico_osm_desc") },
  ];

  return (
    <section aria-label={t("sobre.titulo")} className="space-y-6">
      {/* Cabeçalho padrão (PADROES §6.3) */}
      <div className="flex items-start gap-4 border-b border-[var(--color-border)] pb-5">
        <img
          src="/brand/simbolo-128.png"
          alt={t("app.nome")}
          className="h-14 w-14 rounded-xl border border-[var(--color-border)] bg-[var(--color-background)] p-1.5 object-contain"
        />
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2.5">
            <h2 className="font-marca text-2xl tracking-tight text-[var(--color-foreground)]">
              <span className="font-bold">Obra</span>{" "}
              <span className="font-normal">no</span>{" "}
              <span className="font-bold">Bolso</span>
            </h2>
            {bootstrap.beta && (
              <span
                className="rounded-md px-2 py-0.5 text-xs font-bold tracking-wider uppercase"
                style={{
                  backgroundColor: "rgba(31, 58, 95, 0.18)",
                  border: "1px solid rgba(31, 58, 95, 0.30)",
                  color: "var(--color-primary)",
                }}
              >
                {t("app.beta")}
              </span>
            )}
          </div>
          <p className="mt-0.5 text-sm text-[var(--color-muted-foreground)]">{versaoLinha}</p>
          <p className="mt-2 text-sm leading-relaxed text-[var(--color-foreground)]">
            {t("sobre.descricao")}
          </p>
        </div>
      </div>

      {/* Autoria e 4 cartões de contato em 2 colunas (PADROES §6.4) */}
      <div className="space-y-3">
        <p className="text-sm text-[var(--color-foreground)]">{t("sobre.autoria")}</p>
        <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
          {contatos.map((c) => (
            <button
              key={c.rotulo}
              type="button"
              onClick={() => onAbrirLink(c.url)}
              className="flex min-h-[52px] items-center gap-3 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)] px-3.5 py-2.5 text-left transition-colors hover:border-[var(--color-primary)]"
            >
              <span className="text-[var(--color-primary)]">
                {c.customIcon ?? c.icone}
              </span>
              <span className="min-w-0 flex-1">
                <span className="block text-xs font-medium text-[var(--color-muted-foreground)]">
                  {c.rotulo}
                </span>
                <span className="block truncate text-sm font-semibold text-[var(--color-foreground)]">
                  {c.valor}
                </span>
              </span>
            </button>
          ))}
        </div>
      </div>

      {/* Serviços usados com etiquetas de prioridade (PADROES §6.5 & §6.8) */}
      <div className="space-y-2.5">
        <h3 className="text-xs font-bold tracking-wider text-[var(--color-muted-foreground)] uppercase">
          {t("sobre.servicos")}
        </h3>
        <div className="space-y-2">
          {servicos.map((s) => (
            <div
              key={s.nome}
              className="flex items-start justify-between gap-3 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] p-3"
            >
              <div>
                <p className="text-sm font-semibold text-[var(--color-foreground)]">{s.nome}</p>
                <p className="text-xs text-[var(--color-muted-foreground)]">{s.desc}</p>
              </div>
              <span
                className="shrink-0 rounded px-2 py-0.5 text-[11px] font-bold tracking-wide uppercase"
                style={{
                  backgroundColor: "rgba(31, 58, 95, 0.14)",
                  border: "1px solid rgba(31, 58, 95, 0.28)",
                  color: "var(--color-primary)",
                }}
              >
                {t("sobre.servicos_sempre")}
              </span>
            </div>
          ))}
        </div>
      </div>

      {/* Privacidade (PADROES §6.6) */}
      <div className="space-y-1.5">
        <h3 className="text-xs font-bold tracking-wider text-[var(--color-muted-foreground)] uppercase">
          {t("sobre.privacidade")}
        </h3>
        <p className="rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)] p-3 text-sm leading-relaxed text-[var(--color-foreground)]">
          {t("privacidade.resumo")}
        </p>
      </div>

      {/* Informações técnicas + copiar (PADROES §6.7) */}
      <div className="space-y-2">
        <div className="flex items-center justify-between gap-2">
          <h3 className="text-xs font-bold tracking-wider text-[var(--color-muted-foreground)] uppercase">
            {t("sobre.info_tecnicas")}
          </h3>
          <button
            type="button"
            onClick={copiarTecnicas}
            className="inline-flex min-h-[36px] items-center gap-1.5 rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-1.5 text-xs font-medium text-[var(--color-foreground)] hover:border-[var(--color-primary)]"
          >
            {copiado ? <Check className="h-3.5 w-3.5 text-[var(--status-ok-fg)]" /> : <Copy className="h-3.5 w-3.5" />}
            <span>{copiado ? t("comum.copiado") : t("sobre.copiar_tecnicas")}</span>
          </button>
        </div>
        <div className="rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] p-3 text-xs font-mono text-[var(--color-muted-foreground)] whitespace-pre-wrap">
          {infoTecnicaTexto}
        </div>
      </div>
    </section>
  );
}

function IconeEmailFallback() {
  return null;
}
