package com.bino.binoschristmas.client.scene;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.client.krampus.KrampusCinematic;
import com.bino.binoschristmas.client.reindeer.RudolphCinematic;
import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.function.BooleanSupplier;

// Liga ao jogo a cena do bau do treno e a micro cinematica de entrada (a camera vem do CameraSleighSceneMixin).
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public class SceneEvents {

    /** alguma cena do Christmas+ esta com a camera */
    static boolean cameraBusy() {
        return KrampusCinematic.active() || RudolphCinematic.active() || BoardingCam.active()
                || SleighChestScene.active() || FireplaceScene.active() || LetterScene.active();
    }

    // o Cinema+ nao roda cenas dele por cima das nossas. Por reflexao: o Christmas+ funciona sem ele (e com versoes antigas)
    public static void install() {
        try {
            Class.forName("com.bino.binoscinema.CinemaApi").getField("sceneElsewhereFn").set(null, (BooleanSupplier) SceneEvents::cameraBusy);
        } catch (ReflectiveOperationException ignored) { }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (event.getNewScreen() instanceof ContainerScreen cs && SleighChestScene.begin(cs.getMenu()))
            event.setNewScreen(new SleighChestScreen(cs.getTitle()));
        else if (event.getNewScreen() instanceof PauseScreen && Minecraft.getInstance().screen instanceof SleighChestScreen) event.setCanceled(true);
    }

    // clique na traseira do treno (onde o bau fica): a cena do bau comeca quando a janela abrir
    @SubscribeEvent
    public static void onInteractAt(PlayerInteractEvent.EntityInteractSpecific event) {
        if (!event.getLevel().isClientSide() || !(event.getTarget() instanceof SleighEntity s)) return;
        Vec3 local = event.getLocalPos().yRot(s.getYRot() * Mth.DEG_TO_RAD);
        if (local.z < -0.95) SleighChestScene.clicked(s);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (!SleighChestScene.active()) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) SceneKit.capture(event);
        else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            MultiBufferSource.BufferSource buf = Minecraft.getInstance().renderBuffers().bufferSource();
            SleighChestScene.render(event.getPoseStack(), buf, event.getCamera());
            buf.endBatch();
        }
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (SleighChestScene.active() && event.usedConfiguredFov()) event.setFOV(SleighChestScene.fov(event.getFOV()));
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) { if (SleighChestScene.active() || BoardingCam.weight > 0.01) event.setCanceled(true); }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) { if (SleighChestScene.active() || BoardingCam.weight > 0.3) event.setCanceled(true); }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) { SleighChestScene.movementInput(event.getInput()); }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) { SleighChestScene.tick(); BoardingCam.tick(); }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) { SleighChestScene.abort(); }
}
