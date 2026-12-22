// Nota desenhada na janela inteira: continua um desenho salvo, com pincéis, cores, régua e folhas.
import { useCallback, useEffect, useRef, useState } from "react";
import {
  IcoAquarela, IcoBorracha, IcoCaneta, IcoElipse, IcoFolhaBranca, IcoFolhaIsometrica, IcoFolhaPautada, IcoFolhaPontilhada,
  IcoFormas, IcoGiz, IcoGrade, IcoImagem, IcoLapis, IcoLinha, IcoLixo, IcoMarcador, IcoMarcaTexto, IcoPincel, IcoRetangulo,
  IcoSeta, IcoSpray, IcoTexto, IcoTinteiro, type Icone,
} from "../icons";
import type { Foto, IdiomaApp, Nota } from "../types";
import type { NotaDesenhoPayload } from "../api/tauri";
import { traduzir } from "../i18n";
import {
  ESPESSURA_MAX, FOLHAS, FORMAS, PINCEIS, deBase64, encaixar, escreverDesenho, guardarNoPng, lerDesenho as lerTracos, lerDoPng, paraBase64,
  type Desenho, type Ferramenta, type Folha, type Item,
} from "../data/drawing";
import { LETRA, pintarFolha, pintarFundo, pintarItem, tamanhoTexto } from "./drawingPaint";
import { Bolinha, EditorCheio, GradeOpcoes, Paleta } from "./FloatingTools";
import { BotaoIcone, DuplaConfirmacao, type Pedido } from "./ui";

const ICONES: Record<Ferramenta, Icone> = {
  lapis: IcoLapis, caneta: IcoCaneta, tinteiro: IcoTinteiro, pincel: IcoPincel, aquarela: IcoAquarela, canetao: IcoMarcador, marca_texto: IcoMarcaTexto,
  giz: IcoGiz, spray: IcoSpray, borracha: IcoBorracha, texto: IcoTexto, linha: IcoLinha, seta: IcoSeta, retangulo: IcoRetangulo, elipse: IcoElipse,
};
const ICONES_FOLHA: Record<Folha, Icone> = { branca: IcoFolhaBranca, quadriculada: IcoGrade, pautada: IcoFolhaPautada, pontilhada: IcoFolhaPontilhada, isometrica: IcoFolhaIsometrica };
/** Sem uma tela 2D (só nos testes), guarda-se um PNG de um ponto. */
const PNG_VAZIO = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";

const abrirImagem = (base64: string) =>
  new Promise<HTMLImageElement | null>((ok) => {
    const img = new Image();
    img.onload = () => ok(img);
    img.onerror = () => ok(null);
    img.src = base64.startsWith("data:") ? base64 : `data:image/png;base64,${base64}`;
  });

const chaveDoRascunho = (obraId: string, notaId?: string) => `obra.rascunho.desenho:${obraId}:${notaId ?? "novo"}`;
export const esquecerRascunhoDesenho = (obraId: string, notaId?: string) => globalThis.localStorage?.removeItem(chaveDoRascunho(obraId, notaId));

interface Props {
  obraId: string;
  idioma: IdiomaApp;
  fotos: Foto[];
  notaInicial?: Nota | null;
  lerDesenho?: (obraId: string, nomePng: string) => Promise<string>;
  carregarFotoUrl: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  onSalvarDesenho: (payload: NotaDesenhoPayload) => Promise<void>;
  /** Avisa se há desenho ainda não guardado. */
  onAlterado?: (alterado: boolean) => void;
  onFechar: () => void;
}

