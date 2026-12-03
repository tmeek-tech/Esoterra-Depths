package com.explorationremix.combat.swing;

import com.explorationremix.registry.ERTags;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BigDripleafStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.GlowLichenBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.HangingRootsBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SporeBlossomBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.IPlantable;

/**
 * The plants a sword's or an axe's blade passes through (Taran 2026-12-03: "swing through plants instead of breaking
 * them when holding a sword or axe"; the card "which blocks": plants only). A plant here is a block with nothing to
 * bump into that grows: grass, ferns, flowers, saplings, crops, mushrooms and fungi, vines, lichen, hanging roots, sugar
 * cane, sea grass and kelp, the caves' own plants, and other mods' built on the same kinds of block (nearly all are).
 * A plant you can stand on or bump into (a lily pad, an azalea bush, the dripleaf's leaf, bamboo, a cactus) stops a
 * blade as rock does; so does a cobweb, which a click still clears (it is what a sword is for in a mineshaft). A click
 * on a plant swings ({@code client.combat.SwingClient}; sneaking, it cuts it), the swing's hit goes on through to what
 * stands behind (as it always has: only blocks with a collision shape stop it), and the plants it crossed rustle
 * ({@code client.combat.PlantRustle}).
 */
public final class BladePlants {
    private BladePlants() {}

    /** Whether a blade passes through {@code st} at {@code pos}: a plant with nothing to bump into. */
    public static boolean passes(BlockState st, BlockGetter level, BlockPos pos) {
        if (st.isAir() || st.is(Blocks.COBWEB) || !plant(st)) return false;
        return st.getCollisionShape(level, pos).isEmpty();
    }

    /**
     * Whether {@code st} is a plant: by the kind of block it is (vanilla's plants, the caves' own, and most mods'), or by
     * vanilla's own lists of them (the blocks a sword cuts quickly, flowers, saplings, crops, the cave vines) and the
     * caves' ({@link ERTags#PLANTS}). Water and lava never are, though vanilla lists water among what a tree may grow over.
     */
    public static boolean plant(BlockState st) {
        Block b = st.getBlock();
        if (b instanceof LiquidBlock) return false;
        if (b instanceof BushBlock || b instanceof GrowingPlantBlock || b instanceof VineBlock || b instanceof GlowLichenBlock
                || b instanceof HangingRootsBlock || b instanceof SporeBlossomBlock || b instanceof SugarCaneBlock
                || b instanceof BambooSaplingBlock || b instanceof BigDripleafStemBlock || b instanceof IPlantable) return true;
        return st.is(BlockTags.SWORD_EFFICIENT) || st.is(BlockTags.FLOWERS) || st.is(BlockTags.SAPLINGS) || st.is(BlockTags.CROPS)
                || st.is(BlockTags.CAVE_VINES) || st.is(ERTags.PLANTS);
    }
}
