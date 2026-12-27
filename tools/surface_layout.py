"""Which land lies where (0.46.0): the chart that lays the surface's biomes out so that each suits the ones beside it.
Called from surface.py; read by world.surface.LandLayout, which says what the measures are.

Taran, 27 Dec 2026: "Can you lay out biomes so that they look good with the ones next to them? Add more biomes or change
existing ones if needed." Two screenshots showed the worst of it: jungle, a cherry grove, an olive savanna and snowy firs
within a few hundred blocks of each other, and red badlands against grey sea cliffs, a wedge of yellow sand and a river full of
reeds. Measured on 655 square kilometres of Tectonic's land before anything was changed: the climate's temperature already
changes slowly there, its humidity fast, so jungle and savanna lay about 200 blocks apart; the snow beside savannas came from
the game's own table, which puts snow on every mountain of a temperate climate; and its coasts and rivers ignore the climate.

The chart is the list of rules below, read from the top, the first that fits wins. A rule names the kinds of place it holds
for (LandLayout.Place: the game's table without its climates) and spans of four measures, each written (from, to):
  warm   the climate's temperature
  cold   the same less the ground's height: the way up a mountain is the way north
  rain   the climate's humidity
  wet    the same less a drying toward the desert
So the lands lie in belts and each touches only the next: snow, firs or moor, green, prairie, savanna, thorn scrub, sand
or red rock; and in a warm climate from dry to wet savanna, prairie, forest, sparse jungle, jungle. The numbers were
tuned on dumps of five windows of 16 by 16 kilometres (/depths land dump) until each belt was wide enough to be a place.

check() walks the whole chart and fails when two lands that do not suit each other can meet (SUITS).
python3 tools/surface_layout.py runs that check alone.
"""
import bisect
import os

MOD = "esoterra_depths"
END = 9.0          # beyond any measure: an open end of a span

# ----------------------------------------------------------------------------------------------- the measures
CLIMB = {"from": 22, "per_block": 0.0035, "ease_from": 0.12, "ease": 6.0}
DRYING = {"from": 0.33, "to": 0.55, "most": 0.8, "fade": 0.6}
RAGGED = {"size": 72, "warm": 0.012, "wet": 0.025}

# where the belts begin, on "cold" (from the moor to the savanna) and on "warm" (the scrub and the arid lands)
FIRS, SNOW, COLD, COOL = -0.54, -0.45, -0.32, -0.18     # open snow | firs under snow | firs and moor | cool green | mild
PRAIRIE, HOT, SCRUB, ARID = 0.14, 0.24, 0.49, 0.555     # prairie | savanna and jungle | thorn scrub | sand and red rock
INNER = SCRUB + 0.02                                    # where the shores turn red: behind them the savanna is out of sight
RED = -0.02                                             # on "rain": pale sand under it, red rock and red sand over it

# ----------------------------------------------------------------------------------------------- the places
LOW = ["lowland", "windy", "mesa", "foot"]              # the open land
HIGH = ["plateau", "slope"]
LAND = [*LOW, *HIGH, "flats", "crags", "peak"]          # everything but the water and its shores
# every kind of place and how high over the sea its ground lies in Tectonic's land (the five dumps, all but a thousandth of it)
PLACES = {"mushrooms": (0, 10), "deep_sea": (0, 0), "sea": (0, 10), "cliffs": (0, 55), "beach": (0, 20), "river": (0, 25),
          "flats": (0, 30), "river_flats": (0, 10), "lowland": (0, 80), "windy": (0, 65), "mesa": (0, 105), "foot": (0, 110),
          "slope": (20, 165), "plateau": (0, 125), "crags": (0, 80), "peak": (40, 230)}

RULES = []


def rule(places, land, warm=None, cold=None, wet=None, rain=None, side=None):
    r = {"places": places, "land": land if ":" in land else ("minecraft:" if land in VANILLA else MOD + ":") + land}
    for key, span in (("warm", warm), ("cold", cold), ("wet", wet), ("rain", rain)):
        if span is not None:
            assert span[0] < span[1], (land, key, span)
            r[key] = [float(span[0]), float(span[1])]
    if side:
        r["side"] = side
    RULES.append(r)


def under(v):
    return (-END, v)


def over(v):
    return (v, END)


