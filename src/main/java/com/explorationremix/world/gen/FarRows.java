package com.explorationremix.world.gen;

import com.explorationremix.world.DeepWorld;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.dimension.DimensionType;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * The rows of height a chunk made only to be seen from far away is built in (0.45.7). Distant Horizons makes its far land
 * out of chunks of its own: generated on its threads by the world's generator, turned into its columns and thrown away,
 * never handed to the world. A deep world's chunk is 1,104 rows, and three quarters of its work lies in the layers below
 * the pack's floor, which nobody on the surface sees. So while Distant Horizons makes such chunks its thread names the
 * rows it wants ({@link #begin}, from mixin.compat.DhFarChunksMixin), and every new chunk made on that thread for the
 * deep overworld (mixin.ProtoChunkMixin) is generated, dressed and decorated in those rows alone. The rest stays empty.
 *
 * <p>The chunk itself keeps the world's whole height, so whatever works out a section from a height (the game, other
 * mods' features) still finds the right one; only {@link ChunkAccess#getHeightAccessorForGeneration} is narrower, which
 * the game already asks before it fills a chunk (it is how it upgrades old worlds). The world's own chunks are made on
 * other threads and never take rows.
 */
public final class FarRows implements LevelHeightAccessor {
    /** A chunk that may have been made with rows of its own. */
    public interface Owner {
        @Nullable FarRows er$farRows();
    }

    /** What a chunk's noise decides its fluids with, told that it belongs to the deep world though it starts higher. */
    public interface Fluids {
        void er$farRows();
    }

    /** Over the top of any world the game allows: rows up to here end where their world does. */
    public static final int TOP = DimensionType.MAX_Y + 1;

    private static final ThreadLocal<FarRows> CURRENT = new ThreadLocal<>();

    private final int min, max;

    /** The rows from {@code min} up to and without {@code max}, both on section boundaries. */
    public FarRows(int min, int max) {
        if (max <= min || Math.floorMod(min, 16) != 0 || Math.floorMod(max, 16) != 0) throw new IllegalArgumentException(min + ".." + max);
        this.min = min;
        this.max = max;
    }

    @Override
    public int getMinBuildHeight() { return min; }

    @Override
    public int getHeight() { return max - min; }

    @Override
    public int getMaxBuildHeight() { return max; }

    /** From here on, until {@link #end}, the new chunks this thread makes for the deep overworld hold only these rows. */
    public static void begin(@Nullable FarRows rows) {
        if (rows == null) CURRENT.remove();
        else CURRENT.set(rows);
    }

    public static void end() { CURRENT.remove(); }

    /** The rows a chunk being made right now for {@code level} should hold, or null for all of them. */
    @Nullable
    public static FarRows wanted(LevelHeightAccessor level) {
        FarRows r = CURRENT.get();
        if (r == null || !DeepWorld.installed()) return null;
        if (!(level instanceof ServerLevel s) || s.dimension() != Level.OVERWORLD || s.getMinBuildHeight() != DeepWorld.floorY()) return null;
        int top = s.getMaxBuildHeight();
        if (r.min <= s.getMinBuildHeight() && r.max >= top) return null;
        return r.max > top ? new FarRows(r.min, top) : r;
    }

    /** The rows {@code chunk} was made with, or null if it holds them all. */
    @Nullable
    public static FarRows of(@Nullable Object chunk) {
        return chunk instanceof Owner o ? o.er$farRows() : null;
    }

    public boolean holds(int y) { return y >= min && y < max; }

    /** Fills {@code biomes} with those in the rows of a chunk and of the eight round it, which the game asks for features. */
    public void biomesRound(Set<Holder<Biome>> biomes, LevelReader level, ChunkPos at) {
        biomes.clear();
        ChunkPos.rangeClosed(at, 1).forEach(p -> {
            ChunkAccess chunk = level.getChunk(p.x, p.z);
            LevelChunkSection[] sections = chunk.getSections();
            for (int i = 0; i < sections.length; i++) if (holds(chunk.getSectionYFromSectionIndex(i) << 4)) sections[i].getBiomes().getAll(biomes::add);
        });
    }

    /**
     * Gives the sections outside the rows a biome that no feature of the overworld belongs to. They are never filled, so
     * they would hold the game's stand-in (plains), whose features the chunk and its neighbours would then place; and a
     * feature that asks for the biome at the chunk's foot, as snow and ice do, still finds none of the surface's there,
     * as in a whole chunk.
     */
    public void leaveBare(ChunkAccess chunk, Climate.Sampler sampler) {
        Holder<Biome> none = DeepBiomes.none();
        if (none == null) return;
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            if (!holds(chunk.getSectionYFromSectionIndex(i) << 4)) sections[i].fillBiomesFromNoise((x, y, z, s) -> none, sampler, 0, 0, 0);
        }
    }
}
