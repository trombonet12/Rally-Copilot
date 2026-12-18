# Glosario de copiloto (notas de rally)

> Propósito: fijar qué frases genera el motor de notas, cuándo salen y con qué umbral · Audiencia: agente principal, Joan y quien calibre o revise las notas (H3, H11) · Actualizado: 2026-12-18 · Relacionado: docs/DECISIONES.md § Notas de rally, § H33–H47, § v2.0, § v2.2, docs/investigacion/notas-de-rally.md (histórica), docs/arquitectura.md

## Resumen
Este glosario describe lo que **de verdad** produce `motor/` (paquete `notas`) en v1.2.0, no un borrador: cada frase, su condición y un ejemplo real de los goldens `motor/src/test/resources/notas/ma-2141-hoja.txt` y `ma-10-hoja.txt`. Una nota tiene la forma `[cuidado,] [avisos unidos,] dirección grado [modificadores] [sobre puente] [, distancia]`, con dirección siempre primero. Desde H13 el grado sale **solo del giro total de la curva** (ángulo), y desde H14a las curvas se detectan **por rumbo**; el radio solo sirve para «cierra», «abre», la escuadra, la horquilla cerrada y el encadenado. Las decisiones y su motivo están en `docs/DECISIONES.md § Notas de rally` (2026-11-03 y 2026-11-06): aquí no se copian. Los umbrales son calibrables y los números de este documento son los valores por defecto del código; si cambian, manda el código.

Al final hay un apartado con los términos de la 2.x (tramos, grupos, sesión en vivo, regiones y cuaderno), que no son frases del motor de notas pero se usan en la app y en los documentos.

Los goldens llevan al final de cada línea una anotación `[ángulo° R radio m]` que **no** se canta: sirve para revisar la nota a ojo.

```mermaid
flowchart LR
    C[Curvas por rumbo: DetectorCurvas] --> G[GeneradorNotas: grado por ángulo, escuadra, modificadores, distancia]
    R[Velocidad de referencia: límite o clase de vía] --> G
    G --> P[Precaucion: cuidado]
    V[Vías, rasantes, cruces] --> A[ExtractorAvisos]
    A --> E[Ensamblado: avisos unidos, sobre puente]
    P --> E
    E --> H[HojaNotas]
    H --> S[SelectorNotas: 3 siguientes y anticipación]
```

## Forma de la frase de una curva

| Parte | Regla | Fuente |
|---|---|---|
| `cuidado,` | Si la nota lleva marca de precaución, o un aviso «cuidado» (resalto, badén, cuidado) va unido. Las bandas sonoras no llevan «cuidado» suelto. Va siempre primero y se dice una sola vez. | `Precaucion.marcar`, `ElementoHoja.DeNota.frase` |
| Avisos unidos | Avisos a menos de 20 m antes de la nota, también dentro de una cadena «y». Excepción: un cambio de rasante dentro de una cadena «y» se descarta. Ej.: «rasante, derecha tres». | `Ensamblado.unir` (`UNION_MAX_M` = 20) |
| Dirección | «izquierda» o «derecha». Siempre primero. | `FrasesNota.giro` |
| Grado | «uno» a «seis» (en palabras) según el ángulo girado (§ Grados por ángulo), o la palabra simplificada (§ Notas simplificadas). Horquilla: sin grado. Escuadra: la palabra «escuadra» en lugar del grado. | `FrasesNota.giro`, `FrasesNota.enPalabras` |
| Modificadores | `larga` o `muy larga`, luego `cierra` o `abre`; o solo `escuadra`. | `GeneradorNotas.modificadores` |
| «sobre puente» | Un puente que cae dentro del arco de la curva; se canta al final de la nota, antes de la distancia. | `Ensamblado.unir` (`sobrePuente`) |
| «sobre rasante» | Un rasante (cresta) que cae dentro del arco de la curva se canta igual al final de la nota, después de «sobre puente» si lo hay, sin romper la cadena «y». Ej.: «derecha cuatro larga abre sobre rasante y». | `Ensamblado.unir` (`sobreRasante`) |
| Distancia | `, y el número en palabras` si el hueco hasta la siguiente no va unido. Ej.: «, cincuenta». | `GeneradorNotas.distanciaA` |
| «y» | Sin distancia cuando la nota va unida a la siguiente. El motor no escribe la «y» en la frase de la hoja; la añade el test de los goldens (`HojaNotasRealTest`). `FrasesNota.secuencia` une con « y » o separa con «. » para la voz. | `Nota.unidaConSiguiente`, `FrasesNota.secuencia` |

Horquilla: «horquilla izquierda» o «horquilla derecha», con `larga` o `muy larga` si el arco lo pide. Sin grado y sin `cierra` ni `abre`. Escuadra: «izquierda escuadra» o «derecha escuadra» (§ Escuadra); no lleva grado, `larga` ni `cierra`/`abre`.

### Ejemplos reales de curvas (goldens)

