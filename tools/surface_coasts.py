"""The coasts and the water (biome overhaul, Phase 6, from 0.45.0): beaches, stony shores, rivers and oceans. Called from
surface.py.

The plan: Taran's "Esoterra's own biome overhaul" doc (https://claude.ai/artifact/PrDcu3b4jtSBQG9Rqtbawi), its last phase:

  - Gravel Beaches: banks of gravel above the waterline, one storm's over the last, with driftwood and flint in them.
  - Dune Shores: dunes behind the beach, gapped by the wind and held by beach grass.
  - Chalk Cliffs (hidden): white cliffs dropping into the sea with rows of flint in them, under rolling green downs.
  - Sea Stacks (hidden): pillars of rock standing off a cliff, an arch cut through one, kelp round their feet.
  - the stony shores' cliffs weathered into beds, ribs and clefts, their tops under turf and thrift.
  - the beaches' sand running on under the water, so the shallows are light and wide.

0.46.0 (Taran, 27 Dec 2026: "Can you lay out biomes so that they look good with the ones next to them?"; one of the two pictures
showed red badlands against grey cliffs with thrift on them, and a river of cattails between red slopes): the same cliffs and
rivers in the rock, sand, plants and colours of the land behind them, each a land of its own that the layout puts there
(surface_layout.py): snowy, red, sandstone and mossy cliffs, and the badlands', the deserts', the savannas' and the jungles' rivers.

The shapes are world.surface.land.CoastGroundFeature's (CliffShape, SeaStacks, ShoreSand), one run a chunk over its own
columns, and what grows low on them CoastPlantsFeature's. Colours: clear blue water, lighter in the cold, never cyan, olive or
brown (the doc).
"""
import os

from surface_temperate import (BIOME, IN_SQUARE, MOD, TEMPERATE, L, T, MASTER, PLACED, KIND, LUSH, GLADES, MEADOW, SCRUB, biome_file, bush, count, dense, heightmap, ints, land_id, near_water,
                               one_of, patch, simple, survives, weighted, zone, zone_file)
from surface_dry import SAVANNA_WATER, SAVANNAS, WILD, spots

mc = lambda *names: ["minecraft:" + n for n in names]

BEACHES = ["beach", "snowy_beach"]
RIVERS = ["river", "frozen_river"]
SHALLOW = ["ocean", "cold_ocean", "lukewarm_ocean", "warm_ocean", "frozen_ocean"]
DEEP = ["deep_ocean", "deep_cold_ocean", "deep_lukewarm_ocean", "deep_frozen_ocean"]
VANILLA = [*BEACHES, "stony_shore", *RIVERS, *SHALLOW, *DEEP]

SKY = {"beach": 0x78A7FF, "snowy_beach": 0x7FA1FF, "stony_shore": 0x7DA2FF, "river": 0x7BA4FF, "frozen_river": 0x7FA1FF, "frozen_ocean": 0x7FA1FF,
       **{k: 0x7BA4FF for k in (*SHALLOW, *DEEP) if k != "frozen_ocean"}}
CLIMATE = {"beach": (0.8, 0.4), "snowy_beach": (0.05, 0.3), "stony_shore": (0.2, 0.3), "river": (0.5, 0.5), "frozen_river": (0.0, 0.5),
           "frozen_ocean": (0.0, 0.5), **{k: (0.5, 0.5) for k in (*SHALLOW, *DEEP) if k != "frozen_ocean"}}
MUSIC = {k: None for k in VANILLA}

# clear blue, lighter in the cold and over the warm seas' sand, deeper out over deep water: (the water, looking through it)
CLEAR, SHORE_WATER = (0x3A78E6, 0x0A2A5C), (0x3F82EA, 0x0C2E62)
COLD_WATER, ICE_WATER = (0x5A94E8, 0x14366B), (0x7FB0F0, 0x224C84)
WARM_WATER, MILD_WATER = (0x3F9BF0, 0x0E3F78), (0x3C8CF0, 0x0C386C)

