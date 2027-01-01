#!/usr/bin/env python3
"""Generates Esoterra: Depths' datapack JSON, blockstates, models, lang and textures.

Run from anywhere: python3 tools/gen_data.py
Everything this script writes lives in folders it owns, which it clears first, so delete a block or biome here and
its files disappear on the next run. Edit this script, not the JSON.
"""
import json, math, os, shutil
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import textures
import plants_vent
import vent_caps
from plants_fern import HANGING_SIZES
import rune_stones
import stone_chest
import surface_ruins
import lily_pads
import dry_tiles
import wet_tiles
import plants_jungle
import element_blocks
import wet_caves
import sculk_plants
import glowcaps
import glowworms
import surface
import worldgen
import sounds
import creatures
import giant_skein
import plating
import runes
import rune_table_art
import swings
import amethyst_looks
import nether_gravel
import undead_looks
import check_data

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src/main/resources")
MOD = "esoterra_depths"
DATA = os.path.join(RES, "data", MOD)
ASSETS = os.path.join(RES, "assets", MOD)

OWNED = [
    os.path.join(DATA, "worldgen"), os.path.join(DATA, "tags"), os.path.join(DATA, "forge"), os.path.join(DATA, "loot_tables"),
    os.path.join(RES, "data", "minecraft", "tags"), os.path.join(RES, "data", "forge", "tags"), os.path.join(RES, "data", "immersive_weathering"),
    os.path.join(ASSETS, "blockstates"), os.path.join(ASSETS, "models"), os.path.join(ASSETS, "textures"), os.path.join(ASSETS, "lang"),
    os.path.join(ASSETS, "sounds.json"), os.path.join(ASSETS, "particles"), os.path.join(ASSETS, "geometry"),
    # the runes (runes.py): their damage type, and Create's tag that keeps contraptions off the rune blocks
    os.path.join(DATA, "damage_type"), os.path.join(RES, "data", "create", "tags"),
    # 0.47.0: what Esoterra: Core, if it is there, needs to know of the element caves' blocks (for_core)
    os.path.join(RES, "data", "esoterra_core"), os.path.join(DATA, "radioactivity"),
    # and the loot modifier that makes the world's loot plain (0.22.6)
    os.path.join(DATA, "loot_modifiers"), os.path.join(RES, "data", "forge", "loot_modifiers"),
    # 0.27.2: the atlas source that recolours vanilla's amethyst into the mod's crystals (amethyst_looks.py), and the
    # sapphire block's recipe and the advancement that shows it in the recipe book
    os.path.join(RES, "assets", "minecraft", "atlases"), os.path.join(DATA, "recipes"), os.path.join(DATA, "advancements"),
    # 0.39.4: the built-in resource pack over vanilla, with vanilla's lily pad's looks and its item (lily_pads.py)
    os.path.join(RES, "resourcepacks", "looks"),
    # 0.39.8, the biome overhaul (surface.py): vanilla's stone blobs and lava lakes overridden, and the sub-biomes
    # (data/minecraft/worldgen/structure and structure_set hold files kept by hand: only these two folders are owned)
    *[os.path.join(RES, d) for d in surface.OVERRIDE_DIRS], os.path.join(DATA, MOD),
]


# Files in the folders this script owns that it does not paint itself: Runes 0.11.0's effect textures (the Field's
# new look and glow, the bolts' halo and trail, the rune particles' sprites) were made by hand-run scripts. Kept as
# they are across runs (the generator's own older Field texture is replaced by the kept one).
KEPT = [os.path.join(ASSETS, "textures", "entity", "rune", n + ".png") for n in ("field", "field_glow", "halo", "trail")] + \
       [os.path.join(ASSETS, "textures", "particle", f"rune_{n}.png") for n in ("dot", "flash", "ring", "spark", "star")]


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


def tag(ns, kind, name, values, replace=False): write(os.path.join(RES, "data", ns, "tags", kind, name + ".json"), {"replace": replace, "values": values})


# =============================================================================================== blocks
# Every block the mod adds: id -> (English name, kind) or (English name, kind, options). Kinds decide the model,
# blockstate, item and drop:
#   cube        a full block with one texture (option texture: another sprite's, such as a recoloured amethyst one);
#               option render_type its model's (default solid, as vanilla's cube_all), option drop the item it drops
#               (default itself)
#   cross       a plant drawn as two crossed planes (also single hanging plants and underwater plants)
#   vine        the growing tip of a hanging vine; "vine_body:<tip>" is the length above it, which drops the tip's item.
#               Option above (0.43.3): textures <id>_above<n> by how many blocks over the tip a length hangs (1 to this
#               many, block.HangingMossPlantBlock), so a strand can fade from one end to the other
#   crystal     a cluster that grows on any face, turned like vanilla's amethyst clusters. Option amethyst (0.27.2): drawn
#               as that vanilla amethyst texture (amethyst_cluster, large_amethyst_bud ...) recoloured in option look
#               (amethyst_looks.py), with its glow, and held as vanilla's item of the same size; option drops "cluster"
#               (amethyst's: shards, four to a pickaxe with Fortune's bonus, the cluster to Silk Touch, two otherwise)
#               or "silk" (amethyst's buds: only to Silk Touch)
#   coral_fan   a flat fan, like vanilla's coral fans
#   shelf       bracket fungus on a wall, turned to face away from it
#   night_caps  a cluster of three mushrooms with matching day and night models, turned by position
#   tall        a two-block plant: textures <id>_bottom and <id>_top; drops from its lower half only
#   cattails    a plant two or three blocks tall (block.SilverCattailsBlock): property part (short_bottom and short_top
#               for two, bottom, middle and top for three) and waterlogged, textures <id>_<part>; every block of a
#               plant is seeded from its foot, so variant k's slices stand together; drops once, from its foot
#   lichen      a sheet on any of the six faces, like glow lichen (a GlowLichenBlock); drops one per face
#   carpet      a flat sheet lying on the floor, turned at random
#   litter      a flat sheet lying on the floor whose look and turn are the block's state (properties look, one per
#               variant, and facing), so a feature or the game can choose them; drops the item named by option drop
#               (any namespace) with option chance
#   moss_carpet a carpet one pixel thick drawn with a block's texture, like vanilla's moss carpet (option texture)
#   wall_plant  a plant growing sideways out of a wall, drawn with vanilla's coral wall fan model
#   fern        a bushy fern: crossed planes (textures <id>) and four planes leaning out (<id>_fan), wider than a block
#   tall_fern   a two-block fern drawn the same way: <id>_bottom, <id>_top, and <id>_fan_bottom, <id>_fan_top for the
#               leaning planes, which run on from the lower half into the upper; option skirt names the textures of
#               the low fronds round its foot (variants of their own: <skirt>, <skirt>_2 ...)
#   hanging_fern  a fern hanging down the side of a block (textures <id> against the wall, <id>_front swung out from
#               it, <id>_side square to it), turned to face away from the wall, in three sizes (property size: 0, 1
#               and 2 drawn with <id>, <id>_medium and <id>_large and their _front and _side); it has no item, and
#               drops the item named by option drop
#   glow_cube   a full block drawn twice, its texture and over it the texture's glow overlay at full block light (the
#               texture needs an entry in textures.GLOW). Option neon: the block has the property neon (block.Neon),
#               a model per colour with textures <id>_<colour>; its item shows the colour in its BlockStateTag (the
#               item property esoterra_depths:neon picks the model) and it drops itself in its colour. Option rock (a
#               name in ROCKS): the block is that vanilla rock, drawn as vanilla draws it, with our texture over it as
#               a cutout overlay (clear where the rock shows) and the overlay's glow over that; the texture
#               <id>_<colour> covers every face, or option overlays maps the face groups it covers (top, side, bottom)
#               to suffixes of their textures, <id>_<colour><suffix>, and leaves the others bare. Option turns: each
#               colour takes one of eight models by the block's position, turned about y by 0, 90, 180 or 270
#               degrees, plain or mirrored (every face's texture flipped), so a floor of them shows no stripes. Option
#               turns "overlay" (with option rock, no neon): the eight turns are the overlay's alone, mirrored on every
#               face and turned on the top and bottom only, while the rock under it stays as vanilla draws it; with
#               option variants (<texture>, <texture>_2 ...) each variant takes the eight, and option texture names the
#               overlay textures' base (default the block's id), so two blocks over different rocks can share them;
#               option render_type its models' (default minecraft:cutout)
#   pointed     vanilla's pointed dripstone in our textures (a PointedDripstoneBlock): a model per thickness (tip_merge,
#               tip, frustum, middle, base) and direction (down hanging, up standing) on vanilla's own model, two
#               crossed planes, with texture <id>_<down|up>_<thickness>; its item is held like vanilla's, with texture
#               item/<id>
#   jelly_cap   0.31.0: the jellyfish cap (block.JellyfishCapBlock, textures in tools/jellyfish_caps.py) in its four parts
#               (property part): rim, half a block thick, and body, a whole block, on the cap's underside, which glows
#               (drawn unshaded at full block light, without ambient occlusion) along with the lower edge of their sides
#               (<id>_side and its glow overlay); dome, a whole block, and dome_rim, half a block, stacked on them, ivory
#               all over (<id>_dome_side). The underside's parts take the tops <id>_top and <id>_top_2, the dome's the
#               deeper <id>_crown and <id>_crown_2, the underside <id>_under and <id>_under_2; each part in both looks,
#               turned four ways at random, so a cap's top and underside show no tiles. Its item places the body.
#   tree_fern, tree_fern_stem  0.44.0: the jungles' tree fern, its rings of fronds and its stem (tools/plants_jungle.py)
#   giant_cap   0.44.1: a block of a giant glowcap's cap (block.GiantGlowcapBlock) by day and lit: whole, half, or with its
#               flesh showing underneath; models and textures in tools/glowcaps.py
#   column      a block with ends of their own, standing or lying as vanilla's logs do: textures <id> and <id>_top
# Options: variants (how many textures: <id>, <id>_2, <id>_3; the game picks one per block from its position, so it
# never changes), weights (one per variant), drop (hanging_fern, litter: the item it drops), chance (litter: how often
# it drops it), resting (cross: a GlowbellBlock, drawn with <look>_resting while it rests), glow_under (shelf: the
# whole underside glows), shader_glow (default True; False keeps the glow overlay but leaves the block out of
# glowing_blocks.json and lists it under as_rock there, so under Complementary it is lit like rock even where it gives
# light, and only the overlay shines). A texture with an entry in textures.GLOW gets an emissive overlay.
# The ember crust's options (both of its blocks): its overlay textures ember_crust<variant>_side round the block and
# ember_crust<variant>_top on its top and its underside, three variants.
# Drawn cutout_mipped, so its basalt has the mipmaps vanilla's basalt has and looks the same at a distance, where the
# thin crack fades into it and only the light it gives shows.
EMBER_CRUST = {"texture": "ember_crust", "overlays": {"top": "_top", "side": "_side", "bottom": "_top"}, "variants": 3,
               "turns": "overlay", "shader_glow": False, "render_type": "minecraft:cutout_mipped"}
