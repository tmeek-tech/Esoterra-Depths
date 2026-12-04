#!/usr/bin/env python3
"""Makes Esoterra: Depths' first ambient sounds from scratch: wind, birds, drips with echoes, bubbling hot springs, the
distant roar of falling water and the basalt rumble (since 0.20.9 only the drips, the roar and the rolls of rumbling are
still saved: see RETIRED; synth_layer_sounds.py makes each layer's own ambience; since 0.31.2 the drips are splashes,
drip_splash and echo_splash, for the ringing drips read as birds; the upper caves' were a soft plop, drip_plop, from
0.31.9 until 0.38.3 took their drips out, so only the Blue Reaches' echoing splashes are still saved). Every loop is
built to repeat seamlessly (its noise and its events wrap around the loop's end). Deterministic: the same script gives
the same sounds.

Needs numpy and ffmpeg with libvorbis. Writes src/main/resources/assets/esoterra_depths/sounds/ambient/*.ogg.
Run from anywhere: python3 tools/synth_sounds.py
"""
import os, subprocess, tempfile, wave
import numpy as np

SR = 44100
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src/main/resources/assets/esoterra_depths/sounds/ambient")


# ----------------------------------------------------------------------------------------------- building blocks

def periodic_noise(n, rng, shape):
    """Noise of length n that loops seamlessly, with magnitude spectrum shape(freqs)."""
    f = np.fft.rfftfreq(n, 1 / SR)
    mag = shape(np.maximum(f, 1e-3))
    mag[0] = 0
    ph = rng.uniform(0, 2 * np.pi, len(f))
    x = np.fft.irfft(mag * np.exp(1j * ph), n)
    return x / (np.std(x) + 1e-12)


def filt(x, shape):
    """Circular filtering by a magnitude response (keeps loops seamless)."""
    n = len(x)
    f = np.fft.rfftfreq(n, 1 / SR)
    return np.fft.irfft(np.fft.rfft(x) * shape(np.maximum(f, 1e-3)), n)


def lowpass(fc, order=2): return lambda f: 1 / np.sqrt(1 + (f / fc) ** (2 * order))
def highpass(fc, order=2): return lambda f: 1 / np.sqrt(1 + (fc / f) ** (2 * order))
def bandpass(fc, q): return lambda f: 1 / np.sqrt(1 + (q * (f / fc - fc / f)) ** 2)
def pink(f): return 1 / np.sqrt(f)
def brown(f): return 1 / f


def slow_env(n, rng, period_s, depth, floor=0.0):
    """A smooth periodic envelope (loops seamlessly), wandering on a time scale of period_s."""
    x = periodic_noise(n, rng, lowpass(1.0 / period_s, 2))
    x = (x - x.min()) / (x.max() - x.min() + 1e-12)
    return floor + (1 - floor) * (1 - depth + depth * x)


def add_wrapped(buf, sig, at):
    """Adds sig into buf starting at sample at, wrapping round the end (for loops)."""
    n = len(buf)
    idx = (at + np.arange(len(sig))) % n
    np.add.at(buf, idx, sig)


def add_clipped(buf, sig, at):
    end = min(len(buf), at + len(sig))
    if at < end: buf[at:end] += sig[:end - at]


def reverb_ir(seconds, rng, decay_s, lp=4000):
    n = int(seconds * SR)
    t = np.arange(n) / SR
    ir = rng.standard_normal(n) * np.exp(-t / decay_s)
    ir = filt(ir, lowpass(lp, 1))
    ir[0] = 0
    return ir / np.sqrt(np.sum(ir ** 2) + 1e-12)


def convolve(x, ir):
    n = len(x) + len(ir) - 1
    m = 1 << (n - 1).bit_length()
    return np.fft.irfft(np.fft.rfft(x, m) * np.fft.rfft(ir, m), m)[:n]


def convolve_wrapped(x, ir):
    """Circular convolution: a reverb tail that wraps round a loop's end."""
    n = len(x)
    pad = np.zeros(n)
    pad[:min(n, len(ir))] = ir[:n]
    return np.fft.irfft(np.fft.rfft(x) * np.fft.rfft(pad), n)


