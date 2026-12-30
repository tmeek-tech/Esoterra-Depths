"""The caves close under the wet lands (0.49.3): the Foxfire Hollows under the swamps and the Riverworn Caves along the rivers.

Their blocks: textures, models and block states (gen_data.BLOCKS' kind "element", each with a maker below).

  peat            what a swamp has buried of itself, under the hollows' ceilings and down their walls: lying layers of dark
                  brown, a pale root in them here and there
  river marble    the rivers' rock, polished by the water: grey-blue, in a pale and a dark shade besides, all three with the
                  same broad soft hollows, so that a wall's bands run into each other
  foxfire         the glow of rotting wood: small fan-shaped caps on a wall in a net of glowing threads, upright ones on a
                  floor, threads and buttons under a ceiling, in a pale yellow-green (never cyan)
  river crowfoot  the river water-crowfoot (Ranunculus fluitans) as it might grow in the dark: small white stars on the
                  water, lit light blue from within, their green strands trailing under them
  trickle         a film of water running down a wall, animated, in the colour of the biome's water

Everything here is deterministic: the pictures only change when this file does.
"""
import math
import random

from PIL import Image

from element_blocks import ref, template

SIDES = ("north", "east", "south", "west")


def lit(light):
    """What a face carries that glows by itself, as bright as this block light."""
    return {"forge_data": {"block_light": light, "ambient_occlusion": False}}


# How bright foxfire's parts are: its rims the most, so that a cap stands out from its own shine, and none as bright as a lamp.
RIM_LIT, TOP_LIT, UNDER_LIT, STEM_LIT, NET_LIT = lit(14), lit(11), lit(12), lit(9), (lit(7), lit(12))


