package com.explorationremix.client.rune.aura;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.rune.ArmorClient;
import com.explorationremix.rune.RuneGear;
import com.explorationremix.rune.armor.WornRunes;
import com.explorationremix.rune.effect.RuneFx;
import com.explorationremix.rune.engine.ArmorSet;
import com.explorationremix.rune.engine.Piece;
import com.explorationremix.rune.engine.RuneId;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Worn armor's rune looks (0.24.7, Taran 2026-11-28: "Can you have active runes and effect runes give the item it's
 * equipped on a unique visual effect? ... Having a full set of collect runes should also give the armor a subtle visual
 * effect"): a piece whose effect rune is at work wears its rune's own pattern of light on a layer a little larger than
 * the piece, in that rune's own shade between light blue and lilac; and a suit whose four pieces all carry one collect
 * rune (a full set) has a faint band of that set's colour rising over it from the soles to the crown every few seconds.
 * Taran's card answers (28 Nov 2026): two sets rise together, their colours blended into one (0.24.8); three pieces
 * carrying one collect rune (an awake set) show its band at half strength, on those three pieces (0.24.9). A piece's
 * look flares while its rune is at work: a Leap's jump, Second Wind, a glide, a pull up a ledge, and your own Far Sight
 * while you peer.
 *
 * <p>Shown on players and on armor stands, in the world and in the inventory's picture of the player. The layer is cut
 * from the armor as it is drawn (HumanoidArmorLayer's model, caught as it is drawn): each face of each box cut into the
 * texels its texture shows, the boxes grown a little; the pattern reads each cell where it would lie on the wearer
 * standing at rest, so it stays put on a swinging arm.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ArmorAura {
    /** How far the layer stands off each face of a box, and the box grows past its edges (texels). */
    static final float PUSH = 0.5F;
    /** How strong the rim round armor's texels is, of what the look gives it. */
    static final float RIM = 0.6F;
    /** How long a piece flares after its rune was at work (ticks), and how much brighter at its height. */
    static final float PULSE = 16.0F, PULSE_UP = 1.3F;
    /** How much brighter your own helmet's Far Sight is while you peer. */
    static final float PEER_UP = 0.9F;
    /** Armor's looks are drawn this far from the camera (blocks). */
    private static final double SEEN = 48.0;

    private ArmorAura() {}

    // ------------------------------------------------------------------------------------------------ at work

    /** Each wearer's last time each of its runes was at work (on the looks' clock): Leap, Second Wind, a glide, a pull. */
    private static final Map<Integer, float[]> AT_WORK = new HashMap<>();

    /** A rune at work on {@code entity} ({@code what}: RuneFx.ARMOR_LEAP and the rest), as its fx arrives. */
    public static void atWork(int entity, int what) {
        if (what < 0 || what > 3) return;
        float[] at = AT_WORK.computeIfAbsent(entity, k -> new float[]{-1.0E9F, -1.0E9F, -1.0E9F, -1.0E9F});
        at[what] = HeldAura.lookClock(0.0F);
        if (AT_WORK.size() > 256) AT_WORK.clear();
    }

    /** The effect rune whose work {@code what} is. */
    static RuneId worker(int what) {
        return switch (what) {
            case RuneFx.ARMOR_LEAP -> RuneId.LEAP;
            case RuneFx.ARMOR_WIND -> RuneId.SECOND_WIND;
            case RuneFx.ARMOR_GLIDE -> RuneId.GLIDE;
            case RuneFx.ARMOR_CLIMB -> RuneId.CLIMB;
            default -> null;
        };
    }

    /** How much brighter {@code entity}'s piece with {@code effect} is now, from its rune's work. */
    private static float atWork(LivingEntity entity, RuneId effect, float now) {
        float up = 0.0F;
        float[] at = AT_WORK.get(entity.getId());
        if (at != null) {
            for (int w = 0; w < at.length; w++) {
                if (worker(w) != effect) continue;
                // a glide's fx comes again and again as long as it lasts: it stays bright through it
                float length = w == RuneFx.ARMOR_GLIDE ? 8.0F : PULSE;
                up = Math.max(up, PULSE_UP * AuraLook.pulse(now - at[w], length));
            }
        }
        Minecraft mc = Minecraft.getInstance();
        if (effect == RuneId.FAR_SIGHT && entity == mc.player && ArmorClient.peering()) up = Math.max(up, PEER_UP);
        return up;
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut e) {
        AT_WORK.clear();
        LAYOUTS.clear();
        TEXTURES.clear();
    }

    // ------------------------------------------------------------------------------------------------ catching what is drawn

    /** The piece about to be drawn (renderArmorPiece): its wearer, its slot and the buffers; and whether its model is still to come. */
    private static LivingEntity wearer;
    private static EquipmentSlot slot;
    private static MultiBufferSource buffers;
    private static boolean waiting;

    /** HumanoidArmorLayer.renderArmorPiece begins: a player's or an armor stand's piece in {@code s} may get its look. */
    public static void beginPiece(MultiBufferSource b, LivingEntity e, EquipmentSlot s) {
        waiting = false;
        if (!(e instanceof Player) && !(e instanceof ArmorStand)) return;
        if (RuneGear.piece(s) == null || AuraDraw.Shaders.shadowPass()) return;
        Minecraft mc = Minecraft.getInstance();
        if (AuraDraw.inLevel() && mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(e.position()) > SEEN * SEEN) return;
        wearer = e;
        slot = s;
        buffers = b;
        waiting = true;
    }

    /** HumanoidArmorLayer.renderModel begins (the piece's own layer, before a dyed piece's overlay, trim or glint). */
    public static void model(PoseStack pose, Model model, ResourceLocation texture) {
        if (!waiting) return;
        waiting = false;
        LivingEntity e = wearer;
        wearer = null;
        if (!(model instanceof HumanoidModel<?> hm) || e == null) return;
        Piece piece = RuneGear.piece(slot);
        ArmorSet set = WornRunes.of(e);
        RuneId effect = set.effect(piece);
        // the collect sets whose light shows on this piece: full sets, and awake sets (three pieces) on their pieces
        List<RuneId> sets = new ArrayList<>(2);
        float[] strength = new float[2];
        float most = AuraLook.setsOn(set, piece, sets, strength);
        if (effect == null && sets.isEmpty()) return;
        try {
            AuraDraw.Lit lit = light(e, piece, effect, sets, strength, most, pose, hm, texture);
            AuraDraw.put(lit, AuraDraw.Shaders.inUse(), buffers);
        } catch (RuntimeException ex) {
            // a model this doesn't understand (another mod's armor): it goes without its look
            ExplorationRemix.LOGGER.debug("No rune look on {}: {}", texture, ex.toString());
        }
    }

    // ------------------------------------------------------------------------------------------------ the boxes

    /** Faces as a model sends them: four corners each, where they are drawn, their texture's place (0 to 1) and the way they face. */
    private static final class Faces implements VertexConsumer {
        float[] xyz = new float[64 * 12], uv = new float[64 * 8], n = new float[64 * 3];
        int verts;

        void clear() { verts = 0; }

        int count() { return verts / 4; }

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light, float nx, float ny,
                           float nz) {
            int f = verts / 4, q = verts % 4;
            if (f * 12 + 12 > xyz.length) {
                xyz = Arrays.copyOf(xyz, xyz.length * 2);
                uv = Arrays.copyOf(uv, uv.length * 2);
                n = Arrays.copyOf(n, n.length * 2);
            }
            xyz[f * 12 + q * 3] = x;
            xyz[f * 12 + q * 3 + 1] = y;
            xyz[f * 12 + q * 3 + 2] = z;
            uv[f * 8 + q * 2] = u;
            uv[f * 8 + q * 2 + 1] = v;
            if (q == 0) {
                n[f * 3] = nx;
                n[f * 3 + 1] = ny;
                n[f * 3 + 2] = nz;
            }
            verts++;
        }

        // the model sends whole vertices (above); the rest is never used
        @Override
        public VertexConsumer vertex(double x, double y, double z) { return this; }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) { return this; }

        @Override
        public VertexConsumer uv(float u, float v) { return this; }

        @Override
        public VertexConsumer overlayCoords(int u, int v) { return this; }

        @Override
        public VertexConsumer uv2(int u, int v) { return this; }

        @Override
        public VertexConsumer normal(float x, float y, float z) { return this; }

        @Override
        public void endVertex() {}

        @Override
        public void defaultColor(int r, int g, int b, int a) {}

        @Override
        public void unsetDefaultColor() {}
    }

    private static final Faces DRAWN = new Faces(), REST = new Faces();

    /** The model's faces as drawn now ({@link #DRAWN}), and where they lie with the wearer standing at rest ({@link #REST}, in pixels). */
    private static boolean capture(PoseStack pose, HumanoidModel<?> m) {
        DRAWN.clear();
        REST.clear();
        m.renderToBuffer(pose, DRAWN, 0xF000F0, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        ModelPart[] parts = {m.head, m.hat, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
        PartPose[] kept = new PartPose[parts.length];
        for (int i = 0; i < parts.length; i++) {
            kept[i] = parts[i].storePose();
            parts[i].resetPose();
        }
        try {
            PoseStack rest = new PoseStack();
            rest.scale(16.0F, 16.0F, 16.0F);
            m.renderToBuffer(rest, REST, 0xF000F0, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        } finally {
            for (int i = 0; i < parts.length; i++) parts[i].loadPose(kept[i]);
        }
        return DRAWN.count() == REST.count() && DRAWN.count() > 0;
    }

    // ------------------------------------------------------------------------------------------------ the texture

    /** An armor texture's pixels (ABGR), read once. */
    private record Tex(int w, int h, int[] abgr) {
        static final Tex NONE = new Tex(0, 0, new int[0]);

        int at(int x, int y) { return x < 0 || y < 0 || x >= w || y >= h ? 0 : abgr[y * w + x]; }
    }

    private static final Map<ResourceLocation, Tex> TEXTURES = new HashMap<>();

    private static Tex texture(ResourceLocation loc) {
        Tex t = TEXTURES.get(loc);
        if (t != null) return t;
        t = Tex.NONE;
        Optional<Resource> r = Minecraft.getInstance().getResourceManager().getResource(loc);
        if (r.isPresent()) {
            try (InputStream in = r.get().open(); NativeImage img = NativeImage.read(in)) {
                int w = img.getWidth(), h = img.getHeight();
                int[] px = new int[w * h];
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = img.getPixelRGBA(x, y);
                t = new Tex(w, h, px);
            } catch (Exception ex) {
                t = Tex.NONE;
            }
        }
        TEXTURES.put(loc, t);
        return t;
    }

    /** A face's cells, cut once for each texture and place on it. */
    private record Where(ResourceLocation tex, int s0, int s1, int s2, int s3, int s4, int s5, int s6, int s7) {}

    private static final Map<Where, AuraShell.Layout> LAYOUTS = new HashMap<>();

    private static AuraShell.Layout layout(ResourceLocation loc, Tex t, float[] st) {
        Where w = new Where(loc, Math.round(st[0] * 8), Math.round(st[1] * 8), Math.round(st[2] * 8), Math.round(st[3] * 8), Math.round(st[4] * 8),
                Math.round(st[5] * 8), Math.round(st[6] * 8), Math.round(st[7] * 8));
        AuraShell.Layout l = LAYOUTS.get(w);
        if (l == null) {
            if (LAYOUTS.size() > 8192) LAYOUTS.clear();
            l = AuraShell.layout(st, t.w, t.h, t::at, AuraLook.ARMOR_RIM);
            LAYOUTS.put(w, l);
        }
        return l;
    }

    // ------------------------------------------------------------------------------------------------ the look

    private static AuraDraw.Lit light(LivingEntity e, Piece piece, RuneId effect, List<RuneId> sets, float[] setStrength,
                                      float setMost, PoseStack pose, HumanoidModel<?> m, ResourceLocation texture) {
        Tex tex = texture(texture);
        if (tex.w == 0 || !capture(pose, m)) return null;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getFrameTime();
        float t = HeldAura.lookClock(partial);
        float stride = e.walkAnimation.position(partial);
        float strength = effect == null ? 0.0F : 1.0F + atWork(e, effect, t);
        // the sets rise together, their colours blended into one
        boolean set = !sets.isEmpty();
        int er = AuraLook.armorColour(effect), sr = AuraLook.setColour(sets, setStrength);
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix());
        boolean inWorld = AuraDraw.inLevel();
        Vector3f eye = inWorld ? AuraDraw.eye(view) : null;
        AuraDraw.Lit lit = new AuraDraw.Lit(RenderSystem.getProjectionMatrix(), view);
        AuraLook.Cell cell = new AuraLook.Cell();
        float[] white = new float[1], st = new float[8], grown = new float[12], corners = new float[12], rest = new float[3];
        float[] drawnBox = new float[3], restBox = new float[3], dn = new float[3], rn = new float[3];
        int faces = DRAWN.count();
        int seed = e.getId() * 0x2C1B3C6D;
        int ordinal = piece.ordinal();
        for (int f = 0; f < faces; f++) {
            // each box sends its six faces together: its middle tells which way each faces out
            if (f % 6 == 0) {
                middle(DRAWN.xyz, f, Math.min(6, faces - f), drawnBox);
                middle(REST.xyz, f, Math.min(6, faces - f), restBox);
            }
            outward(DRAWN, f, drawnBox, dn);
            outward(REST, f, restBox, rn);
            int o = f * 12;
            if (eye != null) {
                float mx = (DRAWN.xyz[o] + DRAWN.xyz[o + 6]) * 0.5F, my = (DRAWN.xyz[o + 1] + DRAWN.xyz[o + 7]) * 0.5F,
                        mz = (DRAWN.xyz[o + 2] + DRAWN.xyz[o + 8]) * 0.5F;
                if (dn[0] * (eye.x - mx) + dn[1] * (eye.y - my) + dn[2] * (eye.z - mz) <= 0) continue;
            }
            for (int q = 0; q < 4; q++) {
                st[q * 2] = REST.uv[f * 8 + q * 2] * tex.w;
                st[q * 2 + 1] = REST.uv[f * 8 + q * 2 + 1] * tex.h;
            }
            AuraShell.Layout l = layout(texture, tex, st);
            if (l.count == 0) continue;
            float texel = Math.min(HeldAura.dist(DRAWN.xyz, o, o + 3) / l.na, HeldAura.dist(DRAWN.xyz, o, o + 9) / l.nb);
            AuraShell.inflate(Arrays.copyOfRange(DRAWN.xyz, o, o + 12), dn, PUSH * texel, PUSH * texel, grown);
            float[] restFace = Arrays.copyOfRange(REST.xyz, o, o + 12);
            for (int j = 0; j < l.count; j++) {
                float a0 = l.ab[j * 4], b0 = l.ab[j * 4 + 1], a1 = l.ab[j * 4 + 2], b1 = l.ab[j * 4 + 3];
                AuraShell.at(restFace, 0, (a0 + a1) * 0.5F, (b0 + b1) * 0.5F, rest, 0);
                where(cell, rest, rn, ordinal);
                cell.out = l.out[j];
                cell.in = l.in[j];
                cell.key = l.texels[j] * 31 + ordinal;
                float le = 0.0F, ls = 0.0F, we = 0.0F, ws = 0.0F;
                if (effect != null) {
                    le = AuraLook.armor(effect, cell, t, seed, stride, white) * strength;
                    we = white[0];
                }
                if (set) {
                    ls = AuraLook.set(cell, t, white) * setMost;
                    ws = white[0];
                }
                // the rim round a box's faces stands out as flat panes from the side: kept faint
                float fade = cell.out > 0 ? RIM * AuraLook.fade(cell.out, AuraLook.ARMOR_RIM) : 1.0F;
                float lum = (le + ls) * fade;
                if (lum < 0.004F) continue;
                // the effect's colour and the set's, as much of each as it lights
                float k = ls / (le + ls);
                float r = mixWhite(chan(er, 16), we, strength) * (1.0F - k) + mixWhite(chan(sr, 16), ws, 1.0F) * k;
                float g = mixWhite(chan(er, 8), we, strength) * (1.0F - k) + mixWhite(chan(sr, 8), ws, 1.0F) * k;
                float b = mixWhite(chan(er, 0), we, strength) * (1.0F - k) + mixWhite(chan(sr, 0), ws, 1.0F) * k;
                AuraShell.at(grown, 0, a0, b0, corners, 0);
                AuraShell.at(grown, 0, a1, b0, corners, 3);
                AuraShell.at(grown, 0, a1, b1, corners, 6);
                AuraShell.at(grown, 0, a0, b1, corners, 9);
                lit.square(corners, 0, r, g, b, Math.min(1.0F, lum));
            }
        }
        return lit;
    }

    private static float chan(int rgb, int shift) { return ((rgb >> shift) & 255) / 255.0F; }

    /** A colour channel taken {@code white} of the way to white, and further as its piece flares. */
    private static float mixWhite(float c, float white, float strength) {
        float w = Math.min(1.0F, white + 0.25F * Math.max(0.0F, strength - 1.0F));
        return c + (1.0F - c) * w;
    }

    /** The middle of {@code count} faces' corners from face {@code f}. */
    private static void middle(float[] xyz, int f, int count, float[] out) {
        float x = 0, y = 0, z = 0;
        for (int i = f * 12; i < (f + count) * 12; i += 3) {
            x += xyz[i];
            y += xyz[i + 1];
            z += xyz[i + 2];
        }
        int m = count * 4;
        out[0] = x / m;
        out[1] = y / m;
        out[2] = z / m;
    }

    /** The way face {@code f} faces (as the model gave it), turned to face away from its box's middle. */
    private static void outward(Faces fs, int f, float[] box, float[] out) {
        float nx = fs.n[f * 3], ny = fs.n[f * 3 + 1], nz = fs.n[f * 3 + 2];
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1.0E-6F) {
            AuraShell.normal(fs.xyz, f * 12, out);
        } else {
            out[0] = nx / l;
            out[1] = ny / l;
            out[2] = nz / l;
        }
        int o = f * 12;
        float mx = (fs.xyz[o] + fs.xyz[o + 6]) * 0.5F - box[0], my = (fs.xyz[o + 1] + fs.xyz[o + 7]) * 0.5F - box[1],
                mz = (fs.xyz[o + 2] + fs.xyz[o + 8]) * 0.5F - box[2];
        if (out[0] * mx + out[1] * my + out[2] * mz < 0) {
            out[0] = -out[0];
            out[1] = -out[1];
            out[2] = -out[2];
        }
    }

    /**
     * Where a cell lies on the wearer at rest ({@code p} in the model's pixels: y down from the neck, the soles at 24,
     * x to the wearer's left, z to the back), and the way it faces ({@code n}), as the looks read it.
     */
    static void where(AuraLook.Cell c, float[] p, float[] n, int piece) {
        c.h = 24.0F - p[1];
        c.x = p[0];
        c.z = p[2];
        c.round = (float) Math.atan2(p[0], -p[2]);
        float centre = 0.0F;
        if (c.h < 12.0F) centre = p[0] >= 0 ? 1.9F : -1.9F;
        else if (c.h < 24.0F && Math.abs(p[0]) > 4.5F) centre = p[0] >= 0 ? 6.0F : -6.0F;
        c.limb = (float) Math.atan2(p[0] - centre, -p[2]);
        c.nx = n[0];
        c.ny = n[1];
        c.nz = n[2];
        c.piece = piece;
    }
}