def tone(freq_curve, amp_curve, harmonics=((1, 1.0),)):
    """A tone following per-sample frequency and amplitude curves."""
    phase = 2 * np.pi * np.cumsum(freq_curve) / SR
    out = np.zeros_like(phase)
    for k, a in harmonics:
        out += a * np.sin(k * phase)
    return out * amp_curve


def env_ad(n, attack_s, decay_s):
    t = np.arange(n) / SR
    a = np.minimum(1, t / max(attack_s, 1e-4))
    return a * np.exp(-np.maximum(0, t - attack_s) / decay_s)


def fade_edges(x, s=0.01):
    k = int(s * SR)
    w = np.ones(len(x))
    w[:k] = np.linspace(0, 1, k)
    w[-k:] = np.linspace(1, 0, k)
    return x * w


def normalize_peak(x, db=-3.0):
    return x / (np.max(np.abs(x)) + 1e-12) * 10 ** (db / 20)


def normalize_rms(x, db):
    y = x / (np.sqrt(np.mean(x ** 2)) + 1e-12) * 10 ** (db / 20)
    peak = np.max(np.abs(y))
    return y / peak * 0.97 if peak > 0.97 else y


def save(name, x, quality=4):
    os.makedirs(OUT, exist_ok=True)
    pcm = (np.clip(x, -1, 1) * 32767).astype(np.int16)
    with tempfile.TemporaryDirectory() as d:
        wav = os.path.join(d, "a.wav")
        with wave.open(wav, "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(SR)
            w.writeframes(pcm.tobytes())
        out = os.path.join(OUT, name + ".ogg")
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", str(quality),
                        "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", out], check=True)
    print(f"{name}.ogg  {len(x) / SR:.1f} s")


# ----------------------------------------------------------------------------------------------- the sounds

def drip(rng, f0=None, decay=0.035):
    """One water drip: a short plink whose pitch rises as the bubble forms, with a tiny click on impact."""
    f0 = f0 or rng.uniform(900, 1700)
    n = int(0.25 * SR)
    t = np.arange(n) / SR
    rise = f0 * (1 + rng.uniform(0.6, 1.1) * (1 - np.exp(-t / 0.012)))
    amp = env_ad(n, 0.0015, decay)
    x = tone(rise, amp, ((1, 1.0), (2, 0.12)))
    click = rng.standard_normal(int(0.004 * SR)) * np.exp(-np.arange(int(0.004 * SR)) / (0.0008 * SR)) * 0.4
    x[:len(click)] += filt(np.pad(click, (0, 0)), highpass(2000)) if len(click) > 8 else 0
    return x


def echo_drip(rng, pitch=1.0):
    """A drip in a big cave: the plink, two or three slap-back echoes off far walls, and a long dark tail."""
    d = drip(rng, rng.uniform(900, 1500) * pitch, decay=0.04)
    n = int(3.6 * SR)
    out = np.zeros(n)
    add_clipped(out, d, 0)
    t = 0
    for k in range(3):
        t += rng.uniform(0.22, 0.45)
        add_clipped(out, filt(np.pad(d, (0, 2048)), lowpass(2500 - 600 * k, 1))[:len(d)] * (0.42 * 0.6 ** k), int(t * SR))
    tail = convolve(out, reverb_ir(3.0, rng, 0.9, lp=2200))[:n] * 0.5
    return fade_edges(normalize_peak(out + tail, -3.0), 0.005)


