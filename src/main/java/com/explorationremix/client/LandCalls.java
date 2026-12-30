package com.explorationremix.client;

import com.explorationremix.client.LandMix.Air;
import com.explorationremix.client.LandMix.Around;
import com.explorationremix.client.LandMix.Bed;
import com.explorationremix.client.UpperCaveSounds.Hush;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.registry.ERSounds;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * The small sounds of the lands on the surface ({@link LandSounds}), each set in the world where it happens, so that it
 * comes from something: a wave running up the shore, water lapping at a bank, an old tree creaking in a gust, snow sliding
 * off a bough (a little of it is seen to fall), a cricket in the grass, something booming far off over a swamp at night.
 * None plays indoors or underground. The water's come every few seconds, hardly over the loops they belong to; the others
 * leave a good while between.
 */
public final class LandCalls {
    private LandCalls() {}

    /** The kinds, and between how many ticks one follows another where there is something to make it. */
    private enum Call {
        WAVE(60, 140), LAP(28, 90), CREAK(900, 2600), BOOM(1600, 4200), SNOW(500, 1600), CRICKET(500, 1500);

        final int least, most;
        /** Ticks until the next, and how many there have been in this world (for {@link #devLog}). */
        int rest, count;

        Call(int least, int most) {
            this.least = least;
            this.most = most;
        }

        void restart(RandomSource random) { rest = least + random.nextInt(most - least); }
    }

    private static final RandomSource RANDOM = RandomSource.create();
    /** The one cricket singing from the grass near the player, if any. */
    @Nullable private static Cricket cricket;
    /** Snow sifting down from a bough: from where, and for how many ticks more. */
    @Nullable private static Vec3 sifting;
    private static int siftingFor;
    private static String lastCall = "none";

    /** Another world: nothing is due at once in it. */
    static void reset() {
        hush();
        cricket = null;
        sifting = null;
        for (Call c : Call.values()) {
            c.rest = c.least / 2 + RANDOM.nextInt(c.most - c.least);
            c.count = 0;
        }
    }

    /** Where nothing is heard of the land (indoors, underground, another dimension). */
    static void hush() {
        if (cricket != null) cricket.quiet();
        cricket = null;
    }

    /**
     * A tick of them all.
     *
     * @param levels how loud each of the loops is now, by {@link Bed#ordinal}: the waves go with the surf, a near cricket
     *               with the chorus
     */
    static void tick(ClientLevel level, Vec3 eye, LandSurvey survey, Around around, Air air, float[] levels, ERClientConfig settings, SoundManager sounds) {
        float out = air.underWater ? 0 : air.outside * Mth.sqrt(air.outside);
        float wind = LandMix.wind(air);
        float ofWind = out * settings.landWind.get().floatValue(), ofWater = out * settings.landWater.get().floatValue();
        float ofCreatures = out * settings.landCreatures.get().floatValue();
        float surf = Math.min(1, levels[Bed.SURF.ordinal()]);
        if (surf > 0.12F && due(Call.WAVE)) wave(level, eye, ofWater * surf * (0.75F + 0.25F * wind));
        if (around.wet > 0.004F && due(Call.LAP)) lap(level, eye, survey, ofWater * (0.55F + 0.35F * wind));
        // an old tree creaks as the wind leans on it: it waits for a gust
        if (around.oldWoods > 0.12F && around.trees() > 0.15F && due(Call.CREAK, air.gust > 0.6F)) creak(eye, survey, level, ofWind);
        if (around.deepSwamp > 0.25F && air.night > 0.8F && air.rain < 0.5F && due(Call.BOOM)) boom(level, eye, survey, ofCreatures);
        if (around.snow > 0.1F && around.trees() > 0.06F && due(Call.SNOW, air.gust > 0.35F)) snow(level, eye, survey, ofWind);
        sift(level);
        cricket(level, eye, survey, sounds, ofCreatures, settings.nearCrickets.get() && levels[Bed.CRICKETS.ordinal()] > 0.4F && around.dry < 0.3F);
    }

    private static boolean due(Call call) { return due(call, true); }

    /** Whether the next of a kind is to be heard now; {@code moment}: whether this is a good moment for it, or it waits on. */
    private static boolean due(Call call, boolean moment) {
        if (call.rest > 0) call.rest--;
        if (call.rest > 0 || !moment) return false;
        call.restart(RANDOM);
        return true;
    }

    /** A wave up the shore: where land and water meet along one of a few ways from the player, 3 to 30 blocks off. */
    private static void wave(ClientLevel level, Vec3 eye, float volume) {
        for (int k = 0; k < 4; k++) {
            double a = RANDOM.nextDouble() * Math.PI * 2, dx = Math.cos(a), dz = Math.sin(a);
            boolean wet = water(level, Mth.floor(eye.x), Mth.floor(eye.z)) != DRY;
            int last = DRY;
            for (double d = 1; d <= 30; d += 1.5) {
                int x = Mth.floor(eye.x + dx * d), z = Mth.floor(eye.z + dz * d), y = water(level, x, z);
                if (y != DRY == wet) {
                    last = y;
                    continue;
                }
                if (d < 3) break;
                play(level, Call.WAVE, x + 0.5, (wet ? last : y) + 0.5, z + 0.5, volume, 0.94F + 0.12F * RANDOM.nextFloat());
                return;
            }
        }
    }

