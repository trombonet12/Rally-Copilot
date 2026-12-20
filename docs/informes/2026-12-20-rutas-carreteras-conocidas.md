# Rutas y carreteras conocidas: por qué salen rutas largas y la «de mis rutas» de 1 h 40

> Propósito: investigar el feedback de Joan sobre rutas largas y «Tu camino» · Audiencia: agente principal y Joan · Actualizado: 2026-12-20 · Relacionado: ROADMAP H24, `SelectorPerfiles.kt`, `RutaHabitual.kt`

Solo investigación: no se ha cambiado código, ni compilado, ni hecho commit.

## 1. Resumen

1. Lo que Joan llama la opción de «carreteras conocidas» / «mis rutas» es **«Tu camino»** (`TipoCandidata.TU_CAMINO`, chip aparte en la vista previa). **No es un `PerfilRuta`**: los perfiles son solo `MAS_RAPIDA`, `EQUILIBRADA` y `SINUOSA`. «Tu camino» es el camino habitual calculado desde sus viajes grabados.
2. Las carreteras conocidas **ya se tienen en cuenta dentro de los tres perfiles** (H24, `SelectorPerfiles.conMasConocidas`), con tope del **+10 % de tiempo personal**. No es lo que desvía.
3. **«Tu camino» no tiene ningún tope** de tiempo ni de longitud frente a la rápida. Fuerza la ruta por 3–6 puntos tomados de trazas GPS y Valhalla los visita sí o sí. Una ruta de 30 min puede salir de 1 h 40 min sin que nada la frene. Es la causa más probable del caso de ayer (hipótesis a confirmar con logs, § 5).
4. La sensación de «prioriza las largas» tiene causas separadas (§ 3): las alternativas Equilibrada/Curvas son más lentas **a propósito** (hasta ×1,25 y ×1,6), y «Tu camino» se **preselecciona**.

## 2. Cómo funciona hoy

### 2.1 Alternativas y selector (`data/ruta/`)

- `EnrutadorValhalla.resolver` pide a Valhalla una rápida y tres variantes (`PeticionRuta.kt`): `RAPIDA` (`use_distance=0.2`), `POCAS_AUTOVIAS` (`use_highways=0.3`, sin peajes), `SINUOSA` (sin autovías ni peajes, `top_speed=70`) y `MUY_SINUOSA` (`top_speed=50`). No usa `alternates`.
- `SelectorPerfiles.elegir` escoge una por perfil con topes de duración **relativos a la rápida de Valhalla** (`ruta.tiempoS`):

| Perfil | Tope de duración | Criterio |
|---|---|---|
| Rápida | `FACTOR_CORDURA` 1,6 (solo cordura) | menor `tiempoPersonalS`; solo se aparta de la de referencia si gana ≥ 2 % (`MEJORA_PERSONAL_MIN`) |
| Equilibrada | `FACTOR_MAX_EQUILIBRADA` 1,25 | mejor relación metros de curvas / minutos extra |
| Curvas | `FACTOR_MAX_CURVAS` 1,6 (reintento 2,0) | más metros de curvas |

- Conocidas (H24): `conMasConocidas` coge, entre las admitidas por el perfil y con `tiempoPersonalS ≤ 1,10 ×` el de la elegida, la de **más metros conocidos** (`FACTOR_MAX_CONOCIDAS = 1.10`). Es un **filtro duro + máximo**, no un coste ponderado.
- Metros conocidos: `ViasConocidasDeCarreteras.medir` remuestrea la ruta cada `AgregadoCarreteras.PASO_M` y cuenta los trozos cuya vía OSM está en «Mis carreteras» (`idsConducidos()`).

### 2.2 «Tu camino» (`motor/ruta/RutaHabitual.kt`, `PuntosDePaso.kt`, `AproximacionHabitual.kt`)

1. `ProveedorCaminoHabitualImpl.camino` lee los viajes que **acaban a ≤ 300 m del destino** (`RADIO_DESTINO_M`). Hacen falta ≥ 3 en el mismo camino (`MIN_VIAJES`; coincidencia 85 % de muestras a ≤ 60 m).
2. Toma el viaje representativo y elige **3–6 puntos de paso** (`PuntosDePaso.de`), donde la traza se aparta de la rápida.
3. `NavegacionViewModel.opcionHabitual` → `enrutador.rutaPorCamino` → `EnrutadorValhalla.rutaPorCamino`: **una sola** petición `VarianteRuta.RAPIDA` con esos puntos como locations `type: through`. Sin selector, sin valoración, sin comparar con la rápida.
4. Si no hay 3 viajes iguales, `AproximacionHabitual` fuerza solo el **tramo final común** (≥ 1 km). El primer punto es de paso y Valhalla une el hueco «con la ruta normal».
5. La ruta sale **preseleccionada** (`VistaPrevia.habitualElegida`) mientras Joan no toque otro chip.

