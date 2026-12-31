"""The dry lands (biome overhaul, Phase 4 of six, 0.42.0): deserts, badlands and savannas. Called from surface.py.

The plan: Taran's "Esoterra's own biome overhaul" doc (https://claude.ai/artifact/PrDcu3b4jtSBQG9Rqtbawi), its Phase 4:
five sub-biomes (the Dune Sea and the Rocky Desert in the deserts, the Baobab Woodland and the Savanna Wetland in the
savannas, the High Steppe on the savanna plateaus) and three hidden landscapes (the Oasis over an oasis hollow and the
Salt Flats in the deserts, the Lone Monoliths in the badlands). Built on the first option of each card until Taran
answers: dunes up to about 17 blocks high; date palms of jungle wood with pods under their crowns; baobabs of acacia
wood, one giant now and then; the Salt Flats' pools ringed yellow and then orange in some places; loose flint on the
badlands' ground and none in the deserts; a few termite mounds on the savannas.

This module writes, for the seven vanilla biomes of the dry family (esoterra_depths:family/dry):
  - the sub-biomes, each a real biome with its own colours (their parent's features, carvers, spawns and climate come
    from world.surface.SubBiomeModifier) and its entry in the sub_biome registry;
  - WWOO taken out of them (forge/biome_modifier/dry_strip: every wythers: feature and the vanilla trees, grass, cacti,
    dead bushes and flowers Esoterra's replace; mushrooms, pumpkins, the savannas' and badlands' sugar cane, desert
    wells and fossils stay), and everything that grows taken out of the Dune Sea and the Salt Flats;
  - the vanilla biomes' colours: clear blue water in place of WWOO's cyan and grey-green, dry greens in place of its
    yellow grass and brown ground (Taran: no cyan, warm colours only as bright spots, less brown);
  - the lands' ground (dry_ground: dunes, rocky pavement, salt flats, oasis turf, the monoliths; DryGroundFeature), their
    pools (waterhole), trees (date palms, umbrella acacias, baobabs, windbent acacias, gnarled badlands oaks) and low
    growth, each through the groves' fields so nothing is spread evenly.
"""
import os

from surface_temperate import (MOD, L, T, MASTER, PLACED, UPLAND, IN_SQUARE, BIOME, FLOOR, SURFACE, LIMESTONE, KIND, LUSH,
                               MEADOW, bands, biome_file, branches, crown, dense, fringe, ints, floats, tree, trees, land_id,
                               bush, by_air, count, fringed, near_land, rarity, heightmap, near_water, simple, sparse, weighted, patch, one_of, survives, clumps, zone, zone_file)
from surface_layout import ARID, PRAIRIE, HOT, RED, SCRUB

DRY = ["desert", "savanna", "savanna_plateau", "windswept_savanna", "badlands", "eroded_badlands", "wooded_badlands"]
BADLANDS = ["minecraft:badlands", "minecraft:eroded_badlands", "minecraft:wooded_badlands"]
# vanilla's own sky for every hot land (WWOO's is greyer), and its music
SKY = {key: 0x6EB1FF for key in DRY}
CLIMATE = {key: (2.0, 0.0) for key in DRY}
MUSIC = {key: None for key in DRY}
MUSIC["desert"] = "minecraft:music.overworld.desert"
for _key in ("badlands", "eroded_badlands", "wooded_badlands"):
    MUSIC[_key] = "minecraft:music.overworld.badlands"

# 0.46.2, Taran: "Can you please make savannas and swamps look more cohesive?" The savannas are one grassland in one narrow range
# of dry greens: yellowest where it runs out into the desert, freshest at the wetland's pools and up on the heights. Each part
# had a green of its own until then, the wetland emerald, and the line between two of them showed from any hill.
SAVANNAS = {
    # land: (grass, leaves)
    "thorn_scrub": (0xA7D256, 0x7FBA3F),
    "baobab_woodland": (0xA3D550, 0x7ABB3C),
    "savanna": (0xA0D34E, 0x77B93B),
    "savanna_plateau": (0x9BD052, 0x73B53F),
    "high_steppe": (0x99D054, 0x71B541),
    "windswept_savanna": (0x97CD55, 0x6FB342),
    "savanna_river": (0x95CF51, 0x6EB73D),
    "savanna_wetland": (0x92CF50, 0x6CB73D),
}
# ... and one water, the river's, that stands in every pool as well
SAVANNA_WATER = {"water_color": 0x4389EC, "water_fog_color": 0x0E3468}

# Sunlit grass and cooler leaves on the dry ground.
LOOKS = {"desert": (0xB2CF61, 0x89BB42), **{key: SAVANNAS[key] for key in ("savanna", "savanna_plateau", "windswept_savanna")},
         "badlands": (0x9AC354, 0x81B73D), "eroded_badlands": (0x9AC354, 0x81B73D), "wooded_badlands": (0x91CE4E, 0x76B73C)}
