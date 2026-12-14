// Tela de uma obra: cabeçalho com as ações, abas e conteúdo.
import { useEffect, useState } from "react";
import {
  Building2, Camera, CheckCircle2, ClipboardCheck, DoorOpen, FolderOutput, ImagePlus, ListChecks, Plus, StickyNote, Trash2, Upload, Wrench, Pencil, FileText,
} from "lucide-react";
import type {
  CategoriaEquipamento, Conferencia, ContextoFoto, IdiomaApp, ItemChecklist, Resposta,
  ModoEquipamentosPredio, Obra, RespostaCoordenada, TipoNota,
} from "../tipos";
import type { EquipamentoPayload, NotaDesenhoPayload, NovaObraPayload } from "../api/tauri";
import { formatarDataHora, traduzir } from "../i18n";
import { DesenhoCanvas } from "./DesenhoCanvas";
import { GravadorNota } from "./NotaMidia";
import type { ApiCatalogo } from "./CampoEquipamento";
import { ItensObraPainel } from "./ItensObraPainel";
import { Galeria } from "./Galeria";
import { Anexos } from "./Anexos";
import { NotasPainel } from "./NotasPainel";
import { AcessoPainel } from "./AcessoPainel";
import { EquipamentosPainel } from "./EquipamentosPainel";
import { DadosPainel } from "./DadosPainel";
import { Relatorio } from "./Relatorio";
import type { ListaTecnicos } from "./camposObra";
import { Abas, BotaoIcone, DuplaConfirmacao, Interruptor, Modal, Vazio, botaoPrimario, campo, cartao, type Pedido } from "./ui";

type Aba = "fotos" | "acesso" | "notas" | "equipamentos" | "itens" | "conferencia" | "relatorio" | "predio";

interface Props {
  obra: Obra;
  idioma: IdiomaApp;
  categorias: CategoriaEquipamento[];
  usoCategorias: Record<string, number>;
  onEnviarArquivos: (contexto: ContextoFoto, caminhos: string[], mutarAudio: boolean) => Promise<void>;
  onEscolherArquivos: (contexto: ContextoFoto, mutarAudio: boolean) => Promise<void>;
  onLerFotoUrl: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  onLerMiniaturaAnexo: (obraId: string, anexoId: string) => Promise<string>;
  onExportarFotos: (fotoIds: string[], emZip: boolean) => Promise<void>;
  onExportarPastaObra: () => Promise<void>;
  onMoverFotoLixeira: (fotoId: string) => Promise<void>;
  onMoverObraLixeira: () => Promise<void>;
  onConcluirObra: () => Promise<void>;
  onAtualizarDados: (patch: Partial<NovaObraPayload>) => Promise<void>;
  onInterpretarCoordenadas: (entrada: string) => Promise<RespostaCoordenada>;
  onAdicionarNota: (tipo: TipoNota, texto: string, comoAcesso: boolean) => Promise<void>;
  onEditarNota: (notaId: string, texto: string) => Promise<void>;
  onExcluirNota: (notaId: string) => Promise<void>;
  onSalvarEquipamento: (payload: EquipamentoPayload, fotos?: string[]) => Promise<void>;
  catalogo: ApiCatalogo;
  tecnicos: ListaTecnicos;
  onExcluirEquipamento: (eqId: string) => Promise<void>;
  onAbrirGerenciarCategorias: () => void;
  onAtualizarConferencia: (conf: Conferencia) => Promise<void>;
  itensChecklist: ItemChecklist[];
  onResponderItem: (itemId: string, resposta: Resposta) => Promise<void>;
  onGerenciarItens: () => void;
  onFotosEquipamento: (equipamentoId: string) => Promise<void>;
  onAdicionarApartamento: (nome: string) => Promise<void>;
  onAtualizarModoPredio: (modo: ModoEquipamentosPredio) => Promise<void>;
  onSalvarDesenho: (payload: NotaDesenhoPayload) => Promise<void>;
  logoEmpresaUrl?: string | null;
  onLerDesenho: (obraId: string, nomePng: string) => Promise<string>;
  onExportarPdf: (nome: string) => Promise<void>;
  onGravacao: (tipo: "audio" | "video", titulo: string, base64: string, duracaoMs: number) => Promise<void>;
  onLerGravacao: (notaId: string) => Promise<string>;
  onAbrirLink: (url: string) => void;
}

