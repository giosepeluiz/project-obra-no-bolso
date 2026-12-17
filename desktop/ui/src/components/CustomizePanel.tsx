// Aba "Personalizar": a pessoa ou a empresa adapta o app ao próprio trabalho.
// Tudo parte do padrão atual e volta a ele com um clique.
import { useEffect, useState } from "react";
import { ClipboardCheck, Download, FileSpreadsheet, ListChecks, RefreshCw, Trash2, Upload } from "lucide-react";
import type { ChaveConfig, ConfigSincronizada, IdiomaApp } from "../types";
import { apiTauri } from "../api/tauri";
import { traduzir } from "../i18n";
import { MAX_ROTULO, ROTULO_PADRAO, codigoComRotulo, rotuloDaConfig } from "../jobLabel";
import { notificarErro, notificarSucesso } from "./Toast";
import { ChecklistConferenciaEditor } from "./ReviewChecklistEditor";
import { DuplaConfirmacao, botaoSecundario, campo, type Pedido } from "./ui";

/** Intervalos de sincronia: `undefined` = automático (padrão), 0 = só manual, 1440 = 1 vez por dia ao abrir. */
export const OPCOES_SINCRONIA: (number | "padrao")[] = ["padrao", 5, 15, 30, 60, 1440, 0];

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
  const [totalProprio, setTotalProprio] = useState(0);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [editandoChecklist, setEditandoChecklist] = useState(false);
  const [ocupado, setOcupado] = useState(false);
  const rotulo = rotuloDaConfig(cfg);
  const [rotuloEdit, setRotuloEdit] = useState(rotulo);
  useEffect(() => setRotuloEdit(rotulo), [rotulo]);

  const recarregarTotal = () => apiTauri.totalCatalogoProprio().then(setTotalProprio).catch(() => setTotalProprio(0));
  useEffect(() => {
    void recarregarTotal();
  }, []);

  /** Grava uma chave nova ou antiga da configuração com a versão seguinte. */
  async function gravar<V>(chave: "jobCodeLabel" | "reviewChecklist" | "syncIntervalMinutes", valor: V | null) {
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
      await apiTauri.exportarExemploCatalogo(formato, idioma, destino);
      notificarSucesso(t("personalizar.exemplo_salvo"));
    } catch (e) {
      notificarErro(String(e));
    }
  }

  async function baixarPlanilha() {
    const destino = await apiTauri.salvarArquivoDialogo("retificacoes-modelo.xlsx", ["xlsx"]);
    if (!destino) return;
    try {
      await apiTauri.exportarExemploPlanilha(destino);
      notificarSucesso(t("personalizar.exemplo_salvo"));
    } catch (e) {
      notificarErro(String(e));
    }
  }

  return (
    <div className="space-y-5">
      <p className="text-xs text-[var(--color-muted-foreground)]">{t("personalizar.intro")}</p>

      <Cartao icone={<ClipboardCheck className="h-4 w-4" />} titulo={t("personalizar.codigo_titulo")} descricao={t("personalizar.codigo_desc")}>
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

      <Cartao icone={<RefreshCw className="h-4 w-4" />} titulo={t("personalizar.sync_titulo")} descricao={t("personalizar.sync_desc")}>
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

      <Cartao icone={<Upload className="h-4 w-4" />} titulo={t("personalizar.equip_titulo")} descricao={t("personalizar.equip_desc")}>
        <p className="text-xs font-semibold">{t("personalizar.equip_total", { n: totalProprio })}</p>
        <div className="flex flex-wrap gap-2">
          <button type="button" disabled={ocupado} onClick={() => void importar()} className={botaoSecundario}>
            <Upload className="h-4 w-4" aria-hidden="true" />
            {t("personalizar.equip_importar")}
          </button>
          <button type="button" onClick={() => void baixarExemploCatalogo("json")} className={botaoSecundario}>
            <Download className="h-4 w-4" aria-hidden="true" />
            {t("personalizar.equip_exemplo_json")}
          </button>
          <button type="button" onClick={() => void baixarExemploCatalogo("xlsx")} className={botaoSecundario}>
            <Download className="h-4 w-4" aria-hidden="true" />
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
              <Trash2 className="h-4 w-4" aria-hidden="true" />
              {t("personalizar.equip_remover")}
            </button>
          )}
        </div>
      </Cartao>

      <Cartao icone={<ListChecks className="h-4 w-4" />} titulo={t("personalizar.check_titulo")} descricao={t("personalizar.check_desc")}>
        <button type="button" onClick={() => setEditandoChecklist(true)} className={botaoSecundario}>
          {t("personalizar.check_editar")}
        </button>
      </Cartao>

      <Cartao icone={<FileSpreadsheet className="h-4 w-4" />} titulo={t("personalizar.planilha_titulo")} descricao={t("personalizar.planilha_desc")}>
        <button type="button" onClick={() => void baixarPlanilha()} className={botaoSecundario}>
          <Download className="h-4 w-4" aria-hidden="true" />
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
