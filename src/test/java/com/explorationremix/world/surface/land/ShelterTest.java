package com.explorationremix.world.surface.land;

import com.explorationremix.world.structure.BuiltLand;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidPiece;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.DoubleBinaryOperator;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What is built on the land keeps the dunes off for every chunk alike, whichever is made first (0.49.5): a temple in a high desert learns its height
 * only once it is built, and until then the chunks beside it raised their dunes in full, up to a sheer wall of sand right through it.
 */
class ShelterTest {
    /** The land's height at the temple, far over the 64 the game puts it at first. */
    private static final int HIGH = 120;

    @BeforeAll
    static void vanillasPieces() {
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError e) {
            // Its last step, Forge's network, needs the mod loader, which no test has; the registries it began with are filled.
        }
    }

    private static double[] round(StructurePiece piece) {
        Shelter s = new Shelter(List.of(Shelter.room(piece)), null);
        double[] all = new double[60];
        for (int k = 0; k < all.length; k++) all[k] = s.at(piece.getBoundingBox().minX() - k, HIGH, piece.getBoundingBox().minZ() + 5);
        return all;
    }

    @Test
    void aTempleKeepsTheDunesOffBeforeItIsBuiltAsItDoesAfter() {
        StructurePiece temple = new DesertPyramidPiece(RandomSource.create(1), 160, -320);
        double[] before = round(temple);
        temple.move(0, HIGH - 2 - temple.getBoundingBox().minY(), 0);
        assertArrayEquals(before, round(temple), "the same for a chunk made before it was built and one made after");
        assertEquals(0, before[0], "no dune beside the temple");
        assertEquals(0, before[5]);
        assertEquals(1, before[28], "and its own height a little way off");
        for (int k = 1; k < before.length; k++) assertTrue(before[k] - before[k - 1] < 0.1 && before[k] >= before[k - 1], "it rises in a gentle slope: " + k);
    }

    @Test
    void whatLiesDeepInTheRockKeepsNoDuneOff() {
        assertEquals(1, round(deep(60))[0]);
        assertEquals(0, round(deep(HIGH - 5))[0], "but what stands on the ground does");
    }

    /** A town of another mod's (0.50.7), round, its walls 100 blocks from the middle at 0 0. */
    private static final BuiltLand.Town TOWN = new BuiltLand.Town((x, z) -> Math.hypot(x, z) - 100, (x, z) -> 70.9);

    @Test
    void theLandTakesItsOwnShapeAgainOutsideATown() {
        Shelter s = new Shelter(List.of(), TOWN);
        for (int y : new int[]{60, HIGH, 250}) {
            assertEquals(0, s.at(0, y, 0), "no dune in its streets, however high");
            assertEquals(0, s.at(105, y, 0), "nor at its walls");
            assertEquals(1, s.at(128, y, 0), "and the land's own shape a little way off");
        }
        for (int x = 105; x < 128; x++) assertTrue(s.at(x + 1, 70, 0) >= s.at(x, 70, 0) && s.at(x + 1, 70, 0) - s.at(x, 70, 0) < 0.1, "it rises in a gentle slope: " + x);
    }

    @Test
    void whatOnlyLiesOnTheLandGoesOnThroughATown() {
        Shelter s = new Shelter(List.of(), TOWN);
        assertTrue(s.town(0, 0) && s.town(100, 0) && s.town(127, 0));
        assertFalse(s.town(128, 0));
        assertFalse(new Shelter(List.of(), null).town(0, 0));
        assertEquals(1, new Shelter(List.of(), null).at(0, HIGH, 0), "without a town nothing is held back");
        assertEquals(70, TOWN.ground(3, 4), "the land's top block is a whole number");
    }

    /** The other mod finds these by name: they may not change their shape. */
    @Test
    void anotherModFindsUsByName() throws Exception {
        Class<?> b = Class.forName("com.explorationremix.world.structure.BuiltLand");
        assertSame(void.class, b.getMethod("tell", ResourceLocation.class, BiFunction.class).getReturnType());
        assertSame(BiFunction.class, b.getMethod("tops", ServerLevel.class).getReturnType());
        assertSame(double[].class, b.getMethod("wind", ServerLevel.class).getReturnType());
        assertSame(double.class, b.getMethod("fine", int.class, int.class).getReturnType());
    }

    @Test
    void aTownWeWereToldOfIsNoStructureAmongOthers() {
        assertFalse(BuiltLand.told(StructureType.JIGSAW));
        // null for every place, so nothing else that runs in this JVM meets a town
        BuiltLand.tell(new ResourceLocation("minecraft", "jigsaw"), (level, box) -> null);
        assertTrue(BuiltLand.told(StructureType.JIGSAW));
        assertFalse(BuiltLand.told(StructureType.DESERT_PYRAMID));
        assertNull(BuiltLand.near((ServerLevel) null, 0, 0, 15, 15));
    }

    /** Spires from before 0.4.0 gives two answers for a city, and later ones a third: how deep in sand it lies (0.50.8). */
    @Test
    void aTownTellsHowDeepInSandItLiesIfItKnows() {
        DoubleBinaryOperator out = (x, z) -> 3, high = (x, z) -> 70.5, deep = (x, z) -> 0.62;
        // at the world's end, where nothing else that runs in this JVM looks
        int two = 29_000_000, three = 29_001_000;
        BuiltLand.tell(new ResourceLocation("minecraft", "swamp_hut"),
                (level, box) -> box.minX() == two ? new DoubleBinaryOperator[]{out, high} : box.minX() == three ? new DoubleBinaryOperator[]{out, high, deep} : null);
        BuiltLand.Town old = BuiltLand.near((ServerLevel) null, two, 0, two + 15, 15), now = BuiltLand.near((ServerLevel) null, three, 0, three + 15, 15);
        assertEquals(3, old.outside(0, 0));
        assertEquals(70, old.ground(0, 0));
        assertEquals(0, old.sand());
        assertEquals(0.62, now.sand());
    }

    /** A piece whose height is known from the start. */
    private static StructurePiece deep(int y) {
        return new StructurePiece(StructurePieceType.MINE_SHAFT_ROOM, 0, new BoundingBox(160, y, -320, 170, y + 5, -310)) {
            @Override
            protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {}

            @Override
            public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pos) {}
        };
    }
}
