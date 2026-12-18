# Música de la repetición en vídeo: licencias y atribuciones

> Propósito: registro de las seis pistas de música CC BY 4.0 que empaqueta la app para los vídeos de repetición (origen, licencia, atribución exacta, fecha, huella) · Audiencia: Joan y quien revise licencias · Actualizado: 2026-12-18 · Relacionado: [README.md](../README.md), [investigacion/repeticion-3d.md](investigacion/repeticion-3d.md), [DECISIONES.md](DECISIONES.md)

## Resumen
Las seis pistas son **Creative Commons Reconocimiento 4.0 (CC BY 4.0)**: se pueden copiar, modificar y distribuir, también con
fines comerciales, **a condición de atribuir al autor** (título, autor, licencia y enlace). Sustituyen desde la 2.6 a las tres
pistas CC0 de Freesound de la 2.4 (War Around Us, Flux Rocker, Heroic Charge), que se retiraron porque a Joan le parecían flojas.
Van en `app/src/main/res/raw/` y se mezclan como pista de audio del vídeo. La atribución exacta está en Ajustes > Acerca de >
«Música de la repetición» (con enlace a la página de cada pista); el vídeo no lleva línea de créditos (decisión de Joan). Es lo que
piden los autores: Kevin MacLeod acepta los créditos «en la aplicación y en la página de descarga», y Eric Skiff, un enlace a su sitio.
Licencia: <https://creativecommons.org/licenses/by/4.0/>.

## Pistas
| Pista (id en la app) | Autor | Página de la pista | Archivo en la app |
|---|---|---|---|
| Exhilarate (`exhilarate`) | Kevin MacLeod | <https://incompetech.com/music/royalty-free/index.html?isrc=USUAN1300028> | `musica_exhilarate.mp3` |
| Ready Aim Fire (`ready_aim_fire`) | Kevin MacLeod | <https://incompetech.com/music/royalty-free/index.html?isrc=USUAN1500002> | `musica_ready_aim_fire.mp3` |
| Blown Away (`blown_away`) | Kevin MacLeod | <https://incompetech.com/music/royalty-free/index.html?isrc=USUAN1200100> | `musica_blown_away.mp3` |
| Eighties Action (`eighties_action`) | Kevin MacLeod | <https://incompetech.com/music/royalty-free/index.html?isrc=USUAN1100243> | `musica_eighties_action.mp3` |
| Neolith (`neolith`) | Kevin MacLeod | <https://incompetech.com/music/royalty-free/index.html?isrc=USUAN1100140> | `musica_neolith.mp3` |
| Arpanauts (`arpanauts`) | Eric Skiff (álbum Resistor Anthems, pista 10) | <https://ericskiff.com/music/> | `musica_arpanauts.mp3` |

Atribuciones exactas (las mismas cadenas que `acerca_musica_<id>_atribucion` en `strings_repeticion.xml`):
- «"Exhilarate" Kevin MacLeod (incompetech.com) Licensed under Creative Commons: By Attribution 4.0 License http://creativecommons.org/licenses/by/4.0/»
- «"Ready Aim Fire" Kevin MacLeod (incompetech.com) Licensed under Creative Commons: By Attribution 4.0 License http://creativecommons.org/licenses/by/4.0/»
- «"Blown Away" Kevin MacLeod (incompetech.com) Licensed under Creative Commons: By Attribution 4.0 License http://creativecommons.org/licenses/by/4.0/»
- «"Eighties Action" Kevin MacLeod (incompetech.com) Licensed under Creative Commons: By Attribution 4.0 License http://creativecommons.org/licenses/by/4.0/»
- «"Neolith" Kevin MacLeod (incompetech.com) Licensed under Creative Commons: By Attribution 4.0 License http://creativecommons.org/licenses/by/4.0/»
- «Music: Eric Skiff - Arpanauts - Resistor Anthems - Available at http://EricSkiff.com/music» (el autor pide enlazar su sitio y, opcionalmente, avisarle en eric+music@ericskiff.com).

Estilo y duración: Exhilarate, rock a 170 BPM, 2:25 · Ready Aim Fire, hard rock a 172 BPM, 3:37 · Blown Away, electrónica punk a
170 BPM, 3:46 · Eighties Action, synthwave a 132 BPM, 2:51 · Neolith, rock pesado a 145 BPM, 2:47 · Arpanauts, chiptune, 3:17.

## Origen y huellas
Fecha de consulta y descarga: 2026-12-18. La licencia se leyó en la ficha oficial de cada pieza de Incompetech («Licensed under
Creative Commons: By Attribution 4.0 License») y en ericskiff.com/music («All songs are released under the Creative Commons
Attribution 4.0 (CC-BY) license»). Los originales (MP3 a 320 kbps) se descargaron de esos sitios y se **recodificaron a 128 kbps**
(MP3, 44,1 kHz, sin metadatos) con `ffmpeg -c:a libmp3lame -b:a 128k -ar 44100 -map_metadata -1`; es una adaptación
técnica permitida por la licencia. Junto a cada MP3 va `musica_<id>_golpes.txt`, generado con `scripts/detectar-golpes.py`.

| Archivo | Tamaño | SHA-256 (del MP3 recodificado) |
|---|---|---|
| `musica_exhilarate.mp3` | 2.327.658 B | `5e20d3698c1597a252d836988c28cc26c818e3d3cfa7a6d05fa584172159977a` |
| `musica_ready_aim_fire.mp3` | 3.471.195 B | `14c826f805b0179b6d5bfd39b4ab0bbb5df19c84895ebbb2aaf4e99d527ccfb5` |
| `musica_blown_away.mp3` | 3.614.973 B | `daa746dedbd64904183bc68cce385ea034325394d1ffb22cad2010b37f96d53b` |
| `musica_eighties_action.mp3` | 2.735.586 B | `10aeb0d930a9c73bcbcbb09c7f3d444a7898a7b56154c11cb0c20d8be3d26c6a` |
| `musica_neolith.mp3` | 2.675.818 B | `89146a0ec7cf06245ddbb919995b5bc9dfe2ceed96a5d28ef61851a8f968a1e2` |
| `musica_arpanauts.mp3` | 3.147.276 B | `8012d0f5963ca67764ab1f35f98cf8030e8800ac86649d2948702cde44b405f2` |

Total: 17.972.506 B (unos 17,1 MiB) en el APK, frente a los 4,4 MiB de las tres pistas CC0 anteriores.

## Descartadas
No se usan: Pixabay, YouTube Audio Library y Bensound (licencias propias, no CC), OpenGameArt (no se pudo verificar la licencia de
cada ficha de forma automática) ni música generada por IA (derechos dudosos). Reserva CC BY 4.0 de Kevin MacLeod si se quisiera algo
más agresivo: «Summon the Rawk» (209 BPM) y «Metalmania» (150 BPM).

## Cómo cambiar una pista
1. Comprobar la licencia en la ficha de la pista (CC0 o CC BY; nada NC/ND) y anotar URL, atribución exacta y fecha aquí.
2. Recodificar a ~128 kbps y guardar el MP3 como `res/raw/musica_<id>.mp3`; generar `musica_<id>_golpes.txt` con
   `python -I scripts/detectar-golpes.py`; actualizar la huella de esta página.
3. Si hay una pista nueva, añadirla a `PistaMusica`, a `PistasEmpaquetadas`, a las cadenas `repeticion_pista_<id>*` y
   `acerca_musica_<id>_*` y a `PISTAS_ATRIBUIDAS` (Acerca de).
`res/raw/keep.xml` impide que el reductor de recursos de la release quite las pistas.
