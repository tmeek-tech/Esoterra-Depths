package com.explorationremix.client.model;

import com.explorationremix.creature.choir.ChoirBody;
import com.explorationremix.creature.choir.ChoirPose;
import com.explorationremix.creature.choir.ChoirRig;
import com.explorationremix.creature.choir.HollowChoirEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import javax.annotation.Nullable;

/**
 * The Hollow Choir as drawn (the remake, 0.26.5): its shape from tools/hollow_choir.py (geometry/hollow_choir.json)
 * laid on its walking body each frame ({@link ChoirBody} and {@link ChoirPose}). One pose is worked out per frame
 * ({@link #setupAnim}) and drawn by the main pass and the glowing layer alike, as the ember urchin's is.
 *
 * <p>A blow landing on it flashes it white rather than the game's red, which is a warm colour and not the Choir's.
 */
public class ChoirModel extends EntityModel<HollowChoirEntity> {
    private final ChoirPose pose;
    private final ChoirPose.Inputs in = new ChoirPose.Inputs();
    private float partialTick, hurtFlash;
    @Nullable private Level level;
    private final BlockPos.MutableBlockPos lightPos = new BlockPos.MutableBlockPos();
    private final ChoirPose.Light light = this::lightAt;
    // drawing
    private final Matrix4f matrix = new Matrix4f();
    private final Matrix3f normals = new Matrix3f();
    private final Vector4f p4 = new Vector4f();
    private final Vector3f n3 = new Vector3f();
    private VertexConsumer out;
    private int overlay;
    private float red, green, blue, alpha, glowScale, glowFrom;
    private final ChoirPose.Sink sink = this::vertex;
    private final ChoirPose.Sink glowSink = this::glowVertex;

    public ChoirModel() {
        super(RenderType::entityCutoutNoCull);
        this.pose = new ChoirPose(ChoirRig.shared());
    }

    /** The pose as laid out this frame: its frame is where the signs on the floor are drawn from. */
    public ChoirPose pose() { return pose; }

    @Override
    public void prepareMobModel(HollowChoirEntity e, float limbSwing, float limbSwingAmount, float partialTick) {
        this.partialTick = partialTick;
    }

    @Override
    public void setupAnim(HollowChoirEntity e, float limbSwing, float amount, float age, float netHeadYaw, float headPitch) {
        float pt = partialTick;
        ChoirBody body = e.drawnBody();
        if (body == null || !body.started()) return;
        in.age = age;
        in.phase = e.phase();
        in.crack = Mth.lerp(pt, e.crackShownO, e.crackShown);
        in.dying = e.isDeadOrDying() ? Math.min(1, (e.deathTime + pt) / HollowChoirEntity.DEATH_TICKS) : 0;
        in.flinch = Mth.lerp(pt, e.flinchO, e.flinch);
        hurtFlash = e.hurtTime > 0 ? Mth.clamp((e.hurtTime - pt) / 10F, 0, 1) * 0.7F : 0;
        level = e.level();
        double ox = Mth.lerp(pt, e.xOld, e.getX()), oy = Mth.lerp(pt, e.yOld, e.getY()), oz = Mth.lerp(pt, e.zOld, e.getZ());
        int fallback = LevelRenderer.getLightColor(level, e.blockPosition());
        pose.compute(body, pt, in, ox, oy, oz, light, fallback);
        level = null;
    }

    /** The light where a part of it is (the brightest open block beside it, should that part lie in rock), never quite black. */
    private int lightAt(double x, double y, double z) {
        Level l = level;
        if (l == null) return LightTexture.FULL_BRIGHT;
        lightPos.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        BlockState state = l.getBlockState(lightPos);
        int c;
        if (!state.isSolidRender(l, lightPos)) c = LevelRenderer.getLightColor(l, state, lightPos);
        else {
            int best = 0, bestSum = -1;
            int cx = lightPos.getX(), cy = lightPos.getY(), cz = lightPos.getZ();
            for (Direction d : Direction.values()) {
                lightPos.set(cx + d.getStepX(), cy + d.getStepY(), cz + d.getStepZ());
                BlockState s = l.getBlockState(lightPos);
                if (s.isSolidRender(l, lightPos)) continue;
                int lc = LevelRenderer.getLightColor(l, s, lightPos);
                int sum = LightTexture.block(lc) + LightTexture.sky(lc);
                if (sum > bestSum) { bestSum = sum; best = lc; }
            }
            c = bestSum < 0 ? LevelRenderer.getLightColor(l, state, lightPos.set(cx, cy, cz)) : best;
        }
        // its pale bone holds a little of its own light: it is never drawn quite black in the dark of the bowl
        int block = Math.max(LightTexture.block(c), 4), sky = LightTexture.sky(c);
        return LightTexture.pack(block, sky);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int packedLight, int packedOverlay,
                               float r, float g, float b, float a) {
        if (!pose.ready()) return;
        place(poseStack);
        out = consumer;
        overlay = OverlayTexture.pack(OverlayTexture.u(hurtFlash), OverlayTexture.v(false));
        red = r; green = g; blue = b; alpha = a;
        pose.emit(sink, LightTexture.FULL_BRIGHT, false);
        out = null;
    }

    /**
     * Draws its light again over it as eyes are (its eye slits, its heart, the pipes of its crest, its blades' edges),
     * each part at its own strength, times {@code scale}; only what is over {@code from} of that strength is drawn, so
     * a second pass can add what is brighter than full.
     */
    public void renderGlow(PoseStack poseStack, VertexConsumer consumer, float scale, float from) {
        if (!pose.ready()) return;
        place(poseStack);
        out = consumer;
        glowScale = scale;
        glowFrom = from;
        pose.emit(glowSink, LightTexture.FULL_BRIGHT, true);
        out = null;
    }

    /** The pose is the world's: undoes LivingEntityRenderer's flip of a model (a scale of -1, -1, 1 and a drop of 1.501). */
    private void place(PoseStack poseStack) {
        poseStack.pushPose();
        poseStack.translate(0.0F, 1.501F, 0.0F);
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        matrix.set(poseStack.last().pose());
        normals.set(poseStack.last().normal());
        poseStack.popPose();
    }

    private void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz, int light, float glow) {
        matrix.transform(p4.set(x, y, z, 1.0F));
        normals.transform(n3.set(nx, ny, nz));
        out.vertex(p4.x(), p4.y(), p4.z(), red, green, blue, alpha, u, v, overlay, light, n3.x(), n3.y(), n3.z());
    }

    private void glowVertex(float x, float y, float z, float u, float v, float nx, float ny, float nz, int light, float glow) {
        matrix.transform(p4.set(x, y, z, 1.0F));
        normals.transform(n3.set(nx, ny, nz));
        // eyes add their light one for one, so its strength rides in the colour (an alpha does nothing to them)
        float c = Mth.clamp(glow * glowScale - glowFrom, 0.0F, 1.0F);
        out.vertex(p4.x(), p4.y(), p4.z(), c, c, c, 1.0F, u, v, OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, n3.x(), n3.y(), n3.z());
    }
}
