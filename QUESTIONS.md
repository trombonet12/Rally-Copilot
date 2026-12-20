# Preguntas abiertas

> Propósito: dudas de producto, interfaz o alcance que decide Joan · Audiencia: Joan · Actualizado: 2026-12-20 · Relacionado: [ROADMAP.md](ROADMAP.md), [docs/DECISIONES.md](docs/DECISIONES.md)

Cada pregunta: contexto, opciones y **recomendación**. Mientras no hay respuesta se sigue con lo que no depende de
ella. Las preguntas se hacen en el chat de 4 en 4 hasta acabarlas; la respuesta pasa a DECISIONES.md y la pregunta
se marca como respondida. Ordenadas por el hito que bloquean.

Estado: **3 abiertas** (2026-12-20) · todas respondidas en el chat (2026-10-28, 2026-10-31, 2026-11-01, 2026-11-07, 2026-11-08 y 2026-11-14). Las respuestas están en [docs/DECISIONES.md](docs/DECISIONES.md#respuestas-de-joan-a-questionsmd-2026-10-28).

## Abiertas (2026-12-20): rutas y carreteras conocidas
Salen de `docs/informes/2026-12-20-rutas-carreteras-conocidas.md`; no bloquean nada (hoy Equilibrada y Curvas mantienen sus topes de ×1,25 y ×1,6 sobre la rápida de Valhalla).
- **Tope en minutos para Equilibrada y Curvas.** Contexto: sus techos son relativos (×1,25 y ×1,6), así que en 30 min dan 37 y 48 min, pero en 3 h dan 3 h 45 min y casi 5 h. Opciones: (a) dejarlo como está; (b) añadir un tope absoluto, p. ej. +15 min en Equilibrada y +30 min en Curvas, además del factor; (c) tope absoluto solo en trayectos largos (> 1 h). **Recomendación: (b)** con esos valores: en trayectos cortos no cambia nada y evita las vueltas enormes de los largos.
- **Candidatas por vías conocidas para la Rápida.** Contexto: con «Tu camino» fuera, lo conocido solo mueve la Rápida cuando una de las 3 variantes fijas de Valhalla (pocas autovías, sinuosa, muy sinuosa) cae dentro del tope (+15 %, +8 min, +25 % km) y es más conocida; en los logs del Poco F3 (2026-12-19) esas variantes daban la misma ruta que la Rápida y no había nada que elegir. Opciones: (a) dejarlo así (lo conocido solo desempata); (b) generar una candidata extra por las vías más conocidas de la zona (un punto de paso en ellas, como la ruta «por la vía actual» del recálculo) y pasarla por los mismos topes; (c) ofrecer en Ajustes un interruptor «Preferir mis carreteras» que active (b). **Recomendación: (b)**: es lo que pidió Joan («la rápida y las demás tengan en cuenta sus carreteras conocidas») y los topes impiden que repita la vuelta de 1 h 40 min; (c) si prefiere poder apagarlo.
- **Aviso «+X min» en el chip de la ruta.** Contexto: la ruta elegida puede ser más lenta que la más rápida (por lo conocido o por el perfil) y hoy no se ve. Opciones: (a) nada; (b) «+4 min» pequeño bajo el tiempo en Equilibrada y Curvas; (c) «+4 min» en cualquier chip que no sea la más rápida, incluida la Rápida si lo conocido la apartó de la más rápida personal. **Recomendación: (c)**: es la forma de que Joan vea cuánto cuesta lo conocido antes de salir.

## Respondidas tras usar la v1.5.0 (2026-11-14, en el chat)
Van a H22–H25 (ver [ROADMAP.md](ROADMAP.md)).
- **Botones laterales:** todos de 56 dp y fijos en su hueco (micro, modo, silencio, recentrar/brújula); capas y notas grandes solo parado, arriba, sin mover a los demás.
- **Tramos y subtramos:** un solo panel con microsectores, delta y fantasma para los dos; detección por geometría y nombre por vía, km y sentido cuando haya PK («Ma-10 · km 12,3→18,7 · hacia Sóller»).
- **Mapa de calor:** capa en el mapa en reposo, encendida por defecto; en Capas se elige «Uso» o «Velocidad media»; tocando una carretera, pasadas y media; se oculta al guiar y al circular en libre.
- **Auditoría:** Fable audita por áreas y sonnet arregla; Fable revisa la interfaz al final con capturas.
- **Rutas conocidas:** preferencia suave: entre rutas de hasta ~10 % más de tiempo, la que tenga más km ya conducidos.
- **Hora de llegada:** aprendida de Joan (velocidad media real por vía, factor personal para las desconocidas) y corregida en vivo; se guarda el tiempo previsto de cada viaje.
- **Barra «¿A dónde?»:** en marcha (> 20 km/h) no aparece sola; solo al tocar el mapa o parado. En guiado, solo con la lupa.
- **Coche y velocidad:** velocidad ~25 % más pequeña en la esquina inferior izquierda, media del tramo al lado; el borde inferior del coche un pelo por encima de la velocidad. Banner de maniobra ~33 % más pequeño.
- **Tramos de vía (tras ver sus datos: los tramos guardados son viajes de 3–4 carreteras):** las dos cosas: se mantiene el tramo-viaje y además cada viaje se trocea en tramos de vía («Ma-15 · km 20→32 · hacia Manacor», ≥ 1 km) con fantasma y récords; Mis tramos con dos pestañas.
- **GPS que no fijaba (viaje del 2026-11-14 07:33):** la app no pillaba GPS y Google Maps sí; se arregla en H22 pidiendo el fused en alta precisión.
- **Tramos ya guardados:** la app los migra sola al sistema de vía, km y sentido, sin perder datos.
- **Pantalla encendida (auditoría H25):** solo conduciendo (libre o guiado); en reposo se apaga normal.
- **Atascos (auditoría H25):** un atasco que avanza retrasa la llegada; solo estar quieto del todo más de 2 min cuenta como parada.
- **Datos:** sin exportar a mano: copia automática en la carpeta externa de la app (con interruptor) para sacarla por adb/USB.

## Respondidas al cerrar H16–H21 (2026-11-08, en el chat)
- **«Cuidado» en las horquillas:** se deja como está.
- **Seises dentro de cadenas largas:** se cantan todos.
- **Simplificado:** se deja como está (grados 1–3, cuatros con radio ≤ 45 m y peligros); se revisa tras la prueba en coche.
- **Música del Cardo y escucha:** un ajuste para elegir si «Copiloto» escucha siempre por el casco o solo al pulsar.
- **«Audio por el casco»:** interruptor Automático / Apagado en Ajustes > Voz.
- **Fantasma:** suavizado entre posiciones.
- **Tema:** «Día y noche» pasa a ser el predeterminado, también en las instalaciones existentes.
- **Secretos de firma:** borrados los duplicados de repositorio; quedan solo en el Environment `release`.

## Respondidas tras la prueba en coche de la v1.3.4 (2026-11-08, en el chat)
Van a H15b salvo lo indicado.
- **Píldora y coche:** la cámara sube el coche por encima de la píldora y los botones, midiendo su altura.
- **Centrar:** visible siempre que el mapa no siga al coche; en marcha vuelve a seguirlo solo a los 10 s sin tocar el mapa (sustituye a «recentrar se oculta por encima de 20 km/h»).
- **Subtramos:** cualquier trozo ≥ 1 km de un tramo guardado, en su sentido, entrando o saliendo por cualquier punto; delta en vivo y resumen al salir; se compara con todos los tramos y viajes anteriores que pasen por esas carreteras. Cada viaje se sigue guardando como tramo.
- **Cruces y puentes:** apagados de base, también en las instalaciones existentes; interruptor nuevo de puentes.
- **Hitos:** H16–H20 y «Más adelante» (H21), encadenados con una versión por hito y la prueba en coche al final. H11 (Moya) y H12 (Play) siguen pospuestos. Intercom: Cardo.
- **H16:** antelación automática por velocidad con nivel Pronto/Normal/Tarde; modo simplificado con grados 1–3 y peligros.
- **H17:** coche fantasma en el mapa y delta continuo.
- **H19:** chips Rápida / Equilibrada / Curvas en el planificador.
- **H21:** modo nocturno por la puesta y salida del sol; atajos «Conducir libre» y «Repetir último tramo» y widget de la última salida; pantalla «Mis carreteras» con mapa de calor y estadísticas; trip en la hoja que se pone a cero manteniéndolo pulsado o por voz.

## Respondidas en la auditoría (2026-11-07, en el chat)
Contexto y opciones en [docs/auditoria/2026-11.md](docs/auditoria/2026-11.md). Todo va a H15 salvo lo indicado.
- **Alcance:** todo en H15, con las refactorizaciones grandes, y una sola versión al final.
- **Peso:** además de lo seguro (arm64, espeak solo español), la segunda voz y el relieve con curvas se descargan al elegirlos y quedan offline.
- **Futuro:** H16 Calibración en coche, H17 Pasada con fantasma, H18 Notas de copiloto de verdad, H19 Ruta divertida y H20 Casco e intercom (Joan va en moto con intercom). Sin Android Auto.
- **Aviso de GPS:** banda a ~10 s, voz solo si la pérdida dura más de ~30 s, con histéresis y enfriamiento; «GPS recuperado» solo si antes se dijo «Sin señal GPS».
- **Exceso y media del tramo:** detrás de notas y maniobras, con frases cortas («límite ochenta», «media alta»); radares fijos y cortes mantienen la prioridad máxima.
- **Menos voz:** «radar, sentido contrario» sin voz; el aviso inminente sin el nombre de la vía; «recalculando» por voz si se sale de la ruta más de 5 s. Las obras se siguen anunciando en cada viaje.
- **Ajustes de voz nuevos:** interruptores de radares, incidencias y velocidad, y velocidad de habla normal/rápida, con vista previa y desde la hoja del copiloto.
- **«Copiloto» por defecto:** se mantiene; se mide la batería con y sin escucha y se decide con las cifras.
- **✕ de terminar:** con crono o grabación en marcha pide un segundo toque («Toca otra vez para terminar», 3 s).
- **Botones conduciendo:** silencio, modo y micrófono a 64 dp; capas, notas grandes y recentrar se ocultan por encima de 20 km/h.
- **Banner de nota:** «· 100 m» con unidad y atenuado; solo destaca la distancia a la curva.
- **Sin límite conocido:** señal gris con «?».
- **Nombres de tramos:** «Origen → Destino» con las carreteras de subtítulo.
- **Privacidad:** confirmar los GPX/KML que llegan de otras apps; avisar al exportar que la copia incluye recorridos y Casa. Sin cifrado ni nota del IGN.
- **Exportar y compartir tramos y notas** como archivo: sí, en H15.
- **Decisiones de H14c tomadas por el agente:** confirmadas todas.

## Respondidas al cerrar H9 y empezar H10 (2026-11-02, en el chat)
- **Borrar satélite** incluye el detalle; precarga **solo con satélite**. **Notas grandes:** botón en el panel. **Rápidos:** botón que abre un panel. **Tema:** oscuro, claro y sistema.

## Respondidas al cerrar H8 y empezar H9 (2026-11-02, en el chat)
- **Aviso tras «Copiloto»:** tic corto. **Satélite:** z18 automático con WiFi en corredor + manual z18–19. **Importar:** compartir y botón. **Dibujar:** tocando puntos.

## Respondidas al empezar H8 (2026-11-02, en el chat)
- **Hablar:** botón en la app que pausa la música (no el del volante). **Activación:** «Copiloto», desactivada. **Órdenes:** repite, más pronto/tarde, silencio/habla, marca aquí. **Editar en el mapa:** parado o desde el tramo.

## Respondidas al empezar H7 (2026-11-01, en el chat)
- **Abrir análisis:** Mis tramos + botón en la meta. **Comparar:** la mejor, eligiendo otra. **Nombres:** automáticos y editables. **Lista:** todos, con filtros Repetidos y Favoritos.

## Respondidas al cerrar H5B (2026-11-01, en el chat): A, A y A

### Cambiar de destino durante el guiado
- **Contexto:** guiando, al mantener pulsado un punto la tarjeta solo ofrece «Añadir parada».
- **Opciones:** A) añadir también «Ir aquí» (sustituye el destino y conserva las paradas pendientes); B) como ahora.
- **Recomendación:** A.

