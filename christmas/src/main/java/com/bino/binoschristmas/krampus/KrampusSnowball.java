package com.bino.binoschristmas.krampus;

import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.golem.Freeze;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Bola de neve gigante da fase 1: machuca e gela quem estiver perto de onde ela estoura.
public class KrampusSnowball extends ThrowableItemProjectile {
    static final double RADIUS = 2.0;

    public KrampusSnowball(EntityType<? extends KrampusSnowball> type, Level level) { super(type, level); }

    KrampusSnowball(KrampusEntity owner, Vec3 from) {
        this(ChristmasRegistry.KRAMPUS_SNOWBALL.get(), owner.level());
        setOwner(owner);
        setPos(from);
    }

    @Override protected Item getDefaultItem() { return Items.SNOWBALL; }
    @Override protected double getDefaultGravity() { return com.bino.binoschristmas.cane.CandyBallEntity.GRAVITY; }
    @Override protected boolean canHitEntity(Entity e) { return super.canHitEntity(e) && e != getOwner() && !EvilSnowman.is(e); }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 at = hit.getLocation();
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, getBoundingBox().move(at.subtract(position())).inflate(RADIUS), x -> x.isAlive() && canHitEntity(x))) {
            if (e.getBoundingBox().distanceToSqr(at) > RADIUS * RADIUS) continue;
            if (e.hurt(damageSources().mobProjectile(this, getOwner() instanceof LivingEntity o ? o : null), KrampusEntity.BALL * KrampusEntity.against(e))) Freeze.add(e, KrampusEntity.SNOWBALL_FREEZE);
        }
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), at.x, at.y + 0.3, at.z, 110, 0.6, 0.4, 0.6, 0.3);
        sl.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 0.5, at.z, 50, 0.7, 0.5, 0.7, 0.14);
        playSound(ChristmasRegistry.KRAMPUS_BURST.get(), 1.8f, 1.1f);
        discard();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) level().addParticle(ParticleTypes.SNOWFLAKE, getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0, 0);
        else if (tickCount > 120) discard();
    }
}