## 3. Por qué puede salir una ruta larga

Causas para «Tu camino», en orden de probabilidad. Todas son hipótesis de lectura de código, no probadas.

| # | Causa | Dónde | Efecto |
|---|---|---|---|
| A | **Sin tope de desvío.** Nada compara la duración o longitud de «Tu camino» con la rápida. Se enseña y se preselecciona sea como sea. | `NavegacionViewModel.opcionHabitual` / `rutaPorCamino` | Una ruta de 30 min puede dar 100 min. |
| B | **Los puntos `through` no llevan rumbo ni radio.** Solo el origen lleva `heading`. Un punto de una traza GPS cae en la calzada contraria, un ramal o una vía paralela. Valhalla lo respeta y rodea para pasar por él en el sentido correcto. | `PeticionRuta.punto` (heading solo en `i == 0`) | Bucles o ida y vuelta para «tocar» un punto mal casado. |
| C | **Traza representativa con un rodeo.** Los viajes se agrupan por acabar a ≤ 300 m del destino y parecerse en el 85 % de las muestras; un viaje con parada, recado o vuelta larga puede ser el «central». El origen actual puede quedar a ≤ 1 km de la traza o a ≤ 5 km de su inicio (`RADIO_SALIDA_M`, `forzarInicio`). | `RutaHabitual.recortar` / `representante` | Si la traza sube a un puerto o da una vuelta, la ruta la repite entera. |
| D | **La aproximación fuerza un tramo final aunque el origen esté lejos.** El primer punto (hasta 5 km del origen) es de paso. | `AproximacionHabitual.enganchar` | Rodeo hasta engancharse al tramo final. |
| E | **Tiempo mostrado.** El chip puede enseñar el tiempo de Valhalla o el personal (`aOpcion(tiempoPersonalS)`), pero sin avisar de que es mucho mayor que la rápida. | `VistaPreviaRutas.kt` | Joan solo lo ve al guiar. |
| F | Preselección: `habitualElegida` entra por defecto. | `NavegacionUiState.kt` | Pulsar «ir» sin mirar lleva a la larga. |

Para Rápida, Equilibrada y Curvas, lo que da «más larga que la mejor» es esto:

- **Equilibrada y Curvas son más lentas por diseño** (hasta +25 % y +60 %). Si Joan las elige esperando «la mía pero mejor», se siente un desvío.
- **El 10 % de conocidas se aplica sobre el tiempo personal** y sobre la candidata ya elegida, no sobre la rápida. En Curvas va encima de un tope ya de ×1,6, así que el efecto acumulado puede ser ~×1,76 de la rápida. La variante conocida de Curvas solo acepta candidatas con `curvasM ≥ base`.
- **El 10 % no se mide en distancia.** Una conocida un 10 % más lenta puede ser bastante más larga en km (autovía ↔ comarcal).
- **Costes de las variantes de Valhalla, no del usuario.** `use_highways`, `use_tolls` y `top_speed` son penalizaciones de Valhalla ajenas a «lo conocido»; la candidata «POCAS_AUTOVIAS» puede ser más larga en km para evitar autopista.
- **Conocidas sin peso real.** Entre admitidas gana la de **más metros absolutos**, no la de mayor fracción: favorece rutas largas porque suman más metros conocidos. Es el sesgo directo hacia «más larga» dentro del 10 %.
- **`USE_DISTANCE_DESEMPATE = 0.2`** ya corrigió un caso (Ma-15, 2 km más larga) pero solo para la rápida.

## 4. Diseño propuesto

### 4.1 Producto

- **Quitar «Tu camino» como chip aparte** y que Rápida/Equilibrada/Curvas ya tengan en cuenta lo conocido (decisión de Joan, pendiente de confirmar: ver § 6).
- El camino habitual (`RutaHabitual`) pasa a ser **otra candidata más** del selector, no una opción aparte.

### 4.2 Motor

