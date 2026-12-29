"""The Deep Gardens' Blacklight Caps (0.47.0; grown into the gardens in 0.48.2): their textures, models and block states, and
what of the gardens round them answers to their light.

Taran, 2026-12-28: "Can you also add a mushroom to the Deep Gardens that emits UV light?", and later that day "Can you update
the Deep Gardens so that blacklight caps feel more integrated". There are three blocks of the one mushroom, all of them as
dark as a plum above and lit from beneath:

  blacklight_cap         on a floor, one to three to a block (block.BlacklightCapBlock.CAPS)
  wall_blacklight_cap    in shelves up a wall, one to three (block.WallBlacklightCapBlock); the same item places both
  giant_blacklight_cap   a giant's cap (block.GiantBlacklightCapBlock), a cube with gills beneath. They run outward from the
                         stem: the state gills says which of eight ways, and rim whether the cube is the lowest of the cap
                         at that spot, so that its sides end in the lit edges of the gills

With Esoterra: Core a texture that has a picture beside it, named with _uvglow, glows where a cap's light falls. GARDEN_UV
gives one to what stands and grows in the gardens (0.48.2): the bands of the black dripstone, the pale stems, the silk of the
glowworms, the reeds, and the grass, the mushrooms and the tube worms in their own neon. So a huddle of caps lights a
small garden of its own, whatever it stands in. The gardens' colours hold there too: magenta, violet and light blue,
lime only for what is lime, nothing warm and no cyan (textures.cool_problems).

python3 tools/blacklight_caps.py --sheet out.png   draws the giant's textures, tiled three by three
"""
import math
import os
import random
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import black_dripstone  # noqa: E402
from element_looks import blank, letters, put, ramp, shade, uv_light  # noqa: E402
from plants import register  # noqa: E402

MOD = "esoterra_depths"
PAINTERS = {}

# A cap as dark as a plum with a few pale flecks, so that all the light there is comes from its gills, violet and nearly
# white where they are thickest.
SKIN = ramp("#241A4E", "#2F2266", "#3C2D80", "#4B3A9A", "#6450B8", "#9C8CE0")
GILLS = ramp("#6A36E8", "#8E5BFF", "#B08AFF", "#D6BEFF", "#F6EEFF")
STEM = ramp("#8E86B4", "#A9A2CC", "#C2BCE0", "#D9D4F0")
FLECKS = {c[:3] for c in SKIN[4:]}


# ------------------------------------------------------------------------------------------------------ the small ones
def cap_top():
    """The cap from above: rings of plum, a shade paler toward the light, with flecks where the veil broke."""
    img = blank()
    px = img.load()
    for y in range(16):
        for x in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            k = 2 + (0.8 if x + y < 11 else -0.6 if x + y > 20 else 0)
            if d > 4 and int(d) % 2 == 0:
                k -= 0.6
            put(px, x, y, shade(SKIN, k))
    for x, y in ((5, 4), (10, 6), (6, 10), (11, 11), (3, 8), (8, 2), (13, 4), (2, 13), (9, 13)):
        put(px, x, y, SKIN[5])
        put(px, x + 1, y, SKIN[4])
        put(px, x, y + 1, SKIN[4])
    return img


def cap_side():
    img = blank()
    px = img.load()
    for x in range(16):
        for y in range(16):
            put(px, x, y, shade(SKIN, 3 if y == 0 else 2 if y < 2 else 1))
    for x in (2, 6, 11, 14):
        put(px, x, 0, SKIN[5])
    return img


def cap_gills():
    """The underside: blades running out from the stem, bright between and brightest at the rim (row 0 is the rim seen
    from the side)."""
    img = blank()
    px = img.load()
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            blade = int((math.atan2(dy, dx) / (2 * math.pi) + 1) * 20) % 2
            d = max(abs(dx), abs(dy))
            put(px, x, y, shade(GILLS, (2.9 if blade else 1.2) + (0.8 if d > 4 else 0)))
    for x in range(16):
        put(px, x, 0, GILLS[4] if x % 3 else GILLS[3])
    return img


def cap_stem():
    img = blank()
    px = img.load()
    for y in range(16):
        for x in range(16):
            put(px, x, y, shade(STEM, (3 if x % 2 == 0 else 1.4) - (0.8 if y > 12 else 0)))
    return img


