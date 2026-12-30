package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.block.Neon;
import com.explorationremix.block.NeonBlock;
import com.explorationremix.client.model.Geometry;
import com.explorationremix.client.model.TubeWormsModel;
import com.explorationremix.client.render.ChimneyLurkerRenderer;
import com.explorationremix.client.render.BatColonyRenderer;
import com.explorationremix.client.render.FireflyLight;
import com.explorationremix.client.render.FireflySwarmRenderer;
import com.explorationremix.client.render.GiantSkeinRenderer;
import com.explorationremix.client.render.LavaBombRenderer;
import com.explorationremix.client.render.MossbackRenderer;
import com.explorationremix.client.render.SkeinRenderer;
import com.explorationremix.client.render.StiltMantisRenderer;
import com.explorationremix.client.render.StoneChestRenderer;
import com.explorationremix.client.render.TubeWormsRenderer;
import com.explorationremix.client.undead.UndeadModels;
import com.explorationremix.client.undead.UndeadRenderers;
import com.explorationremix.creature.LurkerSpineItem;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.registry.EREntities;
import com.explorationremix.registry.ERParticles;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.RegistryObject;

/** Client-only setup on the mod bus. */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        // A neon block's item shows the colour it places (NeonBlock.neon: its BlockStateTag's) through its model's
        // overrides on esoterra_depths:neon (tools/gen_data.py): 0 magenta, 1/3 violet, 2/3 lime, 1 light blue.
        // 2026-12-03: a dead player's body is drawn by its ragdoll in this game (client.ragdoll.PlayerBodies)
        com.explorationremix.entity.body.PlayerBody.client = com.explorationremix.client.ragdoll.PlayerBodies.HOOKS;
        // 0.38.1: creatures too far from the camera to be seen skip their client ticks (creature.FarSight)
        com.explorationremix.creature.FarSight.eye = () -> {
            net.minecraft.client.Camera camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
            return camera.isInitialized() ? camera.getPosition() : null;
        };
        // 0.38.9: with Distant Horizons the deep layers' far land is drawn a layer at a time, caves open, and the cave
        // fog carries on into it (client.dh.DhLink); without it nothing of Distant Horizons is loaded
        if (net.minecraftforge.fml.ModList.get().isLoaded("distanthorizons")) {
            event.enqueueWork(com.explorationremix.client.dh.DhLink::start);
        }
        event.enqueueWork(() -> {
            // its six rows of nine open as a big chest does
            net.minecraft.client.gui.screens.MenuScreens.<net.minecraft.world.inventory.ChestMenu, net.minecraft.client.gui.screens.inventory.ContainerScreen>register(
                    EREntities.BODY_MENU.get(), net.minecraft.client.gui.screens.inventory.ContainerScreen::new);
            // 0.20.6: the tube worms' block entities are made on this thread, and only here
            TubeWormsClient.init();
            ResourceLocation neon = new ResourceLocation(ExplorationRemix.MOD_ID, "neon");
            ItemPropertyFunction colour = (stack, level, entity, seed) -> NeonBlock.neon(stack).ordinal() / (float) (Neon.values().length - 1);
            for (RegistryObject<Item> item : ERBlocks.ITEMS.getEntries()) {
                // the neon blocks, and since 0.20.2 the vent field's neon plants
                if (item.get() instanceof BlockItem b && b.getBlock().defaultBlockState().hasProperty(NeonBlock.NEON)) ItemProperties.register(b, neon, colour);
            }
            // 0.29.1: a Chimney Spider Spine in its spider's colour (LurkerSpineItem): 0 a plain spine, then a quarter a
            // colour, 1/4 magenta to 1 light blue
            ItemProperties.register(EREntities.CHIMNEY_LURKER_FANG.get(), neon, (stack, level, entity, seed) -> {
                Neon n = LurkerSpineItem.colour(stack);
                return n == null ? 0.0F : (n.ordinal() + 1) / (float) Neon.values().length;
            });
        });
    }

    /**
     * 0.39.4: the mod's changes to vanilla's own assets (vanilla's lily pad's looks and item, tools/lily_pads.py) are a
     * built-in resource pack, always on and fixed on top: in Taran's pack the mods' resources load under vanilla's, so
     * the same files in the jar's assets/minecraft lost to vanilla's and the lily pads stayed vanilla's, grey.
     */
    @SubscribeEvent
    public static void packs(net.minecraftforge.event.AddPackFindersEvent event) {
        if (event.getPackType() != net.minecraft.server.packs.PackType.CLIENT_RESOURCES) return;
        java.nio.file.Path root = net.minecraftforge.fml.ModList.get().getModFileById(ExplorationRemix.MOD_ID).getFile()
                .findResource("resourcepacks", "looks");
        String id = ExplorationRemix.MOD_ID + "_looks";
        net.minecraft.server.packs.repository.Pack.ResourcesSupplier resources =
                name -> new net.minecraft.server.packs.PathPackResources(name, root, true);
        net.minecraft.server.packs.repository.Pack.Info info = net.minecraft.server.packs.repository.Pack.readPackInfo(id, resources);
        if (info == null) {
            ExplorationRemix.LOGGER.warn("Esoterra: Depths' looks pack is missing from the jar ({})", root);
            return;
        }
        net.minecraft.server.packs.repository.Pack pack = net.minecraft.server.packs.repository.Pack.create(id,
                net.minecraft.network.chat.Component.literal("Esoterra: Depths looks"), true, resources, info,
                net.minecraft.server.packs.PackType.CLIENT_RESOURCES, net.minecraft.server.packs.repository.Pack.Position.TOP, true,
                net.minecraft.server.packs.repository.PackSource.BUILT_IN);
        event.addRepositorySource(consumer -> consumer.accept(pack));
    }

    /**
     * 0.39.2: vanilla's lily pad is drawn in its own greens (tools/lily_pads.py) instead of a grey the game tints, so
     * neither its item nor its crumbs are tinted any more.
     */
    @SubscribeEvent
    public static void itemColours(net.minecraftforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> -1, net.minecraft.world.item.Items.LILY_PAD);
    }

    @SubscribeEvent
    public static void blockColours(net.minecraftforge.client.event.RegisterColorHandlersEvent.Block event) {
        // 0.43.3: dimmer on the cypress swamps' black water, in their own greens on any other
        event.register((state, level, pos, tint) -> level != null && pos != null
                ? dimmed(net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level, pos), 108) : -1,
                net.minecraft.world.level.block.Blocks.LILY_PAD, ERBlocks.BIG_LILY_PAD.get());
        // 0.39.9 (biome overhaul, Phase 2): birch leaves coloured by place (LeafTints), and with them Immersive
        // Weathering's birch leaf piles, which take the leaves' colour where they lie
        event.register((state, level, pos, tint) -> level != null && pos != null ? level.getBlockTint(pos, LeafTints.BIRCH)
                : net.minecraft.world.level.FoliageColor.getBirchColor(), net.minecraft.world.level.block.Blocks.BIRCH_LEAVES);
        event.register((state, level, pos, tint) -> level != null && pos != null ? level.getBlockTint(pos, LeafTints.SPRUCE)
                : net.minecraft.world.level.FoliageColor.getEvergreenColor(), net.minecraft.world.level.block.Blocks.SPRUCE_LEAVES);
        // 0.40.0: oak and dark oak leaves in the biome's foliage colour as vanilla, shaded crown by crown in the temperate
        // woods (LeafTints.FOLIAGE); their leaf piles follow them as the birch's do
        event.register((state, level, pos, tint) -> level != null && pos != null ? level.getBlockTint(pos, LeafTints.FOLIAGE)
                : net.minecraft.world.level.FoliageColor.getDefaultColor(), net.minecraft.world.level.block.Blocks.OAK_LEAVES,
                net.minecraft.world.level.block.Blocks.DARK_OAK_LEAVES);
        // Date palms use jungle leaves. Keep the normal biome colour outside dry lands. (0.46.2: and the mangroves')
        event.register((state, level, pos, tint) -> level != null && pos != null ? level.getBlockTint(pos, LeafTints.HOT)
                : net.minecraft.world.level.FoliageColor.getDefaultColor(), net.minecraft.world.level.block.Blocks.ACACIA_LEAVES,
                net.minecraft.world.level.block.Blocks.JUNGLE_LEAVES, net.minecraft.world.level.block.Blocks.MANGROVE_LEAVES);
        // the clover's leaves in the grass's green, its white heads as drawn
        event.register((state, level, pos, tint) -> tint != 0 ? -1 : level != null && pos != null
                ? net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(level, pos)
                : net.minecraft.world.level.GrassColor.getDefaultColor(), ERBlocks.CLOVER.get());
        // 0.43.3: the wet lands' plants in the greens they are drawn in, dimmer where the land's grass is dark, or their
        // bright blades would shine out of the gloom under the cypresses
        event.register((state, level, pos, tint) -> level != null && pos != null
                ? dimmed(net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(level, pos), 150) : -1,
                ERBlocks.DUCKWEED.get(), ERBlocks.CATTAILS.get(), ERBlocks.SEDGE.get(), ERBlocks.TALL_SEDGE.get(), ERBlocks.TREE_FERN.get());
        // 0.44.1: the fan palm, drawn in the oases' silvery green, takes the green of the jungles it grows in too
        event.register((state, level, pos, tint) -> {
            if (level == null || pos == null) return -1;
            int land = net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(level, pos);
            return greened(land, 0.18F, 0.32F, 0.88F, land);
        }, ERBlocks.FAN_PALM.get());
        // 0.49.3: the water running down the wet caves' walls, paler than what it runs into, as a thin film of it is
        event.register((state, level, pos, tint) -> level == null || pos == null ? 0xFFD6E4F2
                : paler(net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level, pos), 0.62F),
                com.explorationremix.registry.ERWetCaves.TRICKLE.get());
        // 0.44.2: the olive weeping ivy hangs a deep green in the lush caves under the jungles, olive in the Root Vaults
        event.register((state, level, pos, tint) -> level == null || pos == null ? -1
                : greened(net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(level, pos), 0.26F, 0.31F, 1, 0x86FFD8),
                ERBlocks.WEEPING_IVY.get(), ERBlocks.WEEPING_IVY_PLANT.get());
    }

    /**
     * A grey to draw a plant with where the land's grass or water is {@code land}: white where that is at least as light as
     * {@code full}, out of 255, and down to half on dark ones.
     */
    static int dimmed(int land, float full) {
        float light = (0.299F * (land >> 16 & 255) + 0.587F * (land >> 8 & 255) + 0.114F * (land & 255)) / full;
        int grey = (int) (255 * Math.max(0.5F, Math.min(1, light)));
        return 0xFF000000 | grey << 16 | grey << 8 | grey;
    }

    /** A colour part of the way to white. */
    static int paler(int colour, float share) {
        int r = colour >> 16 & 255, g = colour >> 8 & 255, b = colour & 255;
        return 0xFF000000 | (int) (r + (255 - r) * share) << 16 | (int) (g + (255 - g) * share) << 8 | (int) (b + (255 - b) * share);
    }

    /**
     * What to tint a plant with that is greener where the land is: nothing (white) over grass as dry as {@code from}, and
     * {@code share} of the way to {@code green} over grass as green as {@code to} (how far its green stands over its red
     * and blue: the deserts' under 0, the Root Vaults' .25, the lush caves' .32, the jungles' .39).
     */
    static int greened(int land, float from, float to, float share, int green) {
        int r = land >> 16 & 255, g = land >> 8 & 255, b = land & 255;
        float t = Math.max(0, Math.min(1, ((g - Math.max(r, b)) / 255F - from) / (to - from))) * share;
        return 0xFF000000 | (int) (255 - (255 - (green >> 16 & 255)) * t) << 16 | (int) (255 - (255 - (green >> 8 & 255)) * t) << 8
                | (int) (255 - (255 - (green & 255)) * t);
    }

    /**
     * 0.39.9: the colour resolver for birch leaves by place (LeafTints), blended across biomes as grass is; 0.40.0 the
     * oak and dark oak leaves' (their shades crown by crown).
     */
    @SubscribeEvent
    public static void colourResolvers(net.minecraftforge.client.event.RegisterColorHandlersEvent.ColorResolvers event) {
        event.register(LeafTints.BIRCH);
        event.register(LeafTints.SPRUCE);
        event.register(LeafTints.FOLIAGE);
        event.register(LeafTints.HOT);
    }

    /** 0.39.9: the leaf tints' colours (assets/esoterra_depths/leaf_tints.json), read with the other resources. */
    @SubscribeEvent
    public static void reloadListeners(net.minecraftforge.client.event.RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(LeafTints.INSTANCE);
    }

    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) {
        // 0.26.1: the fireflies' light, added softly against the water without a shader pack
        FireflyLight.register(event);
        // 0.46.2: the swamps' mist, which the game's own particle shader cut off along an edge
        SwampMist.register(event);
    }

    @SubscribeEvent
    public static void particles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ERParticles.STEAM.get(), CaveParticles.Steam.Provider::new);
        event.registerSpriteSet(ERParticles.EMBER.get(), CaveParticles.Ember.Provider::new);
        event.registerSpriteSet(ERParticles.POLLEN.get(), CaveParticles.Pollen.Provider::new);
        event.registerSpriteSet(ERParticles.VOLCANIC_SMOKE.get(), CaveParticles.VolcanicSmoke.Provider::new);
        // 0.9.0: the quakes' grit
        event.registerSpriteSet(ERParticles.GRIT.get(), CaveParticles.Grit.Provider::new);
        // 0.9.0: the eruptions' lava spatter
        event.registerSpriteSet(ERParticles.LAVA_SPATTER.get(), CaveParticles.Spatter.Provider::new);
        // 0.9.0 (pack look fixes): the fountain's lava gobs, the fire at the mouth, the plume's dark ash, the blasts' ash
        // and the crashes' rock dust
        event.registerSpriteSet(ERParticles.LAVA_GOB.get(), CaveParticles.LavaGob.Provider::new);
        event.registerSpriteSet(ERParticles.FIREBALL.get(), CaveParticles.Fireball.Provider::new);
        event.registerSpriteSet(ERParticles.ERUPTION_ASH.get(), CaveParticles.EruptionAsh.Provider::new);
        event.registerSpriteSet(ERParticles.BLAST_ASH.get(), CaveParticles.Dust.BlastProvider::new);
        event.registerSpriteSet(ERParticles.ROCK_DUST.get(), CaveParticles.Dust.RockProvider::new);
        // 0.9.0 (eruption effects, round 2): the blasts' flash and the vents' glow, and the rubble's chunks
        event.registerSpriteSet(ERParticles.FLASH.get(), CaveParticles.Flash.Provider::new);
        event.registerSpriteSet(ERParticles.RUBBLE.get(), CaveParticles.Rubble.Provider::new);
        // 0.20.2: the spores off the Deep Gardens' grass and small mushrooms
        event.registerSpriteSet(ERParticles.SPORE.get(), CaveParticles.Spore.Provider::new);
        // 0.31.0: the spores drifting down from under the jellyfish caps
        event.registerSpriteSet(ERParticles.CAP_SPORE.get(), CaveParticles.CapSpore.Provider::new);
        // 0.47.0: light catching on the element caves' crystals
        event.registerSpriteSet(ERParticles.GLINT.get(), CaveParticles.Glint.Provider::new);
        // 0.49.3: the drops falling in the caves under swamps and along rivers
        event.registerSpriteSet(ERParticles.CAVE_DRIP.get(), CaveDrips.Drop.Provider::new);
        event.registerSpriteSet(ERParticles.DRIP_RING.get(), CaveDrips.Ring.Provider::new);
        event.registerSpriteSet(ERParticles.DRIP_BEAD.get(), CaveDrips.Bead.Provider::new);
        // 0.39.9: wisteria's petals, drifting as a cherry's do
        event.registerSpriteSet(ERParticles.WISTERIA_PETALS.get(), WisteriaPetals.Provider::new);
        event.registerSpriteSet(ERParticles.WHITE_WISTERIA_PETALS.get(), WisteriaPetals.Provider::new);
        // 0.43.3: the mist over the cypress swamps' water
        event.registerSpriteSet(ERParticles.SWAMP_MIST.get(), SwampMist.Provider::new);
        event.registerSpriteSet(ERParticles.FEN_FIREFLY.get(), FenFireflies.Provider::new);
    }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        // (the Mossback needs none: since 0.15.0 its shape is rigged to its body, see MossbackModel)
        // the Skein: its loose pieces (head, plates, tail), drawn along its trail
        event.registerLayerDefinition(SkeinRenderer.LAYER, () -> Geometry.load("skein"));
        // 0.18.8: the giant Skein of the Deep Blue Rift, drawn the same way
        event.registerLayerDefinition(GiantSkeinRenderer.LAYER, () -> Geometry.load("giant_skein"));
        // the zombies' and skeletons' shapes for their looks: the left limbs on faces of their own, an outer layer
        event.registerLayerDefinition(UndeadModels.ZOMBIE, UndeadModels::zombie);
        event.registerLayerDefinition(UndeadModels.SKELETON, UndeadModels::skeleton);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EREntities.MOSSBACK.get(), MossbackRenderer::new);
        // 2026-12-03: a dead player's body, drawn as its player (or bones) posed by its ragdoll
        event.registerEntityRenderer(EREntities.PLAYER_BODY.get(), com.explorationremix.client.ragdoll.PlayerBodyRenderer::new);
        // the blue fireflies: points of light drawn round the swarm's centre (no model)
        event.registerEntityRenderer(EREntities.FIREFLY_SWARM.get(), FireflySwarmRenderer::new);
        // 0.25.3: the Cave Bats, each colony's bats drawn round its centre (no model: creature.bat.BatShape)
        event.registerEntityRenderer(EREntities.BAT_COLONY.get(), BatColonyRenderer::new);
        // the Skein
        event.registerEntityRenderer(EREntities.SKEIN.get(), SkeinRenderer::new);
        // 0.18.8: the giant Skein
        event.registerEntityRenderer(EREntities.GIANT_SKEIN.get(), GiantSkeinRenderer::new);
        // 0.20.0: the stilt mantis of the Deep Gardens
        event.registerEntityRenderer(EREntities.STILT_MANTIS.get(), StiltMantisRenderer::new);
        // 0.21.0: the chimney lurker of the Deep Gardens' vents
        event.registerEntityRenderer(EREntities.CHIMNEY_LURKER.get(), ChimneyLurkerRenderer::new);
        // 0.23.7: the ember urchin of the Wasteland
        event.registerEntityRenderer(EREntities.EMBER_URCHIN.get(), com.explorationremix.client.render.EmberUrchinRenderer::new);
        // the zombies and skeletons, each in its own look (client.undead.UndeadLooks): in place of vanilla's renderers
        event.registerEntityRenderer(EntityType.ZOMBIE, UndeadRenderers.Zombies::new);
        event.registerEntityRenderer(EntityType.SKELETON, UndeadRenderers.Skeletons::new);
        // 0.9.0: the eruptions' lava bombs, a spinning glowing block of magma in a halo
        event.registerEntityRenderer(EREntities.LAVA_BOMB.get(), LavaBombRenderer::new);
        // 2026-12-01: the ground heaving round an axe's slam, its floor's blocks drawn lifted
        event.registerEntityRenderer(EREntities.GROUND_HEAVE.get(), com.explorationremix.client.render.GroundHeaveRenderer::new);
        // 0.20.6: the tube worms' plumes, moving
        event.registerBlockEntityRenderer(EREntities.TUBE_WORMS_TILE.get(), TubeWormsRenderer::new);
        // 0.30.0: the stone chest, its lid sliding back
        event.registerBlockEntityRenderer(EREntities.STONE_CHEST_TILE.get(), StoneChestRenderer::new);
    }

    /** 0.30.0: the stone chest's boxes and lids, which no blockstate names, baked for its renderer. */
    @SubscribeEvent
    public static void extraModels(ModelEvent.RegisterAdditional event) {
        StoneChestRenderer.extraModels().forEach(event::register);
    }

    /** 0.20.6: the tube worms' blockstate models leave their plumes out where they are drawn moving. */
    @SubscribeEvent
    public static void models(ModelEvent.ModifyBakingResult event) {
        TubeWormsModel.wrap(event);
        TubeWormsRenderer.bakes++;
    }
}
