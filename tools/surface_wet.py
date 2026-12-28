"""Wet and tropical lands, Phase 5. Mangrove Swamp and the two landscapes in ordinary swamp."""
import os

from surface_temperate import (MOD, L, T, BIOME, IN_SQUARE, NO_WATER, biome_file, branches, count, crown, dense, floats,
                               heightmap, ints, land_id, rarity, simple, sparse, tree)

# Only ordinary swamp can yield these. Leave mangrove canopies, roots and channels together.
#
# 0.43.3, Taran: "add more trees to cover the cypress swamp and give them twisting branches ... The biome should read as
# being spooky deep woods. Also make reed marshes smaller so there's not so much open space." The marsh was a part, a patch
# some 500 blocks across like any other. Now it is a clearing about 100 across, one in a cell of its own, its outline all
# arms and bays, and the land it gave up is cypress swamp. Water, sky and distance are dim and green under the cypresses, and nearly so in the marsh, so
# that a clearing among them does not shine.
#
# 0.46.2, Taran: "Can you please make savannas and swamps look more cohesive?" The five swamps are one land in five lights.
# Until then each had water, sky and greens of its own: a bright open swamp under a blue sky met black cypresses under a
# grey-green one along a line in the water. Now all of them have the same dark slate water and the same overcast sky,
# which clears a little where the trees stand open, and one green that runs from the cypresses' shade out to the light.
SWAMPS = {
    # land: (grass, leaves, water, the water's fog, sky, fog)
    "cypress_swamp": (0x4F7C40, 0x40703A, 0x2D4445, 0x0B1712, 0x5E756B, 0x72867B),
    "reed_marsh": (0x5F934A, 0x4E8841, 0x324E51, 0x0D1C1E, 0x66807A, 0x80958B),
    "mistfens": (0x5A8C4C, 0x52874A, 0x324E51, 0x0D1C1E, 0x6B8688, 0x8FA49C),
    "swamp": (0x66A24A, 0x4E913F, 0x365458, 0x0E2024, 0x7391A0, 0x9FB3B0),
    "mangrove_swamp": (0x62A84A, 0x50993F, 0x365A62, 0x0E242A, 0x7398B4, 0xA0B6B8),
}


def swamp_effects(land):
    """All that one of the swamps' looks takes besides its grass and leaves."""
    return dict(zip(("water_color", "water_fog_color", "sky_color", "fog_color"), SWAMPS[land][2:]))


SUBS = {
    "cypress_swamp": ("Cypress Swamp", "swamp", {"kind": "part", "weight": 0.56, "parent_ground": True},
                      SWAMPS["cypress_swamp"][:2], swamp_effects("cypress_swamp")),
    "reed_marsh": ("Reed Marsh", "swamp", {"kind": "hidden", "spacing": 340, "size": [80, 140], "warp": 48, "parent_ground": True},
                   SWAMPS["reed_marsh"][:2], swamp_effects("reed_marsh")),
}

IW_MOSS = "immersive_weathering:moss"


def hanging_moss(chance, probability, length, limbs=0.0):
    """Hanging moss on a share of the trees (chance), and then plenty of it, from the leaves and from bare limbs."""
    d = {"type": f"{MOD}:hanging_blossoms", "body": simple(f"{MOD}:hanging_moss_plant"), "tip": simple(f"{MOD}:hanging_moss"),
         "probability": probability, "length": length, "clustered": True, "chance": chance}
    if limbs: d["limbs"] = limbs
    return d


def moss_cover(foot, top, limbs, chance=1.0):
    """Immersive Weathering's moss over the wood: the share of it hidden at the foot, up at the top and along the limbs."""
    d = {"type": f"{MOD}:moss_cover", "block": simple(IW_MOSS), "foot": foot, "top": top, "limbs": limbs}
    if chance < 1: d["chance"] = chance
    return d


def cypress(height, top, limbs, feet, *decorators, wood="spruce", leaves="minecraft:oak_leaves", **shape):
    """A swamp cypress: a trunk that winds as it climbs, limbs that wind and fork, a foot swollen into ridges."""
    form = tree(wood, height, top, leaves=leaves, branches=limbs, roots=feet, decorators=decorators,
                **{k: v for k, v in shape.items() if k != "twist"})
    form["config"]["twist"] = shape["twist"]
    form["config"]["ground"] = f"{MOD}:cypress_soil"
    return form


def big(form, logs=400):
    """A tree that keeps its limbs past the log limit of the others."""
    form["config"]["max_logs"] = logs
    return form


def limbs(n, frm, length, rise, droop, twist): return dict(branches(n, frm, length, rise, droop), twist=twist)


