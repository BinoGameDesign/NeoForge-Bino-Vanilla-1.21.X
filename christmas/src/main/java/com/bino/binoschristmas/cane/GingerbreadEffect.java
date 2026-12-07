package com.bino.binoschristmas.cane;

import com.bino.binoschristmas.BinosChristmas;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// Biscoito de gengibre: fica lento (metade da velocidade), nao ataca e foge de quem estiver perto.
// O bloqueio dos ataques fica em GingerServer (dano, alvo, explosao, arco).
public class GingerbreadEffect extends MobEffect {
    public GingerbreadEffect() {
        super(MobEffectCategory.HARMFUL, 0xB8692E);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, BinosChristmas.id("gingerbread_slow"), -0.75,   // (07/12) bem lentinho
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        addAttributeModifier(Attributes.JUMP_STRENGTH, BinosChristmas.id("gingerbread_jump"), -0.3, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) { return true; }

    @Override
    public boolean applyEffectTick(LivingEntity e, int amplifier) {
        if (e.level().isClientSide || !(e instanceof Mob m)) return true;
        m.setTarget(null);
        m.setAggressive(false);
        if (m instanceof Creeper c) c.setSwellDir(-1);
        // foge do jogador mais perto
        if (m instanceof PathfinderMob pm && (pm.tickCount % 10 == 0 || pm.getNavigation().isDone())) {
            Player near = pm.level().getNearestPlayer(pm, 12);
            if (near != null) {
                Vec3 away = DefaultRandomPos.getPosAway(pm, 10, 5, near.position());
                if (away != null) pm.getNavigation().moveTo(away.x, away.y, away.z, 1.3);
            }
        }
        return true;
    }
}