ITEM = [
    "................",
    "......gg........",
    "....efffge......",
    "...effgffffe....",
    "..efgffffffdd...",
    ".dffffffgfdddc..",
    ".cddfffffddccb..",
    "..QRQRQRQRQRQ...",
    "..PQPQsQPQPQP...",
    "....P.ts.P......",
    "......ts........",
    "......ts..eg....",
    "......tr.dffd...",
    "......ts.QRQP...",
    "......tr..s.....",
    "......rr..r.....",
]
ITEM_COLOURS = dict(zip("bcdefg", SKIN), P=GILLS[1], Q=GILLS[2], R=GILLS[4], r=STEM[0], s=STEM[1], t=STEM[3])
# What shines in the hand however dark it is, its gills and its flecks, is a layer of its own, and out of the one under it:
# where both hold a pixel, their edges fight.
ITEM_LIT = "PQRg"

register(PAINTERS, "blacklight_cap_top", cap_top)
register(PAINTERS, "blacklight_cap_side", cap_side)
register(PAINTERS, "blacklight_cap_gills", cap_gills)
register(PAINTERS, "blacklight_cap_stem", cap_stem)
register(PAINTERS, "blacklight_cap_top_uvglow", lambda: uv_light(cap_top(), "#6A38E8", "#C8B0FF", 0.7, 1, FLECKS))
register(PAINTERS, "blacklight_cap_side_uvglow", lambda: uv_light(cap_side(), "#6A38E8", "#C8B0FF", 0.7, 1, FLECKS))
register(PAINTERS, "blacklight_cap_gills_uvglow", lambda: uv_light(cap_gills(), "#4A1CD8", "#A886FF", 0.4, 0.9))
PAINTERS["item/blacklight_cap"] = lambda: letters(["".join("." if ch in ITEM_LIT else ch for ch in row) for row in ITEM], ITEM_COLOURS)
PAINTERS["item/blacklight_cap_glow"] = lambda: letters(["".join(ch if ch in ITEM_LIT else "." for ch in row) for row in ITEM], ITEM_COLOURS)


# ----------------------------------------------------------------------------------------------------------- the giants
SKINS, RIMS = 3, 2
#: the giants' flecks that shine by themselves, a few to a block, so that a grove seen from above is not a black hole
LIT_FLECK = ramp("#8E74F2", "#C4B2FF")
#: the light in a giant's gills: dark between the blades and nearly white along their edges
BLADES = ramp("#341A98", "#5229CC", "#7347F2", "#9B74FF", "#CDB6FF", "#F1E8FF")


def _look(name, k):
    return name if k == 0 else f"{name}_{k + 1}"


def _soft(rng, cells):
    """Smooth noise that runs on round the tile's edges, 0 to 1, by pixel."""
    g = [[rng.random() for _ in range(cells)] for _ in range(cells)]
    out = {}
    for y in range(16):
        for x in range(16):
            fx, fy = (x + 0.5) * cells / 16, (y + 0.5) * cells / 16
            i, j, tx, ty = int(fx), int(fy), fx % 1, fy % 1
            tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
            a = g[j][i] + (g[j][(i + 1) % cells] - g[j][i]) * tx
            b = g[(j + 1) % cells][i] + (g[(j + 1) % cells][(i + 1) % cells] - g[(j + 1) % cells][i]) * tx
            out[x, y] = a + (b - a) * ty
    return out


def giant_skin(k):
    """A giant's skin, which tiles: plum in soft clouds, with flecks of the veil scattered over it, two of which shine."""
    rng = random.Random(4950 + k)
    wide, fine = _soft(rng, 4), _soft(rng, 8)
    img = blank()
    px = img.load()
    for (x, y), v in wide.items():
        put(px, x, y, shade(SKIN, 0.6 + 2.0 * v + 1.0 * fine[x, y]))
    spots = []
    while len(spots) < 7:
        x, y = rng.randrange(16), rng.randrange(16)
        if all(min(abs(x - a), 16 - abs(x - a)) + min(abs(y - b), 16 - abs(y - b)) > 4 for a, b in spots):
            spots.append((x, y))
    for n, (x, y) in enumerate(spots):
        lit = n < 2
        put(px, x, y, LIT_FLECK[1] if lit else SKIN[5])
        for dx, dy in ((1, 0), (0, 1)):
            if rng.random() < 0.7:
                put(px, x + dx, y + dy, LIT_FLECK[0] if lit else SKIN[4])
    return img


