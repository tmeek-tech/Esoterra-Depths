"""Textures of the element caves (0.47.0): the Kunzite Halls, the Lepidolite Grottoes, the Pitchblende Hollows and the
Basalt Galleries' Chromite Reefs, Nickel Falls and Cobalt Gardens.

Taran, 2026-12-28: "Can you add the new cave biomes to Depths based around elements? Focus on looks first, then gameplay
and realism." Each cave is drawn from the real rock its element comes from (docs/REFERENCE.md, "The element caves", says
which), in one palette of its own.

The rules are tools/plants.py's and Core's docs/VISUAL_STYLE.md's: 16 by 16, a short ramp of shades, hard pixels, few
marks, marks darkened as a share of the surface's own lightness, nothing near-black, light from the upper left. Rock that
covers big areas has three or four looks, which the game picks by position. Everything that tiles wraps round its edges.
Every painter is deterministic. textures.py merges this file after the others.

The crystals (kunzite, hiddenite, spodumene, ruby), great and small, are vanilla's amethyst recoloured, as all the mod's
crystals are (amethyst_looks.py; Taran, 2026-11-30); what grows in another habit is drawn here: mica in books, needles in
tufts, copper uranite in square plates.
"""
import math
import random

from PIL import Image

from plants import register

PAINTERS = {}


