package com.bino.binoschristmas.cane;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.cane.ChristmasPayloads.CaneThrow;
import com.bino.binoschristmas.cane.ChristmasPayloads.GingerSync;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Lado do servidor da bengala: a bola jogada, e as regras do biscoito (nao ataca, nao mira, nao explode, nao atira).
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class GingerServer {
    private GingerServer() {}

    public static boolean ginger(Entity e) {
        return e instanceof LivingEntity le && le.hasEffect(ChristmasRegistry.GINGERBREAD);
    }

    // ------------------------------------------------------------------ habilidade (F, mira, clique esquerdo)

    public static void onThrow(ServerPlayer p, CaneThrow m) {
        ItemStack cane = p.getMainHandItem();
        if (!(cane.getItem() instanceof CandyCaneItem) || p.getCooldowns().isOnCooldown(cane.getItem()) || ginger(p)) return;
        Vec3 eye = p.getEyePosition();
        Vec3 target = new Vec3(m.x(), m.y(), m.z());
        if (target.distanceTo(eye) > CandyCaneItem.RANGE + 3) return;   // longe demais: mensagem falsa
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);   // (07/12) todo mundo ve o braco arremessando
        // sai da ponta da bengala (mao direita, um pouco acima)
        Vec3 look = p.getLookAngle();
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize().scale(0.35);
        Vec3 from = eye.add(look.scale(0.6)).add(side).add(0, -0.1, 0);
        p.level().addFreshEntity(CandyBallEntity.shoot(p, from, target));
        p.getCooldowns().addCooldown(cane.getItem(), CandyCaneItem.COOLDOWN);
        cane.hurtAndBreak(3, p, EquipmentSlot.MAINHAND);
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), ChristmasRegistry.CANE_THROW.get(), SoundSource.PLAYERS, 1f, 1f);
    }

    // ------------------------------------------------------------------ avisar os clientes (o desenho do biscoito)

    @SubscribeEvent
    public static void onAdded(MobEffectEvent.Added e) {
        MobEffectInstance inst = e.getEffectInstance();
        if (inst == null || !inst.is(ChristmasRegistry.GINGERBREAD)) return;
        LivingEntity le = e.getEntity();
        if (le.level().isClientSide) return;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(le, new GingerSync(le.getId(), inst.getDuration()));
        ((ServerLevel) le.level()).sendParticles(ParticleTypes.POOF, le.getX(), le.getY() + le.getBbHeight() * 0.5, le.getZ(), 12,
                le.getBbWidth() * 0.4, le.getBbHeight() * 0.3, le.getBbWidth() * 0.4, 0.02);
        le.level().playSound(null, le.getX(), le.getY(), le.getZ(), ChristmasRegistry.CANE_HIT_SPECIAL.get(), SoundSource.NEUTRAL, 1f, 0.95f + le.getRandom().nextFloat() * 0.1f);
    }

    @SubscribeEvent
    public static void onRemoved(MobEffectEvent.Remove e) { ended(e.getEntity(), e.getEffectInstance()); }

    @SubscribeEvent
    public static void onExpired(MobEffectEvent.Expired e) { ended(e.getEntity(), e.getEffectInstance()); }

    private static void ended(LivingEntity le, MobEffectInstance inst) {
        if (inst == null || !inst.is(ChristmasRegistry.GINGERBREAD) || le.level().isClientSide) return;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(le, new GingerSync(le.getId(), 0));
        ((ServerLevel) le.level()).sendParticles(ParticleTypes.POOF, le.getX(), le.getY() + le.getBbHeight() * 0.5, le.getZ(), 10,
                le.getBbWidth() * 0.4, le.getBbHeight() * 0.3, le.getBbWidth() * 0.4, 0.02);
    }

    // quem chega perto de um biscoito (ou entra no mundo) precisa saber que ele e biscoito
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof LivingEntity le && e.getEntity() instanceof ServerPlayer sp) {
            MobEffectInstance inst = le.getEffect(ChristmasRegistry.GINGERBREAD);
            if (inst != null) PacketDistributor.sendToPlayer(sp, new GingerSync(le.getId(), inst.getDuration()));
        }
    }

    // ------------------------------------------------------------------ biscoito nao ataca

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent e) {
        if (ginger(e.getSource().getEntity()) || ginger(e.getSource().getDirectEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent e) {
        if (ginger(e.getEntity()) && e.getNewAboutToBeSetTarget() != null) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlayerAttack(AttackEntityEvent e) {
        if (ginger(e.getEntity())) e.setCanceled(true);
    }

    // (07/12) som do Bino quando a bengala ACERTA um mob (so quando o golpe entra de verdade, com dano), no mob atingido
    @SubscribeEvent
    public static void onCaneHit(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) {
        LivingEntity t = e.getEntity();
        if (t.level().isClientSide || !(e.getSource().getDirectEntity() instanceof Player p) || !(p.getMainHandItem().getItem() instanceof CandyCaneItem)) return;
        t.level().playSound(null, t.getX(), t.getY() + t.getBbHeight() * 0.5, t.getZ(), ChristmasRegistry.CANE_HIT.get(), SoundSource.PLAYERS,
                0.9f, 0.92f + p.getRandom().nextFloat() * 0.16f);
    }

    // (04/12) biscoito nao usa NENHUM item (comer, beber, colocar bloco, arco, bengala...). Portas e baus ainda abrem
    @SubscribeEvent
    public static void onUseItem(PlayerInteractEvent.RightClickItem e) {
        if (ginger(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onUseOnBlock(PlayerInteractEvent.RightClickBlock e) {
        if (ginger(e.getEntity())) e.setUseItem(net.neoforged.neoforge.common.util.TriState.FALSE);
    }

    @SubscribeEvent
    public static void onUseOnEntity(PlayerInteractEvent.EntityInteract e) {
        if (ginger(e.getEntity()) && !e.getItemStack().isEmpty()) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onStartUsing(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start e) {
        if (ginger(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Start e) {
        if (ginger(e.getExplosion().getDirectSourceEntity())) e.setCanceled(true);
    }
}
