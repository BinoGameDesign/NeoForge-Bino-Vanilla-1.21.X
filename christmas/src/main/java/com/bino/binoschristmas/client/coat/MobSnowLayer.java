package com.bino.binoschristmas.client.coat;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Neve grudada nos MOBS (16/12). Serve para qualquer bicho, inclusive de outros mods, sem textura feita a mao:
// o modelo do bicho e "lido" uma vez (cada face: onde fica na textura, para onde aponta e a que altura do chao esta)
// e daquilo sai uma mascara de neve do tamanho da textura dele -> faces de cima cobertas (neve caindo), laterais com
// neve descendo do alto, e de baixo para cima nas partes perto do chao (andar na neve). Desenhada por cima do
// proprio modelo, no mesmo lugar (como o brilho dos olhos da aranha). Jogador usa a casca do SnowCoatLayer.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class MobSnowLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    private final LivingEntityRenderer<T, M> renderer;
    @Nullable private final EntityModel<T> own;   // modelo proprio (slime: a gelatina de fora, nao o cubinho de dentro)

    MobSnowLayer(LivingEntityRenderer<T, M> r, @Nullable EntityModel<T> own) { super(r); renderer = r; this.own = own; }

    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void add(EntityRenderersEvent.AddLayers e) {
        for (EntityType<?> type : e.getEntityTypes()) {
            if (type == EntityType.PLAYER || type == EntityType.SNOW_GOLEM || type == EntityType.ALLAY) continue;   // allay: pet, imune
            try {
                Object r = e.getRenderer((EntityType) type);
                EntityModel own = null;
                if (type == EntityType.SLIME)   // (16/12) a neve vai na gelatina de fora (o cubinho de dentro fica escondido)
                    own = new net.minecraft.client.model.SlimeModel<>(e.getEntityModels().bakeLayer(net.minecraft.client.model.geom.ModelLayers.SLIME_OUTER));
                if (r instanceof LivingEntityRenderer lr) lr.addLayer(new MobSnowLayer(lr, own));
            } catch (ClassCastException ignored) {}   // nao e bicho (barco, item, flecha...)
        }
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, T e, float limbSwing, float limbAmount,
                       float partial, float age, float headYaw, float headPitch) {
        Integer st = SnowCoatLayer.stage(e.getId());
        if (st == null || e.isInvisible()) return;
        int top = Math.max(st & 7, st >> 3 & 7), low = st >> 6 & 7;
        EntityModel<T> model = getParentModel();
        if (own != null) {
            getParentModel().copyPropertiesTo(own);
            own.prepareMobModel(e, limbSwing, limbAmount, partial);
            own.setupAnim(e, limbSwing, limbAmount, age, headYaw, headPitch);
            model = own;
        }
        ResourceLocation tex = Masks.get(model, renderer.getTextureLocation(e), top, low);
        if (tex == null) return;
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(tex));
        model.renderToBuffer(ps, vc, light, LivingEntityRenderer.getOverlayCoords(e, 0), -1);
    }

    // ------------------------------------------------------------------ mascaras geradas

    static final class Masks {
        record Quad(float[] u, float[] v, float[] y, float ny) {}
        private static final Map<String, ResourceLocation> TEX = new HashMap<>();
        private static final Map<String, List<Quad>> SHAPES = new HashMap<>();
        private static final Map<ResourceLocation, int[]> SIZES = new HashMap<>();
        private static int next;

        static ResourceLocation get(EntityModel<?> model, ResourceLocation skin, int top, int low) {
            if (top == 0 && low == 0) return null;
            String key = model.getClass().getName() + "@" + System.identityHashCode(model) + "|" + skin;   // slime: dois modelos da mesma classe
            String full = key + "|" + top + "|" + low;
            ResourceLocation got = TEX.get(full);
            if (got != null || TEX.containsKey(full)) return got;
            if (TEX.size() > 600) clear();
            List<Quad> quads = SHAPES.computeIfAbsent(key, k -> capture(model));
            int[] size = SIZES.computeIfAbsent(skin, Masks::size);
            ResourceLocation id = null;
            if (!quads.isEmpty()) {
                id = BinosChristmas.id("dynamic/mob_snow_" + (next++));
                Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(paint(quads, size[0], size[1], top, low)));
            }
            TEX.put(full, id);
            return id;
        }

        static void clear() {
            for (ResourceLocation id : TEX.values()) if (id != null) Minecraft.getInstance().getTextureManager().release(id);
            TEX.clear(); SHAPES.clear(); SIZES.clear();
        }

        static int[] size(ResourceLocation skin) {
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(skin); NativeImage img = NativeImage.read(in)) {
                return new int[]{img.getWidth(), img.getHeight()};
            } catch (Exception ex) {
                return new int[]{64, 64};
            }
        }

        // passa o modelo (na pose de agora) por um "desenho falso" que so anota os vertices de cada face
        static List<Quad> capture(EntityModel<?> model) {
            List<Quad> out = new ArrayList<>();
            float[] u = new float[4], v = new float[4], y = new float[4];
            float[] ny = new float[1];
            int[] n = new int[1];
            VertexConsumer cap = new VertexConsumer() {
                @Override public VertexConsumer addVertex(float x, float yy, float z) { y[n[0]] = yy; return this; }
                @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
                @Override public VertexConsumer setUv(float uu, float vv) { u[n[0]] = uu; v[n[0]] = vv; return this; }
                @Override public VertexConsumer setUv1(int a, int b) { return this; }
                @Override public VertexConsumer setUv2(int a, int b) { return this; }
                @Override public VertexConsumer setNormal(float nx, float nyy, float nz) {
                    ny[0] = nyy;
                    if (++n[0] == 4) { n[0] = 0; out.add(new Quad(u.clone(), v.clone(), y.clone(), ny[0])); }
                    return this;
                }
            };
            try {
                model.renderToBuffer(new PoseStack(), cap, 0xF000F0, OverlayTexture.NO_OVERLAY, -1);
            } catch (Exception ex) {
                out.clear();
            }
            return out;
        }

        // y do modelo cresce para baixo; 24 = chao (em px). Normal y negativa = face virada para cima.
        static NativeImage paint(List<Quad> quads, int w, int h, int top, int low) {
            NativeImage img = new NativeImage(w, h, true);
            float cover = 0.25f + top * 0.2f;                 // topo: 45% ... 100%
            float fromTop = top * 1.2f, fromGround = low * 2.0f;   // px de neve nas laterais
            for (Quad q : quads) {
                float u0 = Math.min(Math.min(q.u[0], q.u[1]), Math.min(q.u[2], q.u[3])) * w, u1 = Math.max(Math.max(q.u[0], q.u[1]), Math.max(q.u[2], q.u[3])) * w;
                float v0 = Math.min(Math.min(q.v[0], q.v[1]), Math.min(q.v[2], q.v[3])) * h, v1 = Math.max(Math.max(q.v[0], q.v[1]), Math.max(q.v[2], q.v[3])) * h;
                int x0 = Mth.clamp(Math.round(u0), 0, w), x1 = Mth.clamp(Math.round(u1), 0, w);
                int y0 = Mth.clamp(Math.round(v0), 0, h), y1 = Mth.clamp(Math.round(v1), 0, h);
                if (x1 <= x0 || y1 <= y0) continue;
                boolean up = q.ny < -0.7f, down = q.ny > 0.7f;
                // altura (px do modelo) de cada linha da face: liga v da textura com y do modelo pelos vertices
                float yTop = Math.min(Math.min(q.y[0], q.y[1]), Math.min(q.y[2], q.y[3])) * 16;
                float yBot = Math.max(Math.max(q.y[0], q.y[1]), Math.max(q.y[2], q.y[3])) * 16;
                // qual ponta da textura (v0 ou v1) e o alto da face
                int iTop = 0; for (int i = 1; i < 4; i++) if (q.y[i] < q.y[iTop]) iTop = i;
                boolean vTopIsLow = q.v[iTop] * h <= (v0 + v1) / 2;
                for (int py = y0; py < y1; py++) for (int px = x0; px < x1; px++) {
                    float r = hash(px, py), j = hash(px * 7 + 3, 11) * 1.6f;
                    boolean on; boolean edge = false;
                    if (up) on = r < cover && top > 0;
                    else if (down) on = low > 0 && yBot >= 23.5f && r < 0.4f + low * 0.15f;
                    else {
                        float t = (py + 0.5f - y0) / (y1 - y0);   // 0 = alto da face na textura
                        if (!vTopIsLow) t = 1 - t;
                        float rowFromTop = t * (y1 - y0);
                        float height = 24 - (yTop + t * (yBot - yTop));   // px acima do chao
                        float a = fromTop + j, b = fromGround + j;
                        if (top > 0 && rowFromTop < a - 1 || low > 0 && height < b - 1) on = r < 0.66f + Math.max(top, low) * 0.08f;
                        else if (top > 0 && rowFromTop < a || low > 0 && height < b) { on = r < 0.5f; edge = true; }
                        else { on = r < 0.012f * Math.max(top, low); edge = true; }
                    }
                    if (!on) continue;
                    float c = hash(px * 13, py * 5 + 1);
                    int cr = c > 0.7f ? 250 : c < 0.18f ? 214 : 236, cg = c > 0.7f ? 252 : c < 0.18f ? 226 : 242, cb = c > 0.7f ? 255 : c < 0.18f ? 242 : 250;
                    img.setPixelRGBA(px, py, (edge ? 175 : 238) << 24 | cb << 16 | cg << 8 | cr);
                }
            }
            return img;
        }

        static float hash(int x, int y) {
            int k = x * 374761393 + y * 668265263;
            k = (k ^ (k >>> 13)) * 1274126177;
            return ((k ^ (k >>> 16)) & 0xFFFF) / 65536f;
        }
    }
}
