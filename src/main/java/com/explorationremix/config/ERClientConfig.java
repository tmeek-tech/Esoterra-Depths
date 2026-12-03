package com.explorationremix.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Per-player settings for how the deep world looks and sounds: {@code config/explorationremix-client.toml}. */
public final class ERClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ERClientConfig INSTANCE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        INSTANCE = new ERClientConfig(b);
        SPEC = b.build();
    }

    public final ForgeConfigSpec.BooleanValue caveFog;
    public final ForgeConfigSpec.DoubleValue fogDistance;
    public final ForgeConfigSpec.BooleanValue caveParticles;
    public final ForgeConfigSpec.BooleanValue caveLight;
    /**
     * The view shakes in the Basalt Galleries while the lava is about to rise and rising (client.LavaWarnings), in quakes
     * and tremors and when an eruption bursts nearby (0.9.0).
     */
    public final ForgeConfigSpec.BooleanValue screenShake;
    /** The view shakes when a rune blast, a slam or a stagger goes off near you, and kicks when your hit lands (client.rune.fx.RuneCamera). */
    public final ForgeConfigSpec.BooleanValue runeShake;
    /** How strong that shaking is, 0 to 1 (0.9.0). */
    public final ForgeConfigSpec.DoubleValue shakeStrength;
    /** Which light tremors this player feels (0.9.0; big quakes always shake). */
    public final ForgeConfigSpec.EnumValue<TremorEffects> tremorEffects;
    /** Where the Upper Caves' crickets sing (client.UpperCaveSounds, 0.20.9; key {@code cricketCaves} since 0.21.1). */
    public final ForgeConfigSpec.EnumValue<Crickets> crickets;
    /** A cricket near the player (two in a big cave) sings now and then and goes quiet as they come close (0.20.9). */
    public final ForgeConfigSpec.BooleanValue nearCrickets;
    /** Vanilla hostiles' bodies posed for their wind-ups, blows, flinches, reels and walks (client.foes, 0.23.8). */
    public final ForgeConfigSpec.BooleanValue foePoses;
    /** A vanilla mob killed (a monster, an animal, a villager, a golem, a fish) falls as a ragdoll, limp at its joints, and lies a while before its puff (client.ragdoll, 0.32.x). */
    public final ForgeConfigSpec.BooleanValue ragdolls;
    /** How long a fallen body lies still before vanilla's puff takes it, in seconds. */
    public final ForgeConfigSpec.DoubleValue ragdollSeconds;
    /**
     * A sword or an axe swings through plants instead of cutting them, and only a sneaking click cuts one
     * (client.combat.SwingClient; Taran 2026-12-03).
     */
    public final ForgeConfigSpec.BooleanValue swingThroughPlants;
    /** The plants a blade passes through throw off a few bits and rustle (client.combat.PlantRustle, 0.35.4). */
    public final ForgeConfigSpec.BooleanValue plantRustle;

    /** Which light tremors and climb answers a player feels ({@code tremorEffects}). */
    public enum TremorEffects {
        /** Every one, in full. */
        ALL,
        /** In full only those that topple something within 32 blocks; one in three of the rest faintly. */
        WHERE_BLOCKS_FALL,
        /** None (big quakes and a build's creak still play). */
        NONE
    }

    /** Where the Upper Caves' crickets sing ({@code cricketCaves}). */
    public enum Crickets {
        /** Only in the mod's own upper caves, where the birds were before 0.20.9 (Taran's card pick, the default). */
        MOD_CAVES_ONLY,
        /** In every cave above the first deep layer, the pack's own caves too, once the player is well underground. */
        EVERY_UPPER_CAVE,
        /** Nowhere. */
        OFF
    }

    private ERClientConfig(ForgeConfigSpec.Builder b) {
        b.push("caves");
        caveFog = b.comment("Tint the distance in the deep layers with each biome's fog colour.").define("caveFog", true);
        fogDistance = b.comment("How far you can see through cave fog, in blocks (steam and smoke are thicker).").defineInRange("fogDistance", 160.0, 24.0, 512.0);
        caveParticles = b.comment("Steam over hot pools, embers and ash in the Basalt Galleries, the dust of quakes and the smoke of eruptions.",
                "Turned off, an eruption's fountain stays (thinner) and the grit that warns of falling rock still shows.").define("caveParticles", true);
        caveLight = b.comment("Tint the light of glowing blocks with each deep biome's own colour: cold blue in the Blue Reaches, red in",
                "the Rust Springs and the Basalt Galleries.").define("caveLight", true);
        b.pop();
        b.push("sounds");
        // 0.20.9 called this "crickets", with every upper cave as its default; under a new key a file written then takes
        // the new default, and Forge drops the old key as one it no longer knows
        crickets = b.comment("Where crickets sing in the Upper Caves: only in the mod's own upper caves, where the birds were before",
                "(the Root Vaults, Silver Fern Rifts, Ivory Root Caverns, sinkholes and oasis hollows); in every cave above the",
                "first deep layer, the pack's own lush, dripstone and plain caves too, once you are well underground; or nowhere.",
                "Never in the frozen caves.")
                .defineEnum("cricketCaves", Crickets.MOD_CAVES_ONLY);
        // 0.28.1 to 0.30.4 left this key out: the near crickets were taken for the bird noises Taran asked to be rid of,
        // which were the upper caves' water drips. An older file keeps its value; one written then takes the default again
        nearCrickets = b.comment("Let a cricket (two in a big cave) sing now and then from the rock near you while the chorus plays.",
                "Each goes quiet when you come within a few blocks and sings again once you have passed.").define("nearCrickets", true);
        b.pop();
        b.push("lavaCycle");
        screenShake = b.comment("Shake the view in the Basalt Galleries while the lava is about to rise and rising, in quakes and tremors, and",
                "when an eruption bursts nearby (scaled by the game's Distortion Effects).").define("screenShake", true);
        shakeStrength = b.comment("How strong that shaking is.").defineInRange("shakeStrength", 1.0, 0.0, 1.0);
        tremorEffects = b.comment("Which light tremors you feel: all of them; in full only those that topple something near you, with one in",
                "three of the rest felt faintly; or none (big quakes still shake).").defineEnum("tremorEffects", TremorEffects.WHERE_BLOCKS_FALL);
        b.pop();
        b.push("runes");
        runeShake = b.comment("Shake the view a little when a rune blast, a wall slam or a stagger goes off near you, and kick it when your own",
                "hit lands (scaled by the game's Distortion Effects setting).").define("runeShake", true);
        b.pop();
        b.push("fights");
        foePoses = b.comment("Pose vanilla's hostile mobs for their moves: the wind-up before each blow, the blow, the stumble after a miss,",
                "a flinch when hit, a sway while reeling, their breath standing, and each zombie's own shamble and a skeleton's stalk. Turn it off if another mod",
                "animates them (the wind-ups still have their sound and glint).").define("foePoses", true);
        ragdolls = b.comment("A mob you kill falls as a ragdoll (vanilla's monsters, animals, villagers, golems and fish, and other mods' mobs",
                "drawn on vanilla's models): limp at its joints, thrown by the blow, tumbling down slopes and steps, and lying a few",
                "seconds before vanilla's puff takes it. Skeletons fall apart into bones, spiders curl up on their backs and dead fish",
                "float belly up. Only this game sees it (walking into a body, swinging at it, an arrow or a blast moves it).").define("ragdolls", true);
        ragdollSeconds = b.comment("How long a fallen body lies still before it puffs away, in seconds.")
                .defineInRange("ragdollSeconds", 2.5, 0.5, 60.0);
        swingThroughPlants = b.comment("A sword or an axe swings through grass, flowers, ferns, crops, vines, lichen and other plants instead of",
                "cutting them, so a click at a mob behind them is always a swing. Sneak and click to cut a plant. Turned off, a click",
                "cuts the plant under the crosshair whenever no creature is in the swing's reach, as before 0.35.4.").define("swingThroughPlants", true);
        plantRustle = b.comment("The plants a blade passes through throw off a few bits of leaf the way it went, with a soft rustle; the plants",
                "stay whole. Your swings, other players' and armed mobs', and the ring of an axe's slam.").define("plantRustle", true);
        b.pop();
    }
}
