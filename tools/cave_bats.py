"""Exploration Remix's Cave Bats (0.25.3): the one texture every bat is drawn with. textures.py merges this file's PAINTERS.

A bat is a few small boxes and four panels of wing (creature.bat.BatShape lays them out), so the whole bat fits in one
32 by 32 texture, cut into parts: its back's fur and its belly's (the top left), its face and the fur of its head
(beside them), its ears, the skin of its tail, and the two halves of a wing's membrane along the bottom, the arm's
(shoulder to wrist) on the left and the hand's (wrist to tip) on the right. Each wing half has its leading edge along
the top, a bone, and its trailing edge along the bottom scalloped between the fingers, the scallops cut clean out
(the renderer draws the bats as cut-outs). The hand's half has its fingers in it: one along the top to the tip, one
corner to corner, one down the wrist's side.

Slate grey all through, cool and dark (Taran's card pick: slate grey bats), with no warm brown in it and no cyan: the
fur a soft blue-grey with paler tips, the belly a shade lighter, the membrane a deep grey-black a touch bluer, the
bones and the ears' edges a lighter slate. The Cave Bats are the mod's own; nothing here is taken from any other game.
"""
import random
from PIL import Image

SIZE = 32

FUR = [(52, 57, 66), (58, 63, 73), (64, 70, 80), (72, 78, 89)]
FUR_TIP = (86, 93, 105)
BELLY = [(70, 76, 87), (78, 84, 96), (86, 92, 104)]
SKIN = [(36, 39, 46), (40, 44, 52), (45, 49, 58)]
BONE = (78, 86, 99)
BONE_DARK = (62, 68, 79)
EYE = (12, 13, 16)
NOSE = (30, 32, 37)


def _fur(px, x0, y0, x1, y1, ramp, rng, tips=0.18, streak=True):
    """A patch of fur: a mottle of the ramp's shades, short darker streaks running down it, a few pale tips."""
    for y in range(y0, y1):
        for x in range(x0, x1):
            px[x, y] = ramp[rng.randrange(len(ramp))] + (255,)
    if streak:
        for _ in range((x1 - x0) * (y1 - y0) // 10):
            x, y = rng.randrange(x0, x1), rng.randrange(y0, y1 - 1)
            px[x, y] = ramp[0] + (255,)
            px[x, y + 1] = ramp[0] + (255,)
    for _ in range(int((x1 - x0) * (y1 - y0) * tips)):
        px[rng.randrange(x0, x1), rng.randrange(y0, y1)] = FUR_TIP + (255,)


def _membrane(px, x0, y0, x1, y1, rng):
    """Wing skin: deep grey-black, faintly mottled, with fine paler threads (its stretch fibres) running along it."""
    for y in range(y0, y1):
        for x in range(x0, x1):
            px[x, y] = SKIN[rng.randrange(len(SKIN))] + (255,)
    for _ in range(5 if y1 - y0 > 8 else 0):
        y = rng.randrange(y0 + 3, y1 - 3)
        for x in range(x0, x1):
            if rng.random() < 0.55:
                px[x, y] = SKIN[2] + (255,)
            if rng.random() < 0.25:
                y = max(y0 + 2, min(y1 - 3, y + rng.choice((-1, 1))))


def _scallop(px, x0, x1, y_edge, depth, inward_up=True):
    """Cuts a scallop out of a trailing edge along row y_edge, from x0 to x1: a curve up to depth pixels deep."""
    w = x1 - x0
    for x in range(x0, x1):
        k = (x - x0 + 0.5) / w
        d = int(round(depth * (1.0 - (2.0 * k - 1.0) ** 2)))
        for j in range(d + 1):
            y = y_edge - j if inward_up else y_edge + j
            px[x, y] = (0, 0, 0, 0)


def _line(px, a, b, colour, width=1):
    """A bone from a to b."""
    (ax, ay), (bx, by) = a, b
    n = max(abs(bx - ax), abs(by - ay), 1)
    for i in range(n + 1):
        x = round(ax + (bx - ax) * i / n)
        y = round(ay + (by - ay) * i / n)
        for dx in range(width):
            if 0 <= x + dx < SIZE and 0 <= y < SIZE and px[x + dx, y][3] > 0:
                px[x + dx, y] = colour + (255,)


def _bat():
    rng = random.Random(25_2)
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()
    # back (0..8, 0..8) and belly (0..8, 8..16)
    _fur(px, 0, 0, 8, 8, FUR, rng)
    _fur(px, 0, 8, 8, 16, BELLY, rng, tips=0.08, streak=False)
    # the face (8..16, 0..8): fur, two small dark eyes, a dark little muzzle with its nose
    _fur(px, 8, 0, 16, 8, FUR[1:], rng, tips=0.1, streak=False)
    for x, y in ((10, 3), (13, 3)):
        px[x, y] = EYE + (255,)
        px[x, y + 1] = EYE + (255,)
    for x in range(11, 13):
        px[x, 5] = NOSE + (255,)
        px[x, 6] = NOSE + (255,)
    px[11, 6] = EYE + (255,)
    # the head's fur (8..16, 8..16)
    _fur(px, 8, 8, 16, 16, FUR, rng, tips=0.12)
    # an ear (16..20, 0..6): thin skin, paler at its rim, darker inside
    for y in range(0, 6):
        for x in range(16, 20):
            rim = x in (16, 19) or y == 0
            px[x, y] = (BONE_DARK if rim else SKIN[1]) + (255,)
    # the tail's skin (20..28, 8..14)
    _membrane(px, 20, 8, 28, 14, rng)
    for x in range(20, 28):
        px[x, 8] = BONE_DARK + (255,)

    # the arm's half of the wing (0..16, 16..32): the forearm along the top, the trailing edge scalloped once along
    # the bottom, from the hip (left) to the fifth finger at the wrist (right)
    _membrane(px, 0, 16, 16, 32, rng)
    for x in range(0, 16):
        px[x, 16] = BONE + (255,)
        px[x, 17] = BONE_DARK + (255,)
    _scallop(px, 0, 16, 31, 3)
    # the hand's half (16..32, 16..32): the third finger along the top to the tip, the fourth corner to corner, the
    # fifth down the wrist's side; its trailing edges (the right side and the bottom) scalloped between them
    _membrane(px, 16, 16, 32, 32, rng)
    for x in range(16, 32):
        px[x, 16] = BONE + (255,)
    for y in range(16, 32):
        px[16, y] = BONE_DARK + (255,)
    _line(px, (16, 16), (31, 31), BONE_DARK)
    _line(px, (17, 16), (31, 30), BONE_DARK)
    _scallop(px, 17, 31, 31, 3)
    # the right side: the edge from the tip down to the fourth finger's end, scalloped in from the right
    for y in range(17, 31):
        k = (y - 16.5) / 14.0
        d = int(round(3 * (1.0 - (2.0 * k - 1.0) ** 2)))
        for j in range(d + 1):
            px[31 - j, y] = (0, 0, 0, 0)
    return img


PAINTERS = {
    "entity/bat_colony/bat": _bat,
}
