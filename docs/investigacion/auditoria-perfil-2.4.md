# Auditoría de Perfil, vitrina, Mis carreteras y Resumen de viaje (v2.4)

> Propósito: decidir qué se quita, qué se fusiona y cómo se dibuja cada dato en Perfil, medallas, Mis carreteras y Resumen de viaje antes de la fase 2 de la 2.4 · Audiencia: agente principal y Joan · Actualizado: 2026-12-11 · Relacionado: ROADMAP.md (v2.4), docs/MEMORIA.md § Estilo/UI, docs/DECISIONES.md § Interfaz

## Contexto

Joan pidió menos texto y más dato de un vistazo: Perfil con «muchísimo texto explicativo», medallas «círculos con iconos», análisis G «súper escueto», Temporada y Tablero repetidos, Mis carreteras «la misma batida».

Auditado con un perfil real restaurado en el emulador (440 dpi, claro y oscuro) y el código de `ui/perfil`, `ui/miscarreteras`, `ui/resumen`, `ui/comun`, `motor/perfil/Medallas.kt` y `motor/fuerzas`. Volumen del perfil: 38 viajes, unos 880 km, 14 h, 6 semanas, 60 tramos, 101 pasadas, 24 medallas evaluables (13 conseguidas). **Las cifras, fechas y carreteras de los esquemas son inventadas.**

### Qué hay hoy (medido en pantalla)

| Pantalla | Alto a 440 dpi | Bloques | Problema principal |
|---|---|---|---|
| Perfil · Temporada | ~9 pantallas | 10 tarjetas | El 55 % del alto son listas de texto (hitos, carné, récords) |
| Perfil · Tablero | ~3 pantallas | 8 tarjetas «cifra + frase» | Cada frase repite la cifra que tiene encima |
| Medallas | ~2,5 pantallas | 24 círculos | Sin valor, sin progreso, sin baremos |
| Mis carreteras · Mapa | lista de ~70 filas | 1 frase de 4 datos por fila | La frase se parte en 3 líneas |
| Ficha de carretera | ~3 pantallas | 5 bloques | Los tramos salen dos veces (regla y lista) |
| Resumen de viaje | ~3 pantallas | 5 cifras + 3 frases + lista | El análisis G es una frase |

### Hallazgos con datos reales

1. **Tres bloques cuentan lo mismo.** «Tu carretera» (Tablero), «Tus carreteras» (Cómo conduces) y el carné enseñan el mismo ranking. Kilómetros y viajes salen 4 veces (ficha, cabecera del Tablero, Cómo conduces, resumen del mes).
2. **El carné tiene 68 placas y unas 47 son calles.** Solo unas 20 tienen referencia (Ma-…). Las calles ocupan 2 pantallas, se cortan («Carrer de Sant Ma») y no dicen nada.
3. **Ese mismo recuento infla logros.** «Carreteras distintas» cuenta calles: da el oro de Explorador (baremo 60) y el hito de 50 con unas 20 carreteras de verdad.
4. **Hitos y medallas son dos sistemas para lo mismo.** Kilómetros, curvas, carreteras y racha tienen umbrales en los dos. Los hitos son 13 líneas con estrella.
5. **El detalle de una medalla sale fuera de la pantalla.** Se pinta bajo la rejilla: al tocar una medalla de las filas de arriba no cambia nada visible.
6. **Las medallas sin dato desaparecen.** Sin datos de G suficientes, las 8 de estilo no existen; el contador «13 de 24» cambia de denominador sin avisar.
7. **El contador no se puede completar.** Pie de plomo y Ciudadano ejemplar se excluyen; Secundarias, Autovía y Barrio también (60 + 40 + 50 %).
8. **El estilo G se presenta como global y es una muestra.** Solo 5 de 38 viajes tienen fuerzas (unos 120 km de 880). No se dice.
9. **El Resumen repite la llegada tres veces** (dos tarjetas, frase roja y «Conclusión») y saca conclusiones de calles de 300–500 m («82 % más rápido que tu media»).
10. **Récords con mejoras imposibles.** Un tramo de 1 km «mejora» casi 5 min: la pasada anterior fue con tráfico o parada. Ensucia la vitrina de récords.
11. **Tema claro.** Las medallas sin nivel salen marrón oscuro con icono negro, y la plata se pierde sobre la tarjeta gris.
12. **A 440 dpi** el nombre del tramo se corta («Ma-… · km ~0,0→~5,0 · ha…») y las placas largas empujan el texto a 3 líneas.
13. **Las horas llevan a error.** Hay «velocidad media 63 km/h con paradas» en Temporada y «ritmo 69 km/h en marcha» en Tablero. Dos cifras para la misma pregunta.

## Alternativas

