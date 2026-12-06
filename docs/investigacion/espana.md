# Abrir el mapa a toda España

> Propósito: preparar la expansión de Mallorca a España por regiones · Audiencia: agente principal y usuario · Actualizado: 2026-12-06 · Relacionado: [DECISIONES.md § H33–H47](../DECISIONES.md#h33h47-tras-usar-la-v180-y-plan-colaborativo-con-fable-2026-12-02), ROADMAP.md § H42–H45

> **Nota (2026-12-06): lo que se hizo de verdad en la 2.0–2.2.** Este informe es la propuesta previa; donde difiere, manda DECISIONES § v2.0 y § v2.2 y el código.
> - **Rutas entre regiones:** valhalla-mobile solo admite un `tile_extract` (VERIFICADO), así que hay un enrutador por región y una ruta que cruza de una comunidad a otra todavía no se puede calcular (investigacion/enrutado-offline.md § Varias regiones).
> - **Incidencias:** Navarra ya viene en la DGT; SCT (`es-ct`) y Trafikoa (`es-pv`) se leen del NAP en DATEX II y solo con su región instalada; las situaciones sin coordenadas se descartan por ahora.
> - **Regiones:** el índice `regiones.json` y la región `es-ib` con el recuadro de Mallorca están en la app; los archivos antiguos `*-mallorca.*` siguen valiendo. Las 19 comunidades con relieve (por trozos las grandes) se generan por tandas; las que aún no tienen datos salen como «Pronto».
> - **Mapa:** una fuente PMTiles por región, con `es-base` como primera fuente limitada en zoom.

Análisis de Fable 5.2 (2026-12-02), resumido. Los tamaños de Mallorca están medidos en la release `datos-2026.12.01-18`. Los de España son extrapolación (`VERIFICAR` con una comunidad de prueba).

## Contexto
| Dato | Mallorca | España (estimado) |
|---|---|---|
| Mapa vectorial z15 | 33 MB | ~1,5–2 GB |
| Valhalla (solo coche) | 26 MB | ~1–1,3 GB |
| Vías + vías-notas | 3,2 MB | ~150 MB |
| Búsqueda SQLite | 7 MB | ~350 MB |
| Relieve z13 + curvas | 69 MB | ~9–10 GB |
| Satélite z16 / z17 | 364 MB / 1,1 GB | ~50 / ~160 GB |

**Qué se rompe**
- **Vías**: `CargadorVias` carga todas las vías en RAM. Hay que cargarlas por región o por proximidad.
- **Índice de vías**: `IndiceVias` usa una escala fija a 39,6° de latitud, con un error de ~5 % este-oeste en el Cantábrico.
- **Datos remotos**: hay un único `manifest.json` (tope de 2 GB). Hace falta un manifest por regiones; el actual se conserva para las apps antiguas.
- **Ámbito fijo**: los archivos `*-mallorca.*`, `Teselas.MALLORCA`, `LectorDatex.MALLORCA`, `MunicipiosMallorca` y la cabecera `#vias-mallorca v1`.
- **Ejes y PK**: `EjesCarreteras` orienta por «el extremo más cercano a Palma».
- **Identidad de vía**: `idDeVia` (ref o `~nombre`) choca a escala nacional y necesita la región.
- **Incidencias**: el feed de la DGT no cubre Cataluña (SCT) ni el País Vasco (Euskadi). Navarra: `VERIFICAR`.
- **Radares**: el extracto curado de cinemómetros no escala.
- **Voz y búsqueda**: la gramática de Vosk y las castellanizaciones son de Mallorca, y `busqueda.py` solo normaliza castellano y catalán.
- **Canarias**: otra zona horaria en `Sol`, y el MDT va en otro sistema de referencia.

**Qué escala bien**
- Los scripts ya trabajan sobre un PBF y un recuadro, y Geofabrik publica extractos por comunidad.
- El CI es gratis en un repo público: unas 30 horas de runner al mes, dentro de los límites.
- Las notas, el cronometraje, el fantasma y el TTS no dependen de la isla.

## Contrato de regiones v1 (H42–H45)
Fijado por el agente principal (2026-12-02) para que el pipeline de datos y la app encajen.

**Región**
- Es una comunidad autónoma con id `es-<código ISO 3166-2 sin «ES-» en minúsculas>`: `es-ib` (Illes Balears), `es-an`, `es-ct`, `es-pv`, `es-cn`…
- Baleares es una sola región, con Mallorca, Menorca, Ibiza y Formentera.
- El pack base nacional se llama `es-base`.

**Índice**
- Archivo `regiones.json` en cada release de datos, publicado junto al `manifest.json` antiguo, que no se toca.
- Contenido: `{"v":1,"base":{"archivos":[…]},"regiones":[{"id","nombre","bbox":[oeste,sur,este,norte],"contorno":"<polyline 1e5 simplificado>","archivos":[…]}]}`.
- Cada archivo: `{"id","nombre","bytes","sha256","opcional":bool}`.
- Los ids de dato son los de hoy sin sufijo: `mapa`, `valhalla`, `vias`, `vias-notas`, `busqueda`, `pk`, `rejilla`, `cinemometros`, `relieve`, `curvas`, `relays`…
- El nombre de archivo lleva la región: `vias-es-ib.tsv.gz`, `mapa-es-ib.pmtiles`.
- Si un archivo supera 2 GiB, se parte en `<nombre>.part1…N` con un `sha256` por parte.

**Ids con región**
- Los de carretera y celda llevan el prefijo de provincia INE: `es.07.ma-10.c.012`.
- Una carretera que cruza provincias se corta en el límite.

**Compatibilidad**
- Las apps antiguas siguen usando `manifest.json` y los archivos `*-mallorca.*` mientras se publiquen.
- La app nueva usa `regiones.json` y trata a Mallorca como parte de `es-ib`.
- Al actualizar, los datos de Mallorca ya descargados se reaprovechan o se sustituyen por `es-ib` sin perder tramos, viajes ni grupos.

## Alternativas
| Alternativa | Pros | Contras |
|---|---|---|
| Packs por provincia | ~70–100 MB cada uno | ~52 packs que mantener |
| **Packs por comunidad** (elegida) | Menos packs | Andalucía o Castilla y León pasan de 1 GB: trocear cada componente por debajo de 2 GiB |
| Archivo nacional único por peticiones de rango | Un solo mapa | Necesita almacenamiento externo (R2) |

## Recomendación (decidida por Joan)
- Abstracción genérica de región, con packs por comunidad autónoma y un pack base nacional (mapa a poco zoom, red principal de Valhalla e índice de regiones).
- Relieve y curvas opcionales; satélite solo bajo demanda.
- Incidencias de la DGT, el SCT y Euskadi desde el primer día.
- Alojamiento en GitHub Releases.
- Se hace intercalado con lo colaborativo: rejilla y grupo, luego España, luego lo que quede.

## Consecuencias
- **Positivas**: coste cero y el mismo pipeline parametrizado.
- **Negativas**: es el bloque técnico más grande de la app.
  - Hay que montar un mapa con varias fuentes PMTiles.
  - Las rutas entre regiones necesitan que valhalla-mobile acepte una carpeta de teselas (`VERIFICAR` antes de H44).
  - El relieve nacional supone ~15–20 horas de runner y miles de peticiones al IGN (mejor la descarga masiva del CNIG).
- **Seguimiento**: el id de celda de la rejilla lleva la región desde H37 (`es.07.ma-10.c.012`) para no tener que migrar.

## ¿Afecta al producto?
Sí. Joan lo respondió en el chat el 2026-12-02.

## Fuentes
- Informe de Fable 5.2 en la sesión del 2026-12-02, a partir de `rally-copilot-data` (scripts, `datos.yml`, release `datos-2026.12.01-18`) y del código de la app.
