// Aba "Personalizar": a pessoa ou a empresa adapta o app ao próprio trabalho.
// Tudo parte do padrão atual e volta a ele com um clique.
import { processando } from "./Processing";
import { useEffect, useState } from "react";
import {
  IcoArquivo, IcoBaixar, IcoGaveta, IcoListaCerta, IcoLixo, IcoNuvemCerta,
  IcoNuvemNao, IcoPrancheta, IcoSincronizar, IcoSubir, IcoTabela,
} from "../icons";
import type { ChaveConfig, ConfigSincronizada, IdiomaApp } from "../types";
import { apiTauri } from "../api/tauri";
import { estadoBase, ouvirBase } from "../api/baseStatus";
import { traduzir } from "../i18n";
import { MAX_ROTULO, ROTULO_PADRAO, codigoComRotulo, rotuloDaConfig } from "../jobLabel";
import { notificarErro, notificarSucesso } from "./Toast";
import { ChecklistConferenciaEditor } from "./ReviewChecklistEditor";
import { DuplaConfirmacao, botaoSecundario, campo, type Pedido } from "./ui";
import { mudarLayout, useLayout, type ModoAbas } from "../layout";

/** Intervalos de sincronia: `undefined` = automático (padrão), 0 = só manual, 1440 = 1 vez por dia ao abrir. */
export const OPCOES_SINCRONIA: (number | "padrao")[] = ["padrao", 5, 15, 30, 60, 1440, 0];
/** Atualização da base de encastres: sem escolha = sempre que o app abre. */
export const OPCOES_BASE: (number | "padrao")[] = ["padrao", 1440, 10080, 0];
/** Dias até ir sozinha para o Arquivo; começa em "nunca" e "padrao" = 2 dias. */
export const OPCOES_ARQUIVO: (number | "padrao")[] = [0, 1, "padrao", 7, 15, 30];

/** Miniatura simples da tela da obra: onde ficam as seções em cada modo. */
function Miniatura({ modo }: { modo: ModoAbas }) {
  const linha = "var(--color-border-strong, var(--color-border))";
  return (
    <svg viewBox="0 0 120 72" className="h-auto w-full" aria-hidden="true">
      <rect x="1" y="1" width="118" height="70" rx="6" fill="var(--color-background)" stroke={linha} />
      <rect x="6" y="6" width="8" height="60" rx="2" fill="var(--color-surface-muted)" />
      <rect x="17" y="6" width="26" height="60" rx="3" fill="var(--color-surface)" stroke={linha} />
      <rect x="46" y="6" width="68" height="60" rx="3" fill="var(--color-surface)" stroke={linha} />
      <rect x="50" y="10" width="30" height="4" rx="2" fill="var(--color-muted-foreground)" opacity="0.6" />
      {modo === "topo" ? (
        <>
          <line x1="46" y1="22" x2="114" y2="22" stroke={linha} />
          {[0, 1, 2, 3, 4].map((i) => (
            <rect key={i} x={50 + i * 12.5} y="17" width="9" height="2.5" rx="1" fill={i === 0 ? "var(--color-primary)" : "var(--color-muted-foreground)"} opacity={i === 0 ? 1 : 0.45} />
          ))}
          <rect x="50" y="27" width="60" height="34" rx="2" fill="var(--color-surface-muted)" />
        </>
      ) : (
        <>
          <line x1="92" y1="18" x2="92" y2="66" stroke={linha} />
          {[0, 1, 2, 3, 4, 5].map((i) => (
            <rect key={i} x="95" y={21 + i * 7} width="16" height="3" rx="1.5" fill={i === 0 ? "var(--color-primary)" : "var(--color-muted-foreground)"} opacity={i === 0 ? 1 : 0.45} />
          ))}
          <rect x="50" y="20" width="38" height="41" rx="2" fill="var(--color-surface-muted)" />
        </>
      )}
    </svg>
  );
}

function Cartao({ icone, titulo, descricao, children }: { icone: React.ReactNode; titulo: string; descricao: string; children: React.ReactNode }) {
  return (
    <section className="space-y-3 rounded-lg border border-[var(--color-border)] p-4">
      <h3 className="flex items-center gap-2 text-sm font-bold">
        <span className="text-[var(--color-primary)]" aria-hidden="true">{icone}</span>
        <span>{titulo}</span>
      </h3>
      <p className="text-xs text-[var(--color-muted-foreground)]">{descricao}</p>
      {children}
    </section>
  );
}

