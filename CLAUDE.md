# Rally Copilot

## Producto
App Android de navegación cuyo núcleo es un **copiloto de rally por voz**: lee la carretera con notas de pacenote
(escala 1–6, 1 la más cerrada) y convierte cada trayecto en un tramo cronometrado con estética de videojuego WRC.
Un usuario (Joan). Hoy solo **Mallorca** (2.x: España por comunidades), solo **español**, **offline por defecto**, **sin
servidor propio** (internet para descargar mapas, refrescar incidencias y, en 2.x, grupos de amigos por relays públicos). Especificación completa: `docs/_meta/prompt-inicial.md`. Plan: `ROADMAP.md`.

## Stack
- Android: Kotlin, Compose/Material 3, Hilt, Navigation type-safe (`app/`, Gradle KTS + Version Catalog). JDK 21.
- `motor/`: Kotlin/JVM puro (geometría, notas, cronometraje, sectores, deltas, GPX/KML). Sin Android, disco ni red.
- Decisiones y versiones: `docs/DECISIONES.md` (+ `docs/investigacion/`). Herencia: `docs/HERENCIA.md`.

## Comandos
```
./gradlew ktlintCheck detekt lintDebug testDebugUnitTest :motor:test assembleDebug :app:minifyReleaseWithR8 :motor:koverVerify   # gate
node scripts/humo-release.mjs                                    # tras R8: clases keep intactas
node scripts/check-claude-assets.mjs ; node scripts/gen-claude-index.mjs --check ; node scripts/check-docs.mjs
bash scripts/test-hooks.sh ; node --test scripts/play-promocionar.test.mjs scripts/gps-replay.test.mjs scripts/ficha-play.test.mjs
node scripts/gps-replay.mjs docs/rutas/<traza>.gpx --kmh 60     # GPS simulado en el emulador (AVD trombito-36)
```
JDK 21 vía `~/.gradle/gradle.properties` (`org.gradle.java.installations.paths`). Secretos en `~/.rallycopilot/`
(nunca en el repo). `local.properties`: `python -I scripts/preparar-local-properties.py`.

## Reglas de trabajo
- Antes de trabajar: `docs/ESTADO.md`, el hito activo de `ROADMAP.md` y `docs/MEMORIA.md` (skill session-start).
  Al terminar: ESTADO.md (skill session-handoff). Al cerrar un hito: ROADMAP.md (estado, hecho, pendiente).
- **Modo desatendido**: hitos encadenados. Parar solo si hay dudas (al principio o al final de un hito) o si no se puede
  avanzar, y presentarlas todas juntas. Al cerrar un hito: versión menor nueva + push, y seguir con el siguiente.
- **No decidir producto** (funcionalidad, interfaz, alcance): apuntar en `QUESTIONS.md` con contexto, opciones y
  recomendación, y seguir con lo que no dependa. Lo técnico menor se decide y se registra en `docs/DECISIONES.md`
  (skill registrar-decision).
- Lo que Joan pida recordar («a partir de ahora», «recuerda», correcciones generales) → `docs/MEMORIA.md` (skill recordar).
- TDD en lógica crítica: generación de notas, cronometraje, detección de tramos, deltas, parseo de datos, migraciones.
- Commits locales pequeños y frecuentes: Conventional Commits `tipo(ámbito): resumen` en español. **Sin
  `Co-Authored-By` ni atribución de IA.** `git add` explícito.
- **Sin pedir permiso a Joan** para las acciones del hito y fusionar PRs (2026-10-28). **Push a `main` cuando el gate y los scripts estén en verde** (2026-11-01); un push que cambie `version.properties` publica release. Al repo `rally-copilot-data` también se hace push y release de datos durante el hito. Nunca force-push.
- No añadir dependencias sin la skill dependency-add. No cambiar arquitectura sin registrarlo (registrar-decision).
- No tocar ni imprimir secretos (`~/.rallycopilot/*`, `local.properties`, `.env*`, keystores). Nombres, nunca valores.
- No desactivar tests para pasar el gate. No ignorar errores. TODOs solo con registro en ESTADO.md.
- Respetar las licencias y atribuciones de datos (OSM ODbL, IGN CC BY 4.0, DGT) en la app y en los docs.
- Pruebas en el emulador con trazas reales de Mallorca (`docs/rutas/`, skill gps-replay). Pedir el móvil por USB solo
  cuando la app esté avanzada.

## Delegación
- Subagentes pequeños: 1 objetivo, brief ≤ 40 líneas, ≤ 5 archivos (o un directorio propio), 1 comando de validación,
  respuesta ≤ 15 líneas. Plantilla `docs/_templates/BRIEF.template.md` (skill delegate-task).
- Modelo siempre explícito (nunca omitir `model`): haiku = mecánico · sonnet = ingeniería · opus =
  seguridad/arquitectura/revisión de notas de rally. Si un script puede hacerlo, ningún modelo.
- **Como mucho 8 agentes a la vez** (Joan, 2026-12-02), cada uno con su modelo explícito y justificado. Paralelo solo con
  archivos disjuntos; los agentes no ejecutan Gradle (compila el principal, como mucho 2 compilaciones a la vez).
- Solo el agente principal hace commits y push.
- Reservados al agente principal: CLAUDE.md, .claude/settings.json, .claude/hooks/**, docs/_templates/**,
  docs/ESTADO.md, docs/DECISIONES.md, docs/MEMORIA.md, ROADMAP.md, QUESTIONS.md, gradle/libs.versions.toml,
  settings.gradle.kts.
- Procedimientos en `.claude/skills/` (índice `docs/skills.md`); especialistas en `.claude/agents/` (`docs/agentes.md`).
- Si un agente no está cargado: `general-purpose` + «Actúa según .claude/agents/<nombre>.md» con el modelo de su
  frontmatter.

## Memoria del proyecto
@docs/MEMORIA.md
