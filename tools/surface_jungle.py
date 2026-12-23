"""The jungle lands (biome overhaul, the rest of Phase 5, 0.44.0): jungle, sparse jungle and bamboo jungle. Called from
surface.py; the rest of the wet family (swamps, mangroves) is surface_wet.py's.

The plan: Taran's "Esoterra's own biome overhaul" doc (https://claude.ai/artifact/PrDcu3b4jtSBQG9Rqtbawi), its Phase 5:
the Cloud Forest on the jungles' heights ("mist, tree ferns and moss-hung trunks"), the Fern Gullies ("steep wet ravines
of tree ferns and falling water") and the Veridium Crags ("crags of Create's green veridium hung with vines"). The three
vanilla jungles are redone round them without WWOO, in vanilla's own jungle wood (Taran: no new woods).

This module writes, as the dry lands' does for theirs:
  - the three sub-biomes and their entries in the sub_biome registry. The Cloud Forest is a band with a least height of
    its own (from): the jungles are too hot for the bands' own snow and alpine lines to reach most of their hills;
  - WWOO taken out of the jungles (jungle_strip), with the vanilla trees, bamboo, grass and flowers Esoterra's replace,
    and Immersive Weathering's loam, which lay over every jungle hill as dark brown ground. Melons, pumpkins, sugar cane,
    mushrooms, vines and glow lichen stay vanilla's;
  - the jungles' colours: deep greens, clear blue water;
  - their ground (rock and moss on steep slopes, the ravines, the crags), their trees and their low growth, each through
    the groves' fields so nothing is spread evenly.
"""
import os

from surface_temperate import (MOD, L, T, MASTER, PLACED, IN_SQUARE, BIOME, KIND, LUSH, GLADES, MEADOW, MOSS, biome_file, branches,
                               bs, bush, clumps, count, crown, dense, floats, fringe, heightmap, ints, land_id, one_of, patch, pick,
                               rarity, simple, sparse, survives, tree, weighted)
from surface_wet import IW_MOSS, hanging_moss, limbs, moss_cover, wet_ground

JUNGLES = ["minecraft:jungle", "minecraft:bamboo_jungle", "minecraft:sparse_jungle"]
SKY = {key: 0x77A8FF for key in ("jungle", "bamboo_jungle", "sparse_jungle")}
CLIMATE = {"jungle": (0.95, 0.9), "bamboo_jungle": (0.95, 0.9), "sparse_jungle": (0.95, 0.8)}
MUSIC = {key: f"minecraft:music.overworld.{key}" for key in SKY}

# grass, leaves. Deep greens under the closed jungle, lighter where the land is open.
LOOKS = {"jungle": (0x46A53A, 0x3BA32A), "bamboo_jungle": (0x62BE47, 0x4BB034), "sparse_jungle": (0x6DBF44, 0x4EAE30)}

SUBS = {
    # Every jungle hill over about 70 blocks above the sea (from 55 on the bands' own scale, which counts a jungle's heat).
    "cloud_forest": ("Cloud Forest", "jungle", {"kind": "band", "within": JUNGLES, "bands": ["foothills", "montane", "alpine", "snow"], "from": 55},
                     (0x56AE52, 0x3F9A45), {"sky_color": 0x8FB0DC, "fog_color": 0xC4D4E0}),
    "fern_gullies": ("Fern Gullies", "jungle", {"kind": "part", "weight": 0.27}, (0x46A83C, 0x37953A)),
    "veridium_crags": ("Veridium Crags", "jungle", {"kind": "part", "weight": 0.24, "within": ["minecraft:jungle", "minecraft:sparse_jungle"]},
                       (0x55B548, 0x3F9F3C)),
}
# The caves' walls under the crags are veridium too (SurfaceOracle's host rock).
SUB_ROCKS = {"veridium": [land_id("veridium_crags")]}


# ----------------------------------------------------------------------------------------------- trees
def fins(n, length, high):
    """Plank buttresses: thin walls of wood that run up the trunk's foot."""
    return {"count": n, "length": length, "flare": False, "buttress": high}


