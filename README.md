<div align="center">
  <img src="docs/assets/logo.svg" width="120" alt="Rally Copilot">
  <h1>Rally Copilot</h1>
  <p><strong>Tu copiloto en cada curva.</strong> Navegación con notas de rally por voz, nacida en Mallorca y abierta a España por comunidades.</p>
  <img alt="Android" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Licencia" src="https://img.shields.io/badge/licencia-GPL--3.0-E5AB46">
  <a href="https://github.com/trombonet12/Rally-Copilot/releases"><img alt="Versión" src="https://img.shields.io/github/v/release/trombonet12/Rally-Copilot?label=versi%C3%B3n&color=D8232A"></a>
</div>

## ✨ Qué hace

| | |
|---|---|
| 🗣️ **Copiloto por voz** | Lee la carretera con notas de rally generadas a partir de la geometría (curvas detectadas por rumbo): grados 6 a 1 según el giro (6 = 10–30°, 1 = 150–180°), «escuadra» y «horquilla», con «larga», «cierra» y «abre», avisos de puente, cruce o rasante y distancias. Voz sintetizada en el móvil con sherpa-onnx (voces Piper), cuatro modos y notas simplificadas. |
| 🧭 **Navegación sin conexión** | Rutas con Valhalla en el propio móvil (Rápida, Equilibrada o Curvas), paradas, recálculo, rotondas con su salida, búsqueda por palabras, coordenadas y enlaces; también con la pantalla apagada. El zoom se acerca a las maniobras y a las curvas cerradas. |
| 🗺️ **Mapas offline** | Vectorial (OpenStreetMap, Protomaps) y satélite (PNOA del IGN, z17–z19) por regiones, con relieve y curvas de nivel, y precarga de rutas. |
| ⏱️ **Tramos cronometrados** | Salida con semáforo de cinco luces y cuenta atrás de estética WRC (en ruta guiada sale sola), tramos de vía que crecen al repetirlos, sectores y microsectores, un crono mínimo en una línea fina, dos fantasmas mini Trombito (tu récord y la media) con delta en vivo y fantasma siempre presente en ruta guiada, análisis de cada pasada, Mis carreteras con mapa de calor y perfil del piloto con temporada. |
| 📒 **Cuaderno de notas** | Modo solo notas como un roadbook a pantalla casi completa, con la nota actual subrayada y las páginas que pasas deslizando. |
| 🚨 **Alertas** | Radares fijos, de tramo y zonas móviles (aviso a unos 15 s y a 100 m) e incidencias de la DGT; exceso de velocidad y media de tramo. |
| 🎙️ **Órdenes por voz** | Di «Copiloto» y una orden: Vosk reconoce sin conexión sobre una gramática cerrada. Incluye tutorial y ayuda dentro de la app. |
| 👥 **Grupos de amigos** | Grupos privados por invitación (QR o enlace), sin cuentas ni servidor propio. Marcador interno por celda de carretera con seudónimo y color (solo tiempo y curva distancia-tiempo, sin coordenadas), con pestañas Ranking (en mapa), Miembros y Actividad; se puede bloquear a un miembro y regenerar la invitación. «Salir juntos» desde el grupo o desde el mapa: sesión en vivo de 2 a 4 coches con líder que se puede ceder, posición cifrada solo mientras está activa y notas de voz tipo walkie. Sincroniza por archivo, QR, Wi-Fi local o relays públicos de Nostr. |
| 🧩 **Panel inferior** | Hoja arrastrable (plegada, media o completa) con la sesión del grupo, la radio, el micrófono y los ajustes rápidos de conducción; en el mapa solo quedan tres botones a la derecha. |
| 🇪🇸 **España por regiones** | Mapas, rutas y búsqueda por comunidad autónoma (se elige tocándola en un mapa de España), relieve y satélite opcionales, e incidencias de la DGT, el SCT y Trafikoa. Nació en Mallorca. Las comunidades se publican por tandas: las que aún no tienen datos salen como «Pronto», y una ruta que cruza de una comunidad a otra todavía no se puede calcular. |
| 📂 **Tus datos** | Importar GPX y KML, copia de seguridad exportable (también automática en la carpeta de la app) y tema claro, oscuro o «Día y noche» que siguen todos los paneles. |