def bird(rng, kind):
    """A small bird somewhere above: four kinds of short phrase."""
    parts = []
    if kind == 1:  # three thin rising "tsee" notes
        for _ in range(3):
            n = int(rng.uniform(0.07, 0.1) * SR)
            t = np.arange(n) / SR
            f = rng.uniform(5200, 6200) + 1400 * t / t[-1]
            parts.append((tone(f, np.clip(np.sin(np.pi * t / t[-1]), 0, None) ** 1.5, ((1, 1), (2, 0.08))), rng.uniform(0.09, 0.14)))
    elif kind == 2:  # a falling trill
        base = rng.uniform(4200, 4800)
        for i in range(12):
            n = int(0.045 * SR)
            t = np.arange(n) / SR
            f = base * (1 - 0.02 * i) - 1500 * t / t[-1]
            parts.append((tone(f, np.clip(np.sin(np.pi * t / t[-1]), 0, None) ** 2, ((1, 1), (2, 0.15))), 0.028))
    elif kind == 3:  # a two-note whistle, high then lower, with a little vibrato
        for f0, dur in ((rng.uniform(4100, 4400), 0.32), (rng.uniform(3300, 3600), 0.38)):
            n = int(dur * SR)
            t = np.arange(n) / SR
            f = f0 * (1 + 0.012 * np.sin(2 * np.pi * 22 * t)) * (1 - 0.03 * t / t[-1])
            a = np.minimum(1, t / 0.03) * np.minimum(1, (t[-1] - t) / 0.06)
            parts.append((tone(f, a, ((1, 1), (2, 0.05))), 0.12))
    else:  # a quick warble of falling and rising chirps
        for i in range(6):
            n = int(rng.uniform(0.05, 0.09) * SR)
            t = np.arange(n) / SR
            up = i % 2 == 0
            f0 = rng.uniform(3000, 3800)
            f = f0 + (1800 if up else -900) * t / t[-1]
            parts.append((tone(f, np.clip(np.sin(np.pi * t / t[-1]), 0, None), ((1, 1), (2, 0.2))), rng.uniform(0.03, 0.07)))
    total = sum(len(p) + int(g * SR) for p, g in parts) + int(1.2 * SR)
    out = np.zeros(total)
    at = int(0.02 * SR)
    for p, gap in parts:
        add_clipped(out, p, at)
        at += len(p) + int(gap * SR)
    # From above and some way off: a little air absorption and a soft room.
    out = filt(out, lowpass(7000, 1))
    out = out + convolve(out, reverb_ir(1.0, rng, 0.35, lp=5000))[:len(out)] * 0.35
    return fade_edges(normalize_peak(out, -4.0), 0.004)


def upper_wind(rng, seconds=48):
    """Wind blowing over the cave mouths and shafts far above: soft gusts that swell and whistle."""
    n = seconds * SR
    base = filt(periodic_noise(n, rng, pink), lowpass(380, 2)) * slow_env(n, rng, 7, 0.7)
    mid = filt(periodic_noise(n, rng, pink), bandpass(750, 1.6)) * slow_env(n, rng, 5, 0.9) ** 2
    hiss = filt(periodic_noise(n, rng, pink), bandpass(1700, 2.5)) * slow_env(n, rng, 4, 0.95) ** 3
    whistle = filt(periodic_noise(n, rng, pink), bandpass(1150, 12)) * slow_env(n, rng, 6, 1.0) ** 4
    x = 1.0 * base + 0.55 * mid + 0.22 * hiss + 0.18 * whistle
    return normalize_rms(x, -22)


def gardens_drips(rng, seconds=40):
    """A big warm cave: a low hum of air and, every second or few, a drip echoing off far walls."""
    n = seconds * SR
    room = filt(periodic_noise(n, rng, brown), lowpass(160, 2)) * slow_env(n, rng, 9, 0.5) * 0.05
    drips = np.zeros(n)
    t = 0.3
    while t < seconds:
        d = echo_drip(rng, rng.uniform(0.85, 1.25)) * rng.uniform(0.25, 0.8)
        add_wrapped(drips, d, int(t * SR))
        t += rng.exponential(1.6) + 0.4
    return normalize_rms(room + drips * 0.6, -26)


def bubble(rng):
    """One bubble rising off a hot pool's bed: a ringing pop whose pitch rises as it goes."""
    r = rng.uniform(0.6, 3.5)  # radius in mm
    f0 = 3260 / r
    d = 0.006 + 0.004 * r
    n = int(d * 6 * SR)
    t = np.arange(n) / SR
    f = f0 * (1 + rng.uniform(0.1, 0.4) * t / (d * 6))
    return tone(f, env_ad(n, 0.0005, d)) * (0.4 + 0.3 * r / 3.5)


