#!/usr/bin/env python3
"""The surface ruins (0.38.7): the data of the pockets of a fallen civilization (world.terrain.SurfaceRuins), since
0.39.1 the towns of ruin sites joined by old roads (world.terrain.RuinTowns), and the ruin sites the undead keep to.

Taran, 2026-12-09: "Can you add a bunch of atmospheric ruins that generate on the surface? They should generate
relatively close to each other so that it feels like pockets of a fallen ancient civilization. Most ruins should be
subtle or hard to notice and few should have any loot."

Writes the structure and its structure set (a site of linked towns in every 64 chunks square, kept 8 chunks from
villages), the structure tag of the ruin sites, the biomes the ruins stand in, the chests' loot (modest scraps, the
cards' first option), and the glyph stones: a dressed stone with a worn glyph cut into its face, in each of the ruins'
three stones (stone bricks' greys, sandstone's, red sandstone's), four glyphs each, picked by the block's position.
The glyphs are shapes of their own, not letters, and a tablet's face is painted here from its stone's few shades
(vanilla's colours, listed below), so no vanilla picture is copied; its top and bottom are vanilla's own textures,
named by the models. No glow, nothing like a rune stone's small carving: a glyph fills the face.

Called by gen_data.main.

python3 tools/surface_ruins.py --sheet OUT.png CLIENT_JAR draws every glyph stone close up and set in a wall of its stone
(the walls need vanilla's textures, from the game's client jar, only read).
"""
import io
import os
import random
import sys
import zipfile

from PIL import Image

MOD = "esoterra_depths"

# ============================================================================================== the structure
STRUCTURE = "ruin_pocket"
# The biomes the ruins stand in (the biomes card's first option): most land, styled to the biome by the game (worn stone
# bricks, sandstone in the deserts, red sandstone in the badlands); not the seas, rivers and beaches, the mushroom
# fields or the high peaks. The planner keeps every ruin of a pocket to these too, and off water.
BIOMES = ["#minecraft:is_forest", "#minecraft:is_taiga", "#minecraft:is_jungle", "#minecraft:is_savanna", "#minecraft:is_badlands",
          "minecraft:plains", "minecraft:sunflower_plains", "minecraft:snowy_plains", "minecraft:meadow", "minecraft:cherry_grove",
          "minecraft:grove", "minecraft:desert", "minecraft:swamp", "minecraft:windswept_hills", "minecraft:windswept_gravelly_hills",
          "minecraft:windswept_forest", "minecraft:windswept_savanna", "minecraft:dark_forest",
          {"id": "#forge:is_plains", "required": False}]
# Since 0.39.1 (Taran, 2026-12-16: "Can you make ruin sites wider ... Lay them out so that it's more like connected towns
# rather than one big city") a start is one town of a ruin site, placed by the mod's own placement (RuinTownsPlacement,
# world.terrain.RuinTowns): a site of three or four towns joined by old roads in every cell of 64 chunks square (1,024
# blocks, the spacing card's first option), its towns kept 8 chunks inside the cell and out of the 8 chunks round a
# village's start. The separation means nothing to the towns (a parent's field).
SPACING, SEPARATION, SALT = 64, 16, 1783920451

# The structures that count as ruin sites, where the undead come out at night (0.39.1, creature.groups.RuinSites):
# the towns, and the vanilla ruins card's first option, trail and ocean ruins, ruined portals, desert and jungle temples
# (Taran: "Consider vanilla ruin structures as part of them, except for strongholds and abandoned mineshafts"). Not the
# pack's ruined villages (Esoterra: Core), Taran, 2026-12-16: "I actually think village ruins shouldn't be considered part
# of ruin sites".
RUIN_SITES = [f"{MOD}:{STRUCTURE}", "minecraft:trail_ruins", "#minecraft:ocean_ruin", "#minecraft:ruined_portal",
              "minecraft:desert_pyramid", "minecraft:jungle_pyramid"]


def structure():
    return {"type": f"{MOD}:{STRUCTURE}", "biomes": f"#{MOD}:has_structure/{STRUCTURE}", "step": "surface_structures",
            "terrain_adaptation": "none", "spawn_overrides": {}}


