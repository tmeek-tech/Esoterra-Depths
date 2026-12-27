"""Cold woods, tablelands and mountains. Parent-specific entries keep local wildlife, tags and music.
The snowy summits have a freezing climate on both the server and client, including in a warm range.
"""
import os

from surface_temperate import (MOD, L, T, BIOME, IN_SQUARE, MASTER, MEADOW, OWN_CLIMATE, PLACED, LOW, UPLAND, bands, biome_file, branches,
                               by_air, crown, dense, fringe, fringed, heightmap, ints, patch, simple, sparse, tree, trees, land_id, bush,
                               FLOOR, count, rarity, weighted, zone, zone_file)
from surface_layout import SNOW

SKY = {"taiga": 0x7DA3FF, "grove": 0x81A0FF, "old_growth_spruce_taiga": 0x7DA3FF,
       "old_growth_pine_taiga": 0x7CA3FF, "meadow": 0x7BA4FF, "snowy_slopes": 0x829FFF}
CLIMATE = {"taiga": (0.25, 0.8), "grove": (-0.2, 0.8), "old_growth_spruce_taiga": (0.25, 0.8),
           "old_growth_pine_taiga": (0.3, 0.8), "meadow": (0.5, 0.8), "snowy_slopes": (-0.3, 0.9)}
OLD_MUSIC = "minecraft:music.overworld.old_growth_taiga"
MUSIC = {"taiga": None, "grove": "minecraft:music.overworld.grove", "old_growth_spruce_taiga": OLD_MUSIC,
         "old_growth_pine_taiga": OLD_MUSIC, "meadow": "minecraft:music.overworld.meadow",
         "snowy_slopes": "minecraft:music.overworld.snowy_slopes"}

SLOPE = ["foothills", "montane"]
RIDGE = ["montane"]
FIR = (0x70CA74, 0x51AB5F)
ANCIENT = (0x6FC254, 0x50A245)
PINE = (0x92CF65, 0x68B64D)


def wood(title, parent, weight, heights, colours):
    return (title, parent, {"kind": "part", "weight": weight, "bands": heights}, colours,
            {"water_color": 0x518DE7, "water_fog_color": 0x112A59})


SUBS = {
    "fir_highlands": wood("Fir Highlands", "taiga", 0.40, SLOPE, FIR),
    "snowy_fir_highlands": wood("Snowy Fir Highlands", "grove", 0.40, SLOPE, FIR),
    "ancient_spruce_stands": wood("Ancient Spruce Stands", "old_growth_spruce_taiga", 0.38, UPLAND, ANCIENT),
    "ancient_pine_stands": wood("Ancient Spruce Stands (Pine Taiga)", "old_growth_pine_taiga", 0.38, UPLAND, ANCIENT),
    "windbent_pines": wood("Windbent Pines", "meadow", 0.42, RIDGE, PINE),
    "snowy_windbent_pines": wood("Snowy Windbent Pines", "snowy_slopes", 0.42, RIDGE, PINE),
}

# The rest of the cold and mountain families. Temperature, rain, sky, grass and foliage.
CLIMATES = {
    "snowy_taiga": (-0.5, 0.4, 0x809FFF, 0x83CC75, 0x5AAC59),
    "snowy_plains": (0, 0.5, 0x7FA1FF, 0x94CF71, 0x66B054),
    "ice_spikes": (0, 0.5, 0x7FA1FF, 0x99CF81, 0x6CB55D),
    "cherry_grove": (0.5, 0.8, 0x7BA4FF, 0x8DD864, 0x62B945),
    "frozen_peaks": (-0.7, 0.9, 0x829FFF, 0x91CC77, 0x67AC60),
    "jagged_peaks": (-0.7, 0.9, 0x829FFF, 0x87C96A, 0x6EB354),
    "stony_peaks": (1, 0.3, 0x75ABFF, 0x8ECE61, 0x6AB448),
    "windswept_hills": (0.2, 0.3, 0x7DA3FF, 0x82D15D, 0x5EB248),
    "windswept_gravelly_hills": (0.2, 0.3, 0x7DA3FF, 0x88CE65, 0x67B64E),
    "windswept_forest": (0.2, 0.3, 0x7DA3FF, 0x72C95F, 0x55AA4B),
}
LOOKS = {"taiga": (0x69C860, 0x49A34E), "grove": FIR, "meadow": (0x86DA54, 0x65BD46),
         "old_growth_spruce_taiga": ANCIENT, "old_growth_pine_taiga": (0x79C657, 0x5FA83F), "snowy_slopes": PINE}