| Frase del golden | Qué muestra | Golden |
|---|---|---|
| `460 m  izquierda cinco, treinta  [39° R89 m]` | 39° es grado 5; distancia 30 m a la nota siguiente | ma-2141 |
| `585 m  derecha seis, cien  [17° R158 m]` | 17° es grado 6 («casi recta»), distancia 100 m | ma-2141 |
| `885 m  izquierda seis y  [12° R250 m]` | Grado 6 unido («y») a la siguiente | ma-2141 |
| `1150 m  izquierda tres, cincuenta  [99° R27 m]` | 99° es grado 3 | ma-2141 |
| `1770 m  derecha cuatro cierra y  [79° R28 m]` | Modificador «cierra», unida | ma-2141 |
| `1830 m  izquierda tres muy larga y  [119° R135 m]` | «muy larga» por arco (≥ 200 m), no por ángulo | ma-2141 |
| `290 m  izquierda cuatro larga abre, cuarenta  [65° R247 m]` | «larga» y «abre» juntos, con distancia | ma-2141 |
| `140 m  cuidado, derecha uno larga cierra sobre puente y  [163° R51 m]` | Precaución por «uno» que cierra, «larga», «sobre puente», unida | ma-2141 |
| `1385 m  cuidado, horquilla izquierda y  [177° R11 m]` | 177° con arco corto y radio pequeño: horquilla cerrada (§ Horquilla), sin «cierra» | ma-2141 |
| `32260 m  cruce, stop, izquierda escuadra, cuarenta  [107° R15 m]` | Esquina de ~90° corta y cerrada: escuadra, sin grado ni «abre»; el cruce y el stop del arco se cantan delante (§ Escuadra) | ma-10 |
| `1560 m  cuidado, horquilla derecha, cincuenta  [195° R13 m]` | Más de 180°: horquilla, sin grado, con distancia | ma-2141 |
| `3185 m  cuidado, puente, horquilla derecha larga y  [265° R19 m]` | La corbata: puente unido antes de la horquilla, «larga», unida | ma-2141 |
| `4865 m  horquilla derecha muy larga y  [192° R148 m]` | Horquilla «muy larga» (arco ≥ 200 m), sin «cuidado» | ma-2141 |
| `9605 m  izquierda cuatro larga abre sobre puente, cincuenta  [69° R102 m]` | «sobre puente» dentro del arco, con distancia | ma-2141 |
| `8010 m  cuidado, izquierda dos larga abre, ciento veinte  [126° R157 m]` | «ciento veinte» (120 m) | ma-2141 |
| `6450 m  derecha seis, ciento cincuenta  [20° R120 m]` | «ciento cincuenta» (150 m) | ma-2141 |
| `0 m  cruce, izquierda seis y  [29° R65 m]` | Aviso «cruce» unido a la nota | ma-10 |
| `990 m  ceda el paso, izquierda cinco, cien  [46° R33 m]` | Aviso «ceda el paso» unido, con distancia | ma-10 |
| `7955 m  cuidado, resalto, izquierda seis y  [22° R137 m]` | «Resalto» unido tras «cuidado» | ma-10 |

Los goldens vigentes contienen cuatro «escuadras» (ma-2141: 3760 y 9170 m; ma-10: 25060 y 32260 m) y cinco horquillas cerradas de menos de 180° (ma-2141: 1385, 3875, 4720, 5155 y 6180 m); su regla se cubre además con `EscuadrasTest` y los tests de `GeneradorNotas`.

## Grados por ángulo

Desde H13 (v1.1.0, 2026-11-03) el grado depende **solo del giro total** de la curva, no del radio ni de la velocidad de la vía (`TablaGrados.gradoPorAngulo`). La decisión, la petición de Joan y la escala que sustituye (radio y velocidad de referencia, de H3) están en `docs/DECISIONES.md § Notas de rally` (2026-11-03).

| Ángulo girado | Nota |
|---|---|
| menor de 10° | No se canta (`anguloMinimoGrados`) |
| 10° a 30° | 6 (casi recta) |
| 30° a 60° | 5 |
| 60° a 90° | 4 |
| 90° a 120° | 3 |
| 120° a 150° | 2 |
| 150° a 180° | 1 (la más cerrada), salvo la horquilla cerrada (§ Horquilla) |
| más de 180° | Horquilla (sin grado) |
| 165° a 180°, arco ≤ 75 m y radio mínimo ≤ 12 m | Horquilla (sin grado) |

En el límite exacto gana el número mayor: 30° es 6, 60° es 5, 180° es 1 y 181° es horquilla (salvo la horquilla cerrada de arriba). El radio ya no cambia el grado: una curva de 40° sale «cinco» aunque su radio sea de 20 m.

### Escuadra

Cualquier giro de unos 90° con un **radio real de unos 15 m o menos** es una escuadra: una curva de **75° a 110°** con arco de **65 m o menos**, radio mínimo de **20 m o menos** y radio central de **27 m o menos** (arco y radios son los de la traza ya suavizada, ver abajo) se canta «derecha escuadra» o «izquierda escuadra» (`Modificador.ESCUADRA`). Cuenta como grado 3 para las notas y como **grado 1** para la precaución (salto de grado, rasante antes, cambio de rasante en el arco) y para pasar delante un stop o cruce (§ Dentro del arco de una curva); en las notas simplificadas es «muy cerrada»; no lleva «larga» ni «cierra»/«abre». Una curva de unos 90° más abierta (R real de unos 20 m o más, es decir, radio mínimo medido de más de 20 m, o arco de más de 65 m) sigue siendo un 3 o un 4 normal. Los valores salen de medir sobre la traza suavizada (sigma 10 m), que reparte el giro: una esquina de 90° perfecta mide 50 m de arco y 13 m de radio mínimo, una curva redondeada de R 15 m, 60 m y 19 m (escuadra), y una de R 20 m, 70 m y 22 m (no); con los umbrales primeros (30 m y 15 m) la escuadra era inalcanzable. Nunca se canta dentro de una rotonda (§ Rotondas y picos del GPS). Se reconoce también por voz (`InterpreteOrdenes`; H14a la da por resuelta, VERIFICAR con la prueba en coche).

