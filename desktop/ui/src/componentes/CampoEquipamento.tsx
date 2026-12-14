import { useState } from "react";
import { Camera, FileUp } from "lucide-react";
import type { IdiomaApp, ItemCatalogo, LeituraFoto } from "../tipos";
import { traduzir } from "../i18n";

export interface ApiCatalogo {
  sugerir: (consulta: string) => Promise<ItemCatalogo[]>;
  /** Devolve null se a pessoa desistir de escolher a foto. */
  lerFoto: () => Promise<LeituraFoto | null>;
  /** Devolve null se a pessoa desistir de escolher o arquivo. */
  importar: () => Promise<number | null>;
}

interface Props {
  idioma: IdiomaApp;
  api: ApiCatalogo;
  nome: string;
  onNome: (nome: string) => void;
  onEscolhido: (item: ItemCatalogo | null) => void;
  onFoto: (caminho: string) => void;
}

const nomeDe = (i: ItemCatalogo) => `${i.marca} ${i.modelo}`.trim();
const botao = "inline-flex items-center gap-1.5 rounded border border-[var(--color-border)] px-2.5 py-1.5 text-xs font-semibold";

/** Nome do equipamento: texto livre, com sugestões do catálogo e leitura de uma foto. */
export function CampoEquipamento({ idioma, api, nome, onNome, onEscolhido, onFoto }: Props) {
  const t = (k: string) => traduzir(idioma, k);
  const [sugestoes, setSugestoes] = useState<ItemCatalogo[]>([]);
  const [aviso, setAviso] = useState("");
  const [lido, setLido] = useState("");
  const [lendo, setLendo] = useState(false);

  async function digitar(valor: string) {
    onNome(valor);
    onEscolhido(sugestoes.find((s) => nomeDe(s) === valor) ?? null);
    setSugestoes(await api.sugerir(valor).catch(() => []));
  }

  async function lerFoto() {
    setAviso("");
    setLido("");
    setLendo(true);
    try {
      const leitura = await api.lerFoto();
      if (!leitura) return;
      onFoto(leitura.caminho);
      const achado = leitura.sugestao;
      if (!achado) {
        setAviso(t("catalogo.nao_reconhecido"));
        setLido(leitura.texto.slice(0, 300));
      } else if (!nome.trim()) {
        onNome(nomeDe(achado));
        onEscolhido(achado);
      } else {
        // Não apaga o que a pessoa já escreveu.
        setLido(nomeDe(achado));
      }
    } catch (e) {
      setAviso(String(e));
    } finally {
      setLendo(false);
    }
  }

  return (
    <div className="space-y-1.5">
      <input
        aria-label={t("catalogo.nome")}
        placeholder={t("catalogo.nome")}
        list="catalogo-equipamentos"
        value={nome}
        maxLength={200}
        onChange={(e) => void digitar(e.target.value)}
        className="w-full rounded border border-[var(--color-border)] bg-[var(--color-surface)] px-2 py-1.5"
      />
      <datalist id="catalogo-equipamentos">
        {sugestoes.map((s) => (
          <option key={nomeDe(s)} value={nomeDe(s)} />
        ))}
      </datalist>
      <div className="flex flex-wrap gap-1.5">
        <button type="button" disabled={lendo} onClick={() => void lerFoto()} className={botao}>
          <Camera className="h-3.5 w-3.5" />
          {t(lendo ? "catalogo.lendo" : "catalogo.ler_foto")}
        </button>
        <button
          type="button"
          onClick={() =>
            void api.importar().then(
              (n) => n !== null && setAviso(`${t("catalogo.importada")}: ${n}`),
              (e) => setAviso(String(e)),
            )
          }
          className={botao}
        >
          <FileUp className="h-3.5 w-3.5" />
          {t("catalogo.importar")}
        </button>
      </div>
      {aviso && <p role="status" className="text-xs text-[var(--color-muted-foreground)]">{aviso}</p>}
      {lido && (
        <p className="text-xs">
          {t("catalogo.lido")}: <span className="select-all whitespace-pre-line font-mono">{lido}</span>{" "}
          <button type="button" onClick={() => void digitar(lido.split("\n")[0])} className="underline">
            {t("catalogo.usar")}
          </button>
        </p>
      )}
    </div>
  );
}
