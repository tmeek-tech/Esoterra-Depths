"""The temperate lands' blocks (biome overhaul, Phase 2, 0.39.9): wisteria's flowering leaves and hanging blossoms (purple
and white) and their falling petals, bracket fungus on old trunks, pale glowcaps on dark wood floors, and clover.

Colour rules (the doc, Taran's cards): wisteria mostly purple with about one tree in four white; bracket fungus pale
cream under a grey-brown top; glowcaps soft light blue, lit only at night (never cyan); clover low patches like pink
petals, white heads over leaves tinted by the grass under them. Drawn by small deterministic routines (fixed seeds), so
a texture only changes when this file does.
"""
import math
import random
from PIL import Image

from plants import register, put, put_wrap, blank, grid, hexc

PAINTERS = {}

# ------------------------------------------------------------------------------------------------ wisteria
# Leaves: a cool green under drooping clusters of florets, darkest where the cluster meets the twig, palest at the tips
# of its lower florets. The white kind is the same tile in white, shaded lavender grey.
LEAF_GREEN = ["#2F5429", "#3B6331", "#487239", "#558241"]
PURPLE = ["#4E3580", "#6346A0", "#7A5BB9", "#9273CD", "#AD90DD", "#C9B2EC"]
WHITE = ["#8F8CA6", "#AEABC2", "#C9C7D8", "#DEDDE9", "#EEEEF5", "#FBFBFE"]
# the florets' stalks where they show
STALK = "#5E6B3E"


def _wisteria_leaves(shades, seed):
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    # the green under it all, with holes as vanilla's leaves have
    for y in range(16):
        for x in range(16):
            if rng.random() < 0.13:
                continue
            put(px, x, y, LEAF_GREEN[min(3, int(rng.random() ** 0.8 * 4))])
    # florets in drooping clusters: each a tapering column, three to five rows, wrapping round the tile's edges
    for _ in range(17):
        cx, cy = rng.randrange(16), rng.randrange(16)
        length = rng.randint(4, 6)
        for k in range(length):
            w = 3 if k < length - 2 else (2 if k < length - 1 else 1)
            x0 = cx - w // 2 + (1 if k % 2 and w > 1 and rng.random() < 0.4 else 0)
            for dx in range(w):
                # dark where it hangs from, pale at the tip, and a light floret now and then
                v = 1 + int(4 * k / max(1, length - 1)) + (1 if rng.random() < 0.25 else 0) - (1 if dx == 0 and w > 1 else 0)
                put_wrap(px, x0 + dx, cy + k, shades[max(0, min(5, v))])
        if rng.random() < 0.6:
            put_wrap(px, cx, cy - 1, STALK)
    return img


register(PAINTERS, "wisteria_leaves", lambda: _wisteria_leaves(PURPLE, 3901))
register(PAINTERS, "white_wisteria_leaves", lambda: _wisteria_leaves(WHITE, 3901))

# Hanging blossoms: three strands of florets on the columns sway() gives (the same in every variant, so any body stacks
# on any other, and the tip goes on from the body's row 0). The body is a raceme's upper part, full and dark near the
# leaves; the tip tapers into small unopened buds.
STRANDS = [(2, 0.5, 0.0), (7, 0.6, 2.1), (12, 0.5, 4.0)]


def _strand_cols(x0, amp, phase):
    return [x0 + int(round(amp * math.sin(2 * math.pi * y / 16 + phase))) for y in range(16)]


def _floret(px, x, y, shades, rng, small=False):
    """One floret, two by two (or one pixel when small): lit on its top left, dark on its lower right."""
    if small:
        put(px, x, y, shades[1 + (1 if rng.random() < 0.5 else 0)])
        return
    put(px, x, y, shades[4 + (1 if rng.random() < 0.3 else 0)])
    put(px, x + 1, y, shades[3])
    put(px, x, y + 1, shades[2 + (1 if rng.random() < 0.3 else 0)])
    put(px, x + 1, y + 1, shades[1])


