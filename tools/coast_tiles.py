"""The coasts' plants and the chalk (biome overhaul, Phase 6, 0.45.0). Original sprites at 16 pixels a block."""
import random

from PIL import Image

from plants import blank, hexc, put, register
from wet_tiles import stand, stroke

PAINTERS = {}

# ------------------------------------------------------------------------------------------------ beach grass
# Marram: stiff grey-green blades that bleach to straw at their tips, in a fan that the wind has pushed about.
MARRAM = ("#4F6B4A", "#647F50", "#7C9558", "#98AB68", "#B9BF80", "#D9D3A0")
SEEDS = ("#A79A66", "#C6BA82", "#E2D8A8")

# (foot, bend x, bend y, tip x, tip y, light) for each blade; heights in sixteenths of the whole plant
FANS = (
    ((6, 4, 11, 0, 9, -1), (9, 12, 12, 15, 10, -1), (7, 6, 13, 3, 14, 0), (9, 10, 13, 12, 15, 0), (8, 8, 9, 8, 15, 0),
     (7, 3, 8, 1, 5, 0), (9, 13, 8, 14, 6, 0), (6, 5, 8, 2, 11, 1), (10, 11, 7, 13, 9, 1), (8, 7, 6, 6, 10, 1)),
    ((6, 5, 12, 2, 13, -1), (9, 11, 10, 15, 7, -1), (8, 8, 13, 10, 15, 0), (7, 4, 8, 0, 6, 0), (9, 12, 12, 13, 12, 0),
     (8, 7, 10, 5, 15, 0), (6, 3, 6, 2, 3, 1), (10, 13, 6, 14, 4, 1), (8, 9, 6, 11, 9, 1)),
    ((7, 5, 10, 1, 12, -1), (8, 11, 13, 14, 14, -1), (7, 7, 12, 6, 15, 0), (9, 12, 7, 15, 5, 0), (6, 3, 7, 0, 7, 0),
     (8, 9, 10, 9, 13, 0), (9, 11, 8, 12, 10, 1), (7, 4, 5, 3, 4, 1)))


# the tall one's, their feet well apart so that air shows between them down to the ground
TALL = (
    ((4, 3, 17, 0, 14, -1), (11, 13, 18, 15, 16, -1), (6, 5, 20, 3, 24, 0), (9, 10, 21, 12, 26, 0), (7, 7, 16, 8, 23, 0),
     (3, 1, 10, 0, 7, 0), (12, 14, 11, 15, 8, 0), (10, 11, 13, 14, 20, 0), (5, 4, 9, 1, 11, 1), (8, 9, 10, 10, 15, 1)),
    ((5, 4, 19, 1, 21, -1), (10, 12, 16, 15, 12, -1), (8, 8, 22, 10, 27, 0), (4, 2, 11, 0, 9, 0), (11, 13, 19, 14, 22, 0),
     (7, 6, 17, 5, 25, 0), (12, 14, 9, 15, 5, 0), (6, 5, 10, 3, 14, 1), (9, 10, 12, 12, 17, 1)))


def beach_grass(look, blocks):
    h = blocks * 16
    img = Image.new("RGBA", (16, h))
    px = img.load()
    for x, bx, by, tx, ty, light in FANS[look - 1] if blocks == 1 else TALL[look - 1]:
        stroke(px, h, MARRAM, (x, 0), (bx, by), (tx, ty), light, False)
    if blocks > 1:
        # pale spikes stand over the blades
        for x, tx, top in ((7, 5, 2), (9, 11, 0)) if look == 1 else ((8, 10, 1), (7, 3, 5)):
            stroke(px, h, MARRAM, (x, 0), (x, 14), (tx, h - 1 - top), 1, False)
            for j in range(7):
                put(px, tx, top + j, SEEDS[2 if j < 2 else 1])
                if 0 < j < 6: put(px, tx + 1, top + j, SEEDS[0 if j % 2 else 1])
    return img


stand("beach_grass", beach_grass, 3, ("",), PAINTERS)
stand("tall_beach_grass", beach_grass, 2, ("_top", "_bottom"), PAINTERS)

# ------------------------------------------------------------------------------------------------ sea thrift
# A cushion of fine leaves with round pink heads over it, as on every cliff by a cold sea.
CUSHION = ("#33533A", "#406640", "#507A47", "#649050", "#7DA55D", "#93B56D")
PINKS = ("#B56C96", "#D38DB3", "#E9B0CC", "#F7D5E4")
HEAD = ((0, -1, 3), (1, -1, 2), (-1, 0, 2), (0, 0, 2), (1, 0, 1), (2, 0, 0), (-1, 1, 1), (0, 1, 1), (1, 1, 0))


def thrift(look):
    img = blank()
    px = img.load()
    r = random.Random(71 * look)
    for k in range(17):
        x = 2 + k * 12 // 16
        stroke(px, 16, CUSHION, (x, 0), (x, 2), (max(0, min(15, x + r.randint(-2, 2))), r.randint(2, 5) - (1 if x < 4 or x > 12 else 0)), r.randint(-1, 1), False)
    for x, tx, ty in (((5, 3, 8), (8, 8, 4), (11, 12, 7)), ((4, 4, 6), (7, 6, 10), (10, 11, 5)),
                      ((5, 4, 5), (8, 9, 8), (11, 13, 9), (7, 7, 3)))[look - 1]:
        stroke(px, 16, CUSHION, (x, 2), (x, 8), (tx, 15 - ty), 0, False)
        for dx, dy, k in HEAD:
            put(px, tx + dx, ty + dy, PINKS[k])
    return img