BLOCKS = {
    "band_stone": ("Band Stone", "cube"),
    "white_glow_flower": ("White Glow Flower", "cross"),
    "lantern_fungus": ("Lantern Fungus", "cross", {"variants": 2}),
    # a vine since 0.14.3, so a hanging column of roots joins up (Taran: "lantern roots texture should connect")
    "lantern_roots": ("Lantern Roots", "vine"),
    "lantern_roots_plant": ("Lantern Roots", "vine_body:lantern_roots", {"variants": 2}),
    # (0.26.2: the old Deep Gardens' plants, Lantern Lake's and the Ember Gardens', left the game; no world had grown
    # them since the vent field, 0.18.10. ERRemaps lets old worlds' go quietly.)
    # 0.27.2 (Taran, 2026-11-30: "Can you make the asurine geode sapphire instead and have all the crystals in this mod
    # look like recolored amethyst?"): the Blue Reaches' crystals are sapphire, vanilla's amethyst recoloured, in its four
    # sizes, growing from budding sapphire in the geodes' sapphire lining. The old asurine crystal and bud become the
    # sapphire cluster and the small bud in old worlds (ERRemaps); their crust goes quietly since 0.28.5.
    "sapphire_block": ("Block of Sapphire", "cube", {"texture": amethyst_looks.sprite("block/amethyst_block", "sapphire")}),
    "budding_sapphire": ("Budding Sapphire", "cube", {"texture": amethyst_looks.sprite("block/budding_amethyst", "sapphire")}),
    "small_sapphire_bud": ("Small Sapphire Bud", "crystal", {"amethyst": "small_amethyst_bud", "look": "sapphire", "drops": "silk"}),
    "medium_sapphire_bud": ("Medium Sapphire Bud", "crystal", {"amethyst": "medium_amethyst_bud", "look": "sapphire", "drops": "silk"}),
    "large_sapphire_bud": ("Large Sapphire Bud", "crystal", {"amethyst": "large_amethyst_bud", "look": "sapphire", "drops": "silk"}),
    "sapphire_cluster": ("Sapphire Cluster", "crystal", {"amethyst": "amethyst_cluster", "look": "sapphire", "drops": "cluster"}),
    "blue_glow_mushroom": ("Blue Glow Mushroom", "cross", {"variants": 3}),
    "blue_glow_vines": ("Blue Glow Vines", "vine", {"variants": 2}),
    "blue_glow_vines_plant": ("Blue Glow Vines", "vine_body:blue_glow_vines", {"variants": 5}),
    # 0.28.9, Taran's pick for the giant Skein's spine ("Rift trophy": "A spine mounts on your wall with its tip glowing
    # pale blue, one for each rift you have cleared"): the spine set in a piece of its shell on a wall, two blocks tall
    # (kind trophy). The spine's item places it; it drops the spine, once (the loot of kind tall).
    "rift_trophy": ("Rift Trophy", "trophy", {"no_item": True, "drop": "giant_skein_spine"}),
    # the silver fern's item stands it on a floor or hangs it on a wall (silver_wall_fern), like a torch
    "silver_fern": ("Silver Fern", "fern", {"variants": 3}),
    # ---- vegetation rework, part A: Upper Caves and Blue Reaches
    "weeping_ivy": ("Weeping Ivy", "vine", {"variants": 2, "dimmed": True}),   # greener in the lush caves (client/ClientSetup.greened)
    "weeping_ivy_plant": ("Weeping Ivy", "vine_body:weeping_ivy", {"variants": 3, "dimmed": True}),
    # (0.28.8: grotto ivy and the sage bush left the game, Taran: "Can you delete sage bushes, grotto ivy, and anything
    # else that's not used anymore?" Neither has grown since 0.14.0; ERRemaps turns old worlds' grotto ivy into Immersive
    # Weathering's ivy and lets their sage bushes go quietly.)
    "silver_frond": ("Silver Frond", "vine", {"variants": 2}),
    "silver_frond_plant": ("Silver Frond", "vine_body:silver_frond", {"variants": 2}),
    "tall_silver_fern": ("Tall Silver Fern", "tall_fern", {"variants": 2, "skirt": "silver_fern_fan"}),
    "silver_wall_fern": ("Hanging Silver Fern", "hanging_fern", {"variants": 2, "drop": "silver_fern"}),
    "ivory_bracket": ("Ivory Bracket", "shelf", {"variants": 2, "glow_under": True}),
    # 0.31.0 (Taran, 2026-12-01: "Can you make the glowing jellyfish caps?"): wide ivory caps on the halls' walls and on
    # stems over their ledges, built of this block (world.feature.JellyCapFeature). Under Complementary it is lit as rock
    # (shader_glow False), so a cap's top stays ivory lit by its own light and only its underside and rim glow, instead
    # of the whole cap shining like a lamp.
    "jellyfish_cap": ("Jellyfish Cap", "jelly_cap", {"shader_glow": False}),
    # 0.31.0: the caps' strands, fine threads of glowing gold with droplets of light (jellyfish_caps.py), thinner than the
    # lantern roots that hang from the cavern's ceilings, as the threads under the caps in Taran's picture
    "jellyfish_strands": ("Jellyfish Strands", "vine", {"variants": 2}),
    "jellyfish_strands_plant": ("Jellyfish Strands", "vine_body:jellyfish_strands", {"variants": 2}),
    "gold_threads": ("Gold Threads", "vine", {"variants": 2}),
    "gold_threads_plant": ("Gold Threads", "vine_body:gold_threads", {"variants": 2}),
    "glowbell": ("Glowbell", "cross", {"variants": 2, "resting": True}),
    "pagoda_fungus": ("Pagoda Fungus", "tall", {"variants": 2}),
    "blue_lichen": ("Blue Lichen", "lichen", {"variants": 5}),
    # 0.21.7: the streaks down the noise rifts' walls, climbable like vines (Taran's card: "Climbable lichen streaks")
    "thick_blue_lichen": ("Thick Blue Lichen", "lichen", {"variants": 4}),
    # (0.28.5: the glittering sapphire crust over the Deep Blue Rift's asurine left, Taran's pick on the crust card:
    # "Remove the crust". ERRemaps lets old worlds' go quietly, and the asurine crust before it.)
    # ---- vegetation rework, part B: Deep Gardens (no green) and Basalt Galleries. Of its Deep Gardens plants only the pool
    # pearls stay (0.26.2), on the upper caves' pool beds; the amber shards grow in the Wasteland.
    "pool_pearls": ("Pool Pearls", "carpet", {"variants": 2}),
    # 0.27.2: vanilla's large amethyst bud in ambers (amethyst_looks.py), as the shard's size is the large bud's
    "amber_shard": ("Amber Shard", "crystal", {"amethyst": "large_amethyst_bud", "look": "amber"}),
    "cinder_bloom": ("Cinder Bloom", "cross", {"variants": 2}),
    "ash_fern": ("Ash Fern", "cross", {"variants": 2, "shader_glow": False}),
    "smoulder_lichen": ("Smoulder Lichen", "lichen", {"variants": 2}),
    # Upper Caves rework: the Frost Fern Grotto and the frozen Root Vaults (their ferns, frost and icicles are
    # Immersive Weathering's)
    "frost_moss": ("Frost Moss", "cube"),
    # 0.27.7: the clear ice of the cold caves' frozen falls, see-through as vanilla's ice is; it has no item, and silk
    # touch gives vanilla's ice (only to silk touch, as vanilla's ice drops nothing else)
    "waterfall_ice": ("Waterfall Ice", "cube", {"render_type": "minecraft:translucent", "no_item": True, "drop": "minecraft:ice",
                                                "silk": True}),
    "frost_moss_carpet": ("Frost Moss Carpet", "moss_carpet", {"texture": "frost_moss"}),
    "frost_aster": ("Frost Aster", "cross", {"variants": 2}),
    "snowbell": ("Snowbell", "cross", {"variants": 2}),
    "frostberry_vine": ("Frostberry Vine", "vine", {"variants": 2}),
    "frostberry_vine_plant": ("Frostberry Vine", "vine_body:frostberry_vine", {"variants": 3}),
    # 0.38.8: shares its block with up to three layers of snow (HoarfrostBlock, option snow: the snow's parts in its
    # blockstate) and drops nothing but that snow's drops (Taran: "It also should not drop anything when broken")
    "hoarfrost": ("Hoarfrost", "lichen", {"variants": 2, "snow": 3, "drops": "snow"}),
    # the sinkholes and the oasis hollows
    "trailing_grass": ("Trailing Grass", "vine", {"variants": 2}),
    "trailing_grass_plant": ("Trailing Grass", "vine_body:trailing_grass", {"variants": 2}),
    "fan_palm": ("Fan Palm", "tall", {"variants": 2, "dimmed": True}),   # greener in a jungle (client/ClientSetup.greened)
    "oasis_grass": ("Oasis Grass", "cross", {"variants": 3, "weights": [3, 2, 2]}),
    "dune_lily": ("Dune Lily", "cross", {"variants": 2}),
    # 0.5: the lifeless Basalt Galleries' glowing rock (the cinder chains their climbs hung in place of vines, which no
    # world has made since 0.8.0, left the game in 0.28.8; ERRemaps lets old worlds' go quietly). 0.22.9 (Taran, 2026-11-25: "re-add ember crust to light up the lower Galleries but give it a
    # texture that blends in better with the basalt"): the ember crust is vanilla's basalt crazed with fine cracks, a few
    # still glowing lava orange (tools/minerals.py; 0.24.1, Taran's cards "Crazed crust" and "Lava orange"), the smooth
    # ember crust smooth basalt with the same cracks, so each is the stone round it. Three crazings to a face, each turned
    # or mirrored on its own over the rock, which stays as vanilla draws it (option turns "overlay"). They give light, but
    # under Complementary they are lit as rock (shader_glow False: ShaderGlow leaves them out), so only their cracks glow
    # and not the basalt.
    "ember_crust": ("Ember Crust", "glow_cube", dict(EMBER_CRUST, rock="basalt")),
    "smooth_ember_crust": ("Smooth Ember Crust", "glow_cube", dict(EMBER_CRUST, rock="smooth_basalt")),
    # (0.20.1's glow ice, the deep Frost Fern Grotto's glowing veins, left the game in 0.20.7: Taran, "Remove glow ice".)
    # (The Galleries' invisible lava glow left the game in 0.22.4, Taran: "remove the invisible light sources".)
    # A Mossback's den (creature.MossbackDen): trampled moss and gnawed bone on a den gate's upper landing. It drops
    # nothing, so nobody can carry one off to farm lizards.
    # 0.28.6: and in a frost family's frost moss (option frost: MossbackDen.FROST), so a frost den's middle matches its nest
    "mossback_den": ("Mossback Den", "moss_carpet", {"texture": "mossback_den", "frost": "mossback_den_frost"}),
    # 0.28.6, the dens' look (Taran, 2026-11-30: "Can you improve the look of Mossback dens?"; textures in
    # tools/den_looks.py, laid out by world.feature.DenLair): the nest's bedding round the den, four looks of moss
    # (trampled, fronds dragged in, a lizard's scoop, gnawed bone) and the same four in frost moss, with faint glowing
    # specks (under the shader only the specks glow, shader_glow False); and the rim of heaped moss round it, piled in
    # layers like snow (kind layers). The bedding drops nothing, as the den doesn't, so nobody carries a den off.
    # (0.32.4 took out the bone scraps, the bone heap, the spore stalks, the claw marks and the shed skins: a den has a
    # few vanilla bone blocks instead. Taran: "In Mossback dens can you remove the bone piles, the bone scraps, the shed
    # skin, the spore stalks, and the claw marks? Scatter a few bone blocks instead.")
    "mossback_nest": ("Mossback Nest", "litter", {"variants": 8, "shader_glow": False}),
    "moss_heap": ("Heaped Moss", "layers", {"top": "minecraft:block/moss_block", "side": "minecraft:block/moss_block",
                                            "drop": "minecraft:moss_carpet"}),
    "frost_moss_heap": ("Heaped Frost Moss", "layers", {"top": f"{MOD}:block/frost_moss", "side": f"{MOD}:block/frost_moss",
                                                        "drop": "frost_moss_carpet"}),
    # Deep Gardens, the vent field (textures.py's vent field section has Taran's look rules): black dripstone and the
    # giant mushrooms' pale stem; then the glowing blocks, each in the four neon colours (block.Neon), and the seeps'
    # dim light blue crust. Round 3: the vents and spires are vanilla blackstone (vent rock and live vent rock left the
    # game, ERRemaps), so the neon blocks on them are drawn over it (option rock), and the black dripstone has its
    # pointed dripstone, vanilla's recoloured (block.PointedBlackDripstoneBlock).
    "black_dripstone": ("Black Dripstone", "flowstone"),
    "pointed_black_dripstone": ("Pointed Black Dripstone", "pointed"),
    "pale_stem": ("Pale Stem", "cube"),
    # round 3: the glow mat is a film over vanilla deepslate (tools/glow_mat_looks.py), the thin glow mat the sparser
    # film of a patch's outer ring; the giant glow caps have a skin, a rim and gills (tools/vent_caps.py, 0.48.3)
    "glow_mat": ("Glow Mat", "glow_cube", {"neon": True, "rock": "deepslate", "overlays": {"top": "_top", "side": "_side"},
                                          "turns": True}),
    "thin_glow_mat": ("Thin Glow Mat", "glow_cube", {"neon": True, "rock": "deepslate",
                                                    "overlays": {"top": "_top", "side": "_side"}, "turns": True}),
    "glow_cap": ("Glow Cap", "element", {"neon": True, "make": vent_caps.make}),
    "vent_crown": ("Vent Crown", "glow_cube", {"neon": True, "rock": "blackstone"}),
    # 0.19.4's spire tip knobs on every face, over blackstone (round 4, Taran: "The vent bead texture was better
    # before"; card pick "Old knobs over blackstone"). It caps the small spires, mixes with the crown over a live vent's
    # top and runs down its walls, outside and in. (Round 4 also retired den fissure, vent glow and throat vein: beads
    # took their places.)
    "vent_beads": ("Vent Beads", "glow_cube", {"neon": True, "rock": "blackstone"}),
    "seep_crust": ("Seep Crust", "glow_cube"),
    # 0.20.2: the vent field's plant life (tools/plants_vent.py), grown by its dressing (GardensDress.plants). The grass
    # comes in three heights and the mat's colour (option neon: a model list per colour, textures <id>_<colour>), drops
    # only to shears (option shears), and a stilt mantis crops it to stubble that regrows (no item, no drop). The tube
    # worms and the small mushrooms are 3D models (kinds tube_worms and mushrooms); the glowworm threads and the seep
    # reeds are light blue only. None gives light: only their glow overlays shine.
    "filament_tuft": ("Filament Tuft", "cross", {"neon": True, "variants": 2, "shears": True}),
    "filament_grass": ("Filament Grass", "cross", {"neon": True, "variants": 2, "shears": True}),
    "tall_filament_grass": ("Tall Filament Grass", "tall", {"neon": True, "variants": 2, "shears": True}),
    "grazed_filament_grass": ("Grazed Filament Grass", "cross", {"neon": True, "variants": 2, "no_item": True}),
    "tube_worms": ("Tube Worms", "tube_worms", {"neon": True}),
    # 0.20.6: tube worms on a wall (the vents' steep lower walls), a block of their own so they keep to their wall
    # (the floor worms are set off a little by position); no item: they drop the tube worms and pick as them
    "wall_tube_worms": ("Tube Worms", "wall_tube_worms", {"neon": True, "no_item": True}),
    "glowworm_threads": ("Glowworm Threads", "vine", {"variants": 2}),
    "glowworm_threads_plant": ("Glowworm Threads", "vine_body:glowworm_threads", {"variants": 2}),
    "seep_reeds": ("Seep Reeds", "cross", {"variants": 2}),
    "tall_seep_reeds": ("Tall Seep Reeds", "tall", {"variants": 2}),
    # 0.21.7, the Blue Reaches polish: reeds by the rifts' water to hide in (Taran's card pick: "Silver cattails"),
    # drawn as glow sedge since 0.22.8 (Taran's later pick: "Glow Sedge"); the id stays, so worlds keep their reeds
    "silver_cattails": ("Glow Sedge", "cattails", {"variants": 3}),
    "neon_mushrooms": ("Neon Mushrooms", "mushrooms", {"neon": True}),
    # ---- the Nether
    # 0.34.6 (Taran, 2026-12-02: "Replace gravel in the nether with a new nether gravel. It should have a similar texture to
    # gravel, be the same red as netherack, fall like gravel, and burn forever like netherack."): vanilla's gravel
    # recoloured to netherrack's reds as the game loads (tools/nether_gravel.py), a FallingBlock that burns forever as
    # netherrack does (tag infiniburn_overworld) and drops as gravel does (option drops "gravel": flint now and then).
    # The Nether's world generation makes it wherever it made gravel (world.nether.NetherGravel).
    "nether_gravel": ("Nether Gravel", "cube", {"texture": nether_gravel.SPRITE, "drops": "gravel"}),
    # 0.36.1 (Taran's Terrain Slabs card: "A nether gravel slab of its own"): half a block of it that falls as gravel
    # falls and burns forever as the block does, six from three blocks in a row as Terrain Slabs' gravel slab is made;
    # the pack's Terrain Slabs lays it on nether gravel's steps as it lays its gravel slab on gravel's
    # (block.NetherGravelSlabBlock). Laid, it drops as Terrain Slabs' gravel slab does (option drops "gravel_slab").
    "nether_gravel_slab": ("Nether Gravel Slab", "slab", {"texture": nether_gravel.SPRITE, "full": "nether_gravel",
                                                          "drops": "gravel_slab"}),
    # ---- the temperate lands (biome overhaul, Phase 2, 0.39.9; textures in tools/plants_temperate.py)
    # wisteria: flowering leaves on a tree of vanilla acacia wood (no new wood: Taran's card), purple on most trees and
    # white on about one in four, and the blossoms hanging from them 2 to 5 blocks, which drop petals as cherry leaves do
    "wisteria_leaves": ("Wisteria Leaves", "leaves", {"variants": 3, "fringe": "wisteria_fringe"}),
    "white_wisteria_leaves": ("White Wisteria Leaves", "leaves", {"variants": 3, "fringe": "white_wisteria_fringe"}),
    "wisteria_blossoms": ("Wisteria Blossoms", "vine", {"variants": 2, "template": "wisteria_blossoms"}),
    "wisteria_blossoms_plant": ("Wisteria Blossoms", "vine_body:wisteria_blossoms", {"variants": 2, "template": "wisteria_blossoms"}),
    "white_wisteria_blossoms": ("White Wisteria Blossoms", "vine", {"variants": 2, "template": "wisteria_blossoms"}),
    "white_wisteria_blossoms_plant": ("White Wisteria Blossoms", "vine_body:white_wisteria_blossoms", {"variants": 2, "template": "wisteria_blossoms"}),
    # shelves of bracket fungus on the trunks of old oaks and dark oaks (Taran's card: pale cream under a grey-brown top)
    "bracket_fungus": ("Bracket Fungus", "shelf", {"variants": 2, "fan": True}),
    # Small domes on the darkest wood floors, lit a soft light blue only at night (block.NightGlowcapBlock).
    "pale_glowcap": ("Pale Glowcap", "night_caps"),
    # clover lying low like vanilla's pink petals, its leaves the grass's colour, white heads over them
    "clover": ("Clover", "clover"),
    "steam_vent": ("Steam Vent", "vent"),
    "golden_spring_mat": ("Golden Spring Mat", "cube"),
    "amber_spring_mat": ("Amber Spring Mat", "cube"),
    # 0.42.0 (biome overhaul, Phase 4), the dry lands. The Salt Flats: white crust cracked into polygons, smooth pans in
    # the lows and under the pools, yellow and then orange crust ringing some pools (the plan's bright spots of warm colour)
    "salt_crust": ("Salt Crust", "crust", {"variants": 2}),
    "salt_pan": ("Salt Pan", "cube"),
    "yellow_salt_crust": ("Yellow Salt Crust", "crust", {"variants": 2}),
    "orange_salt_crust": ("Orange Salt Crust", "crust", {"variants": 2}),
    # Wetland plants shared by the swamps, savanna pools and oases.
    "sedge": ("Sedge", "cross", {"variants": 3, "dimmed": True}),
    "tall_sedge": ("Tall Sedge", "tall", {"variants": 2, "dimmed": True}),
    "floating_reed_mat": ("Floating Reed Mat", "reed_mat", {"variants": 2}),
    # Phase 5. The low fronds use the flat, rotated carpet plane, with no raised bundles.
    # (0.43.3: the wet lands' plants are dimmed where the land's grass is dark, client/ClientSetup.blockColours.)
    "duckweed": ("Duckweed", "carpet", {"variants": 3, "dimmed": True}),
    "cattails": ("Cattails", "cattails", {"variants": 5, "dimmed": True}),
    # 0.43.3: what a swamp cypress sends up out of the mud and water round it, in its own bark
    "cypress_knee": ("Cypress Knee", "knee"),
    "hanging_moss": ("Hanging Moss", "vine", {"variants": 3, "template": "hanging_moss"}),
    "hanging_moss_plant": ("Hanging Moss", "vine_body:hanging_moss", {"variants": 3, "template": "hanging_moss", "above": wet_tiles.MOSS_LENGTHS}),
    # 0.44.0, the jungles: a tree fern's crown (block.TreeFernBlock, by itself on the ground a young fern) and its stem, a
    # block at a time like bamboo; models and textures in tools/plants_jungle.py. The stem has no item: it is lifted by
    # bone meal, and drops a stick now and then.
    "tree_fern": ("Tree Fern", "tree_fern"),
    "tree_fern_stem": ("Tree Fern Stem", "tree_fern_stem", {"no_item": True, "drop": "minecraft:stick", "chance": 0.4}),
    # 0.44.0: the ferns down the wet ravines' walls, the Silver Fern Rifts' hanging fern in the tree ferns' deep greens
    "wall_fern": ("Hanging Fern", "hanging_fern", {"variants": 2}),
    # 0.44.1, the Glowcap Isles: the giant glowcaps' caps, plain by day and shining by night, and their stems. Cut down they
    # give small ones, as vanilla's huge mushrooms do; Silk Touch takes the block.
    "giant_glowcap": ("Giant Glowcap", "giant_cap", {"drops": "mushroom", "small": "pale_glowcap", "shader_glow": False}),
    "giant_glowcap_stem": ("Giant Glowcap Stem", "column", {"silk": True}),
    # 0.44.1, the fens: tufts of white cotton on thin stalks over the wet ground
    "cottongrass": ("Cottongrass", "cross", {"variants": 3}),
    # 0.45.0 (Phase 6), the coasts: the dunes' grass, thrift on the cliffs' tops, and the white cliffs' chalk with flint in it
    "beach_grass": ("Beach Grass", "cross", {"variants": 3}),
    "tall_beach_grass": ("Tall Beach Grass", "tall", {"variants": 2}),
    "sea_thrift": ("Sea Thrift", "cross", {"variants": 3}),
    "chalk": ("Chalk", "chalk", {"looks": 3}),
    "flinty_chalk": ("Flinty Chalk", "chalk", {"looks": 2, "drops": "flint", "ends": "chalk"}),
    # 0.46.3, the Upper Caves under the lands. The Painted Caves' selenite, vanilla's amethyst drawn in milky white
    # (amethyst_looks.py), as every crystal of the mod is; it is soft, and comes off the rock whole.
    "small_selenite_bud": ("Small Selenite Bud", "crystal", {"amethyst": "small_amethyst_bud", "look": "selenite"}),
    "medium_selenite_bud": ("Medium Selenite Bud", "crystal", {"amethyst": "medium_amethyst_bud", "look": "selenite"}),
    "large_selenite_bud": ("Large Selenite Bud", "crystal", {"amethyst": "large_amethyst_bud", "look": "selenite"}),
    "selenite_cluster": ("Selenite Cluster", "crystal", {"amethyst": "amethyst_cluster", "look": "selenite"}),
    # The Glowworm Caverns' lights: glowworms under a ceiling, one to three handfuls of them (glowworms.py)
    "glowworms": ("Glowworms", "glowworms", {"glow_under": True}),
    # 0.47.0, the element caves' rocks, crystals and blooms (element_blocks.py), and the Deep Gardens' Blacklight Caps
    **element_blocks.BLOCKS,
    # 0.49.3, the caves close under swamps and along rivers: their rock, what glows in them, and the water running down
    # their walls (wet_caves.py)
    **wet_caves.BLOCKS,
    # 0.51.1, the Deep Dark's plants, which grow out of sculk (sculk_plants.py)
    **sculk_plants.BLOCKS,
}
NO_DROP = {"band_stone", "mossback_den", "grazed_filament_grass",
           # 0.49.3: water running down a wall
           "trickle",
           # 0.28.6: a den's bedding, as the den itself
           "mossback_nest",
           # 0.27.2: like budding amethyst, budding sapphire drops nothing, even to Silk Touch
           "budding_sapphire"}
# The vent field's blocks: rock, never growth to /depths census (the whole blocks count as floor and ceiling).
VENT_FIELD_BLOCKS = {"black_dripstone", "pointed_black_dripstone", "pale_stem", "glow_mat", "thin_glow_mat", "glow_cap", "vent_crown",
                     "vent_beads", "seep_crust", "giant_blacklight_cap"}
# Blocks left out of esoterra_depths:plants: rock-like ground, which /depths census counts as floor, not growth, the
# lifeless blocks of the Galleries, the litter round the dens and the vent field's whole blocks.
NOT_PLANTS = NO_DROP | {"steam_vent", "golden_spring_mat", "amber_spring_mat", "chalk", "flinty_chalk",
                        "salt_crust", "salt_pan", "yellow_salt_crust", "orange_salt_crust",
                        "frost_moss", "ember_crust", "smooth_ember_crust", "sapphire_block", "rift_trophy",
                        "waterfall_ice", "nether_gravel", "nether_gravel_slab"} | VENT_FIELD_BLOCKS | set(element_blocks.STONE) \
    | set(wet_caves.ROCKS)

