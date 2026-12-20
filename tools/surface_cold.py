"""Cold lands and mountains, Phase 3. The first three woods each straddle two parent biomes.

Give each parent its own registry entry. A grove's firs keep its snow, tags, music and spawns, and the
same trees on a taiga slope keep the taiga's. Leave the parent biomes alone until their own pass.
"""
import os

from surface_temperate import (MOD, L, T, MASTER, PLACED, UPLAND, bands, biome_file, branches, crown, dense,
                               fringe, ints, tree, trees)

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
FIR = (0x87B797, 0x609978)
ANCIENT = (0x71A768, 0x548E5A)
PINE = (0xA2BF91, 0x78A36D)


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
NEEDLES = {f"{MOD}:{name}": entry[3][1] for name, entry in SUBS.items()}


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

# Preserve the same ordering of shared features as the temperate lands. The trees precede all undergrowth.
GROVES = {
    "ancient_spruces": ("ancient_spruce", trees(6, dense(0.30, 0.62, floor=0.08), bands(*UPLAND))),
    "highland_firs": ("highland_fir", trees(10, dense(0.24, 0.56, floor=0.08), bands(*SLOPE))),
    "younger_firs": ("highland_fir", trees(3, dense(0.22, 0.5), bands(*UPLAND))),
    "young_spruces": ("young_spruce", trees(5, fringe(0.15, 0.34, 0.55, 0.77), bands(*UPLAND))),
    "ridge_pines": ("ridge_pine", trees(4, dense(0.43, 0.68, floor=0.05), bands(*RIDGE))),
}
FIRS = ["highland_firs", "young_spruces"]
OLD = ["ancient_spruces", "younger_firs", "young_spruces", "moss_beds", "ferns_many", "leaf_litter"]
LANDS = {
    "fir_highlands": FIRS + ["stone_boulders", "ferns", "grass_few", "leaf_litter"],
    "snowy_fir_highlands": FIRS + ["stone_boulders"],
    "ancient_spruce_stands": OLD,
    "ancient_pine_stands": OLD,
    "windbent_pines": ["ridge_pines", "stone_boulders", "grass_few"],
    "snowy_windbent_pines": ["ridge_pines", "stone_boulders"],
}
REPLACED = ["trees_taiga", "trees_grove", "trees_old_growth_spruce_taiga", "trees_old_growth_pine_taiga",
            "trees_meadow", "patch_large_fern", "patch_grass_taiga", "patch_grass_taiga_2", "patch_dead_bush",
            "patch_grass_plain", "patch_tall_grass_2"]


def write_all(res_dir, write, tag):
    data = os.path.join(res_dir, "data", MOD)
    tag(MOD, "blocks", "conifer_soil", ["#minecraft:dirt", "minecraft:snow_block"])
    assert SUBS.keys() == LANDS.keys()
    assert not GROVES.keys() & PLACED.keys()
    for key, (kind, placement) in GROVES.items():
        assert kind in TREES
        write(os.path.join(data, "worldgen", "placed_feature", "land", key + ".json"),
              {"feature": T(kind), "placement": placement})
    names, lands = {}, []
    order = [*GROVES, *MASTER]
    for name, entry in SUBS.items():
        assert len(LANDS[name]) == len(set(LANDS[name])), f"{name} lists a feature twice"
        write(os.path.join(data, "worldgen", "biome", name + ".json"), biome_file(name, entry, SKY, CLIMATE, MUSIC))
        names[f"biome.{MOD}.{name}"] = entry[0]
        steps = {}
        for key in sorted(LANDS[name], key=order.index):
            step = "vegetal_decoration" if key in GROVES else PLACED[key][0]
            steps.setdefault(step, []).append(L(key))
        lands.append({"biomes": f"{MOD}:{name}", "features": steps})
    mods = os.path.join(data, "forge", "biome_modifier")
    write(os.path.join(mods, "cold_strip.json"), {"type": f"{MOD}:strip_features", "biomes": [land["biomes"] for land in lands],
                                                 "namespaces": ["wythers"], "features": ["minecraft:" + f for f in REPLACED]})
    write(os.path.join(mods, "cold_lands.json"), {"type": f"{MOD}:land_features", "lands": lands})
    return names
