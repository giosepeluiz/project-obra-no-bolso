// Campos da obra usados na criação e na edição.
import { useId, useState } from "react";
import { IcoAjustes, IcoLapis, IcoLixo, IcoMais, IcoMenos, IcoMira } from "../icons";
import type { Tecnico } from "../types";
import { sugerirMateriais } from "../data/materials";
import { BotaoIcone, DuplaConfirmacao, Modal, botaoPrimario, campo, type Pedido } from "./ui";

type T = (chave: string) => string;

export const ESPESSURAS = ["0.4", "0.6", "0.8", "1.2", "2", "3"];
/** Valores guardados (iguais aos da planilha); a tela mostra o nome traduzido. */
export const INSTALACOES = ["INFERIOR", "SUPERIOR", "À FACE", "POUSADO", "EM PEDRA"];
export const chaveInstalacao = (v: string) => `instalacao.opcao${INSTALACOES.indexOf(v) + 1}`;

/** Opções de instalação válidas por categoria de equipamento. */
export function instalacoesDaCategoria(categoriaId: string): string[] {
  switch (categoriaId) {
    case "lava-loica":
    case "tanque":
      return ["SUPERIOR", "INFERIOR", "À FACE", "POUSADO", "EM PEDRA"];
    case "lavatorio-wc":
      return ["INFERIOR", "SUPERIOR", "POUSADO", "EM PEDRA"];
    case "placa":
    case "tomada-bancada":
      return ["SUPERIOR", "À FACE"];
    default:
      return INSTALACOES;
  }
}

/** Rótulo i18n de instalação considerando "Flush (à face)" para lava-loiças, tanque e placa. */
export function chaveInstalacaoCategoria(valor: string, categoriaId: string): string {
  if (valor === "À FACE" && (categoriaId === "lava-loica" || categoriaId === "tanque" || categoriaId === "placa")) {
    return "instalacao.opcao3_flush";
  }
  return chaveInstalacao(valor);
}