def structure_set():
    return {"structures": [{"structure": f"{MOD}:{STRUCTURE}", "weight": 1}],
            "placement": {"type": f"{MOD}:ruin_towns", "spacing": SPACING, "separation": SEPARATION, "salt": SALT,
                          "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 8}}}


# ============================================================================================== the loot
def _item(name, weight, lo=1, hi=1, damage=None):
    e = {"type": "minecraft:item", "name": name, "weight": weight}
    f = []
    if lo != hi or lo != 1:
        f.append({"function": "minecraft:set_count", "count": lo if lo == hi else {"type": "minecraft:uniform", "min": lo, "max": hi}})
    if damage:
        f.append({"function": "minecraft:set_damage", "damage": {"type": "minecraft:uniform", "min": damage[0], "max": damage[1]}})
    if f:
        e["functions"] = f
    return e


def loot():
    """The ruins' chests (the loot card's first option, modest scraps): what was left behind, a few things worth a little.
    Bones, nuggets, a worn tool, a little food, string, flint, candles, paper, now and then a plain book or an emerald."""
    scraps = [
        _item("minecraft:bone", 12, 1, 3), _item("minecraft:iron_nugget", 12, 2, 7), _item("minecraft:gold_nugget", 9, 2, 6),
        _item("minecraft:bread", 7, 1, 2), _item("minecraft:wheat", 6, 2, 5), _item("minecraft:potato", 5, 1, 3),
        _item("minecraft:string", 6, 1, 3), _item("minecraft:flint", 6, 1, 2), _item("minecraft:candle", 5, 1, 2),
        _item("minecraft:paper", 5, 1, 3), _item("minecraft:leather", 4, 1, 2), _item("minecraft:clay_ball", 4, 2, 4),
        # a worn tool: well used, not broken
        _item("minecraft:stone_pickaxe", 3, damage=(0.15, 0.5)), _item("minecraft:stone_axe", 3, damage=(0.15, 0.5)),
        _item("minecraft:stone_shovel", 3, damage=(0.15, 0.5)), _item("minecraft:iron_shovel", 1, damage=(0.2, 0.6)),
        _item("minecraft:shears", 1, damage=(0.2, 0.6)),
        # the rare finds: a plain book, an emerald
        _item("minecraft:book", 2), _item("minecraft:emerald", 2),
    ]
    return {"type": "minecraft:chest", "random_sequence": f"{MOD}:chests/surface_ruin",
            "pools": [{"rolls": {"type": "minecraft:uniform", "min": 2, "max": 4}, "bonus_rolls": 0, "entries": scraps}]}


# ============================================================================================== the glyph stones
# stone -> (block id, English name, its vanilla end texture, its shades darkest first: the colours vanilla's own texture
# is made of)
GLYPH_STONES = {
    "stone": ("glyph_stone", "Glyph Stone", "minecraft:block/stone_bricks",
              ["#5A595A", "#636363", "#6A6D6A", "#787678", "#7F7F7F", "#8B898B", "#9C999C"]),
    "sandstone": ("glyph_sandstone", "Glyph Sandstone", "minecraft:block/sandstone_top",
                  ["#C6AE71", "#D1BA8A", "#D5C496", "#DAD2A3", "#E3DBB0", "#E7E4BB", "#EDEBCB"]),
    "red_sandstone": ("glyph_red_sandstone", "Glyph Red Sandstone", "minecraft:block/red_sandstone_top",
                      ["#9F4E0B", "#AC5712", "#B2601F", "#C06822", "#CB6E24", "#D2752B", "#D97B30"]),
}
GLYPHS_IDS = [v[0] for v in GLYPH_STONES.values()]

# The glyphs, '#' cut into the face. Shapes of their own: a ring round a heart, a stem rooted above and below, a peak
# over the ground and a layer under it with the deep heart below them, a spiral turning in.
GLYPHS = {
    "ring": ["..####..",
             ".#....#.",
             "#......#",
             "#..##..#",
             "#..##..#",
             "#......#",
             ".#....#.",
             "..####.."],
    "roots": ["#..#..#",
              ".#.#.#.",
              "..###..",
              "...#...",
              "...#...",
              "..###..",
              ".#.#.#.",
              "#..#..#"],
    "depths": ["...##...",
               "..#..#..",
               ".#....#.",
               "########",
               "........",
               ".######.",
               "........",
               "...##..."],
    "spiral": ["#######",
               "......#",
               ".####.#",
               ".#..#.#",
               ".#.##.#",
               ".#....#",
               ".######"],
}
LOOKS = list(GLYPHS)


def _rgb(h):
    return tuple(int(h[k:k + 2], 16) for k in (1, 3, 5))


def tablet(shades, glyph, seed):
    """One face: a dressed block, its frame lit from the top left, a sunk panel with the glyph cut into it; worn: chips
    off the frame, a hairline crack, grooves part filled with grit."""
    r = random.Random(seed)
    g = [[3 if r.random() < 0.55 else 4 for _ in range(16)] for _ in range(16)]
    for y in range(16):
        for x in range(16):
            if r.random() < 0.08:
                g[y][x] = 2
    # the frame: its outer edge lit on the top and left, dark on the bottom and right; a ring inside it the same, softer
    for i in range(16):
        for (x, y, v) in ((i, 0, 5), (0, i, 5), (i, 15, 1), (15, i, 1)):
            g[y][x] = v + (r.choice((-1, 0, 0, 1)) if v == 5 else r.choice((-1, 0, 0)))
        if 0 < i < 15:
            for (x, y, v) in ((i, 1, 4), (1, i, 4), (i, 14, 2), (14, i, 2)):
                g[y][x] = v
    g[15][0] = g[0][15] = 3
    # the sunk panel: in shadow along its top and left inner edges, lit along its bottom and right
    for i in range(3, 13):
        g[3][i] = 1 if r.random() < 0.7 else 2
        g[i][3] = 1 if r.random() < 0.7 else 2
        g[12][i] = 5
        g[i][12] = 5
    for y in range(4, 12):
        for x in range(4, 12):
            g[y][x] = 3 if r.random() < 0.7 else (2 if r.random() < 0.5 else 4)
    # the glyph, centred in the panel
    rows = GLYPHS[glyph]
    h, w = len(rows), len(rows[0])
    oy, ox = 4 + (8 - h) // 2, 4 + (8 - w) // 2
    cut = {(ox + x, oy + y) for y in range(h) for x in range(w) if rows[y][x] == "#"}
    for (x, y) in cut:
        g[y][x] = 0 if r.random() < 0.75 else 1
    for (x, y) in cut:
        lx, ly = x + 1, y + 1
        if (lx, ly) not in cut and 4 <= lx <= 12 and 4 <= ly <= 12 and r.random() < 0.8:
            g[ly][lx] = 5 if r.random() < 0.6 else 6
    # worn: grit in the grooves, chips off the frame, a hairline crack running in from one edge
    for (x, y) in cut:
        if r.random() < 0.14:
            g[y][x] = 2
    for _ in range(r.randint(3, 5)):
        x, y = r.choice([(r.randint(0, 15), r.choice((0, 1, 14, 15))), (r.choice((0, 1, 14, 15)), r.randint(0, 15))])
        g[y][x] = 2 if g[y][x] >= 4 else 3
    x, y = r.choice([(r.randint(5, 10), 0), (15, r.randint(5, 10)), (r.randint(5, 10), 15)])
    for _ in range(r.randint(4, 7)):
        if (x, y) not in cut and 0 <= x < 16 and 0 <= y < 16:
            g[y][x] = 1
        x += r.choice((-1, 0, 1))
        y += 1 if y < 8 else -1
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), _rgb(shades[max(0, min(6, g[y][x]))]) + (255,))
    return img


