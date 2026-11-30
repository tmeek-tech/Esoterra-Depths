package com.explorationremix.client.render;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.block.StoneChestBlock;
import com.explorationremix.block.StoneChestBlockEntity;
import com.explorationremix.registry.ERBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BrightnessCombiner;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoubleBlockCombiner;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraftforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.List;

/**
 * The stone chest (0.30.0), drawn from two block models each (tools/stone_chest.py): its box, and its lid, which slides
 * back over the box as the chest opens (Taran's card: "Slides back"), seven pixels at most, so it still rests on the
 * back wall. A heavy slab grinding over stone: it starts slow, eases to a stop, and its pace wavers a little on the way
 * as stone catches on stone. A double chest's halves each draw their own half of the box and of the long lid, both
 * sliding together (vanilla's combined openness), lit alike.
 *
 * <p>Drawn on the block atlas as an entity is drawn, as vanilla draws its chests, so breaking it shows the cracks on it.
 */
public final class StoneChestRenderer implements BlockEntityRenderer<StoneChestBlockEntity> {
    /** How far back the lid slides, open (pixels). */
    static final float SLIDE = 7.0F;
    /** The waver in its pace: how much (of its speed), and how many times over the slide. */
    static final float JUDDER = 0.4F, GRINDS = 3.0F;

    /** The models, by chest type (single, left, right): the boxes, then the lids. */
    private static final ResourceLocation[] BOX = models("base"), LID = models("lid");

    public StoneChestRenderer(BlockEntityRendererProvider.Context ctx) {}

    private static ResourceLocation[] models(String part) {
        String base = "block/stone_chest_" + part;
        return new ResourceLocation[]{new ResourceLocation(ExplorationRemix.MOD_ID, base),
                new ResourceLocation(ExplorationRemix.MOD_ID, base + "_left"), new ResourceLocation(ExplorationRemix.MOD_ID, base + "_right")};
    }

    /** Every model the renderer draws, for the model bakery to bake though no blockstate names them (client.ClientSetup). */
    public static List<ResourceLocation> extraModels() {
        List<ResourceLocation> out = new ArrayList<>(List.of(BOX));
        out.addAll(List.of(LID));
        return out;
    }

    /** How far back the lid has slid (pixels) with the chest opened by o, 0 shut to 1 open. */
    public static float slide(float o) {
        o = Mth.clamp(o, 0.0F, 1.0F);
        float u = o + JUDDER * Mth.sin(o * Mth.TWO_PI * GRINDS) / (Mth.TWO_PI * GRINDS);
        return SLIDE * u * u * (3.0F - 2.0F * u);
    }

    @Override
    public void render(StoneChestBlockEntity chest, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = chest.getLevel();
        BlockState state = level != null ? chest.getBlockState()
                : ERBlocks.STONE_CHEST.get().defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH);
        if (!(state.getBlock() instanceof StoneChestBlock block)) return;
        ChestType type = state.getValue(ChestBlock.TYPE);
        float open = 0.0F;
        if (level != null) {
            DoubleBlockCombiner.NeighborCombineResult<? extends ChestBlockEntity> both = block.combine(state, level, chest.getBlockPos(), true);
            open = both.apply(ChestBlock.opennessCombiner(chest)).get(partialTick);
            light = both.apply(new BrightnessCombiner<>()).applyAsInt(light);
        }
        Minecraft mc = Minecraft.getInstance();
        ModelManager models = mc.getModelManager();
        ModelBlockRenderer draw = mc.getBlockRenderer().getModelRenderer();
        VertexConsumer out = buffers.getBuffer(Sheets.solidBlockSheet());
        int k = type.ordinal();
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(ChestBlock.FACING).toYRot()));
        pose.translate(-0.5F, -0.5F, -0.5F);
        draw.renderModel(pose.last(), out, state, models.getModel(BOX[k]), 1.0F, 1.0F, 1.0F, light, overlay, ModelData.EMPTY, null);
        pose.translate(0.0F, 0.0F, -slide(open) / 16.0F);
        draw.renderModel(pose.last(), out, state, models.getModel(LID[k]), 1.0F, 1.0F, 1.0F, light, overlay, ModelData.EMPTY, null);
        pose.popPose();
    }
}
