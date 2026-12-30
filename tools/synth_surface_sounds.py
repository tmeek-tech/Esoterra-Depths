#!/usr/bin/env python3
"""Makes the soft sounds of the lands on the surface (0.49.2) from scratch, with the other synth scripts' building blocks.

Taran (30 Dec 2026): "Can you add subtle atmospheric sounds to overworld biomes?"

Beds, stereo loops of 40 to 60 seconds that client.LandSounds mixes by what lies round the player:
- breeze: air over open land, and grass stirring in it when it freshens
- leaves: wind in broad leaves; pines: the deeper sigh of wind in needles
- heights: wind over bare high ground
- dry: the slow warm air of the deserts and the red rock
- crickets: a far chorus under the open sky on warm nights (the caves' chorus, Taran's pick there, without the cave)
- jungle: the jungle's insects, and now and then something that knocks
- frogs: frogs murmuring far off over the swamps, a few of them nearer, grunting
- surf: the sea on a shore a little way off
Single sounds, mono, so that the game sets each where it happens:
- wave1-5: a wave running up the shore; lap1-8: still water lapping at a bank
- creak1-5: old wood creaking in the wind; call1-3: something booming far off over the swamp at night
- snow1-4: snow sliding off a branch; cricket1-4: a cricket in the grass near the player

How the wind is made. Real wind has no tone: it is noise whose colour moves with its strength. The colours here (dB in each
octave, still air and a gust) are set by measurements of public domain field recordings, which are not in the mod: woods
in wind lie in a hump between 500 Hz and 2 kHz, about 10 dB down at 4 kHz, and a gust pushes the top of that hump up an
octave; wind over a summit lies under 500 Hz; the sides of a recording have nothing in common over 400 Hz. Each bed is
several patches of trees or ground, each with a side and a gust that reaches it a little after the last, so the wind
is heard to cross. Nothing whistles, and nothing hisses: that is what Taran took out of the caves (0.28.1, 0.38.3).
The frogs are after recordings too: a far chorus is a murmur of short notes around 500 Hz.

Every loop is seamless, high-passed before it is levelled, and made from a seed of its own, so one can be redone and
leave the others as they are: python3 tools/synth_surface_sounds.py [name ...] [--previews DIR]
Needs numpy and ffmpeg with libvorbis. Writes src/main/resources/assets/esoterra_depths/sounds/land/*.ogg.
"""
import os, subprocess, sys
import numpy as np

from synth_sounds import SR, ROOT, add_clipped, bandpass, lowpass, tone
from synth_layer_sounds import (cave_ir, conv, fade, far, field_chirp, field_singers, filt, hp, level_to, loudness_db, place, save_mp3, save_ogg,
                                short_db, syllable, tree_chirp)

LAND = os.path.join(ROOT, "src/main/resources/assets/esoterra_depths/sounds/land")
HOP = 1024
FRAMES = N = 0                # how long the loop being made is, in hops and in samples (loop_of)
OCTAVES = np.array([63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000.0])


def loop_of(seconds):
    """Sets the length of the loop about to be made: whole hops, so that its end meets its beginning."""
    global FRAMES, N
    FRAMES = 4 * round(seconds * SR / HOP / 4)
    N = FRAMES * HOP