Todo funciona **sin conexión y sin cuentas**: por defecto los datos se quedan en el móvil. Internet sirve para descargar
mapas y refrescar incidencias. Solo si usas grupos, tus tiempos (y, en una sesión en vivo, tu posición y tus notas de voz)
salen del móvil, cifrados con la clave del grupo, por relays públicos de terceros que ven tu IP y los horarios pero no el
contenido; lo enviado no se puede borrar de los móviles de los demás, y la copia de seguridad incluye la identidad y las
claves de grupo sin cifrar. Detalles en la [política de privacidad](docs/privacidad.md). El plan completo está en
[ROADMAP.md](ROADMAP.md). Respeta las normas de tráfico.

### Capturas

<p align="center">
  <img src="docs/capturas/h14/01-inicio-oscuro-vertical.png" width="22%" alt="Inicio">
  <img src="docs/capturas/h14/25b-guiado-marcha-oscuro-vertical.png" width="22%" alt="Guiado con notas">
  <img src="docs/capturas/h14/26-guiado-radar-3-oscuro-vertical.png" width="22%" alt="Aviso de radar">
  <img src="docs/capturas/h14/29-guiado-rotonda-4-oscuro-vertical.png" width="22%" alt="Rotonda">
</p>
<p align="center">
  <img src="docs/capturas/h14/31-mapa-crono-tramo-conocido-delta-oscuro-vertical.png" width="22%" alt="Tramo cronometrado con delta">
  <img src="docs/capturas/h14/06-analisis-pasada-oscuro-vertical.png" width="22%" alt="Análisis de una pasada">
  <img src="docs/capturas/h14/08-ajustes-oscuro-vertical.png" width="22%" alt="Ajustes">
</p>

