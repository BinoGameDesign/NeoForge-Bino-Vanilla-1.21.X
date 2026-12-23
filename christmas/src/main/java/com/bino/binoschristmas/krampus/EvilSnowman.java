package com.bino.binoschristmas.krampus;

import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.golem.GolemDuck;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

// Os dois bonecos de neve da segunda fase: o Golem de Neve do jogo com a marca EVIL. Atacam jogadores com bolas de neve (que
// gelam), nao tem dono, nao derretem e desmoronam quando o Krampus some.
public final class EvilSnowman {
    private EvilSnowman() {}
    static final String TAG = "binoschristmas.evil";   // fica salvo no mundo (o GolemDuck nao fica)

    public static boolean is(@Nullable Entity e) { return e instanceof SnowGolem && (GolemDuck.has(e, GolemDuck.EVIL) || e.getTags().contains(TAG)); }

    static void make(SnowGolem g) {
        g.addTag(TAG);
        g.setPumpkin(false);
        g.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
        g.setHealth(20);
    }

    /** no lugar do GolemGoals.install, quando ele entra no mundo */
    public static void install(SnowGolem g) {
        GolemDuck.set(g, GolemDuck.EVIL, true);
        g.goalSelector.removeAllGoals(x -> true);
        g.targetSelector.removeAllGoals(x -> true);
        g.goalSelector.addGoal(1, new RangedAttackGoal(g, 1.25, 30, 14f));
        g.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(g, 1.0));
        g.goalSelector.addGoal(6, new LookAtPlayerGoal(g, Player.class, 16f));
        g.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(g, Player.class, false));
    }

    /** a cada segundo: sem o Krampus por perto, desmorona */
    public static void eachSecond(SnowGolem g) {
        if (g.tickCount > 60 && g.level().getEntitiesOfClass(KrampusEntity.class, g.getBoundingBox().inflate(64), k -> k.currentAct() != KrampusEntity.Act.DEATH).isEmpty()) collapse(g);
    }

    static void collapse(SnowGolem g) {
        if (!(g.level() instanceof ServerLevel sl) || g.isRemoved()) return;
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), g.getX(), g.getY() + 0.8, g.getZ(), 90, 0.35, 0.6, 0.35, 0.12);
        g.playSound(ChristmasRegistry.KRAMPUS_BURST.get(), 1.2f, 1.2f);
        g.discard();
    }
}