| Alternativa | Pros | Contras | Licencia | Madurez / versión verificada |
|---|---|---|---|---|
| A · Recortar textos y dejar las dos pestañas | Barato, sin riesgo | Sigue duplicado; no hay vitrina ni rosa G | — | Código actual (2.3.0) |
| B · Perfil único con bloques visuales, vitrina en pantalla propia y análisis G en el Resumen | Responde a todo lo pedido; reutiliza `motor` sin cambios salvo `Medallas` | 6–8 componentes nuevos en `ui/comun`; tests de Compose nuevos | — | Diseño de este documento |
| C · Perfil en 3 pestañas (Piloto, Conducción, Vitrina) | Pantallas cortas | Vuelve a esconder KPIs tras pestañas, que es la queja | — | Descartada |

## Recomendación

Alternativa **B**. Reglas para todas las pantallas:

- **Cero parrafadas**: cada bloque es título corto + gráfico o cifra. Como mucho una línea de ayuda, en `Ayuda`, y solo si el gráfico no se explica solo.
- **Una cifra, un sitio.** Si un dato ya sale arriba, no se repite abajo.
- **El detalle va detrás de un toque** (hoja inferior), nunca debajo en texto.
- **Solo carreteras con referencia** en rankings y placas; las calles se agrupan en un contador.
- **Color con significado fijo**: latón = dato, rojo = acento y pico, verde/rojo de `LocalColoresRally` solo para deltas. Nunca fondo rojo.
- Todo se prueba a 440 dpi en claro y oscuro (MEMORIA 2026-12-02 y 2026-12-06).

### 1 · Perfil único (Temporada + Tablero)

**Se quita**

| Elemento | Motivo | Dónde queda el dato |
|---|---|---|
| Selector Temporada / Tablero | Una sola vista | — |
| «Los puntos salen de…» y «Siguiente nivel: …» | Texto fijo | Hoja al tocar el anillo de nivel |
| Tarjeta Racha | Parrafada para un número | Chip en la cabecera y puntos bajo las barras de semanas |
| Lista de hitos (13 filas) | Duplicado de medallas | Fechas en la escalera de baremos de cada trofeo |
| Carné con 68 placas | Engorroso | Bloque «Tus carreteras» (5 filas) y Mis carreteras |
| Tarjeta «Resumen del mes» con botón y nota | Botón «en medio» | Conmutador Todo/Mes en los KPIs e icono de compartir en la barra |
| 8 tarjetas de conclusión con frase | La frase repite la cifra | Cada cifra va a su bloque (tabla de abajo) |
| «Con las paradas incluidas» y velocidad media con paradas | Dos medias distintas | Solo el ritmo en marcha |
| 3 enlaces de ancho completo | 3 tarjetas para 3 iconos | Fila de 3 botones con icono |

**Se fusiona**

| Antes | Después |
|---|---|
| Ficha + Racha + cabecera del Tablero | **Cabecera de piloto** |
| Km, viajes, horas, ritmo, curvas, carreteras, récords (5 sitios) | **Rejilla de KPIs** |
| Km por semana + racha | **Actividad** |
| Último viaje + «Último viaje frente a tu ritmo» | **Fila de último viaje** con delta |
| Cómo conduces + Estilo + «Curva tipo» + «Velocidad en curva» | **Cómo conduces** |
| «Tu carretera» + «Tus carreteras» + carné + «La más revirada» | **Tus carreteras** |
| Vitrina de récords + conclusión «Récords» | **Récords** (3 filas) |
| Medallas + hitos | **Vitrina** (estante resumen + pantalla propia) |

**Jerarquía de KPIs**

| Nivel | Dato | Visualización |
|---|---|---|
| 1 | Nivel, % al siguiente, racha | Anillo con % dentro, nombre y chip |
| 2 | Km · viajes · horas · ritmo en marcha · curvas · carreteras | Rejilla 3 × 2 de cifras con delta del mes |
| 3 | Actividad de 12 semanas y último viaje | Columnas + fila con delta |
| 4 | Estilo: suavidad, rosa G, picos, límite, vías, curvas | Anillo, rosa, barras apiladas, columnas |
| 5 | Trofeos | Estante |
| 6 | Récords y carreteras | 3 y 5 filas con barra |

**Wireframe** (393 dp de ancho; una pantalla y media en vez de doce)

