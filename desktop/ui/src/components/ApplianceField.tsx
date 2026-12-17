import { useState } from "react";
import { ScanText, Search } from "lucide-react";
import type { IdiomaApp, ItemCatalogo, LeituraFoto } from "../types";
import { traduzir } from "../i18n";
import { BotaoIcone, Modal, botaoPrimario, campo } from "./ui";

export interface ApiCatalogo {
  listar: () => Promise<ItemCatalogo[]>;
  /** Devolve null se a pessoa desistir de escolher a foto. */
  lerFoto: () => Promise<LeituraFoto | null>;
  /** Devolve os caminhos escolhidos (vazio se desistir). */
  escolherFotos: () => Promise<string[]>;
  /** Anexa à obra os PDFs escolhidos e devolve quantos entraram. */
  anexarPdf: () => Promise<number>;
}

interface Props {
  idioma: IdiomaApp;
  api: ApiCatalogo;
  /** Nome mostrado: marca e modelo, ou o texto lido na foto. */
  nome: string;
  onProcurar: () => void;
  onNomeLido: (nome: string) => void;
  onReconhecido: (item: ItemCatalogo) => void;
  onFotos: (caminhos: string[]) => void;
}

/** Nome do equipamento (só leitura), com leitura de texto e procura na base. */
export function CampoEquipamento({ idioma, api, nome, onProcurar, onNomeLido, onReconhecido, onFotos }: Props) {
  const t = (k: string) => traduzir(idioma, k);
  const [aviso, setAviso] = useState("");
  const [linhas, setLinhas] = useState<string[]>([]);
  const [marcadas, setMarcadas] = useState<number[]>([]);
  const [ocupado, setOcupado] = useState(false);

  async function tentar(acao: () => Promise<void>) {
    setAviso("");
    setOcupado(true);
    try {
      await acao();
    } catch (e) {
      setAviso(String(e));
    } finally {
      setOcupado(false);
    }
  }

  const lerNome = () =>
    tentar(async () => {
      const leitura = await api.lerFoto();
      if (!leitura) return;
      onFotos([leitura.path]);
      if (leitura.suggestion) onReconhecido(leitura.suggestion);
      const lidas = [...new Set(leitura.text.split("\n").map((l) => l.trim().slice(0, 100)).filter((l) => l.length > 1))].slice(0, 30);
      if (lidas.length === 0) setAviso(t("equipamentos.sem_texto"));
      setMarcadas([]);
      setLinhas(lidas);
    });

  return (
    <div className="space-y-1.5">
      <div className="flex items-center gap-1.5">
        <input aria-label={t("equipamentos.nome")} placeholder={t("equipamentos.nome")} value={nome} disabled className={`${campo} min-w-0 flex-1 disabled:opacity-70`} />
        <BotaoIcone contorno rotulo={t("equipamentos.ler_nome")} icone={ScanText} onClick={() => !ocupado && void lerNome()} />
        <BotaoIcone contorno rotulo={t("catalogo.procurar")} icone={Search} onClick={onProcurar} />
      </div>
      {aviso && <p role="alert" className="text-xs text-[var(--status-err-fg)]">{aviso}</p>}
      {linhas.length > 0 && (
        <Modal titulo={t("equipamentos.escolher_texto")} fechar={t("comum.fechar")} onFechar={() => setLinhas([])}>
          <ul className="max-h-72 overflow-auto">
            {linhas.map((l, i) => (
              <li key={l}>
                <label className="flex cursor-pointer items-center gap-2 rounded px-2 py-1.5 text-sm hover:bg-[var(--color-surface-muted)]">
                  <input type="checkbox" checked={marcadas.includes(i)} onChange={() => setMarcadas((m) => (m.includes(i) ? m.filter((x) => x !== i) : [...m, i]))} />
                  {l}
                </label>
              </li>
            ))}
          </ul>
          <button
            type="button"
            disabled={marcadas.length === 0}
            onClick={() => {
              onNomeLido([...marcadas].sort((a, b) => a - b).map((i) => linhas[i]).join(" ").slice(0, 200));
              setLinhas([]);
            }}
            className={`w-full ${botaoPrimario} disabled:opacity-50`}
          >
            {t("catalogo.usar")}
          </button>
        </Modal>
      )}
    </div>
  );
}
