import { useState } from "react";
import { Download, Info, Palette, RefreshCw, Shield, Sliders, Trash2, Upload, X, Monitor, Sun, Moon, ArrowUpLeft, ArrowUpRight, ArrowDownLeft, ArrowDownRight } from "lucide-react";
import type { BootstrapApp, ConfigSincronizada, FonteApp, IdiomaApp, TemaApp } from "../tipos";
import { traduzir } from "../i18n";
import { SobrePanel } from "./SobrePanel";

type AbaConfig = "aparencia" | "opcoes" | "privacidade" | "atualizacoes" | "sobre";

interface Props {
  aberto: boolean;
  abaInicial?: AbaConfig;
  bootstrap: BootstrapApp;
  idioma: IdiomaApp;
  logotipoEmpresaUrl: string | null;
  onFechar: () => void;
  onSalvarConfig: (cfg: ConfigSincronizada) => Promise<void>;
  onAdicionarPlanilha: (idOuUrl: string, nome: string) => Promise<void>;
  onRemoverPlanilha: (id: string) => Promise<void>;
  onSelecionarLogotipoEmpresa: () => Promise<void>;
  onAbrirGerenciarCategorias: () => void;
  onExportarDados: () => Promise<void>;
  onImportarDados: () => Promise<void>;
  onApagarDadosLocais: () => Promise<void>;
  onAbrirLink: (url: string) => void;
}

