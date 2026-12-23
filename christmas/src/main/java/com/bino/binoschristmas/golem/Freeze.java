package com.bino.binoschristmas.golem;

import com.bino.binoschristmas.BinosChristmas;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Congelamento por bolas de neve: cada bola que acerta enche uma barra; cheia, a criatura congela por alguns segundos.
//   - vale para jogadores, golens de neve (metade) e qualquer criatura que nao seja imune ao frio do jogo
//   - usa as bolas de neve normais (do jogador, do golem, do dispensador): nada de projetil novo
//   - congelado: quase nao anda, nao pula, nao bate; tremedeira e geada do proprio jogo (sem o dano do po de neve)
//   - depois de congelar a barra zera e fica um tempinho sem encher de novo
//   - sem levar bola por um tempo, a barra vai esvaziando
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class Freeze {
    private Freeze() {}

    // ------------------------------------------------------------------ balanceamento
    public static final float PER_HIT = 20f;          // 5 bolas para congelar
    public static final float GOLEM_FACTOR = 0.5f;    // golem de neve: 10 bolas
    public static final float LEATHER_CUT = 0.15f;    // cada peca de couro corta 15%
    public static final int DECAY_DELAY = 60;         // 3 s sem bola: comeca a esvaziar
    public static final float DECAY_PER_TICK = 0.4f;  // cheia -> vazia em ~12 s
    public static final int FROZEN_PLAYER = 60, FROZEN_MOB = 80, FROZEN_GOLEM = 50;
    public static final int IMMUNE_AFTER = 60;        // 3 s sem acumular depois de descongelar

    private static final net.minecraft.resources.ResourceLocation SLOW_ID = BinosChristmas.id("snow_freeze_slow");
    private static final net.minecraft.resources.ResourceLocation JUMP_ID = BinosChristmas.id("snow_freeze_jump");

    public static final class State {
        public float build;
        public int frozen, frozenMax, immune;
        long lastHit;
        int sentBuild = -1, sentFrozen = -1;
    }

    public static boolean isFrozen(Entity e) {
        return e.hasData(GolemData.FREEZE) && e.getData(GolemData.FREEZE).frozen > 0;
    }

    public static boolean affected(LivingEntity e) {
        if (e instanceof SnowGolem) return true;
        if (e.getType().is(EntityTypeTags.FREEZE_IMMUNE_ENTITY_TYPES)) return false;
        return !(e instanceof ServerPlayer p) || !p.isSpectator() && !p.getAbilities().instabuild;
    }

    /** soma gelo numa criatura (amount em %) */
    public static void add(LivingEntity e, float amount) {
        if (e.level().isClientSide || !e.isAlive() || !affected(e)) return;
        State s = e.getData(GolemData.FREEZE);
        if (s.frozen > 0 || s.immune > 0) return;
        float f = amount;
        if (e instanceof SnowGolem) f *= GOLEM_FACTOR;
        int leather = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            if (e.getItemBySlot(slot).is(ItemTags.FREEZE_IMMUNE_WEARABLES)) leather++;
        f *= 1f - LEATHER_CUT * leather;
        s.build = Math.min(100f, s.build + f);
        s.lastHit = e.level().getGameTime();
        if (s.build >= 100f) start(e, s);
        sync(e, s);
    }

    private static void start(LivingEntity e, State s) {
        s.build = 0;
        s.frozenMax = s.frozen = e instanceof SnowGolem ? FROZEN_GOLEM : e instanceof net.minecraft.world.entity.player.Player ? FROZEN_PLAYER : FROZEN_MOB;
        modifier(e, true);
        if (e instanceof Mob m) m.getNavigation().stop();
        ServerLevel lvl = (ServerLevel) e.level();
        lvl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.PLAYER_HURT_FREEZE, SoundSource.NEUTRAL, 1f, 1.1f);
        lvl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.POWDER_SNOW_PLACE, SoundSource.NEUTRAL, 1f, 0.8f);
        lvl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
                e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), 30, e.getBbWidth() * 0.4, e.getBbHeight() * 0.35, e.getBbWidth() * 0.4, 0.1);
    }

    private static void stop(LivingEntity e, State s) {
        s.frozen = 0;
        s.immune = IMMUNE_AFTER;
        modifier(e, false);
        e.setTicksFrozen(Math.min(e.getTicksFrozen(), 110));   // a geada da tela some devagar
        ServerLevel lvl = (ServerLevel) e.level();
        lvl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.POWDER_SNOW_BREAK, SoundSource.NEUTRAL, 1f, 1.2f);
        lvl.sendParticles(ParticleTypes.SNOWFLAKE, e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), 16,
                e.getBbWidth() * 0.4, e.getBbHeight() * 0.35, e.getBbWidth() * 0.4, 0.05);
    }

    private static void modifier(LivingEntity e, boolean on) {
        AttributeInstance speed = e.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeInstance jump = e.getAttribute(Attributes.JUMP_STRENGTH);
        if (on) {   // temporario: nao vai para o arquivo do mundo
            if (speed != null && !speed.hasModifier(SLOW_ID))
                speed.addTransientModifier(new AttributeModifier(SLOW_ID, -0.88, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            if (jump != null && !jump.hasModifier(JUMP_ID))
                jump.addTransientModifier(new AttributeModifier(JUMP_ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        } else {
            if (speed != null) speed.removeModifier(SLOW_ID);
            if (jump != null) jump.removeModifier(JUMP_ID);
        }
    }

    // ------------------------------------------------------------------ eventos

    @SubscribeEvent
    public static void impact(ProjectileImpactEvent e) {
        if (!(e.getProjectile() instanceof Snowball ball) || ball.level().isClientSide) return;
        if (!(e.getRayTraceResult() instanceof EntityHitResult hit)) return;
        if (ball.getTags().contains(GolemGoals.PLAY_TAG)) {   // brincadeira entre golens: so faz a festa, sem gelo e sem empurrao
            e.setCanceled(true);
            GolemEvents.playHit(ball, hit.getEntity());
            ball.discard();
            return;
        }
        // bola de golem nao acerta os amigos dele (o dono, aldeoes, outros golens): passa direto
        if (ball.getOwner() instanceof SnowGolem g) {
            Entity t = hit.getEntity();
            if (GolemDuck.has(g, GolemDuck.EVIL)) {   // bonecos do Krampus: so gelam jogador, e biscoito nao congela
                if (!(t instanceof net.minecraft.world.entity.player.Player) || com.bino.binoschristmas.cane.GingerServer.ginger(t)) e.setCanceled(true);
                else add((LivingEntity) t, PER_HIT);
                return;
            }
            if (t instanceof SnowGolem || t instanceof net.minecraft.world.entity.npc.AbstractVillager || t instanceof net.minecraft.world.entity.animal.IronGolem
                    || GolemData.of(g).ownedBy(t.getUUID())) { e.setCanceled(true); return; }
        }
        if (hit.getEntity() instanceof LivingEntity le) add(le, PER_HIT);
    }

    @SubscribeEvent
    public static void tick(EntityTickEvent.Post e) {
        if (!(e.getEntity() instanceof LivingEntity le) || le.level().isClientSide || !le.hasData(GolemData.FREEZE)) return;
        State s = le.getData(GolemData.FREEZE);
        long now = le.level().getGameTime();
        if (!le.isAlive()) { if (s.frozen > 0) modifier(le, false); le.removeData(GolemData.FREEZE); return; }
        if (s.frozen > 0) {
            le.setTicksFrozen(Math.max(le.getTicksFrozen(), le.getTicksRequiredToFreeze() + 10));   // tremedeira + geada do jogo
            le.setSprinting(false);
            if (le instanceof Mob m && m.tickCount % 5 == 0) m.getNavigation().stop();
            if (le.tickCount % 4 == 0)
                ((ServerLevel) le.level()).sendParticles(ParticleTypes.SNOWFLAKE, le.getX(), le.getY() + le.getBbHeight() * 0.6, le.getZ(), 2,
                        le.getBbWidth() * 0.45, le.getBbHeight() * 0.35, le.getBbWidth() * 0.45, 0.01);
            if (--s.frozen <= 0) stop(le, s);
        } else {
            if (s.immune > 0) s.immune--;
            if (s.build > 0 && now - s.lastHit > DECAY_DELAY) s.build = Math.max(0, s.build - DECAY_PER_TICK);
            if (s.build > 0) le.setTicksFrozen(Math.max(le.getTicksFrozen(), (int) (s.build * 1.1f)));   // um pouco de geada enquanto enche
        }
        sync(le, s);
        if (s.build <= 0 && s.frozen <= 0 && s.immune <= 0) le.removeData(GolemData.FREEZE);
    }

    // congelado pelas bolas: nada do dano de congelar do po de neve, e quem esta congelado nao consegue bater
    @SubscribeEvent
    public static void damage(LivingIncomingDamageEvent e) {
        LivingEntity le = e.getEntity();
        if (e.getSource().is(DamageTypes.FREEZE) && !le.isInPowderSnow && !le.wasInPowderSnow
                && le.hasData(GolemData.FREEZE)) { e.setCanceled(true); return; }
        Entity atk = e.getSource().getDirectEntity();
        if (atk != null && atk == e.getSource().getEntity() && !e.getSource().is(DamageTypeTags.IS_PROJECTILE) && isFrozen(atk)) e.setCanceled(true);
    }

    // ------------------------------------------------------------------ barra do jogador

    private static void sync(LivingEntity e, State s) {
        if (!(e instanceof ServerPlayer p)) return;
        int b = Math.round(s.build), f = s.frozen;
        // so manda quando muda de verdade (a barra anda de 1 em 1 %); o tempo congelado o cliente conta sozinho
        if (b == s.sentBuild && (f > 0) == (s.sentFrozen > 0)) return;
        s.sentBuild = b; s.sentFrozen = f;
        PacketDistributor.sendToPlayer(p, new Sync(b, f, s.frozenMax));
    }

    public record Sync(int build, int frozen, int frozenMax) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(BinosChristmas.id("snow_freeze"));
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Sync::build, ByteBufCodecs.VAR_INT, Sync::frozen, ByteBufCodecs.VAR_INT, Sync::frozenMax, Sync::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