### Buscar durante el guiado
- **Contexto:** guiando no hay barra de búsqueda; las paradas solo se añaden manteniendo pulsado.
- **Opciones:** A) icono de lupa en el panel que abre la búsqueda para añadir parada o cambiar destino; B) como ahora.
- **Recomendación:** A.

### Paradas al elegir otro destino en la vista previa
- **Contexto:** hoy se conservan las paradas al cambiar de destino; para empezar de cero se cancela la ruta con la X.
- **Opciones:** A) conservarlas (como ahora); B) borrarlas.
- **Recomendación:** A.

## Respondidas al empezar H5B (2026-11-01, en el chat)
- **Orden:** H5B antes de terminar H6. **Mantener pulsado:** tarjeta Ir aquí / Añadir parada. **Paradas:** en el orden añadido. **Buscador:** todo (con negocios), por palabras.

## Respondidas al empezar H6 (2026-11-01, en el chat)
- **Libre:** todo trayecto ≥ 1 km es tramo y se compara si coincide con uno guardado. **Delta por voz:** sectores y meta. **Microsectores:** uno por km. **HUD:** completo solo con tramo conocido.

## Respondidas al empezar H5 (2026-11-01, en el chat)
- **Exceso de velocidad:** límite + 10 %. **Radares fijos:** según la velocidad (≈ 15 s). **Radares de tramo:** velocidad media en pantalla. **Incidencias fuera de ruta:** a ≤ 3 km.

