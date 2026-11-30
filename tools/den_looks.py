"""The Mossback dens' own blocks (Taran, 2026-11-30: "Can you improve the look of Mossback dens?"): the nest's
bedding, the glowing spore stalks of the moss round it, the claw marks on the rock, the shed skins and the bone heap.

Painted like the mod's other 16 x 16 textures (plants.py's helpers): short ramps of shades, hard pixels, each texture a
fixed picture (seeded), so it only changes when this file does. The moss is vanilla's moss block's ramp, so the bedding
sits among moss carpets and moss blocks without a seam of colour; the bones are the bone scraps' ramp (creatures.py).
The glow is the Mossback's own: the moss family's pale lime green (its flank spots), the frost family's light blue,
kept clear of cyan (Taran's colour rules). textures.py merges PAINTERS, and plants.register files the glowing colours.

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
BONE = creatures.SCRAP_BONE
# a frost den's bones, bleached and rimed: pale cool greys, so nothing in a frost nest reads warm
BONE_FROST = {"k": "#3E4A55", "d": "#7D8A94", "a": "#A9B5BD", "b": "#C6D0D6", "c": "#E2E9ED"}
# a shed skin: pale, papery and cool grey (nothing warm or cream about it), its scales' outlines a shade darker, faint
# ghosts of the green spots it had
SKIN = {"e": "#8F9993", "a": "#AEB7B1", "b": "#C6CEC8", "c": "#D9E0DA", "h": "#EAEFEA", "s": "#BCCBB6", "k": "#717A75"}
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
    """A glowing speck: a fallen spore capsule or a glowing moss tip, its heart the paler glow."""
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


# ------------------------------------------------------------------------------------------------ spore stalks
def _stalks(seed, layout, tuft, stalk, glow):
    """A cushion of moss sending up thin spore stalks, each topped by a glowing capsule (as real moss does, its spore
    capsules on wiry stalks, here lit like the lizards' spots). layout: (x of the foot, height, lean) per stalk."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    for x0, h, lean in layout:
        top = 15 - h
        for y in range(15, top, -1):
            t = (15 - y) / max(1, h)
            x = x0 + int(round(lean * t * t * 2))
            put(px, x, y, stalk[0] if t < 0.35 else stalk[1] if t < 0.75 else stalk[2])
        xt = x0 + int(round(lean * 2))
        # the capsule: two wide, three tall, its lit side the paler glow, a dark lid on its top
        for cx, cy, c in ((xt, top - 2, glow[1]), (xt + 1, top - 2, glow[0]), (xt, top - 1, glow[1]), (xt + 1, top - 1, glow[0]),
                          (xt, top, glow[0]), (xt + 1, top, stalk[1])):
            put(px, cx, cy, c)
        put(px, xt, top - 3, stalk[0])
    # the cushion they rise from, over the bottom rows, ragged along its top
    for x in range(1, 15):
        h = 2 + (1 if rng.random() < 0.5 else 0) + (1 if 4 <= x <= 11 else 0)
        for k in range(h):
            y = 15 - k
            put(px, x, y, tuft[_clamp(1 + k + rng.choice([0, 0, 1, -1]), len(tuft))])
    return img


STALK_LAYOUTS = [
    [(2, 7, 0.0), (4, 10, -0.5), (6, 12, 0.3), (8, 9, 0.0), (10, 11, 0.5), (12, 8, 0.0), (13, 5, 0.4)],
    [(3, 11, -0.4), (6, 8, 0.0), (8, 13, 0.0), (11, 10, 0.5), (13, 6, 0.0)],
    [(2, 5, 0.0), (4, 7, 0.3), (6, 6, -0.3), (8, 8, 0.0), (10, 5, 0.3), (11, 9, 0.0), (13, 6, -0.3)],
]
MOSS_STALK = ("#3A5225", "#55702F", "#6E8C3B")
FROST_STALK = ("#4E6A80", "#6D8BA3", "#93AFC4")
for _k, _layout in enumerate(STALK_LAYOUTS):
    _suffix = "" if _k == 0 else f"_{_k + 1}"
    register(PAINTERS, "spore_stalks" + _suffix, (lambda s=6200 + _k, l=_layout: _stalks(s, l, MOSS, MOSS_STALK, GLOW_MOSS)), glow=GLOW_MOSS)
    register(PAINTERS, "frost_spore_stalks" + _suffix,
             (lambda s=6200 + _k, l=_layout: _stalks(s, l, FROST, FROST_STALK, GLOW_FROST)), glow=GLOW_FROST)


# ------------------------------------------------------------------------------------------------ claw marks
# A gouge: its lit lip (fresh rock dust, pale) on the upper left of the groove, the groove itself dark; the faint ones
# are older marks, worn to a dull line. Neutral greys only, so they read on deepslate, tuff, band stone and asurine.
CLAW = {"l": "#A9A9A3", "m": "#7A7A78", "g": "#1E1E22", "o": "#3A3A40", "p": "#C4C4BE"}


def _gouge(px, pts, faint=False):
    """One claw's gouge along integer points: the groove, its pale lip to the left, both thinning at the ends."""
    n = len(pts)
    for i, (x, y) in enumerate(pts):
        end = i < 1 or i >= n - 1
        put(px, x, y, CLAW["o"] if faint else CLAW["g"])
        if not end:
            put(px, x - 1, y, CLAW["m"] if faint else CLAW["l"] if 1 < i < n - 2 else CLAW["m"])


def _line(x0, y0, x1, y1, bend=0.0):
    """Integer points from (x0, y0) to (x1, y1), bowed sideways by bend pixels at the middle."""
    n = int(max(abs(x1 - x0), abs(y1 - y0))) + 1
    out = []
    for i in range(n):
        t = i / max(1, n - 1)
        x = x0 + (x1 - x0) * t + bend * math.sin(math.pi * t)
        y = y0 + (y1 - y0) * t
        p = (int(round(x)), int(round(y)))
        if not out or out[-1] != p:
            out.append(p)
    return out


def _claws(variant):
    img = blank()
    px = img.load()
    if variant == 0:      # three long rakes, down and to the right
        for k in range(3):
            _gouge(px, _line(3 + 4 * k, 1, 6 + 4 * k, 14, bend=-0.8))
    elif variant == 1:    # four short ones, straight down, a hand's width
        for k, (top, bot) in enumerate(((3, 11), (2, 12), (3, 12), (5, 11))):
            _gouge(px, _line(3 + 3 * k, top, 3 + 3 * k + 1, bot))
    elif variant == 2:    # a fresh set over an older, fainter set at another slant
        for k in range(3):
            _gouge(px, _line(1 + 4 * k, 12, 7 + 4 * k, 4), faint=True)
        for k in range(3):
            _gouge(px, _line(4 + 4 * k, 2, 5 + 4 * k, 14, bend=0.6))
    else:                 # three that hook at the end, the claws lifting off, with chips knocked out where they bit
        for k in range(3):
            pts = _line(3 + 4 * k, 2, 4 + 4 * k, 11) + [(5 + 4 * k, 12), (6 + 4 * k, 13)]
            _gouge(px, pts)
            put(px, 2 + 4 * k, 1, CLAW["p"])
            put(px, 4 + 4 * k, 1, CLAW["m"])
    return img


for _k in range(4):
    register(PAINTERS, "claw_marks" + ("" if _k == 0 else f"_{_k + 1}"), (lambda v=_k: _claws(v)))


# ------------------------------------------------------------------------------------------------ shed skins
def _scales(px, mask, rng):
    """Fills a mask (set of pixels) with papery skin: a lattice of scale outlines, a lit fold or two, ghost spots."""
    for (x, y) in mask:
        edge = any((x + dx, y + dy) not in mask for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        if edge:
            put(px, x, y, SKIN["e"] if rng.random() < 0.7 else SKIN["a"])
            continue
        lattice = (x + 2 * (y // 2)) % 3 == 0 and y % 2 == 0
        c = SKIN["a"] if lattice else SKIN["c"] if (x * 7 + y * 3) % 5 else SKIN["b"]
        put(px, x, y, c)


def _skin(variant):
    rng = random.Random(6300 + variant)
    img = blank()
    px = img.load()
    if variant == 0:
        # a crumpled sheet off the back: torn round its edge, holed, a fold across it, the spots' faint ghosts
        mask = set()
        for y in range(1, 15):
            for x in range(1, 15):
                d = math.hypot((x - 7.5) / 6.6, (y - 7.8) / 6.0) + 0.16 * math.sin(x * 1.7 + y * 0.9) + rng.uniform(-0.06, 0.06)
                if d < 1.0:
                    mask.add((x, y))
        for hx, hy in ((5, 6), (10, 9), (6, 11)):
            mask.discard((hx, hy))
            mask.discard((hx + 1, hy))
        _scales(px, mask, rng)
        for x in range(3, 13):
            if (x, 7 + x // 5) in mask:
                put(px, x, 7 + x // 5, SKIN["h"])
                if (x, 8 + x // 5) in mask:
                    put(px, x, 8 + x // 5, SKIN["e"])
        for x, y in ((4, 4), (8, 3), (11, 5), (9, 12)):
            if (x, y) in mask:
                put(px, x, y, SKIN["s"])
    elif variant == 1:
        # a foot, shed whole like a glove: the sole, four splayed toes and the cuff where it tore from the leg
        mask = set()
        for y in range(7, 13):
            for x in range(4, 12):
                if math.hypot((x - 7.5) / 4.2, (y - 9.8) / 3.2) < 1.0:
                    mask.add((x, y))
        for (x0, y0, dx, dy, n) in ((4, 8, -1, -1, 4), (6, 7, -0.3, -1, 5), (9, 7, 0.3, -1, 5), (11, 8, 1, -1, 4)):
            for i in range(n):
                x, y = int(round(x0 + dx * i)), int(round(y0 + dy * i))
                mask.add((x, y))
                if i < n - 1:
                    mask.add((x + 1, y))
        for y in range(12, 16):
            for x in range(6, 10):
                mask.add((x, y))
        _scales(px, mask, rng)
        for (x0, y0, dx, dy, n) in ((4, 8, -1, -1, 4), (6, 7, -0.3, -1, 5), (9, 7, 0.3, -1, 5), (11, 8, 1, -1, 4)):
            x, y = int(round(x0 + dx * (n - 1))), int(round(y0 + dy * (n - 1)))
            put(px, x, y, SKIN["k"])                     # the claw's little cap
        for x in range(6, 10):
            put(px, x, 15, SKIN["e"] if x % 2 else SKIN["k"])   # the torn cuff
    else:
        # a length of tail skin, a tube flattened as it dried, tapering to its tip and ringed with scale rows
        pts = []
        for i in range(30):
            t = i / 29
            pts.append((1.5 + 13 * t, 12.5 - 9 * t + 2.5 * math.sin(math.pi * t)))
        mask = set()
        for i, (cx, cy) in enumerate(pts):
            w = 2.6 * (1 - i / 34)
            for y in range(int(cy - w) - 1, int(cy + w) + 2):
                for x in range(int(cx - w) - 1, int(cx + w) + 2):
                    if 0 <= x < 16 and 0 <= y < 16 and math.hypot(x + 0.5 - cx, y + 0.5 - cy) < w:
                        mask.add((x, y))
        _scales(px, mask, rng)
        for i, (cx, cy) in enumerate(pts):
            if i % 5 == 2:
                x, y = int(cx), int(cy)
                if (x, y) in mask:
                    put(px, x, y, SKIN["e"])                 # a ring of scales
            if i % 7 == 3:
                x, y = int(cx), int(cy) - 1
                if (x, y) in mask:
                    put(px, x, y, SKIN["h"])
    return img


for _k in range(3):
    register(PAINTERS, "shed_skin" + ("" if _k == 0 else f"_{_k + 1}"), (lambda v=_k: _skin(v)))


# ------------------------------------------------------------------------------------------------ the bone heap
# the shadows between heaped bones: a cool near-black, never brown; SHADOW is the shadow a bone casts on what lies under it
GAP = ("#323236", "#3E3E42", "#4A4A4E")
SHADOW = "#242428"


def _stamp(px, cells):
    """Lays a bone on the heap's top: its shadow first, a pixel down and to the right of it, falling over whatever lies
    under it, then the bone itself. cells: (x, y, colour); wraps, so the tile tiles."""
    own = {(x % 16, y % 16) for x, y, _ in cells}
    for x, y, _ in cells:
        if ((x + 1) % 16, (y + 1) % 16) not in own:
            put_wrap(px, x + 1, y + 1, SHADOW)
    for x, y, c in cells:
        put_wrap(px, x, y, c)


def _bone_cells(x0, y0, a, n):
    """A long bone n long from (x0, y0) at angle a: a shaft two wide (lit along one edge) and a knuckled end at each
    end, a pixel wider than the shaft each side, so it reads as a bone and not a stick."""
    dx, dy = math.cos(a), math.sin(a)
    nx, ny = -dy, dx
    cells = {}
    for i in range(n):
        x, y = x0 + dx * i, y0 + dy * i
        cells[(int(round(x)), int(round(y)))] = BONE["b"]
        cells[(int(round(x + nx)), int(round(y + ny)))] = BONE["c"]
    for t in (0, n - 1):
        x, y = x0 + dx * t, y0 + dy * t
        out = -1 if t == 0 else 1
        for k, c in ((-1, "a"), (0, "b"), (1, "c"), (2, "b")):
            cells[(int(round(x + nx * k)), int(round(y + ny * k)))] = BONE[c]
            cells[(int(round(x + nx * k + dx * out)), int(round(y + ny * k + dy * out)))] = BONE["a" if k in (-1, 2) else c]
    return [(x, y, c) for (x, y), c in cells.items()]


def _pile_top(seed):
    """The heap's top: three long bones dropped across each other, a rib under them and a vertebra, each casting its
    shadow on what it lies over and on the dark between them, so every bone reads on its own from a few blocks away
    (0.28.6: a tile packed with small pieces read as pale gravel). A heap is many blocks of these, three looks each
    turned its own way; it tiles."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    for y in range(16):
        for x in range(16):
            put(px, x, y, GAP[0] if rng.random() < 0.55 else GAP[1])
    # a rib underneath, its curve dimmer, in the others' shade
    a = rng.uniform(0, 2 * math.pi)
    cx, cy, r = rng.uniform(0, 16), rng.uniform(0, 16), rng.uniform(4.5, 6)
    rib = []
    for i in range(25):
        t = a + 1.7 * i / 24
        rib.append((int(round(cx + r * math.cos(t))), int(round(cy + r * math.sin(t))), BONE["a"]))
        rib.append((int(round(cx + (r - 1) * math.cos(t))), int(round(cy + (r - 1) * math.sin(t))), BONE["d"]))
    _stamp(px, rib)
    # three long bones, spread over the tile and crossed at wide angles
    base = rng.uniform(0, math.pi)
    spots = [(3, 4), (10, 7), (5, 12)]
    rng.shuffle(spots)
    for k, (sx, sy) in enumerate(spots):
        ang = base + k * math.pi / 3 + rng.uniform(-0.25, 0.25)
        n = rng.randint(8, 11)
        x0 = sx + rng.uniform(-1.5, 1.5) - math.cos(ang) * n / 2
        y0 = sy + rng.uniform(-1.5, 1.5) - math.sin(ang) * n / 2
        _stamp(px, _bone_cells(x0, y0, ang, n))
    # a vertebra on top and two chips
    vx, vy = rng.randrange(16), rng.randrange(16)
    _stamp(px, [(vx + ox, vy + oy, BONE[c]) for ox, oy, c in
                ((0, 0, "c"), (1, 0, "b"), (2, 0, "a"), (0, 1, "b"), (1, 1, "k"), (2, 1, "a"), (0, 2, "a"), (1, 2, "a"),
                 (2, 2, "d"), (-1, 1, "d"), (3, 1, "d"), (1, -1, "b"))])
    for _ in range(2):
        x, y = rng.randrange(16), rng.randrange(16)
        _stamp(px, [(x, y, BONE["a"]), (x + 1, y, BONE["b"])])
    return img


def _pile_side():
    """The heap's side: bones lying along it and their ends seen end on, packed in rows, darker toward the bottom; the
    bottom rows show for a low pile (its model takes the side's lower part)."""
    rng = random.Random(6401)
    img = blank()
    px = img.load()
    for y in range(16):
        for x in range(16):
            put(px, x, y, GAP[0] if rng.random() < 0.5 or y > 13 else GAP[1])
    for y0, x0, n in ((1, 0, 7), (2, 9, 6), (5, 3, 9), (8, 0, 5), (9, 8, 8), (12, 2, 10), (14, 11, 5)):
        for i in range(n):
            x = (x0 + i) % 16
            put(px, x, y0, BONE["c"] if i % 5 else BONE["b"])
            put(px, x, y0 + 1, BONE["a"] if y0 < 12 else BONE["d"])
    for x, y in ((12, 4), (7, 10), (14, 13), (1, 5), (5, 14)):        # ends seen end on: a ring with a dark middle
        for ox, oy, c in ((0, 0, "c"), (1, 0, "b"), (0, 1, "b"), (1, 1, "k")):
            put_wrap(px, x + ox, y + oy, BONE[c])
    return img


register(PAINTERS, "bone_pile_top", lambda: _pile_top(6400))
register(PAINTERS, "bone_pile_top_2", lambda: _pile_top(6402))
register(PAINTERS, "bone_pile_top_3", lambda: _pile_top(6403))
register(PAINTERS, "bone_pile_side", _pile_side)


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
