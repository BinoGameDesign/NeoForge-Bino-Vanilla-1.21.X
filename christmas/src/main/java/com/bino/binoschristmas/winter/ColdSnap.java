package com.bino.binoschristmas.winter;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// Onda de frio (04/12): de vez em quando, quando comeca a chover, a chuva vira NEVE em quase todos os biomas
// (menos os quentes: deserto, savana, terras aridas, selva). Trovoada durante a onda de frio = nevasca.
// Acaba quando a chuva para; depois a neve em camadas e o gelo ao ar livre derretem aos poucos nesses biomas.
// Quem decide e o servidor (guardado no mundo); os clientes recebem por pacote. O resto do jogo (neve caindo, neve
// acumulando, agua congelando) vem de graca: o BiomeColdSnapMixin diz ao jogo que o bioma esta frio o bastante.
@EventBusSubscriber(modid = WinterGate.MODID)
public final class ColdSnap {
    private ColdSnap() {}

    // chance de uma chuva virar onda de frio. O futuro mod de estacoes pode subir isto no inverno
    public static float chance = 0.12f;
    // biomas com temperatura ate aqui podem nevar na onda de frio (planicie 0,8; floresta 0,7; selva 0,95 fica de fora)
    public static final float MAX_TEMP = 0.9f;

    // lado do servidor e lado do cliente usam o mesmo campo (num mundo so seu e o mesmo valor; num servidor, o pacote)
    private static volatile boolean active;

    public static boolean active() { return active && WinterGate.active(); }

    // usado pelo BiomeColdSnapMixin: este bioma esta nevando por causa da onda de frio?
    public static boolean snowsIn(Biome b) {
        return active() && b.hasPrecipitation() && b.getBaseTemperature() <= MAX_TEMP;
    }

    // usado pelos mixins de derreter: neve/gelo num lugar que normalmente nao e frio, ao ar livre, sem onda de frio
    // (sem onda de frio o mixin nao mexe, entao coldEnoughToSnow e o frio de verdade do lugar; getTemperature e privado no 1.21.1)
    public static boolean meltsHere(ServerLevel level, BlockPos pos) {
        if (active() || !WinterGate.active() || !level.canSeeSky(pos.above())) return false;
        return !level.getBiome(pos).value().coldEnoughToSnow(pos);
    }

    // ------------------------------------------------------------------ servidor

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel sl) || sl.dimension() != Level.OVERWORLD || !WinterGate.active()) return;
        Data d = data(sl);
        boolean raining = sl.isRaining();
        if (raining && !d.wasRaining) {   // comecou a chover: sorteia a onda de frio
            d.on = sl.random.nextFloat() < chance;
            d.setDirty();
        } else if (!raining && d.on) {
            d.on = false;
            d.setDirty();
        }
        if (raining != d.wasRaining) { d.wasRaining = raining; d.setDirty(); }
        if (d.on != active) {
            active = d.on;
            PacketDistributor.sendToAllPlayers(new Sync(active));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp && WinterGate.active()) {
            active = data(sp.serverLevel().getServer().overworld()).on;
            PacketDistributor.sendToPlayer(sp, new Sync(active));
        }
    }

    static Data data(ServerLevel overworld) {
        return overworld.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Data::new, Data::load, null), WinterGate.MODID + "_cold_snap");
    }

    static class Data extends SavedData {
        boolean on, wasRaining;

        static Data load(CompoundTag t, HolderLookup.Provider r) {
            Data d = new Data();
            d.on = t.getBoolean("On");
            d.wasRaining = t.getBoolean("WasRaining");
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
            t.putBoolean("On", on);
            t.putBoolean("WasRaining", wasRaining);
            return t;
        }
    }

    // ------------------------------------------------------------------ pacote

    public record Sync(boolean on) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(Winter.id("cold_snap"));
        public static final StreamCodec<ByteBuf, Sync> CODEC = ByteBufCodecs.BOOL.map(Sync::new, Sync::on);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    static void registerPayload(RegisterPayloadHandlersEvent e) {
        e.registrar(WinterGate.MODID + "_winter").optional().playToClient(Sync.TYPE, Sync.CODEC, (p, ctx) -> ctx.enqueueWork(() -> active = p.on()));
    }

    // cliente saiu do servidor: esquece a onda de frio (chamado pelo WinterClient)
    public static void clientReset() { active = false; }
}