# the coast's own grass: the salt keeps it short and a little grey
TURF = (0x74BF58, 0x5CA844)

# Vanilla's coasts and waters in Esoterra's colours, over vanilla's or WWOO's: (grass, leaves), (water, its fog), whatever else.
LOOKS = {
    "beach": ((0x86C95E, 0x68B04A), SHORE_WATER, {}),
    "snowy_beach": ((0x94CF71, 0x66B054), COLD_WATER, {}),
    "stony_shore": (TURF, CLEAR, {}),
    "river": ((0x7CC85A, 0x60B347), (0x4587EC, 0x0E3266), {}),
    "frozen_river": ((0x94CF71, 0x66B054), ICE_WATER, {}),
    "ocean": (TURF, CLEAR, {}),
    "deep_ocean": (TURF, (0x2F68DA, 0x08234E), {}),
    "cold_ocean": (TURF, COLD_WATER, {}),
    "deep_cold_ocean": (TURF, (0x4A82DE, 0x102E60), {}),
    "lukewarm_ocean": ((0x74C84E, 0x55B03C), MILD_WATER, {}),
    "deep_lukewarm_ocean": ((0x74C84E, 0x55B03C), (0x327CE4, 0x0A3062), {}),
    "warm_ocean": ((0x74C84E, 0x55B03C), WARM_WATER, {}),
    "frozen_ocean": ((0x94CF71, 0x66B054), ICE_WATER, {}),
    "deep_frozen_ocean": ((0x94CF71, 0x66B054), (0x6EA2E8, 0x1C447C), {}),
}

SUBS = {
    # named Shingle Beach until 0.48.7, when shingle left the game for gravel; the id stays, as older worlds' chunks name it
    "shingle_beach": ("Gravel Beach", "beach", {"kind": "part", "weight": 0.32, "parent_ground": True}, (0x7FC45C, 0x64AC48),
                      {"water_color": SHORE_WATER[0], "water_fog_color": SHORE_WATER[1]}),
    "dune_shore": ("Dune Shore", "beach", {"kind": "part", "weight": 0.38, "parent_ground": True}, (0x86C95E, 0x68B04A),
                   {"water_color": SHORE_WATER[0], "water_fog_color": SHORE_WATER[1]}),
    # The two hidden landscapes of the cliffs take the cliff and the water before it, and stand only where high ground meets
    # the sea (their seat). Nobody built on either.
    # Chalk belongs to mild and cool coasts, and takes in the land behind it, which it opens up into downs.
    "chalk_cliffs": ("Chalk Cliffs", "stony_shore", {
        "kind": "hidden", "within": mc("stony_shore", "beach", "ocean", "cold_ocean", *TEMPERATE, "meadow", "taiga", "windswept_hills",
                                       "windswept_forest", "old_growth_pine_taiga"),
        "spacing": 1900, "size": [260, 380], "warp": 24, "not_tags": WILD, "parent_ground": True,
        "seat": {"lands": "minecraft:stony_shore", "beside": mc("ocean", "cold_ocean", "deep_ocean", "deep_cold_ocean"), "reach": 24, "low": 18}},
                     (0x7CCB55, 0x62B442), {"water_color": 0x4C8FF0, "water_fog_color": 0x0F3670}),
    "sea_stacks": ("Sea Stacks", "stony_shore", {
        "kind": "hidden", "within": mc("stony_shore", "beach", "ocean", "cold_ocean", "lukewarm_ocean"), "spacing": 1500, "size": [240, 340],
        "warp": 20, "not_tags": WILD, "parent_ground": True,
        "seat": {"lands": "minecraft:stony_shore", "beside": "#minecraft:is_ocean", "reach": 24, "low": 14}},
                   TURF, {"water_color": CLEAR[0], "water_fog_color": CLEAR[1]}),
    # 0.45.1, the waters. A river's own biome is only its deep middle; the shallows along it are the land's beside it, and the
    # reeds' ground reaches over the border into them (WaterGroundFeature).
    "reed_banks": ("Reed Banks", "river", {"kind": "part", "weight": 0.36, "parent_ground": True}, (0x7CC85A, 0x60B347),
                   {"water_color": 0x4C86DE, "water_fog_color": 0x10305C}),
    # A ring of coral needs a bed that is not too deep to build up from, and room round it.
    "atoll": ("Atoll", "warm_ocean", {
        "kind": "hidden", "within": mc("warm_ocean", "lukewarm_ocean", "deep_lukewarm_ocean"), "spacing": 3000, "size": [340, 400], "not_tags": WILD,
        "parent_ground": True, "seat": {"low": -38, "high": -12, "room": 130}},
              (0x7CCB52, 0x5DB33E), {"water_color": 0x4FA9F4, "water_fog_color": 0x124C88}),
}


