package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.RoughPiece;
import com.explorationremix.world.gen.FarGround;
import com.explorationremix.world.gen.FarLand;
import com.explorationremix.world.gen.FarTrees;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiDistantGeneratorMode;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import com.seibel.distanthorizons.api.objects.data.IDhApiFullDataSource;
import com.seibel.distanthorizons.core.wrapperInterfaces.block.IBlockStateWrapper;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IBiomeWrapper;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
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
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Distant Horizons 3.3 and 3.4 are told the ground of their first rough far land in the deep world, and the block on top
 * of each biome ({@link FarGround}, 0.49.6), where they look for the one with some forty looks at the noise a column and
 * make 16 chunks for the other. Lands whose rock, scree or pavement is laid by their own features show it (0.50.0): made
 * without features, those chunks told green grass for a bare mountain. 3.5.0 finds both elsewhere ({@link DhRoughHeightMixin}). Optional: applied only when
 * Distant Horizons is installed (CompatMixinPlugin), each part skipped where the version has no such method, and without
 * it that land is only slower.
 */
@Pseudo
@Mixin(targets = {"com.seibel.distanthorizons.common.wrappers.worldGeneration.DhRoughSurfaceGenerator_forge",
        "com.seibel.distanthorizons.common.wrappers.worldGeneration.DhRoughSurfaceGenerator"}, remap = false)
public abstract class DhRoughTopsMixin {
    /** The piece each thread is at, told apart from the others by its heights. */
    @Unique private static final ThreadLocal<RoughPiece> er$PIECE = new ThreadLocal<>();
    /** The lands of its columns, the place over x first. */
    @Unique private static final ThreadLocal<Holder<Biome>[]> er$LANDS = new ThreadLocal<>();
    /** What stands on it, null where nothing is to. */
    @Unique private static final ThreadLocal<FarTrees.Trees> er$TREES = new ThreadLocal<>();

