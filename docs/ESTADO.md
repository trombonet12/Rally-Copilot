# Estado

> Propósito: estado de la sesión y próxima acción exacta · Audiencia: agentes y Joan · Actualizado: 2026-12-20 · Relacionado: [../ROADMAP.md](../ROADMAP.md), [../QUESTIONS.md](../QUESTIONS.md)

| Campo | Valor |
|---|---|
| Hito | **v2.5** (2026-12-13): repetición 3D en vídeo, iconografía unificada y 11 iconos de posición, descarga por capas, rutas entre comunidades, pasos de peatones y obras diarias, arreglos tras conducir con la 2.4 |
| Estado | **2.5.0 publicada** (GitHub y Play interna/cerrada, 2026-12-13). Siguiente: ROADMAP § v2.6 |
| Último commit | ver `git log -1` |

## Próxima acción
0. **Preflight GO del PR #34 (2026-12-20, commit `37d8fbf5`)** como parche 2.6.x (sin tocar `version.properties`; `:app:imprimirVersion` = 2.6.23 / 629, a publicar con `gh workflow run android.yml --ref main -f publicar=true` tras fusionar): gate completo en el CI del PR (verde en el commit anterior; el de notas, solo docs, se espera verde), humo R8 y gate local de la rama en verde, scripts de assets/docs/hooks y tests de Node (24) en verde; sin migraciones Room (sin cambios en `data/db`); secret scan: sin hallazgos de GitGuardian en el PR; notas de Play `whatsnew-es-ES` actualizadas (417 caracteres ≤ 500); la GitHub Release usa notas autogeneradas; secretos de firma y `PLAY_SERVICE_ACCOUNT_JSON` presentes en el Environment `release`, variables `PLAY_*` revisadas. HUECO: `~/.rallycopilot/release-signing.properties` no está en este servidor (la firma la hace el CI con los secretos).
0. **Preflight GO (2026-12-20, commit `0c384085`)** del PR #33 como **parche 2.6.x** (sin tocar `version.properties`): gate completo, humo R8, scripts de assets/docs/hooks y tests de Node en verde; secretos de firma y Play presentes en GitHub. Tras fusionar: `gh workflow run android.yml --ref main -f publicar=true`. Después, en un PR propio (sin fusionar ni subir versión): **tope absoluto de +15 min (Equilibrada) y +30 min (Curvas)**, **aviso «+X min»** en el chip (Equilibrada/Curvas frente a la Rápida) y **`android.yml` que salta «Subir el AAB» si el versionCode ya está en internal** (`play-promocionar --comprobar`). Además **factor personal calibrado con los 10 viajes recientes** (mediana real/previsto, 0,8–1,5, sin historial 1,0; mínimo del total en la vista previa y en el guiado; ver DECISIONES § v2.6.x; el factor por destino queda pendiente). Gate verde (`ZonasPrivadasTest › borrar` falla suelto por `UncaughtExceptionsBeforeTest`, ya conocido, y pasa solo). Capturas pendientes (Trombito Local, 440 dpi, claro y oscuro): (1) **vista previa de rutas** (planificador tras elegir destino) con Equilibrada/Curvas más lentas que la Rápida: el chip lleva «+X min» bajo la hora de llegada; (2) la misma pantalla con las tres rutas a letra 1,3 para ver que no se corta; (3) **hora de llegada y tiempo en guiado** (cambian de cifra con el factor 1,0 sin historial). Reproducir: `gps-replay` en el emulador (AVD trombito-36), destino a 40+ km por la Ma-13/Ma-10 para que Equilibrada/Curvas salgan más lentas.
0. **PR «rutas y carreteras conocidas»** (rama `fix/rutas-conocidas-sin-tu-camino`, sin fusionar ni subir versión): quita «Tu camino», pondera lo conocido por fracción con topes (+15 % y +8 min de tiempo, +25 % de km), genera hasta 2 candidatas extra forzadas por vías conocidas junto a la rápida (`PasosPorConocidas`) y preselecciona la Rápida. Cambia la interfaz: Joan tiene que ver capturas antes de fusionar (las hace Trombito Local en el emulador, a 440 dpi, tema claro y oscuro): vista previa de rutas (ya sin el chip «Tu camino»; 3 chips Rápida/Equilibrada/Curvas con la Rápida elegida) y la animación «buscando camino» (ya sin la candidata verde). Para confirmar el caso de las 1 h 40 min en el Poco F3 (`docs/informes/2026-12-20-rutas-carreteras-conocidas.md` § 5): `adb pull` de `registros/rally.log` y de `copias/rally-ultima.zip`; las líneas nuevas `conocidas …` del registro dan rápida, base y elegida. QUESTIONS.md sin preguntas abiertas; la de candidatas por vías conocidas la respondió Joan: sí (hecho). Las release de datos conservan solo las 3 últimas: `app/datos-incluidos.properties` se repina al publicar una nueva (ver DECISIONES § v2.6.x).
1. **v2.6** según ROADMAP § v2.6: recoge el feedback de Joan tras conducir con la 2.5 (ya hecho) y los restos menores; la lleva otro worker.
2. Tests inestables en Windows: `InstaladorDatosTest`, `HojaConduccionTest` «mantener pulsados los km», `UncaughtExceptionsBeforeTest` (excepción de corrutina que se cuela entre tests); `test-hooks.sh` falla con `MSYS_NO_PATHCONV=1` exportado.
3. Entorno: desde el 2026-12-18 se trabaja en **Orca IDE** (guía `c:\Github\APPS\GUIA-ORCA.md`, `orca.yaml` en la raíz, reglas comunes en `~/.claude/CLAUDE.md`). `.github/dependabot.yml` repuesto (semanal, minor+patch agrupados) y el PR del grupo Gradle (compileSdk 37.1) listo para fusionar.

