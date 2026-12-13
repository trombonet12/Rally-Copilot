# Iconografía unificada (v2.5)

> Propósito: auditar todos los iconos de la app y proponer un único sistema, con catálogo y plan, antes de implementarlo · Audiencia: agente principal y Joan · Actualizado: 2026-12-11 · Relacionado: ROADMAP.md (v2.5), docs/MEMORIA.md § Estilo/UI, docs/DECISIONES.md § Interfaz

## Contexto

Joan pidió revisar toda la iconografía (radares, incidencias de la DGT, SCT y Euskadi, avisos del mapa, chips de «Qué canta», interfaz), unificarla «ahora que se conocen todos los casos» y poner la flecha como icono de posición por defecto. Su ejemplo: «los resaltos ahora son como una estrella».

Esto es auditoría y diseño; **no hay nada implementado**. La maqueta HTML con cada icono propuesto junto al actual (ampliado y a tamaño real, en claro y oscuro) la publica el agente principal para que Joan la apruebe. Los trazados SVG de la maqueta son la referencia para implementar.

### Inventario (contado en el código el 2026-12-11)

| Dónde | Cuántos | Estilo |
|---|---|---|
| `res/drawable/ic_alerta_*` | 12 | Trazo propio, lienzo 48, grosores 3,5 / 4 / 7 |
| `res/drawable/ic_nota_*` (12 curvas, 2 horquillas, 5 de anticipación, avisos y salida de autopista) | 36 | Trazo y relleno mezclados, lienzo 48, grosores 2 a 7, extremos redondos, rectos y a inglete |
| `res/drawable/ic_modo_*`, `ic_microfono`, `ic_salida`, `ic_sin_gps` | 8 | Lienzos de 48 y de 24; `ic_salida` lleva color propio |
| `res/drawable/ic_man_{a,b,c}_*` (22 maniobras × 3 estilos) | 66 | Tres estilos elegibles por el usuario |
| `res/drawable/ic_posicion_*` | 4 | Ilustraciones a color |
| `ui/comun/Iconos.kt` | 59 | Material relleno, lienzo 24 |
| `IconosComunidad`, `IconosRepeticion`, `IconosGuiado`, `IconosPerfil`, `IconosEdicion`, `IconosVoz` (en `AvisosVoz.kt`), más dos `IconoCompartir.kt` | 32 | Material relleno, lienzo 24 |
| `ui/resumen/IconosFuerzas.kt` | 4 | 2 rellenos y 2 en trazo de 2,4 |
| `ui/perfil/vitrina/IconosTrofeo.kt` | 28 | Trazo de 2 redondo, lienzo 24 (maqueta ya aprobada) |

### Incoherencias

1. **Tres lenguajes gráficos a la vez.** Material relleno en la interfaz; trazo propio de grosor variable en mapa y notas; trazo fino de 2 en los trofeos. En una misma pantalla (la hoja de «Qué canta») conviven los tres.
2. **Grosores y extremos sin regla.** Llevados a una rejilla de 24, los `ic_nota_*` van de 1 a 3,5 de grosor; `ic_nota_puente` mezcla 4 y 5 en el mismo dibujo; `ic_nota_salida_autopista` usa extremos rectos y el resto redondos.
3. **Un dibujo con tres significados.** `ic_nota_cuidado`, `ic_alerta_otra` e `ic_modo_alertas` tienen el mismo trazado (triángulo con exclamación). Además se usa para la orden «radar aquí» y para el chip «Incidencias».
4. **Significados distintos con dibujos casi iguales.** Accidente (estrella de 14 puntas) y resalto (estrella de 10 puntas rellena). Badén y compresión (la misma curva con y sin bordes planos). Rasante y cambio de rasante comparten `ic_nota_rasante`. Stop (octógono con barra) y carretera cortada (círculo con barra). La escuadra se dibuja con el grado 3.
5. **Iconos que no dicen lo que son.** Radar fijo: una videocámara. Radar móvil: ondas de Wi-Fi. Radar de tramo: dos barras y una flecha. Cruce: una cruz maciza que parece «añadir». Paso a nivel: un aspa que parece «cerrar». Obras: una «A». Frenada y aceleración: los botones de pausa y reproducir.
6. **En el mapa todo es el mismo disco.** `CapaRadares`, `CapaIncidencias` y `CapaNotasMapa` llaman a la misma `insignia()`: disco carbón de 40 dp con borde de 3 e icono de 24. Radares, incidencias y avisos de «cuidado» llevan el mismo borde ámbar. Los avisos se escalan a 0,45–0,65, así que el dibujo queda a 11–16 dp: por eso el resalto se ve como un borrón con forma de estrella.
7. **Seis tipos de incidencia para muchos más casos.** `TipoIncidencia` tiene 6 valores, pero `ClasificadorDatex` ya distingue en el texto 11 casos de «otra», 3 de meteo, 4 de retención y 9 matices de gestión de carriles. En el mapa todos los «otra» y todos los meteo llevan el mismo icono.
8. **Duplicados.** Compartir está cuatro veces; la bandera, cinco con cuatro dibujos; velocímetro, reproducir, pausa, micrófono, semáforo, reloj, regla, candado y Wi-Fi, dos o tres veces cada uno (tabla más abajo).
9. **Lienzos distintos.** 48 en los drawables, 24 en los vectores, 60 × 66 en el casco, `ic_salida` de 32 dp con lienzo de 48.
10. **Posición por defecto.** `IconoPosicion.FLECHA_WRC` es el valor por defecto en `AjustesConduccion.kt`, `MapaUiState.kt` y `VistaMapa.kt`.

## Alternativas

| Opción | A favor | En contra |
|---|---|---|
| A. Arreglar solo los que no se entienden (resalto, accidente, radares) | Rápido, pocos archivos | Siguen los tres lenguajes, los duplicados y el disco único del mapa; no es «unificar» |
| B. Adoptar una librería (Material Symbols en contorno) | Catálogo enorme ya dibujado | Dependencia nueva; no tiene notas de rally, radares de tramo ni señales españolas, así que seguirían conviviendo dos estilos; aspecto genérico |
| C. Sistema propio de trazo, extendiendo el de los trofeos | Un solo lenguaje, ya aprobado por Joan en la vitrina; cubre todos los casos; sin dependencias | Hay que redibujar unos 140 iconos y tocar muchas pantallas (por lotes) |

## Recomendación

Opción C. El sistema:

### Reglas

