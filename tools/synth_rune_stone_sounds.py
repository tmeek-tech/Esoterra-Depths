#!/usr/bin/env python3
"""Makes the rune stones' sounds from scratch (0.23.1, no recordings). Taran, 2026-11-26: "Also give them some magic
effects that make them satisfying to break."

  hum      the loop a stone hums while it is dug. The client plays it louder and higher as the pick works (pitch 0.7 to
           1.35, RuneStoneClient.Hum), so it is a soft, even tone: a fundamental of 220 Hz with a few harmonics (strong
           enough that a small speaker hears it), each doubled half a hertz away so the tone breathes slowly, a faint glassy shimmer over it and a little air.
           Every frequency in it is a whole number of cycles over its two seconds, and its air is noise made to loop,
           so it loops without a seam.
  break    a stone going: a bright crack and grit, the dull knock of the stone's body and a puff of air, then a glassy
           chime ringing out (a glass bell's partials, not a harmonic series) with a shimmer of light falling through it.
  catch    a rune landing in the pack: a clear, soft note (a celesta's, C6) with a sparkle on it. The second rune of a
           stone plays it a fourth higher (FreedRune).
  flare    a stone answering a broken one, from where it lies in the rock: the glass chime again, softer, lower, muffled
           by the rock round it and ringing on in it. The client shifts each answer a few semitones apart, so several
           answering make a chord.
  release  a creature's runes bursting out of its body as it dies (0.34.2, rune.loot.FreedDrops): the stone's burst
           without the stone. A quick breath drawn in (55 ms, so the burst still lands with the killing blow), a soft
           low push of air as the light breaks out, then the glass
           chime a little higher than a stone's (an E or a G, so the catch's C after it resolves it) with light falling
           through it and a few glints over it. No crack, no grit, no knock.

The project's rules for its sounds hold: mono, 44.1 kHz, Vorbis q4, and nothing carrying weight below 40 Hz (each file
is high-passed and checked by synth_kit.py). Deterministic, with its own seed.

Needs numpy and ffmpeg with libvorbis (ffprobe for the check). Writes
src/main/resources/assets/explorationremix/sounds/rune_stone/*.ogg, then checks them.
Run from anywhere: python3 tools/synth_rune_stone_sounds.py            (make them, then check them)
                   python3 tools/synth_rune_stone_sounds.py --only release   (make only these, then check them all)
                   python3 tools/synth_rune_stone_sounds.py --check    (check the files as they are)
                   python3 tools/synth_rune_stone_sounds.py --previews DIR
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import synth_sounds as S
import synth_kit as K
from synth_sounds import SR

OUT = os.path.join(S.ROOT, "src/main/resources/assets/explorationremix/sounds/rune_stone")
SEED = 23100
HUM_SECONDS = 2.0
# every file: how many of it (one keeps the bare name, several are name_1, name_2, ...) and how long it should be
FILES = {"hum": (1, HUM_SECONDS), "break": (2, 1.5), "catch": (2, 1.0), "flare": (3, 1.8), "release": (2, 1.6)}
# A glass bell's partials (ratio to its first, strength, seconds it rings): bright and cold, far from a harmonic series.
GLASS = ((1.00, 1.00, 0.95), (2.32, 0.55, 0.62), (4.25, 0.34, 0.40), (6.63, 0.20, 0.26), (9.38, 0.11, 0.17), (12.6, 0.06, 0.11))
# A celesta's: nearly harmonic and soft, a struck bar in a wooden box.
CELESTA = ((1.00, 1.00, 0.42), (2.00, 0.30, 0.30), (3.00, 0.10, 0.18), (4.12, 0.06, 0.10), (5.40, 0.03, 0.07))


def secs(x): return int(round(x * SR))


def hum(rng):
    """The dug stone's hum: an even, breathing tone that loops without a seam (see the module's notes)."""
    n = secs(HUM_SECONDS)
    t = np.arange(n) / SR
    step = 1.0 / HUM_SECONDS                     # every frequency a whole number of these: the loop closes
    f0 = 220.0
    out = np.zeros(n)
    for k, a in ((1, 1.0), (2, 0.6), (3, 0.32), (4, 0.16), (5, 0.07), (6, 0.04)):
        f = f0 * k
        ph = rng.uniform(0, 2 * np.pi)
        # the partial and its twin half a hertz up: they beat once over the loop, so the tone swells and eases
        out += a * (0.62 * np.sin(2 * np.pi * f * t + ph) + 0.38 * np.sin(2 * np.pi * (f + step) * t + ph))
    # a glassy shimmer high over it, coming and going on its own slow beats
    for f, rate, a in ((1320.0, 1.5, 0.05), (1760.0, 2.5, 0.035), (2640.0, 1.0, 0.02)):
        am = 0.5 + 0.5 * np.sin(2 * np.pi * rate * t + rng.uniform(0, 2 * np.pi))
        out += a * am * np.sin(2 * np.pi * f * t + rng.uniform(0, 2 * np.pi))
    # a little air through it, made to loop
    air = S.filt(S.periodic_noise(n, rng, S.bandpass(900.0, 1.6)), S.highpass(200, 2))
    out += 0.05 * air * (0.7 + 0.3 * np.sin(2 * np.pi * step * t))
    out = S.filt(out, S.highpass(70.0, 4))       # circular, so the loop stays whole
    return S.normalize_rms(out, -17.0)


def bell_at(rng, n, f0, partials, at, amp, attack=0.002, ring=1.0, beat=0.3):
    """A bell of these partials struck {at} seconds in, {amp} loud, into a buffer of n samples."""
    out = np.zeros(n)
    m = n - secs(at)
    S.add_clipped(out, K.bell(rng, m, f0, partials, attack=attack, beat=beat, ring=ring, detune=0.002) * amp, secs(at))
    return out


def shimmer(rng, n, at, length, top, bottom, amp):
    """Light falling: noise through a band that sweeps down from {top} to {bottom} Hz, swelling in and fading out."""
    out = np.zeros(n)
    m = secs(length)
    x = rng.standard_normal(m)
    fc = np.geomspace(top, bottom, m)
    y = K.moving_band(x, fc, q=2.5) * np.sin(np.pi * np.arange(m) / m) ** 1.5
    S.add_clipped(out, y / (np.max(np.abs(y)) + 1e-12) * amp, secs(at))
    return out


def break_(rng, variant):
    """A stone going: crack, grit, knock and air, then the glass chime with light falling through it."""
    n = secs(1.5)
    out = np.zeros(n)
    S.add_clipped(out, K.crack(rng, centre=2300.0 + 250 * variant, seconds=0.03, decay=0.005, rebounds=2) * 0.9, 0)
    S.add_clipped(out, K.crack(rng, centre=1400.0, seconds=0.02, decay=0.004, rebounds=1) * 0.5, secs(0.012))
    S.add_clipped(out, K.stone_knock(rng, secs(0.25), 150, 220, 0.03) * 0.55, 0)
    out += K.pebbles(n, rng, 0.01, 0.45, 110, 3200.0, amp=0.35, fade_s=0.14)
    m = secs(0.2)
    puff = S.tone(np.linspace(130.0, 80.0, m), S.env_ad(m, 0.004, 0.05), ((1, 1.0), (2, 0.25)))
    S.add_clipped(out, puff * 0.35, 0)
    f0 = (740.0, 698.5)[variant % 2]
    out += bell_at(rng, n, f0, GLASS, 0.006, 0.55)
    out += shimmer(rng, n, 0.02, 0.75, 6500.0, 1600.0, 0.16)
    out = K.echo(out, rng, n, decay=0.35, wet=0.22, lp=5000)
    return S.normalize_peak(K.fade(K.hp(out, 45.0, 6), 0.002, 0.12), -1.5)


def catch(rng, variant):
    """A rune landing in the pack: a soft, clear celesta note with a sparkle on it."""
    n = secs(1.0)
    out = np.zeros(n)
    m = secs(0.07)
    swell = rng.standard_normal(m) * np.linspace(0, 1, m) ** 2
    S.add_clipped(out, K.one_shot(swell, S.bandpass(4200.0, 1.5)) * 0.12, 0)
    out += bell_at(rng, n, 1046.5, CELESTA, 0.06, 0.8, attack=0.003, ring=1.0 + 0.1 * variant, beat=0.2)
    for at, f in ((0.075, 3950.0), (0.11 + 0.02 * variant, 4700.0), (0.16, 5600.0)):
        S.add_clipped(out, bell_at(rng, secs(0.25), f, ((1.0, 1.0, 0.05), (2.7, 0.3, 0.03)), 0.0, 0.07 + 0.02 * rng.random()), secs(at))
    out = K.echo(out, rng, n, decay=0.25, wet=0.18, lp=6000)
    return S.normalize_peak(K.fade(K.hp(out, 60.0, 6), 0.002, 0.1), -2.0)


def flare(rng, variant):
    """A stone answering from inside the rock: the glass chime, softer and lower, muffled and ringing on."""
    n = secs(1.8)
    out = bell_at(rng, n, (587.3, 659.3, 784.0)[variant], GLASS, 0.0, 1.0, attack=0.008, ring=1.25, beat=0.4)
    out = K.one_shot(out, S.lowpass(2600.0, 2))
    out = K.echo(out, rng, n, decay=0.8, wet=0.55, lp=2400, dry=0.75)
    return S.normalize_peak(K.fade(K.hp(out, 60.0, 6), 0.004, 0.25), -3.0)


def release(rng, variant):
    """A creature's runes bursting out of it: a breath drawn in, a soft push of air, the glass chime and falling light."""
    n = secs(1.6)
    out = np.zeros(n)
    # the breath drawn in: air through a band that climbs, swelling to the moment the light breaks out
    m = secs(0.06)
    x = rng.standard_normal(m)
    y = K.moving_band(x, np.geomspace(1200.0, 4200.0, m), q=1.8) * np.linspace(0.0, 1.0, m) ** 2.0
    S.add_clipped(out, y / (np.max(np.abs(y)) + 1e-12) * 0.28, 0)
    hit = 0.055
    # the light breaking out: a soft, low push of air, no knock
    m = secs(0.24)
    puff = S.tone(np.linspace(170.0, 95.0, m), S.env_ad(m, 0.006, 0.07), ((1, 1.0), (2, 0.2)))
    S.add_clipped(out, puff * 0.3, secs(hit))
    m = secs(0.18)
    air = S.filt(rng.standard_normal(m), S.bandpass(700.0, 1.2)) * S.env_ad(m, 0.004, 0.06)
    S.add_clipped(out, air / (np.max(np.abs(air)) + 1e-12) * 0.18, secs(hit))
    # the glass chime, ringing out, and the light falling through it
    f0 = (659.3, 784.0)[variant % 2]
    out += bell_at(rng, n, f0, GLASS, hit + 0.004, 0.6, ring=1.1)
    out += shimmer(rng, n, hit + 0.015, 0.85, 7200.0, 1700.0, 0.17)
    # glints over it, a few tiny bells high up as the shards fly
    for at, f in ((0.03, 4300.0), (0.07 + 0.015 * variant, 5200.0), (0.12, 6100.0), (0.2, 4800.0)):
        S.add_clipped(out, bell_at(rng, secs(0.25), f, ((1.0, 1.0, 0.05), (2.7, 0.3, 0.03)), 0.0, 0.06 + 0.02 * rng.random()), secs(hit + at))
    out = K.echo(out, rng, n, decay=0.4, wet=0.24, lp=5200)
    # both as loud as each other to the ear (by their mean, not their peaks), the peaks kept under -1.5 dB
    out = S.normalize_rms(K.fade(K.hp(out, 60.0, 6), 0.004, 0.15), -18.5)
    return out * min(1.0, 10 ** (-1.5 / 20) / (np.max(np.abs(out)) + 1e-12))


