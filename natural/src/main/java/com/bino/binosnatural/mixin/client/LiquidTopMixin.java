package com.bino.binosnatural.mixin.client;

import com.bino.binosnatural.ocean.OceanColumn;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Sem Sodium: no mar aberto a face de cima da agua do jogo nao e' desenhada (o mar novo desenha no lugar).
@Mixin(LiquidBlockRenderer.class)
public abstract class LiquidTopMixin {
    @Inject(method = "isFaceOccludedByNeighbor", at = @At("HEAD"), cancellable = true)
    private static void binosnatural$hideSeaTop(BlockGetter level, BlockPos pos, Direction side, float height, BlockState neighbor,
                                               CallbackInfoReturnable<Boolean> cir) {
        if (side == Direction.UP && OceanColumn.hideTop(level, pos)) cir.setReturnValue(true);
    }
}
