"""Wet lands, Phase 5. Original cutout sprites at one pixel per sixteenth of a block."""
import math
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


def cattails(look, blocks):
    """Paint the whole stand so each blade crosses the joins. Seed heads sit well above the arching leaves."""
    h = blocks * 16
    img = Image.new("RGBA", (16, h))
    px = img.load()
    r = random.Random(853 * look + blocks)
    greens = ("#285536", "#357739", "#5F983A", "#8AB840", "#B5D758")
    cob = ("#5B311E", "#89411F", "#B65E27", "#DD8E43")
    # Two staggered, sunlit spikes. The thin ochre lines on top are the spent male flowers.
    for x, y in (((4, 3), (10, 7)), ((3, 8), (9, 2)), ((6, 2), (12, 6)))[look - 1]:
        length = r.randint(5, 7)
        for row in range(y + length, h):
            t = row / h
            px[round(x + (8 - x) * t * t * .7), row] = hexc(greens[3 if t < .58 else 2])
        for i in (1, 2):
            px[x, y - i] = hexc("#DCAD57")
        for row in range(length):
            px[x, y + row] = hexc(cob[3 if row == 0 else 1 if row == length - 1 else 2])
            px[x + 1, y + row] = hexc(cob[0 if row == length - 1 else 1])
    for i in range(13):
        root = r.uniform(4, 11)
        side = (-1 if i % 2 else 1)
        reach = side * r.uniform(1.2, 6.8)
        length = r.randint(h // 3, h - 10)
        dark = r.randint(0, 1)
        for j in range(length):
            t = j / length
            x = round(root + reach * t ** 2)
            y = h - 1 - j
            tone = min(4, int(t * 3.3) + dark)
            if 0 <= x < 16:
                px[x, y] = hexc(greens[tone])
            if t < .52 and 0 <= x - side < 16:
                px[x - side, y] = hexc(greens[max(0, tone - 1)])
    return img


def moss(look, tip):
    """Sage green skeins. Full strands meet at the same columns on every body and tip."""
    img = blank()
    px = img.load()
    r = random.Random(991 * look + int(tip))
    shades = ("#314F31", "#486C3D", "#608948", "#87A85B", "#AEC877")
    for i, x in enumerate((2, 5, 9, 13)):
        end = ((8, 15, 12, 6) if look == 1 else (11, 6, 15, 10))[i] if tip else 16
        phase = r.choice((-1, 1))
        for y in range(end):
            a = x + round(phase * math.sin(y * math.pi / 7.5))
            tone = r.choice((1, 2, 2, 3)) if i % 2 else r.choice((0, 1, 2))
            put(px, a, y, shades[tone])
            if r.random() < .66 and y < end - 2:
                put(px, a + 1, y, shades[tone + 1])
                put(px, a + 1, y + 1, shades[tone])
            if r.random() < .23:
                put(px, a - 1, y, shades[tone + 1])
    return img


for _v in (1, 2, 3):
    _suffix = "" if _v == 1 else f"_{_v}"
    register(PAINTERS, "duckweed" + _suffix, lambda v=_v: duckweed(v))
    if _v <= 2:
        register(PAINTERS, "hanging_moss" + _suffix, lambda v=_v: moss(v, True))
        register(PAINTERS, "hanging_moss_plant" + _suffix, lambda v=_v: moss(v, False))
    for _n, _parts in ((2, ("short_top", "short_bottom")), (3, ("top", "middle", "bottom"))):
        for _i, _part in enumerate(_parts):
            register(PAINTERS, "cattails_" + _part + _suffix,
                     lambda v=_v, n=_n, y=_i * 16: cattails(v, n).crop((0, y, 16, y + 16)))