# every biome of the game's own table on the surface: what the chart takes the place of
VANILLA = """badlands bamboo_jungle beach birch_forest cherry_grove cold_ocean dark_forest deep_cold_ocean deep_frozen_ocean
    deep_lukewarm_ocean deep_ocean desert eroded_badlands flower_forest forest frozen_ocean frozen_peaks frozen_river grove
    ice_spikes jagged_peaks jungle lukewarm_ocean mangrove_swamp meadow mushroom_fields ocean old_growth_birch_forest
    old_growth_pine_taiga old_growth_spruce_taiga plains river savanna savanna_plateau snowy_beach snowy_plains snowy_slopes
    snowy_taiga sparse_jungle stony_peaks stony_shore sunflower_plains swamp taiga warm_ocean windswept_forest
    windswept_gravelly_hills windswept_hills windswept_savanna wooded_badlands""".split()

# ----------------------------------------------------------------------------------------------- the chart
# ---- the sea, as the game has it but for the snow line, which is the land's
rule(["mushrooms"], "mushroom_fields")
for _places, _names in ((["deep_sea"], ("deep_frozen_ocean", "deep_cold_ocean", "deep_ocean", "deep_lukewarm_ocean", "warm_ocean")),
                        (["sea"], ("frozen_ocean", "cold_ocean", "ocean", "lukewarm_ocean", "warm_ocean"))):
    for _name, _span in zip(_names, (under(SNOW), (SNOW, COOL), (COOL, 0.2), (0.2, ARID), over(ARID))):
        rule(_places, _name, warm=_span)

# ---- the shores: each of the land behind it
rule(["cliffs"], "snow_cliffs", warm=under(SNOW))
rule(["cliffs"], "red_cliffs", warm=over(INNER), rain=over(RED))
rule(["cliffs"], "sun_cliffs", warm=over(SCRUB))
rule(["cliffs"], "fern_cliffs", cold=over(HOT), wet=over(0.06))
rule(["cliffs"], "sun_cliffs", cold=over(HOT), wet=under(-0.10))
rule(["cliffs"], "stony_shore")
rule(["beach"], "snowy_beach", warm=under(SNOW))
rule(["beach"], "badlands", warm=over(ARID), rain=over(RED))
rule(["beach"], "desert", warm=over(ARID))
rule(["beach"], "beach")

# ---- the rivers
rule(["river", "river_flats"], "frozen_river", warm=under(SNOW))
rule(["river"], "red_river", warm=over(INNER), rain=over(RED))
rule(["river"], "sand_river", warm=over(SCRUB))
rule(["river"], "jungle_river", warm=over(HOT), wet=over(0.06))
rule(["river"], "savanna_river", warm=over(0.2), wet=under(-0.05))
rule(["river"], "river")
LAND.append("river_flats")   # a swamp's rivers are swamp

# ---- snow: firs under it along its edge, open snow within and above
rule(["peak"], "jagged_peaks", cold=under(SNOW), side="low")
rule(["peak"], "frozen_peaks", cold=under(SNOW))
rule(["slope", "crags", "plateau"], "grove", cold=(FIRS, SNOW))
rule(["slope", "crags"], "grove", cold=(-0.62, SNOW), wet=over(0.1))
rule(["slope", "crags"], "snowy_slopes", cold=under(SNOW))
rule(["lowland", "plateau"], "ice_spikes", cold=under(FIRS), wet=under(-0.3), side="high")
rule(LAND, "snowy_taiga", cold=(FIRS, SNOW), wet=over(-0.05))
rule(LAND, "snowy_taiga", cold=under(SNOW), wet=over(0.1))
rule(LAND, "snowy_plains", cold=under(SNOW))

# ---- sand and red rock, whatever the height; the scrub and the wooded badlands round them
rule(["peak", *HIGH, "crags", "mesa"], "eroded_badlands", warm=over(ARID), rain=(RED, 0.10), side="high")
rule(LAND, "badlands", warm=over(ARID), rain=(RED, 0.22))
rule(LAND, "wooded_badlands", warm=over(SCRUB), rain=over(RED))
rule(["peak", *HIGH, "crags"], "rocky_desert", warm=over(ARID))
rule(LAND, "desert", warm=over(ARID))
rule(LAND, "thorn_scrub", warm=over(SCRUB))

# ---- bare heights over everything else
rule(["peak"], "stony_peaks")

# ---- the cold belt: moor where it is dry, dark firs where it is wet
rule(["crags"], "windswept_gravelly_hills", cold=under(COOL), wet=under(-0.1))
rule(["crags"], "windswept_hills", cold=under(COOL), wet=under(0.1))
rule(["crags"], "windswept_forest", cold=under(COOL))
rule(LAND, "frostmoor", cold=under(COLD), wet=under(-0.05))
rule(LAND, "old_growth_pine_taiga", cold=under(COOL), wet=over(0.27), side="high")
rule(LAND, "old_growth_spruce_taiga", cold=under(COOL), wet=over(0.27))
rule(LAND, "taiga", cold=under(COLD))

