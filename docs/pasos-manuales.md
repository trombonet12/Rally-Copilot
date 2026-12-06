# Pasos manuales

> Propósito: lo que solo puede hacer el usuario, y cuándo hace falta · Audiencia: Joan · Actualizado: 2026-12-06 · Relacionado: [obtainium.md](obtainium.md), [play.md](play.md)

Marca `[x]` al terminar cada paso. El agente de desarrollo nunca lee ni imprime los valores de `~/.rallycopilot/`.

## Antes de la primera release (GitHub + Obtainium)
- [x] **Keystore nueva, propia de Rally Copilot** (no la de Sous Chef): `python -I scripts/crear-keystore.py`. Crea
      `~/.rallycopilot/rallycopilot-release.jks` y `release-signing.properties` sin mostrar valores. Si ya existe, no
      la toca. **Haz copia de seguridad** de esa carpeta: sin la clave no se pueden publicar actualizaciones.
- [x] **Secretos de firma en GitHub**: `node scripts/subir-secretos-release.mjs`. Sube `ANDROID_KEYSTORE_BASE64`,
      `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` y `ANDROID_KEY_PASSWORD` a `trombonet12/Rally-Copilot` por stdin
      (hoy viven en el Environment `release`, limitado a `main`: [obtainium.md](obtainium.md) § Firma).
- [x] **Repo público**: con tu permiso (`gh repo edit --visibility public`), después de comprobar que no hay secretos
      en el historial.
- [x] **Push a `main`**: se hace sin pedir permiso cuando el gate y los scripts están en verde (MEMORIA 2026-11-01); dispara el gate y, si cambia `version.properties`, la release.
- [x] **Obtainium** en el móvil: ver [obtainium.md](obtainium.md#configurar-obtainium-una-vez). Joan ya lo usa con las 1.x y las 2.x (confirmar con Joan).

## Material para la voz (cuando lo tengas; se usa en H11)
- [ ] Audios y vídeos de Luis Moya en `voice-lab/data/raw/moya/` y de tramos reales en `voice-lab/data/raw/tramos/`
      (ver [voice-lab/README.md](../voice-lab/README.md)). No se versionan. Se usará solo material existente.
- [ ] Autorización de Luis Moya para clonar su voz, por escrito (no hace falta subirla al repo).

## Móvil (cuando la app esté avanzada; se te avisará)
- [ ] Depuración USB activada y el móvil listado en `adb devices`.
- [ ] Permitir ubicación precisa y notificaciones al arrancar la primera navegación.
- [ ] Permitir el micrófono (`RECORD_AUDIO`) al activar «Copiloto» en Ajustes; sin él la escucha por voz no funciona. También hace falta para el walkie de los grupos.
- [ ] Permitir la cámara al tocar «Escanear» para unirte a un grupo con un QR.
- [ ] Exportar una copia de seguridad (Ajustes > Datos) antes de desinstalar o cambiar de móvil. Lleva tu identidad y las claves de tus grupos sin cifrar: guárdala en un sitio privado ([privacidad.md](privacidad.md) § Copia de seguridad e identidad).
- [ ] Copia de seguridad de `~/.rallycopilot/` (keystore; VERIFICAR si ya está hecha).
- [ ] Si LineageOS limita apps en segundo plano, quitar Rally Copilot de la optimización de batería.

## Antes de cada versión con interfaz nueva
- [ ] Ver las capturas de todo lo nuevo (tema claro y oscuro, 440 dpi, en `docs/capturas/`) y dar el visto bueno antes de
      publicar (`docs/MEMORIA.md`, 2026-12-06). La v2.2 está parada en este paso.

## Grupos y sesión en vivo (v2.0)
- [ ] Probar en el coche con un amigo: invitación por enlace o QR, ranking, «Salir juntos», ceder el liderazgo y radio.
      La sesión con dos móviles reales solo se ha probado en tests ([ESTADO.md](ESTADO.md)).
- [ ] Si algún día pasas de Obtainium a Play en un móvil: exporta antes la copia de seguridad fuera de la carpeta de la
      app ([obtainium.md](obtainium.md) § Obtainium y Play).

## Google Play (activo desde el 2026-12-02)
- [x] App creada en Play Console, primera subida manual del AAB, cuenta de servicio de Sous Chef y variables
      `PLAY_HABILITADO=true` y `PLAY_ESTADO=completed`. Ver [play.md](play.md).
- [x] «Seguridad de los datos», clasificación de contenido (IARC) y contenido generado por usuarios actualizados para la
      v2.0 (2026-12-03).
- [ ] Vídeos de los servicios en primer plano subidos a YouTube como «Oculto» y sus URL pegadas en Play Console
      (`build/promo/fgs/fgs-*.mp4`; VERIFICAR si ya está hecho).
- [ ] 12 testers con la prueba cerrada aceptada durante 14 días para pedir producción ([play.md](play.md) § 5).
- [ ] Revisar la ficha tras cada versión grande: descripción larga, capturas y novedades (`distribution/`).