def waters(pair, sky=None): return {"water_color": pair[0], "water_fog_color": pair[1], **({"sky_color": sky} if sky else {})}


# ---- 0.46.0: the cliffs and rivers of the lands that the game's own suit worst. A stony shore or a river by its tags, spawns and
# shape; its colours, climate and ground (parent_ground, ground_of: whose ground the pack's rules lay) are the land's behind it.
HOT_SKY, OWN_ROCK = 0x6EB1FF, [f"{MOD}:rock/"]
SUBS.update({
    "snow_cliffs": zone("Snowy Cliffs", "stony_shore", (0x94CF71, 0x66B054), (0.0, 0.5), waters(COLD_WATER, 0x7FA1FF), parent_ground=True),
    "red_cliffs": zone("Red Cliffs", "stony_shore", (0x9AC354, 0x81B73D), (2.0, 0), waters(SHORE_WATER, HOT_SKY), ground_of="minecraft:badlands", not_tags=OWN_ROCK),
    "sun_cliffs": zone("Sandstone Cliffs", "stony_shore", (0xA4D251, 0x7DB93C), (2.0, 0), waters(SHORE_WATER, HOT_SKY), ground_of="minecraft:desert"),
    "fern_cliffs": zone("Fern Cliffs", "stony_shore", (0x59B246, 0x45A636), (0.95, 0.9), waters(MILD_WATER, 0x77A8FF), parent_ground=True),
    "red_river": zone("Red River", "river", (0x9AC354, 0x81B73D), (2.0, 0), waters((0x4587EC, 0x0E3266), HOT_SKY), ground_of="minecraft:badlands", not_tags=OWN_ROCK),
    "sand_river": zone("Desert River", "river", (0x93CE58, 0x6CB443), (2.0, 0), waters((0x3F8CEE, 0x0C366A), HOT_SKY), ground_of="minecraft:desert"),
    "savanna_river": zone("Savanna River", "river", SAVANNAS["savanna_river"], (1.2, 0), {**SAVANNA_WATER, "sky_color": 0x73ACFF}),
    "jungle_river": zone("Jungle River", "river", (0x57B148, 0x44A437), (0.95, 0.9), waters((0x3C80E4, 0x0A2E5E), 0x77A8FF)),
})
# the red ones lie on the badlands' clay (surface.ROCKS)
SUB_ROCKS = {"terracotta": [land_id("red_cliffs"), land_id("red_river")]}

TREES = {}


def swims(kind, weight, least, most): return {"type": "minecraft:" + kind, "weight": weight, "minCount": least, "maxCount": most}


# What lives in the water of the landscapes that take a reach of sea: a stony shore, whose spawns they have, has none.
SEA_LIFE = {"water_ambient": [swims("cod", 12, 3, 6), swims("salmon", 8, 1, 5)], "water_creature": [swims("squid", 2, 1, 4), swims("dolphin", 1, 1, 2)]}
OPEN_SEA = ["chalk_cliffs", "sea_stacks"]
SPAWNS = {**{name: SEA_LIFE for name in OPEN_SEA}, "atoll": {"creature": [swims("turtle", 5, 2, 5)]}}

