package com.explorationremix.world.compat;

import com.explorationremix.world.surface.land.LaysGround;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.function.IntBinaryOperator;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.*;

/** How high the first rough far land stands ({@link RoughPiece}, 0.50.2). */
class RoughPieceTest {
    private static final int WIDTH = 64;

    private static int shown(RoughPiece p, int i, int j) { return p.ground()[p.corner(i, j)]; }

    /** Columns one block wide are the ground itself, wider ones as high as the highest of it, as finished land is once joined. */
    @Test
    void aColumnIsAsHighAsTheHighestGroundInIt() {
        IntBinaryOperator hill = (x, z) -> 100 + x / 4 - z / 8;
        for (int step = 1; step <= 64; step *= 2) {
            RoughPiece p = RoughPiece.of(-128, 256, step, WIDTH, hill);
            for (int j = 0; j < WIDTH; j++) for (int i = 0; i < WIDTH; i++) {
                int x = -128 + i * step, z = 256 + j * step, highest = Integer.MIN_VALUE;
                for (int a = 0; a <= (step == 1 ? 0 : step); a++) highest = Math.max(highest, hill.applyAsInt(x + a, z));
                assertEquals(highest, shown(p, i, j), 1, "step " + step + " column " + i + " " + j);
            }
        }
    }

    /** The last columns each way go on up the slope as all others do: Distant Horizons lays them as high as the ones before them. */
    @Test
    void theLastColumnsAreNoStep() {
        for (int step = 4; step <= 64; step *= 2) {
            RoughPiece p = RoughPiece.of(0, 0, step, WIDTH, (x, z) -> x / 4 + z / 4);
            for (int k = 1; k < WIDTH; k++) {
                assertEquals(step / 4, shown(p, k, 9) - shown(p, k - 1, 9), "step " + step + " column " + k);
                assertEquals(step / 4, shown(p, 9, k) - shown(p, 9, k - 1), "step " + step + " column " + k);
            }
        }
    }

    /** Pieces side by side know the same ground where they meet. */
    @Test
    void piecesMeet() {
        IntBinaryOperator land = (x, z) -> (int) (90 + 20 * Math.sin(x / 37.0) + 15 * Math.cos(z / 23.0));
        for (int step = 1; step <= 64; step *= 4) {
            RoughPiece west = RoughPiece.of(0, 0, step, WIDTH, land), east = RoughPiece.of(WIDTH * step, 0, step, WIDTH, land), south = RoughPiece.of(0, WIDTH * step, step, WIDTH, land);
            int n = WIDTH + 1;
            for (int k = 0; k < n; k++) {
                assertEquals(west.ground()[WIDTH + n * k], east.ground()[n * k], "step " + step + " row " + k);
                assertEquals(west.ground()[k + n * WIDTH], south.ground()[k], "step " + step + " column " + k);
            }
        }
    }

    /** What lies on a column is told at the place that tells its height, and flat land by the column's own first block. */
    @Test
    void thePlaceThatTellsAColumnIsItsHighest() {
        RoughPiece flat = RoughPiece.of(0, 0, 16, WIDTH, (x, z) -> 70);
        assertEquals(3 * 16, flat.x(flat.corner(3, 5)));
        assertEquals(5 * 16, flat.z(flat.corner(3, 5)));
        RoughPiece slope = RoughPiece.of(0, 0, 16, WIDTH, (x, z) -> 70 + x / 8 - z / 8);
        assertEquals(4 * 16, slope.x(slope.corner(3, 5)));
        assertEquals(5 * 16, slope.z(slope.corner(3, 5)));
        LaysGround.Column c = slope.column(1, slope.corner(3, 5));
        assertEquals(70 + 8 - 10 - 1, c.y());
        assertTrue(c.rise(16) > 0 && c.fall(16) > 0);
    }

    /** Wide pieces look for the ground at one corner in four, and once each. */
    @Test
    void widePiecesLookNoMoreThanTheyNeed() {
        for (int step = 1; step <= 64; step *= 2) {
            Set<Long> seen = new HashSet<>();
            int[] looks = {0};
            RoughPiece.of(0, 0, step, WIDTH, (x, z) -> {
                looks[0]++;
                seen.add((long) x << 32 | z);
                return 64;
            });
            assertEquals(step < RoughPiece.WIDE ? 65 * 65 : 33 * 33, looks[0], "step " + step);
            assertEquals(looks[0], seen.size(), "step " + step);
        }
    }

    /** A tree somewhere on a wide column stands on the slope between its corners, not on the height the column shows. */
    @Test
    void treesStandOnTheSlope() {
        IntBinaryOperator hill = (x, z) -> 100 + x / 4 - z / 8;
        for (int step = 1; step <= 64; step *= 2) {
            RoughPiece p = RoughPiece.of(0, 0, step, WIDTH, hill);
            for (int k = 0; k < 500; k++) {
                int x = k * 7919 % (WIDTH * step), z = k * 104729 % (WIDTH * step);
                assertEquals(hill.applyAsInt(x, z), p.at(x, z), 1, "step " + step + " block " + x + " " + z);
            }
        }
    }

    /**
     * A wide piece asks for its lands at one corner in four, once each, and between lands also at the corners along the border: each
     * column still gets the land of the corner that tells of it, wherever a border runs straight, lies at a height or is the shore.
     */
    @Test
    void theLandsAreAskedForWhereTheGroundWasLookedAt() {
        IntBinaryOperator hill = (x, z) -> (int) (75 + 40 * Math.sin(x / 210.0) + 30 * Math.cos(z / 170.0));
        for (int step = 1; step <= 64; step *= 2) {
            int s = step;
            RoughPiece flat = RoughPiece.of(0, 0, s, WIDTH, (x, z) -> 70), rolling = RoughPiece.of(0, 0, s, WIDTH, hill);
            assertEquals(s == 1 ? 64 * 64 : 33 * 33, asked(flat, c -> "meadow"), "step " + s);
            int along = asked(flat, c -> 2 * flat.x(c) + flat.z(c) < 81 * s ? "wood" : "meadow");
            assertTrue(s == 1 || along > 33 * 33 && along < 33 * 33 + 200, "step " + s + " asked " + along);
            asked(rolling, c -> rolling.ground()[c] < 63 ? "sea" : rolling.x(c) < 21 * s ? "wood" : "meadow");
        }
    }

    /** How often a piece asks for a land, once it has told them all: each as its column's corner has it, and no corner twice. */
    private static int asked(RoughPiece p, IntFunction<String> at) {
        Set<Integer> seen = new HashSet<>();
        String[] lands = p.lands(63, c -> {
            assertTrue(seen.add(c), "corner " + c + " asked twice");
            return at.apply(c);
        }, new String[WIDTH * WIDTH]);
        for (int j = 0; j < WIDTH; j++) for (int i = 0; i < WIDTH; i++) assertEquals(at.apply(p.corner(i, j)), lands[i + WIDTH * j], "step " + p.step() + " column " + i + " " + j);
        return seen.size();
    }
}
