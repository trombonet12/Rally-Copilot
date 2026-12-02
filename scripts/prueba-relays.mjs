#!/usr/bin/env node
// Prueba de relays Nostr públicos y brokers MQTT públicos para el bloque colaborativo (H39).
// Sin dependencias: WebSocket nativo y `fetch` de Node >= 22; firma BIP-340 (Schnorr secp256k1) propia
// con `node:crypto` (ECDH secp256k1 hace la multiplicación de punto, el resto es aritmética mod n).
//
// Uso: node scripts/prueba-relays.mjs [--minutos 10] [--solo nostr|mqtt|<texto de la URL>] [--carga 160]
//        [--salida ruta.json] [--sin-rafaga] [--limpiar]
//      node scripts/prueba-relays.mjs --autotest            (vectores oficiales de BIP-340, sin red)
//      node scripts/prueba-relays.mjs --verificar build/relays/estado-<run>.json [--borrar]
//
// Qué mide por candidato (todo desde un solo equipo, con dos clientes: A publica y B recibe):
//   - NIP-11 (límites declarados), tiempo de conexión y de primera suscripción (EOSE / SUBACK).
//   - Ráfaga corta (20 mensajes a 10/s) para ver el limitador de ritmo.
//   - Evento efímero (Nostr kind 21777) o PUBLISH QoS 0 (MQTT) cada 2 s: aceptación, latencia A -> relay -> B
//     (p50/p95) y pérdidas.
//   - Cada minuto, mensajes de 1, 2 y 4 KB: Nostr regular (kind 4242) y direccionable (kind 30078); MQTT retained
//     con QoS 1. Al final, un cliente nuevo pregunta si siguen ahí ("tras reconectar").
//   - Cortes (cierres inesperados del socket, con reconexión), avisos NOTICE/CLOSED, AUTH (NIP-42), motivos de rechazo.
// Para ver la retención de días: el estado queda en build/relays/estado-<run>.json; pasado el tiempo, `--verificar`.
// Los mensajes de prueba se quedan guardados salvo `--limpiar` (o `--verificar ... --borrar`): son ~20 por relay, <= 4 KB.
// Cortesía: un mensaje cada 2 s por candidato durante unos minutos; no lo pongas en bucle contra los mismos servidores.

import { createECDH, createHash, randomBytes } from 'node:crypto';
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { setTimeout as esperar } from 'node:timers/promises';
import { fileURLToPath } from 'node:url';

const RAIZ = resolve(dirname(fileURLToPath(import.meta.url)), '..');

export const KIND_EFIMERO = 21777; // 20000-29999: no se guarda
export const KIND_REGULAR = 4242; // 1000-9999: se guarda
export const KIND_DIRECCIONABLE = 30078; // 30000-39999 (NIP-78, datos de aplicación): se guarda el último por `d`
const TAMANOS = [1024, 2048, 4096];
const PERIODO_MS = 2000;

export const CANDIDATOS = {
  nostr: [
    'wss://relay.damus.io',
    'wss://nos.lol',
    'wss://relay.primal.net',
    'wss://nostr.mom',
    'wss://offchain.pub',
    'wss://relay.nostr.net',
    'wss://relay.nos.social',
    'wss://relay.snort.social',
    'wss://relay.nostr.band', // sin respuesta en la consulta del 2026-12-02: control
    'wss://nostr.wine', // de pago: control (se espera rechazo)
  ],
  mqtt: [
    'wss://broker.hivemq.com:8884/mqtt',
    'wss://broker.emqx.io:8084/mqtt',
    'wss://test.mosquitto.org:8081',
  ],
};

// ---------- Utilidades ----------

export function percentil(valores, p) {
  if (!valores.length) return null;
  const o = [...valores].sort((a, b) => a - b);
  return o[Math.max(0, Math.min(o.length - 1, Math.ceil((p / 100) * o.length) - 1))];
}

export function estadistica(valores) {
  const v = valores.filter((x) => Number.isFinite(x));
  if (!v.length) return { n: 0, min: null, p50: null, p95: null, max: null };
  const r = (x) => Math.round(x);
  return { n: v.length, min: r(Math.min(...v)), p50: r(percentil(v, 50)), p95: r(percentil(v, 95)), max: r(Math.max(...v)) };
}

/** Mensaje de unos `tam` caracteres con la forma `{"n":12,"r":"xxxx"}`. */
export function carga(n, tam) {
  const base = JSON.stringify({ n, r: '' });
  return JSON.stringify({ n, r: 'x'.repeat(Math.max(0, tam - base.length)) });
}

const base64Aleatorio = (tam) => randomBytes(Math.ceil((tam * 3) / 4)).toString('base64').slice(0, tam);
const hex = (b) => Buffer.from(b).toString('hex');
const ahoraS = () => Math.floor(Date.now() / 1000);
const recortar = (s, n = 80) => String(s ?? '').replace(/\s+/g, ' ').slice(0, n);

// ---------- Firma BIP-340 (Schnorr secp256k1) con node:crypto ----------

const N = 0xfffffffffffffffffffffffffffffffebaaedce6af48a03bbfd25e8cd0364141n;
const aBig = (buf) => BigInt('0x' + Buffer.from(buf).toString('hex'));
const aBuf32 = (n) => Buffer.from(n.toString(16).padStart(64, '0'), 'hex');
const sha256 = (...partes) => {
  const h = createHash('sha256');
  for (const p of partes) h.update(p);
  return h.digest();
};
const hashEtiqueta = (etiqueta, ...partes) => {
  const t = sha256(Buffer.from(etiqueta, 'utf8'));
  return sha256(t, t, ...partes);
};

/** k·G con OpenSSL (ECDH secp256k1): devuelve la x (32 bytes) y si la y es impar. */
function multiplicarG(escalar) {
  const ecdh = createECDH('secp256k1');
  ecdh.setPrivateKey(aBuf32(escalar));
  const pub = ecdh.getPublicKey(null, 'uncompressed'); // 04 ‖ x ‖ y
  return { x: pub.subarray(1, 33), yImpar: (pub[64] & 1) === 1 };
}

export function crearIdentidad(sk = randomBytes(32)) {
  const d0 = aBig(sk);
  if (d0 <= 0n || d0 >= N) throw new Error('clave secreta fuera de rango');
  const P = multiplicarG(d0);
  return { sk: Buffer.from(sk), d: P.yImpar ? N - d0 : d0, pub: Buffer.from(P.x) };
}

