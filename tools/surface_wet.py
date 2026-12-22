"""Wet and tropical lands, Phase 5. The two swamp landscapes and their shared shoreline."""
import os

from surface_temperate import (MOD, L, T, BIOME, IN_SQUARE, biome_file, branches, count, crown, dense, heightmap,
                               ints, land_id, simple, tree)

PARENTS = ["minecraft:swamp", "minecraft:mangrove_swamp"]
SUBS = {
    "cypress_swamp": ("Cypress Swamp", "swamp", {"kind": "part", "weight": 0.33, "parent_ground": True},
                      (0x5BC749, 0x51B541), {"water_color": 0x28559D, "water_fog_color": 0x0A2044}),
    "reed_marsh": ("Reed Marsh", "swamp", {"kind": "part", "weight": 0.23, "within": PARENTS, "parent_ground": True},
                   (0x7ED853, 0x52B539), {"water_color": 0x396FBC, "water_fog_color": 0x102F61}),
}

# The shallow-water filter picks a bed before the tree builder tests the whole trunk.
DEPTH = 3
MOSS = {"type": f"{MOD}:hanging_blossoms", "body": simple(f"{MOD}:hanging_moss_plant"), "tip": simple(f"{MOD}:hanging_moss"),
        "probability": 0.095, "length": ints(2, 5), "clustered": True}


def cypress(old):
    form = tree("spruce", (15, 19) if old else (10, 15),
                crown("round", 3, 4, .28, 2) if old else crown("column", ints(2, 3), ints(5, 7), .24, 2),
                width=2 if old else 1, lean=(0.02, 0.12), bend=0.65, leaves="minecraft:oak_leaves",
                branches=branches(ints(5, 7) if old else ints(3, 5), .53, ints(3, 5) if old else ints(2, 3), .82),
                roots={"count": ints(4, 6), "length": ints(1, 3), "flare": True}, decorators=[MOSS])
    form["config"]["ground"] = f"{MOD}:cypress_soil"
    return form


TREES = {"old_cypress": cypress(True), "cypress": cypress(False)}
GROVES = {"old_cypress": [count(1), IN_SQUARE, *dense(.38, .83, floor=.06)],
          "cypress": [count(2), IN_SQUARE, *dense(.19, .72, floor=.12)]}

# Keep the swamp's aquatic life and mushrooms. The shoreline pass takes over the grass, flowers and lily pads.
REPLACED = ["trees_swamp", "trees_mangrove", "flower_swamp", "patch_grass_normal", "patch_dead_bush",
            "patch_waterlily", "patch_sugar_cane_swamp", "patch_pumpkin"]


def write_all(res_dir, write, tag):
    data = os.path.join(res_dir, "data", MOD)
    world = os.path.join(data, "worldgen")
    names = {}
    for name, entry in SUBS.items():
        biome = biome_file(name, entry, {"swamp": 0x78A7FF}, {"swamp": (0.8, 0.9)}, {"swamp": "minecraft:music.overworld.swamp"})
        write(os.path.join(world, "biome", name + ".json"), biome)
        names[f"biome.{MOD}.{name}"] = entry[0]
    tag(MOD, "blocks", "cypress_soil", ["#minecraft:dirt", "minecraft:mud", "minecraft:clay", "minecraft:gravel"])
    for name, placement in GROVES.items():
        depth = {"type": "minecraft:surface_water_depth_filter", "max_water_depth": DEPTH}
        write(os.path.join(world, "placed_feature", "land", name + ".json"),
              {"feature": T(name), "placement": [*placement, depth, heightmap("OCEAN_FLOOR"), BIOME]})
    write(os.path.join(world, "configured_feature", "land", "marsh_edge.json"), {"type": f"{MOD}:marsh_edge", "config": {}})
    write(os.path.join(world, "placed_feature", "land", "marsh_edge.json"), {"feature": L("marsh_edge"), "placement": []})
    write(os.path.join(data, "forge", "biome_modifier", "wet_strip.json"),
          {"type": f"{MOD}:strip_features", "biomes": [land_id(k) for k in SUBS],
           "namespaces": ["wythers"], "features": ["minecraft:" + f for f in REPLACED]})
    edge = [L("marsh_edge")]
    lands = [
        {"biomes": land_id("cypress_swamp"), "features": {"vegetal_decoration": [*(L(k) for k in GROVES), *edge]}},
        {"biomes": land_id("reed_marsh"), "features": {"local_modifications": [L("wetland_pools")], "vegetal_decoration": edge}},
        {"biomes": PARENTS, "features": {"vegetal_decoration": edge}},
    ]
    return names, lands
