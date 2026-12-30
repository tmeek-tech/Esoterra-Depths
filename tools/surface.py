"""The biome overhaul's data (from 0.39.8, Phase 1 of six: the groundwork). Called from gen_data.py.

The plan: Taran's "Esoterra's own biome overhaul" doc (https://claude.ai/artifact/PrDcu3b4jtSBQG9Rqtbawi) and its
build notes (project files exploration-remix/biome-overhaul/). Esoterra builds its own overhaul inside Depths, family by
family, in place of William Wythers' Overhauled Overworld (WWOO). Since the last phase (0.45.2) nothing here needs WWOO, and
where it is installed all the same, its features come out of every biome.

This module writes:
  - the shared biome tags Depths and Esoterra: Core both read: each vanilla surface biome's family
    (esoterra_depths:family/<family>) and the stone near the ground under it (esoterra_depths:rock/<rock>). Every
    sub-biome joins the tags its parent is in when the server binds them (world.surface.SubBiomeTags), so a list that
    names a vanilla biome or one of these tags reaches its sub-biomes too;
  - the sub-biomes (none yet: the families' phases add them) in data/<namespace>/esoterra_depths/sub_biome/, and the
    one biome modifier that gives each its parent's features, carvers and mob spawns (forge/biome_modifier/sub_biomes);
  - vanilla's stone blobs and lava lakes taken out, as WWOO takes them out: the granite, diorite, andesite and dirt
    blobs placed nowhere, the gravel blobs kept but never where they would show in a cave wall, no lava lakes, and
    fewer lava springs, lower down. The numbers are WWOO 2.0.0's, so the stone is the same with it and without it.
    Written as overrides of vanilla's own placed and configured features, never by taking features out of biomes: every
    feature keeps its place in the game's order, so each keeps its random seed and every tree, ore and flower stays
    where it was;
  - the tree builder's first kinds (esoterra_depths:tree/<kind>), placed in no biome yet: samples to look at with
    /place feature, for the families' phases to grow from;
  - from Phase 2 (0.39.9), the temperate lands, written by surface_temperate.py: their sub-biomes, trees and plants,
    WWOO taken out of them, their colours, and the birch leaves' colours by place;
  - from Phase 3 (0.41.0–0.41.1), the cold lands, mountains, conifers and snow line (surface_cold.py);
  - from Phase 4 (0.42.0), the dry lands: deserts, badlands and savannas (surface_dry.py)
  - from Phase 5 (0.43.0), the wet lands (surface_wet.py: cypress swamps, marshes and mangroves; 0.44.0,
    surface_jungle.py: jungles; 0.44.1, surface_fens.py: fens, the open swamp and the mushroom lands);
  - from Phase 6 (0.45.0), the coasts and the water (surface_coasts.py);
  - from 0.46.0, which land lies where (surface_layout.py): the chart that takes the game's own table's place;
  - from 0.49.2, which lands sound like what (surface_sounds.py).
"""
import os

MOD = "esoterra_depths"

# ----------------------------------------------------------------------------------------------- families
# Every vanilla surface biome in exactly one family, the doc's six (its "wet and tropical" is wet, its "coasts and
# water" coasts). The caves' biomes (dripstone caves, lush caves, the deep dark) are in none.
FAMILIES = {
    "temperate": ["plains", "sunflower_plains", "forest", "flower_forest", "birch_forest", "old_growth_birch_forest", "dark_forest"],
    "cold": ["taiga", "old_growth_pine_taiga", "old_growth_spruce_taiga", "snowy_taiga", "snowy_plains", "ice_spikes", "grove"],
    "mountains": ["meadow", "cherry_grove", "snowy_slopes", "frozen_peaks", "jagged_peaks", "stony_peaks", "windswept_hills",
                  "windswept_gravelly_hills", "windswept_forest"],
    "dry": ["desert", "savanna", "savanna_plateau", "windswept_savanna", "badlands", "eroded_badlands", "wooded_badlands"],
    "wet": ["jungle", "sparse_jungle", "bamboo_jungle", "swamp", "mangrove_swamp", "mushroom_fields"],
    "coasts": ["beach", "snowy_beach", "stony_shore", "river", "frozen_river", "ocean", "deep_ocean", "cold_ocean", "deep_cold_ocean",
               "lukewarm_ocean", "deep_lukewarm_ocean", "warm_ocean", "frozen_ocean", "deep_frozen_ocean"],
}
# Every overworld surface biome of 1.20.1, for the check that each is in one family.
VANILLA_SURFACE = sorted(b for bs in FAMILIES.values() for b in bs)
VANILLA_CAVES = ["dripstone_caves", "lush_caves", "deep_dark"]

