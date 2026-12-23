package com.bino.binoschristmas.client.scene;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.chimney.FireplaceBlock;
import com.bino.binoschristmas.chimney.FireplaceBlockEntity;
import com.bino.binoschristmas.chimney.FireplaceFuel;
import com.bino.binoschristmas.client.bb.BBModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

// (15/12, pedido do Bino) Tela imersiva da lareira, como a bancada e o bau: clique direito na lareira com tabuas na
// mao -> a camera vai para a frente da lareira, o jogador fica parado e aparece o painel:
//   rodinha = quantas tabuas (e quanto tempo de fogo da); botao direito = colocar; botao esquerdo / Esc = sair.
// Ao colocar: a mao do jogador pega cada tabua (bbmodel/fireplace_plank.bbmodel) e joga no fogo, uma por vez:
// ate 5 tabuas, um movimento por tabua; com mais, o movimento repete 6 vezes. Faisca e estalo a cada tabua.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class FireplaceScene {
    private FireplaceScene() {}

    enum Phase { NONE, SELECT, PLACING }
    static final double IN = 0.55, OUT = 0.45, MOVE = 0.62;   // segundos
    static final ResourceLocation PLANK_TEX = BinosChristmas.id("textures/entity/fireplace_plank.png");

    private static Phase phase = Phase.NONE;
    @Nullable private static BlockPos pos;
    private static Direction facing = Direction.NORTH;
    private static int count = 1, moves;
    private static double startAt, placeAt, endAt = -1;
    static double weight;

    public static boolean active() { return phase != Phase.NONE || weight > 0.001; }

    static int available() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return 0;
        return p.getAbilities().instabuild ? 64 : Math.min(64, FireplaceFuel.planks(p));
    }

    static void begin(BlockPos at) {
        var mc = Minecraft.getInstance();
        if (!(mc.level.getBlockState(at).getBlock() instanceof FireplaceBlock)) return;
        pos = at.immutable();
        facing = mc.level.getBlockState(at).getValue(FireplaceBlock.FACING);
        count = Math.max(1, Math.min(available(), 4));
        phase = Phase.SELECT;
        startAt = SceneKit.clock();
        endAt = -1;
        SceneKit.click();
    }

    static void exit() {
        if (phase == Phase.NONE) return;
        phase = Phase.NONE;
        endAt = SceneKit.clock();
    }

    // ---------------------------------------------------------------- entrada
    @SubscribeEvent
    public static void onUse(InputEvent.InteractionKeyMappingTriggered e) {
        var mc = Minecraft.getInstance();
        if (phase != Phase.NONE) {   // dentro da cena: direito coloca, esquerdo sai
            e.setCanceled(true); e.setSwingHand(false);
            if (phase != Phase.SELECT) return;
            if (e.isAttack()) { exit(); SceneKit.click(); }
            else if (e.isUseItem() && available() > 0) place();
            return;
        }
        if (!e.isUseItem() || mc.player == null || mc.player.isShiftKeyDown() || mc.hitResult == null || mc.hitResult.getType() != HitResult.Type.BLOCK) return;
        BlockPos hit = ((BlockHitResult) mc.hitResult).getBlockPos();
        if (!(mc.level.getBlockState(hit).getBlock() instanceof FireplaceBlock)) return;
        if (!mc.player.getItemInHand(e.getHand()).is(ItemTags.PLANKS)) return;
        e.setCanceled(true); e.setSwingHand(false);
        begin(hit);
    }

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent e) {
        if (phase != Phase.SELECT) return;
        e.setCanceled(true);
        int d = e.getScrollDeltaY() > 0 ? 1 : e.getScrollDeltaY() < 0 ? -1 : 0;
        int step = net.minecraft.client.gui.screens.Screen.hasShiftDown() ? 8 : 1;
        int n = Mth.clamp(count + d * step, 1, Math.max(1, available()));
        if (n != count) { count = n; Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.4f, 0.35f)); }
    }

    @SubscribeEvent
    public static void onScreen(ScreenEvent.Opening e) {   // Esc sai da cena em vez de pausar
        if (phase != Phase.NONE && e.getNewScreen() instanceof PauseScreen) { e.setCanceled(true); if (phase == Phase.SELECT) exit(); }
    }

    @SubscribeEvent
    public static void onMovement(MovementInputUpdateEvent e) {
        if (phase == Phase.NONE) return;
        Input in = e.getInput();
        in.leftImpulse = 0; in.forwardImpulse = 0; in.jumping = false; in.shiftKeyDown = false;
        in.up = in.down = in.left = in.right = false;
    }

    static void place() {
        PacketDistributor.sendToServer(new FireplaceFuel.Add(pos, count));
        moves = count <= 5 ? count : 6;
        placeAt = SceneKit.clock();
        phase = Phase.PLACING;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (phase == Phase.NONE) return;
        if (mc.player == null || mc.level == null || pos == null || !(mc.level.getBlockState(pos).getBlock() instanceof FireplaceBlock)
                || mc.player.distanceToSqr(pos.getCenter()) > 8 * 8) { phase = Phase.NONE; endAt = SceneKit.clock(); return; }
        if (phase == Phase.PLACING && SceneKit.clock() - placeAt > moves * MOVE + 0.35) exit();
        // cada tabua que cai: faisca, estalo e fumacinha
        if (phase == Phase.PLACING) {
            double t = SceneKit.clock() - placeAt;
            int k = (int) (t / MOVE);
            double f = (t - k * MOVE) / MOVE;
            if (k < moves && f > 0.5 && f < 0.5 + 0.05 / MOVE * 1.2 && dropped != k) {
                dropped = k;
                Vec3 fire = fire();
                mc.level.playLocalSound(fire.x, fire.y, fire.z, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.7f, 0.9f + mc.level.random.nextFloat() * 0.2f, false);
                mc.level.playLocalSound(fire.x, fire.y, fire.z, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.9f, 1f, false);
                for (int i = 0; i < 6; i++)
                    mc.level.addParticle(ChristmasRegistry.FIREPLACE_SPARK.get(), fire.x + (mc.level.random.nextDouble() - 0.5) * 0.3, fire.y + 0.1, fire.z,
                            facing.getStepX() * 0.05 + (mc.level.random.nextDouble() - 0.5) * 0.06, 0.12 + mc.level.random.nextDouble() * 0.08,
                            facing.getStepZ() * 0.05 + (mc.level.random.nextDouble() - 0.5) * 0.06);
                mc.level.addParticle(ParticleTypes.SMOKE, fire.x, fire.y + 0.2, fire.z, 0, 0.03, 0);
            }
        } else dropped = -1;
    }
    private static int dropped = -1;

    // ---------------------------------------------------------------- camera
    static Vec3 front() { return new Vec3(facing.getStepX(), 0, facing.getStepZ()); }
    static Vec3 fire() { return pos.getCenter().add(0, -0.18, 0).add(front().scale(0.05)); }

    public record Pose(Vec3 pos, float yaw, float pitch) {}

    @Nullable
    public static Pose override(Vec3 live, float liveYaw, float livePitch, float pt) {
        if (pos == null) { weight = 0; return null; }
        double now = SceneKit.clock();
        double w = phase != Phase.NONE ? SceneKit.inOutCubic((now - startAt) / IN) : endAt < 0 ? 0 : 1 - SceneKit.inOutCubic((now - endAt) / OUT);
        weight = w;
        if (w <= 0.0001) { if (phase == Phase.NONE) pos = null; return null; }
        Vec3 eye = pos.getCenter().add(front().scale(1.45)).add(0, 0.42, 0);
        Vec3 look = fire().add(0, 0.08, 0).subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z)));
        Vec3 p = live.add(eye.subtract(live).scale(w));
        return new Pose(p, liveYaw + Mth.wrapDegrees(yaw - liveYaw) * (float) w, Mth.lerp((float) w, livePitch, pitch));
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        if (weight > 0.001 && e.usedConfiguredFov()) e.setFOV(Mth.lerp(weight, e.getFOV(), 60.0));
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent e) { if (weight > 0.01) e.setCanceled(true); }

    // (23/12) o corpo do jogador (o Movement desenha em 1a pessoa) fica colado na camera da cena: o bloco da mao tapava a tela.
    // HIGHEST: cancela antes de o Movement/Combat empilharem a pose (o Post, que desempilha, nao roda quando cancelado)
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBody(RenderPlayerEvent.Pre e) { if (weight > 0.01 && e.getEntity() == Minecraft.getInstance().player) e.setCanceled(true); }

    // ---------------------------------------------------------------- mao com a tabua
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (phase != Phase.PLACING || pos == null || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        Camera camera = e.getCamera();
        Vec3 cam = camera.getPosition();
        float yaw = camera.getYRot();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        double t = SceneKit.clock() - placeAt;
        int k = (int) (t / MOVE);
        double f = (t - k * MOVE) / MOVE;
        Vec3 fwd = SceneKit.forward(yaw), right = SceneKit.rightOf(fwd);
        Vec3 shoulder = SceneKit.shoulder(true, cam, yaw);
        Vec3 rest = cam.add(fwd.scale(0.55)).add(right.scale(0.32)).add(0, -0.42, 0);
        Vec3 fire = fire().add(0, 0.12, 0).add(right.scale(((k % 3) - 1) * 0.12));
        int light = LevelRenderer.getLightColor(mc.level, pos.relative(facing));
        BBModel plank = BBModel.get("fireplace_plank");
        // de 0 a 0,5: leva a tabua ate o fogo; de 0,5 a 1: volta vazia. A tabua solta cai nas toras.
        if (k < moves) {
            double reach = f < 0.5 ? SceneKit.inOutCubic(f / 0.5) : 1 - SceneKit.inOutCubic((f - 0.5) / 0.5);
            Vec3 hand = rest.lerp(fire.add(fwd.scale(-0.1)).add(0, 0.12, 0), reach).add(0, SceneKit.hump(reach) * 0.08, 0);
            SceneKit.arm(ps, buf, cam, hand, shoulder, true, LevelRenderer.getLightColor(mc.level, BlockPos.containing(hand)), fwd, player);
            if (f < 0.5 && plank != null) drawPlank(ps, buf, cam, hand.add(0, -0.06, 0), yaw, (float) (reach * 20), light, plank);
        }
        // tabuas ja jogadas: deitadas nas toras, sumindo devagar (viram fogo)
        for (int i = 0; i < Math.min(k + 1, moves); i++) {
            double since = t - (i * MOVE + MOVE * 0.5);
            if (since < 0 || plank == null) continue;
            double fall = Math.min(1, since / 0.15);
            Vec3 at = fire().add(right.scale(((i % 3) - 1) * 0.12)).add(0, 0.24 - 0.14 * fall + i * 0.012, 0);
            if (since < 1.2) drawPlank(ps, buf, cam, at, yaw + 90 + (i % 2) * 18, 0, light, plank);
        }
        buf.endBatch();
    }

    private static void drawPlank(PoseStack ps, MultiBufferSource buf, Vec3 cam, Vec3 at, float yaw, float tilt, int light, BBModel plank) {
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ps.mulPose(Axis.YP.rotationDegrees(180f - yaw));
        ps.mulPose(Axis.XP.rotationDegrees(tilt));
        ps.scale(1 / 16f, 1 / 16f, 1 / 16f);
        ps.translate(-8, 0, -8);
        plank.renderAs(ps, buf, light, OverlayTexture.NO_OVERLAY, PLANK_TEX, 0xFFFFFFFF, null);
        ps.popPose();
    }

    // ---------------------------------------------------------------- painel (estilo menus do jogo, como bau e bancada)
    @EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
    public static final class Layers {
        @SubscribeEvent
        public static void register(RegisterGuiLayersEvent e) { e.registerAboveAll(BinosChristmas.id("fireplace_scene"), FireplaceScene::hud); }
    }

    // na cena, so o nosso painel aparece
    @SubscribeEvent
    public static void onGuiLayer(RenderGuiLayerEvent.Pre e) {
        if (weight > 0.3 && !e.getName().equals(BinosChristmas.id("fireplace_scene"))) e.setCanceled(true);
    }

    static void hud(GuiGraphics g, DeltaTracker dt) {
        if (phase != Phase.SELECT || weight < 0.6) return;
        var mc = Minecraft.getInstance();
        var font = mc.font;
        int avail = available();
        int perMin = FireplaceBlockEntity.TICKS_PER_PLANK;
        double minutes = count * perMin / 1200.0;
        String time = minutes >= 1 ? String.format(java.util.Locale.ROOT, "%.1f", minutes).replace(".0", "").replace('.', ',') + " min" : (int) (minutes * 60) + " s";
        // (15/12, v2) painel pequeno: [tabuas] +6 min / tem 64, e as teclas em letra miuda
        Component fire = Component.translatable("fireplace.binoschristmas.scene.time", time);
        Component have = Component.translatable("fireplace.binoschristmas.scene.have", avail);
        String keys = Component.translatable("fireplace.binoschristmas.scene.keys").getString();
        float ks = 0.5f;
        int w = Math.max(Math.max(font.width(fire), font.width(have)) + 30, (int) (font.width(keys) * ks) + 12), h = 34;
        int x = (g.guiWidth() - w) / 2, y = g.guiHeight() - h - 10;
        SceneKit.panel(g, x, y, w, h);
        SceneKit.slot(g, x + 5, y + 5, 18);
        ItemStack icon = mc.player.getMainHandItem().is(ItemTags.PLANKS) ? mc.player.getMainHandItem().copyWithCount(count) : new ItemStack(Items.OAK_PLANKS, count);
        g.renderItem(icon, x + 6, y + 6);
        g.renderItemDecorations(font, icon, x + 6, y + 6);
        g.drawString(font, fire, x + 27, y + 6, 0xFFB04A10, false);
        SceneKit.text(g, font, have.getString(), x + 27, y + 16, 0.75f, SceneKit.TEXT_DIM, false);
        SceneKit.text(g, font, keys, x + 6, y + h - 8, ks, SceneKit.TEXT_DIM, false);
    }
}