## Respondidas al empezar H4 (2026-11-01, en el chat)
- **Modo inicial del copiloto:** Copiloto completo (notas, maniobras y alertas; delta y parciales cuando exista H6).
- **Modo «Solo alertas»:** también dice las maniobras de navegación.
- **Voz por defecto:** la elige Joan en el primer uso (diálogo davefx / sharvard con «Probar»); luego se cambia en Ajustes.
- **Distancia hasta la nota:** sí, en la tarjeta grande de la franja (ver abajo).
- **Datos dentro del APK** (petición de Joan): todo menos el satélite; en Mapas offline solo se descarga el satélite.
- **Satélite más nítido:** z17 en toda Mallorca (≈1,3 GB el paquete).

## Abiertas en H3 (todas respondidas)

### Franja de notas en modo libre
- **Respondida 2026-11-01:** **C**: la barra «¿A dónde?» se oculta mientras hay notas y aparece al tocar el mapa.
- **Contexto:** en guiado la franja va bajo el banner de maniobra; en libre no hay banner y va bajo la barra «¿A dónde?» (captura `docs/capturas/h3/05-franja-notas-libre.png`).
- **Opciones:** A) bajo la barra (como ahora); B) encima de la barra, arriba del todo; C) ocultar la barra mientras hay notas y mostrarla al tocar el mapa.
- **Recomendación:** A; la barra es pequeña y la franja queda a la misma altura que en guiado.

### Distancia hasta la nota en la franja
- **Respondida 2026-11-01:** **B**: la tarjeta grande muestra la distancia desde el coche hasta la nota.
- **Contexto:** la franja enseña «DERECHA 3 LARGA · 50» (50 = distancia a la siguiente nota, como la cantaría el copiloto) y resalta la nota cuando toca leerla; la distancia desde el coche hasta la nota solo la dice TalkBack.
- **Opciones:** A) no mostrarla (como un roadbook); B) mostrarla pequeña en la primera nota («en 120 m»).
- **Recomendación:** A, para no mezclar dos distancias en la misma tarjeta.

### Vocabulario: «compresión» y grado uno simplificado
- **Respondida 2026-11-01:** **A**: añadir «compresión» y «muy cerrada».
- **Contexto:** la revisión de copiloto propone avisar de las vaguadas fuertes como «compresión» (hoy no se dicen) y, en notas simplificadas, decir «muy cerrada» para el grado uno (hoy uno y dos son «cerrada»).
- **Opciones:** A) añadir las dos; B) solo «compresión»; C) solo «muy cerrada»; D) ninguna por ahora (se revisa con las transcripciones de H11).
- **Recomendación:** A.