def grown(t, twist=0.0, grip=False):
    """twist winds the trunk as it climbs; grip lets a thick one stand on a slope, its low side built down to the ground."""
    if twist: t["config"]["twist"] = twist
    if grip: t["config"]["roots"]["grip"] = True
    return t


LEAF_VINES = {"type": "minecraft:leave_vine", "probability": 0.12}
TRUNK_VINES = {"type": "minecraft:trunk_vine"}
COCOA = {"type": "minecraft:cocoa", "probability": 0.2}
J = "jungle"

TREES = {
    # the giants over everything else: a bare grey-brown column on buttresses, a wide thin crown high in the light
    "kapok": grown(tree(J, (30, 34), crown("flat", ints(5, 6), 2, .2, 4), width=2, lean=(0, .05), bend=.4,
                        branches=branches(ints(5, 6), .7, ints(7, 9), .4, 0.0), roots=fins(ints(4, 5), ints(3, 4), ints(5, 7)),
                        decorators=[LEAF_VINES, moss_cover(.3, 0.0, .1)]), grip=True),
    # the canopy, two crowns to it: billowing, and flat with light between its pads
    "canopy_jungle": tree(J, (17, 23), crown("round", ints(3, 4), 2, .28, 3), lean=(0, .1), bend=.4,
                          branches=branches(ints(4, 6), .7, ints(4, 6), .32, .05), roots=fins(ints(3, 4), 2, ints(2, 3)),
                          decorators=[LEAF_VINES, moss_cover(.4, 0.0, .1, .5)]),
    "open_canopy_jungle": tree(J, (17, 23), crown("flat", ints(3, 4), 2, .22, 3), lean=(0, .1), bend=.4,
                               branches=branches(ints(5, 7), .58, ints(3, 5), .4, 0.0), roots=fins(ints(3, 4), 2, ints(2, 3)),
                               decorators=[LEAF_VINES, moss_cover(.4, 0.0, .1, .5)]),
    # alone over the sparse jungle's grass, like a parasol
    "umbrella_jungle": tree(J, (12, 16), crown("flat", ints(4, 5), 2, .22, 3), lean=(.02, .14), bend=.5,
                            branches=branches(ints(3, 5), .62, ints(3, 5), .7, 0.0), decorators=[LEAF_VINES]),
    # under the canopy
    "shade_jungle": tree(J, (9, 13), crown("round", ints(2, 3), 3, .3, 2), lean=(.02, .16), bend=.4,
                         branches=branches(ints(3, 4), .5, ints(2, 4), .55, .05), decorators=[LEAF_VINES, TRUNK_VINES, COCOA]),
    "young_jungle": tree(J, (4, 7), crown("round", 2, 2, .3, 1), lean=(0, .2), bend=.4,
                         branches=branches(ints(1, 3), .5, ints(1, 2), .5, 0.0, False)),
    "jungle_palm": tree(J, (8, 13), crown("palm", ints(3, 4), ints(2, 3), .5), lean=(.1, .34), bend=.6),
    # the Cloud Forest's: low, wound and forking, furred with moss from the root to the twigs and hung with more
    "cloud_tree": grown(tree(J, (8, 12), crown("round", ints(2, 3), 2, .3, 2), lean=(.08, .3), bend=.4,
                             branches=limbs(ints(4, 6), .4, ints(4, 6), .5, .05, 1.2),
                             roots={"count": ints(3, 5), "length": ints(2, 3), "flutes": ints(1, 2)},
                             decorators=[hanging_moss(.55, .16, ints(1, 4), .04), moss_cover(.97, .68, .82)]), twist=1.2),
    "old_cloud_tree": grown(tree(J, (12, 16), crown("flat", 3, 2, .3, 2), width=2, lean=(.03, .16), bend=.5,
                                 fork={"chance": .7, "at": floats(.4, .6), "leaders": ints(2, 3), "spread": .45},
                                 branches=limbs(ints(5, 7), .42, ints(5, 8), .45, .05, 1.4),
                                 roots={"count": ints(4, 6), "length": ints(3, 4), "flutes": ints(2, 4), "flare": False},
                                 decorators=[hanging_moss(.8, .2, ints(2, 5), .05), moss_cover(.97, .72, .86)]), twist=.9, grip=True),
}

