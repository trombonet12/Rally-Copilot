# Memoria del proyecto

> Propósito: lo que Joan ha pedido que se recuerde entre sesiones · Audiencia: el asistente (se carga desde CLAUDE.md) · Actualizado: 2026-12-18 · Relacionado: skill `recordar`

Formato: `- AAAA-MM-DD · ámbito · lo que pidió el usuario · porqué/cómo aplicarlo`. La entrada más reciente manda;
las contradicciones se reescriben, no se acumulan. Se mantiene con la skill `recordar`.

## Preferencias de trabajo
- 2026-11-01 · permisos · No pedir permiso para las acciones del hito ni para fusionar PRs. **Push a `main` sin preguntar cuando el gate y los scripts estén en verde** («puedes ir haciendo push cuando esté todo en verde»); al cerrar cada hito se sube la menor (0.4, 0.5…) y se publica · sustituye a «push solo cuando Joan lo pida» (2026-10-31). Nunca force-push ni push con algo en rojo. Al repo de datos `rally-copilot-data` también se hace push y release durante el hito.
- 2026-10-28 · git · Commits locales frecuentes, Conventional Commits con resumen en español, sin `Co-Authored-By` ni atribución de IA · aunque el sistema sugiera el trailer, no se pone.
- 2026-12-02 · pruebas · «Los tests, una vez todo junto al final de cada versión» · ni los agentes ni el principal ejecutan tests ni el gate durante los hitos; una sola pasada de gate + tests (y emulador) al cerrar la versión, y se reparten los fallos · refuerza «solo se prueba una vez al final» (2026-11-23).
- 2026-12-02 · investigación · Los agentes pueden buscar información en la web cuando la necesiten (docs oficiales, protocolos, feeds) · permiso explícito de Joan.
- 2026-12-02 · delegación · «Recuerda definir qué modelo y máximo 8 agentes a la vez» · cada agente con `model` explícito; nunca más de 8 simultáneos, en paralelo solo con archivos disjuntos · sustituye a «sin límite fijo» (2026-11-14).
- 2026-10-28 · proceso · Modo desatendido, hito a hito; parar solo al cerrar un hito o si no se puede avanzar, presentando todas las dudas juntas · al cerrar cada hito, actualizar ROADMAP.md.
- 2026-10-28 · decisiones · No tomar decisiones de producto, interfaz ni alcance: apuntarlas en QUESTIONS.md con contexto, opciones y recomendación, y seguir con lo que no dependa · lo técnico menor se decide y se registra en docs/DECISIONES.md.
- 2026-10-28 · memoria · Mantener esta memoria entre sesiones con lo que el usuario pida («recuerda», «a partir de ahora», correcciones generales) · skill `recordar`; lo transversal a los tres proyectos va también a la memoria personal.
- 2026-10-28 · pruebas · Probar en el emulador del PC con GPS simulado de rutas reales de Mallorca; se puede pedir al usuario conectar su móvil por USB cuando la app esté avanzada · skill `gps-replay`.
- 2026-10-28 · dudas · Las preguntas de QUESTIONS.md se hacen en el chat, de 4 en 4 (AskUserQuestion), hasta acabarlas; también las dudas que no estén en QUESTIONS y los problemas encontrados · el usuario prefiere responder en el chat a editar el archivo.
- 2026-10-28 · firma · Keystore nueva y propia de Rally Copilot (`~/.rallycopilot/`); nunca reutilizar la de otro proyecto · regla del usuario.
- 2026-11-01 · alcance de sesión · Hitos encadenados «sin parar», muy desatendido: se para solo si hay dudas, al principio o al final de cada hito (todas juntas, de 4 en 4); sin dudas, se publica la versión y se sigue con el siguiente · sustituye a la entrada del 2026-10-31 (parar en cada cierre para pedir push).
- 2026-12-11 · delegación · «Tú no tienes que currar en nada; todo con subagentes» · el principal no ejecuta trabajo (ni adb, ni análisis de datos, ni código, ni compilar): solo reparte, responde a los agentes y a Joan, y hace commits/push. Todo lo demás va a subagentes con el modelo justificado (haiku mecánico, sonnet ingeniería, fable/opus auditorías justificadas) · sustituye a la entrada del 2026-10-28.
- 2026-12-13 · gate · «Para el gate, a partir de ahora, no reutilizar agentes» · cada pasada de gate la hace un agente nuevo y limpio (no se continúa uno anterior con SendMessage), con su brief completo.
- 2026-11-23 · pruebas · «Solo se prueba una vez al final»: emulador y capturas una sola vez al cerrar el bloque de hitos, no en cada arreglo; sin parches intermedios (la 1.7.2 va dentro de la 1.8.0) · refuerza «emulador y capturas solo al cierre».
- 2026-11-23 · delegación · Con 8 agentes compilando a la vez el PC se quedó sin RAM (0 de 31 GB, CPU 90 %) y todo fue 3-4 veces más lento; Joan notó el cuello de botella y quiere ir rápido · los agentes en paralelo escriben código y tests SIN ejecutar Gradle; como mucho 2 compilaciones a la vez; el principal hace una sola compilación de integración y reparte los fallos.
- 2026-11-02 · consumo · Queda ~12 % del límite semanal y Joan quiere acabar todos los hitos con eso: ahorrar tokens y no repetir tareas · un agente por frente e hito con brief corto y respuesta ≤ 6 líneas; gate completo y push solo al cerrar el hito; emulador y capturas solo al cierre; sin revisiones opus salvo seguridad imprescindible. Preguntar no es problema: ante la duda, preguntar en vez de asumir.
- 2026-11-14 · datos · Joan no quiere exportar nada a mano para que el asistente analice sus datos: la app debe dejar copias y registros donde se puedan sacar por adb/USB sin tocar el móvil (copia automática en la carpeta externa de la app, con interruptor) · «no quiero exportar yo nada manualmente… a partir de ahora que venga con una opción». Para analizar, `adb pull` de esa carpeta; si falta algo, se compila e instala una versión que lo exporte.
- 2026-12-02 · release · Play activado: «hazlo tú, es el mismo que de Sous Chef» · cada versión menor va a GitHub Release (Obtainium) y a Play (interna + cerrada) con la cuenta de servicio de Sous Chef; `PLAY_ESTADO=completed` (ya hay versión publicada) · sustituye a «Play más adelante, no activar sin que lo pida» (2026-10-28).
- 2026-12-18 · herramientas · Joan pasa de Claude Code en VS Code a **Orca IDE** (orca.dev, ejecuta Claude Code por debajo): permisos en modo **Auto** por defecto (los hooks de secretos siguen activos); el «bot general» de las tres apps es la capa global `~/.claude/CLAUDE.md` (sin Orca Bots ni disparadores); cada repo lleva `orca.yaml` para preparar worktrees · guía en `c:\Github\APPS\GUIA-ORCA.md`. Lo durable va a esta memoria: la memoria automática de Claude va por ruta y no sigue a los worktrees.
- 2026-12-18 · dependencias · Dependabot repuesto (`.github/dependabot.yml`, semanal y agrupado); sus PR se revisan y fusionan cuando Joan lo pide. Las alertas de `/video` que exigen bajar Remotion se descartan con motivo.

