package com.explorationremix.world.feature;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The dead coral patches of the Ash Hollows, the Wasteland's refuge ({@link CoralPatch}, {@link DeadCoralPatchFeature};
 * 0.29.9, Taran, 2026-11-30: "Can you remove calcite and dripstone from the Wasteland's refuges and add some dead corral in
 * patches?"), laid on rooms of their own: what each part of a patch may set and where, its size and kinds, its lumps' rules
 * (one block high, room to stand on them, off the walking channels, only with the walk check's leave), and that it follows
 * its floor, keeps off fluids and keeps to its area.
 */
class CoralPatchTest {
    /** The cards' recommended picks, as the game's data gives them (ash_hollows/dead_coral). */
    private static CoralPatch.Settings settings(int kinds, int lumps) {
        return new CoralPatch.Settings(4.5, kinds, lumps, 0.4, 0.45, 0.35, 3);
    }

    private static final CoralPatch.Area ANYWHERE = (x, z) -> true;
    private static final CoralPatch.Channel NO_CHANNEL = (x, y, z) -> false;
    private static final CoralPatch.Walks ANY_WALK = blocks -> true;

    /** A room: x and z from -W to W, rows 0 to H - 1; rock up to the floor row, open over it up to the ceiling, rock past the walls. */
    static final class Room implements CoralPatch.Ground {
        static final int W = 24, H = 32;
        final int[][][] b = new int[2 * W + 1][H][2 * W + 1];

        /** A floor at row {@code floor} (its top block), open up to {@code ceiling} (exclusive), walls past {@code half}. */
        Room(int floor, int ceiling, int half) {
            for (int x = -W; x <= W; x++) for (int z = -W; z <= W; z++) for (int y = 0; y < H; y++) {
                boolean wall = Math.abs(x) > half || Math.abs(z) > half;
                set(x, y, z, wall || y <= floor || y >= ceiling ? CoralPatch.ROCK : CoralPatch.OPEN);
            }
        }

        Room set(int x, int y, int z, int k) {
            b[x + W][y][z + W] = k;
            return this;
        }

        /** Column (x, z)'s floor moved to row f (rock up to it, open over it up to the ceiling). */
        Room floor(int x, int z, int f, int ceiling) {
            for (int y = 0; y < ceiling; y++) set(x, y, z, y <= f ? CoralPatch.ROCK : CoralPatch.OPEN);
            return this;
        }

        @Override public int at(int x, int y, int z) {
            if (x < -W || x > W || z < -W || z > W || y < 0 || y >= H) return CoralPatch.SOLID;
            return b[x + W][y][z + W];
        }
    }

    private static long key(int x, int y, int z) { return ((long) x & 0x3FFFFFF) << 38 | ((long) y & 0xFFF) << 26 | ((long) z & 0x3FFFFFF); }

    private static boolean coral(int what) { return what == CoralPatch.BED || what == CoralPatch.LUMP || what == CoralPatch.CREEP; }

    /** Every rule a plan keeps on any ground: the bed and creep only in rock, lumps on the bed, sprigs and fans only in open blocks on or against coral. */
    private static void checkPlan(CoralPatch.Ground g, CoralPatch.Plan plan, int ox, int oz, String what) {
        Map<Long, Integer> at = new HashMap<>();
        int reach = CoralPatch.reach(4.5);
        for (int i = 0; i < plan.size(); i++) {
            int x = plan.x(i), y = plan.y(i), z = plan.z(i), w = plan.what(i);
            String here = what + ": " + w + " at " + x + " " + y + " " + z;
            assertNull(at.put(key(x, y, z), w), "set twice, " + here);
            assertTrue(Math.abs(x - ox) <= reach && Math.abs(z - oz) <= reach, "past the reach, " + here);
            assertTrue(plan.kinds.contains(plan.kind(i)), "a kind the patch does not mix, " + here);
            // the bed and the creep turn rock to coral; lumps, sprigs and fans go into open blocks
            assertEquals(w == CoralPatch.BED || w == CoralPatch.CREEP ? CoralPatch.ROCK : CoralPatch.OPEN, g.at(x, y, z), "on the wrong block, " + here);
        }
        for (int i = 0; i < plan.size(); i++) {
            int x = plan.x(i), y = plan.y(i), z = plan.z(i), w = plan.what(i);
            String here = what + ": " + w + " at " + x + " " + y + " " + z;
            if (w == CoralPatch.LUMP) {
                assertEquals(CoralPatch.BED, at.get(key(x, y - 1, z)), "a lump not on the bed, " + here);
                for (int h = 1; h <= CoralPatch.LUMP_ROOM; h++) assertEquals(CoralPatch.OPEN, g.at(x, y + h, z), "no room over a lump, " + here);
            }
            if (w == CoralPatch.SPRIG || w == CoralPatch.FAN) {
                Integer under = at.get(key(x, y - 1, z));
                assertTrue(under != null && (under == CoralPatch.BED || under == CoralPatch.LUMP), "a sprig not on coral, " + here);
            }
            if (w == CoralPatch.WALL_FAN) {
                int s = plan.side(i);
                Integer behind = at.get(key(x - CoralPatch.SX[s], y, z - CoralPatch.SZ[s]));
                assertTrue(behind != null && coral(behind), "a wall fan on no coral, " + here);
            }
        }
    }

    /** On a flat floor in a big room, patch after patch keeps every rule, is the size and mix the cards chose, and has all its parts. */
    @Test
    void patchesOnAFlatFloor() {
        Room room = new Room(10, 20, 9);
        int n = 0, withLumps = 0, withSprigs = 0, withFans = 0, withWallFans = 0, withCreep = 0;
        List<Integer> sizes = new ArrayList<>();
        for (long seed = 0; seed < 600; seed++) {
            int ox = (int) (seed % 7) - 3, oz = (int) (seed % 5) - 2;
            int kinds = 2 + (int) (seed % 2), lumps = 1 + (int) (seed % 3);
            CoralPatch.Plan plan = CoralPatch.plan(room, ANYWHERE, NO_CHANNEL, ANY_WALK, seed * 7919, ox, 10, oz, settings(kinds, lumps));
            assertNotNull(plan, "no patch on a flat floor, seed " + seed);
            checkPlan(room, plan, ox, oz, "seed " + seed);
            assertTrue(plan.kinds.size() == kinds && new HashSet<>(plan.kinds).size() == kinds, "kinds " + plan.kinds + ", seed " + seed);
            Set<Integer> used = new HashSet<>();
            int[] count = new int[6];
            for (int i = 0; i < plan.size(); i++) {
                count[plan.what(i)]++;
                if (plan.what(i) == CoralPatch.BED) used.add(plan.kind(i));
                if (plan.what(i) == CoralPatch.CREEP) assertTrue(plan.y(i) >= 11 && plan.y(i) <= 14, "creep too high, seed " + seed);
                if (plan.what(i) == CoralPatch.LUMP) assertEquals(11, plan.y(i), "a lump more than a block high, seed " + seed);
                if (plan.what(i) == CoralPatch.BED) assertTrue(plan.y(i) == 10 || plan.y(i) == 9, "bed off the floor, seed " + seed);
            }
            assertTrue(used.size() >= 1 && used.size() <= kinds, "kinds in the bed " + used + ", seed " + seed);
            sizes.add(plan.columns);
            n++;
            if (count[CoralPatch.LUMP] > 0) withLumps++;
            if (count[CoralPatch.SPRIG] > 0) withSprigs++;
            if (count[CoralPatch.FAN] > 0) withFans++;
            if (count[CoralPatch.WALL_FAN] > 0) withWallFans++;
            if (count[CoralPatch.CREEP] > 0) withCreep++;
            assertEquals(count[CoralPatch.LUMP], plan.lumpBlocks);
        }
        // "about 4 to 9 blocks across": as wide as a disc of the bed's columns
        sizes.sort(null);
        double small = Math.sqrt(4 * sizes.get(n / 20) / Math.PI), big = Math.sqrt(4 * sizes.get(n - 1 - n / 20) / Math.PI);
        System.out.println("CoralPatchTest: columns 5 %, 50 %, 95 %: " + sizes.get(n / 20) + " " + sizes.get(n / 2) + " " + sizes.get(n - 1 - n / 20)
                + "; across " + String.format("%.1f to %.1f", small, big) + "; lumps " + withLumps + ", sprigs " + withSprigs + ", fans "
                + withFans + ", wall fans " + withWallFans + ", creep " + withCreep + " of " + n);
        assertTrue(small >= 3.5 && small <= 6, "the smallest patches " + small + " across");
        assertTrue(big >= 8 && big <= 11, "the biggest patches " + big + " across");
        assertTrue(withLumps > n * 0.9, "patches with lumps: " + withLumps + " of " + n);
        assertTrue(withSprigs > n * 0.9 && withFans > n * 0.9, "patches with sprigs " + withSprigs + " and fans " + withFans + " of " + n);
        assertTrue(withWallFans > n * 0.6, "patches with wall fans: " + withWallFans + " of " + n);
    }

    /**
     * In a tunnel as wide as the Wasteland's (7 blocks), most patches creep up its walls, from one row to three over the floor
     * (one more over a lump), fewer blocks the higher, and only into the walls.
     */
    @Test
    void creepsUpTheWalls() {
        Room room = new Room(10, 20, Room.W);
        for (int x = -Room.W; x <= Room.W; x++) for (int z = -Room.W; z <= Room.W; z++) if (Math.abs(z) > 3)
            for (int y = 0; y < Room.H; y++) room.set(x, y, z, CoralPatch.ROCK);
        int n = 0, with = 0;
        int[] rows = new int[4];
        for (long seed = 0; seed < 300; seed++) {
            int oz = (int) (seed % 5) - 2;
            CoralPatch.Plan p = CoralPatch.plan(room, ANYWHERE, NO_CHANNEL, ANY_WALK, seed * 31, 0, 10, oz, settings(2, 2));
            checkPlan(room, p, 0, oz, "tunnel, seed " + seed);
            n++;
            boolean any = false;
            for (int i = 0; i < p.size(); i++) {
                if (p.what(i) != CoralPatch.CREEP) continue;
                any = true;
                assertEquals(4, Math.abs(p.z(i)), "creep off the tunnel's walls, seed " + seed);
                int h = p.y(i) - 10;
                assertTrue(h >= 1 && h <= 4, "creep " + h + " over the floor, seed " + seed);
                rows[h - 1]++;
            }
            if (any) with++;
        }
        System.out.println("CoralPatchTest: creep in " + with + " of " + n + " patches in a tunnel 7 wide; blocks 1 to 4 rows up: "
                + Arrays.toString(rows));
        assertTrue(with > n * 0.6, "patches creeping up the tunnel's walls: " + with + " of " + n);
        assertTrue(rows[0] > rows[1] && rows[1] > rows[2], "creep thinning as it climbs: " + Arrays.toString(rows));
    }

    /** The same seed lays the same patch. */
    @Test
    void theSameSeedTheSamePatch() {
        Room room = new Room(10, 20, 9);
        for (long seed = 1; seed < 40; seed++) {
            CoralPatch.Plan a = CoralPatch.plan(room, ANYWHERE, NO_CHANNEL, ANY_WALK, seed, 0, 10, 0, settings(3, 2));
            CoralPatch.Plan b = CoralPatch.plan(room, ANYWHERE, NO_CHANNEL, ANY_WALK, seed, 0, 10, 0, settings(3, 2));
            assertEquals(a.size(), b.size());
            for (int i = 0; i < a.size(); i++) {
                assertEquals(key(a.x(i), a.y(i), a.z(i)), key(b.x(i), b.y(i), b.z(i)));
                assertEquals(a.what(i) * 10 + a.kind(i), b.what(i) * 10 + b.kind(i));
            }
        }
    }

    /** No lump on a walking channel, none without room over it, none the walk check refuses, and every one it was asked about. */
    @Test
    void lumpsKeepToTheirRules() {
        Room room = new Room(10, 20, 9);
        int lumps = 0;
        for (long seed = 0; seed < 300; seed++) {
            CoralPatch.Plan p = CoralPatch.plan(room, ANYWHERE, (x, y, z) -> z == 0 || z == 1, ANY_WALK, seed, 0, 10, -4, settings(2, 3));
            for (int i = 0; i < p.size(); i++) if (p.what(i) == CoralPatch.LUMP) {
                lumps++;
                assertTrue(p.z(i) != 0 && p.z(i) != 1, "a lump on the channel, seed " + seed);
            }
        }
        assertTrue(lumps > 100, "lumps beside the channel: " + lumps);
        // a room three blocks high leaves fewer than LUMP_ROOM open blocks over a lump: none there
        Room low = new Room(10, 14, 9);
        for (long seed = 0; seed < 200; seed++) {
            CoralPatch.Plan p = CoralPatch.plan(low, ANYWHERE, NO_CHANNEL, ANY_WALK, seed, 0, 10, 0, settings(2, 3));
            checkPlan(low, p, 0, 0, "low room, seed " + seed);
            assertEquals(0, p.lumpBlocks, "a lump in a room three high, seed " + seed);
        }
        // the walk check: nothing it refuses, and every lump laid among the blocks it let stand
        for (long seed = 0; seed < 200; seed++) {
            List<List<int[]>> asked = new ArrayList<>();
            Set<Long> allowed = new HashSet<>();
            CoralPatch.Walks walks = blocks -> {
                asked.add(blocks);
                boolean ok = blocks.stream().noneMatch(b -> b[0] == 0);
                if (ok) for (int[] b : blocks) allowed.add(key(b[0], b[1], b[2]));
                return ok;
            };
            CoralPatch.Plan p = CoralPatch.plan(room, ANYWHERE, NO_CHANNEL, walks, seed, 0, 10, 0, settings(2, 3));
            for (int i = 0; i < p.size(); i++) if (p.what(i) == CoralPatch.LUMP) {
                assertNotEquals(0, p.x(i), "a lump the walk check refused, seed " + seed);
                assertTrue(allowed.contains(key(p.x(i), p.y(i), p.z(i))), "a lump the walk check never saw, seed " + seed);
            }
            CoralPatch.Plan none = CoralPatch.plan(room, ANYWHERE, NO_CHANNEL, blocks -> false, seed, 0, 10, 0, settings(2, 3));
            assertEquals(0, none.lumpBlocks, "lumps the walk check refused, seed " + seed);
        }
    }

    /** With the real walk check on its blocks, a patch in a corridor never cuts it, leaves it one way or makes a pit. */
    @Test
    void lumpsKeepTheWalks() {
        for (int half = 0; half <= 2; half++) for (int ceiling = 15; ceiling <= 17; ceiling++) {
            Room room = new Room(10, ceiling, 20);
            // a corridor along x, 2 * half + 1 wide, walled on both sides
            for (int x = -Room.W; x <= Room.W; x++) for (int z = -Room.W; z <= Room.W; z++) if (Math.abs(z) > half)
                for (int y = 0; y < Room.H; y++) room.set(x, y, z, CoralPatch.ROCK);
            Detour.Blocks blocks = (x, y, z) -> {
                int k = room.at(x, y, z);
                return k == CoralPatch.OPEN ? Detour.OPEN : k == CoralPatch.ROCK || k == CoralPatch.SOLID ? Detour.SOLID : Detour.OTHER;
            };
            CoralPatch.Walks walks = list -> {
                WalkWindow.Change c = new WalkWindow.Change();
                for (int[] b : list) c.add(b[0], b[1], b[2], Detour.SOLID);
                return WalkWindow.keeps(blocks, c);
            };
            for (long seed = 0; seed < 60; seed++) {
                CoralPatch.Plan p = CoralPatch.plan(room, ANYWHERE, NO_CHANNEL, walks, seed, 0, 10, 0, settings(2, 3));
                checkPlan(room, p, 0, 0, "corridor " + half + ", ceiling " + ceiling + ", seed " + seed);
                WalkWindow.Change all = new WalkWindow.Change();
                for (int i = 0; i < p.size(); i++) if (p.what(i) == CoralPatch.LUMP) all.add(p.x(i), p.y(i), p.z(i), Detour.SOLID);
                assertTrue(WalkWindow.keeps(blocks, all), "the lumps cut the corridor " + half + ", ceiling " + ceiling + ", seed " + seed);
            }
        }
    }

    /** A patch follows its floor a block up or down, never onto a floor further off, and keeps off fluids. */
    @Test
    void followsItsFloorAndKeepsOffFluids() {
        // a step a block up for x >= 2, a drop four blocks down for x <= -3
        Room room = new Room(10, 20, 12);
        for (int z = -12; z <= 12; z++) {
            for (int x = 2; x <= 12; x++) room.floor(x, z, 11, 20);
            for (int x = -12; x <= -3; x++) room.floor(x, z, 6, 20);
        }
        int up = 0;
        for (long seed = 0; seed < 200; seed++) {
            CoralPatch.Plan p = CoralPatch.plan(room, ANYWHERE, NO_CHANNEL, ANY_WALK, seed, 0, 10, 0, settings(2, 2));
            checkPlan(room, p, 0, 0, "steps, seed " + seed);
            for (int i = 0; i < p.size(); i++) {
                if (p.what(i) != CoralPatch.BED) continue;
                int x = p.x(i), y = p.y(i);
                if (x <= -3) fail("the bed jumped down the drop, seed " + seed + " at " + x + " " + y + " " + p.z(i));
                if (x >= 2 && y >= 11) up++;
                if (x >= 2) assertTrue(y == 11 || y == 10, "the bed off the step's floor, seed " + seed);
            }
        }
        assertTrue(up > 200, "beds up the step: " + up);
        // a lava pool's edge: no coral block or sprig touches the lava from a side or over it
        Room pool = new Room(10, 20, 12);
        for (int x = 3; x <= 6; x++) for (int z = -2; z <= 2; z++) pool.set(x, 10, z, CoralPatch.FLUID);
        for (long seed = 0; seed < 200; seed++) {
            CoralPatch.Plan p = CoralPatch.plan(pool, ANYWHERE, NO_CHANNEL, ANY_WALK, seed, 0, 10, 0, settings(2, 2));
            for (int i = 0; i < p.size(); i++) {
                int x = p.x(i), y = p.y(i), z = p.z(i);
                if (p.what(i) != CoralPatch.BED) continue;
                for (int s = 0; s < 4; s++) assertNotEquals(CoralPatch.FLUID, pool.at(x + CoralPatch.SX[s], y, z + CoralPatch.SZ[s]),
                        "coral beside the lava, seed " + seed + " at " + x + " " + y + " " + z);
            }
        }
        assertNull(CoralPatch.plan(pool, ANYWHERE, NO_CHANNEL, ANY_WALK, 1, 2, 10, 0, settings(2, 2)), "a patch from the lava's shore");
    }

    /** Nothing outside the area: here the refuge ends at x = 2. */
    @Test
    void staysInItsArea() {
        Room room = new Room(10, 20, 12);
        CoralPatch.Area area = (x, z) -> x < 2;
        for (long seed = 0; seed < 200; seed++) {
            CoralPatch.Plan p = CoralPatch.plan(room, area, NO_CHANNEL, ANY_WALK, seed, 0, 10, 0, settings(3, 3));
            for (int i = 0; i < p.size(); i++) assertTrue(p.x(i) < 2, "past the area's edge, seed " + seed + ": " + p.what(i) + " at " + p.x(i));
        }
        assertNull(CoralPatch.plan(room, area, NO_CHANNEL, ANY_WALK, 1, 3, 10, 0, settings(2, 2)), "a patch from outside the area");
    }

    /**
     * The Ash Hollows lay their patches before their amber shards, and the Wasteland lays the ones that thin out past them
     * (Taran's card, 2026-11-30: "Thin out into the tunnels") before its lichen and shards; no other biome lays either,
     * and the data generator (tools/worldgen.py) writes both, so making the data again keeps them.
     */
    @Test
    void theHollowsAndTheTunnelsPastThem() throws IOException {
        Path data = Path.of("src/main/resources/data/explorationremix/worldgen");
        Map<String, String> where = Map.of("ash_hollows.json", "explorationremix:ash_hollows/dead_coral", "wasteland.json", "explorationremix:wasteland/dead_coral");
        try (Stream<Path> biomes = Files.list(data.resolve("biome"))) {
            for (Path b : biomes.toList()) {
                JsonObject o = JsonParser.parseString(Files.readString(b)).getAsJsonObject();
                List<List<String>> steps = new ArrayList<>();
                for (JsonElement step : o.getAsJsonArray("features")) {
                    List<String> ids = new ArrayList<>();
                    step.getAsJsonArray().forEach(e -> ids.add(e.getAsString()));
                    steps.add(ids);
                }
                String mine = where.get(b.getFileName().toString());
                for (int s = 0; s < steps.size(); s++) for (String id : steps.get(s)) {
                    if (!id.endsWith("/dead_coral")) continue;
                    assertEquals(mine, id, b.getFileName() + " lays " + id);
                    assertEquals(7, s, "the dead coral's step (underground decoration) in " + b.getFileName());
                    assertEquals(0, steps.get(s).indexOf(id), "the dead coral not first among the decorations in " + b.getFileName());
                }
                if (mine != null) assertTrue(steps.get(7).contains(mine), b.getFileName() + " lays no dead coral");
            }
        }
        for (String part : new String[]{"ash_hollows", "wasteland"}) {
            JsonObject placed = JsonParser.parseString(Files.readString(data.resolve("placed_feature/" + part + "/dead_coral.json"))).getAsJsonObject();
            assertEquals("explorationremix:" + part + "/dead_coral", placed.get("feature").getAsString());
            JsonObject cf = JsonParser.parseString(Files.readString(data.resolve("configured_feature/" + part + "/dead_coral.json"))).getAsJsonObject();
            assertEquals("explorationremix:dead_coral_patch", cf.get("type").getAsString());
            JsonObject c = cf.getAsJsonObject("config");
            assertEquals(part.equals("wasteland"), c.has("outside") && c.get("outside").getAsBoolean(), part + ": outside the hollows");
            // a plan reaches CoralPatch.reach(radius) from its origin: within the chunks round the one being decorated
            assertTrue(CoralPatch.reach(c.get("radius").getAsDouble()) <= 16, part + ": a patch reaching past the chunks round its own");
        }
        // the files are generated: tools/gen_data.py wipes the worldgen folders and writes back only what
        // tools/worldgen.py declares, so a patch missing there is lost the next time the data is made
        String gen = Files.readString(Path.of("tools/worldgen.py"));
        for (String part : new String[]{"ash_hollows", "wasteland"})
            assertTrue(gen.contains("feature(\"" + part + "/dead_coral\""), part + "/dead_coral is not written by tools/worldgen.py");
    }

    /**
     * How far the coral thins out into the tunnels past a hollow (Taran's card, 2026-11-30: "Thin out into the tunnels": "a
     * few sprigs and small patches just outside each hollow"): from points on the Ash Hollows' edge, straight down the
     * climate's slope to the Wasteland placement's {@code fade_to}, a short way: half the edge within 8 to 20 blocks of it,
     * and nearly all of it within 40.
     */
    @Test
    void theCoralThinsOutAShortWay() throws IOException {
        Path data = Path.of("src/main/resources/data/explorationremix/worldgen");
        double fadeTo = JsonParser.parseString(Files.readString(data.resolve("configured_feature/wasteland/dead_coral.json")))
                .getAsJsonObject().getAsJsonObject("config").get("fade_to").getAsDouble();
        com.explorationremix.world.terrain.WastelandField f = new com.explorationremix.world.terrain.Terrain(
                com.explorationremix.world.terrain.TerrainSettings.defaults(), -64, 8675309L).wasteland;
        List<Double> reach = new ArrayList<>();
        java.util.Random r = new java.util.Random(3);
        while (reach.size() < 400) {
            double x = r.nextInt(20000) - 10000, z = r.nextInt(20000) - 10000;
            // onto the edge along the slope, then out down it a block at a time
            boolean edge = false;
            for (int i = 0; i < 200 && !edge; i++) {
                double c = f.ashClimate((int) Math.floor(x), (int) Math.floor(z));
                double gx = f.ashClimate((int) Math.floor(x) + 2, (int) Math.floor(z)) - f.ashClimate((int) Math.floor(x) - 2, (int) Math.floor(z));
                double gz = f.ashClimate((int) Math.floor(x), (int) Math.floor(z) + 2) - f.ashClimate((int) Math.floor(x), (int) Math.floor(z) - 2);
                double gl = Math.hypot(gx, gz);
                if (gl < 1e-9) break;
                if (Math.abs(c - 0.5) < 0.03) { edge = true; break; }
                double step = Math.max(-3, Math.min(3, (0.5 - c) / (gl / 4)));
                x += step * gx / gl;
                z += step * gz / gl;
            }
            if (!edge) continue;
            double d = 0;
            while (d < 200 && f.ashClimate((int) Math.floor(x), (int) Math.floor(z)) > fadeTo) {
                double gx = f.ashClimate((int) Math.floor(x) + 2, (int) Math.floor(z)) - f.ashClimate((int) Math.floor(x) - 2, (int) Math.floor(z));
                double gz = f.ashClimate((int) Math.floor(x), (int) Math.floor(z) + 2) - f.ashClimate((int) Math.floor(x), (int) Math.floor(z) - 2);
                double gl = Math.hypot(gx, gz);
                if (gl < 1e-9) break;
                x -= gx / gl;
                z -= gz / gl;
                d++;
            }
            reach.add(d);
        }
        reach.sort(null);
        double half = reach.get(reach.size() / 2), most = reach.get(reach.size() * 19 / 20);
        System.out.println("CoralPatchTest: the coral thins out over " + reach.get(reach.size() / 20) + " / " + half + " / " + most
                + " blocks past the hollows' edge (5 %, 50 %, 95 %), fade_to " + fadeTo);
        assertTrue(half >= 8 && half <= 20, "half the edge thins out within " + half);
        assertTrue(most <= 40, "most of the edge thins out within " + most);
    }
}
