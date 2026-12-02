"""The Mossback dens' own blocks (Taran, 2026-11-30: "Can you improve the look of Mossback dens?"): the nest's
bedding, and the den block in a frost family's frost moss. (The glowing spore stalks, the claw marks, the shed skins and
the bone heap painted here left the game in 0.32.4, Taran: "In Mossback dens can you remove the bone piles, the bone
scraps, the shed skin, the spore stalks, and the claw marks? Scatter a few bone blocks instead.")

Painted like the mod's other 16 x 16 textures (plants.py's helpers): short ramps of shades, hard pixels, each texture a
fixed picture (seeded), so it only changes when this file does. The moss is vanilla's moss block's ramp, so the bedding
sits among moss carpets and moss blocks without a seam of colour; the gnawed bones in it are the den block's bleached
ramp (creatures.py). The glow is the Mossback's own: the moss family's pale lime green (its flank spots), the frost
family's light blue, kept clear of cyan (Taran's colour rules). textures.py merges PAINTERS, and plants.register files
the glowing colours.

python3 tools/den_looks.py --sheet out.png   draws every texture here, large, on one sheet (glow overlays beside them)
"""
import math, os, random, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from plants import blank, put, put_wrap, register  # noqa: E402
import creatures  # noqa: E402

PAINTERS = {}

# ------------------------------------------------------------------------------------------------ palettes
# vanilla's moss block, deepest shadow to lit tips (its own colours, with a deeper shade for pressed hollows)
MOSS = ["#26331A", "#33441F", "#42552D", "#4D6429", "#5A7330", "#6C8031", "#7A9636"]
# fern fronds laid flat in it, a little darker than the standing ferns, as they lie in the moss's shade
FROND = ["#33502A", "#456B33", "#57813C", "#6E9A48", "#88B25A"]
# the frost family's: the grotto's frost moss (plants_frost.FROST_MOSS) with a deeper shade and a paler tip
FROST = ["#3A5874", "#4E7699", "#5F89AE", "#749FC4", "#8DB7D8", "#AACDE8", "#C2DDEF"]
# and the pale fronds dragged into it: a cool blue-grey (never the teal a grey-green fern drifts to)
SILVER = ["#5A6878", "#6E7D8E", "#8696A6", "#A0AFBE", "#BFCAD6"]
# the gnawed bones worked into the bedding: the den block's bleached bone (creatures.DEN_BONE), with a dark crack and a
# shaded side (k, d)
BONE = {"k": "#3C3E3A", "d": "#7C7F77", "a": creatures.DEN_BONE[0], "b": creatures.DEN_BONE[1], "c": creatures.DEN_BONE[2]}
# a frost den's bones, bleached and rimed: pale cool greys, so nothing in a frost nest reads warm
BONE_FROST = {"k": "#3E4A55", "d": "#7D8A94", "a": "#A9B5BD", "b": "#C6D0D6", "c": "#E2E9ED"}
# the glow: the moss family's flank spots (mossback_flare: #C4EC50, #E2FF86) turned greener, so nothing in a den leans
# yellow (0.28.6, after the first look in the game), and the frost family's light blue (bluer than its flare's #8FE8FF,
# which leans to cyan)
GLOW_MOSS = ("#8FDD62", "#CDF6B0")
GLOW_FROST = ("#8DC4FF", "#DCEFFF")


def _clamp(v, n):
    return max(0, min(n - 1, int(v)))


def _field(rng, period=16):
    """A smooth random field over the tile that wraps at its edges (a few sine waves of whole periods), about -1..1."""
    waves = [(rng.choice([1, 2, 3]), rng.choice([-2, -1, 0, 1, 2]), rng.uniform(0, 2 * math.pi), rng.uniform(0.5, 1.0)) for _ in range(4)]
    norm = sum(w[3] for w in waves) * 0.6

    def f(x, y):
        return sum(a * math.sin(2 * math.pi * (kx * x + ky * y) / period + ph) for kx, ky, ph, a in waves) / norm
    return f


