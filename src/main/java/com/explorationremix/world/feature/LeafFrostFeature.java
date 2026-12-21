package com.explorationremix.world.feature;

import com.explorationremix.block.HoarfrostBlock;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.terrain.GardensNoise;
import com.explorationremix.world.terrain.Hashing;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Hoarfrost over the leaves of the snowy biomes' trees (0.38.8, Taran: "Have hoarfrost on the surface only generate on
 * leaves and let it be in the same block as snow"; from 0.4.1 it lay in patches over the surface rock instead). Once a
 * chunk, after its trees and its snow: the open sides and undersides of the leaves in the frosty stands, never their
 * tops, where the snow lies. A smooth noise over the land picks the stands ({@link Stands}): inside one every face
 * is frosted, and towards its rim fewer, so stands fade out over a tree or two instead of stopping at a line. Frost grows
 * into the snow already lying beside the leaves and keeps it (HoarfrostBlock).
 *
 * <p>Each chunk frosts its own columns and, {@link #MARGIN} blocks out, those of the chunks round it that are already
 * decorated, so a tree reaching over a chunk's edge is frosted all over whichever chunk is made first: whether a face is
 * frosted hangs only on its place (the noise at its column, a hash of its block and face), the same from either chunk.
 * A chunk not yet decorated is left alone, its trees and snow still to come: it frosts them, and the edges of the trees
 * reaching into it from here, when its own turn comes.
 */
public final class LeafFrostFeature extends Feature<LeafFrostFeature.Config> {
    /**
     * biomes: the surface biomes it frosts (by the biome over a column's canopy); on: the leaves; scale: the stands'
     * noise scale (blocks); threshold: the noise value a stand starts at; rim: how far past it (in noise) every face is
     * frosted; faces: the share of faces frosted inside a stand. full_canopy also searches the
     * outer faces of the crown and the skirts that hang below the top of a trunk.
     */
    public record Config(HolderSet<Biome> biomes, HolderSet<Block> on, int scale, double threshold, double rim,
                         double faces, boolean fullCanopy)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                RegistryCodecs.homogeneousList(Registries.BIOME).fieldOf("biomes").forGetter(Config::biomes),
                RegistryCodecs.homogeneousList(Registries.BLOCK).fieldOf("on").forGetter(Config::on),
                Codec.intRange(4, 1024).optionalFieldOf("scale", 48).forGetter(Config::scale),
                Codec.doubleRange(-2, 2).optionalFieldOf("threshold", 0.0).forGetter(Config::threshold),
                Codec.doubleRange(0.001, 4).optionalFieldOf("rim", 0.1).forGetter(Config::rim),
                Codec.doubleRange(0, 1).optionalFieldOf("faces", 1.0).forGetter(Config::faces),
                Codec.BOOL.optionalFieldOf("full_canopy", false).forGetter(Config::fullCanopy)
        ).apply(i, Config::new));
    }

    /** How far into the chunks round it a chunk frosts: past the widest snowy tree's crown from a trunk at its edge. */
    static final int MARGIN = 6;
    /** The faces frost grows on: the leaves' sides and undersides. */
    private static final Direction[] FACES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP};

    public LeafFrostFeature(Codec<Config> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config c = ctx.config();
        WorldGenLevel level = ctx.level();
        ChunkPos cp = new ChunkPos(ctx.origin());
        long seed = level.getSeed();
        int[] p = Stands.perm(seed);
        boolean[] decorated = new boolean[9];
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            decorated[(i + 1) * 3 + j + 1] = i == 0 && j == 0 || level.getChunk(cp.x + i, cp.z + j).getStatus().isOrAfter(ChunkStatus.FEATURES);
        }
        Block frostBlock = ERBlocks.HOARFROST.get();
        BlockState bare = frostBlock.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(), side = new BlockPos.MutableBlockPos();
        int x0 = cp.getMinBlockX(), z0 = cp.getMinBlockZ();
        boolean any = false;
        for (int x = x0 - MARGIN; x < x0 + 16 + MARGIN; x++) {
            for (int z = z0 - MARGIN; z < z0 + 16 + MARGIN; z++) {
                if (!decorated[(Math.floorDiv(x - x0, 16) + 1) * 3 + Math.floorDiv(z - z0, 16) + 1]) continue;
                double f = Stands.frostiness(p, c.scale(), c.threshold(), c.rim(), x, z) * c.faces();
                if (f <= 0) continue;
                // from the ground (or the trunk's top) up to the block over the canopy
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                // In a fully frosted wood even the bare column next to the last leaf can hold
                // frost. Search to the neighbouring crown, including the underside of its skirt.
                if (c.fullCanopy()) {
                    for (Direction d : Direction.Plane.HORIZONTAL)
                        top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x + d.getStepX(), z + d.getStepZ()));
                    ground = Math.max(level.getMinBuildHeight(), ground - 12);
                }
                if (top <= ground || !c.biomes().contains(level.getBiome(pos.set(x, top, z)))) continue;
                for (int y = ground; y <= top; y++) {
                    pos.set(x, y, z);
                    BlockState here = level.getBlockState(pos);
                    int snow = 0;
                    BlockState state;
                    if (here.is(frostBlock)) state = here;
                    else if (here.isAir()) state = bare;
                    else if (here.is(Blocks.SNOW) && (snow = HoarfrostBlock.snowIn(here)) > 0) state = bare;
                    else continue;
                    boolean grew = false;
                    for (Direction d : FACES) {
                        if (MultifaceBlock.hasFace(state, d)) continue;
                        BlockState leaves = level.getBlockState(side.setWithOffset(pos, d));
                        if (!leaves.is(c.on()) || !MultifaceBlock.canAttachTo(level, d, side, leaves)) continue;
                        if (!Stands.frosted(seed, x, y, z, d.ordinal(), f)) continue;
                        state = state.setValue(MultifaceBlock.getFaceProperty(d), true);
                        grew = true;
                    }
                    if (!grew) continue;
                    level.setBlock(pos, snow > 0 ? HoarfrostBlock.withSnow(state, snow) : state, 2);
                    any = true;
                }
            }
        }
        return any;
    }

    /** Where the frosty stands lie and which faces in them are frosted: a function of the place alone. */
    static final class Stands {
        private Stands() {}

        private static final long SALT = 0x4F2A_11C3L;
        private record Perm(long seed, int[] p) {}
        private static volatile Perm perm;

        /**
         * How frosty the stand at a column is: 0 out of the stands, rising to 1 (every face) over the rim's width of
         * noise past the threshold.
         */
        static double frostiness(int[] p, int scale, double threshold, double rim, int x, int z) {
            double n = GardensNoise.fbm2(p, x / (double) scale, z / (double) scale, 2);
            return GardensNoise.clip((n - threshold) / rim, 0, 1);
        }

        /** Whether the face {@code face} (a Direction's ordinal) of the block at x, y, z is frosted at frostiness f. */
        static boolean frosted(long seed, int x, int y, int z, int face, double f) {
            return Hashing.unit(Hashing.mix(seed ^ SALT, x, y * 8L + face, z)) < f;
        }

        /** The stands' noise for a world seed, made once for it. */
        static int[] perm(long seed) {
            Perm q = perm;
            if (q == null || q.seed() != seed) perm = q = new Perm(seed, GardensNoise.perm(Hashing.mix(seed, SALT, 0, 0)));
            return q.p();
        }
    }
}
