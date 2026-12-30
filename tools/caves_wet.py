"""The caves close under the wet lands (0.49.3, world.terrain.WetCaves): the Foxfire Hollows under the swamps and the
Riverworn Caves along the rivers. Their pools and the rock they show are laid by the wet_cave_rock feature, what grows,
hangs and runs in them by wet_cave_growth, both from WetCaves' noise, once a chunk. Called from worldgen.build_features,
last of all, so that every older feature keeps its place in the order."""
import worldgen as w

BOG, RIVER = "foxfire_hollows", "riverworn_caves"
WALLS, PLANTS = "underground_decoration", "vegetal_decoration"


def build_features():
    # the rock once the ores are in it (they stay where they show), what grows on it a step later
    w.feature("wet_caves/rock", WALLS, [BOG, RIVER], {"type": f"{w.MOD}:wet_cave_rock", "config": {}}, [])
    w.feature("wet_caves/growth", PLANTS, [BOG, RIVER], {"type": f"{w.MOD}:wet_cave_growth", "config": {}}, [])