# Blocks in vanilla tags: vines climb like weeping vines.
BLOCK_TAGS = {
    ("minecraft", "climbable"): ["blue_glow_vines", "blue_glow_vines_plant",
                                 # 0.39.9: wisteria's hanging blossoms
                                 "wisteria_blossoms", "wisteria_blossoms_plant", "white_wisteria_blossoms", "white_wisteria_blossoms_plant",
                                 # vegetation rework, part A: the new vines
                                 "weeping_ivy", "weeping_ivy_plant", "silver_frond", "hanging_moss", "hanging_moss_plant",
                                 "silver_frond_plant", "gold_threads", "gold_threads_plant",
                                 # Upper Caves rework
                                 "frostberry_vine", "frostberry_vine_plant", "trailing_grass", "trailing_grass_plant",
                                 # 0.21.7: the lichen streaks down the noise rifts' walls
                                 "thick_blue_lichen",
                                 # 0.51.1: the torn skin hanging in the Deep Dark
                                 "sculk_shroud", "sculk_shroud_plant"],
    # Frost moss is ground, as vanilla's moss is: ferns, flowers and saplings grow on it (Immersive Weathering's frosty
    # ferns only grow on #minecraft:dirt), and moss patches may spread over it.
    ("minecraft", "dirt"): ["frost_moss", "peat"],
    ("minecraft", "mineable/hoe"): ["golden_spring_mat", "amber_spring_mat", "frost_moss", "frost_moss_carpet",
                                    # 0.28.6: a den's heaped moss, as vanilla's moss
                                    "moss_heap", "frost_moss_heap",
                                    # 0.39.9: wisteria's leaves and clover, as vanilla's leaves and pink petals
                                    "wisteria_leaves", "white_wisteria_leaves", "clover",
                                    # 0.51.1: as vanilla's sculk
                                    "sculk_ears"],
    ("minecraft", "mineable/pickaxe"): ["steam_vent", "chalk", "flinty_chalk", "salt_crust", "salt_pan", "yellow_salt_crust", "orange_salt_crust", "sapphire_block", "budding_sapphire", "small_sapphire_bud", "medium_sapphire_bud", "large_sapphire_bud",
                                        "sapphire_cluster", "amber_shard", "ember_crust", "smooth_ember_crust",
                                        # 0.47.0: the element caves' rocks and crystals
                                        *element_blocks.STONE,
                                        # 0.49.3: the river caves' marble
                                        *wet_caves.MARBLE,
                                        # 0.46.3: the Painted Caves' selenite
                                        "small_selenite_bud", "medium_selenite_bud", "large_selenite_bud", "selenite_cluster",
                                        # the Deep Gardens: the vent field's dripstone, and the neon blocks grown on its rock
                                        "black_dripstone", "pointed_black_dripstone", "glow_mat", "thin_glow_mat", "vent_crown",
                                        "vent_beads", "seep_crust",
                                        # 0.23.1: the rune stones (any tool breaks them, a pickaxe best, as their stone)
                                        *rune_stones.BLOCK_IDS,
                                        # 0.27.7: the frozen falls' ice, as vanilla's ice
                                        "waterfall_ice",
                                        # 0.30.0: the stone chest, as the deepslate it is carved from; 0.34.8: the
                                        # blackstone, nether brick, purpur and sandstone chests, as their stones
                                        *stone_chest.CHESTS,
                                        # 0.38.7: the surface ruins' glyph stones, as their stones
                                        *surface_ruins.GLYPHS_IDS],
    ("minecraft", "mineable/axe"): ["foxfire", "ivory_bracket", "jellyfish_cap", "blue_lichen", "thick_blue_lichen", "smoulder_lichen",
                                    # Deep Gardens round 2: the giant mushrooms
                                    "pale_stem", "glow_cap", "giant_blacklight_cap",
                                    # 0.39.9: the temperate woods' bracket fungus, as the Ivory Bracket
                                    "bracket_fungus",
                                    # 0.43.3: wood of the trees they stand round
                                    "cypress_knee",
                                    # 0.44.0: a tree fern's fibrous stem
                                    "tree_fern_stem",
                                    # 0.44.1: the giant glowcaps, as vanilla's huge mushrooms
                                    "giant_glowcap", "giant_glowcap_stem"],
    # 0.27.7: no snow lies on a frozen fall, as none lies on vanilla's ice.
    ("minecraft", "snow_layer_cannot_survive_on"): ["waterfall_ice"],
    # 0.27.2: sapphire chimes underfoot and when struck by an arrow, as amethyst does
    ("minecraft", "crystal_sound_blocks"): ["sapphire_block", "budding_sapphire",
                                             # 0.47.0: and so do the Kunzite Halls' great crystals
                                             "kunzite_crystal", "hiddenite_crystal", "spodumene_crystal"],
    # 0.34.6: nether gravel is dug as gravel is, burns forever as netherrack does (a fire on it never goes out, in every
    # dimension: the Nether's and the End's infiniburn tags take in the overworld's), and is in gravel's other tags
    # (endermen carry it, bamboo grows on it, sculk spreads over it)
    # (0.36.1: its slab too, which is a slab to the game as Terrain Slabs' gravel slab is)
    ("minecraft", "mineable/shovel"): ["nether_gravel", "nether_gravel_slab", "peat"],
    ("minecraft", "infiniburn_overworld"): ["nether_gravel", "nether_gravel_slab"],
    ("minecraft", "enderman_holdable"): ["nether_gravel"],
    ("minecraft", "bamboo_plantable_on"): ["nether_gravel"],
    ("minecraft", "sculk_replaceable"): ["nether_gravel", "nether_gravel_slab"],
    ("forge", "gravel"): ["nether_gravel"],
    ("minecraft", "slabs"): ["nether_gravel_slab"],
    # 0.34.8: piglins guard every stone chest as they guard vanilla's chests (breaking one near them angers them; opening
    # one does already, as it is a chest), the bastions' blackstone chests above all
    ("minecraft", "guarded_by_piglins"): [*stone_chest.CHESTS],
    # 0.38.8: trees grow through hoarfrost as through glow lichen, so frost over one tree's leaves leaves no hole in the
    # crown of a tree grown beside it later (LeafFrostFeature)
    ("minecraft", "replaceable_by_trees"): ["hoarfrost",
                                            # 0.39.9: the temperate lands' low growth, as vanilla's vines and grass
                                            "wisteria_blossoms", "wisteria_blossoms_plant", "white_wisteria_blossoms",
                                            "white_wisteria_blossoms_plant", "clover", "pale_glowcap",
                                            # 0.42.0: the wetland's sedge, as vanilla's grass
                                            "sedge", "tall_sedge", "cottongrass", "hanging_moss", "hanging_moss_plant",
                                            # 0.44.0: a young tree fern gives way to a tree, and so does a grown one's crown
                                            "tree_fern",
                                            # 0.45.0: the coasts' grass and thrift
                                            "beach_grass", "tall_beach_grass", "sea_thrift"],
    # 0.39.9: wisteria's leaves are leaves (decay, hoes, swords, the blossoms hang from them) and, as cherry leaves, flowers
    # bees visit; clover is a flower bed as pink petals are; the blossoms are climbed as weeping vines are
    ("minecraft", "leaves"): ["wisteria_leaves", "white_wisteria_leaves"],
    ("minecraft", "flowers"): ["wisteria_leaves", "white_wisteria_leaves", "clover", "sea_thrift"],
    ("minecraft", "sword_efficient"): ["wisteria_blossoms", "wisteria_blossoms_plant", "white_wisteria_blossoms",
                                       "white_wisteria_blossoms_plant", "clover", "pale_glowcap", "sedge", "tall_sedge", "cottongrass",
                                       "duckweed", "cattails", "hanging_moss", "hanging_moss_plant", "tree_fern", "wall_fern",
                                       "beach_grass", "tall_beach_grass", "sea_thrift"],
}
# Vanilla growth that /depths census counts as plants, with every block above but those in NOT_PLANTS (tag
# esoterra_depths:plants).
VANILLA_PLANTS = ["minecraft:cave_vines", "minecraft:cave_vines_plant", "minecraft:glow_lichen", "minecraft:moss_carpet", "minecraft:fern",
                  "minecraft:grass", "minecraft:large_fern", "minecraft:hanging_roots", "minecraft:azalea", "minecraft:flowering_azalea",
                  "minecraft:brown_mushroom", "minecraft:sea_pickle", "minecraft:seagrass", "minecraft:tall_seagrass", "minecraft:spore_blossom",
                  # Immersive Weathering's, which the cold caves grow since 0.4.1
                  *({"id": f"immersive_weathering:{b}", "required": False} for b in ("frosty_fern", "frosty_grass", "icicle", "frost"))]

# A crystal points along its facing; the model points up. These are vanilla amethyst's turns.
FACE6 = {"down": {"x": 180}, "east": {"x": 90, "y": 90}, "north": {"x": 90}, "south": {"x": 90, "y": 180}, "up": {}, "west": {"x": 90, "y": 270}}
# The shelf and wall plant models stick out north from a wall to their south.
FACE4 = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270}}
# A sheet's model lies against the block to its north; vanilla glow lichen's turns for the other five faces.
LICHEN_TURNS = {"north": {}, "east": {"y": 90, "uvlock": True}, "south": {"y": 180, "uvlock": True}, "west": {"y": 270, "uvlock": True},
                "up": {"x": 270, "uvlock": True}, "down": {"x": 90, "uvlock": True}}
FACES = ["down", "east", "north", "south", "up", "west"]

# Model templates (models/block/template/<name>.json). The *_glow ones draw each plane a second time with the overlay
# texture #glow at full block light (Forge's forge_data), so the overlay's pixels glow in the dark. The light is baked
# into the quads, which vanilla's renderer and Embeddium both merge with the world's light.
EMISSIVE = {"forge_data": {"block_light": 15}}


def _cross_planes(key, extra):
    """Vanilla's cross: two planes turned 45 degrees."""
    turn = {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True}
    return [dict({"from": [0.8, 0, 8], "to": [15.2, 16, 8], "rotation": turn, "shade": False,
                  "faces": {"north": {"uv": [0, 0, 16, 16], "texture": key}, "south": {"uv": [0, 0, 16, 16], "texture": key}}}, **extra),
            dict({"from": [8, 0, 0.8], "to": [8, 16, 15.2], "rotation": turn, "shade": False,
                  "faces": {"west": {"uv": [0, 0, 16, 16], "texture": key}, "east": {"uv": [0, 0, 16, 16], "texture": key}}}, **extra)]


def _flat(key, extra, tint=False):
    """A plane just above the floor."""
    look = dict({"texture": key}, **({"tintindex": 0} if tint else {}))
    return [dict({"from": [0, 0.25, 0], "to": [16, 0.25, 16],
                  "faces": {"up": {"uv": [0, 0, 16, 16], **look}, "down": {"uv": [0, 16, 16, 0], **look}}}, **extra)]


def _sheet(key, extra):
    """Vanilla glow lichen's plane, just off the face of the block to the north."""
    return [dict({"from": [0, 0, 0.1], "to": [16, 16, 0.1],
                  "faces": {"north": {"uv": [16, 0, 0, 16], "texture": key}, "south": {"uv": [0, 0, 16, 16], "texture": key}}}, **extra)]


def _layers(n):
    """A heap n layers of two pixels high: vanilla's snow_height model, with a #top and a #side."""
    h = 2 * n
    faces = {"down": {"uv": [0, 0, 16, 16], "texture": "#top", "cullface": "down"},
             "up": dict({"uv": [0, 0, 16, 16], "texture": "#top"}, **({"cullface": "up"} if n == 8 else {}))}
    for f in ("north", "east", "south", "west"):
        faces[f] = {"uv": [0, 16 - h, 16, 16], "texture": "#side", "cullface": f}
    return {"parent": "minecraft:block/block", "textures": {"particle": "#side"},
            "elements": [{"from": [0, 0, 0], "to": [16, h, 16], "faces": faces}]}


def _cube(keys, extra):
    """A whole block's cube, like vanilla's block/cube: keys maps each face drawn to its texture, each face culled
    against the block beside it."""
    return [dict({"from": [0, 0, 0], "to": [16, 16, 16],
                  "faces": {f: {"texture": k, "cullface": f} for f, k in keys.items()}}, **extra)]


# A glowing whole block's overlay: unshaded, so its glow is as bright on every face, at full block light.
CUBE_GLOW = dict(EMISSIVE, shade=False)
SIDES = ("north", "east", "south", "west")

# The vanilla rocks a glowing block can be drawn over (kind glow_cube, option rock): the texture of the rock's top and
# bottom, then of its sides, as vanilla's own model draws them (cube_column's end and side). These are the only vanilla
# textures our models name; the check in block_assets refuses any other, as the game would show a typo as a purple and
# black square.
ROCKS = {"blackstone": ("minecraft:block/blackstone_top", "minecraft:block/blackstone"),
         "deepslate": ("minecraft:block/deepslate_top", "minecraft:block/deepslate"),
         # 0.22.9: the Galleries' two stones, under the ember crust's cracks
         "basalt": ("minecraft:block/basalt_top", "minecraft:block/basalt_side"),
         "smooth_basalt": ("minecraft:block/smooth_basalt", "minecraft:block/smooth_basalt")}
VANILLA_TEXTURES = {t for pair in ROCKS.values() for t in pair} | {
    "minecraft:block/moss_block",  # 0.28.6: the dens' heaped moss; 0.43.3: on the cypress knees too
    "minecraft:block/spruce_log"}  # 0.43.3: the cypresses' bark, on their knees
# Sprites the game makes from vanilla's textures as it loads (the paletted_permutations atlas source): the crystals'
# amethyst (0.27.2) and nether gravel's gravel (0.34.6).
RECOLOURED = amethyst_looks.SPRITES | nether_gravel.SPRITES
# An overlay's face groups, and the faces of the cube each covers.
OVERLAY_FACES = {"top": ("up",), "side": SIDES, "bottom": ("down",)}


def overlays(opts):
    """A glow_cube over a rock: its face groups with an overlay and their textures' suffixes (option overlays; by
    default one texture on every face)."""
    return opts.get("overlays", {g: "" for g in OVERLAY_FACES})


def rock_template(groups):
    """The name of the rock template whose overlay covers these face groups: rock_top_side_bottom_glow and so on."""
    return "rock_" + "_".join(g for g in OVERLAY_FACES if g in groups) + "_glow"


def _rock_overlay(groups):
    """A vanilla rock's block with our overlay over the faces of some face groups: the rock as vanilla's cube_column
    draws it (#rock_end on its top and bottom, #rock_side round it), then on each group's faces (OVERLAY_FACES) our
    cutout overlay #<group>, shaded and lit by the world like the rock, and over that the overlay's glow #<group>_glow,
    unshaded at full block light. The three lie on the same planes and are drawn in order, so each covers the one
    before wherever it has pixels."""
    rock = _cube(dict({"down": "#rock_end", "up": "#rock_end"}, **{f: "#rock_side" for f in SIDES}), {})
    over = _cube({f: "#" + g for g in OVERLAY_FACES if g in groups for f in OVERLAY_FACES[g]}, {})
    glow = _cube({f: f"#{g}_glow" for g in OVERLAY_FACES if g in groups for f in OVERLAY_FACES[g]}, CUBE_GLOW)
    return {"parent": "minecraft:block/block", "textures": {"particle": "#rock_side"}, "elements": rock + over + glow}


# Vanilla's pointed dripstone item (kind pointed): a flat sprite, held turned side on.
POINTED_ITEM_DISPLAY = {
    "thirdperson_righthand": {"rotation": [0, 100, 0], "translation": [-1, -1, 0], "scale": [0.9, 0.9, 0.9]},
    "firstperson_righthand": {"rotation": [0, 100, 0], "translation": [0, -2, 0], "scale": [0.9, 0.9, 0.9]},
}


# The silver ferns (Taran, 1 Nov: fluffier, like the picture, and hanging on walls). Model planes can only turn
# 22.5 or 45 degrees about one axis, so fronds that lean out are planes hinged at their foot.
FERN_LEAN = 45         # the small fern's outer planes lean this far out: a low, wide clump (about 1.4 blocks across)
FERN_INNER_LEAN = 22.5  # and its inner ring this far, filling the clump between the outer planes and the upright middle
TALL_FERN_LEAN = 22.5   # the tall fern's: a vase of fronds two blocks high
TALL_FERN_SKIRT = 45    # with a skirt of low fronds round its foot, leaning this far
HANGING_FERN_TOP = 14  # the hanging fern leaves the wall this high in its block; its sizes are plants_fern.HANGING_SIZES
                       # (as HangingFernBlock's WIDTH and LENGTH), the fronds falling into the blocks below (kept clear)
HANGING_FERN_LIFT = 18  # the bigger sizes are drawn this much higher and moved back down (see _hanging_fern)


def _plane(frm, to, key, rotation=None, uv=(0, 0, 16, 16), faces=None):
    """A flat, unshaded, two-sided plane: square to z when frm and to share z, else square to x."""
    faces = faces or (("north", "south") if frm[2] == to[2] else ("west", "east"))
    el = {"from": list(frm), "to": list(to), "shade": False,
          "faces": {f: {"uv": list(uv), "texture": key} for f in faces}}
    if rotation:
        el["rotation"] = rotation
    return el


def _hanging_clusters(bands):
    """Give each clump its own crossed planes. Body and tip share pivots and texture bands."""
    els = []
    for x, z, turn, u1, u2 in bands:
        hinge = {"origin": [x, 8, z], "axis": "y", "angle": turn}
        half = (u2 - u1) * 0.6
        uv = (u1, 0, u2, 16)
        els.append(_plane((x - half, 0, z), (x + half, 16, z), "#flowers", hinge, uv))
        els.append(_plane((x, 0, z - half), (x, 16, z + half), "#flowers", hinge, uv))
    return {"ambientocclusion": False, "textures": {"particle": "#flowers"}, "elements": els}


def _wisteria_leaves():
    """A skirt of short sprays grows out from the leaf faces, breaking the straight edge above the long strands."""
    els = _cube({f: "#all" for f in FACES}, {})
    for x, z, angle in ((1.5, 1.5, 45), (14.5, 1.5, -45), (14.5, 14.5, 45), (1.5, 14.5, -45)):
        els.append(_plane((x - 8, -6, z), (x + 8, 19, z), "#fringe",
                          {"origin": [x, 8, z], "axis": "y", "angle": angle}))
    return {"parent": "minecraft:block/block", "textures": {"particle": "#all"}, "elements": els}


def _fern():
    """The small fern: the crossed planes of an upright clump (#fern), four planes hinged at the middle of the block
    leaning far out north and south (#fan_a) and east and west (#fan_b), and four between them and the middle, each
    with the other pair's fronds, so the clump is full all round."""
    els = _cross_planes("#fern", {})
    for lean, ns, ew in ((FERN_LEAN, "#fan_a", "#fan_b"), (FERN_INNER_LEAN, "#fan_b", "#fan_a")):
        for a in (lean, -lean):
            els.append(_plane((0, 0, 8), (16, 16, 8), ns, {"origin": [8, 0, 8], "axis": "x", "angle": a}))
            els.append(_plane((8, 0, 0), (8, 16, 16), ew, {"origin": [8, 0, 8], "axis": "z", "angle": a}))
    return {"ambientocclusion": False, "textures": {"particle": "#fern"}, "elements": els}


def _tall_fern(half):
    """A half of the tall fern: crossed planes (#fern), and four planes leaning out (#fan); the upper half's four start
    where the lower half's end, so each frond runs on through both. The lower half also has a skirt of four planes
    leaning far out (#skirt, a small fern's fronds) round its foot."""
    els = _cross_planes("#fern", {})
    out = round(16 * math.sin(math.radians(TALL_FERN_LEAN)), 3)
    y0 = 0 if half == "lower" else round(16 * math.cos(math.radians(TALL_FERN_LEAN)) - 16, 3)
    for sign in (1, -1):
        z = 8 if half == "lower" else 8 + sign * out
        els.append(_plane((0, y0, z), (16, y0 + 16, z), "#fan", {"origin": [8, y0, z], "axis": "x", "angle": sign * TALL_FERN_LEAN}))
        x = 8 if half == "lower" else 8 - sign * out
        els.append(_plane((x, y0, 0), (x, y0 + 16, 16), "#fan", {"origin": [x, y0, 8], "axis": "z", "angle": sign * TALL_FERN_LEAN}))
    if half == "lower":
        for a in (TALL_FERN_SKIRT, -TALL_FERN_SKIRT):
            els.append(_plane((0, 0, 8), (16, 16, 8), "#skirt", {"origin": [8, 0, 8], "axis": "x", "angle": a}))
            els.append(_plane((8, 0, 0), (8, 16, 16), "#skirt", {"origin": [8, 0, 8], "axis": "z", "angle": a}))
    return {"ambientocclusion": False, "textures": {"particle": "#fern"}, "elements": els}


def _hanging_fern(size):
    """The hanging fern facing north, on a wall to its south (z = 16), at one of its sizes: fronds falling `length`
    pixels from HANGING_FERN_TOP across `width` centred on the block, one plane against the rock (#hang), one swung out
    22.5 degrees from the top (#front), and two side planes square to the wall (#side, the rock on the texture's right
    edge) reaching `out` pixels out. The planes show the middle `width` columns and the top `length` rows of their
    textures. A model's elements must lie between -16 and 32, so the bigger sizes are drawn HANGING_FERN_LIFT higher
    and moved back down by the model's root transform (Forge's "transform")."""
    z = HANGING_SIZES[size]
    tw, th = z["tex"]
    w, length, out = z["width"], z["length"], z["out"]
    lift = 0 if HANGING_FERN_TOP - length >= -16 else HANGING_FERN_LIFT
    top = HANGING_FERN_TOP + lift
    low = top - length
    x0, x1 = 8 - w / 2, 8 + w / 2
    u0, u1 = (tw - w) / 2 * 16 / tw, (tw + w) / 2 * 16 / tw
    v = round(length * 16 / th, 4)
    us = (tw - out) * 16 / tw  # the side planes' textures: the right `out` columns
    side_x = (8 - w / 4, 8 + w / 4)
    els = [
        _plane((x0, low, 15.6), (x1, top, 15.6), "#hang", uv=(u0, 0, u1, v)),
        _plane((x0, low, 15.2), (x1, top, 15.2), "#front", {"origin": [8, top, 15.2], "axis": "x", "angle": 22.5},
               uv=(u0, 0, u1, v)),
    ]
    for x in side_x:
        els.append(_plane((x, low, 16 - out), (x, top, 16), "#side", uv=(us, 0, 16, v), faces=("west",)))
        els.append(_plane((x, low, 16 - out), (x, top, 16), "#side", uv=(16, 0, us, v), faces=("east",)))
    for el in els:
        assert all(-16 <= c <= 32 for c in el["from"] + el["to"]), (size, el)
    model = {"ambientocclusion": False, "textures": {"particle": "#hang"}, "elements": els}
    if lift:
        model["transform"] = {"translation": [0, -lift / 16, 0]}
    return model


