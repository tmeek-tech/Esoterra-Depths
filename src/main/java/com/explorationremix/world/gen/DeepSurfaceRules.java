package com.explorationremix.world.gen;

import com.explorationremix.mixin.accessor.SurfaceContextAccessor;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.DeepBiome;
import com.explorationremix.world.terrain.Entrances;
import com.explorationremix.world.terrain.RootKind;
import com.explorationremix.world.terrain.UpperShapes;
import net.minecraft.world.level.block.Blocks;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.HostRock;
import com.explorationremix.world.terrain.LandCaves;
import com.explorationremix.world.terrain.PaintedRock;
import com.explorationremix.world.terrain.Palette;
import com.explorationremix.world.terrain.Perlin;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import com.explorationremix.world.terrain.Rock;
import com.explorationremix.world.terrain.Terrain;
import com.explorationremix.world.terrain.WetCaves;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.SurfaceRules;

import javax.annotation.Nullable;

/**
 * Surface rules for the deepened overworld. Before the pack's own: the deep layers' rock near open space (per biome, see
 * {@code Palette.shell}), deepslate where the pack's bedrock floor used to be, the set pieces' rock, the floors of the
 * caves near the surface (Root Vaults, frozen Root Vaults, sinkholes and oasis hollows, and the Foxfire Hollows, 0.51.3) and
 * the Frost Fern Grotto's ice and snow. After the pack's own, so its grass, sand, snow and surface stone always win: the soil layer and the host
 * rock the caves near the surface are carved into ({@link HostRule}).
 */
public final class DeepSurfaceRules {
    private DeepSurfaceRules() {}

    /** The pack's rules with the deep world's in front of them and the soil and host rock behind. */
    public static SurfaceRules.RuleSource build(SurfaceRules.RuleSource original) {
        return SurfaceRules.sequence(DeepRule.INSTANCE, original, HostRule.INSTANCE);
    }

    /**
     * The ground the caves near the surface are carved into (Taran, 2026-11-12), for rock the pack's rules leave as
     * plain stone:
     * <ul>
     *     <li>A soil layer 5 to 8 blocks deep, a little deeper than the pack's dirt, wherever the ground is grass, podzol or
     *     other soil (not under water). Under trees its bottom two blocks are rooted dirt, and the rooted dirt runs on
     *     down to the ceiling of a cave lying up to four blocks under it, so the Root Vaults just under the soil have
     *     roots for a roof; a cave cut into the soil has rooted dirt over it too.</li>
     *     <li>Below the soil and above the deepslate, the host rock's blobs ({@link HostRock}): limestone, veridium in the
     *     tropics, ochrum under deserts, or the stone the pack gives the biome over them. None in the Frost Fern Grotto,
     *     which keeps the pack's rock.</li>
     *     <li>Under the dry lands all of that rock in painted layers ({@link PaintedRock}, 0.46.3), the deserts' blobs of
     *     ochrum among them. ({@link DeepRule} paints the rows of the pack's deepslate, down to the contact.)</li>
     * </ul>
     */
    public enum HostRule implements SurfaceRules.RuleSource {
        INSTANCE;

        static final KeyDispatchDataCodec<HostRule> CODEC = KeyDispatchDataCodec.of(MapCodec.unit(INSTANCE));
        /** The soil's depth: about 6.5 blocks, wandering between these over 20 to 30 blocks. */
        static final int SOIL_MIN = 5, SOIL_MAX = 8;
        /** How far under the soil the rooted dirt runs down to a cave's ceiling. */
        static final int ROOT_MAT = 4;
        private static volatile Perlin soilN;
        private static volatile long soilSeed;

        @Override
        public KeyDispatchDataCodec<? extends SurfaceRules.RuleSource> codec() { return CODEC; }

