package com.explorationremix.registry;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.structure.RuinPiece;
import com.explorationremix.world.structure.RuinPocketStructure;
import com.explorationremix.world.structure.RuinTownsPlacement;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * The mod's structures: the surface ruins' pockets (0.38.7, world.terrain.SurfaceRuins), since 0.39.1 the towns of
 * ruin sites joined by old roads, with their own placement. Their structure, structure set and biome tag are data
 * (tools/surface_ruins.py).
 */
public final class ERStructures {
    public static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, ExplorationRemix.MOD_ID);
    public static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, ExplorationRemix.MOD_ID);
    public static final DeferredRegister<StructurePlacementType<?>> PLACEMENTS = DeferredRegister.create(Registries.STRUCTURE_PLACEMENT,
            ExplorationRemix.MOD_ID);

    private ERStructures() {}

    public static final RegistryObject<StructureType<RuinPocketStructure>> RUIN_POCKET = TYPES.register("ruin_pocket", () -> () -> RuinPocketStructure.CODEC);
    /** Where the ruin sites' towns start (0.39.1): a site of linked towns to a cell (world.terrain.RuinTowns). */
    public static final RegistryObject<StructurePlacementType<RuinTownsPlacement>> RUIN_TOWNS = PLACEMENTS.register("ruin_towns",
            () -> () -> RuinTownsPlacement.CODEC);
    /** One ruin of a pocket, one path between two, or one piece of a road between towns. */
    public static final RegistryObject<StructurePieceType> RUIN = PIECES.register("ruin", () -> (StructurePieceType.ContextlessType) RuinPiece::new);
}
