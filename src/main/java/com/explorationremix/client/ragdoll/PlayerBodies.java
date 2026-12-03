package com.explorationremix.client.ragdoll;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.entity.body.BodyNet;
import com.explorationremix.entity.body.BodyPose;
import com.explorationremix.entity.body.PlayerBody;
import com.explorationremix.registry.EREntities;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.authlib.properties.Property;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.SkeletonRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Dead players' bodies in this game (2026-12-03, Taran: "Give players ... ragdoll physics when they die. The player's
 * body should stay until it's looted and after 20 minutes it should become a skeleton. That is, in how it looks, not
 * spawn the mob.").
 * <p>
 * A player who dies falls as a ragdoll as a mob does ({@link Ragdolls}), drawn by their own renderer while they are
 * still in the world. Their body ({@link PlayerBody}, made by the server as they die) then takes that fall over: from
 * then on it is drawn through a stand-in of the player ({@link BodyPuppet}) in their skin, with the armour and things it
 * still holds, posed by the same ragdoll, which lies as long as the body does (walking into it or swinging at it still
 * moves it). Once it has come to rest, the game that watched it fall (the dead player's own, or anyone's that moved it)
 * tells the server how it lies, so it lies that way for everyone who comes by later and after the world is loaded again.
 * After twenty minutes it is drawn as vanilla's skeleton in the same pose, its bones showing through a puff of bone
 * dust; emptied, it goes in a puff.
 * <p>
 * A player who dies where their server leaves no body (bodies off, or nothing to keep and empty bodies off) lies a few
 * seconds as a mob does and goes in a puff, in a body made in this game alone.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class PlayerBodies {
    private PlayerBodies() {}

    /** Ticks a new body waits for its player's own fall to be handed to it before it falls by itself. */
    static final int WAIT = Ragdolls.BUILD_WAIT + 4;
    /** Ticks a body that is not this player's lies still before this game says how it lies (its owner's game says first). */
    static final int OTHERS_WAIT = 20;
    /** How near a body this player must be for its moving to be theirs to tell (blocks round its pieces). */
    static final double TOUCH = 1.0;
    /** Ragdolls a body may be built from before it is drawn lying as vanilla draws the dead. */
    static final int TRIES = 3;
    /** Bone dust is seen from this far (blocks). */
    static final double DUST_FAR = 48.0;

    static boolean ragdolls() {
        try {
            return ERClientConfig.INSTANCE.playerRagdolls.get() && ERClientConfig.INSTANCE.ragdolls.get();
        } catch (IllegalStateException ex) {
            return true;
        }
    }

    /** How a body is drawn in this game. */
    static final class View {
        final PlayerBody body;
        /** Made in this game for a player whose server left no body: it lies a while and goes. */
        final boolean orphan;
        final long born;
        @Nullable BodyPuppet puppet;
        @Nullable Skeleton bones;
        /** Its ragdoll (null while one is waited for or before it is built again). */
        @Nullable Ragdolls.Corpse corpse;
        int age, tries, hurt, stillFor;
        /** Drawn at least once (a change to bones is seen happening). */
        boolean shown;
        boolean wasBones;
        /** Its ragdoll has moved since this game last said how it lies; and whether this player moved it. */
        boolean moved, touched;
        /** No ragdoll could be made for it (it lies in a wall): drawn lying as vanilla draws the dead. */
        boolean fallback;

        View(PlayerBody body, boolean orphan) {
            this.body = body;
            this.orphan = orphan;
            this.born = Ragdolls.ticks();
        }

        /** What it is drawn as now: its player, or a skeleton once it is bones. */
        @Nullable
        LivingEntity drawn() {
            return body.bones() && bones != null ? bones : puppet;
        }

        boolean lying() {
            return corpse != null && corpse.rig != null && !corpse.gone && !corpse.failed;
        }
    }

    /** A dead player's skin as their body keeps it: its texture once loaded, and whether it is slim. */
    static final class Skin {
        @Nullable volatile ResourceLocation texture;
        volatile boolean slim;
    }

    private static final Int2ObjectMap<View> VIEWS = new Int2ObjectOpenHashMap<>();
    /** Dying players whose fall has been handed to their body (they are no longer drawn themselves). */
    private static final Set<Player> HANDED = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<UUID, Skin> SKINS = new HashMap<>();
    /** Bodies made in this game: ids far below any the server gives (and below the heaving ground's). */
    private static int orphanIds = -1_400_000_000;
    /**
     * Bodies this game keeps although the server let them go while this player was dead (see {@link #keepWhileDead}),
     * and the ticks this player has lived again since.
     */
    private static final List<PlayerBody> KEPT = new ArrayList<>();
    private static int aliveAgain;
    /** Ticks a respawned player's server has to send a kept body again before this game lets the kept one go. */
    static final int SENT_AGAIN = 60;

    /** What PlayerBody calls on in this game. */
    public static final PlayerBody.ClientSide HOOKS = new PlayerBody.ClientSide() {
        @Override
        public void added(PlayerBody b) {
            view(b);
        }

        @Override
        public void removed(PlayerBody b) {
            View v = VIEWS.get(b.getId());
            if (v == null || v.body != b) return;
            VIEWS.remove(b.getId());
            release(v, false);
        }

        @Override
        public void crumbled(PlayerBody b) {
            View v = VIEWS.get(b.getId());
            if (v == null || v.body != b) return;
            VIEWS.remove(b.getId());
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null && b.bones()) dust(v, level, 0.6);
            release(v, true);
        }
    };

    private static View view(PlayerBody b) {
        View v = VIEWS.get(b.getId());
        if (v == null || v.body != b) VIEWS.put(b.getId(), v = new View(b, false));
        return v;
    }

    private static void release(View v, boolean puff) {
        if (v.corpse != null) Ragdolls.letGo(v.corpse, puff);
        else if (puff && v.shown) {
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null) for (int i = 0; i < 20; i++) {
                RandomSource r = Ragdolls.random();
                level.addParticle(ParticleTypes.POOF, v.body.getX() + r.nextGaussian() * 0.4, v.body.getY() + r.nextDouble() * 0.4,
                        v.body.getZ() + r.nextGaussian() * 0.4, r.nextGaussian() * 0.02, r.nextGaussian() * 0.02, r.nextGaussian() * 0.02);
            }
        }
        v.corpse = null;
    }

    /** Whether {@code e} is a body's stand-in (drawn only as the body; never moved as a living player is). */
    public static boolean isPuppet(Entity e) {
        return e instanceof BodyPuppet;
    }

    /**
     * Whether body {@code id} stays in this game although the server lets it go now. A second after a player dies the
     * server stops showing them anything (vanilla takes the dead player out of the world, and every entity round them
     * out of their game with it), but the death view is on their body: so while this player is dead the bodies stay as
     * they lie. Once they live again, whatever the server doesn't send them again goes ({@link #SENT_AGAIN}).
     */
    public static boolean keepWhileDead(int id) {
        if (VIEWS.isEmpty()) return false;
        LocalPlayer me = Minecraft.getInstance().player;
        if (me == null || me.isAlive()) return false;
        View v = VIEWS.get(id);
        if (v == null || v.orphan || v.body.isRemoved()) return false;
        if (!KEPT.contains(v.body)) KEPT.add(v.body);
        aliveAgain = 0;
        return true;
    }

    /** Lets go of the kept bodies the server hasn't sent again since this player came back to life. */
    private static void keptTick(Minecraft mc, ClientLevel level) {
        if (KEPT.isEmpty()) return;
        LocalPlayer me = mc.player;
        if (me == null) {
            KEPT.clear();
            return;
        }
        if (!me.isAlive()) {
            aliveAgain = 0;
            return;
        }
        if (++aliveAgain < SENT_AGAIN) return;
        List<PlayerBody> stale = new ArrayList<>(KEPT);
        KEPT.clear();
        // one sent again is a new entity under the same id (the kept one went when it came)
        for (PlayerBody b : stale)
            if (!b.isRemoved() && b.level() == level && level.getEntity(b.getId()) == b) level.removeEntity(b.getId(), Entity.RemovalReason.DISCARDED);
    }

    /** Whether a dying player is no longer drawn: their fall lies as their body now. */
    public static boolean hides(Entity e) {
        return !HANDED.isEmpty() && e instanceof Player p && !(p instanceof BodyPuppet) && !p.isAlive() && HANDED.contains(p);
    }

    // ------------------------------------------------------------------------------------------------ a fall handed on

    /** A dying player leaves this game's world: their fall goes to their body, or lies a while in one made here. */
    static void leaving(Ragdolls.Corpse k) {
        if (!(k.entity instanceof Player p) || k.rig == null || k.gone || k.failed) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        for (View v : VIEWS.values()) {
            if (v.orphan || !p.getUUID().equals(v.body.owner()) || !v.body.fresh()) continue;
            // its body: it takes this fall, unless it already fell by itself (then this one just goes)
            if (v.corpse == null && !v.fallback) adopt(v, k, level);
            else Ragdolls.letGo(k, false);
            return;
        }
        // no body for it (the server keeps none): one made here, lying as a mob's would until its puff
        PlayerBody b = new PlayerBody(EREntities.PLAYER_BODY.get(), level);
        RagSim.Body root = k.rig.sim.root;
        b.moveTo(k.ox + root.x.x, k.oy + root.x.y - 0.25, k.oz + root.x.z, p.yBodyRot, 0.0F);
        b.dressAs(p, true);
        b.setId(orphanIds--);
        View v = new View(b, true);
        VIEWS.put(b.getId(), v);
        level.putNonPlayerEntity(b.getId(), b);
        adopt(v, k, level);
    }

    /** {@code k}, a player's fall, lies as their body {@code v} from now on. */
    private static void adopt(View v, Ragdolls.Corpse k, ClientLevel level) {
        puppets(v, level);
        if (k.entity instanceof Player p) {
            HANDED.add(p);
            v.hurt = p.hurtTime;
        }
        LivingEntity as = v.drawn();
        if (as == null) return;
        Ragdolls.keep(k, as, v.body.getId());
        v.corpse = k;
        v.moved = true;
    }

    /** A body's ragdoll has just been built from its stand-in: laid as its body lies, or let fall where it is. */
    static void built(Ragdolls.Corpse k) {
        View v = VIEWS.get(k.id);
        if (v == null || v.corpse != k || k.rig == null) return;
        v.tries++;
        BodyPose pose = v.body.pose();
        if (pose != null) {
            restore(k, v.body.poseFrom(), pose);
        } else {
            // a fall this game missed (its owner's game said nothing yet): it falls now, from where it stands
            k.rig.slump(Ragdolls.random());
            k.knockDone = true;
            v.moved = true;
        }
    }

    /** Lays a ragdoll as a body lies ({@code pose} from {@code from}), at rest. */
    static void restore(Ragdolls.Corpse k, Vec3 from, BodyPose pose) {
        RagRig r = k.rig;
        for (int i = 0; i < BodyPose.PIECES.length; i++) {
            int b = r.names.indexOf(BodyPose.PIECES[i]);
            if (b < 0) continue;
            RagSim.Body body = r.bodies.get(b);
            int o = i * BodyPose.PER;
            float[] p = pose.v;
            body.x.set(from.x + p[o] - k.ox, from.y + p[o + 1] - k.oy, from.z + p[o + 2] - k.oz);
            body.q.set(p[o + 3], p[o + 4], p[o + 5], p[o + 6]).normalize();
        }
        r.sim.sleepNow(k.world);
        k.knockDone = true;
        k.thudded = true;
    }

    // ------------------------------------------------------------------------------------------------ ticks

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        keptTick(mc, level);
        if (mc.isPaused() || VIEWS.isEmpty()) return;
        List<View> gone = null, done = null;
        for (View v : VIEWS.values()) {
            if (v.body.isRemoved() || v.body.level() != level) {
                if (gone == null) gone = new ArrayList<>();
                gone.add(v);
                continue;
            }
            if (tick(v, level, mc)) {
                if (done == null) done = new ArrayList<>();
                done.add(v);
            }
        }
        if (gone != null) for (View v : gone) {
            if (VIEWS.get(v.body.getId()) == v) VIEWS.remove(v.body.getId());
            release(v, false);
        }
        // bodies made here whose time is up
        if (done != null) for (View v : done) {
            if (VIEWS.get(v.body.getId()) == v) VIEWS.remove(v.body.getId());
            release(v, true);
            level.removeEntity(v.body.getId(), Entity.RemovalReason.DISCARDED);
        }
    }

    /** One tick of a body in this game; true if it was made here and its time is up. */
    private static boolean tick(View v, ClientLevel level, Minecraft mc) {
        v.age++;
        if (v.hurt > 0) v.hurt--;
        puppets(v, level);
        Ragdolls.Corpse k = v.corpse;
        if (k != null && (k.failed || k.gone)) {
            // it could not be laid (in a wall), or fell out of the world: laid again, a few times at most
            if (k.failed) v.tries++;
            Ragdolls.letGo(k, false);
            v.corpse = k = null;
            if (v.tries >= TRIES) v.fallback = true;
        }
        if (k == null && !v.fallback) k = start(v, level);
        if (v.orphan) {
            int lie = Ragdolls.lieTicks();
            if (k == null) return v.age > WAIT * 2;
            return (k.still >= lie && k.age >= Ragdolls.MIN_TICKS) || k.age >= Ragdolls.MAX_TICKS + lie;
        }
        // bones: the same ragdoll, drawn as a skeleton
        boolean bones = v.body.bones();
        if (k != null) {
            LivingEntity as = v.drawn();
            if (as != null && k.entity != as) Ragdolls.keep(k, as, v.body.getId());
        }
        if (bones && !v.wasBones && v.shown) dust(v, level, 1.0);
        v.wasBones = bones;
        if (k != null && k.rig != null && !k.gone) {
            AABB box = Ragdolls.box(k).inflate(0.05);
            v.body.clientBox = box;
            v.body.setBoundingBox(box);
            tell(v, k, mc.player);
        }
        return false;
    }

    /** A ragdoll for a body that has none: its player's own fall (while it is new), or one built when it is next drawn. */
    @Nullable
    private static Ragdolls.Corpse start(View v, ClientLevel level) {
        LivingEntity as = v.drawn();
        if (as == null) return null;
        UUID owner = v.body.owner();
        if (v.body.fresh() && owner != null && v.tries == 0) {
            Ragdolls.Corpse fall = Ragdolls.playerCorpse(owner);
            if (fall != null && fall.rig != null && !fall.gone && !fall.failed) {
                adopt(v, fall, level);
                return v.corpse;
            }
            Player p = level.getPlayerByUUID(owner);
            if (v.age <= WAIT) {
                // its player is here, dying: their fall is waited for (it is built when they are next drawn)
                if ((fall != null && !fall.failed && !fall.gone) || (p != null && !p.isAlive())) return null;
                if (v.age <= 2) return null;
            }
            // it falls by itself: its player (if still here, dying) is no longer drawn, their own fall let go
            if (p != null && !p.isAlive()) HANDED.add(p);
            if (fall != null) Ragdolls.letGo(fall, false);
        }
        v.corpse = Ragdolls.keepNew(as, v.body.getId());
        return v.corpse;
    }

    /** The stand-ins a body is drawn through: its player, and a skeleton once it is bones; both wearing what it shows. */
    private static void puppets(View v, ClientLevel level) {
        if (v.puppet == null || v.puppet.level() != level) v.puppet = new BodyPuppet(level, v.body);
        v.puppet.dress();
        if (v.body.bones()) {
            if (v.bones == null || v.bones.level() != level) {
                Skeleton s = EntityType.SKELETON.create(level);
                if (s == null) return;
                s.setId(v.body.getId());
                s.setNoAi(true);
                s.setSilent(true);
                v.bones = s;
            }
            Skeleton s = v.bones;
            s.setLeftHanded((v.body.look() & PlayerBody.LEFT) != 0);
            wear(s, EquipmentSlot.HEAD, v.body.gear(PlayerBody.G_HEAD));
            wear(s, EquipmentSlot.CHEST, v.body.gear(PlayerBody.G_CHEST));
            wear(s, EquipmentSlot.LEGS, v.body.gear(PlayerBody.G_LEGS));
            wear(s, EquipmentSlot.FEET, v.body.gear(PlayerBody.G_FEET));
            wear(s, EquipmentSlot.MAINHAND, v.body.gear(PlayerBody.G_MAIN));
            wear(s, EquipmentSlot.OFFHAND, v.body.gear(PlayerBody.G_OFF));
            s.setArrowCount(v.body.arrows());
        }
    }

    private static void wear(Skeleton s, EquipmentSlot slot, net.minecraft.world.item.ItemStack stack) {
        if (s.getItemBySlot(slot) != stack) s.setItemSlot(slot, stack);
    }

    /**
     * Once a ragdoll has come to rest after moving, this game says how it lies: its owner's game always, anyone's that
     * moved it (walked into it, struck it), and anyone's when no game has said yet (its owner's left, or never saw it).
     */
    private static void tell(View v, Ragdolls.Corpse k, @Nullable LocalPlayer me) {
        RagSim sim = k.rig.sim;
        boolean mine = me != null && me.getUUID().equals(v.body.owner());
        if (!sim.asleep) {
            v.stillFor = 0;
            if (mine || v.body.pose() == null) v.moved = true;
            if (me != null && me.isAlive() && Ragdolls.box(k).inflate(TOUCH).intersects(me.getBoundingBox())) {
                v.moved = true;
                v.touched = true;
            }
            return;
        }
        if (!v.moved) return;
        int wait = mine || v.touched ? 2 : OTHERS_WAIT;
        if (++v.stillFor < wait) return;
        if (mine || v.touched || v.body.pose() == null) report(v, k);
        v.moved = false;
        v.touched = false;
    }

    private static void report(View v, Ragdolls.Corpse k) {
        int n = BodyPose.PIECES.length;
        double[] at = new double[n * 3];
        float[] q = new float[n * 4];
        for (int i = 0; i < n; i++) {
            int b = k.rig.names.indexOf(BodyPose.PIECES[i]);
            if (b < 0) return;
            RagSim.Body body = k.rig.bodies.get(b);
            at[i * 3] = body.x.x + k.ox;
            at[i * 3 + 1] = body.x.y + k.oy;
            at[i * 3 + 2] = body.x.z + k.oz;
            q[i * 4] = (float) body.q.x;
            q[i * 4 + 1] = (float) body.q.y;
            q[i * 4 + 2] = (float) body.q.z;
            q[i * 4 + 3] = (float) body.q.w;
        }
        try {
            BodyNet.CHANNEL.sendToServer(new BodyNet.Rest(v.body.getId(), at, q));
        } catch (RuntimeException ex) {
            // a server without the channel (it never is: the mod is on both sides) or no connection: it is not told
        }
    }

    /** Bone dust over a body as it turns to bones, or as its bones crumble ({@code much} of it). */
    private static void dust(View v, ClientLevel level, double much) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        if (cam.distanceToSqr(v.body.position()) > DUST_FAR * DUST_FAR) return;
        RandomSource r = Ragdolls.random();
        BlockParticleOption bone = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState());
        Ragdolls.Corpse k = v.corpse;
        List<Vec3> at = new ArrayList<>();
        if (k != null && k.rig != null) {
            for (RagSim.Body b : k.rig.bodies) at.add(new Vec3(b.x.x + k.ox, b.x.y + k.oy, b.x.z + k.oz));
        } else {
            at.add(v.body.position().add(0, 0.2, 0));
        }
        for (Vec3 p : at) {
            int n = (int) Math.round(7 * much);
            for (int i = 0; i < n; i++) {
                double x = p.x + r.nextGaussian() * 0.18, y = p.y + r.nextGaussian() * 0.12, z = p.z + r.nextGaussian() * 0.18;
                level.addParticle(bone, x, y, z, r.nextGaussian() * 0.03, 0.04 + r.nextDouble() * 0.05, r.nextGaussian() * 0.03);
                if (r.nextInt(3) == 0) level.addParticle(ParticleTypes.WHITE_ASH, x, y + 0.1, z, 0.0, 0.01, 0.0);
            }
            if (r.nextInt(2) == 0) level.addParticle(ParticleTypes.POOF, p.x, p.y + 0.1, p.z, r.nextGaussian() * 0.01, 0.02, r.nextGaussian() * 0.01);
        }
        Vec3 c = at.get(0);
        level.playLocalSound(c.x, c.y, c.z, SoundEvents.BONE_BLOCK_BREAK, SoundSource.NEUTRAL, (float) (0.5 * much) + 0.2F, 0.75F + r.nextFloat() * 0.1F, false);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) clear();
    }

    private static void clear() {
        VIEWS.clear();
        HANDED.clear();
        KEPT.clear();
    }

    /** A stand-in is never named over the body (it would hang where the player stood). */
    @SubscribeEvent
    public static void nameTag(RenderNameTagEvent e) {
        if (e.getEntity() instanceof BodyPuppet || (e.getEntity() instanceof Skeleton s && VIEWS.get(s.getId()) != null && VIEWS.get(s.getId()).bones == s))
            e.setResult(Event.Result.DENY);
    }

    // ------------------------------------------------------------------------------------------------ drawing

    /** Draws a body ({@code ps} at its place), through its stand-in posed by its ragdoll. */
    static void draw(PlayerBody b, float pt, PoseStack ps, MultiBufferSource buffers, int light, EntityRenderDispatcher d, SkeletonRenderer boneRenderer) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        // the first moments of the death view, the camera still at their eyes: not their own body in their face
        if (DeathView.near() && mc.player != null && mc.player.getUUID().equals(b.owner())) return;
        View v = view(b);
        puppets(v, level);
        LivingEntity who = v.drawn();
        if (who == null) return;
        // nothing to draw until its ragdoll is there (it is built at its first draw, so a body waiting for one is drawn)
        boolean waiting = v.corpse != null && v.corpse.rig == null && !v.corpse.failed && !v.corpse.gone;
        if (!v.lying() && !waiting && !v.fallback) return;
        double x = Mth.lerp(pt, b.xOld, b.getX()), y = Mth.lerp(pt, b.yOld, b.getY()), z = Mth.lerp(pt, b.zOld, b.getZ());
        place(who, x, y, z, b.getYRot());
        who.hurtTime = v.hurt;
        who.hurtDuration = 10;
        v.shown = true;
        ps.pushPose();
        if (v.fallback) {
            // no ragdoll: on its side, as vanilla draws the dead
            float turn = 180.0F - b.getYRot();
            ps.mulPose(Axis.YP.rotationDegrees(turn));
            ps.mulPose(Axis.ZP.rotationDegrees(90.0F));
            ps.mulPose(Axis.YP.rotationDegrees(-turn));
        }
        try {
            if (who instanceof Skeleton s) boneRenderer.render(s, b.getYRot(), pt, ps, buffers, light);
            else {
                EntityRenderer<? super LivingEntity> r = d.getRenderer(who);
                r.render(who, b.getYRot(), pt, ps, buffers, light);
            }
        } finally {
            ps.popPose();
        }
    }

    private static void place(LivingEntity e, double x, double y, double z, float yaw) {
        e.setPos(x, y, z);
        e.xo = e.xOld = x;
        e.yo = e.yOld = y;
        e.zo = e.zOld = z;
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.setXRot(0.0F);
        e.xRotO = 0.0F;
        e.yBodyRot = e.yBodyRotO = yaw;
        e.yHeadRot = e.yHeadRotO = yaw;
        e.deathTime = 0;
    }

    /** Where to look up a body's light: its pieces' middles, or null for its own place. */
    @Nullable
    public static List<BlockPos> lightProbes(Entity e, float pt) {
        if (!(e instanceof PlayerBody b) || VIEWS.isEmpty()) return null;
        View v = VIEWS.get(b.getId());
        if (v == null || v.body != b || !v.lying()) return null;
        return Ragdolls.probes(v.corpse, pt);
    }

    /** Whether a body is in view: its ragdoll's box, or its own. */
    static boolean inView(PlayerBody b, net.minecraft.client.renderer.culling.Frustum f) {
        View v = VIEWS.get(b.getId());
        AABB box = v != null && v.body == b && v.lying() ? Ragdolls.box(v.corpse) : b.getBoundingBoxForCulling();
        return f.isVisible(box.inflate(0.5));
    }

    // ------------------------------------------------------------------------------------------------ for the death view

    /** Where this game's own player's body (the newest) is drawn now, its middle; or where their fall is, or null. */
    @Nullable
    static Vec3 own(UUID me, float pt) {
        View best = null;
        for (View v : VIEWS.values()) if (me.equals(v.body.owner()) && (best == null || v.born > best.born)) best = v;
        Ragdolls.Corpse k = best != null && best.lying() ? best.corpse : Ragdolls.playerCorpse(me);
        if (k != null && k.rig != null && !k.gone && !k.failed) {
            int root = k.rig.bodies.indexOf(k.rig.sim.root);
            Vector3d p = k.rig.at(Math.max(0, root), pt, new Vector3d());
            return new Vec3(p.x + k.ox, p.y + k.oy, p.z + k.oz);
        }
        return best != null ? best.body.position().add(0.0, 0.3, 0.0) : null;
    }

    // ------------------------------------------------------------------------------------------------ skins

    /** The skin a body keeps for its owner, asked for the first time it is needed (null if it keeps none). */
    @Nullable
    static Skin skin(PlayerBody b) {
        UUID id = b.owner();
        String value = b.skinValue();
        if (id == null || value.isEmpty()) return null;
        Skin s = SKINS.get(id);
        if (s != null) return s;
        Skin made = new Skin();
        SKINS.put(id, made);
        GameProfile gp = new GameProfile(id, b.ownerName().isEmpty() ? "body" : b.ownerName());
        String sig = b.skinSignature();
        gp.getProperties().put("textures", new Property("textures", value, sig.isEmpty() ? null : sig));
        try {
            Minecraft.getInstance().getSkinManager().registerSkins(gp, (type, loc, tex) -> {
                if (type != MinecraftProfileTexture.Type.SKIN) return;
                made.slim = "slim".equals(tex.getMetadata("model"));
                made.texture = loc;
            }, false);
        } catch (RuntimeException ex) {
            ExplorationRemix.LOGGER.warn("A body's skin could not be read: {}", ex.toString());
        }
        return made;
    }

    /** For the tests: the bodies this game draws now. */
    static int count() { return VIEWS.size(); }
}
