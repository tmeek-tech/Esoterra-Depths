"""Plant and crystal textures for Esoterra: Depths: 16 by 16, vanilla style, colours taken from Taran's pictures.

Shapes that need exact pixels are drawn as character grids (one character per pixel, '.' is transparent); hanging
vines and fronds are drawn by small deterministic routines, so every texture only changes when this file does. The
plants of the vegetation rework are painted in plants_upper.py and plants_deep.py with the shared helpers below.
"""
import math, random
from PIL import Image


def hexc(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def grid(rows, palette):
    assert len(rows) == 16, len(rows)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(rows):
        assert len(row) == 16, (y, row, len(row))
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = hexc(palette[ch])
    return img


def blank():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


# ------------------------------------------------------------------------------------------------ shared helpers
# Small drawing routines for the painters here and in plants_upper.py (Upper Caves and Blue Reaches) and
# plants_deep.py (Deep Gardens and Basalt Galleries).
#
# Vines: every variant of a vine keeps its strands on the same columns and on the path sway() gives, which repeats
# every 16 rows, so any body variant stacks on any other and the tip continues the body from its row 0. Nothing that
# spans several rows is drawn on rows 0, 1, 14 or 15 of a body, so no bulb or leaf is cut in half.

# texture name -> the colours (hex) of its pixels that glow: textures.py lifts them into <texture>_glow.png, which the
# models draw again at full brightness. Filled by register().
GLOW = {}


def register(table, name, fn, glow=None):
    """Adds a painter to a PAINTERS table, with the colours of its glowing pixels if it has any."""
    table["block/" + name] = fn
    if glow:
        GLOW["block/" + name] = {c.upper() for c in glow}


def put(px, x, y, c):
    """Colour pixel (x, y) if it is inside the tile."""
    if 0 <= x < 16 and 0 <= y < 16:
        px[x, y] = hexc(c)


def put_wrap(px, x, y, c):
    """Colour pixel (x, y), wrapping round the tile's edges (for sheets that tile across a wall or floor)."""
    px[x % 16, y % 16] = hexc(c)


def stamp(px, x, y, rows, colours):
    """A small character grid drawn with its top left corner at (x, y); '.' is left alone."""
    for dy, row in enumerate(rows):
        for dx, ch in enumerate(row):
            if ch != ".":
                put(px, x + dx, y + dy, colours[ch])


def sway(x0, amp=1.0, phase=0.0):
    """The column of a hanging strand on rows 0 to 15. It repeats every 16 rows, so tiles stack seamlessly."""
    return [x0 + int(round(amp * math.sin(2 * math.pi * y / 16 + phase))) for y in range(16)]


def ball(px, cx, cy, r, ramp, wrap=False):
    """A round blob lit from the top left. ramp runs from dark to light. A centre on a pixel corner and r=1 gives a
    2x2 bead; a centre on a pixel centre and r=1.5 gives a 3x3 bead."""
    n = len(ramp)
    for y in range(int(math.floor(cy - r)) - 1, int(math.ceil(cy + r)) + 1):
        for x in range(int(math.floor(cx - r)) - 1, int(math.ceil(cx + r)) + 1):
            dx, dy = x + 0.5 - cx, y + 0.5 - cy
            d = math.hypot(dx, dy)
            if d > r + 0.05:
                continue
            rr = max(r, 0.5)
            t = 0.62 - 0.42 * (dx + dy) / (rr * 1.41) - 0.3 * (d / rr) ** 2
            (put_wrap if wrap else put)(px, x, y, ramp[max(0, min(n - 1, int(t * n)))])


def bead(px, x, y, ramp):
    """A 2x2 bead lit from the top left; ramp = (dark, mid, light, highlight). Drawn top to bottom, lower beads overlap
    upper ones and their dark corners keep the beads apart."""
    put(px, x, y, ramp[-1])
    put(px, x + 1, y, ramp[-2])
    put(px, x, y + 1, ramp[-3])
    put(px, x + 1, y + 1, ramp[0])


def leaf(px, x, y, side, ramp):
    """A small drooping leaf off a stem at (x, y) on side -1 (left) or 1 (right); ramp = (shadow, mid, light)."""
    put(px, x + side, y, ramp[1])
    put(px, x + 2 * side, y, ramp[2])
    put(px, x + side, y + 1, ramp[0])


def bezier(p0, p1, p2, steps=40):
    """Integer points along a quadratic curve, without repeats."""
    out = []
    for i in range(steps + 1):
        t = i / steps
        x = (1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t * t * p2[0]
        y = (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t * t * p2[1]
        p = (int(math.floor(x)), int(math.floor(y)))
        if not out or out[-1] != p:
            out.append(p)
    return out


def frond(px, pts, rachis, ramp, max_len=2, start=0.3, put_fn=None):
    """A fern frond along pts (base first): a bare stalk for the first `start` of its length, then leaflets on
    alternating sides every other pixel, slanting towards the tip. rachis = (base colour, upper colour);
    ramp = (inner leaflet, outer leaflet, pale tip)."""
    put_fn = put_fn or put
    n = len(pts)
    for i, (x, y) in enumerate(pts):
        put_fn(px, x, y, rachis[0] if i < n * 0.5 else rachis[1])
    put_fn(px, pts[-1][0], pts[-1][1], ramp[2])
    j = 0
    for i in range(int(n * start), n - 1):
        x, y = pts[i]
        dx, dy = pts[i + 1][0] - x, pts[i + 1][1] - y
        j += 1
        if j % 2:
            continue
        side = 1 if (j // 2) % 2 else -1
        ox, oy = -dy * side, dx * side
        if (ox, oy) == (0, 0):
            continue
        length = max_len if i < n - 3 else 1
        for k in range(1, length + 1):
            lx, ly = x + ox * k + (dx if k == 2 else 0), y + oy * k + (dy if k == 2 else 0)
            put_fn(px, lx, ly, ramp[0] if k < length else (ramp[1] if i < n * 0.75 else ramp[2]))


FERN3 = ("#9DB9A8", "#C6DACD", "#EEF6F0")   # inner leaflet, outer leaflet, pale tip: the silver fern's colours


def fern_fan(fronds, ramp=FERN3, rachis=("#5F7C50", "#78978A"), max_len=2, height=16):
    """Fronds (base, control point, tip) drawn on a 16 by height canvas: 16 for a plant, 32 for both halves of a tall
    one (cut the canvas in two)."""
    canvas = Image.new("RGBA", (16, height), (0, 0, 0, 0))
    cpx = canvas.load()

    def cput(_px, x, y, c):
        if 0 <= x < 16 and 0 <= y < height:
            cpx[x, y] = hexc(c)
    for base, ctrl, tip in fronds:
        frond(None, bezier(base, ctrl, tip, steps=60), rachis, ramp, max_len=max_len, put_fn=cput)
    return canvas


def branch(px, rng, x, y, angle, length, depth, ramp, width=1):
    """A coral or shrub branch from (x, y) going up at angle (radians from vertical), splitting depth times.
    ramp runs from the base (dark) to the tips (light)."""
    pts = []
    cx, cy = x + 0.5, y + 0.5
    for s in range(length):
        cx += math.sin(angle)
        cy -= math.cos(angle)
        pts.append((int(math.floor(cx)), int(math.floor(cy))))
    level = len(ramp) - 1 - depth
    for i, (bx, by) in enumerate(pts):
        c = ramp[max(0, min(len(ramp) - 1, level - (1 if i < len(pts) // 2 else 0)))]
        put(px, bx, by, c)
        if width > 1:
            put(px, bx + 1, by, ramp[max(0, level - 1)])
    ex, ey = pts[-1] if pts else (x, y)
    if depth <= 0:
        put(px, ex, ey - 1, ramp[-1])
        return
    spread = 0.5 + rng.random() * 0.3
    branch(px, rng, ex, ey, angle - spread, max(2, length - 1 - rng.randrange(2)), depth - 1, ramp)
    branch(px, rng, ex, ey, angle + spread, max(2, length - 1 - rng.randrange(2)), depth - 1, ramp)


def blade(px, x0, top, lean, ramp, curve=0.0):
    """A grass blade from the bottom row at x0 up to row top, leaning lean pixels; ramp from base to tip."""
    h = 15 - top
    for i in range(h + 1):
        t = i / max(1, h)
        x = x0 + int(round(lean * t + curve * t * t))
        put(px, x, 15 - i, ramp[min(len(ramp) - 1, int(t * len(ramp)))])


def speckle_sheet(seed, count, rmin, rmax, ramp, coverage=None, stamp_fn=None):
    """A sheet of blobs that tiles across a wall or floor (lichens, moss carpets): count blobs, or blobs until this
    share of the tile is covered. stamp_fn(px, rng, x, y) draws something else than a blob."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    placed = 0
    while True:
        cx, cy = rng.random() * 16, rng.random() * 16
        r = rmin + rng.random() * (rmax - rmin)
        if stamp_fn:
            stamp_fn(px, rng, int(cx), int(cy))
        else:
            ball(px, cx, cy, r, ramp, wrap=True)
        placed += 1
        filled = sum(1 for y in range(16) for x in range(16) if px[x, y][3])
        if coverage is None and placed >= count:
            break
        if coverage is not None and (filled >= coverage * 256 or placed > 400):
            break
    return img


def recolour(img, mapping):
    """The same picture with some colours swapped (hex to hex)."""
    out = img.copy()
    px = out.load()
    m = {hexc(a): hexc(b) for a, b in mapping.items()}
    for y in range(16):
        for x in range(16):
            if px[x, y] in m:
                px[x, y] = m[px[x, y]]
    return out


# ------------------------------------------------------------------------------------------------ Rootvaults

def white_glow_flower():
    """Tiny white star flowers on thin stems, warm at the heart (the Teal Grotto picture)."""
    return grid([
        "................",
        "................",
        "....w...........",
        "...wyw.....w....",
        "....wW....wyw...",
        "....g......wW...",
        ".w..g.......g...",
        "wyw.g......g....",
        ".wW..g.....g..w.",
        "..g..g....g..wyw",
        "..g..g...g....wW",
        "...g.lg..g..lg..",
        "...gl.g.g..g.g..",
        "....g.Gg.lgG....",
        ".....gGG.G......",
        "......GG.G......",
    ], {"w": "#F6F0DE", "W": "#D9D0B8", "y": "#F4CF6A", "g": "#6D8B3B", "G": "#4E6A2C", "l": "#89A84A"})


# ------------------------------------------------------------------------------------------------ Ivory Root Cavern

def lantern_fungus():
    """A wide pale cap that glows gold underneath, roots of light trailing from its rim."""
    return grid([
        "................",
        "................",
        "................",
        ".....kcCCck.....",
        "...kcCCCCCCck...",
        ".kcCCCCCCCCCCck.",
        "kccCCCCCCCCCCcck",
        ".kgGgGgsSgGgGgk.",
        "..y.Y..sS..Y.y..",
        "..Y.y..sS..y.Y..",
        "..y.o..sS..o.y..",
        "..o....sS....o..",
        ".......sS.......",
        ".......sS.......",
        "......ssSS......",
        ".....sssSSS.....",
    ], {"C": "#EFE6D2", "c": "#DCCDB0", "k": "#BFAE8E", "g": "#FFE29A", "G": "#FFF3CC", "s": "#E6DCC6", "S": "#C9BB9E",
        "y": "#F1B84F", "Y": "#FFDD86", "o": "#B98A3E"})


# Lantern roots hang from the Root Vaults' and the Ivory Root Cavern's ceilings as a vine of any length (since 0.14.3):
# thin roots glowing gold along them, brightest at their tips. Each strand leaves a body tile's bottom row where it
# enters the top one, so a hanging column reads as one bunch of roots (Taran, 2026-11-17: "lantern roots texture should
# connect"); the tip ends the strands at different lengths, each in a bright bead.
ROOT = {"r": "#7E6240", "o": "#B98A3E", "y": "#F1B84F", "Y": "#FFE08A"}
ROOT_GLOW = ["#F1B84F", "#FFE08A"]
ROOT_STRANDS = [(2, 1.0, 0.3), (6, 1.0, 2.6), (10, 1.0, 4.6), (13, 1.0, 1.4)]
# Per look, the row each strand's beads start on and how far apart they hang; the tip's ends (last row) per strand.
ROOT_BEADS = {1: [(1, 5), (4, 6), (2, 5), (6, 7)], 2: [(3, 6), (0, 5), (5, 7), (2, 6)]}
ROOT_ENDS = [12, 8, 14, 10]


def _lantern_roots(v, tip):
    img = blank()
    px = img.load()
    for i, s in enumerate(ROOT_STRANDS):
        xs = sway(*s)
        end = ROOT_ENDS[i] if tip else 16
        first, gap = ROOT_BEADS[1 if tip else v][i]
        for y in range(end):
            c = "o" if (y + i) % 4 else "r"
            if (y - first) % gap == 0:
                c = "Y"
            elif (y - first) % gap in (1, gap - 1):
                c = "y"
            put(px, xs[y], y, ROOT[c])
        if tip:
            # the tip: a bright bead, a pixel wider, at the strand's end
            put(px, xs[end - 1], end - 1, ROOT["y"])
            put(px, xs[end - 1], min(15, end), ROOT["Y"])
            put(px, xs[end - 1] + (1 if i % 2 else -1), min(15, end), ROOT["y"])
    return img


# ------------------------------------------------------------------------------------------------ Blue Reaches

def blue_glow_mushroom():
    """Round glowing caps on thin pale stems (the Deep Blue Rift picture)."""
    return grid([
        "................",
        "................",
        "...dbbd.........",
        "..dbBwBd........",
        "..bBwBBb........",
        "..ddbbdd........",
        "....sS....dbbd..",
        "....sS...dbwBbd.",
        "....sS...ddbbdd.",
        "....sS.....sS...",
        ".....sS....sS...",
        ".....sS....sS...",
        "....sS......sS..",
        "....sS......sS..",
        "...ssS.....ssS..",
        "...sSS.....sSS..",
    ], {"w": "#A8D0FF", "B": "#6AA6F6", "b": "#4486EE", "d": "#2650B4", "s": "#6F86B8", "S": "#4C6496"})


# The blue glow vines (0.43.2; Taran, 2026-12-22: "Try a different texture for blue glow vines. It might look better if the
# stems were a darker grey."), typed pixel by pixel. One stem up the middle in dark greys, so the two crossed planes of a
# vine read as a single strand from every side (before, each plane drew six thin pale strands of its own, which a few
# blocks away looked like noise), with a few dark blue leaves and round glowing buds, a pixel of stalk off the stem,
# bigger and further apart than the old beads. Two of the five bodies carry one small bud or none, so the lights of a long
# row hang at uneven heights. The tip ends in the biggest bud. The stem keeps to columns 7 and 8 on the
# first and last row, so any body stacks on any other and on either tip.
BLUE_VINE = {"k": "#191B1F", "s": "#26282E", "g": "#383B43",                    # the stem: shade, dark, lit
             "f": "#1E2A4A", "F": "#2C4274",                                    # the leaves
             "d": "#2350B8", "b": "#3F7FE8", "B": "#8CC0FF", "w": "#C6E0FF"}    # the buds: their dark side, then what glows
BLUE_VINE_GLOW = [BLUE_VINE[k] for k in "bBw"]
BLUE_VINE_BODIES = ([
    ".......gs.......",
    ".......gs.......",
    ".......gsg......",
    ".......ks.g.....",
    "......gs..db....",
    "......gs..bBb...",
    ".....fgs..bwB...",
    "...FFfsk..dbb...",
    "..FFf.gs........",
    "..f...gs........",
    ".......gs.......",
    ".......gsf......",
    ".......gsFFf....",
    ".......ks.fFF...",
    ".......gs...f...",
    ".......gs.......",
], [
    ".......gs.......",
    ".......gsf......",
    ".......gsFF.....",
    "......gks.fF....",
    ".....g.gs..f....",
    "....bd..gs......",
    "...bBb..gs......",
    "...Bwb..ks......",
    "...bbd.gs.......",
    ".......gs.......",
    ".......gs.......",
    ".....f.sk.......",
    "...fFFfgs.......",
    "...F...gs.......",
    ".......gs.......",
    ".......gs.......",
], [
    ".......gs.......",
    ".......gs.......",
    ".....f.gs.......",
    "...fFFfks.......",
    "..FF...gs.......",
    "..f....gs.......",
    ".......gs.......",
    ".......gsf......",
    "........gsFF....",
    "........ks.fF...",
    "........gs..f...",
    "......bgs.......",
    ".....Bb.gs......",
    ".....b.gs.......",
    ".......sk.......",
    ".......gs.......",
], [
    ".......gs.......",
    ".......gs.......",
    ".......gsf......",
    ".......gsFFf....",
    "......gks.fFF...",
    "......gs....f...",
    "......gs........",
    ".....fgs........",
    "...FFfsk........",
    "..FFf..gs.......",
    "..f....gs.......",
    ".......gs.......",
    ".......ks.......",
    ".......gsg......",
    ".......gs.g.....",
    ".......gs.......",
], [
    ".......gs.......",
    ".......gs.......",
    ".....f.gs.......",
    "...fFFfks.......",
    "...F...gs.......",
    ".......gs.......",
    ".......gsg......",
    ".......gs.g.....",
    ".......ks.bB....",
    ".......gs.bwb...",
    ".......gs..d....",
    ".......gs.......",
    ".......gsf......",
    ".......gsFFf....",
    ".......ks..F....",
    ".......gs.......",
])
BLUE_VINE_TIPS = ([
    ".......gs.......",
    ".......gs.......",
    ".....f.gs.......",
    "...fFFfgsg......",
    "...F...ks.db....",
    ".......gs.bBb...",
    ".......gs.Bwb...",
    ".....g.gs.dbb...",
    "....db.gs.......",
    "....bBbks.......",
    "....bwb.s.......",
    "....dbb.s.......",
    ".......dbb......",
    ".......bBwb.....",
    ".......bBBb.....",
    "........bb......",
], [
    ".......gs.......",
    ".......gsf......",
    ".......gsFFf....",
    "......gks..F....",
    ".....g..gs......",
    "....bd..gs......",
    "...bBb..gs......",
    "...bwB.gs.......",
    "...bbd.gs.......",
    ".......gs.......",
    ".......dbb......",
    "......bBwB......",
    "......bBBb......",
    ".......bb.......",
    "................",
    "................",
])


def _line(x0, y0, x1, y1):
    pts, dx, dy = [], abs(x1 - x0), -abs(y1 - y0)
    sx, sy = (1 if x0 < x1 else -1), (1 if y0 < y1 else -1)
    err = dx + dy
    while True:
        pts.append((x0, y0))
        if x0 == x1 and y0 == y1:
            return pts
        e2 = 2 * err
        if e2 >= dy:
            err += dy
            x0 += sx
        if e2 <= dx:
            err += dx
            y0 += sy


PAINTERS = {
    "block/white_glow_flower": white_glow_flower,
    "block/lantern_fungus": lantern_fungus,
    "block/blue_glow_mushroom": blue_glow_mushroom,
}
for _name, _looks in (("blue_glow_vines_plant", BLUE_VINE_BODIES), ("blue_glow_vines", BLUE_VINE_TIPS)):
    for _i, _rows in enumerate(_looks):
        register(PAINTERS, _name + (f"_{_i + 1}" if _i else ""), lambda rows=_rows: grid(rows, BLUE_VINE),
                 glow=BLUE_VINE_GLOW if set("bBw") & set("".join(_rows)) else None)
register(PAINTERS, "lantern_roots", lambda: _lantern_roots(1, True), glow=ROOT_GLOW)
register(PAINTERS, "lantern_roots_plant", lambda: _lantern_roots(1, False), glow=ROOT_GLOW)
register(PAINTERS, "lantern_roots_plant_2", lambda: _lantern_roots(2, False), glow=ROOT_GLOW)
