package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.registry.ERParticles;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.world.lava.LavaCycle;
import com.explorationremix.world.lava.LavaNet;
import com.explorationremix.world.lava.LavaPlane;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * The lava cycle's warning signs, on each client: no clock on the screen, only the layer itself telling you, as the
 * rain does in Rain World. Played only in the Basalt Galleries, and stronger the nearer you are to the lava's surface.
 * <ul>
 *     <li><b>Warning</b>, the build-up (the lava still at its table): the lava's surface bubbling and bursting more and
 *     more, with pops, smoke and embers. Since 0.25.4 the quakes are the build-up's warning (Taran's card: "no, quakes
 *     are the warning"); since 0.29.6 the lava's own tremor lies over them ({@link LavaTremor}): a throbbing shiver of
 *     the view and a deep hum through the rock, faint at first, growing and climbing in pitch toward the rise, and the
 *     lava's deep rumbles now and then between the quakes, each swelling the tremor (never a jolt: the jolts are the
 *     quakes'). With the quakes off, as before: deep rumbles through the rock, far apart at first and closer and louder
 *     toward the rise, each with a jolt of the view over a slight tremor that grows.</li>
 *     <li><b>Rise</b>, in one go since 0.25.4 (in climbs with breaks between them from 0.21.6): a continuous low surge
 *     that swells as the lava gathers speed and sinks as it slows into the brim, and lava popping and smoking all over
 *     its surface; the nonstop quake shakes the ground, and the lava's tremor and hum are at their strongest over it
 *     (with quakes off, a gentle steady shake and a rumble now and then).</li>
 *     <li><b>Full</b>: heavy smoke over the lava while the surge dies away.</li>
 *     <li><b>Fall</b> (the drain, now one quick drop): a deep rumble and a jolt as it goes, the surge with it, and
 *     hissing and steam off the wet basalt the lava has just left, which go on cooling a while into the calm.</li>
 * </ul>
 * The server tells the client where the cycle is ({@link LavaNet.Sync}) on joining, on each phase change and every
 * few seconds; in between the client counts on with its own game time, and so does the client's lava plane
 * ({@link LavaPlane#CLIENT}, set here from each sync), which the warnings follow. The shake goes to the view through
 * {@link CameraShake}, with the quakes' and eruptions' (the client's screenShake and shakeStrength and the game's
 * Distortion Effects, none while the clock is held, for pictures); particles follow caveParticles. The lava's tremor is
 * felt as the quakes are, in full in the Galleries and fading out over the rows above ({@link Shake#height}), and more
 * strongly the nearer the lava's surface.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class LavaWarnings {
    private LavaWarnings() {}

    @Nullable private static LavaNet.Sync sync;
    @Nullable private static LavaCycle cycle;
    /** The client's game time when the last sync came, or MIN_VALUE until a level is there to read it from. */
    private static long syncedAt = Long.MIN_VALUE;
    private static int ticks;
    /** The view's shake in degrees, now and a tick ago (CameraShake draws between them), and the jolt decaying in it. */
    private static float shake, shakeBefore, jolt;
    private static int nextRumble = 100;
    /** Sounds left this second, so a busy surface does not pile up pops and hisses. */
    private static int pops, hisses;
    @Nullable private static Surge surge;
    /**
     * The lava's own tremor over the quakes (0.29.6, {@link LavaTremor}): its size in degrees now and a tick ago, its
     * pulse's phase now and a tick ago (in cycles, kept under 1) and throbs a second, the next of its rumbles, the age of
     * the last rumble's swell (-1: none) and its hum.
     */
    private static float throb, throbBefore;
    private static double pulse, pulseBefore, pulseRate = LavaTremor.RATE_FROM;
    private static int nextLavaRumble = LavaTremor.RUMBLE_FIRST, swellAge = -1;
    @Nullable private static Hum hum;
    /** The tremor's size closes on its target by this share a tick (about a second to settle). */
    static final float THROB_EASE = 0.1F;
    /** The phase a tick ago. */
    @Nullable private static LavaCycle.Phase lastPhase;
    /** The wet basalt goes on steaming this many ticks into the calm after the fall. */
    static final int COOL_AFTER = 400;
    /** The rise's surge never sinks under this share as the lava gathers speed or slows, and the full phase's starts from it. */
    static final float SURGE_FLOOR = 0.35F;
    /** The steam off the wet basalt is looked for this far under and over the player, in rows. */
    static final int COOL_UNDER = 16, COOL_OVER = 24;
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos ABOVE = new BlockPos.MutableBlockPos();

    /** A sync from the server (on the main thread). */
    public static void accept(LavaNet.Sync s) {
        sync = s.on() ? s : null;
        cycle = s.on() ? s.cycle() : null;
        ClientLevel level = Minecraft.getInstance().level;
        syncedAt = level != null ? level.getGameTime() : Long.MIN_VALUE;
        plane();
    }

    /** The client's lava plane follows the last sync from the moment it came (off without one, or before a level is there). */
    private static void plane() {
        LavaNet.Sync s = sync;
        LavaCycle c = cycle;
        if (s == null || c == null) {
            LavaPlane.CLIENT.off();
            return;
        }
        if (syncedAt == Long.MIN_VALUE) return;
        LavaPlane.CLIENT.set(c, s.tableY(), s.top(), s.bottom(), s.tick(), syncedAt, s.frozen());
    }

    /** The server's last word on the cycle (its rows: the lava table, the Galleries' top), or null when it does not run here. */
    @Nullable
    public static LavaNet.Sync lastSync() { return sync; }

    /** Where the cycle is now, as far as this client knows, or null when it does not run here. */
    @Nullable
    private static LavaCycle.State now(ClientLevel level) {
        LavaNet.Sync s = sync;
        if (s == null || cycle == null) return null;
        if (syncedAt == Long.MIN_VALUE) {
            syncedAt = level.getGameTime();
            plane();
        }
        return cycle.at(s.frozen() ? s.tick() : s.tick() + (level.getGameTime() - syncedAt));
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        sync = null;
        cycle = null;
        syncedAt = Long.MIN_VALUE;
        LavaPlane.CLIENT.off();
        lastPhase = null;
        shake = shakeBefore = jolt = 0;
        throb = throbBefore = 0;
        swellAge = -1;
        // leaving the world stops every sound
        surge = null;
        hum = null;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = mc.player;
        if (level == null || player == null || mc.isPaused()) return;
        ticks++;
        shakeBefore = shake;
        throbBefore = throb;
        pulseBefore = pulse;
        if (swellAge >= 0 && ++swellAge >= LavaTremor.SWELL_LEN) swellAge = -1;
        if (ticks % 20 == 0) {
            pops = 4;
            hisses = 3;
        }
        LavaNet.Sync s = sync;
        LavaCycle.State st = level.dimension() == Level.OVERWORLD ? now(level) : null;
        float tremor = 0, surgeVolume = 0, throbTarget = 0, humVolume = 0, humPitch = (float) LavaTremor.PITCH_FROM;
        if (st != null && s != null && cycle != null && s.quakes()) {
            // 0.29.6: the rising lava's own tremor over the quakes, felt as they are (in full in the Galleries, fading
            // over the rows above), more strongly the nearer the lava's surface
            double h = Shake.height(player.getY(), s.bottom(), s.top());
            double u = st.progress(), lvl = LavaTremor.level(st.phase(), u, st.into());
            pulseRate = LavaTremor.rate(st.phase(), u, st.into());
            if (h > 0 && lvl > 0) {
                float near = nearness(level, player, s);
                if (st.phase() == LavaCycle.Phase.WARNING && !s.frozen()) {
                    lavaRumble(mc, level, level.random, u, (float) (near * h), LavaTremor.toNextQuake(st.into(), cycle.length(LavaCycle.Phase.WARNING)));
                }
                double swell = LavaTremor.SWELL * LavaTremor.swell(swellAge);
                throbTarget = s.frozen() ? 0 : (float) (LavaTremor.PEAK * (lvl + swell) * near * h);
                humVolume = (float) (LavaTremor.humVolume(lvl) * (0.5 + 0.5 * near) * h);
                humPitch = (float) LavaTremor.pitch(st.phase(), u, st.into());
            }
            if (st.phase() != LavaCycle.Phase.WARNING) nextLavaRumble = LavaTremor.RUMBLE_FIRST / 2;
        }
        if (st != null && s != null && cycle != null && player.getY() >= s.bottom() && player.getY() < s.top() + 2) {
            RandomSource random = level.random;
            // the lava's surface: the plane's while it is up (0.21.6), else the top of the table's own lava blocks
            double plane = LavaPlane.CLIENT.surface(level.getGameTime(), 0);
            boolean up = !Double.isNaN(plane);
            double surface = up ? plane : s.tableY() - LavaCycle.SURFACE_DROP;
            double above = player.getY() - surface;
            float near = (float) Mth.clamp(1 - above / 64.0, 0.3, 1.0);
            double u = st.progress();
            int full = s.tableY() + s.rise();
            // 0.25.4: with the server's quakes on they are the build-up's warning and shake the rise
            boolean quakes = s.quakes();
            switch (st.phase()) {
                case WARNING -> {
                    if (!quakes) {
                        tremor = (float) (0.04 + 0.22 * u) * near;
                        if (--nextRumble <= 0) {
                            rumble(random, (float) (0.35 + 0.65 * u) * near, (float) (0.4 + 0.9 * u) * near);
                            nextRumble = (int) (Mth.lerp(u, 300, 50) * (0.75 + 0.5 * random.nextDouble()));
                        }
                    }
                    surface(level, player, random, surface, up, above, (int) (16 + 48 * u), (float) u);
                }
                case RISE -> {
                    // one climb: the surge swells as the lava gathers speed and sinks as it slows into the brim
                    surgeVolume = SURGE_FLOOR + (1 - SURGE_FLOOR) * (float) LavaCycle.pace(u);
                    if (!quakes) {
                        tremor = 0.3F * near;
                        if (--nextRumble <= 0) {
                            rumble(random, 0.6F * near, 0.6F * near);
                            nextRumble = 160 + random.nextInt(140);
                        }
                    }
                    surface(level, player, random, surface, up, above, 72, 1);
                }
                case FULL -> {
                    float fade = Math.max(0, 1 - st.into() / 300F);
                    tremor = quakes ? 0 : 0.3F * near * fade;
                    surgeVolume = SURGE_FLOOR * fade;
                    smoke(level, player, random, surface, up, above);
                }
                case DRAIN -> {
                    // the fall: the sea drops away at once, with one deep rumble and a jolt as it goes
                    if (lastPhase == LavaCycle.Phase.FULL && !s.frozen()) rumble(random, 1.0F * near, 1.4F * near);
                    tremor = (float) (0.28 * (1 - u)) * near;
                    surgeVolume = (float) (0.8 * (1 - u));
                    cooling(level, player, random, surface, full, (float) (1 - 0.5 * u));
                }
                default -> {
                    nextRumble = 100;
                    // the basalt the fall left goes on steaming a while into the calm
                    if (st.into() < COOL_AFTER) cooling(level, player, random, surface, full, 0.5F * (1 - st.into() / (float) COOL_AFTER));
                }
            }
            if (s.frozen()) {
                tremor = 0;
                jolt = 0;
            }
            surgeVolume *= 0.5F + 0.5F * near;
        }
        lastPhase = st == null ? null : st.phase();
        jolt *= 0.93F;
        shake += (tremor + jolt - shake) * 0.15F;
        throb += (throbTarget - throb) * THROB_EASE;
        if (throb < 1e-4F && throbTarget == 0) throb = 0;
        // the pulse runs on its own clock, quickening and slowing smoothly with the lava
        pulse += pulseRate / 20;
        if (pulse >= 1) {
            pulse -= 1;
            pulseBefore -= 1;
        }
        surge(mc, surgeVolume);
        hum(mc, humVolume, humPitch);
    }

    /**
     * How near the lava's surface the player is, 0.3 to 1: 1 within a block or so of it, 0.3 from 64 blocks over it (the
     * plane's surface while it is up, else the table's).
     */
    private static float nearness(ClientLevel level, Player player, LavaNet.Sync s) {
        double plane = LavaPlane.CLIENT.surface(level.getGameTime(), 0);
        double surface = Double.isNaN(plane) ? s.tableY() - LavaCycle.SURFACE_DROP : plane;
        return (float) Mth.clamp(1 - (player.getY() - surface) / 64.0, 0.3, 1.0);
    }

    /**
     * The lava's own deep rumbles in the build-up, over the quakes (0.29.6): when one is due, it waits while a quake shakes
     * (and {@link LavaTremor#RUMBLE_CLEAR} ticks after) or the next comes within {@link LavaTremor#RUMBLE_AHEAD} ticks
     * ({@code toQuake}), then rolls through the rock all round the listener at a volume growing toward the rise,
     * {@code loud} by the player's nearness and height, and swells the tremor for its few seconds instead of jolting the
     * view.
     */
    private static void lavaRumble(Minecraft mc, ClientLevel level, RandomSource random, double u, float loud, int toQuake) {
        if (--nextLavaRumble > 0) return;
        if (toQuake <= LavaTremor.RUMBLE_AHEAD || QuakeEffects.shaking(level, LavaTremor.RUMBLE_CLEAR)) {
            nextLavaRumble = 20;
            return;
        }
        float volume = (float) (0.35 + 0.65 * u) * loud;
        if (volume > 0.02F) {
            mc.getSoundManager().play(new SimpleSoundInstance(ERSounds.LAVA_RUMBLE.get().getLocation(), SoundSource.AMBIENT, Math.min(1, volume),
                    0.8F + 0.25F * random.nextFloat(), random, false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
            swellAge = 0;
        }
        nextLavaRumble = LavaTremor.rumbleGap(u, random.nextDouble());
    }

    /**
     * The lava's shake now, in degrees, between the last two ticks: CameraShake adds it to the view with the lava's own
     * waveform ({@link Shake#lava}) on the lava's clock ({@link #clock}), after its gates (screenShake, shakeStrength,
     * Distortion Effects, the held clock).
     */
    static float amplitude(float partialTick) { return Mth.lerp(partialTick, shakeBefore, shake); }

    /** The lava's waveform's clock: this client's unpaused ticks and the partial tick. */
    static double clock(float partialTick) { return ticks + partialTick; }

    /**
     * The lava's own tremor's size now, in degrees, between the last two ticks (0.29.6): CameraShake adds it with its
     * throbbing waveform ({@link Shake#throb}) at its pulse's phase ({@link #pulse}), after the same gates.
     */
    static float throbAmplitude(float partialTick) { return Mth.lerp(partialTick, throbBefore, throb); }

    /** The lava tremor's pulse, in cycles, between the last two ticks. */
    static double pulse(float partialTick) { return pulseBefore + (pulse - pulseBefore) * partialTick; }

    // ================================================================================================ the signs

    /** A rumble through the rock, all round the listener, and a jolt of the view. */
    private static void rumble(RandomSource random, float volume, float joltDegrees) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(ERSounds.LAVA_RUMBLE.get().getLocation(), SoundSource.AMBIENT,
                Math.min(1, volume), 0.8F + 0.25F * random.nextFloat(), random, false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
        jolt += joltDegrees;
    }

    /**
     * The lava's surface near the player, sampled at random columns at its height ({@code surface}: the plane's while
     * it is {@code up}, else the table's lava): bubbling that bursts more and more as {@code u} goes from 0 to 1, with
     * pops, smoke and embers.
     */
    private static void surface(ClientLevel level, Player player, RandomSource random, double surface, boolean up, double above, int samples, float u) {
        if (above > 56) return;
        boolean particles = ERClientConfig.INSTANCE.caveParticles.get();
        float share = SmokeBudget.share();
        for (int k = 0; k < samples; k++) {
            if (!surfaceAt(level, player.getBlockX() + random.nextInt(57) - 28, player.getBlockZ() + random.nextInt(57) - 28, surface, up)) continue;
            double x = POS.getX() + random.nextDouble(), z = POS.getZ() + random.nextDouble(), top = surface;
            if (random.nextFloat() < 0.06F + 0.25F * u) {
                // a burst: a bubble breaking, throwing up lava and smoke
                if (particles) {
                    // small particles follow the player's Particles option and distance limit; the smoke, seen from the
                    // ledges far above, is forced and thinned by the option by hand
                    for (int j = 1 + random.nextInt(2); j > 0; j--) level.addParticle(ParticleTypes.LAVA, x, top, z, 0, 0, 0);
                    for (int j = 0; j < 2; j++) if (random.nextFloat() < share) level.addParticle(ParticleTypes.LARGE_SMOKE, true, x, top + 0.2, z, 0, 0.04 + 0.03 * random.nextDouble(), 0);
                    for (int j = 0; j < 3; j++) level.addParticle(ERParticles.EMBER.get(), x, top + 0.1, z, 0, 0, 0);
                }
                if (pops > 0 && random.nextFloat() < 0.5F) {
                    pops--;
                    level.playLocalSound(x, top, z, random.nextFloat() < 0.8F ? SoundEvents.LAVA_POP : SoundEvents.LAVA_AMBIENT, SoundSource.BLOCKS,
                            0.5F + 0.4F * u, 0.7F + 0.4F * random.nextFloat(), false);
                }
            } else if (particles && random.nextFloat() < 0.2F) {
                level.addParticle(ParticleTypes.SMOKE, x, top + 0.1, z, 0, 0.02, 0);
            }
        }
    }

    /** Heavy smoke over the full lava, and now and then a pop off its surface (the plane has no lava blocks to pop). */
    private static void smoke(ClientLevel level, Player player, RandomSource random, double surface, boolean up, double above) {
        if (above > 56 || !ERClientConfig.INSTANCE.caveParticles.get()) return;
        float share = SmokeBudget.share();
        for (int k = 0; k < 96; k++) {
            if (!surfaceAt(level, player.getBlockX() + random.nextInt(65) - 32, player.getBlockZ() + random.nextInt(65) - 32, surface, up)) continue;
            double x = POS.getX() + random.nextDouble(), z = POS.getZ() + random.nextDouble();
            if (random.nextFloat() < 0.03F) {
                level.addParticle(ParticleTypes.LAVA, x, surface, z, 0, 0, 0);
                if (pops > 0 && random.nextFloat() < 0.3F) {
                    pops--;
                    level.playLocalSound(x, surface, z, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 0.3F, 0.8F + 0.3F * random.nextFloat(), false);
                }
            }
            float r = random.nextFloat();
            ParticleOptions p = r < 0.12F ? ParticleTypes.CAMPFIRE_COSY_SMOKE : r < 0.42F ? ParticleTypes.LARGE_SMOKE : null;
            if (p == null || random.nextFloat() >= share) continue;
            level.addAlwaysVisibleParticle(p, true, x, surface + 0.2, z, 0, 0.03 + 0.03 * random.nextDouble(), 0);
        }
    }

    /**
     * Hissing and steam off the basalt the draining lava has just left (the band between its surface and its full height),
     * near the player's own rows: since 0.25.4 that band is the whole lower Galleries.
     */
    private static void cooling(ClientLevel level, Player player, RandomSource random, double surface, int full, float strength) {
        int from = Math.max(Mth.ceil(surface), player.getBlockY() - COOL_UNDER), to = Math.min(full, player.getBlockY() + COOL_OVER);
        if (to <= from) return;
        boolean particles = ERClientConfig.INSTANCE.caveParticles.get();
        for (int k = 0; k < 80; k++) {
            int y = from + random.nextInt(to - from);
            POS.set(player.getBlockX() + random.nextInt(49) - 24, y, player.getBlockZ() + random.nextInt(49) - 24);
            BlockState s = level.getBlockState(POS);
            if (s.isAir() || !s.getFluidState().isEmpty() || !s.isFaceSturdy(level, POS, Direction.UP)) continue;
            ABOVE.setWithOffset(POS, Direction.UP);
            if (!level.getBlockState(ABOVE).isAir()) continue;
            double x = POS.getX() + random.nextDouble(), z = POS.getZ() + random.nextDouble(), top = y + 1.05;
            if (particles && random.nextFloat() < 0.3F * strength) level.addParticle(ERParticles.STEAM.get(), x, top, z, 0, 0, 0);
            if (hisses > 0 && random.nextFloat() < 0.02F * strength) {
                hisses--;
                level.playLocalSound(x, top, z, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.25F + 0.25F * strength,
                        1.2F + 0.8F * random.nextFloat(), false);
            }
        }
    }

    /**
     * True when the lava's surface shows in column (x, z): while the plane is {@code up}, the cell at its {@code surface}
     * is open (air or the glow, not inside rock); else the table's top lava block has air over it. Leaves POS there.
     */
    private static boolean surfaceAt(ClientLevel level, int x, int z, double surface, boolean up) {
        if (up) {
            POS.set(x, Mth.floor(surface), z);
            return level.getBlockState(POS).isAir();
        }
        return lavaTop(level, x, Mth.floor(surface), z);
    }

    /** True when (x, y, z) is lava with air over it; leaves POS there. */
    private static boolean lavaTop(ClientLevel level, int x, int y, int z) {
        POS.set(x, y, z);
        if (!level.getFluidState(POS).is(FluidTags.LAVA)) return false;
        ABOVE.set(x, y + 1, z);
        return level.getBlockState(ABOVE).isAir();
    }

    /**
     * Keeps the rise's surge sound playing at {@code volume}, starting it when needed; it fades out by itself. A surge
     * the sound engine dropped (a resource reload, a sound device change) is started again.
     */
    private static void surge(Minecraft mc, float volume) {
        if (surge != null && (surge.isStopped() || ticks % 20 == 0 && !mc.getSoundManager().isActive(surge))) surge = null;
        if (volume <= 0.01F) {
            if (surge != null) surge.target = 0;
            return;
        }
        if (surge == null) {
            surge = new Surge();
            mc.getSoundManager().play(surge);
        }
        surge.target = Math.min(1, volume);
    }

    /**
     * Keeps the lava tremor's hum playing at {@code volume} and {@code pitch}, starting it when needed; it fades out by
     * itself. A hum the sound engine dropped is started again (as the surge is).
     */
    private static void hum(Minecraft mc, float volume, float pitch) {
        if (hum != null && (hum.isStopped() || ticks % 20 == 0 && !mc.getSoundManager().isActive(hum))) hum = null;
        if (volume <= 0.01F) {
            if (hum != null) hum.target = 0;
            return;
        }
        if (hum == null) {
            hum = new Hum(pitch);
            mc.getSoundManager().play(hum);
        }
        hum.target = Math.min(1, volume);
        hum.targetPitch = pitch;
    }

    /**
     * The lava tremor's deep hum through the rock (0.29.6): loops all round the listener, following its target volume, and
     * gliding to its target pitch, which climbs through the build-up (the game plays it at 0.5 to 2).
     */
    private static final class Hum extends AbstractTickableSoundInstance {
        float target, targetPitch;

        Hum(float pitch) {
            super(ERSounds.LAVA_TREMOR.get(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.pitch = pitch;
            this.targetPitch = pitch;
            this.relative = true;
            this.attenuation = Attenuation.NONE;
        }

        @Override
        public boolean canStartSilent() { return true; }

        @Override
        public void tick() {
            volume += (target - volume) * 0.03F;
            pitch += (targetPitch - pitch) * 0.05F;
            if (target <= 0 && volume < 0.01F) stop();
        }
    }

    /** The rise's continuous low surge: loops all round the listener, following its target volume. */
    private static final class Surge extends AbstractTickableSoundInstance {
        float target;

        Surge() {
            super(ERSounds.LAVA_SURGE.get(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.relative = true;
            this.attenuation = Attenuation.NONE;
        }

        @Override
        public boolean canStartSilent() { return true; }

        @Override
        public void tick() {
            volume += (target - volume) * 0.04F;
            if (target <= 0 && volume < 0.01F) stop();
        }
    }
}
