package com.explorationremix.entity.body;

import com.explorationremix.config.ERConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A player's death leaves their body ({@link PlayerBody}, 2026-12-03): what they drop goes into it instead of onto the
 * ground, each thing in the place of the slot it came from. Late in each event, so another mod that takes a player's
 * drops for itself (a grave, a keep-items charm) has had its turn: if it cancelled them, no body is made.
 * <p>
 * The things dropped are the very stacks the inventory held (vanilla hands them to item entities as they are), so where
 * each came from is known by which stack it is: noted as the player dies, read as the drops are handed out.
 */
public final class BodyDeaths {
    private BodyDeaths() {}

    /** Each dying player's things as they lay in the inventory: the stack itself, to its slot (0 to 40). */
    private static final Map<UUID, IdentityHashMap<ItemStack, Integer>> HOMES = new HashMap<>();
    /** Experience a dying player's body keeps ({@code bodies.keepXp}), until the body is made. */
    private static final Map<UUID, Integer> XP = new HashMap<>();

    static boolean on() {
        try {
            return ERConfig.INSTANCE.bodiesEnabled.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }

    private static boolean keepXp() {
        try {
            return ERConfig.INSTANCE.bodyKeepXp.get();
        } catch (IllegalStateException notLoaded) {
            return false;
        }
    }

    private static boolean emptyStays() {
        try {
            return ERConfig.INSTANCE.bodyEmptyStays.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }

    /** Whether a body can lie where {@code p} died: not out of the world (a fall into the void takes all, as vanilla's does). */
    static boolean lies(ServerPlayer p) {
        return !p.isSpectator() && p.getY() >= p.level().getMinBuildHeight();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void dying(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !on()) return;
        Inventory inv = p.getInventory();
        IdentityHashMap<ItemStack, Integer> m = new IdentityHashMap<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty()) m.put(s, i);
        }
        HOMES.put(p.getUUID(), m);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void experience(LivingExperienceDropEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !on() || !keepXp() || !lies(p)) return;
        if (e.getDroppedExperience() <= 0) return;
        XP.merge(p.getUUID(), e.getDroppedExperience(), Integer::sum);
        e.setDroppedExperience(0);
    }

    @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true)
    public static void drops(LivingDropsEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        UUID id = p.getUUID();
        IdentityHashMap<ItemStack, Integer> homes = HOMES.remove(id);
        Integer xp = XP.remove(id);
        Collection<ItemEntity> drops = e.getDrops();
        if (e.isCanceled() || !on() || !lies(p) || (drops.isEmpty() && !emptyStays())) {
            if (xp != null && xp > 0 && p.level() instanceof ServerLevel sl) ExperienceOrb.award(sl, p.position(), xp);
            return;
        }
        PlayerBody body = PlayerBody.of(p);
        List<ItemEntity> left = new ArrayList<>();
        for (ItemEntity ie : drops) {
            ItemStack s = ie.getItem();
            Integer home = homes == null ? null : homes.get(s);
            if (!body.take(s, home == null ? -1 : home)) left.add(ie);
        }
        // whatever doesn't fit (more than fifty-four things: other mods' drops) falls as it would have
        drops.clear();
        drops.addAll(left);
        if (xp != null) body.keepXp(xp);
        p.level().addFreshEntity(body);
    }

    /** A player who left mid-death (or whose drops never came) leaves nothing noted. */
    @SubscribeEvent
    public static void left(PlayerEvent.PlayerLoggedOutEvent e) {
        HOMES.remove(e.getEntity().getUUID());
        XP.remove(e.getEntity().getUUID());
    }
}
