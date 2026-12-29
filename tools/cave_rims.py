"""The rims of the ways into the caves, land by land (0.45.8, Taran: "tune cave entrances to each biome so that caves fit
naturally into the landscape"; "desert sinkholes intentionally have some contrast").

Five tables, all read from the first entry whose biomes hold the ground (a sub-biome counts as its parent only through the
tags, so the entries name sub-biomes themselves):
  SOFT / SHEER  how much of a rim has slid into slopes (tags cave_rims/soft and cave_rims/sheer, UpperShapes.slumpFloor and
                bankFloor)
  GROUND        the sunken lanes and the sinkholes (world.surface.land.CaveRimFeature): what a lane's floor turns to close under its
                roof, and fallen rocks; all the rest is the land's own ground (0.48.9)
  CLIFFS        the caves in the hillsides (0.45.9 in the mountains, 0.48.1 in every land;
                world.surface.land.CliffCaveFeature): the land's soil that runs in under the brow, the loose rock of the bare
                mountains and a few boulders; FACES the rock the sides of every way in show
  POOLS         the swamps' pools (0.45.9, world.surface.land.SwampPoolFeature): their banks and shafts, and the trees raised
                over about half of them
  PLANTS        what grows round it (world.surface.land.CaveRimPlantsFeature): what hangs from its lips, clings to its
                walls and stands on an open way's floor
"""
import surface_temperate
from surface_temperate import GRANITE_PATCHES, LIMESTONE, MOD, MOSS, bs, floats, ints, simple, weighted
from surface_jungle import VERIDIUM, mossy_rock

IW = "immersive_weathering"


def mc(*names): return [f"minecraft:{n}" for n in names]
def ours(*names): return [f"{MOD}:{n}" for n in names]


# ----------------------------------------------------------------------------------------------- the lands, in kinds
JUNGLES = mc("jungle", "sparse_jungle", "bamboo_jungle") + ours("cloud_forest", "fern_gullies")
OAKS = mc("forest", "flower_forest") + ours("fernwood_dells", "forest_edge", "old_oakwood", "rootheave_wood")
BIRCHES = mc("birch_forest", "old_growth_birch_forest") + ours("birch_forest_edge", "birch_glades", "silverwood")
DARK = mc("dark_forest") + ours("dark_forest_edge", "deepwood")
FENS = mc("swamp", "mangrove_swamp") + ours("cypress_swamp", "reed_marsh", "mistfens")
CRAGS = mc("windswept_forest") + ours("deepslate_crags", "stone_forest")
TAIGAS = mc("taiga", "old_growth_spruce_taiga", "old_growth_pine_taiga") + ours(
    "ancient_pine_stands", "ancient_spruce_stands", "fir_highlands", "spruce_bogs", "steam_springs", "old_pine_springs", "old_spruce_springs")
SNOWY_WOODS = mc("snowy_taiga", "grove") + ours(
    "snowy_fir_highlands", "frost_woods", "winter_springs", "snowcap_taiga", "snowcap_grove", "snowcap_snowy_taiga",
    "snowcap_old_growth_spruce_taiga", "snowcap_old_growth_pine_taiga", "snowcap_windswept_forest", "snowy_windbent_pines")
SNOWFIELDS = mc("snowy_plains") + ours("pale_tundra", "tundra_edge", "frostglass_fields", "snowcap_meadow", "snowcap_cherry_grove")
CHERRIES = mc("cherry_grove") + ours("cherry_springs")
ALPS = mc("meadow") + ours("tarn_basins", "windbent_pines")
GRASSLANDS = mc("plains") + ours("oak_parkland", "prairie")
SAVANNAS = mc("savanna", "savanna_plateau") + ours("baobab_woodland", "high_steppe")
BADLANDS = mc("badlands", "eroded_badlands", "wooded_badlands") + ours("lone_monoliths")
# the mountains, whose ways in are caves in their cliffs
HILLS = mc("windswept_hills")
GRANITES = ours("granite_uplands")
DARK_CRAGS = mc("windswept_gravelly_hills") + ours("gravelly_crags")
COLUMNS = ours("basalt_columns", "peak_columns")
STONY = mc("stony_peaks") + ours("stony_scree", "andesite_highlands")
WHITE_PEAKS = mc("snowy_slopes", "frozen_peaks", "jagged_peaks") + ours(
    "scree_slopes", "frozen_scree", "jagged_scree", "jagged_highlands", "snowy_springs", "snowy_windbent_pines", "snowcap_snowy_slopes",
    "snowcap_frozen_peaks", "snowcap_jagged_peaks", "snowcap_stony_peaks", "snowcap_windswept_hills", "snowcap_windswept_gravelly_hills")
