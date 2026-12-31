package com.explorationremix.mixin.compat;

import com.explorationremix.world.gen.FarGround;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import com.seibel.distanthorizons.api.objects.data.IDhApiFullDataSource;
import com.seibel.distanthorizons.core.wrapperInterfaces.block.IBlockStateWrapper;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IBiomeWrapper;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Distant Horizons 3.3 and 3.4 are told the ground of their first rough far land in the deep world, and the block on top
 * of each biome ({@link FarGround}, 0.49.6), where they look for the one with some forty looks at the noise a column and
 * make 16 chunks for the other. 3.5.0 finds both elsewhere ({@link DhRoughHeightMixin}). Optional: applied only when
 * Distant Horizons is installed (CompatMixinPlugin), each part skipped where the version has no such method, and without
 * it that land is only slower.
 */
@Pseudo
@Mixin(targets = {"com.seibel.distanthorizons.common.wrappers.worldGeneration.DhRoughSurfaceGenerator_forge",
        "com.seibel.distanthorizons.common.wrappers.worldGeneration.DhRoughSurfaceGenerator"}, remap = false)
public abstract class DhRoughTopsMixin {
    @Unique private IDhApiLevelWrapper er$level;
    /** The blocks on top of each biome met so far, on land and under the sea, or null once they could not be told. */
    @Unique private Map<Object, IBlockStateWrapper[]> er$tops;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false, require = 0)
    private void er$rememberTheLevel(@Coerce Object level, @Coerce Object chunks, CallbackInfo ci) {
        er$level = (IDhApiLevelWrapper) level;
        er$tops = new ConcurrentHashMap<>();
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "getSurfaceBlockState(Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IBiomeWrapper;II)Lcom/seibel/distanthorizons/core/wrapperInterfaces/block/IBlockStateWrapper;",
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$tellTheTop(IBiomeWrapper biome, int x, int z, CallbackInfoReturnable<IBlockStateWrapper> cir) {
        Map<Object, IBlockStateWrapper[]> met = er$tops;
        if (met == null) return;
        IBlockStateWrapper[] tops = met.get(biome);
        if (tops == null) {
            FarGround ground = er$groundOf(er$level);
            if (ground == null) return;
            FarGround.Tops told = ground.tops((Holder<Biome>) biome.getWrappedMcObject(), x, z);
            if (told == null) {
                er$tops = null;
                return;
            }
            met.put(biome, tops = new IBlockStateWrapper[]{er$wrapped(told.land()), er$wrapped(told.seaFloor())});
        }
        cir.setReturnValue(tops[0]);
    }

    /** It asks for a column's block without its height, and only here has both. */
    @ModifyVariable(method = "populateApiDataPoints(Lcom/seibel/distanthorizons/api/objects/data/IDhApiFullDataSource;Ljava/util/ArrayList;IIZLcom/seibel/distanthorizons/core/wrapperInterfaces/block/IBlockStateWrapper;Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IBiomeWrapper;III)V",
            at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private IBlockStateWrapper er$tellTheSeaFloor(IBlockStateWrapper block, IDhApiFullDataSource source, ArrayList<DhApiTerrainDataPoint> points, int waterHeight,
                                                  int surfaceHeight, boolean cold, IBlockStateWrapper same, IBiomeWrapper biome, int maxHeight, int x, int z) {
        Map<Object, IBlockStateWrapper[]> met = er$tops;
        IBlockStateWrapper[] tops = waterHeight == Integer.MIN_VALUE || met == null ? null : met.get(biome);
        return tops == null ? block : tops[1];
    }

    @Unique
    private IBlockStateWrapper er$wrapped(BlockState block) {
        return (IBlockStateWrapper) DhApi.Delayed.wrapperFactory.getBlockStateWrapper(new Object[]{block}, er$level);
    }

    @Inject(method = "findSurfaceHeight", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void er$tellTheGround(@Coerce Object world, @Coerce Object level, int x, int z, CallbackInfoReturnable<Integer> cir) {
        FarGround ground = er$groundOf((IDhApiLevelWrapper) level);
        if (ground != null) cir.setReturnValue(ground.above(x, z));
    }

    @Unique
    private static FarGround er$groundOf(IDhApiLevelWrapper level) {
        return level.getWrappedMcObject() instanceof ServerLevel l ? FarGround.of(l) : null;
    }

    /**
     * It evens out single low columns under the sea by the middle one of the up to eight heights round each. The list of
     * those is never emptied between one column and the next (up to 3.5.0): over a sea it sorted thousands of heights for
     * every column, a fifth of this land's time there, and took the middle from the wrong ones.
     */
    @Redirect(method = "smoothUnderwaterSpikes", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/LongArrayList;getLong(I)J", ordinal = 2),
            remap = false, require = 0)
    private static long er$itsOwnNeighbours(LongArrayList heights, int middle) {
        long height = heights.getLong(middle);
        heights.clear();
        return height;
    }
}