- **Rejilla de 24** con 2 de margen (área útil de 20). Formas base: círculo de 18 a 20 y cuadrado de 18 con radio 1 a 2. Todos los iconos nuevos, también los drawables, pasan a lienzo de 24.
- **Dos grosores.** 2 para la interfaz (el de los trofeos). 2,5 para lo que se lee conduciendo: notas de curva, avisos de vía, radares e incidencias.
- **Extremos y uniones redondos.** Única excepción: la escuadra va a inglete, porque el ángulo recto es su significado.
- **Contorno por defecto.** Relleno solo en tres casos: puntas de flecha de las notas, siluetas de señal (stop, lomo del resalto) y estado activado (favorito).
- **Un dibujo, un significado.** Si dos cosas comparten icono, una cambia.
- **El color no va en el icono.** Iconos de una tinta; el color y el contenedor los pone la familia.
- **Nombres** en español y por función, con prefijo de familia: `radar_*`, `inc_*`, `mat_*` (matices), `aviso_*`, `curva_*`, `modo_*`; la interfaz sin prefijo.

### Familias

| Familia | Contenedor en el mapa | Color | Trazo |
|---|---|---|---|
| Alerta · radar | Placa cuadrada de 32 dp, radio 8 | Ámbar relleno (`PaletaMarca.AVISO`), dibujo carbón de 22 dp | 2,5 |
| Alerta · incidencia | Rombo de 38 dp de punta a punta | Carbón con borde ámbar; relleno rojo (`ROJO_ACENTO`) si es corte, accidente o gravedad alta; borde discontinuo si está programada; dibujo blanco de 19 dp | 2,5 |
| Aviso de vía | Disco de 28 dp | Carbón con borde crema de 1,75; borde ámbar si `esCuidado`; dibujo blanco de 19 dp (hoy 11–16 dp) | 2,5 |
| Navegación (notas y maniobras) | Sin contenedor | Izquierda azul claro y derecha crema, como hoy; maniobras en su estilo A, B o C | 2,5 |
| Interfaz | No aparece en el mapa | Color de texto del tema; latón si está activo. Verde solo para salida y mejora; rojo solo para grave y empeora | 2 |

Fuera del mapa (banner, bocadillo, chips, listas) se usa el mismo dibujo sin contenedor, teñido con el color de la familia en el tema activo (`LocalColoresRally`).

### Catálogo propuesto

142 iconos: 18 nuevos, 18 cambian de dibujo, 97 conservan el motivo con el trazo nuevo y 9 quedan igual. Las seis curvas a izquierdas son el espejo de las derechas y cuentan como una.

### Radares (trazo 2,5)

| Nombre | Icono | Estado | Sustituye a | Uso | Porqué |
|---|---|---|---|---|---|
| `radar_fijo` | Radar fijo | Cambia el dibujo | `ic_alerta_radar` | Marcador del mapa, banner, bocadillo, chip «Radares» de Qué canta, leyenda del editor de tramos. | El actual es una videocámara doméstica. El cajón con lente y flash sobre poste es lo que se ve en la carretera. |
| `radar_movil` | Radar móvil | Cambia el dibujo | `ic_alerta_radar_movil` | Zonas habituales de radar móvil (PDF de cinemómetros de la DGT). | El actual son ondas desde una esquina: se lee como Wi-Fi o RSS. El mismo cajón del fijo sobre trípode dice «radar que se pone y se quita». |
| `radar_tramo` | Radar de tramo | Mismo motivo, trazo nuevo | `ic_alerta_tramo` | Entrada y salida del tramo, bocadillo de velocidad media, segmento discontinuo en el mapa. | El actual (dos barras y una flecha) es abstracto. Dos cámaras en poste con la flecha entre ellas conserva la idea y la hace reconocible. |
| `radar_propio` | Radar marcado por ti | Nuevo | `ic_nota_cuidado` (hoy usa el triángulo de «cuidado») | Orden de voz «radar aquí» y los radares que añade el usuario. | Hoy la orden de voz lleva el triángulo de «cuidado», que significa otra cosa. Radar con un más. |
| `velocidad` | Velocidad | Mismo motivo, trazo nuevo | `AvisosVoz.Velocimetro` (hay tres copias del mismo velocímetro) | Chip «Velocidad» de Qué canta, aviso de exceso, pregunta «¿qué límite hay?», velocidad media en Perfil. | Un único velocímetro en trazo en lugar de las tres copias rellenas (Iconos, IconosVoz y Material). |

### Incidencias de tráfico (DGT, SCT, Trafikoa) (trazo 2,5)