## Completado
- 2026-12-20 · Rutas y carreteras conocidas (PR abierto): informe de la causa, «Tu camino» fuera (motor, proveedor, chip, guiado), puntuación por fracción conocida con topes, Rápida siempre preseleccionada, registro `conocidas …`, datos fijados a `datos-2026.12.18-31`.
- 2026-12-18 · Paso a Orca IDE: repos al día, worktrees viejos retirados, capturas v2.2 en `.gitignore`, capa global `~/.claude/CLAUDE.md` y `orca.yaml`.
- 2026-12-13 · **v2.5.0**: ver ROADMAP § v2.5. Revisión independiente por frente y 10 gates.
- 2026-12-11 · **v2.4.0**: ver ROADMAP § v2.4. Auditoría de Fable del Perfil, revisión independiente por frente y 8 gates.
- 2026-12-06 · **v2.2.0** publicada: feedback de Joan tras usar la 2.1 (ver ROADMAP § v2.2 y DECISIONES § v2.2). Arreglos de fondo: pasadas duplicadas (intervalo en epoch, índice único y migración Room v27) y fuga de memoria del `ManejadorCrashes` en los tests. Pipeline de datos: una descarga de España recortada por región en tandas de 4, relieve por trozos, espejo de Maven y `regiones.json` con las 19.
- 2026-12-04 · **v2.1.0**: tarjeta Grupos en Inicio y Regiones siempre visible. Play: 2.0.1 y 2.1.0 en interna y alpha.
- 2026-12-03 · **H37–H47** (v2.0.0), noche desatendida:
  - Rejilla de tramos compartidos por región y celdas cronometradas por debajo, con barrido de los viajes antiguos.
  - Grupos de amigos sin servidor: identidad con clave, invitación por QR y enlace (GitHub Pages), ranking por celda, sincronización por archivo, Wi-Fi local y Nostr (primal, nostr.net, nos.lol).
  - Sesión en vivo de 2–4 coches con fila y avisos, puesto provisional en el HUD, fantasma del líder y walkie con notas de voz.
  - España por comunidades: región como concepto, pipeline en matriz (es-ib y es-base publicados), mapa de España tocable, mapa multirregión, incidencias SCT y Trafikoa.
  - Play activado (1.9.2 en interna y alpha); bandera de salida y menú sin cortes a 440 dpi.
