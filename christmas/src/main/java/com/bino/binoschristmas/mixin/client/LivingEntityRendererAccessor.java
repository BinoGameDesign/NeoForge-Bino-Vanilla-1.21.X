package com.bino.binoschristmas.mixin.client;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

// camadas do jogador (a da armadura), para vestir os bracos das redeas em 1a pessoa (SleighRider.drawArms)
@Mixin(LivingEntityRenderer.class)
public interface LivingEntityRendererAccessor {
    @Accessor("layers") List<RenderLayer<?, ?>> binoschristmas$layers();
}
