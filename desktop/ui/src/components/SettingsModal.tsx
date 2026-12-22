import { BaseDados } from "./DatabasePanel";
import { UsoDisco } from "./DiskUsage";
import { EscolherPlanilha } from "./SheetPicker";
import { DuplaConfirmacao, type Pedido, Interruptor, botaoPrimario, botaoSecundario, campo } from "./ui";
import { useEffect, useState } from "react";
import {
  IcoBaixar, IcoBusca, IcoControles, IcoEscudo, IcoFechar, IcoInfo,
  IcoLixo, IcoLua, IcoMais, IcoMonitor, IcoNuvem, IcoPaleta,
  IcoSincronizar, IcoSol, IcoSubir,
} from "../icons";
import type {
  BootstrapApp,
  ConfigSincronizada,
  EstadoVerificacaoAtualizacao,
  FonteApp,
  IdiomaApp,
  ListaPlanilhas,
  PlanilhaDrive,
  ResultadoAplicacaoAtualizacao,
  ResumoPlanilhaSync,
  TemaApp,
} from "../types";
import { apiTauri } from "../api/tauri";
import { traduzir } from "../i18n";
import { SobrePanel } from "./AboutPanel";
import { SeletorTecnico, type ListaTecnicos } from "./jobFields";
import { PersonalizarPainel } from "./CustomizePanel";

type AbaConfig = "aparencia" | "personalizar" | "opcoes" | "privacidade" | "atualizacoes" | "sobre";

interface Props {
  lerBase: () => Promise<import("../types").InfoBase>;
  atualizarBase: () => Promise<import("../types").InfoBase>;
  usoDisco: () => Promise<import("../api/tauri").UsoDisco>;
  aberto: boolean;
  abaInicial?: AbaConfig;
  bootstrap: BootstrapApp;
  idioma: IdiomaApp;
  logotipoEmpresaUrl: string | null;
  onRemoverLogotipoEmpresa: () => void;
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
  onConectarGoogle?: () => Promise<void>;
  onDesconectarGoogle?: () => Promise<void>;
  buscarPlanilhas?: () => Promise<ListaPlanilhas>;
  permitirPlanilhas?: () => Promise<ListaPlanilhas>;
  onEscolherPlanilhaDrive?: () => Promise<PlanilhaDrive | null>;
  onValidarEVincularPlanilha?: (idOuUrl: string, nome: string) => Promise<ResumoPlanilhaSync>;
  onSincronizarPlanilhas?: () => Promise<ResumoPlanilhaSync>;
  onSincronizarDrive?: () => Promise<void>;
  sincronizandoDrive?: boolean;
  erroDrive?: string | null;
  tecnicos?: ListaTecnicos;
  onVerificarAtualizacao?: () => Promise<EstadoVerificacaoAtualizacao>;
  onAplicarAtualizacao?: (
    versaoCandidata: string,
    urlAsset: string,
    nomeAsset: string,
    sha256Esperado: string
  ) => Promise<ResultadoAplicacaoAtualizacao>;
}

