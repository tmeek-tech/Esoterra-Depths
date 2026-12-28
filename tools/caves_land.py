"""The caves that take the look of the land they lie in (0.46.3, world.terrain.LandCaves): the Painted Caves under the dry
lands, whose rock lies in layers of colour (PaintedRock), and the Glowworm Caverns, the wide dark halls and lakes at the
bottom of the Upper Caves. The rock, the sand and the gravel come from the palette (Palette.painted, glowworms); what
grows and shines on them is here. Called from worldgen.build_features, last of all, so that every older feature keeps its
place in the order."""
import worldgen as w

PAINTED, GLOW = "painted_caves", "glowworm_caverns"
LOCAL, WALLS, PLANTS = "local_modifications", "underground_decoration", "vegetal_decoration"
MOD, simple, state, uniform = w.MOD, w.simple, w.state, w.uniform

# The oases' plants, as they grow by water (0.46.3's shores): grass mostly, a palm here and there, a lily now and then.
SHORE = [("oasis_grass", 12), ("fan_palm", 3), ("dune_lily", 2)]
SELENITE = [f"{MOD}:{k}" for k in ("selenite_cluster", "large_selenite_bud", "medium_selenite_bud", "small_selenite_bud")]


def upper(n): return [w.count(n), w.SQUARE, w.layer("upper")]


def selenite(lo, hi, chance):
    """Crystals over the palest layers of the painted rock round a spot, the biggest in the middle (CrystalPatchFeature)."""
    return {"type": f"{MOD}:crystal_patch", "config": {
        "sizes": SELENITE, "on": f"#{MOD}:selenite_seams", "radius": uniform(lo, hi), "chance": chance}}


def build_features():
    # The painted caves are bare rock and sand but for two things. Selenite, in seams along the palest layers, over the
    # ceilings and walls more than the floors: its soft white light shows the colours round it.
    w.feature("painted_caves/selenite", WALLS, [PAINTED], selenite(3, 5, .85), upper(26) + w.ceiling() + [w.BIOME])
    w.feature("painted_caves/selenite_beds", WALLS, [PAINTED], selenite(2, 4, .7),
              upper(16) + w.floor(through=w.AIR_OR_WATER) + [w.BIOME])
    # And the green along the pools, on sand laid along the shore (OasisShoreFeature), some shores and not others.
    w.feature("painted_caves/shores", PLANTS, [PAINTED],
              {"type": f"{MOD}:oasis_shore", "config": {
                  "plants": {"type": "minecraft:weighted_state_provider", "entries": [
                      {"data": state(f"{MOD}:{k}", **({"half": "lower"} if k == "fan_palm" else {})), "weight": n} for k, n in SHORE]},
                  "thick": .8}}, [])
    w.feature("painted_caves/dead_bushes", PLANTS, [PAINTED],
              w.patch(simple("minecraft:dead_bush"), state("minecraft:dead_bush"), tries=6, xz=5, y=2, on=["minecraft:sand", "minecraft:red_sand"]),
              upper(3) + w.floor() + [w.BIOME])

    # The glowworm caverns keep to stone, water and the lights overhead. The rims go first: nothing else is in their way.
    w.feature("glowworm_caverns/lime_rims", WALLS, [GLOW], {"type": f"{MOD}:lime_rims", "config": {}}, [])
    w.feature("glowworm_caverns/glowworms", PLANTS, [GLOW], {"type": f"{MOD}:glowworms", "config": {}}, [])
