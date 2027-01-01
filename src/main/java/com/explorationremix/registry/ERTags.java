package com.explorationremix.registry;

import com.explorationremix.ExplorationRemix;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;

public final class ERTags {
    private ERTags() {}

    /** Every plant and crystal the caves grow, ours and vanilla's: what /depths census counts as growth. */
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

    /** 0.46.3: what lies on the Painted Caves' floors, which the sand along their pools takes the place of. */
    public static final TagKey<Block> PAINTED_GROUND = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "painted_ground"));

    /** Natural rock and soil that plants, crystals and springs may grow on or out of; and since 0.49.3 that water drips from. */
    public static final TagKey<Block> CAVE_ROCK = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "cave_rock"));

    /** 0.49.3: the rock and soil that the pools of the caves under swamps and along rivers are sunk into, and their shores take the place of. */
    public static final TagKey<Block> WET_CAVE_ROCK = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "wet_cave_rock"));

    /**
     * 0.34.6: the biomes whose gravel generation makes nether gravel ({@code world.nether.NetherGravel}): every Nether
     * biome ({@code #minecraft:is_nether}).
     */
    public static final TagKey<Biome> NETHER_GRAVEL_BIOMES = TagKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, "nether_gravel"));
}
