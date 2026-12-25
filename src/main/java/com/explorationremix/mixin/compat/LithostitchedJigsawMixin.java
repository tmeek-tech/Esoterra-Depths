package com.explorationremix.mixin.compat;

import com.explorationremix.world.structure.KeepOff;
import net.minecraft.core.Registry;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/**
 * Lithostitched, which Tectonic needs, puts villages together with a generator of its own instead of the game's (1.4.11), so their
 * pieces are kept off the ways into the caves there as well (0.45.9, {@link KeepOff}, {@link com.explorationremix.mixin.JigsawPlacementMixin}).
 */
@Pseudo
@Mixin(targets = "dev.worldgen.lithostitched.worldgen.structure.AlternateJigsawGenerator", remap = false)
public abstract class LithostitchedJigsawMixin {
    @ModifyVariable(method = "generate(Lnet/minecraft/world/level/levelgen/structure/Structure$GenerationContext;ZIZLnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;Lnet/minecraft/world/level/LevelHeightAccessor;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/Registry;Lnet/minecraft/world/level/levelgen/structure/PoolElementStructurePiece;Ljava/util/List;Lnet/minecraft/world/phys/shapes/VoxelShape;)V",
            at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private static VoxelShape er$room(VoxelShape free, Structure.GenerationContext ctx, boolean vanilla, int size, boolean expansion, ChunkGenerator generator,
                                      StructureTemplateManager templates, LevelHeightAccessor heights, RandomSource random, Registry<StructureTemplatePool> pools,
                                      PoolElementStructurePiece first, List<PoolElementStructurePiece> pieces, VoxelShape same) {
        return KeepOff.room(generator, ctx.randomState(), heights, first, free);
    }
}
