package com.explorationremix.mixin;

import com.explorationremix.devtools.DevSpawn;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * The start area's size for the test rig's quick worlds ({@link DevSpawn}): prepareLevels adds a start ticket of radius
 * 11 round the spawn and waits until 441 chunks tick. Both numbers come from DevSpawn, which gives vanilla's unless the
 * system property esoterra_depths.dev.spawnRadius is set.
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerDevSpawnMixin {
    @ModifyConstant(method = "prepareLevels", constant = @Constant(intValue = 11))
    private int er$startRadius(int radius) {
        return DevSpawn.radius(radius);
    }

    @ModifyConstant(method = "prepareLevels", constant = @Constant(intValue = 441))
    private int er$startChunks(int chunks) {
        return DevSpawn.chunks(chunks);
    }
}