### Horquilla

Más de 180° de giro, **o bien 165° a 180° con arco de 75 m o menos y radio mínimo de 12 m o menos** (la horquilla cerrada: una de verdad sale de la traza suavizada con 170–180°, 40–70 m de arco y radio mínimo de 4–9 m, y un 180° perfecto mide 179,7°, justo bajo el corte antiguo): «horquilla izquierda» o «horquilla derecha», sin grado. Una curva de 165–180° más abierta (arco largo o radio mayor de 12 m, p. ej. las uno largas de la Ma-10) sigue siendo un uno. Puede llevar «larga» o «muy larga» (por arco) pero nunca «cierra» ni «abre». Nunca se canta dentro de una rotonda (§ Rotondas y picos del GPS). Ejemplo: `3185 m  cuidado, puente, horquilla derecha larga y  [265° R19 m]`.

### Cómo se detectan las curvas (H14a)

Desde H14a (v1.2.0) `DetectorCurvas` segmenta la traza **por rumbo**, no por radio: ya no exige un radio menor de 400 m para abrir una curva. El zigzag se filtra con una inversión de 4°, las rachas casi rectas separan y recortan curvas, el mínimo es 5° en el detector y 10° en el generador, y el radio tiene tope de 10 km. Los parámetros y los resultados medidos en la traza real de Joan están en `docs/DECISIONES.md § Notas de rally` (2026-11-06). Consecuencia: cualquier giro de 10° o más acaba cantándose, y en rectas no salen notas.

### Rotondas y picos del GPS

- **Rotondas:** `ExtractorAvisos` sabe qué tramos de la ruta van por una vía con `junction=roundabout` o `circular` (también la etiqueta de `vias-notas`) o pasan a 15 m o menos de un nodo `mini_roundabout` de una vía de la ruta (si los datos lo traen; no se confirma que `rally-copilot-data` lo emita, y sin anillo no tiene salida: solo «rotonda»), y los expone en `AvisosRuta.rotondasM`. `GeneradorHoja` descarta **cualquier curva cuyo arco se solape, aunque sea en parte, con una rotonda**: dentro nunca se canta horquilla, escuadra ni grado, y se canta el aviso «rotonda» con su salida, como un copiloto: «rotonda, tercera salida» (`Aviso.salidaRotonda`, calculada con `GrafoVias.ordinalSalidaRotonda`, el mismo recuento que la navegación; sin anillo en los datos, solo «rotonda»). Sin datos de vías (sin contexto) no se conocen las rotondas y no se aplica.
- **Picos del GPS:** `Remuestreo` descarta antes de remuestrear un punto aislado que se aparta 10 m o más del eje de sus vecinos, cuando estos están a 40 m o menos entre sí y, sin ese punto, la traza sigue recta (giros en los vecinos de 25° o menos). Una esquina o una horquilla de verdad, aunque tenga pocos puntos, no cumple lo último. Las distancias de la traza siguen siendo las de la polilínea original. Antes un punto a 25 m del eje daba una escuadra falsa de 102° entre dos curvas de unos 50°.

### Qué sigue dependiendo del radio

El radio y la **velocidad de referencia** (vRef: el límite de la vía o, sin él, el de su clase) ya no deciden el grado, pero se usan para:

- **«Cierra» y «abre»:** los grados de entrada y de salida se calculan de los radios con `TablaGrados.grado(radio, vRef)`: con vRef, bandas relativas `r = v_curva / vRef` de 0,45 / 0,60 / 0,72 / 0,86 / 1,0; sin vRef, umbrales absolutos de 45 / 65 / 85 / 110 / 140 km/h. La velocidad de curva es `v_curva = √(μ·g·R)·3,6·factor` (μ = 0,6 por defecto).
- **Encadenado con «y»** (§ Distancias) y perfil de velocidad.
- **Velocidad de referencia por clase** (si la vía no tiene `maxspeed`), en `VelocidadReferencia`, `app/.../data/notas/GeneracionHoja.kt`: `motorway` 120, `trunk`/`primary`/`secondary`/`tertiary` 90, `unclassified` 70, `residential` 50, `living_street` 20 km/h; las `*_link` heredan la de su vía; otras clases, sin referencia. Son estimaciones (VERIFICAR, QUESTIONS).
- **Calles:** `GeneradorHoja.generar` no genera notas de curva cuya velocidad de referencia al inicio sea ≤ 30 km/h (`sinCurvasHastaKmh`); sin referencia no se descarta ninguna. Los goldens no lo aplican (se generan sin referencia).

## Modificadores

