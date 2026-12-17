// Fechar com alterações por salvar pede confirmação.
import { Modal, botaoPrimario, botaoSecundario } from "./ui";

export function Descartar({ aberto, t, onContinuar, onDescartar }: {
  aberto: boolean;
  t: (k: string) => string;
  onContinuar: () => void;
  onDescartar: () => void;
}) {
  if (!aberto) return null;
  return (
    <Modal titulo={t("comum.confirmar")} fechar={t("comum.fechar")} onFechar={onContinuar}>
      <p className="text-sm">{t("comum.descartar_pergunta")}</p>
      <div className="flex justify-end gap-2">
        <button type="button" onClick={onDescartar} className={botaoSecundario}>
          {t("comum.fechar_sem_salvar")}
        </button>
        <button type="button" autoFocus onClick={onContinuar} className={botaoPrimario}>
          {t("comum.continuar_editando")}
        </button>
      </div>
    </Modal>
  );
}