        @Override
        public SurfaceRules.SurfaceRule apply(SurfaceRules.Context ctx) {
            SurfaceContextAccessor a = (SurfaceContextAccessor) (Object) ctx;
            Terrain t = DeepWorld.terrain();
            HostRock host = DeepWorld.host();
            PaintedRock paint = DeepWorld.painted();
            if (t == null || host == null && paint == null) return (x, y, z) -> null;
            int packFloor = t.shape.packFloor;
            Perlin n = soil(t.seed);
            SurfaceOracle oracle = DeepWorld.oracle();
            Holder<Biome> frost = DeepBiomes.frostGrotto();
            ChunkAccess chunk = a.er$chunk();
            if (chunk == null) return (x, y, z) -> y <= packFloor + 5 ? null : bare(host, paint, x, y, z);
            BlockState dirt = Blocks.DIRT.defaultBlockState(), rooted = Blocks.ROOTED_DIRT.defaultBlockState();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            // per column: its top block, whether that is soil, the soil's depth and whether trees root it
            int[] col = {Integer.MIN_VALUE, Integer.MIN_VALUE, 0, 0, 0};
            return (x, y, z) -> {
                if (y <= packFloor + 5) return null;
                if (host == null) return DeepMaterials.state(paint.at(x, y, z));
                if (col[0] != x || col[1] != z) {
                    col[0] = x;
                    col[1] = z;
                    int top = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
                    BlockState s = chunk.getBlockState(pos.set(x, top, z));
                    boolean soil = s.is(BlockTags.DIRT) && !s.is(Blocks.MUD) && !s.is(Blocks.MUDDY_MANGROVE_ROOTS);
                    col[2] = soil ? top : Integer.MIN_VALUE;
                    col[3] = (int) Math.round(Mth.clamp(6.5 + 2.0 * n.noise2(x / 24.0, z / 24.0), SOIL_MIN, SOIL_MAX));
                    col[4] = soil && oracle != null && oracle.at(x, z).trees().trees() ? 1 : 0;
                }
                if (col[2] != Integer.MIN_VALUE && a.er$waterHeight() == Integer.MIN_VALUE) {
                    int d = col[2] - y, depth = col[3];
                    boolean roots = col[4] != 0;
                    if (d >= 1 && d < depth) return roots && (d >= depth - 2 || a.er$stoneDepthBelow() <= 2) ? rooted : dirt;
                    if (roots && d >= depth && d + a.er$stoneDepthBelow() - 1 < depth + ROOT_MAT) return rooted;
                }
                if (y < HostRock.MIN_Y) return null;
                Rock r = host.at(x, y, z), layer = paint == null ? null : paint.at(x, y, z);
                if (layer != null) return DeepMaterials.state(r == Rock.OCHRUM ? paint.ochre(x, y, z) : layer);
                if (r == null) return null;
                if (frost != null && chunk.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z)) == frost) return null;
                return DeepMaterials.state(r);
            };
        }

        /**
         * The rock of a mountainside or a cliff for whoever asks without a chunk: Distant Horizons, for the top of its first
         * rough far land (3.5.0 on; 0.49.6). As under the soil below, without what needs the column's own blocks.
         */
        @Nullable
        private static BlockState bare(@Nullable HostRock host, @Nullable PaintedRock paint, int x, int y, int z) {
            Rock layer = paint == null || host != null && y < HostRock.MIN_Y ? null : paint.at(x, y, z);
            if (host == null || y < HostRock.MIN_Y) return DeepMaterials.state(layer);
            Rock r = host.at(x, y, z);
            return DeepMaterials.state(layer == null ? r : r == Rock.OCHRUM ? paint.ochre(x, y, z) : layer);
        }

        private static Perlin soil(long seed) {
            Perlin p = soilN;
            if (p == null || soilSeed != seed) {
                p = new Perlin(Hashing.mix(seed, 0x536F696CL, 0, 0));
                soilSeed = seed;
                soilN = p;
            }
            return p;
        }
    }

    public enum DeepRule implements SurfaceRules.RuleSource {
        INSTANCE;

        static final KeyDispatchDataCodec<DeepRule> CODEC = KeyDispatchDataCodec.of(MapCodec.unit(INSTANCE));

        @Override
        public KeyDispatchDataCodec<? extends SurfaceRules.RuleSource> codec() { return CODEC; }

        @Override
        public SurfaceRules.SurfaceRule apply(SurfaceRules.Context ctx) {
            SurfaceContextAccessor a = (SurfaceContextAccessor) (Object) ctx;
            Terrain t = DeepWorld.terrain();
            // Distant Horizons (3.5.0 on) asks for the top block of its first rough far land without a chunk (0.49.6). Of what
            // is laid here none is the land's own top block, so the pack's rules have it to themselves.
            if (t == null || a.er$chunk() == null) return (x, y, z) -> null;
            int packFloor = t.shape.packFloor;
            BlockState deepslate = DeepMaterials.state(Rock.DEEPSLATE), bandStone = DeepMaterials.state(Rock.BAND_STONE);
            Holder<Biome> vaults = DeepBiomes.area(Entrances.Area.ROOTVAULTS), frozen = DeepBiomes.area(Entrances.Area.FROZEN_ROOTVAULTS);
            Holder<Biome> sinkhole = DeepBiomes.area(Entrances.Area.SINKHOLE), oasis = DeepBiomes.area(Entrances.Area.OASIS_HOLLOW);
            Holder<Biome> frost = DeepBiomes.frostGrotto();
            Entrances ent = DeepWorld.entrances();
            UpperShapes sh = DeepWorld.shapes();
            Holder<Biome> fernRift = DeepBiomes.holder(DeepBiome.SILVER_FERN_RIFT), rootCavern = DeepBiomes.holder(DeepBiome.IVORY_ROOT_CAVERN);
            Holder<Biome> lushRift = DeepBiomes.lushRift(), lushCavern = DeepBiomes.lushCavern();
            Holder<Biome> paintedCaves = DeepBiomes.paintedCaves(), glowworms = DeepBiomes.glowwormCaverns();
            Holder<Biome> hollows = DeepBiomes.foxfireHollows(), lush = DeepBiomes.lushCaves();
            BlockState stone = DeepMaterials.state(Rock.STONE);
            PaintedRock paint = DeepWorld.painted();
            HostRock host = DeepWorld.host();
            WetCaves wets = DeepWorld.wetCaves();
            LandCaves lands = DeepWorld.landCaves();
            ChunkAccess chunk = a.er$chunk();
            int minX = chunk.getPos().getMinBlockX(), minZ = chunk.getPos().getMinBlockZ();
            Palette.Depth entDepth = ent == null ? null : ent::shell, shDepth = sh == null ? null : sh::shell;
            // most sections hold one biome only, and need not be asked which a block's is (0.51.0)
            Holder<Biome>[] ones = ChunkBiomes.ofSections(chunk);
            int bottom = chunk.getMinBuildHeight();
            // Per column: the entrance's look and site under it. (The rule is made per chunk and asked block by block,
            // column by column.)
            Column col = new Column();
            return (x, y, z) -> {
                if (y < packFloor) {
                    Rock r = t.palette.shell(x, y, z, a.er$stoneDepthAbove(), a.er$stoneDepthBelow(), a.er$waterHeight() != Integer.MIN_VALUE);
                    return DeepMaterials.state(r);
                }
                // the pack's old bedrock floor, where band 1's band stone reaches up into it here and there (0.27.4)
                if (y <= packFloor + 5) return t.palette.bandStoneAt(x, y, z) ? bandStone : deepslate;
                if (sh != null && col.formed(sh, x, z)) {
                    // The noise shapes' roots, icicles, stalactites and stalagmites, whatever biome holds them.
                    int f = sh.formation(x, y, z);
                    if (f != 0) return formation(sh, f, t.seed, x, y, z);
                }
                // The biome stored for this block's 4x4x4 cell, read one to two blocks off so borders are ragged.
                Holder<Biome> b = ones[clamp(y - 1 - bottom >> 4, 0, ones.length - 1)];
                if (b == null || b != ones[clamp(y + 2 - bottom >> 4, 0, ones.length - 1)]) {
                    long h = Hashing.mix(t.seed, x, y, z);
                    int bx = clamp(x + (int) (h & 3) - 1, minX, minX + 15);
                    int by = y + (int) ((h >>> 2) & 3) - 1;
                    int bz = clamp(z + (int) ((h >>> 4) & 3) - 1, minZ, minZ + 15);
                    b = chunk.getNoiseBiome(QuartPos.fromBlock(bx), QuartPos.fromBlock(by), QuartPos.fromBlock(bz));
                }
                int above = a.er$stoneDepthAbove(), below = a.er$stoneDepthBelow();
                boolean wet = a.er$waterHeight() != Integer.MIN_VALUE;
                boolean bog = b == hollows && hollows != null, vault = b == vaults || b == frozen || bog;
                // 0.51.3: close under swamps and along rivers the Root Vaults run on under any ground, and where their floors
                // are bare rock it is laid here: the pack's rules, which take a river's caves for its banks, would put turf there
                boolean wetCave = (above <= 3 || vault) && wets != null && wets.at(x, y, z) != WetCaves.Kind.NONE;
                boolean bare = wetCave && above <= 3 && y > HostRock.MIN_Y;
                if (ent != null) {
                    boolean ours = vault || b == sinkhole || b == oasis;
                    // A ravine's or sinkhole's walls up to two blocks under the ground keep their rock too; anything
                    // else under such a column (a plant cave further down) is dressed as its own biome below.
                    if (ours || col.open(ent, x, z) && ent.openWall(x, y, z)) {
                        col.at(ent, x, z);
                        int look = wetCave && vault ? WetCaves.look(col.look) : col.look < 0 ? Entrances.HALL : col.look;
                        Rock r;
                        if (b == oasis || look == Entrances.HOLLOW) r = t.palette.oasis(x, y, z, above, below, wet, col.red);
                        else if (b == sinkhole || look == Entrances.SINKHOLE) r = t.palette.sinkhole(x, y, z, above, below, wet, entDepth, col.cold);
                        // A cold cluster is frozen throughout (its ravine walls near the ground lie in the surface
                        // biome: frozen too), thawing with distance from its openings.
                        else if (b == frozen || col.cold && !bog) r = t.palette.frozenVaults(look, col.chill(ent, x, y, z), x, y, z, above, below, wet, entDepth);
                        else r = t.palette.rootvaults(look, col.tropical, x, y, z, above, below, wet);
                        if (r == null && bare && vault) return ground(host, paint, stone, x, y, z);
                        return DeepMaterials.state(bog && r == Rock.GRAVEL ? Rock.MUD : r != null ? r : low(paint, x, y, z));
                    }
                }
                if (sh != null) {
                    boolean ours = vault || b == sinkhole || b == oasis;
                    // A sinkhole's pit walls up to two blocks under the ground keep its rock too.
                    if (ours || sh.openWall(x, y, z)) {
                        int look = sh.look(x, y, z);
                        if (wetCave && vault) look = WetCaves.look(look);
                        Rock r;
                        if (b == oasis || look == Entrances.HOLLOW) r = t.palette.oasis(x, y, z, above, below, wet, sh.red(x, z));
                        else if (b == sinkhole || look == Entrances.SINKHOLE) r = t.palette.sinkhole(x, y, z, above, below, wet, shDepth, sh.cold(x, z));
                        else if (b == frozen || !bog && sh.cold(x, z)) r = t.palette.frozenVaults(look < 0 ? Entrances.HALL : look, sh.chill(x, y, z), x, y, z, above, below, wet, shDepth);
                        else r = t.palette.rootvaults(look < 0 ? Entrances.HALL : look, sh.tropical(x, z), x, y, z, above, below, wet);
                        if (r == null && bare && vault) return ground(host, paint, stone, x, y, z);
                        return DeepMaterials.state(bog && r == Rock.GRAVEL ? Rock.MUD : r != null ? r : low(paint, x, y, z));
                    }
                    // the Ivory Root Cavern's own cells keep its rock to their edge (0.33.6): read off the edge, the
                    // ground's granite blobs under a birch forest showed in its walls as red patches
                    Holder<Biome> own = ones[clamp(y - bottom >> 4, 0, ones.length - 1)];
                    if (own == null) own = chunk.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z));
                    Holder<Biome> hall = b == rootCavern || lushCavern != null && b == lushCavern ? b : own;
                    if (hall == rootCavern || lushCavern != null && hall == lushCavern) {
                        boolean lip = above <= 2 && !wet && sh.hallLip(x, z);
                        return DeepMaterials.state(hall == rootCavern ? t.palette.ivory(x, y, z, above, below, wet, sh.hallLake(x, z), lip)
                                : t.palette.lushIvory(x, y, z, above, below, wet, sh.hallLake(x, z), lip));
                    }
                }
                // The grotto's rock only under a roof: never on the top three blocks of a column (its open ground), should
                // a grotto cell reach it next to a shaft of our own. Icier the deeper under the ground it lies (0.20.1).
                if (b == frost && frost != null) {
                    int ground = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                    if (y < ground - 2) {
                        if (above > 2 && below > 1) return null; // inside the rock: the pack's (frostGrotto leaves it)
                        return DeepMaterials.state(t.palette.frostGrotto(x, y, z, above, below, wet, t.palette.grottoIce(x, y, z, ground)));
                    }
                }
                if (lushRift != null && b == lushRift) return DeepMaterials.state(t.palette.lushRift(x, y, z, above, below, wet));
                if (b == fernRift || b == rootCavern) {
                    DeepBiome db = b == fernRift ? DeepBiome.SILVER_FERN_RIFT : DeepBiome.IVORY_ROOT_CAVERN;
                    return DeepMaterials.state(t.palette.upperShell(db, x, y, z, above, below, wet));
                }
                if (b == paintedCaves && paint != null) {
                    Rock r = t.palette.painted(x, y, z, above, below, wet, paint.paint(x, y, z));
                    if (r != null) return DeepMaterials.state(r);
                }
                if (bare && b != null && (b == paintedCaves || b == lush || b.is(Biomes.DRIPSTONE_CAVES))) return ground(host, paint, stone, x, y, z);
                Rock layer = low(paint, x, y, z);
                if (layer != null) return DeepMaterials.state(layer);
                if (b == glowworms && lands != null) return DeepMaterials.state(t.palette.glowworms(x, y, z, above, below, wet, lands.layers()));
                return null;
            };
        }

        /** The rock the caves near the surface are carved into, where the pack's own rules are not asked for it. */
        private static BlockState ground(@Nullable HostRock host, @Nullable PaintedRock paint, BlockState stone, int x, int y, int z) {
            BlockState s = HostRule.bare(host, paint, x, y, z);
            return s != null ? s : stone;
        }

        /**
         * The dry lands' painted rock in the rows the pack turns to deepslate (0.46.3), which its own rules would take
         * before {@link HostRule} is asked: null over them, and outside the painted body.
         */
        private static Rock low(PaintedRock paint, int x, int y, int z) {
            return paint == null || y > HostRock.MIN_Y ? null : paint.at(x, y, z);
        }

        private static int clamp(int v, int lo, int hi) { return v < lo ? lo : (v > hi ? hi : v); }

        /**
         * A block of one of the noise shapes' formations: a root of the trees overhead in their own wood (mangrove roots
         * under mangroves), packed ice with specks of blue ice, or limestone with calcite at the point.
         */
        private static BlockState formation(UpperShapes sh, int f, long seed, int x, int y, int z) {
            long h = Hashing.mix(seed ^ 0x6F726D61L, x, y, z);
            return switch (f) {
                case UpperShapes.ROOT -> rootLog(sh.trees(x, z));
                case UpperShapes.ICICLE -> (h & 15) < 2 ? Blocks.BLUE_ICE.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState();
                case UpperShapes.DRIP -> DeepMaterials.state(Rock.CALCITE);
                // (0.33.6: cream limestone; the point is white, DRIP. Until then a speckle of both.)
                default -> DeepMaterials.state(Rock.LIMESTONE);
            };
        }

        /** The wood of the trees overhead, bark on every side (0.18.6: logs showed their cut rings at the tips). */
        private static BlockState rootLog(RootKind kind) {
            return switch (kind) {
                case BIRCH -> Blocks.BIRCH_WOOD.defaultBlockState();
                case SPRUCE -> Blocks.SPRUCE_WOOD.defaultBlockState();
                case JUNGLE -> Blocks.JUNGLE_WOOD.defaultBlockState();
                case DARK_OAK -> Blocks.DARK_OAK_WOOD.defaultBlockState();
                case MANGROVE -> Blocks.MANGROVE_ROOTS.defaultBlockState();
                case CHERRY -> Blocks.CHERRY_WOOD.defaultBlockState();
                default -> Blocks.OAK_WOOD.defaultBlockState();
            };
        }
    }

    /** What the entrances put under one column, looked up once per column. */
    private static final class Column {
        int x = Integer.MIN_VALUE, z = Integer.MIN_VALUE;
        int look = -1;
        boolean cold, red, open, tropical;
        Entrances.Site site;

        void at(Entrances ent, int x, int z) {
            if (x == this.x && z == this.z) return;
            this.x = x;
            this.z = z;
            look = ent.look(x, z);
            Entrances.Site s = ent.siteAt(x, z);
            site = s;
            cold = s != null && s.cold;
            red = s != null && s.red;
            tropical = s != null && s.tropical();
            open = look == Entrances.RAVINE || look == Entrances.SINKHOLE;
        }

        private int formX = Integer.MIN_VALUE, formZ = Integer.MIN_VALUE;
        private boolean formed;

        /** Whether the noise shapes have any formation in this column at all. */
        boolean formed(UpperShapes sh, int x, int z) {
            if (x != formX || z != formZ) {
                formed = sh.formed(x, z);
                formX = x;
                formZ = z;
            }
            return formed;
        }

        /** How far the block lies past the snowy zone of the column's cold Root Vault cluster ({@link Entrances#chill}). */
        double chill(Entrances ent, int x, int y, int z) {
            return site != null && site.cold && site.kind == Entrances.Kind.VAULTS ? ent.chill(site, x, y, z) : ent.chill(x, y, z);
        }

        /** A ravine or a sinkhole runs under this column (its walls are dressed up to near the ground). */
        boolean open(Entrances ent, int x, int z) {
            at(ent, x, z);
            return open;
        }
    }
}
