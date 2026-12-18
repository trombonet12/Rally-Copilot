# Roadmap

> Propósito: plan de Rally Copilot por hitos, con alcance, criterios de aceptación, tests y estado · Audiencia: Joan y agentes · Actualizado: 2026-12-06 · Relacionado: [docs/DECISIONES.md](docs/DECISIONES.md), [QUESTIONS.md](QUESTIONS.md), [docs/ESTADO.md](docs/ESTADO.md)

Hitos en orden de dependencia, basados en la propuesta del prompt (§9) y refinados. Cada hito termina con el gate en
verde, ROADMAP y ESTADO actualizados, y las dudas acumuladas presentadas a Joan. Skill `hito` para arrancar, planificar
y cerrar. Los cambios respecto a la propuesta original están al final.

## H0 — Preparación

### Objetivo
Dejar el proyecto listo para programar: herencia, gobierno, esqueleto Android, CI de release y Play, logo, plan e
investigaciones previas.

### Alcance
- `docs/HERENCIA.md`, `CLAUDE.md`, `docs/MEMORIA.md` + skill `recordar`, skills/agentes/hooks adaptados.
- Esqueleto `:app` + `:motor` con tema oscuro por defecto e inicio provisional; CI (gate, release, Play); logo.
- `ROADMAP.md`, `docs/DECISIONES.md`, `QUESTIONS.md`, investigaciones de §8 en `docs/investigacion/`.
- Herramientas de prueba: `scripts/gps-replay.mjs` + traza real de Mallorca; carpeta `voice-lab/`.
- Fuera: cualquier funcionalidad de producto.

### Criterios de aceptación
- [x] Gate en verde: `./gradlew ktlintCheck detekt lintDebug testDebugUnitTest :motor:test assembleDebug :app:minifyReleaseWithR8`.
- [x] `check-claude-assets`, `gen-claude-index --check`, `check-docs`, `test-hooks`, tests de scripts en verde; `actionlint` sin errores.
- [x] APK debug instalado en el emulador `trombito-36`: icono adaptativo, splash y tema oscuro correctos (captura).
- [x] `gps-replay` mueve la posición del emulador por una traza real de Mallorca.
- [x] Commits locales en Conventional Commits en español, sin coautoría y sin push.

### Tests
- `PuntoGeoTest` (motor), `DomainDependencyRuleTest`, `ContrastTest`, `InicioScreenTest`, `LimpiezaComposeTest`.
- `scripts/gps-replay.test.mjs`, `scripts/play-promocionar.test.mjs`, `scripts/test-hooks.sh`.

### Estado
completado (2026-10-28) · Depende de: — · Dudas: todas las de [QUESTIONS.md](QUESTIONS.md)
<!-- Hecho: ver docs/ESTADO.md § Completado. Pendiente: pasos de Joan en docs/pasos-manuales.md (keystore, secretos, Play Console). -->

## H1 — Mapa base offline

### Objetivo
Ver Mallorca en vectorial y satélite sin conexión, con la posición GPS, la velocidad actual y el límite de la vía.

