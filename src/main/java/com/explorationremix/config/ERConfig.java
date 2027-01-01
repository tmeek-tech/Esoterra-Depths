package com.explorationremix.config;

import com.explorationremix.world.terrain.LayerSettings;
import com.explorationremix.world.terrain.TerrainSettings;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.List;

/**
 * World settings, read when a server starts. Written to {@code config/esoterra_depths-world.toml}. The sizes are
 * starting values, not limits.
 */
public final class ERConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ERConfig INSTANCE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        INSTANCE = new ERConfig(b);
        SPEC = b.build();
    }

    public final ForgeConfigSpec.BooleanValue worldEnabled;
    public final ForgeConfigSpec.IntValue bandThickness;
    public final ForgeConfigSpec.IntValue gateSpacing;
    public final ForgeConfigSpec.DoubleValue passageRadius;
    public final ForgeConfigSpec.DoubleValue landingRadius;
    public final ForgeConfigSpec.IntValue structureFloorY;
    public final ForgeConfigSpec.BooleanValue replaceVanillaCaveBiomes;
    public final ForgeConfigSpec.BooleanValue joinDeadEnds;
    public final ForgeConfigSpec.BooleanValue removeCreateStriations;
    public final ForgeConfigSpec.BooleanValue upperRegions;
    /** The Upper Caves grown from noise (0.13): the switch for all of it, one per shape, and vanilla's worm tunnels. */
    public final ForgeConfigSpec.BooleanValue upperNoise, upperWarrens, upperRifts, upperHalls, upperSinkholes, upperWormTunnels, upperHostRock, upperDenRifts,
            upperMerge, upperKeepOffRivers, upperPlantCavesInRivers, upperKeepOffSeas, upperPaintedCaves, upperGlowwormCaverns, upperFoxfireHollows, upperRiverwornCaves, upperGatherEntrances;
    /** How many of the sinkholes open, 0 to 1 (0.48.1). */
    public final ForgeConfigSpec.DoubleValue upperSinkholeShare;
    public final ForgeConfigSpec.BooleanValue upperSurfaceRavines;
    public final LayerConfig[] layers = new LayerConfig[4];
    // The Basalt Galleries' lava cycle (world.lava.LavaFlood), read while the server runs.
    public final ForgeConfigSpec.BooleanValue lavaCycleEnabled;
    public final ForgeConfigSpec.DoubleValue lavaCycleMinutes, lavaCalm, lavaWarning, lavaRise, lavaFull, lavaDrain;
    public final ForgeConfigSpec.IntValue lavaChecksPerTick, lavaChangesPerTick, lavaRadius;
    // 0.9.0: the Basalt Galleries' quakes (world.quake.Quakes) and the Caldera's eruptions (world.eruption.Eruptions), and
    // 0.5.1's terrain reset (world.lava.TerrainReset), read while the server runs. Keys whose meaning or default changed
    // from 0.8.0's are new names, so Forge drops the old ones from a player's file and writes the new defaults.
    public final ForgeConfigSpec.BooleanValue quakesEnabled, quakeTremors, quakeClimbTremors, quakeTopple, quakeToppleAtOnce;
    public final ForgeConfigSpec.DoubleValue quakeTremorMinSeconds, quakeTremorMaxSeconds, quakeMinMinutes, quakeMaxMinutes, quakeSeconds,
            quakeDebrisNear;
    public final ForgeConfigSpec.IntValue quakeSupportDepth, quakeToppleMax, quakeLowerTicks, quakeDebrisPerQuake, quakeDebrisRadius,
            quakeDebrisWarnTicks, quakeDebrisDamage, quakeDebrisMax;
    public final ForgeConfigSpec.BooleanValue eruptionsEnabled;
    public final ForgeConfigSpec.DoubleValue eruptionMinMinutes, eruptionMaxMinutes, eruptionRisingMinMinutes, eruptionRisingMaxMinutes,
            eruptionWarnSeconds, eruptionBurstSeconds, eruptionBlastPower, eruptionCraterRock, eruptionBombDamage, eruptionBombKnockback,
            eruptionCraterMagma, eruptionRisingScale;
    public final ForgeConfigSpec.IntValue eruptionWakeSeconds, eruptionBombs, eruptionBombsNear, eruptionNearMinBlocks, eruptionNearMaxBlocks,
            eruptionVentNearBias, eruptionVentBurn, eruptionEjecta, eruptionRange, eruptionHeardRange, eruptionFarRange;
    public final ForgeConfigSpec.BooleanValue resetEnabled;
    public final ForgeConfigSpec.BooleanValue terrainSlabs;
    /** 0.38.7: the surface ruins, pockets of a fallen civilization (world.terrain.SurfaceRuins). */
    public final ForgeConfigSpec.BooleanValue surfaceRuins, surfaceSubBiomes, surfaceLayout, surfaceLands, surfaceBuildingSlopes;
    // 0.33.9: Create's layered stone bands out of the Nether (nether.createBands), read when a server starts. 0.36.2: the
    // quartz veins and their keys (quartzVeins, quartzScatter) moved to Esoterra: Core, which draws them.
    public final ForgeConfigSpec.BooleanValue netherCreateBands;
    // 0.34.6: nether gravel in place of the Nether's gravel (nether.gravel), read as each chunk generates
    public final ForgeConfigSpec.BooleanValue netherGravel;
    public final ForgeConfigSpec.IntValue resetChangesPerTick;
    // 0.18.0: vanilla's hostile mobs in groups (creature.groups), read while the server runs.
    public final ForgeConfigSpec.BooleanValue mobGroupsEnabled;
    public final ForgeConfigSpec.IntValue mobGroupMin, mobGroupMax, mobGroupsKept, mobGroupsMost;
    public final ForgeConfigSpec.DoubleValue mobEndermanChance;
    /** 0.39.0: Alex's Mobs' skreechers kept few (creature.Skreechers), read while the server runs. */
    public final ForgeConfigSpec.BooleanValue fewerSkreechers;
    public final ForgeConfigSpec.IntValue skreechersNearPlayer, skreecherSpacing, skreecherSeconds;
    // 0.23.8: vanilla's hostile mobs fight the new way (combat.foes), and players heal after a while unhurt
    // (combat.recovery), read while the server runs.
    public final ForgeConfigSpec.BooleanValue foesEnabled, foesStrikeTogether, foesGlint, foesArmed, foesArmedGuard;
    public final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> foesKinds, foesNetherKinds;
    public final ForgeConfigSpec.DoubleValue foesDamage, foesHealth, foesWindup;
    public final ForgeConfigSpec.IntValue foesStrikers, foesArchers;
    public final ForgeConfigSpec.BooleanValue recoveryEnabled, recoveryReplacesFoodHealing, recoveryOnlyBlows;
    public final ForgeConfigSpec.DoubleValue recoveryDelay, recoveryHearts, recoveryFoodCost;
    public final ForgeConfigSpec.IntValue recoveryMinFood;
    /** A dead player's body (2026-12-03, entity.body.PlayerBody). */
    public final ForgeConfigSpec.BooleanValue bodiesEnabled, bodyKeepXp, bodyEmptyStays, bodyWearsGear;
    public final ForgeConfigSpec.DoubleValue bodyBonesMinutes;
    public final ForgeConfigSpec.EnumValue<BodyLooters> bodyLooters;

    /** Who may open a dead player's body. */
    public enum BodyLooters { ANYONE, OWNER }

    public static final class LayerConfig {
        public final String id;
        public final ForgeConfigSpec.IntValue height;
        public final ForgeConfigSpec.IntValue fluidDepth;
        public final ForgeConfigSpec.DoubleValue heightMin, heightMax, widthMin, widthMax;
        final boolean lava;

        LayerConfig(ForgeConfigSpec.Builder b, LayerSettings d, String heightWord, String widthWord, boolean sizesRead,
                    int minHeight, int maxHeight, int maxFluidDepth) {
            this.id = d.id();
            this.lava = d.lava();
            b.push(d.id());
            // The ranges are what each layer's cave planner can build in (see the layers below). A value outside its range
            // is put back to the default by Forge, which also keeps an older file's 288 for the Basalt Galleries (their
            // height before 0.5) from moving the world's floor 144 blocks down.
            height = b.comment(minHeight == maxHeight
                            ? "Height of the layer in blocks: always " + minHeight + ", the height its caves are built for (another value is put back)."
                            : "Height of the layer in blocks (rounded down to a multiple of 16).")
                    .defineInRange("height", d.height(), minHeight, maxHeight);
            fluidDepth = b.comment("The " + (d.lava() ? "lava" : "water") + " table sits this many blocks above the layer's floor.")
                    .defineInRange("fluidDepth", d.fluidDepth(), 6, maxFluidDepth);
            // Since 0.3 the Deep Gardens and the Basalt Galleries are cave networks that size their own rooms; their four
            // space sizes are kept so old config files still load, but nothing reads them.
            String unused = sizesRead ? "" : " Not used since 0.3: the cave network sizes this layer's rooms itself.";
            heightMin = b.comment("Smallest " + heightWord + "." + unused).defineInRange("spaceHeightMin", d.heightMin(), 8.0, 400.0);
            heightMax = b.comment("Largest " + heightWord + "." + unused).defineInRange("spaceHeightMax", d.heightMax(), 8.0, 400.0);
            widthMin = b.comment("Smallest " + widthWord + "." + unused).defineInRange("spaceWidthMin", d.widthMin(), 8.0, 400.0);
            widthMax = b.comment("Largest " + widthWord + "." + unused).defineInRange("spaceWidthMax", d.widthMax(), 8.0, 400.0);
            b.pop();
        }

        LayerSettings toSettings() {
            double hMin = Math.min(heightMin.get(), heightMax.get()), hMax = Math.max(heightMin.get(), heightMax.get());
            double wMin = Math.min(widthMin.get(), widthMax.get()), wMax = Math.max(widthMin.get(), widthMax.get());
            return new LayerSettings(id, height.get(), fluidDepth.get(), lava, hMin, hMax, wMin, wMax);
        }
    }

    private ERConfig(ForgeConfigSpec.Builder b) {
        TerrainSettings d = TerrainSettings.defaults();
        b.comment("The deep world below the pack's old floor. Changes apply to newly generated chunks.").push("world");
        worldEnabled = b.comment("Extend the overworld down through the four deep layers. Lava in the caves above the old floor turns to water.")
                .define("enabled", true);
        bandThickness = b.comment("Thickness of the unbreakable bands between layers.").defineInRange("bandThickness", d.bandThickness(), 8, 64);
        gateSpacing = b.comment("One gate per band in every square of this many blocks.").defineInRange("gateSpacing", d.gateSpacing(), 320, 4096);
        passageRadius = b.comment("Radius of the twisting gate passages.").defineInRange("passageRadius", d.passageRadius(), 2.5, 12.0);
        landingRadius = b.comment("Radius of the landing chambers at each end of a gate passage.").defineInRange("landingRadius", d.landingRadius(), 8.0, 40.0);
        structureFloorY = b.comment("Strongholds and mineshafts stay above this Y so the End stays reachable.").defineInRange("structureFloorY", -56, -64, 0);
        replaceVanillaCaveBiomes = b.comment("The Upper Caves' entrances and plant caves: Root Vaults a few blocks under forests (frozen at their",
                        "mouths under snowy forests), sinkholes under plains, oasis hollows under deserts and badlands, more lush caves (the Frost Fern",
                        "Grotto under cold ground), and vanilla's deep dark kept out of the pack's caves above the first band (the pack's other",
                        "cave biomes take its place there; the deep dark moved down into the Blue Reaches).")
                .define("replaceVanillaCaveBiomes", true);
        joinDeadEnds = b.comment("Join the blind ends of the pack's caves above the old floor to a cave nearby with a short tunnel, so few",
                        "ways end in a dead end.")
                .define("joinDeadEnds", true);
        upperRegions = b.comment("Carve the Silver Fern Rift and the Ivory Root Cavern into the pack's caves between y -64 and about 0.")
                .define("upperRegions", true);
        removeCreateStriations = b.comment("Remove Create's striped stone layers from the overworld; the layers use Create's stones as patches instead.")
                .define("removeCreateStriations", true);
        layers[0] = new LayerConfig(b, d.layers().get(0), "rift depth", "geode width", true, 64, 512, 64);
        // The Deep Gardens' vent field is built for exactly 192 rows (240 until round 3 of its rework, Taran 2026-11-19:
        // "Reduce the layer height"; the 48 rows came off the bottom of the world, bedrock now at -784): its block tiles
        // hold that many rows and its storeys and depth bands are laid out on them, so a taller layer read past the tiles
        // and crashed generation (0.19.4). The height is fixed; Forge puts any other value, an old file's 240 among
        // them, back to 192.
        layers[1] = new LayerConfig(b, d.layers().get(1), "hall height", "hall width", false, 192, 192, 64);
        // The Wasteland's sheets of tunnels adapt to its height: 64 gives 2, 128 gives 5, 160 gives 6. Its openings into
        // the Galleries fall from 4 over its lava table to 4 under its floor, so a deep table makes them deep pits: 16 at
        // most (10 is what was measured).
        layers[2] = new LayerConfig(b, d.layers().get(2), "cave height", "cave width", false, 64, 160, 16);
        // The Basalt Galleries are built for exactly 144 rows (0.24.2; 128 to 256 before). Their halls, high ground and
        // ramps are laid out up from the lava table (ledges 43 to 62 blocks over it, vaults to about 108, the lava cycle's
        // 40 blocks), and the ways down climb from there to the Wasteland right over the layer's top, so in a taller
        // layer the extra rows stay rock between the two. Ways down with a ramp over 1024 x 1024 blocks of seed 8675309:
        // 75 a km2 at 144 rows, 53 at 160, 32 at 192, 2 at 224, none at 256, where the Galleries' space stopped 95 rows
        // under the Wasteland and few walkable places stood over 80 rows above the lava. Taran's file had kept an early
        // build's 256 (inside the old range, so Forge kept it), and every world Taran made from 0.5 on had that layout,
        // so the Wasteland never led down into the Galleries there. The height is fixed; Forge puts any other value, an
        // old file's 256 among them, back to 144. The lava table may still sit 6 to 24 over the floor (62 to 76 ways
        // down a km2 across that range).
        layers[3] = new LayerConfig(b, d.layers().get(3), "hall height", "hall width", false, 144, 144, 24);
        b.pop();

        b.comment("The Upper Caves grown from noise instead of placed pieces (needs replaceVanillaCaveBiomes). Changes apply to newly",
                "generated chunks. With noiseShapes off, the planned Root Vaults, sinkholes, oasis hollows, Silver Fern Rift and Ivory",
                "Root Cavern of 0.12 come back.").push("upperCaves");
        upperNoise = b.comment("Grow the Upper Caves from noise: the shapes below over the pack's own caves, no planned entrances or set pieces.")
                .define("noiseShapes", true);
        upperWarrens = b.comment("Root warrens: two rolling sheets of looping tunnels 5 to 45 blocks under the ground (the top one just under",
                        "the soil), with root chambers, hanging roots and pools; rooty mouths under forests (snowed in under cold ones).")
                .define("warrens", true);
        upperRifts = b.comment("Rifts: cracks about 10 across and 35 tall, 15 to 55 blocks down, with ledges, a stepped stream and springs, open",
                        "to the sky in places (the Silver Fern Rift's look).")
                .define("rifts", true);
        upperHalls = b.comment("Halls: wide caverns about 60 to 85 blocks down with terraced pools and stalactites (the Ivory Root Cavern's look).")
                .define("halls", true);
        upperSinkholes = b.comment("Sinkholes under plains and sandy hollows under deserts: pits that drop to a lake and open onto the warrens.")
                .define("sinkholes", true);
        upperGatherEntrances = b.comment("Most ways into the caves lie together in the hills and mountains, several caves to a hillside with stretches between",
                        "that have none, and flat land keeps a few. The lands that tell of the caves under them (Rootheave Woods, Karst Fields,",
                        "oases) keep all of theirs, and sunken ways are common under dense woods. Off: a way in opens wherever the land takes one, in the plains as often as in the hills, and",
                        "caves in hillsides only in bare mountains, as before 0.48.1.")
                .define("gatherEntrances", true);
        upperSinkholeShare = b.comment("How many of the sinkholes and sandy hollows open, 0 (none) to 1 (as many as before 0.48.1), the largest first. With",
                        "gatherEntrances on this is for the hills, and flat land has about a third of that.")
                .defineInRange("sinkholeShare", 0.3, 0.0, 1.0);
        upperSurfaceRavines = b.comment("Keep vanilla's ravines that open to the sky. Off: a ravine that would cut the land's surface anywhere along its way",
                        "is left out whole. Those that stay under the ground or open only in the sea's floor are kept either way.")
                .define("surfaceRavines", false);
        upperWormTunnels = b.comment("Keep vanilla's worm tunnels (the cave carver, whose tunnels end blind) above the old floor. Its ravines are surfaceRavines' matter.")
                .define("wormTunnels", false);
        upperMerge = b.comment("Where the shapes meet the pack's own caves (Tectonic's) through rock 3 blocks thick or less, that rock falls away and",
                        "the two open into one cave, and pools, roots and stalactites stay only where the pack's caves leave the rock round",
                        "them whole. Off: the two stay a plain overlay, as before 0.18.5 (thin floors, pools on one-block crusts).")
                .define("mergeWithPackCaves", true);
        upperKeepOffRivers = b.comment("Keep the shapes off the water of Tectonic's underground rivers: under a river's water line each closes a few blocks",
                        "short of it, so no dry tube runs through the water and none of it turns to stone; over the water line the shapes open",
                        "into the river's air. No pool, root, stalactite or biome of the shapes reaches into a river. Off: the shapes run",
                        "through the rivers, as before 0.30.3. No effect without Tectonic.")
                .define("keepOffRivers", true);
        upperPlantCavesInRivers = b.comment("Let the plant caves (lush caves, the Frost Fern Grotto under cold ground) grow in Tectonic's underground rivers,",
                        "as from 0.30.3 to 0.34.8. Off: a river and a few blocks round it keep the biome over them, as Tectonic made them, and",
                        "the pack's own lush caves there take it too. No effect without Tectonic or with noiseShapes off.")
                .define("plantCavesInRivers", false);
        upperKeepOffSeas = b.comment("Keep the root warrens (the Root Vaults' tunnels) off the sea: over the last 70 or so blocks before an ocean or a",
                        "beach they thin out, bending round and coming back (none nearer than about 20), so none runs under the sea floor",
                        "(where they had no Root Vaults and stood empty) and none ends blind. Off: they run on under the sea, bare, as before.")
                .define("keepOffSeas", true);
        upperHostRock = b.comment("Carve the caves near the surface into the ground's own rock: soil 5 to 8 blocks deep (rooted dirt at its base under",
                        "trees) and, in the stone above the deepslate, big blobs of limestone, veridium in the tropics, ochrum under deserts,",
                        "terracotta under badlands, or the stone of the rock land over them (granite, diorite, andesite, basalt). Also works",
                        "with noiseShapes off.")
                .define("hostRock", true);
        upperPaintedCaves = b.comment("The rock under deserts, badlands and the dry lands beside them lies in wavy layers of cream, orange, red and pink,",
                        "and the caves in it are the Painted Caves: open, sandy, with pale crystals, and a lush cave among them here and there.",
                        "Off: plain stone, bare or with lush caves.")
                .define("paintedCaves", true);
        upperGlowwormCaverns = b.comment("The wide halls at the bottom of the Upper Caves, most of them with a lake in them, are the Glowworm Caverns:",
                        "colonies of tiny light blue lights on their ceilings. Off: bare dark halls, as before 0.46.3.")
                .define("glowwormCaverns", true);
        upperFoxfireHollows = b.comment("The caves close under the swamps, down to about 50 blocks under the water, are the Foxfire Hollows: Root Vaults with pale",
                        "green foxfire for light, hanging moss, and still dark pools with mud and peat on their shores. Off: Root Vaults, lush caves",
                        "or bare stone.")
                .define("foxfireHollows", true);
        upperRiverwornCaves = b.comment("The caves under the rivers and their banks, as far down, are those of the land the river runs through (Root Vaults, frozen",
                        "ones in the cold, Painted Caves, lush caves under jungles), with still pools that have shores to walk on. Off: what the",
                        "pack has there, mostly bare stone.")
                .define("riverwornCaves", true);
        upperDenRifts = b.comment("Each Mossback den gate is a deep rift: a ferny crack from the den's ledge on the old floor down into the Blue",
                        "Reaches, with a walkable floor, and the band between the two layers is plain rock you can dig. Off: the den gates' old",
                        "passages through an unbreakable band.")
                .define("denRifts", true);
        b.pop();

        // 0.25.4: the sea rises in one go to the brim of the lower Galleries, after a build-up of quakes. The phases' shares
        // have new names (calmTime and the rest) for their new defaults, so a file written before keeps none of 0.21.6's
        // 15.25, 1.5 and 2.0 (Forge keeps a key's old value while it is in range, and drops keys it no longer knows: the
        // climbs and breakShare of 0.21.6's stepped rise go)
        b.comment("The Basalt Galleries' lava cycle: one lava sea, a smooth surface over the whole layer, that rises over the layer's lava",
                "table in one go and falls back at once, on the layer's own clock, the same for every player. It fills the lower Galleries",
                "to a block under the brim of the ways up into the Wasteland (127 blocks), so the high ground and the ruins go under and",
                "you must climb out. Quakes come closer and closer together before it rises and shake the ground all the way up. Anything",
                "under its surface is in lava. Read while the server runs.")
                .push("lavaCycle");
        lavaCycleEnabled = b.comment("Run the cycle. Turned off, the lava stays down at its table.")
                .define("enabled", true);
        lavaCycleMinutes = b.comment("Length of one cycle in minutes of game time. A change takes effect when the next cycle begins.")
                .defineInRange("cycleMinutes", 20.0, 1.0, 240.0);
        lavaCalm = b.comment("How the cycle is shared out between its phases, in proportion (the defaults are minutes of the 20-minute cycle):",
                "calm, with the lava at its table.").defineInRange("calmTime", 12.75, 0.0, 1000.0);
        lavaWarning = b.comment("Build-up, the lava still at its table: big quakes, the first at its start, each gap two thirds of the last, until",
                "the ground shakes nonstop just before the lava rises (with quakes off: rumbles, shaking and smoke).")
                .defineInRange("buildUpTime", 3.0, 0.0, 1000.0);
        lavaRise = b.comment("Rise: the lava climbs to the brim in one go, steadily, gathering speed at its start and slowing at its end, the",
                "ground shaking nonstop.").defineInRange("riseTime", 3.0, 0.0, 1000.0);
        lavaFull = b.comment("Full: the lava stays at the brim while the land resets.").defineInRange("fullTime", 1.0, 0.0, 1000.0);
        lavaDrain = b.comment("Fall: the lava drops back to its table in one smooth fall.").defineInRange("fallTime", 0.25, 0.0, 1000.0);
        lavaChecksPerTick = b.comment("Most blocks the drain looks at in one tick, over all players: only for lava blocks a build before 0.21.6 left",
                "in the Galleries (the sea was blocks then), which drain when a player comes near.").defineInRange("checksPerTick", 16384, 256, 1_000_000);
        lavaChangesPerTick = b.comment("Most of those blocks the drain changes in one tick, over all players (each one is re-lit and sent to the",
                "players watching it). Both are halved while the server is falling behind.").defineInRange("changesPerTick", 1500, 16, 100_000);
        lavaRadius = b.comment("Those old lava blocks drain in the chunks this far round every player in or near the Galleries. 0: one chunk past",
                "the server's view distance (every chunk a client can see).").defineInRange("playerRadius", 0, 0, 64);
        b.pop();

        b.comment("Earthquakes in the Basalt Galleries: big quakes every few minutes shake the view and drop rock from the ceilings round",
                "the players there; light tremors between them (and, with climbTremors, one wherever someone builds up). All of them make",
                "blocks players placed fall unless natural rock is at most supportDepth blocks under them (pillars, towers, ladders and",
                "bridges fall; steps and low walls stay); under the lava such blocks melt back into it. Rock that falls, and anything that",
                "toppled, goes back with the terrain reset. Read while the server runs.").push("quakes");
        quakesEnabled = b.comment("Have quakes and tremors.").define("enabled", true);
        quakeTremors = b.comment("Light tremors between the big quakes: a short shiver and a little dust that topple placed blocks; no rock falls",
                "from the ceilings.").define("tremors", true);
        quakeTremorMinSeconds = b.comment("Shortest time between two tremors, in seconds.").defineInRange("tremorMinSeconds", 30.0, 5.0, 600.0);
        quakeTremorMaxSeconds = b.comment("Longest time between two tremors (less than tremorMinSeconds counts as it).")
                .defineInRange("tremorMaxSeconds", 60.0, 5.0, 600.0);
        quakeClimbTremors = b.comment("The ground answers a climb: a block placed more than supportDepth over rock brings a tremor round it 1.5 to 3",
                "seconds later (at most once in 5 seconds for each player). Off by default: Taran chose timed tremors only.")
                .define("climbTremors", false);
        quakeMinMinutes = b.comment("Shortest time between two big quakes, in minutes.").defineInRange("minMinutes", 3.0, 0.25, 240.0);
        quakeMaxMinutes = b.comment("Longest time between two big quakes (less than minMinutes counts as it).").defineInRange("maxMinutes", 7.0, 0.25, 240.0);
        quakeSeconds = b.comment("How long a big quake lasts (each a quarter more or less).").defineInRange("seconds", 10.0, 2.0, 60.0);
        quakeTopple = b.comment("Quakes and tremors make placed blocks without support fall.").define("topple", true);
        quakeSupportDepth = b.comment("A placed block stays only with natural rock at most this many blocks under it, with only placed blocks between.")
                .defineInRange("supportDepth", 2, 1, 8);
        quakeToppleAtOnce = b.comment("Placed blocks without that support fall as soon as a player places them or takes their support away, like",
                "sand, not at the next quake or tremor.").define("toppleAtOnce", false);
        quakeToppleMax = b.comment("Most blocks one quake or tremor topples (the rest fall at the next).").defineInRange("toppleMax", 256, 0, 4096);
        quakeLowerTicks = b.comment("A build a player stands on sinks with them one block every this many ticks, so they are not hurt (0: it drops",
                "at once; 1 to 5 count as 6).").defineInRange("lowerTicks", 6, 0, 40);
        quakeDebrisPerQuake = b.comment("Ceiling blocks that come loose round each player in one big quake at full strength (0: none); a quarter of",
                "them bring 1 to 3 neighbours. Only with the terrain reset on.").defineInRange("debrisPerQuake", 16, 0, 64);
        quakeDebrisRadius = b.comment("How far from a player ceiling rock comes loose, in blocks.").defineInRange("debrisRadius", 24, 4, 64);
        quakeDebrisNear = b.comment("Share of them that land within 8 blocks of the player.").defineInRange("debrisNear", 0.3, 0.0, 1.0);
        quakeDebrisWarnTicks = b.comment("Ticks of grit and a crack before a block drops.").defineInRange("debrisWarnTicks", 20, 0, 100);
        quakeDebrisDamage = b.comment("Most damage a falling block does to whoever it lands on (2 for each block it fell; 8 is 4 hearts). It breaks",
                "on them and is gone.").defineInRange("debrisDamage", 8, 0, 40);
        quakeDebrisMax = b.comment("Most blocks that fall from the ceilings in one quake, over all players.").defineInRange("debrisMax", 128, 0, 1024);
        b.pop();

        b.comment("Eruptions in the Caldera of the Basalt Galleries: a vent smokes and rumbles, then throws up a fountain of lava and lava bombs",
                "that blow craters in the rock. Only Calderas near players erupt (those within farRange as shows heard from afar); they",
                "wake as the lava rises. Craters go back with the terrain reset; with it off, bombs blow none. Read while the server",
                "runs.").push("eruptions");
        eruptionsEnabled = b.comment("Have eruptions.").define("enabled", true);
        eruptionMinMinutes = b.comment("Shortest time between two eruptions of one Caldera while the lava is calm, warns or drains (0: none then).")
                .defineInRange("minMinutes", 3.0, 0.0, 240.0);
        eruptionMaxMinutes = b.comment("Longest time between them then.").defineInRange("maxMinutes", 7.0, 0.0, 240.0);
        eruptionRisingMinMinutes = b.comment("Shortest time between two eruptions while the lava rises and stands full (0: none then).")
                .defineInRange("risingMinMinutes", 1.0, 0.0, 240.0);
        eruptionRisingMaxMinutes = b.comment("Longest time between them then.").defineInRange("risingMaxMinutes", 2.0, 0.0, 240.0);
        eruptionWakeSeconds = b.comment("When the lava starts to rise, each Caldera erupts within this many seconds unless one is due sooner.")
                .defineInRange("wakeSeconds", 40, 0, 600);
        eruptionWarnSeconds = b.comment("Smoke and rumbling before the burst, in seconds.").defineInRange("warnSeconds", 4.0, 0.0, 30.0);
        eruptionBurstSeconds = b.comment("How long the fountain lasts (each a quarter more or less).").defineInRange("burstSeconds", 10.0, 2.0, 60.0);
        eruptionBombs = b.comment("Lava bombs one eruption throws, on average (0: none).").defineInRange("bombs", 10, 0, 64);
        eruptionBombsNear = b.comment("Of them, how many come down near a player in the Caldera (never near one on a stack top, a ledge or the shore).")
                .defineInRange("bombsNear", 2, 0, 8);
        eruptionNearMinBlocks = b.comment("Closest such a bomb lands to the player, in blocks.").defineInRange("nearMinBlocks", 3, 0, 16);
        eruptionNearMaxBlocks = b.comment("Farthest (less than nearMinBlocks counts as it).").defineInRange("nearMaxBlocks", 8, 1, 24);
        eruptionVentNearBias = b.comment("Vents nearer the players erupt more often: a vent this many blocks from the nearest player erupts half as",
                "often as one beside them (0: all alike).").defineInRange("ventNearBias", 48, 0, 256);
        eruptionBlastPower = b.comment("Power of a lava bomb's blast (a creeper's is 3): its reach, its knockback and the size of its crater. 0: bombs",
                "only splash.").defineInRange("blastPower", 3.0, 0.0, 6.0);
        eruptionCraterRock = b.comment("How hard the Galleries' rock is to a bomb (vanilla basalt is 4.2, stone 6): lower blows bigger craters. At",
                "blastPower 3, 0.5 blows about 60 blocks, 3 deep.").defineInRange("craterRock", 0.5, 0.05, 10.0);
        eruptionBombDamage = b.comment("Share of a vanilla blast's damage a bomb does to players and creatures (1: a creeper's at blastPower 3).")
                .defineInRange("bombDamage", 0.6, 0.0, 2.0);
        eruptionBombKnockback = b.comment("Share of the blast's push a bomb gives players and creatures.").defineInRange("bombKnockback", 1.0, 0.0, 1.0);
        eruptionVentBurn = b.comment("Damage every half second, with fire, to whoever stands in an erupting vent's mouth.").defineInRange("ventBurn", 4, 0, 20);
        eruptionEjecta = b.comment("Rocks a bomb's crater throws out.").defineInRange("ejecta", 3, 0, 8);
        eruptionCraterMagma = b.comment("Chance a crater keeps a magma block at its bottom.").defineInRange("craterMagma", 0.5, 0.0, 1.0);
        eruptionRisingScale = b.comment("How much bigger the fountain and the plume are while the lava rises and stands full.")
                .defineInRange("risingScale", 1.5, 1.0, 3.0);
        eruptionRange = b.comment("A Caldera erupts while a player in or near the Galleries is within this many blocks of one of its vents (bombs",
                "only within the server's simulation distance).").defineInRange("range", 192, 32, 320);
        eruptionHeardRange = b.comment("Players within this many blocks of an erupting vent see and hear it.").defineInRange("heardRange", 256, 64, 2048);
        eruptionFarRange = b.comment("Players farther than heardRange from an erupting vent, up to this many blocks, hear it from afar: a muffled boom",
                "and a low far roar, fainter with the distance (faintly in the Wasteland's lowest caves). A Caldera this near a player",
                "erupts too, a show with no bombs, when none of its vents is within range. 0: eruptions are heard only within",
                "heardRange, and only Calderas within range erupt.").defineInRange("farRange", 800, 0, 2048);
        b.pop();

        b.comment("The Basalt Galleries' terrain reset: while the lava stands full, everything changed in the Galleries since the last reset",
                "(by players, quakes and eruptions) is put back as it was generated, round the players there; other chunks catch up when a",
                "player comes near. Only runs with the lava cycle. Read while the server runs.").push("terrainReset");
        resetEnabled = b.comment("Reset the Galleries' terrain once a cycle.").define("enabled", true);
        resetChangesPerTick = b.comment("Most blocks the reset puts back in one tick, over all players (halved while the server is falling behind).")
                .defineInRange("changesPerTick", 2048, 16, 100_000);
        b.pop();

        b.comment("Vanilla's hostile mobs in groups of their own kind, each kind in its own home: the undead (zombies, skeletons, husks, strays,",
                "drowned) only in ruin sites at night (the surface ruins' towns and now and then their roads, trail and ocean ruins, ruined",
                "portals, desert and jungle temples; not villages); spider packs and witch covens in dark oak forests; creepers and slimes in the",
                "green Upper Caves (lush caves, Rootvaults, Silver Fern Rifts, the Frost Fern Grotto); nowhere else but a lone enderman now and",
                "then. Spawners, structures' own spawns (witch huts, monuments, outposts), patrols, phantoms, the Nether and the End are",
                "untouched. Read while the server runs.").push("mobGroups");
        mobGroupsEnabled = b.comment("Bring vanilla's hostile mobs out in groups. Off: vanilla's own spawning, as before.").define("enabled", true);
        mobGroupMin = b.comment("Fewest in a group (a witch coven is always two).").defineInRange("groupMin", 3, 2, 8);
        mobGroupMax = b.comment("Most in a group.").defineInRange("groupMax", 5, 2, 12);
        mobGroupsKept = b.comment("Groups of each home kept round a player (within 96 blocks of it).").defineInRange("groupsKept", 2, 0, 8);
        mobGroupsMost = b.comment("Most groups of each home round a player: the one past those kept comes only now and then.")
                .defineInRange("groupsMost", 3, 1, 10);
        mobEndermanChance = b.comment("Chance each second that a lone enderman comes out near a player with none within 128 blocks (only where",
                "the biome has endermen, and only where it is dark enough).").defineInRange("endermanChance", 0.02, 0.0, 1.0);
        b.pop();

        b.comment("Alex's Mobs' creatures in this world (0.39.0). Read while the server runs; does nothing without Alex's Mobs.").push("alexsMobs");
        fewerSkreechers = b.comment("Keep Alex's Mobs' skreechers few in the Deep Dark. Alex's Mobs files them as creatures, so the game's limit",
                "on monsters never counts them and the Deep Dark fills with them. Spawners, spawn eggs and commands are untouched. Off:",
                "as Alex's Mobs spawns them.").define("fewerSkreechers", true);
        skreechersNearPlayer = b.comment("Most skreechers within 128 blocks of a player (as far out as the game puts monsters) while more come",
                "out by themselves (0: none do).").defineInRange("skreechersNearPlayer", 4, 0, 64);
        skreecherSpacing = b.comment("No new one comes out within this many blocks of another.").defineInRange("skreecherSpacing", 32, 0, 128);
        skreecherSeconds = b.comment("Seconds between new ones coming out round a player.").defineInRange("skreecherSeconds", 30, 0, 3600);
        b.pop();

        b.comment("Vanilla's hostile mobs fight the new way (0.23.8): every blow winds up first, about half a second you can read, with a glint",
                "and a sound, so it can be parried or stepped out of; each kind has a move of its own (zombies lunge into a slam, skeletons",
                "aim ahead, back off and kick, spiders crouch and pounce and drop from above, creepers rush once lit, endermen blink behind",
                "you, witches' bottles can be parried back, big slimes hurt only where they slam down); a group circles you and takes turns.",
                "Of the Nether's, wither skeletons, piglins, zombified piglins and piglin brutes do too (0.34.0); its others and the End's",
                "are untouched. Read while the server runs; stats change as mobs load.").push("foes");
        foesEnabled = b.comment("Have vanilla's hostile mobs fight the new way. Off: as vanilla made them (mobs already loaded keep their new",
                "fight until they unload).").define("enabled", true);
        foesKinds = b.comment("The kinds that do: zombie (husks, zombie villagers, drowned too), skeleton (strays too), spider, cave_spider,",
                "creeper, enderman, witch, slime, pillager, vindicator.").defineList("kinds",
                java.util.Arrays.stream(com.explorationremix.combat.foes.FoeKind.values()).filter(k -> !k.nether).map(k -> k.key).toList(),
                o -> o instanceof String str && com.explorationremix.combat.foes.FoeKind.byKey(str) != null
                        && !com.explorationremix.combat.foes.FoeKind.byKey(str).nether);
        foesNetherKinds = b.comment("And of the Nether's (0.34.0): wither_skeleton, zombified_piglin, piglin (a crossbow's bolt gets a tell too),",
                "piglin_brute.").defineList("netherKinds",
                java.util.Arrays.stream(com.explorationremix.combat.foes.FoeKind.values()).filter(k -> k.nether).map(k -> k.key).toList(),
                o -> o instanceof String str && com.explorationremix.combat.foes.FoeKind.byKey(str) != null
                        && com.explorationremix.combat.foes.FoeKind.byKey(str).nether);
        foesDamage = b.comment("Their blows (and skeletons' arrows) are this much harder; vindicators, piglin brutes, pillagers, witches and",
                "creepers stay as they were.").defineInRange("damage", com.explorationremix.combat.foes.FoeRules.DAMAGE, 0.25, 4.0);
        foesHealth = b.comment("They have this much more health.").defineInRange("health", com.explorationremix.combat.foes.FoeRules.HEALTH, 0.25, 4.0);
        foesWindup = b.comment("How long their wind-ups are (1: about half a second for a zombie's slam).").defineInRange("windup", 1.0, 0.3, 3.0);
        foesGlint = b.comment("A glint at a mob's eyes as it winds up (the sound and the pose come either way).").define("glint", true);
        foesStrikers = b.comment("Most mobs winding up blows at one player at a time; the rest circle and wait their turn (0: no limit, all",
                "rush in).").defineInRange("strikers", com.explorationremix.combat.foes.FoeRules.STRIKERS, 0, 16);
        foesStrikeTogether = b.comment("Mobs that reach a player at once wind up together instead of taking turns.").define("strikeTogether", false);
        foesArchers = b.comment("Most skeletons and strays shooting at one player at a time; the rest keep their distance and wait their turn,",
                "first come first (0: no limit, each shoots at will).").defineInRange("archers", com.explorationremix.combat.foes.FoeRules.ARCHERS, 0, 16);
        foesArmed = b.comment("Zombies, skeletons, vindicators and the Nether's (wither skeletons, piglins, zombified piglins and brutes) with a",
                "sword or an axe in hand fight with it: chains of quick cuts and, about one turn in three, a strong attack that breaks",
                "a guard it isn't parried by (0.33.4). Off: they fight as they do bare-handed, the blade's damage still theirs.").define("armed", true);
        foesArmedGuard = b.comment("And with a sword they put up a guard to some of your light swings: they block about one in four (a third",
                "lands) and parry about one in six (it stops your blow, throws you back a step, and they cut back at once). A strong",
                "attack, a jump attack or an axe's slam breaks their guard.").define("armedGuard", true);
        b.pop();

        b.comment("Players' health comes back after a while unhurt (0.23.8), so it takes a run of blows to kill. Read while the server runs.")
                .push("recovery");
        recoveryEnabled = b.comment("Heal after a while unhurt. Off: only vanilla's healing from food.").define("enabled", true);
        recoveryDelay = b.comment("Seconds unhurt before health starts coming back.").defineInRange("delaySeconds", 5.0, 0.5, 120.0);
        recoveryHearts = b.comment("Hearts a second it comes back at.").defineInRange("heartsPerSecond", 2.0, 0.05, 40.0);
        recoveryFoodCost = b.comment("What healing costs in food, as a share of what vanilla's food healing costs for as much health (1.5",
                "hunger points a heart).").defineInRange("foodCost", 1.0 / 3.0, 0.0, 4.0);
        recoveryMinFood = b.comment("Hunger points needed to heal (more than 3 drumsticks, as sprinting needs; 0: heal even starving).")
                .defineInRange("minFood", 7, 0, 20);
        recoveryReplacesFoodHealing = b.comment("Vanilla's slow healing from a full food bar goes (it would heal you mid-fight).")
                .define("replacesFoodHealing", true);
        recoveryOnlyBlows = b.comment("Only blows from mobs and players restart the wait; falls, fire, poison and drowning hurt but don't.")
                .define("onlyBlows", false);
        b.pop();

        b.comment("A dead player's body (0.36.0): it falls as a ragdoll and lies where it comes to rest, holding what they dropped laid",
                "out as their inventory was, wearing their armour and holding what was in their hands; it turns to bones after a while",
                "(its look only: no skeleton comes) and crumbles away once it is emptied. It takes no harm and never despawns. Read",
                "while the server runs.").push("bodies");
        bodiesEnabled = b.comment("A player who dies leaves a body that keeps their things until it's looted. Off: their things drop on the",
                "ground as vanilla's do (the ragdoll still falls, and goes in a puff as a mob's does).").define("enabled", true);
        bodyBonesMinutes = b.comment("Minutes of the world's time after the death that the body turns to bones.")
                .defineInRange("bonesMinutes", 20.0, 0.0, 100000.0);
        bodyLooters = b.comment("Who may open a body: ANYONE, or its OWNER (and operators).").defineEnum("whoLoots", BodyLooters.ANYONE);
        bodyKeepXp = b.comment("The dead player's experience stays in their body, for whoever opens it first. Off: it spills out as orbs, as",
                "vanilla's does.").define("keepXp", false);
        bodyEmptyStays = b.comment("A body with nothing in it (keepInventory on, or nothing to drop) still lies there and turns to bones; a",
                "right click clears it. Off: it goes in a puff after a few seconds, as a mob's does.").define("emptyStays", true);
        bodyWearsGear = b.comment("A body wears its armour and holds what was in its hands until those are taken out of it. Off: it lies",
                "bare, everything inside.").define("wearsGear", true);
        b.pop();

        b.comment("The surface. Changes apply to newly generated chunks.").push("surface");
        surfaceRuins = b.comment("Ruins of a fallen civilization on the surface, in pockets of eight to fourteen about 900 blocks apart: worn",
                        "foundations, broken walls and column stumps, a low centrepiece, now and then a stair down to a buried room;",
                        "about one ruin in ten has a chest. Off: no new pockets (the ones already built stay).")
                .define("ruins", true);
        surfaceSubBiomes = b.comment("The biome overhaul's sub-biomes (from 0.39.8): each vanilla biome's land split among its sub-biomes, edges",
                        "and rare hidden landscapes, as the datapacks list them (esoterra_depths/sub_biome). Off: every column keeps the",
                        "biome the pack gives it. Needs the deep world. Changes apply to newly generated chunks; chunks already made keep",
                        "their biomes, so a border may show where old and new chunks meet.")
                .define("subBiomes", true);
        surfaceLayout = b.comment("Lay the surface's biomes out so that each suits the ones beside it (from 0.46.0): snow only where the climate or",
                        "the mountain is cold enough, belts of moor, prairie and thorn scrub between green, dry and desert lands, and",
                        "coasts and rivers that match the land behind them, as the datapacks chart them (esoterra_depths/land_layout). Off:",
                        "the game's own biome table places them. The terrain is the same either way. Needs subBiomes. Changes apply to",
                        "newly generated chunks; a border may show where old and new chunks meet.")
                .define("landLayout", true);
        surfaceLands = b.comment("Use Esoterra's colours, ground, rocks, pools and vegetation on every land, coast, river and sea. They",
                        "replace most of vanilla's vegetation there, and all of William Wythers' Overhauled Overworld's features where",
                        "that is installed. Off: the lands keep vanilla's features and the pack's. Read on server start. Changes",
                        "affect new chunks.")
                .define("lands", true);
        surfaceBuildingSlopes = b.comment("Set villages, outposts and whatever else is put together from pieces on the ground into the land (from 0.49.4): the",
                        "land runs up to their walls in slopes of its own soil and plants, up to 23 blocks long, and a house goes up or down",
                        "with its plot. Off: the game's own way, houses on mounds and plinths of bare rock with sheer sides. No effect with",
                        "noiseShapes or mergeWithPackCaves off.")
                .define("buildingSlopes", true);
        b.pop();

        b.comment("Fixes where other mods meet. Changes apply to newly generated chunks.").push("compat");
        terrainSlabs = b.comment("Keep Terrain Slabs' slabs made of the ground they lie on when a later feature changes that ground, cover them",
                        "with the snow features lay beside them, and lay none inside powder snow or in place of a fluid other than",
                        "water (so the Deep Gardens' oil pools stay full to the rim). Does nothing without Terrain Slabs.")
                .define("terrainSlabs", true);
        b.pop();

        b.comment("The Nether's rock. Changes apply to newly generated chunks.").push("nether");
        // a new key, not 0.33.3's "bands" (the mod's own big lenses, on by default): Forge drops the old key from a
        // player's file, so a file written by 0.33.3 cannot bring bands back
        netherCreateBands = b.comment("Create's own layered stone bands in the Nether (small balls of scoria and scorchia stripes from y 40 to 90).",
                        "Off: the Nether has no stone bands.")
                .define("createBands", false);
        netherGravel = b.comment("Nether gravel (gravel in netherrack's reds that falls like gravel and burns forever like netherrack) wherever",
                        "the Nether's generation, or any mod's in it, makes gravel: the beaches by the lava sea, the patches in basalt",
                        "deltas and soul sand valleys, and the blobs through the netherrack. Off: the Nether keeps vanilla's gravel.")
                .define("gravel", true);
        b.pop();
    }

    public TerrainSettings toSettings() {
        List<LayerSettings> ls = new ArrayList<>();
        for (LayerConfig lc : layers) ls.add(lc.toSettings());
        return new TerrainSettings(bandThickness.get(), gateSpacing.get(), passageRadius.get(), landingRadius.get(), List.copyOf(ls));
    }
}