/** Firma BIP-340 (64 bytes) del mensaje `msg` (32 bytes). */
export function firmarSchnorr(msg, ident, aux = randomBytes(32)) {
  const auxHash = hashEtiqueta('BIP0340/aux', aux);
  const dBytes = aBuf32(ident.d);
  const t = Buffer.alloc(32);
  for (let i = 0; i < 32; i++) t[i] = dBytes[i] ^ auxHash[i];
  const k0 = aBig(hashEtiqueta('BIP0340/nonce', t, ident.pub, msg)) % N;
  if (k0 === 0n) throw new Error('nonce nulo');
  const R = multiplicarG(k0);
  const k = R.yImpar ? N - k0 : k0;
  const e = aBig(hashEtiqueta('BIP0340/challenge', R.x, ident.pub, msg)) % N;
  return Buffer.concat([R.x, aBuf32((k + e * ident.d) % N)]);
}

/** Evento Nostr firmado (NIP-01). */
export function crearEvento(ident, { kind, tags = [], content = '', creadoEn = ahoraS() }) {
  const pubkey = hex(ident.pub);
  const id = sha256(Buffer.from(JSON.stringify([0, pubkey, creadoEn, kind, tags, content]), 'utf8'));
  return { id: hex(id), pubkey, created_at: creadoEn, kind, tags, content, sig: hex(firmarSchnorr(id, ident)) };
}

/** Vectores 0 y 1 de BIP-340 (bitcoin/bips, bip-0340/test-vectors.csv). Devuelve la lista de fallos. */
export function autotest() {
  const vectores = [
    {
      sk: '0000000000000000000000000000000000000000000000000000000000000003',
      pub: 'F9308A019258C31049344F85F89D5229B531C845836F99B08601F113BCE036F9',
      aux: '0000000000000000000000000000000000000000000000000000000000000000',
      msg: '0000000000000000000000000000000000000000000000000000000000000000',
      sig: 'E907831F80848D1069A5371B402410364BDF1C5F8307B0084C55F1CE2DCA821525F66A4A85EA8B71E482A74F382D2CE5EBEEE8FDB2172F477DF4900D310536C0',
    },
    {
      sk: 'B7E151628AED2A6ABF7158809CF4F3C762E7160F38B4DA56A784D9045190CFEF',
      pub: 'DFF1D77F2A671C5F36183726DB2341BE58FEAE1DA2DECED843240F7B502BA659',
      aux: '0000000000000000000000000000000000000000000000000000000000000001',
      msg: '243F6A8885A308D313198A2E03707344A4093822299F31D0082EFA98EC4E6C89',
      sig: '6896BD60EEAE296DB48A229FF71DFE071BDE413E6D43F917DC8DCF8C78DE33418906D11AC976ABCCB20B091292BFF4EA897EFCB639EA871CFA95F6DE339E4B0A',
    },
  ];
  const fallos = [];
  vectores.forEach((v, i) => {
    const ident = crearIdentidad(Buffer.from(v.sk, 'hex'));
    if (hex(ident.pub).toUpperCase() !== v.pub) fallos.push(`vector ${i}: clave pública distinta`);
    const sig = hex(firmarSchnorr(Buffer.from(v.msg, 'hex'), ident, Buffer.from(v.aux, 'hex'))).toUpperCase();
    if (sig !== v.sig) fallos.push(`vector ${i}: firma distinta (${sig.slice(0, 16)}…)`);
  });
  return fallos;
}

// ---------- WebSocket con reconexión ----------

class EnlaceWs {
  /** alAbrir(): promesa que se resuelve cuando la sesión está lista (Nostr: ya; MQTT: tras CONNACK). */
  constructor({ url, subprotocolo = null, etiqueta, alAbrir = async () => {}, alMensaje = () => {}, reconectar = true }) {
    Object.assign(this, { url, subprotocolo, etiqueta, alAbrir, alMensaje, reconectar });
    this.ws = null;
    this.listo = false;
    this.estable = false;
    this.cerrado = false;
    this.cortes = []; // { desde, hasta, codigo, motivo }
    this.errores = [];
  }

  _conectar(timeoutMs) {
    return new Promise((resolver) => {
      const t0 = performance.now();
      let ws;
      try {
        ws = this.subprotocolo ? new WebSocket(this.url, this.subprotocolo) : new WebSocket(this.url);
      } catch (e) {
        resolver({ ok: false, error: recortar(e.message) });
        return;
      }
      ws.binaryType = 'arraybuffer';
      let resuelto = false;
      const fin = (r) => {
        if (resuelto) return;
        resuelto = true;
        clearTimeout(temporizador);
        resolver(r);
      };
      const temporizador = setTimeout(() => {
        fin({ ok: false, error: 'timeout de conexión' });
        try {
          ws.close();
        } catch {
          /* ya cerrado */
        }
      }, timeoutMs);
      ws.addEventListener('open', async () => {
        this.ws = ws;
        const ms = performance.now() - t0;
        try {
          await this.alAbrir();
          this.listo = true;
          this.estable = true;
          fin({ ok: true, ms: Math.round(ms), sesionMs: Math.round(performance.now() - t0) });
        } catch (e) {
          fin({ ok: false, error: recortar(e.message) });
          try {
            ws.close();
          } catch {
            /* ya cerrado */
          }
        }
      });
      ws.addEventListener('message', (ev) => {
        try {
          this.alMensaje(ev.data);
        } catch (e) {
          this.errores.push(recortar(e.message));
        }
      });
      ws.addEventListener('error', (ev) => {
        const msg = recortar(ev.message ?? ev.error?.message ?? 'error de socket');
        if (this.errores.length < 20) this.errores.push(msg);
        fin({ ok: false, error: msg });
      });
      ws.addEventListener('close', (ev) => {
        const eraEstable = this.estable && this.ws === ws;
        this.listo = false;
        if (this.ws === ws) this.estable = false;
        fin({ ok: false, error: `cierre ${ev.code} ${recortar(ev.reason, 40)}`.trim() });
        if (eraEstable && !this.cerrado && this.reconectar) {
          const corte = { desde: Date.now(), hasta: null, codigo: ev.code, motivo: recortar(ev.reason, 60) };
          this.cortes.push(corte);
          this._reconectar(corte);
        }
      });
    });
  }

