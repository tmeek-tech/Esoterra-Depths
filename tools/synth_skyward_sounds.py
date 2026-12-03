#!/usr/bin/env python3
"""Makes Skyward's sounds from scratch (0.34.8, no recordings). Taran, 2026-12-03: "Can you add a tool rune that casts a
spell that brings you to the surface after holding right click for 6 seconds?" Card answer for its look and sound:
"Rising light": motes rise faster over a rising hum, then a flash, a wash of light blue, and the motes settle.

  gather   the loop each game plays for a holder while the light gathers (client.rune.skyward.SkywardHum), louder and up
           an octave over the six seconds (pitch 0.72 to 1.44), so it is an even, open tone: a soft choir-like pad on G
           (196 Hz) and the D above, its partials shaped toward an "oo", each doubled half a hertz away so it breathes
           once a loop; a high glassy shimmer coming and going over it on slow beats; and a little air. Every frequency
           in it is a whole number of cycles over its two seconds, and its air is noise made to loop, so it loops
           without a seam.
  rise     the holder going up, heard where they stood (and by them as they go): a breath drawn up, a rush of air through
           a band sweeping up from the low hundreds to the top of the hearing, a tone gliding up three octaves under it,
           and at its top the glass chime ringing out with light falling through it. No knock: nothing breaks.
  arrive   the holder coming up on the surface: a soft open chord on a celesta and glass (G, D and B over it), the
           air settling round them, and a few glints drifting down, as the motes do.
  fizzle   a hold broken before it gathered: the tone sinking away an octave and a half, a soft sigh of air falling with
           it, and a few glints going out. Short and quiet: something didn't happen.

The project's rules for its sounds hold: mono, 44.1 kHz, Vorbis q4, and nothing carrying weight below 40 Hz (each file
is high-passed and checked by synth_kit.py). Deterministic, with its own seed.

Needs numpy and ffmpeg with libvorbis (ffprobe for the check). Writes
src/main/resources/assets/explorationremix/sounds/skyward/*.ogg, then checks them.
Run from anywhere: python3 tools/synth_skyward_sounds.py            (make them, then check them)
                   python3 tools/synth_skyward_sounds.py --only rise  (make only these, then check them all)
                   python3 tools/synth_skyward_sounds.py --check     (check the files as they are)
                   python3 tools/synth_skyward_sounds.py --previews DIR
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import synth_sounds as S
import synth_kit as K
from synth_sounds import SR

OUT = os.path.join(S.ROOT, "src/main/resources/assets/explorationremix/sounds/skyward")
SEED = 34800
LOOP_SECONDS = 2.0
# every file: how many of it (one keeps the bare name, several are name_1, name_2, ...) and how long it should be
FILES = {"gather": (1, LOOP_SECONDS), "rise": (2, 1.8), "arrive": (2, 2.2), "fizzle": (2, 1.0)}
# A glass bell's partials (ratio to its first, strength, seconds it rings): the rune stones' glass, bright and cold.
GLASS = ((1.00, 1.00, 0.95), (2.32, 0.55, 0.62), (4.25, 0.34, 0.40), (6.63, 0.20, 0.26), (9.38, 0.11, 0.17), (12.6, 0.06, 0.11))
# A celesta's: nearly harmonic and soft, a struck bar in a wooden box.
CELESTA = ((1.00, 1.00, 0.42), (2.00, 0.30, 0.30), (3.00, 0.10, 0.18), (4.12, 0.06, 0.10), (5.40, 0.03, 0.07))
# A glint: a tiny bell high up.
GLINT = ((1.0, 1.0, 0.05), (2.7, 0.3, 0.03))


def secs(x): return int(round(x * SR))


def bell_at(rng, n, f0, partials, at, amp, attack=0.002, ring=1.0, beat=0.3):
    """A bell of these partials struck {at} seconds in, {amp} loud, into a buffer of n samples."""
    out = np.zeros(n)
    m = n - secs(at)
    if m <= 0: return out
    S.add_clipped(out, K.bell(rng, m, f0, partials, attack=attack, beat=beat, ring=ring, detune=0.002) * amp, secs(at))
    return out


def sweep_noise(rng, n, at, length, lo, hi, q, amp, shape=1.5):
    """Air through a band sweeping from {lo} to {hi} Hz over {length} seconds, swelling in and out ({shape}: how
    sharply)."""
    out = np.zeros(n)
    m = secs(length)
    x = rng.standard_normal(m)
    fc = np.geomspace(lo, hi, m)
    y = K.moving_band(x, fc, q=q) * np.sin(np.pi * np.arange(m) / m) ** shape
    S.add_clipped(out, y / (np.max(np.abs(y)) + 1e-12) * amp, secs(at))
    return out


def gather(rng):
    """The hold's loop: an open, breathing pad with a glassy shimmer and a little air (see the module's notes)."""
    n = secs(LOOP_SECONDS)
    t = np.arange(n) / SR
    step = 1.0 / LOOP_SECONDS                    # every frequency a whole number of these: the loop closes
    out = np.zeros(n)
    # the pad: G and the D above, partials shaped toward an "oo" (strong low ones, a bump near the fifth partial)
    for f0, level in ((196.0, 1.0), (294.0, 0.45)):
        for k, a in ((1, 1.0), (2, 0.7), (3, 0.38), (4, 0.2), (5, 0.16), (6, 0.08), (7, 0.04), (8, 0.025)):
            f = f0 * k
            ph = rng.uniform(0, 2 * np.pi)
            # the partial and its twin half a hertz up: they beat once over the loop, so the pad breathes
            out += level * a * (0.6 * np.sin(2 * np.pi * f * t + ph) + 0.4 * np.sin(2 * np.pi * (f + step) * t + ph + 1.1))
    # a glassy shimmer high over it, coming and going on its own slow beats (whole cycles over the loop)
    for f, rate, a in ((1568.0, 1.5, 0.07), (2352.0, 2.5, 0.05), (3136.0, 1.0, 0.035), (3920.0, 3.5, 0.02)):
        am = 0.5 + 0.5 * np.sin(2 * np.pi * rate * t + rng.uniform(0, 2 * np.pi))
        out += a * am ** 2 * np.sin(2 * np.pi * f * t + rng.uniform(0, 2 * np.pi))
    # a little air through it, made to loop, swelling with the pad's breath
    air = S.filt(S.periodic_noise(n, rng, S.bandpass(2200.0, 1.2)), S.highpass(300, 2))
    out += 0.06 * air * (0.65 + 0.35 * np.sin(2 * np.pi * step * t + 0.5))
    out = S.filt(out, S.highpass(80.0, 4))       # circular, so the loop stays whole
    return S.normalize_rms(out, -18.0)


def rise(rng, variant):
    """Going up: a breath drawn up, a rush of air sweeping up, a tone gliding up under it, and the glass chime at its top."""
    n = secs(1.8)
    out = np.zeros(n)
    # the breath drawn up, swelling to the moment they go
    out += sweep_noise(rng, n, 0.0, 0.12, 900.0, 3200.0, 1.6, 0.22, shape=1.2)
    go = 0.1
    # the rush of air: a band sweeping from the low hundreds up past 7 kHz, loud in its middle
    out += sweep_noise(rng, n, go, 0.75, 260.0, 7500.0, 1.4, 0.5, shape=1.1)
    out += sweep_noise(rng, n, go + 0.05, 0.6, 500.0, 9000.0, 3.0, 0.22, shape=1.4)
    # a tone gliding up three octaves under it, faster as it goes
    m = secs(0.72)
    u = np.linspace(0.0, 1.0, m)
    freq = 140.0 * 2 ** (3.0 * u ** 1.6)
    amp = np.sin(np.pi * u) ** 1.2 * (0.6 + 0.4 * u)
    glide = S.tone(freq, amp, ((1, 1.0), (2, 0.35), (3, 0.12)))
    S.add_clipped(out, glide * 0.32, secs(go))
    # at the top, the glass chime ringing out (a G or an A), with light falling through it, and glints
    top = go + 0.62
    f0 = (784.0, 880.0)[variant % 2]
    out += bell_at(rng, n, f0, GLASS, top, 0.5, ring=1.05)
    out += bell_at(rng, n, f0 * 1.5, CELESTA, top + 0.03, 0.22, ring=0.9)
    out += sweep_noise(rng, n, top + 0.02, 0.9, 7000.0, 1800.0, 2.5, 0.12, shape=1.5)
    for at, f in ((0.05, 4700.0), (0.12 + 0.02 * variant, 5600.0), (0.2, 6300.0), (0.31, 5000.0)):
        S.add_clipped(out, bell_at(rng, secs(0.25), f, GLINT, 0.0, 0.06 + 0.02 * rng.random()), secs(top + at))
    out = K.echo(out, rng, n, decay=0.45, wet=0.25, lp=5500)
    out = S.normalize_rms(K.fade(K.hp(out, 60.0, 6), 0.004, 0.15), -17.5)
    return out * min(1.0, 10 ** (-1.5 / 20) / (np.max(np.abs(out)) + 1e-12))


def arrive(rng, variant):
    """Coming up on the surface: a soft open chord (celesta and glass), the air settling, glints drifting down."""
    n = secs(2.2)
    out = np.zeros(n)
    # the air settling round them: a soft puff through a band falling from bright to mellow
    out += sweep_noise(rng, n, 0.0, 0.55, 5200.0, 900.0, 1.2, 0.2, shape=1.8)
    # the chord, its notes a breath apart, rising: G5, D6, then B6 (the second variant an A minor's E on top)
    notes = ((784.0, 0.0, 0.55), (1174.7, 0.045, 0.42), ((1975.5, 1318.5)[variant % 2], 0.09, 0.3))
    for f, at, amp in notes:
        out += bell_at(rng, n, f, CELESTA, 0.02 + at, amp, attack=0.004, ring=1.5, beat=0.2)
        out += bell_at(rng, n, f, GLASS, 0.02 + at, amp * 0.35, attack=0.006, ring=1.2, beat=0.25)
    # glints drifting down after it, as the motes settle
    at = 0.25
    for i, f in enumerate((6200.0, 5400.0, 5900.0, 4800.0, 5100.0, 4300.0)):
        S.add_clipped(out, bell_at(rng, secs(0.25), f, GLINT, 0.0, 0.045 + 0.02 * rng.random()), secs(at))
        at += 0.13 + 0.1 * rng.random()
    out = K.echo(out, rng, n, decay=0.55, wet=0.3, lp=6000)
    out = S.normalize_rms(K.fade(K.hp(out, 60.0, 6), 0.006, 0.3), -19.0)
    return out * min(1.0, 10 ** (-1.5 / 20) / (np.max(np.abs(out)) + 1e-12))


def fizzle(rng, variant):
    """A broken hold: the tone sinking away, a sigh of air falling with it, a few glints going out."""
    n = secs(1.0)
    out = np.zeros(n)
    m = secs(0.62)
    u = np.linspace(0.0, 1.0, m)
    f_top = (392.0, 440.0)[variant % 2]
    freq = f_top * 2 ** (-1.5 * u ** 0.8)
    amp = np.minimum(1.0, u / 0.03) * (1.0 - u) ** 1.6
    S.add_clipped(out, S.tone(freq, amp, ((1, 1.0), (2, 0.4), (3, 0.15), (5, 0.05))) * 0.4, 0)
    # the same an octave up, fainter, going first
    S.add_clipped(out, S.tone(freq * 2.0, amp * (1.0 - u), ((1, 1.0), (2, 0.2))) * 0.12, 0)
    out += sweep_noise(rng, n, 0.0, 0.5, 3800.0, 500.0, 1.3, 0.16, shape=1.3)
    for at, f in ((0.02, 4400.0), (0.09, 3700.0), (0.17 + 0.03 * variant, 3100.0)):
        S.add_clipped(out, bell_at(rng, secs(0.2), f, GLINT, 0.0, 0.04 + 0.015 * rng.random()), secs(at))
    out = K.echo(out, rng, n, decay=0.3, wet=0.18, lp=4000)
    out = S.normalize_rms(K.fade(K.hp(out, 60.0, 6), 0.004, 0.12), -21.0)
    return out * min(1.0, 10 ** (-2.0 / 20) / (np.max(np.abs(out)) + 1e-12))


MAKERS = {"gather": lambda rng, v: gather(rng), "rise": rise, "arrive": arrive, "fizzle": fizzle}


def names():
    for sound, (count, seconds) in FILES.items():
        for i in range(1, count + 1):
            yield sound, (sound if count == 1 else f"{sound}_{i}"), i, seconds


def check():
    """The kit's check: every file there, mono, 44.1 kHz, about its length, not clipping, nothing low. And the
    gather loop must loop: its last few milliseconds run into its first without a jump."""
    K.OUT = OUT
    K.FILES = {s: v for s, v in FILES.items()}
    problems = K.check()
    x = K.decode(os.path.join(OUT, "gather.ogg"))
    seam = abs(x[0] - x[-1])
    inner = np.max(np.abs(np.diff(x)))
    if seam > 2.0 * inner:
        problems.append(f"gather.ogg: a jump of {seam:.3f} at its seam (inside it at most {inner:.3f})")
    print(f"gather loop seam {seam:.4f}, largest step inside {inner:.4f}")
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
        K.previews(args[args.index("--previews") + 1], ("gather", "rise_1", "arrive_1", "fizzle_1"))
    for p in problems:
        print("PROBLEM:", p)
    sys.exit(1 if problems else 0)
