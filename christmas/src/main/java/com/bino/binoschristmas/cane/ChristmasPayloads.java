package com.bino.binoschristmas.cane;

import com.bino.binoschristmas.BinosChristmas;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

// Mensagens do Christmas+ entre cliente e servidor
public final class ChristmasPayloads {
    private ChristmasPayloads() {}

    // cliente -> servidor: jogou a bola de biscoito no ponto (x, y, z)
    public record CaneThrow(double x, double y, double z) implements CustomPacketPayload {
        public static final Type<CaneThrow> TYPE = new Type<>(BinosChristmas.id("cane_throw"));
        public static final StreamCodec<FriendlyByteBuf, CaneThrow> CODEC = StreamCodec.of(
                (b, m) -> { b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); },
                b -> new CaneThrow(b.readDouble(), b.readDouble(), b.readDouble()));
        @Override public Type<CaneThrow> type() { return TYPE; }
    }

    // servidor -> clientes: a entidade virou biscoito por N ticks (0 = voltou ao normal)
    public record GingerSync(int id, int ticks) implements CustomPacketPayload {
        public static final Type<GingerSync> TYPE = new Type<>(BinosChristmas.id("ginger_sync"));
        public static final StreamCodec<ByteBuf, GingerSync> CODEC = StreamCodec.of(
                (b, m) -> { b.writeInt(m.id); b.writeInt(m.ticks); },
                b -> new GingerSync(b.readInt(), b.readInt()));
        @Override public Type<GingerSync> type() { return TYPE; }
    }

    // cliente -> servidor: entrou (true) ou saiu (false) da tirolesa
    public record Zipline(boolean on) implements CustomPacketPayload {
        public static final Type<Zipline> TYPE = new Type<>(BinosChristmas.id("zipline"));
        public static final StreamCodec<ByteBuf, Zipline> CODEC = StreamCodec.of(
                (b, m) -> b.writeBoolean(m.on), b -> new Zipline(b.readBoolean()));
        @Override public Type<Zipline> type() { return TYPE; }
    }

    // servidor -> clientes: o jogador id esta (ou nao) descendo de tirolesa (pose dos bracos)
    public record ZiplineSeen(int id, boolean on) implements CustomPacketPayload {
        public static final Type<ZiplineSeen> TYPE = new Type<>(BinosChristmas.id("zipline_seen"));
        public static final StreamCodec<ByteBuf, ZiplineSeen> CODEC = StreamCodec.of(
                (b, m) -> { b.writeInt(m.id); b.writeBoolean(m.on); }, b -> new ZiplineSeen(b.readInt(), b.readBoolean()));
        @Override public Type<ZiplineSeen> type() { return TYPE; }
    }

    // servidor -> jogador: primeira vez que voce ve um Rudolph (cena de descoberta)
    public record RudolphSeen(int id) implements CustomPacketPayload {
        public static final Type<RudolphSeen> TYPE = new Type<>(BinosChristmas.id("rudolph_seen"));
        public static final StreamCodec<ByteBuf, RudolphSeen> CODEC = StreamCodec.of((b, m) -> b.writeInt(m.id), b -> new RudolphSeen(b.readInt()));
        @Override public Type<RudolphSeen> type() { return TYPE; }
    }

    // cliente -> servidor: clique num cabo de pisca-pisca (paint = pintar com o corante da mao; senao troca o jeito de piscar)
    public record CableClick(int knot, int link, boolean paint) implements CustomPacketPayload {
        public static final Type<CableClick> TYPE = new Type<>(BinosChristmas.id("cable_click"));
        public static final StreamCodec<ByteBuf, CableClick> CODEC = StreamCodec.of(
                (b, m) -> { b.writeInt(m.knot); b.writeInt(m.link); b.writeBoolean(m.paint); },
                b -> new CableClick(b.readInt(), b.readInt(), b.readBoolean()));
        @Override public Type<CableClick> type() { return TYPE; }
    }

    // servidor -> jogador: a confianca dele nesta rena (painel do Alt)
    public record TrustSync(int id, int trust) implements CustomPacketPayload {
        public static final Type<TrustSync> TYPE = new Type<>(BinosChristmas.id("trust_sync"));
        public static final StreamCodec<ByteBuf, TrustSync> CODEC = StreamCodec.of((b, m) -> { b.writeInt(m.id); b.writeInt(m.trust); },
                b -> new TrustSync(b.readInt(), b.readInt()));
        @Override public Type<TrustSync> type() { return TYPE; }
    }

    // cliente -> servidor: embrulho escolhido no tear para o presente na mao
    public record WrapPresent(boolean offhand, com.bino.binoschristmas.present.Wrap wrap) implements CustomPacketPayload {
        public static final Type<WrapPresent> TYPE = new Type<>(BinosChristmas.id("wrap_present"));
        public static final StreamCodec<ByteBuf, WrapPresent> CODEC = StreamCodec.composite(
                net.minecraft.network.codec.ByteBufCodecs.BOOL, WrapPresent::offhand,
                com.bino.binoschristmas.present.Wrap.STREAM, WrapPresent::wrap, WrapPresent::new);
        @Override public Type<WrapPresent> type() { return TYPE; }
    }
}
