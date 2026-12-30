package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * What lies round the player on the surface, for {@link LandSounds}: {@link #SPOTS} columns in a fixed pattern out to
 * {@link #REACH} blocks, thickest near the player, a few of them looked at again each tick. As the pattern is fixed, someone
 * standing still hears a steady sound, and as every column counts for a little, the sounds drift as they walk and never
 * jump. The same for the sky: {@link #WAYS} ways up from the player's head, two looked along each tick.
 */
final class LandSurvey {
    /** The columns looked at, how many a tick, and how far out the last lies. */
    static final int SPOTS = 150, A_TICK = 5;
    static final double REACH = 62;
    /** How far trees and grass are heard, and voices and the sea: a column this far off counts a third as much as a near one. */
    private static final double NEAR = 17, FAR = 38;
    /**
     * How far over or under the player a column's top may lie and count in full, and how fast it fades past that. Someone
     * under a tree is beside all of it, however tall.
     */
    private static final double LEVEL = 9, TREE = 45, SLOPE = 26;

    /** What stands on a column. */
    static final int KNOWN = 1, BROAD = 1 << 1, NEEDLES = 1 << 2, GRASS = 1 << 3, WATER = 1 << 4, SNOW = 1 << 5, LADEN = 1 << 6;
    /** What its land is, from the biome tags {@code esoterra_depths:sounds/<name>} (tools/surface_sounds.py). */
    static final int DRY = 1 << 8, JUNGLE = 1 << 9, FROGS = 1 << 10, OLD_WOODS = 1 << 11, DEEP_SWAMP = 1 << 12, SEA = 1 << 13, QUIET = 1 << 14;
    private static final Map<Integer, TagKey<Biome>> LANDS = Map.of(DRY, land("dry"), JUNGLE, land("jungle"), FROGS, land("frogs"),
            OLD_WOODS, land("old_woods"), DEEP_SWAMP, land("deep_swamp"), SEA, land("sea"), QUIET, land("quiet_nights"));
    private static final TagKey<Block> NEEDLE_LEAVES = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "needle_leaves"));

    private static TagKey<Biome> land(String name) {
        return TagKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, "sounds/" + name));
    }

    /** Where each column lies from the player, and what it counts for as something near and as something far. */
    private final double[] dx = new double[SPOTS], dz = new double[SPOTS];
    private final float[] near = new float[SPOTS], far = new float[SPOTS];
    /** What was last found there: flags, the column's top (its first air), and how warm its nights are for crickets. */
    private final int[] found = new int[SPOTS], top = new int[SPOTS];
    private final float[] warm = new float[SPOTS];
    /** The columns' own places, where they were looked at. */
    private final int[] atX = new int[SPOTS], atZ = new int[SPOTS];
    private int next;
    private boolean fresh = true;
    /** The lands met so far, by biome: their flags, and their warmth beside them. */
    private final Map<Biome, int[]> lands = new IdentityHashMap<>();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    LandSurvey() {
        for (int i = 0; i < SPOTS; i++) {
            // a sunflower's turn from each to the next, closer together toward the middle
            double r = REACH * Math.pow((i + 0.5) / SPOTS, 0.8), a = i * 2.399963;
            dx[i] = r * Math.cos(a);
            dz[i] = r * Math.sin(a);
            // a column stands for the ground round it, and that is wider farther out
            double ground = Math.pow((i + 0.5) / SPOTS, 0.6);
            near[i] = (float) (ground * Math.exp(-(r / NEAR) * (r / NEAR)));
            far[i] = (float) (ground * Math.exp(-(r / FAR) * (r / FAR)));
        }
    }

    /** Forgets everything found: another world, or the tags have changed. */
    void clear() {
        Arrays.fill(found, 0);
        lands.clear();
        fresh = true;
    }

    /** Looks at the next few columns round a spot; at all of them at once when none has been yet (a world just joined). */
    void look(ClientLevel level, double x, double z) {
        int many = fresh ? SPOTS : A_TICK;
        fresh = false;
        for (int k = many; k > 0; k--) {
            look(level, next, Mth.floor(x + dx[next]), Mth.floor(z + dz[next]));
            // a step with no divisor in common with the number of them, so that each tick's few lie on all sides
            next = (next + 41) % SPOTS;
        }
    }

    private void look(ClientLevel level, int i, int x, int z) {
        atX[i] = x;
        atZ[i] = z;
        LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        if (chunk == null) {
            found[i] = 0;
            return;
        }
        int[] land = land(level, x, z);
        int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
        BlockState at = chunk.getBlockState(pos.set(x, y, z));
        BlockState over = chunk.getBlockState(pos.set(x, y + 1, z));
        found[i] = KNOWN | land[0] | cover(at, over);
        top[i] = y + 1;
        warm[i] = land[1] / 1000F;
    }

    /** What a column is, from its top block that stops a step or holds water, and the one on it (a plant, snow, air). */
    static int cover(BlockState at, BlockState over) {
        int snow = over.getBlock() instanceof SnowLayerBlock || at.is(BlockTags.SNOW) ? SNOW : 0;
        if (at.is(BlockTags.LEAVES) || at.getBlock() instanceof LeavesBlock || at.getBlock() instanceof BambooStalkBlock)
            return (at.is(NEEDLE_LEAVES) ? NEEDLES : BROAD) | (snow != 0 ? SNOW | LADEN : 0);
        if (at.getFluidState().is(FluidTags.WATER)) return WATER;
        boolean green = over.getBlock() instanceof BushBlock || at.is(BlockTags.DIRT) || at.getSoundType() == SoundType.GRASS;
        return snow | (green && snow == 0 ? GRASS : 0);
    }

    /** A column's land: its flags, and in thousandths how warm its nights are. */
    private int[] land(ClientLevel level, int x, int z) {
        // the land's biome is the column's at the top of the world, over every cave's (as UpperCaveSounds.coldLand)
        Holder<Biome> biome = level.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(level.getMaxBuildHeight() - 1), QuartPos.fromBlock(z));
        int[] known = lands.get(biome.value());
        if (known == null) {
            int flags = 0;
            for (Map.Entry<Integer, TagKey<Biome>> e : LANDS.entrySet()) if (biome.is(e.getValue())) flags |= e.getKey();
            known = new int[] {flags, Math.round(1000 * LandMix.warmth(biome.value().getBaseTemperature()))};
            lands.put(biome.value(), known);
        }
        return known;
    }

    /** Adds up what is known of the land round someone whose eyes are at a height; false if hardly any of it is loaded. */
    boolean sum(double eyeY, int sea, LandMix.Around out) {
        out.clear();
        float nearAll = 0, farAll = 0, nearKnown = 0, ground = 0;
        for (int i = 0; i < SPOTS; i++) {
            nearAll += near[i];
            int f = found[i];
            if (f == 0) continue;
            nearKnown += near[i];
            double over = top[i] - eyeY, off = Math.max(0, over > 0 ? over - ((f & (BROAD | NEEDLES)) != 0 ? TREE : LEVEL) : -over - LEVEL) / SLOPE;
            float v = (float) Math.exp(-off * off), n = near[i] * v, w = far[i] * v;
            farAll += far[i];
            if ((f & BROAD) != 0) out.leaves += n;
            if ((f & NEEDLES) != 0) out.needles += n;
            if ((f & GRASS) != 0) out.grass += n;
            if ((f & SNOW) != 0) out.snow += n;
            if ((f & WATER) != 0) {
                out.water += n;
                if ((f & SEA) != 0) out.sea += w;
                else out.wet += w;
            } else {
                // voices come from the land, not out of the water
                if ((f & (DRY | QUIET)) == 0) out.crickets += w * warm[i];
            }
            if ((f & FROGS) != 0) out.frogs += w;
            if ((f & JUNGLE) != 0) out.jungle += w;
            if ((f & DRY) != 0) out.dry += n;
            if ((f & OLD_WOODS) != 0) out.oldWoods += n;
            if ((f & DEEP_SWAMP) != 0) out.deepSwamp += w;
            // how far the land lies below the player, the trees on it left out as well as can be told from above
            int bare = (f & (BROAD | NEEDLES)) != 0 ? top[i] - 9 : top[i];
            ground += near[i] * Mth.clamp((float) (eyeY - 1.6 - bare) / 16, -1, 1);
        }
        if (nearKnown < 0.4F * nearAll) return false;
        float n = 1 / nearKnown, w = 1 / Math.max(farAll, 1.0E-4F);
        out.leaves *= n;
        out.needles *= n;
        out.grass *= n;
        out.snow *= n;
        out.water *= n;
        out.dry *= n;
        out.oldWoods *= n;
        out.sea *= w;
        out.wet *= w;
        out.crickets *= w;
        out.frogs *= w;
        out.jungle *= w;
        out.deepSwamp *= w;
        out.exposed = ground * n;
        out.height = (float) (eyeY - sea);
        return true;
    }

    /**
     * A column of the pattern that has all of {@code flags} and none of {@code but}, {@code min} to {@code max} blocks from a
     * spot, looking from the column {@code from} on; -1 if there is none. {@link #x}, {@link #y} and {@link #z} say where it is.
     */
    int find(int flags, int but, double x, double z, double min, double max, int from) {
        for (int k = 0; k < SPOTS; k++) {
            int i = (from + k * 41) % SPOTS;
            if ((found[i] & (KNOWN | flags | but)) != (KNOWN | flags)) continue;
            double d = Math.hypot(atX[i] + 0.5 - x, atZ[i] + 0.5 - z);
            if (d >= min && d <= max) return i;
        }
        return -1;
    }

    int x(int i) { return atX[i]; }

    /** The first air over a column. */
    int y(int i) { return top[i]; }

    int z(int i) { return atZ[i]; }

    // ================================================================================================ the open sky

    /** The ways up from the player's head that are looked along, how many a tick, and how far. */
    static final int WAYS = 44, WAYS_A_TICK = 2;
    private static final double SIGHT = 30;
    private static final Vec3[] UP = new Vec3[WAYS];
    private final boolean[] open = new boolean[WAYS];
    private int nextWay, looked;

    static {
        for (int i = 0; i < WAYS; i++) {
            // spread evenly over the sky, from a tenth of the way up to straight overhead
            double y = 0.12 + 0.88 * (i + 0.5) / WAYS, r = Math.sqrt(1 - y * y), a = i * 2.399963;
            UP[i] = new Vec3(r * Math.cos(a) * SIGHT, y * SIGHT, r * Math.sin(a) * SIGHT);
        }
    }

    void clearSky() { looked = 0; }

    /** Looks along the next two ways; along all of them when none is known yet. */
    void lookUp(ClientLevel level, Vec3 eye) {
        for (int k = looked == 0 ? WAYS : WAYS_A_TICK; k > 0; k--) {
            open[nextWay] = open(level, eye, UP[nextWay]);
            nextWay = (nextWay + 17) % WAYS;
            if (looked < WAYS) looked++;
        }
    }

    /**
     * How far out of doors the player is, 0 to 1: the share of the ways up that come out under the sky. A wood's leaves let
     * sound through; a wall, a roof and glass do not. A quarter of the sky is enough to hear all of it, as much as is seen
     * between the trunks and boughs of the densest wood.
     */
    float outside() {
        int n = 0;
        for (boolean o : open) if (o) n++;
        return LandMix.smooth(n / (0.25F * WAYS));
    }

    /** Whether a way up from the eyes comes out over everything, or runs on under trees in the daylight. */
    private static boolean open(ClientLevel level, Vec3 eye, Vec3 way) {
        Vec3 to = eye.add(way);
        BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
        Boolean met = BlockGetter.traverseBlocks(eye, to, level, (l, p) -> {
            // nothing but air from here on up
            if (p.getY() >= l.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ())) return true;
            BlockState s = l.getBlockState(p);
            if (s.isAir() || s.is(BlockTags.LEAVES)) return null;
            VoxelShape shape = s.getCollisionShape(l, p);
            return shape.isEmpty() || shape.clip(eye, to, p) == null ? null : false;
        }, l -> null);
        return met != null ? met : level.getBrightness(LightLayer.SKY, below.set(to.x, to.y, to.z)) >= 4;
    }
}
