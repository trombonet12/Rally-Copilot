# Arquitectura

> Propósito: mapa corto de módulos, capas, hilos, base de datos y del flujo GPS → notas → voz · Audiencia: agentes y quien revise o toque la arquitectura · Actualizado: 2026-12-06 · Relacionado: [DECISIONES.md](DECISIONES.md), [glosario.md](glosario.md), [../CLAUDE.md](../CLAUDE.md)

## Resumen
Rally Copilot son dos módulos Gradle. `:motor` es Kotlin/JVM puro (geometría, notas, cronometraje, sectores, deltas, GPX/KML, frases de voz y, desde la 2.0, regiones, rejilla de tramos y protocolo de grupos) y no toca Android, disco ni red. `:app` es la aplicación Android (Compose, Hilt, Room, MapLibre, Valhalla, sherpa-onnx, Vosk, OkHttp para los relays, CameraX y ZXing para el QR) organizada en tres capas con dependencias en un solo sentido. Las decisiones y las versiones viven en [DECISIONES.md](DECISIONES.md); este documento solo describe la forma del código y dónde está cada cosa. Si algo cambia en el código, manda el código.

## Módulos y capas

```mermaid
flowchart LR
    subgraph app[":app (Android)"]
        UI[ui: Compose, ViewModels] --> DOM[domain: interfaces y modelos]
        DATA[data: Room, GPS, Valhalla, voz, servicio, regiones, grupos] --> DOM
    end
    UI --> MOT[":motor (Kotlin/JVM puro)"]
    DATA --> MOT
    DOM --> MOT
```

- `:motor` (`motor/src/main/kotlin/app/trombito/rallycopilot/motor/`): paquetes `alertas`, `analisis`, `busqueda`, `comunidad` (con `nostr`, `vivo` y `radio`), `datos`, `edicion`, `geo`, `importar`, `mapa`, `notas`, `precarga`, `region`, `rejilla`, `ruta`, `tramos`, `velocidad`, `vias`, `voz`. Lógica determinista y testeable en la JVM, con goldens de la Ma-2141 y la Ma-10 para las notas.
- `:app`, paquete `app.trombito.rallycopilot`: `ui/` (pantallas Compose y ViewModels, navegación type-safe en `AppNavHost.kt`), `domain/` (contratos y modelos que la interfaz consume), `data/` (implementaciones: Room, GPS, Valhalla, sherpa-onnx, Vosk, servicio de navegación, descargas, `region/`, `rejilla/`, `comunidad/`, `tramos/`) y `di/` (módulos Hilt, uno por área: `RegionesModule`, `RejillaModule`, `ComunidadModule`, `SesionVivoModule`, `RadioModule`, `SincroNostrModule`, `SincroWifiModule`…).
- **Regla de dependencias**, vigilada por `DomainDependencyRuleTest` (`app/src/test/.../architecture/`), que escanea los imports de `app/src/main`:
  - `domain` no importa `android.`, `androidx.`, `dagger` ni `javax.inject`, ni `data` ni `ui`;
  - `ui` no importa `data`;
  - `data` no importa `ui` (la lista blanca de excepciones está vacía y otro test avisa si queda una entrada obsoleta).
  En la práctica: `ui → domain ← data`; la interfaz habla con interfaces del dominio y Hilt enlaza las implementaciones de `data`.
- `:motor` no depende de `:app`. Desde H15 (lote L9) la lógica pura que aún vive en `:app` se mueve a `:motor` (VERIFICAR estado en [../ROADMAP.md](../ROADMAP.md) § H15); la lógica nueva de la 2.x (cifrado y firmas de grupos, protocolo Nostr, rejilla, regiones) nació ya en `:motor`.

