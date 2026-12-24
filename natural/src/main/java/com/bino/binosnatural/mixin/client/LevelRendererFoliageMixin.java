package com.bino.binosnatural.mixin.client;

import com.bino.binosnatural.client.foliage.Foliage;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Folhagem: saber quando blocos ou luz mudam. Os 4 caminhos sao avisados porque o Sodium troca cada um deles por inteiro
// (no jogo sem Sodium um chama o outro; avisar duas vezes nao custa nada).
@Mixin(LevelRenderer.class)
public class LevelRendererFoliageMixin {
    @Inject(method = "allChanged()V", at = @At("HEAD"))
    private void binosnatural$all(CallbackInfo ci) { Foliage.reset(); }

    @Inject(method = "setBlocksDirty(IIIIII)V", at = @At("HEAD"))
    private void binosnatural$blocks(int x0, int y0, int z0, int x1, int y1, int z1, CallbackInfo ci) {
        Foliage.changed(x0 - 1, y0 - 1, z0 - 1, x1 + 1, y1 + 1, z1 + 1);
    }

    @Inject(method = "setBlockDirty(Lnet/minecraft/core/BlockPos;Z)V", at = @At("HEAD"))
    private void binosnatural$block(BlockPos p, boolean now, CallbackInfo ci) {
        Foliage.changed(p.getX() - 1, p.getY() - 1, p.getZ() - 1, p.getX() + 1, p.getY() + 1, p.getZ() + 1);
    }

    @Inject(method = "setSectionDirtyWithNeighbors(III)V", at = @At("HEAD"))
    private void binosnatural$around(int x, int y, int z, CallbackInfo ci) {
        Foliage.changed((x - 1) << 4, (y - 1) << 4, (z - 1) << 4, (x + 1 << 4) + 15, (y + 1 << 4) + 15, (z + 1 << 4) + 15);
    }

    @Inject(method = "setSectionDirty(IIIZ)V", at = @At("HEAD"))
    private void binosnatural$section(int x, int y, int z, boolean now, CallbackInfo ci) {
        Foliage.changed(x << 4, y << 4, z << 4, (x << 4) + 15, (y << 4) + 15, (z << 4) + 15);
    }
}