MAKERS = {"hum": lambda rng, v: hum(rng), "break": break_, "catch": catch, "flare": flare, "release": release}


def names():
    for sound, (count, seconds) in FILES.items():
        for i in range(1, count + 1):
            yield sound, (sound if count == 1 else f"{sound}_{i}"), i, seconds


def check():
    """The kit's check: every file there, mono, 44.1 kHz, about its length, not clipping, nothing low. And the
    hum must loop: its last few milliseconds run into its first without a jump."""
    K.OUT = OUT
    K.FILES = {s: v for s, v in FILES.items()}
    problems = K.check()
    x = K.decode(os.path.join(OUT, "hum.ogg"))
    # the step across the seam, against the largest step inside it
    seam = abs(x[0] - x[-1])
    inner = np.max(np.abs(np.diff(x)))
    if seam > 2.0 * inner:
        problems.append(f"hum.ogg: a jump of {seam:.3f} at its seam (inside it at most {inner:.3f})")
    print(f"hum loop seam {seam:.4f}, largest step inside {inner:.4f}")
    return problems


def main(only=None):
    """Makes every file (or only those of the sounds named in {only}), each from its own seed."""
    S.OUT = OUT
    for k, (sound, name, i, _) in enumerate(names()):
        if only is None or sound in only:
            S.save(name, MAKERS[sound](np.random.default_rng(SEED + 31 * k + i), i - 1))


if __name__ == "__main__":
    args = sys.argv[1:]
    if "--check" not in args:
        main(args[args.index("--only") + 1].split(",") if "--only" in args else None)
    problems = check()
    if "--previews" in args:
        K.OUT = OUT
        K.previews(args[args.index("--previews") + 1], ("hum", "break_1", "catch_1", "flare_1", "release_1"))
    for p in problems:
        print("PROBLEM:", p)
    sys.exit(1 if problems else 0)
