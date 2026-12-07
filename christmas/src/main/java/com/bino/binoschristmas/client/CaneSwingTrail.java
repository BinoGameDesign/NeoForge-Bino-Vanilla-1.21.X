package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.cane.CandyCaneItem;
import com.bino.binoschristmas.client.snowstorm.Snowstorm;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.HashSet;
import java.util.Set;

// (07/12) Golpe com a bengala doce: o brilhinho do rastro (snowstorm/candy_trail) acompanha a ponta da bengala durante o
// golpe, num arco de cima-direita para baixo-esquerda. Para todo mundo que bate com a bengala.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class CaneSwingTrail {
    private CaneSwingTrail() {}

    private static final Set<Integer> ACTIVE = new HashSet<>();

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) { ACTIVE.clear(); return; }
        for (Player p : mc.level.players()) {
            if (!p.swinging || ACTIVE.contains(p.getId()) || !(p.getMainHandItem().getItem() instanceof CandyCaneItem)) continue;
            int id = p.getId();
            Snowstorm.Emitter em = Snowstorm.spawn("candy_trail", tip(p, 0f));
            if (em == null) continue;
            ACTIVE.add(id);
            em.follow(() -> {
                var l = Minecraft.getInstance().level;
                if (l != null && l.getEntity(id) instanceof Player q && q.swinging) return tip(q, 0f);
                ACTIVE.remove(id);
                return null;
            });
        }
    }

    // ponta da bengala no meio do golpe (s = 0 comeco, 1 fim)
    static Vec3 tip(Player p, float pt) {
        Minecraft mc = Minecraft.getInstance();
        float s = p.getAttackAnim(pt);
        if (p == mc.player && mc.options.getCameraType().isFirstPerson()) {
            Vec3 look = p.getViewVector(pt);
            Vec3 side = new Vec3(-look.z, 0, look.x).normalize();     // direita da tela
            Vec3 up = side.cross(look).normalize();                   // cima da tela
            return p.getEyePosition(pt).add(look.scale(1.0 + 0.25 * Mth.sin(s * Mth.PI)))
                    .add(side.scale(0.55 - 1.0 * s)).add(up.scale(0.45 - 0.8 * s));
        }
        float yaw = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot) * Mth.DEG_TO_RAD;
        // espaco do corpo: +x = esquerda, +z = frente
        Vec3 local = new Vec3(-0.45 + 0.85 * s, 2.0 - 0.95 * s, 0.45 + 0.45 * Mth.sin(s * Mth.PI));
        return p.getPosition(pt).add(local.yRot(-yaw));
    }
}