def save_bed(name, x, half):
    """Writes a loop. OGG at a low rate folds the two sides of a noise into one over 1.5 kHz, which would pull the leaves in
    from all round into the middle of the head: those are written at the full sample rate, where it does not. The rest
    (low winds, and voices that each have a side) go at half of it, in a file half the size, halved in one whole turn of
    the loop so that its ends still meet."""
    n = x.shape[-1]
    y = x
    if half:
        keep = n // 4 + 1
        soft = lowpass(9800, 12)(np.maximum(np.fft.rfftfreq(n, 1 / SR)[:keep], 1))
        y = np.fft.irfft(np.fft.rfft(x, axis=-1)[..., :keep] * soft, n // 2) / 2
    os.makedirs(LAND, exist_ok=True)
    out = os.path.join(LAND, name + ".ogg")
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(SR // 2 if half else SR), "-ac", "2", "-i", "-",
                    "-c:a", "libvorbis", "-q:a", "3", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", out],
                   input=(np.clip(y.T, -1, 1) * 32767).astype("<i2").tobytes(), check=True)
    print(f"{name}.ogg  {n / SR:.1f} s  stereo  {loudness_db(x):.1f} dB(A)  {os.path.getsize(out) // 1000} KB")


# ----------------------------------------------------------------------------------------------- moving air

def moving_noise(rng, levels, wrap=True):
    """Noise whose colour moves: levels is dB in each of OCTAVES for every hop (frames x 9). Wraps round for a loop."""
    frames = levels.shape[0]
    n, win = frames * HOP, 4 * HOP
    w = np.sin(np.pi * (np.arange(win) + 0.5) / win)
    x = rng.standard_normal(n if wrap else n + win)
    f = np.fft.rfftfreq(win, 1 / SR)
    at = np.interp(np.log2(np.maximum(f, 20)), np.log2(OCTAVES), np.arange(len(OCTAVES)))
    lo = np.minimum(at.astype(int), len(OCTAVES) - 2)
    part = at - lo
    slope = np.clip(np.log2(63 / np.maximum(f, 5)), 0, 4) * -9     # falling away under the lowest octave
    out = np.zeros(n + win)
    for a in range(0, frames, 256):
        k = np.arange(a, min(frames, a + 256))
        idx = k[:, None] * HOP + np.arange(win)
        X = np.fft.rfft(x[idx % n if wrap else idx] * w, axis=1)
        db = levels[k][:, lo] * (1 - part) + levels[k][:, lo + 1] * part + slope
        y = np.fft.irfft(X * 10 ** (db / 20) / np.sqrt(np.maximum(f, 20)), win, axis=1) * w * 0.5
        for j, start in enumerate(k * HOP):
            out[start:start + win] += y[j]
    if wrap:
        out[:win] += out[n:n + win]
    return out[:n]


def track(rng, period_s):
    """A slow wandering value for every hop, 0 to 1 and wrapping round, on a time scale of period_s."""
    f = np.fft.rfftfreq(FRAMES, HOP / SR)
    x = np.fft.irfft(1 / (1 + (f * period_s) ** 4) * (f > 0) * np.exp(2j * np.pi * rng.uniform(size=len(f))), FRAMES)
    x = x / (np.std(x) + 1e-12)
    return 0.5 * (1 + np.tanh(0.75 * x))


def wind(rng, calm, gust, swing, period, patches=6, lag=2.5, own=0.4, low_shared=0.6, shape=1.25, stir=None):
    """
    A bed of wind: patches of ground across the listener, each blowing between two colours (dB in each octave), calm and
    gust, the calm swing dB softer. A gust comes to each patch lag seconds after it reached the far side, from the left
    or the right by turns; own is each patch's share of gusts of its own. The lows of the two sides have low_shared in
    common, as open air does, and the rest nothing. stir (ticks a second, from Hz, to Hz, dull over Hz, dB under the
    wind): leaves or blades touching in the gusts.
    """
    calm, gust = np.array(calm, float), np.array(gust, float)
    common = track(rng, period)
    out = np.zeros((2, N))
    stirred = np.zeros((2, N))
    for p in np.linspace(-1, 1, patches):
        # the gusts cross one way, then slowly the other: a lag that swings through nought twice a minute
        shift = p * lag / 2 * SR / HOP * np.sin(4 * np.pi * np.arange(FRAMES) / FRAMES + 0.7)
        at = (np.arange(FRAMES) - shift) % FRAMES
        here = np.interp(at, np.arange(FRAMES + 1), np.append(common, common[0]))
        v = np.clip((1 - own) * here + own * track(rng, period * rng.uniform(0.45, 0.8)), 0, 1) ** shape
        levels = calm + (gust - calm) * v[:, None] - swing * (1 - v[:, None])
        th = (p + 1) * np.pi / 4
        sides = [moving_noise(rng, levels) for _ in range(2)]
        both = filt(moving_noise(rng, levels), lowpass(320, 2)) if low_shared else 0
        for c, g in enumerate((np.cos(th), np.sin(th))):
            low = filt(sides[c], lowpass(320, 2))
            out[c] += g * (sides[c] - low + np.sqrt(1 - low_shared) * low + np.sqrt(low_shared) * both)
        if stir:
            stirred += place(rustle(rng, v, *stir[:4]), p, wrap=True)
    return out + under(stirred, out, stir[4]) if stir else out


def rustle(rng, v, density, lo, hi, dull):
    """Leaves and blades touching: a scatter of soft ticks, each a hundredth of a second or two of noise between lo and
    hi Hz, thick and strong where the wind v blows and next to nothing where it falls, so none is heard alone."""
    blown = np.repeat(v ** 2, HOP)
    spectrum = np.zeros(N // 2 + 1, complex)
    f = np.maximum(np.fft.rfftfreq(N, 1 / SR), 1e-3)
    for _ in range(8):
        train = (rng.random(N) < blown * density / SR / 8) * rng.lognormal(0, 0.4, N) * blown
        m = int(rng.uniform(0.010, 0.030) * SR)
        kernel = np.zeros(N)
        kernel[:m] = rng.standard_normal(m) * np.sin(np.pi * np.arange(m) / m) ** 1.5
        spectrum += np.fft.rfft(train) * np.fft.rfft(kernel) * bandpass(np.exp(rng.uniform(np.log(lo), np.log(hi))), 1.6)(f)
    return np.fft.irfft(spectrum * lowpass(dull, 1)(f), N)


def under(x, bed, db):
    """x at db under the bed, by how loud each sounds."""
    return x * 10 ** ((loudness_db(bed) + db - loudness_db(x)) / 20)


# ----------------------------------------------------------------------------------------------- the beds

def breeze(rng):
    """Open land: soft low air, and a swish of grass in the gusts."""
    x = wind(rng, calm=(-14, -5, 0, -3, -9, -18, -28, -38, -52), gust=(-11, -3, 0, -1, -4, -9, -16, -26, -40), swing=8, period=11,
             stir=(2600, 1700, 3800, 4200, -13))
    return level_to(hp(x, 55), -32)


def leaves(rng):
    """Broad leaves: brighter and livelier than the pines, with a patter in the gusts."""
    x = wind(rng, calm=(-22, -17, -9, -2, 0, -8, -20, -33, -48), gust=(-18, -13, -7, -2, 0, -3, -9, -18, -31), swing=9, period=8, own=0.45,
             stir=(4200, 1400, 4200, 5000, -11))
    return level_to(hp(x, 70), -32)


def pines(rng):
    """Needles: a round sough that rises and sinks slowly, its top edge climbing with the gust."""
    x = wind(rng, calm=(-22, -19, -13, -4, 0, -9, -24, -40, -58), gust=(-18, -14, -9, -3, 0, -2, -10, -20, -36), swing=10, period=13, lag=3.5, own=0.3)
    return level_to(hp(x, 70), -32)


def heights(rng):
    """Bare high ground: broad low wind that leans and buffets."""
    x = wind(rng, calm=(-9, -2, 0, -6, -15, -26, -38, -50, -64), gust=(-6, 0, 0, -3, -9, -17, -27, -38, -52), swing=8, period=10, own=0.35)
    # it flutters a little about the ears, more the harder it blows
    flutter = np.fft.irfft(np.fft.rfft(rng.standard_normal(N)) * bandpass(3.0, 0.8)(np.maximum(np.fft.rfftfreq(N, 1 / SR), 1e-3)), N)
    x = x * (1 + 0.13 * np.clip(flutter / np.std(flutter), -2.5, 2.5))
    return level_to(hp(x, 45), -34)


def dry(rng):
    """Deserts: long slow breaths of warm air with stillness between, a little of the sand's dry whisper at their height."""
    x = wind(rng, calm=(-10, -2, 0, -6, -15, -27, -40, -54, -68), gust=(-7, -1, 0, -3, -8, -13, -19, -29, -44), swing=13, period=17, own=0.3, shape=1.6)
    return level_to(hp(x, 50), -34)


def open_air(rng, seconds=1.4, rt60=1.0, dark=1.8):
    """What comes back to the ear outdoors from trees and water far round: short, thin and dark."""
    return cave_ir(rng, seconds, rt60, predelay=0.03, early=3, early_gain=0.25, dark=dark)


def chorus(rng, crowds, each, f_lo, f_hi, period, spread):
    """Tree crickets chirping in crowds, each crowd in step with itself as they do. The crowds keep their own time, and one
    singer is heard up to spread seconds after another, as far as it stands behind it, so that the chorus breathes and
    never beats. Yields (what is heard of one singer, from which side)."""
    seconds = N / SR
    for _ in range(crowds):
        beats = round(seconds / (period * rng.uniform(0.9, 1.12)))
        for _ in range(each):
            f0, behind = rng.uniform(f_lo, f_hi), rng.uniform(0, spread)
            calls = [tree_chirp(rng, f0, int(rng.integers(6, 10)), rng.uniform(52, 62)) for _ in range(6)]
            # it sings for a while, rests for a while: up and down with a slow wander of its own
            size = np.clip(track(rng, rng.uniform(7, 12)) * 1.7 - 0.45, 0, 1) * rng.uniform(0.4, 1.0)
            one = np.zeros(N)
            for b in range(beats):
                at = int((b * seconds / beats + behind + 0.006 * rng.standard_normal()) * SR) % N
                g = size[at // HOP]
                if g > 0.01:
                    c = calls[int(rng.integers(6))]
                    one[(at + np.arange(len(c))) % N] += c * g * (1 + 0.08 * rng.standard_normal())
            yield far(one, rng.uniform(2400, 3400)), rng.uniform(-0.95, 0.95)


def heard(voices, ir, near=0.45, round_about=0.8, hz=300):
    """Voices far off in the open: a little of each from its own side, and the rest from the trees round about."""
    x = np.zeros((2, N))
    for one, pan in voices:
        x += near * place(one, pan, wrap=True) + round_about * conv(one, ir, True)
    return hp(x, hz, 2)


def crickets(rng):
    """A warm night: a far chorus of tree crickets under the open sky, as soft as the caves' (Taran's pick there), a few
    field crickets farther off still, and the night air."""
    ir = open_air(rng, 1.8, 1.4)
    x = heard(chorus(rng, 3, 6, 2400, 3050, 0.78, 0.34), ir)
    x += under(heard(trills(rng, 3, 2300, 2800), ir), x, -9)
    x += under(heard(((one, pan) for one, pan, _ in field_singers(rng, N, [(4080, 0.88, -0.75, 1.0, 0.9), (4310, 0.74, 0.8, 0.8, 1.0),
                                                                              (3940, 1.02, 0.2, 0.7, 1.0)])), ir, 0.2, 1.0), x, -15)
    air = wind(rng, calm=(-14, -4, 0, -4, -11, -20, -32, -44, -58), gust=(-13, -3, 0, -3, -9, -17, -28, -40, -54), swing=3, period=15, patches=4)
    return level_to(hp(x + under(air, x, -16), 55), -34)


def jungle(rng):
    """The jungle's insects: a soft shimmer of many trills that swells here and sinks there, crowds chirping slowly under
    it, and now and then something that knocks."""
    ir = open_air(rng, 1.8, 1.4, 1.6)
    x = heard(trills(rng, 16, 3100, 5200), ir)
    x += under(heard(chorus(rng, 3, 4, 2300, 3100, 0.62, 0.3), ir), x, 1)
    knocks = []
    for v in range(4):
        one, f = np.zeros(N), rng.uniform(520, 900)
        t = rng.uniform(0, 12)
        while t < N / SR - 1:
            for j in range(int(rng.integers(1, 4))):
                add_clipped(one, knock(rng, f) * rng.uniform(0.5, 1.0), int((t + j * rng.uniform(0.2, 0.24)) * SR))
            t += rng.uniform(6, 17)
        knocks.append((far(one, 2200), rng.uniform(-0.9, 0.9)))
    air = wind(rng, calm=(-14, -4, 0, -4, -11, -20, -32, -44, -58), gust=(-13, -3, 0, -3, -9, -17, -28, -40, -54), swing=3, period=15, patches=4)
    x = x + under(heard(knocks, ir, 0.3, 0.7, 200), x, -15) + under(air, x, -12)
    return level_to(hp(x, 55), -34)


def trills(rng, voices, f_lo, f_hi):
    """Insects trilling for many seconds on end, each swelling and sinking on its own, heard from far off."""
    bus = []
    for _ in range(voices):
        f0, rate = rng.uniform(f_lo, f_hi), rng.uniform(26, 52)
        # one stroke for each beat of the wings, all round the loop, a little uneven
        beats = int(round(rate * N / SR))
        strokes = [syllable(rng, f0 * rng.uniform(0.997, 1.003), 0.62 / rate, glide=0.015, h2=0.03, h3=0.008) for _ in range(12)]
        size = np.repeat(track(rng, rng.uniform(5, 9)) ** 2, HOP)
        one = np.zeros(N)
        for b in range(beats):
            at = int((b + rng.normal(0, 0.03)) * N / beats) % N
            s = strokes[int(rng.integers(12))]
            idx = (at + np.arange(len(s))) % N
            one[idx] += s * size[at] * rng.uniform(0.85, 1.1)
        bus.append((far(one, rng.uniform(2400, 3400)), rng.uniform(-0.95, 0.95)))
    return bus


def knock(rng, f):
    """A short hollow knock on wood: something small that calls at night."""
    t = np.arange(int(0.09 * SR)) / SR
    y = np.sin(2 * np.pi * f * t) * np.exp(-t / 0.0055) + 0.4 * np.sin(2 * np.pi * f * 1.93 * t + 1) * np.exp(-t / 0.003)
    return y * np.minimum(1, t / 0.0015)


def croak(rng, f1, f2, rate, notes, gap, dur, second=0.3):
    """A frog's call: a few short notes, each a run of pulses (rate a second) striking the two hollows of its throat."""
    n = int((notes * gap + dur + 0.2) * SR)
    strikes = np.zeros(n)
    for k in range(notes):
        start = 0.02 + k * gap * (1 + 0.05 * rng.standard_normal())
        beats = max(3, int(round(dur * (1 + 0.12 * rng.standard_normal()) * rate)))
        for j in range(beats):
            u = (j + 0.5) / beats
            at = int((start + j / rate * (1 + 0.015 * rng.standard_normal())) * SR)
            if 0 <= at < n:
                strikes[at] += np.sin(np.pi * u) ** 0.7 * (1 + 0.15 * rng.standard_normal())
    t = np.arange(int(0.05 * SR)) / SR
    throat = np.sin(2 * np.pi * f1 * t) * np.exp(-t * np.pi * f1 / 4.5) + second * np.sin(2 * np.pi * f2 * t) * np.exp(-t * np.pi * f2 / 5.5)
    m = 1 << (n + len(t) - 1).bit_length()
    return np.fft.irfft(np.fft.rfft(strikes, m) * np.fft.rfft(throat * np.minimum(1, t / 0.0006), m), m)[:n]


def frogs(rng):
    """A swamp's frogs far off, a low murmur that thickens and thins, and four of them nearer, grunting in twos and threes."""
    ir = open_air(rng, 1.8, 1.2, 2.0)
    crowded = np.zeros((2, N))
    crowd = track(rng, 9)
    for v in range(13):
        f1, f2 = rng.uniform(440, 640), rng.uniform(1100, 1650)
        rate, every = rng.uniform(48, 72), rng.uniform(0.7, 1.6)
        one = np.zeros(N)
        t = rng.uniform(0, 14)
        while t < N / SR:
            stop = t + rng.uniform(5, 18)
            while t < min(stop, N / SR):
                c = croak(rng, f1, f2, rate, int(rng.integers(1, 4)), rng.uniform(0.2, 0.27), rng.uniform(0.07, 0.12), second=0.7)
                at = int(t * SR)
                idx = (at + np.arange(len(c))) % N
                one[idx] += c * rng.uniform(0.5, 1.0) * (0.35 + 0.65 * crowd[min(FRAMES - 1, at // HOP)])
                t += every * rng.uniform(0.8, 1.3) + 0.2
            t += rng.uniform(3, 12)
        dist = rng.uniform(0.2, 1.0)
        one = far(one, 3000 - 1500 * dist) * (1.25 - 0.75 * dist)
        crowded += (1 - 0.5 * dist) * place(one, rng.uniform(-1, 1), wrap=True) + 0.3 * conv(one, ir, True)
    near = np.zeros((2, N))
    for pan in (-0.8, 0.65, -0.2, 0.95):
        f1, f2, rate = rng.uniform(300, 350), rng.uniform(1250, 1500), rng.uniform(56, 66)
        one = np.zeros(N)
        t = rng.uniform(0, 9)
        while t < N / SR - 2:
            c = croak(rng, f1, f2, rate, int(rng.integers(2, 4)), 0.29, 0.1, second=0.16)
            add_clipped(one, c * rng.uniform(0.6, 1.0), int(t * SR))
            t += rng.uniform(5, 13)
        near += 0.5 * place(far(one, 1700), pan, wrap=True) + 0.5 * conv(far(one, 1400), ir, True)
    x = hp(crowded, 200, 2)
    air = wind(rng, calm=(-14, -4, 0, -4, -11, -20, -32, -44, -58), gust=(-13, -3, 0, -3, -9, -17, -28, -40, -54), swing=3, period=15, patches=4)
    return level_to(hp(x + under(hp(near, 160, 2), x, -7) + under(air, x, -17), 60), -34)


def sea_level(rng, waves, size, spread=4.0):
    """How high the wash of the sea stands, dB for every hop: waves breaking one after another round the loop, each up in a
    second and a half and away over spread seconds."""
    t = np.arange(FRAMES) * HOP / SR
    total = FRAMES * HOP / SR
    amp = np.zeros(FRAMES)
    for k in range(waves):
        at = (k + rng.uniform(-0.28, 0.28)) * total / waves
        u = (t - at + total / 2) % total - total / 2
        up, down = rng.uniform(1.1, 1.9), spread * rng.uniform(0.75, 1.3)
        amp += rng.uniform(0.45, 1.0) * np.where(u < 0, np.exp(-(u / up) ** 2), np.exp(-(np.maximum(u, 0) / down) ** 1.3))
    return np.clip(amp, 0, 1.4) * size


def surf(rng):
    """The sea on a shore a little way off: a steady low wash, and waves falling along it, one here, one there."""
    base = np.array((-13, -5, -1, 0, -3, -10, -20, -32, -48.0))
    bright = np.array((0, 0, 1, 1, 2, 4.5, 8, 11, 13.0))
    x = np.zeros((2, N))
    for pan in (-0.95, -0.35, 0.35, 0.95):
        lift = sea_level(rng, 5, 1.0, 3.4)
        levels = base + lift[:, None] * (13 + bright) - 13
        th = (pan + 1) * np.pi / 4
        both = moving_noise(rng, levels)
        for c, g in enumerate((np.cos(th), np.sin(th))):
            x[c] += g * (0.6 * both + 0.8 * moving_noise(rng, levels))
    return level_to(hp(x, 60), -33)


# ----------------------------------------------------------------------------------------------- single sounds

def puff(rng, seconds, levels_at):
    """A one-shot of moving noise: levels_at(t) gives the dB in each octave for an array of times."""
    frames = int(seconds * SR / HOP) + 1
    return moving_noise(rng, levels_at(np.arange(frames) * HOP / SR), wrap=False)[:int(seconds * SR)]


def one_shot(x, db, a, b, hz=60):
    """High-passed with room at both ends (the filter wraps round), levelled by its loudest tenth of a second, faded."""
    pad = int(0.25 * SR)
    y = hp(np.pad(x, pad), hz, 2)[pad:-pad]
    y = fade(y, a, b)
    y *= 10 ** ((db - short_db(y)) / 20)
    pk = np.max(np.abs(y))
    return y * min(1, 10 ** (-1.5 / 20) / pk)


def wave(rng):
    """A wave running up the shore: a low swell, the break, and the wash thinning out as it runs up and sinks away."""
    rise, run = rng.uniform(0.9, 1.3), rng.uniform(1.5, 2.3)
    total = rise + run * 2.0 + 0.6
    swell = np.array((-9, -3, 0, -3, -9, -18, -30, -44, -60.0))
    broken = np.array((-13, -6, -2, 0, -1, -4, -10, -19, -32.0))
    thin = np.array((-24, -17, -9, -4, -1, 0, -5, -14, -28.0))

    def at(t):
        a = np.clip(t / rise, 0, 1)[:, None] ** 1.5
        b = np.clip((t - rise) / (run * 1.6), 0, 1)[:, None]
        colour = swell + (broken - swell) * a + (thin - broken) * b
        up = -26 * (1 - np.clip(t / rise, 0, 1)) ** 1.6
        down = -30 * np.clip((t - rise) / (run * 2.0 + 0.6), 0, 1) ** 1.15
        return colour + (up + down)[:, None]
    x = puff(rng, total, at)
    # the wash is lumpy, not smooth: it runs up in tongues
    lumps = np.interp(np.arange(len(x)) / SR, np.arange(0, total + 0.2, 0.09), 1 + 0.22 * rng.standard_normal(len(np.arange(0, total + 0.2, 0.09))))
    return one_shot(x * np.clip(lumps, 0.4, 1.7), -26, 0.25, 1.0)


def bubbles(rng, size, rate, lo, hi):
    """Water's own texture: a crowd of tiny bubbles closing, each a dull blip of a few thousandths of a second that keeps its
    pitch, so many at once (rate a second at the height of size) that none is heard as a drop."""
    n = len(size)
    x = np.zeros(n + int(0.06 * SR))
    for at in np.flatnonzero(rng.random(n) < size * rate / SR):
        f = np.exp(rng.uniform(np.log(lo), np.log(hi)))
        t = np.arange(int(0.05 * SR)) / SR
        x[at:at + len(t)] += rng.uniform(0.3, 1.0) * size[at] * np.sin(2 * np.pi * f * t) * np.minimum(1, t / 0.0012) * np.exp(-t * f / 5.5)
    return x[:n]


def lap(rng):
    """Still water lapping at a bank: two or three soft low lobes, one running into the next, one of them the fullest, with
    water's fine bubbling in them and a breath of wash over them. No drops and no ringing: a rising plink was what
    Taran heard as a bird in the caves (0.31.2)."""
    total = rng.uniform(1.4, 2.0)
    n = int(total * SR)
    x, size = np.zeros(n), np.zeros(n)
    lobes = int(rng.integers(2, 4))
    fullest, t = int(rng.integers(lobes)), 0.05
    for k in range(lobes):
        d = rng.uniform(0.3, 0.55)
        m = int(d * SR)
        g = 1.0 if k == fullest else rng.uniform(0.35, 0.65)
        shape = np.sin(np.pi * (np.arange(m) / m) ** 0.7) ** 2 * g
        fc = rng.uniform(210, 380)
        body = filt(rng.standard_normal(m + 4096), lambda f: (bandpass(fc, 1.8)(f) + 0.35 * bandpass(fc * 2.7, 1.6)(f)) * lowpass(1500, 2)(f))[2048:2048 + m]
        add_clipped(x, body / np.std(body) * shape, int(t * SR))
        add_clipped(size, shape, int(t * SR))
        t += d * rng.uniform(0.6, 1.1)
    env = np.interp(np.arange(n) / SR, (0, 0.25 * total, 0.6 * total, total), (0, 1, 0.6, 0))
    wash = filt(np.pad(rng.standard_normal(n), 2048), lambda f: bandpass(1300, 0.9)(f) * lowpass(2600, 2)(f))[2048:-2048]
    water = bubbles(rng, size, 260, 330, 1250)
    return one_shot(x + 0.75 * water / (np.std(water) + 1e-12) * np.std(x) + 0.05 * wash / np.std(wash) * env, -30, 0.05, 0.35)


def creak(rng):
    """Old wood creaking as the wind leans on it: it sticks and slips, faster and then slower, and the trunk answers with
    its own two or three notes. Heard through the trees."""
    total = rng.uniform(1.2, 2.1)
    n = int((total + 1.2) * SR)
    strikes = np.zeros(n)
    for start, length, base in ((0.05, total * rng.uniform(0.55, 0.75), 1.0), (total * rng.uniform(0.8, 0.95), total * 0.3, 0.8)):
        r0, r1 = rng.uniform(17, 24) * base, rng.uniform(34, 50) * base
        t = 0.0
        while t < length:
            u = t / length
            strikes[int((start + t) * SR)] += np.sin(np.pi * u) ** 0.8 * rng.uniform(0.55, 1.0) * (1.0 if base == 1 else 0.5)
            t += 1 / (r0 + (r1 - r0) * np.sin(np.pi * u ** 0.8)) * (1 + 0.12 * rng.standard_normal())
    m = int(0.14 * SR)
    t = np.arange(m) / SR
    trunk = np.zeros(m)
    f1 = rng.uniform(330, 430)
    for ratio, g, dec in ((1.0, 0.7, 0.012), (1.93, 1.0, 0.008), (3.4, 0.8, 0.005), (5.1, 0.4, 0.0035)):
        trunk += g * np.sin(2 * np.pi * f1 * ratio * t + rng.uniform(0, 6)) * np.exp(-t / dec)
    trunk *= np.minimum(1, t / 0.0012)
    size = 1 << (n + m - 1).bit_length()
    dry_wood = np.fft.irfft(np.fft.rfft(strikes, size) * np.fft.rfft(trunk, size), size)[:n]
    ir = cave_ir(rng, 1.4, 1.1, predelay=0.02, stereo=False, dark=2.2)
    x = 0.8 * dry_wood + 0.5 * conv(dry_wood, ir, False)[0][:n]
    return one_shot(filt(np.pad(x, 4096), lowpass(1900, 1))[4096:-4096], -27, 0.02, 0.6, 150)


def call(rng, booms):
    """Something big and hidden booming far off over the water at night, as a bittern does: a breath in, then a low hollow
    note like wind across a bottle, three to five of them, always at the one pitch."""
    gap = 1.9
    n = int((booms * gap + 2.6) * SR)
    x = np.zeros(n)
    for k in range(booms):
        d = 0.62
        t = np.arange(int(d * SR)) / SR
        f = 172 * (1 + 0.045 * np.exp(-t / 0.05) - 0.03 * t / d) * (1 + 0.002 * rng.standard_normal())
        env = np.minimum(1, t / 0.07) ** 1.5 * np.minimum(1, (d - t) / 0.3) ** 1.3
        g = (0.62, 0.9, 1.0, 0.95, 0.8)[k] * (1 + 0.04 * rng.standard_normal())
        add_clipped(x, tone(f, env, ((1, 1.0), (2, 0.16), (3, 0.05))) * g, int((0.45 + k * gap + rng.normal(0, 0.03)) * SR))
        m = int(0.26 * SR)
        breath = filt(rng.standard_normal(m + 4096), bandpass(420, 1.6))[2048:2048 + m]
        add_clipped(x, breath / np.std(breath) * np.sin(np.pi * np.arange(m) / m) ** 2 * 0.035 * g, int((0.45 + k * gap - 0.36) * SR))
    ir = cave_ir(rng, 2.6, 2.2, predelay=0.05, stereo=False, dark=2.5)
    y = 0.45 * x + 0.9 * conv(x, ir, False)[0][:n]
    return one_shot(filt(np.pad(y, 4096), lowpass(900, 1))[4096:-4096], -30, 0.05, 1.0, 60)


def snow(rng):
    """Snow sliding off a branch and landing soft: a short slip, the fall, a muffled flump and a few crumbs after."""
    slip, fall = rng.uniform(0.16, 0.3), rng.uniform(0.25, 0.42)
    total = slip + fall + 0.75
    n = int(total * SR)
    t = np.arange(n) / SR
    noise = lambda shape: (lambda y: y / np.std(y))(filt(np.pad(rng.standard_normal(n), 2048), shape)[2048:-2048])
    hush = noise(lambda f: bandpass(1500, 0.8)(f) * lowpass(3200, 2)(f)) * np.clip(t / slip, 0, 1) ** 2 * np.clip((slip + 0.1 - t) / 0.1, 0, 1)
    u = np.maximum(0, t - slip - fall)
    hit = (t >= slip + fall)
    flump = noise(lambda f: bandpass(210, 0.8)(f) * lowpass(900, 2)(f)) * hit * np.minimum(1, u / 0.012) * np.exp(-u / 0.075)
    crumbs = noise(lambda f: bandpass(900, 0.9)(f) * lowpass(2600, 2)(f)) * hit * np.exp(-u / 0.19) * np.clip(
        np.interp(t, np.arange(0, total + 0.05, 0.022), rng.lognormal(-0.5, 0.8, len(np.arange(0, total + 0.05, 0.022)))), 0, 2.2)
    return one_shot(0.16 * hush + flump + 0.2 * crumbs, -30, 0.02, 0.3)


def cricket(rng, f0, period, chirps, syl):
    """A cricket in the grass near the player: a short bout of slow chirps, dry, as under the open sky."""
    n = int((chirps * period + 0.4) * SR)
    x = np.zeros(n)
    for i in range(chirps):
        g = (0.88 + 0.12 * np.sin(np.pi * (i + 0.5) / chirps)) * (1 + 0.06 * rng.standard_normal())
        add_clipped(x, field_chirp(rng, f0, syl) * g, int((0.05 + i * period + 0.01 * rng.standard_normal()) * SR))
    # off the ground and the stems beside it, a few thousandths of a second later
    for lag, g in ((0.0031, 0.3), (0.0074, -0.18), (0.0127, 0.1)):
        k = int(lag * SR)
        x[k:] += g * x[:-k]
    return one_shot(far(np.pad(x, 2048), 6500)[2048:-2048], -20, 0.005, 0.2, 400)


# ----------------------------------------------------------------------------------------------- main

def takes(make, seed, n, *each):
    """n takes of one sound, from one seed."""
    rng = np.random.default_rng(seed)
    return [make(rng, *(each[k] if each else ())) for k in range(n)]


# name -> (seed, seconds, whether half the sample rate is enough, how to make it)
BEDS = {
    "breeze": (20270101, 40, False, breeze), "leaves": (20270102, 40, False, leaves), "pines": (20270103, 44, False, pines),
    "heights": (20270104, 48, True, heights), "dry": (20270105, 56, True, dry), "crickets": (20270106, 60, True, crickets),
    "jungle": (20270107, 60, True, jungle), "frogs": (20270108, 60, True, frogs), "surf": (20270109, 44, False, surf),
}
# name -> (seed, how to make its takes): name1, name2, ...
SINGLES = {
    "wave": (20270121, lambda s: takes(wave, s, 5)), "lap": (20270122, lambda s: takes(lap, s, 8)),
    "creak": (20270123, lambda s: takes(creak, s, 5)), "call": (20270124, lambda s: takes(call, s, 3, (3,), (4,), (5,))),
    "snow": (20270125, lambda s: takes(snow, s, 4)),
    "cricket": (20270126, lambda s: takes(cricket, s, 4, (3900, 1.0, 5, 3), (4150, 0.9, 6, 3), (3700, 1.15, 4, 4), (4000, 0.95, 5, 4))),
}


def main():
    args = sys.argv[1:]
    previews = None
    if "--previews" in args:
        k = args.index("--previews")
        previews = args[k + 1]
        os.makedirs(previews, exist_ok=True)
        del args[k:k + 2]
    unknown = set(args) - set(BEDS) - set(SINGLES)
    assert not unknown, f"no such sound: {sorted(unknown)}"
    for name, (seed, seconds, half, make) in BEDS.items():
        if args and name not in args: continue
        loop_of(seconds)
        x = make(np.random.default_rng(seed))
        save_bed(name, x, half)
        if previews: save_mp3(os.path.join(previews, name + ".mp3"), fade(x[:, :30 * SR], 1.5, 3))
    for name, (seed, make) in SINGLES.items():
        if args and name not in args: continue
        ones = make(seed)
        for k, x in enumerate(ones, 1):
            save_ogg(f"{name}{k}", x, 4, LAND)
        if previews: save_mp3(os.path.join(previews, name + ".mp3"), np.concatenate([np.pad(x, (0, int(0.8 * SR))) for x in ones]))


if __name__ == "__main__":
    main()
