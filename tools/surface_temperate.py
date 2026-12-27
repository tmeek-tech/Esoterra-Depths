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

0.40.0, after Taran's "It doesn't look as good as WWOO. I think it's because the flowers and trees are distributed
uniformly": every tree, bush, flower, grass, boulder and moss placement reads a noise field through the placement
esoterra_depths:grove (world.surface.land.GroveFilter; the fields and their shares below), so the woods stand in groves
with glades, plains oaks in copses, bushes on the groves' fringes and flowers in drifts of one kind each; bushes come in
three kinds; heather mats replace the Pale Heath's azalea; moss only in Fernwood Dells' beds; and the woods' leaves are
drawn in a mix of greens, crown by crown (leaf_tints.json "shades").
"""
import os

MOD = "esoterra_depths"
TEMPERATE = ["plains", "sunflower_plains", "forest", "flower_forest", "birch_forest", "old_growth_birch_forest", "dark_forest"]
BIRCH_FORESTS = ["minecraft:birch_forest", "minecraft:old_growth_birch_forest"]
# the open lands a forest edge lines (the pack's own biomes: the edges find their neighbours from the climate)
OPEN_LANDS = ["minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "minecraft:savanna", "minecraft:savanna_plateau",
              "minecraft:snowy_plains", f"{MOD}:goldgrass", f"{MOD}:frostmoor"]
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


def near_land(reach, *lands):
    """Only within so many blocks of one of these lands (a parent land, or one the layout places)."""
    return {"type": f"{MOD}:near_land", "biomes": list(lands) if len(lands) > 1 else lands[0], "reach": reach, "lands": True}


def cave_field(field, lo, hi): return {"type": f"{MOD}:cave_field", "field": field, "min": lo, "max": hi}


# Groves (0.40.0; Taran on 0.39.9: "It doesn't look as good as WWOO. I think it's because the flowers and trees are
# distributed uniformly"): trees, bushes, flowers and grass read the lands' noise fields (esoterra_depths:grove,
# world.surface.land.GroveFilter), so they gather into groves and drifts with glades and plain grass between: tall trees
# in a grove's heart, the common ones through it, bushes on its fringe, flowers out in the glades. WWOO does the like
# with vanilla's noise_based_count, a chunk at a time. A threshold is given as the share of the land under it; QUANTILES
# turns it into the field's value (the fields' two-octave Perlin noise, measured over 4,000 blocks square).
QUANTILES = [(0.0, -0.75), (0.05, -0.371), (0.10, -0.293), (0.20, -0.197), (0.30, -0.124), (0.40, -0.061), (0.50, -0.002),
             (0.60, 0.058), (0.70, 0.123), (0.80, 0.198), (0.90, 0.298), (0.95, 0.377), (1.0, 0.75)]


def share(s):
    """The field's value with share s of the land under it."""
    for (s0, v0), (s1, v1) in zip(QUANTILES, QUANTILES[1:]):
        if s <= s1:
            return round(v0 + (v1 - v0) * (s - s0) / (s1 - s0), 4)
    return QUANTILES[-1][1]


# the fields: (salt, blocks across a blob). WOOD and GLADES are one field read at two sizes (the glades' groves smaller).
WOOD, GLADES, KIND, MEADOW, LUSH = (8, 56), (8, 44), (9, 96), (10, 32), (11, 24)


def grove(lo, hi, field=WOOD, invert=False, floor=0.0):
    """Kept from none where the field's share reads lo to all at hi (invert: the other way round), never under floor."""
    g = {"type": f"{MOD}:grove", "salt": field[0], "size": field[1], "low": share(lo), "high": share(hi)}
    if invert: g["invert"] = True
    if floor: g["floor"] = floor
    return g


def dense(lo, hi, field=WOOD, floor=0.0): return [grove(lo, hi, field, floor=floor)]


def sparse(lo, hi, field=WOOD, floor=0.0): return [grove(lo, hi, field, True, floor)]


def fringe(a, b, c, d, field=WOOD):
    """A band of the field: rising from a to b, falling from c to d (a grove's fringe, between its heart and the glade)."""
    return [grove(a, b, field), grove(c, d, field, True)]


def edge_depth(lo, hi, invert=False, floor=0.0):
    """Fraction of this particular edge's width, measured from open land toward the forest."""
    return {"type": f"{MOD}:edge_depth", "low": lo, "high": hi, "invert": invert, "floor": floor}


def by_air(measure, frm, to, floor=0.0):
    """Kept the more often the farther one of the land layout's measures (surface_layout.py) has come from frm to to."""
    f = {"type": f"{MOD}:air", "measure": measure, "from": frm, "to": to}
    if floor: f["floor"] = floor
    return f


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
         "bark": simple(f"minecraft:{wood}_wood", axis="y"),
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


