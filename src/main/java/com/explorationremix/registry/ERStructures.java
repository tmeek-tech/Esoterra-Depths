package com.explorationremix.registry;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.structure.RuinPiece;
import com.explorationremix.world.structure.RuinPocketStructure;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * The mod's structures: the surface ruins' pockets (0.38.7, world.terrain.SurfaceRuins). Their structure, structure set
 * and biome tag are data (tools/surface_ruins.py).
 */
public final class ERStructures {
    public static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, ExplorationRemix.MOD_ID);
    public static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, ExplorationRemix.MOD_ID);

    private ERStructures() {}

    public static final RegistryObject<StructureType<RuinPocketStructure>> RUIN_POCKET = TYPES.register("ruin_pocket", () -> () -> RuinPocketStructure.CODEC);
    /** One ruin of a pocket, or one path between two. */
    public static final RegistryObject<StructurePieceType> RUIN = PIECES.register("ruin", () -> (StructurePieceType.ContextlessType) RuinPiece::new);
}