    /** Still water lapping at a bank within a dozen blocks or so: of a lake or a river, not of a ditch, a well or a puddle. */
    private static void lap(ClientLevel level, Vec3 eye, LandSurvey survey, float volume) {
        int i = survey.find(LandSurvey.WATER, LandSurvey.SEA, eye.x, eye.z, 0, 18, RANDOM.nextInt(LandSurvey.SPOTS));
        if (i < 0) return;
        int x = survey.x(i), z = survey.z(i), y = water(level, x, z), wide = 0;
        if (y == DRY) return;
        for (int k = 0; k < 9; k++) if (water(level, x + 3 * (k % 3 - 1), z + 3 * (k / 3 - 1)) == y) wide++;
        if (wide < 6) return;
        double a = RANDOM.nextDouble() * Math.PI * 2, dx = Math.cos(a), dz = Math.sin(a);
        for (int d = 1; d <= 10; d++) {
            int bx = Mth.floor(x + 0.5 + dx * d), bz = Mth.floor(z + 0.5 + dz * d);
            if (water(level, bx, bz) == y) continue;
            double off = Math.hypot(bx + 0.5 - eye.x, bz + 0.5 - eye.z);
            if (off > 1.5 && off < 15) play(level, Call.LAP, bx + 0.5, y + 0.8, bz + 0.5, volume, 0.95F + 0.1F * RANDOM.nextFloat());
            return;
        }
    }

    /** An old tree's wood creaking, 7 to 26 blocks off, a little way up. */
    private static void creak(Vec3 eye, LandSurvey survey, ClientLevel level, float volume) {
        int from = RANDOM.nextInt(LandSurvey.SPOTS);
        int i = survey.find(LandSurvey.OLD_WOODS | LandSurvey.BROAD, 0, eye.x, eye.z, 7, 26, from);
        if (i < 0) i = survey.find(LandSurvey.OLD_WOODS | LandSurvey.NEEDLES, 0, eye.x, eye.z, 7, 26, from);
        if (i < 0) return;
        double y = Math.min(eye.y + 1 + RANDOM.nextInt(6), survey.y(i) - 1.5);
        play(level, Call.CREAK, survey.x(i) + 0.5, y, survey.z(i) + 0.5, volume, 0.93F + 0.12F * RANDOM.nextFloat());
    }

    /** Something booming far off over the swamp, always at its own pitch: it is one creature's voice, not a scatter of notes. */
    private static void boom(ClientLevel level, Vec3 eye, LandSurvey survey, float volume) {
        int i = survey.find(LandSurvey.DEEP_SWAMP, 0, eye.x, eye.z, 36, 62, RANDOM.nextInt(LandSurvey.SPOTS));
        if (i >= 0) play(level, Call.BOOM, survey.x(i) + 0.5, survey.y(i), survey.z(i) + 0.5, volume, 1);
    }

