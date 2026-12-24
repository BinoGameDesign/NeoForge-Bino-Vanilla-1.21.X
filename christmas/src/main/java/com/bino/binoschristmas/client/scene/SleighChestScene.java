package com.bino.binoschristmas.client.scene;

import com.bino.binoschristmas.sleigh.SleighEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// (09/12) Cena "estilo cinema" do BAU DO TRENO: a mesma do bau normal do Vanilla+ (pedido do Bino), copiada para o
// Christmas+ e adaptada ao bau que fica na traseira do treno (1 fileira de 9, mais largo e mais raso).
//  - A camera se debruca sobre o bau aberto; os itens aparecem espalhados la dentro.
//  - Clique num item = a mao pega e traz para o inventario (direito = metade). Clique na barra = guarda no bau.
//  - Esc, a tecla de inventario ou clicar fora do bau saem. Abrir agachado = janela classica.
//  - So comeca com o treno parado e reto (nao da para debrucar num treno voando).
public final class SleighChestScene {
    private SleighChestScene() {}

    public enum Phase { NONE, INTRO, ACTIVE, OUTRO }
    public static Phase phase = Phase.NONE;
    @Nullable static SleighEntity sleigh;
    static Vec3 center = Vec3.ZERO, fwd = new Vec3(0, 0, 1), right = new Vec3(1, 0, 0);
    static double phaseAt, activeAt = -100, denyAt = -100;
    static boolean leaving, serverClosed;
    @Nullable static CameraType savedCamera;
    static int lastSlot = -1;
    static List<ItemStack> snapshot = List.of();
    public static int hoverSlot = -1;
    public static boolean overBar;
    public static double weight;

    record Flying(ItemStack stack, Vec3 from, double start) {}
    static final List<Flying> flying = new ArrayList<>();
    record Placing(ItemStack stack, int slot, double start) {}
    static final List<Placing> placing = new ArrayList<>();
    static final double PLACE = 0.34, LEAN = 0.75, OUTRO = 0.6, FLY = 0.42;

    // medidas do bau do treno (blocos, a partir do centro de baixo do bau): 14x4x6 px no modelo, treno 1,6x e 1,3x mais largo
    static final double FLOOR = (11 - 7) / 16.0 * SleighEntity.SCALE + 0.012;
    static final double HALF_W = 6.6 / 16.0 * SleighEntity.SCALE * SleighEntity.WIDE, HALF_DEPTH = 2.6 / 16.0 * SleighEntity.SCALE;
    static final Vec3 LOCAL_CENTER = new Vec3(0, 7 / 16.0 * SleighEntity.SCALE, -13.25 / 16.0 * SleighEntity.SCALE);
    static int chestSlots() { return 9; }

    public static double clock() { return SceneKit.clock(); }
    public static boolean active() { return phase != Phase.NONE; }

    // clique na traseira do treno (quem guarda e o evento do cliente)
    @Nullable private static SleighEntity clicked;
    private static double clickedAt = -100;
    public static void clicked(SleighEntity s) { clicked = s; clickedAt = clock(); }

