package com.bino.binoschristmas.cookie;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

// (07/12) Biscoito de gengibre como mob de verdade (ovo no criativo): o mesmo modelo, animacoes e falas de quem vira
// biscoito pela bengala. Pequeno e espertinho: foge de quem chega perto ("nao me pega!"), passeia, olha para os jogadores.
// Desenho, animacoes e falas (passos, pulo, pouso, falas parado/correndo, grito caindo) ficam no GingerClient.
// Dano, morte: sons do proprio mob. Solta biscoitos (loot_table/entities/gingerbread_man.json).
public class GingerbreadManEntity extends PathfinderMob {
    public GingerbreadManEntity(EntityType<? extends PathfinderMob> type, Level level) { super(type, level); }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 8).add(Attributes.MOVEMENT_SPEED, 0.27);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.7));
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Player.class, 7f, 1.2, 1.6, p -> !p.isSpectator() && !((Player) p).isCreative()));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override protected SoundEvent getHurtSound(DamageSource s) { return ChristmasRegistry.COOKIE_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ChristmasRegistry.COOKIE_DEATH.get(); }
    @Override protected SoundEvent getAmbientSound() { return null; }                      // as falas vem do GingerClient
    @Override protected void playStepSound(BlockPos pos, BlockState state) { }            // os passos tambem
    @Override protected float getSoundVolume() { return 0.9f; }
}