for key, (temp, rain, sky, grass, foliage) in CLIMATES.items():
    CLIMATE[key], SKY[key], LOOKS[key] = (temp, rain), sky, (grass, foliage)
    MUSIC[key] = "minecraft:music.overworld." + key if key.endswith("_peaks") or key == "cherry_grove" else None

HIGH = ["foothills", "montane", "alpine"]
ICE = (0xA4D794, 0x78BD7A)
SAGE = (0x9BD56A, 0x6BB052)
ROCK = (0x86CE5A, 0x60B147)


def landscape(title, parent, rule, colours, water=0x508EE6, rock=None):
    if rock:
        # Exclude the parent's host material, then add the new one directly in its rock tag.
        rule = {**rule, "not_tags": [*rule.get("not_tags", []), f"{MOD}:rock/"]}
    return (title, parent, rule, colours, {"water_color": water, "water_fog_color": 0x102B58}, rock)


def hidden(title, parent, spacing, colours, **kw):
    rule = {"kind": "hidden", "spacing": spacing, "size": [150, 268], "not_tags": ["minecraft:has_structure/"]}
    if "tell" in kw:
        rule["tell"] = kw.pop("tell")
    return landscape(title, parent, rule, colours, **kw)


SUBS.update({
    "spruce_bogs": landscape("Spruce Bogs", "taiga", {"kind": "part", "weight": 0.33, "bands": LOW},
                             (0x68C94D, 0x419E41), water=0x356CB4),
    "pale_tundra": wood("Pale Tundra", "snowy_plains", 0.42, UPLAND, SAGE),
    "tundra_edge": landscape("Tundra Edge", "snowy_plains", {"kind": "edge", "width": [24, 56], "bands": UPLAND,
                               "edge_with": ["minecraft:taiga", "minecraft:snowy_taiga", "minecraft:grove", land_id("frostmoor")]}, SAGE),
    "frost_woods": landscape("Frost Woods", "snowy_taiga", {"kind": "tell", "bands": UPLAND,
                              "tell": {"field": "halls", "min": 0.28}}, ICE),
    "tarn_basins": landscape("Tarn Basins", "meadow", {"kind": "part", "weight": 0.36, "bands": HIGH},
                              (0x86D754, 0x62B63D), water=0x377DE6),
    "granite_uplands": landscape("Granite Uplands", "windswept_hills", {"kind": "part", "weight": 0.48},
                                  (0x85D254, 0x61B344), rock="granite"),
    "stone_forest": hidden("Stone Forest", "windswept_forest", 1850, (0x6ACC55, 0x41A047), rock="stone"),
})
for key, parent in [("scree_slopes", "snowy_slopes"), ("frozen_scree", "frozen_peaks"),
                    ("jagged_scree", "jagged_peaks"), ("stony_scree", "stony_peaks")]:
    SUBS[key] = landscape("Scree Slopes", parent, {"kind": "part", "weight": 0.37, "bands": HIGH}, SAGE, rock="andesite")
for key, parent in [("andesite_highlands", "stony_peaks"), ("jagged_highlands", "jagged_peaks")]:
    SUBS[key] = landscape("Andesite Highlands", parent, {"kind": "part", "weight": 0.42}, ROCK, rock="andesite")
for key, parent in [("deepslate_crags", "windswept_forest"), ("gravelly_crags", "windswept_gravelly_hills")]:
    SUBS[key] = landscape("Deepslate Crags", parent, {"kind": "part", "weight": 0.46}, PINE, rock="deepslate")
