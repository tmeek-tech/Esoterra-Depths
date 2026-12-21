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
                               bush, count, rarity, heightmap, near_water, simple, weighted, patch, one_of, survives, clumps)

DRY = ["desert", "savanna", "savanna_plateau", "windswept_savanna", "badlands", "eroded_badlands", "wooded_badlands"]
BADLANDS = ["minecraft:badlands", "minecraft:eroded_badlands", "minecraft:wooded_badlands"]
# vanilla's own sky for every hot land (WWOO's is greyer), and its music
SKY = {key: 0x6EB1FF for key in DRY}
CLIMATE = {key: (2.0, 0.0) for key in DRY}
MUSIC = {key: None for key in DRY}
MUSIC["desert"] = "minecraft:music.overworld.desert"
for _key in ("badlands", "eroded_badlands", "wooded_badlands"):
    MUSIC[_key] = "minecraft:music.overworld.badlands"

# The vanilla biomes' colours (grass, foliage): dry greens that lean cool, never WWOO's yellow or vanilla's brown.
LOOKS = {"desert": (0xB4BE78, 0x8FA65C), "savanna": (0xA6BA6E, 0x7C9F52), "savanna_plateau": (0x9FB673, 0x789B55),
         "windswept_savanna": (0x9AB274, 0x759858), "badlands": (0xA3A86A, 0x8A9B58), "eroded_badlands": (0xA3A86A, 0x8A9B58),
         "wooded_badlands": (0x9CAB66, 0x7D9A52)}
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
    "dune_sea": part("Dune Sea", "desert", 0.34, (0xB9C07E, 0x93A860), sand=True),
    "rocky_desert": part("Rocky Desert", "desert", 0.26, (0xAEB877, 0x8EA262), sand=True),
    # over an oasis hollow: the site moves to the strongest point of the pits' own field near it, as the Karst Fields do
    "oasis": hidden("Oasis", "desert", 900, (64, 104), (0x71BD52, 0x4FA53C),
                    {"water_color": 0x3E8CE6, "water_fog_color": 0x0A2A5C}, tell={"field": "pits", "min": 0.62}, parent_ground=True),
    # pale blue brine (hue 211: blue, not WWOO's cyan)
    "salt_flats": hidden("Salt Flats", "desert", 1300, (170, 300), (0xB7C3A2, 0x9BAE8C),
                         {"water_color": 0x8DBDF2, "water_fog_color": 0x3A6FB5}, parent_ground=True),
    # ---- the savannas
    "baobab_woodland": part("Baobab Woodland", "savanna", 0.28, (0xAEC074, 0x84A656), heights=UPLAND),
    "savanna_wetland": part("Savanna Wetland", "savanna", 0.20, (0x82BB5C, 0x5FA443),
                            {"water_color": 0x4A8BE0, "water_fog_color": 0x0C2C5A}, heights=["lowland", "foothills"]),
    # a silver green: with less green in it the plateau read as grey stone from above
    "high_steppe": part("High Steppe", "savanna_plateau", 0.6, (0xAEC49C, 0x8CAA84)),
    # ---- the badlands (their red rock stays: Taran's card)
    "lone_monoliths": hidden("Lone Monoliths", "badlands", 1100, (150, 268), (0xA3A86A, 0x8A9B58), within=BADLANDS, parent_ground=True),
}
SUB_ROCKS = {}

# ----------------------------------------------------------------------------------------------- trees
PALM_SOIL, DRY_SOIL = f"{MOD}:palm_soil", f"{MOD}:dry_soil"
PODS = {"type": f"{MOD}:crown_pods", "probability": 0.6, "most": 3, "depth": 2}


def on(soil, feature):
    feature["config"]["ground"] = soil
    return feature


