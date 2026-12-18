# Música de la repetición en vídeo: licencias y atribuciones

> Propósito: registro de las tres pistas de música CC0 que empaqueta la app para los vídeos de repetición (origen, licencia, fecha, huella) · Audiencia: Joan y quien revise licencias · Actualizado: 2026-12-11 · Relacionado: [README.md](../README.md), [investigacion/repeticion-3d.md](investigacion/repeticion-3d.md), [DECISIONES.md](DECISIONES.md)

## Resumen
Las tres pistas son **Creative Commons 0 (CC0 1.0)** de [Freesound](https://freesound.org): se pueden copiar, modificar y
distribuir, también con fines comerciales, sin pedir permiso al autor. Van en `app/src/main/res/raw/` y se mezclan como
pista de audio del vídeo. La app las nombra en Ajustes > Acerca de; el vídeo no lleva línea de créditos (decisión de
Joan). Los autores piden citarlos o avisarles en las descripciones de sus fichas: es una petición, no una obligación
(CC0 no la impone).

## Pistas
| Pista (id en la app) | Autor | Ficha | Archivo en la app |
|---|---|---|---|
| War Around Us (`war_around_us`) | MusicByMisterbates | [608811](https://freesound.org/people/MusicByMisterbates/sounds/608811/) | `musica_war_around_us.mp3` |
| Flux Rocker (`flux_rocker`) | BaDoink | [585938](https://freesound.org/people/BaDoink/sounds/585938/) | `musica_flux_rocker.mp3` |
| Heroic Charge (`heroic_charge`) | code_box | [521417](https://freesound.org/people/code_box/sounds/521417/) | `musica_heroic_charge.mp3` |

- **War Around Us** («Uplifting Dramatic Soundtrack - War Around Us»), subida el 2021-11-16. Épica orquestal, 99 s.
  Petición del autor: «Misterbates - War around us».
- **Flux Rocker** («Flux Rocker.wav»), subida el 2021-09-06. Rock/electrónica a 140 BPM, 55 s, pensada como loop.
- **Heroic Charge**, subida el 2020-06-07. Tensa y heroica con percusión, 44 s. Petición del autor: que se le avise de
  los proyectos que la usen.

## Origen y huellas
Fecha de consulta y descarga: 2026-12-11. La licencia se leyó en el HTML de cada ficha: enlace
[Creative Commons 0](https://creativecommons.org/publicdomain/zero/1.0/) y la frase «You can copy, modify, distribute and
perform the sound, even for commercial purposes, all without the need of asking permission to the author.». Los MP3 son
la previsualización HQ pública de Freesound (el original exige iniciar sesión): mismo sonido y misma licencia, sin
recodificar.

| Archivo | Tamaño | SHA-256 | URL de origen |
|---|---|---|---|
| `musica_war_around_us.mp3` | 2.255.657 B | `60a71a382dce2307f0ad2022a374f50152cbb685c74a633f58b9b191cf64a4a6` | <https://cdn.freesound.org/previews/608/608811_3968818-hq.mp3> |
| `musica_flux_rocker.mp3` | 1.320.101 B | `30c50d76bb26224a58000936bdfe9a2329d838b52b4bac9265391d4062731e85` | <https://cdn.freesound.org/previews/585/585938_2019171-hq.mp3> |
| `musica_heroic_charge.mp3` | 1.010.630 B | `a07ef6af834215cfe1feef97eb592d29acc8365feeffdd51dfe8e74fa3635394` | <https://cdn.freesound.org/previews/521/521417_10962806-hq.mp3> |

Total: 4.586.388 B (unos 4,4 MiB) en el APK.

## Descartadas
No se usan: FreePD (el sitio está cerrado), OpenGameArt (no se pudo verificar la licencia en la ficha) ni música
generada por IA (derechos dudosos). Alternativas CC0 verificadas por si hubiera que cambiar una pista: «Suspense
Orchestral Soundtrack - Hurricane» (MusicByMisterbates, 608813) y «Skibka Music - Winner» (SkibkaMusic, 477597).

## Cómo cambiar una pista
1. Comprobar la licencia en la ficha del sonido (que sea CC0) y anotar URL y fecha aquí.
2. Guardar el MP3 como `res/raw/musica_<id>.mp3` y actualizar la huella de esta página.
3. Si hay una pista nueva, añadirla a `PistaMusica`, a `PistasEmpaquetadas` y a la sección de música de Acerca de.
`res/raw/keep.xml` impide que el reductor de recursos de la release quite las pistas.