# The hidden landscapes stay wild (the plan): no village or temple, and none of Esoterra's own ruin towns either. A ruin
# planned from the pack's ground would stand buried in a monolith or hang over a levelled salt flat.
WILD = ["minecraft:has_structure/", f"{MOD}:has_structure/"]


def part(title, parent, weight, colours, water=None, heights=None, sand=False):
    rule = {"kind": "part", "weight": weight}
    if heights:
        rule["bands"] = heights
    if sand:
        # the pack's surface rules lay its ground as its parent's: sand, not the grass an unknown biome gets
        rule["parent_ground"] = True
    return (title, parent, rule, colours, water or {})


def hidden(title, parent, spacing, size, colours, water=None, **more):
    # a hidden landscape stays wild: no village, temple or outpost starts in it
    return (title, parent, {"kind": "hidden", "spacing": spacing, "size": list(size), "not_tags": WILD, **more}, colours, water or {})


SUBS = {
    # ---- the deserts: Tectonic lays them nearly level, so the dunes are Esoterra's own (world.surface.land.DuneField)
    "dune_sea": part("Dune Sea", "desert", 0.34, (0xAFCD64, 0x88B546), sand=True),
    "rocky_desert": part("Rocky Desert", "desert", 0.26, (0xA4C759, 0x84B542), sand=True),
    # over an oasis hollow: the site moves to the strongest point of the pits' own field near it, as the Karst Fields do
    "oasis": hidden("Oasis", "desert", 900, (64, 104), (0x72D744, 0x4EBB35),
                    {"water_color": 0x3E8CE6, "water_fog_color": 0x0A2A5C}, tell={"field": "pits", "min": 0.62}, parent_ground=True,
                    seat={"level": 9}),
    # pale blue brine (hue 211: blue, not WWOO's cyan)
    "salt_flats": hidden("Salt Flats", "desert", 1300, (170, 300), (0xA8D57B, 0x84BD5B),
                         {"water_color": 0x8DBDF2, "water_fog_color": 0x3A6FB5}, parent_ground=True, seat={"level": 15}),
    # ---- the savannas
    "baobab_woodland": part("Baobab Woodland", "savanna", 0.28, SAVANNAS["baobab_woodland"], SAVANNA_WATER, heights=UPLAND),
    "savanna_wetland": part("Savanna Wetland", "savanna", 0.20, SAVANNAS["savanna_wetland"], SAVANNA_WATER, heights=["lowland", "foothills"]),
    "high_steppe": part("High Steppe", "savanna_plateau", 0.6, SAVANNAS["high_steppe"], SAVANNA_WATER),
    # ---- the badlands (their red rock stays: Taran's card)
    "lone_monoliths": hidden("Lone Monoliths", "badlands", 1100, (150, 268), (0x9AC354, 0x81B73D), within=BADLANDS, parent_ground=True),
    # ---- 0.46.0, the lands on the way to the dry ones, which the layout puts there (surface_layout.py)
    # tall grass and wild flowers between the green lands and the savanna, a yellower green than theirs, its oaks giving way to acacias
    "prairie": zone("Tallgrass Prairie", "plains", (0x90D34E, 0x6CB837), (1.2, 0), {"sky_color": 0x73ACFF, **SAVANNA_WATER}),
    # the savanna's last grass, sand breaking through it, thorn trees and low scrub, between the savanna and the desert
    "thorn_scrub": zone("Thorn Scrub", "savanna", SAVANNAS["thorn_scrub"], (2.0, 0), SAVANNA_WATER),
}
SUB_ROCKS = {}

# ----------------------------------------------------------------------------------------------- trees
PALM_SOIL, DRY_SOIL = f"{MOD}:palm_soil", f"{MOD}:dry_soil"
PODS = {"type": f"{MOD}:crown_pods", "probability": 0.6, "most": 3, "depth": 2}


def on(soil, feature):
    feature["config"]["ground"] = soil
    return feature


def palm(height, frond, lean):
    """A date palm of jungle wood. Long blades arch out around upright new growth with shorter fans between them.
    Pods hang below the head on most palms."""
    return on(PALM_SOIL, tree("jungle", height, crown("palm", frond, ints(2, 3), 0.56), lean=lean, bend=0.65, decorators=[PODS]))


def acacia(height, radius, tip, lean=(0.08, 0.32), chance=0.7):
    """An umbrella acacia: a leaning stem that forks low into leaders, each under a flat pad of leaves."""
    return tree("acacia", height, crown("flat", radius, 2, 0.28, tip), lean=lean, bend=0.5,
                fork={"chance": chance, "at": floats(0.4, 0.62), "leaders": ints(2, 3), "spread": 0.5},
                branches=branches(ints(2, 4), 0.55, ints(2, 4), 0.5, 0.0))


