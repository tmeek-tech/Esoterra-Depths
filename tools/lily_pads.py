"""Lily pads (0.39.2, Taran 16 Dec 2026: "Can you make lilly pads pretty? Make them only a little darker than dripleaf.
Give them a natural look. Have some small ones, some big ones, and some with flowers on them.").

Vanilla's lily pad keeps its block, item and every place the world puts it, and gets new looks: a blockstate in the
mod's built-in resource pack (LOOKS_PACK, over vanilla) picks one of four by the pad's spot (two whole pads, a pair of small pads, a pad with a
white water lily on it), each turned four ways. The textures are drawn here instead of vanilla's grey one that the
game tints, so the colours are exactly these: a little darker than the big dripleaf's top (vanilla's #98C440 to
#42552D) and a touch greener. The big lily pad (esoterra_depths:big_lily_pad, BigLilyPadBlock) is one round pad over
two by two blocks of water, its 32 by 32 drawing cut into four tiles.

Drawn as other plants are since 0.31.3: clean outlines, lit from the upper left, no random flecks. A pad is a disc with
a notch to its heart: a one pixel rim (light on the lit side, dark on the far one), a dome of three tones, and veins
running out from the heart in the lightest green. Undersides are the same pad a few steps darker.
"""
import math
import os
from PIL import Image

MOD = "esoterra_depths"
# The built-in resource pack (under src/main/resources) that holds the mod's changes to vanilla's own assets.
LOOKS_PACK = "resourcepacks/looks"

# Pad greens, dark to light. The big dripleaf's top runs #42552D to #98C440 (mean #708E34); a pad's mean is about 8%
# darker and leans a little more green.
PAD = ["#384E25", "#445E2A", "#516F2E", "#618533", "#719838", "#82AD3F", "#91BE46"]
# Undersides (card: darker green).
UNDER = ["#2A3B1C", "#304420", "#374E23", "#3F5927", "#47632A", "#506E2E", "#58782F"]
# The water lily (card: white with a pale lime heart): petals white to a cool grey-green in shade, the heart lime.
FLOWER = {"W": "#F4F7F2", "w": "#E1E8E0", "s": "#C3CFC4", "d": "#9FB0A3", "Y": "#D9E890", "y": "#B5CC64", "g": "#7E9A45",
          "k": "#5A7B2F"}