  async abrir() {
    let r = { ok: false, error: 'sin intento' };
    for (let intento = 1; intento <= 2; intento++) {
      r = await this._conectar(15000);
      if (r.ok) return { ...r, intentos: intento };
      await esperar(2000);
    }
    return { ...r, intentos: 2 };
  }

  async _reconectar(corte) {
    let espera = 1000;
    while (!this.cerrado) {
      await esperar(espera);
      if (this.cerrado) return;
      const r = await this._conectar(10000);
      if (r.ok) {
        corte.hasta = Date.now();
        return;
      }
      espera = Math.min(espera * 2, 15000);
    }
  }

  enviar(dato) {
    try {
      if (this.ws?.readyState === 1) {
        this.ws.send(dato);
        return true;
      }
    } catch (e) {
      this.errores.push(recortar(e.message));
    }
    return false;
  }

  cerrar() {
    this.cerrado = true;
    try {
      this.ws?.close();
    } catch {
      /* ya cerrado */
    }
  }

  resumenCortes() {
    const fin = Date.now();
    const total = this.cortes.reduce((s, c) => s + ((c.hasta ?? fin) - c.desde), 0);
    return {
      n: this.cortes.length,
      segundos: Math.round(total / 100) / 10,
      detalles: this.cortes.slice(0, 10).map((c) => ({
        seg: c.hasta ? Math.round((c.hasta - c.desde) / 100) / 10 : null,
        codigo: c.codigo,
        motivo: c.motivo,
      })),
    };
  }
}

// ---------- Nostr ----------

async function leerNip11(url) {
  const http = url.replace(/^wss:/, 'https:').replace(/^ws:/, 'http:');
  try {
    const r = await fetch(http, { headers: { Accept: 'application/nostr+json' }, signal: AbortSignal.timeout(10000) });
    if (!r.ok) return { error: `HTTP ${r.status}` };
    const j = await r.json();
    return {
      nombre: j.name ?? null,
      software: j.software ?? null,
      version: j.version ?? null,
      nips: j.supported_nips ?? null,
      limitation: j.limitation ?? null,
      terminos: j.terms_of_service ?? null,
      pagos: Boolean(j.payments_url || j.fees),
    };
  } catch (e) {
    return { error: recortar(e.cause?.code ?? e.message) };
  }
}

function motivos(items) {
  const m = {};
  for (const r of items) {
    if (r.ok !== false) continue;
    const k = recortar(r.motivo) || '(sin motivo)';
    m[k] = (m[k] ?? 0) + 1;
  }
  return m;
}

function resumenEnvios(items) {
  const env = items.filter((r) => r.enviado);
  return {
    previstos: items.length,
    enviados: env.length,
    sinEnviar: items.length - env.length,
    aceptados: env.filter((r) => r.ok === true).length,
    rechazados: env.filter((r) => r.ok === false).length,
    sinAck: env.filter((r) => r.ok === null).length,
    motivos: motivos(env),
    ackMs: estadistica(env.filter((r) => r.ackMs != null).map((r) => r.ackMs)),
  };
}

function resumenVivo(items) {
  const env = items.filter((r) => r.enviado);
  const rec = env.filter((r) => r.rec);
  const perdidosTrasAceptar = env.filter((r) => r.ok !== false && !r.rec).length;
  return {
    ...resumenEnvios(items),
    recibidos: rec.length,
    perdidos: env.length - rec.length,
    perdidasPct: env.length ? +((100 * (env.length - rec.length)) / env.length).toFixed(1) : null,
    perdidosTrasAceptar,
    perdidasTrasAceptarPct: env.length ? +((100 * perdidosTrasAceptar) / env.length).toFixed(1) : null,
    duplicados: items.reduce((s, r) => s + (r.dup ?? 0), 0),
    latMs: estadistica(rec.map((r) => r.latMs)),
  };
}

/** Abre una conexión nueva, lanza los filtros y devuelve los eventos recibidos hasta EOSE/CLOSED. */
async function consultarNostr(url, filtros, timeoutMs = 12000) {
  const eventos = new Map();
  const cerrados = [];
  const pendientes = new Set();
  let terminar;
  const fin = new Promise((r) => {
    terminar = r;
  });
  const enlace = new EnlaceWs({
    url,
    etiqueta: 'consulta',
    reconectar: false,
    alMensaje: (d) => {
      let m;
      try {
        m = JSON.parse(d);
      } catch {
        return;
      }
      if (m[0] === 'EVENT') eventos.set(m[2].id, m[2]);
      else if (m[0] === 'EOSE' || m[0] === 'CLOSED') {
        if (m[0] === 'CLOSED') cerrados.push(recortar(m[2]));
        pendientes.delete(m[1]);
        if (!pendientes.size) terminar();
      }
    },
  });
  const r = await enlace.abrir();
  if (!r.ok) return { ok: false, error: r.error, eventos, cerrados };
  filtros.forEach((f, i) => {
    pendientes.add(`q${i}`);
    enlace.enviar(JSON.stringify(['REQ', `q${i}`, f]));
  });
  await Promise.race([fin, esperar(timeoutMs)]);
  const completo = pendientes.size === 0;
  enlace.cerrar();
  return { ok: true, ms: r.ms, eventos, cerrados, completo };
}

/** Publica eventos en una conexión nueva y espera los OK. */
async function publicarNostr(url, eventos, timeoutMs = 10000) {
  const oks = new Map();
  const enlace = new EnlaceWs({
    url,
    etiqueta: 'publica',
    reconectar: false,
    alMensaje: (d) => {
      try {
        const m = JSON.parse(d);
        if (m[0] === 'OK') oks.set(m[1], { ok: m[2], motivo: recortar(m[3]) });
      } catch {
        /* no es JSON */
      }
    },
  });
  const r = await enlace.abrir();
  if (!r.ok) return { ok: false, error: r.error };
  for (const ev of eventos) enlace.enviar(JSON.stringify(['EVENT', ev]));
  const limite = Date.now() + timeoutMs;
  while (oks.size < eventos.length && Date.now() < limite) await esperar(100);
  enlace.cerrar();
  return { ok: true, aceptados: [...oks.values()].filter((o) => o.ok).length, total: eventos.length };
}

