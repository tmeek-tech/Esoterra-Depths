package com.explorationremix.devtools;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Overhead;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/**
 * {@code /depths seas}: the Root Vaults' tunnels (the warrens) against the sea ({@link UpperShapes#SEA_FAR}): they thin
 * out toward every ocean and beach, bending round short of it and coming back. Both read the shapes' own functions,
 * without making any chunk, but the ground they ask about is worked out from the pack's noise, slowly where nothing was
 * asked before, and the server stands still while they run (in the pack, fresh ground: 8 minutes for {@code find 600}).
 * <ul>
 *     <li>{@code find [radius]} (default 200, at most 1000): on a 4-block grid, the sea's columns, the land's near it and the land's
 *     further off, and how many of each the warrens open under now and would with the sea not kept off; the nearest
 *     shores where they ran on under the sea;</li>
 *     <li>{@code map <x> <z> [radius]} (default 200, at most 512): the ground round (x, z) from above, a pixel a block (the sea blue,
 *     rivers paler, the land grey by height), with the warrens' tunnels over it: white where they run now and ran before,
 *     violet where they ran before and no longer do, green where they run now and did not (their bends). Written under
 *     the server's folder, in remix_seas/.</li>
 * </ul>
 */
public final class SeaScan {
    private SeaScan() {}

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("seas")
                .then(Commands.literal("find").executes(c -> find(c, 200))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(16, 1000))
                                .executes(c -> find(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("map").then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer())
                        .executes(c -> map(c, IntegerArgumentType.getInteger(c, "x"), IntegerArgumentType.getInteger(c, "z"), 200))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(32, 512))
                                .executes(c -> map(c, IntegerArgumentType.getInteger(c, "x"), IntegerArgumentType.getInteger(c, "z"),
                                        IntegerArgumentType.getInteger(c, "radius")))))));
    }

    private static void say(CommandContext<CommandSourceStack> c, String s) {
        c.getSource().sendSuccess(() -> Component.literal(s), false);
    }

    /** The shapes as the world has them, or null (with a message) when they are off or do not keep off the sea. */
    private static UpperShapes shapes(CommandContext<CommandSourceStack> c) {
        UpperShapes s = DeepWorld.shapes();
        if (s == null) {
            c.getSource().sendFailure(Component.literal("The Upper Caves do not grow from noise in this world."));
            return null;
        }
        if (!s.keepOffSeas()) {
            c.getSource().sendFailure(Component.literal("The warrens are not kept off the sea in this world (upperCaves.keepOffSeas)."));
            return null;
        }
        return s;
    }

    /** The sea's columns, the land's near it and further off, under the warrens now and before (see the class notes). */
    private static int find(CommandContext<CommandSourceStack> c, int radius) {
        UpperShapes now = shapes(c);
        if (now == null) return 0;
        UpperShapes before = now.keepingSeas(false);
        Vec3 at = c.getSource().getPosition();
        int px = ((int) Math.floor(at.x)) & ~3, pz = ((int) Math.floor(at.z)) & ~3;
        long start = System.nanoTime();
        int n = 2 * (radius / 4) + 1;
        // per grid column: 0 outside the circle, else 1 + kind (0 sea, 1 land near the sea, 2 land further off), with the
        // footprints now and before in bits 4 and 5
        int[] cells = new int[n * n];
        IntStream.range(0, n).parallel().forEach(i -> {
            for (int j = 0; j < n; j++) {
                int dx = (i - n / 2) * 4, dz = (j - n / 2) * 4;
                if (dx * dx + dz * dz > radius * radius) continue;
                int x = px + dx, z = pz + dz;
                int kind = now.onSea(x, z) ? 0 : now.seaDist(x, z) < UpperShapes.SEA_FAR + 4 ? 1 : 2;
                int v = 1 + kind;
                if (now.warrenFootprint(x, z) != 0) v |= 16;
                if (before.warrenFootprint(x, z) != 0) v |= 32;
                cells[i * n + j] = v;
            }
        });
        long[][] count = new long[3][3];
        List<int[]> spots = new ArrayList<>();
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
            int v = cells[i * n + j];
            if (v == 0) continue;
            int kind = (v & 15) - 1;
            count[kind][0]++;
            if ((v & 16) != 0) count[kind][1]++;
            if ((v & 32) != 0) {
                count[kind][2]++;
                if (kind == 0) {
                    int x = px + (i - n / 2) * 4, z = pz + (j - n / 2) * 4;
                    boolean near = false;
                    for (int[] s : spots) if (Math.abs(s[0] - x) < 64 && Math.abs(s[1] - z) < 64) { near = true; s[2]++; break; }
                    if (!near) spots.add(new int[]{x, z, 1});
                }
            }
        }
        spots.sort((a, b) -> Long.compare((a[0] - px) * (long) (a[0] - px) + (a[1] - pz) * (long) (a[1] - pz),
                (b[0] - px) * (long) (b[0] - px) + (b[1] - pz) * (long) (b[1] - pz)));
        String[] names = {"the sea (oceans, beaches, drowned coasts)", "land within " + (int) (UpperShapes.SEA_FAR + 4) + " of it", "land further off"};
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "Within %d of %d %d, a column every 4 blocks (%.1f s): over the warrens' tunnels now / "
                + "with the sea not kept off", radius, px, pz, (System.nanoTime() - start) / 1e9));
        for (int k = 0; k < 3; k++)
            b.append(String.format(Locale.ROOT, "\n  %s: %d columns, %d / %d (%.1f%% / %.1f%%)", names[k], count[k][0], count[k][1], count[k][2],
                    100.0 * count[k][1] / Math.max(1, count[k][0]), 100.0 * count[k][2] / Math.max(1, count[k][0])));
        if (!spots.isEmpty()) {
            b.append("\nWhere they ran under the sea before (nearest first, columns):");
            for (int i = 0; i < Math.min(8, spots.size()); i++) b.append(String.format(Locale.ROOT, " %d %d (%d);", spots.get(i)[0], spots.get(i)[1], spots.get(i)[2]));
        }
        say(c, b.toString());
        return (int) Math.min(Integer.MAX_VALUE, count[0][1]);
    }

    /** The warrens round (x, z) from above, now against before (see the class notes). */
    private static int map(CommandContext<CommandSourceStack> c, int cx, int cz, int radius) {
        UpperShapes now = shapes(c);
        if (now == null) return 0;
        UpperShapes before = now.keepingSeas(false);
        Overhead o = now.overhead;
        int sea = o.seaLevel(), n = 2 * radius + 1;
        long start = System.nanoTime();
        int[] px = new int[n * n];
        IntStream.range(0, n).parallel().forEach(j -> {
            for (int i = 0; i < n; i++) {
                int x = cx - radius + i, z = cz - radius + j;
                Overhead.Surface s = o.at(x, z);
                boolean nowOpen = now.warrenFootprint(x, z) != 0, wasOpen = before.warrenFootprint(x, z) != 0;
                int rgb;
                if (nowOpen && wasOpen) rgb = 0xEBEBEB;
                else if (wasOpen) rgb = 0xB878E6;
                else if (nowOpen) rgb = 0x78DC8C;
                else if (now.onSea(x, z)) {
                    double t = Math.max(0, Math.min(1, (sea - s.y()) / 40.0));
                    rgb = mix(0x2E5AA0, 0x10235A, t);
                } else if (s.wet()) rgb = 0x5A8CC8;
                else {
                    double t = Math.max(0, Math.min(1, (s.y() - sea) / 90.0));
                    rgb = mix(0x4A5A44, 0xA8AE9C, t);
                }
                px[j * n + i] = rgb;
            }
        });
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, n, n, px, 0, n);
        File file = new File(c.getSource().getServer().getServerDirectory(), "remix_seas/seas_" + cx + "_" + cz + "_" + radius + ".png");
        try {
            BlockImages.write(img, file, 1);
        } catch (IOException e) {
            c.getSource().sendFailure(Component.literal("Could not write " + file + ": " + e.getMessage()));
            return 0;
        }
        double secs = (System.nanoTime() - start) / 1e9;
        c.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "Wrote %s (%.1f s): north up, a pixel a block", file.getPath(), secs))
                .withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) + t * (((b >> 16) & 255) - ((a >> 16) & 255)));
        int g = (int) Math.round(((a >> 8) & 255) + t * (((b >> 8) & 255) - ((a >> 8) & 255)));
        int bl = (int) Math.round((a & 255) + t * ((b & 255) - (a & 255)));
        return (r << 16) | (g << 8) | bl;
    }
}
