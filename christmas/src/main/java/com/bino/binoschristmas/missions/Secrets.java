package com.bino.binoschristmas.missions;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.reindeer.ReindeerEntity;
import com.bino.binoschristmas.sleigh.SleighEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import java.time.LocalDate;
import java.util.List;

// Missoes secretas (23/12, pedido do Bino): fora da ordem dos capitulos, nao travam nada.
// Na aba de conquistas aparecem como "???" (AdvancementWidgetSecretMixin). Clicar numa delas pede uma carta do Papai Noel
// com a dica, que cai na lareira acesa mais perto (ate 15 blocos). Cada secreta tem 3 dicas, da mais dificil para a mais
// facil: a carta seguinte so vem depois de 1 dia do jogo. A missao em si conta em qualquer lugar.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class Secrets {
    private Secrets() {}

    public static final String AVALANCHE = "secret/avalanche", SNOW_SHOWER = "secret/snow_shower", THIN_ICE = "secret/thin_ice",
            ICICLE = "secret/icicle", SOAKED = "secret/soaked", ANTLER_FIGHT = "secret/antler_fight", GOLEM_PIE = "secret/golem_pie",
            FULL_CHOIR = "secret/full_choir", FULL_SLEIGH = "secret/full_sleigh", SKY_GIFT = "secret/sky_gift",
            REAL_CHRISTMAS = "secret/real_christmas", KRAMPUS = "secret/krampus";
    public static final List<String> ALL = List.of(AVALANCHE, SNOW_SHOWER, THIN_ICE, ICICLE, SOAKED, ANTLER_FIGHT, GOLEM_PIE,
            FULL_CHOIR, FULL_SLEIGH, SKY_GIFT, REAL_CHRISTMAS, KRAMPUS);
    static final String HINTS = "binoschristmas_hints";
    static final int HINT_TIERS = 3, HINT_WAIT = 24000;   // 1 dia do jogo entre uma carta e a mais clara

    public static boolean isSecret(String path) { return path.startsWith("christmas/secret/"); }

    /** o cliente clicou numa secreta na aba de conquistas */
    public static void onHint(ServerPlayer p, HintRequest m) {
        String path = m.path();
        if (!isSecret(path)) return;
        String name = path.substring("christmas/".length());
        if (!ALL.contains(name) || Missions.done(p, name)) return;   // vem do cliente: so aceita secreta que existe
        BlockPos fire = Missions.litFireplace(p.serverLevel(), p.blockPosition(), 15);
        if (fire == null) { p.displayClientMessage(Component.translatable("message.binoschristmas.hint.no_fireplace"), true); return; }
        CompoundTag d = Missions.persisted(p);
        CompoundTag hints = d.getCompound(HINTS);
        int sent = hints.getInt(name);
        long now = p.serverLevel().getGameTime(), last = hints.getLong(name + "_at");
        if (sent >= HINT_TIERS) { p.displayClientMessage(Component.translatable("message.binoschristmas.hint.last"), true); return; }
        if (sent > 0 && now - last < HINT_WAIT) { p.displayClientMessage(Component.translatable("message.binoschristmas.hint.wait"), true); return; }
        hints.putInt(name, sent + 1);
        hints.putLong(name + "_at", now);
        d.put(HINTS, hints);
        p.getPersistentData().put(Missions.PERSISTED, d);
        int found = 0;
        for (String s : ALL) if (Missions.done(p, s)) found++;
        Component page = Component.translatable("hint.binoschristmas." + name.substring("secret/".length()) + "." + (sent + 1))
                .append("\n\n").append(Component.translatable("hint.binoschristmas.count", found, ALL.size()));
        Missions.dropInFireplace(p.serverLevel(), fire, Missions.letter(page));
        p.displayClientMessage(Component.translatable("message.binoschristmas.hint.sent"), true);
    }

    /** secretas vistas a cada segundo (Missions.checkEachSecond) */
    static void checkEachSecond(ServerPlayer p) {
        LocalDate today = LocalDate.now();
        if (today.getMonthValue() == 12 && (today.getDayOfMonth() == 24 || today.getDayOfMonth() == 25)) Missions.award(p, REAL_CHRISTMAS);
        if (p.getVehicle() instanceof SleighEntity s) {
            int people = 0;
            for (Entity e : s.getPassengers()) if (!(e instanceof ReindeerEntity)) people++;
            if (people >= 4) Missions.award(p, FULL_SLEIGH);
        }
        if (!p.serverLevel().getEntitiesOfClass(ReindeerEntity.class, p.getBoundingBox().inflate(16), r -> r.state() == ReindeerEntity.SPAR).isEmpty())
            Missions.award(p, ANTLER_FIGHT);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getSource().is(DamageTypes.FALLING_STALACTITE)) Missions.award(p, ICICLE);
    }

    public record HintRequest(String path) implements CustomPacketPayload {
        public static final Type<HintRequest> TYPE = new Type<>(BinosChristmas.id("secret_hint"));
        public static final StreamCodec<ByteBuf, HintRequest> CODEC = ByteBufCodecs.stringUtf8(96).map(HintRequest::new, HintRequest::path);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
