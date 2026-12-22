//! Drive falso para os testes: um servidor local que responde como a API do Google Drive v3
//! (só os campos pedidos, checksum, lixeira, upload simples e resumível), sem sair do computador.

use std::collections::BTreeMap;
use std::io::{BufRead, BufReader, Read, Write};
use std::net::{TcpListener, TcpStream};
use std::sync::{Arc, Mutex};

use obra_core::drive::{ClienteDrive, CofreCredenciais, ErroDrive};
use obra_core::upload::md5_hex;
use serde_json::{json, Map, Value};

const PASTA: &str = "application/vnd.google-apps.folder";

#[derive(Clone, Debug)]
pub struct Arq {
    pub id: String,
    pub nome: String,
    pub mime: String,
    pub pai: String,
    pub props: Map<String, Value>,
    pub bytes: Vec<u8>,
    pub lixeira: bool,
}

#[derive(Default)]
pub struct Estado {
    pub arqs: BTreeMap<u64, Arq>,
    pub sessoes: BTreeMap<String, Value>,
    /// Recados entre o teste do PC e o do Android.
    pub recados: BTreeMap<String, String>,
    pub envios: usize,
    /// Falha 1 em cada N pedidos (0 = nunca), como uma rede de obra.
    pub falhar_a_cada: usize,
    pedidos: usize,
    n: u64,
}

pub struct DriveFalso {
    pub porta: u16,
    pub e: Arc<Mutex<Estado>>,
}

pub struct Cofre;
impl CofreCredenciais for Cofre {
    fn salvar_refresh_token(&self, _: &str) -> Result<(), ErroDrive> {
        Ok(())
    }
    fn ler_refresh_token(&self) -> Result<Option<String>, ErroDrive> {
        Ok(Some("falso".into()))
    }
    fn apagar_refresh_token(&self) -> Result<(), ErroDrive> {
        Ok(())
    }
}

fn decodificar(s: &str) -> String {
    let b = s.as_bytes();
    let (mut out, mut i) = (Vec::new(), 0);
    while i < b.len() {
        match b[i] {
            b'+' => out.push(b' '),
            b'%' => {
                out.push(u8::from_str_radix(&s[i + 1..i + 3], 16).unwrap());
                i += 2;
            }
            c => out.push(c),
        }
        i += 1;
    }
    String::from_utf8(out).unwrap()
}

/// Lê 'texto com \' escapado' a partir da primeira aspa depois de `marca`.
fn entre_aspas(q: &str, marca: &str) -> Option<String> {
    let resto = &q[q.find(marca)? + marca.len()..];
    let mut out = String::new();
    let mut cs = resto.chars();
    while let Some(c) = cs.next() {
        match c {
            '\\' => out.push(cs.next()?),
            '\'' => return Some(out),
            c => out.push(c),
        }
    }
    None
}

impl Estado {
    fn novo(&mut self, meta: &Value, mime: &str, bytes: Vec<u8>) -> String {
        self.n += 1;
        let id = format!("d{}", self.n);
        let pai = meta.pointer("/parents/0").and_then(Value::as_str).unwrap_or("root").to_string();
        assert!(pai == "root" || self.arqs.values().any(|a| a.id == pai && !a.lixeira), "pasta-mãe {pai} não existe");
        let props = meta.get("appProperties").and_then(Value::as_object).cloned().unwrap_or_default();
        // Limite real do Google: chave + valor até 124 bytes.
        for (k, v) in &props {
            assert!(k.len() + v.as_str().unwrap().len() <= 124, "appProperties grande demais: {k}");
        }
        let nome = meta["name"].as_str().unwrap().to_string();
        let mime = meta.get("mimeType").and_then(Value::as_str).unwrap_or(mime).to_string();
        self.arqs.insert(self.n, Arq { id: id.clone(), nome, mime, pai, props, bytes, lixeira: false });
        id
    }

    fn achar(&mut self, id: &str) -> Option<&mut Arq> {
        self.arqs.values_mut().find(|a| a.id == id)
    }

    fn apagar(&mut self, id: &str) {
        let filhos: Vec<String> = self.arqs.values().filter(|a| a.pai == id).map(|a| a.id.clone()).collect();
        for f in filhos {
            self.apagar(&f);
        }
        self.arqs.retain(|_, a| a.id != id);
    }

