package com.explorationremix.block;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.registry.EREntities;
import com.explorationremix.registry.ERSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoubleBlockCombiner;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * The stone chest (0.30.0; Taran: "Can you add a stone chest and have it generate in ancient cities and Basalt Galleries
 * ruins? It should have a texture that looks good in those contexts."): a chest carved from deepslate, whose heavy lid
 * slides back across the box as it opens (card pick "Slides back") and grinds shut again. Every chest of an ancient city
 * and of the Galleries' ruins is one, with the loot it had ("Every chest there", "Each place's own loot"); eight polished
 * deepslate make one, and a pickaxe takes it back ("Craft and mine them"); two side by side join into a double chest with
 * one long lid ("Yes, like wooden ones").
 *
 * <p>A vanilla chest in all else: its 27 slots and loot table, a double chest's 54, hoppers, comparators, the sneak that
 * keeps two apart, the piglins it angers. Its lid slides rather than lifting, so a block over it never keeps it shut.
 * Drawn by client.render.StoneChestRenderer; its sounds are its own (ChestSoundMixin sends vanilla's chest sounds here).
 *
 * <p>The themed chests (2026-12-02: blackstone, nether brick, purpur and sandstone, registry.ERBlocks) are this chest in
 * other stones: the same block with its own models and names, by its own id, and its own pitch for the lid's grind.
 * Two chests join only when both are the same stone, as vanilla's chest never joins a trapped chest.
 */
public class StoneChestBlock extends ChestBlock {
    /** The lid's grind's pitch, about which each play wavers: lower for the dark stones, higher for the light. */
    private final float pitch;

    public StoneChestBlock(Properties props, float pitch) {
        super(props, () -> EREntities.STONE_CHEST_TILE.get());
        this.pitch = pitch;
    }

    /** The chest's id (stone_chest, blackstone_chest, ...), which names its models and its words. */
    public String id() {
        return BuiltInRegistries.BLOCK.getKey(this).getPath();
    }

    /** The chest's name on its screen, or a double chest's ("Large ..."). */
    public Component title(boolean large) {
        return Component.translatable("container." + ExplorationRemix.MOD_ID + "." + id() + (large ? "_double" : ""));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StoneChestBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? createTickerHelper(type, EREntities.STONE_CHEST_TILE.get(), StoneChestBlockEntity::lidTick) : null;
    }

    /**
     * The chest and its partner, as vanilla's, but the lid slides: nothing over it keeps it shut (not a block, not a
     * cat), for its screen, a comparator, or anything else that asks.
     */
    @Override
    public DoubleBlockCombiner.NeighborCombineResult<? extends ChestBlockEntity> combine(BlockState state, Level level, BlockPos pos, boolean override) {
        return super.combine(state, level, pos, true);
    }

    /** As vanilla's chest, but a stone chest's names. */
    @Nullable
    @Override
    public MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        return this.combine(state, level, pos, true).apply(MENUS).orElse(null);
    }

    private static final DoubleBlockCombiner.Combiner<ChestBlockEntity, Optional<MenuProvider>> MENUS = new DoubleBlockCombiner.Combiner<>() {
        @Override
        public Optional<MenuProvider> acceptDouble(ChestBlockEntity first, ChestBlockEntity second) {
            Container both = new CompoundContainer(first, second);
            return Optional.of(new MenuProvider() {
                @Nullable
                @Override
                public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
                    if (!first.canOpen(player) || !second.canOpen(player)) return null;
                    first.unpackLootTable(inventory.player);
                    second.unpackLootTable(inventory.player);
                    return ChestMenu.sixRows(id, inventory, both);
                }

                @Override
                public Component getDisplayName() {
                    if (first.hasCustomName()) return first.getDisplayName();
                    if (second.hasCustomName()) return second.getDisplayName();
                    return first.getBlockState().getBlock() instanceof StoneChestBlock b ? b.title(true)
                            : Component.translatable("container." + ExplorationRemix.MOD_ID + ".stone_chest_double");
                }
            });
        }

        @Override
        public Optional<MenuProvider> acceptSingle(ChestBlockEntity single) {
            return Optional.of(single);
        }

        @Override
        public Optional<MenuProvider> acceptNone() {
            return Optional.empty();
        }
    };

    /**
     * The lid's grind as it slides open, or its grind and thud as it slides shut: from the middle of the chest (a double
     * chest's, from its right half, as vanilla's), a little lower and slower in turn, about the chest's own pitch.
     */
    public static void playSound(Level level, BlockPos pos, BlockState state, boolean open) {
        ChestType type = state.getValue(TYPE);
        if (type == ChestType.LEFT) return;
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        if (type == ChestType.RIGHT) {
            Direction d = getConnectedDirection(state);
            x += d.getStepX() * 0.5;
            z += d.getStepZ() * 0.5;
        }
        float pitch = state.getBlock() instanceof StoneChestBlock b ? b.pitch : 1.0F;
        level.playSound(null, x, y, z, open ? ERSounds.STONE_CHEST_OPEN.get() : ERSounds.STONE_CHEST_CLOSE.get(), SoundSource.BLOCKS,
                0.7F, pitch * (0.92F + level.random.nextFloat() * 0.12F));
    }
}