for key, parent in [("frostglass_fields", "snowy_plains"), ("spiked_frostglass", "ice_spikes")]:
    SUBS[key] = hidden("Frostglass Fields", parent, 2400, ICE, water=0x649BF3, tell={"field": "halls", "min": 0.18})
for key, parent in [("steam_springs", "taiga"), ("snowy_springs", "snowy_slopes"), ("cherry_springs", "cherry_grove"),
                    ("old_pine_springs", "old_growth_pine_taiga"), ("old_spruce_springs", "old_growth_spruce_taiga"),
                    ("winter_springs", "snowy_taiga")]:
    SUBS[key] = hidden("Steam Springs", parent, 2850, FIR, water=0x265FDF)
for key, parent in [("basalt_columns", "windswept_hills"), ("peak_columns", "stony_peaks")]:
    SUBS[key] = hidden("Basalt Columns", parent, 2350, SAGE, rock="basalt")

# A dedicated climate for each parent's summit keeps precipitation, snow cover, cave climate
# and the F3 biome in agreement. The border uses the seeded height bands of the actual terrain.
# (0.46.0: none in a warm climate. A white cap over a savanna was one of the borders Taran sent.)
for key in CLIMATE:
    SUBS["snowcap_" + key] = landscape("Snowbound " + key.replace("_", " ").title(), key,
                                       {"kind": "band", "bands": ["snow"], "warmest": 0.1, "inherit": OWN_CLIMATE}, ICE)

# 0.46.0, between the snow and the green lands where it is too dry for firs: an open moor of heather and pale grass, grey stones
# and low spruce, with small dark tarns, the snow lying on in patches toward the snow line.
SUBS["frostmoor"] = zone("Frost Moor", "taiga", (0x8FCF68, 0x66B352), (0.3, 0.6), {"water_color": 0x477FD8, "water_fog_color": 0x102B58})

SUB_ROCKS = {}
for key, entry in SUBS.items():
    if len(entry) > 5 and isinstance(entry[5], str):
        SUB_ROCKS.setdefault(entry[5], []).append(land_id(key))
NEEDLES = {land_id(name): entry[3][1] for name, entry in SUBS.items()}
NEEDLES.update({"minecraft:" + name: pair[1] for name, pair in LOOKS.items()})

def conifer(*args, **kwargs):
    feature = tree("spruce", *args, **kwargs)
    # A solid blanket of snow supports the foot. Powder snow and thin layers do not.
    feature["config"]["ground"] = f"{MOD}:conifer_soil"
    return feature


TREES = {
    "highland_fir": conifer((22, 30), crown("cone", ints(3, 4), ints(17, 21), 0.18, 1, 6),
                             branches=branches(ints(12, 16), 0.25, ints(2, 3), 0.12, 0.35, False)),
    "young_spruce": conifer((8, 13), crown("cone", ints(2, 3), ints(7, 9), 0.22, 1, 3),
                             branches=branches(ints(4, 6), 0.25, 2, 0.1, 0.2, False)),
    "ancient_spruce": conifer((33, 40), crown("cone", ints(5, 6), ints(19, 25), 0.23, 2, 6), width=2,
                               branches=branches(ints(14, 19), 0.38, ints(4, 5), 0.1, 0.32, False),
                               roots={"count": ints(4, 6), "length": ints(2, 4), "flare": True}),
    "ridge_pine": conifer((6, 9), crown("swept", ints(2, 3), 2, 0.23, 2), lean=(0.38, 0.6), bend=0.8,
                           branches=branches(ints(3, 4), 0.40, ints(3, 4), 0.22, 0.08, False)),
}

TREES["bog_spruce"] = conifer((4, 7), crown("cone", 2, ints(4, 6), 0.23, 1, 2), lean=(0.04, 0.24), bend=0.5,
                              branches=branches(ints(3, 5), 0.3, 2, 0.18, 0.23, False))

