"""The stone chest (0.30.0, Taran 2026-11-30: "Can you add a stone chest and have it generate in ancient cities and
Basalt Galleries ruins? It should have a texture that looks good in those contexts."): its shape and its textures.

The chest is drawn by its block entity renderer (client.render.StoneChestRenderer) from two block models each: the box
(a plinth, four walls round a hollow and its floor) and the lid (a slab with a pull on its front), which slides back
over the box as the chest opens. A single chest, and the two halves of a double one (vanilla's chest types: a left
half's partner lies to its west when it faces south, and it reaches to that side of its block). The models face south
(the pull at +z), as vanilla's chest model does; the renderer turns them to the chest's facing.

Every face takes its texture by where it lies ("projected", the game's own uvs for an element with none given), so the
front texture is a picture of the whole front: the lid's band, the box's front and the plinth, one over another; the
side, back and top likewise. A double chest's front, back and top are one picture 32 wide, cut in two.

Painted like the mod's other 16 x 16 textures: short ramps of shades, hard pixels, light from the top left, each
texture a fixed picture (seeded), so it only changes when this file does. The stone is the deepslate the ancient
cities and the Galleries' ruins are built of, in its own greys (vanilla deepslate's ramp), cool, nothing warm.

python3 tools/stone_chest.py --sheet out.png   draws every texture here, large, on one sheet
"""
import math, os, random, sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

MOD = "explorationremix"


