import { test } from 'node:test';
import assert from 'node:assert/strict';
import { decodificarInvitacion } from '../web/unirse/invitacion.js';

const b64u = (b) => Buffer.from(b).toString('base64url');
const clave = b64u(Buffer.alloc(32, 7));
const invitacion = (obj) => 'rc1.' + b64u(JSON.stringify(obj));

test('invitación válida, con nombre unicode y fragmento con #', () => {
  const t = invitacion({ v: 1, grupo: '0123456789abcdef', nombre: 'Tramuntana ñ <b>', clave });
  for (const f of [t, '#' + t]) {
    const r = decodificarInvitacion(f);
    assert.deepEqual(r, { ok: true, nombre: 'Tramuntana ñ <b>' });
    assert.equal(JSON.stringify(r).includes(clave), false, 'no devuelve la clave');
  }
});

test('otra versión', () => {
  assert.equal(decodificarInvitacion(invitacion({ v: 2, grupo: '0123456789abcdef', nombre: 'x', clave })).motivo, 'version');
  assert.equal(decodificarInvitacion('rc2.' + b64u('{}')).motivo, 'version');
});

test('corrupto o vacío', () => {
  assert.equal(decodificarInvitacion('').motivo, 'vacio');
  assert.equal(decodificarInvitacion('hola').motivo, 'corrupto');
  assert.equal(decodificarInvitacion('rc1.!!!').motivo, 'corrupto');
  assert.equal(decodificarInvitacion('rc1.' + b64u('no es json')).motivo, 'corrupto');
  assert.equal(decodificarInvitacion(invitacion({ v: 1, grupo: 'zz', nombre: 'x', clave })).motivo, 'corrupto');
  assert.equal(decodificarInvitacion(invitacion({ v: 1, grupo: '0123456789abcdef', nombre: 'x', clave: 'AAAA' })).motivo, 'corrupto');
});