def blossoms(white=False, probability=0.33):
    c = "white_" if white else ""
    return {"type": f"{MOD}:hanging_blossoms", "body": simple(f"{MOD}:{c}wisteria_blossoms_plant"), "tip": simple(f"{MOD}:{c}wisteria_blossoms"),
            "probability": probability, "length": ints(2, 5), "clustered": True}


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
    """A winding grey stem, one long low arm and shorter arches carrying separate cascades of flowers."""
    c = "white_" if white else ""
    return tree("acacia", (8, 10), crown("cascade", 3, 3, 0.15, 2), lean=(0.22, 0.34), bend=0.45,
                branches=branches(ints(4, 5), 0.29, ints(5, 6), 0.85, 0.6, False),
                roots={"count": ints(2, 3), "length": 1},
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
    # A rare skyline tree. One leader leaves room in Falling Trees' 256 logs for the spreading boughs.
    "elder_oak": tree("oak", (37, 38), crown("round", 6, 7, 0.24, 5), width=3, lean=(0.02, 0.07), bend=0.45,
                      branches=branches(5, 0.59, ints(6, 7), 0.5, 0.14, False),
                      roots={"count": 5, "length": ints(3, 5)}, decorators=[BRACKETS, BEES]),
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


def bush(wood, leaves=None, radius=2):
    """A bush as vanilla's jungle bush: one log under a mound of leaves, 5 blocks across at radius 2, 3 at radius 1.

    The small one is leaves all through (0.42.0). Vanilla's bush leaves out the corners of each row half the time, and
    at radius 1 the row over the log is that one leaf: half the small bushes showed a bare stump in a ring of leaves.
    With no log to hold them, its leaves are set to stay."""
    leaf = leaves or f"minecraft:{wood}_leaves"
    small = radius < 2
    return {"type": "minecraft:tree", "config": {
        "decorators": [], "dirt_provider": simple("minecraft:dirt"), "force_dirt": False, "ignore_vines": False,
        "foliage_placer": {"type": "minecraft:bush_foliage_placer", "height": 2, "offset": 1, "radius": radius},
        "foliage_provider": simple(leaf, persistent="true") if small else simple(leaf),
        "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 0, "lower_size": 0, "upper_size": 0},
        "trunk_placer": {"type": "minecraft:straight_trunk_placer", "base_height": 1, "height_rand_a": 0, "height_rand_b": 0},
        "trunk_provider": simple(leaf, persistent="true") if small else simple(f"minecraft:{wood}_wood", axis="y")}}


def one_of(entries, placement=()):
    """One of several features at each try, by weight: [(feature, weight)], a feature an inline configured feature or an
    id (vanilla's random_selector, its chances made from the weights; the last is its default)."""
    inline = lambda f: {"feature": f, "placement": list(placement)}
    feats, left = [], sum(w for _, w in entries)
    for f, w in entries[:-1]:
        feats.append({"chance": round(w / left, 4), "feature": inline(f)})
        left -= w
    return {"type": "minecraft:random_selector", "config": {"features": feats, "default": inline(entries[-1][0])}}


# scrub: a small, crooked tree among the bushes (0.40.0: the bushes were all one round mound, in rows of polka dots)
SCRUB = {"oak": tree("oak", (3, 4), crown("round", ints(1, 2), ints(2, 3), 0.3, 1), lean=(0.05, 0.3), bend=0.4,
                     branches=branches(ints(1, 2), 0.5, ints(1, 2), 0.4, 0.1)),
         "birch": tree("birch", (3, 5), crown("round", 1, ints(2, 3), 0.3, 1), lean=(0.0, 0.2), bend=0.2),
         "dark_oak": tree("dark_oak", (3, 4), crown("round", 2, 2, 0.25, 1), lean=(0.05, 0.25), bend=0.3,
                          branches=branches(ints(1, 3), 0.5, ints(1, 2), 0.3, 0.1))}


def bushes(wood):
    """Bushes of three sizes: mostly small mounds, some broad ones, now and then a scrub tree."""
    # OCEAN_FLOOR can land on another tree. Vanilla's bush would turn that leaf or bough into dirt.
    return one_of([(bush(wood, radius=1), 5), (bush(wood, radius=2), 3), (SCRUB[wood], 2)],
                  [survives(f"minecraft:{wood}_sapling")])


def clumps(*pairs, groups=6, reach=6):
    """Pick the species once, then follow the slope in little groups. Keeping vanilla flower features lets
    bone meal pick a local flower without growing a whole drift on every try."""
    return one_of([(flowers(simple(b), tries=4, xz=2, y=0), w) for b, w in pairs],
                  [{"type": f"{MOD}:drift", "clumps": groups, "reach": reach}])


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
PILES = {f"minecraft:{w}_leaves": f"immersive_weathering:{w}_leaf_pile" for w in ("oak", "birch", "dark_oak", "spruce", "acacia", "jungle")}
MOSS = simple("minecraft:moss_carpet")
CLOVER = weighted(*(((f"{MOD}:clover", {"facing": f, "flower_amount": n}), 1) for f in ("north", "east", "south", "west") for n in (1, 2, 3, 4)))
# heather on the Pale Heath: vanilla's pink petals lying low in drifts (0.40.0, in place of 0.39.9's azalea shrubs,
# which stood about the heath as small lime cubes)
HEATHER = weighted(*((("minecraft:pink_petals", {"facing": f, "flower_amount": n}), 1) for f in ("north", "east", "south", "west")
                     for n in (1, 2, 3, 4)))
CONFIGURED = {
    "bush_oak": bushes("oak"),
    "bush_birch": bushes("birch"),
    "bush_dark_oak": bushes("dark_oak"),
    # wisteria, purple on most trees and white on about one in four (Taran's card)
    "wisteria": pick(T("wisteria"), (T("white_wisteria"), 0.25)),
    "old_oak_wisteria": pick(T("old_oak_wisteria"), (T("old_oak_white_wisteria"), 0.25)),
    # grass and ferns
    "grass": patch(weighted(("minecraft:grass", 8), ("minecraft:tall_grass", 1)), tries=48),
    "meadow_grass": patch(weighted(("minecraft:grass", 5), ("minecraft:tall_grass", 3)), tries=64),
    "tall_grass": patch(weighted(("minecraft:tall_grass", 3), ("minecraft:large_fern", 1), ("minecraft:grass", 2)), tries=48),
    "forest_grass": patch(weighted(("minecraft:grass", 6), ("minecraft:fern", 2), ("minecraft:tall_grass", 1)), tries=40),
    "ferns": patch(weighted(("minecraft:fern", 4), ("minecraft:large_fern", 2), ("minecraft:grass", 1)), tries=48, xz=6),
    # flowers: mostly cool colours, the warm ones (dandelions, poppies) bright spots among them (Taran's warm colours card);
    # since 0.40.0 in clumps of one kind, the clumps in drifts (MEADOW), and a few strays between them
    "meadow_flowers": clumps(("minecraft:cornflower", 3), ("minecraft:oxeye_daisy", 3), ("minecraft:azure_bluet", 2),
                             ("minecraft:allium", 1), ("minecraft:dandelion", 1), ("minecraft:poppy", 1), groups=7, reach=8),
    "stray_flowers": flowers(weighted(("minecraft:cornflower", 3), ("minecraft:oxeye_daisy", 3), ("minecraft:azure_bluet", 2),
                                      ("minecraft:dandelion", 1), ("minecraft:poppy", 1)), tries=6, xz=7),
    "forest_flowers": clumps(("minecraft:lily_of_the_valley", 3), ("minecraft:allium", 1), ("minecraft:oxeye_daisy", 1),
                             ("minecraft:azure_bluet", 1), groups=4, reach=4),
    "birch_flowers": clumps(("minecraft:oxeye_daisy", 3), ("minecraft:azure_bluet", 2), ("minecraft:lily_of_the_valley", 2),
                            ("minecraft:cornflower", 2), ("minecraft:dandelion", 1), ("minecraft:poppy", 1)),
    "white_flowers": clumps(("minecraft:lily_of_the_valley", 3), ("minecraft:oxeye_daisy", 3), ("minecraft:azure_bluet", 2), groups=5),
    "flower_forest_flowers": clumps(("minecraft:allium", 3), ("minecraft:cornflower", 3), ("minecraft:lily_of_the_valley", 2),
                                    ("minecraft:white_tulip", 2), ("minecraft:pink_tulip", 2), ("minecraft:oxeye_daisy", 2),
                                    ("minecraft:azure_bluet", 2), ("minecraft:poppy", 1), ("minecraft:dandelion", 1), groups=8, reach=8),
    "tall_flowers": patch(weighted(("minecraft:lilac", 3), ("minecraft:peony", 2), ("minecraft:rose_bush", 1)), tries=16, xz=6),
    "sunflowers": patch(simple("minecraft:sunflower"), tries=12, xz=6),
    "clover": patch(CLOVER, tries=40, xz=5, y=2, survive=f"{MOD}:clover"),
    "heather": patch(HEATHER, tries=48, xz=4, y=2, survive="minecraft:pink_petals"),
    # small rings of glowcaps here and there (Taran's night glow card: a few places), not a carpet
    "glowcaps": patch(simple(f"{MOD}:pale_glowcap"), tries=16, xz=3, y=2, survive=f"{MOD}:pale_glowcap"),
    # moss beds by the Fernwood Dells' water (0.40.0: in 0.39.9 round discs of moss lay over every wood's floor, bright
    # squares on the dark ground): ragged, with ferns and moss carpet on them
    "moss_bed": {"type": "minecraft:vegetation_patch", "config": {
        "replaceable": "#minecraft:moss_replaceable", "ground_state": simple("minecraft:moss_block"),
        "vegetation_feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": weighted(
            ("minecraft:moss_carpet", 2), ("minecraft:fern", 3), ("minecraft:grass", 2))}}, "placement": []},
        "surface": "floor", "depth": 1, "extra_bottom_block_chance": 0.0, "vertical_range": 3, "vegetation_chance": 0.45,
        "xz_radius": ints(2, 3), "extra_edge_column_chance": 0.5}},
    # wood floors: leaf litter under the trees (Immersive Weathering's piles, which take the colour of the leaves above),
    # fallen logs, snags and stumps
    "leaf_litter": {"type": f"{MOD}:leaf_litter", "config": {"piles": PILES, "tries": 14, "reach": 20, "layers": ints(0, 1)}},
    "deep_leaf_litter": {"type": f"{MOD}:leaf_litter", "config": {"piles": PILES, "tries": 44, "reach": 24, "layers": ints(1, 4)}},
    "fallen_oak": {"type": f"{MOD}:fallen_log", "config": {"log": simple("minecraft:oak_log"), "length": ints(4, 9), "moss": 0.35, "moss_block": MOSS,
                                                           "top": weighted(("minecraft:brown_mushroom", 2), ("minecraft:red_mushroom", 1), ("minecraft:fern", 2)),
                                                           "top_chance": 0.12}},
    "fallen_birch": {"type": f"{MOD}:fallen_log", "config": {"log": simple("minecraft:birch_log"), "length": ints(3, 7), "moss": 0.2, "moss_block": MOSS}},
    "fallen_dark_oak": {"type": f"{MOD}:fallen_log", "config": {"log": simple("minecraft:dark_oak_log"), "length": ints(4, 8), "moss": 0.4, "moss_block": MOSS,
                                                                "top": weighted(("minecraft:brown_mushroom", 2), ("minecraft:red_mushroom", 1)), "top_chance": 0.2}},
    "oak_snag": {"type": f"{MOD}:dead_wood", "config": {"kind": "snag", "log": simple("minecraft:oak_log"), "height": ints(4, 8), "moss_block": MOSS,
                                                        "moss": 0.3, "bracket": simple(f"{MOD}:bracket_fungus"), "bracket_chance": 0.5}},
    "oak_stump": {"type": f"{MOD}:dead_wood", "config": {"kind": "stump", "log": simple("minecraft:oak_log"), "height": ints(1, 2), "moss_block": MOSS,
                                                         "moss": 0.5}},
    "dark_oak_snag": {"type": f"{MOD}:dead_wood", "config": {"kind": "snag", "log": simple("minecraft:dark_oak_log"), "height": ints(5, 9),
                                                             "moss_block": MOSS, "moss": 0.35, "bracket": simple(f"{MOD}:bracket_fungus"),
                                                             "bracket_chance": 0.6}},
    # stone
    "granite_boulder": {"type": f"{MOD}:boulder", "config": {"block": weighted(("minecraft:granite", 6), ("minecraft:andesite", 1)),
                                                             "radius": ints(2, 4), "flatten": floats(0.55, 0.95), "sink": 0.35, "moss": 0.0,
                                                             "moss_block": MOSS}},
    "small_granite_boulder": {"type": f"{MOD}:boulder", "config": {"block": simple("minecraft:granite"), "radius": ints(1, 2),
                                                                   "flatten": floats(0.6, 1.0), "sink": 0.4, "moss": 0.0, "moss_block": MOSS}},
    "stone_boulder": {"type": f"{MOD}:boulder", "config": {"block": weighted(("minecraft:stone", 4), ("minecraft:andesite", 1)),
                                                           "radius": ints(1, 2), "flatten": floats(0.6, 1.0), "sink": 0.4, "moss": 0.25,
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
                                                                   "floor": simple("minecraft:moss_block"),
                                                                   "plant": weighted(("minecraft:fern", 4), ("minecraft:grass", 1)),
                                                                   "plant_chance": 0.65, "cover": 0.59}},
    "calcite_terraces": {"type": f"{MOD}:calcite_terraces", "config": {"stone": simple("minecraft:calcite"), "radius": ints(6, 11), "step": 1,
                                                                       "least_fall": 3}},
    # bare rock on the steep slopes, scree at their feet, in each rock land's stone (WWOO's cliffs and scree, as Esoterra's)
    "steep_ground": {"type": f"{MOD}:steep_ground", "config": {
        "biomes": f"#{MOD}:family/temperate",
        # granite lands: grey stone with granite in patches, about a third (card: whole hillsides of granite read as WWOO's
        # brown); a noise of the block's place picks granite over 0.15
        "rocks": [{"biomes": f"{MOD}:karst_fields", "rock": LIMESTONE, "scree": LIMESTONE},
                  {"biomes": f"#{MOD}:rock/granite", "rock": GRANITE_PATCHES,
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


def trees(n, groves=(), *more):
    """n tries a chunk (or 1 in n chunks, given as a string 'r<n>'), the groves they gather into, then the bands and
    filters. The tries are a grove's own: the land as a whole holds fewer, as much as its groves cover."""
    head = [rarity(int(n[1:]))] if isinstance(n, str) else [count(n)]
    return head + [IN_SQUARE, *groves, NO_WATER, heightmap("OCEAN_FLOOR"), BIOME] + list(more)


PLACED = {}


def place(name, step, feature, placement):
    assert name not in PLACED, name
    PLACED[name] = (step, feature, placement)


G, S, F = dense, sparse, fringe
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
# boulders in fields of them (KIND), the downs open between (0.40.0)
place("granite_boulders", "local_modifications", L("granite_boulder"), [count(1), IN_SQUARE, *G(0.55, 0.75, KIND), heightmap("WORLD_SURFACE_WG"), BIOME])
place("small_granite_boulders", "local_modifications", L("small_granite_boulder"),
      [count(2), IN_SQUARE, *G(0.45, 0.7, KIND, floor=0.1), heightmap("WORLD_SURFACE_WG"), BIOME])
place("rare_granite_boulders", "local_modifications", L("granite_boulder"), [rarity(24), *FLOOR])
place("stone_boulders", "local_modifications", L("stone_boulder"), [rarity(6), *FLOOR])
# (about one a chunk: at two the heath looked strewn with snow)
# (0.40.0: the heath's pale stone in outcrop fields with open heath between, not dotted over all of it)
place("pale_stone", "local_modifications", L("pale_stone"), [count(3), IN_SQUARE, *G(0.72, 0.88, KIND, floor=0.02), heightmap("WORLD_SURFACE_WG"),
                                                              BIOME])
place("limestone_boulders", "local_modifications", L("limestone_boulder"), [rarity(2), *FLOOR])
# moss beds only in the Fernwood Dells, in their damp hollows (LUSH)
place("moss_beds", "local_modifications", L("moss_bed"), [count(2), IN_SQUARE, *G(0.55, 0.8, LUSH), heightmap("WORLD_SURFACE_WG"), BIOME])
# vegetation: the knolls' and big trees first, the small growth after, the litter last (under the trees grown)
place("elder_oaks", "vegetal_decoration", T("elder_oak"),
      [{"type": f"{MOD}:landmark", "spacing": 16}, *SURFACE, bands(*LOW)])
TREE_PLACINGS = {
    # name: (feature, tries a chunk or "r<n>" for one in n chunks, bands, groves)
    # ---- plains: copses of a few oaks far apart; the oak parkland's great oaks in loose groups, younger oaks among them
    "copse_oaks": (T("oak"), 2, UPLAND, G(0.9, 0.95)),
    "great_oaks_parkland": (T("great_oak"), 1, LOW, G(0.62, 0.75)),
    "oaks_parkland": (T("oak"), 1, UPLAND, G(0.55, 0.7, floor=0.02)),
    # ---- old oaks: the Old Oakwood's, the flower forests' hung with wisteria, the knolls' (on the knolls themselves)
    "old_oaks": (T("old_oak"), 3, LOW, G(0.3, 0.55, floor=0.02)),
    "old_oaks_wisteria": (L("old_oak_wisteria"), 2, LOW, G(0.75, 0.88)),
    "old_oaks_rare": (T("old_oak"), "r4", LOW, ()),
    # ---- dark woods: a closed roof with a few small clearings, the oldest trees in the thickest of it
    "tall_dark_oaks": (T("tall_dark_oak"), 7, LOW, G(0.1, 0.3, floor=0.08)),
    "dark_oaks_old": (T("old_dark_oak"), 2, UPLAND, G(0.45, 0.75)),
    "dark_oaks": (T("dark_oak"), 8, UPLAND, G(0.08, 0.25, floor=0.05)),
    "dark_oaks_few": (T("dark_oak"), 3, UPLAND, G(0.15, 0.4)),
    "dark_oaks_edge": (T("dark_oak"), 6, UPLAND, G(0.18, 0.4, floor=0.05)),
    # ---- birches: stands with glades; the Birch Glades' in clumps out in the meadow; young ones in the old woods' gaps
    "tall_birches": (T("tall_birch"), 6, LOW, G(0.1, 0.3, floor=0.02)),
    "tall_birches_silverwood": (T("tall_birch"), 8, LOW, G(0.12, 0.3, floor=0.03)),
    "leaning_birches": (T("leaning_birch"), 2, UPLAND, G(0.3, 0.5)),
    "leaning_birches_glades": (T("leaning_birch"), 2, UPLAND, G(0.5, 0.62, GLADES)),
    "leaning_birches_few": (T("leaning_birch"), 1, LOW, G(0.3, 0.5)),
    "birches_forest": (T("birch"), 8, UPLAND, G(0.12, 0.35, floor=0.03)),
    "birches_glades": (T("birch"), 6, UPLAND, G(0.55, 0.68, GLADES, floor=0.01)),
    "birches_young": (T("birch"), 2, UPLAND, F(0.02, 0.1, 0.2, 0.35)),
    "birches_edge": (T("birch"), 6, UPLAND, G(0.23, 0.46, floor=0.05)),
    "birches_heath": (T("birch"), 1, UPLAND, G(0.85, 0.93)),
    "birches_rare": (T("birch"), 1, UPLAND, G(0.75, 0.9)),
    # in the oak woods, birches in patches of their own (KIND), the oaks thinner there
    "birches_in_oaks": (T("birch"), 4, UPLAND, G(0.2, 0.45) + G(0.65, 0.8, KIND)),
    "birches_in_dells": (T("birch"), 3, UPLAND, G(0.25, 0.5) + G(0.7, 0.85, KIND)),
    "birches_in_flower_forest": (T("birch"), 2, UPLAND, G(0.35, 0.6) + G(0.6, 0.75, KIND)),
    # ---- oaks: the forests' stands with glades, the tall ones in their hearts
    "tall_oaks": (T("tall_oak"), 3, LOW, G(0.5, 0.75)),
    "tall_oaks_dells": (T("tall_oak"), 4, LOW, G(0.25, 0.5, floor=0.03)),
    "tall_oaks_oakwood": (T("tall_oak"), 2, LOW, G(0.45, 0.7)),
    "oaks_forest": (T("oak"), 9, UPLAND, G(0.15, 0.4, floor=0.03) + S(0.7, 0.85, KIND, floor=0.35)),
    "oaks_few": (T("oak"), 3, UPLAND, G(0.2, 0.45, floor=0.02)),
    "oaks_flower_forest": (T("oak"), 3, UPLAND, G(0.35, 0.6, floor=0.02)),
    "oaks_edge": (T("oak"), 6, UPLAND, G(0.22, 0.45, floor=0.05)),
    "oaks_rare": (T("oak"), "r8", UPLAND, ()),
    # ---- wisteria in clumps through the flower forests
    "wisteria_forest": (L("wisteria"), 3, LOW, G(0.5, 0.7)),
    "wisteria_rare": (L("wisteria"), 1, LOW, G(0.6, 0.8)),
    # ---- the montane band's firs, in stands
    "small_firs_foothills": (T("small_fir"), 1, ["foothills"], G(0.3, 0.6)),
    "small_firs_montane": (T("small_fir"), 5, ["montane"], G(0.15, 0.4, floor=0.1)),
    # 0.40.0: in the lowland oak and birch woods, a few stands of firs in the patches where KIND runs lowest (the birches
    # take where it runs highest): spires over the round crowns, as WWOO's mixed woods have
    "firs_in_woods": (T("small_fir"), 2, LOW, G(0.3, 0.55) + S(0.07, 0.15, KIND)),
    "firs_montane": (T("fir"), 3, ["montane"], G(0.3, 0.55)),
}
for _name, (_f, _n, _bands, _groves) in TREE_PLACINGS.items():
    _depth = [edge_depth(0.2, 0.95, floor=0.025)] if _name.endswith("_edge") else []
    place(_name, "vegetal_decoration", _f, trees(_n, _groves, bands(*_bands), *_depth))
# wisteria and weeping oaks along the temperate rivers and lakes (Taran's card: flower forests and riversides)
place("wisteria_riverside", "vegetal_decoration", L("wisteria"), [rarity(3), *SURFACE, bands(*LOW), near_water(7)])
place("weeping_oaks_riverside", "vegetal_decoration", T("weeping_oak"), [rarity(4), *SURFACE, bands(*LOW), near_water(6)])
# A cherry grove thins out into the land round it (0.46.0): a few more cherries close by it, one here and there farther off, with
# petals under them. Without them its pink ended along a line, the hardest edge that was left between any two lands.
CHERRY = [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:would_survive", "state": {"Name": "minecraft:cherry_sapling"}}}]
place("cherries_near", "vegetal_decoration", "minecraft:cherry_bees_005", trees(3, (), near_land(22, "minecraft:cherry_grove"), *CHERRY))
place("cherries_far", "vegetal_decoration", "minecraft:cherry_bees_005", trees("r2", (), near_land(54, "minecraft:cherry_grove"), *CHERRY))
# huge mushrooms in the dark woods' clearings
place("huge_mushrooms_brown", "vegetal_decoration", "minecraft:huge_brown_mushroom", trees("r2", S(0.1, 0.3), bands(*UPLAND)))
place("huge_mushrooms_red", "vegetal_decoration", "minecraft:huge_red_mushroom", trees("r3", S(0.1, 0.3), bands(*UPLAND)))
# bushes on the groves' fringes, under their edges and a little out into the glades, not dotted over the open grass
BUSH_PLACINGS = {
    # name: (wood, tries a chunk, groves)
    "bushes_forest": ("oak", 4, F(0.06, 0.2, 0.3, 0.45)),
    "bushes_oakwood": ("oak", 2, F(0.1, 0.25, 0.35, 0.5)),
    "bushes_flower_forest": ("oak", 3, F(0.25, 0.4, 0.5, 0.65)),
    "bushes_parkland": ("oak", 4, F(0.45, 0.6, 0.8, 0.92)),
    "bushes_copses": ("oak", 3, F(0.82, 0.9, 0.96, 0.995)),
    "bushes_downs": ("oak", 1, G(0.75, 0.9)),
    "bushes_edge": ("oak", 4, F(0.3, 0.45, 0.75, 0.9)),
    "bushes_birch_forest": ("birch", 3, F(0.05, 0.15, 0.25, 0.4)),
    "bushes_birch_old": ("birch", 2, F(0.02, 0.1, 0.2, 0.35)),
    "bushes_birch_glades": ("birch", 3, F(0.42, 0.55, 0.65, 0.8, GLADES)),
    "bushes_birch_edge": ("birch", 4, F(0.3, 0.45, 0.75, 0.9)),
    "bushes_heath": ("birch", 2, F(0.7, 0.8, 0.93, 0.98)),
    "bushes_dark_forest": ("dark_oak", 3, F(0.02, 0.1, 0.2, 0.32)),
    "bushes_dark_edge": ("dark_oak", 4, F(0.3, 0.45, 0.7, 0.85)),
}
for _name, (_wood, _n, _groves) in BUSH_PLACINGS.items():
    _depth = [edge_depth(0, 0.35, floor=0.15), edge_depth(0.6, 1, invert=True, floor=0.2)] if _name.endswith("_edge") else []
    place(_name, "vegetal_decoration", L(f"bush_{_wood}"), trees(_n, _groves, bands(*UPLAND), *_depth))
# fallen logs, snags and stumps where the trees stand thickest, fewer out in the glades
for _what, _f, _n in (("fallen_oaks", "fallen_oak", "r3"), ("fallen_oaks_many", "fallen_oak", 1), ("fallen_birches", "fallen_birch", "r4"),
                      ("fallen_dark_oaks", "fallen_dark_oak", "r3"), ("oak_snags", "oak_snag", "r4"), ("oak_stumps", "oak_stump", "r3"),
                      ("dark_oak_snags", "dark_oak_snag", "r4")):
    place(_what, "vegetal_decoration", L(_f), trees(_n, G(0.1, 0.3, floor=0.25)))
# the low growth: patches a chunk (or one in n chunks) and the drifts they gather into. Grass and ferns lusher in some
# places than others (LUSH); flowers in drifts of clumps (MEADOW), in the woods only out in the glades (WOOD, sparse);
# clover where the flowers are not
LOW_GROWTH = {
    # name: (configured, patches, groves)
    # 0.40.0: grass on most of the ground where it is lush, as WWOO's (twenty vanilla patches a chunk in its woods): at
    # 0.39.9's five a chunk the woods' floors and the glades read as bare grass blocks
    "grass": ("grass", 10, G(0.2, 0.6, LUSH, floor=0.4)),
    "grass_few": ("grass", 5, G(0.3, 0.7, LUSH, floor=0.3)),
    "meadow_grass": ("meadow_grass", 7, G(0.15, 0.5, LUSH, floor=0.5)),
    "tall_grass": ("tall_grass", 5, G(0.25, 0.65, LUSH, floor=0.35)),
    "tall_grass_drifts": ("tall_grass", 2, G(0.55, 0.8, LUSH)),
    "forest_grass": ("forest_grass", 9, G(0.2, 0.5, LUSH, floor=0.35)),
    "ferns": ("ferns", 3, G(0.45, 0.7, LUSH, floor=0.1)),
    "ferns_many": ("ferns", 7, G(0.3, 0.6, LUSH, floor=0.25)),
    "meadow_flowers": ("meadow_flowers", 4, G(0.55, 0.75, MEADOW, floor=0.03)),
    "meadow_flowers_few": ("meadow_flowers", 2, G(0.65, 0.85, MEADOW)),
    "stray_flowers": ("stray_flowers", 1, ()),
    "forest_flowers": ("forest_flowers", 3, S(0.1, 0.25) + G(0.3, 0.5, MEADOW)),
    "birch_flowers": ("birch_flowers", 3, S(0.05, 0.2) + G(0.35, 0.55, MEADOW)),
    "glade_flowers": ("birch_flowers", 4, S(0.5, 0.6, GLADES) + G(0.45, 0.65, MEADOW, floor=0.05)),
    "white_flowers": ("white_flowers", 3, S(0.1, 0.3) + G(0.45, 0.65, MEADOW)),
    "heath_flowers": ("white_flowers", 3, G(0.45, 0.65, MEADOW)),
    "flower_forest_flowers": ("flower_forest_flowers", 6, S(0.5, 0.65) + G(0.25, 0.45, MEADOW, floor=0.1)),
    "terrace_flowers": ("flower_forest_flowers", 3, G(0.4, 0.6, MEADOW)),
    "tall_flowers": ("tall_flowers", 2, G(0.6, 0.8, MEADOW)),
    "sunflowers": ("sunflowers", 4, G(0.55, 0.75, KIND)),
    "clover": ("clover", 2, S(0.35, 0.55, MEADOW) + G(0.5, 0.7, LUSH)),
    "clover_many": ("clover", 4, S(0.35, 0.55, MEADOW)),
    "heather": ("heather", 3, G(0.4, 0.7, MEADOW, floor=0.05)),
    # (glowcaps a patch in one chunk in two: at three a chunk they laid six on every hundred columns of the Deepwood)
    "glowcaps": ("glowcaps", "r2", ()),
}
for _what, (_f, _n, _groves) in LOW_GROWTH.items():
    _depth = [edge_depth(0.25, 0.85, invert=True, floor=0.18)] if _what == "tall_grass" else []
    place(_what, "vegetal_decoration", L(_f), [rarity(int(_n[1:])) if isinstance(_n, str) else count(_n), IN_SQUARE, *_groves,
                                               heightmap("MOTION_BLOCKING_NO_LEAVES"), BIOME, *_depth])
# (the biome is looked at on the ground: a feature's origin starts at the bottom of the world, under the caves' biomes)
place("cherry_petals", "vegetal_decoration", "minecraft:flower_cherry", [count(2), IN_SQUARE, heightmap("MOTION_BLOCKING"), BIOME, near_land(26, "minecraft:cherry_grove")])
place("leaf_litter", "vegetal_decoration", L("leaf_litter"), [IN_SQUARE, heightmap("MOTION_BLOCKING_NO_LEAVES"), BIOME])
place("deep_leaf_litter", "vegetal_decoration", L("deep_leaf_litter"), [IN_SQUARE, heightmap("MOTION_BLOCKING_NO_LEAVES"), BIOME])
MASTER = list(PLACED)

# ----------------------------------------------------------------------------------------------- the lands
# Each land's own features (the vanilla biomes' and the sub-biomes'), by name; written in MASTER's order.
FOREST_FLOOR = ["leaf_litter", "forest_grass", "forest_flowers", "fallen_oaks", "oak_stumps"]
LANDS = {
    # ---- the vanilla biomes, restyled
    "minecraft:plains": ["copse_oaks", "bushes_copses", "weeping_oaks_riverside", "wisteria_riverside", "rare_granite_boulders", "meadow_grass",
                         "tall_grass_drifts", "meadow_flowers", "stray_flowers", "clover"],
    "minecraft:sunflower_plains": ["granite_near_surface", "copse_oaks", "bushes_copses", "weeping_oaks_riverside", "rare_granite_boulders",
                                   "meadow_grass", "tall_grass_drifts", "meadow_flowers", "stray_flowers", "sunflowers", "clover"],
    "minecraft:forest": ["oaks_forest", "tall_oaks", "birches_in_oaks", "firs_in_woods", "bushes_forest", "small_firs_foothills", "small_firs_montane", "firs_montane",
                         "wisteria_riverside", "stone_boulders", *FOREST_FLOOR, "ferns"],
    "minecraft:flower_forest": ["diorite_near_surface", "wisteria_forest", "old_oaks_wisteria", "oaks_flower_forest", "birches_in_flower_forest",
                                "bushes_flower_forest", "small_firs_montane", "flower_forest_flowers", "tall_flowers", "grass", "clover", "leaf_litter"],
    "minecraft:birch_forest": ["granite_near_surface", "birches_forest", "leaning_birches", "firs_in_woods", "bushes_birch_forest", "small_firs_montane",
                               "wisteria_riverside", "fallen_birches", "grass", "birch_flowers", "leaf_litter"],
    "minecraft:old_growth_birch_forest": ["granite_near_surface", "tall_birches", "leaning_birches", "birches_young", "bushes_birch_old",
                                          "small_firs_montane", "fallen_birches", "ferns", "grass", "white_flowers", "leaf_litter"],
    "minecraft:dark_forest": ["dark_oaks", "dark_oaks_old", "oaks_rare", "huge_mushrooms_brown", "huge_mushrooms_red", "bushes_dark_forest",
                              "small_firs_montane", "fallen_dark_oaks", "ferns", "forest_grass", "leaf_litter"],
    # ---- the sub-biomes
    "oak_parkland": ["elder_oaks", "great_oaks_parkland", "oaks_parkland", "bushes_parkland", "weeping_oaks_riverside", "meadow_grass", "tall_grass_drifts",
                     "meadow_flowers", "stray_flowers", "clover"],
    "boulder_downs": ["granite_near_surface", "granite_boulders", "small_granite_boulders", "bushes_downs", "grass", "meadow_flowers_few"],
    "pale_heath": ["diorite_near_surface", "pale_stone", "birches_heath", "bushes_heath", "heather", "grass_few", "heath_flowers"],
    "old_oakwood": ["elder_oaks", "old_oaks", "oaks_few", "tall_oaks_oakwood", "bushes_oakwood", "fallen_oaks_many", "oak_snags", "oak_stumps", "ferns",
                    "forest_grass", "forest_flowers", "deep_leaf_litter"],
    "fernwood_dells": ["tall_oaks_dells", "oaks_few", "birches_in_dells", "moss_beds", "fallen_oaks", "ferns_many", "forest_grass", "leaf_litter"],
    "rootheave_wood": ["root_knolls", "old_oaks_rare", "tall_oaks", "oaks_few", "fallen_oaks", "ferns", "forest_grass", "deep_leaf_litter"],
    "birch_glades": ["birches_glades", "leaning_birches_glades", "bushes_birch_glades", "grass", "glade_flowers", "clover_many", "leaf_litter"],
    "deepwood": ["tall_dark_oaks", "dark_oaks_old", "dark_oaks_few", "huge_mushrooms_brown", "bushes_dark_forest", "fallen_dark_oaks",
                 "dark_oak_snags", "ferns", "forest_grass", "glowcaps", "deep_leaf_litter"],
    "forest_edge": ["oaks_edge", "bushes_edge", "tall_grass", "meadow_flowers_few", "leaf_litter"],
    "birch_forest_edge": ["granite_near_surface", "birches_edge", "bushes_birch_edge", "tall_grass", "birch_flowers", "leaf_litter"],
    "dark_forest_edge": ["dark_oaks_edge", "bushes_dark_edge", "tall_grass", "ferns", "leaf_litter"],
    "silverwood": ["granite_near_surface", "tall_birches_silverwood", "leaning_birches_few", "fallen_birches", "ferns", "white_flowers",
                   "grass_few", "leaf_litter"],
    "calcite_terraces": ["diorite_near_surface", "calcite_terraces", "wisteria_rare", "birches_rare", "grass", "terrace_flowers"],
    "karst_fields": ["karst_pavement", "limestone_boulders", "bushes_downs", "grass_few", "meadow_flowers_few"],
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
LOOKS = {"plains": (0x7FCF50, 0x60B737), "sunflower_plains": (0x85CE4C, 0x67BB38), "forest": (0x64C64D, 0x50AD35),
         "flower_forest": (0x70CE4E, 0x5BB639), "birch_forest": (0x7BCD57, 0x61B73F), "old_growth_birch_forest": (0x72C955, 0x5FB13C),
         "dark_forest": (0x51A642, 0x40982F)}

SUBS = {
    # ---- parts: a share of each parent land, in patches a few hundred blocks across
    "oak_parkland": ("Oak Parkland", "plains", {"kind": "part", "weight": 0.22, "bands": LOW}, (0x88D354, 0x60B737)),
    "boulder_downs": ("Boulder Downs", "plains", {"kind": "part", "weight": 0.18, "bands": UPLAND}, (0x80CA50, 0x5CB53B)),
    "pale_heath": ("Pale Heath", "plains", {"kind": "part", "weight": 0.15, "bands": UPLAND,
                                            "within": ["minecraft:plains", *BIRCH_FORESTS]}, (0x8CD36A, 0x72BD51)),
    "old_oakwood": ("Old Oakwood", "forest", {"kind": "part", "weight": 0.28, "bands": LOW}, (0x5FBC48, 0x4CAA33)),
    "fernwood_dells": ("Fernwood Dells", "forest", {"kind": "part", "weight": 0.2, "bands": LOW}, (0x58BC49, 0x46A537)),
    "birch_glades": ("Birch Glades", "birch_forest", {"kind": "part", "weight": 0.35, "bands": LOW, "within": BIRCH_FORESTS},
                     (0x85D05A, 0x64B840)),
    "deepwood": ("Deepwood", "dark_forest", {"kind": "part", "weight": 0.4, "bands": LOW}, (0x47963D, 0x38842B)),
    # ---- a tell: the patches whose heart lies over the most Root Vault mouths (the caves' own field, CaveFields.MOUTHS,
    # over 42% of the ground within 64 blocks: about one forest patch in five), the vaults under the forests showing
    # through as heaved ground
    "rootheave_wood": ("Rootheave Wood", "forest", {"kind": "tell", "bands": LOW, "within": ["minecraft:forest", "minecraft:flower_forest"],
                                                    "tell": {"field": "mouths", "min": 0.42}}, (0x63BF49, 0x4EAC36)),
    # ---- edges where the woods meet open land: trees thin into shrubs and tall grass (Taran's card: this phase), 16 to 48
    # blocks deep (at 32 to 96 they took 41% of the forests on the test seed, more than the forest kept for itself)
    "forest_edge": ("Forest Edge", "forest", {"kind": "edge", "within": ["minecraft:forest", "minecraft:flower_forest"], "edge_with": OPEN_LANDS,
                                              "width": [16, 48]}, (0x75CD50, 0x5BB239)),
    "birch_forest_edge": ("Birch Forest Edge", "birch_forest", {"kind": "edge", "within": BIRCH_FORESTS, "edge_with": OPEN_LANDS,
                                                                "width": [16, 48]}, (0x7FCC54, 0x61B73F)),
    # (a dark forest thins where it meets lighter woods too: most dark forests here sit inside forests, not on open land)
    "dark_forest_edge": ("Dark Forest Edge", "dark_forest", {"kind": "edge", "edge_with": OPEN_LANDS + LIGHT_WOODS, "width": [16, 40]},
                         (0x5DB246, 0x479F36)),
    # ---- hidden landscapes: rare, far apart
    "silverwood": ("Silverwood", "birch_forest", {"kind": "hidden", "within": BIRCH_FORESTS, "bands": LOW, "spacing": 2400, "size": [220, 360]},
                   (0x92D478, 0x83C671)),
    # the terraces are cut into a slope, so a site needs one
    "calcite_terraces": ("Calcite Terraces", "flower_forest", {"kind": "hidden", "within": ["minecraft:flower_forest", "minecraft:meadow"],
                                                               "bands": UPLAND, "spacing": 2000, "size": [140, 240], "seat": {"rise": 8}},
                         (0x7DD356, 0x5DB83E), {"water_color": 0x3F8EE8, "water_fog_color": 0x0A2A5C}),
    # over a sinkhole: the site moves to the strongest point of the sinkholes' own field near it (CaveFields.PITS), and
    # only where it peaks at 0.62 (the caves' T_TOP: a pit with a wide rim), so a big sinkhole opens near its middle
    "karst_fields": ("Karst Fields", "plains", {"kind": "hidden", "within": ["minecraft:plains", "minecraft:savanna"], "bands": UPLAND,
                                                "spacing": 3000, "size": [240, 400], "tell": {"field": "pits", "min": 0.62}},
                     (0x86CC55, 0x68B741)),
}
# Their own rock where it differs from their parent's (esoterra_depths:rock/<rock>, read by surface.py's ROCKS)
SUB_ROCKS = {"granite": [f"{MOD}:boulder_downs"], "diorite": [f"{MOD}:pale_heath"]}


# the green lands that a cherry grove can lie beside, here and in the cold and dry families (surface_layout.py)
BY_CHERRIES = ["plains", "sunflower_plains", "forest", "flower_forest", "birch_forest", "old_growth_birch_forest", "meadow", "goldgrass"]
CHERRY_FRINGE = ["cherries_near", "cherries_far", "cherry_petals"]


def fringed(lands, subs):
    """Gives the cherry groves' fringe to every one of these lands that lies on or in a land beside one, but the hidden places."""
    for name, features in lands.items():
        entry = subs.get(name)
        if name == "goldgrass" or not (entry and entry[2]["kind"] in ("hidden", "band", "zone")) and (entry[1] if entry else name[len("minecraft:"):]) in BY_CHERRIES:
            features.extend(CHERRY_FRINGE)


fringed(LANDS, SUBS)


def sub_biome_entries(subs=SUBS):
    """(name, fields) for surface.SUB_BIOMES."""
    out = []
    for name, entry in subs.items():
        fields = dict(entry[2])
        fields["parent"] = "minecraft:" + entry[1]
        out.append((name, fields))
    return out


def biome_file(name, entry, sky=VANILLA_SKY, climate=VANILLA_CLIMATE, music=MUSIC):
    eng, parent, fields, (grass, foliage) = entry[:4]
    extra = entry[4] if len(entry) > 4 else {}
    temp, downfall = climate[parent]
    effects = {"sky_color": sky[parent], "fog_color": 0xC0D8FF, "water_color": WATER, "water_fog_color": WATER_FOG,
               "grass_color": grass, "foliage_color": foliage,
               "mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 6000, "block_search_extent": 8, "offset": 2.0}}
    effects.update(extra)
    if music[parent]:
        effects["music"] = {"sound": music[parent], "min_delay": 12000, "max_delay": 24000, "replace_current_music": False}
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
                        "biomes": {f"{MOD}:silverwood": 0xBAE2A0, f"{MOD}:pale_heath": 0xA8DA81},
                        # gold in one stand in five of the Birch Glades (Taran's card); bright, as the leaves' grey texture darkens
                        # it (0xE2B23C read as ochre brown in the game)
                        "stands": {f"{MOD}:birch_glades": {"color": 0xF4C842, "share": 0.2, "size": 40}}}}


def land_id(name): return name if ":" in name else f"{MOD}:{name}"


# A land that the layout puts between the game's own (surface_layout.py): its parent lends it its tags, plants and animals, and
# the climate is its own.
OWN_CLIMATE = ["features", "carvers", "spawns"]


def zone(title, parent, colours, climate, effects=None, **more):
    """climate: (temperature, downfall), a downfall of 0 for one without rain."""
    return (title, parent, {"kind": "zone", "inherit": OWN_CLIMATE, **more}, colours, effects or {}, climate)


def zone_file(name, entry, sky, music):
    """A zone's biome file: its sky and music its parent's unless it names its own."""
    contents = biome_file(name, entry[:5], sky, {entry[1]: entry[5]}, music)
    contents["has_precipitation"] = entry[5][1] > 0
    return contents


# 0.40.0: the temperate woods' oak, dark oak and birch leaves in a mix of greens, crown by crown, not one green over a
# whole wood (WWOO's woods mix trees of several colours); client.LeafTints, client setting lands.leafShades
LEAF_TINTS["shades"] = {"biomes": sorted(land_id(n) for n in LANDS), "size": 8, "strength": 1.0, "stand": 0.7}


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


def write_all(res_dir, write):
    """Write the temperate assets and return their English names and ordered land features."""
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
    # Immersive Weathering lays its dark loam in half of every dark forest: soil under the closed crowns, but bare brown
    # ground on the forest's open edge
    write(os.path.join(mods, "dark_edge_strip.json"), {"type": f"{MOD}:strip_features", "biomes": f"{MOD}:dark_forest_edge",
                                                       "namespaces": [], "features": ["immersive_weathering:loam"]})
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
    return names, lands