| Nombre | Icono | Estado | Sustituye a | Uso | Porqué |
|---|---|---|---|---|---|
| `inc_obras` | Obras | Cambia el dibujo | `ic_alerta_obras` | Obras y mantenimiento. Las programadas (2.5) usan el mismo dibujo en rombo de borde discontinuo. | El actual parece una «A» o una tienda de campaña. Un cono con su franja se lee a la primera. |
| `inc_accidente` | Accidente | Cambia el dibujo | `ic_alerta_accidente` | Accidentes. Siempre en rojo. | El actual es una estrella de 14 puntas, casi igual que el resalto. Coche con líneas de impacto: no se confunde con nada más. |
| `inc_retencion` | Retención | Mismo motivo, trazo nuevo | `ic_alerta_retencion` | Cola, tráfico denso, detenido o con paradas. | El actual son dos trapecios sueltos. Un coche de frente con otro asomando detrás es una cola. |
| `inc_corte` | Carretera cortada | Mismo motivo, trazo nuevo | `ic_alerta_corte` | Vía cortada (roadClosed, roadBlocked). Siempre en rojo. | La señal de prohibido el paso ya se entiende; se redibuja con el trazo del sistema. |
| `inc_meteo` | Lluvia y condiciones adversas | Mismo motivo, trazo nuevo | `ic_alerta_meteo` | Meteo sin subtipo conocido y lluvia fuerte. | Se mantiene la nube con lluvia como genérico de meteo. |
| `inc_otra` | Otra incidencia | Cambia el dibujo | `ic_alerta_otra` (el mismo dibujo que «cuidado» y que el canal Alertas) | Incidencia sin tipo reconocido; chip «Incidencias» de Qué canta. | Hoy es el mismo triángulo que el aviso de vía «cuidado» y el canal de voz Alertas. El rombo ya dice «incidencia»; dentro basta la exclamación. |
| `inc_desprendimiento` | Desprendimientos | Nuevo | `ic_alerta_meteo` (hoy sale como meteo) | rockfalls. Frecuente en la Ma-10. | Hoy sale con la nube de lluvia. Ladera con piedras, como la señal P-26. |
| `inc_inundacion` | Inundación | Nuevo | `ic_alerta_meteo` (hoy sale como meteo) | flooding; torrentes desbordados. | Agua sobre la calzada: se distingue de la lluvia. |
| `inc_nieve` | Nieve o hielo | Nuevo | `ic_alerta_meteo` (hoy sale como meteo) | Nieve, hielo, aludes. Raro en Mallorca; necesario al abrir España por comunidades. | Copo: universal. |
| `inc_niebla` | Niebla | Nuevo | `ic_alerta_meteo` (hoy sale como meteo) | Visibilidad reducida. | Nube con bandas horizontales, como el pictograma de visibilidad reducida. |
| `inc_viento` | Viento | Nuevo | `ic_alerta_meteo` (hoy sale como meteo) | Viento fuerte. | Rachas con rizo. |
| `inc_averiado` | Vehículo averiado o detenido | Nuevo | `ic_alerta_otra` (hoy sale como otra) | brokenDownVehicle, vehicleStuck, vehicleRecovery. | Coche con el triángulo de emergencia. |
| `inc_incendio` | Incendio | Nuevo | `ic_alerta_otra` (hoy sale como otra) | forestFire y vehicleOnFire. | Llama. Es el mismo dibujo que la capa de calor: allí es un interruptor de la interfaz, aquí va dentro del rombo. |
| `inc_objeto` | Objeto en la calzada | Nuevo | `ic_alerta_otra` (hoy sale como otra) | objectOnTheRoad. | Un obstáculo sobre la línea de la calzada. |
| `inc_vertido` | Vertido o firme deslizante | Nuevo | `ic_alerta_otra` (hoy sale como otra) | spillageOnTheRoad. «Firme en mal estado» (damagedRoadSurface) usa el dibujo del badén. | Gota y charco. |
| `inc_evento` | Prueba deportiva o evento | Nuevo | `ic_alerta_otra` (hoy sale como otra) | athleticsMeeting, motorSportRaceMeeting, publicEvent. | Banderín triangular; la bandera a cuadros se reserva para la meta de los tramos. |
| `inc_vehiculo_especial` | Vehículo especial o lento | Nuevo | `ic_alerta_otra` (hoy sale como otra) | vehicleWithOverwideLoad y transportes especiales. | Camión. |
| `mat_carril_cortado` | Matiz: carril cortado | Nuevo | — | Solo en el bocadillo, junto al tipo: laneClosures, lanesBlocked, carriles cerrados. | Hoy es solo texto. Un carril que sigue y otro tachado. |
| `mat_alterna` | Matiz: circulación alterna | Nuevo | — | Solo en el bocadillo: singleAlternateLineTraffic, cortes intermitentes. | Dos sentidos por turnos. |
| `mat_desvio` | Matiz: desvío | Nuevo | — | Solo en el bocadillo: lanesDeviated, newRoadworksLayout. | La trazada que se desplaza. |
| `mat_limite` | Matiz: límite temporal | Nuevo | — | Solo en el bocadillo: el aro con el número real de limiteTemporalKmh. | El dato existe y hoy va como texto. Con forma de señal se ve antes. |

### Avisos de vía (trazo 2,5)

| Nombre | Icono | Estado | Sustituye a | Uso | Porqué |
|---|---|---|---|---|---|
| `aviso_resalto` | Resalto | Cambia el dibujo | `ic_nota_bache` | TipoAviso.BACHE («cuidado, resalto»): lomos y reductores de velocidad. | El actual es una mancha de 10 puntas: parece una estrella o una explosión, y a 11–16 dp en el mapa, un borrón. Lomo macizo sobre la línea de la calzada. |
| `aviso_baden` | Badén | Mismo motivo, trazo nuevo | `ic_nota_baden` | TipoAviso.BADEN (dip, ford). También «firme en mal estado» de las incidencias. | Se mantiene el perfil con hundimiento y bordes planos, que lo separa de la compresión. |
| `aviso_cambio_rasante` | Cambio de rasante | Cambia el dibujo | `ic_nota_rasante` (hoy comparte icono con la rasante) | TipoAviso.CAMBIO_RASANTE: convexo suave. | Hoy usa el mismo icono que la rasante. Primer escalón de la escala: lomo bajo, se ve el otro lado. |
| `aviso_rasante` | Rasante | Cambia el dibujo | `ic_nota_rasante` | TipoAviso.RASANTE: cresta sin visibilidad. | Segundo escalón: lomo alto con el otro lado en puntos, porque no se ve lo que hay detrás. |
| `aviso_salto` | Salto | Mismo motivo, trazo nuevo | `ic_nota_salto` | TipoAviso.SALTO: cresta que despega. | Tercer escalón: rampa, vuelo y aterrizaje. La cuña maciza actual pasa a trazo. |
| `aviso_compresion` | Compresión | Cambia el dibujo | `ic_nota_compresion` | TipoAviso.COMPRESION: cóncavo rápido. | El actual es el badén sin los bordes planos: se confunden. La flecha hacia el fondo dice «la suspensión se comprime». |
| `aviso_estrecha` | Estrecha | Cambia el dibujo | `ic_nota_estrecha` | TipoAviso.ESTRECHA; matiz «carril estrecho» de las incidencias. | Las dos flechas enfrentadas entre barras se leen como «comprimir». Los bordes que se cierran son la señal P-17. |
| `aviso_puente` | Puente | Mismo motivo, trazo nuevo | `ic_nota_puente` | TipoAviso.PUENTE. | Tablero, pilares y arco con un solo grosor (hoy mezcla 4 y 5). |
| `aviso_tunel` | Túnel | Mismo motivo, trazo nuevo | `ic_nota_tunel` | TipoAviso.TUNEL. | Boca en trazo en vez de boca maciza: a tamaño pequeño el relleno se comía el arco. |
| `aviso_rotonda` | Rotonda | Mismo motivo, trazo nuevo | `ic_nota_rotonda` | TipoAviso.ROTONDA y el interruptor de rotondas. | Las tres flechas de la señal R-402, con extremos redondos. |
| `aviso_cruce` | Cruce | Cambia el dibujo | `ic_nota_cruce` | TipoAviso.CRUCE. | La cruz maciza actual se lee como «añadir» o como cruz de farmacia. Cuatro esquinas: un cruce visto desde arriba. |
| `aviso_stop` | Stop | Cambia el dibujo | `ic_nota_stop` | TipoAviso.STOP. | El octógono con barra dentro es casi el «prohibido el paso» de carretera cortada. El octógono macizo es la silueta del stop: la forma es el mensaje. |
| `aviso_ceda` | Ceda el paso | Mismo motivo, trazo nuevo | `ic_nota_ceda` | TipoAviso.CEDA. | Triángulo invertido en contorno, con el trazo del sistema. |
| `aviso_semaforo` | Semáforo | Mismo motivo, trazo nuevo | `ic_nota_semaforo` | TipoAviso.SEMAFORO. | En vertical es el semáforo de la vía; el de salida del tramo pasa a horizontal para no duplicarlo. |
| `aviso_paso_nivel` | Paso a nivel | Cambia el dibujo | `ic_nota_paso_nivel` | TipoAviso.PASO_A_NIVEL. | El aspa gruesa actual es un «cerrar». La cruz de San Andrés sobre su poste es la señal del paso a nivel y ya no parece un botón. |
| `aviso_peatones` | Paso de peatones | Nuevo | — | Aviso nuevo de la 2.5: voz, carrete, mapa y chip. | Peatón sobre las bandas del paso. |
| `aviso_cuidado` | Cuidado | Mismo motivo, trazo nuevo | `ic_nota_cuidado` | TipoAviso.CUIDADO y el «cuidado» unido a una nota. Solo esto. | El triángulo de peligro queda para un único significado; deja de usarse para incidencias, para el canal Alertas y para «radar aquí». |
| `aviso_salida_autopista` | Salida de autopista | Mismo motivo, trazo nuevo | `ic_nota_salida_autopista` | Chip e interruptor de salidas. | Mismo dibujo con extremos redondos y el grosor del sistema (hoy 6 con extremos rectos). |

