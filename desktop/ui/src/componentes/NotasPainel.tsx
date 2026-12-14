// Notas da obra em blocos, com o menu "Adicionar nota".
import { useEffect, useState } from "react";
import { Check, Copy, Image, Mic, PenLine, Pencil, Plus, StickyNote, Trash2, Type, Video } from "lucide-react";
import type { IdiomaApp, Nota, Obra, TipoNota } from "../tipos";
import { formatarDataHora, traduzir } from "../i18n";
import { Galeria, type AcoesFoto } from "./Galeria";
import { TocadorNota } from "./NotaMidia";
import { BotaoIcone, DuplaConfirmacao, MenuAcao, Modal, Vazio, botaoPrimario, campo, type Pedido } from "./ui";

interface Props extends AcoesFoto {
  obra: Obra;
  idioma: IdiomaApp;
  onAdicionarNota: (tipo: TipoNota, texto: string, comoAcesso: boolean) => Promise<void>;
  onEditarNota: (notaId: string, texto: string) => Promise<void>;
  onExcluirNota: (notaId: string) => Promise<void>;
  onLerGravacao: (notaId: string) => Promise<string>;
  onDesenhar: () => void;
  onGravar: (tipo: "audio" | "video") => void;
  onFoto: () => void;
}

export function NotasPainel(props: Props) {
  const { obra, idioma } = props;
  const t = (k: string) => traduzir(idioma, k);
  const [escrevendo, setEscrevendo] = useState(false);
  const [tipo, setTipo] = useState<TipoNota>("nota");
  const [texto, setTexto] = useState("");
  const [editando, setEditando] = useState<{ id: string; texto: string } | null>(null);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [copiado, setCopiado] = useState(false);

  const notas = obra.notas.filter((n) => !n.excluidoEm);
  const fotos = obra.fotos.filter((f) => !f.excluidoEm && f.contexto === "nota");

  useEffect(() => {
    if (!copiado) return;
    const id = window.setTimeout(() => setCopiado(false), 2000);
    return () => window.clearTimeout(id);
  }, [copiado]);

  const copiar = async () => {
    const tudo = notas
      .filter((n) => n.texto)
      .map((n) => (n.origem === "acesso_obra" ? `[${t("notas.ponteiro_acesso")}] ${n.texto}` : n.texto))
      .join("\n");
    await navigator.clipboard?.writeText(tudo).catch(() => undefined);
    setCopiado(true);
  };

  const selo = "rounded px-1.5 py-0.5";
  const bloco = (n: Nota) => (
    <li key={n.id} className="flex flex-col gap-2 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-3">
      {(n.origem === "acesso_obra" || n.tipo === "alerta" || n.tipo === "solicitar_cliente") && (
        <div className="flex flex-wrap gap-1.5 text-[11px] font-bold">
          {n.origem === "acesso_obra" && <span className={`${selo} bg-[var(--status-info-bg)] text-[var(--status-info-fg)]`}>{t("notas.ponteiro_acesso")}</span>}
          {n.tipo === "alerta" && <span className={`${selo} bg-[var(--status-err-bg)] text-[var(--status-err-fg)]`}>{t("notas.tipo_alerta")}</span>}
          {n.tipo === "solicitar_cliente" && <span className={`${selo} bg-[var(--status-warn-bg)] text-[var(--status-warn-fg)]`}>{t("notas.tipo_solicitar")}</span>}
        </div>
      )}
      <p className="text-sm break-words whitespace-pre-wrap">
        {n.texto || (n.midia ? t(`notas.gravacao_${n.tipo}`) : n.tipo === "desenho" ? t("notas.tipo_desenho") : "")}
      </p>
      {n.midia && (n.tipo === "audio" || n.tipo === "video") && (
        <TocadorNota idioma={idioma} tipo={n.tipo} carregar={() => props.onLerGravacao(n.id)} />
      )}
      <div className="mt-auto flex items-center justify-between gap-1">
        <span className="text-[11px] text-[var(--color-muted-foreground)]">{formatarDataHora(n.criadaEm, idioma)}</span>
        <div className="flex">
          <BotaoIcone rotulo={t("comum.editar")} icone={Pencil} onClick={() => setEditando({ id: n.id, texto: n.texto })} />
          <BotaoIcone
            rotulo={t("comum.excluir")}
            icone={Trash2}
            perigo
            onClick={() => setPedido({ pergunta: t("notas.confirmar_excluir"), agir: () => props.onExcluirNota(n.id) })}
          />
        </div>
      </div>
    </li>
  );

  return (
    <div className="flex flex-1 flex-col gap-4">
      <div className="flex justify-end gap-2">
        {notas.length > 0 && <BotaoIcone rotulo={t("notas.copiar_todas")} icone={copiado ? Check : Copy} onClick={() => void copiar()} />}
        <MenuAcao
          rotulo={t("notas.adicionar_botao")}
          icone={Plus}
          itens={[
            { rotulo: t("notas.menu_texto"), icone: Type, agir: () => setEscrevendo(true) },
            { rotulo: t("notas.tipo_desenho"), icone: PenLine, agir: props.onDesenhar },
            { rotulo: t("notas.gravar_audio"), icone: Mic, agir: () => props.onGravar("audio") },
            { rotulo: t("notas.gravar_video"), icone: Video, agir: () => props.onGravar("video") },
            { rotulo: t("notas.menu_foto"), icone: Image, agir: props.onFoto },
          ]}
        />
      </div>
      {notas.length === 0 && fotos.length === 0 ? (
        <Vazio icone={StickyNote} texto={t("notas.vazio")} />
      ) : (
        <>
          <ul className="grid grid-cols-[repeat(auto-fill,minmax(240px,1fr))] gap-3">{notas.map(bloco)}</ul>
          <Galeria obra={obra} fotos={fotos} idioma={idioma} onLerFotoUrl={props.onLerFotoUrl} onExportarFotos={props.onExportarFotos} onMoverFotoLixeira={props.onMoverFotoLixeira} />
        </>
      )}


      {escrevendo && (
        <Modal titulo={t("notas.menu_texto")} fechar={t("comum.fechar")} onFechar={() => setEscrevendo(false)}>
          <select aria-label={t("notas.titulo")} value={tipo} onChange={(e) => setTipo(e.target.value as TipoNota)} className={campo}>
            <option value="nota">{t("notas.tipo_nota")}</option>
            <option value="solicitar_cliente">{t("notas.tipo_solicitar")}</option>
            <option value="alerta">{t("notas.tipo_alerta")}</option>
          </select>
          <textarea autoFocus rows={5} maxLength={5000} aria-label={t("notas.placeholder")} placeholder={t("notas.placeholder")} value={texto} onChange={(e) => setTexto(e.target.value)} className={campo} />
          <button
            type="button"
            disabled={!texto.trim()}
            onClick={async () => {
              await props.onAdicionarNota(tipo, texto, false);
              setTexto("");
              setEscrevendo(false);
            }}
            className={`w-full ${botaoPrimario}`}
          >
            {t("comum.adicionar")}
          </button>
        </Modal>
      )}

      {editando && (
        <Modal titulo={t("comum.editar")} fechar={t("comum.fechar")} onFechar={() => setEditando(null)}>
          <textarea autoFocus rows={5} maxLength={5000} aria-label={t("comum.editar")} value={editando.texto} onChange={(e) => setEditando({ ...editando, texto: e.target.value })} className={campo} />
          <button
            type="button"
            onClick={() => {
              const { id, texto: novo } = editando;
              setEditando(null);
              setPedido({ pergunta: t("notas.confirmar_editar"), agir: () => props.onEditarNota(id, novo) });
            }}
            className={`w-full ${botaoPrimario}`}
          >
            {t("comum.confirmar")}
          </button>
        </Modal>
      )}
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