## Modelo de hilos
- **Scopes y dispatchers inyectados** (`di/Alcances.kt`, auditoría de noviembre de 2026, ARQ-11 y ARQ-12): `@ApplicationScope` es el único `CoroutineScope` de vida de proceso (`SupervisorJob` + `Dispatchers.Default`, no se cancela) y `@DispatcherIo` / `@DispatcherDefault` entregan `Dispatchers.IO` y `Dispatchers.Default`. Los singletons y repositorios los reciben por constructor (con un constructor interno que admite otro en los tests); `AlcancesModule` es el sitio donde se nombran (quedan pendientes de recibirlos el servicio de navegación, `LiberadorModelos`, `DescargadorArchivo` y `RallyCopilotApplication`). `DomainDependencyRuleTest` vigila que `domain/` no nombre ningún dispatcher, que `ui/` solo nombre `Dispatchers.Main`, que `:motor` no importe `android`/`androidx` y que no haya `GlobalScope` ni `runBlocking` en producción (lista blanca justificada en el propio test).
- **Servicio de navegación** (`data/navegacion/ServicioNavegacion.kt`, servicio en primer plano): su `CoroutineScope` usa `SupervisorJob` y `Dispatchers.Default.limitedParallelism(1)`; es el único scope con ciclo de vida propio (se cancela en `onDestroy`, tras esperar a que la sesión vuelque y cierre). Un solo hilo lógico porque `SesionNavegacion` no es concurrente y los recálculos no deben pisar a las posiciones. Un manejador de excepciones registra el tipo de fallo (nunca coordenadas ni URLs), publica el fallo y detiene el servicio. El bucle de «Copiloto» (escucha continua) se lanza desde el mismo servicio y vive lo que él. Con una sesión en vivo activa, el mismo servicio mantiene el envío de la posición con la pantalla apagada (servicio de tipo `location`).
- **`NotasSesion`** (`data/notas/NotasSesion.kt`): calcula la hoja de notas en `@DispatcherDefault` mientras el servicio sigue atendiendo posiciones; su estado mutable (seguidor de vía, origen de las notas, ediciones) se protege con un candado (`synchronized(candado)`). Es una segunda forma de serializar, distinta del `limitedParallelism(1)` del servicio y correcta (todo el estado se toca solo con el candado); si algún día se unifica, es el candidato.
- **Posición compartida** (`data/ubicacion/PosicionEnVivo.kt`, `ui/mapa/CanalizacionGps.kt`; lotes L3 y L10): `FuenteUbicacionGps.fijaciones()` es un flujo frío (cada colector registraría sus listeners). `PosicionEnVivo` lo comparte con `shareIn(WhileSubscribed)` en `@ApplicationScope`: una sola suscripción al GPS y un solo estimador de velocidad y rumbo para el mapa, la sesión y las respuestas de voz. Los listeners se registran con el primer consumidor y se retiran al irse el último. `CanalizacionGps` (una por `MapaViewModel`, con estado) consume esas posiciones y compone la lectura del mapa (señal, vía, ajuste al camino, caducidad de la velocidad); el ViewModel solo hace `stateIn`.
- **Interfaz**: los ViewModels recogen flujos publicados por `data` a través de `domain` (`stateIn` con `WhileSubscribed(PARADA_MS)` de `ui/comun`); el mapa (MapLibre) y Compose corren en el hilo principal.
- Tests con corrutinas: sin reloj real; los dispatchers se inyectan (también el tiempo virtual en la sesión en vivo y en el falso de Nostr).

## Inyección y ámbitos Hilt
- `@Binds` cuando una clase tiene `@Inject constructor` y solo hay que enlazarla a su interfaz; `@Provides` solo si la construcción tiene lógica (archivos, clientes HTTP, lambdas como el reloj).
- `@Singleton` solo para lo que tiene estado o es caro de crear (base de datos, cachés, fuente de GPS, sesiones, cargadores de archivos). Los repositorios que solo envuelven un DAO sin estado (`RepositorioTramosRoom`, `RepositorioGuiadoPendienteRoom`, ediciones y marcas) no llevan ámbito.

## Base de datos (Room v27)
- `RallyDatabase` (`data/db/RallyDatabase.kt`): `VERSION = 27` desde la v2.2, `exportSchema = true` (esquemas en `app/schemas/`). Tablas de datos de mapas y ajustes, recorridos, guiado pendiente, tramos y pasadas, marcas y ediciones de notas, y las de la 2.x que muestra el cuadro de abajo.
- Las migraciones son objetos `MIGRATION_n_m` en `data/db/Migrations.kt`, reunidos en una sola lista `TODAS_LAS_MIGRACIONES` que usan Hilt y los tests (`di/DatosMapaModule.kt`). No hay migración destructiva: toda subida de versión lleva su migración y su test.
- Versiones recientes (el detalle de las anteriores está en el código y en DECISIONES):

| Versión | Qué trae | Origen |
|---|---|---|
| v17–v18 | `marca` con clave foránea e índice, tabla `calibracion`, interruptores de avisos y velocidad de habla | H15 |
| v19–v22 | Cruces y puentes apagados de base (v19), audio por el casco (v20), tramos de vía por carretera (v21), `llegadaEstimadaS` (v22) | H15b–H29 |
| v23 | `avisarResaltos` y `avisarRasantes` en `ajustes_conduccion` | v1.9 |
| v24 | `pasada_sector`: pasadas de los trozos que se funden en un tramo de vía | H34 |
| v25 | `pasada_celda`: pasadas propias por celda de la rejilla | H37 |
| v26 | `grupo`, `miembro`, `mensaje_grupo`, `pasada_grupo` e `identidad_respaldo` | H38 |
| v27 | Índice único de pasadas por (tramo, inicio, duración) y borrado de las duplicadas, en `pasada` y `pasada_sector` | v2.2 |