| Modificador | Condición (código) | Frase |
|---|---|---|
| Escuadra | Ángulo 75–110°, arco ≤ 65 m, radio mínimo ≤ 20 m y radio central ≤ 27 m; no en una rotonda. Excluye a los demás | «escuadra» (sustituye al grado) |
| Larga | Longitud de arco (fin − inicio) ≥ 100 m | «larga» |
| Muy larga | Arco ≥ 200 m. Sustituye a «larga» | «muy larga» |
| Cierra | Grado ≤ 4; arco ≥ 40 m; grado de salida < grado de entrada; R entrada / R salida ≥ 1,4 | «cierra» |
| Abre | Grado ≤ 4; arco ≥ 40 m; grado de salida > grado de entrada; R salida / R entrada ≥ 1,6 | «abre» |

- «Larga» y «muy larga» van por **longitud de arco**, no por ángulo (cambio de H13): una curva de 119° es «muy larga» si su arco pasa de 200 m (`1830 m  izquierda tres muy larga y  [119° R135 m]`).
- Los grados de entrada y de salida de «cierra»/«abre» salen de los radios de entrada y de salida, con la misma vRef (§ Qué sigue dependiendo del radio).
- Orden: primero larga/muy larga, luego cierra/abre (orden del enum `Modificador`). Como máximo sale una de cada pareja.
- Las horquillas pueden llevar «larga» o «muy larga», pero nunca «cierra» ni «abre».

## Distancias

- El hueco es el de `finM` de una curva a `inicioM` de la siguiente, redondeado **hacia abajo** a esta lista: 10, 20, 30, 40, 50, 60, 70, 80, 100, 120, 150, 200, 250, 300, 400, 500, 600, 700, 800 metros.
- Se cantan en palabras con `enPalabras` (0–999): «cincuenta», «cien», «ciento veinte», «doscientos cincuenta», «seiscientos». Un hueco mayor de 800 m se canta «ochocientos».
- **Unida** («y», sin distancia) si el hueco es < 20 m **o** < 1 s a la velocidad de la curva (topada a 130 km/h), con `min(v_curva, vRef)` si hay referencia. El último de la ruta no lleva distancia.

## Avisos

Avisos de `ExtractorAvisos` (`TipoAviso`). Se cantan solos o unidos a una nota. Dos del mismo tipo a menos de 30 m se reducen a uno (`sinDuplicados`).

