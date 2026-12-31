package com.explorationremix.world.structure;

import com.explorationremix.world.gen.FarGround;
import com.explorationremix.world.surface.land.DuneField;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureType;

import javax.annotation.Nullable;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.function.DoubleBinaryOperator;

/**
 * What this mod and one that builds towns while the land is made tell each other, so that the two meet without a seam (0.50.7, for the cities of
 * Esoterra: Spires).
 *
 * <p>The other mod tells where it builds ({@link #tell}). A town is too big to be found by its structure starts, and only its own mod knows how
 * its walls run. The features that shape the ground then leave it room as they do a temple, so dunes run out before the walls, and those that
 * only lay another block on top of the land go on right through it. A chunk of the town that stands already does not count as a cliff for the
 * chunk beside it.
 *
 * <p>In return it may ask what lies on top of our land at any place ({@link #tops}) and which way the wind blows ({@link #wind}), before any of it
 * is made.
 *
 * <p>Everything public here speaks in the game's and Java's own types, so the other mod can find it by name and needs no copy of this one to be built.
 */
public final class BuiltLand {
    private BuiltLand() {}

    /** A town near a place. Both are asked for a column's x and z. */
    public record Town(DoubleBinaryOperator outside, DoubleBinaryOperator ground) {
        /** How many blocks a column lies outside what the town builds on, less than nothing within it. */
        public double outside(int x, int z) { return outside.applyAsDouble(x, z); }

        /** The top block of the land itself there, as it lies under the town. */
        public int ground(int x, int z) { return (int) Math.floor(ground.applyAsDouble(x, z)); }
    }

    private record Teller(ResourceLocation structure, BiFunction<ServerLevel, BoundingBox, DoubleBinaryOperator[]> who) {}

    private static final List<Teller> TOLD = new CopyOnWriteArrayList<>();

    /**
     * For the mod that builds.
     *
     * @param structure the type of structure its towns are to the game: the boxes of that one's pieces no longer count, as the town itself is known
     * @param who       answers for a level and a box of columns (its heights mean nothing) with what makes a {@link Town} if one reaches into the box,
     *                  else null. The same answer every time, on any thread
     */
    public static void tell(ResourceLocation structure, BiFunction<ServerLevel, BoundingBox, DoubleBinaryOperator[]> who) { TOLD.add(new Teller(structure, who)); }

    /** Whether structures of a type are towns we were told of. */
    public static boolean told(StructureType<?> type) {
        if (TOLD.isEmpty()) return false;
        ResourceLocation id = BuiltInRegistries.STRUCTURE_TYPE.getKey(type);
        for (Teller t : TOLD) if (t.structure.equals(id)) return true;
        return false;
    }

    /** The town that reaches into a square of land, or null. */
    @Nullable
    public static Town near(ServerLevel level, int x0, int z0, int x1, int z1) {
        for (Teller t : TOLD) {
            DoubleBinaryOperator[] of = t.who.apply(level, new BoundingBox(x0, 0, z0, x1, 0, z1));
            if (of != null) return new Town(of[0], of[1]);
        }
        return null;
    }

    /** The town near the chunk a thread is at work on, which is asked for with every column that chunk looks at beyond its own edge. */
    private record Next(LevelReader level, long chunk, @Nullable Town town) {}

    private static final ThreadLocal<Next> NEXT = new ThreadLocal<>();

    /**
     * How high the land lies at a column of a chunk next to the one being made, if a town stands or will stand there: the land's own top block and not
     * its roofs, whichever of the two chunks was made first. Integer.MIN_VALUE where there is none, and in the chunk itself.
     */
    public static int beside(LevelReader level, int x, int z) {
        if (TOLD.isEmpty() || !(level instanceof WorldGenRegion region)) return Integer.MIN_VALUE;
        ChunkPos c = region.getCenter();
        if (x >> 4 == c.x && z >> 4 == c.z) return Integer.MIN_VALUE;
        Next n = NEXT.get();
        if (n == null || n.level != level || n.chunk != c.toLong())
            NEXT.set(n = new Next(level, c.toLong(), near(region.getLevel(), c.getMinBlockX() - 16, c.getMinBlockZ() - 16, c.getMaxBlockX() + 16, c.getMaxBlockZ() + 16)));
        return n.town == null || n.town.outside(x, z) > 3 ? Integer.MIN_VALUE : n.town.ground(x, z);
    }

    /**
     * For the mod that builds: what tells the block on top of the land at one column after another, with the bare rock, pavement and patches of soil that
     * our features lay on it, before anything grows there or snow falls. On a sea's floor it is that. Null for a level whose land is not ours. One thread at a time.
     */
    @Nullable
    public static BiFunction<Integer, Integer, BlockState> tops(ServerLevel level) {
        FarGround ground = FarGround.of(level);
        FarGround.Columns c = ground == null ? null : ground.columns();
        return c == null ? null : c::top;
    }

    /** For the mod that builds: the way the wind blows that heaped up our dunes, as a unit vector (x, z). */
    public static double[] wind(ServerLevel level) { return new DuneField(level.getSeed()).wind(); }

    /** The town that reaches into a square of land in a level being made, or null. */
    @Nullable
    public static Town near(WorldGenLevel level, int x0, int z0, int x1, int z1) { return TOLD.isEmpty() ? null : near(level.getLevel(), x0, z0, x1, z1); }
}
