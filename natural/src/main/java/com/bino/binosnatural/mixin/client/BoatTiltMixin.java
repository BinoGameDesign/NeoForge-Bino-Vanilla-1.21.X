package com.bino.binosnatural.mixin.client;

import com.bino.binosnatural.NaturalConfig;
import com.bino.binosnatural.client.OceanClient;
import com.bino.binosnatural.ocean.Waves;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// O barco inclina com a onda (so desenho): a inclinacao vem da altura da onda na proa/popa e nos lados (1,2 bloco
// de cada lado, o que ja suaviza as ondas pequenas).
@Mixin(BoatRenderer.class)
public abstract class BoatTiltMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/vehicle/Boat;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
    private void binosnatural$tiltPush(Boat boat, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light, CallbackInfo ci) {
        ps.pushPose();
        if (!NaturalConfig.waves() || !NaturalConfig.physics()) return;
        Level level = boat.level();
        int sea = level.getSeaLevel();
        double x = boat.getX(), y = boat.getY(), z = boat.getZ();
        if (y < sea - 4 || y > sea + 6) return;
        float p = OceanClient.pt;
        double c = Waves.surface(level, x, z, p);
        if (Double.isNaN(c) || Math.abs(y + 0.12 - c) > 1.2) return;
        double d = 1.2;
        double hx = Waves.surface(level, x + d, z, p) - Waves.surface(level, x - d, z, p);
        double hz = Waves.surface(level, x, z + d, p) - Waves.surface(level, x, z - d, p);
        if (Double.isNaN(hx) || Double.isNaN(hz)) return;
        Vector3f n = new Vector3f((float) (-hx / (2 * d)), 1f, (float) (-hz / (2 * d))).normalize();
        ps.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), n));
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/vehicle/Boat;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("RETURN"))
    private void binosnatural$tiltPop(Boat boat, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light, CallbackInfo ci) {
        ps.popPose();
    }
}