### Notas de curva (trazo 2,5)

| Nombre | Icono | Estado | Sustituye a | Uso | Porqué |
|---|---|---|---|---|---|
| `curva_der_1` | Derecha 1 | Sin cambios | `ic_nota_der_1` | Carrete de notas, nota enorme, ayuda y tutorial. Grado 1 (la más cerrada). | Misma geometría, en la rejilla de 24. |
| `curva_der_2` | Derecha 2 | Sin cambios | `ic_nota_der_2` | Carrete de notas, nota enorme, ayuda y tutorial. Grado 2. | Misma geometría, en la rejilla de 24. |
| `curva_der_3` | Derecha 3 | Sin cambios | `ic_nota_der_3` | Carrete de notas, nota enorme, ayuda y tutorial. Grado 3. | Misma geometría, en la rejilla de 24. |
| `curva_der_4` | Derecha 4 | Sin cambios | `ic_nota_der_4` | Carrete de notas, nota enorme, ayuda y tutorial. Grado 4. | Misma geometría, en la rejilla de 24. |
| `curva_der_5` | Derecha 5 | Sin cambios | `ic_nota_der_5` | Carrete de notas, nota enorme, ayuda y tutorial. Grado 5. | Misma geometría, en la rejilla de 24. |
| `curva_der_6` | Derecha 6 | Mismo motivo, trazo nuevo | `ic_nota_der_6` | Carrete de notas, nota enorme, ayuda y tutorial. Grado 6 (la más abierta). | La punta del grado 6 se salía del lienzo; se encaja en el área útil. |
| `curva_izq_3` | Izquierda 3 (espejo) | Sin cambios | `ic_nota_izq_3` | Las seis izquierdas son el espejo de las derechas. | Un solo trazado por grado; la izquierda se genera. |
| `curva_horquilla_der` | Horquilla | Sin cambios | `ic_nota_horquilla_der` | Nota de horquilla. | Misma geometría, en la rejilla de 24. |
| `curva_escuadra_der` | Escuadra | Nuevo | `ic_nota_der_3` (hoy usa el icono del grado 3) | Modificador ESCUADRA: giro de 90°. | Hoy se dibuja con el grado 3 y no se distingue de una curva. Ángulo recto a inglete. |
| `anticipacion` | Anticipación (5 niveles) | Mismo motivo, trazo nuevo | `ic_nota_anticipacion_3` | Selector de anticipación de las notas, de «muy tarde» a «muy pronto». | Mismas barras en trazo; los niveles apagados van atenuados. |

### Copiloto y voz (trazo 2)

| Nombre | Icono | Estado | Sustituye a | Uso | Porqué |
|---|---|---|---|---|---|
| `modo_silencio` | Silencio | Mismo motivo, trazo nuevo | `ic_modo_silencio` | Modo silencio del copiloto. | Altavoz con aspa en lugar de la raya que lo cruza entero. |
| `modo_alertas` | Canal Alertas | Cambia el dibujo | `ic_modo_alertas` (el mismo dibujo que «cuidado») | Canal de voz de radares e incidencias. | Hoy es el triángulo de «cuidado» por tercera vez. La campana es «avisos» en cualquier móvil. |
| `modo_notas` | Canal Notas | Sin cambios | `ic_modo_notas` | Canal de voz de las notas de rally. | Es la curva de grado 3 del roadbook: se reutiliza ese trazado. |
| `modo_ruta` | Canal Ruta · Ir | Mismo motivo, trazo nuevo | `ic_modo_ruta` | Canal de indicaciones; también «Ir aquí» y las órdenes de navegación. | Un único giro en trazo. Sustituye además al rombo de «Direcciones», porque el rombo pasa a significar incidencia. |
| `modo_completo` | Copiloto completo | Mismo motivo, trazo nuevo | `ic_modo_completo` | Modo completo; el copiloto como personaje. | El casco con micro es la marca; se pasa a trazo con la visera abierta. |
| `microfono` | Micrófono | Mismo motivo, trazo nuevo | `ic_microfono` (hay otro en Iconos.Microfono) | Botón de escucha y órdenes de voz sin icono propio. | Uno solo en lugar de dos (drawable y vector). |
| `volumen` | Volumen | Mismo motivo, trazo nuevo | `Iconos.Volumen` | Volumen del copiloto. | Trazo del sistema. |
| `auricular` | Auricular | Mismo motivo, trazo nuevo | `Iconos.Auricular` | Salida de audio. | Trazo del sistema. |
| `radio` | Radio del grupo | Mismo motivo, trazo nuevo | `Iconos.Radio` | Walkie del grupo. | El actual es una radio de sobremesa; un walkie se parece a lo que hace. |
| `lista` | Lista de notas | Mismo motivo, trazo nuevo | `Iconos.Notas` | Hoja de notas, modo «solo notas». | Trazo del sistema. |
| `notas_grandes` | Notas enormes | Mismo motivo, trazo nuevo | `Iconos.NotasGrandes` | Modo roadbook de notas enormes. | Trazo del sistema. |
| `explorar` | Buscando camino | Cambia el dibujo | `Iconos.Direcciones` | Chip «buscando camino» de Qué canta. | Hoy usa el rombo de direcciones. Una bifurcación dice «explorar por dónde». |

### Mapa y ruta (trazo 2)

