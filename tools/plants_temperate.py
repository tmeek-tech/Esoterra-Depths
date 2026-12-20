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
# Three leaf tiles. The scalloped sprays overlap, with a little blue-green foliage between them.
# Keep the highlights close to lilac, even on the white tree's cool side.
PURPLE = ["#47267C", "#6037AF", "#8048D1", "#995FE8", "#B481FB", "#D1AAFF", "#F1D9FF"]
WHITE = ["#83789C", "#A69CC0", "#BEB9D9", "#DBD7F2", "#EEEAFB", "#FCF9FF", "#FFFEE8"]
LEAF_GREEN = ["#26394A", "#305448", "#46714E", "#779150"]

# Petals catch the light at the lip and curl into shadow. A small narrow spray breaks up the wider ones.
SPRAYS = (
    ("..54..", ".64353", "542231", "35442.", ".23341", ".4512.", "..323.", "..42..", "...1.."),
    (".45..", "63443", "34421", ".5322", "4523.", ".242.", "..1.."),
    (".43.", "5532", "324.", ".43.", ".12.", "..3."),
)
# x, y, spray. Stagger the rows so there is no straight band of colour across adjacent blocks.
RACEMES = (
    ((0, 1, 0), (6, -2, 1), (11, 2, 0), (4, 5, 2), (9, 7, 1), (-2, 10, 0), (4, 12, 1)),
    ((-2, -2, 1), (4, 1, 0), (11, -1, 1), (0, 5, 2), (9, 6, 0), (4, 10, 1), (14, 11, 2)),
    ((1, -3, 0), (8, 0, 1), (13, 3, 2), (0, 6, 1), (5, 5, 0), (11, 10, 0), (6, 12, 2)),
)


def _wisteria_leaves(shades, v):
    img = blank()
    px = img.load()
    rng = random.Random(3901 + v)
    # Pairs of leaflets on the darker inside of the crown, with pinholes of daylight.
    for _ in range(30):
        x, y = rng.randrange(16), rng.randrange(16)
        for dx, dy, shade in [(0, 0, 2), (1, 0, 3), (0, 1, 1), (-1, 1, 2), (-1, 2, 0), (1, 2, 1), (2, 2, 2), (1, 3, 0)]:
            put_wrap(px, x + dx, y + dy, LEAF_GREEN[shade])
    for i, (x, y, shape) in enumerate(RACEMES[v]):
        # Some sprays sit a little further back. Draw their cool shadow first, then the florets.
        value = -1 if (i + v) % 5 == 0 else 0
        for shadow in (1, 0):
            for dy, row in enumerate(SPRAYS[shape]):
                for dx, key in enumerate(row if i % 2 else row[::-1]):
                    if key != ".":
                        shade = 0 if shadow else int(key) + value
                        put_wrap(px, x + dx + shadow, y + dy + shadow, shades[shade])
    return img


# The fringe wraps the corners. Leave the skyline broken and let a few loose tips reach below the leaf block.
FRINGE = (
    ".....45.....3...", "...543235..54...", "..634425456245..", ".53225334533241.",
    "4523532165242532", "243635443413342.", ".312343224526431", "452143452341231.",
    "2343.232443.254.", ".452.56.223.452.", ".13..342.4...23.", "..4..24.35..34..",
    ".....3...2...2..", "......4..43..4..", ".........1......", ".........4......",
)
FRINGE_SHORT = (
    "................", "..5......45.....", ".643...453246...", ".5323.54123564..",
    "425413423434325.", ".343543.2152612.", "642145.34442354.", ".23453.2523.421.",
    "..153..43.345..2", ".352...21.542...", "..42...34..43...", "...3....3...254.",
    "...4........34..", ".............2..", "................", "................",
)
FRINGE_LONG = (
    "..........45....", "....54..65423...", "..523456442.34..", ".453245213553...",
    "6321.4312534352.", ".423451.42325461", "355.22463241342.", ".23.45432.3541..",
    ".452.1354.42.53.", "..34..42.343.12.", "554..341..25.34.", ".32...43..12..4.",
    "..43......24....", "..2.......3.....", "..4........34...", "...........2....",
)