def springs_bubbling(rng, seconds=32):
    """Hot pools: bubbles in bursts, a low simmer, and the hiss of steam coming and going."""
    n = seconds * SR
    out = np.zeros(n)
    simmer_env = slow_env(n, rng, 3, 0.8)
    t = 0.0
    while t < seconds:
        burst = rng.random() < 0.15
        for _ in range(rng.integers(6, 18) if burst else 1):
            at = int((t + (rng.uniform(0, 0.35) if burst else 0)) * SR) % n
            add_wrapped(out, bubble(rng) * simmer_env[at] * rng.uniform(0.3, 1.0), at)
        t += rng.exponential(0.06)
    simmer = filt(periodic_noise(n, rng, brown), lowpass(220, 2)) * simmer_env * 0.25
    hiss = filt(periodic_noise(n, rng, lambda f: np.ones_like(f)), bandpass(5200, 1.2)) * slow_env(n, rng, 6, 1.0) ** 3 * 0.12
    x = out * 0.5 + simmer + hiss
    x = x + convolve_wrapped(x, reverb_ir(1.6, rng, 0.5, lp=3500)) * 0.25
    return normalize_rms(x, -24)


def blue_roar(rng, seconds=48):
    """A waterfall far below in the dark: a deep, steady roar that swells a little now and then."""
    n = seconds * SR
    roar = filt(periodic_noise(n, rng, pink), lowpass(520, 2)) * slow_env(n, rng, 10, 0.35)
    body = filt(periodic_noise(n, rng, brown), lowpass(140, 2)) * slow_env(n, rng, 13, 0.3) * 0.6
    spray = filt(periodic_noise(n, rng, pink), bandpass(1400, 1.0)) * slow_env(n, rng, 8, 0.6) * 0.08
    x = roar + body + spray
    x = x + convolve_wrapped(x, reverb_ir(2.5, rng, 0.9, lp=1500)) * 0.4
    return normalize_rms(x, -22)


def basalt_rumble(rng, seconds=48):
    """Deep rock under strain: a low rumble that rolls and swells, with the odd distant crack."""
    n = seconds * SR
    low = filt(periodic_noise(n, rng, brown), lowpass(110, 3)) * slow_env(n, rng, 6, 0.75)
    sub = filt(periodic_noise(n, rng, brown), bandpass(45, 2.0)) * slow_env(n, rng, 11, 0.6) * 0.8
    cracks = np.zeros(n)
    t = rng.uniform(1, 5)
    while t < seconds:
        m = int(rng.uniform(0.05, 0.3) * SR)
        c = rng.standard_normal(m) * np.exp(-np.arange(m) / (0.03 * SR))
        add_wrapped(cracks, c * rng.uniform(0.1, 0.35), int(t * SR))
        t += rng.uniform(4, 11)
    cracks = filt(cracks, lowpass(900, 2))
    x = low + sub + cracks
    x = x + convolve_wrapped(x, reverb_ir(2.0, rng, 0.8, lp=600)) * 0.5
    return normalize_rms(x, -20)


def rumble(rng, seconds=4.5):
    """A heavier roll of rumbling, as if rock shifted somewhere far off."""
    n = int(seconds * SR)
    t = np.arange(n) / SR
    x = filt(rng.standard_normal(n), lowpass(90, 3))
    envl = np.minimum(1, t / 0.6) * np.exp(-np.maximum(0, t - 0.6) / 1.2)
    x = x * envl * (1 + 0.4 * np.sin(2 * np.pi * 3.1 * t + rng.uniform(0, 6)))
    return fade_edges(normalize_peak(x, -2.0), 0.05)


# ----------------------------------------------------------------------------------------------- splashes (0.31.2)
# Taran (1 Dec 2026): "It's a single chirp with a randomized pitch." and "The subtitles say water drips." The drip above
# is a pure tone rising by half again in its first hundredth of a second and ringing on for a tenth, at one of four
# pitches picked at random, and its files were 25 dB louder than vanilla's drips: a bird's chirp. Then "Actually can you
# redo the Blue Reaches drips?" and "And can you redo the Upper Caves drips too?": both are made again from a splash
# with no pure tone in it, built the way vanilla's recorded drips sound: the slap of the impact, a short wet spray, the
# dull plop of the water closing, two to four droplets falling back and only a faint low ring under it all. From their
# own seed, after the rest, so every sound above stays as it was.

