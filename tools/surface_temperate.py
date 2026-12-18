"""The temperate lands (biome overhaul, Phase 2 of six, 0.39.9): plains, forests, birch and dark forests. Called from
surface.py, whose shared tags and tree builder this phase grows on.

The plan: Taran's "Esoterra's own biome overhaul" doc (https://claude.ai/artifact/PrDcu3b4jtSBQG9Rqtbawi), its Phase 2,
and the cards in the Phase 2 thread (built on the first option of each until Taran answers: fresh cool greens; bracket
fungus pale cream under a grey-brown top; glowcaps soft light blue, lit only at night; gold birch stands one in five;
the Silverwood's leaves pale silver-green; clover lying low like pink petals; Rootheave Wood's knolls arched over by
oak-wood roots; the lands laid over the caves as they are, the caves unchanged; forest edges in this phase).

This module writes, for the seven vanilla biomes of the temperate family (esoterra_depths:family/temperate):
  - the sub-biomes: 8 parts and tells, 3 forest edges and 3 hidden landscapes, each a real biome of its own
    (data/esoterra_depths/worldgen/biome/<name>.json, its own colours and music; its parent's features, carvers, mob
    spawns and climate come from world.surface.SubBiomeModifier) and its entry in the sub_biome registry;
  - WWOO taken out of them (forge/biome_modifier/temperate_strip: every wythers: feature, and vanilla's own trees,
    grass and flowers, which Esoterra's replace; vanilla's mushrooms, sugar cane, pumpkins, ores, springs and geodes
    stay), the vanilla biomes' colours and sounds (temperate_looks), and every temperate land's own features in one list
    (temperate_lands, world.surface.LandFeaturesModifier: one file, so every land gets them in one order and the game
    never meets two features in opposite orders);
  - the trees (tree/<kind>, the tree builder) and bushes, grass, flowers, clover, glowcaps, leaf litter (Immersive
    Weathering's leaf piles), fallen logs, snags and stumps, boulders, root knolls, karst pavement, calcite terraces,
    bare rock on steep slopes with scree under it, and the rock lands' stone near the surface (WWOO's, as Esoterra's);
  - the birch leaves' colours by place (assets/esoterra_depths/leaf_tints.json, client.LeafTints).
"""
import os

MOD = "esoterra_depths"
TEMPERATE = ["plains", "sunflower_plains", "forest", "flower_forest", "birch_forest", "old_growth_birch_forest", "dark_forest"]
BIRCH_FORESTS = ["minecraft:birch_forest", "minecraft:old_growth_birch_forest"]
# the open lands a forest edge lines (the pack's own biomes: the edges find their neighbours from the climate)
OPEN_LANDS = ["minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "minecraft:savanna", "minecraft:savanna_plateau",
              "minecraft:snowy_plains"]
# the lighter woods a dark forest's edge lines as well
LIGHT_WOODS = ["minecraft:forest", "minecraft:flower_forest", *BIRCH_FORESTS]
ALL_BANDS = ["lowland", "foothills", "montane", "alpine", "snow"]
LOW = ["lowland", "foothills"]
UPLAND = ["lowland", "foothills", "montane"]


# ----------------------------------------------------------------------------------------------- helpers
def bs(name, **props):
    s = {"Name": name}
    if props:
        s["Properties"] = {k: str(v).lower() for k, v in props.items()}
    return s


def simple(name, **props): return {"type": "minecraft:simple_state_provider", "state": bs(name, **props)}


def weighted(*pairs):
    """A weighted state provider: (block, weight) or ((block, {props}), weight)."""
    out = []
    for b, w in pairs:
        out.append({"data": bs(b[0], **b[1]) if isinstance(b, tuple) else bs(b), "weight": w})
    return {"type": "minecraft:weighted_state_provider", "entries": out}


def ints(lo, hi): return lo if lo == hi else {"type": "minecraft:uniform", "value": {"min_inclusive": lo, "max_inclusive": hi}}


def floats(lo, hi): return lo if lo == hi else {"type": "minecraft:uniform", "value": {"min_inclusive": lo, "max_exclusive": hi}}


LIMESTONE = {"type": f"{MOD}:fallback", "blocks": ["create:limestone", "minecraft:calcite"]}
IN_SQUARE, BIOME = {"type": "minecraft:in_square"}, {"type": "minecraft:biome"}
NO_WATER = {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0}


def count(n): return {"type": "minecraft:count", "count": n}


def rarity(n): return {"type": "minecraft:rarity_filter", "chance": n}


def heightmap(h): return {"type": "minecraft:heightmap", "heightmap": h}


def bands(*b): return {"type": f"{MOD}:height_band", "bands": list(b)}


def near_water(radius, above=6): return {"type": f"{MOD}:near_water", "radius": radius, "above": above}


def cave_field(field, lo, hi): return {"type": f"{MOD}:cave_field", "field": field, "min": lo, "max": hi}


AIR = {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"}}


def survives(block):
    return {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
        {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
        {"type": "minecraft:would_survive", "state": bs(block)}]}}


def patch(provider, tries=32, xz=7, y=3, survive=None):
    """A random patch of one block from a provider, each only on air (and where block would survive)."""
    return {"type": "minecraft:random_patch", "config": {"tries": tries, "xz_spread": xz, "y_spread": y, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": provider}},
        "placement": [survives(survive) if survive else AIR]}}}


