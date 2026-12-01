"""The Ivory Root Cavern's jellyfish caps (0.31.0; Taran, 2026-12-01: "Can you make the glowing jellyfish caps?", idea 1
of the cavern's looks, from Taran's picture of the halls): wide ivory caps on the walls and on stems over the ledges,
domed on top, glowing white-gold underneath, with long glowing strands (fine threads with droplets of light, the
block jellyfish_strands) hanging from them.

A cap is built of one block, block.JellyfishCapBlock, in four parts (gen_data's kind jelly_cap): the rim, half a block
thick, and the body, a whole block, lie on the cap's underside; the dome, a whole block, and its rim, half a block,
stand on them. So a cap thins out to its edge and rises to its crown in half blocks, its underside flat. The parts on
the underside glow there (the whole face, drawn unshaded at full block light) and along the lower edge of their sides,
where the gills meet the rim; the dome is ivory all over, a shade deeper at the crown, as a cap's top is.

Painted like the mod's other 16 x 16 textures (plants.py's helpers): short ramps of shades, hard pixels, each texture
a fixed picture (seeded), so it only changes when this file does. Every face tiles: a cap's top and underside are many
blocks side by side, so their patterns are smooth fields that wrap at the tile's edges, with no shape across the tile
that would show its repeat, and the model turns each block at random (gen_data).

python3 tools/jellyfish_caps.py --sheet out.png   draws every texture here, large, and a cap's edge seen from the side
"""
import math, os, random, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from plants import blank, put, put_wrap, register, sway  # noqa: E402

PAINTERS = {}

# ------------------------------------------------------------------------------------------------ palettes
# The cap's ivory, dark to light: the cavern's own (plants_upper.IVORY, the ivory bracket's) and the lantern fungus's
# cap (#EFE6D2), pale enough to stand out from the hall's limestone and calcite as a lit thing, not rock.
CAP = ["#B9A57F", "#CDBC98", "#DCCFB2", "#E7DEC8", "#F1EADB", "#F9F5EB"]
# The crown (the dome's top), a shade deeper, as a cap darkens to its middle.
CROWN = ["#B09A72", "#C3AF88", "#D3C3A2", "#DFD3B8", "#EAE1CD", "#F4EEE0"]
# The glow, warm white-gold (Taran's card: "Warm white-gold"): the gold of the cavern's lantern roots and gold threads,
# lifted toward white, so the light under a cap reads as the cap's own and not as fire.
GOLD = ["#E9BE68", "#F3CF83", "#FCDF9C", "#FFEAB8", "#FFF4D8"]
# The rim's edge seen from the side: the lip the ivory folds round, then the gills' ends glowing below it.
LIP = "#E3CFA0"
GLOW_SIDE = [GOLD[2], GOLD[3], GOLD[4]]


def _field(rng, period=16, waves=4, kmax=2):
    """A smooth random field over the tile that wraps at its edges (a few sine waves of whole periods), about -1..1."""
    ws = [(rng.choice(range(1, kmax + 1)), rng.choice(range(-kmax, kmax + 1)), rng.uniform(0, 2 * math.pi), rng.uniform(0.5, 1.0))
          for _ in range(waves)]
    norm = sum(w[3] for w in ws) * 0.6

    def f(x, y):
        return sum(a * math.sin(2 * math.pi * (kx * x + ky * y) / period + ph) for kx, ky, ph, a in ws) / norm
    return f


def _shade(ramp, v, lo, hi):
    """The ramp's shade for v (about -1..1), between ramp[lo] and ramp[hi]."""
    t = (max(-1.0, min(1.0, v)) + 1) / 2
    return ramp[lo + min(hi - lo, int(t * (hi - lo + 1)))]