    // ---------------------------------------------------------------- inicio e fim
    public static boolean begin(ChestMenu menu) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || phase != Phase.NONE || player.isPassenger() || player.isShiftKeyDown()) return false;
        if (clicked == null || clock() - clickedAt > 1.0 || !clicked.isAlive() || menu.getRowCount() != 1) return false;
        SleighEntity s = clicked;
        if (s.getDeltaMovement().horizontalDistance() > 0.05 || Math.abs(s.getXRot()) > 8 || Math.abs(s.bank(1f)) > 8) return false;
        sleigh = s;
        frame(1f);
        phase = Phase.INTRO;
        phaseAt = clock();
        leaving = serverClosed = false;
        activeAt = denyAt = -100;
        hoverSlot = lastSlot = -1;
        overBar = false;
        flying.clear();
        placing.clear();
        snapshot = List.of();
        savedCamera = mc.options.getCameraType();
        if (!savedCamera.isFirstPerson()) mc.options.setCameraType(CameraType.FIRST_PERSON);
        SleighChestHands.begin();
        clicked = null;
        return true;
    }

    // centro e eixos do bau no mundo (o treno pode ter andado um pouquinho)
    static void frame(float pt) {
        SleighEntity s = sleigh;
        if (s == null) return;
        center = s.getPosition(pt).add(s.rot(LOCAL_CENTER, pt));
        Vec3 f = s.rot(new Vec3(0, 0, -1), pt);                  // a frente do bau olha para tras do treno
        fwd = new Vec3(f.x, 0, f.z).normalize();
        right = new Vec3(-fwd.z, 0, fwd.x).scale(-1);            // direita de quem olha o bau (de tras do treno)
    }

    public static void leave() {
        if (phase != Phase.INTRO && phase != Phase.ACTIVE) return;
        Minecraft mc = Minecraft.getInstance();
        leaving = true;
        startOutro(false);
        if (mc.player != null && mc.player.containerMenu instanceof ChestMenu m) {
            if (!m.getCarried().isEmpty()) giveBack();
            mc.player.connection.send(new ServerboundContainerClosePacket(m.containerId));
            mc.player.containerMenu = mc.player.inventoryMenu;
        }
        if (mc.screen instanceof SleighChestScreen) mc.setScreen(null);
    }

    public static void screenClosed() {
        if (leaving || phase == Phase.NONE || phase == Phase.OUTRO) return;
        Minecraft mc = Minecraft.getInstance();
        boolean byServer = true;
        if (mc.player != null && mc.player.containerMenu instanceof ChestMenu m) {
            byServer = false;
            if (!m.getCarried().isEmpty()) giveBack();
            mc.player.connection.send(new ServerboundContainerClosePacket(m.containerId));
            mc.player.containerMenu = mc.player.inventoryMenu;
        }
        startOutro(byServer);
    }

    private static void startOutro(boolean byServer) { phase = Phase.OUTRO; phaseAt = clock(); serverClosed = byServer; }

    private static void finish() {
        Minecraft mc = Minecraft.getInstance();
        phase = Phase.NONE;
        leaving = false;
        flying.clear();
        snapshot = List.of();
        sleigh = null;
        if (savedCamera != null && !savedCamera.isFirstPerson()) mc.options.setCameraType(savedCamera);
        savedCamera = null;
    }

    public static void abort() { phase = Phase.NONE; leaving = false; flying.clear(); sleigh = null; }

    public static void tick() {
        if (phase == Phase.NONE) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || sleigh == null || !sleigh.isAlive()) { if (phase != Phase.NONE && mc.screen instanceof SleighChestScreen) mc.setScreen(null); abort(); return; }
        double now = clock();
        if (phase == Phase.OUTRO) { if (now - phaseAt >= OUTRO) finish(); return; }
        if (!(player.containerMenu instanceof ChestMenu)) return;
        if (phase == Phase.INTRO && now - phaseAt >= LEAN) {
            phase = Phase.ACTIVE;
            phaseAt = activeAt = now;
            float yaw = (float) Math.toDegrees(Math.atan2(fwd.x, -fwd.z));   // olhando para o bau
            player.setYRot(yaw); player.yHeadRot = yaw; player.yBodyRot = yaw;
            player.setXRot(40f);
        }
    }

    public static void movementInput(Input input) {
        if (phase == Phase.NONE) return;
        input.leftImpulse = 0; input.forwardImpulse = 0;
        input.jumping = false; input.shiftKeyDown = false;
        input.up = input.down = input.left = input.right = false;
    }

    // ---------------------------------------------------------------- geometria
    static Vec3 local(double x, double y, double z) { return center.add(right.scale(x)).add(0, y, 0).add(fwd.scale(z)); }

    private static final Map<Integer, double[]> TARGET = new HashMap<>();
    private static final Map<Integer, Vec3> SHOWN = new HashMap<>();
    static double itemSize = 0.2;
    static final double MAX_ITEM = 0.2;
    private static double lastLayout;

    static void layout(List<Integer> occupied) {
        TARGET.clear();
        int n = occupied.size();
        if (n == 0) return;
        double w = 2 * HALF_W - 0.04, d = 2 * HALF_DEPTH;
        int cols = Math.max(1, (int) Math.ceil(Math.sqrt(n * w / d)));
        int rws = (int) Math.ceil(n / (double) cols);
        double cw = w / cols, cd = d / rws;
        itemSize = Mth.clamp(Math.min(cw * 1.35, cd * 1.1), 0.1, MAX_ITEM);
        for (int k = 0; k < n; k++) {
            int slot = occupied.get(k), c = k % cols, r = k / cols;
            int inRow = r == rws - 1 ? n - r * cols : cols;
            double rowOff = (cols - inRow) * cw / 2;
            long h = (slot + 1) * 0x9E3779B97F4A7C15L;
            double jx = (((h >>> 16) & 255) / 255.0 - 0.5) * 0.4 * cw;
            double jz = (((h >>> 24) & 255) / 255.0 - 0.5) * 0.4 * cd;
            double yaw = ((h >>> 40) & 63) - 32;
            TARGET.put(slot, new double[]{-w / 2 + rowOff + (c + 0.5) * cw + jx, -d / 2 + (r + 0.5) * cd + jz, yaw});
        }
    }

    private static void smooth() {
        double now = clock(), dt = Mth.clamp(now - lastLayout, 0, 0.1);
        lastLayout = now;
        double a = 1 - Math.exp(-12 * dt);
        SHOWN.keySet().removeIf(k -> !TARGET.containsKey(k));
        for (var e : TARGET.entrySet()) {
            Vec3 t = local(e.getValue()[0], FLOOR, e.getValue()[1]);
            Vec3 cur = SHOWN.get(e.getKey());
            SHOWN.put(e.getKey(), cur == null ? t : cur.add(t.subtract(cur).scale(a)));
        }
    }

    static Vec3 cellPoint(int slot) {
        Vec3 v = SHOWN.get(slot);
        if (v != null) return v;
        double[] t = TARGET.get(slot);
        return t != null ? local(t[0], FLOOR, t[1]) : local(0, FLOOR, 0);
    }

    static float itemYaw(int slot) { double[] t = TARGET.get(slot); return t == null ? 0f : (float) t[2]; }

    @Nullable
    static double[] onFloor() {
        Vec3[] ray = SceneKit.ray();
        if (ray == null || Math.abs(ray[1].y) < 1e-4) return null;
        double y = center.y + FLOOR + 0.03;
        double k = (y - ray[0].y) / ray[1].y;
        if (k <= 0) return null;
        Vec3 d = ray[0].add(ray[1].scale(k)).subtract(center);
        return new double[]{d.dot(right), d.dot(fwd)};
    }

    public static void updateHover() {
        hoverSlot = -1;
        if (phase != Phase.ACTIVE) return;
        Vec3[] ray = SceneKit.ray();
        if (ray == null) return;
        double best = Double.MAX_VALUE;
        for (int slot : TARGET.keySet()) {
            Vec3 to = cellPoint(slot).add(0, itemSize * 0.25, 0).subtract(ray[0]);
            double along = to.dot(ray[1]);
            if (along <= 0) continue;
            double off = to.subtract(ray[1].scale(along)).length();
            if (off < itemSize * 0.6 && off < best) { best = off; hoverSlot = slot; }
        }
    }

    // ---------------------------------------------------------------- camera
    public record Pose(Vec3 pos, float yaw, float pitch) {}
    private static double parX, parY, lastFrame, focusW;
    private static final SceneKit.Look LOOK = new SceneKit.Look();
    @Nullable private static Vec3 lastFocus;

    static Pose scenePose() {
        Vec3 eye = local(0, FLOOR + 1.12, 0.86);   // (24/12) mais perto: o braco alcanca o bau no tamanho normal, sem esticar
        Vec3 lookAt = local(0, FLOOR, -0.02);
        Vec3 focus = hoverSlot >= 0 && phase == Phase.ACTIVE ? cellPoint(hoverSlot) : null;
        focusW += ((focus != null ? 1 : 0) - focusW) * (1 - Math.exp(-5 * Mth.clamp(clock() - lastFrame, 0, 0.1)));
        if (focus != null) lastFocus = focus;
        if (lastFocus != null && focusW > 0.001) lookAt = lookAt.add(lastFocus.subtract(lookAt).scale(0.18 * focusW));
        Vec3 look = lookAt.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z)));
        double t = clock(), dt = Mth.clamp(t - lastFrame, 0, 0.1);
        lastFrame = t;
        double[] ndc = phase == Phase.ACTIVE ? SceneKit.mouseNdc() : new double[]{0, 0};
        parX += (Mth.clamp(ndc[0], -1, 1) - parX) * (1 - Math.exp(-4 * dt));
        parY += (Mth.clamp(ndc[1], -1, 1) - parY) * (1 - Math.exp(-4 * dt));
        eye = eye.add(0, Math.sin(t * 1.3) * 0.0035, 0);
        yaw += (float) (Math.sin(t * 0.61) * 0.16 + parX * 1.1);
        pitch += (float) (Math.sin(t * 0.83 + 1.1) * 0.13 - parY * 0.8);
        LOOK.update(ndc, phase == Phase.ACTIVE, dt);
        pitch += LOOK.pitch();
        yaw += LOOK.yaw();
        return new Pose(eye, yaw, pitch);
    }

    @Nullable
    public static Pose override(Vec3 livePos, float liveYaw, float livePitch, float pt) {
        if (phase == Phase.NONE) { weight = 0; return null; }
        frame(pt);
        double now = clock();
        double w = switch (phase) {
            case INTRO -> SceneKit.inOutCubic((now - phaseAt) / LEAN);
            case ACTIVE -> 1;
            default -> 1 - SceneKit.inOutCubic((now - phaseAt) / OUTRO);
        };
        weight = w;
        Pose s = scenePose();
        if (w <= 0.0001) return null;
        Vec3 p = livePos.add(s.pos().subtract(livePos).scale(w));
        float yaw = liveYaw + Mth.wrapDegrees(s.yaw() - liveYaw) * (float) w;
        float pitch = Mth.lerp((float) w, livePitch, s.pitch());
        return new Pose(p, yaw, pitch);
    }

    public static double fov(double vanilla) { return Mth.lerp(weight, vanilla, 56.0); }

    // ---------------------------------------------------------------- menu
    @Nullable
    static ChestMenu menu() { LocalPlayer p = Minecraft.getInstance().player; return p != null && p.containerMenu instanceof ChestMenu m ? m : null; }
    static ItemStack slot(int i) { ChestMenu m = menu(); return m == null || i < 0 || i >= m.slots.size() ? ItemStack.EMPTY : m.getSlot(i).getItem(); }
    static ItemStack carried() { ChestMenu m = menu(); return m == null ? ItemStack.EMPTY : m.getCarried(); }

    static void slotClick(int slot, int button, boolean shift) {
        Minecraft mc = Minecraft.getInstance();
        ChestMenu m = menu();
        if (m == null || mc.gameMode == null || mc.player == null) return;
        mc.gameMode.handleInventoryMouseClick(m.containerId, slot, button, shift ? ClickType.QUICK_MOVE : ClickType.PICKUP, mc.player);
        SleighChestHands.tap();
    }

    public static boolean outside() {
        if (phase != Phase.ACTIVE || hoverSlot >= 0 || !carried().isEmpty()) return false;
        double[] p = onFloor();
        if (p == null) return !LOOK.busy(SceneKit.mouseNdc());
        return Math.abs(p[0]) > HALF_W + 0.12 || p[1] < -HALF_DEPTH - 0.12 || p[1] > HALF_DEPTH + 0.18;
    }

    public static void click(int button, boolean shift) {
        if (phase != Phase.ACTIVE) return;
        ItemStack held = carried();
        if (!held.isEmpty()) {
            if (hoverSlot >= 0 && hoverSlot < chestSlots()) slotClick(hoverSlot, button, false);
            else giveBack();
            return;
        }
        if (hoverSlot < 0 || hoverSlot >= chestSlots()) return;
        ItemStack there = slot(hoverSlot);
        if (there.isEmpty()) return;
        if (button == 1 && there.getCount() > 1) {
            flying.add(new Flying(there.copyWithCount((there.getCount() + 1) / 2), cellPoint(hoverSlot), clock()));
            slotClick(hoverSlot, 1, false);
            giveBack();
        } else {
            flying.add(new Flying(there.copy(), cellPoint(hoverSlot), clock()));
            slotClick(hoverSlot, 0, true);
        }
        sound(SoundEvents.ITEM_PICKUP, 0.3f, 1.25f);
    }

    public static void barClick(int slot, int button, boolean shift) {
        if (phase != Phase.ACTIVE) return;
        if (!carried().isEmpty()) { slotClick(slot, button, false); lastSlot = slot; return; }
        ItemStack s = slot(slot);
        if (s.isEmpty()) return;
        int n = chestSlots();
        int[] before = new int[n];
        for (int i = 0; i < n; i++) before[i] = slot(i).getCount();
        slotClick(slot, 0, true);
        lastSlot = slot;
        int target = -1;
        for (int i = 0; i < n && target < 0; i++) if (slot(i).getCount() > before[i]) target = i;
        if (target < 0) { denyAt = clock(); return; }
        placing.add(new Placing(s.copy(), target, clock()));
        sound(SoundEvents.BUNDLE_INSERT, 0.35f, 1.2f);
    }

    static Vec3 placingAt(Placing pl, Vec3 cam, float yaw, double now) {
        double u = SceneKit.inOutCubic(SceneKit.window(now - pl.start(), 0, PLACE));
        Vec3 from = cam.add(SceneKit.forward(yaw).scale(0.4)).add(0, -0.3, 0);
        Vec3 to = cellPoint(pl.slot()).add(0, 0.02, 0);
        return from.add(to.subtract(from).scale(u)).add(0, 0.12 * SceneKit.hump(u), 0);
    }

    static void giveBack() {
        ChestMenu m = menu();
        if (m == null) return;
        ItemStack held = m.getCarried();
        int first = chestSlots(), target = -1;
        if (lastSlot >= first && lastSlot < m.slots.size()) {
            ItemStack there = m.getSlot(lastSlot).getItem();
            if (there.isEmpty() || ItemStack.isSameItemSameComponents(there, held)) target = lastSlot;
        }
        for (int i = first; i < m.slots.size() && target < 0; i++) {
            ItemStack there = m.getSlot(i).getItem();
            if (ItemStack.isSameItemSameComponents(there, held) && there.getCount() < there.getMaxStackSize()) target = i;
        }
        for (int i = first; i < m.slots.size() && target < 0; i++) if (m.getSlot(i).getItem().isEmpty()) target = i;
        if (target >= 0) slotClick(target, 0, false);
        else denyAt = clock();
    }

    // ---------------------------------------------------------------- dicas
    public static String hint() {
        if (clock() - denyAt < 1.2) return "scene.binoschristmas.hint.full";
        return carried().isEmpty() ? "scene.binoschristmas.hint.take" : "scene.binoschristmas.hint.place";
    }
    private static String hintKey = "";
    private static double hintAt;
    public static float hintAlpha(String key) {
        double now = clock();
        if (!key.equals(hintKey)) { hintKey = key; hintAt = now; }
        double life = key.endsWith(".full") ? 1.1 : 3.0;
        return (float) (1 - SceneKit.window(now - hintAt, life, life + 0.5));
    }
    public static float leaveAlpha() { return activeAt < 0 ? 0f : (float) (1 - SceneKit.window(clock() - activeAt, 3.5, 4.2)); }

    // ---------------------------------------------------------------- desenho no mundo
    public static void render(PoseStack ps, MultiBufferSource buf, Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.options.getCameraType().isFirstPerson()) return;
        Vec3 cam = camera.getPosition();
        float yaw = camera.getYRot();
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(center.add(0, 1, 0)));
        double now = clock();
        if (phase == Phase.ACTIVE || phase == Phase.INTRO) {
            List<ItemStack> list = new ArrayList<>();
            for (int i = 0; i < chestSlots(); i++) list.add(slot(i));
            snapshot = list;
        }
        boolean showItems = phase != Phase.OUTRO || (!serverClosed && now - phaseAt < 0.2);
        List<Integer> occ = new ArrayList<>();
        for (int i = 0; i < snapshot.size(); i++) if (!snapshot.get(i).isEmpty()) occ.add(i);
        layout(occ);
        smooth();
        int itemLight = LightTexture.pack(Math.max(LightTexture.block(light), 11), LightTexture.sky(light));
        if (showItems) {
            float camYaw = (float) Math.toDegrees(Math.atan2(fwd.x, -fwd.z));
            placing.removeIf(pl -> now - pl.start() > PLACE);
            for (int i = 0; i < snapshot.size(); i++) {
                ItemStack s = snapshot.get(i);
                final int slotI = i;
                if (s.isEmpty() || placing.stream().anyMatch(pl -> pl.slot() == slotI)) continue;
                boolean hov = i == hoverSlot && carried().isEmpty();
                Vec3 at = cellPoint(i).add(0, hov ? 0.035 + Math.sin(now * 5) * 0.006 : 0, 0);
                float k = (float) (itemSize * 2) * (hov ? 1.15f : 1f);
                drawItem(ps, buf, s, at, cam, camYaw + itemYaw(i), -62f, k, itemLight);
            }
        }
        SleighChestHands.render(ps, buf, cam, yaw, light);
        for (Placing pl : placing) drawItem(ps, buf, pl.stack(), placingAt(pl, cam, yaw, now), cam, yaw, -30f, 0.32f, itemLight);
        if (!flying.isEmpty()) {
            flying.removeIf(fl -> now - fl.start() > FLY);
            for (Flying fl : flying) {
                double u = SceneKit.window(now - fl.start(), 0, FLY);
                drawItem(ps, buf, fl.stack(), flyingAt(fl, cam, yaw, now), cam, yaw, -25f, 0.3f * (float) (1 - 0.6 * u), itemLight);
            }
        }
    }

    static Vec3 flyingAt(Flying fl, Vec3 cam, float yaw, double now) {
        Vec3 to = cam.add(SceneKit.forward(yaw).scale(0.3)).add(0, -0.35, 0);
        double u = SceneKit.window(now - fl.start(), 0.1, FLY);
        return fl.from().add(to.subtract(fl.from()).scale(u * u)).add(0, 0.14 * SceneKit.hump(u), 0);
    }

    public static void drawItem(PoseStack ps, MultiBufferSource buf, ItemStack stack, Vec3 at, Vec3 cam, float faceYaw, float tilt, float scale, int light) {
        Minecraft mc = Minecraft.getInstance();
        boolean block = mc.getItemRenderer().getModel(stack, mc.level, null, 0).isGui3d();
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ps.mulPose(Axis.YP.rotationDegrees(180f - faceYaw));
        if (block) scale *= 1.4f;
        else ps.mulPose(Axis.XP.rotationDegrees(tilt));
        ps.scale(scale, scale, scale);
        mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY, ps, buf, mc.level, 0);
        ps.popPose();
    }

    static void sound(SoundEvent ev, float vol, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.level.playLocalSound(center.x, center.y + 0.6, center.z, ev, SoundSource.NEUTRAL, vol, pitch, false);
    }
}