# ------------------------------------------------------------------------------------------------------------ helpers
def rgb(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def ramp(*colours):
    return [rgb(c) for c in colours]


def blank(fill=None):
    return Image.new("RGBA", (16, 16), tuple(fill) + (255,) if fill else (0, 0, 0, 0))


def put(px, x, y, c):
    """A pixel, wrapping round the tile's edges."""
    px[x % 16, y % 16] = tuple(c[:3]) + (255,)


def dot(px, x, y, c):
    """A pixel, left out where it falls off the tile."""
    if 0 <= x < 16 and 0 <= y < 16:
        px[x, y] = tuple(c[:3]) + (255,)


def letters(rows, palette):
    """An image typed in letters, a colour for each; '.' and ' ' are clear."""
    img = blank()
    px = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch not in ". ":
                dot(px, x, y, palette[ch])
    return img


def wrapped(ax, ay, bx, by):
    """The shortest step from (bx, by) to (ax, ay) round the tile's edges."""
    dx, dy = (ax - bx + 8) % 16 - 8, (ay - by + 8) % 16 - 8
    return dx, dy


def scattered(rng, n, spacing):
    """n points at least this far apart round the tile's edges, or fewer if they do not fit."""
    out = []
    for _ in range(6000):
        p = (rng.random() * 16, rng.random() * 16)
        if all(math.hypot(*wrapped(*p, *q)) >= spacing for q in out):
            out.append(p)
            if len(out) == n:
                break
    return out


def shade(r, k):
    return r[max(0, min(len(r) - 1, int(round(k))))]


# -------------------------------------------------------------------------------------------------- crystal and mineral
def _triangles(pts):
    """The Delaunay triangles of points repeated round the tile, as index triples into the repeated list."""
    n = len(pts)
    tris = []
    for a in range(n):
        for b in range(a + 1, n):
            for c in range(b + 1, n):
                (ax, ay), (bx, by), (cx, cy) = pts[a], pts[b], pts[c]
                d = 2 * (ax * (by - cy) + bx * (cy - ay) + cx * (ay - by))
                if abs(d) < 1e-6:
                    continue
                sa, sb, sc = ax * ax + ay * ay, bx * bx + by * by, cx * cx + cy * cy
                ux = (sa * (by - cy) + sb * (cy - ay) + sc * (ay - by)) / d
                uy = (sa * (cx - bx) + sb * (ax - cx) + sc * (bx - ax)) / d
                r2 = (ax - ux) ** 2 + (ay - uy) ** 2
                if r2 > 144 or not (-9 < ux < 25 and -9 < uy < 25):
                    continue
                if all((px - ux) ** 2 + (py - uy) ** 2 >= r2 - 1e-7 for px, py in pts):
                    tris.append((a, b, c))
    return tris


def facets(seed, r, n, spacing, base, gain, height=3.0, ridge=0.0, glints=0, glint=None):
    """Broken crystal: flat faces meeting at angles, each one shade by how it leans to the light, as a stone cut in facets
    is; ridge lifts the faces' meeting lines toward the light a shade in places."""
    rng = random.Random(seed)
    own = scattered(rng, n, spacing)
    tops = [rng.uniform(-height, height) for _ in own]
    pts = [(x + 16 * i, y + 16 * j) for j in (-1, 0, 1) for i in (-1, 0, 1) for x, y in own]
    z = tops * 9
    faces = []
    for a, b, c in _triangles(pts):
        (ax, ay), (bx, by), (cx, cy) = pts[a], pts[b], pts[c]
        ux, uy, uz, vx, vy, vz = bx - ax, by - ay, z[b] - z[a], cx - ax, cy - ay, z[c] - z[a]
        nx, ny, nz = uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx
        if nz < 0:
            nx, ny, nz = -nx, -ny, -nz
        l = math.sqrt(nx * nx + ny * ny + nz * nz)
        faces.append((pts[a], pts[b], pts[c], (-0.5 * nx - 0.62 * ny + 0.6 * nz) / l))

    def face(x, y):
        for i, ((ax, ay), (bx, by), (cx, cy), _) in enumerate(faces):
            d1 = (x - bx) * (ay - by) - (ax - bx) * (y - by)
            d2 = (x - cx) * (by - cy) - (bx - cx) * (y - cy)
            d3 = (x - ax) * (cy - ay) - (cx - ax) * (y - ay)
            if not ((d1 < 0 or d2 < 0 or d3 < 0) and (d1 > 0 or d2 > 0 or d3 > 0)):
                return i
        return -1

    light = {(x, y): faces[face(x + 0.5, y + 0.5)][3] for y in range(16) for x in range(16)}
    img = blank()
    px = img.load()
    edges = []
    for (x, y), l in light.items():
        k = base + gain * (l - 0.6)
        before = min(light[(x - 1) % 16, y], light[x, (y - 1) % 16])
        if l > before + 0.12:
            edges.append((x, y))
            if ridge and rng.random() < ridge:
                k += 1
        put(px, x, y, shade(r, k))
    rng.shuffle(edges)
    for x, y in edges[:glints]:
        put(px, x, y, glint)
    return img


# Cleavelandite: albite, white feldspar, in thin blades grown across each other: the white walls of a lithium pegmatite.
CLEAVELANDITE = ramp("#B9C0CE", "#CFD4DE", "#E0E3E9", "#EDEEF2", "#FAFAFC")


def laths(seed, r, n, long, wide, spacing=0.0):
    """Thin blades lying across each other, each lit along the edge toward the light and dark along the far one."""
    rng = random.Random(seed)
    img = blank(r[2])
    px = img.load()
    for cx, cy in scattered(rng, n, spacing):
        turn, half, w, tone = rng.uniform(0, math.pi), rng.uniform(*long) / 2, rng.uniform(*wide) / 2, rng.choice((3, 3, 3.6))
        c, s = math.cos(turn), math.sin(turn)
        far = 1 if (-s * 0.6 + c * 0.8) > 0 else -1   # which long edge faces away from the light
        for y in range(16):
            for x in range(16):
                dx, dy = wrapped(x + 0.5, y + 0.5, cx, cy)
                u, v = dx * c + dy * s, (-dx * s + dy * c) * far
                if abs(u) > half or not -w <= v <= w + 0.9:
                    continue
                k = tone if v <= w else 0.4 if abs(u) < half - 1 else 1.2
                if v < -w + 0.9:
                    k = 4
                put(px, x, y, shade(r, k))
    return img


def pale_grains(seed, r, n, spacing, stretch=1.9):
    """Interlocking stubby crystals of a pale rock: each its own faint shade, lit along the top left, with no outlines."""
    rng = random.Random(seed)
    pts = scattered(rng, n, spacing)
    cells = [(x, y, rng.uniform(0, math.pi), rng.choice((0.8, 1.6, 2.4, 3.2))) for x, y in pts]
    img = blank()
    px = img.load()

    def near(x, y):
        best = None
        for i, (cx, cy, a, _) in enumerate(cells):
            dx, dy = wrapped(x + 0.5, y + 0.5, cx, cy)
            u, v = dx * math.cos(a) + dy * math.sin(a), -dx * math.sin(a) + dy * math.cos(a)
            d = (u / stretch) ** 2 + v * v
            if best is None or d < best[0]:
                best = (d, i)
        return best[1]

    own = {(x, y): near(x, y) for y in range(16) for x in range(16)}
    for (x, y), i in own.items():
        k = cells[i][3]
        if own[(x - 1) % 16, y] != i and own[x, (y - 1) % 16] != i:
            k += 1
        elif own[(x + 1) % 16, y] != i and own[x, (y + 1) % 16] != i:
            k -= 1
        put(px, x, y, shade(r, k))
    return img


def cleavelandite(seed):
    return pale_grains(seed, CLEAVELANDITE, 13, 3.2, 2.6)


for _i in range(3):
    register(PAINTERS, "cleavelandite" + (f"_{_i + 1}" if _i else ""), lambda s=4740 + _i: cleavelandite(s))


# Graphic granite: cream feldspar with rods of grey quartz grown through it, which cut across look like writing.
GRAPHIC = ramp("#D9BFAE", "#E2CBBB", "#EAD6C8", "#F1E0D4")
GRAPHIC_QUARTZ = ramp("#A8998F", "#B7A99F")
# the marks: strokes of a script nobody wrote, all leaning the same way
MARKS = [((0, 0), (1, 0), (2, 0), (0, 1), (0, 2)), ((0, 0), (0, 1), (0, 2), (1, 2)), ((0, 0), (1, 0), (2, 0), (2, 1)),
         ((0, 0), (1, 0), (1, 1), (1, 2)), ((0, 0), (0, 1), (1, 1), (2, 1)), ((0, 0), (1, 0), (2, 0)),
         ((0, 0), (0, 1), (0, 2)), ((0, 0), (0, 1), (1, 0))]


def graphic_granite(seed):
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    spots = [(p, rng.choice((-0.9, 0.9, 0.9))) for p in scattered(rng, 6, 5)]
    for y in range(16):
        for x in range(16):
            k = 1.6
            for (cx, cy), d in spots:
                if math.hypot(*wrapped(x + 0.5, y + 0.5, cx, cy)) < 2.9:
                    k += d
            put(px, x, y, shade(GRAPHIC, k))
    taken = set()
    placed = 0
    for _ in range(400):
        if placed == 6:
            break
        m = rng.choice(MARKS)
        x, y = rng.randrange(16), rng.randrange(16)
        cells = [((x + dx) % 16, (y + dy) % 16) for dx, dy in m]
        near = {((cx + ox) % 16, (cy + oy) % 16) for cx, cy in cells for ox in (-1, 0, 1) for oy in (-1, 0, 1)}
        if near & taken:
            continue
        taken |= set(cells)
        placed += 1
        for i, (cx, cy) in enumerate(cells):
            put(px, cx, cy, GRAPHIC_QUARTZ[0 if i else 1])
    return img


for _i in range(3):
    register(PAINTERS, "graphic_granite" + (f"_{_i + 1}" if _i else ""), lambda s=4750 + _i: graphic_granite(s))


# Lepidolite: lilac mica, in thick books of sheets. From above the sheets' faces, overlapping like scales; from the side
# the book's edge.
LEPIDOLITE = ramp("#6E4C93", "#8361AB", "#9A7AC2", "#B093D5", "#C6AEE5", "#DCCBF2", "#F1E7FB")


# Its crystals stand out of it paler, their edges silver.
BOOKS = ramp("#9A6CC4", "#B386DA", "#CAA0EA", "#DDBBF5", "#ECD5FB", "#F8ECFF", "#FFFFFF")


def mica_top(seed, r=LEPIDOLITE):
    rng = random.Random(seed)
    img = blank(r[2])
    px = img.load()
    for cx, cy in scattered(rng, 11, 3.6) * 1:
        r0, turn, tone = rng.uniform(2.9, 4.1), rng.uniform(0, math.pi / 3), rng.choice((2, 3, 3, 4))
        for y in range(16):
            for x in range(16):
                dx, dy = wrapped(x + 0.5, y + 0.5, cx, cy)
                a = (math.atan2(dy, dx) - turn) % (math.pi / 3) - math.pi / 6
                reach = r0 * math.cos(math.pi / 6) / math.cos(a)
                d = math.hypot(dx, dy)
                if d >= reach:
                    continue
                k = tone
                if d > reach - 1.05:
                    k += 1.2 if dx + dy < -0.6 else -1.0 if dx + dy > 1.2 else 0
                put(px, x, y, shade(r, k))
    return img


def mica_side(seed, r=LEPIDOLITE):
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    # sheets a pixel or two thick, each its own shade, waving a little, with short gaps where a sheet has split off
    y, rows = 0, []
    while y < 16:
        t = min(rng.choice((1, 1, 2, 2, 3)), 16 - y)
        k = rng.choice((1.8, 2.2, 2.6, 3, 3.4, 3.7))
        rows += [k + 0.9] + [k] * (t - 1) if t > 1 else [k]
        y += t
    bend = [round(0.8 * math.sin(2 * math.pi * (x / 16 + rng.random() * 0))) for x in range(16)]
    for y in range(16):
        for x in range(16):
            put(px, x, y, shade(r, rows[(y + bend[x]) % 16]))
    for _ in range(2):
        x, y, n = rng.randrange(16), rng.randrange(16), rng.randrange(3, 6)
        for i in range(n):
            put(px, x + i, y - bend[(x + i) % 16], shade(r, 0.5 if i < n - 1 else 1.2))
    for _ in range(3):
        x, y = rng.randrange(16), rng.randrange(16)
        put(px, x, y, r[-1])
        put(px, x + 1, y, r[-2])
    return img


for _i in range(3):
    register(PAINTERS, "lepidolite_top" + (f"_{_i + 1}" if _i else ""), lambda s=4760 + _i: mica_top(s))
    register(PAINTERS, "lepidolite_side" + (f"_{_i + 1}" if _i else ""), lambda s=4770 + _i: mica_side(s))
register(PAINTERS, "lepidolite_books_top", lambda: mica_top(4776, BOOKS))
register(PAINTERS, "lepidolite_books_side", lambda: mica_side(4777, BOOKS))


# Pollucite: caesium's one ore, clear and white as glass, breaking in curves.
POLLUCITE = ramp("#D0DCEC", "#DAE3F0", "#E4EBF5", "#EEF3F9", "#F8FAFD", "#FFFFFF")


def pollucite(seed):
    return facets(seed, POLLUCITE, 4, 6.4, 3, 4.2, ridge=0.5, glints=3, glint=POLLUCITE[-1])


for _i in range(3):
    register(PAINTERS, "pollucite" + (f"_{_i + 1}" if _i else ""), lambda s=4780 + _i: pollucite(s))


# --------------------------------------------------------------------------------------------------------- pitchblende
# Pitchblende: uranium oxide in black, shining, rounded lumps like a bunch of grapes.
PITCH = ramp("#24252B", "#2F3038", "#3D3F4A", "#4F5260", "#666A7C", "#8A90A6", "#C3C9DB")


def bumps(seed, r, n, spacing, lo, hi, gloss=True):
    """Rounded lumps grown together, each lit from the upper left, dark in the creases between them."""
    rng = random.Random(seed)
    img = blank(r[0])
    px = img.load()
    lumps = [(p, rng.uniform(lo, hi)) for p in scattered(rng, n, spacing)]
    lumps.sort(key=lambda l: l[1])
    for y in range(16):
        for x in range(16):
            best = None
            for (cx, cy), rad in lumps:
                dx, dy = wrapped(x + 0.5, y + 0.5, cx, cy)
                h = rad * rad - dx * dx - dy * dy
                if h > 0 and (best is None or h > best[0]):
                    best = (h, dx / rad, dy / rad)
            if best is None:
                continue
            _, nx, ny = best
            nz = math.sqrt(max(0, 1 - nx * nx - ny * ny))
            light = -0.52 * nx - 0.62 * ny + 0.59 * nz
            k = 0.6 + 3.7 * max(0, light)
            put(px, x, y, shade(r, min(4, k)))
    if gloss:
        for (cx, cy), rad in lumps:
            if rad > (lo + hi) / 2 - 0.2:
                x, y = int(cx - rad * 0.42), int(cy - rad * 0.46)
                put(px, x, y, r[-1])
                put(px, x + 1, y, r[-2])
                put(px, x, y + 1, r[-2])
    return img


def pitchblende(seed):
    return bumps(seed, PITCH, 6, 5.0, 3.4, 5.2)


for _i in range(4):
    register(PAINTERS, "pitchblende" + (f"_{_i + 1}" if _i else ""), lambda s=4800 + _i: pitchblende(s))

# Gummite: what pitchblende turns to where water gets at it, waxy orange and yellow in rings round it.
GUMMITE = ramp("#A84A18", "#C4611C", "#DC7D22", "#EE9A2E", "#F8B843", "#FCD466", "#FEEB9A")


def slow_field(rng, waves=4, top=1):
    """A smooth field over the tile, about -1 to 1, from a few waves that fit it."""
    w = [(rng.randint(-top, top), rng.randint(-top, top), rng.uniform(0, 2 * math.pi), rng.uniform(0.6, 1)) for _ in range(waves)]
    w = [v for v in w if v[0] or v[1]] or [(1, 1, 0, 1)]
    total = sum(v[3] for v in w)
    return lambda x, y: sum(a * math.sin(2 * math.pi * (fx * x + fy * y) / 16 + ph) for fx, fy, ph, a in w) / total


def gummite(seed):
    rng = random.Random(seed)
    f = slow_field(rng)
    img = blank()
    px = img.load()
    for y in range(16):
        for x in range(16):
            v = (f(x, y) * 1.1 + 9) % 1
            k = 3 if v < 0.34 else 4 if v < 0.6 else 5 if v < 0.74 else 3.4 if v < 0.9 else 2
            put(px, x, y, shade(GUMMITE, k))
    return img


for _i in range(3):
    register(PAINTERS, "gummite" + (f"_{_i + 1}" if _i else ""), lambda s=4810 + _i: gummite(s))

# ------------------------------------------------------------------------------------------------- the Galleries' reefs
# Chromitite: nearly all chromite, black iron and chromium oxide with a steely shine, in grains packed like sugar.
CHROMITITE = ramp("#232429", "#2C2D33", "#36373F", "#42444D", "#53565F", "#7E838F", "#B4BAC6")


def chromitite(seed, glints=2):
    rng = random.Random(seed)
    pts = scattered(rng, 26, 2.5)
    tone = [rng.choice((1, 2, 2, 2, 3, 3, 4)) for _ in pts]
    img = blank()
    px = img.load()
    own = {}
    for y in range(16):
        for x in range(16):
            own[x, y] = min(range(len(pts)), key=lambda i: math.hypot(*wrapped(x + 0.5, y + 0.5, *pts[i])))
    for (x, y), i in own.items():
        k = tone[i]
        if own[(x + 1) % 16, y] != i and own[x, (y + 1) % 16] != i:
            k -= 1
        put(px, x, y, shade(CHROMITITE, max(0.6, k)))
    # a grain here and there turned to the light
    for i in rng.sample(range(len(pts)), glints):
        x, y = int(pts[i][0]), int(pts[i][1])
        put(px, x, y, CHROMITITE[-1])
        put(px, x + 1, y, CHROMITITE[-2])
    return img


# Anorthosite: feldspar and nothing else, in stubby pale crystals: the white rock between the black, and the moon's highlands.
ANORTHOSITE = ramp("#A9A9A8", "#C0C0BE", "#D3D2CF", "#E3E2DE", "#F3F2EE")


def anorthosite(seed):
    return pale_grains(seed, ANORTHOSITE, 11, 3.6, 1.5)


for _i in range(4):
    register(PAINTERS, "chromitite" + (f"_{_i + 1}" if _i else ""), lambda s=4820 + _i: chromitite(s))
for _i in range(3):
    register(PAINTERS, "anorthosite" + (f"_{_i + 1}" if _i else ""), lambda s=4830 + _i: anorthosite(s))

# The reef: a seam under a metre thick through the stripes that holds the platinum metals, in blebs of bright sulfide and
# silver-white alloy at the meeting of the black and the white.
REEF_METAL = ramp("#7C7F8A", "#A5A9B4", "#CDD1D9", "#EFF1F5", "#FFFFFF")
REEF_BRONZE = ramp("#7D5F33", "#B28B4A", "#DDBB77")


def platinum_reef(seed):
    """Chromitite with blebs of silver-white metal through it, each a few pixels with a bright corner and a dark foot."""
    rng = random.Random(seed)
    img = chromitite(seed + 40, glints=0)
    px = img.load()
    shapes = (((0, 0), (1, 0), (0, 1), (1, 1), (2, 1)), ((0, 0), (1, 0), (2, 0), (1, 1), (2, 1)), ((0, 0), (0, 1), (1, 1), (1, 0), (1, 2)),
              ((0, 0), (1, 0), (1, 1)), ((0, 0), (1, 0)))
    for i, (cx, cy) in enumerate(scattered(rng, 6, 5.4)):
        r = REEF_BRONZE if i in (2, 5) else REEF_METAL
        shape = shapes[(i + seed) % len(shapes)]
        for dx, dy in shape:
            k = len(r) - 1 - (dx + dy) * (1.0 if len(r) > 3 else 0.7)
            put(px, int(cx) + dx, int(cy) + dy, shade(r, k))
        for dx, dy in shape:
            if (dx, dy + 1) not in shape:
                put(px, int(cx) + dx, int(cy) + dy + 1, CHROMITITE[0])
    return img


for _i in range(3):
    register(PAINTERS, "platinum_reef" + (f"_{_i + 1}" if _i else ""), lambda s=4840 + _i: platinum_reef(s))

# Massive nickel sulfide: pale bronze pentlandite and pyrrhotite set solid, in broad plates that each catch the light their own way.
SULFIDE = ramp("#6B5940", "#836F50", "#9E8963", "#BAA47B", "#D3BE96", "#E9D8B5", "#F9EFD6", "#FFFDF2")


def sulfide(seed):
    rng = random.Random(seed)
    pts = scattered(rng, 6, 5)
    turn = [rng.uniform(0.35, 1.2) for _ in pts]
    base = [rng.choice((1.9, 2.3, 2.7, 3.1)) for _ in pts]
    off = [rng.uniform(0, 5) for _ in pts]
    img = blank()
    px = img.load()
    own = {(x, y): min(range(len(pts)), key=lambda i: math.hypot(*wrapped(x + 0.5, y + 0.5, *pts[i]))) for y in range(16) for x in range(16)}
    for (x, y), i in own.items():
        dx, dy = wrapped(x + 0.5, y + 0.5, *pts[i])
        k = base[i]
        # the sheen: one bright band slanting across the plate, soft on its far side
        t = dx * math.cos(turn[i]) + dy * math.sin(turn[i]) + 1.2
        if 0 <= t < 1.1:
            k += 2.4
        elif 1.1 <= t < 2.3:
            k += 1.0
        if own[(x + 1) % 16, y] != i or own[x, (y + 1) % 16] != i:
            k -= 0.9
        elif own[(x - 1) % 16, y] != i and own[x, (y - 1) % 16] != i:
            k += 1.4
        put(px, x, y, shade(SULFIDE, max(0, min(6, k))))
    x, y = int(pts[0][0]), int(pts[0][1])
    put(px, x, y, SULFIDE[-1])
    return img


for _i in range(4):
    register(PAINTERS, "pentlandite" + (f"_{_i + 1}" if _i else ""), lambda s=4850 + _i: sulfide(s))

# The same metal still molten inside: it sets last, so seams of it go on glowing down the middle of a tongue. They leave a
# tile where the next one's come in, so that they run on from block to block.
MOLTEN = ramp("#9C3F1B", "#CF5A1F", "#F0842E", "#FFB45A", "#FFE3A4")


def molten_sulfide(rock, seed):
    rng = random.Random(seed)
    img = sulfide(rock)
    px = img.load()
    for x0, wide in ((4.5, 1.5), (11.5, 1.0)):
        sway, twice, pinch = rng.choice((-1, 1)) * rng.uniform(1.0, 2.2), rng.uniform(-0.8, 0.8), rng.uniform(0, 2 * math.pi)
        for y in range(16):
            t = 2 * math.pi * (y + 0.5) / 16
            c = x0 + sway * math.sin(t) + twice * math.sin(2 * t)
            w = wide * (1 + 0.35 * math.sin(t) * math.sin(t + pinch))
            for x in range(16):
                d = abs(wrapped(x + 0.5, 0, c, 0)[0]) / w
                if d < 1:
                    put(px, x, y, shade(MOLTEN, 4.2 * (1 - d) ** 0.8))
    # a drop or two parted from them
    for _ in range(2):
        x, y = rng.choice((0, 8, 15)), rng.randrange(1, 15)
        put(px, x, y, MOLTEN[1])
        put(px, x, y + 1, MOLTEN[2])
    return img


for _i in range(4):
    register(PAINTERS, "molten_pentlandite" + (f"_{_i + 1}" if _i else ""), lambda s=_i: molten_sulfide(4850 + s, 4860 + s))

# Cobaltite: silver-white with a blush of rose, in cubes striped like pyrite's, through basalt.
COBALTITE = ramp("#6B5F69", "#8D7F8A", "#B1A2AC", "#D2C5CD", "#EDE4E9", "#FFFBFD")


# ------------------------------------------------------------------------------------------------------------- crusts
# Films of small crystals over other rock (cutouts laid on a face): each its own habit.
def druse(seed, r, share):
    """A crust of small crystals packed together, each a few pixels with a lit corner and a dark one, of mixed sizes,
    thinning out in places to the rock beneath."""
    rng = random.Random(seed)
    f = slow_field(rng, 3)
    vals = sorted(f(x, y) for x in range(16) for y in range(16))
    cut = vals[int((1 - share) * 255)]
    img = blank()
    px = img.load()
    stones = [(x, y, rng.choice((1.3, 1.7, 2.2))) for x, y in scattered(rng, 34, 2.5)]
    for cx, cy, rad in stones:
        if f(int(cx) % 16, int(cy) % 16) < cut:
            continue
        for y in range(16):
            for x in range(16):
                dx, dy = wrapped(x + 0.5, y + 0.5, cx, cy)
                if abs(dx) + abs(dy) * 0.9 > rad + 0.35:
                    continue
                lit = -(dx * 0.7 + dy) / rad
                put(px, x, y, shade(r, 4 if lit > 0.45 else 3 if lit > 0 else 2 if lit > -0.5 else 1))
        if rad > 1.5:
            put(px, int(cx - 0.6), int(cy - 0.8), r[-1])
    return img


UVAROVITE = ramp("#0F5A33", "#177A45", "#23A05C", "#3CC67A", "#86EDB0", "#D8FFE6")
RUBY_RED = "#D8204A"


def rosettes(seed, r, n, spacing, lo, hi):
    """Flat sunbursts of needles, as cobalt's bloom spreads over rock."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    for cx, cy in scattered(rng, n, spacing):
        rad, turn, spokes = rng.uniform(lo, hi), rng.uniform(0, 6.28), rng.choice((9, 10, 11))
        for y in range(16):
            for x in range(16):
                dx, dy = wrapped(x + 0.5, y + 0.5, cx, cy)
                d = math.hypot(dx, dy)
                a = ((math.atan2(dy, dx) - turn) / (2 * math.pi) * spokes) % 1
                edge = rad * (1 if a < 0.55 else 0.72)
                if d > edge:
                    continue
                k = 1 if d < 1 else 3 if a < 0.55 else 2
                if d > edge - 1.1 and a < 0.55:
                    k = 4
                if dx + dy > rad * 0.7:
                    k -= 1
                put(px, x, y, shade(r, k))
    return img


# Cobalt bloom, erythrite: crimson and rose where it is cool and, as the heat drives the water out of it, violet and then
# the blue of cobalt glass: four stages, the bloom's property heat.
BLOOM = [ramp("#7E1746", "#B02562", "#DB3F82", "#F56FA8", "#FFA9CD", "#FFE0EE"),
         ramp("#6A1C6C", "#94309A", "#BC4DC4", "#D97BE0", "#F0B0F2", "#FCE4FC"),
         ramp("#3F2690", "#5838BE", "#7756E2", "#987EF6", "#BEAEFF", "#E9E3FF"),
         ramp("#14308C", "#1D47BE", "#2C64EA", "#5590FF", "#96BEFF", "#DCEBFF")]
NICKEL_BLOOM = ramp("#548C5C", "#72AF78", "#92CB94", "#B0E2AF", "#D2F4CE", "#F0FDEB")


def coating(seed, r, share):
    """A velvety coat of fine crystals over most of the rock: low cushions run together, pale where they face the light,
    thin and crumbling at the edges."""
    rng = random.Random(seed)
    cushions = [(x, y, rng.uniform(2.0, 3.4)) for x, y in scattered(rng, 8, 4.4)]
    thick = [[sum(math.exp(-(math.hypot(*wrapped(x + 0.5, y + 0.5, cx, cy)) / rad) ** 2) for cx, cy, rad in cushions)
              for x in range(16)] for y in range(16)]
    cut = sorted(v for row in thick for v in row)[int((1 - share) * 255)]
    img = blank()
    px = img.load()
    for y in range(16):
        for x in range(16):
            v = thick[y][x]
            if v < cut or v < cut + 0.06 and rng.random() < 0.4:
                continue
            slope = thick[(y + 1) % 16][(x + 1) % 16] - thick[y - 1][x - 1]
            put(px, x, y, shade(r, 2.7 + 2.1 * slope + rng.uniform(-0.5, 0.5)))
    return img


def tuft(seed, r, lo, hi, needles, spread, base=(7.5, 15.4), curve=0.0):
    """A spray of needles from one root, dark at the root and pale at the tips."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    turns = [-spread + 2 * spread * i / (needles - 1) + rng.uniform(-0.05, 0.05) for i in range(needles)]
    order = sorted(range(needles), key=lambda i: -abs(turns[i]) + rng.uniform(-0.3, 0.3))
    for i in order:
        t = turns[i]
        n = rng.uniform(lo, hi) * (1 - 0.22 * abs(t) / max(spread, 0.01))
        steps = int(n * 2)
        for j in range(steps + 1):
            q = j / steps
            x = base[0] + math.sin(t + curve * t * q) * n * q
            y = base[1] - math.cos(t + curve * t * q) * n * q
            k = 1 + 3 * q + (0.5 if i % 2 else -0.3)
            dot(px, int(x), int(y), shade(r, min(4, k)))
        dot(px, int(x), int(y), r[-1] if rng.random() < 0.6 else r[-2])
    return img


for _h in range(4):
    for _i in range(3):
        _n = f"cobalt_bloom_{_h}" + (f"_{_i + 1}" if _i else "")
        register(PAINTERS, _n, lambda s=4860 + _i, r=BLOOM[_h], i=_i: tuft(s, r, (9, 7, 11)[i], (13, 10, 15)[i], (11, 9, 9)[i], (1.15, 1.3, 0.75)[i]))
        _n = f"cobalt_crust_{_h}" + (f"_{_i + 1}" if _i else "")
        register(PAINTERS, _n, lambda s=4870 + _i, r=BLOOM[_h]: rosettes(s, r, 5, 5.2, 2.4, 4.2))
for _i in range(3):
    register(PAINTERS, "nickel_bloom" + (f"_{_i + 1}" if _i else ""), lambda s=4880 + _i: coating(s, NICKEL_BLOOM, 0.74))
    register(PAINTERS, "uvarovite" + (f"_{_i + 1}" if _i else ""), lambda s=4890 + _i: druse(s, UVAROVITE, 0.8))

# Sklodowskite, named for Marie Curie: sulfur-yellow needles in tufts, that shine faintly by their own rays.
SKLODOWSKITE = ramp("#8E8A1E", "#B8B52C", "#DAD93C", "#F1F05C", "#FBFB9A", "#FFFFE0")


def hairs(seed, r, needles, lo, hi, spread, base=(7.5, 15.4)):
    """A spray of hair-thin needles standing apart from one root, one pixel wide each."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    for i in range(needles):
        t = -spread + 2 * spread * i / (needles - 1) + rng.uniform(-0.06, 0.06)
        n = rng.uniform(lo, hi) * (1 - 0.18 * abs(t) / spread)
        last = None
        for j in range(int(n * 3) + 1):
            q = j / (n * 3)
            x, y = int(base[0] + math.sin(t) * n * q), int(base[1] - math.cos(t) * n * q)
            if (x, y) != last:
                dot(px, x, y, shade(r, 1.2 + 2.8 * q))
            last = (x, y)
        dot(px, last[0], last[1], r[-1])
    dot(px, int(base[0]), int(base[1]), r[0])
    return img


for _i in range(3):
    register(PAINTERS, "sklodowskite" + (f"_{_i + 1}" if _i else ""),
             lambda s=4900 + _i, i=_i: hairs(s, SKLODOWSKITE, (7, 9, 6)[i], (9, 7, 11)[i], (12, 10, 14)[i], (1.05, 1.35, 0.8)[i]))


# ------------------------------------------------------------------------------------------- torbernite, the green plates
# Torbernite: copper and uranium phosphate, in square emerald plates as thin as mica, standing on edge in sprays.
TORBERNITE = ramp("#0C5A3A", "#128052", "#1CA468", "#37C682", "#7FE6A8", "#DDFFE9")


def plates(r, spots):
    """Square plates standing on edge in a spray, the far ones first: (left, top, width, height, lean, shade). Each has a
    lit rim above and to the left, its own shade across the face, and a dark thickness below and to the right."""
    img = blank()
    px = img.load()
    for left, top, w, h, lean, tone in spots:
        for row in range(h):
            shift = -int(lean * row / 3) if lean else 0
            for col in range(w):
                k = tone
                if row == h - 1 or col == w - 1:
                    k = 0
                elif row == 0 or col == 0:
                    k = 4
                if row == 0 and col == 0:
                    k = 5
                if tone > 2 and 0 < row < h - 1 and 0 < col < w - 1 and row + col == 3:
                    k = 4.4       # a glint across the face
                dot(px, left + col + shift, top + row, shade(r, k))
    return img


for _i, _spots in enumerate((
        ((9, 4, 5, 8, 0, 1.6), (1, 7, 5, 6, 0, 1.8), (4, 5, 7, 8, 0, 2.5), (10, 9, 6, 6, 0, 2.8), (2, 11, 5, 5, 0, 2.9), (7, 12, 4, 4, 0, 2.2)),
        ((3, 2, 6, 8, 0, 1.6), (8, 6, 6, 7, 0, 2.0), (1, 8, 5, 7, 0, 2.6), (5, 9, 6, 7, 0, 2.9), (11, 11, 4, 5, 0, 2.6)),
        ((6, 5, 5, 7, 0, 1.7), (1, 9, 6, 6, 0, 2.4), (10, 8, 5, 6, 0, 2.2), (6, 10, 6, 6, 0, 2.9), (13, 12, 3, 4, 0, 2.8)))):
    register(PAINTERS, "torbernite" + (f"_{_i + 1}" if _i else ""), lambda p=_spots: plates(TORBERNITE, p))

# ------------------------------------------------------------------------------------------------- the natural reactor
# Reactor pitchblende: the ore at the bottom of the pool, cracked through. Asleep the cracks are pale clay; awake they
# burn the blue of a reactor under water.
CLAY = ramp("#5B6470", "#747E8B", "#8F99A6")
AWAKE = ramp("#1C4FE0", "#3E86FF", "#8CC4FF", "#E6F5FF")


def cracks(seed):
    """Where the cracks run over the tile: each pixel's share of the way into one, 0 outside. The lines wrap, and die out
    along some of their length, so that they part the rock into a few big lumps and not into a net."""
    rng = random.Random(seed)
    pts = scattered(rng, 4, 7)
    f = slow_field(rng, 3)
    out = {}
    for y in range(16):
        for x in range(16):
            d = sorted(math.hypot(*wrapped(x + 0.5, y + 0.5, *p)) for p in pts)
            out[x, y] = max(0.0, 1 - (d[1] - d[0]) / 1.35) * min(1.0, max(0.0, 0.95 + 1.1 * f(x, y)))
    return out


def reactor(seed, awake):
    img = pitchblende(seed)
    px = img.load()
    for (x, y), c in cracks(seed + 9).items():
        if awake:
            if c > 0.3:
                put(px, x, y, shade(AWAKE, 3 * (c - 0.3) / 0.7))
        elif c > 0.3:
            put(px, x, y, shade(CLAY, 2 * (c - 0.3) / 0.7))
    return img


for _i in range(3):
    register(PAINTERS, "reactor_pitchblende" + (f"_{_i + 1}" if _i else ""), lambda s=4920 + _i: reactor(s, False))
    register(PAINTERS, "reactor_pitchblende_awake" + (f"_{_i + 1}" if _i else ""), lambda s=4920 + _i: reactor(s, True))


# -------------------------------------------------------------------------------------------------- cobaltite in basalt
def cobaltite(seed):
    """Cubes of rosy silver standing out of the rock (a cutout over the basalt it is set in), some with a corner cut."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    for i, (cx, cy) in enumerate(scattered(rng, 6, 5.2)):
        w = (5, 3, 4, 2, 3, 2)[i]
        x0, y0 = int(cx) - w // 2, int(cy) - w // 2
        for y in range(w):
            for x in range(w):
                k = 3 if (y + i) % 2 else 2.4     # the fine lines its faces are ruled with
                if y == 0 or x == 0:
                    k = 4
                if x == w - 1 or y == w - 1:
                    k = 1
                put(px, x0 + x, y0 + y, shade(COBALTITE, k))
        put(px, x0, y0, COBALTITE[5])
        put(px, x0 + w - 1, y0 + w - 1, COBALTITE[0])
    return img


for _i in range(3):
    register(PAINTERS, "cobaltite" + (f"_{_i + 1}" if _i else ""), lambda s=4930 + _i: cobaltite(s))


# ----------------------------------------------------------------------------------------------- the Blacklight Cap
# The Deep Gardens' mushroom that gives off ultraviolet: a cap as dark as a plum with a few pale flecks, so that all the
# light there is comes from its gills, violet and nearly white where they are thickest.
CAP_SKIN = ramp("#241A4E", "#2F2266", "#3C2D80", "#4B3A9A", "#6450B8", "#9C8CE0")
GILLS = ramp("#6A36E8", "#8E5BFF", "#B08AFF", "#D6BEFF", "#F6EEFF")
CAP_STEM = ramp("#8E86B4", "#A9A2CC", "#C2BCE0", "#D9D4F0")


def cap_top():
    """The cap from above: rings of plum, a shade paler toward the light, with flecks where the veil broke."""
    rng = random.Random(4940)
    img = blank()
    px = img.load()
    for y in range(16):
        for x in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            k = 2 + (0.8 if x + y < 11 else -0.6 if x + y > 20 else 0)
            if d > 4 and int(d) % 2 == 0:
                k -= 0.6
            put(px, x, y, shade(CAP_SKIN, k))
    for x, y in ((5, 4), (10, 6), (6, 10), (11, 11), (3, 8), (8, 2), (13, 4), (2, 13), (9, 13)):
        put(px, x, y, CAP_SKIN[5])
        put(px, x + 1, y, CAP_SKIN[4])
        put(px, x, y + 1, CAP_SKIN[4])
    return img


def cap_side():
    img = blank()
    px = img.load()
    for x in range(16):
        for y in range(16):
            put(px, x, y, shade(CAP_SKIN, 3 if y == 0 else 2 if y < 2 else 1))
    for x in (2, 6, 11, 14):
        put(px, x, 0, CAP_SKIN[5])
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
            put(px, x, y, shade(CAP_STEM, (3 if x % 2 == 0 else 1.4) - (0.8 if y > 12 else 0)))
    return img


CAP_ITEM = [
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


# What of a texture glows in ultraviolet, with Esoterra: Core, which lays <texture>_uvglow over <texture> where its lamps or
# these caps shine (amethyst_looks.UV says the same of the crystals).
def uv_light(img, dark, bright, low, high, only=None):
    """The light a texture gives off, by its own light and dark: from {@code low} of full strength at its darkest pixel to
    {@code high} at its brightest. only: the colours that glow, or all of them."""
    img = img.convert("RGBA")
    src = img.load()
    lumas = {(x, y): 0.299 * src[x, y][0] + 0.587 * src[x, y][1] + 0.114 * src[x, y][2]
             for y in range(img.height) for x in range(img.width) if src[x, y][3] and (only is None or src[x, y][:3] in only)}
    lo, hi = min(lumas.values()), max(lumas.values())
    dark, bright = ramp(dark, bright)
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    px = out.load()
    for at, luma in lumas.items():
        t = (luma - lo) / max(1, hi - lo)
        px[at] = tuple(round(a + (b - a) * t) for a, b in zip(dark[:3], bright[:3])) + (round(255 * (low + (high - low) * t)),)
    return out


FLECKS = {c[:3] for c in CAP_SKIN[4:]}
register(PAINTERS, "blacklight_cap_top_uvglow", lambda: uv_light(cap_top(), "#6A38E8", "#C8B0FF", 0.7, 1, FLECKS))
register(PAINTERS, "blacklight_cap_side_uvglow", lambda: uv_light(cap_side(), "#6A38E8", "#C8B0FF", 0.7, 1, FLECKS))
register(PAINTERS, "blacklight_cap_gills_uvglow", lambda: uv_light(cap_gills(), "#4A1CD8", "#A886FF", 0.4, 0.9))
# sklodowskite answers with a faint yellow green, as uranium's minerals that glow at all do; torbernite, whose copper
# swallows the light, and gummite with nothing
for _i in range(3):
    register(PAINTERS, "sklodowskite" + (f"_{_i + 1}" if _i else "") + "_uvglow",
             lambda n="block/sklodowskite" + (f"_{_i + 1}" if _i else ""): uv_light(PAINTERS[n](), "#4CC81C", "#C8FF5C", 0.1, 0.55))
register(PAINTERS, "blacklight_cap_top", cap_top)
register(PAINTERS, "blacklight_cap_side", cap_side)
register(PAINTERS, "blacklight_cap_gills", cap_gills)
register(PAINTERS, "blacklight_cap_stem", cap_stem)
CAP_ITEM_COLOURS = dict(zip("bcdefg", CAP_SKIN), P=GILLS[1], Q=GILLS[2], R=GILLS[4], r=CAP_STEM[0], s=CAP_STEM[1], t=CAP_STEM[3])
# What shines in the hand however dark it is, its gills and its flecks, is a layer of its own, and out of the one under it:
# where both hold a pixel, their edges fight.
CAP_ITEM_LIT = "PQRg"
PAINTERS["item/blacklight_cap"] = lambda: letters(["".join("." if ch in CAP_ITEM_LIT else ch for ch in row) for row in CAP_ITEM], CAP_ITEM_COLOURS)
PAINTERS["item/blacklight_cap_glow"] = lambda: letters(["".join(ch if ch in CAP_ITEM_LIT else "." for ch in row) for row in CAP_ITEM], CAP_ITEM_COLOURS)


def _hexes(*colours):
    return {"#%02X%02X%02X" % c[:3] for c in colours}


# What shines however dark it is: the reactor's cracks while it is awake, and the tips of sklodowskite's needles, which
# its own rays light.
GLOW = {}
for _i in range(4):
    GLOW["block/molten_pentlandite" + (f"_{_i + 1}" if _i else "")] = _hexes(*MOLTEN)
for _i in range(3):
    GLOW["block/reactor_pitchblende_awake" + (f"_{_i + 1}" if _i else "")] = _hexes(*AWAKE)
    GLOW["block/sklodowskite" + (f"_{_i + 1}" if _i else "")] = _hexes(*SKLODOWSKITE[4:])
