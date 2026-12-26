package com.bino.binosnatural.mixin.client;

import com.bino.binosnatural.client.WaterColors;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// a cor da agua de cada bioma, em cima e embaixo da superficie
@Mixin(Biome.class)
public abstract class BiomeWaterMixin {
    @Inject(method = "getWaterColor", at = @At("RETURN"), cancellable = true)
    private void binosnatural$water(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(WaterColors.of((Biome) (Object) this, cir.getReturnValueI()));
    }

    @Inject(method = "getWaterFogColor", at = @At("RETURN"), cancellable = true)
    private void binosnatural$waterFog(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(WaterColors.fogOf((Biome) (Object) this, cir.getReturnValueI()));
    }
}
