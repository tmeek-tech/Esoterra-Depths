package com.explorationremix.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Per-player settings for how the deep world looks and sounds: {@code config/esoterra_depths-client.toml}. */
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
    /** The glowworms' lights mirrored on the lakes under them (client.render.GlowwormMirror, 0.46.3). */
    public final ForgeConfigSpec.BooleanValue glowwormReflections;
    /** How much water drips from the ceilings of the caves close under swamps and along rivers, and how loud (client.CaveDrips, 0.49.3). */
    public final ForgeConfigSpec.DoubleValue drips, dripVolume;
    /** Light runs through the Deep Dark's plants from whatever makes a noise (client.SculkRipples, 0.51.1). */
    public final ForgeConfigSpec.BooleanValue sculkRipples;
    /**
     * Vary the green of neighbouring crowns in woodland, mountain and dry biomes (client.LeafTints).
     */
    public final ForgeConfigSpec.BooleanValue leafShades;
    /** Banks of mist over the cypress swamps' water (client.SwampMist, 0.43.3), in the Cloud Forest (0.44.0) and the Mistfens (0.44.1). */
    public final ForgeConfigSpec.BooleanValue swampMist;
    /** Fireflies over the Mistfens at night (client.FenFireflies, 0.44.1). */
    public final ForgeConfigSpec.BooleanValue fenFireflies;
    /**
     * With Distant Horizons: deep in a layer, its far land is drawn alone, caves and all (client.dh.DhLink, 0.38.9).
     */
    public final ForgeConfigSpec.BooleanValue dhLayers;
    /** With Distant Horizons: the cave fog reaches into its far land, and what the fog hides is not drawn (0.38.9). */
    public final ForgeConfigSpec.BooleanValue dhFog;
    /** With Distant Horizons: how many slabs a far column gets while deep in a layer ({@code dhCaveDetail}, 0.39.3). */
    public final ForgeConfigSpec.EnumValue<CaveDetail> dhCaveDetail;
    /** With Distant Horizons: new far land is made only in the layers it can be seen from (client.dh.FarCaves, 0.45.7). */
    public final ForgeConfigSpec.BooleanValue dhOnlySeenLayers;
    /** With Distant Horizons: the whole view of new land at once in wide, rough pieces, before any of it is made finely (client.dh.FarPace, 0.49.9). */
    public final ForgeConfigSpec.BooleanValue dhWideFirst;
    public final ForgeConfigSpec.BooleanValue dhFarTrees;
    public final ForgeConfigSpec.BooleanValue dhFarBuildings;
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
    /** The soft sounds of the lands on the surface (client.LandSounds, 0.49.2), and how loud each kind of them is, 0 to 2. */
    public final ForgeConfigSpec.BooleanValue landSounds;
    public final ForgeConfigSpec.DoubleValue landWind, landCreatures, landWater;
    /** Vanilla hostiles' bodies posed for their wind-ups, blows, flinches, reels and walks (client.foes, 0.23.8). */
    public final ForgeConfigSpec.BooleanValue foePoses;
    /** A vanilla mob killed (a monster, an animal, a villager, a golem, a fish) falls as a ragdoll, limp at its joints, and lies a while before its puff (client.ragdoll, 0.32.x). */
    public final ForgeConfigSpec.BooleanValue ragdolls;
    /** How long a fallen body lies still before vanilla's puff takes it, in seconds. */
    public final ForgeConfigSpec.DoubleValue ragdollSeconds;
    /** Players die as ragdolls too (a dead player's body stays until it's looted: entity.body, client.ragdoll.PlayerBodies, 2026-12-03). */
    public final ForgeConfigSpec.BooleanValue playerRagdolls;
    /** When you die the view pulls back from your eyes to watch your body fall, until you respawn. */
    public final ForgeConfigSpec.BooleanValue deathView;
    /** Players' moves in third person (client.player.PlayerMotion, 2026-12-03) and how big they are. */
    public final ForgeConfigSpec.BooleanValue playerMotion, climbMotion, eatMotion, airMotion, idleMotion, flinchMotion, playerSwings;
    public final ForgeConfigSpec.DoubleValue playerMotionScale;
    public final ForgeConfigSpec.EnumValue<Landing> landingMotion;
    /**
     * A sword or an axe swings through plants instead of cutting them, and only a sneaking click cuts one
     * (client.combat.SwingClient; Taran 2026-12-03).
     */
    public final ForgeConfigSpec.BooleanValue swingThroughPlants;
    /** The plants a blade passes through throw off a few bits and rustle (client.combat.PlantRustle, 0.35.8). */
    public final ForgeConfigSpec.BooleanValue plantRustle;
    /** How finely the busiest creatures are drawn far from the camera ({@code creatureDetail}, 0.38.2). */
    public final ForgeConfigSpec.EnumValue<CreatureDetail> creatureDetail;

    /**
     * Distant Horizons' vertical quality while the camera is deep in a layer (client.dh.DhLink, 0.39.3): each far column
     * gets that many slabs (near the camera and far out) for the layer's caves. Never lower than the player's own.
     */
    public enum CaveDetail {
        /** The player's own vertical quality (at Distant Horizons' default, MEDIUM: 6 slabs near, 4 far out). */
        YOURS,
        /** HIGH: 12 to 16 slabs near, 8 far out. */
        HIGH,
        /** VERY_HIGH: 12 to 32 near, 12 far out. */
        VERY_HIGH,
        /** EXTREME: 32 to 64 near, 16 far out. */
        EXTREME
    }

    /**
     * How finely the mod's busiest creatures are drawn far from the camera ({@code creatureDetail}, 0.38.2): from
     * afar an Ember Urchin's thirty spines bend in fewer pieces and its ball has fewer facets
     * (creature.body.EmberRig#sharedFar), and, lighter still, a bat is drawn without its feet and with flat ears.
     */
    public enum CreatureDetail {
        /** Every piece at every distance. */
        FULL(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY),
        /** Urchins with fewer pieces past 32 blocks, where the two lie under a pixel apart (the default). */
        BALANCED(32.0, Double.POSITIVE_INFINITY),
        /** That from 16 blocks, and bats past 24 blocks without feet and with flat ears. */
        LIGHT(16.0, 24.0);

        /** Past these many blocks from the camera an urchin and a bat are drawn lighter (never, infinite). */
        public final double urchinsFrom, batsFrom;

        CreatureDetail(double urchinsFrom, double batsFrom) {
            this.urchinsFrom = urchinsFrom;
            this.batsFrom = batsFrom;
        }
    }

    /** The detail the creatures are drawn at now (BALANCED before the config is read). */
    public static CreatureDetail creatureDetail() {
        return SPEC.isLoaded() ? INSTANCE.creatureDetail.get() : CreatureDetail.BALANCED;
    }

    /** How a player lands from a drop in third person ({@code landing}). */
    public enum Landing {
        /** A crouch as deep as the drop was long, and back up (Taran's card's first choice). */
        SCALED,
        /** The same small dip from any drop. */
        DIP,
        /** None: vanilla's. */
        NONE
    }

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
        glowwormReflections = b.comment("Mirror the glowworms' lights on the dark lakes under them, and theirs and the glowworm threads' on the Deep Gardens' oil pools.",
                "(With a shader pack on only the oil: the pack's water has reflections of its own.)")
                .define("glowwormReflections", true);
        drips = b.comment("How much water drips from the ceilings of the caves close under swamps and along rivers, and in Tectonic's underground",
                "rivers: 1 is the usual, 0 none.").defineInRange("drips", 1.0, 0.0, 4.0);
        dripVolume = b.comment("How loud the drops are where they land: 0 to only see them fall.").defineInRange("dripVolume", 1.0, 0.0, 2.0);
        sculkRipples = b.comment("Light runs in rings through the Deep Dark's plants from whatever makes a noise there: steps, broken blocks,",
                "creatures. Off, only the lilies' folding tells of it.").define("sculkRipples", true);
        b.pop();
        b.comment("How the lands on the surface look.").push("lands");
        leafShades = b.comment("Vary the greens of neighbouring crowns in temperate woods, mountain conifers, acacias and palms.",
                "Turn off to use the same shade across a biome. Reload chunks (F3+A) to update trees already in view.").define("leafShades", true);
        swampMist = b.comment("Banks of mist lying over the water of the swamps, most of it in the cypress swamps and the Mistfens, thicker at night and in rain, and",
                "drifting among the trees of the Cloud Forest and over the Fern Gullies' streams.").define("swampMist", true);
        fenFireflies = b.comment("Fireflies over the Mistfens on dry nights, and a few over the other swamps.").define("fenFireflies", true);
        b.pop();
        b.comment("How the deep layers look far away with Distant Horizons installed. Nothing here does anything without it.")
                .push("distantHorizons");
        dhLayers = b.comment("Deep in a layer, draw the far land of that layer alone, its caves open, instead of the whole height of the",
                "world with every cave filled in with rock. The far land is redrawn when you go down or up into another layer.",
                "Off, Distant Horizons draws the deep world as it would any other.").define("dhLayers", true);
        dhFog = b.comment("Carry the cave fog on into the far land, in the fog's colour, and leave undrawn the far land the fog hides",
                "(all of it in thick fog). Needs caveFog on. Off, Distant Horizons keeps its own fog, which turns off the cave",
                "fog everywhere while it is installed.").define("dhFog", true);
        dhCaveDetail = b.comment("How many slabs each far column of the layer gets while you are deep in it (Distant Horizons' vertical",
                "quality, set only there and never saved to its settings): more keeps more of a far cave's floors and ceilings",
                "open, and costs some memory and drawing. YOURS: your own Distant Horizons setting (MEDIUM by default: 6 near,",
                "4 far out). HIGH: 12 to 16 near, 8 far out. VERY_HIGH: 12 far out. EXTREME: 16 far out. Never lowers yours.")
                .defineEnum("dhCaveDetail", CaveDetail.HIGH);
        dhOnlySeenLayers = b.comment("Make new far land only in the layers you can see it from. On the surface that is the surface world and its",
                "caves, about four times as fast as making every layer. Deep in a layer, where the fog lets you see that far, it",
                "is that layer too, filled in around you as you go down. In your own worlds only (not opened to LAN), and only",
                "with dhLayers on. Off, far land is made the whole height of the world at once: slower everywhere, but a deep",
                "layer's far caves are there the moment you come down.").define("dhOnlySeenLayers", true);
        dhWideFirst = b.comment("Show the whole far view of new land at once in a few wide, rough pieces (the shape of the land, its ground and",
                "its trees), then finer, and last the land near you with all that grows on it: not while you fly fast, and while",
                "the game is busy only on the cores that have nothing else to do. Off, it comes as Distant Horizons makes it:",
                "everything within some 400 blocks finely before the land beyond it, and none at all while you fly fast or the",
                "game is busy. In your own worlds only (not opened to LAN), with Distant Horizons 3.3, and only with dhLayers and",
                "dhOnlySeenLayers on.").define("dhWideFirst", true);
        dhFarTrees = b.comment("Trees on the first rough far land, where the land's own will stand once it is made finely. Off, it is bare until",
                "then, and comes sooner.").define("dhFarTrees", true);
        dhFarBuildings = b.comment("Villages, outposts, ruins and other buildings on the rough far land, where they stand. Off, each shows only once you",
                "come within some 400 blocks of it and its land is made finely.").define("dhFarBuildings", true);
        b.pop();
        b.comment("How finely things are drawn. Lighter settings help a slower computer.").push("detail");
        creatureDetail = b.comment("How finely the busiest creatures are drawn far from you. FULL: every piece at every distance. BALANCED:",
                "a Heliozoa past 32 blocks has its spines bent in fewer pieces and a ball of fewer facets, under a pixel",
                "apart from the full one there and well under half the drawing. LIGHT: that from 16 blocks, and bats past 24",
                "blocks drawn without feet and with flat ears.").defineEnum("creatureDetail", CreatureDetail.BALANCED);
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
                "Each goes quiet when you come within a few blocks and sings again once you have passed. The same for the one in the",
                "grass now and then on a warm night.").define("nearCrickets", true);
        landSounds = b.comment("Soft sounds of the land on the surface, from what is round you, the hour and the weather: wind in the grass, in leaves",
                "and firs and over the heights, a far chorus of crickets on warm nights, frogs in the swamps, the jungle's insects, the sea",
                "at its shores, lakes and rivers lapping, and now and then an old tree creaking or snow sliding off a bough. They fade",
                "away indoors and underground. The game's Ambient/Environment volume turns them up and down too.").define("landSounds", true);
        landWind = b.comment("How loud the wind is, the creak of old trees and the slide of snow with it (1 as made, 0 off, 2 twice as loud).")
                .defineInRange("landWindVolume", 1.0, 0.0, 2.0);
        landCreatures = b.comment("How loud the crickets, the frogs, the jungle's insects and the far call over the deep swamps are.")
                .defineInRange("landCreaturesVolume", 1.0, 0.0, 2.0);
        landWater = b.comment("How loud the sea is, and the lapping of lakes and rivers.").defineInRange("landWaterVolume", 1.0, 0.0, 2.0);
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
        playerRagdolls = b.comment("Players fall as ragdolls when they die, as mobs do, and a body that keeps their things lies where it came to",
                "rest (a server with bodies turned off lets it puff away as a mob's).").define("playerRagdolls", true);
        deathView = b.comment("When you die the view pulls back from your eyes to watch your body fall, and stays on it until you respawn.")
                .define("deathView", true);
        swingThroughPlants = b.comment("A sword or an axe swings through grass, flowers, ferns, crops, vines, lichen and other plants instead of",
                "cutting them, so a click at a mob behind them is always a swing. Sneak and click to cut a plant. Turned off, a click",
                "cuts the plant under the crosshair whenever no creature is in the swing's reach, as before 0.35.8.").define("swingThroughPlants", true);
        plantRustle = b.comment("The plants a blade passes through throw off a few bits of leaf the way it went, with a soft rustle; the plants",
                "stay whole. Your swings, other players' and armed mobs', and the ring of an axe's slam.").define("plantRustle", true);
        b.pop();
        b.comment("How players move as seen in third person (yourself in F5, and everyone else): first person is never changed.").push("players");
        playerMotion = b.comment("Players move naturally, as the armed mobs do: their weight shifts as they walk and turn, arms swing with",
                "a lag, and the moves below. Off: vanilla's poses.").define("motion", true);
        playerMotionScale = b.comment("How big those moves are (1 natural; 1.6 bigger and more dramatic; 0.55 subtle).")
                .defineInRange("motionScale", 1.0, 0.0, 2.0);
        climbMotion = b.comment("Climbing a ladder or vines hand over hand, legs stepping in turn.").define("climb", true);
        eatMotion = b.comment("Eating brings the food to the mouth in bites; drinking tips the bottle and the head back.").define("eat", true);
        landingMotion = b.comment("Landing from a drop: SCALED (a crouch as deep as the drop was long), DIP (the same small dip from any",
                "drop) or NONE.").defineEnum("landing", Landing.SCALED);
        airMotion = b.comment("In the air, arms go out for balance, waving on a long fall.").define("air", true);
        idleMotion = b.comment("Standing still, players breathe and shift their weight now and then.").define("idle", true);
        flinchMotion = b.comment("A player who is hit jolts away from the blow.").define("flinch", true);
        playerSwings = b.comment("Attacks move the whole body: swings coil and step through with the hips, chest and free arm, carry past",
                "and settle; a fist or a tool strikes its own blow (a jab, a pick's chop, a shovel's thrust). Off: the swinging arm",
                "and chest alone, and vanilla's swing for anything but a sword or an axe.").define("swings", true);
        b.pop();
    }
}