def giant_rim(k):
    """The side of a giant's lowest blocks: the skin, drawn in over the edge, and under it the ends of the gills."""
    img = giant_skin(k)
    px = img.load()
    rng = random.Random(4960 + k)
    for x in range(16):
        lip = 9 if (x + 5 * k) % 5 in (1, 2) else 8
        put(px, x, lip - 1, SKIN[1])
        put(px, x, lip, SKIN[0])
        gap = x % 4 == 3
        for y in range(lip + 1, 16):
            t = (y - lip) / (15 - lip)
            put(px, x, y, shade(BLADES, (0.2 + 1.6 * t) if gap else 1.6 + 3.2 * t + rng.choice((-0.4, 0, 0, 0.4))))
    return img


def giant_gills(way):
    """A giant's underside, gills all running one way: way 0 to 3 for a line that goes 0, 1/2, 1 or 2 blocks south for each
    one east (GardensGroves.gills). They tile, and run on from a block to those beside it. As the game draws a block's
    underside, a texture's top row lies on the south."""
    rng = random.Random(4970 + way)
    across = {}
    for v in range(16):
        for u in range(16):
            x, z = u + 0.5, 15.5 - v
            line = {0: (z + 0.5) / 4, 1: (z - x / 2) / 4, 2: (z - x) * 3 / 16, 3: (x - z / 2) / 4}[way]
            across[u, v] = line
    img = blank()
    px = img.load()
    for (u, v), line in across.items():
        f = line % 1
        ridge = 1 - 2 * abs(f - 0.5)
        k = 0.1 + 3.9 * ridge + rng.choice((-0.35, 0, 0, 0.35))
        put(px, u, v, shade(BLADES, max(0, min(5, k))))
    return img


for _k in range(SKINS):
    register(PAINTERS, _look("giant_blacklight_cap_skin", _k), lambda k=_k: giant_skin(k), {"#%02X%02X%02X" % c[:3] for c in LIT_FLECK})
    register(PAINTERS, _look("giant_blacklight_cap_skin", _k) + "_uvglow", lambda k=_k: uv_light(giant_skin(k), "#6A38E8", "#C8B0FF", 0.7, 1, FLECKS))
for _way in range(4):
    register(PAINTERS, f"giant_blacklight_cap_gills_{_way}", lambda w=_way: giant_gills(w))


def rim_glow(k):
    """The lit part of the rim: its gills, and the flecks of its skin."""
    img, out = giant_rim(k), blank()
    src, px = img.load(), out.load()
    keep = {c[:3] for c in LIT_FLECK}
    for y in range(16):
        for x in range(16):
            if y >= 10 or src[x, y][:3] in keep:
                px[x, y] = src[x, y]
    return out


for _k in range(RIMS):
    register(PAINTERS, _look("giant_blacklight_cap_rim", _k), lambda k=_k: giant_rim(k))
    register(PAINTERS, _look("giant_blacklight_cap_rim", _k) + "_lit", lambda k=_k: rim_glow(k))


# ------------------------------------------------------------------------------------- what answers to their light
def garden_uv(painters, neons, rgbs, vent_field):
    """The _uvglow pictures of the gardens' own blocks, made from their textures (painters: name -> painter, textures.py's
    table). Returns them, and adds their names to {@code vent_field}, whose colours textures.py checks."""
    out = {}

    def add(name, dark, bright, low, high, only=None):
        fn = painters[name]
        out[name + "_uvglow"] = lambda: uv_light(fn(), dark, bright, low, high, only() if only else None)
        vent_field.append(name + "_uvglow")

    def brightest(name, share):
        """The colours of the brightest pixels of a texture, about this share of them."""
        def pick():
            img = painters[name]().convert("RGBA")
            seen = sorted((0.299 * r + 0.587 * g + 0.114 * b, (r, g, b)) for r, g, b, a in img.getdata() if a)
            return {c for _, c in seen[int(len(seen) * (1 - share)):]}
        return pick

    # the rock: only the swollen ends of its tongues, as if they were still wet with light; its flat faces stay black
    for _, side, _ in black_dripstone.names():
        add("block/" + side, "#3B45E0", "#93A8FF", 0.3, 0.75, brightest("block/" + side, 0.04))
    for name in [n for n in painters if n.startswith("block/pointed_black_dripstone_")]:
        add(name, "#3B45E0", "#A9BAFF", 0.3, 0.85, brightest(name, 0.1))
    # a stalk shines faintly, with a few bright threads in it: the caps are what should catch the eye
    add("block/pale_stem", "#2E2C9C", "#7F78EE", 0.0, 0.2)
    add("block/seep_crust", "#3A62E6", "#B4CEFF", 0.2, 0.8, brightest("block/seep_crust", 0.3))
    for name in [n for n in painters if n.startswith("block/glowworm_threads")]:
        add(name, "#5C80FF", "#E2EBFF", 0.55, 1)
    for name in [n for n in painters if n.startswith(("block/seep_reeds", "block/tall_seep_reeds"))]:
        add(name, "#4A3FD0", "#A7A2FF", 0.2, 0.7)
    for neon in neons:
        r, g, b = rgbs[neon]
        dark, hot = "#%02X%02X%02X" % tuple(round(v * 0.72) for v in (r, g, b)), "#%02X%02X%02X" % tuple(round(v + (255 - v) * 0.55) for v in (r, g, b))
        for name in [n for n in painters if n.startswith(("block/filament_", "block/tall_filament_", "block/grazed_filament_", "block/neon_mushrooms_")) and f"_{neon}" in n]:
            add(name, dark, hot, 0.25, 0.9)
        add(f"block/tube_worm_plumes_{neon}", dark, hot, 0.6, 1)
        add(f"block/tube_worms_{neon}", "#5A60D8", "#D3D8FF", 0.2, 0.7)
    return out


