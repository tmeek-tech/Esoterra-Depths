"""The fens, the open swamp and the mushroom lands (biome overhaul, the rest of Phase 5, 0.44.1). Called from surface.py; the
cypress swamps, the reed marshes and the mangroves are surface_wet.py's, the jungles surface_jungle.py's.

The plan: Taran's "Esoterra's own biome overhaul" doc (https://claude.ai/artifact/PrDcu3b4jtSBQG9Rqtbawi), its Phase 5: the
Mistfens and the Glowcap Isles, two hidden landscapes, and at night "a soft blue glow in a few of those places, fireflies
over the fens and glowing caps in the darkest woods, so the surface answers the caves".

  - Mistfens: ribbons of wet ground winding between dark still pools under willows and drowned snags, reeds, sedge and white
    cottongrass, with mist lying over it all day (client.SwampMist) and fireflies at night (client.FenFireflies).
  - Glowcap Isles: round isles in a lagoon among the mushroom fields, under giant pale glowcaps that light up at dusk
    (block.GiantGlowcapBlock).
  - the plain swamp redone as the light open one beside the cypress swamps' dark: low green isles, wide oaks, lilies and a few
    orchids. (Asked on a card in the cypress swamps' thread, 23 Dec 2026; this is its first option.) Since 0.46.2 all the
    swamps share one water, one sky, their moss and some of their trees (surface_wet.SWAMPS and STRAYS).
  - the mushroom fields redone without WWOO's white powder and red coral: groves of tall brown parasols, stands of red domes
    and bells, and drifts of small ones at their feet.

Their ground is world.surface.land.WetField's, their giant mushrooms world.surface.land.MushroomPlan's.
"""
import os

from surface_temperate import (MOD, L, T, MASTER, PLACED, IN_SQUARE, BIOME, KIND, GLADES, MEADOW, WOOD, biome_file, bush, count, crown, dense,
                               floats, ints, land_id, one_of, patch, rarity, simple, sparse, survives, tree, weighted)
from surface_dry import WILD
from surface_wet import IW_MOSS, STRAYS, SWAMPS, big, feet, hanging_moss, limbs, moss_cover, swamp_effects, wet_ground

SWAMP, SHROOMS = "minecraft:swamp", "minecraft:mushroom_fields"
SKY = {"swamp": 0x78A7FF, "mushroom_fields": 0x77A8FF}
CLIMATE = {"swamp": (0.8, 0.9), "mushroom_fields": (0.9, 1.0)}
MUSIC = {"swamp": "minecraft:music.overworld.swamp", "mushroom_fields": None}

SUBS = {
    "mistfens": ("Mistfens", "swamp", {"kind": "hidden", "within": [SWAMP, "minecraft:mangrove_swamp"], "spacing": 900, "size": [190, 330], "warp": 60,
                                       "not_tags": WILD, "parent_ground": True},
                 SWAMPS["mistfens"][:2], swamp_effects("mistfens")),
    "glowcap_isles": ("Glowcap Isles", "mushroom_fields", {"kind": "hidden", "spacing": 520, "size": [180, 290], "warp": 40,
                                                           "not_tags": WILD, "parent_ground": True},
                      (0x62B35A, 0x4F9E4C), {"water_color": 0x3566B0, "water_fog_color": 0x0A2150, "sky_color": 0x7199EA, "fog_color": 0xB4C9EE}),
}

# The vanilla biomes' own colours: the swamp's grass even, without vanilla's brown and olive blotches, and the lightest of the
# swamps' greens (surface_wet.SWAMPS).
LOOKS = {SWAMP: {"grass_color": SWAMPS["swamp"][0], "grass_color_modifier": "none", "foliage_color": SWAMPS["swamp"][1], **swamp_effects("swamp")},
         SHROOMS: {"water_color": 0x3A6CC8, "water_fog_color": 0x081F4C, "sky_color": 0x77A8FF, "fog_color": 0xC0D8FF}}


# ----------------------------------------------------------------------------------------------- trees
def wound(t, twist):
    t["config"]["twist"] = twist
    t["config"]["ground"] = f"{MOD}:cypress_soil"
    return t