def hexc(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


# ================================================================================================= the shape
# Pixels, the model's own frame (the front at +z). The box: a plinth P_H high over the footprint, its walls W thick
# standing in from it by one, BOX_H high, round a floor one over the plinth; the lid LID_H thick over all, as wide as the
# plinth, with a pull 2 wide and 2 high standing out one from its front's middle.
P_H, BOX_H, LID_H, W = 2, 10, 4, 1
LID_Y = BOX_H                      # the lid's underside
TOP_Y = BOX_H + LID_H              # 14, the chest's top, as vanilla's
PULL = (11, 13)                    # the pull's rows (y)


def _el(frm, to, faces):
    """An element; faces maps a direction to its texture name (a str), or to (name, uv) for a uv of its own."""
    out = {}
    for d, f in faces.items():
        if isinstance(f, tuple):
            out[d] = {"texture": "#" + f[0], "uv": list(f[1])}
        else:
            out[d] = {"texture": "#" + f}
    return {"from": list(frm), "to": list(to), "faces": out}


def _span(kind):
    """The x the chest reaches in its block (lo, hi) and which sides are open to its partner: single 1..15; a left half
    0..15 (its partner west, -x); a right half 1..16 (its partner east, +x)."""
    return {"single": (1, 15, False, False), "left": (0, 15, True, False), "right": (1, 16, False, True)}[kind]


def base_elements(kind):
    """The box of a single chest or a double one's half (kind single, left, right)."""
    x0, x1, open_w, open_e = _span(kind)
    front, back = ("front", "back") if kind == "single" else ("front_" + kind, "back_" + kind)
    els = []
    # the plinth, 1 in from the block's sides (none on a seam)
    f = {"down": "bottom", "up": "ledge", "south": front, "north": back}
    if not open_w:
        f["west"] = "side"
    if not open_e:
        f["east"] = "side"
    els.append(_el((x0, 0, 1), (x1, P_H, 15), f))
    # the walls, standing in one more (but running through a seam), and the floor between them
    bx0, bx1 = (x0 if open_w else x0 + 1), (x1 if open_e else x1 - 1)
    z0, z1 = 2, 14
    # front and back walls run the box's width
    for zz, outer, inner in (((z1 - W, z1), "south", "north"), ((z0, z0 + W), "north", "south")):
        f = {outer: front if outer == "south" else back, inner: "inner", "up": "rim"}
        if not open_w:
            f["west"] = "side"
        if not open_e:
            f["east"] = "side"
        els.append(_el((bx0, P_H, zz[0]), (bx1, LID_Y, zz[1]), f))
    # the end walls between them, where the box ends (never on a seam)
    if not open_w:
        els.append(_el((bx0, P_H, z0 + W), (bx0 + W, LID_Y, z1 - W), {"west": "side", "east": "inner", "up": "rim"}))
    if not open_e:
        els.append(_el((bx1 - W, P_H, z0 + W), (bx1, LID_Y, z1 - W), {"east": "side", "west": "inner", "up": "rim"}))
    fx0, fx1 = (bx0 if open_w else bx0 + W), (bx1 if open_e else bx1 - W)
    els.append(_el((fx0, P_H, z0 + W), (fx1, P_H + 1, z1 - W), {"up": "floor"}))
    return els


def lid_elements(kind):
    """The lid of a single chest or a double one's half, closed: it slides back (-z) as the chest opens. Its pull: the
    whole of it on a single chest, its half on a double's (the two halves' meet on the seam)."""
    x0, x1, open_w, open_e = _span(kind)
    front, back, top = ("front", "back", "top") if kind == "single" else ("front_" + kind, "back_" + kind, "top_" + kind)
    f = {"down": "bottom", "up": top, "south": front, "north": back}
    if not open_w:
        f["west"] = "side"
    if not open_e:
        f["east"] = "side"
    els = [_el((x0, LID_Y, 1), (x1, TOP_Y, 15), f)]
    y0, y1 = PULL
    if kind == "single":
        els.append(_el((7, y0, 15), (9, y1, 16), {"south": "pull", "up": "pull", "down": "pull", "east": "pull", "west": "pull"}))
    elif kind == "left":       # the pull's half on the viewer's right (x 0..1, the single pull's column 8)
        els.append(_el((0, y0, 15), (1, y1, 16), {"south": ("pull", (8, 3, 9, 5)), "up": ("pull", (8, 15, 9, 16)),
                                                   "down": ("pull", (8, 0, 9, 1)), "east": ("pull", (0, 3, 1, 5))}))
    else:                      # and on the viewer's left (x 15..16, the single pull's column 7)
        els.append(_el((15, y0, 15), (16, y1, 16), {"south": ("pull", (7, 3, 8, 5)), "up": ("pull", (7, 15, 8, 16)),
                                                     "down": ("pull", (7, 0, 8, 1)), "west": ("pull", (15, 3, 16, 5))}))
    return els


TEXTURE_KEYS = ("front", "back", "side", "top", "bottom", "ledge", "rim", "inner", "floor", "pull")
DOUBLE_KEYS = ("front", "back", "top")


def texture_names(bid, kind):
    """The model's texture variables for a chest of block bid: each key to the texture's name under block/."""
    out = {}
    for k in TEXTURE_KEYS:
        out[k] = f"{bid}_{k}"
    if kind != "single":
        for k in DOUBLE_KEYS:
            out[f"{k}_{kind}"] = f"{bid}_{k}_{kind}"
    return out


def models(bid):
    """Every model of a chest of block bid: block/<bid>_<part>[_<kind>], the particles-only model its blockstate names,
    and the item's (the single chest, closed, held as vanilla's chest is held)."""
    out = {}
    for kind in ("single", "left", "right"):
        tex = {k: f"{MOD}:block/{v}" for k, v in texture_names(bid, kind).items()}
        tex["particle"] = f"{MOD}:block/{bid}_top"
        suffix = "" if kind == "single" else "_" + kind
        out[f"{bid}_base{suffix}"] = {"ambientocclusion": False, "textures": dict(tex), "elements": base_elements(kind)}
        out[f"{bid}_lid{suffix}"] = {"ambientocclusion": False, "textures": dict(tex), "elements": lid_elements(kind)}
    out[bid] = {"textures": {"particle": f"{MOD}:block/{bid}_top"}}
    return out


def item_model(bid):
    """The item: the single chest closed (box and lid), held and shown as vanilla's chest is (its template_chest's
    transforms: the front to the right in a slot)."""
    tex = {k: f"{MOD}:block/{v}" for k, v in texture_names(bid, "single").items()}
    tex["particle"] = f"{MOD}:block/{bid}_top"
    return {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": tex,
            "elements": base_elements("single") + lid_elements("single"),
            "display": {
                "gui": {"rotation": [30, 45, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
                "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
                "head": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
                "thirdperson_righthand": {"rotation": [75, 315, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
                "firstperson_righthand": {"rotation": [0, 315, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]}}}


# ================================================================================================= painting
class Canvas:
    """A W x 16 picture, transparent until painted."""

    def __init__(self, w=16, h=16):
        self.w, self.h = w, h
        self.px = [[None] * w for _ in range(h)]

    def put(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y][x] = c

    def get(self, x, y):
        return self.px[y][x] if 0 <= x < self.w and 0 <= y < self.h else None

    def image(self):
        im = Image.new("RGBA", (self.w, self.h), (0, 0, 0, 0))
        for y in range(self.h):
            for x in range(self.w):
                c = self.px[y][x]
                if c is not None:
                    im.putpixel((x, y), hexc(c) if isinstance(c, str) else c)
        return im

    def crop(self, x0, w):
        c = Canvas(w, self.h)
        for y in range(self.h):
            for x in range(w):
                c.px[y][x] = self.get(x0 + x, y)
        return c


def _field(rng, w, h, cell=4):
    """Smooth noise over w x h, 0..1 (value noise on a grid of cell pixels, eased between)."""
    gw, gh = w // cell + 2, h // cell + 2
    g = [[rng.random() for _ in range(gw)] for _ in range(gh)]

    def at(x, y):
        fx, fy = x / cell, y / cell
        ix, iy = int(fx), int(fy)
        tx, ty = fx - ix, fy - iy
        tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
        a = g[iy][ix] * (1 - tx) + g[iy][ix + 1] * tx
        b = g[iy + 1][ix] * (1 - tx) + g[iy + 1][ix + 1] * tx
        return a * (1 - ty) + b * ty
    return [[at(x, y) for x in range(w)] for y in range(h)]


class Look:
    """A stone's ramp (darkest to lightest) and how its faces are dressed."""

    def __init__(self, name, ramp, ink, hi, **kw):
        self.name, self.ramp, self.ink, self.hi = name, ramp, ink, hi
        self.opts = kw

    def tone(self, k):
        k = max(0, min(len(self.ramp) - 1, k))
        return self.ramp[k]


# vanilla deepslate's ramp (its tiles', bricks' and polished stone's own greys), and a deeper ink and a brighter catch
DEEPSLATE = ["#242424", "#2D2D2D", "#383737", "#414141", "#4B4C4F", "#585858", "#6E6E6E"]
# vanilla basalt's: blue-greys and its blue-black seams
BASALT = ["#1B2632", "#2A2C35", "#32333D", "#3A3B48", "#474852", "#5A5B62", "#727379"]
IRON = ["#202328", "#383C44", "#545A64", "#767D89", "#A3AAB6"]

LOOKS = {
    # A: the cities' own stone, carved: a polished lid, a box of tiles with a sunk panel and a boss on its front
    "carved": Look("carved", DEEPSLATE, "#1A1A1C", "#808084", panel=True, tiles=True),
    # B: a strongbox: polished deepslate bound with two dark iron straps over the lid and down the front and back
    "iron": Look("iron", DEEPSLATE, "#1A1A1C", "#808084", straps=True),
    # C: the Galleries' rock: polished basalt's grain up the box, a smooth basalt lid
    "basalt": Look("basalt", BASALT, "#141A22", "#8A8A90", panel=True, grain=True),
    # D: A, worn: chipped edges, cracks through the tiles, dust in the grooves
    "worn": Look("worn", DEEPSLATE, "#1A1A1C", "#808084", panel=True, tiles=True, worn=True),
}


def _polished(c, look, rng, x0, y0, x1, y1, base=4, spread=1.0):
    """Polished stone over [x0, x1) x [y0, y1): a mottle of the ramp's middle shades, smeared along x."""
    f = _field(rng, 32, 16, 5)
    for y in range(y0, y1):
        for x in range(x0, x1):
            v = f[y % 16][(x * 2 // 3) % 32] + (rng.random() - 0.5) * 0.35
            k = base + (1 if v > 0.68 else -1 if v < 0.30 else 0) * spread
            c.put(x, y, look.tone(int(round(k))))


def _grained(c, look, rng, x0, y0, x1, y1):
    """Polished basalt's grain: streaks up and down, a dark seam now and then."""
    cols = {}
    for x in range(x0, x1):
        cols[x] = rng.choice([3, 4, 4, 4, 5, 5, 3])
    for y in range(y0, y1):
        for x in range(x0, x1):
            k = cols[x]
            if rng.random() < 0.18:
                k += rng.choice([-1, 1])
            c.put(x, y, look.tone(k))
    for x in range(x0 + 2, x1 - 2, 5):
        if rng.random() < 0.6:
            xx = x + rng.randint(0, 1)
            for y in range(y0, y1):
                if rng.random() < 0.65:
                    c.put(xx, y, look.tone(2))


def _tiles(c, look, rng, x0, y0, x1, y1, tw=4, th=4, joint=None):
    """Tiles over [x0, x1) x [y0, y1): each a mottle, its joint dark with a lit edge under and right of it."""
    joint = joint or look.tone(0)
    _polished(c, look, rng, x0, y0, x1, y1, base=3)
    for y in range(y0, y1):
        row = (y - y0) // th
        off = (tw // 2) * (row % 2)
        for x in range(x0, x1):
            jy = (y - y0) % th == th - 1
            jx = (x - x0 + off) % tw == tw - 1
            if jy or jx:
                c.put(x, y, joint)
            elif (y - y0) % th == 0 or (x - x0 + off) % tw == 0:
                # the tile's lit top and left
                if rng.random() < 0.75:
                    c.put(x, y, look.tone(5))


def _bevel(c, look, x0, y0, x1, y1, hi=6, lo=1, top=True, bottom=True, left=True, right=True):
    """A raised edge round [x0, x1) x [y0, y1): lit top and left, shadowed bottom and right."""
    for x in range(x0, x1):
        if top:
            c.put(x, y0, look.tone(hi) if x < x1 - 1 or not right else look.tone(hi - 2))
        if bottom:
            c.put(x, y1 - 1, look.tone(lo) if x > x0 or not left else look.tone(lo + 1))
    for y in range(y0, y1):
        if left and not (top and y == y0):
            c.put(x0, y, look.tone(hi - 1) if not (bottom and y == y1 - 1) else look.tone(lo + 1))
        if right and not (bottom and y == y1 - 1):
            c.put(x1 - 1, y, look.tone(lo + 1) if not (top and y == y0) else look.tone(hi - 2))


def _sunk(c, look, x0, y0, x1, y1):
    """A panel sunk into the face over [x0, x1) x [y0, y1): its top and left in shadow, its bottom and right lit."""
    for x in range(x0, x1):
        c.put(x, y0, look.tone(1))
        c.put(x, y1 - 1, look.tone(5))
    for y in range(y0, y1):
        c.put(x0, y, look.tone(1))
        if y > y0:
            c.put(x1 - 1, y, look.tone(5))
    c.put(x1 - 1, y0, look.tone(3))
    c.put(x0, y1 - 1, look.tone(3))


ARCH = [".oo.",
        "o..o",
        "o..o",
        "o..o"]


def _arch(c, look, x0, y0):
    """An arch carved into the face with its top left at (x0, y0), as the cities' great portal and the ruins' gates:
    its stones' edges cut (dark on the side away from the light, lit on the side toward it), the opening sunk dark."""
    h, w = len(ARCH), len(ARCH[0])
    for j, row in enumerate(ARCH):
        for i, ch in enumerate(row):
            x, y = x0 + i, y0 + j
            if ch == "o":
                c.put(x, y, look.tone(5) if (i == 0 or j == 0) else look.tone(4))
            elif j > 0:
                c.put(x, y, look.ink if j == 1 else look.tone(0) if j < h - 1 else look.tone(1))
            else:
                c.put(x, y, look.tone(3))
    # the arch's outer edge: shadow on its right, a lit stone on its left foot
    for j in range(1, h):
        if c.get(x0 + w, y0 + j) is not None:
            c.put(x0 + w, y0 + j, look.tone(2))
    for i in (1, 2):
        c.put(x0 + i, y0 - 1, look.tone(2) if i == 2 else look.tone(5))


def _boss(c, look, cx, cy):
    """A round boss 2 x 2 carved standing proud at (cx, cy) top left: lit top left, dark bottom right, a dark ring."""
    c.put(cx, cy, look.hi)
    c.put(cx + 1, cy, look.tone(5))
    c.put(cx, cy + 1, look.tone(4))
    c.put(cx + 1, cy + 1, look.tone(2))
    for (x, y) in ((cx - 1, cy), (cx - 1, cy + 1), (cx, cy - 1), (cx + 1, cy - 1)):
        if c.get(x, y) is not None:
            c.put(x, y, look.tone(2))
    for (x, y) in ((cx + 2, cy), (cx + 2, cy + 1), (cx, cy + 2), (cx + 1, cy + 2)):
        if c.get(x, y) is not None:
            c.put(x, y, look.tone(5))


def _strap(c, look, x, y0, y1, rivets=()):
    """A dark iron strap two wide down column x, over rows [y0, y1), with rivets at the rows given."""
    for y in range(y0, y1):
        c.put(x, y, IRON[1])
        c.put(x + 1, y, IRON[0])
    for y in rivets:
        c.put(x, y, IRON[3])
        c.put(x + 1, y, IRON[2])


def _crack(c, look, rng, x, y, n, dx):
    """A hairline crack wandering n pixels from (x, y), down and sideways by dx: a shade darker than the stone, its far
    lip catching the light now and then."""
    for i in range(n):
        if c.get(x, y) is None:
            return
        c.put(x, y, look.tone(1) if i % 3 else look.tone(0))
        if c.get(x - dx, y) is not None and rng.random() < 0.35:
            c.put(x - dx, y, look.tone(5))
        y += 1
        if rng.random() < 0.5:
            x += dx


def _chip(c, look, x, y, into=(1, 1)):
    """A chipped corner at (x, y): the edge's own lit stone broken back to the darker stone inside, its break lit."""
    c.put(x, y, look.tone(2))
    c.put(x + into[0], y, look.tone(3))
    c.put(x, y + into[1], look.tone(3))
    c.put(x + into[0], y + into[1], look.tone(5))


def _band_rows():
    """The front's and side's bands (rows of the picture): the lid (2..5), the box (6..13), the plinth (14..15)."""
    return (16 - TOP_Y, 16 - LID_Y), (16 - LID_Y, 16 - P_H), (16 - P_H, 16)


def _front_like(look, seed, width, x0, x1, bx0, bx1, front=True, tiles=None):
    """A front (or back, front False) picture width wide: the lid's band over [x0, x1), the box over [bx0, bx1), the
    plinth over [x0, x1)."""
    rng = random.Random(seed)
    c = Canvas(width)
    (ly0, ly1), (by0, by1), (py0, py1) = _band_rows()
    o = look.opts
    # the lid's band: polished, its top edge rounded into the light, its lip in shadow
    _polished(c, look, rng, x0, ly0, x1, ly1, base=4)
    _bevel(c, look, x0, ly0, x1, ly1, hi=6, lo=1)
    # the box
    if o.get("grain"):
        _grained(c, look, rng, bx0, by0, bx1, by1)
    elif o.get("tiles") if tiles is None else tiles:
        _tiles(c, look, rng, bx0, by0 + 1, bx1, by1, tw=4, th=3)
        _polished(c, look, rng, bx0, by0, bx1, by0 + 1, base=2)
    else:
        _polished(c, look, rng, bx0, by0, bx1, by1, base=4)
    # the shadow under the lid's overhang, and the box's own edges
    for x in range(bx0, bx1):
        c.put(x, by0, look.tone(0) if rng.random() < 0.7 else look.ink)
        c.put(x, by1 - 1, look.tone(1))
    for y in range(by0 + 1, by1 - 1):
        c.put(bx0, y, look.tone(5))
        c.put(bx1 - 1, y, look.tone(2))
    # the plinth
    _polished(c, look, rng, x0, py0, x1, py1, base=3)
    for x in range(x0, x1):
        c.put(x, py0, look.tone(5) if rng.random() < 0.8 else look.tone(6))
        c.put(x, py1 - 1, look.tone(1))
    c.put(x0, py0, look.tone(6))
    c.put(x1 - 1, py0, look.tone(3))
    return c, rng


def front(look, seed=11):
    c, rng = _front_like(look, seed, 16, 1, 15, 2, 14, tiles=False)
    (ly0, ly1), (by0, by1), (py0, py1) = _band_rows()
    o = look.opts
    if o.get("panel"):
        # an arch carved into the box's front, under the pull
        _arch(c, look, 6, by0 + 3)
    if o.get("straps"):
        for sx in (3, 11):
            _strap(c, look, sx, ly0, by1, rivets=(ly0 + 1, by0 + 2, by1 - 2))
    if o.get("worn"):
        _crack(c, look, rng, 12, by0 + 1, 5, -1)
        _crack(c, look, rng, 3, by0 + 3, 3, 1)
        _chip(c, look, 1, ly0)
        _chip(c, look, 13, ly1 - 1, (-1, -1))
    return c


def back(look, seed=12):
    c, rng = _front_like(look, seed, 16, 1, 15, 2, 14, front=False)
    (ly0, ly1), (by0, by1), _ = _band_rows()
    o = look.opts
    if o.get("straps"):
        for sx in (3, 11):
            _strap(c, look, sx, ly0, by1, rivets=(ly0 + 1, by1 - 2))
    if o.get("worn"):
        _crack(c, look, rng, 6, by0 + 2, 4, 1)
    return c


def side(look, seed=13):
    """East and west both (each sees the front on its own side): kept the same either way round."""
    c, rng = _front_like(look, seed, 16, 1, 15, 2, 14, front=False)
    (ly0, ly1), (by0, by1), _ = _band_rows()
    o = look.opts
    if o.get("panel"):
        _sunk(c, look, 4, by0 + 2, 12, by1 - 1)
        for y in range(by0 + 3, by1 - 2):
            for x in range(5, 11):
                c.put(x, y, look.tone(3) if rng.random() < 0.8 else look.tone(2))
    if o.get("worn"):
        _crack(c, look, rng, 10, by0 + 1, 4, -1)
        _chip(c, look, 14, ly0, (-1, 1))
    return c


def top(look, seed=14):
    """The lid's top: a polished slab, its edges rounded into the light, a line cut round it two in."""
    rng = random.Random(seed)
    c = Canvas()
    o = look.opts
    _polished(c, look, rng, 1, 1, 15, 15, base=4)
    _bevel(c, look, 1, 1, 15, 15, hi=6, lo=1)
    # the cut line: a groove (dark on its top and left runs, lit on the far lip)
    for x in range(3, 13):
        c.put(x, 3, look.tone(1))
        c.put(x, 12, look.tone(5))
    for y in range(3, 13):
        c.put(3, y, look.tone(1))
        c.put(12, y, look.tone(5))
    c.put(12, 3, look.tone(3))
    c.put(3, 12, look.tone(3))
    if o.get("straps"):
        for sx in (3, 11):
            for y in range(1, 15):
                c.put(sx, y, IRON[2])
                c.put(sx + 1, y, IRON[1])
            for y in (2, 7, 13):
                c.put(sx, y, IRON[3])
                c.put(sx + 1, y, IRON[2])
    if o.get("worn"):
        _chip(c, look, 1, 1)
        _chip(c, look, 14, 14, (-1, -1))
        _chip(c, look, 14, 1, (-1, 1))
    return c


def bottom(look, seed=15):
    rng = random.Random(seed)
    c = Canvas()
    _polished(c, look, rng, 0, 0, 16, 16, base=2)
    return c


def ledge(look, seed=16):
    rng = random.Random(seed)
    c = Canvas()
    _polished(c, look, rng, 0, 0, 16, 16, base=5)
    return c


def rim(look, seed=17):
    rng = random.Random(seed)
    c = Canvas()
    _polished(c, look, rng, 0, 0, 16, 16, base=4)
    return c


def inner(look, seed=18):
    """The box's insides: its walls' inner faces, darker, in the lid's shadow."""
    rng = random.Random(seed)
    c = Canvas()
    _polished(c, look, rng, 0, 0, 16, 16, base=2)
    for x in range(16):
        c.put(x, 16 - LID_Y, look.tone(3))      # the rim's lit edge at the top of each wall's inside
    return c


def floor(look, seed=19):
    rng = random.Random(seed)
    c = Canvas()
    _tiles(c, look, rng, 0, 0, 16, 16, tw=4, th=4, joint=look.tone(0))
    for y in range(16):
        for x in range(16):
            v = c.get(x, y)
            if v is not None and v not in (look.tone(0),):
                c.put(x, y, look.tone(1) if rng.random() < 0.5 else look.tone(2))
    return c


def pull(look):
    """The pull on the lid's front: 2 x 2 standing out one (front at 7..8 x 3..4, its top on row 15, its underside on row
    0, its east side at column 0 and its west at 15: where the model's own uvs fall)."""
    c = Canvas()
    if look.opts.get("straps"):
        f = {(7, 3): IRON[4], (8, 3): IRON[3], (7, 4): IRON[2], (8, 4): IRON[1]}
        top_, under, east, west = IRON[3], IRON[0], IRON[1], IRON[2]
    else:
        f = {(7, 3): look.hi, (8, 3): look.tone(5), (7, 4): look.tone(4), (8, 4): look.tone(2)}
        top_, under, east, west = look.tone(6), look.tone(1), look.tone(2), look.tone(4)
    for (x, y), col in f.items():
        c.put(x, y, col)
    for x in (7, 8):
        c.put(x, 15, top_)
        c.put(x, 0, under)
    for y in (3, 4):
        c.put(0, y, east)
        c.put(15, y, west)
    return c


def double_front(look, seed=21):
    """The 32-wide front of a double chest: the viewer's left half is the right half's (its x 1..16), the right the
    left half's (its x 0..15)."""
    c, rng = _front_like(look, seed, 32, 1, 31, 2, 30, tiles=False)
    (ly0, ly1), (by0, by1), _ = _band_rows()
    o = look.opts
    if o.get("panel"):
        # an arch either side of the pull, as on a single chest's front
        _arch(c, look, 7, by0 + 3)
        _arch(c, look, 21, by0 + 3)
    if o.get("straps"):
        for sx in (4, 26):
            _strap(c, look, sx, ly0, by1, rivets=(ly0 + 1, by0 + 2, by1 - 2))
    if o.get("worn"):
        _crack(c, look, rng, 24, by0 + 1, 5, -1)
        _crack(c, look, rng, 6, by0 + 3, 3, 1)
        _chip(c, look, 1, ly0)
        _chip(c, look, 29, ly1 - 1, (-1, -1))
    return c


def double_back(look, seed=22):
    c, rng = _front_like(look, seed, 32, 1, 31, 2, 30, front=False)
    (ly0, ly1), (by0, by1), _ = _band_rows()
    if look.opts.get("straps"):
        for sx in (4, 26):
            _strap(c, look, sx, ly0, by1, rivets=(ly0 + 1, by1 - 2))
    return c


def double_top(look, seed=23):
    """32 x 16: the double lid's top, x from west to east as seen from above (the right half's on the west)."""
    rng = random.Random(seed)
    c = Canvas(32)
    _polished(c, look, rng, 1, 1, 31, 15, base=4)
    _bevel(c, look, 1, 1, 31, 15, hi=6, lo=1)
    for x in range(3, 29):
        c.put(x, 3, look.tone(1))
        c.put(x, 12, look.tone(5))
    for y in range(3, 13):
        c.put(3, y, look.tone(1))
        c.put(28, y, look.tone(5))
    c.put(28, 3, look.tone(3))
    c.put(3, 12, look.tone(3))
    if look.opts.get("straps"):
        for sx in (4, 26):
            for y in range(1, 15):
                c.put(sx, y, IRON[2])
                c.put(sx + 1, y, IRON[1])
            for y in (2, 7, 13):
                c.put(sx, y, IRON[3])
                c.put(sx + 1, y, IRON[2])
    return c


def textures(look, bid="stone_chest"):
    """Every texture of a chest in look: name (under block/) -> image."""
    out = {
        f"{bid}_front": front(look).image(), f"{bid}_back": back(look).image(), f"{bid}_side": side(look).image(),
        f"{bid}_top": top(look).image(), f"{bid}_bottom": bottom(look).image(), f"{bid}_ledge": ledge(look).image(),
        f"{bid}_rim": rim(look).image(), f"{bid}_inner": inner(look).image(), f"{bid}_floor": floor(look).image(),
        f"{bid}_pull": pull(look).image(),
    }
    # a double's: the front and back seen from outside, the top from above. The front's viewer-left half is the
    # right half's; the back's viewer-left half (seen from behind) is the left half's; the top's west half the right's.
    df, db, dt = double_front(look), double_back(look), double_top(look)
    out[f"{bid}_front_right"], out[f"{bid}_front_left"] = df.crop(0, 16).image(), df.crop(16, 16).image()
    out[f"{bid}_back_left"], out[f"{bid}_back_right"] = db.crop(0, 16).image(), db.crop(16, 16).image()
    out[f"{bid}_top_right"], out[f"{bid}_top_left"] = dt.crop(0, 16).image(), dt.crop(16, 16).image()
    return out


# ================================================================================================= the data
# The look the chest is built in (Taran's card: A carved deepslate, B iron-bound, C polished basalt, D worn and cracked).
LOOK = "carved"
BID = "stone_chest"


def write_all(res, write):
    """Writes the chest's textures, models, blockstate, item, loot table, recipe and its recipe book advancement under
    res (src/main/resources); returns its English names."""
    assets = os.path.join(res, "assets", MOD)
    data = os.path.join(res, "data", MOD)
    for name, img in textures(LOOKS[LOOK], BID).items():
        path = os.path.join(assets, "textures", "block", name + ".png")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        img.save(path)
    for name, model in models(BID).items():
        write(os.path.join(assets, "models", "block", name + ".json"), model)
    write(os.path.join(assets, "models", "item", BID + ".json"), item_model(BID))
    # the block's model is only its particles: the chest is drawn by its renderer, as vanilla's chests are
    write(os.path.join(assets, "blockstates", BID + ".json"), {"variants": {"": {"model": f"{MOD}:block/{BID}"}}})
    # it drops itself (to a pickaxe: the block wants one), named as it was named, as a chest does; what it held spills
    write(os.path.join(data, "loot_tables", "blocks", BID + ".json"), {"type": "minecraft:block", "pools": [{
        "rolls": 1, "bonus_rolls": 0, "conditions": [{"condition": "minecraft:survives_explosion"}],
        "entries": [{"type": "minecraft:item", "name": f"{MOD}:{BID}",
                     "functions": [{"function": "minecraft:copy_name", "source": "block_entity"}]}]}],
        "random_sequence": f"{MOD}:blocks/{BID}"})
    # eight polished deepslate round a hollow, as eight planks make a chest
    stone = "minecraft:polished_deepslate"
    write(os.path.join(data, "recipes", BID + ".json"), {
        "type": "minecraft:crafting_shaped", "category": "misc", "key": {"#": {"item": stone}}, "pattern": ["###", "# #", "###"],
        "result": {"item": f"{MOD}:{BID}"}, "show_notification": True})
    write(os.path.join(data, "advancements", "recipes", "misc", BID + ".json"), {
        "parent": "minecraft:recipes/root",
        "criteria": {"has_polished_deepslate": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": [stone]}]}},
                     "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipe": f"{MOD}:{BID}"}}},
        "requirements": [["has_polished_deepslate", "has_the_recipe"]], "rewards": {"recipes": [f"{MOD}:{BID}"]},
        "sends_telemetry_event": False})
    return {f"block.{MOD}.{BID}": "Stone Chest", f"container.{MOD}.{BID}": "Stone Chest",
            f"container.{MOD}.{BID}_double": "Large Stone Chest"}


def sheet(path, look="carved", scale=8):
    tex = textures(LOOKS[look])
    names = sorted(tex)
    cols = 6
    rows = (len(names) + cols - 1) // cols
    im = Image.new("RGBA", (cols * (16 * scale + 4), rows * (16 * scale + 4)), (90, 90, 96, 255))
    for i, n in enumerate(names):
        t = tex[n].resize((16 * scale, 16 * scale), Image.NEAREST)
        im.paste(t, ((i % cols) * (16 * scale + 4), (i // cols) * (16 * scale + 4)), t)
    im.save(path)


if __name__ == "__main__":
    if len(sys.argv) >= 3 and sys.argv[1] == "--sheet":
        sheet(sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else "carved")