# ----------------------------------------------------------------------------------------------- features
GROUND, LOCAL, PLANTS, TOP = "raw_generation", "local_modifications", "vegetal_decoration", "top_layer_modification"
FEATURES = {}   # name -> (step, configured feature or an id, placement), in the order every one of these lands takes them


def feature(name, step, configured, placement):
    assert name not in FEATURES, name
    FEATURES[name] = (step, configured, placement)


def own(kind, config): return {"type": f"{MOD}:{kind}", "config": config}


def sand_bush(radius):
    """A low shrub whose foot stays in sand."""
    b = bush("oak", radius=radius)
    b["config"]["dirt_provider"] = simple("minecraft:sand")
    return b


REGIONS = [{"biomes": biomes, "land": land} for biomes, land in (
    ("minecraft:beach", "beach"), ("minecraft:snowy_beach", "snowy"), (land_id("shingle_beach"), "gravel"), (land_id("dune_shore"), "dunes"),
    ("minecraft:stony_shore", "shore"), (land_id("chalk_cliffs"), "chalk"), (land_id("sea_stacks"), "stacks"),
    *((land_id(k), k) for k in ("snow_cliffs", "red_cliffs", "sun_cliffs", "fern_cliffs")))]
# before anything else in a chunk, geodes and lakes too, so that all of them lie in the ground as it ends up
feature("coast_ground", GROUND, own("coast_ground", {"regions": REGIONS}), [])

# grey driftwood thrown up along the tide line: acacia's bark on every side, as the baobabs have it
feature("driftwood", PLANTS, own("fallen_log", {"log": simple("minecraft:acacia_wood"), "length": ints(3, 7), "moss": 0.0,
                                                "moss_block": simple("minecraft:moss_carpet")}), spots("r2") + [near_water(12, 4)])
feature("driftwood_few", PLANTS, own("fallen_log", {"log": simple("minecraft:acacia_wood"), "length": ints(3, 6), "moss": 0.0,
                                                    "moss_block": simple("minecraft:moss_carpet")}), spots("r7") + [near_water(12, 4)])
# palms lean over the beaches of warm seas and hot lands, in groves with open sand between
HOT = {"type": f"{MOD}:near_land", "biomes": f"#{MOD}:palm_shores", "reach": 72}
feature("beach_palms", PLANTS, T("date_palm"), spots(3, dense(0.5, 0.75, KIND)) + [near_water(16, 5), HOT])
# low salt-clipped shrubs in the lee of the dunes
feature("dune_scrub", PLANTS, one_of([(sand_bush(1), 5), (sand_bush(2), 3)], [survives(f"{MOD}:beach_grass")]),
        spots(3, dense(0.5, 0.8, GLADES)))
# a thorn bush here and there on the downs, bent small by the wind
feature("downs_scrub", PLANTS, one_of([(bush("oak", radius=1), 4), (bush("oak", radius=2), 3), (SCRUB["oak"], 2)], [survives("minecraft:oak_sapling")]),
        spots(1, dense(0.62, 0.86, GLADES)))
# a mossy cliff's top is a jungle's edge: palms leaning over it by ones and twos, shrubs behind them, hanging ferns down its face
feature("cliff_palms", PLANTS, T("jungle_palm"), spots(1, dense(0.45, 0.75, KIND, floor=0.05)))
feature("cliff_shrubs", PLANTS, one_of([(bush("jungle", radius=1), 4), (bush("jungle", radius=2), 3)], [survives("minecraft:jungle_sapling")]),
        spots(3, dense(0.3, 0.65, GLADES, floor=0.1)))