def palm(height, frond, lean):
    """A date palm of jungle wood: a bare stem with a slight lean and a head of fronds like a star from above, in two
    whorls: long ones out from the top of the wood that run level and then hang, short ones from the leaf over it that
    tip down between them, the sky showing between (the tree builder's palm crown). Pods hang under the head on most."""
    return on(PALM_SOIL, tree("jungle", height, crown("palm", frond, ints(2, 3), 0.72), lean=lean, bend=0.5, decorators=[PODS]))


def acacia(height, radius, tip, lean=(0.08, 0.32), chance=0.7):
    """An umbrella acacia: a leaning stem that forks low into leaders, each under a flat pad of leaves."""
    return tree("acacia", height, crown("flat", radius, 2, 0.28, tip), lean=lean, bend=0.5,
                fork={"chance": chance, "at": floats(0.4, 0.62), "leaders": ints(2, 3), "spread": 0.5},
                branches=branches(ints(2, 4), 0.55, ints(2, 4), 0.5, 0.0))


def baobab(height, width, boughs, length, logs=256):
    """A baobab of acacia wood, grey all round: a bottle trunk four or five blocks through, kept wide to its top, and a
    crown of short stout boughs that splay out bare under thin flat pads of leaves, so the wood shows from the ground."""
    b = tree("acacia", height, crown("flat", ints(2, 3), 2, 0.3, 2), width=width,
             branches=branches(boughs, 0.84, length, 0.45, 0.0), roots={"count": ints(3, 5), "length": ints(2, 3), "flare": True})
    b["config"]["trunk"] = simple("minecraft:acacia_wood", axis="y")
    b["config"]["max_logs"] = logs
    return b


TREES = {
    "date_palm": palm((7, 10), ints(3, 4), (0.04, 0.26)),
    "tall_date_palm": palm((11, 14), ints(4, 5), (0.02, 0.18)),
    "umbrella_acacia": acacia((6, 8), ints(3, 4), 3),
    "tall_umbrella_acacia": acacia((9, 12), ints(4, 5), 3, chance=0.85),
    "baobab": baobab((8, 11), 4, ints(6, 9), ints(3, 5)),
    # One in a wide stretch of woodland. Its trunk alone is some 200 logs, inside Falling Trees' 256 with its boughs.
    "giant_baobab": baobab((9, 10), 5, ints(7, 9), ints(4, 5)),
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
    "oasis_palms": ("date_palm", trees(5, (), near_water(7, 64))),
    "oasis_tall_palms": ("tall_date_palm", trees(2, (), near_water(5, 64))),
    "oasis_stray_palms": ("date_palm", trees("r3", dense(0.55, 0.8, LUSH))),
    # the savanna: loose groves a few trees wide, wide grass between, a lone tree here and there
    "savanna_acacias": ("umbrella_acacia", trees(2, dense(0.6, 0.82, floor=0.035))),
    "savanna_tall_acacias": ("tall_umbrella_acacia", trees(1, dense(0.72, 0.9))),
    "plateau_acacias": ("umbrella_acacia", trees(1, dense(0.55, 0.8, floor=0.03))),
    # the Baobab Woodland: baobabs well apart over the grass, a few acacias where they stand thinnest
    "woodland_baobabs": ("baobab", trees("r2", dense(0.3, 0.6, floor=0.1))),
    "woodland_acacias": ("umbrella_acacia", trees(1, dense(0.7, 0.88, KIND))),
    "wetland_acacias": ("umbrella_acacia", trees(1, dense(0.68, 0.88))),
    "steppe_acacias": ("windbent_acacia", trees("r3", dense(0.6, 0.85, floor=0.03))),
    "windswept_acacias": ("windbent_acacia", trees(2, dense(0.45, 0.75, floor=0.05))),
    "badlands_oaks": ("badlands_oak", trees(3, dense(0.35, 0.65, floor=0.04))),
}

# ----------------------------------------------------------------------------------------------- ground and low growth
LOCAL, PLANTS, TOP = "local_modifications", "vegetal_decoration", "top_layer_modification"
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
    {"biomes": land_id("lone_monoliths"), "land": "monolith"}], "pale": LIMESTONE}), [])