## Producto
- 2026-10-28 · idioma · App solo en español.
- 2026-10-28 · licencia · App GPL-3.0 y repo público · por espeak-ng (GPL-3.0) y para Obtainium sin token.
- 2026-12-02 · alcance · 2.x colaborativa **serverless**: grupos privados de amigos con ranking interno fusionado en los móviles (sin ranking global ni servidor propio), sesión en vivo de 2–4 coches y walkie por relays públicos; y apertura a España por comunidades · sustituye a «sin backend, cuentas ni funciones comunitarias» (2026-10-28); sigue offline por defecto y sin cuentas. Plan en ROADMAP H33–H47.

## Estilo/UI
- 2026-11-03 · interfaz · La 1.0 tiene que parecer una app final, no de pruebas; nada de fondos rojos de pegote (el rojo como acento, paneles con fondo negro vacío como las notas) · antes de cerrar algo de interfaz, verificar con capturas punto por punto contra lo pedido.
- 2026-10-28 · interfaz · Iconos en vez de rótulos de texto en los controles (p. ej. capas Mapa/Satélite) · «no me gusta lo que sea mapa satélite… tienen que ser iconos».
- 2026-10-28 · interfaz · La estética de las maniobras y avisos sigue los juegos de WRC · petición de Joan.
- 2026-10-28 · mapa · No quiere el copyright de OpenStreetMap ni ninguna atribución sobre el mapa; las atribuciones van solo en Ajustes > Acerca de · decisión suya aun sabiendo que las licencias piden atribuir en el mapa.
- 2026-10-28 · marca · Logo = mascota Trombito con casco de rally, mismo estilo y paleta que los hermanos · elegido por el usuario frente a «solo casco».
- 2026-10-28 · marca · El primer casco (blanco tipo capucha con visera negra) le pareció «muy muy feo»; el aceptado es un jet rojo con franja blanca, ribetes latón, brillo y micrófono · en diseños gráficos, comparar variantes renderizadas y elegir la que se lea mejor a tamaño de icono antes de enseñarla.
- 2026-11-23 · marca · Poses de Trombito sin brazos: la mano, si la hay, flotante y en la paleta dorada del trombón; el guante blanco le pareció «tétrico» · elegidas saludando (manopla dorada), bandera y dormido (`docs/assets/poses/`).
- 2026-10-28 · marca · El casco jet le gusta pero lo quería «un poquito más cuadradito», no alargado en vertical · cúpula más baja y ancha (variante S2); no volver a la forma de huevo.

