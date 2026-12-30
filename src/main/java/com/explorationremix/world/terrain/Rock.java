package com.explorationremix.world.terrain;

/**
 * The blocks the deep world is built from, before they become block states. Every one is vanilla or Create (with a
 * vanilla stand-in when Create is missing), except band stone and the ores, which are Esoterra: Core's (vanilla's when
 * it is missing). The colour is only for the offline preview.
 */
public enum Rock {
    STONE(0x7d7d7d),
    DEEPSLATE(0x4f4f55),
    COBBLED_DEEPSLATE(0x4a4a4e),
    TUFF(0x6b6c64),
    CALCITE(0xdedfda),
    LIMESTONE(0xb0aa98),
    OCHRUM(0xc39a4e),
    ASURINE(0x4f6e9c),
    CRIMSITE(0x8e3a36),
    VERIDIUM(0x3e7868),
    SCORIA(0x6e4b3e),
    SCORCHIA(0x3d3532),
    BLACKSTONE(0x2b2429),
    BASALT(0x515157),
    SMOOTH_BASALT(0x47474c),
    GRANITE(0x966856),
    DRIPSTONE(0x876b5b),
    BEDROCK(0x575757),
    BAND_STONE(0x1d1a26),
    MOSS(0x5b702e),
    GRASS(0x5e8d3b),
    DIRT(0x86603f),
    ROOTED_DIRT(0x8f674b),
    CLAY(0xa0a6b4),
    SAND(0xdacfa2),
    GRAVEL(0x847e7c),
    MAGMA(0x8f401f),
    GILDED_BLACKSTONE(0x6c4d2b),
    GOLD_ORE(0xb5a36a),
    DEEPSLATE_GOLD_ORE(0x77705b),
    DEEPSLATE_DIAMOND_ORE(0x5b8b8e),
    DEEPSLATE_COPPER_ORE(0x5d6658),
    DEEPSLATE_IRON_ORE(0x6b655f),
    DEEPSLATE_REDSTONE_ORE(0x6e4848),
    IRON_ORE(0x88807a),
    OBSIDIAN(0x15111f),
    CRYING_OBSIDIAN(0x2c0d52),
    MUSHROOM(0x957051),
    // ---- the Upper Caves' entrances (0.4): frozen Root Vaults, sinkholes, oasis hollows and the Frost Fern Grotto
    SNOW(0xf4fbfb),
    ICE(0x92b7f5),
    PACKED_ICE(0x8db4f0),
    BLUE_ICE(0x74a7fd),
    COBBLESTONE(0x7a7a7a),
    MOSSY_COBBLESTONE(0x6c7a5c),
    COARSE_DIRT(0x775538),
    SANDSTONE(0xd8cb9b),
    SMOOTH_SANDSTONE(0xdfd4a7),
    RED_SAND(0xbe6721),
    RED_SANDSTONE(0xb5621f),
    SMOOTH_RED_SANDSTONE(0xb5621f),
    TERRACOTTA(0x985e44),
    ORANGE_TERRACOTTA(0xa25426),
    // ---- 0.4.1: Root Vault ravines outside the tropics, and the cold caves' blue moss
    ANDESITE(0x888889),
    FROST_MOSS(0x5d8a96),
    // ---- 0.5: the ember crust, a mod block: the glowing seams that light the lifeless Galleries where lava cannot
    // reach. (0.5.1: polished basalt and polished blackstone are gone, 0.8.0: Create's layered scoria and scorchia too;
    // the two bottom layers are natural stone.) 0.22.9: basalt with a glowing crack, and SMOOTH_EMBER_CRUST below.
    EMBER_CRUST(0x5a4444),
    // ---- 0.14: the host rock round the caves near the surface is its rock land's stone: diorite under flower forests
    DIORITE(0xbcbcbc),
    // ---- 0.22.9: the ember crust's cracks in smooth basalt (last, so the others keep their ordinals)
    SMOOTH_EMBER_CRUST(0x4c3e42),
    // ---- 0.23.3: the veins are Esoterra: Core's real ores, each in the rock round it, when that mod is installed
    // (vanilla's ores when it is not): gold in quartz, copper as chalcopyrite, iron as hematite. Vanilla's gold, copper
    // and iron ores above are no longer placed and stay for their ordinals.
    LIMESTONE_GOLD_QUARTZ(0xc9b98a),
    DEEPSLATE_GOLD_QUARTZ(0x77705b),
    BLACKSTONE_GOLD_QUARTZ(0x4a3f3a),
    BASALT_GOLD_QUARTZ(0x6a6862),
    SMOOTH_BASALT_GOLD_QUARTZ(0x5f5d5a),
    SCORCHIA_GOLD_QUARTZ(0x4d4440),
    ASURINE_CHALCOPYRITE(0x5f7390),
    DEEPSLATE_CHALCOPYRITE(0x5d6658),
    HEMATITE(0x86625a),
    LIMESTONE_HEMATITE(0xa88f7c),
    CALCITE_HEMATITE(0xc9a89a),
    /** Esoterra: Core's diamonds in kimberlite (since 0.23.5), vanilla's deepslate diamond ore when it is missing. */
    KIMBERLITE_DIAMOND(0x51625f),
    // ---- 0.27.2: the Sapphire Geodes' lining, the mod's sapphire blocks, budding in patches
    SAPPHIRE(0x2440a0),
    BUDDING_SAPPHIRE(0x1f358e),
    // ---- 0.44.2: Esoterra: Core's copper in the lush caves' veridium
    VERIDIUM_CHALCOPYRITE(0x567a60),
    // ---- 0.46.3: the layers of the dry lands' painted rock (PaintedRock), with the sandstones and terracottas above
    WHITE_TERRACOTTA(0xd2b2a1),
    PINK_TERRACOTTA(0xa24e4f),
    MAGENTA_TERRACOTTA(0x96586d),
    LIGHT_BLUE_TERRACOTTA(0x716d8a),
    // ---- 0.47.0: the element caves' rocks and ores (registry.ERElements)
    CLEAVELANDITE(0xe1e4ea),
    GRAPHIC_GRANITE(0xdccdc2),
    LEPIDOLITE(0xa98ccd),
    POLLUCITE(0xdfe8f3),
    PITCHBLENDE(0x3a3b43),
    GUMMITE(0xe59a35),
    CHROMITITE(0x3b3c44),
    ANORTHOSITE(0xd6d5d1),
    PLATINUM_REEF(0x55575f),
    PENTLANDITE(0xb5a58c),
    COBALTITE_ORE(0x75706f),
    MOLTEN_PENTLANDITE(0xd08a4c),
    // ---- 0.49.3: the caves close under swamps and along rivers (WetCaves; registry.ERWetCaves)
    MUD(0x3c3a3d),
    PEAT(0x392b21),
    PALE_RIVER_MARBLE(0xb6bfc2),
    RIVER_MARBLE(0x909a9f),
    DARK_RIVER_MARBLE(0x6b767f);

    public final int color;

    Rock(int color) { this.color = color; }
}