- 2026-12-02 · **H33–H36** (v1.9.0), tras la prueba de la v1.8.0 y la planificación colaborativa con Fable:
  - Salida siempre con semáforo de 5 luces y voz; el viaje se graba desde la salida; con ruta, cuenta atrás sola.
  - Dos fantasmas mini Trombito (récord y media sintética) con delta «Ø» y bocadillos faltones.
  - Tramos de vía que crecen (tabla `pasada_sector`, Room v24) y viajes solo como historial (filtro «Viajes»).
  - Secciones continuas en ruta guiada con fantasma ideal.
  - Interruptores y órdenes de voz de resaltos y rasantes; el mapa respeta los avisos apagados.
  - Sin rasantes falsos bajo puentes y rotondas elevadas; sin «y» colgante; DGT cada 10 min.
  - Trombito animado y logo animado al arrancar; modo notas siempre a mano.
  - Plan 2.x serverless (grupos de amigos, sesión en vivo, walkie) y apertura a España: H37–H47.
- 2026-11-25 · **H12a** (ficha y vídeo de Play, sin versión nueva):
  - textos de la ficha, `docs/privacidad.md` y checklist de Play Console en `docs/play.md`;
  - 8 capturas enmarcadas (`scripts/ficha-play.mjs --capturas`) grabadas en Sa Calobra;
  - vídeo promocional con Remotion (`video/`, skill `video-promo`), 31,6 s, música CC0 y la voz del copiloto;
  - grabación repetible en el emulador (`scripts/video/grabar-clips.sh`, scrcpy con audio) y clips para las declaraciones de servicios en primer plano.
- 2026-11-23 · **H29a–H32** (v1.8.0):
  - Mapa:
    - todo se puede tocar y explica qué es: radares fijos y de tramo, incidencias con «DGT hace X min», notas y banderas;
    - la hoja del copiloto va en dos pestañas con «?»;
    - las tarjetas del mapa van en carbón.
  - Visual:
    - piezas comunes WRC;
    - Trombito saludando, con bandera y dormido;
    - Inicio con «Última salida» pulsable y «Repetir»;
    - análisis, editor, Mapas offline (relieve con datos móviles), vista previa con barra de curvas y llegada, ayudas en chips y hoja de «Reconocer».
  - Carrete: solo muestra la distancia que falta.
  - Destinos recientes en chips.
  - Datos:
    - Room v22 con `llegadaEstimadaS`;
    - restaurar una copia ya no daña los mapas;
    - dos pasadas por el mismo trozo;
    - troceado sin esperar al migrador.
  - Tramos de vía:
    - emparejados por geometría, con sentido estable;
    - nombre por el pueblo más cercano a la meta o por el rumbo.
  - Perfil:
    - tablero de conclusiones con récords de verdad y media en marcha;
    - temporada con nivel de piloto, hitos, carné, vitrina y resumen del mes compartible.
  - Mis carreteras: mapa de calor y ficha por carretera.
  - Capturas en [capturas/h26-h29/](capturas/h26-h29/).
- 2026-11-23 · **H26–H29** (v1.7.0), tras la prueba en coche de la v1.6.0:
  - Voz:
    - con los cruces desactivados, los giros ya no dicen «cruce»;
    - la parada alcanzada tampoco.
  - Rutas: iguales por geometría, al menos dos alternativas distintas y sin chips repetidos.
  - Incidencias:
    - la DGT aporta km, sentido, municipio, carriles, límite y comentario;
    - al tocarlas sale el bocadillo con el detalle, también con el mapa en movimiento.
  - Mapa:
    - grado de la curva en el ápice y mini iconos de aviso en los próximos 1,5 km;
    - tramos conocidos en ámbar con banderas y «Fin de tramo» en el HUD;
    - fantasma visible en modo claro;
    - sin el cartel «Esperando conexión»: el relieve espera WiFi y Mapas offline lo dice;
    - la hoja ya no tiene asa falsa y la lupa abre el teclado.
  - Resumen del viaje al terminar, y desde el detalle del tramo.
  - Ajustes en una columna con 8 categorías.
  - Auditorías de Fable:
    - Mis tramos y Perfil ([2026-11c](auditoria/2026-11c-perfil.md));
    - menú y pantallas ([2026-11d](auditoria/2026-11d-pantallas.md)).
  - Piezas comunes WRC.
  - Poses de Trombito elegidas por Joan.
  - Capturas en [capturas/h26-h29/](capturas/h26-h29/).
