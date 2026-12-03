package com.explorationremix.registry;

import com.explorationremix.ExplorationRemix;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;

public final class ERTags {
    private ERTags() {}

    /** Every plant and crystal the caves grow, ours and vanilla's: what /remix census counts as growth. */
    public static final TagKey<Block> PLANTS = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "plants"));

    /**
     * 0.9.0: the Basalt Galleries' natural stone kinds. A lava bomb's blast treats them as soft, and while the terrain
     * reset is on a quake or an eruption never turns one into an item (the reset regrows it where it was).
     */
    public static final TagKey<Block> GALLERIES_ROCK = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "galleries_rock"));

    /** 0.9.0: ceiling rock a big quake can shake loose, and the only rock a lava bomb's crater throws out. */
    public static final TagKey<Block> QUAKE_DEBRIS = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "quake_debris"));

    /**
     * Blocks the terrain reset puts back as rock (ores, gilded blackstone: {@code TerrainReset.RESET_AS_ROCK}, the same
     * tag). 0.9.0: a lava bomb's blast never breaks one, or it would come back as rock for good.
     */
    public static final TagKey<Block> RESET_AS_ROCK = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "reset_as_rock"));

    /**
     * 0.14.3: blocks only a structure places (an ancient city's bricks, wool, wood, glass and redstone), never the caves'
     * rock. No shelf vine hangs from, beside or onto one, so the deep dark's vines keep off the cities.
     */
    public static final TagKey<Block> BUILT = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "built"));

    /**
     * 0.33.3: the rock the Nether's quartz veins cut through: netherrack alone since 0.33.9 (Taran: "can you have them
     * only replace netherrack?"), so the basalt deltas' basalt and blackstone, nylium, soul sand and soul soil stay whole.
     */
    public static final TagKey<Block> NETHER_VEIN_HOST = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "nether_vein_host"));

    /**
     * 0.34.6: the biomes whose gravel generation makes nether gravel ({@code world.nether.NetherGravel}): every Nether
     * biome ({@code #minecraft:is_nether}).
     */
    public static final TagKey<Biome> NETHER_GRAVEL_BIOMES = TagKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, "nether_gravel"));
}
