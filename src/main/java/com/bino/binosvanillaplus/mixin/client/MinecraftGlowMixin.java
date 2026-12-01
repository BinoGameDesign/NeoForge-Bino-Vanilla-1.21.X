package com.bino.binosvanillaplus.mixin.client;

import com.bino.binosvanillaplus.client.lookat.LookAtTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Painel "olhando para": a entidade que se esta olhando ganha a silhueta brilhando (branca: sem time a cor e' branco).
@Mixin(Minecraft.class)
public abstract class MinecraftGlowMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true, require = 0)
    private void binos$lookGlow(Entity e, CallbackInfoReturnable<Boolean> cir) {
        if (e != null && e == LookAtTarget.glow) cir.setReturnValue(true);
    }
}