- 2026-11-14 · **H22–H25** (v1.6.0), tras la prueba en coche de la v1.5.0:
  - Interfaz: banner de maniobra un 33 % más pequeño; velocidad compacta con el coche justo encima; botones fijos de 56 dp; sin barra de búsqueda en marcha.
  - Búsqueda: direcciones y coordenadas copiadas de Google, Plus Codes y nombres en castellano y catalán.
  - GPS: fused en alta precisión (el GPS no fijaba).
  - Datos: copia automática y registro de diagnóstico en la carpeta de la app.
  - Tramos: panel único con fantasma también en los subtramos; tramos de vía por carretera, con el km estimado («~») y el sentido, y migración de los viajes ya guardados (Room v21).
  - Llegada: aprendida del ritmo real y corregida en vivo, también en los atascos.
  - Mapa: capa de calor por uso o velocidad media.
  - Rutas: preferencia por las carreteras conocidas.
  - Mis tramos: pestañas Viajes y Carreteras.
  - Auditoría con Fable en 4 áreas, en [auditoria/2026-11b.md](auditoria/2026-11b.md), con los HIGH y casi todos los MEDIUM arreglados.
  - Sin límite fijo de subagentes.
- 2026-11-08 · **H16–H21** (v1.5.0): simplificado y confianza de posición con pausa y relectura, «nota mal», fantasma suavizado y óptimo teórico, «límite» al entrar en un tramo, llamadas encadenadas con espera según la velocidad (revisión opus aplicada), editor completo y recce en dos pasadas, ruta Rápida/Equilibrada/Curvas, intercom del casco con permiso y ajustes, tema «Día y noche» por defecto, atajos y widget, Mis carreteras, trip y «dónde estoy» con punto kilométrico (`datos-2026.11.08-17`). Presupuesto de subagentes a 2 puntos. Secretos de firma solo en el Environment `release`. Capturas en [capturas/h16-h21/](capturas/h16-h21/).
- 2026-11-08 · **H15b** (v1.4.0): tras la prueba en coche de la v1.3.4: ajuste al camino sin saltar a la calle de debajo ni girar sin rumbo, media del radar de tramo en modo libre, recentrar visible en marcha y vuelta al seguimiento a los 10 s, coche por encima de la píldora, cruces y puentes apagados de base (Room v19), y **subtramos** (cualquier trozo ≥ 1 km de un tramo guardado, con delta en vivo, voz, tarjeta y lista en el detalle). Capturas en [capturas/h15b/](capturas/h15b/).
- 2026-11-07 · Prueba en el móvil de Joan (v1.3.2 → v1.3.4): copia exportada, migración a v18 sin pérdidas, «0,0 km» cortado y atrás sin confirmar arreglados. Secretos en el Environment `release` limitado a `main` (la v1.3.4 firmó desde ahí).
- 2026-11-07 · **H15**: auditoría de 7 perfiles ([auditoria/2026-11.md](auditoria/2026-11.md)) y todos sus arreglos: aviso de GPS sin repeticiones, canal de voz con prioridad, alertas de velocidad detrás de las notas, posición única, Room v17–v18, APK sin x86_64 ni idiomas de espeak y con Sharvard y relieve bajo demanda, firma en paso aparte, exportar tramos en GPX, interfaz (✕ con segundo toque, botones de 64 dp, píldora que crece hacia arriba), relieve con solo curvas cada 100 m, geometría común en `:motor`, cobertura, lint estricto y humo del release. Capturas en [capturas/h15/](capturas/h15/).
- 2026-11-07 · **H14** (v1.2.0): curvas por rumbo, rotondas, puentes, radares a 15 s, salida manual, copia exportable, rediseño WRC, voz ampliada, tutorial y Casa. Capturas en [capturas/h14/](capturas/h14/).
- 2026-11-03 · **H13** (v1.1.0): notas por grados de giro.
- 2026-10-28 · Herencia de Sous Chef/Trombito analizada y documentada ([HERENCIA.md](HERENCIA.md)).
- 2026-10-28 · CLAUDE.md, memoria del proyecto ([MEMORIA.md](MEMORIA.md) + skill `recordar`), memoria personal (presupuesto de subagentes, push con permiso, sin coautoría).
- 2026-10-28 · `.claude/`: settings (push en `ask`), hooks de secretos y lint con 88 pruebas, 40 skills (37 adaptadas + `hito`, `registrar-decision`, `recordar`, `gps-replay`), 18 agentes (+ `copiloto-reviewer`).
- 2026-10-28 · Esqueleto Android `:app` + `:motor`, tema oscuro, inicio provisional tipo menú de juego; CI (gate + R8, release firmada, GitHub Release, Play interna → prueba cerrada).
- 2026-10-28 · Logo: Trombito con casco jet rojo y micrófono de intercomunicador (segunda versión; la primera, blanca con visera, la rechazó Joan). Icono adaptativo, monocromo, de notificación y gráficos de Play.
- 2026-10-28 · Investigaciones de §8 en [investigacion/](investigacion/) y resumen en [DECISIONES.md](DECISIONES.md); 16 preguntas en [QUESTIONS.md](../QUESTIONS.md).
- 2026-10-28 · Respuestas de Joan a las 18 preguntas registradas en DECISIONES.md, QUESTIONS.md y ROADMAP.md. Casco más cuadrado. Licencia GPL-3.0 + README. Distribución por GitHub Release + Obtainium; Play pospuesto (`PLAY_HABILITADO`). `scripts/svg-a-vector.py` para regenerar los iconos.
- 2026-10-28 · Keystore nueva en `~/.rallycopilot/`, secretos de firma en GitHub, push y repo público (con permiso de Joan). Primera release **v0.1.11** publicada por `workflow_dispatch` (APK + AAB + checksums), lista para Obtainium.
- 2026-10-28 · `scripts/gps-replay.mjs` + traza real de la Ma-2141 ([rutas/](rutas/)), verificado en el emulador; `voice-lab/README.md` con dónde dejar el material de voz.
- 2026-10-28 · **H1**: PRs #1 y #2 del bot de dependencias fusionados (con permiso). Repo público [`trombonet12/rally-copilot-data`](https://github.com/trombonet12/rally-copilot-data) con workflow mensual (decidir → build sin token → publicar) y release `datos-2026.10.28-2`. Motor: manifest, plan de descarga, vías/límites, velocidad. App: MapLibre 13.6.1, Room, WorkManager, descarga reanudable verificada, GPS sin GMS, mapa vectorial/satélite, velocidad y límite, Mapas offline, Ajustes/Acerca de. Revisión de seguridad aplicada. Capturas en [capturas/h1/](capturas/h1/).

