#!/usr/bin/env python3
"""Makes the Hollow Choir's sounds from scratch (no recordings): the Deep Dark's boss. Remade in 0.26.3 as a beast
of bone and sculk on six legs, with a crest of hollow bone pipes along its back that it sings through.

Its voice is a choir of cold, hollow voices and the pipes of its crest, and nothing else. The voices are a glottal
tone through a throat shaped for a dark vowel, each a few cents off the others and none of them steady, so a chord
beats slowly and never settles; the breath that carries them is half of what you hear. The pipes are air columns of
bone, the open ones full and the stopped ones hollow (odd partials only), with breath ringing in them and a chiff as
they speak. Its chords are the old bell's partials (a minor triad spread over two octaves), and its song under the
fight climbs with each phase. Everything physical is stone and bone: dry cracks, dull knocks, the floor taking its
weight, grit. The bell is still here only as the trophy bell and the far toll of a sleeping arena. Nothing here is the
Warden's: no heartbeat, no sonic boom, no bright struck metal, no brass, no scream, no animal roar.

Where the sounds sit: the bell's hum tone is 84 Hz, so its prime, tierce, quint and nominal stack up through the 200
to 600 Hz band, which is where a small speaker hears it and where the toll has to carry across the arena. Nothing
below 40 Hz carries any weight, and every file is high-passed at 33 Hz (the check below holds each to under 0.5 % of
its energy below 25 Hz): the project has been bitten before by sounds that were almost all under 20 Hz and so were
never heard at all (see the old basalt rumble in synth_layer_sounds.py). Mono, 44.1 kHz, Vorbis q4, as the other
creatures' sounds are (tools/sounds.py lists them in sounds.json, with toll_far carrying 160 blocks). Deterministic,
each file from its own seed (its name's): the same script gives the same files every run.

Needs numpy and ffmpeg with libvorbis (ffprobe for the check, matplotlib for --previews). Writes
src/main/resources/assets/explorationremix/sounds/creature/hollow_choir/*.ogg, then checks them.
Run from anywhere: python3 tools/synth_choir_sounds.py                 (make them, then check them)
                   python3 tools/synth_choir_sounds.py --only song,step (make only those, then check them all)
                   python3 tools/synth_choir_sounds.py --check         (check the files as they are)
                   python3 tools/synth_choir_sounds.py --previews DIR  (also WAVs and plots of a few)
"""
import json, os, subprocess, sys, zlib
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import synth_sounds as S
from synth_sounds import SR

OUT = os.path.join(S.ROOT, "src/main/resources/assets/explorationremix/sounds/creature/hollow_choir")
SEED = 11250
F0 = 84.0                        # the bell's hum tone in Hz: its prime, tierce, quint and nominal fill 160 to 600 Hz
LOW_HZ, LOW_SHARE = 25.0, 0.005  # nothing below 25 Hz: it is never heard in game, it only eats the level
HP_HZ, HP_ORDER = 33.0, 8        # the high-pass that holds that line (-19 dB at 25 Hz, nothing at all under 20)

# every file: how many of it (one keeps the bare name, several are name_1, name_2, ...) and how long it should be
FILES = {"wake": (1, 4.0), "toll_far": (1, 3.5), "land": (1, 2.6), "step": (3, 0.5), "blade": (1, 0.9),
         "swing": (1, 0.7), "strike": (1, 0.8), "slam": (1, 1.2), "bite": (1, 0.6), "tail": (1, 0.9),
         "breath": (1, 2.0), "gather": (1, 1.0), "song": (1, 2.4), "charge": (1, 2.2), "smash": (1, 1.6),
         "parried": (1, 0.9), "crack": (1, 2.2), "collapse": (1, 1.8), "rise": (1, 2.0), "phase": (1, 3.0),
         "knock": (1, 0.4), "bloom": (1, 2.2), "sprout": (1, 0.5), "hurt": (2, 0.7), "idle": (1, 5.0),
         "death": (1, 5.0), "drone_1": (1, 8.0), "drone_2": (1, 8.0), "drone_3": (1, 8.0), "reliquary": (1, 1.6),
         "key_set": (1, 1.2)}
TOLERANCE = 0.15                 # how far a file may be off its length, in seconds
PREVIEWS = ("song", "drone_1", "drone_3", "land", "crack", "parried")


# ----------------------------------------------------------------------------------------------- building blocks

def secs(x): return int(x * SR)