def _blossom_body(shades, v):
    """Florets in pairs of rows, to one side of the stalk and then the other, all down each strand."""
    rng = random.Random(3950 + v)
    img = blank()
    px = img.load()
    for n, (x0, amp, phase) in enumerate(STRANDS):
        cols = _strand_cols(x0, amp, phase)
        for y in range(0, 16, 2):
            side = (y // 2 + n + v) % 2
            _floret(px, cols[y] - side, y, shades, rng)
            if rng.random() < 0.35:  # a floret on the far side too, now and then
                put(px, cols[y] + (1 if side else -1) * 2 - (0 if side else 1) + side, y + 1, shades[2])
    return img


def _blossom_tip(shades):
    """The strands' lower ends: florets as the body's, smaller and darker toward the end, the last ones closed buds."""
    rng = random.Random(3990)
    img = blank()
    px = img.load()
    for n, ((x0, amp, phase), end) in enumerate(zip(STRANDS, (11, 14, 9))):
        cols = _strand_cols(x0, amp, phase)
        for y in range(0, end + 1, 2):
            side = (y // 2 + n + 1) % 2
            if y < end - 3:
                _floret(px, cols[y] - side, y, shades, rng)
            else:
                _floret(px, cols[y], y, shades, rng, small=True)
                if y + 1 <= end:
                    put(px, cols[y + 1], y + 1, shades[1])
    return img


for _tint, _shades in (("", PURPLE), ("white_", WHITE)):
    register(PAINTERS, f"{_tint}wisteria_blossoms", lambda s=_shades: _blossom_tip(s))
    register(PAINTERS, f"{_tint}wisteria_blossoms_plant", lambda s=_shades: _blossom_body(s, 1))
    register(PAINTERS, f"{_tint}wisteria_blossoms_plant_2", lambda s=_shades: _blossom_body(s, 2))

# Falling petals, as a cherry tree's: three by three, a few shapes and shades.
PETAL_SHAPES = [[".##", "###", "##."], ["##.", "###", ".##"], [".#.", "###", ".#."], ["##", "##"]]


def _petal(shades, k):
    shape = PETAL_SHAPES[k % len(PETAL_SHAPES)]
    img = Image.new("RGBA", (len(shape[0]), len(shape)), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(shape):
        for x, ch in enumerate(row):
            if ch == "#":
                px[x, y] = hexc(shades[3 + (x + y + k) % 3])
    return img


for _k in range(8):
    PAINTERS[f"particle/wisteria_petal_{_k}"] = (lambda k=_k: _petal(PURPLE, k))
    PAINTERS[f"particle/white_wisteria_petal_{_k}"] = (lambda k=_k: _petal(WHITE, k))

# ------------------------------------------------------------------------------------------------ bracket fungus
# The shelf's top (rows 0 to 9, row 0 its rim) in grey-brown growth rings round where it meets the bark, its rim and the
# edge strip (rows 12 to 15) pale cream, as the Ivory Bracket's layout; the underside cream pores.
BRACKET = {"A": "#544C46", "B": "#615851", "C": "#6E645B", "D": "#7C7166", "E": "#8B7F72", "F": "#9A8E7F", "G": "#B3A893",
           "H": "#D2C8B2", "I": "#E6DECB"}


def _bracket(v):
    rows = []
    rng = random.Random(4100 + v)
    for y in range(16):
        row = ""
        for x in range(16):
            if y <= 9:
                if y == 0:
                    row += "I"
                    continue
                if y == 1:
                    row += "H"
                    continue
                d = math.hypot((x - 7.5) * (0.7 if v == 1 else 0.85), (y - 12.5) * 1.2)
                # rings: darker bands every so often, lighter toward the rim
                band = int(d / 1.35)
                row += "ABCBDCEDFEGG"[max(0, min(11, band))]
            elif y >= 12:
                row += {12: "I", 13: "H", 14: "G", 15: "F"}[y]
            else:
                row += "."
        rows.append(row)
    img = grid(rows, BRACKET)
    px = img.load()
    for _ in range(7 if v == 1 else 10):  # pale flecks on the top
        put(px, rng.randrange(1, 15), rng.randrange(3, 9), "#A79B8A")
    for x in range(16):  # the rim's soft edge
        if rng.random() < 0.4:
            put(px, x, 1, "#C4B9A2")
    return img


def _bracket_under():
    img = blank()
    px = img.load()
    rng = random.Random(4150)
    for y in range(10):
        for x in range(16):
            put(px, x, y, "#ECE5D3" if y <= 1 else "#E2D9C4")
    for _ in range(34):  # pores
        put(px, rng.randrange(16), rng.randrange(2, 10), "#CDC2AA" if rng.random() < 0.7 else "#BFB399")
    for x in range(16):  # shadow where it meets the bark
        put(px, x, 9, "#C8BDA5")
    return img


register(PAINTERS, "bracket_fungus", lambda: _bracket(1))
register(PAINTERS, "bracket_fungus_2", lambda: _bracket(2))
register(PAINTERS, "bracket_fungus_under", _bracket_under)

# ------------------------------------------------------------------------------------------------ pale glowcaps
# A few small pale caps on thin stems. By day the caps are a pale blue-grey; at night (state lit) the same caps glow a
# soft light blue (their glow overlay drawn at full brightness).
GLOWCAP = [  # (cap centre x, cap top y, half width, stem foot y)
    (4, 9, 2, 15), (10, 7, 2, 15), (13, 11, 1, 15)]
CAP_DAY = ["#7F8C9A", "#9AA8B6", "#B4C1CE", "#CBD6E0"]
CAP_LIT = ["#6F9DD8", "#93BBEE", "#B7D3F7", "#DCEBFD"]
STEM = ["#B9BDB9", "#D4D7D2"]
# a cap seen from the side: its top row, its widest row, its underside (gills) row; 1 marks the cap, 0 the gills
CAP_ROWS = {2: [".111.", "11111", "00000"], 1: ["111", "000"]}


def _glowcap(caps):
    img = blank()
    px = img.load()
    for cx, top, hw, foot in GLOWCAP:
        rows = CAP_ROWS[hw]
        for y in range(top + len(rows) - 1, foot + 1):  # the stem, under the cap
            put(px, cx, y, STEM[1] if (y - top) % 3 else STEM[0])
        for dy, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch == ".":
                    continue
                dx = i - hw
                if ch == "0":
                    shade = 0
                elif dy == 0:
                    shade = 3 if dx <= 0 else 2
                else:
                    shade = 2 if dx < hw else 1
                put(px, cx + dx, top + dy, caps[shade])
    return img


register(PAINTERS, "pale_glowcap", lambda: _glowcap(CAP_DAY))
register(PAINTERS, "pale_glowcap_lit", lambda: _glowcap(CAP_LIT), glow=CAP_LIT[1:])

# ------------------------------------------------------------------------------------------------ clover
# Lies flat like vanilla's pink petals (flowerbed models: each quarter of the tile is one of its four patches). The
# leaves are grey, tinted by the grass colour where they grow; the white heads are a layer of their own over them.
LEAF_GREYS = ["#8C8C8C", "#A6A6A6", "#BEBEBE", "#D8D8D8"]
# a clover from above, five by four: two leaflets above, one below, round its middle (c); a its leaflets' edges
CLOVER = ["ab.ba", "bbcbb", ".bcb.", "..a.."]
# where each patch's three clovers sit in its quarter of the tile (their top left corners), and how each is turned
CLOVER_SPOTS = [(0, 0, 0), (3, 3, 1), (0, 4, 2)]


def _turned(rows, turn):
    for _ in range(turn):
        rows = ["".join(r[i] for r in reversed(rows)) for i in range(len(rows[0]))]
    return rows


def _clover_spots(seed):
    """Each clover's (x, y, turn) on the tile: three in each quarter, the quarters drawn differently."""
    rng = random.Random(seed)
    out = []
    for qx in (0, 8):
        for qz in (0, 8):
            k = rng.randrange(4)
            for x, y, t in CLOVER_SPOTS:
                out.append((qx + x, qz + y, (t + k) % 4))
    return out


def _clover_leaves():
    img = blank()
    px = img.load()
    shade = {"a": LEAF_GREYS[1], "b": LEAF_GREYS[2], "c": LEAF_GREYS[0]}
    for i, (x0, y0, turn) in enumerate(_clover_spots(4200)):
        for dy, row in enumerate(_turned(CLOVER, turn)):
            for dx, ch in enumerate(row):
                x, y = x0 + dx, y0 + dy
                if ch != "." and (x // 8, y // 8) == (x0 // 8, y0 // 8):
                    put(px, x, y, LEAF_GREYS[3] if ch == "b" and (dx + dy + i) % 4 == 0 else shade[ch])
    return img


HEAD = ["#D9CCD3", "#EDE6EA", "#FAF8F9", "#FFFFFF"]


def _clover_heads():
    """Two white heads in each patch, over the middles of two of its clovers."""
    img = blank()
    px = img.load()
    for i, (x0, y0, turn) in enumerate(_clover_spots(4200)):
        if i % 3 == 2:
            continue
        cx, cy = x0 + 2, y0 + 1
        for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1), (-1, 0), (0, -1)):
            x, y = cx + dx, cy + dy
            if (x // 8, y // 8) != (x0 // 8, y0 // 8):
                continue
            put(px, x, y, HEAD[0] if (dx, dy) in ((1, 1), (0, 1)) else HEAD[2 + (dx + dy) % 2])
    return img


def _clover_stem():
    img = blank()
    px = img.load()
    put(px, 0, 4, "#8E8E8E")
    put(px, 0, 5, "#A8A8A8")
    put(px, 0, 6, "#A8A8A8")
    return img


def _clover_item():
    """The item: four clovers in green with two white heads, as they look on grass."""
    img = blank()
    px = img.load()
    greens = {"a": "#4F8F37", "b": "#62A343", "c": "#3F7A2E"}
    for x0, y0, turn in ((1, 2, 0), (8, 1, 1), (2, 9, 3), (9, 9, 2)):
        for dy, row in enumerate(_turned(CLOVER, turn)):
            for dx, ch in enumerate(row):
                if ch != ".":
                    put(px, x0 + dx, y0 + dy, greens[ch])
    for cx, cy in ((10, 3), (4, 10)):
        for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1), (-1, 0), (0, -1)):
            put(px, cx + dx, cy + dy, HEAD[0] if (dx, dy) in ((1, 1), (0, 1)) else HEAD[2 + (dx + dy) % 2])
    return img


register(PAINTERS, "clover", _clover_leaves)
register(PAINTERS, "clover_flowers", _clover_heads)
register(PAINTERS, "clover_stem", _clover_stem)
PAINTERS["item/clover"] = _clover_item
