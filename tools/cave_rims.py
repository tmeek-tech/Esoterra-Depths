"""The rims of the ways into the caves, land by land (0.45.8, Taran: "tune cave entrances to each biome so that caves fit
naturally into the landscape"; "desert sinkholes intentionally have some contrast").

Five tables, all read from the first entry whose biomes hold the ground (a sub-biome counts as its parent only through the
tags, so the entries name sub-biomes themselves):
  SOFT / SHEER  how much of a rim has slid into slopes (tags cave_rims/soft and cave_rims/sheer, UpperShapes.slumpFloor and
                bankFloor)
  GROUND        what the rim is made of (world.surface.land.CaveRimFeature): outcrops of the land's rock, bare soil, the
                damp floor of an open way, fallen rocks
  CLIFFS        the caves in the mountains' cliffs (0.45.9, world.surface.land.CliffCaveFeature): their scree, the boulders at
                its foot and the floors the weather reaches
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
MOSSY = weighted(("minecraft:moss_block", 3), ("minecraft:mossy_cobblestone", 2))
SNOW = simple("minecraft:snow_block")
NO_MOSS = simple("minecraft:moss_carpet")


def boulder(block, radius=(1, 2), moss=0.0, moss_block=MOSS, sink=0.4, ground=None):
    return {"block": block, "radius": ints(*radius), "flatten": floats(0.6, 1.0), "sink": sink, "moss": moss, "moss_block": moss_block,
            **({"ground": ground} if ground else {})}


MOSSY_ROCKS = boulder(weighted(("minecraft:mossy_cobblestone", 3), ("minecraft:stone", 3), ("minecraft:cobblestone", 1)), moss=0.45)
GREY_ROCKS = boulder(weighted(("minecraft:stone", 4), ("minecraft:andesite", 2), ("minecraft:cobblestone", 1)), moss=0.15)
SNOWY_ROCKS = boulder(weighted(("minecraft:stone", 4), ("minecraft:andesite", 1)), moss=0.8, moss_block=simple("minecraft:snow", layers="1"))
FOREST_SOIL = weighted(("minecraft:rooted_dirt", 3), ("minecraft:coarse_dirt", 3), ("minecraft:podzol", 1))
NEEDLE_SOIL = weighted(("minecraft:podzol", 5), ("minecraft:coarse_dirt", 3), ("minecraft:gravel", 1))


def ground(biomes, outcrops, rise=1.0, rock=None, cap=None, capped=0.0, soil=None, bare=0.0, damp=None, rocks=None, fallen=0.0, thick=1):
    e = {"biomes": biomes, "outcrops": outcrops, "rise": rise}
    if rock: e["rock"] = rock
    if cap: e.update(cap=cap, capped=capped)
    if soil: e.update(soil=soil, bare=bare, **({"thick": thick} if thick > 1 else {}))
    if damp: e["damp"] = damp
    if rocks: e.update(boulder=rocks, boulders=fallen)
    return e


MOSS_FLOOR = weighted(("minecraft:moss_block", 5), ("minecraft:rooted_dirt", 1))
GROUND = [
    # ---- woods over the Root Vaults: the forest floor worn to roots and leaf mould, mossy rock breaking out of the banks
    ground(JUNGLES, 0.5, 1.1, mossy_rock(7121, ("minecraft:stone", "minecraft:stone", "minecraft:andesite")), MOSSY, 0.6,
           weighted(("minecraft:rooted_dirt", 3), ("minecraft:moss_block", 3), ("minecraft:mud", 1)), 0.3, MOSS_FLOOR, MOSSY_ROCKS, 0.45),
    ground(ours("veridium_crags"), 0.6, 1.2, VERIDIUM, MOSSY, 0.4, weighted(("minecraft:moss_block", 3), ("minecraft:rooted_dirt", 2)), 0.25,
           MOSS_FLOOR, boulder(VERIDIUM, moss=0.4), 0.4),
    ground(ours("fernwood_dells"), 0.35, 0.9, None, MOSSY, 0.75, weighted(("minecraft:moss_block", 3), ("minecraft:rooted_dirt", 3), ("minecraft:podzol", 1)),
           0.45, MOSS_FLOOR, MOSSY_ROCKS, 0.4),
    ground(mc("flower_forest"), 0.25, 0.9, simple("minecraft:diorite"), MOSSY, 0.3, FOREST_SOIL, 0.2, MOSS_FLOOR,
           boulder(weighted(("minecraft:diorite", 4), ("minecraft:calcite", 1)), moss=0.3), 0.2),
    ground(OAKS, 0.32, 1.0, None, MOSSY, 0.45, FOREST_SOIL, 0.36, MOSS_FLOOR, MOSSY_ROCKS, 0.3),
    ground(ours("calcite_terraces"), 0.5, 0.8, weighted(("minecraft:calcite", 4), ("minecraft:diorite", 1)), None, 0, None, 0, MOSS_FLOOR,
           boulder(simple("minecraft:calcite")), 0.25),
    ground(BIRCHES, 0.32, 0.9, GRANITE_PATCHES, MOSSY, 0.25, weighted(("minecraft:rooted_dirt", 2), ("minecraft:coarse_dirt", 3)), 0.2, MOSS_FLOOR,
           boulder(weighted(("minecraft:granite", 3), ("minecraft:stone", 2)), moss=0.25), 0.2),
    ground(DARK, 0.36, 1.0, None, MOSSY, 0.5, weighted(("minecraft:podzol", 4), ("minecraft:rooted_dirt", 3), ("minecraft:coarse_dirt", 1)), 0.5,
           weighted(("minecraft:moss_block", 3), ("minecraft:podzol", 2)), MOSSY_ROCKS, 0.35),
    ground(FENS, 0.0, 0, None, None, 0, weighted(("minecraft:mud", 5), ("minecraft:rooted_dirt", 1)), 0.6,
           weighted(("minecraft:mud", 3), ("minecraft:moss_block", 2))),
    ground(CHERRIES, 0.42, 1.0, None, MOSSY, 0.3, weighted(("minecraft:rooted_dirt", 2), ("minecraft:coarse_dirt", 1)), 0.15, MOSS_FLOOR,
           boulder(weighted(("minecraft:andesite", 3), ("minecraft:stone", 2)), moss=0.35), 0.25),
    # ---- needle woods: podzol and coarse earth, mossy erratics; under snow the rocks wear caps of it
    ground(ours("deepslate_crags"), 0.72, 1.3, weighted(("minecraft:deepslate", 4), ("minecraft:cobbled_deepslate", 1)), MOSSY, 0.12, NEEDLE_SOIL, 0.25,
           MOSS_FLOOR, boulder(weighted(("minecraft:deepslate", 3), ("minecraft:cobbled_deepslate", 2)), moss=0.15), 0.4),
    ground(CRAGS, 0.62, 1.2, None, MOSSY, 0.2, NEEDLE_SOIL, 0.35, MOSS_FLOOR, GREY_ROCKS, 0.4),
    ground(SNOWY_WOODS, 0.5, 1.0, None, SNOW, 0.6, weighted(("minecraft:snow_block", 8), ("minecraft:podzol", 1), ("minecraft:coarse_dirt", 1)), 0.6,
           weighted(("minecraft:snow_block", 3), (f"{MOD}:frost_moss", 2)), SNOWY_ROCKS, 0.35),
    ground(TAIGAS, 0.4, 1.0, None, MOSSY, 0.45, NEEDLE_SOIL, 0.5, weighted(("minecraft:moss_block", 3), ("minecraft:podzol", 3)), MOSSY_ROCKS, 0.4),
    # ---- open grass over the sinkholes: turf slumping in, a few ledges of the rock under it
    ground(ours("karst_fields"), 0.72, 1.0, LIMESTONE, None, 0, weighted(("minecraft:rooted_dirt", 1), ("minecraft:coarse_dirt", 1)), 0.12, None,
           boulder(LIMESTONE), 0.3),
    ground(ours("boulder_downs"), 0.6, 1.4, GRANITE_PATCHES, None, 0, weighted(("minecraft:coarse_dirt", 3), ("minecraft:gravel", 1)), 0.2, None,
           boulder(weighted(("minecraft:granite", 6), ("minecraft:andesite", 1)), (1, 3)), 0.5),
    ground(ours("pale_heath"), 0.45, 0.8, weighted(("minecraft:diorite", 4), ("minecraft:calcite", 1)), None, 0, simple("minecraft:coarse_dirt"), 0.22, None,
           boulder(weighted(("minecraft:diorite", 4), ("minecraft:calcite", 1))), 0.3),
    ground(mc("sunflower_plains"), 0.3, 0.9, GRANITE_PATCHES, None, 0, weighted(("minecraft:coarse_dirt", 3), ("minecraft:rooted_dirt", 2)), 0.22, None,
           boulder(weighted(("minecraft:granite", 3), ("minecraft:stone", 2))), 0.2),
    ground(ALPS, 0.5, 1.1, None, MOSSY, 0.12, weighted(("minecraft:coarse_dirt", 2), ("minecraft:gravel", 1)), 0.14, MOSS_FLOOR,
           boulder(weighted(("minecraft:andesite", 3), ("minecraft:stone", 3)), moss=0.15), 0.35),
    ground(GRASSLANDS, 0.32, 0.9, None, MOSSY, 0.12, weighted(("minecraft:coarse_dirt", 3), ("minecraft:rooted_dirt", 3)), 0.24, None, GREY_ROCKS, 0.22),
    ground(ours("savanna_wetland"), 0.28, 0.7, None, None, 0, weighted(("minecraft:mud", 3), ("minecraft:coarse_dirt", 2)), 0.4, None),
    ground(SAVANNAS, 0.34, 0.9, None, None, 0, weighted(("minecraft:coarse_dirt", 6), ("minecraft:gravel", 1)), 0.5, None,
           boulder(weighted(("minecraft:stone", 4), ("minecraft:andesite", 1))), 0.25),
    # the moor's peat and lichened rock; the thorn scrub's ledges are the sandstone that its sand comes from
    ground(ours("frostmoor"), 0.5, 1.0, None, MOSSY, 0.3, weighted(("minecraft:coarse_dirt", 3), ("minecraft:podzol", 2), ("minecraft:gravel", 1)), 0.3,
           weighted(("minecraft:moss_block", 3), ("minecraft:podzol", 2)), boulder(weighted(("minecraft:stone", 4), ("minecraft:andesite", 2)), moss=0.35), 0.35),
    ground(ours("thorn_scrub"), 0.5, 1.0, weighted(("minecraft:sandstone", 5), ("minecraft:smooth_sandstone", 1)), rocks=boulder(
        weighted(("minecraft:sandstone", 4), ("minecraft:smooth_sandstone", 1)), (1, 2), ground=f"{MOD}:dry_soil"), fallen=0.3),
    ground(SNOWFIELDS, 0.78, 0.7, None, SNOW, 0.85, SNOW, 1.0, None, SNOWY_ROCKS, 0.3, thick=4),
    # ---- the dry lands keep their contrast: ledges of sandstone, sand running in between them, the green down in the hollow
    ground(ours("rocky_desert"), 0.62, 1.1, weighted(("minecraft:sandstone", 5), ("minecraft:smooth_sandstone", 1)), rocks=boulder(
        weighted(("minecraft:sandstone", 4), ("minecraft:smooth_sandstone", 1)), (1, 2), ground=f"{MOD}:dry_soil"), fallen=0.4),
    ground(mc("desert"), 0.36, 0.9, weighted(("minecraft:sandstone", 5), ("minecraft:smooth_sandstone", 1)), rocks=boulder(
        weighted(("minecraft:sandstone", 4), ("minecraft:smooth_sandstone", 1)), (1, 2), ground=f"{MOD}:dry_soil"), fallen=0.22),
    ground(ours("dune_sea", "oasis"), 0.12, 0.6, simple("minecraft:sandstone")),
    ground(BADLANDS, 0.45, 1.0, rocks=boulder(weighted(("minecraft:red_sandstone", 3), ("minecraft:terracotta", 2)), (1, 2), ground=f"{MOD}:dry_soil"),
           fallen=0.25),
]


# ----------------------------------------------------------------------------------------------- the caves in the cliffs
SCREE = f"{MOD}:scree"


def cliffs(biomes, scree, settled=None, settles=0.0, rocks=None, fallen=0.0, floor=None, floored=0.0):
    """scree: the loose rock from the finest to the coarsest; settled: what lies in it over a share of it."""
    e = {"biomes": biomes, "scree": [bs(b) for b in scree]}
    if settled: e.update(settled=settled, settles=settles)
    if rocks: e.update(boulder={**rocks, "ground": SCREE}, boulders=fallen)
    if floor: e.update(floor=floor, floored=floored)
    return e


TURF = weighted(("minecraft:grass_block", 4), ("minecraft:coarse_dirt", 2))
CLIFFS = [
    cliffs(HILLS, mc("gravel", "cobblestone", "stone", "andesite"), TURF, 0.36, GREY_ROCKS, 0.4,
           weighted(("minecraft:gravel", 3), ("minecraft:moss_block", 3), ("minecraft:coarse_dirt", 2)), 0.6),
    cliffs(GRANITES, mc("gravel", "granite", "granite", "andesite"), TURF, 0.36, boulder(weighted(("minecraft:granite", 6), ("minecraft:andesite", 1)), (1, 3)), 0.4,
           weighted(("minecraft:gravel", 2), ("minecraft:coarse_dirt", 3), ("minecraft:moss_block", 2)), 0.5),
    cliffs(DARK_CRAGS, mc("gravel", "gravel", "cobbled_deepslate", "deepslate"), TURF, 0.28,
           boulder(weighted(("minecraft:deepslate", 3), ("minecraft:cobbled_deepslate", 2)), moss=0.15), 0.45,
           weighted(("minecraft:gravel", 4), ("minecraft:cobbled_deepslate", 2), ("minecraft:moss_block", 2)), 0.6),
    cliffs(COLUMNS, mc("gravel", "blackstone", "basalt", "smooth_basalt"), weighted(("minecraft:coarse_dirt", 2), ("minecraft:grass_block", 2)), 0.2,
           boulder(weighted(("minecraft:smooth_basalt", 3), ("minecraft:blackstone", 1))), 0.4,
           weighted(("minecraft:gravel", 3), ("minecraft:blackstone", 2)), 0.45),
    cliffs(STONY, mc("gravel", "cobblestone", "andesite", "stone"), TURF, 0.24,
           boulder(weighted(("minecraft:andesite", 3), ("minecraft:stone", 3)), (1, 3), moss=0.1), 0.45,
           weighted(("minecraft:gravel", 4), ("minecraft:cobblestone", 2), ("minecraft:coarse_dirt", 1)), 0.5),
    cliffs(WHITE_PEAKS, mc("gravel", "cobblestone", "andesite", "stone"), SNOW, 0.4,
           {**SNOWY_ROCKS, "radius": ints(1, 3)}, 0.45),
    cliffs(ICE_FIELDS, mc("gravel", "cobblestone", "stone", "packed_ice"), SNOW, 0.5,
           boulder(weighted(("minecraft:packed_ice", 3), ("minecraft:stone", 2)), moss=0.7, moss_block=simple("minecraft:snow", layers="1")), 0.4),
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
POOL_ROCKS = {**boulder(weighted(("minecraft:mossy_cobblestone", 6), ("minecraft:stone", 1), ("minecraft:cobblestone", 1)), (1, 2), moss=0.5, sink=0.45),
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
    plants(JUNGLES + ours("veridium_crags"), 0.4, [ROOTS(3), WEEPING_IVY(3)], 0.4, VINES, 0.5,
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
    plants(SNOWFIELDS, 0.34, [ICICLES(1)], 0.3, HOARFROST),
    # the plains' pits, hung as they were since 0.18.6: grass trails in all of them, ivy in half
    plants(ALPS + GRASSLANDS + mc("sunflower_plains") + ours("karst_fields", "boulder_downs", "pale_heath"), 0.4, [GRASS(3), ROOTS(1)], 0.6, IVY, 0.35,
           weighted(("minecraft:grass", 4), ("minecraft:fern", 2))),
    plants(SAVANNAS + ours("savanna_wetland", "thorn_scrub"), 0.3, [GRASS(2), ROOTS(2)], 0.35, IVY),
    # the caves in the cliffs: turf and moss trail in from the hills, ice hangs in the cold ones
    plants(HILLS + GRANITES + DARK_CRAGS, 0.3, [GRASS(3, 4), ROOTS(2)], 0.4, WALL_MOSS, 0.4,
           weighted(("minecraft:fern", 5), ("minecraft:grass", 3), ("minecraft:moss_carpet", 3))),
    plants(STONY + COLUMNS, 0.16, [GRASS(1, 3)], 0.2, WALL_MOSS, 0.16, weighted(("minecraft:grass", 3), ("minecraft:fern", 2))),
    plants(WHITE_PEAKS + ICE_FIELDS, 0.42, [hangs(f"{IW}:icicle", length=(1, 4))], 0.25, HOARFROST),
]