class ProbadorNostr {
  constructor(url, run, opciones) {
    this.protocolo = 'nostr';
    this.url = url;
    this.run = run;
    this.opciones = opciones;
    this.activo = false;
    this.efi = new Map(); // n -> registro
    this.reg = []; // regulares y direccionables
    this.porId = new Map(); // id -> { tipo, n | i }
    this.avisos = [];
    this.cierres = [];
    this.authPedida = false;
    this.eoseMs = null;
    this.reqT0 = null;
    this.verificacion = null;
    this.A = new EnlaceWs({ url, etiqueta: 'A', alMensaje: (d) => this._deA(d) });
    this.B = new EnlaceWs({
      url,
      etiqueta: 'B',
      alMensaje: (d) => this._deB(d),
      alAbrir: async () => {
        if (this.reqT0 === null) this.reqT0 = performance.now();
        this.B.enviar(JSON.stringify(['REQ', 'vivo', { kinds: [KIND_EFIMERO], '#g': [this.run], since: ahoraS() - 10 }]));
      },
    });
  }

  _aviso(tipo, m) {
    const t = recortar(m, 120);
    if (tipo === 'CLOSED') this.cierres.push(t);
    else if (this.avisos.length < 20) this.avisos.push(t);
    if (/auth/i.test(t)) this.authPedida = true;
  }

  _deA(d) {
    let m;
    try {
      m = JSON.parse(d);
    } catch {
      return;
    }
    if (m[0] === 'OK') {
      const ref = this.porId.get(m[1]);
      if (!ref) return;
      const r = ref.tipo === 'efi' ? this.efi.get(ref.n) : this.reg[ref.i];
      r.ok = m[2] === true;
      r.motivo = recortar(m[3]);
      r.ackMs = performance.now() - r.t0;
      if (/auth/i.test(r.motivo)) this.authPedida = true;
    } else if (m[0] === 'AUTH') this.authPedida = true;
    else if (m[0] === 'NOTICE' || m[0] === 'CLOSED') this._aviso(m[0], m[0] === 'NOTICE' ? m[1] : m[2]);
  }

  _deB(d) {
    const ahora = performance.now();
    let m;
    try {
      m = JSON.parse(d);
    } catch {
      return;
    }
    if (m[0] === 'EVENT' && m[1] === 'vivo') {
      let n;
      try {
        n = JSON.parse(m[2].content).n;
      } catch {
        return;
      }
      const r = this.efi.get(n);
      if (!r || !r.enviado) return;
      if (r.rec) r.dup = (r.dup ?? 0) + 1;
      else {
        r.rec = true;
        r.latMs = ahora - r.t0;
      }
    } else if (m[0] === 'EOSE' && m[1] === 'vivo' && this.eoseMs === null) {
      this.eoseMs = Math.round(ahora - this.reqT0);
    } else if (m[0] === 'NOTICE' || m[0] === 'CLOSED') this._aviso(m[0], m[0] === 'NOTICE' ? m[1] : m[2]);
  }

  async preparar() {
    this.nip11 = await leerNip11(this.url);
    const [a, b] = await Promise.all([this.A.abrir(), this.B.abrir()]);
    this.conexion = { A: a, B: b };
    if (!a.ok || !b.ok) return;
    this.activo = true;
    const limite = Date.now() + 5000;
    while (this.eoseMs === null && Date.now() < limite) await esperar(50);
  }

  _enviarEfimero(n, ev, fase) {
    const r = { fase, enviado: false, ok: null, motivo: null, ackMs: null, rec: false, latMs: null, t0: 0 };
    this.efi.set(n, r);
    this.porId.set(ev.id, { tipo: 'efi', n });
    if (!this.A.listo) return;
    r.t0 = performance.now();
    r.enviado = this.A.enviar(JSON.stringify(['EVENT', ev]));
  }

  rafaga(n, ctx) {
    if (this.activo) this._enviarEfimero(n, ctx.efimero(n), 'rafaga');
  }

  tick(n, ctx) {
    if (this.activo) this._enviarEfimero(n, ctx.efimero(n), 'normal');
  }

  minuto(i, ctx) {
    if (!this.activo) return;
    const tam = TAMANOS[i % TAMANOS.length];
    for (const tipo of ['reg', 'dir']) {
      const ev = ctx.guardable(i, tipo, tam);
      const r = { id: ev.id, tipo, tam, kind: ev.kind, d: tipo === 'dir' ? ev.tags.find((t) => t[0] === 'd')[1] : null, enviado: false, ok: null, motivo: null, ackMs: null, t0: 0, encontrado: false };
      this.reg.push(r);
      this.porId.set(ev.id, { tipo: 'reg', i: this.reg.length - 1 });
      if (!this.A.listo) continue;
      r.t0 = performance.now();
      r.enviado = this.A.enviar(JSON.stringify(['EVENT', ev]));
    }
  }

  async finalizar() {
    if (!this.activo) return;
    const ids = this.reg.filter((r) => r.enviado).map((r) => r.id);
    const filtros = [];
    for (let i = 0; i < ids.length; i += 10) filtros.push({ ids: ids.slice(i, i + 10) });
    filtros.push({ kinds: [KIND_EFIMERO], '#g': [this.run], limit: 5 });
    const c = await consultarNostr(this.url, filtros);
    this.verificacion = { ok: c.ok, error: c.error ?? null, ms: c.ms ?? null, completo: c.completo ?? false, cerrados: c.cerrados };
    if (!c.ok) return;
    for (const r of this.reg) r.encontrado = c.eventos.has(r.id);
    this.verificacion.efimerosGuardados = [...c.eventos.values()].filter((e) => e.kind === KIND_EFIMERO).length;
  }

  estado() {
    return { url: this.url, ids: this.reg.filter((r) => r.enviado).map((r) => ({ id: r.id, tipo: r.tipo, tam: r.tam, d: r.d, kind: r.kind })) };
  }

  cerrar() {
    this.A.cerrar();
    this.B.cerrar();
  }

