// Decodifica una invitación `rc1.<b64u>` (contrato v1, docs/investigacion/colaborativo.md).
// No devuelve la clave del grupo: solo comprueba que existe y tiene el formato esperado.

const PREFIJO = 'rc1.';
const B64U = /^[A-Za-z0-9_-]+$/;
const HEX16 = /^[0-9a-f]{16}$/;

function bytesDeB64u(texto) {
  if (!B64U.test(texto)) throw new Error('base64url inválido');
  const relleno = '='.repeat((4 - (texto.length % 4)) % 4);
  const binario = atob(texto.replace(/-/g, '+').replace(/_/g, '/') + relleno);
  return Uint8Array.from(binario, (c) => c.charCodeAt(0));
}

/**
 * @param {string} fragmento texto con o sin la almohadilla inicial
 * @returns {{ok: true, nombre: string} | {ok: false, motivo: 'vacio'|'version'|'corrupto'}}
 */
export function decodificarInvitacion(fragmento) {
  const texto = String(fragmento ?? '').replace(/^#/, '');
  if (!texto) return { ok: false, motivo: 'vacio' };
  const m = /^rc(\d+)\.(.*)$/.exec(texto);
  if (!m) return { ok: false, motivo: 'corrupto' };
  if (`rc${m[1]}.` !== PREFIJO) return { ok: false, motivo: 'version' };
  try {
    const json = new TextDecoder('utf-8', { fatal: true }).decode(bytesDeB64u(m[2]));
    const d = JSON.parse(json);
    if (d === null || typeof d !== 'object' || d.v !== 1) return { ok: false, motivo: 'version' };
    if (typeof d.grupo !== 'string' || !HEX16.test(d.grupo)) return { ok: false, motivo: 'corrupto' };
    if (typeof d.nombre !== 'string' || d.nombre.trim() === '') return { ok: false, motivo: 'corrupto' };
    if (typeof d.clave !== 'string' || bytesDeB64u(d.clave).length !== 32) {
      return { ok: false, motivo: 'corrupto' };
    }
    return { ok: true, nombre: d.nombre };
  } catch {
    return { ok: false, motivo: 'corrupto' };
  }
}
