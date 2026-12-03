package com.explorationremix.rune.loot;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.rune.effect.RuneFx;
import com.explorationremix.rune.item.RuneItem;
import com.explorationremix.rune.stone.FreedRune;
import com.explorationremix.rune.stone.RuneLaunch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * A rune a creature drops as it dies flies out of it the way a broken rune stone's do (0.34.2, Taran: "When a mob drops
 * a rune, have it fly out in a satisfying way like breaking a rune block."; card picks: into your pack, a burst like a
 * stone's, as it dies, every rune a mob drops). Whatever put the rune among its drops (its loot table, a layer's collect
 * rune from {@link LayerDrops}, one it picked up), it is taken out of them: the body bursts with light, a glassy chime
 * ringing out ({@link RuneFx#bodyBurst}), and the rune comes up out of it, a little towards whoever killed it, hangs
 * there a moment, glowing, then streaks to them and into their pack ({@link FreedRune#fromBody}). A body's runes come
 * out side by side and fly a beat apart, each a note higher.
 *
 * <p>Only a player's kill (their blow, their arrow, their tamed wolf's): with no player to fly to (or a machine's fake
 * one) the runes stay among the drops, lying by the body as before. A player's own death is left alone.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID)
public final class FreedDrops {
    private FreedDrops() {}

    /** Runes sent out of bodies, and runes from bodies caught, since the game started (for /depths runestones). */
    public static final AtomicLong FREED = new AtomicLong(), CAUGHT = new AtomicLong();

    /** Last, after every other handler has added its drops (the layer's collect rune among them). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void drops(LivingDropsEvent e) {
        if (!(e.getEntity() instanceof Mob dead) || !(dead.level() instanceof ServerLevel l)) return;
        List<ItemEntity> runes = new ArrayList<>();
        for (ItemEntity item : e.getDrops()) {
            if (item.getItem().getItem() instanceof RuneItem) runes.add(item);
        }
        if (runes.isEmpty()) return;
        ServerPlayer killer = killer(dead, e.getSource());
        if (killer == null) return;
        e.getDrops().removeAll(runes);
        AABB box = dead.getBoundingBox();
        Vec3 at = box.getCenter();
        double rise = room(l, dead, at, RuneLaunch.rise(box.getYsize()));
        RuneFx.bodyBurst(l, at, killer.getEyePosition().subtract(at), (float) box.getXsize(), (float) box.getYsize(), dead.getId());
        UUID id = dead.getUUID();
        long key = id.getMostSignificantBits() ^ id.getLeastSignificantBits();
        for (int i = 0; i < runes.size(); i++) FreedRune.fromBody(l, at, rise, killer, runes.get(i).getItem(), i, runes.size(), key);
        FREED.addAndGet(runes.size());
    }

    /** The player who killed {@code dead}: the one whose blow (or arrow) it was, else the last one to hurt it. */
    @Nullable
    static ServerPlayer killer(LivingEntity dead, DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer p && !(p instanceof FakePlayer)) return p;
        if (dead.getKillCredit() instanceof ServerPlayer p && !(p instanceof FakePlayer)) return p;
        return null;
    }

    /** How far a rune can rise out of the body's middle {@code at} before the ceiling over it: {@code rise} if open. */
    static double room(ServerLevel l, Mob dead, Vec3 at, double rise) {
        Vec3 top = at.add(0.0, rise + RuneLaunch.CLEAR, 0.0);
        BlockHitResult hit = l.clip(new ClipContext(at, top, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, dead));
        return hit.getType() == HitResult.Type.MISS ? rise : RuneLaunch.under(rise, hit.getLocation().y - at.y);
    }
}
