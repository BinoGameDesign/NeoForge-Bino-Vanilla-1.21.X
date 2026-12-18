package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.client.CaneClient;
import com.bino.binoschristmas.sleigh.SleighEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

// (18/12) Jogador sentado no treno: o corpo inclina junto com o treno (nariz, curvas e o tremor), como as renas.
// Subindo no treno: o corpo comeca de lado, virado para o treno, e vira para a frente ao passar a perna e sentar.
// LOWEST: so roda se ninguem cancelou o Pre, entao o Post sempre vem para fechar o pushPose.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class SleighRiderPose {
    private SleighRiderPose() {}
    private static int pushed;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void pre(RenderLivingEvent.Pre<?, ?> e) {
        if (!(e.getEntity() instanceof Player p) || !(p.getVehicle() instanceof SleighEntity s) || CaneClient.inGui()) return;
        float pt = e.getPartialTick();
        float pitch = s.pitch(pt) + s.shakePitch(pt), roll = s.bank(pt) + s.shakeRoll(pt);
        float b = s.boarding(p, pt);
        float turn = b < 1 ? -s.seatSide(p) * 90f * (1 - SleighEntity.smooth((b - 0.45f) / 0.45f)) : 0f;
        if (Math.abs(pitch) + Math.abs(roll) + Math.abs(turn) < 0.01f) return;
        float frame = 180f - Mth.rotLerp(pt, s.yRotO, s.getYRot());   // inclina no espaco do treno (igual ao SleighRenderer)
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(frame));
        ps.mulPose(Axis.XP.rotationDegrees(-pitch));
        ps.mulPose(Axis.ZP.rotationDegrees(-roll));
        ps.mulPose(Axis.YP.rotationDegrees(turn - frame));
        pushed++;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void post(RenderLivingEvent.Post<?, ?> e) {
        if (pushed > 0 && e.getEntity() instanceof Player) { e.getPoseStack().popPose(); pushed--; }
    }
}