# ----------------------------------------------------------------------------------------------- features
LOCAL, SPRINGS, PLANTS = "local_modifications", "fluid_springs", "vegetal_decoration"
FEATURES = {}   # name -> (step, configured feature or an id, placement), in the order every jungle land takes them


def feature(name, step, configured, placement):
    assert name not in FEATURES, name
    FEATURES[name] = (step, configured, placement)


def own(kind, config): return {"type": f"{MOD}:{kind}", "config": config}


def tries(n): return rarity(int(n[1:])) if isinstance(n, str) else count(n)


def rooted(n, groves=(), *more, deepest=0):
    """n tries a chunk (or one in n chunks, 'r<n>') gathered into groves, each set on the ground under whatever crowns
    are there already: a jungle's own canopy would push heightmap placements up onto its leaves."""
    return [tries(n), IN_SQUARE, *groves, *more, wet_ground(deepest), BIOME]


def gully(frm=0, to=None):
    """How far from the middle of the Fern Gullies' nearest stream."""
    return {"type": f"{MOD}:gully", "from": frm, **({} if to is None else {"to": to})}


def grown_ferns(lo, hi):
    """A tree fern: a foot of roots, a stem and its crown, or nothing where there is no room for it."""
    stem = f"{MOD}:tree_fern_stem"
    return {"type": "minecraft:block_column", "config": {
        "direction": "up", "allowed_placement": {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"}, "prioritize_tip": True,
        "layers": [{"height": 1, "provider": simple(stem, foot="true")}, {"height": ints(lo, hi), "provider": simple(stem, foot="false")},
                   {"height": 1, "provider": simple(f"{MOD}:tree_fern", raised="true")}]}}


def fern_group(n, spread, *kinds):
    """A few tree ferns of different heights together, young crowns on the ground between the grown ones."""
    return {"type": "minecraft:random_patch", "config": {"tries": n, "xz_spread": spread, "y_spread": 3, "feature": {
        "feature": one_of(list(kinds), [survives(f"{MOD}:tree_fern")]), "placement": []}}}


YOUNG_FERN = {"type": "minecraft:simple_block", "config": {"to_place": simple(f"{MOD}:tree_fern", raised="false")}}

# stone in some places and moss in others, some ten blocks across, on faces too steep to hold soil (vanilla's
# noise_threshold_provider, as the granite lands')
def mossy_rock(seed, rock, moss=("minecraft:moss_block", "minecraft:moss_block", "minecraft:moss_block", "minecraft:mossy_cobblestone"), threshold=-0.1):
    return {"type": "minecraft:noise_threshold_provider", "seed": seed, "noise": {"firstOctave": 0, "amplitudes": [1.0]},
            "scale": 0.1, "threshold": threshold, "high_chance": 1.0, "default_state": bs("minecraft:mossy_cobblestone"),
            "low_states": [bs(b) for b in rock], "high_states": [bs(b) for b in moss]}


DAMP_SCREE = weighted(("minecraft:mossy_cobblestone", 3), ("minecraft:gravel", 2), ("minecraft:moss_block", 2), ("minecraft:stone", 1))
VERIDIUM = {"type": f"{MOD}:fallback", "blocks": ["create:veridium", "minecraft:mossy_cobblestone"]}

# ---- the ground
feature("jungle_steep_ground", LOCAL, own("steep_ground", {
    "biomes": [*JUNGLES, *(land_id(k) for k in SUBS)],
    "rocks": [{"biomes": f"#{MOD}:rock/veridium", "rock": VERIDIUM, "scree": weighted(("minecraft:moss_block", 3), ("minecraft:mossy_cobblestone", 2))}],
    "rock": mossy_rock(7121, ("minecraft:stone", "minecraft:stone", "minecraft:andesite")), "scree": DAMP_SCREE,
    "slope": 3, "scree_cover": 0.42}), [])
feature("gully_ground", LOCAL, own("fern_gullies", {"biomes": land_id("fern_gullies"), "stage": "ground"}), [])
feature("veridium_crags", LOCAL, own("veridium_crags", {"biomes": land_id("veridium_crags")}), [])
feature("mossy_boulders", LOCAL, own("boulder", {
    "block": weighted(("minecraft:mossy_cobblestone", 3), ("minecraft:stone", 2), ("minecraft:cobblestone", 1)), "radius": ints(1, 2),
    "flatten": floats(0.6, 1.0), "sink": 0.4, "moss": 0.55, "moss_block": MOSS}),
        [rarity(2), IN_SQUARE, *dense(.4, .7, KIND, floor=.15), heightmap("WORLD_SURFACE_WG"), BIOME])
feature("cloud_moss_beds", LOCAL, L("moss_bed"), [count(4), IN_SQUARE, *dense(.2, .5, LUSH, floor=.2), heightmap("WORLD_SURFACE_WG"), BIOME])
# the ravines' water once Terrain Slabs has laid its slabs, which would otherwise stand in it
feature("gully_water", SPRINGS, own("fern_gullies", {"biomes": land_id("fern_gullies"), "stage": "water"}), [])

# ---- the trees, the tallest first
CANOPY = pick(T("canopy_jungle"), (T("open_canopy_jungle"), .5))
feature("jungle_giants", PLANTS, T("kapok"), [{"type": f"{MOD}:landmark", "spacing": 4}, IN_SQUARE, wet_ground(0), BIOME])
feature("sparse_giants", PLANTS, T("kapok"), [{"type": f"{MOD}:landmark", "spacing": 9}, IN_SQUARE, wet_ground(0), BIOME])
# (0.44.0 stood at five tries a chunk, 93% of the ground under leaves and two fifths of it dark enough for monsters by day,
# as the cypress woods are. A jungle wants shafts of light with the palms and tree ferns standing in them: since 0.44.1
# four, in groves with real glades between.)
feature("jungle_canopy", PLANTS, CANOPY, rooted(4, dense(.25, .6, floor=.14)))
feature("gully_canopy", PLANTS, L("jungle_canopy"), rooted(6, dense(.08, .4, floor=.35), gully(12)))
feature("jungle_canopy_few", PLANTS, L("jungle_canopy"), rooted(2, dense(.35, .7, floor=.1)))
feature("sparse_umbrellas", PLANTS, T("umbrella_jungle"), rooted(1, dense(.5, .85, floor=.16)))
feature("cloud_old_trees", PLANTS, T("old_cloud_tree"), rooted(3, dense(.2, .6, floor=.25)))
feature("cloud_trees", PLANTS, T("cloud_tree"), rooted(7, dense(.08, .4, floor=.3)))
feature("jungle_shade_trees", PLANTS, T("shade_jungle"), rooted(2, dense(.15, .5, floor=.15)))
feature("gully_shade_trees", PLANTS, T("shade_jungle"), rooted(3, (), gully(9)))
feature("crag_shade_trees", PLANTS, T("shade_jungle"), rooted(3, dense(.3, .6, floor=.15)))
# palms and tree ferns in stands of their own
feature("jungle_palms", PLANTS, T("jungle_palm"), rooted(2, dense(.62, .82, KIND, floor=.03)))
feature("sparse_palms", PLANTS, T("jungle_palm"), rooted(1, dense(.55, .8, KIND, floor=.06)))
GROWN = [(grown_ferns(1, 2), 3), (grown_ferns(3, 5), 4), (YOUNG_FERN, 2)]
feature("jungle_tree_ferns", PLANTS, fern_group(6, 4, *GROWN), rooted(2, dense(.5, .75, LUSH, floor=.06)))
feature("gully_tree_ferns", PLANTS, fern_group(7, 3, (grown_ferns(1, 3), 3), (grown_ferns(4, 6), 3), (YOUNG_FERN, 3)), rooted(9, (), gully(2.6, 13)))
feature("cloud_tree_ferns", PLANTS, L("jungle_tree_ferns"), rooted(5, dense(.15, .5, LUSH, floor=.3)))
feature("crag_tree_ferns", PLANTS, L("jungle_tree_ferns"), rooted(3, dense(.3, .6, LUSH, floor=.2)))
# bamboo: closed groves with glades between in its own jungle, a rare stand in the others
feature("bamboo_groves", PLANTS, "minecraft:bamboo_no_podzol", [count(120), IN_SQUARE, *sparse(.62, .8, floor=.02), heightmap("WORLD_SURFACE_WG"), BIOME])
feature("bamboo_stands", PLANTS, "minecraft:bamboo_no_podzol", [count(40), IN_SQUARE, *dense(.88, .95, KIND), heightmap("WORLD_SURFACE_WG"), BIOME])
# the undergrowth
SHRUBS = one_of([(bush(J, radius=1), 4), (bush(J, radius=2), 4), (TREES["young_jungle"], 3)], [survives("minecraft:jungle_sapling")])
feature("jungle_shrubs", PLANTS, SHRUBS, rooted(7, dense(.05, .5, GLADES, floor=.35)))
feature("jungle_shrubs_few", PLANTS, L("jungle_shrubs"), rooted(2, fringe(.35, .55, .8, .95)))
feature("gully_shrubs", PLANTS, L("jungle_shrubs"), rooted(5, (), gully(7)))
# hanging ferns down the ravines' walls, over the crags and from the Cloud Forest's banks, each as long as it has room for
def wall_ferns(n, radius=6, height=5):
    size = lambda k: simple(f"{MOD}:wall_fern", size=k)
    provider = {"type": "minecraft:weighted_state_provider", "entries": [{"data": size(k)["state"], "weight": w} for k, w in ((0, 3), (1, 4), (2, 3))]}
    return {"type": f"{MOD}:surface_attach", "config": {"state": provider, "faces": "walls_hanging", "tries": n, "radius": radius, "height": height,
                                                       "on": f"#{MOD}:damp_wall"}}


feature("gully_wall_ferns", PLANTS, wall_ferns(70), rooted(9, (), gully(1, 15), deepest=2))
feature("wall_ferns_few", PLANTS, wall_ferns(36), rooted(4))
feature("fallen_jungle_logs", PLANTS, own("fallen_log", {
    "log": simple("minecraft:jungle_log"), "length": ints(4, 10), "moss": .6, "moss_block": simple(IW_MOSS, down=True),
    "top": weighted(("minecraft:brown_mushroom", 2), ("minecraft:fern", 3)), "top_chance": .15}), rooted("r2"))
feature("jungle_fan_palms", PLANTS, patch(simple(f"{MOD}:fan_palm"), tries=8, xz=5, y=2, survive=f"{MOD}:fan_palm"),
        rooted(3, dense(.35, .65, LUSH, floor=.12)))
# grass and ferns together, thick; along the streams mostly ferns
feature("jungle_floor", PLANTS, patch(weighted(("minecraft:grass", 5), ("minecraft:fern", 4), ("minecraft:large_fern", 2), ("minecraft:tall_grass", 1)),
                                      tries=52, xz=7, y=3), rooted(9, dense(.05, .45, LUSH, floor=.45)))
feature("gully_ferns", PLANTS, patch(weighted(("minecraft:fern", 5), ("minecraft:large_fern", 4), ("minecraft:grass", 1)), tries=40, xz=5, y=4),
        rooted(8, (), gully(2.4, 16)))
feature("sparse_grass", PLANTS, patch(weighted(("minecraft:grass", 6), ("minecraft:tall_grass", 3), ("minecraft:fern", 1)), tries=60),
        rooted(8, dense(.1, .5, LUSH, floor=.5)))
# flowers cool and few, where light falls in; a spark of orange now and then
feature("jungle_flowers", PLANTS, clumps(("minecraft:allium", 3), ("minecraft:white_tulip", 2), ("minecraft:lily_of_the_valley", 2),
                                         ("minecraft:orange_tulip", 1), groups=4, reach=5), rooted(1, dense(.62, .85, MEADOW, floor=.03)))
feature("cloud_carpets", PLANTS, patch(simple("minecraft:moss_carpet"), tries=26, xz=4, y=2, survive="minecraft:moss_carpet"),
        rooted(5, dense(.2, .6, LUSH, floor=.3)))

# ----------------------------------------------------------------------------------------------- the lands
LANDS = {
    "minecraft:jungle": ["mossy_boulders", "jungle_giants", "jungle_canopy", "jungle_shade_trees", "jungle_palms", "jungle_tree_ferns",
                         "bamboo_stands", "jungle_shrubs", "fallen_jungle_logs", "jungle_fan_palms", "jungle_floor", "jungle_flowers", "deep_leaf_litter"],
    "minecraft:sparse_jungle": ["sparse_giants", "sparse_umbrellas", "sparse_palms", "jungle_tree_ferns", "bamboo_stands", "jungle_shrubs_few",
                                "jungle_fan_palms", "sparse_grass", "jungle_flowers", "leaf_litter"],
    "minecraft:bamboo_jungle": ["sparse_giants", "jungle_canopy_few", "jungle_palms", "jungle_tree_ferns", "bamboo_groves", "jungle_shrubs_few",
                                "jungle_floor", "jungle_flowers", "leaf_litter"],
    "cloud_forest": ["cloud_moss_beds", "cloud_old_trees", "cloud_trees", "cloud_tree_ferns", "wall_ferns_few", "fallen_jungle_logs", "jungle_floor",
                     "cloud_carpets", "deep_leaf_litter"],
    "fern_gullies": ["gully_ground", "gully_water", "gully_canopy", "gully_shade_trees", "gully_tree_ferns", "gully_shrubs", "gully_wall_ferns", "fallen_jungle_logs",
                     "gully_ferns", "jungle_floor", "leaf_litter"],
    "veridium_crags": ["veridium_crags", "jungle_canopy_few", "crag_shade_trees", "crag_tree_ferns", "jungle_palms", "jungle_shrubs", "wall_ferns_few",
                       "jungle_fan_palms", "jungle_floor", "jungle_flowers", "leaf_litter"],
}
# every land shows rock and moss on its steep slopes
for _land in LANDS.values():
    _land.insert(0, "jungle_steep_ground")

# Vanilla's vegetation that Esoterra's replaces, out of every jungle land with WWOO's whole set.
REPLACED = ["trees_jungle", "trees_sparse_jungle", "bamboo_vegetation", "bamboo", "bamboo_light", "flower_warm", "patch_grass_jungle"]


def write_all(res_dir, write, tag):
    data = os.path.join(res_dir, "data", MOD)
    # what a hanging fern grips: damp rock, soil and the jungle's own wood
    tag(MOD, "blocks", "damp_wall", ["#minecraft:dirt", "#minecraft:base_stone_overworld", "minecraft:mossy_cobblestone", "minecraft:cobblestone",
                                     "#minecraft:jungle_logs", {"id": "create:veridium", "required": False}])
    assert set(LANDS) == set(SUBS) | {"minecraft:" + key for key in LOOKS}
    assert not FEATURES.keys() & PLACED.keys()
    used = {f for fs in LANDS.values() for f in fs}
    assert used >= FEATURES.keys(), FEATURES.keys() - used
    order = [*FEATURES, *MASTER]
    steps = {key: value[0] for key, value in PLACED.items()}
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
        assert len(features) == len(set(features)), f"{name} lists a feature twice"
        by_step = {}
        for key in sorted(features, key=order.index):
            by_step.setdefault(steps[key], []).append(L(key))
        lands.append({"biomes": land_id(name), "features": by_step})
    mods = os.path.join(data, "forge", "biome_modifier")
    write(os.path.join(mods, "jungle_strip.json"),
          {"type": f"{MOD}:strip_features", "biomes": [land["biomes"] for land in lands], "namespaces": ["wythers"],
           "features": ["minecraft:" + f for f in REPLACED] + ["immersive_weathering:loam"]})
    for key, (grass, foliage) in LOOKS.items():
        write(os.path.join(mods, "wet_looks_" + key + ".json"),
              {"type": f"{MOD}:biome_looks", "biomes": "minecraft:" + key, "grass_color": grass, "foliage_color": foliage,
               # WWOO shades the jungle's grass as a dark forest's, which dulled these greens until 0.44.1
               "grass_color_modifier": "none",
               "sky_color": SKY[key], "fog_color": 0xC0D8FF, "water_color": 0x3F76E4, "water_fog_color": 0x050533, "vanilla_sounds": True})
    return names, lands
