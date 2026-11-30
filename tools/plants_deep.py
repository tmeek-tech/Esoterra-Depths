"""Plant and crystal textures of the Deep Gardens and the Basalt Galleries (vegetation rework, part B).

Same rules as tools/plants.py: 16 by 16, vanilla style, colours from Taran's pictures, drawn with the shared helpers
there (register a painter with plants.register(PAINTERS, name, painter, glow=[...]) to give it a glow overlay).
textures.py merges this file after plants.py, so a painter here may repaint a plant of plants.py.

Of the old Deep Gardens' plants (Lantern Lake's and the Ember Gardens') only the pool pearls are left: the others left
the game in 0.26.2 (Taran: "Can you remove the Deep Gardens plants that aren't used anymore?"), no world having grown
them since the vent field (0.18.10), whose own plants are tools/plants_vent.py's. The pearls glow on the upper caves'
pool beds, and the amber shards, drawn here too, in the Wasteland's rock.
"""
import random
from plants import blank, register, put, put_wrap, stamp, bezier, prisms, speckle_sheet
from plants_upper import variants

PAINTERS = {}


# ------------------------------------------------------------------------------------------------ pool pearls, amber
# Pool pearls: the turquoise glow from under the water in lantern_lake.jpg (the shallows) and ember_gardens.jpg (the
# terrace pools). Under the shader only an emissive bed keeps the water turquoise.
PEARL = ["#2E6F8A", "#3F9DB5", "#7FD6E6", "#B4EEF6"]   # turquoise, hue 187-198: nothing green
PEARL_GLINT = "#E6FBFF"


def _pool_pearls(v):
    """Round glassy beads lying apart on the bed: 2x2 and single beads, pale above left and dark below right, some
    with a white glint, kept at least a pixel apart (round the tile's edges) so they read as beads, not a crust."""
    rng = random.Random(4810 + v)
    img = blank()
    px = img.load()
    taken = set()
    beads, want = 0, (26 if v == 1 else 30)
    for _ in range(800):
        if beads >= want:
            break
        x, y = rng.randrange(16), rng.randrange(16)
        big = rng.random() < 0.6
        cells = [(x, y), (x + 1, y), (x, y + 1), (x + 1, y + 1)] if big else [(x, y)]
        ring = {((cx + dx) % 16, (cy + dy) % 16) for cx, cy in cells for dx in (-1, 0, 1) for dy in (-1, 0, 1)}
        if ring & taken:
            continue
        taken |= {(cx % 16, cy % 16) for cx, cy in cells}
        if big:
            put_wrap(px, x, y, PEARL[3])
            put_wrap(px, x + 1, y, PEARL[2])
            put_wrap(px, x, y + 1, PEARL[2])
            put_wrap(px, x + 1, y + 1, PEARL[1] if rng.random() < 0.5 else PEARL[0])
            if rng.random() < 0.5:
                put_wrap(px, x, y, PEARL_GLINT)
        else:
            put_wrap(px, x, y, PEARL[rng.choice((1, 2, 2, 3))])
        beads += 1
    return img


for _k in (1, 2):
    register(PAINTERS, variants("pool_pearls", 2)[_k - 1], (lambda k=_k: _pool_pearls(k)),
             glow=["#7FD6E6", "#B4EEF6", PEARL_GLINT])


# Amber shard: gold specks in the walls of the picture, grown into small clusters of amber crystal.
AMBER_SHARD = {"dark": "#83531D", "left": "#A36024", "right": "#E0A55C", "edge": "#F5B964", "tip": "#FFE0A0"}
AMBER_GLOW = ["#F5B964", "#FFE0A0"]


def _amber_shard(v):
    img = blank()
    px = img.load()
    prisms(px, [(3, 2, 6, -1), (6, 3, 9, 0), (11, 2, 7, 1)] if v == 1 else [(4, 3, 8, -1), (9, 3, 10, 0), (13, 2, 4, 1)],
           AMBER_SHARD)
    return img


register(PAINTERS, "amber_shard", lambda: _amber_shard(1), glow=AMBER_GLOW)
register(PAINTERS, "amber_shard_2", lambda: _amber_shard(2), glow=AMBER_GLOW)


# ------------------------------------------------------------------------------------------------ Basalt Galleries
# basalt_galleries.jpg: basalt greys (#241C1B to #71605E), lava-lit rims and glowing cracks (#AD4A22 to #F9913A), gold
# flecks in the rock. Sparse growth that likes the heat.
CHAR = ["#241C1B", "#372B2A", "#564847", "#71605E"]
EMBER = ["#AD4A22", "#CF5C28", "#EC7937", "#F9913A", "#FFC266"]
EMBER_GLOW = ["#EC7937", "#F9913A", "#FFC266"]


# Cinder bloom: a charred stalk with a cup of glowing petals, cracked like embers (one bloom, or two small ones).
BLOOM_BIG = ["a.b.a",
             "abcba",
             "bcdcb",
             ".beb.",
             "..a.."]
BLOOM_SMALL = ["a.a",
               "bdb",
               ".a."]