ICE_FIELDS = mc("ice_spikes") + ours("spiked_frostglass", "snowcap_ice_spikes")

SHEER = ours("karst_fields", "boulder_downs", "stone_forest", "deepslate_crags", "veridium_crags", "rocky_desert", "windbent_pines", "tarn_basins",
             "calcite_terraces", "lone_monoliths") + ["#minecraft:is_badlands"]
SOFT = mc("plains", "sunflower_plains", "meadow", "savanna", "savanna_plateau", "snowy_plains", "desert", "swamp", "mangrove_swamp",
          "cherry_grove", "birch_forest", "flower_forest") + ours("prairie")

# ----------------------------------------------------------------------------------------------- the ground
# (0.48.9, Taran: "I think that they still look like placed features rather than part of the landscape and some of them have different
# ground cover than what's around them") The land's own ground lies in every way in, and nothing here takes its place under the open
# sky. What is left to say of each land is what its ground turns to in the shade, and what stone lies fallen there.
CARPET = simple("minecraft:moss_carpet")


def boulder(block, radius=(1, 2), moss=0.0, moss_block=CARPET, sink=0.52, ground=None):
    """Rocks that came down long ago: most of them lies in the ground. Each is of one stone (see drifts), not a mix of blocks."""
    return {"block": block, "radius": ints(*radius), "flatten": floats(0.6, 1.0), "sink": sink, "moss": moss, "moss_block": moss_block,
            **({"ground": ground} if ground else {})}


def drifts(seed, wide, *blocks):
    """These blocks in patches some {wide} blocks across, one running over into the next in the order given (vanilla's noise_provider):
    ground a player can read, where a weighted pick is a chequer of single blocks (0.48.1). A block named again takes more room; the first
    and the last lie in the rarest spots."""
    return {"type": "minecraft:noise_provider", "seed": seed, "noise": {"firstOctave": 0, "amplitudes": [1.0]}, "scale": round(0.55 / wide, 3),
            "states": [bs(b if ":" in b else f"minecraft:{b}") for b in blocks]}


GREY_ROCKS = boulder(drifts(9141, 11, "stone", "stone", "andesite"), moss=0.12)
MOSSY_ROCKS = boulder(drifts(9142, 11, "stone", "stone", "andesite"), moss=0.4)
SNOWY_ROCKS = boulder(drifts(9143, 11, "stone", "stone", "andesite"), moss=0.7, moss_block=simple("minecraft:snow", layers="1"))
GRANITE_ROCKS = boulder(drifts(9144, 11, "granite", "granite", "granite", "andesite"), (1, 3))
PALE_ROCKS = boulder(drifts(9145, 11, "diorite", "diorite", "calcite"))
DARK_ROCKS = boulder(drifts(9146, 9, "deepslate", "deepslate", "cobbled_deepslate"), moss=0.12)
SAND_ROCKS = boulder(simple("minecraft:sandstone"), ground=f"{MOD}:dry_soil")

# The rock the lands bare on their own steep slopes (steep_ground in surface_temperate.py and surface_jungle.py), where it is
# another than what lies under their soil: the sides of a way in show the same.
FACES = [
    {"biomes": ours("karst_fields"), "rock": LIMESTONE},
    {"biomes": f"#{MOD}:rock/granite", "rock": GRANITE_PATCHES},
    {"biomes": f"#{MOD}:rock/diorite", "rock": simple("minecraft:diorite")},
    {"biomes": f"#{MOD}:rock/veridium", "rock": VERIDIUM},
    {"biomes": JUNGLES, "rock": mossy_rock(7121, ("minecraft:stone", "minecraft:stone", "minecraft:andesite"))},
]


def ground(biomes, damp=None, rocks=None, fallen=0.0):
    """damp: what a sunken lane's floor turns to close under its roof; rocks: boulders on its floor and on a sinkhole's slumped slopes."""
    e = {"biomes": biomes}
    if damp: e["damp"] = damp
    if rocks: e.update(boulder=rocks, boulders=fallen)
    return e