  resultado() {
    const base = { protocolo: 'nostr', url: this.url, nip11: this.nip11, conexion: this.conexion, activo: this.activo };
    if (!this.activo) return base;
    const grupo = (tipo) => {
      const items = this.reg.filter((r) => r.tipo === tipo);
      const porTamano = {};
      for (const tam of TAMANOS) {
        const t = items.filter((r) => r.tam === tam);
        const env = t.filter((r) => r.enviado);
        porTamano[tam] = { enviados: env.length, aceptados: env.filter((r) => r.ok === true).length, motivos: motivos(env) };
      }
      return {
        ...resumenEnvios(items),
        porTamano,
        trasReconectar: { encontrados: items.filter((r) => r.encontrado).length, consultados: items.filter((r) => r.enviado).length },
      };
    };
    const efi = [...this.efi.values()];
    return {
      ...base,
      eoseMs: this.eoseMs,
      vivo: resumenVivo(efi.filter((r) => r.fase === 'normal')),
      rafaga: resumenVivo(efi.filter((r) => r.fase === 'rafaga')),
      regulares: grupo('reg'),
      direccionables: grupo('dir'),
      verificacion: this.verificacion,
      cortes: { A: this.A.resumenCortes(), B: this.B.resumenCortes() },
      authPedida: this.authPedida,
      avisos: this.avisos,
      cierres: this.cierres.slice(0, 10),
      errores: [...this.A.errores, ...this.B.errores].slice(0, 10),
    };
  }
}

// ---------- MQTT 3.1.1 mínimo sobre WebSocket ----------

export function longitudMqtt(n) {
  const out = [];
  do {
    let b = n % 128;
    n = Math.floor(n / 128);
    if (n > 0) b |= 128;
    out.push(b);
  } while (n > 0);
  return Buffer.from(out);
}
export const cadenaMqtt = (s) => {
  const b = Buffer.from(s, 'utf8');
  return Buffer.concat([Buffer.from([b.length >> 8, b.length & 255]), b]);
};
export const paquete = (cabecera, cuerpo) => Buffer.concat([Buffer.from([cabecera]), longitudMqtt(cuerpo.length), cuerpo]);

/** Extrae los paquetes completos de `estado.buf` tras añadir `trozo`; deja el resto en el buffer. */
export function* decodificarMqtt(estado, trozo) {
  estado.buf = Buffer.concat([estado.buf, trozo]);
  while (estado.buf.length >= 2) {
    let i = 1;
    let mult = 1;
    let largo = 0;
    let b;
    do {
      if (i >= estado.buf.length) return;
      b = estado.buf[i++];
      largo += (b & 127) * mult;
      mult *= 128;
    } while (b & 128);
    if (estado.buf.length < i + largo) return;
    const tipo = estado.buf[0] >> 4;
    const flags = estado.buf[0] & 15;
    const cuerpo = estado.buf.subarray(i, i + largo);
    estado.buf = estado.buf.subarray(i + largo);
    yield { tipo, flags, cuerpo };
  }
}

class ClienteMqtt {
  constructor(url, id, reconectar = true) {
    this.id = id;
    this.estado = { buf: Buffer.alloc(0) };
    this.pendientes = new Map();
    this.siguienteId = 1;
    this.suscripciones = [];
    this.ping = null;
    this.alPublish = null;
    this.enlace = new EnlaceWs({ url, subprotocolo: 'mqtt', etiqueta: id, reconectar, alAbrir: () => this._sesion(), alMensaje: (d) => this._datos(d) });
  }

  get listo() {
    return this.enlace.listo;
  }

  abrir() {
    return this.enlace.abrir();
  }

  _esperar(clave, ms) {
    return new Promise((resolver, rechazar) => {
      const t = setTimeout(() => {
        this.pendientes.delete(clave);
        rechazar(new Error(`timeout ${clave.split(':')[0]}`));
      }, ms);
      this.pendientes.set(clave, (v) => {
        clearTimeout(t);
        resolver(v);
      });
    });
  }

  _resolver(clave, valor) {
    const f = this.pendientes.get(clave);
    if (!f) return;
    this.pendientes.delete(clave);
    f(valor);
  }

  _id() {
    const id = this.siguienteId;
    this.siguienteId = (this.siguienteId % 65535) + 1;
    return id;
  }

  async _sesion() {
    this.estado = { buf: Buffer.alloc(0) };
    clearInterval(this.ping);
    const conexion = this._esperar('connack', 10000);
    this.enlace.ws.send(paquete(0x10, Buffer.concat([cadenaMqtt('MQTT'), Buffer.from([4, 0x02, 0, 30]), cadenaMqtt(this.id)])));
    const rc = await conexion;
    if (rc !== 0) throw new Error(`CONNACK rechazado (código ${rc})`);
    this.ping = setInterval(() => {
      try {
        if (this.enlace.ws?.readyState === 1) this.enlace.ws.send(Buffer.from([0xc0, 0]));
      } catch {
        /* se detecta por el cierre */
      }
    }, 15000);
    for (const s of this.suscripciones) await this._suscribir(s.topic, s.qos);
  }

  async suscribir(topic, qos = 0) {
    this.suscripciones.push({ topic, qos });
    const t0 = performance.now();
    await this._suscribir(topic, qos);
    return Math.round(performance.now() - t0);
  }

  async _suscribir(topic, qos) {
    const id = this._id();
    const espera = this._esperar(`suback:${id}`, 10000);
    this.enlace.ws.send(paquete(0x82, Buffer.concat([Buffer.from([id >> 8, id & 255]), cadenaMqtt(topic), Buffer.from([qos])])));
    if ((await espera) === 0x80) throw new Error('SUBACK rechazado');
  }

  /** QoS 0: resuelve al instante. QoS 1: resuelve al PUBACK (o con ok:false al agotar 10 s). */
  publicar(topic, payload, { qos = 0, retain = false } = {}) {
    if (!this.listo) return Promise.resolve({ enviado: false });
    const ws = this.enlace.ws;
    try {
      if (qos === 0) {
        ws.send(paquete(0x30 | (retain ? 1 : 0), Buffer.concat([cadenaMqtt(topic), payload])));
        return Promise.resolve({ enviado: true });
      }
      const id = this._id();
      const t0 = performance.now();
      const espera = this._esperar(`puback:${id}`, 10000);
      ws.send(paquete(0x32 | (retain ? 1 : 0), Buffer.concat([cadenaMqtt(topic), Buffer.from([id >> 8, id & 255]), payload])));
      return espera.then(
        () => ({ enviado: true, ok: true, ackMs: performance.now() - t0 }),
        (e) => ({ enviado: true, ok: false, motivo: e.message }),
      );
    } catch (e) {
      return Promise.resolve({ enviado: false, motivo: recortar(e.message) });
    }
  }