- 2026-11-02 · **H10**: Ajustes con vista previa, hoja de copiloto, tema claro con mapa claro, notas grandes, menú simplificado, Room v12. Capturas en [capturas/h10/](capturas/h10/).
- 2026-11-02 · **H9**: importar GPX/KML, dibujar rutas, satélite z18 en corredor y zona manual z18–19.
- 2026-11-02 · **H8**: órdenes de voz offline (Vosk con gramática), notas editadas que prevalecen, edición en el mapa y en el tramo, reconocimiento, sectores arrastrables (Room v9–v10).
- 2026-11-02 · **H7**: análisis de cada pasada (sectores, gráficos, mapa coloreado, repetición), Mis tramos, perfil del piloto, Room v8. Capturas en [capturas/h7/](capturas/h7/).
- 2026-11-01 · **H6**: tramos y cronometraje (motor tramos/, Room v7, delta por voz en Completo, HUD de retransmisión, tarjeta de meta); «Ir aquí» y búsqueda durante el guiado. Capturas en [capturas/h6/](capturas/h6/).
- 2026-11-01 · **H5B**: gestos de girar/inclinar, buscador por palabras (índice `datos-2026.11.01-10`), mantener pulsado con Ir aquí / Añadir parada, rutas con paradas (Room v6), panel compacto parado. Capturas en [capturas/h5b/](capturas/h5b/).
- 2026-11-01 · **H5**: radares DGT + OSM (fijos, tramo, zonas móviles) dentro del APK, incidencias DATEX II de la DGT con caché y antigüedad, alertas por voz y banner animado, exceso +10 % como pastilla roja, media de tramo, incidencias en el mapa; revisión de seguridad aplicada. Capturas en [capturas/h5/](capturas/h5/).
- 2026-11-01 · **H4**: el copiloto habla (sherpa-onnx 1.13.8, voces Piper int8 davefx/sharvard, frases sintetizadas por adelantado y cacheadas, ducking), cuatro modos, voz elegida en el primer uso, Room v5. Peticiones de Joan: ubicación bajo techo, todo menos el satélite dentro del APK (siembra), satélite z17 (`datos-2026.11.01-8`), flecha y rumbo pegados a la carretera. Capturas en [capturas/h4/](capturas/h4/).
- 2026-10-31 · **H3**: motor de notas completo y calibrado con `copiloto-reviewer`, `vias-notas` (datos-2026.10.31-6), notas en vivo en guiado y libre, franja de notas, ajustes de anticipación y simplificadas (Room v4), «Seguir a», pantalla de conducción rediseñada (mapa inclinado, botones abajo, horizontal compacto). Capturas en [capturas/h3/](capturas/h3/).
- 2026-10-31 · **H2**: navegación offline completa (Valhalla en el dispositivo, búsqueda, coordenadas y enlaces —los cortos con red—, Más rápida/Sinuosa, banner WRC con 3 variantes elegibles —B por defecto—, pie con llegada/tiempo/km, recálculo y sentido contrario, modo libre automático que graba el recorrido, servicio en primer plano) y mapa a gusto de Joan (menú de capas con iconos, relieve y curvas MDT05, zoom por velocidad, brújula, 4 iconos de posición, placas por matrícula en mapa y panel, pantalla encendida). Icono de la app centrado. Room v3. Revisión opus aplicada. Datos `datos-2026.10.31-5`. Capturas en [capturas/h2/](capturas/h2/).
## Entorno
| Pieza | Valor |
|---|---|
| JDK | 21 (`C:/Program Files/Microsoft/jdk-21.0.12.101-hotspot`, vía `~/.gradle/gradle.properties`); el `java` del PATH es 1.8 |
| Android SDK | `%LOCALAPPDATA%/Android/Sdk`; `local.properties` con `python -I scripts/preparar-local-properties.py` |
| Emulador | AVD `trombito-36` (compartido con los hermanos) y `rally-sin-gms-36` (`android-36/default`, sin GMS, puerto 5556) |
| Otros | Node ≥ 22, Python 3.12 (su almacén de certificados está caducado: usar `curl` para descargas), Chrome para `ficha-play.mjs`, actionlint vía WinGet |