### Notas en un tramo urbano
- **Respondida 2026-11-01:** **B**: con límite ≤ 30 km/h no se cantan curvas, solo maniobras y avisos.
- **Contexto:** en los primeros km de Sóller la Ma-10 cruza calles; tras filtrar, quedan cruces y stops solo cuando son de tu vía o la ruta gira. Las notas de curvas se siguen cantando a cualquier velocidad.
- **Opciones:** A) igual en ciudad que en carretera; B) no cantar curvas con límite ≤ 30 km/h (calles), solo maniobras y avisos.
- **Recomendación:** B, para no saturar en pueblos.

## Respondidas al empezar H3 (2026-10-31, en el chat)
- **Notas en texto (H3):** franja bajo el banner de maniobra con las 2–3 notas siguientes en estilo roadbook WRC (la primera grande). Alternativas: nota grande en lugar del banner, columna lateral.
- **Modo libre:** sí hay notas, prediciendo la vía (mismo ref o la más recta); más allá de un cruce dudoso no se canta. Alternativa: solo con destino.
- **Calibración:** perfil global con los recorridos grabados ya en H3 (sin datos, el límite de la vía); el perfil por tramo en H6.
- **Ajustes en H3:** anticipación (5 niveles) y notas simplificadas ya en H3; se pulen en H10.
- **Muerte del proceso:** al reabrir el mapa, botón «Seguir a <destino>» con el mismo destino y perfil (no arranca solo en segundo plano).
- **H11 sin material de voz:** saltar a H12 y dejar H11 pendiente.
- **Cierre de cada hito:** parar solo para confirmar push + versión menor nueva (H3 → 0.3…) y presentar dudas; después seguir con el siguiente hito.

## Abiertas en H2

### Arranque del modo libre (sin destino)
- **Respondida 2026-10-31:** **B**: arranca solo al abrir el mapa y se para al salir.
- **Contexto:** el modo libre arranca el servicio en primer plano (notificación fija) y graba el recorrido. «Conducir» abre el mapa.
- **Opciones:** A) un botón con icono junto a la barra «¿A dónde?» lo arranca y «Terminar» lo para; B) arranca solo al abrir el mapa con permiso de ubicación y se para al salir; C) arranca solo al superar ~15 km/h.
- **Recomendación:** A (sigo con A mientras no respondas): no deja la notificación ni graba sin que lo pidas.

### Enlaces cortos de Google Maps (`maps.app.goo.gl`)
- **Respondida 2026-10-31:** **A**: con red se resuelve la redirección; sin red, aviso.
- **Contexto:** no llevan coordenadas; hay que seguir la redirección por internet. La app es offline por defecto.
- **Opciones:** A) con red se resuelve la redirección (una petición a Google) y sin red se avisa; B) nunca se resuelven: se pide pegar el enlace completo o las coordenadas.
- **Recomendación:** B en H2 (sin peticiones a terceros); A más adelante si lo usas a menudo. Sigo con B.

### Colores de las placas Ma-
- **Respondida 2026-10-31:** **A**, por número y no por tipo de vía: Ma- de 1-2 cifras naranja (también las autovías Ma-19, Ma-13…), el resto de Ma- amarillo; también en el panel bajo la velocidad.
- **Contexto:** las fuentes se contradicen: unas dan las Ma- de dos cifras (Ma-10, Ma-13…) en naranja y las de cuatro (Ma-2141) en amarillo; algunos dibujos de Commons lo dan al revés. Ver [carteleria.md](docs/investigacion/carteleria.md).
- **Opciones:** A) dos cifras naranja, cuatro amarillo; B) al revés; C) mándame una foto de una placa de cada.
- **Recomendación:** A (sigo con A mientras no respondas).

### Relieve en el paquete base
- **Respondida 2026-10-31:** **A**: en el paquete base.
- **Contexto:** el relieve y las curvas de nivel suman unos 30–80 MB (estimado) sobre los ~400 MB actuales.
- **Opciones:** A) en el paquete base; B) descarga opcional aparte en Mapas offline.
- **Recomendación:** A, por sencillez (sigo con A mientras no respondas).

## Respondidas en H1

### Acceso al mapa antes de H2
- **Respondida 2026-10-28:** A, Conducir abre el mapa.
- **Contexto:** en H1 hay mapa, posición, velocidad y límite, pero aún no navegación ni tramos (H2/H6). Hace falta una puerta de entrada provisional al mapa desde el menú de inicio.
- **Opciones:** A) «Conducir» abre el mapa en modo libre (lo que será el modo sin destino de H2); B) entrada aparte «Mapa» que desaparece en H10; C) el mapa como pantalla de inicio y el menú encima.
- **Recomendación:** A. Se sigue con A mientras no respondas (es reversible); «Mapas offline» y «Ajustes» también se activan.

### Primera descarga de mapas
- **Respondida 2026-10-28:** A, la inicia el usuario.
- **Contexto:** hoy la primera descarga (~400 MB) la inicia el usuario desde Mapas offline; las actualizaciones posteriores se comprueban solas al abrir la app y se bajan con WiFi.
- **Opciones:** A) primera descarga manual (como ahora); B) empezar sola con WiFi la primera vez que se abre la app.
- **Recomendación:** A: 400 MB es mucho para hacerlo sin preguntar, y la tarjeta del mapa ya lleva a Mapas offline.

### Orientación del mapa al conducir
- **Respondida 2026-10-28:** C, botón con rumbo arriba por defecto.
- **Contexto:** el seguimiento usa `TRACKING_GPS` de MapLibre, que gira el mapa con el rumbo (rumbo arriba). En H2 llega la navegación.
- **Opciones:** A) rumbo arriba (como un navegador); B) norte arriba; C) botón para alternar (por defecto rumbo arriba).
- **Recomendación:** C.

