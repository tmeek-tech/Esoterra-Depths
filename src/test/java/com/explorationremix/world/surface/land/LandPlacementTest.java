package com.explorationremix.world.surface.land;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LandPlacementTest {
    @Test
    void everyShrubChecksForSoilBeforeVanillaCanTurnACrownIntoDirt() throws IOException {
        Path land = Path.of("src/main/resources/data/esoterra_depths/worldgen/configured_feature/land");
        for (String wood : List.of("oak", "birch", "dark_oak")) {
            String json = Files.readString(land.resolve("bush_" + wood + ".json"));
            JsonObject selector = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("config");
            for (JsonElement choice : selector.getAsJsonArray("features"))
                checkSoil(choice.getAsJsonObject().getAsJsonObject("feature"), wood);
            checkSoil(selector.getAsJsonObject("default"), wood);
        }
    }

    private static void checkSoil(JsonObject placed, String wood) {
        for (JsonElement entry : placed.getAsJsonArray("placement")) {
            JsonObject filter = entry.getAsJsonObject();
            if (!"minecraft:block_predicate_filter".equals(filter.get("type").getAsString())) continue;
            JsonObject predicate = filter.getAsJsonObject("predicate");
            if (!"minecraft:all_of".equals(predicate.get("type").getAsString())) continue;
            for (JsonElement test : predicate.getAsJsonArray("predicates")) {
                JsonObject p = test.getAsJsonObject();
                if ("minecraft:would_survive".equals(p.get("type").getAsString())
                        && ("minecraft:" + wood + "_sapling").equals(p.getAsJsonObject("state").get("Name").getAsString())) return;
            }
        }
        fail("Missing sapling check for " + wood);
    }

    @Test
    void oneLandmarkCandidatePerCellWithRoomBetweenNeighbours() {
        LandmarkFilter.Grid filter = LandmarkFilter.Grid.CODEC.codec().parse(JsonOps.INSTANCE, JsonParser.parseString("{\"spacing\":16}"))
                .result().orElseThrow();
        Set<BlockPos> sites = new HashSet<>();
        for (int cx = -4; cx < 4; cx++) for (int cz = -4; cz < 4; cz++) {
            int hits = 0;
            for (int x = cx * 16; x < (cx + 1) * 16; x++) for (int z = cz * 16; z < (cz + 1) * 16; z++) {
                if (!filter.candidate(52493, x, z)) continue;
                for (BlockPos site : sites)
                    assertTrue(Math.abs(site.getX() - x) >= 9 || Math.abs(site.getZ() - z) >= 9);
                sites.add(new BlockPos(x, 0, z));
                hits++;
            }
            assertEquals(1, hits);
        }
        assertTrue(sites.stream().allMatch(p -> filter.candidate(52493, p.getX(), p.getZ())));
        assertTrue(sites.stream().anyMatch(p -> !filter.candidate(999, p.getX(), p.getZ())));
    }

    @Test
    void flowerClumpsFollowTheSlopeWithoutCrossingTheDrop() {
        checkSlope(8);
        checkSlope(10);
    }

    private void checkSlope(int reach) {
        DriftPlacement.Pattern drift = DriftPlacement.Pattern.CODEC.codec().parse(JsonOps.INSTANCE, JsonParser.parseString("{\"clumps\":8,\"reach\":" + reach + "}"))
                .result().orElseThrow();
        BlockPos origin = new BlockPos(-16, 70, 31);
        int moved = 0, skipped = 0;
        for (int seed = 0; seed < 100; seed++) {
            List<BlockPos> full = drift.centres(RandomSource.create(seed), origin, (x, z) -> 70).toList();
            assertEquals(8, full.size());
            List<BlockPos> slope = drift.centres(RandomSource.create(seed), origin,
                    (x, z) -> x > -14 ? 55 : 70 + (z - 31) / 3).toList();
            assertEquals(full.stream().filter(p -> p.getX() <= -14)
                    .map(p -> p.above((p.getZ() - 31) / 3)).toList(), slope);
            skipped += full.size() - slope.size();
            moved += (int) slope.stream().filter(p -> p.getY() != origin.getY()).count();
            for (BlockPos p : full) {
                // Leave two blocks for the flower feature itself inside the writable chunk ring.
                assertTrue(Math.abs(p.getX() - origin.getX()) + 2 <= 16);
                assertTrue(Math.abs(p.getZ() - origin.getZ()) + 2 <= 16);
            }
        }
        assertTrue(moved > 0 && skipped > 0);
    }
}