def feet(n, length, flutes, knees=None, flare=True):
    """Roots, the ridges round the trunk's foot and the knees standing out of the water round it."""
    r = {"count": n, "length": length, "flutes": flutes}
    if not flare: r["flare"] = False
    if knees: r.update(knees=knees, knee=simple(f"{MOD}:cypress_knee"))
    return r


TREES = {
    # the oldest: two blocks thick, over everything else, half of them hung with moss
    "old_cypress": cypress((18, 25), crown("round", ints(3, 4), 3, .3, 2), limbs(ints(5, 6), .42, ints(7, 9), .42, .2, 1.5),
                           feet(ints(3, 5), ints(3, 5), ints(4, 6), ints(2, 5), False),
                           hanging_moss(.5, .2, ints(3, 7), .05), moss_cover(.72, .16, .55),
                           width=2, lean=(.02, .12), bend=.6, twist=.9,
                           fork={"chance": .45, "at": floats(.5, .65), "leaders": 2, "spread": .42}),
    "cypress": cypress((12, 17), crown("round", 3, 3, .3, 2), limbs(ints(3, 5), .45, ints(5, 7), .45, .15, 1.3),
                       feet(ints(2, 4), ints(2, 3), ints(2, 4), ints(0, 2)),
                       hanging_moss(.22, .16, ints(2, 6)), moss_cover(.6, .1, .4),
                       lean=(.05, .18), bend=.5, twist=1.1),
    # low and leaning, in the gaps the tall ones leave
    "crooked_cypress": cypress((7, 10), crown("round", 2, 2, .32, 2), limbs(ints(3, 4), .4, ints(4, 6), .55, .1, 1.2),
                               feet(ints(2, 3), ints(2, 3), ints(1, 2)),
                               hanging_moss(.12, .14, ints(2, 4)), moss_cover(.66, .22, .5),
                               lean=(.25, .5), bend=.35, twist=1.3),
    # dead and bare, its limbs against the sky
    "dead_cypress": cypress((11, 16), crown("bare", 1, 1, 0), limbs(ints(3, 5), .38, ints(6, 9), .62, .2, 1.5),
                            feet(ints(3, 5), ints(3, 5), ints(3, 5), ints(1, 3), False),
                            hanging_moss(.55, 0, ints(3, 7), .2), moss_cover(.5, .06, .25),
                            width=2, lean=(.05, .2), bend=.4, twist=1.1,
                            fork={"chance": .6, "at": floats(.45, .6), "leaders": 2, "spread": .45}),
    # 0.45.9: the ones that stand raised on arching roots over a pool that leads down to the caves (cave_rims.POOLS): broad
    # and low, a trunk three wide that soon divides, moss hanging from the roots too. Few of them, so they may pass the
    # 256 logs Falling Trees fells at a stroke.
    "pool_cypress": big(cypress((11, 15), crown("round", ints(3, 4), 3, .3, 2), limbs(ints(6, 8), .4, ints(6, 8), .4, .2, 1.4),
                            feet(ints(4, 6), ints(3, 5), ints(4, 6), ints(2, 5), False),
                            hanging_moss(1, .2, ints(2, 6), .07), moss_cover(.7, .16, .5),
                            width=3, lean=(.02, .14), bend=.5, twist=.9,
                            fork={"chance": .85, "at": floats(.42, .56), "leaders": 2, "spread": .5})),
    "pool_mangrove": big(cypress((9, 13), crown("round", ints(3, 4), 3, .26, 3), limbs(ints(6, 8), .4, ints(5, 7), .4, .1, .8),
                                 {**feet(ints(4, 6), ints(3, 5), ints(3, 5), None, False), "ends": simple("minecraft:mangrove_roots")},
                                 {"type": "minecraft:leave_vine", "probability": .1}, moss_cover(.45, .04, .2),
                                 wood="mangrove", leaves="minecraft:mangrove_leaves", width=2, lean=(.02, .12), bend=.5, twist=.7,
                                 fork={"chance": .8, "at": floats(.4, .55), "leaders": ints(2, 3), "spread": .45})),
}


def wet_ground(deepest):
    """The ground, or the bed of water no deeper than this, looked for under the crowns other trees hold over it."""
    return {"type": f"{MOD}:wet_ground", "max_water_depth": deepest}


# Close enough everywhere to roof the swamp over: the tall ones thickest in the groves' hearts, the crooked ones between,
# so light only falls in here and there. name -> (deepest water, placement)
GROVES = {"old_cypress": (4, [count(3), IN_SQUARE, *dense(.1, .6, floor=.5)]),
          "cypress": (4, [count(5), IN_SQUARE, *dense(.05, .5, floor=.6)]),
          "crooked_cypress": (3, [count(3), IN_SQUARE, *sparse(.3, .8, floor=.4)]),
          "dead_cypress": (4, [rarity(3), IN_SQUARE])}

