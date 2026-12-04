package com.bino.binoschristmas.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Tirolesa: zera o contador de "tempo no ar" do servidor (senao ele expulsa o jogador por voar)
@Mixin(ServerGamePacketListenerImpl.class)
public interface ServerGamePacketListenerAccessor {
    @Accessor("aboveGroundTickCount")
    void binoschristmas$setAboveGroundTickCount(int v);

    // treno voando com o Rudolph: o mesmo contador, mas o de veiculos
    @Accessor("aboveGroundVehicleTickCount")
    void binoschristmas$setAboveGroundVehicleTickCount(int v);
}
