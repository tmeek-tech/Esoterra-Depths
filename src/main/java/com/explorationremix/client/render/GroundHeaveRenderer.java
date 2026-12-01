package com.explorationremix.client.render;

import com.explorationremix.combat.swing.SlamRules;
import com.explorationremix.entity.GroundHeave;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.RenderTypeHelper;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Quaternionf;

/**
 * Draws the ground heaving round an axe's slam ({@link GroundHeave}): each block of the floor the ring has reached
 * lifted and tilted as {@link SlamRules#lift} and {@link SlamRules#tilt} say, with any thin layer lying on it. The
 * blocks are drawn as a falling block is (its model, in the moving-block render types), so a shader pack draws them as
 * it draws the world's own; a hair larger than the block they copy, so the still block under it never shows through
 * where the two meet, and lit as a block standing in the open (from the place over it), as the lifted block now is.
 * A block back at rest is not drawn at all.
 */
public class GroundHeaveRenderer extends EntityRenderer<GroundHeave> {
    /** How much larger than its block a moving block is drawn. */
    static final float GROW = 1.012F;
    /** Lower than this (blocks) and tilted less than {@link #STILL_TILT} degrees, a block is at rest. */
    static final float STILL = 0.004F, STILL_TILT = 0.15F;

    private final BlockRenderDispatcher blocks;

    public GroundHeaveRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
        this.blocks = ctx.getBlockRenderDispatcher();
    }

    @Override
    public ResourceLocation getTextureLocation(GroundHeave heave) { return TextureAtlas.LOCATION_BLOCKS; }

    @Override
    public void render(GroundHeave heave, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        Level level = heave.level();
        float age = heave.age(partialTick);
        for (GroundHeave.Lift b : heave.lifts()) {
            float tau = age - SlamRules.reach(b.dist());
            if (tau <= 0.0F) break;
            float up = SlamRules.lift(b.top(), tau);
            float tilt = SlamRules.tilt(b.top(), tau);
            if (up < STILL && Math.abs(tilt) < STILL_TILT) continue;
            BlockPos p = b.pos();
            pose.pushPose();
            pose.translate(p.getX() - heave.getX() + 0.5, p.getY() - heave.getY() + 0.5 + up, p.getZ() - heave.getZ() + 0.5);
            // the side nearer the axe up as it rises, down as it falls: turned about the level line across the way out
            if (b.outX() != 0.0F || b.outZ() != 0.0F) pose.mulPose(new Quaternionf().rotationAxis(tilt * Mth.DEG_TO_RAD, b.outZ(), 0.0F, -b.outX()));
            pose.scale(GROW, GROW, GROW);
            pose.translate(-0.5F, -0.5F, -0.5F);
            block(level, b.state(), p, pose, buffers);
            if (b.cover() != null) {
                pose.translate(0.0F, 1.0F, 0.0F);
                block(level, b.cover(), p.above(), pose, buffers);
            }
            pose.popPose();
        }
        super.render(heave, yaw, partialTick, pose, buffers, light);
    }

    /** Block {@code st} of the world's {@code at}, drawn at the pose's origin: its own model and variant, lit from over it. */
    private void block(Level level, BlockState st, BlockPos at, PoseStack pose, MultiBufferSource buffers) {
        BakedModel model = blocks.getBlockModel(st);
        long seed = st.getSeed(at);
        BlockPos lit = at.above();
        for (RenderType type : model.getRenderTypes(st, RandomSource.create(seed), ModelData.EMPTY)) {
            blocks.getModelRenderer().tesselateBlock(level, model, st, lit, pose, buffers.getBuffer(RenderTypeHelper.getMovingBlockRenderType(type)),
                    false, RandomSource.create(), seed, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
        }
    }
}
