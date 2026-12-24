package com.bino.binosnatural.mixin.client;

import com.bino.binosnatural.client.foliage.Foliage;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Explosao deita a grama em volta (so a copia do cliente: num mundo de um jogador a do servidor passa aqui tambem)
@Mixin(Explosion.class)
public class ExplosionFoliageMixin {
    @Shadow @Final private Level level;
    @Shadow @Final private float radius;

    @Inject(method = "finalizeExplosion", at = @At("HEAD"))
    private void binosnatural$blast(boolean particles, CallbackInfo ci) {
        if (level.isClientSide) Foliage.blast(((Explosion) (Object) this).center(), radius);
    }
}
