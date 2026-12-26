package com.bino.binosnatural.mixin;

import com.bino.binosnatural.NaturalConfig;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.WaterFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Agua corrente em cima de agua parada continua andando (26/12): o jogo trata a fonte de baixo como um buraco e para ali.
@Mixin(FlowingFluid.class)
public abstract class OverflowMixin {
    @WrapOperation(method = "spread", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FlowingFluid;isWaterHole(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean binosnatural$overWater(FlowingFluid self, BlockGetter level, Fluid fluid, BlockPos pos, BlockState state, BlockPos below, BlockState belowState, Operation<Boolean> original) {
        if (self instanceof WaterFluid && belowState.getFluidState().isSource() && NaturalConfig.overflow()) return false;
        return original.call(self, level, fluid, pos, state, below, belowState);
    }
}
