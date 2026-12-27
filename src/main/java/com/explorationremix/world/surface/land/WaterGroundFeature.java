package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.surface.SubBiomes;
import com.explorationremix.world.surface.land.SeaFloor.Sea;
import com.explorationremix.world.terrain.Hashing;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@code esoterra_depths:water_ground} (biome overhaul, Phase 6, 0.45.1): the ground under the rivers and the seas, shaped
 * before anything grows on it, one run a chunk over its own columns: the rivers' bars and reed shelves ({@link RiverShape}),
 * the seas' fields and reefs ({@link SeaFloor}) and the atolls ({@link AtollShape}).
 */
public final class WaterGroundFeature extends Feature<WaterGroundFeature.Config> {
    /** The rivers, by what lies along them; from 0.46.0 those of the badlands, the deserts, the savannas and the jungles too. */
    enum Stream { RIVER, ICY, REEDS, RED, SAND, SAVANNA, JUNGLE }

    public enum Water implements StringRepresentable {
        RIVER(Stream.RIVER, null), FROZEN_RIVER(Stream.ICY, null), REEDS(Stream.REEDS, null), RED_RIVER(Stream.RED, null), SAND_RIVER(Stream.SAND, null),
        SAVANNA_RIVER(Stream.SAVANNA, null), JUNGLE_RIVER(Stream.JUNGLE, null),
        MILD_SEA(null, Sea.MILD), COLD_SEA(null, Sea.COLD), FROZEN_SEA(null, Sea.FROZEN), LUKEWARM_SEA(null, Sea.LUKEWARM), WARM_SEA(null, Sea.WARM),
        ATOLL(null, Sea.WARM);

        @Nullable final Stream stream;
        @Nullable final Sea sea;