feature("cliff_ferns", PLANTS, L("gully_wall_ferns"), [count(9), IN_SQUARE, {"type": "minecraft:height_range", "height": {
    "type": "minecraft:uniform", "min_inclusive": {"absolute": 66}, "max_inclusive": {"absolute": 112}}}, BIOME])
# low dry scrub out of the wind on a sandstone cliff
feature("cliff_scrub", PLANTS, L("desert_scrub"), spots(1, dense(0.5, 0.8, MEADOW, floor=0.05)))
# the low growth of all of them, one run a chunk over its own columns, after everything that stands on more than one
feature("coast_plants", PLANTS, own("coast_plants", {"regions": REGIONS}), [])
# loose flint among the gravel, in Esoterra: Core's own block
feature("gravel_flint", TOP, own("surface_flint", {"block": "esoterra_core:loose_flint", "pieces": ints(2, 4), "spread": 4,
                                                    "ground": f"{MOD}:flint_ground"}), spots(1))

# ---- the waters (0.45.1)
WATERS = [{"biomes": biomes, "water": water} for biomes, water in (
    ("minecraft:river", "river"), ("minecraft:frozen_river", "frozen_river"), (land_id("reed_banks"), "reeds"),
    *((land_id(k), k) for k in ("red_river", "sand_river", "savanna_river", "jungle_river")),
    ([*mc("ocean", "deep_ocean"), *(land_id(n) for n in OPEN_SEA)], "mild_sea"), (mc("cold_ocean", "deep_cold_ocean"), "cold_sea"),
    (mc("frozen_ocean", "deep_frozen_ocean"), "frozen_sea"), (mc("lukewarm_ocean", "deep_lukewarm_ocean"), "lukewarm_sea"),
    ("minecraft:warm_ocean", "warm_sea"), (land_id("atoll"), "atoll"))]
feature("water_ground", GROUND, own("water_ground", {"regions": WATERS}), [])
SEABED = [IN_SQUARE, heightmap("OCEAN_FLOOR")]
# vanilla's coral trees, claws and tables, on the reefs only
feature("coral_gardens", PLANTS, "minecraft:warm_ocean_vegetation", [count(5), *SEABED, {"type": f"{MOD}:reef", "least": 0.45}, BIOME])
# date palms on an atoll's islets, with low shrubs under them
feature("islet_palms", PLANTS, T("date_palm"), spots(3, dense(0.42, 0.7, KIND)))
feature("islet_scrub", PLANTS, one_of([(sand_bush(1), 3), (sand_bush(2), 1)], [survives(f"{MOD}:beach_grass")]), spots(2, dense(0.5, 0.8, GLADES)))
feature("water_plants", PLANTS, own("water_plants", {"regions": WATERS}), [])
# what little of a river's own land stands dry: ferns by a jungle's, tall grass by a savanna's
feature("river_ferns", PLANTS, patch(weighted(("minecraft:fern", 4), ("minecraft:large_fern", 2), ("minecraft:grass", 2)), tries=40, xz=6, y=2), spots(5, dense(0.1, 0.5, LUSH, floor=0.4)))
feature("river_grass", PLANTS, patch(weighted(("minecraft:grass", 3), ("minecraft:tall_grass", 2)), tries=40, xz=6, y=2), spots(4, dense(0.2, 0.6, LUSH, floor=0.3)))