    fn responder(&mut self, metodo: &str, alvo: &str, tipo: &str, corpo: &[u8], porta: u16) -> (u16, String, Vec<u8>) {
        let (caminho, consulta) = alvo.split_once('?').unwrap_or((alvo, ""));
        let par: BTreeMap<String, String> =
            consulta.split('&').filter_map(|p| p.split_once('=')).map(|(k, v)| (decodificar(k), decodificar(v))).collect();
        let nada = String::new();
        let ok = |v: Value| (200, String::new(), v.to_string().into_bytes());
        if let Some(r) = caminho.strip_prefix("/recado/") {
            if metodo == "GET" {
                return self.recados.get(r).map_or((404, nada.clone(), vec![]), |t| (200, nada, t.clone().into_bytes()));
            }
            self.recados.insert(r.into(), String::from_utf8(corpo.to_vec()).unwrap());
            return ok(json!({}));
        }
        if caminho == "/token" {
            return ok(json!({"access_token": "tk", "expires_in": 3600, "token_type": "Bearer"}));
        }
        self.pedidos += 1;
        if self.falhar_a_cada > 0 && self.pedidos % self.falhar_a_cada == 0 {
            return (503, nada, b"{}".to_vec());
        }
        if let Some(s) = caminho.strip_prefix("/sessao/") {
            let meta = self.sessoes.remove(s).expect("sessão desconhecida");
            self.envios += 1;
            let id = self.novo(&meta, tipo, corpo.to_vec());
            return ok(json!({ "id": id }));
        }
        let resto = caminho.split_once("/files").map(|(_, r)| r.trim_matches('/').to_string()).unwrap_or_default();
        let id = (!resto.is_empty()).then_some(resto);
        if caminho.contains("/upload") {
            if par.get("uploadType").is_some_and(|t| t == "resumable") {
                self.n += 1;
                let s = format!("s{}", self.n);
                self.sessoes.insert(s.clone(), serde_json::from_slice(corpo).unwrap());
                return (200, format!("Location: http://127.0.0.1:{porta}/sessao/{s}\r\n"), vec![]);
            }
            let limite = format!("--{}", tipo.split("boundary=").nth(1).expect("sem boundary"));
            let acha = |de: usize, x: &[u8]| corpo[de..].windows(x.len()).position(|w| w == x).map(|p| p + de).unwrap();
            let m0 = acha(0, b"\r\n\r\n") + 4;
            let m1 = acha(m0, format!("\r\n{limite}").as_bytes());
            let cab = String::from_utf8_lossy(&corpo[m1..acha(m1 + 4, b"\r\n\r\n")]).to_string();
            let d0 = acha(m1 + 4, b"\r\n\r\n") + 4;
            let dados = corpo[d0..corpo.len() - format!("\r\n{limite}--").len()].to_vec();
            let meta: Value = serde_json::from_slice(&corpo[m0..m1]).unwrap();
            let mime = cab.split("Content-Type: ").nth(1).unwrap_or("").trim().to_string();
            self.envios += usize::from(mime != "application/json");
            let id = match id {
                Some(id) => {
                    let Some(a) = self.achar(&id) else { return (404, nada, b"{}".to_vec()) };
                    a.bytes = dados;
                    id
                }
                None => self.novo(&meta, &mime, dados),
            };
            return ok(json!({ "id": id }));
        }
        let desc = |a: &Arq, campos: &str| -> Value {
            let todos = json!({
                "id": a.id, "name": a.nome, "mimeType": a.mime, "trashed": a.lixeira, "parents": [a.pai],
                "md5Checksum": md5_hex(&a.bytes), "size": a.bytes.len().to_string(), "appProperties": a.props,
            });
            let mut o = Map::new();
            for c in campos.split(',') {
                if let Some(v) = todos.get(c.trim()) {
                    // Pasta não tem checksum nem tamanho; propriedades vazias não vêm.
                    let vazio = (a.mime == PASTA && ["md5Checksum", "size"].contains(&c)) || (c == "appProperties" && a.props.is_empty());
                    if !vazio {
                        o.insert(c.trim().into(), v.clone());
                    }
                }
            }
            Value::Object(o)
        };
        let padrao = "id,name,mimeType".to_string();
        let campos = par.get("fields").unwrap_or(&padrao).clone();
        match (metodo, id) {
            ("POST", None) => {
                let id = self.novo(&serde_json::from_slice(corpo).unwrap(), "", vec![]);
                ok(json!({ "id": id }))
            }
            ("PATCH", Some(id)) => {
                let m: Value = serde_json::from_slice(corpo).unwrap();
                let Some(a) = self.achar(&id) else { return (404, nada, b"{}".to_vec()) };
                if let Some(n) = m.get("name").and_then(Value::as_str) {
                    a.nome = n.into();
                }
                if let Some(t) = m.get("trashed").and_then(Value::as_bool) {
                    a.lixeira = t;
                }
                ok(json!({ "id": id }))
            }
            ("DELETE", Some(id)) => {
                if self.achar(&id).is_none() {
                    return (404, nada, b"{}".to_vec());
                }
                self.apagar(&id);
                (204, nada, vec![])
            }
            ("GET", Some(id)) => match self.achar(&id) {
                None => (404, nada, b"{}".to_vec()),
                Some(a) if par.get("alt").is_some_and(|x| x == "media") => (200, nada, a.bytes.clone()),
                Some(a) => ok(desc(a, &campos)),
            },
            ("GET", None) => {
                let q = par.get("q").expect("sem q");
                assert!(q.contains("trashed=false"), "busca sem trashed=false: {q}");
                let pai = q.find("' in parents").map(|f| q[..f].rsplit('\'').next().unwrap().to_string());
                let nome = if q.starts_with("name='") || q.contains(" name='") { entre_aspas(q, "name='") } else { None };
                let prop = entre_aspas(q, "key='").zip(entre_aspas(q, "value='"));
                let so_pasta = q.contains(&format!("mimeType='{PASTA}'"));
                let dentro = campos.split_once("files(").map(|(_, r)| r.trim_end_matches(')').to_string()).unwrap();
                // O Drive devolve primeiro o mais recente.
                let l: Vec<Value> = self
                    .arqs
                    .values()
                    .rev()
                    .filter(|a| !a.lixeira && (!so_pasta || a.mime == PASTA))
                    .filter(|a| pai.as_ref().is_none_or(|p| *p == a.pai) && nome.as_ref().is_none_or(|n| *n == a.nome))
                    .filter(|a| prop.as_ref().is_none_or(|(k, v)| a.props.get(k).and_then(Value::as_str) == Some(v)))
                    .map(|a| desc(a, &dentro))
                    .collect();
                ok(json!({ "files": l }))
            }
            x => panic!("pedido desconhecido: {x:?}"),
        }
    }
}