def baobab(height, width, boughs, length, logs=256):
    """A baobab of acacia wood, grey all round: a bottle trunk four or five blocks through, narrow at its shoulders, and a
    crown of short stout boughs that splay out bare under thin flat pads of leaves, so the wood shows from the ground."""
    b = tree("acacia", height, crown("flat", ints(2, 3), 2, 0.3, 2), width=width,
             branches=branches(boughs, 0.76, length, 0.68, 0.0), roots={"count": ints(3, 5), "length": ints(2, 3), "flare": True})
    b["config"]["trunk"] = simple("minecraft:acacia_wood", axis="y")
    b["config"]["max_logs"] = logs
    return b


TREES = {
    "date_palm": palm((7, 11), ints(3, 4), (0.10, 0.32)),
    "tall_date_palm": palm((12, 15), ints(4, 5), (0.05, 0.24)),
    "umbrella_acacia": acacia((6, 8), ints(3, 4), 3),
    "tall_umbrella_acacia": acacia((9, 12), ints(4, 5), 3, chance=0.85),
    "baobab": baobab((8, 11), 4, ints(6, 9), ints(3, 6)),
    # One in a wide stretch of woodland. Its trunk alone is some 200 logs, inside Falling Trees' 256 with its boughs.
    "giant_baobab": baobab((9, 10), 5, ints(7, 9), ints(4, 6)),
    # the steppe's and the windswept savanna's acacias: low, bent downwind, their pads all to one side
    "windbent_acacia": tree("acacia", (5, 8), crown("swept", ints(2, 3), 2, 0.25, 2), lean=(0.34, 0.55), bend=0.7,
                            branches=branches(ints(2, 3), 0.5, ints(2, 4), 0.3, 0.05, False)),
    # the wooded badlands' oaks: short and crooked, forking low, their branches showing under thin crowns
    "badlands_oak": tree("oak", (4, 7), crown("round", ints(2, 3), ints(2, 3), 0.4, 2), lean=(0.1, 0.4), bend=0.5,
                         fork={"chance": 0.5, "at": floats(0.4, 0.6), "leaders": 2, "spread": 0.5},
                         branches=branches(ints(2, 4), 0.4, ints(2, 4), 0.45, 0.1)),
    "acacia_scrub": tree("acacia", (3, 4), crown("flat", 2, 1, 0.3, 1), lean=(0.1, 0.4), bend=0.4,
                         branches=branches(ints(1, 2), 0.5, ints(1, 2), 0.4, 0.0, False)),
}

# name: (tree kind, placement). Trees stand where the groves' field is high and the land is open between.
GROVES = {
    # the Oasis: palms round its pool, the tall ones nearest the water, and one here and there out on the turf
    "oasis_palms": ("date_palm", trees(4, (), near_water(8, 64))),
    "oasis_tall_palms": ("tall_date_palm", trees(2, (), near_water(5, 64))),
    "oasis_stray_palms": ("date_palm", trees("r3", dense(0.55, 0.8, LUSH))),
    # The savannas (0.46.2): every part reads the same fields, so a grove of acacias (WOOD) or a stand of baobabs (KIND) runs on
    # over the border into the next. What makes a part is how many of each it has.
    # the savanna: loose groves a few trees wide, wide grass between, a lone tree here and there
    "savanna_acacias": ("umbrella_acacia", trees(2, dense(0.6, 0.82, floor=0.035))),
    "savanna_tall_acacias": ("tall_umbrella_acacia", trees(1, dense(0.72, 0.9))),
    "plateau_acacias": ("umbrella_acacia", trees(1, dense(0.55, 0.8, floor=0.03))),
    # the Baobab Woodland: baobabs in loose stands, well apart over the grass between them, and the savanna's acacias, fewer
    "woodland_baobabs": ("baobab", trees(1, dense(0.38, 0.8, KIND, floor=0.07))),
    "woodland_acacias": ("umbrella_acacia", trees(1, dense(0.62, 0.86))),
    "wetland_acacias": ("umbrella_acacia", trees(1, dense(0.62, 0.86, floor=0.02))),
    # a few baobabs out in the other savannas, where the woodland's would stand thickest
    "stray_baobabs": ("baobab", trees("r3", dense(0.7, 0.9, KIND))),
    # an upright acacia among the steppe's bent ones, and a bent one up on the plateau
    "stray_acacias": ("umbrella_acacia", trees("r3", dense(0.6, 0.85))),
    "stray_windbent_acacias": ("windbent_acacia", trees("r3", dense(0.5, 0.8, floor=0.05))),
    "steppe_acacias": ("windbent_acacia", trees("r2", dense(0.58, 0.84, floor=0.04))),
    "windswept_acacias": ("windbent_acacia", trees(2, dense(0.45, 0.75, floor=0.05))),
    "badlands_oaks": ("badlands_oak", trees(3, dense(0.35, 0.65, floor=0.04))),
    # the prairie: acacias from where it nears the savanna, by its warmth or by its dryness (its oaks are below)
    "prairie_acacias": ("umbrella_acacia", trees(2, dense(0.5, 0.78, floor=0.06), by_air("cold", PRAIRIE, HOT + 0.03), by_air("wet", -0.05, -0.17))),
    # the thorn scrub: low bent thorn trees well apart, fewer where the sand takes over
    "thorn_trees": ("windbent_acacia", trees(2, dense(0.45, 0.78, floor=0.06), by_air("warm", ARID, SCRUB, 0.08))),
    # date palms along a desert's river
    "river_palms": ("date_palm", trees(4, dense(0.3, 0.6, KIND, floor=0.04), near_water(7), near_land(56, land_id("sand_river")))),
}

