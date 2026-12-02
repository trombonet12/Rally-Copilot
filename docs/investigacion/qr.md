# Generar y leer códigos QR sin Google Play Services

> Propósito: elegir la dependencia para generar (invitación a grupo) y escanear (unirse) QR con la cámara · Audiencia: agente principal y usuario · Actualizado: 2026-12-02 · Relacionado: docs/DECISIONES.md § dependencias del bloque colaborativo (2026-12-02), docs/investigacion/colaborativo.md, ROADMAP.md § H37–H41

Evaluación según la skill `dependency-add`. Fecha de consulta de todas las fuentes: 2026-12-02. ML Kit y Google Code Scanner quedan descartados de entrada (Play Services).

## Contexto
- La invitación a un grupo lleva el id y la clave secreta: «~1–2 KB» según `docs/investigacion/colaborativo.md` (tabla de canales). Un QR en modo binario con corrección L admite hasta 2953 bytes (límite del estándar QR, versión 40-L; conocimiento general, `VERIFICAR` con una prueba de ida y vuelta con la carga real). Conviene comprimir o acortar la carga si se acerca al límite.
- La app es GPL-3.0, sin Play Services, `minSdk = 26`, `compileSdk = 37`, `targetSdk = 36` (`app/build.gradle.kts`), release con R8 (`isMinifyEnabled = true`) y `abiFilters` arm64-v8a (+ x86_64 para el emulador).
- Estado actual del proyecto: no hay CameraX ni ninguna dependencia de cámara en `gradle/libs.versions.toml` ni en `app/build.gradle.kts`; `AndroidManifest.xml` no declara `CAMERA` (sí `RECORD_AUDIO`, localización, etc.). No hay zxing.
- Compose ya está en el proyecto (BOM 2026.09.00); versiones fijadas relevantes: AGP 9.4.1, Kotlin 2.4.21, Hilt 2.60.1, coroutines 1.11.0, lifecycle 2.10.0.
- Licencia: la skill pide MIT/Apache/BSD/ISC; Apache-2.0 es compatible con una app GPL-3.0 (la GPL-3.0 sí admite Apache-2.0; no al revés). Todas las candidatas son Apache-2.0.