export function ConfiguracoesModal({
  aberto,
  abaInicial = "aparencia",
  bootstrap,
  idioma,
  logotipoEmpresaUrl,
  onFechar,
  onSalvarConfig,
  onAdicionarPlanilha,
  onRemoverPlanilha,
  onSelecionarLogotipoEmpresa,
  onAbrirGerenciarCategorias,
  onExportarDados,
  onImportarDados,
  onApagarDadosLocais,
  onAbrirLink,
}: Props) {
  const [aba, setAba] = useState<AbaConfig>(abaInicial);
  const [novaPlanilhaUrl, setNovaPlanilhaUrl] = useState("");
  const [novaPlanilhaNome, setNovaPlanilhaNome] = useState("");
  const [confirmarApagar, setConfirmarApagar] = useState(false);
  const [avisoLocal, setAvisoLocal] = useState<string | null>(null);

  if (!aberto) return null;
  const t = (k: string) => traduzir(idioma, k);
  const cfg = bootstrap.config;

  function atualizarChave<T>(chave: "tema" | "fonte" | "idioma" | "logotipoCanto" | "nomeRaiz", valor: T) {
    const agora = new Date().toISOString();
    const copia: ConfigSincronizada = {
      ...cfg,
      [chave]: {
        ...cfg[chave],
        valor,
        atualizadoEm: agora,
        versao: cfg[chave].versao + 1,
      },
    };
    void onSalvarConfig(copia);
  }

  const menuItens: { id: AbaConfig; label: string; icone: React.ReactNode }[] = [
    { id: "aparencia", label: t("config.aparencia"), icone: <Palette className="h-4 w-4" /> },
    { id: "opcoes", label: t("config.opcoes_app"), icone: <Sliders className="h-4 w-4" /> },
    { id: "privacidade", label: t("config.privacidade"), icone: <Shield className="h-4 w-4" /> },
    { id: "atualizacoes", label: t("config.atualizacoes"), icone: <RefreshCw className="h-4 w-4" /> },
    { id: "sobre", label: t("config.sobre"), icone: <Info className="h-4 w-4" /> },
  ];

  const temas = [
    { id: "sistema" as TemaApp, label: t("config.tema_sistema"), icone: Monitor },
    { id: "claro" as TemaApp, label: t("config.tema_claro"), icone: Sun },
    { id: "escuro" as TemaApp, label: t("config.tema_escuro"), icone: Moon },
  ];

  const fontes: { id: FonteApp; label: string }[] = [
    { id: "pequeno", label: t("config.fonte_pequeno") },
    { id: "medio", label: t("config.fonte_medio") },
    { id: "grande", label: t("config.fonte_grande") },
    { id: "muito_grande", label: t("config.fonte_muito_grande") },
  ];

  const idiomasLista: { id: IdiomaApp; label: string }[] = [
    { id: "pt-BR", label: "Português (Brasil)" },
    { id: "pt-PT", label: "Português (Portugal)" },
    { id: "en-GB", label: "English" },
    { id: "es-ES", label: "Español" },
  ];

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="titulo-configuracoes"
      className="fixed inset-0 z-40 flex items-center justify-center bg-black/50 p-4"
    >
      <div className="flex h-[85vh] w-full max-w-4xl flex-col overflow-hidden rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] shadow-2xl">
        <div className="flex items-center justify-between border-b border-[var(--color-border)] px-5 py-3.5">
          <h2 id="titulo-configuracoes" className="text-lg font-bold text-[var(--color-foreground)]">
            {t("config.titulo")}
          </h2>
          <button
            type="button"
            onClick={onFechar}
            aria-label={t("comum.fechar")}
            className="rounded-md p-2 text-[var(--color-muted-foreground)] hover:bg-[var(--color-surface-muted)]"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="flex min-h-0 flex-1 flex-col md:flex-row">
          <nav
            aria-label={t("config.titulo")}
            className="flex shrink-0 gap-1 overflow-x-auto border-b border-[var(--color-border)] bg-[var(--color-surface-muted)] p-2.5 md:w-56 md:flex-col md:border-r md:border-b-0"
          >
            {menuItens.map((m) => (
              <button
                key={m.id}
                type="button"
                onClick={() => setAba(m.id)}
                aria-current={aba === m.id ? "page" : undefined}
                className={`flex items-center gap-2.5 rounded-lg px-3 py-2.5 text-left text-sm font-medium transition-colors ${
                  aba === m.id
                    ? "bg-[var(--color-primary)] text-[var(--color-on-primary)]"
                    : "text-[var(--color-foreground)] hover:bg-[var(--color-surface)]"
                }`}
              >
                {m.icone}
                <span>{m.label}</span>
              </button>
            ))}
          </nav>

          <div className="min-h-0 flex-1 overflow-y-auto p-6">
            {aba === "aparencia" && (
              <div className="space-y-6">
                <div>
                  <label className="mb-2 block text-sm font-semibold">{t("config.tema")}</label>
                  <div className="flex gap-1.5">
                    {temas.map((tm) => (
                      <button
                        key={tm.id}
                        type="button"
                        aria-label={tm.label}
                        title={tm.label}
                        aria-pressed={cfg.tema.valor === tm.id}
                        onClick={() => atualizarChave("tema", tm.id)}
                        className={`inline-flex h-10 min-w-12 cursor-pointer items-center justify-center rounded-lg border px-3 ${
                          cfg.tema.valor === tm.id
                            ? "border-[var(--color-primary)] bg-[var(--status-info-bg)] text-[var(--color-primary)]"
                            : "border-[var(--color-border)] bg-[var(--color-surface)]"
                        }`}
                      >
                        <tm.icone className="h-[18px] w-[18px]" aria-hidden="true" />
                      </button>
                    ))}
                  </div>
                </div>

                <div>
                  <label className="mb-2 block text-sm font-semibold">{t("config.fonte")}</label>
                  <div className="flex gap-1.5">
                    {fontes.map((fn, i) => (
                      <button
                        key={fn.id}
                        type="button"
                        aria-label={fn.label}
                        title={fn.label}
                        aria-pressed={cfg.fonte.valor === fn.id}
                        onClick={() => atualizarChave("fonte", fn.id)}
                        className={`inline-flex h-10 min-w-12 cursor-pointer items-center justify-center rounded-lg border px-3 ${
                          cfg.fonte.valor === fn.id
                            ? "border-[var(--color-primary)] bg-[var(--status-info-bg)] text-[var(--color-primary)]"
                            : "border-[var(--color-border)] bg-[var(--color-surface)]"
                        }`}
                      >
                        <span aria-hidden="true" className="font-bold" style={{ fontSize: `${0.8 + i * 0.22}rem` }}>A</span>
                      </button>
                    ))}
                  </div>
                </div>

                <div>
                  <label htmlFor="select-idioma" className="mb-2 block text-sm font-semibold">
                    {t("config.idioma")}
                  </label>
                  <select
                    id="select-idioma"
                    value={cfg.idioma.valor}
                    onChange={(e) => atualizarChave("idioma", e.target.value)}
                    className="w-full max-w-xs rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
                  >
                    {idiomasLista.map((l) => (
                      <option key={l.id} value={l.id}>
                        {l.label}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="space-y-3 rounded-lg border border-[var(--color-border)] p-4">
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div>
                      <p className="text-sm font-semibold">{t("config.posicao_logo")}</p>
                      {logotipoEmpresaUrl && (
                        <img
                          src={logotipoEmpresaUrl}
                          alt="Logotipo"
                          className="mt-2 h-10 max-w-[160px] object-contain"
                        />
                      )}
                    </div>
                    <button
                      type="button"
                      onClick={onSelecionarLogotipoEmpresa}
                      className="inline-flex items-center gap-2 rounded-md border border-[var(--color-border)] px-3 py-2 text-xs font-semibold hover:border-[var(--color-primary)]"
                    >
                      <Upload className="h-3.5 w-3.5" />
                      <span>{t("comum.adicionar")} PNG / JPG / SVG</span>
                    </button>
                  </div>
                  <div className="flex gap-1.5">
                    {[
                      { id: "superior_esquerdo", rot: t("config.logo_esquerda"), icone: ArrowUpLeft },
                      { id: "superior_direito", rot: t("config.logo_direita"), icone: ArrowUpRight },
                      { id: "inferior_esquerdo", rot: t("config.logo_esquerda"), icone: ArrowDownLeft },
                      { id: "inferior_direito", rot: t("config.logo_direita"), icone: ArrowDownRight },
                    ].map((pos) => (
                      <button
                        key={pos.id}
                        type="button"
                        aria-label={pos.rot}
                        title={pos.rot}
                        aria-pressed={cfg.logotipoCanto.valor === pos.id}
                        onClick={() => atualizarChave("logotipoCanto", pos.id)}
                        className={`inline-flex h-10 min-w-12 cursor-pointer items-center justify-center rounded-lg border px-3 ${
                          cfg.logotipoCanto.valor === pos.id
                            ? "border-[var(--color-primary)] bg-[var(--status-info-bg)] text-[var(--color-primary)]"
                            : "border-[var(--color-border)] bg-[var(--color-surface)]"
                        }`}
                      >
                        <pos.icone className="h-[18px] w-[18px]" aria-hidden="true" />
                      </button>
                    ))}
                  </div>
                </div>
              </div>
            )}

            {aba === "opcoes" && (
              <div className="space-y-6">
                <div className="space-y-3 rounded-lg border border-[var(--color-border)] p-4">
                  <h3 className="text-sm font-bold">{t("config.conta_google_opcional")}</h3>
                  <p className="text-xs text-[var(--color-muted-foreground)]">
                    {t("config.aviso_google_depois")}
                  </p>
                  <div className="flex flex-wrap items-center gap-3">
                    <span className="rounded-md bg-[var(--status-warn-bg)] px-2.5 py-1 text-xs font-semibold text-[var(--status-warn-fg)]">
                      {bootstrap.contaGoogleConectada ?? t("armazenamento.modo_local")}
                    </span>
                    <button
                      type="button"
                      onClick={() => setAvisoLocal(t("config.aviso_google_depois"))}
                      className="rounded-md bg-[var(--color-primary)] px-3.5 py-2 text-xs font-semibold text-[var(--color-on-primary)]"
                    >
                      {t("config.conectar_google")}
                    </button>
                  </div>
                  {avisoLocal && (
                    <p className="text-xs text-[var(--color-muted-foreground)]">{avisoLocal}</p>
                  )}

                  <div className="pt-2">
                    <label htmlFor="drive-pasta-raiz" className="mb-1 block text-xs font-semibold">
                      {t("config.drive_pasta_raiz")}
                    </label>
                    <input
                      id="drive-pasta-raiz"
                      type="text"
                      value={cfg.nomeRaiz.valor}
                      onChange={(e) => atualizarChave("nomeRaiz", e.target.value)}
                      className="w-full max-w-sm rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
                    />
                  </div>
                </div>

                {/* Múltiplas planilhas opcionais somente leitura */}
                <div className="space-y-3 rounded-lg border border-[var(--color-border)] p-4">
                  <h3 className="text-sm font-bold">{t("config.planilhas_opcionais")}</h3>
                  <div className="grid grid-cols-1 gap-2 sm:grid-cols-12">
                    <input
                      aria-label={t("config.planilha_placeholder")}
                      placeholder={t("config.planilha_placeholder")}
                      value={novaPlanilhaUrl}
                      onChange={(e) => setNovaPlanilhaUrl(e.target.value)}
                      className="rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm sm:col-span-6"
                    />
                    <input
                      aria-label={t("campo.nome")}
                      placeholder={t("campo.nome")}
                      value={novaPlanilhaNome}
                      onChange={(e) => setNovaPlanilhaNome(e.target.value)}
                      className="rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm sm:col-span-3"
                    />
                    <button
                      type="button"
                      disabled={!novaPlanilhaUrl.trim()}
                      onClick={async () => {
                        await onAdicionarPlanilha(novaPlanilhaUrl, novaPlanilhaNome);
                        setNovaPlanilhaUrl("");
                        setNovaPlanilhaNome("");
                      }}
                      className="rounded bg-[var(--color-primary)] px-3 py-2 text-xs font-semibold text-[var(--color-on-primary)] disabled:opacity-50 sm:col-span-3"
                    >
                      {t("config.adicionar_planilha")}
                    </button>
                  </div>
                  {cfg.planilhas.valor.length === 0 ? (
                    <p className="text-xs text-[var(--color-muted-foreground)]">
                      {t("config.sem_planilhas")}
                    </p>
                  ) : (
                    <ul className="divide-y divide-[var(--color-border)] rounded border border-[var(--color-border)]">
                      {cfg.planilhas.valor.map((pl) => (
                        <li key={pl.spreadsheetId} className="flex items-center justify-between px-3 py-2 text-xs">
                          <span>
                            <strong>{pl.nome}</strong> · {pl.spreadsheetId}
                          </span>
                          <button
                            type="button"
                            onClick={() => onRemoverPlanilha(pl.spreadsheetId)}
                            className="text-[var(--status-err-fg)] hover:underline"
                          >
                            {t("comum.excluir")}
                          </button>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>

                <div className="flex items-center justify-between rounded-lg border border-[var(--color-border)] p-4">
                  <div>
                    <p className="text-sm font-semibold">{t("equipamentos.gerenciar_categorias")}</p>
                    <p className="text-xs text-[var(--color-muted-foreground)]">
                      {cfg.categoriasEquipamento.valor.filter((c) => !c.excluidoEm).length}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={onAbrirGerenciarCategorias}
                    className="rounded-md border border-[var(--color-border)] px-3.5 py-2 text-xs font-semibold hover:border-[var(--color-primary)]"
                  >
                    {t("equipamentos.gerenciar_categorias")}
                  </button>
                </div>
              </div>
            )}

            {aba === "privacidade" && (
              <div className="space-y-5">
                <p className="rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)] p-4 text-sm leading-relaxed">
                  {t("privacidade.resumo")}
                </p>
                <div className="space-y-3 rounded-lg border border-[var(--color-border)] p-4">
                  <h3 className="text-sm font-bold">{t("config.backup_local")}</h3>
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      onClick={onExportarDados}
                      className="inline-flex items-center gap-1.5 rounded-md border border-[var(--color-border)] px-3.5 py-2 text-xs font-semibold hover:border-[var(--color-primary)]"
                    >
                      <Download className="h-3.5 w-3.5" />
                      <span>{t("config.exportar_dados")}</span>
                    </button>
                    <button
                      type="button"
                      onClick={onImportarDados}
                      className="inline-flex items-center gap-1.5 rounded-md border border-[var(--color-border)] px-3.5 py-2 text-xs font-semibold hover:border-[var(--color-primary)]"
                    >
                      <Upload className="h-3.5 w-3.5" />
                      <span>{t("config.importar_dados")}</span>
                    </button>
                  </div>

                  <div className="border-t border-[var(--color-border)] pt-3">
                    {confirmarApagar ? (
                      <div className="space-y-2 rounded-md bg-[var(--status-err-bg)] p-3 text-xs text-[var(--status-err-fg)]">
                        <p className="font-semibold">{t("config.confirmar_apagar_locais")}</p>
                        <div className="flex gap-2">
                          <button
                            type="button"
                            onClick={async () => {
                              await onApagarDadosLocais();
                              setConfirmarApagar(false);
                            }}
                            className="rounded bg-[var(--status-err-fg)] px-3 py-1.5 font-semibold text-white"
                          >
                            {t("comum.confirmar")}
                          </button>
                          <button
                            type="button"
                            onClick={() => setConfirmarApagar(false)}
                            className="rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-1.5 text-[var(--color-foreground)]"
                          >
                            {t("comum.cancelar")}
                          </button>
                        </div>
                      </div>
                    ) : (
                      <button
                        type="button"
                        onClick={() => setConfirmarApagar(true)}
                        className="inline-flex items-center gap-1.5 rounded-md border border-[var(--status-err-fg)] px-3.5 py-2 text-xs font-semibold text-[var(--status-err-fg)]"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                        <span>{t("config.apagar_dados_locais")}</span>
                      </button>
                    )}
                  </div>
                </div>
              </div>
            )}

            {aba === "atualizacoes" && (
              <div className="space-y-4">
                <div className="rounded-lg border border-[var(--color-border)] p-4">
                  <p className="text-sm font-semibold">
                    {t("app.nome")} · {bootstrap.versao} {bootstrap.beta ? `(${t("app.beta")})` : ""}
                  </p>
                  <p className="mt-2 text-sm text-[var(--color-muted-foreground)]">
                    {t("config.atualizacao_info")}
                  </p>
                </div>
              </div>
            )}

            {aba === "sobre" && (
              <SobrePanel bootstrap={bootstrap} idioma={idioma} onAbrirLink={onAbrirLink} />
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