# bare rock on the savannas' steep slopes, and on the wooded badlands' where soil lies on them
feature("dry_steep_ground", LOCAL, own("steep_ground", {
    "biomes": f"#{MOD}:family/dry",
    "rocks": [{"biomes": f"#{MOD}:rock/terracotta", "rock": simple("minecraft:terracotta"),
               "scree": weighted(("minecraft:red_sand", 3), ("minecraft:terracotta", 1))}],
    "rock": weighted(("minecraft:stone", 5), ("minecraft:andesite", 2)),
    "scree": weighted(("minecraft:gravel", 3), ("minecraft:stone", 1), ("minecraft:coarse_dirt", 1)), "slope": 5, "scree_cover": 0.5}), [])
feature("wetland_pools", LOCAL, own("waterhole", {}), [count(3), *FLOOR])
# stone lying about in fields of it, the land open between
feature("sandstone_boulders", LOCAL, boulder(weighted(("minecraft:sandstone", 4), ("minecraft:smooth_sandstone", 1)), ints(1, 3), (0.5, 0.9), 0.45),
        [count(1), IN_SQUARE, *dense(0.62, 0.82, KIND), heightmap("WORLD_SURFACE_WG"), BIOME])
feature("red_boulders", LOCAL, boulder(weighted(("minecraft:red_sandstone", 3), ("minecraft:smooth_red_sandstone", 2), ("minecraft:terracotta", 1)),
                                       ints(1, 3), (0.5, 0.95), 0.4),
        [rarity(2), IN_SQUARE, *dense(0.6, 0.82, KIND), heightmap("WORLD_SURFACE_WG"), BIOME])
# dark rock standing out of the Salt Flats' crust here and there, a few together
feature("salt_rocks", LOCAL, boulder(weighted(("minecraft:andesite", 3), ("minecraft:tuff", 2), ("minecraft:stone", 1)), ints(1, 3), (0.5, 0.9), 0.4),
        [rarity(2), IN_SQUARE, *dense(0.8, 0.93, KIND), heightmap("WORLD_SURFACE_WG"), BIOME])
feature("dry_boulders", LOCAL, boulder(weighted(("minecraft:stone", 4), ("minecraft:andesite", 1)), ints(1, 2), (0.6, 1.0), 0.4), [rarity(5), *FLOOR])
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
        spots(1, dense(0.35, 0.65, LUSH)))
feature("oasis_lilies", PLANTS, patch(simple(f"{MOD}:dune_lily"), tries=5, xz=3, y=1, survive=f"{MOD}:dune_lily"),
        spots("r2") + [near_water(4)])
# the Savanna Wetland: sedge in beds on the damp ground between its pools
feature("sedge_beds", PLANTS, patch(weighted((f"{MOD}:sedge", 5), (f"{MOD}:tall_sedge", 2), ("minecraft:grass", 2)), tries=44, xz=6, y=2,
                                    survive="minecraft:grass"), spots(4, dense(0.45, 0.75, LUSH, floor=0.06)))
feature("wetland_grass", PLANTS, patch(weighted(("minecraft:tall_grass", 3), ("minecraft:grass", 3)), tries=56), spots(6, dense(0.2, 0.55, LUSH, floor=0.35)))
# the High Steppe: short grass over all of it, small flowers in a few drifts
feature("steppe_grass", PLANTS, patch(simple("minecraft:grass"), tries=64), spots(8, dense(0.1, 0.4, LUSH, floor=0.55)))
feature("steppe_flowers", PLANTS, clumps(("minecraft:azure_bluet", 3), ("minecraft:oxeye_daisy", 2), ("minecraft:allium", 1), groups=5, reach=6),
        spots(1, dense(0.72, 0.9, MEADOW)))
