package com.explorationremix.client.ragdoll;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.combat.swing.SlamRules;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.creature.body.Limp;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ragdoll deaths for every mob (0.32.x, Taran's "Can you add ragdoll physics for when you kill a monster?", and then
 * "every mob": animals, villagers, golems and fish too): this game only, nothing sent.
 * <p>
 * When a mob dies its model is taken apart at its joints ({@link RagRig}) in the pose it was last drawn in, thrown by the
 * blow that killed it (the knockback vanilla gives it, harder for a crit, a slam or a blast, a blow to the head tipping
 * it over backwards, a four-legged one rolled onto its side), and left to fall, tumble and settle on the blocks under it
 * ({@link RagSim}); its own renderer keeps drawing it, so its armour, held weapon, saddle, wool, glowing eyes and the rest
 * stay on it. It flashes red with the killing blow, then shows its own colours; it lands with one quiet thud from the
 * block it fell on (a skeleton's with a clack, and its bones come apart, as a snow golem's snow does); a spider rolls
 * onto its back and curls its legs, a frog or a bee ends on its back, and a dead fish floats up belly first. After it has
 * lain still a few seconds vanilla's puff takes it where it lies. Walking into a body, swinging at it, an arrow or an
 * explosion moves it.
 * <p>
 * The game removes a dead mob a second after it dies; this keeps it (in this game only) until its puff.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class Ragdolls {
    private Ragdolls() {}

    /** No more than this many bodies at once (the oldest puffs away early). */
    static final int MAX_BODIES = 24;
    /** A body is never gone sooner than this (ticks), nor kept longer than this past its lying time. */
    static final int MIN_TICKS = 40, MAX_TICKS = 300;
    /** Ticks a dead mob waits for its first draw to be taken apart before it is left to vanilla. */
    static final int BUILD_WAIT = 8;
    /** Bodies farther than this from the camera puff away. */
    static final double FAR = 64.0;

    static final class Corpse {
        /** The mob it is (a player's body lies as a puppet of them once they are gone: {@link PlayerBodies}). */
        LivingEntity entity;
        /** What it is kept by: its mob's id, or its player's body's. */
        int id;
        final long born;
        /** A player's body ({@link PlayerBodies}): it lies as long as its body does, never puffed away with time or distance. */
        boolean kept;
        @Nullable RagRig rig;
        RagWorld world;
        boolean failed;
        /** Where its body's coordinates start (where it was drawn when it died). */
        double ox, oy, oz;
        int age, still;
        /** The knockback the game gave it (blocks a second), once it is here, and whether it has been given to the body. */
        final Vector3d knock = new Vector3d();
        boolean knockSeen, knockDone;
        boolean crit, blast, onFire;
        /** The ground heaves under it (an axe's slam): how fast it is tossed up, and out, in how many ticks. */
        double toss;
        final Vector3d tossOut = new Vector3d();
        int tossIn;
        /** The game has removed it; this keeps it until its puff. */
        boolean serverGone;
        /** Its puff has taken it: no longer drawn, waiting for the game's removal. */
        boolean gone;
        boolean thudded;
        /** Where the killing blow struck (the world) and which way it went. */
        final Vector3d hitAt = new Vector3d(), hitDir = new Vector3d();
        boolean hitKnown, hitAtKnown;
        /** Arrows and the like that have already struck it. */
        final IntSet struckBy = new IntOpenHashSet();
        /** One of this mod's own creatures (its body is made from its pose, not its model's parts). */
        boolean own;
        /** The tick it was first drawn as a body still to be made (-1: not yet). */
        long firstDrawn = -1;

        Corpse(LivingEntity e, long born) {
            this(e, e.getId(), born);
        }

        Corpse(LivingEntity e, int id, long born) {
            this.entity = e;
            this.id = id;
            this.born = born;
        }
    }

    private static final Int2ObjectMap<Corpse> CORPSES = new Int2ObjectOpenHashMap<>();
    private static final Int2ObjectMap<Snap> SNAPS = new Int2ObjectOpenHashMap<>();
    private static final Map<EntityType<?>, Boolean> KINDS = new IdentityHashMap<>();
    private static final RandomSource RND = RandomSource.create();
    private static long frame, ticks;
    /** Letting the game remove a body that this kept. */
    private static boolean releasing;

    // the player's own last blow: at whom, where it struck, which way, when, and whether it was a crit
    private static int lastHitId = -1;
    private static long lastHitTick;
    private static final Vector3d lastHitAt = new Vector3d(), lastHitDir = new Vector3d();
    private static boolean lastHitCrit, lastHitAtKnown;

    static boolean enabled() {
        try {
            return ERClientConfig.INSTANCE.ragdolls.get();
        } catch (IllegalStateException ex) {
            return true;
        }
    }

    static int lieTicks() {
        try {
            return (int) Math.round(ERClientConfig.INSTANCE.ragdollSeconds.get() * 20.0);
        } catch (IllegalStateException ex) {
            return 50;
        }
    }

    /**
     * Whether this mob falls as a ragdoll: every mob (monsters, animals, villagers, golems, fish) but for the ones with
     * deaths of their own, and this mod's own creatures that its pose can take apart (0.32.8: the Mossback, both Skeins,
     * the Stilt Mantis, the Chimney Spider and the Heliozoa).
     */
    static boolean kind(LivingEntity e) {
        // 2026-12-03: players too (their bodies stay: PlayerBodies)
        if (e instanceof Player) return PlayerBodies.ragdolls();
        boolean k = KINDS.computeIfAbsent(e.getType(), t -> {
            ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(t);
            if (id == null) return false;
            if (id.getNamespace().equals(ExplorationRemix.MOD_ID)) return RagSpec.limp(id.getPath()) != null;
            // the dragon and the wither die their own ways; a shulker is a box on a wall
            if (t == EntityType.ENDER_DRAGON || t == EntityType.WITHER || t == EntityType.SHULKER) return false;
            // 0.39.0: Alex's Mobs' creatures made of a string of mobs (a centipede, an anaconda, a bone serpent, a void worm,
            // a murmur and its head) die as one, their segments tipping over with their head; and a guster is a whirlwind
            if (id.getNamespace().equals(ALEXS_MOBS) && ALEXS_OWN_DEATHS.contains(id.getPath())) return false;
            return e instanceof Mob;
        });
        // a slime or a magma cube bigger than the smallest splits into smaller ones as it dies
        return k && !(e instanceof Slime s && s.getSize() > 1);
    }

    private static boolean vanilla(EntityType<?> t) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(t);
        return id != null && id.getNamespace().equals("minecraft");
    }

    static final String ALEXS_MOBS = "alexsmobs";
    /** Alex's Mobs' creatures left to die their own way (0.39.0). */
    static final Set<String> ALEXS_OWN_DEATHS = Set.of("centipede_head", "centipede_body", "centipede_tail", "anaconda", "anaconda_part",
            "bone_serpent", "bone_serpent_part", "void_worm", "void_worm_part", "murmur", "murmur_head", "guster");

    private static final Map<EntityType<?>, Boolean> ALEXS = new IdentityHashMap<>();

    /** Whether another mod's mob may be taken apart from its model, though no vanilla model draws it: Alex's Mobs' (0.39.0). */
    private static boolean takenApart(EntityType<?> t, ModelTree tree) {
        if (tree.kind != ModelTree.Kind.CITADEL) return false;
        return ALEXS.computeIfAbsent(t, x -> {
            ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(x);
            return id != null && id.getNamespace().equals(ALEXS_MOBS);
        });
    }

    /** The parts of a mob's Citadel model, if it is one this takes apart (Alex's Mobs'), else null. */
    @Nullable
    private static ModelTree citadelTree(EntityModel<?> main, LivingEntity e) {
        ModelTree t = ModelTree.of(main);
        return t != null && takenApart(e.getType(), t) ? t : null;
    }

    /** Whether this mob is a body this keeps (dead and falling, or lying, or gone and waiting for its removal). */
    public static boolean isCorpse(Entity e) {
        return !CORPSES.isEmpty() && CORPSES.containsKey(e.getId()) && CORPSES.get(e.getId()).entity == e;
    }

    @Nullable
    private static Corpse corpse(Entity e) {
        if (CORPSES.isEmpty()) return null;
        Corpse k = CORPSES.get(e.getId());
        return k != null && k.entity == e ? k : null;
    }

    // ------------------------------------------------------------------------------------------------ deaths

    /** A mob has died in this game (its death event): a monster starts to fall. */
    public static void onDeath(LivingEntity e) {
        if (!e.level().isClientSide || !enabled() || !kind(e)) return;
        Corpse was = CORPSES.get(e.getId());
        if (was != null) {
            // a player back under the id their last body had (they respawn with their id): that one is let go
            if (was.entity == e || !(e instanceof Player) || was.kept) return;
            end(was, Minecraft.getInstance().level, false);
            CORPSES.remove(was.id);
        }
        Corpse k = new Corpse(e, ticks);
        k.onFire = e.isOnFire();
        ResourceLocation type = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        k.own = type != null && type.getNamespace().equals(ExplorationRemix.MOD_ID);
        Minecraft mc = Minecraft.getInstance();
        if (lastHitId == e.getId() && ticks - lastHitTick <= 6) {
            k.hitDir.set(lastHitDir);
            k.hitKnown = true;
            k.hitAt.set(lastHitAt);
            k.hitAtKnown = lastHitAtKnown;
            k.crit |= lastHitCrit;
        }
        DamageSource src = e.getLastDamageSource();
        if (src != null) {
            k.blast = src.is(DamageTypeTags.IS_EXPLOSION);
            Entity direct = src.getDirectEntity();
            if (!k.hitKnown && direct instanceof Projectile p) {
                Vec3 v = p.getDeltaMovement();
                if (v.lengthSqr() > 1.0E-4) {
                    k.hitDir.set(v.x, v.y, v.z).normalize();
                    k.hitKnown = true;
                }
                k.hitAt.set(p.getX(), p.getY(), p.getZ());
                k.hitAtKnown = true;
            } else if (!k.hitKnown) {
                Vec3 at = src.getSourcePosition();
                if (at != null) {
                    double dx = e.getX() - at.x, dz = e.getZ() - at.z, len = Math.sqrt(dx * dx + dz * dz);
                    if (len > 0.01) {
                        k.hitDir.set(dx / len, 0.0, dz / len);
                        k.hitKnown = true;
                    }
                }
            }
        }
        CORPSES.put(e.getId(), k);
        if (CORPSES.size() > MAX_BODIES) {
            Corpse oldest = null;
            // a player's body is never one of them: it lies as long as its body does
            for (Corpse c : CORPSES.values()) if (c != k && !c.gone && !c.kept && (oldest == null || c.born < oldest.born)) oldest = c;
            if (oldest != null) {
                end(oldest, mc.level, true);
                if (oldest.serverGone && mc.level != null) drop(oldest, mc.level);
            }
        }
    }

    /** Vanilla's puff for a mob the game has removed: held back while this keeps its body (it gets its own later). */
    public static boolean holdsPuff(LivingEntity e) {
        Corpse k = corpse(e);
        return (k != null && !k.failed) || PlayerBodies.hides(e);
    }

    /** The death tilt vanilla draws (this keeps the body as it fell instead; one that cannot be made tips over as vanilla's do). */
    public static int deathTime(LivingEntity e) {
        Corpse k = corpse(e);
        return k != null && !k.failed ? 0 : e.deathTime;
    }

    /** The game is removing a mob: a body this keeps stays (in this game) until its puff. */
    public static boolean deferRemoval(int id) {
        if (releasing || CORPSES.isEmpty()) return false;
        Corpse k = CORPSES.get(id);
        if (k == null) return false;
        // a player's body goes when its body entity goes (PlayerBodies)
        if (k.kept) return false;
        if (k.gone || k.failed) {
            CORPSES.remove(id);
            return false;
        }
        if (k.entity instanceof Player) {
            // a player comes back under the same id when they respawn, so theirs is never kept under it: it is handed
            // to their body (or lies a while as a mob's would, if they left none)
            PlayerBodies.leaving(k);
            if (CORPSES.get(id) == k) CORPSES.remove(id);
            return false;
        }
        k.serverGone = true;
        return true;
    }

    // ------------------------------------------------------------------------------------------------ players' bodies

    /** The body kept as {@code id} (a mob's, or a player's body's), or null. */
    @Nullable
    static Corpse kept(int id) {
        return CORPSES.get(id);
    }

    /** A player's body that is falling or lying now (not yet handed to their body), the newest first; or null. */
    @Nullable
    static Corpse playerCorpse(java.util.UUID player) {
        Corpse best = null;
        for (Corpse k : CORPSES.values())
            if (!k.kept && k.entity instanceof Player p && p.getUUID().equals(player) && (best == null || k.born > best.born)) best = k;
        return best;
    }

    /** {@code k} is kept from now on as {@code puppet}, under {@code id}: a player's body, lying as long as its body does. */
    static void keep(Corpse k, LivingEntity puppet, int id) {
        if (CORPSES.get(k.id) == k) CORPSES.remove(k.id);
        Corpse other = CORPSES.get(id);
        if (other != null && other != k) end(other, Minecraft.getInstance().level, false);
        k.entity = puppet;
        k.id = id;
        k.kept = true;
        k.serverGone = false;
        CORPSES.put(id, k);
    }

    /** A new body kept as {@code puppet} under {@code id}, taken apart the first time it is drawn. */
    static Corpse keepNew(LivingEntity puppet, int id) {
        Corpse k = new Corpse(puppet, id, ticks);
        keep(k, puppet, id);
        return k;
    }

    /** A kept body is let go: puffed away where it lies ({@code puff}) or just gone. */
    static void letGo(Corpse k, boolean puff) {
        end(k, Minecraft.getInstance().level, puff);
        if (CORPSES.get(k.id) == k) CORPSES.remove(k.id);
    }

    static long ticks() { return ticks; }

    static RandomSource random() { return RND; }

    /** The game tells a mob how it moves: for a body, the knockback of the blow that killed it. */
    public static void motion(Entity e, double x, double y, double z) {
        Corpse k = corpse(e);
        if (k == null || k.knockDone || k.age > 3) return;
        k.knock.set(x * 20.0, y * 20.0, z * 20.0);
        k.knockSeen = true;
    }

    /** A critical hit landed on a mob. */
    public static void crit(int id) {
        Corpse k = CORPSES.get(id);
        if (k != null && k.age <= 3) k.crit = true;
    }

    /** An explosion in this game: bodies near it are thrown (those it has just killed by the push the game gave them). */
    public static void explosion(double x, double y, double z, float power) {
        if (CORPSES.isEmpty()) return;
        double reach = power * 2.0;
        for (Corpse k : CORPSES.values()) {
            double dx = k.entity.getX() - x, dy = k.entity.getY() - y, dz = k.entity.getZ() - z;
            if (dx * dx + dy * dy + dz * dz > (reach + 3.0) * (reach + 3.0)) continue;
            if (k.rig == null || k.age <= 2) {
                k.blast = true;
                continue;
            }
            for (RagSim.Body b : k.rig.bodies) {
                double bx = b.x.x + k.ox - x, by = b.x.y + k.oy - y, bz = b.x.z + k.oz - z;
                double d = Math.sqrt(bx * bx + by * by + bz * bz);
                if (d >= reach || d < 1.0E-4) continue;
                double f = (1.0 - d / reach) * 18.0;
                b.v.add(bx / d * f, by / d * f + f * 0.25, bz / d * f);
                b.w.add(RND.nextGaussian() * f * 0.4, RND.nextGaussian() * f * 0.4, RND.nextGaussian() * f * 0.4);
            }
            k.rig.sim.wake();
        }
    }

    /**
     * The ground heaves round an axe's slam (or a sword's jump attack lands): a body on it is tossed up as the ring
     * reaches it, as high as the blocks under it jump, and a little away from the blow.
     */
    public static void heave(Vec3 at, double radius, float strength) {
        if (CORPSES.isEmpty()) return;
        for (Corpse k : CORPSES.values()) {
            if (k.gone || k.failed) continue;
            double kx = k.entity.getX(), ky = k.entity.getY(), kz = k.entity.getZ();
            if (k.rig != null) {
                RagSim.Body root = k.rig.sim.root;
                kx = root.x.x + k.ox;
                ky = root.x.y + k.oy;
                kz = root.x.z + k.oz;
            }
            double dx = kx - at.x, dz = kz - at.z;
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > radius + 0.75 || ky < at.y - 1.5 || ky > at.y + 2.5) continue;
            // a block's jump is up {@code height} in RISE ticks, starting at height a tick: as fast as that
            double up = SlamRules.height(Math.min(d, radius), radius, strength) * 20.0 * 0.9;
            if (up < 1.0) continue;
            if (up > k.toss) {
                k.toss = up;
                double out = 0.6 + 1.4 * (1.0 - SlamRules.out(d, radius));
                if (d > 0.05) k.tossOut.set(dx / d * out, 0.0, dz / d * out);
                else k.tossOut.set(0.0, 0.0, 0.0);
            }
            k.tossIn = Math.max(1, Math.round(SlamRules.reach(d)) + 1);
        }
    }

    /** The heave reaches a body: tossed up and out, turning a little. */
    private static void toss(Corpse k) {
        k.rig.toss(k.toss, k.tossOut, RND);
        k.toss = 0.0;
        k.still = 0;
    }

    // ------------------------------------------------------------------------------------------------ drawing

    /** What is being drawn now: a living monster (its pose kept) or a body (posed from its pieces). */
    private static final class Ctx {
        LivingEntity e;
        EntityModel<?> main;
        float pt;
        @Nullable Corpse corpse;
        final Matrix4d headInv = new Matrix4d();
        double lx, ly, lz;
        int mark;
        /** Its model's parts if Citadel draws it (Alex's Mobs): its draw is its top part's (null: a vanilla model's). */
        @Nullable ModelTree citadel;
        /** The top part being drawn now, and where the saved parts stood when it began. */
        @Nullable Object drawing;
        int drawMark;
    }

    private static final Ctx EMPTY = new Ctx();
    private static final ArrayDeque<Ctx> STACK = new ArrayDeque<>();
    private static final List<Ctx> POOL = new ArrayList<>();
    /** Parts posed for a body (and how each is set), and their fields before (9 each), put back once it is drawn. */
    private static final List<Object> SAVED = new ArrayList<>();
    private static final List<ModelTree.PartIo> SAVED_IO = new ArrayList<>();
    private static float[] savedFields = new float[64 * ModelTree.FIELDS];

    private static final RagRig.Saver SAVER = (t, n) -> {
        int i = SAVED.size();
        if ((i + 1) * ModelTree.FIELDS > savedFields.length) savedFields = java.util.Arrays.copyOf(savedFields, savedFields.length * 2);
        Object p = t.node[n];
        t.io.get(p, savedFields, i * ModelTree.FIELDS);
        SAVED.add(p);
        SAVED_IO.add(t.io);
    };

    /** A living mob's draw begins ({@code poseStack} where the game has placed it, before its renderer turns it). */
    public static void begin(EntityModel<?> main, LivingEntity e, PoseStack poseStack, float pt) {
        if (STACK.size() > 8) STACK.clear();
        Corpse k = corpse(e);
        if (k == null && (!e.isAlive() || !enabled() || !kind(e))) {
            STACK.push(EMPTY);
            return;
        }
        boolean citadel = CitadelModels.is(main);
        if (k != null && k.rig == null && !k.failed && !k.kept) {
            if (k.firstDrawn < 0) k.firstDrawn = ticks;
            // a model this cannot take apart (another mod's that is not vanilla's, or a Citadel one not Alex's Mobs'): it
            // tips over as vanilla's do from the first frame, not stiffly after a wait (0.39.0)
            if (!k.own && (citadel ? citadelTree(main, e) == null : ModelTree.of(main) == null)) k.failed = true;
        }
        if (k != null && k.failed) {
            STACK.push(EMPTY);
            return;
        }
        Ctx c = POOL.isEmpty() ? new Ctx() : POOL.remove(POOL.size() - 1);
        c.e = e;
        c.main = main;
        c.pt = pt;
        c.corpse = k;
        c.citadel = citadel ? citadelTree(main, e) : null;
        c.drawing = null;
        c.headInv.set(poseStack.last().pose()).invertAffine();
        c.lx = Mth.lerp(pt, e.xOld, e.getX());
        c.ly = Mth.lerp(pt, e.yOld, e.getY());
        c.lz = Mth.lerp(pt, e.zOld, e.getZ());
        c.mark = SAVED.size();
        STACK.push(c);
    }

    /** That draw is done: the parts a body posed get their fields back. */
    public static void end() {
        if (STACK.isEmpty()) return;
        Ctx c = STACK.pop();
        if (c == EMPTY) return;
        for (int i = SAVED.size() - 1; i >= c.mark; i--) {
            Object p = SAVED.remove(i);
            ModelTree.PartIo io = SAVED_IO.remove(i);
            io.set(p, savedFields, i * ModelTree.FIELDS, io.sizesAtEnd());
        }
        c.e = null;
        c.main = null;
        c.corpse = null;
        c.citadel = null;
        c.drawing = null;
        POOL.add(c);
    }

    /**
     * A part of a model Citadel draws is about to be drawn (0.39.0: Alex's Mobs' creatures, CitadelPartMixin): one of
     * the drawn mob's own model's top parts begins that model's draw, {@code poseStack} its frame (a baby's sizes are
     * already in it, set by the model's own draw).
     */
    public static void citadelPart(Object part, PoseStack poseStack) {
        if (STACK.isEmpty()) return;
        Ctx c = STACK.peek();
        if (c == EMPTY || c.citadel == null || c.drawing != null || !c.citadel.isTop(part)) return;
        c.drawing = part;
        c.drawMark = SAVED.size();
        model(c.main, poseStack);
    }

    /**
     * That part has been drawn: the sizes the body set go back at once (the model puts back its own sizes, a baby's head,
     * right after its draw); its place and turn stay as posed for the layers that follow its parts (a held item), and
     * go back once the mob is drawn.
     */
    public static void citadelPartDone(Object part) {
        if (STACK.isEmpty()) return;
        Ctx c = STACK.peek();
        if (c == EMPTY || c.drawing != part) return;
        c.drawing = null;
        for (int i = SAVED.size() - 1; i >= c.drawMark; i--) {
            if (SAVED_IO.get(i) instanceof CitadelModels.Io io) io.setSizes(SAVED.get(i), savedFields, i * ModelTree.FIELDS);
        }
    }

    /** A model is about to be drawn ({@code poseStack} its draw frame): kept as a pose, or posed as a body. */
    public static void model(EntityModel<?> m, PoseStack poseStack) {
        if (STACK.isEmpty()) return;
        Ctx c = STACK.peek();
        if (c == EMPTY) return;
        Corpse k = c.corpse;
        try {
            if (k == null) {
                if (m == c.main) snapshot(c, poseStack);
                return;
            }
            if (k.gone || k.failed) return;
            if (k.rig == null) {
                if (m != c.main) return;
                build(k, c, poseStack);
                if (k.rig == null) return;
                if (k.kept) PlayerBodies.built(k);
            }
            ModelTree t = ModelTree.of(m);
            if (t == null) return;
            Xform f = frameOf(c, poseStack);
            k.rig.pose(t, f, m.young, k.ox - c.lx, k.oy - c.ly, k.oz - c.lz, c.pt, SAVER);
        } catch (RuntimeException ex) {
            if (k != null) fail(k, ex);
        }
    }

    /**
     * A layer that places something on a body's part by hand rather than through the part (a mooshroom's back
     * mushrooms): the pose stack moved as that top part ({@code path}) has moved from where it rests on the living mob.
     */
    public static void ride(LivingEntity e, EntityModel<?> m, String path, PoseStack ps) {
        Corpse k = corpse(e);
        if (k == null || k.rig == null || k.failed) return;
        ModelTree t = ModelTree.of(m);
        Integer i = t == null ? null : t.find(path);
        if (i == null || t.parent[i] >= 0 || !(t.node[i] instanceof ModelPart p)) return;
        PartPose rest = p.getInitialPose();
        p.translateAndRotate(ps);
        ps.mulPose(new Quaternionf().rotationZYX(rest.zRot, rest.yRot, rest.xRot).conjugate());
        ps.translate(-rest.x / 16.0F, -rest.y / 16.0F, -rest.z / 16.0F);
    }

    // ------------------------------------------------------------------------------------------------ our own creatures

    /**
     * One of this mod's creatures is about to work out its pose for this frame (drawn from {@code ox oy oz}, the
     * world's light from {@code light}): if it has fallen as a body, its pose is put together where the body lies
     * instead (true: draw it as it is; the caller works nothing out).
     */
    public static boolean limp(LivingEntity e, Limp limp, float pt, double ox, double oy, double oz, Limp.Light light) {
        Corpse k = corpse(e);
        if (k == null || k.rig == null || k.rig.limp == null || k.failed || k.gone) return false;
        try {
            k.rig.limp.place(limp, k.rig, pt, k.ox - ox, k.oy - oy, k.oz - oz, k.ox, k.oy, k.oz, light, k.age + pt);
            return true;
        } catch (RuntimeException ex) {
            fail(k, ex);
            return false;
        }
    }

    /**
     * One of this mod's creatures has worked out its pose for this frame (from {@code ox oy oz}): one that has just
     * died falls as a body made from it.
     */
    public static void posed(LivingEntity e, Limp limp, double ox, double oy, double oz) {
        Corpse k = corpse(e);
        if (k == null || k.rig != null || k.failed || k.gone) return;
        try {
            ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
            RagSpec spec = id == null ? null : RagSpec.limp(id.getPath());
            RagRig rig = spec == null ? null : LimpRig.build(spec, limp);
            if (rig == null) {
                k.failed = true;
                return;
            }
            start(k, rig, ox, oy, oz);
        } catch (RuntimeException ex) {
            fail(k, ex);
        }
    }

    private static Xform frameOf(Ctx c, PoseStack ps) {
        Matrix4d m = new Matrix4d(c.headInv).mul(new Matrix4d().set(ps.last().pose()));
        return new Xform().from(m);
    }

    private static void snapshot(Ctx c, PoseStack ps) {
        ModelTree t = ModelTree.of(c.main);
        if (t == null) return;
        Snap s = SNAPS.get(c.e.getId());
        if (s == null) SNAPS.put(c.e.getId(), s = new Snap());
        s.take(t, frameOf(c, ps), c.main.young, c.lx, c.ly, c.lz, frame);
    }

    private static void build(Corpse k, Ctx c, PoseStack ps) {
        ModelTree t = ModelTree.of(c.main);
        RagSpec spec = t == null ? null : RagSpec.of(c.main, k.entity);
        // a model this does not know, or one drawn young in a way its parts cannot follow (a young llama is squashed);
        // and another mod's mob is taken apart only if it is drawn by one of vanilla's models, or is Alex's Mobs' (0.39.0)
        if (t == null || spec == null || !t.follows(c.main.young)
                || (spec.auto && !vanilla(k.entity.getType()) && !takenApart(k.entity.getType(), t))) {
            k.failed = true;
            return;
        }
        Snap s = SNAPS.remove(k.id);
        if (s == null || s.tree != t || frame - s.when > 3) {
            s = new Snap();
            s.take(t, frameOf(c, ps), c.main.young, c.lx, c.ly, c.lz, frame);
        }
        RagRig rig = RagRig.build(spec, t, s);
        if (rig == null) {
            k.failed = true;
            return;
        }
        start(k, rig, s.x, s.y, s.z);
    }

    /** A body made: set down in the world it fell in, moving as the mob was, thrown by the blow if it has come. */
    private static void start(Corpse k, RagRig rig, double ox, double oy, double oz) {
        RagSpec spec = rig.spec;
        k.ox = ox;
        k.oy = oy;
        k.oz = oz;
        k.world = new RagWorld(k.entity.level(), k.ox, k.oy, k.oz);
        if (!rig.place(k.world)) {
            k.failed = true;
            return;
        }
        LivingEntity e = k.entity;
        // moving as it was
        double vx = (e.getX() - e.xo) * 20.0, vy = (e.getY() - e.yo) * 20.0, vz = (e.getZ() - e.zo) * 20.0;
        double sp = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (sp > 12.0) {
            vx *= 12.0 / sp;
            vy *= 12.0 / sp;
            vz *= 12.0 / sp;
        }
        for (RagSim.Body b : rig.bodies) b.v.set(vx, vy, vz);
        if (spec.loose) rig.burst(RND);
        if (spec.curl || spec.bellyUp) rig.rollOver(RND.nextBoolean());
        if (spec.pieceRoll > 0.0) rig.sim.pieceRollSign = RND.nextBoolean() ? 1.0 : -1.0;
        k.rig = rig;
        if (k.knockSeen) knock(k);
        if (k.toss > 0.0 && k.tossIn == 0) toss(k);
    }

    private static void fail(Corpse k, RuntimeException ex) {
        if (!k.failed) ExplorationRemix.LOGGER.warn("Ragdoll for {} gave up: {}", k.entity.getType(), ex.toString());
        k.failed = true;
        k.rig = null;
    }

    /** The killing blow given to the body: the game's knockback for every piece, the struck one a little harder. */
    private static void knock(Corpse k) {
        RagRig r = k.rig;
        if (r == null) return;
        k.knockDone = true;
        double scale = 1.0;
        if (k.crit) scale *= 1.45;
        if (k.blast) scale *= 1.3;
        Vector3d dir = k.hitKnown ? new Vector3d(k.hitDir) : null;
        Vector3d at = k.hitAtKnown ? new Vector3d(k.hitAt.x - k.ox, k.hitAt.y - k.oy, k.hitAt.z - k.oz) : null;
        r.blow(k.knock, scale, dir, at, RND);
    }

    /** A body that died with no blow (burning, a fall, a potion) sags over where it stands. */
    private static void slump(Corpse k) {
        if (k.rig != null) k.rig.slump(RND);
    }

    /** Whether to draw a mob (a body's own box), or -1 to leave it to the game. */
    public static int cull(LivingEntity e, Frustum frustum) {
        // a dying player whose fall lies as their body now: their body draws it
        if (PlayerBodies.hides(e)) return 0;
        Corpse k = corpse(e);
        if (k == null) return -1;
        if (k.gone) return 0;
        if (k.rig == null) return -1;
        return frustum.isVisible(box(k).inflate(0.5)) ? 1 : 0;
    }

    /** A body's box in the world (its pieces' reach). */
    static AABB box(Corpse k) {
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
        for (RagSim.Body b : k.rig.bodies) {
            double r = b.radius;
            x0 = Math.min(x0, b.x.x - r); y0 = Math.min(y0, b.x.y - r); z0 = Math.min(z0, b.x.z - r);
            x1 = Math.max(x1, b.x.x + r); y1 = Math.max(y1, b.x.y + r); z1 = Math.max(z1, b.x.z + r);
        }
        return new AABB(x0 + k.ox, y0 + k.oy, z0 + k.oz, x1 + k.ox, y1 + k.oy, z1 + k.oz);
    }

    /** Where to look up a body's light: its pieces' middles (the brightest is used), or null to leave it to the game. */
    @Nullable
    public static List<BlockPos> lightProbes(LivingEntity e, float pt) {
        Corpse k = corpse(e);
        if (k == null || k.rig == null) return null;
        return probes(k, pt);
    }

    /** A body's pieces' middles (the blocks they are in), to look its light up at. */
    static List<BlockPos> probes(Corpse k, float pt) {
        List<BlockPos> l = new ArrayList<>(k.rig.bodies.size());
        Vector3d p = new Vector3d();
        for (int b = 0; b < k.rig.bodies.size(); b++) {
            k.rig.at(b, pt, p);
            l.add(BlockPos.containing(p.x + k.ox, p.y + k.oy + 0.1, p.z + k.oz));
        }
        return l;
    }

    /** The red of the killing blow for its moment, then a body's own colours (vanilla keeps the dead red). */
    public static int overlay(LivingEntity e, float white) {
        if (corpse(e) == null) return -1;
        return OverlayTexture.pack(OverlayTexture.u(0.0F), OverlayTexture.v(e.hurtTime > 0));
    }

    // ------------------------------------------------------------------------------------------------ the player

    /** The player struck a mob (this game's own copy of the attack): where, which way and whether it was a crit. */
    @SubscribeEvent
    public static void attack(AttackEntityEvent e) {
        Player p = e.getEntity();
        Minecraft mc = Minecraft.getInstance();
        if (!p.level().isClientSide || p != mc.player || !(e.getTarget() instanceof LivingEntity t)) return;
        lastHitId = t.getId();
        lastHitTick = ticks;
        Vec3 look = p.getViewVector(1.0F);
        lastHitDir.set(look.x, look.y, look.z);
        lastHitAtKnown = false;
        HitResult hr = mc.hitResult;
        if (hr instanceof EntityHitResult eh && eh.getEntity() == t) {
            Vec3 at = eh.getLocation();
            // a little into it: the box's face is outside the model
            lastHitAt.set(at.x + look.x * 0.15, at.y + look.y * 0.15, at.z + look.z * 0.15);
            lastHitAtKnown = true;
        }
        lastHitCrit = p.getAttackStrengthScale(0.5F) > 0.9F && p.fallDistance > 0.0F && !p.onGround() && !p.onClimbable() && !p.isInWater()
                && !p.hasEffect(MobEffects.BLINDNESS) && !p.isPassenger() && !p.isSprinting();
    }

    /** The player swung: a body under their crosshair (nearer than whatever else it is on) is struck. */
    @SubscribeEvent
    public static void key(InputEvent.InteractionKeyMappingTriggered e) {
        if (!e.isAttack() || CORPSES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || mc.level == null) return;
        Vec3 eye = p.getEyePosition(1.0F), look = p.getViewVector(1.0F);
        double reach = 3.0;
        HitResult hr = mc.hitResult;
        // a player's body under the crosshair is found by its box, which reaches round its pieces: the pieces are struck
        boolean body = hr instanceof EntityHitResult eh && eh.getEntity() instanceof com.explorationremix.entity.body.PlayerBody;
        if (hr != null && hr.getType() != HitResult.Type.MISS && !body) reach = Math.min(reach, eye.distanceTo(hr.getLocation()));
        Hit best = null;
        for (Corpse k : CORPSES.values()) {
            if (k.rig == null || k.gone) continue;
            Hit h = ray(k, eye.x, eye.y, eye.z, look.x, look.y, look.z, reach);
            if (h != null && (best == null || h.t < best.t)) best = h;
        }
        if (best == null) return;
        float strength = p.getAttackStrengthScale(0.5F);
        Vector3d dv = new Vector3d(look.x, look.y * 0.5, look.z).normalize().mul(2.5 + 3.0 * strength).add(0.0, 1.0, 0.0);
        best.k.rig.sim.kick(best.body, best.at, dv);
        best.k.rig.sim.wake();
        best.k.still = 0;
        mc.level.playLocalSound(eye.x + look.x * best.t, eye.y + look.y * best.t, eye.z + look.z * best.t, SoundEvents.PLAYER_ATTACK_WEAK,
                SoundSource.PLAYERS, 0.5F, 0.9F + RND.nextFloat() * 0.2F, false);
    }

    private record Hit(Corpse k, RagSim.Body body, Vector3d at, double t) {}

    /** The nearest piece of a body a ray (world) strikes within {@code reach}, or null. */
    @Nullable
    private static Hit ray(Corpse k, double ex, double ey, double ez, double dx, double dy, double dz, double reach) {
        Hit best = null;
        Vector3d o = new Vector3d(), d = new Vector3d();
        for (RagSim.Body b : k.rig.bodies) {
            o.set(ex - k.ox - b.x.x, ey - k.oy - b.x.y, ez - k.oz - b.x.z);
            if (o.lengthSquared() > (reach + b.radius) * (reach + b.radius)) continue;
            b.q.transformInverse(o);
            b.q.transformInverse(d.set(dx, dy, dz));
            for (double[] bx : b.boxes) {
                double t0 = 0.0, t1 = reach;
                boolean miss = false;
                for (int a = 0; a < 3 && !miss; a++) {
                    double oa = a == 0 ? o.x : a == 1 ? o.y : o.z, da = a == 0 ? d.x : a == 1 ? d.y : d.z;
                    double lo = bx[a], hi = bx[a + 3];
                    if (Math.abs(da) < 1.0E-9) {
                        if (oa < lo || oa > hi) miss = true;
                        continue;
                    }
                    double ta = (lo - oa) / da, tb = (hi - oa) / da;
                    if (ta > tb) {
                        double s = ta;
                        ta = tb;
                        tb = s;
                    }
                    t0 = Math.max(t0, ta);
                    t1 = Math.min(t1, tb);
                    if (t0 > t1) miss = true;
                }
                if (miss) continue;
                if (best == null || t0 < best.t) {
                    Vector3d at = new Vector3d(ex - k.ox + dx * t0, ey - k.oy + dy * t0, ez - k.oz + dz * t0);
                    best = new Hit(k, b, at, t0);
                }
            }
        }
        return best;
    }

    // ------------------------------------------------------------------------------------------------ ticks

    @SubscribeEvent
    public static void renderTick(TickEvent.RenderTickEvent e) {
        if (e.phase == TickEvent.Phase.START) frame++;
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) {
            CORPSES.clear();
            SNAPS.clear();
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            CORPSES.clear();
            SNAPS.clear();
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        if (ticks % 100 == 0 && !SNAPS.isEmpty()) SNAPS.values().removeIf(s -> frame - s.when > 200);
        if (CORPSES.isEmpty()) return;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        int lie = lieTicks();
        List<Corpse> done = new ArrayList<>();
        for (Corpse k : CORPSES.values()) {
            k.age++;
            if (k.kept) {
                // a player's body: PlayerBodies keeps it as long as its body lies, and builds it again if it is lost
                if (k.gone || k.failed || k.rig == null) continue;
                RagSim sim = k.rig.sim;
                // far off it is left lying as it is
                if (cam.distanceToSqr(k.ox + sim.root.x.x, k.oy + sim.root.x.y, k.oz + sim.root.x.z) > FAR * FAR) continue;
            } else if (k.entity.level() != level || (k.entity.isRemoved() && !k.serverGone)) {
                done.add(k);
                continue;
            }
            if (k.gone) {
                if (k.serverGone) done.add(k);
                continue;
            }
            if (k.rig == null) {
                if (k.tossIn > 0) k.tossIn--;
                // drawn twice over and still not made: its model is not one this can take apart, so vanilla's tilt plays
                // from now rather than once the wait is over (0.39.0)
                if (!k.kept && !k.failed && k.firstDrawn >= 0 && ticks - k.firstDrawn >= 2) k.failed = true;
                if (k.failed || k.age > BUILD_WAIT) done.add(k);
                continue;
            }
            RagRig r = k.rig;
            RagSim sim = r.sim;
            if (!k.kept && cam.distanceToSqr(k.ox + sim.root.x.x, k.oy + sim.root.x.y, k.oz + sim.root.x.z) > FAR * FAR) {
                end(k, level, false);
                if (k.serverGone) done.add(k);
                continue;
            }
            if (k.knockSeen && !k.knockDone) knock(k);
            if (k.tossIn > 0) k.tossIn--;
            if (k.toss > 0.0 && k.tossIn == 0) toss(k);
            if (k.age == 3 && !k.knockDone) slump(k);
            push(k, level);
            projectiles(k, level);
            r.tick(k.world, k.age, RND);
            if (!k.thudded && k.age >= 1 && sim.impact > 2.2) thud(k, level);
            particles(k, level);
            k.still = sim.asleep ? k.still + 1 : 0;
            boolean fallen = sim.root.x.y + k.oy < level.getMinBuildHeight() - 32;
            if (k.kept) {
                // fallen out of the world: PlayerBodies lays it again as its body lies
                if (fallen) end(k, level, false);
                continue;
            }
            if (fallen || (k.still >= lie && k.age >= MIN_TICKS) || k.age >= MAX_TICKS + lie) {
                end(k, level, !fallen);
                if (k.serverGone) done.add(k);
            }
        }
        for (Corpse k : done) drop(k, level);
    }

    /** One quiet thud from the block it landed on (a skeleton's bones clack). */
    private static void thud(Corpse k, ClientLevel level) {
        k.thudded = true;
        RagSim sim = k.rig.sim;
        Vector3d at = sim.impactAt;
        double wx = at.x + k.ox, wy = at.y + k.oy, wz = at.z + k.oz;
        float vol = (float) (0.22 + 0.2 * Math.min(1.0, sim.impact / 10.0));
        if (k.rig.spec.heavy) {
            heavyThud(k, level, wx, wy, wz);
            return;
        }
        if (k.rig.spec.bones) {
            level.playLocalSound(wx, wy, wz, SoundEvents.BONE_BLOCK_FALL, SoundSource.HOSTILE, vol + 0.1F, 1.25F + RND.nextFloat() * 0.15F, false);
            return;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState st = k.world.under(at.x, at.y, at.z, pos);
        if (st.isAir()) return;
        SoundType s = st.getSoundType(level, pos, k.entity);
        level.playLocalSound(wx, wy, wz, s.getFallSound(), SoundSource.HOSTILE, vol * s.getVolume(), s.getPitch() * (0.72F + RND.nextFloat() * 0.1F), false);
    }

    /** How near a giant's fall shakes the view (blocks), and how hard at its nearest (degrees). */
    static final double SHAKE_REACH = 24.0;
    static final float SHAKE_MOST = 1.6F;

    /**
     * A giant lands (Taran's card: a deep thud and a short shake near it): the block's own fall sound pitched far down
     * and loud, under a heavy thump, and the view of anyone near shaken a moment, more the nearer.
     */
    private static void heavyThud(Corpse k, ClientLevel level, double wx, double wy, double wz) {
        RagSim sim = k.rig.sim;
        Vector3d at = sim.impactAt;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState st = k.world.under(at.x, at.y, at.z, pos);
        if (!st.isAir()) {
            SoundType s = st.getSoundType(level, pos, k.entity);
            level.playLocalSound(wx, wy, wz, s.getFallSound(), SoundSource.HOSTILE, 1.4F * s.getVolume(), 0.45F + RND.nextFloat() * 0.05F, false);
        }
        level.playLocalSound(wx, wy, wz, SoundEvents.RAVAGER_STEP, SoundSource.HOSTILE, 1.3F, 0.5F + RND.nextFloat() * 0.06F, false);
        Player p = Minecraft.getInstance().player;
        if (p == null) return;
        double d = p.position().distanceTo(new Vec3(wx, wy, wz));
        if (d < SHAKE_REACH) com.explorationremix.client.rune.fx.RuneCamera.shake((float) (SHAKE_MOST * (1.0 - d / SHAKE_REACH)));
    }

    /** A burning body smoulders a moment; a blaze's rods smoke as their fire goes out. */
    private static void particles(Corpse k, ClientLevel level) {
        RagRig r = k.rig;
        boolean fire = k.onFire && k.age < 40, smoke = r.spec.smoke && k.age < 30;
        if (!fire && !smoke) return;
        RagSim.Body b = r.bodies.get(RND.nextInt(r.bodies.size()));
        double x = b.x.x + k.ox + (RND.nextDouble() - 0.5) * 0.3, y = b.x.y + k.oy + (RND.nextDouble() - 0.5) * 0.3, z = b.x.z + k.oz + (RND.nextDouble() - 0.5) * 0.3;
        if (fire) {
            if (RND.nextInt(2) == 0) level.addParticle(ParticleTypes.FLAME, x, y, z, 0.0, 0.02, 0.0);
            level.addParticle(ParticleTypes.SMOKE, x, y, z, 0.0, 0.03, 0.0);
        }
        if (smoke) level.addParticle(ParticleTypes.LARGE_SMOKE, x, y, z, 0.0, 0.04, 0.0);
    }

    /** Mobs and players walking into a body push its pieces aside. */
    private static void push(Corpse k, ClientLevel level) {
        RagSim sim = k.rig.sim;
        sim.pushers.clear();
        AABB box = box(k);
        List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, box.inflate(0.4),
                le -> le != k.entity && le.isAlive() && !le.isSpectator() && corpse(le) == null);
        for (LivingEntity le : near) {
            AABB b = le.getBoundingBox();
            RagSim.Pusher p = new RagSim.Pusher();
            double mx = le.getX() - le.xo, my = le.getY() - le.yo, mz = le.getZ() - le.zo;
            p.to[0] = b.minX - k.ox; p.to[1] = b.minY - k.oy; p.to[2] = b.minZ - k.oz;
            p.to[3] = b.maxX - k.ox; p.to[4] = b.maxY - k.oy; p.to[5] = b.maxZ - k.oz;
            p.from[0] = p.to[0] - mx; p.from[1] = p.to[1] - my; p.from[2] = p.to[2] - mz;
            p.from[3] = p.to[3] - mx; p.from[4] = p.to[4] - my; p.from[5] = p.to[5] - mz;
            sim.pushers.add(p);
        }
        if (!sim.pushers.isEmpty() && sim.asleep) {
            // only a walker actually in it wakes it (one standing still beside it does not)
            for (LivingEntity le : near) {
                if (le.getX() != le.xo || le.getZ() != le.zo) {
                    sim.wake();
                    break;
                }
            }
        }
    }

    /** Arrows (and anything else thrown) passing through a body knock the piece they pass through. */
    private static void projectiles(Corpse k, ClientLevel level) {
        AABB box = box(k);
        List<Projectile> near = level.getEntitiesOfClass(Projectile.class, box.inflate(4.0), p -> !k.struckBy.contains(p.getId()));
        for (Projectile p : near) {
            double dx = p.getX() - p.xo, dy = p.getY() - p.yo, dz = p.getZ() - p.zo;
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 0.1) continue;
            Hit h = ray(k, p.xo, p.yo, p.zo, dx / len, dy / len, dz / len, len);
            if (h == null) continue;
            k.struckBy.add(p.getId());
            double speed = len * 20.0;
            double f = Math.min(7.0, 0.12 * speed);
            k.rig.sim.kick(h.body, h.at, new Vector3d(dx / len * f, dy / len * f + 0.4, dz / len * f));
            k.rig.sim.wake();
            k.still = 0;
        }
    }

    // ------------------------------------------------------------------------------------------------ the end

    /** A body's time is up: vanilla's puff where it lies ({@code puff}); the game may then remove it ({@link #drop}). */
    private static void end(Corpse k, @Nullable ClientLevel level, boolean puff) {
        if (k.gone) return;
        if (puff && level != null && k.rig != null) {
            RagRig r = k.rig;
            // one of our own long ones puffs all along its length
            int n = r.spec.limp ? Math.max(20, r.bodies.size() * (r.spec.heavy ? 6 : 3)) : 20;
            for (int i = 0; i < n; i++) {
                RagSim.Body b = r.bodies.get(RND.nextInt(r.bodies.size()));
                double s = Math.max(0.15, b.radius * 0.7);
                level.addParticle(ParticleTypes.POOF, b.x.x + k.ox + (RND.nextDouble() * 2 - 1) * s, b.x.y + k.oy + RND.nextDouble() * s,
                        b.x.z + k.oz + (RND.nextDouble() * 2 - 1) * s, RND.nextGaussian() * 0.02, RND.nextGaussian() * 0.02, RND.nextGaussian() * 0.02);
            }
        }
        k.gone = true;
        k.rig = null;
    }

    /** Lets a body go: forgotten, and removed from this game if the game already removed it. */
    private static void drop(Corpse k, ClientLevel level) {
        CORPSES.remove(k.id);
        if (k.serverGone && !k.entity.isRemoved() && level.getEntity(k.id) == k.entity) {
            // a body that never got its own puff gets vanilla's (held back while it was kept)
            if (!k.gone) k.entity.handleEntityEvent((byte) 60);
            releasing = true;
            try {
                level.removeEntity(k.id, Entity.RemovalReason.KILLED);
            } finally {
                releasing = false;
            }
        }
    }

    /** For the tests: the bodies falling now. */
    static int count() { return CORPSES.size(); }

    static Iterator<Corpse> all() { return CORPSES.values().iterator(); }
}