# Preserve the same ordering of shared features as the temperate lands. The trees precede all undergrowth.
GROVES = {
    "ancient_spruces": ("ancient_spruce", trees(6, dense(0.30, 0.62, floor=0.08), bands(*UPLAND))),
    "highland_firs": ("highland_fir", trees(10, dense(0.24, 0.56, floor=0.08), bands(*SLOPE))),
    "younger_firs": ("highland_fir", trees(3, dense(0.22, 0.5), bands(*UPLAND))),
    "young_spruces": ("young_spruce", trees(5, fringe(0.15, 0.34, 0.55, 0.77), bands(*UPLAND))),
    "ridge_pines": ("ridge_pine", trees(4, dense(0.43, 0.68, floor=0.05), bands(*RIDGE))),
}
GROVES.update({
    "taiga_firs": ("highland_fir", trees(4, dense(0.26, 0.58, floor=0.08), bands(*UPLAND))),
    "taiga_spruces": ("young_spruce", trees(9, dense(0.12, 0.42, floor=0.08), bands(*UPLAND))),
    "bog_spruces": ("bog_spruce", trees(7, dense(0.27, 0.53, floor=0.1), bands(*UPLAND))),
    "edge_spruces": ("bog_spruce", trees(3, dense(0.36, 0.65), bands(*UPLAND))),
    "cliff_pines": ("ridge_pine", trees(5, dense(0.27, 0.62, floor=0.12), bands(*UPLAND))),
    "solitary_spruce": ("young_spruce", trees("r4", dense(0.32, 0.68, floor=0.14), bands(*UPLAND))),
    # the moor's few trees stand together, and there are more of them where it is wet enough that the firs are near
    "moor_spruces": ("bog_spruce", trees(4, dense(0.6, 0.82), by_air("wet", -0.3, -0.05, 0.15))),
})
# The springs of a cherry grove have cherries beside the pools, as the other springs have spruces (0.45.6). They are vanilla's
# trees, a few to a grove in place of its ten a chunk (cold_pool_strip takes those out), so the pools stay in the open.
GROVES["pool_cherries"] = ("minecraft:cherry_bees_005", trees(2, dense(0.34, 0.62), bands(*UPLAND), {
    "type": "minecraft:block_predicate_filter",
    "predicate": {"type": "minecraft:would_survive", "state": {"Name": "minecraft:cherry_sapling"}}}))
FIRS = ["highland_firs", "young_spruces"]
OLD = ["ancient_spruces", "younger_firs", "young_spruces", "moss_beds", "ferns_many", "leaf_litter"]
TAIGA = ["taiga_firs", "taiga_spruces", "edge_spruces", "stone_boulders"]
FLOWERS = ["meadow_grass", "meadow_flowers", "stray_flowers", "clover"]
LANDS = {}
REGIONS = {}


def land(names, ground, features):
    for name in names.split():
        assert name not in LANDS, name
        LANDS[name] = list(features)
        REGIONS.setdefault(ground, []).append(land_id(name))


# Leave the parent's berries, mushrooms, sparse vanilla flowers, cherry trees and ice spikes in place. WWOO's own files for
# these two lands have its trees and spikes instead of vanilla's, and cold_strip takes WWOO's out, so vanilla's are named
# here too (0.45.1); a land that still has them does not get them twice.
VANILLA = {"cherry_grove": ("vegetal_decoration", ["minecraft:flower_cherry", "minecraft:trees_cherry"]),
           "ice_spikes": ("surface_structures", ["minecraft:ice_spike", "minecraft:ice_patch"])}
land("minecraft:taiga", "wood", TAIGA + ["ferns_many", "leaf_litter", "grass_few"])
land("minecraft:snowy_taiga minecraft:grove", "wood", TAIGA)
land("minecraft:old_growth_spruce_taiga minecraft:old_growth_pine_taiga", "wood",
     TAIGA + ["old_giants", "moss_beds", "ferns_many", "leaf_litter"])