### Rótulo de la vía bajo la velocidad y aviso de datos móviles
- **Respondida 2026-10-28:** mantener el rótulo y confirmar con diálogo.
- **Contexto:** el panel muestra la referencia o el nombre de la vía («Ma-2141») bajo la velocidad (no estaba pedido). Al desactivar «Solo con WiFi» no se pide confirmación.
- **Opciones:** rótulo: mantener / quitar. Datos móviles: confirmar con un diálogo («puede gastar ~400 MB») / no confirmar.
- **Recomendación:** mantener el rótulo (ayuda a saber de qué vía es el límite) y confirmar con diálogo.

## Bloquean H1–H2

### Alojamiento de los datos de Mallorca
- **Respondida 2026-10-28:** repo público `rally-copilot-data` con GitHub Actions mensual. Actualización: aviso + descarga con WiFi.
- **Contexto:** sin backend propio, la app necesita descargar teselas vectoriales, grafo de rutas (Valhalla), elevación y radares (decenas o centenas de MB). Hay que generarlos en algún sitio y servirlos estáticos. Ver [datos-mallorca.md](docs/investigacion/datos-mallorca.md).
- **Opciones:** A) repo **público** `trombonet12/rally-copilot-data` con GitHub Actions mensual y Releases (gratis, sin límite de ancho de banda, < 2 GiB por archivo); B) Cloudflare R2 (gratis hasta 10 GB, requiere cuenta y token); C) generar todo en el móvil desde fuentes públicas (lento, frágil y pesado).
- **Recomendación:** A. Solo contiene datos abiertos (OSM, IGN, DGT); el código de la app sigue en su repo. Actualización mensual automática + disparo manual.
- **Sub-preguntas:** ¿la app actualiza los datos sola cuando hay versión nueva (con WiFi) o solo al pulsar «Actualizar»? Recomendación: aviso + descarga con WiFi.

### Fuente del satélite y tamaño
- **Respondida 2026-10-28:** base z0–16 empaquetada en el repo de datos; detalle z17–19 del IGN. Por defecto 2 GB y solo WiFi.
- **Contexto:** la base satélite z0–16 de Mallorca son ≈25 000 teselas y ≈450 MB (medido). Puede descargarla cada móvil directamente del IGN (WMTS PNOA) o descargarse empaquetada de nuestro repo de datos. Ver [mapas-y-teselas.md](docs/investigacion/mapas-y-teselas.md).
- **Opciones:** A) el móvil la descarga del IGN tesela a tesela (sin coste de alojamiento; ~25 000 peticiones; condiciones de descarga masiva por confirmar con el CNIG); B) empaquetada en PMTiles en el repo de datos (una descarga, más rápida; somos redistribuidores con atribución CC BY).
- **Recomendación:** B para la base z0–16 y A para los detalles z17–19 (corredor y zonas manuales).
- **Ajustes por defecto propuestos:** límite de espacio 2 GB; «solo WiFi» **activado**. ¿De acuerdo?

### Límite de velocidad cuando OSM no lo tiene
- **Respondida 2026-10-28:** B, **no mostrar nada** si OSM no tiene el dato.
- **Contexto:** OSM tiene `maxspeed` en el 95 % de autovías pero solo en el 34 % de terciarias y el 8 % de caminos sin clasificar de Mallorca.
- **Opciones:** A) mostrar el límite genérico por tipo de vía (RGC: 90 en convencional, 50 urbano…) marcado como «estimado»; B) no mostrar nada si no hay dato.
- **Recomendación:** A, con un estilo visual distinto (p. ej. borde discontinuo).

### Búsqueda de destino
- **Respondida 2026-10-28:** B, lugares, calles y POIs **+ coordenadas y enlaces** (OSM/Google Maps).
- **Contexto:** la búsqueda offline sale de OSM. Mallorca tiene buena cobertura de pueblos, calas, playas y puntos de interés, pero los números de portal son parciales.
- **Opciones:** A) lugares + calles + POIs (+ portales donde existan); B) además coordenadas y pegar enlaces de mapas.
- **Recomendación:** A en H2; B más adelante si hace falta.

### Tipo de ruta
- **Respondida 2026-10-28:** B, más rápida + opción «Sinuosa».
- **Contexto:** Valhalla puede calcular la más rápida o penalizar autovías y favorecer carreteras secundarias.
- **Opciones:** A) solo la más rápida; B) más rápida + «ruta sinuosa» que prefiere carreteras con curvas (muy en línea con el producto).
- **Recomendación:** B, con la sinuosa como opción explícita al elegir destino.

### Indicaciones de giro por voz
- **Respondida 2026-10-28:** B, estilo copiloto; texto de Valhalla solo de respaldo.
- **Contexto:** Valhalla genera las instrucciones en español («En 300 metros, gire a la derecha hacia Ma-10»). El copiloto habla con estilo de rally.
- **Opciones:** A) leer el texto de Valhalla tal cual; B) frases propias en estilo copiloto («cruce, derecha, Ma-10») generadas a partir de la maniobra.
- **Recomendación:** B (coherente con el personaje y con clips pregenerados); A como respaldo para maniobras raras.

