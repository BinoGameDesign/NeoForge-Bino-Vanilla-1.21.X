package com.bino.binosvanillaplus.network;

import com.bino.binosvanillaplus.BinosVanillaMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// cliente -> servidor: montado, quer galopar (toque duplo no W) ou soltou
public record GallopPayload(boolean on) implements CustomPacketPayload {
    public static final Type<GallopPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "gallop"));
    public static final StreamCodec<ByteBuf, GallopPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, GallopPayload::on, GallopPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