# ----------------------------------------------------------------------------------------------- ground and low growth
LOCAL, PLANTS, TOP = "local_modifications", "vegetal_decoration", "top_layer_modification"


def near_part(reach, name):
    """Only within so many blocks of this sub-biome itself (near_land asks for whole lands alone)."""
    return {"type": f"{MOD}:near_land", "biomes": land_id(name), "reach": reach}


EXTRA = {}   # name -> (step, configured feature or the id of vanilla's, placement)
NO_MOSS = simple("minecraft:moss_carpet")


def feature(name, step, configured, placement):
    assert name not in EXTRA, name
    EXTRA[name] = (step, configured, placement)


def own(kind, config):
    return {"type": f"{MOD}:{kind}", "config": config}


def spots(n, groves=(), on_map="MOTION_BLOCKING_NO_LEAVES"):
    return [rarity(int(n[1:])) if isinstance(n, str) else count(n), IN_SQUARE, *groves, heightmap(on_map), BIOME]


def boulder(block, radius, flatten, sink):
    return own("boulder", {"block": block, "radius": radius, "flatten": floats(*flatten), "sink": sink, "moss": 0.0,
                           "moss_block": NO_MOSS, "ground": DRY_SOIL})


def scrub_bush(radius):
    """A low dry shrub: a stub of acacia wood under a mound of leaves. Where it roots in sand the sand stays sand."""
    b = bush("acacia", radius=radius)
    b["config"]["dirt_provider"] = simple("minecraft:sand")
    return b


# on open dry ground, never on a cactus or a well's roof (the heightmap lands on those too)
STANDS_ON_DRY = {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
    {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
    {"type": "minecraft:matching_block_tag", "offset": [0, -1, 0], "tag": DRY_SOIL}]}}

# the ground's shape before anything grows on it: one run a chunk (world.surface.land.DryGroundFeature)
feature("dry_ground", LOCAL, own("dry_ground", {"regions": [
    {"biomes": land_id("dune_sea"), "land": "dunes"}, {"biomes": land_id("rocky_desert"), "land": "pavement"},
    {"biomes": land_id("salt_flats"), "land": "salt"}, {"biomes": land_id("oasis"), "land": "oasis"},
    {"biomes": land_id("lone_monoliths"), "land": "monolith"}, {"biomes": "minecraft:wooded_badlands", "land": "wooded"}], "pale": LIMESTONE}), [])
# One dry ground running over into the next (0.46.0): sand through the thorn scrub's turf, all of it by the desert's edge, and red
# sand among pale on both sides of the line between a desert and the badlands. After the dunes, before anything grows.
SANDS = ["minecraft:desert", land_id("rocky_desert"), land_id("dune_sea"), land_id("thorn_scrub"), *BADLANDS]
feature("dry_blend", LOCAL, own("land_blend", {"blends": [
    {"biomes": land_id("thorn_scrub"), "measure": "warm", "from": SCRUB - 0.004, "to": ARID, "size": 17, "lay": "sand"},
    {"biomes": SANDS, "measure": "rain", "from": RED - 0.04, "to": RED + 0.04, "size": 19, "lay": "red"}]}), [])
# bare rock on the savannas' steep slopes, and on the wooded badlands' where soil lies on them
feature("dry_steep_ground", LOCAL, own("steep_ground", {
    "biomes": f"#{MOD}:family/dry",
    "rocks": [{"biomes": f"#{MOD}:rock/terracotta", "rock": simple("minecraft:terracotta"),
               "scree": weighted(("minecraft:red_sand", 3), ("minecraft:terracotta", 1))}],
    "rock": weighted(("minecraft:stone", 5), ("minecraft:andesite", 2)),
    "scree": weighted(("minecraft:gravel", 3), ("minecraft:stone", 1), ("minecraft:coarse_dirt", 1)), "slope": 5, "scree_cover": 0.5}), [])