def aweight(f):
    f2 = f * f
    ra = (12194 ** 2 * f2 ** 2) / ((f2 + 20.6 ** 2) * np.sqrt((f2 + 107.7 ** 2) * (f2 + 737.9 ** 2)) * (f2 + 12194 ** 2))
    return ra * 10 ** (2.0 / 20)


def short_db(x, win=0.1):
    """A one-shot's loudness: the A-weighted level of its loudest {win} seconds (as synth_layer_sounds.py has it)."""
    xa = filt(x, aweight)
    n = min(int(win * SR), len(xa))
    c = np.cumsum(np.concatenate([[0.0], xa ** 2]))
    return 10 * np.log10(np.max(c[n:] - c[:-n]) / n + 1e-24)


def level_short(x, db, peak_db=-1.0):
    """Scales a one-shot so its loudest tenth of a second sits at db dB(A), never past peak_db."""
    y = x * 10 ** ((db - short_db(x)) / 20)
    pk = np.max(np.abs(y))
    lim = 10 ** (peak_db / 20)
    return y * (lim / pk) if pk > lim else y


def unit(x):
    return x / (np.max(np.abs(x)) + 1e-12)


def filt_lin(x, shape, k=4096):
    """filt for a one-shot that starts at its first sample: padded at both ends, so the zero-phase filter's lead-in
    before the onset falls in the front pad and is dropped, instead of wrapping round to the end. Padded at the end
    only, as 0.31.2's cave_drip had it, that lead-in came back as a tick half a second after every upper caves splash."""
    return filt(np.pad(x, (k, k)), shape)[k:]


