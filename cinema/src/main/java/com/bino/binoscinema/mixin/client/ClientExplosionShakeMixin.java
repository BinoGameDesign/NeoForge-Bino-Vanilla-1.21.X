package com.bino.binoscinema.mixin.client;

import com.bino.binoscinema.client.CameraFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// explosao perto: a camera treme (mais forte quanto maior e mais perto)
@Mixin(ClientPacketListener.class)
public abstract class ClientExplosionShakeMixin {
    @Inject(method = "handleExplosion", at = @At("TAIL"), require = 0)
    private void binoscinema$shake(ClientboundExplodePacket pkt, CallbackInfo ci) {
        var p = Minecraft.getInstance().player;
        if (p == null) return;
        double d = Math.sqrt(p.distanceToSqr(pkt.getX(), pkt.getY(), pkt.getZ()));
        float power = pkt.getPower();
        float t = (float) Math.max(0, (power * 4.0 - d) / (power * 4.0));
        if (t > 0) CameraFx.addTrauma(Math.min(1f, t * (0.4f + power * 0.1f)));
    }
}