# loose flint on the badlands' ground (the flint card's first option), in Esoterra: Core's own block
feature("badlands_flint", TOP, own("surface_flint", {"block": "esoterra_core:loose_flint", "pieces": ints(1, 3), "spread": 3,
                                                     "ground": f"{MOD}:flint_ground"}), spots("r2"))

# ----------------------------------------------------------------------------------------------- the lands
LANDS = {}


def land(names, features):
    for name in names.split():
        assert name not in LANDS, name
        LANDS[name] = list(features)


land("minecraft:desert", ["cacti", "dead_bushes", "desert_scrub_few", "desert_cane"])
land("dune_sea", [])
land("rocky_desert", ["sandstone_boulders", "cacti", "dead_bushes_many", "desert_scrub", "desert_cane"])
land("oasis", ["oasis_palms", "oasis_tall_palms", "oasis_stray_palms", "oasis_fan_palms", "oasis_tufts", "oasis_lilies", "oasis_cane", "grass"])
land("salt_flats", ["salt_rocks"])
land("minecraft:savanna", ["savanna_acacias", "savanna_tall_acacias", "acacia_scrub", "dry_boulders", "termite_mounds", "meadow_grass",
                           "tall_grass_drifts", "stray_flowers"])
land("baobab_woodland", ["giant_baobabs", "woodland_baobabs", "woodland_acacias", "termite_mounds", "grass", "tall_grass_drifts"])
land("savanna_wetland", ["wetland_pools", "wetland_acacias", "sedge_beds", "wetland_grass", "stray_flowers"])
land("minecraft:savanna_plateau", ["plateau_acacias", "acacia_scrub", "dry_boulders", "meadow_grass", "tall_grass_drifts"])
land("high_steppe", ["steppe_acacias", "dry_boulders", "steppe_grass", "steppe_flowers"])
land("minecraft:windswept_savanna", ["windswept_acacias", "dry_boulders", "grass", "tall_grass_drifts"])
land("minecraft:badlands", ["red_boulders", "cacti", "dead_bushes", "badlands_flint"])
land("minecraft:eroded_badlands", ["dead_bushes", "badlands_flint"])
land("minecraft:wooded_badlands", ["badlands_oaks", "red_boulders", "cacti", "dead_bushes", "grass_few", "badlands_flint"])
land("lone_monoliths", ["red_boulders", "dead_bushes", "badlands_flint"])

# the lands with soil on their slopes, where steep ground shows its rock
STEEP = ["minecraft:savanna", "minecraft:savanna_plateau", "minecraft:windswept_savanna", "minecraft:wooded_badlands", "baobab_woodland",
         "savanna_wetland", "high_steppe"]

# Vanilla's vegetation that Esoterra's replaces, out of every dry land with WWOO's whole set.
REPLACED = ["trees_savanna", "trees_windswept_savanna", "trees_badlands", "patch_tall_grass", "patch_tall_grass_2", "patch_grass_savanna",
            "patch_grass_badlands", "patch_grass_normal", "patch_grass_plain", "flower_warm", "flower_default", "patch_dead_bush_2",
            "patch_dead_bush_badlands", "patch_cactus_desert", "patch_cactus_decorated", "patch_sugar_cane_desert"]
# nothing grows on the dunes or the salt: Immersive Weathering's dune grass and soil patches go too
BARE = ["patch_pumpkin", "brown_mushroom_normal", "red_mushroom_normal", "patch_sugar_cane"]