  _datos(d) {
    const trozo = typeof d === 'string' ? Buffer.from(d) : Buffer.from(d);
    for (const p of decodificarMqtt(this.estado, trozo)) {
      if (p.tipo === 2) this._resolver('connack', p.cuerpo[1]);
      else if (p.tipo === 9) this._resolver(`suback:${p.cuerpo.readUInt16BE(0)}`, p.cuerpo[2]);
      else if (p.tipo === 4) this._resolver(`puback:${p.cuerpo.readUInt16BE(0)}`, true);
      else if (p.tipo === 3) {
        const qos = (p.flags >> 1) & 3;
        const largo = p.cuerpo.readUInt16BE(0);
        const topic = p.cuerpo.toString('utf8', 2, 2 + largo);
        const desde = 2 + largo + (qos > 0 ? 2 : 0);
        this.alPublish?.(topic, p.cuerpo.subarray(desde), (p.flags & 1) === 1);
      }
    }
  }

  cerrar() {
    clearInterval(this.ping);
    try {
      if (this.enlace.ws?.readyState === 1) this.enlace.ws.send(Buffer.from([0xe0, 0]));
    } catch {
      /* ya cerrado */
    }
    this.enlace.cerrar();
  }
}

/** Cliente nuevo: se suscribe a `<base>/ret/#` y cuenta los retained que llegan en `ms`. */
async function leerRetained(url, base, ms = 6000) {
  const recibidos = new Map(); // topic -> { largo, retain }
  const c = new ClienteMqtt(url, `rc${randomBytes(4).toString('hex')}r`, false);
  c.alPublish = (topic, payload, retain) => recibidos.set(topic, { largo: payload.length, retain });
  const r = await c.abrir();
  if (!r.ok) return { ok: false, error: r.error, recibidos };
  try {
    await c.suscribir(`${base}/ret/#`);
  } catch (e) {
    c.cerrar();
    return { ok: false, error: recortar(e.message), recibidos };
  }
  await esperar(ms);
  c.cerrar();
  return { ok: true, ms: r.ms, recibidos };
}

class ProbadorMqtt {
  constructor(url, run) {
    this.protocolo = 'mqtt';
    this.url = url;
    this.run = run;
    this.base = `rallycopilot/prueba/${run}`;
    this.activo = false;
    this.vivo = new Map();
    this.ret = [];
    this.subMs = null;
    this.verificacion = null;
    this.A = new ClienteMqtt(url, `rc${run.slice(0, 8)}A`);
    this.B = new ClienteMqtt(url, `rc${run.slice(0, 8)}B`);
    this.B.alPublish = (topic, payload) => this._recibido(topic, payload);
  }

  _recibido(topic, payload) {
    const ahora = performance.now();
    if (topic !== `${this.base}/vivo`) return;
    let n;
    try {
      n = JSON.parse(payload.toString('utf8')).n;
    } catch {
      return;
    }
    const r = this.vivo.get(n);
    if (!r || !r.enviado) return;
    if (r.rec) r.dup = (r.dup ?? 0) + 1;
    else {
      r.rec = true;
      r.latMs = ahora - r.t0;
    }
  }

  async preparar() {
    const [a, b] = await Promise.all([this.A.abrir(), this.B.abrir()]);
    this.conexion = { A: a, B: b };
    if (!a.ok || !b.ok) return;
    try {
      this.subMs = await this.B.suscribir(`${this.base}/vivo`);
      this.activo = true;
    } catch (e) {
      this.conexion.B = { ok: false, error: recortar(e.message) };
    }
  }

  _enviarVivo(n, tam, fase) {
    const r = { fase, enviado: false, ok: null, rec: false, latMs: null, t0: 0 };
    this.vivo.set(n, r);
    if (!this.A.listo) return;
    r.t0 = performance.now();
    this.A.publicar(`${this.base}/vivo`, Buffer.from(carga(n, tam)), { qos: 0 });
    r.enviado = true;
  }

  rafaga(n) {
    if (this.activo) this._enviarVivo(n, this.opcionesCarga, 'rafaga');
  }

  tick(n) {
    if (this.activo) this._enviarVivo(n, this.opcionesCarga, 'normal');
  }

  minuto(i) {
    if (!this.activo) return;
    const tam = TAMANOS[i % TAMANOS.length];
    const r = { topic: `${this.base}/ret/${i}`, tam, enviado: false, ok: null, motivo: null, ackMs: null, encontrado: false };
    this.ret.push(r);
    const payload = Buffer.from(base64Aleatorio(tam));
    this.A.publicar(r.topic, payload, { qos: 1, retain: true }).then((x) => {
      r.enviado = x.enviado;
      if (x.enviado) {
        r.ok = x.ok ?? null;
        r.motivo = x.motivo ?? null;
        r.ackMs = x.ackMs ?? null;
      }
    });
  }

  async finalizar(limpiar) {
    if (!this.activo) return;
    await esperar(1000);
    const l = await leerRetained(this.url, this.base);
    this.verificacion = { ok: l.ok, error: l.error ?? null, ms: l.ms ?? null };
    for (const r of this.ret) {
      const x = l.recibidos.get(r.topic);
      r.encontrado = Boolean(x && x.retain && x.largo === r.tam);
    }
    if (limpiar) await this.limpiar();
  }

  async limpiar() {
    for (const r of this.ret) if (r.enviado) await this.A.publicar(r.topic, Buffer.alloc(0), { qos: 1, retain: true });
  }

  estado() {
    return { url: this.url, topics: this.ret.filter((r) => r.enviado).map((r) => ({ topic: r.topic, tam: r.tam })) };
  }

  cerrar() {
    this.A.cerrar();
    this.B.cerrar();
  }

