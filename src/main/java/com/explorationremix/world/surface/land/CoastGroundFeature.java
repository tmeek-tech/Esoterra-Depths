package com.explorationremix.world.surface.land;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.mixin.accessor.SurfaceSystemBands;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.compat.TerrainSlabsCompat;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.surface.SubBiomes;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.Tags;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleSupplier;

/**
 * {@code esoterra_depths:coast_ground} (biome overhaul, Phase 6, 0.45.0): the ground along the sea, shaped before anything
 * grows on it, one run a chunk over its own columns. Which coasts lie near a column comes from {@link CoastChunk}; the
 * cliffs are weathered as {@link CliffShape} has them, the pillars off them are {@link SeaStacks}', and the beaches' sand
 * and gravel {@link ShoreSand}'s.
 */
public final class CoastGroundFeature extends Feature<CoastGroundFeature.Config> implements LaysGround<CoastGroundFeature.Config> {
    public enum Land implements StringRepresentable {
        /** Sand, and its cold kin under snow. */
        BEACH, SNOWY,
        GRAVEL, DUNES,
        /** The stony shores' cliffs, the white ones, and those with stacks before them. */
        SHORE(CliffShape.Rock.GREY), CHALK, STACKS(CliffShape.Rock.GREY),
        /** The same cliffs in the rock of the land behind them (0.46.0): under snow, red, of sandstone, under moss. */
        SNOW_CLIFFS(CliffShape.Rock.SNOWY), RED_CLIFFS(CliffShape.Rock.RED), SUN_CLIFFS(CliffShape.Rock.SUN), FERN_CLIFFS(CliffShape.Rock.MOSSY);

        /** What its cliffs are made of; null where it has none, or white ones. */
        @Nullable final CliffShape.Rock rock;

        Land() { this(null); }

        Land(@Nullable CliffShape.Rock rock) { this.rock = rock; }