- La copia de seguridad exportable (`data/copia/`) es un zip con `rally.db` y `manifest.json` (sin mapas, voces ni modelos); al importar se valida el zip y se inspecciona la base con una lista blanca (`LectorZipCopia`, `InspectorBase`: cada tabla o índice nuevo debe añadirse ahí, lo vigila un test). `CopiaAutomatica` deja además una copia en la carpeta externa de la app. La copia lleva la identidad y las claves de grupo en claro ([privacidad.md](privacidad.md) § Copia de seguridad e identidad).

## Regiones
España se abre por comunidades autónomas sobre una abstracción genérica; Mallorca es parte de `es-ib` (DECISIONES § H33–H47 y § v2.0).
- **Motor** (`motor/region/`): `Region` con su recuadro y contorno (admite varios anillos, para islas), `LectorRegiones` (lee el índice `regiones.json`) y `Polilinea` (contornos en polilínea de precisión 1e5).
- **App** (`data/region/`): `GestorRegiones` (implementa el contrato de `domain/region`) descarga y registra los archivos de cada región (`RegistroRegiones`, `ManifestRegiones`, `EstadoRegiones`); `RegionActiva` resuelve la región por posición; `SeguimientoRegiones` avisa cuando la posición o una ruta entra en regiones no descargadas. Una región que el índice lista sin datos aún sale como «Pronto». El índice se pide al arrancar, sin esperar a la siembra de datos.
- **Archivos**: se buscan por el nombre de `regiones.json`, luego `<id>-es-ib.*` y luego `<id>-mallorca.*`, así que lo descargado antes de la 2.0 sigue valiendo. Las vías se cargan por lotes de 0,1° y el índice de vías usa un plano a la latitud central del lote.
- **Mapa**: una fuente PMTiles por región (capas con sufijo `~<id>`) y `es-base` como primera fuente, limitada en zoom; con muchas regiones solo se cargan las cercanas a la vista (`ui/mapasoffline/MapaRegiones.kt`, `SeccionRegiones.kt`).
- **Rutas**: Valhalla solo admite un `tile_extract`, así que hay un enrutador por región; una ruta que cruza de una comunidad a otra todavía no se puede calcular y la app lo dice (investigacion/enrutado-offline.md § Varias regiones).
- **Incidencias**: DGT en todas partes; SCT (Cataluña) y Trafikoa (Euskadi) solo con su región instalada, por el mismo NAP de la DGT (DECISIONES § v2.0).

## Rejilla de tramos compartidos
- `motor/rejilla/`: `CeldaRejilla` (id con región, p. ej. `es.07.ma-10.c.012`, y huella de su geometría), `LectorRejilla`, `SeguidorCeldas` y `CeldasRecorridas` (qué celdas recorre un viaje y cuánto tarda en cada una) y `PuestoParcial`.
- `data/rejilla/`: `CargadorRejilla`, `GuardadorCeldas` (guarda en `pasada_celda` al cerrar el viaje), `BarridoCeldas` (rellena una sola vez los viajes antiguos cuando la rejilla está descargada), `CeldasEnVivo`, `PuestoProvisionalEnVivo` y `FantasmaAmigoEnVivo`.
- Conduciendo se siguen viendo los tramos locales y las secciones; las celdas se cronometran por debajo y solo alimentan el ranking de los grupos (DECISIONES § v2.0).

## Grupos, sesión en vivo y radio
Todo sin servidor propio: el protocolo vive en `:motor` y los transportes en `data/comunidad/`.

```mermaid
flowchart LR
    ID[Identidad: clave local P-256 y seudónimo] --> PF[Pasada firmada por celda]
    PF --> MG[Mensaje de grupo cifrado AES-GCM]
    MG --> ROOM[(Room: grupo, miembro, pasada_grupo)]
    MG <--> NOSTR[SincroNostr: relays públicos]
    MG <--> WIFI[SincroWifi: Wi-Fi local]
    MG <--> ARCH[Archivo .rcgrupo y QR]
    ROOM --> RANK[ClasificacionGrupo: ranking por celda]
    VIVO[SesionVivoNostr: posición cifrada, eventos efímeros] --> COCHES[Coches en el mapa y fila]
    RADIO[RadioGrupoImpl: notas de voz AAC] --> COCHES
```

