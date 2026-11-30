package com.explorationremix.world.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BuddingAmethystBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.material.Fluids;

/**
 * Crystals on a chunk's budding blocks, as a grown amethyst geode has them (0.27.6, Taran: "Can you keep the fireflies
 * out of sapphire geodes and have them generate with more crystals?"): each block of the {@code on} kind in the chunk
 * (budding sapphire, in patches in the Sapphire Geodes' lining) carries one of {@code state}'s crystals on each of its
 * open faces (air, or still water, where the crystal is waterlogged), by a roll of {@code chance} for each face, turned
 * to point away from it as the budding block grows them itself ({@link com.explorationremix.block.BuddingSapphireBlock}).
 * So the crystals stand in beds where the lining buds, and the plain lining between keeps the clusters the geodes'
 * other features put there.
 *
 * <p>Placed once a chunk (no placement: its origin is the chunk's corner), it reads only the sections of the chunk that
 * hold such a block; a crystal on a face at the chunk's edge goes into the neighbour, as a tree's leaves do.
 */
public final class BuddingCrystalsFeature extends Feature<BuddingCrystalsFeature.Config> {
    public record Config(BlockStateProvider state, HolderSet<Block> on, float chance) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockStateProvider.CODEC.fieldOf("state").forGetter(Config::state),
                RegistryCodecs.homogeneousList(Registries.BLOCK).fieldOf("on").forGetter(Config::on),
                Codec.floatRange(0.0F, 1.0F).optionalFieldOf("chance", 1.0F).forGetter(Config::chance)
        ).apply(i, Config::new));
    }

    public BuddingCrystalsFeature(Codec<Config> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config c = ctx.config();
        WorldGenLevel level = ctx.level();
        RandomSource random = ctx.random();
        ChunkPos cp = new ChunkPos(ctx.origin());
        ChunkAccess chunk = level.getChunk(cp.x, cp.z);
        LevelChunkSection[] sections = chunk.getSections();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(), at = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(c.on()))) continue;
            int y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        if (!section.getBlockState(x, y, z).is(c.on())) continue;
                        pos.set(cp.getMinBlockX() + x, y0 + y, cp.getMinBlockZ() + z);
                        for (Direction d : Direction.values()) {
                            at.setWithOffset(pos, d);
                            BlockState there = level.getBlockState(at);
                            if (!BuddingAmethystBlock.canClusterGrowAtState(there) || random.nextFloat() >= c.chance()) continue;
                            BlockState crystal = c.state().getState(random, at);
                            if (crystal.hasProperty(BlockStateProperties.FACING)) crystal = crystal.setValue(BlockStateProperties.FACING, d);
                            if (crystal.hasProperty(BlockStateProperties.WATERLOGGED))
                                crystal = crystal.setValue(BlockStateProperties.WATERLOGGED, there.getFluidState().getType() == Fluids.WATER);
                            if (!crystal.canSurvive(level, at)) continue;
                            level.setBlock(at, crystal, 2);
                            any = true;
                        }
                    }
        }
        return any;
    }
}
