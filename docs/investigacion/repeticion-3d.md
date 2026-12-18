# Repetición 3D de un viaje en vídeo

> Propósito: diseñar la experiencia y elegir la arquitectura para generar en el móvil un vídeo 3D compartible de un viaje ya hecho (cámara de helicóptero, satélite con relieve real y rótulos de rally) · Audiencia: agente principal y usuario · Actualizado: 2026-12-11 · Relacionado: docs/DECISIONES.md § Mapas, § Cartelería y relieve (H2), ROADMAP.md § H48+ (propuesto), [relieve.md](relieve.md), [mapas-y-teselas.md](mapas-y-teselas.md), [espana.md](espana.md)

Diseño y viabilidad. **Nada de esto está implementado ni probado en un dispositivo**: los tiempos de render, tamaños y
comportamientos marcados con `VERIFICAR` son estimaciones que el primer hito debe medir.

## Resumen
- **Vía recomendada: render propio con OpenGL ES 3.0** (sin Filament ni WebView), dibujando directamente en la superficie
  de entrada de `MediaCodec` y multiplexando con `MediaMuxer`. Cero dependencias nuevas, cero MB de APK por librerías,
  determinista por construcción, funciona en segundo plano sin ventana y da control total del aspecto «videojuego».
- **Los datos ya existen.** El relieve Terrarium del MDT05 (z7–13, teselas de 512 px, 7,4 m/px, alturas a 0,25 m) está
  publicado para Mallorca y las 19 comunidades; el satélite PNOA (CC BY 4.0) está en z16/z17 para Mallorca y bajo demanda
  hasta z19. No hace falta tocar el pipeline de datos para la primera versión.
- **La coreografía de cámara es lo que hace bueno el vídeo** y es Kotlin puro en `:motor` (TDD): reparto del tiempo,
  planos, anticipación y altura según el relieve se calculan fuera de línea, con dos pasadas, antes de pintar nada.
- **Esfuerzo:** 4 hitos (H48–H51). El primer vídeo compartible sale al cerrar el tercero; el cuarto es pulido y España.
- **Dudas de producto:** 9, al final (§ 5). Las que más condicionan: enseñar o no la velocidad real, los créditos de
  datos en el vídeo y las zonas privadas.

## Contexto
Qué hay ya en la app y en los datos. Comprobado en el código y en la release `datos-2026.12.09-28` (2026-12-11).

| Dato | Dónde | Qué aporta al vídeo | Hueco |
|---|---|---|---|
| Puntos del viaje | `recorrido_punto` (lat, lon, `tiempoMs`, `velocidadMs`), `recorrido` | Trayectoria, reloj y velocidad | **No guarda altitud**: sale del DEM |
| Tramos y pasadas | `pasada`, `pasada_sector`, `pasada_seccion` (curva distancia-tiempo en `marcas`, `puntosDesdeMs..puntosHastaMs`), `subtramo` (`tiempoMs`, `mejorMs`) | Crono del tramo, delta en vivo contra el récord, parciales de sector | La pasada récord anterior hay que leerla tal como estaba antes del viaje |
| Resumen | `motor/analisis/ResumenViaje.kt` (`TramoHecho`, máxima sostenida, vías recorridas) | Tarjeta final y rótulos | — |
| Fuerzas G | `estilo_recorrido.rosaG` y `picosG` (hasta 5 picos con tipo, g, segundo y posición; Room v30) | Momentos destacados y rótulo de G | Viajes anteriores a la v30 no tienen picos |
| Notas | `motor/notas` (`GeneradorNotas`, `DetectorCurvas`) + `edicion_nota` | Nota de la curva destacada | Se regeneran sobre la geometría del viaje |
| Altura de vías | `vias-notas` (perfil `P` cada 5 m, puentes y túneles interpolados), `motor/notas/AlturasRuta.kt` | Altura de la calzada en puentes y túneles | Solo donde hay vía casada |
| Relieve | `relieve-<región>.pmtiles`: Terrarium PNG, 512 px, z7–13, 0,25 m; complemento bajo demanda | Malla 3D | La app **no tiene lector de PMTiles propio** (los lee MapLibre) |
| Satélite | `pnoa-mallorca-z16.pmtiles`, `pnoa-mallorca-z17.pmtiles`, `satelite-detalle.mbtiles` (z18–19, `AlmacenDetalle`), descargador con lista blanca `tms-pnoa-ma.idee.es` | Textura del terreno | Fuera de Mallorca no hay paquete de satélite |
| Trabajo largo | WorkManager en primer plano (`dataSync`) con notificación, `FileProvider` y «Compartir» | Generación en segundo plano y envío | Tipo de servicio nuevo (ver § 2.4) |
| Vídeo de PC | `video/` (Remotion) y `scripts/video/` | Paleta, guion visual y música CC0 de referencia | No sirve en el móvil |