# ----------------------------------------------------------------------------------------------- rock
# The rock lands: the stone near the ground under each surface biome, where it is not plain stone, which the host rock
# round the Upper Caves is of too (SurfaceOracle, HostRock; 0.14 to 0.39.7 these were esoterra_depths:upper/host/<rock>,
# from worldgen.HOST_ROCKS). "stone" keeps the caves under a biome in plain stone, whatever its cover. Esoterra: Core's tin
# and pegmatite follow rock/granite. This tag is the one place that says where each rock lies.
# 0.45.2: four lands had the rock WWOO turned their stone into and nothing shows there now. The stony peaks have the andesite
# that cold_ground gives their faces; the windswept hills and mushroom fields limestone, and the mangrove swamps veridium, as
# their cover suggests (Overhead.hostOf).
ROCKS = {
    "granite": ["minecraft:birch_forest", "minecraft:old_growth_birch_forest", "minecraft:sunflower_plains"],
    "diorite": ["minecraft:flower_forest"],
    "andesite": ["minecraft:cherry_grove", "minecraft:meadow", "minecraft:jagged_peaks", "minecraft:frozen_peaks", "minecraft:stony_peaks"],
    "deepslate": ["minecraft:windswept_forest", "minecraft:windswept_gravelly_hills"],
    "blackstone": [],
    "basalt": [],
    "terracotta": ["minecraft:badlands", "minecraft:eroded_badlands", "minecraft:wooded_badlands"],
    "stone": ["minecraft:ice_spikes"],
    # 0.44.0: Create's green stone under the jungles' crags
    "veridium": [],
}

# ----------------------------------------------------------------------------------------------- sub-biomes
# Each: (name, fields). The biome is esoterra_depths:<name> (its own biome file, written by the family's phase);
# fields as world.surface.SubBiome reads them: parent, kind (part, edge, tell, hidden, band), weight, bands, from, edge_with, width,
# spacing, size, warp, within, not_tags, inherit, tell. Phase 1 added none; Phase 2 the temperate lands' (surface_temperate.py).
import surface_temperate  # noqa: E402
import surface_cold  # noqa: E402
import surface_dry  # noqa: E402
import surface_wet  # noqa: E402
import surface_jungle  # noqa: E402
import surface_fens  # noqa: E402
import surface_coasts  # noqa: E402
import surface_layout  # noqa: E402
import surface_sounds  # noqa: E402
from surface_temperate import floats, ints, land_id, tree  # noqa: E402
SUB_BIOMES = surface_temperate.sub_biome_entries()
SUB_BIOMES += surface_temperate.sub_biome_entries(surface_cold.SUBS)
SUB_BIOMES += surface_temperate.sub_biome_entries(surface_dry.SUBS)
SUB_BIOMES += surface_temperate.sub_biome_entries(surface_wet.SUBS)
SUB_BIOMES += surface_temperate.sub_biome_entries(surface_jungle.SUBS)
SUB_BIOMES += surface_temperate.sub_biome_entries(surface_fens.SUBS)
SUB_BIOMES += surface_temperate.sub_biome_entries(surface_coasts.SUBS)
# a sub-biome on a rock of its own (the Boulder Downs' granite, the Pale Heath's diorite)
for _rock, _subs in surface_temperate.SUB_ROCKS.items():
    ROCKS[_rock] = ROCKS[_rock] + _subs
for _rock, _subs in surface_cold.SUB_ROCKS.items():
    ROCKS[_rock] = ROCKS[_rock] + _subs
for _rock, _subs in surface_jungle.SUB_ROCKS.items():
    ROCKS[_rock] = ROCKS[_rock] + _subs
for _rock, _subs in surface_coasts.SUB_ROCKS.items():
    ROCKS[_rock] = ROCKS[_rock] + _subs

# ----------------------------------------------------------------------------------------------- stone blobs
STONE = {"predicate_type": "minecraft:tag_match", "tag": "minecraft:base_stone_overworld"}


def ore(block, size, discard):
    return {"type": "minecraft:ore", "config": {"discard_chance_on_air_exposure": discard, "size": size,
                                                "targets": [{"state": {"Name": block}, "target": STONE}]}}


