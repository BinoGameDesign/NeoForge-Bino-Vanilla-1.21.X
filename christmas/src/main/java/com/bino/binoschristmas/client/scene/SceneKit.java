package com.bino.binoschristmas.client.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

// (09/12) Copia, dentro do Christmas+, das pecas das cenas "estilo cinema" do Mining+/Vanilla+ (pedido do Bino: a cena
// do bau do treno funciona sem os outros mods): curvas, relogio, mouse -> raio, bracos com a skin, visual de menu do
// jogo e o "olhar em volta". Ideias de picking e de bracos inspiradas no Cinematic Interactions (MIT); codigo nosso.
public final class SceneKit {
    private SceneKit() {}

    // ---------------------------------------------------------------- tempo e curvas
    public static double clock() { return Util.getMillis() / 1000.0; }
    public static double clamp01(double t) { return t < 0 ? 0 : t > 1 ? 1 : t; }
    public static double window(double t, double a, double b) { return clamp01((t - a) / (b - a)); }
    public static double inOutCubic(double t) { t = clamp01(t); return t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2; }
    public static double hump(double t) { return Math.sin(Math.PI * clamp01(t)); }

    // ---------------------------------------------------------------- mouse -> raio (matrizes guardadas a cada quadro)
    private static final Matrix4f VIEW_PROJ = new Matrix4f(), INVERSE = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;
    private static boolean valid;

    public static void capture(RenderLevelStageEvent event) {
        VIEW_PROJ.set(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        VIEW_PROJ.invert(INVERSE);
        camera = event.getCamera().getPosition();
        valid = true;
    }

    public static double[] mouseNdc() {
        Minecraft mc = Minecraft.getInstance();
        double w = Math.max(1, mc.getWindow().getScreenWidth()), h = Math.max(1, mc.getWindow().getScreenHeight());
        return new double[]{mc.mouseHandler.xpos() / w * 2 - 1, 1 - mc.mouseHandler.ypos() / h * 2};
    }

    @Nullable
    public static Vec3[] ray() {
        if (!valid) return null;
        double[] ndc = mouseNdc();
        Vector4f near = INVERSE.transform(new Vector4f((float) ndc[0], (float) ndc[1], -1f, 1f));
        Vector4f far = INVERSE.transform(new Vector4f((float) ndc[0], (float) ndc[1], 1f, 1f));
        near.div(near.w); far.div(far.w);
        return new Vec3[]{camera.add(near.x, near.y, near.z), new Vec3(far.x - near.x, far.y - near.y, far.z - near.z).normalize()};
    }

    @Nullable
    public static double[] project(Vec3 world) {
        if (!valid) return null;
        Vector4f v = VIEW_PROJ.transform(new Vector4f((float) (world.x - camera.x), (float) (world.y - camera.y), (float) (world.z - camera.z), 1f));
        if (v.w <= 1e-4) return null;
        Minecraft mc = Minecraft.getInstance();
        double gw = mc.getWindow().getGuiScaledWidth(), gh = mc.getWindow().getGuiScaledHeight();
        return new double[]{(v.x / v.w * 0.5 + 0.5) * gw, (0.5 - v.y / v.w * 0.5) * gh};
    }

    // ---------------------------------------------------------------- olhar em volta (mouse na borda)
    public static final class Look {
        static final double EDGE = 0.9;
        private double up, side;
        public void update(double[] ndc, boolean active, double dt) {
            double k = 1 - Math.exp(-3.5 * dt);
            up += ((active && ndc[1] > EDGE ? 1 : 0) - up) * k;
            side += ((!active ? 0 : ndc[0] > EDGE ? 1 : ndc[0] < -EDGE ? -1 : 0) - side) * k;
        }
        public float pitch() { return -32f * (float) inOutCubic(up); }
        public float yaw() { return Math.signum((float) side) * 45f * (float) inOutCubic(Math.abs(side)); }
        public boolean busy(double[] ndc) { return up > 0.05 || Math.abs(side) > 0.05 || ndc[1] > EDGE || Math.abs(ndc[0]) > EDGE; }
    }

    // ---------------------------------------------------------------- bracos
    public static final class Spring {
        public Vec3 pos = Vec3.ZERO, vel = Vec3.ZERO;
        public boolean init;
        public void step(Vec3 target, double dt, double omega) {
            if (!init) { pos = target; vel = Vec3.ZERO; init = true; return; }
            int n = Math.max(1, (int) Math.ceil(dt / (1 / 120.0)));
            double h = dt / n;
            for (int i = 0; i < n; i++) {
                Vec3 acc = target.subtract(pos).scale(omega * omega).subtract(vel.scale(2 * omega * 0.92));
                vel = vel.add(acc.scale(h));
                pos = pos.add(vel.scale(h));
            }
        }
    }

    public static Vec3 forward(float yaw) { double r = Math.toRadians(yaw); return new Vec3(-Math.sin(r), 0, Math.cos(r)); }
    public static Vec3 rightOf(Vec3 f) { return new Vec3(-f.z, 0, f.x); }
    public static Vec3 shoulder(boolean right, Vec3 cam, float yaw) {
        Vec3 f = forward(yaw);
        return cam.add(rightOf(f).scale(right ? 0.42 : -0.42)).add(0, -0.6, 0).add(f.scale(0.02));
    }
    public static Vec3 hidden(boolean right, Vec3 cam, float yaw) { return shoulder(right, cam, yaw).add(forward(yaw).scale(0.1)).add(0, -0.08, 0); }

    public static void item(PoseStack ps, MultiBufferSource buf, ItemStack stack, Vec3 at, Vec3 cam, float yaw, float scale, int light) {
        Minecraft mc = Minecraft.getInstance();
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ps.mulPose(Axis.YP.rotationDegrees(180f - yaw));
        ps.mulPose(Axis.XP.rotationDegrees(-25f));
        ps.scale(scale, scale, scale);
        mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY, ps, buf, mc.level, 0);
        ps.popPose();
    }

