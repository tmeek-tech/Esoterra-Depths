"""16-pixel tiles for the live margins of springs and the mouths of steam vents."""
import math
import random

from plants import blank, hexc, register

PAINTERS = {}


def mat(shades, seed):
    # Fold the streaks back into the next block. Groups of short ridges carry the light.
    r = random.Random(seed)
    colours = [hexc(c) for c in shades]
    tile = blank()
    pixels = tile.load()
    for y in range(16):
        for x in range(16):
            u, v = math.pi * x / 8, math.pi * y / 8
            k = math.sin(2 * v + 2 * math.cos(u)) + 0.5 * math.sin(5 * v + 3 * u)
            k += 0.65 * math.sin(2 * u - v) + r.uniform(-1.2, 1.2)
            pixels[x, y] = colours[max(0, min(len(colours) - 1, int(3.2 + k)))]
    return tile


def stone():
    return mat(["373843", "434450", "50535E", "5D6068", "676D76", "7A7C83"], 128)


def vent():
    tile = stone()
    pixels = tile.load()
    # A broken sinter lip, two little fumaroles and a fissure trailing off to the west.
    r = random.Random(875)
    for y in range(16):
        for x in range(16):
            d = min(math.hypot(x - 7, 1.24 * (y - 8)), math.hypot(x - 11, y - 5) + 1.42,
                    math.hypot(x - 12, y - 11) + 2.1) + r.uniform(-0.55, 0.55)
            if d < 5.1:
                pixels[x, y] = hexc(["1B1C25", "262430", "372E35", "938577", "C1B59F", "857D7A"][int(d + 0.3)])
    for x, y in enumerate([5, 6, 6, 7, 7, 8]):
        pixels[x, y] = hexc("31313B")
    return tile


register(PAINTERS, "steam_vent", vent)
register(PAINTERS, "steam_vent_side", stone)
register(PAINTERS, "golden_spring_mat", lambda: mat(["B27C2A", "CB9126", "DFA430", "EEB93E", "F5CC53", "FFDF79"], 39))
register(PAINTERS, "amber_spring_mat", lambda: mat(["97442B", "B75227", "CD6127", "DD722B", "EB8B38", "F6AC4B"], 78))