### Grabación automática e inicio del servicio
- **Respondida 2026-10-28:** A, empieza al pulsar Conducir, con notificación fija.
- **Contexto:** Play solo permite el servicio de ubicación en primer plano si arranca por una acción del usuario, salvo que se pida ubicación en segundo plano (revisión estricta y justificación en vídeo).
- **Opciones:** A) el tramo y la grabación empiezan al pulsar Conducir/Empezar, con una notificación persistente mientras dura; B) detección automática de movimiento con la app cerrada (requiere `ACCESS_BACKGROUND_LOCATION`).
- **Recomendación:** A. «Grabación automática» = grabar siempre que se conduce desde la app, sin tener que pulsar «Grabar».

### Inicio y fin de tramo
- **Respondida 2026-10-28:** pulsar Terminar · llegar al destino · descartar tramos < 1 km. **Sin** cierre automático por parada.
- **Contexto:** el prompt dice que un tramo empieza al iniciar la navegación y termina al llegar o parar.
- **Pregunta:** ¿qué es «parar»? Opciones: A) pulsar Terminar; B) además, detenerse más de N minutos (p. ej. 3) y que el tramo se cierre solo; C) además, tramos cortos (< 1 km) se descartan.
- **Recomendación:** A + B (3 min, configurable) + C.

### Móvil de pruebas
- **Respondida 2026-10-28:** LineageOS **sin GMS**.
- **Contexto:** Trombito apunta a LineageOS sin Google Play Services; la ubicación se diseña sin GMS por si acaso.
- **Pregunta:** ¿qué móvil y ROM usarás con Rally Copilot? ¿Tiene GMS? (Solo afecta a cómo probamos; el diseño ya funciona sin GMS.)

## Bloquean H3–H4

### Escala de grados
- **Respondida 2026-10-28:** calibrar con **tu velocidad real** (límite de la vía hasta tener datos; perfil global + por tramo). Se cantan **todos los grados**, también el 6; horquilla sin grado.
- **Contexto:** los grados salen de la velocidad de paso por curva (`v = √(μ·g·R)`) y se calibran con la velocidad máxima de la vía. Tabla propuesta: 1 < 45 km/h · 2 45–65 · 3 65–85 · 4 85–110 · 5 110–140 · 6 > 140, y horquilla aparte (sin grado). Ver [notas-de-rally.md](docs/investigacion/notas-de-rally.md).
- **Preguntas:** ¿calibrar contra el límite de la vía (recomendado por defecto) o contra tu velocidad real (en modo reconocimiento)? ¿Cantar los grados 5–6 u omitirlos? ¿«Horquilla» sin grado?
- **Recomendación:** límite de la vía por defecto y recalibrado con el modo reconocimiento; cantar 5 pero omitir 6 salvo que la curva sea larga o haya cresta; horquilla sin grado.

### Glosario y estilo de lectura
- **Respondida 2026-10-28:** «derecha cuatro» (dirección-grado); distancia después; avisos de precaución **generosos**.
- **Contexto:** borrador de glosario en [notas-de-rally.md](docs/investigacion/notas-de-rally.md): «derecha cuatro larga», «izquierda dos cierra», «horquilla izquierda», «y», «cincuenta», «cuidado», «no cortes», «rasante», «cambio de rasante», «bache», «estrecha», «puente». Se refinará con las transcripciones de §5.2.
- **Preguntas:** ¿orden dirección-grado («derecha cuatro») o grado-dirección («cuatro derecha»)? ¿Distancias después de la nota («derecha cuatro, cincuenta») o antes? ¿Avisos de precaución automáticos solo en casos claros (curva que cierra tras cresta, cruces) o más generosos?
- **Recomendación:** dirección-grado; distancia después; precaución solo en casos claros. Revisarlo contigo cuando haya transcripciones reales.

### Voces sintéticas y tamaño del APK
- **Respondida 2026-10-28:** dos voces dentro, con clips + TTS para lo imprevisto.
- **Contexto:** dos voces masculinas Piper `es_ES` (davefx, sharvard) de ≈21–36 MB cada una + clips pregenerados (≈2–3 MB por voz). Ver [voz-tts-y-clonado.md](docs/investigacion/voz-tts-y-clonado.md).
- **Preguntas:** ¿tamaño máximo de APK/AAB aceptable? ¿Las dos voces dentro del APK o una dentro y otra descargable? ¿Solo clips (frases cerradas) o también TTS para frases imprevistas (nombres de carreteras, avisos de la DGT)?
- **Recomendación:** dos voces dentro (≈80 MB total), clips + TTS para lo imprevisto.

### Licencia de la app y espeak-ng
- **Respondida 2026-10-28:** A, publicar como **GPL-3.0** (`LICENSE` añadido; repo público).
- **Contexto:** Piper y sherpa-onnx usan espeak-ng (GPL-3.0) para pasar texto a fonemas. Distribuir la app con él puede obligar a publicarla como GPL-3.0 (lo hacen apps como SherpaTTS).
- **Opciones:** A) publicar Rally Copilot como GPL-3.0 (el código ya está en GitHub); B) evitar espeak: voces que no lo usan (p. ej. Supertonic, VERIFICAR) o solo clips pregenerados en el PC, sin TTS en el móvil; C) consultar a un jurista.
- **Recomendación:** decidirlo antes de H4. Si no te importa abrir el código, A es lo más simple; si no, B con clips + una voz sin espeak.

## Bloquean H5–H8

