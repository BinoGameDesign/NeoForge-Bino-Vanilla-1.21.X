package com.bino.binoschristmas.winter.mixin;

import com.bino.binoschristmas.winter.ColdSnap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Onda de frio: o bioma "nao esta quente o bastante para chover", entao o jogo neva, acumula neve e congela a agua
@Mixin(Biome.class)
public abstract class BiomeColdSnapMixin {
    @Inject(method = "warmEnoughToRain", at = @At("HEAD"), cancellable = true)
    private void binosWinter$coldSnap(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (ColdSnap.snowsIn((Biome) (Object) this)) cir.setReturnValue(false);
    }
}
