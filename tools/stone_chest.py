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


# ================================================================================================= the themed chests
# 2026-12-02 (Taran: "Replace chests in bastions with blackstone chests, chests in fortresses with nether brick chests,
# chests in end cities with purpur chests, and chests in pyramids with sandstone chests, all being new blocks that work
# like retextured stone chests. Also replace chests in ocean ruins with either stone or sandstone chests."): the stone
# chest's shape, lid and slide in each structure's own stone, each carved with that structure's own mark. Painted by
# the same rules as the stone chest (the stone chest itself keeps its own painter above, picture for picture), with a
# few more ways to dress a face: bricks in running bond, big pillowed blocks, a pillar's flutes, a cut stone's smooth
# face between carved lines, a raw stone's clumps; carvings drawn as small sprites; and a second ramp for a chest whose
# lid and plinth are another stone, or which is gilded or inlaid.

class Theme(Look):
    """A themed chest's look over its stone's ramp.

    box, lid: how the box's faces and the lid's band are dressed ("polished", "bricks", "blocks", "flutes", "cut",
    "rough"); face: the box's front, if not as its other faces; brick: a brick's width and height, joint included. motif: the carving on the box's front (a MOTIFS key),
    side: on its ends; top: the lid's top ("groove", "rings", "bricks", "plain"); pull: "stone", "gold", "rod".
    trim: another Look for the lid and the plinth; accent: a ramp (darkest first) for gold or an inlay, which the
    motifs' letters a, b, c... name; inlay: the carvings and a line round the lid filled with the accent;
    flecks: gold flecks through the stone (how many to a face); lip: the lid's lower edge in the accent (gilded);
    moss: moss grown over the lid and down the box (how many patches to a face); cracks: worn, cracked and chipped."""

    def __init__(self, name, ramp, ink, hi, box="polished", lid="polished", face=None, brick=(6, 4), motif=None,
                 side=None, top="groove", pull="stone", trim=None, accent=None, inlay=False, flecks=0, lip=False,
                 moss=0, cracks=False):
        super().__init__(name, ramp, ink, hi)
        self.box, self.lid, self.face, self.brick, self.motif, self.side, self.top = box, lid, face, brick, motif, side, top
        self.lip, self.moss = lip, moss
        self.pull, self.trim, self.accent, self.inlay, self.flecks, self.cracks = pull, trim, accent, inlay, flecks, cracks

    def rims(self):
        """The look of the lid and the plinth."""
        return self.trim or self


# The structures' stones (each vanilla block's own ramp, darkest first, a shade darker and lighter at the ends for the
# carving's shadows and its catches of light):
# polished blackstone's purple-black greys (the bastions)
BLACKSTONE = ["#160F12", "#1F141C", "#29202A", "#312C36", "#3C3947", "#4E4B54", "#5F5C68"]
# the nether bricks' dark maroon (the fortresses)
NETHER_BRICK = ["#170B0E", "#211114", "#2B161A", "#33191E", "#3E1E24", "#48252B", "#56303A"]
# red nether bricks
RED_NETHER_BRICK = ["#2A0002", "#380305", "#470709", "#5A0F12", "#6B1317", "#7A1C1E", "#8C2A28"]
# purpur's lilac (the end cities)
PURPUR = ["#7A527A", "#906590", "#A472A3", "#AC7BAC", "#B286B2", "#BA95BA", "#C9ABC9"]
# end stone bricks' pale yellow
END_STONE = ["#A39C6E", "#BDB684", "#CECE96", "#D6D695", "#DDE4A5", "#E6F0B0", "#EEF6C9"]
# sandstone's sand (the desert pyramids and the warm ocean ruins)
SANDSTONE = ["#B49B62", "#C6AE71", "#D1BA8A", "#D5C496", "#DAD2A3", "#E3DBB0", "#EAE6C2"]
# gold, as gilded blackstone's (its dark rust round the flecks first)
GOLD = ["#451B03", "#7E450E", "#C07A0C", "#DA910F", "#F4C335", "#FCEE4B"]
# lapis, for an inlay in sandstone (the desert pyramid's own blue, brighter)
LAPIS = ["#1A2560", "#22348A", "#2B44A8", "#3A5BC4", "#5577D6", "#7A96E2"]
# stone bricks' greys, and mossy stone bricks' moss (a card's other chest for the cold ocean ruins)
STONE_BRICK = ["#4A494A", "#5A595A", "#636363", "#6E6E6E", "#7A797A", "#8B898B", "#9F9C9F"]
MOSS = ["#3E4A2A", "#525D39", "#5A6D41", "#627941", "#738552", "#7A8F55"]

