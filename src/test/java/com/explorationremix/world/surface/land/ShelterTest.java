package com.explorationremix.world.surface.land;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidPiece;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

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
        Shelter s = new Shelter(List.of(Shelter.room(piece)));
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
