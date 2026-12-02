package com.bino.binosnatural.mixin.client;

import com.bino.binosnatural.ocean.OceanColumn;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Com Sodium (sem shaderpack): o mesmo do LiquidTopMixin, no desenho de agua do Sodium 0.6 (so o nome do metodo dele;
// se o Sodium nao estiver instalado este mixin e' ignorado).
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer", remap = false)
public abstract class SodiumFluidTopMixin {
    @Inject(method = "isFullBlockFluidOccluded", at = @At("HEAD"), cancellable = true, remap = false)
    private void binosnatural$hideSeaTop(BlockAndTintGetter world, BlockPos pos, Direction dir, BlockState blockState, FluidState fluid,
                                        CallbackInfoReturnable<Boolean> cir) {
        if (dir == Direction.UP && OceanColumn.hideTop(world, pos)) cir.setReturnValue(true);
    }
}