### Cobertura de incidencias en Mallorca
- **Respondida 2026-10-28:** zonas de radar móvil en pantalla **y por voz**; avisar también de incidencias cercanas fuera de ruta; **sin** botón de refresco manual.
- **Contexto:** el NAP de la DGT sí cubre Mallorca (18 incidencias hoy). Radares fijos: 13 oficiales + 79 en OSM. Móviles: solo tramos probables del PDF de la DGT (24 en Mallorca). De tramo: ninguno oficial hoy. Ver [incidencias-dgt.md](docs/investigacion/incidencias-dgt.md).
- **Preguntas:** ¿avisar de radares móviles como «zona de radar móvil probable»? ¿Qué incidencias se dicen por voz: solo las que están en tu ruta, o también retenciones cercanas? ¿Botón de refresco manual además del automático?
- **Recomendación:** zonas probables solo en pantalla (sin voz); por voz solo lo que está en la ruta o en la vía actual; sí al refresco manual.

### Reconocimiento de voz offline
- **Respondida 2026-10-28:** ambas: botón (pantalla o volante) y palabra de activación opcional.
- **Contexto:** la edición por voz y el modo reconocimiento (H8) necesitan entender órdenes sin conexión (sherpa-onnx ASR con gramática del glosario, como Trombito).
- **Pregunta:** ¿cómo se activa la escucha? A) botón grande en pantalla / botón del volante del coche (si lo hay por Bluetooth); B) palabra de activación («Copiloto…»).
- **Recomendación:** A en H8; B como mejora posterior (más batería y falsos positivos).

### Dirección visual
- **Respondida 2026-10-28:** seguir así.
- **Contexto:** H0 fija modo oscuro carbón, latón como color principal, rojo de la marca como acento y titulares en negrita cursiva (captura de la pantalla de inicio en el emulador). El HUD tendrá cronómetro, barra de progreso y delta verde/rojo.
- **Pregunta:** ¿te encaja esta dirección o tienes referencias concretas (juego WRC concreto, retransmisión de Red Bull/WRC+, etc.) que quieras imitar en H10?
- **Recomendación:** seguir así y pasarte capturas en cada hito con UI.

## Bloquean H11–H12

### Voz de Moya
- **Respondida 2026-10-28:** **solo material existente** (sin sesión de grabación).
- **Contexto:** la mejor calidad sale de una sesión de lectura de ~300 frases del glosario (20–60 min de audio limpio). Los vídeos onboard sirven sobre todo para el vocabulario.
- **Preguntas:** ¿es posible una sesión de grabación con Luis Moya? ¿La autorización escrita cubre síntesis de su voz, distribución en Play y duración indefinida?
- **Recomendación:** pedir sesión de estudio y autorización escrita con esos tres puntos antes de H11.

### Play Console
- **Respondida 2026-10-28:** **más adelante**. Hoy se distribuye solo por GitHub Release + Obtainium; keystore nueva y propia de Rally Copilot.
- **Pregunta:** ¿usamos la misma cuenta de desarrollador que Sous Chef? ¿Quieres probadores en la prueba cerrada (hacen falta 12 durante 14 días para producción) o te basta con la interna?
- **Recomendación:** misma cuenta; interna para ti y cerrada solo si piensas publicar en producción.

### Feedback de la v1.0 (respondidas 2026-11-02 y 2026-11-03)
- **Salida del crono:** automática por defecto, con un ajuste para cambiarla a manual. La salida manual es una cuenta atrás WRC.
- **Ajustes:** rejilla y vista previa fija.
- **Pantallas a rehacer a fondo:** Ajustes, Mapa conduciendo, Inicio y Mis tramos/Detalle/Perfil.
- **Estilo y panel del mapa:** estilo WRC premium sin fondos rojos de pegote, y panel del mapa flotante translúcido.
- **Escala de curvas:** por grados, con escuadra y horquilla (detalle en ROADMAP H13). El resto del feedback está en ROADMAP H14.
- **H14 (respondidas 2026-11-03):**
  - **Organización:** tres sub-hitos (a: bugs, b: funciones, c: rediseño).
  - **Autovía:** sin cruces; con ruta, solo la salida que se toma.
  - **Radares:** aviso a unos 15 s y a 100 m; también los de sentido contrario; velocidad de paso en el bocadillo.
  - **Colores:** ruta roja y estela gris.
- **H14 (respondidas 2026-11-06):**
  - **Mapa conduciendo:** distribución tipo Google Maps con estética WRC.
    - Arriba: maniobra y, debajo, un carrete de notas.
    - Píldora de velocidad abajo a la izquierda.
    - Botones: tres fijos en marcha; el resto aparece al tocar.
    - Hoja inferior: en libre, crono y carretera; con ruta, minutos, km y hora.
  - **Voz:** se añaden todas las órdenes nuevas (preguntas de ruta, control del copiloto, navegación, mapa y crono). La palabra «Copiloto» va activada por defecto.
  - **Tutorial:** bienvenida, pistas en contexto y Ayuda.
  - **Orden de trabajo:** bugs → funciones → interfaz → voz → tutorial.
  - **Cierre:** una sola revisión final en el emulador con los datos de Joan, y después push y release.
  - **Curvas:** casi todo lo que mueva el volante se canta.
  - **Puentes:** una vía que pasa por encima o por debajo no cuenta como cruce ni como vía actual.
- **Revisión UX de H14c (2026-11-06; las decidió el agente y Joan las confirmó el 2026-11-07):**
  - La tarjeta de maniobra queda solo en negro y se retira la variante roja, por «los fondos rojos son un pegote».
  - «Silenciar» alterna entre silencio y el modo anterior.
  - La ruta sigue roja, como eligió Joan.
  - La pérdida de GPS se avisa en pantalla y una vez por voz.
  - Ajustes pasa a subpantallas con vista previa fija.