1. **Conocidas como puntuación ponderada, no filtro + máximo.** Coste por candidata (menor es mejor):
   `coste = tiempoPersonalS × (1 − peso × fraccionConocida)`, con `fraccionConocida = conocidosM / ruta.longitudM` (0–1) y `peso` pequeño (p. ej. 0,10–0,15, parametrizable). Así gana por fracción, no por metros absolutos, y una ruta larga no se beneficia por serlo.
2. **Tope de desvío único, medido contra la rápida personal** (la candidata de menor `tiempoPersonalS`, no la de Valhalla), y aplicado **tras** cualquier bonificación:
   `tiempoPersonalS ≤ rapida × (1 + X %)` **y** `tiempoPersonalS ≤ rapida + Y min`; se aplican las dos y vale la más estricta. Propuesta inicial: X = 10 %, Y = 5 min (para 30 min: 3 min; para 3 h: 5 min). Además `longitudM ≤ rapida.longitudM × 1,25` para el caso «autovía ↔ comarcal».
3. **Aplicarlo a las tres variantes**: la preferencia por conocidas actúa dentro de cada perfil sobre sus candidatas ya admitidas por su tope de perfil; el tope de desvío por conocidas va **además** (no se suma al ×1,25/×1,6).
4. **El camino habitual entra como candidata** de `Candidata` (con `conocidosM` alto por construcción) y pasa por `valoradorRuta` y por los mismos topes. Si no los cumple, se descarta en silencio.
5. **Endurecer los puntos de paso**: cada `through` con `heading` (rumbo de la traza en ese punto) y `radius`/snapping a la vía de la traza (o ajustar el punto a la vía OSM más cercana en el rumbo correcto antes de enviarlo). Reducir a 3 puntos en las zonas de desvío real.
6. **Validar el camino habitual**: descartar un camino cuya longitud sea > 1,3 × la de la rápida o con un viaje central que se aleje > N km de la rápida en algún punto, y excluir viajes con paradas largas o bucles (relación longitud real / distancia en línea recta).
7. **Registro**: ampliar la línea de diagnóstico con `rapida_s`, `elegida_s`, `rapida_m`, `elegida_m`, `fraccion_conocida`, `tope_aplicado` y, en habitual, `pasos=N`, `habitual_s`, `habitual_m`, para poder comparar sin coordenadas.

### 4.3 Tests (TDD, en `motor/` y `app/src/test`)

`SelectorPerfilesTest` (puro) y `RutaHabitualTest`:

1. Una candidata con muchos conocidos pero > tope de desvío **no** gana, en Rápida, Equilibrada y Curvas.
2. De dos candidatas dentro del tope, gana la de mayor **fracción** conocida, aunque la otra sume más metros.
3. Sin historial (`conocidosM = 0` en todas) el resultado es idéntico al de hoy (regresión de H24).
4. Caso real: rápida 30 min, habitual 100 min → la habitual no se ofrece y la elegida está ≤ +10 %/+5 min.
5. Tope doble: 30 min → manda el de minutos; 3 h → manda el de porcentaje.
6. Tope de longitud: ruta con tiempo dentro del tope pero +40 % de km se descarta.
7. No se enseña la misma ruta dos veces cuando el habitual coincide con una de las variantes (`ComparadorRutas`).
8. `PeticionRuta.json`: los `through` llevan `heading`/`radius` (test de JSON).
9. `RutaHabitual`: traza con bucle o rodeo no se elige de representante; `PuntosDePaso` no emite puntos en la calzada contraria (fixture sintético).
10. Cálculo: `coste` determinista con `peso = 0` equivale al comportamiento actual.

Para el cálculo con Valhalla real haría falta un caso de integración con la traza real del móvil (§ 5), reproducible como fixture sin coordenadas privadas (o con la traza ya en `docs/rutas/`).

## 5. Datos que hacen falta del móvil (Poco F3, por adb)

Los saca **Trombito Local** cuando Joan esté en casa y con el móvil por USB. Paquete de la app: `app.trombito.rallycopilot` (la `.dev` añade el sufijo `.dev`). El registro y la copia están en la carpeta externa de la app (`getExternalFilesDir(null)`), según la preferencia ya registrada de no exportar a mano.

```bash
adb devices
D=/sdcard/Android/data/app.trombito.rallycopilot/files
mkdir -p ~/logs-poco && cd ~/logs-poco
adb pull $D/registros/rally.log .
adb pull $D/registros/rally.1.log .          # rotado, si existe
adb pull $D/copias/rally-ultima.zip .
adb shell ls -l $D/copias $D/registros
```