export function ConfiguracoesModal({
  aberto,
  abaInicial = "aparencia",
  bootstrap,
  idioma,
  logotipoEmpresaUrl,
  onRemoverLogotipoEmpresa,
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
  onConectarGoogle,
  onDesconectarGoogle,
  buscarPlanilhas,
  permitirPlanilhas,
  onEscolherPlanilhaDrive,
  onValidarEVincularPlanilha,
  onSincronizarPlanilhas,
  onSincronizarDrive,
  sincronizandoDrive = false,
  erroDrive = null,
  tecnicos,
  usoDisco,
  lerBase,
  atualizarBase,
  onVerificarAtualizacao,
  onAplicarAtualizacao,
}: Props) {
  const [aba, setAba] = useState<AbaConfig>(abaInicial);
  // Aberto por um aviso (ex.: nova versão): vai direto à aba pedida.
  useEffect(() => {
    if (aberto) setAba(abaInicial);
  }, [aberto, abaInicial]);
  const [pedidoLogo, setPedidoLogo] = useState<Pedido | null>(null);
  const [pedidoGoogle, setPedidoGoogle] = useState<Pedido | null>(null);
  const [novaPlanilhaUrl, setNovaPlanilhaUrl] = useState("");
  const [novaPlanilhaNome, setNovaPlanilhaNome] = useState("");
  const [confirmarApagar, setConfirmarApagar] = useState(false);
  const [avisoLocal, setAvisoLocal] = useState<string | null>(null);
  const [conectandoGoogle, setConectandoGoogle] = useState(false);
  // Entrar ou reconectar: o mesmo login no navegador; nada local é apagado.
  async function conectarGoogle() {
    setAvisoLocal(null);
    if (!onConectarGoogle) {
      setAvisoLocal(t("config.google_nao_configurado"));
      return;
    }
    setConectandoGoogle(true);
    try {
      await onConectarGoogle();
    } catch (e) {
      setAvisoLocal(e instanceof Error ? e.message : String(e));
    } finally {
      setConectandoGoogle(false);
    }
  }
  const [buscandoPlanilhas, setBuscandoPlanilhas] = useState(false);
  const [listaPlanilhas, setListaPlanilhas] = useState(false);
  const [resumoPlanilha, setResumoPlanilha] = useState<string | null>(null);
  const [erroPlanilha, setErroPlanilha] = useState<string | null>(null);
  const [autoAtualizar, setAutoAtualizar] = useState<boolean>(() => {
    try {
      return localStorage.getItem("obra_atualizacao_auto") !== "false";
    } catch {
      return true;
    }
  });
  const [ultimaVerificacao, setUltimaVerificacao] = useState<string | null>(() => {
    try {
      return localStorage.getItem("obra_atualizacao_ultima");
    } catch {
      return null;
    }
  });
  const [verificandoAtualizacao, setVerificandoAtualizacao] = useState(false);
  const [aplicandoAtualizacao, setAplicandoAtualizacao] = useState(false);
  const [estadoAtualizacao, setEstadoAtualizacao] = useState<EstadoVerificacaoAtualizacao | null>(null);
  const [mensagemAtualizacao, setMensagemAtualizacao] = useState<string | null>(null);
  const [erroAtualizacao, setErroAtualizacao] = useState<string | null>(null);

  async function verificarAtualizacoesAgora() {
    const fn = onVerificarAtualizacao ?? apiTauri.verificarAtualizacaoRemota;
    if (!fn) return;
    setVerificandoAtualizacao(true);
    setErroAtualizacao(null);
    setMensagemAtualizacao(null);
    try {
      const res = await fn();
      setEstadoAtualizacao(res);
      setUltimaVerificacao(res.checkedAt);
      try {
        localStorage.setItem("obra_atualizacao_ultima", res.checkedAt);
      } catch {
        // Ignora falha de armazenamento em contexto de teste
      }
      if (res.noRelease) {
        setMensagemAtualizacao(t("atualizacao.sem_release"));
      } else if (!res.available) {
        setMensagemAtualizacao(t("atualizacao.atualizada"));
      }
    } catch (e) {
      setErroAtualizacao(String(e));
    } finally {
      setVerificandoAtualizacao(false);
    }
  }

  async function aplicarAtualizacaoAgora() {
    const fn = onAplicarAtualizacao ?? apiTauri.baixarEAplicarAtualizacao;
    if (!fn || !estadoAtualizacao?.newVersion || !estadoAtualizacao.assetUrl || !estadoAtualizacao.assetName || !estadoAtualizacao.expectedSha256) {
      return;
    }
    setAplicandoAtualizacao(true);
    setErroAtualizacao(null);
    setMensagemAtualizacao(null);
    try {
      const res = await fn(
        estadoAtualizacao.newVersion,
        estadoAtualizacao.assetUrl,
        estadoAtualizacao.assetName,
        estadoAtualizacao.expectedSha256
      );
      setMensagemAtualizacao(res.message || t("atualizacao.instalador_aberto"));
    } catch (e) {
      setErroAtualizacao(String(e) || t("atualizacao.erro_checksum"));
    } finally {
      setAplicandoAtualizacao(false);
    }
  }

  useEffect(() => {
    if (aberto && aba === "atualizacoes" && autoAtualizar && !estadoAtualizacao && !verificandoAtualizacao) {
      void verificarAtualizacoesAgora();
    }
  }, [aberto, aba, autoAtualizar]);

  if (!aberto) return null;

  /** Lê e vincula a planilha escolhida; `escolher` devolve null quando a pessoa desiste. */
  const ligarPlanilha = async (escolher: () => Promise<PlanilhaDrive | null>) => {
    setErroPlanilha(null);
    setResumoPlanilha(null);
    setBuscandoPlanilhas(true);
    try {
      const escolhida = await escolher();
      if (!escolhida) {
        setErroPlanilha(t("drive.picker_cancelado"));
      } else if (onValidarEVincularPlanilha) {
        const res = await onValidarEVincularPlanilha(escolhida.id, escolhida.name);
        setResumoPlanilha(
          res.warning ??
            `${res.title}: ${res.sheetsRead} aba(s), ${res.jobsFound} futura(s), ${res.jobsImported} importada(s).`,
        );
      } else {
        await onAdicionarPlanilha(escolhida.id, escolhida.name);
      }
    } catch (e) {
      setErroPlanilha(e instanceof Error ? e.message : String(e));
    } finally {
      setBuscandoPlanilhas(false);
    }
  };
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const cfg = bootstrap.config;

  const tecnicosLista: ListaTecnicos = tecnicos ?? {
    lista: cfg.technicians?.value ?? [],
    onMudar: async (nova) => {
      const agora = new Date().toISOString();
      await onSalvarConfig({
        ...cfg,
        technicians: {
          value: nova,
          updatedAt: agora,
          updatedBy: cfg.language.updatedBy,
          version: (cfg.technicians?.version ?? 0) + 1,
        },
      });
    },
  };

  function atualizarChave<T>(chave: "theme" | "font" | "language" | "logoCorner" | "rootName" | "scheduleTechnician", valor: T) {
    const agora = new Date().toISOString();
    const copia: ConfigSincronizada = {
      ...cfg,
      [chave]: {
        ...cfg[chave],
        value: valor,
        updatedAt: agora,
        version: cfg[chave].version + 1,
      },
    };
    void onSalvarConfig(copia);
  }

  const menuItens: { id: AbaConfig; label: string; icone: React.ReactNode }[] = [
    { id: "aparencia", label: t("config.aparencia"), icone: <IcoPaleta className="h-4 w-4" /> },
    { id: "personalizar", label: t("config.aba_personalizar"), icone: <IcoControles className="h-4 w-4" /> },
    { id: "opcoes", label: t("config.opcoes_app"), icone: <IcoControles className="h-4 w-4" /> },
    { id: "privacidade", label: t("config.privacidade"), icone: <IcoEscudo className="h-4 w-4" /> },
    { id: "atualizacoes", label: t("config.atualizacoes"), icone: <IcoSincronizar className="h-4 w-4" /> },
    { id: "sobre", label: t("config.sobre"), icone: <IcoInfo className="h-4 w-4" /> },
  ];

  const temas = [
    { id: "sistema" as TemaApp, label: t("config.tema_sistema"), icone: IcoMonitor },
    { id: "claro" as TemaApp, label: t("config.tema_claro"), icone: IcoSol },
    { id: "escuro" as TemaApp, label: t("config.tema_escuro"), icone: IcoLua },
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
            <IcoFechar className="h-4 w-4" />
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

          <div key={aba} className="anim-entrar min-h-0 flex-1 overflow-y-auto p-6">
            {aba === "aparencia" && (
              <div className="divide-y divide-[var(--color-border)] space-y-5">
                <div className="pt-0">
                  <label className="mb-2 block text-sm font-semibold">{t("config.tema")}</label>
                  <div className="flex gap-1.5">
                    {temas.map((tm) => (
                      <button
                        key={tm.id}
                        type="button"
                        aria-label={tm.label}
                        title={tm.label}
                        aria-pressed={cfg.theme.value === tm.id}
                        onClick={() => atualizarChave("theme", tm.id)}
                        className={`inline-flex h-10 min-w-12 cursor-pointer items-center justify-center rounded-lg border px-3 ${
                          cfg.theme.value === tm.id
                            ? "border-[var(--color-primary)] bg-[var(--status-info-bg)] text-[var(--color-primary)]"
                            : "border-[var(--color-border)] bg-[var(--color-surface)]"
                        }`}
                      >
                        <tm.icone className="h-[18px] w-[18px]" aria-hidden="true" />
                      </button>
                    ))}
                  </div>
                </div>

                <div className="pt-5">
                  <h3 className="mb-1 text-sm font-semibold">{t("config.acessibilidade")}</h3>
                  <Interruptor
                    rotulo={t("config.animacoes")}
                    ligado={cfg.animations?.value !== false}
                    onMudar={(valor) =>
                      void onSalvarConfig({
                        ...cfg,
                        animations: { ...(cfg.animations ?? cfg.theme), value: valor, updatedAt: new Date().toISOString(), version: (cfg.animations?.version ?? 0) + 1 } as ConfigSincronizada["animations"],
                      })
                    }
                  />
                </div>

                <div className="pt-5">
                  <label className="mb-2 block text-sm font-semibold">{t("config.fonte")}</label>
                  <div className="flex gap-1.5">
                    {fontes.map((fn, i) => (
                      <button
                        key={fn.id}
                        type="button"
                        aria-label={fn.label}
                        title={fn.label}
                        aria-pressed={cfg.font.value === fn.id}
                        onClick={() => atualizarChave("font", fn.id)}
                        className={`inline-flex h-10 min-w-12 cursor-pointer items-center justify-center rounded-lg border px-3 ${
                          cfg.font.value === fn.id
                            ? "border-[var(--color-primary)] bg-[var(--status-info-bg)] text-[var(--color-primary)]"
                            : "border-[var(--color-border)] bg-[var(--color-surface)]"
                        }`}
                      >
                        <span aria-hidden="true" className="font-bold" style={{ fontSize: `${0.8 + i * 0.22}rem` }}>A</span>
                      </button>
                    ))}
                  </div>
                </div>

                <div className="pt-5">
                  <label htmlFor="select-idioma" className="mb-2 block text-sm font-semibold">
                    {t("config.idioma")}
                  </label>
                  <select
                    id="select-idioma"
                    value={cfg.language.value}
                    onChange={(e) => atualizarChave("language", e.target.value)}
                    className={`${campo} max-w-xs`}
                  >
                    {idiomasLista.map((l) => (
                      <option key={l.id} value={l.id}>
                        {l.label}
                      </option>
                    ))}
                  </select>
                </div>

              </div>
            )}

            {aba === "personalizar" && (
              <div className="space-y-5">
                <PersonalizarPainel cfg={cfg} idioma={idioma} onSalvarConfig={onSalvarConfig} />
                  <div className="space-y-3 rounded-lg border border-[var(--color-border)] p-4">
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div>
                      <p className="text-sm font-semibold">{t("logo.empresa")}</p>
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
                      onClick={() => (logotipoEmpresaUrl ? setPedidoLogo({ pergunta: t("logo.confirmar_trocar"), agir: onSelecionarLogotipoEmpresa }) : onSelecionarLogotipoEmpresa())}
                      className="inline-flex items-center gap-2 rounded-md border border-[var(--color-border)] px-3 py-2 text-xs font-semibold hover:border-[var(--color-primary)]"
                    >
                      <IcoSubir className="h-3.5 w-3.5" />
                      <span>{t("comum.adicionar")} PNG / JPG / SVG</span>
                    </button>
                  </div>
                  {logotipoEmpresaUrl && (
                    <button
                      type="button"
                      onClick={() => setPedidoLogo({ pergunta: t("logo.confirmar_remover"), agir: onRemoverLogotipoEmpresa })}
                      className="cursor-pointer rounded-md border border-[var(--color-border)] px-3 py-2 text-xs font-semibold hover:border-[var(--color-primary)]"
                    >
                      {t("logo.remover")}
                    </button>
                  )}
                  <DuplaConfirmacao pedido={pedidoLogo} t={t} onFechar={() => setPedidoLogo(null)} />
                </div>
              </div>
            )}

            {aba === "opcoes" && (
              <div className="space-y-6">
                <BaseDados idioma={idioma} ler={lerBase} atualizar={atualizarBase} />
                <div className="space-y-3 rounded-lg border border-[var(--color-border)] p-4">
                  <h3 className="flex items-center gap-2 text-sm font-bold">
                    <IcoNuvem className="h-4 w-4 text-[var(--color-primary)]" aria-hidden="true" />
                    <span>{t("config.conta_google_opcional")}</span>
                  </h3>
                  <p className="text-xs text-[var(--color-muted-foreground)]">
                    {t("config.aviso_google_depois")}
                  </p>
                  {/* Conta: foto, nome e e-mail; "Reconectar" refaz o login sem apagar nada. */}
                  {bootstrap.googleConnectedEmail && (
                    <div className="flex items-center gap-3">
                      {bootstrap.googlePhoto ? (
                        <img src={bootstrap.googlePhoto} alt="" className="h-10 w-10 shrink-0 rounded-full object-cover" />
                      ) : (
                        <span aria-hidden="true" className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-[var(--color-primary)] text-sm font-bold text-[var(--color-on-primary)]">
                          {(bootstrap.googleName || bootstrap.googleConnectedEmail).trim().charAt(0).toUpperCase()}
                        </span>
                      )}
                      <div className="min-w-0">
                        {bootstrap.googleName && <p className="truncate text-sm font-semibold">{bootstrap.googleName}</p>}
                        <p className="truncate text-xs text-[var(--color-muted-foreground)]">{bootstrap.googleConnectedEmail}</p>
                      </div>
                    </div>
                  )}
                  {bootstrap.googleNeedsReconnect && (
                    <p role="alert" className="rounded-md bg-[var(--status-warn-bg)] px-3 py-2 text-xs font-medium text-[var(--status-warn-fg)]">
                      {t("config.google_reconectar_aviso")}
                    </p>
                  )}
                  <div className="flex flex-wrap items-center gap-2">
                    {!bootstrap.googleConnectedEmail && (
                      <span className="rounded-md bg-[var(--status-warn-bg)] px-2.5 py-1 text-xs font-semibold text-[var(--status-warn-fg)]">
                        {t("armazenamento.modo_local")}
                      </span>
                    )}
                    {bootstrap.googleConnectedEmail && onSincronizarDrive && !bootstrap.googleNeedsReconnect && (
                      <button
                        type="button"
                        disabled={sincronizandoDrive}
                        onClick={() => void onSincronizarDrive()}
                        className={`${botaoPrimario} !h-9 !px-3 !text-xs`}
                      >
                        <IcoSincronizar className={`h-3.5 w-3.5 ${sincronizandoDrive ? "animate-spin" : ""}`} aria-hidden="true" />
                        <span>{sincronizandoDrive ? t("drive.sincronizando") : t("drive.sincronizar_agora")}</span>
                      </button>
                    )}
                    <button
                      type="button"
                      disabled={conectandoGoogle}
                      onClick={() => void conectarGoogle()}
                      className={`${bootstrap.googleConnectedEmail && !bootstrap.googleNeedsReconnect ? botaoSecundario : botaoPrimario} !h-9 !px-3.5 !text-xs`}
                    >
                      {conectandoGoogle
                        ? t("config.google_conectando")
                        : bootstrap.googleConnectedEmail
                          ? t("config.google_reconectar")
                          : t("config.conectar_google")}
                    </button>
                    {bootstrap.googleConnectedEmail && (
                      <button
                        type="button"
                        onClick={() =>
                          setPedidoGoogle({
                            pergunta: t("config.google_confirmar_desconectar"),
                            agir: async () => {
                              setAvisoLocal(null);
                              await onDesconectarGoogle?.();
                            },
                          })
                        }
                        className={`${botaoSecundario} !h-9 !px-3 !text-xs`}
                      >
                        {t("config.google_desconectar")}
                      </button>
                    )}
                  </div>
                  {bootstrap.googleConnectedEmail && (
                    <p className="text-xs text-[var(--color-muted-foreground)]">
                      {t("config.google_pasta_associada", { nome: cfg.rootName.value })}
                    </p>
                  )}
                  {(avisoLocal || erroDrive) && (
                    <p role="alert" className="text-xs font-medium text-[var(--status-err-fg)]">{avisoLocal || erroDrive}</p>
                  )}

                  <div className="pt-2">
                    <label htmlFor="drive-pasta-raiz" className="mb-1 block text-xs font-semibold">
                      {t("config.drive_pasta_raiz")}
                    </label>
                    <input
                      id="drive-pasta-raiz"
                      type="text"
                      value={cfg.rootName.value}
                      onChange={(e) => atualizarChave("rootName", e.target.value)}
                      className="w-full max-w-sm rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
                    />
                  </div>
                  <DuplaConfirmacao pedido={pedidoGoogle} t={t} onFechar={() => setPedidoGoogle(null)} />
                </div>

                {/* Múltiplas planilhas opcionais somente leitura */}
                <div className="space-y-3 rounded-lg border border-[var(--color-border)] p-4">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <h3 className="text-sm font-bold">{t("config.planilhas_opcionais")}</h3>
                  </div>

                  <div className="max-w-sm">
                    <label htmlFor="tecnico-agenda-pc" className="mb-1 block text-xs font-semibold">
                      {t("config.tecnico_agenda")}
                    </label>
                    <SeletorTecnico
                      id="tecnico-agenda-pc"
                      valor={cfg.scheduleTechnician?.value ?? ""}
                      onMudar={(v) => atualizarChave("scheduleTechnician", v)}
                      tecnicos={tecnicosLista}
                      t={t}
                    />
                  </div>

                  {cfg.spreadsheets.value.length === 0 ? (
                    <div className="space-y-2">
                      <div className="flex flex-wrap items-center gap-2">
                        <input
                          aria-label={t("config.planilha_placeholder")}
                          placeholder={t("config.planilha_placeholder")}
                          value={novaPlanilhaUrl}
                          onChange={(e) => setNovaPlanilhaUrl(e.target.value)}
                          className="min-w-[180px] flex-1 rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
                        />
                        <input
                          aria-label={t("campo.nome")}
                          placeholder={t("campo.nome")}
                          value={novaPlanilhaNome}
                          onChange={(e) => setNovaPlanilhaNome(e.target.value)}
                          className="w-36 rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
                        />
                        <button
                          type="button"
                          disabled={!novaPlanilhaUrl.trim() || buscandoPlanilhas}
                          title={t("config.adicionar_planilha")}
                          aria-label={t("config.adicionar_planilha")}
                          onClick={async () => {
                            setErroPlanilha(null);
                            setResumoPlanilha(null);
                            if (onValidarEVincularPlanilha) {
                              setBuscandoPlanilhas(true);
                              try {
                                const res = await onValidarEVincularPlanilha(novaPlanilhaUrl, novaPlanilhaNome);
                                setNovaPlanilhaUrl("");
                                setNovaPlanilhaNome("");
                                setResumoPlanilha(
                                  res.warning ??
                                    `${res.title}: ${res.sheetsRead} aba(s), ${res.jobsFound} futura(s), ${res.jobsImported} importada(s).`,
                                );
                              } catch (e) {
                                setErroPlanilha(e instanceof Error ? e.message : String(e));
                              } finally {
                                setBuscandoPlanilhas(false);
                              }
                            } else {
                              await onAdicionarPlanilha(novaPlanilhaUrl, novaPlanilhaNome);
                              setNovaPlanilhaUrl("");
                              setNovaPlanilhaNome("");
                            }
                          }}
                          className={`${botaoPrimario} !h-9 !px-3`}
                        >
                          <IcoMais className="h-4 w-4" aria-hidden="true" />
                        </button>
                        {bootstrap.googleConnectedEmail && onEscolherPlanilhaDrive && (
                          <button
                            type="button"
                            disabled={buscandoPlanilhas}
                            title={t("config.google_buscar_planilhas")}
                            aria-label={t("config.google_buscar_planilhas")}
                            onClick={() => {
                              setAvisoLocal(null);
                              if (buscarPlanilhas && permitirPlanilhas) setListaPlanilhas(true);
                              else void ligarPlanilha(onEscolherPlanilhaDrive);
                            }}
                            className={`${botaoSecundario} !h-9 !px-3`}
                          >
                            <IcoBusca className="h-4 w-4" aria-hidden="true" />
                          </button>
                        )}
                      </div>
                      <p className="text-xs text-[var(--color-muted-foreground)]">
                        {t("config.sem_planilhas")}
                      </p>
                    </div>
                  ) : (
                    <ul className="divide-y divide-[var(--color-border)] rounded border border-[var(--color-border)]">
                      {cfg.spreadsheets.value.map((pl) => (
                        <li key={pl.spreadsheetId} className="flex items-center justify-between gap-2 px-3 py-2 text-sm">
                          <span className="min-w-0 flex-1 truncate font-medium">
                            {pl.name || pl.spreadsheetId}
                          </span>
                          <div className="flex shrink-0 items-center gap-1">
                            {onSincronizarPlanilhas && (
                              <button
                                type="button"
                                disabled={buscandoPlanilhas}
                                title={t("planilha.ler_agora")}
                                aria-label={t("planilha.ler_agora")}
                                onClick={async () => {
                                  setErroPlanilha(null);
                                  setResumoPlanilha(null);
                                  setBuscandoPlanilhas(true);
                                  try {
                                    const res = await onSincronizarPlanilhas();
                                    setResumoPlanilha(
                                      res.warning ??
                                        `${res.title || pl.name}: ${res.sheetsRead} aba(s), ${res.jobsFound} futura(s), ${res.jobsImported} importada(s).`,
                                    );
                                  } catch (e) {
                                    setErroPlanilha(e instanceof Error ? e.message : String(e));
                                  } finally {
                                    setBuscandoPlanilhas(false);
                                  }
                                }}
                                className="inline-flex h-8 w-8 cursor-pointer items-center justify-center rounded-md border border-[var(--color-border)] text-[var(--color-foreground)] hover:border-[var(--color-primary)] disabled:opacity-50"
                              >
                                <IcoSincronizar className={`h-4 w-4 ${buscandoPlanilhas ? "animate-spin" : ""}`} aria-hidden="true" />
                              </button>
                            )}
                            <button
                              type="button"
                              disabled={buscandoPlanilhas}
                              title={t("comum.excluir")}
                              aria-label={t("comum.excluir")}
                              onClick={() => {
                                setErroPlanilha(null);
                                setResumoPlanilha(null);
                                void onRemoverPlanilha(pl.spreadsheetId);
                              }}
                              className="inline-flex h-8 w-8 cursor-pointer items-center justify-center rounded-md border border-[var(--color-border)] text-[var(--status-err-fg)] hover:border-[var(--status-err-fg)] disabled:opacity-50"
                            >
                              <IcoLixo className="h-4 w-4" aria-hidden="true" />
                            </button>
                          </div>
                        </li>
                      ))}
                    </ul>
                  )}
                  {listaPlanilhas && buscarPlanilhas && permitirPlanilhas && (
                    <EscolherPlanilha
                      t={t}
                      buscar={buscarPlanilhas}
                      permitir={permitirPlanilhas}
                      onJanelaGoogle={onEscolherPlanilhaDrive && (() => {
                        setListaPlanilhas(false);
                        void ligarPlanilha(onEscolherPlanilhaDrive);
                      })}
                      onEscolher={(p) => {
                        setListaPlanilhas(false);
                        void ligarPlanilha(async () => p);
                      }}
                      onFechar={() => setListaPlanilhas(false)}
                    />
                  )}
                  {buscandoPlanilhas && (
                    <p className="text-xs text-[var(--color-muted-foreground)]">{t("planilha.validando")}</p>
                  )}
                  {resumoPlanilha && (
                    <p className="rounded-md bg-[var(--status-ok-bg)] px-2.5 py-1.5 text-xs font-medium text-[var(--status-ok-fg)]">
                      {resumoPlanilha}
                    </p>
                  )}
                  {erroPlanilha && (
                    <p role="alert" className="text-xs font-medium text-[var(--status-err-fg)]">
                      {erroPlanilha}
                    </p>
                  )}
                </div>

                <div className="flex items-center justify-between rounded-lg border border-[var(--color-border)] p-4">
                  <div>
                    <p className="text-sm font-semibold">{t("equipamentos.gerenciar_categorias")}</p>
                    <p className="text-xs text-[var(--color-muted-foreground)]">
                      {cfg.applianceCategories.value.filter((c) => !c.deletedAt).length}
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
                <UsoDisco idioma={idioma} medir={usoDisco} />

                <div className="space-y-3 rounded-lg border border-[var(--color-border)] p-4">
                  <h3 className="text-sm font-bold">{t("config.backup_local")}</h3>
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      onClick={onExportarDados}
                      className="inline-flex items-center gap-1.5 rounded-md border border-[var(--color-border)] px-3.5 py-2 text-xs font-semibold hover:border-[var(--color-primary)]"
                    >
                      <IcoBaixar className="h-3.5 w-3.5" />
                      <span>{t("config.exportar_dados")}</span>
                    </button>
                    <button
                      type="button"
                      onClick={onImportarDados}
                      className="inline-flex items-center gap-1.5 rounded-md border border-[var(--color-border)] px-3.5 py-2 text-xs font-semibold hover:border-[var(--color-primary)]"
                    >
                      <IcoSubir className="h-3.5 w-3.5" />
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
                        <IcoLixo className="h-3.5 w-3.5" />
                        <span>{t("config.apagar_dados_locais")}</span>
                      </button>
                    )}
                  </div>
                </div>
              </div>
            )}

            {aba === "atualizacoes" && (
              <div className="space-y-4">
                <div className="space-y-3 rounded-lg border border-[var(--color-border)] p-4">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <p className="text-sm font-semibold">
                      {t("app.nome")} · {bootstrap.version} {bootstrap.beta ? `(${t("app.beta")})` : ""}
                    </p>
                    <button
                      type="button"
                      disabled={verificandoAtualizacao || aplicandoAtualizacao}
                      onClick={() => void verificarAtualizacoesAgora()}
                      className={botaoSecundario}
                    >
                      <IcoSincronizar className={`h-4 w-4 ${verificandoAtualizacao ? "animate-spin" : ""}`} />
                      <span>{verificandoAtualizacao ? t("atualizacao.verificando") : t("atualizacao.verificar")}</span>
                    </button>
                  </div>

                  <p className="text-sm text-[var(--color-muted-foreground)]">
                    {t("config.atualizacao_info")}
                  </p>

                  <Interruptor
                    rotulo={t("atualizacao.automatica")}
                    ligado={autoAtualizar}
                    onMudar={(v) => {
                      setAutoAtualizar(v);
                      try {
                        localStorage.setItem("obra_atualizacao_auto", v ? "true" : "false");
                      } catch {
                        // noop
                      }
                    }}
                  />

                  {ultimaVerificacao && (
                    <p className="text-xs text-[var(--color-muted-foreground)]">
                      {t("atualizacao.ultima_verificacao")}: {new Date(ultimaVerificacao).toLocaleString()}
                    </p>
                  )}

                  {erroAtualizacao && (
                    <p className="rounded-md bg-red-500/10 px-3 py-2 text-xs text-red-600 dark:text-red-400">
                      {erroAtualizacao}
                    </p>
                  )}

                  {mensagemAtualizacao && (
                    <p className="rounded-md bg-[var(--color-muted)] px-3 py-2 text-xs">
                      {mensagemAtualizacao}
                    </p>
                  )}

                  {estadoAtualizacao?.available && estadoAtualizacao.newVersion && (
                    <div className="space-y-3 rounded-md border border-[var(--color-primary)]/40 bg-[var(--color-primary)]/5 p-3">
                      <p className="text-sm font-semibold">
                        {t("atualizacao.disponivel")}: {estadoAtualizacao.newVersion}
                      </p>
                      {estadoAtualizacao.notes && (
                        <div className="space-y-1">
                          <p className="text-xs font-medium text-[var(--color-muted-foreground)]">
                            {t("atualizacao.notas")}
                          </p>
                          <p className="whitespace-pre-wrap text-xs">{estadoAtualizacao.notes}</p>
                        </div>
                      )}
                      {estadoAtualizacao.assetUrl && estadoAtualizacao.expectedSha256 && (
                        <button
                          type="button"
                          disabled={aplicandoAtualizacao}
                          onClick={() => void aplicarAtualizacaoAgora()}
                          className={botaoPrimario}
                        >
                          <IcoBaixar className="h-4 w-4" />
                          <span>{aplicandoAtualizacao ? t("atualizacao.baixando") : t("atualizacao.baixar_instalar")}</span>
                        </button>
                      )}
                    </div>
                  )}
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
