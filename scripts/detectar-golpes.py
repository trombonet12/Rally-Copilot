#!/usr/bin/env python3
"""Detecta los golpes (inicios de nota marcados) de las pistas de música de la repetición.

Uso: python -I scripts/detectar-golpes.py [pista.mp3 ...]
Sin argumentos procesa app/src/main/res/raw/musica_*.mp3 y deja junto a cada una `musica_<id>_golpes.txt`: la línea
`duracion <s>` (lo que dura la pista, para repetir los golpes cuando la música va en bucle) y un instante en segundos
por línea (las líneas con # son comentarios). Los cortes del guion de la repetición se alinean
con el golpe más cercano (motor/repeticion). Necesita ffmpeg y numpy; el resultado se versiona, no se calcula en el
móvil.
"""
import subprocess
import sys
from pathlib import Path

import numpy as np

FS = 22050
VENTANA = 1024
SALTO = 256
BANDA_MAX_HZ = 5000
SEPARACION_MIN_S = 0.4
MEDIA_LOCAL_S = 0.6
UMBRAL_DESVIACIONES = 1.0


def decodificar(ruta: Path) -> np.ndarray:
    cmd = ["ffmpeg", "-v", "error", "-i", str(ruta), "-ac", "1", "-ar", str(FS), "-f", "f32le", "-"]
    crudo = subprocess.run(cmd, check=True, stdout=subprocess.PIPE).stdout
    return np.frombuffer(crudo, dtype="<f4")


def flujo_espectral(x: np.ndarray) -> np.ndarray:
    ventana = np.hanning(VENTANA)
    n = 1 + (len(x) - VENTANA) // SALTO
    bins = int(BANDA_MAX_HZ / (FS / VENTANA))
    marcos = np.lib.stride_tricks.as_strided(
        x, shape=(n, VENTANA), strides=(x.strides[0] * SALTO, x.strides[0])
    )
    espectro = np.abs(np.fft.rfft(marcos * ventana, axis=1))[:, :bins]
    logaritmo = np.log1p(30.0 * espectro)
    subida = np.maximum(0.0, np.diff(logaritmo, axis=0))
    flujo = subida.sum(axis=1)
    return np.concatenate([[0.0], flujo])


def picos(flujo: np.ndarray) -> list[float]:
    paso_s = SALTO / FS
    ancho = max(1, int(MEDIA_LOCAL_S / paso_s))
    nucleo = np.ones(2 * ancho + 1) / (2 * ancho + 1)
    media = np.convolve(flujo, nucleo, mode="same")
    desviacion = np.sqrt(np.convolve((flujo - media) ** 2, nucleo, mode="same"))
    umbral = media + UMBRAL_DESVIACIONES * desviacion
    separacion = int(SEPARACION_MIN_S / paso_s)
    candidatos = [i for i in range(1, len(flujo) - 1) if flujo[i] >= flujo[i - 1] and flujo[i] > flujo[i + 1] and flujo[i] > umbral[i]]
    elegidos: list[int] = []
    for i in sorted(candidatos, key=lambda k: -flujo[k]):
        if all(abs(i - j) >= separacion for j in elegidos):
            elegidos.append(i)
    return [round(i * paso_s, 3) for i in sorted(elegidos)]


def main() -> None:
    raiz = Path(__file__).resolve().parent.parent
    pistas = [Path(a) for a in sys.argv[1:]] or sorted((raiz / "app/src/main/res/raw").glob("musica_*.mp3"))
    for pista in pistas:
        x = decodificar(pista)
        golpes = picos(flujo_espectral(x))
        salida = pista.with_name(pista.stem + "_golpes.txt")
        cabecera = f"# Golpes de {pista.name} (s). Generado por scripts/detectar-golpes.py; no editar a mano.\n"
        cuerpo = f"duracion {len(x) / FS:.3f}\n" + "\n".join(f"{g:.3f}" for g in golpes) + "\n"
        salida.write_text(cabecera + cuerpo, encoding="utf-8")
        intervalos = np.diff(golpes)
        print(f"{pista.name}: {len(x) / FS:.1f} s, {len(golpes)} golpes, intervalo mediano {np.median(intervalos):.2f} s")


if __name__ == "__main__":
    main()
