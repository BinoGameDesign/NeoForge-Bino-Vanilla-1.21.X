package com.bino.binosnatural.mixin.client;

import com.bino.binosnatural.client.OceanClient;
import com.bino.binosnatural.ocean.Waves;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// "Estou dentro da agua?" pela onda e nao pelo bloco: dentro da crista (acima dos blocos) a camera ve como embaixo
// d'agua; no vale (ainda dentro do bloco de agua do jogo, mas acima da onda) ve como fora. Muda a nevoa e a cor.
@Mixin(Camera.class)
public abstract class CameraWaveMixin {
    @Shadow public abstract Vec3 getPosition();

    @Inject(method = "getFluidInCamera", at = @At("RETURN"), cancellable = true)
    private void binosnatural$waveFluid(CallbackInfoReturnable<FogType> cir) {
        // (03/12) com shaderpack a agua do jogo continua la: o "embaixo d'agua" e' o do jogo (senao o shaderpack
        // pintava tudo de azul forte com a camera na crista, acima da agua de verdade)
        if (!OceanClient.drawing || OceanClient.iris) return;
        FogType f = cir.getReturnValue();
        if (f != FogType.NONE && f != FogType.WATER) return;
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        Vec3 p = getPosition();
        int sea = level.getSeaLevel();
        if (p.y < sea - 3 || p.y > sea + 6) return;
        double s = Waves.surface(level, p.x, p.z, OceanClient.pt);
        if (Double.isNaN(s)) return;
        if (p.y < s - 0.02) { if (f == FogType.NONE) cir.setReturnValue(FogType.WATER); }
        else if (f == FogType.WATER && p.y > sea - 2) cir.setReturnValue(FogType.NONE);
    }
}