# ------------------------------------------------------------------------------------------------ the nest's bedding
def _frond_flat(px, x0, y0, dx, dy, n, ramp, rng, curl=0.0):
    """A torn fern frond lying flat: a midrib n long from (x0, y0) along (dx, dy), leaflets off both sides by turns,
    shorter toward its tip; curl bends its last pixels round."""
    m = math.hypot(dx, dy)
    dx, dy = dx / m, dy / m
    x, y = float(x0), float(y0)
    for i in range(n):
        nx, ny = -dy, dx                                   # across the rib
        put_wrap(px, int(round(x)), int(round(y)), ramp[1])
        reach = 2 if i < n * 0.55 else 1
        side = 1 if i % 2 == 0 else -1
        for k in range(1, reach + 1):
            put_wrap(px, int(round(x + nx * side * k)), int(round(y + ny * side * k)), ramp[3] if k == reach else ramp[2])
        if rng.random() < 0.45:
            put_wrap(px, int(round(x - nx * side)), int(round(y - ny * side)), ramp[2])
        x += dx
        y += dy
        if curl and i >= n - 3:
            dx, dy = dx * 0.7 - dy * 0.7 * curl, dy * 0.7 + dx * 0.7 * curl
            m = math.hypot(dx, dy) or 1
            dx, dy = dx / m, dy / m
    put_wrap(px, int(round(x0)), int(round(y0)), ramp[0])  # its torn base


def _speck(px, x, y, glow, big=False):
    """A glowing speck: a glowing moss tip, its heart the paler glow."""
    put_wrap(px, x, y, glow[1])
    if big:
        put_wrap(px, x + 1, y, glow[0])
        put_wrap(px, x, y + 1, glow[0])


