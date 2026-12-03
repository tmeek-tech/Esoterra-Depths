package com.explorationremix.devtools;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.DeepBiomes;
import com.explorationremix.world.terrain.RiverField;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * {@code /depths rivers}: Tectonic's underground rivers against the Upper Caves' noise shapes ({@link RiverField},
 * {@link UpperShapes#RIVER_KEEP}): sealed off from a river's water, open into its air over the water line.
 * <ul>
 *     <li>{@code find [radius]} (default 600): where the shapes would run through a river, without making any chunk:
 *     columns on a 4-block grid where the river is surely open and a shape would be open as well if it ran on through
 *     it, grouped into places 40 or more blocks apart, nearest first;</li>
 *     <li>{@code scan [radius]} (chunks, default 6): in the loaded chunks, the river's open space and what is in it under
 *     its water line (water, dry air, rock) and over it, our open space in it on each side of the water line and the
 *     places where it opens into a river over it (ways in), our open space under the water line by its distance from the
 *     river, the biomes in the river (our shapes', the plant caves', the most common), glow lichen in it, Tectonic's river
 *     lanterns in our caves, the plant caves' open space near the rivers by its distance from them, and the lush caves'
 *     plants in the rivers and in their walls;</li>
 *     <li>{@code at <x> <y> <z>}: one column from 8 over y to 8 under it, as the world has it and as the shapes and the
 *     river field read it.</li>
 * </ul>
 * The scans count the same in worlds made with the shapes kept off the rivers and without ({@code keepOffRivers}).
 */
public final class RiverScan {
    private RiverScan() {}

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("rivers")
                .then(Commands.literal("find").executes(c -> find(c, 600))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(16, 4000))
                                .executes(c -> find(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("scan").executes(c -> scan(c, 6))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 32))
                                .executes(c -> scan(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("at").then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("y", IntegerArgumentType.integer())
                        .then(Commands.argument("z", IntegerArgumentType.integer()).executes(c -> at(c, IntegerArgumentType.getInteger(c, "x"),
                                IntegerArgumentType.getInteger(c, "y"), IntegerArgumentType.getInteger(c, "z")))))));
    }

    private static RiverField field(CommandContext<CommandSourceStack> c, UpperShapes shapes) {
        if (shapes == null) {
            c.getSource().sendFailure(Component.literal("The Upper Caves do not grow from noise in this world."));
            return null;
        }
        RiverField f = shapes.rivers();
        if (f == null) c.getSource().sendFailure(Component.literal("No underground rivers from Tectonic in this world."));
        return f;
    }

    private static void say(CommandContext<CommandSourceStack> c, String s) {
        c.getSource().sendSuccess(() -> Component.literal(s), false);
    }

    /** Where the shapes would run through a river, nearest first (see the class notes). */
    private static int find(CommandContext<CommandSourceStack> c, int radius) {
        UpperShapes shapes = DeepWorld.shapes();
        RiverField f = field(c, shapes);
        if (f == null) return 0;
        RiverField.Source src = f.source();
        Vec3 at = c.getSource().getPosition();
        int px = ((int) Math.floor(at.x)) & ~3, pz = ((int) Math.floor(at.z)) & ~3;
        long start = System.nanoTime();
        List<int[]> spots = new ArrayList<>();
        long riverColumns = 0;
        Map<String, Integer> kinds = new TreeMap<>();
        for (int dx = -radius; dx <= radius; dx += 4) {
            for (int dz = -radius; dz <= radius; dz += 4) {
                if (dx * dx + dz * dz > radius * radius) continue;
                int x = px + dx, z = pz + dz;
                if (src.columnFloor(x, z) >= -0.47) continue;
                boolean river = false;
                for (int y = 30; y <= 110; y += 2) {
                    if (src.river(x, y, z) >= -0.47) continue;
                    river = true;
                    String k = shapes.openShape(x, y, z);
                    if (k == null) continue;
                    kinds.merge(k, 1, Integer::sum);
                    boolean near = false;
                    for (int[] s : spots) if ((s[0] - x) * (long) (s[0] - x) + (s[2] - z) * (long) (s[2] - z) < 40 * 40) { near = true; s[3]++; break; }
                    if (!near) spots.add(new int[]{x, y, z, 1, java.util.Arrays.asList(UpperShapes.NAMES).indexOf(k)});
                    break;
                }
                if (river) riverColumns++;
            }
        }
        spots.sort((a, b) -> Long.compare((a[0] - px) * (long) (a[0] - px) + (a[2] - pz) * (long) (a[2] - pz),
                (b[0] - px) * (long) (b[0] - px) + (b[2] - pz) * (long) (b[2] - pz)));
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "Rivers within %d of %d %d: %d grid columns (4 blocks) hold one; %d places where a shape "
                + "would run through it (%s), %.1f s", radius, px, pz, riverColumns, spots.size(), kinds, (System.nanoTime() - start) / 1e9));
        for (int i = 0; i < Math.min(16, spots.size()); i++) {
            int[] s = spots.get(i);
            b.append(String.format(Locale.ROOT, "\n  %d %d %d: %s, %d grid columns", s[0], s[1], s[2], UpperShapes.NAMES[s[4]], s[3]));
        }
        String msg = b.toString();
        say(c, msg);
        return spots.size();
    }

    private static boolean solid(BlockState s) {
        return s.blocksMotion() && !s.is(BlockTags.LEAVES) && s.getFluidState().isEmpty();
    }

    /**
     * The river's open space and what is in it, under its water line and over it; our open space in it and, under the
     * water line, by its distance from it; and where our caves open into it (see the class notes).
     */
    private static int scan(CommandContext<CommandSourceStack> c, int radius) {
        UpperShapes shapes = DeepWorld.shapes();
        RiverField f = field(c, shapes);
        if (f == null) return 0;
        ServerLevel level = c.getSource().getLevel();
        Vec3 at = c.getSource().getPosition();
        int px = (int) Math.floor(at.x), pz = (int) Math.floor(at.z);
        int top0 = f.waterTop();
        long river = 0, rUnkept = 0, wWater = 0, wAir = 0, wStone = 0, wOther = 0, aAir = 0, aStone = 0, aOther = 0;
        long oursUnder = 0, oursOver = 0, seamsUnder = 0, rOurBiome = 0, rPlantBiome = 0, rGlowLichen = 0, rLush = 0, wallLush = 0;
        long[] oursAt = new long[RiverField.REACH + 2], plantsAt = new long[RiverField.REACH + 2];
        Map<String, Long> rBiomes = new HashMap<>();
        long lanternsOurs = 0, lanternsRiver = 0, chunks = 0;
        List<int[]> drySpots = new ArrayList<>(), stoneSpots = new ArrayList<>(), nearSpots = new ArrayList<>(), waySpots = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int cx = (px >> 4) - radius; cx <= (px >> 4) + radius; cx++) {
            for (int cz = (pz >> 4) - radius; cz <= (pz >> 4) + radius; cz++) {
                LevelChunk ch = level.getChunkSource().getChunkNow(cx, cz);
                if (ch == null) continue;
                chunks++;
                if (!f.tile(cx, cz).any()) continue;
                for (int x = cx << 4; x < (cx << 4) + 16; x++) for (int z = cz << 4; z < (cz << 4) + 16; z++) {
                    int top = Math.min(RiverField.Y_MAX + RiverField.REACH, ch.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x & 15, z & 15) - 2);
                    for (int y = Math.max(RiverField.Y_MIN, DeepWorld.packFloor() + 1); y <= top; y++) {
                        double d = f.dist(x, y, z);
                        if (d > RiverField.REACH) continue;
                        BlockState s = ch.getBlockState(m.set(x, y, z));
                        boolean under = y <= top0, ours = shapes.openKind(x, y, z) >= 0 && !solid(s);
                        if (lushPlant(s)) {
                            if (d == 0) rLush++;
                            else if (d <= 2) wallLush++;
                        }
                        if (d == 0) {
                            river++;
                            if (shapes.openUnkept(x, y, z)) rUnkept++;
                            if (under) {
                                if (solid(s)) {
                                    wStone++;
                                    if (stoneSpots.size() < 400) stoneSpots.add(new int[]{x, y, z});
                                } else if (s.getFluidState().is(FluidTags.WATER)) wWater++;
                                else if (s.isAir()) {
                                    wAir++;
                                    if (drySpots.size() < 400) drySpots.add(new int[]{x, y, z});
                                } else wOther++;
                                if (ours) oursUnder++;
                            } else {
                                if (solid(s)) aStone++;
                                else if (s.isAir()) aAir++;
                                else aOther++;
                                if (ours) {
                                    oursOver++;
                                    if (waySpots.size() < 20000) waySpots.add(new int[]{x, y, z});
                                }
                            }
                            if (s.is(Blocks.LANTERN) || s.is(Blocks.CHAIN)) lanternsRiver++;
                            if (s.is(Blocks.GLOW_LICHEN)) rGlowLichen++;
                            Holder<Biome> bm = level.getBiome(m);
                            rBiomes.merge(bm.unwrapKey().map(k -> k.location().toString()).orElse("?"), 1L, Long::sum);
                            if (plant(bm)) rPlantBiome++;
                            else if (bm.unwrapKey().map(k -> k.location().getNamespace().equals("esoterra_depths")).orElse(false)) rOurBiome++;
                            continue;
                        }
                        if (!solid(s) && plant(level.getBiome(m))) plantsAt[Math.min((int) Math.ceil(d), plantsAt.length - 1)]++;
                        if (ours) {
                            if (s.is(Blocks.LANTERN) || s.is(Blocks.CHAIN)) lanternsOurs++;
                            if (!under) continue;
                            int k = (int) Math.ceil(d);
                            oursAt[Math.min(k, oursAt.length - 1)]++;
                            if (k <= UpperShapes.RIVER_KEEP && nearSpots.size() < 400) nearSpots.add(new int[]{x, y, z, k});
                        } else if (under && d < UpperShapes.RIVER_KEEP && !solid(s) && shapes.carve(x, y, z) < 0) seamsUnder++;
                    }
                }
            }
        }
        int ways = places(waySpots, 16);
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "%d loaded chunks within %d of %d %d (shapes %s the rivers; their water up to y %d).",
                chunks, radius, px, pz, shapes.keepOffRivers() ? "kept off" : "run through", top0));
        b.append(String.format(Locale.ROOT, "\nThe rivers' open space: %d blocks. Under the water line: water %d, dry air %d, rock %d, other %d. Over it: air %d, "
                + "rock %d, other %d. A shape run on through would be open in %d of them.", river, wWater, wAir, wStone, wOther, aAir, aStone, aOther, rUnkept));
        b.append(String.format(Locale.ROOT, "\nOur open space in the rivers: %d under the water line, %d over it, in %d places 16 or more blocks apart (ways in); "
                + "rock fallen away beside them under the water line %d", oursUnder, oursOver, ways, seamsUnder));
        b.append("\nOur open space under the water line by its distance from a river (blocks):");
        for (int k = 1; k < oursAt.length; k++) b.append(String.format(Locale.ROOT, " %d:%d", k, oursAt[k]));
        b.append(String.format(Locale.ROOT, "\nIn the rivers: our shapes' biomes %d, plant caves (lush caves, the Frost Fern Grotto) %d; glow lichen %d; "
                + "Tectonic's chains and lanterns %d in the rivers, %d in our open space near them", rOurBiome, rPlantBiome, rGlowLichen, lanternsRiver, lanternsOurs));
        b.append(String.format(Locale.ROOT, "\nLush caves' plants (moss, azaleas, dripleaf, glow berries, spore blossoms): %d in the rivers, %d in their walls, "
                + "floors and roofs (2 blocks)", rLush, wallLush));
        b.append("\nThe rivers' biomes:");
        rBiomes.entrySet().stream().sorted((p, q) -> Long.compare(q.getValue(), p.getValue())).limit(8)
                .forEach(e -> b.append(String.format(Locale.ROOT, " %s %d;", e.getKey(), e.getValue())));
        b.append("\nPlant caves' open space near the rivers by its distance from one (blocks):");
        for (int k = 1; k < plantsAt.length; k++) b.append(String.format(Locale.ROOT, " %d:%d", k, plantsAt[k]));
        nearest(b, "dry under the water line", drySpots, px, pz);
        nearest(b, "rock under the water line", stoneSpots, px, pz);
        nearest(b, "ours within " + (int) UpperShapes.RIVER_KEEP + " under the water line", nearSpots, px, pz);
        nearest(b, "ways in", waySpots, px, pz);
        String msg = b.toString();
        say(c, msg);
        return (int) Math.min(Integer.MAX_VALUE, oursUnder);
    }

    /** How many places some spots make, each spot within {@code apart} blocks of a place's first spot joining it. */
    private static int places(List<int[]> spots, int apart) {
        List<int[]> firsts = new ArrayList<>();
        for (int[] s : spots) {
            boolean near = false;
            for (int[] p : firsts) {
                if (Math.abs(p[0] - s[0]) < apart && Math.abs(p[1] - s[1]) < apart && Math.abs(p[2] - s[2]) < apart) {
                    near = true;
                    break;
                }
            }
            if (!near) firsts.add(s);
        }
        return firsts.size();
    }

    /** The nearest few of some spots, 12 or more blocks apart. */
    private static void nearest(StringBuilder b, String what, List<int[]> spots, int px, int pz) {
        if (spots.isEmpty()) return;
        spots.sort((p, q) -> Long.compare((p[0] - px) * (long) (p[0] - px) + (p[2] - pz) * (long) (p[2] - pz),
                (q[0] - px) * (long) (q[0] - px) + (q[2] - pz) * (long) (q[2] - pz)));
        List<int[]> picked = new ArrayList<>();
        for (int[] s : spots) {
            boolean close = false;
            for (int[] p : picked) if (Math.abs(p[0] - s[0]) + Math.abs(p[1] - s[1]) + Math.abs(p[2] - s[2]) < 12) { close = true; break; }
            if (!close) picked.add(s);
            if (picked.size() >= 5) break;
        }
        b.append("\n").append(what).append(":");
        for (int[] p : picked) b.append(String.format(Locale.ROOT, " %d %d %d;", p[0], p[1], p[2]));
    }

    /**
     * A plant of the lush caves' features: moss, azaleas, dripleaf, glow berries and spore blossoms (not rooted dirt or
     * roots, which the mod's own soil and warrens have too).
     */
    private static boolean lushPlant(BlockState s) {
        return s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.MOSS_CARPET) || s.is(Blocks.CAVE_VINES) || s.is(Blocks.CAVE_VINES_PLANT)
                || s.is(Blocks.AZALEA) || s.is(Blocks.FLOWERING_AZALEA) || s.is(Blocks.AZALEA_LEAVES) || s.is(Blocks.FLOWERING_AZALEA_LEAVES)
                || s.is(Blocks.BIG_DRIPLEAF) || s.is(Blocks.BIG_DRIPLEAF_STEM) || s.is(Blocks.SMALL_DRIPLEAF) || s.is(Blocks.SPORE_BLOSSOM);
    }

    /** A plant cave's biome: lush caves or the Frost Fern Grotto. */
    private static boolean plant(Holder<Biome> b) {
        return b.is(Biomes.LUSH_CAVES) || b.unwrapKey().map(k -> k.location().equals(DeepBiomes.FROST_FERN_GROTTO)).orElse(false);
    }

    /** One column as the world has it and as the shapes and the river field read it. */
    private static int at(CommandContext<CommandSourceStack> c, int x, int y, int z) {
        UpperShapes shapes = DeepWorld.shapes();
        RiverField f = field(c, shapes);
        if (f == null) return 0;
        ServerLevel level = c.getSource().getLevel();
        boolean loaded = level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null;
        StringBuilder b = new StringBuilder(shapes.describe(x, z));
        b.append(String.format(Locale.ROOT, "\ncolumn floor of the river term %.3f", f.source().columnFloor(x & ~3, z & ~3)));
        for (int h = y + 8; h >= y - 8; h--) {
            BlockState s = loaded ? level.getBlockState(new BlockPos(x, h, z)) : null;
            String name = s == null ? "?" : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            String shape = shapes.openShape(x, h, z);
            b.append(String.format(Locale.ROOT, "\n%d %-16s river %.3f dist %.2f shape %s open %s carve %.2f", h, name, f.source().river(x, h, z),
                    f.dist(x, h, z), shape == null ? "-" : shape, shapes.openKind(x, h, z) >= 0 ? "yes" : "no", shapes.carve(x, h, z)));
        }
        String msg = b.toString();
        say(c, msg);
        return 1;
    }
}
