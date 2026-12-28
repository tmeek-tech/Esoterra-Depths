#!/usr/bin/env python3
"""The mod's crystals drawn as vanilla's amethyst, recoloured (0.27.2).

Taran, 2026-11-30: "Can you make the asurine geode sapphire instead and have all the crystals in this mod look like
recolored amethyst?"

The game recolours its own amethyst as it loads its textures, with vanilla's paletted_permutations atlas source (the one
that colours armour trims): assets/minecraft/atlases/blocks.json, written here, names amethyst's textures, a key (the
colours they are drawn in) and a palette for each look, and the game adds to the blocks atlas a sprite
<texture>_<permutation> for each pair, in which every pixel of the key's colour k takes the palette's colour k. So the jar
holds only rows of colours (textures/palette), never Mojang's pictures, and the crystals keep amethyst's shapes and
shading pixel for pixel. A palette colour may be clear: a glow palette keeps a crystal's lit facets, edges and glints
and clears the rest, and the crystals' models draw it again at full brightness (their glow overlay).

A pixel whose colour is not in the key keeps its own colour, so under a resource pack that redraws amethyst in other
colours those pixels stay the pack's.

Sprites are named after vanilla's texture and the permutation, in vanilla's namespace (the source works that way):
minecraft:block/amethyst_cluster_esoterra_depths_sapphire. The permutations carry the mod's id, so no other mod's
sprite takes the same name.

python3 tools/amethyst_looks.py --sheet OUT.png CLIENT_JAR draws every look as the game will, lit and in the dark, from
vanilla's textures in the game's client jar, for review (the jar is only read, never copied).
"""
import io
import os
import sys
import zipfile

from PIL import Image, ImageDraw, ImageFont

MOD = "esoterra_depths"

# Vanilla 1.20.1's amethyst: every colour of its block, budding block, four crystal sizes and shard, darkest first.
KEY = ("#462B7D", "#54398A", "#593A96", "#5D3A9A", "#64479E", "#6F4FAB", "#7A5BB5", "#8D6ACC", "#A678F1", "#B38EF3",
       "#C890F0", "#CFA0F3", "#FECBE6", "#FFFDD5")
# The key colours that glow on a crystal: its lit facets, its edges and its glints.
GLOWING = range(9, 14)

# Sapphire in the three shades of the shade card (30 Nov 2026), one colour for each of KEY's. Light blue, never cyan.
SHADES = {
    # royal blue with pale blue glints: the card's recommended pick, built
    "deep": ("#101C5C", "#15246C", "#182978", "#1A2B7C", "#1F358E", "#2440A0", "#2A4DB4", "#3462D0", "#3D78EE", "#5B8FF2",
             "#6E9CF4", "#87AFF7", "#CFE1FF", "#F5F9FF"),
    # cornflower and light blue, white glints
    "light": ("#233F86", "#2A4A96", "#2F52A2", "#3154A6", "#3A62B6", "#426EC2", "#4E80D2", "#5F96E4", "#6CA8F6", "#87BAF8",
              "#97C4FA", "#A9D0FC", "#DDEBFF", "#FBFDFF"),
    # dark navy with violet in the shadows
    "midnight": ("#0E0B36", "#130F46", "#161250", "#171354", "#1C1A64", "#212174", "#262C8A", "#2E3CA6", "#3550CC", "#4A68D8",
                 "#5A70DE", "#7088E6", "#B8C6FF", "#EEF2FF"),
}
SAPPHIRE = SHADES["deep"]
# The Wasteland's amber shards, in the old shards' ambers (#83531D to #FFE0A0) with darker shadows and paler glints.
AMBER = ("#4A2A0C", "#5A340F", "#633A12", "#663C12", "#74461A", "#83531D", "#94591F", "#A36024", "#C47A2C", "#E0A55C",
         "#E8AE62", "#F5B964", "#FFD98F", "#FFF0C8")
# The Painted Caves' selenite (0.46.3): milky white, light blue only in the shadows, so that it stands out from the rock's
# cream and white layers as well as from the orange and red ones.
SELENITE = ("#5E7196", "#697CA2", "#7387AD", "#788CB2", "#8699BE", "#97AACC", "#A9BAD8", "#BDCCE4", "#D2DEEF", "#DEE7F4",
            "#E5EDF7", "#EEF3FA", "#F8FBFE", "#FFFFFF")
# 0.47.0, the element caves' crystals. Kunzite: spodumene turned lilac pink by manganese, white at its glints.
KUNZITE = ("#7A3A78", "#8E4789", "#964C8F", "#9B5093", "#A75B9E", "#B768AC", "#C678BA", "#D78CCB", "#E8A3DA", "#EFB3E2",
           "#F4C0E8", "#F8CEEE", "#FDE6F7", "#FFF9FD")
# Hiddenite: the same mineral turned pale green by chromium.
HIDDENITE = ("#23573D", "#2C6A48", "#30704B", "#33754E", "#3E8357", "#4B9161", "#5BA06C", "#70B47C", "#88C98F", "#9DD6A1",
             "#ADE0AE", "#BFEABD", "#DEF7D8", "#F8FFF2")
