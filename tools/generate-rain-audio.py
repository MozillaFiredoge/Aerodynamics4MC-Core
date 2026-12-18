#!/usr/bin/env python3
"""Synthesize the weather and foliage loops. Requires NumPy and ffmpeg with libvorbis."""
import argparse
from pathlib import Path
import subprocess

import numpy as np

DEST = Path(__file__).resolve().parents[1] / "src/main/resources/assets/aerodynamics4mc/sounds"
RATE = 44100
rng = np.random.default_rng(24309)


def noise(n, low, high):
    # Phase-continuous filtered noise, including the sub-Hz envelopes.
    freq = np.fft.rfftfreq(n, 1 / RATE)
    envelope = (1 - np.exp(-(freq / low) ** 2)) * np.exp(-(freq / high) ** 2)
    x = np.fft.irfft(np.fft.rfft(rng.normal(size=n)) * envelope, n=n)
    return x / x.std()


def encode(name, samples, rms=0.115):
    path = DEST / f"{name}.ogg"
    path.parent.mkdir(exist_ok=True, parents=True)
    audio = 0.84 * np.tanh(samples * (rms / (0.84 * samples.std())))
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE),
                    "-i", "-", "-c:a", "libvorbis", "-q:a", "5", "-fflags", "+bitexact", str(path)],
                   input=audio.astype("<f4").tobytes(), check=True)


def sprinkle(bed, per_second, modes, decay, volume, splash=0.55):
    """A short water impact excites the modes of the receiving surface."""
    n = len(bed)
    t = np.arange(int(RATE * min(0.16, 5 / decay))) / RATE
    for _ in range(int(n * per_second / RATE)):
        start = rng.integers(n)
        freq, gain = modes[rng.integers(len(modes))]
        freq *= rng.uniform(0.87, 1.18)
        tail = np.exp(-t * decay * rng.uniform(0.72, 1.6))
        phase = 2 * np.pi * t * freq
        ring = np.sin(phase) + 0.45 * np.sin(phase * 1.73) + 0.18 * np.sin(phase * 2.47)
        attack = rng.normal(size=len(t)) * np.exp(-t * 400)
        hit = (tail * gain * ring + splash * attack) * (1 - np.exp(-t * 4200))
        hit *= volume * (0.12 + 0.88 * rng.random() ** 3)
        # Wrap instead of fading the last drops at the loop boundary.
        end = min(n, start + len(t))
        bed[start:end] += hit[:end-start]
        if end - start < len(t):
            bed[:len(t) - (end-start)] += hit[end-start:]
    return bed


def roof(metal):
    n = RATE * (13 if metal else 11)
    bed = 0.19 * noise(n, 240, 1600) + 0.07 * noise(n, 1500, 5700)
    if metal:
        sprinkle(bed, 112, [(328, 0.51), (496, 0.6), (948, 0.49), (1540, 0.43)], 51, 1.5)
        sprinkle(bed, 52, [(2260, 0.24), (3080, 0.18)], 88, 1.25)
    else:
        sprinkle(bed, 126, [(185, 0.58), (345, 0.4), (811, 0.25)], 94, 1.85, 0.22)
    return bed * (1 + 0.08 * noise(n, 0.1, 0.65))


def eaves():
    n = RATE * 17
    bed = 0.018 * noise(n, 560, 3600)
    # Scattered larger drops from an edge into shallow standing water.
    sprinkle(bed, 9, [(830, 0.5), (1390, 0.43), (2120, 0.28)], 102, 1.9, 0.34)
    return bed * np.maximum(0.12, 0.85 + 0.43 * noise(n, 0.17, 1.1))


def leaves(wet):
    n = RATE * (11 if wet else 13)
    swell = np.maximum(0.13, 0.65 + 0.33 * noise(n, 0.18, 1.5))
    flecks = np.maximum(0, noise(n, 2, 33)) ** 2
    soft = noise(n, 350, 1850)
    hiss = noise(n, 1800, 6900)
    bed = (soft * 0.58 + hiss * (0.35 + 0.29 * flecks)) * swell
    if wet:
        sprinkle(bed, 78, [(522, 0.4), (860, 0.32), (1460, 0.24)], 165, 4.6)
    return bed


def wind(strong):
    n = RATE * (17 if strong else 19)
    slow = noise(n, 0.09, 0.37)
    gust = np.maximum(0.05, 0.62 + 0.22 * slow + 0.13 * noise(n, 0.39, 2.6))
    low = noise(n, 44 if strong else 90, 255 if strong else 481)
    middle = noise(n, 330, 1190)
    air = noise(n, 1200, 4520)
    # Separate low-pressure movement from the higher, shorter surges.
    return (low * (0.75 + 0.09 * slow) + 0.47 * middle * gust
            + (0.24 if strong else 0.15) * air * gust ** 2) * (0.34 + gust)


def curtain():
    n = RATE * 17
    swell = 0.78 + 0.1 * noise(n, 0.14, 0.75)
    low = noise(n, 85, 510)
    middle = noise(n, 410, 1860)
    mist = noise(n, 1700, 4970)
    return 0.49 * low + (0.73 * middle + mist * (0.24 + 0.05 * noise(n, 0.6, 3))) * swell


def roll():
    n = 8 * RATE
    t = np.arange(n) / RATE
    rumble = noise(n, 36, 138) * (0.87 + 0.19 * noise(n, 0.5, 2.3))
    echo = noise(n, 88, 405) * (1 + 0.2 * noise(n, 1.1, 5))
    swell = np.interp(t, [0, 0.6, 1, 1.5, 2.4, 3, 4.2, 6, 8], [0, 0.32, 0.95, 0.6, 1, 0.72, 0.48, 0.16, 0])
    return (rumble + 0.41 * echo * np.exp(-t / 2.6)) * swell


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--include-thunder", action="store_true", help="Also regenerate the /aero_downpour preview cue")
    args = parser.parse_args()
    encode("weather/roof", roof(False))
    encode("weather/metal", roof(True))
    encode("weather/eaves", eaves(), 0.072)
    encode("weather/canopy", leaves(True))
    encode("weather/curtain", curtain())
    encode("wind/breeze_loop", wind(False))
    encode("wind/strong_loop", wind(True))
    encode("wind/leaf_rustle_loop", leaves(False))
    if args.include_thunder:
        encode("weather/distant_roll", roll())
