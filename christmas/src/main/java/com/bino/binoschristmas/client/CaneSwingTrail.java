package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.cane.CandyCaneItem;
import com.bino.binoschristmas.client.snowstorm.Snowstorm;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

// (07/12) Golpe com a bengala doce: brilhinhos (snowstorm/candy_swing: pequenos e virados para quem olha) acompanham o golpe. Cada golpe solta 3 pontos de
// brilho em lugares sorteados ao longo da bengala (da mao ate a ponta), seguindo o arco de cima-direita para
// baixo-esquerda por ~0,4 s.
//  - eu: pelo clique de ataque (mesmo que o Combat cancele o clique e faca o golpe dele)
//  - outros jogadores: quando o braco deles comeca a bater (swing)
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class CaneSwingTrail {
    private CaneSwingTrail() {}

    static final int TICKS = 8;            // duracao do arco
    static final int POINTS = 3;           // pontos de brilho por golpe
    private static final Map<Integer, Integer> START = new HashMap<>();   // jogador -> tick em que o golpe comecou
    private static final Map<Integer, Boolean> WAS = new HashMap<>();
    private static final Random R = new Random();

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onAttack(InputEvent.InteractionKeyMappingTriggered e) {
        Player p = Minecraft.getInstance().player;
        if (e.isAttack() && e.getHand() == InteractionHand.MAIN_HAND && p != null && p.getMainHandItem().getItem() instanceof CandyCaneItem
                && !CaneClient.aiming()) start(p);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        for (Player p : mc.level.players()) {
            if (p == mc.player) continue;
            boolean sw = p.swinging || p.getAttackAnim(0f) > 0f;
            if (sw && !WAS.getOrDefault(p.getId(), false) && p.getMainHandItem().getItem() instanceof CandyCaneItem) start(p);
            WAS.put(p.getId(), sw);
        }
        if (WAS.size() > 64) WAS.clear();
    }

    static void start(Player p) {
        int id = p.getId(), t0 = p.tickCount;
        Integer last = START.get(id);
        if (last != null && t0 - last < 3) return;   // o mesmo golpe
        START.put(id, t0);
        for (int i = 0; i < POINTS; i++) {
            float along = 0.35f + R.nextFloat() * 0.65f;   // 0 = mao, 1 = ponta
            float jitter = (R.nextFloat() - 0.5f) * 0.2f;
            Snowstorm.Emitter em = Snowstorm.spawn("candy_swing", point(p, 0f, along, jitter));
            if (em == null) return;
            em.follow(() -> {
                var l = Minecraft.getInstance().level;
                if (l == null || !(l.getEntity(id) instanceof Player q)) return null;
                int age = q.tickCount - t0;
                if (age > TICKS) return null;
                return point(q, age / (float) TICKS, along, jitter);
            });
        }
    }

    // ponto da bengala no golpe: s = 0 comeco, 1 fim; along = da mao (0) ate a ponta (1)
    static Vec3 point(Player p, float s, float along, float jitter) {
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player && mc.options.getCameraType().isFirstPerson()) {
            Vec3 look = p.getViewVector(1f);
            Vec3 side = new Vec3(-look.z, 0, look.x).normalize();     // direita da tela
            Vec3 up = side.cross(look).normalize();                   // cima da tela
            Vec3 hand = p.getEyePosition(1f).add(look.scale(0.6)).add(side.scale(0.35)).add(up.scale(-0.35));
            Vec3 tip = p.getEyePosition(1f).add(look.scale(1.0 + 0.25 * Mth.sin(s * Mth.PI)))
                    .add(side.scale(0.55 - 1.0 * s)).add(up.scale(0.45 - 0.8 * s));
            return hand.lerp(tip, along).add(up.scale(jitter));
        }
        float yaw = p.yBodyRot * Mth.DEG_TO_RAD;
        // espaco do corpo: +x = esquerda, +z = frente
        Vec3 hand = new Vec3(-0.35, 1.3, 0.35);
        Vec3 tip = new Vec3(-0.45 + 0.85 * s, 2.0 - 0.95 * s, 0.45 + 0.45 * Mth.sin(s * Mth.PI));
        return p.position().add(hand.lerp(tip, along).add(0, jitter, 0).yRot(-yaw));
    }
}