- 2026-11-01 · interfaz · Los ajustes tienen que ser claros y enseñar en vivo cómo cambia cada cosa (vista previa al tocar), y lo que se toca conduciendo debe poder cambiarse desde el mapa · la pantalla de Ajustes de H4 le pareció «tétrica y poco intuitiva»; aplicarlo a cualquier ajuste nuevo.

- 2026-12-02 · interfaz · En el móvil de Joan (Poco F3, ~440 dpi, letra normal) se cortaban textos que en el emulador no · antes de cerrar algo de interfaz, probarlo a 440 dpi (`adb shell wm density 440` o tests con esa densidad) además del emulador por defecto.

- 2026-12-13 · interfaz · Las **notas** de rally (nota grande del centro, la siguiente y el cuaderno): texto completo sin abreviar («derecha cinco muy larga», nunca «DER 5»), nunca partir una palabra («IZQUIE/RDA» es inaceptable), sin «…» y sin letra que cambie según la nota; tamaño fijo elegido para el peor caso de todas las notas posibles (440 dpi, letra 1,3), hasta 2 líneas cortando solo entre palabras, caja de alto fijo · «me refería a las notas, no a la guía de la ruta». El banner de maniobra de la ruta debe quedar compacto, equilibrado y alineado, sin huecos («casi vacío y desnivelado, tirado todo por ahí» no vale); ahí los nombres de calle sí pueden acabar en «…». Nada de marquesinas. Comprobarlo siempre en el emulador a 440 dpi · sustituye a la entrada del 2026-12-11.
- 2026-12-06 · interfaz · «Antes de publicar, quiero capturas de todo lo nuevo de la interfaz» · antes de subir una versión con cambios de interfaz, capturas de cada pantalla nueva o cambiada en tema claro y oscuro a 440 dpi, enseñarlas (página) y esperar su visto bueno; y todo botón o panel debe seguir el tema claro/oscuro.

- 2026-12-11 · audio · Efecto walkie de la radio del grupo: solo modular la voz (banda de radio, compresión, saturación) y clic/bip de inicio y fin; sin estática ni ruido de fondo, salvo una ráfaga corta de estática al final (cola de squelch, «cambio, corto») · «no le metería estática de fondo… simplemente quiero el efecto».

## Correcciones
- 2026-10-28 · git · «El push no es que esté prohibido» · no bloquear el push con deny ni hooks (cuándo se hace: ver la entrada de permisos del 2026-11-01).