```
┌────────────────────────────────────────┐
│ ←  PERFIL DEL PILOTO              [⤴]  │  compartir = icono de barra
│    ▔▔▔▔                                │
│ ┌────────────────────────────────────┐ │
│ ▌  ╭────╮  PILOTO NACIONAL           │ │  toque → hoja «Tus puntos»
│ ▌  │ 42%│  faltan 1.330 pts          │ │
│ ▌  ╰────╯  [⚡ 5 sem]  [★ 11]        │ │  racha · trofeos
│ └────────────────────────────────────┘ │
│  ( Todo │ Mes )                        │  conmutador pequeño
│ ┌──────────┐┌──────────┐┌──────────┐   │
│ │ 640      ││ 27       ││ 10,5     │   │
│ │ km  ▲180 ││ viajes   ││ horas    │   │
│ ├──────────┤├──────────┤├──────────┤   │
│ │ 66       ││ 1.120    ││ 17       │   │
│ │ km/h     ││ curvas   ││ carret.  │   │
│ └──────────┘└──────────┘└──────────┘   │
│ ┌────────────────────────────────────┐ │
│ │ ⚑ Último viaje · 3 dic       ▼4 → │ │  24,6 km · 62 km/h
│ └────────────────────────────────────┘ │
│ ┌ Actividad ─────────────── 12 sem ──┐ │
│ │                              ▇     │ │
│ │  ▃  ▂  ▁  ▃  ▂               █     │ │  semana actual en rojo
│ │  ●  ●  ●  ●  ●               ●     │ │  ● = semana con salida
│ │  L ░▒░░  M ▒▓░░  X ░░░░  …         │ │  cuándo conduces (7 × 4)
│ └────────────────────────────────────┘ │
│ ┌ Cómo conduces ───── 6 viajes con G ┐ │
│ │  ╭────╮       ·  ▓▓  ·             │ │
│ │  │ 82 │     ░ ▒▓██▓▒ ░             │ │  anillo de suavidad
│ │  ╰────╯       · ▒▓▒ ·              │ │  + rosa G acumulada
│ │  Suave            ↑ frenada        │ │
│ │  Frenada  ▇▇▇▇▇▇▇░░░│░░  0,38 g    │ │  │ = umbral de brusca
│ │  Acelera  ▇▇▇▇░░░│░░░░░  0,22 g    │ │
│ │  Curva    ▇▇▇▇▇▇▇▇│▇░░░  0,43 g    │ │
│ │  Límite   ████████████████▒ 6 %    │ │  apilada: dentro / sobre
│ │  Vías     ██████████▓▓▓▒░  55·30·10│ │  apilada: 5 tipos
│ │  Curvas   ▁ ▁ ▂ ▃ ▅ █ ▁ ▁          │ │  grado 1…6 · esc · horq
│ │  km/h     – – 33 41 50 70          │ │  velocidad de paso
│ └────────────────────────────────────┘ │
│ ┌ Vitrina ───────────── 11  Ver → ───┐ │
│ │   🏆    🏆    🥈    🥈    🥉   ›   │ │  oro primero, deslizable
│ │  ══════════════════════════════    │ │  estante
│ │  Casi: Cazacurvas ▇▇▇▇▇▇░ 58 %     │ │  el más cerca de subir
│ └────────────────────────────────────┘ │
│ ┌ Récords ─────────────── 12  Ver → ─┐ │
│ │ [Ma-10] ↗ km 0–5   03:51,2   −9,8s │ │
│ │                    ╲_╱╲__  6 pas.  │ │  evolución del tramo
│ │ [Ma-1101] ↙ …      02:31,7   −6,1s │ │
│ └────────────────────────────────────┘ │
│ ┌ Tus carreteras ──────── 17  Ver → ─┐ │
│ │ [Ma-10]   ▇▇▇▇▇▇▇▇▇▇▇▇  310 km ×18 │ │
│ │ [Ma-1101] ▇▇░░░░░░░░░░   74 km ×12 │ │
│ │ [Ma-2141] ▇░░░░░░░░░░░   41 km  ×4 │ │  ⟳ = la más revirada
│ └────────────────────────────────────┘ │
│   [⏱ Viajes] [〰 Carreteras] [👥 Grupos]│
└────────────────────────────────────────┘
```

**Qué visualización y por qué**

| Dato | Visualización | Por qué |
|---|---|---|
| Progreso de nivel | Anillo con % al centro | Una proporción hacia una meta: se lee sin leer |
| Racha | Chip con rayo + puntos bajo las columnas | El número arriba, la prueba (semanas sin hueco) en el gráfico |
| Acumulados | Cifra grande con etiqueta de una palabra | Son magnitudes sueltas: no necesitan gráfico |
| Delta del mes | Flecha y cifra pequeña en verde/rojo | Compara sin ocupar otra tarjeta |
| Km por semana | Columnas, la actual en rojo | Serie temporal corta |
| Cuándo conduces | Rejilla de calor 7 días × 4 franjas | Dos dimensiones categóricas con un recuento |
| Suavidad | Anillo 0–100 con etiqueta | Nota sobre un máximo |
| Dirección de las fuerzas | Rosa G | Es un dato polar: dirección e intensidad |
| Picos | Barra con marca de umbral | El pico solo no dice nada; contra el umbral de «brusca» sí |
| Tiempo sobre el límite, tipos de vía | Una barra apilada al 100 % | Son partes de un todo; 5 barras separadas mienten sobre la suma |
| Curvas por grado + velocidad de paso | Columnas con la velocidad debajo | Une dos conclusiones en un gráfico de 8 columnas |
| Récords | Fila con delta y sparkline | La tendencia vale más que la fecha |
| Carreteras | Placa + barra + km + veces | Ranking: la barra ordena de un vistazo |

**Hoja «Tus puntos»** (al tocar el anillo): barra apilada con de dónde salen los puntos (km, curvas, carreteras, semanas) y la escalera de los 6 niveles con «tú» marcado. Ayuda de una línea: «La velocidad no puntúa».