| Frase | Origen | Cuándo sale | Ejemplo real (golden) |
|---|---|---|---|
| puente | `bridge` distinto de `no` en una vía de la ruta, y solo si la vía por la que va la ruta es el puente (no cuando otra carretera pasa por encima). Se avisa si el tablero continuo mide ≥ 40 m (suma de tramos contiguos con `bridge`, un aviso al inicio) o si la vía tiene nombre de agua o torrente (`torrent`, `riera`, `riu`/`río`, `barranc`, `canal`). Un `layer` negativo no cuenta. El cruce de agua real queda pendiente de ampliar el pipeline de datos (VERIFICAR) | Al empezar el tramo de puente. Si cae dentro del arco de una curva, sale como «sobre puente» al final de la nota | ma-10 `745 m  puente`; ma-2141 `9605 m  izquierda cuatro larga abre sobre puente, cincuenta` (VERIFICAR: los goldens pueden cambiar con esta regla) |
| túnel | `tunnel` distinto de `no` ni `culvert` | Al empezar el tramo de túnel | ma-10 `9535 m  túnel` |
| rotonda | `junction=roundabout` | Al empezar el tramo; los cruces a 25 m o menos antes de una rotonda no salen | Sin ejemplo en los goldens |
| estrecha | `lanes=1` en vía de doble sentido, o `width` < 5 m | Al empezar el tramo | Sin ejemplo en los goldens |
| resalto | Nodo `bump`, `hump`, `table`, `cushion`, `chicane`, `choker`, `speed_bump`, `speed_hump`, `speed_table` o `yes` (`traffic_calming=yes`, sin tipo concreto), solo si es de una vía que la ruta sigue en ese tramo (ver «Nodos de aviso» abajo). `rumble_strip` **ya no es resalto** (ver «bandas sonoras»); `island` no se avisa. No existe «sobre resalto»: el resalto se canta suelto o unido tras «cuidado» (`cuidado, resalto, izquierda seis y`); solo el puente y la rasante tienen coletilla «sobre». Frase «cuidado, resalto» (la palabra «resalto» si va unido) | En el nodo | ma-2141 `12386 m  cuidado, resalto`; ma-10 `7955 m  cuidado, resalto, izquierda seis y` |
| bandas sonoras | Nodo `rumble_strip` o `rumble_strips` (`TipoAviso.BANDAS_SONORAS`), con las mismas reglas de nodo que el resalto. Aviso propio, sin «cuidado» suelto; unido a una curva: `bandas sonoras, izquierda seis y`. Varias seguidas se cantan «cuidado, grupo de dos bandas sonoras». Canal ALERTAS | En el nodo | ma-10 `7578 m  bandas sonoras`; `7955 m  bandas sonoras, izquierda seis y` |
| cuidado, badén | Nodo `dip` o `ford`. Frase «cuidado, badén» (unido: «cuidado, badén», una sola vez) | En el nodo | Sin ejemplo en los goldens |
| paso a nivel | Nodo `level_crossing` o `railway_crossing` | En el nodo | ma-10 `1024 m  paso a nivel` |
| stop | Nodo `highway=stop`, solo si es de nuestra vía (ver abajo) | En el nodo | ma-10 `7876 m  stop`; ma-2141 `5 m  stop` |
| ceda el paso | Nodo `give_way`, solo si es de nuestra vía (ver abajo) | En el nodo | ma-10 `322 m  ceda el paso` |
| semáforo | Nodo `traffic_signals`, solo si es de nuestra vía | En el nodo | Sin ejemplo en los goldens |
| paso de peatones | Nodo `crossing` o `crossing:<valor>` (de `highway=crossing` / `crossing=*`, salvo `no` y `unmarked`), solo si es de nuestra vía. Varios seguidos a 250 m o menos se cantan «grupo de tres pasos de peatones» (con el número). Cuenta 3 s de espera en `PenalizacionParadas`; no lo canta el modo simplificado. **`vias-notas` aún no trae estos nodos** (ver `rally-copilot-data`, `scripts/vias_notas.py`: `highway=crossing` se descarta); sin ellos no sale ninguno | En el nodo | Sin ejemplo en los goldens |
| cruce | Nodo del grafo que es cruce (3 o más ramas) con una rama de rango ≥ unclassified o giro > 30° (`GrafoVias.cruces`, docs/DECISIONES.md § calibración de notas (H3)), fuera de rotondas. Desde H14a no se avisa si la ruta va por `motorway`, `trunk` o `*_link`, ni si las demás ramas son `*_link` (docs/DECISIONES.md § Notas de rally, 2026-11-06) | En el cruce | ma-2141 `10797 m  cruce`; ma-10 `0 m  cruce, izquierda seis y` |
| rasante | Cresta del perfil MDT05: pendiente de subida ≥ 4 % seguida de bajada ≤ −2 % en 60 m (`pendienteSubidaCrestaPct`, `pendienteBajadaCrestaPct`, `ventanaCrestaM`) | En la cresta | ma-2141 `2570 m  izquierda cuatro larga abre sobre rasante y` (dentro de la curva) |
| cambio de rasante | Solo convexo: la pendiente baja ≥ 8 puntos en menos de 40 m (`variacionCambioPuntos`, `ventanaCambioM`). No sale si la racha contiene una cresta | En el cambio | ma-10 `3333 m  cambio de rasante` |
| compresión | Vaguada cóncava marcada, simétrica del cambio de rasante: la pendiente sube ≥ 10 puntos en menos de 40 m (`variacionCompresionPuntos`, `ventanaCompresionM`). Umbral propio, más exigente que el convexo (8) para no avisar vaguadas suaves del MDT. Medido sobre las cuatro rutas de `docs/rutas/` con el MDT real: el ruido llega a 8–9,5 puntos y las vaguadas marcadas a 10 o más, así que 10 se queda; con 8 saldrían 12 solo en la Ma-10. Con 10 y con el perfil limpio (abajo) salen 4 en la Ma-10 y 3 en la Ma-2141 (3283, 4193 y 12653: bajadas a torrentes con puente, que antes se descartaban por estar a menos de 45 m de la entrada) | En la vaguada | ma-10 `9838 m  compresión`; ma-2141 `12653 m  compresión` |
| salto | Cresta con caída de pendiente ≥ 20 puntos en menos de 30 m (`variacionSaltoPuntos`, `ventanaSaltoM`) | En la cresta | Sin ejemplo en los goldens (los «saltos» de la Ma-2141 y la Ma-10 eran escalones del MDT bajo túneles y puentes) |
| cuidado | `hazard=*` de la vía, nodo `hazard:*`, o `hazard:curve` sin nota a 30 m (suelto) | En el punto | Sin aviso suelto «cuidado» en los goldens; sale junto a notas como «cuidado,» |