def one_shot(x, shape):
    """Filters a one-shot by a magnitude response, padded so the filter's ringing cannot wrap round to its start."""
    n = len(x)
    m = 1 << (n + SR // 2 - 1).bit_length()
    return S.filt(np.pad(x, (0, m - n)), shape)[:n]


def hp(x, fc=HP_HZ, order=HP_ORDER):
    """The rule for every file here: a steep high-pass, so nothing is left under 25 Hz."""
    return one_shot(x, S.highpass(fc, order))


def fade(x, a=0.004, b=None):
    """A click-free start and end (sine-squared), as a one-shot needs."""
    b = a if b is None else b
    n = len(x)
    w = np.ones(n)
    ka, kb = max(1, int(a * SR)), max(1, int(b * SR))
    w[:ka] = np.sin(np.linspace(0, np.pi / 2, ka)) ** 2
    w[-kb:] = np.cos(np.linspace(0, np.pi / 2, kb)) ** 2
    return x * w


def unit(x): return x / (np.std(x) + 1e-12)


def burst(rng, seconds, decay_s):
    """A short burst of noise that dies away: the raw stuff of cracks, knocks and grit."""
    m = max(8, secs(seconds))
    return rng.standard_normal(m) * np.exp(-np.arange(m) / (decay_s * SR))


def crack(rng, centre=1600.0, seconds=0.025, decay=0.004, rebounds=2):
    """Stone or bone splitting: a sharp burst round {centre} Hz and a rebound or two."""
    out = np.zeros(secs(0.16))
    S.add_clipped(out, burst(rng, seconds, decay), 0)
    for _ in range(int(rng.integers(0, rebounds + 1))):
        S.add_clipped(out, burst(rng, seconds * 0.6, decay * 0.7) * rng.uniform(0.3, 0.7),
                      secs(rng.uniform(0.006, 0.05)))
    return one_shot(out, S.bandpass(centre, 0.7))


def pebbles(n, rng, start, end, rate, centre, amp=1.0, fade_s=None, q=0.8):
    """Grit and shards thrown off the stone: short clicks round {centre} Hz, about {rate} a second, thinning out."""
    out = np.zeros(n)
    at = start
    while at < end:
        if fade_s is None or rng.random() < np.exp(-(at - start) / fade_s):
            c = burst(rng, rng.uniform(0.002, 0.008), rng.uniform(0.0004, 0.0016)) * rng.lognormal(0, 0.5) * amp
            S.add_clipped(out, c, secs(at))
        at += rng.exponential(1.0 / rate)
    return one_shot(out, S.bandpass(centre, q))


def swells(n, rng, start, end, gap=(0.08, 0.3), length=(0.12, 0.5)):
    """An envelope of overlapping swells: the stop and go of rock grinding on rock."""
    out = np.zeros(n)
    at = start
    while at < end:
        m = secs(rng.uniform(*length))
        S.add_clipped(out, np.sin(np.pi * np.arange(m) / m) ** 2 * rng.uniform(0.4, 1.0), secs(at))
        at += rng.uniform(*gap)
    return out


def moving_band(x, fc, q=1.0, frame=2048):
    """Noise or a train of pulses through a band whose centre moves: filtered in short overlapping frames (a Hann
    window at half-overlap adds back up to one), which is how the creatures' sweeping hisses are made."""
    n = len(x)
    fc = np.broadcast_to(np.asarray(fc, dtype=float), (n,))
    out = np.zeros(n)
    hop = frame // 2
    for i in range(0, n, hop):
        seg = x[i:i + frame]
        if len(seg) < 32: break
        mid = float(fc[min(i + len(seg) // 2, n - 1)])
        out[i:i + len(seg)] += S.filt(seg * np.hanning(len(seg)), S.bandpass(mid, q))
    return out


def arena(x, rng, n, decay=0.8, wet=0.4, lp=2200, dry=1.0):
    """The sunken stone arena: a dark echo off walls a long way off. The answer is exactly n samples, so every file
    keeps its length; the dry sound must have died inside it."""
    ir = S.reverb_ir(min(3.0, max(1.2, 4 * decay)), rng, decay, lp=lp)
    y = S.convolve(x, ir)[:n]
    return (dry * np.concatenate([x, np.zeros(max(0, n - len(x)))])[:n]
            + wet * np.concatenate([y, np.zeros(max(0, n - len(y)))]))


# ----------------------------------------------------------------------------------------------- the bell

# A bell's partials as multiples of its hum tone, with their strength and how long each rings. Not a harmonic series:
# the tierce (2.4, a minor third over the prime) is what makes a bell sound cold, and the quint and nominal stand a
# fifth and an octave over it. The hum rings on for seconds; the clang above it is gone in a moment.
BELL = ((1.00, 1.00, 3.6), (2.00, 0.85, 2.8), (2.40, 0.60, 2.3), (3.00, 0.45, 1.9), (4.00, 0.75, 1.5),
        (5.04, 0.32, 1.0), (5.95, 0.24, 0.80), (6.75, 0.20, 0.60), (8.10, 0.16, 0.45), (9.42, 0.12, 0.34),
        (11.3, 0.09, 0.26), (13.1, 0.07, 0.20), (16.4, 0.05, 0.15), (20.2, 0.035, 0.11), (25.6, 0.025, 0.08))
CLANG = BELL[4:]     # the clang alone, with no hum under it
UPPER = BELL[5:]     # what is left of a bell once it has been ringing a while


def bell(rng, n, f0, partials=BELL, attack=0.003, beat=0.45, ring=1.0, detune=0.0035, bend=None):
    """A bell struck once: every partial its own sine, each doubled a fraction of a hertz away from itself so the two
    beat slowly against each other (a real bell's two near-equal modes, and its warble), and each a shade off where a
    harmonic series would put it. The pair is struck in step and the quieter one only dips it, so a partial never
    cancels itself, however deep it is or however short the sound. beat: the warble in Hz, faster the higher the
    partial. bend: a curve every partial's pitch follows, for a bell sinking away."""
    t = np.arange(n) / SR
    out = np.zeros(n)
    for ratio, amp, dec in partials:
        f = f0 * ratio * (1 + detune * rng.standard_normal())
        if f > 0.45 * SR: continue
        env = np.minimum(1, t / attack) * np.exp(-t / (dec * ring))
        phase = rng.uniform(0, 2 * np.pi)
        warble = beat * rng.uniform(0.6, 1.5) * (1 + ratio / 10)
        for g, d in ((0.62, 0.0), (0.38, warble)):
            curve = np.broadcast_to(np.asarray((f + d) * (1.0 if bend is None else bend), dtype=float), (n,))
            out += g * amp * env * np.sin(2 * np.pi * np.cumsum(curve) / SR + phase)
    return out / (np.max(np.abs(out)) + 1e-12)


def bone(rng, n, f_lo=420, f_hi=1600, decay=0.035, modes=4):
    """A bone plate rung: a few dry, close-set modes that die in a few hundredths of a second. Wood, not metal."""
    t = np.arange(n) / SR
    out = np.zeros(n)
    f = rng.uniform(f_lo, f_hi)
    for i, r in enumerate((1.0, 1.73, 2.61, 3.42, 4.57)[:modes]):
        fk = f * r * (1 + 0.012 * rng.standard_normal())
        out += 0.8 ** i * np.sin(2 * np.pi * fk * t + rng.uniform(0, 2 * np.pi)) * np.exp(-t / (decay / (1 + 0.6 * i)))
    return out / (np.max(np.abs(out)) + 1e-12)


def clapper(rng, n, f_lo=620, f_hi=1000):
    """What strikes it: bone on bone, a dull hard knock with no metal in it at all."""
    out = np.zeros(n)
    S.add_clipped(out, one_shot(burst(rng, 0.03, 0.0035), S.bandpass(rng.uniform(f_lo, f_hi), 0.7)), 0)
    S.add_clipped(out, bone(rng, min(n, secs(0.12)), 300, 560, 0.03) * 0.5, 0)
    return out / (np.max(np.abs(out)) + 1e-12)


def stone_knock(rng, n, f_lo=170, f_hi=260, decay=0.018):
    """Stone set against stone: a dull knock with the edge filed off it, nothing like a tick on glass."""
    out = np.zeros(n)
    S.add_clipped(out, one_shot(burst(rng, 0.014, 0.0016), S.bandpass(rng.uniform(460, 820), 0.7)), 0)
    m = min(n, secs(0.12))
    S.add_clipped(out, S.tone(np.full(m, rng.uniform(f_lo, f_hi)), S.env_ad(m, 0.002, decay),
                              ((1, 1.0), (2.4, 0.3))) * 0.6, 0)
    return one_shot(out, S.lowpass(2000, 2)) / (np.max(np.abs(out)) + 1e-12)


# ----------------------------------------------------------------------------------------------- the voices

# A throat's resonances for four dark vowels, and how much each one lets through: nothing bright, nothing open. Cold
# and hollow is a low first formant with a narrow second one over it and almost nothing above 3 kHz.
VOWELS = {"oo": ((300, 760, 2300, 3200), (1.00, 0.30, 0.08, 0.03)),
          "oh": ((440, 860, 2500, 3300), (1.00, 0.45, 0.10, 0.03)),
          "aw": ((620, 1000, 2500, 3300), (1.00, 0.55, 0.14, 0.04)),
          "uh": ((520, 1200, 2450, 3300), (1.00, 0.40, 0.18, 0.04))}


def vowel_gain(f, vowel, bw=110.0):
    """How much of a partial at f Hz comes out of a throat shaped for this vowel."""
    fs, amps = VOWELS[vowel]
    f = np.maximum(np.asarray(f, dtype=float), 1e-3)
    g = 0.03 * np.ones_like(f)
    for fc, a in zip(fs, amps):
        g = g + a * S.bandpass(fc, fc / bw)(f)
    return g


def voice(rng, n, f0, vowel, vib=0.004, drift=0.006, breath=0.35, hmax=40, fmax=4200):
    """One cold voice: a glottal tone through a throat shaped for a vowel, its pitch never quite steady (a slow drift
    and a little vibrato), with the breath that carries it. f0 may be a curve, for a voice that slides."""
    t = np.arange(n) / SR
    base = float(np.mean(f0))
    wobble = unit(S.filt(rng.standard_normal(n), S.lowpass(1.3, 2)))
    f = np.asarray(f0, dtype=float) * (1 + drift * wobble
                                       + vib * np.sin(2 * np.pi * rng.uniform(4.0, 5.6) * t + rng.uniform(0, 6.28)))
    harm = [(k, float(vowel_gain(base * k, vowel)) / k ** 0.8) for k in range(1, hmax + 1) if base * k <= fmax]
    x = unit(S.tone(np.broadcast_to(f, (n,)), np.ones(n), harm))
    if breath:
        air = one_shot(rng.standard_normal(n),
                       lambda ff: vowel_gain(ff, vowel) * S.highpass(280, 2)(ff) * S.lowpass(3600, 2)(ff))
        x = x + breath * unit(air)
    return unit(x)


def choir(rng, n, f0, ratios, vowels=("oo", "oh", "uh", "aw"), spread=0.004, breath=0.35, each=2, tilt=0.25):
    """A knot of voices on a chord of the bell's own partials: two or three to a note, each a few cents off the others,
    so the chord beats slowly against itself and never settles. tilt: how much quieter each note up the chord is."""
    out = np.zeros(n)
    for i, r in enumerate(ratios):
        for v in range(each):
            f = np.asarray(f0, dtype=float) * r * (1 + spread * rng.standard_normal())
            out += voice(rng, n, f, vowels[(i + v) % len(vowels)], breath=breath) * rng.uniform(0.7, 1.0) / (1 + tilt * i)
    return unit(out)


CHORD = (1.0, 2.0, 2.4, 3.0, 4.0)   # the choir sings the bell's partials: a minor triad spread over two octaves


# ----------------------------------------------------------------------------------------------- the pipes

def pipe(rng, n, f0, breath=0.45, stopped=False, hmax=24, fmax=5200, vib=0.003, drift=0.005, chiff=0.0):
    """One bone pipe of its crest sounding: the air column's partials (a stopped pipe has only the odd ones, which is
    what makes it hollow), the breath through it ringing at the same partials, and, as it speaks, a chiff of breath
    before the note settles. f0 may be a curve, for a pipe whose note slides."""
    t = np.arange(n) / SR
    base = float(np.mean(f0))
    wobble = unit(S.filt(rng.standard_normal(n), S.lowpass(1.1, 2)))
    f = np.asarray(f0, dtype=float) * (1 + drift * wobble
                                       + vib * np.sin(2 * np.pi * rng.uniform(4.6, 6.2) * t + rng.uniform(0, 6.28)))
    ks = [k for k in range(1, hmax + 1, 2 if stopped else 1) if base * k <= fmax]
    tone = unit(S.tone(np.broadcast_to(f, (n,)), np.ones(n), [(k, 1.0 / k ** 1.7) for k in ks]))

    def shape(ff):
        g = 0.02 * S.highpass(900, 1)(ff)
        for k in ks[:5]:
            g = g + S.bandpass(base * k, 22)(ff) / k
        return g * S.lowpass(4200, 2)(ff)

    x = tone + breath * unit(one_shot(rng.standard_normal(n), shape))
    if chiff:
        m = min(n, secs(0.12))
        c = one_shot(burst(rng, 0.08, 0.025), S.bandpass(base * 3.2, 1.1))[:m]
        x[:len(c)] += chiff * c / (np.max(np.abs(c)) + 1e-12) * 3
    return unit(x)


def pipes(rng, n, f0, ratios, breath=0.45, spread=0.004, tilt=0.2, chiff=0.0):
    """Several pipes of the crest at once on a chord, open and stopped ones in turn, each a few cents off true."""
    out = np.zeros(n)
    for i, r in enumerate(ratios):
        f = np.asarray(f0, dtype=float) * r * (1 + spread * rng.standard_normal())
        out += pipe(rng, n, f, breath=breath, stopped=i % 2 == 1, chiff=chiff) * rng.uniform(0.75, 1.0) / (1 + tilt * i)
    return unit(out)


def thud(rng, n, f_lo=58, f_hi=70, drop=16, decay=0.14, at=0.0):
    """The floor taking a great weight: a deep knock that sags as it goes, with the dull push of the air under it."""
    out = np.zeros(n)
    m = min(n - secs(at), secs(0.7))
    k = np.arange(m) / SR
    S.add_clipped(out, S.tone(rng.uniform(f_lo, f_hi) - drop * np.clip(k / 0.15, 0, 1), S.env_ad(m, 0.004, decay),
                              ((1, 1.0), (2, 0.35), (3.1, 0.12))), secs(at))
    S.add_clipped(out, one_shot(burst(rng, 0.18, decay * 0.4), S.lowpass(300, 2)) * 0.7, secs(at))
    return out


def whoosh(rng, n, f_from, f_to, length, q=1.0, at=0.0):
    """Something long and heavy cutting the air: a band of breath sweeping from one pitch to another, swelling as it
    passes. Starts at {at} and lasts {length} seconds."""
    out = np.zeros(n)
    m = secs(length)
    u = np.linspace(0, 1, m)
    band = unit(moving_band(rng.standard_normal(m), f_from + (f_to - f_from) * u, q, frame=512))
    S.add_clipped(out, band * np.sin(np.pi * u) ** 1.5, secs(at))
    return out


# ----------------------------------------------------------------------------------------------- the sounds

def wake(rng):
    """The summoning: three keys turn in their sockets, and the bell swells up out of the floor behind them, long and
    slow, loud enough for the whole cavern to hear it."""
    n = secs(4.0)
    t = np.arange(n) / SR
    keys = np.zeros(n)
    for at in (0.06, 0.52, 1.0):
        S.add_clipped(keys, stone_knock(rng, secs(0.3)) * rng.uniform(0.7, 1.0), secs(at))
        m = secs(0.22)
        turn = unit(moving_band(rng.standard_normal(m), 640 + 260 * np.linspace(0, 1, m), 1.2, frame=1024))
        S.add_clipped(keys, turn * np.hanning(m) * 0.35, secs(at + 0.02))
    rung = bell(rng, n, F0, attack=1.9, ring=2.4, beat=0.4)
    voices = choir(rng, n, F0, CHORD, spread=0.004, breath=0.5)
    swell = np.clip(t / 3.25, 0, 1) ** 1.6 * np.clip((4.0 - t) / 0.72, 0, 1)
    x = 0.6 * keys + (1.0 * rung + 0.7 * voices) * swell
    x = arena(x, rng, n, decay=1.0, wet=0.5, lp=2200)
    return S.normalize_peak(fade(hp(x), 0.002, 0.25), -2.0)




def toll_far(rng):
    """The same bell from the far side of the cave, and the trophy bell idling: the strike is worn off it by the
    distance and what is left is tail. Dark and quiet, but the same partials, so it is plainly the same bell."""
    n = secs(3.5)
    t = np.arange(n) / SR
    struck = bell(rng, n, F0, attack=0.22, ring=1.1, beat=0.35)
    far = choir(rng, n, F0, (1.0, 2.0, 2.4, 3.0), spread=0.005, breath=0.3)
    swell = (1 - np.exp(-t / 0.55)) * np.exp(-t / 1.5)
    x = one_shot(1.0 * struck + 0.5 * far * swell, S.lowpass(1100, 2))
    x = arena(x, rng, n, decay=1.1, wet=0.75, lp=1300, dry=0.3)
    return S.normalize_peak(fade(hp(x), 0.06, 0.5), -9.0)




def slam(rng):
    """A tendril landing on the arena floor: a deep hard crack, the stone tiles under it smashing and their shards
    going everywhere, and the weight of it through the floor."""
    n = secs(1.2)
    hit = np.zeros(n)
    S.add_clipped(hit, one_shot(burst(rng, 0.022, 0.003), S.bandpass(rng.uniform(900, 1500), 0.8)), 0)
    S.add_clipped(hit, bone(rng, secs(0.22), 380, 820, 0.05) * 0.9, secs(0.001))
    smash = np.zeros(n)
    S.add_clipped(smash, one_shot(burst(rng, 0.1, 0.03), S.bandpass(rng.uniform(380, 620), 0.6)), secs(0.004))
    for _ in range(int(rng.integers(3, 6))):
        S.add_clipped(smash, crack(rng, rng.uniform(900, 2000), 0.03, 0.006) * rng.uniform(0.3, 0.7),
                      secs(rng.uniform(0.005, 0.09)))
    m = secs(0.4)
    k = np.arange(m) / SR
    f = rng.uniform(64, 80) - rng.uniform(10, 16) * np.clip(k / 0.1, 0, 1)
    thud = np.zeros(n)
    S.add_clipped(thud, S.tone(f, S.env_ad(m, 0.003, rng.uniform(0.07, 0.1)), ((1, 1.0), (2, 0.3), (3.1, 0.12))), secs(0.002))
    S.add_clipped(thud, one_shot(burst(rng, 0.09, 0.025), S.lowpass(280, 2)) * 0.5, 0)
    shards = pebbles(n, rng, 0.03, 0.75, 45, 2400, amp=0.45, fade_s=0.25)
    shiver = bell(rng, n, F0 * rng.uniform(0.95, 1.05), CLANG, attack=0.005, ring=0.3) * 0.12
    x = 1.0 * hit + 0.7 * smash + 0.9 * thud + 0.5 * shards + shiver
    x = arena(x, rng, n, decay=0.5, wet=0.3, lp=2600)
    return S.normalize_peak(fade(hp(x), 0.001, 0.1), -1.5)






def rise(rng):
    """The crown climbing back up: the groan run the other way, rising and swelling out of the floor, with the stone
    grinding under it, and a bell ticking once as it comes to rest."""
    n = secs(2.0)
    t = np.arange(n) / SR
    climb = F0 * (0.72 + 0.28 * np.clip(t / 1.55, 0, 1) ** 1.2)
    groan = choir(rng, n, climb, (1.0, 2.0, 2.4), spread=0.008, breath=0.5, each=1, tilt=0.15)
    groan = groan * (0.72 + 0.28 * np.sin(2 * np.pi * rng.uniform(19, 26) * t)) * np.clip(t / 1.5, 0, 1) ** 1.3
    grind = unit(moving_band(rng.standard_normal(n), 380 + 340 * np.clip(t / 1.5, 0, 1), 0.9, frame=4096))
    grind = grind * (0.2 + swells(n, rng, 0.0, 1.5, gap=(0.1, 0.3), length=(0.15, 0.5))) * 0.35
    tick = np.zeros(n)
    S.add_clipped(tick, bell(rng, secs(0.4), F0 * 2, UPPER, ring=0.3, beat=1.2), secs(1.58))
    x = 1.0 * groan + grind + 0.45 * tick
    x = arena(x, rng, n, decay=0.6, wet=0.33, lp=2400)
    return S.normalize_peak(fade(hp(x), 0.03, 0.2), -3.0)




# The fight's clock (creature.choir.ChoirActs), in seconds: the bloom's sculk brightens for 24 ticks before it pulses.
# The sound starts with its warning and has its blow at that moment, so what is heard counts down with what is seen.
BLOOM_AT = 1.2


def bloom(rng):
    """The sculk blooming in the last phase. First the warning: a dry crackle gathering over the floor, quickening and
    brightening for a second and a fifth. Then the pulse itself, a low pressure going out through the floor, and the
    crackle scattering away after it, thinner and further off as it goes."""
    n = secs(2.2)
    t = np.arange(n) / SR
    end = 2.05
    spread = np.zeros(n)
    at = 0.03
    while at < BLOOM_AT:                               # the gathering
        u = at / BLOOM_AT
        c = burst(rng, rng.uniform(0.002, 0.007), rng.uniform(0.0004, 0.0014)) * rng.lognormal(0, 0.5) * (0.5 + 0.5 * u)
        S.add_clipped(spread, one_shot(c, S.bandpass(700 + 2200 * u ** 1.4, 0.9)), secs(at))
        at += rng.exponential(1.0 / (36 + 90 * u * u))
    at = BLOOM_AT + 0.02
    while at < end:                                    # the scattering
        u = (at - BLOOM_AT) / (end - BLOOM_AT)
        c = burst(rng, rng.uniform(0.002, 0.007), rng.uniform(0.0004, 0.0014)) * rng.lognormal(0, 0.5) * (1 - 0.8 * u)
        S.add_clipped(spread, one_shot(c, S.bandpass(900 + 2600 * u ** 1.4, 0.9)), secs(at))
        at += rng.exponential(1.0 / (90 * (1 - 0.6 * u)))
    k = np.clip(t - BLOOM_AT, 0, None)
    on = (t >= BLOOM_AT).astype(float)
    pulse = S.tone(np.full(n, rng.uniform(54, 68)) * (1 - 0.12 * np.clip(k / 0.5, 0, 1)),
                   on * np.minimum(1, k / 0.03) * np.exp(-k / 0.4), ((1, 1.0), (2, 0.25), (3.2, 0.08)))
    push = np.zeros(n)
    S.add_clipped(push, one_shot(burst(rng, 0.5, 0.14), S.lowpass(220, 2)), secs(BLOOM_AT))
    rise = np.clip(t / BLOOM_AT, 0, 1)
    swell = unit(moving_band(rng.standard_normal(n), 400 + 1300 * rise, 0.9))
    swell = swell * (0.25 + 0.75 * rise ** 2) * np.minimum(1, t / 0.05) * np.where(t >= BLOOM_AT, np.exp(-k / 0.25), 1.0) * 0.26
    x = 0.8 * pulse + 0.35 * push + 1.1 * spread + swell
    x = arena(x, rng, n, decay=0.6, wet=0.32, lp=2600)
    return S.normalize_peak(fade(hp(x), 0.004, 0.14), -3.0)






def sprout(rng):
    """A sprout rising out of the sculk: a small tick as the floor gives, and the quiet unfurling behind it."""
    n = secs(0.5)
    t = np.arange(n) / SR
    u = t / 0.5
    tick = np.zeros(n)
    S.add_clipped(tick, one_shot(burst(rng, 0.008, 0.0012), S.bandpass(rng.uniform(650, 1100), 0.9)), 0)
    S.add_clipped(tick, bone(rng, secs(0.1), 340, 760, 0.014) * 0.6, 0)
    unfurl = unit(moving_band(rng.standard_normal(n), 450 + 1000 * u ** 1.2, 1.1))
    unfurl = unfurl * (0.4 + 0.6 * np.abs(unit(S.filt(rng.standard_normal(n), S.lowpass(45, 1)))))
    unfurl = unfurl * np.minimum(1, t / 0.02) * np.exp(-t / 0.18)
    soft = one_shot(burst(rng, 0.1, 0.035), S.bandpass(rng.uniform(240, 380), 1.1))
    soft = np.pad(soft, (0, max(0, n - len(soft))))[:n]
    x = 0.8 * tick + 0.45 * unfurl + 0.4 * soft
    x = arena(x, rng, n, decay=0.25, wet=0.16, lp=3000)
    return S.normalize_peak(fade(hp(x), 0.002, 0.07), -15.0)


def hurt(rng):
    """Hurt: the chord strains and will not hold, its voices thrown a semitone and a tritone off each other and
    breaking as they go, with a bone plate cracking across them."""
    n = secs(0.7)
    t = np.arange(n) / SR
    f0 = F0 * rng.uniform(0.97, 1.04) * (1 - 0.1 * np.clip(t / 0.7, 0, 1))
    strain = choir(rng, n, f0, (2.0, 2.12, 2.4, 2.83, 3.0), spread=0.01, breath=0.5, each=1, tilt=0.1)
    broken = 0.35 + 0.65 * (np.sin(2 * np.pi * rng.uniform(16, 24) * t + rng.uniform(0, 6.28)) > -0.25)
    env = np.minimum(1, t / 0.008) * np.exp(-t / 0.3)
    plate = np.zeros(n)
    S.add_clipped(plate, one_shot(burst(rng, 0.016, 0.0022), S.bandpass(rng.uniform(1100, 1800), 0.9)), 0)
    S.add_clipped(plate, bone(rng, secs(0.25), 400, 1100, 0.05) * 0.9, 0)
    x = 1.0 * strain * broken * env + 0.6 * plate
    x = arena(x, rng, n, decay=0.45, wet=0.3, lp=2600)
    return S.normalize_peak(fade(hp(x), 0.002, 0.1), -2.5)


def idle(rng):
    """Alive and up: two voices holding the same note a little out of tune, so it beats slowly, breathing in and out.
    Very quiet, and it fades up and away at its ends, so the game can play it over and over without a seam."""
    n = secs(5.0)
    t = np.arange(n) / SR
    apart = rng.uniform(0.24, 0.36)                         # that far out of tune, the two of them beat this slowly
    a = voice(rng, n, F0 * 2, "oo", breath=0.45)
    b = voice(rng, n, F0 * 2 + apart, "oh", breath=0.45)
    breathe = 0.62 + 0.38 * np.sin(2 * np.pi * rng.uniform(0.16, 0.24) * t + rng.uniform(0, 6.28))
    x = arena((a + 0.9 * b) * breathe, rng, n, decay=0.7, wet=0.28, lp=1800)
    return S.normalize_rms(fade(hp(x), 1.2, 1.4), -30)


def death(rng):
    """Beaten: the voices come apart one by one, the highest first, each sagging as it goes out; and when the last of
    them has gone, one bell is struck somewhere far off and sinks away."""
    n = secs(5.0)
    t = np.arange(n) / SR
    voices = np.zeros(n)
    for i, r in enumerate((4.0, 3.0, 2.4, 2.0, 1.0)):
        gone = 0.45 + 0.4 * i + rng.uniform(0, 0.2)
        sag = 1 - rng.uniform(0.015, 0.05) * np.clip((t - gone + 0.6) / 0.6, 0, 1)
        f = F0 * r * (1 + 0.004 * rng.standard_normal()) * sag
        env = np.minimum(1, t / 0.06) * np.clip((gone - t) / rng.uniform(0.22, 0.45), 0, 1)
        voices += voice(rng, n, f, ("oo", "oh", "uh")[i % 3], breath=0.45) * env / (1 + 0.18 * i)
    at = 2.55
    m = n - secs(at)
    tt = np.arange(m) / SR
    sink = 1 - 0.14 * (1 - np.exp(-tt / 1.5))               # 84 Hz down to 72: none of it is lost down low
    last = np.zeros(n)
    S.add_clipped(last, one_shot(bell(rng, m, F0, ring=0.75, beat=0.4, bend=sink), S.lowpass(950, 2)), secs(at))
    x = 0.85 * unit(voices) + 2.2 * last
    x = arena(x, rng, n, decay=1.0, wet=0.55, lp=1800)
    return S.normalize_peak(fade(hp(x), 0.03, 0.8), -2.0)


def reliquary(rng):
    """The city reliquary's lid: stone ground back off stone, a knock as it comes to rest, and one soft chime out of
    the dark inside as it gives up its key."""
    n = secs(1.6)
    t = np.arange(n) / SR
    slide = unit(moving_band(rng.standard_normal(n), 420 + 360 * np.clip(t / 0.7, 0, 1), 0.9))
    slide = slide * (0.2 + swells(n, rng, 0.0, 0.72, gap=(0.05, 0.16), length=(0.08, 0.26))) * np.clip((0.78 - t) / 0.12, 0, 1)
    grit = pebbles(n, rng, 0.02, 0.75, 30, 1300, amp=0.3)
    rest = np.zeros(n)
    S.add_clipped(rest, stone_knock(rng, secs(0.3)), secs(0.74))
    chime = np.zeros(n)
    S.add_clipped(chime, bell(rng, secs(0.78), F0 * 2, BELL[:7], attack=0.02, ring=0.5, beat=0.8), secs(0.82))
    x = 0.6 * slide + 0.25 * grit + 0.6 * rest + 1.0 * chime
    x = arena(x, rng, n, decay=0.7, wet=0.35, lp=2400)
    return S.normalize_peak(fade(hp(x), 0.01, 0.2), -8.0)


def key_set(rng):
    """A choir key pressed into its socket: a dull stone click, and a note that comes up under it and holds, two
    voices a tone apart that never settle onto one another."""
    n = secs(1.2)
    t = np.arange(n) / SR
    click = stone_knock(rng, n)
    held = (voice(rng, n, F0 * 2, "oo", breath=0.4)
            + 0.85 * voice(rng, n, F0 * 2 * 1.125, "oh", breath=0.4))     # a tone apart: it asks, it does not answer
    hold = np.clip((t - 0.12) / 0.4, 0, 1) ** 1.3
    x = 1.0 * click + 0.5 * unit(held) * hold
    x = arena(x, rng, n, decay=0.6, wet=0.3, lp=2200)
    return S.normalize_peak(fade(hp(x), 0.001, 0.22), -9.0)


# ----------------------------------------------------------------------------------------------- the beast (0.26.3)
# The Choir remade as a six-legged beast with a crest of bone pipes along its back: everything it sings comes out of
# those pipes and out of the cold voices, and everything it does lands as bone and stone.

def land(rng):
    """It comes down out of the dark onto its dais: every foot at once on the stone, the floor taking its weight in one
    deep blow, stone breaking under its claws, its bones settling a moment after, and its crest shocked into a gasp."""
    n = secs(2.6)
    t = np.arange(n) / SR
    smash = np.zeros(n)
    S.add_clipped(smash, one_shot(burst(rng, 0.12, 0.035), S.bandpass(rng.uniform(380, 600), 0.6)), secs(0.003))
    for _ in range(6):
        S.add_clipped(smash, crack(rng, rng.uniform(800, 2000), 0.03, 0.006) * rng.uniform(0.3, 0.7),
                      secs(rng.uniform(0.0, 0.12)))
    clatter = np.zeros(n)
    at = 0.18
    while at < 0.75:
        S.add_clipped(clatter, bone(rng, secs(0.2), 320, 1100, 0.04) * rng.uniform(0.25, 0.8), secs(at))
        at += rng.uniform(0.04, 0.12)
    shards = pebbles(n, rng, 0.04, 1.4, 40, 2200, amp=0.45, fade_s=0.5)
    gasp = pipes(rng, n, F0 * 2, CHORD[:4], breath=0.8)
    gasp = gasp * np.clip((t - 0.02) / 0.05, 0, 1) * np.exp(-np.maximum(0, t - 0.05) / 0.5)
    x = 0.85 * thud(rng, n, decay=0.18) + 1.0 * smash + 0.6 * clatter + 0.5 * shards + 0.35 * gasp
    x = arena(x, rng, n, decay=0.9, wet=0.4, lp=2400)
    return S.normalize_peak(fade(hp(x), 0.001, 0.3), -1.0)


def step(rng):
    """A foot of it coming down on the stone: a heavy, dull knock through the floor, and the click of its claw."""
    n = secs(0.5)
    x = thud(rng, n, 72, 96, 14, rng.uniform(0.05, 0.08)) * 0.9
    S.add_clipped(x, stone_knock(rng, secs(0.25), 150, 240, 0.02) * 0.6, 0)
    S.add_clipped(x, bone(rng, secs(0.1), 900, 1700, 0.012, modes=3) * 0.25, secs(rng.uniform(0.0, 0.01)))
    x = x + pebbles(n, rng, 0.01, 0.3, 25, 2000, amp=0.15, fade_s=0.1)
    x = arena(x, rng, n, decay=0.35, wet=0.2, lp=2200)
    return S.normalize_peak(fade(hp(x), 0.001, 0.08), -6.0)


def blade(rng):
    """A blade drawn back to strike: a bone edge dragged hard along bone, rising, and one pipe of the crest climbing a
    fourth with it, so the blow is heard coming. It stops short: the blow is its own sound."""
    n = secs(0.9)
    t = np.arange(n) / SR
    u = np.clip(t / 0.8, 0, 1)
    scrape = unit(moving_band(rng.standard_normal(n), 900 + 1600 * u ** 1.3, 2.2, frame=1024))
    scrape = scrape * (0.35 + 0.65 * swells(n, rng, 0.0, 0.8, gap=(0.02, 0.06), length=(0.03, 0.1)))
    scrape = scrape * np.sin(np.pi * np.clip(t / 0.84, 0, 1)) ** 0.6
    note = pipe(rng, n, F0 * 4 * (1 + 0.333 * u ** 1.5), breath=0.5, stopped=True)
    note = note * np.clip(t / 0.15, 0, 1) * np.clip((0.86 - t) / 0.04, 0, 1)
    x = 0.55 * scrape + 0.6 * note
    x = arena(x, rng, n, decay=0.25, wet=0.15, lp=3200)
    return S.normalize_peak(fade(hp(x), 0.004, 0.03), -4.0)


def swing(rng):
    """A blade swept across the floor in front of it: a deep, broad rush of air the length of the bowl's edge, with the
    long bone of it humming as it goes."""
    n = secs(0.7)
    t = np.arange(n) / SR
    rush = whoosh(rng, n, 260, 900, 0.32, q=0.8) + 0.6 * whoosh(rng, n, 700, 2400, 0.26, q=1.2, at=0.03)
    hum = S.tone(np.full(n, rng.uniform(150, 175)) * (1 + 0.25 * np.clip(t / 0.3, 0, 1)),
                 np.sin(np.pi * np.clip(t / 0.34, 0, 1)) ** 2, ((1, 1.0), (2, 0.4), (3, 0.2)))
    x = 1.0 * rush + 0.35 * hum
    x = arena(x, rng, n, decay=0.3, wet=0.2, lp=2800)
    return S.normalize_peak(fade(hp(x), 0.004, 0.06), -3.0)


def strike(rng):
    """A blade's point driven into the stone: a hard crack as it bites, the knock of the weight behind it, and chips of
    the floor flying."""
    n = secs(0.8)
    hit = np.zeros(n)
    S.add_clipped(hit, one_shot(burst(rng, 0.02, 0.003), S.bandpass(rng.uniform(1100, 1700), 0.8)), secs(0.005))
    S.add_clipped(hit, bone(rng, secs(0.25), 500, 1000, 0.05) * 0.8, secs(0.005))
    S.add_clipped(hit, crack(rng, rng.uniform(900, 1500), 0.03, 0.006) * 0.7, secs(0.008))
    chips = pebbles(n, rng, 0.02, 0.6, 50, 2400, amp=0.4, fade_s=0.2)
    x = 1.0 * hit + 0.9 * thud(rng, n, 80, 100, 18, 0.06, at=0.005) + 0.45 * chips
    x = arena(x, rng, n, decay=0.4, wet=0.25, lp=2800)
    return S.normalize_peak(fade(hp(x), 0.002, 0.08), -1.5)


def bite(rng):
    """Its jaws snapping shut: a hiss of breath as they swing, then the bone of them meeting, hard and hollow, twice."""
    n = secs(0.6)
    t = np.arange(n) / SR
    hiss = one_shot(rng.standard_normal(n), S.bandpass(2600, 1.2)) * np.clip(t / 0.05, 0, 1) * np.clip((0.07 - t) / 0.02, 0, 1)
    clack = np.zeros(n)
    for k, at in enumerate((0.065, 0.082)):
        S.add_clipped(clack, clapper(rng, secs(0.15), 700, 1100) * (1.0 if k == 0 else 0.55), secs(at))
        S.add_clipped(clack, bone(rng, secs(0.2), 380, 700, 0.05) * 0.7, secs(at))
    x = 0.25 * unit(hiss) + 1.0 * clack + 0.5 * thud(rng, n, 100, 130, 20, 0.05, at=0.065)
    x = arena(x, rng, n, decay=0.35, wet=0.22, lp=2600)
    return S.normalize_peak(fade(hp(x), 0.002, 0.06), -3.0)


def tail(rng):
    """Its tail lashing round behind it: a heavy rush low in the air, and the bones of it rattling end to end as it
    swings."""
    n = secs(0.9)
    rush = whoosh(rng, n, 180, 620, 0.45, q=0.7) + 0.5 * whoosh(rng, n, 500, 1500, 0.38, q=1.0, at=0.05)
    rattle = np.zeros(n)
    at = 0.04
    while at < 0.5:
        S.add_clipped(rattle, bone(rng, secs(0.08), 700, 1500, 0.01, modes=3) * rng.uniform(0.3, 0.8), secs(at))
        at += rng.uniform(0.018, 0.05)
    x = 1.0 * rush + 0.45 * rattle
    x = arena(x, rng, n, decay=0.35, wet=0.22, lp=2600)
    return S.normalize_peak(fade(hp(x), 0.004, 0.08), -4.0)


def breath(rng):
    """It draws the air of the bowl in through every pipe of its crest: a long, hollow, rising in-breath that whistles
    higher as it pulls, for as long as the pull lasts, and stops dead."""
    n = secs(2.0)
    t = np.arange(n) / SR
    u = np.clip(t / 1.85, 0, 1)
    air = unit(moving_band(rng.standard_normal(n), 380 + 1500 * u ** 1.2, 1.4, frame=2048))
    whistle = pipes(rng, n, F0 * 4 * (1 + 0.5 * u ** 1.4), (1.0, 1.5, 2.0), breath=1.4)
    env = np.clip(t / 0.35, 0, 1) ** 1.5 * np.clip((1.9 - t) / 0.02, 0, 1)
    x = (0.8 * air + 0.5 * whistle) * env
    x = arena(x, rng, n, decay=0.5, wet=0.3, lp=2600)
    return S.normalize_peak(fade(hp(x), 0.01, 0.06), -3.0)


def gather(rng):
    """Its song gathering in its pipes: the voices and the crest swelling up together out of nothing onto one held
    chord, for the last moment before the ring leaves it. Cut off at its height: the ring is its own sound."""
    n = secs(1.0)
    t = np.arange(n) / SR
    swell = np.clip(t / 0.92, 0, 1) ** 2.2
    voices = choir(rng, n, F0 * (0.97 + 0.03 * swell), CHORD, breath=0.45)
    crest = pipes(rng, n, F0 * 2 * (0.97 + 0.03 * swell), (1.0, 1.5, 2.0), breath=0.6)
    x = (0.8 * voices + 0.6 * crest) * swell * np.clip((0.95 - t) / 0.012, 0, 1)
    x = arena(x, rng, n, decay=0.3, wet=0.12, lp=2600, dry=1.0)
    return S.normalize_peak(fade(hp(x), 0.02, 0.04), -4.0)


def song(rng):
    """A ring of its song leaving it: the whole chord struck at once by voices and pipes together, a bright rap of
    bone at its front, and the sound of it going out across the floor: swelling, passing and gone."""
    n = secs(2.4)
    t = np.arange(n) / SR
    out = (1 - np.exp(-t / 0.03)) * np.exp(-t / 0.75)
    voices = choir(rng, n, F0 * (1 + 0.02 * np.exp(-t / 0.1)), CHORD, breath=0.4)
    crest = pipes(rng, n, F0 * 2, (1.0, 1.5, 2.0, 3.0), breath=0.5, chiff=0.6)
    rap = np.zeros(n)
    S.add_clipped(rap, clapper(rng, secs(0.15)), 0)
    S.add_clipped(rap, bone(rng, secs(0.3), 500, 900, 0.06) * 0.6, 0)
    x = (0.85 * voices + 0.75 * crest) * out + 0.5 * rap
    x = arena(x, rng, n, decay=0.9, wet=0.45, lp=2400)
    return S.normalize_peak(fade(hp(x), 0.001, 0.3), -1.0)


def charge(rng):
    """It lowers its head and runs: every pipe of the crest bellowing at once and climbing a fifth, and its feet
    pounding the floor faster and faster under it."""
    n = secs(2.2)
    t = np.arange(n) / SR
    climb = 1 + 0.5 * np.clip(t / 0.9, 0, 1) ** 1.3
    bellow = pipes(rng, n, F0 * climb, (1.0, 1.06, 1.5, 2.0, 2.12), breath=0.9, spread=0.01, tilt=0.1)
    bellow = bellow * np.clip(t / 0.15, 0, 1) * np.exp(-np.maximum(0, t - 0.9) / 0.4)
    feet = np.zeros(n)
    at, gap = 0.12, 0.2
    while at < 2.0:
        S.add_clipped(feet, thud(rng, secs(0.4), 64, 84, 14, 0.06) * rng.uniform(0.6, 1.0), secs(at))
        S.add_clipped(feet, stone_knock(rng, secs(0.2)) * 0.3, secs(at))
        at += gap
        gap = max(0.1, gap * 0.9)
    x = 0.9 * bellow + 0.8 * feet
    x = arena(x, rng, n, decay=0.6, wet=0.3, lp=2400)
    return S.normalize_peak(fade(hp(x), 0.004, 0.15), -2.0)


def smash(rng):
    """A broken pillar of the bowl smashed through: a great crack of stone, the pillar breaking apart and coming down in
    pieces, and its rubble running out over the floor."""
    n = secs(1.6)
    hit = np.zeros(n)
    S.add_clipped(hit, one_shot(burst(rng, 0.06, 0.012), S.bandpass(rng.uniform(600, 900), 0.6)), 0)
    for _ in range(8):
        S.add_clipped(hit, crack(rng, rng.uniform(500, 1800), 0.035, 0.008) * rng.uniform(0.35, 0.9),
                      secs(rng.uniform(0.0, 0.18)))
    fall_ = np.zeros(n)
    for at in (0.22, 0.38, 0.5):
        S.add_clipped(fall_, thud(rng, secs(0.6), 70, 95, 16, 0.08) * rng.uniform(0.5, 0.9), secs(at + rng.uniform(0, 0.05)))
        S.add_clipped(fall_, stone_knock(rng, secs(0.25)) * 0.5, secs(at))
    rubble = pebbles(n, rng, 0.05, 1.45, 55, 1700, amp=0.6, fade_s=0.55)
    x = 1.3 * hit + 0.55 * thud(rng, n, 56, 66, 14, 0.16) + 0.5 * fall_ + 0.75 * rubble
    x = arena(x, rng, n, decay=0.7, wet=0.35, lp=2400)
    return S.normalize_peak(fade(hp(x), 0.001, 0.2), -1.5)


def parried(rng):
    """A blade turned aside: bone struck hard on bone, ringing for a moment, and the crest yelping as the beast is
    thrown back off it."""
    n = secs(0.9)
    t = np.arange(n) / SR
    ring = np.zeros(n)
    S.add_clipped(ring, one_shot(burst(rng, 0.012, 0.0018), S.bandpass(rng.uniform(1800, 2600), 0.8)), 0)
    S.add_clipped(ring, bone(rng, secs(0.5), 600, 900, 0.16, modes=5), 0)
    S.add_clipped(ring, bell(rng, secs(0.6), F0 * 4, CLANG, attack=0.002, ring=0.25, beat=1.5) * 0.45, 0)
    yelp = pipes(rng, n, F0 * 3 * (1 + 0.12 * np.clip((t - 0.06) / 0.1, 0, 1)), (1.0, 1.41), breath=0.6, spread=0.008)
    yelp = yelp * np.clip((t - 0.05) / 0.03, 0, 1) * np.exp(-np.maximum(0, t - 0.1) / 0.14)
    x = 1.0 * ring + 0.45 * yelp
    x = arena(x, rng, n, decay=0.4, wet=0.25, lp=3000)
    return S.normalize_peak(fade(hp(x), 0.001, 0.08), -2.0)


def crack_(rng):
    """Its heart cracking open: bone splintering round it, and the chord it holds breaking, its voices falling apart
    from each other a tritone down, while a thin glassy shiver of sculk runs on under them."""
    n = secs(2.2)
    t = np.arange(n) / SR
    split = np.zeros(n)
    at = 0.0
    while at < 0.3:
        S.add_clipped(split, crack(rng, rng.uniform(900, 2400), 0.03, 0.006, rebounds=3) * rng.uniform(0.4, 1.0), secs(at))
        at += rng.uniform(0.02, 0.07)
    S.add_clipped(split, bone(rng, secs(0.3), 380, 800, 0.06) * 0.8, 0)
    fallk = 1 - 0.29 * np.clip((t - 0.15) / 1.2, 0, 1) ** 1.2
    cry = choir(rng, n, F0 * fallk, (2.0, 2.4, 2.83, 3.0), spread=0.012, breath=0.5, each=1, tilt=0.1)
    cry = cry * np.clip((t - 0.05) / 0.06, 0, 1) * np.exp(-np.maximum(0, t - 0.25) / 0.6)
    shiver = one_shot(rng.standard_normal(n), S.bandpass(3600, 3.0)) * np.exp(-t / 0.7)
    shiver = shiver * (0.6 + 0.4 * np.sin(2 * np.pi * 17 * t))
    x = 1.0 * split + 0.8 * cry + 0.25 * unit(shiver) * np.exp(-t / 0.7)
    x = arena(x, rng, n, decay=0.8, wet=0.4, lp=2400)
    return S.normalize_peak(fade(hp(x), 0.001, 0.25), -1.0)


def collapse(rng):
    """It crashes down onto its keel: its legs going out from under it, the weight of it hitting the floor, and every
    bone of it clattering to rest."""
    n = secs(1.8)
    clatter = np.zeros(n)
    hit = 0.16
    while hit < 0.75:
        plate = np.zeros(secs(0.2))
        S.add_clipped(plate, burst(rng, 0.012, 0.0018), 0)
        plate = one_shot(plate, S.bandpass(rng.uniform(700, 1800), 0.8))
        S.add_clipped(clatter, (plate + 0.8 * bone(rng, secs(0.2), 340, 1200, 0.04)) * rng.uniform(0.25, 1.0), secs(hit))
        hit += rng.uniform(0.03, 0.1)
    scrape = whoosh(rng, n, 300, 520, 0.25, q=0.8) * 0.5
    grit = pebbles(n, rng, 0.12, 1.6, 30, 2200, amp=0.35, fade_s=0.4)
    x = 0.5 * scrape + 0.7 * thud(rng, n, 60, 72, 18, 0.16, at=0.1) + 0.9 * clatter + 0.4 * grit
    x = arena(x, rng, n, decay=0.65, wet=0.33, lp=2400)
    return S.normalize_peak(fade(hp(x), 0.003, 0.15), -2.0)


def phase(rng):
    """A phase turning: it rears and sings out, the chord it has held climbing to a higher one and every pipe joining
    in, while something low and huge sinks away under it, as the bowl darkens."""
    n = secs(3.0)
    t = np.arange(n) / SR
    up = 1 + 0.125 * np.clip((t - 0.5) / 0.8, 0, 1) ** 1.5           # a tone up
    voices = choir(rng, n, F0 * up, CHORD, breath=0.45)
    crest = pipes(rng, n, F0 * 2 * up, (1.0, 1.5, 2.0, 3.0), breath=0.5)
    env = np.clip(t / 0.4, 0, 1) * np.clip((3.0 - t) / 1.4, 0, 1) ** 1.2
    sink = S.tone(np.full(n, 96.0) * (1 - 0.3 * np.clip(t / 2.5, 0, 1)), np.clip(t / 0.6, 0, 1) * np.exp(-t / 1.2),
                  ((1, 1.0), (2, 0.5), (3, 0.2)))
    x = (0.85 * voices + 0.7 * crest) * env + 0.5 * sink
    x = arena(x, rng, n, decay=1.0, wet=0.5, lp=2200)
    return S.normalize_peak(fade(hp(x), 0.01, 0.4), -1.5)


def knock(rng):
    """A blow that does nothing: a dull knock off bone too hard to mark."""
    n = secs(0.4)
    x = stone_knock(rng, n, 180, 260, 0.025)
    S.add_clipped(x, bone(rng, secs(0.15), 420, 700, 0.03) * 0.7, 0)
    x = arena(x, rng, n, decay=0.25, wet=0.15, lp=2400)
    return S.normalize_peak(fade(hp(x), 0.001, 0.06), -6.0)


# Its song under the fight (client.ChoirDrone): a chord held by its voices and the pipes of its crest, one for each
# phase, each higher and fuller than the last and the last one urgent. Each loops: the end of it runs on into its start.
DRONES = {1: (1.0, (1.0, 2.0, 2.4), (1.0, 1.5), 0.0),
          2: (9 / 8, (1.0, 2.0, 2.4, 3.0), (1.0, 1.5, 2.0), 0.0),
          3: (4 / 3, (1.0, 2.0, 2.4, 3.0, 4.0), (1.0, 1.5, 2.0, 3.0), 2.2)}
DRONE_S, DRONE_XF = 8.0, 1.5


def drone(rng, k):
    n, xf = secs(DRONE_S), secs(DRONE_XF)
    m = n + xf
    t = np.arange(m) / SR
    root, chord, crest_chord, pulse = DRONES[k]
    voices = choir(rng, m, F0 * root, chord, breath=0.45, each=2)
    crest = pipes(rng, m, F0 * 2 * root, crest_chord, breath=0.7)
    swell = 0.7 + 0.3 * np.sin(2 * np.pi * t / 4.0 + rng.uniform(0, 6.28))   # a slow breath in and out, twice a loop
    x = 0.8 * voices + (0.4 + 0.1 * k) * crest * swell
    if pulse:
        x = x * (0.78 + 0.22 * np.sin(2 * np.pi * pulse * t))
    x = hp(x)
    # the loop: its last stretch laid over its first, the one fading in as the other fades out
    w = np.sin(np.linspace(0, np.pi / 2, xf)) ** 2
    out = x[:n].copy()
    out[:xf] = x[:xf] * w + x[n:n + xf] * (1 - w)
    return S.normalize_rms(out, -21)


def drone_1(rng): return drone(rng, 1)


def drone_2(rng): return drone(rng, 2)


def drone_3(rng): return drone(rng, 3)


MAKERS = {"wake": wake, "toll_far": toll_far, "land": land, "step": step, "blade": blade, "swing": swing,
          "strike": strike, "slam": slam, "bite": bite, "tail": tail, "breath": breath, "gather": gather,
          "song": song, "charge": charge, "smash": smash, "parried": parried, "crack": crack_,
          "collapse": collapse, "rise": rise, "phase": phase, "knock": knock, "bloom": bloom, "sprout": sprout,
          "hurt": hurt, "idle": idle, "death": death, "drone_1": drone_1, "drone_2": drone_2, "drone_3": drone_3,
          "reliquary": reliquary, "key_set": key_set}


def names():
    """Every file: the sound it belongs to, its name (one of a sound keeps the bare name, several are name_1,
    name_2, ...), which one of its sound it is, and how long it should be."""
    for sound, (count, seconds) in FILES.items():
        for i in range(1, count + 1):
            yield sound, (sound if count == 1 else f"{sound}_{i}"), i, seconds


# ----------------------------------------------------------------------------------------------- the check

def probe(path):
    """ffprobe's channels, sample rate and length of an OGG."""
    out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "stream=channels,sample_rate:format=duration",
                          "-of", "json", path], check=True, capture_output=True, text=True).stdout
    j = json.loads(out)
    return int(j["streams"][0]["channels"]), int(j["streams"][0]["sample_rate"]), float(j["format"]["duration"])


def decode(path):
    """The OGG decoded to mono floats at 44.1 kHz: the sound as the game hears it, past the encoder."""
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", path, "-f", "f32le", "-ac", "1", "-ar", str(SR), "-"],
                         check=True, capture_output=True).stdout
    return np.frombuffer(raw, dtype=np.float32).astype(np.float64)


def share(x, lo, hi):
    """The share of a sound's energy between two frequencies."""
    power = np.abs(np.fft.rfft(x)) ** 2
    f = np.fft.rfftfreq(len(x), 1 / SR)
    return float(power[(f >= lo) & (f < hi)].sum() / (power.sum() + 1e-30))


def check():
    """Every file there, mono, 44.1 kHz, about the length it should be, not clipping, with next to nothing below
    25 Hz and nothing carrying its weight below 40. Prints each one's length, peak, level and bands, and returns the
    problems found."""
    problems = []
    print(f"{'file':16} {'secs':>5} {'peak dB':>8} {'rms dB':>7} {'<25 Hz':>8} {'<60 Hz':>7} {'<40':>6} {'40-200':>7} "
          f"{'200-600':>8} {'600-1k':>7} {'>1k':>6}")
    for sound, name, i, seconds in names():
        path = os.path.join(OUT, name + ".ogg")
        if not os.path.exists(path):
            problems.append(f"{name}.ogg: missing")
            continue
        channels, rate, length = probe(path)
        x = decode(path)
        peak = float(np.max(np.abs(x)))
        bands = [share(x, *b) for b in ((0, 40), (40, 200), (200, 600), (600, 1000), (1000, SR / 2))]
        s25, s60 = share(x, 0, LOW_HZ), share(x, 0, 60.0)
        notes = []
        if channels != 1: problems.append(f"{name}.ogg: {channels} channels (only mono is placed in the world)")
        if rate != SR: problems.append(f"{name}.ogg: {rate} Hz")
        if abs(length - seconds) > TOLERANCE:
            problems.append(f"{name}.ogg: {length:.2f} s, not about {seconds} s")
            notes.append("LENGTH")
        if peak >= 1.0:
            problems.append(f"{name}.ogg: clipping (peak {peak:.3f})")
            notes.append("CLIPS")
        if s25 >= LOW_SHARE:
            problems.append(f"{name}.ogg: {s25:.2%} of its energy below {LOW_HZ:.0f} Hz")
            notes.append("TOO LOW")
        if bands[0] > 0.25:
            problems.append(f"{name}.ogg: {bands[0]:.0%} of its energy below 40 Hz, which carries nothing")
            notes.append("WEIGHT LOW")
        print(f"{name + '.ogg':16} {length:5.2f} {20 * np.log10(peak + 1e-12):8.2f} "
              f"{20 * np.log10(np.sqrt(np.mean(x ** 2)) + 1e-12):7.2f} {s25:8.4%} {s60:7.2%} "
              + " ".join(f"{b:6.1%}" for b in bands) + ("  " + " ".join(notes) if notes else ""))
    print(f"the Hollow Choir's sounds: {sum(c for c, _ in FILES.values())} files, {len(problems)} problems")
    return problems


def previews(folder, wanted=PREVIEWS):
    """WAVs of a few of them, and a plot of each (its waveform, a spectrogram and its spectrum with the 25 and 40 Hz
    lines marked), so they can be checked without listening. Needs matplotlib."""
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    os.makedirs(folder, exist_ok=True)
    for name in wanted:
        src = os.path.join(OUT, name + ".ogg")
        wav = os.path.join(folder, name + ".wav")
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", src, "-ac", "1", "-ar", str(SR), wav], check=True)
        x = decode(src)
        dur = len(x) / SR
        frame, hop = 4096, 1024
        win = np.hanning(frame)
        cols = max(1, (len(x) - frame) // hop + 1)
        spec = np.array([np.abs(np.fft.rfft(x[i * hop:i * hop + frame] * win)) for i in range(cols)]).T
        sdb = 20 * np.log10(spec / (spec.max() + 1e-12) + 1e-9)
        sf = np.fft.rfftfreq(frame, 1 / SR)
        top = int(np.searchsorted(sf, 2000))
        power = np.abs(np.fft.rfft(x)) ** 2
        f = np.fft.rfftfreq(len(x), 1 / SR)
        fig, ax = plt.subplots(3, 1, figsize=(10, 9))
        ax[0].plot(np.arange(len(x)) / SR, x, lw=0.4, color="#3b4a6b")
        ax[0].set(xlim=(0, dur), ylim=(-1, 1), ylabel="amplitude",
                  title=f"{name}  {dur:.2f} s  peak {20 * np.log10(np.max(np.abs(x)) + 1e-12):.1f} dB")
        im = ax[1].imshow(sdb[:top], origin="lower", aspect="auto", vmin=-80, vmax=0, cmap="magma",
                          extent=(0.0, dur, 0.0, float(sf[top])))
        ax[1].set(ylabel="Hz", xlabel="s")
        fig.colorbar(im, ax=ax[1], label="dB")
        ax[2].semilogx(f[1:], 10 * np.log10(power[1:] / (power.max() + 1e-30) + 1e-14), lw=0.6, color="#3b4a6b")
        for line in (LOW_HZ, 40.0):
            ax[2].axvline(line, color="#b03030", ls="--", lw=0.8)
        ax[2].set(xlim=(10, 20000), ylim=(-120, 5), xlabel="Hz", ylabel="dB",
                  title=f"{share(x, 0, LOW_HZ):.4%} of its energy below {LOW_HZ:.0f} Hz, "
                        f"{share(x, 0, 60.0):.2%} below 60 Hz, {share(x, 200, 600):.1%} in 200-600 Hz")
        ax[2].grid(True, which="both", lw=0.3, alpha=0.4)
        fig.tight_layout()
        fig.savefig(os.path.join(folder, name + ".png"), dpi=110)
        plt.close(fig)
        print(f"{name}: {wav} and {os.path.join(folder, name + '.png')}")


def main(only=None):
    """Makes every file (or only those named), each from its own seed: its name's, so adding or dropping a sound
    leaves the rest as they were."""
    S.OUT = OUT
    for sound, name, i, _ in names():
        if only and name not in only and sound not in only: continue
        S.save(name, MAKERS[sound](np.random.default_rng(SEED + zlib.crc32(name.encode()) % 1000003)))


if __name__ == "__main__":
    args = sys.argv[1:]
    if "--check" not in args:
        main([a for a in args[args.index("--only") + 1].split(",")] if "--only" in args else None)
    problems = check()
    if "--previews" in args:
        previews(args[args.index("--previews") + 1])
    sys.exit(1 if problems else 0)