- **Protocolo** (`motor/comunidad/`): `Identidad` y `Firmante` (ECDSA P-256), `Invitacion`, `PasadaCompartida` y `PasadaFirmada`, `MensajeGrupo`, `PaqueteGrupo` (el `.rcgrupo`), `ClasificacionGrupo`. Los mensajes no llevan coordenadas: solo la celda, la huella y la curva distancia-tiempo. El contrato original está en [investigacion/colaborativo.md](investigacion/colaborativo.md) § Contrato v1.
- **Nostr** (`motor/comunidad/nostr/`, `data/comunidad/nostr/`): secp256k1 y firmas BIP-340 propias del motor, sin dependencias; clave Nostr y etiquetas derivadas por grupo; `ClienteRelay` y `EnlaceRelay` sobre OkHttp (`AbridorRelayOkHttp`); `RelaysNostr` lee la lista de `relays.json` de los datos y, si falta o no vale, usa los tres por defecto; `TrabajoSincroNostr` sincroniza periódicamente (cada 6 h con red). Elección de relays con datos: [investigacion/relays.md](investigacion/relays.md).
- **Wi-Fi local** (`data/comunidad/wifi/`): descubrimiento por NSD y sincronización con otro móvil de la misma red mientras está abierta la pantalla de un grupo.
- **Identidad**: la clave privada vive cifrada con AES-GCM del Keystore (`AlmacenIdentidad`, `CifradorKeystore`) y viaja en la copia por la tabla temporal `identidad_respaldo`. `AlmacenBloqueados` guarda solo en el móvil a quién has bloqueado.
- **Sesión en vivo** (`motor/comunidad/vivo/`, `data/comunidad/vivo/`): eventos Nostr efímeros cifrados en los dos primeros relays; `LiderazgoSesion` (ceder y tomar el liderazgo), `CalculosFila` y `AvisosFila` (fila e intervalos), `EstadoCoches` (posición estimada y atenuada si falta señal), `RutaVivo` (la ruta del líder, simplificada) y `SeguidorDelLider` (con ruta, el seguidor recalcula hacia el coche del líder). La sesión vive en el panel inferior del mapa, sin tarjeta flotante.
- **Radio** (`motor/comunidad/radio/`, `data/comunidad/radio/`): notas de voz AAC-LC cortas, cifradas, por eventos efímeros; `RadioGrupoImpl` gestiona el envío y la recepción, y cualquier frase del copiloto corta la radio, que se repite entera después.
- **Interfaz** (`ui/comunidad/`): Grupos, Grupo con pestañas Ranking (mapa con las celdas del color de su líder), Miembros y Actividad, Escanear, Normas y el botón «Salir juntos» del mapa. Las acciones (`salir`, `bloquear`, `regenerarInvitacion`…) están en `domain/comunidad/RepositorioComunidad.kt`.

## Tramos, fantasmas y crono
- `motor/tramos/`: `Cronometro`, `Delta`, `Fantasma`, `OptimoTeorico`, `PasadaMedia` (la media sintética de todas las pasadas), `DetectorTramo` y `DetectorSubtramo`, `TramosEnCamino` y `SeccionesEnCamino`, `CharlaFantasma` (los bocadillos).
- **Fantasma de toda la ruta guiada** (`motor/tramos/ReferenciaRuta.kt`): `ReferenciaRuta` es el tramo cronometrado «ruta» entre dos distancias de la ruta, con su pasada récord y su media; se construye con `FuenteEnRuta` (tu mejor viaje anterior que cubra la ruta y los tramos de vía conocidos). Donde no hay pasada completa, la referencia es el fantasma ideal (`FantasmaIdeal`, el mejor tiempo de cada sector). En libre, solo hay fantasma en tramos conocidos (DECISIONES § v2.2).
- `data/tramos/`: `CronoEnVivoImpl`, `SesionCrono` y `CronoSeccion` (el crono y su estado), `GuardadorTramos` y `GuardadorTramosVia`, `FusionadorTramosVia` y `MigradorTramosVia` (los tramos de vía que crecen) y `RepeticionPasada` (un viaje guiado que repite ≥ 90 % de uno anterior suma su pasada a él).
- **Crono mínimo con sectores** (`ui/tramos/`): en ruta guiada, una línea vertical fina a la izquierda (`ColumnaCrono.kt`, `MarcasBarra.kt`) con marcas de sector (largas) y de microsector (cortas), lo recorrido coloreado por su delta, tu posición y el fantasma; el parcial y el delta aparecen unos segundos al cerrar cada sector y en la meta. La pasada en vivo guarda su intervalo en epoch, lo que evita las pasadas duplicadas (DECISIONES § v2.2).

