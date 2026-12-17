// Confirmação simples, para desarquivar e restaurar.
import { Modal, botaoPrimario, type Pedido } from "./ui";

export function Confirmar({ pedido, t, onFechar }: { pedido: Pedido | null; t: (k: string) => string; onFechar: () => void }) {
  if (!pedido) return null;
  return (
    <Modal titulo={t("comum.confirmar")} fechar={t("comum.fechar")} onFechar={onFechar}>
      <p className="text-sm">{pedido.pergunta}</p>
      <div className="flex justify-end gap-2">
        <button type="button" onClick={onFechar} className="cursor-pointer rounded-lg border border-[var(--color-border)] px-3.5 py-2 text-xs font-semibold">
          {t("comum.cancelar")}
        </button>
        <button
          type="button"
          autoFocus
          onClick={() => {
            void pedido.agir();
            onFechar();
          }}
          className={botaoPrimario}
        >
          {t("comum.confirmar")}
        </button>
      </div>
    </Modal>
  );
}