# ---- the cool green lands
rule(["flats", "river_flats"], "swamp", cold=under(0.2))
rule(HIGH, "meadow", cold=under(COOL), wet=under(0.08))
rule(LAND, "taiga", cold=under(COOL), wet=over(0.12))
rule(LOW, "plains", cold=under(COOL), wet=under(-0.1))
rule(LAND, "forest", cold=under(COOL))

# ---- the mild lands
rule(["crags"], "windswept_hills", cold=under(0.2), wet=under(0.1))
rule(["crags"], "windswept_forest", cold=under(0.2))
rule(HIGH, "cherry_grove", cold=(-0.12, 0.12), wet=(-0.34, 0.02))
rule(HIGH, "meadow", cold=under(PRAIRIE), wet=under(0.08))
rule(LOW, "sunflower_plains", cold=(0.05, PRAIRIE), wet=under(-0.2), side="high")
rule(LAND, "plains", cold=under(PRAIRIE), wet=under(-0.08))
rule(LOW, "flower_forest", cold=(-0.10, 0.08), wet=(-0.08, 0.02), side="high")
rule(LAND, "old_growth_birch_forest", cold=under(0.10), wet=(0.1, 0.27), side="high")
rule(LAND, "birch_forest", cold=under(0.10), wet=(0.1, 0.27))
rule(LAND, "dark_forest", cold=under(0.13), wet=over(0.27))
rule(LAND, "prairie", cold=(PRAIRIE, HOT), wet=under(-0.05))
rule(LAND, "forest", cold=under(0.2))

# ---- the hot lands, from dry to wet
rule(["flats", "river_flats"], "mangrove_swamp", wet=over(0.05))
rule(["crags", "windy"], "windswept_savanna", cold=over(HOT), wet=under(-0.16), side="high")
rule(HIGH, "savanna_plateau", cold=over(HOT), wet=under(-0.16))
rule(LAND, "savanna", cold=over(HOT), wet=under(-0.16))
rule(LAND, "prairie", wet=under(-0.05))
rule(LAND, "forest", wet=under(0.06))
rule(LAND, "sparse_jungle", cold=under(HOT))
rule(LAND, "sparse_jungle", wet=under(0.17))
rule(LAND, "bamboo_jungle", wet=over(0.26), side="high")
rule(LAND, "jungle")

LAYOUT = {"covers": ["minecraft:" + b for b in VANILLA], "climb": CLIMB, "drying": DRYING, "ragged": RAGGED, "rules": RULES}

# ----------------------------------------------------------------------------------------------- what suits what
# Every land by its look. A land's own look always suits it; SUITS names each other pair of looks that may lie side by side.
LOOKS = {
    "snow": "snowy_plains ice_spikes snowy_taiga grove snowy_slopes jagged_peaks frozen_peaks snow_cliffs snowy_beach frozen_river",
    "firs": "taiga old_growth_pine_taiga old_growth_spruce_taiga",
    "moor": "frostmoor",
    "rock": "stony_peaks windswept_hills windswept_gravelly_hills windswept_forest",
    "green": "plains sunflower_plains forest flower_forest birch_forest old_growth_birch_forest dark_forest meadow swamp",
    "cherry": "cherry_grove",
    "prairie": "prairie savanna_river",
    "dry": "savanna savanna_plateau windswept_savanna",
    "scrub": "thorn_scrub",
    "oaks": "wooded_badlands",
    "sand": "desert rocky_desert sun_cliffs sand_river",
    "red": "badlands eroded_badlands red_cliffs red_river",
    "light": "sparse_jungle",
    "jungle": "jungle bamboo_jungle mangrove_swamp fern_cliffs jungle_river",
    "shore": "stony_shore beach river",
}
SUITS = {
    "snow": "firs moor rock shore",
    "firs": "moor rock green shore",
    "moor": "rock green shore",
    "rock": "green cherry prairie dry light jungle scrub sand oaks shore",
    "green": "cherry prairie dry light jungle shore",
    "cherry": "prairie shore",
    "prairie": "dry light jungle scrub oaks sand shore",
    "dry": "scrub oaks light sand shore",
    "scrub": "oaks sand red shore",
    "oaks": "sand red shore",
    "sand": "red shore",
    "red": "shore",
    "light": "jungle shore",
    "jungle": "shore",
}
# the sea, and the mushroom fields, which lie alone in it
SEAS = {"minecraft:" + b for b in VANILLA if b.endswith("ocean")} | {"minecraft:mushroom_fields"}