## Mapa y panel inferior
- **Hoja arrastrable** (`ui/mapa/HojaArrastrable.kt`, `DesplegableConduccion.kt`): el panel inferior de conducción es una hoja con tres anclajes (`Anclaje`: plegada, media y completa) que sube hasta arriba del todo; en ella viven la sesión del grupo, la radio, el micrófono, las notas simplificadas, las indicaciones y los avisos por voz. En horizontal pasa a la izquierda.
- **Botones del mapa** (`BotonesMapa.kt`): tres a la derecha (recentrar/brújula, modo copiloto y capas); el botón del casco solo cambia de modo.
- **Cuaderno de notas** (`ui/mapa/cuaderno/`): el modo solo notas como roadbook a pantalla casi completa, con la nota actual subrayada; las páginas se pasan a mano deslizando y un aviso lo recuerda si te quedas atrás.
- **Zoom** (`ZoomAutomatico.kt`, `motor/mapa/ZoomContextual.kt`): se acerca a maniobras y curvas cerradas y se aleja sin nada por delante; los números de curva solo salen a ≤ 1 km.
- **Tema**: botones, paneles y banner siguen el tema claro/oscuro (`ui/theme/`).

## Flujo GPS → notas → voz

```mermaid
flowchart LR
    GPS[FuenteUbicacionGps: fijaciones] --> SEL[SelectorFijaciones]
    SEL --> SES[SesionNavegacion]
    SES --> SEG[SeguidorVia: vía y posición en la ruta]
    SES --> NS[NotasSesion: hoja de notas vigente]
    NS --> GEN[motor.notas: DetectorCurvas, GeneradorNotas, HojaNotas]
    SES --> AL[motor.alertas: radares, exceso, incidencias]
    SES --> CRO[motor.tramos: cronometro, sectores, delta]
    NS --> COP[CopilotoVoz.alFijar]
    AL --> COP
    CRO --> COP
    COP --> PLAN[motor.voz: PlanificadorFrases, modo del copiloto]
    PLAN --> LOC[Locutor: LocutorImpl]
    LOC --> TTS[MotorTtsSherpa y CacheFrases: sintetiza y cachea]
    TTS --> REP[ReproductorPcm + GestorFocoAudio: ducking]
```

1. El servicio recibe fijaciones del GPS del dispositivo (`FuenteUbicacionGps`, sin Google Play Services; `SelectorFijaciones` elige entre GPS y red) y las filtra por precisión; una fijación válida entra en `SesionNavegacion`.
2. La sesión proyecta la posición sobre la ruta o, en modo libre, sobre la carretera prevista (`SeguidorVia`), actualiza el cronómetro y calcula las alertas.
3. `NotasSesion` genera la hoja de notas de la ruta (curvas por rumbo, grado por ángulo; ver [glosario.md](glosario.md)); `SelectorNotas` elige las siguientes con la anticipación configurada.
4. `CopilotoVoz` recibe notas vigentes, progreso, alertas y delta, y el planificador decide qué frase se dice, en qué orden y con qué prioridad según el modo del copiloto.
5. El locutor sintetiza las frases por adelantado con sherpa-onnx (voces Piper), las cachea y las reproduce bajando el volumen de la música (ducking). Las notas de voz de la radio de grupo suenan cuando calla el copiloto y nunca lo pisan.

La escucha de órdenes («Copiloto», Vosk con gramática cerrada) entra por `data/escucha/` e `InterpreteOrdenes` (`:motor`), y actúa sobre la misma sesión. Desde v1.9 hay órdenes «sin/con resalto», «topes», «rasante» y «saltos» (DECISIONES § H33–H47) y, desde la 2.0, «Copiloto, radio».

## Qué no cubre
- Modelo de datos detallado de Room, testing y runbooks: no hay documento propio (VERIFICAR si se quieren; auditoría DOC-33).
- Voz de Luis Moya (H11): pospuesta; ver [../ROADMAP.md](../ROADMAP.md).
- Rutas entre comunidades y sesión en vivo con dos móviles reales: pendientes (ver [ESTADO.md](ESTADO.md)).
- Release y distribución (GitHub, Obtainium y Play): [obtainium.md](obtainium.md) y [play.md](play.md).