# ------------------------------------------------------------------------------------------------------------ the models
SIDES = ("north", "east", "south", "west")
FULL = {"forge_data": {"block_light": 15}}
FLAT = {"forge_data": {"block_light": 15, "ambient_occlusion": False}}
FACING = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270}}


def ref(name):
    return f"{MOD}:block/{name}"


def template(name):
    return f"{MOD}:block/template/{name}"


def face(texture, uv=(0, 0, 16, 16), **more):
    return dict({"uv": [round(v, 3) for v in uv], "texture": texture}, **more)


def _cap(x, z, stem, height, cap, crown, lean=None):
    """One cap on the floor: a pale stem, a plate of gills that shines all round its rim and beneath, and over it a
    stepped cap, dark but for its flecks. Sizes in pixels: the stem's width, how high the gills hang, the cap's width,
    whether it has a crown."""
    half, w = cap / 2, stem / 2
    u = 8 - half
    els = [{"from": [x - w, 0, z - w], "to": [x + w, height, z + w], "faces": {f: face("#stem", (0, 16 - height, stem, 16)) for f in SIDES}}]
    gills = {"from": [x - half + 0.5, height - 0.5, z - half + 0.5], "to": [x + half - 0.5, height + 0.6, z + half - 0.5],
             "faces": dict({f: face("#gills", (u + 0.5, 0, u + cap - 0.5, 1)) for f in SIDES}, down=face("#gills", (u + 0.5, u + 0.5, u + cap - 0.5, u + cap - 0.5)))}
    els += [dict(gills, shade=False, **FULL)]
    thick = 2 if cap > 6 else 1.5
    els.append({"from": [x - half, height + 0.6, z - half], "to": [x + half, height + 0.6 + thick, z + half],
                "faces": dict({f: face("#cap", (u, 0, u + cap, 2)) for f in SIDES}, up=face("#top", (u, u, u + cap, u + cap)),
                              down=face("#gills", (u, u, u + cap, u + cap)))})
    if crown:
        c = half - 2 if cap > 6 else half - 1
        top = height + 0.6 + thick
        els.append({"from": [x - c, top, z - c], "to": [x + c, top + 1.5, z + c],
                    "faces": dict({f: face("#cap", (8 - c, 0, 8 + c, 1.5)) for f in SIDES}, up=face("#top", (8 - c, 8 - c, 8 + c, 8 + c)))})
        if cap > 8:
            els.append({"from": [x - 1, top + 1.5, z - 1], "to": [x + 1, top + 2.5, z + 1],
                        "faces": dict({f: face("#cap", (7, 0, 9, 1)) for f in SIDES}, up=face("#top", (7, 7, 9, 9)))})
    if lean:
        for el in els:
            el["rotation"] = {"origin": [x, 0, z], "axis": lean[0], "angle": lean[1]}
    return els


