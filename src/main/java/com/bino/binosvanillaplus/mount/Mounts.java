package com.bino.binosvanillaplus.mount;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Llama;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

// O que cada montaria tem (01/12). Todas mostram a vida com coracoes laranja no HUD; alem disso:
//  - gallop: galopa (toque duplo no W) gastando o folego;
//  - jumpRing: o pulo carregado (espaco) aparece enchendo o anel;
//  - breath: tem folego (o anel do HUD mostra o folego dela no lugar da estamina do jogador).
// Cavalo, burro, mula, cavalo esqueleto/zumbi e camelo: tudo. Lhama: nao e' guiada. Porco e lavagante: so a vida.
// Montarias novas (de mods futuros do Bino): Mounts.register(e -> e instanceof MinhaMontaria, new Spec(...)).
public final class Mounts {
    private Mounts() {}

    public record Spec(boolean gallop, boolean jumpRing, boolean breath) {
        public static final Spec NONE = new Spec(false, false, false);
    }

    private record Rule(Predicate<Entity> test, Spec spec) {}
    private static final List<Rule> RULES = new ArrayList<>();

    /** a ultima registrada ganha (mais especifica depois) */
    public static void register(Predicate<Entity> test, Spec spec) { RULES.add(0, new Rule(test, spec)); }

    static {
        register(e -> e instanceof AbstractHorse, new Spec(true, true, true));   // cavalos, burro, mula, esqueleto, zumbi, camelo
        register(e -> e instanceof Llama, Spec.NONE);                             // lhama: so segue a corda
    }

    public static Spec of(Entity e) {
        if (e == null) return Spec.NONE;
        for (Rule r : RULES) if (r.test.test(e)) return r.spec;
        return Spec.NONE;
    }
}
