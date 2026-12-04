package com.bino.binoschristmas.winter.mixin;

import com.bino.binoschristmas.winter.ColdSnap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Depois da onda de frio: a neve em camadas ao ar livre, num bioma que normalmente nao e frio, derrete aos poucos
@Mixin(SnowLayerBlock.class)
public abstract class SnowMeltMixin {
    @Inject(method = "randomTick", at = @At("TAIL"))
    private void binosWinter$melt(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (random.nextInt(3) != 0 || level.getBlockState(pos) != state || !ColdSnap.meltsHere(level, pos)) return;
        int layers = state.getValue(SnowLayerBlock.LAYERS);
        if (layers > 1) level.setBlock(pos, state.setValue(SnowLayerBlock.LAYERS, layers - 1), 2);
        else level.removeBlock(pos, false);
    }
}
