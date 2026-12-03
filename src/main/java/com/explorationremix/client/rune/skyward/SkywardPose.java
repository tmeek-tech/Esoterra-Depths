package com.explorationremix.client.rune.skyward;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.rune.tool.Skyward;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import javax.annotation.Nullable;

/**
 * The Skyward tool raised to the sky while its hold gathers (0.35.9; Taran's card answer for the pose: "Raised to the
 * sky"): it comes up over a few ticks, held aloft, trembling more as the light gathers, and sinks back if the hold breaks.
 * In first person the tool rises into the top of the view, its head to the sky; seen from outside the arm goes straight
 * up with the tool upright above the fist (SwingPoses and BladeGrip carry it out).
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SkywardPose {
    /** How long the tool takes to come up, and to sink back after a broken hold (ticks). */
    static final float UP = 7.0F, DOWN = 6.0F;
    /**
     * First person, raised: the tool's move (blocks: right, up, back toward the eye) and its turn about the hand (degrees:
     * yaw, pitch, roll), for the right hand (the left mirrors it).
     */
    static final float[] HELD = {0.0F, 0.42F, -0.08F, 50.0F, -30.0F, 0.0F};
    /** Seen from outside, raised: the arm's turns (radians: x, y, z for the right arm) and the tool's in the fist (wrist, turn). */
    static final float ARM_X = -2.9F, ARM_Y = 0.0F, ARM_Z = 0.12F, WRIST = -0.8F, TURN = -1.2F;
    /** The sprite pixel of a handheld item's grip, as SwingRender takes it. */
    private static final float GRIP_X = 2.5F, GRIP_Y = 13.5F;

    /** Dev: the first-person raised pose set outright (six numbers as {@link #HELD}), or null. */
    @Nullable private static float[] devHeld;
    /** Dev: the outside pose set outright (arm x, y, z, wrist, turn), or null. */
    @Nullable private static float[] devOutside;

    private SkywardPose() {}

    public static void devHeld(@Nullable float[] v) { devHeld = v; }

    public static void devOutside(@Nullable float[] v) { devOutside = v; }

    /** How far {@code p}'s tool is raised now, 0 to 1 ({@code partial} into the tick). */
    static float raised(Player p, float partial) {
        float age = SkywardClient.age(p, partial);
        if (age >= 0.0F) return smooth(age / UP);
        float since = SkywardClient.sinceLowered(p, partial);
        if (since < 0.0F || since >= DOWN) return 0.0F;
        return 1.0F - smooth(since / DOWN);
    }

    /** Whether {@code p} holds a Skyward tool raised (or coming down) now: their arm is this pose's, not the players' moves' (0.36.0). */
    public static boolean raising(Player p) {
        return hand(p) != null && raised(p, Minecraft.getInstance().getFrameTime()) > 0.0F;
    }

    /** The hand whose tool is raised (null: none). */
    @Nullable
    static InteractionHand hand(Player p) { return SkywardClient.raisedHand(p); }

    private static float smooth(float k) {
        k = Mth.clamp(k, 0.0F, 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }

    // ------------------------------------------------------------------------------------------------ first person

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void hand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        float partial = e.getPartialTick();
        float r = raised(p, partial);
        if (r <= 0.0F || e.getHand() != hand(p)) return;
        ItemStack stack = e.getItemStack();
        if (stack.isEmpty() || !Skyward.isSkyward(stack)) return;
        e.setCanceled(true);
        boolean right = (e.getHand() == InteractionHand.MAIN_HAND) == (p.getMainArm() == HumanoidArm.RIGHT);
        int i = right ? 1 : -1;
        ItemDisplayContext ctx = right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        BakedModel model = mc.getItemRenderer().getModel(stack, p.level(), p, p.getId() + ctx.ordinal());
        Vector3f grip = itemPoint(model, ctx, !right, GRIP_X, GRIP_Y);
        float[] h = devHeld != null ? devHeld : HELD;
        float k = SkywardClient.progress(p, partial);
        float t = SkywardClient.now(partial);
        // a tremble growing as the light gathers, and a last push up at the end
        float shake = 0.15F + 1.6F * k * k;
        float yaw = h[3] + shake * Mth.sin(t * 1.9F), pitch = h[4] + shake * 0.8F * Mth.sin(t * 2.7F + 1.3F), roll = h[5];
        float lift = 0.035F * k * k * k * k;

        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(i * 0.56F, -0.52F - e.getEquipProgress() * 0.6F, -0.72F);
        pose.translate(i * h[0] * r, (h[1] + lift) * r, h[2] * r);
        pose.translate(grip.x, grip.y, grip.z);
        Quaternionf q = new Quaternionf().rotationYXZ(i * yaw * r * Mth.DEG_TO_RAD, pitch * r * Mth.DEG_TO_RAD, i * roll * r * Mth.DEG_TO_RAD);
        pose.mulPose(q);
        pose.translate(-grip.x, -grip.y, -grip.z);
        mc.getEntityRenderDispatcher().getItemInHandRenderer().renderItem(p, stack, ctx, !right, pose, e.getMultiBufferSource(), e.getPackedLight());
        pose.popPose();
    }

    /** Where item pixel (x, y) of an item drawn in {@code ctx} lies, in the space it is placed in (its middle plane). */
    private static Vector3f itemPoint(BakedModel model, ItemDisplayContext ctx, boolean leftHand, float x, float y) {
        PoseStack ps = new PoseStack();
        model.applyTransform(ctx, ps, leftHand);
        ps.translate(-0.5F, -0.5F, -0.5F);
        Vector4f v = new Vector4f(x / 16.0F, 1.0F - y / 16.0F, 0.5F, 1.0F);
        ps.last().pose().transform(v);
        return new Vector3f(v.x, v.y, v.z);
    }

    // ------------------------------------------------------------------------------------------------ seen from outside

    /**
     * After vanilla's own setupAnim on {@code m} for {@code p} (SwingPoses): the holding arm raised straight up, a little
     * out from the body, trembling as the light gathers. True when it posed the model.
     */
    public static boolean pose(HumanoidModel<?> m, Player p) {
        float partial = Minecraft.getInstance().getFrameTime();
        float r = raised(p, partial);
        InteractionHand hand = hand(p);
        if (r <= 0.0F || hand == null) return false;
        HumanoidArm side = hand == InteractionHand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
        boolean right = side == HumanoidArm.RIGHT;
        float s = right ? 1.0F : -1.0F;
        ModelPart arm = right ? m.rightArm : m.leftArm;
        float[] d = devOutside;
        float ax = d != null ? d[0] : ARM_X, ay = d != null ? d[1] : ARM_Y, az = d != null ? d[2] : ARM_Z;
        float k = SkywardClient.progress(p, partial);
        float t = SkywardClient.now(partial) + p.getId() * 7.0F;
        float shake = 0.01F + 0.05F * k * k;
        arm.xRot = Mth.lerp(r, arm.xRot, ax + shake * Mth.sin(t * 1.7F));
        arm.yRot = Mth.lerp(r, arm.yRot, ay * s);
        arm.zRot = Mth.lerp(r, arm.zRot, az * s + shake * 0.6F * Mth.sin(t * 2.3F + 0.7F));
        // the body leans back a touch under the raised arm
        m.body.xRot -= 0.05F * r;
        return true;
    }

    /**
     * How the raised tool turns in the fist of {@code p}'s {@code arm}, into {@code out} (wrist, turn, roll, as BladeGrip
     * takes them): upright above the fist, its face turned half to the front. True when it set them.
     */
    public static boolean grip(Player p, HumanoidArm arm, float[] out) {
        float r = raised(p, Minecraft.getInstance().getFrameTime());
        InteractionHand hand = hand(p);
        if (r <= 0.0F || hand == null) return false;
        HumanoidArm side = hand == InteractionHand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
        if (arm != side) return false;
        float s = side == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        float[] d = devOutside;
        out[0] = r * s * (d != null ? d[3] : WRIST);
        out[1] = r * (d != null ? d[4] : TURN);
        out[2] = 0.0F;
        return true;
    }
}
