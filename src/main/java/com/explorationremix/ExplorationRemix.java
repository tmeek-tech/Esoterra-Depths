package com.explorationremix;

import com.explorationremix.config.ERClientConfig;
import com.explorationremix.config.ERConfig;
import com.explorationremix.devtools.DevAutoRun;
import com.explorationremix.devtools.RemixCommands;
import com.explorationremix.registry.ERBiomeModifiers;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.registry.ERItems;
import com.explorationremix.registry.EREntities;
import com.explorationremix.registry.ERParticles;
import com.explorationremix.registry.ERRecipes;
import com.explorationremix.registry.ERRemaps;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.registry.ERWorldgen;
import com.explorationremix.rune.RuneConfig;
import com.explorationremix.rune.RuneRegistry;
import com.explorationremix.rune.net.RuneNet;
import com.explorationremix.combat.swing.SwingNet;
import com.explorationremix.combat.foes.FoeNet;
import com.explorationremix.world.eruption.Blast;
import com.explorationremix.world.eruption.Eruptions;
import com.explorationremix.world.gen.DeepWorldInstaller;
import com.explorationremix.world.lava.Falling;
import com.explorationremix.world.lava.LavaChunk;
import com.explorationremix.world.lava.LavaFlood;
import com.explorationremix.world.lava.LavaNet;
import com.explorationremix.world.quake.Quakes;
import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Esoterra: Depths (Exploration Remix until 0.36.6; the Java package keeps that name), milestone 1: the overworld's underground extended down through four deep cave layers, each
 * sealed off by an unbreakable band with natural gate passages through it.
 */
