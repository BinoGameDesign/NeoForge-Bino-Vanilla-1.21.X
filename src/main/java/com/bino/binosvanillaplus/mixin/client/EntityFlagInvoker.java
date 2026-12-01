package com.bino.binosvanillaplus.mixin.client;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

// Busto 3D do HUD: desliga por um instante o "voando de elytra" do personagem enquanto o busto e' desenhado
// (senao o modelo deita/gira como no voo e o busto aparecia de cabeca para baixo).
@Mixin(Entity.class)
public interface EntityFlagInvoker {
    @Invoker("setSharedFlag")
    void binos$setSharedFlag(int flag, boolean value);
}