## Tests
- Gate (H15b, 2026-11-08): verde, ≈ 2 100 tests JVM de app; emulador con la Ma-15 (media del tramo, subtramos, recentrar).
- Gate (H15, 2026-11-07): `ktlintCheck detekt lintDebug testDebugUnitTest :motor:test assembleDebug :app:minifyReleaseWithR8 :motor:koverVerify` + `humo-release.mjs` en verde; ≈ 2 000 tests JVM de app y ≈ 1 050 del motor; cobertura de líneas 99 % motor y 84 % app; hooks 88 OK; scripts 31 OK.
- `assembleRelease` sin firma → falla con «Release sin firma: faltan las variables RALLY_*» (esperado).
- Scripts: `check-claude-assets`, `gen-claude-index --check`, `check-docs`, `test-hooks` (88 OK), `node --test` de `play-promocionar` (11) y `gps-replay` (8) → verde. `actionlint` sin errores.
- Emulador: APK debug instalado; inicio, icono y splash verificados con capturas; `gps-replay` fija la posición `gps` en la Ma-2141.
- H4 (2026-11-01): gate verde (≈ 650 tests JVM de app y > 600 del motor); emulador `trombito-36`: instalación limpia en modo avión con datos sembrados, voz real con sherpa (≈ 2,6 s la primera síntesis), Ma-2141 a 60 km/h con notas a 83–100 m, mapa girando con la carretera.
- H3 (2026-10-31): gate verde con 519 tests JVM de app y 463 del motor; scripts y hooks (88 OK) en verde. Emulador `trombito-36` y `rally-sin-gms-36`: guiado y libre con notas, Seguir a tras `force-stop`, horizontal, ajustes.
- H2 (2026-10-31): gate verde con 398 tests JVM de app y 233 del motor; scripts y hooks (88 OK) en verde. Emulador `trombito-36` y `rally-sin-gms-36`: rutas, búsqueda, guiado por la Ma-2141, pantalla apagada 6 min, capas, iconos, placas, galería WRC, horizontal.
- H1 (2026-10-28): gate verde con 174 tests JVM de app y 82 del motor; `rally-copilot-data`: 5 tests de scripts + actionlint. Emulador `trombito-36` y `rally-sin-gms-36`: descarga real, corte de WiFi y reanudación, modo avión, Ma-2141 a 50 km/h con límite 90/30/sin dato, satélite, horizontal y spike `mbtiles://`.

