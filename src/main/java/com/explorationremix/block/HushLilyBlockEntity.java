package com.explorationremix.block;

import com.explorationremix.registry.ERSculkPlants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.GameEventTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.BlockPositionSource;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEventListener;
import net.minecraft.world.level.gameevent.PositionSource;
import net.minecraft.world.phys.Vec3;

/** What a {@link HushLilyBlock} hears with: the game's own events, as its sculk sensors get them. Nothing of it is saved. */
public class HushLilyBlockEntity extends BlockEntity implements GameEventListener.Holder<HushLilyBlockEntity.Ear> {
    private final Ear ear = new Ear();
    /** When it last heard something (game time). */
    private long heard = Long.MIN_VALUE / 2;

    public HushLilyBlockEntity(BlockPos pos, BlockState state) { super(ERSculkPlants.HUSH_LILY_TILE.get(), pos, state); }

    @Override
    public Ear getListener() { return ear; }

    /** How many ticks are left until it has been quiet for long enough. */
    long quietIn() { return level == null ? 0 : Math.min(HushLilyBlock.QUIET, heard + HushLilyBlock.QUIET - level.getGameTime()); }

    /**
     * Whether a sculk sensor would take an event for a vibration ({@code VibrationSystem.User.isValidVibration}): one that
     * it listens for, not made by a spectator, by someone treading softly or by what wool swallows.
     */
    static boolean vibration(GameEvent event, GameEvent.Context ctx) {
        if (!event.is(GameEventTags.VIBRATIONS)) return false;
        Entity by = ctx.sourceEntity();
        if (by != null && (by.isSpectator() || by.isSteppingCarefully() && event.is(GameEventTags.IGNORE_VIBRATIONS_SNEAKING) || by.dampensVibrations())) return false;
        return ctx.affectedState() == null || !ctx.affectedState().is(BlockTags.DAMPENS_VIBRATIONS);
    }

    final class Ear implements GameEventListener {
        private final PositionSource at = new BlockPositionSource(worldPosition);

        @Override
        public PositionSource getListenerSource() { return at; }

        @Override
        public int getListenerRadius() { return HushLilyBlock.HEARS; }

        @Override
        public boolean handleGameEvent(ServerLevel level, GameEvent event, GameEvent.Context ctx, Vec3 from) {
            if (!vibration(event, ctx)) return false;
            heard = level.getGameTime();
            // (one already on its way to fold keeps its time)
            if (getBlockState().getValue(HushLilyBlock.OPEN))
                level.scheduleTick(worldPosition, getBlockState().getBlock(), 2 + (int) (Vec3.atCenterOf(worldPosition).distanceTo(from) / HushLilyBlock.SPEED));
            return true;
        }
    }
}
