// Dados da obra, com histórico das versões anteriores de cada campo.
import { useState } from "react";
import { History, Pencil } from "lucide-react";
import type { IdiomaApp, Obra } from "../types";
import type { NovaObraPayload } from "../api/tauri";
import { formatarDataHora, traduzir } from "../i18n";
import { limparFo } from "../jobName";
import { nomeDoCampo, useRotuloCodigo } from "../jobLabel";
import { CampoFrentes, CampoMaterial, SeletorEspessura, SeletorTecnico, ajustarFrentes, type ListaTecnicos } from "./jobFields";
import { BotaoIcone, DuplaConfirmacao, Modal, botaoPrimario, campo as classeCampo, cartao, type Pedido } from "./ui";

export function DadosPainel({ obra, idioma, tecnicos, onAtualizarDados }: {
  tecnicos: ListaTecnicos;
  obra: Obra;
  idioma: IdiomaApp;
  onAtualizarDados: (patch: Partial<NovaObraPayload>) => Promise<void>;
}) {
  const t = (k: string) => traduzir(idioma, k);
  const rotuloCodigo = useRotuloCodigo();
  const [editando, setEditando] = useState<{ chave: string; rotulo: string; valor: string; tinha: boolean } | null>(null);
  const [pedido, setPedido] = useState<Pedido | null>(null);

  const d = obra.details;
  const campos = [
    ["name", t("campo.nome"), d.name],
    ["fo", nomeDoCampo(rotuloCodigo, t("campo.codigo")), d.fo],
    ["quote", t("campo.orc"), d.quote],
    ["client", t("campo.cliente"), d.client],
    ["phone", t("campo.telefone"), d.phone],
    ["owner", t("campo.dono_obra"), d.owner],
    ["ownerPhone", t("campo.telefone_dono"), d.ownerPhone ?? { ...d.phone, value: "", history: [] }],
    // Campos que deixaram de ser pedidos só aparecem se já tiverem dado.
    ...(d.contact.value ? [["contact", t("campo.contato"), d.contact] as const] : []),
    ["material", t("campo.material"), d.material],
    ["thickness", t("campo.espessura"), d.thickness],
    ["edges", t("campo.frentes"), d.edges],
    ...(d.installation.value ? [["installation", t("campo.instalacao"), d.installation] as const] : []),
    ["visitDate", t("campo.data_visita"), d.visitDate],
    ["technician", t("campo.tecnico"), d.technician],
    ["address", t("campo.morada"), d.address],
    ["details", t("campo.pormenores"), d.details],
  ] as const;

  // Datas no formato do idioma; o valor guardado continua em ISO.
  const mostrar = (valor: string) =>
    /^\d{4}-\d{2}-\d{2}$/.test(valor)
      ? new Intl.DateTimeFormat(idioma, { dateStyle: "short" }).format(new Date(`${valor}T12:00:00`))
      : valor || "—";

  function confirmar() {
    if (!editando) return;
    const { chave, tinha } = editando;
    const valor = chave === "edges" ? ajustarFrentes(editando.valor) : editando.valor;
    setEditando(null);
    const agir = () => onAtualizarDados({ [chave]: valor });
    if (tinha) setPedido({ pergunta: t("dados.confirmar_editar"), agir });
    else void agir();
  }

  return (
    <div className="grid grid-cols-[repeat(auto-fill,minmax(260px,1fr))] gap-3">
      {campos.map(([chave, rotulo, campo]) => (
        <div key={chave} className={cartao}>
          <div className="flex items-start justify-between gap-2">
            <div className="min-w-0">
              <p className="text-xs font-semibold text-[var(--color-muted-foreground)]">{rotulo}</p>
              <p className="text-sm break-words">{mostrar(campo.value)}</p>
            </div>
            {chave !== "name" && <BotaoIcone rotulo={`${t("comum.editar")} ${rotulo}`} icone={Pencil} onClick={() => setEditando({ chave, rotulo, valor: campo.value, tinha: !!campo.value })} />}
          </div>
          {campo.history.length > 0 && (
            <details className="mt-1 text-[11px] text-[var(--color-muted-foreground)]">
              <summary className="flex cursor-pointer items-center gap-1 font-semibold">
                <History className="h-3 w-3" aria-hidden="true" />
                {t("retificacao.historico")}
              </summary>
              {campo.history.map((h) => (
                <p key={`${h.version}-${h.updatedAt}`}>
                  v{h.version}: {mostrar(h.value)} ({formatarDataHora(h.updatedAt, idioma)})
                </p>
              ))}
            </details>
          )}
        </div>
      ))}
      {editando && (
        <Modal titulo={editando.rotulo} fechar={t("comum.fechar")} onFechar={() => setEditando(null)}>
          <label htmlFor="editar-dado" className="sr-only">{editando.rotulo}</label>
          {editando.chave === "material" ? (
            <CampoMaterial id="editar-dado" valor={editando.valor} onMudar={(valor) => setEditando({ ...editando, valor })} t={t} />
          ) : editando.chave === "thickness" ? (
            <SeletorEspessura id="editar-dado" valor={editando.valor} onMudar={(valor) => setEditando({ ...editando, valor })} />
          ) : editando.chave === "edges" ? (
            <CampoFrentes id="editar-dado" valor={editando.valor} onMudar={(valor) => setEditando({ ...editando, valor })} t={t} />
          ) : editando.chave === "technician" ? (
            <SeletorTecnico id="editar-dado" valor={editando.valor} onMudar={(valor) => setEditando({ ...editando, valor })} tecnicos={tecnicos} t={t} />
          ) : (
            <input
              id="editar-dado"
              autoFocus
              type={editando.chave === "visitDate" ? "date" : editando.chave.toLowerCase().includes("phone") ? "tel" : "text"}
              value={editando.valor}
              onChange={(e) => setEditando({ ...editando, valor: editando.chave === "fo" ? limparFo(e.target.value, rotuloCodigo) : e.target.value })}
              onKeyDown={(e) => e.key === "Enter" && confirmar()}
              className={classeCampo}
            />
          )}
          <button type="button" onClick={confirmar} className={`w-full ${botaoPrimario}`}>
            {t("comum.confirmar")}
          </button>
        </Modal>
      )}
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
