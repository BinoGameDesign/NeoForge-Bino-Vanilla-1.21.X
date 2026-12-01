package com.bino.binoscinema.client.cam;

import com.bino.binoscinema.BinosCinema;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

// (01/12) No fim da cena de dormir o personagem continua DEITADO na cama - so na imagem. O jogo ja o colocou de pe ao
// lado da cama quando a noite passou; aqui, so enquanto o jogador local e' desenhado, ele "volta" para a cama:
// a pose de dormir (PlayerSleepPoseMixin) e o desenho deslocado ate a cama. Nada muda de verdade (posicao, fisica).
// hide = o corpo nem e' desenhado (a camera esta dentro da cabeca deitada).
@EventBusSubscriber(modid = BinosCinema.MOD_ID, value = Dist.CLIENT)
public final class SleepVisual {
    private SleepVisual() {}

    private static BlockPos bed;
    private static boolean on, hide;
    /** true so durante o desenho do jogador local (o mixin da pose le isto) */
    public static boolean drawing;
    private static boolean pushed;

    static void set(BlockPos b, boolean lying, boolean hideBody) { bed = b; on = lying && b != null; hide = hideBody; }
    static void clear() { on = false; hide = false; bed = null; }

    public static BlockPos bed() { return bed; }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPre(RenderPlayerEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (!on || e.getEntity() != mc.player) return;
        if (hide) { e.setCanceled(true); return; }
        drawing = true;
        // o desenho ja esta na posicao do jogador: anda ate a cama (onde o jogo poe quem dorme)
        Vec3 at = e.getEntity().getPosition(e.getPartialTick());
        e.getPoseStack().pushPose();
        pushed = true;
        e.getPoseStack().translate(bed.getX() + 0.5 - at.x, bed.getY() + 0.6875 - at.y, bed.getZ() + 0.5 - at.z);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPost(RenderPlayerEvent.Post e) {
        if (e.getEntity() != Minecraft.getInstance().player) return;
        if (pushed) { e.getPoseStack().popPose(); pushed = false; }
        drawing = false;
    }
}
