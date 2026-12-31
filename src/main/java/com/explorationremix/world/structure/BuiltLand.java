package com.explorationremix.world.structure;

import com.explorationremix.world.gen.FarGround;
import com.explorationremix.world.surface.land.DuneField;
import com.explorationremix.world.surface.land.FineSand;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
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

    /** A town near a place. All are asked for a column's x and z. */
    public record Town(DoubleBinaryOperator outside, DoubleBinaryOperator ground, DoubleBinaryOperator deep) {
        public Town(DoubleBinaryOperator outside, DoubleBinaryOperator ground) { this(outside, ground, (x, z) -> 0); }

        /** How many blocks a column lies outside what the town builds on, less than nothing within it. */
        public double outside(int x, int z) { return outside.applyAsDouble(x, z); }

        /** The top block of the land itself there, as it lies under the town. */
        public int ground(int x, int z) { return (int) Math.floor(ground.applyAsDouble(x, z)); }

        /** How deep it lies in sand (0.50.8), as a share of what a town in the middle of a desert does: 0 to 1. */
        public double sand() { return deep.applyAsDouble(0, 0); }
    }

    private record Teller(ResourceLocation structure, BiFunction<ServerLevel, BoundingBox, DoubleBinaryOperator[]> who) {}

    private static final List<Teller> TOLD = new CopyOnWriteArrayList<>();

    /**
     * For the mod that builds.
     *
     * @param structure the type of structure its towns are to the game: the boxes of that one's pieces no longer count, as the town itself is known
     * @param who       answers for a level and a box of columns (its heights mean nothing) with what makes a {@link Town} if one reaches into the box, two
     *                  of them or all three, else null. The same answer every time, on any thread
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
            if (of != null) return of.length > 2 ? new Town(of[0], of[1], of[2]) : new Town(of[0], of[1]);
        }
        return null;
    }

    /** The chunk whose features a thread lays, and the town near it, which is asked for once if one of them looks beyond the chunk's edge. */
    private static final class Next {
        final ServerLevel level;
        final ChunkPos chunk;
        boolean asked;
        @Nullable Town town;

        Next(ServerLevel level, ChunkPos chunk) {
            this.level = level;
            this.chunk = chunk;
        }
    }

    private static final ThreadLocal<Next> NEXT = new ThreadLocal<>();

    /** Told when a thread begins to lay the features of a chunk. The middle of its region does not say which: Distant Horizons lays those of nine in one. */
    public static void begins(WorldGenLevel level, ChunkPos chunk) { if (!TOLD.isEmpty()) NEXT.set(new Next(level.getLevel(), chunk)); }

    /** And when it is done with them. */
    public static void done() { if (!TOLD.isEmpty()) NEXT.remove(); }

    /**
     * How high the land lies at a column of a chunk next to the one whose features this thread lays, if a town stands or will stand there: the land's own
     * top block and not its roofs, whichever of the two chunks was made first. Integer.MIN_VALUE where there is none, and in the chunk itself.
     */
    public static int beside(int x, int z) {
        Next n = TOLD.isEmpty() ? null : NEXT.get();
        if (n == null || x >> 4 == n.chunk.x && z >> 4 == n.chunk.z) return Integer.MIN_VALUE;
        if (!n.asked) {
            n.town = near(n.level, n.chunk.getMinBlockX() - 16, n.chunk.getMinBlockZ() - 16, n.chunk.getMaxBlockX() + 16, n.chunk.getMaxBlockZ() + 16);
            n.asked = true;
        }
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

    /**
     * For the mod that builds (0.50.8): how far thin layers of sand will reach over the top block of a column, in blocks, in the chunk whose features
     * this thread lays. They are laid after everything else, so there is nothing to be seen of them yet.
     */
    public static double fine(int x, int z) { return FineSand.over(x, z); }

    /** The town that reaches into a square of land in a level being made, or null. */
    @Nullable
    public static Town near(WorldGenLevel level, int x0, int z0, int x1, int z1) { return TOLD.isEmpty() ? null : near(level.getLevel(), x0, z0, x1, z1); }
}