**Compartir**: icono en la barra superior. Abre una hoja con el póster del mes, flechas ‹ mes › y el botón. La nota de privacidad queda en una línea dentro de la hoja.

### 2 · Vitrina de trofeos

**Forma por nivel**: la silueta dice el nivel, el color lo refuerza. Así funciona en claro, en oscuro y sin distinguir colores.

```
  sin conseguir     bronce          plata            oro          de carácter
     ┌ ─ ┐          ╲   ╱          ╲___╱          ╲╲___╱╱           ╱▔▔▔╲
     ╎ ░ ╎          ( ◉ )          │ ◉ │        ⟨ │ ◉ │ ⟩          │  ◉  │
     ╎▒▒▒╎           ╰─╯           ╰┬─┬╯          ╰─┬─╯             ╲___╱
     └ ─ ┘                          ═╧═          ═══╧═══
   silueta que      medalla con    copa sin asas   copa con asas,   escudo
   se llena         cinta          y peana baja    laureles y peana (sin niveles)
```

| Nivel | Forma | Material (degradado de 3 paradas + brillo) |
|---|---|---|
| Bronce | Medalla redonda con cinta roja | `#E0A268 → #C9803D → #8A4F1E` |
| Plata | Copa sin asas, peana baja | `#F2F4F7 → #C3C9D0 → #8E97A3` |
| Oro | Copa con asas, laurel y peana alta | `#FBE28A → #F2C230 → #B8860B` |
| De carácter (sin niveles) | Escudo biselado | Latón del tema; franja roja si es «picante» (Kamikaze, Frenazo, Cohete, Pie de plomo, Exceso) |

- Icono de la medalla **grabado** en el centro: el mismo `ImageVector`, en el tono oscuro del metal.
- Contorno de 1 dp en el tono oscuro: arregla el contraste del tema claro.
- Peana negra con el nombre en una línea (autoajuste de `TextoUnaLinea`). Sin la palabra «Bronce»: va en la descripción accesible.
- Todo en `Canvas` (`Path` + `Brush.linearGradient`), sin imágenes: escala a cualquier tamaño.

**Estantes** (pantalla propia, 3 por estante a 440 dpi)

```
┌────────────────────────────────────────┐
│ ←  VITRINA                    11 ★     │
│  ( Todas │ Conseguidas │ Cerca )       │
│  RECORRIDO                    7 / 10   │
│     🏆         🏆         🥈           │
│  Explorador  Récord man  Kilómetros    │
│  ════════════════════════════════════  │
│     🥈         🥉        ┌ ─ ┐         │
│  Cazacurvas  Constancia  ╎▒▒▒╎ 76 %    │
│   ▬▬▬▬▭▭     ▬▬▭▭▭▭     Viaje largo   │  barra fina = hacia el siguiente
│  ════════════════════════════════════  │
│  ESTILO          con G: 140 km         │
│     ⛊        ┌ ─ ┐      ┌ ─ ┐         │
│    Seda      ╎▒░░╎ 17 %  ╎🔒 ╎         │  🔒 = faltan datos
│  ════════════════════════════════════  │
└────────────────────────────────────────┘
```

- Estantes por categoría: Recorrido, Vías, Estilo, Horario. Dentro, de mayor a menor nivel.
- Línea de estante con sombra corta debajo del trofeo.
- **Sin conseguir**: silueta con trazo discontinuo que **se llena desde abajo** según el progreso, y el % debajo. Nunca un círculo gris mudo.
- **Sin datos** (p. ej. menos de 20 km con G): silueta con candado y «faltan 12 km con G». No desaparece.
- Conseguida con nivel siguiente: barra fina debajo hacia el siguiente.
- Filtro «Cerca»: las que pasan del 60 %.

**Detalle expandido** (hoja a pantalla casi completa; deslizar a los lados pasa al trofeo vecino)

```
┌────────────────────────────────────────┐
│                  ╲___╱                 │
│                  │ ◉ │      ← 160 dp   │
│                  ╰┬─┬╯                 │
│                   ═╧═                  │
│              KILÓMETROS                │
│         640 km · Plata · 2 dic         │  por qué: valor, nivel, fecha
│                                        │
│  Hacia el oro                    9 %   │
│  ▇▇▇░░░░░░░░░░░░░░░░░░░░░░░           │
│  faltan 1.360 km · ~12 semanas         │  a tu ritmo de 12 semanas
│                                        │
│  🥉─────────🥈──▼──────────────🏆      │  escalera de baremos
│  100        500 tú             2.000   │
│  9 nov      2 dic 640                  │
│                                        │
│  ‹ Récord man            Horas ›       │
└────────────────────────────────────────┘
```