- **Rasantes:** prioridad salto > rasante > cambio de rasante = compresión (a igual prioridad gana la primera). Dos rasantes a menos de 60 m (`separacionM`) se quedan con la de mayor prioridad. Antes de detectar se **limpia el perfil del MDT** (`LimpiezaAlturas`): en vez de descartar rasantes alrededor de un puente o de un escalón (se perdían las reales junto a ellos), la altura mala se **interpola** entre las muestras buenas de los lados y se detecta con normalidad. Es mala (1) la de un **escalón**: una muestra de 5 m con más de 1,25 m de desnivel respecto a la anterior (más del 25 % de pendiente, imposible en una carretera de Mallorca, donde el máximo ronda el 12 %: hueco, borde de un desmonte o el tablero de un puente que el MDT05 lee en vez del suelo; la Ma-15 bajo un paso superior daba un «salto» a los 4367 m); los escalones a 40 m o menos forman un racimo que se interpola con 10 m de margen, y si queda un desnivel que se quede (más del 6 % de la distancia, quitada la pendiente de la carretera) el margen crece hasta 60 m; y (2) la de un **puente, túnel o vía con `layer` corto** (menos de 80 m: el tablero sobre un torrente), interpolada entre sus orillas. Una estructura larga conserva su perfil. Ya no hay junta de 45 m alrededor de las estructuras. El umbral era del 35 % y se bajó al 25 % (decisión de Joan, 2026-12-13): con él el descenso del 23 % de la Ma-2141 junto al puente de 12665 m, que era un fallo del MDT, deja de dar el cambio de rasante de 12578 m; también salen de la hoja el cambio de rasante de 9613 m y la compresión de 3203 m de la Ma-2141 y el cambio de 6708 m de la Ma-10, y entra la compresión de 17443 m de la Ma-10. Las rasantes reales de la Ma-10 no cambian. Efecto en las rutas de `docs/rutas/`: desaparecen los 3 saltos falsos (Ma-15, Ma-10 y Ma-2141) y 7 cambios de rasante de la Ma-2141; el cambio de rasante a 15 m o menos de un resalto, badén o bandas sonoras se descarta (es el propio resalto leído por el MDT: ma-10 `8158 m`).
- **Nodos de aviso (resalto, badén, stop, ceda, semáforo, paso de peatones, paso a nivel, cuidado, cruce, mini rotonda):** un nodo solo cuenta si es vértice de una vía que la ruta sigue **en ese punto** (las vías que las muestras de la ruta siguen a ±15 m del nodo, con la continuidad de nivel y de conexión de `AlturasRuta.ViaDeMuestras`). No basta con que la ruta toque esa vía en otro sitio (el resalto de la vía de servicio paralela) ni con que caiga en planta sobre ella (la rotonda elevada sobre la autovía: si la autovía está partida en dos vías bajo la rotonda, la siguiente es la que continúa de la anterior, no la rotonda). Un nodo que no es vértice de ninguna vía (un camino que los datos no traen) solo cuenta a 6 m o menos de la ruta; el límite de proyección de los demás es 12 m.
- **Grupos:** avisos consecutivos del mismo tipo a 250 m o menos se cantan una vez, con cuántos son en palabras: «grupo de dos semáforos», «cuidado, grupo de tres resaltos, en trescientos» (`GrupoAvisos.frase`; los resaltos, badenes y bandas sonoras llevan «cuidado» delante y la distancia va tras una coma para que no se confunda con el número). Para pantalla, la forma corta («3 resaltos», `GrupoAvisos.fraseCorta`). Aplica a resaltos, badenes, bandas sonoras, semáforos, pasos de peatones y cruces. **Las rasantes y los cambios de rasante no se agrupan**: cada cresta ciega se canta en su sitio.
- **Unión:** los avisos a menos de 20 m antes de una nota se cantan con ella: «cuidado, resalto, izquierda seis y» (ma-10 `7955 m`). Dentro de una cadena «y», un cambio de rasante se descarta; los demás avisos (también la compresión: «compresión, derecha cuatro») se unen igual.
- **Dentro del arco de una curva:** un puente se canta «sobre puente» y un rasante «sobre rasante» al final de la nota; un cambio de rasante que cae en el arco de una nota de grado 2 o menos, de una escuadra o de una horquilla se descarta (artefacto del MDT en una curva cerrada; en una de grado 3 o más sigue sus reglas normales). Un **stop, ceda el paso o cruce** que cae en los primeros 40 m del arco de una horquilla, una escuadra o una nota de grado 1–2 se canta **delante** de ella: `32260 m  cruce, stop, izquierda escuadra, cuarenta  [107° R15 m]` (ma-10; antes sonaba la escuadra y después el cruce y el stop).
- Los avisos que no se unen salen sueltos, en su posición.

## Precaución («cuidado,»)

Marcas generosas a propósito (docs/DECISIONES.md § Respuestas de Joan a QUESTIONS.md (2026-10-28)). Una nota lleva «cuidado,» si cumple **una** de estas (`Precaucion.marcar`):

| Motivo | Umbral |
|---|---|
| Cierra fuerte | Grado 1–2 y «cierra» (la escuadra cuenta como grado 1, aunque nunca cierra) |
| Rasante antes | Grado 1–3, escuadra u horquilla, con rasante, salto o cambio de rasante en los 60 m anteriores |
| Salto de grado | Dos o más grados más cerrada que la nota anterior (la horquilla vale 0 y la escuadra 1), a menos de 150 m de ella, y sin horquilla a menos de 400 m antes de la nota |
| Horquilla tras recta | Horquilla tras más de 300 m sin curva |
| Peligro en la curva | `hazard:curve` a 30 m o menos de la curva |

Un aviso «cuidado» unido a una nota que ya lleva «cuidado,» no se repite: la frase lo dice una sola vez, al principio.

Ejemplos: ma-2141 `140 m  cuidado, derecha uno larga cierra sobre puente y` y `3445 m  cuidado, derecha dos larga cierra y` (cierra fuerte); ma-2141 `4180 m  cuidado, izquierda uno y` (rasante antes: un cambio de rasante a 47 m, que ya no se canta porque cae dentro del arco de la horquilla anterior pero sigue marcando el «cuidado»).

## Notas simplificadas

Modo «simplificada» (Ajustes): el grado se canta como palabra (`GradoSimplificado`); dirección, horquilla, modificadores, sobre puente, sobre rasante, distancias y avisos se mantienen. Además filtra qué se canta (decisión de Joan, 2026-11-08: «grados 1–3 y peligros»; `CandidatasNotas.seCantaSimplificada`):

| Grado | Palabra |
|---|---|
| Horquilla | horquilla |
| 1 y escuadra | muy cerrada |
| 2 | cerrada |
| 3–4 | media |
| 5–6 | suave |

Ej.: «derecha cuatro abre, cincuenta» → «derecha media abre, cincuenta»; «izquierda uno» → «izquierda muy cerrada».