export function DesenhoCanvas({ obraId, idioma, fotos, notaInicial, lerDesenho, carregarFotoUrl, onSalvarDesenho, onAlterado, onFechar }: Props) {
  const t = (k: string) => traduzir(idioma, k);
  const chaveRascunho = chaveDoRascunho(obraId, notaInicial?.id);
  const palco = useRef<HTMLDivElement>(null);
  const tela = useRef<HTMLCanvasElement>(null);
  // Tudo o que já foi desenhado, na resolução final: o traço novo pinta-se por cima, sem refazer o resto.
  const camada = useRef<HTMLCanvasElement | null>(null);
  const imagens = useRef<{ base: HTMLImageElement | null; fundo: HTMLImageElement | null }>({ base: null, fundo: null });
  const vista = useRef({ z: 1, x: 0, y: 0 });
  const atual = useRef<Item | null>(null);
  const gesto = useRef<{ mover?: { x: number; y: number }; v: number; em: number } | null>(null);
  const [desenho, setDesenho] = useState<Desenho | null>(null);
  const [passado, setPassado] = useState<Desenho[]>([]);
  const [futuro, setFuturo] = useState<Desenho[]>([]);
  const [titulo, setTitulo] = useState(notaInicial?.text ?? "");
  const [ferramenta, setFerramenta] = useState<Ferramenta>("caneta");
  const [cor, setCor] = useState("#15191E");
  const [espessuras, setEspessuras] = useState<Partial<Record<Ferramenta, number>>>({});
  const [desenhando, setDesenhando] = useState(false);
  const [escrita, setEscrita] = useState<{ x: number; y: number; texto: string } | null>(null);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [recuperado, setRecuperado] = useState(false);
  const [falhou, setFalhou] = useState(false);
  const [salvando, setSalvando] = useState(false);
  const espessura = espessuras[ferramenta] ?? 4;
  const alterado = passado.length > 0 || titulo !== (notaInicial?.text ?? "") || recuperado;
  useEffect(() => onAlterado?.(alterado), [alterado]);

  const medir = () => ({ larg: palco.current?.clientWidth || 1200, alt: palco.current?.clientHeight || 700 });

  const mostrar = useCallback(() => {
    const c = tela.current;
    const ctx = c?.getContext("2d");
    if (!c || !ctx || !desenho) return;
    const dpr = window.devicePixelRatio || 1;
    const { larg, alt } = medir();
    if (c.width !== Math.round(larg * dpr) || c.height !== Math.round(alt * dpr)) {
      c.width = Math.round(larg * dpr);
      c.height = Math.round(alt * dpr);
    }
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.clearRect(0, 0, c.width, c.height);
    const { z, x, y } = vista.current;
    ctx.setTransform(z * dpr, 0, 0, z * dpr, x * dpr, y * dpr);
    pintarFolha(ctx, desenho.folha, desenho.w, desenho.h);
    ctx.save();
    ctx.beginPath();
    ctx.rect(0, 0, desenho.w, desenho.h);
    ctx.clip();
    if (imagens.current.fundo) pintarFundo(ctx, imagens.current.fundo, desenho.w, desenho.h);
    if (camada.current) ctx.drawImage(camada.current, 0, 0, desenho.w, desenho.h);
    if (atual.current && atual.current.f !== "borracha") pintarItem(ctx, atual.current, desenho.w);
    ctx.restore();
  }, [desenho]);

  const refazerCamada = useCallback(() => {
    if (!desenho) return;
    const esc = Math.min(2, 2600 / Math.max(desenho.w, desenho.h));
    const c = document.createElement("canvas");
    c.width = Math.round(desenho.w * esc);
    c.height = Math.round(desenho.h * esc);
    const ctx = c.getContext("2d");
    if (!ctx) return;
    ctx.scale(c.width / desenho.w, c.height / desenho.h);
    if (desenho.base && imagens.current.base) ctx.drawImage(imagens.current.base, 0, 0, desenho.w, desenho.h);
    for (const i of desenho.itens) pintarItem(ctx, i, desenho.w);
    camada.current = c;
  }, [desenho]);

  const ajustar = useCallback(() => {
    if (!desenho) return;
    const { larg, alt } = medir();
    vista.current = encaixar(desenho.w, desenho.h, larg, alt);
  }, [desenho?.w, desenho?.h]);

  // Abre: o rascunho que ficou por salvar, os traços guardados no PNG, a imagem antiga ou uma folha nova.
  useEffect(() => {
    let vivo = true;
    void (async () => {
      const { larg, alt } = medir();
      let d: Desenho = { v: 1, w: larg, h: alt, folha: "quadriculada", itens: [] };
      const png = notaInicial?.drawing?.png;
      if (png && lerDesenho) {
        const url = await lerDesenho(obraId, png).catch(() => "");
        if (!url) {
          // Sem o arquivo não se abre em branco: salvar assim apagava o desenho.
          if (vivo) setFalhou(true);
          return;
        }
        const guardado = lerDoPng(deBase64(url));
        if (guardado) d = guardado;
        else {
          const img = await abrirImagem(url);
          const z = img && img.naturalWidth > 1400 ? 2 : 1;
          d = { v: 1, w: (img?.naturalWidth || 860) / z, h: (img?.naturalHeight || 440) / z, folha: "branca", base: url.slice(url.indexOf(",") + 1), itens: [] };
        }
      }
      const rascunho = lerTracos(globalThis.localStorage?.getItem(chaveRascunho) ?? "");
      if (rascunho) d = { ...rascunho, base: rascunho.base ?? (rascunho.itens.length ? d.base : undefined), fundo: rascunho.fundo ?? d.fundo };
      imagens.current = { base: d.base ? await abrirImagem(d.base) : null, fundo: d.fundo ? await abrirImagem(`data:image/jpeg;base64,${d.fundo}`) : null };
      if (!vivo) return;
      setRecuperado(Boolean(rascunho));
      setDesenho(d);
    })();
    return () => {
      vivo = false;
    };
  }, [obraId, notaInicial?.id]);

  useEffect(ajustar, [ajustar]);
  useEffect(() => {
    refazerCamada();
    mostrar();
  }, [refazerCamada, mostrar]);
  useEffect(() => {
    if (!palco.current || typeof ResizeObserver === "undefined") return;
    const o = new ResizeObserver(() => {
      ajustar();
      mostrar();
    });
    o.observe(palco.current);
    return () => o.disconnect();
  }, [ajustar, mostrar]);

  // Se o programa fechar a meio, o desenho volta ao abrir de novo.
  useEffect(() => {
    if (!desenho || passado.length === 0) return;
    const id = window.setTimeout(() => {
      try {
        localStorage.setItem(chaveRascunho, escreverDesenho(desenho));
      } catch {
        try {
          localStorage.setItem(chaveRascunho, escreverDesenho({ ...desenho, base: undefined, fundo: undefined }));
        } catch {
          // Sem espaço: fica só na tela até salvar.
        }
      }
    }, 600);
    return () => window.clearTimeout(id);
  }, [desenho, passado.length]);

  const mudar = (novo: Desenho) => {
    if (!desenho) return;
    setPassado((p) => [...p, desenho].slice(-200));
    setFuturo([]);
    setDesenho(novo);
  };
  const desfazer = () => {
    const ultimo = passado[passado.length - 1];
    if (!ultimo || !desenho) return;
    setPassado(passado.slice(0, -1));
    setFuturo([desenho, ...futuro]);
    setDesenho(ultimo);
  };
  const refazer = () => {
    if (!futuro[0] || !desenho) return;
    setPassado([...passado, desenho]);
    setFuturo(futuro.slice(1));
    setDesenho(futuro[0]);
  };

  useEffect(() => {
    const tecla = (e: KeyboardEvent) => {
      if ((e.target as HTMLElement | null)?.tagName === "INPUT") return;
      const k = e.key.toLowerCase();
      if ((e.ctrlKey || e.metaKey) && (k === "y" || (k === "z" && e.shiftKey))) refazer();
      else if ((e.ctrlKey || e.metaKey) && k === "z") desfazer();
      else return;
      e.preventDefault();
    };
    window.addEventListener("keydown", tecla);
    return () => window.removeEventListener("keydown", tecla);
  });

  // Roda move a folha; com Ctrl, aproxima no lugar do mouse. O ouvinte não é passivo para a janela não dar zoom.
  useEffect(() => {
    const el = palco.current;
    if (!el) return;
    const roda = (e: WheelEvent) => {
      e.preventDefault();
      const v = vista.current;
      if (e.ctrlKey) {
        const r = el.getBoundingClientRect();
        const z = Math.min(8, Math.max(0.2, v.z * Math.exp(-e.deltaY / 400)));
        const [mx, my] = [e.clientX - r.left, e.clientY - r.top];
        vista.current = { z, x: mx - ((mx - v.x) * z) / v.z, y: my - ((my - v.y) * z) / v.z };
      } else vista.current = { ...v, x: v.x - e.deltaX, y: v.y - e.deltaY };
      mostrar();
    };
    el.addEventListener("wheel", roda, { passive: false });
    return () => el.removeEventListener("wheel", roda);
  }, [mostrar]);

  const naFolha = (e: { clientX: number; clientY: number }) => {
    const r = palco.current!.getBoundingClientRect();
    const v = vista.current;
    return { x: (e.clientX - r.left - v.x) / v.z, y: (e.clientY - r.top - v.y) / v.z };
  };
  /** Caneta de verdade dá a pressão; com o mouse, o traço rápido sai mais fino. */
  const pressao = (e: PointerEvent, dist: number) => {
    if (e.pointerType === "pen" && e.pressure > 0) return e.pressure;
    const g = gesto.current;
    if (!g || (ferramenta !== "pincel" && ferramenta !== "tinteiro")) return 0.5;
    const ms = Math.max(1, e.timeStamp - g.em);
    g.em = e.timeStamp;
    g.v = g.v * 0.75 + Math.min(0.9, Math.max(0.15, 0.85 - (dist / ms) * 0.35)) * 0.25;
    return g.v;
  };

  function aoBaixar(e: React.PointerEvent<HTMLDivElement>) {
    if (!desenho || e.target !== tela.current) return;
    if (e.button === 1) {
      e.preventDefault();
      e.currentTarget.setPointerCapture(e.pointerId);
      gesto.current = { mover: { x: e.clientX, y: e.clientY }, v: 0.5, em: 0 };
      return;
    }
    // Botão 5 é a borracha na ponta de trás da caneta.
    if (e.button !== 0 && e.button !== 5) return;
    const p = naFolha(e);
    if (ferramenta === "texto" && e.button === 0) {
      e.preventDefault();
      gravarTexto();
      setEscrita({ ...p, texto: "" });
      return;
    }
    e.currentTarget.setPointerCapture(e.pointerId);
    gesto.current = { v: 0.5, em: e.timeStamp };
    const f = e.button === 5 ? "borracha" : ferramenta;
    atual.current = { f, c: cor, e: espessuras[f] ?? 4, p: [p.x, p.y, pressao(e.nativeEvent, 0)] };
    setDesenhando(true);
    pintarAtual();
  }

  function pintarAtual() {
    const i = atual.current;
    const ctx = i?.f === "borracha" ? camada.current?.getContext("2d") : null;
    // A borracha age logo na camada; repetir o mesmo caminho não muda nada.
    if (i && ctx && desenho) pintarItem(ctx, i, desenho.w);
    mostrar();
  }

  function aoMover(e: React.PointerEvent<HTMLDivElement>) {
    const g = gesto.current;
    if (g?.mover) {
      vista.current = { ...vista.current, x: vista.current.x + e.clientX - g.mover.x, y: vista.current.y + e.clientY - g.mover.y };
      g.mover = { x: e.clientX, y: e.clientY };
      mostrar();
      return;
    }
    const i = atual.current;
    if (!i) return;
    if ((FORMAS as readonly string[]).includes(i.f)) {
      const p = naFolha(e);
      let [x, y] = [p.x, p.y];
      if (e.shiftKey) {
        // Com Shift: linha a direito (de 15 em 15 graus), quadrado e círculo certos.
        const [dx, dy] = [x - i.p[0], y - i.p[1]];
        if (i.f === "linha" || i.f === "seta") {
          const a = Math.round(Math.atan2(dy, dx) / (Math.PI / 12)) * (Math.PI / 12);
          const d = Math.hypot(dx, dy);
          [x, y] = [i.p[0] + Math.cos(a) * d, i.p[1] + Math.sin(a) * d];
        } else {
          const d = Math.max(Math.abs(dx), Math.abs(dy));
          [x, y] = [i.p[0] + Math.sign(dx || 1) * d, i.p[1] + Math.sign(dy || 1) * d];
        }
      }
      i.p = [...i.p.slice(0, 3), x, y, 0.5];
    } else {
      const eventos = e.nativeEvent.getCoalescedEvents?.() ?? [];
      for (const c of eventos.length ? eventos : [e.nativeEvent]) {
        const p = naFolha(c);
        const n = i.p.length;
        const dist = Math.hypot(p.x - i.p[n - 3], p.y - i.p[n - 2]);
        if (dist * vista.current.z < 1.2) continue;
        i.p.push(p.x, p.y, pressao(c, dist * vista.current.z));
      }
    }
    pintarAtual();
  }

  function aoSoltar(cancelou: boolean) {
    const i = atual.current;
    gesto.current = null;
    atual.current = null;
    setDesenhando(false);
    if (!i || !desenho) return;
    if (cancelou) {
      refazerCamada();
      mostrar();
    } else if (i.p.length >= 6 || !(FORMAS as readonly string[]).includes(i.f)) mudar({ ...desenho, itens: [...desenho.itens, i] });
    else mostrar();
  }

  function gravarTexto() {
    const texto = escrita?.texto.trim();
    if (escrita && texto && desenho) mudar({ ...desenho, itens: [...desenho.itens, { f: "texto", c: cor, e: espessura, p: [escrita.x, escrita.y, 0.5], t: texto }] });
    setEscrita(null);
  }

  async function porFundo(fotoId: string | null) {
    if (!desenho) return;
    if (!fotoId) {
      imagens.current.fundo = null;
      mudar({ ...desenho, fundo: undefined });
      return;
    }
    const img = await carregarFotoUrl(obraId, fotoId, false).then(abrirImagem, () => null);
    if (!img) return;
    // A foto vai dentro do desenho, reduzida, para aparecer igual no celular.
    const z = Math.min(1, 1600 / Math.max(img.naturalWidth, img.naturalHeight));
    const c = document.createElement("canvas");
    c.width = Math.round(img.naturalWidth * z);
    c.height = Math.round(img.naturalHeight * z);
    c.getContext("2d")?.drawImage(img, 0, 0, c.width, c.height);
    const url = c.toDataURL("image/jpeg", 0.85);
    imagens.current.fundo = await abrirImagem(url);
    mudar({ ...desenho, fundo: url.slice(url.indexOf(",") + 1) });
  }
  // Desfazer também traz de volta a foto de fundo.
  useEffect(() => {
    let vivo = true;
    void (desenho?.fundo ? abrirImagem(`data:image/jpeg;base64,${desenho.fundo}`) : Promise.resolve(null)).then((img) => {
      if (!vivo) return;
      imagens.current.fundo = img;
      mostrar();
    });
    return () => {
      vivo = false;
    };
  }, [desenho?.fundo]);

  async function salvar() {
    if (!desenho || salvando) return;
    setSalvando(true);
    let png = PNG_VAZIO;
    const c = document.createElement("canvas");
    c.width = camada.current?.width ?? 1;
    c.height = camada.current?.height ?? 1;
    const ctx = c.getContext("2d");
    if (ctx) {
      ctx.scale(c.width / desenho.w, c.height / desenho.h);
      pintarFolha(ctx, desenho.folha, desenho.w, desenho.h);
      if (imagens.current.fundo) pintarFundo(ctx, imagens.current.fundo, desenho.w, desenho.h);
      if (camada.current) ctx.drawImage(camada.current, 0, 0, desenho.w, desenho.h);
      png = c.toDataURL("image/png");
    }
    try {
      await onSalvarDesenho({
        jobId: obraId,
        noteId: notaInicial?.id ?? null,
        title: titulo.trim() || notaInicial?.text || t("notas.tipo_desenho"),
        pngBase64: paraBase64(guardarNoPng(deBase64(png), escreverDesenho(desenho))),
        strokesJson: escreverDesenho({ ...desenho, base: undefined, fundo: undefined }),
        backgroundPhotoId: null,
        grid: desenho.folha === "quadriculada",
        clearWithHistory: false,
      });
      globalThis.localStorage?.removeItem(chaveRascunho);
    } finally {
      setSalvando(false);
    }
  }

  const cheio = Boolean(desenho && (desenho.itens.length > 0 || desenho.base || desenho.fundo));
  const IconeAtual = ICONES[(PINCEIS as readonly string[]).includes(ferramenta) ? ferramenta : "pincel"];
  const IconeForma = (FORMAS as readonly string[]).includes(ferramenta) ? ICONES[ferramenta] : IcoFormas;
  const IconeFolha = ICONES_FOLHA[desenho?.folha ?? "branca"];
  const escolher = (f: Ferramenta) => {
    gravarTexto();
    setFerramenta(f);
  };
  const opcoes = (lista: readonly Ferramenta[]) => lista.map((f) => ({ valor: f, nome: t(`desenho.f_${f}`), icone: ICONES[f] }));
  const v = vista.current;

  return (
    <EditorCheio
      rotulo={t("notas.tipo_desenho")}
      titulo={titulo}
      dicaTitulo={t("desenho.titulo_campo")}
      onTitulo={setTitulo}
      onFechar={() => {
        if (!alterado) globalThis.localStorage?.removeItem(chaveRascunho);
        onFechar();
      }}
      podeSalvar={Boolean(desenho) && (cheio || Boolean(notaInicial)) && !salvando}
      onSalvar={() => (notaInicial ? setPedido({ pergunta: t("notas.confirmar_editar"), agir: salvar }) : void salvar())}
      onDesfazer={passado.length ? desfazer : undefined}
      onRefazer={futuro.length ? refazer : undefined}
      apagado={desenhando}
      t={t}
      extra={
        <BotaoIcone
          rotulo={t("notas.limpar_desenho")}
          icone={IcoLixo}
          perigo
          onClick={() => setPedido({ pergunta: t("notas.confirmar_limpar_desenho"), agir: () => { if (desenho) mudar({ ...desenho, base: undefined, fundo: undefined, itens: [] }); } })}
        />
      }
      botoes={[
        { id: "pinceis", rotulo: t("desenho.pinceis"), conteudo: <IconeAtual className="h-6 w-6" />, ativo: (PINCEIS as readonly string[]).includes(ferramenta),
          painel: (fechar) => <GradeOpcoes opcoes={opcoes(PINCEIS)} valor={ferramenta} onEscolher={(f) => { escolher(f); fechar(); }} /> },
        { id: "formas", rotulo: t("desenho.formas"), conteudo: <IconeForma className="h-6 w-6" />, ativo: (FORMAS as readonly string[]).includes(ferramenta),
          painel: (fechar) => <GradeOpcoes colunas={4} opcoes={opcoes(FORMAS)} valor={ferramenta} onEscolher={(f) => { escolher(f); fechar(); }} /> },
        { id: "texto", rotulo: t("desenho.f_texto"), conteudo: <IcoTexto className="h-6 w-6" />, ativo: ferramenta === "texto", agir: () => escolher("texto") },
        { id: "borracha", rotulo: t("desenho.f_borracha"), conteudo: <IcoBorracha className="h-6 w-6" />, ativo: ferramenta === "borracha", agir: () => escolher("borracha") },
        { id: "cor", rotulo: t("desenho.cor"), separar: true, conteudo: <Bolinha cor={cor} />, painel: () => <Paleta valor={cor} onEscolher={setCor} t={t} livre /> },
        { id: "espessura", rotulo: t("desenho.espessura"), conteudo: <><span className="w-8 rounded-full" style={{ height: Math.min(18, Math.max(1, espessura)), backgroundColor: "currentColor" }} /><span className="text-xs font-semibold tabular-nums">{espessura}</span></>,
          painel: () => <Regua valor={espessura} cor={ferramenta === "borracha" ? "#A9B0B8" : cor} rotulo={t("desenho.espessura")} onMudar={(n) => setEspessuras((a) => ({ ...a, [ferramenta]: n }))} /> },
        { id: "folha", rotulo: t("desenho.folha"), separar: true, conteudo: <IconeFolha className="h-6 w-6" />,
          painel: () => <GradeOpcoes opcoes={FOLHAS.map((f) => ({ valor: f, nome: t(`desenho.folha_${f}`), icone: ICONES_FOLHA[f] }))} valor={desenho?.folha} onEscolher={(folha) => desenho && mudar({ ...desenho, folha })} /> },
        ...(fotos.length ? [{ id: "foto", rotulo: t("desenho.foto_fundo"), conteudo: <IcoImagem className="h-6 w-6" />, ativo: Boolean(desenho?.fundo),
          painel: (fechar: () => void) => <EscolherFoto fotos={fotos} semFoto={t("desenho.sem_foto_fundo")} carregar={(id) => carregarFotoUrl(obraId, id, true)} onEscolher={(id) => { void porFundo(id); fechar(); }} /> }] : []),
      ]}
    >
      <div
        ref={palco}
        className="relative min-h-0 flex-1 touch-none overflow-hidden"
        onPointerDown={aoBaixar}
        onPointerMove={aoMover}
        onPointerUp={() => aoSoltar(false)}
        onPointerCancel={() => aoSoltar(true)}
      >
        <canvas ref={tela} className={`absolute inset-0 h-full w-full ${ferramenta === "texto" ? "cursor-text" : "cursor-crosshair"}`} />
        {falhou && <p role="alert" className="absolute inset-0 flex items-center justify-center p-8 text-sm font-semibold">{t("desenho.falha_abrir")}</p>}
        {recuperado && passado.length === 0 && <p role="status" className="absolute inset-x-0 top-20 text-center text-xs font-semibold text-[#525A66]">{t("desenho.rascunho")}</p>}
        {escrita && (
          <input
            autoFocus
            data-escape="proprio"
            aria-label={t("desenho.f_texto")}
            value={escrita.texto}
            maxLength={120}
            onChange={(e) => setEscrita({ ...escrita, texto: e.target.value })}
            onKeyDown={(e) => {
              if (e.key === "Enter") gravarTexto();
              if (e.key === "Escape") {
                e.preventDefault();
                e.stopPropagation();
                setEscrita(null);
              }
            }}
            onBlur={gravarTexto}
            style={{ left: v.x + escrita.x * v.z, top: v.y + escrita.y * v.z, color: cor, fontFamily: LETRA, fontSize: tamanhoTexto(espessura) * v.z }}
            className="absolute w-72 max-w-[60%] -translate-y-1/2 rounded border border-dashed border-[#1F3A5F] bg-white/90 px-1 outline-none"
          />
        )}
      </div>
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </EditorCheio>
  );
}

