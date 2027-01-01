"""Esoterra: Depths' biomes and their features, as datapack JSON. Called by gen_data.py.

Every biome's look is set here: fog, water and grass colours, ambient particles and sounds, and the features that
dress its caves. Features are listed once, in one master order (FEATURES), and each biome takes the ones it names in
that order, so feature sorting never finds a cycle between biomes.

Refuges hold no plants. Routes have some growth. Hunting grounds are the most overgrown places in their layer. The
Basalt Galleries (since 0.5 the bottom layer) hold no life of any kind: no plant, lichen, vine or creature in any of their
biomes; rock and lava light them.
"""
import json, os

import cave_rims

MOD = "esoterra_depths"

# ----------------------------------------------------------------------------------------------- biome list
UPPER = ["rootvaults", "silver_fern_rift", "ivory_root_cavern",
         # Upper Caves rework: the frozen mouths of the Root Vaults under snowy forests, the plains' sinkholes, the
         # deserts' and badlands' oasis hollows, and the cold plant caves
         "frozen_rootvaults", "sinkhole", "oasis_hollow", "frost_fern_grotto",
         # 0.44.2: the rift and the cavern under jungles (caves_lush.py)
         "lush_fern_rift", "lush_root_cavern",
         # 0.46.3: the caves that take the look of their land (caves_land.py)
         "painted_caves", "glowworm_caverns",
         # 0.49.3: the caves close under the swamps and along the rivers. Since 0.51.3 (Taran: "Riverworn Caves should mostly look
         # like the caves of the climate they're in") a river's caves are its climate's own biomes (DeepBiomeResolver), and the
         # second stays, empty, for the chunks that hold it
         "foxfire_hollows", "riverworn_caves"]
# The entrances' biomes, whose features aim at their chambers (layer_range's grottos focus).
ENTRANCE_BIOMES = {"rootvaults", "frozen_rootvaults", "sinkhole", "oasis_hollow"}
# The Foxfire Hollows, Root Vaults under a swamp (0.51.3), take part in some of the Root Vaults' features, which aim as before.
# Since 0.5 the old bottom layer is the Wasteland (its look: basalt columns, ash ferns and cinder blooms) over a band and
# the Basalt Galleries, which are lifeless: the new biomes are appended so the older ones keep their feature order.
DEEP = ["lantern_lake", "ember_gardens", "rust_springs", "deep_blue_rift", "asurine_geodes", "basalt_galleries", "obsidian_tubes",
        "wasteland", "ash_hollows", "caldera", "causeway", "scoria_canyons",
        # Deep Gardens round 2, appended likewise: the vent field's three bands, top to bottom (the older Deep Gardens
        # biomes stay, for worlds that hold them)
        "seep_beds", "chimney_halls", "vent_domes",
        # 0.47.0, appended likewise: the caves of the chemical elements, two in the Blue Reaches, one in the Wasteland's
        # Ash Hollows and three kinds of hall in the Basalt Galleries
        "kunzite_halls", "lepidolite_grotto", "pitchblende_hollows", "chromite_reefs", "nickel_falls", "cobalt_gardens",
        # 0.48.2, appended likewise: the groves of Blacklight Caps in the vent field's upper two bands (GardensGrove). (Its two
        # other kinds of garden, Starlit Seeps and Plume Fields, left again in 0.48.3; the seeps came back in 0.48.6, below.)
        "blacklight_groves",
        # 0.48.6: dark rooms of glowworms over a broad pool of oil, in the lower two (GardensGrove.seep)
        "starlit_seeps"]
# 0.48.6: the Pitchblende Hollows lie in the Ash Hollows (PitchblendeHollow; the Blue Reaches first, then the Deep Gardens)
# The vent field's biomes take no plants: its own pass dresses its rock as it is made (GardensDress; since 0.48.2 the
# Blacklight Caps too). The network's passes that every other deep biome lists (climb_vines, open_way) reach their chunks
# anyway, through band 1's biomes.
VENT_FIELD = ["seep_beds", "chimney_halls", "vent_domes", "blacklight_groves", "starlit_seeps"]
METAL_REEFS = ["chromite_reefs", "nickel_falls", "cobalt_gardens"]
GALLERIES = ["basalt_galleries", "obsidian_tubes", "caldera", "causeway", "scoria_canyons"] + METAL_REEFS
# 0.47.0: the Blue Reaches' two and, since 0.48.6, the Ash Hollows' uranium (ElementDecor dresses them, ElementCavesFeature)
ELEMENT_CAVES = ["kunzite_halls", "lepidolite_grotto", "pitchblende_hollows"]
OURS = UPPER + DEEP
NAMES = {
    "rootvaults": "Root Vaults", "silver_fern_rift": "Silver Fern Rift", "ivory_root_cavern": "Ivory Root Cavern",
    "frozen_rootvaults": "Frozen Root Vaults", "sinkhole": "Sinkhole", "oasis_hollow": "Oasis Hollow", "frost_fern_grotto": "Frost Fern Grotto",
    "lush_fern_rift": "Lush Fern Rift", "lush_root_cavern": "Lush Root Cavern",
    "painted_caves": "Painted Caves", "glowworm_caverns": "Glowworm Caverns",
    "foxfire_hollows": "Foxfire Hollows", "riverworn_caves": "Riverworn Caves",
    "lantern_lake": "Lantern Lake", "ember_gardens": "Ember Gardens", "rust_springs": "Rust Springs",
    "deep_blue_rift": "Deep Blue Rift", "asurine_geodes": "Sapphire Geodes",   # 0.27.2: sapphire (id kept)
    "basalt_galleries": "Basalt Galleries", "obsidian_tubes": "Obsidian Tubes",
    "wasteland": "Wasteland", "ash_hollows": "Ash Hollows",
    "caldera": "Caldera", "causeway": "Causeway", "scoria_canyons": "Basalt Rifts",   # 0.20.4: no scoria (id kept)
    "seep_beds": "Seep Beds", "chimney_halls": "Chimney Halls", "vent_domes": "Vent Domes",
    "kunzite_halls": "Kunzite Halls", "lepidolite_grotto": "Lepidolite Grotto", "pitchblende_hollows": "Pitchblende Hollows",
    "chromite_reefs": "Chromite Reefs", "nickel_falls": "Nickel Falls", "cobalt_gardens": "Cobalt Gardens",
    "blacklight_groves": "Blacklight Groves", "starlit_seeps": "Starlit Seeps",
}
LAYER = {"rootvaults": "upper", "silver_fern_rift": "upper", "ivory_root_cavern": "upper",
         "frozen_rootvaults": "upper", "sinkhole": "upper", "oasis_hollow": "upper", "frost_fern_grotto": "upper",
         "lush_fern_rift": "upper", "lush_root_cavern": "upper", "painted_caves": "upper", "glowworm_caverns": "upper",
         "foxfire_hollows": "upper", "riverworn_caves": "upper",
         "lantern_lake": "deep_gardens", "ember_gardens": "deep_gardens", "rust_springs": "deep_gardens",
         "deep_blue_rift": "blue_reaches", "asurine_geodes": "blue_reaches",
         "basalt_galleries": "basalt_galleries", "obsidian_tubes": "basalt_galleries",
         "wasteland": "wasteland", "ash_hollows": "wasteland",
         "caldera": "basalt_galleries", "causeway": "basalt_galleries", "scoria_canyons": "basalt_galleries",
         "seep_beds": "deep_gardens", "chimney_halls": "deep_gardens", "vent_domes": "deep_gardens",
         "kunzite_halls": "blue_reaches", "lepidolite_grotto": "blue_reaches", "pitchblende_hollows": "wasteland",
         "chromite_reefs": "basalt_galleries", "nickel_falls": "basalt_galleries", "cobalt_gardens": "basalt_galleries",
         "blacklight_groves": "deep_gardens", "starlit_seeps": "deep_gardens"}

GARDENS_FOG = "#27264e"
# Fog is the colour of the distance, water and water fog tint the water, grass and foliage tint ferns and leaves.
#                       fog        water      water fog  grass      foliage
LOOKS = {
    # (0.51.3: their water the Painted Caves' light blue and no longer turquoise, as under rivers they have pools; bluer than it
    # is to look, as their lichen's and berries' warm light turns it toward green)
    "rootvaults":        ("#b4c27c", "#5c9af0", "#164070", "#6fae58", "#5d9c48"),
    "silver_fern_rift":  ("#93ab98", "#3aa9c2", "#0f4a5a", "#7fa86a", "#6f985a"),
    # 0.33.6 (Taran: "make them look pretty"; light blue, never cyan or warm): clear light blue pools over the white
    # beds, a deep blue under water, and a cool pale grey haze in place of the old khaki.
    "ivory_root_cavern": ("#bcc5cc", "#6aaee8", "#1a4f80", "#8fae5a", "#7d9e4a"),
    # 0.44.2: under jungles both stand in damp green air, with the jungle's own greens on their leaves; the water keeps to
    # light blue
    "lush_fern_rift":    ("#7f9f80", "#4a9ad8", "#123f5e", "#55a840", "#479b34"),
    "lush_root_cavern":  ("#b2c4b3", "#66a9e6", "#194d78", "#5aab45", "#4b9d37"),
    # The entrances open to the sky in places: their fog is near the sky's. The cold ones' grass colour is a frosted
    # blue-grey, which tints Immersive Weathering's frosty ferns (0.4.0's snowy-taiga greens looked too lush).
    "frozen_rootvaults": ("#c4d6e8", "#3d57d6", "#0a1440", "#8fb3c4", "#7a9fb3"),
    "sinkhole":          ("#c0d8ef", "#3f76e4", "#0a2a52", "#91bd59", "#77ab2f"),
    # 0.46.3: the oasis pools' water a clear light blue, one with the Painted Caves' round them (turquoise before); a little
    # bluer than it is to look, as the crystals' warm light turns it toward green
    "oasis_hollow":      ("#dccaa0", "#5c9af0", "#164070", "#8ab54a", "#6fa83a"),
    # 0.46.3: dusty air the colour of the rock under the dry lands, and the night blue of the glowworms' halls, whose dark
    # lakes run on into the Fern Rifts' streams without a change of colour
    "painted_caves":     ("#d6b08e", "#5c9af0", "#164070", "#8ab54a", "#6fa83a"),
    "glowworm_caverns":  ("#2c4c80", "#3a70c0", "#0a1c44", "#7a9c80", "#6a8c70"),
    # 0.49.3: under the swamps a thin green dusk over water as dark as theirs (since 0.51.3 the air and the plants nearer to
    # the Root Vaults', which they are); the second as the Root Vaults, for old chunks
    "foxfire_hollows":   ("#7f8d5b", "#37524c", "#0d1712", "#6b9048", "#5c803e"),
    "riverworn_caves":   ("#b4c27c", "#5c9af0", "#164070", "#6fae58", "#5d9c48"),
    # 0.20.1 (Taran: light blue, never cyan): the grotto's water a pale light blue to match its ice, not turquoise.
    "frost_fern_grotto": ("#a9c8e0", "#7ab4f0", "#163f70", "#86aebd", "#6f98a8"),
    "lantern_lake":      ("#5f7fb2", "#3bd0c4", "#12655f", "#a89a6a", "#988a5a"),
    "ember_gardens":     ("#b5562f", "#4cbcc9", "#163f4d", "#a8904c", "#98803c"),
    "rust_springs":      ("#a9482a", "#c9662b", "#5a2a10", "#a08a50", "#907a40"),
    "deep_blue_rift":    ("#1f3f7c", "#2554ba", "#08183d", "#6a8aa8", "#5a7a98"),
    "asurine_geodes":    ("#2a4a86", "#3e72d8", "#0b1f4a", "#6f8fa8", "#5f7f98"),
    # The Galleries' haze is lava-lit smoke: warm, reddest over the Caldera; the Basalt Rifts (the Scoria Canyons before
    # 0.20.4, now basalt with no scoria) take the halls' haze. The Ash Hollows' still air is a pale ash grey against the
    # Wasteland's smoke.
    "basalt_galleries":  ("#7c5040", "#40607a", "#1a2630", "#8a7a5a", "#7a6a4a"),
    "obsidian_tubes":    ("#4d3b42", "#40607a", "#1a2630", "#8a7a5a", "#7a6a4a"),
    "wasteland":         ("#70574b", "#40607a", "#1a2630", "#8a7a5a", "#7a6a4a"),
    "ash_hollows":       ("#78726c", "#40607a", "#1a2630", "#8a7a5a", "#7a6a4a"),
    "caldera":           ("#8a4630", "#40607a", "#1a2630", "#8a7a5a", "#7a6a4a"),
    "causeway":          ("#72544a", "#40607a", "#1a2630", "#8a7a5a", "#7a6a4a"),
    "scoria_canyons":    ("#7c5040", "#40607a", "#1a2630", "#8a7a5a", "#7a6a4a"),
    # The vent field is black rock lit by its neon: one cool, dark, blue violet distance for all of it (0.48.3; before, blue
    # over the seeps, violet over the live domes, and Taran saw the picture change its colour from place to place), blue
    # water, nothing warm and no teal (Taran's look rules, textures.py).
    "seep_beds":         (GARDENS_FOG, "#2b3f8f", "#0a1230", "#6a7a9a", "#5a6a8a"),
    "chimney_halls":     (GARDENS_FOG, "#33307a", "#0c0a26", "#6e6a9a", "#5e5a8a"),
    "vent_domes":        (GARDENS_FOG, "#40308f", "#140c30", "#7a6aa0", "#6a5a90"),
    "blacklight_groves": (GARDENS_FOG, "#33307a", "#0c0a26", "#6e6a9a", "#5e5a8a"),
    "starlit_seeps":     (GARDENS_FOG, "#2b3f8f", "#0a1230", "#6a7a9a", "#5a6a8a"),
    # 0.47.0, the elements' caves. The Kunzite Halls' air takes the pink of their crystals' light and carries it far; their
    # water is as clear and light blue as it comes. The grottoes' air is the mica's lilac. The hollows' is the pale grey of the ash
    # round them with a breath of sallow green (0.48.6), and their water a clear blue, which the reactor in it lights.
    "kunzite_halls":       ("#c9a9d8", "#9cc4f0", "#28508c", "#a08fb4", "#907fa6"),
    "lepidolite_grotto":   ("#b79cdc", "#8fb4f0", "#22427c", "#9486b4", "#8476a4"),
    "pitchblende_hollows": ("#7a7b67", "#8fb4f2", "#1d3f8a", "#93985a", "#83884c"),
    # The Galleries' haze over the ores: greyer over the reefs' white bands, bronze under the falls, rose over the gardens.
    "chromite_reefs":      ("#7a6a64", "#40607a", "#1a2630", "#8a7a5a", "#7a6a4a"),
    "nickel_falls":        ("#80603a", "#40607a", "#1a2630", "#8a7a5a", "#7a6a4a"),
    "cobalt_gardens":      ("#7a4f62", "#40607a", "#1a2630", "#8a7a5a", "#7a6a4a"),
}

# Ambient particles drifting in the air: (particle, probability). Steam over hot pools, embers over lava, pollen in
# the daylight shafts and drips under ceilings are spawned by the client (CaveAtmosphere), not here.
PARTICLES = {
    "frozen_rootvaults": ("minecraft:snowflake", 0.005),
    "frost_fern_grotto": ("minecraft:snowflake", 0.003),
    "lantern_lake": ("minecraft:mycelium", 0.012),
    "ember_gardens": ("minecraft:mycelium", 0.012),
    "rust_springs": ("minecraft:mycelium", 0.008),
    "deep_blue_rift": ("minecraft:warped_spore", 0.01),
    "asurine_geodes": ("minecraft:warped_spore", 0.004),
    # Less ash in the Galleries than in the Wasteland, so their wide views carry; smoke columns over the lava are the
    # client's (CaveAtmosphere).
    "basalt_galleries": ("minecraft:white_ash", 0.02),
    "obsidian_tubes": ("minecraft:ash", 0.008),
    "wasteland": ("minecraft:white_ash", 0.06),
    "ash_hollows": ("minecraft:white_ash", 0.004),
    "caldera": ("minecraft:white_ash", 0.03),
    "causeway": ("minecraft:white_ash", 0.012),
    "scoria_canyons": ("minecraft:white_ash", 0.015),
    # the vent field: a few dark blue spores, fewest in the calm halls
    "seep_beds": ("minecraft:warped_spore", 0.004),
    "chimney_halls": ("minecraft:warped_spore", 0.002),
    "vent_domes": ("minecraft:warped_spore", 0.006),
    "blacklight_groves": ("minecraft:warped_spore", 0.006),
    "starlit_seeps": ("minecraft:warped_spore", 0.002),
    # 0.47.0 (the Blue Reaches' element caves have none of the rift's spores: their crystals glint, CaveParticles.Glint)
    "chromite_reefs": ("minecraft:white_ash", 0.012),
    "pitchblende_hollows": ("minecraft:white_ash", 0.004),   # as in the Ash Hollows round them
    "nickel_falls": ("minecraft:white_ash", 0.012),
    "cobalt_gardens": ("minecraft:white_ash", 0.006),
}

# Ambient sound: (loop, additions, additions chance per tick); None for none. Our sound events are registered by the
# mod (ERSounds). 0.20.9 (Taran: "Change bird noises in the Upper Caves to calm, atmospheric cricket noises. The Deep
# Gardens should be quiet and the Basalt Galleries should have a low rumble"): the upper caves' crickets are the client's
# (UpperCaveSounds, in every upper cave, the pack's own too), so their biomes keep only the drips, at the rate they had
# (the birds were two in three of their additions); the frozen caves are cold and still; every Deep Gardens biome hushes,
# a far vent sighing every half minute or so; the Galleries keep their pops' rate and lose the rolls of rumbling, which
# stay the lava's warning; their refuge, the Obsidian Tubes, sounds like the Wasteland's. 0.28.1 (Taran: "make the ice
# cracking noises only play when you're over a lake"): the frozen caves keep only their draft; the ice's ticks and far
# singing went from their additions to the lake ice itself (the client's LakeIceSounds, over any frozen lake). 0.38.3
# (Taran: "Can you make the noise in ice caves quieter and more ambient and get rid of the drip sounds in the upper
# caves?"): the frozen caves' loop is a soft hush of cold air (sounds.py), and the upper caves' biomes play no sounds of
# their own: their water drips (ambient.upper.additions) are gone, and only the client's crickets sing there.
UPPER_QUIET = (None, None, 0)
FROZEN = (f"{MOD}:ambient.frozen.loop", None, 0)
HUSH = (f"{MOD}:ambient.gardens.loop", f"{MOD}:ambient.gardens.additions", 0.0015)
GALLERIES_SOUND = (f"{MOD}:ambient.basalt.loop", f"{MOD}:ambient.basalt.additions", 0.0072)
REFUGE_SOUND = (f"{MOD}:ambient.hollows.loop", f"{MOD}:ambient.hollows.additions", 0.004)
SOUNDS = {
    "rootvaults": UPPER_QUIET,
    "silver_fern_rift": UPPER_QUIET,
    "ivory_root_cavern": UPPER_QUIET,
    "lush_fern_rift": UPPER_QUIET,
    "lush_root_cavern": UPPER_QUIET,
    "painted_caves": UPPER_QUIET,
    "glowworm_caverns": UPPER_QUIET,
    # (the drips under swamps and rivers are the client's, each heard where it falls: client.CaveDrips)
    "foxfire_hollows": UPPER_QUIET,
    "riverworn_caves": UPPER_QUIET,
    "frozen_rootvaults": FROZEN,
    "sinkhole": UPPER_QUIET,
    "oasis_hollow": UPPER_QUIET,
    "frost_fern_grotto": FROZEN,
    "lantern_lake": HUSH,
    "ember_gardens": HUSH,
    "rust_springs": HUSH,
    "deep_blue_rift": (f"{MOD}:ambient.blue.loop", f"{MOD}:ambient.blue.additions", 0.006),
    "asurine_geodes": (f"{MOD}:ambient.blue.loop", f"{MOD}:ambient.blue.additions", 0.003),
    "basalt_galleries": GALLERIES_SOUND,
    "obsidian_tubes": REFUGE_SOUND,
    "wasteland": (f"{MOD}:ambient.wasteland.loop", f"{MOD}:ambient.wasteland.additions", 0.012),
    "ash_hollows": REFUGE_SOUND,
    "caldera": GALLERIES_SOUND,
    "causeway": GALLERIES_SOUND,
    "scoria_canyons": GALLERIES_SOUND,
    "seep_beds": HUSH,
    "chimney_halls": HUSH,
    "vent_domes": HUSH,
    "blacklight_groves": HUSH,
    "starlit_seeps": HUSH,
    # 0.47.0: the crystals hum, and one rings by itself now and then; the hollows hear what the refuge round them does
    "kunzite_halls": (f"{MOD}:ambient.crystals.loop", f"{MOD}:ambient.crystals.additions", 0.0022),
    "lepidolite_grotto": (f"{MOD}:ambient.crystals.loop", f"{MOD}:ambient.crystals.additions", 0.0015),
    "pitchblende_hollows": REFUGE_SOUND,
    "chromite_reefs": GALLERIES_SOUND,
    "nickel_falls": GALLERIES_SOUND,
    "cobalt_gardens": GALLERIES_SOUND,
}