def _worm_plume(cx, top, cz, plume):
    """A tube worm's plume (plants_vent.PLUMES[plume]) on a tube whose mouth is at (cx, top, cz): two crossed planes
    six pixels across, their foot a pixel down in the tube, drawn again with #glow at full block light. #plume is a
    texture of its own (0.20.6), so near the player the game knows these faces and draws them moving instead
    (client.render.TubeWormsRenderer)."""
    u0, v0, u1, v1 = plants_vent.PLUMES[plume]
    turn = {"origin": [cx, top, cz], "axis": "y", "angle": 45}
    els = []
    for key, extra in (("#plume", {}), ("#glow", EMISSIVE)):
        els.append(dict({"from": [cx - 3, top - 1, cz], "to": [cx + 3, top + 5, cz], "rotation": turn, "shade": False,
                         "faces": {f: {"uv": [u0, v0, u1, v1], "texture": key} for f in ("north", "south")}}, **extra))
        els.append(dict({"from": [cx, top - 1, cz - 3], "to": [cx, top + 5, cz + 3], "rotation": turn, "shade": False,
                         "faces": {f: {"uv": [u0, v0, u1, v1], "texture": key} for f in ("west", "east")}}, **extra))
    return els


def _tube_worms(look, out):
    """A cluster of tube worms on a floor (a look of plants_vent.FLOOR_LOOKS): each tube a box two pixels square, its
    sides a ringed strip of #worms (row 0 at its mouth), its top the open mouth; while the worms are out, a plume on
    each tube that has one."""
    els = []
    for (x, z, h, strip, plume) in look:
        a, b = plants_vent.TUBE_STRIPS[strip]
        side = {"uv": [a, 0, b, h], "texture": "#worms"}
        els.append({"from": [x, 0, z], "to": [x + 2, h, z + 2],
                    "faces": dict({f: dict(side) for f in SIDES}, up={"uv": list(plants_vent.MOUTH), "texture": "#worms"})})
        if out and plume is not None:
            els += _worm_plume(x + 1, h, z + 1, plume)
    return {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"particle": "#worms"}, "elements": els}


def _wall_tube_worms(look, out):
    """A cluster of tube worms on a wall (0.20.6, card pick "Lower half, on ledges and walls"; a look of
    plants_vent.WALL_LOOKS), the rock on the south side: each tube rises from its closed foot, a box two pixels square
    standing out from the rock, joined to the rock by a stub along its lowest two pixels (none when it lies against the
    rock); while the worms are out, a plume on each tube that has one. The blockstate turns the model to face away
    from its wall."""
    els = []
    lo, hi = plants_vent.STUB_ROWS
    for (x, foot, out_px, h, strip, plume) in look:
        a, b = plants_vent.TUBE_STRIPS[strip]
        zt = 14 - out_px
        side = {"uv": [a, 0, b, h], "texture": "#worms"}
        faces = {f: dict(side) for f in SIDES if not (f == "south" and out_px == 0)}
        faces["up"] = {"uv": list(plants_vent.MOUTH), "texture": "#worms"}
        faces["down"] = {"uv": list(plants_vent.FOOT), "texture": "#worms"}
        els.append({"from": [x, foot, zt], "to": [x + 2, foot + h, zt + 2], "faces": faces})
        if out_px:
            run = {"uv": [a, lo, b, min(hi, lo + out_px)], "texture": "#worms"}
            els.append({"from": [x, foot, zt + 2], "to": [x + 2, foot + 2, 16],
                        "faces": {"up": dict(run), "down": dict(run), "east": dict(run, rotation=90), "west": dict(run, rotation=90)}})
        if out and plume is not None:
            els += _worm_plume(x + 1, foot + h, zt + 1, plume)
    return {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"particle": "#worms"}, "elements": els}


def worm_looks(wall):
    """The tube worms' looks by density, each a name and its tubes: plants_vent's floor looks, or its wall looks each
    twice, as drawn and turned over left to right."""
    out = {}
    for density in ("dense", "sparse"):
        if wall:
            ls = []
            for k, look in enumerate(plants_vent.WALL_LOOKS[density]):
                ls.append((f"{k}", look))
                ls.append((f"{k}_m", plants_vent.mirrored_wall_look(look)))
        else:
            ls = [(f"{k}", look) for k, look in enumerate(plants_vent.FLOOR_LOOKS[density])]
        out[density] = ls
    return out


def _mushrooms(count, glow=True):
    """Small mushrooms (plants_vent.MUSHROOM_LOOKS[count]): each a pale stem under a cap two pixels thick with a dome a
    pixel high over it (caps 4 and 5), mapped from #mushrooms, the cap and dome drawn again with #glow at full block
    light; a leaning one is turned 22.5 degrees about its foot."""
    pv = plants_vent
    els = []
    for (x, z, h, w, cap, lean) in pv.MUSHROOM_LOOKS[count]:
        a, _, _, _ = pv.MUSH_STEM
        parts = [{"from": [x - w / 2, 0, z - w / 2], "to": [x + w / 2, h, z + w / 2],
                  "faces": {f: {"uv": [a, 0, a + w, h], "texture": "#mushrooms"} for f in SIDES}}]
        lit = []
        for key, extra in (("#mushrooms", {}), ("#glow", dict(EMISSIVE, shade=False))):
            if not glow and key == "#glow":
                continue
            box = {"from": [x - cap / 2, h, z - cap / 2], "to": [x + cap / 2, h + 2, z + cap / 2],
                   "faces": dict({f: {"uv": list(pv.CAP_SIDE[cap]), "texture": key} for f in SIDES},
                                 up={"uv": list(pv.CAP_TOP[cap]), "texture": key},
                                 down={"uv": list(pv.CAP_UNDER[cap]), "texture": key})}
            lit.append(dict(box, **extra))
            if cap >= 4:
                d = cap - 2
                u0, v0, _, _ = pv.CAP_TOP[cap]
                su0, sv0, _, _ = pv.CAP_SIDE[cap]
                dome = {"from": [x - d / 2, h + 2, z - d / 2], "to": [x + d / 2, h + 3, z + d / 2],
                        "faces": dict({f: {"uv": [su0 + 1, sv0, su0 + 1 + d, sv0 + 1], "texture": key} for f in SIDES},
                                      up={"uv": [u0 + 1, v0 + 1, u0 + 1 + d, v0 + 1 + d], "texture": key})}
                lit.append(dict(dome, **extra))
        for el in parts + lit:
            if lean:
                el["rotation"] = {"origin": [x, 0, z], "axis": lean[0], "angle": lean[1]}
            els.append(el)
    return {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"particle": "#mushrooms"}, "elements": els}


TEMPLATES = {
    **element_blocks.TEMPLATES,
    **wet_caves.TEMPLATES,
    **sculk_plants.TEMPLATES,
    **vent_caps.TEMPLATES,
    **plants_jungle.TEMPLATES,
    **glowworms.TEMPLATES,
    "pale_glowcap": _mushrooms(3, glow=False),
    "wisteria_blossoms": _hanging_clusters(((4, 4, 22.5, 0, 5), (12, 7, -22.5, 5, 11), (6, 12.5, 45, 11, 16))),
    "hanging_moss": _hanging_clusters(((6.5, 5, 22.5, 0, 9), (9.5, 11.5, -22.5, 9, 16))),
    "wisteria_leaves": _wisteria_leaves(),
    "fern": _fern(),
    "tall_fern_lower": _tall_fern("lower"),
    "tall_fern_upper": _tall_fern("upper"),
    "hanging_fern": _hanging_fern(""),
    "hanging_fern_medium": _hanging_fern("_medium"),
    "hanging_fern_large": _hanging_fern("_large"),
    "cross_glow": {"ambientocclusion": False, "textures": {"particle": "#cross"},
                   "elements": _cross_planes("#cross", {}) + _cross_planes("#glow", EMISSIVE)},
    "carpet": {"ambientocclusion": False, "textures": {"particle": "#texture"}, "elements": _flat("#texture", {})},
    # 0.43.3: the same, dimmed where the land is dark (client/ClientSetup.blockColours)
    "carpet_dimmed": {"ambientocclusion": False, "textures": {"particle": "#texture"}, "elements": _flat("#texture", {}, True)},
    "reed_mat": {"ambientocclusion": False, "textures": {"particle": "#texture"}, "elements": _flat("#texture", {}) + [
        {"from": [xa, 0.25, za], "to": [xb, 1.25, zb], "faces": {
            "up": {"uv": [xa, za, xb, zb], "texture": "#texture"},
            "north": {"uv": [xa, za, xb, za + 1], "texture": "#texture"},
            "south": {"uv": [xa, zb - 1, xb, zb], "texture": "#texture"},
            "west": {"uv": [xa, za, xa + 2, za + 1], "texture": "#texture"},
            "east": {"uv": [xb - 2, za, xb, za + 1], "texture": "#texture"}}}
        for (xa, xb), (za, zb) in dry_tiles.BUNDLES]},
    # 0.20.2: the tube worms, out (plumes up) and in, and the small mushrooms by count; 0.20.6: the worms dense (a
    # clump's middle) and sparse (its edge), on floors and on walls
    **{f"tube_worms_{d}_{k}{o}": _tube_worms(look, o == "") for d, ls in worm_looks(False).items() for k, look in ls for o in ("", "_in")},
    **{f"wall_tube_worms_{d}_{k}{o}": _wall_tube_worms(look, o == "") for d, ls in worm_looks(True).items() for k, look in ls
       for o in ("", "_in")},
    **{f"neon_mushrooms_{n}": _mushrooms(n) for n in plants_vent.MUSHROOM_LOOKS},
    "carpet_glow": {"ambientocclusion": False, "textures": {"particle": "#texture"}, "elements": _flat("#texture", {}) + _flat("#glow", EMISSIVE)},
    "lichen": {"ambientocclusion": False, "textures": {"particle": "#texture"}, "elements": _sheet("#texture", {})},
    # 0.28.6: a heap of 1 to 8 layers (kind layers), as vanilla's snow_height models: the sides show the lower part of
    # their texture, so a low heap is the foot of a tall one
    **{f"layers_{n}": _layers(n) for n in range(1, 9)},
    "lichen_glow": {"ambientocclusion": False, "textures": {"particle": "#texture"}, "elements": _sheet("#texture", {}) + _sheet("#glow", EMISSIVE)},
    # the vent field's glowing whole blocks (kind glow_cube): the block, then its overlay over the same faces
    "cube_glow": {"parent": "minecraft:block/block", "textures": {"particle": "#all"},
                  "elements": _cube({f: "#all" for f in FACES}, {}) + _cube({f: "#glow" for f in FACES}, CUBE_GLOW)},
    # a whole block that the game doesn't dim by the way its sides look (0.45.0, kind chalk): they are painted a little darker
    "bright_cube": {"parent": "minecraft:block/block", "textures": {"particle": "#top"},
                    "elements": _cube({"up": "#top", "down": "#dim", "north": "#side", "south": "#side", "east": "#dim", "west": "#dim"}, {"shade": False})},
}
# and the blocks drawn over a vanilla rock (option rock): a template for each set of face groups their overlays cover
for _entry in BLOCKS.values():
    if len(_entry) > 2 and "rock" in _entry[2]:
        TEMPLATES[rock_template(overlays(_entry[2]))] = _rock_overlay(overlays(_entry[2]))


def mirrored(template):
    """A template with every face's texture flipped left to right (option turns' mirrored models)."""
    out = json.loads(json.dumps(template))
    for el in out["elements"]:
        for face in el["faces"].values():
            u1, v1, u2, v2 = face.get("uv", [0, 0, 16, 16])
            face["uv"] = [u2, v1, u1, v2]
    return out


def overlay_turned(template, mirror, turn):
    """A rock template (option turns "overlay") with its overlay and glow, every element but the first (the rock),
    mirrored on every face and turned on its top and bottom faces; the rock stays as vanilla draws it."""
    out = json.loads(json.dumps(template))
    for el in out["elements"][1:]:
        for f, face in el["faces"].items():
            if mirror:
                u1, v1, u2, v2 = face.get("uv", [0, 0, 16, 16])
                face["uv"] = [u2, v1, u1, v2]
            if turn and f in ("up", "down"):
                face["rotation"] = turn
    return out


def turn_suffix(mirror, turn):
    return ("_mirrored" if mirror else "") + (f"_r{turn}" if turn else "")


TURNS = [(mirror, y) for mirror in (False, True) for y in (0, 90, 180, 270)]  # option turns' eight models
for _entry in BLOCKS.values():
    if len(_entry) > 2 and _entry[2].get("turns") is True:
        _name = rock_template(overlays(_entry[2])) if "rock" in _entry[2] else "cube_glow"
        TEMPLATES[_name + "_mirrored"] = mirrored(TEMPLATES[_name])
    elif len(_entry) > 2 and _entry[2].get("turns") == "overlay":
        _name = rock_template(overlays(_entry[2]))
        for _mirror, _turn in TURNS[1:]:
            TEMPLATES[_name + turn_suffix(_mirror, _turn)] = overlay_turned(TEMPLATES[_name], _mirror, _turn)


# A cypress knee's looks (0.43.3), by which part of a stack it is (block.CypressKneeBlock.Part). Each look is its tiers from
# the ground up, (half its width, its bottom, its top[, its middle's x and z]), and the boxes of moss on it, (from, to).
# Every tier that meets another block is seven pixels wide there, so any foot fits any tip.
KNEE_LOOKS = {
    "alone": [([(5.5, 0, 1.5), (4.6, 1.5, 4), (3.6, 4, 7.5, 8.2, 7.8), (2.6, 7.5, 10.5, 8.5, 7.6), (1.5, 10.5, 12.5, 8.8, 7.5)], []),
              ([(5, 0, 1.5), (4.2, 1.5, 4, 8, 8.2), (3.2, 4, 7, 7.7, 8.4), (2.2, 7, 9, 7.4, 8.6)],
               [((4.9, 8, 6.1), (9.9, 9.4, 11.1)), ((4.2, 5.4, 4.9), (8, 7.4, 11.9)), ((8, 2.6, 3.7), (12.5, 4.4, 9.5))]),
              ([(4.3, 0, 2, 7, 9), (3.5, 2, 5, 7, 9), (2.6, 5, 8, 6.8, 9.2), (1.6, 8, 10, 6.6, 9.4), (2, 0, 3.5, 12.5, 4), (1, 3.5, 5.5, 12.6, 4.1)], []),
              ([(5, 0, 1), (4, 1, 3), (3, 3, 5.5, 8.3, 7.7)],
               [((5, 4.4, 4.4), (11.6, 6, 11)), ((3.7, 1.8, 7.6), (9.4, 3.4, 12.3))])],
    "foot": [([(5.5, 0, 2), (4.9, 2, 5.5), (4.2, 5.5, 10), (3.5, 10, 16)], []),
             ([(5, 0, 1.5), (4.5, 1.5, 7), (3.9, 7, 11), (3.5, 11, 16), (2, 0, 4.5, 12.7, 4)], []),
             ([(5.5, 0, 1.5), (4.6, 1.5, 7), (3.8, 7, 12), (3.5, 12, 16)], [((3.1, 5, 6.5), (9, 7.4, 12.9))])],
    "middle": [([(3.5, 0, 16)], [])],
    "tip": [([(3.5, 0, 2.5), (2.9, 2.5, 6, 8.2, 7.8), (2.2, 6, 9, 8.5, 7.6), (1.3, 9, 11.5, 8.8, 7.4)], []),
            ([(3.5, 0, 2), (2.8, 2, 4.5, 7.8, 8.2), (1.9, 4.5, 6.5, 7.6, 8.4)],
             [((5.4, 5.4, 6.2), (9.8, 6.9, 10.6)), ((7.6, 1.4, 4.2), (11.8, 3.2, 9))]),
            ([(3.5, 0, 4), (3, 4, 8, 8, 8.2), (2.4, 8, 11.5, 8.2, 8.5), (1.6, 11.5, 14, 8.4, 8.8), (.8, 14, 15.5, 8.6, 9)], []),
            ([(3.5, 0, 3.5), (3, 3.5, 7, 8.2, 8), (2.1, 7, 9, 8.4, 8)],
             [((6, 7.9, 5.6), (10.8, 9.4, 10.4)), ((4.9, 4.8, 6.5), (8.4, 7.4, 11.4))])],
}


def knee_model(tiers, mossy, bark="minecraft:block/spruce_log", moss="minecraft:block/moss_block"):
    elements = []
    for half, y0, y1, *mid in tiers:
        x, z = mid or (8, 8)
        faces = {f: {"texture": "#bark"} for f in ("north", "south", "east", "west")}
        if y0 == 0: faces["down"] = {"texture": "#bark", "cullface": "down"}
        if y1 < 16: faces["up"] = {"texture": "#bark"}
        elements.append({"from": [x - half, y0, z - half], "to": [x + half, y1, z + half], "faces": faces})
    for lo, hi in mossy:
        elements.append({"from": list(lo), "to": list(hi),
                         "faces": {f: {"texture": "#moss"} for f in ("north", "south", "east", "west", "up", "down")}})
    return {"parent": "minecraft:block/block", "textures": {"particle": bark, "bark": bark, **({"moss": moss} if mossy else {})},
            "elements": elements}


def shelf_model(tex, under, glow_under=False, fan=False):
    m = {
        "parent": "minecraft:block/block",
        "render_type": "minecraft:cutout",
        "textures": {"particle": tex, "top": tex, "under": under},
        "elements": [{
            "from": [1, 5, 6], "to": [15, 9, 16],
            "faces": {
                # top: texture rows 0-9, the pale rim at the open edge; under: rows 0-9, gills fanning from the wall
                "up": {"uv": [1, 0, 15, 10], "texture": "#top"},
                "down": {"uv": [1, 0, 15, 10], "texture": "#under"},
                # the edge strip is rows 12-15 of the top texture
                "north": {"uv": [1, 12, 15, 16], "texture": "#top"},
                "east": {"uv": [0, 12, 10, 16], "texture": "#top"},
                "west": {"uv": [0, 12, 10, 16], "texture": "#top"},
            },
        }],
    }
    if glow_under:
        m["elements"][0]["faces"]["down"].update(EMISSIVE)
    if fan:
        # Three strips share one continuous set of growth rings. Keep the top at the same walkable height.
        m["elements"] = []
        for x, z, end, bottom in ((4, 6, 8, 6), (2, 8, 11, 5), (1, 11, 16, 5)):
            faces = {"up": {"uv": [x, z - 6, 16 - x, end - 6], "texture": "#top"},
                     "down": {"uv": [x, end - 6, 16 - x, z - 6], "texture": "#under"},
                     "north": {"uv": [x, 12, 16 - x, 21 - bottom], "texture": "#top"}}
            for side in ("east", "west"):
                faces[side] = {"uv": [z - 6, 12, end - 6, 21 - bottom], "texture": "#top"}
            m["elements"].append({"from": [x, bottom, z], "to": [16 - x, 9, end], "faces": faces})
    return m


# A glowing face drawn at full block light without ambient occlusion, which would shade its corners as if lit by the
# world (the jellyfish cap's underside and the glowing edge of its rim).
EMISSIVE_FLAT = {"forge_data": {"block_light": 15, "ambient_occlusion": False}}