- **Por qué**: una línea con valor actual, nivel y fecha en que se consiguió (sale de los hitos actuales).
- **Progreso**: barra al siguiente nivel, «faltan N» y la proyección con el ritmo de las últimas 12 semanas. Sin ritmo, sin proyección.
- **Escalera de baremos**: pista horizontal con los 3 escalones, su umbral, su fecha y el marcador «tú». Tramos de igual ancho entre escalones (los umbrales crecen ×4 o ×5: en escala lineal el bronce no se vería).
- **De carácter**: pista de un solo umbral con «tú» (p. ej. «tú 5 % · umbral 60 %»). Si el baremo es «como mucho», la pista se pinta invertida.
- **Oro**: sin barra; «Máximo nivel» y las tres fechas.
- La frase con humor actual («La DGT te adora») se conserva como única línea de ayuda, en `Ayuda`.

**Animación**

| Momento | Animación | Duración |
|---|---|---|
| Abrir detalle | El trofeo crece desde su estante (`sharedBounds`) | 300 ms |
| Ya abierto | Un barrido de brillo en diagonal y balanceo de ±4° (`rotationY`) | 600 ms + bucle de 3 s |
| Barra y marcador «tú» | Se llenan de 0 al valor | 500 ms |
| Trofeo nuevo desde la última visita | Salto con rebote, brillo y vibración corta; punto rojo en el estante hasta abrirlo | 450 ms |
| Subida de nivel | La forma anterior se funde en la nueva | 400 ms |

Con las animaciones del sistema apagadas, todo es estático.

**Modelo que necesita** (`motor/perfil/Medallas.kt`)

- `EstadoMedalla`: `valor`, `unidad`, `baremos` (nivel y umbral), `siguiente`, `progreso` 0..1, `sentido` (mayor o menor es mejor), `fechas` por nivel y `faltaMuestra` (km que faltan para poder evaluarla).
- `Medalla.categoria` (recorrido, vías, estilo, horario) y `caracter` (neutra o picante).
- `evaluar()` devuelve las 24 siempre; las no evaluables, con `faltaMuestra`.
- Los umbrales salen del texto de `descripcion` y pasan a datos; la frase queda solo con el humor.

### 3 · Análisis G del Resumen de viaje

Sustituye a «Suavidad 90 · Bruscas: 0 frenadas, 0 aceleraciones, 0 curvas».

```
┌ Fuerzas G ─────────────────────────────┐
│  ╭────╮            ↑ frenada           │
│  │ 88 │         ·  ▒▓▓  ·              │
│  ╰────╯      ·  ░▒▓█①▓▒░  ·            │  ①…⑤ = picos, en su
│  Suave    ←  ░▒▓▓  +  ▓②▒░  →          │  dirección y a su g
│              ·  ░▒▓④▒░ ③ ·             │
│  ⏸ 1          ·  ░▒░  ·                │  anillos 0,2 · 0,3 · 0,45 g
│  ▶ 0               ↓ acelera           │
│  ↷ 2                                   │
│  Más tiempo: frenando en curva a dcha. │  única línea de texto
├────────────────────────────────────────┤
│ ① ⏸↷  0,43 g ▇▇▇▇▇▇▇▇▇  min 12   ◎    │  ◎ = ver en el mapa
│ ② ↷   0,39 g ▇▇▇▇▇▇▇▇░  min 27   ◎    │
│ ③ ▶   0,24 g ▇▇▇▇▇░░░░  min 3    ◎    │
│ ④ ⏸   0,21 g ▇▇▇▇░░░░░  min 31   ◎    │
│ ├──①───────③──────②────④──────┤      │  dónde, en el tiempo
│ 0                           42 min     │
└────────────────────────────────────────┘
```

**Rosa de calor**

- 8 sectores × 4 anillos (lo que guarda `RosaG`). El color de cada celda es su parte del tiempo: de fondo de tarjeta a latón y a rojo en la más caliente. Escala secuencial de un solo tono; funciona en claro y oscuro.
- **Misma geometría que el medidor en vivo**: frenada arriba, aceleración abajo. Lo que se aprende conduciendo vale aquí.
- Borde exterior a **0,6 g**, no a 1 g: con picos de 0,2–0,45 g, a escala de 1 g todo quedaría apelotonado en el centro. Si un viaje pasa de 0,6 g, el borde sube a 1 g.
- Etiquetas en los 4 ejes con icono y una palabra. Los 4 sectores combinados no llevan etiqueta: los explica la línea «Más tiempo: …».
- Las etiquetas hablan de la **maniobra** (lo que hace el coche), no de la fuerza. La celda que `RosaG` llama «frenada derecha» se rotula «frenando en curva a izquierdas».
- Por debajo de 0,1 g no se pinta nada: centro vacío con una cruz.
- Tamaños: 220 dp en el Resumen, 120 dp en el Perfil (sin picos).

**Picos**

