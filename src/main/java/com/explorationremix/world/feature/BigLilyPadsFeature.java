package com.explorationremix.world.feature;

import com.explorationremix.block.BigLilyPadBlock;
import com.explorationremix.registry.ERBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * 0.39.2: big lily pads ({@link BigLilyPadBlock}) on still water near the placed spot, among the lily pads that are
 * there already (a big pad may float over them). From the spot, a few tries a few blocks round it at its height and
 * one up or down; at most two pads a run, each turned at random.
 */
public final class BigLilyPadsFeature extends Feature<NoneFeatureConfiguration> {
    private static final int TRIES = 10, SPREAD = 5, MOST = 2;

    public BigLilyPadsFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource random = ctx.random();
        BlockPos origin = ctx.origin();
        BigLilyPadBlock pad = (BigLilyPadBlock) ERBlocks.BIG_LILY_PAD.get();
        int placed = 0;
        for (int i = 0; i < TRIES && placed < MOST; i++) {
            BlockPos at = origin.offset(random.nextInt(2 * SPREAD + 1) - SPREAD, random.nextInt(3) - 1,
                    random.nextInt(2 * SPREAD + 1) - SPREAD);
            if (pad.fits(level, at, true)) {
                pad.place(level, at, Direction.from2DDataValue(random.nextInt(4)));
                placed++;
            }
        }
        return placed > 0;
    }
}