for _k in (1, 2, 3):
    register(PAINTERS, "sea_thrift" + (f"_{_k}" if _k > 1 else ""), lambda k=_k: thrift(k))

# ------------------------------------------------------------------------------------------------ chalk
# The white cliffs' rock, nearly pure white with fine level streaks, and the same with a broken row of dark flints in it,
# each with a pale rind. The game dims a block's sides by the way they look, to six tenths on the east and west, which would
# turn white cliffs grey: chalk's model leaves that out (template/bright_cube), and its sides are painted a little darker
# instead, cool as a shadow under the open sky.
CHALK = ("#DCDDD8", "#E9EAE5", "#F0F1ED", "#F6F6F3", "#FCFCFA")
LIGHT = {"": (1, 1, 1), "_side": (.925, .935, .95), "_dim": (.825, .845, .88)}
FLINT = ("#23282F", "#343B44", "#4A535E", "#77818B")
NODULES = {1: ((1, 6, 4, 3), (7, 8, 3, 2), (11, 6, 4, 3), (5, 11, 2, 1)), 2: ((0, 8, 3, 2), (4, 6, 5, 3), (11, 8, 3, 2), (14, 5, 2, 2))}


def chalk(look, flints):
    r = random.Random(17 + look)
    tile = blank()
    px = tile.load()
    for y in range(16):
        run, bed = 0, r.random()
        for x in range(16):
            if run <= 0:
                shade, run = r.choice((2, 2, 3, 3, 3, 4) if bed > .3 else (1, 2, 2, 3)), r.randint(2, 6)
            px[x, y] = hexc(CHALK[shade])
            run -= 1
    # hairline cracks, each a few pixels long
    for _ in range(2 + look % 2):
        x, y = r.randint(0, 15), r.randint(0, 15)
        for _ in range(r.randint(3, 5)):
            px[x % 16, y % 16] = hexc(CHALK[0])
            x, y = x + r.choice((-1, 0, 1)), y + 1
    for x0, y0, w, h in NODULES[look] if flints else ():
        for y in range(-1, h + 1):
            for x in range(-1, w + 1):
                a, b = (x0 + x) % 16, y0 + y
                corner = (x in (0, w - 1)) and (y in (0, h - 1)) and w > 2 and h > 2
                if 0 <= x < w and 0 <= y < h and not corner:
                    px[a, b] = hexc(FLINT[3 if y == 0 and x < w - 1 and r.random() < .55 else 2 if y == 0 or x == 0 else 0 if y == h - 1 else 1])
                elif (0 <= x < w or 0 <= y < h) or corner:
                    if px[a, b][0] > 0x90: px[a, b] = hexc(CHALK[4] if y < h else "#C6CACA")
    return tile


def lit(tile, by):
    px = tile.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = tuple(round(c * k) for c, k in zip(px[x, y], by)) + (255,)
    return tile


for _k in (1, 2, 3):
    for _face, _by in LIGHT.items():
        register(PAINTERS, "chalk" + _face + (f"_{_k}" if _k > 1 else ""), lambda k=_k, by=_by: lit(chalk(k, False), by))
        if _k < 3 and _face:
            register(PAINTERS, "flinty_chalk" + _face + (f"_{_k}" if _k > 1 else ""), lambda k=_k, by=_by: lit(chalk(k, True), by))


# ------------------------------------------------------------------------------------------------ shingle
# Stones the sea has rolled round, each a letter, packed so that the tile meets itself on every side; a dot is a gap.
SHINGLE = ("aaa.bbbb.cccc.aa",
           "aaaabbbb.cccccaa",
           "aaa.bbbb.ccccc.a",
           ".a.dd.b.ee.cc.f.",
           "gg.dddd.eeee.fff",
           "gggdddd.eeee.fff",
           "ggg.ddd.eeee.fff",
           "gg.hh..ii.e.jj..",
           "..hhhh.iii.jjjjk",
           "kkhhhh.iiiijjjjk",
           "kkhhhh.iiii.jjjk",
           "kk.hh.llii.mm..k",
           "..nn.llll.mmmm..",
           "oonnnllll.mmmm.o",
           "oonnn.ll.ppmm.oo",
           ".o.n.qq.ppp.....")
# dark side, body, lit side: slate, blue-grey, pale, white and one a little warmer
ROLLED = {"slate": ("#808C98", "#8C99A5", "#99A5B0"), "grey": ("#8F9AA5", "#9CA7B1", "#AAB4BD"), "pale": ("#A0AAB2", "#AEB7BE", "#BCC5CA"),
          "white": ("#B1B9BE", "#C1C8CB", "#D0D6D7"), "buff": ("#A2A3A0", "#B0B0AD", "#BEBEBA")}
STONES = dict(a="grey", b="pale", c="slate", d="white", e="grey", f="pale", g="slate", h="pale", i="grey", j="white", k="slate", l="buff", m="grey", n="pale",
              o="white", p="slate", q="pale")
GAPS = ("#6E7985", "#77838E")


def shingle():
    tile = blank()
    px = tile.load()
    for y in range(16):
        for x in range(16):
            stone = SHINGLE[y][x]
            if stone == ".":
                px[x, y] = hexc(GAPS[(x * 7 + y * 3) % 3 == 0])
                continue
            over, under = SHINGLE[y - 1][x] == stone, SHINGLE[(y + 1) % 16][x] == stone
            px[x, y] = hexc(ROLLED[STONES[stone]][2 if not over else 0 if not under else 1])
    return tile


register(PAINTERS, "shingle", shingle)