Restricción de partida (búsqueda previa del 2026-12-11): MapLibre Native Android no tiene terreno 3D en ninguna versión
publicada (issue #252; rama `feature/terrain-3d` sin publicar, con fallos abiertos en Android). El boletín de MapLibre de
marzo de 2026 reconoce que una versión de producción «necesita ingeniería gráfica significativa».

## 1. Experiencia

### 1.1 Dónde vive
«Mis carreteras» > Viajes > resumen de un viaje > botón **Repetición** (icono de claqueta). Pantalla propia con: vista previa
en vivo a baja resolución (el mismo motor, 540 px), y los ajustes mínimos con efecto inmediato en la vista previa (regla de
MEMORIA: los ajustes enseñan en vivo lo que cambian): formato, duración, música, qué cifras salen y zonas privadas.
«Generar» lanza el trabajo en segundo plano; la notificación avisa al acabar y abre «Compartir». Los vídeos generados se
quedan en una lista dentro del viaje (ver, compartir, borrar).

### 1.2 Guion de referencia
Viaje de ejemplo: 36 km de carretera de montaña, 48 min reales, con un tramo cronometrado de 7 km, un pico de G en una
horquilla, la punta de velocidad en una recta y una cota máxima de 620 m. Vídeo de **50 s a 30 fps** (1 500 fotogramas).
«×N» es cuántas veces más rápido que la realidad avanza el coche en ese plano.

| s | Plano | Cámara | Rótulos y sonido |
|---|---|---|---|
| 0,0–3,0 | **Despegue** | Cenital bajo (150 m) sobre el punto de salida ya recortado por privacidad; sube e inclina hasta persecución (600 m, 30°) con salida suave | Fundido desde negro. Semáforo de salida (las luces de H33) que se apaga con el golpe de la música. Placa de título: «ETAPA · <carretera o destino>», distancia y duración |
| 3,0–9,0 | **Enlace** (×120) | Persecución alta: detrás del coche, mirando por delante de él; la línea se va pintando | Reloj del viaje acelerado, cuentakilómetros, velocidad real, placa de carretera al cambiar de vía. El perfil de altitud empieza a rellenarse abajo |
| 9,0–13,0 | **Plano general** | Se aleja a 2,5 km y sube: se ve la sierra y la ruta que queda, atenuada | Nombre del puerto o municipio y su cota. Sin cifras grandes: respira |
| 13,0–15,0 | **Entrada al tramo** | Baja y se acerca; el tiempo se frena a ×25 | Arco de salida en 3D. Placa «TRAMO 1 · <nombre> · 7,2 km». El crono se pone a 0:00.0 con un pitido |
| 15,0–21,0 | **Tramo** (×25) | Persecución baja y cercana (300 m, 22°), con ligero alabeo hacia la curva | Crono del tramo, **delta en vivo** contra el récord (verde o rojo), nota de pacenote de las curvas clave («I3 cierra»), parcial de sector con color (morado = mejor sector, verde = mejora, amarillo = peor) |
| 21,0–26,0 | **Órbita 1: horquilla con pico de G** (×6) | Órbita de 150° a 220 m y 20°, por el lado del valle; teleobjetivo | Baliza de luz en el punto. Placa «D1 HORQUILLA · 0,62 g · 38 km/h». Pulso de la rosa G |
| 26,0–30,0 | **Cenital de las eses** | Sube a 70° sobre el encadenado; la línea coloreada por velocidad dibuja la «serpiente» | Leyenda de color de velocidad. Notas encadenadas en pequeño |
| 30,0–34,0 | **Travelling lateral: punta de velocidad** (×10) | A la altura de la carretera, a 250 m y 12°, paralelo al coche | Cifra grande que sube hasta «97 km/h · VELOCIDAD MÁX». Baliza con la cifra clavada en el punto |
| 34,0–37,0 | **Meta del tramo** | Arco de meta; congelado de 0,5 s | «6:42.3 · −3,1 s» y sello **RÉCORD** si lo fue. Golpe de sonido |
| 37,0–41,0 | **Cota máxima** | Órbita corta de 90° en el collado, con el mar o el valle al fondo | «COTA MÁX 620 m · +540 m acumulados». El perfil de altitud resalta la cima |
| 41,0–45,0 | **Enlace final** (×150) | Persecución alta, bajando | Reloj y km; la música prepara el final |
| 45,0–48,0 | **Llegada** | Espiral ascendente de 270° alrededor del punto final recortado; la línea entera brilla | Bandera a cuadros. «LLEGADA» |
| 48,0–50,0 | **Tarjeta final** | Cenital de toda la ruta | Distancia, tiempo, media en marcha, desnivel, tramos y mejor delta, medallas del viaje. Logo de Trombito y «Rally Copilot». Créditos de datos en una línea (§ 1.7) |

Reglas del guion (lo genera un algoritmo, no una plantilla fija; § 2.5):
- Un momento destacado cada 8–10 s como mucho; nunca dos órbitas seguidas; siempre un plano abierto entre dos cerrados.
- Si el viaje no tiene tramo cronometrado, su bloque lo ocupan la curva más cerrada, la punta de velocidad y la cota máxima.
- Si no hay picos de G (viajes anteriores a la v30), se usan las curvas de grado 1–2 con mayor velocidad de paso.
- Los cortes y el inicio de cada órbita caen en un golpe de la música (rejilla de compases de la pista).

### 1.3 Rótulos WRC
Misma tipografía, colores y placas inclinadas que la cartelería de la app (`ui/theme/Wrc.kt`, variante B de maniobras). Se
dibujan nítidos en 2D encima del 3D, no dentro de la escena.

| Rótulo | Contenido | Posición 9:16 | Posición 16:9 |
|---|---|---|---|
| Crono | Reloj del viaje; dentro de un tramo, crono del tramo con décimas | Arriba izquierda | Arriba izquierda |
| Delta | ± s contra el récord previo, interpolado de las curvas `marcas`; solo dentro de tramos con pasada previa | Bajo el crono | Bajo el crono |
| Tramo y sector | Nombre, parcial y color del sector | Arriba derecha | Arriba derecha |
| Velocidad | Cifra grande en km/h + barra; opcional (§ 5, duda 1) | Abajo izquierda, sobre el perfil | Abajo izquierda |
| Nota | Placa de pacenote de la curva destacada, igual que en conducción | Tercio inferior, centrada | Abajo centro |
| Altitud | Perfil completo distancia-altura que se rellena, cursor, cota actual y pendiente; bandas rojas donde hubo tramo | Franja inferior | Franja inferior, a la derecha |
| Marcas de velocidad | Línea coloreada con `PaletaVelocidad`; balizas en las 3 puntas («97 km/h») y en los picos de G | En la escena, con la etiqueta en 2D | Igual |
| Marca de agua | Trombito + «Rally Copilot», 70 % de opacidad | Abajo derecha | Abajo derecha |

Zona segura en vertical: nada importante en el 14 % superior ni en el 22 % inferior (ahí pintan su interfaz Instagram,
TikTok y WhatsApp). La geometría de los rótulos es una función pura (formato → rectángulos) para poder probarla en JVM.

### 1.4 Formato y duración
- **Vertical 9:16, 1080 × 1920, 30 fps, H.264 a 8 Mb/s** como formato principal (≈ 50 MB por 50 s). Horizontal 16:9
  (1920 × 1080) como segunda opción: misma coreografía, otro encuadre y otra disposición de rótulos; es otro render.
- Opción «ligero» 720 × 1280 a 4 Mb/s (≈ 25 MB) para mensajería.
- Duración automática: `clamp(20 + 0,8 × km, 30, 60)` segundos (36 km → 49 s), con atajos Corto (30), Normal y Largo (60).
- El MP4 no lleva metadatos de ubicación; el nombre del archivo no lleva el lugar.

### 1.5 Música y sonido
- **Solo CC0** (dominio público), empaquetada en el APK: 2–3 pistas montadas a 30, 45 y 60 s con el fundido final ya
  hecho, en AAC (≈ 1 MB cada montaje). Precedente: la pista del vídeo promocional (`video/public/musica/LICENCIA.md`,
  OpenGameArt, CC0). Cada pista lleva su ficha de licencia y su rejilla de compases.
- Descartadas: CC BY (obligaría a citar al autor en cada vídeo), bibliotecas tipo Pixabay (su licencia no es CC0 y limita
  la redistribución de la pista) y cualquier música comercial.
- Opción **sin música**: muchas redes dejan poner encima su propio audio.
- Efectos (pitido de salida, golpe de meta, barrido en las órbitas): los de la app o CC0.
- Con montajes ya cerrados, el audio se copia al MP4 sin recodificar (`MediaExtractor` → `MediaMuxer`). Mezclar la voz
  del copiloto cantando la nota de la curva destacada es posible (PCM del TTS + música → AAC), pero es trabajo aparte: H51.

### 1.6 Privacidad
Un vídeo sobre satélite enseña la casa, no solo la traza. Por eso el recorte afecta a la línea **y a la cámara**.
- **Recorte por defecto** de los primeros y últimos 500 m de todo vídeo (ajustable 0–2 km), sin configurar nada.
- **Zonas privadas** (Ajustes > Privacidad): puntos con radio de 200–1 000 m, guardados solo en el móvil. Todo punto del
  viaje dentro de una zona desaparece del vídeo, también a mitad de ruta.
- El centro de cada zona se desplaza una vez con un vector aleatorio fijo y secreto, y el corte se alarga hasta el
  siguiente cruce: así varios vídeos con salidas distintas no permiten triangular el centro (el fallo clásico de los
  círculos de privacidad).
- La cámara nunca encuadra una zona privada desde cerca: el despegue y la llegada ocurren en el punto de corte y miran
  hacia la ruta; los planos generales (≥ 2 km) sí pueden abarcarla porque ahí una casa no se distingue.
- El reloj del vídeo empieza en 0 en el punto de corte, sin hora ni fecha salvo que se pidan.
- La pantalla de la repetición enseña en el mapa qué trozo se oculta antes de generar.
- Nada sale del móvil hasta que el usuario comparte. La única red es la descarga de teselas del IGN (§ 3.3), que ya
  describe `docs/privacidad.md`; habrá que añadir a la política la función y las zonas privadas.

### 1.7 Atribuciones
- PNOA y MDT05 son CC BY 4.0: piden citar la fuente («PNOA CC-BY 4.0 scne.es», «MDT05 CC-BY 4.0 scne.es»). Las notas y los
  nombres de vía derivan de OSM (ODbL): «© OpenStreetMap».
- La decisión vigente (2026-10-28) quita las atribuciones del mapa y las deja en Ajustes > Acerca de. Un vídeo compartido
  es distinto: sale de la app y se difunde sin su pantalla «Acerca de». **Recomendación: una línea pequeña en la tarjeta
  final** («Ortofoto PNOA y MDT05 CC BY 4.0 scne.es · © OpenStreetMap»), no sobre el vuelo. Es decisión de producto (§ 5).

## Alternativas
Las tres vías para el render 3D en el móvil (parte 2 del encargo: arquitectura).

| Criterio | A. WebView + MapLibre GL JS con terreno | B. Render propio (OpenGL ES 3.0; variante con Filament) | C. Esperar al terreno de MapLibre Native |
|---|---|---|---|
| Calidad visual | Buena y conocida: terreno, cielo y niebla. Límites: las líneas se «planchan» sobre la textura del terreno (borrosas en rasante), los marcadores HTML no salen en el lienzo, poco control de luz y atmósfera | **La más alta a medida**: cinta de ruta en 3D con brillo, balizas, niebla por altura, mar propio, MSAA y filtrado anisótropo elegidos por nosotros. Exige afinar a ojo | La del estilo actual más terreno; sin cielo propio |
| Esfuerzo | 3 hitos: el 3D viene hecho; el trabajo es la fontanería (servir PMTiles a la página, captura fotograma a fotograma, rótulos en JS o lectura del lienzo) y mantener un trozo de la app en JavaScript | 4 hitos: mini motor de terreno (≈ 3 000–4 000 líneas de Kotlin y GLSL). Al ser fuera de línea no necesita carga asíncrona ni optimización fina | Desconocido; hoy no se puede empezar |
| Tamaño del APK | ≈ +1 MB (GL JS + pmtiles.js en `assets`) | **+0 MB** con OpenGL ES (API del sistema). Con Filament 1.81.2: AAR de 5,3 MB con las 4 ABI (≈ 1,5–2 MB para arm64, `VERIFICAR`) más el compilador de materiales `matc` en el build | 0 |
| Rendimiento (Poco F3, Adreno 650) | Estimado 3–10 min por vídeo de 50 s: espera a teselas por fotograma y paso JS ↔ nativo | Estimado 1–4 min: dibuja directo en la superficie del codificador, sin leer píxeles | — |
| Offline | Sí, interceptando peticiones (`shouldInterceptRequest` con rangos) | Sí, lectura directa de PMTiles y MBTiles | Sí |
| Determinismo | Posible (`setNow()` desde GL JS 5.11, `redraw()` síncrono), pero depende del bucle de la página | **Por construcción**: fotograma n = función de n; marca de tiempo fijada con `eglPresentationTimeANDROID` | — |
| Segundo plano | **Dudoso**: un WebView sin ventana no tiene documentado `requestAnimationFrame` ni el ritmo de temporizadores; depende de la versión del WebView del sistema | Natural: un contexto EGL no necesita ventana ni Activity | — |
| Pruebas | El 3D se puede afinar en Chrome de PC (ventaja real); en el móvil, solo instrumentadas | Lógica (cámara, selección de teselas, rótulos) en JVM; imagen de referencia en el emulador | — |
| Riesgo | Medio-alto hasta hacer un spike del WebView sin ventana | Medio: fallos gráficos clásicos (grietas entre teselas, precisión, rarezas del codificador), todos conocidos y depurables | Alto: sin fecha |
| Dependencias nuevas | `maplibre-gl` (BSD-3), `pmtiles` (BSD-3), probablemente `androidx.webkit` | **Ninguna** (Filament, Apache-2.0, si se eligiera esa variante) | Subir MapLibre |

Notas sobre A: el complemento `maplibre-gl-video-export` (BSD-3) demuestra el patrón en escritorio (control del tiempo,
WebCodecs o codificadores WASM), pero no tiene versiones publicadas ni menciona móvil o WebView. Sobre C: aunque el terreno
llegara, renderizar 1 500 fotogramas con `MapSnapshotter` sería lento y seguiría sin cielo ni cinta 3D.

## Recomendación
**Vía B con OpenGL ES 3.0, sin Filament.**
1. **El render fuera de línea simplifica el motor.** Lo difícil de un motor de mapas es el tiempo real (carga asíncrona,
   caché, 60 fps). Aquí cada fotograma puede cargar sus teselas de forma síncrona y tardar lo que haga falta: quedan una
   malla, dos texturas y cuatro shaders.
2. **Encaja con el codificador sin copias.** `MediaCodec.createInputSurface()` + EGL es el patrón estándar de Android
   (Grafika): se dibuja y se codifica en la GPU, sin `readPixels` ni cruzar a JavaScript.
3. **Segundo plano sin trampas.** No depende de una ventana ni del WebView del sistema, que cambia con cada actualización.
4. **Cero dependencias y cero MB.** Coherente con «no añadir dependencias» y con un APK que ya carga onnxruntime, Valhalla y
   MapLibre. Filament aportaría PBR y sombras que una ortofoto (que ya trae sus sombras) no aprovecha, a cambio de una
   librería, su cadena de materiales y una versión con menos de dos semanas.
5. **El aspecto es el producto.** Estética de videojuego WRC: la cinta de la ruta con brillo, las balizas y la atmósfera
   se diseñan, no se heredan de un estilo de mapa.
6. **Todo el conocimiento se queda en Kotlin**, con la lógica crítica en `:motor` y TDD.

Lo que se pierde frente a A: un hito más y la comodidad de afinar en el navegador. Se compensa con una herramienta de
desarrollo opcional (§ 2.6). **Plan B si el spike de H48 falla** (codificador o GLES inestables en el dispositivo): vía A
con la pantalla encendida y la app en primer plano; el motor de cámara de `:motor` se reutiliza entero.

## 2. Arquitectura recomendada

### 2.3 Tubería de render

```mermaid
flowchart LR
  R[Room: puntos, pasadas, picos G] --> G[motor/repeticion: guion]
  D[DEM en CPU] --> G
  G -->|fotogramas: camara + rotulos| B[Bucle de render]
  T[Teselas: PMTiles y MBTiles] --> B
  B --> E[Escena GLES 3.0: terreno, mar, cielo, cinta, balizas]
  B --> H[Rotulos: Canvas a textura]
  E --> S[Superficie de MediaCodec H.264]
  H --> S
  S --> M[MediaMuxer MP4]
  A[Musica AAC ya montada] --> M
  M --> F[Archivo + notificacion + Compartir]
```

- **Guion (JVM puro).** De los datos del viaje sale una lista inmutable de fotogramas: cámara (posición, objetivo,
  alabeo, campo de visión), progreso del coche y estado de cada rótulo. Sin reloj de pared ni azar sin semilla (la
  semilla es el id del viaje): el mismo viaje y las mismas opciones dan el mismo vídeo.
- **Terreno.**
  - Coordenadas locales en metros respecto al centro de la ruta (Mercator corregido por la latitud), relativas a la
    cámara para no perder precisión en `float`.
  - Árbol de teselas por distancia a la cámara: satélite hasta z18 cerca y z12–14 lejos.
  - Cada tesela es la misma rejilla de 65 × 65 vértices; el shader de vértices la levanta leyendo el DEM de la tesela
    antepasada (z ≤ 13).
  - **La altura se decodifica de Terrarium antes de interpolar** (cuatro `texelFetch` y mezcla manual): interpolar los
    bytes RGB da alturas falsas, el mismo cuidado que ya tiene `relieve.sh`.
  - Faldones en los bordes para tapar grietas entre niveles. Exageración vertical configurable (1,0–1,5).
- **Luz y atmósfera.** La ortofoto ya trae sombras: solo un sombreado suave por pendiente, niebla exponencial por
  distancia y altura hacia el color del horizonte, y cielo en degradado con el sol donde estaba a la hora del viaje
  (`motor/geo/Sol.kt`).
- **Mar.** Las teselas de mar no existen en el paquete (el IGN las sirve vacías y no se guardan): plano propio con
  degradado.
- **Ruta.** Cinta 3D elevada 1,5 m, con anchura mínima en píxeles, color por velocidad, brillante por detrás del coche y
  atenuada por delante; segunda pasada semitransparente donde una montaña la tapa. Altura = máximo del DEM y del perfil
  de la vía (`vias-notas`), para que los puentes no caigan al valle; los túneles, discontinuos.
- **Rótulos.** `android.graphics.Canvas` sobre un `Bitmap` con las fuentes de la app → textura → cuadro a pantalla
  completa. Las etiquetas de las balizas se proyectan de 3D a 2D y se pintan aquí, nítidas.
- **Codificación.**
  - Contexto EGL con `EGL_RECORDABLE_ANDROID`; escena a un FBO con MSAA ×4, se resuelve y se copia a la superficie del
    codificador.
  - `eglPresentationTimeANDROID(n / 30 s)` en cada fotograma; se vacía la salida tras cada uno.
  - `MediaMuxer` arranca cuando el codificador publica su formato; la pista de audio se copia de la música ya montada.
  - Se escribe en un archivo temporal y se renombra al acabar. Si falla el codificador por hardware, se reintenta a 720p.
- **Vista previa.** El mismo motor sobre una `TextureView` a 540 px, con las teselas del corredor precargadas.

### 2.4 Segundo plano
- `CoroutineWorker` único por viaje (`enqueueUniqueWork`), en primer plano con notificación de progreso («Generando
  repetición · 43 %», botón Cancelar) y notificación final con «Ver» y «Compartir». Mismo patrón que `TrabajoDatosMapa`.
- Tipo de servicio en primer plano: `mediaProcessing` en Android 15+ y `dataSync` en los anteriores (`VERIFICAR` al
  implementar). Es un tipo nuevo en el manifiesto: **exige declaración y vídeo de demostración en Play**.
- Dos fases con progreso propio: descarga de teselas que falten (con red) y render (sin red).
- No reanudable: si el sistema mata el trabajo, se empieza de nuevo (1–4 min).
- Si el móvil se calienta (`PowerManager.getCurrentThermalStatus` ≥ severo), pausa entre fotogramas.
- Memoria: caché de texturas acotada (≈ 256 teselas, ≈ 90 MB con mipmaps) y DEM en CPU solo del corredor.
- Salida en el almacenamiento de la app; «Guardar en la galería» con `MediaStore` (Android 10+, sin permisos nuevos).
- Sitio en el código: `motor/repeticion/` (guion), `data/repeticion/` (teselas, render, codificación, trabajo) y
  `ui/repeticion/` (pantalla y vista previa).

### 2.5 Trayectoria de cámara
Todo ocurre antes de pintar y sobre el vídeo entero. Eso permite **anticipar**: la cámara empieza a subir antes de la
montaña porque ya sabe que viene.

1. **Limpieza de la traza.** Quitar zonas privadas; remuestrear a 5 m de arco (`Remuestreo`); suavizar la posición
   (gaussiano, σ ≈ 15 m); eliminar las paradas (v < 1 m/s). Altura de cada muestra: DEM o perfil de vía.
2. **Momentos destacados.** Candidatos con puntuación: salida y meta de cada tramo (más si hubo récord), picos de G, punta
   de velocidad sostenida, curvas de grado 1–2, cota máxima, mejor sector. Se eligen por puntuación con separación mínima
   (≥ 6 s de vídeo) y un tope de uno por cada 8–10 s.
3. **Reparto del tiempo** `s(τ)`: qué metro de ruta se ve en cada instante τ del vídeo. No es lineal:
   `dτ/ds ∝ 1 + a·sinuosidad(s) + b·dentroDeTramo(s) + Σ campana(destacado)`, normalizado para que la suma dé la duración
   exacta. Los enlaces rectos pasan a ×120–150, los tramos a ×25 y los destacados a ×6–10, con transiciones suaves
   (derivada continua). El reloj y la velocidad de los rótulos son siempre los reales del punto mostrado.
4. **Planos.** La cámara vive en coordenadas esféricas alrededor de un objetivo: acimut θ, distancia d, elevación φ, más
   alabeo y campo de visión. El objetivo es el coche **adelantado** (≈ 1,2 s de vídeo por delante): la cámara gira antes
   que el coche.

   | Plano | θ | d | φ | Uso |
   |---|---|---|---|---|
   | Despegue | Rumbo de salida | 150 → 600 m | 80° → 30° | Inicio |
   | Persecución | Rumbo medido sobre 300–500 m (no sigue cada horquilla) | 400–900 m según la velocidad de vuelo | 22–35° | Enlace y tramo |
   | Órbita | Gira 90–180° a ≤ 40°/s, por el lado más bajo según el DEM | 200–300 m | 18–25° | Destacados |
   | Lateral | Rumbo ± 90° | 250 m | 12° | Punta de velocidad |
   | Cenital | Libre | 600–900 m | 70° | Encadenados de curvas |
   | General | Hacia la ruta que queda | 2–3 km | 35° | Respiro |
   | Llegada | Espiral de 270° | 250 → 1 500 m | 20° → 60° | Final |

   Las transiciones mezclan θ (sin saltos de vuelta), log d y φ con una curva suave de 1,5–2 s.
5. **Altura según el relieve**, en dos pasadas:
   - Suelo libre: la cámara queda ≥ 60 m por encima del máximo del DEM en un radio de 100 m.
   - Línea de visión: 16 muestras entre cámara y objetivo; si el terreno tapa, se calcula la elevación mínima que despeja.
   - **Envolvente anticipada**: máximo deslizante de esa elevación mínima hacia delante y hacia atrás en τ, y luego
     suavizado. La cámara sube antes del obstáculo y baja después, sin saltos.
6. **Suavizado final** sin desfase (filtro simétrico en τ) con límites de velocidad angular (≤ 45°/s en giro, ≤ 15°/s en
   inclinación) y de aceleración; se vuelven a comprobar las restricciones del paso 5 y se itera dos veces.
7. **Vida.** Balanceo de helicóptero de baja frecuencia (± 0,3°, con semilla), alabeo hacia la curva (≤ 4°), campo de
   visión de 40° en persecución y 30° en órbita.

Propiedades para TDD en `:motor`: `s(τ)` es monótona y dura exactamente lo pedido; la cámara nunca queda bajo el terreno ni
con el coche tapado más de N fotogramas; se respetan los límites angulares; ningún fotograma encuadra de cerca una zona
privada; mismo viaje → mismos fotogramas.

### 2.6 Cómo se desarrolla y se prueba
- **JVM:** guion, reparto del tiempo, cámara, selección de teselas, lector de PMTiles (contra un archivo pequeño de
  prueba), decodificación Terrarium y geometría de los rótulos.
- **Emulador:** una orden de depuración que renderiza un fotograma o un clip de 5 s de una traza de `docs/rutas/` a la
  carpeta externa de la app, para mirarlo por `adb pull` y compararlo con una imagen de referencia con tolerancia.
- **Herramienta opcional de PC** (no va en la app): una página en `scripts/` que carga los fotogramas de cámara exportados
  por un test del motor y los reproduce en MapLibre GL JS con terreno, para afinar la coreografía sin compilar.
- **Aviso de proceso:** el código gráfico no se puede escribir a ciegas. La regla «los tests, una vez al final de cada
  versión» necesita aquí una excepción acotada: mirar fotogramas en el emulador durante el hito (no el gate). Ver § 5.

## 3. Datos

### 3.1 Relieve: ya está hecho
- `relieve.sh` genera desde el MDT05 del IGN (WCS `Elevacion25830_5`, 5 m, CC BY 4.0) un `raster-dem` **Terrarium**, PNG sin
  pérdida, teselas de 512 px, **z7–13** (7,4 m/px a esta latitud), alturas a 0,25 m, en PMTiles. Canarias usa
  `Elevacion4083_5`; las regiones grandes van por trozos (`relieve_plan.py`).
- **Sirve tal cual como DEM del vídeo.** z13 a 512 px equivale a z14 a 256 px y está casi en la resolución nativa. Subir a
  z14 multiplicaría el tamaño por ≈ 4 sin añadir información; el MDT02 (2 m) sigue sin cobertura confirmada en Mallorca.
- Tamaños medidos en la release `datos-2026.12.09-28`:

  | Región | Relieve | Región | Relieve |
  |---|---|---|---|
  | Mallorca | 48 MB | Cataluña | 785 MB |
  | Illes Balears | 69 MB | Com. Valenciana | 721 MB |
  | Canarias | 113 MB | Galicia | 706 MB |
  | Cantabria | 243 MB | Extremadura | 989 MB |
  | Murcia | 318 MB | Aragón | 1 355 MB |
  | País Vasco | 398 MB | Andalucía | 1 544 MB |
  | Madrid | 418 MB | Castilla-La Mancha | 1 779 MB |
  | La Rioja | 419 MB | Castilla y León | 2 145 MB (dos partes) |
  | Navarra | 465 MB | Asturias | 473 MB |

- **Para un vídeo solo hace falta el corredor:** un recuadro de 40 × 40 km son unas 30 teselas de z13 más las de zooms
  bajos, ≈ 3–6 MB. Si la región no tiene el relieve instalado, la app puede pedir solo esas teselas al PMTiles de la
  release con peticiones de rango HTTP (PMTiles está pensado para eso) y guardarlas en una caché propia. `VERIFICAR`: que
  los assets de GitHub Releases aceptan rangos tras la redirección, y el caso de Castilla y León, partida en dos archivos.
- Limitación conocida: el MDT es terreno desnudo (puentes y viaductos son valle; ver [notas-de-rally.md](notas-de-rally.md)).
  Se resuelve en la cinta de la ruta con el perfil de `vias-notas` (§ 2.3), no en el pipeline.
- **Cambios en `rally-copilot-data` para la primera versión: ninguno.**

### 3.2 Satélite: fuente y licencia

| Fuente | Resolución | Licencia | Veredicto |
|---|---|---|---|
| **PNOA máxima actualidad (IGN)**, TMS `tms-pnoa-ma.idee.es` | 15–25 cm; teselas hasta z19 (0,23 m/px) | CC BY 4.0, «PNOA CC-BY 4.0 scne.es» | **Elegida.** Ya es la fuente de la app, cubre toda España y permite obra derivada con atribución |
| Ortofoto del Govern balear 2018 | 25 cm | CC BY-SA | Descartada: le falta el sureste de Mallorca y una franja de la Tramuntana, y «compartir igual» arrastraría la licencia al vídeo |
| Esri World Imagery (la que usa Relive) | Variable | Propietaria | Descartada: sus condiciones no permiten descarga ni exportación sin acuerdo |
| Sentinel-2 (Copernicus) | 10 m | Libre | Descartada: demasiado gruesa para vuelo bajo |
| Google, Mapbox, Bing | Alta | Propietarias | Descartadas |

Nitidez: a 1080 px de ancho y 40° de campo, un píxel de pantalla abarca ≈ 0,4 m a 600 m de distancia y ≈ 1,5 m a 2,5 km.
Tabla de zoom por plano:

| Zoom | m/px (39,6° N) | Nítido desde | Dónde hace falta | En Mallorca hoy |
|---|---|---|---|---|
| z12–14 | 29–7,4 | > 10 km | Fondo y horizonte | Paquete z16 (347 MB) |
| z16 | 1,84 | ≈ 3 km | Planos generales | Paquete z16 |
| z17 | 0,92 | ≈ 1,5 km | Persecución alta | Paquete z17 (1 085 MB), si está instalado |
| **z18** | 0,46 | ≈ 700 m | Persecución baja, órbitas y lateral: franja de ± 400 m de la ruta | Solo alrededor de tramos guardados y rutas planificadas (`satelite-detalle.mbtiles`) |
| z19 | 0,23 | ≈ 350 m | Opcional: círculos de 300 m en los destacados | Solo zonas manuales |

Las órbitas a 200–300 m sobre z18 se ven algo ampliadas (×1,5–2), aceptable tras la compresión del vídeo; con z19 en los
destacados quedan nítidas a cambio de pocos MB.

### 3.3 Qué se descarga y cuándo
- Al pulsar «Generar», la app calcula las teselas que le faltan y lo dice antes de empezar («Faltan 34 MB de satélite de
  detalle»). Estimación para 36 km con las cifras medidas en H1 y H9: **z18 del corredor ≈ 30–40 MB**; z19 en 5 destacados
  ≈ 5 MB (`VERIFICAR` midiendo).
- **Mallorca con z16 y z17 instalados:** solo el z18 del corredor (y nada si el viaje pasa por tramos ya precargados).
- **Sin paquete de satélite (resto de España):** pirámide a medida: z12 del recuadro, z14 a ± 10 km, z16 a ± 2 km, z18 a
  ± 400 m: ≈ 1 500–2 500 teselas, **≈ 50–70 MB por vídeo** (`VERIFICAR`), más el corredor del DEM (≈ 5 MB).
- Con WiFi por defecto, como el resto del satélite; con datos móviles, solo tras confirmarlo.
- **Sin red:** se genera con lo que haya y se avisa de la calidad («satélite z16: se verá borroso de cerca»); la
  coreografía se adapta alejando los planos cercanos.
- Lo descargado se queda en el almacén de detalle existente (cuenta para el límite de espacio y sirve también al mapa).
- Cortesía con el IGN, como hasta ahora: 4 peticiones a la vez, User-Agent identificable, nunca repetir una tesela.
- Privacidad: el IGN ve la zona pedida y la IP (ya descrito en la política).

## 4. Plan por hitos
Cuatro hitos, una versión menor por hito. Todo detrás del botón «Repetición»; hasta H50 el botón solo existe en depuración.

### H48 — Spike de render y motor de cámara
- **Objetivo:** quitar el riesgo técnico y dejar probada la coreografía.
- **Alcance:**
  - `motor/repeticion/`: limpieza de traza, momentos destacados, reparto del tiempo, planos, altura según el relieve,
    recorte de privacidad. Con TDD.
  - Lector de PMTiles v3 en Kotlin y muestreador de DEM Terrarium.
  - Spike: EGL → `MediaCodec` → `MediaMuxer` con terreno (DEM + satélite) y la cinta de la ruta, vuelo de 10 s.
- **Criterios de aceptación:**
  - [ ] Un MP4 de 10 s a 1080 × 1920 de una traza de `docs/rutas/` se reproduce en el emulador y en el Poco F3.
  - [ ] El relieve se ve en 3D (perfil de la sierra contra el cielo), no solo sombreado.
  - [ ] Medidos y anotados: ms por fotograma, memoria máxima y temperatura en el Poco F3.
  - [ ] Dos renders del mismo viaje dan los mismos fotogramas.
  - [ ] Decisión registrada: se sigue con la vía B o se pasa al plan B (vía A).
- **Tests:** propiedades de § 2.5; lector de PMTiles; Terrarium.

### H49 — Motor de terreno completo
- **Objetivo:** que el 3D tenga calidad de vídeo final.
- **Alcance:** árbol de teselas con niveles y faldones, mar, cielo y niebla, MSAA, cinta con color por velocidad y pasada
  de oclusión, balizas, arcos de salida y meta, puentes y túneles con el perfil de vía; cálculo y descarga del corredor
  (z18, y pirámide a medida sin paquete); caché acotada.
- **Criterios de aceptación:**
  - [ ] Sin grietas ni parpadeos en un vuelo completo de 50 s sobre la sierra.
  - [ ] La cámara nunca atraviesa el terreno ni pierde el coche más de 0,5 s.
  - [ ] Con el corredor descargado, el render completo funciona en modo avión.
  - [ ] Un vídeo de 50 s se genera en ≤ 5 min en el Poco F3 sin que el sistema mate el proceso.
- **Tests:** selección de teselas y plan de descarga (JVM); fotogramas de referencia en el emulador.

### H50 — Rótulos, música y compartir (primera versión pública)
- **Objetivo:** un vídeo que se puede enviar.
- **Alcance:** rótulos WRC (crono, delta, sectores, velocidad, nota, perfil de altitud, balizas, tarjeta final, marca de
  agua); música CC0 y pista de audio; trabajo en primer plano con notificaciones; pantalla «Repetición» con vista previa y
  opciones; recorte y zonas privadas; lista de vídeos del viaje; guardar y compartir; política de privacidad y «Acerca de».
- **Criterios de aceptación:**
  - [ ] Desde un viaje de «Mis carreteras» se genera, con la pantalla apagada, un vídeo de 45–60 s que se comparte por el
        menú de Android y se reproduce en WhatsApp e Instagram.
  - [ ] El delta mostrado coincide con el del análisis de la pasada en tres puntos de control.
  - [ ] Ningún punto dentro de una zona privada aparece en el vídeo ni en un plano cercano.
  - [ ] Capturas de la pantalla nueva y fotogramas clave en claro y oscuro a 440 dpi, con el visto bueno del usuario.
  - [ ] Declaración del tipo de servicio en primer plano preparada para Play.
- **Tests:** geometría de rótulos, delta en vivo, privacidad (JVM); trabajo y cancelación (Robolectric).

### H51 — Pulido y España
- **Objetivo:** que parezca una retransmisión.
- **Alcance:** formato horizontal 16:9; cortes al compás; fantasma del récord dentro del tramo; voz del copiloto cantando
  la nota de la curva destacada (mezcla de audio); z19 en los destacados; regiones sin paquete (relieve por rangos);
  afinado de la coreografía con viajes reales.
- **Criterios de aceptación:**
  - [ ] Vídeo horizontal con los rótulos recolocados.
  - [ ] Un viaje fuera de Mallorca genera su vídeo descargando solo el corredor.
  - [ ] La voz no pisa los golpes de la música (volumen de la música rebajado bajo la voz).

### Dependencias nuevas
- **Ninguna librería** en la vía recomendada: `android.opengl`, `android.media` y WorkManager ya están.
- Recursos nuevos en el APK: 2–3 pistas de música (≈ 3–6 MB en total) y efectos; cada una con su ficha de licencia.
- Manifiesto: tipo de servicio `mediaProcessing` (declaración en Play). Sin permisos nuevos.
- Solo si se activa el plan B: `maplibre-gl` y `pmtiles` (JS, BSD-3) y `androidx.webkit`, por la skill dependency-add.

### Riesgos

| Riesgo | Probabilidad | Mitigación |
|---|---|---|
| El codificador por hardware se comporta distinto en el emulador y en el móvil (pantalla negra, formatos) | Media | Spike en H48 en ambos; reintento a 720p; codificador por software como último recurso |
| Fallos visuales del terreno (grietas, parpadeo por precisión, costuras de textura) | Media | Faldones, coordenadas relativas a la cámara, bordes de textura fijados; fotogramas de referencia |
| Código gráfico escrito sin verlo | Alta si no se cambia el proceso | Excepción acotada a «probar solo al final» (§ 5, duda 9) |
| La coreografía marea o aburre | Media | Límites angulares probados; herramienta de PC; afinado con viajes reales en H51 |
| Calor o muerte del proceso en renders largos | Baja-media | Servicio en primer plano, pausa térmica, tope de 60 s |
| Satélite z18 no disponible sin red | Media | Aviso y coreografía adaptada (§ 3.3) |
| Rangos HTTP sobre los assets de la release | Baja | Verificar en H48; alternativa: instalar el relieve de la región |
| Play rechaza o retrasa por el tipo de servicio nuevo | Baja | Vídeo de demostración, como en las declaraciones anteriores |
| Vídeos públicos con velocidades por encima del límite | Depende del usuario | Opción de ocultar velocidades (§ 5, duda 1) |
| Tamaño del MP4 para mensajería | Baja | Perfil «ligero» de 720p |

## 5. Dudas de producto
Para QUESTIONS.md. Ninguna bloquea H48.

1. **¿Se enseña la velocidad real?** Un vídeo público con cifras por encima del límite compromete a quien lo comparte.
   Opciones: (a) siempre; (b) interruptor «Mostrar velocidades», activado; (c) interruptor desactivado por defecto, con
   deltas, G y tiempos siempre visibles. **Recomendación: (b)**, y que el vídeo recuerde la elección.
2. **Créditos de datos en el vídeo.** (a) Línea pequeña en la tarjeta final; (b) nada, como en el mapa.
   **Recomendación: (a)**: el vídeo sale de la app y la licencia CC BY pide citar la fuente donde se difunde la obra.
3. **Privacidad por defecto.** (a) Recorte automático de 500 m al inicio y al final más zonas privadas opcionales;
   (b) solo zonas privadas; (c) nada. **Recomendación: (a)**.
4. **Formato de la primera versión.** (a) Solo vertical 9:16 y horizontal en H51; (b) los dos desde H50.
   **Recomendación: (a)**.
5. **Duración.** (a) Automática según los km (30–60 s) con atajos Corto, Normal y Largo; (b) siempre 45 s.
   **Recomendación: (a)**.
6. **Música.** (a) 2–3 pistas CC0 incluidas y opción «sin música»; (b) además, elegir un archivo de audio del móvil (la
   responsabilidad de la licencia pasa al usuario). **Recomendación: (a)** ahora y (b) más adelante. Falta elegir las
   pistas: se propondrán varias para escuchar.
7. **Marca de agua.** (a) Logo pequeño todo el vídeo más tarjeta final; (b) solo tarjeta final; (c) desactivable.
   **Recomendación: (a) con (c)**.
8. **Descarga del satélite de detalle.** (a) Solo con WiFi y preguntando el tamaño; (b) también con datos sin preguntar;
   (c) precargar tras cada viaje con WiFi para que el vídeo salga al instante. **Recomendación: (a)** y valorar (c).
9. **Proceso (no es de producto, pero necesita su visto bueno).** La regla «los tests, una vez al final de cada versión»
   choca con un motor gráfico: sin mirar fotogramas durante el hito, los fallos se acumulan. **Recomendación:** permitir en
   H48–H51 renders de prueba en el emulador durante el hito (un fotograma o 5 s), sin gate ni tests completos.

Otras decisiones menores que se proponen sin preguntar salvo objeción: exageración vertical de 1,25; el coche se dibuja con
el icono de posición elegido en la app; sin fecha ni hora en el vídeo; los vídeos no se incluyen en la copia automática.

## Consecuencias
- **Positivas:** función diferencial sin servidor ni dependencias; reutiliza relieve, satélite, pasadas, notas y fuerzas G
  ya existentes; el motor de cámara y el de terreno quedan disponibles para otros usos (vista 3D de un tramo, fantasma
  en 3D).
- **Negativas / costes:** un motor gráfico propio que mantener (≈ 3 000–4 000 líneas); un tipo de servicio más que
  declarar en Play; 3–6 MB de música en el APK; más descargas del IGN por vídeo; el aspecto requiere afinado visual que
  los tests no cubren.
- **Seguimiento (`VERIFICAR`):** tiempos y memoria reales en el Poco F3; tamaño del corredor z18; rangos HTTP en los
  assets de la release; tipo de servicio por versión de Android; tamaño real de Filament por ABI solo si se reconsidera;
  estado de la rama de terreno de MapLibre Native en cada subida de versión (si se publica, no cambia esta decisión, pero
  permitiría relieve 3D en el mapa en vivo).

## ¿Afecta al producto?
Sí → QUESTIONS.md § Repetición 3D (las 9 dudas de § 5) y ROADMAP.md § H48–H51 (propuestos, sin añadir todavía). La
elección de la vía B es técnica y, si se acepta, se registra en docs/DECISIONES.md.

## Fuentes
Consultadas el 2026-12-11 salvo que se indique.
- Búsqueda previa del mismo día (referentes y restricción de MapLibre Native): https://support.strava.com/hc/en-us/articles/19900004650125-Flyover · https://techcrunch.com/2023/11/15/strava-launches-flyover-an-aerial-3d-video-recap-of-every-outdoor-activity-you-do/ · https://www.esri.com/about/newsroom/arcwatch/relive-outdoor-adventures-with-a-new-app-and-esri-maps · https://medium.com/jackontheroad-en/replicate-relive-app-3d-flyover-video-generation-using-google-earth-a21f6c4b9291
- Terreno en MapLibre Native: https://github.com/maplibre/maplibre-native/issues/252 · https://maplibre.org/roadmap/maplibre-native/terrain3d · https://maplibre.org/news/2026-04-01-maplibre-newsletter-march-2026/ · https://maplibre.org/news/2026-12-03-maplibre-newsletter-november-2026/ · https://maplibre.org/maplibre-style-spec/terrain/
- Vía A: https://maplibre.org/maplibre-gl-js/docs/examples/3d-terrain/ · https://github.com/bjperson/maplibre-gl-video-export (GL JS ≥ 5.11, `setNow()`, BSD-3, sin versiones publicadas) · WebView sin ventana, comportamiento poco documentado: https://groups.google.com/a/chromium.org/g/android-webview-dev/c/Dn7ag_10kQA
- Vía B: https://source.android.com/docs/core/graphics/arch-st (superficie de entrada de MediaCodec y EGL) · https://google.github.io/filament/dup/android_samples.html · Filament 1.81.2 en Maven Central, AAR de 5 314 290 bytes: https://repo1.maven.org/maven2/com/google/android/filament/filament-android/
- Datos: release `datos-2026.12.09-28` de `rally-copilot-data` (tamaños de `relieve-*` y `pnoa-*`), `scripts/relieve.sh`, `scripts/relieve_plan.py`, `scripts/satelite.py` · MDT05: https://inspire-geoportal.ec.europa.eu/srv/api/records/spaignMDT05 · Ortofoto del Govern 2018: https://ideib.caib.es/geoserveis/rest/services/imatges/GOIB_Ortofoto_2018_IB/MapServer/layers
- Música CC0 de referencia: `video/public/musica/LICENCIA.md` (https://opengameart.org/content/high-energy-adventure-theme)
- Código leído: `data/db/ConduccionEntities.kt`, `TramosEntities.kt`, `EstiloEntities.kt`, `motor/fuerzas/PicosG.kt`, `motor/analisis/ResumenViaje.kt`, `motor/notas/AlturasRuta.kt`, `data/detalle/AlmacenDetalle.kt`, `data/datosmapa/EstiloSatelite.kt`, `AndroidManifest.xml`.