- Hasta 5, numerados del mayor al menor. El mismo número sale en la rosa, en la lista, en la línea de tiempo y en el mapa.
- En la rosa van en su dirección real y a su distancia real en g; el mayor, con aro rojo.
- Fila: número, icono del tipo (6 tipos de `TipoPicoG`), g en cifra grande, barra sobre la escala de la rosa y minuto del viaje.
- Tocar la fila o ◎ sube al mapa, centra el pico y lo hace latir.
- **Mapa**: los picos son marcadores numerados sobre la traza coloreada; rojo el mayor, latón el resto. Tocar un marcador resalta su fila.
- Línea de tiempo: una pista con las 5 marcas. Dice si los picos fueron al salir, a mitad o al llegar.

**Contadores de bruscas**: 3 iconos con su número a la izquierda. Si los tres son 0, un solo chip «Sin bruscas ✓».

**Viajes anteriores a la 2.4** (sin rosa): anillo de suavidad y los 3 picos como barras. Ayuda: «Sin rosa: viaje anterior a la 2.4».

**Sin datos de fuerzas**: el bloque no sale.

### 4 · Resto del Resumen de viaje

**Se quita**: las tarjetas «Conclusión» (repiten la llegada y hablan de calles), la frase roja bajo la llegada, «Tu media: N km/h» en cada fila y las calles sin referencia de menos de 1 km.

**Se fusiona**: 5 tarjetas de cifras → 1 fila de 3 + 1 línea; llegada real y prevista → 1 barra.

```
┌────────────────────────────────────────┐
│ ←  RESUMEN DEL VIAJE                   │
│    3 dic · 17:20                       │
│ ┌──────── mapa por velocidad ────────┐ │
│ │        ①      ②                    │ │  picos numerados
│ └────────────────────────────────────┘ │
│  ▁▂▅▇▇▆▇▇▅▂▁▃▅▇▇▇▆▃▁   108 máx        │  velocidad a lo largo del viaje
│ ┌──────────┐┌──────────┐┌──────────┐   │
│ │ 24,6 km  ││ 31:12    ││ 62 km/h  │   │
│ │          ││ en marcha││ ▼4 vs tú │   │
│ └──────────┘└──────────┘└──────────┘   │
│  Llegada  ▇▇▇▇▇▇▇▇▇▇▇▇▇▇│▇  +2 min    │  │ = previsto
│ ┌ Fuerzas G ─ (bloque de arriba) ────┐ │
│ ┌ Tramos ────────────────────────────┐ │
│ │ [Ma-10] ↗ km 0–5  03:58,0   +6,8 s │ │
│ ┌ Carreteras ────────────────────────┐ │
│ │ [Ma-10]   14,2 km   ░░░▒│      −4 %│ │  barra divergente: tu media
│ │ [Ma-1101]  6,1 km       │▒     +2 %│ │  en el centro
│ │ [Ma-2141]  2,3 km  ░▒▒▒▒│     −12 %│ │
│ │ + 5 calles · 2,0 km                │ │
│ └────────────────────────────────────┘ │
└────────────────────────────────────────┘
```

| Dato | Visualización | Por qué |
|---|---|---|
| Velocidad durante el viaje | Área fina bajo el mapa, con la máxima marcada | Ya hay velocidad punto a punto; hoy solo se usa para colorear |
| Llegada | Barra con marca de lo previsto y delta | Un dato, un sitio |
| Carreteras frente a tu media | Barra divergente centrada en 0 | El signo y el tamaño se ven sin leer |
| Tramos | Fila con placa, sentido, tiempo y delta | Igual que Récords del Perfil |

### 5 · Mis carreteras

**Lista (pestaña Mapa)**

- Se quita «Ordenadas por kilómetros conducidos»: lo dice el selector.
- La fila deja de ser una frase. Enseña **placa, barra y 2 cifras**; la cifra destacada es la del orden activo.
- «Última vez» solo sale con el orden Reciente.
- Las calles sin referencia van a un grupo plegado al final: «Calles · 30».

```
│  ( Uso │ Curvas │ Reciente )           │
│ ┌────────────────────────────────────┐ │
│ │ [Ma-10]   ▇▇▇▇▇▇▇▇▇▇▇▇  310 km  ×18│ │
│ │ [Ma-1101] ▇▇░░░░░░░░░░   74 km  ×12│ │
│ │ [Ma-2141] ▇░░░░░░░░░░░   41 km   ×4│ │
│ │ ▸ Calles · 30                      │ │
```

| Orden | Cifra destacada | Segunda cifra |
|---|---|---|
| Uso | km | × viajes |
| Curvas | curvas/km | km |
| Reciente | fecha corta | km |

**Pestaña Tramos**: el nombre deja de ser una cadena que se corta. Placa + «km 0–5» + flecha de sentido en la primera línea; destino en la segunda; tiempo y sparkline a la derecha.

**Ficha de carretera**

