#!/usr/bin/env python3
"""Building blocks for synthesised one-shots of stone and glass, and the check every file of such a set must pass.
First written for the Hollow Choir's sounds (0.21.9), which left the game in 0.27.3; the rune stones' sounds
(synth_rune_stone_sounds.py) are made from them.

The check holds the project's rules for its sounds: mono, 44.1 kHz, about the length each file should be, no clipping,
under 0.5 % of a file's energy below 25 Hz and nothing carrying its weight below 40 Hz (the project has been bitten
before by sounds that were almost all under 20 Hz and so were never heard at all: see the old basalt rumble in
synth_layer_sounds.py). hp() is the steep high-pass that holds that line.

A set using it sets OUT (the folder its files are in) and FILES ({sound: (how many, seconds)}: one of a sound keeps
the bare name, several are name_1, name_2, ...) before calling check() or previews(). Needs numpy and ffmpeg
(ffprobe for the check, matplotlib for previews).
"""
import json, os, subprocess, sys
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import synth_sounds as S
from synth_sounds import SR

OUT = None                       # the set's folder: set by the set's own script
FILES = {}                       # the set's files: {sound: (how many, seconds)}
LOW_HZ, LOW_SHARE = 25.0, 0.005  # nothing below 25 Hz: it is never heard in game, it only eats the level
HP_HZ, HP_ORDER = 33.0, 8        # the high-pass that holds that line (-19 dB at 25 Hz, nothing at all under 20)
TOLERANCE = 0.15                 # how far a file may be off its length, in seconds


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


def echo(x, rng, n, decay=0.8, wet=0.4, lp=2200, dry=1.0):
    """Stone walls a long way off: a dark echo. The answer is exactly n samples, so every file keeps its length; the
    dry sound must have died inside it."""
    ir = S.reverb_ir(min(3.0, max(1.2, 4 * decay)), rng, decay, lp=lp)
    y = S.convolve(x, ir)[:n]
    return (dry * np.concatenate([x, np.zeros(max(0, n - len(x)))])[:n]
            + wet * np.concatenate([y, np.zeros(max(0, n - len(y)))]))


# ----------------------------------------------------------------------------------------------- struck things

def bell(rng, n, f0, partials, attack=0.003, beat=0.45, ring=1.0, detune=0.0035, bend=None):
    """A bell struck once, its partials given as (ratio to f0, strength, seconds it rings): every partial its own
    sine, each doubled a fraction of a hertz away from itself so the two beat slowly against each other (a real bell's
    two near-equal modes, and its warble), and each a shade off where a harmonic series would put it. The pair is struck in step and the quieter one only dips it, so a partial never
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


def stone_knock(rng, n, f_lo=170, f_hi=260, decay=0.018):
    """Stone set against stone: a dull knock with the edge filed off it, nothing like a tick on glass."""
    out = np.zeros(n)
    S.add_clipped(out, one_shot(burst(rng, 0.014, 0.0016), S.bandpass(rng.uniform(460, 820), 0.7)), 0)
    m = min(n, secs(0.12))
    S.add_clipped(out, S.tone(np.full(m, rng.uniform(f_lo, f_hi)), S.env_ad(m, 0.002, decay),
                              ((1, 1.0), (2.4, 0.3))) * 0.6, 0)
    return one_shot(out, S.lowpass(2000, 2)) / (np.max(np.abs(out)) + 1e-12)


# ----------------------------------------------------------------------------------------------- the check

def names():
    """Every file: the sound it belongs to, its name (one of a sound keeps the bare name, several are name_1,
    name_2, ...), which one of its sound it is, and how long it should be."""
    for sound, (count, seconds) in FILES.items():
        for i in range(1, count + 1):
            yield sound, (sound if count == 1 else f"{sound}_{i}"), i, seconds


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
    print(f"{sum(c for c, _ in FILES.values())} files, {len(problems)} problems")
    return problems


def previews(folder, wanted):
    """WAVs of the files named, and a plot of each (its waveform, a spectrogram and its spectrum with the 25 and 40 Hz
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