# 0.46.2: the trees of one swamp stand in the next as well, fewer of them, so that none of the five ends at a line of trees. The
# trees and their places are surface_fens.py's (all but the cypresses), which every one of these lists takes in one order.
STRAYS = {"reed_marsh": ["stray_crooked_cypresses", "stray_willows", "stray_snags"],
          "mistfens": ["stray_crooked_cypresses"],
          "swamp": ["stray_cypresses", "stray_willows", "stray_snags"]}

# The floor under them. Mossy fallen trunks of their own; glowcaps and the deepest leaf litter as in the Deepwood.
FALLEN = {"type": f"{MOD}:fallen_log", "config": {
    "log": simple("minecraft:spruce_log"), "length": ints(4, 10), "moss": .6, "moss_block": simple(IW_MOSS, down=True),
    "top": simple("minecraft:brown_mushroom"), "top_chance": .1}}

# Keep the swamp's aquatic life. The shoreline pass takes over the grass, flowers, lily pads and mushrooms (0.43.3: the
# swamp's own came two patches a chunk, which peppered the dark floor with pink caps).
REPLACED = ["trees_swamp", "flower_swamp", "patch_grass_normal", "patch_dead_bush",
            "patch_waterlily", "patch_sugar_cane_swamp", "patch_pumpkin", "brown_mushroom_swamp", "red_mushroom_swamp"]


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
        "decorators": [hanging_moss(.5, .07, ints(1, 4)), propagules, {"type": "minecraft:beehive", "probability": .01}]}}


def mangroves(data, world, write, tag):
    write(os.path.join(world, "configured_feature", "land", "arch_mangrove.json"), arch_mangrove())
    # what a mangrove pushes through besides mud and its own kind: WWOO's tags said so, so ours do now that it can go (0.45.1)
    floating = ["minecraft:" + k for k in ("lily_pad", "brown_mushroom", "red_mushroom", "big_dripleaf", "big_dripleaf_stem", "small_dripleaf")]
    for part in ("roots", "logs"):
        tag("minecraft", "blocks", f"mangrove_{part}_can_grow_through", floating)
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
           "features": ["minecraft:trees_mangrove", "minecraft:patch_dead_bush", "minecraft:patch_grass_normal"]})
    write(os.path.join(mods, "wet_looks_mangrove_swamp.json"),
          {"type": f"{MOD}:biome_looks", "biomes": MANGROVE, "grass_color": SWAMPS["mangrove_swamp"][0], "grass_color_modifier": "none",
           "foliage_color": SWAMPS["mangrove_swamp"][1], **swamp_effects("mangrove_swamp"), "vanilla_sounds": True})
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
    for name, (deepest, placement) in GROVES.items():
        write(os.path.join(world, "placed_feature", "land", name + ".json"),
              {"feature": T(name), "placement": [*placement, wet_ground(deepest), BIOME]})
    write(os.path.join(world, "configured_feature", "land", "fallen_cypress.json"), FALLEN)
    write(os.path.join(world, "placed_feature", "land", "fallen_cypress.json"),
          {"feature": L("fallen_cypress"), "placement": [count(1), IN_SQUARE, NO_WATER, heightmap("OCEAN_FLOOR"), BIOME]})
    write(os.path.join(world, "configured_feature", "land", "marsh_edge.json"), {"type": f"{MOD}:marsh_edge", "config": {}})
    write(os.path.join(world, "placed_feature", "land", "marsh_edge.json"), {"feature": L("marsh_edge"), "placement": []})
    write(os.path.join(data, "forge", "biome_modifier", "wet_strip.json"),
          {"type": f"{MOD}:strip_features", "biomes": [land_id(k) for k in SUBS],
           "namespaces": ["wythers"], "features": ["minecraft:" + f for f in REPLACED]})
    edge = [L("marsh_edge")]
    lands = [
        mangroves(data, world, write, tag),
        {"biomes": land_id("cypress_swamp"), "features": {"vegetal_decoration": [
            *(L(k) for k in GROVES), L("fallen_cypress"), L("glowcaps"), *edge, L("deep_leaf_litter")]}},
        {"biomes": land_id("reed_marsh"), "features": {"local_modifications": [L("wetland_pools")], "vegetal_decoration": [
            *(L(k) for k in STRAYS["reed_marsh"]), *edge]}},
    ]
    return names, lands