# Spodumene, the mineral both are: its common kind, white and a little grey, that a great crystal's foot is.
SPODUMENE = ("#6E6B6A", "#7D7A78", "#84817E", "#898683", "#95928E", "#A5A29D", "#B3B0AA", "#C6C3BD", "#D8D6D0", "#E0DED9",
             "#E7E5E0", "#EFEDE9", "#F8F7F4", "#FFFFFD")
# Ruby: corundum, as sapphire is, turned red by chromium, so it grows only where the chromium ore is.
RUBY = ("#4E0B1C", "#5F0E23", "#671027", "#6C112A", "#7C1531", "#8E1A3A", "#A32045", "#BE2A54", "#DA3A68", "#E95F85",
        "#EE759A", "#F48FAD", "#FFC6D6", "#FFF1F3")
PALETTES = {"sapphire": SAPPHIRE, "amber": AMBER, "selenite": SELENITE, "kunzite": KUNZITE, "hiddenite": HIDDENITE,
            "spodumene": SPODUMENE, "ruby": RUBY}


# 0.47.0: what the crystals give off in ultraviolet, with Esoterra: Core: that mod lays a picture beside a texture, named
# <texture>_uvglow, over it where its lamps or the Blacklight Caps shine, and <texture>_uvglow_lingers a while longer.
# Each: the light of a crystal's dark facets and of its bright ones, how strong the two are, and as much again for what
# lingers. Kunzite glows orange pink and goes on for minutes; hiddenite stays dark, its chromium swallows the light; ruby
# burns red by its own; selenite glows bluish white, its afterglow too.
UV = {
    "kunzite": (("#F6583A", "#FF9A70", 0.5, 1.0), ("#E04824", "#FF8850", 0.2, 0.6)),
    "spodumene": (("#EE5A3C", "#FF9670", 0.25, 0.6), None),
    "ruby": (("#D8101C", "#FF4A40", 0.55, 1.0), None),
    "selenite": (("#7FA8F4", "#E2EEFF", 0.35, 0.9), ("#6C9CEC", "#BCD6FF", 0.15, 0.5)),
}


CRYSTALS = ("block/small_amethyst_bud", "block/medium_amethyst_bud", "block/large_amethyst_bud", "block/amethyst_cluster")
# Which of vanilla's textures are drawn in which looks, and whether those looks have a glow overlay: the crystals glow
# (they give light), the blocks and the shard do not, as amethyst's do not. The amber shard is only ever the large bud's
# size, so only that one is drawn in amber; the Kunzite Halls' great crystals are built of the blocks.
LOOKS = [
    (CRYSTALS, ("sapphire", "selenite", "kunzite", "hiddenite", "ruby"), True),
    (("block/large_amethyst_bud",), ("amber",), True),
    (("block/amethyst_block",), ("sapphire", "kunzite", "hiddenite", "spodumene"), False),
    (("block/budding_amethyst", "item/amethyst_shard"), ("sapphire",), False),
]


def permutation(look, glow=False):
    return f"{MOD}_{look}" + ("_glow" if glow else "")


def uv_permutations(look):
    """Look's pictures for ultraviolet: the permutations' names and the palettes they are drawn in."""
    glow, lingers = UV.get(look, (None, None))
    return dict(([(f"{MOD}_{look}_uvglow", f"{look}_uvglow")] if glow else []) + ([(f"{MOD}_{look}_uvglow_lingers", f"{look}_uvglow_lingers")] if lingers else []))


def sprite(texture, look, glow=False):
    """The sprite the game makes of vanilla's texture (block/amethyst_cluster) in a look (sapphire), or its glow."""
    return f"minecraft:{texture}_{permutation(look, glow)}"


# Every sprite the atlas source makes, so gen_data can check a model asks for none that is not there.
SPRITES = {sprite(t, look, g) for ts, looks, glows in LOOKS for t in ts for look in looks for g in ((False, True) if glows else (False,))}


def _rgb(c):
    return tuple(int(c[k:k + 2], 16) for k in (1, 3, 5))


def palette(colours, glow=False):
    """A row of colours, KEY's order: what the game maps the key's colours to. A glow palette clears all but GLOWING."""
    assert len(colours) == len(KEY), colours
    img = Image.new("RGBA", (len(colours), 1))
    for i, c in enumerate(colours):
        img.putpixel((i, 0), _rgb(c) + (255 if not glow or i in GLOWING else 0,))
    return img


def uv_palette(dark, bright, low, high):
    """A row of light, KEY's order: how each of the key's colours glows."""
    lumas = [0.299 * r + 0.587 * g + 0.114 * b for r, g, b in map(_rgb, KEY)]
    img = Image.new("RGBA", (len(KEY), 1))
    for i, luma in enumerate(lumas):
        t = (luma - lumas[0]) / (lumas[-1] - lumas[0])
        c = tuple(round(a + (b - a) * t) for a, b in zip(_rgb(dark), _rgb(bright)))
        img.putpixel((i, 0), c + (round(255 * (low + (high - low) * t)),))
    return img