BLOOM_COLOURS = {"a": EMBER[1], "b": EMBER[2], "c": EMBER[3], "d": EMBER[4], "e": EMBER[0]}
# (bloom, its top left corner, the stalk's foot column, the stalk's bend)
CINDER = {1: [(BLOOM_BIG, (5, 2), 7, (6, 10))],
          2: [(BLOOM_SMALL, (2, 6), 7, (5, 12)), (BLOOM_SMALL, (9, 2), 8, (8, 8))]}


def _cinder(v):
    img = blank()
    px = img.load()
    for bloom, (bx, by), foot, bend in CINDER[v]:
        top = (bx + len(bloom[0]) / 2, by + len(bloom) - 0.5)
        for i, (x, y) in enumerate(bezier((foot + 0.5, 15.5), bend, top, steps=40)):
            put(px, x, y, CHAR[1] if i % 3 else CHAR[2])
    # charred leaves at the foot, spiky
    stamp(px, 3, 11, ["c.......c.",
                      ".bc...cb..",
                      "..bbabb...",
                      "...aaa....",
                      "....a....."], {"a": CHAR[0], "b": CHAR[1], "c": CHAR[2]})
    for bloom, (bx, by), _, _ in CINDER[v]:
        stamp(px, bx, by, bloom, BLOOM_COLOURS)
    return img


register(PAINTERS, "cinder_bloom", lambda: _cinder(1), glow=EMBER_GLOW)
register(PAINTERS, "cinder_bloom_2", lambda: _cinder(2), glow=EMBER_GLOW)


# Ash fern: a grey fern, the colour of the basalt's ash, with embers caught on a few of its tips. Its fronds are solid
# feathers (leaflets on both sides at every step, shorter towards the tip), so they read against the rock.
ASH = ["#4E4240", "#71605E", "#8E7F7B", "#B3A7A2"]   # shade, leaflet, lit leaflet, pale edge
ASH_RACHIS = ("#372B2A", "#443836")
ASH_FERNS = {
    1: [((7.5, 15.5), (5, 9), (3, 2)), ((8.5, 15.5), (11, 9), (12, 2)), ((7.5, 15.5), (3, 13), (1, 9)),
        ((8.5, 15.5), (13, 13), (15, 10))],
    2: [((7.5, 15.5), (6, 9), (5, 1)), ((8.5, 15.5), (11, 10), (13, 4)), ((7.5, 15.5), (3, 12), (1, 6))],
}
ASH_EMBERS = {1: [0, 1], 2: [0, 2]}   # the fronds whose tips hold an ember


def _ash_fern(v):
    img = blank()
    px = img.load()
    for k, (base, ctrl, tip) in enumerate(ASH_FERNS[v]):
        pts = bezier(base, ctrl, tip, steps=60)
        n = len(pts)
        for i, (x, y) in enumerate(pts):
            put(px, x, y, ASH_RACHIS[0] if i < n / 2 else ASH_RACHIS[1])
        for i in range(int(n * 0.25), n - 1):
            x, y = pts[i]
            dx, dy = pts[i + 1][0] - x, pts[i + 1][1] - y
            t = i / n
            reach = 2 if t < 0.7 else 1
            for side in (-1, 1):
                ox, oy = -dy * side, dx * side
                for r in range(1, reach + 1):
                    upper = oy < 0 or (oy == 0 and ox < 0)       # the side facing up (or left) catches the light
                    c = ASH[3] if r == reach and upper else ASH[2] if upper else ASH[1] if r == 1 else ASH[0]
                    put(px, x + ox * r, y + oy * r + (1 if r == 2 else 0), c)
        tx, ty = pts[-1]
        put(px, tx, ty, EMBER[2] if k in ASH_EMBERS[v] else ASH[3])
    return img


register(PAINTERS, "ash_fern", lambda: _ash_fern(1), glow=[EMBER[2]])
register(PAINTERS, "ash_fern_2", lambda: _ash_fern(2), glow=[EMBER[2]])


# Smoulder lichen: a dark crust on the basalt with glowing cracks running through it; a sheet that tiles.
def _smoulder(v):
    rng = random.Random(4900 + v)
    img = speckle_sheet(4900 + v, 0, 1.1, 2.3, ["#241C1B", "#2D2525", "#372B2A"], coverage=0.46 if v == 1 else 0.38)
    px = img.load()
    for _ in range(4 if v == 1 else 3):  # cracks: short zigzags inside the crust, brightest in the middle
        x, y = rng.randrange(16), rng.randrange(16)
        dx = rng.choice((-1, 1))
        n = rng.randrange(4, 7)
        for k in range(n):
            if px[x % 16, y % 16][3]:
                put_wrap(px, x, y, EMBER[3] if 0 < k < n - 1 and k % 2 else EMBER[2] if 0 < k < n - 1 else EMBER[1])
            if rng.random() < 0.6:
                x += dx
            else:
                y += 1
    return img


register(PAINTERS, "smoulder_lichen", lambda: _smoulder(1), glow=[EMBER[2], EMBER[3]])
register(PAINTERS, "smoulder_lichen_2", lambda: _smoulder(2), glow=[EMBER[2], EMBER[3]])