        /** The coasts with cliffs weathered as the stony shores' are. */
        static final Land[] ROCKY = java.util.Arrays.stream(values()).filter(l -> l.rock != null).toArray(Land[]::new);

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public record Region(HolderSet<Biome> biomes, Land land) {
        static final Codec<Region> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Region::biomes),
                StringRepresentable.fromEnum(Land::values).fieldOf("land").forGetter(Region::land)
        ).apply(i, Region::new));
    }

    public record Config(List<Region> regions) implements FeatureConfiguration {
        static final Codec<Config> CODEC = Region.CODEC.listOf().fieldOf("regions").xmap(Config::new, Config::regions).codec();

        @Nullable
        Land at(Holder<Biome> biome) {
            for (Region region : regions) if (region.biomes().contains(biome)) return region.land();
            return null;
        }
    }

    public CoastGroundFeature() { super(Config.CODEC); }

    /** The caves' own stones: where a cliff is cut back into a cavern's walls, those go with it. */
    private static final TagKey<Block> CAVE_ROCK = BlockTags.create(new ResourceLocation(ExplorationRemix.MOD_ID, "cave_rock"));
    private static final Map<Long, SeaStacks> STACKS = new ConcurrentHashMap<>();
    private static final int KINDS = Land.values().length;
    /** The world's noise the coast's skin follows. */
    private static final int SKIN = 56;
    /** So far over the sea turf, moss and sand begin to lie on the cliffs. */
    private static final int COVERED = 3;

    /** The cliffs' tops under their turf, moss or sand, and the rock of what is too steep for it; the gravel of the beaches that have it. */
    @Override
    public BlockState laid(Config config, Holder<Biome> biome, BlockState top, Column at) {
        Land land = config.at(biome);
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        if (land == null || land.rock == null && land != Land.CHALK && land != Land.GRAVEL || oracle == null) return top;
        CliffShape cliffs = new CliffShape(at.seed());
        Perlin skin = LandBlocks.noise(at.seed(), SKIN);
        int x = at.x(), z = at.z(), y = at.y() - oracle.seaLevel();
        if (land == Land.GRAVEL) return top.is(BlockTags.SAND) ? loose(skin, x, z, y <= 0, true, land).defaultBlockState() : top;
        double most = Math.max(at.fall(1), at.fall(3)), rise = Math.max(at.rise(1), at.rise(3));
        if (land.rock == null) return (at.fall(1) <= 2 && most < 12 ? Blocks.GRASS_BLOCK : cliffs.chalk(x, y, z)).defaultBlockState();
        int fall = rise >= 4 && most >= 2 ? 99 : (int) Math.round(most);
        Block cover = y < COVERED ? null : cover(land.rock, skin, x, z, fall, turf(skin, x, y, z, fall, false), () -> oracle.temperature(x, z));
        return (cover != null ? cover : cliffs.stone(land.rock, x, y, z)).defaultBlockState();
    }

    /** What lies loose along the sea: sand, or gravel with patches of sand by the water, or both on the cold beaches. */
    private static Block loose(Perlin skin, int x, int z, boolean byTheWater, boolean stones, @Nullable Land here) {
        double patch = skin.noise3(x / 13.0 + 70, 0.41, z / 13.0) + 0.3 * skin.noise3(x / 4.0, 0.41, z / 4.0);
        if (stones) return patch < -0.34 && byTheWater ? Blocks.SAND : Blocks.GRAVEL;
        if (here == Land.SNOWY) return patch > 0.12 ? Blocks.GRAVEL : Blocks.SAND;
        return Blocks.SAND;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        if (oracle == null || !oracle.isSourceOf(ctx.chunkGenerator().getBiomeSource()) || oracle.subBiomes() == null) return false;
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        return shape(ctx.level(), ctx.config(), new PackLand.World(oracle, oracle.subBiomes()), Shelter.round(ctx.level(), x0, z0), x0, z0);
    }

    /** Shapes a chunk's ground; false where no coast is near. */
    static boolean shape(WorldGenLevel level, Config config, PackLand land, Shelter shelter, int x0, int z0) {
        CoastChunk<Land> coast = CoastChunk.of(land, x0, z0, KINDS, config::at);
        return coast != null && new Work(level, config, land, shelter, coast).run();
    }

    /** One chunk's run. */
    private static final class Work {
        final WorldGenLevel level;
        final Config config;
        final PackLand land;
        final CoastChunk<Land> coast;
        final int x0, z0, sea;
        final long seed;
        final Shelter shelter;
        final CliffShape cliffs;
        final ShoreSand sands;
        final Perlin skin;
        /** The world's own bands of clay, or null in a painted one. */
        @Nullable final SurfaceSystemBands bands;
        boolean changed;

        Work(WorldGenLevel level, Config config, PackLand land, Shelter shelter, CoastChunk<Land> coast) {
            this.level = level;
            this.config = config;
            this.land = land;
            this.coast = coast;
            x0 = coast.x0;
            z0 = coast.z0;
            sea = coast.sea;
            seed = level.getSeed();
            this.shelter = shelter;
            cliffs = new CliffShape(seed);
            sands = new ShoreSand(seed);
            skin = LandBlocks.noise(seed, SKIN);
            bands = coast.has(Land.RED_CLIFFS) && level.getLevel() != null && level.getLevel().getChunkSource().randomState().surfaceSystem() instanceof SurfaceSystemBands b ? b : null;
        }

        boolean run() {
            boolean cliffs = coast.has(Land.CHALK);
            for (Land l : Land.ROCKY) cliffs |= coast.has(l);
            if (cliffs) new Cliffs().run();
            if (coast.has(Land.BEACH) || coast.has(Land.SNOWY) || coast.has(Land.GRAVEL) || coast.has(Land.DUNES)) sand();
            return changed;
        }

        /** How near the nearest coast of rocky cliffs lies, whatever their rock. */
        double rocky(double x, double z) {
            double near = 0;
            for (Land l : Land.ROCKY) near = Math.max(near, coast.near(l, x, z));
            return near;
        }

        /** What the cliffs at a column are made of: the nearest coast's rock, the line between two of them ragged. */
        CliffShape.Rock rock(double x, double z) {
            Land best = Land.SHORE;
            double most = 0;
            for (Land l : Land.ROCKY) {
                double near = coast.near(l, x, z);
                if (near <= 0) continue;
                near += 0.3 * skin.noise3(x / 12.0 + 31 * l.ordinal(), 7, z / 12.0);
                if (near <= most) continue;
                most = near;
                best = l;
            }
            return best.rock;
        }

        BlockState get(int x, int y, int z) { return level.getBlockState(new BlockPos(x, y, z)); }

        void set(int x, int y, int z, Block b) { set(x, y, z, b.defaultBlockState()); }

        void set(int x, int y, int z, BlockState s) {
            level.setBlock(new BlockPos(x, y, z), s, Block.UPDATE_CLIENTS);
            changed = true;
        }

        /** What a block taken away leaves: the sea under its level, and where a cave lies open beside it the water runs in. */
        void clear(int x, int y, int z) {
            if (y >= sea) {
                set(x, y, z, Blocks.AIR);
                return;
            }
            set(x, y, z, Blocks.WATER);
            BlockPos p = new BlockPos(x, y, z);
            for (Direction d : Direction.values()) {
                if (d == Direction.UP || !level.getBlockState(p.relative(d)).isAir()) continue;
                level.scheduleTick(p, Fluids.WATER, 0);
                break;
            }
        }

        // ------------------------------------------------------------------------------------------ cliffs

        /** The hidden sites of a kind of coast whose stacks may reach into the chunk. */
        List<SeaStacks.Stack> stacks(Land kind, List<SeaStacks> from) {
            List<SeaStacks.Stack> out = new ArrayList<>();
            for (Region region : config.regions()) {
                if (region.land() != kind) continue;
                for (Holder<Biome> b : region.biomes()) {
                    for (SubBiomes.Site site : land.sites(b, x0 + 8, z0 + 8, 230)) {
                        if (STACKS.size() > 48) STACKS.clear();
                        SeaStacks s = STACKS.computeIfAbsent(Hashing.mix(seed, 0x57AC5 + kind.ordinal(), site.x(), site.z()), k -> new SeaStacks(seed, site.x(),
                                site.z(), site.radius(), kind == Land.CHALK, land::ground, cliffs));
                        List<SeaStacks.Stack> near = s.near(x0, z0);
                        for (SeaStacks.Stack k : near) from.add(s);
                        out.addAll(near);
                    }
                }
            }
            return out;
        }

        /** The chunk's cliffs, worked out over its columns and one more all round. */
        final class Cliffs {
            /** The chunk's own columns run from E on, sixteen of them; LO to HI are always worked out, the rest only where a loose piece leads. */
            private static final int E = 4, W = 16 + 2 * E, LO = E - 1, HI = E + 16;
            /** The most blocks in a piece that is taken away for hanging loose. */
            private static final int LOOSE = 500;
            /** The same for a crumb of the pack's own. */
            private static final int CRUMB = 12;
            final PackRock rock = new PackRock(land, x0, z0);
            final int low = sea - 30, high = sea + 64, tall = high - low + 1;
            final boolean[][][] now = new boolean[W][W][tall], was = new boolean[W][W][tall];
            private final boolean[][] seen = new boolean[W][W];
            /** What each column's cliffs are made of. */
            final CliffShape.Rock[][] made = new CliffShape.Rock[W][W];
            final double[][] in = new double[W][W], shore = new double[W][W], safe = new double[W][W];
            final List<SeaStacks> greyFrom = new ArrayList<>(), whiteFrom = new ArrayList<>();
            final List<SeaStacks.Stack> grey = stacks(Land.STACKS, greyFrom), white = stacks(Land.CHALK, whiteFrom);
            /** How high the broken rock at the cliffs' feet lies in each column, and the boulders in it. */
            final double[][] heap = new double[W][W];
            /** How far out from a white cliff's face a column lies. */
            final double[][] off = new double[W][W];
            final List<CliffShape.Boulder> fallen = new ArrayList<>();

            void run() {
                boolean any = false;
                int reach = 1, cells = CliffShape.FALLEN;
                for (int cx = Math.floorDiv(x0, cells) - reach; cx <= Math.floorDiv(x0 + 15, cells) + reach; cx++) {
                    for (int cz = Math.floorDiv(z0, cells) - reach; cz <= Math.floorDiv(z0 + 15, cells) + reach; cz++) {
                        CliffShape.Boulder b = cliffs.boulder(cx, cz, coast::inland, coast::cove);
                        if (b != null && Math.max(rocky(b.x(), b.z()), coast.near(Land.CHALK, b.x(), b.z())) > 0.5) fallen.add(b);
                    }
                }
                for (int i = LO; i <= HI; i++) for (int j = LO; j <= HI; j++) any |= shape(i, j);
                if (!any) return;
                clean();
                for (int i = E; i < HI; i++) for (int j = E; j < HI; j++) if (safe[i][j] > 0) build(i, j);
                for (int i = E; i < HI; i++) for (int j = E; j < HI; j++) if (safe[i][j] > 0) dress(i, j);
                crumbs();
            }

            /** Takes away crumbs hanging by a corner and fills one-block pits, both by the shape as it was before either. */
            void clean() {
                boolean[][][] is = new boolean[W][W][];
                for (int i = LO; i <= HI; i++) for (int j = LO; j <= HI; j++) is[i][j] = now[i][j].clone();
                for (int i = E; i < HI; i++) {
                    for (int j = E; j < HI; j++) {
                        for (int k = 1; k < tall - 1; k++) {
                            boolean rock = is[i][j][k];
                            if (rock && is[i][j][k - 1] || rock == was[i][j][k]) continue;
                            int n = (is[i - 1][j][k] ? 1 : 0) + (is[i + 1][j][k] ? 1 : 0) + (is[i][j - 1][k] ? 1 : 0) + (is[i][j + 1][k] ? 1 : 0)
                                    + (is[i][j][k - 1] ? 1 : 0) + (is[i][j][k + 1] ? 1 : 0);
                            if (rock ? n <= 1 : n >= 5) now[i][j][k] = !rock;
                        }
                    }
                }
                drop();
            }

            /**
             * Takes away what hangs free: small pieces cut off from the rock round them. One that lies over the chunk's border is
             * followed out past it, and goes only where both chunks see the whole of it, so that both say the same.
             */
            void drop() {
                byte[] held = new byte[W * W * tall];
                int[] todo = new int[W * W * tall];
                int n = 0;
                for (int i = LO; i <= HI; i++) {
                    for (int j = LO; j <= HI; j++) {
                        if (!now[i][j][0]) continue;
                        held[(i * W + j) * tall] = 1;
                        todo[n++] = (i * W + j) * tall;
                    }
                }
                while (n > 0) {
                    int c = todo[--n], k = c % tall, j = c / tall % W, i = c / tall / W;
                    for (Direction d : Direction.values()) {
                        int a = i + d.getStepX(), b = j + d.getStepZ(), e = k + d.getStepY();
                        if (a < LO || b < LO || e < 0 || a > HI || b > HI || e >= tall || !now[a][b][e]) continue;
                        int f = (a * W + b) * tall + e;
                        if (held[f] != 0) continue;
                        held[f] = 1;
                        todo[n++] = f;
                    }
                }
                for (int i = E; i < HI; i++) for (int j = E; j < HI; j++) for (int k = 0; k < tall; k++) if (now[i][j][k] && held[(i * W + j) * tall + k] == 0) piece(i, j, k, held, todo);
            }

            /** Follows one piece that the ground in sight does not hold, and takes it away unless something out of sight does. */
            void piece(int i0, int j0, int k0, byte[] held, int[] found) {
                int n = 0, done = 0, west = W, east = 0, north = W, south = 0;
                boolean stays = false;
                held[found[n++] = (i0 * W + j0) * tall + k0] = 2;
                while (done < n) {
                    int c = found[done++], k = c % tall, j = c / tall % W, i = c / tall / W;
                    west = Math.min(west, i);
                    east = Math.max(east, i);
                    north = Math.min(north, j);
                    south = Math.max(south, j);
                    // it stands on the lowest layer, runs on out of sight, or is no small piece
                    if (k == 0 || i == 0 || j == 0 || i == W - 1 || j == W - 1 || n > LOOSE) {
                        stays = true;
                        break;
                    }
                    for (Direction d : Direction.values()) {
                        int a = i + d.getStepX(), b = j + d.getStepZ(), e = k + d.getStepY();
                        if (e >= tall) continue;
                        if (!seen[a][b]) shape(a, b);
                        if (!now[a][b][e]) continue;
                        int f = (a * W + b) * tall + e;
                        stays |= held[f] == 1;
                        if (held[f] != 0) continue;
                        held[f] = 2;
                        found[n++] = f;
                    }
                }
                // over a border the chunk next door must see this side of it whole as well
                stays |= west < E && east > 2 * E - 2 || east >= HI && west < HI - E + 1 || north < E && south > 2 * E - 2 || south >= HI && north < HI - E + 1;
                for (int q = 0; q < n; q++) {
                    int c = found[q], j = c / tall % W, i = c / tall / W;
                    held[c] = 1;
                    if (!stays && i >= E && j >= E && i < HI && j < HI) now[i][j][c % tall] = false;
                }
            }

            /**
             * Takes away crumbs that hang in the world itself: the pack's thinnest caves are cut block by block, finer than its rock
             * is read here, and leave some where a face now lies open.
             */
            void crumbs() {
                byte[] held = new byte[W * W * tall];
                int[] found = new int[CRUMB + 6];
                for (int i = E; i < HI; i++) {
                    for (int j = E; j < HI; j++) {
                        if (safe[i][j] <= 0) continue;
                        boolean under = false;
                        for (int k = 0; k < tall; k++) {
                            BlockState s = get(x0 + i - E, low + k, z0 + j - E);
                            // only the lowest block of a piece has nothing under it
                            if (under && natural(s) && held[(i * W + j) * tall + k] == 0) crumb(i, j, k, held, found);
                            under = gives(s);
                        }
                    }
                }
            }

            void crumb(int i0, int j0, int k0, byte[] held, int[] found) {
                int n = 0, done = 0;
                boolean stays = false;
                held[found[n++] = (i0 * W + j0) * tall + k0] = 2;
                while (done < n && !stays) {
                    int c = found[done++], k = c % tall, j = c / tall % W, i = c / tall / W;
                    for (Direction d : Direction.values()) {
                        int a = i + d.getStepX(), b = j + d.getStepZ(), e = k + d.getStepY();
                        if (a < 0 || b < 0 || a >= W || b >= W || e < 0 || e >= tall) {
                            stays = true;
                            break;
                        }
                        int f = (a * W + b) * tall + e;
                        if (held[f] == 2 || gives(get(x0 + a - E, low + e, z0 + b - E))) continue;
                        if (n >= CRUMB || held[f] == 1) {
                            stays = true;
                            break;
                        }
                        held[f] = 2;
                        found[n++] = f;
                    }
                }
                for (int q = 0; q < n; q++) {
                    int c = found[q], k = c % tall, j = c / tall % W, i = c / tall / W, x = x0 + i - E, z = z0 + j - E;
                    held[c] = 1;
                    if (stays || i < E || j < E || i >= HI || j >= HI || !natural(get(x, low + k, z))) continue;
                    clear(x, low + k, z);
                    LandBlocks.checkPlants(level, new BlockPos(x, low + k, z));
                }
            }

            /** Works out which of a column's blocks are rock; false where none of its cliffs' shapes reach it. */
            boolean shape(int i, int j) {
                seen[i][j] = true;
                int x = x0 + i - E, z = z0 + j - E;
                double s = rocky(x, z), c = coast.near(Land.CHALK, x, z);
                shore[i][j] = Math.max(s, c);
                made[i][j] = rock(x, z);
                boolean pillar = !grey.isEmpty() || !white.isEmpty();
                if (shore[i][j] <= 0 && !pillar) return false;
                safe[i][j] = shelter.at(x, sea + 20, z);
                double share = DuneField.smooth((Math.max(s, c) - 0.25) / 0.6) * safe[i][j], crest = coast.crest(x, z);
                double[] face = coast.faces(x, z);
                SubBiomes.Site site = c > 0 ? site(Land.CHALK, x, z) : null;
                double inside = site == null ? 0 : DuneField.smooth(site.inside() / 24) * safe[i][j];
                in[i][j] = inside;
                boolean[] a = was[i][j], b = now[i][j];
                for (int k = 0; k < tall; k++) {
                    a[k] = rock.at(x, low + k, z) > 0;
                    b[k] = share <= 0 ? a[k] : cliffs.solid(rock, sea, x, low + k, z, face, share, crest);
                }
                heap[i][j] = -99;
                if (s > 0 && s >= c) {
                    heap[i][j] = cliffs.heap(x, z, -coast.inland(x, z), coast.cove(x, z)) - 24 * (1 - share);
                    for (int k = 0; k < tall && low + k - sea <= heap[i][j]; k++) b[k] = true;
                }
                if (inside > 0) chalk(i, j, x, z, crest, a, b);
                if (Math.max(share, inside) > 0.5) for (CliffShape.Boulder f : fallen) {
                    if (Math.hypot(x - f.x(), z - f.z()) > f.r()) continue;
                    for (int k = 0; k < tall && low + k - sea <= f.y() + f.r(); k++) if (!b[k] && f.holds(x, low + k - sea, z)) b[k] = true;
                }
                for (int n = 0; n < grey.size(); n++) pillar(greyFrom.get(n), grey.get(n), x, z, b);
                for (int n = 0; n < white.size(); n++) pillar(whiteFrom.get(n), white.get(n), x, z, b);
                return true;
            }

            void pillar(SeaStacks from, SeaStacks.Stack s, int x, int z, boolean[] b) {
                if (Math.hypot(x - s.x(), z - s.z()) > s.reach() + 6) return;
                for (int k = 0; k < tall && low + k - sea <= s.top() + 3; k++) if (!b[k]) b[k] = from.holds(s, x, low + k - sea, z);
            }

            /** The white cliffs' own shape in place of the shore's: sheer, under rolling downs, over a planed shelf. */
            void chalk(int i, int j, int x, int z, double crest, boolean[] a, boolean[] b) {
                double inside = in[i][j], line = (coast.high(x, z) - 0.5) * 15, inland = coast.inland(x, z);
                // past the reach of the edge the downs are whole ground, whatever the face's hollows would take
                line += 0.6 * Math.max(0, inland - 9) * DuneField.smooth((line - 4) / 3);
                int top = tall - 1;
                while (top > 0 && !a[top]) top--;
                double pack = low + top - sea, blend = DuneField.smooth((inland - 13) / 25);
                double down = (crest + cliffs.roll(x, z)) * (1 - blend) + pack * blend;
                // the face stands a block out for each block of line, as far as line tells; past that the shore does
                double out = Math.max(-line, -inland) - cliffs.bow(x, 2, z), slide = cliffs.slide(x, z, out, crest);
                off[i][j] = out;
                // what lies before the face: the shelf, or low ground the pack has there, and what has come down on it
                double floor = Math.max(Math.max(cliffs.planed(x, z, out), slide), Math.min(5, 0.6 * (inland - 2)));
                if (pack < CoastChunk.HIGH) floor = Math.max(floor, pack);
                heap[i][j] = floor > slide + 0.5 ? -99 : slide;
                for (int k = 0; k < tall; k++) {
                    int y = low + k - sea;
                    double f = Math.min(Math.max(-6, Math.min(6, line + cliffs.bow(x, y, z))), down - y);
                    f = Math.max(f, Math.max(-6, Math.min(6, floor - y + 0.01)));
                    b[k] = inside * f + (1 - inside) * (b[k] ? 2 : -2) > 0;
                }
            }

            /** Puts the column's rock where it belongs and takes away what does not. */
            void build(int i, int j) {
                int x = x0 + i - E, z = z0 + j - E;
                boolean[] a = was[i][j], b = now[i][j];
                for (int k = tall - 1; k >= 0; k--) {
                    if (a[k] == b[k] && !left(i, j, k)) continue;
                    int y = low + k;
                    BlockState s = get(x, y, z);
                    if (b[k]) {
                        if (gives(s)) set(x, y, z, stone(x, y, z, in[i][j]));
                    } else if (natural(s)) {
                        clear(x, y, z);
                        // what grew on it goes with it
                        if (k == tall - 1 || !b[k + 1]) LandBlocks.checkPlants(level, new BlockPos(x, y, z));
                    }
                }
            }

            /**
             * Whether a block of the pack's may be left hanging: its density puts its surface a hair off the blocks it lays here
             * and there, so one just past it can stand where the shape has air on both counts, and what bore it is gone.
             */
            boolean left(int i, int j, int k) {
                if (now[i][j][k] || k == 0 || now[i][j][k - 1]) return false;
                return was[i][j][k - 1] || k + 1 < tall && was[i][j][k + 1] || was[i - 1][j][k] || was[i + 1][j][k] || was[i][j - 1][k] || was[i][j + 1][k];
            }

            Block stone(int x, int y, int z, double inside) {
                double under = heap[x - x0 + E][z - z0 + E] - (y - sea), grit = skin.noise3(x / 7.0 + 25, y / 7.0, z / 7.0);
                if (inside > 0 && cliffs.white(x, y - sea, z, inside) || whitePillar(x, y, z)) {
                    // gravel lies on top of what has come down, never in a face
                    boolean lies = under > -1 && under < 2.2 && (open(x - x0 + E, z - z0 + E, y - low + 1) || open(x - x0 + E, z - z0 + E, y - low + 2));
                    return lies && grit > -0.2 && y - sea < 3 ? Blocks.GRAVEL : cliffs.chalk(x, y - sea, z);
                }
                CliffShape.Rock rock = made[x - x0 + E][z - z0 + E];
                for (CliffShape.Boulder f : fallen) if (f.holds(x, y - sea, z)) return y - sea < 1 ? cliffs.stone(rock, x, y - sea, z) : rock.fallen(f.rock());
                if (under > -1 && under < 3 && grit > -0.3) return rock.loose();
                if (rock == CliffShape.Rock.RED && bands != null && y >= sea - 1) return bands.er$band(x, y, z).getBlock();
                return cliffs.stone(rock, x, y - sea, z);
            }

            boolean whitePillar(int x, int y, int z) {
                for (int n = 0; n < white.size(); n++) {
                    SeaStacks.Stack s = white.get(n);
                    if (Math.hypot(x - s.x(), z - s.z()) <= s.reach() && whiteFrom.get(n).holds(s, x, y - sea, z)) return true;
                }
                return false;
            }

            /** Whether a block shows in a face: open to the side, or from under it. */
            boolean shows(int i, int j, int k) {
                return open(i - 1, j, k) || open(i + 1, j, k) || open(i, j - 1, k) || open(i, j + 1, k) || open(i, j, k - 1);
            }

            boolean open(int i, int j, int k) { return k >= tall || i >= LO && j >= LO && i <= HI && j <= HI && k >= 0 && !now[i][j][k]; }

            /** Lays a column's faces in their rock, and turf on its tops. */
            void dress(int i, int j) {
                int x = x0 + i - E, z = z0 + j - E;
                double own = shore[i][j], inside = in[i][j];
                boolean pillar = false;
                for (SeaStacks.Stack s : grey) pillar |= Math.hypot(x - s.x(), z - s.z()) < s.reach();
                for (SeaStacks.Stack s : white) pillar |= Math.hypot(x - s.x(), z - s.z()) < s.reach();
                // the next land's own cliffs keep their look, but for a ragged border a few blocks wide
                if (!pillar && own < 0.93 + 0.1 * skin.noise3(x / 5.0, 0, z / 5.0)) {
                    bared(i, j);
                    return;
                }
                // and so does the seabed past the white cliffs' shelf
                if (!pillar && inside > 0.5 && off[i][j] > 15 + 9 * skin.noise3(x / 11.0 + 9, 0, z / 11.0)) return;
                boolean covered = false;
                int fall = fall(i, j);
                CliffShape.Rock rock = pillar || inside > 0.5 ? CliffShape.Rock.GREY : made[i][j];
                for (int k = tall - 1; k >= 0; k--) {
                    if (!now[i][j][k]) continue;
                    boolean top = open(i, j, k + 1);
                    boolean bare = top || shows(i, j, k);
                    int y = low + k;
                    // chalk is white all the way into the cliff, so a tunnel dug in it is too
                    if (!bare && (inside <= 0.5 || y < sea - 12)) { covered = true; continue; }
                    BlockState s = get(x, y, z);
                    if (top && !covered) {
                        // the pack's own top block may lie one over the shape's top or one under it
                        if (gives(s)) { now[i][j][k] = false; continue; }
                        if (natural(get(x, y + 1, z))) clear(x, y + 1, z);
                    }
                    if (!natural(s)) { covered = true; continue; }
                    Block cover = top && !covered && y >= sea + COVERED ? cover(rock, skin, x, z, fall, turf(x, y, z, i, j, fall, inside, pillar), () -> land.temperature(x, z)) : null;
                    if (cover != null && cover != Blocks.GRASS_BLOCK) {
                        // sand lies on whole rock, so that none of it hangs in a face
                        if (cover instanceof net.minecraft.world.level.block.FallingBlock && !now[i][j][k - 1]) cover = cliffs.stone(rock, x, y - sea, z);
                        set(x, y, z, cover);
                    } else if (cover != null) {
                        set(x, y, z, Blocks.GRASS_BLOCK);
                        // soil under it, but never where it would show in a face
                        int soil = inside > 0.5 ? 1 : 2, q = 1;
                        while (q <= soil && k - q > 0 && now[i][j][k - q] && !shows(i, j, k - q) && natural(get(x, y - q, z))) set(x, y - q++, z, Blocks.DIRT);
                        k -= q - 1;
                    // the badlands' own bands run on out into their cliffs
                    } else if ((bare || inside > 0.5) && !(rock == CliffShape.Rock.RED && s.is(BlockTags.TERRACOTTA))) set(x, y, z, stone(x, y, z, inside));
                    if (top) LandBlocks.checkPlants(level, new BlockPos(x, y, z));
                    covered = true;
                }
            }

            /** Beside a red or a sandstone cliff the next land keeps its own look, but for the grey rock and gravel deep in it that the weathering has laid open. */
            void bared(int i, int j) {
                CliffShape.Rock rock = made[i][j];
                if (shore[i][j] <= 0 || rock != CliffShape.Rock.RED && rock != CliffShape.Rock.SUN) return;
                int x = x0 + i - E, z = z0 + j - E;
                for (int k = 1; k < tall - 1; k++) {
                    boolean top = open(i, j, k + 1);
                    if (!now[i][j][k] || !top && !shows(i, j, k)) continue;
                    BlockState s = get(x, low + k, z);
                    if (s.is(BlockTags.BASE_STONE_OVERWORLD) || !top && s.is(Blocks.GRAVEL)) set(x, low + k, z, stone(x, low + k, z, 0));
                }
            }

            /** How far the ground falls within three blocks of a column's top; past counting on a ledge under a cliff. */
            int fall(int i, int j) {
                int t = top(i, j), most = 0, rise = 0;
                for (int[] d : ROUND) {
                    int a = Math.max(LO, Math.min(HI, i + d[0])), b = Math.max(LO, Math.min(HI, j + d[1])), other = top(a, b);
                    most = Math.max(most, t - other);
                    rise = Math.max(rise, other - t);
                }
                return rise >= 4 && most >= 2 ? 99 : most;
            }

            int top(int i, int j) {
                for (int k = tall - 1; k >= 0; k--) if (now[i][j][k]) return k;
                return 0;
            }

            /** Whether a top block is under grass: most of the level ground is, less of it by the edge, and tufts on the ledges. */
            boolean turf(int x, int y, int z, int i, int j, int fall, double inside, boolean pillar) {
                if (inside > 0.5) {
                    // right up to the edge of the downs, but for the last block; and in patches over old slides
                    int t = top(i, j);
                    for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (t - top(i + a, j + b) > 2) return false;
                    return off[i][j] < -1.5 ? fall < 12 : fall <= 5 && patch(skin, x, z) > 0.05;
                }
                return CoastGroundFeature.turf(skin, x, y - sea, z, fall, pillar);
            }
        }

        private static final int[][] ROUND = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-3, 0}, {3, 0}, {0, -3}, {0, 3}, {-2, -2}, {2, 2}, {-2, 2}, {2, -2}};

        // ------------------------------------------------------------------------------------------ sand and gravel

        void sand() {
            for (int i = 0; i < 16; i++) {
                for (int j = 0; j < 16; j++) {
                    int x = x0 + i, z = z0 + j;
                    double beach = share(Land.BEACH, x, z), snowy = share(Land.SNOWY, x, z), gravel = share(Land.GRAVEL, x, z), dunes = share(Land.DUNES, x, z);
                    double any = Math.max(Math.max(beach, snowy), Math.max(gravel, dunes));
                    if (any <= 0 && !near(x, z)) continue;
                    BlockPos top = LandBlocks.ground(level, x, z);
                    double safe = shelter.at(x, top.getY(), z);
                    if (safe <= 0) continue;
                    double inland = coast.inland(x, z);
                    Land here = config.at(level.getBiome(top.above()));
                    if (!level.getFluidState(top).isEmpty()) {
                        // the shallows run on farther out than the beach itself is felt
                        double near = Math.max(Math.max(coast.near(Land.BEACH, x, z), coast.near(Land.SNOWY, x, z)), Math.max(coast.near(Land.GRAVEL, x, z), coast.near(Land.DUNES, x, z)));
                        if (top.getY() == sea - 1 && inland < 3) bed(x, z, inland, DuneField.smooth((near - 0.05) / 0.5) * safe, gravel > 0.5 * any, snowy > 0.5 * any);
                        continue;
                    }
                    BlockState s = level.getBlockState(top);
                    // beside a beach only the low ground takes its sand, not the hillside over it
                    if (!DryGroundFeature.ground(s) || here == null && top.getY() > sea + 2) continue;
                    double rise = Math.max(Math.max(dunes * sands.dunes(x, z, inland), gravel * sands.gravel(x, z, inland)), Math.max(beach, snowy) * sands.berm(x, z, inland));
                    int n = (int) Math.floor(rise * safe + 0.35);
                    boolean stones = gravel > Math.max(dunes, Math.max(beach, snowy)) || here == Land.GRAVEL;
                    if (here == null && n <= 0) continue;
                    if (s.is(Blocks.STONE) || s.is(BlockTags.BASE_STONE_OVERWORLD) && n < 1) continue;
                    if (n > 0 && LandBlocks.soil(s)) set(x, top.getY(), z, Blocks.DIRT);
                    int y = top.getY(), done = 0;
                    for (int k = 1; k <= Math.min(n, ShoreSand.MOST); k++) {
                        if (!gives(get(x, y + k, z))) break;
                        set(x, y + k, z, loose(x, z, inland, stones, here));
                        done = k;
                    }
                    if (done == 0 && (stones || here == Land.SNOWY) && s.is(BlockTags.SAND)) set(x, y, z, loose(x, z, inland, stones, here));
                    if (stones && done < 2) for (int k = 1; k <= 2; k++) if (get(x, y - k, z).is(BlockTags.SAND)) set(x, y - k, z, Blocks.GRAVEL);
                    LandBlocks.checkPlants(level, new BlockPos(x, y + done, z));
                }
            }
        }

        private boolean near(int x, int z) {
            for (Land l : new Land[]{Land.BEACH, Land.SNOWY, Land.GRAVEL, Land.DUNES}) if (coast.near(l, x, z) > 0.05) return true;
            return false;
        }

        double share(Land kind, int x, int z) { return coast.has(kind) ? DuneField.smooth((coast.near(kind, x, z) - 0.2) / 0.6) : 0; }

        Block loose(int x, int z, double inland, boolean stones, @Nullable Land here) {
            return CoastGroundFeature.loose(skin, x, z, inland < 6, stones, here);
        }

        /** The bed off a beach, raised so that it shelves away slowly. */
        void bed(int x, int z, double inland, double share, boolean stones, boolean snowy) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, sea - 1, z);
            while (p.getY() > level.getMinBuildHeight() && gives(level.getBlockState(p))) p.move(Direction.DOWN);
            int was = p.getY();
            double out = Math.max(0, -inland), deep = sands.shelf(x, z, out, stones) + 16 * (1 - share) + (out > 26 ? (out - 26) * 1.2 : 0);
            int to = sea - (int) Math.round(Math.max(2, deep));
            Block b = stones || snowy && skin.noise3(x / 15.0 + 70, 0, z / 15.0) > 0.1 ? Blocks.GRAVEL : Blocks.SAND;
            for (int y = was + 1; y <= to; y++) set(x, y, z, b);
            if (to <= was && share > 0.55 && was > sea - 14 && DryGroundFeature.ground(get(x, was, z))) set(x, was, z, b);
        }

        // ------------------------------------------------------------------------------------------ shared

        @Nullable
        SubBiomes.Site site(Land kind, int x, int z) {
            for (Region region : config.regions()) {
                if (region.land() != kind) continue;
                for (Holder<Biome> b : region.biomes()) {
                    SubBiomes.Site s = land.site(b, x, z);
                    if (s != null) return s;
                }
            }
            return null;
        }
    }

    /** What lies on a cliff's top: turf, moss or sand, or null for its bare rock. {@code turf} tells whether the grey ones have grass there. */
    @Nullable
    private static Block cover(CliffShape.Rock rock, Perlin skin, int x, int z, int fall, boolean turf, DoubleSupplier temperature) {
        return switch (rock) {
            case GREY, SNOWY -> turf ? Blocks.GRASS_BLOCK : null;
            case MOSSY -> !turf && fall > 2 ? null
                    : skin.noise3(x / 9.0 + 160, 0, z / 9.0) + 0.4 * skin.noise3(x / 3.5 + 160, 0, z / 3.5) > 0.16 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK;
            case RED -> sandy(skin, x, z, fall) ? Blocks.RED_SAND : null;
            case SUN -> {
                // grass by a savanna, thinning out to sand on the way to a desert
                double dry = DuneField.smooth((temperature.getAsDouble() - 0.4) / 0.13), patch = skin.noise3(x / 15.0 + 90, 0, z / 15.0) + 0.3 * skin.noise3(x / 5.0, 0, z / 5.0);
                yield turf && patch > 1.5 * dry - 0.75 ? Blocks.GRASS_BLOCK : sandy(skin, x, z, fall) ? Blocks.SAND : null;
            }
        };
    }

    /** Whether sand lies on a cliff's top: over most of its level ground, and never where it would show in a face. */
    private static boolean sandy(Perlin skin, int x, int z, int fall) {
        return fall <= 2 && skin.noise3(x / 18.0 + 210, 0, z / 18.0) + 0.3 * skin.noise3(x / 5.0 + 210, 0, z / 5.0) > (fall == 0 ? -0.3 : -0.08);
    }

    /** Whether grass lies on a rocky cliff's top {@code y} blocks over the sea: never on a rim or a ledge, from the sea those would be bands of brown soil. */
    private static boolean turf(Perlin skin, int x, int y, int z, int fall, boolean pillar) {
        if (fall > 4) return false;
        double salt = Math.max(0, 9 - y) * 0.09;
        return patch(skin, x, z) + (fall <= 1 ? 0.55 : fall <= 3 ? 0.3 : 0.05) - salt > (pillar ? 0.08 : 0);
    }

    private static double patch(Perlin skin, int x, int z) { return skin.noise3(x / 21.0, 0, z / 21.0) + 0.28 * skin.noise3(x / 6.0 + 40, 0, z / 6.0); }

    /** Natural ground a cliff may be cut from: rock, soil, loose ground, ores and the caves' own stones; nothing that was built. */
    static boolean natural(BlockState s) {
        return DryGroundFeature.ground(s) || s.is(CAVE_ROCK) || s.is(Tags.Blocks.ORES) || s.is(Tags.Blocks.STONE) || s.is(Tags.Blocks.SANDSTONE) || s.is(BlockTags.BASE_STONE_OVERWORLD)
                || s.is(ERBlocks.CHALK.get()) || s.is(ERBlocks.FLINTY_CHALK.get()) || s.is(Blocks.GRAVEL);
    }

    /** What gives way to raised ground: air, the sea, whatever grows, a slab Terrain Slabs laid. */
    static boolean gives(BlockState s) {
        return DryGroundFeature.gives(s) || s.getFluidState().is(FluidTags.WATER) || TerrainSlabsCompat.washable(s);
    }
}
