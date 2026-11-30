package com.explorationremix.client.plating;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.plating.Plating;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;

/**
 * A plated piece's plating, drawn over it as it is worn (0.29.0; HumanoidArmorLayerMixin, once the piece is drawn):
 * the hide or plates painted in vanilla's armor layout (tools/plating.py), on a humanoid a quarter pixel larger than the
 * armor's, posed as the armor is, so the armor shows wherever the plating is clear. The helmet, chestplate and boots
 * take the outer look, the leggings the inner, as armor textures do. The Mossback Hide's markings glow, faint while the
 * wearer stands still and full while they move (Taran's card pick "Lights up as you move").
 */
public final class PlatingLook {
    /** The plating's growth over the armor's own (vanilla's 1.0 outer, 0.5 inner), in model pixels. */
    private static final float OVER = 0.25F;
    /** How far the markings' light lies over the plating, in model pixels, so the plating never hides it. */
    private static final float LIFT = 0.05F;
    /** The markings' light standing still, and the stride at which it is full (the walk's speed, 0 to 1). */
    private static final float DIM = 0.15F, FULL_STRIDE = 0.6F;

    private static HumanoidModel<LivingEntity> outer, inner, outerLight, innerLight;
    private static final Map<Plating.Kind, ResourceLocation[]> TEXTURES = new EnumMap<>(Plating.Kind.class);

    private PlatingLook() {}

    private static HumanoidModel<LivingEntity> model(boolean innerLayer, boolean light) {
        if (outer == null) {
            outer = mesh(1.0F + OVER);
            inner = mesh(0.5F + OVER);
            outerLight = mesh(1.0F + OVER + LIFT);
            innerLight = mesh(0.5F + OVER + LIFT);
        }
        return light ? (innerLayer ? innerLight : outerLight) : innerLayer ? inner : outer;
    }

    private static HumanoidModel<LivingEntity> mesh(float grow) {
        return new HumanoidModel<>(LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(grow), 0.0F), 64, 32).bakeRoot());
    }

    /** Posed as {@code armor} is, showing only {@code slot}'s parts; false for a slot armor is not drawn in. */
    @SuppressWarnings("unchecked")
    private static boolean posed(HumanoidModel<LivingEntity> m, HumanoidModel<?> armor, EquipmentSlot slot) {
        ((HumanoidModel<LivingEntity>) armor).copyPropertiesTo(m);
        m.setAllVisible(false);
        switch (slot) {
            case HEAD -> m.head.visible = true;
            case CHEST -> { m.body.visible = true; m.rightArm.visible = true; m.leftArm.visible = true; }
            case LEGS -> { m.body.visible = true; m.rightLeg.visible = true; m.leftLeg.visible = true; }
            case FEET -> { m.rightLeg.visible = true; m.leftLeg.visible = true; }
            default -> { return false; }
        }
        return true;
    }

    /** {@code kind}'s textures: outer, inner, outer glow, inner glow. */
    private static ResourceLocation texture(Plating.Kind kind, boolean innerLayer, boolean glow) {
        ResourceLocation[] t = TEXTURES.computeIfAbsent(kind, k -> {
            ResourceLocation[] out = new ResourceLocation[4];
            for (int i = 0; i < 4; i++) {
                out[i] = new ResourceLocation(ExplorationRemix.MOD_ID, "textures/models/plating/" + k.id + "_"
                        + ((i & 1) == 0 ? "outer" : "inner") + (i >= 2 ? "_glow" : "") + ".png");
            }
            return out;
        });
        return t[(innerLayer ? 1 : 0) + (glow ? 2 : 0)];
    }

    /** {@code entity}'s piece in {@code slot} has just been drawn with {@code armor}: its plating, if it has any. */
    public static void draw(PoseStack pose, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot, int light, HumanoidModel<?> armor) {
        ItemStack stack = entity.getItemBySlot(slot);
        Plating.Kind kind = Plating.of(stack);
        if (kind == null || !(stack.getItem() instanceof ArmorItem a) || a.getEquipmentSlot() != slot) return;
        boolean innerLayer = slot == EquipmentSlot.LEGS;
        HumanoidModel<LivingEntity> m = model(innerLayer, false);
        if (!posed(m, armor, slot)) return;
        m.renderToBuffer(pose, buffers.getBuffer(RenderType.armorCutoutNoCull(texture(kind, innerLayer, false))), light,
                OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        if (kind == Plating.Kind.MOSSBACK) {
            HumanoidModel<LivingEntity> lit = model(innerLayer, true);
            posed(lit, armor, slot);
            float b = glow(entity);
            lit.renderToBuffer(pose, buffers.getBuffer(Light.TYPE.apply(texture(kind, innerLayer, true))), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, b, b, b, 1.0F);
        }
    }

    /** How bright the Mossback Hide's markings are on {@code wearer}: faint standing still, full at a walk. */
    static float glow(LivingEntity wearer) {
        float stride = wearer.walkAnimation.speed(Minecraft.getInstance().getFrameTime());
        return DIM + (1.0F - DIM) * Mth.clamp(stride / FULL_STRIDE, 0.0F, 1.0F);
    }

    /**
     * The markings' light: added as eyes are (full-bright, fading into the fog), and pulled towards the eye as armor is
     * (RenderType.armorCutoutNoCull's view offset). Drawn as eyes alone it lay behind the plating it was painted on, as
     * far behind as armor is pulled forward, and the plating hid it.
     */
    private static final class Light extends RenderType {
        private Light(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                      Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }

        static final Function<ResourceLocation, RenderType> TYPE = Util.memoize(tex -> create("explorationremix_plating_light",
                DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
                        .setShaderState(RENDERTYPE_EYES_SHADER)
                        .setTextureState(new TextureStateShard(tex, false, false))
                        .setTransparencyState(ADDITIVE_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                        .createCompositeState(false)));
    }
}