# 0.50.8: the wind lays the sand in slopes where it only had steps of a block, and red sand in sheets over the badlands' bare rock.
# What is thinner than a block (Immersive Weathering's layers) comes last of all: nothing would grow in it
RED_LANDS = [*BADLANDS, land_id("lone_monoliths")]
feature("blown_sand", LOCAL, own("blown_sand", {
    "slopes": ["minecraft:desert", land_id("dune_sea"), land_id("rocky_desert"), land_id("oasis"), land_id("salt_flats"), land_id("thorn_scrub"), *RED_LANDS],
    "sheets": RED_LANDS}), [])
feature("wetland_pools", LOCAL, own("waterhole", {}), [count(3), *FLOOR])
# a pool or two just outside the wetland (0.46.2), where it used to end between one pool and the next
feature("stray_pools", LOCAL, L("wetland_pools"), [rarity(2), IN_SQUARE, near_part(44, "savanna_wetland"), heightmap("WORLD_SURFACE_WG"), BIOME])
# stone lying about in fields of it, the land open between
feature("sandstone_boulders", LOCAL, boulder(weighted(("minecraft:sandstone", 4), ("minecraft:smooth_sandstone", 1)), ints(1, 3), (0.5, 0.9), 0.45),
        [count(1), IN_SQUARE, *dense(0.62, 0.82, KIND), heightmap("WORLD_SURFACE_WG"), BIOME])
feature("red_boulders", LOCAL, boulder(weighted(("minecraft:red_sandstone", 3), ("minecraft:smooth_red_sandstone", 2), ("minecraft:terracotta", 1)),
                                       ints(1, 3), (0.5, 0.95), 0.4),
        [rarity(2), IN_SQUARE, *dense(0.6, 0.82, KIND), heightmap("WORLD_SURFACE_WG"), BIOME])
# dark rock standing out of the Salt Flats' crust here and there, a few together
feature("salt_rocks", LOCAL, boulder(weighted(("minecraft:andesite", 3), ("minecraft:tuff", 2), ("minecraft:stone", 1)), ints(1, 3), (0.5, 0.9), 0.4),
        [rarity(2), IN_SQUARE, *dense(0.8, 0.93, KIND), heightmap("WORLD_SURFACE_WG"), BIOME])
# (0.46.2: two to four lean together in an outcrop, most of them where the baobabs are fewest. They lay about singly, one in every
# five chunks.)
feature("dry_boulders", LOCAL, boulder(weighted(("minecraft:stone", 4), ("minecraft:andesite", 1)), ints(2, 3), (0.6, 1.05), 0.4),
        [rarity(12), IN_SQUARE, *sparse(0.12, 0.45, KIND, floor=0.25), count(ints(2, 4)), {"type": "minecraft:random_offset", "xz_spread": ints(-5, 5), "y_spread": 0},
         heightmap("WORLD_SURFACE_WG"), BIOME])
# a few termite mounds: narrow cones of packed mud taller than they are wide (a card: keep them or not)
feature("termite_mounds", LOCAL, boulder(simple("minecraft:packed_mud"), 1, (1.3, 1.5), 0.2),
        [rarity(3), IN_SQUARE, *dense(0.7, 0.88, KIND), heightmap("WORLD_SURFACE_WG"), BIOME])
# the giant baobab: one to a stretch of woodland some 190 blocks across
feature("giant_baobabs", PLANTS, T("giant_baobab"), [{"type": f"{MOD}:landmark", "spacing": 12}, *SURFACE])
# scrub on the groves' fringes and out on the stony ground
feature("acacia_scrub", PLANTS, one_of([(bush("acacia", radius=1), 5), (bush("acacia", radius=2), 2), (TREES["acacia_scrub"], 3)],
                                       [survives("minecraft:acacia_sapling")]),
        trees(2, fringe(0.42, 0.58, 0.8, 0.93)))
feature("desert_scrub", PLANTS, one_of([(scrub_bush(1), 5), (scrub_bush(2), 1)], [STANDS_ON_DRY]), trees(2, dense(0.5, 0.75, MEADOW, floor=0.02)))
feature("desert_scrub_few", PLANTS, one_of([(scrub_bush(1), 5), (scrub_bush(2), 1)], [STANDS_ON_DRY]), trees("r3", dense(0.62, 0.85, MEADOW)))
# cacti in stands, the sand bare between them; dead bushes in drifts (vanilla's own patches, placed by the fields)
feature("cacti", PLANTS, "minecraft:patch_cactus", spots(2, dense(0.74, 0.9, KIND), "MOTION_BLOCKING"))
feature("dead_bushes", PLANTS, "minecraft:patch_dead_bush", spots(1, dense(0.45, 0.72, MEADOW, floor=0.04), "WORLD_SURFACE_WG"))
feature("dead_bushes_many", PLANTS, "minecraft:patch_dead_bush", spots(3, dense(0.3, 0.6, MEADOW, floor=0.1), "WORLD_SURFACE_WG"))
feature("desert_cane", PLANTS, "minecraft:patch_sugar_cane", spots(1, (), "MOTION_BLOCKING"))
feature("oasis_cane", PLANTS, "minecraft:patch_sugar_cane", spots(3, (), "MOTION_BLOCKING"))
# the Oasis's own low growth: tufts of oasis grass spilling off the turf onto the sand, fan palms under the date palms,
# a few dune lilies by the water
feature("oasis_tufts", PLANTS, patch(simple(f"{MOD}:oasis_grass"), tries=28, xz=5, y=2, survive=f"{MOD}:oasis_grass"), spots(3))
feature("oasis_fan_palms", PLANTS, patch(simple(f"{MOD}:fan_palm"), tries=7, xz=4, y=2, survive=f"{MOD}:fan_palm"),
        spots(2, dense(0.3, 0.62, LUSH, floor=0.12)))
