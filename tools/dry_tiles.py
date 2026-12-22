"""Phase 4 salt crusts, pans and floating reed mats. The living wetland plants share a palette in wet_tiles.py."""
import math
import random

from plants import blank, hexc, register

PAINTERS = {}


# ------------------------------------------------------------------------------------------------ salt
def _cells(seed, n=5):
    """The middles of a crust's polygons: one in each of n cells of a jittered ring, so none crowd each other."""
    r = random.Random(seed)
    pts = [(8 + r.uniform(-1.5, 1.5), 8 + r.uniform(-1.5, 1.5))]
    turn = r.uniform(0, 6.28)
    for k in range(n - 1):
        a = turn + 6.283 * k / (n - 1) + r.uniform(-0.3, 0.3)
        d = r.uniform(5.5, 7.5)
        pts.append(((8 + d * math.cos(a)) % 16, (8 + d * math.sin(a)) % 16))
    return pts


def _wrap(a, b):
    d = abs(a - b) % 16
    return min(d, 16 - d)


def _ridge(pts, x, y):
    """How far a pixel lies inside its polygon: 0 on the crack between two of them."""
    ds = sorted(math.hypot(_wrap(x + 0.5, px), _wrap(y + 0.5, py)) for px, py in pts)
    return ds[1] - ds[0]


def crust(seed, plate, ridge, shade, speck):
    """A cracked crust seen from above: flat plates, raised ridges that catch the light, their shadow beside them."""
    r = random.Random(seed * 31 + 7)
    pts = _cells(seed)
    tile = blank()
    px = tile.load()
    for y in range(16):
        for x in range(16):
            here = _ridge(pts, x, y)
            # the light comes from the top left: a ridge's shadow falls on the pixel below and right of it
            lit = _ridge(pts, (x - 1) % 16, (y - 1) % 16)
            if here < 0.95:
                c = ridge
            elif lit < 0.95:
                c = shade
            else:
                c = plate[1] if r.random() < 0.72 else plate[0] if r.random() < 0.55 else plate[2]
                if r.random() < 0.035:
                    c = speck
            px[x, y] = hexc(c)
    return tile


def strata(seed, top, rows):
    """A crust's side: the crust on top, then the layers it lies on, each a ragged band."""
    r = random.Random(seed)
    tile = blank()
    px = tile.load()
    for x in range(16):
        edge = 2 + (1 if math.sin(x * 1.3 + seed) > 0.3 else 0)
        y = 0
        for k, (colours, deep) in enumerate([(top, edge)] + rows):
            wob = 0 if k == 0 else int(round(0.8 * math.sin(x * 0.8 + 2.1 * k + seed)))
            end = 16 if k == len(rows) else min(16, y + deep + wob)
            while y < end:
                c = colours[1] if r.random() < 0.7 else colours[0] if r.random() < 0.5 else colours[2]
                px[x, y] = hexc(c)
                y += 1
    return tile


def pan(seed):
    """Smooth salt: nearly even, faint ripples left by the last brine."""
    r = random.Random(seed)
    colours = [hexc(c) for c in ("DFE7EA", "E9EFF0", "F1F5F5", "F8FAF9")]
    tile = blank()
    px = tile.load()
    for y in range(16):
        for x in range(16):
            u, v = math.pi * x / 8, math.pi * y / 8
            k = 1.9 + 0.7 * math.sin(v * 2 + 1.4 * math.sin(u)) + 0.4 * math.sin(u + v) + r.uniform(-0.75, 0.75)
            px[x, y] = colours[max(0, min(3, int(k)))]
    return tile


WHITE = (("E6EAEA", "F0F2F0", "F7F8F5"), "FFFFFF", "CBD4D9", "DDE3E4")
YELLOW = (("D9B93A", "E6C84A", "F0D662"), "FAE98A", "B8962A", "F6E7A0")
ORANGE = (("C97A2A", "D98A32", "E79B40"), "F4B860", "A9601E", "F0C27A")
BEDS = [(("DAD9CF", "E4E2D8", "EEECE3"), 4), (("CFC9B6", "D9D2BE", "E2DBC8"), 4), (("C7BB98", "D3C7A2", "DCD1AE"), 6)]
for _name, _look, _side in (("salt_crust", WHITE, WHITE[0]), ("yellow_salt_crust", YELLOW, YELLOW[0]), ("orange_salt_crust", ORANGE, ORANGE[0])):
    for _v, _seed in ((1, 11), (2, 29)):
        register(PAINTERS, _name + ("" if _v == 1 else f"_{_v}"),
                 lambda look=_look, seed=_seed + len(_name): crust(seed, *look))
    register(PAINTERS, _name + "_side", lambda side=_side, seed=len(_name): strata(seed, side, BEDS))
register(PAINTERS, "salt_pan", lambda: pan(64))


# ------------------------------------------------------------------------------------------------ floating reed mats
STRAW = ("#8C7A46", "#A8955A", "#C2AF72", "#D8C88E")      # dead reed, dark to light
# the two bundles that stand a pixel proud of the raft (gen_data.py's reed_mat template): columns, rows
BUNDLES = (((2, 14), (4, 6)), ((3, 15), (10, 12)))


def reed_mat(seed):
    """A raft of dead reeds seen from above: stalks lying mostly one way, ragged at its ends, two bundles on top."""
    r = random.Random(seed)
    tile = blank()
    px = tile.load()
    for y in range(16):
        # each row a stalk or two, starting and ending raggedly
        x0 = r.randint(0, 3) if 1 <= y <= 14 else r.randint(3, 6)
        x1 = 15 - (r.randint(0, 3) if 1 <= y <= 14 else r.randint(3, 6))
        shade = r.choice((1, 1, 2, 2, 3))
        for x in range(x0, x1 + 1):
            c = STRAW[shade]
            if (x + 3 * y) % 7 == 0:
                c = STRAW[0]                      # a stalk's joint
            elif r.random() < 0.08:
                c = "#648F3E" if r.random() < 0.5 else STRAW[min(3, shade + 1)]
            px[x, y] = hexc(c)
        if r.random() < 0.3 and 2 <= y <= 13:
            gap = r.randint(x0 + 2, x1 - 2)
            px[gap, y] = (0, 0, 0, 0)
    for (xa, xb), (ya, yb) in BUNDLES:
        for y in range(ya, yb):
            for x in range(xa, xb):
                c = STRAW[3] if y == ya else STRAW[2]
                if (x + 2 * y) % 5 == 0:
                    c = STRAW[1]
                px[x, y] = hexc(c)
        for x in range(xa, xb):
            if yb < 16 and px[x, yb][3]:
                px[x, yb] = hexc(STRAW[0])        # its shadow on the raft
    return tile


register(PAINTERS, "floating_reed_mat", lambda: reed_mat(5))
register(PAINTERS, "floating_reed_mat_2", lambda: reed_mat(23))