def burst(rng, seconds, tau, shape, pad=8192):
    """Noise {seconds} long dying away with time constant {tau}, through the magnitude response {shape} (padded, so the
    circular filter's ring cannot wrap round onto its start)."""
    k = max(8, int(seconds * SR))
    x = np.zeros(k + pad)
    x[:k] = rng.standard_normal(k) * np.exp(-np.arange(k) / (tau * SR))
    return filt(x, shape)[:k + pad // 4]


def plop(f0, glide, tau, seconds=0.08):
    """A heavily damped low resonance sinking by {glide} of its pitch: the water closing over the drop. Gone within a
    few cycles, so it is heard as a dull knock, not a note."""
    n = int(seconds * SR)
    t = np.arange(n) / SR
    f = f0 * (1 - glide * (1 - np.exp(-t / 0.01)))
    a = np.minimum(1, t / 0.0006) * np.exp(-t / tau)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * a


def ring(f0, rise, tau, seconds=0.06):
    """The faint low ring of the little bubble a drop pulls under, rising as it comes back up: short, low and kept well
    under the splash. Alone, long and high, as the old drip had it, a rising ring is a bird's chirp."""
    n = int(seconds * SR)
    t = np.arange(n) / SR
    f = f0 * (1 + rise * (1 - np.exp(-t / 0.004)))
    a = np.minimum(1, t / 0.0005) * np.exp(-t / tau)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * a


def splash(rng):
    """One drop landing in still water, dry, as (body, ring): the slap of the impact, a short spray of noise after it,
    the dull plop of the water closing over it and two to four droplets falling back; and apart from them the faint
    low ring, so a cave's tail can be given the body alone and no tone hangs in it."""
    n = int(0.4 * SR)
    body = np.zeros(n)
    fc = rng.uniform(1800, 3000)
    add_clipped(body, unit(burst(rng, 0.01, rng.uniform(0.0005, 0.0009),
                                 lambda f: bandpass(fc, 0.5)(f) * lowpass(9000, 2)(f))), 0)
    fs = rng.uniform(1200, 2200)
    add_clipped(body, unit(burst(rng, 0.04, rng.uniform(0.003, 0.006), lambda f: bandpass(fs, 0.6)(f))) * rng.uniform(0.2, 0.3),
                int(0.001 * SR))
    add_clipped(body, plop(rng.uniform(200, 320), rng.uniform(0.15, 0.3), rng.uniform(0.0035, 0.0055)) * rng.uniform(0.2, 0.3),
                int(rng.uniform(0.001, 0.003) * SR))
    rg = np.zeros(n)
    add_clipped(rg, ring(rng.uniform(600, 950), rng.uniform(0.3, 0.5), rng.uniform(0.005, 0.008)) * rng.uniform(0.1, 0.22),
                int(rng.uniform(0.001, 0.002) * SR))
    t = rng.uniform(0.035, 0.06)
    for k in range(int(rng.integers(2, 5))):
        fd = rng.uniform(2200, 4500)
        d = unit(burst(rng, 0.006, rng.uniform(0.0003, 0.0007), lambda f: bandpass(fd, 0.7)(f)))
        add_clipped(body, d * rng.uniform(0.07, 0.18) * 0.75 ** k, int(t * SR))
        t += rng.uniform(0.02, 0.06)
    return body, rg


LEAD = 0.004   # a moment's silence before the impact, so the fade in never touches it


def cave_drip(rng, db=-24.0):
    """A drip somewhere in an upper cave, a few blocks off: the splash, dulled a little by the distance, two or three
    early reflections off the near rock and a short tail. No big echoes: those are the Blue Reaches'."""
    body, rg = splash(rng)
    dull = lowpass(rng.uniform(5500, 7500), 1)
    body = filt_lin(body, dull)
    rg = filt_lin(rg, dull)
    n = int(1.3 * SR)
    direct, dry = np.zeros(n), np.zeros(n)
    at = int(LEAD * SR)
    add_clipped(direct, body, at)
    add_clipped(dry, rg, at)
    t = 0.0
    for k in range(3):
        t += rng.uniform(0.006, 0.018)
        g = 0.35 * 0.7 ** k
        ref = lowpass(4000 - 900 * k, 1)
        add_clipped(direct, filt_lin(body, ref)[:len(body)] * g, at + int(t * SR))
        add_clipped(dry, filt_lin(rg, ref)[:len(rg)] * g, at + int(t * SR))
    tail = convolve(direct, reverb_ir(1.2, rng, 0.28, lp=3200))[:n] * 0.32
    return fade_edges(level_short(direct + dry + tail, db), 0.002)


def echo_splash(rng, db=-21.0):
    """A drop in a big cave: the splash, two or three slap-back echoes off far walls and a long dark tail, as the old
    echo_drip had them, under a splash instead of a ringing tone."""
    body, rg = splash(rng)
    n = int(3.6 * SR)
    wet, dry = np.zeros(n), np.zeros(n)
    at = int(LEAD * SR)
    add_clipped(wet, body, at)
    add_clipped(dry, rg, at)
    t = 0
    for k in range(3):
        t += rng.uniform(0.22, 0.45)
        far = lowpass(2500 - 600 * k, 1)
        g = 0.42 * 0.6 ** k
        add_clipped(wet, filt(np.pad(body, (0, 2048)), far)[:len(body)] * g, at + int(t * SR))
        add_clipped(dry, filt(np.pad(rg, (0, 2048)), far)[:len(rg)] * g, at + int(t * SR))
    tail = convolve(wet, reverb_ir(3.0, rng, 0.9, lp=2200))[:n] * 0.5
    return fade_edges(level_short(wet + dry + tail, db), 0.003)


# Then Taran: "Can you make two more options for each of those two layers please?" Each layer got two more, previewed
# over its own background and put on cards: for the upper caves a soft plop and a short trickle, for the Blue Reaches a
# deep plunk in a vast hall and an echo rolling between far walls. Until Taran picks, the recommended ones are built:
# the soft plop up top (the gentlest, least like a bird) and the Blue Reaches keep their splash. The others' makers are
# kept with the previews (project files, drips-options/options.py) to build if picked.

def plop_drop(rng):
    """A drop into a small, deep puddle close by: a soft tup, the round knock of the water closing over it, a breath of
    low noise under it and one or two tiny droplets. Lower and rounder than the splash, hardly any spray; the knock is
    gone within a few cycles, so it is heard as a plop, not a note."""
    n = int(0.3 * SR)
    body = np.zeros(n)
    fc = rng.uniform(900, 1400)
    add_clipped(body, unit(burst(rng, 0.012, rng.uniform(0.0008, 0.0014),
                                 lambda f: bandpass(fc, 0.6)(f) * lowpass(4000, 2)(f))) * 0.8, 0)
    add_clipped(body, plop(rng.uniform(140, 210), rng.uniform(0.2, 0.35), rng.uniform(0.0045, 0.0065), seconds=0.1)
                * rng.uniform(0.55, 0.75), int(rng.uniform(0.0015, 0.003) * SR))
    add_clipped(body, unit(burst(rng, 0.03, rng.uniform(0.004, 0.006), lowpass(600, 2))) * rng.uniform(0.25, 0.35),
                int(0.001 * SR))
    t = rng.uniform(0.05, 0.08)
    for k in range(int(rng.integers(1, 3))):
        fd = rng.uniform(1500, 2800)
        d = unit(burst(rng, 0.005, rng.uniform(0.0004, 0.0008), bandpass(fd, 0.7)))
        add_clipped(body, d * rng.uniform(0.05, 0.1) * 0.7 ** k, int(t * SR))
        t += rng.uniform(0.03, 0.07)
    return body


def cave_plop(rng, db=-24.0):
    """The soft plop a few blocks off in an upper cave: dulled a little, two close reflections and a short, dark tail."""
    body = filt_lin(plop_drop(rng), lowpass(rng.uniform(4500, 6000), 1))
    n = int(1.0 * SR)
    direct = np.zeros(n)
    at = int(LEAD * SR)
    add_clipped(direct, body, at)
    t = 0.0
    for k in range(2):
        t += rng.uniform(0.004, 0.010)
        add_clipped(direct, filt_lin(body, lowpass(3000 - 800 * k, 1))[:len(body)] * 0.3 * 0.65 ** k, at + int(t * SR))
    tail = convolve(direct, reverb_ir(0.8, rng, 0.16, lp=2500))[:n] * 0.22
    return fade_edges(level_short(direct + tail, db), 0.002)


# Made but no longer saved since 0.20.9, when each layer got its own ambience (synth_layer_sounds.py): the upper caves'
# wind and birds (now crickets), the Deep Gardens' drips and hot springs (now a hush) and the old basalt rumble (almost
# all below 20 Hz, so never heard); since 0.31.2 the ringing drips, the upper caves' and the Blue Reaches' echoing
# ones (now splashes, made at the end); since 0.31.9 the upper caves' splashes (then the soft plop); and since 0.38.3
# the soft plop too (Taran: "get rid of the drip sounds in the upper caves": their biomes play no drips). Still made,
# so the random numbers the kept sounds draw stay the same.
RETIRED = {"upper_wind", "bird1", "bird2", "bird3", "bird4", "gardens_drips", "springs_bubbling", "basalt_rumble",
           "drip1", "drip2", "drip3", "drip4", "echo_drip1", "echo_drip2", "echo_drip3", "echo_drip4",
           "drip_splash1", "drip_splash2", "drip_splash3", "drip_splash4", "drip_plop1", "drip_plop2", "drip_plop3", "drip_plop4"}


def keep(name, x, quality=4):
    if name not in RETIRED:
        save(name, x, quality)


def main():
    rng = np.random.default_rng(20261028)
    keep("upper_wind", upper_wind(rng), 3)
    for k in range(1, 5):
        keep(f"bird{k}", bird(rng, k))
    for k in range(1, 5):
        keep(f"drip{k}", fade_edges(normalize_peak(np.concatenate([drip(rng), np.zeros(int(0.1 * SR))]), -3.0), 0.003))
    for k in range(1, 5):
        keep(f"echo_drip{k}", echo_drip(rng))
    keep("gardens_drips", gardens_drips(rng), 3)
    keep("springs_bubbling", springs_bubbling(rng), 3)
    keep("blue_roar", blue_roar(rng), 3)
    keep("basalt_rumble", basalt_rumble(rng), 3)
    for k in range(1, 3):
        keep(f"rumble{k}", rumble(rng))
    # 0.31.2: the drips again, as splashes, from a seed of their own
    srng = np.random.default_rng(20261201)
    for k in range(1, 5):
        keep(f"drip_splash{k}", cave_drip(srng))
    for k in range(1, 5):
        save(f"echo_splash{k}", echo_splash(srng))
    # 0.31.9: the upper caves' drips as a soft plop, from a seed of its own (retired in 0.38.3)
    prng = np.random.default_rng(20261202)
    for k in range(1, 5):
        keep(f"drip_plop{k}", cave_plop(prng))


if __name__ == "__main__":
    main()