def jelly_cap_model(height, base, top, side, under=None):
    """A part of the jellyfish cap (kind jelly_cap): a box height pixels high (16, or 8 for a rim) with its top and its
    sides (their lower height rows, as vanilla's slabs show theirs). A part on the cap's underside (base) draws its
    underside apart, unshaded and at full block light, and its sides a second time with their glow overlay over them;
    a part of the dome is ivory all over, its bottom drawn with its top (it is hidden on the part under it)."""
    v0 = 16 - height
    box = {"from": [0, 0, 0], "to": [16, height, 16]}
    faces = {f: {"uv": [0, v0, 16, 16], "texture": "#side", "cullface": f} for f in SIDES}
    faces["up"] = dict({"uv": [0, 0, 16, 16], "texture": "#top"}, **({"cullface": "up"} if height == 16 else {}))
    textures_ = {"particle": top, "top": top, "side": side}
    if not base:
        faces["down"] = {"uv": [0, 0, 16, 16], "texture": "#top", "cullface": "down"}
        elements = [dict(box, faces=faces)]
    else:
        textures_.update(under=under, side_glow=side + "_glow")
        elements = [dict(box, faces=faces),
                    dict(box, shade=False, faces={f: dict({"uv": [0, v0, 16, 16], "texture": "#side_glow", "cullface": f}, **EMISSIVE_FLAT)
                                                  for f in SIDES}),
                    dict(box, shade=False, faces={"down": dict({"uv": [0, 0, 16, 16], "texture": "#under", "cullface": "down"}, **EMISSIVE_FLAT)})]
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": textures_, "elements": elements}


# The jellyfish cap's parts (block.JellyfishCapBlock.Part): height in pixels, and whether it lies on the underside.
JELLY_CAP_PARTS = {"rim": (8, True), "body": (16, True), "dome_rim": (8, False), "dome": (16, False)}


def ref(tex):
    return f"{MOD}:block/{tex}"


def variant_names(base, n):
    """base, base_2, base_3 ...: the texture and model names of a block's variants."""
    return [base] + [f"{base}_{i}" for i in range(2, n + 1)]


def pick(entries, weights=None):
    """A blockstate value: one model, or a list the game picks from by the block's position (weights optional)."""
    if weights:
        assert len(weights) == len(entries), entries
        entries = [dict(e, weight=w) for e, w in zip(entries, weights)]
    return entries[0] if len(entries) == 1 else entries


# The parts of a cattail plant (kind cattails), as block.SilverCattailsBlock.Part names them.
CATTAIL_PARTS = ("short_bottom", "short_top", "bottom", "middle", "top")


# Clover's four patches, as vanilla's flowerbed_1 to _4 lay them: each a quarter of the block, drawn with that quarter of
# the textures (from, to, uv), and turned by the block's facing.
CLOVER_PATCHES = [((0, 0), (8, 8), [0, 0, 8, 8]), ((0, 8), (8, 16), [0, 8, 8, 16]), ((8, 8), (16, 16), [8, 8, 16, 16]),
                  ((8, 0), (16, 8), [8, 0, 16, 8])]


def clover_model(n, leaves, flowers, stem):
    """Patch n of a clover block: its leaves lying a pixel above the ground (tint 0, the grass's colour), the white heads
    a pixel over them on two short stalks (tinted too)."""
    (x0, z0), (x1, z1), uv = CLOVER_PATCHES[n - 1]
    flat = lambda y, tex, tint: {"from": [x0, y, z0], "to": [x1, y, z1], "faces": {
        "up": dict({"uv": uv, "texture": tex}, **({"tintindex": 0} if tint else {})),
        "down": dict({"uv": [uv[0], uv[3], uv[2], uv[1]], "texture": tex}, **({"tintindex": 0} if tint else {}))}}
    stalks = []
    for sx, sz in ((x0 + 2.5, z0 + 1.5), (x0 + 5.5, z0 + 5.5)):
        for axis, faces in (("x", ("north", "south")), ("z", ("east", "west"))):
            stalks.append({"from": [sx - 0.5, 1, sz] if axis == "x" else [sx, 1, sz - 0.5],
                           "to": [sx + 0.5, 2, sz] if axis == "x" else [sx, 2, sz + 0.5],
                           "faces": {f: {"uv": [0, 4, 1, 5], "texture": "#stem", "tintindex": 0} for f in faces}})
    return {"ambientocclusion": False, "render_type": "minecraft:cutout",
            "textures": {"particle": leaves, "leaves": leaves, "flowers": flowers, "stem": stem},
            "elements": [flat(1, "#leaves", True), flat(2, "#flowers", False), *stalks]}


def plane_model(tex, plain_parent, template, key, dimmed=False):
    """A cross, carpet or lichen model, drawn with the glow overlay when its texture has one. A dimmed cross takes the
    land's light (0.43.3, client/ClientSetup.blockColours)."""
    t = {key: ref(tex)}
    if dimmed: plain_parent = plain_parent.replace("/cross", "/tinted_cross")
    if f"block/{tex}" in textures.GLOW:
        t["glow"] = ref(tex + "_glow")
        return {"parent": f"{MOD}:block/template/{template}_glow", "render_type": "minecraft:cutout", "textures": t}
    return {"parent": plain_parent, "render_type": "minecraft:cutout", "textures": t}


def neon_items(bid, colours, model_of):
    """A neon plant's items (0.20.2): an item model per colour (item/<id>_<colour>, from model_of), and the item's own
    model, the first colour's with overrides on esoterra_depths:neon picking the others (as kind glow_cube's do)."""
    extra = {f"{bid}_{c}": model_of(c) for c in colours}
    last = len(colours) - 1
    item = dict(model_of(colours[0]), overrides=[{"predicate": {f"{MOD}:neon": round((k - 0.5) / last, 4)}, "model": f"{MOD}:item/{bid}_{c}"}
                                                 for k, c in enumerate(colours) if k])
    return item, extra


SHEARS = {"condition": "minecraft:match_tool", "predicate": {"items": ["minecraft:shears"]}}


def loot(bid, drop, kind, chance=None, neon=False, shears=False, silk=False, per_block=None):
    entry = {"type": "minecraft:item", "name": drop if ":" in drop else f"{MOD}:{drop}"}
    if neon:
        # the item keeps the block's colour (its BlockStateTag), and places the block in it again
        entry["functions"] = [{"function": "minecraft:copy_state", "block": f"{MOD}:{bid}", "properties": ["neon"]}]
    if shears:
        # like vanilla's grass, only to shears
        entry.setdefault("conditions", []).append(dict(SHEARS))
    if silk:
        # only to a silk touch tool, like vanilla's packed ice
        entry.setdefault("conditions", []).append({"condition": "minecraft:match_tool", "predicate": {
            "enchantments": [{"enchantment": "minecraft:silk_touch", "levels": {"min": 1}}]}})
    # one for each mushroom or handful of worms, like vanilla's sea pickles, by the state that counts them (option per_block)
    per_block = {"mushrooms": "mushrooms", "glowworms": "worms"}.get(kind, per_block)
    if per_block:
        entry.setdefault("functions", []).extend(
            {"function": "minecraft:set_count", "count": n, "add": False,
             "conditions": [{"condition": "minecraft:block_state_property", "block": f"{MOD}:{bid}", "properties": {per_block: str(n)}}]}
            for n in (2, 3))
    if kind in ("tall", "tall_fern", "trophy"):
        # both halves break together and the plant drops once, from whichever half was broken, as vanilla's tall grass
        # does (0.20.2; so the breaking tool counts for either half): a half drops it while the other half still
        # stands by it
        pools = []
        for half, other, dy in (("lower", "upper", 1), ("upper", "lower", -1)):
            pools.append({"rolls": 1, "bonus_rolls": 0, "entries": [entry], "conditions": [
                {"condition": "minecraft:block_state_property", "block": f"{MOD}:{bid}", "properties": {"half": half}},
                {"condition": "minecraft:location_check", "offsetY": dy,
                 "predicate": {"block": {"blocks": [f"{MOD}:{bid}"], "state": {"half": other}}}},
                {"condition": "minecraft:survives_explosion"}]})
        return {"type": "minecraft:block", "pools": pools}
    elif kind == "cattails":
        # one plant, one drop, from its foot: breaking any other block of it breaks the foot (SilverCattailsBlock)
        entry.setdefault("conditions", []).append({"condition": "minecraft:any_of", "terms": [
            {"condition": "minecraft:block_state_property", "block": f"{MOD}:{bid}", "properties": {"part": p}}
            for p in ("short_bottom", "bottom")]})
    elif kind == "lichen":
        # one for each face it covers, like vanilla's glow lichen (which needs shears; these don't)
        entry["functions"] = [{"function": "minecraft:set_count", "add": True, "count": 1,
                               "conditions": [{"condition": "minecraft:block_state_property", "block": f"{MOD}:{bid}", "properties": {f: "true"}}]}
                              for f in FACES] + [{"function": "minecraft:set_count", "add": True, "count": -1}]
    if chance is not None:
        # only now and then
        entry.setdefault("conditions", []).append({"condition": "minecraft:random_chance", "chance": chance})
    return {"type": "minecraft:block",
            "pools": [{"rolls": 1, "bonus_rolls": 0, "entries": [entry], "conditions": [{"condition": "minecraft:survives_explosion"}]}]}


SILK_TOUCH = {"condition": "minecraft:match_tool", "predicate": {"enchantments": [{"enchantment": "minecraft:silk_touch", "levels": {"min": 1}}]}}


SHEARS_OR_SILK = {"condition": "minecraft:any_of", "terms": [{"condition": "forge:can_tool_perform_action", "action": "shears_dig"},
                                                             dict(SILK_TOUCH)]}


def mushroom_loot(bid, small):
    """A giant mushroom's cap, as vanilla's: the block itself to Silk Touch, else up to two small ones, often none."""
    return {"type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0, "entries": [{"type": "minecraft:alternatives", "children": [
        {"type": "minecraft:item", "name": f"{MOD}:{bid}", "conditions": [dict(SILK_TOUCH)]},
        {"type": "minecraft:item", "name": f"{MOD}:{small}", "functions": [
            {"function": "minecraft:set_count", "add": False, "count": {"type": "minecraft:uniform", "min": -6, "max": 2}},
            {"function": "minecraft:limit_count", "limit": {"min": 0}}, {"function": "minecraft:explosion_decay"}]}]}]}]}


def leaves_loot(bid):
    """Vanilla's cherry leaves' drops with no sapling (0.39.9, wisteria): itself to shears or Silk Touch, otherwise a stick
    or two now and then (Fortune raises it)."""
    return {"type": "minecraft:block", "pools": [
        {"rolls": 1, "bonus_rolls": 0, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{bid}", "conditions": [dict(SHEARS_OR_SILK)]}]},
        {"rolls": 1, "bonus_rolls": 0, "conditions": [{"condition": "minecraft:inverted", "term": dict(SHEARS_OR_SILK)}],
         "entries": [{"type": "minecraft:item", "name": "minecraft:stick",
                      "conditions": [{"condition": "minecraft:table_bonus", "enchantment": "minecraft:fortune",
                                      "chances": [0.02, 0.022222223, 0.025, 0.033333335, 0.1]}],
                      "functions": [{"function": "minecraft:set_count", "add": False, "count": {"type": "minecraft:uniform", "min": 1, "max": 2}},
                                    {"function": "minecraft:explosion_decay"}]}]}],
        "random_sequence": f"{MOD}:blocks/{bid}"}


def petals_loot(bid):
    """Vanilla's pink petals' drops (0.39.9, clover): one for each patch the block holds."""
    return {"type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{bid}", "functions": [
        *({"function": "minecraft:set_count", "add": False, "count": n,
           "conditions": [{"condition": "minecraft:block_state_property", "block": f"{MOD}:{bid}", "properties": {"flower_amount": str(n)}}]}
          for n in range(1, 5)),
        {"function": "minecraft:explosion_decay"}]}]}],
        "random_sequence": f"{MOD}:blocks/{bid}"}


def shared_snow_loot(bid, most):
    """0.38.8: a block that drops nothing of its own (hoarfrost) but the snow sharing it, as vanilla's snow layers of
    that depth drop: only to a shovel and someone breaking it (vanilla's snow needs its tool), a snowball a layer, or
    with silk touch the layers themselves."""
    def by_layers(item):
        return [{"type": "minecraft:item", "name": item, "functions": [{"function": "minecraft:set_count", "count": n, "add": False}],
                 "conditions": [{"condition": "minecraft:block_state_property", "block": f"{MOD}:{bid}", "properties": {"snow": str(n)}}]}
                for n in range(1, most + 1)]
    shovel = {"condition": "minecraft:any_of", "terms": [
        {"condition": "minecraft:match_tool", "predicate": {"tag": t}} for t in ("minecraft:shovels", "forge:tools/shovels")]}
    return {"type": "minecraft:block", "pools": [{
        "rolls": 1, "bonus_rolls": 0,
        "conditions": [{"condition": "minecraft:entity_properties", "entity": "this", "predicate": {}}, shovel],
        "entries": [{"type": "minecraft:alternatives", "children": [
            {"type": "minecraft:alternatives", "children": by_layers("minecraft:snow"), "conditions": [dict(SILK_TOUCH)]},
            {"type": "minecraft:alternatives", "children": by_layers("minecraft:snowball")}]}]}]}


def cluster_loot(bid, shard):
    """Vanilla's amethyst cluster's drops with our cluster and shard (0.27.2): the cluster itself to Silk Touch (a Gentle
    pickaxe), four shards to a pickaxe (#minecraft:cluster_max_harvestables) with Fortune's bonus (a Bounty pickaxe's),
    two to anything else."""
    return {"type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0, "entries": [{"type": "minecraft:alternatives", "children": [
        {"type": "minecraft:item", "name": f"{MOD}:{bid}", "conditions": [SILK_TOUCH]},
        {"type": "minecraft:item", "name": shard,
         "conditions": [{"condition": "minecraft:match_tool", "predicate": {"tag": "minecraft:cluster_max_harvestables"}}],
         "functions": [{"function": "minecraft:set_count", "count": 4, "add": False},
                       {"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune", "formula": "minecraft:ore_drops"}]},
        {"type": "minecraft:item", "name": shard,
         "functions": [{"function": "minecraft:set_count", "count": 2, "add": False}, {"function": "minecraft:explosion_decay"}]}]}]}]}


def gravel_loot(bid):
    """Vanilla's gravel's drops with our block (0.34.6, nether gravel): itself to Silk Touch; otherwise flint one time in
    ten (a Fortune pickaxe or shovel's bonus raises it: one in seven, one in four, always) or else itself, if it
    survives an explosion."""
    return {"type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0, "entries": [{"type": "minecraft:alternatives", "children": [
        {"type": "minecraft:item", "name": f"{MOD}:{bid}", "conditions": [SILK_TOUCH]},
        {"type": "minecraft:alternatives", "conditions": [{"condition": "minecraft:survives_explosion"}], "children": [
            {"type": "minecraft:item", "name": "minecraft:flint", "conditions": [
                {"condition": "minecraft:table_bonus", "enchantment": "minecraft:fortune", "chances": [0.1, 0.14285715, 0.25, 1.0]}]},
            {"type": "minecraft:item", "name": f"{MOD}:{bid}"}]}]}]}],
        "random_sequence": f"{MOD}:blocks/{bid}"}


def flint_loot(bid):
    """A rock's flint (0.45.0, flinty chalk): itself to Silk Touch, otherwise one or two flints, more with Fortune."""
    return {"type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0, "entries": [{"type": "minecraft:alternatives", "children": [
        {"type": "minecraft:item", "name": f"{MOD}:{bid}", "conditions": [SILK_TOUCH]},
        {"type": "minecraft:item", "name": "minecraft:flint", "functions": [
            {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 2}, "add": False},
            {"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune", "formula": "minecraft:uniform_bonus_count",
             "parameters": {"bonusMultiplier": 1}},
            {"function": "minecraft:explosion_decay"}]}]}]}],
        "random_sequence": f"{MOD}:blocks/{bid}"}


def gravel_slab_loot(bid, full):
    """A falling slab's drops (0.36.1, the nether gravel slab), as Terrain Slabs' gravel slab drops, two for a double
    slab: itself to Silk Touch; a slab Terrain Slabs laid (its "generated" mark) drops as the full block does, flint one
    time in ten (Fortune: one in seven, one in four, always) or else the block; any other, one a player made, drops
    itself, as vanilla's slabs do (Terrain Slabs' own drops nothing there without Silk Touch). An explosion takes most."""
    def state(**props):
        return {"condition": "minecraft:block_state_property", "block": f"{MOD}:{bid}", "properties": props}
    two = {"function": "minecraft:set_count", "count": 2, "add": False, "conditions": [state(type="double")]}
    decay = {"function": "minecraft:explosion_decay"}
    return {"type": "minecraft:block", "pools": [{"rolls": 1, "bonus_rolls": 0, "entries": [{"type": "minecraft:alternatives", "children": [
        {"type": "minecraft:item", "name": f"{MOD}:{bid}", "conditions": [SILK_TOUCH], "functions": [two, decay]},
        {"type": "minecraft:alternatives", "conditions": [state(generated="true")], "children": [
            {"type": "minecraft:item", "name": "minecraft:flint", "conditions": [
                {"condition": "minecraft:table_bonus", "enchantment": "minecraft:fortune", "chances": [0.1, 0.14285715, 0.25, 1.0]}],
             "functions": [two, decay]},
            {"type": "minecraft:item", "name": f"{MOD}:{full}", "functions": [two, decay]}]},
        {"type": "minecraft:item", "name": f"{MOD}:{bid}", "functions": [two, decay]}]}]}],
        "random_sequence": f"{MOD}:blocks/{bid}"}