- **Tras usar la v1.6.0 (respondidas 2026-11-23):**
  - **Cruces desactivados:** el giro de la ruta guiada se sigue anunciando, pero sin la palabra «cruce» («a quinientos, derecha, Ma-10»).
  - **Incidencias:** al tocarlas sale el mismo bocadillo que al acercarse, con el detalle de la DGT (km, sentido, carriles, límite y fechas).
  - **Tramos en la ruta:** línea resaltada con bandera de salida y de meta, y «Fin de tramo en X m» en el HUD.
  - **Opciones de ruta:** forzar al menos dos rutas distintas (más margen y el perfil más sinuoso); los chips repetidos se ocultan.
  - **Resumen al cerrar:** pantalla de viaje (km, tiempo, media, llegada real frente a prevista, tramos con delta, mapa por velocidad y vías frente a la media histórica), que se puede reabrir desde el historial.
  - **Ajustes:** lista de categorías reagrupadas en una sola columna; cada una abre su subpantalla con vista previa.
  - **Mis tramos y perfil:** Fable audita y propone; Joan elige antes de implementar.
  - **Notas en el mapa (sin pregunta):** número de la curva en el ápice y mini icono en las advertencias, solo las próximas.
  - **Hoja de conducción (sin pregunta):** la lupa abre la búsqueda con el teclado; la hoja no aparenta deslizarse si no se despliega.
  - **Mis tramos y Perfil (auditoría de Fable, `docs/auditoria/2026-11c-perfil.md`):** las tres propuestas: A (tablero de conclusiones), B (carreteras como protagonistas, con ficha por carretera) y C (temporada con hitos, carné y vitrina de récords). Además, toda la limpieza:
    - fusionar Carreteras y Mis carreteras;
    - quitar «Repetidos» y el historial duplicado;
    - récord solo si mejora un tiempo anterior, y media en marcha;
    - vocabulario único (viaje, tramo, pasada).

    Velocidad por grado de curva en el tablero. Tramos sin destino: el pueblo más cercano a la meta y, si no hay, el rumbo.
  - **Menú y pantallas (auditoría de Fable, `docs/auditoria/2026-11d-pantallas.md`):**
    - Inicio: «Última salida» pulsable, con «Repetir último tramo». Cuando exista el tablero, una tarjeta de temporada.
    - Bisel en lo protagonista: CONDUCIR, tarjetas de dato y cabeceras.
    - Trombito con poses nuevas (saludando, bandera, dormido), enseñadas renderizadas antes de usarlas. Nunca en el mapa en marcha.
    - Hoja del copiloto en dos pestañas de icono («Qué canta» / «Cómo suena»).
    - Antes de «Reconocer», una hoja que explica las dos pasadas.
    - Los 3 últimos destinos como chips.
    - «?» de ayuda de notas en la hoja del copiloto y en el editor.
    - Las tarjetas sobre el mapa, todas carbón siempre.
- **Plan de lo que queda (respondidas 2026-11-23):**
  - Urgente, parche v1.7.2: todo lo del mapa se puede tocar y explica qué es (radares fijos y de tramo, incidencias, notas, banderas); con la 1.7.1 tocar una incidencia sigue sin mostrar nada.
  - Orden H29b → H30 → H31 → H32, todo en una sola v1.8.0.
  - Los fallos de la auditoría van repartidos por hitos.
  - H11 y H12 siguen pospuestos.
  - Carrete: solo la distancia que falta, en grande.
  - Llegada del resumen frente a la estimación mostrada al salir.
  - Máxima en el resumen y en el análisis, no en el perfil.
  - Nivel de piloto con barra; tarjeta del mes compartible sin mapa.
  - Botón para bajar el relieve con datos móviles.
  - Colores de los números de curva: decidir tras el coche.
  - «DGT hace X min» en el bocadillo.
  - Entrada «Mis carreteras».

## Respondidas y cerradas (2026-12-18)
Las cuatro que seguían abiertas tras la v2.0 y la v2.2 ya se resolvieron (ver [ROADMAP.md](ROADMAP.md) y [docs/DECISIONES.md](docs/DECISIONES.md)).
- ~~**Play · Seguridad de los datos y UGC**~~ — resuelto el 2026-12-03: Joan actualizó Play Console y la 2.0.1 (versionCode 528) se promocionó a la alpha; `PLAY_PISTA_CERRADA=alpha` de nuevo.
- ~~**Grupos · ¿expulsar o bloquear miembros?**~~ — resuelta en la v2.2 (ROADMAP § v2.2): **bloquear** a un miembro (se ocultan sus tiempos y su posición solo en tu móvil) y **regenerar la invitación**.
- ~~**Rutas entre comunidades**~~ — resuelta en la v2.5 (ROADMAP § v2.5, DECISIONES § v2.5): Valhalla encadena las regiones y busca el cruce con el paquete base.
- ~~**Ruta a casa por otro camino del habitual**~~ — resuelta en la v2.3 (DECISIONES § v2.3): «Tu camino», opción (a), con ≥ 3 viajes al mismo destino por el mismo camino.
- ~~**Avisos seguidos: ¿100 m o más?**~~ — resuelta en la v2.3 (DECISIONES § v2.3): se agrupan hasta **250 m** (Joan, a la vista de los datos) y hay enfriamiento de 15 s del mismo aviso suelto.

## Decidido para la v2.6 (2026-12-18)
- **Paso de peatones también en el cuaderno impreso:** sí, el aviso de paso de peatones sale en la hoja de conducción impresa (ROADMAP § v2.6).