def _bedding(seed, kind, moss, frond, glow, bone=BONE):
    """One look of the nest's bedding. kind: trampled (moss pressed flat one way, torn fronds in it), fronds (fronds
    dragged in and laid over the moss), scoop (the hollow a lizard lies in) or bones (gnawed bits worked into it)."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    n = len(moss)
    field = _field(rng)
    for y in range(16):
        for x in range(16):
            if kind == "trampled":
                # moss pressed flat along one way, as a heavy body slid over it: long streaks, slightly wavy
                v = 0.50 + 0.20 * math.sin(2 * math.pi * (y + 1.3 * math.sin(2 * math.pi * x / 16)) / 4) + 0.14 * field(x, y)
            elif kind == "scoop":
                # pressed deep where a lizard lies: darker all over, the moss's streaks following the curve of a body
                # (no middle of its own: a scoop is two by two of these, turned every way, and reads as one hollow)
                bend = 1.6 * math.sin(2 * math.pi * x / 16)
                v = 0.30 + 0.12 * math.sin(2 * math.pi * (y + bend) / 5) + 0.10 * field(x, y)
            elif kind == "fronds":
                v = 0.40 + 0.16 * field(x, y)
            else:
                v = 0.48 + 0.18 * field(x, y)
            v += rng.uniform(-0.10, 0.10)
            put(px, x, y, moss[_clamp(v * n, n)])
    if kind == "trampled":
        _frond_flat(px, 2, 11, 1, -0.35, 6, frond, rng)
        _frond_flat(px, 10, 2, 0.6, 0.8, 5, frond, rng, curl=1)
        _speck(px, 12, 12, glow)
    elif kind == "fronds":
        _frond_flat(px, 1, 3, 1, 0.45, 9, frond, rng, curl=1)
        _frond_flat(px, 14, 6, -0.8, 0.6, 7, frond, rng)
        _frond_flat(px, 4, 14, 0.9, -0.45, 6, frond, rng, curl=-1)
        _speck(px, 7, 9, glow, big=True)
    elif kind == "scoop":
        # nothing in it but the moss pressed smooth (pale flecks here read as snow across a nest's scoops)
        _speck(px, 13, 12, glow)
    else:
        # a gnawed vertebra, a rib's curve and chips, worked into the moss
        for x, y, c in ((3, 3, "c"), (4, 3, "b"), (5, 3, "b"), (3, 4, "b"), (4, 4, "k"), (5, 4, "a"), (4, 5, "a"),
                        (2, 4, "d"), (6, 4, "d"), (4, 2, "d")):
            put(px, x, y, bone[c])
        for i, (x, y) in enumerate(((8, 12), (9, 11), (10, 10), (11, 10), (12, 10), (13, 11))):
            put(px, x, y, bone["c" if i == 0 else "b" if i < 4 else "a"])
            put(px, x, y + 1, bone["d"])
        for x, y in ((13, 4), (7, 7), (2, 12)):
            put(px, x, y, bone["a"])
        _frond_flat(px, 10, 1, -0.3, 1, 4, frond, rng)
        _speck(px, 13, 7, glow)
    return img


NEST_KINDS = ("trampled", "fronds", "scoop", "bones")
# looks 0-3 the moss family's, 4-7 the frost family's (NestBeddingBlock.LOOK): mossback_nest, _2 ... _8
for _k, _kind in enumerate(NEST_KINDS):
    register(PAINTERS, "mossback_nest" + ("" if _k == 0 else f"_{_k + 1}"),
             (lambda s=6100 + _k, k=_kind: _bedding(s, k, MOSS, FROND, GLOW_MOSS)), glow=GLOW_MOSS)
for _k, _kind in enumerate(NEST_KINDS):
    register(PAINTERS, f"mossback_nest_{_k + 5}",
             (lambda s=6100 + _k, k=_kind: _bedding(s, k, FROST, SILVER, GLOW_FROST, BONE_FROST)), glow=GLOW_FROST)


# ------------------------------------------------------------------------------------------------ the frost den
def _den_frost():
    """The den block itself (creatures.py's trampled moss with its gnawed bone) in a frost family's frost moss, so a frost
    den's middle matches its nest: each shade of the den's moss becomes the same step of the frost moss's ramp."""
    img = creatures.PAINTERS["block/mossback_den"]()
    swap = {creatures.DEN_MOSS[i].upper(): FROST[i] for i in range(len(creatures.DEN_MOSS))}
    swap.update({creatures.DEN_BONE[i].upper(): BONE_FROST["abc"[i]] for i in range(3)})       # its bones bleached as the nest's
    px = img.load()
    for y in range(16):
        for x in range(16):
            c = "#%02X%02X%02X" % px[x, y][:3]
            if px[x, y][3] and c in swap:
                put(px, x, y, swap[c])
    return img


register(PAINTERS, "mossback_den_frost", _den_frost)


# ------------------------------------------------------------------------------------------------ review sheet
def sheet(path, scale=8):
    """Every texture here, large, with its glow overlay beside it where it has one, on a dark ground."""
    from PIL import Image, ImageDraw
    import plants
    names = list(PAINTERS)
    cols = 6
    cell = 16 * scale + 16
    rows = (len(names) + cols - 1) // cols
    out = Image.new("RGB", (cols * cell + 16, rows * (cell + 20) + 16), (46, 46, 50))
    d = ImageDraw.Draw(out)
    for i, n in enumerate(names):
        img = PAINTERS[n]().resize((16 * scale, 16 * scale), Image.NEAREST)
        x, y = 16 + (i % cols) * cell, 16 + (i // cols) * (cell + 20)
        out.paste(img, (x, y), img)
        d.text((x, y + 16 * scale + 3), n.split("/")[-1], fill=(225, 225, 225))
    out.save(path)


if __name__ == "__main__":
    if len(sys.argv) >= 3 and sys.argv[1] == "--sheet":
        sheet(sys.argv[2])
    else:
        print(__doc__)