def uniform_height(lo, hi):
    return {"type": "minecraft:uniform", "min_inclusive": lo, "max_inclusive": hi}


def counted(feature, count, *placement):
    return {"feature": feature, "placement": [{"type": "minecraft:count", "count": count}, *placement]}


IN_SQUARE, BIOME = {"type": "minecraft:in_square"}, {"type": "minecraft:biome"}

# vanilla's configured blobs: the same blocks and sizes, but none left where it would meet the air of a cave
CONFIGURED = {
    "ore_granite": ore("minecraft:granite", 64, 1.0),
    "ore_diorite": ore("minecraft:diorite", 64, 1.0),
    "ore_andesite": ore("minecraft:andesite", 64, 1.0),
    "ore_dirt": ore("minecraft:dirt", 33, 1.0),
    "ore_gravel": ore("minecraft:gravel", 33, 1.0),
}
UPPER, LOWER = uniform_height({"absolute": 64}, {"absolute": 128}), uniform_height({"absolute": 0}, {"absolute": 60})
SPRINGS = {"type": "minecraft:height_range", "height": {"type": "minecraft:very_biased_to_bottom", "min_inclusive": {"above_bottom": 0},
                                                         "max_inclusive": {"below_top": 194}, "inner": 8}}
# vanilla's placements: the blobs and lava lakes placed nowhere, the lava springs fewer and lower
PLACED = {
    **{f"ore_{rock}_{part}": counted(f"minecraft:ore_{rock}", 0, IN_SQUARE, {"type": "minecraft:height_range", "height": h}, BIOME)
       for rock in ("granite", "diorite", "andesite") for part, h in (("upper", UPPER), ("lower", LOWER))},
    "ore_dirt": counted("minecraft:ore_dirt", 0, IN_SQUARE,
                        {"type": "minecraft:height_range", "height": uniform_height({"absolute": 0}, {"absolute": 160})}, BIOME),
    "lake_lava_surface": counted("minecraft:lake_lava", 0, IN_SQUARE, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, BIOME),
    "lake_lava_underground": counted("minecraft:lake_lava", 0, IN_SQUARE,
                                     {"type": "minecraft:height_range", "height": uniform_height({"absolute": 0}, {"below_top": 0})}, BIOME),
    "spring_lava": counted("minecraft:spring_lava_overworld", 8, IN_SQUARE, SPRINGS, BIOME),
    "spring_lava_frozen": counted("minecraft:spring_lava_frozen", 8, IN_SQUARE, SPRINGS, BIOME),
}
# the vanilla files the data overrides (gen_data.py owns these two folders)
OVERRIDE_DIRS = ("data/minecraft/worldgen/placed_feature", "data/minecraft/worldgen/configured_feature")

# ----------------------------------------------------------------------------------------------- trees
# Phase 1's samples share the temperate trees' log, bark and leaf providers.
# /place feature esoterra_depths:tree/<kind> shows one.
TREES = {
    # (0.39.9: the great oak is the temperate lands' own now, three wide, in surface_temperate.TREES)
    # a tall slender birch leaning a little, a narrow crown high up
    "leaning_birch": tree("birch", (14, 19), {"shape": "round", "radius": ints(2, 3), "height": ints(5, 7), "gaps": 0.3, "tip_radius": 2},
                          lean=(0.05, 0.2), bend=0.6,
                          branches={"count": ints(2, 4), "from": 0.6, "length": ints(2, 3), "rise": 0.8, "droop": 0.0, "twigs": False}),
    # a tall fir: a straight trunk under a tiered cone, short level branches inside it
    "fir": tree("spruce", (20, 27), {"shape": "cone", "radius": ints(4, 5), "height": ints(15, 19), "gaps": 0.2, "tip_radius": 1, "tiers": 5},
                branches={"count": ints(10, 14), "from": 0.3, "length": ints(3, 4), "rise": 0.05, "droop": 0.3, "twigs": False}),
    # a pine bent by the wind: a trunk that leans and bends near its top, its crown flat pads all to one side
    "windbent_pine": tree("spruce", (9, 13), {"shape": "flat", "radius": ints(3, 4), "height": 2, "gaps": 0.35, "tip_radius": 2},
                          lean=(0.35, 0.5), bend=0.8,
                          branches={"count": ints(3, 4), "from": 0.65, "length": ints(3, 4), "rise": 0.15, "droop": 0.0}),
    # an old dark oak: a 2x2 trunk with buttresses, a wide low crown of many clusters
    "old_dark_oak": tree("dark_oak", (8, 11), {"shape": "round", "radius": ints(4, 5), "height": ints(4, 5), "gaps": 0.25, "tip_radius": 3},
                         width=2,
                         fork={"chance": 0.35, "at": floats(0.6, 0.8), "leaders": 2, "spread": 0.3},
                         branches={"count": ints(5, 7), "from": 0.45, "length": ints(4, 6), "rise": 0.35, "droop": 0.1},
                         roots={"count": ints(4, 6), "length": ints(2, 3), "flare": True}),
    # a weeping tree on oak: long sagging branches with strands of leaves hanging from them
    "weeping_oak": tree("oak", (10, 13), {"shape": "weeping", "radius": 3, "height": ints(3, 4), "gaps": 0.25, "tip_radius": 2},
                        lean=(0.0, 0.1),
                        branches={"count": ints(5, 7), "from": 0.6, "length": ints(4, 5), "rise": 0.4, "droop": 0.35},
                        decorators=[{"type": "minecraft:leave_vine", "probability": 0.15}]),
    # a poplar: a tall narrow column of leaves
    "poplar": tree("birch", (13, 17), {"shape": "column", "radius": 2, "height": ints(10, 13), "gaps": 0.2},
                   branches={"count": ints(4, 6), "from": 0.35, "length": 1, "rise": 1.0, "droop": 0.0, "twigs": False}),
}


