package com.bino.binosvanillaplus.mount;

import com.bino.binosvanillaplus.BinosVanillaMod;
import com.bino.binosvanillaplus.network.MountBreathPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// Folego da montaria (01/12, decisoes do Bino): toque duplo no W montado = galope, +35% de velocidade, gastando o
// folego (~8 s cheio ate zerar). Sem galopar o folego volta (~6 s de zero a cheio). Zerou: cansada, so volta a galopar
// com 30% (ate la anda no ritmo normal, bufando - o bufar e' no cliente). O servidor manda: o cliente so pede.
@EventBusSubscriber(modid = BinosVanillaMod.MOD_ID)
public final class Gallop {
    private Gallop() {}

    public static final float SPEED = 0.35f, DRAIN = 1f / 160f, REGEN = 1f / 120f, RESUME = 0.3f;
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "gallop");

    private static final Map<UUID, Boolean> WANT = new HashMap<>();
    private static final class State { float breath = 1f; boolean tired; Vec3 last; }
    private static final Map<UUID, State> STATE = new HashMap<>();

    /** o jogador pediu (toque duplo no W) ou soltou o galope */
    public static void want(ServerPlayer p, boolean on) { WANT.put(p.getUUID(), on); }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Entity v = p.getVehicle();
        if (!(v instanceof LivingEntity mount) || mount.getControllingPassenger() != p || !Mounts.of(mount).breath()) return;
        State s = STATE.computeIfAbsent(mount.getUUID(), k -> new State());
        // andando? (a montaria guiada se mexe pelo cliente; o servidor ve a posicao mudar)
        Vec3 pos = mount.position();
        boolean moving = s.last != null && pos.subtract(s.last).horizontalDistanceSqr() > 0.05 * 0.05;
        s.last = pos;
        boolean gal = Mounts.of(mount).gallop() && WANT.getOrDefault(p.getUUID(), false) && !s.tired && s.breath > 0f && moving;
        if (gal) {
            s.breath = Math.max(0f, s.breath - DRAIN);
            if (s.breath <= 0f) s.tired = true;
        } else s.breath = Math.min(1f, s.breath + REGEN);
        if (s.tired && s.breath >= RESUME) s.tired = false;
        speed(mount, gal);
        if (p.tickCount % 4 == 0) PacketDistributor.sendToPlayer(p, new MountBreathPayload(mount.getId(), s.breath, s.tired, gal));
    }

    private static void speed(LivingEntity mount, boolean on) {
        AttributeInstance sp = mount.getAttribute(Attributes.MOVEMENT_SPEED);
        if (sp == null) return;
        boolean has = sp.hasModifier(ID);
        if (on && !has) sp.addTransientModifier(new AttributeModifier(ID, SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else if (!on && has) sp.removeModifier(ID);
    }

    @SubscribeEvent
    public static void onMount(EntityMountEvent e) {
        if (e.isDismounting() && e.getEntityBeingMounted() instanceof LivingEntity mount && !mount.level().isClientSide()) {
            speed(mount, false);
            if (e.getEntityMounting() instanceof ServerPlayer p) WANT.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        WANT.remove(e.getEntity().getUUID());
        if (e.getEntity().getVehicle() instanceof LivingEntity mount) speed(mount, false);
        if (STATE.size() > 512) STATE.clear();
    }
}
