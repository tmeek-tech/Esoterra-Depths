package com.explorationremix.client;

import com.explorationremix.creature.choir.ChoirActs;
import com.explorationremix.creature.choir.HollowChoirEntity;
import com.explorationremix.registry.ERSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.HashMap;
import java.util.Map;

/**
 * The Hollow Choir's song under its fight (the remake, 0.26.3): a wordless choir holding a chord over the bowl from
 * the moment it lands, one for each phase and each higher and fuller than the last, so the fight is heard rising. As a
 * phase turns the old chord fades out under the new one; it falls quiet while the Choir lies cracked, and dies away as
 * it dies. Reached from the Choir's client tick only through {@code DistExecutor}, so a dedicated server never loads it.
 */
public final class ChoirDrone {
    /** The voice playing for each Choir (by its id), and each phase's loudness. */
    private static final Map<Integer, Voice> playing = new HashMap<>();
    private static final float[] LOUD = {0.55F, 0.7F, 0.85F};

    private ChoirDrone() {}

    public static void tick(HollowChoirEntity e) {
        int phase = Math.max(1, Math.min(3, e.phase()));
        Voice v = playing.get(e.getId());
        if (v != null && !v.isStopped() && v.phase == phase && v.choir == e) return;
        if (v != null) v.leave();
        if (e.isRemoved() || e.isDeadOrDying()) {
            playing.remove(e.getId());
            return;
        }
        Voice n = new Voice(e, phase);
        Minecraft.getInstance().getSoundManager().play(n);
        playing.put(e.getId(), n);
    }

    private static SoundEvent drone(int phase) {
        return (phase >= 3 ? ERSounds.CHOIR_DRONE_3 : phase == 2 ? ERSounds.CHOIR_DRONE_2 : ERSounds.CHOIR_DRONE_1).get();
    }

    private static final class Voice extends AbstractTickableSoundInstance {
        final HollowChoirEntity choir;
        final int phase;
        private boolean leaving;

        Voice(HollowChoirEntity choir, int phase) {
            super(drone(phase), SoundSource.HOSTILE, SoundInstance.createUnseededRandom());
            this.choir = choir;
            this.phase = phase;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.attenuation = Attenuation.LINEAR;
            follow();
        }

        void leave() { leaving = true; }

        private void follow() {
            x = choir.getX();
            y = choir.getY() + 3;
            z = choir.getZ();
        }

        @Override
        public boolean canStartSilent() { return true; }

        @Override
        public void tick() {
            if (choir.isRemoved()) leaving = true;
            else follow();
            int act = choir.act();
            float target;
            if (leaving || choir.isDeadOrDying()) target = 0;
            else if (act == ChoirActs.FALL) target = 0;
            else if (act == ChoirActs.CRACKED || act == ChoirActs.DAZED) target = 0.45F * LOUD[phase - 1];
            else target = LOUD[phase - 1];
            // in fast, out slow: a phase's new chord swells up over a second, the old one sinks away under it
            float k = target > volume ? 0.05F : leaving ? 0.035F : 0.06F;
            volume += (target - volume) * k;
            if ((leaving || choir.isDeadOrDying()) && volume < 0.01F) stop();
        }
    }
}
