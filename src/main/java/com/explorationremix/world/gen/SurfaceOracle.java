package com.explorationremix.world.gen;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.terrain.PerThread;
import com.explorationremix.world.terrain.Overhead;
import com.explorationremix.world.terrain.Rock;
import com.explorationremix.world.terrain.RootKind;
import com.explorationremix.world.terrain.Upper;
import com.explorationremix.world.surface.HeightBands;
import com.explorationremix.world.surface.LandLayout;
import com.explorationremix.world.surface.SubBiomes;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Answers "what is over this column?" from the pack's own noise, cheaply and the same way every time, on any thread:
 * the ground's height and the surface biome, per 4x4 column (the biome grid; density corners sit on the same grid).
 *
 * <p>The climate is sampled once per column at y 0. Depth falls by 1/128 per block in both vanilla's router and
 * Tectonic's ({@code 1 - y/128 + offset}), so {@code 128 * depth(0)} is the level where the pack puts its ground; the
 * pack's own final density, read at that level and a few blocks around it, finds the real ground where Tectonic's
 * jagged peaks, jungle pillars or roughness move it. The surface biome is the pack's biome for that climate with depth
 * 0, as vanilla's spawn finder asks it. All of it comes from a {@link RandomState} built from the pack's settings before
 * the deep world patched them, so the answer never includes our own carving, and outside a noise chunk its density
 * functions are plain, stateless functions of position.
 *
 * <p>The density is read the way the world's noise chunks read it in two respects. Flat caches are filled at y 0 on
 * the quart corner: outside a noise chunk a flat cache would pass the asked height through, and Tectonic flat-caches a
 * 3D noise (its mountain ridges), so on the peaks a point sample read another ridge field than the world builds and
 * put the ground up to 22 blocks too high (a Frost Fern Grotto then reached the top of a mountain). And for what must
 * stay under the ground in every block column of a 4x4 column (the plant caves), {@link #low} takes the ground at the
 * column's noise-cell corners, where the world's terrain is exactly the density, with straight lines between the
 * grid heights as the world interpolates them.
 *
 * <p>From 0.39.8 (the biome overhaul) the surface biome is the sub-biome that takes the pack's biome's place there
 * ({@link SubBiomes}), when the datapacks hold any: what the oracle tells the caves, ores and plants under a column is
 * what the world puts on it. The land it takes a part of stays at hand as the column's parent ({@link #parent}, {@link #land}):
 * the pack's own biome, or from 0.46.0 the land that the chart of {@link LandLayout} puts there.
 */
public final class SurfaceOracle implements Overhead, Upper.SurfaceProbe, LandPlan {
    /**
     * The 4x4 columns' table: 131072 of them, so the columns round the chunks being built (and the sea's reach round them,
     * 80 blocks) stay in it; at 65536 half of what spawn preparation asked for was worked out twice.
     */
    private static final int BITS = 17, SIZE = 1 << BITS;
    /** The noise-cell corners' table, each corner worked out once for four columns. */
    private static final int CORNER_BITS = 16;
    /** Each flat cache's per-thread table: 4096 quart columns, 64 x 64 of them (256 blocks across). */
    private static final int FLAT_BITS = 12;
    /** The parent lands' table, for the sub-biomes' edges and hidden sites (cheaper than a whole column: no ground). */
    private static final int LAND_BITS = 16;
    private static final TagKey<Biome> NO_RAVINES = tag("rootvaults/no_ravines");
    /** How a land's soil lies round a sinkhole (0.45.8, {@link #softRims}): slumped deep, or hardly at all; between in others. */
    private static final TagKey<Biome> RIMS_SOFT = tag("cave_rims/soft"), RIMS_SHEER = tag("cave_rims/sheer");
    private static final TagKey<Biome> PLAINS = tag("upper/plains"), DESERT = tag("upper/desert"), BADLANDS = tag("upper/badlands");
    /** The bare mountains, whose cliffs have caves in them, and the swamps, with their flooded sinkholes (0.45.9). */
    private static final TagKey<Biome> MOUNTAINS = tag("upper/mountains"), SWAMPS = tag("upper/swamps");
    /** The lands that tell of the caves under them (0.48.1): their ways in stay however the others gather. */
    private static final TagKey<Biome> TELLS = tag("upper/tells");
    private static final TagKey<Biome> DENSE_WOODS = tag("upper/dense_woods");
    /** The dry lands whose rock lies in painted layers (0.46.3, {@link com.explorationremix.world.terrain.PaintedRock}). */
    private static final TagKey<Biome> PAINTED_SAND = tag("upper/painted_sand"), PAINTED_RED = tag("upper/painted_red");
    /**
     * The rock lands: the surface biomes whose stone is another near the ground. The host rock round the caves under them
     * is that stone ({@code esoterra_depths:rock/<rock>}, the biome overhaul's shared tags, which Esoterra: Core reads
     * too; {@code upper/host/<rock>} until 0.39.8), or plain stone ({@code rock/stone}).
     */
    private static final Rock[] HOSTS = {Rock.GRANITE, Rock.DIORITE, Rock.ANDESITE, Rock.DEEPSLATE, Rock.BLACKSTONE, Rock.BASALT, Rock.TERRACOTTA,
            Rock.VERIDIUM};
    private static final TagKey<Biome>[] HOST_TAGS = hostTags();
    private static final TagKey<Biome> HOST_NONE = tag("rock/stone");
    /** Snowy biomes by name (groves, snowy slopes and peaks), whatever temperature the pack gives them. */
    private static final TagKey<Biome> SNOWY = TagKey.create(Registries.BIOME, new ResourceLocation("forge", "is_snowy"));
    /** Snow falls on biomes this cold or colder (vanilla's line between rain and snow, before any height adjustment). */
    private static final float SNOW_LINE = 0.15F;
    private static final EnumMap<RootKind, TagKey<Biome>> KIND_TAGS = new EnumMap<>(RootKind.class);

    static {
        for (RootKind k : RootKind.TAGGED) KIND_TAGS.put(k, tag("rootvaults/" + k.id));
    }

    /**
     * The climate as the pack's own sampler reads it, and the same functions with their flat caches shared with the
     * density's ({@link FlatCachesAtY0}): the same numbers at y 0, each flat part worked out once per quart column.
     */
    private final Climate.Sampler packSampler, sampler;
    private final DensityFunction density;
    /** The same as the blocks of a chunk are told it: what is worked out at the corners of the noise cells only runs straight between them (0.50.9). */
    private final DensityFunction blocks;
    private final BiomeSource source;
    @Nullable private final MultiNoiseBiomeSource multiNoise;
    private final int seaLevel, minY, maxY, cellW, cellH;
    private final boolean linearDepth;
    private final AtomicReferenceArray<Entry> cache = new AtomicReferenceArray<>(SIZE);
    private final AtomicReferenceArray<Corner> corners = new AtomicReferenceArray<>(1 << CORNER_BITS);
    private final ConcurrentHashMap<Holder<Biome>, Info> infos = new ConcurrentHashMap<>();
    private final AtomicReferenceArray<LandEntry> lands = new AtomicReferenceArray<>(1 << LAND_BITS);
    /** The sub-biomes, once {@link #setSubBiomes} gave them; null before, and in worlds without them. */
    @Nullable private volatile SubBiomes subs;
    /** Which land lies where; null where the pack's own table decides it. */
    @Nullable private volatile LandLayout.Chart chart;

    /**
     * One 4x4 column: its ground, the biome on it ({@code biome}: the sub-biome when one takes the land's place, else the land)
     * and the land ({@code parent}), and the climate's temperature parameter at y 0.
     */
    private record Entry(long key, Surface surface, int low, Holder<Biome> biome, Holder<Biome> parent, float temperature, @Nullable Rock host) {}

    /** The land over one 4x4 column and its temperature as in {@link Entry}, from its climate alone. */
    private record LandEntry(long key, Holder<Biome> land, float temperature) {}

    /** The ground in one noise-cell corner column. */
    private record Corner(long key, int ground) {}

    /** {@code host}: the pack's own stone under the biome (see {@link #HOSTS}), null to follow the cover; {@code noHost}: none. */
    private record Info(RootKind kind, boolean wet, boolean sea, boolean noRavine, Cover cover, boolean cold, @Nullable Rock host, boolean noHost,
                        float softRims, boolean boggy, boolean tells, boolean wooded, Paint paint) {}

    /**
     * @param pack   built from the pack's noise settings before the deep world changed them
     * @param source the overworld's biome source
     * @param cellW  the pack's noise cell width and height in blocks (4 and 8 for vanilla and Tectonic)
     */
    public SurfaceOracle(RandomState pack, BiomeSource source, int seaLevel, int minY, int maxY, int cellW, int cellH) {
        FlatCachesAtY0 flat = new FlatCachesAtY0();
        NoiseRouter r = pack.router();
        this.density = r.finalDensity().mapAll(flat);
        this.blocks = r.finalDensity().mapAll(flat.between(Math.max(4, cellW & ~3), Math.max(1, cellH)));
        this.packSampler = pack.sampler();
        this.sampler = new Climate.Sampler(r.temperature().mapAll(flat), r.vegetation().mapAll(flat), r.continents().mapAll(flat),
                r.erosion().mapAll(flat), r.depth().mapAll(flat), r.ridges().mapAll(flat), packSampler.spawnTarget());
        this.source = source;
        this.multiNoise = source instanceof MultiNoiseBiomeSource m ? m : null;
        this.seaLevel = seaLevel;
        this.minY = minY;
        this.maxY = maxY;
        this.cellW = Math.max(4, cellW & ~3);
        this.cellH = Math.max(1, cellH);
        this.linearDepth = checkDepth();
        ExplorationRemix.LOGGER.info("Surface oracle: depth {} linear in y, biomes {}, {} flat caches in the pack's terrain and climate, {} worked out",
                linearDepth ? "is" : "is NOT (scanning the density instead)",
                multiNoise != null ? "asked at depth 0" : "asked at the ground (not a multi-noise biome source)", flat.seen, flat.made.size());
    }

    @SuppressWarnings("unchecked")
    private static TagKey<Biome>[] hostTags() {
        TagKey<Biome>[] t = new TagKey[HOSTS.length];
        for (int i = 0; i < HOSTS.length; i++) t[i] = tag("rock/" + HOSTS[i].name().toLowerCase(java.util.Locale.ROOT));
        return t;
    }

    private static TagKey<Biome> tag(String path) {
        return TagKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, path));
    }

    /** True when the pack's depth falls by 1/128 per block below y 32 (vanilla and Tectonic both build it so). */
    private boolean checkDepth() {
        int[][] at = {{0, 0}, {400, -300}, {-750, 520}, {1200, 1900}};
        for (int[] p : at) {
            int qx = QuartPos.fromBlock(p[0]), qz = QuartPos.fromBlock(p[1]);
            double d0 = Climate.unquantizeCoord(packSampler.sample(qx, 0, qz).depth());
            double d1 = Climate.unquantizeCoord(packSampler.sample(qx, QuartPos.fromBlock(-64), qz).depth());
            if (Math.abs(d1 - d0 - 0.5) > 0.02) return false;
        }
        return true;
    }

    @Override
    public Surface at(int x, int z) { return entry(x >> 2, z >> 2).surface; }

    /**
     * The lowest ground of the 4x4 column over (x, z): the least of the grounds at the corners of the noise cell that
     * holds it. The world blends its terrain between those corners, so wherever all four corner columns are rock, so
     * is everything between them.
     */
    @Override
    public int low(int x, int z) { return entry(x >> 2, z >> 2).low; }

    @Override
    public int seaLevel() { return seaLevel; }

    @Override
    public Rock host(int x, int z) { return entry(x >> 2, z >> 2).host; }

    @Override
    public double softRims(int x, int z) { return infos.computeIfAbsent(biome(x, z), SurfaceOracle::classify).softRims; }

    @Override
    public boolean boggy(int x, int z) { return infos.computeIfAbsent(biome(x, z), SurfaceOracle::classify).boggy; }

    @Override
    public boolean tells(int x, int z) { return infos.computeIfAbsent(biome(x, z), SurfaceOracle::classify).tells; }

    @Override
    public boolean wooded(int x, int z) { return infos.computeIfAbsent(biome(x, z), SurfaceOracle::classify).wooded; }

    @Override
    public Paint paint(int x, int z) { return infos.computeIfAbsent(biome(x, z), SurfaceOracle::classify).paint; }

    /** The surface biome over a column: the sub-biome that takes the land's place there, else the land. */
    @Override
    public Holder<Biome> biome(int x, int z) { return entry(x >> 2, z >> 2).biome; }

    /**
     * The surface biome over a column whose ground is told to be at {@code y}: as {@link #biome(int, int)}, by the same rules,
     * without looking for the ground itself, which is nine tenths of the work (0.50.1). For land seen from afar, whose
     * columns stand {@code apart} blocks from each other, on straight lines between the few that were looked at: the lands
     * round it are those of the columns next to it, so that each is worked out once (0.50.2).
     */
    public Holder<Biome> biome(int x, int y, int z, int apart) {
        int qx = x >> 2, qz = z >> 2;
        if (multiNoise == null) return source.getNoiseBiome(qx, QuartPos.fromBlock(y), qz, packSampler);
        LandEntry e = landEntry(qx, qz);
        SubBiomes s = subs;
        return s == null ? e.land : s.resolve(e.land, QuartPos.toBlock(qx) + 2, QuartPos.toBlock(qz) + 2, y - seaLevel, e.temperature, round(Math.max(4, apart)));
    }

    /** The lands as columns {@code apart} blocks from each other tell them: each place has that of the nearest one. */
    public SubBiomes.Land round(int apart) {
        int half = apart / 2;
        return (x, z) -> land(x - 2 + half & -apart, z - 2 + half & -apart);
    }

    @Override
    public double edgeDepth(int x, int z) {
        SubBiomes s = subs;
        return s == null ? -1 : s.edgeDepth(parent(x, z), biome(x, z), x, z);
    }

    /** The land over a column, the parent of whatever sub-biome lies there: the chart's, or the pack's own biome without one. */
    public Holder<Biome> parent(int x, int z) { return entry(x >> 2, z >> 2).parent; }

    /** The climate's temperature parameter over a column at y 0, about -1 (frozen) to 1 (hot). */
    public float temperature(int x, int z) { return entry(x >> 2, z >> 2).temperature; }

    /**
     * The land over a column from its climate alone, without working out the ground: the sub-biomes' edges and hidden sites
     * ask it for many columns round each. Without a multi-noise biome source, the biome at sea level.
     */
    @Override
    public Holder<Biome> land(int x, int z) { return landEntry(x >> 2, z >> 2).land; }

    private LandEntry landEntry(int qx, int qz) {
        long key = ((long) qx << 32) ^ (qz & 0xffffffffL);
        LandEntry e = lands.get(landSlot(key));
        return e != null && e.key == key ? e : remember(qx, qz, sampler.sample(qx, 0, qz));
    }

    private static int landSlot(long key) { return (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - LAND_BITS)); }

    /** Keeps the land over a 4x4 column of this climate for {@link #land}. */
    private LandEntry remember(int qx, int qz, Climate.TargetPoint t) {
        long key = ((long) qx << 32) ^ (qz & 0xffffffffL);
        Holder<Biome> land = multiNoise != null ? landOf(t, qx, qz) : source.getNoiseBiome(qx, QuartPos.fromBlock(seaLevel), qz, packSampler);
        LandEntry e = new LandEntry(key, land, (float) Climate.unquantizeCoord(t.temperature()));
        lands.set(landSlot(key), e);
        return e;
    }

    /**
     * The pack's ground at a column, worked out without asking which biome lies on it: what the sub-biomes themselves may ask
     * while they place a site by its height (0.45.0). {@link #at} would ask them in turn.
     */
    public int packGround(int x, int z) {
        return linearDepth ? ground(x, z, levelOf(sampler.sample(QuartPos.fromBlock(x), 0, QuartPos.fromBlock(z)))) : scan(x, z);
    }

    /** The pack's ground at a column, for wide looks at the land: as {@link #packGround}, no biome is asked for it. */
    @Override
    public int level(int x, int z) { return packGround(x, z); }

    /** The climate over a column as the pack's own sampler reads it at y 0 (0.46.0: for measuring the land, {@code LandScan}). */
    public Climate.TargetPoint climate(int x, int z) { return sampler.sample(x >> 2, 0, z >> 2); }

    /** How high over the sea the pack puts its ground for a climate (see {@link #levelOf}). */
    public int levelAbove(Climate.TargetPoint t) { return levelOf(t) - seaLevel; }

    /**
     * The land over a 4x4 column of this climate: the one the chart puts there, or the pack's own biome without a chart and
     * wherever the pack puts a biome that the chart leaves alone.
     */
    private Holder<Biome> landOf(Climate.TargetPoint t, int qx, int qz) {
        Holder<Biome> pack = parentOf(t);
        LandLayout.Chart c = chart;
        if (c == null || !c.covers(pack)) return pack;
        double weird = Climate.unquantizeCoord(t.weirdness());
        LandLayout.Place place = LandLayout.Place.of(Climate.unquantizeCoord(t.continentalness()), Climate.unquantizeCoord(t.erosion()), weird);
        Holder<Biome> land = c.land(place, LandLayout.low(weird), airOf(c, t, qx, qz));
        return land != null ? land : pack;
    }

    private LandLayout.Air airOf(LandLayout.Chart c, Climate.TargetPoint t, int qx, int qz) {
        return c.air(QuartPos.toBlock(qx) + 2, QuartPos.toBlock(qz) + 2, Climate.unquantizeCoord(t.temperature()),
                Climate.unquantizeCoord(t.humidity()), levelAbove(t));
    }

    /**
     * The measures a column's land is read from (0.46.0), or null without a chart: what grows and lies in a land may go by
     * them, so that it changes little by little on the way to the next.
     */
    @Nullable
    public LandLayout.Air air(int x, int z) {
        LandLayout.Chart c = chart;
        int qx = x >> 2, qz = z >> 2;
        return c == null ? null : airOf(c, sampler.sample(qx, 0, qz), qx, qz);
    }

    /** The pack's biome for a climate sampled at y 0, asked at depth 0 as vanilla's spawn search asks it. */
    private Holder<Biome> parentOf(Climate.TargetPoint t) {
        return multiNoise.getNoiseBiome(new Climate.TargetPoint(t.temperature(), t.humidity(), t.continentalness(), t.erosion(), 0L, t.weirdness()));
    }

    /**
     * Gives the oracle the world's sub-biomes (biome overhaul) and the chart that lays out their parents (0.46.0; null for
     * the pack's own table). Only with a multi-noise biome source, whose answers they change
     * ({@code MultiNoiseBiomeSourceMixin}); before anything asks the oracle, as every column it worked out so far is forgotten.
     */
    public void setSubBiomes(@Nullable SubBiomes s, @Nullable LandLayout.Chart layout) {
        subs = multiNoise != null && s != null && !s.isEmpty() ? s : null;
        chart = subs != null ? layout : null;
        for (int i = 0; i < SIZE; i++) cache.set(i, null);
        for (int i = 0; i < 1 << LAND_BITS; i++) lands.set(i, null);
    }

    /** The sub-biomes the oracle follows, or null when there are none. */
    @Nullable
    public SubBiomes subBiomes() { return subs; }

    /** True when the oracle answers for this biome source (the overworld's). */
    public boolean isSourceOf(Object biomeSource) { return biomeSource == source; }

    /**
     * The biome that takes {@code b}'s place at a column, where the biome source put {@code b} (at any height): the
     * column's own when {@code b} is the land on its ground or one the chart covers, else the sub-biome of {@code b} that the
     * column's place and height band draw. {@code b} itself without sub-biomes, or when {@code b} has none.
     */
    public Holder<Biome> resolve(Holder<Biome> b, int x, int z) {
        SubBiomes s = subs;
        if (s == null) return b;
        LandLayout.Chart c = chart;
        boolean charted = c != null && c.covers(b);
        if (!charted && !s.splits(b)) return b;
        Entry e = entry(x >> 2, z >> 2);
        if (charted || b == e.parent) return e.biome;
        return s.resolve(b, x, z, e.surface.y() - seaLevel, e.temperature);
    }

    /** The height band of a column, from its ground and climate (biome overhaul). */
    @Override
    public HeightBands.Band band(int x, int z, HeightBands bands) {
        Entry e = entry(x >> 2, z >> 2);
        return bands.band(x, z, e.surface.y() - seaLevel, e.temperature);
    }

    /** For the upper set pieces: true over oceans, rivers and beaches. */
    @Override
    public boolean wet(int x, int z) { return at(x, z).wet(); }

    private Entry entry(int qx, int qz) {
        long key = ((long) qx << 32) ^ (qz & 0xffffffffL);
        int i = (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - BITS));
        Entry e = cache.get(i);
        if (e != null && e.key == key) return e;
        e = compute(qx, qz, key);
        cache.set(i, e);
        return e;
    }

    private Entry compute(int qx, int qz, long key) {
        int x = QuartPos.toBlock(qx) + 2, z = QuartPos.toBlock(qz) + 2;
        Climate.TargetPoint t = sampler.sample(qx, 0, qz);
        int y, low;
        if (linearDepth) {
            y = ground(x, z, levelOf(t));
            int x0 = Math.floorDiv(x, cellW) * cellW, z0 = Math.floorDiv(z, cellW) * cellW;
            low = Math.min(Math.min(corner(x0, z0), corner(x0 + cellW, z0)), Math.min(corner(x0, z0 + cellW), corner(x0 + cellW, z0 + cellW)));
        } else {
            y = scan(x, z);
            low = y;
        }
        Holder<Biome> parent = multiNoise != null ? landOf(t, qx, qz) : source.getNoiseBiome(qx, QuartPos.fromBlock(y), qz, packSampler);
        float temperature = (float) Climate.unquantizeCoord(t.temperature());
        SubBiomes subs = this.subs;
        // the sub-biome that takes the land's place here, if any: what lies on the ground, so what the caves follow
        Holder<Biome> b = subs != null ? subs.resolve(parent, x, z, y - seaLevel, temperature) : parent;
        Info info = infos.computeIfAbsent(b, SurfaceOracle::classify);
        boolean ravineOk = !info.wet && !info.noRavine && y >= seaLevel + 4;
        // Snow lies where the biome is snowy or cold at the ground's height: groves and high taigas too, whatever
        // temperature a pack gives them.
        boolean cold = info.cold || b.value().coldEnoughToSnow(new BlockPos(x, y + 1, z));
        Surface surface = new Surface(y, info.kind, info.wet, ravineOk, info.cover, cold, info.sea);
        // a sub-biome with no rock of its own keeps the rock of the land it lies in (0.39.9: Rootheave Wood in a flower
        // forest keeps the diorite under it), so the caves under the new lands keep their stone
        Info rock = info.host == null && !info.noHost && b != parent ? infos.computeIfAbsent(parent, SurfaceOracle::classify) : info;
        Rock host = rock.noHost || info.wet ? null : rock.host != null ? rock.host : Overhead.hostOf(surface);
        return new Entry(key, surface, Math.min(low, y), b, parent, temperature, host);
    }

    /** Where the pack puts its ground for a climate: 128 times its depth at y 0, kept inside the world. */
    private int levelOf(Climate.TargetPoint t) {
        int y0 = (int) Math.round(128.0 * Climate.unquantizeCoord(t.depth()));
        return Math.max(minY + 8, Math.min(maxY - 8, y0));
    }

    /** The ground in the noise-cell corner column at (x, z), cached: each corner serves four columns. */
    private int corner(int x, int z) { return corner(x, z, false); }

    private int corner(int x, int z, boolean land) {
        long key = ((long) x << 32) ^ (z & 0xffffffffL);
        int i = (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - CORNER_BITS));
        Corner c = corners.get(i);
        if (c != null && c.key == key) return c.ground;
        Climate.TargetPoint t = sampler.sample(QuartPos.fromBlock(x), 0, QuartPos.fromBlock(z));
        if (land) remember(QuartPos.fromBlock(x), QuartPos.fromBlock(z), t);
        int g = cornerGround(x, z, levelOf(t));
        corners.set(i, new Corner(key, g));
        return g;
    }

    /**
     * The top solid block of the pack's terrain in a noise-cell corner column, as the world builds it: the density at
     * the grid heights (minY plus whole cells), straight between them. From the grid height at or under y0, one cell at
     * a time: up while the next grid height is rock, or down to the first one that is (16 cells either way).
     */
    private int cornerGround(int x, int z, int y0) {
        int h = cellH, y = minY + Math.floorDiv(y0 - minY, h) * h;
        double d = packDensity(x, y, z), up;
        if (d > 0) {
            up = packDensity(x, y + h, z);
            for (int i = 0; i < 16 && up > 0 && y + 2 * h <= maxY; i++) {
                y += h;
                d = up;
                up = packDensity(x, y + h, z);
            }
            if (up > 0) return y + h;
        } else {
            up = d;
            for (int i = 0; ; i++) {
                if (i == 16 || y - h < minY) return y;
                d = packDensity(x, y - h, z);
                y -= h;
                if (d > 0) break;
                up = d;
            }
        }
        return Overhead.topBetween(y, h, d, up);
    }

    /**
     * The top solid block of the pack's terrain at a column as its chunk will build it: the noise is told at the corners of
     * the cells, and between them the ground runs nearly straight (0.50.2). {@link #packGround} asks the noise at the very
     * column, which is most of 2 blocks off that.
     */
    public int built(int x, int z) { return built(x, z, false); }

    /**
     * The same for land seen from afar, whose lands are asked for next: a corner's climate tells both, so they are kept for
     * {@link #biome(int, int, int, int)} ({@code land}, 0.50.3).
     */
    public int built(int x, int z, boolean land) {
        if (!linearDepth) return packGround(x, z);
        int dx = Math.floorMod(x, cellW), dz = Math.floorMod(z, cellW), x0 = x - dx, z0 = z - dz;
        double u = dx / (double) cellW, v = dz / (double) cellW;
        double near = dx == 0 ? corner(x0, z0, land) : Mth.lerp(u, corner(x0, z0, land), corner(x0 + cellW, z0, land));
        if (dz == 0) return (int) Math.round(near);
        double far = dx == 0 ? corner(x0, z0 + cellW, land) : Mth.lerp(u, corner(x0, z0 + cellW, land), corner(x0 + cellW, z0 + cellW, land));
        return (int) Math.round(Mth.lerp(v, near, far));
    }

    /**
     * The top solid block of the pack's terrain at a column just as its chunk has it, whatever cave of the pack's own opens there (0.50.9);
     * {@link #built} is a block off that at one column in twelve. This mod's own caves are not in it.
     */
    public int top(int x, int z) {
        if (!linearDepth) return packGround(x, z);
        int dx = Math.floorMod(x, cellW), dz = Math.floorMod(z, cellW), x0 = x - dx, z0 = z - dz, high = corner(x0, z0);
        if (dx > 0) high = Math.max(high, corner(x0 + cellW, z0));
        if (dz > 0) high = Math.max(high, corner(x0, z0 + cellW));
        if (dx > 0 && dz > 0) high = Math.max(high, corner(x0 + cellW, z0 + cellW));
        // (over the highest corner's ground there is none between them either)
        int from = minY + (Math.floorDiv(high - minY, cellH) + 1) * cellH;
        for (int y = from; y > from - 128 && y >= minY; y--) if (blocks.compute(new DensityFunction.SinglePointContext(x, y, z)) > 0) return y;
        return built(x, z);
    }

    /** The pack's own final density at a block: positive in rock, negative in its caves and in the open air. */
    @Override
    public double packDensity(int x, int y, int z) { return density.compute(new DensityFunction.SinglePointContext(x, y, z)); }

    /**
     * Turns every flat cache into {@link FlatAtY0}, as a noise chunk would fill it: one for each distinct function cached,
     * however many places in the pack's trees name it (Tectonic's splines read its continents, erosion and ridges in many
     * places, each its own copy once the tree is mapped), so each is worked out once per quart column rather than once
     * per place. The trees' parts compare by what they are, so equal parts made apart from each other share one.
     *
     * <p>And since 0.50.3 what the pack wants worked out once at a block is too ({@link OnceABlock}), and names and marks that
     * only stand for what is in them are left out, as a noise chunk leaves them out.
     */
    private static final class FlatCachesAtY0 implements DensityFunction.Visitor {
        private final Map<DensityFunction, FlatAtY0> made = new HashMap<>();
        private final Map<DensityFunction, OnceABlock> once = new HashMap<>();
        /** How many flat caches the mapped trees named. */
        int seen;

        @Override
        public DensityFunction apply(DensityFunction f) {
            if (f instanceof DensityFunctions.HolderHolder named) return named.function().value();
            if (!(f instanceof DensityFunctions.Marker m)) return f;
            return switch (m.type()) {
                case FlatCache -> {
                    seen++;
                    yield made.computeIfAbsent(m.wrapped(), FlatAtY0::new);
                }
                case CacheOnce -> once.computeIfAbsent(m.wrapped(), OnceABlock::new);
                default -> m.wrapped();
            };
        }

        /** The same, but what a noise chunk works out at the corners of its cells only is told between them as it tells it. */
        DensityFunction.Visitor between(int w, int h) {
            Map<DensityFunction, BetweenCorners> cells = new HashMap<>();
            int[] before = {seen};
            return f -> {
                if (f instanceof DensityFunctions.Marker m && m.type() == DensityFunctions.Marker.Type.Interpolated)
                    return cells.computeIfAbsent(m.wrapped(), k -> new BetweenCorners(k, w, h));
                DensityFunction to = apply(f);
                seen = before[0];
                return to;
            };
        }
    }

    /**
     * A part that several places in the pack's trees ask for at the same block, kept for the block asked last, per thread:
     * Tectonic's terrain stands in the formula of its caves again, with a 3D noise of up to forty octaves in it.
     */
    private static final class OnceABlock implements DensityFunction {
        /** What was asked last, and the answer. */
        private static final class Last {
            private int x = Integer.MIN_VALUE, y, z;
            private double value;
        }

        private final DensityFunction wrapped;
        private final PerThread<Last> last = PerThread.withInitial(Last::new);

        OnceABlock(DensityFunction wrapped) { this.wrapped = wrapped; }

        @Override
        public double compute(FunctionContext c) {
            int x = c.blockX(), y = c.blockY(), z = c.blockZ();
            Last l = last.get();
            if (l.x == x && l.y == y && l.z == z) return l.value;
            double v = wrapped.compute(c);
            l.x = x;
            l.y = y;
            l.z = z;
            return l.value = v;
        }

        @Override
        public void fillArray(double[] a, ContextProvider p) { p.fillAllDirectly(a, this); }

        @Override
        public DensityFunction mapAll(Visitor v) { return v.apply(new OnceABlock(wrapped.mapAll(v))); }

        @Override
        public double minValue() { return wrapped.minValue(); }

        @Override
        public double maxValue() { return wrapped.maxValue(); }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() { return KeyDispatchDataCodec.of(MapCodec.unit(this)); }
    }

    /**
     * A part that the world works out at the corners of its noise cells only, told at any block as a noise chunk tells it: straight between them,
     * up first, then along x, then along z. The corners are kept per thread.
     */
    private static final class BetweenCorners implements DensityFunction {
        private final DensityFunction wrapped;
        private final int w, h;
        private final PerThread<DensityTable> corners = PerThread.withInitial(() -> new DensityTable(FLAT_BITS));

        BetweenCorners(DensityFunction wrapped, int w, int h) {
            this.wrapped = wrapped;
            this.w = w;
            this.h = h;
        }

        private double corner(DensityTable t, int x, int y, int z) {
            long k = BlockPos.asLong(x, y, z);
            int i = (int) (k * 0x9E3779B97F4A7C15L >>> 64 - FLAT_BITS);
            if (t.key[i] == k) return t.value[i];
            double v = wrapped.compute(new SinglePointContext(x, y, z));
            t.key[i] = k;
            t.value[i] = v;
            return v;
        }

        private double edge(DensityTable t, double up, int x, int y, int z) {
            double low = corner(t, x, y, z);
            return up == 0 ? low : Mth.lerp(up, low, corner(t, x, y + h, z));
        }

        @Override
        public double compute(FunctionContext c) {
            int dx = Math.floorMod(c.blockX(), w), dy = Math.floorMod(c.blockY(), h), dz = Math.floorMod(c.blockZ(), w);
            int x = c.blockX() - dx, y = c.blockY() - dy, z = c.blockZ() - dz;
            double u = dy / (double) h, v = dx / (double) w;
            DensityTable t = corners.get();
            double near = edge(t, u, x, y, z);
            if (dx > 0) near = Mth.lerp(v, near, edge(t, u, x + w, y, z));
            if (dz == 0) return near;
            double far = edge(t, u, x, y, z + w);
            if (dx > 0) far = Mth.lerp(v, far, edge(t, u, x + w, y, z + w));
            return Mth.lerp(dz / (double) w, near, far);
        }

        @Override
        public void fillArray(double[] a, ContextProvider p) { p.fillAllDirectly(a, this); }

        @Override
        public DensityFunction mapAll(Visitor v) { return v.apply(new BetweenCorners(wrapped.mapAll(v), w, h)); }

        @Override
        public double minValue() { return wrapped.minValue(); }

        @Override
        public double maxValue() { return wrapped.maxValue(); }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() { return KeyDispatchDataCodec.of(MapCodec.unit(this)); }
    }

    /**
     * A flat cache read as {@code NoiseChunk.FlatCache} fills it: the wrapped function at y 0 on the quart corner of the
     * asked block, whatever height is asked. Kept per thread by quart column, as a noise chunk keeps it for its column:
     * the ground's few probes in a column, and the corner columns the next 4x4 columns share, read it once (the wrapped
     * parts are the pack's splines and its flat-cached ridge noise, most of what a probe costs). Safe on any thread;
     * never serialised.
     */
    private static final class FlatAtY0 implements DensityFunction {
        private final DensityFunction wrapped;
        private final PerThread<DensityTable> columns = PerThread.withInitial(() -> new DensityTable(FLAT_BITS));

        FlatAtY0(DensityFunction wrapped) { this.wrapped = wrapped; }

        @Override
        public double compute(FunctionContext c) {
            int x = c.blockX() & ~3, z = c.blockZ() & ~3;
            long k = DensityTable.columnKey(x, z);
            DensityTable t = columns.get();
            int i = t.slot(k);
            if (t.key[i] == k) return t.value[i];
            double v = wrapped.compute(new SinglePointContext(x, 0, z));
            t.key[i] = k;
            t.value[i] = v;
            return v;
        }

        @Override
        public void fillArray(double[] a, ContextProvider p) { p.fillAllDirectly(a, this); }

        @Override
        public DensityFunction mapAll(Visitor v) { return v.apply(new FlatAtY0(wrapped.mapAll(v))); }

        @Override
        public double minValue() { return wrapped.minValue(); }

        @Override
        public double maxValue() { return wrapped.maxValue(); }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() { return KeyDispatchDataCodec.of(MapCodec.unit(this)); }
    }

    private boolean solid(int x, int y, int z) { return packDensity(x, y, z) > 0.0; }

    /** The top solid block near y0: four-block steps up or down to where the terrain turns, then two halvings. */
    private int ground(int x, int z, int y0) {
        int y = y0;
        if (solid(x, y, z)) {
            for (int i = 0; i < 16 && y + 4 < maxY && solid(x, y + 4, z); i++) y += 4;
        } else {
            int i = 0;
            while (i++ < 16 && y - 4 > minY && !solid(x, y - 4, z)) y -= 4;
            y -= 4;
        }
        // The ground is now within y .. y + 3.
        if (solid(x, y + 2, z)) y += 2;
        if (solid(x, y + 1, z)) y += 1;
        return y;
    }

    /** Without a linear depth: from high up, eight-block steps down to the first solid block, then refined. */
    private int scan(int x, int z) {
        int y = Math.min(maxY - 8, 256);
        while (y > minY + 8 && !solid(x, y, z)) y -= 8;
        return ground(x, z, y);
    }

    private static Info classify(Holder<Biome> b) {
        boolean sea = b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_DEEP_OCEAN) || b.is(BiomeTags.IS_BEACH);
        boolean wet = sea || b.is(BiomeTags.IS_RIVER);
        RootKind kind = wet ? RootKind.NONE : kindOf(b);
        Cover cover = wet ? Cover.OTHER : kind.trees() ? Cover.FOREST : b.is(DESERT) ? Cover.DESERT : b.is(BADLANDS) ? Cover.BADLANDS
                : b.is(PLAINS) ? Cover.PLAINS : b.is(MOUNTAINS) ? Cover.MOUNTAIN : Cover.OTHER;
        Rock host = null;
        for (int i = 0; i < HOSTS.length && host == null; i++) if (b.is(HOST_TAGS[i])) host = HOSTS[i];
        float soft = b.is(RIMS_SHEER) ? 0.3F : b.is(RIMS_SOFT) ? 1 : 0.7F;
        Paint paint = b.is(PAINTED_RED) ? Paint.RED : b.is(PAINTED_SAND) ? Paint.SAND : Paint.NONE;
        return new Info(kind, wet, sea, b.is(NO_RAVINES), cover, snowy(b), host, b.is(HOST_NONE), soft, !wet && b.is(SWAMPS), b.is(TELLS), b.is(DENSE_WOODS), paint);
    }

    /**
     * Whether snow falls on a surface biome wherever it lies (taigas, groves, snowy and frozen biomes): the caves under it
     * are cold. (Higher up the land is colder still: see {@link #compute}.) The client's crickets ask it too (0.38.8).
     */
    public static boolean snowy(Holder<Biome> b) {
        return b.value().getBaseTemperature() <= SNOW_LINE || b.is(SNOWY);
    }

    /** The kind of trees a biome grows, by the {@code esoterra_depths:rootvaults/<kind>} biome tags. */
    public static RootKind kindOf(Holder<Biome> b) {
        for (RootKind k : RootKind.TAGGED) if (b.is(KIND_TAGS.get(k))) return k;
        return RootKind.NONE;
    }
}