def textures():
    """Every glyph stone's faces: stone -> [one per glyph]."""
    out = {}
    for k, (bid, _, _, shades) in GLYPH_STONES.items():
        out[k] = [tablet(shades, glyph, _seed(bid, glyph)) for glyph in LOOKS]
    return out


def _seed(bid, glyph):
    s = 0
    for ch in bid + "/" + glyph:
        s = (s * 131 + ord(ch)) & 0xffffffff
    return s


def write_all(res, write, tag):
    """Writes the structure, its structure set and biome tag, the chests' loot, and the glyph stones' textures, models,
    blockstates, items and loot tables under res (src/main/resources); returns the English names."""
    assets = os.path.join(res, "assets", MOD)
    data = os.path.join(res, "data", MOD)
    write(os.path.join(data, "worldgen", "structure", STRUCTURE + ".json"), structure())
    write(os.path.join(data, "worldgen", "structure_set", STRUCTURE + "s.json"), structure_set())
    tag(MOD, "worldgen/biome", "has_structure/" + STRUCTURE, BIOMES)
    tag(MOD, "worldgen/structure", "ruin_sites", RUIN_SITES)
    write(os.path.join(data, "loot_tables", "chests", "surface_ruin.json"), loot())
    names = {}
    tex = textures()
    for k, (bid, name, end, _) in GLYPH_STONES.items():
        for i, glyph in enumerate(LOOKS):
            path = os.path.join(assets, "textures", "block", "glyph", f"{bid}_{glyph}.png")
            os.makedirs(os.path.dirname(path), exist_ok=True)
            tex[k][i].save(path)
            write(os.path.join(assets, "models", "block", "glyph", f"{bid}_{glyph}.json"), {
                "parent": "minecraft:block/cube_column", "textures": {"side": f"{MOD}:block/glyph/{bid}_{glyph}", "end": end}})
        write(os.path.join(assets, "blockstates", bid + ".json"),
              {"variants": {"": [{"model": f"{MOD}:block/glyph/{bid}_{glyph}"} for glyph in LOOKS]}})
        write(os.path.join(assets, "models", "item", bid + ".json"), {"parent": f"{MOD}:block/glyph/{bid}_{LOOKS[0]}"})
        write(os.path.join(data, "loot_tables", "blocks", bid + ".json"), {
            "type": "minecraft:block", "random_sequence": f"{MOD}:blocks/{bid}",
            "pools": [{"rolls": 1, "bonus_rolls": 0, "conditions": [{"condition": "minecraft:survives_explosion"}],
                       "entries": [{"type": "minecraft:item", "name": f"{MOD}:{bid}"}]}]})
        names[f"block.{MOD}.{bid}"] = name
    return names


