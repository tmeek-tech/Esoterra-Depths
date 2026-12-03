#!/usr/bin/env python3
"""Nether gravel (0.34.6): vanilla's gravel, recoloured to netherrack's reds as the game loads its textures.

Taran, 2026-12-02: "Replace gravel in the nether with a new nether gravel. It should have a similar texture to gravel, be
the same red as netherack, fall like gravel, and burn forever like netherack."

The game draws it as amethyst_looks.py draws the sapphire: vanilla's paletted_permutations atlas source (written into
assets/minecraft/atlases/blocks.json with the amethyst's) makes the sprite minecraft:block/gravel_explorationremix_nether
from vanilla's gravel texture, every pixel of the key's colour k in the palette's colour k. The key is gravel's eight
colours, darkest first; the palette maps them onto netherrack's reds by brightness, so the block keeps gravel's pebbles
pixel for pixel and its average colour is netherrack's. The jar holds only the two rows of colours (textures/palette),
never Mojang's pictures.

python3 tools/nether_gravel.py --sheet OUT.png CLIENT_JAR draws every look tiled beside netherrack, from vanilla's
textures in the game's client jar (the jar is only read, never copied).
"""
import io
import os
import sys
import zipfile

from PIL import Image, ImageDraw, ImageFont

MOD = "explorationremix"

# Vanilla 1.20.1's gravel: its eight colours, darkest first (the two darkest are the gaps between its pebbles).
KEY = ("#645B5B", "#726B69", "#817F7F", "#89817E", "#968E8E", "#979797", "#B1A2A2", "#B0AEAE")
# Vanilla's netherrack, darkest first: the reds the looks are drawn from.
NETHERRACK = ("#411616", "#511515", "#501B1B", "#572121", "#652828", "#723232", "#854242")


def _rgb(c):
    return tuple(int(c[k:k + 2], 16) for k in (1, 3, 5))


def _hex(c):
    return "#%02X%02X%02X" % tuple(max(0, min(255, round(v))) for v in c[:3])


def _lum(c):
    return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2]


def _on_netherrack(lum):
    """The colour on netherrack's ramp (its colours by brightness) that is lum bright, carried on past its ends."""
    pts = sorted((_lum(_rgb(h)), _rgb(h)) for h in NETHERRACK)
    if lum <= pts[0][0]:
        a, b = pts[0], pts[1]
    elif lum >= pts[-1][0]:
        a, b = pts[-2], pts[-1]
    else:
        a, b = next((a, b) for a, b in zip(pts, pts[1:]) if a[0] <= lum <= b[0])
    t = (lum - a[0]) / (b[0] - a[0])
    return tuple(a[1][i] + (b[1][i] - a[1][i]) * t for i in range(3))


def reds(lo, hi, gaps=None):
    """Gravel's colours spread by brightness over netherrack's from lo to hi (its brightness scale, darkest 31,
    brightest 80); gaps: colours of their own for the two darkest, the gaps between the pebbles."""
    lums = [_lum(_rgb(h)) for h in KEY]
    out = [_hex(_on_netherrack(lo + (l - lums[0]) * (hi - lo) / (lums[-1] - lums[0]))) for l in lums]
    if gaps:
        out[0], out[1] = gaps
    return tuple(out)


# The three looks of the look card (2 Dec 2026, picture exploration-remix/nether-gravel/looks.png):
LOOKS = {
    # A: netherrack's own reds, its darkest to its brightest; the softest
    "reds": reds(31, 80),
    # B (recommended, built in 0.34.6): the same reds with dark gaps between the pebbles, as gravel reads, the tops a
    # little brighter
    "dark_gaps": reds(31, 88, gaps=("#2C0D0E", "#45161A")),
    # C (Taran's pick, 3 Dec 2026, built in 0.36.1): a step lighter than netherrack, so beaches stand out from the rock
    # round them; its average is #6D2F2F (netherrack's #622626), the falling dust's colour (block.NetherGravelBlock)
    "lighter": reds(36, 92),
}
LOOK = "lighter"

PERMUTATION = f"{MOD}_nether"
# The sprite the game makes (vanilla's texture's name and the permutation, in vanilla's namespace, as the source works).
SPRITE = f"minecraft:block/gravel_{PERMUTATION}"
SPRITES = {SPRITE}


def palette(colours):
    """A row of colours in KEY's order."""
    assert len(colours) == len(KEY), colours
    img = Image.new("RGBA", (len(colours), 1))
    for i, c in enumerate(colours):
        img.putpixel((i, 0), _rgb(c) + (255,))
    return img


# textures/palette/<name>.png, written with the other textures (textures.PAINTERS). Not in an atlas: only read.
PAINTERS = {"palette/gravel": lambda: palette(KEY), "palette/nether_gravel": lambda: palette(LOOKS[LOOK])}

# The atlas source, added to vanilla's blocks atlas beside the amethyst's (amethyst_looks.atlas).
SOURCE = {"type": "paletted_permutations", "textures": ["minecraft:block/gravel"], "palette_key": f"{MOD}:palette/gravel",
          "permutations": {PERMUTATION: f"{MOD}:palette/nether_gravel"}}


# ------------------------------------------------------------------------------------------------ review sheet
def recolour(img, colours):
    """What the game makes of vanilla's gravel: each key colour's pixels in the palette's colour, others as they were."""
    to = {_rgb(k): _rgb(c) for k, c in zip(KEY, colours)}
    out = img.convert("RGBA")
    px = out.load()
    for y in range(out.size[1]):
        for x in range(out.size[0]):
            r, g, b, a = px[x, y]
            if (r, g, b) in to:
                px[x, y] = to[(r, g, b)] + (a,)
    return out


def average(img):
    px = img.load()
    n = img.size[0] * img.size[1]
    return _hex(tuple(sum(px[x, y][i] for x in range(img.size[0]) for y in range(img.size[1])) / n for i in range(3)))


def sheet(out_path, client_jar):
    with zipfile.ZipFile(client_jar) as z:
        def vanilla(t):
            return Image.open(io.BytesIO(z.read(f"assets/minecraft/textures/block/{t}.png"))).convert("RGBA").crop((0, 0, 16, 16))
        gravel, netherrack = vanilla("gravel"), vanilla("netherrack")
    font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 14)
    tiles = [("vanilla gravel", gravel)] + [(f"{k}{' (built)' if k == LOOK else ''}", recolour(gravel, c)) for k, c in LOOKS.items()] \
        + [("netherrack", netherrack)]
    size, pad = 48 * 4, 16
    img = Image.new("RGB", (len(tiles) * (size + pad) + pad, size + 2 * pad + 36), (30, 31, 36))
    d = ImageDraw.Draw(img)
    for i, (label, t) in enumerate(tiles):
        big = Image.new("RGBA", (48, 48))
        for x in range(3):
            for y in range(3):
                big.paste(t, (16 * x, 16 * y))
        x0 = pad + i * (size + pad)
        img.paste(big.resize((size, size), Image.NEAREST), (x0, pad))
        d.text((x0, pad + size + 4), label, font=font, fill=(235, 235, 235))
        d.text((x0, pad + size + 20), average(t), font=font, fill=(170, 170, 170))
    img.save(out_path)
    print(out_path, img.size)


if __name__ == "__main__":
    if len(sys.argv) == 4 and sys.argv[1] == "--sheet":
        sheet(sys.argv[2], sys.argv[3])
    else:
        sys.exit("usage: python3 tools/nether_gravel.py --sheet OUT.png CLIENT_JAR")