def smooth(a, b, x):
    t = min(1.0, max(0.0, (x - a) / (b - a)))
    return t * t * (3 - 2 * t)


def air_of(warm, rain, level):
    """The four measures for a climate and a height over the sea, as LandLayout.Chart.air reads them, without the raggedness."""
    cold = warm - max(0.0, level - CLIMB["from"]) * CLIMB["per_block"] / (1 + CLIMB["ease"] * max(0.0, warm - CLIMB["ease_from"]))
    dry = smooth(DRYING["from"], DRYING["to"], warm)
    return {"warm": warm, "cold": cold, "wet": rain * (1 - DRYING["fade"] * dry) - DRYING["most"] * dry, "rain": rain}


def land_at(place, side, air):
    for r in RULES:
        if place in r["places"] and r.get("side", side) == side and all(r[k][0] <= v < r[k][1] for k, v in air.items() if k in r):
            return r["land"]
    raise AssertionError(f"no land for {place} at {air}")


def neighbours():
    """
    Every two lands that can lie side by side, each with a climate where they do. The climate and the height change little by
    little over the ground, so two lands can meet only where both lie on the chart at the same air, in two kinds of place, or on
    either side of a line between two rules: every such point of the chart is looked at, as though any two kinds of place that
    reach that height could lie side by side.
    """
    cuts = {k: sorted({v for r in RULES if k in r for v in r[k]}) for k in ("warm", "cold", "wet", "rain")}
    lands = {}      # which side of every cut the air lies on -> the lands there

    def at(warm, rain, level):
        air = air_of(warm, rain, level)
        here = tuple(p for p, (low, high) in PLACES.items() if low <= level <= high)
        key = (here, *(bisect.bisect_right(cuts[k], air[k]) for k in ("warm", "cold", "wet", "rain")))
        if key not in lands:
            lands[key] = frozenset(land_at(p, s, air) for p in here for s in ("low", "high"))
        return key

    levels = range(0, 231, 10)
    # finer where the land dries and one step of warmth crosses the most lines
    warms = [w / 100 - 0.0037 for w in range(-90, 30)] + [w / 200 - 0.0037 for w in range(60, 120)] + [w / 100 - 0.0037 for w in range(60, 91)]
    rains = [r / 100 + 0.0041 for r in range(-90, 91, 3)]
    pairs, seen = {}, set()
    grid = {(i, j, k): at(w, r, h) for i, w in enumerate(warms) for j, r in enumerate(rains) for k, h in enumerate(levels)}
    for (i, j, k), a in grid.items():
        for n in ((i, j, k), (i + 1, j, k), (i, j + 1, k), (i, j, k + 1)):
            b = grid.get(n)
            if b is None or (a, b) in seen:
                continue
            seen.add((a, b))
            for x in lands[a]:
                for y in lands[b]:
                    if x != y:
                        pairs.setdefault((min(x, y), max(x, y)), (round(warms[i], 2), round(rains[j], 2), levels[k]))
    return pairs


def check():
    """Every biome of the game's table has a place in the chart, and no two lands that do not suit each other can meet."""
    named = {r["land"] for r in RULES}
    missing = {"minecraft:" + b for b in VANILLA} - named
    assert not missing, f"the chart places no {sorted(missing)}"
    look = {("minecraft:" if n in VANILLA else MOD + ":") + n: k for k, names in LOOKS.items() for n in names.split()}
    assert set(look) == named - SEAS, sorted(set(look) ^ (named - SEAS))
    bad = []
    for (a, b), where in sorted(neighbours().items()):
        if a in SEAS or b in SEAS:
            continue
        x, y = look[a], look[b]
        if x != y and y not in SUITS.get(x, "").split() and x not in SUITS.get(y, "").split():
            bad.append(f"{a} ({x}) by {b} ({y}) at warm {where[0]}, rain {where[1]}, {where[2]} blocks up")
    assert not bad, "lands that do not suit each other can meet:\n  " + "\n  ".join(bad)


def write_all(res_dir, write):
    check()
    write(os.path.join(res_dir, "data", MOD, MOD, "land_layout", "overworld.json"), LAYOUT)


if __name__ == "__main__":
    check()
    print(len(RULES), "rules;", len({r["land"] for r in RULES}), "lands;", len(neighbours()), "pairs can meet, all of them suit each other")