    @Unique private IDhApiLevelWrapper er$level;
    /** What lies on top of each biome met so far, or null once it could not be told. */
    @Unique private Map<Object, FarGround.Tops> er$tops;
    @Unique private Map<BlockState, IBlockStateWrapper> er$blocks;
    @Unique private FarTrees er$trees;
    /** Whether it lays its land where {@link #er$raiseTheTrees} puts trees on it: 3.5.0 lays it elsewhere, with trees of its own. */
    @Unique private boolean er$lays;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false, require = 0)
    private void er$rememberTheLevel(@Coerce Object level, @Coerce Object chunks, CallbackInfo ci) {
        er$level = (IDhApiLevelWrapper) level;
        er$tops = new ConcurrentHashMap<>();
        er$blocks = new ConcurrentHashMap<>();
        er$lays = Arrays.stream(getClass().getDeclaredMethods()).anyMatch(m -> m.getName().equals("populateApiDataPoints"));
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "getSurfaceBlockState(Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IBiomeWrapper;II)Lcom/seibel/distanthorizons/core/wrapperInterfaces/block/IBlockStateWrapper;",
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$tellTheTop(IBiomeWrapper biome, int x, int z, CallbackInfoReturnable<IBlockStateWrapper> cir) {
        Map<Object, FarGround.Tops> met = er$tops;
        if (met == null) return;
        FarGround.Tops tops = met.get(biome);
        if (tops == null) {
            FarGround ground = er$groundOf(er$level);
            if (ground == null) return;
            tops = ground.tops((Holder<Biome>) biome.getWrappedMcObject(), x, z);
            if (tops == null) {
                er$tops = null;
                return;
            }
            met.put(biome, tops);
        }
        cir.setReturnValue(er$wrapped(tops.land()));
    }

    /** A piece begins, and all its ground is told at once, and the lands on it and their trees. */
    @Inject(method = "generateSurface(IIIIBLcom/seibel/distanthorizons/api/objects/data/IDhApiFullDataSource;Lcom/seibel/distanthorizons/api/enums/worldGeneration/EDhApiDistantGeneratorMode;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"), remap = false, require = 0)
    private void er$aPieceBegins(int chunkX, int chunkZ, int posX, int posZ, byte detail, IDhApiFullDataSource source, EDhApiDistantGeneratorMode mode,
                                 Consumer<IDhApiFullDataSource> done, CallbackInfo ci) {
        FarGround ground = er$groundOf(er$level);
        RoughPiece piece = ground == null ? null : ground.piece(chunkX * 16, chunkZ * 16, 1 << detail, source.getWidthInDataColumns());
        FarTrees.Trees trees = piece == null || !er$lays || !FarLand.trees() ? null : er$growing().over(piece);
        er$PIECE.set(piece);
        er$TREES.set(trees);
        er$LANDS.set(trees != null ? trees.lands() : piece != null ? ground.lands(piece) : null);
    }

    @Unique
    private synchronized FarTrees er$growing() {
        if (er$trees == null) er$trees = FarTrees.of((ServerLevel) er$level.getWrappedMcObject());
        return er$trees;
    }

    /**
     * It looks for the height of one column in four, by one corner of it, evens out single low ones under the sea, and lays
     * the others on lines between them, but for the last ones each way, which are as high as the ones before: those showed as
     * steps along the edges of the wide pieces. Now each column stands as high as it will ({@link RoughPiece}, 0.50.2).
     */
    @Inject(method = "smoothUnderwaterSpikes", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void er$itsHeights(int width, LongArrayList heights, LongArrayList before, LongArrayList round, int sea, int most, CallbackInfo ci) {
        RoughPiece piece = er$PIECE.get();
        if (piece == null || piece.width() != width) return;
        long bottom = heights.getLong(0) - piece.ground()[0]; // told from the world's bottom up
        for (int j = 0; j < width; j++) for (int i = 0; i < width; i++) heights.set(i + width * j, piece.ground()[piece.corner(i, j)] + bottom);
        ci.cancel();
    }

    /** It lays snow on all dry ground of a cold land itself, but some of ours are swept bare by the wind. */
    @ModifyVariable(method = "populateApiDataPoints(Lcom/seibel/distanthorizons/api/objects/data/IDhApiFullDataSource;Ljava/util/ArrayList;IIZLcom/seibel/distanthorizons/core/wrapperInterfaces/block/IBlockStateWrapper;Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IBiomeWrapper;III)V",
            at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private boolean er$tellTheSnow(boolean cold, IDhApiFullDataSource source, ArrayList<DhApiTerrainDataPoint> points, int waterHeight, int surfaceHeight, boolean same,
                                   IBlockStateWrapper block, IBiomeWrapper biome, int maxHeight, int x, int z) {
        Map<Object, FarGround.Tops> met = er$tops;
        FarGround.Tops tops = !cold || waterHeight != Integer.MIN_VALUE || met == null ? null : met.get(biome);
        return cold && (tops == null || tops.snowed());
    }

    /** It asks for a column's block without its height, and only here has both. */
    @ModifyVariable(method = "populateApiDataPoints(Lcom/seibel/distanthorizons/api/objects/data/IDhApiFullDataSource;Ljava/util/ArrayList;IIZLcom/seibel/distanthorizons/core/wrapperInterfaces/block/IBlockStateWrapper;Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IBiomeWrapper;III)V",
            at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private IBlockStateWrapper er$tellTheColumn(IBlockStateWrapper block, IDhApiFullDataSource source, ArrayList<DhApiTerrainDataPoint> points, int waterHeight,
                                                int surfaceHeight, boolean cold, IBlockStateWrapper same, IBiomeWrapper biome, int maxHeight, int x, int z) {
        Map<Object, FarGround.Tops> met = er$tops;
        FarGround.Tops tops = met == null ? null : met.get(biome);
        if (tops == null) return block;
        if (waterHeight != Integer.MIN_VALUE) return er$wrapped(tops.seaFloor());
        RoughPiece piece = er$PIECE.get();
        if (tops.snowed() || tops.laid().isEmpty() || piece == null || !(er$level.getWrappedMcObject() instanceof ServerLevel level)) return block;
        return er$wrapped(tops.land(piece.column(level.getSeed(), piece.corner(x, z))));
    }

    /** Its trees stand on the ground, where it lays nothing but air: the wood up to the lowest leaves, and those as one slab. */
    @Inject(method = "populateApiDataPoints(Lcom/seibel/distanthorizons/api/objects/data/IDhApiFullDataSource;Ljava/util/ArrayList;IIZLcom/seibel/distanthorizons/core/wrapperInterfaces/block/IBlockStateWrapper;Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IBiomeWrapper;III)V",
            at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/api/objects/data/IDhApiFullDataSource;setApiDataPointColumn(IILcom/seibel/distanthorizons/api/enums/worldGeneration/EDhApiWorldGenerationStep;Ljava/util/List;)Ljava/util/List;"),
            remap = false, require = 0)
    private void er$raiseTheTrees(IDhApiFullDataSource source, ArrayList<DhApiTerrainDataPoint> points, int waterHeight, int surfaceHeight, boolean cold,
                                  IBlockStateWrapper block, IBiomeWrapper biome, int maxHeight, int x, int z, CallbackInfo ci) {
        FarTrees.Trees trees = er$TREES.get();
        if (trees == null || points.isEmpty()) return;
        int q = x + source.getWidthInDataColumns() * z;
        long leaves = trees.leaves()[q], wood = trees.wood()[q];
        if ((leaves | wood) == 0) return;
        DhApiTerrainDataPoint sky = points.remove(points.size() - 1);
        int low = surfaceHeight + Long.numberOfTrailingZeros(leaves), high = surfaceHeight + Long.SIZE - Long.numberOfLeadingZeros(leaves);
        int up = sky.bottomYBlockPos;
        if (wood != 0) {
            int top = surfaceHeight + Long.SIZE - Long.numberOfLeadingZeros(wood);
            up = er$slab(points, up, surfaceHeight + Long.numberOfTrailingZeros(wood), leaves == 0 ? top : Math.min(top, low), trees.log()[q], sky, leaves == 0 ? 15 : FarTrees.SHADE);
        }
        if (leaves != 0) {
            up = er$slab(points, up, low, high, trees.leaf()[q], sky, FarTrees.SHADE);
            if (cold && waterHeight == Integer.MIN_VALUE) up = er$slab(points, up, up, up + 1, Blocks.SNOW_BLOCK.defaultBlockState(), sky, 15);
        }
        points.add(DhApiTerrainDataPoint.create((byte) 0, 0, 15, up, Math.max(up + 1, sky.topYBlockPos), sky.blockStateWrapper, sky.biomeWrapper));
    }

    /** Lays one block from {@code low} up to {@code high} on a column that is laid up to {@code from}, with air under it; how high the column is laid then. */
    @Unique
    private int er$slab(ArrayList<DhApiTerrainDataPoint> points, int from, int low, int high, BlockState block, DhApiTerrainDataPoint air, int lightUnder) {
        if (high <= Math.max(from, low)) return from;
        if (low > from) points.add(DhApiTerrainDataPoint.create((byte) 0, 0, lightUnder, from, low, air.blockStateWrapper, air.biomeWrapper));
        points.add(DhApiTerrainDataPoint.create((byte) 0, 0, 15, Math.max(from, low), high, er$wrapped(block), air.biomeWrapper));
        return high;
    }

    @Unique
    private IBlockStateWrapper er$wrapped(BlockState block) {
        return er$blocks.computeIfAbsent(block, b -> (IBlockStateWrapper) DhApi.Delayed.wrapperFactory.getBlockStateWrapper(new Object[]{b}, er$level));
    }

    @Inject(method = "findSurfaceHeight", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void er$tellTheGround(@Coerce Object world, @Coerce Object level, int x, int z, CallbackInfoReturnable<Integer> cir) {
        FarGround ground = er$groundOf((IDhApiLevelWrapper) level);
        if (ground != null) cir.setReturnValue(ground.above(x, z));
    }

    /**
     * It asks the game for the land of every column, which looks for the ground there to tell, though here three columns in
     * four only stand on a line between their neighbours: told by the height they have ({@link FarGround#lands}, 0.50.1), at
     * the place that tells it.
     */
    @Inject(method = "getBiomeAtBlockPos(Lcom/seibel/distanthorizons/common/wrappers/worldGeneration/DhRoughSurfaceGenerator$GenParams_forge;Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IServerLevelWrapper;III)Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IBiomeWrapper;",
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void er$tellTheLand(@Coerce Object world, @Coerce Object level, int x, int above, int z, CallbackInfoReturnable<IBiomeWrapper> cir) {
        RoughPiece piece = er$PIECE.get();
        if (piece == null) return;
        Holder<Biome> land = er$LANDS.get()[(x - piece.x0()) / piece.step() + piece.width() * ((z - piece.z0()) / piece.step())];
        cir.setReturnValue((IBiomeWrapper) DhApi.Delayed.wrapperFactory.getBiomeWrapper(new Object[]{land}, (IDhApiLevelWrapper) level));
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