HOT = {"ember_gardens", "rust_springs", "wasteland", "ash_hollows", "pitchblende_hollows", "vent_domes"} | set(GALLERIES)
DRY = {"wasteland", "ash_hollows", "pitchblende_hollows"} | set(GALLERIES)
# The Upper Caves rework's biomes: snow-cold, or desert-hot; rain and snow fall into the open entrances' pits and
# skylights (the pack's own biome holds the ground over them).
TEMPERATURE = {"frozen_rootvaults": -0.5, "frost_fern_grotto": -0.3, "oasis_hollow": 2.0, "sinkhole": 0.8, "painted_caves": 2.0}
PRECIPITATION = {"frozen_rootvaults", "sinkhole"}

# Vanilla's dripstone caves list these. The Rootvaults keep their ores and
# water springs in the same order, but not the lava lakes or lava springs: the caves above the first band are safe.
# Ordinary copper rather than dripstone's large copper: the surface biome's copper also goes into these biomes' rock
# (BiomeFilterMixin), and the two together would triple it.
ROOTVAULTS_VANILLA = [
    [],
    [],
    ["minecraft:amethyst_geode"],
    ["minecraft:monster_room", "minecraft:monster_room_deep"],
    [],
    [],
    ["minecraft:ore_dirt", "minecraft:ore_gravel", "minecraft:ore_granite_upper", "minecraft:ore_granite_lower", "minecraft:ore_diorite_upper",
     "minecraft:ore_diorite_lower", "minecraft:ore_andesite_upper", "minecraft:ore_andesite_lower", "minecraft:ore_tuff", "minecraft:ore_coal_upper",
     "minecraft:ore_coal_lower", "minecraft:ore_iron_upper", "minecraft:ore_iron_middle", "minecraft:ore_iron_small", "minecraft:ore_gold",
     "minecraft:ore_gold_lower", "minecraft:ore_redstone", "minecraft:ore_redstone_lower", "minecraft:ore_diamond", "minecraft:ore_diamond_large",
     "minecraft:ore_diamond_buried", "minecraft:ore_lapis", "minecraft:ore_lapis_buried", "minecraft:ore_copper", "minecraft:underwater_magma",
     "minecraft:disk_sand", "minecraft:disk_clay", "minecraft:disk_gravel"],
    [],
    ["minecraft:spring_water"],
    ["minecraft:glow_lichen"],
    ["minecraft:freeze_top_layer"],
]

# The cold caves leave out vanilla's green glow lichen (0.4.0 looked too lush); the frozen Root Vaults are lit by their
# frostberries (rime lichen went in 0.14.3, Taran's ask). The grotto leaves out vanilla's dirt too (Taran, 0.14.0).
# 0.46.3: nor does it grow under the glowworms, whose lights are to be the only ones there; and no magma glows orange
# through their lakes or the painted caves' pools.
VANILLA_LEFT_OUT = {"frozen_rootvaults": {"minecraft:glow_lichen"}, "frost_fern_grotto": {"minecraft:glow_lichen", "minecraft:ore_dirt"},
                    "glowworm_caverns": {"minecraft:glow_lichen", "minecraft:underwater_magma"},
                    "painted_caves": {"minecraft:underwater_magma"},
                    # 0.49.3: the hollows are lit by their foxfire alone
                    "foxfire_hollows": {"minecraft:glow_lichen", "minecraft:underwater_magma"}}
# What a cave takes over from vanilla's list for the land over it, before the rest of its step (as in vanilla's list, whose
# order every biome must keep): the deserts' fossils, which the Painted Caves lie in the way of (0.46.3).
VANILLA_KEPT = {("painted_caves", "underground_structures"): ["minecraft:fossil_upper"]}

STEPS = ["raw_generation", "lakes", "local_modifications", "underground_structures", "surface_structures", "strongholds",
         "underground_ores", "underground_decoration", "fluid_springs", "vegetal_decoration", "top_layer_modification"]

# ----------------------------------------------------------------------------------------------- helpers

def state(name, **props):
    s = {"Name": name}
    if props:
        s["Properties"] = {k: (str(v).lower() if isinstance(v, bool) else str(v)) for k, v in props.items()}
    return s


def simple(name, **props): return {"type": "minecraft:simple_state_provider", "state": state(name, **props)}
def fallback(*ids): return {"type": f"{MOD}:fallback", "blocks": list(ids)}
def mix(*pairs): return {"type": f"{MOD}:mix", "entries": [{"data": p, "weight": w} for p, w in pairs]}
def uniform(lo, hi): return {"type": "minecraft:uniform", "value": {"min_inclusive": lo, "max_inclusive": hi}}
def funiform(lo, hi): return {"type": "minecraft:uniform", "value": {"min_inclusive": lo, "max_exclusive": hi}}

LIMESTONE = fallback("create:limestone", "minecraft:calcite")
# 0.27.2: the sapphire crystals' mixes of amethyst's four sizes (the old asurine crystal is the cluster here and its bud
# split between the large and medium buds, so a mix keeps its old share of big crystals and about its light).
SAPPHIRE_MIX_WALLS = mix((simple(f"{MOD}:sapphire_cluster"), 3), (simple(f"{MOD}:large_sapphire_bud"), 1), (simple(f"{MOD}:medium_sapphire_bud"), 1))
SAPPHIRE_MIX_FLOOR = mix((simple(f"{MOD}:sapphire_cluster"), 2), (simple(f"{MOD}:large_sapphire_bud"), 1), (simple(f"{MOD}:medium_sapphire_bud"), 1),
                         (simple(f"{MOD}:small_sapphire_bud"), 1))
# 0.27.6: the crystals on the budding sapphire's open faces, mostly big (half clusters, a third large buds, the rest
# medium and small), so the beds read from across a hall; the small ones grow on as the budding sapphire ticks.
SAPPHIRE_MIX_BUDDING = mix((simple(f"{MOD}:sapphire_cluster"), 6), (simple(f"{MOD}:large_sapphire_bud"), 4),
                           (simple(f"{MOD}:medium_sapphire_bud"), 1), (simple(f"{MOD}:small_sapphire_bud"), 1))

AIR = {"type": "minecraft:matching_blocks", "blocks": ["minecraft:air", "minecraft:cave_air"]}
AIR_OR_WATER = {"type": "minecraft:matching_blocks", "blocks": ["minecraft:air", "minecraft:cave_air", "minecraft:water"]}
SQUARE = {"type": "minecraft:in_square"}
BIOME = {"type": "minecraft:biome"}
# Keeps a feature to worlds whose Upper Caves are planned (0.12's set pieces): where they come from the noise (0.13,
# UpperShapes) the pools, falls, ceiling roots, giant icicles and stalactites grow from the noise itself
# (PlannedUpperFilter).
PLANNED = {"type": f"{MOD}:planned_upper"}
IN_WATER = {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:water"]}}
def rift_bridge(under):
    """Keeps a Blue Reaches feature to the spots right under one of its bridges, or to the spots that are not (0.33.5,
    RiftBridgeFilter: the block over the spot is a natural bridge's rock, a ledge path's arch over open air or a
    tunnel's arch over a noise rift). After the ceiling scan, so it judges the spot the vine hangs from."""
    return {"type": f"{MOD}:rift_bridge", "under": under}
def count(n): return {"type": "minecraft:count", "count": n}
def rarity(n): return {"type": "minecraft:rarity_filter", "chance": n}
def layer(name, inset=2, above_water=False): return {"type": f"{MOD}:layer_range", "layer": name, "inset": inset, "above_water": above_water}
def band(b):
    """Keeps a Fern Rift feature to one of the rift's bands by depth (0.14.5, RiftBandPlacement): "green" up top,
    "silver" through the middle, "blue" by the floor, as often as its spot lies in the band. After the floor or ceiling
    scan, so the band is the plant's."""
    return {"type": f"{MOD}:rift_band", "band": b}
def grotto_ice(top, deep):
    """Keeps a Frost Fern Grotto feature as often as top says near the grotto's top and deep says deep down, in between
    by how icy the grotto is at its spot (0.20.1, GrottoIceFilter, Palette.grottoIce: icier the deeper). After the floor
    or ceiling scan, so it judges the spot the feature grows from."""
    return {"type": f"{MOD}:grotto_ice", "top": float(top), "deep": float(deep)}
def looks(*l, cold=None, min_chill=None, max_chill=None):
    """Keeps a feature to some entrance looks; cold to entrances under snowy ground or not; min_chill and max_chill to
    spots of a frozen Root Vault cluster at least or at most that far past the snowy zone round its openings
    (Entrances.chill: 0 or less near the openings, THAW or more deep inside, where it has thawed)."""
    f = {"type": f"{MOD}:rootvaults_look", "looks": list(l)}
    if cold is not None: f["cold"] = cold
    if min_chill is not None: f["min_chill"] = float(min_chill)
    if max_chill is not None: f["max_chill"] = float(max_chill)
    return f
def pit_trait(trait, lo=None, hi=None):
    """Keeps a feature to the sinkholes whose trait (shelves, fall, slope or ivy, drawn once per pit) lies between lo and
    hi (0.18.6, PitTraitFilter), so a pit has all of it or none."""
    f = {"type": f"{MOD}:pit_trait", "trait": trait}
    if lo is not None: f["min"] = float(lo)
    if hi is not None: f["max"] = float(hi)
    return f
# Entrances.THAW_REACH: a frozen Root Vault has thawed this far past the snowy zone.
THAW = 8
# The entrances' looks (Entrances.java): root halls, teal grottos, ravines, sinkholes, oasis hollows.
HALL, TEAL, RAVINE, SINKHOLE, HOLLOW = range(5)


# The cave network (0.3) gives each floor and ceiling block of the Deep Gardens and the Basalt Galleries fewer of a
# feature's tries than 0.2.0's caverns, where the plants' counts were calibrated (vegetation.md, S7): a try starts at a
# random height in the layer and scans at most 32 blocks to a floor or a ceiling, so a floor block catches the tries
# started in the air over it, up to 32 blocks of it, and the network's rooms and tunnels are 5 to 20 tall where 0.2.0's
# caverns were 30 to 180. Measured on five cells of each layer (network-final.md, Implemented), a floor or ceiling block
# catches 0.35 to 0.43 times as many tries in the Deep Gardens and 0.24 to 0.25 times in the Basalt Galleries. Their
# plant features that scan for their spot are scaled back by these factors until the census tunes them; the Blue
# Reaches (0.2.0's rift and deep dark), the lake beds, the wall growth and the rock features keep their counts.
BASALT_PLANTS = 4.0
# Census of 0.3.0 in game (seed 8675309, radius 4): Basalt Galleries 2 % floor against 3-5; scaled by target over
# measured. (The old Deep Gardens' factors went with their plants, in 0.26.2 and 0.28.8.)
BASALT_FLOOR = 2.0
def scaled(n, factor): return count(int(round(n * factor)))


def ceiling(offset=-1, steps=32, through=AIR):
    """From a random point, up to the ceiling above it (the ceiling block itself with offset 0)."""
    out = [{"type": "minecraft:environment_scan", "direction_of_search": "up",
            "target_condition": {"type": "minecraft:has_sturdy_face", "direction": "down"},
            "allowed_search_condition": through, "max_steps": steps}]
    if offset: out.append({"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": offset})
    return out


def floor(offset=1, steps=32, through=AIR):
    """From a random point, down to the floor below it (the block above the floor with offset 1)."""
    out = [{"type": "minecraft:environment_scan", "direction_of_search": "down",
            "target_condition": {"type": "minecraft:has_sturdy_face", "direction": "up"},
            "allowed_search_condition": through, "max_steps": steps}]
    if offset: out.append({"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": offset})
    return out


def patch(provider, survive, tries=32, xz=6, y=3, on=None, not_on=None):
    """Plants scattered around a spot: each where there is air, the plant can grow, (optionally) on these blocks, and
    (optionally) not on those."""
    preds = [AIR, {"type": "minecraft:would_survive", "state": survive}]
    if on:
        preds.append({"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": on})
    if not_on:
        preds.append({"type": "minecraft:not", "predicate": {"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": not_on}})
    return {"type": "minecraft:random_patch", "config": {
        "tries": tries, "xz_spread": xz, "y_spread": y,
        "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": provider}},
                    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": preds}}]}}}


def floor_patch(provider, survive, tries=24, xz=3, y=2, depth=8):
    """A patch of plants over a rough floor (0.37.6): each try looks down from where it lands for the floor under it, at
    most depth blocks, and grows there, so the patch follows its ground up and down its steps, where a plain patch
    (patch) loses every try that lands in the rock or in the air over the floor. Give the patch's spot a lift (LIFT) so
    its tries start in the air over the ground."""
    preds = [AIR, {"type": "minecraft:would_survive", "state": survive}]
    return {"type": "minecraft:random_patch", "config": {
        "tries": tries, "xz_spread": xz, "y_spread": y,
        "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": provider}},
                    "placement": floor(steps=depth) + [{"type": "minecraft:block_predicate_filter",
                                                        "predicate": {"type": "minecraft:all_of", "predicates": preds}}]}}}


