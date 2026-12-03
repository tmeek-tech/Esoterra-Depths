package com.explorationremix.rune.tool;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.combat.Jaws;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.rune.RuneGear;
import com.explorationremix.rune.effect.RuneFx;
import com.explorationremix.rune.engine.RuneId;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Skyward, a tool rune (0.35.9, Taran 2026-12-03: "Can you add a tool rune that casts a spell that brings you to the
 * surface after holding right click for 6 seconds?"). Use held with a Skyward tool in hand gathers light for
 * {@link #HOLD} ticks, then lifts its holder up through the rock to the surface straight above ({@link SkywardLanding}).
 * It costs nothing (Taran's card answer: "Nothing beyond the hold"): it takes the tool's one socket, so that tool gives up
 * Haste, Bounty or Gentle.
 *
 * <ul>
 *   <li>The hold starts only when right click does nothing else (the player's game asks for it at the end of vanilla's
 *   use, as the sword's guard does): stripping a log, tilling, a path, a torch, a block, food or a shield in the other
 *   hand all work as they always did.</li>
 *   <li>It is a use of the tool, as a bow's draw is: the holder walks slowly while it gathers, and letting go, changing
 *   items or any hurt ends it (Taran's card answer: "A hit or letting go").</li>
 *   <li>It does not start where there is no sky to reach (the Nether) or on the surface already, nor in a Mossback's
 *   jaws.</li>
 * </ul>
 *
 * The server judges every part: the player's game asks ({@code RuneNet.SkywardStart}) and the hold is the server's use
 * of the tool, which every game sees. How it looks and sounds is each game's own (client.rune.skyward).
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID)
public final class Skyward {
    /** How long use is held before the tool lifts its holder (ticks): 6 seconds. */
    public static final int HOLD = 120;
    /** How long one use of the tool can last (ticks): an hour, so in practice for as long as use is held. */
    public static final int HELD = 72000;
    /** How far from straight above it looks for dry ground, when there is none there (blocks). */
    public static final int REACH = 64;

    /** The players in a hold now: when it started (game time), and whether a hit broke it. */
    private static final class Hold {
        final long since;
        boolean hit;

        Hold(long since) { this.since = since; }
    }

    private static final Map<UUID, Hold> HOLDS = new HashMap<>();

    private Skyward() {}

    /** Whether this is a tool carrying Skyward. */
    public static boolean isSkyward(ItemStack stack) { return RuneGear.tool(stack) == RuneId.SKYWARD; }

    /**
     * The hand a Skyward hold starts from: the main hand's tool, else the other hand's when the main hand holds nothing
     * that took the click (null: neither carries Skyward).
     */
    @Nullable
    public static InteractionHand hand(Player p) {
        if (isSkyward(p.getMainHandItem())) return InteractionHand.MAIN_HAND;
        if (isSkyward(p.getOffhandItem())) return InteractionHand.OFF_HAND;
        return null;
    }

    /** Whether {@code e} is in a Skyward hold now (on either side: the use of the tool is shown to every game). */
    public static boolean holding(LivingEntity e) { return e.isUsingItem() && isSkyward(e.getUseItem()); }

    /** How far {@code e}'s hold has got, 0 to 1 ({@code partial}: of the tick, for drawing); 0 when not in one. */
    public static float progress(LivingEntity e, float partial) {
        if (!holding(e)) return 0.0F;
        return Mth.clamp((ticks(e) + partial) / HOLD, 0.0F, 1.0F);
    }

    /** Ticks into {@code e}'s use of the tool (its use counts down from {@link #HELD}). */
    public static int ticks(LivingEntity e) { return Math.max(0, HELD - e.getUseItemRemainingTicks()); }

    /** A Skyward tool has no use of its own: in a hold it is in use until use is let go (both sides). */
    @SubscribeEvent
    public static void useStart(LivingEntityUseItemEvent.Start e) {
        if (e.getDuration() <= 0 && e.getEntity() instanceof Player && isSkyward(e.getItem())) e.setDuration(HELD);
    }

    // ------------------------------------------------------------------------------------------------ the hold

    /** Why a hold can't start here, as words for the action bar; null when it can. */
    @Nullable
    static String refusal(ServerLevel l, Player p) {
        if (l.dimensionType().hasCeiling()) return "no_sky";
        if (underOpenSky(l, p)) return "surface";
        return null;
    }

    /**
     * Whether {@code p} is at the surface already: their feet within a block of the top of their column (its highest
     * block that stops a body, leaves aside), standing on it or swimming at the top of its water.
     */
    static boolean underOpenSky(Level l, Player p) {
        int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ());
        return p.getY() >= top - 1.0;
    }

    /** The player's game: use was pressed with a Skyward tool in {@code hand} and nothing else took the click. */
    public static void start(ServerPlayer p, InteractionHand hand) {
        if (!p.isAlive() || p.isSpectator() || p.isUsingItem() || !isSkyward(p.getItemInHand(hand)) || Jaws.held(p)) return;
        String why = refusal(p.serverLevel(), p);
        if (why != null) {
            p.displayClientMessage(Component.translatable("message.explorationremix.skyward." + why), true);
            return;
        }
        p.startUsingItem(hand);
        if (!holding(p)) return;
        HOLDS.put(p.getUUID(), new Hold(p.level().getGameTime()));
    }

    /** Each tick of a player in a hold: lifted once it has gathered long enough; ended (a fizzle) once it stops. */
    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        Hold h = HOLDS.get(p.getUUID());
        if (h == null) return;
        if (!holding(p)) {
            // let go, another item taken in hand, hurt, dead: the light gathered falls away. Another of the same tool
            // without the rune, taken in the same hand, would carry the use on (vanilla keeps a use going over the same
            // item): that ends here too
            HOLDS.remove(p.getUUID());
            if (p.isUsingItem() && p.getUseItem().getUseDuration() <= 0) p.stopUsingItem();
            fizzle(p, h, h.hit ? "hit" : null);
            return;
        }
        if (Jaws.held(p)) {
            HOLDS.remove(p.getUUID());
            p.stopUsingItem();
            fizzle(p, h, null);
            return;
        }
        if (ticks(p) >= HOLD) {
            HOLDS.remove(p.getUUID());
            rise(p, h);
        }
    }

    /** Any hurt that lands breaks a hold (after every handler that could still turn the blow aside). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hurt(LivingHurtEvent e) {
        if (e.isCanceled() || e.getAmount() <= 0.0F || !(e.getEntity() instanceof ServerPlayer p)) return;
        Hold h = HOLDS.get(p.getUUID());
        if (h == null || !holding(p)) return;
        h.hit = true;
        p.stopUsingItem();
    }

    /**
     * The light of hold {@code h} falls away: seen and heard by the players round (more of it the further it had got), and
     * why told to the holder (null: nothing to tell).
     */
    private static void fizzle(ServerPlayer p, Hold h, @Nullable String why) {
        ServerLevel l = p.serverLevel();
        float gathered = Mth.clamp((l.getGameTime() - h.since) / (float) HOLD, 0.0F, 1.0F);
        RuneFx.skywardFizzle(l, p.position(), gathered, p.getId());
        l.playSound(null, p.getX(), p.getY() + 1.0, p.getZ(), ERSounds.SKYWARD_FIZZLE.get(), SoundSource.PLAYERS, 0.35F + 0.55F * gathered,
                0.95F + p.getRandom().nextFloat() * 0.1F);
        if (why != null) p.displayClientMessage(Component.translatable("message.explorationremix.skyward." + why), true);
    }

    /** Hold {@code h} has gathered: up to the surface, if there is somewhere to stand there. */
    static void rise(ServerPlayer p, Hold h) {
        ServerLevel l = p.serverLevel();
        String why = refusal(l, p);
        if (why != null) {
            p.stopUsingItem();
            fizzle(p, h, why);
            return;
        }
        SkywardLanding.Spot to = SkywardLanding.find(new LevelGround(l, p), p.getBlockX(), p.getBlockZ(), REACH);
        if (to == null) {
            p.stopUsingItem();
            fizzle(p, h, "no_ground");
            return;
        }
        Vec3 from = p.position();
        p.stopUsingItem();
        // where they were: the light goes up through the rock. The riser's own rise and arrival are heard on their game
        // (SkywardClient), in their head: these two are for the others
        RuneFx.skywardLeave(l, from, (float) (to.y() - from.y), p.getId());
        l.playSound(p, from.x, from.y + 1.0, from.z, ERSounds.SKYWARD_RISE.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        p.teleportTo(l, to.x(), to.y(), to.z(), p.getYRot(), p.getXRot());
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);
        RuneFx.skywardArrive(l, new Vec3(to.x(), to.y(), to.z()), to.afloat(), p.getId());
        l.playSound(p, to.x(), to.y() + 1.0, to.z(), ERSounds.SKYWARD_ARRIVE.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent e) { HOLDS.remove(e.getEntity().getUUID()); }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) { HOLDS.clear(); }

    // ------------------------------------------------------------------------------------------------ the surface

    /**
     * The surface as {@link SkywardLanding} asks it, from a level: a column's top by the heightmap that leaves leaves
     * out (so a tree's crown is no floor, and its ground under it is); a place to stand where a creature could walk (no
     * water, lava, fire, cactus or berry bush there or beside it, a floor under it) with room for {@code body}; open
     * water where the top is water with the air over it clear.
     */
    record LevelGround(ServerLevel l, Player body) implements SkywardLanding.Ground {
        @Override
        public boolean loaded(int x, int z) {
            return l.hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z)) && l.getWorldBorder().isWithinBounds(x, z);
        }

        @Override
        public int top(int x, int z) { return l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z); }

        @Override
        public double stand(int x, int top, int z) {
            if (top <= l.getMinBuildHeight() || top >= l.getMaxBuildHeight() - 2) return Double.NaN;
            BlockPos feet = new BlockPos(x, top, z);
            // where a creature would walk (beside water is fine: a shore is dry ground)
            BlockPathTypes way = WalkNodeEvaluator.getBlockPathTypeStatic(l, feet.mutable());
            if (way != BlockPathTypes.WALKABLE && way != BlockPathTypes.WATER_BORDER) return Double.NaN;
            double y;
            VoxelShape low = l.getBlockState(feet).getCollisionShape(l, feet);
            if (!low.isEmpty()) {
                // snow or a carpet over the top: stood on, if it is low enough
                double h = low.max(Direction.Axis.Y);
                if (h > 0.5) return Double.NaN;
                y = top + h;
            } else {
                BlockPos floor = feet.below();
                BlockState under = l.getBlockState(floor);
                VoxelShape shape = under.getCollisionShape(l, floor);
                if (shape.isEmpty()) return Double.NaN;
                // a slab's top, a fence's, a full block's
                y = floor.getY() + Math.min(1.5, shape.max(Direction.Axis.Y));
            }
            AABB box = body.getDimensions(Pose.STANDING).makeBoundingBox(x + 0.5, y + 1.0E-3, z + 0.5);
            if (!l.noCollision(body, box) || l.containsAnyLiquid(box)) return Double.NaN;
            return y + 1.0E-3;
        }

        @Override
        public boolean water(int x, int top, int z) {
            if (top <= l.getMinBuildHeight() || top >= l.getMaxBuildHeight() - 2) return false;
            BlockPos surface = new BlockPos(x, top - 1, z);
            if (!l.getFluidState(surface).is(FluidTags.WATER)) return false;
            BlockPos over = surface.above();
            return l.getBlockState(over).getCollisionShape(l, over).isEmpty() && l.getFluidState(over).isEmpty()
                    && l.getBlockState(over.above()).getCollisionShape(l, over.above()).isEmpty();
        }
    }
}
