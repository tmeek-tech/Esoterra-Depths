#!/usr/bin/env python3
"""Makes the stone chest's sounds from scratch (0.30.0, no recordings): its heavy lid grinding open and grinding shut.
Taran, 2026-11-30: "Can you add a stone chest and have it generate in ancient cities and Basalt Galleries ruins?"

  open     the lid sliding back: it breaks loose with a dull crunch, then grinds over the box's rim for the 0.8 s it
           takes to open (StoneChestBlockEntity.OPEN_TICKS), louder and a shade higher as it speeds up, surging three
           times as stone catches on stone (StoneChestRenderer's waver), and eases to a stop with a little grit.
  close    the lid sliding home: the same grind over its 0.7 s (CLOSE_TICKS), then the thud of the slab meeting its
           stop, a knock with weight in it, and a trickle of grit after.

The grind follows the lid's own pace: its loudness is the lid's speed, worked out from the renderer's slide (the same
curve, the same waver). It is made of what stone on stone sounds like: a train of tiny slips, each ringing the slab's
few low modes, a scrape of noise in a band that rises with the speed, the slab's weight dragging under it, and grit.
Played from the chest a little lower or higher each time (StoneChestBlock.playSound).

The project's rules for its sounds hold: mono, 44.1 kHz, Vorbis q4, and nothing carrying weight below 40 Hz (each file
is high-passed and checked by synth_kit.py). Deterministic, with its own seed.

Needs numpy and ffmpeg with libvorbis (ffprobe for the check). Writes
src/main/resources/assets/explorationremix/sounds/stone_chest/*.ogg, then checks them.
Run from anywhere: python3 tools/synth_stone_chest_sounds.py            (make them, then check them)
                   python3 tools/synth_stone_chest_sounds.py --check    (check the files as they are)
                   python3 tools/synth_stone_chest_sounds.py --previews DIR
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import synth_sounds as S
import synth_kit as K
from synth_sounds import SR

OUT = os.path.join(S.ROOT, "src/main/resources/assets/explorationremix/sounds/stone_chest")
SEED = 29700
OPEN_S, CLOSE_S = 16 / 20, 14 / 20      # the lid's slide, as StoneChestBlockEntity's ticks
JUDDER, GRINDS = 0.4, 3.0               # its waver, as StoneChestRenderer's
# every file: how many of it and how long it should be
FILES = {"open": (2, 1.05), "close": (2, 1.15)}
# The slab's modes (Hz, q, strength): a thick stone plate rings low and dies fast, nothing like a bell.
SLAB = ((310.0, 3.5, 1.0), (585.0, 4.0, 0.7), (1040.0, 4.5, 0.45), (1720.0, 4.0, 0.25))


def secs(x): return int(round(x * SR))


def slide(o):
    """StoneChestRenderer.slide, in pixels, for openness o (0 shut to 1 open)."""
    o = np.clip(o, 0.0, 1.0)
    u = o + JUDDER * np.sin(o * 2 * np.pi * GRINDS) / (2 * np.pi * GRINDS)
    return 7.0 * u * u * (3.0 - 2.0 * u)


def speed(n, seconds, opening):
    """The lid's speed at each sample, 0 to 1 at its fastest: the slide's pace as its openness runs evenly from shut
    to open (or back) over the given seconds, as the client's ticks run it; nothing after it stops."""
    t = np.arange(n) / SR
    o = np.clip(t / seconds, 0.0, 1.0)
    if not opening: o = 1.0 - o
    s = slide(o)
    v = np.abs(np.gradient(s)) * SR
    v[t > seconds] = 0.0
    return v / (np.max(v) + 1e-12)


def slips(rng, v, base, rate):
    """Stick and slip: tiny bursts, more and stronger the faster the lid moves, each ringing the slab's modes."""
    n = len(v)
    out = np.zeros(n)
    at = 0
    while True:
        at += max(1, secs(rng.exponential(1.0 / (base + rate * v[min(at, n - 1)]))))
        if at >= n: break
        if v[at] < 0.02: continue
        c = K.burst(rng, rng.uniform(0.0015, 0.005), rng.uniform(0.0005, 0.0018)) * v[at] ** 0.8 * rng.lognormal(0, 0.55)
        S.add_clipped(out, c, at)
    body = sum(a * K.one_shot(out, S.bandpass(f * rng.uniform(0.97, 1.03), q)) for f, q, a in SLAB)
    return body + 0.12 * K.one_shot(out, S.bandpass(3300.0, 0.9))