export function ObraDetalhe({
  obra,
  idioma,
  categorias,
  usoCategorias,
  onEnviarArquivos,
  onEscolherArquivos,
  onLerFotoUrl,
  onLerMiniaturaAnexo,
  onExportarFotos,
  onExportarPastaObra,
  onMoverFotoLixeira,
  onMoverObraLixeira,
  onConcluirObra,
  onAtualizarDados,
  onInterpretarCoordenadas,
  onAdicionarNota,
  onEditarNota,
  onExcluirNota,
  onSalvarEquipamento,
  catalogo,
  tecnicos,
  onExcluirEquipamento,
  onAbrirGerenciarCategorias,
  onAtualizarConferencia,
  itensChecklist,
  onResponderItem,
  onGerenciarItens,
  onFotosEquipamento,
  onAdicionarApartamento,
  onAtualizarModoPredio,
  onSalvarDesenho,
  logoEmpresaUrl,
  onLerDesenho,
  onExportarPdf,
  onGravacao,
  onLerGravacao,
  onAbrirLink,
}: Props) {
  const [aba, setAba] = useState<Aba>("fotos");
  const [desenhando, setDesenhando] = useState(false);
  const [editandoDados, setEditandoDados] = useState(false);
  const [gravacao, setGravacao] = useState<{ tipo: "audio" | "video" } | null>(null);
  const [novaCategoria, setNovaCategoria] = useState<string | null>(null);
  const [novoApt, setNovoApt] = useState("");
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);

  useEffect(() => {
    setAba("fotos");
    setDesenhando(false);
    setEditandoDados(false);
    setNovaCategoria(null);
  }, [obra.id]);

  const fotos = obra.fotos.filter((f) => !f.excluidoEm && f.contexto !== "acesso_obra" && f.contexto !== "nota");
  const anexos = obra.anexos.filter((a) => !a.excluidoEm);
  const acoesFoto = { onLerFotoUrl, onExportarFotos, onMoverFotoLixeira };

  const estado =
    obra.estado === "preparada"
      ? { rotulo: t("retificacao.estado_preparada"), bg: "var(--color-accent-warm)", fg: "var(--color-on-accent-warm)" }
      : obra.estado === "concluida"
        ? { rotulo: t("retificacao.estado_concluida"), bg: "var(--status-ok-bg)", fg: "var(--status-ok-fg)" }
        : { rotulo: t("retificacao.estado_em_obra"), bg: "var(--status-info-bg)", fg: "var(--status-info-fg)" };

  const painelItens = (grupos: ("bancada" | "logistica")[]) => (
    <ItensObraPainel
      key={obra.id}
      grupos={grupos}
      obra={obra}
      idioma={idioma}
      itens={itensChecklist}
      onResponder={onResponderItem}
      onGerenciar={onGerenciarItens}
      onSalvarModelo={(eq, modelo) =>
        onSalvarEquipamento({
          obraId: obra.id,
          equipamentoId: eq.id,
          categoria: eq.categoria,
          rotulo: eq.rotulo,
          marca: eq.marca,
          modelo,
          referencia: eq.referencia,
          instalacao: eq.instalacao,
          origemFornecido: eq.origem === "fornecido",
          medidaCorte: eq.medidaCorte,
          observacao: eq.observacao,
        })
      }
      onFotos={onFotosEquipamento}
      onLerFotoUrl={onLerFotoUrl}
    />
  );

  const conferencias: [keyof Omit<Conferencia, "atualizadoEm">, string][] = [
    ["regua", t("conferencia.regua")],
    ["centros", t("conferencia.centros")],
    ["rtForra", t("conferencia.rt_forra")],
    ["equipamentos", t("conferencia.equipamentos")],
    ["acesso", t("conferencia.acesso")],
    ["solicitar", t("conferencia.solicitar")],
  ];

  const principal =
    aba === "fotos"
      ? { rotulo: t("retificacao.enviar_arquivos_pc"), icone: ImagePlus, agir: () => void onEscolherArquivos("obra", false) }
      : aba === "equipamentos"
        ? { rotulo: t("equipamentos.novo"), icone: Plus, agir: () => setNovaCategoria("") }
        : undefined;

  return (
    <div className="relative flex h-full min-h-0 flex-col">
      <header className="flex flex-wrap items-center justify-between gap-2 border-b border-[var(--color-border)] bg-[var(--color-surface)] px-5 py-3">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="truncate text-xl font-bold">{obra.dados.nome.valor}</h1>
            <span className="rounded-md px-2 py-0.5 text-xs font-bold" style={{ backgroundColor: estado.bg, color: estado.fg }}>
              {estado.rotulo}
            </span>
          </div>
          <p className="text-xs text-[var(--color-muted-foreground)]">
            {obra.dados.fo.valor ? `FO ${obra.dados.fo.valor.replace(/^FO\s*/i, "")} · ` : ""}
            {t("comum.atualizado_em")}: {formatarDataHora(obra.atualizadoEm, idioma)}
          </p>
        </div>
        <div className="flex items-center gap-1">
          {principal && (
            <button type="button" onClick={principal.agir} className={`mr-1 ${botaoPrimario}`}>
              <principal.icone className="h-4 w-4" aria-hidden="true" />
              {principal.rotulo}
            </button>
          )}
          <BotaoIcone rotulo={t("dados.editar")} icone={Pencil} onClick={() => setEditandoDados(true)} />
          <BotaoIcone rotulo={t("retificacao.exportar_pasta_pc")} icone={FolderOutput} onClick={() => void onExportarPastaObra()} />
          {obra.estado !== "concluida" && <BotaoIcone rotulo={t("retificacao.concluir")} icone={CheckCircle2} onClick={() => void onConcluirObra()} />}
          <BotaoIcone rotulo={t("retificacao.mover_lixeira")} icone={Trash2} perigo onClick={() => setPedido({ pergunta: t("retificacao.confirmar_lixeira"), agir: onMoverObraLixeira })} />
        </div>
      </header>

      <Abas
        nome={obra.dados.nome.valor}
        ativo={aba}
        onIr={(id) => setAba(id as Aba)}
        itens={[
          { id: "fotos", rotulo: t("aba.fotos"), icone: Camera, selo: fotos.length },
          { id: "acesso", rotulo: t("aba.acesso_obra"), icone: DoorOpen },
          { id: "notas", rotulo: t("notas.titulo"), icone: StickyNote },
          { id: "equipamentos", rotulo: t("equipamentos.titulo"), icone: Wrench },
          { id: "itens", rotulo: t("aba.itens"), icone: ClipboardCheck },
          { id: "conferencia", rotulo: t("aba.conferencia"), icone: ListChecks },
          { id: "relatorio", rotulo: t("aba.relatorio"), icone: FileText },
          ...(obra.tipo === "predio" ? [{ id: "predio", rotulo: t("aba.predio"), icone: Building2 }] : []),
        ]}
      />

      <div
        className="flex min-h-0 flex-1 flex-col gap-4 overflow-y-auto p-5"
        onDragOver={(e) => e.preventDefault()}
        onDrop={(e) => {
          e.preventDefault();
          const caminhos = Array.from(e.dataTransfer.files)
            .map((f) => (f as File & { path?: string }).path)
            .filter((p): p is string => Boolean(p));
          if (aba === "fotos" && caminhos.length > 0) void onEnviarArquivos("obra", caminhos, false);
        }}
      >
        <GravadorNota key={`gravador-${obra.id}`} idioma={idioma} pedido={gravacao} onPedidoAtendido={() => setGravacao(null)} onGravado={(tipo, base64, ms) => onGravacao(tipo, "", base64, ms)} />

        {aba === "fotos" && (
          <>
            {fotos.length === 0 ? (
              <Vazio icone={Camera} texto={t("fotos.vazio")} />
            ) : (
              <Galeria obra={obra} fotos={fotos} idioma={idioma} {...acoesFoto} />
            )}
            <p className="flex items-center justify-center gap-1.5 text-xs text-[var(--color-muted-foreground)]">
              <Upload className="h-3.5 w-3.5" aria-hidden="true" />
              {t("fotos.enviar_ou_arrastar")}
            </p>
            <Anexos obraId={obra.id} anexos={anexos} idioma={idioma} ler={onLerMiniaturaAnexo} />
          </>
        )}

        {aba === "acesso" && (
          <AcessoPainel
            key={obra.id}
            obra={obra}
            idioma={idioma}
            {...acoesFoto}
            logistica={painelItens(["logistica"])}
            onAtualizarDados={onAtualizarDados}
            onInterpretarCoordenadas={onInterpretarCoordenadas}
            onAbrirLink={onAbrirLink}
            onAdicionarNota={onAdicionarNota}
            onFoto={() => void onEscolherArquivos("acesso_obra", false)}
            onVideo={(mutar) => void onEscolherArquivos("acesso_obra", mutar)}
          />
        )}

        {aba === "notas" && (
          <NotasPainel
            key={obra.id}
            obra={obra}
            idioma={idioma}
            {...acoesFoto}
            onAdicionarNota={onAdicionarNota}
            onEditarNota={onEditarNota}
            onExcluirNota={onExcluirNota}
            onLerGravacao={onLerGravacao}
            onDesenhar={() => setDesenhando(true)}
            onGravar={(tipo) => setGravacao({ tipo })}
            onFoto={() => void onEscolherArquivos("nota", false)}
          />
        )}

        {aba === "equipamentos" && (
          <EquipamentosPainel
            key={obra.id}
            obra={obra}
            idioma={idioma}
            categorias={categorias}
            usoCategorias={usoCategorias}
            nova={novaCategoria}
            onNova={setNovaCategoria}
            onSalvarEquipamento={onSalvarEquipamento}
            onLerMiniaturaAnexo={onLerMiniaturaAnexo}
            catalogo={catalogo}
            onExcluirEquipamento={onExcluirEquipamento}
            onAbrirGerenciarCategorias={onAbrirGerenciarCategorias}
          />
        )}

        {aba === "itens" && painelItens(["bancada", "logistica"])}

        {aba === "conferencia" && (
          <section className={`${cartao} space-y-1`}>
            <h2 className="text-base font-bold">{t("conferencia.titulo")}</h2>
            {conferencias.map(([chave, rotulo]) => (
              <Interruptor
                key={chave}
                rotulo={rotulo}
                ligado={obra.conferencia[chave] === "sim"}
                onMudar={(v) => void onAtualizarConferencia({ ...obra.conferencia, [chave]: v ? "sim" : "falta" })}
              />
            ))}
          </section>
        )}

        {aba === "relatorio" && (
          <Relatorio key={obra.id} obra={obra} idioma={idioma} categorias={categorias} itens={itensChecklist} logoEmpresaUrl={logoEmpresaUrl} onLerFotoUrl={onLerFotoUrl} onLerDesenho={onLerDesenho} onExportarPdf={onExportarPdf} />
        )}

        {aba === "predio" && obra.predio && (
          <section className={`${cartao} space-y-3`}>
            <Interruptor
              rotulo={t("predio.por_apartamento")}
              ligado={obra.predio.equipamentosNo === "apartamento"}
              onMudar={(v) => void onAtualizarModoPredio(v ? "apartamento" : "predio")}
            />
            <div className="flex gap-2">
              <input aria-label={t("predio.adicionar_apartamento")} placeholder={t("predio.apartamento_placeholder")} value={novoApt} onChange={(e) => setNovoApt(e.target.value)} className={campo} />
              <button
                type="button"
                disabled={!novoApt.trim()}
                onClick={async () => {
                  await onAdicionarApartamento(novoApt);
                  setNovoApt("");
                }}
                className={botaoPrimario}
              >
                {t("comum.adicionar")}
              </button>
            </div>
            <ul className="divide-y divide-[var(--color-border)]">
              {obra.predio.apartamentos.filter((a) => !a.excluidoEm).map((a) => (
                <li key={a.id} className="flex items-center justify-between py-2 text-sm">
                  <span className="font-semibold">{a.nome}</span>
                  <span className="text-xs text-[var(--color-muted-foreground)]">{formatarDataHora(a.criadoEm, idioma)}</span>
                </li>
              ))}
            </ul>
          </section>
        )}
      </div>

      {editandoDados && (
        <Modal largo titulo={t("dados.editar")} fechar={t("comum.fechar")} onFechar={() => setEditandoDados(false)}>
          <DadosPainel key={obra.id} obra={obra} idioma={idioma} tecnicos={tecnicos} onAtualizarDados={onAtualizarDados} />
        </Modal>
      )}

      {desenhando && (
        <Modal largo titulo={t("notas.tipo_desenho")} fechar={t("comum.fechar")} onFechar={() => setDesenhando(false)}>
          <DesenhoCanvas
            obraId={obra.id}
            idioma={idioma}
            fotos={fotos}
            carregarFotoUrl={onLerFotoUrl}
            onSalvarDesenho={async (p) => {
              await onSalvarDesenho(p);
              setDesenhando(false);
            }}
          />
        </Modal>
      )}
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