```
┌────────────────────────────────────────┐
│ ←  [Ma-1101]                           │
│ ┌────────┐┌────────┐┌────────┐┌──────┐ │
│ │ 74     ││ 12     ││ 71     ││ 2,1  │ │  KPIs arriba
│ │ km     ││ viajes ││ km/h   ││ c/km │ │
│ └────────┘└────────┘└────────┘└──────┘ │
│ ┌──────────── mapa ──────────────────┐ │
│ └────────────────────────────────────┘ │
│  ( Uso │ Velocidad )   ▬1 ▬2–4 ▬5–9 ▬10+│
│ ┌ Sentidos ──────────────────────────┐ │
│ │  ↗ 68 km/h ×5      ↙ 75 km/h ×7    │ │  destino en la descripción
│ │  ▁▂▃▃▅▅▆           ▃▃▅▅▆▆▇         │ │  ritmo viaje a viaje
│ ├ Curvas ────────────────────── 160 ─┤ │
│ │  ·  ·  ·  ▁  ▃  █  ·  ·            │ │  columnas, no 8 filas
│ │  1  2  3  4  5  6  ⌐  ∩            │ │
│ ├ Tramos ────────────────────────────┤ │
│ │ ↗ ├████████████████████████┤       │ │  la regla es el selector
│ │ ↙    ├████████████████████┤        │ │
│ │   0     1     3     4     5 km     │ │
│ │ ┌────────────────────────────────┐ │ │
│ │ │ km 0–5 ↗  03:51,2   6 pasadas  │ │ │  el tramo tocado
│ │ │ media 04:10,0 · ideal 03:47,5 →│ │ │
│ │ └────────────────────────────────┘ │ │
└────────────────────────────────────────┘
```

- La frase «N km en N viajes · N km/h · N curvas/km» pasa a 4 cifras.
- «Los tramos sobre la carretera» y «Tus tramos en esta carretera» son un bloque: la regla selecciona y debajo sale una sola tarjeta.
- Curvas por grado: de 8 filas (5 a cero) a 8 columnas. Ahorra dos tercios del alto.
- Ayuda de una línea solo en la regla: «Toca una franja».

### 6 · Componentes comunes (`ui/comun`)

| Componente | Qué hace | Sustituye o une |
|---|---|---|
| `AnilloWrc` | Anillo de progreso con cifra al centro | Barra de nivel, cifra suelta de suavidad |
| `RosaG` | Rosa de calor 8 × 4 con picos opcionales | Frase de estilo del Resumen |
| `Sparkline` | Línea o área mínima sin ejes | — (nuevo) |
| `ColumnasWrc` | Columnas con etiqueta y resalte | `BarrasSemana`, `TarjetaCurvasPorGrado` |
| `FilaBarra` | Etiqueta o placa + barra + cifra | `BarraProgresoWrc` con texto, `FilaBarra` privada de curvas, barras de tipo de vía |
| `BarraApilada` | Partes de un 100 % con leyenda corta | 5 barras de tipo de vía, texto del límite |
| `BarraDivergente` | ± frente a un centro | `DiferenciaDeLaVia` |
| `ChipDelta` | Delta en verde/rojo con signo | `DiferenciaDelTramo`, mejora de récord, frase de llegada |
| `KpiWrc` + `RejillaKpi` | Cifra, etiqueta de una palabra, delta o sparkline | `TarjetaDato` (se amplía), `FilaDato`, `FilaEstilo` |
| `EncabezadoBloque` | Icono, título, contador y acción «Ver →» | `EtiquetaConIcono`, dos `TituloSeccion`, dos `Subtitulo` |
| `CalorSemana` | Rejilla 7 × 4 | — (nuevo) |
| `Trofeo`, `EstanteVitrina`, `HojaTrofeo`, `EscaleraBaremos` | La vitrina | `Insignia`, `CirculoInsignia`, `DetalleMedalla` |
| `FilaTramo` | Placa + km + sentido + tiempo + delta | Filas de récord, de tramo hecho y de tramo de la ficha |

Todos toman los colores del tema y de `LocalColoresRally`; ningún color fijo salvo los metales.

### 7 · Datos que hoy no se aprovechan