feature("oasis_lilies", PLANTS, patch(simple(f"{MOD}:dune_lily"), tries=8, xz=3, y=1, survive=f"{MOD}:dune_lily"),
        spots(2) + [near_water(5)])
# the Savanna Wetland: sedge in beds on the damp ground between its pools
feature("sedge_beds", PLANTS, patch(weighted((f"{MOD}:sedge", 5), (f"{MOD}:tall_sedge", 2), ("minecraft:grass", 2)), tries=44, xz=6, y=2,
                                    survive="minecraft:grass"), spots(4, dense(0.45, 0.75, LUSH, floor=0.06)))
feature("wetland_grass", PLANTS, patch(weighted(("minecraft:tall_grass", 3), ("minecraft:grass", 3)), tries=56), spots(6, dense(0.2, 0.55, LUSH, floor=0.35)))
# the High Steppe: short grass over all of it, small flowers in a few drifts
feature("steppe_grass", PLANTS, patch(simple("minecraft:grass"), tries=64), spots(8, dense(0.1, 0.4, LUSH, floor=0.55)))
feature("steppe_flowers", PLANTS, clumps(("minecraft:azure_bluet", 3), ("minecraft:oxeye_daisy", 2), ("minecraft:allium", 1),
                                         ("minecraft:cornflower", 2), groups=6, reach=7),
        spots(1, dense(0.58, 0.82, MEADOW, floor=0.04)))
# the Tallgrass Prairie: oaks by ones and twos toward the green lands, an old broad one now and then, scrub under the acacias, tall
# grass in wide thick stands with short turf and drifts of dandelions between them
feature("prairie_great_oaks", PLANTS, T("great_oak"), [{"type": f"{MOD}:landmark", "spacing": 9}, *SURFACE])
feature("prairie_oaks", PLANTS, T("oak"), trees(2, dense(0.66, 0.84, floor=0.03), by_air("cold", HOT + 0.06, PRAIRIE, 0.3)))
feature("prairie_scrub", PLANTS, L("acacia_scrub"), trees(2, fringe(0.36, 0.5, 0.78, 0.93), by_air("cold", PRAIRIE, HOT, 0.1)))
feature("prairie_grass", PLANTS, patch(weighted(("minecraft:tall_grass", 3), ("minecraft:grass", 1)), tries=96), spots(11, dense(0.2, 0.5, LUSH, floor=0.12)))
feature("prairie_flowers", PLANTS, clumps(("minecraft:dandelion", 5), ("minecraft:oxeye_daisy", 3), ("minecraft:azure_bluet", 1), ("minecraft:cornflower", 1),
                                       groups=7, reach=8), spots(2, dense(0.58, 0.8, MEADOW, floor=0.03)))
# the thorn scrub's cacti stand in its sand, by the desert
feature("scrub_cacti", PLANTS, "minecraft:patch_cactus", spots(1, dense(0.6, 0.85, KIND) + [by_air("warm", SCRUB + 0.015, ARID)], "MOTION_BLOCKING"))
# green along a desert's river: grass spilling down to the water under the palms
feature("river_tufts", PLANTS, L("oasis_tufts"), spots(3) + [near_water(4), near_land(48, land_id("sand_river"))])
# loose flint on the badlands' ground (the flint card's first option), in Esoterra: Core's own block
feature("badlands_flint", TOP, own("surface_flint", {"block": "esoterra_core:loose_flint", "pieces": ints(1, 3), "spread": 3,
                                                     "ground": f"{MOD}:flint_ground"}), spots("r2"))
feature("fine_sand", TOP, own("fine_sand", {}), [])

# ----------------------------------------------------------------------------------------------- the lands
LANDS = {}


def land(names, features):
    for name in names.split():
        assert name not in LANDS, name
        LANDS[name] = list(features)