land("minecraft:snowy_plains", "wood", ["solitary_spruce", "lichen_rocks"])
land("minecraft:ice_spikes", "wood", VANILLA["ice_spikes"][1])
land("minecraft:meadow", "meadow", FLOWERS + ["stone_boulders", "solitary_spruce"])
land("minecraft:cherry_grove", "meadow", VANILLA["cherry_grove"][1] + ["ferns", "white_flowers", "clover"])
land("minecraft:snowy_slopes", "wood", ["edge_spruces", "stone_boulders"])
land("minecraft:frozen_peaks minecraft:jagged_peaks", "wood", ["stone_boulders"])
land("minecraft:stony_peaks", "meadow", ["stone_boulders", "grass_few"])
land("minecraft:windswept_hills minecraft:windswept_gravelly_hills", "wood",
     ["stone_boulders", "edge_spruces", "solitary_spruce", "grass_few", "meadow_flowers_few"])
land("minecraft:windswept_forest", "wood", TAIGA + ["ferns", "grass_few", "leaf_litter"])
land("fir_highlands", "wood", FIRS + ["stone_boulders", "ferns", "grass_few", "leaf_litter"])
land("snowy_fir_highlands", "wood", FIRS + ["stone_boulders"])
land("ancient_spruce_stands ancient_pine_stands", "wood", OLD)
land("windbent_pines", "meadow", ["ridge_pines", "stone_boulders", "grass_few", "meadow_flowers"])
land("snowy_windbent_pines", "wood", ["ridge_pines", "stone_boulders"])
land("spruce_bogs", "bog", ["peat_pools", "bog_spruces", "ferns_many", "leaf_litter", "low_spruce"])
land("pale_tundra", "tundra", ["lichen_rocks", "low_spruce", "heather", "tundra_drifts"])
land("tundra_edge", "tundra", ["edge_spruces", "lichen_rocks", "low_spruce", "tundra_drifts"])
land("frostmoor", "tundra", ["moor_tarns", "lichen_rocks", "stone_boulders", "moor_spruces", "solitary_spruce", "low_spruce", "moor_heather", "moor_cottongrass", "grass_few"])
land("frost_woods", "wood", TAIGA + ["wood_frost"])
land("tarn_basins", "meadow", ["high_tarns", "stone_boulders", "terrace_flowers"] + FLOWERS)
land("scree_slopes stony_scree frozen_scree jagged_scree", "scree", ["stone_boulders", "grass_few", "tundra_drifts"])
land("granite_uplands", "granite", ["upland_tors", "small_granite_boulders", "grass_few", "meadow_flowers_few"])
land("andesite_highlands jagged_highlands", "andesite", ["stone_ridges", "grass_few", "heath_flowers", "tundra_drifts"])
land("deepslate_crags gravelly_crags", "deepslate", ["dark_crags", "cliff_pines", "ferns", "grass_few"])
land("frostglass_fields spiked_frostglass", "wood", ["glacial_pools"])
land("steam_springs winter_springs old_pine_springs old_spruce_springs", "wood", ["hot_pools", "edge_spruces"])
land("snowy_springs", "wood", ["hot_pools"])
land("cherry_springs", "wood", ["hot_pools", "pool_cherries"])
land("basalt_columns peak_columns", "basalt", ["column_groups", "tundra_drifts"])
land("stone_forest", "forest", ["grey_spires", "taiga_spruces", "ferns_many", "leaf_litter"])
for key in CLIMATE:
    land("snowcap_" + key, "snow", ["tundra_drifts"])
GROVES["old_giants"] = ("ancient_spruce", trees("r2", dense(0.4, 0.67), bands(*UPLAND)))

REPLACED = ["trees_taiga", "trees_grove", "trees_old_growth_spruce_taiga", "trees_old_growth_pine_taiga",
            "trees_meadow", "trees_snowy", "trees_windswept_hills", "trees_windswept_forest", "trees_windswept_gravelly_hills",
            "patch_large_fern", "patch_grass_taiga", "patch_grass_taiga_2", "patch_dead_bush", "patch_grass_plain",
            "patch_tall_grass_2", "flower_meadow", "patch_grass_meadow", "patch_grass_normal", "patch_tall_grass",
            # vanilla's dandelions and single tufts, which WWOO's files leave out: they came back where it is not installed
            "flower_default", "patch_grass_badlands"]
LOCAL, PLANTS, TOP = "local_modifications", "vegetal_decoration", "top_layer_modification"
EXTRA = {}


