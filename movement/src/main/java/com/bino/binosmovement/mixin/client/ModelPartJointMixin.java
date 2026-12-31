package com.bino.binosmovement.mixin.client;

import com.bino.binosmovement.client.anim.Joint;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;

// Dobra a peca na junta (Joint): cada face que atravessa a junta e' cortada em duas, e o corte fica no meio do angulo
// (como a quina de uma moldura), entao nao abre buraco nem no cotovelo nem no joelho. Sem dobra, o jogo desenha normal.
// priority 500: entra antes do Sodium, que tambem troca o desenho das pecas.
@Mixin(value = ModelPart.class, priority = 500)
public abstract class ModelPartJointMixin implements Joint {
    @Shadow @Final private List<ModelPart.Cube> cubes;
    @Shadow @Final private Map<String, ModelPart> children;
    @Shadow public boolean visible;
    @Shadow public boolean skipDraw;
    @Shadow public abstract void translateAndRotate(PoseStack ps);

    @Unique private float binosmovement$bend, binosmovement$jointY = Joint.KNEE, binosmovement$grip;
    @Unique private List<float[]> binosmovement$quads;   // 4 cantos de 8: x, y, z, u, v e a normal

    public float binosmovement$bend() { return binosmovement$bend; }
    public float binosmovement$jointY() { return binosmovement$jointY; }
    public float binosmovement$grip() { return binosmovement$grip; }
    public void binosmovement$grip(float a) { binosmovement$grip = a; }
    public void binosmovement$bend(float a, float y) {
        binosmovement$bend = Math.abs(a) < 0.01f ? 0f : Mth.clamp(a, -2.36f, 2.36f);   // 135 graus
        binosmovement$jointY = y;
    }

    @Inject(method = "copyFrom", at = @At("TAIL"))
    private void binosmovement$copy(ModelPart o, CallbackInfo ci) {
        binosmovement$bend(Joint.of(o).binosmovement$bend(), Joint.of(o).binosmovement$jointY());
        binosmovement$grip = Joint.of(o).binosmovement$grip();
    }

    @Inject(method = "loadPose", at = @At("TAIL"))
    private void binosmovement$reset(PartPose pose, CallbackInfo ci) { binosmovement$bend = 0f; binosmovement$grip = 0f; }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At("HEAD"), cancellable = true)
    private void binosmovement$renderBent(PoseStack ps, VertexConsumer out, int light, int overlay, int color, CallbackInfo ci) {
        if (binosmovement$bend == 0f || !visible) return;
        ci.cancel();
        ps.pushPose();
        translateAndRotate(ps);
        if (!skipDraw) binosmovement$draw(ps.last(), out, light, overlay, color);
        for (ModelPart c : children.values()) {
            ps.pushPose();
            if (c.y > binosmovement$jointY) Joint.rotate(ps, binosmovement$jointY, binosmovement$bend);
            c.render(ps, out, light, overlay, color);
            ps.popPose();
        }
        ps.popPose();
    }

    @Unique
    private void binosmovement$draw(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
        if (binosmovement$quads == null) {
            Joint.Capture c = new Joint.Capture();
            PoseStack.Pose flat = new PoseStack().last();
            for (ModelPart.Cube cube : cubes) cube.compile(flat, c, 0, 0, -1);
            binosmovement$quads = c.quads;
        }
        float y = binosmovement$jointY / 16f, cos = Mth.cos(binosmovement$bend), sin = Mth.sin(binosmovement$bend);
        float slope = (float) Math.tan(binosmovement$bend / 2f);
        for (float[] q : binosmovement$quads) {
            boolean above = q[1] < y + 1e-4f && q[9] < y + 1e-4f && q[17] < y + 1e-4f && q[25] < y + 1e-4f;
            binosmovement$half(q, false, y, cos, sin, slope, pose, out, light, overlay, color);
            if (!above) binosmovement$half(q, true, y, cos, sin, slope, pose, out, light, overlay, color);
        }
    }

    // a parte da face de um lado da junta (low = a metade que gira)
    @Unique
    private static void binosmovement$half(float[] q, boolean low, float y, float cos, float sin, float slope, PoseStack.Pose pose,
                                           VertexConsumer out, int light, int overlay, int color) {
        float[] v = new float[8 * 5];
        int n = 0;
        for (int i = 0; i < 4; i++) {
            int a = i * 8, b = (i + 1) % 4 * 8;
            float da = low ? q[a + 1] - y : y - q[a + 1], db = low ? q[b + 1] - y : y - q[b + 1];
            if (da > -1e-4f) { System.arraycopy(q, a, v, n++ * 8, 8); }
            if (da > 1e-4f && db < -1e-4f || da < -1e-4f && db > 1e-4f) {
                float k = da / (da - db);
                for (int c = 0; c < 8; c++) v[n * 8 + c] = q[a + c] + (q[b + c] - q[a + c]) * k;
                n++;
            }
        }
        if (n < 3) return;
        Vector3f p = new Vector3f(), nor = new Vector3f(v[5], v[6], v[7]);
        if (low) nor.set(v[5], v[6] * cos - v[7] * sin, v[6] * sin + v[7] * cos);
        pose.transformNormal(nor, nor);
        for (int i = 0; i < 4; i++) {
            int o = Math.min(i, n - 1) * 8;
            float py = v[o + 1] - y, pz = v[o + 2];
            if (Math.abs(py) < 1e-4f) p.set(v[o], y - pz * slope, pz);
            else if (low) p.set(v[o], y + py * cos - pz * sin, py * sin + pz * cos);
            else p.set(v[o], v[o + 1], pz);
            pose.pose().transformPosition(p);
            out.addVertex(p.x, p.y, p.z, color, v[o + 3], v[o + 4], overlay, light, nor.x, nor.y, nor.z);
        }
    }
}