def vanilla_textures():
    """Every vanilla texture the models name (for the checks)."""
    return {end for (_, _, end, _) in GLYPH_STONES.values()}


# ============================================================================================== review sheet
def sheet(out, jar):
    """Each glyph stone close up, then set in a wall of its stone (vanilla's textures, read from the client jar)."""
    z = zipfile.ZipFile(jar)

    def van(name):
        return Image.open(io.BytesIO(z.read(f"assets/minecraft/textures/block/{name}.png"))).convert("RGBA")

    walls = {"stone": ["stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks"], "sandstone": ["cut_sandstone", "sandstone"],
             "red_sandstone": ["cut_red_sandstone", "red_sandstone"]}
    tex = textures()
    S = 8
    tile = 16 * S
    pad = 12
    W = pad + len(LOOKS) * (tile + pad) + 5 * 16 * 4 + pad
    H = pad + len(GLYPH_STONES) * (tile + pad)
    im = Image.new("RGBA", (W, H), (44, 46, 52, 255))
    rnd = random.Random(3)
    for row, k in enumerate(GLYPH_STONES):
        y = pad + row * (tile + pad)
        for i in range(len(LOOKS)):
            im.paste(tex[k][i].resize((tile, tile), Image.NEAREST), (pad + i * (tile + pad), y))
        # a wall five wide and two high at half scale, the glyph stones in its middle
        x0 = pad + len(LOOKS) * (tile + pad)
        s2 = 4
        for wy in range(2):
            for wx in range(5):
                t = van(rnd.choice(walls[k]))
                if wy == 0 and wx in (1, 3):
                    t = tex[k][(wx // 2 + row) % len(LOOKS)]
                im.paste(t.resize((16 * s2, 16 * s2), Image.NEAREST), (x0 + wx * 16 * s2, y + wy * 16 * s2))
    im.save(out)


if __name__ == "__main__":
    if len(sys.argv) >= 4 and sys.argv[1] == "--sheet":
        sheet(sys.argv[2], sys.argv[3])
        print("wrote", sys.argv[2])
    else:
        print(__doc__)
