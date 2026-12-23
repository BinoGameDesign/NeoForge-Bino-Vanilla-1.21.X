package com.bino.binoschristmas.hat;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.cane.ChristmasPayloads.VillagerHat;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Jogador de toca de Natal perto de aldeoes: o aldeao olha para ele, diz "feliz Natal" (som villager.merry_christmas,
// brilhinhos) e ganha uma toca de Natal por 2 dias do jogo. Cada aldeao repete so depois de 2-3 minutos.
// Fica no servidor (todo mundo ve igual); a toca do aldeao e desenhada pelo VillagerHatClient.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class VillagerHats {
    private VillagerHats() {}

    public static final long HAT_TICKS = 48000;   // 2 dias do jogo
    static final String UNTIL = "binoschristmas_hat_until", NEXT = "binoschristmas_next_greet";

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !SantaHatItem.wearing(p)) return;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        for (AbstractVillager v : level.getEntitiesOfClass(AbstractVillager.class, p.getBoundingBox().inflate(8))) {
            if (v.isSleeping() || !v.hasLineOfSight(p)) continue;
            CompoundTag d = v.getPersistentData();
            if (d.getLong(NEXT) > now || v.getRandom().nextInt(3) != 0) continue;
            d.putLong(NEXT, now + 2400 + v.getRandom().nextInt(1200));
            d.putLong(UNTIL, now + HAT_TICKS);
            v.getLookControl().setLookAt(p, 30, 30);
            level.playSound(null, v.getX(), v.getEyeY(), v.getZ(), ChristmasRegistry.VILLAGER_MERRY_CHRISTMAS.get(), SoundSource.NEUTRAL, 1f, v.isBaby() ? 1.4f : 1f);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, v.getX(), v.getEyeY() + 0.4, v.getZ(), 8, 0.35, 0.2, 0.35, 0.05);
            PacketDistributor.sendToPlayersTrackingEntity(v, new VillagerHat(v.getId(), now + HAT_TICKS));
            com.bino.binoschristmas.missions.Missions.award(p, com.bino.binoschristmas.missions.Missions.NEIGHBOR);   // missao
        }
    }

    /** (16/12) o aldeao esta de toca de Natal agora? (so esses cantam: Carolers) */
    public static boolean hasHat(AbstractVillager v) { return v.getPersistentData().getLong(UNTIL) > v.level().getGameTime(); }

    // quem passa a ver um aldeao de toca recebe a toca dele
    @SubscribeEvent
    public static void onTrack(PlayerEvent.StartTracking e) {
        if (!(e.getTarget() instanceof AbstractVillager v) || !(e.getEntity() instanceof ServerPlayer sp)) return;
        long until = v.getPersistentData().getLong(UNTIL);
        if (until > v.level().getGameTime()) PacketDistributor.sendToPlayer(sp, new VillagerHat(v.getId(), until));
    }
}
