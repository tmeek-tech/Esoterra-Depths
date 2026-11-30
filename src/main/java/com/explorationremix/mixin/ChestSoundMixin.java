package com.explorationremix.mixin;

import com.explorationremix.block.StoneChestBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A chest plays its opening and closing sounds from {@code ChestBlockEntity.playSound}, naming vanilla's wooden ones:
 * a stone chest (0.30.0) plays its own there instead, the grind of its lid ({@link StoneChestBlock#playSound}).
 */
@Mixin(ChestBlockEntity.class)
public abstract class ChestSoundMixin {
    @Inject(method = "playSound", at = @At("HEAD"), cancellable = true)
    private static void er$stoneChestSound(Level level, BlockPos pos, BlockState state, SoundEvent sound, CallbackInfo ci) {
        if (state.getBlock() instanceof StoneChestBlock) {
            StoneChestBlock.playSound(level, pos, state, sound != SoundEvents.CHEST_CLOSE);
            ci.cancel();
        }
    }
}