export function PersonalizarPainel({ cfg, idioma, onSalvarConfig }: {
  cfg: ConfigSincronizada;
  idioma: IdiomaApp;
  onSalvarConfig: (cfg: ConfigSincronizada) => Promise<void>;
}) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const layout = useLayout();
  const [totalProprio, setTotalProprio] = useState(0);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [editandoChecklist, setEditandoChecklist] = useState(false);
  const [ocupado, setOcupado] = useState(false);
  const rotulo = rotuloDaConfig(cfg);
  const [rotuloEdit, setRotuloEdit] = useState(rotulo);
  useEffect(() => setRotuloEdit(rotulo), [rotulo]);

  const [totalBase, setTotalBase] = useState<number | null>(null);
  const [base, setBase] = useState(estadoBase());
  useEffect(() => ouvirBase(setBase) as () => void, []);
  // Recarrega o total sempre que uma atualização da base termina.
  useEffect(() => {
    apiTauri.infoBase().then((i) => setTotalBase(i.total)).catch(() => setTotalBase(null));
  }, [base.versao]);
  const recarregarTotal = () => apiTauri.totalCatalogoProprio().then(setTotalProprio).catch(() => setTotalProprio(0));
  useEffect(() => {
    void recarregarTotal();
  }, []);

  /** Grava uma chave nova ou antiga da configuração com a versão seguinte. */
  async function gravar<V>(chave: "jobCodeLabel" | "reviewChecklist" | "syncIntervalMinutes" | "baseRefreshMinutes" | "archiveAfterDays", valor: V | null) {
    const atual = cfg[chave] as ChaveConfig<unknown> | null | undefined;
    const nova = valor === null ? null : { value: valor, updatedAt: new Date().toISOString(), updatedBy: cfg.language.updatedBy, version: (atual?.version ?? 0) + 1 };
    try {
      await onSalvarConfig({ ...cfg, [chave]: nova } as ConfigSincronizada);
    } catch (e) {
      notificarErro(String(e));
    }
  }

  const exemploCodigo = codigoComRotulo("1280", rotuloEdit) || "1280";
  const intervalo = cfg.syncIntervalMinutes?.value;
  const valorSelect = intervalo === undefined ? "padrao" : String(intervalo);
  const nomeIntervalo = (o: number | "padrao") =>
    o === "padrao" ? t("personalizar.sync_padrao") : o === 0 ? t("personalizar.sync_manual") : o === 1440 ? t("personalizar.sync_dia") : o === 60 ? t("personalizar.sync_hora") : t("personalizar.sync_min", { n: o });

  const valorBase = cfg.baseRefreshMinutes?.value;
  const nomeBase = (o: number | "padrao") =>
    o === "padrao" ? t("personalizar.base_padrao") : o === 0 ? t("personalizar.base_manual") : o === 1440 ? t("personalizar.base_dia") : t("personalizar.base_semana");

  const valorArquivo = cfg.archiveAfterDays?.value;
  const nomeArquivo = (o: number | "padrao") =>
    o === "padrao" ? t("personalizar.arquivo_padrao") : o === 0 ? t("personalizar.arquivo_nunca") : o === 1 ? t("personalizar.arquivo_1dia") : t("personalizar.arquivo_dias", { n: o });

  async function importar() {
    const [arq] = await apiTauri.selecionarArquivosDialogo(false, [{ name: "JSON, CSV, Excel", extensions: ["json", "csv", "txt", "xlsx"] }]);
    if (!arq) return;
    setOcupado(true);
    try {
      const n = await apiTauri.importarCatalogo(arq);
      notificarSucesso(t("personalizar.equip_importado", { n }));
      await recarregarTotal();
    } catch (e) {
      notificarErro(String(e));
    } finally {
      setOcupado(false);
    }
  }

  async function baixarExemploCatalogo(formato: "json" | "xlsx") {
    const destino = await apiTauri.salvarArquivoDialogo(`equipamentos-exemplo.${formato}`, [formato]);
    if (!destino) return;
    try {
      await processando(t("processando.download"), () => apiTauri.exportarExemploCatalogo(formato, idioma, destino));
      notificarSucesso(t("personalizar.exemplo_salvo"));
    } catch (e) {
      notificarErro(String(e));
    }
  }

  async function baixarPlanilha() {
    const destino = await apiTauri.salvarArquivoDialogo("retificacoes-modelo.xlsx", ["xlsx"]);
    if (!destino) return;
    try {
      await processando(t("processando.download"), () => apiTauri.exportarExemploPlanilha(destino));
      notificarSucesso(t("personalizar.exemplo_salvo"));
    } catch (e) {
      notificarErro(String(e));
    }
  }

  return (
    <div className="space-y-5">
      <p className="text-xs text-[var(--color-muted-foreground)]">{t("personalizar.intro")}</p>

      <Cartao icone={<IcoPrancheta className="h-4 w-4" />} titulo={t("personalizar.codigo_titulo")} descricao={t("personalizar.codigo_desc")}>
        <div className="flex flex-wrap items-end gap-3">
          <div>
            <label htmlFor="rotulo-codigo" className="mb-1 block text-xs font-semibold">{t("personalizar.codigo_rotulo")}</label>
            <input
              id="rotulo-codigo"
              type="text"
              maxLength={MAX_ROTULO}
              value={rotuloEdit}
              onChange={(e) => setRotuloEdit(e.target.value.replace(/\p{C}/gu, ""))}
              onBlur={() => rotuloEdit.trim() !== rotulo && void gravar("jobCodeLabel", rotuloEdit.trim())}
              onKeyDown={(e) => e.key === "Enter" && (e.target as HTMLInputElement).blur()}
              className={`${campo} !w-44`}
            />
          </div>
          {rotulo !== ROTULO_PADRAO && (
            <button type="button" onClick={() => void gravar("jobCodeLabel", null)} className={botaoSecundario}>
              {t("personalizar.codigo_restaurar")}
            </button>
          )}
        </div>
        <p className="text-xs text-[var(--color-muted-foreground)]">{t("personalizar.codigo_exemplo", { exemplo: exemploCodigo })}</p>
      </Cartao>

      <Cartao icone={<IcoGaveta className="h-4 w-4" />} titulo={t("personalizar.abas_titulo")} descricao={t("personalizar.abas_desc")}>
        <div role="radiogroup" aria-label={t("personalizar.abas_titulo")} className="grid max-w-md grid-cols-2 gap-3">
          {(["topo", "direita"] as const).map((m) => {
            const sel = layout.modoAbas === m;
            return (
              <button
                key={m}
                type="button"
                role="radio"
                aria-checked={sel}
                onClick={() => mudarLayout({ modoAbas: m })}
                className={`cursor-pointer rounded-xl border-2 p-2 text-left transition-colors ${
                  sel ? "border-[var(--color-primary)] bg-[var(--color-surface-muted)]" : "border-[var(--color-border)] hover:border-[var(--color-muted-foreground)]"
                }`}
              >
                <Miniatura modo={m} />
                <span className="mt-2 block text-xs font-semibold">{m === "topo" ? t("personalizar.abas_topo") : t("personalizar.abas_direita")}</span>
              </button>
            );
          })}
        </div>
      </Cartao>

      <Cartao icone={<IcoSincronizar className="h-4 w-4" />} titulo={t("personalizar.sync_titulo")} descricao={t("personalizar.sync_desc")}>
        <select
          aria-label={t("personalizar.sync_titulo")}
          value={valorSelect}
          onChange={(e) => void gravar("syncIntervalMinutes", e.target.value === "padrao" ? null : Number(e.target.value))}
          className={`${campo} max-w-sm`}
        >
          {OPCOES_SINCRONIA.map((o) => (
            <option key={String(o)} value={String(o)}>
              {nomeIntervalo(o)}
            </option>
          ))}
        </select>
      </Cartao>

      <Cartao icone={<IcoSincronizar className="h-4 w-4" />} titulo={t("personalizar.base_titulo")} descricao={t("personalizar.base_desc")}>
        <select
          aria-label={t("personalizar.base_titulo")}
          value={valorBase === undefined ? "padrao" : String(valorBase)}
          onChange={(e) => void gravar("baseRefreshMinutes", e.target.value === "padrao" ? null : Number(e.target.value))}
          className={`${campo} max-w-sm`}
        >
          {OPCOES_BASE.map((o) => (
            <option key={String(o)} value={String(o)}>
              {nomeBase(o)}
            </option>
          ))}
        </select>
      </Cartao>

      <Cartao icone={<IcoArquivo className="h-4 w-4" />} titulo={t("personalizar.arquivo_titulo")} descricao={t("personalizar.arquivo_desc")}>
        <select
          aria-label={t("personalizar.arquivo_titulo")}
          value={valorArquivo === undefined || valorArquivo === 2 ? "padrao" : String(valorArquivo)}
          onChange={(e) => void gravar("archiveAfterDays", e.target.value === "padrao" ? null : Number(e.target.value))}
          className={`${campo} max-w-sm`}
        >
          {OPCOES_ARQUIVO.map((o) => (
            <option key={String(o)} value={String(o)}>
              {nomeArquivo(o)}
            </option>
          ))}
        </select>
      </Cartao>

      <Cartao icone={<IcoSubir className="h-4 w-4" />} titulo={t("personalizar.equip_titulo")} descricao={t("personalizar.equip_desc")}>
        <div className="grid max-w-md grid-cols-2 gap-3">
          <div className="flex items-start justify-between gap-2 rounded-lg border border-[var(--color-border)] px-3 py-2">
            <div>
              <p className="text-xl font-semibold text-[var(--color-primary)]">{totalBase ? totalBase : "—"}</p>
              <p className="text-xs text-[var(--color-muted-foreground)]">{t("personalizar.equip_base_rotulo")}</p>
            </div>
            {/* Estado da cópia local: atualizando, baixada ou ainda não baixada. */}
            {base.atualizando ? (
              <IcoSincronizar className="mt-1 h-4 w-4 animate-spin text-[var(--color-primary)]" role="img" aria-label={t("personalizar.equip_base_atualizando")}>
                <title>{t("personalizar.equip_base_atualizando")}</title>
              </IcoSincronizar>
            ) : totalBase ? (
              <IcoNuvemCerta className="mt-1 h-4 w-4 text-[var(--color-success,var(--color-primary))]" role="img" aria-label={t("personalizar.equip_base_baixada")}>
                <title>{t("personalizar.equip_base_baixada")}</title>
              </IcoNuvemCerta>
            ) : (
              <IcoNuvemNao className="mt-1 h-4 w-4 text-[var(--color-muted-foreground)]" role="img" aria-label={t("personalizar.equip_base_vazia")}>
                <title>{t("personalizar.equip_base_vazia")}</title>
              </IcoNuvemNao>
            )}
          </div>
          <div className="rounded-lg border border-[var(--color-border)] px-3 py-2">
            <p className="text-xl font-semibold text-[var(--color-primary)]">{totalProprio}</p>
            <p className="text-xs text-[var(--color-muted-foreground)]">{t("personalizar.equip_seus_rotulo")}</p>
          </div>
        </div>
        <div className="flex flex-wrap gap-2">
          <button type="button" disabled={ocupado} onClick={() => void importar()} className={botaoSecundario}>
            <IcoSubir className="h-4 w-4" aria-hidden="true" />
            {t("personalizar.equip_importar")}
          </button>
          <button type="button" onClick={() => void baixarExemploCatalogo("json")} className={botaoSecundario}>
            <IcoBaixar className="h-4 w-4" aria-hidden="true" />
            {t("personalizar.equip_exemplo_json")}
          </button>
          <button type="button" onClick={() => void baixarExemploCatalogo("xlsx")} className={botaoSecundario}>
            <IcoBaixar className="h-4 w-4" aria-hidden="true" />
            {t("personalizar.equip_exemplo_xlsx")}
          </button>
          {totalProprio > 0 && (
            <button
              type="button"
              onClick={() =>
                setPedido({
                  pergunta: t("personalizar.equip_remover_confirmar"),
                  agir: async () => {
                    await apiTauri.limparCatalogoProprio();
                    await recarregarTotal();
                  },
                })
              }
              className={botaoSecundario}
            >
              <IcoLixo className="h-4 w-4" aria-hidden="true" />
              {t("personalizar.equip_remover")}
            </button>
          )}
        </div>
      </Cartao>

      <Cartao icone={<IcoListaCerta className="h-4 w-4" />} titulo={t("personalizar.check_titulo")} descricao={t("personalizar.check_desc")}>
        <button type="button" onClick={() => setEditandoChecklist(true)} className={botaoSecundario}>
          {t("personalizar.check_editar")}
        </button>
      </Cartao>

      <Cartao icone={<IcoTabela className="h-4 w-4" />} titulo={t("personalizar.planilha_titulo")} descricao={t("personalizar.planilha_desc")}>
        <button type="button" onClick={() => void baixarPlanilha()} className={botaoSecundario}>
          <IcoBaixar className="h-4 w-4" aria-hidden="true" />
          {t("personalizar.planilha_baixar")}
        </button>
      </Cartao>

      {editandoChecklist && (
        <ChecklistConferenciaEditor
          idioma={idioma}
          itens={cfg.reviewChecklist?.value ?? null}
          onFechar={() => setEditandoChecklist(false)}
          onSalvar={async (lista) => {
            await gravar("reviewChecklist", lista);
            setEditandoChecklist(false);
          }}
        />
      )}
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