def block_assets():
    lang = {}
    used_glow = set()
    glowing = set()  # blocks drawn with a glow overlay (assets/<mod>/glowing_blocks.json, read by client/ShaderGlow)
    as_rock = set()  # blocks the shader lights as rock even where they give light (option shader_glow False)
    for name, model in TEMPLATES.items():
        write(os.path.join(ASSETS, "models", "block", "template", name + ".json"), model)
    for bid, entry in BLOCKS.items():
        name, kind = entry[0], entry[1]
        opts = entry[2] if len(entry) > 2 else {}
        texs = variant_names(bid, opts.get("variants", 1))
        weights = opts.get("weights")
        lang[f"block.{MOD}.{bid}"] = name
        models = {}
        item = {"parent": "minecraft:item/generated", "textures": {"layer0": ref(bid)}}
        extra_items = {}
        drop = bid
        if kind == "leaves":
            # Mipmapped cutout as vanilla draws its leaves. Vary the short sprays with the underlying leaf tile.
            fringes = variant_names(opts["fringe"], len(texs)) if "fringe" in opts else None
            for i, t in enumerate(texs):
                models[t] = {"parent": "minecraft:block/cube_all", "render_type": "minecraft:cutout_mipped", "textures": {"all": ref(t)}}
                if fringes:
                    models[t]["parent"] = f"{MOD}:block/template/wisteria_leaves"
                    models[t]["textures"]["fringe"] = ref(fringes[i])
            states = {"variants": {"": pick([{"model": ref(t)} for t in texs], weights)}}
            item = {"parent": ref(bid)}
        elif kind == "clover":
            # four patches as vanilla's pink petals (property flower_amount, turned by facing), the leaves tinted by the
            # grass (tint 0) and white heads a pixel above them, untinted
            for n, (lo, hi, uv) in enumerate(CLOVER_PATCHES, 1):
                models[f"{bid}_{n}"] = clover_model(n, ref(bid), ref(bid + "_flowers"), ref(bid + "_stem"))
            states = {"multipart": [{"apply": dict({"model": ref(f"{bid}_{n}")}, **({"y": r} if r else {})),
                                     "when": {"facing": f, "flower_amount": "|".join(str(k) for k in range(n, 5))}}
                                    for n in range(1, 5) for f, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))]}
            item = {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/{bid}"}}
        elif kind == "vent":
            models[bid] = {"parent": "minecraft:block/cube_bottom_top",
                           "textures": {"top": ref(bid), "side": ref(bid + "_side"), "bottom": ref(bid + "_side")}}
            states = {"variants": {"": [{"model": ref(bid), "y": a} for a in (0, 90, 180, 270)]}}
            item = {"parent": ref(bid)}
        elif kind == "cube":
            models[bid] = {"parent": "minecraft:block/cube_all", "textures": {"all": opts.get("texture", ref(bid))}}
            if "render_type" in opts:
                models[bid]["render_type"] = opts["render_type"]
            states = {"variants": {"": pick([{"model": ref(bid), "y": r} for r in ((0, 90, 180, 270) if opts.get("turns") else (0,))]) if opts.get("turns")
                                   else {"model": ref(bid)}}}
            item = {"parent": ref(bid)}
            drop = opts.get("drop", bid)
        elif kind == "flowstone":
            # sides that run down, ends of their own; a look and a quarter turn (which turns the ends) by the block's place
            looks = textures.black_dripstone.names()
            for look, side, end in looks:
                models[look] = {"parent": "minecraft:block/cube_bottom_top", "textures": {"top": ref(end), "side": ref(side), "bottom": ref(end)}}
            states = {"variants": {"": [{"model": ref(look), "y": r} for look, _, _ in looks for r in (0, 90, 180, 270)]}}
            item = {"parent": ref(bid)}
        elif kind == "cross" and opts.get("neon"):
            # a model list per colour: <id>_<colour>, <id>_<colour>_2 ...
            variants = {}
            for c in textures.NEONS:
                ts = variant_names(f"{bid}_{c}", len(texs))
                for t in ts:
                    models[t] = plane_model(t, "minecraft:block/cross", "cross", "cross")
                variants[f"neon={c}"] = pick([{"model": ref(t)} for t in ts], weights)
            states = {"variants": variants}
            item, extra_items = neon_items(bid, textures.NEONS, lambda c: {"parent": "minecraft:item/generated", "textures": {"layer0": ref(f"{bid}_{c}")}})
        elif kind == "tall" and opts.get("neon"):
            variants = {}
            for c in textures.NEONS:
                bottoms, tops = variant_names(f"{bid}_{c}_bottom", len(texs)), variant_names(f"{bid}_{c}_top", len(texs))
                for t in bottoms + tops:
                    models[t] = plane_model(t, "minecraft:block/cross", "cross", "cross")
                # as for "tall": both halves are seeded from the lower half's position
                variants[f"half=lower,neon={c}"] = pick([{"model": ref(t)} for t in bottoms], weights)
                variants[f"half=upper,neon={c}"] = pick([{"model": ref(t)} for t in tops], weights)
            states = {"variants": variants}
            item, extra_items = neon_items(bid, textures.NEONS, lambda c: {"parent": "minecraft:item/generated", "textures": {"layer0": ref(f"{bid}_{c}_top")}})
        elif kind in ("tube_worms", "wall_tube_worms"):
            # each colour's looks by density (0.20.6: dense for a clump's middle, sparse for its edge), out and in;
            # a floor look turned four ways, a wall look as drawn and turned over, turned to face away from its wall.
            # The lists keep one order out and in, so a cluster keeps its look as its worms go in and out
            # (block.TubeWormsBlock.OUT; the near renderer finds the plumes of the look the game picked by the same
            # order, client.render.TubeWormsRenderer)
            wall = kind == "wall_tube_worms"
            looks = worm_looks(wall)
            variants = {}
            for c in textures.NEONS:
                t = {"worms": ref(f"tube_worms_{c}"), "plume": ref(f"tube_worm_plumes_{c}"), "glow": ref(f"tube_worm_plumes_{c}_glow")}
                for d, ls in looks.items():
                    for k, _ in ls:
                        for o in ("", "_in"):
                            models[f"{bid}_{c}_{d}_{k}{o}"] = {"parent": f"{MOD}:block/template/{bid}_{d}_{k}{o}",
                                                               "render_type": "minecraft:cutout", "textures": t}
                    for out, o in (("true", ""), ("false", "_in")):
                        sparse = "true" if d == "sparse" else "false"
                        if wall:
                            for facing, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
                                variants[f"facing={facing},neon={c},out={out},sparse={sparse}"] = pick(
                                    [dict({"model": ref(f"{bid}_{c}_{d}_{k}{o}")}, **({"y": r} if r else {})) for k, _ in ls])
                        else:
                            variants[f"neon={c},out={out},sparse={sparse}"] = pick(
                                [dict({"model": ref(f"{bid}_{c}_{d}_{k}{o}")}, **({"y": r} if r else {}))
                                 for k, _ in ls for r in (0, 90, 180, 270)])
            states = {"variants": variants}
            if wall:
                drop = "tube_worms"
            else:
                item, extra_items = neon_items(bid, textures.NEONS, lambda c: {"parent": ref(f"{bid}_{c}_dense_0")})
        elif kind == "glowworms":
            # 0.46.3 (block.GlowwormsBlock): every handful in each of its arrangements, turned four ways
            variants = {}
            for w in glowworms.WORMS:
                looks_ = []
                for k in range(glowworms.LAYOUTS):
                    m = f"{bid}_{w}_{k}"
                    models[m] = {"parent": f"{MOD}:block/template/{m}", "render_type": "minecraft:cutout", "textures": {"worms": ref(bid)}}
                    looks_ += [dict({"model": ref(m)}, **({"y": r} if r else {})) for r in (0, 90, 180, 270)]
                variants[f"worms={w}"] = looks_
            states = {"variants": variants}
            item = {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/{bid}"}}
        elif kind == "night_caps":
            # The same three caps and the same turn by day and night. Only the moonlit spots and rims shine.
            variants = {}
            for lit, template, tex in ((False, "pale_glowcap", bid + "_day"), (True, "neon_mushrooms_3", bid + "_lit")):
                name_ = bid + "_lit" if lit else bid
                skin = {"mushrooms": ref(tex)}
                if lit:
                    skin["glow"] = ref(tex + "_glow")
                models[name_] = {"parent": f"{MOD}:block/template/{template}", "render_type": "minecraft:cutout", "textures": skin}
                variants["lit=" + str(lit).lower()] = pick([dict({"model": ref(name_)}, **turn) for turn in FACE4.values()])
            states = {"variants": variants}
        elif kind == "mushrooms":
            # a model per count (block.NeonMushroomsBlock.MUSHROOMS) and colour, turned four ways by position
            variants = {}
            for c in textures.NEONS:
                t = {"mushrooms": ref(f"{bid}_{c}"), "glow": ref(f"{bid}_{c}_glow")}
                for n in plants_vent.MUSHROOM_LOOKS:
                    models[f"{bid}_{c}_{n}"] = {"parent": f"{MOD}:block/template/neon_mushrooms_{n}", "render_type": "minecraft:cutout",
                                                "textures": t}
                    variants[f"mushrooms={n},neon={c}"] = pick([dict({"model": ref(f"{bid}_{c}_{n}")}, **({"y": r} if r else {}))
                                                               for r in (0, 90, 180, 270)])
            states = {"variants": variants}
            item, extra_items = neon_items(bid, textures.NEONS, lambda c: {"parent": ref(f"{bid}_{c}_2")})
        elif kind == "crystal" and opts.get("amethyst"):
            # 0.27.2: vanilla's amethyst texture of this size in the block's colours (amethyst_looks.py), drawn again
            # through its glow palette at full brightness, turned as vanilla's; held as vanilla's item of this size
            tex = "block/" + opts["amethyst"]
            models[bid] = {"parent": f"{MOD}:block/template/cross_glow", "render_type": "minecraft:cutout",
                           "textures": {"cross": amethyst_looks.sprite(tex, opts["look"]),
                                        "glow": amethyst_looks.sprite(tex, opts["look"], glow=True)}}
            states = {"variants": {f"facing={f}": dict({"model": ref(bid)}, **turn) for f, turn in FACE6.items()}}
            item = {"parent": "minecraft:item/" + opts["amethyst"], "textures": {"layer0": amethyst_looks.sprite(tex, opts["look"])}}
        elif kind in ("cross", "vine", "crystal") or kind.startswith("vine_body:"):
            lengths = {n: variant_names(f"{bid}_above{n}", len(texs)) for n in range(1, opts.get("above", 0) + 1)}
            for t in [t for ts in lengths.values() for t in ts] or texs:
                if "template" in opts:
                    models[t] = {"parent": f"{MOD}:block/template/{opts['template']}", "render_type": "minecraft:cutout",
                                 "textures": {"flowers": ref(t)}}
                else:
                    models[t] = plane_model(t, "minecraft:block/cross", "cross", "cross", opts.get("dimmed"))
            if kind == "crystal":
                states = {"variants": {f"facing={f}": pick([dict({"model": ref(t)}, **turn) for t in texs], weights) for f, turn in FACE6.items()}}
            elif opts.get("resting"):
                # GlowbellBlock: rung by a rune it rests a while, its glow sunk to an ember (<look>_resting). The lists
                # are the same length and order, so a bell keeps its look as it dims.
                rests = [t + "_resting" for t in texs]
                for t in rests:
                    models[t] = plane_model(t, "minecraft:block/cross", "cross", "cross", opts.get("dimmed"))
                states = {"variants": {"resting=false": pick([{"model": ref(t)} for t in texs], weights),
                                       "resting=true": pick([{"model": ref(t)} for t in rests], weights)}}
            elif lengths:
                states = {"variants": {f"above={n}": pick([{"model": ref(t)} for t in ts], weights) for n, ts in lengths.items()}}
            else:
                states = {"variants": {"": pick([{"model": ref(t)} for t in texs], weights)}}
            if kind.startswith("vine_body:"):
                item = None
                drop = kind.split(":", 1)[1]
        elif kind == "tall":
            bottoms, tops = variant_names(bid + "_bottom", len(texs)), variant_names(bid + "_top", len(texs))
            for t in bottoms + tops:
                models[t] = plane_model(t, "minecraft:block/cross", "cross", "cross", opts.get("dimmed"))
            # Lists of the same length and order: both halves are seeded from the lower half's position, so variant k's
            # top always sits on variant k's bottom.
            states = {"variants": {"half=lower": pick([{"model": ref(t)} for t in bottoms], weights),
                                   "half=upper": pick([{"model": ref(t)} for t in tops], weights)}}
            item = {"parent": "minecraft:item/generated", "textures": {"layer0": ref(tops[0])}}
        elif kind == "cattails":
            variants = {}
            for part in CATTAIL_PARTS:
                ts = variant_names(f"{bid}_{part}", len(texs))
                for t in ts:
                    models[t] = plane_model(t, "minecraft:block/cross", "cross", "cross", opts.get("dimmed"))
                # Lists of one length and order for every part: all the blocks of a plant are seeded from its foot.
                for wet in ("false", "true"):
                    variants[f"part={part},waterlogged={wet}"] = pick([{"model": ref(t)} for t in ts], weights)
            states = {"variants": variants}
            item = {"parent": "minecraft:item/generated", "textures": {"layer0": ref(f"{bid}_short_top")}}
        elif kind == "moss_carpet":
            models[bid] = {"parent": "minecraft:block/carpet", "textures": {"wool": ref(opts["texture"])}}
            states = {"variants": {"": {"model": ref(bid)}}}
            if opts.get("frost"):
                # 0.28.6: the den in a frost family's frost moss (MossbackDen.FROST)
                models[bid + "_frost"] = {"parent": "minecraft:block/carpet", "textures": {"wool": ref(opts["frost"])}}
                states = {"variants": {"frost=false": {"model": ref(bid)}, "frost=true": {"model": ref(bid + "_frost")}}}
            item = {"parent": ref(bid)}
        elif kind == "carpet":
            look = "carpet_dimmed" if opts.get("dimmed") else "carpet"
            for t in texs:
                models[t] = plane_model(t, f"{MOD}:block/template/{look}", look, "texture")
            states = {"variants": {"": pick([{"model": ref(t), "y": r} for t in texs for r in (0, 90, 180, 270)])}}
        elif kind == "crust":
            # a crust over the ground (0.42.0): its cracked top in several looks, each turned four ways, one side for all
            for t in texs:
                models[t] = {"parent": "minecraft:block/cube_bottom_top",
                             "textures": {"top": ref(t), "side": ref(bid + "_side"), "bottom": ref(t)}}
            states = {"variants": {"": pick([{"model": ref(t), "y": r} for t in texs for r in (0, 90, 180, 270)])}}
            item = {"parent": ref(bid)}
        elif kind == "chalk":
            # white rock, its sides painted by the way they look (0.45.0): a quarter turn would swap them, so half turns only
            looks = [f"_{k}" if k > 1 else "" for k in range(1, opts["looks"] + 1)]
            for k in looks:
                ends = opts.get("ends", bid)
                models[bid + k] = {"parent": f"{MOD}:block/template/bright_cube",
                                   "textures": {"top": ref(ends + k), "side": ref(bid + "_side" + k), "dim": ref(bid + "_dim" + k)}}
            states = {"variants": {"": pick([{"model": ref(bid + k), "y": r} for k in looks for r in (0, 180)])}}
            item = {"parent": ref(bid)}
        elif kind == "reed_mat":
            # a raft lying on the water as a lily pad does, two bundles of stalks a pixel proud of it (0.42.0)
            for t in texs:
                models[t] = plane_model(t, f"{MOD}:block/template/reed_mat", "reed_mat", "texture")
            states = {"variants": {"": pick([{"model": ref(t), "y": r} for t in texs for r in (0, 90, 180, 270)])}}
        elif kind == "litter":
            for t in texs:
                models[t] = plane_model(t, f"{MOD}:block/template/carpet", "carpet", "texture")
            states = {"variants": {f"facing={f},look={k}": dict({"model": ref(t)}, **turn) for k, t in enumerate(texs) for f, turn in FACE4.items()}}
            drop = opts.get("drop", bid)
        elif kind == "lichen":
            for t in texs:
                models[t] = plane_model(t, f"{MOD}:block/template/lichen", "lichen", "texture")
            # Vanilla's multipart: a part per face, and every part when no face is set (as vanilla draws that state).
            # All parts of one block share a random seed, so all its faces show the same variant.
            parts = []
            for face, turn in LICHEN_TURNS.items():
                apply = pick([dict({"model": ref(t)}, **turn) for t in texs], weights)
                parts.append({"when": {face: "true"}, "apply": apply})
                parts.append({"when": {f: "false" for f in FACES}, "apply": apply})
            # 0.38.8: the snow sharing a hoarfrost block, drawn as vanilla's layers of that depth (in the frost's cutout)
            for n in range(1, opts.get("snow", 0) + 1):
                models[f"{bid}_snow{n}"] = {"parent": f"minecraft:block/snow_height{2 * n}", "render_type": "minecraft:cutout"}
                parts.append({"when": {"snow": str(n)}, "apply": {"model": ref(f"{bid}_snow{n}")}})
            states = {"multipart": parts}
        elif kind == "fern":
            fans = variant_names(bid + "_fan", len(texs))
            for k, t in enumerate(texs):
                models[t] = {"parent": f"{MOD}:block/template/fern", "render_type": "minecraft:cutout",
                             "textures": {"fern": ref(t), "fan_a": ref(fans[k]), "fan_b": ref(fans[(k + 1) % len(fans)])}}
            # each look also turned four ways, as its two fans differ
            states = {"variants": {"": pick([{"model": ref(t), "y": r} if r else {"model": ref(t)} for t in texs for r in (0, 90, 180, 270)],
                                            [w for w in weights for _ in range(4)] if weights else None)}}
        elif kind == "tall_fern":
            bottoms, tops = variant_names(bid + "_bottom", len(texs)), variant_names(bid + "_top", len(texs))
            fan_bottoms, fan_tops = variant_names(bid + "_fan_bottom", len(texs)), variant_names(bid + "_fan_top", len(texs))
            for k in range(len(texs)):
                models[bottoms[k]] = {"parent": f"{MOD}:block/template/tall_fern_lower", "render_type": "minecraft:cutout",
                                      "textures": {"fern": ref(bottoms[k]), "fan": ref(fan_bottoms[k]),
                                                   "skirt": ref(variant_names(opts["skirt"], len(texs))[k])}}
                models[tops[k]] = {"parent": f"{MOD}:block/template/tall_fern_upper", "render_type": "minecraft:cutout",
                                   "textures": {"fern": ref(tops[k]), "fan": ref(fan_tops[k])}}
            # as for "tall": both halves are seeded from the lower half's position, so variant k's top sits on its bottom
            states = {"variants": {"half=lower": pick([{"model": ref(t)} for t in bottoms], weights),
                                   "half=upper": pick([{"model": ref(t)} for t in tops], weights)}}
            item = {"parent": "minecraft:item/generated", "textures": {"layer0": ref(tops[0])}}
        elif kind == "hanging_fern":
            # one look per variant at each size (HangingFernBlock.SIZE): <id>, <id>_medium, <id>_large
            variants = {}
            for k_size, size in enumerate(HANGING_SIZES):
                hangs = variant_names(bid + size, len(texs))
                fronts, sides = variant_names(bid + size + "_front", len(texs)), variant_names(bid + size + "_side", len(texs))
                for k, t in enumerate(hangs):
                    models[t] = {"parent": f"{MOD}:block/template/hanging_fern{size}", "render_type": "minecraft:cutout",
                                 "textures": {"hang": ref(t), "front": ref(fronts[k]), "side": ref(sides[k])}}
                for f, turn in FACE4.items():
                    # unrolled (0.18.7, struck by a rune: its fronds let down the rock as a curtain), it looks the same
                    for unrolled in ("false", "true"):
                        variants[f"facing={f},size={k_size},unrolled={unrolled}"] = pick([dict({"model": ref(t)}, **turn) for t in hangs], weights)
            states = {"variants": variants}
            # with no item of its own it is another's, hung on a wall; else the item is painted as item/<id>
            item = None if "drop" in opts else {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/{bid}"}}
            drop = opts.get("drop", bid)
        elif kind == "wall_plant":
            for t in texs:
                models[t] = {"parent": "minecraft:block/coral_wall_fan", "render_type": "minecraft:cutout", "textures": {"fan": ref(t)}}
            states = {"variants": {f"facing={f}": pick([dict({"model": ref(t)}, **turn) for t in texs], weights) for f, turn in FACE4.items()}}
        elif kind == "coral_fan":
            for t in texs:
                models[t] = {"parent": "minecraft:block/coral_fan", "render_type": "minecraft:cutout", "textures": {"fan": ref(t)}}
            states = {"variants": {"": pick([{"model": ref(t)} for t in texs], weights)}}
        elif kind == "invisible":
            # Drawn as nothing (RenderShape.INVISIBLE): vanilla's empty air model stands in for every state.
            states = {"variants": {"": {"model": "minecraft:block/air"}}}
            item = None
        elif kind == "knee":
            variants = {}
            for part, looks in KNEE_LOOKS.items():
                names = [f"{bid}_{part}" + (f"_{i}" if i > 1 else "") for i in range(1, len(looks) + 1)]
                for n, look in zip(names, looks):
                    models[n] = knee_model(*look)
                variants[f"part={part}"] = pick([dict({"model": ref(n)}, **({"y": r} if r else {})) for n in names for r in (0, 90, 180, 270)])
            states = {"variants": variants}
            item = {"parent": ref(f"{bid}_alone")}
        elif kind == "giant_cap":
            made, states, item = glowcaps.assets(bid, ref)
            models.update(made)
        elif kind == "element":
            # 0.47.0: the element caves' blocks, each by its own maker (element_blocks.py)
            made, states, item = opts["make"](bid, opts)
            models.update(made)
            drop = opts.get("drop", bid)
        elif kind == "column":
            ends = {"end": ref(bid + "_top"), "side": ref(bid)}
            models[bid] = {"parent": "minecraft:block/cube_column", "textures": ends}
            models[bid + "_horizontal"] = {"parent": "minecraft:block/cube_column_horizontal", "textures": ends}
            states = {"variants": {"axis=x": {"model": ref(bid + "_horizontal"), "x": 90, "y": 90}, "axis=y": {"model": ref(bid)},
                                   "axis=z": {"model": ref(bid + "_horizontal"), "x": 90}}}
            item = {"parent": ref(bid)}
        elif kind in ("tree_fern", "tree_fern_stem"):
            assets = plants_jungle.crown_assets if kind == "tree_fern" else plants_jungle.stem_assets
            models, states = assets(bid, ref, lambda name: f"{MOD}:block/template/{name}")
            item = {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/tree_fern"}}
            drop = opts.get("drop", bid)
        elif kind == "shelf":
            for t in texs:
                models[t] = shelf_model(ref(t), ref(bid + "_under"), opts.get("glow_under", False), opts.get("fan", False))
            states = {"variants": {f"facing={f}": pick([dict({"model": ref(t)}, **turn) for t in texs], weights) for f, turn in FACE4.items()}}
            item = {"parent": ref(bid)}
        elif kind == "glow_cube" and opts.get("turns") == "overlay":
            # a vanilla rock under our overlay in variants, each in the eight turns of its overlay alone
            end, side = ROCKS[opts["rock"]]
            groups = overlays(opts)
            entries = []
            n = opts.get("variants", 1)
            for tv, mv in zip(variant_names(opts.get("texture", bid), n), variant_names(bid, n)):
                t = {"rock_end": end, "rock_side": side}
                for group, suffix in groups.items():
                    t[group], t[group + "_glow"] = ref(tv + suffix), ref(tv + suffix + "_glow")
                for mirror, turn in TURNS:
                    models[mv + turn_suffix(mirror, turn)] = {
                        "parent": f"{MOD}:block/template/{rock_template(groups)}{turn_suffix(mirror, turn)}",
                        "render_type": opts.get("render_type", "minecraft:cutout"), "textures": t}
                    entries.append({"model": ref(mv + turn_suffix(mirror, turn))})
            states = {"variants": {"": entries}}
            item = {"parent": ref(bid)}
        elif kind == "glow_cube":
            colours = textures.NEONS if opts.get("neon") else [None]
            for c in colours:
                m = bid if c is None else f"{bid}_{c}"
                if "rock" in opts:
                    # the vanilla rock, then our overlay and its glow on the faces the overlay covers
                    end, side = ROCKS[opts["rock"]]
                    t = {"rock_end": end, "rock_side": side}
                    for group, suffix in overlays(opts).items():
                        t[group], t[group + "_glow"] = ref(m + suffix), ref(m + suffix + "_glow")
                    template = rock_template(overlays(opts))
                else:
                    t = {"all": ref(m), "glow": ref(m + "_glow")}
                    template = "cube_glow"
                models[m] = {"parent": f"{MOD}:block/template/{template}", "render_type": "minecraft:cutout", "textures": t}
                if opts.get("turns"):
                    models[m + "_mirrored"] = {"parent": f"{MOD}:block/template/{template}_mirrored",
                                               "render_type": "minecraft:cutout", "textures": t}
            if opts.get("neon"):
                if opts.get("turns"):
                    states = {"variants": {f"neon={c}": [dict({"model": ref(f"{bid}_{c}" + ("_mirrored" if mirror else ""))},
                                                              **({"y": y} if y else {})) for mirror, y in TURNS]
                                           for c in colours}}
                else:
                    states = {"variants": {f"neon={c}": {"model": ref(f"{bid}_{c}")} for c in colours}}
                # The item property esoterra_depths:neon (client.ClientSetup) is the colour's place in block.Neon over
                # the last place, 0 to 1; a colour's model takes over from halfway below its value. The game uses the
                # last override that matches, so they go in order.
                last = len(colours) - 1
                item = {"parent": ref(f"{bid}_{colours[0]}"),
                        "overrides": [{"predicate": {f"{MOD}:neon": round((k - 0.5) / last, 4)}, "model": ref(f"{bid}_{c}")}
                                      for k, c in enumerate(colours) if k]}
            else:
                states = {"variants": {"": {"model": ref(bid)}}}
                item = {"parent": ref(bid)}
        elif kind == "jelly_cap":
            variants = {}
            for part, (height, base) in JELLY_CAP_PARTS.items():
                entries = []
                for k, (top, under) in enumerate(zip(variant_names(bid + ("_top" if base else "_crown"), 2), variant_names(bid + "_under", 2))):
                    m = f"{bid}_{part}" + (f"_{k + 1}" if k else "")
                    models[m] = jelly_cap_model(height, base, ref(top), ref(bid + ("_side" if base else "_dome_side")), ref(under) if base else None)
                    entries += [dict({"model": ref(m)}, **({"y": r} if r else {})) for r in (0, 90, 180, 270)]
                variants[f"part={part}"] = entries
            states = {"variants": variants}
            item = {"parent": ref(bid + "_body")}
        elif kind == "layers":
            # 0.28.6 (block.HeapBlock): a heap in layers of two pixels like vanilla's snow, its top and sides from option
            # top and side (option tops: that many looks of the top, <top>, <top>_2 ...); each height in every look,
            # turned four ways, so a heap's tops never line up
            tops = [opts["top"]] + [f"{opts['top']}_{k}" for k in range(2, opts.get("tops", 1) + 1)]
            for n in range(1, 9):
                for k, top in enumerate(tops):
                    models[f"{bid}_height{2 * n}" + (f"_{k + 1}" if k else "")] = {
                        "parent": f"{MOD}:block/template/layers_{n}", "textures": {"top": top, "side": opts["side"]}}
            states = {"variants": {f"layers={n}": pick([dict({"model": ref(f"{bid}_height{2 * n}" + (f"_{k + 1}" if k else ""))},
                                                             **({"y": r} if r else {}))
                                                        for k in range(len(tops)) for r in (0, 90, 180, 270)]) for n in range(1, 9)}}
            item = {"parent": ref(f"{bid}_height4")}
            drop = opts.get("drop", bid)
        elif kind == "trophy":
            # 0.28.9: the Rift Trophy (giant_skein.trophy_model). The lower half draws all of it, reaching up into the
            # upper, which is drawn as nothing (block.RiftTrophyBlock) and has a model only for the bits it breaks into;
            # the model faces north from a wall to its south, and FACE4 turns it to the others.
            models[bid] = dict(giant_skein.trophy_model(), render_type="minecraft:cutout", textures={
                "plate": ref(bid + "_plate"), "spine": ref(bid + "_spine"), "glow": ref(bid + "_spine_glow"),
                "particle": ref(bid + "_plate")})
            models[bid + "_top"] = {"textures": {"particle": ref(bid + "_spine")}}
            states = {"variants": {f"facing={f},half={h}": dict({"model": ref(bid)}, **turn) if h == "lower" else {"model": ref(bid + "_top")}
                                   for f, turn in FACE4.items() for h in ("lower", "upper")}}
            drop = opts["drop"]
        elif kind == "slab":
            # 0.36.1: vanilla's slab models drawn with one texture all round (option texture), the double slab drawn as
            # the full block (option full), as vanilla's slabs are
            tex = opts["texture"]
            faces = {"bottom": tex, "top": tex, "side": tex}
            models[bid] = {"parent": "minecraft:block/slab", "textures": dict(faces)}
            models[bid + "_top"] = {"parent": "minecraft:block/slab_top", "textures": dict(faces)}
            states = {"variants": {"type=bottom": {"model": ref(bid)}, "type=top": {"model": ref(bid + "_top")},
                                   "type=double": {"model": ref(opts["full"])}}}
            item = {"parent": ref(bid)}
        elif kind == "pointed":
            # vanilla's states and models (block/pointed_dripstone, two crossed planes), with our textures
            variants = {}
            for d in ("down", "up"):
                for thickness in textures.POINTED_DRIP_THICKNESS:
                    t = f"{bid}_{d}_{thickness}"
                    models[t] = {"parent": "minecraft:block/pointed_dripstone", "render_type": "minecraft:cutout",
                                 "textures": {"cross": ref(t)}}
                    variants[f"thickness={thickness},vertical_direction={d}"] = {"model": ref(t)}
            states = {"variants": variants}
            item = {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/{bid}"},
                    "display": POINTED_ITEM_DISPLAY}
        else:
            raise ValueError(f"{bid}: unknown kind {kind}")
        if opts.get("glow_under"):
            glowing.add(bid)
        if not opts.get("shader_glow", True):
            as_rock.add(bid)
        for mname, m in models.items():
            for key, tex in m.get("textures", {}).items():  # (a vanilla model's child, as the snow in hoarfrost, has its own)
                if tex in RECOLOURED:  # 0.27.2: vanilla's amethyst (0.34.6: and gravel), recoloured by the game as it loads
                    if key.endswith("glow") and opts.get("shader_glow", True):
                        glowing.add(bid)
                    continue
                if tex.startswith("minecraft:"):  # vanilla's, which the game has: only those known (a typo is refused)
                    assert tex in VANILLA_TEXTURES, f"{bid}: {tex} is not one of the vanilla textures gen_data knows (VANILLA_TEXTURES)"
                    continue
                painted = "block/" + tex.split("block/", 1)[1]
                if key.endswith("glow") or tex.endswith("_glow"):  # an overlay: #glow, or a face's (#top_glow, #side_glow)
                    assert painted[:-len("_glow")] in textures.GLOW, f"{bid}: no glow overlay is painted for {tex}"
                    used_glow.add(painted[:-len("_glow")])
                    if opts.get("shader_glow", True):
                        glowing.add(bid)
                else:
                    assert painted in textures.PAINTERS, f"{bid}: no painter for {tex}"
            write(os.path.join(ASSETS, "models", "block", mname + ".json"), m)
        write(os.path.join(ASSETS, "blockstates", bid + ".json"), states)
        if opts.get("no_item"):
            item, extra_items = None, {}
        if item is not None:
            for name_, m_ in dict(extra_items, **{bid: item}).items():
                for tex in m_.get("textures", {}).values():  # an item's sprite needs a painter too (or the atlas source)
                    assert tex in RECOLOURED or tex.split(":", 1)[1] in textures.PAINTERS, f"{bid}: no painter for its item's {tex}"
                write(os.path.join(ASSETS, "models", "item", name_ + ".json"), m_)
        if bid in NO_DROP:
            pass
        elif opts.get("drops") == "cluster":
            write(os.path.join(DATA, "loot_tables", "blocks", bid + ".json"), cluster_loot(bid, SHARD))
        elif opts.get("drops") == "mushroom":
            write(os.path.join(DATA, "loot_tables", "blocks", bid + ".json"), mushroom_loot(bid, opts["small"]))
        elif opts.get("drops") == "flint":
            write(os.path.join(DATA, "loot_tables", "blocks", bid + ".json"), flint_loot(bid))
        elif opts.get("drops") == "gravel":
            write(os.path.join(DATA, "loot_tables", "blocks", bid + ".json"), gravel_loot(bid))
        elif opts.get("drops") == "gravel_slab":
            write(os.path.join(DATA, "loot_tables", "blocks", bid + ".json"), gravel_slab_loot(bid, opts["full"]))
        elif kind == "leaves":
            write(os.path.join(DATA, "loot_tables", "blocks", bid + ".json"), leaves_loot(bid))
        elif kind == "clover":
            write(os.path.join(DATA, "loot_tables", "blocks", bid + ".json"), petals_loot(bid))
        elif opts.get("drops") == "snow":
            write(os.path.join(DATA, "loot_tables", "blocks", bid + ".json"), shared_snow_loot(bid, opts["snow"]))
        else:
            write(os.path.join(DATA, "loot_tables", "blocks", bid + ".json"),
                  loot(bid, drop, kind, opts.get("chance"), opts.get("neon", False), opts.get("shears", False),
                       opts.get("silk", False) or opts.get("drops") == "silk", opts.get("per_block")))
    unused = set(textures.GLOW) - used_glow
    assert not unused, f"glow overlays no model draws: {sorted(unused)}"
    write(os.path.join(ASSETS, "glowing_blocks.json"), {"blocks": sorted(glowing), "as_rock": sorted(as_rock)})
    lang[f"itemGroup.{MOD}"] = "Esoterra: Depths"
    return lang


# =============================================================================================== sapphire shards
# 0.27.2: what a sapphire cluster drops, as amethyst's drops shards: vanilla's amethyst shard recoloured, and four of
# them make a block of sapphire, as amethyst's do (the advancement puts the recipe in the recipe book once a shard is
# held, as vanilla's does for amethyst).
SHARD = f"{MOD}:sapphire_shard"


def sapphire_items():
    write(os.path.join(ASSETS, "models", "item", "sapphire_shard.json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": amethyst_looks.sprite("item/amethyst_shard", "sapphire")}})
    write(os.path.join(DATA, "recipes", "sapphire_block.json"),
          {"type": "minecraft:crafting_shaped", "category": "building", "key": {"#": {"item": SHARD}}, "pattern": ["##", "##"],
           "result": {"item": f"{MOD}:sapphire_block"}, "show_notification": True})
    write(os.path.join(DATA, "advancements", "recipes", "building_blocks", "sapphire_block.json"),
          {"parent": "minecraft:recipes/root",
           "criteria": {"has_sapphire_shard": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": [SHARD]}]}},
                        "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipe": f"{MOD}:sapphire_block"}}},
           "requirements": [["has_sapphire_shard", "has_the_recipe"]], "rewards": {"recipes": [f"{MOD}:sapphire_block"]},
           "sends_telemetry_event": False})
    return {f"item.{MOD}.sapphire_shard": "Sapphire Shard"}


# =============================================================================================== falling slabs
# 0.36.1: three nether gravel in a row make six slabs, as three gravel make six of Terrain Slabs' gravel slabs (the
# advancement puts the recipe in the recipe book once nether gravel is held, as vanilla's do for its slabs).
def falling_slab_items():
    for block in ("nether_gravel",):
        full, slab = f"{MOD}:{block}", f"{MOD}:{block}_slab"
        write(os.path.join(DATA, "recipes", block + "_slab.json"),
              {"type": "minecraft:crafting_shaped", "category": "building", "key": {"#": {"item": full}}, "pattern": ["###"],
               "result": {"item": slab, "count": 6}, "show_notification": True})
        write(os.path.join(DATA, "advancements", "recipes", "building_blocks", block + "_slab.json"),
              {"parent": "minecraft:recipes/root",
               "criteria": {f"has_{block}": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": [full]}]}},
                            "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipe": slab}}},
               "requirements": [[f"has_{block}", "has_the_recipe"]], "rewards": {"recipes": [slab]},
               "sends_telemetry_event": False})


