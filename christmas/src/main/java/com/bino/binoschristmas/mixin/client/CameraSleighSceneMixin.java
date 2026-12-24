package com.bino.binoschristmas.mixin.client;

import com.bino.binoschristmas.client.scene.BoardingCam;
import com.bino.binoschristmas.client.scene.SleighChestScene;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Camera da cena do bau do treno e da cinematica de entrada: depois que o jogo posiciona a camera normal, ela desliza
// ate o ponto da cena. Fora da cabeca a camera fica "solta" (detached) para o corpo do jogador aparecer.
// (24/12) prioridade 1050: depois do Movement (1000), que em 3a pessoa punha a camera de volta no ombro por cima da cena,
// e antes do Cinema+ (1100). Assim a cena sai da camera que o jogador usa (F5) e volta para ela.
@Mixin(value = Camera.class, priority = 1050)
public abstract class CameraSleighSceneMixin {
    @Shadow protected abstract void setPosition(Vec3 pos);
    @Shadow protected abstract void setRotation(float yRot, float xRot);
    @Shadow protected abstract void setRotation(float yRot, float xRot, float roll);
    @Shadow private boolean detached;

    @Inject(method = "setup", at = @At("TAIL"))
    private void binoschristmas$sleighScene(BlockGetter level, Entity entity, boolean detachedIn, boolean thirdPersonReverse,
                                            float partialTick, CallbackInfo ci) {
        Camera self = (Camera) (Object) this;
        // (24/12) 1a pessoa no treno: a camera vai com a cabeca (corpo inclinado na descida, nas curvas, no estalo)
        if (!detachedIn && !detached && entity instanceof net.minecraft.world.entity.player.Player p
                && p.getVehicle() instanceof com.bino.binoschristmas.sleigh.SleighEntity s && s.boarding(p, partialTick) >= 1)
            setPosition(self.getPosition().add(com.bino.binoschristmas.client.sleigh.SleighRider.eyeOffset(p, s, partialTick)));
        if (com.bino.binoschristmas.client.krampus.KrampusCinematic.active()) {   // (23/12) chegada e morte do Krampus
            var pose = com.bino.binoschristmas.client.krampus.KrampusCinematic.camera(self.getPosition(), self.getYRot(), self.getXRot(), partialTick);
            setRotation(pose.yaw(), pose.pitch(), pose.roll());
            setPosition(pose.pos());
            detached = binoschristmas$offEye(entity, partialTick);
        } else if (com.bino.binoschristmas.client.reindeer.RudolphCinematic.active()) {   // (23/12) cena de descoberta, camera do Blender
            var pose = com.bino.binoschristmas.client.reindeer.RudolphCinematic.camera(self.getPosition(), self.getYRot(), self.getXRot(), partialTick);
            setRotation(pose.yaw(), pose.pitch(), pose.roll());
            setPosition(pose.pos());
            detached = binoschristmas$offEye(entity, partialTick);
        } else if (SleighChestScene.active()) {
            SleighChestScene.Pose pose = SleighChestScene.override(self.getPosition(), self.getYRot(), self.getXRot(), partialTick);
            if (pose == null) return;
            setRotation(pose.yaw(), pose.pitch());
            setPosition(pose.pos());
        } else if (com.bino.binoschristmas.client.scene.FireplaceScene.active()) {   // (15/12) tela imersiva da lareira
            var pose = com.bino.binoschristmas.client.scene.FireplaceScene.override(self.getPosition(), self.getYRot(), self.getXRot(), partialTick);
            if (pose == null) return;
            setRotation(pose.yaw(), pose.pitch());
            setPosition(pose.pos());
        } else if (com.bino.binoschristmas.client.scene.LetterScene.active()) {   // (23/12) lendo a carta do Papai Noel
            var pose = com.bino.binoschristmas.client.scene.LetterScene.override(self.getPosition(), self.getYRot(), self.getXRot(), partialTick);
            if (pose == null) return;
            setRotation(pose.yaw(), pose.pitch());
            setPosition(pose.pos());
        } else if (BoardingCam.active()) {
            BoardingCam.Pose pose = BoardingCam.override(self.getPosition(), self.getYRot(), self.getXRot(), partialTick);
            if (pose == null) return;
            setRotation(pose.yaw(), pose.pitch());
            setPosition(pose.pos());
            detached = (detachedIn || BoardingCam.weight > 0.05) && binoschristmas$offEye(entity, partialTick);
        }
    }

    // perto dos olhos o corpo some: vindo da 3a pessoa a camera passa pela cabeca, que apareceria por dentro
    @Unique
    private boolean binoschristmas$offEye(Entity entity, float pt) {
        return entity.getEyePosition(pt).distanceToSqr(((Camera) (Object) this).getPosition()) > 0.5 * 0.5;
    }
}
