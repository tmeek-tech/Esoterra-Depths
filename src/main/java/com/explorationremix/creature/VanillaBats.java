package com.explorationremix.creature;

import com.explorationremix.ExplorationRemix;
import com.mojang.brigadier.context.CommandContextBuilder;
import com.mojang.brigadier.context.ParsedArgument;
import net.minecraft.commands.CommandRuntimeException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * No vanilla bats at all (0.30.7; Taran, 2026-12-01: "Remove vanilla bats everywhere.", and in 0.32.0 the card "No, never
 * any vanilla bat"): the Cave Bats' colonies ({@link BatColony}) are the only bats in the game, in every layer and
 * dimension.
 *
 * <p>No biome lists vanilla's bat among its spawns any more: not the mod's own (tools/worldgen.py), nor any other mod's
 * or vanilla's, whose lists Forge's biome modifier no_vanilla_bats.json (tools/gen_data.py) empties of bats after every
 * mod has added its own. Here, whatever might still bring one is turned away: the natural spawner's and a spawner
 * block's checks, a bat anything makes (a structure, a spawner, an event, a spawn egg, a dispenser, a command), and any
 * vanilla bat at all as it comes into a level, made new or loaded with its part of the world, named or not. /summon
 * says so plainly, and the bat spawn egg is gone from the creative menu.
 *
 * <p>From 0.25.6 to 0.30.5 this held only in the Upper Caves (LoneBats, Taran's card "Colonies replace them"): the deep
 * layers' biomes listed bats in groups of 8, and the Blue Reaches, Deep Gardens and Wasteland were full of them. In
 * 0.30.7 a spawn egg or a command still made one, and named, leashed or kept bats from before stayed.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID)
public final class VanillaBats {
    private VanillaBats() {}

    /**
     * For {@code /depths bats homes}, since the game started: places looked at for a vanilla bat to come out by itself,
     * those of them vanilla's own rule (dark, under the sea's level) would have let one come out at, bats stopped as
     * something made them, and bats from before gone as they loaded.
     */
    public static long LOOKED, KEPT_OUT, STOPPED, CLEARED;

    /** What /summon minecraft:bat answers. */
    static final String NO_SUMMON = "No vanilla bats in this world: the Cave Bats' colonies are its only bats (/depths bats spawn sets one down).";

    @SubscribeEvent
    public static void onSpawnCheck(MobSpawnEvent.SpawnPlacementCheck e) {
        if (e.getEntityType() != EntityType.BAT) return;
        LOOKED++;
        if (e.getDefaultResult()) KEPT_OUT++;
        e.setResult(Event.Result.DENY);
    }

    @SubscribeEvent
    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn e) {
        if (e.getEntity().getType() != EntityType.BAT) return;
        e.setSpawnCancelled(true);
        STOPPED++;
    }

    /**
     * Any vanilla bat that still comes into a level goes: one a summon with data made (no spawn rules run for it), one from
     * before as its part of the world loads. One riding or carrying something (only a command can make that) comes in with
     * it and goes a tick later, so nothing is left keeping a seat for it.
     */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level) || e.getEntity().getType() != EntityType.BAT) return;
        Entity bat = e.getEntity();
        if (e.loadedFromDisk()) CLEARED++;
        else if (!(bat instanceof Mob m && m.isSpawnCancelled())) STOPPED++;
        if (bat.isPassenger() || bat.isVehicle()) {
            MinecraftServer server = level.getServer();
            server.tell(new TickTask(server.getTickCount(), () -> {
                bat.ejectPassengers();
                bat.stopRiding();
                bat.discard();
            }));
            return;
        }
        e.setCanceled(true);
    }

    /** /summon minecraft:bat (typed, in a command block, or after /execute ... run) fails with {@link #NO_SUMMON}. */
    @SubscribeEvent
    public static void onCommand(CommandEvent e) {
        for (CommandContextBuilder<CommandSourceStack> c = e.getParseResults().getContext(); c != null; c = c.getChild()) {
            if (c.getNodes().isEmpty() || !"summon".equals(c.getNodes().get(0).getNode().getName())) continue;
            ParsedArgument<CommandSourceStack, ?> what = c.getArguments().get("entity");
            if (what != null && what.getResult() instanceof Holder<?> h && h.value() == EntityType.BAT) {
                e.setCanceled(true);
                e.setException(new CommandRuntimeException(Component.literal(NO_SUMMON)));
                return;
            }
        }
    }

    /** A biome modifier that failed to load would leave bats in the spawn lists: say so in the log as the server starts. */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent e) {
        List<ResourceLocation> listing = biomesListing(e.getServer().registryAccess());
        if (!listing.isEmpty())
            ExplorationRemix.LOGGER.warn("[bats] vanilla's bat is still among the spawns of {} biomes, e.g. {}", listing.size(),
                    listing.subList(0, Math.min(5, listing.size())));
    }

    /** The server's biomes that list vanilla's bat among their spawns in any group, after every biome modifier. */
    public static List<ResourceLocation> biomesListing(RegistryAccess access) {
        Registry<Biome> biomes = access.registryOrThrow(Registries.BIOME);
        List<ResourceLocation> listing = new ArrayList<>();
        for (Biome b : biomes) {
            MobSpawnSettings spawns = b.getMobSettings();
            for (MobCategory c : MobCategory.values())
                if (spawns.getMobs(c).unwrap().stream().anyMatch(d -> d.type == EntityType.BAT)) {
                    listing.add(biomes.getKey(b));
                    break;
                }
        }
        return listing;
    }

    /** How many biomes the server has. */
    public static int biomeCount(RegistryAccess access) {
        return access.registryOrThrow(Registries.BIOME).size();
    }

    /** The bat spawn egg, which would make nothing, is left out of the creative menu's spawn eggs. */
    @Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Menu {
        private Menu() {}

        @SubscribeEvent
        public static void onTabContents(BuildCreativeModeTabContentsEvent e) {
            if (e.getTabKey() == CreativeModeTabs.SPAWN_EGGS) e.getEntries().remove(new ItemStack(Items.BAT_SPAWN_EGG));
        }
    }
}