MOSS_FLOOR = drifts(9105, 4, "rooted_dirt", "moss_block", "moss_block", "moss_block", "dirt")
NEEDLE_FLOOR = drifts(9112, 4, "podzol", "moss_block", "moss_block", "podzol", "podzol")
GROUND = [
    # ---- woods over the Root Vaults
    ground(JUNGLES + ours("veridium_crags", "fernwood_dells"), MOSS_FLOOR, MOSSY_ROCKS, 0.3),
    ground(OAKS + BIRCHES + CHERRIES, MOSS_FLOOR, MOSSY_ROCKS, 0.16),
    ground(ours("calcite_terraces") + mc("flower_forest"), MOSS_FLOOR, PALE_ROCKS, 0.16),
    ground(DARK, NEEDLE_FLOOR, MOSSY_ROCKS, 0.22),
    ground(FENS, drifts(9114, 3, "mud", "moss_block", "mud", "mud")),
    ground(ours("deepslate_crags"), NEEDLE_FLOOR, DARK_ROCKS, 0.3),
    ground(SNOWY_WOODS, drifts(9116, 4, "snow_block", "snow_block", f"{MOD}:frost_moss", f"{MOD}:frost_moss"), SNOWY_ROCKS, 0.25),
    ground(CRAGS + TAIGAS + ours("frostmoor"), NEEDLE_FLOOR, MOSSY_ROCKS, 0.25),
    # ---- open grass over the sinkholes
    ground(ours("karst_fields"), rocks=boulder(LIMESTONE), fallen=0.25),
    ground(ours("boulder_downs"), rocks=GRANITE_ROCKS, fallen=0.35),
    ground(mc("sunflower_plains"), rocks=GRANITE_ROCKS, fallen=0.12),
    ground(ours("pale_heath"), rocks=PALE_ROCKS, fallen=0.2),
    ground(ALPS + GRASSLANDS + SAVANNAS, rocks=GREY_ROCKS, fallen=0.15),
    ground(SNOWFIELDS, rocks=SNOWY_ROCKS, fallen=0.18),
    ground(ours("savanna_wetland")),
    # ---- the dry lands keep their contrast: sand running down to the green in the hollow
    ground(mc("desert") + ours("rocky_desert", "thorn_scrub", "dune_sea", "oasis"), rocks=SAND_ROCKS, fallen=0.16),
    ground(BADLANDS, rocks=boulder(drifts(9147, 11, "red_sandstone", "red_sandstone", "terracotta"), ground=f"{MOD}:dry_soil"), fallen=0.16),
]


# ----------------------------------------------------------------------------------------------- the caves in the hillsides
SCREE = f"{MOD}:scree"


def cliffs(biomes, soil=None, scree=(), loose=0.0, rocks=None, fallen=0.0):
    """soil: what of the land's own ground lies in the shade under the brow, in patches that run out on the cave's floor (none under
    snow, which the wind blows in instead); scree: the loose rock of the bare mountains from the finest to the coarsest, over a share
    {loose} of the rubble and the slope before a mouth; rocks: boulders half sunk at the foot of its sides (0.48.9: the land's own
    turf lies on all the rest, where a list of blocks for each land lay before)."""
    e = {"biomes": biomes}
    if soil: e["soil"] = soil
    if scree: e.update(scree=[bs(b) for b in scree], loose=loose)
    if rocks: e.update(boulder={**rocks, "ground": SCREE}, boulders=fallen)
    return e


