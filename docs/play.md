# Google Play

> Propósito: pasos para publicar Rally Copilot en Google Play y dejar la subida automática · Audiencia: Joan · Actualizado: 2026-12-06 · Relacionado: [pasos-manuales.md](pasos-manuales.md), [privacidad.md](privacidad.md), [DECISIONES.md](DECISIONES.md)

> **Estado (2026-12-06): Play está activo.** Cada versión menor va a GitHub Release (Obtainium, [obtainium.md](obtainium.md))
> y a Play a la vez: pista interna y promoción a la prueba cerrada (`alpha`). Se activó el 2026-12-02 con la misma
> cuenta de servicio que Sous Chef (secreto `PLAY_SERVICE_ACCOUNT_JSON` en el Environment `release`),
> `PLAY_HABILITADO=true` y `PLAY_ESTADO=completed`. La 2.0.1 (versionCode 528) se promocionó de la interna a la alpha el
> 2026-12-03 y `PLAY_PISTA_CERRADA` volvió a `alpha`; la 2.1.0 también salió a interna y alpha. La 2.2 espera el visto bueno de
> Joan a las capturas ([DECISIONES.md](DECISIONES.md) § v2.2). Producción sigue pendiente de los 12 testers durante 14 días.

## Resumen
El CI (`.github/workflows/android.yml`, adaptado de Sous Chef) genera el APK y el AAB firmados cuando un push a `main`
cambia `version.properties` (o con `workflow_dispatch` + `publicar`). Publica la release en GitHub y, si tiene
credenciales, sube el AAB a la **pista interna** de Play y lo promociona a la **prueba cerrada** (`alpha`). Dar de
alta la app no se puede automatizar: se hizo una vez, a mano, en Play Console (los pasos de abajo quedan como referencia
y para el formulario de «Contenido de la app»).

## Una sola vez, en Play Console
1. **Cuenta de desarrollador**: la misma que Sous Chef.
   - Las cuentas personales nuevas necesitan una **prueba cerrada con al menos 12 testers durante 14 días** antes de
     pedir producción. Para uso propio basta la prueba interna.
2. **Crear la app**: nombre «Rally Copilot», español (España), gratuita. El ID de paquete,
   `app.trombito.rallycopilot`, queda fijado con la primera subida.
3. **Play App Signing**: aceptarlo. La clave de `~/.rallycopilot/` queda como **clave de subida**; Google guarda la de
   firma.
4. **Primera subida, a mano** (la API no puede crear la primera versión de una app nueva):
   1. Prueba > Prueba interna > Crear versión.
   2. Subir el `rally-copilot-<versión>.aab` de la release de GitHub (el mapping de R8 va dentro del AAB).
   3. Pegar las notas de `distribution/whatsnew/whatsnew-es-ES` en «Novedades».
   4. Añadir a Joan como tester y abrir el enlace de participación en el móvil.