| Dato (dónde está) | Hoy | Uso propuesto |
|---|---|---|
| Hora y día de salida (`recorrido.inicioMs`) | Solo para Madrugador y Búho | `CalorSemana`; progreso «3 de 5» en esas dos medallas |
| Velocidad punto a punto (`recorrido_punto`, ~44.000 puntos) | Color del mapa | Perfil de velocidad del viaje; % del tiempo parado |
| Tiempo previsto frente a real (`tiempoPrevistoS`, `llegadaEstimadaS`) | Una frase por viaje | KPI «Puntualidad» (desvío medio) y su tendencia; llegas más tarde de lo previsto de forma sistemática: sirve también para calibrar la ETA |
| Evolución por tramo (`PuntoEvolucion`) | Solo en el detalle del tramo | Sparkline en Récords, Tramos y ficha |
| Sectores y microsectores (`pasada.marcas`) | Deltas en vivo | «Ideal» (suma de mejores sectores) frente al mejor real; sector donde más pierdes |
| Fechas de los hitos (`Hito.conseguidoMs`) | Lista de texto | Fechas en la escalera de baremos |
| Desglose de puntos (km, curvas, carreteras, semanas) | Nota fija | Barra apilada en la hoja «Tus puntos» |
| Km por mes (`KmMes`) | No se enseña | Deltas del conmutador Todo/Mes |
| Ritmo por sentido y por viaje (`SentidoCarretera`, `VelocidadVia`) | Dos cifras | Sparkline por sentido en la ficha |
| Velocidad por grado (`VelocidadPorGrado`) | Una frase con 3 grados | Fila bajo las columnas de curvas, los 6 grados |
| Suavidad por viaje (`estilo_recorrido.suavidad`) | Solo la media | Sparkline junto al anillo |
| Segundos con límite conocido (`segundosConLimite`) | No se enseña | Base de la barra del límite («sobre 62 % del tiempo») |
| Pasadas del grupo (`pasada_grupo`, `pasada_celda`) | Solo en Grupos | Puesto en el grupo dentro de la tarjeta del tramo |
| Rosa y picos (`rosaG`, `picosG`, v30) | Nuevos | Bloque Fuerzas G y rosa acumulada del Perfil |
| Viajes guiados y llegados (`destinoNombre`, `llegado`) | No se enseña | Etiqueta «guiado / libre» en la fila del viaje |
| Favoritos (`tramo.favorito`) | Ninguno marcado | El filtro «Favoritos» se esconde hasta que haya uno |

## Consecuencias

- Positivas: el Perfil pasa de unas 12 pantallas en dos pestañas a 2 en una; ningún dato sale dos veces; las medallas explican su nivel; el análisis G dice dirección, intensidad y lugar.
- Positivas: 13 componentes comunes sustituyen a unas 20 piezas privadas duplicadas.
- Negativas / costes: `Medallas.kt` cambia de contrato (valor, baremos, fechas) y hay que rehacer `MedallasTest`; los tests de Compose de `ui/perfil` se reescriben casi enteros.
- Negativas / costes: la rosa acumulada del Perfil solo tendrá datos de los viajes hechos con la 2.4.
- Seguimiento: comprobar a 440 dpi que caben 3 KPIs por fila con cifras de 4 dígitos, y la rosa de 120 dp junto al anillo.
- Seguimiento: `VERIFICAR` el rendimiento de `sharedBounds` con 24 trofeos en `Canvas`; si va justo, se cachea cada trofeo en un `ImageBitmap`.
- Seguimiento: las capturas de mapas de viaje no se publican; la maqueta usa datos inventados.

## ¿Afecta al producto?

Sí → entradas para QUESTIONS.md. Cada una con su recomendación:

1. **¿Los hitos se funden en las medallas?** Recomendado: sí. Sus fechas pasan a la escalera de baremos y la lista desaparece. «Horquillas» no tiene medalla: se añade un trofeo con sus umbrales (10 / 50 / 100).
2. **¿Vitrina en pantalla propia?** Recomendado: sí, con un estante resumen en el Perfil. Con 24 trofeos dentro, el Perfil vuelve a ser largo.
3. **¿«Carreteras distintas» cuenta las calles?** Recomendado: no en el carné, en Explorador ni en el KPI (solo con referencia). Los puntos de nivel no se tocan en la 2.4 para no bajar de nivel a nadie.
4. **¿Qué hacemos con las medallas que se excluyen entre sí?** Recomendado: contador sin denominador («13 ★») y las de carácter en su estante, sin contar para «completar».
5. **¿La rosa se rotula por maniobra o por fuerza?** Recomendado: por maniobra («frenando en curva a izquierdas»), con la geometría del medidor en vivo.
6. **¿El resumen del mes deja de ser una tarjeta?** Recomendado: sí. Conmutador Todo/Mes en los KPIs y el póster en la hoja de compartir.
7. **¿Las medallas sin datos se enseñan?** Recomendado: sí, con candado y lo que falta.
8. **¿Se filtran los récords con mejoras desproporcionadas?** Recomendado: sí; no cuenta como récord destacado si el tiempo anterior era más de 1,5 veces el nuevo.
9. **¿«El más rápido» sigue premiando la velocidad media?** La ficha dice que la velocidad nunca puntúa. Recomendado: dejarla como trofeo de carácter, fuera del recuento.

## Fuentes

- Código del repo a 2026-12-11: `app/src/main/kotlin/app/trombito/rallycopilot/ui/perfil`, `ui/miscarreteras`, `ui/resumen`, `ui/comun`, `ui/fuerzas/MedidorG.kt`; `motor/.../perfil/Medallas.kt`, `motor/.../fuerzas/RosaG.kt`, `PicosG.kt`, `AcumuladorEstilo.kt`, `motor/.../analisis/Temporada.kt`, `TemporadaProgreso.kt`, `ConclusionesPiloto.kt`, `FichasCarreteras.kt`.
- Perfil real restaurado en el emulador (Room v29), 440 dpi, temas claro y oscuro, 2026-12-11. Capturas y base de datos fuera del repo.
- Plan de la v2.4 (2026-12-11) y docs/MEMORIA.md § Estilo/UI.