# Lifts a floor_patch's spot from the block over its floor to 3 over it, so the patch's tries (y 2 each way) all start
# in the air and look down.
LIFT = {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": 2}
# The Silver Fern Rift's glow patches (0.37.6): tries a chunk, tries a patch, and the clumps' noise step per block; and
# the lone plants that stray between them (0.37.8): tries a chunk, one plant each.
GLOW_PATCHES, GLOW_TRIES, GLOW_CLUMPS, GLOW_STRAGGLERS = 1, 28, 0.14, 3


def clumps(low, high, scale, purity=0.85, seed=0):
    """Two plants growing in clumps of each over the ground (vanilla's noise_threshold_provider, as its flower meadows
    pick their flowers): low where a noise of the block's place lies under 0, high over it, with about 1 - purity of
    the other mixed in, so the clumps' edges mingle. scale is the noise's step per block, the smaller the bigger the
    clumps: at 0.14 (GLOW_CLUMPS) a clump is about as wide as a patch, so some patches are mostly one plant and most
    hold clumps of both."""
    k = round(purity / (1 - purity))
    return {"type": "minecraft:noise_threshold_provider", "seed": seed, "noise": {"firstOctave": 0, "amplitudes": [1.0]},
            "scale": scale, "threshold": 0.0, "high_chance": k / (k + 1), "default_state": low,
            "low_states": [low] * k + [high], "high_states": [high]}


def hanging_column(body, tip, lo, hi):
    """A vine hanging from a ceiling: lo to hi blocks of body, then its tip (a block id, or a state provider)."""
    return {"type": "minecraft:block_column", "config": {
        "direction": "down", "allowed_placement": AIR, "prioritize_tip": True,
        "layers": [{"height": uniform(lo, hi), "provider": simple(body)},
                   {"height": 1, "provider": tip if isinstance(tip, dict) else simple(tip)}]}}


def hanging_patch(column, tries=8, xz=4, y=2, keep=None):
    """Several vines hanging close together: a patch of block columns, each started right under a solid ceiling.
    Clusters light the caves in pockets with dim gaps between them, instead of an even scatter of single vines. Each
    try that lands in the air looks up for the ceiling over it, so the clusters form under rough ceilings too. keep:
    filters each vine's spot must pass, after its ceiling scan."""
    return {"type": "minecraft:random_patch", "config": {
        "tries": tries, "xz_spread": xz, "y_spread": y,
        "feature": {"feature": column, "placement": ceiling(steps=2 * y + 2) + (keep or [])}}}


def berry_vines(lo, hi, berries):
    """Cave vines hanging from a ceiling, lo to hi blocks long, with glow berries on about this share of them (vanilla's
    share is a fifth). The tips are grown out, as vanilla's are, so the vines stay the length they were placed."""
    plain, ripe = round((1 - berries) * 20), round(berries * 20)
    def pick(name, **props):
        return {"type": "minecraft:weighted_state_provider", "entries": [
            {"data": state(name, berries=False, **props), "weight": plain}, {"data": state(name, berries=True, **props), "weight": ripe}]}
    tip = {"type": "minecraft:randomized_int_state_provider", "property": "age", "values": uniform(23, 25), "source": pick("minecraft:cave_vines", age=0)}
    return {"type": "minecraft:block_column", "config": {
        "direction": "down", "allowed_placement": AIR, "prioritize_tip": True,
        "layers": [{"height": uniform(lo, hi), "provider": pick("minecraft:cave_vines_plant")}, {"height": 1, "provider": tip}]}}


def attach(provider, faces, tries, on, radius=6, height=6, in_water=False, patch=False, on_snow=False):
    """A sheet over the rock round a spot. patch: in one round patch, every face inside it covered, instead of a
    splatter of tries (SurfaceAttachFeature). on_snow: hoarfrost grows into the few layers of snow lying there too,
    keeping them (0.38.8)."""
    c = {"state": provider, "faces": faces, "tries": tries, "radius": radius, "height": height, "on": on, "in_water": in_water}
    if patch: c["patch"] = True
    if on_snow: c["on_snow"] = True
    return {"type": f"{MOD}:surface_attach", "config": c}


def budding(provider, on, chance=1.0):
    """Crystals on every open face of the chunk's budding blocks of kind on, as a grown amethyst geode has them, each
    face by a roll of chance (BuddingCrystalsFeature, 0.27.6). Placed once a chunk, with no placement of its own."""
    c = {"state": provider, "on": on}
    if chance != 1.0: c["chance"] = chance
    return {"type": f"{MOD}:budding_crystals", "config": c}


def fall(fluid, min_drop, width=(1, 1), search=10, rock=f"#{MOD}:cave_rock", mode=None, tries=1, spread=0, sites=None, min_width=1):
    """A waterfall or lava fall (FluidFallFeature). mode: where its source goes, "wall" (the default: the wall the try
    faces in a random direction), "nearest_wall" or "ceiling" (the vault right over the try). tries over 1: tries again
    up to spread columns each way round the origin until one places. sites: the set of spaced sites (FallSites) the
    fall's placement takes its origins from, whose shares of the ground its blocks keep to. min_width over 1: one
    curtain, its row of sources ending at the first that cannot pour, and no fall where fewer than min_width pour."""
    c = {"fluid": state(fluid, level=0), "rock": rock, "min_drop": min_drop, "search": search,
         "width": uniform(*width) if width[0] != width[1] else width[0]}
    if min_width != 1:
        c["min_width"] = min_width
    if mode:
        c["mode"] = mode
    if tries != 1:
        c["tries"] = tries
    if spread:
        c["spread"] = spread
    if sites:
        c["sites"] = sites
    return {"type": f"{MOD}:fluid_fall", "config": c}


def fall_sites(sites, share=(0.0, 1.0)):
    """One try at each of the chunk's sites of a set of spaced sites (FallSitesPlacement) whose share lies in
    [share[0], share[1])."""
    p = {"type": f"{MOD}:fall_sites", "sites": sites}
    if share[0] > 0:
        p["share_min"] = share[0]
    if share[1] < 1:
        p["share_max"] = share[1]
    return p


def span(name, anchor="any", min_span=16, inset=2, above_water=False):
    """Aims a try at a tall open space of a deep layer (OpenSpanPlacement), past the 32 steps of an environment scan:
    one of the column's runs of air at least min_span tall, at its top (anchor "ceiling": the block under the vault), its
    bottom ("floor": the block on a rock floor, never on lava) or anywhere in it ("any")."""
    s = {"type": f"{MOD}:open_span", "layer": name, "anchor": anchor, "min_span": min_span}
    if inset != 2:
        s["inset"] = inset
    if above_water:
        s["above_water"] = True
    return s


def spike(body, tip, length, radius, floor_chance, point=None):
    c = {"body": body, "tip": tip, "length": uniform(*length), "radius": funiform(*radius), "floor_chance": floor_chance}
    if point: c["point"] = point
    return {"type": f"{MOD}:giant_spike", "config": c}


def pools(rim, bed, radius, edge=None, edge_chance=0.3, overflow=0.0, lava=False, inner=None, inner_chance=0.0, least=None):
    """TerracePoolsFeature. With least (0.30.1), every pool draws its own organic outline, its size from least to radius
    (PoolShape); without it, every pool is the disc of the radius."""
    c = {"rim": rim, "bed": bed, "radius": radius, "edge_chance": edge_chance, "overflow_chance": overflow}
    if edge: c["edge"] = edge
    if inner:
        c["inner"] = inner
        c["inner_chance"] = inner_chance
    if lava: c["lava"] = True
    if least is not None:
        c["outline"] = "organic"
        c["least_radius"] = least
    return {"type": f"{MOD}:terrace_pools", "config": c}


def jelly_caps(mode, **extra):
    """The Ivory Root Cavern's jellyfish caps (0.31.0, JellyCapFeature; Taran, 2026-12-01: "Can you make the glowing
    jellyfish caps?"), at the cards' picks: 3 to 7 across, a cap every 12 blocks or so, their strands (jellyfish_strands,
    fine glowing threads) 2 to 8 blocks long and longest in the middle, never down to the floor. mode "wall": on the
    halls' walls (each try looks for its wall), at least min_drop blocks over the floor; "stem": on a pale stem over a
    floor or a ledge."""
    c = {"mode": mode, "cap": state(f"{MOD}:jellyfish_cap"), "strand": state(f"{MOD}:jellyfish_strands_plant"),
         "strand_tip": state(f"{MOD}:jellyfish_strands"), "width": uniform(3, 7), "on": f"#{MOD}:cave_rock", "spacing": 12}
    c.update(extra)
    return {"type": f"{MOD}:jelly_cap", "config": c}


def ref(cf): return cf  # a vanilla configured feature, by id


# ----------------------------------------------------------------------------------------------- features
# (name, step, biomes, configured feature (inline dict or vanilla id), placement). The list order is the master order.
FEATURES = []


SET_PIECES = {"silver_fern_rift", "ivory_root_cavern", "lush_fern_rift", "lush_root_cavern"}


def dead_coral(**extra):
    """Dead coral patches (0.29.9, DeadCoralPatchFeature, planned by CoralPatch; Taran, 2026-11-30: "Can you remove
    calcite and dripstone from the Wasteland's refuges and add some dead corral in patches?"), with the cards' picks: a
    bed of coral blocks with sprigs and fans, 4 to 9 blocks across, two or three kinds in clumps, one to three lumps a
    block high off the walking lines, creeping up to three rows up the walls. extra adds the Wasteland's thinning out
    past the hollows (outside, fade_to)."""
    config = {"radius": 4.5, "kinds": uniform(2, 3), "lumps": uniform(1, 3), "sprig_chance": 0.4, "fan_share": 0.45,
              "wall_fan_chance": 0.35, "creep": 3}
    config.update(extra)
    return {"type": f"{MOD}:dead_coral_patch", "config": config}


def feature(name, step, biomes, configured, placement):
    # In the upper layer, aim the tries of a set piece's own features at the set piece, and the Rootvaults' at the
    # grottos (layer_range's focus); features shared between them keep both.
    for p in placement:
        if isinstance(p, dict) and p.get("type") == f"{MOD}:layer_range" and p.get("layer") == "upper" and "focus" not in p:
            if set(biomes) <= SET_PIECES:
                p["focus"] = "pieces"
            elif set(biomes) <= ENTRANCE_BIOMES | {"foxfire_hollows"}:
                p["focus"] = "grottos"
    # The game's count placement takes at most 256: a larger count becomes a count of k copies of each try.
    for i, p in enumerate(list(placement)):
        if isinstance(p, dict) and p.get("type") == "minecraft:count" and isinstance(p.get("count"), int) and p["count"] > 256:
            k = -(-p["count"] // 256)
            placement[i:i + 1] = [count(round(p["count"] / k)), count(k)]
            break
    FEATURES.append((name, step, biomes, configured, placement))


def build_features():
    FEATURES.clear()
    rv = ["rootvaults"]
    # 0.51.3 (Taran of the Foxfire Hollows: "I don't like how different they are to everywhere else"): they are Root Vaults
    # with the vaults' own moss, ivy, ferns and roots. Not their lights, for the hollows are lit by their foxfire.
    green = rv + ["foxfire_hollows"]
    # the caves under jungles (0.44.2) share the lights, caps and falls of the caves they are kin to; the rest of what
    # grows in them is caves_lush.py's
    RIFTS, HALLS = ["silver_fern_rift", "lush_fern_rift"], ["ivory_root_cavern", "lush_root_cavern"]
    up = "upper"
    PLANT_FLOORS = ["minecraft:moss_block", "minecraft:grass_block", "minecraft:rooted_dirt", "minecraft:dirt", "minecraft:moss_carpet"]

    # ---- local modifications: shafts, spikes, pools and columns shape the space before anything grows in it
    # The Rootvaults' skylights: planned per grotto (0 to 2 over a root hall, 0 or 1 over a teal grotto; ravines are
    # open to the sky by their shape) and cut here through at most 24 blocks of dry rock, between the trees. The oasis
    # hollows' one skylight over the pool is cut the same way, through the sandstone roof and the dune over it.
    feature("rootvaults/skylights", "local_modifications", rv + ["frozen_rootvaults", "oasis_hollow"],
            {"type": f"{MOD}:daylight_shaft", "config": {"radius": funiform(1.5, 3.0), "max_depth": 24}},
            [{"type": f"{MOD}:rootvaults_openings"}] + ceiling() + [BIOME])
    feature("rootvaults/pools", "local_modifications", rv,
            pools(mix((LIMESTONE, 3), (simple("minecraft:moss_block"), 1)), mix((simple("minecraft:clay"), 2), (simple("minecraft:gravel"), 1)), 6,
                  inner=simple(f"{MOD}:pool_pearls"), inner_chance=0.3),
            [PLANNED, count(2), SQUARE, layer(up)] + floor() + [looks(0, 1), BIOME])
    # A pale bed of calcite and limestone under the lake, as in its picture: the biome's cells end at the water, so the
    # rock under it was often the pack's deepslate.
    feature("ivory_root_cavern/lake_bed", "local_modifications", HALLS,
            {"type": "minecraft:disk", "config": {
                "state_provider": {"fallback": mix((simple("minecraft:calcite"), 3), (LIMESTONE, 2)), "rules": []},
                "target": {"type": "minecraft:matching_blocks", "blocks": [
                    "minecraft:deepslate", "minecraft:cobbled_deepslate", "minecraft:stone", "minecraft:tuff", "minecraft:gravel",
                    "minecraft:andesite", "minecraft:diorite", "minecraft:granite"]},
                "radius": uniform(3, 6), "half_height": 2}},
            [count(24), SQUARE, layer(up)] + floor(through=AIR_OR_WATER) + [IN_WATER, BIOME])
    # Calcite to the tip: Taran asked for no dripstone in the halls (0.14.0).
    feature("ivory_root_cavern/stalactites", "local_modifications", HALLS,
            spike(mix((LIMESTONE, 3), (simple("minecraft:calcite"), 2)), simple("minecraft:calcite"), (5, 14), (1.4, 3.2), 0.35),
            [PLANNED, count(3), SQUARE, layer(up)] + ceiling(offset=0) + [BIOME])
    # (0.28.8: the old Deep Gardens' three biomes, Lantern Lake, the Ember Gardens and the Rust Springs, lost their
    # features: their pools, stalactites, rusted machines, mushroom shelves and caps, amber shards, pool pearls and brown
    # mushrooms. Since the vent field (0.18.10) no world has made those biomes, so nothing ran them; the biomes stay, for
    # the chunks of worlds that hold them.)
    # The Wasteland keeps the old Basalt Galleries' rock features, but in a layer 128 tall instead of 288: a try that
    # starts at a random height in it (114 blocks to pick from above its lava, where the old layer had 274) lands within
    # a scan's reach of a floor or a vault about 2.4 times as often. So the rock features are about halved, which leaves
    # the caves a little fuller than the old galleries; the plants (below) keep their counts and so grow about 2.4 times
    # as thick, the overgrowth of a hunting ground. 0.5.1: the Wasteland is a noise field with no planned ways, so the
    # features keep off its tunnels' walking channels instead (Walkway.nearChannel: the middle line of every tunnel and
    # cave). There are no standing columns: one 2 or more blocks tall walls off a narrow tunnel, and the field's own
    # column cells, terraces and hanging column ends already give the column look. Every hanging column stops 3 blocks
    # or more over the floor under it (clearance), so none closes a passage.
    # Small lava pools flush with the floor, beside the walking channels (whose cells a pool treats as no floor), kept
    # 3 columns or more from the openings into the Galleries. 0.30.1: each its own outline, 2 to 5 in size (until then
    # every one the disc of radius 4, a 5 x 5 square with a nub mid-side, 29 blocks; now 34 on average on a flat floor).
    # The field's floors are rough, and an outline's lava is 2 x 2 or more (no lone line of lava, as a disc could leave
    # on a ledge), so 24 tries a chunk instead of 16 keep about as many pools as before.
    feature("wasteland/lava_pools", "local_modifications", ["wasteland"],
            pools(mix((simple("minecraft:blackstone"), 2), (simple("minecraft:basalt", axis="y"), 3)), simple("minecraft:magma_block"), 5, lava=True, least=2),
            [count(24), SQUARE, layer("wasteland", above_water=True)] + floor() + [BIOME])
    # Columns hanging from the vaults, longest in the middle of a cluster; the longest under the tallest caves' vaults,
    # where the floor is more than 16 below.
    feature("wasteland/hanging_columns", "local_modifications", ["wasteland"],
            {"type": f"{MOD}:column_cluster", "config": {
                "block": mix((simple("minecraft:basalt", axis="y"), 3), (simple("minecraft:smooth_basalt"), 1)),
                "radius": 4, "count": 20, "height": uniform(3, 10), "hang_chance": 1.0, "clearance": 3}},
            [count(6), SQUARE, layer("wasteland", above_water=True)] + ceiling() + [BIOME])
    tall = {"type": "minecraft:block_predicate_filter", "predicate": dict(AIR, offset=[0, -16, 0])}
    feature("wasteland/great_hanging_columns", "local_modifications", ["wasteland"],
            {"type": f"{MOD}:column_cluster", "config": {
                "block": mix((simple("minecraft:basalt", axis="y"), 3), (simple("minecraft:smooth_basalt"), 1)),
                "radius": 6, "count": 34, "height": uniform(8, 18), "hang_chance": 1.0, "clearance": 3}},
            [count(4), SQUARE, layer("wasteland", above_water=True)] + ceiling() + [tall, BIOME])
    # The Obsidian Tubes have no column feature: the tube field itself hangs whole column cells from the bays' vaults
    # (TubeField.hang), and loose columns under them would double that look.

    # ---- underground decoration: moss, wall growth, crystals, machines
    feature("rootvaults/moss_floor", "underground_decoration", green, "minecraft:moss_patch",
            [count(16), SQUARE, layer(up)] + floor() + [looks(0, 1, 2), BIOME])
    feature("rootvaults/glow_lichen", "underground_decoration", rv + RIFTS + ["sinkhole"],
            {"type": "minecraft:multiface_growth", "config": {
                "block": "minecraft:glow_lichen", "search_range": 20, "can_place_on_floor": True, "can_place_on_ceiling": True,
                "can_place_on_wall": True, "chance_of_spreading": 0.6,
                "can_be_placed_on": ["minecraft:stone", "minecraft:andesite", "minecraft:diorite", "minecraft:granite", "minecraft:tuff",
                                     "minecraft:calcite", "minecraft:deepslate", "minecraft:cobbled_deepslate", "minecraft:dripstone_block",
                                     "minecraft:moss_block"]}},
            [count(50), SQUARE, layer(up), BIOME])
    feature("rootvaults/moss_ceiling", "underground_decoration", green, "minecraft:moss_patch_ceiling",
            [count(16), SQUARE, layer(up)] + ceiling() + [looks(1, 2), BIOME])
    # 0.43.2: the rift's own sapphires, which grew on every wall and ledge, grow only at the water's edge now (Taran,
    # 2026-12-22: "Have sapphire only generate near water or in its geodes."): deep_blue_rift/glow_gardens, with its plants.
    # The geodes' crystals in tidy clusters (0.21.7, Taran's card: "Neat bands, tidy crystals": fewer, bigger clusters
    # and much less crust): a few broad clusters jutting from the walls, some hanging from the vault and a few standing
    # on the floor, with the smooth lining bare between them; none scattered singly any more (asurine_geodes.jpg).
    # The wall clusters start from a spot on the floor and take the walls within four blocks of it, so they stand low
    # on the walls round the floor's rim; the vault's start from a spot under it.
    # 0.22.8 (Taran, 25 Nov 2026: "increase the number of asurine crystals in asurine geodes"): still in clusters, but
    # many more of them, each a little fuller, and the walls' reaching a block higher: about five times the crystals of
    # 0.21.7 (seed 8675309's geode by the Deep Blue Rift at -275 -156 303 holds 346 crystals and buds, against 64).
    # 0.27.2: the Sapphire Geodes (the biome's id kept), their lining sapphire (Palette), their crystals sapphire in
    # amethyst's four sizes, in the same clusters and numbers: each old mix's crystals as clusters and its buds as large
    # and medium buds (on the floor a small one too), so they shine about as before. The budding sapphire in the lining
    # grows more, slowly, as budding amethyst does (block.BuddingSapphireBlock). No crust any more: the lining glitters.
    feature("asurine_geodes/crystals", "underground_decoration", ["asurine_geodes"],
            attach(SAPPHIRE_MIX_WALLS, "walls", 80, f"#{MOD}:sapphire_lining", radius=4, height=6),
            [count(32), SQUARE, layer("blue_reaches", above_water=True)] + floor() + [BIOME])
    feature("asurine_geodes/crystal_clusters", "underground_decoration", ["asurine_geodes"],
            attach(SAPPHIRE_MIX_WALLS, "walls_ceiling", 64, f"#{MOD}:sapphire_lining", radius=3, height=3),
            [count(24), SQUARE, layer("blue_reaches", above_water=True)] + ceiling(offset=0) + [BIOME])
    feature("asurine_geodes/floor_crystals", "underground_decoration", ["asurine_geodes"],
            attach(SAPPHIRE_MIX_FLOOR, "floor", 36, f"#{MOD}:sapphire_lining", radius=2, height=2),
            [count(20), SQUARE, layer("blue_reaches", above_water=True)] + floor() + [BIOME])
    # 0.27.6 (Taran, 2026-11-30: "Can you keep the fireflies out of sapphire geodes and have them generate with more
    # crystals?"): a crystal on every open face of the budding sapphire, as a grown amethyst geode has them, after the
    # clusters above, so the lining's budding patches stand in crystal beds. Once a chunk, over the chunk's own lining.
    feature("asurine_geodes/budding_crystals", "underground_decoration", ["asurine_geodes"],
            budding(SAPPHIRE_MIX_BUDDING, f"{MOD}:budding_sapphire"), [])

    # ---- vegetation rework, part A: sheets of ivy and lichen, wall ferns and brackets, before the floor and ceiling
    # plants take their spots. Ivy covers walls and ceilings but never floors, where a climbable sheet slows walking.
    # Immersive Weathering's ivy, in place of the mod's grotto ivy, and none in the halls (Taran, 0.14.0).
    feature("rootvaults/ivy", "underground_decoration", green,
            attach(simple("immersive_weathering:ivy"), "walls_ceiling", 48, f"#{MOD}:cave_rock", radius=6, height=6),
            [count(24), SQUARE, layer(up), looks(1, 2), BIOME])
    # The rift redone by depth (0.14.5; Taran, 17 Nov: "Plants changing with depth is pretty"): green up top, the
    # silver ferns through the middle (0.14.6: "Bring back the fluffier silver ferns"), light blue by the floor, each
    # band's growth kept to it (band) and thinning into the next.
    # Hanging ferns down the ledges' lips, where their fronds fall free (the picture's fronds draping the ledges): only
    # from the sides of the moss two blocks deep over the ledges (Palette.upperShell; Taran, 0.14.3), each try round a
    # spot on a floor. Three sizes (0.14.6), each as big as its room allows (HangingFernBlock.fit), so the small ones
    # fill in where the bigger would crowd.
    feature("silver_fern_rift/wall_ferns", "underground_decoration", ["silver_fern_rift"],
            attach(mix((simple(f"{MOD}:silver_wall_fern", size=0), 3), (simple(f"{MOD}:silver_wall_fern", size=1), 4),
                       (simple(f"{MOD}:silver_wall_fern", size=2), 3)),
                   "walls_hanging", 96, "minecraft:moss_block", radius=6, height=4),
            [count(24), SQUARE, layer(up)] + floor() + [band("silver"), BIOME])
    # Up top Immersive Weathering's ivy over the walls and vaults, as in the Root Vaults, round the moss of the vaults.
    feature("silver_fern_rift/ivy", "underground_decoration", ["silver_fern_rift"],
            attach(simple("immersive_weathering:ivy"), "walls_ceiling", 48, f"#{MOD}:cave_rock", radius=6, height=6),
            [count(12), SQUARE, layer(up), band("green"), BIOME])
    # (No blue lichen low down since 0.37.6, Taran's ask: "Remove the blue lichen from Silver Fern Rifts", nor asurine
    # buds since 0.20.8: the lichen and the crystals stay the Blue Reaches' own, and the patches of glowbells and
    # mushrooms by the floor carry the blue band's light.)
    feature("ivory_root_cavern/brackets", "underground_decoration", HALLS,
            attach(simple(f"{MOD}:ivory_bracket"), "walls", 64, f"#{MOD}:cave_rock", radius=7, height=8),
            [count(3), SQUARE, layer(up), BIOME])
    # 0.31.0: the giant lantern fungi (mushroom stem caps over shroomlight) are jellyfish caps on stems, as many and where
    # they grew, on the floors and the ledges; a stem 3 to 6 tall leaves their strands room to hang 2 to 5 blocks. Set
    # before the caps on the walls, which then fill the walls round them, and kept only about 9 blocks from other caps
    # (spacing 9: no cap block within 6 of a stemmed cap's middle), so they still find room between the walls' caps that
    # a chunk beside them set first.
    feature("ivory_root_cavern/stemmed_jellyfish_caps", "underground_decoration", HALLS,
            jelly_caps("stem", stem=state("minecraft:mushroom_stem"), stem_height=uniform(3, 6), spacing=9),
            [count(2), SQUARE, layer(up)] + floor() + [BIOME])
    # 0.31.0: the jellyfish caps on the halls' walls (Taran's card: "Walls, and on stems on ledges"; the brackets stay, as
    # the card picked, but a cap grows over the few in its way): up to eight a chunk, each the widest cap that 24 tries
    # round a spot in the hall's open air find room for, and none within about 12 blocks of another (spacing), so the
    # walls fill to about one cap every 12 blocks (Taran's card). Before the hanging plants, which then grow round them.
    feature("ivory_root_cavern/jellyfish_caps", "underground_decoration", HALLS,
            jelly_caps("wall", tries=24, min_drop=5, replaceable=[f"{MOD}:ivory_bracket"]),
            [count(8), SQUARE, layer(up), BIOME])
    # 0.43.2: the lichen of the Deep Blue Rift's walls grows round its gardens (deep_blue_rift/glow_gardens, below); it had
    # been strewn over every wall alike. (The sugary sapphire crust beside it went in 0.28.5, Taran's pick on the crust
    # card: "Remove the crust".)

    # ---- vegetation rework, part B: amber crystals in the rock, a smouldering crust on the Wasteland's walls
    # 0.29.9: first the Ash Hollows' dead coral thinning out into the tunnels past each hollow (Taran's card, 2026-11-30:
    # "Thin out into the tunnels"): over the hollows' climate (WastelandField.ashClimate), fewer and smaller patches the
    # further out, none past fade_to (about 15 blocks out from half the edge, CoralPatchTest).
    feature("wasteland/dead_coral", "underground_decoration", ["wasteland"], dead_coral(outside=True, fade_to=-0.15),
            [count(2), SQUARE, layer("wasteland", above_water=True), BIOME])
    feature("wasteland/smoulder_lichen", "underground_decoration", ["wasteland"],
            attach(simple(f"{MOD}:smoulder_lichen"), "walls_ceiling", 32, f"#{MOD}:basalt_rock", radius=6, height=8),
            [count(6), SQUARE, layer("wasteland", above_water=True), BIOME])
    # The lichen keeps its count, the overgrowth of a hunting ground; the shards, rock features, go down to three.
    feature("wasteland/amber_shards", "underground_decoration", ["wasteland"],
            attach(simple(f"{MOD}:amber_shard"), "any", 16, f"#{MOD}:basalt_rock", radius=6, height=6),
            [count(3), SQUARE, layer("wasteland", above_water=True), BIOME])

    # ---- fluid springs: waterfalls and lava falls
    feature("rootvaults/waterfalls", "fluid_springs", rv + ["frozen_rootvaults", "sinkhole", "oasis_hollow"], fall("minecraft:water", 6, (1, 3)),
            [PLANNED, count(10), SQUARE, layer(up), BIOME])
    feature("silver_fern_rift/waterfalls", "fluid_springs", RIFTS, fall("minecraft:water", 8, (1, 3)),
            [PLANNED, count(8), SQUARE, layer(up), BIOME])
    feature("ivory_root_cavern/waterfalls", "fluid_springs", HALLS, fall("minecraft:water", 10, (2, 3)),
            [PLANNED, count(3), SQUARE, layer(up), BIOME])
    feature("deep_blue_rift/waterfalls", "fluid_springs", ["deep_blue_rift"], fall("minecraft:water", 16, (1, 3)),
            [count(8), SQUARE, layer("blue_reaches", above_water=True), BIOME])
    # 0.21.7: the falls of the ponds on the rifts' shelves that spill (about half, Taran's card), laid at once down the
    # platform's side and the ledges under it (PondSpillFeature); every chunk, as for the shelf vines, and the feature
    # finds the ponds from the plan.
    feature("deep_blue_rift/pond_spills", "fluid_springs", ["deep_blue_rift"], {"type": f"{MOD}:pond_spills", "config": {}}, [])
    feature("asurine_geodes/meltwater", "fluid_springs", ["asurine_geodes"], fall("minecraft:water", 0, (1, 1), search=12),
            [count(1), SQUARE, layer("blue_reaches", above_water=True)] + floor() + [BIOME])
    # Lava falls lighting the Wasteland's caves (basalt_galleries.jpg), each from 3 to 6 blocks under a vault; every one
    # ends in lava, in a pool or in its own sump, so none runs onto a walk. 48 tries where the old galleries had 80: the
    # shorter layer finds a vault 2.4 times as often, so a little more light than they had, and the tunnels stay clear.
    # Fix round 3: a lava fall now keeps every block in the chunk being decorated (FluidFallFeature), which turns away
    # the tries whose wall lies over the chunk's edge (WastelandFieldTest's decorated boxes: 31 falls where 52 poured,
    # 225 of their 675 blocks in a neighbour chunk), so 80 tries, which place 52 there again.
    feature("wasteland/lava_falls", "fluid_springs", ["wasteland"],
            fall("minecraft:lava", 6, (1, 2), rock=f"#{MOD}:basalt_rock"),
            [count(80), SQUARE, layer("wasteland", above_water=True)] + ceiling(offset=uniform(-6, -3)) + [BIOME])

    # ---- vegetal decoration: roots, vines and plants
    feature("rootvaults/hanging_roots", "vegetal_decoration", green + ["frozen_rootvaults"],
            attach(simple("minecraft:hanging_roots"), "ceiling", 32, ["minecraft:rooted_dirt", "minecraft:dirt", "minecraft:moss_block"], radius=6, height=4),
            [count(14), SQUARE, layer(up)] + ceiling() + [looks(0), BIOME])
    # Root hairs under the trees' roots through the vaults (0.18.6: the strands, pillars and stubs of the noise shapes),
    # over the chunk's own columns from the ground down, so the sunken ways' tops in the surface's biome get them too.
    feature("rootvaults/root_hairs", "vegetal_decoration", green + ["frozen_rootvaults"], {"type": f"{MOD}:root_hairs", "config": {}}, [])
    feature("rootvaults/lantern_roots", "vegetal_decoration", rv,
            hanging_column("esoterra_depths:lantern_roots_plant", "esoterra_depths:lantern_roots", 0, 4),
            [count(20), SQUARE, layer(up)] + ceiling() + [looks(0), BIOME])
    feature("rootvaults/cave_vines", "vegetal_decoration", rv, berry_vines(1, 7, 0.25),
            [count(40), SQUARE, layer(up)] + ceiling() + [BIOME])
    feature("silver_fern_rift/cave_vines", "vegetal_decoration", ["silver_fern_rift"], berry_vines(1, 8, 0.5),
            [count(24), SQUARE, layer(up)] + ceiling() + [band("green"), BIOME])
    feature("rootvaults/ferns", "vegetal_decoration", green,
            patch({"type": "minecraft:weighted_state_provider", "entries": [
                {"data": state("minecraft:fern"), "weight": 3}, {"data": state("minecraft:grass"), "weight": 2},
                {"data": state("minecraft:large_fern"), "weight": 1}]},
                state("minecraft:fern"), tries=32, on=PLANT_FLOORS),
            [count(40), SQUARE, layer(up)] + floor() + [BIOME])
    feature("rootvaults/white_glow_flowers", "vegetal_decoration", rv,
            patch(simple("esoterra_depths:white_glow_flower"), state("esoterra_depths:white_glow_flower"), tries=20, xz=5, on=PLANT_FLOORS),
            [count(10), SQUARE, layer(up)] + floor() + [looks(1), BIOME])
    feature("rootvaults/white_glow_flowers_sparse", "vegetal_decoration", rv,
            patch(simple("esoterra_depths:white_glow_flower"), state("esoterra_depths:white_glow_flower"), tries=12, xz=4, on=PLANT_FLOORS),
            [count(10), SQUARE, layer(up)] + floor() + [looks(0, 2), BIOME])
    # The bands' floors: vanilla's ferns and grass on the moss up top, the silver ferns through the middle, and by the
    # floor patches of the Blue Reaches' glowbells and mushrooms foreshadowing them (below).
    feature("silver_fern_rift/green_plants", "vegetal_decoration", ["silver_fern_rift"],
            patch({"type": "minecraft:weighted_state_provider", "entries": [
                {"data": state("minecraft:fern"), "weight": 3}, {"data": state("minecraft:grass"), "weight": 3},
                {"data": state("minecraft:moss_carpet"), "weight": 2}, {"data": state("minecraft:large_fern"), "weight": 1}]},
                state("minecraft:fern"), tries=32, xz=5, y=3, on=PLANT_FLOORS),
            [count(40), SQUARE, layer(up)] + floor() + [band("green"), BIOME])
    feature("silver_fern_rift/silver_ferns", "vegetal_decoration", ["silver_fern_rift"],
            patch(simple(f"{MOD}:silver_fern"), state(f"{MOD}:silver_fern"), tries=40, xz=5, y=4),
            [count(40), SQUARE, layer(up)] + floor() + [band("silver"), BIOME])
    # 0.37.6 (Taran, 2026-12-03: "have the glowbell and blue glow mushrooms generate in patches"): by the floor, in the
    # blue band, the glowbells and the blue glow mushrooms grow together in patches with bare rock between them, where
    # they had stood one or two at a time (0.14.6, "more rare and in small groups"): each patch about 5 to 7 blocks
    # across, thickest in its middle, following its floor up and down a step (floor_patch), the two plants in clumps of
    # each (clumps), so one patch is mostly mushrooms, the next mostly glowbells, a third half of each with their edges
    # mingling. GLOW_PATCHES a chunk, most of whose spots miss the blue band's floor: in the test world (seed 8675309)
    # the nearest other patch lay a median 29 blocks off (15 to 84), a pool of light at a time along the rift's floor.
    glow = clumps(state(f"{MOD}:blue_glow_mushroom"), state(f"{MOD}:glowbell"), GLOW_CLUMPS, seed=361)
    feature("silver_fern_rift/glow_patches", "vegetal_decoration", RIFTS,
            floor_patch(glow, state(f"{MOD}:glowbell"), tries=GLOW_TRIES, xz=3, y=2),
            [count(GLOW_PATCHES), SQUARE, layer(up)] + floor() + [band("blue"), BIOME, LIFT])
    # 0.37.8 (Taran, 2026-12-04: "Can you also scatter a few stragglers between the clumps?"): a few lone glowbells and
    # blue glow mushrooms on the dark floor between the patches, one plant a try anywhere on the blue band's floor, so a
    # long look down the rift finds a lone light or two between its pools. Each is the plant its spot's clump would grow
    # (the patches' own clumps noise), so a straggler near a mushroom patch is most likely a mushroom. In the test world
    # (seed 8675309) GLOW_STRAGGLERS 3 put 58 lone plants by the 13 patches of 4 or more (8 before): a median 12 blocks
    # from the nearest patch plant, 14 within 6 blocks of one, 26 at 6 to 15, 26 farther along the floor.
    feature("silver_fern_rift/glow_stragglers", "vegetal_decoration", RIFTS,
            {"type": "minecraft:simple_block", "config": {"to_place": glow}},
            [count(GLOW_STRAGGLERS), SQUARE, layer(up)] + floor() + [band("blue"), BIOME, {
                "type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
                    AIR, {"type": "minecraft:would_survive", "state": state(f"{MOD}:glowbell")}]}}])
    # (0.31.0: never on a jellyfish cap's top, where a try's scan for the floor may stop)
    feature("ivory_root_cavern/lantern_fungi", "vegetal_decoration", HALLS,
            patch(simple("esoterra_depths:lantern_fungus"), state("esoterra_depths:lantern_fungus"), tries=12, xz=5, y=3,
                  not_on=[f"{MOD}:jellyfish_cap"]),
            [count(5), SQUARE, layer(up)] + floor() + [BIOME])
    feature("ivory_root_cavern/lantern_roots", "vegetal_decoration", ["ivory_root_cavern"],
            attach(simple("esoterra_depths:lantern_roots"), "ceiling", 32, f"#{MOD}:cave_rock", radius=6, height=3),
            [count(3), SQUARE, layer(up)] + ceiling() + [BIOME])
    # Glow lichen on the lake bed lights the Ivory Root Cavern's lake from below, as in its picture; with a shader the
    # water's surface otherwise mirrors the dark cave.
    feature("ivory_root_cavern/lake_lichen", "vegetal_decoration", HALLS,
            {"type": "minecraft:multiface_growth", "config": {
                "block": "minecraft:glow_lichen", "search_range": 4, "can_place_on_floor": True, "can_place_on_ceiling": False,
                "can_place_on_wall": True, "chance_of_spreading": 0.8, "can_be_placed_on": f"#{MOD}:cave_rock"}},
            [count(64), SQUARE, layer(up)] + floor(through=AIR_OR_WATER) + [IN_WATER, BIOME])
    # The lichen alone left the lake dark under the shader; pool pearls over its bed turn it turquoise from below.
    feature("ivory_root_cavern/pool_pearls", "vegetal_decoration", HALLS,
            attach(simple(f"{MOD}:pool_pearls"), "floor", 64, f"#{MOD}:cave_rock", radius=6, height=2, in_water=True),
            [count(32), SQUARE, layer(up)] + floor(through=AIR_OR_WATER) + [IN_WATER, BIOME])
    # Pool pearls light the root halls' and teal grottos' streams and pools turquoise, as in their pictures.
    feature("rootvaults/pool_pearls", "vegetal_decoration", rv,
            attach(simple(f"{MOD}:pool_pearls"), "floor", 32, f"#{MOD}:grotto_bed", radius=5, height=2, in_water=True),
            [count(32), SQUARE, layer(up)] + floor(through=AIR_OR_WATER) + [IN_WATER, looks(0, 1, cold=False), BIOME])
    # The halls' moss in patches, not a spatter of carpets (Taran, 0.14.0): a moss floor with a carpet here and there.
    # 0.24.6 (Taran, 2026-11-28: "replace about half of the moss in Ivory Root Caverns with limestone"; cards: moss islands
    # on limestone, anywhere in the halls, Create's limestone, carpets only on the moss): the patches are placed as
    # vanilla's vegetation_patch's were, as many and each as big (3 a chunk, half sides 3 to 6), shaped by noise instead of
    # squares, and half of each is limestone in rounded pieces 3 to 9 blocks across (SplitPatchFeature); carpets on one
    # moss block in seven.
    feature("ivory_root_cavern/moss", "vegetal_decoration", ["ivory_root_cavern"],
            {"type": f"{MOD}:split_patch", "config": {
                "replaceable": f"#{MOD}:cave_rock", "cover": simple("minecraft:moss_block"), "bare": LIMESTONE,
                "vegetation": simple("minecraft:moss_carpet"), "vegetation_chance": 0.15,
                "radius": uniform(3, 6), "vertical_range": 4, "bare_share": 0.5, "split_scale": 9.0}},
            [count(3), SQUARE, layer(up)] + floor() + [BIOME])
    # 0.21.7: beds of silver cattails in the shallows and on the banks of the rifts' streams and shelf ponds, to hide in
    # from the Skeins (CattailBedsFeature; Taran's cards: "By water in the rifts", two to three blocks tall, mixed),
    # before the floor plants take the banks; every chunk, and the feature finds the water from the plan.
    feature("deep_blue_rift/cattail_beds", "vegetal_decoration", ["deep_blue_rift"], {"type": f"{MOD}:cattail_beds", "config": {}}, [])
    # Under the rift's bridges a few short strands hang, 1 to 4 blocks (0.33.5; Taran: "Can you make the bridges in Deep
    # Blue Rifts look more natural and less messy?"; the card: "A few short strands"). Everywhere else in the rift its
    # vines hang where glow_gardens plans them (0.43.2), never under a bridge.
    feature("deep_blue_rift/bridge_vines", "vegetal_decoration", ["deep_blue_rift"],
            hanging_patch(hanging_column("esoterra_depths:blue_glow_vines_plant", "esoterra_depths:blue_glow_vines", 0, 3), tries=2, xz=2, y=1,
                          keep=[rift_bridge(True)]),
            [count(32), SQUARE, layer("blue_reaches")] + ceiling() + [BIOME, rift_bridge(True)])

    # ---- vegetation rework, part A: vines in clusters, floor plants. The new vines hang in patches (hanging_patch), so
    # their light comes in pockets with dim gaps between them.
    feature("rootvaults/weeping_ivy", "vegetal_decoration", rv,
            hanging_patch(hanging_column(f"{MOD}:weeping_ivy_plant", f"{MOD}:weeping_ivy", 2, 12), tries=10, xz=5, y=3),
            [count(18), SQUARE, layer(up)] + ceiling() + [BIOME])
    feature("rootvaults/azaleas", "vegetal_decoration", rv,
            patch(mix((simple("minecraft:azalea"), 3), (simple("minecraft:flowering_azalea"), 1)), state("minecraft:azalea"), tries=12, xz=5, y=2,
                  on=PLANT_FLOORS),
            [count(10), SQUARE, layer(up)] + floor() + [looks(2), BIOME])
    feature("silver_fern_rift/fronds", "vegetal_decoration", ["silver_fern_rift"],
            hanging_patch(hanging_column(f"{MOD}:silver_frond_plant", f"{MOD}:silver_frond", 1, 5), tries=8, xz=5, y=3),
            [count(28), SQUARE, layer(up)] + ceiling() + [band("silver"), BIOME])
    feature("silver_fern_rift/tall_ferns", "vegetal_decoration", ["silver_fern_rift"],
            patch(simple(f"{MOD}:tall_silver_fern"), state(f"{MOD}:tall_silver_fern"), tries=24, xz=6, y=3),
            [count(16), SQUARE, layer(up)] + floor() + [band("silver"), BIOME])
    feature("ivory_root_cavern/gold_threads", "vegetal_decoration", ["ivory_root_cavern"],
            hanging_patch(hanging_column(f"{MOD}:gold_threads_plant", f"{MOD}:gold_threads", 2, 7), tries=3, xz=4, y=2),
            [count(1), SQUARE, layer(up)] + ceiling() + [BIOME])
    # The stream at the bottom of the rift glows blue from its bed (deep_blue_rift.jpg); under a shader water is dark
    # unless something glows in it. Each try starts just above the layer's water table, looks down through the water
    # for the bed, and keeps only spots in the water. Lichen only since 0.43.2, as much as before; the sapphires that shared
    # the bed with it grow in clusters in the shallows and on the banks instead (glow_gardens).
    feature("deep_blue_rift/stream_glow", "vegetal_decoration", ["deep_blue_rift"],
            attach(simple(f"{MOD}:blue_lichen"), "floor", 20, f"#{MOD}:blue_rift_walls", radius=5, height=2, in_water=True),
            [count(16), SQUARE,
             {"type": "minecraft:height_range", "height": {"type": f"{MOD}:layer_height", "layer": "blue_reaches", "above_fluid": 0, "fallback": -258}}]
            + floor(steps=8, through=AIR_OR_WATER) + [IN_WATER, BIOME])

    # ---- vegetation rework, part B: the Wasteland gets a little heat-loving growth (the old Deep Gardens' plants, the
    # rest of part B, left the game in 0.26.2 and their last features in 0.28.8); the Obsidian Tubes none.
    basalt_floor = [layer("wasteland", above_water=True)] + floor() + [BIOME]
    feature("wasteland/cinder_blooms", "vegetal_decoration", ["wasteland"],
            patch(simple(f"{MOD}:cinder_bloom"), state(f"{MOD}:cinder_bloom"), tries=12, xz=5, y=2, on=f"#{MOD}:basalt_rock"),
            [scaled(24, BASALT_PLANTS * BASALT_FLOOR), SQUARE] + basalt_floor)
    # One ash-fern spot in four takes a cinder bloom (both need only a sturdy face below).
    feature("wasteland/ash_ferns", "vegetal_decoration", ["wasteland"],
            patch(mix((simple(f"{MOD}:ash_fern"), 3), (simple(f"{MOD}:cinder_bloom"), 1)), state(f"{MOD}:ash_fern"), tries=16, xz=6, y=3,
                  on=f"#{MOD}:basalt_rock"),
            [scaled(28, BASALT_PLANTS * BASALT_FLOOR), SQUARE] + basalt_floor)

    # ---- Upper Caves rework: the frozen Root Vaults (a cold cluster is frozen throughout: snowed in round its openings,
    # thawing further in, with plants only deep inside; since 0.20.1 snowed in all through, the plants in small frost moss
    # patches deep inside), the sinkholes (cold ones snowed in), the oasis hollows and the Frost Fern Grotto (since 0.20.1
    # sparse, and icier the deeper it lies: Palette.grottoIce). The entrances' features aim at their chambers (the grottos
    # focus); the grotto's at the whole of the pack's caves under the column, since the plant caves follow the ground (the
    # caves focus). The cold caves grow Immersive Weathering's frosty ferns, frost and icicles (Taran's ask for 0.4.1) and
    # the mod's blue frost moss.
    fz, sk, oa, fg = ["frozen_rootvaults"], ["sinkhole"], ["oasis_hollow"], ["frost_fern_grotto"]
    def caves(): return layer(up) | {"focus": "caves"}
    frost_rock = f"#{MOD}:frost_rock"
    IW = "immersive_weathering"
    FROST_MOSS, FROST_CARPET = f"{MOD}:frost_moss", f"{MOD}:frost_moss_carpet"
    FROST_FLOORS = PLANT_FLOORS + [FROST_MOSS, "minecraft:podzol", "minecraft:coarse_dirt", "minecraft:snow_block", "minecraft:gravel"]
    OASIS_FLOORS = ["minecraft:sand", "minecraft:red_sand", "minecraft:grass_block", "minecraft:dirt", "minecraft:coarse_dirt", "minecraft:moss_block"]
    SNOW = {"type": "minecraft:weighted_state_provider", "entries": [
        {"data": state("minecraft:snow", layers=1), "weight": 3}, {"data": state("minecraft:snow", layers=2), "weight": 1}]}
    snow = patch(SNOW, state("minecraft:snow", layers=1), tries=40, xz=6, y=3)
    # Deeper snow for the frozen Root Vaults, in bigger patches: one to three layers.
    DEEP_SNOW = {"type": "minecraft:weighted_state_provider", "entries": [
        {"data": state("minecraft:snow", layers=1), "weight": 3}, {"data": state("minecraft:snow", layers=2), "weight": 3},
        {"data": state("minecraft:snow", layers=3), "weight": 1}]}
    # (The ice sheets and rims over the cold caves' pools, from 0.4, gave way to the frozen water pass in 0.27.7:
    # cold_caves/frozen_water below.)
    # From a random point down through the air to the water's surface.
    water_top = [{"type": "minecraft:environment_scan", "direction_of_search": "down",
                  "target_condition": {"type": "minecraft:matching_fluids", "fluids": "minecraft:water"},
                  "allowed_search_condition": AIR, "max_steps": 32}]
    on_water = water_top + [{"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": 1}]
    # Packed and blue ice only: plain ice melts by a torch or a frostberry and would hang a water source in the air.
    giant_icicle = spike(mix((simple("minecraft:packed_ice"), 3), (simple("minecraft:blue_ice"), 1)), simple("minecraft:packed_ice"), (4, 9), (1.0, 2.0), 0.0)
    ICICLE_REACH = 14  # how far up and down each column of a cluster looks for its ceiling and floor
    def icicle_cluster(height, radius, thickness, density):
        """Immersive Weathering's icy caves: vanilla's dripstone clusters in ice, packed ice crusting the ceiling (and the
        floor, where it is stone) a block or a few thick, in patches, with icicles hanging from it and rising under them.
        Dry: no puddles. Only over stone and ice (its icicle_replaceable_blocks tag)."""
        return {"type": f"{IW}:icicle_cluster", "config": {
            "floor_to_ceiling_search_range": ICICLE_REACH, "height": uniform(*height), "radius": uniform(*radius),
            "max_stalagmite_stalactite_height_diff": 1, "height_deviation": 3, "icicle_block_layer_thickness": uniform(*thickness),
            "density": funiform(*density), "wetness": 0.0, "chance_of_icicle_column_at_max_distance_from_center": 0.1,
            "max_distance_from_edge_affecting_chance_of_icicle_column": 3, "max_distance_from_center_affecting_height_bias": 8}}
    def icy_around(radius):
        """Immersive Weathering's icicles melt and fall by day outside its icy biomes: keep a cluster's whole reach in
        them (BiomeAroundFilter), not only its centre, so none reaches into the lush cave beside a grotto or up into the
        surface biome over a frozen Root Vault. A cluster's columns find their ceilings and floors up to ICICLE_REACH - 1
        blocks above and below the spot; radius covers its widest."""
        reach = ICICLE_REACH - 1
        return {"type": f"{MOD}:biome_around", "biomes": f"#{IW}:icy", "radius": radius, "above": reach, "below": reach}
    frostberries = hanging_patch(hanging_column(f"{MOD}:frostberry_vine_plant", f"{MOD}:frostberry_vine", 1, 7), tries=8, xz=4, y=2)
    # 0.20.1 (Taran: "small patches of frost moss with ferns and flowers growing on them"): the cold caves' plants grow
    # only in small patches of frost moss, 3 to 7 blocks across and crowded with Immersive Weathering's frosty ferns and
    # grass (they grow only on dirt, frost moss included), the asters, and the snowbells, whose glow lights each patch.
    fern_survives = state(f"{IW}:frosty_fern")
    patch_plants = {"type": "minecraft:simple_block", "config": {"to_place": mix(
        (simple(f"{IW}:frosty_fern"), 5), (simple(f"{IW}:frosty_grass"), 2), (simple(f"{MOD}:frost_aster"), 3), (simple(f"{MOD}:snowbell"), 3))}}
    def frost_moss_patch(surface, vegetation, chance, xz):
        """A patch of frost moss over the floor (or ceiling) round a spot, over rock, soil, snow and packed ice alike
        (esoterra_depths:frost_moss_ground), with plants on this share of it."""
        return {"type": "minecraft:vegetation_patch", "config": {
            "replaceable": f"#{MOD}:frost_moss_ground", "ground_state": simple(FROST_MOSS),
            "vegetation_feature": {"feature": vegetation, "placement": []},
            "surface": surface, "depth": 1 if surface == "floor" else uniform(1, 2), "extra_bottom_block_chance": 0.0, "vertical_range": 5,
            "vegetation_chance": chance, "xz_radius": xz, "extra_edge_column_chance": 0.5}}
    # Snow lies on the floors but not on the moss patches, which are placed first.
    NOT_ON_MOSS = {"type": "minecraft:not", "predicate": {"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": [FROST_MOSS]}}
    def snow_patch(provider, tries, xz, y):
        p = patch(provider, state("minecraft:snow", layers=1), tries=tries, xz=xz, y=y)
        p["config"]["feature"]["placement"][0]["predicate"]["predicates"].append(NOT_ON_MOSS)
        return p
    def lily_pads(n, cold_filter):
        return ([count(n), SQUARE, layer(up)] + on_water + cold_filter + [BIOME])
    # The frozen Root Vaults' parts, by distance past the snowy zone round the openings (Entrances.chill).
    VAULT_LOOKS = (HALL, TEAL, RAVINE)
    def snowy(reach=0): return looks(*VAULT_LOOKS, max_chill=reach)
    def thawed(reach=THAW): return looks(*VAULT_LOOKS, min_chill=reach)

    # Ice first, before anything grows on the rock. The Frost Fern Grotto's ice columns grow from noise (0.20.7, Taran:
    # "Make ice columns procedurally generated instead of structures"; IceColumnsFeature, IceColumns): once per chunk,
    # first of all, over the caves as the terrain left them, in groves of joined columns, broken spikes over stumps and
    # fused masses that come thicker the deeper; they took the place of 0.14.0's columns placed one by one and of the
    # grotto's giant icicles. Then the frozen Root Vaults' giant icicles from the frozen ceilings by the openings, and
    # Immersive Weathering's icicle clusters. The grotto's ice is its icy caves' (Taran: one sheet of ice over the
    # ceiling looked odd), more of it the deeper (0.20.1: grotto_ice). Since 0.20.1 the frozen Root Vaults' icicle
    # clusters hang all through them, not only near the openings (Taran: "There still should be ice in the cold Root
    # Vaults too").
    feature("frost_fern_grotto/ice_columns", "local_modifications", fg, {"type": f"{MOD}:ice_columns", "config": {}}, [])
    feature("frozen_rootvaults/giant_icicles", "local_modifications", fz, giant_icicle,
            [PLANNED, count(3), SQUARE, layer(up)] + ceiling(offset=0) + [snowy(2), BIOME])
    feature("frozen_rootvaults/icicle_clusters", "local_modifications", fz, icicle_cluster((1, 4), (2, 5), (1, 2), (0.3, 0.6)),
            [count(12), SQUARE, layer(up)] + ceiling() + [BIOME, icy_around(6)])
    feature("frost_fern_grotto/icicle_clusters", "local_modifications", fg, icicle_cluster((2, 6), (3, 6), (1, 3), (0.3, 0.7)),
            [count(28), SQUARE, caves()] + ceiling() + [grotto_ice(0.45, 1), BIOME, icy_around(7)])
    # Deep inside a frozen cluster, terraced pools like the root halls', rimmed with limestone and frost moss (a feature
    # below freezes their water over).
    feature("frozen_rootvaults/pools", "local_modifications", fz,
            pools(mix((LIMESTONE, 3), (simple(FROST_MOSS), 1)), mix((simple("minecraft:clay"), 2), (simple("minecraft:gravel"), 1)), 6),
            [PLANNED, count(2), SQUARE, layer(up)] + floor() + [looks(HALL, TEAL, min_chill=THAW // 2), BIOME])

    # Frost on the rock, snow on the floors, ice over the still water. Hoarfrost near the surface (the frozen Root Vaults
    # and the cold sinkholes) and Immersive Weathering's frost in the grotto, each in a few round patches, every face
    # inside one covered, instead of a splatter (Taran, 0.14.0). Since 0.20.1 the frozen Root Vaults are snowed in all
    # through (Taran: "Make the Rootvaults more snowy"), their hoarfrost and frozen pools too, and deep inside, where they
    # thaw, their plants grow in small frost moss patches like the grotto's (placed before the snow, which keeps off them).
    # Since 0.38.8 the snow comes before the hoarfrost, which grows into the snow at a wall's foot and keeps it (Taran:
    # "let it be in the same block as snow"; before, the frost took those blocks first and the floor along every frosty
    # wall was bare).
    feature("frozen_rootvaults/moss_patches", "underground_decoration", fz, frost_moss_patch("floor", patch_plants, 0.6, uniform(2, 3)),
            [count(8), SQUARE, layer(up)] + floor() + [thawed(), BIOME])
    feature("frozen_rootvaults/snow", "underground_decoration", fz, snow_patch(DEEP_SNOW, tries=64, xz=7, y=3),
            [count(32), SQUARE, layer(up)] + floor() + [BIOME])
    feature("frozen_rootvaults/hoarfrost", "underground_decoration", fz,
            attach(simple(f"{MOD}:hoarfrost"), "walls_ceiling", 96, frost_rock, radius=6, height=4, patch=True, on_snow=True),
            [count(4), SQUARE, layer(up), BIOME])
    feature("sinkhole/moss", "underground_decoration", sk, "minecraft:moss_patch",
            [count(6), SQUARE, layer(up)] + floor() + [looks(SINKHOLE, cold=False), BIOME])
    # 0.18.6: about half the sinkholes are hung thick with Immersive Weathering's ivy down their walls and the rest keep
    # bare rock, so no two pits look alike (Taran: the same thing in every pit would make them cookie-cutter).
    feature("sinkhole/ivy", "underground_decoration", sk,
            attach(simple("immersive_weathering:ivy"), "walls", 64, f"#{MOD}:cave_rock", radius=7, height=7),
            [count(14), SQUARE, pit_trait("ivy", hi=0.5), layer(up), looks(SINKHOLE, cold=False), BIOME])
    # the cold pits' snow, then their hoarfrost, which grows into it (0.38.8, as the frozen Root Vaults')
    feature("sinkhole/snow", "underground_decoration", sk, snow,
            [count(16), SQUARE, layer(up)] + floor() + [looks(SINKHOLE, cold=True), BIOME])
    feature("sinkhole/hoarfrost", "underground_decoration", sk,
            attach(simple(f"{MOD}:hoarfrost"), "walls_ceiling", 96, frost_rock, radius=6, height=4, patch=True, on_snow=True),
            [count(2), SQUARE, layer(up), looks(SINKHOLE, cold=True), BIOME])
    # The Frost Fern Grotto (frost_fern_grotto.png, the picture Taran gave), since 0.20.1 sparser and icier the deeper
    # it lies (Taran: "less plant life ... small patches of frost moss with ferns and flowers ... without the blue
    # glowberry vines ... the deeper caves more icy"): small frost moss patches crowded with frosty ferns, asters and
    # glowing snowbells, fewer of them deeper; frost over the rock near the top; snow on the floors; icy-cave ice on the
    # ceilings; ice crusting the deep walls (no glow since 0.20.7, no rime lichen since 0.14.0, no frostberries since
    # 0.20.1); and the picture's dark speckled deepslate in patches on the walls (placed through the grotto's caves and
    # the rock round them, so a patch shows where it cuts a wall), from the old floor up to under the highest grotto.
    # Its lakes and falls freeze at the end (0.27.7, cold_caves/frozen_water).
    for name, block, size, n in (("deepslate_patches", "minecraft:deepslate", 40, 6), ("cobbled_patches", "minecraft:cobbled_deepslate", 24, 3)):
        feature(f"frost_fern_grotto/{name}", "underground_ores", fg,
                {"type": "minecraft:ore", "config": {
                    "targets": [{"target": {"predicate_type": "minecraft:tag_match", "tag": "minecraft:stone_ore_replaceables"},
                                 "state": {"Name": block}}],
                    "size": size, "discard_chance_on_air_exposure": 0.0}},
                [count(n), SQUARE, caves(), BIOME])
    # The moss patches: about one every 15 to 20 blocks of floor near the top, a third as many deep down.
    feature("frost_fern_grotto/moss_patches", "underground_decoration", fg, frost_moss_patch("floor", patch_plants, 0.65, uniform(2, 3)),
            [count(20), SQUARE, caves()] + floor() + [grotto_ice(1, 0.3), BIOME])
    feature("frost_fern_grotto/frost", "underground_decoration", fg,
            attach(simple(f"{IW}:frost"), "walls_ceiling", 96, frost_rock, radius=6, height=5, patch=True),
            [count(6), SQUARE, caves(), grotto_ice(1, 0.3), BIOME])
    # Ice over the deep walls and the undersides of ledges and ceilings, in patches, packed ice specked with blue
    # (IceCrustFeature, Palette.grottoIceBlock; its glowing veins left with the glow ice in 0.20.7): none near the top.
    feature("frost_fern_grotto/ice_crust", "underground_decoration", fg,
            {"type": f"{MOD}:ice_crust", "config": {"radius": 6, "height": 5, "on": f"#{MOD}:ice_crust_rock"}},
            [count(30), SQUARE, caves(), grotto_ice(0, 1), BIOME])
    feature("frost_fern_grotto/snow", "underground_decoration", fg, snow_patch(SNOW, tries=20, xz=5, y=2),
            [count(14), SQUARE, caves()] + floor() + [BIOME])
    # (0.27.7: its water freezes whole, lakes and falls, in the frozen water pass: cold_caves/frozen_water below.)

    # Plants: frostberries deep inside the frozen Root Vaults (since 0.20.1 there alone: Taran picked keeping them there,
    # where runes still burst them, and none in the grotto; the vaults' other plants grow on their moss patches); grass
    # and flowers in the sinkholes' daylight, palms and lilies round the oases' pools. A vault opens into the grotto
    # under it in places, its ceiling cells over the grotto's hall: no frostberries where the grotto is in sight within
    # 20 blocks (OutOfSightFilter; the first test pictures showed them hanging over the grotto), which leaves about two
    # in three where vault and grotto mingle (as many tries as before).
    NO_GROTTO_IN_SIGHT = {"type": f"{MOD}:out_of_sight", "biomes": f"#{MOD}:frost_fern_grotto", "reach": 20}
    feature("frozen_rootvaults/frostberries", "vegetal_decoration", fz, frostberries,
            [count(5), SQUARE, layer(up)] + ceiling() + [thawed(), BIOME, NO_GROTTO_IN_SIGHT])
    feature("sinkhole/trailing_grass", "vegetal_decoration", sk,
            hanging_patch(hanging_column(f"{MOD}:trailing_grass_plant", f"{MOD}:trailing_grass", 1, 7), tries=10, xz=5, y=3),
            [count(24), SQUARE, layer(up)] + ceiling() + [looks(SINKHOLE, cold=False), BIOME])
    feature("sinkhole/plants", "vegetal_decoration", sk,
            patch({"type": "minecraft:weighted_state_provider", "entries": [
                {"data": state("minecraft:grass"), "weight": 8}, {"data": state("minecraft:fern"), "weight": 3},
                {"data": state("minecraft:tall_grass", half="lower"), "weight": 2}, {"data": state("minecraft:dandelion"), "weight": 1},
                {"data": state("minecraft:poppy"), "weight": 1}, {"data": state("minecraft:oxeye_daisy"), "weight": 1},
                {"data": state("minecraft:cornflower"), "weight": 1}]},
                state("minecraft:grass"), tries=40, xz=6, y=3, on=PLANT_FLOORS + ["minecraft:grass_block"]),
            [count(30), SQUARE, layer(up)] + floor() + [looks(SINKHOLE, cold=False), BIOME])
    # (No icicles in the cold sinkholes: Immersive Weathering's melt by day outside its icy biomes, and the sinkhole
    # biome is shared with the warm ones.)
    feature("sinkhole/cold_plants", "vegetal_decoration", sk,
            patch(mix((simple(f"{IW}:frosty_fern"), 3), (simple(f"{IW}:frosty_grass"), 3), (simple(f"{MOD}:frost_aster"), 1)), fern_survives,
                  tries=24, xz=6, y=3, on=FROST_FLOORS + ["minecraft:grass_block"]),
            [count(12), SQUARE, layer(up)] + floor() + [looks(SINKHOLE, cold=True), BIOME])
    feature("sinkhole/cave_vines", "vegetal_decoration", sk, berry_vines(1, 5, 0.3),
            [count(8), SQUARE, layer(up)] + ceiling() + [looks(SINKHOLE, cold=False), BIOME])
    feature("sinkhole/lily_pads", "vegetal_decoration", sk,
            patch(simple("minecraft:lily_pad"), state("minecraft:lily_pad"), tries=12, xz=4, y=1), lily_pads(4, [looks(SINKHOLE, cold=False)]))
    # 0.39.2: big lily pads (BigLilyPadsFeature) among them, over two by two blocks of open water
    feature("sinkhole/big_lily_pads", "vegetal_decoration", sk, {"type": f"{MOD}:big_lily_pads", "config": {}},
            lily_pads(2, [looks(SINKHOLE, cold=False)]))
    feature("sinkhole/sugar_cane", "vegetal_decoration", sk,
            patch(simple("minecraft:sugar_cane"), state("minecraft:sugar_cane"), tries=24, xz=5, y=2),
            [count(4), SQUARE, layer(up)] + floor() + [looks(SINKHOLE, cold=False), BIOME])
    feature("oasis_hollow/palms", "vegetal_decoration", oa,
            patch(simple(f"{MOD}:fan_palm"), state(f"{MOD}:fan_palm"), tries=12, xz=6, y=2, on=OASIS_FLOORS),
            [count(8), SQUARE, layer(up)] + floor() + [BIOME])
    feature("oasis_hollow/grass", "vegetal_decoration", oa,
            patch(simple(f"{MOD}:oasis_grass"), state(f"{MOD}:oasis_grass"), tries=32, xz=6, y=2, on=OASIS_FLOORS),
            [count(20), SQUARE, layer(up)] + floor() + [BIOME])
    feature("oasis_hollow/lilies", "vegetal_decoration", oa,
            patch(simple(f"{MOD}:dune_lily"), state(f"{MOD}:dune_lily"), tries=10, xz=5, y=2, on=OASIS_FLOORS),
            [count(6), SQUARE, layer(up)] + floor() + [BIOME])
    feature("oasis_hollow/dead_bushes", "vegetal_decoration", oa,
            patch(simple("minecraft:dead_bush"), state("minecraft:dead_bush"), tries=8, xz=6, y=2, on=["minecraft:sand", "minecraft:red_sand"]),
            [count(6), SQUARE, layer(up)] + floor() + [BIOME])
    feature("oasis_hollow/sugar_cane", "vegetal_decoration", oa,
            patch(simple("minecraft:sugar_cane"), state("minecraft:sugar_cane"), tries=24, xz=5, y=2),
            [count(6), SQUARE, layer(up)] + floor() + [BIOME])
    feature("oasis_hollow/lily_pads", "vegetal_decoration", oa,
            patch(simple("minecraft:lily_pad"), state("minecraft:lily_pad"), tries=10, xz=4, y=1), lily_pads(3, []))
    feature("oasis_hollow/big_lily_pads", "vegetal_decoration", oa, {"type": f"{MOD}:big_lily_pads", "config": {}}, lily_pads(1, []))
    feature("oasis_hollow/trailing_grass", "vegetal_decoration", oa,
            hanging_patch(hanging_column(f"{MOD}:trailing_grass_plant", f"{MOD}:trailing_grass", 1, 5), tries=8, xz=4, y=2),
            [count(6), SQUARE, layer(up)] + ceiling() + [BIOME])
    # The oasis pool glows turquoise from its bed, like the Root Vaults' streams.
    feature("oasis_hollow/pool_pearls", "vegetal_decoration", oa,
            attach(simple(f"{MOD}:pool_pearls"), "floor", 24, f"#{MOD}:grotto_bed", radius=5, height=2, in_water=True),
            [count(12), SQUARE, layer(up)] + floor(through=AIR_OR_WATER) + [IN_WATER, BIOME])
    # Immersive Weathering's icicles standing on the floors, one to three tall, in small clusters, so the grotto looks
    # cold underfoot too (Taran, 0.14.0); more of them deeper (0.20.1). (The grotto's ferns and flowers grow on its moss
    # patches since 0.20.1, and its frostberries are gone.)
    feature("frost_fern_grotto/floor_icicles", "vegetal_decoration", fg,
            {"type": f"{MOD}:pointed_patch", "config": {"state": simple(f"{IW}:icicle"), "tries": 14, "radius": 5, "height": uniform(1, 3), "up": True}},
            [count(10), SQUARE, caves()] + floor() + [grotto_ice(0.4, 1), BIOME])

    # ---- 0.5: the Basalt Galleries and the Ash Hollows. The Galleries are lifeless: no plant, lichen, vine, moss or
    # creature in any of their biomes (their rock is their only climb since 0.8.0), and brightly lit by rock and
    # lava alone: lava falls from the vaults and down the cliffs, lava pools on the terraces, the lava sea, magma, and the
    # palette's ember crust and crying obsidian (Palette.shell). Their halls are 60 to 110 across and 60 to 100 tall, where
    # a try that scans at most 32 blocks for a floor or a vault mostly misses: their features aim with span()
    # (OpenSpanPlacement), which reads the column for its tall runs of air, floors and vaults alike. So most tries that
    # fall in a hall find a place, and the counts are per chunk of hall, mostly rarities: a hall 100 across (about 40
    # chunks) gets about 10 lava pools, 6 clusters of columns on its floor, 13 hanging from its vault and 4 great ones.
    # Lava falls are the exception: a fall's source must be sealed by rock, which the halls' rough vaults and terraced,
    # undercut cliffs give at only some spots, so their counts are set from the share of tries that place (below).
    gal = "basalt_galleries"
    # all but the Obsidian Tubes, the refuge; the metal reefs (0.47.0) are halls like the others, with their lava, but no
    # basalt columns hanging before their banded walls
    halls = ["basalt_galleries", "caldera", "causeway", "scoria_canyons"] + METAL_REEFS
    hall_rock = f"#{MOD}:basalt_rock"
    def hall(anchor, min_span, *offset):
        """span() in the Galleries, then the origin moved up or down by uniform(*offset), off the vault or the floor."""
        out = [span(gal, anchor, min_span)]
        if offset:
            out.append({"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": uniform(*offset)})
        return out
    # Lava pools on the halls' terraces and the Causeway's column tops, their rims flush with the floor: natural rims of
    # smooth basalt and basalt (0.5.1: no polished blackstone; 0.20.4, Taran: "Blackstone could be replaced with smooth
    # basalt"), rarer than 0.5.0's (rivers and lakes now form wherever the floor dips under the table, and the falls make
    # their own pools). 0.30.1 (Taran: "Can you fix all the lava pools in the lower Galleries having the same shape?"):
    # every pool its own outline, from puddles to pools about 20 across (sizes 2 to 9: a third under 25 blocks, a quarter
    # over 120; lobed ponds, short winding flows, puddles beside them, islands in the big ones), settled onto the open
    # floor beside its try. Until then every pool was the disc of radius 5, a 7 x 7 square with a nub mid-side (53
    # blocks). Still one try in 3 chunks: on a flat floor a pool now holds 78 blocks on average, but the big ones lose
    # more to the terraces' steps, so the halls hold about as much lava as before (113 % on the test boxes, in three
    # quarters as many pools; one try in 4 left 81 %).
    feature("basalt_galleries/lava_pools", "local_modifications", halls,
            pools(mix((simple("minecraft:smooth_basalt"), 3), (simple("minecraft:basalt", axis="y"), 2)),
                  simple("minecraft:magma_block"), 9, lava=True, least=2),
            [rarity(3), SQUARE] + hall("floor", 6) + [BIOME])
    # 0.5.1: the standing columns, the hanging clusters and the Caldera's cones come from the Galleries' field (column
    # cells, hanging-cluster noise, cone cells), so basalt_galleries/columns, great_hanging_columns and caldera/vent_cones
    # are gone. The short hanging columns stay as dressing: ragged ends of single columns, longest in a cluster's middle,
    # under the vaults and the field's clusters, basalt only.
    feature("basalt_galleries/hanging_columns", "local_modifications", [b for b in halls if b not in METAL_REEFS],
            {"type": f"{MOD}:column_cluster", "config": {
                "block": simple("minecraft:basalt", axis="y"),
                "radius": 4, "count": 16, "height": uniform(2, 8), "hang_chance": 1.0}},
            [rarity(4), SQUARE] + hall("ceiling", 16, -5, -1) + [BIOME])
    # The Ash Hollows, the Wasteland's refuge: bare and pale (Palette.shell), a still lava pool and a few amber shards
    # (crystal) their only light.
    # 0.30.1: each pool its own outline, 2 to 3 in size (until then the disc of radius 3, a 3 x 3 square with a nub
    # mid-side, 13 blocks; now 15 on average).
    feature("ash_hollows/lava_pool", "local_modifications", ["ash_hollows"],
            pools(mix((simple("minecraft:smooth_basalt"), 2), (simple("minecraft:tuff"), 1)), simple("minecraft:magma_block"), 3, lava=True, least=2),
            [count(3), SQUARE, layer("wasteland", above_water=True)] + floor() + [BIOME])
    # 0.29.9: and patches of dead coral on their floors, the bones of an old reef (dead_coral), before the shards.
    feature("ash_hollows/dead_coral", "underground_decoration", ["ash_hollows"], dead_coral(),
            [count(2), SQUARE, layer("wasteland", above_water=True), BIOME])
    feature("ash_hollows/amber_shards", "underground_decoration", ["ash_hollows"],
            attach(simple(f"{MOD}:amber_shard"), "any", 8, f"#{MOD}:cave_rock", radius=5, height=4),
            [count(2), SQUARE, layer("wasteland", above_water=True), BIOME])
    # Lava falls: a few big ones, from the high vaults straight down into the halls, every one ending in lava, in the lava
    # sea, a pool or its own sump, none pouring onto a walk, onto a way down from the Wasteland or in front of its head or
    # its hole (FluidFallFeature, Walkway). 0.8.0 fix round (the pack run: 1557 falls in 2400 chunks from tries per chunk,
    # 3 from the vaults, 6 at the cliffs and 12 in the Caldera, standing side by side as curtains and forests of orange
    # poles that hid the halls' long views; Taran's picture has a handful of falls in a whole cavern): the falls pour only
    # at spaced sites (FallSites), at least 28 blocks apart and packed at random, not on a grid, and in the Caldera only
    # on its lake's rim, from 0.42 to 0.62 of the patch's radius (the lake reaches 0.5, its lava a little past it), so its
    # falls ring the lake and none hides the crater. A fall tries 32 spots up to 3 columns round its site and keeps every
    # block 24 or more nearer its own site than any other, so no two falls come within 24 blocks of each other. Each is
    # one curtain of 2 to 5 sources side by side along the vault's rock, never a lone thread (min_width). The cliff falls
    # are gone: kept that near their sites they found a wall within reach at one site in fifty. On the pack run's region
    # (GalleriesDecor, the emulation the tests use): 221 falls where the old tries placed 2925 (2606 as fallcount.py
    # counts them; the pack counted 1557), at most 12 in a 128-block square (133 before), the nearest other fall 25
    # blocks away at the least and 31 at the median (5 before); 172 two wide, 43 three, 6 four. Fix round 2 (the land
    # run: spaced evenly through the halls' middles, the falls stood in rows, colonnades of tall poles down the Causeway
    # and the Scoria Canyons, 11 to 19 in a camera's view): outside the Caldera a kept site holds a fall only by a wall
    # or under a hanging mass (anchor: GalleriesField.fallAnchor, a closed column, a hanging cluster 8 rows deep or a
    # floor 12 rows over or under the site's within 8 blocks, or a cluster over the site), so the falls pour down the
    # halls' sides, off the masses and over the ledges' edges, some ending on a ledge, and a hall's middle stays clear;
    # the sites stand 44 apart; a fall is 1 to 3 sources wide, as many as the rock lets pour of the 2 or 3 it tries. On
    # the pack run's region (GalleriesDecor, 600 views from random standing places, FOV 70, 192 blocks, the falls seen
    # past no rock): 53 falls where the data before placed 221 (the land run's world held 178), 30 one source wide, 20
    # two and 3 three, at most 3 seen in 95 views of 100 and 4 in 99 (one long view across a hall sees 7); the
    # Causeway's 190-block square holds 4, not 18.
    # Sites 40 apart left 66 falls, 4 in 95 views of 100 and 6 in the worst of the tests' 400.
    # The Caldera's falls ring its lake on their own sites: its ring (0.42 to 0.62 of the patch's radius) lies far inside
    # the patch and the halls' sites outside it, so the two sets never meet; at 44 the ring of the pack region's
    # south-west Caldera held 2 falls where it held 3 or more.
    # Fix round 3 (judge3: 37 of the pack region's 50 falls were one source wide, every fall a thin straight line from the
    # vault, none pouring from a hanging mass, and the Caldera's rim views showed five or six at once):
    # - a fall is one curtain of 2 or more sources (min_width 2: no lone thread) of the 3 to 5 it tries, as many as the
    #   rock lets pour: on the pack region (GalleriesDecor) 32 two wide, 6 three and 2 four of 40 falls;
    # - a site with no mass over it but one within the anchor's reach pours from under that mass (aim: its try comes in
    #   at the column under the deepest cluster by it whose underside stands 24 rows or more over the floor, as the try's
    #   own span asks), so 12 of the 40 pour from a mass's underside (31 of 73 over a 976 x 1088 box round both
    #   Calderas, where 18 of 94 did); every fall keeps to its own chunk as well (FluidFallFeature), which with the
    #   curtains leaves 40 falls where 51 poured;
    # - the Caldera's own sites stand 72 apart (40 before; the look agent proposed 56) and count only the rim's
    #   candidates (rim_only), so its packing no longer reads the halls' candidates: at 56 views from the Caldera still
    #   saw 5 or 6 falls (6 of 400 views round both of the region's Calderas), at 64 too; at 72 one view of 400 sees 5, one
    #   rim fall and four hall falls 110 to 182 blocks off across the second Caldera's lake, and the main Caldera's rim
    #   holds 3 falls, the second's 2. With the halls' candidates counted, a chunk's sites took 44 ms to find at 56 on a
    #   cold cache (1.3 at 40): chains of rising priority ran out through them the further the wider the spacing.
    gal_falls = {"salt": 1, "grid": 8, "spacing": 44, "keep": 24, "ring_min": 0.42, "ring_max": 0.62, "anchor": 8, "aim": 24}
    cal_falls = {"salt": 1, "grid": 8, "spacing": 72, "keep": 24, "ring_min": 0.42, "ring_max": 0.62, "rim_only": True}
    fall_halls = ["basalt_galleries", "causeway", "scoria_canyons"] + METAL_REEFS
    feature("basalt_galleries/vault_falls", "fluid_springs", fall_halls,
            fall("minecraft:lava", 16, (3, 5), rock=hall_rock, mode="ceiling", tries=32, spread=3, sites=gal_falls, min_width=2),
            [fall_sites(gal_falls)] + hall("ceiling", 24) + [BIOME])
    feature("caldera/lava_falls", "fluid_springs", ["caldera"],
            fall("minecraft:lava", 16, (3, 5), rock=hall_rock, mode="ceiling", tries=32, spread=3, sites=cal_falls, min_width=2),
            [fall_sites(cal_falls)] + hall("ceiling", 24) + [BIOME])

    # ---- top layer: roots of the trees above, once the chunk's trees have grown; the way down is kept open after
    # everything else. The roots take the wood of the trees over them (match_trees): oak, birch, spruce, jungle, dark
    # oak, cherry, or mangrove roots under a mangrove swamp.
    def roots(length, column_chance, branches):
        return {"type": f"{MOD}:ceiling_roots", "config": {
            "log": state("minecraft:oak_log", axis="y"), "dirt": state("minecraft:rooted_dirt"), "hanging": state("minecraft:hanging_roots"),
            "length": length, "match_trees": True, "column_chance": column_chance, "branches": branches}}
    feature("rootvaults/ceiling_roots", "top_layer_modification", rv + ["frozen_rootvaults"], roots(uniform(3, 14), 0.25, uniform(0, 2)),
            [PLANNED, count(8), SQUARE, layer(up)] + ceiling() + [BIOME])
    feature("rootvaults/tree_roots", "top_layer_modification", rv + ["frozen_rootvaults"], roots(uniform(4, 16), 0.3, uniform(1, 3)),
            [{"type": f"{MOD}:under_trees", "chance": 0.7}, BIOME])
    # 0.27.7 (Taran: "Can you make it so that lakes and waterfalls in ice caves are frozen?"): the cold caves' water
    # freezes, once everything else has grown in the chunk (FrozenWaterFeature, FrozenWater): the top of every lake and
    # pool to clear ice with the water left under it (packed ice in patches along the shore), and every fall, spring and
    # spill to a clear ice that never melts, frozen where its water would have run, rimed and hung with icicles, an ice
    # cone where it lands. Once per chunk; it finds the cold caves' water itself (the grotto, the frozen Root Vaults and
    # the sinkholes under snowy ground), so it takes no placement.
    feature("cold_caves/frozen_water", "top_layer_modification", fg + fz + sk, {"type": f"{MOD}:frozen_water", "config": {}}, [])
    # The network's climbs get their vines, and the Blue Reaches' lips their shelf vines (section 10 of the network
    # design), once everything else has grown; then the ways are opened (open_way never removes a climbable block).
    network = [b for b in DEEP if b not in VENT_FIELD]
    feature("climb_vines", "top_layer_modification", network, {"type": f"{MOD}:climb_vines", "config": {}}, [])
    feature("shelf_vines", "top_layer_modification", ["deep_blue_rift"], {"type": f"{MOD}:shelf_vines", "config": {}}, [])
    feature("open_way", "top_layer_modification", network, {"type": f"{MOD}:open_way", "config": {}}, [])
    # The Deep Blue Rift's glow gardens (GlowGardensFeature, GlowGardens; 0.43.2; Taran, 2026-12-22: "Place patches of the
    # glowing plants in places where they complement the terrain", "Have sapphire only generate near water or in its
    # geodes"): its mushrooms, glowbells and pagodas in gardens round the ponds, along the streams, at the foot of the
    # walls and on the ledges' lips, lichen on the walls round them, vines from the edges over them and sapphire at the
    # water's edge. In place of six features that strewed each of them over the rift at random. Once per chunk, right after
    # the ways are opened, so it plants on the ground the chunk ends up with; it reads the rock round it, so no placement.
    feature("deep_blue_rift/glow_gardens", "top_layer_modification", ["deep_blue_rift"], {"type": f"{MOD}:glow_gardens", "config": {}}, [])
    # The Mossback lairs on the den gates' upper landings (DenLairFeature): each den, and the bones and scraps within 30
    # blocks of it, once the ways are open. Band 1 is the Deep Blue Rift under every column, so this reaches every
    # chunk, and the feature works out from the plan which chunks hold a lair.
    feature("den_lair", "top_layer_modification", ["deep_blue_rift"], {"type": f"{MOD}:den_lair", "config": {}}, [])
    # The Mossbacks of the den gates' hunting grounds out in the Upper Caves (MossbackGroundsFeature, 0.38.4): each
    # ground's roamer set down as the chunk holding the ground's middle is made (in it or one of the eight round it),
    # after the den lairs; every chunk, as for the den lairs, and the feature works out from the plan which chunks hold
    # a ground's middle.
    feature("mossback_grounds", "top_layer_modification", ["deep_blue_rift"], {"type": f"{MOD}:mossback_grounds", "config": {}}, [])
    # The Blue Reaches' Skeins (SkeinsFeature, 0.17.0): set down as each chunk is made, last, so they lie on the rock
    # the chunk ends up with and are there before anyone comes; every chunk, as for the den lairs, and the feature rolls
    # which chunks are a Skein's home.
    feature("skeins", "top_layer_modification", ["deep_blue_rift"], {"type": f"{MOD}:skeins", "config": {}}, [])
    # The Blue Reaches' firefly swarms (FirefliesFeature, 0.19.2): set down as each chunk is made, after the Skeins, so
    # they rest on the rock and by the water and glowbells the chunk ends up with; every chunk, and the feature rolls
    # which of its spots are a swarm's home.
    feature("fireflies", "top_layer_modification", ["deep_blue_rift"], {"type": f"{MOD}:fireflies", "config": {}}, [])
    # The Deep Gardens' stilt mantis herds (StiltMantisesFeature, 0.20.0): set down as each chunk is made, last, on the
    # floors the chunk ends up with; every vent field chunk, and the feature works out from the field's plan
    # (MantisHerds) which chunks hold a herd's home.
    feature("stilt_mantises", "top_layer_modification", VENT_FIELD, {"type": f"{MOD}:stilt_mantises", "config": {}}, [])
    # The Deep Gardens' chimney lurkers (ChimneyLurkersFeature, 0.21.0): set down as each chunk is made, after the
    # mantises, each in the mouth of its vent (about half the live vents); every vent field chunk, and the feature works
    # out from the field's plan which vents' tops stand in the chunk.
    feature("chimney_lurkers", "top_layer_modification", VENT_FIELD, {"type": f"{MOD}:chimney_lurkers", "config": {}}, [])
    # The Wasteland's ember urchins (EmberUrchinsFeature, 0.23.7): set down as each chunk is made, last, over the floors
    # of its tunnels and caves (never the Ash Hollows), about one to every hundred blocks of tunnel; every Wasteland
    # chunk, and the feature picks a column in each quarter of it and rolls each floor down it by the way's width.
    feature("ember_urchins", "top_layer_modification", ["wasteland"], {"type": f"{MOD}:ember_urchins", "config": {}}, [])
    # 0.23.1: the rune stones (Taran: "Put the Galleries runes in the ruins, the Gardens runes in vents, the Reaches runes
    # in ponds and ancient cities, and the Upper Caves runes in strongholds"). One vent in eight with a way into its sunken
    # chamber hides a Deep Gardens stone in the chamber's wall (RuneStoneVentsFeature), and one pond in three on the
    # rifts' shelves a Blue Reaches stone in its bed (RuneStonePondsFeature), each set last in its chunks, read from the
    # blocks. The ruins' stones are laid with the ruins (GalleriesRuinsFeature), the cities' and strongholds' with them.
    feature("rune_stones_vents", "top_layer_modification", VENT_FIELD, {"type": f"{MOD}:rune_stones_vents", "config": {}}, [])
    feature("rune_stones_ponds", "top_layer_modification", ["deep_blue_rift"], {"type": f"{MOD}:rune_stones_ponds", "config": {}}, [])
    # The lava's pockets given back in the bottom two layers (LavaPocketsFeature; fix round 3 after the 0.8.0 pack runs):
    # the pack's Terrain Slabs lays its slabs at underground_structures into any spot a body can pass, lava too, and
    # waterlogs every slab whose spot holds a fluid, so each 1 x 1 dip of the Wasteland's lava table (117 in the pack run's
    # region) and a fall's sump poured into a chunk before that chunk's own slab pass (9) held a slab full of water beside
    # lava. Once per chunk, after the falls and before the floor's lava, every such slab holding water in these two layers'
    # rows, outside the terrain's own water (the Obsidian Tubes' pools), becomes the lava source it filled where the lava
    # is held there, and is dried otherwise. A rule of the layers, not of a biome: no biome filter, all their biomes carry it.
    feature("lava_pockets", "top_layer_modification", ["wasteland", "ash_hollows"] + GALLERIES, {"type": f"{MOD}:lava_pockets", "config": {}}, [])
    # The Galleries' floor lava (FloorLavaFeature; fix round 2 after the 0.8.0 pack runs, Taran's picture: a lava river
    # winding along a terraced basalt floor, and the halls read dim with the falls cut back): the field's rule
    # (GalleriesField.floorLavaRow) lays lava a block deep and flush in the floor along the lava rivers' channels over
    # the table and along rills on the low floors, in chains of pools with dry gaps and the rivers' fords between them,
    # held by rock under and beside every block of it, kept off the ways down, the tube country and the cliffs' feet and
    # brinks. Once per chunk, after the ways are opened and before the ruins. A rule of the field, not
    # of a biome: its placement has no biome filter, and the hall biomes all carry it (the Obsidian Tubes do not: the rule
    # keeps out of the tube country anyway).
    feature("basalt_galleries/floor_lava", "top_layer_modification", halls, {"type": f"{MOD}:floor_lava", "config": {}}, [])
    # The lower Galleries' ruins (GalleriesRuinsFeature, 0.22.4; Taran: "Can you make some scattered ruins in the lower
    # Basalt Galleries? ... Ruins should come in clusters with bigger structures in the middle and smaller around the
    # edges"): a cluster in most 400-block cells, on the tablelands' tops, planned by the field alone (GalleriesRuins)
    # and set chunk by chunk, last of the layer's passes, so nothing laid before it is left loose and nothing after it
    # builds into it. Its stone is Taran's pick on the stone card, dark deepslate (bricks, tiles, polished and chiseled;
    # "asurine", "calcite" and "stone" are the others). All the Galleries' biomes carry it, so a cluster that reaches
    # over a biome's edge stays whole.
    feature("basalt_galleries/ruins", "top_layer_modification", GALLERIES, {"type": f"{MOD}:galleries_ruins", "config": {"stone": "deepslate"}}, [])
    # No gold in the lower Galleries (GalleriesNoGoldFeature, 0.25.9; Taran: "Can you get rid of gold / gold quartz
    # generating in the lower Basalt Galleries?"). The palette lays none there, but Esoterra: Core's ore bodies draw by
    # height alone in every chunk, and its deep gold quartz veins reach past the Wasteland's floor into the Galleries'
    # top rows. Once per chunk, after everything else, every gold ore and gilded blackstone in the Galleries' rows goes
    # back to the rock it was drawn in. A rule of the layer, not of a biome: no biome filter, all its biomes carry it.
    feature("basalt_galleries/no_gold", "top_layer_modification", GALLERIES, {"type": f"{MOD}:galleries_no_gold", "config": {}}, [])
    # 0.47.0: what stands in the element caves besides their rock (ElementCavesFeature). In the Blue Reaches and the Deep Gardens (ElementDecor)
    # the Kunzite Halls' great crystals and the small ones round their feet, the grottoes' books of mica and their pollucite,
    # the hollows' needles, plates and the reactor in their pool; in the Galleries' halls of metal (ReefDecor) the rubies and
    # the garnet, the nickel's falls and drips, the blooms. Once per chunk, last of all, so that it grows on the rock the
    # chunk ends up with: it keeps off the ways.
    feature("element_caves", "top_layer_modification", ELEMENT_CAVES + METAL_REEFS, {"type": f"{MOD}:element_caves", "config": {}}, [])
    # (The Galleries' invisible lava glow, HallGlowFeature, left in 0.22.4, Taran: "remove the invisible light sources":
    # every light in the layer now has a source you can see.)
    import caves_lush
    caves_lush.build_features()
    import caves_land
    caves_land.build_features()


# The vanilla deep dark, moved down into the Blue Reaches: its sculk, which vanilla only places relative to the old
# floor, placed again across the layer. Added to minecraft:deep_dark by a biome modifier. (name, configured feature
# (vanilla id or inline dict), placement).
DEEP_DARK_FEATURES = [
    ("deep_dark/sculk_vein", "minecraft:sculk_vein", [count(112), SQUARE, layer("blue_reaches"), BIOME]),
    ("deep_dark/sculk_patch", "minecraft:sculk_patch_deep_dark", [count(136), SQUARE, layer("blue_reaches"), BIOME]),
]

# The Upper Caves rework's features added to other biomes by biome modifiers: (name, configured feature, placement,
# biomes, step). The tropical (jungle and mangrove) Root Vaults' veridium runs on into the lush caves their descents
# open into, after the plants; the pack's blind cave ends are joined to other caves first of all, in every overworld
# chunk.
# Taran's ask for 0.4.1: Immersive Weathering's frost on the surface of the snowy biomes (#immersive_weathering:icy) is
# swapped for the mod's hoarfrost: a biome modifier (gen_data.py) takes its frost_patch away. Since 0.38.8 (Taran: "Have
# hoarfrost on the surface only generate on leaves and let it be in the same block as snow") the frost grows on the
# trees' leaves alone, their sides and undersides, in frosty stands a noise picks (LeafFrostFeature), once a chunk after
# its trees and snow; before, it lay in patches over the cliffs, banks and overhangs round the surface. About a third of
# the snowy forest stands frosted (the noise passes 0.15 over 35% of the land), every face frosted over three fifths of
# a stand, fading out over its rim of a tree or two (0.16 of noise, about 9 blocks).
UPPER_MODIFIER_FEATURES = [
    ("upper/veridium_spread", {"type": f"{MOD}:veridium_spread", "config": {}}, [{"type": f"{MOD}:junctions", "tropical": True}],
     ["minecraft:lush_caves"], "top_layer_modification"),
    ("upper/join_dead_ends", {"type": f"{MOD}:join_dead_ends", "config": {}}, [], "#minecraft:is_overworld", "raw_generation"),
    ("upper/surface_hoarfrost", {"type": f"{MOD}:leaf_frost", "config": {"biomes": "#immersive_weathering:icy", "on": "#minecraft:leaves",
                                                                         "scale": 48, "threshold": 0.15, "rim": 0.16, "faces": 1.0}},
     [], "#immersive_weathering:icy", "top_layer_modification"),
    # 0.45.8 (Taran: "tune cave entrances to each biome so that caves fit naturally into the landscape"): the ground and the
    # plants round every way in, land by land (cave_rims.py): the top of a pit or an open way lies in the surface's biome,
    # out of the caves' own features' reach. The ground comes after the land's own (its steep ground, boulders and pools:
    # modifiers go by name, so these two sort after temperate_lands),
    # the plants after everything else that grows there. (From 0.18.6 the second was sinkhole_rim, for the plains' pits.)
    ("upper/ways_in", {"type": f"{MOD}:cave_rims", "config": {"lands": cave_rims.GROUND, "faces": cave_rims.FACES}}, [], f"#{MOD}:cave_rims/lands", "local_modifications"),
    # (0.48.1: in every overworld chunk, as a cave may open in any land's hillside)
    ("upper/ways_in_plants", {"type": f"{MOD}:cave_rim_plants", "config": {"lands": cave_rims.PLANTS}}, [], "#minecraft:is_overworld",
     "top_layer_modification"),
    # 0.45.9 (Taran: "Can you build all three of those cave entrance ideas please?"): the scree, ice and snow of the caves in
    # the mountains' cliffs, and since 0.48.1 of those in any land's hillsides. In every overworld chunk; where no cave is
    # near it does nothing.
    ("upper/ways_in_cliffs", {"type": f"{MOD}:cliff_caves", "config": {"lands": cave_rims.CLIFFS, "faces": cave_rims.FACES}}, [], "#minecraft:is_overworld", "local_modifications"),
    # 0.45.9: the banks and the shafts of the swamps' pools and the trees raised over them; in every overworld chunk too, as a
    # pool's bank may lie outside its swamp
    ("upper/ways_in_pools", {"type": f"{MOD}:swamp_pools", "config": {"lands": cave_rims.POOLS}}, [], "#minecraft:is_overworld", "local_modifications"),
    # 0.51.3 (Taran: "give the river caves some shores to walk on"): still pools with shores in the caves close under swamps and
    # along rivers, whichever biome those are, and what grows by them. In every overworld chunk, as a river's caves lie in its
    # climate's own biomes; where no such cave is near they do nothing. The pools come before Terrain Slabs lays its half
    # steps, the growth after the caves' own plants.
    ("upper/wet_cave_pools", {"type": f"{MOD}:wet_cave_pools", "config": {}}, [], "#minecraft:is_overworld", "local_modifications"),
    ("upper/wet_cave_growth", {"type": f"{MOD}:wet_cave_growth", "config": {}}, [], "#minecraft:is_overworld", "vegetal_decoration"),
    # 0.25.3: the Cave Bats' colonies, hung from high ceilings all through the Upper Caves as each chunk is made
    # (CaveBatsFeature, BatHomes): in every overworld chunk, once a chunk's caves and plants are in.
    ("upper/cave_bats", {"type": f"{MOD}:cave_bats", "config": {}}, [], "#minecraft:is_overworld", "top_layer_modification"),
    # 0.28.7 (Taran: "Can you keep gold quartz from generating in the upper caves? Have vanilla gold ore generate rarely
    # in badlands biomes and name it native gold."): Esoterra: Core's ore bodies (every overworld chunk, at
    # underground_ores) draw gold quartz veins by height alone; last of all in every overworld chunk, the gold quartz from
    # the first band's bottom up goes back to its rock (UpperNoGoldQuartzFeature). Then Native Gold, vanilla's gold ore,
    # in about one badlands chunk in three, as a small cluster in a wall of the stone from y 32 up (NativeGoldFeature).
    # No placement: each runs once per chunk and keeps to that chunk. Never listed in the mod's own biome files, so every
    # biome holds them in the same order (see the deep dark's add_features_first below).
    ("upper/no_gold_quartz", {"type": f"{MOD}:upper_no_gold_quartz", "config": {}}, [], "#minecraft:is_overworld", "top_layer_modification"),
    ("upper/native_gold", {"type": f"{MOD}:native_gold", "config": {}}, [], "#minecraft:is_badlands", "top_layer_modification"),
    # 0.39.2 (Taran: "Have some small ones, some big ones"): big lily pads (BigLilyPadsFeature) on the swamps' and
    # mangrove swamps' water, after vanilla's lily pads, which they may float over: two tries a chunk, each a few pads'
    # tries round a spot on the water's surface.
    ("upper/swamp_big_lily_pads", {"type": f"{MOD}:big_lily_pads", "config": {}},
     [{"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"},
      {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}],
     "#forge:is_swamp", "vegetal_decoration"),
]

# The Nether: no features of the mod's own. Its quartz veins in crimsite (0.33.3, Taran: "Can you have nether quartz
# generate in veins in the nether with crimsite?") moved to Esoterra: Core in 0.36.2 (Taran: "Can you move the nether
# quartz veins to the Progression Remix mod and add crimsite nether quartz?"), which draws them in the same places and
# takes vanilla's scattered quartz out. Create's layered stone bands stay out of the Nether (NetherBandsModifier in
# gen_data.py), and nether gravel is made in code (world.nether.NetherGravel).

# ----------------------------------------------------------------------------------------------- Rootvaults tags
# The Rootvaults grow under trees. Each tag names the surface biomes whose trees send down roots of one wood; the
# mod checks them in the order mangrove, cherry, dark oak, birch, jungle, spruce, oak (the first match wins), and a
# biome in none of them grows no Rootvaults.
ROOT_KINDS = {
    "mangrove": ["minecraft:mangrove_swamp"],
    "cherry": ["minecraft:cherry_grove"],
    "dark_oak": ["minecraft:dark_forest"],
    "birch": ["minecraft:birch_forest", "minecraft:old_growth_birch_forest"],
    "jungle": ["#minecraft:is_jungle"],
    "spruce": ["#minecraft:is_taiga", "minecraft:grove", "minecraft:windswept_forest"],
    "oak": ["minecraft:forest", "minecraft:flower_forest", "minecraft:swamp"],
}
# Grass without trees grows sinkholes; deserts and badlands grow oasis hollows (in red rock under the badlands).
UPPER_COVER = {
    "plains": ["minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "minecraft:savanna", "minecraft:savanna_plateau",
               "minecraft:snowy_plains"],
    "desert": ["minecraft:desert"],
    "badlands": ["#minecraft:is_badlands"],
    # 0.45.9: bare mountains, whose cliffs have caves in them (CliffCaves)
    "mountains": ["minecraft:windswept_hills", "minecraft:windswept_gravelly_hills", "minecraft:snowy_slopes", "minecraft:frozen_peaks",
                  "minecraft:jagged_peaks", "minecraft:stony_peaks", "minecraft:ice_spikes"],
}
# 0.45.9: the lands whose ground lies as low as their water, with flooded sinkholes in it (SwampPools); their trees' Root
# Vaults run under them as under any wood's (ROOT_KINDS)
UPPER_SWAMPS = ["minecraft:swamp", "minecraft:mangrove_swamp"]
# 0.48.1: the lands that tell of the caves under them. Their ways in stay as they are while all others gather in the hills
# (SurfaceOracle.tells, CaveCountry).
UPPER_TELLS = [f"{MOD}:rootheave_wood", f"{MOD}:karst_fields", f"{MOD}:oasis"]
# 0.48.5: the woods whose crowns close over the ground, where the Root Vaults' sunken ways are common on flat land too
# (SurfaceOracle.wooded, UpperShapes.mouthRamp). Not their edges and glades, nor the open taigas, groves and cherry woods.
UPPER_DENSE_WOODS = [f"minecraft:{n}" for n in (
    "forest", "dark_forest", "birch_forest", "old_growth_birch_forest", "jungle", "bamboo_jungle", "old_growth_spruce_taiga",
    "old_growth_pine_taiga")] + [f"{MOD}:{n}" for n in (
    "old_oakwood", "fernwood_dells", "deepwood", "silverwood", "cloud_forest", "fern_gullies", "ancient_pine_stands",
    "ancient_spruce_stands", "fir_highlands", "snowy_fir_highlands", "frost_woods", "snowcap_old_growth_spruce_taiga",
    "snowcap_old_growth_pine_taiga")]
# 0.46.3: the dry lands, whose whole rock lies in painted layers with the Painted Caves in it (SurfaceOracle.paint,
# PaintedRock): the sand's paler, the badlands' redder. A part of a land counts as the land; the zones between lands, whose
# parents are green or grey, are named.
UPPER_PAINTED = {
    "painted_sand": ["minecraft:desert", f"{MOD}:thorn_scrub", f"{MOD}:sun_cliffs", f"{MOD}:sand_river"],
    "painted_red": ["#minecraft:is_badlands", f"{MOD}:red_cliffs", f"{MOD}:red_river"],
}
# The rock lands, whose stone is another near the ground (the host rock round the Upper Caves under them, SurfaceOracle
# and HostRock): surface.ROCKS, the shared esoterra_depths:rock/<rock> tags (0.39.8; until
# then upper/host/<rock> here).
# Where a ravine may not open to the sky: biomes that grow villages and other surface structures, swamps, water.
NO_RAVINES = ["#minecraft:has_structure/" + s for s in (
    "village_plains", "village_desert", "village_savanna", "village_snowy", "village_taiga", "pillager_outpost", "woodland_mansion",
    "jungle_temple", "igloo", "trail_ruins", "swamp_hut")] + [
    {"id": "#forge:is_swamp", "required": False}, "#minecraft:is_river", "#minecraft:is_ocean", "#minecraft:is_beach"]
# Where each kind of vanilla monster group lives (MobHomes, 0.18.0): dark oak forests (spider packs and witch covens)
# and the green Upper Caves (creepers and slimes). The woods' zombies and skeletons went in 0.39.1: the undead live
# only in ruin sites, found by their structures (creature.groups.RuinSites).
MOB_HOMES = {
    "dark_oak": ["minecraft:dark_forest"],
    "green_caves": ["minecraft:lush_caves", f"{MOD}:rootvaults", f"{MOD}:frozen_rootvaults", f"{MOD}:silver_fern_rift",
                    f"{MOD}:frost_fern_grotto", f"{MOD}:lush_fern_rift", f"{MOD}:lush_root_cavern"],
}

# ----------------------------------------------------------------------------------------------- block tags
CREATE_STONES = ["create:limestone", "create:veridium", "create:asurine", "create:crimsite", "create:ochrum", "create:scoria", "create:scorchia"]
STAND_INS = ["minecraft:yellow_terracotta", "minecraft:deepslate_tiles", "minecraft:warped_wart_block", "minecraft:brown_terracotta",
             "minecraft:red_terracotta", "minecraft:terracotta"]


# 0.46.3: the layers of the dry lands' painted rock (PaintedRock). The first five lie nowhere else in the overworld.
PAINTED_ROCK = ["minecraft:smooth_sandstone", "minecraft:smooth_red_sandstone", "minecraft:pink_terracotta", "minecraft:magenta_terracotta",
                "minecraft:light_blue_terracotta", "minecraft:sandstone", "minecraft:red_sandstone", "minecraft:white_terracotta",
                "minecraft:orange_terracotta", "minecraft:terracotta"]


def optional(ids): return [{"id": i, "required": False} for i in ids]


BLOCK_TAGS = {
    # 0.45.9: loose rock at the foot of a cliff, which boulders lie on and sink into (cave_rims.CLIFFS)
    "scree": ["minecraft:gravel", "minecraft:cobblestone", "minecraft:mossy_cobblestone", "minecraft:cobbled_deepslate", "minecraft:snow_block",
              "minecraft:packed_ice", "minecraft:basalt", "minecraft:blackstone"],
    # Natural rock that plants, crystals and springs may grow on or out of.
    # 0.45.8: rock a land may lie on besides vanilla's stone, terracotta, sandstone and calcite, which may break through at
    # a cave mouth's rim (CaveRimFeature)
    "land_rock": optional(CREATE_STONES),
    "cave_rock": ["#minecraft:base_stone_overworld", "minecraft:cobbled_deepslate", "minecraft:calcite", "minecraft:dripstone_block",
                  "minecraft:smooth_basalt", "minecraft:basalt", "minecraft:blackstone", "minecraft:gilded_blackstone",
                  "minecraft:obsidian", "minecraft:crying_obsidian", "minecraft:magma_block", "minecraft:moss_block", f"{MOD}:frost_moss",
                  "minecraft:rooted_dirt",
                  "minecraft:dirt", "minecraft:clay", "minecraft:brown_mushroom_block", "#minecraft:coal_ores", "#minecraft:iron_ores",
                  "#minecraft:copper_ores", "#minecraft:gold_ores", "#minecraft:redstone_ores", "#minecraft:lapis_ores", "#minecraft:diamond_ores",
                  "#minecraft:emerald_ores"]
                 + STAND_INS + optional(CREATE_STONES)
                 # 0.23.3: Esoterra: Core's real ores in the veins still count as the rock round them
                 + [{"id": "#forge:ores", "required": False}]
                 # 0.27.2: the Sapphire Geodes' lining, as their asurine was (the geodes' meltwater pours out of it)
                 + [f"#{MOD}:sapphire_lining"]
                 # 0.46.3: the dry lands' painted layers
                 + [f"#{MOD}:painted_rock"]
                 # 0.47.0: the elements' caves
                 + [f"#{MOD}:element_rock"]
                 # 0.49.3: the caves' under swamps and along rivers
                 + [f"#{MOD}:wet_rock"],
    # 0.47.0: the rocks of the elements' caves, the Basalt Galleries' reefs of metal (reef_rock) and all of them
    "reef_rock": [f"{MOD}:{b}" for b in ("chromitite", "anorthosite", "platinum_reef", "pentlandite", "molten_pentlandite", "cobaltite_ore")],
    "element_rock": [f"{MOD}:{b}" for b in ("cleavelandite", "graphic_granite", "lepidolite", "pollucite", "pitchblende", "gummite",
                                            "reactor_pitchblende")] + [f"#{MOD}:reef_rock"],
    "painted_rock": PAINTED_ROCK + optional(["create:ochrum"]),
    # 0.49.3: the rock and soil of the caves under swamps and along rivers, which their pools are sunk into and the sand, gravel,
    # mud and peat of their shores take the place of (WetCavePoolsFeature, 0.51.3). Not an ore, nor what other hands or
    # features have made (cobblestone, bricks, a geode's shell), nor the rooted dirt under the trees.
    "wet_cave_rock": ["#minecraft:base_stone_overworld", "minecraft:cobbled_deepslate", "minecraft:dirt", "minecraft:coarse_dirt",
                      "minecraft:grass_block", "minecraft:podzol", "minecraft:mud", "minecraft:gravel", "minecraft:sand", "minecraft:red_sand",
                      "minecraft:basalt", "minecraft:clay", "minecraft:moss_block"] + STAND_INS + optional(CREATE_STONES) + [f"#{MOD}:painted_rock"],
    "wet_rock": [f"{MOD}:peat", "minecraft:mud"],
    # what lies on the Painted Caves' floors, that their shores' sand may take the place of (ERTags.PAINTED_GROUND)
    "painted_ground": [f"#{MOD}:painted_rock", "#minecraft:terracotta", "minecraft:sandstone", "minecraft:red_sandstone", "minecraft:sand",
                       "minecraft:red_sand"],
    # the palest of the painted layers, which their selenite grows on: so it lies in seams along the folds
    "selenite_seams": ["minecraft:smooth_sandstone"],
    # (asurine_lining, the rift's blue walls, what its lichen and crystals grew on, went with those features in 0.43.2:
    # its gardens grow on any of the rift's rock, blue_rift_walls.)
    # 0.27.2: the Sapphire Geodes' lining (Palette), which their crystals grow on
    "sapphire_lining": [f"{MOD}:sapphire_block", f"{MOD}:budding_sapphire"],
    # (fern_rift_lichen_rock, what the Fern Rift's blue lichen grew on from 0.27.4, went with the lichen in 0.37.6.)
    "blue_rift_walls": ["minecraft:deepslate", "minecraft:cobbled_deepslate", "minecraft:gravel", "minecraft:tuff", "minecraft:calcite",
                        "minecraft:deepslate_tiles"] + optional(["create:asurine"]),
    # (The old Deep Gardens' soil, garden_soil, and their pale ceilings, pale_rock, went with those biomes' last
    # features in 0.28.8; Lantern Lake's bed, lake_bed, with its plants in 0.26.2.)
    # The beds of the Rootvaults' streams and pools, where pool pearls grow.
    "grotto_bed": ["#minecraft:base_stone_overworld", "minecraft:gravel", "minecraft:clay", "minecraft:sand", "minecraft:calcite",
                   "minecraft:moss_block"] + optional(["create:limestone", "create:veridium"]),
    # Upper Caves rework: rock that frost and rime grow on, ice and snow included.
    "frost_rock": [f"#{MOD}:cave_rock", "minecraft:packed_ice", "minecraft:ice", "minecraft:blue_ice", "minecraft:snow_block"],
    # 0.20.1: what the cold caves' frost moss patches grow over: moss's ground (rock and soil), and the snow and packed
    # ice of their floors, so a patch has no holes where the floor turns to snow or ice.
    "frost_moss_ground": ["#minecraft:moss_replaceable", "minecraft:snow_block", "minecraft:packed_ice", "minecraft:gravel",
                          "minecraft:calcite", "minecraft:cobbled_deepslate"] + optional(["create:limestone"]),
    # 0.20.1: the rock the deep grotto's ice crusts over (IceCrustFeature): the pack's stone and the grotto's deepslate
    # patches, not its ores, which show through the ice.
    "ice_crust_rock": ["#minecraft:base_stone_overworld", "minecraft:cobbled_deepslate", "minecraft:dripstone_block", "minecraft:calcite"],
    # (0.4.1's surface_frost_rock, the rock the surface hoarfrost grew on, went in 0.38.8: it grows on leaves now.)
    # The Wasteland's and the Galleries' rock: lava falls pour out of it, lichen and shards grow on it. Since 0.5 with the
    # Galleries' ember crust (brown terracotta stands in for scoria without Create); since 0.5.1 natural stone only (no
    # polished basalt or blackstone), since 0.8.0 without Create's layered scoria and scorchia; since 0.22.9 with the
    # smooth ember crust too.
    "basalt_rock": ["minecraft:basalt", "minecraft:smooth_basalt", "minecraft:blackstone", "minecraft:gilded_blackstone",
                    "minecraft:magma_block", "minecraft:deepslate_gold_ore", "minecraft:brown_terracotta",
                    f"{MOD}:ember_crust", f"{MOD}:smooth_ember_crust", f"#{MOD}:reef_rock"]
                   + optional(["create:scoria", "create:scorchia"])
                   + [{"id": "#forge:ores", "required": False}],
    # 0.5.1's terrain reset (TerrainReset.RESET_AS_ROCK): blocks a reset puts back as plain rock, whatever the palette
    # chose there (ores and gilded blackstone are not given back to a player who mined them).
    "reset_as_rock": [{"id": "#forge:ores", "required": False}, "minecraft:gilded_blackstone"]
                     + [f"{MOD}:{b}" for b in ("chromitite", "platinum_reef", "pentlandite", "molten_pentlandite", "cobaltite_ore")],
    # 0.47.0: and what it puts back as nothing at all: gems that grew on the rock (TerrainReset.RESET_AS_AIR)
    "reset_as_air": [f"{MOD}:ruby_bud", f"{MOD}:ruby_cluster"],
    # 0.9.0: the Galleries' natural stone kinds (ERTags.GALLERIES_ROCK): a lava bomb's blast treats them as soft, and with
    # the terrain reset on a quake or an eruption never turns one into an item (the reset regrows it where it was, so no
    # farm). Terrain Slabs' slabs are the ones its generation lays on the Galleries' rock.
    "galleries_rock": ["minecraft:basalt", "minecraft:polished_basalt", "minecraft:smooth_basalt", "minecraft:blackstone", "minecraft:tuff",
                       "minecraft:magma_block", f"{MOD}:ember_crust", f"{MOD}:smooth_ember_crust", f"#{MOD}:reef_rock"]
                      + optional(["create:scoria", "create:scorchia", "terrain_slabs:basalt_slab", "terrain_slabs:smooth_basalt_slab",
                                  "terrain_slabs:terrain_blackstone_slab", "terrain_slabs:terrain_tuff_slab"]),
    # 0.14.3: blocks only a structure places (the ancient cities' bricks, tiles, wool, wood, glass and redstone), never
    # the caves' rock (ERTags.BUILT): no shelf vine hangs from, beside or onto one, so the deep dark's vines keep off the
    # cities. Plain deepslate tiles are not here: they stand in for Create's asurine when Create is missing.
    "built": ["minecraft:deepslate_bricks", "minecraft:cracked_deepslate_bricks", "minecraft:deepslate_brick_slab",
              "minecraft:deepslate_brick_stairs", "minecraft:deepslate_brick_wall", "minecraft:cracked_deepslate_tiles",
              "minecraft:deepslate_tile_slab", "minecraft:deepslate_tile_stairs", "minecraft:deepslate_tile_wall",
              "minecraft:polished_deepslate", "minecraft:polished_deepslate_slab", "minecraft:polished_deepslate_stairs",
              "minecraft:polished_deepslate_wall", "minecraft:chiseled_deepslate", "minecraft:reinforced_deepslate",
              "#minecraft:wool", "#minecraft:wool_carpets", "#minecraft:candles", "minecraft:dark_oak_planks", "minecraft:dark_oak_log",
              "minecraft:dark_oak_fence", "minecraft:dark_oak_trapdoor", "minecraft:glass", "minecraft:glass_pane", "minecraft:soul_sand",
              "minecraft:soul_lantern", "minecraft:soul_fire", "minecraft:redstone_lamp", "minecraft:redstone_block",
              "minecraft:redstone_wire", "minecraft:redstone_wall_torch", "minecraft:repeater", "minecraft:comparator",
              "minecraft:lever", "minecraft:target", "minecraft:sticky_piston", "minecraft:piston_head", "minecraft:chest",
              "minecraft:ladder", "minecraft:lectern", "minecraft:skeleton_skull", "minecraft:skeleton_wall_skull"],
    # 0.9.0: ceiling rock a big quake can shake loose (ERTags.QUAKE_DEBRIS), and the only rock a bomb's crater throws out.
    # Not obsidian or crying obsidian (they never fall), magma, slabs, ores or gilded blackstone (#reset_as_rock: an ore
    # that fell would come back as rock and be lost).
    "quake_debris": ["minecraft:basalt", "minecraft:polished_basalt", "minecraft:smooth_basalt", "minecraft:blackstone", "minecraft:tuff",
                     f"{MOD}:ember_crust", f"{MOD}:smooth_ember_crust", f"{MOD}:anorthosite"] + optional(["create:scoria", "create:scorchia"]),
}

# ----------------------------------------------------------------------------------------------- writing

def rgb(h): return int(h.lstrip("#"), 16)


CAVE_MONSTERS = [
    {"type": "minecraft:spider", "weight": 100, "minCount": 4, "maxCount": 4},
    {"type": "minecraft:zombie", "weight": 95, "minCount": 4, "maxCount": 4},
    {"type": "minecraft:zombie_villager", "weight": 5, "minCount": 1, "maxCount": 1},
    {"type": "minecraft:skeleton", "weight": 100, "minCount": 4, "maxCount": 4},
    {"type": "minecraft:creeper", "weight": 100, "minCount": 4, "maxCount": 4},
    {"type": "minecraft:slime", "weight": 100, "minCount": 4, "maxCount": 4},
    {"type": "minecraft:enderman", "weight": 10, "minCount": 1, "maxCount": 4},
    {"type": "minecraft:witch", "weight": 5, "minCount": 1, "maxCount": 1},
]


def spawners(name):
    # No vanilla bats in any layer (0.30.7, Taran: "Remove vanilla bats everywhere."): the Cave Bats' colonies are the
    # only bats. Until then every biome here but the Galleries' listed them in groups of 8. Other mods' biomes lose theirs
    # to the biome modifier no_vanilla_bats.json (gen_data.biome_modifiers).
    s = {"monster": CAVE_MONSTERS, "creature": [], "ambient": [],
         "underground_water_creature": [], "water_creature": [], "water_ambient": [], "misc": [], "axolotls": []}
    if name in GALLERIES:
        # Nothing lives in the Basalt Galleries: no monster or squid spawns in any of their biomes.
        return {group: [] for group in s}
    if name not in DRY:
        s["underground_water_creature"] = [{"type": "minecraft:glow_squid", "weight": 10, "minCount": 4, "maxCount": 6}]
    if name in ("rootvaults", "lush_fern_rift", "lush_root_cavern"):
        s["axolotls"] = [{"type": "minecraft:axolotl", "weight": 10, "minCount": 4, "maxCount": 6}]
    return s


# Biomes open to the sky in places keep a sky of the usual colour (the Rootvaults' ravines and skylights).
SKY = {"rootvaults": "#78a7ff", "frozen_rootvaults": "#7ba4ff", "sinkhole": "#78a7ff", "oasis_hollow": "#6eb1ff"}

# Vanilla's deep dark, in the Blue Reaches' caverns and ancient cities (0.8.0): a sky and fog darker than the Deep Blue
# Rift's (it is the darkest of the Reaches), in place of vanilla's daylight blue sky and pale fog, which the game darkens
# only just over the bottom of the world: hundreds of blocks over it the caverns opened onto a bright sky past the edge
# of the drawn world at short render distances. Special effects only (DarkSkyModifier): nothing generates differently.
DEEP_DARK_SKY = "#080d18"


def effects(name):
    fog, water, water_fog, grass, foliage = (rgb(c) for c in LOOKS[name])
    sky = rgb(SKY[name]) if name in SKY else fog
    e = {"fog_color": fog, "sky_color": sky, "water_color": water, "water_fog_color": water_fog, "grass_color": grass, "foliage_color": foliage,
         "mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 6000, "block_search_extent": 8, "offset": 2.0}}
    if name in PARTICLES:
        p, chance = PARTICLES[name]
        e["particle"] = {"options": {"type": p}, "probability": chance}
    loop, adds, chance = SOUNDS[name]
    if loop:
        e["ambient_sound"] = loop
    if adds:
        e["additions_sound"] = {"sound": adds, "tick_chance": chance}
    return e


def write_all(data_dir, res_dir, write):
    """data_dir: data/esoterra_depths; res_dir: src/main/resources; write(path, obj) writes JSON."""
    build_features()
    wg = os.path.join(data_dir, "worldgen")
    per_biome = {b: [[] for _ in STEPS] for b in OURS}
    for b, steps in [(b, ROOTVAULTS_VANILLA) for b in ("rootvaults", "frozen_rootvaults", "sinkhole", "oasis_hollow", "frost_fern_grotto",
                                                             "painted_caves", "glowworm_caverns", "foxfire_hollows")]:
        for i, ids in enumerate(steps):
            per_biome[b][i].extend(VANILLA_KEPT.get((b, STEPS[i]), []))
            per_biome[b][i].extend(f for f in ids if f not in VANILLA_LEFT_OUT.get(b, ()))
    names = set()
    for name, step, biomes, configured, placement in FEATURES:
        assert name not in names, name
        names.add(name)
        if isinstance(configured, str):
            cf = configured
        else:
            write(os.path.join(wg, "configured_feature", name + ".json"), configured)
            cf = f"{MOD}:{name}"
        write(os.path.join(wg, "placed_feature", name + ".json"), {"feature": cf, "placement": placement})
        for b in biomes:
            per_biome[b][STEPS.index(step)].append(f"{MOD}:{name}")
    for name, cf, placement in DEEP_DARK_FEATURES:
        if not isinstance(cf, str):
            write(os.path.join(wg, "configured_feature", name + ".json"), cf)
            cf = f"{MOD}:{name}"
        write(os.path.join(wg, "placed_feature", name + ".json"), {"feature": cf, "placement": placement})
    for name, cf, placement, biomes, step in UPPER_MODIFIER_FEATURES:
        write(os.path.join(wg, "configured_feature", name + ".json"), cf)
        write(os.path.join(wg, "placed_feature", name + ".json"), {"feature": f"{MOD}:{name}", "placement": placement})
        write(os.path.join(data_dir, "forge", "biome_modifier", name.split("/", 1)[1] + ".json"), {
            "type": "forge:add_features", "biomes": biomes, "features": f"{MOD}:{name}", "step": step})
    for b in OURS:
        write(os.path.join(wg, "biome", b + ".json"), {
            "has_precipitation": b in PRECIPITATION,
            "temperature": TEMPERATURE.get(b, 1.2 if b in HOT else (0.5 if b == "asurine_geodes" or b in ELEMENT_CAVES else 0.8)),
            "downfall": 0.0 if b in DRY else 0.5,
            "effects": effects(b),
            "spawners": spawners(b),
            "spawn_costs": {},
            "carvers": {},
            "features": per_biome[b],
        })
    # The deep dark's sculk across the Blue Reaches; its climbs' and lips' vines, and the ways kept open through it.
    write(os.path.join(data_dir, "forge", "biome_modifier", "deep_dark_sculk.json"), {
        "type": "forge:add_features", "biomes": "minecraft:deep_dark",
        "features": [f"{MOD}:{n}" for n, _, _ in DEEP_DARK_FEATURES], "step": "underground_decoration"})
    # Added ahead of other mods' features (add_features_first, 0.28.4): the deep world's biomes list these three
    # before anything a mod adds to every biome, and the deep dark must keep that order or the game finds a feature
    # order cycle (Zeta's every-biome feature, under Quark, went between them before).
    write(os.path.join(data_dir, "forge", "biome_modifier", "deep_dark_open_way.json"), {
        "type": f"{MOD}:add_features_first", "biomes": "minecraft:deep_dark",
        "features": [f"{MOD}:climb_vines", f"{MOD}:shelf_vines", f"{MOD}:open_way"], "step": "top_layer_modification"})
    # Its sky and fog, dark like the Reaches' own (DEEP_DARK_SKY).
    write(os.path.join(data_dir, "forge", "biome_modifier", "deep_dark_sky.json"), {
        "type": f"{MOD}:dark_sky", "biomes": "minecraft:deep_dark",
        "sky_color": rgb(DEEP_DARK_SKY), "fog_color": rgb(DEEP_DARK_SKY)})
    # Biome tags.
    def tag(ns, kind, tname, values):
        write(os.path.join(res_dir, "data", ns, "tags", kind, tname + ".json"), {"replace": False, "values": values})
    tag(MOD, "worldgen/biome", "is_deep", [f"{MOD}:{b}" for b in DEEP])
    # Immersive Weathering's icicles melt by day outside its icy biomes, deep underground too: the cold caves are icy.
    tag("immersive_weathering", "worldgen/biome", "icy", [f"{MOD}:frozen_rootvaults", f"{MOD}:frost_fern_grotto"])
    # 0.20.1: the Frost Fern Grotto, which the frozen Root Vaults' frostberries keep out of sight of (out_of_sight).
    tag(MOD, "worldgen/biome", "frost_fern_grotto", [f"{MOD}:frost_fern_grotto"])
    tag(MOD, "worldgen/biome", "is_upper", [f"{MOD}:{b}" for b in UPPER])
    # 0.34.6: the biomes whose gravel generation makes nether gravel (world.nether.NetherGravel): every Nether biome, the
    # pick built for the card on where it goes (its "netherrack biomes only" would list nether_wastes, crimson_forest
    # and warped_forest here instead)
    tag(MOD, "worldgen/biome", "nether_gravel", ["#minecraft:is_nether"])
    tag("minecraft", "worldgen/biome", "is_overworld", [f"{MOD}:{b}" for b in UPPER])
    # Not the Galleries' biomes: other mods add their cave creatures and plants to biomes through these two tags, and
    # nothing may live in the Galleries. (The mod reads them only above the pack's floor, DeepBiomeResolver.)
    caves = [f"{MOD}:{b}" for b in OURS if b not in GALLERIES]
    tag("forge", "worldgen/biome", "is_cave", caves)
    tag("forge", "worldgen/biome", "is_underground", caves)
    for kind, values in ROOT_KINDS.items():
        tag(MOD, "worldgen/biome", "rootvaults/" + kind, values)
    tag(MOD, "worldgen/biome", "rootvaults/no_ravines", NO_RAVINES)
    # The other entrances' ground (SurfaceOracle): grass without trees, sand, and the badlands' red sand.
    for kind, values in UPPER_COVER.items():
        tag(MOD, "worldgen/biome", "upper/" + kind, values)
    tag(MOD, "worldgen/biome", "upper/swamps", UPPER_SWAMPS)
    tag(MOD, "worldgen/biome", "upper/tells", UPPER_TELLS)
    tag(MOD, "worldgen/biome", "upper/dense_woods", UPPER_DENSE_WOODS)
    for kind, values in UPPER_PAINTED.items():
        tag(MOD, "worldgen/biome", "upper/" + kind, values)
    # The rims of the ways in (0.45.8, cave_rims.py): where they slump and where they stand sheer (SurfaceOracle.softRims,
    # asked sheer first), and every land that has any.
    tag(MOD, "worldgen/biome", "cave_rims/sheer", cave_rims.SHEER)
    tag(MOD, "worldgen/biome", "cave_rims/soft", cave_rims.SOFT)
    tag(MOD, "worldgen/biome", "cave_rims/lands", [b for bs in (*ROOT_KINDS.values(), *UPPER_COVER.values()) for b in bs])
    # Where each kind of vanilla monster group lives (MobHomes, 0.18.0). They were written by hand at first, so this
    # script's next run took them away; they live here now with the rest.
    for home, values in MOB_HOMES.items():
        tag(MOD, "worldgen/biome", "mob_homes/" + home, values)
    for tname, values in BLOCK_TAGS.items():
        tag(MOD, "blocks", tname, values)
    # 0.46.3: what the game does to stone it does to the painted layers: canyons cut them, dripstone grows on them, and
    # vanilla's ores lie in the layers that the badlands' and the desert's own ground has none of, so that no ore shows in
    # the open there. (On the Sun Cliffs, whose faces are smooth sandstone, one does now and then, as on any rocky slope.)
    # (Esoterra: Core's ores have their own list of rocks. Canyons cut Create's stones too now: the blobs of limestone and
    # veridium round the caves were left hanging across them.)
    tag("minecraft", "blocks", "overworld_carver_replaceables", PAINTED_ROCK[:2] + optional(CREATE_STONES))
    tag("minecraft", "blocks", "dripstone_replaceable_blocks", [f"#{MOD}:painted_rock"])
    # the lush caves' moss and clay pools in the gardens of the painted rock (PlantCaves.HEART); without it only their vines
    tag("minecraft", "blocks", "moss_replaceable", [f"#{MOD}:painted_rock"])
    tag("minecraft", "blocks", "stone_ore_replaceables", PAINTED_ROCK[:5])
    return {f"biome.{MOD}.{k}": v for k, v in NAMES.items()}
