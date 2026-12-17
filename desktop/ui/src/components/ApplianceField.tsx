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

export interface OpcaoCampoEquipamento {
  id: string;
  titulo: string;
  detalhe: string;
  item: ItemCatalogo;
}

interface Props {
  idioma: IdiomaApp;
  api: ApiCatalogo;
  /** Nome digitado, escolhido na base ou lido na foto. */
  nome: string;
  opcoes?: OpcaoCampoEquipamento[];
  onMudarNome?: (nome: string) => void;
  onEscolherBase?: (item: ItemCatalogo) => void;
  onProcurar: () => void;
  onNomeLido: (nome: string) => void;
  onReconhecido: (item: ItemCatalogo) => void;
  onFotos: (caminhos: string[]) => void;
}

/** Nome editável do equipamento, com sugestões da base, OCR por foto e pesquisa. */
export function CampoEquipamento({
  idioma,
  api,
  nome,
  opcoes = [],
  onMudarNome,
  onEscolherBase,
  onProcurar,
  onNomeLido,
  onReconhecido,
  onFotos,
}: Props) {
  const t = (k: string) => traduzir(idioma, k);
  const [aviso, setAviso] = useState("");
  const [linhas, setLinhas] = useState<string[]>([]);
  const [marcadas, setMarcadas] = useState<number[]>([]);
  const [ocupado, setOcupado] = useState(false);
  const [aberto, setAberto] = useState(false);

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
        <div className="relative min-w-0 flex-1">
          <input
            aria-label={t("equipamentos.nome")}
            placeholder={t("equipamentos.nome")}
            value={nome}
            maxLength={120}
            onFocus={() => setAberto(true)}
            onBlur={() => window.setTimeout(() => setAberto(false), 150)}
            onChange={(e) => {
              setAberto(true);
              if (onMudarNome) onMudarNome(e.target.value);
              else onNomeLido(e.target.value);
            }}
            className={campo}
          />
          {aberto && opcoes.length > 0 && (
            <ul
              role="listbox"
              aria-label={t("equipamentos.nome")}
              className="absolute right-0 left-0 z-30 mt-1 max-h-52 overflow-auto rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] p-1 shadow-lg"
            >
              {opcoes.slice(0, 8).map((o) => (
                <li key={o.id}>
                  <button
                    type="button"
                    onMouseDown={(e) => {
                      e.preventDefault();
                      setAberto(false);
                      onEscolherBase?.(o.item);
                    }}
                    className="flex w-full cursor-pointer items-center justify-between gap-2 rounded-md px-2.5 py-1.5 text-left text-sm hover:bg-[var(--color-surface-muted)]"
                  >
                    <span className="truncate font-semibold">{o.titulo}</span>
                    {o.detalhe && <span className="shrink-0 text-xs text-[var(--color-muted-foreground)]">{o.detalhe}</span>}
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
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
