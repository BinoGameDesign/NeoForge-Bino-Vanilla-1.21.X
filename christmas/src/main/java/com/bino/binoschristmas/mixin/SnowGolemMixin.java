package com.bino.binoschristmas.mixin;

import com.bino.binoschristmas.golem.GolemDuck;
import com.bino.binoschristmas.golem.Release;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.animal.SnowGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Um byte a mais nos dados sincronizados do Golem de Neve (dormindo, sentinela, vila...).
// O jogo manda sozinho para quem ve o golem, inclusive quando ele aparece na tela.
// Ataque: a bola do jogo so sai no ponto de soltar da animacao throw (Release).
@Mixin(SnowGolem.class)
public abstract class SnowGolemMixin implements GolemDuck {
    @Unique
    private static final EntityDataAccessor<Byte> BINOS_STATE = SynchedEntityData.defineId(SnowGolem.class, EntityDataSerializers.BYTE);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void binos$define(SynchedEntityData.Builder b, CallbackInfo ci) { b.define(BINOS_STATE, (byte) 0); }

    @Override public byte binos$state() { return ((SnowGolem) (Object) this).getEntityData().get(BINOS_STATE); }
    @Override public void binos$setState(byte s) { ((SnowGolem) (Object) this).getEntityData().set(BINOS_STATE, s); }

    @Inject(method = "performRangedAttack", at = @At("HEAD"), cancellable = true)
    private void binos$holdBall(LivingEntity target, float power, CallbackInfo ci) {
        if (Release.releasing) return;
        ci.cancel();
        SnowGolem g = (SnowGolem) (Object) this;
        Release.later(g, () -> { if (target.isAlive()) g.performRangedAttack(target, power); });
    }
}
