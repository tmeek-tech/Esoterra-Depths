"""The rims of the ways into the caves, land by land (0.45.8, Taran: "tune cave entrances to each biome so that caves fit
naturally into the landscape"; "desert sinkholes intentionally have some contrast").

Five tables, all read from the first entry whose biomes hold the ground (a sub-biome counts as its parent only through the
tags, so the entries name sub-biomes themselves):
  SOFT / SHEER  how much of a rim has slid into slopes (tags cave_rims/soft and cave_rims/sheer, UpperShapes.slumpFloor and
                bankFloor)
  GROUND        what the rim is made of (world.surface.land.CaveRimFeature): outcrops of the land's rock, bare soil, the
                damp floor of an open way, fallen rocks
  CLIFFS        the caves in the hillsides (0.45.9 in the mountains, 0.48.1 in every land;
                world.surface.land.CliffCaveFeature): their scree, the boulders at its foot and the floors the weather reaches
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


def drifts(seed, wide, *blocks):
    """These blocks in patches some {wide} blocks across, one running over into the next in the order given (vanilla's noise_provider):
    ground a player can read, where a weighted pick is a chequer of single blocks (0.48.1). A block named again takes more room; the first
    and the last lie in the rarest spots."""
    return {"type": "minecraft:noise_provider", "seed": seed, "noise": {"firstOctave": 0, "amplitudes": [1.0]}, "scale": round(0.55 / wide, 3),
            "states": [bs(f"minecraft:{b}") for b in blocks]}


FOREST_SOIL = drifts(9101, 3.5, "podzol", "rooted_dirt", "rooted_dirt", "coarse_dirt", "coarse_dirt")
NEEDLE_SOIL = drifts(9102, 3.5, "gravel", "coarse_dirt", "podzol", "podzol", "podzol")
# what the rain leaves along the middle of a sunken way: gravel, with moss where it stands
BED = drifts(9103, 2.5, "moss_block", "gravel", "gravel", "coarse_dirt", "gravel", "mossy_cobblestone")
NEEDLE_BED = drifts(9104, 2.5, "moss_block", "gravel", "gravel", "podzol", "gravel", "cobblestone")


def ground(biomes, outcrops, rise=1.0, rock=None, cap=None, capped=0.0, soil=None, bare=0.0, damp=None, rocks=None, fallen=0.0, thick=1,
           faces=0.0, bed=None):
    """faces: the share of the rims' bare walls where the rock shows right up to the turf; bed: what the rain has washed along the middle
    of a forest's open way."""
    e = {"biomes": biomes, "outcrops": outcrops, "rise": rise}
    if faces: e["faces"] = faces
    if bed: e["bed"] = bed
    if rock: e["rock"] = rock
    if cap: e.update(cap=cap, capped=capped)
    if soil: e.update(soil=soil, bare=bare, **({"thick": thick} if thick > 1 else {}))
    if damp: e["damp"] = damp
    if rocks: e.update(boulder=rocks, boulders=fallen)
    return e


MOSS_FLOOR = drifts(9105, 3.5, "rooted_dirt", "moss_block", "moss_block", "moss_block", "moss_block")
GROUND = [
    # ---- woods over the Root Vaults: the forest floor worn to roots and leaf mould, mossy rock breaking out of the banks
    ground(JUNGLES, 0.5, 1.1, mossy_rock(7121, ("minecraft:stone", "minecraft:stone", "minecraft:andesite")), MOSSY, 0.6,
           drifts(9106, 3.5, "mud", "rooted_dirt", "moss_block", "moss_block", "rooted_dirt"), 0.3, MOSS_FLOOR, MOSSY_ROCKS, 0.45, faces=0.75, bed=BED),
    ground(ours("veridium_crags"), 0.6, 1.2, VERIDIUM, MOSSY, 0.4, drifts(9107, 3.5, "rooted_dirt", "moss_block", "moss_block", "rooted_dirt"), 0.25,
           MOSS_FLOOR, boulder(VERIDIUM, moss=0.4), 0.4, faces=0.8, bed=BED),
    ground(ours("fernwood_dells"), 0.35, 0.9, None, MOSSY, 0.75, drifts(9108, 3.5, "podzol", "rooted_dirt", "moss_block", "moss_block", "rooted_dirt"),
           0.45, MOSS_FLOOR, MOSSY_ROCKS, 0.4, faces=0.65, bed=BED),
    ground(mc("flower_forest"), 0.25, 0.9, simple("minecraft:diorite"), MOSSY, 0.3, FOREST_SOIL, 0.2, MOSS_FLOOR,
           boulder(weighted(("minecraft:diorite", 4), ("minecraft:calcite", 1)), moss=0.3), 0.2, faces=0.65, bed=BED),
    ground(OAKS, 0.32, 1.0, None, MOSSY, 0.45, FOREST_SOIL, 0.36, MOSS_FLOOR, MOSSY_ROCKS, 0.3, faces=0.7, bed=BED),
    ground(ours("calcite_terraces"), 0.5, 0.8, weighted(("minecraft:calcite", 4), ("minecraft:diorite", 1)), None, 0, None, 0, MOSS_FLOOR,
           boulder(simple("minecraft:calcite")), 0.25, faces=0.8, bed=drifts(9109, 2.5, "moss_block", "gravel", "calcite", "gravel", "gravel")),
    ground(BIRCHES, 0.32, 0.9, GRANITE_PATCHES, MOSSY, 0.25, drifts(9110, 3.5, "rooted_dirt", "coarse_dirt", "coarse_dirt", "rooted_dirt"), 0.2, MOSS_FLOOR,
           boulder(weighted(("minecraft:granite", 3), ("minecraft:stone", 2)), moss=0.25), 0.2, faces=0.65, bed=BED),
    ground(DARK, 0.36, 1.0, None, MOSSY, 0.5, drifts(9111, 3.5, "coarse_dirt", "podzol", "podzol", "rooted_dirt", "rooted_dirt"), 0.5,
           drifts(9112, 3.5, "podzol", "moss_block", "moss_block", "moss_block", "podzol"), MOSSY_ROCKS, 0.35, faces=0.7, bed=NEEDLE_BED),
    ground(FENS, 0.0, 0, None, None, 0, drifts(9113, 3, "rooted_dirt", "mud", "mud", "mud"), 0.6, drifts(9114, 3, "mud", "moss_block", "mud", "mud")),
    ground(CHERRIES, 0.42, 1.0, None, MOSSY, 0.3, drifts(9115, 3.5, "coarse_dirt", "rooted_dirt", "rooted_dirt", "rooted_dirt"), 0.15, MOSS_FLOOR,
           boulder(weighted(("minecraft:andesite", 3), ("minecraft:stone", 2)), moss=0.35), 0.25, faces=0.7, bed=BED),
    # ---- needle woods: podzol and coarse earth, mossy erratics; under snow the rocks wear caps of it
    ground(ours("deepslate_crags"), 0.72, 1.3, weighted(("minecraft:deepslate", 4), ("minecraft:cobbled_deepslate", 1)), MOSSY, 0.12, NEEDLE_SOIL, 0.25,
           MOSS_FLOOR, boulder(weighted(("minecraft:deepslate", 3), ("minecraft:cobbled_deepslate", 2)), moss=0.15), 0.4, faces=0.9, bed=NEEDLE_BED),
    ground(CRAGS, 0.62, 1.2, None, MOSSY, 0.2, NEEDLE_SOIL, 0.35, MOSS_FLOOR, GREY_ROCKS, 0.4, faces=0.85, bed=NEEDLE_BED),
    ground(SNOWY_WOODS, 0.5, 1.0, None, SNOW, 0.6, drifts(9116, 3, "podzol", "snow_block", "snow_block", "snow_block", "snow_block", "coarse_dirt"), 0.6,
           weighted(("minecraft:snow_block", 3), (f"{MOD}:frost_moss", 2)), SNOWY_ROCKS, 0.35, faces=0.75),
    ground(TAIGAS, 0.4, 1.0, None, MOSSY, 0.45, NEEDLE_SOIL, 0.5, drifts(9117, 3.5, "podzol", "moss_block", "moss_block", "podzol", "podzol"), MOSSY_ROCKS, 0.4,
           faces=0.7, bed=NEEDLE_BED),
    # ---- open grass over the sinkholes: turf slumping in, a few ledges of the rock under it
    ground(ours("karst_fields"), 0.72, 1.0, LIMESTONE, None, 0, drifts(9118, 3, "rooted_dirt", "coarse_dirt"), 0.12, None,
           boulder(LIMESTONE), 0.3, faces=0.9),
    ground(ours("boulder_downs"), 0.6, 1.4, GRANITE_PATCHES, None, 0, drifts(9119, 3, "gravel", "coarse_dirt", "coarse_dirt", "coarse_dirt"), 0.2, None,
           boulder(weighted(("minecraft:granite", 6), ("minecraft:andesite", 1)), (1, 3)), 0.5, faces=0.85),
    ground(ours("pale_heath"), 0.45, 0.8, weighted(("minecraft:diorite", 4), ("minecraft:calcite", 1)), None, 0, simple("minecraft:coarse_dirt"), 0.22, None,
           boulder(weighted(("minecraft:diorite", 4), ("minecraft:calcite", 1))), 0.3, faces=0.75),
    ground(mc("sunflower_plains"), 0.3, 0.9, GRANITE_PATCHES, None, 0, drifts(9120, 3, "coarse_dirt", "coarse_dirt", "rooted_dirt"), 0.22, None,
           boulder(weighted(("minecraft:granite", 3), ("minecraft:stone", 2))), 0.2, faces=0.7),
    ground(ALPS, 0.5, 1.1, None, MOSSY, 0.12, drifts(9121, 3, "gravel", "coarse_dirt", "coarse_dirt"), 0.14, MOSS_FLOOR,
           boulder(weighted(("minecraft:andesite", 3), ("minecraft:stone", 3)), moss=0.15), 0.35, faces=0.8),
    ground(GRASSLANDS, 0.32, 0.9, None, MOSSY, 0.12, drifts(9122, 3, "coarse_dirt", "rooted_dirt"), 0.24, None, GREY_ROCKS, 0.22, faces=0.7),
    ground(ours("savanna_wetland"), 0.28, 0.7, None, None, 0, drifts(9123, 3, "coarse_dirt", "mud", "mud"), 0.4, None, faces=0.45),
    ground(SAVANNAS, 0.34, 0.9, None, None, 0, drifts(9124, 3.5, "gravel", "coarse_dirt", "coarse_dirt", "coarse_dirt", "coarse_dirt"), 0.5, None,
           boulder(weighted(("minecraft:stone", 4), ("minecraft:andesite", 1))), 0.25, faces=0.7),
    # the moor's peat and lichened rock; the thorn scrub's ledges are the sandstone that its sand comes from
    ground(ours("frostmoor"), 0.5, 1.0, None, MOSSY, 0.3, drifts(9125, 3.5, "gravel", "coarse_dirt", "coarse_dirt", "podzol", "podzol"), 0.3,
           drifts(9126, 3.5, "podzol", "moss_block", "moss_block", "podzol"), boulder(weighted(("minecraft:stone", 4), ("minecraft:andesite", 2)), moss=0.35), 0.35,
           faces=0.75, bed=NEEDLE_BED),
    ground(ours("thorn_scrub"), 0.5, 1.0, weighted(("minecraft:sandstone", 5), ("minecraft:smooth_sandstone", 1)), rocks=boulder(
        weighted(("minecraft:sandstone", 4), ("minecraft:smooth_sandstone", 1)), (1, 2), ground=f"{MOD}:dry_soil"), fallen=0.3, faces=0.7),
    ground(SNOWFIELDS, 0.78, 0.7, None, SNOW, 0.85, SNOW, 1.0, None, SNOWY_ROCKS, 0.3, thick=4, faces=0.8),
    # ---- the dry lands keep their contrast: ledges of sandstone, sand running in between them, the green down in the hollow
    ground(ours("rocky_desert"), 0.62, 1.1, weighted(("minecraft:sandstone", 5), ("minecraft:smooth_sandstone", 1)), rocks=boulder(
        weighted(("minecraft:sandstone", 4), ("minecraft:smooth_sandstone", 1)), (1, 2), ground=f"{MOD}:dry_soil"), fallen=0.4),
    ground(mc("desert"), 0.36, 0.9, weighted(("minecraft:sandstone", 5), ("minecraft:smooth_sandstone", 1)), rocks=boulder(
        weighted(("minecraft:sandstone", 4), ("minecraft:smooth_sandstone", 1)), (1, 2), ground=f"{MOD}:dry_soil"), fallen=0.22),
    ground(ours("dune_sea", "oasis"), 0.12, 0.6, simple("minecraft:sandstone")),
    ground(BADLANDS, 0.45, 1.0, rocks=boulder(weighted(("minecraft:red_sandstone", 3), ("minecraft:terracotta", 2)), (1, 2), ground=f"{MOD}:dry_soil"),
           fallen=0.25),
]


# ----------------------------------------------------------------------------------------------- the caves in the hillsides
SCREE = f"{MOD}:scree"


def cliffs(biomes, scree, settled=None, settles=0.0, rocks=None, fallen=0.0, floor=None, floored=0.0, own=False):
    """scree: the loose rock from the finest to the coarsest (own: its coarse half is the land's own rock wherever that is
    another than plain stone); settled: what lies in it over a share of it; floor: what a floor is worn to."""
    e = {"biomes": biomes, "scree": [bs(b) for b in scree]}
    if own: e["own_rock"] = True
    if settled: e.update(settled=settled, settles=settles)
    if rocks: e.update(boulder={**rocks, "ground": SCREE}, boulders=fallen)
    if floor: e.update(floor=floor, floored=floored)
    return e


TURF = weighted(("minecraft:grass_block", 4), ("minecraft:coarse_dirt", 2))
WET_ROCKS = mc("gravel", "cobblestone", "mossy_cobblestone", "stone")
SAND_ROCKS = boulder(weighted(("minecraft:sandstone", 4), ("minecraft:smooth_sandstone", 1)), (1, 2))
CLIFFS = [
    cliffs(HILLS, mc("gravel", "cobblestone", "stone", "andesite"), TURF, 0.36, GREY_ROCKS, 0.4,
           drifts(9201, 3, "coarse_dirt", "gravel", "gravel", "moss_block", "moss_block"), 0.6),
    cliffs(GRANITES, mc("gravel", "granite", "granite", "andesite"), TURF, 0.36, boulder(weighted(("minecraft:granite", 6), ("minecraft:andesite", 1)), (1, 3)), 0.4,
           drifts(9202, 3, "gravel", "coarse_dirt", "coarse_dirt", "moss_block"), 0.5),
    cliffs(DARK_CRAGS, mc("gravel", "gravel", "cobbled_deepslate", "deepslate"), TURF, 0.28,
           boulder(weighted(("minecraft:deepslate", 3), ("minecraft:cobbled_deepslate", 2)), moss=0.15), 0.45,
           drifts(9203, 3, "cobbled_deepslate", "gravel", "gravel", "gravel", "moss_block"), 0.6),
    cliffs(COLUMNS, mc("gravel", "blackstone", "basalt", "smooth_basalt"), weighted(("minecraft:coarse_dirt", 2), ("minecraft:grass_block", 2)), 0.2,
           boulder(weighted(("minecraft:smooth_basalt", 3), ("minecraft:blackstone", 1))), 0.4,
           drifts(9204, 3, "blackstone", "gravel", "gravel", "blackstone"), 0.45),
    cliffs(STONY, mc("gravel", "cobblestone", "andesite", "stone"), TURF, 0.24,
           boulder(weighted(("minecraft:andesite", 3), ("minecraft:stone", 3)), (1, 3), moss=0.1), 0.45,
           drifts(9205, 3, "cobblestone", "gravel", "gravel", "gravel", "coarse_dirt"), 0.5),
    cliffs(WHITE_PEAKS, mc("gravel", "cobblestone", "andesite", "stone"), SNOW, 0.4,
           {**SNOWY_ROCKS, "radius": ints(1, 3)}, 0.45),
    cliffs(ICE_FIELDS, mc("gravel", "cobblestone", "stone", "packed_ice"), SNOW, 0.5,
           boulder(weighted(("minecraft:packed_ice", 3), ("minecraft:stone", 2)), moss=0.7, moss_block=simple("minecraft:snow", layers="1")), 0.4),
    # ---- the hillsides of every other land (0.48.1): their own soil and moss settled in the scree, their own rock at its foot
    cliffs(JUNGLES + ours("veridium_crags", "fern_cliffs"), WET_ROCKS, weighted(("minecraft:moss_block", 4), ("minecraft:grass_block", 3), ("minecraft:rooted_dirt", 2)), 0.62,
           MOSSY_ROCKS, 0.4, drifts(9206, 3.5, "mud", "moss_block", "moss_block", "moss_block", "rooted_dirt"), 0.85, True),
    cliffs(OAKS, WET_ROCKS, weighted(("minecraft:grass_block", 4), ("minecraft:moss_block", 2), ("minecraft:rooted_dirt", 1)), 0.55,
           MOSSY_ROCKS, 0.35, drifts(9207, 3.5, "rooted_dirt", "moss_block", "moss_block", "gravel", "gravel"), 0.72, True),
    cliffs(BIRCHES + ours("calcite_terraces"), mc("gravel", "cobblestone", "stone", "stone"), weighted(("minecraft:grass_block", 5), ("minecraft:coarse_dirt", 2)), 0.5,
           boulder(weighted(("minecraft:granite", 3), ("minecraft:stone", 2)), moss=0.25), 0.3,
           drifts(9208, 3.5, "rooted_dirt", "moss_block", "moss_block", "gravel", "gravel"), 0.65, True),
    cliffs(DARK, WET_ROCKS, weighted(("minecraft:podzol", 4), ("minecraft:moss_block", 2), ("minecraft:rooted_dirt", 1)), 0.55, MOSSY_ROCKS, 0.4,
           drifts(9209, 3.5, "podzol", "moss_block", "moss_block", "moss_block", "rooted_dirt"), 0.75, True),
    cliffs(CHERRIES, mc("gravel", "cobblestone", "andesite", "stone"), weighted(("minecraft:grass_block", 5), ("minecraft:moss_block", 2)), 0.5,
           boulder(weighted(("minecraft:andesite", 3), ("minecraft:stone", 2)), moss=0.35), 0.35,
           drifts(9210, 3.5, "gravel", "moss_block", "moss_block", "gravel"), 0.65, True),
    cliffs(ours("deepslate_crags"), mc("gravel", "gravel", "cobbled_deepslate", "deepslate"), weighted(("minecraft:podzol", 3), ("minecraft:coarse_dirt", 2)), 0.35,
           boulder(weighted(("minecraft:deepslate", 3), ("minecraft:cobbled_deepslate", 2)), moss=0.15), 0.45,
           drifts(9203, 3, "cobbled_deepslate", "gravel", "gravel", "gravel", "moss_block"), 0.6),
    cliffs(CRAGS + TAIGAS, WET_ROCKS, weighted(("minecraft:podzol", 4), ("minecraft:coarse_dirt", 2), ("minecraft:moss_block", 1)), 0.48, MOSSY_ROCKS, 0.42,
           drifts(9211, 3.5, "podzol", "moss_block", "moss_block", "gravel", "gravel"), 0.7, True),
    cliffs(SNOWY_WOODS + SNOWFIELDS + mc("snowy_beach") + ours("snow_cliffs", "snowcap_snowy_plains"), mc("gravel", "cobblestone", "stone", "stone"), SNOW, 0.6, SNOWY_ROCKS, 0.4,
           own=True),
    cliffs(ours("frostmoor"), WET_ROCKS, weighted(("minecraft:coarse_dirt", 3), ("minecraft:podzol", 2), ("minecraft:grass_block", 2)), 0.45,
           boulder(weighted(("minecraft:stone", 4), ("minecraft:andesite", 2)), moss=0.35), 0.4,
           drifts(9212, 3.5, "podzol", "moss_block", "moss_block", "gravel", "gravel"), 0.65, True),
    cliffs(ours("karst_fields"), mc("gravel", "cobblestone", "calcite", "calcite"), TURF, 0.42, boulder(LIMESTONE), 0.4,
           drifts(9213, 3.5, "moss_block", "gravel", "gravel", "moss_block"), 0.55, True),
    cliffs(ours("boulder_downs"), mc("gravel", "granite", "granite", "andesite"), TURF, 0.42, boulder(weighted(("minecraft:granite", 6), ("minecraft:andesite", 1)), (1, 3)), 0.5,
           drifts(9214, 3, "gravel", "coarse_dirt", "coarse_dirt", "moss_block"), 0.55),
    cliffs(ours("pale_heath", "chalk_cliffs"), mc("gravel", "diorite", "calcite", "diorite"), TURF, 0.4,
           boulder(weighted(("minecraft:diorite", 4), ("minecraft:calcite", 1))), 0.35, drifts(9215, 3, "coarse_dirt", "gravel", "gravel"), 0.5),
    cliffs(ALPS + GRASSLANDS + mc("sunflower_plains"), mc("gravel", "cobblestone", "stone", "andesite"), TURF, 0.46, GREY_ROCKS, 0.38,
           drifts(9216, 3.5, "moss_block", "gravel", "gravel", "coarse_dirt", "coarse_dirt"), 0.6, True),
    cliffs(SAVANNAS + mc("windswept_savanna") + ours("savanna_wetland"), mc("gravel", "coarse_dirt", "cobblestone", "stone"),
           weighted(("minecraft:coarse_dirt", 4), ("minecraft:grass_block", 3)), 0.48, boulder(weighted(("minecraft:stone", 4), ("minecraft:andesite", 1))), 0.38,
           drifts(9217, 3.5, "gravel", "coarse_dirt", "coarse_dirt", "coarse_dirt", "gravel"), 0.7, True),
    # the dry lands: sand blown in over the floors, blocks of their sandstone at the foot
    cliffs(mc("desert") + ours("rocky_desert", "dune_sea", "oasis", "sun_cliffs", "sand_river", "thorn_scrub"), mc("sand", "sand", "sandstone", "smooth_sandstone"),
           weighted(("minecraft:sand", 1)), 0.45, SAND_ROCKS, 0.35, drifts(9218, 3, "sandstone", "sand", "sand", "sand", "sand"), 0.9),
    cliffs(BADLANDS + ours("red_cliffs", "red_river", "scoria_canyons"), mc("red_sand", "red_sand", "red_sandstone", "terracotta"),
           weighted(("minecraft:red_sand", 1)), 0.4, boulder(weighted(("minecraft:red_sandstone", 3), ("minecraft:terracotta", 2)), (1, 2)), 0.35,
           drifts(9219, 3, "red_sandstone", "red_sand", "red_sand", "red_sand", "red_sand"), 0.85),
    cliffs(mc("mushroom_fields") + ours("glowcap_isles", "lantern_lake"), WET_ROCKS, simple("minecraft:mycelium"), 0.5, MOSSY_ROCKS, 0.3,
           drifts(9220, 3.5, "gravel", "mycelium", "mycelium", "gravel"), 0.7, True),
    # any land not named: plain rock with the turf settled in it
    cliffs("#minecraft:is_overworld", mc("gravel", "cobblestone", "stone", "andesite"), TURF, 0.36, GREY_ROCKS, 0.35,
           drifts(9221, 3, "coarse_dirt", "gravel", "gravel"), 0.5, True),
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
    plants(ALPS + GRASSLANDS + mc("sunflower_plains") + ours("karst_fields", "boulder_downs", "pale_heath", "chalk_cliffs"), 0.4, [GRASS(3), ROOTS(1)], 0.6, IVY, 0.35,
           weighted(("minecraft:grass", 4), ("minecraft:fern", 2))),
    plants(SAVANNAS + mc("windswept_savanna") + ours("savanna_wetland", "thorn_scrub"), 0.3, [GRASS(2), ROOTS(2)], 0.35, IVY),
    # the caves in the cliffs: turf and moss trail in from the hills, ice hangs in the cold ones
    plants(HILLS + GRANITES + DARK_CRAGS, 0.3, [GRASS(3, 4), ROOTS(2)], 0.4, WALL_MOSS, 0.4,
           weighted(("minecraft:fern", 5), ("minecraft:grass", 3), ("minecraft:moss_carpet", 3))),
    plants(STONY + COLUMNS + mc("stony_shore"), 0.16, [GRASS(1, 3)], 0.2, WALL_MOSS, 0.16, weighted(("minecraft:grass", 3), ("minecraft:fern", 2))),
    plants(WHITE_PEAKS + ICE_FIELDS, 0.42, [hangs(f"{IW}:icicle", length=(1, 4))], 0.25, HOARFROST),
]
