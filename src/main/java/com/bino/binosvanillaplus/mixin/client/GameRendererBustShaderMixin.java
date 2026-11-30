package com.bino.binosvanillaplus.mixin.client;

import com.bino.binosvanillaplus.client.hud.BinoHud;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Busto do HUD (30/11): enquanto ele e' desenhado (BinoHud.shading), os tipos de desenho de entidade/armadura/item
// usam o shader "bino_bust" (luz estilo shader, como o personagem do inventario). Fora disso, nada muda.
@Mixin(GameRenderer.class)
public abstract class GameRendererBustShaderMixin {
    private static void binos$swap(CallbackInfoReturnable<ShaderInstance> cir) {
        if (BinoHud.shading && BinoHud.bustShader != null) cir.setReturnValue(BinoHud.bustShader);
    }

    @Inject(method = "getRendertypeEntityCutoutNoCullShader", at = @At("HEAD"), cancellable = true, require = 0)
    private static void binos$cutoutNoCull(CallbackInfoReturnable<ShaderInstance> cir) { binos$swap(cir); }

    @Inject(method = "getRendertypeEntityCutoutShader", at = @At("HEAD"), cancellable = true, require = 0)
    private static void binos$cutout(CallbackInfoReturnable<ShaderInstance> cir) { binos$swap(cir); }

    @Inject(method = "getRendertypeEntitySolidShader", at = @At("HEAD"), cancellable = true, require = 0)
    private static void binos$solid(CallbackInfoReturnable<ShaderInstance> cir) { binos$swap(cir); }

    @Inject(method = "getRendertypeEntityTranslucentShader", at = @At("HEAD"), cancellable = true, require = 0)
    private static void binos$translucent(CallbackInfoReturnable<ShaderInstance> cir) { binos$swap(cir); }

    @Inject(method = "getRendertypeEntityTranslucentCullShader", at = @At("HEAD"), cancellable = true, require = 0)
    private static void binos$translucentCull(CallbackInfoReturnable<ShaderInstance> cir) { binos$swap(cir); }

    @Inject(method = "getRendertypeArmorCutoutNoCullShader", at = @At("HEAD"), cancellable = true, require = 0)
    private static void binos$armor(CallbackInfoReturnable<ShaderInstance> cir) { binos$swap(cir); }

    @Inject(method = "getRendertypeItemEntityTranslucentCullShader", at = @At("HEAD"), cancellable = true, require = 0)
    private static void binos$item(CallbackInfoReturnable<ShaderInstance> cir) { binos$swap(cir); }
}
