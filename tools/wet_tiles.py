"""The wetland plants of Phases 4 and 5. Original cutout sprites at 16 pixels per block."""
import random

from PIL import Image

from plants import blank, hexc, put, register

PAINTERS = {}


def duckweed(look):
    """Little pairs of fronds with a shared shadow, gathering along one edge. The model also turns four ways."""
    img = blank()
    px = img.load()
    r = random.Random(931 * look)
    greens = ("#327343", "#4D9339", "#76B938", "#9FD645", "#CFEC68")
    for x, y, count in (((4, 5, 10), (11, 9, 6), (2, 14, 4)),
                        ((11, 4, 9), (5, 12, 6), (2, 6, 2)),
                        ((3, 8, 8), (12, 2, 4), (12, 14, 3)))[look - 1]:
        for _ in range(count):
            a, b = x + r.randint(-4, 3), y + r.randint(-3, 3)
            k = r.choice([1, 2, 2, 3])
            put(px, a, b + 1, greens[0])
            put(px, a + 1, b + 1, greens[k - 1])
            put(px, a, b, greens[k + 1])
            put(px, a + 1, b, greens[k])
            if r.random() < .75:
                put(px, a + 2, b - 1, greens[r.randint(2, 4)])
                put(px, a + 2, b, greens[1])
    return img


# Draw in whole stems, with y measured upward from the bed. The blade's lit edge tapers
# to one pixel, and the darker side ends early. Keep the brightest greens off the seed heads.
SEDGE = ("#294A2C", "#365F2D", "#427332", "#518635", "#63993E", "#80AE50")
OLIVE = ("#334D29", "#465F2F", "#597536", "#6B8941", "#819D4C", "#98AE61")
RUSH = ("#244932", "#315D34", "#407337", "#51873D", "#659B47", "#83AF5A")


def stroke(px, h, colours, start, bend, tip, light=0, broad=True):
    """A curved blade or a single stem, with a dark folded base and a finer, lighter tip."""
    x, y = start
    bx, by = bend
    tx, ty = tip
    side = 1 if tx <= x else -1
    steps = 3 * max(by - y, ty - y, abs(tx - x))
    for i in range(steps + 1):
        t = i / steps
        u = 1 - t
        a = round(x * u * u + 2 * bx * u * t + tx * t * t)
        b = h - 1 - round(y * u * u + 2 * by * u * t + ty * t * t)
        k = max(0, min(5, int(t * 3.8) + light + 1))
        if broad and t < .62 and 0 <= a + side < 16:
            px[a + side, b] = hexc(colours[max(0, k - 1)])
        px[a, b] = hexc(colours[k])


def sedge(look, blocks):
    """Fans of arching grass. Outer blades turn down, leaving air between the taller inner ones."""
    h = blocks * 16
    img = Image.new("RGBA", (16, h))
    px = img.load()
    # Each blade gives its foot, bend, tip and distance from the lit side.
    blades = (
        ((6, 4, 12, 1, 8, -1), (9, 13, 11, 15, 8, -1), (9, 11, 12, 13, 12, 0),
         (7, 6, 11, 4, 12, 0), (8, 8, 8, 9, 10, -1), (6, 4, 8, 0, 5, 0),
         (9, 13, 7, 14, 4, 1), (7, 8, 6, 11, 7, 0), (7, 6, 6, 4, 5, 1)),
        ((9, 8, 11, 11, 13, -1), (6, 3, 9, 0, 6, -1), (7, 6, 9, 3, 11, 0),
         (10, 13, 11, 15, 8, 0), (6, 3, 8, 1, 4, 0), (9, 9, 7, 12, 10, 0),
         (8, 8, 8, 6, 9, 1), (9, 10, 6, 14, 4, 1), (6, 5, 5, 3, 5, 0)),
        ((6, 3, 8, 1, 7, -1), (9, 10, 8, 13, 10, -1), (7, 7, 9, 5, 11, 0),
         (8, 10, 8, 9, 10, -1), (6, 5, 7, 2, 4, 1), (9, 13, 7, 15, 5, 0),
         (8, 8, 6, 5, 7, 0), (9, 10, 4, 12, 5, 1)),
    )[look - 1]
    for x, bx, by, tx, ty, light in blades:
        stroke(px, h, SEDGE, (x, 0), (bx, by * blocks), (tx, ty * blocks), light)
    return img


# (x, top, length, palette) for each spike. The head stays cylindrical as it
# ripens from green to chestnut and finally splits to show the lighter down.
CHESTNUT = ("#412D22", "#573827", "#70472E", "#885D3B", "#A17B4B")
RUSSET = ("#482D22", "#5F3925", "#7B472B", "#965E37", "#A77B49")
DOWN = ("#59412A", "#785A37", "#906D47", "#A88858", "#BEA373")
BUD = ("#45512B", "#59642C", "#737839", "#898946", "#A09957")
SPIKES = (
    ((5, 3, 6, CHESTNUT),),
    ((10, 4, 7, RUSSET),),
    ((4, 6, 5, RUSSET), (10, 2, 7, CHESTNUT)),
    ((7, 3, 6, DOWN),),
    ((4, 2, 6, CHESTNUT), (11, 8, 4, BUD)),
)