TREES.update(surface_temperate.TREES)
TREES.update(surface_cold.TREES)
assert not TREES.keys() & surface_dry.TREES.keys()
TREES.update(surface_dry.TREES)
assert not TREES.keys() & surface_wet.TREES.keys()
TREES.update(surface_wet.TREES)
assert not TREES.keys() & surface_jungle.TREES.keys()
TREES.update(surface_jungle.TREES)
assert not TREES.keys() & surface_fens.TREES.keys()
TREES.update(surface_fens.TREES)
assert not TREES.keys() & surface_coasts.TREES.keys()
TREES.update(surface_coasts.TREES)


def check():
    """Every vanilla surface biome in exactly one family; every rock land a known biome."""
    seen = {}
    for fam, bs in FAMILIES.items():
        for b in bs:
            assert b not in seen, f"{b} is in two families ({seen[b]} and {fam})"
            seen[b] = fam
    assert not set(seen) & set(VANILLA_CAVES), "a cave biome is in a family"
    assert len(seen) == 53 - len(VANILLA_CAVES), f"{len(seen)} biomes in the families, 1.20.1 has {53 - len(VANILLA_CAVES)} on the surface"
    subs = {f"{MOD}:{name}" for name, _ in SUB_BIOMES}
    for rock, bs in ROCKS.items():
        for b in bs:
            assert (b.startswith("minecraft:") and b[10:] in seen) or b in subs, f"rock/{rock}: {b} is not a surface biome or a sub-biome"
    rocked = [b for bs in ROCKS.values() for b in bs]
    assert len(rocked) == len(set(rocked)), "a biome lies on two rocks"
    # A patch is drawn against the sum for its parent, across all families (including "within").
    assert len(subs) == len(SUB_BIOMES), "duplicate sub-biome id"
    parents = {"minecraft:" + b for b in seen}
    zones = {f"{MOD}:{name}" for name, fields in SUB_BIOMES if fields["kind"] == "zone"}
    placed = {r["land"] for r in surface_layout.RULES}
    assert zones <= placed, f"the layout places no {sorted(zones - placed)}"
    assert placed <= parents | subs, f"the layout places {sorted(placed - parents - subs)}, which are no biomes"
    weights = {}
    for name, fields in SUB_BIOMES:
        assert fields["parent"] in parents, name
        assert fields["kind"] in ("part", "edge", "hidden", "tell", "band", "zone"), name
        assert all(b in surface_temperate.ALL_BANDS for b in fields.get("bands", [])), name
        assert "from" not in fields or fields["kind"] == "band", name
        if fields["kind"] == "part":
            assert 0 < fields["weight"] <= 1, name
            for land in fields.get("within", [fields["parent"]]):
                assert land in parents | zones, name
                weights[land] = weights.get(land, 0) + fields["weight"]
    assert all(w <= 1.0 for w in weights.values()), weights
    assert set(surface_cold.LOOKS) == set(FAMILIES["cold"] + FAMILIES["mountains"])
    assert set(surface_dry.LOOKS) == set(FAMILIES["dry"])


