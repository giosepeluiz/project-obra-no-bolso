import { useEffect, useState } from "react";
import { IcoBusca, IcoCamera, IcoImagemMais, IcoLerTexto } from "../icons";
import type { IdiomaApp, ItemCatalogo, LeituraFoto } from "../types";
import { traduzir } from "../i18n";
import { LeitorEtiqueta } from "./LabelReader";
import { BotaoIcone, MenuAcao, campo } from "./ui";

export interface ApiCatalogo {
  listar: () => Promise<ItemCatalogo[]>;
  /** Devolve null se a pessoa desistir de escolher a foto. */
  lerFoto: () => Promise<LeituraFoto | null>;
  /** Câmera do computador: lê um quadro e guarda o escolhido. */
  lerQuadro?: (base64: string) => Promise<LeituraFoto>;
  guardarQuadro?: (base64: string) => Promise<string>;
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
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [aviso, setAviso] = useState("");
  const [feito, setFeito] = useState("");
  const [leitor, setLeitor] = useState<LeituraFoto | "camera" | null>(null);
  const [ocupado, setOcupado] = useState(false);
  const [aberto, setAberto] = useState(false);

  async function tentar(acao: () => Promise<void>) {
    setAviso("");
    setFeito("");
    setOcupado(true);
    try {
      await acao();
    } catch (e) {
      setAviso(String(e));
    } finally {
      setOcupado(false);
    }
  }

  // A leitura de texto só existe no Windows; sem câmera ligada, a opção nem aparece.
  const [temCamera, setTemCamera] = useState(false);
  useEffect(() => {
    if (!api.lerQuadro || !api.guardarQuadro || !navigator.userAgent.includes("Windows")) return;
    navigator.mediaDevices?.enumerateDevices?.().then((d) => setTemCamera(d.some((x) => x.kind === "videoinput"))).catch(() => undefined);
  }, []);

  const achou = (item: ItemCatalogo, caminho: string) => {
    if (caminho) onFotos([caminho]);
    onReconhecido(item);
    setLeitor(null);
    setFeito(t("etiqueta.reconhecido", { nome: `${item.brand} ${item.model}`.trim() }));
  };

  const lerNome = () =>
    tentar(async () => {
      const leitura = await api.lerFoto();
      if (!leitura) return;
      if (leitura.match) return achou(leitura.match, leitura.path);
      if (leitura.words.length > 0) return setLeitor(leitura);
      onFotos([leitura.path]);
      setAviso(t("equipamentos.sem_texto"));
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
        {temCamera ? (
          <MenuAcao
            estreito
            paraBaixo
            desabilitado={ocupado}
            rotulo={t("etiqueta.titulo")}
            icone={IcoLerTexto}
            itens={[
              { rotulo: t("etiqueta.usar_camera"), icone: IcoCamera, agir: () => { setAviso(""); setFeito(""); setLeitor("camera"); } },
              { rotulo: t("etiqueta.enviar_foto"), icone: IcoImagemMais, agir: () => void lerNome() },
            ]}
          />
        ) : (
          <BotaoIcone contorno rotulo={t("etiqueta.enviar_foto")} icone={IcoLerTexto} onClick={() => !ocupado && void lerNome()} />
        )}
        <BotaoIcone contorno rotulo={t("catalogo.procurar")} icone={IcoBusca} onClick={onProcurar} />
      </div>
      {aviso && <p role="alert" className="text-xs text-[var(--status-err-fg)]">{aviso}</p>}
      {feito && <p role="status" className="text-xs font-medium text-[var(--status-ok-fg)]">{feito}</p>}
      {leitor && (
        <LeitorEtiqueta
          foto={leitor === "camera" ? undefined : leitor}
          t={t}
          lerQuadro={api.lerQuadro!}
          guardarQuadro={api.guardarQuadro!}
          onAchou={achou}
          onTexto={(texto, caminho) => {
            if (caminho) onFotos([caminho]);
            onNomeLido(texto);
            setLeitor(null);
          }}
          onFechar={() => {
            if (leitor !== "camera") onFotos([leitor.path]);
            setLeitor(null);
          }}
        />
      )}
    </div>
  );
}