def feature(name, step, kind, config, placement):
    EXTRA[name] = (step, {"type": f"{MOD}:{kind}", "config": config}, placement)


def low(n, groves):
    """n patches of low plants a chunk, in the drifts given."""
    return [count(n), IN_SQUARE, *groves, heightmap("MOTION_BLOCKING_NO_LEAVES"), BIOME]


def terrain(names):
    return [{"land": key, "biomes": bs} for key, bs in REGIONS.items() if key in names]


feature("cold_ground", LOCAL, "cold_ground", {"regions": terrain(REGIONS)}, [])
# (0.46.0) The moor's ground is the tundra's, but no snow drifts over it: its regions leave it out, or its columns in a chunk beside
# the tundra would get drifts and the rest of it none.
feature("tundra_drifts", TOP, "cold_ground", {"regions": [{**r, "biomes": [b for b in r["biomes"] if b != land_id("frostmoor")]}
                                                          for r in terrain(["tundra", "scree", "andesite", "basalt", "snow"])], "snow": True}, [])
feature("wood_frost", TOP, "leaf_frost", {"biomes": land_id("frost_woods"), "on": "#minecraft:leaves",
                                         "threshold": -2.0, "full_canopy": True}, [])
for key, kind, tries in [("high_tarns", "tarn", 2), ("peat_pools", "bog", 2), ("hot_pools", "spring", 2), ("glacial_pools", "ice", 2)]:
    feature(key, LOCAL, "mountain_pool", {"kind": kind}, [count(tries), *FLOOR])
for key, kind, head in [("grey_spires", "forest", count(1)), ("column_groups", "basalt", count(2)),
                        ("upland_tors", "tor", rarity(3)), ("stone_ridges", "ridge", rarity(3)),
                        ("dark_crags", "crag", rarity(2)), ("lichen_rocks", "lichen", count(1))]:
    feature(key, LOCAL, "mountain_rock", {"kind": kind}, [head, *FLOOR])
feature("moor_tarns", LOCAL, "mountain_pool", {"kind": "tarn"}, [rarity(3), *FLOOR])
# Snow in patches before the snow line, more of them the nearer it is, and all of the ground at the line itself: the lands under
# snow begin at SNOW on the layout's chart, whether the way there leads north or up a mountain.
SNOW_WAY = 0.055
feature("snow_line", TOP, "land_blend", {"blends": [{"measure": "cold", "from": SNOW + SNOW_WAY, "to": SNOW, "size": 15, "lay": "snow"}]}, [])
UNDER_SNOW = ["snowy_taiga", "snowy_plains", "ice_spikes", "grove", "snowy_slopes", "frozen_peaks", "jagged_peaks"]
for _name, _features in LANDS.items():
    _entry = SUBS.get(_name)
    if (_entry[1] if _entry else _name[len("minecraft:"):]) not in UNDER_SNOW and not _name.startswith("snowcap_"):
        _features.append("snow_line")
fringed(LANDS, SUBS)
EXTRA["low_spruce"] = (PLANTS, bush("spruce", radius=1), trees(4, dense(0.43, 0.64, floor=0.04), bands(*UPLAND)))
# The moor's heather (0.46.0) lies in wide swathes that colour the ground where its spruces are not, and white cottongrass stands
# in small groups. The Pale Heath's heather, three small patches a chunk, left the moor a green field with white flowers.
SWATHE = weighted(*((("minecraft:pink_petals", {"facing": f, "flower_amount": n}), n - 1) for f in ("north", "east", "south", "west") for n in (2, 3, 4)))
EXTRA["moor_heather"] = (PLANTS, patch(SWATHE, tries=96, xz=6, y=2, survive="minecraft:pink_petals"), low(7, sparse(0.4, 0.62, floor=0.02)))
EXTRA["moor_cottongrass"] = (PLANTS, patch(simple(f"{MOD}:cottongrass"), tries=32, xz=4, y=2, survive="minecraft:pink_petals"),
                             low(3, dense(0.6, 0.78, MEADOW)))