/** Texto livre com a lista de sugestões aberta: setas escolhem, Enter ou Tab completam. */
export function CampoMaterial({ id, valor, onMudar, t }: { id: string; valor: string; onMudar: (v: string) => void; t: T }) {
  const [aberta, setAberta] = useState(false);
  const [marcada, setMarcada] = useState(0);
  const idLista = useId();
  const opcoes = aberta ? sugerirMateriais(valor).filter((o) => o !== valor) : [];
  const escolher = (nome: string) => {
    onMudar(nome);
    setAberta(false);
  };
  return (
    <div className="relative">
      <input
        id={id}
        role="combobox"
        aria-expanded={opcoes.length > 0}
        aria-controls={idLista}
        aria-autocomplete="list"
        aria-activedescendant={opcoes.length ? `${idLista}-${marcada}` : undefined}
        autoComplete="off"
        maxLength={200}
        value={valor}
        placeholder={t("material.dica")}
        onChange={(e) => {
          onMudar(e.target.value);
          setAberta(true);
          setMarcada(0);
        }}
        onBlur={() => setAberta(false)}
        onKeyDown={(e) => {
          if (!opcoes.length) return;
          if (e.key === "ArrowDown" || e.key === "ArrowUp") {
            e.preventDefault();
            const passo = e.key === "ArrowDown" ? 1 : -1;
            const nova = (marcada + passo + opcoes.length) % opcoes.length;
            setMarcada(nova);
            document.getElementById(`${idLista}-${nova}`)?.scrollIntoView?.({ block: "nearest" });
          } else if (e.key === "Enter" || e.key === "Tab") {
            if (e.key === "Enter") e.preventDefault();
            escolher(opcoes[marcada]);
          } else if (e.key === "Escape") {
            e.stopPropagation();
            setAberta(false);
          }
        }}
        className={campo}
      />
      {opcoes.length > 0 && (
        <ul id={idLista} role="listbox" className="absolute z-30 mt-1 max-h-48 w-full overflow-y-auto rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] p-1 shadow-lg">
          {opcoes.map((o, i) => (
            <li
              key={o}
              id={`${idLista}-${i}`}
              role="option"
              aria-selected={i === marcada}
              // mousedown: escolhe antes de o campo perder o foco.
              onMouseDown={(e) => {
                e.preventDefault();
                escolher(o);
              }}
              className={`cursor-pointer rounded-md px-2.5 py-1.5 text-sm ${i === marcada ? "bg-[var(--status-info-bg)]" : "hover:bg-[var(--color-surface-muted)]"}`}
            >
              {o}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

export function SeletorEspessura({ id, valor, onMudar }: { id: string; valor: string; onMudar: (v: string) => void }) {
  return (
    <select id={id} value={valor} onChange={(e) => onMudar(e.target.value)} className={campo}>
      <option value="">—</option>
      {/* Um valor antigo fora da lista continua visível. */}
      {valor && !ESPESSURAS.includes(valor) && <option value={valor}>{valor}</option>}
      {ESPESSURAS.map((e) => (
        <option key={e} value={e}>{e} cm</option>
      ))}
    </select>
  );
}

const MIN = 2.5;
const MAX = 16;

/** Ajusta ao passo de 0.5 dentro dos limites; vazio continua vazio. */
export function ajustarFrentes(texto: string): string {
  const n = Number(texto.replace(",", "."));
  if (!texto.trim() || Number.isNaN(n)) return "";
  return String(Math.min(MAX, Math.max(MIN, Math.round(n * 2) / 2)));
}

export function CampoFrentes({ id, valor, onMudar, t }: { id: string; valor: string; onMudar: (v: string) => void; t: T }) {
  const passo = (d: number) => {
    const atual = ajustarFrentes(valor);
    onMudar(atual ? ajustarFrentes(String(Number(atual) + d)) : String(MIN));
  };
  const botao = "inline-flex h-10 w-10 shrink-0 cursor-pointer items-center justify-center rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] hover:bg-[var(--color-surface-muted)]";
  return (
    <div className="flex items-center gap-1.5">
      <button type="button" aria-label={t("frentes.menos")} onClick={() => passo(-0.5)} className={botao}>
        <IcoMenos className="h-4 w-4" aria-hidden="true" />
      </button>
      <input
        id={id}
        inputMode="decimal"
        maxLength={4}
        value={valor}
        placeholder="2.5 – 16"
        onChange={(e) => onMudar(e.target.value.replace(",", ".").replace(/[^\d.]/g, ""))}
        onBlur={() => onMudar(ajustarFrentes(valor))}
        onKeyDown={(e) => {
          if (e.key === "ArrowUp" || e.key === "ArrowDown") {
            e.preventDefault();
            passo(e.key === "ArrowUp" ? 0.5 : -0.5);
          }
        }}
        className={`${campo} text-center`}
      />
      <button type="button" aria-label={t("frentes.mais")} onClick={() => passo(0.5)} className={botao}>
        <IcoMais className="h-4 w-4" aria-hidden="true" />
      </button>
    </div>
  );
}

export interface ListaTecnicos {
  lista: Tecnico[];
  onMudar: (nova: Tecnico[]) => Promise<void>;
}

/** Escolha do técnico, com o gerenciador dos nomes ao lado. */
export function SeletorTecnico({ id, valor, onMudar, tecnicos, t }: {
  id: string;
  valor: string;
  onMudar: (v: string) => void;
  tecnicos: ListaTecnicos;
  t: T;
}) {
  const [gerenciar, setGerenciar] = useState(false);
  const [novo, setNovo] = useState("");
  const [editando, setEditando] = useState<Tecnico | null>(null);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const ativos = tecnicos.lista.filter((x) => !x.deletedAt).sort((a, b) => a.name.localeCompare(b.name));
  const trocar = (mudado: Tecnico) => tecnicos.onMudar(tecnicos.lista.map((x) => (x.id === mudado.id ? mudado : x)));

  function adicionar() {
    const nome = novo.trim();
    if (!nome) return;
    setNovo("");
    void tecnicos.onMudar([...tecnicos.lista, { id: crypto.randomUUID(), name: nome }]);
    onMudar(nome);
  }

  return (
    <div className="flex items-center gap-1.5">
      <select id={id} value={valor} onChange={(e) => onMudar(e.target.value)} className={campo}>
        <option value="">—</option>
        {valor && !ativos.some((x) => x.name === valor) && <option value={valor}>{valor}</option>}
        {ativos.map((x) => (
          <option key={x.id} value={x.name}>{x.name}</option>
        ))}
      </select>
      <BotaoIcone contorno rotulo={t("tecnicos.gerenciar")} icone={IcoAjustes} onClick={() => setGerenciar(true)} />
      {gerenciar && (
        <Modal titulo={t("tecnicos.gerenciar")} fechar={t("comum.fechar")} onFechar={() => setGerenciar(false)}>
          <div className="flex gap-2">
            <input
              aria-label={t("tecnicos.nome")}
              placeholder={t("tecnicos.nome")}
              maxLength={80}
              value={novo}
              onChange={(e) => setNovo(e.target.value)}
              // Enter não pode enviar o formulário da obra que está por trás.
              onKeyDown={(e) => e.key === "Enter" && (e.preventDefault(), adicionar())}
              className={campo}
            />
            <button type="button" onClick={adicionar} disabled={!novo.trim()} className={botaoPrimario}>
              {t("comum.adicionar")}
            </button>
          </div>
          {ativos.length === 0 && <p className="text-sm text-[var(--color-muted-foreground)]">{t("tecnicos.vazio")}</p>}
          <ul className="divide-y divide-[var(--color-border)]">
            {ativos.map((x) => (
              <li key={x.id} className="flex items-center gap-2 py-1">
                {editando?.id === x.id ? (
                  <>
                    <input aria-label={`${t("comum.editar")} ${x.name}`} autoFocus maxLength={80} value={editando.name} onChange={(e) => setEditando({ ...editando, name: e.target.value })} className={campo} />
                    <button
                      type="button"
                      disabled={!editando.name.trim()}
                      onClick={() => {
                        const mudado = { ...editando, name: editando.name.trim() };
                        setEditando(null);
                        setPedido({ pergunta: t("tecnicos.confirmar_editar"), agir: () => trocar(mudado) });
                      }}
                      className={botaoPrimario}
                    >
                      {t("comum.confirmar")}
                    </button>
                  </>
                ) : (
                  <>
                    <span className="min-w-0 flex-1 truncate text-sm">{x.name}</span>
                    <BotaoIcone rotulo={`${t("comum.editar")} ${x.name}`} icone={IcoLapis} onClick={() => setEditando(x)} />
                    <BotaoIcone
                      rotulo={`${t("comum.excluir")} ${x.name}`}
                      icone={IcoLixo}
                      perigo
                      onClick={() => setPedido({ pergunta: t("tecnicos.confirmar_excluir"), agir: () => trocar({ ...x, deletedAt: new Date().toISOString() }) })}
                    />
                  </>
                )}
              </li>
            ))}
          </ul>
        </Modal>
      )}
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}

/** Pede a posição ao Windows (serviço de localização); sem GPS, vem da rede Wi-Fi. */
export function BotaoGps({ onPosicao, t, jaTem }: { onPosicao: (coordenadas: string) => void; t: T; jaTem?: boolean }) {
  const [estado, setEstado] = useState<{ buscando: boolean; aviso: string }>({ buscando: false, aviso: "" });
  function capturar() {
    if (!navigator.geolocation) return setEstado({ buscando: false, aviso: t("localizacao.falhou") });
    setEstado({ buscando: true, aviso: "" });
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        setEstado({ buscando: false, aviso: `${t("localizacao.precisao")}: ${Math.round(coords.accuracy)} m` });
        onPosicao(`${coords.latitude.toFixed(6)},${coords.longitude.toFixed(6)}`);
      },
      () => setEstado({ buscando: false, aviso: t("localizacao.falhou") }),
      { enableHighAccuracy: true, timeout: 20000, maximumAge: 0 },
    );
  }
  return (
    <div className="max-w-56 shrink-0 space-y-1">
      <button type="button" disabled={estado.buscando} onClick={capturar} className={`${botaoPrimario} whitespace-nowrap`}>
        <IcoMira className="h-4 w-4" aria-hidden="true" />
        {t(estado.buscando ? "comum.carregando" : jaTem ? "localizacao.capturar_novamente" : "localizacao.capturar_agora")}
      </button>
      {estado.aviso && <p role="status" className="text-xs text-[var(--color-muted-foreground)]">{estado.aviso}</p>}
    </div>
  );
}