# textures/palette/<name>.png, written with the other textures (textures.PAINTERS). Not in an atlas: only read.
PAINTERS = {"palette/amethyst": lambda: palette(KEY)}
for _look, _colours in PALETTES.items():
    PAINTERS[f"palette/{_look}"] = (lambda c=_colours: palette(c))
    PAINTERS[f"palette/{_look}_glow"] = (lambda c=_colours: palette(c, glow=True))
for _look, _lights in UV.items():
    for _name, _light in zip((f"{_look}_uvglow", f"{_look}_uvglow_lingers"), _lights):
        if _light:
            PAINTERS[f"palette/{_name}"] = (lambda l=_light: uv_palette(*l))


def atlas(extra=()):
    """assets/minecraft/atlases/blocks.json: the game adds its sources to vanilla's blocks atlas; extra: other modules'
    sources for the same file (0.34.6: nether_gravel.SOURCE, vanilla's gravel recoloured)."""
    sources = []
    for textures, looks, glows in LOOKS:
        perms = {}
        for look in looks:
            perms[permutation(look)] = f"{MOD}:palette/{look}"
            if glows:
                perms[permutation(look, True)] = f"{MOD}:palette/{look}_glow"
            perms.update((name, f"{MOD}:palette/{row}") for name, row in uv_permutations(look).items())
        sources.append({"type": "paletted_permutations", "textures": [f"minecraft:{t}" for t in textures],
                        "palette_key": f"{MOD}:palette/amethyst", "permutations": perms})
    return {"sources": sources + list(extra)}


def write_all(res, write, extra=()):
    write(os.path.join(res, "assets", "minecraft", "atlases", "blocks.json"), atlas(extra))


# ------------------------------------------------------------------------------------------------ review sheet
def recolour(img, colours, glow=False):
    """What the game makes of a vanilla texture: each key colour's pixels in the palette's colour (clear in a glow
    palette's cleared colours), anything else as it was."""
    pal = palette(colours, glow).load()
    to = {_rgb(k): pal[i, 0] for i, k in enumerate(KEY)}
    out = img.convert("RGBA")
    px = out.load()
    for y in range(out.size[1]):
        for x in range(out.size[0]):
            r, g, b, a = px[x, y]
            if a and (r, g, b) in to:
                c = to[(r, g, b)]
                px[x, y] = c[:3] + (a * c[3] // 255,)
    return out


def in_the_dark(img, colours):
    """A crystal in a dark cave: itself at a fifth of its brightness, its glow at full over it."""
    base = recolour(img, colours)
    px = base.load()
    for y in range(base.size[1]):
        for x in range(base.size[0]):
            r, g, b, a = px[x, y]
            px[x, y] = (r // 5, g // 5, b // 5, a)
    base.alpha_composite(recolour(img, colours, glow=True))
    return base


def sheet(out_path, client_jar):
    with zipfile.ZipFile(client_jar) as z:
        def vanilla(t):
            return Image.open(io.BytesIO(z.read(f"assets/minecraft/textures/{t}.png"))).convert("RGBA").crop((0, 0, 16, 16))
        rows = [(f"{look}: {t.split('/')[1]}", t, look, glows) for ts, looks, glows in LOOKS for look in looks for t in ts]
        scale, pad = 8, 16
        tile = 16 * scale
        font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 14)
        cols = 4
        cell_w, cell_h = 2 * tile + 3 * pad, tile + 2 * pad + 18
        img = Image.new("RGB", (cols * cell_w + pad, ((len(rows) + cols - 1) // cols) * cell_h + pad), (30, 31, 36))
        d = ImageDraw.Draw(img)
        for i, (label, t, look, glows) in enumerate(rows):
            x, y = pad + (i % cols) * cell_w, pad + (i // cols) * cell_h
            v = vanilla(t)
            lit = Image.new("RGBA", (16, 16), (52, 52, 58, 255))
            lit.alpha_composite(recolour(v, PALETTES[look]))
            img.paste(lit.resize((tile, tile), Image.NEAREST), (x, y))
            if glows:
                dark = Image.new("RGBA", (16, 16), (8, 8, 10, 255))
                dark.alpha_composite(in_the_dark(v, PALETTES[look]))
                img.paste(dark.resize((tile, tile), Image.NEAREST), (x + tile + pad, y))
            d.text((x, y + tile + 4), label, font=font, fill=(235, 235, 235))
        img.save(out_path)
        print(out_path, img.size)


if __name__ == "__main__":
    if len(sys.argv) == 4 and sys.argv[1] == "--sheet":
        sheet(sys.argv[2], sys.argv[3])
    else:
        sys.exit("usage: python3 tools/amethyst_looks.py --sheet OUT.png CLIENT_JAR")