- **Notas que se cantan:** grado 1–3, horquilla y escuadra; **grado 4 con radio mínimo de 45 m o menos** (`Nota.radioMinM`, curva lenta aunque el ángulo sea moderado; sin radio, como en las notas dictadas o editadas, no cuenta); cualquier grado con «cuidado», con «cierra» o con un aviso unido de peligro.
- **Avisos sueltos de peligro que se cantan:** resalto, badén, cuidado, stop, ceda, paso a nivel, estrecha, salto, **rasante, cambio de rasante, compresión, rotonda y semáforo**. No se cantan puente, túnel ni cruce.
- **Interruptores de avisos (v1.9):** «Resaltos» y «Rasantes» (esta última: rasante, cambio de rasante y salto). Con uno apagado, sus avisos desaparecen a la vez de la voz, del carrete y del mapa, y también sus coletillas dentro de una curva. Dónde encajan «compresión» y «topes» no está decidido en DECISIONES: VERIFICAR (DECISIONES § H33–H47). Desde la 2.2 estos interruptores, las notas simplificadas y los avisos por voz (radares, incidencias, velocidad) se cambian desde la hoja inferior arrastrable del mapa (DECISIONES § v2.2).
- **Cadenas:** una nota que el modo quita corta la cadena «y». La nota cantada anterior no lleva «y» ni su distancia original: dice la distancia hasta la **siguiente nota que sí se canta** (redondeada como en § Distancias; nada si no hay o queda a menos de 10 m). Ej.: «izquierda cerrada, sesenta» y, aparte, «derecha media».

## Llamadas del copiloto

Cómo se cantan las notas de la hoja (`LlamadasNotas`, `CadenasNotas`; en modo normal y simplificado):

- **Una llamada** = una nota o una cadena «y» de **3 notas como mucho y unas 12 palabras** (se cuenta el texto completo, avisos y distancia incluidos); una cadena más larga se parte desde su primera nota. Si la llamada se corta mientras la última nota sigue unida a la siguiente (por el tope, por pasar de 12 palabras o por un aviso suelto en medio), su frase termina en « y»: «izquierda tres y derecha cuatro y izquierda dos y».
- **Casi recta:** una nota de grado 6 con radio mínimo de más de 500 m no se canta (sigue en la hoja y en pantalla), salvo que lleve «cuidado», texto propio o avisos; corta la cadena como una nota quitada por el simplificado.
- **Espera a la entrada:** una llamada no sale mientras no se haya entrado en la última nota de la anterior y su primera nota quede a más de `max(80 m, v · T_nivel)` (T del nivel de anticipación en uso, § Niveles de anticipación). Un aviso suelto no espera, pero no se canta antes que una nota anterior que sí espera.

## Niveles de anticipación

Distancia para empezar a cantar: `d = v · (T_nivel + t_voz)`, con `t_voz` = 1 s, acotada a [40 m, 400 m] (`Anticipacion`). `T_nivel` por nivel (`NivelAnticipacion`):

| Nivel | T (s) | Distancia a 25 m/s (90 km/h) |
|---|---|---|
| MUY_PRONTO | 8,0 | 225 m |
| PRONTO | 6,5 | 188 m |
| NORMAL | 5,0 | 150 m |
| TARDE | 3,5 | 113 m |
| MUY_TARDE | 2,5 | 88 m |

- El margen de espera a la entrada de la curva anterior (§ Llamadas del copiloto) es `max(80 m, v · T_nivel)`: a 25 m/s con `NORMAL` son 125 m.
- `SelectorNotas` devuelve los 3 siguientes elementos desde 5 m por detrás de la posición; `activa` es `true` cuando la distancia ya está dentro de `d`.
- Las distancias de la tabla son cálculos con los valores del código, no pruebas en carretera.

## Términos de la 2.x
Vocabulario de la app desde la v1.9. Las reglas y su motivo están en `docs/DECISIONES.md` (§ H33–H47, § v2.0 y § v2.2); la forma del código, en [arquitectura.md](arquitectura.md).