TREES = {
    # the fens': low and leaning, their crowns hanging to the water, grey moss in some of them
    "fen_willow": wound(tree("oak", (6, 9), crown("weeping", ints(3, 4), 2, .4, 2), lean=(.1, .32), bend=.4,
                             branches=limbs(ints(4, 6), .45, ints(4, 6), .55, .1, 1.1), roots=feet(ints(3, 5), ints(2, 4), ints(1, 3)),
                             decorators=[hanging_moss(.3, .1, ints(1, 3)), moss_cover(.6, .1, .3)]), 1.0),
    "old_fen_willow": wound(tree("oak", (9, 12), crown("weeping", ints(3, 4), 3, .36, 2), width=2, lean=(.05, .2), bend=.5,
                                 fork={"chance": .7, "at": floats(.35, .5), "leaders": 2, "spread": .5},
                                 branches=limbs(ints(5, 7), .4, ints(5, 7), .5, .1, 1.1), roots=feet(ints(4, 6), ints(3, 5), ints(3, 5), None, False),
                                 decorators=[hanging_moss(.5, .14, ints(2, 4), .04), moss_cover(.72, .15, .45)]), .8),
    # drowned long ago and bleached grey
    "drowned_snag": wound(tree("acacia", (7, 12), crown("bare", 1, 1, 0), leaves="minecraft:oak_leaves", lean=(.05, .3), bend=.4,
                               branches=limbs(ints(3, 5), .4, ints(3, 5), .7, .1, 1.2), roots=feet(ints(3, 4), ints(2, 3), ints(1, 2)),
                               decorators=[hanging_moss(.25, 0, ints(1, 3), .12), moss_cover(.45, 0, .12)]), 1.2),
    # the open swamp's: wide low crowns on stout trunks, mossy and hung with the cypresses' moss (vanilla's vines until 0.46.2)
    "swamp_oak": wound(tree("oak", (7, 10), crown("round", ints(3, 4), 2, .28, 3), lean=(.03, .18), bend=.5,
                            branches=limbs(ints(4, 6), .45, ints(4, 6), .4, .05, .7), roots=feet(ints(4, 6), ints(2, 4), ints(1, 2)),
                            decorators=[hanging_moss(.35, .12, ints(1, 4)), moss_cover(.55, .08, .3)]), .6),
    "old_swamp_oak": wound(tree("oak", (10, 13), crown("flat", ints(4, 5), 2, .25, 3), width=2, lean=(.02, .12), bend=.5,
                                fork={"chance": .5, "at": floats(.4, .55), "leaders": 2, "spread": .5},
                                branches=limbs(ints(6, 8), .42, ints(6, 8), .4, .05, .8), roots=feet(ints(5, 7), ints(3, 5), ints(3, 5), None, False),
                                decorators=[hanging_moss(.6, .15, ints(2, 5), .04), moss_cover(.68, .12, .45)]), .5),
    # 0.45.9: the ones raised on arching roots over a pool that leads down to the caves (as surface_wet's pool_cypress)
    "pool_oak": big(wound(tree("oak", (8, 11), crown("flat", ints(4, 5), 2, .25, 3), width=3, lean=(.02, .1), bend=.5,
                               fork={"chance": .8, "at": floats(.4, .55), "leaders": ints(2, 3), "spread": .55},
                               branches=limbs(ints(7, 9), .42, ints(6, 8), .35, .05, .8), roots=feet(ints(5, 7), ints(3, 5), ints(3, 5), None, False),
                               decorators=[hanging_moss(1, .15, ints(2, 5), .05), moss_cover(.7, .14, .45)]), .5)),
    "pool_willow": big(wound(tree("oak", (8, 11), crown("weeping", ints(3, 4), 3, .36, 2), width=3, lean=(.03, .16), bend=.5,
                                  fork={"chance": .9, "at": floats(.35, .5), "leaders": ints(2, 3), "spread": .55},
                                  branches=limbs(ints(6, 8), .4, ints(5, 7), .45, .15, 1.1), roots=feet(ints(4, 6), ints(3, 5), ints(3, 5), None, False),
                                  decorators=[hanging_moss(.8, .16, ints(2, 4), .05), moss_cover(.72, .15, .45)]), .8)),
    # dead, over the reeds
    "pool_snag": big(wound(tree("acacia", (9, 13), crown("bare", 1, 1, 0), leaves="minecraft:oak_leaves", width=2, lean=(.04, .2), bend=.5,
                                fork={"chance": .7, "at": floats(.42, .6), "leaders": 2, "spread": .5},
                                branches=limbs(ints(4, 6), .4, ints(5, 7), .6, .15, 1.3), roots=feet(ints(3, 5), ints(3, 4), ints(2, 3), None, False),
                                decorators=[hanging_moss(.8, 0, ints(2, 5), .14), moss_cover(.5, 0, .15)]), 1.0)),
}

# ----------------------------------------------------------------------------------------------- features
LOCAL, PLANTS = "local_modifications", "vegetal_decoration"
FEATURES = {}   # name -> (step, configured feature or an id, placement), in the order every one of these lands takes them


def feature(name, step, configured, placement):
    assert name not in FEATURES, name
    FEATURES[name] = (step, configured, placement)


def own(kind, config): return {"type": f"{MOD}:{kind}", "config": config}


def on_ground(n, groves=(), deepest=0):
    """n tries a chunk (or one in n chunks, 'r<n>'), gathered into groves, on the ground or in water no deeper than this,
    under whatever crowns and caps are there already."""
    return [rarity(int(n[1:])) if isinstance(n, str) else count(n), IN_SQUARE, *groves, wet_ground(deepest), BIOME]