land("minecraft:desert", ["dry_blend", "river_palms", "cacti", "dead_bushes", "desert_scrub_few", "desert_cane", "river_tufts"])
land("dune_sea", ["dry_blend"])
land("rocky_desert", ["dry_blend", "sandstone_boulders", "river_palms", "cacti", "dead_bushes_many", "desert_scrub", "desert_cane", "river_tufts"])
land("oasis", ["oasis_palms", "oasis_tall_palms", "oasis_stray_palms", "oasis_fan_palms", "oasis_tufts", "oasis_lilies", "oasis_cane", "grass"])
land("salt_flats", ["salt_rocks"])
# 0.46.2: what every savanna has, whichever part of it one stands in
SAVANNA_GROUND = ["dry_boulders", "termite_mounds"]
SAVANNA_GROWTH = ["meadow_grass", "acacia_scrub", "tall_grass_drifts", "stray_flowers"]   # (the wetland and the steppe have a grass of their own)
land("minecraft:savanna", ["savanna_acacias", "savanna_tall_acacias", "stray_baobabs", "stray_pools", *SAVANNA_GROUND, *SAVANNA_GROWTH])
land("baobab_woodland", ["giant_baobabs", "woodland_baobabs", "woodland_acacias", "stray_pools", *SAVANNA_GROUND, *SAVANNA_GROWTH])
land("savanna_wetland", ["wetland_pools", "wetland_acacias", "stray_baobabs", "sedge_beds", "wetland_grass", *SAVANNA_GROUND, *SAVANNA_GROWTH[1:]])
land("minecraft:savanna_plateau", ["plateau_acacias", "stray_windbent_acacias", "stray_baobabs", *SAVANNA_GROUND, *SAVANNA_GROWTH])
land("high_steppe", ["steppe_acacias", "stray_acacias", "steppe_grass", "steppe_flowers", *SAVANNA_GROUND, *SAVANNA_GROWTH[1:]])
land("minecraft:windswept_savanna", ["windswept_acacias", "stray_acacias", *SAVANNA_GROUND, *SAVANNA_GROWTH])
land("prairie", ["steep_ground", "dry_boulders", "prairie_great_oaks", "prairie_oaks", "prairie_acacias", "bushes_copses", "prairie_scrub", "prairie_grass", "meadow_grass",
                   "prairie_flowers", "stray_flowers"])
land("thorn_scrub", ["dry_blend", "sandstone_boulders", "termite_mounds", "thorn_trees", "river_palms", "acacia_scrub", "desert_scrub", "scrub_cacti",
                     "dead_bushes", "desert_cane", "river_tufts", "grass_few", "tall_grass_drifts"])
land("minecraft:badlands", ["dry_blend", "red_boulders", "cacti", "dead_bushes", "badlands_flint"])
land("minecraft:eroded_badlands", ["dry_blend", "dead_bushes", "badlands_flint"])
land("minecraft:wooded_badlands", ["dry_blend", "badlands_oaks", "red_boulders", "cacti", "dead_bushes", "grass_few", "badlands_flint"])
land("lone_monoliths", ["red_boulders", "dead_bushes", "badlands_flint"])
fringed(LANDS, SUBS)

# the lands with soil on their slopes, where steep ground shows its rock
STEEP = ["minecraft:savanna", "minecraft:savanna_plateau", "minecraft:windswept_savanna", "minecraft:wooded_badlands", "baobab_woodland",
         "savanna_wetland", "high_steppe", "thorn_scrub"]

# Vanilla's vegetation that Esoterra's replaces, out of every dry land with WWOO's whole set.
REPLACED = ["trees_savanna", "trees_windswept_savanna", "trees_badlands", "patch_tall_grass", "patch_tall_grass_2", "patch_grass_savanna",
            "patch_grass_badlands", "patch_grass_normal", "patch_grass_plain", "flower_warm", "flower_default", "patch_dead_bush_2",
            "patch_dead_bush_badlands", "patch_cactus_desert", "patch_cactus_decorated", "patch_sugar_cane_desert"]
# Immersive Weathering turns the water of a desert or badlands into blobs of earthen clay, for the bed of a dried up lake.
# The pack's dry lands have real seas and rivers: the clay lay on them as dark red rafts, over most of some rivers
LAKEBEDS = ["immersive_weathering:dry_lakebed", "immersive_weathering:dry_lakebed_large"]
# nothing grows on the dunes or the salt: Immersive Weathering's dune grass and soil patches go too
BARE = ["patch_pumpkin", "brown_mushroom_normal", "red_mushroom_normal", "patch_sugar_cane"]