@Mod(ExplorationRemix.MOD_ID)
public final class ExplorationRemix {
    public static final String MOD_ID = "esoterra_depths";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ExplorationRemix() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        carryOldSettings();
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, ERConfig.SPEC, MOD_ID + "-world.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ERClientConfig.SPEC, MOD_ID + "-client.toml");
        com.explorationremix.registry.ERElements.init();
        com.explorationremix.registry.ERWetCaves.init();
        com.explorationremix.registry.ERSculkPlants.init();
        ERBlocks.BLOCKS.register(modBus);
        // the plain items hang off the same register, so their class has to be loaded before it goes to the bus
        ERItems.load();
        ERBlocks.ITEMS.register(modBus);
        ERBlocks.TABS.register(modBus);
        EREntities.ENTITIES.register(modBus);
        EREntities.BLOCK_ENTITIES.register(modBus);
        EREntities.MENUS.register(modBus);
        modBus.addListener(EREntities::onAttributes);
        ERWorldgen.FEATURES.register(modBus);
        // 0.38.7: the surface ruins' pockets
        com.explorationremix.registry.ERStructures.TYPES.register(modBus);
        com.explorationremix.registry.ERStructures.PIECES.register(modBus);
        com.explorationremix.registry.ERStructures.PLACEMENTS.register(modBus);
        // 0.28.7: vanilla's gold ores take this mod's name keys, Native Gold (NativeGoldFeature)
        modBus.addListener(com.explorationremix.world.feature.NativeGoldFeature::rename);
        // 0.36.1: Terrain Slabs lays the nether gravel slab on nether gravel's steps (NetherGravel)
        modBus.addListener(com.explorationremix.world.nether.NetherGravel::setup);
        ERWorldgen.PLACEMENT_TYPES.register(modBus);
        ERWorldgen.STATE_PROVIDERS.register(modBus);
        ERWorldgen.HEIGHT_PROVIDERS.register(modBus);
        ERWorldgen.TREE_DECORATORS.register(modBus);
        ERBiomeModifiers.SERIALIZERS.register(modBus);
        // the biome overhaul's sub-biomes (0.39.8): data/<namespace>/esoterra_depths/sub_biome/<name>.json
        modBus.addListener((net.minecraftforge.registries.DataPackRegistryEvent.NewRegistry e) ->
                e.dataPackRegistry(com.explorationremix.world.surface.SubBiomeCodec.REGISTRY, com.explorationremix.world.surface.SubBiomeCodec.CODEC));
        // which land lies where (0.46.0): data/<namespace>/esoterra_depths/land_layout/overworld.json
        modBus.addListener((net.minecraftforge.registries.DataPackRegistryEvent.NewRegistry e) ->
                e.dataPackRegistry(com.explorationremix.world.surface.LandLayoutCodec.REGISTRY, com.explorationremix.world.surface.LandLayoutCodec.CODEC));
        ERSounds.SOUNDS.register(modBus);
        ERParticles.PARTICLES.register(modBus);
        // 0.29.0: plating a piece of armor at a smithing table (plating.PlatingRecipe)
        ERRecipes.SERIALIZERS.register(modBus);
        MinecraftForge.EVENT_BUS.register(DeepWorldInstaller.class);
        MinecraftForge.EVENT_BUS.register(com.explorationremix.world.surface.BiomeLooksModifier.class);
        MinecraftForge.EVENT_BUS.register(com.explorationremix.world.surface.land.LandBefore.class);
        MinecraftForge.EVENT_BUS.register(RemixCommands.class);
        MinecraftForge.EVENT_BUS.register(ERRemaps.class);
        // The Basalt Galleries' lava cycle: its per-chunk record, the server side and the channel to the clients.
        modBus.addListener(LavaChunk::register);
        MinecraftForge.EVENT_BUS.register(LavaFlood.class);
        // 0.9.0: the quakes' placement and break listeners (climb answers, toppleAtOnce)
        MinecraftForge.EVENT_BUS.register(Quakes.class);
        MinecraftForge.EVENT_BUS.register(Falling.class);
        // the eruptions' bombs, let go and discarded before the server's last save, and their blasts' handler
        MinecraftForge.EVENT_BUS.register(Eruptions.class);
        MinecraftForge.EVENT_BUS.register(Blast.class);
        LavaNet.register();
        // Runes (0.10.0): the rune items, the blocks and entities runes make, the rune screen; the server's rune settings
        // (sent to each client that joins); the runes' channel
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, RuneConfig.SPEC, MOD_ID + "-runes.toml");
        RuneRegistry.register(modBus);
        RuneNet.register();
        // 0.12.0: the timed swings' channel (the swinger's game times them; the server checks and deals the hits)
        SwingNet.register();
        // 0.23.8: the fights' channel (vanilla hostiles' moves, posed by each game; a player's health coming back)
        FoeNet.register();
        // 2026-12-03: a dead player's body (entity.body): made at the death, told by each game where its ragdoll came to rest
        MinecraftForge.EVENT_BUS.register(com.explorationremix.entity.body.BodyDeaths.class);
        com.explorationremix.entity.body.BodyNet.register();
        if (DevAutoRun.enabled()) MinecraftForge.EVENT_BUS.register(DevAutoRun.class);
        // the test rig's quick worlds: a new world's spawn where the test looks (esoterra_depths.dev.spawnAt)
        if (com.explorationremix.devtools.DevSpawn.enabled()) MinecraftForge.EVENT_BUS.register(com.explorationremix.devtools.DevSpawn.class);
    }

    /** The mod's id until 0.36.6, when Exploration Remix became Esoterra: Depths. */
    static final String OLD_ID = "explorationremix";

    /**
     * Carries the settings files Exploration Remix left in the config folder over to this mod's names (0.36.6), once:
     * {@code explorationremix-world.toml} and {@code explorationremix-client.toml} are moved to
     * {@code esoterra_depths-world.toml} and {@code esoterra_depths-client.toml}, any old ids in them renamed too, so a
     * pack keeps its settings. Nothing happens where the new file is there already. (The rune settings live in each
     * world's own serverconfig folder and start over in a new world.)
     */
    static void carryOldSettings() {
        Path dir = FMLPaths.CONFIGDIR.get();
        for (String kind : new String[]{"world", "client"}) {
            Path old = dir.resolve(OLD_ID + "-" + kind + ".toml"), now = dir.resolve(MOD_ID + "-" + kind + ".toml");
            if (!Files.isRegularFile(old) || Files.exists(now)) continue;
            try {
                String text = Files.readString(old, StandardCharsets.UTF_8).replace(OLD_ID + ":", MOD_ID + ":");
                Files.writeString(now, text, StandardCharsets.UTF_8);
                Files.delete(old);
                LOGGER.info("Carried the settings in {} over to {} (Exploration Remix is now Esoterra: Depths)",
                        old.getFileName(), now.getFileName());
            } catch (IOException e) {
                LOGGER.warn("Could not carry the settings in {} over to {}: {}", old, now, e.toString());
            }
        }
    }
}
