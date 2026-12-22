// Nota escrita: leitura com formatação e editor na janela inteira.
import { useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import {
  IcoCorTexto, IcoFonte, IcoItalico, IcoLista, IcoListaNumerada, IcoMarcaTexto, IcoNegrito, IcoNota, IcoRiscado,
  IcoSemFormato, IcoSublinhado, IcoSubtitulo, IcoTamanhoTexto, IcoTexto, IcoTitulo,
} from "../icons";
import type { TipoNota } from "../types";
import {
  MAX_VISIVEL, alternarLista, atributos, css, escreverRico, estiloEm, estilizar, formatar, htmlEditor, lerRico, linhasDe, marcaDeLista,
  mudarAtributo, paraHtml, quebrar, semFormato, substituir, temEmTudo, type EstiloLinha, type TextoRico,
} from "../data/richText";
import { Bolinha, EditorCheio, GradeOpcoes, Paleta, type BotaoDock } from "./FloatingTools";
import { Descartar } from "./DiscardDialog";
import { DuplaConfirmacao, type Pedido } from "./ui";

export function TextoFormatado({ texto, className = "" }: { texto: string; className?: string }) {
  const linhas = useMemo(() => linhasDe(lerRico(texto)), [texto]);
  return (
    <div className={`texto-rico break-words ${className}`}>
      {linhas.map((l, i) => {
        const m = marcaDeLista(l.texto);
        let pular = m?.tamanho ?? 0;
        const trechos = l.trechos.map((r, k) => {
          const t = r.t.slice(Math.min(pular, r.t.length));
          pular -= Math.min(pular, r.t.length);
          return t && <span key={k} style={paraReact(r.a)}>{t}</span>;
        });
        return (
          <div key={i} data-e={l.estilo || undefined} className={m ? "flex gap-1.5" : undefined} style={m ? { paddingLeft: `${0.5 + m.recuo.length * 0.4}em` } : undefined}>
            {m && <span aria-hidden={!m.ordenada} className="shrink-0">{m.ordenada ? m.marca : "•"}</span>}
            {m ? <span className="min-w-0">{trechos}</span> : l.texto ? trechos : <br />}
          </div>
        );
      })}
    </div>
  );
}
const paraReact = (a: string) => Object.fromEntries(Object.entries(css(a, true)).map(([k, v]) => [k.replace(/-(.)/g, (_, c: string) => c.toUpperCase()), v]));

/** Copia com formatação (para Word, e-mail) levando também o texto simples para quem não a entende. */
export async function copiarFormatado(texto: string) {
  const simples = semFormato(texto);
  try {
    await navigator.clipboard.write([new ClipboardItem({ "text/html": new Blob([paraHtml(texto)], { type: "text/html" }), "text/plain": new Blob([simples], { type: "text/plain" }) })]);
  } catch {
    await navigator.clipboard?.writeText(simples).catch(() => undefined);
  }
}

// ---------- Ponte entre a página editável e o texto ----------

const linhaDoNo = (raiz: HTMLElement, no: Node) => {
  let n: Node | null = no;
  while (n && n.parentNode !== raiz) n = n.parentNode;
  return n;
};
function lerPagina(raiz: HTMLElement): TextoRico {
  const doc: TextoRico = { t: "", a: [], l: [] };
  const por = (no: Node, a: string) => {
    if (no.nodeType === Node.TEXT_NODE) {
      const s = (no.textContent ?? "").replace(/[⟦⟧\n\r]/g, "").replace(/\u00a0/g, " ");
      doc.t += s;
      for (let i = 0; i < s.length; i++) doc.a.push(a);
    } else for (const f of no.childNodes) por(f, no instanceof HTMLElement ? no.dataset.a ?? a : a);
  };
  [...raiz.childNodes].forEach((n, i) => {
    if (i > 0) {
      doc.t += "\n";
      doc.a.push("");
    }
    doc.l.push(((n as HTMLElement).dataset?.e ?? "") as EstiloLinha);
    por(n, "");
  });
  if (doc.l.length === 0) doc.l.push("");
  return doc;
}
function posicaoDe(raiz: HTMLElement, no: Node, desvio: number): number {
  if (no === raiz) return [...raiz.childNodes].slice(0, desvio).reduce((n, f) => n + (f.textContent?.length ?? 0) + 1, 0);
  const linha = linhaDoNo(raiz, no);
  if (!linha) return 0;
  let pos = 0;
  for (const f of raiz.childNodes) {
    if (f === linha) break;
    pos += (f.textContent?.length ?? 0) + 1;
  }
  const r = document.createRange();
  r.setStart(linha, 0);
  r.setEnd(no, desvio);
  return pos + r.toString().length;
}
function lugarDe(raiz: HTMLElement, pos: number): [Node, number] {
  let falta = pos;
  for (const linha of raiz.childNodes) {
    const n = linha.textContent?.length ?? 0;
    if (falta <= n) {
      const w = document.createTreeWalker(linha, NodeFilter.SHOW_TEXT);
      for (let no = w.nextNode(); no; no = w.nextNode()) {
        const c = no.textContent?.length ?? 0;
        if (falta <= c) return [no, falta];
        falta -= c;
      }
      return [linha, 0];
    }
    falta -= n + 1;
  }
  return [raiz, raiz.childNodes.length];
}

const TIPOS: [TipoNota, string][] = [["note", "notas.tipo_nota"], ["request_client", "notas.tipo_solicitar"], ["alert", "notas.tipo_alerta"]];

export function EditorNota({ chave, inicial = "", rotulo, dica, rotuloSalvar, comTipo, confirmar, t, onSalvar, onFechar }: {
  /** Onde fica o rascunho se o programa fechar a meio. */
  chave: string;
  inicial?: string;
  rotulo: string;
  /** Nome do campo, para leitores de tela. */
  dica?: string;
  rotuloSalvar: string;
  comTipo?: boolean;
  /** Pergunta de dupla confirmação, ao alterar uma nota que já existe. */
  confirmar?: string;
  t: (k: string) => string;
  onSalvar: (texto: string, tipo: TipoNota) => Promise<unknown>;
  onFechar: () => void;
}) {
  const chaveRascunho = `obra.rascunho.nota:${chave}`;
  const [rascunho] = useState(() => globalThis.localStorage?.getItem(chaveRascunho) ?? "");
  const [doc, setDoc] = useState<TextoRico>(() => lerRico(rascunho || inicial));
  const [sel, setSel] = useState<[number, number]>([0, 0]);
  const [pendente, setPendente] = useState<string | null>(null);
  const [passado, setPassado] = useState<[TextoRico, [number, number]][]>([]);
  const [futuro, setFuturo] = useState<[TextoRico, [number, number]][]>([]);
  const [tipo, setTipo] = useState<TipoNota>("note");
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [descartar, setDescartar] = useState(false);
  const pagina = useRef<HTMLDivElement>(null);
  const compondo = useRef(false);
  const porSelecao = useRef<[number, number] | null>([doc.t.length, doc.t.length]);
  const ultimaVez = useRef(0);
  const texto = escreverRico(doc);
  const alterado = texto !== escreverRico(lerRico(inicial));

  useEffect(() => {
    if (!alterado) return;
    const id = window.setTimeout(() => {
      try {
        localStorage.setItem(chaveRascunho, texto);
      } catch {
        // Sem espaço: fica só na tela até salvar.
      }
    }, 400);
    return () => window.clearTimeout(id);
  }, [texto, alterado]);

  // A página é refeita só quando difere do texto; assim o cursor não salta enquanto se digita.
  useLayoutEffect(() => {
    const el = pagina.current;
    if (!el || compondo.current) return;
    const html = htmlEditor(doc);
    const alvo = porSelecao.current;
    porSelecao.current = null;
    if (el.innerHTML !== html) {
      const molde = document.createElement("div");
      molde.innerHTML = html;
      if (el.innerHTML !== molde.innerHTML) el.innerHTML = html;
      else if (!alvo) return;
    } else if (!alvo) return;
    const [i, f] = alvo ?? sel;
    const s = window.getSelection();
    if (!s) return;
    const r = document.createRange();
    r.setStart(...lugarDe(el, i));
    r.setEnd(...lugarDe(el, f));
    s.removeAllRanges();
    s.addRange(r);
  }, [doc]);
  useEffect(() => pagina.current?.focus(), []);

  const selecaoAtual = (): [number, number] => {
    const el = pagina.current;
    const s = window.getSelection();
    if (!el || !s?.rangeCount || !el.contains(s.anchorNode)) return sel;
    const r = s.getRangeAt(0);
    return [posicaoDe(el, r.startContainer, r.startOffset), posicaoDe(el, r.endContainer, r.endOffset)];
  };
  useEffect(() => {
    const mudou = () => {
      const el = pagina.current;
      if (!el || compondo.current || !el.contains(window.getSelection()?.anchorNode ?? null)) return;
      const nova = selecaoAtual();
      setSel((a) => {
        if (a[0] === nova[0] && a[1] === nova[1]) return a;
        return nova;
      });
    };
    document.addEventListener("selectionchange", mudou);
    return () => document.removeEventListener("selectionchange", mudou);
  });

  /** `seguida`: letras digitadas de seguida desfazem-se juntas. */
  const mudar = (novo: TextoRico, nova: [number, number], seguida = false) => {
    const agora = Date.now();
    if (!seguida || agora - ultimaVez.current > 900 || passado.length === 0) setPassado((p) => [...p, [doc, sel] as [TextoRico, [number, number]]].slice(-200));
    ultimaVez.current = seguida ? agora : 0;
    setFuturo([]);
    porSelecao.current = nova;
    setSel(nova);
    setDoc(novo);
  };
  const andar = (de: typeof passado, setDe: typeof setPassado, setPara: typeof setPassado, doFim: boolean) => {
    const alvo = doFim ? de[de.length - 1] : de[0];
    if (!alvo) return;
    setDe(doFim ? de.slice(0, -1) : de.slice(1));
    setPara((p) => (doFim ? [[doc, sel], ...p] : [...p, [doc, sel]]));
    porSelecao.current = alvo[1];
    setSel(alvo[1]);
    setDoc(alvo[0]);
  };
  const desfazer = () => andar(passado, setPassado, setFuturo, true);
  const refazer = () => andar(futuro, setFuturo, setPassado, false);

  function aoDigitar() {
    if (compondo.current || !pagina.current) return;
    let novo = lerPagina(pagina.current);
    const [, f] = selecaoAtual();
    const cresceu = novo.t.length - (doc.t.length - (sel[1] - sel[0]));
    if (pendente !== null && cresceu > 0) {
      novo = { ...novo, a: novo.a.map((x, i) => (i >= f - cresceu && i < f && novo.t[i] !== "\n" ? pendente : x)) };
      setPendente(null);
    }
    if (novo.t.length > MAX_VISIVEL) {
      // Passou do limite: a página volta ao que era.
      porSelecao.current = sel;
      setDoc({ ...doc });
      return;
    }
    mudar(novo, [f, f], true);
  }

  const [ini, fim] = sel;
  const aqui = pendente ?? doc.a[ini === fim ? (ini > 0 && doc.t[ini - 1] !== "\n" ? ini - 1 : ini) : ini] ?? "";
  const marcas = atributos(aqui);
  const ligado = (k: string) => (ini === fim ? k in marcas : temEmTudo(doc, ini, fim, k));
  // A seleção é lida da página: o aviso de mudança pode ainda não ter chegado ao clicar na ferramenta.
  const aplicar = (k: string, valor: string | null) => {
    const [ini, fim] = selecaoAtual();
    if (ini === fim) {
      setPendente(mudarAtributo(aqui, k, valor));
      pagina.current?.focus();
    } else mudar(formatar(doc, ini, fim, k, valor), [ini, fim]);
  };
  const alternar = (k: string) => {
    const [i, f] = selecaoAtual();
    aplicar(k, (i === f ? k in marcas : temEmTudo(doc, i, f, k)) ? null : "");
  };
  const listar = (ordenada: boolean) => {
    const r = alternarLista(doc, ...selecaoAtual(), ordenada);
    mudar(r.doc, [r.ini, r.fim]);
  };
  const limparTudo = () => {
    let d = estilizar(doc, ini, fim, "");
    const [a, b] = ini === fim ? [doc.t.lastIndexOf("\n", ini - 1) + 1, (doc.t.indexOf("\n", ini) + 1 || doc.t.length + 1) - 1] : [ini, fim];
    for (const k of "nisrcmtf") d = formatar(d, a, b, k, null);
    setPendente(null);
    mudar(d, sel);
  };

  function aoTeclar(e: React.KeyboardEvent) {
    if (compondo.current || e.nativeEvent.isComposing) return;
    const k = e.key.toLowerCase();
    const ctrl = e.ctrlKey || e.metaKey;
    const atalho = ctrl && !e.altKey ? { b: () => alternar("n"), i: () => alternar("i"), u: () => alternar("s"), z: e.shiftKey ? refazer : desfazer, y: refazer, enter: salvar }[k] : undefined;
    if (atalho) {
      e.preventDefault();
      atalho();
    } else if (e.key === "Enter") {
      e.preventDefault();
      const [i, f] = selecaoAtual();
      const r = quebrar(doc, i, f);
      mudar(r.doc, [r.pos, r.pos]);
    }
  }

  function salvar() {
    if (!doc.t.trim()) return;
    const fazer = async () => {
      await onSalvar(texto.trim(), tipo);
      globalThis.localStorage?.removeItem(chaveRascunho);
      onFechar();
    };
    if (confirmar && alterado) setPedido({ pergunta: confirmar, agir: fazer });
    else if (confirmar) onFechar();
    else void fazer();
  }

  const estilo = estiloEm(doc, ini);
  const simples = (id: string, rot: string, Ico: typeof IcoNegrito, ativo: boolean, agir: () => void, separar = false): BotaoDock => ({ id, rotulo: rot, conteudo: <Ico className="h-5 w-5" />, ativo, agir, separar });
  const amostraFonte = (f: string, a: string) => <span className="text-xl leading-7" style={f ? paraReact(a) : undefined}>Aa</span>;

  return (
    <EditorCheio
      rotulo={rotulo}
      rotuloSalvar={rotuloSalvar}
      onFechar={() => (alterado ? setDescartar(true) : onFechar())}
      onSalvar={salvar}
      podeSalvar={Boolean(doc.t.trim())}
      onDesfazer={passado.length ? desfazer : undefined}
      onRefazer={futuro.length ? refazer : undefined}
      t={t}
      botoes={[
        { id: "estilo", rotulo: t("texto.estilo"), conteudo: estilo === "T" ? <IcoTitulo className="h-5 w-5" /> : estilo === "S" ? <IcoSubtitulo className="h-5 w-5" /> : <IcoTexto className="h-5 w-5" />, ativo: estilo !== "",
          painel: (fechar) => <GradeOpcoes colunas={3} valor={estilo || "N"} onEscolher={(v) => { mudar(estilizar(doc, ini, fim, v === "N" ? "" : (v as EstiloLinha)), sel); fechar(); }}
            opcoes={[{ valor: "T", nome: t("texto.titulo"), icone: IcoTitulo }, { valor: "S", nome: t("texto.subtitulo"), icone: IcoSubtitulo }, { valor: "N", nome: t("texto.corpo"), icone: IcoTexto }]} /> },
        simples("n", t("texto.negrito"), IcoNegrito, ligado("n"), () => alternar("n"), true),
        simples("i", t("texto.italico"), IcoItalico, ligado("i"), () => alternar("i")),
        simples("s", t("texto.sublinhado"), IcoSublinhado, ligado("s"), () => alternar("s")),
        simples("r", t("texto.riscado"), IcoRiscado, ligado("r"), () => alternar("r")),
        { id: "tam", rotulo: t("texto.tamanho"), separar: true, conteudo: <IcoTamanhoTexto className="h-5 w-5" />, ativo: ligado("t"),
          painel: (fechar) => <GradeOpcoes colunas={4} valor={marcas.t ?? "x"} onEscolher={(v) => { aplicar("t", v === "x" ? null : v); fechar(); }}
            opcoes={([["p", "texto.tam_p", 14], ["x", "texto.tam_n", 18], ["g", "texto.tam_g", 23], ["e", "texto.tam_e", 28]] as const).map(([valor, n, px]) => ({ valor: valor as string, nome: t(n), amostra: <span className="flex h-8 items-end leading-none" style={{ fontSize: px }}>A</span> }))} /> },
        { id: "fonte", rotulo: t("texto.fonte"), conteudo: <IcoFonte className="h-5 w-5" />, ativo: ligado("f"),
          painel: (fechar) => <GradeOpcoes colunas={4} valor={marcas.f ?? ""} onEscolher={(v) => { aplicar("f", v || null); fechar(); }}
            opcoes={([["", "texto.fonte_padrao"], ["mao", "texto.fonte_mao"], ["serif", "texto.fonte_serifa"], ["mono", "texto.fonte_maquina"]] as const).map(([valor, n]) => ({ valor: valor as string, nome: t(n), amostra: amostraFonte(valor, `f:${valor}`) }))} /> },
        { id: "cor", rotulo: t("texto.cor"), conteudo: <span className="flex flex-col items-center"><IcoCorTexto className="h-5 w-5" /><span className="h-1 w-5 rounded-full" style={{ backgroundColor: marcas.c ?? "currentColor" }} /></span>, ativo: false,
          painel: (fechar) => <PaletaTexto t={t} valor={marcas.c} semCor={t("texto.corpo")} onEscolher={(c) => { aplicar("c", c); fechar(); }} /> },
        { id: "realce", rotulo: t("texto.realce"), conteudo: marcas.m ? <Bolinha cor={marcas.m} /> : <IcoMarcaTexto className="h-5 w-5" />,
          painel: (fechar) => <PaletaTexto t={t} valor={marcas.m} semCor={t("texto.sem_realce")} onEscolher={(c) => { aplicar("m", c); fechar(); }} /> },
        simples("lista", t("texto.lista"), IcoLista, false, () => listar(false), true),
        simples("num", t("texto.lista_numerada"), IcoListaNumerada, false, () => listar(true)),
        simples("limpar", t("texto.limpar"), IcoSemFormato, false, limparTudo),
        ...(comTipo ? [{ id: "tipo", rotulo: t("notas.titulo"), separar: true, conteudo: <><IcoNota className="h-5 w-5" /><span className="text-xs font-semibold">{t(TIPOS.find(([v]) => v === tipo)![1])}</span></>,
          painel: (fechar: () => void) => <GradeOpcoes colunas={3} valor={tipo} onEscolher={(v) => { setTipo(v); fechar(); }} opcoes={TIPOS.map(([valor, n]) => ({ valor, nome: t(n), icone: IcoNota }))} /> }] : []),
      ]}
    >
      <div className="min-h-0 flex-1 overflow-y-auto px-4 pt-20 pb-32" onMouseDown={(e) => { if (e.target === e.currentTarget) { e.preventDefault(); pagina.current?.focus(); } }}>
        <div className="mx-auto flex min-h-full max-w-3xl flex-col rounded-2xl border border-[var(--color-border)] bg-[var(--color-surface)] p-8 shadow-sm">
          {rascunho && passado.length === 0 && <p role="status" className="mb-3 text-xs font-semibold text-[var(--color-muted-foreground)]">{t("texto.rascunho")}</p>}
          <div className="relative flex-1">
            {!doc.t && doc.l[0] === "" && <span aria-hidden="true" className="pointer-events-none absolute text-base text-[var(--color-muted-foreground)]">{t("notas.placeholder")}</span>}
            <div
              ref={pagina}
              role="textbox"
              aria-multiline="true"
              aria-label={dica ?? t("notas.placeholder")}
              contentEditable
              suppressContentEditableWarning
              spellCheck
              className="texto-rico min-h-60 whitespace-pre-wrap break-words text-base !outline-none"
              onInput={aoDigitar}
              onKeyDown={aoTeclar}
              onCompositionStart={() => { compondo.current = true; }}
              onCompositionEnd={() => { compondo.current = false; aoDigitar(); }}
              onPaste={(e) => {
                e.preventDefault();
                const [i, f] = selecaoAtual();
                const novo = substituir(doc, i, f, e.clipboardData.getData("text/plain"), pendente ?? "");
                const p = i + novo.t.length - (doc.t.length - (f - i));
                mudar(novo, [p, p]);
              }}
              onDrop={(e) => e.preventDefault()}
            />
          </div>
        </div>
      </div>
      <Descartar aberto={descartar} t={t} onContinuar={() => setDescartar(false)} onDescartar={() => { globalThis.localStorage?.removeItem(chaveRascunho); onFechar(); }} />
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </EditorCheio>
  );
}

function PaletaTexto({ t, valor, semCor, onEscolher }: { t: (k: string) => string; valor?: string; semCor: string; onEscolher: (c: string | null) => void }) {
  return (
    <div className="flex flex-col gap-2">
      <Paleta valor={valor} onEscolher={onEscolher} t={t} />
      <button type="button" onMouseDown={(e) => e.preventDefault()} onClick={() => onEscolher(null)} className="cursor-pointer rounded-lg px-2 py-1.5 text-xs font-semibold hover:bg-[var(--color-surface-muted)]">{semCor}</button>
    </div>
  );
}
