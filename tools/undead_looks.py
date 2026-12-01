"""Zombies' and skeletons' looks (Taran 2026-12-01: "Keep zombies and skeletons in separate groups and make a few
different textures for each").

Card picks (the recommended ones built while their cards are open, Taran's own where marked): four new looks for each,
vanilla's own retired (its cyan shirt with it); each zombie and each skeleton its own look, so a group is a mix of them
(Taran's pick); the zombies lost travellers, people the woods took: a woodcutter, a miner, a hooded hunter and a
farmer, in faded, torn clothes; the skeletons weathered by the woods: sun-bleached, moss-grown, old and cracked, and
ash-dark. Husks, strays and drowned keep vanilla's.

Drawn on the shapes of client.undead.UndeadModels, 64 x 64 each:
  * a zombie as a player is laid out (its left arm and leg have their own faces, not a mirror of the right ones), with
    the outer layer a player has (hat, jacket, sleeves, trouser legs): hoods, helmets, coats and wraps stand a little
    off the body, as a player's second layer does;
  * a skeleton as vanilla's, its ribcage open between the ribs, its thin limbs each with their own faces (vanilla
    mirrors the left ones), and an outer layer over every part for what clings to the bones (moss, rags).

Every texel is painted by where it lies on the body (the model's own frame: x to the mob's left, y down, z to its back,
in pixels), so a strap, a hem, a patch of moss or soot runs on across a box's edges and from one part to the next.
Painted like the mod's other textures and vanilla's mobs: short ramps of shades, hard pixels, clumped noise, light from
above. Nothing warm and no cyan (Taran's standing rules). Each look is a fixed picture (seeded): it only changes when
this file does.

python3 tools/undead_looks.py --sheet out.png    draws every look from the front, the side and the back, large
"""
import math, os, random, sys

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

MOD = "explorationremix"
W = H = 64


def hexc(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def ramp(*hexes):
    return [hexc(h) for h in hexes]


# ================================================================================================= the shapes
# A box of a model: where it lies in the texture (u, v), its size (w across, h down, d deep) and where its corner lies
# in the model's frame (x to the mob's left, y down, z to its back; pixels). Must match client.undead.UndeadModels.

class Box:
    def __init__(self, name, u, v, size, origin, outer=False):
        self.name, self.u, self.v = name, u, v
        self.w, self.h, self.d = size
        self.ox, self.oy, self.oz = origin
        self.outer = outer

    def texels(self):
        """Every texel of the box: (U, V, face, x, y, z), the texel's middle in the model's frame on the box's surface.
        Faces: top, bottom, right (the mob's right, x low), front (z low), left, back."""
        u, v, w, h, d = self.u, self.v, self.w, self.h, self.d
        ox, oy, oz = self.ox, self.oy, self.oz
        out = []
        for i in range(w):
            for k in range(d):
                # top and bottom: row 0 at the back
                out.append((u + d + i, v + k, "top", ox + i + 0.5, oy, oz + d - k - 0.5))
                out.append((u + d + w + i, v + k, "bottom", ox + i + 0.5, oy + h, oz + d - k - 0.5))
        for j in range(h):
            for k in range(d):
                # the right side runs from its back edge to its front edge; the left from its front to its back
                out.append((u + k, v + d + j, "right", ox, oy + j + 0.5, oz + d - k - 0.5))
                out.append((u + d + w + k, v + d + j, "left", ox + w, oy + j + 0.5, oz + k + 0.5))
            for i in range(w):
                # the front as seen facing the mob (column 0 on its right); the back as seen from behind it
                out.append((u + d + i, v + d + j, "front", ox + i + 0.5, oy + j + 0.5, oz))
                out.append((u + 2 * d + w + i, v + d + j, "back", ox + w - i - 0.5, oy + j + 0.5, oz + d))
        return out

    def local(self, x, y, z):
        """A point of the model's frame in the box's own: 0 to 1 across (from its right), down and back."""
        return (x - self.ox) / self.w, (y - self.oy) / self.h, (z - self.oz) / self.d


def zombie_boxes():
    """A zombie as a player is laid out (client.undead.UndeadModels.zombie): base boxes, then the outer layer."""
    base = [
        Box("head", 0, 0, (8, 8, 8), (-4, -8, -4)),
        Box("body", 16, 16, (8, 12, 4), (-4, 0, -2)),
        Box("right_arm", 40, 16, (4, 12, 4), (-8, 0, -2)),
        Box("left_arm", 32, 48, (4, 12, 4), (4, 0, -2)),
        Box("right_leg", 0, 16, (4, 12, 4), (-4, 12, -2)),
        Box("left_leg", 16, 48, (4, 12, 4), (0, 12, -2)),
    ]
    outer = [
        Box("hat", 32, 0, (8, 8, 8), (-4, -8, -4), True),
        Box("jacket", 16, 32, (8, 12, 4), (-4, 0, -2), True),
        Box("right_sleeve", 40, 32, (4, 12, 4), (-8, 0, -2), True),
        Box("left_sleeve", 48, 48, (4, 12, 4), (4, 0, -2), True),
        Box("right_pants", 0, 32, (4, 12, 4), (-4, 12, -2), True),
        Box("left_pants", 0, 48, (4, 12, 4), (0, 12, -2), True),
    ]
    return base, outer


def skeleton_boxes():
    """A skeleton (client.undead.UndeadModels.skeleton): vanilla's shape, each limb its own faces, an outer layer."""
    base = [
        Box("head", 0, 0, (8, 8, 8), (-4, -8, -4)),
        Box("body", 16, 16, (8, 12, 4), (-4, 0, -2)),
        Box("right_arm", 40, 16, (2, 12, 2), (-6, 0, -1)),
        Box("left_arm", 48, 16, (2, 12, 2), (4, 0, -1)),
        Box("right_leg", 0, 16, (2, 12, 2), (-3, 12, -1)),
        Box("left_leg", 8, 16, (2, 12, 2), (1, 12, -1)),
    ]
    outer = [
        Box("hat", 32, 0, (8, 8, 8), (-4, -8, -4), True),
        Box("jacket", 16, 32, (8, 12, 4), (-4, 0, -2), True),
        Box("right_sleeve", 40, 32, (2, 12, 2), (-6, 0, -1), True),
        Box("left_sleeve", 48, 32, (2, 12, 2), (4, 0, -1), True),
        Box("right_pants", 0, 32, (2, 12, 2), (-3, 12, -1), True),
        Box("left_pants", 8, 32, (2, 12, 2), (1, 12, -1), True),
    ]
    return base, outer


# ================================================================================================= noise

class Noise:
    """Smooth value noise over the model's frame, seeded: clumps of shade a few pixels across, the same on both sides of
    a box's edge."""

    def __init__(self, seed, cell=3.0):
        self.seed, self.cell = seed, cell

    def _h(self, i, j, k):
        n = (i * 73856093) ^ (j * 19349663) ^ (k * 83492791) ^ (self.seed * 2654435761)
        n = (n ^ (n >> 13)) * 1274126177 & 0xFFFFFFFF
        return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0

    def __call__(self, x, y, z, cell=None):
        c = cell or self.cell
        x, y, z = x / c, y / c, z / c
        i, j, k = math.floor(x), math.floor(y), math.floor(z)
        fx, fy, fz = x - i, y - j, z - k
        fx, fy, fz = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy), fz * fz * (3 - 2 * fz)
        def lerp(a, b, t): return a + (b - a) * t
        v = 0.0
        c00 = lerp(self._h(i, j, k), self._h(i + 1, j, k), fx)
        c10 = lerp(self._h(i, j + 1, k), self._h(i + 1, j + 1, k), fx)
        c01 = lerp(self._h(i, j, k + 1), self._h(i + 1, j, k + 1), fx)
        c11 = lerp(self._h(i, j + 1, k + 1), self._h(i + 1, j + 1, k + 1), fx)
        return lerp(lerp(c00, c10, fy), lerp(c01, c11, fy), fz)

    def jitter(self, x, y, z):
        """A fresh roll for one texel (0 to 1), the same every run."""
        return self._h(int(x * 2 + 1000), int(y * 2 + 2000), int(z * 2 + 3000) + 7)


def shade(pal, t):
    """A shade of a ramp (dark to light) for t from 0 to 1."""
    t = max(0.0, min(0.999, t))
    return pal[int(t * len(pal))]


# ================================================================================================= painting

class Canvas:
    """The texture being painted: texel by texel, with what each texel is (base or outer layer, which box, which face,
    where on the body)."""

    def __init__(self, base, outer):
        self.img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        self.px = self.img.load()
        self.base, self.outer = base, outer

    def paint(self, boxes, fn):
        """Paints every texel of the boxes with fn(box, face, x, y, z) -> a colour, or None to leave it clear."""
        for b in boxes:
            for (u, v, face, x, y, z) in b.texels():
                c = fn(b, face, x, y, z)
                if c is not None:
                    self.px[u, v] = c

    def get(self, b, face, x, y, z):
        for (u, v, f, tx, ty, tz) in b.texels():
            if f == face and abs(tx - x) < 0.01 and abs(ty - y) < 0.01 and abs(tz - z) < 0.01:
                return self.px[u, v]
        return None


