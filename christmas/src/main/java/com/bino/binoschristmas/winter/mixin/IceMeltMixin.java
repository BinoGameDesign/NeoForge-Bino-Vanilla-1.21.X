package com.bino.binoschristmas.winter.mixin;

import com.bino.binoschristmas.winter.ColdSnap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Depois da onda de frio: o gelo ao ar livre (agua que congelou), num bioma que normalmente nao e frio, derrete aos poucos
@Mixin(IceBlock.class)
public abstract class IceMeltMixin {
    @Shadow protected abstract void melt(BlockState state, Level level, BlockPos pos);

    @Inject(method = "randomTick", at = @At("TAIL"))
    private void binosWinter$melt(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (random.nextInt(4) != 0 || level.getBlockState(pos) != state || !ColdSnap.meltsHere(level, pos)) return;
        melt(state, level, pos);
    }
}