# how many to a block -> its looks
CAPS = {
    1: [_cap(8, 8, 2, 8, 10, True), _cap(7.5, 8.5, 2, 5.5, 8, True, ("z", 22.5)), _cap(8.5, 7.5, 2, 10, 9, True), _cap(8, 8.5, 1, 4, 6, True)],
    2: [_cap(8.5, 8.5, 2, 8, 10, True) + _cap(3, 12.5, 1, 4, 5, True), _cap(6, 6, 2, 9.5, 9, True) + _cap(11.5, 11.5, 1, 4.5, 7, True),
        _cap(9, 6.5, 2, 6, 9, True, ("x", 22.5)) + _cap(4.5, 12, 1, 3.5, 5, True)],
    3: [_cap(6.5, 6.5, 2, 8, 9, True, ("z", 22.5)) + _cap(12, 11, 1, 4, 6, True) + _cap(12.5, 3.5, 1, 2.5, 4, False),
        _cap(8, 8, 2, 10, 10, True) + _cap(12.5, 13, 1, 3.5, 5, True, ("x", 22.5)) + _cap(3, 4, 1, 5.5, 6, True),
        _cap(5, 5.5, 2, 6, 8, True) + _cap(11, 10, 2, 9, 9, True) + _cap(4, 13, 1, 3, 5, True)],
}


def _shelf(x, y, wide, deep, crown=True):
    """One cap growing out of the wall behind it (the wall to the south): half a cap in two steps, its gills fanning from
    where it holds on. x and y: the middle of its foot and the height its gills hang at."""
    els, half = [], wide / 2
    front, mid = 16 - deep, 16 - deep * 0.55
    for w, z0, z1 in ((half, mid, 16), (half - 1.5, front, mid)):
        g = {f: face("#gills", (8 - w, 0, 8 + w, 1)) for f in ("north",)}
        g.update({f: face("#gills", (0, 0, z1 - z0, 1)) for f in ("east", "west")})
        g["down"] = face("#gills", (8 - w, 8 + 16 - z1, 8 + w, 8 + 16 - z0))
        els.append(dict({"from": [x - w + 0.3, y, z0 + 0.3], "to": [x + w - 0.3, y + 1, z1], "faces": g}, shade=False, **FULL))
        s = {"north": face("#cap", (8 - w, 0, 8 + w, 2)), "up": face("#top", (8 - w, z0 - 8 + 4, 8 + w, z1 - 8 + 4)), "down": face("#gills", (8 - w, 8 + 16 - z1, 8 + w, 8 + 16 - z0))}
        s.update({f: face("#cap", (0, 0, z1 - z0, 2)) for f in ("east", "west")})
        els.append({"from": [x - w, y + 1, z0], "to": [x + w, y + 2.6, z1], "faces": s})
    if crown:
        c = half - 2
        z0 = mid + 0.4
        s = {"north": face("#cap", (8 - c, 0, 8 + c, 1)), "up": face("#top", (8 - c, z0 - 6, 8 + c, 10))}
        s.update({f: face("#cap", (0, 0, 16 - z0, 1)) for f in ("east", "west")})
        els.append({"from": [x - c, y + 2.6, z0], "to": [x + c, y + 3.8, 16], "faces": s})
    return els


SHELVES = {
    1: [_shelf(8, 6, 12, 8), _shelf(6.5, 9, 9, 6), _shelf(10, 4, 10, 7)],
    2: [_shelf(6, 9.5, 11, 7.5) + _shelf(11.5, 3, 8, 5.5), _shelf(10.5, 10, 10, 7) + _shelf(5, 5, 9, 6)],
    3: [_shelf(5.5, 11, 10, 7) + _shelf(11, 6, 9.5, 7.5) + _shelf(4.5, 1.5, 7, 5), _shelf(10.5, 11.5, 9, 6) + _shelf(5, 7, 10, 7.5) + _shelf(11.5, 2.5, 8, 5.5)],
}


def _giant(rim):
    """A block of a giant's cap: its skin, and its lit flecks over that; the lowest shows its gills beneath and their ends
    round its sides."""
    side = "#rim" if rim else "#skin"
    faces = dict({f: {"texture": side, "cullface": f} for f in SIDES}, up={"texture": "#skin", "cullface": "up"})
    faces["down"] = dict({"texture": "#gills", "cullface": "down"}, **FLAT) if rim else {"texture": "#skin", "cullface": "down"}
    lit = dict({f: {"texture": "#rim_lit" if rim else "#skin_glow", "cullface": f} for f in SIDES}, up={"texture": "#skin_glow", "cullface": "up"})
    box = {"from": [0, 0, 0], "to": [16, 16, 16]}
    return [dict(box, faces=faces), dict(box, faces=lit, shade=False, **FLAT)]


