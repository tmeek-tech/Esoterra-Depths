"""The jungles' tree ferns (biome overhaul, Phase 5, 0.44.0; the plan: "bamboo with a large fern on top").

A tree fern is a slim fibrous stem, a block at a time like bamboo, under a crown of long arching fronds two blocks and more
from tip to stem. Its textures are painted here and its models worked out here too, as gen_data.BLOCKS' kinds tree_fern and
tree_fern_stem ask for them.

A frond is drawn lying on its side, 48 x 16, its foot at the left edge: a stalk along the middle with leaflets off both
sides, each swept towards the tip and toothed on its trailing edge, so the frond is lace and the light comes through it.
In the model it is a chain of planes, each a few pixels of the drawing long and hinged where the last one ends, that climbs,
levels off and droops. A model's planes can only turn 22.5 or 45 degrees about one axis, so the rings of fronds between the
four sides of the block are whole models turned by the model's root transform (Forge's "transform").
"""
import math
import random

from PIL import Image

import plants_fern
from plants import grid, hexc, register

PAINTERS = {}
FROND = (48, 16)     # a frond's drawing

# from the shade by the stalk to the pale tips: cool deep greens, never lime
GREENS = ("#17361F", "#1F4A2A", "#295E31", "#357338", "#44893F", "#58A04A", "#74B75A", "#93CB71")
STALKS = ("#3C4B25", "#4E6530", "#658041", "#7C9A50")
# a dead frond, hanging against the stem
DEAD = ("#33291C", "#443624", "#57462E", "#6A573A", "#7C6846", "#8B7853", "#988560", "#A5926D")
DEAD_STALKS = ("#2E2418", "#3E3121", "#4F402B", "#5F4E36")