    /** Snow sliding off a bough 4 to 18 blocks off, under the lowest leaves of a laden crown there; some of it sifts down. */
    private static void snow(ClientLevel level, Vec3 eye, LandSurvey survey, float volume) {
        int i = survey.find(LandSurvey.LADEN, 0, eye.x, eye.z, 4, 18, RANDOM.nextInt(LandSurvey.SPOTS));
        if (i < 0) return;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = survey.y(i); y > survey.y(i) - 16; y--) {
            BlockState s = level.getBlockState(p.set(survey.x(i), y, survey.z(i)));
            if (s.is(BlockTags.LEAVES) || s.getBlock() instanceof SnowLayerBlock || y == survey.y(i) && s.isAir()) continue;
            if (!s.isAir()) return;     // the trunk, or the ground: no bough to slide off
            sifting = new Vec3(p.getX() + 0.5, y + 0.95, p.getZ() + 0.5);
            siftingFor = 14;
            play(level, Call.SNOW, sifting.x, sifting.y, sifting.z, volume, 0.92F + 0.16F * RANDOM.nextFloat());
            return;
        }
    }

    private static void sift(ClientLevel level) {
        if (sifting == null) return;
        BlockParticleOption fine = new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SNOW_BLOCK.defaultBlockState());
        for (int k = siftingFor > 9 ? 3 : 1; k > 0; k--) {
            level.addParticle(fine, sifting.x + RANDOM.nextDouble() * 1.2 - 0.6, sifting.y - RANDOM.nextDouble() * 0.3, sifting.z + RANDOM.nextDouble() * 1.2 - 0.6, 0, 0, 0);
        }
        if (--siftingFor <= 0) sifting = null;
    }

    private static final int DRY = Integer.MIN_VALUE;

    /** The height of the water that lies open to the sky in a column, or {@link #DRY}. */
    private static int water(ClientLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
        BlockState s = level.getBlockState(new BlockPos(x, y, z));
        return s.getFluidState().is(FluidTags.WATER) && !s.is(BlockTags.LEAVES) ? y : DRY;
    }

    private static void play(ClientLevel level, Call call, double x, double y, double z, float volume, float pitch) {
        if (volume < 0.02F) return;
        call.count++;
        lastCall = String.format(Locale.ROOT, "%s at %.0f %.0f %.0f, volume %.2f", call.name().toLowerCase(Locale.ROOT), x, y, z, volume);
        level.playLocalSound(x, y, z, switch (call) {
            case WAVE -> ERSounds.LAND_WAVE.get();
            case LAP -> ERSounds.LAND_LAP.get();
            case CREAK -> ERSounds.LAND_CREAK.get();
            case BOOM -> ERSounds.LAND_CALL.get();
            case SNOW -> ERSounds.LAND_SNOW.get();
            case CRICKET -> ERSounds.LAND_CRICKET.get();
        }, SoundSource.AMBIENT, volume, pitch, false);
    }

    /** Dev (the shot driver's "! land_sounds soon"): the next of each kind is due now, as soon as its moment comes. */
    public static void devSoon() {
        for (Call c : Call.values()) c.rest = 0;
    }

    /** For {@link LandSounds#devLog}: how many of each there have been, and the last. */
    static String devLog() {
        StringBuilder s = new StringBuilder("placed so far:");
        for (Call c : Call.values()) s.append(' ').append(c.count).append(' ').append(c.name().toLowerCase(Locale.ROOT)).append(',');
        return s.append(" the last ").append(lastCall).toString();
    }

    // ================================================================================================ a cricket in the grass

    /** While the far chorus is up, one cricket at a time sings a few bouts from the grass near the player, and then none for a while. */
    private static void cricket(ClientLevel level, Vec3 eye, LandSurvey survey, SoundManager sounds, float volume, boolean sing) {
        if (cricket != null && (!sing || cricket.done(eye))) hush();
        if (cricket != null) {
            cricket.tick(eye, sounds, volume);
            return;
        }
        if (!sing || volume < 0.1F || !due(Call.CRICKET)) return;
        int i = survey.find(LandSurvey.GRASS, LandSurvey.WATER | LandSurvey.DRY, eye.x, eye.z, 8, 17, RANDOM.nextInt(LandSurvey.SPOTS));
        if (i < 0 || Math.abs(survey.y(i) - eye.y) > 8) return;
        Call.CRICKET.count++;
        cricket = new Cricket(new Vec3(survey.x(i) + 0.5, survey.y(i) + 0.3, survey.z(i) + 0.5), 0.96F + 0.08F * RANDOM.nextFloat(), 1 + RANDOM.nextInt(3));
        lastCall = String.format(Locale.ROOT, "cricket at %.0f %.0f %.0f, volume %.2f", cricket.at.x, cricket.at.y, cricket.at.z, volume);
    }

    /** One cricket: sings a bout, rests, sings another; goes quiet as the player comes close, as the caves' do ({@link Hush}). */
    private static final class Cricket {
        private final Vec3 at;
        private final float pitch;
        private final Hush hush = new Hush();
        private int bouts, rest;
        @Nullable private Voice voice;

        Cricket(Vec3 at, float pitch, int bouts) {
            this.at = at;
            this.pitch = pitch;
            this.bouts = bouts;
        }

        /** Whether it has sung its bouts, or the player has walked off. */
        boolean done(Vec3 eye) { return voice == null && bouts <= 0 || at.distanceTo(eye) > 30; }

        void tick(Vec3 eye, SoundManager sounds, float volume) {
            Hush.Change change = hush.tick(at.distanceTo(eye));
            if (change == Hush.Change.FELL_QUIET) quiet();
            // a moment's wait before it starts again, as if it were making sure
            if (change == Hush.Change.MAY_SING) rest = 60 + RANDOM.nextInt(80);
            if (voice != null) {
                voice.set(volume);
                if (voice.isStopped() || !sounds.isActive(voice)) {
                    voice = null;
                    rest = 160 + RANDOM.nextInt(280);
                }
            } else if (bouts > 0 && !hush.quiet() && --rest <= 0) {
                bouts--;
                voice = new Voice(at, pitch, volume);
                sounds.play(voice);
            }
        }

        /** Stops at once, as a cricket does, with a moment's fade so that it never clicks. */
        void quiet() {
            if (voice != null) voice.fading = true;
            voice = null;
        }
    }

    /** A bout of the cricket's, at its spot in the grass. */
    private static final class Voice extends AbstractTickableSoundInstance {
        private float target;
        private boolean fading;

        Voice(Vec3 at, float pitch, float volume) {
            super(ERSounds.LAND_CRICKET.get(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            x = at.x;
            y = at.y;
            z = at.z;
            this.pitch = pitch;
            this.volume = target = volume;
            looping = false;
            delay = 0;
            relative = false;
            attenuation = Attenuation.LINEAR;
        }

        void set(float v) { target = v; }

        @Override
        public void tick() {
            volume += Mth.clamp((fading ? 0 : target) - volume, fading ? -0.25F : -0.08F, 0.08F);
            if (fading && volume <= 0) stop();
        }

        @Override
        public boolean canStartSilent() { return true; }
    }
}