# The carvings, drawn over a face: a digit is that tone of the stone's ramp, k its ink, h its catch of light,
# a b c ... the accent's tones (darkest first), and a dot leaves the face as it is. Each with the row of the box's front
# (its top) it sits on.
MOTIFS = {
    # the bastions: a piglin's snout, carved standing proud as on chiseled polished blackstone, its nostrils deep
    "snout": ([".6665.",
               "644443",
               "5k44k2",
               "5k33k2",
               ".2222.",
               "..111."], 7),
    # the same in gold (gilded)
    "gilded_snout": ([".ffed.",
                      "feeedc",
                      "ekeekb",
                      "ekddkb",
                      ".ccbb.",
                      "..1111"], 7),
    # the fortresses: chiseled nether bricks' square, sunk, a block standing in its middle
    "chiseled_square": (["666665",
                         "6kkkk2",
                         "6khhk2",
                         "6k53k2",
                         "6kkkk2",
                         "522221"], 7),
    # the fortresses' fences: three bars over the dark behind them
    "fence": (["54kk54kk54",
               "43kk43kk43",
               "43kk43kk43",
               "32kk32kk32",
               "32kk32kk32",
               "21kk21kk21"], 7),
    # the desert pyramids: chiseled sandstone's face, cut into the stone
    "glyph": (["00..00",
               "01..01",
               "..00..",
               ".0000.",
               ".0..0."], 8),
    # the same, inlaid in lapis
    "inlaid_glyph": (["bc..bc",
                      "ba..ba",
                      "..bc..",
                      ".bccb.",
                      ".b..b."], 8),
}


def _stamp(c, look, sprite, x0, y0):
    """Draws a carving's sprite with its top left at (x0, y0)."""
    acc = look.accent or look.ramp
    for j, row in enumerate(sprite):
        for i, ch in enumerate(row):
            if ch == ".":
                continue
            if ch == "k":
                col = look.ink
            elif ch == "h":
                col = look.hi
            elif ch.isdigit():
                col = look.tone(int(ch))
            else:
                col = acc[min(len(acc) - 1, ord(ch) - ord("a"))]
            c.put(x0 + i, y0 + j, col)


def _lips(c, look, x0, y0, sprite, carved="01k"):
    """The lit lip under and right of each carved pixel that stands next to the face (light from the top left)."""
    h, w = len(sprite), len(sprite[0])
    for j in range(h):
        for i in range(w):
            if sprite[j][i] not in carved:
                continue
            for di, dj in ((1, 0), (0, 1)):
                ii, jj = i + di, j + dj
                if (jj < h and ii < w and sprite[jj][ii] != ".") or c.get(x0 + ii, y0 + jj) is None:
                    continue
                c.put(x0 + ii, y0 + jj, look.tone(5))


