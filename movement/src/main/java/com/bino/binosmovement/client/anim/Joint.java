package com.bino.binosmovement.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;

import java.util.ArrayList;
import java.util.List;

// Junta no meio de uma peca do modelo (cotovelo, joelho, cintura): a metade de baixo dobra no eixo X.
// Toda ModelPart tem isto (ModelPartJointMixin); a copia (mangas, calcas, armadura) leva a dobra junto.
public interface Joint {
    float ELBOW = 4f, KNEE = 6f;   // altura da junta (pixels abaixo do ombro; quadril e pescoco usam KNEE)

    float binosmovement$bend();                       // radianos, no eixo do jogo
    void binosmovement$bend(float angle, float y);
    float binosmovement$jointY();
    float binosmovement$grip();                       // tomba o item na mao (radianos)
    void binosmovement$grip(float angle);

    static Joint of(ModelPart p) { return (Joint) (Object) p; }

    static void clear(ModelPart... parts) {
        for (ModelPart p : parts) { of(p).binosmovement$bend(0f, KNEE); of(p).binosmovement$grip(0f); }
    }

    static void rotate(PoseStack ps, float y, float angle) {
        ps.translate(0, y / 16f, 0);
        ps.mulPose(Axis.XP.rotation(angle));
        ps.translate(0, -y / 16f, 0);
    }

    // depois de o jogo levar a pose ate o braco: segue o antebraco (o item fica na mao) e tomba o item na palma
    static void toHand(PoseStack ps, ModelPart arm) {
        Joint j = of(arm);
        if (j.binosmovement$bend() != 0f) rotate(ps, j.binosmovement$jointY(), j.binosmovement$bend());
        if (j.binosmovement$grip() != 0f) rotate(ps, 9f, j.binosmovement$grip());
    }

    // guarda as faces que a peca desenharia (a lista de poligonos do jogo e' fechada)
    final class Capture implements VertexConsumer {
        public final List<float[]> quads = new ArrayList<>();
        private int n;
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            if (n % 4 == 0) quads.add(new float[32]);
            System.arraycopy(new float[]{x, y, z, u, v, nx, ny, nz}, 0, quads.getLast(), n++ % 4 * 8, 8);
        }
        public VertexConsumer addVertex(float x, float y, float z) { return this; }
        public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        public VertexConsumer setUv(float u, float v) { return this; }
        public VertexConsumer setUv1(int u, int v) { return this; }
        public VertexConsumer setUv2(int u, int v) { return this; }
        public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
