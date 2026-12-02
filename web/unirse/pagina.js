import { decodificarInvitacion } from './invitacion.js';

const fragmento = location.hash.slice(1);
const r = decodificarInvitacion(fragmento);
const mostrar = (id) => document.getElementById(id).removeAttribute('hidden');

if (r.ok) {
  // textContent: el nombre se muestra siempre como texto, nunca como HTML.
  document.getElementById('nombre').textContent = r.nombre;
  document.getElementById('abrir').setAttribute('href', `rallycopilot://unirse#${fragmento}`);
  mostrar('valida');
} else {
  document.getElementById('motivo').textContent =
    r.motivo === 'version'
      ? 'Esta invitación es de otra versión de Rally Copilot. Actualiza la app e inténtalo de nuevo.'
      : 'El enlace está incompleto o dañado. Pide que te lo envíen otra vez.';
  mostrar('invalida');
}
mostrar('instalar');