| Nombre | Icono | Estado | Sustituye a | Uso | Porqué |
|---|---|---|---|---|---|
| `mi_ubicacion` | Mi ubicación | Mismo motivo, trazo nuevo | `Iconos.MiUbicacion` | Centrar el mapa; pregunta «¿dónde estoy?». | Trazo del sistema. |
| `sin_gps` | Sin GPS | Mismo motivo, trazo nuevo | `ic_sin_gps` | Banda de señal perdida. | La mira de «mi ubicación» tachada. |
| `capas` | Capas | Mismo motivo, trazo nuevo | `Iconos.Capas` | Selector de capas. | Trazo del sistema. |
| `mapa` | Mapa | Mismo motivo, trazo nuevo | `Iconos.Mapa` | Capa de mapa. | Trazo del sistema. |
| `satelite` | Satélite | Mismo motivo, trazo nuevo | `Iconos.Satelite` | Capa de satélite. | Trazo del sistema. |
| `relieve` | Relieve | Mismo motivo, trazo nuevo | `Iconos.Relieve` | Capa de relieve. | Trazo del sistema. |
| `calor` | Capa de calor | Mismo motivo, trazo nuevo | `Iconos.Calor` | Carreteras conducidas. | Trazo del sistema. |
| `rumbo` | Rumbo arriba | Mismo motivo, trazo nuevo | `Iconos.Rumbo` | Orientación del mapa. | La misma flecha que el icono de posición por defecto. |
| `brujula` | Norte arriba | Mismo motivo, trazo nuevo | `Iconos.Brujula` | Orientación del mapa. | Trazo del sistema; coincide con el trofeo «explorador». |
| `lupa` | Buscar | Mismo motivo, trazo nuevo | `Iconos.Lupa` | Búsqueda. | Trazo del sistema. |
| `lugar` | Lugar | Mismo motivo, trazo nuevo | `Iconos.Lugar` | Destino, «marca», «el más cercano». | Trazo del sistema. |
| `anadir_lugar` | Añadir parada | Mismo motivo, trazo nuevo | `Iconos.AnadirLugar` | Parada intermedia. | Trazo del sistema. |
| `casa` | Casa | Mismo motivo, trazo nuevo | `Iconos.Casa` | Acceso rápido y «volver a casa». | Trazo del sistema. |
| `trabajo` | Trabajo | Mismo motivo, trazo nuevo | `Iconos.Trabajo` | Acceso rápido. | Trazo del sistema. |
| `ruta_rapida` | Ruta rápida | Mismo motivo, trazo nuevo | `Iconos.Rayo` | Tipo de ruta. | Trazo del sistema. |
| `ruta_equilibrada` | Ruta equilibrada | Mismo motivo, trazo nuevo | `Iconos.CurvasSuaves` | Tipo de ruta; notas simplificadas. | La carretera como una línea, no como una cinta rellena. |
| `ruta_sinuosa` | Ruta sinuosa | Mismo motivo, trazo nuevo | `Iconos.Curvas` | Tipo de ruta; notas completas. | La carretera como una línea, no como una cinta rellena. |
| `dibujar` | Dibujar ruta | Mismo motivo, trazo nuevo | `Iconos.Dibujar` | Dibujar una ruta a mano. | Trazo del sistema. |
| `recalcular` | Recalcular | Mismo motivo, trazo nuevo | `IconosGuiado.Recalcular` | Recalculando la ruta. | Trazo del sistema. |

### Tramo y cronometraje (trazo 2)

| Nombre | Icono | Estado | Sustituye a | Uso | Porqué |
|---|---|---|---|---|---|
| `bandera_salida` | Bandera de salida | Mismo motivo, trazo nuevo | `ic_salida` (más ic_alerta_bandera, IconosGuiado.Bandera e IconosComunidad.Bandera) | Salida del tramo (en verde), «Salir juntos», marcador de bandera del mapa. | Una sola bandera ondeando en lugar de cuatro dibujos distintos. |
| `bandera_meta` | Bandera de meta | Mismo motivo, trazo nuevo | `Iconos.Bandera` | Meta, terminar tramo, «¿cuánto falta?». | Cuadros más grandes (3×2) para que se lean a 24 dp. |
| `semaforo_salida` | Semáforo de salida | Cambia el dibujo | `Iconos.Semaforo` | Cuenta atrás de la salida manual. | En horizontal, como las luces de salida; el vertical queda para el semáforo de la vía. |
| `cronometro` | Cronómetro | Mismo motivo, trazo nuevo | `Iconos.Cronometro` | Tiempo del tramo, parar el crono. | Trazo del sistema; coincide con el trofeo «horas de vuelo». |
| `reloj` | Reloj | Mismo motivo, trazo nuevo | `IconosGuiado.Reloj` (más ic_alerta_reloj) | Hora de llegada; datos de tráfico antiguos. | Un reloj en lugar de dos. |
| `sin_red` | Sin conexión | Mismo motivo, trazo nuevo | `ic_alerta_sin_red` | No se pudieron refrescar las incidencias. | Trazo del sistema. |
| `regla` | Distancia | Mismo motivo, trazo nuevo | `Iconos.Regla` (duplicada en IconosGuiado.Regla) | Kilómetros. | Una regla en lugar de dos. |
| `grafico` | Análisis | Mismo motivo, trazo nuevo | `Iconos.Grafico` | Ver el análisis; «¿cómo voy?». | Trazo del sistema. |
| `repetir` | Repetir | Mismo motivo, trazo nuevo | `Iconos.Repetir` | Pasadas por una carretera, «repite», trip a cero. | Trazo del sistema. |
| `estrella` | Favorito | Sin cambios | `Iconos.Estrella` | Tramo favorito (activo). | Única excepción al contorno: relleno significa «activado». |
| `estrella_vacia` | No favorito | Mismo motivo, trazo nuevo | `Iconos.EstrellaVacia` | Tramo no favorito. | El mismo trazado que la llena. |
| `aceleracion` | Aceleración | Cambia el dibujo | `IconosFuerzas.Aceleracion` (es el triángulo de «reproducir») | Análisis de fuerzas G. | Hoy es el botón de reproducir. Doble galón hacia delante. |
| `frenada` | Frenada | Cambia el dibujo | `IconosFuerzas.Frenada` (son las barras de «pausa») | Análisis de fuerzas G. | Hoy son las barras de pausa. Doble galón hacia atrás. |
| `fusionar` | Fusionar notas | Mismo motivo, trazo nuevo | `IconosEdicion.Fusionar` | Editor de notas. | Trazo del sistema. |
| `dividir` | Dividir nota | Mismo motivo, trazo nuevo | `IconosEdicion.Dividir` | Editor de notas. | Trazo del sistema. |

### Acciones y sistema (trazo 2)