## 📲 Instalación
Con [Obtainium](https://github.com/ImranR98/Obtainium): *Add app* →
`https://github.com/trombonet12/Rally-Copilot` (filtro de APK `rally-copilot-.*\.apk`). Detalles en
[docs/obtainium.md](docs/obtainium.md). Cada versión se publica además en Google Play (pruebas interna y cerrada; ver
[docs/play.md](docs/play.md)); no se pueden mezclar los dos canales en un mismo móvil. Huella SHA-256 del certificado de firma:
`d188b18169401ade2f91c0a24c598f4dcf67ab199917aec9ba2afc0b834210d0`.

## 🛠️ Desarrollo
- Kotlin, Jetpack Compose (Material 3), Hilt, Room, Navigation type-safe. Módulo `:motor` en Kotlin/JVM puro para la
  lógica crítica (notas, cronometraje, geometría). Mapa y capas en [docs/arquitectura.md](docs/arquitectura.md).
- Requisitos: JDK 21, Android SDK (compileSdk 37, targetSdk 36, minSdk 26: Android 8.0+), Node ≥ 22, Python 3.12.
- ABIs: la release lleva solo `arm64-v8a` (APK de 167 MiB desde la v1.3; el satélite, el relieve y la voz Sharvard se
  descargan al elegirlos); el debug lleva también `x86_64` para el emulador.

```
python -I scripts/preparar-local-properties.py
./gradlew ktlintCheck detekt lintDebug testDebugUnitTest :motor:test assembleDebug :app:minifyReleaseWithR8
node scripts/gps-replay.mjs docs/rutas/ma-2141-sa-calobra.gpx --kmh 50   # GPS simulado en el emulador
```

Hay tres trazas reales de Mallorca para simular el GPS; ver [docs/rutas/README.md](docs/rutas/README.md).

| Documento | Para qué |
|---|---|
| [ROADMAP.md](ROADMAP.md) | Plan por hitos y su estado |
| [docs/ESTADO.md](docs/ESTADO.md) | Estado de la sesión y próxima acción |
| [CLAUDE.md](CLAUDE.md) | Reglas de trabajo del agente de desarrollo |
| [docs/arquitectura.md](docs/arquitectura.md) | Módulos, capas, hilos, base de datos y flujo GPS → notas → voz |
| [docs/DECISIONES.md](docs/DECISIONES.md) | Decisiones técnicas y versiones |
| [docs/glosario.md](docs/glosario.md) | Qué frases genera el copiloto y cuándo, y el vocabulario de tramos, grupos y regiones |
| [docs/privacidad.md](docs/privacidad.md) | Política de privacidad (grupos, sesión en vivo, relays, permisos) |
| [docs/obtainium.md](docs/obtainium.md) | Publicar la release e instalarla con Obtainium |
| [docs/play.md](docs/play.md) | Google Play: ficha, formularios y subida automática |
| [docs/pasos-manuales.md](docs/pasos-manuales.md) | Lo que solo puede hacer el usuario |
| [docs/auditoria/2026-11.md](docs/auditoria/2026-11.md) | Auditoría de noviembre de 2026 |
| [docs/HERENCIA.md](docs/HERENCIA.md) | Qué se hereda de Sous Chef y Trombito |
| [QUESTIONS.md](QUESTIONS.md) | Preguntas de producto y sus respuestas |
| [docs/investigacion/](docs/investigacion/) | Investigaciones previas (enrutado, mapas, notas, DGT, voz) |

## 📜 Licencia y atribuciones
Código bajo [GPL-3.0](LICENSE). Datos y componentes de terceros:

- **Mapas y vías:** datos © colaboradores de [OpenStreetMap](https://www.openstreetmap.org/copyright) (ODbL).
- **Satélite y relieve:** ortofotos PNOA y modelo digital del terreno MDT05 © [Instituto Geográfico Nacional](https://www.ign.es) (CC BY 4.0).
- **Radares e incidencias:** [DGT](https://nap.dgt.es), Punto de Acceso Nacional (NAP), que también publica las del Servei Català de Trànsit (licencia oberta de Gencat) y de Trafikoa (CC BY). Condiciones de reutilización de la DGT: VERIFICAR con la DGT.
- **Grupos:** protocolo [Nostr](https://nostr.com) con OkHttp (Apache-2.0) y relays públicos de terceros; códigos QR con [ZXing](https://github.com/zxing/zxing) y CameraX (Apache-2.0).
- **Mapa vectorial:** [Protomaps](https://protomaps.com) (BSD-3 y CC0), tipografía Noto Sans (SIL OFL) y [MapLibre Native](https://maplibre.org) (BSD-2).
- **Rutas:** [Valhalla](https://github.com/valhalla/valhalla) y valhalla-mobile (MIT).
- **Voz del copiloto:** [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache-2.0), onnxruntime (MIT), [espeak-ng](https://github.com/espeak-ng/espeak-ng) (GPL-3.0), [Piper](https://github.com/rhasspy/piper) y la voz davefx (dataset CC0; licencia de los pesos derivados: VERIFICAR) y la voz Sharvard (corpus Sharvard, Universidad de Edimburgo, CC BY 3.0).
- **Música de la repetición en vídeo:** seis pistas CC BY 4.0 de [Kevin MacLeod](https://incompetech.com) (Exhilarate, Ready Aim Fire, Blown Away, Eighties Action y Neolith) y de [Eric Skiff](https://ericskiff.com/music/) (Arpanauts); atribuciones exactas, origen y huellas en [docs/licencias-musica.md](docs/licencias-musica.md).
- **Órdenes por voz:** [Vosk](https://alphacephei.com/vosk/) y el modelo vosk-model-small-es-0.42 (Apache-2.0, Alpha Cephei); JNA (Apache-2.0 / LGPL-2.1).

<sub>Desarrollado por Trombonet12© and Co. Interactive Systems Solutions · https://www.trombonet12.es/</sub>
