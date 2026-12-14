// Dados da obra, com histórico das versões anteriores de cada campo.
import { useState } from "react";
import { History, Pencil } from "lucide-react";
import type { IdiomaApp, Obra } from "../tipos";
import type { NovaObraPayload } from "../api/tauri";
import { formatarDataHora, traduzir } from "../i18n";
import { BotaoIcone, DuplaConfirmacao, Modal, botaoPrimario, campo as classeCampo, cartao, type Pedido } from "./ui";

export function DadosPainel({ obra, idioma, onAtualizarDados }: {
  obra: Obra;
  idioma: IdiomaApp;
  onAtualizarDados: (patch: Partial<NovaObraPayload>) => Promise<void>;
}) {
  const t = (k: string) => traduzir(idioma, k);
  const [editando, setEditando] = useState<{ chave: string; rotulo: string; valor: string; tinha: boolean } | null>(null);
  const [pedido, setPedido] = useState<Pedido | null>(null);

  const d = obra.dados;
  const campos = [
    ["nome", t("campo.nome"), d.nome],
    ["fo", t("campo.fo"), d.fo],
    ["orc", t("campo.orc"), d.orc],
    ["cliente", t("campo.cliente"), d.cliente],
    ["telefone", t("campo.telefone"), d.telefone],
    ["contato", t("campo.contato"), d.contato],
    ["material", t("campo.material"), d.material],
    ["espessura", t("campo.espessura"), d.espessura],
    ["instalacao", t("campo.instalacao"), d.instalacao],
    ["dataVisita", t("campo.data_visita"), d.dataVisita],
    ["tecnico", t("campo.tecnico"), d.tecnico],
    ["morada", t("campo.morada"), d.morada],
    ["pormenores", t("campo.pormenores"), d.pormenores],
  ] as const;

  // Datas no formato do idioma; o valor guardado continua em ISO.
  const mostrar = (valor: string) =>
    /^\d{4}-\d{2}-\d{2}$/.test(valor)
      ? new Intl.DateTimeFormat(idioma, { dateStyle: "short" }).format(new Date(`${valor}T12:00:00`))
      : valor || "—";

  function confirmar() {
    if (!editando) return;
    const { chave, valor, tinha } = editando;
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
              <p className="text-sm break-words">{mostrar(campo.valor)}</p>
            </div>
            <BotaoIcone rotulo={`${t("comum.editar")} ${rotulo}`} icone={Pencil} onClick={() => setEditando({ chave, rotulo, valor: campo.valor, tinha: !!campo.valor })} />
          </div>
          {campo.historico.length > 0 && (
            <details className="mt-1 text-[11px] text-[var(--color-muted-foreground)]">
              <summary className="flex cursor-pointer items-center gap-1 font-semibold">
                <History className="h-3 w-3" aria-hidden="true" />
                {t("retificacao.historico")}
              </summary>
              {campo.historico.map((h) => (
                <p key={`${h.versao}-${h.atualizadoEm}`}>
                  v{h.versao}: {mostrar(h.valor)} ({formatarDataHora(h.atualizadoEm, idioma)})
                </p>
              ))}
            </details>
          )}
        </div>
      ))}
      {editando && (
        <Modal titulo={editando.rotulo} fechar={t("comum.fechar")} onFechar={() => setEditando(null)}>
          <input autoFocus aria-label={editando.rotulo} value={editando.valor} onChange={(e) => setEditando({ ...editando, valor: e.target.value })} onKeyDown={(e) => e.key === "Enter" && confirmar()} className={classeCampo} />
          <button type="button" onClick={confirmar} className={`w-full ${botaoPrimario}`}>
            {t("comum.confirmar")}
          </button>
        </Modal>
      )}
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