def _hex(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def pad(size, cx, cy, rx, ry, notch, gap=0.32, bite=None, veins=7):
    """A pad on a size by size tile as a grid of tone indices (None off the pad).

    The disc (rx, ry) is centred on (cx, cy); its notch points at angle notch (radians, 0 = east, counter-clockwise
    with y up) and opens gap radians each side at the rim. bite: (x, y, r) of a nibble taken out of the edge."""
    on = [[False] * size for _ in range(size)]
    for y in range(size):
        for x in range(size):
            dx, dy = (x + 0.5 - cx) / rx, (cy - (y + 0.5)) / ry
            d = math.hypot(dx, dy)
            if d > 1.0:
                continue
            a = math.atan2(dy, dx)
            off = abs((a - notch + math.pi) % (2 * math.pi) - math.pi)
            # the notch narrows to nothing at the heart
            if d > 0.12 and off < gap * min(1.0, d * 1.15):
                continue
            if bite and math.hypot(x + 0.5 - bite[0], y + 0.5 - bite[1]) < bite[2]:
                continue
            on[y][x] = True
    vein_angles = [notch + gap + 0.25 + k * (2 * math.pi - 2 * gap - 0.5) / (veins - 1) for k in range(veins)]
    tone = [[None] * size for _ in range(size)]
    for y in range(size):
        for x in range(size):
            if not on[y][x]:
                continue
            edge = [(x + ex, y + ey) for ex, ey in ((1, 0), (-1, 0), (0, 1), (0, -1))
                    if not (0 <= x + ex < size and 0 <= y + ey < size and on[y + ey][x + ex])]
            if edge:
                # the rim faces away from the pad: lit where it faces the upper left
                nx = sum(-ex + x for ex, _ in edge)
                ny = sum(-ey + y for _, ey in edge)
                lit = (nx + ny) > 0  # an open side to the left or above
                tone[y][x] = 5 if lit else 1
                continue
            # the dome: lighter toward the upper left of the pad
            u, v = (x + 0.5 - cx) / rx, (y + 0.5 - cy) / ry
            light = -(u + v) * 0.45 - (u * u + v * v) * 0.75
            tone[y][x] = 4 if light > 0.12 else 3 if light > -0.5 else 2
    # veins: straight runs out from the heart, stopping a pixel inside the rim
    seen = set()
    for a in vein_angles:
        for step in range(2, 4 * size):
            t = step / (4.0 * size) * 1.0
            px = cx + math.cos(a) * rx * t * 1.0
            py = cy - math.sin(a) * ry * t
            x, y = int(px), int(py)
            if not (0 <= x < size and 0 <= y < size) or tone[y][x] is None:
                break
            far = math.hypot((px - cx) / rx, (py - cy) / ry)
            if far > 0.84:
                break
            if (x, y) in seen:
                continue
            seen.add((x, y))
            if tone[y][x] in (1, 5):
                if far < 0.3:
                    continue  # the notch's own rim near the heart
                break
            tone[y][x] = tone[y][x] + 1
    hx, hy = int(cx), int(cy)
    if 0 <= hx < size and 0 <= hy < size and tone[hy][hx] is not None:
        tone[hy][hx] = 1  # the heart, where the stem meets the pad
    return tone


def merge(*grids):
    out = [row[:] for row in grids[0]]
    for g in grids[1:]:
        for y, row in enumerate(g):
            for x, t in enumerate(row):
                if t is not None:
                    out[y][x] = t
    return out


def image(tones, ramp):
    size = len(tones)
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(tones):
        for x, t in enumerate(row):
            if t is not None:
                px[x, y] = _hex(ramp[t])
    return img


def grid(rows, palette):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    assert len(rows) == 16
    for y, row in enumerate(rows):
        assert len(row) == 16, (y, row)
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = _hex(palette[ch])
    return img


# ------------------------------------------------------------------------------------------------ the pads

def looks():
    """Tone grids of every pad drawing: name -> tones."""
    return {
        # a whole pad, its notch to the lower right
        "lily_pad": pad(16, 8.0, 8.0, 7.3, 7.0, math.radians(-50)),
        # a rounder one, notch to the upper right, a nibble out of its far edge
        "lily_pad_2": pad(16, 8.1, 7.9, 7.0, 7.3, math.radians(35), gap=0.28, bite=(3.2, 14.4, 1.6), veins=6),
        # two young pads
        "lily_pad_small": merge(pad(16, 5.6, 5.8, 4.4, 4.2, math.radians(-30), gap=0.36, veins=5),
                                pad(16, 11.6, 11.4, 3.3, 3.2, math.radians(120), gap=0.4, veins=4)),
        # the flowering pad (the flower is its own model part), notch toward the lower left
        "lily_pad_flowering": pad(16, 8.0, 8.0, 7.2, 7.2, math.radians(-140), gap=0.3),
        # the big pad over two by two blocks
        "big_lily_pad": pad(32, 16.0, 16.0, 15.2, 14.8, math.radians(-40), gap=0.26, bite=(29.0, 6.5, 2.2), veins=11),
    }


# The water lily (card: white with a pale lime heart), an upright cup of pointed petals round a lime heart (17 Dec
# 2026, Taran: "Can you remove the texture named lily_flower_top?": the flat ring of open petals laid on the pad went).
# The cup's side (a ring of pointed petal tips over a shaded foot) is drawn in the top left 7 by 4 of its tile, and the
# heart seen from above at x 8 to 9, y 0 to 1 of the same tile.
FLOWER_SIDE = [
    "W..W..W",
    "WwWwWsW",
    "wWwWwsw",
    "swswsds",
]
HEART = ["Yy", "yg"]


def flower_textures():
    side = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    spx = side.load()
    for y, row in enumerate(FLOWER_SIDE):
        for x, ch in enumerate(row):
            if ch != ".":
                spx[x, y] = _hex(FLOWER[ch])
    for y, row in enumerate(HEART):
        for x, ch in enumerate(row):
            spx[8 + x, y] = _hex(FLOWER[ch])
    return {"lily_flower_side": side}


# The roots hanging from a pad's heart into the water under it (17 Dec 2026, Taran: "Can you give them roots that hang
# down into the water under them?"; Taran's card pick: dark brown): fine dark brown strands, a little lighter toward
# their tips. A long bunch (the top left 8 by 11) under a whole pad and a short one (x 8 to 13,
# y 0 to 6) under a small pad, each seen on two crossed planes.
ROOT = {"K": "#33271D", "k": "#463427", "m": "#5B4532", "p": "#765D45", "P": "#8E7458"}
ROOTS_LONG = [
    "KKKKKKKK",
    ".K.Kk.K.",
    ".K.k.kK.",
    "K..k.k.k",
    "K..m.k.k",
    ".k.m..km",
    ".k.p..m.",
    ".m....m.",
    "..m...p.",
    "..p.....",
    "..P.....",
]
ROOTS_SHORT = [
    "KKKKKK",
    ".K.kK.",
    ".k.k.k",
    "k..m.m",
    "m..p.p",
    "p..P..",
    "P.....",
]


def roots_texture():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for ox, rows in ((0, ROOTS_LONG), (8, ROOTS_SHORT)):
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch != ".":
                    px[ox + x, y] = _hex(ROOT[ch])
    return img


def textures():
    """name -> image, every lily pad texture (block/<name>.png)."""
    out = {"lily_roots": roots_texture()}
    for name, tones in looks().items():
        out[name] = image(tones, PAD)
        out[name + "_under"] = image(tones, UNDER)
    out.update(flower_textures())
    big, under = out.pop("big_lily_pad"), out.pop("big_lily_pad_under")
    for i, part in enumerate(PARTS):
        x, z = PART_OFFSET[part]
        out[f"big_lily_pad_{part}"] = big.crop((x * 16, z * 16, x * 16 + 16, z * 16 + 16))
        out[f"big_lily_pad_{part}_under"] = under.crop((x * 16, z * 16, x * 16 + 16, z * 16 + 16))
    return out


# The big pad's four quarters, by their place in the drawing (x east, z south). Must match BigLilyPadBlock.Part.
PARTS = ["north_west", "north_east", "south_west", "south_east"]
PART_OFFSET = {"north_west": (0, 0), "north_east": (1, 0), "south_west": (0, 1), "south_east": (1, 1)}


# ------------------------------------------------------------------------------------------------ models and data

# How often each look of vanilla's lily pad comes up, out of their sum (cards: about 1 in 6 flowers).
WEIGHTS = {"lily_pad": 2, "lily_pad_2": 2, "lily_pad_small": 1, "lily_pad_flowering": 1}
# (the blockstate's facing, the quarter turns clockwise seen from above) of the big pad
TURNS = {"north": 0, "east": 1, "south": 2, "west": 3}


def _ref(name):
    return f"{MOD}:block/{name}"


def _pad_element(top="#top", under="#under"):
    # tinted since 0.43.3, only to dim it on dark water (client.ClientSetup.blockColours): drawn as it is on any other
    return {"from": [0, 0.25, 0], "to": [16, 0.25, 16], "faces": {
        "down": {"uv": [0, 16, 16, 0], "texture": under, "tintindex": 0},
        "up": {"uv": [0, 0, 16, 16], "texture": top, "tintindex": 0}}}


# Where each pad's roots hang from (its heart, x and z on the block, as on its drawing) and whether they are the short
# bunch. The big pad's quarters have theirs a few pixels in from the corner where the four meet.
ROOTS_AT = {"lily_pad": [(8, 8, False)], "lily_pad_2": [(8, 8, False)], "lily_pad_flowering": [(8, 8, False)],
            "lily_pad_small": [(5.5, 6, True), (11.5, 11.5, True)],
            "big_lily_pad_north_west": [(13, 13, False)], "big_lily_pad_north_east": [(3, 13, False)],
            "big_lily_pad_south_west": [(13, 3, False)], "big_lily_pad_south_east": [(3, 3, False)]}


def _roots(x, z, short):
    """Two crossed planes of roots under the pad at (x, z), hanging into the water block below (seen from both
    sides)."""
    w, h, uv = (6, 7, [8, 0, 14, 7]) if short else (8, 11, [0, 0, 8, 11])
    out = []
    for angle in (45, -45):
        out.append({"from": [x - w / 2, 0.25 - h, z], "to": [x + w / 2, 0.25, z], "shade": False,
                    "rotation": {"origin": [x, 0, z], "axis": "y", "angle": angle},
                    "faces": {"north": {"uv": uv, "texture": "#roots"}, "south": {"uv": uv, "texture": "#roots"}}})
    return out


def pad_model(tex):
    elements = [_pad_element()]
    for x, z, short in ROOTS_AT[tex]:
        elements += _roots(x, z, short)
    return {"ambientocclusion": False, "render_type": "minecraft:cutout",
            "textures": {"particle": _ref(tex), "top": _ref(tex), "under": _ref(tex + "_under"), "roots": _ref("lily_roots")},
            "elements": elements}


def flowering_model(tex):
    """The pad with a water lily: an upright cup of petals (two crossed planes, seen from both sides) and the heart
    inside it."""
    m = pad_model(tex)
    m["textures"].update({"cup": _ref("lily_flower_side")})
    for angle in (45, -45):
        m["elements"].append({"from": [4.5, 0.6, 8], "to": [11.5, 4.6, 8],
                              "rotation": {"origin": [8, 0.6, 8], "axis": "y", "angle": angle},
                              "faces": {"north": {"uv": [0, 0, 7, 4], "texture": "#cup"},
                                        "south": {"uv": [0, 0, 7, 4], "texture": "#cup"}}})
    m["elements"].append({"from": [7, 1.6, 7], "to": [9, 1.6, 9], "faces": {
        "up": {"uv": [8, 0, 10, 2], "texture": "#cup"}}})
    return m


def _turn_back(part, turns):
    """The quarter of the drawing that a pad turned clockwise by turns quarter turns shows at part's place."""
    x, z = PART_OFFSET[part]
    for _ in range(turns):
        x, z = z, 1 - x  # one turn counter-clockwise
    return next(p for p, o in PART_OFFSET.items() if o == (x, z))


def write_all(res, write, save_texture):
    """Writes the lily pads' textures (save_texture(name, image)), vanilla's lily pad's blockstate and item model and
    the big lily pad's blockstate, models, item and loot under res; returns the English names."""
    for name, img in textures().items():
        save_texture(name, img)
    save_texture("big_lily_pad_item", image(pad(16, 8.0, 8.0, 7.6, 7.4, math.radians(-40), gap=0.26, bite=(14.5, 3.2, 1.1)), PAD))
    assets = os.path.join(res, "assets", MOD)
    models = os.path.join(assets, "models", "block")
    entries = []
    for look, weight in WEIGHTS.items():
        write(os.path.join(models, look + ".json"), flowering_model(look) if look == "lily_pad_flowering" else pad_model(look))
        for turn in (0, 90, 180, 270):
            e = {"model": _ref(look), "weight": weight}
            if turn:
                e["y"] = turn
            entries.append(e)
    # Vanilla's own files: in a built-in resource pack the mod puts over vanilla (client.ClientSetup.packs). In Taran's
    # pack the mod's own resources sit under vanilla's, so a copy in the jar's assets/minecraft never showed (0.39.2:
    # grey vanilla lily pads, as the game no longer tinted them).
    pack = os.path.join(res, LOOKS_PACK)
    write(os.path.join(pack, "pack.mcmeta"), {"pack": {"pack_format": 15, "description": "Esoterra: Depths looks for vanilla blocks"}})
    mc = os.path.join(pack, "assets", "minecraft")
    write(os.path.join(mc, "blockstates", "lily_pad.json"), {"variants": {"": entries}})
    write(os.path.join(mc, "models", "item", "lily_pad.json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": _ref("lily_pad")}})
    variants = {}
    for part in PARTS:
        write(os.path.join(models, f"big_lily_pad_{part}.json"), pad_model(f"big_lily_pad_{part}"))
    for facing, turns in TURNS.items():
        for part in PARTS:
            v = {"model": _ref(f"big_lily_pad_{_turn_back(part, turns)}")}
            if turns:
                v["y"] = 90 * turns
            variants[f"facing={facing},part={part}"] = v
    write(os.path.join(assets, "blockstates", "big_lily_pad.json"), {"variants": variants})
    write(os.path.join(assets, "models", "item", "big_lily_pad.json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": _ref("big_lily_pad_item")}})
    write(os.path.join(res, "data", MOD, "loot_tables", "blocks", "big_lily_pad.json"), {
        "type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0,
                                              "entries": [{"type": "minecraft:item", "name": f"{MOD}:big_lily_pad"}],
                                              # only the north west quarter drops the pad: the rest go when it
                                              # goes (BigLilyPadBlock), each as if broken, and would drop four
                                              "conditions": [{"condition": "minecraft:survives_explosion"},
                                                             {"condition": "minecraft:block_state_property",
                                                              "block": f"{MOD}:big_lily_pad",
                                                              "properties": {"part": "north_west"}}]}]})
    return {f"block.{MOD}.big_lily_pad": "Big Lily Pad"}


def sheet(path, scale=10):
    tex = textures()
    names = ["lily_pad", "lily_pad_2", "lily_pad_small", "lily_pad_flowering", "lily_flower_side"]
    big = Image.new("RGBA", (32, 32))
    for part in PARTS:
        x, z = PART_OFFSET[part]
        big.paste(tex[f"big_lily_pad_{part}"], (x * 16, z * 16))
    pad_px = 16 * scale + 8
    im = Image.new("RGBA", (pad_px * len(names) + 32 * scale + 8, 32 * scale + 8), (38, 62, 74, 255))
    for i, n in enumerate(names):
        t = tex[n].resize((16 * scale, 16 * scale), Image.NEAREST)
        im.paste(t, (i * pad_px + 4, 4), t)
    t = big.resize((32 * scale, 32 * scale), Image.NEAREST)
    im.paste(t, (len(names) * pad_px + 4, 4), t)
    im.save(path)


if __name__ == "__main__":
    import sys
    sheet(sys.argv[1] if len(sys.argv) > 1 else "/tmp/lily_sheet.png")