| Nombre | Icono | Estado | Sustituye a | Uso | Porqué |
|---|---|---|---|---|---|
| `atras` | Atrás | Mismo motivo, trazo nuevo | `Iconos.Atras` | Navegación. | Trazo del sistema. |
| `cerrar` | Cerrar | Mismo motivo, trazo nuevo | `Iconos.Cerrar` | Cerrar, cancelar ruta. | Trazo del sistema. |
| `siguiente` | Abrir | Mismo motivo, trazo nuevo | `Iconos.Siguiente` | Fila que abre otra pantalla. | Trazo del sistema. |
| `flecha_derecha` | Ir | Mismo motivo, trazo nuevo | `Iconos.FlechaDerecha` | Botón «IR». | Trazo del sistema. |
| `flecha_arriba` | Subir | Mismo motivo, trazo nuevo | `Iconos.FlechaArriba` | Reordenar paradas. | Trazo del sistema. |
| `flecha_abajo` | Bajar | Mismo motivo, trazo nuevo | `Iconos.FlechaAbajo` | Reordenar paradas. | Trazo del sistema. |
| `expandir_mas` | Desplegar | Mismo motivo, trazo nuevo | `Iconos.ExpandirMas` | Secciones. | Trazo del sistema. |
| `expandir_menos` | Plegar | Mismo motivo, trazo nuevo | `Iconos.ExpandirMenos` | Secciones. | Trazo del sistema. |
| `mas` | Más | Mismo motivo, trazo nuevo | `Iconos.Mas` | Contadores, acercar. | Trazo del sistema. |
| `menos` | Menos | Mismo motivo, trazo nuevo | `Iconos.Menos` | Contadores, alejar. | Trazo del sistema. |
| `hecho` | Hecho | Mismo motivo, trazo nuevo | `Iconos.Hecho` | Guardar, confirmar. | Trazo del sistema. |
| `deshacer` | Deshacer | Mismo motivo, trazo nuevo | `Iconos.Deshacer` | Deshacer, «nota mal». | Trazo del sistema. |
| `editar` | Editar | Mismo motivo, trazo nuevo | `Iconos.Editar` | Editar. | Trazo del sistema. |
| `borrar` | Borrar | Mismo motivo, trazo nuevo | `Iconos.Borrar` | Borrar, «quita». | Trazo del sistema. |
| `compartir` | Compartir | Mismo motivo, trazo nuevo | `IconosComunidad.Compartir` (hay cuatro copias) | Compartir tramo, vídeo, perfil, grupo. | Uno en lugar de cuatro copias idénticas. |
| `descarga` | Descargar · Guardar | Mismo motivo, trazo nuevo | `Iconos.Descarga` (más IconosRepeticion.Galeria) | Descargar mapas, guardar vídeo en la galería. | Uno en lugar de dos casi iguales. |
| `importar` | Importar | Mismo motivo, trazo nuevo | `Iconos.Importar` | Importar GPX o KML. | Trazo del sistema. |
| `enlace` | Enlace | Mismo motivo, trazo nuevo | `IconosComunidad.Enlace` | Invitación al grupo. | Trazo del sistema. |
| `salir` | Salir | Mismo motivo, trazo nuevo | `IconosComunidad.Salir` | Salir del grupo. | Trazo del sistema. |
| `candado` | Privado | Mismo motivo, trazo nuevo | `IconosComunidad.Candado` (duplicado en IconosRepeticion) | Zonas privadas, lo que no sale del móvil. | Uno en lugar de dos. |
| `bloquear` | Bloquear | Mismo motivo, trazo nuevo | `IconosComunidad.Bloquear` | Bloquear a un miembro. | Barra en diagonal: no se confunde con «carretera cortada», que la lleva horizontal y va en rombo rojo. |
| `ajustes_rapidos` | Ajustes rápidos | Mismo motivo, trazo nuevo | `Iconos.Deslizadores` | Qué canta y ajustes desde el mapa. | Trazo del sistema. |
| `ayuda` | Ayuda | Mismo motivo, trazo nuevo | `Iconos.Ayuda` | Ayuda. | Trazo del sistema. |
| `informacion` | Información | Mismo motivo, trazo nuevo | `Iconos.Informacion` | Acerca de, detalles. | Trazo del sistema. |
| `reproducir` | Empezar · Reproducir | Mismo motivo, trazo nuevo | `Iconos.Empezar` (más IconosRepeticion.Reproducir e IconosFuerzas.Aceleracion) | Empezar la ruta, reproducir el vídeo. | Uno en lugar de tres. |
| `pausa` | Pausa | Mismo motivo, trazo nuevo | `Iconos.Pausa` (más IconosFuerzas.Frenada) | Pausar; orden «silencio». | Uno en lugar de dos. |
| `piloto` | Piloto | Mismo motivo, trazo nuevo | `Iconos.Piloto` | Perfil. | Trazo del sistema. |
| `grupo` | Grupo | Mismo motivo, trazo nuevo | `IconosComunidad.Grupo` | Grupos de amigos. | Trazo del sistema. |
| `qr` | Código QR | Mismo motivo, trazo nuevo | `IconosComunidad.Qr` | Invitar por QR. | Trazo del sistema. |
| `camara` | Cámara | Mismo motivo, trazo nuevo | `IconosComunidad.Camara` | Escanear un QR. | Trazo del sistema. |
| `wifi` | Solo con Wi-Fi | Mismo motivo, trazo nuevo | `IconosComunidad.Wifi` (duplicado en IconosRepeticion) | Descargas y sincronización. | Uno en lugar de dos. |
| `claqueta` | Repetición | Mismo motivo, trazo nuevo | `IconosRepeticion.Claqueta` | Vídeo de la repetición. | Trazo del sistema. |
| `musica` | Música | Mismo motivo, trazo nuevo | `IconosRepeticion.Musica` | Música del vídeo. | Trazo del sistema. |
| `tijeras` | Recortar | Mismo motivo, trazo nuevo | `IconosRepeticion.Tijeras` | Recorte de inicio y fin. | Trazo del sistema. |
| `vertical` | Vídeo vertical | Mismo motivo, trazo nuevo | `IconosRepeticion.Vertical` | Formato del vídeo. | Trazo del sistema. |
| `horizontal` | Vídeo horizontal | Mismo motivo, trazo nuevo | `IconosRepeticion.Horizontal` | Formato del vídeo. | Trazo del sistema. |
| `tema_claro` | Tema claro | Mismo motivo, trazo nuevo | `Iconos.TemaClaro` | Tema. | Trazo del sistema. |
| `tema_oscuro` | Tema oscuro | Mismo motivo, trazo nuevo | `Iconos.TemaOscuro` | Tema. | Trazo del sistema; coincide con el trofeo «búho». |
| `tema_sistema` | Tema del sistema | Mismo motivo, trazo nuevo | `Iconos.TemaSistema` | Tema. | Trazo del sistema. |
| `tema_sol` | Tema según el sol | Mismo motivo, trazo nuevo | `Iconos.TemaSol` | Tema automático día y noche. | Trazo del sistema. |
| `amanecer` | Amanecer | Mismo motivo, trazo nuevo | `IconosPerfil.Amanecer` | Franjas del mapa de calor. | Trazo del sistema. |
| `atardecer` | Atardecer | Mismo motivo, trazo nuevo | `IconosPerfil.Atardecer` | Franjas del mapa de calor. | Trazo del sistema. |

