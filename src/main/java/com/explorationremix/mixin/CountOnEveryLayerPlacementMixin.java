package com.explorationremix.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.placement.CountOnEveryLayerPlacement;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 0.45.7: features that go on every floor of a column (Immersive Weathering's moss, frost and icicles) look for those
 * floors block by block from the ground to the bottom of the world, once for each floor there is and again to find that
 * there are no more: thousands of rows a try in a deep world. The same search, passing over the sections that hold only
 * rock or only open space.
 */
@Mixin(CountOnEveryLayerPlacement.class)
public abstract class CountOnEveryLayerPlacementMixin {
    @Shadow
    private static boolean isEmpty(BlockState state) { throw new AssertionError(); }

    @Inject(method = "findOnGroundYPosition", at = @At("HEAD"), cancellable = true)
    private static void er$bySections(PlacementContext ctx, int x, int top, int z, int floor, CallbackInfoReturnable<Integer> cir) {
        ChunkAccess chunk = ctx.getLevel().getChunk(x >> 4, z >> 4);
        LevelChunkSection[] sections = chunk.getSections();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top, z);
        boolean above = isEmpty(chunk.getBlockState(pos));
        for (int y = top - 1, bottom = ctx.getMinBuildHeight(), passed = 0; y >= bottom; y--) {
            BlockState state = chunk.getBlockState(pos.setY(y));
            boolean empty = isEmpty(state);
            if (above && !empty && !state.is(Blocks.BEDROCK) && passed++ == floor) {
                cir.setReturnValue(y + 1);
                return;
            }
            above = empty;
            int section = chunk.getSectionIndex(y);
            if ((y == top - 1 || (y & 15) == 15) && section >= 0 && section < sections.length && er$all(sections[section], empty)) y &= ~15;
        }
        cir.setReturnValue(Integer.MAX_VALUE);
    }

    /** Whether the section holds nothing but open space, or nothing but rock. */
    @Unique
    private static boolean er$all(LevelChunkSection section, boolean empty) {
        return !section.maybeHas(state -> isEmpty(state) != empty);
    }
}