# ----------------------------------------------------------------------------------------------- the lands
COAST = ["coast_ground", "coast_plants"]
WATER = ["water_ground", "water_plants"]
LANDS = {**{"minecraft:" + k: ["coast_ground", *WATER] for k in (*RIVERS, *SHALLOW, *DEEP)},
         "minecraft:warm_ocean": ["coast_ground", *WATER, "coral_gardens"], "reed_banks": ["coast_ground", *WATER],
         "atoll": [*WATER, "coral_gardens", "islet_palms", "islet_scrub"],
         "minecraft:beach": [*COAST, "driftwood_few", "beach_palms"], "minecraft:snowy_beach": [*COAST, "driftwood_few"], "minecraft:stony_shore": COAST,
         "shingle_beach": [*COAST, "driftwood", "gravel_flint"], "dune_shore": [*COAST, "driftwood_few", "beach_palms", "dune_scrub"],
         "chalk_cliffs": [*COAST, *WATER, "downs_scrub"], "sea_stacks": [*COAST, *WATER],
         "snow_cliffs": COAST, "red_cliffs": COAST, "sun_cliffs": [*COAST, "cliff_scrub"], "fern_cliffs": [*COAST, "cliff_palms", "cliff_shrubs", "cliff_ferns"],
         "red_river": ["coast_ground", *WATER], "sand_river": ["coast_ground", *WATER], "savanna_river": ["coast_ground", *WATER, "river_grass"],
         "jungle_river": ["coast_ground", *WATER, "river_ferns"]}

# Vanilla's vegetation that Esoterra's replaces. WWOO's whole set goes too.
REPLACED = ["flower_default", "patch_grass_badlands", "seagrass_river", "seagrass_normal", "seagrass_cold", "seagrass_warm", "seagrass_deep",
            "seagrass_deep_cold", "seagrass_deep_warm", "kelp_cold", "kelp_warm", "sea_pickle", "warm_ocean_vegetation", "trees_water"]


def write_all(res_dir, write, tag):
    data = os.path.join(res_dir, "data", MOD)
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
        biome = zone_file(name, entry, SKY, MUSIC) if entry[2]["kind"] == "zone" else biome_file(name, entry, SKY, CLIMATE, MUSIC)
        biome["spawners"].update(SPAWNS.get(name, {}))
        write(os.path.join(data, "worldgen", "biome", name + ".json"), biome)
        names[f"biome.{MOD}.{name}"] = entry[0]
    for name, features in LANDS.items():
        by_step = {}
        for key in sorted(features, key=order.index):
            by_step.setdefault(steps[key], []).append(L(key))
        lands.append({"biomes": land_id(name), "features": by_step})
    # where the land behind a beach or the sea before it is warm enough for palms
    tag(MOD, "worldgen/biome", "palm_shores", ["minecraft:warm_ocean", "minecraft:lukewarm_ocean", "minecraft:deep_lukewarm_ocean", f"#{MOD}:family/dry",
                                               "#minecraft:is_jungle"])
    mods = os.path.join(data, "forge", "biome_modifier")
    # Immersive Weathering lays silt over a river's bed before ours goes down, but a chunk made later runs its own patches a few
    # blocks into this one's finished bed: dark strips of it lay along the chunks' borders
    write(os.path.join(mods, "coast_strip.json"), {"type": f"{MOD}:strip_features", "biomes": f"#{MOD}:family/coasts",
                                                  "namespaces": ["wythers"], "features": ["minecraft:" + f for f in REPLACED] + ["immersive_weathering:silt"]})
    # no spring breaks out of a pillar in the sea, or out of a white cliff
    write(os.path.join(mods, "coast_dry_strip.json"), {"type": f"{MOD}:strip_features", "biomes": [land_id(n) for n in OPEN_SEA],
                                                      "namespaces": [], "features": ["minecraft:spring_water"]})
    for name, ((grass, leaves), (water, through), more) in LOOKS.items():
        write(os.path.join(mods, f"coast_looks_{name}.json"), {
            "type": f"{MOD}:biome_looks", "biomes": "minecraft:" + name, "grass_color": grass, "foliage_color": leaves, "water_color": water,
            "water_fog_color": through, "sky_color": SKY[name], "fog_color": 0xC0D8FF, **more, "vanilla_sounds": True})
    # the sea's own music under water, its outline on a map
    for name in ("plays_underwater_music", "water_on_map_outlines"):
        tag("minecraft", "worldgen/biome", name, [land_id(n) for n in OPEN_SEA])
    return names, lands