## Hechos (con fuente)
- **zxing core 3.5.4**: publicado el 2025-11-11 (más de 12 meses, cumple ≥ 2 semanas). Última versión estable de `com.google.zxing:core`. Jar de 610 364 bytes (con todos los formatos; R8 quita lo no usado). Fuente: https://repo1.maven.org/maven2/com/google/zxing/core/3.5.4/ y https://repo1.maven.org/maven2/com/google/zxing/core/maven-metadata.xml (latest/release 3.5.4); notas de la versión: https://api.github.com/repos/zxing/zxing/releases (tag `zxing-3.5.4`, 2025-11-11).
- **zxing**: licencia Apache-2.0; el proyecto está «in maintenance mode… no active development or roadmap» (cambios por parches aportados). Fuente: https://github.com/zxing/zxing (README, sección de licencia y mantenimiento). Historial de versiones: 3.5.2 (2023-07-30), 3.5.3 (2024-01-31), 3.5.4 (2025-11-11).
- **zxing core** se usa tanto para generar (`QRCodeWriter` → `BitMatrix`, que se pinta en Compose Canvas sin más dependencias) como para decodificar (`MultiFormatReader`/`QRCodeReader` sobre `PlanarYUVLuminanceSource`). Es Java puro, sin permisos ni nativo. Fuente: https://github.com/zxing/zxing (módulo `core`).
- **zxing-android-embedded 4.3.0** (`com.journeyapps`): AAR 151 839 bytes, publicado el 2021-10-25; es la única versión reciente en Central (`latest`/`release` = 4.3.0, `lastUpdated` 2021-10-25). Dependencia `api` de `com.google.zxing:core:3.4.1`. Licencia Apache-2.0. Último commit en `master`: 2022-10-21 (corrección de una errata). 113 incidencias y 13 PR abiertos. Pide SDK 24+ por zxing core 3.4.x. Incluye el permiso de cámara automáticamente. Ejemplos con `ScanContract` (Activity Result API), sin Compose. Fuentes: https://repo1.maven.org/maven2/com/journeyapps/zxing-android-embedded/maven-metadata.xml, https://repo1.maven.org/maven2/com/journeyapps/zxing-android-embedded/4.3.0/ (listado), https://repo1.maven.org/maven2/com/journeyapps/zxing-android-embedded/4.3.0/zxing-android-embedded-4.3.0.pom, https://github.com/journeyapps/zxing-android-embedded, https://api.github.com/repos/journeyapps/zxing-android-embedded/commits.
- **CameraX 1.6.2**: publicado el 2026-08-26 (más de 3 meses). Es la última 1.6.x; contiene una sola corrección (fallo de compilación con JDK recientes). 1.6.1 (2026-05-06), 1.6.0 (2026-03-25). Fuente: https://developer.android.com/jetpack/androidx/releases/camera (secciones «Version 1.6.2», «1.6.1», «1.6.0»).
- **CameraX 1.7.0**: estable, publicado el 2026-11-18, es decir, exactamente 14 días antes de esta consulta (en el límite de la regla de ≥ 2 semanas). Pasa a bytecode Java 11 desde 1.7.0-alpha01 y `camera-compose` exige AGP ≥ 9.2.0 desde 1.7.0-alpha02 (el proyecto usa 9.4.1). Fuente: misma página (secciones «Version 1.7.0», «1.7.0-alpha01», «1.7.0-alpha02»).
- **CameraX, minSdk**: el `minSdk` por defecto pasó de 21 a 23 en 1.5.0-rc01; el proyecto usa 26, sin conflicto. Fuente: misma página (sección «Version 1.5.0-rc01»).
- **CameraX 1.6.2, dependencias**: `camera-core` trae kotlin-stdlib 2.1.20, coroutines 1.9.0, `exifinterface` 1.4.2, `jspecify` 1.0.0 y otras de androidx; `camera-camera2` añade en runtime `camera-camera2-pipe`, `dagger` 2.59, `atomicfu` 0.28.0. Gradle resuelve al alza con las versiones del proyecto (Kotlin 2.4.21, coroutines 1.11.0, Hilt/Dagger 2.60.1). Fuente: https://dl.google.com/dl/android/maven2/androidx/camera/camera-core/1.6.2/camera-core-1.6.2.pom y https://dl.google.com/dl/android/maven2/androidx/camera/camera-camera2/1.6.2/camera-camera2-1.6.2.pom.
- **CameraX, uso para escanear**: `ImageAnalysis` entrega por defecto `OUTPUT_IMAGE_FORMAT_YUV_420_888`; la documentación oficial cita los QR como caso típico y dice que solo usan el plano Y (luma). Estrategia por defecto `STRATEGY_KEEP_ONLY_LATEST`; hay que cerrar el `ImageProxy` en `finally`; resolución por defecto 640x480; la rotación llega en `imageInfo.rotationDegrees`. Fuente: https://developer.android.com/media/camera/camerax/analyze (secciones «Output image format», «Create and set an analyzer»).
- **CameraX, artefactos para declarar** (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`) y repositorio Google Maven. Fuente: https://developer.android.com/jetpack/androidx/releases/camera (sección «Declaring dependencies»).
- **zxing-cpp `io.github.zxing-cpp:android` 3.2.0**: publicado el 2026-11-25 (7 días: no cumple la regla de ≥ 2 semanas hasta el 2026-12-09). AAR de 1 932 808 bytes (con nativo). Su API se alimenta de `ImageProxy`, por lo que también exige CameraX. Fuente: https://repo1.maven.org/maven2/io/github/zxing-cpp/android/3.2.0/, https://repo1.maven.org/maven2/io/github/zxing-cpp/android/maven-metadata.xml, https://github.com/zxing-cpp/zxing-cpp/blob/master/wrappers/android/README.md. Licencia y minSdk del wrapper: no confirmados en las páginas leídas (`VERIFICAR`; el proyecto zxing-cpp es Apache-2.0 según su repositorio, no verificado aquí).

## Alternativas
| Alternativa | Pros | Contras | Licencia | Madurez / versión verificada |
|---|---|---|---|---|
| **A. zxing core 3.5.4 (generar) + CameraX 1.6.2 con analizador propio (leer)** | Solo dependencias activas (CameraX lo publica Google; zxing core de 2025). Integra con Compose (`PreviewView` en `AndroidView`) y con el ciclo de vida. Control total del permiso y de la UI (estética WRC, sin pantalla ajena). El analizador son ~30 líneas (plano Y → `PlanarYUVLuminanceSource` → `MultiFormatReader` con `POSSIBLE_FORMATS = QR_CODE`). Sin nativo propio | Hay que escribir y probar el analizador y la pantalla de escaneo. 4 artefactos CameraX (peso `VERIFICAR`, no medido) | Apache-2.0 (ambos) | zxing core 3.5.4 (2025-11-11); CameraX 1.6.2 (2026-08-26) |
| B. zxing core 3.5.4 + zxing-android-embedded 4.3.0 | Menos código: `ScanContract` abre una actividad lista; añade el permiso solo | Sin versión desde 2021-10 ni commits desde 2022-10 (113 incidencias abiertas). Usa su propia actividad con orientación y estilo propios, difícil de adaptar a Compose y a la estética WRC. Fuerza zxing core 3.4.1 (habría que subir a 3.5.4 por resolución de Gradle). Reglas R8 y compatibilidad con targetSdk 36 `VERIFICAR` | Apache-2.0 | 4.3.0 (2021-10-25) |
| C. zxing core + CameraX + zxing-cpp android 3.2.0 | Decodificador nativo más rápido y robusto con poca luz | Publicado hace 7 días (no cumple la regla hasta 2026-12-09); añade ~1,9 MB de AAR con nativo por ABI; licencia y minSdk del wrapper sin verificar; sigue necesitando CameraX; zxing core aún haría falta para generar (o usar `Writer` de zxing-cpp, no evaluado) | Apache-2.0 (`VERIFICAR`) | 3.2.0 (2026-11-25) |
| D. Google Code Scanner / ML Kit barcode | Cero código de cámara | Descartado: depende de Play Services | Servicios de Google | n/a |
| E. Sin cámara propia: leer QR desde una foto/galería (`ActivityResultContracts.PickVisualMedia`) + zxing core | Sin permiso `CAMERA` ni CameraX | Peor flujo para unirse «en persona» (hay que sacar antes la foto con otra app); no cumple el objetivo de escanear en vivo | Apache-2.0 | n/a |

Otras librerías de escaneo de terceros (p. ej. `code-scanner`) no se han evaluado: sin fuente oficial leída (`VERIFICAR` si se reconsidera).

## Incertidumbres
- `VERIFICAR` Tamaño añadido al APK de CameraX (4 AAR + transitivas): no se pudo leer el listado de Google Maven (404). Medirlo con `./gradlew :app:assembleRelease` antes/después y registrarlo. zxing core: el jar completo pesa 610 KB; tras R8 solo queda lo alcanzable desde `QRCodeWriter`/`MultiFormatReader` (tamaño exacto sin medir).
- `VERIFICAR` Reglas R8: zxing core no usa reflexión que se conozca y las AAR de androidx publican sus propias reglas de consumidor, pero no se ha leído ningún fichero de reglas. Validar con `:app:minifyReleaseWithR8` y `node scripts/humo-release.mjs`, y con un escaneo real en un build release. Si fallara, la regla se añade en `app/proguard-rules.pro` (archivo fuera del ámbito de este informe).
- `VERIFICAR` Permisos fusionados: tras añadir CameraX, revisar el manifiesto fusionado (`app/build/intermediates/merged_manifests`) por si algún artefacto añade `CAMERA`. Declarar en `app/src/main/AndroidManifest.xml`: `<uses-permission android:name="android.permission.CAMERA" />` y `<uses-feature android:name="android.hardware.camera" android:required="false" />` (no se leyó la fuente oficial aquí; práctica estándar de Android). Permiso en tiempo de ejecución (peligroso): pedirlo solo al abrir «Unirse con QR».
- `VERIFICAR` Carga útil real del QR: si supera ~2 KB habrá que comprimirla o partirla; confirmar con prueba de ida y vuelta (generar con `QRCodeWriter` y decodificar con `QRCodeReader` en un test JVM, sin cámara).
- `VERIFICAR` Robustez de lectura en el móvil de Joan (luz fuerte, pantalla con brillo bajo). El analizador puede reintentar con `DecodeHintType.TRY_HARDER` y, si fallase en la práctica, valorar la opción C cuando cumpla la antigüedad.
- CameraX 1.7.0 se descarta por ahora solo por estar en el límite de antigüedad, no por un fallo conocido.

## Recomendación
**Opción A: `com.google.zxing:core:3.5.4` + CameraX `1.6.2` con analizador propio.** Es la única combinación con piezas mantenidas y ≥ 2 semanas de antigüedad que encaja con Compose y con la estética propia de la app, sin Play Services. zxing-android-embedded está parado desde 2021–2022 y trae su propia actividad; zxing-cpp es demasiado reciente y añade nativo.

Líneas exactas para `gradle/libs.versions.toml` (reservado: las aplica el agente principal):

```toml
# [versions]
zxing = "3.5.4"
camerax = "1.6.2"

# [libraries]
zxing-core = { module = "com.google.zxing:core", version.ref = "zxing" }
androidx-camera-core = { module = "androidx.camera:camera-core", version.ref = "camerax" }
androidx-camera-camera2 = { module = "androidx.camera:camera-camera2", version.ref = "camerax" }
androidx-camera-lifecycle = { module = "androidx.camera:camera-lifecycle", version.ref = "camerax" }
androidx-camera-view = { module = "androidx.camera:camera-view", version.ref = "camerax" }
```

Líneas exactas para `app/build.gradle.kts` (bloque `dependencies`, junto a las de `maplibre`/`room`):

```kotlin
    implementation(libs.zxing.core)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
```

Esquema del analizador (a verificar al implementar; no es API leída de una fuente oficial de zxing): en `analyze(imageProxy)`, tomar `imageProxy.planes[0]` (plano Y), construir `PlanarYUVLuminanceSource(bytes, rowStride, imageProxy.height, 0, 0, imageProxy.width, imageProxy.height, false)` y decodificar con `MultiFormatReader` (hints: `POSSIBLE_FORMATS = [QR_CODE]`); cerrar `imageProxy` en `finally`. Los QR se detectan con cualquier rotación, así que no hace falta girar el buffer. La generación es `QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, n, n, hints)` con `ErrorCorrectionLevel.M` y `CHARACTER_SET = UTF-8`, y el `BitMatrix` se dibuja en un `Canvas` de Compose (fondo blanco y margen de zona de silencio para que lo lean otros móviles).

## Consecuencias
- Positivas: sin Play Services; sin nativo propio nuevo; la lógica de generar/decodificar se prueba con tests JVM sin cámara; UI de escaneo en Compose coherente con el resto.
- Negativas / costes: 5 coordenadas nuevas (4 de CameraX) y permiso `CAMERA` nuevo (justificar en `docs/privacidad.md` y en la ficha de Play: solo para escanear la invitación, la imagen no se guarda ni sale del móvil); código de analizador y pantalla de permisos a mantener; aumenta algo el APK (medir).
- Seguimiento: registrar la decisión en `docs/DECISIONES.md` (agente principal); medir el APK antes y después; ejecutar `:app:minifyReleaseWithR8` y `node scripts/humo-release.mjs`; revisar el manifiesto fusionado; reconsiderar CameraX 1.7.x y zxing-cpp tras estabilizarse; revisar zxing con la skill dependency-maintenance (el proyecto está en modo mantenimiento).

## ¿Afecta al producto?
No como decisión de producto nueva: el QR ya está decidido (invitación «con QR en persona», DECISIONES 2026-12-02) y la skill `dependency-add` autoriza añadir el lector (DECISIONES 2026-12-02, «dependencias»). Solo cambia lo que ve el usuario al pedir el permiso de cámara: texto del diálogo (a definir con el resto de la pantalla de invitación en H37–H41).

## Fuentes
- https://repo1.maven.org/maven2/com/google/zxing/core/maven-metadata.xml y .../3.5.4/ (consultado 2026-12-02)
- https://github.com/zxing/zxing y https://api.github.com/repos/zxing/zxing/releases (consultado 2026-12-02)
- https://repo1.maven.org/maven2/com/journeyapps/zxing-android-embedded/maven-metadata.xml, .../4.3.0/, .../4.3.0/zxing-android-embedded-4.3.0.pom (consultado 2026-12-02)
- https://github.com/journeyapps/zxing-android-embedded y https://api.github.com/repos/journeyapps/zxing-android-embedded/commits (consultado 2026-12-02)
- https://developer.android.com/jetpack/androidx/releases/camera (consultado 2026-12-02)
- https://developer.android.com/media/camera/camerax/analyze (consultado 2026-12-02)
- https://dl.google.com/dl/android/maven2/androidx/camera/camera-core/maven-metadata.xml, .../camera-core/1.6.2/camera-core-1.6.2.pom y .../camera-camera2/1.6.2/camera-camera2-1.6.2.pom (consultado 2026-12-02)
- https://repo1.maven.org/maven2/io/github/zxing-cpp/android/maven-metadata.xml, .../3.2.0/ y https://github.com/zxing-cpp/zxing-cpp/blob/master/wrappers/android/README.md (consultado 2026-12-02)
- Interno: `docs/investigacion/colaborativo.md`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `.claude/skills/dependency-add/SKILL.md`
