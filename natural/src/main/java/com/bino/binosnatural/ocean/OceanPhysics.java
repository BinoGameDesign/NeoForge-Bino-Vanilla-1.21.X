package com.bino.binosnatural.ocean;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

// Quem boia nas ondas (02/12). Os barcos ficam no BoatMixin. Aqui: itens, mobs que boiam e o jogador nadando na
// superficie. Cada um e' puxado para a altura da onda embaixo dele (como uma mola com freio), e na tempestade a agua
// empurra de lado (o movimento da agua na crista).
//  - Mobs: no servidor (e' la que eles se mexem). Itens: nos dois lados.
//  - Jogador: no proprio cliente dele (quem mexe o jogador e' o cliente); mais suave, sem brigar com o nado.
//    No servidor so cuida do ar: com a cabeca acima da onda (no vale) o jogador nao se afoga.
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
        if (player) {
            Player p = (Player) ent;
            if (p.isSpectator() || p.getAbilities().flying) return;
            if (!level.isClientSide) { air(p); return; }
            if (!p.isLocalPlayer()) return;
        } else {
            // itens: nos dois lados (o cliente tambem preve o item caindo/boiando; sem isso ele treme); mobs: no servidor
            if (level.isClientSide && !(ent instanceof ItemEntity)) return;
            if (!(ent instanceof ItemEntity) && !(ent instanceof LivingEntity)) return;
            if (ent instanceof WaterAnimal || ent instanceof Drowned || ent instanceof Guardian) return;
        }
        int sea = level.getSeaLevel();
        double y = ent.getY();
        if (y < sea - 6 || y > sea + 6) return;   // longe da superficie: nem calcula
        Waves.State s = Waves.state(level, 0f);
        if (!s.active) return;
        double surf = Waves.surface(level, ent.getX(), ent.getZ(), 0f);
        if (Double.isNaN(surf)) return;

        // ate onde o corpo afunda: item quase todo para fora; mob pela metade; jogador ate o peito
        double sink = ent instanceof ItemEntity ? 0.12 : player ? ent.getBbHeight() * 0.62 : ent.getBbHeight() * 0.5;
        double target = surf - sink;
        double off = target - y;
        if (off > 1.6 || off < -1.2) return;   // fundo demais (mergulhando) ou bem acima (pulando/caindo)

        Vec3 v = ent.getDeltaMovement();
        double vy;
        if (player) {
            Player p = (Player) ent;
            // (02/12) segurando espaco, encostado num bloco (para subir nele), agachado ou nadando: o jogo manda.
            // Antes a mola segurava o jogador na onda e nao dava para sair da agua pulando.
            if (p.isShiftKeyDown() || p.isSwimming() || p.isFallFlying() || p.horizontalCollision || wantsUp.test(p)) return;
            vy = v.y + off * 0.06 - v.y * 0.08;
        } else {
            vy = v.y * 0.35 + off * 0.3;
        }
        // empurrao da agua (forte so na tempestade)
        double[] fl = Waves.flow(s, ent.getX(), ent.getZ(), Math.max(0, Waves.columnAmp(level, ent.getX(), ent.getZ())));
        double push = (player ? 0.0025 : 0.004) * (0.25 + s.storm * 1.5);
        ent.setDeltaMovement(v.x + fl[0] * push, vy, v.z + fl[1] * push);
        if (!player) ent.hasImpulse = true;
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
