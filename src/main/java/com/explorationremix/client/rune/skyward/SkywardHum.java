package com.explorationremix.client.rune.skyward;

import com.explorationremix.registry.ERSounds;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/**
 * The hum of a Skyward hold gathering (0.34.8), on each game for each holder it sees: a soft loop that swells and rises
 * an octave over the six seconds, following its holder about; when the hold ends it dies away in a few ticks (the rise
 * or the light falling away has its own sound). Your own is heard in your head, not from your feet.
 */
final class SkywardHum extends AbstractTickableSoundInstance {
    /** How quickly it dies away once the hold has ended (volume a tick). */
    private static final float DIE = 0.2F;

    private final Player holder;
    private final boolean mine;
    private boolean ending;

    SkywardHum(Player holder, boolean mine) {
        super(ERSounds.SKYWARD_GATHER.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.holder = holder;
        this.mine = mine;
        this.looping = true;
        this.delay = 0;
        this.relative = mine;
        this.attenuation = mine ? SoundInstance.Attenuation.NONE : SoundInstance.Attenuation.LINEAR;
        follow();
        set(0.0F);
    }

    /** Loudness and pitch {@code k} of the way through the hold. */
    private void set(float k) {
        this.volume = (mine ? 0.55F : 0.8F) * (0.18F + 0.82F * k * (2.0F - k));
        // up an octave over the hold, quicker toward its end
        this.pitch = 0.72F + 0.72F * k * k;
    }

    private void follow() {
        if (mine) {
            this.x = this.y = this.z = 0.0;
        } else {
            this.x = holder.getX();
            this.y = holder.getY() + 1.0;
            this.z = holder.getZ();
        }
    }

    @Override
    public void tick() {
        if (holder.isRemoved()) {
            stop();
            return;
        }
        follow();
        if (ending) {
            this.volume -= DIE;
            if (this.volume <= 0.0F) stop();
            return;
        }
        set(SkywardClient.progress(holder, 0.0F));
    }

    /** The hold has ended: die away. */
    void end() { ending = true; }

    @Override
    public boolean canStartSilent() { return true; }
}
