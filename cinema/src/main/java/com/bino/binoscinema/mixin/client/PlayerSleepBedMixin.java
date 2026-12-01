package com.bino.binoscinema.mixin.client;

import com.bino.binoscinema.client.cam.SleepVisual;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

// Fim da cena de dormir: enquanto o jogador local e' desenhado, a "cama onde dorme" e' a da cena (o desenho deita o
// modelo na direcao dela).
@Mixin(LivingEntity.class)
public abstract class PlayerSleepBedMixin {
    @Inject(method = "getSleepingPos", at = @At("HEAD"), cancellable = true, require = 0)
    private void binoscinema$bed(CallbackInfoReturnable<Optional<BlockPos>> cir) {
        if (SleepVisual.drawing && SleepVisual.bed() != null && (Object) this == net.minecraft.client.Minecraft.getInstance().player)
            cir.setReturnValue(Optional.of(SleepVisual.bed()));
    }
}
