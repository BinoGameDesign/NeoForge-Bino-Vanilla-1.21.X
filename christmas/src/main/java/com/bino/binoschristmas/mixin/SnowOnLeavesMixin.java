package com.bino.binoschristmas.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// (14/12, pedido do Bino) Neve nao fica em cima das folhas: elas congelam (FrostModel) em vez de ganhar camada de neve.
// Vale para a neve que cai, a do mapa novo e a colocada a mao. Neve que ja estava em cima some quando o bloco atualiza.
@Mixin(SnowLayerBlock.class)
public class SnowOnLeavesMixin {
    @Inject(method = "canSurvive", at = @At("HEAD"), cancellable = true)
    private void binoschristmas$noSnowOnLeaves(BlockState state, LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (level.getBlockState(pos.below()).getBlock() instanceof LeavesBlock) cir.setReturnValue(false);
    }
}