5. **Contenido de la app** (menú Política). Se rellena cuando la app use ubicación (H1–H2):
   - Política de privacidad: [privacidad.md](privacidad.md). Valores exactos en «Checklist de Play Console».
   - Seguridad de los datos (desde la v2.0): navegación, notas y tiempos siguen **solo en el dispositivo**; el **audio**
     de las órdenes se reconoce en el móvil (Vosk, sin red). Pero los **grupos de amigos** (opcionales) envían a otros
     usuarios, cifrados de extremo a extremo, los tiempos por celda, la posición durante una sesión en vivo y notas de
     voz. Valores exactos en «Checklist de Play Console» § 3 (Seguridad de los datos, IARC y UGC) y § 4 (qué cambiar a mano).
   - Permisos (el manifest vigente): ubicación precisa y aproximada (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`),
     `FOREGROUND_SERVICE` con los tipos `location` (navegación y sesión en vivo con pantalla apagada), `microphone`
     (`FOREGROUND_SERVICE_MICROPHONE`, la escucha de «Copiloto» con Vosk) y `dataSync` (descargas), `POST_NOTIFICATIONS`,
     `INTERNET` y `ACCESS_NETWORK_STATE`, `RECORD_AUDIO` (órdenes y walkie), `CAMERA` (QR de invitación, no obligatoria:
     `uses-feature` con `required=false`), `NEARBY_WIFI_DEVICES` (`neverForLocation`), `CHANGE_WIFI_MULTICAST_STATE` y
     `ACCESS_LOCAL_NETWORK` (Wi-Fi local de los grupos), y `BLUETOOTH_CONNECT`. **No** se declara
     `ACCESS_BACKGROUND_LOCATION`: el servicio arranca con la app visible. `RECORD_AUDIO` se pide al activar «Copiloto» o
     al usar el walkie; `CAMERA`, al tocar «Escanear».
   - Datos de contacto, público (adultos) y clasificación de contenido: ver «Checklist de Play Console».
6. **Ficha de Play Store** en `distribution/listing/`: icono `graphics/icon-512.png` y gráfico
   `graphics/feature-1024x500.png`, regenerados con `node scripts/ficha-play.mjs` (Chrome headless + Pillow). Textos en
   `es-ES/` y titulares de las capturas en `es-ES/capturas.json` (ver «Checklist de Play Console»).

## Checklist de Play Console
Valores exactos para pegar, en el orden del menú de Play Console. Lo marcado VERIFICAR no está confirmado y se
comprueba en el formulario antes de enviarlo.

### 1. Crear la app
- Nombre: `Rally Copilot`. Idioma predeterminado: español (España). Tipo: **Aplicación** (no juego). Precio: gratuita.
- Categoría: **Mapas y navegación**.
- ID de paquete: `app.trombito.rallycopilot` (fijado con la primera subida). Aceptar Play App Signing.

### 2. Ficha principal de la tienda
| Campo | Valor |
|---|---|
| Nombre de la app (≤ 30) | `distribution/listing/es-ES/title.txt` |
| Descripción breve (≤ 80) | `distribution/listing/es-ES/short-description.txt` |
| Descripción completa (≤ 4000) | `distribution/listing/es-ES/full-description.txt` |
| Icono (512×512) | `distribution/listing/graphics/icon-512.png` |
| Gráfico de funciones (1024×500) | `distribution/listing/graphics/feature-1024x500.png` |
| Capturas de teléfono (8) | `distribution/listing/graphics/phone/01-notas.png` a `08-hoja.png` (1080×1920, enmarcadas). Se rehacen con `bash scripts/video/grabar-clips.sh capturas` (crudas) y `node scripts/ficha-play.mjs --capturas`; titulares en `distribution/listing/es-ES/capturas.json` |
| Vídeo | `build/promo/rally-copilot-promo-1920x1080.mp4` (skill `video-promo`, `node scripts/video/promo.mjs`) subido a YouTube como **Oculto**, no dirigido a niños; se pega la URL `watch?v=` |

### 3. Contenido de la app
| Apartado | Valor |
|---|---|
| Política de privacidad | `https://github.com/trombonet12/Rally-Copilot/blob/main/docs/privacidad.md` |
| Acceso a la app | Toda la funcionalidad es accesible sin credenciales (sin login) |
| Anuncios | No contiene anuncios |
| ID de publicidad | No (la app no lo usa) |
| Público objetivo | Solo 18 años o más |
| Contacto | `trombonet12@trombonet12.es` · `https://www.trombonet12.es/` · «Trombonet12© and Co. Interactive Systems Solutions» |

**Clasificación de contenido (IARC).** Categoría: utilidad o navegación, no juego (VERIFICAR el nombre exacto de la
opción en el cuestionario). Respuestas sugeridas:
- Violencia, sangre, contenido sexual, desnudos, lenguaje soez, drogas, apuestas y miedo: **No** a todo.
- Interacción entre usuarios o contenido generado por usuarios: **Sí** (desde la v2.0: grupos privados por invitación,
  con seudónimos y notas de voz entre miembros; no hay contenido público ni búsqueda de usuarios).
- Comparte la ubicación del usuario con otros usuarios: **Sí** (la posición durante una sesión en vivo, opcional,
  solo con los coches de esa sesión; cifrada de extremo a extremo).
- Compras digitales: **No**. Acceso libre a internet o navegador: **No** (la app no abre páginas web arbitrarias).
- Resultado esperado: apto para todos los públicos, con los avisos de «interacción entre usuarios» y «comparte la
  ubicación»; VERIFICAR. El público objetivo sigue siendo solo mayores de 18 años.

**Seguridad de los datos (v2.0).** Criterio: lo que se procesa solo en el dispositivo y no sale de él no cuenta como
«recopilado»; lo que se envía a otros usuarios sí sale. Respuesta propuesta, pregunta a pregunta:
1. ¿La app recopila o comparte alguno de los tipos de datos obligatorios? **Sí** (solo por los grupos, que son
   opcionales; sin grupos no sale nada, salvo el punto 8).
2. ¿Todos los datos se cifran en tránsito? **Sí**: HTTPS en las descargas y las incidencias, WSS hacia los relays y
   cifrado de extremo a extremo (AES-256-GCM) en todo lo de los grupos, también por Wi-Fi local. VERIFICAR que el
   canal TCP de la Wi-Fi local, que no pasa por la configuración de red de Android, sigue contando como cifrado en
   tránsito; el contenido sí va cifrado.
3. ¿Ofreces una forma de solicitar la eliminación de datos? **No** hay cuentas ni datos en servidor. Respuesta: los
   datos locales se borran al desinstalar; se puede salir de un grupo, y lo enviado a otros móviles no se puede borrar
   (se dice en la política de privacidad).
4. **Ubicación aproximada y precisa: compartida** con otros usuarios (los coches de una sesión en vivo, 2–4), con
   cifrado de extremo a extremo, **opcional** (el usuario debe iniciar o aceptar la sesión), finalidad
   «Funcionalidad de la app». La aproximada cubre el identificador de celda de carretera enviado con los tiempos y,
   por prudencia, las teselas de satélite del IGN (punto 8).
5. **Audio: «Grabaciones de voz o sonido» compartido** con otros usuarios (las notas de voz del walkie, hasta 10 s),
   cifradas de extremo a extremo, **opcional**, finalidad «Funcionalidad de la app». Las órdenes de voz de Vosk **no**
   salen del móvil.
6. **Identificadores: «ID de usuario» compartido** con otros usuarios (la huella de la clave pública, usada como autor
   de las pasadas), opcional (solo con grupos), «Funcionalidad de la app». El seudónimo que elige el usuario
   corresponde a «Nombre» (VERIFICAR si Play lo considera «Nombre» o contenido generado por el usuario): también
   compartido y opcional.
7. **Actividad en la app / otro contenido generado por el usuario:** los tiempos y la curva distancia-tiempo por celda
   se envían al grupo. VERIFICAR la categoría exacta (propuesta: «Actividad en la app > Otras acciones»); compartida con
   otros usuarios, opcional. Sin coordenadas.
8. Teselas de satélite del IGN: la petición lleva la zona del mapa y la IP a un servidor de terceros. Se declara por
   prudencia como ubicación aproximada **compartida** (con el IGN), opcional (solo con la capa de satélite), finalidad
   «Funcionalidad de la app».
9. Información financiera, salud, contactos, mensajes de texto, fotos, vídeos, archivos y calendario: **No**. Los GPX y
   KML se leen solo desde el URI que entrega el usuario; la cámara solo decodifica el QR y no guarda imágenes.
   Identificadores de publicidad o del dispositivo: **No**.
10. Diagnósticos y registros: se guardan en la carpeta externa de la app y no salen del móvil: **no recopilados**.
    El registro de diagnóstico filtra las coordenadas antes de escribir (`RegistroDiagnosticoArchivo`).
11. Descargas de mapas (GitHub), incidencias (DGT, SCT y Trafikoa por el NAP) y la página de invitación: sin datos del
    usuario en la petición; el servidor ve la IP, como en toda conexión. No se declara.
12. Relays Nostr (`relay.primal.net`, `relay.nostr.net`, `nos.lol`): ven IP, horarios y tamaños, no el contenido. Es el
    dato que no controlamos y se dice en la política de privacidad.

Alternativa si Play acepta la exención del cifrado de extremo a extremo (datos que el desarrollador no puede leer):
marcar como **no recopilados** la ubicación, el audio y los identificadores. Es lo que menos declara; **no** usarla sin
confirmar en la ayuda de Play Console ([investigacion/colaborativo.md](investigacion/colaborativo.md) § Consecuencias deja la duda abierta). Hasta entonces, se declara lo de
arriba, que es lo prudente.

**Contenido generado por usuarios (UGC).** Desde la v2.0 hay seudónimos y notas de voz entre usuarios, así que aplica la
política de contenido generado por usuarios de Play (VERIFICAR el texto vigente y si exime a los grupos privados). Lo
que cumple la app:
- Sin contenido público: solo grupos privados por invitación (QR, enlace o archivo); sin búsqueda de usuarios ni de
  grupos, sin mensajes a desconocidos y sin ranking global. Lo que un usuario genera lo ven solo los miembros de su
  grupo y los coches de su sesión.
- Sin contenido que pueda ser ofensivo en el producto: solo seudónimos de hasta 20 caracteres y notas de voz de hasta
  10 s.
- Normas de uso y consecuencias para quien las incumpla: la app tiene una pantalla única de normas (`ui/comunidad/NormasScreen.kt`,
  DECISIONES § v2.0) que se acepta antes de usar los grupos.
- Bloquear a un usuario: desde la v2.2, «Bloquear» a un miembro (solo en el móvil de quien bloquea: oculta su
  clasificación, actividad, coche y radio) y «Regenerar invitación» (grupo nuevo, con clave nueva, para quien se elija);
  además de «Salir del grupo». No hay botón de «informar» a un servidor porque no hay servidor: cada grupo se modera solo
  y se dice así en la política.
- Sin moderación de nuestra parte: no hay servidor ni cuentas; se dice así en la ficha y la política.

**Servicios en primer plano.** Un texto y un vídeo por tipo. Los vídeos son `build/promo/fgs/fgs-<tipo>.mp4`
(`fgs-location.mp4`, `fgs-microphone.mp4`, `fgs-datasync.mp4`) y se suben a YouTube como Oculto; se pega la URL.
| Tipo | Texto de la declaración | Vídeo |
|---|---|---|
| `location` | Rally Copilot es una app de navegación. Al pulsar Empezar o Conducir, un servicio en primer plano mantiene la posición y las notas de voz del copiloto con la pantalla apagada o la app en segundo plano; si el usuario inicia una sesión en vivo con su grupo de amigos, también mantiene el envío cifrado de su posición a los coches de esa sesión. Sin él, las notas, la guía y la sesión se cortarían. Muestra una notificación permanente que el usuario ve y puede detener. | `build/promo/fgs/fgs-location.mp4` subido a YouTube como Oculto |
| `microphone` | Solo si el usuario activa «Copiloto», el servicio escucha la palabra «Copiloto» y la orden siguiente, con la pantalla apagada, para manejar la app con las manos en el volante. El reconocimiento se hace en el móvil y no se guarda ni se envía audio. | `build/promo/fgs/fgs-microphone.mp4` subido a YouTube como Oculto |
| `dataSync` | Descarga de los datos de mapas de Mallorca y de las regiones de España que elija el usuario (archivos grandes y reanudables) con una notificación de progreso. La inicia el usuario desde Mapas offline. | `build/promo/fgs/fgs-datasync.mp4` subido a YouTube como Oculto |

Camino: Contenido de la app > Servicios en primer plano > marcar los tres tipos > pegar el texto y la URL de cada uno.
`ACCESS_BACKGROUND_LOCATION` no se declara porque no se usa.

### 4. Cambios de la v2.0 que tiene que hacer Joan
Se hacían **antes** del push que subía `versionMajor=2`: el CI publica en GitHub y promociona a la prueba cerrada
(`alpha`), y esa versión pasa la revisión de Google con lo que haya declarado. El 2026-12-03 Joan actualizó «Seguridad de
los datos», IARC y UGC y la 2.0.1 pasó a la alpha (DECISIONES § v2.0); el resto de casillas no está confirmado.
Marcar cada paso al hacerlo.
- [ ] **Política de privacidad:** la URL no cambia, pero el texto nuevo (`docs/privacidad.md`) solo es público tras el
  push a `main`. Comprobar la página en GitHub y que Play Console sigue apuntando a ella.
- [x] **Seguridad de los datos** (hecho el 2026-12-03): contenido de la app > Seguridad de los datos > Gestionar > rehacer el formulario con los
  valores de § 3 (ubicación aproximada y precisa compartidas, grabaciones de voz, ID de usuario, nombre y actividad,
  todo opcional y cifrado). Enviar y esperar el aviso de que la declaración es válida.
- [x] **Clasificación de contenido (IARC)** (hecho el 2026-12-03): contenido de la app > Clasificación de contenido > Iniciar un cuestionario
  nuevo; interacción entre usuarios **Sí**, ubicación compartida **Sí**; guardar y aplicar. Anotar el resultado.
- [x] **Contenido generado por usuarios** (hecho el 2026-12-03): leer la política vigente de UGC y confirmar si aplica a grupos privados. Si
  piden sistema de denuncia y bloqueo, apuntarlo en `QUESTIONS.md` y decidirlo antes de publicar en producción.
- [ ] **Servicios en primer plano:** editar el texto de `location` (sesión en vivo) y el de `dataSync` (regiones de España)
  con los de la tabla de § 3. Los vídeos de `fgs-*.mp4` siguen valiendo; si Google pide ver la sesión en vivo, grabar
  un clip nuevo con `scripts/video/grabar-clips.sh`.
- [ ] **Permisos:** la cámara, el micrófono y la red local no piden formulario. Revisar el aviso de Play Console tras
  subir el AAB y contestar a lo que pregunte.
- [ ] **Divulgación destacada de la ubicación:** antes de compartir la posición, la app debe explicar en pantalla qué
  se envía y a quién (VERIFICAR que el diálogo de «Salir juntos» lo hace; si no, añadirlo antes de publicar).
- [ ] **Ficha:** pegar la descripción larga nueva (`distribution/listing/es-ES/full-description.txt`, ≤ 4000) y, si se
  quiere, una captura de grupos. El público sigue siendo 18+; categoría «Mapas y navegación».
- [ ] **Novedades:** `distribution/whatsnew/whatsnew-es-ES` (≤ 500 caracteres) con grupos y España.
- [ ] **Tras subir:** mirar Estado de la política > Problemas; si la revisión de la cerrada rechaza algo, anotarlo en
  `docs/ESTADO.md`.

### 5. Testers de la prueba cerrada (12 × 14 días)
- Para pedir producción con una cuenta personal nueva hacen falta **12 testers con la prueba cerrada aceptada durante
  14 días seguidos** (VERIFICAR el mínimo vigente en Play Console).
- Crear la lista en Prueba > Prueba cerrada > Testers: al menos 12 correos de Google, más el de Joan. Pasar el enlace de
  participación a cada uno; deben aceptarlo y mantener la app instalada los 14 días.
- Cada versión nueva en la cerrada pasa la revisión de Google.
- Cumplidos los 14 días, solicitar el acceso a producción desde el panel de Play Console y responder el cuestionario.

## Subida automática
1. En Google Cloud: cuenta de servicio, *Google Play Android Developer API* activada y clave JSON guardada en
   `~/.rallycopilot/` (nunca en el repo). Se reutiliza la cuenta de servicio de Sous Chef, invitada a esta app.
2. En Play Console > Usuarios y permisos: invitar el correo de la cuenta de servicio, solo para esta app, con permiso
   para **publicar en pistas de prueba**.
3. En GitHub > Settings > Secrets and variables > Actions:
   - secreto `PLAY_SERVICE_ACCOUNT_JSON`: `node scripts/subir-secreto-play.mjs` (comprueba la forma, no imprime valores);
   - variable `PLAY_ESTADO`: `draft` mientras la app esté en borrador; `completed` cuando ya haya salido una versión (hoy `completed`);
   - variable `PLAY_PISTA_CERRADA`: vacía = `alpha`; `ninguna` desactiva la promoción;
   - variable `PLAY_HABILITADO`: `true` para que el job `play` se ejecute (sin ella, solo GitHub Release); hoy `true`.
4. A partir de ahí, cada push a `main` que suba `versionMinor` o `versionMajor` publica en GitHub **y** en Play. El
   push se hace sin pedir permiso cuando el gate y los scripts están en verde (`docs/MEMORIA.md`, 2026-11-01).
5. Parche a mano: workflow «Android» con `workflow_dispatch` en `main` y `publicar=true`.

## Prueba cerrada
- Hoy la promoción a `alpha` es automática en cada versión (`PLAY_PISTA_CERRADA` vacía o `alpha`). Para publicar solo en la
  interna, `PLAY_PISTA_CERRADA=ninguna` (se usó una noche, el 2026-12-03, hasta actualizar los formularios).
- `scripts/play-promocionar.mjs` copia la release de la interna a la cerrada con la API de edits (el mismo AAB no se
  puede subir dos veces). Rechaza `production`. Probar sin tocar Play:
  `PLAY_SERVICE_ACCOUNT_JSON="$(cat <ruta>)" node scripts/play-promocionar.mjs --paquete app.trombito.rallycopilot --version-code <n> --seco`.
- **Reintentar solo la promoción:** si Play falla (p. ej. 503) tras subir el AAB, basta relanzar el job `play`
  (`gh run rerun <id> --failed`). El paso «Comprobar si el versionCode ya está en internal» (`--comprobar`) ve que la
  versión ya está en la interna, salta «Subir el AAB» y sigue con la promoción.
- La prueba cerrada pasa la revisión de Google en cada versión; la interna no.

## Notas de versión
- `distribution/whatsnew/whatsnew-es-ES`: texto para el usuario, máximo 500 caracteres, viñetas «• ». Skill
  `release-notes`, destino `play`.

## Play y GitHub en el mismo móvil
- No se pueden mezclar: Play firma con su clave y las firmas no coinciden. Para cambiar hay que desinstalar y se
  pierden los tramos guardados, salvo que antes se exporte la copia de seguridad (Ajustes > Datos, desde H14b:
  zip con la base). `allowBackup` está desactivado.

## Problemas típicos
- `release` compila y firma con `contents: read` (único job que ve el keystore); `github-release` publica con
  `contents: write` sin keystore; `play` espera a ambos. Si falla `play`, «Re-run failed jobs» lo repite (el AAB se
  guarda 7 días).
- `Only releases with status draft may be created on draft app`: poner `PLAY_ESTADO=draft`.
- `APK specifies a version code that has already been used`: clon superficial (hace falta `fetch-depth: 0`) o versión
  ya subida.
- `The caller does not have permission`: la cuenta de servicio no está invitada o le falta el permiso.
- «El App Bundle contiene código nativo sin símbolos»: informativo. El CI adjunta `native-debug-symbols-<v>.zip`
  cuando el AAB lleva `.so` (MapLibre y sherpa-onnx los traerán).