EARTH = lambda seed: drifts(seed, 3.5, "coarse_dirt", "dirt", "dirt", "dirt", "rooted_dirt", "rooted_dirt")
NEEDLES = lambda seed: drifts(seed, 3.5, "coarse_dirt", "podzol", "podzol", "podzol", "dirt", "rooted_dirt")
STONY_EARTH = lambda seed: drifts(seed, 3.5, "gravel", "coarse_dirt", "coarse_dirt", "dirt", "dirt")
CLIFFS = [
    # ---- the bare mountains: loose rock on the slopes, gravel on the floors, snow blown into the high ones
    cliffs(HILLS, STONY_EARTH(9201), mc("gravel", "cobblestone", "stone", "andesite"), 0.7, GREY_ROCKS, 0.3),
    cliffs(GRANITES, STONY_EARTH(9202), mc("gravel", "granite", "granite", "andesite"), 0.7, GRANITE_ROCKS, 0.35),
    cliffs(DARK_CRAGS, drifts(9203, 3, "gravel", "gravel", "gravel", "cobbled_deepslate"), mc("gravel", "gravel", "cobbled_deepslate", "deepslate"), 0.8,
           DARK_ROCKS, 0.35),
    cliffs(COLUMNS, drifts(9204, 3, "blackstone", "gravel", "gravel", "blackstone"), mc("gravel", "blackstone", "basalt", "smooth_basalt"), 0.7,
           boulder(simple("minecraft:smooth_basalt")), 0.3),
    cliffs(STONY, drifts(9205, 3, "gravel", "gravel", "gravel", "cobblestone"), mc("gravel", "gravel", "cobblestone", "andesite", "stone"), 0.85,
           {**GREY_ROCKS, "radius": ints(1, 3), "moss": 0.0}, 0.35),
    cliffs(WHITE_PEAKS, None, mc("gravel", "cobblestone", "andesite", "stone"), 0.5, {**SNOWY_ROCKS, "radius": ints(1, 3)}, 0.3),
    cliffs(ICE_FIELDS, None, mc("gravel", "cobblestone", "stone", "packed_ice"), 0.35, boulder(simple("minecraft:packed_ice")), 0.25),
    # ---- the hillsides of every other land (0.48.1): their own soil runs in under the brow
    cliffs(JUNGLES + ours("veridium_crags", "fern_cliffs"), drifts(9206, 3.5, "moss_block", "rooted_dirt", "dirt", "dirt", "mud"), rocks=MOSSY_ROCKS, fallen=0.3),
    cliffs(OAKS + BIRCHES + CHERRIES + ours("calcite_terraces"), EARTH(9207), rocks=GREY_ROCKS, fallen=0.22),
    cliffs(DARK, NEEDLES(9209), rocks=MOSSY_ROCKS, fallen=0.28),
    cliffs(ours("deepslate_crags"), drifts(9211, 3.5, "gravel", "podzol", "podzol", "coarse_dirt"), mc("gravel", "gravel", "cobbled_deepslate", "deepslate"), 0.5,
           DARK_ROCKS, 0.35),
    cliffs(CRAGS, NEEDLES(9212), mc("gravel", "cobblestone", "stone", "andesite"), 0.5, GREY_ROCKS, 0.35),
    cliffs(TAIGAS + ours("frostmoor"), NEEDLES(9213), rocks=MOSSY_ROCKS, fallen=0.28),
    cliffs(SNOWY_WOODS + SNOWFIELDS + mc("snowy_beach") + ours("snow_cliffs", "snowcap_snowy_plains"), rocks=SNOWY_ROCKS, fallen=0.25),
    cliffs(ours("karst_fields"), EARTH(9214), rocks=boulder(LIMESTONE), fallen=0.3),
    cliffs(ours("boulder_downs"), STONY_EARTH(9215), rocks=GRANITE_ROCKS, fallen=0.4),
    cliffs(ours("pale_heath", "chalk_cliffs") + mc("flower_forest"), EARTH(9216), rocks=PALE_ROCKS, fallen=0.25),
    cliffs(ALPS + GRASSLANDS + mc("sunflower_plains"), EARTH(9217), rocks=GREY_ROCKS, fallen=0.22),
    cliffs(SAVANNAS + mc("windswept_savanna") + ours("savanna_wetland"), drifts(9218, 3.5, "gravel", "coarse_dirt", "coarse_dirt", "dirt", "dirt"),
           rocks=GREY_ROCKS, fallen=0.28),
    # the dry lands: sand blown in over the floors
    cliffs(mc("desert") + ours("rocky_desert", "dune_sea", "oasis", "sun_cliffs", "sand_river", "thorn_scrub"), simple("minecraft:sand"),
           rocks=SAND_ROCKS, fallen=0.25),
    cliffs(BADLANDS + ours("red_cliffs", "red_river", "scoria_canyons"), simple("minecraft:red_sand"),
           rocks=boulder(drifts(9148, 11, "red_sandstone", "red_sandstone", "terracotta")), fallen=0.25),
    cliffs(mc("mushroom_fields") + ours("glowcap_isles", "lantern_lake"), drifts(9220, 3.5, "dirt", "mycelium", "mycelium", "dirt"), rocks=MOSSY_ROCKS, fallen=0.2),
    # any land not named
    cliffs("#minecraft:is_overworld", EARTH(9221), rocks=GREY_ROCKS, fallen=0.22),
]