def _bricks(c, look, rng, x0, y0, x1, y1, bw, bh, phase=0):
    """Bricks over [x0, x1) x [y0, y1) in running bond, bw x bh with their joints: each brick a shade of its own about
    the ramp's middle, lit along its top and left, a little darker at its foot, its joint dark."""
    shade = {}
    for y in range(y0, y1):
        ry, course = (y - y0) % bh, (y - y0) // bh
        shift = phase + (bw // 2) * (course % 2)
        for x in range(x0, x1):
            rx, n = (x - x0 + shift) % bw, (x - x0 + shift) // bw
            if ry == bh - 1 or rx == bw - 1:
                c.put(x, y, look.tone(0) if rng.random() < 0.85 else look.tone(1))
                continue
            if (course, n) not in shade:
                r = rng.random()
                shade[(course, n)] = 4 if r < 0.3 else 2 if r > 0.85 else 3
            k = shade[(course, n)]
            if ry == 0:
                v = k + (2 if rng.random() < 0.75 else 1)
            elif rx == 0:
                v = k + 1
            elif ry == bh - 2 and bh > 3:
                v = k - (1 if rng.random() < 0.6 else 0)
            else:
                v = k + (1 if rng.random() < 0.12 else -1 if rng.random() < 0.12 else 0)
            c.put(x, y, look.tone(v))


def _blocks(c, look, rng, x0, y0, x1, y1, bw, bh):
    """Big pillowed blocks over [x0, x1) x [y0, y1), as purpur's: each lit along its top and left, darkening toward its
    foot and right, its joint the ramp's darkest."""
    for y in range(y0, y1):
        ry = (y - y0) % bh
        for x in range(x0, x1):
            rx = (x - x0) % bw
            if ry == bh - 1 or rx == bw - 1:
                c.put(x, y, look.tone(0))
            elif ry == 0:
                c.put(x, y, look.tone(6) if rng.random() < 0.85 else look.tone(5))
            elif rx == 0:
                c.put(x, y, look.tone(5))
            else:
                # from the top left's 4 down to 2 at the far corner, a little mottled
                f = (rx / max(1, bw - 2) + ry / max(1, bh - 2)) / 2
                v = 4 - int(round(f * 2 + (rng.random() - 0.5) * 0.9))
                c.put(x, y, look.tone(max(2, min(4, v))))


def _flutes(c, look, rng, x0, y0, x1, y1, period=4):
    """A pillar's flutes up and down [x0, x1) x [y0, y1), as purpur pillars': a lit ridge, its face, and a groove."""
    pattern = [6, 5, 4, 1] if period == 4 else [6, 5, 1]
    for x in range(x0, x1):
        k = pattern[(x - x0) % period]
        for y in range(y0, y1):
            v = k if rng.random() > 0.12 else k - 1
            c.put(x, y, look.tone(v))


def _cut(c, look, rng, x0, y0, x1, y1):
    """Cut stone over [x0, x1) x [y0, y1), as cut sandstone: a smooth mottled face; on a band (the lid's, four high) a
    line cut along it a pixel under its top, on a taller face (the box's, under the lid's shadow) its top row lit."""
    _polished(c, look, rng, x0, y0, x1, y1, base=4)
    if y1 - y0 == 4:
        for x in range(x0 + 1, x1 - 1):
            c.put(x, y0 + 1, look.tone(2) if rng.random() < 0.85 else look.tone(1))
    else:
        for x in range(x0, x1):
            c.put(x, y0 + 1, look.tone(6) if rng.random() < 0.7 else look.tone(5))


def _rough(c, look, rng, x0, y0, x1, y1):
    """Raw stone over [x0, x1) x [y0, y1), as blackstone's: dark clumps and pale grains."""
    f = _field(rng, 32, 16, 3)
    for y in range(y0, y1):
        for x in range(x0, x1):
            v = f[y % 16][x % 32] + (rng.random() - 0.5) * 0.5
            k = 1 if v < 0.25 else 2 if v < 0.45 else 3 if v < 0.65 else 4 if v < 0.85 else 5
            c.put(x, y, look.tone(k))


def _dress(c, look, rng, style, x0, y0, x1, y1, base=4, brick=(6, 4)):
    """A face over [x0, x1) x [y0, y1) dressed in style (bricks brick[0] x brick[1])."""
    if style == "bricks":
        _bricks(c, look, rng, x0, y0, x1, y1, *brick)
    elif style == "blocks":
        _blocks(c, look, rng, x0, y0, x1, y1, 6, 7)
    elif style == "flutes":
        _flutes(c, look, rng, x0, y0, x1, y1)
    elif style == "cut":
        _cut(c, look, rng, x0, y0, x1, y1)
    elif style == "rough":
        _rough(c, look, rng, x0, y0, x1, y1)
    else:
        _polished(c, look, rng, x0, y0, x1, y1, base=base)


def _gild(c, rng, n, x0, y0, x1, y1):
    """n flecks of gold through the stone over [x0, x1) x [y0, y1), as gilded blackstone's: a bright grain in a
    darker gold, a speck of rust beside it."""
    for _ in range(n):
        x, y = rng.randrange(x0, x1), rng.randrange(y0, y1)
        if c.get(x, y) is None:
            continue
        c.put(x, y, GOLD[5] if rng.random() < 0.5 else GOLD[4])
        for dx, dy, k in ((1, 0, 3), (0, 1, 2), (-1, 1, 0)):
            if c.get(x + dx, y + dy) is not None and rng.random() < 0.7:
                c.put(x + dx, y + dy, GOLD[k])


def _moss(c, rng, n, x0, y0, x1, y1, top=False):
    """n patches of moss over [x0, x1) x [y0, y1), as on mossy stone bricks: a clump grown from the top down (from
    anywhere on a top), thinning as it goes."""
    for _ in range(n):
        x = rng.randrange(x0, x1)
        y = rng.randrange(y0, y1) if top else y0 + (1 if rng.random() < 0.5 else 0)
        for _ in range(rng.randint(4, 9)):
            if c.get(x, y) is not None:
                c.put(x, y, MOSS[rng.choice((2, 3, 3, 4, 5))])
                if c.get(x, y + 1) is not None and rng.random() < 0.4:
                    c.put(x, y + 1, MOSS[rng.choice((0, 1))])
            x += rng.choice((-1, 0, 1))
            y += rng.choice((0, 0, 1)) if not top else rng.choice((-1, 0, 1))
            x, y = max(x0, min(x1 - 1, x)), max(y0, min(y1 - 1, y))


def _theme_front_like(look, seed, width, motifs=(), back=False):
    """A front (or back) picture width wide: the lid's band, the box and the plinth, as _front_like, dressed by look;
    motifs: the box front's carvings, by the column of their left edge."""
    rng = random.Random(seed)
    c = Canvas(width)
    (ly0, ly1), (by0, by1), (py0, py1) = _band_rows()
    rims = look.rims()
    x0, x1, bx0, bx1 = 1, width - 1, 2, width - 2
    # the lid's band, its top edge rounded into the light and its lip in shadow
    _dress(c, rims, rng, look.lid, x0, ly0, x1, ly1, brick=look.brick)
    _bevel(c, rims, x0, ly0, x1, ly1, hi=6, lo=1)
    if look.inlay:
        # a line of the accent round the lid, a pixel under its top
        for x in range(x0 + 1, x1 - 1):
            c.put(x, ly0 + 1, look.accent[3] if (x - x0) % 4 else look.accent[2])
    # the box
    _dress(c, look, rng, look.box if back or not look.face else look.face, bx0, by0, bx1, by1, brick=look.brick)
    for x in range(bx0, bx1):
        c.put(x, by0, look.tone(0) if rng.random() < 0.7 else look.ink)
        c.put(x, by1 - 1, look.tone(1))
    for y in range(by0 + 1, by1 - 1):
        c.put(bx0, y, look.tone(5) if look.box not in ("blocks", "flutes") else c.get(bx0, y))
        c.put(bx1 - 1, y, look.tone(2))
    if not back:
        motif = MOTIFS.get(look.motif)
        if motif:
            sprite, row = motif
            for mx in motifs:
                _stamp(c, look, sprite, mx - len(sprite[0]) // 2, row)
                if look.motif in ("glyph",):
                    _lips(c, look, mx - len(sprite[0]) // 2, row, sprite)
    # the plinth
    _polished(c, rims, rng, x0, py0, x1, py1, base=3)
    for x in range(x0, x1):
        c.put(x, py0, rims.tone(5) if rng.random() < 0.8 else rims.tone(6))
        c.put(x, py1 - 1, rims.tone(1))
    c.put(x0, py0, rims.tone(6))
    c.put(x1 - 1, py0, rims.tone(3))
    if look.lip:
        # the lid's lower edge gilded: a gold band along its lip, lit along its top
        for x in range(x0, x1):
            c.put(x, ly1 - 1, look.accent[2] if (x - x0) % 5 else look.accent[1])
            if rng.random() < 0.35:
                c.put(x, ly1 - 1, look.accent[3])
    if look.flecks:
        _gild(c, rng, look.flecks * width // 16, x0, ly0, x1, py1)
    if look.moss:
        _moss(c, rng, look.moss * width // 16, x0, ly0, x1, ly1)
        _moss(c, rng, look.moss * width // 32, bx0, by0 + 1, bx1, by1 - 1)
    return c, rng


def theme_front(look, seed=31):
    c, rng = _theme_front_like(look, seed, 16, motifs=(8,))
    if look.cracks:
        (ly0, ly1), (by0, by1), _ = _band_rows()
        _crack(c, look, rng, 12, by0 + 1, 5, -1)
        _crack(c, look, rng, 3, by0 + 3, 3, 1)
        _chip(c, look.rims(), 1, ly0)
        _chip(c, look.rims(), 13, ly1 - 1, (-1, -1))
    return c


def theme_back(look, seed=32):
    c, rng = _theme_front_like(look, seed, 16, back=True)
    if look.cracks:
        _crack(c, look, rng, 6, _band_rows()[1][0] + 2, 4, 1)
    return c


def theme_side(look, seed=33):
    c, rng = _theme_front_like(look, seed, 16, back=True)
    (ly0, ly1), (by0, by1), _ = _band_rows()
    if look.side == "panel":
        _sunk(c, look, 4, by0 + 2, 12, by1 - 1)
        for y in range(by0 + 3, by1 - 2):
            for x in range(5, 11):
                c.put(x, y, look.tone(3) if rng.random() < 0.8 else look.tone(2))
    elif look.side == "flutes":
        _flutes(c, look, rng, 4, by0 + 1, 12, by1 - 1)
    if look.cracks:
        _crack(c, look, rng, 10, by0 + 1, 4, -1)
        _chip(c, look.rims(), 14, ly0, (-1, 1))
    return c


def _theme_top(look, seed, width):
    rng = random.Random(seed)
    c = Canvas(width)
    rims = look.rims()
    x1 = width - 1
    if look.top == "bricks":
        _bricks(c, rims, rng, 2, 2, x1 - 1, 14, *look.brick)
    else:
        _dress(c, rims, rng, "rough" if look.lid == "rough" else "polished", 1, 1, x1, 15)
    _bevel(c, rims, 1, 1, x1, 15, hi=6, lo=1)
    if look.top in ("groove", "rings"):
        # the cut line two in: a groove dark on its top and left runs, lit on its far lip
        for x in range(3, x1 - 2):
            c.put(x, 3, rims.tone(1))
            c.put(x, 12, rims.tone(5))
        for y in range(3, 13):
            c.put(3, y, rims.tone(1))
            c.put(x1 - 3, y, rims.tone(5))
        c.put(x1 - 3, 3, rims.tone(3))
        c.put(3, 12, rims.tone(3))
    if look.top == "rings":
        # as a purpur pillar's top: a second square cut inside the first, round a pillowed middle
        for x in range(5, x1 - 4):
            c.put(x, 5, rims.tone(1))
            c.put(x, 10, rims.tone(5))
        for y in range(5, 11):
            c.put(5, y, rims.tone(1))
            c.put(x1 - 5, y, rims.tone(5))
        for y in range(6, 10):
            for x in range(6, x1 - 5):
                c.put(x, y, rims.tone(5) if (x == 6 or y == 6) else rims.tone(4) if rng.random() < 0.7 else rims.tone(3))
    if look.inlay:
        # a lapis lozenge in the middle of each half's lid
        for cx in ([7] if width == 16 else [7, 23]):
            for (dx, dy, k) in ((0, -1, 4), (1, -1, 3), (-1, 0, 4), (0, 0, 3), (1, 0, 3), (2, 0, 2),
                                (0, 1, 3), (1, 1, 2)):
                c.put(cx + dx, 7 + dy, look.accent[k])
    if look.flecks:
        _gild(c, rng, look.flecks * width // 16, 1, 1, x1, 15)
    if look.moss:
        _moss(c, rng, look.moss * 2 * width // 16, 1, 1, x1, 15, top=True)
    if look.cracks:
        _chip(c, rims, 1, 1)
        _chip(c, rims, x1 - 1, 14, (-1, -1))
        _chip(c, rims, x1 - 1, 1, (-1, 1))
    return c


def theme_pull(look):
    """The pull: the lid's own stone, gold, or an end rod's white tip."""
    c = Canvas()
    if look.pull == "gold":
        g = GOLD
        f = {(7, 3): g[5], (8, 3): g[4], (7, 4): g[3], (8, 4): g[2]}
        top_, under, east, west = g[4], g[1], g[2], g[3]
    elif look.pull == "rod":
        f = {(7, 3): "#FFFFFF", (8, 3): "#F2EAF2", (7, 4): "#E6DCEA", (8, 4): "#BBA9C0"}
        top_, under, east, west = "#FFFFFF", "#8F7C95", "#CDBFD2", "#E6DCEA"
    else:
        r = look.rims()
        f = {(7, 3): r.hi, (8, 3): r.tone(5), (7, 4): r.tone(4), (8, 4): r.tone(2)}
        top_, under, east, west = r.tone(6), r.tone(1), r.tone(2), r.tone(4)
    for (x, y), col in f.items():
        c.put(x, y, col)
    for x in (7, 8):
        c.put(x, 15, top_)
        c.put(x, 0, under)
    for y in (3, 4):
        c.put(0, y, east)
        c.put(15, y, west)
    return c


def theme_textures(look, bid):
    """Every texture of a themed chest: name (under block/) -> image, as textures() names them."""
    rims = look.rims()
    out = {
        f"{bid}_front": theme_front(look).image(), f"{bid}_back": theme_back(look).image(),
        f"{bid}_side": theme_side(look).image(), f"{bid}_top": _theme_top(look, 34, 16).image(),
        f"{bid}_bottom": bottom(rims).image(), f"{bid}_ledge": ledge(rims).image(), f"{bid}_rim": rim(look).image(),
        f"{bid}_inner": inner(look).image(), f"{bid}_floor": floor(look).image(), f"{bid}_pull": theme_pull(look).image(),
    }
    df, _ = _theme_front_like(look, 41, 32, motifs=(9, 23))
    if look.cracks:
        (ly0, ly1), (by0, by1), _ = _band_rows()
        rng = random.Random(44)
        _crack(df, look, rng, 26, by0 + 1, 5, -1)
        _crack(df, look, rng, 5, by0 + 3, 3, 1)
        _chip(df, rims, 1, ly0)
        _chip(df, rims, 29, ly1 - 1, (-1, -1))
    db, _ = _theme_front_like(look, 42, 32, back=True)
    dt = _theme_top(look, 43, 32)
    out[f"{bid}_front_right"], out[f"{bid}_front_left"] = df.crop(0, 16).image(), df.crop(16, 16).image()
    out[f"{bid}_back_left"], out[f"{bid}_back_right"] = db.crop(0, 16).image(), db.crop(16, 16).image()
    out[f"{bid}_top_right"], out[f"{bid}_top_left"] = dt.crop(0, 16).image(), dt.crop(16, 16).image()
    return out


def _bs(**kw):
    return Theme(kw.pop("name"), BLACKSTONE, "#0C080A", "#6E6A78", **kw)


def _nb(**kw):
    return Theme(kw.pop("name"), NETHER_BRICK, "#0C0507", "#653B42", **kw)


def _pp(**kw):
    return Theme(kw.pop("name"), PURPUR, "#5E3F5E", "#DCC6DC", **kw)


def _ss(**kw):
    return Theme(kw.pop("name"), SANDSTONE, "#9A814C", "#F2F0D6", **kw)


# A stone brick chest, mossy: the cold ocean ruins' (Taran's ocean ruins card, 3 Dec 2026: "By ruin, new mossy chest in
# cold"), stone bricks round a polished lid, moss grown over the lid and down the box as on the ruins' own bricks
MOSSY_STONE_BRICK = Theme("mossy", STONE_BRICK, "#363536", "#B2AFB2", box="bricks", lid="polished", brick=(6, 4),
                          moss=3)

# The themed chests' looks, by chest: the card's options, first the one built
THEME_LOOKS = {
    "blackstone_chest": {
        # A: the bastion's polished bricks, a piglin's snout carved proud on its polished front
        "snout": _bs(name="snout", box="bricks", face="polished", brick=(6, 4), motif="snout"),
        # B: as A, gilded: the snout, the lid's lip and the pull gold
        "gilded": _bs(name="gilded", box="bricks", face="polished", brick=(6, 4), motif="gilded_snout", pull="gold",
                      accent=GOLD, lip=True),
        # C: the remnant: cracked bricks and chipped edges, no carving
        "cracked": _bs(name="cracked", box="bricks", brick=(6, 4), cracks=True),
    },
    "nether_brick_chest": {
        # A: nether bricks, chiseled nether bricks' square sunk in the front
        "chiseled": _nb(name="chiseled", box="bricks", lid="bricks", brick=(6, 4), motif="chiseled_square", top="bricks"),
        # B: as A, its lid and plinth red nether bricks
        "red": Theme("red", NETHER_BRICK, "#0C0507", "#653B42", box="bricks", lid="bricks", brick=(6, 4),
                     motif="chiseled_square", top="bricks",
                     trim=Look("red_trim", RED_NETHER_BRICK, "#1C0001", "#A03A34")),
        # C: the fortress's fence: three bars across the front
        "fence": _nb(name="fence", box="bricks", lid="bricks", brick=(6, 4), motif="fence", top="bricks"),
    },
    "purpur_chest": {
        # A: purpur blocks, a purpur pillar's top on the lid, an end rod's tip for its pull
        "blocks": _pp(name="blocks", box="blocks", top="rings", pull="rod"),
        # B: as A, its lid and plinth end stone
        "end_stone": Theme("end_stone", PURPUR, "#5E3F5E", "#DCC6DC", box="blocks", top="rings", pull="rod",
                           trim=Look("end_trim", END_STONE, "#8E875E", "#F6FAD8")),
        # C: purpur pillar: fluted up and down, a smooth lid
        "pillar": _pp(name="pillar", box="flutes", top="rings", side="flutes"),
    },
    "sandstone_chest": {
        # A: cut sandstone, chiseled sandstone's face cut in the front
        "glyph": _ss(name="glyph", box="cut", lid="cut", motif="glyph"),
        # B: as A, the face and a line round the lid inlaid in lapis
        "inlay": _ss(name="inlay", box="cut", lid="polished", motif="inlaid_glyph", accent=LAPIS, inlay=True),
        # C: weathered: plain cut sandstone, worn, cracked and chipped
        "weathered": _ss(name="weathered", box="cut", lid="cut", cracks=True),
    },
    # the cold ocean ruins' (0.35.4): mossy stone bricks
    "mossy_stone_brick_chest": {
        "mossy": MOSSY_STONE_BRICK,
    },
}


# ================================================================================================= the data
# The look the chest is built in (Taran's card: A carved deepslate, B iron-bound, C polished basalt, D worn and cracked).
LOOK = "carved"
BID = "stone_chest"

# The look each themed chest is built in (Taran's cards, 3 Dec 2026: the first of each in THEME_LOOKS, built while
# they wait), and the stone eight of which make one, as eight polished deepslate make the stone chest
THEME_LOOK = {"blackstone_chest": "snout", "nether_brick_chest": "chiseled", "purpur_chest": "blocks", "sandstone_chest": "glyph",
              "mossy_stone_brick_chest": "mossy"}
THEME_STONE = {"blackstone_chest": "minecraft:polished_blackstone", "nether_brick_chest": "minecraft:nether_bricks",
               "purpur_chest": "minecraft:purpur_block", "sandstone_chest": "minecraft:cut_sandstone",
               "mossy_stone_brick_chest": "minecraft:mossy_stone_bricks"}
THEME_NAMES = {"blackstone_chest": "Blackstone Chest", "nether_brick_chest": "Nether Brick Chest", "purpur_chest": "Purpur Chest",
               "sandstone_chest": "Sandstone Chest", "mossy_stone_brick_chest": "Mossy Stone Brick Chest"}
# every chest, the stone chest first
CHESTS = [BID] + list(THEME_LOOK)


def _write_chest(res, write, bid, tex, stone, name):
    """Writes one chest's textures, models, blockstate, item, loot table, recipe and its recipe book advancement under
    res (src/main/resources); returns its English names."""
    assets = os.path.join(res, "assets", MOD)
    data = os.path.join(res, "data", MOD)
    for tname, img in tex.items():
        path = os.path.join(assets, "textures", "block", tname + ".png")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        img.save(path)
    for mname, model in models(bid).items():
        write(os.path.join(assets, "models", "block", mname + ".json"), model)
    write(os.path.join(assets, "models", "item", bid + ".json"), item_model(bid))
    # the block's model is only its particles: the chest is drawn by its renderer, as vanilla's chests are
    write(os.path.join(assets, "blockstates", bid + ".json"), {"variants": {"": {"model": f"{MOD}:block/{bid}"}}})
    # it drops itself (to a pickaxe: the block wants one), named as it was named, as a chest does; what it held spills
    write(os.path.join(data, "loot_tables", "blocks", bid + ".json"), {"type": "minecraft:block", "pools": [{
        "rolls": 1, "bonus_rolls": 0, "conditions": [{"condition": "minecraft:survives_explosion"}],
        "entries": [{"type": "minecraft:item", "name": f"{MOD}:{bid}",
                     "functions": [{"function": "minecraft:copy_name", "source": "block_entity"}]}]}],
        "random_sequence": f"{MOD}:blocks/{bid}"})
    # eight of the stone round a hollow, as eight planks make a chest
    has = "has_" + stone.split(":")[1]
    write(os.path.join(data, "recipes", bid + ".json"), {
        "type": "minecraft:crafting_shaped", "category": "misc", "key": {"#": {"item": stone}}, "pattern": ["###", "# #", "###"],
        "result": {"item": f"{MOD}:{bid}"}, "show_notification": True})
    write(os.path.join(data, "advancements", "recipes", "misc", bid + ".json"), {
        "parent": "minecraft:recipes/root",
        "criteria": {has: {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": [stone]}]}},
                     "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipe": f"{MOD}:{bid}"}}},
        "requirements": [[has, "has_the_recipe"]], "rewards": {"recipes": [f"{MOD}:{bid}"]},
        "sends_telemetry_event": False})
    return {f"block.{MOD}.{bid}": name, f"container.{MOD}.{bid}": name, f"container.{MOD}.{bid}_double": "Large " + name}


def write_all(res, write):
    """Writes every chest's textures, models, blockstate, item, loot table, recipe and its recipe book advancement under
    res (src/main/resources): the stone chest (0.30.0) and the themed chests (0.34.8); returns their English names."""
    names = _write_chest(res, write, BID, textures(LOOKS[LOOK], BID), "minecraft:polished_deepslate", "Stone Chest")
    for bid, look in THEME_LOOK.items():
        names.update(_write_chest(res, write, bid, theme_textures(THEME_LOOKS[bid][look], bid), THEME_STONE[bid], THEME_NAMES[bid]))
    return names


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
