package com.bino.binoscinema.mixin.client;

import com.bino.binoscinema.client.cam.CamPose;
import com.bino.binoscinema.client.cam.CineCam;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Cameras de cinema (30/11): no fim do Camera.setup (depois do jogo e do Movement), se uma cena esta rodando, a camera
// vai para onde a cena manda e se solta do jogador (o corpo dele aparece).
@Mixin(value = Camera.class, priority = 1100)
public abstract class CinemaCameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setPosition(Vec3 pos);
    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"))
    private void binoscinema$cine(BlockGetter level, Entity entity, boolean det, boolean reverse, float pt, CallbackInfo ci) {
        CamPose p = CineCam.apply((Camera) (Object) this, pt);
        if (p == null || !p.override) return;
        setPosition(new Vec3(p.x, p.y, p.z));
        setRotation(p.yaw, p.pitch);
        // (01/12) so solta (mostra o corpo) quando a camera ja saiu da cabeca: perto dos olhos aparecia o "quadro bugado"
        // de dentro da cabeca no comeco/fim das cenas
        this.detached = entity == null || entity.getEyePosition(pt).distanceToSqr(p.x, p.y, p.z) > 0.5 * 0.5;
    }
}