1. **`registros/rally.log` y `rally.1.log`**: filtrar el día de ayer (2026-12-19) por la etiqueta `Diagnostico`:
   - `habitual trazas=N validas=N grupo=N [aprox=Nkm]`: si salió por el camino entero o por aproximación.
   - `habitual error=sin_datos|sin_ruta`.
   - `eleccion candidatas=N elegida=I perfil=… personal_s=… factor=… paradas_s=… incidencias_s=…`: duración de la elegida y de qué se compone.
   - Comando: `grep -h "Diagnostico" rally.1.log rally.log | grep -E "^2026-12-19" | grep -E "habitual|eleccion"`.
   - Hoy **no** se registran la duración y los km de «Tu camino» ni la de la rápida con los que compararla; con eso sale solo `trazas/validas/grupo`. Si el registro no basta, instalar una versión con el registro ampliado (§ 4.2.7) y repetir.
2. **`copias/rally-ultima.zip`** (base de datos Room): contiene el SQLite. Descomprimir y consultar con `sqlite3` (nombre del `.db` a confirmar al abrir el zip):
   - `recorrido`: `id, inicioMs, finMs, distanciaM, destinoNombre, tiempoPrevistoS, llegado, llegadaEstimadaS`. El viaje de ayer: `SELECT * FROM recorrido ORDER BY inicioMs DESC LIMIT 5;` (`tiempoPrevistoS` ≈ 6000 s si se guió por la larga).
   - `recorrido_punto`: `recorridoId, orden, lat, lon, tiempoMs, velocidadMs`. Es la traza de ayer; con ella se reconstruye la ruta guiada.
   - `guiado_pendiente` (una fila): puntos de paso con que se guió (si ayer se guió con «Tu camino»).
   - Para ver qué viajes alimentan «Tu camino» al destino de casa: `SELECT id, inicioMs, distanciaM, destinoNombre FROM recorrido WHERE destinoNombre LIKE '%casa%' ORDER BY inicioMs DESC LIMIT 30;` y sus `recorrido_punto` (hasta 30 viajes, `MAX_VIAJES`).
3. **Dato que solo Joan sabe**: qué chip estaba elegido (si dejó «Tu camino» preseleccionado), el origen aproximado y el destino de ayer (para elegir el viaje en `recorrido`).
4. Con esas trazas, un test de `RutaHabitual.analizar` sobre los viajes a casa debe reproducir los puntos de paso y, pidiendo la ruta a Valhalla con ellos, la duración de 1 h 40.

Antes de sacar nada, confirmar que el interruptor «Copia automática» estaba activo (el registro no escribe si está apagado) y que la API del móvil es ≥ 30 (si no, la carpeta externa no se usa). No se han leído secretos ni se pide ninguno.

## 6. Preguntas de producto (no decididas; para QUESTIONS.md)

1. **¿Qué pasa con el chip «Tu camino»?**
   - (a) Quitarlo del todo; lo conocido solo pondera las tres rutas. **Recomendado.**
   - (b) Quitarlo como chip, pero el camino habitual entra como candidata del selector con el mismo tope.
   - (c) Dejarlo como chip, con tope y aviso de «+X min».
   Recomendación: (b) (equivale a lo que pide Joan y no pierde un camino habitual bueno); (a) si prefiere la simplicidad.
2. **Valor del tope de desvío por conocidas.**
   - (a) +10 % de tiempo y +5 min como máximo (el 10 % de hoy, ahora con tope en minutos). **Recomendado.**
   - (b) +15 % y +8 min (más agresivo con lo conocido).
   - (c) +5 % y +3 min (casi solo desempata).
3. **¿Tope también en kilómetros** (p. ej. ≤ +25 % de distancia)? Sí (recomendado) / No.
4. **Equilibrada y Curvas**: ¿mantener sus topes de ×1,25 y ×1,6 sobre la rápida, o aplicarles un tope de minutos absolutos (p. ej. +15 / +30 min)? Recomendación: tope de minutos además del factor: 30 min ×1,6 son 48 min; 3 h ×1,6 son casi 5 h.
5. **¿Preselección de ruta?** Hoy «Tu camino» sale elegida. Recomendación: preseleccionar siempre la Rápida (con conocidas ya ponderadas).
6. **Aviso visual** cuando la ruta elegida sea más lenta que la más rápida (p. ej. «+4 min») en el chip. Sí (recomendado) / No.