### No cambian

- **Trofeos** (`TrazosTrofeo`, 28): ya cumplen el sistema; son su origen.
- **Maniobras** (`ic_man_{a,b,c}_*`): el estilo es un ajuste del usuario.
- **Iconos de posición**: los cuatro dibujos se quedan; solo cambia el valor por defecto a `FLECHA`.
- **Mascota, icono de la app, notificación, widget y splash.**

### Duplicados que desaparecen

| Dibujo | Hoy está en | Queda |
|---|---|---|
| Triángulo con exclamación | ic_nota_cuidado, ic_alerta_otra, ic_modo_alertas (mismo trazado), más «radar aquí» y el chip Incidencias | `aviso_cuidado, y dibujos propios para lo demás` |
| Compartir | IconosComunidad, IconosRepeticion, mistramos/IconoCompartir, perfil/IconoCompartir | `compartir` |
| Bandera | Iconos.Bandera, IconosGuiado.Bandera, IconosComunidad.Bandera, ic_alerta_bandera, ic_salida | `bandera_salida y bandera_meta` |
| Velocímetro | Iconos.Velocimetro, IconosVoz.Velocimetro | `velocidad` |
| Reproducir | Iconos.Empezar, IconosRepeticion.Reproducir, IconosFuerzas.Aceleracion | `reproducir (y aceleracion con dibujo propio)` |
| Pausa | Iconos.Pausa, IconosFuerzas.Frenada | `pausa (y frenada con dibujo propio)` |
| Micrófono | Iconos.Microfono, ic_microfono | `microfono` |
| Semáforo | Iconos.Semaforo, ic_nota_semaforo | `aviso_semaforo (vía) y semaforo_salida (tramo)` |
| Reloj | IconosGuiado.Reloj, ic_alerta_reloj | `reloj` |
| Regla | Iconos.Regla, IconosGuiado.Regla | `regla` |
| Candado y Wi-Fi | IconosComunidad e IconosRepeticion | `candado, wifi` |
| Descargar | Iconos.Descarga, IconosRepeticion.Galeria | `descarga` |
| Rasante | ic_nota_rasante para RASANTE y CAMBIO_RASANTE; grado 3 para la escuadra | `un dibujo por significado` |

### Plan de implementación por lotes

Cada lote cabe en un brief (un objetivo, pocos archivos). Sin Gradle en los agentes; gate, tests y capturas una sola vez al cerrar la versión.

| Lote | Qué | Archivos principales | Modelo |
|---|---|---|---|
| L0 · Base | Constructor de iconos de trazo (rejilla 24, grosor por familia) y contenedores del mapa: `insigniaAviso`, `placaRadar`, `romboIncidencia` en lugar de la `insignia()` única | `ui/comun/Iconos.kt` (constructor), `ui/mapa/CapaIncidencias.kt` (insignias), un archivo nuevo de insignias | sonnet |
| L1 · Radares e incidencias | Redibujar `ic_alerta_*` a lienzo 24; placa y rombo en `CapaRadares` y `CapaIncidencias`; color por gravedad; `radar_propio` para «radar aquí» | `res/drawable/ic_alerta_*`, `ui/alertas/IconosAlerta.kt`, `ui/mapa/CapaRadares.kt`, `ui/mapa/CapaIncidencias.kt`, `ui/ajustes/ChipsVoz.kt` | sonnet |
| L2 · Avisos de vía | Redibujar los avisos de `ic_nota_*`; icono propio de cambio de rasante; paso de peatones; disco de 28 dp con dibujo de 19 en `CapaNotasMapa` | `res/drawable/ic_nota_*` (avisos), `ui/navegacion/notas/IconosNota.kt`, `ui/mapa/CapaNotasMapa.kt`, `IconosNotaTest.kt` | sonnet |
| L3 · Subtipos de incidencia | `SubtipoIncidencia` en el motor a partir de lo que `ClasificadorDatex` ya lee (TDD: es parseo de datos), su icono y el matiz en el bocadillo; obras programadas con borde discontinuo | `motor/alertas/Incidencia.kt`, `ClasificadorDatex.kt` y sus tests, `ui/alertas/IconosAlerta.kt`, drawables nuevos `ic_alerta_*` | sonnet |
| L4 · Notas, canales y posición | Curvas a lienzo 24, escuadra propia, `ic_modo_*` (campana para Alertas), valor por defecto `FLECHA` y orden de las opciones en Ajustes | `res/drawable/ic_nota_{der,izq,horquilla}*`, `ic_modo_*`, `IconosNota.kt`, `domain/ajustes/AjustesConduccion.kt`, `ui/mapa/MapaUiState.kt`, `VistaMapa.kt` | haiku (mecánico) con revisión del principal |
| L5a · Interfaz común | `Iconos.kt` a trazo (59) | `ui/comun/Iconos.kt` | haiku |
| L5b · Interfaz por pantallas | Comunidad, repetición, guiado, perfil, edición, fuerzas; borrar duplicados y apuntar a `Iconos` | `IconosComunidad.kt`, `IconosRepeticion.kt`, `IconosGuiado.kt`, `IconosFuerzas.kt`, los dos `IconoCompartir.kt` | haiku |
| L6 · Cierre | Ayuda de notas, tutorial y leyenda del editor con los dibujos nuevos; capturas a 440 dpi en claro y oscuro de cada pantalla tocada para el visto bueno de Joan | `ui/ajustes/AyudaNotasScreen.kt`, `ui/tutorial/*`, `ui/edicion/MapaEdicionTramo.kt` | sonnet |

Orden: L0 → L1 y L2 en paralelo (archivos disjuntos salvo las insignias de L0) → L3 → L4, L5a y L5b en paralelo → L6. L3 es el único con lógica nueva; el resto son dibujos y cableado.

## Consecuencias

