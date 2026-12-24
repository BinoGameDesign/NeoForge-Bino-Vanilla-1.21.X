package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.client.CaneClient;
import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

// Liga o SleighRider ao desenho do jogador: gira o corpo inteiro e tira a mao normal da tela de quem esta com as redeas.
// LOWEST: so roda se ninguem cancelou o Pre, entao o Post sempre vem para fechar o pushPose.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class SleighRiderPose {
    private SleighRiderPose() {}
    private static int pushed;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void pre(RenderLivingEvent.Pre<?, ?> e) {
        if (!(e.getEntity() instanceof Player p) || !(p.getVehicle() instanceof SleighEntity s) || CaneClient.inGui()) return;
        e.getPoseStack().pushPose();
        e.getPoseStack().mulPose(SleighRider.tilt(p, s, e.getPartialTick()));
        pushed++;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void post(RenderLivingEvent.Post<?, ?> e) {
        if (pushed > 0 && e.getEntity() instanceof Player) { e.getPoseStack().popPose(); pushed--; }
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent e) { if (reinsInFirstPerson(Minecraft.getInstance().player)) e.setCanceled(true); }

    /** os bracos deste jogador sao desenhados pelo SleighRenderer (1a pessoa, com as redeas) */
    public static boolean reinsInFirstPerson(Player p) {
        return p != null && p.getVehicle() instanceof SleighEntity s && s.gripping(p) && SleighRider.firstPerson(p);
    }

    // o corpo visivel em 1a pessoa do Movement tambem tem bracos: sem isto apareciam dois pares.
    // Por reflexao porque o Christmas+ funciona sem o Movement (e com versoes antigas dele)
    static void hideMovementArms() {
        try {
            Class.forName("com.bino.binosmovement.client.FirstPersonBody").getField("armsElsewhereFn")
                    .set(null, (java.util.function.Predicate<Player>) SleighRiderPose::reinsInFirstPerson);
        } catch (ReflectiveOperationException ignored) { }   // sem o Movement: nao ha corpo em 1a pessoa
    }
}
