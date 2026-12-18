package com.bino.binoschristmas.golem;

import com.bino.binoschristmas.BinosChristmas;
import net.minecraft.world.entity.animal.SnowGolem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

// O golem segura a bola na mao e so solta no ponto de soltar da animacao throw do Blockbench (0,35 s = 7 ticks).
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class Release {
    private Release() {}

    static final int DELAY = 7;
    /** true enquanto a bola guardada e lancada (o mixin do ataque deixa passar) */
    public static boolean releasing;

    private record Pending(SnowGolem g, long due, Runnable shot) {}
    private static final List<Pending> PENDING = new ArrayList<>();

    /** comeca a animacao de arremesso agora e lanca a bola 7 ticks depois */
    public static void later(SnowGolem g, Runnable shot) {
        GolemEvents.anim(g, GolemEvents.ANIM_THROW);
        PENDING.add(new Pending(g, g.level().getGameTime() + DELAY, shot));
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (PENDING.isEmpty()) return;
        List<Pending> due = new ArrayList<>();
        PENDING.removeIf(p -> {
            if (p.g.isRemoved() || !p.g.isAlive()) return true;
            if (p.g.level().getGameTime() < p.due) return false;
            due.add(p);
            return true;
        });
        releasing = true;
        try { due.forEach(p -> p.shot.run()); } finally { releasing = false; }
    }
}
