package com.bino.binosnatural.mixin;

import com.bino.binosnatural.water.Currents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.WaterFluid;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Agua parada de riacho ou de rio ganha direcao (26/12). Vale para o empurrao e para o desenho, com e sem Sodium.
@Mixin(FlowingFluid.class)
public abstract class CurrentMixin {
    @Inject(method = "getFlow", at = @At("HEAD"), cancellable = true)
    private void binosnatural$current(BlockGetter level, BlockPos pos, FluidState state, CallbackInfoReturnable<Vec3> cir) {
        if (!((Object) this instanceof WaterFluid) || !state.isSource()) return;
        Vec3 flow = Currents.at(level, pos);
        if (flow != null) cir.setReturnValue(flow);
    }
}