def write_all(res_dir, write, tag):
    data = os.path.join(res_dir, "data", MOD)
    tag(MOD, "blocks", "palm_soil", ["#minecraft:dirt", "#minecraft:sand"])
    tag(MOD, "blocks", "dry_soil", ["#minecraft:sand", "#minecraft:terracotta", "#minecraft:dirt", "minecraft:sandstone", "minecraft:red_sandstone",
                                    "minecraft:smooth_sandstone", "minecraft:smooth_red_sandstone", "minecraft:gravel", "minecraft:calcite",
                                    f"{MOD}:salt_crust", f"{MOD}:salt_pan", f"{MOD}:yellow_salt_crust", f"{MOD}:orange_salt_crust",
                                    {"id": "create:limestone", "required": False}])
    # WWOO's beach cliffs turn sand over a drop into stone in every chunk near a beach: not the Dune Sea's
    # (world.surface.land.DryGroundFeature.keepsSand)
    tag(MOD, "worldgen/biome", "keeps_sand", [land_id("dune_sea")])
    # WWOO's riverside trees, beach cliffs and desert edges have no biome filter, so they grow wherever their chunk
    # reaches: these lands take only what they list themselves (world.surface.land.OwnLands)
    tag(MOD, "worldgen/biome", "keeps_to_itself", [land_id("dune_sea"), land_id("salt_flats"), land_id("oasis")])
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
        contents = biome_file(name, entry, SKY, CLIMATE, MUSIC)
        contents["has_precipitation"] = False
        write(os.path.join(data, "worldgen", "biome", name + ".json"), contents)
        names[f"biome.{MOD}.{name}"] = entry[0]
    for name, features in LANDS.items():
        assert len(features) == len(set(features)), f"{name} lists a feature twice"
        by_step = {}
        soil = name in STEEP
        for key in sorted(["dry_ground", *(["dry_steep_ground"] if soil else []), *features], key=order.index):
            by_step.setdefault(steps[key], []).append(L(key))
        lands.append({"biomes": land_id(name), "features": by_step})
    mods = os.path.join(data, "forge", "biome_modifier")
    write(os.path.join(mods, "dry_strip.json"), {"type": f"{MOD}:strip_features", "biomes": [land["biomes"] for land in lands],
                                                "namespaces": ["wythers"], "features": ["minecraft:" + f for f in REPLACED]})
    write(os.path.join(mods, "dry_bare_strip.json"), {"type": f"{MOD}:strip_features", "biomes": [land_id("dune_sea"), land_id("salt_flats")],
                                                     "namespaces": ["immersive_weathering"], "features": ["minecraft:" + f for f in BARE]})
    # the hidden desert landscapes stay wild: no well in them. And no dry lake bed: Immersive Weathering turns a desert's
    # water into blobs of earthen clay, which left dark red islands all over the Oasis's pool
    write(os.path.join(mods, "dry_wild_strip.json"), {"type": f"{MOD}:strip_features", "biomes": [land_id("oasis"), land_id("salt_flats")],
                                                     "features": ["minecraft:desert_well", "immersive_weathering:dry_lakebed",
                                                                  "immersive_weathering:dry_lakebed_large"]})
    # the savannas' own lands are grass: Immersive Weathering lays earthen clay and sandy dirt over every savanna in
    # sheets, which left the Baobab Woodland and the wetland mostly orange and the steppe's silver grass in scraps, and
    # its dune grass patches are rounds of yellow sand with dead bushes
    write(os.path.join(mods, "dry_grass_strip.json"), {"type": f"{MOD}:strip_features",
                                                      "biomes": [land_id("baobab_woodland"), land_id("savanna_wetland"), land_id("high_steppe")],
                                                      "features": ["immersive_weathering:earthen_clay", "immersive_weathering:sandy_dirt",
                                                                   "immersive_weathering:dune_grass_patch"]})
    for key, (grass, foliage) in LOOKS.items():
        write(os.path.join(mods, "dry_looks_" + key + ".json"),
              {"type": f"{MOD}:biome_looks", "biomes": "minecraft:" + key, "grass_color": grass, "foliage_color": foliage,
               "sky_color": SKY[key], "fog_color": 0xC0D8FF, "water_color": 0x3F76E4, "water_fog_color": 0x050533, "vanilla_sounds": True})
    return names, lands