def darker(c, k=0.82):
    return (int(c[0] * k), int(c[1] * k), int(c[2] * k), c[3])


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3)) + (255,)


def is_part(b, *names):
    return b.name in names


def limb(b):
    return b.name in ("right_arm", "left_arm", "right_leg", "left_leg", "right_sleeve", "left_sleeve", "right_pants",
                      "left_pants")


def arm(b):
    return b.name in ("right_arm", "left_arm", "right_sleeve", "left_sleeve")


def leg(b):
    return b.name in ("right_leg", "left_leg", "right_pants", "left_pants")


def head(b):
    return b.name in ("head", "hat")


def body(b):
    return b.name in ("body", "jacket")


def side_of(b):
    """+1 for the mob's left limbs, -1 for its right ones, 0 for the head and body."""
    return 1 if b.name.startswith("left") else -1 if b.name.startswith("right") else 0


# ================================================================================================= preview

def preview(img, kind, yaw, scale=10, pose=None):
    """A picture of a look on its model from yaw degrees round (0: facing the viewer), drawn texel by texel back to front
    with vanilla's face light (top brightest, the bottom darkest). Pose: the arms held out (a zombie, an aiming skeleton)."""
    base, outer = zombie_boxes() if kind == "zombie" else skeleton_boxes()
    px = img.load()
    a = math.radians(yaw)
    ca, sa = math.cos(a), math.sin(a)
    quads = []
    inflate = {"hat": 0.5}
    for b in base + outer:
        g = inflate.get(b.name, 0.25) if b.outer else 0.0
        held = pose == "arms" and arm(b)
        # arms held out in front: about the shoulder (y 2), turned forward a quarter
        for (u, v, face, x, y, z) in b.texels():
            c = px[u, v]
            if c[3] == 0:
                continue
            # the texel's four corners on its face, the box grown by g
            corners = _corners(b, face, x, y, z, g)
            pts = []
            for (cx, cy, cz) in corners:
                if held:
                    # rotate about the shoulder pivot (x, 2, 0) by -90 degrees about x: down becomes forward (-z)
                    ry, rz = cy - 2.0, cz
                    cy, cz = 2.0 + rz, -ry
                # turn the model about y and look at it from its front (-z): its left (+x) is on the picture's right
                wx = cx * ca - cz * sa
                wz = cx * sa + cz * ca
                pts.append((wx, cy, wz))
            depth = sum(p[2] for p in pts) / 4.0
            light = {"top": 1.0, "bottom": 0.5, "front": 0.8, "back": 0.8, "right": 0.6, "left": 0.6}[face]
            if held:
                light = {"front": 0.5, "back": 1.0, "top": 0.8, "bottom": 0.8}.get(face, light)
            quads.append((depth, pts, tuple(int(ch * light) for ch in c[:3])))
    quads.sort(key=lambda q: -q[0])
    size = (int(24 * scale), int(40 * scale))
    pic = Image.new("RGB", size, (58, 62, 70))
    d = ImageDraw.Draw(pic)
    for depth, pts, col in quads:
        d.polygon([(size[0] / 2 + p[0] * scale, size[1] * 0.25 + (p[1] + 2) * scale) for p in pts], fill=col)
    return pic


def _corners(b, face, x, y, z, g):
    h = 0.5
    x0, x1 = b.ox - g, b.ox + b.w + g
    y0, y1 = b.oy - g, b.oy + b.h + g
    z0, z1 = b.oz - g, b.oz + b.d + g
    # scale the texel's place out to the grown box
    def sx(v): return x0 + (v - b.ox) * (x1 - x0) / b.w
    def sy(v): return y0 + (v - b.oy) * (y1 - y0) / b.h
    def sz(v): return z0 + (v - b.oz) * (z1 - z0) / b.d
    if face in ("front", "back"):
        zz = z0 if face == "front" else z1
        return [(sx(x - h), sy(y - h), zz), (sx(x + h), sy(y - h), zz), (sx(x + h), sy(y + h), zz), (sx(x - h), sy(y + h), zz)]
    if face in ("right", "left"):
        xx = x0 if face == "right" else x1
        return [(xx, sy(y - h), sz(z - h)), (xx, sy(y - h), sz(z + h)), (xx, sy(y + h), sz(z + h)), (xx, sy(y + h), sz(z - h))]
    yy = y0 if face == "top" else y1
    return [(sx(x - h), yy, sz(z - h)), (sx(x + h), yy, sz(z - h)), (sx(x + h), yy, sz(z + h)), (sx(x - h), yy, sz(z + h))]


def sheet(looks, kind, path, scale=8):
    """Every look of a kind from the front, a three-quarter turn, the side and the back, one row each, with the texture."""
    views = [(0, None), (35, None), (90, None), (180, None), (-90, None), (20, "arms")]
    rows = []
    for name, img in looks.items():
        pics = [preview(img, kind, yaw, scale, pose) for yaw, pose in views]
        tex = img.resize((64 * 4, 64 * 4), Image.NEAREST)
        bg = Image.new("RGBA", tex.size, (90, 90, 96, 255))
        bg.alpha_composite(tex)
        w = sum(p.width for p in pics) + bg.width + 10 * (len(pics) + 1)
        h = max(max(p.height for p in pics), bg.height)
        row = Image.new("RGB", (w, h + 24), (40, 42, 48))
        x = 0
        for p in pics:
            row.paste(p, (x, 24))
            x += p.width + 10
        row.paste(bg.convert("RGB"), (x, 24))
        ImageDraw.Draw(row).text((6, 6), name, fill=(230, 230, 230))
        rows.append(row)
    out = Image.new("RGB", (max(r.width for r in rows), sum(r.height for r in rows)), (40, 42, 48))
    y = 0
    for r in rows:
        out.paste(r, (0, y))
        y += r.height
    out.save(path)


# ================================================================================================= materials

def tex_at(b, face, x, y, z):
    """A texel's place on its face as whole pixels: (col, row). The front: col 0 on the mob's right; the back: col 0 on
    its left (as seen from behind); a side: col 0 at its front edge; the top and bottom: col 0 on the mob's right, row 0
    at the front."""
    if face == "front":
        return int(math.floor(x - b.ox)), int(math.floor(y - b.oy))
    if face == "back":
        return int(math.floor(b.ox + b.w - x)), int(math.floor(y - b.oy))
    if face in ("right", "left"):
        return int(math.floor(z - b.oz)), int(math.floor(y - b.oy))
    return int(math.floor(x - b.ox)), int(math.floor(z - b.oz))


def from_map(rows, legend, b, face, x, y, z):
    """A colour from a picture drawn as rows of letters (see tex_at for which way it lies), or None for a space or a
    dot (clear)."""
    col, row = tex_at(b, face, x, y, z)
    if row < 0 or row >= len(rows) or col < 0 or col >= len(rows[row]):
        return None
    ch = rows[row][col]
    if ch in " .":
        return None
    c = legend[ch]
    return c(x, y, z) if callable(c) else c


def skin(pal, n, x, y, z, face, rough=0.3, bias=0.0):
    """Skin: clumped shades with a little grain, darker underneath."""
    t = 0.5 + bias + (n(x, y, z) - 0.5) * 1.2 + (n.jitter(x, y, z) - 0.5) * rough
    if face == "bottom":
        t -= 0.3
    elif face == "top":
        t += 0.08
    return shade(pal, t)


def cloth(pal, n, x, y, z, face, bias=0.0, folds=0.35, grain=0.22):
    """Cloth: long soft folds down it, a fine grain, darker underneath and low on each part."""
    t = 0.55 + bias + (n(x * 1.6, y * 0.45, z * 1.6, 3.0) - 0.5) * 2 * folds + (n.jitter(x, y, z) - 0.5) * grain
    if face == "bottom":
        t -= 0.3
    elif face == "top":
        t += 0.1
    return shade(pal, t)


def hem(n, b, x, y, z, line, ragged=1.5):
    """Whether this texel lies above a torn edge running round its part line pixels down from the part's top: the edge
    wanders up and down by ragged."""
    return y - b.oy < line + (n(x * 3.1, 0.0, z * 3.1, 1.7) - 0.5) * 2 * ragged


# ================================================================================================= zombies
# Skins: all green, as a zombie should read, each its own green: dark to light.
SKIN_WOODCUTTER = ramp("#2c4220", "#365229", "#416233", "#4d733b", "#5c8445", "#6c9452")   # vanilla's mossy mid green
SKIN_MINER = ramp("#36472f", "#435739", "#506845", "#5f7a52", "#6f8b60", "#829d72")         # pallid grey-green
SKIN_HUNTER = ramp("#2b3d35", "#354a40", "#41584c", "#4e6759", "#5d7867", "#6f8a77")        # cold blue-green
SKIN_FARMER = ramp("#3b4d27", "#4a5f31", "#5a713b", "#6a8446", "#7b9653", "#8ea863")        # sallow sage
EYE = hexc("#141613")
MOUTH = hexc("#1b2117")
TOOTH = hexc("#b9bdae")
BONE = ramp("#9a9d90", "#b5b8aa", "#cfd1c4")
WOUND = ramp("#1f2a1b", "#2a3824", "#34452c")       # dark rot, green-black, nothing red
BOOT = ramp("#1f1f1f", "#2a2928", "#353331", "#423f3c", "#4f4b47")
STRAP = ramp("#1c1c1d", "#262628", "#313134", "#3d3d41")
METAL = ramp("#4d5258", "#656b72", "#80868d", "#9ca2a8", "#b8bdc2")
STITCH = hexc("#9a9ea6")


