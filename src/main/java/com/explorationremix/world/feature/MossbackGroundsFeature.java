package com.explorationremix.world.feature;

import com.explorationremix.creature.MossbackDen;
import com.explorationremix.creature.MossbackEntity;
import com.explorationremix.creature.MossbackGrounds;
import com.explorationremix.creature.climb.CaveRoute;
import com.explorationremix.creature.climb.ClimbNodeEvaluator;
import com.explorationremix.registry.EREntities;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Plans;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The Mossbacks of the hunting grounds, set down as the caves are made (0.38.4, Taran: "scatter some more mossbacks
 * throughout the upper caves?", then "make them more concentrated lower down and have almost none in the rootvaults"):
 * each of a den gate's grounds ({@link MossbackGrounds}) gets its roamer as the chunk holding the ground's middle is
 * made, on the floor nearest the ground's height (up or down, as far as the band it may live in reaches) in that chunk
 * or the eight round it (much of the rock between the old floor and the Root Vaults is solid for a chunk or two), so the
 * Upper Caves have their Mossbacks spread through them before anyone comes, as the animals a world starts with are.
 * Never in the Root Vaults or the dripstone caves (the Upper Caves' refuge), never under the old floor, and never
 * within {@link MossbackGrounds#UNDER_GROUND} - 2 of the ground over it. A roamer set down away from its ground's
 * height works its way back to it as it hunts (MossbackEntity's ground legs lean toward it).
 *
 * <p>The den's chunk may not be made yet, so the roamer does not know its den: it takes the den's first planned spot on
 * the gate's landing ({@link DenLair}) for it, and the family's kind from the cold over that spot, as the den's nest
 * is dressed, until it checks in and learns where its den is ({@link MossbackDen}). A ground whose chunk has no floor
 * near its height is left without a roamer; its den finds that out and brings one out for it.
 *
 * <p>Runs in every chunk after the den lairs (band 1 is the Deep Blue Rift under every column, which carries it
 * everywhere), on the rock and plants the chunk ends up with.
 */
public final class MossbackGroundsFeature extends Feature<NoneFeatureConfiguration> {
    /**
     * For /depths mossback grounds: grounds whose chunk was made since the game started, the roamers set down, and why
     * the rest were not: no floor in the chunk in the band, floors only in the Root Vaults or dripstone caves, or no room
     * for the Mossback on the floor found.
     */
    public static final AtomicLong GROUNDS = new AtomicLong(), PLACED = new AtomicLong(), NO_FLOOR = new AtomicLong(),
            SHUNNED_ONLY = new AtomicLong(), NO_ROOM = new AtomicLong(), NANOS = new AtomicLong();
    private static final long SALT = 0x4D6F7373426F726EL;

    public MossbackGroundsFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        Terrain t = DeepWorld.terrain();
        SurfaceOracle above = DeepWorld.oracle();
        if (t == null || above == null || !DeepWorld.installed()) return false;
        WorldGenLevel level = ctx.level();
        if (level.getLevel().dimension() != Level.OVERWORLD) return false;
        ChunkPos cp = new ChunkPos(ctx.origin());
        MossbackGrounds grounds = MossbackGrounds.of(t);
        boolean any = false;
        for (MossbackGrounds.Ground g : grounds.bornIn(cp.x, cp.z)) {
            long t0 = System.nanoTime();
            GROUNDS.incrementAndGet();
            if (setDown(level, t, grounds, above, g, cp)) {
                PLACED.incrementAndGet();
                any = true;
            }
            NANOS.addAndGet(System.nanoTime() - t0);
        }
        return any;
    }

    private static boolean setDown(WorldGenLevel level, Terrain t, MossbackGrounds grounds, SurfaceOracle above, MossbackGrounds.Ground g, ChunkPos cp) {
        int height = grounds.height(g, above);
        int bottom = t.shape.packFloor + 1;
        int top = above.at(g.x(), g.z()).y() - MossbackGrounds.UNDER_GROUND + 2;
        boolean[] shunnedSeen = new boolean[1];
        BlockPos spot = floorNear(level, above, cp, g, height, bottom, top, shunnedSeen);
        if (spot == null) {
            (shunnedSeen[0] ? SHUNNED_ONLY : NO_FLOOR).incrementAndGet();
            return false;
        }
        // Distant Horizons makes its far land's chunks in regions that can lack some of the eight round the chunk; a
        // floor found in one of those is left (0.39.3: asking it for the difficulty there threw, and the throw lost the
        // whole chunk's features from the far land; Distant Horizons keeps no creatures anyway)
        if (!level.hasChunk(spot.getX() >> 4, spot.getZ() >> 4) || !level.hasChunk((spot.getX() + 1) >> 4, (spot.getZ() + 1) >> 4))
            return false;
        MossbackEntity m = EREntities.MOSSBACK.get().create(level.getLevel());
        if (m == null) return false;
        RandomSource r = RandomSource.create(Hashing.mix(t.seed, SALT, g.x(), g.z()));
        m.moveTo(spot.getX() + 1.0, spot.getY() + 0.1, spot.getZ() + 1.0, r.nextFloat() * 360.0F, 0.0F);
        if (!level.noCollision(m)) {
            NO_ROOM.incrementAndGet();
            return false;
        }
        // its den as planned: the den's first spot on the gate's landing, which the den takes unless it is blocked
        Plans.Gate gate = g.gate();
        DenLair lair = DenLair.of(t.seed, gate, t.plans.ramp(gate));
        int[] first = lair.spots.isEmpty() ? null : lair.spots.get(0);
        BlockPos den = first != null ? new BlockPos(first[0], lair.floorY, first[1])
                : BlockPos.containing(gate.ux - 1.0, gate.uFloor, gate.uz - 1.0);
        m.settleInGround(den, g.id(), new BlockPos(g.x(), height, g.z()), g.gateKey());
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.CHUNK_GENERATION, null, null);
        // one family, one kind: its den's, by the cold over the den's spot as the den's nest is dressed (DenLairFeature)
        m.setVariant(MossbackDen.coldAbove(den.getX(), den.getZ()) ? MossbackEntity.FROST : MossbackEntity.MOSS);
        level.addFreshEntityWithPassengers(m);
        return true;
    }

    /**
     * A floor for ground {@code g}'s Mossback: the low corner of an open 2 x 1 x 2 box on rock (as it stands) in the
     * chunk being made or the eight round it (their rock is carved by now, their plants not yet grown), nearest the
     * ground's height up or down (lower first, then higher, a block at a time, as far as {@code bottom} and {@code top}
     * let it) and at that height nearest the ground's middle across; never within {@link MossbackGrounds#UNDER_GROUND}
     * - 2 of the ground over its own column, nor in the Root Vaults or the dripstone caves, nor in a pocket of a cave too
     * small to live in (fewer than {@link MossbackGrounds#ROOMY} places to be in reach of it, with no way on out of those
     * chunks: one was set down sealed in one in the rig, 0.38.4). Null where there is none; {@code shunnedSeen[0]} then
     * says whether there were floors, but only in those. Solid rock is passed over at the first block it reads, so going
     * through the whole band costs little more than a block read a column and height.
     */
    @Nullable
    static BlockPos floorNear(WorldGenLevel level, SurfaceOracle above, ChunkPos cp, MossbackGrounds.Ground g, int height, int bottom, int top,
                              boolean[] shunnedSeen) {
        int x0 = cp.getMinBlockX() - 16, z0 = cp.getMinBlockZ() - 16;
        List<int[]> columns = new ArrayList<>(576);       // x, z, and the highest floor its own ground lets it have
        for (int x = x0; x <= x0 + 46; x += 2)
            for (int z = z0; z <= z0 + 46; z += 2) columns.add(new int[]{x, z, Integer.MIN_VALUE});
        columns.sort(Comparator.comparingInt(c -> (c[0] + 1 - g.x()) * (c[0] + 1 - g.x()) + (c[1] + 1 - g.z()) * (c[1] + 1 - g.z())));
        int reach = 2 * Math.max(height - bottom, top - height) + 1;
        LongOpenHashSet pockets = new LongOpenHashSet();       // the places of pockets too small to live in
        for (int k = 0; k <= reach; k++) {
            int y = height + ((k & 1) == 1 ? -(k + 1) / 2 : k / 2);
            if (y < bottom || y > top) continue;
            for (int[] c : columns) {
                if (ClimbNodeEvaluator.classify(level, c[0], y, c[1], 2, 1, 2) != ClimbNodeEvaluator.FLOOR) continue;
                if (c[2] == Integer.MIN_VALUE) c[2] = above.at(c[0] + 1, c[1] + 1).y() - MossbackGrounds.UNDER_GROUND + 2;
                if (y > c[2]) continue;
                BlockPos p = new BlockPos(c[0], y, c[1]);
                if (pockets.contains(p.asLong())) continue;
                if (shunned(level.getBiome(p))) { shunnedSeen[0] = true; continue; }
                if (!roomy(level, p, x0, z0, pockets)) continue;
                return p;
            }
        }
        return null;
    }

    /**
     * Whether the cave at {@code p} is more than a pocket: {@link MossbackGrounds#ROOMY} places a Mossback can get to
     * from it as it climbs and falls, or a way on out of the chunks from (x0, z0) on, 48 blocks each way (the chunk being
     * made and the eight round it). A pocket's places go into {@code pockets}, so no other floor in it is tried.
     */
    static boolean roomy(WorldGenLevel level, BlockPos p, int x0, int z0, LongOpenHashSet pockets) {
        CaveRoute.Goal nowhere = new CaveRoute.Goal() {
            @Override public boolean reached(int x, int y, int z) { return false; }
            @Override public double estimate(int x, int y, int z) { return 0.0; }
        };
        CaveRoute r = new CaveRoute(ClimbNodeEvaluator.routeCells(level, x0, z0, x0 + 47, z0 + 47), p.getX(), p.getY(), p.getZ(), nowhere,
                x0, Math.max(level.getMinBuildHeight(), p.getY() - 48), z0, x0 + 46, Math.min(level.getMaxBuildHeight() - 2, p.getY() + 48), z0 + 46,
                MossbackGrounds.ROOMY);
        CaveRoute.Status s = r.step(MossbackGrounds.ROOMY + 1);
        if (s == CaveRoute.Status.RUNNING || r.ranOut() || r.sawUnloaded() || r.sawEdge()) return true;
        for (long k : r.seenBoxes()) pockets.add(k);
        return false;
    }

    /** The Root Vaults and the dripstone caves: no Mossback lives there. */
    static boolean shunned(Holder<Biome> b) {
        return b.is(MossbackEntity.ROOTVAULTS) || b.is(MossbackEntity.FROZEN_ROOTVAULTS) || b.is(Biomes.DRIPSTONE_CAVES);
    }
}