def flowers(provider, tries=64, xz=6, y=2):
    return {"type": "minecraft:flower", "config": {"tries": tries, "xz_spread": xz, "y_spread": y, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": provider}}, "placement": [AIR]}}}


# ----------------------------------------------------------------------------------------------- trees
def tree(wood, height, crown, width=1, lean=(0, 0), bend=0.0, fork=None, branches=None, roots=None, decorators=(), leaves=None):
    c = {"trunk": simple(f"minecraft:{wood}_log", axis="y"), "leaves": simple(leaves or f"minecraft:{wood}_leaves"),
         "height": ints(*height), "width": width, "lean": floats(*lean), "bend": bend, "crown": crown}
    if fork: c["fork"] = fork
    if branches: c["branches"] = branches
    if roots: c["roots"] = roots
    if decorators: c["decorators"] = list(decorators)
    return {"type": f"{MOD}:tree", "config": c}


def crown(shape, radius, height, gaps=0.3, tip=0, tiers=0):
    c = {"shape": shape, "radius": radius, "height": height, "gaps": gaps}
    if tip: c["tip_radius"] = tip
    if tiers: c["tiers"] = tiers
    return c


def branches(n, frm, length, rise=0.5, droop=0.0, twigs=True):
    b = {"count": n, "from": frm, "length": length, "rise": rise, "droop": droop}
    if not twigs: b["twigs"] = False
    return b


BEES = {"type": "minecraft:beehive", "probability": 0.02}
BRACKETS = {"type": f"{MOD}:bracket_fungus", "block": simple(f"{MOD}:bracket_fungus"), "probability": 0.55, "most": 5, "low": 1, "high": 9}


def blossoms(white=False, probability=0.4):
    c = "white_" if white else ""
    return {"type": f"{MOD}:hanging_blossoms", "body": simple(f"{MOD}:{c}wisteria_blossoms_plant"), "tip": simple(f"{MOD}:{c}wisteria_blossoms"),
            "probability": probability, "length": ints(2, 5)}


def climbing(white=False):
    c = "white_" if white else ""
    return {"type": f"{MOD}:climbing_wisteria", "leaves": simple(f"{MOD}:{c}wisteria_leaves"), "body": simple(f"{MOD}:{c}wisteria_blossoms_plant"),
            "tip": simple(f"{MOD}:{c}wisteria_blossoms"), "probability": 1.0, "length": ints(2, 4)}


def great_oak(*extra, bees=0.02):
    """A broad old oak: a thick trunk (a plus three wide, 0.39.9) forking into two-wide leaders, long climbing
    branches, round crowns, roots gripping the ground."""
    return tree("oak", (12, 16), crown("round", ints(3, 4), ints(4, 5), 0.3, 3), width=3, lean=(0.0, 0.06),
                fork={"chance": 0.75, "at": floats(0.45, 0.6), "leaders": ints(2, 3), "spread": 0.4},
                branches=branches(ints(5, 7), 0.4, ints(5, 7), 0.55, 0.2),
                roots={"count": ints(4, 6), "length": ints(2, 4)},
                decorators=[dict(BEES, probability=bees), *extra])


def wisteria(white=False):
    """Wisteria (Taran, 17 Dec 2026): a twisting grey trunk of acacia logs, forking low, under a broad flat-topped
    crown of flowering leaves hung with blossoms 2 to 5 blocks long; bees nest in it now and then."""
    c = "white_" if white else ""
    return tree("acacia", (6, 9), crown("round", ints(3, 4), ints(2, 3), 0.3, 3), lean=(0.15, 0.35), bend=0.5,
                fork={"chance": 0.65, "at": floats(0.45, 0.65), "leaders": ints(2, 3), "spread": 0.55},
                branches=branches(ints(3, 5), 0.5, ints(3, 5), 0.25, 0.25),
                decorators=[blossoms(white), {"type": "minecraft:beehive", "probability": 0.05}],
                leaves=f"{MOD}:{c}wisteria_leaves")


TREES = {
    # the common forest oak, varied: leaning a little, a few branches, a round crown
    "oak": tree("oak", (6, 9), crown("round", ints(2, 3), ints(3, 4), 0.3, 2), lean=(0.0, 0.12), bend=0.3,
                branches=branches(ints(2, 4), 0.5, ints(2, 4), 0.55, 0.1)),
    # a tall oak toward a wood's heart, now and then forked
    "tall_oak": tree("oak", (10, 14), crown("round", 3, ints(4, 5), 0.3, 2), lean=(0.0, 0.1),
                     fork={"chance": 0.35, "at": floats(0.6, 0.75), "leaders": 2, "spread": 0.3},
                     branches=branches(ints(3, 5), 0.45, ints(3, 5), 0.55, 0.1)),
    "great_oak": great_oak(),
    # the Old Oakwood's oaks: great oaks with shelves of bracket fungus on their trunks
    "old_oak": great_oak(BRACKETS, bees=0.01),
    # an old oak that wisteria climbs: patches of its crown flowering, blossoms hanging from them (Taran's card: trees,
    # and vines on old oaks)
    "old_oak_wisteria": great_oak(climbing()),
    "old_oak_white_wisteria": great_oak(climbing(True)),
    # the common birch, slender and straight
    "birch": tree("birch", (8, 12), crown("round", 2, ints(4, 5), 0.3, 2), lean=(0.0, 0.06),
                  branches=branches(ints(1, 3), 0.6, ints(1, 2), 0.8, 0.0, False)),
    # the old birches of the old growth birch forests and the Silverwood, tall and leaning a little
    "tall_birch": tree("birch", (18, 24), crown("round", ints(2, 3), ints(6, 8), 0.3, 2), lean=(0.02, 0.1), bend=0.5,
                       branches=branches(ints(3, 5), 0.55, ints(2, 3), 0.8, 0.0, False)),
    # the dark forest's oaks: a 2x2 trunk, a wide low crown
    "dark_oak": tree("dark_oak", (6, 9), crown("round", ints(3, 4), ints(3, 4), 0.2, 3), width=2,
                     branches=branches(ints(3, 5), 0.4, ints(3, 4), 0.3, 0.1),
                     roots={"count": ints(2, 4), "length": ints(1, 2), "flare": True}),
    # the Deepwood's dark oaks, the tallest: a high crown over a trunk with shelves of bracket fungus
    "tall_dark_oak": tree("dark_oak", (14, 20), crown("round", ints(4, 5), ints(4, 5), 0.25, 3), width=2,
                          fork={"chance": 0.3, "at": floats(0.65, 0.8), "leaders": 2, "spread": 0.25},
                          branches=branches(ints(5, 7), 0.5, ints(4, 6), 0.35, 0.1),
                          roots={"count": ints(4, 6), "length": ints(2, 3), "flare": True},
                          decorators=[dict(BRACKETS, probability=0.35, high=12)]),
    "wisteria": wisteria(),
    "white_wisteria": wisteria(True),
    # a smaller fir for the temperate lands' montane band and foothills
    "small_fir": tree("spruce", (11, 15), crown("cone", 3, ints(9, 12), 0.2, 1, 4),
                      branches=branches(ints(6, 9), 0.3, ints(2, 3), 0.05, 0.3, False)),
}


def bush(wood, leaves=None):
    """A bush as vanilla's jungle bush: one log under a mound of leaves."""
    return {"type": "minecraft:tree", "config": {
        "decorators": [], "dirt_provider": simple("minecraft:dirt"), "force_dirt": False, "ignore_vines": False,
        "foliage_placer": {"type": "minecraft:bush_foliage_placer", "height": 2, "offset": 1, "radius": 2},
        "foliage_provider": simple(leaves or f"minecraft:{wood}_leaves"),
        "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 0, "lower_size": 0, "upper_size": 0},
        "trunk_placer": {"type": "minecraft:straight_trunk_placer", "base_height": 1, "height_rand_a": 0, "height_rand_b": 0},
        "trunk_provider": simple(f"minecraft:{wood}_log", axis="y")}}


def pick(default, *chances):
    """A random selector: each (configured feature id, chance) in turn, else the default. The selector takes placed
    features, so each is given inline with no placement of its own (the tree ids name configured features only)."""
    inline = lambda f: {"feature": f, "placement": []}
    return {"type": "minecraft:random_selector", "config": {
        "features": [{"chance": ch, "feature": inline(f)} for f, ch in chances], "default": inline(default)}}


# grey stone with granite in patches some 20 blocks across, about a third of it (vanilla's noise_threshold_provider)
GRANITE_PATCHES = {"type": "minecraft:noise_threshold_provider", "seed": 4417, "noise": {"firstOctave": 0, "amplitudes": [1.0]},
                   "scale": 0.05, "threshold": 0.15, "high_chance": 1.0, "default_state": bs("minecraft:granite"),
                   "low_states": [bs("minecraft:stone")], "high_states": [bs("minecraft:granite")]}
T = lambda k: f"{MOD}:tree/{k}"
L = lambda k: f"{MOD}:land/{k}"
# configured features of the lands (configured_feature/land/<name>)
PILES = {f"minecraft:{w}_leaves": f"immersive_weathering:{w}_leaf_pile" for w in ("oak", "birch", "dark_oak", "spruce", "acacia")}
MOSS = simple("minecraft:moss_carpet")
CLOVER = weighted(*(((f"{MOD}:clover", {"facing": f, "flower_amount": n}), 1) for f in ("north", "east", "south", "west") for n in (1, 2, 3, 4)))
CONFIGURED = {
    "bush_oak": bush("oak"),
    "bush_birch": bush("birch"),
    "bush_dark_oak": bush("dark_oak"),
    # wisteria, purple on most trees and white on about one in four (Taran's card)
    "wisteria": pick(T("wisteria"), (T("white_wisteria"), 0.25)),
    "old_oak_wisteria": pick(T("old_oak_wisteria"), (T("old_oak_white_wisteria"), 0.25)),
    # grass and ferns
    "grass": patch(weighted(("minecraft:grass", 8), ("minecraft:tall_grass", 1)), tries=48),
    "meadow_grass": patch(weighted(("minecraft:grass", 5), ("minecraft:tall_grass", 3)), tries=64),
    "tall_grass": patch(weighted(("minecraft:tall_grass", 3), ("minecraft:large_fern", 1), ("minecraft:grass", 2)), tries=48),
    "forest_grass": patch(weighted(("minecraft:grass", 6), ("minecraft:fern", 2), ("minecraft:tall_grass", 1)), tries=40),
    "ferns": patch(weighted(("minecraft:fern", 4), ("minecraft:large_fern", 2), ("minecraft:grass", 1)), tries=48, xz=6),
    # flowers: mostly cool colours, the warm ones (dandelions, poppies) bright spots among them (Taran's warm colours card)
    "meadow_flowers": flowers(weighted(("minecraft:cornflower", 3), ("minecraft:oxeye_daisy", 3), ("minecraft:azure_bluet", 2),
                                       ("minecraft:allium", 1), ("minecraft:dandelion", 1), ("minecraft:poppy", 1))),
    "forest_flowers": flowers(weighted(("minecraft:lily_of_the_valley", 3), ("minecraft:allium", 1), ("minecraft:oxeye_daisy", 1),
                                       ("minecraft:azure_bluet", 1)), tries=32),
    "birch_flowers": flowers(weighted(("minecraft:oxeye_daisy", 3), ("minecraft:azure_bluet", 2), ("minecraft:lily_of_the_valley", 2),
                                      ("minecraft:cornflower", 2), ("minecraft:dandelion", 1), ("minecraft:poppy", 1))),
    "white_flowers": flowers(weighted(("minecraft:lily_of_the_valley", 3), ("minecraft:oxeye_daisy", 3), ("minecraft:azure_bluet", 2)), tries=40),
    "flower_forest_flowers": flowers(weighted(("minecraft:allium", 3), ("minecraft:cornflower", 3), ("minecraft:lily_of_the_valley", 2),
                                              ("minecraft:white_tulip", 2), ("minecraft:pink_tulip", 2), ("minecraft:oxeye_daisy", 2),
                                              ("minecraft:azure_bluet", 2), ("minecraft:poppy", 1), ("minecraft:dandelion", 1)), tries=96, xz=7),
    "tall_flowers": patch(weighted(("minecraft:lilac", 3), ("minecraft:peony", 2), ("minecraft:rose_bush", 1)), tries=16, xz=6),
    "sunflowers": patch(simple("minecraft:sunflower"), tries=12, xz=6),
    "clover": patch(CLOVER, tries=40, xz=5, y=2, survive=f"{MOD}:clover"),
    "heath_shrubs": patch(weighted(("minecraft:azalea", 3), ("minecraft:flowering_azalea", 1)), tries=24, xz=6, survive="minecraft:azalea"),
    # small rings of glowcaps here and there (Taran's night glow card: a few places), not a carpet
    "glowcaps": patch(simple(f"{MOD}:pale_glowcap"), tries=16, xz=3, y=2, survive=f"{MOD}:pale_glowcap"),
    "moss": {"type": "minecraft:disk", "config": {"state_provider": {"fallback": simple("minecraft:moss_block"), "rules": []},
                                                  "target": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:grass_block", "minecraft:dirt", "minecraft:podzol"]},
                                                  "radius": ints(2, 4), "half_height": 1}},
    # wood floors: leaf litter under the trees (Immersive Weathering's piles, which take the colour of the leaves above),
    # fallen logs, snags and stumps
    "leaf_litter": {"type": f"{MOD}:leaf_litter", "config": {"piles": PILES, "tries": 14, "reach": 20, "layers": ints(0, 1)}},
    "deep_leaf_litter": {"type": f"{MOD}:leaf_litter", "config": {"piles": PILES, "tries": 44, "reach": 24, "layers": ints(1, 4)}},
    "fallen_oak": {"type": f"{MOD}:fallen_log", "config": {"log": simple("minecraft:oak_log"), "length": ints(4, 9), "moss": 0.6, "moss_block": MOSS,
                                                           "top": weighted(("minecraft:brown_mushroom", 2), ("minecraft:red_mushroom", 1), ("minecraft:fern", 2)),
                                                           "top_chance": 0.12}},
    "fallen_birch": {"type": f"{MOD}:fallen_log", "config": {"log": simple("minecraft:birch_log"), "length": ints(3, 7), "moss": 0.35, "moss_block": MOSS}},
    "fallen_dark_oak": {"type": f"{MOD}:fallen_log", "config": {"log": simple("minecraft:dark_oak_log"), "length": ints(4, 8), "moss": 0.7, "moss_block": MOSS,
                                                                "top": weighted(("minecraft:brown_mushroom", 2), ("minecraft:red_mushroom", 1)), "top_chance": 0.2}},
    "oak_snag": {"type": f"{MOD}:dead_wood", "config": {"kind": "snag", "log": simple("minecraft:oak_log"), "height": ints(4, 8), "moss_block": MOSS,
                                                        "moss": 0.4, "bracket": simple(f"{MOD}:bracket_fungus"), "bracket_chance": 0.5}},
    "oak_stump": {"type": f"{MOD}:dead_wood", "config": {"kind": "stump", "log": simple("minecraft:oak_log"), "height": ints(1, 2), "moss_block": MOSS,
                                                         "moss": 0.8}},
    "dark_oak_snag": {"type": f"{MOD}:dead_wood", "config": {"kind": "snag", "log": simple("minecraft:dark_oak_log"), "height": ints(5, 9),
                                                             "moss_block": MOSS, "moss": 0.5, "bracket": simple(f"{MOD}:bracket_fungus"),
                                                             "bracket_chance": 0.6}},
    # stone
    "granite_boulder": {"type": f"{MOD}:boulder", "config": {"block": weighted(("minecraft:granite", 6), ("minecraft:andesite", 1)),
                                                             "radius": ints(2, 4), "flatten": floats(0.55, 0.95), "sink": 0.35, "moss": 0.25,
                                                             "moss_block": MOSS}},
    "small_granite_boulder": {"type": f"{MOD}:boulder", "config": {"block": simple("minecraft:granite"), "radius": ints(1, 2),
                                                                   "flatten": floats(0.6, 1.0), "sink": 0.4, "moss": 0.2, "moss_block": MOSS}},
    "stone_boulder": {"type": f"{MOD}:boulder", "config": {"block": weighted(("minecraft:stone", 4), ("minecraft:andesite", 1)),
                                                           "radius": ints(1, 2), "flatten": floats(0.6, 1.0), "sink": 0.4, "moss": 0.4,
                                                           "moss_block": MOSS}},
    "pale_stone": {"type": f"{MOD}:boulder", "config": {"block": weighted(("minecraft:diorite", 4), ("minecraft:calcite", 1)), "radius": ints(1, 3),
                                                        "flatten": floats(0.4, 0.8), "sink": 0.6, "moss": 0.0, "moss_block": MOSS}},
    "limestone_boulder": {"type": f"{MOD}:boulder", "config": {"block": LIMESTONE, "radius": ints(1, 2), "flatten": floats(0.5, 0.9), "sink": 0.5,
                                                               "moss": 0.15, "moss_block": MOSS}},
    # Rootheave Wood: knolls heaved up by roots of oak wood arching out of them, an old oak on top (Taran's card)
    "root_knoll": {"type": f"{MOD}:root_knoll", "config": {"top": simple("minecraft:grass_block"), "soil": simple("minecraft:dirt"),
                                                           "root": simple("minecraft:oak_wood"), "radius": ints(5, 9), "height": ints(3, 5),
                                                           "roots": ints(3, 5), "reach": ints(4, 6), "tree": T("old_oak")}},
    # the hidden landscapes' ground
    "karst_pavement": {"type": f"{MOD}:karst_pavement", "config": {"biomes": f"{MOD}:karst_fields", "stone": LIMESTONE,
                                                                   "floor": simple("minecraft:coarse_dirt"),
                                                                   "plant": weighted(("minecraft:fern", 3), ("minecraft:grass", 1)),
                                                                   "plant_chance": 0.55, "cover": 0.7}},
    "calcite_terraces": {"type": f"{MOD}:calcite_terraces", "config": {"stone": simple("minecraft:calcite"), "radius": ints(6, 11), "step": 1,
                                                                       "least_fall": 3}},
    # bare rock on the steep slopes, scree at their feet, in each rock land's stone (WWOO's cliffs and scree, as Esoterra's)
    "steep_ground": {"type": f"{MOD}:steep_ground", "config": {
        "biomes": f"#{MOD}:family/temperate",
        # granite lands: grey stone with granite in patches, about a third (card: whole hillsides of granite read as WWOO's
        # brown); a noise of the block's place picks granite over 0.15
        "rocks": [{"biomes": f"#{MOD}:rock/granite", "rock": GRANITE_PATCHES,
                   "scree": weighted(("minecraft:gravel", 4), ("minecraft:granite", 1), ("minecraft:stone", 1))},
                  {"biomes": f"#{MOD}:rock/diorite", "rock": simple("minecraft:diorite"),
                   "scree": weighted(("minecraft:gravel", 3), ("minecraft:diorite", 1))}],
        "rock": simple("minecraft:stone"), "scree": weighted(("minecraft:gravel", 3), ("minecraft:stone", 1)), "slope": 5, "scree_cover": 0.55}},
    # the rock lands' stone near the ground, as WWOO lays it under its granite and diorite lands
    "granite_near_surface": {"type": "minecraft:ore", "config": {"size": 64, "discard_chance_on_air_exposure": 0, "targets": [
        {"target": {"predicate_type": "minecraft:block_match", "block": "minecraft:stone"}, "state": bs("minecraft:granite")}]}},
    "diorite_near_surface": {"type": "minecraft:ore", "config": {"size": 64, "discard_chance_on_air_exposure": 0, "targets": [
        {"target": {"predicate_type": "minecraft:block_match", "block": "minecraft:stone"}, "state": bs("minecraft:diorite")}]}},
}

# ----------------------------------------------------------------------------------------------- placed features
# Each land feature once, in the one order every land takes them in (MASTER). name -> (step, configured, placement).
SURFACE = [IN_SQUARE, NO_WATER, heightmap("OCEAN_FLOOR"), BIOME]
FLOOR = [IN_SQUARE, heightmap("WORLD_SURFACE_WG"), BIOME]


def trees(n, *more):
    """n tries a chunk (or 1 in n chunks, given as a string 'r<n>'), then the bands and filters."""
    head = [rarity(int(n[1:]))] if isinstance(n, str) else [count(n)]
    return head + SURFACE + list(more)


PLACED = {}


def place(name, step, feature, placement):
    assert name not in PLACED, name
    PLACED[name] = (step, feature, placement)


# raw generation: the rock lands' stone near the ground (WWOO's numbers; granite at half of them, card: granite in patches)
for _rock, _n in (("granite", 25), ("diorite", 50)):
    place(f"{_rock}_near_surface", "raw_generation", L(f"{_rock}_near_surface"),
          [count(_n), IN_SQUARE, heightmap("OCEAN_FLOOR"), {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -5}, BIOME])
# local modifications: the ground's shape before anything grows on it
place("steep_ground", "local_modifications", L("steep_ground"), [])
place("karst_pavement", "local_modifications", L("karst_pavement"), [])
# two a chunk (at four the terraces covered every column, cut over each other into speckle: the walk's pictures)
place("calcite_terraces", "local_modifications", L("calcite_terraces"), [count(2), IN_SQUARE, heightmap("WORLD_SURFACE_WG"), BIOME])
# Rootheave Wood's knolls: round the Root Vaults' mouths, where the caves' field is high but not yet open (it opens at
# 0.15), so the ravine mouths fall between them
place("root_knolls", "local_modifications", L("root_knoll"), [count(2), IN_SQUARE, heightmap("WORLD_SURFACE_WG"), BIOME,
                                                               cave_field("mouths", -0.12, 0.13)])
place("granite_boulders", "local_modifications", L("granite_boulder"), [rarity(2), *FLOOR])
place("small_granite_boulders", "local_modifications", L("small_granite_boulder"), [count(1), *FLOOR])
place("rare_granite_boulders", "local_modifications", L("granite_boulder"), [rarity(24), *FLOOR])
place("stone_boulders", "local_modifications", L("stone_boulder"), [rarity(6), *FLOOR])
# (one a chunk: at two the heath looked strewn with snow)
place("pale_stone", "local_modifications", L("pale_stone"), [count(1), *FLOOR])
place("limestone_boulders", "local_modifications", L("limestone_boulder"), [rarity(2), *FLOOR])
place("moss", "local_modifications", L("moss"), [rarity(2), IN_SQUARE, heightmap("OCEAN_FLOOR"), BIOME])
place("much_moss", "local_modifications", L("moss"), [count(2), IN_SQUARE, heightmap("OCEAN_FLOOR"), BIOME])
# vegetation: the knolls' and big trees first, the small growth after, the litter last (under the trees grown)
TREE_PLACINGS = {
    # name: (feature, tries a chunk or "r<n>" for one in n chunks, bands)
    "great_oaks_parkland": (T("great_oak"), "r3", LOW),
    "old_oaks": (T("old_oak"), 2, LOW),
    "old_oaks_wisteria": (L("old_oak_wisteria"), "r3", LOW),
    "old_oaks_rare": (T("old_oak"), "r4", LOW),
    "tall_dark_oaks": (T("tall_dark_oak"), 5, LOW),
    "dark_oaks_old": (T("old_dark_oak"), 2, UPLAND),
    "dark_oaks": (T("dark_oak"), 6, UPLAND),
    "dark_oaks_few": (T("dark_oak"), 2, UPLAND),
    "dark_oaks_edge": (T("dark_oak"), 1, UPLAND),
    "tall_birches": (T("tall_birch"), 4, LOW),
    "tall_birches_silverwood": (T("tall_birch"), 6, LOW),
    "leaning_birches": (T("leaning_birch"), 2, UPLAND),
    "leaning_birches_few": (T("leaning_birch"), 1, LOW),
    "tall_oaks": (T("tall_oak"), 2, LOW),
    "tall_oaks_dells": (T("tall_oak"), 3, LOW),
    "oaks_forest": (T("oak"), 5, UPLAND),
    "oaks_few": (T("oak"), 2, UPLAND),
    "oaks_sparse": (T("oak"), "r2", UPLAND),
    "oaks_rare": (T("oak"), "r8", UPLAND),
    "birches_forest": (T("birch"), 5, UPLAND),
    "birches_few": (T("birch"), 1, UPLAND),
    "birches_glades": (T("birch"), 2, UPLAND),
    "birches_sparse": (T("birch"), "r2", UPLAND),
    "birches_rare": (T("birch"), "r6", UPLAND),
    "wisteria_forest": (L("wisteria"), 2, LOW),
    "wisteria_rare": (L("wisteria"), "r3", LOW),
    "small_firs_foothills": (T("small_fir"), 1, ["foothills"]),
    "small_firs_montane": (T("small_fir"), 4, ["montane"]),
    "firs_montane": (T("fir"), 2, ["montane"]),
}
for _name, (_f, _n, _bands) in TREE_PLACINGS.items():
    place(_name, "vegetal_decoration", _f, trees(_n, bands(*_bands)))
# wisteria and weeping oaks along the temperate rivers and lakes (Taran's card: flower forests and riversides)
place("wisteria_riverside", "vegetal_decoration", L("wisteria"), [rarity(3), *SURFACE, bands(*LOW), near_water(7)])
place("weeping_oaks_riverside", "vegetal_decoration", T("weeping_oak"), [rarity(4), *SURFACE, bands(*LOW), near_water(6)])
place("huge_mushrooms_brown", "vegetal_decoration", "minecraft:huge_brown_mushroom", [rarity(5), *SURFACE, bands(*UPLAND)])
place("huge_mushrooms_red", "vegetal_decoration", "minecraft:huge_red_mushroom", [rarity(7), *SURFACE, bands(*UPLAND)])
for _wood in ("oak", "birch", "dark_oak"):
    place(f"bushes_{_wood}", "vegetal_decoration", L(f"bush_{_wood}"), trees(1, bands(*UPLAND)))
    place(f"bushes_{_wood}_many", "vegetal_decoration", L(f"bush_{_wood}"), trees(3, bands(*UPLAND)))
    place(f"bushes_{_wood}_rare", "vegetal_decoration", L(f"bush_{_wood}"), trees("r5", bands(*UPLAND)))
for _what, _f, _n in (("fallen_oaks", "fallen_oak", "r3"), ("fallen_oaks_many", "fallen_oak", 1), ("fallen_birches", "fallen_birch", "r4"),
                      ("fallen_dark_oaks", "fallen_dark_oak", "r3"), ("oak_snags", "oak_snag", "r4"), ("oak_stumps", "oak_stump", "r3"),
                      ("dark_oak_snags", "dark_oak_snag", "r4")):
    place(_what, "vegetal_decoration", L(_f), trees(_n))
# the low growth: a count of patches a chunk
for _what, _f, _n in (("grass", "grass", 3), ("grass_few", "grass", 1), ("meadow_grass", "meadow_grass", 4), ("tall_grass", "tall_grass", 3),
                      ("forest_grass", "forest_grass", 2), ("ferns", "ferns", 2), ("ferns_many", "ferns", 6),
                      ("meadow_flowers", "meadow_flowers", 2), ("meadow_flowers_few", "meadow_flowers", 1), ("forest_flowers", "forest_flowers", 1),
                      ("birch_flowers", "birch_flowers", 2), ("white_flowers", "white_flowers", 2),
                      ("flower_forest_flowers", "flower_forest_flowers", 3), ("tall_flowers", "tall_flowers", 1), ("sunflowers", "sunflowers", 2),
                      ("clover", "clover", 1), ("clover_many", "clover", 3), ("heath_shrubs", "heath_shrubs", 3), ("glowcaps", "glowcaps", "r2")):
    # (glowcaps a patch in one chunk in two: at three a chunk they laid six on every hundred columns of the Deepwood)
    place(_what, "vegetal_decoration", L(_f), [rarity(int(_n[1:])) if isinstance(_n, str) else count(_n), IN_SQUARE,
                                               heightmap("MOTION_BLOCKING_NO_LEAVES"), BIOME])
# (the biome is looked at on the ground: a feature's origin starts at the bottom of the world, under the caves' biomes)
place("leaf_litter", "vegetal_decoration", L("leaf_litter"), [IN_SQUARE, heightmap("MOTION_BLOCKING_NO_LEAVES"), BIOME])
place("deep_leaf_litter", "vegetal_decoration", L("deep_leaf_litter"), [IN_SQUARE, heightmap("MOTION_BLOCKING_NO_LEAVES"), BIOME])
MASTER = list(PLACED)

# ----------------------------------------------------------------------------------------------- the lands
# Each land's own features (the vanilla biomes' and the sub-biomes'), by name; written in MASTER's order.
FOREST_FLOOR = ["leaf_litter", "forest_grass", "forest_flowers", "fallen_oaks", "oak_stumps"]
LANDS = {
    # ---- the vanilla biomes, restyled
    "minecraft:plains": ["oaks_rare", "bushes_oak_rare", "weeping_oaks_riverside", "wisteria_riverside", "rare_granite_boulders", "meadow_grass",
                         "meadow_flowers", "clover"],
    "minecraft:sunflower_plains": ["granite_near_surface", "oaks_rare", "bushes_oak_rare", "weeping_oaks_riverside", "rare_granite_boulders",
                                   "meadow_grass", "meadow_flowers", "sunflowers", "clover"],
    "minecraft:forest": ["oaks_forest", "tall_oaks", "birches_few", "bushes_oak", "small_firs_foothills", "small_firs_montane", "firs_montane",
                         "wisteria_riverside", "stone_boulders", *FOREST_FLOOR, "ferns"],
    "minecraft:flower_forest": ["diorite_near_surface", "wisteria_forest", "old_oaks_wisteria", "oaks_few", "birches_few", "bushes_oak",
                                "small_firs_montane", "flower_forest_flowers", "tall_flowers", "grass", "clover", "leaf_litter"],
    "minecraft:birch_forest": ["granite_near_surface", "birches_forest", "leaning_birches", "bushes_birch", "small_firs_montane",
                               "wisteria_riverside", "fallen_birches", "grass", "birch_flowers", "leaf_litter"],
    "minecraft:old_growth_birch_forest": ["granite_near_surface", "tall_birches", "leaning_birches", "birches_few", "bushes_birch",
                                          "small_firs_montane", "fallen_birches", "ferns", "grass", "white_flowers", "leaf_litter"],
    "minecraft:dark_forest": ["dark_oaks", "dark_oaks_old", "oaks_rare", "huge_mushrooms_brown", "huge_mushrooms_red", "bushes_dark_oak",
                              "small_firs_montane", "fallen_dark_oaks", "moss", "ferns", "forest_grass", "leaf_litter"],
    # ---- the sub-biomes
    "oak_parkland": ["great_oaks_parkland", "oaks_rare", "bushes_oak_many", "weeping_oaks_riverside", "meadow_grass", "meadow_flowers", "clover"],
    "boulder_downs": ["granite_near_surface", "granite_boulders", "small_granite_boulders", "bushes_oak_rare", "grass", "meadow_flowers_few"],
    "pale_heath": ["diorite_near_surface", "pale_stone", "birches_rare", "heath_shrubs", "grass_few", "white_flowers"],
    "old_oakwood": ["old_oaks", "oaks_few", "tall_oaks", "bushes_oak", "moss", "fallen_oaks_many", "oak_snags", "oak_stumps", "ferns",
                    "forest_grass", "forest_flowers", "deep_leaf_litter"],
    "fernwood_dells": ["tall_oaks_dells", "oaks_few", "birches_few", "much_moss", "fallen_oaks", "ferns_many", "forest_grass", "leaf_litter"],
    "rootheave_wood": ["root_knolls", "old_oaks_rare", "tall_oaks", "oaks_few", "moss", "fallen_oaks", "ferns", "forest_grass", "deep_leaf_litter"],
    "birch_glades": ["birches_glades", "leaning_birches_few", "bushes_birch_rare", "grass", "birch_flowers", "clover_many", "leaf_litter"],
    "deepwood": ["tall_dark_oaks", "dark_oaks_old", "dark_oaks_few", "huge_mushrooms_brown", "much_moss", "fallen_dark_oaks", "dark_oak_snags",
                 "ferns", "forest_grass", "glowcaps", "deep_leaf_litter"],
    "forest_edge": ["oaks_sparse", "bushes_oak_many", "tall_grass", "meadow_flowers_few", "leaf_litter"],
    "birch_forest_edge": ["granite_near_surface", "birches_sparse", "bushes_birch_many", "tall_grass", "birch_flowers", "leaf_litter"],
    "dark_forest_edge": ["dark_oaks_edge", "bushes_dark_oak_many", "tall_grass", "ferns", "leaf_litter"],
    "silverwood": ["granite_near_surface", "tall_birches_silverwood", "leaning_birches_few", "fallen_birches", "ferns", "white_flowers",
                   "grass_few", "leaf_litter"],
    "calcite_terraces": ["diorite_near_surface", "calcite_terraces", "wisteria_rare", "birches_rare", "grass", "flower_forest_flowers"],
    "karst_fields": ["karst_pavement", "limestone_boulders", "bushes_oak_rare", "grass_few", "meadow_flowers_few"],
}
# every land's ground: bare rock on its steep slopes (one feature that looks at the whole chunk)
for _land in LANDS.values():
    _land.insert(0, "steep_ground")

# ----------------------------------------------------------------------------------------------- the sub-biomes
# Colours: fresh cool greens (Taran's card), each land its own shade; skies and fog as vanilla's, never WWOO's grey.
# name -> English name, parent, sub-biome fields, colours (grass, foliage), music, extra effects
VANILLA_SKY = {"plains": 0x78A7FF, "sunflower_plains": 0x78A7FF, "forest": 0x79A6FF, "flower_forest": 0x79A6FF, "dark_forest": 0x79A6FF,
               "birch_forest": 0x7AA5FF, "old_growth_birch_forest": 0x7AA5FF}
VANILLA_CLIMATE = {"plains": (0.8, 0.4), "sunflower_plains": (0.8, 0.4), "forest": (0.7, 0.8), "flower_forest": (0.7, 0.8),
                   "dark_forest": (0.7, 0.8), "birch_forest": (0.6, 0.6), "old_growth_birch_forest": (0.6, 0.6)}
FOREST_MUSIC = "minecraft:music.overworld.forest"
MUSIC = {"plains": None, "sunflower_plains": None, "forest": FOREST_MUSIC, "flower_forest": "minecraft:music.overworld.flower_forest",
         "dark_forest": FOREST_MUSIC, "birch_forest": FOREST_MUSIC, "old_growth_birch_forest": FOREST_MUSIC}
WATER, WATER_FOG = 0x3F76E4, 0x050533
# the vanilla biomes' own colours (grass, foliage), over WWOO's
LOOKS = {"plains": (0x7CC05A, 0x5DAA3C), "sunflower_plains": (0x80C25B, 0x62B03C), "forest": (0x63B356, 0x4E9E3A),
         "flower_forest": (0x6DBA59, 0x57A63E), "birch_forest": (0x77BD64, 0x5FA845), "old_growth_birch_forest": (0x6FB862, 0x5BA342),
         "dark_forest": (0x4C9046, 0x3D8233)}

SUBS = {
    # ---- parts: a share of each parent land, in patches a few hundred blocks across
    "oak_parkland": ("Oak Parkland", "plains", {"kind": "part", "weight": 0.22, "bands": LOW}, (0x84C25E, 0x5DAA3C)),
    "boulder_downs": ("Boulder Downs", "plains", {"kind": "part", "weight": 0.18, "bands": UPLAND}, (0x7DB85E, 0x5CA43F)),
    "pale_heath": ("Pale Heath", "plains", {"kind": "part", "weight": 0.15, "bands": UPLAND,
                                            "within": ["minecraft:plains", *BIRCH_FORESTS]}, (0x9DBB86, 0x86A877)),
    "old_oakwood": ("Old Oakwood", "forest", {"kind": "part", "weight": 0.28, "bands": LOW}, (0x5FA851, 0x4A963A)),
    "fernwood_dells": ("Fernwood Dells", "forest", {"kind": "part", "weight": 0.2, "bands": LOW}, (0x56A452, 0x43913A)),
    "birch_glades": ("Birch Glades", "birch_forest", {"kind": "part", "weight": 0.35, "bands": LOW, "within": BIRCH_FORESTS},
                     (0x82C266, 0x63AC47)),
    "deepwood": ("Deepwood", "dark_forest", {"kind": "part", "weight": 0.4, "bands": LOW}, (0x417F3E, 0x33702C)),
    # ---- a tell: the patches whose heart lies over the most Root Vault mouths (the caves' own field, CaveFields.MOUTHS,
    # over 42% of the ground within 64 blocks: about one forest patch in five), the vaults under the forests showing
    # through as heaved ground
    "rootheave_wood": ("Rootheave Wood", "forest", {"kind": "tell", "bands": LOW, "within": ["minecraft:forest", "minecraft:flower_forest"],
                                                    "tell": {"field": "mouths", "min": 0.42}}, (0x62AA54, 0x4C9A3B)),
    # ---- edges where the woods meet open land: trees thin into shrubs and tall grass (Taran's card: this phase), 16 to 48
    # blocks deep (at 32 to 96 they took 41% of the forests on the test seed, more than the forest kept for itself)
    "forest_edge": ("Forest Edge", "forest", {"kind": "edge", "within": ["minecraft:forest", "minecraft:flower_forest"], "edge_with": OPEN_LANDS,
                                              "width": [16, 48]}, (0x74BB59, 0x56A43C)),
    "birch_forest_edge": ("Birch Forest Edge", "birch_forest", {"kind": "edge", "within": BIRCH_FORESTS, "edge_with": OPEN_LANDS,
                                                                "width": [16, 48]}, (0x7CBF60, 0x5FA845)),
    # (a dark forest thins where it meets lighter woods too: most dark forests here sit inside forests, not on open land)
    "dark_forest_edge": ("Dark Forest Edge", "dark_forest", {"kind": "edge", "edge_with": OPEN_LANDS + LIGHT_WOODS, "width": [16, 40]},
                         (0x5A9C4E, 0x46893A)),
    # ---- hidden landscapes: rare, far apart
    "silverwood": ("Silverwood", "birch_forest", {"kind": "hidden", "within": BIRCH_FORESTS, "bands": LOW, "spacing": 2400, "size": [220, 360]},
                   (0xA3C29A, 0x9DB894)),
    "calcite_terraces": ("Calcite Terraces", "flower_forest", {"kind": "hidden", "within": ["minecraft:flower_forest", "minecraft:meadow"],
                                                               "bands": UPLAND, "spacing": 2000, "size": [140, 240]},
                         (0x78C060, 0x5AA944), {"water_color": 0x3F8EE8, "water_fog_color": 0x0A2A5C}),
    # over a sinkhole: the site moves to the strongest point of the sinkholes' own field near it (CaveFields.PITS), and
    # only where it peaks at 0.62 (the caves' T_TOP: a pit with a wide rim), so a big sinkhole opens near its middle
    "karst_fields": ("Karst Fields", "plains", {"kind": "hidden", "within": ["minecraft:plains", "minecraft:savanna"], "bands": UPLAND,
                                                "spacing": 3000, "size": [240, 400], "tell": {"field": "pits", "min": 0.62}},
                     (0x8DBA6A, 0x66A347)),
}
# Their own rock where it differs from their parent's (esoterra_depths:rock/<rock>, read by surface.py's ROCKS)
SUB_ROCKS = {"granite": [f"{MOD}:boulder_downs"], "diorite": [f"{MOD}:pale_heath"]}


def sub_biome_entries():
    """(name, fields) for surface.SUB_BIOMES."""
    out = []
    for name, entry in SUBS.items():
        fields = dict(entry[2])
        fields["parent"] = "minecraft:" + entry[1]
        out.append((name, fields))
    return out


def biome_file(name, entry):
    eng, parent, fields, (grass, foliage) = entry[:4]
    extra = entry[4] if len(entry) > 4 else {}
    temp, downfall = VANILLA_CLIMATE[parent]
    effects = {"sky_color": VANILLA_SKY[parent], "fog_color": 0xC0D8FF, "water_color": WATER, "water_fog_color": WATER_FOG,
               "grass_color": grass, "foliage_color": foliage,
               "mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 6000, "block_search_extent": 8, "offset": 2.0}}
    effects.update(extra)
    if MUSIC[parent]:
        effects["music"] = {"sound": MUSIC[parent], "min_delay": 12000, "max_delay": 24000, "replace_current_music": False}
    # the climate here stands in only until the parent's is copied over it (inherit: climate)
    return {"has_precipitation": True, "temperature": temp, "downfall": downfall, "effects": effects,
            "spawners": {k: [] for k in ("monster", "creature", "ambient", "axolotls", "underground_water_creature", "water_creature",
                                         "water_ambient", "misc")},
            "spawn_costs": {}, "carvers": {}, "features": []}


# vanilla's own vegetation and WWOO's whole set come out of the temperate family (sub-biomes too, through its tag)
STRIP_VANILLA = ["trees_plains", "flower_plains", "patch_grass_plain", "patch_tall_grass_2", "patch_sunflower", "forest_flowers",
                 "trees_birch_and_oak", "flower_default", "patch_grass_forest", "flower_forest_flowers", "trees_flower_forest",
                 "flower_flower_forest", "patch_grass_badlands", "trees_birch", "birch_tall", "dark_forest_vegetation", "large_dripstone"]

LEAF_TINTS = {"birch": {"default": 0x80A755,
                        # the Silverwood's pale silver-green (Taran's card), the Pale Heath's silver-green
                        "biomes": {f"{MOD}:silverwood": 0xC2D4B8, f"{MOD}:pale_heath": 0xB4C9A2},
                        # gold in one stand in five of the Birch Glades (Taran's card); bright, as the leaves' grey texture darkens
                        # it (0xE2B23C read as ochre brown in the game)
                        "stands": {f"{MOD}:birch_glades": {"color": 0xF4C842, "share": 0.2, "size": 40}}}}


def land_id(name): return name if ":" in name else f"{MOD}:{name}"


def check():
    for name, feats in LANDS.items():
        for f in feats:
            assert f in PLACED, f"{name}: no placed feature {f}"
        assert len(feats) == len(set(feats)), f"{name} lists a feature twice"
        if ":" not in name:
            assert name in SUBS, f"{name}: a land with no sub-biome"
    for name in SUBS:
        assert name in LANDS, f"{name}: a sub-biome with no features"
    for f, (step, feature, _) in PLACED.items():
        ref = feature.split(":", 1)[1]
        if ref.startswith("tree/"):
            assert ref[5:] in TREES or ref[5:] in ("leaning_birch", "fir", "weeping_oak", "old_dark_oak"), f"{f}: no tree {ref}"
        elif ref.startswith("land/"):
            assert ref[5:] in CONFIGURED, f"{f}: no configured {ref}"
    for name, entry in SUBS.items():
        kind = entry[2]["kind"]
        assert kind in ("part", "edge", "hidden", "tell"), name
        assert all(b in ALL_BANDS for b in entry[2].get("bands", [])), name
    weights = {}
    for name, entry in SUBS.items():
        if entry[2]["kind"] == "part":
            for land in entry[2].get("within", ["minecraft:" + entry[1]]):
                weights[land] = weights.get(land, 0) + entry[2]["weight"]
    assert all(w <= 1.0 for w in weights.values()), weights


def write_all(res_dir, write):
    """Writes the temperate lands; returns their English names for the lang file."""
    check()
    data = os.path.join(res_dir, "data")
    names = {}
    for name, entry in SUBS.items():
        write(os.path.join(data, MOD, "worldgen", "biome", name + ".json"), biome_file(name, entry))
        names[f"biome.{MOD}.{name}"] = entry[0]
    for name, cf in CONFIGURED.items():
        write(os.path.join(data, MOD, "worldgen", "configured_feature", "land", name + ".json"), cf)
    for name, (step, feature, placement) in PLACED.items():
        write(os.path.join(data, MOD, "worldgen", "placed_feature", "land", name + ".json"), {"feature": feature, "placement": placement})
    mods = os.path.join(data, MOD, "forge", "biome_modifier")
    write(os.path.join(mods, "temperate_strip.json"), {"type": f"{MOD}:strip_features", "biomes": f"#{MOD}:family/temperate",
                                                       "namespaces": ["wythers"], "features": ["minecraft:" + f for f in STRIP_VANILLA]})
    write(os.path.join(mods, "temperate_looks.json"), {"type": f"{MOD}:biome_looks", "biomes": ["minecraft:" + b for b in TEMPERATE],
                                                       "fog_color": 0xC0D8FF, "water_color": WATER, "water_fog_color": WATER_FOG,
                                                       "vanilla_sounds": True})
    for b, (grass, foliage) in LOOKS.items():
        write(os.path.join(mods, f"temperate_looks_{b}.json"), {"type": f"{MOD}:biome_looks", "biomes": "minecraft:" + b, "grass_color": grass,
                                                                "foliage_color": foliage, "sky_color": VANILLA_SKY[b],
                                                                **({"grass_color_modifier": "none"} if b == "dark_forest" else {})})
    lands = []
    for name, feats in LANDS.items():
        by_step = {}
        for f in sorted(feats, key=MASTER.index):
            by_step.setdefault(PLACED[f][0], []).append(L(f))
        lands.append({"biomes": land_id(name), "features": by_step})
    write(os.path.join(mods, "temperate_lands.json"), {"type": f"{MOD}:land_features", "lands": lands})
    write(os.path.join(res_dir, "assets", MOD, "leaf_tints.json"), LEAF_TINTS)
    return names