def write_all(res_dir, write, tag):
    data = os.path.join(res_dir, "data", MOD)
    tag(MOD, "blocks", "palm_soil", ["#minecraft:dirt", "#minecraft:sand"])
    tag(MOD, "blocks", "dry_soil", ["#minecraft:sand", "#minecraft:terracotta", "#minecraft:dirt", "minecraft:sandstone", "minecraft:red_sandstone",
                                    "minecraft:smooth_sandstone", "minecraft:smooth_red_sandstone", "minecraft:gravel", "minecraft:calcite",
                                    f"{MOD}:salt_crust", f"{MOD}:salt_pan", f"{MOD}:yellow_salt_crust", f"{MOD}:orange_salt_crust",
                                    {"id": "create:limestone", "required": False}])
    tag(MOD, "blocks", "flint_ground", ["#minecraft:terracotta", "#minecraft:base_stone_overworld", "minecraft:red_sand",
                                        "minecraft:red_sandstone", "minecraft:coarse_dirt", "minecraft:gravel"])
    assert set(LANDS) == set(SUBS) | {"minecraft:" + key for key in LOOKS}
    assert not EXTRA.keys() & GROVES.keys() and not (EXTRA.keys() | GROVES.keys()) & PLACED.keys()
    order = [*GROVES, *EXTRA, *MASTER]
    steps = {key: value[0] for key, value in PLACED.items()}
    for key, (kind, placement) in GROVES.items():
        assert kind in TREES, kind
        steps[key] = PLANTS
        write(os.path.join(data, "worldgen", "placed_feature", "land", key + ".json"), {"feature": T(kind), "placement": placement})
    for key, (step, configured, placement) in EXTRA.items():
        steps[key] = step
        ref = configured
        if not isinstance(configured, str):
            ref = L(key)
            write(os.path.join(data, "worldgen", "configured_feature", "land", key + ".json"), configured)
        write(os.path.join(data, "worldgen", "placed_feature", "land", key + ".json"), {"feature": ref, "placement": placement})
    names, lands = {}, []
    for name, entry in SUBS.items():
        contents = zone_file(name, entry, {**SKY, "plains": 0x78A7FF}, {**MUSIC, "plains": None}) if entry[2]["kind"] == "zone" else biome_file(name, entry, SKY, CLIMATE, MUSIC)
        contents["has_precipitation"] = False
        write(os.path.join(data, "worldgen", "biome", name + ".json"), contents)
        names[f"biome.{MOD}.{name}"] = entry[0]
    for name, features in LANDS.items():
        assert len(features) == len(set(features)), f"{name} lists a feature twice"
        by_step = {}
        soil, sand = name in STEEP, land_id(name) in EXTRA["blown_sand"][1]["config"]["slopes"]
        for key in sorted(["dry_ground", *(["dry_steep_ground"] if soil else []), *(["blown_sand", "fine_sand"] if sand else []), *features], key=order.index):
            by_step.setdefault(steps[key], []).append(L(key))
        lands.append({"biomes": land_id(name), "features": by_step})
    mods = os.path.join(data, "forge", "biome_modifier")
    write(os.path.join(mods, "dry_strip.json"), {"type": f"{MOD}:strip_features", "biomes": [land["biomes"] for land in lands],
                                                "namespaces": ["wythers"], "features": ["minecraft:" + f for f in REPLACED] + LAKEBEDS})
    write(os.path.join(mods, "dry_bare_strip.json"), {"type": f"{MOD}:strip_features", "biomes": [land_id("dune_sea"), land_id("salt_flats")],
                                                     "namespaces": ["immersive_weathering"], "features": ["minecraft:" + f for f in BARE]})
    # the hidden desert landscapes stay wild: no well in them
    write(os.path.join(mods, "dry_wild_strip.json"), {"type": f"{MOD}:strip_features", "biomes": [land_id("oasis"), land_id("salt_flats")],
                                                     "features": ["minecraft:desert_well"]})
    # the savannas are grass: Immersive Weathering lays earthen clay and sandy dirt over every savanna in sheets, which
    # left the Baobab Woodland and the wetland mostly orange and the steppe's grass in scraps, and its dune grass
    # patches are rounds of yellow sand with dead bushes. (0.46.2: out of the plain savanna, its plateaus and its windswept
    # heights as well. The clay lay on those alone since 0.42.0 and stopped dead at the border of every other part.)
    write(os.path.join(mods, "dry_grass_strip.json"), {"type": f"{MOD}:strip_features",
                                                      "biomes": [land_id(k) if k in SUBS else "minecraft:" + k for k in SAVANNAS if k != "savanna_river"],
                                                      "features": ["immersive_weathering:earthen_clay", "immersive_weathering:sandy_dirt",
                                                                   "immersive_weathering:dune_grass_patch"]})
    for key, (grass, foliage) in LOOKS.items():
        write(os.path.join(mods, "dry_looks_" + key + ".json"),
              {"type": f"{MOD}:biome_looks", "biomes": "minecraft:" + key, "grass_color": grass, "foliage_color": foliage,
               "sky_color": SKY[key], "fog_color": 0xC0D8FF, "water_color": 0x3F76E4, "water_fog_color": 0x050533,
               **(SAVANNA_WATER if key in SAVANNAS else {}), "vanilla_sounds": True})
    return names, lands