# ------------------------------------------------------------------------------------------------ the cap's top
def _top(seed, ramp):
    """The cap's skin: a soft mottle of the ivory's middle shades, with the pale pearly spots a jellyfish's bell shows
    through it and a few fine darker flecks. Mostly the two middle shades, so a cap's top reads as one smooth pale
    surface from across a hall."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    big, fine = _field(rng, kmax=1, waves=3), _field(rng, kmax=3, waves=4)
    for y in range(16):
        for x in range(16):
            v = 0.7 * big(x, y) + 0.4 * fine(x, y)
            put(px, x, y, ramp[2] if v < -0.75 else ramp[3] if v < 0.2 else ramp[4])
    # pearly spots: one to three pixels, the palest shade with a lit pixel beside them
    for _ in range(5):
        x, y = rng.randrange(16), rng.randrange(16)
        put_wrap(px, x, y, ramp[5])
        if rng.random() < 0.6:
            put_wrap(px, x + 1, y, ramp[4])
        if rng.random() < 0.4:
            put_wrap(px, x, y + 1, ramp[4])
    for _ in range(7):  # flecks
        put_wrap(px, rng.randrange(16), rng.randrange(16), ramp[1])
    return img


# ------------------------------------------------------------------------------------------------ the cap's sides
# Columns of the faint canals that run down a jellyfish's bell (and of the pale streaks between them); every face of
# a block shows the same side, so they sit on the same columns all round and line up from block to block.
CANALS = (1, 6, 11)
STREAKS = (3, 9, 14)


def _side(base):
    """A side of the cap's ivory: paler at the top, a shade deeper toward the bottom, faint canals running down it.
    base: rows 13 to 15 are the rim's lower edge, the lip and then the gills' ends glowing under it (the rim, which
    shows rows 8 to 15, and the body, whose lower half its rim hides); else the dome's side, ivory all the way down."""
    rng = random.Random(9400 + (0 if base else 1))
    img = blank()
    px = img.load()
    fine = _field(rng, kmax=3, waves=3)
    rows = 13 if base else 16
    for y in range(rows):
        depth = y / 15  # 0 at the top, 1 at the bottom
        for x in range(16):
            v = 0.55 - 1.3 * depth + 0.35 * fine(x, y)
            c = _shade(CAP, v, 2, 5)
            if x in CANALS and y % 5 != 4:
                c = CAP[max(1, CAP.index(c) - 1)]
            elif x in STREAKS and y % 4 == 1:
                c = CAP[min(5, CAP.index(c) + 1)]
            put(px, x, y, c)
    if base:
        for x in range(16):
            put(px, x, 13, LIP)
            # the gills' ends: pale gold, brightest in a bead now and then where a gill meets the rim
            put(px, x, 14, GOLD[3] if x % 3 else GOLD[2])
            put(px, x, 15, GOLD[4] if x % 3 == 1 else GOLD[3])
    return img