  resultado() {
    const base = { protocolo: 'mqtt', url: this.url, conexion: this.conexion, activo: this.activo };
    if (!this.activo) return base;
    const vivo = [...this.vivo.values()];
    const resumen = (items) => {
      const env = items.filter((r) => r.enviado);
      const rec = env.filter((r) => r.rec);
      return {
        enviados: env.length,
        recibidos: rec.length,
        perdidos: env.length - rec.length,
        perdidasPct: env.length ? +((100 * (env.length - rec.length)) / env.length).toFixed(1) : null,
        duplicados: items.reduce((s, r) => s + (r.dup ?? 0), 0),
        latMs: estadistica(rec.map((r) => r.latMs)),
      };
    };
    const env = this.ret.filter((r) => r.enviado);
    const porTamano = {};
    for (const tam of TAMANOS) {
      const t = env.filter((r) => r.tam === tam);
      porTamano[tam] = { enviados: t.length, aceptados: t.filter((r) => r.ok === true).length, motivos: motivos(t) };
    }
    return {
      ...base,
      subMs: this.subMs,
      vivo: resumen(vivo.filter((r) => r.fase === 'normal')),
      rafaga: resumen(vivo.filter((r) => r.fase === 'rafaga')),
      retained: {
        enviados: env.length,
        aceptados: env.filter((r) => r.ok === true).length,
        rechazados: env.filter((r) => r.ok === false).length,
        motivos: motivos(env),
        ackMs: estadistica(env.filter((r) => r.ackMs != null).map((r) => r.ackMs)),
        porTamano,
        trasReconectar: { encontrados: this.ret.filter((r) => r.encontrado).length, consultados: env.length },
      },
      verificacion: this.verificacion,
      cortes: { A: this.A.enlace.resumenCortes(), B: this.B.enlace.resumenCortes() },
      errores: [...this.A.enlace.errores, ...this.B.enlace.errores].slice(0, 10),
    };
  }
}

// ---------- Ejecución ----------

function opcionesDe(argv) {
  const o = {
    minutos: 10,
    salida: join(RAIZ, 'docs', 'investigacion', 'relays-resultados.json'),
    carga: 160,
    solo: null,
    rafaga: true,
    limpiar: false,
    verificar: null,
    borrar: false,
    autotest: false,
  };
  for (let i = 2; i < argv.length; i++) {
    const a = argv[i];
    if (a === '--minutos') o.minutos = Number(argv[++i]);
    else if (a === '--salida') o.salida = resolve(argv[++i]);
    else if (a === '--carga') o.carga = Number(argv[++i]);
    else if (a === '--solo') o.solo = argv[++i];
    else if (a === '--sin-rafaga') o.rafaga = false;
    else if (a === '--limpiar') o.limpiar = true;
    else if (a === '--verificar') o.verificar = resolve(argv[++i]);
    else if (a === '--borrar') o.borrar = true;
    else if (a === '--autotest') o.autotest = true;
    else throw new Error(`opción desconocida: ${a}`);
  }
  if (!(o.minutos > 0) || !(o.carga > 20)) throw new Error('--minutos y --carga deben ser números positivos');
  return o;
}

function seleccionar(solo) {
  const todos = [...CANDIDATOS.nostr.map((u) => ['nostr', u]), ...CANDIDATOS.mqtt.map((u) => ['mqtt', u])];
  if (!solo) return todos;
  if (solo === 'nostr' || solo === 'mqtt') return todos.filter(([p]) => p === solo);
  return todos.filter(([, u]) => u.includes(solo));
}

