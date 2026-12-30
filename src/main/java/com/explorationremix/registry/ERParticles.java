package com.explorationremix.registry;

import com.explorationremix.ExplorationRemix;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The cave particles: steam off hot pools, embers off lava, pollen in daylight shafts, (0.8.0) the volcanic smoke of
 * the Galleries and the Wasteland, and (0.9.0) the grit of the quakes and the lava spatter of the eruptions, and the
 * eruptions' lava gobs, fireballs and dark ash, the blasts' ash and the crashes' rock dust, the blasts' flash and the
 * rubble. Spawned by each client.
 */
public final class ERParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, ExplorationRemix.MOD_ID);

    private ERParticles() {}

    public static final RegistryObject<SimpleParticleType> STEAM = PARTICLES.register("steam", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> EMBER = PARTICLES.register("ember", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> POLLEN = PARTICLES.register("pollen", () -> new SimpleParticleType(false));
    /** Seen across the halls, so never held back by distance (the client keeps its own count, SmokeBudget). */
    public static final RegistryObject<SimpleParticleType> VOLCANIC_SMOKE = PARTICLES.register("volcanic_smoke", () -> new SimpleParticleType(true));
    /**
     * 0.9.0: a small grey pebble falling, the quakes' dust in the air and the grit that warns of falling rock (forced by
     * hand only where it warns, so held back by distance and the Particles option otherwise).
     */
    public static final RegistryObject<SimpleParticleType> GRIT = PARTICLES.register("grit", () -> new SimpleParticleType(false));
    /**
     * 0.9.0: a gob of glowing lava thrown up by an eruption's fountain, off a lava bomb in flight, or where something falls
     * into the lava (forced by hand only for the far part of a fountain, so held back by distance and the Particles option
     * otherwise).
     */
    public static final RegistryObject<SimpleParticleType> LAVA_SPATTER = PARTICLES.register("lava_spatter", () -> new SimpleParticleType(false));
    /**
     * 0.9.0 (pack look fixes): a clot of glowing lava half a block to a block across, the body of an eruption's fountain,
     * a vent's lava pops, a bomb's burst and its far trail (forced by hand beyond 32 blocks, as the spatter).
     */
    public static final RegistryObject<SimpleParticleType> LAVA_GOB = PARTICLES.register("lava_gob", () -> new SimpleParticleType(false));
    /** 0.9.0: a ball of fire at a vent's mouth, in its burst's flash and at a bomb's blast. */
    public static final RegistryObject<SimpleParticleType> FIREBALL = PARTICLES.register("fireball", () -> new SimpleParticleType(false));
    /**
     * 0.9.0: a puff of an eruption's dark ash, the plume and the warning's smoke; seen across the Caldera, so never held
     * back by distance (counted in the client's smoke, SmokeBudget, as the volcanic smoke is).
     */
    public static final RegistryObject<SimpleParticleType> ERUPTION_ASH = PARTICLES.register("eruption_ash", () -> new SimpleParticleType(true));
    /** 0.9.0: the dark billow of ash and rock dust a lava bomb's blast throws up. */
    public static final RegistryObject<SimpleParticleType> BLAST_ASH = PARTICLES.register("blast_ash", () -> new SimpleParticleType(false));
    /** 0.9.0: the pale billow of rock dust where a ceiling block crashes down. */
    public static final RegistryObject<SimpleParticleType> ROCK_DUST = PARTICLES.register("rock_dust", () -> new SimpleParticleType(false));
    /**
     * 0.9.0 (eruption effects, round 2): the blaze of a lava bomb's blast and of an eruption's first ticks, and the glow
     * building at a vent's mouth while it warns.
     */
    public static final RegistryObject<SimpleParticleType> FLASH = PARTICLES.register("flash", () -> new SimpleParticleType(false));
    /** 0.9.0 (eruption effects, round 2): a chunk of broken rock thrown out by a blast or a crashed block, tinted as the rock. */
    public static final RegistryObject<SimpleParticleType> RUBBLE = PARTICLES.register("rubble", () -> new SimpleParticleType(false));
    /**
     * 0.20.2: a mote of light lifting off the Deep Gardens' grass and small mushrooms, drifting up as it fades; its colour
     * (0 to 1 each) rides in the speed's three numbers.
     */
    public static final RegistryObject<SimpleParticleType> SPORE = PARTICLES.register("spore", () -> new SimpleParticleType(false));
    /**
     * 0.31.0: a mote of light drifting down from under a jellyfish cap, swaying as it falls and fading; its colour (0 to
     * 1 each) rides in the speed's three numbers, as the spore's.
     */
    public static final RegistryObject<SimpleParticleType> CAP_SPORE = PARTICLES.register("cap_spore", () -> new SimpleParticleType(false));
    /**
     * 0.39.9 (biome overhaul, Phase 2): petals drifting down from wisteria's flowering leaves and blossoms as a cherry's
     * do (client.WisteriaPetals, vanilla's cherry petal's flight), purple and white.
     */
    public static final RegistryObject<SimpleParticleType> WISTERIA_PETALS = PARTICLES.register("wisteria_petals", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> WHITE_WISTERIA_PETALS = PARTICLES.register("white_wisteria_petals", () -> new SimpleParticleType(false));
    /**
     * 0.47.0: light catching on a crystal for a moment, a little four-pointed star that opens and closes where it is; its
     * colour (0 to 1 each) rides in the speed's three numbers, as the spore's.
     */
    public static final RegistryObject<SimpleParticleType> GLINT = PARTICLES.register("glint", () -> new SimpleParticleType(false));
    /**
     * 0.49.3: water dripping in the caves close under swamps and along rivers (client.CaveDrips, which counts and thins it
     * itself): a drop, the rings it makes on still water, a bead of what it breaks into on rock. The drop's three numbers
     * are how far under it it lands, whether on water (1) or rock (0), and the ticks it takes to gather.
     */
    public static final RegistryObject<SimpleParticleType> CAVE_DRIP = PARTICLES.register("cave_drip", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> DRIP_RING = PARTICLES.register("drip_ring", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> DRIP_BEAD = PARTICLES.register("drip_bead", () -> new SimpleParticleType(false));
    /** 0.43.3: a bank of mist lying over the cypress swamps' water (client.SwampMist, which counts and thins them itself). */
    public static final RegistryObject<SimpleParticleType> SWAMP_MIST = PARTICLES.register("swamp_mist", () -> new SimpleParticleType(true));
    /** 0.44.1: a firefly over the Mistfens at night (client.FenFireflies). */
    public static final RegistryObject<SimpleParticleType> FEN_FIREFLY = PARTICLES.register("fen_firefly", () -> new SimpleParticleType(true));
}
