package com.bino.binoschristmas.villager;

import com.bino.binoschristmas.BinosChristmas;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

// Aldeoes cantando musicas de Natal (16/12, pedido do Bino): no fim da tarde/comeco da noite (ou nevando de dia),
// um grupo de 3+ aldeoes adultos DE TOQUINHA DE NATAL (ganham do jogador de toca: VillagerHats) perto um do outro para, se vira para o meio da roda e "canta" murmurando: o proprio
// "hmm" do aldeao em notas diferentes, seguindo melodias originais nossas (nada de musica com direitos), com
// notinhas no ar. Uma segunda voz canta uma terca acima em parte das notas. Uma roda por vez perto de cada jogador,
// no maximo uma nova a cada ~1,5 min.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class Carolers {
    private Carolers() {}

    // melodias: pares (semitons a partir do tom base, duracao em ticks); -99 = pausa
    static final int[][][] SONGS = {
            {{0, 6}, {2, 6}, {4, 6}, {7, 12}, {4, 6}, {5, 6}, {7, 12}, {9, 6}, {7, 6}, {5, 6}, {4, 12}, {2, 6}, {4, 6}, {0, 18}},
            {{7, 8}, {7, 4}, {9, 8}, {7, 8}, {4, 16}, {-99, 4}, {5, 8}, {5, 4}, {7, 8}, {5, 8}, {2, 16}, {-99, 4}, {4, 8}, {5, 8}, {7, 8}, {9, 8}, {7, 8}, {4, 8}, {0, 20}},
            {{0, 10}, {4, 5}, {7, 5}, {12, 10}, {11, 5}, {9, 5}, {7, 15}, {-99, 5}, {9, 5}, {7, 5}, {5, 5}, {4, 5}, {2, 10}, {4, 5}, {2, 5}, {0, 20}},
            {{2, 6}, {4, 6}, {5, 12}, {9, 6}, {7, 6}, {5, 12}, {4, 6}, {2, 6}, {4, 9}, {0, 3}, {2, 18}, {-99, 6}, {7, 6}, {9, 6}, {10, 9}, {9, 3}, {7, 6}, {5, 6}, {4, 6}, {5, 6}, {2, 18}},
    };

    static final class Song {
        final List<Villager> singers; final int[][] notes; final float base; final Vec3 center;
        int idx; long next;
        Song(List<Villager> s, int[][] n, float base, Vec3 c, long start) { singers = s; notes = n; this.base = base; center = c; next = start; }
    }
    private static final List<Song> ACTIVE = new ArrayList<>();
    private static final Map<java.util.UUID, Long> LAST = new HashMap<>();

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        if (now % 100 == 0) for (ServerPlayer p : level.players()) start(level, p, now);
        for (Iterator<Song> it = ACTIVE.iterator(); it.hasNext(); ) {
            Song s = it.next();
            if (s.singers.isEmpty() || s.singers.get(0).level() != level) { it.remove(); continue; }
            s.singers.removeIf(v -> !v.isAlive() || v.isSleeping());
            if (s.singers.size() < 2) { it.remove(); continue; }
            // ficam parados olhando para o meio da roda
            for (Villager v : s.singers) {
                v.getNavigation().stop();
                v.getLookControl().setLookAt(s.center.x, v.getEyeY(), s.center.z);
            }
            if (now < s.next) continue;
            if (s.idx >= s.notes.length) { it.remove(); continue; }
            int[] n = s.notes[s.idx++];
            s.next = now + n[1];
            if (n[0] == -99) continue;
            for (int i = 0; i < s.singers.size(); i++) {
                Villager v = s.singers.get(i);
                boolean second = i % 3 == 2 && s.idx % 2 == 0;   // segunda voz: terca acima de vez em quando
                float pitch = (float) Math.min(2.0, Math.max(0.5, s.base * Math.pow(2, (n[0] + (second ? 4 : 0)) / 12.0)));
                level.playSound(null, v.getX(), v.getEyeY(), v.getZ(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 0.9f, pitch);
                if (level.random.nextInt(2) == 0)
                    level.sendParticles(ParticleTypes.NOTE, v.getX(), v.getEyeY() + 0.7, v.getZ(), 0, ((n[0] + 12) % 24) / 24.0, 0, 0, 1);
            }
        }
    }

    static void start(ServerLevel level, ServerPlayer p, long now) {
        long day = level.getDayTime() % 24000;
        boolean evening = day >= 11500 && day <= 15500;
        boolean snowing = level.isRaining() && level.getBiome(p.blockPosition()).value().getPrecipitationAt(p.blockPosition()) == net.minecraft.world.level.biome.Biome.Precipitation.SNOW;
        if (!evening && !snowing) return;
        Long last = LAST.get(p.getUUID());
        if (last != null && now - last < 1800) return;
        for (Song s : ACTIVE) if (s.center.distanceToSqr(p.position()) < 48 * 48) return;
        if (level.random.nextInt(4) != 0) return;
        List<Villager> near = level.getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(32),
                v -> !v.isBaby() && !v.isSleeping() && v.getTradingPlayer() == null && v.isAlive()
                        && com.bino.binoschristmas.hat.VillagerHats.hasHat(v));   // (16/12) so canta quem esta de toquinha
        for (Villager lead : near) {
            List<Villager> group = new ArrayList<>();
            for (Villager v : near) if (v.distanceToSqr(lead) < 6 * 6) group.add(v);
            if (group.size() < 3) continue;
            if (group.size() > 6) group = group.subList(0, 6);
            Vec3 c = Vec3.ZERO;
            for (Villager v : group) c = c.add(v.position());
            c = c.scale(1.0 / group.size());
            int[][] song = SONGS[level.random.nextInt(SONGS.length)];
            float base = 0.8f + level.random.nextFloat() * 0.15f;
            ACTIVE.add(new Song(new ArrayList<>(group), song, base, c, now + 20));
            for (ServerPlayer near2 : level.players()) if (near2.position().distanceToSqr(c) < 20 * 20) {
                com.bino.binoschristmas.missions.Missions.award(near2, com.bino.binoschristmas.missions.Missions.CAROLS);   // missao
                if (group.size() >= 6) com.bino.binoschristmas.missions.Missions.award(near2, com.bino.binoschristmas.missions.Secrets.FULL_CHOIR);   // missao secreta
            }
            LAST.put(p.getUUID(), now);
            return;
        }
    }
}
