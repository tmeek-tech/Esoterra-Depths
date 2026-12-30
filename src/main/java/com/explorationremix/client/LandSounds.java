package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.LandMix.Air;
import com.explorationremix.client.LandMix.Around;
import com.explorationremix.client.LandMix.Bed;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.registry.ERSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Locale;

/**
 * The soft sounds of the lands on the surface (0.49.2, Taran: "Can you add subtle atmospheric sounds to overworld biomes?"),
 * on each client. Loops round the listener, up to four at a time, each as loud as {@link LandMix} finds it from what
 * {@link LandSurvey} sees round the player, and small sounds set where they happen ({@link LandCalls}):
 * <ul>
 *     <li><b>Wind</b>: air over open land and its grass, leaves rustling, the deeper sigh of needles, broad wind over
 *     the heights, the still warm air of the deserts. All of them rise and sink with the same gusts
 *     ({@link LandMix#gust}), the same for everyone in a world, stronger in rain and storms, and stir less under snow.</li>
 *     <li><b>Night</b>: a far chorus of crickets in the warm lands (as in the caves, where Taran chose it; none in the firs,
 *     the moors and the snow), frogs in the swamps, which rain sets off by day as well, and in the jungles their insects,
 *     by day too but fewer. A cricket near the player goes quiet as they come close, as in the caves.</li>
 *     <li><b>Water</b>: the sea at its shores, waves running up them, and still water lapping at its banks.</li>
 *     <li><b>Now and then</b>: old trees creak in a gust, snow slides off a bough, and at night something booms far off over
 *     the cypress swamps and the Mistfens.</li>
 * </ul>
 * Behind walls and underground they fade away, but for a little of the deep ones wherever daylight gets in; under water there
 * are none. Everything plays on the ambient channel, which Sound Physics leaves alone, so that one slider holds it all, and
 * spectators hear it as everyone does. The settings are under {@code sounds} in the client's file.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class LandSounds {
    private LandSounds() {}

    private static final LandSurvey SURVEY = new LandSurvey();
    private static final Around AROUND = new Around();
    private static final Air AIR = new Air();
    private static final Bed[] BEDS = Bed.values();
    /** How loud each bed is meant to be and is, 0 to about 1, and its loop, if it plays. */
    private static final float[] TARGET = new float[BEDS.length], LEVELS = new float[BEDS.length];
    private static final Loop[] LOOPS = new Loop[BEDS.length];
    /** Ticks until each may be started again, should the sound engine have dropped it. */
    private static final int[] RETRY = new int[BEDS.length];
    @Nullable private static ClientLevel last;

    /** How deep in the dark under the land's top nothing is looked at any more, in blocks, once all is quiet. */
    private static final int DEEP = 48;

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        // leaving the world stops every sound
        reset();
    }

    @SubscribeEvent
    public static void tagsUpdated(TagsUpdatedEvent event) {
        if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) Minecraft.getInstance().execute(SURVEY::clear);
    }

    private static void reset() {
        Arrays.fill(LOOPS, null);
        Arrays.fill(LEVELS, 0);
        Arrays.fill(TARGET, 0);
        Arrays.fill(RETRY, 0);
        SURVEY.clear();
        SURVEY.clearSky();
        LandCalls.reset();
        last = null;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) {
            if (last != null) reset();
            return;
        }
        if (mc.isPaused()) return;
        if (level != last) {
            // another dimension, or a world joined: nothing carries over from the last, but what plays fades
            SURVEY.clear();
            SURVEY.clearSky();
            LandCalls.reset();
            last = level;
        }
        ERClientConfig settings = ERClientConfig.INSTANCE;
        // with the ambient or master volume at nothing play nothing at all, as the caves' crickets
        boolean audible = mc.options.getSoundSourceVolume(SoundSource.MASTER) > 0 && mc.options.getSoundSourceVolume(SoundSource.AMBIENT) > 0;
        boolean on = settings.landSounds.get() && audible && level.dimension() == Level.OVERWORLD;
        Vec3 eye = player.getEyePosition();
        boolean heard = on && player.isAlive() && look(level, player, eye);
        if (heard) LandMix.mix(AROUND, AIR, TARGET);
        else Arrays.fill(TARGET, 0);
        SoundManager sounds = mc.getSoundManager();
        for (Bed bed : BEDS) {
            int i = bed.ordinal();
            LEVELS[i] = audible ? LandMix.follow(LEVELS[i], TARGET[i], !heard || AIR.underWater) : 0;
            play(sounds, bed, i, (float) (LEVELS[i] * volume(settings, bed.kind)));
        }
        if (heard) LandCalls.tick(level, eye, SURVEY, AROUND, AIR, LEVELS, settings, sounds);
        else LandCalls.hush();
    }

    /** Looks round the player: false where there is no land to hear, deep in the ground or with next to none of it loaded. */
    private static boolean look(ClientLevel level, LocalPlayer player, Vec3 eye) {
        BlockPos at = BlockPos.containing(eye);
        int sky = level.getBrightness(LightLayer.SKY, at);
        if (sky == 0 && level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) - at.getY() > DEEP && quiet()) {
            // far down in a cave: the sky is looked for afresh on the way up
            SURVEY.clearSky();
            return false;
        }
        SURVEY.lookUp(level, eye);
        SURVEY.look(level, eye.x, eye.z);
        AIR.outside = SURVEY.outside();
        AIR.skyLight = sky / 15F;
        AIR.underWater = player.isEyeInFluid(FluidTags.WATER) || player.isEyeInFluid(FluidTags.LAVA);
        AIR.night = LandMix.night(Mth.cos(level.getTimeOfDay(1) * Mth.TWO_PI));
        AIR.rain = level.getRainLevel(1);
        AIR.thunder = level.getThunderLevel(1);
        AIR.gust = LandMix.gust(level.getGameTime());
        return SURVEY.sum(eye.y, level.getSeaLevel(), AROUND);
    }

    private static boolean quiet() {
        for (float v : LEVELS) if (v > 0) return false;
        return true;
    }

    /** Keeps a bed's loop going at a volume, starts it and lets it go. */
    private static void play(SoundManager sounds, Bed bed, int i, float volume) {
        if (RETRY[i] > 0) RETRY[i]--;
        Loop loop = LOOPS[i];
        if (volume <= 0.0015F) {
            if (loop != null) loop.end();
            LOOPS[i] = null;
            return;
        }
        // the sound engine may have dropped it (a reload of the sounds, no room among the streamed ones): start it again,
        // at most every two seconds
        if ((loop == null || loop.isStopped() || !sounds.isActive(loop)) && RETRY[i] == 0) {
            if (loop != null) loop.end();
            LOOPS[i] = loop = new Loop(event(bed), bed.kind == LandMix.Kind.WIND);
            loop.set(volume);
            sounds.play(loop);
            RETRY[i] = 40;
        }
        if (loop != null) loop.set(volume);
    }

    private static SoundEvent event(Bed bed) {
        return switch (bed) {
            case BREEZE -> ERSounds.LAND_BREEZE.get();
            case LEAVES -> ERSounds.LAND_LEAVES.get();
            case PINES -> ERSounds.LAND_PINES.get();
            case HEIGHTS -> ERSounds.LAND_HEIGHTS.get();
            case DRY -> ERSounds.LAND_DRY.get();
            case CRICKETS -> ERSounds.LAND_CRICKETS.get();
            case JUNGLE -> ERSounds.LAND_JUNGLE.get();
            case FROGS -> ERSounds.LAND_FROGS.get();
            case SURF -> ERSounds.LAND_SURF.get();
        };
    }

    private static double volume(ERClientConfig settings, LandMix.Kind kind) {
        return switch (kind) {
            case WIND -> settings.landWind.get();
            case CREATURES -> settings.landCreatures.get();
            case WATER -> settings.landWater.get();
        };
    }

    /** Dev (the shot driver's "! land_sounds"): what the player stands in, what was found round them, and what plays. */
    public static void devLog(Minecraft mc) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) return;
        Vec3 at = player.position();
        String land = level.getNoiseBiome(QuartPos.fromBlock(Mth.floor(at.x)), QuartPos.fromBlock(level.getMaxBuildHeight() - 1),
                QuartPos.fromBlock(Mth.floor(at.z))).unwrapKey().map(k -> k.location().toString()).orElse("?");
        Around a = AROUND;
        ExplorationRemix.LOGGER.info(String.format(Locale.ROOT,
                "[shots] land sounds: at %.1f %.1f %.1f in %s: leaves %.2f needles %.2f grass %.2f snow %.2f sea %.2f wet %.2f dry %.2f crickets %.2f frogs %.2f"
                        + " jungle %.2f old %.2f deep %.2f, exposed %+.2f height %.0f; outside %.2f sky %.2f night %.2f rain %.2f thunder %.2f gust %.2f",
                at.x, at.y, at.z, land, a.leaves, a.needles, a.grass, a.snow, a.sea, a.wet, a.dry, a.crickets, a.frogs, a.jungle, a.oldWoods, a.deepSwamp,
                a.exposed, a.height, AIR.outside, AIR.skyLight, AIR.night, AIR.rain, AIR.thunder, AIR.gust));
        StringBuilder playing = new StringBuilder();
        for (Bed b : BEDS) {
            int i = b.ordinal();
            if (LEVELS[i] > 0 || TARGET[i] > 0) {
                playing.append(String.format(Locale.ROOT, " %s %.3f (to %.3f%s)", b.name().toLowerCase(Locale.ROOT), LEVELS[i], TARGET[i],
                        LOOPS[i] != null && mc.getSoundManager().isActive(LOOPS[i]) ? "" : ", no loop"));
            }
        }
        ExplorationRemix.LOGGER.info("[shots] land sounds: playing{}; {}", playing.isEmpty() ? " nothing" : playing, LandCalls.devLog());
    }

    /** A loop round the listener whose volume this class sets each tick. */
    private static final class Loop extends AbstractTickableSoundInstance {
        Loop(SoundEvent event, boolean wind) {
            super(event, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            volume = 0;
            relative = true;
            attenuation = Attenuation.NONE;
            this.wind = wind;
        }

        private final boolean wind;

        void set(float v) {
            volume = v;
            // a gust is a shade higher as well as louder, a lull lower
            if (wind) pitch = 0.95F + 0.1F * AIR.gust;
        }

        void end() { stop(); }

        @Override
        public void tick() {}

        @Override
        public boolean canStartSilent() { return true; }
    }
}