fn atender(s: TcpStream, e: &Mutex<Estado>, porta: u16) -> std::io::Result<()> {
    let mut l = BufReader::new(s.try_clone()?);
    let mut s = s;
    let mut linha = String::new();
    l.read_line(&mut linha)?;
    let mut p = linha.split(' ');
    let (metodo, alvo) = (p.next().unwrap_or("").to_string(), p.next().unwrap_or("").to_string());
    let (mut tam, mut tipo) = (0usize, String::new());
    loop {
        let mut c = String::new();
        if l.read_line(&mut c)? == 0 || c == "\r\n" {
            break;
        }
        let (k, v) = c.split_once(':').unwrap_or((&c, ""));
        match k.to_ascii_lowercase().as_str() {
            "content-length" => tam = v.trim().parse().unwrap(),
            "content-type" => tipo = v.trim().to_string(),
            _ => {}
        }
    }
    let mut corpo = vec![0; tam];
    l.read_exact(&mut corpo)?;
    let (cod, extra, dados) = e.lock().unwrap_or_else(|x| x.into_inner()).responder(&metodo, &alvo, &tipo, &corpo, porta);
    write!(s, "HTTP/1.1 {cod} X\r\nContent-Length: {}\r\nConnection: close\r\n{extra}\r\n", dados.len())?;
    s.write_all(&dados)
}

impl DriveFalso {
    pub fn ligar(porta: u16) -> Self {
        let l = TcpListener::bind(("127.0.0.1", porta)).unwrap();
        let porta = l.local_addr().unwrap().port();
        let e = Arc::new(Mutex::new(Estado::default()));
        let e2 = e.clone();
        std::thread::spawn(move || {
            for s in l.incoming().flatten() {
                let e = e2.clone();
                std::thread::spawn(move || atender(s, &e, porta));
            }
        });
        Self { porta, e }
    }

    pub fn cliente(&self) -> ClienteDrive {
        let base = format!("http://127.0.0.1:{}", self.porta);
        ClienteDrive::new(format!("{base}/token"), format!("{base}/drive/v3"), "id", "segredo")
            .unwrap()
            .com_upload_base_url(format!("{base}/upload/drive/v3"))
    }

    pub fn com<T>(&self, f: impl FnOnce(&mut Estado) -> T) -> T {
        f(&mut self.e.lock().unwrap_or_else(|x| x.into_inner()))
    }

    /// Caminhos completos no Drive ("RAIZ/OBRA/FOTOS/arquivo"), em ordem.
    pub fn arvore(&self) -> Vec<String> {
        self.com(|e| {
            let nome = |id: &str| e.arqs.values().find(|a| a.id == id).cloned();
            let mut v: Vec<String> = e
                .arqs
                .values()
                .filter(|a| !a.lixeira)
                .map(|a| {
                    let (mut c, mut pai) = (a.nome.clone(), a.pai.clone());
                    while let Some(p) = nome(&pai) {
                        c = format!("{}/{c}", p.nome);
                        pai = p.pai;
                    }
                    c
                })
                .collect();
            v.sort();
            v
        })
    }
}