## Problemas conocidos
- Windows MAX_PATH (260): Robolectric crea bases en directorios temporales con el nombre del test; nombres de base largos dan SQLITE_CANTOPEN intermitente. Usar nombres cortos (`m.db`).
- El icono adaptativo debe quedarse en `mipmap-anydpi-v26`: con `mipmap-anydpi` el release no enlaza (`@mipmap/ic_launcher` not found).
- `gradlew` debe estar en git como ejecutable (`git update-index --chmod=+x gradlew`); si no, el CI falla con «Permission denied».
- Overpass API da 502/504 a menudo: reintentar con `--max-time` o usar otro espejo.
- En modo desatendido no se puede ejecutar en el PC código de terceros (compilar Planetiler, `npm install`): todo eso va en Actions del repo de datos.
- Git Bash reescribe rutas tipo `/data/local/tmp` en `adb`: usar `MSYS_NO_PATHCONV=1`. En Git Bash no hay `pkill`: parar `gps-replay` con PowerShell (`Stop-Process`).
- `GITHUB_TOKEN` dio 403 al crear la release tras un job de más de 1 h; por eso la publicación va en un job aparte.
- `mbtiles://` en MapLibre solo con ruta absoluta (no `file://`).
- La etiqueta «MAR BALEAR» de Protomaps cae dentro de la isla (dato de Natural Earth); cosmético.
- APK release solo arm64 (167 MiB tras H15); el debug lleva también x86_64 para el emulador. Los tests JVM usan 2 GB de heap.
- Un solo Gradle a la vez en el árbol: dos agentes en paralelo rompen cachés (KSP, resultados binarios de tests, `.descargas/*.parte` bloqueados en Windows); reintentar.
- El GPS del emulador da rumbo 0 con ±30°: la app lo ignora (precisión > 20°) y usa el del movimiento.

- `gps-replay`: al acabar la traza el emulador sigue repitiendo la última posición con velocidad; para simular GPS perdido, `adb shell cmd location set-location-enabled false`.
- `adb shell input text` no teclea acentos (buscar «Soller»).
- `Log.w` se conserva en release: no registrar nunca coordenadas ni URLs (solo el tipo de excepción).
## Decisiones recientes
- Ver [DECISIONES.md](DECISIONES.md) § v2.5 (tras conducir con la 2.4, 2026-12-13) y § Entorno (Orca, 2026-12-18).

## Dudas abiertas
- [QUESTIONS.md](../QUESTIONS.md): ninguna abierta (todas cerradas el 2026-12-18).

## Pendiente del usuario
- Nada por ahora. Su feedback de la 2.5 (conducir) ya está recogido en la v2.6.

## Archivos importantes
`CLAUDE.md` · `ROADMAP.md` · `QUESTIONS.md` · `docs/DECISIONES.md` · `docs/HERENCIA.md` · `docs/MEMORIA.md` · `docs/investigacion/` · `app/build.gradle.kts` · `.github/workflows/android.yml`

## Próxima acción exacta
- **Agente:** v2.5.0 publicada; seguir con ROADMAP § v2.6 (en curso en otro worker) y fusionar el PR de Dependabot del grupo Gradle una vez el principal lo suba.