class Look:
    """One look: paints each part of its model. A look's parts are methods named for the boxes (head, hat, body, jacket,
    arm, sleeve, leg, pants), each (box, face, x, y, z) -> a colour, or None to leave the texel clear."""
    kind = "zombie"

    def __init__(self, seed):
        self.n = Noise(seed)
        self.r = random.Random(seed)

    def texture(self):
        base, outer = zombie_boxes() if self.kind == "zombie" else skeleton_boxes()
        cv = Canvas(base, outer)
        cv.paint(base + outer, self.part)
        return cv.img

    def part(self, b, face, x, y, z):
        c = self.paint(b, face, x, y, z)
        if c is None:
            return None
        # what the light hardly reaches: a limb's inner side, the body's sides under the arms, the lowest row of a limb
        k = 1.0
        if limb(b) and ((side_of(b) < 0 and face == "left") or (side_of(b) > 0 and face == "right")):
            k *= 0.84
        if body(b) and face in ("left", "right"):
            k *= 0.9
        return darker(c, k) if k < 1.0 else c

    def paint(self, b, face, x, y, z):
        name = b.name
        if name == "head": return self.head(b, face, x, y, z)
        if name == "hat": return self.hat(b, face, x, y, z)
        if name == "body": return self.body(b, face, x, y, z)
        if name == "jacket": return self.jacket(b, face, x, y, z)
        if name.endswith("_arm"): return self.arm(b, face, x, y, z)
        if name.endswith("_sleeve"): return self.sleeve(b, face, x, y, z)
        if name.endswith("_leg"): return self.leg(b, face, x, y, z)
        if name.endswith("_pants"): return self.pants(b, face, x, y, z)
        return None

    # by default the outer layer is clear
    def hat(self, b, face, x, y, z): return None
    def jacket(self, b, face, x, y, z): return None
    def sleeve(self, b, face, x, y, z): return None
    def pants(self, b, face, x, y, z): return None


def plaid(x, y, z, face, base, dark, cross, light, n):
    """A woodcutter's check: bands two wide every four, down and round; light where neither runs, the middle shade
    where one does, darkest where they cross; a fine light thread now and then; faded in clumps."""
    across = x if face in ("front", "back", "top", "bottom") else z
    down = y if face not in ("top", "bottom") else z
    vb = math.floor(across + 8) % 4 < 2
    hb = math.floor(down + 8) % 4 < 2
    c = cross if (vb and hb) else dark if (vb or hb) else base
    t = n(x * 1.3, y * 0.5, z * 1.3, 3.0)
    if t > 0.72: c = mix(c, light, 0.3)
    elif t < 0.25: c = darker(c, 0.88)
    return c


# ------------------------------------------------------------------------------------------------- the woodcutter

class Woodcutter(Look):
    """A woodcutter in a checked flannel shirt (slate blue and charcoal) with braces, sleeves rolled, a knitted cap, a
    scraggly beard, dark trousers and boots. The left sleeve is torn off, a bite in that forearm."""
    SKIN = SKIN_WOODCUTTER
    HAIR = ramp("#1e231b", "#262c22", "#2f3629")
    BEARD = ramp("#24281f", "#2d3227", "#373d30", "#41473a")
    CAP = ramp("#262b35", "#2f3541", "#39404e", "#444c5c", "#505969")
    SHIRT = (hexc("#6a7aa2"), hexc("#46537a"), hexc("#2b3350"), hexc("#8191b6"))
    TROUSERS = ramp("#33353a", "#3d4045", "#484b51", "#54575e", "#61656c")

    FACE = ["hhhhhhhh",
            "hhhhhhhh",
            "sDssssDs",
            "sddssdds",
            "seessees",
            "bssnnswb",
            "bbmtmmbb",
            "bbbbbbbb"]

    def legend(self, x, y, z, face):
        n = self.n
        return {"h": shade(self.HAIR, n(x, y, z)), "s": skin(self.SKIN, n, x, y, z, face, bias=0.1),
                "d": skin(self.SKIN, n, x, y, z, face, bias=-0.25), "D": skin(self.SKIN, n, x, y, z, face, bias=-0.4),
                "n": skin(self.SKIN, n, x, y, z, face, bias=0.3), "e": EYE, "m": MOUTH, "t": TOOTH,
                "b": shade(self.BEARD, n(x * 2, y * 2, z * 2) * 0.8 + n.jitter(x, y, z) * 0.3),
                "w": WOUND[1]}

    def head(self, b, face, x, y, z):
        n = self.n
        L = self.legend(x, y, z, face)
        if face == "front":
            return from_map(self.FACE, L, b, face, x, y, z)
        col, row = tex_at(b, face, x, y, z)
        if face == "top":
            return L["h"]
        if face == "bottom":
            # the jaw's underside: beard to the front, the neck behind
            return L["b"] if row <= 3 else skin(self.SKIN, n, x, y, z, face, bias=-0.15)
        if face in ("right", "left"):
            # hair down to the ear, a sideburn running into the beard, the ear a shadow
            if row <= 3 - (col >= 6): return L["h"]
            if col <= 2 and row >= 4: return L["b"]
            if col in (4, 5) and row in (4, 5): return L["d"]
            return L["s"]
        # the back: hair down to the nape, then the neck
        if row <= 5 - (col in (0, 7)) + (col in (3, 4)): return L["h"]
        return skin(self.SKIN, n, x, y, z, face, bias=-0.1)

    def hat(self, b, face, x, y, z):
        """A knitted cap pulled down to the brows, its turned-up band ribbed."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        band = {"front": 1, "back": 3, "right": 2, "left": 2}.get(face)
        if face == "bottom":
            return None
        if face == "top":
            c = shade(self.CAP, 0.45 + (n(x * 2, y, z * 2) - 0.5) * 0.8 + (n.jitter(x, y, z) - 0.5) * 0.3)
            # a small hole worn through on the crown
            return None if (col, row) in ((5, 2), (5, 3)) else c
        if face in ("right", "left") and band is not None:
            # the band dips from the brow to the nape
            band = 1 + (col >= 3) + (col >= 6)
        if row < band:
            # knitted: faint ribs down it
            rib = (col % 2) * 0.12
            return shade(self.CAP, 0.4 + rib + (n(x * 2, y * 2, z * 2) - 0.5) * 0.5)
        if row == band:
            # the turned-up band, ribbed brighter
            return shade(self.CAP, 0.7 + (col % 2) * 0.25)
        return None

    def body(self, b, face, x, y, z):
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face == "bottom":
            return shade(self.TROUSERS, 0.3)
        # trousers from the waist (row 10), a belt over their top
        if row >= 10 and face != "top":
            if row == 10:
                if face == "front" and col in (3, 4):
                    return METAL[3] if col == 3 else METAL[1]  # the buckle
                return shade(STRAP, 0.45 + n.jitter(x, y, z) * 0.5)
            return cloth(self.TROUSERS, n, x, y, z, face, bias=-0.05)
        # the open neck, the placket and its buttons
        if face == "front":
            if (row == 0 and 2 <= col <= 5) or (row == 1 and 3 <= col <= 4):
                return skin(self.SKIN, n, x, y, z, face, bias=0.05)
            if row == 2 and col == 3:
                return skin(self.SKIN, n, x, y, z, face, bias=-0.2)
            if col == 4 and 2 <= row <= 9:
                return METAL[2] if row in (4, 7) else darker(plaid(x, y, z, face, *self.SHIRT, n), 0.8)
        # torn through low on the back: rot showing
        if face == "back" and 6 <= row <= 8 and 1 <= col <= 3 and n(x * 3, y * 3, z) > 0.42:
            return WOUND[int(n.jitter(x, y, z) * 2.99)]
        return plaid(x, y, z, face, *self.SHIRT, n)

    def braces(self, face, col, row):
        if face == "front":
            return col in (1, 6)
        if face == "top":
            return col in (1, 6)
        if face == "back":
            # a Y: from each shoulder in to the middle, then down to the waist
            if row <= 5:
                return col in (1 + row * 2 // 5, 6 - row * 2 // 5)
            return col in (3, 4)
        return False

    def jacket(self, b, face, x, y, z):
        """The shirt's tail hanging out over the trousers at the mob's left front, ragged."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face == "front" and row in (10, 11) and col >= 4 and not (row == 11 and col in (5, 7)):
            return plaid(x, y, z, face, *self.SHIRT, n)
        if face == "left" and row == 10 and col <= 1:
            return plaid(x, y, z, face, *self.SHIRT, n)
        return None

    def arm(self, b, face, x, y, z):
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        left = side_of(b) > 0
        # the right sleeve rolled to the elbow; the left torn off short, ragged
        top = row < 4 if not left else hem(n, b, x, y, z, 2.5, 1.2)
        if face == "top":
            return plaid(x, y, z, face, *self.SHIRT, n)
        if face == "bottom":
            return skin(self.SKIN, n, x, y, z, face, bias=-0.1)  # the hand
        if top:
            return plaid(x, y, z, face, *self.SHIRT, n)
        if left and face in ("left", "front") and 5 <= row <= 8:
            # a bite in the forearm: dark rot round the bone
            k = n(x * 4, y * 2, z * 4)
            if (face == "left" and 1 <= col <= 2 and 6 <= row <= 7):
                return BONE[1 + (row == 6)]
            if k > 0.45:
                return WOUND[int(n.jitter(x, y, z) * 2.99)]
        # forearm and hand: darker toward the hand, knuckles
        bias = -0.05 - (row >= 10) * 0.12
        if row == 11 and face == "front":
            return skin(self.SKIN, n, x, y, z, face, bias=-0.35)
        return skin(self.SKIN, n, x, y, z, face, bias=bias)

    def sleeve(self, b, face, x, y, z):
        """The rolled cuff above the right elbow; the torn left sleeve's ragged edge."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face in ("top", "bottom"):
            return None
        if side_of(b) < 0 and row in (4, 5):
            return darker(plaid(x, y, z, face, *self.SHIRT, n), 1.08 if row == 4 else 0.85)
        return None

    def leg(self, b, face, x, y, z):
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        left = side_of(b) > 0
        if face == "bottom":
            return BOOT[0]
        if row >= 9 and face != "top":
            # boots: laced up the front, a dark sole
            if row == 11:
                return BOOT[1]
            if face == "front" and col in (1, 2) and row in (9, 10):
                return METAL[1] if (col + row) % 2 == 0 else BOOT[3]
            return shade(BOOT, 0.45 + (n(x * 2, y, z * 2) - 0.5) * 0.6)
        if left and face in ("front", "left") and 5 <= row <= 7 and n(x * 3, y * 2.5, z * 3) > 0.5:
            # a rent in the trousers over the shin
            return skin(self.SKIN, n, x, y, z, face, bias=-0.15)
        bias = 0.08 if (not left and face == "front" and row in (4, 5)) else 0.0  # a worn knee
        return cloth(self.TROUSERS, n, x, y, z, face, bias=bias)

    def pants(self, b, face, x, y, z):
        """The boots' shafts, standing a little off the trousers."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face in ("top", "bottom"):
            return None
        if row == 9:
            return shade(BOOT, 0.7 + n.jitter(x, y, z) * 0.3)
        if row == 10 and face != "front":
            return shade(BOOT, 0.45 + n.jitter(x, y, z) * 0.3)
        return None