# ----------------------------------------------------------------------------------------------- the swamps' pools
def pools(biomes, trees, bank, bed, wall, walled, rocks=None, fallen=0.0, knee=None):
    """trees: the kinds that stand over them, named again for a greater share; bed: what lies on the shaft's ledges."""
    e = {"biomes": biomes, "trees": [f"{MOD}:tree/{t}" for t in trees], "bank": bank, "bed": bed, "wall": wall, "walled": walled,
         "roots": weighted(("minecraft:muddy_mangrove_roots", 3), ("minecraft:rooted_dirt", 2))}
    if rocks: e.update(boulder=rocks, boulders=fallen)
    if knee: e["knee"] = knee
    return e


def patchy(seed, most, other, threshold=0.1, wide=3.0, mixed=0.92):
    """other in patches some {wide} blocks across through the rest (vanilla's noise_threshold_provider): few blocks stand alone in it."""
    return {"type": "minecraft:noise_threshold_provider", "seed": seed, "noise": {"firstOctave": 0, "amplitudes": [1.0]},
            "scale": round(0.55 / wide, 3), "threshold": threshold, "high_chance": mixed, "default_state": bs(most), "low_states": [bs(most)], "high_states": [bs(other)]}


MUDDY = patchy(9041, "minecraft:mud", "minecraft:moss_block")
SILT = {**patchy(9042, "minecraft:mud", "minecraft:moss_block", 0.05), "low_states": [bs("minecraft:mud")] * 4 + [bs("minecraft:clay")]}
POOL_WALL = patchy(9043, "minecraft:mossy_cobblestone", "minecraft:moss_block", 0.0)
# low and worn round, most of them under moss
POOL_ROCKS = {**boulder(weighted(("minecraft:mossy_cobblestone", 6), ("minecraft:stone", 1), ("minecraft:cobblestone", 1)), (1, 2), moss=0.5, moss_block=MOSS, sink=0.45),
              "flatten": floats(0.5, 0.75), "ground": f"{MOD}:cypress_soil"}
POOLS = [
    pools(ours("cypress_swamp"), ["pool_cypress"], MUDDY, SILT, POOL_WALL, 0.42, POOL_ROCKS, 0.2, simple(f"{MOD}:cypress_knee")),
    pools(ours("mistfens"), ["pool_willow", "pool_willow", "pool_cypress"], MUDDY, SILT, POOL_WALL, 0.42, POOL_ROCKS, 0.2),
    pools(ours("reed_marsh"), ["pool_snag", "pool_willow"], MUDDY, SILT, POOL_WALL, 0.36, POOL_ROCKS, 0.24),
    pools(mc("mangrove_swamp"), ["pool_mangrove"], MUDDY, SILT, POOL_WALL, 0.36, POOL_ROCKS, 0.16),
    pools(mc("swamp"), ["pool_oak", "pool_oak", "pool_willow"], MUDDY, SILT, POOL_WALL, 0.36, POOL_ROCKS, 0.24),
]


# ----------------------------------------------------------------------------------------------- the plants
def hangs(tip, body=None, length=1, weight=1, soil=False):
    e = {"tip": tip if isinstance(tip, dict) else bs(tip), "length": length if isinstance(length, int) else ints(*length), "weight": weight}
    if body: e["body"] = bs(body)
    if soil: e["soil"] = True
    return e


ROOTS = lambda w: hangs("minecraft:hanging_roots", weight=w, soil=True)
GRASS = lambda w, longest=5: hangs(f"{MOD}:trailing_grass", f"{MOD}:trailing_grass_plant", (1, longest), w)
WEEPING_IVY = lambda w: hangs(f"{MOD}:weeping_ivy", f"{MOD}:weeping_ivy_plant", (1, 4), w)
HANGING_MOSS = lambda w: hangs(f"{MOD}:hanging_moss", f"{MOD}:hanging_moss_plant", (1, 4), w)
ICICLES = lambda w: hangs(f"{IW}:icicle", length=(1, 3), weight=w)
IVY, WALL_MOSS, VINES, HOARFROST = bs(f"{IW}:ivy"), bs(f"{IW}:moss"), bs("minecraft:vine"), bs(f"{MOD}:hoarfrost")


def plants(biomes, hang=0.0, kinds=(), clings=0.0, cling=None, planted=0.0, floor=None):
    e = {"biomes": biomes}
    if kinds: e.update(hangs=list(kinds), hang=hang)
    if cling: e.update(cling=cling, clings=clings)
    if floor: e.update(floor=floor, planted=planted)
    return e


