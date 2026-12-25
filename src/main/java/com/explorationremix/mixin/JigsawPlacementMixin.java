package com.explorationremix.mixin;

import com.explorationremix.world.structure.KeepOff;
import net.minecraft.core.Registry;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/**
 * A village's pieces find no room at a way into the caves (0.45.9, {@link KeepOff}). Where Lithostitched is installed, which Tectonic
 * needs, it places them instead of the game ({@link com.explorationremix.mixin.compat.LithostitchedJigsawMixin}).
 */
@Mixin(JigsawPlacement.class)
public abstract class JigsawPlacementMixin {
    @ModifyVariable(method = "addPieces(Lnet/minecraft/world/level/levelgen/RandomState;IZLnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;Lnet/minecraft/world/level/LevelHeightAccessor;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/Registry;Lnet/minecraft/world/level/levelgen/structure/PoolElementStructurePiece;Ljava/util/List;Lnet/minecraft/world/phys/shapes/VoxelShape;)V",
            at = @At("HEAD"), argsOnly = true, require = 0)
    private static VoxelShape er$room(VoxelShape free, RandomState noise, int depth, boolean expansion, ChunkGenerator generator, StructureTemplateManager templates,
                                      LevelHeightAccessor heights, RandomSource random, Registry<StructureTemplatePool> pools, PoolElementStructurePiece first,
                                      List<? super PoolElementStructurePiece> pieces, VoxelShape same) {
        return KeepOff.room(generator, noise, heights, first, free);
    }
}