# =============================================================================================== biomes
# The biomes, their features and the block tags they use live in worldgen.py.


def tags():
    # Band stone: nothing breaks it, moves it or grows through it.
    # 0.23.1: and no feature carves or grows through a rune stone either, nor does a geode swallow one
    stones = [f"{MOD}:{b}" for b in rune_stones.BLOCK_IDS]
    # 0.30.0: and no feature overwrites a stone chest, as none overwrites vanilla's chests (0.34.8: any of them)
    kept = {"features_cannot_replace": stones + [f"{MOD}:{b}" for b in stone_chest.CHESTS], "geode_invalid_blocks": stones}
    for t in ("dragon_immune", "wither_immune", "features_cannot_replace", "geode_invalid_blocks"):
        tag("minecraft", "blocks", t, [f"{MOD}:band_stone"] + kept.get(t, []))
    for (ns, name), ids in BLOCK_TAGS.items():
        tag(ns, "blocks", name, [f"{MOD}:{b}" for b in ids])
    tag(MOD, "blocks", "plants", [f"{MOD}:{b}" for b in BLOCKS if b not in NOT_PLANTS] + VANILLA_PLANTS)
    # 0.34.6: nether gravel is gravel to recipes that take any (forge:gravel), as its block is
    tag("forge", "items", "gravel", [f"{MOD}:nether_gravel"])
    # 0.36.1: its slab is a slab to recipes and other mods, as its block is
    tag("minecraft", "items", "slabs", [f"{MOD}:nether_gravel_slab"])


def biome_modifiers():
    write(os.path.join(DATA, "forge", "biome_modifier", "remove_create_striations.json"), {"type": f"{MOD}:remove_create_striations"})
    # 0.33.9: Create's layered stone bands out of the Nether (NetherBandsModifier reads the config). Until 0.36.2 it was
    # nether_veins.json, which also took vanilla's scattered quartz out for the mod's quartz veins; Esoterra: Core
    # draws the veins and takes it out now.
    write(os.path.join(DATA, "forge", "biome_modifier", "nether_bands.json"), {"type": f"{MOD}:nether_bands"})
    # Immersive Weathering's surface frost gives way to the mod's hoarfrost (worldgen.UPPER_MODIFIER_FEATURES). Forge
    # removes features after every mod has added its own, whatever the load order.
    write(os.path.join(DATA, "forge", "biome_modifier", "remove_iw_surface_frost.json"), {
        "type": "forge:remove_features", "biomes": "#immersive_weathering:icy", "features": "immersive_weathering:frost_patch",
        "steps": "top_layer_modification"})
    # Being in #immersive_weathering:icy (so their icicles never melt) also gives the mod's two cold caves IW's own
    # icicle clusters, wherever they lie above y 92: in a frozen Root Vault's thawed halls too. Their ice is placed by
    # the mod (worldgen.py, near the openings only), so IW's go.
    write(os.path.join(DATA, "forge", "biome_modifier", "remove_iw_cave_icicles.json"), {
        "type": "forge:remove_features", "biomes": [f"{MOD}:frozen_rootvaults", f"{MOD}:frost_fern_grotto"],
        "features": "immersive_weathering:icicles", "steps": "top_layer_modification"})
    # No vanilla bats anywhere (0.30.7, Taran: "Remove vanilla bats everywhere."): every biome of every mod and dimension
    # drops vanilla's bat from its spawns, after every mod has
    # added its own. The mod's own biomes list none (worldgen.spawners); creature/VanillaBats turns away the rest.
    write(os.path.join(DATA, "forge", "biome_modifier", "no_vanilla_bats.json"), {
        "type": "forge:remove_spawns", "biomes": {"type": "forge:any"}, "entity_types": "minecraft:bat"})
    # No azalea trees in the woods over lush caves (0.48.7, Taran: "Can you also stop vanilla's azalea trees from
    # generating?"): every biome drops the feature, which grows the tree, its rooted dirt and the roots hanging under it.
    # The azalea bushes of the caves stay, and bone meal still grows one into a tree.
    write(os.path.join(DATA, "forge", "biome_modifier", "no_azalea_trees.json"), {
        "type": "forge:remove_features", "biomes": {"type": "forge:any"}, "features": "minecraft:rooted_azalea_tree"})


