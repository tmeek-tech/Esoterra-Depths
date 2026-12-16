package com.explorationremix.world.structure;

import com.explorationremix.registry.ERStructures;
import com.explorationremix.world.terrain.RuinTowns;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where the ruin sites' towns start (0.39.1, {@link RuinTowns}): one site to a cell of {@code spacing} chunks a side, its
 * towns in the chunks its layout picks. The set's exclusion zone (8 chunks round a village's start) is steered round
 * by the layout itself, rather than a town being struck out after it was laid out, so a site never loses a town to it
 * and leaves its roads leading nowhere. To the game it is a random spread, so {@code /locate} finds the nearest site's
 * main town.
 */
public final class RuinTownsPlacement extends RandomSpreadStructurePlacement {
    public static final Codec<RuinTownsPlacement> CODEC = RecordCodecBuilder.<RuinTownsPlacement>mapCodec(i -> placementCodec(i).and(i.group(
                    Codec.intRange(2 * RuinTowns.INSET + 4, 4096).fieldOf("spacing").forGetter(RuinTownsPlacement::spacing),
                    Codec.intRange(0, 4096).optionalFieldOf("separation", 0).forGetter(RuinTownsPlacement::separation),
                    RandomSpreadType.CODEC.optionalFieldOf("spread_type", RandomSpreadType.LINEAR).forGetter(RuinTownsPlacement::spreadType)))
            .apply(i, RuinTownsPlacement::new)).codec();

    private record Cell(long seed, int x, int z) {}

    /** The sites already laid out (the game asks about every chunk, so the same few cells over and over). */
    private final Map<Cell, RuinTowns.Site> sites = new ConcurrentHashMap<>();
    private volatile Avoider avoider;

    public RuinTownsPlacement(Vec3i locateOffset, FrequencyReductionMethod method, float frequency, int salt, Optional<ExclusionZone> exclusion,
                              int spacing, int separation, RandomSpreadType spread) {
        super(locateOffset, method, frequency, salt, exclusion, spacing, separation, spread);
    }

    /** The site of the cell holding a chunk. */
    public RuinTowns.Site site(long seed, int chunkX, int chunkZ) {
        Cell c = new Cell(seed, Math.floorDiv(chunkX, spacing()), Math.floorDiv(chunkZ, spacing()));
        RuinTowns.Site s = sites.get(c);
        if (s != null) return s;
        if (sites.size() > 4096) sites.clear();
        s = RuinTowns.layout(seed, salt(), spacing(), c.x, c.z, avoid(seed));
        sites.put(c, s);
        return s;
    }

    /** The site whose town starts in a chunk, or null. */
    @Nullable
    public RuinTowns.Site siteOf(long seed, int chunkX, int chunkZ) {
        RuinTowns.Site s = site(seed, chunkX, chunkZ);
        return s.town(chunkX, chunkZ) != null ? s : null;
    }

    /** The salt, for the commands. */
    public int saltValue() { return salt(); }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
        RuinTowns.Site s = site(seed, x, z);
        // a cell with no town: its corner, where none starts
        if (s.towns().isEmpty()) return new ChunkPos(s.cellX() * spacing(), s.cellZ() * spacing());
        RuinTowns.Town main = s.main();
        return new ChunkPos(main.chunkX(), main.chunkZ());
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int x, int z) {
        return siteOf(state.getLevelSeed(), x, z) != null;
    }

    @Override
    public StructurePlacementType<?> type() { return ERStructures.RUIN_TOWNS.get(); }

    // ================================================================================================ the villages

    /** The chunks the towns keep out of: within the exclusion zone's reach of a start of its set (a village's). */
    private RuinTowns.Avoid avoid(long seed) {
        Avoider a = avoider;
        if (a == null || a.seed != seed) avoider = a = new Avoider(seed, exclusionZone().orElse(null));
        return a;
    }

    /**
     * The exclusion zone as the layout can ask it without the world: where the other set spreads at random (villages
     * do), its start in each cell near a chunk, counted whether or not anything is built there, as the game counts it.
     */
    private static final class Avoider implements RuinTowns.Avoid {
        final long seed;
        @Nullable final RandomSpreadStructurePlacement other;
        final int range;

        Avoider(long seed, @Nullable ExclusionZone zone) {
            this.seed = seed;
            StructurePlacement p = zone != null && zone.otherSet().isBound() ? zone.otherSet().value().placement() : null;
            this.other = p instanceof RandomSpreadStructurePlacement spread && !(p instanceof RuinTownsPlacement) ? spread : null;
            this.range = zone != null ? zone.chunkCount() : 0;
        }

        @Override
        public boolean forbidden(int cx, int cz) {
            if (other == null) return false;
            int sp = other.spacing();
            for (int gx = Math.floorDiv(cx - range, sp); gx <= Math.floorDiv(cx + range, sp); gx++)
                for (int gz = Math.floorDiv(cz - range, sp); gz <= Math.floorDiv(cz + range, sp); gz++) {
                    ChunkPos p = other.getPotentialStructureChunk(seed, gx * sp, gz * sp);
                    if (Math.abs(p.x - cx) <= range && Math.abs(p.z - cz) <= range) return true;
                }
            return false;
        }
    }
}
