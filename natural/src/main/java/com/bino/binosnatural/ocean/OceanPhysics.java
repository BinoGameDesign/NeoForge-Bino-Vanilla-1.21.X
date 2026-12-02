package com.bino.binosnatural.ocean;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

// Quem boia nas ondas (02/12). v5: so os itens (nos dois lados) - jogador e mobs voltaram a nadar como no jogo, a
// pedido do Bino (peixes e mobs ficavam presos na superficie). Os barcos ficam no BoatMixin.
// O item e' puxado para a altura da onda (mola com freio) e, na tempestade, a agua empurra de lado.
// Do jogador so sobrou o ar: com a cabeca acima da onda (no vale) ele nao se afoga.
@EventBusSubscriber(modid = BinosNatural.MOD_ID)
public final class OceanPhysics {
    private OceanPhysics() {}

    /** o jogador esta segurando pular? (o cliente liga; no servidor nao importa) */
    public static java.util.function.Predicate<Player> wantsUp = p -> false;

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post e) {
        Entity ent = e.getEntity();
        Level level = ent.level();
        if (!NaturalConfig.waves() || !NaturalConfig.physics() || ent instanceof Boat || ent.isPassenger() || ent.isNoGravity()) return;
        boolean player = ent instanceof Player;
        // (v5, pedido do Bino) jogador e mobs voltaram a nadar como no jogo (peixes e mobs ficavam presos boiando).
        // Aqui so ficam: o ar do jogador (no vale da onda ele nao se afoga) e os itens boiando na onda.
        if (player) {
            Player p = (Player) ent;
            if (!level.isClientSide && !p.isSpectator()) air(p);
            return;
        }
        if (!(ent instanceof ItemEntity)) return;
        int sea = level.getSeaLevel();
        double y = ent.getY();
        if (y < sea - 6 || y > sea + 6) return;   // longe da superficie: nem calcula
        Waves.State s = Waves.state(level, 0f);
        if (!s.active) return;
        double surf = Waves.surface(level, ent.getX(), ent.getZ(), 0f);
        if (Double.isNaN(surf)) return;

        double off = surf - 0.12 - y;   // o item fica quase todo para fora
        if (off > 1.6 || off < -1.2) return;   // fundo demais ou bem acima (caindo)
        Vec3 v = ent.getDeltaMovement();
        double vy = v.y * 0.35 + off * 0.3;
        // empurrao da agua (forte so na tempestade)
        double[] fl = Waves.flow(s, ent.getX(), ent.getZ(), Math.max(0, Waves.columnAmp(level, ent.getX(), ent.getZ())));
        double push = 0.004 * (0.25 + s.storm * 1.5);
        ent.setDeltaMovement(v.x + fl[0] * push, vy, v.z + fl[1] * push);
        ent.hasImpulse = true;
    }

    /** cabeca acima da onda: respira (no vale da onda o bloco de agua do jogo ainda cobre a cabeca) */
    private static void air(Player p) {
        if (p.getAirSupply() >= p.getMaxAirSupply() || !p.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) return;
        double eye = p.getEyeY();
        int sea = p.level().getSeaLevel();
        if (eye < sea - 2 || eye > sea + 1) return;
        double surf = Waves.surface(p.level(), p.getX(), p.getZ(), 0f);
        if (!Double.isNaN(surf) && eye > surf + 0.05) p.setAirSupply(Math.min(p.getMaxAirSupply(), p.getAirSupply() + 6));
    }
}
