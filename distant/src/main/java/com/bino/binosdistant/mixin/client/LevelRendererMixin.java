package com.bino.binosdistant.mixin.client;

import com.bino.binosdistant.client.LodRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Entra entre as camadas do terreno. O Sodium troca o miolo deste metodo, mas a entrada continua a mesma.
@Mixin(value = LevelRenderer.class, priority = 1100)
public abstract class LevelRendererMixin {
    @Inject(method = "renderSectionLayer", at = @At("HEAD"))
    private void binosdistant$draw(RenderType layer, double x, double y, double z, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
        LodRenderer.beforeLayer(layer, view, projection);
    }
}
