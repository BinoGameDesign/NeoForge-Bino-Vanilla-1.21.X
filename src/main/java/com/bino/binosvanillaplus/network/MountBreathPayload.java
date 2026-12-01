package com.bino.binosvanillaplus.network;

import com.bino.binosvanillaplus.BinosVanillaMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// servidor -> cliente: folego da montaria (0..1), cansada, galopando
public record MountBreathPayload(int entity, float breath, boolean tired, boolean gallop) implements CustomPacketPayload {
    public static final Type<MountBreathPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "mount_breath"));
    public static final StreamCodec<ByteBuf, MountBreathPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MountBreathPayload::entity,
            ByteBufCodecs.FLOAT, MountBreathPayload::breath,
            ByteBufCodecs.BOOL, MountBreathPayload::tired,
            ByteBufCodecs.BOOL, MountBreathPayload::gallop,
            MountBreathPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
