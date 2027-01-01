package com.explorationremix.registry;

import com.explorationremix.ExplorationRemix;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.MissingMappingsEvent;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Worlds made with older versions hold blocks and items the mod no longer has. 0.4.0's frost ferns and icicles were
 * replaced by Immersive Weathering's in 0.4.1: the frost ferns turn into Immersive Weathering's frosty ferns; the tall
 * ones and the icicles (whose shapes do not carry over) go quietly. Items in chests and inventories become Immersive
 * Weathering's. Since 0.4.2 the silver wall fern has no item of its own: the silver fern's item places it. In 0.19.6
 * (Deep Gardens round 3) the vents turned to vanilla blackstone, so vent rock and live vent rock become blackstone, and
 * the spire tip was renamed vent beads (its colour carries over: the blockstate keeps its neon property). In round 4
 * (0.19.9) den fissure, vent glow and throat vein left the game for vent beads, which take their places in the same
 * colour. The deep Frost Fern Grotto's glow ice (0.20.1) left in 0.20.7 (Taran: "Remove glow ice"): it turns into the
 * packed ice it was set in. In 0.20.9, when each cave layer got its own ambience, the Upper Caves' old loop and the Deep
 * Gardens' hot springs left with their sounds: a world keeps nothing of a sound, so every sound event of the mod's that a
 * world remembers and the mod no longer has goes quietly, with no error in the log. In 0.22.4 the Basalt Galleries'
 * invisible lava glow left (Taran: "remove the invisible light sources"): it goes quietly, and a chunk that held it reads
 * air there (a block a chunk names that the game no longer has loads as air). In 0.26.2 the old Deep Gardens' plants,
 * Lantern Lake's and the Ember Gardens', which no world has grown since the vent field (0.18.10), left (Taran: "Can you
 * remove the Deep Gardens plants that aren't used anymore?"): they and their items go quietly, but for the three that
 * grew under water, which leave their water behind. In 0.27.0 the Barrier rune left (Taran: "get rid of the barrier
 * rune"): a Barrier rune carried or stored becomes a Cleave rune (one already set in a sword reads as Cleave,
 * RuneId.byId), and a wall of its rune glass still standing when the world was saved goes quietly. In 0.27.2 the Blue
 * Reaches' crystals turned sapphire, in amethyst's sizes (Taran: "Can you make the asurine geode sapphire instead and
 * have all the crystals in this mod look like recolored amethyst?"): an asurine crystal becomes a sapphire cluster, an
 * asurine bud a small sapphire bud (each the same size as before, and facing and wet as it was) and asurine crust
 * sapphire crust, on the faces it covered. In 0.28.5 the crust left (Taran's pick on the crust card: "Remove the
 * crust"): sapphire crust, and the asurine crust of a world older still, go quietly, blocks and items, leaving the bare
 * rock it lay on. In 0.27.5 the Hollow Choir left the game (Taran: "Can you remove the Hollow
 * Chior? It's honestly the least exciting part of the mod"): its blocks (the reliquary in an ancient city, the arena's
 * key sockets and braziers, its sprouts, the trophy bell), its items (the keys, the bell, a brazier taken home, its
 * spawn egg) and the creature itself go quietly. Each block stood on a floor, so it leaves nothing hanging; an arena
 * already dug into an old world stays as a bowl of deepslate with nothing in it, and a Choir saved mid-fight is not
 * loaded again. In 0.28.8 the blocks no world grows any more left (Taran: "Can you delete sage bushes, grotto ivy, and
 * anything else that's not used anymore?"): grotto ivy, which Immersive Weathering's ivy replaced in the caves in 0.14.0,
 * becomes that ivy on the same faces of the rock, block and item; the sage bush (gone from the halls since 0.14.0) and
 * the cinder chain (gone from the Galleries' climbs since 0.8.0) go quietly. A cinder chain hung only from the rock or
 * the chain above it, so a whole chain goes at once and nothing is left hanging. In 0.32.4 the Mossback dens lost their
 * bone heaps, bone scraps, shed skins, spore stalks and claw marks for a few vanilla bone blocks (Taran: "In Mossback dens
 * can you remove the bone piles, the bone scraps, the shed skin, the spore stalks, and the claw marks? Scatter a few
 * bone blocks instead."): in a den already made they go quietly, blocks and items, and the nest's moss stays as it
 * was. Each lay on a floor or a wall, so nothing is left hanging. In 0.48.7
 * shingle left (Taran: "Can you replace shingle with gravel everywhere and remove shingle from the game?"): it turns into
 * vanilla's gravel, and its slab into Terrain Slabs' gravel slab, blocks and items (gravel where that mod is not in).
 * In 0.51.3 the river caves of 0.49.3 lost their marble and the water running down their walls (Taran: "Can you get rid of
 * the flowing water and river marble"): in a cave already made the marble turns into the stone it was laid in place of, blocks
 * and items, and the water on its walls goes quietly.
 */
public final class ERRemaps {
    private ERRemaps() {}

    private static final String IW = "immersive_weathering:";
    /** Old block -> its replacement, or "" to drop it. */
    private static final String BEADS = ExplorationRemix.MOD_ID + ":vent_beads";
    private static final String SAPPHIRE_CLUSTER = ExplorationRemix.MOD_ID + ":sapphire_cluster";
    private static final String SMALL_SAPPHIRE_BUD = ExplorationRemix.MOD_ID + ":small_sapphire_bud";
    // Surface reeds used the same parts and waterlogged property as cattails. Keep both on upgrade.
    private static final String CATTAILS = ExplorationRemix.MOD_ID + ":cattails";
    private static final String GRAVEL = "minecraft:gravel", GRAVEL_SLAB = "terrain_slabs:gravel_slab";
    private static final String STONE = "minecraft:stone";
    private static final Map<String, String> BLOCKS = Map.ofEntries(
            Map.entry("pale_river_marble", STONE), Map.entry("river_marble", STONE), Map.entry("dark_river_marble", STONE),
            Map.entry("trickle", ""),
            Map.entry("reeds", CATTAILS),
            Map.entry("frost_fern", IW + "frosty_fern"), Map.entry("tall_frost_fern", ""), Map.entry("icicle", ""),
            Map.entry("icicle_plant", ""),
            Map.entry("vent_rock", "minecraft:blackstone"), Map.entry("live_vent_rock", "minecraft:blackstone"),
            Map.entry("spire_tip", BEADS),
            Map.entry("den_fissure", BEADS), Map.entry("vent_glow", BEADS), Map.entry("throat_vein", BEADS),
            Map.entry("glow_ice", "minecraft:packed_ice"), Map.entry("glow", ""), Map.entry("rune_barrier", ""),
            Map.entry("asurine_crystal", SAPPHIRE_CLUSTER), Map.entry("asurine_bud", SMALL_SAPPHIRE_BUD),
            Map.entry("asurine_crust", ""), Map.entry("sapphire_crust", ""),
            Map.entry("grotto_ivy", IW + "ivy"), Map.entry("sage_bush", ""), Map.entry("cinder_chain", ""),
            Map.entry("shingle", GRAVEL), Map.entry("shingle_slab", GRAVEL_SLAB));
    private static final Map<String, String> ITEMS = Map.ofEntries(
            Map.entry("pale_river_marble", STONE), Map.entry("river_marble", STONE), Map.entry("dark_river_marble", STONE),
            Map.entry("reeds", CATTAILS),
            Map.entry("frost_fern", IW + "frosty_fern"), Map.entry("tall_frost_fern", IW + "frosty_fern"),
            Map.entry("icicle", IW + "icicle"), Map.entry("silver_wall_fern", ExplorationRemix.MOD_ID + ":silver_fern"),
            Map.entry("vent_rock", "minecraft:blackstone"), Map.entry("live_vent_rock", "minecraft:blackstone"),
            Map.entry("spire_tip", BEADS),
            Map.entry("den_fissure", BEADS), Map.entry("vent_glow", BEADS), Map.entry("throat_vein", BEADS),
            Map.entry("glow_ice", "minecraft:packed_ice"), Map.entry("rune_barrier", ExplorationRemix.MOD_ID + ":rune_cleave"),
            Map.entry("asurine_crystal", SAPPHIRE_CLUSTER), Map.entry("asurine_bud", SMALL_SAPPHIRE_BUD),
            Map.entry("asurine_crust", ""), Map.entry("sapphire_crust", ""),
            Map.entry("grotto_ivy", IW + "ivy"), Map.entry("sage_bush", ""), Map.entry("cinder_chain", ""),
            Map.entry("shingle", GRAVEL), Map.entry("shingle_slab", GRAVEL_SLAB));
    /** 0.26.2: the old Deep Gardens' plants (and their vines' bodies), which go quietly. */
    private static final List<String> OLD_GARDENS_PLANTS = List.of("wisteria", "wisteria_plant", "pale_wisteria", "pale_wisteria_plant",
            "lantern_pod", "lavender_flower", "gold_flower", "wisteria_petals", "pale_coral", "lavender_coral", "pale_coral_fan",
            "orange_shelf_fungus", "ember_vines", "ember_vines_plant", "rose_tendrils", "rose_tendrils_plant", "ochre_grass", "lilac_plume",
            "lilac_waterweed", "lantern_weed", "ember_anemone");
    /** Of those, the ones that grew only under water: their blocks turn into the water they stood in. */
    private static final Set<String> UNDERWATER = Set.of("lilac_waterweed", "lantern_weed", "ember_anemone");
    /** 0.27.5: the Hollow Choir's blocks and items, which go quietly. */
    private static final Set<String> CHOIR_BLOCKS = Set.of("reliquary", "key_socket", "choir_brazier", "choir_sprout", "choir_bell");
    private static final Set<String> CHOIR_ITEMS = Set.of("choir_key", "choir_bell", "choir_brazier", "hollow_choir_spawn_egg");
    /** 0.32.4: the Mossback dens' litter and marks, which go quietly. */
    private static final Set<String> DEN_LITTER = Set.of("bone_scraps", "bone_pile", "shed_skin", "spore_stalks", "frost_spore_stalks",
            "claw_marks");
    /** Creatures the mod no longer has: one saved in an old world is not loaded again. */
    private static final Set<String> OLD_ENTITIES = Set.of("hollow_choir");

    /** What an old block becomes: a block id, "" for nothing (air), or null when it is not one of the mod's old blocks. */
    static String blockTo(String path) {
        String to = BLOCKS.get(path);
        if (to == null && OLD_GARDENS_PLANTS.contains(path)) to = UNDERWATER.contains(path) ? "minecraft:water" : "";
        if (to == null && (CHOIR_BLOCKS.contains(path) || DEN_LITTER.contains(path))) to = "";
        return to;
    }

    /** What an old item becomes: an item id, "" for nothing, or null when it is not one of the mod's old items. */
    static String itemTo(String path) {
        String to = ITEMS.get(path);
        if (to == null && (OLD_GARDENS_PLANTS.contains(path) || CHOIR_ITEMS.contains(path) || DEN_LITTER.contains(path))) to = "";
        return to;
    }

    /** True when an old world's creature of this id is one the mod no longer has, which goes quietly. */
    static boolean entityGoes(String path) { return OLD_ENTITIES.contains(path); }

    @SubscribeEvent
    public static void remap(MissingMappingsEvent event) {
        for (MissingMappingsEvent.Mapping<Block> m : event.getMappings(ForgeRegistries.Keys.BLOCKS, ExplorationRemix.MOD_ID)) {
            String to = blockTo(m.getKey().getPath());
            if (to == null) continue;
            ResourceLocation id = to.isEmpty() ? null : new ResourceLocation(to);
            // no Terrain Slabs to have a gravel slab: gravel then
            if (to.equals(GRAVEL_SLAB) && !ForgeRegistries.BLOCKS.containsKey(id)) id = new ResourceLocation(GRAVEL);
            if (id != null && ForgeRegistries.BLOCKS.containsKey(id)) m.remap(ForgeRegistries.BLOCKS.getValue(id));
            else m.ignore();
        }
        for (MissingMappingsEvent.Mapping<Item> m : event.getMappings(ForgeRegistries.Keys.ITEMS, ExplorationRemix.MOD_ID)) {
            String to = itemTo(m.getKey().getPath());
            if (to == null) continue;
            ResourceLocation id = to.isEmpty() ? null : new ResourceLocation(to);
            // no Terrain Slabs to have a gravel slab: gravel then
            if (to.equals(GRAVEL_SLAB) && !ForgeRegistries.ITEMS.containsKey(id)) id = new ResourceLocation(GRAVEL);
            if (id != null && ForgeRegistries.ITEMS.containsKey(id)) m.remap(ForgeRegistries.ITEMS.getValue(id));
            else m.ignore();
        }
        for (MissingMappingsEvent.Mapping<SoundEvent> m : event.getMappings(ForgeRegistries.Keys.SOUND_EVENTS, ExplorationRemix.MOD_ID)) m.ignore();
        for (MissingMappingsEvent.Mapping<EntityType<?>> m : event.getMappings(ForgeRegistries.Keys.ENTITY_TYPES, ExplorationRemix.MOD_ID))
            if (entityGoes(m.getKey().getPath())) m.ignore();
    }
}