def hexc(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def blank():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


# =================================================================================================== rocks that tile
def _noise(rng, cx, cy):
    """Tileable value noise over the tile, cx by cy cells, in [0, 1)."""
    g = [[rng.random() for _ in range(cx)] for _ in range(cy)]
    out = [[0.0] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            fx, fy = x / 16 * cx, y / 16 * cy
            x0, y0 = int(fx), int(fy)
            tx, ty = fx - x0, fy - y0
            tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
            a = g[y0][x0] * (1 - tx) + g[y0][(x0 + 1) % cx] * tx
            b = g[(y0 + 1) % cy][x0] * (1 - tx) + g[(y0 + 1) % cy][(x0 + 1) % cx] * tx
            out[y][x] = a * (1 - ty) + b * ty
    return out


def _shade(fields, ramp, shares):
    """The fields in a ramp's shades. Every look has the same share of each shade, so none stands out of a wall."""
    ramp = [hexc(c) for c in ramp]
    out = []
    for f in fields:
        values = sorted(v for row in f for v in row)
        cuts, total = [], 0
        for s in shares[:-1]:
            total += s
            cuts.append(values[min(255, int(total / sum(shares) * 256))])
        img = blank()
        px = img.load()
        for y in range(16):
            for x in range(16):
                px[x, y] = ramp[sum(f[y][x] >= c for c in cuts)]
        out.append(img)
    return out


def _worn(rng):
    """Stone the water has polished: broad, lying hollows, each in shade under its upper lip and light along its lower one."""
    p, q = rng.random() * 2 * math.pi, rng.random() * 2 * math.pi
    drift, soft, fine = _noise(rng, 2, 3), _noise(rng, 4, 8), _noise(rng, 8, 16)
    out = [[0.0] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            a = 2 * math.pi * x / 16
            t = ((y + 1.2 * math.sin(a + p) + 0.7 * math.sin(2 * a + q) + 3 * (drift[y][x] - 0.5)) % 8) / 8
            out[y][x] = 0.4 * t ** 1.5 + 0.36 * soft[y][x] + 0.24 * fine[y][x]
    return out


def _bedded(rng):
    """Peat: matted clods, lying, and none so long that it could pass for the grain of wood."""
    a, b, c = _noise(rng, 4, 6), _noise(rng, 6, 9), _noise(rng, 10, 16)
    return [[0.36 * a[y][x] + 0.36 * b[y][x] + 0.28 * c[y][x] for x in range(16)] for y in range(16)]


MARBLE = {
    "pale_river_marble": ("#99A5AC", "#A8B2B7", "#B6BFC2", "#C3CACB", "#D2D7D6"),
    "river_marble": ("#76818A", "#838E95", "#909A9F", "#9DA6A9", "#ADB4B5"),
    "dark_river_marble": ("#535E69", "#5F6A74", "#6B767F", "#77828A", "#879097"),
}
MARBLE_LOOKS = 4
PEAT = ("#271D17", "#30241C", "#392B21", "#433327", "#4F3D2F")
PEAT_LOOKS = 4
_ROOT, _ROOT_END, _UNDER = hexc("#6B5744"), hexc("#574636"), hexc("#221914")


def _peat():
    looks = _shade([_bedded(random.Random(4931 * 17 + k)) for k in range(PEAT_LOOKS)], PEAT, (16, 27, 30, 19, 8))
    # the roots and reeds that made it, lying in its layers: one or two to a tile, off its edges
    for k, img in enumerate(looks):
        rng = random.Random(880 + k)
        px = img.load()
        for y in rng.sample((2, 5, 8, 11, 13), 1 + k % 2):
            n = rng.randint(2, 4)
            x = rng.randint(1, 14 - n)
            step = rng.choice((0, 0, 1))
            for i in range(n):
                yy = y + (step if i >= n // 2 else 0)
                px[x + i, yy] = _ROOT_END if i in (0, n - 1) else _ROOT
                if i % 3 != 2:
                    px[x + i, yy + 1] = _UNDER
    return looks


def names(bid, n):
    return [bid] + [f"{bid}_{k}" for k in range(2, n + 1)]


PAINTERS = {}
for _k, _img in enumerate(_peat()):
    PAINTERS["block/" + names("peat", PEAT_LOOKS)[_k]] = lambda img=_img: img.copy()
_worn_fields = [_worn(random.Random(13 + k)) for k in range(MARBLE_LOOKS)]
for _bid, _ramp in MARBLE.items():
    for _k, _img in enumerate(_shade(_worn_fields, _ramp, (8, 24, 37, 23, 8))):
        PAINTERS["block/" + names(_bid, MARBLE_LOOKS)[_k]] = lambda img=_img: img.copy()


# =========================================================================================================== foxfire
# The caps' skin: olive where it is old, against the rock, paler to a rim that glows.
FOX = {"o": "#3A3F24", "d": "#525E33", "m": "#768E4B", "l": "#A2C466", "g": "#CBEA8C", "h": "#EBFBC6"}
FOX_GLOW = {FOX[k] for k in "lgh"}
FOX_STEM = ("#8F9A6C", "#6F7A50")
# The caps on a wall by size: how wide, how deep, how thick, where in the picture their tops lie. Drawn from the rock out.
CAPS = {"l": (7, 4, 1.5, (0, 0)), "m": (5, 3, 1.2, (8, 0)), "s": (3, 2, 1, (13, 0))}
TOPS = {"l": ("odmmmdo", "dmlllmd", "mlggglm", ".lghgl."),
        "m": ("odmdo", "mlgll", ".ghg."), "s": ("mlm", "ghg")}
UNDERS = {"l": ("mdmdmdm", "lmlmlml", "glglglg", ".ghghg."), "m": ("mdmdm", "lmlml", ".glg."), "s": ("mlm", "glg")}
RIM = ("gghgghgghgghgg", "lmllmllmllmllm")
# A floor's bonnets: a bell of a cap four or three wide over a thin stem: the cap's top, its side, the stem.
BELLS = {4: ((0, 10), (4, 10)), 3: ((8, 10), (11, 10))}
BELL_TOP = {4: ("lmml", "mddm", "mdom", "lmml"), 3: ("lml", "mdm", "lml")}
BELL_SIDE = {4: ("lmml", "ghgg"), 3: ("lml", "ggh")}


def foxfire():
    img = blank()
    px = img.load()

    def stamp(x, y, rows):
        for dy, row in enumerate(rows):
            for dx, ch in enumerate(row):
                if ch != ".":
                    px[x + dx, y + dy] = hexc(FOX[ch])

    for size, (_, _, _, (x, y)) in CAPS.items():
        stamp(x, y, TOPS[size])
        stamp(x, y + 5, UNDERS[size])
    for size, (top, side) in BELLS.items():
        stamp(*top, BELL_TOP[size])
        stamp(*side, BELL_SIDE[size])
    for y in range(10, 16):
        px[14, y], px[15, y] = hexc(FOX_STEM[0]), hexc(FOX_STEM[1])
    # the rims' strip has a picture of its own at the foot
    stamp(0, 14, RIM)
    return img


THREADS = ("#3F4C29", "#5E7338", "#8FB054", "#C4E588")
THREAD_GLOW = {THREADS[2], THREADS[3]}
THREAD_LOOKS = 3


def threads(look):
    """The threads it lives by, creeping over the wood: a few from near the middle, forking as they go out and thinning."""
    rng = random.Random(7700 + look)
    img = blank()
    px = img.load()
    start = [(8 + rng.uniform(-1.5, 1.5), 8 + rng.uniform(-1.5, 1.5), a + rng.uniform(-.35, .35), 0)
             for a in [2 * math.pi * k / 5 for k in range(5)]]
    grid = {}
    while start:
        x, y, a, n = start.pop()
        bend = rng.uniform(-.16, .16)
        for k in range(rng.randint(5, 9)):
            i, j = int(x), int(y)
            if not (0 <= i < 16 and 0 <= j < 16):
                break
            tone = 3 if n + k < 3 else 2 if n + k < 9 else 1
            grid[(i, j)] = max(grid.get((i, j), 0), tone)
            a += bend + rng.uniform(-.12, .12)
            x, y = x + math.cos(a), y + math.sin(a)
        else:
            if n < 14:
                start.append((x, y, a + rng.uniform(.3, .7), n + 6))
                start.append((x, y, a - rng.uniform(.3, .7), n + 6))
    for (i, j), tone in grid.items():
        px[i, j] = hexc(THREADS[tone])
    # knots where they thicken
    for (i, j), tone in grid.items():
        if tone == 1 and rng.random() < .12:
            px[i, j] = hexc(THREADS[2])
    return img


def foxfire_item():
    """Three of its caps on a bit of rotten wood."""
    rows = ["................",
            "................",
            "......mmm.......",
            "....mmlllmm.....",
            "...mllllllgg....",
            "...gghgghggh....",
            "....lmlmlml.....",
            ".........mmmm...",
            "..mmm...mllllg..",
            ".mllllg.gghgghg.",
            ".gghgghg.lmlml..",
            "..lmlml.oo......",
            "...ooooooWWooo..",
            "..oWWooWWWWoWWo.",
            "...WWWWoo.oWWo..",
            "................"]
    colours = dict(FOX, o="#2F241C", W="#4A392C")
    img = blank()
    px = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = hexc(colours[ch])
    return img


# The caps of each look on a wall: (middle across, the height of its top, size). They stand in steps, as brackets do.
WALL_LOOKS = [[(5.5, 12.5, "l"), (10.5, 9.5, "m"), (4, 7.5, "s"), (8.5, 5, "l"), (12.5, 3.5, "s")],
              [(10, 13, "m"), (5.5, 10.5, "m"), (11.5, 8, "l"), (3.5, 5.5, "s"), (7.5, 3.5, "m")],
              [(4, 13.5, "s"), (9, 11, "l"), (13, 7, "s"), (5, 6.5, "l"), (10.5, 3, "m")],
              [(12, 12, "s"), (6.5, 9, "l"), (12, 5.5, "m"), (4, 3.5, "s")]]
# The bonnets of each look on a floor: (x, z, the stem's height, the cap's width, lean).
FLOOR_LOOKS = [[(6, 6, 6, 4, None), (10.5, 8, 4, 3, ("z", -22.5)), (5, 11, 3, 3, ("x", 22.5)), (11, 12, 2, 3, None)],
               [(9, 7, 7, 4, ("x", -22.5)), (5, 9, 4, 3, None), (11, 11, 3, 3, ("z", -22.5))],
               [(5, 5, 5, 3, ("z", 22.5)), (8.5, 10, 6, 4, None), (12, 6, 3, 3, None), (4, 12, 2, 3, None), (12, 12, 4, 3, ("x", 22.5))]]
# The buttons of each look under a ceiling: (x, z, width, how far they hang).
CEILING_LOOKS = [[(5, 6, 2, 2), (10, 9, 3, 3), (7, 12, 1, 1), (12, 4, 1, 2)], [(8, 7, 3, 2), (4, 11, 2, 3), (12, 11, 1, 2)],
                 [(6, 9, 2, 3), (11, 6, 2, 2), (3, 4, 1, 1), (9, 13, 2, 1)]]


def _r(v):
    return round(v, 3)


def _wall_cap(x, y, size):
    """A cap out of the wall to the south (z 16), in two steps so that it is round from above: its top and underside, and
    the rim."""
    w, d, h, (u, v) = CAPS[size]
    els = []
    for a, b, inset in ((0, d - 1, 0), (d - 1, d, 1)):  # from the rock out
        x0, x1 = x - w / 2 + inset, x + w / 2 - inset
        z0, z1 = 16 - b, 16 - a
        els.append({"from": [_r(x0), _r(y - h), _r(z0)], "to": [_r(x1), _r(y), _r(z1)], "shade": False, "faces": {
            # the picture runs from the rock (its first row) out
            "up": dict({"uv": [u + w - inset, v + b, u + inset, v + a], "texture": "#caps"}, **TOP_LIT),
            "down": dict({"uv": [u + inset, v + 5 + b, u + w - inset, v + 5 + a], "texture": "#caps"}, **UNDER_LIT),
            "north": dict({"uv": [u % 8 + inset, 14, u % 8 + w - inset, 16], "texture": "#caps"}, **RIM_LIT),
            "east": dict({"uv": [0, 14, b - a, 16], "texture": "#caps"}, **RIM_LIT),
            "west": dict({"uv": [0, 14, b - a, 16], "texture": "#caps"}, **RIM_LIT)}})
    return els


def _net(face, texture="#threads"):
    """The threads' sheet against one side of the block, drawn a little lit."""
    at = {"south": ([0, 0, 15.9], [16, 16, 15.9], "north"), "up": ([0, 15.9, 0], [16, 15.9, 16], "down"), "down": ([0, .1, 0], [16, .1, 16], "up")}[face]
    return [{"from": at[0], "to": at[1], "shade": False, "faces": {at[2]: dict({"uv": [0, 0, 16, 16], "texture": texture}, **light)}}
            for texture, light in ((texture, NET_LIT[0]), ("#threads_glow", NET_LIT[1]))]


def _bonnet(x, z, h, w, lean):
    (tu, tv), (su, sv) = BELLS[w]
    side = lambda y0, y1: {"uv": [su, sv + y0, su + w, sv + y1], "texture": "#caps"}
    els = [{"from": [x - .5, 0, z - .5], "to": [x + .5, h, z + .5], "shade": False,
            "faces": {f: dict({"uv": [14, 10, 15, 16], "texture": "#caps"}, **STEM_LIT) for f in SIDES}},
           {"from": [x - w / 2, h - 1, z - w / 2], "to": [x + w / 2, h + 1, z + w / 2], "shade": False,
            "faces": dict({f: dict(side(0, 2), **RIM_LIT) for f in SIDES},
                          up=dict({"uv": [tu, tv, tu + w, tv + w], "texture": "#caps"}, **TOP_LIT),
                          down=dict({"uv": [0, 5, w, 5 + w], "texture": "#caps"}, **UNDER_LIT))},
           {"from": [x - w / 2 + 1, h + 1, z - w / 2 + 1], "to": [x + w / 2 - 1, h + 2, z + w / 2 - 1], "shade": False,
            "faces": dict({f: dict({"uv": [su + 1, sv, su + w - 1, sv + 1], "texture": "#caps"}, **TOP_LIT) for f in SIDES},
                          up=dict({"uv": [tu + 1, tv + 1, tu + w - 1, tv + w - 1], "texture": "#caps"}, **TOP_LIT))}]
    if lean:
        for el in els:
            el["rotation"] = {"origin": [x, 0, z], "axis": lean[0], "angle": lean[1]}
    return els


def _button(x, z, w, h):
    return {"from": [x - w / 2, 16 - h, z - w / 2], "to": [x + w / 2, 16, z + w / 2], "shade": False,
            "faces": dict({f: dict({"uv": [2, 14, 2 + w, 14 + min(2, h)], "texture": "#caps"}, **UNDER_LIT) for f in SIDES},
                          down=dict({"uv": [2, 8, 2 + w, 8 + min(w, 1)], "texture": "#caps"}, **RIM_LIT))}


def _growth(elements):
    return {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"particle": "#caps"}, "elements": elements}


# ==================================================================================================== river crowfoot
LEAF = {"a": "#24402F", "b": "#2F573C", "c": "#3F6F49", "d": "#578A58"}
PETAL = {"p": "#A9CBF7", "q": "#CFE2FC", "w": "#F1F7FF", "y": "#F3E08E"}
PETAL_GLOW = {PETAL[k] for k in "pqwy"}
# a leaf on the water from above: three rounded lobes, notched to the stalk
LEAVES = [("..cd.", ".cddb", "ccd.a", ".cbab", "..ba."), (".cd..", "ddcb.", "c.dcb", "acbb.", ".ab.."), ("..dc..", ".ddcb.", "cd.cba", ".cbbb.", "..aa..")]
FLOWERS = {5: (".wq..", "wwqwp", "qqyqq", ".wqwp", ".q.p."), 4: (".wq.", "wyqp", "qwqw", ".p.."), 3: (".w.", "wyq", ".p.")}
FLOWER_AT = {5: (0, 0), 4: (6, 0), 3: (11, 0)}
CROWFOOT_LOOKS = 3
# where each look's leaves lie (x, y, which, quarter turns) and its flowers stand (x, z, size), in pixels
PADS = [[(1, 2, 0, 0), (9, 1, 1, 1), (4, 9, 2, 0), (11, 10, 0, 2)], [(2, 1, 2, 1), (9, 5, 0, 0), (1, 10, 1, 0), (8, 11, 1, 3)],
        [(5, 0, 1, 0), (0, 6, 0, 3), (10, 7, 2, 2), (4, 11, 0, 1)]]
STARS = [[(6.5, 5.5, 5), (12, 7.5, 4), (3.5, 12.5, 4), (9.5, 13.5, 3)], [(4.5, 7.5, 5), (11, 3.5, 4), (12.5, 12.5, 5), (7, 13, 3)],
         [(9.5, 5, 4), (3.5, 3.5, 3), (7, 10.5, 5), (13, 13, 4)]]


def _turned(rows, turn):
    for _ in range(turn):
        rows = ["".join(r[i] for r in reversed(rows)) for i in range(len(rows[0]))]
    return rows


def crowfoot_leaves(look):
    img = blank()
    px = img.load()
    for x, y, which, turn in PADS[look]:
        for dy, row in enumerate(_turned(list(LEAVES[which]), turn)):
            for dx, ch in enumerate(row):
                if ch != "." and 0 <= x + dx < 16 and 0 <= y + dy < 16:
                    px[x + dx, y + dy] = hexc(LEAF[ch])
    return img


def crowfoot_flowers():
    img = blank()
    px = img.load()
    for size, rows in FLOWERS.items():
        x, y = FLOWER_AT[size]
        for dy, row in enumerate(rows):
            for dx, ch in enumerate(row):
                if ch != ".":
                    px[x + dx, y + dy] = hexc(PETAL[ch])
    return img


def crowfoot_strands():
    """Its leaves under water: fine strands trailing, all leaning one way as in a slow stream."""
    img = blank()
    px = img.load()
    for n, (x0, length, lean, phase) in enumerate(((2, 9, 1.6, 0), (4, 14, 3.4, 1.1), (6, 11, 1.2, 2.3), (8, 16, 4.4, .4), (10, 12, 2.8, 3.0), (13, 8, 1.8, 1.9))):
        for y in range(length):
            t = y / 15
            x = int(round(x0 + lean * t * t + .8 * math.sin(4 * t + phase)))
            if 0 <= x < 16:
                px[x, y] = hexc(LEAF["c" if y < 4 else "b" if y < 10 else "a"])
            # a whorl of hairs here and there, up one side and down the other
            if (y + 2 * n) % 5 == 4 and 1 < y < length - 1:
                for side, dy in ((x - 1, 1), (x + 1, 0)):
                    if 0 <= side < 16 and y + dy < 16 and (n + y) % 2 == (side > x):
                        px[side, y + dy] = hexc(LEAF["d" if y < 8 else "b"])
    return img


def crowfoot_item():
    img = crowfoot_strands()
    out = blank()
    out.paste(img.crop((0, 0, 16, 9)), (0, 7))
    px = out.load()
    for x, y, which, turn in ((0, 5, 0, 0), (10, 6, 1, 1), (5, 7, 2, 0)):
        for dy, row in enumerate(_turned(list(LEAVES[which]), turn)):
            for dx, ch in enumerate(row):
                if ch != "." and x + dx < 16 and y + dy < 16:
                    px[x + dx, y + dy] = hexc(LEAF[ch])
    for x, y, size in ((1, 1, 5), (8, 2, 5), (6, 6, 4), (12, 7, 3)):
        for dy, row in enumerate(FLOWERS[size]):
            for dx, ch in enumerate(row):
                if ch != ".":
                    px[x + dx, y + dy] = hexc(PETAL[ch])
    return out


# The water's surface lies this far under the block over it.
_SURFACE = -1.78


def _crowfoot(look):
    def lying(x0, z0, x1, z1, y, uv, texture, light=None):
        face = {"uv": uv, "texture": texture}
        if light:
            face["forge_data"] = {"block_light": light, "ambient_occlusion": False}
        return {"from": [x0, y, z0], "to": [x1, y, z1], "shade": False, "faces": {"up": dict(face), "down": dict(face, uv=[uv[0], uv[3], uv[2], uv[1]])}}

    els = [lying(0, 0, 16, 16, _r(_SURFACE + .12), [0, 0, 16, 16], "#leaves")]
    for k, (x, z, size) in enumerate(STARS[look]):
        u, v = FLOWER_AT[size]
        h = size / 2
        els.append(dict(lying(_r(x - h), _r(z - h), _r(x + h), _r(z + h), _r(_SURFACE + .5 + .22 * k), [u, v, u + size, v + size], "#flowers", 15),
                        rotation={"origin": [x, _r(_SURFACE + .5), z], "axis": "y", "angle": (0, 22.5, -22.5, 45)[(k + look) % 4]}))
    # the strands under it, two sheets of them crossing
    for x, z, angle in ((8, 8, 22.5), (8, 8, -45)):
        face = {"uv": [0, 0, 16, 14], "texture": "#strands"}
        els.append({"from": [0, _r(_SURFACE - 14), z], "to": [16, _r(_SURFACE), z], "shade": False,
                    "rotation": {"origin": [x, 0, z], "axis": "y", "angle": angle}, "faces": {"north": dict(face), "south": dict(face)}})
    return {"ambientocclusion": False, "textures": {"particle": "#leaves"}, "elements": els}


# =========================================================================================================== trickle
TRICKLE_FRAMES = 16
# the runs: where each lies across the tile, how wide it is, how far it strays, and its turn in the straying
RUNS = [((3.2, 2.2, 1.1, .3), (8.8, 1.2, .8, 2.0), (12.6, 2.6, 1.2, 4.1)), ((3.2, 1.6, 1.5, .3), (8.8, 1.8, .5, 2.0), (12.6, 1.9, 1.7, 4.1))]


def _trickle_frame(look, t):
    """The film at one moment: the runs keep to their beds, and the light on them slides down."""
    img = blank()
    px = img.load()
    for n, (x0, wide, stray, phase) in enumerate(RUNS[look]):
        for y in range(16):
            a = 2 * math.pi * y / 16
            # both looks cross the tile's upper and lower edge at the same place
            mid = x0 + stray * (math.sin(a + phase) - math.sin(phase)) * .8 + .4 * math.sin(2 * a)
            w = wide * (1 + .25 * math.sin(a * 2 + phase * 3))
            for x in range(16):
                d = abs(x + .5 - mid) / (w / 2 + .35)
                if d > 1.25:
                    continue
                # ripples running down, a little slower at the sides
                s = math.sin(2 * math.pi * ((y - 16 * t) / 8 + .13 * n) + 1.4 * d) * .5 + .5 * math.sin(2 * math.pi * ((y - 16 * t) / 16) + 2.2 * n)
                glint = s > .72 and d < .8
                alpha = 225 if glint else 165 if d < .7 else 105
                v = 255 if glint else 214 if s > .2 else 186
                old = px[x, y]
                if alpha > old[3]:
                    px[x, y] = (v, v, v, alpha)
    return img


def trickle(look):
    img = Image.new("RGBA", (16, 16 * TRICKLE_FRAMES))
    for f in range(TRICKLE_FRAMES):
        img.paste(_trickle_frame(look, f / TRICKLE_FRAMES), (0, 16 * f))
    return img


TRICKLE_ANIMATION = {"animation": {"frametime": 2}}


# ============================================================================================================ makers
def rock(bid, opts):
    """A whole block in a few looks; layered rock, so never on its side, but turned half round."""
    models = {t: {"parent": "minecraft:block/cube_all", "textures": {"all": ref(t)}} for t in names(bid, opts["looks"])}
    return models, {"variants": {"": [dict({"model": ref(t)}, **({"y": y} if y else {})) for t in models for y in (0, 90, 180, 270)]}}, {"parent": ref(bid)}


def _fox_model(kind, k):
    return {"parent": template(f"foxfire_{kind}_{k}"), "render_type": "minecraft:cutout",
            "textures": dict({"caps": ref("foxfire")}, **({} if kind == "floor" else {
                "threads": ref(names("foxfire_threads", THREAD_LOOKS)[k % THREAD_LOOKS]),
                "threads_glow": ref(names("foxfire_threads", THREAD_LOOKS)[k % THREAD_LOOKS] + "_glow")}))}


def foxfire_block(bid, opts):
    """Foxfire by the face it grows on: caps out of a wall, bonnets on a floor, threads and buttons under a ceiling."""
    models, variants = {}, {}
    for kind, looks_ in (("wall", WALL_LOOKS), ("floor", FLOOR_LOOKS), ("ceiling", CEILING_LOOKS)):
        for k in range(len(looks_)):
            models[f"{bid}_{kind}_{k}"] = _fox_model(kind, k)
    quarter = lambda kind, looks_: [dict({"model": ref(f"{bid}_{kind}_{k}")}, **({"y": y} if y else {})) for k in range(len(looks_)) for y in (0, 90, 180, 270)]
    for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        variants[f"facing={f}"] = [dict({"model": ref(f"{bid}_wall_{k}")}, **({"y": y} if y else {})) for k in range(len(WALL_LOOKS))]
    variants["facing=up"] = quarter("floor", FLOOR_LOOKS)
    variants["facing=down"] = quarter("ceiling", CEILING_LOOKS)
    return models, {"variants": variants}, {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ref(bid).split(':')[0]}:item/{bid}"}}


def crowfoot_block(bid, opts):
    models = {f"{bid}_{k}": {"parent": template(f"{bid}_{k}"), "render_type": "minecraft:cutout",
                             "textures": {"leaves": ref(names(bid + "_leaves", CROWFOOT_LOOKS)[k]), "flowers": ref(bid + "_flowers"), "strands": ref(bid + "_strands")}}
              for k in range(CROWFOOT_LOOKS)}
    return models, {"variants": {"": [dict({"model": ref(m)}, **({"y": y} if y else {})) for m in models for y in (0, 90, 180, 270)]}}, \
        {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ref(bid).split(':')[0]}:item/{bid}"}}


def trickle_block(bid, opts):
    """The film on each wall it runs down (properties north, east, south and west), in two looks that run into each other."""
    models = {t: {"parent": template("trickle"), "render_type": "minecraft:translucent", "textures": {"water": ref(t)}} for t in names(bid, len(RUNS))}
    parts = []
    for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        parts.append({"when": {f: "true"}, "apply": [dict({"model": ref(m)}, **({"y": y} if y else {})) for m in models]})
    return models, {"multipart": parts}, {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ref(bid).split(':')[0]}:item/{bid}"}}


TEMPLATES = {
    **{f"foxfire_wall_{k}": _growth(_net("south") + [e for c in look for e in _wall_cap(*c)]) for k, look in enumerate(WALL_LOOKS)},
    **{f"foxfire_floor_{k}": _growth([e for b in look for e in _bonnet(*b)]) for k, look in enumerate(FLOOR_LOOKS)},
    **{f"foxfire_ceiling_{k}": _growth(_net("up") + [_button(*b) for b in look]) for k, look in enumerate(CEILING_LOOKS)},
    **{f"river_crowfoot_{k}": _crowfoot(k) for k in range(CROWFOOT_LOOKS)},
    "trickle": {"ambientocclusion": False, "textures": {"particle": "#water"}, "elements": [
        {"from": [0, 0, .3], "to": [16, 16, .3], "shade": False,
         "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#water", "tintindex": 0}, "north": {"uv": [16, 0, 0, 16], "texture": "#water", "tintindex": 0}}}]},
}

PAINTERS.update({
    "block/foxfire": foxfire, "item/foxfire": foxfire_item,
    **{"block/" + names("foxfire_threads", THREAD_LOOKS)[k]: (lambda k=k: threads(k)) for k in range(THREAD_LOOKS)},
    **{"block/" + names("river_crowfoot_leaves", CROWFOOT_LOOKS)[k]: (lambda k=k: crowfoot_leaves(k)) for k in range(CROWFOOT_LOOKS)},
    "block/river_crowfoot_flowers": crowfoot_flowers, "block/river_crowfoot_strands": crowfoot_strands, "item/river_crowfoot": crowfoot_item,
    **{"block/" + names("trickle", len(RUNS))[k]: (lambda k=k: trickle(k)) for k in range(len(RUNS))},
    "item/trickle": lambda: _trickle_frame(0, .3),
})
GLOW = {"block/" + n: set(THREAD_GLOW) for n in names("foxfire_threads", THREAD_LOOKS)}
ANIMATED = {"block/" + n: TRICKLE_ANIMATION for n in names("trickle", len(RUNS))}
ROCKS = ["peat", *MARBLE]
BLOCKS = {
    "peat": ("Peat", "element", {"make": rock, "looks": PEAT_LOOKS}),
    "pale_river_marble": ("Pale River Marble", "element", {"make": rock, "looks": MARBLE_LOOKS}),
    "river_marble": ("River Marble", "element", {"make": rock, "looks": MARBLE_LOOKS}),
    "dark_river_marble": ("Dark River Marble", "element", {"make": rock, "looks": MARBLE_LOOKS}),
    "foxfire": ("Foxfire", "element", {"make": foxfire_block, "glow_under": True}),
    "river_crowfoot": ("River Crowfoot", "element", {"make": crowfoot_block, "glow_under": True}),
    "trickle": ("Trickle", "element", {"make": trickle_block, "no_item": True}),
}