### Alcance
- Librería de mapas y formatos según [DECISIONES § Mapas](docs/DECISIONES.md#mapas-y-teselas): vista vectorial (OSM) y satélite (PNOA del IGN), cambio entre ambas, atribuciones en Acerca de (no sobre el mapa, decisión de Joan).
- Paquete de datos de Mallorca según [DECISIONES § Datos](docs/DECISIONES.md#datos-de-mallorca), desde el repo público `rally-copilot-data` (Actions mensual): descarga en el primer uso con progreso, reanudable, verificación por hash; al abrir la app comprueba si hay datos nuevos, los baja con WiFi y avisa.
- Satélite por niveles: base z≤16 de toda la isla empaquetada en el repo de datos; caché con límite de espacio (2 GB por defecto), «solo WiFi» (activado por defecto) y borrado (pantalla mínima de Mapas offline; el pulido va en H10). El corredor z17–18 y la zona manual z18–19 quedan para H9, cuando existan rutas y tramos.
- Ubicación (sin Google Play Services) con permisos y explicación; velocidad actual siempre visible y límite (`maxspeed` de OSM sobre la vía más cercana) cuando OSM lo tiene; **sin dato, no se muestra límite**.
- Orientación vertical y horizontal.
- Room entra aquí (estado de descargas y ajustes) con su skill.
- Fuera: rutas, navegación, notas.

### Criterios de aceptación
- [x] En modo avión, con el paquete descargado, el mapa vectorial y el satélite z≤16 se ven en toda Mallorca (capturas en `docs/capturas/h1/`: vista de la isla, Palma, Serra de Tramuntana).
- [x] Con `gps-replay` por la Ma-2141 a 50 km/h, la app muestra ~50 km/h y el límite de la vía en cada tramo con `maxspeed`; en los que no lo tienen, no muestra ninguno (90 y 30 en el Nus de sa Corbata, sin señal en Cals Reis; contrastado con el archivo de vías).
- [x] Funciona en un emulador sin Google APIs (el móvil de Joan es LineageOS sin GMS): AVD `rally-sin-gms-36` (`android-36/default`), sin paquetes de GMS ni Play Store; descarga, mapa, velocidad y vía.
- [x] Atribuciones de OSM e IGN en Ajustes > Acerca de (sin atribución sobre el mapa: decisión de Joan 2026-10-28).
- [x] La descarga se reanuda tras cortar la red y respeta «solo WiFi» y el límite de espacio (emulador: WiFi cortada a 118 MB → «Esperando WiFi» con 5G → reanuda con Range desde 118 MB; límite de espacio con tests Robolectric).

### Tests
- Motor: búsqueda de la vía más cercana a un punto y del límite aplicable (fixtures OSM pequeñas).
- Robolectric: gestor de descargas con un servidor falso (reanudación, hash, límite de espacio).
- Emulador: `gps-replay` de la Ma-2141 y captura de velocidad y límite.

### Estado
completado (2026-10-28) · Depende de: H0 · Dudas: 4 nuevas en QUESTIONS.md § Abiertas en H1
<!-- Hecho: repo público rally-copilot-data con workflow mensual (decidir/build sin token/publicar) y release datos-2026.10.28-2 (vectorial 32,6 MB, estilo 1 MB, vías 2,2 MB, satélite PNOA z0–16 364 MB); MapLibre 13.6.1 con pmtiles://file:// (vectorial y ráster) y spike de mbtiles:// (solo ruta absoluta); motor: manifest, plan de descarga, vías, límites y velocidad (82 tests); app: Room, WorkManager, descarga reanudable verificada, GPS sin GMS, vía actual, mapa, Mapas offline, Ajustes/Acerca de (174 tests); revisión de seguridad opus aplicada. Pendiente: corredor z17–19 en H9 (mbtiles), aviso de datos nuevos solo probado con tests (no hay segunda release real), confirmar en el móvil de Joan con GPS real. -->

## H2 — Navegación offline y mapa a tu gusto

### Objetivo
Navegación giro a giro completa sin conexión (búsqueda, rutas, recálculo, pantalla apagada) y el mapa ajustado a lo que
pidió Joan al ver H1: capas con iconos, relieve, zoom automático, icono de posición, placas de carretera reales y
cartelería de maniobras estilo WRC.

### Alcance
- **Mapa**:
  - Menú de capas con iconos (sin textos): base Mapa/Satélite e interruptor de **relieve + curvas de nivel**.
  - Botón rumbo arriba / norte arriba.
  - **Zoom automático según la velocidad**, con ajuste más cerca / más lejos en Ajustes; pellizcar lo pausa unos segundos.
  - **Icono de posición sin círculo**, elegible entre flecha simple, flecha WRC, coche de rally y casco de Trombito.
  - **Números de carretera en placas con los colores oficiales** de su red.
  - Pantalla siempre encendida con el mapa delante.
  - Diálogo de gasto de datos al desactivar «Solo con WiFi».
- **Datos** (`rally-copilot-data`): teselas Valhalla 3.9.1, índice de búsqueda (SQLite FTS), relieve (raster-dem) y curvas de nivel; estilos con capas de relieve y placas.
- **Enrutado** según [DECISIONES § Enrutado](docs/DECISIONES.md#enrutado-offline): valhalla-mobile 0.6.4; Ferrostar solo si el spike lo justifica.
- **Búsqueda**: barra «¿A dónde?» sobre el mapa con lugares, calles y POIs de OSM, y además coordenadas y enlaces de OSM/Google Maps pegados.
- **Rutas**: «Más rápida» y «Sinuosa» (penaliza autovías); vista previa con tiempo y distancia; Empezar/Terminar; recálculo al salirse.
- **Pantalla de navegación**:
  - Banner de maniobras con **estética de los juegos de WRC** (familia de iconos propia, reutilizable para las notas de H3/H4), con la siguiente maniobra.
  - Pie con hora de llegada, tiempo y km restantes.
  - Frases de copiloto («cruce, derecha, Ma-10») y el texto de Valhalla como respaldo.
- **Modo libre** sin destino: seguir la vía y grabar el recorrido.
- **Servicio en primer plano** de ubicación con notificación (`ic_stat_rally`), arrancado al pulsar Empezar/Conducir; sigue con la pantalla apagada. Sin ubicación en segundo plano.
- Fuera: voz (H4), notas (H3), cronometraje (H6).

### Criterios de aceptación
- [x] Ruta Palma → Sa Calobra calculada en modo avión en < 3 s en el emulador.
- [x] Con `gps-replay` saliéndose de la ruta, recalcula en < 5 s.
- [x] Con la pantalla apagada 5 min durante una navegación simulada, el servicio sigue y la posición avanza (logcat).
- [x] Buscar «Sóller» o «Cala Figuera» devuelve resultados sin conexión; pegar `39.83,2.81` o un enlace de Google Maps lleva a ese punto.
- [x] La ruta «Sinuosa» Palma → Sóller sube por el Coll de Sóller en lugar de ir por el túnel.
- [x] Menú de capas solo con iconos; relieve y curvas visibles en la Serra en modo avión.
- [x] El zoom se aleja al pasar de 30 a 90 km/h en `gps-replay` y respeta el ajuste.
- [x] Los 4 iconos de posición, sin círculo, elegibles en Ajustes.
- [x] Placas Ma-/AP-/A- con los colores oficiales de su red (según `docs/investigacion/carteleria.md`).
- [x] Banner de maniobras estilo WRC; capturas de las variantes para que Joan elija.
- [x] Todo funciona también en `rally-sin-gms-36`.

### Tests
- Motor (TDD): zoom por velocidad, enlaces y coordenadas, polyline6 y restantes/ETA, salida de ruta (umbral, tiempo y sentido contrario), frases de maniobra, simplificación del recorrido.
- Robolectric: ViewModels de búsqueda y navegación con enrutador y buscador falsos; migración Room v1→v2.
- Escenarios `qa-scenario`: `screen-off`, `background`, `process-death`, `gps-loss`.

### Estado
completado (2026-10-31) · Depende de: H1 · Dudas: resueltas (2026-10-31, en el chat)
<!-- Hecho: datos (Valhalla solo coche 25,9 MB, búsqueda 4,9 MB, relieve MDT05 50,8 MB, curvas 18,5 MB; placas por matrícula en datos-2026.10.31-5); valhalla-mobile 0.6.4 (Palma→Sa Calobra 1034 ms la 1.ª vez, 81 ms después); Sinuosa por el Coll; búsqueda offline, coordenadas y enlaces (los cortos con red); vista previa Más rápida/Sinuosa; banner WRC en 3 variantes (B por defecto, elegible); pie con llegada/tiempo/km; recálculo con 2 s fuera de ruta (ruta nueva a 1,5–3,1 s en el emulador) y sentido contrario a 1 s (3,6 s); modo libre automático que graba el recorrido; servicio en primer plano probado 6 min con pantalla apagada; mapa con menú de capas, relieve y curvas, zoom por velocidad, brújula, 4 iconos de posición, placas con color en mapa y panel, pantalla encendida; Room v3; revisión opus de arquitectura y seguridad aplicada (0 BLOCKER, HIGH arreglado). 398 tests JVM de app y 233 del motor. Capturas en docs/capturas/h2/ (43). Pendiente → H3: distancia del recorrido en una sola función del motor y grabación sin puntos parados; recortes de texto largos en el banner (mostrar la placa en lugar del ref); probar un enlace corto real de Joan; confirmar en el móvil con GPS real. -->

## H3 — Motor de notas

### Objetivo
Generar automáticamente notas de rally completas a partir de la geometría y la elevación de la ruta o de la vía actual.

### Alcance
- Algoritmo según [DECISIONES § Notas](docs/DECISIONES.md#notas-de-rally) en `:motor`: remuestreo, radio, segmentación, grados 1–6 con horquillas, modificadores (abre, cierra, larga, «y»/encadenadas), distancias entre notas, rasantes y cambios de rasante, badenes, cruces, estrechamientos, puentes y avisos de precaución.
- Calibración de grados con **la velocidad real de Joan**: mientras no hay datos suyos, con el límite de la vía; sus pasadas ajustan un perfil global y otro por tramo. Tabla calibrable.
- Se cantan todos los grados (también el 6), horquilla sin grado, orden «derecha cuatro», distancia después de la nota; avisos de precaución generosos (también curvas cerradas sin visibilidad y cambios de grado bruscos).
- Glosario de copiloto español (borrador en la investigación; se refina en H11 con transcripciones).
- Anticipación de lectura adaptativa a la velocidad + ajuste de usuario en 5 niveles; notas simplificadas (suave/media/cerrada).
- Presentación provisional en pantalla (texto) para validar, en una **franja bajo el banner** con las 2–3 notas siguientes (la primera grande); la voz llega en H4.
- **Modo libre** con notas: predicción de la vía (mismo ref o la más recta) que se corta en un cruce dudoso.
- Calibración **global** con los recorridos grabados (por tramo en H6); anticipación (5 niveles) y notas simplificadas en Ajustes.
- Datos: artefacto opcional `vias-notas` (etiquetas OSM de puentes, túneles, badenes, cruces, carriles y perfil de altura MDT05 cada 5 m).
- Arrastrado de H2: distancia del recorrido en una sola función del motor y grabación sin puntos parados; placa en el banner en lugar del ref; «0 m» tras recálculo; botón «Seguir a <destino>» tras la muerte del proceso.
- Skill `notas-calibrar` y agente `copiloto-reviewer` para revisar notas sobre trazas reales.
- Fuera: voz, edición (H8), perfil por tramo (H6).

### Criterios de aceptación
- [x] Notas de la Ma-2141 (Sa Calobra) y de la Ma-10 (Sóller–Lluc) revisadas por `copiloto-reviewer`: la «corbata» de Sa Calobra sale como horquilla y las rectas largas no generan notas.
- [x] El mismo tramo genera las mismas notas siempre (determinista) y en < 1 s para 15 km.
- [x] La anticipación coloca cada nota a una distancia proporcional a la velocidad, desplazada por el nivel de usuario.
- [x] La franja de notas se ve en el emulador con `gps-replay` por la Ma-2141 (vertical y horizontal); en modo libre salen notas y se cortan en un cruce dudoso (el corte, verificado con tests; en el emulador no apareció ningún cruce dudoso en la traza).
- [x] Tras matar el proceso a mitad de un guiado, al reabrir el mapa aparece «Seguir a <destino>» y retoma la ruta.

### Tests
- Motor (TDD): radio de arcos sintéticos, grado por radio y por velocidad de la vía, modificadores, encadenado, rasantes en perfiles sintéticos, distancias redondeadas, anticipación, simplificación.
- Regresión: notas de las trazas de `docs/rutas/` guardadas como golden files.

### Estado
completado (2026-10-31) · Depende de: H1 (datos de vía y elevación), H2 (ruta) · Dudas: 4 abiertas en QUESTIONS.md § Abiertas en H3; el glosario se refina en H11
<!-- Hecho: datos `vias-notas` (etiquetas OSM + perfil MDT05 cada 5 m, 1 MB) en datos-2026.10.31-6; motor de notas (curvas por circunradio con histéresis, grados relativos al límite o a la velocidad calibrada, horquillas, larga/muy larga por ángulo, abre/cierra, «y», distancias, rasantes convexas, avisos OSM, cruces por rango, precaución, anticipación en 5 niveles, simplificadas, calibración global, predicción de vía en modo libre), revisado por copiloto-reviewer (opus) y calibrado; goldens de la Ma-2141 y la Ma-10 (8 ms para 15 km); notas en vivo en el servicio (guiado y libre); franja de notas bajo el banner con iconos roadbook; ajustes de anticipación y simplificadas (Room v4); «Seguir a <destino>» tras la muerte del proceso; pantalla de conducción rediseñada a petición de Joan (mapa inclinado 50° con el marcador abajo, banner a todo el ancho con placa, botones en el panel inferior, sin flecha de volver, horizontal compacto); distancia del recorrido con una sola regla y sin puntos parados; arreglo del «0 m» tras recálculo; glosario `docs/glosario.md`, skill `notas-calibrar` y `scripts/traza-desde-vias.py`. 519 tests JVM de app y 463 del motor. Capturas en docs/capturas/h3/. Pendiente: corte en cruce dudoso visto solo en tests; notas con ángulo < 10° de grado 5 algo ruidosas; «cruce, stop» al arrancar en el cruce de la Ma-2141; confirmar en el móvil con GPS real. -->

## H4 — Voz y modos del copiloto

### Objetivo
El copiloto habla: voz sintética offline, cuatro modos, bajada de la música mientras habla y avisos visuales.

### Alcance
- TTS en el dispositivo según [DECISIONES § Voz](docs/DECISIONES.md#voz-tts-y-clonado), con un par de voces masculinas a elegir.
- Modos: Silencio · Solo alertas · Notas · Copiloto completo (delta y parciales por voz cuando exista H6).
- Audio ducking con AudioFocus; cola de frases con prioridades (una nota nunca llega tarde: se descarta si ya pasó).
- Avisos visuales: icono de nota grande tipo roadbook y banners animados de radar/incidencia que entran y salen.
- Fuera: voz de Moya (H11).

### Criterios de aceptación
- [x] En modo avión, la nota suena antes de su punto con la anticipación configurada (medido con `gps-replay`): Ma-2141 a 60 km/h, nivel normal, se empieza a decir a 83–100 m (≈ 5–6 s); alguna a 40–65 m cuando se encadenan.
- [x] Con música sonando, baja durante la voz y vuelve después: foco `GAIN_TRANSIENT_MAY_DUCK` con uso de guía de navegación pedido y soltado (`dumpsys audio` en el emulador + `GestorFocoAudioTest`); falta oírlo con música real en el móvil.
- [x] Cada modo solo dice lo que le toca (tabla de casos): `ModoCopilotoTest` (4 × 4) y `CopilotoVozTest`.

### Tests
- Motor: planificador de frases (prioridades, caducidad, modo).
- Robolectric: gestor de foco de audio con un AudioManager falso.

### Estado
completado (2026-11-01) · Depende de: H3 · Dudas: resueltas (2026-10-28): dos voces dentro, clips + TTS, app GPL-3.0; (2026-11-01): modo inicial Completo, Solo alertas con maniobras, voz elegida en el primer uso
<!-- Hecho: respuestas del cierre de H3 (compresión, muy cerrada, sin curvas ≤ 30, barra oculta en libre, distancia en la franja);
sherpa-onnx 1.13.8 + voces Piper int8 davefx/sharvard dentro del APK, frases sintetizadas por adelantado y cacheadas en el móvil
(sustituye a los clips en Actions), PlanificadorFrases con caducidad y modos, AvisosManiobra (preaviso + inminente), Locutor con
AudioTrack y ducking, Room v5 (modo y voz), selector de modo en el panel, voz elegida en el primer uso, sección Copiloto en Ajustes,
ids de nota estables entre hojas. Peticiones de Joan durante el hito: ubicación bajo techo (fused/red), todo menos el satélite
dentro del APK (siembra en el primer arranque, Mapas offline solo satélite, límite 4 GB), satélite z17 (manifest-extra),
marcador y rumbo pegados a la ruta/vía, rumbo del receptor solo si es preciso.
Pendiente: banner animado de radar/incidencia → H5 (aún no hay alertas); oír el ducking con música y medir el RTF en el móvil de
Joan; revisión `copiloto-reviewer` de las frases de maniobra habladas (las de notas son las revisadas en H3). -->

## H5 — Alertas: radares e incidencias

### Objetivo
Avisar de radares e incidencias de tráfico de Mallorca con datos abiertos.

### Alcance
- Fuentes según [DECISIONES § Incidencias](docs/DECISIONES.md#incidencias-y-radares).
- Radares fijos y de tramo guardados offline con los mapas; incidencias (obras, accidentes, retenciones, cortes) refrescadas al abrir la app y al iniciar una ruta.
- Avisos por voz (modos Solo alertas en adelante) y banners animados que entran y salen (pasado de H4); límite de velocidad excedido.
- Zonas probables de radar móvil en pantalla y por voz; incidencias cercanas aunque estén fuera de la ruta. Sin botón de refresco manual.
- Fuera: Waze y Google (sin API pública).

### Criterios de aceptación
- [x] Un radar fijo de la Ma-13 avisa a la distancia configurada en una reproducción `gps-replay`: `ma-13-santa-maria-palma.gpx` en libre, radar `dgt-120643` a 381 m yendo a 100 km/h (ventana 400 m) y a 586 m a 140 km/h (ventana 600 m); exceso dicho una sola vez.
- [x] Sin red, la app usa la última copia de incidencias e indica su antigüedad: `RepositorioIncidenciasDgtTest` (copia y antigüedad sin red, caducadas fuera) y UI con «hace 2 h» (`MapaScreenAlertasTest`); sin probar con el feed real en el móvil.

### Tests
- Motor: parseo de DATEX II (fixtures reales anonimizadas), proximidad a radar en la ruta y en sentido de la marcha.
- Robolectric: refresco con fuente falsa (éxito, error, sin red).

### Estado
completado (2026-11-01) · Depende de: H1, H4 · Dudas: resueltas (2026-10-28); (2026-11-01): exceso +10 %, radar según velocidad, media en tramo, incidencias a ≤ 3 km
<!-- Hecho: artefacto `radares` (27 fijos, 5 tramos OSM, 9 zonas de radar móvil; datos-2026.11.01-9, dentro del APK); motor con
DATEX II en streaming (interfaz pull propia: StAX solo en tests, XmlPullParser en Android), AlertasRadar, media de tramo,
exceso +10 % y filtro de incidencias; incidencias de la DGT al abrir y al empezar ruta con caché y antigüedad; alertas por voz
(modo Solo alertas en adelante) en guiado y en libre sobre la carretera predicha; banner animado de radar/incidencia, exceso
como pastilla roja, media de tramo, incidencias en el mapa. Revisión de seguridad [opus]: 0 BLOCKER/HIGH, 2 MEDIUM y 3 LOW
arreglados. Traza Ma-13 nueva (el script de trazas respeta los sentidos únicos).
Pendiente: media de tramo solo en guiado; incidencias reales de la DGT y zonas móviles por PK sin probar en el móvil;
VERIFICAR condiciones de reutilización del NAP con nap@dgt.es. -->

## H5B — Navegación: buscador, paradas y gestos

### Objetivo
Arreglar lo que Joan echa en falta al usar la app a diario (2026-11-01): mapa que se puede girar e inclinar, buscador que
encuentra calles, monumentos y negocios, ir a un punto manteniéndolo pulsado, rutas con varias paradas y un panel
inferior que no estorba mientras se planifica.

### Alcance
- Gestos: girar e inclinar el mapa con dos dedos (hoy desactivados); al hacerlo se deja de seguir al coche y el botón de
  recentrar vuelve al modo elegido (rumbo arriba e inclinado, o norte).
- Buscador por palabras: todas las palabras de la consulta, en cualquier orden y como prefijo de alguna palabra del
  nombre o del municipio («colom palma»); sinónimos castellano → catalán (calle/carrer, plaza/plaça, castillo/castell,
  playa/platja, iglesia/església…); palabras vacías fuera (de, del, la, el, d'); una categoría sola («hospital»,
  «gasolinera», «farmacia») da los más cercanos de ese tipo; orden por coincidencia, importancia y cercanía. En el repo
  de datos: también POIs dibujados como multipolígono (relaciones) y negocios con nombre.
- Mantener pulsado en el mapa: marcador y tarjeta con el nombre o la calle del punto y «Ir aquí» / «Añadir parada».
- Rutas con paradas: en el orden en que se añaden, reordenables arrastrando; al llegar o pasar por una se activa la
  siguiente; banner y pie (llegada, tiempo, km) hasta la próxima parada y hasta el final.
- Panel inferior compacto mientras se está parado planificando (búsqueda, tarjeta o vista previa de ruta, v < 5 km/h);
  se amplía al empezar a moverse (> 10 km/h) o al empezar la ruta.
- Fuera: optimizar el orden de las paradas.

### Criterios de aceptación
- [x] El mapa gira e inclina con dos dedos y «recentrar» vuelve al seguimiento: gestos activados en `VistaMapa` (el gesto de dos dedos no se puede simular por adb; lo prueba Joan en el móvil).
- [x] «hospital son espases», «castillo bellver», «calle colom palma» y «hospital» (desde Palma) encuentran lo esperado en
  los primeros resultados: `BuscadorIndiceRealTest` con el índice real de `datos-2026.11.01-10` (4/4).
- [x] Mantener pulsado → Ir aquí calcula la ruta; con dos paradas añadidas el guiado pasa por la primera y sigue a la
  segunda: `SesionNavegacionParadasTest` (replay de dos paradas) y capturas en el emulador.
- [x] Parado en la vista previa el panel es compacto y se amplía al moverse: `PanelCompactoTest` y [capturas](docs/capturas/h5b/).

### Tests
- Motor: lógica de paradas (llegada/paso, siguiente), normalización y sinónimos de la consulta.
- App: buscador con base SQLite de prueba e índice real; Robolectric de la tarjeta y del panel compacto.

### Estado
completado (2026-11-01) · Depende de: H2, H5 · Dudas: resueltas (2026-11-01): tarjeta Ir aquí / Añadir parada, paradas
en el orden añadido, buscar todo por palabras
<!-- Hecho: gestos de girar/inclinar; buscador por palabras (tabla `palabras` en el repo de datos, sinónimos castellano↔catalán,
categorías, calles primero si se pide calle, POIs de multipolígono); rutas con paradas (Valhalla con varias locations,
seguimiento por tramos, voz «parada alcanzada», Room v6); mantener pulsado con tarjeta; lista de paradas (flechas en vez de
arrastre); pie con próxima parada y final; panel compacto parado (< 5 km/h, se amplía a > 10 km/h).
Pendiente: dudas de producto en QUESTIONS (cambiar destino o buscar durante el guiado, paradas al cambiar de destino);
horizontal solo por tests. -->

## H6 — Tramos y cronometraje

### Objetivo
Convertir cada trayecto en un tramo cronometrado con sectores, detección de tramos conocidos y delta en vivo.

### Alcance
- Tramo = de pulsar Conducir a pulsar Terminar o llegar al destino; los tramos < 1 km se descartan; sin cierre automático por estar parado. Grabación automática activable en Ajustes.
- 4 sectores grandes y microsectores equitativos, configurables (número y posición).
- Detección de tramo conocido aunque no se arranque desde él (map matching contra tramos guardados).
- Delta en vivo contra el mejor tiempo (verde/rojo) y parciales; voz en modo copiloto completo.
- HUD de retransmisión: cronómetro, barra de progreso, parciales y delta.
- Fuera: análisis post-tramo (H7), edición de sectores arrastrando sobre el mapa (H8).

### Criterios de aceptación
- [x] Repetir la misma traza a dos velocidades da delta negativo en la rápida, sector a sector: `TramosCriteriosTest` (Ma-2141) y `SesionCronoTest`; en el emulador, 3 km de la Ma-2141 a 50 y a 70 km/h (S1 −31,0 · S2 −13,5 · S3 −16,0, meta −1:16,9, [capturas](docs/capturas/h6/)).
- [x] Una traza que entra a mitad de un tramo guardado y lo recorre entero se detecta y se compara: `TramosCriteriosTest` (empieza 2 km antes del tramo).

### Tests
- Motor (TDD): cronometraje con reloj inyectado, cortes de sector, delta interpolado por distancia, detección de tramo (inicio, fin, desvío).
- Room: migraciones con tests.

### Estado
completado (2026-11-01) · Depende de: H2 · Dudas: resueltas (2026-10-28); (2026-11-01): todo trayecto ≥ 1 km es tramo, delta por voz en sectores y meta, micro por km, HUD con tramo conocido
<!-- Hecho: motor tramos/ (Cronometro con cortes interpolados, Delta, DetectorTramo, TramoDesdeRecorrido, meta 10 m antes del
final); Room v7 (tramo, pasada); cada conducción ≥ 1 km crea tramo salvo que repita uno completado; delta por voz en modo
Completo; HUD de retransmisión con delta y parciales solo con tramo conocido, cronómetro pequeño en uno nuevo, tarjeta de meta.
Pendiente: grabación automática activable en Ajustes (hoy siempre activa; va a H10 con Ajustes rehechos); nombrar tramos y
configurar sectores (H7/H8); probar en el coche. -->

## H7 — Análisis post-tramo y perfil del piloto

### Objetivo
Analizar cada tramo y mostrar la evolución del piloto.

### Alcance
- Tiempo total y por sector/microsector, delta contra el mejor, velocidad media y máxima por sector.
- Gráfico velocidad/distancia, mapa coloreado por velocidad, repetición del recorrido sobre el mapa.
- Perfil: kilómetros, número de tramos, mejores tiempos, evolución, velocidades medias e historial de análisis.
- Fuera: exportar o compartir.

### Criterios de aceptación
- [x] El análisis de un tramo grabado con `gps-replay` coincide con los tiempos del cronometraje en vivo (±0,1 s): `AnalisisPasadaTest` contra los `EventoCrono` reales de la Ma-2141; pantalla probada en el emulador con pasadas de `gps-replay` ([capturas](docs/capturas/h7/)).
- [x] El perfil agrega correctamente varios tramos de prueba: `PerfilPilotoTest` y `PerfilViewModelTest`.

### Tests
- Motor: estadísticas por sector, agregados del perfil.
- Robolectric: pantallas con datos falsos (BancoCompose).

### Estado
completado (2026-11-02) · Depende de: H6 · Dudas: resueltas (2026-11-01): análisis desde Mis tramos y la meta, comparar con la mejor o elegir, nombres automáticos editables, lista con filtros
<!-- Hecho: motor analisis/ (AnalisisPasada, EscalaVelocidad, PerfilPiloto, NombreTramo); Room v8 (nombre automático, favorito,
último uso, pasada ↔ recorrido); Mis tramos (filtros, favoritos, renombrar, borrar con deshacer), detalle del tramo, perfil del
piloto con evolución e historial; pantalla de análisis (sectores y micros, gráficos de velocidad y delta, mapa coloreado,
repetición x1/x4/x16, comparada elegible); «Ver análisis» en la tarjeta de meta (la pasada se guarda al cruzar la meta).
Pendiente: los tramos creados antes de v8 salen «Tramo sin nombre» (renombrables); fuera de alcance exportar/compartir. -->

## H8 — Edición de notas y reconocimiento

### Objetivo
Corregir notas a mano o por voz y hacer pasadas de reconocimiento.

### Alcance
- Edición tocando la nota sobre el mapa (parado o desde el detalle del tramo); edición por voz (reconocimiento offline) activada con un botón en la app que pausa la música mientras escucha, y palabra de activación «Copiloto» opcional (desactivada por defecto).
- Órdenes de voz: corregir notas, repite, más pronto / más tarde, silencio / habla, marca aquí.
- Notas editadas ligadas al tramo; siempre prevalecen sobre las automáticas.
- Modo reconocimiento: pasada para dictar o corregir notas; recalibra el perfil de velocidad de Joan en ese tramo.
- Edición de sectores arrastrando sobre el mapa.
- Fuera: compartir notas.

### Criterios de aceptación
- [x] Una nota editada sobrevive a regenerar las automáticas del tramo: `FusionNotasTest`, `NotasSesionEdicionesTest`.
- [x] Dictar «derecha tres larga» en reconocimiento crea esa nota en la posición actual: test de reconocimiento (JVM); Vosk carga con la gramática en el emulador (`VoskDebugReceiver`).

### Tests
- Motor: fusión de notas editadas con automáticas; intérprete de órdenes de voz (gramática del glosario).

### Estado
completado (2026-11-02) · Depende de: H3, H6 · Dudas: resueltas (2026-10-28); (2026-11-02): botón en la app que pausa la música, «Copiloto» desactivada, cuatro órdenes, editar parado
<!-- Hecho: motor edicion/ (intérprete de órdenes, fusión); Vosk 0.3.75 + modelo small-es con gramática cerrada (Room v9:
marca, «Copiloto»); órdenes repite, más pronto/tarde, silencio/habla, marca aquí; ediciones en Room v10; edición en el mapa
parado y desde el tramo; reconocimiento; sectores arrastrables y micros por km.
Pendiente: probar la UI nueva y el reconocimiento de voz real en el móvil (el emulador no tiene micrófono); liberar el modelo
Vosk al quedar inactivo; duda de aviso sonoro tras «Copiloto». -->

## H9 — Precarga de rutas y satélite de alta calidad

### Objetivo
Preparar tramos antes de conducirlos y descargar satélite de más detalle donde importa.

### Alcance
- Importar GPX/KML, dibujar rutas en el mapa y reutilizar rutas recorridas.
- Satélite z18 automático con WiFi en un corredor de ~300 m de rutas planificadas y tramos guardados (z17 ya cubre la isla).
- Descarga manual de una zona a z18–19.
- Fuera: exportar.

### Criterios de aceptación
- [x] Un GPX importado genera tramo, notas y descarga de corredor: `ImportadorTramosTest` y encolado del corredor al crear tramo (`PrecargaDetalleTest`).
- [x] El corredor descargado se ve sin red a z18 alrededor de la ruta y no fuera de ella: zona z18 real del IGN bajada y vista en el emulador ([captura](docs/capturas/h9/)); corredor por tests.

### Tests
- Motor: parseo GPX/KML (variantes reales), cálculo de teselas de un corredor.

### Estado
completado (2026-11-02) · Depende de: H1, H6 · Dudas: resueltas (2026-11-02): z18 automático con WiFi, importar por compartir y botón, dibujar tocando puntos, borrar satélite incluye detalle
<!-- Hecho: lectores GPX/KML (motor/importar), importar por Compartir/Abrir con y botón, dibujar rutas tocando puntos, tic tras
«Copiloto», teselas de corredor/rectángulo (motor/precarga), descargador IGN a MBTiles con WorkManager, capa z18–19, sección
Detalle y zona manual en Mapas offline.
Pendiente: probar «Abrir con» desde gestores de archivos reales en el móvil; a z19 fuera de zonas z19 se ve el z17 ampliado. -->

## H10 — Interfaz completa estilo WRC

### Objetivo
Pulir toda la app con estética de videojuego WRC y retransmisión de rally.

### Alcance
- Menú de inicio tipo juego (Conducir · Mis tramos · Reconocimiento · Mapas offline · Perfil del piloto · Ajustes).
- Pantalla de conducción con el mapa como protagonista y modo alternativo centrado en notas grandes.
- Iconos de notas tipo roadbook, banners animados, HUD.
- Ajustes completos: voz, modo del copiloto, anticipación, notas simplificadas, grabación automática, mapas, tema (oscuro por defecto, claro opcional).
- Ajustes rehechos (Joan, 2026-11-01: «tétrica y poco intuitiva»): cada sección con una **vista previa en vivo** arriba que cambia al tocar la opción (p. ej. la tarjeta de nota, «te la canta 5 s antes», ▶ escuchar ejemplo).
- Ajustes rápidos en el mapa, además de capas, orientación y modo: **anticipación de las notas, notas simplificadas y volumen de la voz** (volumen propio del copiloto, aparte del del móvil).
- Fuera: Android Auto.

### Criterios de aceptación
- [ ] Revisión de `ux-reviewer` sin hallazgos altos (pendiente por límite de uso); `ContrastTest` en verde en ambos temas: hecho.
- [x] Capturas de cada pantalla en vertical y horizontal: 48 en [capturas/h10](docs/capturas/h10/) (oscuro y claro).

### Tests
- Robolectric: render de pantallas con BancoCompose; contraste.

### Estado
completado (2026-11-02) · Depende de: H1–H9 · Dudas: resueltas (2026-11-02)
<!-- Hecho: Ajustes con vista previa en vivo, hoja única de copiloto (modo + ajustes rápidos), volumen de voz, tema
oscuro/claro/sistema con mapa claro (datos-2026.11.02-11), Cronometrar trayectos, salida al moverse, notas grandes, menú de
inicio simplificado (Reconocer en el tramo, Mapas offline en Ajustes), pulido WRC (Room v11–v12).
Pendiente: revisión ux-reviewer; probar notas grandes conduciendo. -->

## H11 — Voz de Luis Moya

### Objetivo
El copiloto habla con la voz clonada de Luis Moya (con autorización), sin internet.

### Alcance
- Solo material existente de Moya (sin sesión de grabación): el pipeline tiene que sacar audio limpio de entrevistas y onboards con ruido.
- Pipeline en `voice-lab/` (PC, RTX 4080): separación de voz, transcripción local, extracción de vocabulario, entrenamiento/clonado, pregeneración de frases comunes. Documentado en `docs/VOZ.md`.
- Glosario refinado con las transcripciones reales.
- En la app: audios pregenerados para lo común y motor TTS con la voz clonada para lo imprevisto; todo dentro del APK.
- Fuera: otras voces clonadas.

### Criterios de aceptación
- [ ] `docs/VOZ.md` permite repetir el pipeline desde cero.
- [ ] Una reproducción de la Ma-2141 suena entera con la voz de Moya sin red.

### Tests
- Cobertura de frases: toda nota que puede generar el motor tiene audio pregenerado o pasa por TTS.

### Estado
pendiente hasta nueva orden de Joan (2026-11-02) · sin material en `voice-lab/data/raw/`

## H12 — Pruebas end-to-end y Play

### Objetivo
Validar la app completa de extremo a extremo. Distribución actual: GitHub Release + Obtainium; Play cuando Joan lo active.

### Alcance
- Batería E2E (instrumentada en emulador con trazas reales y GPS simulado).
- Pruebas en el móvil de Joan por USB.
- Release estable por GitHub + Obtainium.
- Más adelante (pospuesto por Joan): ficha de Play (textos, capturas, política de privacidad, seguridad de datos) y subida al track de pruebas con `PLAY_HABILITADO=true`.

### Criterios de aceptación
- [ ] Batería E2E en verde en el emulador.
- [ ] Prueba real en coche validada por Joan.
- [x] Versión publicada en GitHub (v1.0.0); instalación con Obtainium en el móvil: Joan.
- [ ] (Pospuesto) Versión en la pista interna de Play y promocionada a la prueba cerrada.

### Tests
- E2E: navegación + notas + voz + cronometraje + análisis sobre las trazas de `docs/rutas/`.

### Estado
completado en versión recortada (2026-11-02, v1.0.0) por el límite de uso semanal · Depende de: H1–H10 (H11 pendiente)
<!-- Hecho: gate del CI en verde (v0.11.0), release v1.0.0. Pendiente: batería E2E instrumentada en emulador, revisión
ux-reviewer de H10, prueba real en coche y en el móvil (Joan), H11 (voz de Moya) cuando haya material. -->

## H13 · Notas por grados
### Objetivo
Petición de Joan tras sus primeras pruebas con la v1.0: «canta muy poco las curvas». La escala pasa a depender solo del giro total de la curva:
- 6 = 10–30°, 5 = 30–60°, 4 = 60–90°, 3 = 90–120°, 2 = 120–150°, 1 = 150–180°;
- «escuadra» para unos 90° cerrados y lentos;
- «horquilla» por encima de 180°;
- por debajo de 10° no se canta.

TDD con los límites de cada rango; los goldens de la Ma-2141 y la Ma-10 se regeneran y se revisan a mano.

### Alcance
Lo descrito en Objetivo.

### Criterios de aceptación
- Cada rango de grados da su número; escuadra y horquilla se detectan; menos de 10° no se canta.
- Goldens Ma-2141 y Ma-10 revisados a mano.

### Tests
- Motor: tabla de límites (9, 10, 30, 60, 90, 120, 150, 180, 181°) y escuadra frente a 4 abierta.

### Estado
Completado (2026-11-03, v1.1.0). Pendiente: «escuadra» en las órdenes de voz (InterpreteOrdenes) y prueba en coche.

## H14 · Interfaz 1.0 de verdad
### Objetivo
Feedback de Joan del 2026-11-02 y 2026-11-03: «se nota que está en pruebas».

**Crono**
- Salida real: más de 15 km/h durante 3 s, o más de `max(50 m, 2×precisión)` con precisión ≤ 20 m. La deriva del GPS en parado no debe arrancar el crono.
- Mientras no hay salida, el crono muestra LISTO.
- Ajuste para elegir salida Automática (por defecto) o Manual. La manual es una cuenta atrás WRC (5 luces y voz).

**Estilo**
- WRC premium, sin «pegotes» de fondo rojo: el rojo solo como acento.
- Los paneles (por ejemplo el aviso rojo) van con fondo negro vacío, como las tarjetas de notas, que es el diseño que más le gusta.
- Componentes `FormaBiselada`, `TarjetaWrc` y `FondoWrc`, con animaciones cortas.

**Ajustes**
- Rejilla de tarjetas con icono y valor actual.
- Cada sección tiene su subpantalla, con una vista previa fija en vivo y textos de una línea.
- Las voces se muestran con su nombre real.

**Mapa conduciendo**
- Panel flotante translúcido, más pequeño.
- El icono propio va más abajo, para ver más carretera.
- Botones más grandes, que se esconden en marcha (igual que la barra «¿A dónde?»).
- El aviso de mapas actualizados pasa a ser un toast.
- Inclinar el mapa en satélite cuesta: revisar.

**Conducción libre**
- Estela roja del recorrido.
- La ruta, roja en vez de dorada.

**Radares e incidencias**
- Siempre visibles en el mapa, con un bocadillo al acercarse.
- Aviso con más antelación, también de los del sentido contrario.
- En los estáticos, la velocidad a la que se pasó.
- El tramo de un radar de tramo, dibujado en el mapa.

**Indicaciones**
- Bug: la 3.ª salida de las rotondas se canta como 2.ª.
- Sobran cruces en las entradas y salidas de autopista: distinguir los cruces de las salidas.
- Ajustes para activar o desactivar cruces, salidas de autopista y rotondas.
- Futuro: indicaciones con el formato de las notas, en carrete (la actual en el centro y la siguiente, aún sin cantar, a la derecha).

**Inicio**
- CONDUCIR como protagonista.
- Último tramo con su mini traza.
- Accesos con icono grande.

**Datos**
- Copia de seguridad: «Ajustes > Exportar copia» (zip de la base Room con CreateDocument) e «Importar copia» para restaurarla, para poder guardar los datos y sacarlos del móvil (hoy la release no es depurable y tiene `allowBackup=false`).

**Mis tramos, detalle y perfil**
- El detalle no muestra el mapa, solo la línea: poner la traza sobre el mapa real.
- El editor de microsectores está roto: las flechas +/− por km van al revés y no se entiende qué hace.
- Desde las estadísticas se debe poder volver a abrir el análisis de la pasada.
- Mini traza en cada fila.

**Verificación al cerrar:** capturas contrastadas punto por punto con esta lista, más el ux-reviewer.

**Sub-hitos (2026-11-03), cada uno con su release:**
- **H14a, bugs (v1.2):**
  - salida del crono y estado LISTO;
  - la 3.ª salida de las rotondas;
  - sin cruces en autovía;
  - «escuadra» por voz;
  - Mis tramos: microsectores, detalle con mapa y análisis desde Perfil;
  - inclinar en satélite.
- **H14b, funciones (v1.3):**
  - exportar/importar copia;
  - filtros de indicaciones;
  - ruta roja y estela gris;
  - coche más abajo y botones que se esconden;
  - salida manual con cuenta atrás;
  - radares.
- **H14c, rediseño (v1.4):**
  - estilo WRC premium;
  - panel flotante;
  - Ajustes;
  - Inicio;
  - Mis tramos/Perfil.

**Respuestas:**
- **Autovía:** sin cruces ni incorporaciones; con ruta, solo la salida que se toma.
- **Radares:**
  - aviso a unos 15 s y a 100 m;
  - los de sentido contrario también («radar, sentido contrario»);
  - bocadillo con la velocidad de paso en verde o rojo.
- **Colores:** ruta roja y estela gris apagada.

**Ampliación (2026-11-06):**
- **H14a (bugs):** suma la sensibilidad de las curvas (cantar casi todo giro de 10° o más; feedback «no lo pilla nada bien») y los puentes y pasos a distinto nivel.
- **H14c:** empieza por una revisión extensa de toda la interfaz con capturas y ux-reviewer. La distribución del mapa sigue la referencia de Google Maps con estética WRC; incluye el coche más abajo y los botones.
- **H14d:** voz ampliada (preguntas de ruta, control del copiloto, navegación, mapa y crono), con «Copiloto» activado por defecto y una chuleta de voz.
- **H14e:** tutorial (bienvenida, pistas en contexto y Ajustes > Ayuda).
- **Cierre único:** revisión en el emulador con el dump de Joan y capturas; después, push y release v1.2.0.

### Alcance
Lo descrito en Objetivo.

### Criterios de aceptación
- Cada punto de la lista, verificado con capturas en `docs/capturas/h14/` y revisión ux-reviewer.

### Tests
- Detector de salida con deriva simulada; numeración de salidas de rotonda; filtros de indicaciones; tests de Compose de los componentes nuevos.

### Estado
Completado (2026-11-07, v1.2.0), con todos los sub-hitos H14a–e y una revisión final en el emulador con los datos de Joan (capturas en `docs/capturas/h14/`).
**Pendiente:**
- Probarlo en el coche: curvas por rumbo, rotondas, puentes, radares y voz con micrófono real.
- Lugares con palabras que Vosk no conoce, como Pollença o Llucmajor, que no se pueden pedir por voz.
- Transcripción parcial en la burbuja de escucha.
- «Dónde estoy» sin punto kilométrico.
- `NotificacionNavegacion` con su propio formateo.

## H15 — Auditoría y deuda técnica

### Objetivo
Arreglar todo lo que encontró la auditoría de noviembre ([docs/auditoria/2026-11.md](docs/auditoria/2026-11.md)):
voz que no se repite ni pisa las notas, GPS leído una sola vez, APK más ligero, base de datos y CI más seguras, deuda
técnica saldada y documentación al día.

### Alcance
Por lotes (ids de los informes de [docs/auditoria/2026-11/](docs/auditoria/2026-11/)):
- **L1 Voz y avisos:** un solo canal con prioridad, caducidad y enfriamiento. «Sin señal GPS»: banda a ~10 s, voz solo si dura > 30 s, histéresis al recuperar, «GPS recuperado» solo si se dijo lo otro, última posición conocida antigua descartada, un único juego de umbrales de precisión. Exceso y media del tramo por detrás de notas y maniobras, cortos («límite ochenta», «media alta»), exceso sostenido con gracia al bajar de límite y media con histéresis. Cuenta atrás con prioridad que respeta «sin voz». Radar en sentido contrario sin voz. El aviso inminente sin el nombre de la vía. «Recalculando» por voz si se sale > 5 s. Las maniobras ya dichas no se repiten tras recalcular (QA-1, QA-2, UX-1 a UX-5, UX-8, UX-11, UX-12, UX-26, ARQ-2).
- **L2 Ajustes de voz:** interruptores de radares, incidencias y velocidad, y velocidad de habla normal/rápida; con vista previa y desde la hoja del copiloto (UX-10, UX-27).
- **L3 Posición única:** una sola fuente compartida (fijación, velocidad y rumbo) para mapa, servicio y escucha; fused solo mientras el GPS no fija (ARQ-1, ARQ-10, REN-3, REN-9, REN-16).
- **L4 Base de datos:** lista única de migraciones, `marca` con FK e índice, test de la cadena completa contra el esquema, calibración guardada en vez de releer recorridos (QA-6, QA-7, ARQ-6, ARQ-7, ARQ-14, REN-6, REN-24, REN-25).
- **L5 Peso:** release solo arm64, espeak solo español, sin `cxx-api`; la segunda voz y el relieve con curvas se descargan al elegirlos y quedan offline (REN-1, REN-10, REN-11, REN-12, REN-27).
- **L6 Batería y memoria:** medir «Copiloto» con y sin escucha y no escuchar mientras habla el copiloto; liberar Vosk y Piper; notificación cada ≥ 5 s; HUD del crono sin recomponer a 20 Hz; resto de REN (REN-2, REN-4, REN-5, REN-7, REN-13, REN-17 a REN-19, REN-23, REN-26, REN-28, REN-29).
- **L7 Seguridad y CI:** firma en un paso aparte, verificación de dependencias de Gradle, `cooldown` del bot de dependencias, secretos en un Environment `release`, copias importadas inspeccionadas, micrófono solo con «Copiloto», APK firmado verificado antes de publicar (SEG-1 a SEG-3, SEG-5, SEG-7, SEG-10, SEG-12, QA-8, QA-14, QA-17 a QA-20, QA-27, QA-28).
- **L8 Tests:** humo del release minificado, voz nativa, cronómetro con huecos de GPS, esperas sin reloj real, cobertura con Kover, detekt y lint más estrictos (QA-3 a QA-5, QA-9 a QA-13, QA-15, QA-16, QA-21, QA-23 a QA-25, QA-29 a QA-31).
- **L9 Geometría en `:motor`:** proyección plana, rumbo, unidades y formato de distancia comunes; la lógica pura de `:app` pasa a `:motor` (ARQ-3 a ARQ-5, ARQ-8, ARQ-9, ARQ-16, ARQ-17).
- **L10 Limpieza:** scopes y dispatchers inyectados, tareas de descarga fuera de `app/build.gradle.kts`, código y strings sin uso, `MapaRoute` en partes (ARQ-11 a ARQ-13, ARQ-15, ARQ-18 a ARQ-29, ARQ-31, REN-8, REN-15).
- **L11 Interfaz:** la ✕ pide un segundo toque si hay crono o grabación; botones de conducción a 64 dp y secundarios ocultos por encima de 20 km/h; «· 100 m» atenuado en el banner de nota; señal gris «?» sin límite conocido; tramos «Origen → Destino»; resto de UX (UX-6, UX-7, UX-13 a UX-25).
- **L12 Privacidad y exportar:** confirmar los GPX/KML que llegan de otras apps; aviso de lo que incluye la copia; exportar y compartir tramos con sus notas como archivo (SEG-4, SEG-6, PRO-10).
- **L13 Documentación:** README, ESTADO, ROADMAP, glosario por grados, DECISIONES, Acerca de completo, `docs/arquitectura.md` (DOC-1 a DOC-37, ARQ-30).
- Fuera: cifrar la copia, nota del IGN en Acerca de y avisar de obras una vez al día (Joan, 2026-11-07).

### Criterios de aceptación
- [x] Con señal débil intermitente (`gps-replay` cortando fijaciones) no se repite «Sin señal GPS»; con una pérdida de 40 s se dice una vez.
- [x] Ninguna alerta que no sea un radar fijo o un corte quita el turno a una nota.
- [x] El APK release pesa ≤ 170 MiB y la voz, el relieve y las curvas funcionan sin red tras descargarlos.
- [x] Una sola suscripción al GPS con el mapa visible y conduciendo.
- [x] Gate, scripts y el humo del release en verde; `check-docs` sin errores.
- [x] Capturas de lo que cambia en la interfaz en `docs/capturas/h15/`.

### Tests
- Detector de señal (oscilación, histéresis, posición antigua), canal de voz (prioridad, caducidad, enfriamiento), exceso y media del tramo, migración 16→17 y cadena completa, cronómetro con huecos, geometría común en `:motor` con los tests existentes como red; emulador con `gps-replay` de la Ma-2141 y prueba en el móvil de Joan al final.

### Estado
completado (2026-11-07, v1.3.0) · Depende de: H14 · Dudas: [QUESTIONS.md § Auditoría](QUESTIONS.md#respondidas-en-la-auditoría-2026-11-07-en-el-chat)
**Hecho:** los 13 lotes; además, a petición de Joan durante el hito, la píldora de velocidad crece hacia arriba con el exceso y el relieve solo dibuja una curva cada 100 m, tenue y de cerca (`datos-2026.11.07-16`). Voz Sharvard publicada en la release de datos. Pruebas en el emulador: 9/9 ([capturas/h15/](docs/capturas/h15/README.md)).
**Decidido sin hacer:** `verification-metadata.xml` de Gradle (choca con el bot de dependencias; ver DECISIONES), test de Hilt con el grafo real (no hay `hilt-android-testing`).
**Pendiente:** medir batería con «Copiloto» en el móvil con ruido real; mover los secretos de firma al Environment `release` (Joan); `runBlocking` del servicio (necesario para declarar el micrófono a tiempo); revisar las excepciones de lint PluralsCandidate y LocalContextResourcesRead; renombrar «Origen → Destino» los tramos antiguos.

## H15b — Lo que salió conduciendo

### Objetivo
Arreglar lo que Joan encontró en la primera prueba en coche de la v1.3.4 y cronometrar los trozos de carreteras ya
conducidas aunque el viaje vaya a otro sitio.

### Alcance
- **L1 Ajuste al camino:** en modo libre el coche no salta a la calle que pasa por debajo ni gira 360°: rumbo estimado al elegir la vía, candidatas a contramano descartadas en marcha, nivel (puente/túnel) recordado, histéresis al cambiar de vía, una actualización del mapa por fijación y nunca rumbo 0° por falta de dato.
- **L2 Media del tramo en modo libre:** el radar de tramo arma la media al pasar por el inicio y la cierra en el fin; en guiado, el emparejado usa el rumbo de la vía.
- **L3 Centrar:** visible siempre que el mapa no siga al coche; en marcha vuelve a seguirlo solo a los 10 s sin tocar el mapa.
- **L4 Coche visible:** la cámara coloca el coche por encima de la píldora de velocidad y los botones.
- **L5 Cruces y puentes:** apagados de base (también al actualizar) con interruptor de puentes nuevo.
- **L6 Subtramos:** cualquier trozo ≥ 1 km de un tramo guardado, en su sentido, se cronometra y se compara con todas las pasadas que lo cubren; delta en vivo, tarjeta y voz corta al salir, lista en el resumen.

### Criterios de aceptación
- [x] `gps-replay` por la Ma-15 (pasos inferiores y radar de tramo) sin saltos a las calles de debajo.
- [x] Media del tramo en modo libre en el emulador.
- [x] Un viaje que comparte 4 km con un tramo guardado muestra su subtramo con delta.
- [x] Gate, scripts y humo en verde; capturas en `docs/capturas/h15b/`.

### Tests
- Motor: ajuste al camino con cruces a distinto nivel y rumbo nulo; media en modo libre con los tramos reales; subtramos (entrar a mitad, salir antes, sentido contrario, solapes, < 1 km). Migración 18→19.

### Estado
completado (2026-11-08, v1.4.0) · Depende de: H15 · Dudas: [QUESTIONS.md](QUESTIONS.md#respondidas-tras-la-prueba-en-coche-de-la-v134-2026-11-08-en-el-chat)
**Hecho:** los 6 lotes y la traza de prueba de la Ma-15 ([capturas/h15b/](docs/capturas/h15b/README.md)).
**Pendiente:** prueba en coche de Joan (ajuste al camino real bajo puentes); comprobar con GPS real que una conducción crea su tramo aunque empiece con una fijación lejana.

## H16 — Calibración en coche

### Objetivo
El ritmo del copiloto se ajusta a la velocidad real y no pierde el sitio.

### Alcance
- Antelación de las notas proporcional a la velocidad con nivel Pronto/Normal/Tarde (Ajustes y hoja del copiloto); relectura si se pierde.
- Modo simplificado: solo grados 1–3 y peligros.
- Confianza de posición: notas en pausa con GPS pobre o fuera del recorrido, y re-sincronizar.
- «Esta nota estaba mal»: marca local y lista de revisión.
- Fuera: lo que pida una prueba en coche que aún no se ha hecho.

### Criterios de aceptación
- [ ] Prueba en coche de Joan con la antelación ajustada.

### Tests
- Motor: antelación por velocidad; pausa por confianza baja.

### Estado
completado (2026-11-08, v1.5.0, junto con H16–H21) · Depende de: H15
**Hecho:** la antelación ya era proporcional a la velocidad con cinco niveles; modo simplificado con grados 1–3, curvas lentas (grado 4 con radio ≤ 45 m) y peligros; confianza de posición con pausa, re-sincronización, relectura y rótulo «Notas en pausa»; «esta nota estaba mal» por voz y pulsación larga con lista de notas por revisar.
**Pendiente:** prueba en coche de Joan.

## H17 — Pasada con fantasma

### Objetivo
Cada tramo se conduce contra tu mejor pasada.

### Alcance
- Delta continuo en el HUD y coche fantasma translúcido en el mapa (también en subtramos).
- Tramo óptimo teórico (mejor sector de cada pasada).
- Límite de velocidad al inicio del tramo.

### Criterios de aceptación
- [x] Fantasma y delta continuo con tests JVM (la pasada repetida en el emulador queda para la prueba en coche).

### Tests
- Motor: fantasma y óptimo teórico sobre pasadas de prueba.

### Estado
completado (2026-11-08, v1.5.0, junto con H16–H21) · Depende de: H15
**Hecho:** coche fantasma translúcido en el mapa, delta continuo en el HUD, tramo óptimo teórico en el análisis y «límite noventa» al entrar en un tramo.
**Pendiente:** el fantasma se mueve a saltos de 1 Hz (sin interpolar).

## H18 — Notas de copiloto de verdad

### Objetivo
Que suene como un copiloto y no como un lector de curvas.

### Alcance
- Curvas cercanas combinadas en una llamada y esperar a la entrada para cantar la siguiente.
- Editor completo de notas: fusionar, dividir, texto libre, añadir aviso.
- Reconocimiento guiado en dos pasadas con resumen de diferencias.

### Criterios de aceptación
- [x] Revisión de `copiloto-reviewer` (opus) sobre las trazas de `docs/rutas/`: 1 BLOCKER, 3 HIGH y 5 MEDIUM aplicados (goldens actualizados).

### Tests
- Goldens de notas combinadas; editor.

### Estado
completado (2026-11-08, v1.5.0, junto con H16–H21) · Depende de: H16
**Hecho:** llamadas de hasta 3 curvas encadenadas con espera a la entrada según la velocidad; editor con fusionar, dividir, texto libre y avisos; reconocimiento en dos pasadas con resumen de diferencias.
**Pendiente:** deshacer en el editor; fusionar y dividir desde el mapa en vivo.

## H19 — Ruta divertida

### Objetivo
Planificar rutas que buscan curvas por la Tramuntana, offline.

### Alcance
- Rutas alternativas de Valhalla puntuadas por curvatura y chips Rápida / Equilibrada / Curvas en el planificador, con duración y km de curvas.

### Criterios de aceptación
- [x] Hacia Sóller, Equilibrada/Curvas: 19,8 km de curvas frente a 10,9 de la rápida (emulador).

### Tests
- Enrutado con el selector en los extremos.

### Estado
completado (2026-11-08, v1.5.0, junto con H16–H21) · Depende de: H15
**Pendiente:** el recálculo con Equilibrada o Curvas pide varias rutas y tarda más que el de la rápida.

## H20 — Casco e intercom en moto

### Objetivo
Oír al copiloto y darle órdenes por el intercom Bluetooth del casco.

### Alcance
- Voz y micrófono por el intercom (SCO/A2DP), con Vosk usando el micrófono del casco.
- Fuera: Android Auto.

### Criterios de aceptación
- [ ] Prueba de Joan con su intercom.

### Tests
- Selección de ruta de audio con dobles.

### Estado
completado (2026-11-08, v1.5.0, junto con H16–H21) · Depende de: H15 · Intercom de Joan: Cardo
**Hecho:** voz por el canal de comunicación del casco (SCO o `setCommunicationDevice`) y micrófono del casco para Vosk, con vuelta al móvil si se cae; permiso Bluetooth en la bienvenida y en Ajustes > Voz.
**Pendiente:** prueba con el Cardo; dudas de la música y del interruptor en QUESTIONS.

## H21 — Noche, atajos y estadísticas

### Objetivo
Lo que quedaba en «Más adelante» y encaja sin backend: conducir de noche, entrar rápido y ver qué carreteras haces.

### Alcance
- Modo nocturno automático por la puesta y la salida del sol, calculadas sin red.
- Atajos «Conducir libre» y «Repetir último tramo»; widget «Última salida».
- Pantalla «Mis carreteras» (desde Mis tramos): mapa de calor de lo conducido, km totales, curvas por grado y carreteras con más curvas.
- Trip en la hoja de conducción: se pone a cero manteniéndolo pulsado o con «trip a cero».
- «Dónde estoy» con punto kilométrico (hitos de OSM en los datos).

### Criterios de aceptación
- [x] El tema «Día y noche» resuelve claro de día en el emulador; el atajo «Conducir libre» abre el mapa en frío.

### Tests
- Motor: puesta de sol en Palma en fechas conocidas; agregado del mapa de calor; trip.

### Estado
completado (2026-11-08, v1.5.0, junto con H16–H21) · Depende de: H15b
**Hecho:** tema «Día y noche», atajos y widget, «Mis carreteras», trip en la hoja y «dónde estoy» con punto kilométrico (`datos-2026.11.08-17`).

## H22 — Conducción limpia
### Objetivo
Lo que molestó conduciendo la v1.5.0: ver la carretera por delante y encontrar destinos pegados de Google.
### Alcance
- Banner de maniobra ~33 % más pequeño; velocidad ~25 % más pequeña en la esquina con la media al lado; coche justo por encima de la velocidad.
- Botones laterales de 56 dp y fijos; capas y notas grandes solo parado, sin mover a los demás.
- Barra «¿A dónde?» oculta en marcha salvo al tocar el mapa.
- GPS: el fused del sistema en alta precisión a 1 Hz (con Google Play el GPS crudo no fijaba en frío); registro de diagnóstico en la carpeta de la app.
- Búsqueda de direcciones de Google, abreviaturas, números y nombres ES↔CA; coordenadas con coma decimal, Plus Codes y URLs sin esquema.
- (v1.5.1, antes) copia automática de los datos para sacarlos por adb/USB.
### Criterios de aceptación
- [x] «Carrer de Ramon Berenguer III, 5, Bajos, Norte, 07002 Palma, Balearic Islands» y «39,5789682, 2,6515765» llevan al sitio.
- [x] En el emulador, en marcha: coche sobre la velocidad, botones sin saltos, sin barra de búsqueda.
### Tests
- Motor: `LectorDireccion`, abreviaturas y equivalencias, coordenadas (coma decimal, Plus Codes, sin esquema). App: cámara sobre la velocidad, botones fijos, barra en marcha, copia automática.
### Estado
completado (2026-11-14, v1.6.0, H22–H25 juntos) · ver docs/ESTADO.md

## H23 — Tramos unificados y llegada real
### Objetivo
Un mismo panel y fantasma para cualquier trozo conocido, y una hora de llegada que se cumpla.
### Alcance
- Un solo panel (tramo o subtramo) con microsectores, delta y fantasma; referencia en vivo = la del resultado final.
- Tramos de vía: cada viaje se trocea por carretera («Ma-15 · km 20→32 · hacia Manacor», ≥ 1 km) además del tramo-viaje de siempre; Mis tramos con pestañas Viajes / Carreteras (Room v21).
- Migración de lo ya guardado: tras Room v21, un trabajo único e idempotente rellena vía, km y sentido de los tramos y subtramos existentes y renombra solo los de nombre automático; pasadas, tiempos y récords intactos.
- Hora de llegada aprendida de Joan (velocidad media por vía + factor personal) y corregida en vivo; tiempo previsto guardado por viaje.
### Criterios de aceptación
- [ ] Un subtramo enseña fantasma y el mismo HUD que un tramo; el delta en vivo acaba igual que el final.
- [ ] Con los viajes de Joan, el error medio de la llegada baja frente a Valhalla solo.
- [x] Con la copia real de Joan, todos sus tramos y subtramos quedan con vía/km/sentido cuando hay PK, sin perder ninguna pasada.
### Tests
- Motor: `Fantasma` con desfase, `EstimadorLlegada`, nombre por PK y sentido. App: migración 20→21 con la copia real.
### Estado
completado (2026-11-14, v1.6.0, H22–H25 juntos) · ver docs/ESTADO.md

## H24 — Mis carreteras en el mapa y rutas conocidas
### Objetivo
Ver en el mapa por dónde te mueves y a qué ritmo, y que las rutas tiren por lo conocido.
### Alcance
- Capa de calor en el mapa en reposo (Uso / Velocidad media en Capas), ficha al tocar, oculta al guiar o circular.
- Rutas que prefieren carreteras conocidas (≤ 10 % más de tiempo).
### Criterios de aceptación
- [ ] Con la copia de Joan restaurada en el emulador, la capa se ve en reposo y desaparece al guiar.
### Tests
- Motor: media por vía sin paradas; selector con bonificación de lo conocido.
### Estado
completado (2026-11-14, v1.6.0, H22–H25 juntos) · ver docs/ESTADO.md

## H25 — Auditoría con Fable
### Objetivo
Una pasada completa con ojos nuevos antes de la siguiente prueba en coche.
### Alcance
- Auditoría completa por áreas con Fable (interfaz con capturas, navegación, notas y voz, tramos y datos, rendimiento y seguridad) en `docs/auditoria/2026-11b.md`; arreglos con sonnet; revisión final de la interfaz.
### Criterios de aceptación
- [ ] Sin hallazgos BLOCKER/HIGH abiertos; lo de producto preguntado a Joan.
### Tests
- Los que pida cada arreglo.
### Estado
completado (2026-11-14, v1.6.0, H22–H25 juntos) · ver docs/ESTADO.md

## H26 — Arreglos de conducción
### Objetivo
Corregir lo que molestó conduciendo la v1.6.0.
### Alcance
- Cruces desactivados: giros guiados sin la palabra «cruce».
- Hoja de conducción: la lupa abre la búsqueda con el teclado; la hoja no aparenta deslizarse si no se despliega.
- Opciones de ruta: igualdad por geometría, al menos dos rutas distintas y chips repetidos ocultos.
### Criterios de aceptación
- [ ] Con cruces desactivados no se oye «cruce»; los giros se siguen anunciando.
- [ ] La vista previa no muestra «Misma ruta».
### Tests
- Frases sin «cruce»; rutas iguales por geometría y alternativa forzada.
### Estado
completado (2026-11-23, v1.7.0, H26–H29 juntos) · ver docs/ESTADO.md

## H27 — Incidencias con detalle y notas en el mapa
### Objetivo
Saber qué es cada incidencia y ver las notas sobre el mapa de un vistazo.
### Alcance
- DATEX: km, sentido, carriles, municipio, límite temporal y comentario.
- Al tocar una incidencia, el mismo bocadillo que al acercarse, con detalle.
- Grado de la curva en el ápice y mini icono en las advertencias próximas, en libre y guiado.
### Criterios de aceptación
- [ ] El bocadillo al tocar muestra km y sentido cuando la DGT los manda.
- [ ] Las notas de los siguientes ~1,5 km se ven en el mapa sin saturarlo.
### Tests
- Parser DATEX sobre el fixture real; ápice de las notas.
### Estado
completado (2026-11-23, v1.7.0, H26–H29 juntos) · ver docs/ESTADO.md

## H28 — Tramos en ruta y resumen del viaje
### Objetivo
Ver dónde empieza y acaba cada tramo y entender el viaje al terminar.
### Alcance
- Tramos y subtramos conocidos en el mapa (línea, salida y meta) y «Fin de tramo en X m» en el HUD.
- Pantalla de viaje al terminar un recorrido de más de 1 km, reabrible desde el historial.
### Criterios de aceptación
- [ ] En una ruta con tramos conocidos se ven la línea y las banderas.
- [ ] Al terminar sale el resumen con km, tiempo, media, llegada y tramos.
### Tests
- Tramos que solapan una ruta; `ResumenViaje`.
### Estado
completado (2026-11-23, v1.7.0, H26–H29 juntos) · ver docs/ESTADO.md

## H29 — Ajustes en una columna y auditoría del perfil
### Objetivo
Ajustes fáciles de recorrer y un perfil que aporte conclusiones.
### Alcance
- Ajustes en una columna con categorías reagrupadas.
- Auditoría de Mis tramos y Perfil con Fable (`docs/auditoria/2026-11c-perfil.md`); Joan elige la propuesta antes de implementarla.
### Criterios de aceptación
- [ ] Ajustes en una sola columna, con vista previa en cada categoría.
- [ ] Propuestas de Fable presentadas a Joan.
### Tests
- Los de Ajustes ajustados.
### Estado
completado (2026-11-23, v1.7.0, H26–H29 juntos) · ver docs/ESTADO.md

## H29a — Todo lo del mapa se puede tocar
### Objetivo
Que cualquier icono del mapa explique qué es al tocarlo: radares, incidencias, notas y banderas. Con la v1.7.1, tocar una incidencia sigue sin mostrar nada.
### Alcance
- Diagnóstico con una línea de registro por toque y reproducción en el emulador con incidencias de prueba.
- Un solo despachador de toques con prioridad y respaldo por proximidad, y un bocadillo común por tipo.
### Criterios de aceptación
- [ ] Tocar cada tipo de icono, parado y en marcha, abre su bocadillo.
### Tests
- Prioridad de capas, proximidad, formato de cada bocadillo y selección que sobrevive al refresco.
### Estado
completado (2026-11-23, v1.8.0, H29a–H32 juntos) · ver docs/ESTADO.md

## H29b — Sistema visual común y pantallas más vistosas
### Objetivo
Un solo lenguaje WRC en toda la app, no solo en el HUD (`docs/auditoria/2026-11d-pantallas.md`). Va antes de H30 porque el tablero usa sus piezas.
### Alcance
- Piezas comunes:
  - cabecera WRC sobre la trama de carbono;
  - tarjeta de dato;
  - estado vacío ilustrado;
  - chip y selector sin azul;
  - fila de lista;
  - plantilla de mapa con panel;
  - estilos de cifra tabular;
  - transiciones y esqueletos de carga.
- Bisel en lo protagonista. Las tarjetas sobre el mapa, siempre carbón. Un solo rojo y los radios unificados.
- Inicio: «Última salida» pulsable con «Repetir último tramo».
- Trombito:
  - poses nuevas, enseñadas a Joan antes;
  - aparece en la bienvenida, al elegir voz, en los vacíos, en la carga y en el resumen del viaje.
- Hoja del copiloto en dos pestañas de icono. «?» de ayuda de notas en la hoja y en el editor. Hoja explicativa antes de «Reconocer».
- Los 3 últimos destinos como chips junto a «Ir a casa».
- Pantallas:
  - vista previa de rutas con barra de curvas y hora de llegada;
  - Mapas offline con un botón principal;
  - búsqueda con iconos por categoría;
  - «Qué le puedes decir» en chips;
  - la llegada con la forma de la meta;
  - el editor con iconos de curva;
  - los avisos unificados.
### Criterios de aceptación
- [ ] Las mismas cabecera, fondo, estado vacío y chip en todas las pantallas; sin azul de Material.
- [ ] Nada se mueve en el mapa en marcha que no informe.
### Tests
- Los de cada pantalla tocada; destinos recientes (datos).
### Estado
completado (2026-11-23, v1.8.0, H29a–H32 juntos) · ver docs/ESTADO.md

## H30 — Tablero del piloto
### Objetivo
Que el Perfil dé conclusiones y no listas (propuesta A de `docs/auditoria/2026-11c-perfil.md`).
### Alcance
- El Perfil pasa a ser un tablero de tarjetas con frase y cifra:
  - ritmo en marcha;
  - último viaje frente a la media;
  - carretera más conducida;
  - carretera más revirada;
  - curva tipo;
  - km estrenados;
  - récords de verdad;
  - velocidad por grado de curva.
- Limpieza:
  - «Mis carreteras» y la pestaña Carreteras se fusionan;
  - se quitan «Repetidos», el historial duplicado, la tarjeta de instrucciones y la Evolución vacía;
  - la primera pasada deja de contar como récord;
  - la media pasa a ser en marcha;
  - el vocabulario queda en viaje, tramo y pasada.
### Criterios de aceptación
- [ ] Ninguna tarjeta sale vacía: si no hay datos suficientes, no aparece.
### Tests
- `ConclusionesPiloto` y velocidad por grado (motor, TDD).
### Estado
completado (2026-11-23, v1.8.0, H29a–H32 juntos) · ver docs/ESTADO.md

## H31 — Carreteras como protagonistas
### Objetivo
Una ficha por carretera (propuesta B).
### Alcance
- Sentido de los tramos de vía estable frente a cambios de OSM (pendiente de `2026-11b`).
- Nombre por el pueblo más cercano a la meta, o por el rumbo si no hay pueblo.
- Ficha de carretera con:
  - ritmo por sentido;
  - curvas por km y reparto por grado;
  - km conocidos;
  - tramos sobre una regla de km.
### Criterios de aceptación
- [ ] Cada carretera conducida tiene ficha con datos de los dos sentidos si los hay.
### Tests
- Agregado por carretera y sentido; nombre por pueblo.
### Estado
completado (2026-11-23, v1.8.0, H29a–H32 juntos) · ver docs/ESTADO.md

## H32 — Temporada
### Objetivo
Progresión tipo juego WRC (propuesta C).
### Alcance
- Temporada con:
  - km por semana;
  - racha;
  - hitos de km, curvas y carreteras;
  - carné de carreteras;
  - vitrina de récords que mejoran;
  - resumen del mes compartible como imagen.
- Nivel de piloto solo por km, curvas, carreteras y constancia.
### Criterios de aceptación
- [ ] Nada premia la velocidad en carretera abierta.
### Tests
- Hitos, racha y nivel (motor, TDD).
### Estado
completado (2026-11-23, v1.8.0, H29a–H32 juntos) · ver docs/ESTADO.md

## H12a — Ficha y vídeo de Play
### Objetivo
Dejar Rally Copilot listo para Google Play: ficha completa, capturas, vídeo promocional y pasos para conectar el CI (petición de Joan, 2026-11-25).
### Alcance
- Textos de la ficha (`distribution/listing/es-ES/`), política de privacidad (`docs/privacidad.md`) y checklist de Play Console en `docs/play.md` (contenido de la app, seguridad de los datos, servicios en primer plano).
- Capturas enmarcadas con titular (1080×1920) generadas por `scripts/ficha-play.mjs --capturas` a partir de capturas reales en el emulador (Sa Calobra).
- Vídeo promocional horizontal (Remotion en `video/`, ~30 s, estilo retransmisión de rally, música CC0 + voz del copiloto) con `scripts/video/promo.mjs` y skill `video-promo`.
- Clips cortos para las declaraciones de servicios en primer plano (ubicación, micrófono, descargas).
- Fuera: la subida a YouTube y el alta en Play Console (Joan); activar `PLAY_HABILITADO` (cuando Joan dé la cuenta de servicio).
### Criterios de aceptación
- [x] Textos dentro de los límites (30/80/4000) y sin frases que Play prohíbe ni la marca «WRC».
- [x] 6–8 capturas 1080×1920 sin alfa, revisadas una a una.
- [x] MP4 1920×1080, 30 fps, 28–34 s, con audio, la app visible antes del segundo 10.
- [x] `docs/play.md` con los valores exactos para cada formulario de Play Console.
### Tests
- Scripts de docs y de assets en verde; ffprobe del vídeo; no se toca código de la app.
### Estado
completado (2026-11-25) a falta de los pasos de Joan en Play Console y YouTube (ver docs/play.md § Checklist) · sin versión nueva: la ficha no cambia la app

## H33 — Salida con luces y dos fantasmas
### Objetivo
El crono no arranca solo al entrar a conducir, y se corre contra dos fantasmas (petición de Joan, 2026-12-02).
### Alcance
- La salida es siempre una cuenta atrás de 5 luces con voz.
  - Con ruta guiada arranca sola al iniciar la ruta; en libre, con el botón «Salida».
  - Mapa, GPS, voz y avisos funcionan desde el principio.
  - El cronometraje, los fantasmas y la grabación del viaje empiezan tras la salida.
- Dos fantasmas, cada uno con su color: récord (dorado) y media (gris/azul).
  - La media es una pasada sintética: el tiempo medio en cada distancia.
  - El delta principal va contra el récord y otro pequeño contra la media.
### Criterios de aceptación
- [x] Antes de la salida no se graba el recorrido ni se cronometra ningún tramo.
- [x] En el mapa se ven los dos fantasmas y en el HUD los dos deltas (tests; en el emulador solo se vio el récord, falta verlo en coche).
### Tests
- `PasadaMedia` y fantasma ideal (motor, TDD).
- Salida y fantasmas en `SesionCrono`.
### Estado
completado (2026-12-02, v1.9.0) · ver docs/ESTADO.md

## H34 — Tramos que crecen
### Objetivo
Acabar con los tramos partidos, solapados y que terminan antes de tiempo en una misma carretera.
### Alcance
- Se fusionan los tramos de vía con la misma vía y sentido que se solapan o están a 500 m o menos.
  - Los trozos antiguos pasan a sectores, con sus récords.
  - Cubrir más carretera alarga el tramo.
  - Migración de los tramos que ya están guardados.
- Los tramos-viaje pasan a ser solo historial: ni se pintan ni se cronometran en vivo.
### Criterios de aceptación
- [x] La Ma-15 decreciente de Joan queda como un solo tramo con 3 sectores.
- [x] No corren dos cronos a la vez.
### Tests
- `FusionTramosVia` (motor, TDD).
- Migrador sobre una copia real de los datos.
### Estado
completado (2026-12-02, v1.9.0) · ver docs/ESTADO.md

## H35 — Secciones en ruta guiada
### Objetivo
Con ruta, los tramos conocidos seguidos se corren como una sola sección continua.
### Alcance
- Se agrupan los tramos consecutivos de la ruta que están a 500 m o menos.
  - Cada sección lleva un solo crono, un HUD y un «Fin de tramo».
  - El fantasma de la sección es el ideal: la mejor pasada de cada tramo.
- Se siguen guardando los tiempos de cada tramo de vía.
### Criterios de aceptación
- [x] La ruta Palma→Manacor por la Ma-15 se corre en una sección y no en tramos sueltos (tests; sin probar en el emulador).
### Tests
- Secciones en `TramosEnCamino` (motor, TDD).
- `SesionCrono` con una sección compuesta.
### Estado
completado (2026-12-02, v1.9.0) · ver docs/ESTADO.md

## H36 — Mapa limpio y avisos
### Objetivo
Arreglos vistos con la v1.8.0.
### Alcance
- Interruptores nuevos «Resaltos» y «Rasantes».
  - Lo que esté desactivado tampoco sale en el mapa.
- El subrayado ámbar se queda pintado bajo y tras el coche.
- No se marca un falso rasante al pasar bajo un puente o una rotonda elevada (Ma-15).
- Las incidencias de la DGT se refrescan cada 10 min mientras se conduce.
### Criterios de aceptación
- [x] Con cruces o rasantes desactivados no hay ningún icono suyo en el mapa.
- [x] No hay rasante bajo la rotonda elevada de la Ma-15 (test sintético; falta la geometría real).
### Tests
- `FiltroIndicaciones`.
- `AlturasRuta` bajo el paso elevado.
- `CalculadorTramosPorDelante`.
- `SesionAlertas` con tiempo virtual.
- Migración de Room a v23.
### Estado
completado (2026-12-02, v1.9.0, H33–H36 juntos) · ver docs/ESTADO.md

## H37 — Rejilla de tramos compartidos
### Objetivo
Tramos idénticos en todos los móviles, para poder comparar tiempos entre amigos.
### Alcance
- Script en `rally-copilot-data` que corta cada carretera con referencia en pueblos y cruces importantes, y subdivide si pasa de ~8 km.
- Cada celda tiene:
  - un id con región (`es.07.ma-10.c.012`);
  - una huella de su geometría;
  - herencia de ese id entre versiones por geometría.
- La app cronometra en local por celda.
### Criterios de aceptación
- [ ] Dos móviles con viajes distintos obtienen el mismo id de celda en la Ma-10.
### Tests
- Corte híbrido y herencia de ids por geometría (scripts del repo de datos, motor).
### Estado
completado (2026-12-03, v2.0.0, H37–H47 juntos) · ver docs/ESTADO.md

## H38 — Grupos y ranking interno
### Objetivo
Ranking interno de cada grupo de amigos, sin servidor.
### Alcance
- Identidad con clave (Keystore) incluida en la copia de seguridad.
- Varios grupos privados, con invitación por QR o enlace.
- Se comparten automáticamente los récords por celda con su curva distancia-tiempo, sin coordenadas.
- El ranking se fusiona en Room.
- Sincronización por archivo y por Wi-Fi local.
- Pantalla única de normas.
### Criterios de aceptación
- [ ] Una pasada compartida no contiene coordenadas y una firma alterada se rechaza; la identidad sobrevive a restaurar la copia.
### Tests
- Formato y firma de pasada (motor, TDD); fusión en Room; migración.
### Estado
completado (2026-12-03, v2.0.0, H37–H47 juntos) · ver docs/ESTADO.md

## H39 — Sincronización automática por relays públicos
### Objetivo
Sincronizar el grupo a distancia sin servidor propio.
### Alcance
- Prueba real de relays (límites, latencia, cortes con datos móviles).
- Nostr cifrado con la clave del grupo, publicando en 2–3 relays a la vez.
- Lista de relays en `rally-copilot-data`.
### Criterios de aceptación
- [ ] Un récord llega al otro móvil por relays públicos con datos móviles; sin cobertura se entrega al recuperarla.
### Tests
- Prueba real de relays documentada; cifrado y reintentos (JVM).
### Estado
completado (2026-12-03, v2.0.0, H37–H47 juntos) · ver docs/ESTADO.md

## H40 — Sesión en vivo: presencia
### Objetivo
Ver en el mapa a los coches del grupo durante una sesión.
### Alcance
- De 2 a 4 coches del grupo en el mapa, con eventos efímeros cada 2–3 s.
- Sin cobertura, la posición se estima sobre la carretera; a los ~60 s queda fija con «hace N s».
### Criterios de aceptación
- [ ] Con 60 s sin datos el otro coche queda fijo con «hace N s»; nada queda guardado fuera de los móviles.
### Tests
- Dos emuladores con gps-replay; estimación de posición (motor).
### Estado
completado (2026-12-03, v2.0.0, H37–H47 juntos) · ver docs/ESTADO.md

## H41 — Tiempos compartidos y ruta con líder
### Objetivo
Tiempos de todos en vivo y ruta en fila con líder; estreno de la 2.0.
### Alcance
- Tabla en vivo por celda.
- Fila de coches cuyo orden solo se cambia parado, con el intervalo al de delante.
- Avisos «líder parado» y «reagrupar».
- La geometría de la ruta se comparte.
- Ficha de Play y política de privacidad rehechas.
### Criterios de aceptación
- [ ] El segundo sigue la geometría del líder y oye las mismas notas; avisos «líder parado» y «reagrupar».
### Tests
- Sesión simulada con dos emuladores; tabla en vivo (JVM).
### Estado
completado (2026-12-03, v2.0.0, H37–H47 juntos) · ver docs/ESTADO.md

## H42 — Región como concepto
### Objetivo
Que la app deje de suponer Mallorca sin cambiar nada visible.
### Alcance
- Manifest por regiones.
- Constantes y archivos por región.
- Plano local en `IndiceVias` y vías cargadas por proximidad.
- Mallorca es la única región.
### Criterios de aceptación
- [ ] Con Mallorca como única región todo funciona igual y los ids llevan región.
### Tests
- Regresión completa; plano local de IndiceVias (motor).
### Estado
completado (2026-12-03, v2.0.0, H37–H47 juntos) · ver docs/ESTADO.md

## H43 — Pipeline por comunidades
### Objetivo
Generar los datos por comunidad autónoma.
### Alcance
- Workflow en matriz por comunidad autónoma.
- Baleares completa primero.
- Cada componente troceado por debajo de 2 GiB.
### Criterios de aceptación
- [ ] La matriz genera Baleares completa con cada archivo < 2 GiB.
### Tests
- Scripts del repo de datos con su suite de tests.
### Estado
completado (2026-12-03, v2.0.0, H37–H47 juntos) · ver docs/ESTADO.md

## H44 — Varias regiones en el móvil
### Objetivo
Usar varias regiones a la vez en el móvil.
### Alcance
- Gestor de packs.
- Mapa con varias fuentes.
- Valhalla con un pack base y packs regionales.
- Búsqueda y Vosk por pack.
### Criterios de aceptación
- [ ] Se calcula una ruta entre dos comunidades peninsulares con sus dos packs instalados. **No cumplido en la v2.0**: Valhalla solo admite un `tile_extract`; hoy un enrutador por región y aviso claro (ver investigacion/enrutado-offline.md § Varias regiones).
### Tests
- Gestor de packs y carga por proximidad (JVM); emulador.
### Estado
completado (2026-12-03, v2.0.0, H37–H47 juntos) · ver docs/ESTADO.md

## H45 — Península, Cataluña, País Vasco y Canarias
### Objetivo
Abrir toda España con incidencias completas.
### Alcance
- Todas las comunidades.
- Relieve opcional.
- Ejes y PK generalizados.
- Incidencias de la DGT, el SCT y Euskadi desde el primer día.
- Zona horaria y MDT de Canarias.
### Criterios de aceptación
- [ ] Incidencias de DGT, SCT y Euskadi visibles en sus zonas; hora de Canarias correcta.
### Tests
- Lectores de feeds (TDD); muestras reales en fixtures.
### Estado
completado (2026-12-03, v2.0.0, H37–H47 juntos) · ver docs/ESTADO.md

## H46 — Fantasma de un amigo
### Objetivo
Correr contra el fantasma de un amigo.
### Alcance
- Un tercer fantasma a partir de la curva compartida de un miembro del grupo.
### Criterios de aceptación
- [ ] El fantasma del amigo aparece junto al récord y la media.
### Tests
- Referencia desde la curva compartida (motor).
### Estado
completado (2026-12-03, v2.0.0, H37–H47 juntos) · ver docs/ESTADO.md

## H47 — Walkie
> Todo el bloque H37–H47 sale junto en la **v2.0.0** (decisión de Joan, 2026-12-02).
### Objetivo
Hablar con el grupo sin soltar el volante.
### Alcance
- Notas de voz cortas en Opus por el canal del grupo.
- Se activan con un botón o con la orden «Copiloto, radio».
- La nota del copiloto siempre tiene prioridad.
### Criterios de aceptación
- [ ] La nota del copiloto nunca queda pisada por la radio.
### Tests
- Prioridades de audio (JVM); prueba con el intercom.
### Estado
completado (2026-12-03, v2.0.0, H37–H47 juntos) · ver docs/ESTADO.md

## v2.1 — Grupos y regiones a la vista
### Hecho
- Tarjeta Grupos en Inicio y sección Regiones siempre visible, con reintento del índice.
### Estado
completado (2026-12-04, v2.1.0, GitHub y Play interna/alpha)

## v2.2 — Tras usar la 2.1 (feedback del 2026-12-06)
### Objetivo
Pulir la conducción y los grupos con lo visto en el coche: menos botones, un panel inferior que lo recoja todo,
fantasma siempre en guiado y una interfaz que siga el tema.
### Alcance (hecho)
- Fantasma de toda la ruta guiada (mejor viaje + ideal de lo conocido); pasadas duplicadas (epoch, índice único, Room v27).
- Crono mínimo en guiado: línea fina vertical con sectores y microsectores; datos solo al cerrar sector.
- Curvas solo a ≤ 1 km y zoom dinámico.
- Cuaderno de notas a pantalla casi completa con páginas a mano.
- Mapa: 3 botones a la derecha (recentrar/brújula, casco, capas); el casco solo cambia de modo; panel inferior como hoja
  arrastrable (plegada · media · completa) con micrófono, notas, «Salir juntos», radio, notas simplificadas y avisos.
- Sesión: sin tarjeta flotante, ceder liderazgo, el seguidor sigue al líder, «Esperando al grupo» estando solo.
- Grupos con pestañas y mapa, bloquear y regenerar invitación, `.rcgrupo` que abre la app; Mis carreteras unificada,
  Perfil con Temporada primero, Ajustes en 5 secciones; botones, paneles y banner siguen el tema claro/oscuro.
- Estela gris por encima de los tramos; datos de las 19 comunidades con relieve (pipeline en tandas y espejo).
### Criterios de aceptación
- [x] Gate y scripts en verde.
- [x] Revisión de Joan en el emulador y visto bueno antes del deploy.
- [ ] Release de datos con las 19 comunidades con relieve.
### Estado
completado (2026-12-06, v2.2.0, GitHub y Play interna/alpha) · ver docs/ESTADO.md

## v2.3 — Tras conducir con la 2.2 (2026-12-09)
### Hecho
- Fantasmas con carácter (récord vacilón, media buena gente); avisos seguidos agrupados («grupo de semáforos», ≤ 100 m) y enfriamiento de 15 s del mismo aviso.
- Voz por canales activables (Alertas, Notas, Ruta) con atajos Silencio y Completo (Room v29).
- Fuerzas G desde el GPS: medidor en el panel inferior y estilo de conducción por viaje y total en Perfil y en el resumen (Room v28).
- Llegada estimada con semáforos, stops, cedas y rotondas, y el factor personal por fin conectado a la conducción.
- Freno de recálculos (20 s entre recálculos, arranque tranquilo), reconexión de relays con backoff real, frases sin «y» colgada, registro de canales de voz y fallos de TTS, sin tramos VIAJE basura.
- Pipeline de datos: Canarias aparte, rangos de altura y reintentos de publicación.
- Recálculo con rumbo (sin pedir media vuelta), «Tu camino» (ruta habitual con ≥ 3 viajes), notas que se encogen sin cortarse, agrupación de avisos a 250 m, Perfil con «Cómo conduces» y 24 medallas.
- Repo sin Dependabot ni menciones del asistente; historial reescrito sin quitar commits.
### Estado
en cierre (2026-12-09) · gate en verde y revisión de Joan en el emulador antes de publicar

## v2.4 — Tras conducir con la 2.3 (2026-12-11)
### Hecho
- Rutas por tiempo personal total (ritmo por vía, factor, esperas de semáforos/stops/cedas/rotondas, incidencias DGT con corte que descarta), «Tu camino» con aproximación habitual y origen flexible, recálculo que respeta tu vía (mejora ≥ 2 %, tope 1,6×), ETA en vivo = prevista.
- Conducción: micrófono en la fila, desplegable con chips para todos los avisos del mapa (radares e incidencias ocultan su capa), medidor G ampliable, «Conducir» abre el mapa en reposo y la bandera arranca, ubicación del trabajo.
- Mapa: fantasmas con flecha, inicial, rótulo (nombre, velocidad, distancia) y tarjeta; fantasmas de todos los miembros del grupo con sus curvas reales; animación «buscando camino»; modo caos (5 toques) y senda arcoíris (pulsación larga).
- Notas: escuadras y horquillas que salen, stop/cruce delante, rotondas con salida, filtro de picos GPS; banner de maniobra con letra fija y sin «…» (salvo calles).
- Perfil único con KPIs Todo/Mes, vitrinas de trofeos por categoría con detalle y baremos, análisis G del viaje (rosa de calor por maniobra, picos en lista, tiempo y mapa), Mis carreteras con menos texto.
- Room v30 (trabajo, avisos ocultos, rosa/picos G, pasada real de sección, exploración), editor con deshacer/fusionar/dividir también en el mapa, incidencias SCT/Euskadi por PK, walkie con efecto de radio.
- Repetición 3D: guion de cámara, lector PMTiles/Terrarium, rótulos WRC, pantalla con todas las opciones, zonas privadas y música CC0. El render (terreno, rama `spike/repeticion-render`) se une en la 2.5; en la 2.4 «Generar» indica que aún no está disponible.
### Estado
publicada (2026-12-11)

## v2.5 — Repetición 3D, iconos y descarga por capas (2026-12-13)
### Hecho
1. **Repetición en vídeo funcionando**: render OpenGL ES 3.0 propio (terreno, satélite PNOA, cielo y mar) unido a `GeneradorRepeticionGl` con rótulos WRC, música CC0 con cortes al ritmo, voz del copiloto en la curva destacada (música −12 dB), fantasma del récord en 3D, el icono de posición del usuario como coche y rastro rojo solo en lo recorrido. Corredor de satélite y relieve por rangos HTTP (vídeos fuera de Mallorca, z19 en los destacados) con precarga para no cambiar de nitidez. Escucha previa de la música en las opciones.
2. **Iconografía unificada** (maqueta de Fable aprobada, `docs/investigacion/iconografia-2.5.md`): alertas DGT/SCT/Euskadi por subtipo, avisos, chips y pantallas con un solo sistema; 11 iconos de posición personalizables, la flecha por defecto.
3. **Descarga por comunidad por capas**: mapa y vías siempre; relieve sí/no; satélite no/general/detallado con su tamaño.
4. **Rutas entre comunidades**: Valhalla encadena las regiones y busca el cruce con el paquete base.
5. **Avisos nuevos**: paso de peatones, bandas sonoras, obras programadas refrescadas a diario con aviso.
6. **Tras conducir con la 2.4**: cierres por memoria (vías solo de las regiones de la ruta), retraso del GPS (sin cola acumulada), animación de búsqueda de ruta, notas con texto completo sin cortes y transición al pasar a la siguiente, canales de voz por llamada (las notas ya no cantan la ruta), resaltos/rasantes/compresiones (nodos solo de la vía seguida, puentes por salto del MDT, «grupo de tres resaltos»), fantasmas con info al tocar y más charla (también los amigos), radares avisados ~30 s antes.
7. **Limpieza**: los BAJA de las revisiones de la 2.4; revisión independiente por frente y 10 gates.
### Estado
**Publicada** (GitHub y Play interna/cerrada, 2026-12-13).

## v2.6 — Pendiente
- Vitrina: colores de la rejilla y cambiar el icono desde el mapa; punto «nuevo» en los trofeos; `sharedBounds` en la transición.
- Salida de minirotondas; salto de ancho al aparecer la nota siguiente; destello de 1–2 fotogramas de la ruta antes de ocultarla.
- Repetición: horizonte de la cámara en valles cerrados (13–54 % de visibilidad parcial); medición en el Poco F3 por USB.
- Test intermitente `UncaughtExceptionsBeforeTest` (una excepción de corrutina de otro test se cuela en el siguiente `runTest`).
- Aviso de paso de peatones también en el cuaderno impreso (decidido por Joan, 2026-12-18).
- Pendiente de antes: topónimos de Vosk, NAP de la DGT.

## Más adelante
- Retoques de H29b aplazados para no retrasar la v1.8.0: iconos por categoría en la búsqueda, Dibujar ruta con la plantilla «mapa con panel» y un solo snackbar en toda la app.
- Pendientes de hitos anteriores: topónimos que Vosk no reconoce, condiciones del NAP de la DGT y del CNIG, «Abrir con» desde gestores de archivos reales, H11 (voz de Moya) y H12 (Play).
- **H14 (prueba en coche): descartado** (2026-12-18); lo cubre conducir con la 2.5. **H11** (voz de Moya) sigue vigente.

## Cambios respecto a la propuesta inicial
- **H1** deja el corredor z17–18 y la zona manual z18–19 para **H9**, porque dependen de rutas y tramos guardados.
- **H3** incluye una presentación provisional en texto para validar las notas antes de la voz.
- **H8** incorpora la edición de sectores arrastrando sobre el mapa (pedida en §4.7).
- **H11** puede empezar en paralelo en el PC (pipeline de `voice-lab/`) en cuanto Joan aporte material, aunque la integración en la app espere a H4.
