package com.bino.binoscinema.client.cam;

import com.bino.binoscinema.BinosCinema;
import com.bino.binoscinema.CinemaConfig;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

// Quando cada cena de camera comeca (30/11): entrar no mundo, morte, renascer, teleporte longo, dormir, conversa de troca,
// mirante e AFK.
@EventBusSubscriber(modid = BinosCinema.MOD_ID, value = Dist.CLIENT)
public final class Detect {
    private Detect() {}

    private static boolean deadSeen;
    private static LocalPlayer lastPlayer;
    private static Vec3 lastPos;
    private static int pearlTicks, sleepTicks, stillTicks;
    private static long lastDay = -1;
    private static long lastInput = Util.getMillis();
    private static double mouseX = Double.NaN, mouseY;
    private static boolean summitChecked, joinPending;

    /** alguem apertou uma tecla/botao (AFK) */
    static void input() { lastInput = Util.getMillis(); }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        if (!com.bino.binoscinema.CinemaConfig.enabled()) { if (CineCam.live()) CineCam.stop(0f); return; }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        SlowMo.tick();
        if (p == null || mc.level == null) { lastPlayer = null; lastPos = null; lastDay = -1; return; }
        Shot cur = CineCam.current();

        // ---- entrou no mundo: a camera desce do ceu ate o personagem (quando a tela de carregamento fecha)
        if (joinPending && mc.screen == null) {
            joinPending = false;
            if (CinemaConfig.joinCam()) CineCam.start(new ArrivalShot(false));
        }

        // ---- morte
        if (p.isDeadOrDying()) {
            if (!deadSeen && CinemaConfig.deathCam()) {
                deadSeen = true;
                if (CineCam.start(new DeathShot(p)) && CinemaConfig.deathSlowMo()) SlowMo.start(1.6f, 6f);
            }
        } else deadSeen = false;

        // ---- teleporte (no mesmo mundo; pela subida do mapa, ou um salto longo que nao foi perola)
        for (Entity en : mc.level.entitiesForRendering())
            if (en instanceof ThrownEnderpearl pearl && pearl.getOwner() == p) { pearlTicks = 6; break; }
        if (pearlTicks > 0) pearlTicks--;
        Vec3 pos = p.position();
        if (lastPlayer == p && lastPos != null && CinemaConfig.teleportCam() && !p.isDeadOrDying()) {
            double d = pos.distanceTo(lastPos);
            if (cur instanceof RiseShot r && r.fired && r.firePos != null && pos.distanceTo(r.firePos) > 3) {
                CineCam.stop(0f);
                CineCam.start(new ArrivalShot(false));
            } else if (d > 64 && pearlTicks == 0 && !(cur instanceof RiseShot)) {
                CineCam.start(new ArrivalShot(false));
            }
        }
        lastPlayer = p;
        lastPos = pos;

        // ---- dormir e a noite passando
        sleepTicks = p.isSleeping() ? sleepTicks + 1 : 0;
        if (sleepTicks == 30 && CinemaConfig.sleepCam()) CineCam.start(new SleepShot(p));
        long day = mc.level.getDayTime();
        if (lastDay >= 0 && day - lastDay > 1000 && CineCam.current() instanceof SleepShot s) s.startLapse(lastDay, day);
        lastDay = day;

        // ---- AFK: mouse mexendo ou tecla segurada contam como mexer
        double mx = mc.mouseHandler.xpos(), my = mc.mouseHandler.ypos();
        if (Double.isNaN(mouseX) || Math.abs(mx - mouseX) > 0.5 || Math.abs(my - mouseY) > 0.5) {
            if (!Double.isNaN(mouseX)) { input(); CineCam.mouseMoved(); }
            mouseX = mx; mouseY = my;
        }
        var o = mc.options;
        if (o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown() || o.keyJump.isDown()
                || o.keyShift.isDown() || o.keyAttack.isDown() || o.keyUse.isDown()) input();
        if (mc.screen != null || CineCam.yields()) input();   // vendo uma cena do Christmas+ nao e' AFK
        if (CinemaConfig.afkCam() && CineCam.current() == null && !p.isDeadOrDying() && !p.isSleeping()
                && Util.getMillis() - lastInput > CinemaConfig.afkSeconds() * 1000L)
            CineCam.start(new AfkShot(p));

        // ---- mirante: parado num cume alto (pode olhar em volta), uma vez por lugar
        boolean still = p.onGround() && p.getDeltaMovement().horizontalDistanceSqr() < 1e-4 && mc.screen == null && !CineCam.yields()
                && !(o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown());
        stillTicks = still ? stillTicks + 1 : 0;
        if (stillTicks == 0) summitChecked = false;
        if (stillTicks >= 80 && !summitChecked && CinemaConfig.viewpointCam() && CineCam.current() == null) {
            summitChecked = true;
            if (Viewpoints.isSummit(mc.level, p) && !Viewpoints.seenNear(mc, p)) {
                Viewpoints.remember(mc, p);
                CineCam.start(new ViewpointShot(p, Viewpoints.title(mc, p)));
            }
        }
    }

    // ---- renasceu (o jogador e' trocado por um novo)
    @SubscribeEvent
    public static void onClone(ClientPlayerNetworkEvent.Clone e) {
        lastPos = null;
        lastPlayer = null;
        SlowMo.stop();
        if (e.getOldPlayer().isDeadOrDying() || deadSeen) {
            deadSeen = false;
            CineCam.stop(0f);
            if (CinemaConfig.respawnCam()) CineCam.start(new ArrivalShot(true));
        }
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn e) {
        joinPending = true;
        lastPos = null;
        lastPlayer = null;
        Viewpoints.reset();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        SlowMo.stop();
        CineCam.stop(0f);
        TimeLapse.clear();
    }

    // ---- dormindo com a camera la fora: a tela da cama (chat e "Levantar da cama") nao aparece por cima da cena
    //      (continua aberta: Esc ou o botao continuam funcionando)
    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Pre e) {
        if (e.getScreen() instanceof net.minecraft.client.gui.screens.InBedChatScreen && CineCam.current() instanceof SleepShot)
            e.setCanceled(true);
    }

    // ---- conversa de troca
    @SubscribeEvent
    public static void onScreen(ScreenEvent.Opening e) {
        if (!(e.getNewScreen() instanceof MerchantScreen) || !CinemaConfig.tradeCam()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Entity who = mc.crosshairPickEntity instanceof Merchant ? mc.crosshairPickEntity : null;
        if (who == null) {   // o mais perto, na frente
            double best = 36;
            for (Entity en : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(6), x -> x instanceof AbstractVillager)) {
                double d = en.distanceToSqr(mc.player);
                if (d < best) { best = d; who = en; }
            }
        }
        if (who != null) CineCam.start(new TradeShot(who));
    }
}