    public static void arm(PoseStack ps, MultiBufferSource buf, Vec3 cam, Vec3 hand, Vec3 shoulder, boolean right, int light, Vec3 forward, LocalPlayer player) {
        arm(ps, buf, cam, hand, shoulder, right, light, forward, player, 0.5f);
    }
    /** thick = grossura (0,9375 = a do jogador) */
    public static void arm(PoseStack ps, MultiBufferSource buf, Vec3 cam, Vec3 hand, Vec3 shoulder, boolean right, int light, Vec3 forward, LocalPlayer player, float thick) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;
        Vec3 d = hand.subtract(shoulder);
        if (d.lengthSqr() < 1e-8) return;
        double length = d.length() + 0.12;
        d = d.normalize();
        Vec3 worldUp = new Vec3(0, 1, 0);
        Vec3 upPerp = worldUp.subtract(d.scale(worldUp.dot(d)));
        if (upPerp.lengthSqr() < 1e-6) upPerp = forward;
        upPerp = upPerp.normalize();
        Vec3 x = right ? upPerp.scale(-1) : upPerp;
        Vec3 z = x.cross(d);
        Quaternionf rot = new Matrix3f(new Vector3f((float) x.x, (float) x.y, (float) x.z), new Vector3f((float) d.x, (float) d.y, (float) d.z),
                new Vector3f((float) z.x, (float) z.y, (float) z.z)).getNormalizedRotation(new Quaternionf());
        ps.pushPose();
        ps.translate(shoulder.x - cam.x, shoulder.y - cam.y, shoulder.z - cam.z);
        ps.mulPose(rot);
        ps.scale(thick, (float) (length * 16.0 / 12.0), thick);
        ps.translate((right ? 5 : -5) / 16f, -0.03f, 0);
        if (right) renderer.renderRightHand(ps, buf, light, player);
        else renderer.renderLeftHand(ps, buf, light, player);
        ps.popPose();
    }

    // ---------------------------------------------------------------- visual dos menus do jogo (retangulos)
    public static final int TEXT = 0xFF404040, TEXT_DIM = 0xFF8A8A8A;
    public static void panel(GuiGraphics g, float xf, float yf, float wf, float hf) {
        int x = Math.round(xf), y = Math.round(yf), w = Math.round(wf), h = Math.round(hf), k = 0xFF000000;
        g.fill(x + 2, y, x + w - 2, y + 1, k); g.fill(x + 2, y + h - 1, x + w - 2, y + h, k);
        g.fill(x, y + 2, x + 1, y + h - 2, k); g.fill(x + w - 1, y + 2, x + w, y + h - 2, k);
        g.fill(x + 1, y + 1, x + 2, y + 2, k); g.fill(x + w - 2, y + 1, x + w - 1, y + 2, k);
        g.fill(x + 1, y + h - 2, x + 2, y + h - 1, k); g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, k);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, 0xFFC6C6C6); g.fill(x + 2, y + 1, x + w - 2, y + h - 1, 0xFFC6C6C6);
        g.fill(x + 2, y + 1, x + w - 3, y + 3, 0xFFFFFFFF); g.fill(x + 1, y + 2, x + 3, y + h - 3, 0xFFFFFFFF);
        g.fill(x + 3, y + h - 3, x + w - 2, y + h - 1, 0xFF555555); g.fill(x + w - 3, y + 3, x + w - 1, y + h - 2, 0xFF555555);
    }
    public static void slot(GuiGraphics g, int x, int y, int size) {
        g.fill(x, y, x + size, y + size, 0xFF8B8B8B);
        g.fill(x, y, x + size - 1, y + 1, 0xFF373737); g.fill(x, y, x + 1, y + size - 1, 0xFF373737);
        g.fill(x + 1, y + size - 1, x + size, y + size, 0xFFFFFFFF); g.fill(x + size - 1, y + 1, x + size, y + size, 0xFFFFFFFF);
    }
    public static void slotHover(GuiGraphics g, int x, int y, int size) {
        g.pose().pushPose(); g.pose().translate(0, 0, 300);
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0x80FFFFFF);
        g.pose().popPose();
    }
    public static void text(GuiGraphics g, Font font, String text, float x, float y, float scale, int col, boolean shadow) {
        g.pose().pushPose(); g.pose().translate(x, y, 0); g.pose().scale(scale, scale, 1f);
        g.drawString(font, text, 0, 0, col, shadow);
        g.pose().popPose();
    }
    public static void click() { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.6f)); }
}
