#!/usr/bin/env python3
"""Makes the sounds of the caves built round chemical elements (0.47.0) from scratch, with the layers' building blocks.

- The Kunzite Halls and the Lepidolite Grottoes: a bed of far, low glass tones that swell and sink so slowly that no one
  of them is heard to start (crystal_hall, stereo, a seamless loop), and now and then one of the great crystals ringing by
  itself somewhere down the hall (crystal_song1-4, stereo). Low and soft on purpose: Taran took the upper caves' ringing
  drips for birds (0.31.2), so nothing here chirps, slides or starts sharply.
- The Pitchblende Hollows' reactor while it is awake: a hum under boiling water (reactor_hum1-3, mono, so the game sets
  them in the pool; ReactorPitchblendeBlock plays them over one another).

Deterministic, with its own seed. Needs numpy and ffmpeg with libvorbis. Writes
src/main/resources/assets/esoterra_depths/sounds/ambient/*.ogg.
Run from anywhere: python3 tools/synth_element_sounds.py [--previews DIR]
"""
import os, sys
import numpy as np

from synth_sounds import SR, OUT, bandpass, highpass, lowpass, periodic_noise, pink, slow_env
from synth_layer_sounds import cave_ir, conv, fade, filt, hp, level_to, place, save_mp3, save_ogg

# an open chord with no third in it, so it is neither merry nor sad: D3 A3 D4 E4 A4 B4
CHORD = [146.83, 220.0, 293.66, 329.63, 440.0, 493.88]
# a bowed glass's overtones, hardly there
GLASS = ((1, 1.0), (2.0, 0.10), (2.76, 0.05), (5.4, 0.012))


def glass(n, f, rng, periodic):
    """A glass's tone: two of nearly the same pitch, so that it beats slowly. In a loop every partial closes on itself."""
    t = np.arange(n) / SR
    out = np.zeros(n)
    for k, a in GLASS:
        for d in (0.0, rng.uniform(0.12, 0.35)):
            fk = f * k + d
            if periodic: fk = round(fk * n / SR) * SR / n
            out += a * np.sin(2 * np.pi * fk * t + rng.uniform(0, 2 * np.pi))
    return out


def crystal_hall(rng, seconds=48):
    n = seconds * SR
    ir = cave_ir(rng, 4.0, 4.5, predelay=0.03)
    x = np.zeros((2, n))
    for i, f in enumerate(CHORD):
        # each comes up once or twice in the loop, out of nothing and back into it
        env = slow_env(n, rng, 9, 1.0) ** 3
        dry = glass(n, f, rng, True) * env * (0.95 ** i) * (220 / f) ** 0.35
        x += 0.3 * place(dry, rng.uniform(-0.8, 0.8), wrap=True) + 0.7 * conv(dry, ir, True)
    x /= np.sqrt(np.mean(x ** 2)) + 1e-12
    # the hall's own air under it
    air = np.array([filt(periodic_noise(n, rng, pink), lambda f: bandpass(230, 0.7)(f) * highpass(55, 3)(f)) * slow_env(n, rng, 13, 0.5) for _ in range(2)])
    x += 0.55 * air / (np.sqrt(np.mean(air ** 2)) + 1e-12)
    return level_to(hp(x, 60), -36)


def crystal_song(rng, notes):
    n = int(8.5 * SR)
    dry = np.zeros(n)
    t = np.arange(n) / SR
    for f, at, a in notes:
        u = np.maximum(0, t - at)
        env = np.where(t < at, 0, (1 - np.exp(-u / 0.55)) ** 2 * np.exp(-u / 1.7))
        dry += a * glass(n, f, rng, False) * env
    ir = cave_ir(rng, 4.0, 4.5, predelay=0.05)
    wet = conv(dry, ir, False)[:, :n]
    x = 0.15 * place(dry, rng.uniform(-0.7, 0.7)) * np.sqrt(np.mean(wet ** 2) / (np.mean(dry ** 2) + 1e-12)) + wet
    return level_to(fade(filt(hp(x, 60), lowpass(3000, 1)), 0.05, 1.5), -26)


def reactor_hum(rng):
    n = int(5 * SR)
    t = np.arange(n) / SR
    hum = sum(a * np.sin(2 * np.pi * f * t + rng.uniform(0, 6.28)) for f, a in ((98, 1.0), (98.4, 0.8), (147, 0.45), (196, 0.35), (294.5, 0.12)))
    # water coming to the boil on the ore: knocks and small bubbles close together
    boil = np.zeros(n)
    for _ in range(230):
        at, d = rng.uniform(0, 4.9), rng.uniform(0.012, 0.05)
        m = int(d * 5 * SR)
        s = np.arange(m) / SR
        f0 = rng.uniform(240, 900)
        b = np.sin(2 * np.pi * f0 * (s + 2.2 * s * s)) * np.exp(-s / d) * rng.uniform(0.15, 1.0) ** 2
        i = int(at * SR)
        boil[i:i + m] += b[:max(0, n - i)]
    x = hum / np.std(hum) + 0.8 * filt(boil, lowpass(1400, 1)) / (np.std(boil) + 1e-12)
    return level_to(fade(hp(x, 45), 1.2, 1.6), -22)


SONGS = [[(293.66, 0, 1.0), (440.0, 0.5, 0.6)], [(220.0, 0, 1.0), (329.63, 0.7, 0.7)], [(329.63, 0, 1.0), (493.88, 0.4, 0.4)], [(246.94, 0, 1.0), (369.99, 0.9, 0.55)]]

if __name__ == "__main__":
    rng = np.random.default_rng(470)
    made = {"crystal_hall": (crystal_hall(rng), 2)}
    for i, notes in enumerate(SONGS): made[f"crystal_song{i + 1}"] = (crystal_song(rng, notes), 3)
    for i in range(3): made[f"reactor_hum{i + 1}"] = (reactor_hum(rng), 3)
    previews = sys.argv[sys.argv.index("--previews") + 1] if "--previews" in sys.argv else None
    for name, (x, quality) in made.items():
        save_ogg(name, x, quality)
        if previews:
            os.makedirs(previews, exist_ok=True)
            save_mp3(os.path.join(previews, name + ".mp3"), x)