def scrape(rng, v):
    """The drag itself: noise in a band that rises with the lid's speed, and the slab's weight under it."""
    n = len(v)
    noise = rng.standard_normal(n)
    fc = 260.0 + 520.0 * v
    out = K.moving_band(noise * v, fc, q=0.9)
    out += K.one_shot(noise * v ** 1.3, S.bandpass(2400.0, 1.2)) * 0.1
    out += K.one_shot(rng.standard_normal(n) * v, S.bandpass(105.0, 1.0)) * 2.0
    return out


def grind(rng, n, seconds, opening, variant):
    """The lid grinding over the rim for its slide."""
    v = speed(n, seconds, opening)
    out = slips(rng, v, 60.0 + 10 * variant, 520.0) * 0.55
    out += scrape(rng, v) * 0.5
    out += K.pebbles(n, rng, 0.05, seconds, 70, 4200.0, amp=0.12) * np.maximum(v, 0.15)
    return out


def breakaway(rng, n, amp):
    """The slab breaking loose: a dull crunch and a low knock."""
    out = np.zeros(n)
    S.add_clipped(out, K.crack(rng, centre=820.0, seconds=0.03, decay=0.007, rebounds=2) * 0.6 * amp, 0)
    S.add_clipped(out, K.stone_knock(rng, secs(0.2), 120, 165, 0.03) * 0.5 * amp, secs(0.004))
    return out


def open_(rng, variant):
    n = secs(FILES["open"][1])
    out = breakaway(rng, n, 0.8)
    out += grind(rng, n, OPEN_S, True, variant)
    # it eases to a stop on the back wall: a last scuff and a little grit
    S.add_clipped(out, K.stone_knock(rng, secs(0.15), 150, 210, 0.02) * 0.12, secs(OPEN_S - 0.03))
    out += K.pebbles(n, rng, OPEN_S - 0.05, OPEN_S + 0.12, 50, 3800.0, amp=0.12, fade_s=0.06)
    out = K.echo(out, rng, n, decay=0.4, wet=0.22, lp=3600)
    return S.normalize_peak(K.fade(K.hp(out, 45.0, 6), 0.002, 0.08), -2.0)


def close(rng, variant):
    n = secs(FILES["close"][1])
    out = breakaway(rng, n, 0.5)
    out += grind(rng, n, CLOSE_S, False, variant)
    # home: the slab meets its stop, a heavy knock, a crack of grit and a short low puff of the air it pushed
    at = secs(CLOSE_S)
    m = secs(0.35)
    S.add_clipped(out, K.stone_knock(rng, m, 92 + 6 * variant, 128, 0.06) * 0.95, at)
    S.add_clipped(out, K.crack(rng, centre=650.0, seconds=0.02, decay=0.005, rebounds=1) * 0.45, at)
    puff = S.tone(np.linspace(118.0, 74.0, m), S.env_ad(m, 0.003, 0.07), ((1, 1.0), (2, 0.35)))
    S.add_clipped(out, puff * 0.4, at)
    out += K.pebbles(n, rng, CLOSE_S + 0.01, CLOSE_S + 0.3, 90, 3600.0, amp=0.18, fade_s=0.1)
    out = K.echo(out, rng, n, decay=0.45, wet=0.25, lp=3200)
    return S.normalize_peak(K.fade(K.hp(out, 45.0, 6), 0.002, 0.1), -1.5)


MAKERS = {"open": open_, "close": close}


def names():
    for sound, (count, seconds) in FILES.items():
        for i in range(1, count + 1):
            yield sound, (sound if count == 1 else f"{sound}_{i}"), i, seconds


def check():
    K.OUT = OUT
    K.FILES = dict(FILES)
    return K.check()


def main():
    S.OUT = OUT
    for k, (sound, name, i, _) in enumerate(names()):
        S.save(name, MAKERS[sound](np.random.default_rng(SEED + 31 * k + i), i - 1))


if __name__ == "__main__":
    args = sys.argv[1:]
    if "--check" not in args:
        main()
    problems = check()
    if "--previews" in args:
        K.OUT = OUT
        K.previews(args[args.index("--previews") + 1], ("open_1", "close_1"))
    for p in problems:
        print("PROBLEM:", p)
    sys.exit(1 if problems else 0)