        Water(@Nullable Stream stream, @Nullable Sea sea) {
            this.stream = stream;
            this.sea = sea;
        }

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public record Region(HolderSet<Biome> biomes, Water water) {
        static final Codec<Region> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Region::biomes),
                StringRepresentable.fromEnum(Water::values).fieldOf("water").forGetter(Region::water)
        ).apply(i, Region::new));
    }

    public record Config(List<Region> regions) implements FeatureConfiguration {
        static final Codec<Config> CODEC = Region.CODEC.listOf().fieldOf("regions").xmap(Config::new, Config::regions).codec();

        @Nullable
        Water at(Holder<Biome> biome) {
            for (Region region : regions) if (region.biomes().contains(biome)) return region.water();
            return null;
        }

        @Nullable
        Stream stream(Holder<Biome> biome) {
            Water w = at(biome);
            return w == null ? null : w.stream;
        }
    }

    public WaterGroundFeature() { super(Config.CODEC); }

    private static final Map<Long, AtollShape> ATOLLS = new ConcurrentHashMap<>();
    static final int STREAMS = Stream.values().length;

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        if (oracle == null || !oracle.isSourceOf(ctx.chunkGenerator().getBiomeSource()) || oracle.subBiomes() == null) return false;
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        return shape(ctx.level(), ctx.config(), new PackLand.World(oracle, oracle.subBiomes()), Shelter.round(ctx.level(), x0, z0), x0, z0);
    }

    static boolean shape(WorldGenLevel level, Config config, PackLand land, Shelter shelter, int x0, int z0) {
        return new Work(level, config, land, shelter, x0, z0).run();
    }

    /** The atolls that may reach into a chunk. */
    static List<AtollShape> atolls(Config config, PackLand land, long seed, int x0, int z0) {
        List<AtollShape> out = new ArrayList<>();
        for (Region region : config.regions()) {
            if (region.water() != Water.ATOLL) continue;
            for (Holder<Biome> b : region.biomes()) {
                for (SubBiomes.Site s : land.sites(b, x0 + 8, z0 + 8, 200)) {
                    if (ATOLLS.size() > 32) ATOLLS.clear();
                    out.add(ATOLLS.computeIfAbsent(Hashing.mix(seed, 0xA7, s.x(), s.z()), k -> new AtollShape(seed, s.x(), s.z(), s.radius())));
                }
            }
        }
        return out;
    }

    private static final Stream[] KINDS = Stream.values();

    /** Which kind of river lies nearest to a column. */
    static Stream nearest(CoastChunk<Stream> river, double x, double z) {
        Stream best = Stream.RIVER;
        double most = river.near(best, x, z);
        for (Stream s : KINDS) {
            double near = river.near(s, x, z);
            if (near <= most) continue;
            most = near;
            best = s;
        }
        return best;
    }

    /** One chunk's run. */
    private static final class Work {
        final WorldGenLevel level;
        final Config config;
        final PackLand land;
        final Shelter shelter;
        final int x0, z0, sea;
        final long seed;
        boolean changed;

        Work(WorldGenLevel level, Config config, PackLand land, Shelter shelter, int x0, int z0) {
            this.level = level;
            this.config = config;
            this.land = land;
            this.shelter = shelter;
            this.x0 = x0;
            this.z0 = z0;
            sea = land.seaLevel();
            seed = level.getSeed();
        }

        boolean run() {
            CoastChunk<Stream> river = CoastChunk.of(land, x0, z0, STREAMS, config::stream);
            List<AtollShape> atolls = atolls(config, land, seed, x0, z0);
            SeaFloor floor = new SeaFloor(seed);
            List<CliffShape.Boulder> stranded = new ArrayList<>();
            RiverShape shape = new RiverShape(seed);
            if (river != null) {
                int q = RiverShape.STRANDED;
                for (int i = Math.floorDiv(x0, q) - 1; i <= Math.floorDiv(x0 + 15, q) + 1; i++) {
                    for (int j = Math.floorDiv(z0, q) - 1; j <= Math.floorDiv(z0 + 15, q) + 1; j++) {
                        CliffShape.Boulder b = shape.boulder(i, j, (x, z) -> -river.inland(x, z));
                        if (b != null && near(river, b.x(), b.z()) > 0.35) stranded.add(b);
                    }
                }
            }
            for (int x = x0; x < x0 + 16; x++) {
                for (int z = z0; z < z0 + 16; z++) {
                    BlockPos top = LandBlocks.ground(level, x, z);
                    double safe = shelter.at(x, top.getY(), z);
                    if (safe <= 0) continue;
                    int bed = top.getY();
                    boolean wet = !level.getFluidState(top).isEmpty();
                    if (wet) bed = bed(x, z);
                    Water water = config.at(level.getBiome(new BlockPos(x, Math.max(bed, sea - 2), z)));
                    if (wet && top.getY() == sea - 1 && water != null && water.sea != null) {
                        if (!atoll(atolls, floor, x, z, bed, safe)) floor(floor, water.sea, x, z, bed, safe);
                    } else if (river != null) stream(river, shape, stranded, x, z, top.getY(), bed, wet, safe);
                }
            }
            return changed;
        }

        BlockState get(int x, int y, int z) { return level.getBlockState(new BlockPos(x, y, z)); }

        void set(int x, int y, int z, Block b) {
            level.setBlock(new BlockPos(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS);
            changed = true;
        }

        /** The top block of a water column's bed. */
        int bed(int x, int z) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, sea - 1, z);
            while (p.getY() > level.getMinBuildHeight() && CoastGroundFeature.gives(level.getBlockState(p))) p.move(Direction.DOWN);
            return p.getY();
        }

        // ------------------------------------------------------------------------------------------ rivers

        double near(CoastChunk<Stream> river, double x, double z) { return river.near(nearest(river, x, z), x, z); }

        void stream(CoastChunk<Stream> river, RiverShape shape, List<CliffShape.Boulder> stranded, int x, int z, int top, int bed, boolean wet, double safe) {
            if (wet && top != sea - 1 || !wet && top > sea + 2) return;
            double near = near(river, x, z);
            if (near <= 0.1) return;
            double out = -river.inland(x, z), share = DuneField.smooth((near - 0.1) / 0.35) * safe, reeds = river.near(Stream.REEDS, x, z);
            Stream kind = nearest(river, x, z);
            // where the lands lie as the pack has them, one river runs through them all
            if (kind == Stream.RIVER && land.temperature(x, z) > 0.5) kind = Stream.SAND;
            BlockState s = get(x, bed, z);
            if (!DryGroundFeature.ground(s) && !s.is(Blocks.MUD) && !s.is(Blocks.CLAY)) return;
            // a bank of rock keeps its foot
            if (!wet && (s.is(BlockTags.BASE_STONE_OVERWORLD) || out < -9)) return;
            if (reeds >= near - 0.02 && reeds > 0.12) {
                if (!wet || out > 30) return;
                int to = sea + (int) Math.floor(shape.silt(x, z, Math.max(0, out) + 12 * (1 - share)));
                for (int y = bed + 1; y <= to; y++) set(x, y, z, y < to - 1 ? Blocks.DIRT : Blocks.MUD);
                if (to >= bed) set(x, bed, z, to == bed || to == bed + 1 ? Blocks.MUD : Blocks.DIRT);
                return;
            }
            double bar = shape.bar(x, z) * share;
            if (wet) {
                int to = (int) Math.floor(shape.barTop(x, z, out, bar)) + sea;
                Block b = shape.bed(x, z, kind);
                for (int y = bed + 1; y <= Math.min(to, sea); y++) set(x, y, z, b);
                // between the bars the bed is the same loose ground, a block deep
                if (to <= bed && share > 0.4) set(x, bed, z, b);
                int now = Math.max(bed, Math.min(to, sea));
                for (CliffShape.Boulder f : stranded) {
                    if (Math.hypot(x - f.x(), z - f.z()) > f.r()) continue;
                    for (int y = now + 1; y <= sea + 3; y++) if (f.holds(x, y - sea, z) && CoastGroundFeature.gives(get(x, y, z))) set(x, y, z, shape.stranded(f.rock(), kind));
                }
            } else if (bar > 0.35 && -out < 1.5 + 4.5 * bar && LandBlocks.soil(s) || bar > 0.35 && DryGroundFeature.sandy(s)) {
                set(x, top, z, shape.bed(x, z, kind));
                LandBlocks.checkPlants(level, new BlockPos(x, top, z));
            }
        }

        // ------------------------------------------------------------------------------------------ seas

        /** The bed's fields, and the reefs on it: nothing in a beach's shallows, which have their own sand. */
        void floor(SeaFloor floor, Sea kind, int x, int z, int bed, double safe) {
            int deep = sea - 1 - bed;
            if (deep < 5 || deep > 110) return;
            BlockState s = get(x, bed, z);
            if (!DryGroundFeature.ground(s) && !s.is(Blocks.CLAY) && !s.is(Blocks.MUD)) return;
            double open = DuneField.smooth((deep - 5) / 5.0) * safe, reef = floor.reef(x, z, kind) * open;
            int n = (int) Math.min(deep - SeaFloor.UNDER, Math.round(floor.rise(x, z, reef)));
            if (reef > 0.35 && n > 0) {
                int colony = kind.coral() ? floor.colony(x, z, kind) : -1;
                for (int k = 0; k <= n; k++) set(x, bed + k, z, k == n && colony >= 0 ? CORAL[colony] : floor.rock(x, bed + k, z, kind));
                return;
            }
            // whole rock that shows in a cliff under water stays rock
            if (s.is(BlockTags.BASE_STONE_OVERWORLD) && steep(x, z, bed)) return;
            Block b = floor.loose(x, z, kind);
            set(x, bed, z, b);
            if (DryGroundFeature.ground(get(x, bed - 1, z))) set(x, bed - 1, z, b);
        }

        boolean steep(int x, int z, int bed) {
            for (Direction d : Direction.Plane.HORIZONTAL) if (CoastGroundFeature.gives(get(x + d.getStepX(), bed - 2, z + d.getStepZ()))) return true;
            return false;
        }

        /** Builds up a column of an atoll from the sea's bed; false where none reaches, or only its foot under the bed. */
        boolean atoll(List<AtollShape> atolls, SeaFloor floor, int x, int z, int bed, double safe) {
            for (AtollShape a : atolls) {
                double t = a.top(x, z);
                if (t == AtollShape.NONE) continue;
                int to = sea + (int) Math.floor(t * safe + (bed - sea) * (1 - safe));
                if (to <= bed) return false;
                boolean sandy = a.sandy(x, z, t);
                int colony = sandy || to >= sea - 1 ? -1 : floor.colony(x, z, Sea.WARM);
                for (int y = bed; y <= to; y++) {
                    Block b;
                    if (sandy) b = y > to - 4 && y > bed ? Blocks.SAND : Blocks.SANDSTONE;
                    else if (y > to - 3 && colony >= 0) b = CORAL[colony];
                    else b = y == to ? floor.rock(x, y, z, Sea.WARM) : Blocks.SANDSTONE;
                    set(x, y, z, b);
                }
                return true;
            }
            return false;
        }
    }

    /** The five living corals, as {@link SeaFloor#colony} counts them. */
    static final Block[] CORAL = {Blocks.TUBE_CORAL_BLOCK, Blocks.BRAIN_CORAL_BLOCK, Blocks.BUBBLE_CORAL_BLOCK, Blocks.FIRE_CORAL_BLOCK, Blocks.HORN_CORAL_BLOCK};
}