def write_all(res_dir, write, tag):
    """res_dir: src/main/resources; write(path, obj) writes JSON; tag(ns, kind, name, values) writes a tag."""
    check()
    data = os.path.join(res_dir, "data")
    for fam, bs in FAMILIES.items():
        tag(MOD, "worldgen/biome", "family/" + fam, ["minecraft:" + b for b in bs])
    for rock, bs in ROCKS.items():
        tag(MOD, "worldgen/biome", "rock/" + rock, bs)
    surface_sounds.write_all(tag, {"minecraft:" + b for b in VANILLA_SURFACE} | {f"{MOD}:{name}" for name, _ in SUB_BIOMES})
    for name, fields in SUB_BIOMES:
        write(os.path.join(data, MOD, MOD, "sub_biome", name + ".json"), {"biome": f"{MOD}:{name}", **fields})
    # one modifier gives every sub-biome its parent's own settings (world.surface.SubBiomeModifier)
    write(os.path.join(data, MOD, "forge", "biome_modifier", "sub_biomes.json"), {"type": f"{MOD}:sub_biomes"})
    surface_layout.write_all(res_dir, write)
    for name, cf in CONFIGURED.items():
        write(os.path.join(data, "minecraft", "worldgen", "configured_feature", name + ".json"), cf)
    for name, pf in PLACED.items():
        write(os.path.join(data, "minecraft", "worldgen", "placed_feature", name + ".json"), pf)
    for name, cf in TREES.items():
        write(os.path.join(data, MOD, "worldgen", "configured_feature", "tree", name + ".json"), cf)
    names, temperate = surface_temperate.write_all(res_dir, write)
    cold_names, cold = surface_cold.write_all(res_dir, write, tag)
    names.update(cold_names)
    dry_names, dry = surface_dry.write_all(res_dir, write, tag)
    names.update(dry_names)
    wet_names, wet = surface_wet.write_all(res_dir, write, tag)
    names.update(wet_names)
    jungle_names, jungle = surface_jungle.write_all(res_dir, write, tag)
    names.update(jungle_names)
    fen_names, fens = surface_fens.write_all(res_dir, write, tag)
    names.update(fen_names)
    coast_names, coasts = surface_coasts.write_all(res_dir, write, tag)
    names.update(coast_names)
    # Features of other mods that have no biome filter stay out of these (world.surface.land.OwnLands).
    tag(MOD, "worldgen/biome", "keeps_to_itself",
        [f"{MOD}:{k}" for k in ("dune_sea", "salt_flats", "oasis", "cypress_swamp", "reed_marsh")] + [surface_wet.MANGROVE]
        + [land_id(k) for k in (*surface_jungle.LANDS, *surface_fens.LANDS, *surface_coasts.LANDS)])
    # All families share plants. A modifier that adds a feature in between two families
    # would put that feature on opposite sides of the same plant and prevent world creation.
    write(os.path.join(data, MOD, "forge", "biome_modifier", "temperate_lands.json"),
          {"type": f"{MOD}:land_features", "lands": temperate + cold + dry + wet + jungle + fens + coasts})
    tints = surface_temperate.LEAF_TINTS
    # (0.46.2: the open swamp and the fens stood in the wet list, which their oak leaves never ask)
    shades = {**tints["shades"], "biomes": sorted(tints["shades"]["biomes"] + list(surface_cold.NEEDLES)
                                                 + ["minecraft:wooded_badlands", f"{MOD}:prairie", surface_fens.SWAMP,
                                                    *(f"{MOD}:{k}" for k in ("cypress_swamp", "reed_marsh", "mistfens"))])}
    # Wide acacia crowns need broader patches and a gentler shift than the temperate woods.
    dry = {"biomes": sorted(surface_dry.land_id(n) for n in surface_dry.LANDS),
           "size": 12, "strength": 0.65, "stand": 0.5}
    # The jungles' canopy: crown by crown as the temperate woods, a little calmer, the greens all deep; the mangroves' the same.
    wet_shades = {"biomes": sorted(land_id(n) for n in (*surface_jungle.LANDS, surface_wet.MANGROVE)), "size": 10, "strength": 0.8, "stand": 0.6}
    write(os.path.join(res_dir, "assets", MOD, "leaf_tints.json"),
          {**tints, "shades": shades, "dry": dry, "wet": wet_shades, "spruce": {"biomes": surface_cold.NEEDLES}})
    return names
