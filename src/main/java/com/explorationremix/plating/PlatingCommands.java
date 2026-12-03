package com.explorationremix.plating;

import com.explorationremix.creature.GiantSkeinEntity;
import com.explorationremix.creature.MossbackEntity;
import com.explorationremix.creature.SkeinEntity;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /depths plating (0.29.0): {@code test} runs a smithing table and a grindstone through plating and taking it off, and
 * checks a full set (the player's armor is put back after); {@code near} lists the Mossbacks and Skeins about and
 * whom they are after.
 */
public final class PlatingCommands {
    private PlatingCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("plating")
                .then(Commands.literal("test").executes(PlatingCommands::test))
                .then(Commands.literal("near").executes(PlatingCommands::near));
    }

    private static int test(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        CommandSourceStack src = c.getSource();
        ServerPlayer player = src.getPlayerOrException();
        ContainerLevelAccess at = ContainerLevelAccess.create(player.level(), player.blockPosition());
        List<String> fails = new ArrayList<>();
        int[] checks = {0};
        Check check = (ok, what) -> {
            checks[0]++;
            if (!ok) fails.add(what);
        };

        // a smithing table: an enchanted chestplate and a Mossback Hide, no template
        ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
        chest.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 2);
        SmithingMenu smithing = new SmithingMenu(0, player.getInventory(), at);
        smithing.getSlot(1).set(chest.copy());
        check.that(smithing.getSlot(3).getItem().isEmpty(), "smithing: armor alone makes nothing");
        smithing.getSlot(2).set(new ItemStack(Plating.Kind.MOSSBACK.material(), 3));
        ItemStack out = smithing.getSlot(3).getItem();
        check.that(Plating.of(out) == Plating.Kind.MOSSBACK, "smithing: armor and a hide make Mossback plating");
        check.that(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.ALL_DAMAGE_PROTECTION, out) == 2, "smithing: the plated piece keeps its enchantment");
        check.that(out.is(Items.IRON_CHESTPLATE) && out.getCount() == 1, "smithing: the same piece, one of it");
        check.that(smithing.getSlot(3).mayPickup(player), "smithing: the plated piece can be taken");
        smithing.getSlot(3).onTake(player, out.copy());
        check.that(smithing.getSlot(1).getItem().isEmpty() && smithing.getSlot(2).getItem().getCount() == 2, "smithing: taking it uses the piece and one hide");
        smithing.getSlot(1).set(out.copy());
        check.that(smithing.getSlot(3).getItem().isEmpty(), "smithing: a hide on Mossback plating makes nothing");
        smithing.getSlot(2).set(new ItemStack(Plating.Kind.SKEIN.material()));
        check.that(Plating.of(smithing.getSlot(3).getItem()) == Plating.Kind.SKEIN, "smithing: a Skein Plate replates it");
        smithing.getSlot(0).set(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE));
        check.that(smithing.getSlot(3).getItem().isEmpty(), "smithing: not with a template in");
        smithing.getSlot(0).set(ItemStack.EMPTY);
        smithing.getSlot(1).set(new ItemStack(Items.DIAMOND_SWORD));
        check.that(smithing.getSlot(3).getItem().isEmpty(), "smithing: a sword takes no plating");
        check.that(!smithing.getSlot(1).mayPlace(new ItemStack(Items.STICK)), "smithing: the armor slot refuses a stick");
        check.that(smithing.getSlot(2).mayPlace(new ItemStack(Plating.Kind.SKEIN.material())), "smithing: the third slot takes a Skein Plate");

        // a grindstone: the plating comes off, nothing back, the enchantment stays
        GrindstoneMenu grind = new GrindstoneMenu(0, player.getInventory(), at);
        grind.getSlot(0).set(out.copy());
        ItemStack bare = grind.getSlot(2).getItem();
        check.that(!bare.isEmpty() && Plating.of(bare) == null, "grindstone: the plating comes off");
        check.that(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.ALL_DAMAGE_PROTECTION, bare) == 2, "grindstone: the enchantment stays");
        int xpBefore = player.totalExperience;
        grind.getSlot(2).onTake(player, bare.copy());
        check.that(grind.getSlot(0).getItem().isEmpty(), "grindstone: taking it uses the plated piece");
        check.that(player.totalExperience == xpBefore, "grindstone: no experience for it");
        grind.getSlot(0).set(bare.copy());
        check.that(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.ALL_DAMAGE_PROTECTION, grind.getSlot(2).getItem()) == 0,
                "grindstone: a bare piece is ground as vanilla grinds it");

        // a full set calms, a mixed one does not, a blow undoes it (the player's own armor put back after)
        ItemStack[] own = new ItemStack[4];
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        ItemStack[] set = {new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_LEGGINGS), new ItemStack(Items.IRON_BOOTS)};
        for (int i = 0; i < 4; i++) own[i] = player.getItemBySlot(slots[i]).copy();
        try {
            for (int i = 0; i < 4; i++) player.setItemSlot(slots[i], Plating.plated(set[i], Plating.Kind.MOSSBACK));
            Grudge g = new Grudge();
            check.that(Plating.fullSet(player) == Plating.Kind.MOSSBACK, "set: four Mossback pieces are a full set");
            check.that(Plating.calms(player, Plating.Kind.MOSSBACK, g) && !Plating.calms(player, Plating.Kind.SKEIN, g), "set: it calms Mossbacks, not Skeins");
            g.struck(player.getUUID(), player.level().getGameTime());
            check.that(!Plating.calms(player, Plating.Kind.MOSSBACK, g), "set: not one it was struck by");
            player.setItemSlot(EquipmentSlot.FEET, Plating.plated(set[3], Plating.Kind.SKEIN));
            check.that(Plating.fullSet(player) == null, "set: mixed plating is no set");
            player.setItemSlot(EquipmentSlot.FEET, set[3].copy());
            check.that(Plating.fullSet(player) == null, "set: three pieces are no set");
        } finally {
            for (int i = 0; i < 4; i++) player.setItemSlot(slots[i], own[i]);
        }

        int n = checks[0], passed = n - fails.size();
        for (String f : fails) src.sendFailure(Component.literal("FAIL " + f));
        src.sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "plating test: %d/%d passed", passed, n)), false);
        return fails.isEmpty() ? 1 : 0;
    }

    @FunctionalInterface
    private interface Check {
        void that(boolean ok, String what);
    }

    private static int near(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        CommandSourceStack src = c.getSource();
        ServerPlayer player = src.getPlayerOrException();
        AABB box = player.getBoundingBox().inflate(32.0);
        StringBuilder b = new StringBuilder("set " + (Plating.fullSet(player) == null ? "none" : Plating.fullSet(player).id));
        for (Mob m : player.level().getEntitiesOfClass(Mob.class, box,
                e -> e instanceof MossbackEntity || e instanceof SkeinEntity || e instanceof GiantSkeinEntity)) {
            LivingEntity t = m.getTarget();
            b.append(String.format(Locale.ROOT, "; %s %.1f off, after %s", m.getType().toShortString(), m.distanceTo(player),
                    t == null ? "nothing" : t == player ? "you" : t.getType().toShortString()));
        }
        src.sendSuccess(() -> Component.literal(b.toString()), false);
        return 1;
    }
}
