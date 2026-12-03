package com.explorationremix.block;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.registry.EREntities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A stone chest's contents and lid (0.30.0, {@link StoneChestBlock}): a chest in every way (27 slots, a loot table, a
 * double chest's half), but its stone lid is heavy: it slides open over {@link #OPEN_TICKS} ticks and shut again in
 * {@link #CLOSE_TICKS}, against a wooden lid's ten. The lid's place is kept here on each client, as vanilla's is, from the
 * open count the server sends (block event 1).
 */
public class StoneChestBlockEntity extends ChestBlockEntity {
    /** Ticks the lid takes to slide open, and to slide shut. */
    public static final int OPEN_TICKS = 16, CLOSE_TICKS = 14;

    private final Lid lid = new Lid();

    public StoneChestBlockEntity(BlockPos pos, BlockState state) {
        super(EREntities.STONE_CHEST_TILE.get(), pos, state);
    }

    /** The chest's own name, by its stone ("Stone Chest", "Blackstone Chest", ...). */
    @Override
    protected Component getDefaultName() {
        return getBlockState().getBlock() instanceof StoneChestBlock b ? b.title(false)
                : Component.translatable("container." + ExplorationRemix.MOD_ID + ".stone_chest");
    }

    /** The client's tick: the lid slides on toward where it should be. */
    public static void lidTick(Level level, BlockPos pos, BlockState state, StoneChestBlockEntity chest) {
        chest.lid.tick();
    }

    @Override
    public boolean triggerEvent(int id, int type) {
        if (id == 1) {
            lid.open = type > 0;
            return true;
        }
        return super.triggerEvent(id, type);
    }

    /** How far open the lid is this frame, 0 shut to 1 open (as the ticks run, without the slide's easing). */
    @Override
    public float getOpenNess(float partialTick) {
        return Mth.lerp(partialTick, lid.was, lid.now);
    }

    /** The lid: like vanilla's ChestLidController, at a stone lid's pace. */
    static final class Lid {
        boolean open;
        float now, was;

        void tick() {
            was = now;
            now = open ? Math.min(1.0F, now + 1.0F / OPEN_TICKS) : Math.max(0.0F, now - 1.0F / CLOSE_TICKS);
        }
    }
}