def frond(seed, length, wide, step=3, sweep=.6, curl=1.0, bare=4, torn=0.0, greens=GREENS, stalks=STALKS):
    """One frond on its side: leaflets widest a third of the way along, then a long taper to the tip."""
    r = random.Random(seed)
    im = Image.new("RGBA", FROND, (0, 0, 0, 0))
    px = im.load()
    mid = 7

    def put(x, y, tone):
        if 0 <= x < FROND[0] and 0 <= y < FROND[1]:
            px[x, y] = hexc(greens[max(0, min(7, tone))])

    for side in (-1, 1):
        x = bare + (0 if side < 0 else 1)
        while x < length - 1:
            t = (x - bare) / (length - bare)
            full = .45 + .55 * t / .2 if t < .2 else 1 if t < .42 else (1 - (t - .42) / .58) ** .8
            reach = max(1, round(wide * full + r.uniform(-.45, .45)))
            if r.random() < torn: reach = max(1, reach // 2)
            # the upper side is the lit one
            tone = 4 if side < 0 else 3
            for k in range(1, reach + 1):
                q = k / reach
                a, b = x + round(k * sweep + curl * q * q), mid + side * k
                put(a, b, tone + (q > .45) + (k == reach) - (k == 1))
                if k < reach and (k % 2 == 1 or q < .4): put(a + 1, b, tone - 1)
            x += step
    for x in range(length):
        px[x, mid] = hexc(stalks[0 if x < bare else 1 if x < length * .4 else 2 if x < length * .8 else 3])
    if length < FROND[0]: px[length, mid] = hexc(greens[7])
    return im


FRONDS = {"": (2, 42, 7, 3, .6, 1.0), "_2": (5, 43, 7, 3, .55, 1.4), "_3": (11, 40, 6, 3, .7, .8), "_4": (23, 44, 7, 3, .62, .9)}


def heart():
    """The young growth in the middle: fiddleheads still rolled up, some just opening."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    rolls = (("GG.", "g.G", ".gG"), (".GG", "G.g", "Gg."))
    fibres = ("#4A3B27", "#5F4D33", "#75613F")
    # (foot, column of the roll, its top row, which way it rolls)
    for foot, x, top, way in ((7, 3, 5, 0), (8, 11, 3, 1), (7, 7, 1, 1), (9, 13, 9, 1), (6, 1, 10, 0)):
        stem = x + (2 if way == 0 else 0)
        for y in range(top + 2, 16):
            t = (y - top - 2) / max(1, 13 - top)
            a = round(stem + (foot - stem) * t ** 1.4)
            px[a, y] = hexc(fibres[(y + a) % 3] if y > 12 else STALKS[1] if t > .5 else STALKS[2])
            if y > 11 and 0 < a < 15: px[a + (1 if way else -1), y] = hexc(fibres[(y * 2 + a) % 3])
        for j, row in enumerate(rolls[way]):
            for i, ch in enumerate(row):
                if ch != ".": px[x + i, top + j] = hexc(GREENS[6] if ch == "G" else GREENS[4])
    return im


# The stem: fibres down it, crossed by the scars its fallen fronds left, moss in some of them. Two faces to a drawing, seven
# pixels each (columns 0 to 6 and 7 to 13), and the cut end's rings in the last two columns' place, on a drawing of their own.
BARK = ("#241C14", "#31261A", "#3F3222", "#4E3F2B", "#5D4D36", "#6D5C42")
BARK_MOSS = ("#2F4726", "#41602E", "#567A38")


def stem(seed, mossy):
    r = random.Random(seed)
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for x in range(16):
        fibre = r.randint(0, 1)
        for y in range(16):
            edge = x % 7 in (0, 6)
            px[x, y] = hexc(BARK[max(0, min(5, 2 + fibre + r.choice((-1, 0, 0, 1)) - edge))])
    # scars in a spiral, five pixels apart up the stem, the same in every drawing so any block stands on any other
    for face in (0, 7):
        for n in range(6):
            cx, cy = face + (1, 4)[n % 2] + 1, (n * 16 // 6 + (0 if face else 1)) % 16
            for dx, dy, tone in ((-1, 0, 5), (0, 0, 4), (1, 0, 5), (-1, 1, 1), (0, 1, 0), (1, 1, 1), (0, -1, 4)):
                px[cx + dx, (cy + dy) % 16] = hexc(BARK[tone])
            if r.random() < mossy:
                for dx, dy in ((0, 1), (1, 1), (r.choice((-1, 1)), 2), (0, 2)):
                    px[cx + dx, (cy + dy) % 16] = hexc(r.choice(BARK_MOSS))
    return im


def stem_end():
    """A cut stem: a pale ring of wood in dark fibre."""
    im = Image.new("RGBA", (16, 16), hexc(BARK[1]))
    px = im.load()
    for x in range(16):
        for y in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            px[x, y] = hexc("#8C7A58" if 1.4 < d < 2.7 else "#5A4A33" if d <= 1.4 else BARK[(x * 7 + y * 3) % 3 + 1])
    return im


for _suffix, _args in FRONDS.items():
    register(PAINTERS, "tree_fern_frond" + _suffix, lambda a=_args: frond(*a))
register(PAINTERS, "tree_fern_dead", lambda: frond(71, 38, 5, 3, .8, .6, 3, .35, DEAD, DEAD_STALKS))
register(PAINTERS, "tree_fern_heart", heart)
for _v, (_seed, _moss) in enumerate(((301, .1), (302, .35), (303, .7)), 1):
    register(PAINTERS, "tree_fern_stem" + ("" if _v == 1 else f"_{_v}"), lambda s=_seed, m=_moss: stem(s, m))
register(PAINTERS, "tree_fern_stem_end", stem_end)


# ------------------------------------------------------------------------------------------------ the hanging fern
# The ferns down the wet ravines' walls: the Silver Fern Rifts' hanging ferns (plants_fern.py: their three sizes and two
# looks, HangingFernBlock's), in the tree ferns' deep greens.
def _greened():
    """Each tone of the silver ferns' drawings, and the green that takes its place."""
    pairs = [*zip(plants_fern.STALK, STALKS), *zip(plants_fern.BACK_DIM, (GREENS[1], GREENS[2], GREENS[3], GREENS[3])),
             *zip(plants_fern.BACK_LIT, (GREENS[2], GREENS[3], GREENS[4], GREENS[4])), (plants_fern.BACK_STALK, GREENS[0]),
             *zip(plants_fern.DIM, (GREENS[2], GREENS[3], GREENS[4], GREENS[4])), *zip(plants_fern.LIT, (GREENS[3], GREENS[4], GREENS[5], GREENS[6]))]
    return {hexc(a): hexc(b) for a, b in pairs}


def greened(paint):
    im, swap = paint().copy(), _greened()
    px = im.load()
    for x in range(im.width):
        for y in range(im.height):
            if px[x, y][3]: px[x, y] = swap[px[x, y]]
    return im


def wall_fern_icon():
    """The item: three fronds falling from a tuft."""
    d = plants_fern.Drawing()
    for dx, n, spread, at, back in ((-3, 9, -3, 0, True), (3, 8, 3, 1, True), (-1, 15, -1, 4, False), (1, 12, 2, 3, False)):
        d.frond(plants_fern._down(8 + dx, n, spread, at), plants_fern.taper(n, 3), back=back, lit_side=-1 if dx > 0 else 1, first=-1 if dx > 0 else 1)
    return d.img


for _name, _paint in list(plants_fern.PAINTERS.items()):
    if _name.startswith("block/silver_wall_fern"):
        PAINTERS[_name.replace("silver_wall_fern", "wall_fern")] = lambda p=_paint: greened(p)
PAINTERS["item/wall_fern"] = lambda: greened(wall_fern_icon)

# The item: a whole tree fern, small.
ICON = ("....gG....Gg....", "..gGHg.Gg.gHGg..", ".gHg.gGHHGg.gHg.", "gHg.gHgggHHg.gHg", "gG.gHg.sS.gHg.Gg", "g..Gg.gsSg.gG..g",
        "...g.gG.sGg.g...", ".....g.bs.g.....", ".......bB.......", ".......bB.......", ".......dB.......", ".......bB.......",
        ".......bd.......", ".......bB.......", "......ddBd......", ".....d.bd.d.....")
PAINTERS["item/tree_fern"] = lambda: grid(ICON, {"g": GREENS[2], "G": GREENS[4], "H": GREENS[6], "s": STALKS[1], "S": STALKS[2],
                                                 "b": BARK[3], "B": BARK[5], "d": BARK[1]})


# ------------------------------------------------------------------------------------------------ models
def _hinge(p, at, angle):
    """The rotation origin that turns the point p of a plane onto `at` by this angle about z."""
    c, s = math.cos(math.radians(angle)), math.sin(math.radians(angle))
    bx, by = at[0] - (c * p[0] - s * p[1]), at[1] - (s * p[0] + c * p[1])
    k, det = 1 - c, (1 - c) ** 2 + s * s
    return (k * bx - s * by) / det, (s * bx + k * by) / det


def arch(start, runs, texture, toward="east"):
    """A frond as planes hinged end to end. runs: (pixels of the drawing, degrees over the level), from the foot out; the
    planes lie across the frond, so an angle over 45 degrees stands its plane up instead."""
    els, (x, y), u = [], start, 0
    for length, angle in runs:
        ua, ub = u * 16 / FROND[0], (u + length) * 16 / FROND[0]
        if abs(angle) <= 45:
            foot = min(x, 32 - length)     # a model's planes must lie inside -16 to 32; the hinge carries them out
            assert angle or foot == x, "a level run out of a model's reach"
            box, faces, turn = ((foot, y, 0), (foot + length, y, 16)), {"up": (ua, 0, ub, 16), "down": (ua, 16, ub, 0)}, angle
            hinge, spin = _hinge((foot, y), (x, y), angle) if angle else None, 0
        else:
            up = angle > 0
            box = ((x, y if up else y - length, 0), (x, y + length if up else y, 16))
            faces, turn = {"west": (ua, 0, ub, 16), "east": (ua, 16, ub, 0)}, (abs(angle) - 90) * (1 if up else -1)
            hinge, spin = (x, y), 270 if up else 90
        el = {"from": [round(c, 4) for c in box[0]], "to": [round(c, 4) for c in box[1]], "shade": False,
              "faces": {f: dict({"uv": [round(c, 4) for c in uv], "texture": texture}, **({"rotation": spin} if spin else {}))
                        for f, uv in faces.items()}}
        if turn: el["rotation"] = {"origin": [round(hinge[0], 4), round(hinge[1], 4), 8], "axis": "z", "angle": turn}
        els.append(el)
        x, y, u = x + length * math.cos(math.radians(angle)), y + length * math.sin(math.radians(angle)), u + length
    assert u <= FROND[0]
    return [_turned(el, toward) for el in els]


# A quarter turn about the block's middle as the element's own numbers, so a ring of four fronds is one model.
_SIDES = {"east": lambda x, z: (x, z), "south": lambda x, z: (16 - z, x), "west": lambda x, z: (16 - x, 16 - z), "north": lambda x, z: (z, 16 - x)}
_NEXT = {"east": "south", "south": "west", "west": "north", "north": "east", "up": "up", "down": "down"}


def _turned(el, toward):
    turns = ("east", "south", "west", "north").index(toward)
    if not turns: return el
    move = _SIDES[toward]
    (x0, y0, z0), (x1, y1, z1) = el["from"], el["to"]
    a, b = move(x0, z0), move(x1, z1)
    out = dict(el, **{"from": [min(a[0], b[0]), y0, min(a[1], b[1])], "to": [max(a[0], b[0]), y1, max(a[1], b[1])]})
    faces = {}
    for face, spec in el["faces"].items():
        for _ in range(turns): face = _NEXT[face]
        # the drawing turns with the face: the top one way round, the underside the other
        spin = spec.get("rotation", 0) + (90 * turns if face == "up" else -90 * turns if face == "down" else 0)
        faces[face] = {k: v for k, v in dict(spec, rotation=spin % 360).items() if k != "rotation" or spin % 360}
    out["faces"] = faces
    if "rotation" in el:
        r = el["rotation"]
        ox, oz = move(r["origin"][0], r["origin"][2])
        axis, sign = {"east": ("z", 1), "south": ("x", -1), "west": ("z", -1), "north": ("x", 1)}[toward]
        out["rotation"] = {"origin": [round(ox, 4), r["origin"][1], round(oz, 4)], "axis": axis, "angle": r["angle"] * sign}
    return out


# The rings of a crown: (where a frond leaves the stem, its runs), and how far the ring is turned about the stem.
UPRIGHT = ((8.8, 9), ((7, 67.5), (9, 45), (8, 22.5), (9, -22.5), (9, -45)))
ARCHING = ((9.5, 8.5), ((8, 45), (9, 22.5), (12, -22.5), (14, -45)))
DROOPING = ((10, 7.5), ((9, 22.5), (12, -22.5), (17, -45)))
HANGING = ((10, 6), ((4, -45), (20, -67.5)))
RINGS = {"upright": (UPRIGHT, 0), "arching": (ARCHING, 45), "between": (ARCHING, 67.5), "drooping": (DROOPING, 22.5)}
SIDES = ("east", "south", "west", "north")


def _ring(shape, turn, sides=SIDES, dimmed=True):
    els = []
    for k, side in enumerate(sides): els += arch(*shape, f"#frond{k}", side)
    if dimmed:
        for el in els:
            for face in el["faces"].values(): face["tintindex"] = 0
    out = {"ambientocclusion": False, "textures": {"particle": "#frond0"}, "elements": els}
    if turn: out["transform"] = {"origin": "center", "rotation": {"y": turn}}
    return out


def _post(half, top, ends=False):
    """The stem's four sides, each its own five pixels of the drawing, and its cut end."""
    lo, hi = 8 - half, 8 + half
    faces = {f: {"uv": [u, 16 - top, u + 2 * half, 16], "texture": "#stem"} for f, u in (("north", 1), ("east", 8), ("south", 1), ("west", 8))}
    faces["up"] = {"uv": [lo, lo, hi, hi], "texture": "#end"}
    if ends: faces["down"] = {"uv": [lo, lo, hi, hi], "texture": "#end", "cullface": "down"}
    return {"from": [lo, 0, lo], "to": [hi, top, hi], "faces": faces}


def _heart_planes():
    turn = {"origin": [8, 8, 8], "axis": "y", "angle": 22.5}
    face = lambda: {"uv": [2, 4, 14, 16], "texture": "#heart", "tintindex": 0}
    return [{"from": [2, 8, 8], "to": [14, 20, 8], "rotation": turn, "shade": False, "faces": {"north": face(), "south": face()}},
            {"from": [8, 8, 2], "to": [8, 20, 14], "rotation": turn, "shade": False, "faces": {"west": face(), "east": face()}}]


TEMPLATES = {**{"tree_fern_" + name: _ring(*ring) for name, ring in RINGS.items()},
             "tree_fern_hanging": _ring(HANGING, 10, ("east", "west"), False),
             "tree_fern_heart": {"parent": "minecraft:block/block", "textures": {"particle": "#stem"}, "elements": [_post(2.5, 9)] + _heart_planes()},
             "tree_fern_stem": {"parent": "minecraft:block/block", "textures": {"particle": "#stem"}, "elements": [_post(2.5, 16)]},
             # the foot swells into roots at the ground
             "tree_fern_foot": {"parent": "minecraft:block/block", "textures": {"particle": "#stem"}, "elements": [
                 _post(2.5, 16), _post(3.5, 3, True), {"from": [3.5, 0, 6.5], "to": [12.5, 1.5, 9.5], "faces": {
                     f: {"uv": [2, 12, 11 if f in ("north", "south", "up") else 5, 13.5 if f != "up" else 15], "texture": "#stem"}
                     for f in ("north", "south", "east", "west", "up")}},
                 {"from": [6.5, 0, 3.5], "to": [9.5, 1.5, 12.5], "faces": {
                     f: {"uv": [2, 12, 11 if f in ("east", "west") else 5, 13.5 if f != "up" else 15], "texture": "#stem"}
                     for f in ("north", "south", "east", "west", "up")}}]}}
# which drawing each frond of a ring takes, in each of its looks
LOOKS = (("", "_2", "_3", "_4"), ("_4", "", "_2", "_3"), ("_2", "_4", "", "_2"))


def crown_assets(bid, ref, template):
    """The crown's models and block states: a part for each ring, each part any of its looks turned any quarter."""
    models, parts = {}, []

    def part(name, models_of, when=None):
        for n, m in models_of.items(): models[n] = m
        apply = [dict({"model": ref(n)}, **({"y": y} if y else {})) for n in models_of for y in (0, 90, 180, 270)]
        parts.append(dict({"apply": apply}, **({"when": when} if when else {})))

    cutout = {"render_type": "minecraft:cutout"}
    for k, ring in enumerate(RINGS):
        looks = LOOKS if k % 2 else LOOKS[:2]     # rings with lists of other lengths draw on their own
        part(ring, {f"{bid}_{ring}" + (f"_{i + 1}" if i else ""): dict(cutout, parent=template("tree_fern_" + ring), textures={
            f"frond{j}": ref("tree_fern_frond" + s) for j, s in enumerate(look)}) for i, look in enumerate(looks)})
    part("heart", {bid: dict(cutout, parent=template("tree_fern_heart"), textures={
        "stem": ref("tree_fern_stem"), "end": ref("tree_fern_stem_end"), "heart": ref("tree_fern_heart")})})
    part("hanging", {bid + "_hanging": dict(cutout, parent=template("tree_fern_hanging"), textures={
        "frond0": ref("tree_fern_dead"), "frond1": ref("tree_fern_dead")})}, {"raised": "true"})
    return models, {"multipart": parts}


def stem_assets(bid, ref, template):
    models, variants = {}, {}
    for foot, shape, at in (("true", "tree_fern_foot", "_foot"), ("false", "tree_fern_stem", "")):
        names = []
        for v in ("", "_2", "_3"):
            names.append(bid + at + v)
            models[names[-1]] = {"parent": template(shape), "render_type": "minecraft:cutout",
                                 "textures": {"stem": ref("tree_fern_stem" + v), "end": ref("tree_fern_stem_end")}}
        variants[f"foot={foot}"] = [dict({"model": ref(n)}, **({"y": y} if y else {})) for n in names for y in (0, 90, 180, 270)]
    return models, {"variants": variants}