def cattails(look, blocks):
    """Five silhouettes of one plant. The older, opening head has a few loose tufts of down."""
    h = blocks * 16
    img = Image.new("RGBA", (16, h))
    px = img.load()
    leaves = OLIVE if look == 4 else RUSH
    for x, y, length, browns in SPIKES[look - 1]:
        root = 7 if x < 7 else 9
        stroke(px, h, leaves, (root, 0), (x, h // 2), (x, h - y - length), 0, False)
        px[x, y - 1] = hexc(browns[4])
        for j in range(length):
            px[x, y + j] = hexc(browns[4 if j == 0 else 3 if j < length - 2 else 2])
            px[x + 1, y + j] = hexc(browns[2 if j == 0 else 0 if j == length - 1 else 1])
        if browns == DOWN:
            for i, j in ((-1, 1), (1, 2), (2, 3), (0, 4)):
                px[x + i, y + j] = hexc(DOWN[4])
    for x, bx, tx, reach, light in (
            (6, 5, 1, .55, -1), (9, 12, 14, .60, -1), (8, 8, 6, .68, -1),
            (6, 3, 2, .69, 0), (9, 10, 12, .72, 0), (8, 8, 9, .53, 0),
            (6, 5, 0, .34, 0), (9, 10, 15, .39, 0), (8, 8, 4, .46, 1),
            (9, 11, 13, .24, 1), (7, 7, 6, .26, 0)):
        if look in (2, 5):
            x, bx, tx = 15 - x, 15 - bx, 15 - tx
        if look == 4:
            # A slender fan with tips bowing out from the dry stalk.
            tip = round((h - 5) * reach)
            bend = round(tip * 1.12)
        else:
            tip = round((h - look) * reach)
            bend = round(tip * .80)
        stroke(px, h, leaves, (x, 0), (bx, bend), (tx, tip), light)
    return img


# The same nine-pixel tuft and seven-pixel wisp wrap two staggered crosses.
# Every body and tip shares the core of each tuft at a block boundary.
# A strand pales toward its end (0.43.3). A grid gives each pixel its shade within the tuft. How far it hangs over the
# end of the strand then slides that shade along one long ramp, from the deep green of the canopy to a pale grey sage
# (the grey green of Spanish moss, never white: a white strand reads as blossom from far off).
SAGE = ("#17281E", "#213527", "#2D4431", "#3B553D", "#4C684A", "#607B58", "#778F69", "#8FA47C", "#A5B68F", "#B8C5A1",
        "#C8D1B1", "#D5DBC0")
# The lengths over the tip that each have their own textures (block.HangingMossPlantBlock.MOST).
MOSS_LENGTHS = 5
MOSS_BODY = (
    ("..43123....3214.", ".341023...431.2.", ".42.1343..53.12.", "32.23143..42132.",
     "4.342.24...3124.", "..541..3...43.34", ".35412.....532.4", ".442031...243.2.",
     ".3.2134..143214.", "...31245..3312..", "..1423.4..4.22..", "..23.32....132..",
     ".343.23.....343.", ".42..43....1243.", "..321542..232.4.", "..43123...4312.."),
    ("..13243....4213.", "..243145..34123.", ".34..215..42.34.", ".4...143..3.1245",
     "....234.....14..", "...342.3...32.4.", "..24.1.4...3..3.", ".24..12...4..2..",
     ".3...23......14.", "....352.....3..4", "...23.4....41...", "..231..4..42.12.",
     "..43.123..3.342.", ".34..143....435.", ".432.342...2324.", "..32143....3213."),
    ("..43213...24312.", "..34123...34.23.", "...32143..4.134.", "...1324....12454",
     "..232.45...232.4", ".343..3...143...", ".42.124...34.2..", "34..232...4.232.",
     "4.1343......342.", "..24321....2354.", "..33134...143.45", ".342..45..32..3.",
     ".45..245..4213..", ".3..143...4.143.", "...21432...1243.", "..43123....3214."),
)
MOSS_TIP = (
    ("..43123....3214.", ".3410235..431.3.", ".42.1344..53.23.", "32.232.4..42.345",
     "4..341.3...234.5", "...5412...143..4", "..45323...353...", "..34.24...4.4...",
     ".34..454....3...", ".4..25.3....5...", "....34.4........", "...24..5........",
     "...34...........", "...5............", "...4............", "...6............"),
    ("..13243....4213.", "..243145..34123.", ".343.215..42.34.", ".52..133..3.1245",
     ".4..234.....23.4", "....454....143..", "...34.5...2435..", "...4..3...34.4..",
     "...5..4...5.13..", "...4..4..4..34..", ".......5.5..45..", "...........34...",
     "...........5....", "...........4....", "............5...", "............6..."),
    ("..43213...24312.", "..34123...34.23.", "...32143..4.134.", "...1324....12454",
     "..232.45...242.4", ".343..3...34.3..", ".45.124...4..25.", ".4..232......4..",
     "...1343......5..", "...3454.....4...", "...4..4.....6...", "...3..5.........",
     "..4...4.........", "..5...3.........", "......4.........", "................"),
)


def moss(look, above):
    """One block of a strand, {above} blocks over its tip (0 for the tip itself)."""
    img = blank()
    px = img.load()
    r = random.Random(4409 * look + above)
    for y, row in enumerate((MOSS_BODY if above else MOSS_TIP)[look - 1]):
        assert len(row) == 16
        # The end of the strand gains the most light, the last block or so nearly all of it.
        height = (above * 16 + 15 - y) / (MOSS_LENGTHS * 16 + 15)
        lift = 6.1 * (1 - height) ** 2.1 - 1.4
        for x, tone in enumerate(row):
            if tone != ".":
                # Recess the narrower wisp into the shadow of the fuller tuft.
                shade = int(tone) - (1 if x >= 9 and tone != "0" else 0)
                # Whole tones meet in a stipple, so no band crosses the strand.
                px[x, y] = hexc(SAGE[max(0, min(len(SAGE) - 1, int(shade + lift + r.random())))])
    return img


def stand(name, painter, variants, parts, painters=PAINTERS):
    """Slice one plant top to bottom. All its blocks use the same model index from its foot."""
    for v in range(1, variants + 1):
        for i, part in enumerate(parts):
            key = name + part + ("" if v == 1 else f"_{v}")
            register(painters, key, lambda look=v, y=i * 16: painter(look, len(parts)).crop((0, y, 16, y + 16)))


for _parts in (("_short_top", "_short_bottom"), ("_top", "_middle", "_bottom")):
    stand("cattails", cattails, len(SPIKES), _parts)
stand("sedge", sedge, 3, ("",))
stand("tall_sedge", sedge, 2, ("_top", "_bottom"))

for _v in (1, 2, 3):
    _suffix = "" if _v == 1 else f"_{_v}"
    register(PAINTERS, "duckweed" + _suffix, lambda v=_v: duckweed(v))
    register(PAINTERS, "hanging_moss" + _suffix, lambda v=_v: moss(v, 0))
    for _n in range(1, MOSS_LENGTHS + 1):
        register(PAINTERS, f"hanging_moss_plant_above{_n}{_suffix}", lambda v=_v, n=_n: moss(v, n))

# ------------------------------------------------------------------------------------------------ cottongrass (0.44.1)
# The fens' cottongrass: a few thin stalks, each with a tuft of white down that hangs a little to one side, over a low fan
# of blades. The down is a cool white with grey under it, so that a drift of it reads as mist caught on the ground.
COTTON = ("#A9B4B2", "#CBD3D0", "#E4E9E6", "#F8FAF8")
TUFTS = {  # by size, from the stalk's end down: pixels as (dx, dy, shade), dx to the side it hangs
    3: ((0, 0, 3), (1, 0, 2), (-1, 1, 2), (0, 1, 3), (1, 1, 3), (0, 2, 2), (1, 2, 2), (2, 2, 1), (1, 3, 1)),
    2: ((0, 0, 3), (1, 0, 2), (0, 1, 3), (1, 1, 2), (1, 2, 1)),
    1: ((0, 0, 2), (0, 1, 3), (1, 1, 1))}


def cottongrass(look):
    img = blank()
    px = img.load()
    for x, bx, by, tx, ty, light in (
            ((6, 4, 5, 2, 6, -1), (9, 11, 5, 13, 5, -1), (7, 7, 5, 6, 8, 0), (10, 10, 4, 11, 8, 0)),
            ((8, 5, 4, 3, 5, -1), (8, 11, 6, 13, 7, -1), (7, 7, 4, 5, 9, 0), (10, 9, 4, 12, 4, 0)),
            ((6, 5, 4, 3, 4, -1), (9, 12, 4, 14, 5, -1), (9, 9, 5, 11, 8, 0), (6, 6, 4, 6, 8, 0)))[look - 1]:
        stroke(px, 16, SEDGE, (x, 0), (bx, by), (tx, ty), light, False)
    # each stalk: its foot, where its tuft hangs, the tuft's size and side
    for x, tx, ty, size, side in (
            ((5, 4, 3, 3, -1), (8, 9, 1, 3, 1), (11, 13, 5, 2, 1)),
            ((6, 6, 2, 3, -1), (9, 11, 4, 3, 1), (4, 2, 7, 2, -1), (11, 14, 8, 1, 1)),
            ((5, 3, 5, 2, -1), (8, 8, 2, 3, 1), (10, 12, 6, 2, 1)))[look - 1]:
        stroke(px, 16, OLIVE, (x, 0), (x, 8), (tx, 15 - ty), 1, False)
        for dx, dy, k in TUFTS[size]:
            put(px, tx + side * dx, ty + dy, COTTON[k])
    return img


for _k in (1, 2, 3):
    register(PAINTERS, "cottongrass" + (f"_{_k}" if _k > 1 else ""), lambda k=_k: cottongrass(k))
