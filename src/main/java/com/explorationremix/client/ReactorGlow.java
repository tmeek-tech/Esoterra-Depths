package com.explorationremix.client;

import com.explorationremix.block.ReactorPitchblendeBlock;
import com.explorationremix.registry.ERElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * How far the light and the air of the Pitchblende Hollows have gone over to the blue of their reactor (0.47.0). The clock
 * says when it is awake ({@link ReactorPitchblendeBlock.Rhythm}), but a hollow whose ore has been dug out or run dry stays
 * dark, so some of the blocks round the camera are looked at too: with a reactor awake among them its blue comes up.
 */
final class ReactorGlow {
    private ReactorGlow() {}

    /** Blocks looked at in a tick, and how far off: one of a hollow's few hundred comes up about twice a second. */
    private static final int LOOKS = 90, REACH = 44, UP = 14, DOWN = 34;
    /** Ticks after the last awake block was seen that its light starts to go. */
    private static final int KEPT = 60;

    private static long seen = Long.MIN_VALUE / 2;
    private static float shown;

    /** Once a client tick, {@code here} saying whether the camera is in or by a hollow. */
    static void tick(boolean here) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !here) {
            shown = 0;
            return;
        }
        long now = level.getGameTime();
        float clock = ReactorPitchblendeBlock.Rhythm.glow(now);
        if (clock > 0 && now - seen > KEPT / 3) look(level, now);
        float to = now - seen < KEPT && now >= seen ? clock : 0;
        shown += Math.max(-0.05F, Math.min(0.05F, to - shown));
    }

    private static void look(ClientLevel level, long now) {
        BlockPos cam = Minecraft.getInstance().gameRenderer.getMainCamera().getBlockPosition();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        RandomSource random = level.random;
        for (int i = 0; i < LOOKS; i++) {
            p.set(cam.getX() + random.nextInt(2 * REACH + 1) - REACH, cam.getY() + random.nextInt(UP + DOWN + 1) - DOWN, cam.getZ() + random.nextInt(2 * REACH + 1) - REACH);
            BlockState s = level.getBlockState(p);
            if (s.is(ERElements.REACTOR_PITCHBLENDE.get()) && s.getValue(ReactorPitchblendeBlock.AWAKE)) {
                seen = now;
                return;
            }
        }
    }

    /** 0 with the reactor asleep or none about, 1 with it wide awake. */
    static float now() { return shown; }
}