def mushroom(kind, shape, height, radius, lean=(0, .12)):
    return own("giant_mushroom", {"kind": kind, "shape": shape, "height": ints(*height), "radius": ints(*radius), "lean": floats(*lean)})


def some(*entries): return one_of(list(entries))


def small(*blocks, tries=26, xz=5):
    """A drift of small mushrooms."""
    return patch(weighted(*blocks), tries=tries, xz=xz, y=2, survive="minecraft:brown_mushroom")


# ---- the ground
feature("mistfen_ground", LOCAL, own("wet_land", {"biomes": land_id("mistfens"), "pattern": "strings"}), [])
feature("swamp_ground", LOCAL, own("wet_land", {"biomes": SWAMP, "pattern": "islets"}), [])
feature("glowcap_ground", LOCAL, own("wet_land", {"biomes": land_id("glowcap_isles"), "pattern": "domes"}), [])

# ---- the fens' trees, standing apart with the open pools between them; the snags out in the water
feature("old_fen_willows", PLANTS, T("old_fen_willow"), on_ground(1, dense(.3, .7, floor=.12), 1))
feature("fen_willows", PLANTS, T("fen_willow"), on_ground(3, dense(.25, .7, floor=.15), 1))
feature("drowned_snags", PLANTS, T("drowned_snag"), on_ground(1, sparse(.35, .75, KIND, floor=.2), 3))
# ---- the open swamp's. (0.46.2: half as many. Four tries a chunk had roofed it over as thickly as the cypresses' woods.)
feature("old_swamp_oaks", PLANTS, T("old_swamp_oak"), on_ground(1, dense(.45, .8, floor=.08), 1))
feature("swamp_oaks", PLANTS, T("swamp_oak"), on_ground(2, dense(.3, .75, floor=.15), 2))
# ---- one swamp's trees out in the next (surface_wet.STRAYS): cypresses in stands of their own, their feet in the water, and
# willows where those are not
feature("stray_cypresses", PLANTS, T("cypress"), on_ground(1, dense(.62, .88, KIND, floor=.08), 2))
feature("stray_crooked_cypresses", PLANTS, T("crooked_cypress"), on_ground("r2", dense(.4, .75, KIND, floor=.15), 3))
feature("stray_willows", PLANTS, T("fen_willow"), on_ground("r2", sparse(.25, .6, KIND, floor=.1), 1))
feature("stray_snags", PLANTS, T("drowned_snag"), on_ground("r6", (), 3))
SHRUBS = one_of([(bush("oak", radius=1), 3), (bush("oak", radius=2), 2)], [survives("minecraft:oak_sapling")])
feature("swamp_shrubs", PLANTS, SHRUBS, on_ground(4, dense(.3, .7, GLADES, floor=.15)))
feature("fen_logs", PLANTS, own("fallen_log", {
    "log": simple("minecraft:oak_log"), "length": ints(4, 8), "moss": .7, "moss_block": simple(IW_MOSS, down=True),
    "top": weighted(("minecraft:brown_mushroom", 2), ("minecraft:fern", 3)), "top_chance": .15}), on_ground("r3"))

# ---- the mushroom fields: the brown parasols and the red domes each in groves of their own, a few of both between
BROWN_GROVE, RED_GROVE = dense(.36, .62, KIND, floor=.05), sparse(.14, .34, KIND, floor=.05)
feature("tall_parasols", PLANTS, mushroom("brown", "parasol", (9, 15), (6, 8), (0, .1)), on_ground(1, dense(.45, .8, KIND, floor=.06)))
feature("brown_parasols", PLANTS, some((mushroom("brown", "parasol", (5, 8), (4, 6)), 4), (mushroom("brown", "parasol", (3, 5), (2, 3), (0, .2)), 3),
                                       (mushroom("brown", "funnel", (4, 6), (3, 5)), 1), (mushroom("brown", "button", (1, 2), (2, 2)), 1)),
        on_ground(3, BROWN_GROVE))
feature("red_domes", PLANTS, some((mushroom("red", "dome", (5, 8), (3, 5)), 4), (mushroom("red", "bell", (6, 10), (3, 4)), 3),
                                  (mushroom("red", "dome", (3, 4), (2, 2), (0, .2)), 3), (mushroom("red", "button", (1, 2), (2, 2)), 2)),
        on_ground(3, RED_GROVE))
feature("brown_mushroom_drifts", PLANTS, small(("minecraft:brown_mushroom", 5), ("minecraft:red_mushroom", 1)), on_ground(3, BROWN_GROVE))
feature("red_mushroom_drifts", PLANTS, small(("minecraft:red_mushroom", 5), ("minecraft:brown_mushroom", 1)), on_ground(3, RED_GROVE))

