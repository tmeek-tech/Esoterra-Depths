package com.explorationremix.world.feature;

import com.explorationremix.creature.BatColony;
import com.explorationremix.creature.BatHomes;
import com.explorationremix.creature.bat.BatRules;
import com.explorationremix.registry.EREntities;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Plans;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import javax.annotation.Nullable;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntBinaryOperator;

/**
 * The Cave Bats' colonies, set down as each chunk of the Upper Caves is made (0.25.3), by the rules of
 * {@link BatHomes}: a colony of 20 to 40 hanging at home from the chunk's highest cave ceiling, where the chunk's roll
 * says it is a home. They are there before anyone comes, and stay.
 *
 * <p>Runs last in every overworld chunk (a biome modifier adds it everywhere, as the pack's own cave biomes are
 * many), once the chunk's caves, plants and ways are in, so a ceiling it hangs a colony from is the one a player finds.
 */
public final class CaveBatsFeature extends Feature<NoneFeatureConfiguration> {
    /** For /depths bats homes: chunks looked at since the game started, those with a site, colonies set down, sites too near a den. */
    public static final AtomicLong CHUNKS = new AtomicLong(), SITES = new AtomicLong(), PLACED = new AtomicLong(), NEAR_DEN = new AtomicLong();

    public CaveBatsFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed()) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos cp = new ChunkPos(ctx.origin());
        CHUNKS.incrementAndGet();
        RandomSource r = RandomSource.create(BatHomes.chunkSeed(t.seed, cp.x, cp.z));
        // the chunk's roll first: most chunks are no home whatever their caves, and are not looked through at all
        double roll = r.nextDouble();
        long own = r.nextLong();
        if (roll >= BatHomes.maxChance()) return false;
        int minX = cp.getMinBlockX(), minZ = cp.getMinBlockZ();
        int span = 16 - 2 * BatHomes.EDGE;
        int bottom = t.shape.packFloor + BatHomes.FLOOR_CLEAR;
        IntBinaryOperator surface = (x, z) -> level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
        Site best = null;
        for (int i = 0; i < BatHomes.TRIES; i++) {
            int x = minX + BatHomes.EDGE + r.nextInt(span), z = minZ + BatHomes.EDGE + r.nextInt(span);
            Site s = site(level, x, z, surface.applyAsInt(x, z) - BatHomes.COVER, bottom, surface);
            if (s != null && (best == null || s.drop() > best.drop())) best = s;
        }
        if (best == null) return false;
        SITES.incrementAndGet();
        if (roll >= BatHomes.chance(best.drop())) return false;
        if (nearDen(t, best.anchor())) { NEAR_DEN.incrementAndGet(); return false; }
        RandomSource mine = RandomSource.create(own);
        BatColony c = EREntities.BAT_COLONY.get().create(level.getLevel());
        if (c == null) return false;
        c.setDownAtGeneration(best.anchor(), BatRules.colonySize(mine.nextDouble()), mine.nextInt());
        level.addFreshEntity(c);
        PLACED.incrementAndGet();
        return true;
    }

    /** A place a colony can live: the open block under its ceiling, and how much open air lies under that. */
    public record Site(BlockPos anchor, int drop) {}

    /**
     * The tallest site in the column (x, z) from {@code top} down to {@code bottom}: an open block with a ceiling over
     * it ({@link BatColony#ceiling}), at least {@link BatHomes#DROP_MIN} blocks of open air under it and no lava at the
     * bottom ({@link BatColony#drop}), {@link BatHomes#PATCH_MIN} faces of ceiling round it, room under the roof (the
     * blocks round it and the two under it open), and the ground's surface ({@code surface}) at least
     * {@link BatHomes#COVER_ROUND} over it {@link BatHomes#ROUND} blocks off all round. Null when the column has none.
     */
    @Nullable
    public static Site site(BlockGetter level, int x, int z, int top, int bottom, IntBinaryOperator surface) {
        if (top < bottom) return null;
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos(x, top + 1, z);
        boolean above = !BatColony.open(level, q);
        Site best = null;
        for (int y = top; y >= bottom; y--) {
            q.setY(y);
            boolean open = BatColony.open(level, q);
            if (open && above && BatColony.ceiling(level, q)) {
                int drop = BatColony.drop(level, q, BatHomes.DROP_LOOK);
                if (drop >= BatHomes.DROP_MIN && (best == null || drop > best.drop())) {
                    BlockPos p = q.immutable();
                    if (roomy(level, p) && BatColony.ceilingPatch(level, p) >= BatHomes.PATCH_MIN && roofed(p, surface)) best = new Site(p, drop);
                }
                // nothing else to find down the drop: on under it
                if (drop > 1) y -= drop - 1;
                open = true;
            }
            above = !open;
        }
        return best;
    }

    /** Room under the roof: the blocks round the anchor at its height, and the 3 by 3 under it two deep, all open. */
    static boolean roomy(BlockGetter level, BlockPos p) {
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int dy = -2; dy <= 0; dy++)
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    q.set(p.getX() + dx, p.getY() + dy, p.getZ() + dz);
                    if (!BatColony.open(level, q)) return false;
                }
        return true;
    }

    /** The ground's surface {@link BatHomes#ROUND} blocks off every way is at least {@link BatHomes#COVER_ROUND} over p. */
    static boolean roofed(BlockPos p, IntBinaryOperator surface) {
        int want = p.getY() + BatHomes.COVER_ROUND, r = BatHomes.ROUND;
        return surface.applyAsInt(p.getX() + r, p.getZ()) >= want && surface.applyAsInt(p.getX() - r, p.getZ()) >= want
                && surface.applyAsInt(p.getX(), p.getZ() + r) >= want && surface.applyAsInt(p.getX(), p.getZ() - r) >= want;
    }

    /** Whether p lies within {@link BatHomes#DEN_CLEAR} of a Mossback den gate's upper landing. */
    public static boolean nearDen(Terrain t, BlockPos p) {
        Plans.Gate g = t.plans.nearestDenGate(p.getX() + 0.5, p.getZ() + 0.5);
        if (g == null) return false;
        double dx = g.ux - (p.getX() + 0.5), dy = g.uFloor - p.getY(), dz = g.uz - (p.getZ() + 0.5);
        return dx * dx + dy * dy + dz * dz < BatHomes.DEN_CLEAR * BatHomes.DEN_CLEAR;
    }
}