| Término | Qué significa |
|---|---|
| Tramo | Trozo de carretera cronometrable con salida y meta: una traza guardada, de vía (que crece al cruzarse con otros) o un viaje entero (solo historial, filtro «Viajes» de Mis carreteras). |
| Sección | Varios tramos conocidos consecutivos en una ruta guiada (hueco ≤ 500 m), con un solo crono y fantasma ideal. |
| Sector | Cada una de las partes en que se divide un tramo; por defecto 4, con cortes a 1/4, 2/4 y 3/4 y editables. Al cerrar uno aparece su parcial y su delta. |
| Microsector | Corte más fino dentro de un sector, por defecto uno por kilómetro; en el crono mínimo se dibuja como marca corta junto a las de sector (largas). |
| Delta | Diferencia de tiempo en vivo contra el fantasma: el principal (récord) y uno pequeño contra la media «Ø». |
| Fantasma | Referencia que corre contigo, como mini Trombito: dorado = tu récord, gris = la media (pasada sintética con el tiempo medio en cada distancia), y en grupo, el de un amigo. En ruta guiada siempre hay fantasma: tu mejor viaje anterior y, donde no hay, el ideal de los tramos conocidos. |
| Fantasma ideal | Pasada compuesta con el mejor tiempo de cada sector; es la referencia mientras un tramo no tiene una pasada completa (el tiempo se muestra con «≈»). |
| Crono mínimo | El crono de la ruta guiada: una línea vertical fina a la izquierda con sectores, microsectores, tu posición y el fantasma. |
| Celda | Trozo de carretera de un sentido de la rejilla compartida, con id estable entre móviles que lleva la región (p. ej. `es.07.ma-10.c.012`; `c` creciente, `d` decreciente). Se cronometra por debajo y alimenta los rankings de los grupos. |
| Huella | Resumen de la geometría de una celda; una pasada de otra huella no es comparable y espera a que se actualicen los datos. |
| Región | Comunidad autónoma con su pack de datos (`es-ib`, `es-ct`…) más el pack base nacional `es-base`; se eligen tocándolas en el mapa de España de Mapas offline. «Pronto» = listada sin datos todavía. |
| Grupo | Conjunto privado de amigos con una clave compartida por invitación (QR, enlace o archivo `.rcgrupo`); sin cuentas ni servidor propio. |
| Miembro | Persona de un grupo, con seudónimo, color y una clave propia (su identidad). Se puede bloquear solo en tu móvil. |
| Ranking | Clasificación interna de un grupo por celda: la mejor pasada de cada miembro, por tiempo; sin ranking global. |
| Regenerar invitación | Crea un grupo nuevo con otra clave para los miembros que elijas (así se echa a alguien). |
| Salir juntos / salida en vivo | Empezar una sesión en vivo con el grupo (desde el grupo o el botón del mapa), con 2–4 coches que se ven entre sí como una flecha de su color con su nombre. |
| Líder | Quien lleva la ruta en una sesión en vivo; los demás la siguen y, con ruta, se dirigen hacia su coche. Puede ceder el liderazgo parado, y si se va o pierde la señal más de 2 min lo toma el siguiente de la fila. |
| Fila | Orden de los coches de la sesión, con el intervalo entre ellos; solo se cambia parado. |
| Walkie / radio | Notas de voz cortas (hasta 10 s) dentro de una sesión en vivo, con un botón o con «Copiloto, radio»; la voz del copiloto siempre pasa primero. |
| Relay | Servidor público de terceros (protocolo Nostr) por el que viajan los mensajes cifrados de los grupos y la sesión en vivo. |
| Cuaderno | Modo solo notas a pantalla casi completa, como un roadbook: páginas con la nota actual subrayada, que se pasan a mano deslizando. |
| Hoja inferior | Panel inferior de conducción arrastrable (plegada · media · completa) con la sesión, la radio y los ajustes rápidos de conducción. |

## Decisiones y fuentes

- Grado por ángulo y escuadra (H13, 2026-11-03), detección de curvas por rumbo y cruces y enlaces (H14a, 2026-11-06): docs/DECISIONES.md § Notas de rally.
- Calibración de notas (H3), 2026-10-31 (bandas relativas a la velocidad de referencia, ya sin efecto sobre el grado; cambio de rasante solo convexo, stop/ceda de nuestra vía, cruces, «resalto» y «sobre puente»): docs/DECISIONES.md, entrada «calibración de notas (H3)».
- Calibración, orden dirección-grado, distancias después de la nota, grado 6 cantado y avisos generosos: docs/DECISIONES.md § Respuestas de Joan a QUESTIONS.md (2026-10-28).
- Notas en la franja, notas en modo libre y anticipación en Ajustes: docs/DECISIONES.md § Motor de notas (H3).
- Pipeline y μ = 0,6 (propuestas; la tabla radio-grado de esa investigación está superada): docs/investigacion/notas-de-rally.md.
- Código de referencia: `motor/src/main/kotlin/app/trombito/rallycopilot/motor/notas/` (`FrasesNota.kt`, `Nota.kt`, `Avisos.kt`, `TablaGrados.kt`, `GeneradorNotas.kt`, `HojaNotas.kt` con `Precaucion`, `Anticipacion.kt`, `DetectorRasantes.kt`, `DetectorCurvas.kt`); `motor/vias/GrafoVias.kt` para el criterio de cruce; `app/.../data/notas/GeneracionHoja.kt` para la velocidad de referencia por clase.
- Goldens: `motor/src/test/resources/notas/ma-2141-hoja.txt` (Ma-2141, 142 líneas) y `ma-10-hoja.txt` (Ma-10, 270 líneas). Regenerados con la escala por ángulo y la detección por rumbo; cada línea de curva lleva `[ángulo° R radio m]`.

- Vocabulario (Joan, 2026-11-01): «compresión» para las vaguadas fuertes y «muy cerrada» para el grado 1 simplificado.

## Pendiente
- **H11 (refinar con transcripciones reales):** si dicen «izquierda» o «izda.»; «recto» o «a fondo» para el grado 6; cómo cantan los grados 5–6; si la distancia va antes o después de la nota (ya decidido: después); «contra», «corta», «abierta»; «cierra a dos» (grado final); pausa de la voz entre notas unidas («y» o punto); cuántas precauciones «cuidado» tolera el piloto.
- Frases sin ejemplo en los goldens (rotonda, estrecha, cuidado badén, semáforo, cuidado suelto): confirmar con un tramo de Mallorca que las tenga.
- Umbrales de ángulo, escuadra, μ y velocidades de referencia por clase: calibrar en carretera con la prueba en coche de Joan (VERIFICAR). Los límites por clase son estimados.
- Cobertura de `width` y `lanes` fuera de Ma-2141 (VERIFICAR, ver docs/investigacion/notas-de-rally.md).

> Pendiente: revisión de copiloto-reviewer (glosario reescrito en L13 de H15 sobre H13 y H14a).
