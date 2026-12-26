package com.bino.binosnatural.mixin.client;

import com.bino.binosnatural.client.WaterColors;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.level.ColorResolver;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// a agua mistura as cores dos biomas numa faixa mais larga que a do jogo (o Sodium usa este mesmo campo)
@Mixin(BiomeColors.class)
public abstract class WaterBlendMixin {
    @Shadow @Final @Mutable public static ColorResolver WATER_COLOR_RESOLVER;

    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void binosnatural$blend(CallbackInfo ci) { WATER_COLOR_RESOLVER = WaterColors::blended; }
}
