# Abrir el mapa a toda España

> Propósito: preparar la expansión de Mallorca a España por regiones · Audiencia: agente principal y usuario · Actualizado: 2026-12-02 · Relacionado: [DECISIONES.md § H33–H47](../DECISIONES.md#h33h47-tras-usar-la-v180-y-plan-colaborativo-con-fable-2026-12-02), ROADMAP.md § H42–H45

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