# Each band of 5, 6 and 5 columns is one spray on the hanging model. Keep stalks at the same
# columns on rows 0 and 15, so both stems and either taper can follow either stem.
BLOOM_STEMS = (
    (".342. .2352. ..31.",
     ".5632 45231. .543.",
     "5421. .34532 432..",
     ".234. ..3254 .235.",
     ".5432 .4622. .5421",
     "..224 53241. 423..",
     ".452. .3235. .532.",
     "6342. ..541. .3463",
     ".215. .343.. ..32.",
     ".541. .25342 .4521",
     "43232 .6432. 532..",
     ".2254 3424.. .352.",
     "..42. .2243. .341.",
     ".532. .5621. ..452",
     "3421. 43243. .233.",
     ".234. .342.. .542."),
    ("..31. .3421. .354.",
     ".435. ..2643 4521.",
     ".6521 .4522. .324.",
     "342.. 6324.. .2532",
     ".253. .1553. .541.",
     ".342. ..3421 432..",
     "..531 .453.. .563.",
     ".342. 54321. .2423",
     "4531. .3345. ..143",
     ".246. ..32.. .452.",
     "..32. .3521. 632..",
     ".541. .42632 .325.",
     "5324. ..432. .5432",
     ".241. .6532. ..231",
     ".3542 3424.. .453.",
     ".132. .2234. .342."),
)
BLOOM_TIPS = (
    (".253. .3421. .342.",
     "45221 54263. ..452",
     ".342. .2432. .321.",
     "..531 ..3421 452..",
     ".341. .452.. .231.",
     "452.. 6324.. ..3..",
     "..32. .2443. ..54.",
     ".54.. ..351. ..1..",
     "..2.. .542.. ...3.",
     "..4.. 4324.. .....",
     "..... ..32.. .....",
     "..... .45... .....",
     "..... ..3... .....",
     "..... ..23.. .....",
     "..... ..1... .....",
     "..... ..4... ....."),
    (".532. .243.. .425.",
     "..261 .5342. .5632",
     ".342. .3421. .242.",
     "452.. ..53.. 452..",
     ".241. .32... .243.",
     ".532. ..45.. .3521",
     "..24. ..2... .341.",
     ".453. ..3... ..452",
     ".32.. ...... .321.",
     "..52. ...... .54..",
     ".32.. ...... ..2..",
     "..3.. ...... ..34.",
     "..42. ...... ..1..",
     "..2.. ...... .43..",
     ".34.. ...... ..2..",
     "..1.. ...... ....."),
)


def _flowers(shades, rows):
    return grid([row.replace(" ", "") for row in rows], {str(i): shade for i, shade in enumerate(shades)})


for _tint, _shades in (("", PURPLE), ("white_", WHITE)):
    for _v, _fringe in enumerate((FRINGE, FRINGE_SHORT, FRINGE_LONG)):
        _suffix = f"_{_v + 1}" if _v else ""
        register(PAINTERS, f"{_tint}wisteria_fringe{_suffix}", lambda s=_shades, rows=_fringe: _flowers(s, rows))
        register(PAINTERS, f"{_tint}wisteria_leaves{_suffix}", lambda s=_shades, v=_v: _wisteria_leaves(s, v))
    for _part, _tiles in (("", BLOOM_TIPS), ("_plant", BLOOM_STEMS)):
        for _v, _rows in enumerate(_tiles):
            _suffix = f"_{_v + 1}" if _v else ""
            register(PAINTERS, f"{_tint}wisteria_blossoms{_part}{_suffix}", lambda s=_shades, rows=_rows: _flowers(s, rows))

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
                # Follow the curved edge of the shelf all the way back to the bark.
                d = math.hypot((x - (7 if v == 1 else 8)) * 1.35, y - 10)
                # rings: darker bands every so often, lighter toward the rim
                band = int(d + (0.4 if v == 2 else 0))
                row += "ABDCEDGFGHII"[min(11, band)]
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


def _cap_skin(caps):
    """Pale speckled domes, scalloped rims and shaded gills on the shared mushroom model."""
    from plants_vent import CAP_TOP, CAP_SIDE, CAP_UNDER, MUSH_STEM
    img = blank()
    px = img.load()
    for size, (x0, y0, x1, y1) in CAP_TOP.items():
        for x in range(x0, x1):
            for y in range(y0, y1):
                i, j = x - x0, y - y0
                spot = (i, j) in ((1, 1), (size - 2, size - 3))
                put(px, x, y, caps[3 if spot else 2 if i + j < size - 1 else 1 if i + j < size + 1 else 0])
        a, b, end, _ = CAP_SIDE[size]
        for x in range(a, end):
            put(px, x, b, caps[2 if x == a + 1 else 1])
            put(px, x, b + 1, caps[3 if x % 2 else 2])
        a, b, end, bottom = CAP_UNDER[size]
        for x in range(a, end):
            for y in range(b, bottom):
                put(px, x, y, caps[0] if (x + y) % 2 else caps[1])
    a, b, end, bottom = MUSH_STEM
    for x in range(a, end):
        for y in range(b, bottom):
            put(px, x, y, "#82839B" if y == 0 else STEM[int(x == a and y < 4)])
    return img


register(PAINTERS, "pale_glowcap", lambda: _glowcap(CAP_DAY))  # inventory
register(PAINTERS, "pale_glowcap_day", lambda: _cap_skin(CAP_DAY))
register(PAINTERS, "pale_glowcap_lit", lambda: _cap_skin(CAP_LIT), glow=CAP_LIT[1:])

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