# ------------------------------------------------------------------------------------------------- the miner

class Miner(Look):
    """A miner the caves let go of: a dented steel helmet with a dead lamp, a long charcoal work coat over a grey shirt,
    a belt, patched trousers, steel-capped boots, soot everywhere but where goggles sat. The left sleeve is torn away, a
    gash to the bone in that forearm."""
    SKIN = SKIN_MINER
    SOOT = ramp("#22251f", "#2b2f28", "#353a31")
    HAIR = ramp("#1f2120", "#282a29", "#313432")
    COAT = ramp("#26292e", "#2f3238", "#383c43", "#42474f", "#4d535c", "#59606a")
    SHIRT = ramp("#4f535a", "#5a5f67", "#666b74", "#737882")
    TROUSERS = ramp("#3c4047", "#464b53", "#51565f", "#5c626c", "#686e79")
    LENS = ramp("#56657a", "#7c90a8", "#a9bccf")

    FACE = ["hhhhhhhh",
            "hhhhhhhh",
            "xxsxxsxx",
            "lllxxlll",
            "leelleel",
            "lllnnlll",
            "xsmmmmsx",
            "xxssssxx"]

    def legend(self, x, y, z, face):
        n = self.n
        return {"h": shade(self.HAIR, n(x, y, z)), "s": skin(self.SKIN, n, x, y, z, face, bias=-0.1),
                "l": skin(self.SKIN, n, x, y, z, face, bias=0.25, rough=0.15), "n": skin(self.SKIN, n, x, y, z, face, bias=0.4),
                "x": shade(self.SOOT, n(x * 2, y * 2, z * 2) * 0.7 + n.jitter(x, y, z) * 0.4),
                "e": EYE, "m": MOUTH}

    def sooty(self, x, y, z, k=0.55):
        return self.n(x * 1.7 + 40, y * 1.2, z * 1.7, 2.5) > k

    def head(self, b, face, x, y, z):
        n = self.n
        L = self.legend(x, y, z, face)
        if face == "front":
            return from_map(self.FACE, L, b, face, x, y, z)
        col, row = tex_at(b, face, x, y, z)
        if face == "top":
            return L["h"]
        if face == "bottom":
            return skin(self.SKIN, n, x, y, z, face, bias=-0.15)
        if row <= 2 or (face == "back" and row <= 4):
            return L["h"]
        if face in ("right", "left") and col in (4, 5) and row in (4, 5):
            return skin(self.SKIN, n, x, y, z, face, bias=-0.3)  # the ear
        return L["x"] if self.sooty(x, y, z) else L["s"]

    def hat(self, b, face, x, y, z):
        """A steel helmet: a dome with a ridge, a dent, scratches, a brim all round, a dead lamp on its front."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face == "bottom":
            return None
        def steel(bias=0.0):
            t = 0.5 + bias + (n(x * 2, y * 2, z * 2) - 0.5) * 0.5 + (n.jitter(x, y, z) - 0.5) * 0.2
            if n.jitter(x + 9, y, z) > 0.93:
                t += 0.3  # a scratch
            return shade(METAL, t)
        if face == "top":
            if (col, row) in ((5, 4), (5, 5), (6, 5)):
                return shade(METAL, 0.12)  # a dent
            if row == 0 and col in (3, 4):
                return STRAP[1]  # the lamp's top
            return steel(0.2 if col in (3, 4) else 0.0)
        brim = 1 if face == "front" else 2
        if row < brim:
            if face == "front" and row == 0 and col in (2, 3, 4, 5):
                # the lamp: a dark housing round a dead lens
                return STRAP[2] if col in (2, 5) else self.LENS[1 + (col == 3)]
            return steel(-0.05)
        if row == brim:
            return steel(0.32)
        return None

    def body(self, b, face, x, y, z):
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face == "bottom":
            return shade(self.COAT, 0.2)
        coat = cloth(self.COAT, n, x, y, z, face)
        if self.sooty(x, y, z, 0.62):
            coat = darker(coat, 0.86)
        if face == "front":
            if row == 9:
                return METAL[3] if col == 3 else METAL[1] if col == 4 else shade(STRAP, 0.4 + n.jitter(x, y, z) * 0.5)
            if col in (3, 4) and row <= 8:
                # the grey shirt in the coat's opening, buttoned
                if col == 3 and row in (2, 5):
                    return METAL[1]
                return cloth(self.SHIRT, n, x, y, z, face, bias=-0.05 * (col == 4))
            if col in (2, 5) and row <= 2:
                return shade(self.COAT, 0.85)  # the lapels
            if col == 2 and row in (4, 7):
                return METAL[2]
            if row == 6 and col in (0, 1, 6, 7):
                return shade(self.COAT, 0.05)  # the pockets' flaps
        if face == "back" and row >= 7 and col in (3, 4):
            return shade(self.COAT, 0.08 + 0.1 * (col == 4))  # the vent up the coat's tail
        if row == 9 and face in ("right", "left", "back"):
            return shade(STRAP, 0.4 + n.jitter(x, y, z) * 0.5)
        return coat

    def jacket(self, b, face, x, y, z):
        """The coat's collar, turned up round the neck."""
        col, row = tex_at(b, face, x, y, z)
        if face == "top":
            return shade(self.COAT, 0.75) if row == 3 or (row >= 2 and col in (0, 7)) else None
        if row == 0 and (face in ("back", "right", "left") or (face == "front" and col not in (3, 4))):
            return shade(self.COAT, 0.7 + 0.15 * (face == "front"))
        return None

    def arm(self, b, face, x, y, z):
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        left = side_of(b) > 0
        if face == "bottom":
            return skin(self.SKIN, n, x, y, z, face, bias=-0.15)
        sleeve = row <= 9 if not left else hem(n, b, x, y, z, 5.0, 1.3)
        if face == "top" or sleeve:
            c = cloth(self.COAT, n, x, y, z, face)
            return darker(c, 0.85) if (not left and row == 9) else c
        if left and face in ("left", "front") and 6 <= row <= 9:
            if face == "left" and col in (1, 2) and row in (7, 8):
                return BONE[2 - (row == 8)]
            if n(x * 4 + 7, y * 2, z * 4) > 0.42:
                return WOUND[int(n.jitter(x, y, z) * 2.99)]
        if self.sooty(x, y, z, 0.5):
            return shade(self.SOOT, 0.3 + n.jitter(x, y, z) * 0.6)
        return skin(self.SKIN, n, x, y, z, face, bias=-0.05 - (row >= 10) * 0.1)

    def sleeve(self, b, face, x, y, z):
        """The right sleeve's heavy cuff."""
        col, row = tex_at(b, face, x, y, z)
        if side_of(b) < 0 and row in (8, 9) and face not in ("top", "bottom"):
            return shade(self.COAT, 0.6 if row == 8 else 0.35)
        return None

    def leg(self, b, face, x, y, z):
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        left = side_of(b) > 0
        if face == "bottom":
            return BOOT[0]
        if row >= 9 and face != "top":
            if row == 11:
                return BOOT[1]
            if face == "front" and row == 10:
                return shade(METAL, 0.2 + 0.15 * (col in (1, 2)))  # the steel toe
            return shade(BOOT, 0.4 + (n(x * 2, y, z * 2) - 0.5) * 0.6)
        if not left and face == "front" and 4 <= row <= 6:
            # a patch over the right knee, stitched at its corners
            if (col, row) in ((0, 4), (3, 6)):
                return shade(self.TROUSERS, 0.75)  # a stitch
            return shade(self.TROUSERS, 0.05 + 0.1 * n.jitter(x, y, z))
        if left and face == "left" and 6 <= row <= 7 and n(x * 3, y * 3, z * 3) > 0.45:
            return skin(self.SKIN, n, x, y, z, face, bias=-0.2)
        t = cloth(self.TROUSERS, n, x, y, z, face)
        return darker(t, 0.85) if self.sooty(x, y, z, 0.66) else t

    def pants(self, b, face, x, y, z):
        """The coat's long skirt over the thighs, open in front, its hem ragged."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        left = side_of(b) > 0
        if face in ("top", "bottom"):
            return None
        inner = (face == "left") if not left else (face == "right")
        if inner:
            return None
        if face == "front" and ((not left and col >= 2) or (left and col <= 1)):
            return None
        if not hem(n, b, x, y, z, 4.0, 1.2):
            return None
        return cloth(self.COAT, n, x, y, z, face, bias=-0.05)


# ------------------------------------------------------------------------------------------------- the hunter

class Hunter(Look):
    """A hunter in a hooded dusk-blue cloak over a dark tunic, a quiver on the back hung from a strap across the chest,
    cloth wraps round the forearms and shins, soft boots. The hood shades the face; the jaw hangs slack. The left wraps
    are coming loose over a wound."""
    SKIN = SKIN_HUNTER
    CLOAK = ramp("#252c43", "#2d3551", "#363f60", "#404a70", "#4b5680", "#58648f")
    TUNIC = ramp("#2b312b", "#343b34", "#3e453d", "#484f47", "#535b51")
    WRAP = ramp("#3f4446", "#4b5052", "#575c5e", "#63686a", "#6f7476")
    TROUSERS = ramp("#22252b", "#2a2e35", "#33373f", "#3c414a")
    QUIVER = ramp("#1f1f21", "#29292c", "#333337", "#3e3e43")
    FLETCH = ramp("#8d9196", "#b4b8bc", "#d6d9dc")
    BELT = ramp("#3a3e47", "#454a54", "#515762", "#5d636f")

    FACE = ["DDDDDDDD",
            "DDDDDDDD",
            "dDDDDDDd",
            "sddssdds",
            "seessees",
            "dssnnssd",
            "sdsmmsds",
            "ssdmmdss"]

    def legend(self, x, y, z, face):
        n = self.n
        return {"s": skin(self.SKIN, n, x, y, z, face), "d": skin(self.SKIN, n, x, y, z, face, bias=-0.3),
                "D": skin(self.SKIN, n, x, y, z, face, bias=-0.55, rough=0.15), "n": skin(self.SKIN, n, x, y, z, face, bias=0.25),
                "e": EYE, "m": MOUTH}

    def head(self, b, face, x, y, z):
        n = self.n
        if face == "front":
            return from_map(self.FACE, self.legend(x, y, z, face), b, face, x, y, z)
        # all but the face lies under the hood: dark
        return skin(self.SKIN, n, x, y, z, face, bias=-0.45)

    def hood(self, x, y, z, face, bias=0.0):
        n = self.n
        # folds hang down the hood and the cloak
        t = 0.5 + bias + (n(x * 2.2, y * 0.4, z * 2.2, 2.0) - 0.5) * 0.9 + (n.jitter(x, y, z) - 0.5) * 0.18
        if face == "top":
            t += 0.12
        return shade(self.CLOAK, t)

    def hat(self, b, face, x, y, z):
        """The hood: over the crown, the back and the sides, framing the face; its rim a shade lighter."""
        col, row = tex_at(b, face, x, y, z)
        if face == "bottom":
            return None
        if face == "front":
            if row <= 1 or col in (0, 7):
                rim = (row == 1 and 1 <= col <= 6) or (col in (0, 7) and row >= 1)
                return self.hood(x, y, z, face, 0.25 if rim else 0.0)
            return None
        return self.hood(x, y, z, face, -0.08 * (face == "back"))

    def body(self, b, face, x, y, z):
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face == "bottom":
            return shade(self.TROUSERS, 0.3)
        if row == 9 and face != "top":
            if face == "front" and col == 3:
                return METAL[2]
            return shade(STRAP, 0.4 + n.jitter(x, y, z) * 0.5)  # the belt
        if row >= 10 and face != "top":
            return cloth(self.TROUSERS, n, x, y, z, face)
        if face == "front" and row == 0 and 2 <= col <= 5:
            return skin(self.SKIN, n, x, y, z, face, bias=-0.35)  # the throat, in the hood's shade
        return cloth(self.TUNIC, n, x, y, z, face)

    def strap(self, face, col, row):
        """The quiver's strap: from the right shoulder down across the chest to the left hip, and up the back."""
        if face == "front":
            return col == min(7, row * 7 // 8) or col == min(7, row * 7 // 8) + 1
        if face == "top":
            return col == 0 or col == 1
        if face == "left":
            return row == 8 or row == 9
        return False

    def jacket(self, b, face, x, y, z):
        """The cloak: a mantle over the shoulders, falling down the back to a ragged hem; the strap across the chest; the
        quiver on the back, its fletchings showing over the right shoulder."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face == "bottom":
            return None
        # the quiver on the back: a dark tube from over the right shoulder down toward the left hip
        if face == "back":
            q = col - (7 - row * 5 // 11)   # back cols run from the mob's left: the right shoulder is at col 7
            if -1 <= q <= 0 and row <= 8:
                if row <= 1:
                    return self.FLETCH[(col + row) % 3]
                return shade(self.QUIVER, 0.4 + n.jitter(x, y, z) * 0.5 + 0.2 * (q == 0))
        if face == "top" and col >= 6 and row >= 1:
            return self.FLETCH[(col + row) % 3]
        if self.strap(face, col, row):
            return shade(self.BELT, 0.35 + n.jitter(x, y, z) * 0.5)
        if face == "top":
            return self.hood(x, y, z, face)
        if face == "back":
            return self.hood(x, y, z, face) if hem(n, b, x, y, z, 10.5, 1.2) else None
        if face in ("right", "left"):
            return self.hood(x, y, z, face) if (row <= 2 or (col >= 3 and hem(n, b, x, y, z, 10.5, 1.2))) else None
        # the mantle's edges at the front of the shoulders, fastened with a clasp
        if face == "front":
            if row <= 1 and col in (0, 1, 6, 7):
                return self.hood(x, y, z, face, 0.15)
            if row == 1 and col == 5:
                return METAL[3]
        return None

    def arm(self, b, face, x, y, z):
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        left = side_of(b) > 0
        if face == "bottom":
            return skin(self.SKIN, n, x, y, z, face, bias=-0.15)
        if face == "top" or row <= 5:
            return cloth(self.TUNIC, n, x, y, z, face)
        if left and face in ("front", "left") and 7 <= row <= 8 and n(x * 4, y * 3, z * 4) > 0.4:
            return WOUND[int(n.jitter(x, y, z) * 2.99)]
        return skin(self.SKIN, n, x, y, z, face, bias=-0.1 - (row >= 10) * 0.1)

    def wraps(self, x, y, z, face, col, row, top, bottom):
        """Cloth wound round a limb from top to bottom: turns two pixels wide, a dark line under each where the next one
        laps over it, the line a pixel lower on each face going round (so it winds), and frayed in places."""
        n = self.n
        if not top <= row <= bottom:
            return None
        turn = {"front": 0, "left": 1, "back": 2, "right": 3}[face]
        k = (row + turn) % 2
        t = 0.62 if k == 0 else 0.3
        t += (n(x * 2.5, y * 1.5, z * 2.5, 2.0) - 0.5) * 0.35 + (n.jitter(x, y, z) - 0.5) * 0.12
        return shade(self.WRAP, t)

    def sleeve(self, b, face, x, y, z):
        """Wraps round each forearm; the mantle over each shoulder. The left wraps come loose, a gap over the wound."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        left = side_of(b) > 0
        if face == "bottom":
            return None
        if row <= 2 and face != "top" and not (face == "left" and not left) and not (face == "right" and left):
            return self.hood(x, y, z, face)  # the mantle on the shoulder (not under the arm)
        if face == "top":
            return self.hood(x, y, z, face)
        if left and 7 <= row <= 8 and face in ("front", "left"):
            return None
        if left and row == 10 and face == "back":
            return shade(self.WRAP, 0.6)  # a loose end
        return self.wraps(x, y, z, face, col, row, 6, 9)

    def leg(self, b, face, x, y, z):
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face == "bottom":
            return BOOT[0]
        if row >= 10 and face != "top":
            return BOOT[1] if row == 11 else shade(BOOT, 0.5 + (n(x * 2, y, z * 2) - 0.5) * 0.5)
        return cloth(self.TROUSERS, n, x, y, z, face)

    def pants(self, b, face, x, y, z):
        """Wraps round each shin."""
        col, row = tex_at(b, face, x, y, z)
        if face in ("top", "bottom"):
            return None
        return self.wraps(x, y, z, face, col, row, 5, 9)


# ------------------------------------------------------------------------------------------------- the farmer

class Farmer(Look):
    """A farmer in a grey wool cap and a faded lavender shirt under slate denim overalls, brass-less grey buttons, a torn
    knee, a patched shin, one boot lost: the left foot bare. Messy hair, a drooping eye, a crooked mouth. A bite on the
    left upper arm, where the sleeve is torn away."""
    SKIN = SKIN_FARMER
    HAIR = ramp("#262728", "#2f3132", "#3a3c3e")
    CAP = ramp("#383b40", "#42464c", "#4d5158", "#595e66", "#666b74")
    SHIRT = ramp("#57536a", "#645f78", "#716c86", "#7f7a95", "#8e89a4")
    DENIM = ramp("#2a3246", "#323b53", "#3b4561", "#46516f", "#525e7e", "#5f6b8c")

    FACE = ["hhhhhhhh",
            "hhhhhhhh",
            "hshssshh",
            "sddssdss",
            "seessdds",
            "sdsnneSs",
            "smmmtsss",
            "sxsxsxss"]

    def legend(self, x, y, z, face):
        n = self.n
        return {"h": shade(self.HAIR, n(x * 2, y * 2, z * 2)), "s": skin(self.SKIN, n, x, y, z, face),
                "d": skin(self.SKIN, n, x, y, z, face, bias=-0.3), "S": skin(self.SKIN, n, x, y, z, face, bias=-0.15),
                "n": skin(self.SKIN, n, x, y, z, face, bias=0.28), "x": skin(self.SKIN, n, x, y, z, face, bias=-0.42),
                "e": EYE, "m": MOUTH, "t": TOOTH}

    def head(self, b, face, x, y, z):
        n = self.n
        L = self.legend(x, y, z, face)
        if face == "front":
            return from_map(self.FACE, L, b, face, x, y, z)
        col, row = tex_at(b, face, x, y, z)
        if face == "top":
            return L["h"]
        if face == "bottom":
            return skin(self.SKIN, n, x, y, z, face, bias=-0.15)
        # messy hair: down to the ears at the sides, to the nape behind, in uneven locks
        lock = (col * 5 + 3) % 3 == 0
        if face == "back":
            return L["h"] if row <= 5 + lock else skin(self.SKIN, n, x, y, z, face, bias=-0.1)
        if row <= 3 + (lock and col >= 2):
            return L["h"]
        if col in (4, 5) and row in (4, 5):
            return skin(self.SKIN, n, x, y, z, face, bias=-0.3)
        return L["s"]

    def hat(self, b, face, x, y, z):
        """A flat cap: snug over the crown, its peak over the brow."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face == "bottom":
            return None
        def wool(bias=0.0):
            return shade(self.CAP, 0.5 + bias + (n(x * 2.5, y * 2.5, z * 2.5) - 0.5) * 0.6 + (n.jitter(x, y, z) - 0.5) * 0.2)
        if face == "top":
            return wool(0.15 - 0.2 * (row == 0))
        if face == "front":
            if row == 0:
                return wool(0.0)
            if row == 1 and 1 <= col <= 6:
                return wool(-0.3)  # the peak, its underside in shade
            return None
        return wool(-0.05) if row <= 1 else None

    def overalls(self, face, col, row):
        """Where the overalls cover the body: the bib on the front, the straps over the shoulders and crossed on the
        back, everything below the waist."""
        if row >= 8:
            return True
        if face == "front":
            return (row >= 4 and 1 <= col <= 6) or col in (1, 6)
        if face == "top":
            return col in (1, 6)
        if face == "back":
            a, c = 1 + row * 5 // 7, 6 - row * 5 // 7
            return col in (a, c)
        return False

    def body(self, b, face, x, y, z):
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face == "bottom":
            return shade(self.DENIM, 0.2)
        if face == "front":
            if row == 4 and col in (1, 6):
                return METAL[3]  # the straps' buttons
            if 6 <= row <= 7 and 3 <= col <= 4:
                return shade(self.DENIM, 0.12 if row == 6 else 0.28)  # the bib's pocket
            if row == 0 and col in (2, 5):
                return shade(self.SHIRT, 0.9)  # the collar's points
            if row == 0 and col in (3, 4):
                return skin(self.SKIN, n, x, y, z, face, bias=-0.2)
        if self.overalls(face, col, row):
            return cloth(self.DENIM, n, x, y, z, face)
        return cloth(self.SHIRT, n, x, y, z, face)

    def arm(self, b, face, x, y, z):
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        left = side_of(b) > 0
        if face == "bottom":
            return skin(self.SKIN, n, x, y, z, face, bias=-0.15)
        shirt = row <= 4 if not left else hem(n, b, x, y, z, 2.0, 1.0)
        if face == "top" or shirt:
            return cloth(self.SHIRT, n, x, y, z, face)
        if left and face in ("front", "left") and 3 <= row <= 5:
            # a bite in the upper arm, the bone showing
            if face == "left" and col == 2 and row == 4:
                return BONE[2]
            if n(x * 4 + 3, y * 3, z * 4) > 0.4:
                return WOUND[int(n.jitter(x, y, z) * 2.99)]
        return skin(self.SKIN, n, x, y, z, face, bias=-0.05 - (row >= 10) * 0.12)

    def sleeve(self, b, face, x, y, z):
        """The right sleeve rolled up to the elbow."""
        col, row = tex_at(b, face, x, y, z)
        if side_of(b) < 0 and row in (4, 5) and face not in ("top", "bottom"):
            return shade(self.SHIRT, 0.75 if row == 4 else 0.4)
        return None

    def leg(self, b, face, x, y, z):
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        left = side_of(b) > 0
        if left:
            # the left foot bare: the trouser leg rolled to the ankle, then skin, toes at the front
            if face == "bottom":
                return skin(self.SKIN, n, x, y, z, face, bias=-0.3)
            if row >= 10 and face != "top":
                if face == "front" and row == 11:
                    return skin(self.SKIN, n, x, y, z, face, bias=-0.45 if col % 2 else 0.0)  # toes
                return skin(self.SKIN, n, x, y, z, face, bias=-0.1)
        else:
            if face == "bottom":
                return BOOT[0]
            if row >= 10 and face != "top":
                return BOOT[1] if row == 11 else shade(BOOT, 0.5 + (n(x * 2, y, z * 2) - 0.5) * 0.5)
            if face == "front" and 5 <= row <= 6 and n(x * 4, y * 3, z * 4) > 0.42:
                return skin(self.SKIN, n, x, y, z, face, bias=-0.1)  # the torn knee
        if left and face == "left" and 3 <= row <= 5:
            # a patch, lighter denim, stitched round
            edge = row in (3, 5) or col in (1, 2) and False
            return shade(self.DENIM, 0.82 if not edge else 0.95)
        return cloth(self.DENIM, n, x, y, z, face)

    def pants(self, b, face, x, y, z):
        """The left trouser leg rolled up above the bare foot."""
        col, row = tex_at(b, face, x, y, z)
        if side_of(b) > 0 and row == 9 and face not in ("top", "bottom"):
            return shade(self.DENIM, 0.7)
        return None


ZOMBIES = {"woodcutter": Woodcutter(11), "miner": Miner(23), "hunter": Hunter(37), "farmer": Farmer(41)}


# ================================================================================================= skeletons
# Vanilla's frame of bones, each look weathered its own way. The ribcage, the pelvis and the skull's underside are open
# (clear texels: the game cuts them out, so one sees through between the ribs as on vanilla's).
DEEP = hexc("#131415")       # the eye sockets' depths
HOLLOW = hexc("#1e2021")     # the nose, the mouth, an ear


class Bones(Look):
    """A skeleton's look. Subclasses set the bone's ramp and override the parts they weather."""
    kind = "skeleton"
    BONE = ramp("#8f9393", "#a3a7a7", "#b6b9b8", "#c7cac8", "#d6d8d6")
    SEAM = 0.18   # how dark a crack or suture is, on the bone's ramp

    # the skull from the front (col 0 on the mob's right): c bone, l brow and cheek, d shade, E the sockets, e their
    # rims, N the nose, M the mouth, T a tooth, t the gap between two
    FACE = ["cccccccc",
            "cccccccc",
            "cllccllc",
            "ceecceec",
            "cEEccEEc",
            "cccNNccc",
            "dMMMMMMd",
            "dTtTtTtd"]
    # its sides (col 0 at the front): d the temple, l the cheekbone, o the ear, b the skull's underside in shade
    SIDE = ["cccccccc",
            "cccccccc",
            "cccccccc",
            "cdddcccc",
            "cdddcccc",
            "lllllocc",
            "cccccdbb",
            "ccccldbb"]
    # its crown (col 0 on the mob's right, row 0 at the brow): k a suture
    TOP = ["cccccccc",
           "cccccccc",
           "ckckckck",
           "kckckckc",
           "cccckccc",
           "ccckcccc",
           "cccckccc",
           "ccckcccc"]

    # the ribcage from the front (col 0 on the mob's right): the collarbones, three ribs on the breastbone, the open
    # belly, the pelvis
    CAGE_FRONT = ["###..###",
                  "...##...",
                  "########",
                  "...##...",
                  "########",
                  "...##...",
                  ".######.",
                  "...##...",
                  "........",
                  "........",
                  "##.##.##",
                  "########"]
    # from behind (col 0 on the mob's left): the spine, the ribs (the shoulder blades a lighter shade on the top two),
    # the pelvis
    CAGE_BACK = ["########",
                 "...##...",
                 "########",
                 "...##...",
                 "########",
                 "...##...",
                 ".######.",
                 "...##...",
                 "...##...",
                 "...##...",
                 "##.##.##",
                 "########"]
    # each side (col 0 at the front)
    CAGE_SIDE = ["####",
                 "....",
                 "####",
                 "....",
                 "####",
                 "....",
                 ".###",
                 "....",
                 "....",
                 "....",
                 "####",
                 "####"]
    # from above (row 0 at the front) and below
    CAGE_TOP = ["###..###",
                "##....##",
                "##....##",
                "########"]
    CAGE_BOTTOM = ["########",
                   "#..##..#",
                   "#..##..#",
                   "########"]

    def bone(self, x, y, z, face, bias=0.0, grain=0.14):
        """Bone: soft clumps of shade, a fine grain, lighter on top, darker underneath."""
        n = self.n
        t = 0.55 + bias + (n(x * 1.4, y * 0.8, z * 1.4, 2.5) - 0.5) * 0.55 + (n.jitter(x, y, z) - 0.5) * grain
        if face == "top":
            t += 0.12
        elif face == "bottom":
            t -= 0.25
        return shade(self.BONE, t)

    def seam(self, x, y, z, face):
        return darker(self.bone(x, y, z, face), 0.72)

    def skull_legend(self, x, y, z, face):
        b = self.bone
        return {"c": b(x, y, z, face), "l": b(x, y, z, face, 0.22), "d": b(x, y, z, face, -0.22),
                "b": b(x, y, z, face, -0.38), "E": DEEP, "e": mix(DEEP, self.bone(x, y, z, face, -0.3), 0.42),
                "N": mix(HOLLOW, b(x, y, z, face, -0.2), 0.4), "o": mix(HOLLOW, b(x, y, z, face, -0.2), 0.55), "M": HOLLOW, "T": b(x, y, z, face, 0.3, 0.05), "t": b(x, y, z, face, -0.05, 0.05),
                "k": self.seam(x, y, z, face)}

    def head(self, b, face, x, y, z):
        L = self.skull_legend(x, y, z, face)
        col, row = tex_at(b, face, x, y, z)
        if face == "front":
            return from_map(self.FACE, L, b, face, x, y, z)
        if face in ("right", "left"):
            return from_map(self.SIDE, L, b, face, x, y, z)
        if face == "top":
            return from_map(self.TOP, L, b, face, x, y, z)
        if face == "bottom":
            # open underneath but for the jaw round its edge
            return self.bone(x, y, z, face) if row in (0, 7) or col in (0, 7) else None
        # the back of the skull, darker low down where it curves under
        return self.bone(x, y, z, face, -0.12 * (row >= 6))

    def cage(self, face, col, row):
        rows = {"front": self.CAGE_FRONT, "back": self.CAGE_BACK, "right": self.CAGE_SIDE, "left": self.CAGE_SIDE,
                "top": self.CAGE_TOP, "bottom": self.CAGE_BOTTOM}[face]
        return 0 <= row < len(rows) and 0 <= col < len(rows[row]) and rows[row][col] == "#"

    def body(self, b, face, x, y, z):
        col, row = tex_at(b, face, x, y, z)
        if not self.cage(face, col, row):
            return None
        bias = 0.0
        if face == "back" and col in (3, 4) and 1 <= row <= 9:
            bias = 0.12 if row % 2 else -0.08   # the spine's knuckles
        elif face == "back" and row in (0, 2) and col not in (3, 4):
            bias = 0.1                          # the shoulder blades
        elif face == "front" and col in (3, 4) and row in (1, 3, 5, 7):
            bias = 0.1                          # the breastbone
        elif row >= 10:
            bias = -0.06 * (row == 11)          # the pelvis
        return self.bone(x, y, z, face, bias)

    def arm(self, b, face, x, y, z):
        col, row = tex_at(b, face, x, y, z)
        if face == "bottom":
            return self.bone(x, y, z, face, -0.1)
        bias = 0.07 * (col % 2)                 # vanilla's faint ridges down the long bones
        if row in (0, 5, 9):
            bias += 0.18                        # the shoulder, the elbow, the wrist
        if row == 6:
            bias -= 0.2
        if row == 11 and face == "front":
            bias -= 0.2 * (col % 2)             # the fingers
        return self.bone(x, y, z, face, bias)

    def leg(self, b, face, x, y, z):
        col, row = tex_at(b, face, x, y, z)
        if face == "bottom":
            return self.bone(x, y, z, face, -0.1)
        bias = 0.07 * (col % 2)
        if row in (0, 5, 10):
            bias += 0.18                        # the hip, the knee, the ankle
        if row == 6:
            bias -= 0.2
        if row == 5 and face == "front":
            bias += 0.1                         # the kneecap
        if row == 11 and face == "front":
            bias -= 0.2 * (col % 2)             # the toes
        return self.bone(x, y, z, face, bias)


# ------------------------------------------------------------------------------------------------- sun-bleached

class Bleached(Bones):
    """Bones the sun has bleached chalk-white, cool in the shade, fine hairline cracks over the crown; a front tooth
    gone."""
    BONE = ramp("#a4a9ab", "#b7bbbc", "#c9cccc", "#d8dbda", "#e5e7e6", "#eff1f0")

    FACE = ["cccccccc",
            "cccckccc",
            "cllckllc",
            "ceecceec",
            "cEEccEEc",
            "cccNNccc",
            "dMMMMMMd",
            "dTtTtTtd"]
    TOP = ["cccccccc",
           "cccccccc",
           "ckckckck",
           "kckckckc",
           "cccckccc",
           "ccckckcc",
           "cccckccc",
           "ccckcccc"]

    def seam(self, x, y, z, face):
        return darker(self.bone(x, y, z, face), 0.8)


# ------------------------------------------------------------------------------------------------- moss-grown

class Mossy(Bones):
    """Bones gone grey-green in the damp, crusted with pale lichen, moss over the crown and the shoulders, strands of it
    hanging through the ribs and creeping up from the feet; a sprig in one eye."""
    BONE = ramp("#7c8278", "#8d9389", "#9ea499", "#aeb4a8", "#bdc2b6")
    MOSS = ramp("#25391c", "#2e4624", "#38552c", "#436535", "#4f753e", "#5d8548", "#6c9553")
    LICHEN = ramp("#8a9a84", "#9fae97", "#b3c0a9")

    FACE = ["cccccccc",
            "cccccccc",
            "cllccllc",
            "ceeccegc",
            "cEEccgEc",
            "cccNNccc",
            "dMMMMMMd",
            "dTtTtTtd"]

    def lichen(self, x, y, z):
        return self.n(x * 2.3 + 50, y * 2.3, z * 2.3, 1.6) > 0.7

    def moss(self, x, y, z, face, bias=0.0):
        n = self.n
        t = 0.5 + bias + (n(x * 2.2 + 30, y * 2.2, z * 2.2, 1.8) - 0.5) * 1.0 + (n.jitter(x, y, z) - 0.5) * 0.35
        if face == "top":
            t += 0.15
        elif face == "bottom":
            t -= 0.3
        return shade(self.MOSS, t)

    def skull_legend(self, x, y, z, face):
        L = super().skull_legend(x, y, z, face)
        L["g"] = self.moss(x, y, z, face, 0.25)   # the sprig in the left eye
        if self.lichen(x, y, z):
            L["c"] = shade(self.LICHEN, self.n.jitter(x, y, z))
        return L

    def hat(self, b, face, x, y, z):
        """Moss over the crown, hanging over the brow and down the back of the skull in clumps."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face == "bottom":
            return None
        if face == "top":
            return None if n.jitter(x, y, z) > 0.93 else self.moss(x, y, z, face)
        reach = {"front": 0.7, "back": 2.6, "right": 1.2, "left": 1.2}[face]
        if face in ("right", "left"):
            reach += col * 0.35   # lower toward the back
        return self.moss(x, y, z, face, -0.08 * row) if hem(n, b, x, y, z, reach, 1.2) else None

    def strand(self, face, col, row):
        """Strands of moss hanging from the collarbones and the ribs."""
        hang = {("front", 1): 4, ("front", 6): 2, ("front", 2): 7, ("back", 2): 5, ("back", 6): 3}
        return row <= hang.get((face, col), -1)

    def jacket(self, b, face, x, y, z):
        """Moss along the shoulders and the collarbones, a few strands hanging down through the ribs."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face == "top":
            return self.moss(x, y, z, face) if self.cage("top", col, row) and n.jitter(x, y, z) < 0.85 else None
        if face == "bottom":
            return None
        if row == 0 and face in ("front", "back", "right", "left") and n(x * 3, 0, z * 3, 1.5) > 0.35:
            return self.moss(x, y, z, face)
        if self.strand(face, col, row):
            return self.moss(x, y, z, face, -0.1)
        return None

    def sleeve(self, b, face, x, y, z):
        """Moss over the top of each shoulder."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face == "top":
            return self.moss(x, y, z, face)
        if face == "bottom":
            return None
        return self.moss(x, y, z, face) if hem(n, b, x, y, z, 1.4, 1.0) else None

    def pants(self, b, face, x, y, z):
        """Moss creeping up from the feet."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face in ("top", "bottom"):
            return None
        return None if hem(n, b, x, y, z, 9.6, 1.3) else self.moss(x, y, z, face, -0.1)

    def body(self, b, face, x, y, z):
        c = super().body(b, face, x, y, z)
        if c is not None and self.lichen(x, y, z):
            return shade(self.LICHEN, self.n.jitter(x, y, z))
        return c

    def arm(self, b, face, x, y, z):
        c = super().arm(b, face, x, y, z)
        return shade(self.LICHEN, self.n.jitter(x, y, z)) if self.lichen(x, y, z) else c

    def leg(self, b, face, x, y, z):
        c = super().leg(b, face, x, y, z)
        return shade(self.LICHEN, self.n.jitter(x, y, z)) if self.lichen(x, y, z) else c


# ------------------------------------------------------------------------------------------------- old and cracked

class Cracked(Bones):
    """Old bones, gone dull grey and streaked with the stains of years of rain: cracks over the skull, a hole broken in
    its left side, teeth missing, a rib on the left snapped off, a crack round the left arm. Rags of a cloak still knotted
    round the hips."""
    BONE = ramp("#6d6f6b", "#7c7e79", "#8b8d88", "#9a9c96", "#a8aaa4", "#b5b7b1")
    RAG = ramp("#262b33", "#2e343e", "#373e49", "#414955", "#4c5461")

    FACE = ["ccccckcc",
            "cccckccc",
            "cllckllc",
            "ceecceec",
            "cEEccEEc",
            "ckcNNccc",
            "dMMMMMMd",
            "dTMTtTMd"]
    SIDE = ["cccccccc",
            "cccccccc",
            "cccccccc",
            "cdddcccc",
            "cdddcccc",
            "lllllocc",
            "cccccdbb",
            "ccccldbb"]
    # the left side: a hole knocked through, cracks running out from it
    SIDE_LEFT = ["ccccckcc",
                 "cccckccc",
                 "cckkk..k",
                 "cdkd..kc",
                 "cddkkcck",
                 "lllllocc",
                 "cccccdbb",
                 "ccccldbb"]
    TOP = ["cccccccc",
           "cccccccc",
           "ckckckck",
           "kckckckc",
           "cccckccc",
           "ccckckkk",
           "cccckccc",
           "ccckcccc"]

    def bone(self, x, y, z, face, bias=0.0, grain=0.16):
        n = self.n
        c = super().bone(x, y, z, face, bias, grain)
        # stains run down from where the rain gathers
        if face not in ("top", "bottom") and n(x * 2.6 + 70, y * 0.25, z * 2.6, 1.6) > 0.62:
            c = darker(c, 0.86)
        return c

    def seam(self, x, y, z, face):
        return darker(self.bone(x, y, z, face), 0.52)

    def head(self, b, face, x, y, z):
        if face == "left":
            return from_map(self.SIDE_LEFT, self.skull_legend(x, y, z, face), b, face, x, y, z)
        return super().head(b, face, x, y, z)

    def body(self, b, face, x, y, z):
        col, row = tex_at(b, face, x, y, z)
        # the left ribs snapped off: the middle one short of the breastbone, its end jagged
        if row == 4 and ((face == "front" and col in (5, 6, 7)) or face == "left"):
            return None
        if face == "front" and row == 4 and col == 4:
            return self.seam(x, y, z, face)
        return super().body(b, face, x, y, z)

    def arm(self, b, face, x, y, z):
        col, row = tex_at(b, face, x, y, z)
        if side_of(b) > 0 and row == 3 and face != "bottom":
            return self.seam(x, y, z, face)   # a crack round the left upper arm
        return super().arm(b, face, x, y, z)

    def jacket(self, b, face, x, y, z):
        """The rags round the hips: a strip knotted on the right hip, the ends hanging, torn, holed."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face in ("top", "bottom"):
            return None
        if row < 9:
            return None
        if face == "right" and col in (1, 2) and row <= 11:
            return shade(self.RAG, 0.75 if row == 9 else 0.45)   # the knot and its hanging end
        if not hem(n, b, x, y, z, 11.5, 1.6) or n.jitter(x, y, z) > 0.9:
            return None
        t = 0.45 + (n(x * 2, y, z * 2, 1.5) - 0.5) * 0.6 + (n.jitter(x, y, z) - 0.5) * 0.2 + 0.2 * (row == 9)
        return shade(self.RAG, t)

    def pants(self, b, face, x, y, z):
        """The rags' torn ends over the thighs."""
        n = self.n
        col, row = tex_at(b, face, x, y, z)
        if face in ("top", "bottom") or row > 2:
            return None
        if hem(n, b, x, y, z, 1.5, 1.3) and n.jitter(x, y, z) < 0.85:
            return shade(self.RAG, 0.35 + (n(x * 2, y, z * 2, 1.5) - 0.5) * 0.6)
        return None


# ------------------------------------------------------------------------------------------------- ash-dark

class Ashen(Bones):
    """Bones charred in a fire that ran through the woods: blackest at the feet where it burned longest, a dark smoky
    grey above, pale ash settled on the crown, the shoulders and the collarbones; the teeth still pale."""
    BONE = ramp("#2c2e31", "#35373a", "#3f4144", "#4a4c50", "#56595d", "#63666a")
    TEETH = ramp("#7d8084", "#8e9195", "#9fa2a5")
    ASH = ramp("#8a8d90", "#9da0a3", "#b0b3b5", "#c2c4c5")

    FACE = ["aaaaaaaa",
            "ccaccacc",
            "cllccllc",
            "ceecceec",
            "cEEccEEc",
            "cccNNccc",
            "dMMMMMMd",
            "dTtTtTtd"]
    SIDE = ["aaaaaaaa",
            "cacccaac",
            "cccccccc",
            "cdddcccc",
            "cdddcccc",
            "aaaaaocc",
            "cccccdbb",
            "ccccldbb"]

    def ash(self, x, y, z):
        n = self.n
        return shade(self.ASH, 0.5 + (n(x * 2 + 90, y, z * 2, 1.6) - 0.5) * 0.8 + (n.jitter(x, y, z) - 0.5) * 0.3)

    def bone(self, x, y, z, face, bias=0.0, grain=0.1):
        # charred darker the lower it is: from the crown (y -8) to the feet (y 24)
        return super().bone(x, y, z, face, bias + 0.12 - (y + 8) / 32.0 * 0.4, grain)

    def skull_legend(self, x, y, z, face):
        L = super().skull_legend(x, y, z, face)
        L["a"] = self.ash(x, y, z)
        L["T"] = shade(self.TEETH, 0.5 + self.n.jitter(x, y, z) * 0.5)
        L["t"] = shade(self.TEETH, 0.0)
        return L

    def head(self, b, face, x, y, z):
        if face == "top":
            return self.ash(x, y, z)
        return super().head(b, face, x, y, z)

    def body(self, b, face, x, y, z):
        c = super().body(b, face, x, y, z)
        if c is None:
            return None
        col, row = tex_at(b, face, x, y, z)
        if face == "top" or (row == 0 and self.n.jitter(x, y, z) < 0.7):
            return self.ash(x, y, z)
        return c

    def arm(self, b, face, x, y, z):
        col, row = tex_at(b, face, x, y, z)
        if face == "top" or (row == 0 and self.n.jitter(x, y, z) < 0.5):
            return self.ash(x, y, z)
        return super().arm(b, face, x, y, z)


SKELETONS = {"bleached": Bleached(53), "mossy": Mossy(67), "cracked": Cracked(71), "ashen": Ashen(89)}


def textures():
    """Every look's texture: (path under the mod's textures, image)."""
    out = []
    for kind, looks in (("zombie", ZOMBIES), ("skeleton", SKELETONS)):
        for name, look in looks.items():
            out.append(("entity/undead/%s_%s.png" % (kind, name), look.texture()))
    return out


def write_all(assets):
    """Writes every look's texture under the mod's assets (called from gen_data.py)."""
    for rel, img in textures():
        path = os.path.join(assets, "textures", rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        img.save(path)


def main(argv):
    if "--sheet" in argv:
        out = argv[argv.index("--sheet") + 1]
        root, ext = os.path.splitext(out)
        for kind, looks in (("zombie", ZOMBIES), ("skeleton", SKELETONS)):
            sheet({name: look.texture() for name, look in looks.items()}, kind, "%s_%s%s" % (root, kind, ext))
            print("wrote", "%s_%s%s" % (root, kind, ext))


if __name__ == "__main__":
    main(sys.argv)