# ---- the Glowcap Isles'
feature("tall_glowcaps", PLANTS, mushroom("glowcap", "parasol", (9, 16), (6, 9), (0, .1)), on_ground(2, dense(.2, .6, WOOD, floor=.4)))
feature("giant_glowcaps", PLANTS, some((mushroom("glowcap", "dome", (5, 9), (3, 5)), 4), (mushroom("glowcap", "bell", (6, 11), (3, 4)), 3),
                                       (mushroom("glowcap", "parasol", (4, 7), (3, 5), (0, .2)), 3)), on_ground(4))
feature("young_glowcaps", PLANTS, some((mushroom("glowcap", "dome", (2, 4), (2, 2), (0, .3)), 3), (mushroom("glowcap", "button", (1, 2), (2, 2)), 2),
                                       (mushroom("glowcap", "parasol", (2, 3), (2, 2), (0, .3)), 2)), on_ground(4))
feature("glowcap_drifts", PLANTS, patch(simple(f"{MOD}:pale_glowcap"), tries=20, xz=4, y=3, survive=f"{MOD}:pale_glowcap"), on_ground(5))

# ----------------------------------------------------------------------------------------------- the lands
LANDS = {
    "mistfens": ["mistfen_ground", "old_fen_willows", "fen_willows", "drowned_snags", *STRAYS["mistfens"], "fen_logs", "marsh_edge", "leaf_litter"],
    SWAMP: ["swamp_ground", "old_swamp_oaks", "swamp_oaks", *STRAYS["swamp"], "swamp_shrubs", "fen_logs", "marsh_edge", "leaf_litter"],
    SHROOMS: ["tall_parasols", "brown_parasols", "red_domes", "brown_mushroom_drifts", "red_mushroom_drifts"],
    "glowcap_isles": ["glowcap_ground", "tall_glowcaps", "giant_glowcaps", "young_glowcaps", "glowcap_drifts"],
}

# What comes out of them with WWOO's whole set. The swamps' water plants stay; the shoreline pass (marsh_edge) and the drifts
# above take over the rest.
REPLACED = {SWAMP: ["trees_swamp", "flower_swamp", "patch_grass_normal", "patch_dead_bush", "patch_waterlily", "patch_sugar_cane_swamp",
                    "patch_pumpkin", "brown_mushroom_swamp", "red_mushroom_swamp"],
            SHROOMS: ["mushroom_island_vegetation", "brown_mushroom_taiga", "red_mushroom_taiga", "patch_sugar_cane", "patch_pumpkin"]}
STRIPPED = {SWAMP: [SWAMP, land_id("mistfens")], SHROOMS: [SHROOMS, land_id("glowcap_isles")]}


def write_all(res_dir, write, tag):
    data = os.path.join(res_dir, "data", MOD)
    assert not FEATURES.keys() & PLACED.keys()
    used = {f for fs in LANDS.values() for f in fs}
    assert used >= FEATURES.keys(), FEATURES.keys() - used
    # the shoreline pass runs after everything that casts shade and before the litter, as in the cypress swamps
    shared = list(MASTER)
    shared.insert(min(shared.index("leaf_litter"), shared.index("deep_leaf_litter")), "marsh_edge")
    order = [*FEATURES, *shared]
    steps = {"marsh_edge": PLANTS, **{key: value[0] for key, value in PLACED.items()}}
    for key, (step, configured, placement) in FEATURES.items():
        steps[key] = step
        ref = configured
        if not isinstance(configured, str):
            ref = L(key)
            write(os.path.join(data, "worldgen", "configured_feature", "land", key + ".json"), configured)
        write(os.path.join(data, "worldgen", "placed_feature", "land", key + ".json"), {"feature": ref, "placement": placement})
    names, lands = {}, []
    for name, entry in SUBS.items():
        write(os.path.join(data, "worldgen", "biome", name + ".json"), biome_file(name, entry, SKY, CLIMATE, MUSIC))
        names[f"biome.{MOD}.{name}"] = entry[0]
    for name, features in LANDS.items():
        by_step = {}
        for key in sorted(features, key=order.index):
            by_step.setdefault(steps[key], []).append(L(key))
        lands.append({"biomes": land_id(name), "features": by_step})
    mods = os.path.join(data, "forge", "biome_modifier")
    for biome, out in REPLACED.items():
        key = biome.split(":")[1]
        write(os.path.join(mods, key + "_strip.json"),
              {"type": f"{MOD}:strip_features", "biomes": STRIPPED[biome], "namespaces": ["wythers"], "features": ["minecraft:" + f for f in out]})
        write(os.path.join(mods, "wet_looks_" + key + ".json"), {"type": f"{MOD}:biome_looks", "biomes": biome, **LOOKS[biome], "vanilla_sounds": True})
    return names, lands
