package com.explorationremix.client.rune.aura;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.rune.RuneConfig;
import com.explorationremix.rune.RuneGear;
import com.explorationremix.rune.engine.CastMachine;
import com.explorationremix.rune.engine.CastReading;
import com.explorationremix.rune.engine.CastState;
import com.explorationremix.rune.engine.Element;
import com.explorationremix.rune.engine.Host;
import com.explorationremix.rune.engine.HostSpec;
import com.explorationremix.rune.engine.Reading;
import com.explorationremix.rune.engine.RuneId;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * A rune weapon's look in the hand (0.24.7, Taran 2026-11-28): its active rune's own pattern of light on a layer a
 * little larger than the weapon, shown only while the weapon has the energy to cast, in one light blue that its element
 * passive tints (0.28.0, Taran 2026-11-30; it was each rune's casts' colour, or its element's). It replaces the old
 * ready light (0.12 to 0.24.6): when a weapon that ran short is ready to cast again, the old sweep runs from the hand to
 * the tip (0.12 to 0.22.6's, back in 0.28.0; 0.24.7 had a short flare of the whole look), the look showing behind it,
 * and its holder hears the ready sound. A bow's or crossbow's look grows brighter as it is drawn; your own weapon's look
 * is stronger and paler once its second phase is awake. Since 0.28.0 the layer reaches one texel past the weapon's
 * edges, fainter there, and the whole look is a little fainter (Taran: "make the effect for weapons smaller around the
 * blade or more transparent"); it covers the weapon's sides too, its edges one texel thick, not only its front and back
 * (Taran: "The effect only covers the front and back of the sword. Can you have it cover the sides too?").
 *
 * <p>Since 0.35.9 a tool with a tool rune, and a sword, bow or crossbow with a passive rune and no active one, shows the
 * rest look ({@code AuraLook.rest}): a soft glow breathing slowly, always shown, tinted by an element passive as the
 * ready looks are; a Skyward tool held up burns brighter and whiter as its hold gathers.
 *
 * <p>The layer lies on what is actually drawn for the item: the faces of its model (or, for an item with its own
 * renderer such as Create's cardboard sword, the faces that renderer sends through ItemRenderer.renderQuadList), cut
 * into the texels they show (AuraShell), each face's layer standing a little off it, with a rim round its outline. The
 * look (AuraLook) lights each cell by where it lies along and across the weapon. AuraDraw puts it on the screen.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class HeldAura {
    /** How ready a weapon with the energy but waiting out a cast's delay counts. */
    static final float WAITING = 0.35F;
    /** Players' weapons are followed this far from the camera. */
    private static final double SEEN = 64.0;
    /** How far a face's layer stands off it, and a box's grows past its edges (texels). */
    static final float PUSH = 0.55F;
    /**
     * How far an item's edge's layer stands off it, and grows past its ends (texels): less than a face's, so the sides keep
     * close; across the item's thickness it grows {@link #PUSH}, to meet the front's and back's layers.
     */
    static final float EDGE_PUSH = 0.2F;
    /**
     * An edge's light fades as it turns side-on to the eye (the cosine of its angle to the eye, from nothing at the first to
     * all at the second): seen side-on, an item's many edges line up one behind another, and their light, added up, would
     * draw hard bright streaks across it.
     */
    static final float EDGE_SIDE_ON = 0.12F, EDGE_FACE_ON = 0.5F;
    /** Your own weapon with its second phase awake: this much stronger, and this much nearer white. */
    static final float EMPOWERED = 1.25F, EMPOWERED_WHITE = 0.22F;

    private HeldAura() {}

    /** One hand holding a rune weapon or a runed tool: what its look is, and when it shows. */
    private static final class Hand {
        final AuraReady ready = new AuraReady();
        RuneId active;
        /** The rest look (0.35.9): a tool's tool rune, or a weapon's passive with no active rune. */
        boolean rest;
        Element element = Element.NONE;
        boolean empowered;
    }

    private static final Map<Long, Hand> HANDS = new HashMap<>();
    private static final Set<Long> SEEN_NOW = new HashSet<>();
    private static int clock;
    /** Dev: the looks' clock held still at this tick (-1: off); the ready sweep held this many ticks in (-1: off); every look shown. */
    private static float devClock = -1.0F, devFlare = -1.0F;
    private static boolean devForce;

    private static long key(int entity, InteractionHand hand) { return ((long) entity << 1) | (hand == InteractionHand.OFF_HAND ? 1 : 0); }

    /** The local player's main hand: the weapon and the slot it sits in (another slot is another weapon). */
    private record Held(Item item, int slot) {}

    // ------------------------------------------------------------------------------------------------ when it shows

    /**
     * How ready a weapon is: 1 ready to cast, {@link #WAITING} with the energy but waiting out a delay, 0 short of
     * energy (or not able to cast at all).
     */
    static float readiness(Reading r, HostSpec spec, ItemStack stack, long now) {
        CastState s = RuneGear.state(stack, spec, now);
        int next = CastMachine.next(s, r, now, RuneConfig.limits());
        if (next < 0) return 0.0F;
        CastReading c = r.casts().get(next);
        if (CastMachine.energyAt(s, spec, now) + 1.0E-3F < c.cost()) return 0.0F;
        return now < s.readyAt ? WAITING : 1.0F;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        clock++;
        long now = mc.level.getGameTime();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        SEEN_NOW.clear();
        for (Player p : mc.level.players()) {
            if (p.distanceToSqr(eye) > SEEN * SEEN) continue;
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack stack = p.getItemInHand(hand);
                Object held = p == mc.player && hand == InteractionHand.MAIN_HAND ? new Held(stack.getItem(), p.getInventory().selected) : stack.getItem();
                long key = key(p.getId(), hand);
                if (RuneGear.tool(stack) != null) {
                    // a tool with its tool rune (0.35.9): the rest look, always shown
                    rests(key, held, Element.NONE);
                    continue;
                }
                if (RuneGear.host(stack) == null || !RuneGear.hasRunes(stack)) continue;
                HostSpec spec = RuneGear.spec(stack);
                Reading r = RuneGear.reading(stack, p);
                if (spec == null || r == null) continue;
                if (r.active() == null) {
                    // a passive and no active rune (0.35.9): the rest look, tinted by an element passive
                    if (r.passive() != null) rests(key, held, r.element());
                    continue;
                }
                SEEN_NOW.add(key);
                Hand h = HANDS.computeIfAbsent(key, k -> new Hand());
                h.active = r.active();
                h.rest = false;
                h.element = r.element();
                // another player's XP level is not sent to this game: only your own weapon shows its second phase
                h.empowered = p == mc.player && r.empowered();
                boolean sweeps = h.ready.update(held, readiness(r, spec, stack, now), clock);
                // only your own weapons are heard (runes.ready: a quiet shimmer and a soft note)
                if (sweeps && p == mc.player) {
                    mc.level.playLocalSound(p.getX(), p.getEyeY(), p.getZ(), ERSounds.RUNES_READY.get(), SoundSource.PLAYERS, 0.5F,
                            0.97F + p.getRandom().nextFloat() * 0.06F, false);
                }
            }
        }
        HANDS.keySet().retainAll(SEEN_NOW);
    }

    /** A hand showing the rest look this tick ({@code held}: what it holds), in light blue tinted by {@code element}. */
    private static void rests(long key, Object held, Element element) {
        SEEN_NOW.add(key);
        Hand h = HANDS.computeIfAbsent(key, k -> new Hand());
        h.active = null;
        h.rest = true;
        h.element = element;
        h.empowered = false;
        // always ready: it waits on no energy, and comes in at once with no sweep
        h.ready.update(held, 1.0F, clock);
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut e) {
        HANDS.clear();
        devClock = -1.0F;
        devFlare = -1.0F;
        devForce = false;
    }

    /** Dev ("! aura clock t"): the looks' clock held still at {@code t}; below 0, let go. */
    public static void devClock(float t) { devClock = t; }

    /** Dev ("! aura sweep age"): every weapon's ready sweep held {@code age} ticks in; below 0, let go. */
    public static void devFlare(float age) { devFlare = age; }

    /** Dev ("! aura force on|off"): every rune weapon in hand shows its look, whatever its energy. */
    public static void devForce(boolean on) { devForce = on; }

    /** The looks' clock this frame (the armor's looks run on it too). */
    static float lookClock(float partial) { return devClock >= 0 ? devClock : clock + partial; }

    /** How far a bow or crossbow is drawn: 0 at rest, 1 full (a loaded crossbow is full); 1 for anything else. */
    static float drawn(Player p, InteractionHand hand, ItemStack stack) {
        Host host = RuneGear.host(stack);
        if (host == Host.BOW) {
            return p.isUsingItem() && p.getUsedItemHand() == hand ? BowItem.getPowerForTime(p.getTicksUsingItem()) : 0.0F;
        }
        if (host == Host.CROSSBOW) {
            if (CrossbowItem.isCharged(stack)) return 1.0F;
            if (!p.isUsingItem() || p.getUsedItemHand() != hand) return 0.0F;
            return Math.min(1.0F, p.getTicksUsingItem() / (float) Math.max(1, CrossbowItem.getChargeDuration(stack)));
        }
        return 1.0F;
    }

    // ------------------------------------------------------------------------------------------------ catching what is drawn

    /** A held weapon being drawn with its look showing: the faces drawn for it, and where, and how its look is lit. */
    private static final class Capture {
        final boolean firstPerson, bow;
        final RuneId active;
        /** The rest look (0.35.9), and a Skyward hold's light gathering in it (0 to 1; its hold's ticks). */
        boolean rest;
        float gather, gatherAge;
        final Element element;
        /**
         * How strong its look is (with its draw and phase), how near white beyond the look's own, its clock, and how far
         * its ready sweep has played (ticks; huge when none plays).
         */
        final float strength, white, t, age;
        final int seed;
        /** Where the item was placed (the hand's space); the projection and view it was drawn with; up in the world there. */
        final Matrix4f head, proj, view;
        final Vector3f up;
        final List<Matrix4f> poses = new ArrayList<>();
        final List<BakedQuad> quads = new ArrayList<>();

        Capture(boolean firstPerson, boolean bow, RuneId active, Element element, float strength, float white, float t, float age, int seed,
                Matrix4f head, Matrix4f proj, Matrix4f view, Vector3f up) {
            this.firstPerson = firstPerson;
            this.bow = bow;
            this.active = active;
            this.element = element;
            this.strength = strength;
            this.white = white;
            this.t = t;
            this.age = age;
            this.seed = seed;
            this.head = new Matrix4f(head);
            this.proj = new Matrix4f(proj);
            this.view = new Matrix4f(view);
            this.up = up;
        }

        void add(Matrix4f pose, List<BakedQuad> faces) {
            if (faces.isEmpty()) return;
            Matrix4f at = new Matrix4f(pose);
            for (BakedQuad q : faces) {
                poses.add(at);
                quads.add(q);
            }
        }
    }

    /** The weapon being drawn now; whether it is drawn by its own renderer (its faces then come through renderQuadList). */
    private static Capture current;
    private static boolean custom;

    static void beginLevel() {
        current = null;
        custom = false;
    }

    /**
     * Before a held item is drawn ({@code pose} as it is handed to ItemRenderer): if it is a rune weapon whose look shows,
     * its faces are gathered: a plain model's here, as ItemRenderer will draw them; a custom renderer's as it draws them.
     */
    public static void beginItem(LivingEntity holder, ItemStack stack, ItemDisplayContext ctx, boolean leftHand, PoseStack pose) {
        current = null;
        custom = false;
        if (!AuraDraw.inLevel() || HANDS.isEmpty() || !(holder instanceof Player p) || stack.isEmpty()) return;
        boolean first = ctx.firstPerson();
        if (!first && ctx != ItemDisplayContext.THIRD_PERSON_LEFT_HAND && ctx != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) return;
        Minecraft mc = Minecraft.getInstance();
        boolean right = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        InteractionHand hand = (right ? HumanoidArm.RIGHT : HumanoidArm.LEFT) == p.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        Hand h = HANDS.get(key(p.getId(), hand));
        if (h == null || h.active == null && !h.rest || AuraDraw.Shaders.shadowPass()) return;
        float partial = mc.getFrameTime();
        float shown = devForce ? 1.0F : h.ready.shown(partial);
        float age = devFlare >= 0 ? devFlare : h.ready.age(clock + partial);
        // the ready sweep plays from its first moment, while the look is still coming in behind it
        if (shown <= 0.004F && !(age >= 0 && age < AuraLook.SWEEP_END)) return;
        Host host = RuneGear.host(stack);
        boolean bow = host == Host.BOW || host == Host.CROSSBOW;
        float strength = AuraLook.WEAPON_GAIN * shown * (bow ? AuraLook.draw(drawn(p, hand, stack)) : 1.0F) * (h.empowered ? EMPOWERED : 1.0F);
        float white = h.empowered ? EMPOWERED_WHITE : 0.0F;
        Matrix3f back = new Matrix3f(RenderSystem.getInverseViewRotationMatrix()).transpose();
        Vector3f up = back.transform(new Vector3f(0, 1, 0));
        Capture c = new Capture(first, bow, h.active, h.element, strength, white, lookClock(partial), age, (int) key(p.getId(), hand) * 0x01000193,
                pose.last().pose(), RenderSystem.getProjectionMatrix(), RenderSystem.getModelViewMatrix(), up);
        if (h.rest) {
            c.rest = true;
            // a Skyward tool held up: its light gathering
            c.gather = com.explorationremix.client.rune.skyward.SkywardClient.gathering(p, hand, partial);
            c.gatherAge = c.gather > 0.0F ? com.explorationremix.client.rune.skyward.SkywardClient.age(p, partial) : 0.0F;
        }
        BakedModel model = mc.getItemRenderer().getModel(stack, p.level(), p, p.getId() + ctx.ordinal());
        PoseStack at = new PoseStack();
        at.last().pose().set(pose.last().pose());
        at.last().normal().set(pose.last().normal());
        model = model.applyTransform(ctx, at, leftHand);
        at.translate(-0.5F, -0.5F, -0.5F);
        if (model.isCustomRenderer()) {
            custom = true;
        } else {
            RandomSource random = RandomSource.create();
            for (BakedModel part : model.getRenderPasses(stack, true)) {
                for (Direction d : Direction.values()) {
                    random.setSeed(42L);
                    c.add(at.last().pose(), part.getQuads(null, d, random));
                }
                random.setSeed(42L);
                c.add(at.last().pose(), part.getQuads(null, null, random));
            }
        }
        current = c;
    }

    /** ItemRenderer.renderQuadList, while a weapon with its own renderer is drawn: these faces, drawn at {@code pose}. */
    public static void quads(PoseStack pose, List<BakedQuad> faces) {
        if (custom && current != null) current.add(pose.last().pose(), faces);
    }

    /** After a held item is drawn: its look, drawn among the world's buffers or kept for later. */
    public static void endItem(MultiBufferSource buffers) {
        Capture c = current;
        current = null;
        custom = false;
        if (c == null || c.quads.isEmpty()) return;
        AuraDraw.put(light(c), c.firstPerson || AuraDraw.Shaders.inUse(), buffers);
    }

    // ------------------------------------------------------------------------------------------------ the faces

    /**
     * A face of an item's model as its layer sees it: its corners, the way it faces, its cells, its texel, whether it shows
     * its whole texture (a box's), and whether it is one texel across (a flat item's edge, or a narrow box's face).
     */
    private record Face(float[] corners, float[] normal, AuraShell.Layout layout, boolean box, float texel, boolean narrow) {
        static final Face NONE = new Face(new float[12], new float[3], AuraShell.Layout.NONE, false, 0.0F, false);
    }

    /** Each face's cells, cut once for each rim (faces live as long as the models they belong to). */
    private static final Map<BakedQuad, Face[]> FACES = new WeakHashMap<>();

    private static Face face(BakedQuad q, float rim) {
        Face[] f = FACES.computeIfAbsent(q, k -> new Face[2]);
        int i = rim > AuraLook.weaponRim(null) ? 1 : 0;
        if (f[i] == null) f[i] = cut(q, rim);
        return f[i];
    }

    /**
     * A face cut into the texels it shows (its corners and their texture coordinates read from its vertices). A face that
     * shows its whole texture is a box's (a model built of boxes): its layer has no rim, the box's faces growing to meet
     * instead. A face one texel across (a flat item's edge) has one cell on each of its texels and no rim (until 0.28.0
     * such faces carried no layer, so a sword's sides showed none).
     */
    private static Face cut(BakedQuad q, float rim) {
        int[] v = q.getVertices();
        int stride = v.length / 4;
        TextureAtlasSprite sprite = q.getSprite();
        if (stride < 6 || sprite == null) return Face.NONE;
        float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
        int w = sprite.contents().width(), h = sprite.contents().height();
        if (u1 == u0 || v1 == v0 || w <= 0 || h <= 0) return Face.NONE;
        float[] pos = new float[12], st = new float[8];
        for (int i = 0; i < 4; i++) {
            int o = i * stride;
            pos[i * 3] = Float.intBitsToFloat(v[o]);
            pos[i * 3 + 1] = Float.intBitsToFloat(v[o + 1]);
            pos[i * 3 + 2] = Float.intBitsToFloat(v[o + 2]);
            st[i * 2] = (Float.intBitsToFloat(v[o + 4]) - u0) / (u1 - u0) * w;
            st[i * 2 + 1] = (Float.intBitsToFloat(v[o + 5]) - v0) / (v1 - v0) * h;
        }
        AuraShell.Pixels px = (x, y) -> pixel(sprite, x, y);
        AuraShell.Layout l = AuraShell.layout(st, w, h, px, rim);
        if (l.count == 0) return Face.NONE;
        float[] n = new float[3];
        AuraShell.normal(pos, 0, n);
        boolean narrow = Math.min(l.na, l.nb) <= 1;
        // a face one texel across (strips along an item's outline, single texels) carries its own texels, no rim; a face
        // mapped aslant none
        if (narrow) l = AuraShell.edge(st, w, h, px);
        if (l.count == 0) return Face.NONE;
        boolean box = !narrow && l.inside == l.na * l.nb;
        if (box) l = AuraShell.layout(st, w, h, px, 0.0F);
        float sa = dist(pos, 0, 3) / l.na, sb = dist(pos, 0, 9) / l.nb;
        return new Face(pos, n, l, box, Math.min(sa, sb), narrow);
    }

    private static int pixel(TextureAtlasSprite sprite, int x, int y) {
        try {
            return sprite.getPixelRGBA(0, x, y);
        } catch (RuntimeException e) {
            return -1;
        }
    }

    // ------------------------------------------------------------------------------------------------ the look

    /** The look on a captured weapon now: its cells, where each lies on the weapon, and how bright each is. */
    private static AuraDraw.Lit light(Capture c) {
        float rim = AuraLook.weaponRim(c.active);
        int faceCount = c.quads.size();
        Face[] faces = new Face[faceCount];
        Matrix4f toHand = new Matrix4f(c.head).invert();
        Vector3f eye = AuraDraw.eye(c.view);
        boolean[] facing = new boolean[faceCount];
        float[] toward = new float[faceCount];
        Vector3f a = new Vector3f(), b = new Vector3f();
        // which faces are turned to the eye (only those are drawn: the layer is seen once), and the flat item's plane
        int flatCells = 0, boxCells = 0, widest = -1;
        for (int i = 0; i < faceCount; i++) {
            Face f = face(c.quads.get(i), rim);
            faces[i] = f;
            if (f.layout.count == 0) continue;
            Matrix4f m = c.poses.get(i);
            m.transformPosition(mid(f.corners, a), a);
            m.transformDirection(b.set(f.normal[0], f.normal[1], f.normal[2]));
            Vector3f toEye = new Vector3f(eye).sub(a);
            float d = b.dot(toEye), len = b.length() * toEye.length();
            facing[i] = d > 0;
            toward[i] = len > 1.0E-12F ? d / len : 0.0F;
            if (f.box) boxCells += f.layout.inside;
            else if (!f.narrow) {
                flatCells += f.layout.inside;
                if (widest < 0 || f.layout.inside > faces[widest].layout.inside) widest = i;
            }
        }
        // the plane of a flat item (in the hand's space), and which side of it each face is. It faces the model's front
        // whichever of the item's front and back came first: a model's faces come in no fixed order from one game to the
        // next (they are kept by direction in a HashMap), and the way the plane faces decides which side is the front
        // and which edge is which, so a look would otherwise be mirrored in one game and not in the next (0.28.0)
        Vector3f plane = null;
        float turn = widest >= 0 ? front(faces[widest].normal) : 1.0F;
        if (widest >= 0 && flatCells >= 1.5F * boxCells) {
            Matrix4f hand = new Matrix4f(toHand).mul(c.poses.get(widest));
            float[] fn = faces[widest].normal;
            plane = hand.transformDirection(new Vector3f(fn[0] * turn, fn[1] * turn, fn[2] * turn)).normalize();
        }
        // a flat item's narrow faces are its edges (its sides); a model of boxes has none, its narrow faces being boxes'
        // faces as its others are. The weapon's line is read from the cells on the texels of all its faces but its edges,
        // turned to the eye or not, so it is the same seen from either side, and there when only an edge is turned to it
        boolean[] edge = new boolean[faceCount], box = new boolean[faceCount];
        int shown = 0, n = 0;
        for (int i = 0; i < faceCount; i++) {
            Face f = faces[i];
            if (f.layout.count == 0) continue;
            edge[i] = f.narrow && plane != null;
            box[i] = f.box || f.narrow && plane == null;
            if (facing[i]) {
                shown += f.layout.count;
                n += f.layout.count;
            } else if (!edge[i]) {
                n += f.layout.inside;
            }
        }
        if (shown == 0) return null;
        float[] corners = new float[n * 12], mid = new float[n * 3], drawn = new float[n * 3], sizes = new float[n], drawnSizes = new float[n];
        float[] cellSide = new float[n], out = new float[n], in = new float[n], gain = new float[n];
        int[] keys = new int[n];
        boolean[] piece = new boolean[n], show = new boolean[n];
        float[] grown = new float[12], cell = new float[12];
        Matrix4f hand = new Matrix4f();
        int k = 0;
        for (int i = 0; i < faceCount; i++) {
            Face f = faces[i];
            if (f.layout.count == 0 || !facing[i] && edge[i]) continue;
            Matrix4f m = c.poses.get(i);
            toHand.mul(m, hand);
            float s = 0;
            if (plane != null) {
                hand.transformDirection(b.set(f.normal[0], f.normal[1], f.normal[2]));
                float d = b.normalize().dot(plane);
                s = d > 0.5F ? 1.0F : d < -0.5F ? -1.0F : 0.0F;
            } else {
                s = 1.0F;
            }
            if (edge[i]) {
                // an edge's layer keeps close to it, and reaches across the item's thickness (its side more nearly square
                // to the item's plane) to meet the front's and back's
                float[] fc = f.corners;
                float da = Math.abs(hand.transformDirection(a.set(fc[3] - fc[0], fc[4] - fc[1], fc[5] - fc[2])).normalize().dot(plane));
                float db = Math.abs(hand.transformDirection(b.set(fc[9] - fc[0], fc[10] - fc[1], fc[11] - fc[2])).normalize().dot(plane));
                float close = EDGE_PUSH * f.texel, across = PUSH * f.texel;
                AuraShell.inflate(fc, f.normal, close, da >= db ? across : close, da >= db ? close : across, grown);
            } else {
                AuraShell.inflate(f.corners, f.normal, PUSH * f.texel, box[i] ? PUSH * f.texel : 0.0F, grown);
            }
            AuraShell.Layout l = f.layout;
            TextureAtlasSprite sprite = c.quads.get(i).getSprite();
            int salt = sprite == null ? 0 : sprite.contents().name().hashCode();
            // a face turned away gives only its texels' cells, for the weapon's line
            int cells = facing[i] ? l.count : l.inside;
            for (int j = 0; j < cells; j++, k++) {
                float a0 = l.ab[j * 4], b0 = l.ab[j * 4 + 1], a1 = l.ab[j * 4 + 2], b1 = l.ab[j * 4 + 3];
                AuraShell.at(grown, 0, a0, b0, cell, 0);
                AuraShell.at(grown, 0, a1, b0, cell, 3);
                AuraShell.at(grown, 0, a1, b1, cell, 6);
                AuraShell.at(grown, 0, a0, b1, cell, 9);
                for (int q = 0; q < 4; q++) {
                    m.transformPosition(cell[q * 3], cell[q * 3 + 1], cell[q * 3 + 2], a);
                    corners[k * 12 + q * 3] = a.x;
                    corners[k * 12 + q * 3 + 1] = a.y;
                    corners[k * 12 + q * 3 + 2] = a.z;
                }
                float mx = (cell[0] + cell[6]) * 0.5F, my = (cell[1] + cell[7]) * 0.5F, mz = (cell[2] + cell[8]) * 0.5F;
                hand.transformPosition(mx, my, mz, a);
                mid[k * 3] = a.x;
                mid[k * 3 + 1] = a.y;
                mid[k * 3 + 2] = a.z;
                m.transformPosition(mx, my, mz, a);
                drawn[k * 3] = a.x;
                drawn[k * 3 + 1] = a.y;
                drawn[k * 3 + 2] = a.z;
                hand.transformPosition(cell[0], cell[1], cell[2], a);
                hand.transformPosition(cell[3], cell[4], cell[5], b);
                float s1 = a.distance(b);
                hand.transformPosition(cell[9], cell[10], cell[11], b);
                sizes[k] = Math.min(s1, a.distance(b));
                drawnSizes[k] = Math.min(dist(corners, k * 12, k * 12 + 3), dist(corners, k * 12, k * 12 + 9));
                piece[k] = j < l.inside && !edge[i];
                show[k] = facing[i];
                cellSide[k] = s;
                gain[k] = edge[i] ? AuraLook.smooth(EDGE_SIDE_ON, EDGE_FACE_ON, toward[i]) : 1.0F;
                out[k] = l.out[j];
                in[k] = l.in[j];
                keys[k] = l.texels[j] * 31 + salt;
            }
        }
        float texel = AuraShell.median(sizes, n), px = AuraShell.median(drawnSizes, n);
        if (texel <= 0 || px <= 0) return null;
        AuraShell.Frame fr = AuraShell.frame(mid, n, piece, texel, plane == null ? null : new float[]{plane.x, plane.y, plane.z});
        if (fr.length() <= 0) return null;
        AuraLook.Weapon w = new AuraLook.Weapon(fr.length(), fr.half(), fr.grip(), c.bow);
        // up in the world and level with it, in the weapon's own plane where it has one, as the layer is drawn
        float cx = 0, cy = 0, cz = 0, m = 0;
        for (int i = 0; i < n; i++) {
            if (!piece[i]) continue;
            cx += drawn[i * 3];
            cy += drawn[i * 3 + 1];
            cz += drawn[i * 3 + 2];
            m++;
        }
        if (m > 0) {
            cx /= m;
            cy /= m;
            cz /= m;
        }
        Vector3f up = new Vector3f(c.up), level;
        Vector3f normalDrawn = null;
        if (plane != null && widest >= 0) {
            float[] fn = faces[widest].normal;
            normalDrawn = c.poses.get(widest).transformDirection(new Vector3f(fn[0] * turn, fn[1] * turn, fn[2] * turn)).normalize();
            Vector3f inPlane = new Vector3f(up).sub(new Vector3f(normalDrawn).mul(up.dot(normalDrawn)));
            if (inPlane.length() > 0.25F) up = inPlane.normalize();
            level = new Vector3f(up).cross(normalDrawn).normalize();
        } else {
            level = new Matrix4f(c.view).invert().transformDirection(new Vector3f(1, 0, 0));
            level.sub(new Vector3f(up).mul(level.dot(up)));
            if (level.length() < 1.0E-4F) level.set(1, 0, 0);
            level.normalize();
        }
        int rgb = AuraLook.weaponColour(c.element);
        float cr = ((rgb >> 16) & 255) / 255.0F, cg = ((rgb >> 8) & 255) / 255.0F, cb = (rgb & 255) / 255.0F;
        AuraDraw.Lit lit = new AuraDraw.Lit(c.proj, c.view);
        AuraLook.Cell cl = new AuraLook.Cell();
        float[] white = new float[1], sweepWhite = new float[1];
        for (int i = 0; i < n; i++) {
            if (!show[i]) continue;
            cl.along = fr.along()[i];
            cl.a = cl.along * fr.length();
            cl.across = fr.across()[i];
            cl.side = cellSide[i];
            float dx = drawn[i * 3] - cx, dy = drawn[i * 3 + 1] - cy, dz = drawn[i * 3 + 2] - cz;
            cl.up = (dx * up.x + dy * up.y + dz * up.z) / px;
            cl.level = (dx * level.x + dy * level.y + dz * level.z) / px;
            cl.out = out[i];
            cl.in = in[i];
            cl.key = keys[i];
            // the look (shown behind the ready sweep's band as it runs), and the sweep's own light on top
            float look = (c.rest ? AuraLook.rest(cl, w, c.t, c.gather, c.gatherAge, white) : AuraLook.weapon(c.active, cl, w, c.t, c.seed, white))
                    * AuraLook.revealed(cl, w, c.age) * c.strength;
            float sweep = AuraLook.sweep(cl, w, c.age, sweepWhite);
            float lum = (look + sweep) * AuraLook.weaponFade(cl.out, rim) * gain[i];
            if (lum < 0.004F) continue;
            float wh = Math.min(1.0F, (look * white[0] + sweep * sweepWhite[0]) / Math.max(1.0E-4F, look + sweep) + c.white);
            lit.square(corners, i * 12, cr + (1.0F - cr) * wh, cg + (1.0F - cg) * wh, cb + (1.0F - cb) * wh, Math.min(1.0F, lum));
        }
        return lit;
    }

    /**
     * Whether a face (its normal in the model's space) is turned to the model's front, 1, or its back, -1: +z first (an
     * item's front, as the game makes a flat item's model), then +y, then +x.
     */
    static float front(float[] n) {
        float m = Math.abs(n[2]) > 1.0E-3F ? n[2] : Math.abs(n[1]) > 1.0E-3F ? n[1] : n[0];
        return m < 0 ? -1.0F : 1.0F;
    }

    private static Vector3f mid(float[] c, Vector3f out) {
        return out.set((c[0] + c[6]) * 0.5F, (c[1] + c[7]) * 0.5F, (c[2] + c[8]) * 0.5F);
    }

    static float dist(float[] v, int i, int j) {
        float dx = v[i] - v[j], dy = v[i + 1] - v[j + 1], dz = v[i + 2] - v[j + 2];
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