# ------------------------------------------------------------------------------------------------ the underside
def _under(seed):
    """The underside, all of it glowing (the model draws it at full block light, unshaded): the gills' pale gold, lit
    whiter in soft patches, with thin wavy folds of deeper gold running through it. The folds wander in both directions,
    so the random turns of a cap's blocks never show a grain."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    glow, fold = _field(rng, kmax=1, waves=3), _field(rng, kmax=2, waves=3)
    for y in range(16):
        for x in range(16):
            v = glow(x, y)
            k = 4 if v > 0.5 else 3 if v > -0.45 else 2
            # a fold where the second field crosses zero: a thin line wandering over the tile, wrapped at its edges,
            # a shade deeper than the glow round it
            a = fold(x, y)
            if (a > 0) != (fold(x + 1, y) > 0) or (a > 0) != (fold(x, y + 1) > 0):
                k -= 1
            put(px, x, y, GOLD[k])
    for _ in range(3):  # a few deeper specks
        put_wrap(px, rng.randrange(16), rng.randrange(16), GOLD[1])
    return img


register(PAINTERS, "jellyfish_cap_top", lambda: _top(9410, CAP))
register(PAINTERS, "jellyfish_cap_top_2", lambda: _top(9411, CAP))
register(PAINTERS, "jellyfish_cap_crown", lambda: _top(9412, CROWN))
register(PAINTERS, "jellyfish_cap_crown_2", lambda: _top(9413, CROWN))
register(PAINTERS, "jellyfish_cap_side", lambda: _side(True), glow=GLOW_SIDE)
register(PAINTERS, "jellyfish_cap_dome_side", lambda: _side(False))
register(PAINTERS, "jellyfish_cap_under", lambda: _under(9420))
register(PAINTERS, "jellyfish_cap_under_2", lambda: _under(9421))


# ------------------------------------------------------------------------------------------------ the strands
# The caps' own strands (jellyfish_strands, a hanging vine): fine threads of the underside's glow with droplets of light
# along them, as the threads under the caps in Taran's picture, not a bush. Two threads to a tile, so a column of them
# (the cross model shows the tile twice) reads as four fine threads. Both looks share the threads' columns, and each
# thread leaves a tile's bottom row where it enters the top one (plants.sway repeats every 16 rows), so a hanging column
# is one set of threads whichever looks it stacks; the looks differ in where the droplets hang, and the tip ends its
# threads at different lengths, each in a bright drop.
STRAND = [GOLD[1], GOLD[2]]  # the thread, a pixel wide, in two shades so it shimmers along its length
DROP = [GOLD[3], GOLD[4]]  # its droplets of light, a bright pixel over a paler one
THREADS = [(4, 0.8, 0.4), (11, 0.8, 2.9)]
# per look, per thread: the rows its droplets hang on (the same every 16 rows); and the tip's two lengths
DROPS = {1: [[2, 10], [6, 14]], 2: [[0, 7, 12], [3, 11]]}
TIP_ENDS = {1: [11, 14], 2: [9, 13]}
STRAND_GLOW = STRAND + DROP


def _strands(look, tip):
    img = blank()
    px = img.load()
    for k, thread in enumerate(THREADS):
        xs = sway(*thread)
        end = TIP_ENDS[look][k] if tip else 16
        for y in range(end):
            put(px, xs[y], y, STRAND[(y // 3 + k) % 2])
        for r in DROPS[look][k]:
            if r < end - 2:
                put(px, xs[r], r, DROP[1])
                put(px, xs[r + 1], r + 1, DROP[0])
        if tip:
            # the drop it ends in, a pixel longer than the thread
            put(px, xs[end - 1], end - 1, DROP[0])
            put(px, xs[end - 1], min(15, end), DROP[1])
    return img


register(PAINTERS, "jellyfish_strands", lambda: _strands(1, True), glow=STRAND_GLOW)
register(PAINTERS, "jellyfish_strands_2", lambda: _strands(2, True), glow=STRAND_GLOW)
register(PAINTERS, "jellyfish_strands_plant", lambda: _strands(1, False), glow=STRAND_GLOW)
register(PAINTERS, "jellyfish_strands_plant_2", lambda: _strands(2, False), glow=STRAND_GLOW)


# ------------------------------------------------------------------------------------------------ review sheet
def _sheet(path, scale=10):
    """Every texture large, then a cap's edge seen from the side (dome side over body side, rims half a block high,
    lit as by the cap's own light) and a patch of top and underside tiled four by four, turned at random as the game
    turns them."""
    from PIL import Image, ImageDraw
    names = list(PAINTERS)
    cell = 16 * scale + 20
    out = Image.new("RGB", (max(4, len(names)) * cell + 20, 2 * cell + 16 * scale * 4 // 2 + 120), (34, 30, 30))
    d = ImageDraw.Draw(out)
    for i, n in enumerate(names):
        t = PAINTERS[n]().resize((16 * scale, 16 * scale), Image.NEAREST)
        out.paste(t, (10 + i * cell, 10), t)
        d.text((10 + i * cell, 16 * scale + 14), n.split("/")[-1], fill=(230, 230, 230))
    # the edge from the side: rim (rows 8-15 of the base side), body, dome rim, dome (heights in half blocks 1, 2, 3, 4)
    s = 6
    side, dome = PAINTERS["block/jellyfish_cap_side"](), PAINTERS["block/jellyfish_cap_dome_side"]()
    y0 = 16 * scale + 60
    heights = [1, 2, 3, 4, 4, 3, 2, 1]
    for k, h in enumerate(heights):
        x = 10 + k * 16 * s
        base_top = 0 if h >= 2 else 8
        img = side.crop((0, base_top, 16, 16)).resize((16 * s, (16 - base_top) * s), Image.NEAREST)
        out.paste(img, (x, y0 + 32 * s - (16 - base_top) * s))
        if h >= 3:
            dome_top = 0 if h == 4 else 8
            img = dome.crop((0, dome_top, 16, 16)).resize((16 * s, (16 - dome_top) * s), Image.NEAREST)
            out.paste(img, (x, y0 + 16 * s - (16 - dome_top) * s))
    # a patch of top and of underside, four by four tiles, turned at random
    rng = random.Random(1)
    for j, (a, b) in enumerate((("jellyfish_cap_top", "jellyfish_cap_top_2"), ("jellyfish_cap_under", "jellyfish_cap_under_2"))):
        ta, tb = PAINTERS["block/" + a](), PAINTERS["block/" + b]()
        for gx in range(4):
            for gy in range(4):
                t = (ta if rng.random() < 0.5 else tb).rotate(90 * rng.randrange(4))
                t = t.resize((16 * 3, 16 * 3), Image.NEAREST)
                out.paste(t, (10 + len(heights) * 16 * s + 40 + j * (16 * 3 * 4 + 30) + gx * 48, y0 + gy * 48), t)
    out.save(path)


if __name__ == "__main__":
    if len(sys.argv) > 2 and sys.argv[1] == "--sheet":
        _sheet(sys.argv[2])