PLANTS = [
    plants(JUNGLES + ours("veridium_crags", "fern_cliffs"), 0.4, [ROOTS(3), WEEPING_IVY(3)], 0.4, VINES, 0.5,
           weighted(("minecraft:fern", 5), ("minecraft:large_fern", 3), ("minecraft:moss_carpet", 3), ("minecraft:grass", 2))),
    plants(ours("fernwood_dells"), 0.35, [ROOTS(4), WEEPING_IVY(2)], 0.35, WALL_MOSS, 0.55,
           weighted(("minecraft:fern", 6), ("minecraft:large_fern", 3), ("minecraft:moss_carpet", 3))),
    plants(OAKS, 0.32, [ROOTS(4), WEEPING_IVY(1), GRASS(2, 3)], 0.25, IVY, 0.35,
           weighted(("minecraft:fern", 4), ("minecraft:grass", 4), ("minecraft:large_fern", 1), ("minecraft:moss_carpet", 2))),
    plants(BIRCHES + ours("calcite_terraces"), 0.3, [ROOTS(3), GRASS(3, 3)], 0.16, IVY, 0.35,
           weighted(("minecraft:fern", 3), ("minecraft:grass", 5), ("minecraft:lily_of_the_valley", 1), ("minecraft:moss_carpet", 1))),
    plants(DARK, 0.36, [ROOTS(5), WEEPING_IVY(2)], 0.35, WALL_MOSS, 0.35,
           weighted(("minecraft:fern", 4), ("minecraft:moss_carpet", 3), ("minecraft:brown_mushroom", 1), ("minecraft:large_fern", 1))),
    plants(FENS, 0.45, [HANGING_MOSS(4), ROOTS(3)], 0.3, WALL_MOSS, 0.3, weighted(("minecraft:fern", 2), (f"{MOD}:sedge", 3), ("minecraft:moss_carpet", 3))),
    plants(CHERRIES, 0.3, [ROOTS(3), GRASS(3, 3)], 0.15, IVY, 0.5, surface_temperate.HEATHER),
    plants(ours("frostmoor"), 0.28, [ROOTS(4), GRASS(2, 3)], 0.25, WALL_MOSS, 0.5, surface_temperate.HEATHER),
    plants(SNOWY_WOODS, 0.36, [ICICLES(4), ROOTS(2)], 0.3, HOARFROST, 0.25, weighted((f"{IW}:frosty_fern", 4), (f"{IW}:frosty_grass", 3))),
    plants(CRAGS + TAIGAS, 0.28, [ROOTS(5), GRASS(1, 2)], 0.3, WALL_MOSS, 0.45,
           weighted(("minecraft:fern", 6), ("minecraft:large_fern", 2), ("minecraft:moss_carpet", 2), ("minecraft:brown_mushroom", 1))),
    plants(SNOWFIELDS + ours("snow_cliffs", "snowcap_snowy_plains"), 0.34, [ICICLES(1)], 0.3, HOARFROST),
    # the plains' pits, hung as they were since 0.18.6: grass trails in all of them, ivy in half
    plants(ALPS + GRASSLANDS + mc("sunflower_plains") + ours("karst_fields", "boulder_downs", "pale_heath", "chalk_cliffs"), 0.4, [GRASS(3), ROOTS(1)], 0.38, IVY, 0.35,
           weighted(("minecraft:grass", 4), ("minecraft:fern", 2))),
    plants(SAVANNAS + mc("windswept_savanna") + ours("savanna_wetland", "thorn_scrub"), 0.3, [GRASS(2), ROOTS(2)], 0.35, IVY),
    # the caves in the cliffs: turf and moss trail in from the hills, ice hangs in the cold ones
    plants(HILLS + GRANITES + DARK_CRAGS, 0.3, [GRASS(3, 4), ROOTS(2)], 0.4, WALL_MOSS, 0.4,
           weighted(("minecraft:fern", 5), ("minecraft:grass", 3), ("minecraft:moss_carpet", 3))),
    plants(STONY + COLUMNS + mc("stony_shore"), 0.16, [GRASS(1, 3)], 0.2, WALL_MOSS, 0.16, weighted(("minecraft:grass", 3), ("minecraft:fern", 2))),
    plants(WHITE_PEAKS + ICE_FIELDS, 0.42, [hangs(f"{IW}:icicle", length=(1, 4))], 0.25, HOARFROST),
]
