package com.bino.binoschristmas.cane;

import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.krampus.KrampusEntity;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

// Bola de biscoito: sai da bengala em arco ate o circulo da mira e, onde cair, transforma em biscoito quem estiver na area.
// Por enquanto o visual e a bola de neve (maior e brilhando): ClientSetup registra o desenho.
public class CandyBallEntity extends ThrowableItemProjectile {
    public static final double GRAVITY = 0.05, DRAG = 0.99;

    public CandyBallEntity(EntityType<? extends CandyBallEntity> type, Level level) { super(type, level); }

    public static CandyBallEntity shoot(LivingEntity owner, Vec3 from, Vec3 target) {
        CandyBallEntity b = new CandyBallEntity(ChristmasRegistry.CANDY_BALL.get(), owner.level());
        b.setOwner(owner);
        b.setPos(from);
        b.setDeltaMovement(launch(from, target));
        return b;
    }

    // velocidade inicial para cair exatamente no alvo, contando a gravidade e o freio do ar do jogo
    public static Vec3 launch(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        double h = Math.sqrt(d.x * d.x + d.z * d.z);
        int t = (int) Math.max(10, Math.min(34, h * 0.9 + 8));            // ticks de voo
        double s = (1 - Math.pow(DRAG, t)) / (1 - DRAG);                    // soma das velocidades com freio
        double vy = (d.y + GRAVITY / (1 - DRAG) * (t - s)) / s;
        return new Vec3(d.x / s, vy, d.z / s);
    }

    @Override protected Item getDefaultItem() { return Items.SNOWBALL; }
    @Override protected double getDefaultGravity() { return GRAVITY; }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && isAlive() && !trail) { trail = true; com.bino.binoschristmas.client.ClientBridge.candyTrail(this); }
        if (!level().isClientSide && tickCount > 100) burst(position());   // seguranca: nunca fica voando para sempre
    }

    // (07/12) a bola atravessa os mobs: so explode no chao (ou bloco) e afeta a area
    @Override
    protected boolean canHitEntity(Entity e) { return false; }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!level().isClientSide && isAlive()) burst(hit.getLocation());
    }

    private void burst(Vec3 at) {
        ServerLevel sl = (ServerLevel) level();
        Entity owner = getOwner();
        double r = CandyCaneItem.RADIUS;
        AABB box = new AABB(at, at).inflate(r, r, r);
        for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, box, x -> x.isAlive() && x != owner)) {
            double reach = r + le.getBbWidth() * 0.5;
            if (le.position().distanceToSqr(at) > reach * reach) continue;
            if (le.getType().is(Tags.EntityTypes.BOSSES) || le.getType().is(IMMUNE)) continue;   // chefes nao viram biscoito
            if (le instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
            int time = CandyCaneItem.DURATION;
            if (owner instanceof KrampusEntity) {   // (23/12) bola do Krampus: so jogador, por menos tempo e com um descanso depois
                long now = sl.getGameTime();
                if (!(le instanceof Player) || now < le.getPersistentData().getLong(SAFE)) continue;
                time = KrampusEntity.COOKIE;
                le.getPersistentData().putLong(SAFE, now + time + KrampusEntity.COOKIE_SAFE);
            }
            if (le.addEffect(new MobEffectInstance(ChristmasRegistry.GINGERBREAD, time, 0, false, true, true), owner)
                    && owner instanceof net.minecraft.server.level.ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Missions.COOKIE);   // missao
        }
        setPos(at);
        sl.broadcastEntityEvent(this, (byte) 3);   // (04/12) explosao doce: particula do Snowstorm nos clientes (candy_burst)
        sl.playSound(null, at.x, at.y, at.z, com.bino.binoschristmas.ChristmasRegistry.CANE_IMPACT.get(), SoundSource.PLAYERS, 1.6f, 1f);
        // "Sweet!" junto com o titulo, ouvido de longe (volume 3 = ~48 blocos)
        GingerServer.sweetLater(sl, at);   // (07/12) com um pequeno atraso
        discard();
    }

    private static final String SAFE = "binoschristmas_cookie_safe";   // hora do mundo ate quando o Krampus nao transforma de novo
    private boolean trail;   // cliente: rastro ja comecou

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 3) com.bino.binoschristmas.client.ClientBridge.candyBurst(getX(), getY(), getZ());
        else super.handleEntityEvent(id);
    }

    // mobs que nunca viram biscoito (o Krampus entra aqui quando existir)
    public static final TagKey<EntityType<?>> IMMUNE = TagKey.create(Registries.ENTITY_TYPE, com.bino.binoschristmas.BinosChristmas.id("gingerbread_immune"));
}