TEMPLATES = {
    **{f"blacklight_cap_{n}_{k}": {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"particle": "#top"}, "elements": els}
       for n, looks in CAPS.items() for k, els in enumerate(looks)},
    **{f"wall_blacklight_cap_{n}_{k}": {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"particle": "#top"}, "elements": els}
       for n, looks in SHELVES.items() for k, els in enumerate(looks)},
    "giant_blacklight_cap_rim": {"parent": "minecraft:block/block", "textures": {"particle": "#skin"}, "elements": _giant(True)},
    "giant_blacklight_cap": {"parent": "minecraft:block/block", "textures": {"particle": "#skin"}, "elements": _giant(False)},
}
SMALL = {"top": ref("blacklight_cap_top"), "cap": ref("blacklight_cap_side"), "gills": ref("blacklight_cap_gills"), "stem": ref("blacklight_cap_stem")}


def small(bid, opts):
    """On a floor: a model for each number in each of its looks, turned four ways by position."""
    models, variants = {}, {}
    for n, looks in CAPS.items():
        for k in range(len(looks)):
            models[f"{bid}_{n}_{k}"] = {"parent": template(f"blacklight_cap_{n}_{k}"), "render_type": "minecraft:cutout", "textures": dict(SMALL)}
        variants[f"caps={n}"] = [dict({"model": ref(f"{bid}_{n}_{k}")}, **({"y": y} if y else {})) for k in range(len(looks)) for y in (0, 90, 180, 270)]
    return models, {"variants": variants}, \
        {"parent": "minecraft:item/generated", "loader": "forge:item_layers",
         "textures": {"layer0": f"{MOD}:item/{bid}", "layer1": f"{MOD}:item/{bid}_glow"},
         "forge_data": {"layers": {"1": {"block_light": 15, "sky_light": 15}}}}


def wall(bid, opts):
    """Out of a wall: facing is away from it."""
    textures = {k: v for k, v in SMALL.items() if k != "stem"}
    models = {f"{bid}_{n}_{k}": {"parent": template(f"wall_blacklight_cap_{n}_{k}"), "render_type": "minecraft:cutout", "textures": dict(textures)}
              for n, looks in SHELVES.items() for k in range(len(looks))}
    variants = {f"caps={n},facing={f}": [dict({"model": ref(f"{bid}_{n}_{k}")}, **turn) for k in range(len(looks))]
                for n, looks in SHELVES.items() for f, turn in FACING.items()}
    return models, {"variants": variants}, None


def giant(bid, opts):
    """A giant's cap: the skin in its looks by position, the gills by the state's way, the last four a quarter turned."""
    models, variants = {}, {}
    for k in range(SKINS):
        skin, rim = ref(_look(f"{bid}_skin", k)), ref(_look(f"{bid}_rim", k % RIMS))
        models[_look(bid, k)] = {"parent": template(bid), "render_type": "minecraft:cutout", "textures": {"skin": skin, "skin_glow": skin + "_glow"}}
        for way in range(4):
            models[_look(f"{bid}_rim_{way}", k)] = {
                "parent": template(f"{bid}_rim"), "render_type": "minecraft:cutout",
                "textures": {"skin": skin, "skin_glow": skin + "_glow", "rim": rim, "rim_lit": rim + "_lit", "gills": ref(f"{bid}_gills_{way}")}}
    for g in range(8):
        turn = {"y": 90} if g >= 4 else {}
        variants[f"gills={g},rim=true"] = [dict({"model": ref(_look(f"{bid}_rim_{g % 4}", k))}, **turn) for k in range(SKINS)]
        variants[f"gills={g},rim=false"] = [dict({"model": ref(_look(bid, k))}, **turn) for k in range(SKINS)]
    return models, {"variants": variants}, {"parent": ref(f"{bid}_rim_0")}


BLOCKS = {
    "blacklight_cap": ("Blacklight Cap", "element", {"make": small, "per_block": "caps"}),
    "wall_blacklight_cap": ("Blacklight Cap", "element", {"make": wall, "no_item": True, "drop": "blacklight_cap", "per_block": "caps"}),
    "giant_blacklight_cap": ("Giant Blacklight Cap", "element", {"make": giant}),
}


if __name__ == "__main__" and "--sheet" in sys.argv:
    from PIL import Image
    names = [n for n in PAINTERS if "giant" in n and not n.endswith("_uvglow")]
    sheet = Image.new("RGB", (len(names) * 200, 200), "#101014")
    for i, n in enumerate(names):
        t = PAINTERS[n]().resize((64, 64), Image.NEAREST)
        for a in range(3):
            for b in range(3):
                sheet.paste(t, (i * 200 + a * 64 + 4, b * 64 + 4), t)
    sheet.save(sys.argv[sys.argv.index("--sheet") + 1])