def creature_data():
    """The creatures' drops: the Mossback's (and what it hunts), the Skein's, the giant Skein's and the chimney lurker's."""
    write(os.path.join(DATA, "loot_tables", "entities", "mossback.json"), {
        "type": "minecraft:entity",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:mossback_hide", "functions": [
            {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 2}},
            {"function": "minecraft:looting_enchant", "count": {"type": "minecraft:uniform", "min": 0, "max": 1}}]}]},
                  # now and then a rune of the Upper Caves, when a player kills it, and often one of the layer's two
                  # kinds of collect rune (0.22.6: armor's sets want three of a kind)
                  runes.drop_pool(0.25, 0.05, [("upper_caves", None)]),
                  runes.drop_pool(0.5, 0.1, [("collect/upper_caves", None)])]})
    # cave animals it catches when hungry. Not axolotls or creepers since 0.38.8 (Taran: "Have mossbacks ignore axolotls
    # and creepers"): it leaves them be, and a creeper's blast or an axolotl's bite does not turn it on them either
    # (mossback_ignores, MossbackEntity.IGNORES)
    tag(MOD, "entity_types", "mossback_prey", ["minecraft:bat", "minecraft:glow_squid", "minecraft:frog", "minecraft:rabbit",
                                               "minecraft:chicken", "minecraft:fox", "minecraft:goat", "minecraft:sheep",
                                               "minecraft:pig", "minecraft:silverfish"])
    tag(MOD, "entity_types", "mossback_ignores", ["minecraft:axolotl", "minecraft:creeper"])
    write(os.path.join(ASSETS, "models", "item", "mossback_hide.json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/mossback_hide"}})
    # the Skein: a plate or two of its shell, and no rune (0.34.2, Taran: "Have the normal Skein not drop runes."; it
    # gave one of the Blue Reaches' or Deep Gardens' runes 35% and Fleet or Thirst 45%). The Blue Reaches' runes come
    # from the giant Skein, its rune stones and, Fleet and Thirst, any other hostile killed there (rune.loot.LayerDrops).
    write(os.path.join(DATA, "loot_tables", "entities", "skein.json"), {
        "type": "minecraft:entity",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:skein_plate", "functions": [
            {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 2}},
            {"function": "minecraft:looting_enchant", "count": {"type": "minecraft:uniform", "min": 0, "max": 1}}]}]}]})
    write(os.path.join(ASSETS, "models", "item", "skein_plate.json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/skein_plate"}})
    # 0.18.8: the giant Skein of the Deep Blue Rift, one to a rift and gone for good once killed, so it pays well: its
    # big plates, and when a player kills it a rune of the Blue Reaches for certain and sometimes one of the Deep
    # Gardens' too. And one spine (0.28.9; it was three to five): the spine mounts as a Rift Trophy, one for each rift
    # cleared (Taran's pick on the drops card), so looting adds none.
    write(os.path.join(DATA, "loot_tables", "entities", "giant_skein.json"), {
        "type": "minecraft:entity",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:giant_skein_spine"}]},
                  {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:skein_plate", "functions": [
                      {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 4, "max": 7}}]}]},
                  runes.drop_pool(1.0, 0.0, [("blue_reaches", None)]),
                  runes.drop_pool(0.4, 0.1, [("deep_gardens", None)]),
                  runes.drop_pool(1.0, 0.0, [("collect/blue_reaches", None)])]})
    write(os.path.join(ASSETS, "models", "item", "giant_skein_spine.json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/giant_skein_spine"}})
    # 0.21.0: the chimney lurker of the Deep Gardens' vents: a fang or two, and when a player kills it, a rune of the Deep
    # Gardens a little more often than a Skein gives one (it is the layer's hunter, and a hard fight). 0.29.1: each spine
    # keeps its spider's colour (Taran's card pick "Its spider's colour", for Esoterra: Core's argon tubes), the tag
    # esoterra_depths:neon (creature.LurkerSpineItem) set from the spider's Colour (block.Neon's order); one with none
    # yet (a spider killed before its first tick) drops plain spines, as all did before
    spine = f"{MOD}:chimney_lurker_fang"
    coloured = [{"type": "minecraft:item", "name": spine,
                 "conditions": [{"condition": "minecraft:entity_properties", "entity": "this",
                                 "predicate": {"nbt": "{Colour:%db}" % k}}],
                 "functions": [{"function": "minecraft:set_nbt", "tag": '{"%s:neon":"%s"}' % (MOD, c)}]}
                for k, c in enumerate(textures.NEONS)]
    write(os.path.join(DATA, "loot_tables", "entities", "chimney_lurker.json"), {
        "type": "minecraft:entity",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:alternatives",
                                            "children": coloured + [{"type": "minecraft:item", "name": spine}]}],
                   "functions": [
                       {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 2}},
                       {"function": "minecraft:looting_enchant", "count": {"type": "minecraft:uniform", "min": 0, "max": 1}}]},
                  runes.drop_pool(0.4, 0.05, [("deep_gardens", None)]),
                  runes.drop_pool(0.5, 0.1, [("collect/deep_gardens", None)])]})
    # its model picks a coloured spine's by esoterra_depths:neon (client.ClientSetup): 0 plain, then a quarter a colour
    write(os.path.join(ASSETS, "models", "item", "chimney_lurker_fang.json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/chimney_lurker_fang"},
           "overrides": [{"predicate": {f"{MOD}:neon": (k + 1) / 4}, "model": f"{MOD}:item/chimney_lurker_fang_{c}"}
                         for k, c in enumerate(textures.NEONS)]})
    for c in textures.NEONS:
        write(os.path.join(ASSETS, "models", "item", f"chimney_lurker_fang_{c}.json"),
              {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/chimney_lurker_fang_{c}"}})
    # 0.23.7: the ember urchin of the Wasteland: a few of its spines (the cards' "Ember spines that burn like blaze
    # rods"); no rune, the Wasteland has none of its own. Its pricks are their own damage, scaled as a mob's blows are
    # (so none in Peaceful, where it only shoves).
    write(os.path.join(DATA, "loot_tables", "entities", "ember_urchin.json"), {
        "type": "minecraft:entity",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:ember_urchin_spine", "functions": [
            {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 3}},
            {"function": "minecraft:looting_enchant", "count": {"type": "minecraft:uniform", "min": 0, "max": 1}}]}]}]})
    write(os.path.join(DATA, "damage_type", "ember_urchin.json"),
          {"message_id": f"{MOD}.ember_urchin", "exhaustion": 0.1, "scaling": "when_caused_by_living_non_player", "effects": "poking"})


# Entities that are not creatures (creatures.py names those): 0.5.1's lava bomb, thrown by the Caldera's eruptions.
ENTITY_NAMES = {"lava_bomb": "Lava Bomb", "freed_rune": "Freed Rune", "ground_heave": "Heaving Ground", "player_body": "Body"}

# 2026-12-03: a dead player's body (entity.body.PlayerBody): its name as a chest's title, and the word a looter gets
# when only its owner may open it (bodies.whoLoots OWNER)
BODY_NAMES = {
    f"entity.{MOD}.player_body.named": "%s's Body",
    f"{MOD}.body.not_yours": "Only %s can open this body",
}


def lang(extra):
    out = dict(extra)
    # the blue fireflies (creature.FireflySwarm; tools/fireflies.py paints their glow): one entity is a whole swarm
    out[f"entity.{MOD}.firefly_swarm"] = "Blue Fireflies"
    # 0.25.3: the Cave Bats (creature.BatColony; drawn as vanilla's bats, with its texture, since 0.25.6): one entity is a whole colony
    out[f"entity.{MOD}.bat_colony"] = "Cave Bats"
    # 0.28.7: vanilla's gold ore is Native Gold (Taran: "Have vanilla gold ore generate rarely in badlands biomes and name
    # it native gold"), the deepslate one too so the pair match in JEI. The two blocks take these keys of the mod's own
    # (NativeGoldFeature.rename): a copy of vanilla's keys in assets/minecraft/lang loses to vanilla's own file, which
    # Forge 1.20.1 lays over the mods' resources.
    out.update(NATIVE_GOLD_NAMES)
    write(os.path.join(ASSETS, "lang", "en_us.json"), dict(sorted(out.items())))


# The names vanilla's gold ores take (NativeGoldFeature.NAME_KEY and DEEPSLATE_NAME_KEY).
NATIVE_GOLD_NAMES = {
    f"block.{MOD}.native_gold": "Native Gold",
    f"block.{MOD}.deepslate_native_gold": "Deepslate Native Gold",
}


# The mod's particle types (ERParticles): the first three and the lava spatter reuse vanilla sprites, the others have
# their own (textures/particle, painted by tools/particles.py); CaveParticles tints and animates them. Every type ERParticles registers needs its file
# here (check_data checks it): one without crashes the game when it is spawned.
PARTICLES = {
    "steam": [f"minecraft:big_smoke_{i}" for i in range(12)],
    "ember": ["minecraft:generic_0", "minecraft:generic_1"],
    "pollen": ["minecraft:generic_0"],
    # 0.8.0: painted by tools/particles.py
    "volcanic_smoke": [f"{MOD}:volcanic_smoke_{i}" for i in range(4)],
    # 0.9.0: the quakes' grit, painted by tools/particles.py
    "grit": [f"{MOD}:grit_{i}" for i in range(3)],
    # 0.9.0: the eruptions' lava spatter, vanilla's lava sprite drawn full-bright (CaveParticles.Spatter)
    "lava_spatter": ["minecraft:lava"],
    # 0.9.0 (pack look fixes): the fountain's lava gobs and the fire at the mouth, painted by tools/particles.py; the
    # plume's dark ash, the blasts' ash and the crashes' rock dust tint the volcanic smoke's puffs
    "lava_gob": [f"{MOD}:lava_gob_{i}" for i in range(4)],
    "fireball": [f"{MOD}:fireball_{i}" for i in range(4)],
    # 0.9.0 (eruption effects, round 2): the clouds and the plume take soft puffs of their own (the smoke's hard-stepped
    # puffs showed square facets blown up), and the blasts' flash, the vents' glow and the rubble have their own sprites
    "eruption_ash": [f"{MOD}:ash_puff_{i}" for i in range(4)],
    "blast_ash": [f"{MOD}:soft_puff_{i}" for i in range(4)],
    "rock_dust": [f"{MOD}:soft_puff_{i}" for i in range(4)],
    # (round 3) the blasts' flash takes white-hot sprites of its own, after the glow's and the blaze's (picked by index)
    "flash": [f"{MOD}:flash_{i}" for i in range(2)] + [f"{MOD}:flash_hot_{i}" for i in range(2)],
    "rubble": [f"{MOD}:rubble_{i}" for i in range(4)],
    # 0.20.2: the motes drifting up off the Deep Gardens' grass and small mushrooms, tinted their colour
    # (CaveParticles.Spore), painted by tools/plants_vent.py
    "spore": [f"{MOD}:spore_{i}" for i in range(2)],
    # 0.31.0: the motes drifting down from under the jellyfish caps, the spores' sprites (CaveParticles.CapSpore)
    "cap_spore": [f"{MOD}:spore_{i}" for i in range(2)],
    # 0.47.0: light catching on the element caves' crystals, from a dot to a four-pointed star (CaveParticles.Glint)
    "glint": [f"{MOD}:glint_{i}" for i in range(3)],
    # 0.49.3: water dripping in the caves under swamps and along rivers (client.CaveDrips)
    "cave_drip": [f"{MOD}:drip_{i}" for i in range(3)],
    "drip_ring": [f"{MOD}:drip_ring_{i}" for i in range(6)],
    "drip_bead": [f"{MOD}:drip_bead"],
    # 0.39.9: the petals drifting down from wisteria, as a cherry tree's (client.WisteriaPetals), painted by
    # tools/plants_temperate.py
    "wisteria_petals": [f"{MOD}:wisteria_petal_{i}" for i in range(8)],
    "white_wisteria_petals": [f"{MOD}:white_wisteria_petal_{i}" for i in range(8)],
    # 0.43.3: the mist over the cypress swamps' water
    # the banks on the water, then the clouds (SwampMist's CLOUDS says where they start)
    "swamp_mist": [f"{MOD}:swamp_mist_{i}" for i in range(4)] + [f"{MOD}:cloud_bank_{i}" for i in range(4)]
                  + [f"{MOD}:mist_patch_{i}" for i in range(4)],
    # 0.44.1: the fireflies over the Mistfens at night
    "fen_firefly": [f"{MOD}:fen_firefly"],
}


def particles():
    for name, sprites in PARTICLES.items():
        write(os.path.join(ASSETS, "particles", name + ".json"), {"textures": sprites})


def ruin_loot():
    """0.22.4: the lower Galleries' ruins' chests (GalleriesRuinsFeature). The chests in two or three of a cluster's huts
    hold the builders' leavings: gold, iron, torches for the dark, obsidian, a bottle of fire resistance for the lava,
    now and then a diamond, a golden apple or ancient debris. The chest in its big structure held a rune for certain
    beside two to four of them (Taran's card: "A rune and some loot") until 0.24.5, when Taran's rune stone card took the
    rune out ("Chest without its rune": the ruins' runes are all in the rune stones in their walls, rune_stones.py); it
    rolls the leavings as the huts' chests do, so it is not the poorest of the cluster's chests. Its table keeps its name,
    which an old world's unopened chests still name."""
    def item(name, weight, lo=1, hi=1, extra=None):
        e = {"type": "minecraft:item", "name": name, "weight": weight}
        f = [] if lo == hi == 1 else [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
        if extra: f.append(extra)
        if f: e["functions"] = f
        return e
    leavings = [item("minecraft:gold_nugget", 20, 3, 9), item("minecraft:gold_ingot", 10, 1, 3), item("minecraft:iron_ingot", 12, 1, 4),
                item("minecraft:torch", 12, 4, 12), item("minecraft:obsidian", 8, 1, 3), item("minecraft:magma_cream", 6, 1, 3),
                item("minecraft:experience_bottle", 8, 1, 4),
                item("minecraft:potion", 6, extra={"function": "minecraft:set_potion", "id": "minecraft:fire_resistance"}),
                item("minecraft:diamond", 3, 1, 2), item("minecraft:golden_apple", 2), item("minecraft:ancient_debris", 1)]
    for name in ("galleries_ruin", "galleries_ruin_rune"):
        write(os.path.join(DATA, "loot_tables", "chests", name + ".json"), {
            "type": "minecraft:chest",
            "pools": [{"rolls": {"type": "minecraft:uniform", "min": 3, "max": 6}, "entries": leavings}]})


def for_core():
    """What Esoterra: Core, if it is there, needs to know of the element caves' blocks: which it takes as its own ores in
    its recipes (the blocks drop themselves, to build with, and go into its furnaces and basins as they are), which give
    off ultraviolet, which give off radon and feed autunite, and how radioactive the uranium minerals are, the dose a
    second each gives a block away. The reactor ore gives a thousand times as much while it is awake, most of which its
    pool's water stops."""
    ids = lambda *names: [f"{MOD}:{n}" for n in names]
    for mineral, blocks in {
            "spodumene": ("kunzite_crystal", "hiddenite_crystal", "spodumene_crystal", "large_kunzite_bud", "kunzite_cluster", "hiddenite_cluster"),
            "lepidolite": ("lepidolite", "lepidolite_books"), "pollucite": ("pollucite",),
            "uraninite": ("pitchblende", "reactor_pitchblende", "gummite"),
            "chromite": ("chromitite",), "pentlandite": ("pentlandite", "molten_pentlandite")}.items():
        tag("esoterra_core", "items", "minerals/" + mineral, ids(*blocks))
    # polished and cut as the moon's is
    tag("esoterra_core", "items", "anorthosite", ids("anorthosite"))
    tag("esoterra_core", "blocks", "gives_ultraviolet", ids("blacklight_cap", "wall_blacklight_cap"))
    tag("esoterra_core", "blocks", "seeps_radon", ids("pitchblende", "reactor_pitchblende", "gummite"))
    tag("esoterra_core", "blocks", "autunite_grows_on", ids("pitchblende", "gummite"))
    doses = {"pitchblende": 0.004, "reactor_pitchblende": 0.004, "gummite": 0.002, "torbernite": 0.001, "sklodowskite": 0.001}
    write(os.path.join(DATA, "radioactivity", "elements.json"), {
        "items": {f"{MOD}:{b}": d for b, d in doses.items()},
        "blocks": dict({f"{MOD}:{b}": d for b, d in doses.items()}, **{f"{MOD}:reactor_pitchblende[awake=true]": 4.0})})


def bloom_dyes():
    """The colours the element caves' crusts and sprays grind to: cobalt's pink, which fire turns to the blue painters
    know it by, nickel's apple green and chromium's green."""
    def recipe(name, body):
        write(os.path.join(DATA, "recipes", name + ".json"), body)
    for name, blooms, dye in (("pink_dye_from_cobalt_bloom", ("cobalt_bloom", "cobalt_crust"), "pink_dye"),
                              ("lime_dye_from_nickel_bloom", ("nickel_bloom",), "lime_dye"),
                              ("green_dye_from_uvarovite", ("uvarovite",), "green_dye")):
        recipe(name, {"type": "minecraft:crafting_shapeless", "category": "misc", "group": dye,
                      "ingredients": [[{"item": f"{MOD}:{b}"} for b in blooms]], "result": {"item": f"minecraft:{dye}"}})
    recipe("blue_dye_from_cobalt_bloom", {
        "type": "minecraft:smelting", "category": "misc", "group": "blue_dye", "cookingtime": 200, "experience": 0.1,
        "ingredient": [{"item": f"{MOD}:cobalt_bloom"}, {"item": f"{MOD}:cobalt_crust"}], "result": "minecraft:blue_dye"})


def main():
    kept = {}
    for path in KEPT:
        assert os.path.isfile(path), f"{path}: a kept file is missing (restore it from git)"
        with open(path, "rb") as f:
            kept[path] = f.read()
    for d in OWNED:
        if os.path.isdir(d): shutil.rmtree(d)
        elif os.path.isfile(d): os.remove(d)
    names = block_assets()
    for_core()
    bloom_dyes()
    textures.write_all(os.path.join(ASSETS, "textures"))
    # 0.29.0: the Mossback Hide and Skein Plate plating's looks on armor, its smithing recipe and its words (plating.py)
    names.update(plating.write_all(ASSETS, DATA, write))
    # 0.27.2: the crystals recoloured from vanilla's amethyst, and the sapphire shard
    amethyst_looks.write_all(RES, write, extra=[nether_gravel.SOURCE])
    names.update(sapphire_items())
    # 0.36.1: the nether gravel slab's recipe
    falling_slab_items()
    # 0.23.1: the rune stones, a hidden block in each layer that frees runes when broken (rune_stones.py)
    names.update(rune_stones.write_all(RES, write))
    # 0.30.0: the stone chest of the ancient cities and the Galleries' ruins (stone_chest.py); 0.34.8: the blackstone,
    # nether brick, purpur and sandstone chests of the bastions, fortresses, end cities, desert pyramids and warm ruins
    names.update(stone_chest.write_all(RES, write))
    # 0.38.7: the surface ruins' pockets: their structure, structure set and biomes, their chests' loot and the glyph
    # stones (surface_ruins.py)
    names.update(surface_ruins.write_all(RES, write, tag))
    # 0.39.2: vanilla's lily pad drawn anew in four looks (small pads, a flowering pad) and the big lily pad (lily_pads.py)
    names.update(lily_pads.write_all(RES, write, lambda n, img: img.save(os.path.join(ASSETS, "textures", "block", n + ".png"))))
    # 0.12.0: the timed swords' blade light and swing sweep (textures/misc)
    swings.write_all(ASSETS)
    names.update(worldgen.write_all(DATA, RES, write))
    # 0.39.8: the biome overhaul's groundwork: the shared family and rock tags, the sub-biomes, vanilla's stone blobs
    # and lava lakes out, and the tree builder's first kinds (surface.py)
    names.update(surface.write_all(RES, write, tag))
    tags()
    biome_modifiers()
    names.update(sounds.write_all(ASSETS, write))
    names.update(creatures.write_all(ASSETS, write))
    names.update(runes.write_all(RES, write, tag))
    # 0.20.5: the rune table's pixel art (textures/gui)
    rune_table_art.write_all(ASSETS)
    # the zombies' and skeletons' looks, four each (textures/entity/undead, undead_looks.py)
    undead_looks.write_all(ASSETS)
    names.update({f"entity.{MOD}.{e}": n for e, n in ENTITY_NAMES.items()})
    names.update(BODY_NAMES)
    creature_data()
    ruin_loot()
    particles()
    lang(names)
    for path, data in kept.items():
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "wb") as f:
            f.write(data)
    print("data written")
    # The game refuses the whole datapack over one unknown id, and unit tests never load it.
    problems = check_data.main()
    assert not problems, "the datapack would not load:\n" + "\n".join(problems)


if __name__ == "__main__":
    main()
