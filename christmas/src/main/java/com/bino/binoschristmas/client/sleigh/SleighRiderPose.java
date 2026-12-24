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
        float b = s.swapping(p) ? 1 : s.boarding(p, pt);
        // de frente para o treno ate pisar no patim; vira para a frente enquanto passa a perna
        float turn = b < 1 ? -s.seatSide(p) * 90f * (1 - SleighEntity.smooth((b - SleighEntity.B_OVER) / (SleighEntity.B_SIT - SleighEntity.B_OVER))) : 0f;
        // (24/12) inclina para a frente subindo (pe no patim ate passar a perna), mais no meio
        float lean = b > SleighEntity.B_STEP && b < SleighEntity.B_SIT ? 16f * Mth.sin((b - SleighEntity.B_STEP) / (SleighEntity.B_SIT - SleighEntity.B_STEP) * Mth.PI) : 0f;
        if (Math.abs(pitch) + Math.abs(roll) + Math.abs(turn) + lean < 0.01f) return;
        float frame = 180f - Mth.rotLerp(pt, s.yRotO, s.getYRot());   // inclina no espaco do treno (igual ao SleighRenderer)
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(frame));
        ps.mulPose(Axis.XP.rotationDegrees(-pitch));
        ps.mulPose(Axis.ZP.rotationDegrees(-roll));
        ps.mulPose(Axis.YP.rotationDegrees(turn));
        ps.mulPose(Axis.XP.rotationDegrees(-lean));   // no sentido para onde o corpo olha (como o voo de elytra do jogo)
        ps.mulPose(Axis.YP.rotationDegrees(-frame));
        pushed++;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void post(RenderLivingEvent.Post<?, ?> e) {
        if (pushed > 0 && e.getEntity() instanceof Player) { e.getPoseStack().popPose(); pushed--; }
    }
}