def write_all(res_dir, write, tag):
    data = os.path.join(res_dir, "data", MOD)
    tag(MOD, "blocks", "conifer_soil", ["#minecraft:dirt", "minecraft:snow_block"])
    assert set(LANDS) == set(SUBS) | {"minecraft:" + key for key in LOOKS}
    assert not EXTRA.keys() & GROVES.keys() and not (EXTRA.keys() | GROVES.keys()) & PLACED.keys()
    kept = {key: step for step, keys in VANILLA.values() for key in keys}
    order = [*kept, *GROVES, *EXTRA, *MASTER]
    steps = {**{key: value[0] for key, value in PLACED.items()}, **kept}
    for key, (kind, placement) in GROVES.items():
        assert kind in TREES or kind.startswith("minecraft:")
        steps[key] = PLANTS
        write(os.path.join(data, "worldgen", "placed_feature", "land", key + ".json"),
              {"feature": T(kind) if kind in TREES else kind, "placement": placement})
    for key, (step, configured, placement) in EXTRA.items():
        steps[key] = step
        write(os.path.join(data, "worldgen", "configured_feature", "land", key + ".json"), configured)
        write(os.path.join(data, "worldgen", "placed_feature", "land", key + ".json"),
              {"feature": L(key), "placement": placement})
    names, lands = {}, []
    for name, entry in SUBS.items():
        contents = zone_file(name, entry, SKY, MUSIC) if entry[2]["kind"] == "zone" else biome_file(name, entry, SKY, CLIMATE, MUSIC)
        if name.startswith("snowcap_"):
            contents.update(temperature=-0.7, downfall=0.9)
        write(os.path.join(data, "worldgen", "biome", name + ".json"), contents)
        names[f"biome.{MOD}.{name}"] = entry[0]
    for name, features in LANDS.items():
        assert len(features) == len(set(features)), f"{name} lists a feature twice"
        by_step = {}
        for key in sorted(["cold_ground", *features], key=order.index):
            by_step.setdefault(steps[key], []).append(key if key in kept else L(key))
        lands.append({"biomes": land_id(name), "features": by_step})
    mods = os.path.join(data, "forge", "biome_modifier")
    write(os.path.join(mods, "cold_strip.json"), {"type": f"{MOD}:strip_features", "biomes": [land["biomes"] for land in lands],
                                                 "namespaces": ["wythers"], "features": ["minecraft:" + f for f in REPLACED]})
    # Keep the native ice spires and flowering cherries outside the hidden pools and the snow line.
    write(os.path.join(mods, "cold_pool_strip.json"), {"type": f"{MOD}:strip_features",
                                                      "biomes": [land_id("spiked_frostglass"), land_id("cherry_springs"),
                                                                 land_id("snowcap_cherry_grove"), land_id("snowcap_ice_spikes")],
                                                      "features": ["minecraft:ice_spike", "minecraft:ice_patch", "minecraft:trees_cherry"]})
    # No snow by height alone in the cool lands (0.46.0): the layout's line is the only one. The game lays it from 120 blocks up on
    # every windswept hill, from 160 in every taiga, beside a meadow or a cherry grove as high with none.
    cool = ["taiga", "old_growth_spruce_taiga", "windswept_hills", "windswept_gravelly_hills", "windswept_forest"]
    write(os.path.join(mods, "cool_heights.json"), {
        "type": f"{MOD}:land_climate", "temperature": 0.3,
        "biomes": ["minecraft:" + k for k in cool] + [land_id(k) for k, e in SUBS.items() if e[1] in cool and e[2]["kind"] != "zone"
                                                      and not k.startswith("snowcap_")]})
    for key, (grass, foliage) in LOOKS.items():
        write(os.path.join(mods, "cold_looks_" + key + ".json"),
              {"type": f"{MOD}:biome_looks", "biomes": "minecraft:" + key, "grass_color": grass,
               "foliage_color": foliage, "sky_color": SKY[key], "fog_color": 0xC0D8FF, "water_color": 0x518DE7,
               "water_fog_color": 0x112A59, "vanilla_sounds": True})
    return names, lands