function tabla(resultados) {
  const f = (x) => (x === null || x === undefined ? '–' : String(x));
  const lineas = ['candidato | conexión ms | vivo env→rec (pérd %) | lat p50/p95 ms | guardable aceptado | persiste | cortes A/B'];
  for (const r of resultados) {
    const nombre = r.url.replace(/^wss?:\/\//, '');
    if (!r.activo) {
      lineas.push(`${nombre} | NO CONECTA: ${f(r.conexion?.A?.error ?? r.conexion?.B?.error)}`);
      continue;
    }
    const v = r.vivo;
    const g = r.protocolo === 'nostr' ? [r.regulares, r.direccionables] : [r.retained];
    const aceptados = g.reduce((s, x) => s + x.aceptados, 0);
    const enviados = g.reduce((s, x) => s + x.enviados, 0);
    const encontrados = g.reduce((s, x) => s + x.trasReconectar.encontrados, 0);
    lineas.push(
      `${nombre} | ${f(r.conexion.A.ms)} | ${v.enviados}→${v.recibidos} (${f(v.perdidasPct)}) | ${f(v.latMs.p50)}/${f(v.latMs.p95)} | ${aceptados}/${enviados} | ${encontrados}/${enviados} | ${r.cortes.A.n}/${r.cortes.B.n}`,
    );
  }
  return lineas.join('\n');
}

async function verificarEstado(ruta, borrar) {
  const estado = JSON.parse(readFileSync(ruta, 'utf8'));
  const ident = crearIdentidad(Buffer.from(estado.sk, 'hex'));
  console.log(`Verificación de ${estado.run} (creado ${estado.creado}), ahora ${new Date().toISOString()}`);
  const salida = [];
  for (const n of estado.nostr) {
    if (!n.ids.length) continue;
    const filtros = [];
    for (let i = 0; i < n.ids.length; i += 10) filtros.push({ ids: n.ids.slice(i, i + 10).map((x) => x.id) });
    const c = await consultarNostr(n.url, filtros);
    const encontrados = c.ok ? n.ids.filter((x) => c.eventos.has(x.id)).length : null;
    console.log(`${n.url}: ${c.ok ? `${encontrados}/${n.ids.length} siguen` : `sin conexión (${c.error})`}`);
    salida.push({ url: n.url, encontrados, total: n.ids.length, error: c.error ?? null });
    if (borrar && c.ok) {
      const tags = n.ids.map((x) => (x.d ? ['a', `${x.kind}:${hex(ident.pub)}:${x.d}`] : ['e', x.id]));
      const ev = crearEvento(ident, { kind: 5, tags, content: 'prueba de relays terminada' });
      const p = await publicarNostr(n.url, [ev]);
      console.log(`  borrado (NIP-09): ${p.ok ? `${p.aceptados}/${p.total}` : p.error}`);
    }
  }
  for (const m of estado.mqtt) {
    if (!m.topics.length) continue;
    const l = await leerRetained(m.url, `rallycopilot/prueba/${estado.run}`);
    const encontrados = l.ok ? m.topics.filter((t) => l.recibidos.get(t.topic)?.retain).length : null;
    console.log(`${m.url}: ${l.ok ? `${encontrados}/${m.topics.length} retained siguen` : `sin conexión (${l.error})`}`);
    salida.push({ url: m.url, encontrados, total: m.topics.length, error: l.error ?? null });
    if (borrar && l.ok) {
      const c = new ClienteMqtt(m.url, `rc${randomBytes(4).toString('hex')}b`, false);
      if ((await c.abrir()).ok) {
        for (const t of m.topics) await c.publicar(t.topic, Buffer.alloc(0), { qos: 1, retain: true });
        console.log('  retained borrados');
      }
      c.cerrar();
    }
  }
  const fuera = ruta.replace(/\.json$/, `.verificacion-${Date.now()}.json`);
  writeFileSync(fuera, JSON.stringify({ fecha: new Date().toISOString(), resultados: salida }, null, 2));
  console.log(`Guardado en ${fuera}`);
}

async function main() {
  const o = opcionesDe(process.argv);
  if (o.autotest) {
    const fallos = autotest();
    console.log(fallos.length ? `FALLA BIP-340:\n${fallos.join('\n')}` : 'BIP-340: vectores 0 y 1 correctos');
    process.exit(fallos.length ? 1 : 0);
  }
  if (typeof WebSocket === 'undefined') {
    console.error('Falta WebSocket global: hace falta Node >= 22 (o 21 con --experimental-websocket).');
    process.exit(2);
  }
  if (o.verificar) {
    await verificarEstado(o.verificar, o.borrar);
    return;
  }
  const fallos = autotest();
  if (fallos.length) {
    console.error(`La firma BIP-340 no pasa los vectores oficiales; se aborta:\n${fallos.join('\n')}`);
    process.exit(1);
  }

  const run = randomBytes(8).toString('hex');
  const ident = crearIdentidad();
  const lista = seleccionar(o.solo);
  if (!lista.length) throw new Error(`--solo ${o.solo}: ningún candidato`);
  const probadores = lista.map(([p, u]) => {
    if (p === 'nostr') return new ProbadorNostr(u, run, o);
    const m = new ProbadorMqtt(u, run);
    m.opcionesCarga = o.carga;
    return m;
  });

  const cache = new Map();
  const ctx = {
    efimero: (n) => {
      if (!cache.has(`e${n}`)) cache.set(`e${n}`, crearEvento(ident, { kind: KIND_EFIMERO, tags: [['g', run]], content: carga(n, o.carga) }));
      return cache.get(`e${n}`);
    },
    guardable: (i, tipo, tam) => {
      const k = `${tipo}${i}`;
      if (!cache.has(k)) {
        const tags = tipo === 'reg' ? [['g', run]] : [['g', run], ['d', `rc-prueba-${run}-${i}`]];
        cache.set(k, crearEvento(ident, { kind: tipo === 'reg' ? KIND_REGULAR : KIND_DIRECCIONABLE, tags, content: base64Aleatorio(tam) }));
      }
      return cache.get(k);
    },
  };

  let abortar = false;
  process.on('SIGINT', () => {
    console.log('\nInterrumpido: se cierra con lo medido hasta ahora.');
    abortar = true;
  });
  process.on('unhandledRejection', (e) => console.error('unhandledRejection:', e));

  const inicioIso = new Date().toISOString();
  console.log(`Prueba ${run}: ${lista.length} candidatos, ${o.minutos} min, carga ${o.carga} B, ${inicioIso}`);
  await Promise.all(probadores.map((p) => p.preparar()));
  for (const p of probadores) {
    const c = p.conexion;
    console.log(`  ${p.url}: ${p.activo ? `conectado en ${c.A.ms} ms (sesión ${c.A.sesionMs} ms)` : `NO CONECTA (${c.A?.error ?? ''} ${c.B?.error ?? ''})`}`);
  }

  if (o.rafaga) {
    for (let k = 0; k < 20 && !abortar; k++) {
      for (const p of probadores) p.rafaga(100000 + k, ctx);
      await esperar(100);
    }
    await esperar(3000);
  }

  const total = Math.round((o.minutos * 60 * 1000) / PERIODO_MS);
  const inicio = Date.now();
  for (let n = 0; n < total && !abortar; n++) {
    await esperar(Math.max(0, inicio + n * PERIODO_MS - Date.now()));
    for (const p of probadores) p.tick(n, ctx);
    if (n % 30 === 2) for (const p of probadores) p.minuto(Math.floor(n / 30), ctx);
    if (n % 30 === 29) {
      const min = Math.round(((n + 1) * PERIODO_MS) / 60000);
      console.log(
        `  [${min} min] ` +
          probadores
            .filter((p) => p.activo)
            .map((p) => {
              const v = [...p.efi?.values?.() ?? p.vivo.values()].filter((r) => r.fase === 'normal');
              return `${p.url.replace(/^wss?:\/\//, '').split('/')[0]} ${v.filter((r) => r.rec).length}/${v.filter((r) => r.enviado).length}`;
            })
            .join(' · '),
      );
    }
  }
  await esperar(8000); // rezagados
  await Promise.all(probadores.map((p) => p.finalizar(o.limpiar)));
  const resultados = probadores.map((p) => p.resultado());
  probadores.forEach((p) => p.cerrar());

  const informe = {
    run,
    inicio: inicioIso,
    fin: new Date().toISOString(),
    minutos: o.minutos,
    cargaBytes: o.carga,
    node: process.version,
    plataforma: `${process.platform}/${process.arch}`,
    zonaHoraria: Intl.DateTimeFormat().resolvedOptions().timeZone,
    resultados,
  };
  mkdirSync(dirname(o.salida), { recursive: true });
  writeFileSync(o.salida, JSON.stringify(informe, null, 2));
  const rutaEstado = join(RAIZ, 'build', 'relays', `estado-${run}.json`);
  mkdirSync(dirname(rutaEstado), { recursive: true });
  writeFileSync(
    rutaEstado,
    JSON.stringify({ run, creado: inicioIso, sk: hex(ident.sk), nostr: probadores.filter((p) => p.protocolo === 'nostr').map((p) => p.estado()), mqtt: probadores.filter((p) => p.protocolo === 'mqtt').map((p) => p.estado()) }, null, 2),
  );
  console.log(`\n${tabla(resultados)}\n`);
  console.log(`Resultados: ${o.salida}\nEstado para --verificar (retención de días): ${rutaEstado}`);
  process.exit(0);
}

const esPrincipal = process.argv[1] && resolve(process.argv[1]).toLowerCase() === fileURLToPath(import.meta.url).toLowerCase();
if (esPrincipal) {
  main().catch((e) => {
    console.error(e);
    process.exit(1);
  });
}
