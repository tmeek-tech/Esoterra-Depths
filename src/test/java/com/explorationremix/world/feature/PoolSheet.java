package com.explorationremix.world.feature;

import com.explorationremix.world.terrain.Hashing;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * Draws lava pools from above, block by block, on a flat basalt floor (0.30.1): the old stamp, the disc of radius 5 every
 * pool of the Galleries shared, beside pools drawn by {@link PoolShape} from the Galleries' sizes. A tool for pictures,
 * not a test: {@code java -cp build/classes/java/main:build/classes/java/test com.explorationremix.world.feature.PoolSheet
 * out.png [least most [seed]]}.
 */
public final class PoolSheet {
    static final int PX = 9, CELL = 33, COLS = 8, ROWS = 5, LABEL = 34;

    public static void main(String[] args) throws IOException {
        String out = args.length > 0 ? args[0] : "pool-sheet.png";
        int least = args.length > 2 ? Integer.parseInt(args[1]) : 2, most = args.length > 2 ? Integer.parseInt(args[2]) : 9;
        long seed = args.length > 3 ? Long.parseLong(args[3]) : 20261201L;
        int w = (COLS + 1) * CELL * PX + 3 * PX, h = ROWS * CELL * PX + LABEL;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(24, 22, 22));
        g.fillRect(0, 0, w, h);
        // the floor, block by block
        for (int bz = 0; bz < (h - LABEL) / PX; bz++)
            for (int bx = 0; bx < w / PX; bx++) block(img, bx * PX, LABEL + bz * PX, floorColour(bx, bz), bx, bz, false);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
        g.setColor(new Color(235, 230, 225));
        g.drawString("Before: every pool the same", 10, 25);
        g.drawString("After: each pool its own shape and size", CELL * PX + 3 * PX + 10, 25);
        // a divider
        g.setColor(new Color(24, 22, 22));
        g.fillRect(CELL * PX, LABEL, 3 * PX, h - LABEL);
        // before: the old stamp, one per row
        PoolShape.Layout old = discLayout(5);
        for (int row = 0; row < ROWS; row++) draw(img, old, CELL / 2, row * CELL + CELL / 2, 0);
        // after
        int n = 0;
        for (int row = 0; row < ROWS; row++)
            for (int col = 0; col < COLS; col++) {
                PoolShape s = PoolShape.organic(Hashing.mix(seed, row, col, 0x51), least, most);
                draw(img, s.lay((dx, dz) -> true), (col + 1) * CELL + 3 + CELL / 2, row * CELL + CELL / 2, 0);
                n++;
            }
        g.dispose();
        ImageIO.write(img, "png", new File(out));
        System.out.println("PoolSheet: " + n + " pools to " + out);
    }

    /** The old pool: the disc of radius r with its edge for a rim (TerracePoolsFeature's disc outline). */
    static PoolShape.Layout discLayout(int r) {
        PoolShape d = PoolShape.disc(r);
        int side = 2 * (r + 1) + 1;
        byte[] cell = new byte[side * side];
        boolean[] fluid = new boolean[side * side];
        int n = 0;
        for (int dz = -r; dz <= r; dz++)
            for (int dx = -r; dx <= r; dx++) {
                if (!d.in(dx, dz)) continue;
                int i = (dz + r + 1) * side + dx + r + 1;
                cell[i] = PoolShape.Layout.POOL;
                if (d.in(dx + 1, dz) && d.in(dx - 1, dz) && d.in(dx, dz + 1) && d.in(dx, dz - 1)) { fluid[i] = true; n++; }
            }
        return new PoolShape.Layout(r + 1, cell, fluid, side * side, n, 0, 0, r);
    }

    /** Draws a laid pool with its origin at block (cx, cz) of the picture's floor. */
    static void draw(BufferedImage img, PoolShape.Layout l, int cx, int cz, int unused) {
        int side = 2 * l.r + 1;
        for (int z = 0; z < side; z++)
            for (int x = 0; x < side; x++) {
                int i = z * side + x;
                if (l.cell[i] != PoolShape.Layout.POOL) continue;
                int bx = cx + x - l.r, bz = cz + z - l.r;
                int px = bx * PX, pz = LABEL + bz * PX;
                if (px < 0 || pz < LABEL || px + PX > img.getWidth() || pz + PX > img.getHeight()) continue;
                block(img, px, pz, l.fluid[i] ? lavaColour(bx, bz) : rimColour(bx, bz), bx, bz, l.fluid[i]);
            }
    }

    static int floorColour(int x, int z) {
        double v = Hashing.unit(Hashing.mix(7, x, z, 1));
        int base = 58 + (int) (v * 12);
        return rgb(base + 4, base, base - 2);
    }

    static int rimColour(int x, int z) {
        double v = Hashing.unit(Hashing.mix(9, x, z, 2));
        int base = 74 + (int) (v * 10);
        return rgb(base, base, base + 2);
    }

    static int lavaColour(int x, int z) {
        double v = Hashing.unit(Hashing.mix(11, x, z, 3));
        return rgb(232 + (int) (v * 18), 98 + (int) (v * 40), 12 + (int) (v * 14));
    }

    /** One block: its colour with a little texture, and a darker line along its north and west sides. */
    static void block(BufferedImage img, int px, int pz, int c, int bx, int bz, boolean lava) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        for (int j = 0; j < PX; j++)
            for (int i = 0; i < PX; i++) {
                double t = Hashing.unit(Hashing.mix(bx * 31L + i, bz * 31L + j, 5, lava ? 9 : 4));
                double k = lava ? 0.88 + 0.24 * t : 0.9 + 0.2 * t;
                if (i == 0 || j == 0) k *= lava ? 0.93 : 0.82;
                img.setRGB(px + i, pz + j, rgb((int) (r * k), (int) (g * k), (int) (b * k)));
            }
    }

    static int rgb(int r, int g, int b) {
        return Math.max(0, Math.min(255, r)) << 16 | Math.max(0, Math.min(255, g)) << 8 | Math.max(0, Math.min(255, b));
    }

    private PoolSheet() {}
}