- Cambian a la vez el mapa, el carrete de notas, «Qué canta», Ayuda, tutorial y casi todas las pantallas: hace falta la ronda de capturas a 440 dpi en claro y oscuro antes de publicar (MEMORIA, 2026-12-06).
- `MapaEdicionTramo.kt` redibuja a mano la cámara de `ic_alerta_radar` (lienzo 48): hay que rehacerla con el trazado nuevo.
- Los tests que comparan recursos (`IconosNotaTest`) cambian donde un tipo gana icono propio (cambio de rasante, escuadra).
- El motor gana `SubtipoIncidencia`; `TipoIncidencia` no cambia, así que filtros, voz y prioridad siguen igual.
- Las insignias del mapa son bitmaps con colores fijos (el mapa no sigue el tema): se han comprobado en la maqueta sobre mapa claro y oscuro; falta verlas sobre satélite en el dispositivo.
- VERIFICAR: qué subtipos de meteo (niebla, viento, nieve) llegan de verdad en los feeds de DGT, SCT y Trafikoa; el lector hoy solo guarda `environmentalObstructionType`. Si no llegan, esos tres iconos quedan en reserva.
- VERIFICAR: si el icono de posición se guarda siempre o solo cuando el usuario lo cambia; de eso depende que cambiar el valor por defecto alcance a las instalaciones existentes.

## ¿Afecta al producto?

Sí: todo es interfaz y lo decide Joan sobre la maqueta. Dudas para QUESTIONS.md, con recomendación:

1. **¿Una forma por familia en el mapa (placa, rombo, disco)?** Recomendado: sí. Es lo que más cambia la lectura de un vistazo.
2. **¿Icono propio para los subtipos de incidencia?** Opciones: los 6 de hoy; o 17 con subtipos más 4 matices en el bocadillo. Recomendado: subtipos, porque el dato ya se lee y solo falta dibujarlo.
3. **¿Radar en placa ámbar rellena?** Es la pieza más llamativa del mapa. Recomendado: sí; alternativa más discreta, placa carbón con borde ámbar.
4. **¿Incidencias graves en rombo rojo relleno?** Recomendado: sí; es pequeño y el rojo sigue siendo acento.
5. **¿Stop como octógono macizo?** Alternativa: contorno, pero vuelve a parecerse a «cortada». Recomendado: macizo.
6. **¿Toda la interfaz pasa de relleno a trazo?** Recomendado: sí, por lotes, porque es el estilo que ya aprobó en los trofeos.
7. **¿Frenada y aceleración como dobles galones?** Recomendado: sí; hoy son pausa y reproducir.
8. **Flecha por defecto: ¿también para quien ya tiene la app instalada y nunca eligió icono?** Recomendado: sí; quien eligió uno lo conserva.
9. **¿Se quedan las maniobras A, B y C como están?** Recomendado: sí.

## Fuentes

- Código del repositorio a 2026-12-11: `app/src/main/res/drawable/`, `ui/comun/Iconos.kt`, `ui/navegacion/notas/IconosNota.kt`, `ui/alertas/IconosAlerta.kt`, `ui/mapa/CapaRadares.kt`, `ui/mapa/CapaIncidencias.kt`, `ui/mapa/CapaNotasMapa.kt`, `ui/mapa/InterruptoresHoja.kt`, `ui/ajustes/ChipsVoz.kt`, `ui/perfil/vitrina/IconosTrofeo.kt`, `motor/notas/Avisos.kt`, `motor/notas/DetectorRasantes.kt`, `motor/alertas/ClasificadorDatex.kt`, `domain/marca/PaletaMarca.kt`.
- docs/investigacion/incidencias-dgt.md (feeds DATEX de DGT, SCT y Trafikoa).
- Señales de referencia del catálogo oficial español: P-17 (estrechamiento), P-26 (desprendimientos), R-402 (glorieta), R-2 (stop), R-1 (ceda el paso).
- Los trazados propuestos son dibujos propios hechos para esta propuesta; no se toma ninguno de librerías externas.

## Anexo: iconos de posición (2026-12-13)

Encargo posterior de Joan, con la iconografía ya aprobada: rehacer los iconos de posición (`IconoPosicion`), 10 para elegir y personalizables. Solo diseño; la maqueta la publica el agente principal.

### Decidido por Joan

- **Estilo «Miniatura»** (la propuesta B): media cara en sombra, brillo, contorno fino y sombra en el suelo. Se descarta la propuesta A, de tinta plana.
- **Paleta cerrada de 8 colores**: latón, rojo, blanco, azul, verde, naranja, violeta y carbón.
- **Ocho iconos aprobados**: flecha (sin cambios, por defecto), galones (la antigua Flecha WRC), delta, gota, casco (el jet de la marca visto desde arriba, con pico hacia delante), coche de rally, monoplaza y clásico.
- **Fuera** el faro y el dorsal. El dorsal de hasta 2 caracteres se mantiene como opción en los iconos que lo admiten.

### Candidatos para los dos huecos (a elegir dos)

| Candidato | Qué es | Rumbo | Dorsal |
|---|---|---|---|
| Moto | Vista desde arriba: carenado, manillar y casco del piloto en acento | Rueda delantera y manillar | No |
| Kart | Chasis corto con ruedas gordas, parachoques y pontones en acento | Morro | Sí |
| Helicóptero | El de la retransmisión: fuselaje, patines, cola y rotor | Morro y cola | No |
| Trombito | El casco de la marca con la campana dorada del trombón por delante | Campana | No |

### Personalización

| Ajuste | Opciones |
|---|---|
| Color principal y de acento | Los 8 de la paleta; cada icono trae los suyos de fábrica |
| Contorno | Oscuro (por defecto), claro o sin contorno |
| Halo | Disco translúcido del color principal bajo el icono, sí o no |
| Tamaño | 40, 48 (por defecto) o 56 dp |
| Dorsal | Hasta 2 caracteres, en coche de rally, monoplaza, clásico y kart; gira con el icono |

Pantalla de Ajustes (y accesible desde el mapa): vista previa en vivo sobre mapa claro, oscuro y satélite; rejilla de 5 × 2 iconos; muestras de color; contorno, halo y tamaño con iconos; campo de dorsal solo si el icono lo admite; restablecer.

### Para implementar

- Cada icono, un vector de 48 × 48 que apunta hacia arriba con el giro en el centro; se rasteriza a bitmap con los colores elegidos (más 4 dp de margen para halo y sombra) y se entrega al mapa como imagen de rumbo.
- `IconoPosicion` pasa de 4 a 10 valores. `FLECHA_WRC`, `COCHE_RALLY` y `CASCO` se conservan como nombres y migran a Galones, Coche de rally y Casco, así no se pierde la elección guardada.
- Ajustes nuevos en `AjustesConduccion`: principal, acento, contorno, halo, tamaño y dorsal.

### Dudas de producto (para QUESTIONS.md)

1. **¿Qué dos candidatos entran?** Recomendado: moto y helicóptero, que aportan siluetas nuevas; el kart se parece al monoplaza y Trombito al casco.
2. **¿El dorsal gira con el icono?** Recomendado: sí; mantenerlo derecho exige dos capas en el mapa.
3. **¿La flecha también se puede recolorear?** Recomendado: sí; en latón queda idéntica a la de hoy.
