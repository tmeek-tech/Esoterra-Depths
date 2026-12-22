"""Wet and tropical lands, Phase 5. Mangrove Swamp and the two landscapes in ordinary swamp."""
import os

from surface_temperate import (MOD, L, T, BIOME, IN_SQUARE, biome_file, branches, count, crown, dense, heightmap,
                               ints, land_id, simple, sparse, tree)

# Only ordinary swamp can yield a part. Leave mangrove canopies, roots and channels together.
SUBS = {
    "cypress_swamp": ("Cypress Swamp", "swamp", {"kind": "part", "weight": 0.33, "parent_ground": True},
                      (0x5BC749, 0x51B541), {"water_color": 0x28559D, "water_fog_color": 0x0A2044}),
    "reed_marsh": ("Reed Marsh", "swamp", {"kind": "part", "weight": 0.23, "parent_ground": True},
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
REPLACED = ["trees_swamp", "flower_swamp", "patch_grass_normal", "patch_dead_bush",
            "patch_waterlily", "patch_sugar_cane_swamp", "patch_pumpkin"]


# Preserve the rooted canopy across the whole mangrove biome. Old trees lift their lower branches
# above the creek. Ordinary mangroves knit the crowns together, with a shorter fringe in the gaps.
MANGROVE = "minecraft:mangrove_swamp"
TIDE = (22, 48)
MANGROVES = {
    "arch_mangrove": (L("arch_mangrove"), 6, 4, dense(.25, .65, TIDE, floor=.13)),
    "canopy_mangrove": ("minecraft:tall_mangrove", 19, 4, dense(.12, .55, TIDE, floor=.48)),
    "fringe_mangrove": ("minecraft:mangrove", 6, 2, sparse(.32, .75, TIDE, floor=.18)),
}


def arch_mangrove():
    """High branching trees with room to see over the water between their root arches."""
    roots = {"type": "minecraft:mangrove_root_placer", "trunk_offset_y": ints(5, 8),
             "root_provider": simple("minecraft:mangrove_roots"),
             "above_root_placement": {"above_root_provider": simple("minecraft:moss_carpet"), "above_root_placement_chance": .32},
             "mangrove_root_placement": {"can_grow_through": "#minecraft:mangrove_roots_can_grow_through",
                                         "muddy_roots_in": ["minecraft:mud", "minecraft:muddy_mangrove_roots"],
                                         "muddy_roots_provider": simple("minecraft:muddy_mangrove_roots"),
                                         "max_root_width": 9, "max_root_length": 18, "random_skew_chance": .28}}
    trunk = {"type": "minecraft:upwards_branching_trunk_placer", "base_height": 7, "height_rand_a": 4, "height_rand_b": 3,
             "extra_branch_steps": ints(2, 5), "extra_branch_length": ints(1, 2), "place_branch_per_log_probability": .36,
             "can_grow_through": "#minecraft:mangrove_logs_can_grow_through"}
    canopy = {"type": "minecraft:random_spread_foliage_placer", "radius": 4, "offset": 0,
              "foliage_height": 3, "leaf_placement_attempts": 142}
    propagules = {"type": "minecraft:attached_to_leaves", "directions": ["down"], "exclusion_radius_xz": 2,
                  "exclusion_radius_y": 1, "required_empty_blocks": 2, "probability": .09,
                  "block_provider": {"type": "minecraft:randomized_int_state_provider", "property": "age",
                                     "source": simple("minecraft:mangrove_propagule", hanging="true"), "values": ints(0, 4)}}
    return {"type": "minecraft:tree", "config": {
        "trunk_placer": trunk, "trunk_provider": simple("minecraft:mangrove_log"), "root_placer": roots,
        "foliage_placer": canopy, "foliage_provider": simple("minecraft:mangrove_leaves"),
        "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 4, "lower_size": 0, "upper_size": 2},
        "dirt_provider": simple("minecraft:dirt"), "ignore_vines": True, "force_dirt": False,
        "decorators": [{"type": "minecraft:leave_vine", "probability": .065}, propagules, {"type": "minecraft:beehive", "probability": .01}]}}


def mangroves(data, world, write):
    write(os.path.join(world, "configured_feature", "land", "arch_mangrove.json"), arch_mangrove())
    # Propagules can root in the mud under water. A generic sapling's air test would exclude the whole channel.
    support = {"type": "minecraft:block_predicate_filter",
               "predicate": {"type": "minecraft:would_survive", "state": {"Name": "minecraft:mangrove_propagule"}}}
    for key, (tree_id, tries, depth, grove) in MANGROVES.items():
        shallow = {"type": "minecraft:surface_water_depth_filter", "max_water_depth": depth}
        write(os.path.join(world, "placed_feature", "land", key + ".json"),
              {"feature": tree_id, "placement": [count(tries), IN_SQUARE, *grove, shallow, heightmap("OCEAN_FLOOR"), BIOME, support]})
    mods = os.path.join(data, "forge", "biome_modifier")
    write(os.path.join(mods, "mangrove_strip.json"),
          {"type": f"{MOD}:strip_features", "biomes": MANGROVE, "namespaces": ["wythers"],
           "features": ["minecraft:trees_mangrove", "minecraft:patch_dead_bush"]})
    write(os.path.join(mods, "wet_looks_mangrove_swamp.json"),
          {"type": f"{MOD}:biome_looks", "biomes": MANGROVE, "grass_color": 0x64BD48, "grass_color_modifier": "none",
           "foliage_color": 0x55AA3F, "water_color": 0x305D9D, "water_fog_color": 0x0B2350,
           "sky_color": 0x78A7FF, "fog_color": 0xC0D8FF, "vanilla_sounds": True})
    return {"biomes": MANGROVE, "features": {"vegetal_decoration": [L(k) for k in MANGROVES]}}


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
        mangroves(data, world, write),
        {"biomes": land_id("cypress_swamp"), "features": {"vegetal_decoration": [*(L(k) for k in GROVES), *edge]}},
        {"biomes": land_id("reed_marsh"), "features": {"local_modifications": [L("wetland_pools")], "vegetal_decoration": edge}},
    ]
    return names, lands