function Regua({ valor, cor, rotulo, onMudar }: { valor: number; cor: string; rotulo: string; onMudar: (n: number) => void }) {
  return (
    <div className="flex w-80 max-w-full items-center gap-3">
      <span className="flex h-12 w-12 shrink-0 items-center justify-center"><span className="rounded-full border border-black/10" style={{ width: valor, height: valor, backgroundColor: cor }} /></span>
      <input type="range" aria-label={rotulo} min={1} max={ESPESSURA_MAX} value={valor} onChange={(e) => onMudar(Number(e.target.value))} className="h-6 min-w-0 flex-1 cursor-pointer accent-[var(--color-primary)]" />
      <span className="w-7 text-right text-sm font-semibold tabular-nums">{valor}</span>
    </div>
  );
}

function EscolherFoto({ fotos, semFoto, carregar, onEscolher }: { fotos: Foto[]; semFoto: string; carregar: (id: string) => Promise<string>; onEscolher: (id: string | null) => void }) {
  const [urls, setUrls] = useState<Record<string, string>>({});
  useEffect(() => {
    for (const f of fotos) void carregar(f.id).then((u) => setUrls((a) => ({ ...a, [f.id]: u })), () => {});
  }, []);
  return (
    <div className="grid grid-cols-6 gap-2 max-sm:grid-cols-3">
      <button type="button" onClick={() => onEscolher(null)} className="flex h-20 w-20 cursor-pointer items-center justify-center rounded-lg border border-dashed border-[var(--color-border)] p-1 text-[11px]">{semFoto}</button>
      {fotos.map((f) => (
        <button key={f.id} type="button" aria-label={f.file} title={f.file} onClick={() => onEscolher(f.id)} className="h-20 w-20 cursor-pointer overflow-hidden rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-muted)]">
          {urls[f.id] && <img src={urls[f.id]} alt="" className="h-full w-full object-cover" />}
        </button>
      ))}
    </div>
  );
}
