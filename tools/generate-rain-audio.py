#!/usr/bin/env python3
"""Synthesize original rain on a pitched roof and a low distant roll (NumPy + ffmpeg)."""
from pathlib import Path
import subprocess

import numpy as np

DEST = Path(__file__).resolve().parents[1] / "src/main/resources/assets/aerodynamics4mc/sounds/weather"
RATE = 44100
rng = np.random.default_rng(24309)


def noise(n, low, high):
    # Periodic filtered noise. The loop does not need a silent seam.
    f = np.fft.rfftfreq(n, 1 / RATE)
    envelope = (1 - np.exp(-(f / low) ** 2)) * np.exp(-(f / high) ** 2)
    x = np.fft.irfft(np.fft.rfft(rng.normal(size=n)) * envelope, n=n)
    return x / x.std()


def encode(name, samples):
    DEST.mkdir(exist_ok=True, parents=True)
    out = DEST / f"{name}.ogg"
    audio = 0.85 * np.tanh(samples * (0.135 / samples.std()))
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE),
                    "-i", "-", "-c:a", "libvorbis", "-q:a", "5", "-fflags", "+bitexact", str(out)],
                   input=audio.astype("<f4").tobytes(), check=True)


def roof():
    n = RATE * 12
    bed = 0.28 * noise(n, 310, 2850) + 0.13 * noise(n, 2200, 7900)
    t = np.arange(int(RATE * 0.075)) / RATE
    for _ in range(4400):
        start = rng.integers(n)
        freq = rng.uniform(490, 1900)
        hit = np.exp(-t * rng.uniform(60, 190)) * (1 - np.exp(-t * 2600))
        ring = np.sin(2 * np.pi * t * freq) + 0.5 * np.sin(2 * np.pi * t * freq * 1.58)
        tap = (ring + rng.normal(size=len(t)) * np.exp(-t * 390)) * hit
        bed[(start + np.arange(len(t))) % n] += tap * (0.04 + 0.82 * rng.random() ** 4)
    return bed * (1 + 0.06 * noise(n, 0.1, 0.6))


def roll():
    n = 8 * RATE
    t = np.arange(n) / RATE
    rumble = noise(n, 36, 138) * (0.87 + 0.19 * noise(n, 0.5, 2.3))
    echo = noise(n, 88, 405) * (1 + 0.2 * noise(n, 1.1, 5))
    swell = np.interp(t, [0, 0.6, 1, 1.5, 2.4, 3, 4.2, 6, 8], [0, 0.32, 0.95, 0.6, 1, 0.72, 0.48, 0.16, 0])
    return (rumble + 0.41 * echo * np.exp(-t / 2.6)) * swell


if __name__ == "__main__":
    encode("roof", roof())
    encode("distant_roll", roll())
