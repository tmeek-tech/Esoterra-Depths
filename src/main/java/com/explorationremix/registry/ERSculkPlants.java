package com.explorationremix.registry;

import com.explorationremix.block.CavePlantBlock;
import com.explorationremix.block.HangingVinesBlock;
import com.explorationremix.block.HangingVinesPlantBlock;
import com.explorationremix.block.HushLilyBlock;
import com.explorationremix.block.HushLilyBlockEntity;
import com.explorationremix.block.ShelfFungusBlock;
import com.explorationremix.block.TallFeelersBlock;
import com.explorationremix.block.TallFeelersPlantBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.registries.RegistryObject;

/**
 * The Deep Dark's plants (0.51.1, Taran: "Can you add some more sculk themed plants to give some more atmosphere to the
 * Deep Dark and Spires' ancient cities?"): six that grow where sculk lies ({@code world.feature.SculkGardens} plans it,
 * {@code tools/sculk_plants.py} draws them). A sound lights them as it passes ({@code client.SculkRipples}), and the lilies
 * fold at it.
 */
public final class ERSculkPlants {
    private ERSculkPlants() {}

    /** Ground cover: a sculk sensor's tendrils, thin and bowed over. Built over and dropped as grass is. */
    public static final RegistryObject<Block> SCULK_FEELERS = ERBlocks.block("sculk_feelers", () -> new CavePlantBlock(
            plant(MapColor.COLOR_BLACK, SoundType.SCULK_SENSOR).replaceable().offsetType(BlockBehaviour.OffsetType.XZ), Block.box(2, 0, 2, 14, 10, 14)));
    /** The same on stalks, their ends rolled up like a young fern's. */
    public static final RegistryObject<Block> TALL_SCULK_FEELERS = ERBlocks.block("tall_sculk_feelers", () -> new TallFeelersBlock(
            plant(MapColor.COLOR_BLACK, SoundType.SCULK_SENSOR).offsetType(BlockBehaviour.OffsetType.XZ), ERSculkPlants::stalks));
    public static final RegistryObject<Block> TALL_SCULK_FEELERS_PLANT = ERBlocks.BLOCKS.register("tall_sculk_feelers_plant", () -> new TallFeelersPlantBlock(
            plant(MapColor.COLOR_BLACK, SoundType.SCULK_SENSOR).offsetType(BlockBehaviour.OffsetType.XZ), ERSculkPlants::heads));
    /** Bone petals round a small light, folded shut by noise. */
    public static final RegistryObject<Block> HUSH_LILY = ERBlocks.block("hush_lily", () -> new HushLilyBlock(
            plant(MapColor.SAND, SoundType.SCULK_SHRIEKER), Block.box(2, 0, 2, 14, 15, 14)));
    /** A fern whose fronds are ribs. */
    public static final RegistryObject<Block> RIBFERN = ERBlocks.block("ribfern", () -> new CavePlantBlock(
            plant(MapColor.SAND, SoundType.SCULK_CATALYST), Block.box(1, 0, 1, 15, 14, 15)));
    /** Torn skin hanging in strands. Climbed as the caves' other hanging plants are. */
    public static final RegistryObject<Block> SCULK_SHROUD = ERBlocks.block("sculk_shroud", () -> new HangingVinesBlock(
            plant(MapColor.COLOR_BLACK, SoundType.SCULK_VEIN), ERSculkPlants::strands));
    public static final RegistryObject<Block> SCULK_SHROUD_PLANT = ERBlocks.BLOCKS.register("sculk_shroud_plant", () -> new HangingVinesPlantBlock(
            plant(MapColor.COLOR_BLACK, SoundType.SCULK_VEIN), ERSculkPlants::ends));
    /** Small cups on a wall, their hollows turned to the room. */
    public static final RegistryObject<Block> SCULK_EARS = ERBlocks.block("sculk_ears", () -> new ShelfFungusBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).noCollission().strength(0.2F).sound(SoundType.SCULK_VEIN)
                    .pushReaction(PushReaction.DESTROY), Block.box(1, 2, 12, 15, 15, 16)));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<HushLilyBlockEntity>> HUSH_LILY_TILE = EREntities.BLOCK_ENTITIES.register("hush_lily",
            () -> BlockEntityType.Builder.of(HushLilyBlockEntity::new, HUSH_LILY.get()).build(null));

    /** Loads the class, so that its blocks are there when the registry is built. */
    public static void init() {}

    private static BlockBehaviour.Properties plant(MapColor color, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(color).noCollission().instabreak().sound(sound).pushReaction(PushReaction.DESTROY);
    }

    private static Block stalks() { return TALL_SCULK_FEELERS_PLANT.get(); }

    private static Block heads() { return TALL_SCULK_FEELERS.get(); }

    private static Block strands() { return SCULK_SHROUD_PLANT.get(); }

    private static Block ends() { return SCULK_SHROUD.get(); }
}
