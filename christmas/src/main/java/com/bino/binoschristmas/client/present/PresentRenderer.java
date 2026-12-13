package com.bino.binoschristmas.client.present;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.client.bb.BBModel;
import com.bino.binoschristmas.present.PresentBlockEntity;
import com.bino.binoschristmas.present.PresentSize;
import com.bino.binoschristmas.present.Wrap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;


// Desenho do presente: o modelo do Bino (bbmodel/present_<tamanho>.bbmodel), desenhado duas vezes com a mesma forma:
// camada do papel (cinza, pintada com o corante do papel) e camada da fita + laco (cinza, pintada com o corante da fita).
// Abrindo: o laco some, a tampa voa e gira, e o item sobe girando de dentro da caixa.
// Vazio: caixa aberta com a tampa encostada do lado (esperando um item), sem fita.
public class PresentRenderer implements BlockEntityRenderer<PresentBlockEntity> {
    public static final ResourceLocation PAPER = BinosChristmas.id("textures/entity/present/paper.png");
    public static final ResourceLocation RIBBON = BinosChristmas.id("textures/entity/present/ribbon.png");
    public static ResourceLocation pattern(int i) { return BinosChristmas.id("textures/entity/present/pattern_" + Wrap.PATTERNS[i] + ".png"); }
    static ResourceLocation layer(PresentSize sz, String part) { return BinosChristmas.id("textures/entity/present/" + sz.model() + "_" + part + ".png"); }

    public PresentRenderer(BlockEntityRendererProvider.Context ctx) { }

    public static int color(int dye) { return DyeColor.byId(Math.floorMod(dye, 16)).getTextureDiffuseColor() | 0xFF000000; }

    @Override
    public void render(PresentBlockEntity be, float pt, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        PresentSize sz = be.size();
        BBModel model = BBModel.get(sz.model());
        if (model == null) return;
        Wrap wrap = be.wrap().clamp();
        boolean empty = be.contents().isEmpty();
        float open = be.openStart < 0 ? 0 : Mth.clamp((Minecraft.getInstance().level.getGameTime() - be.openStart + pt) / PresentBlockEntity.OPEN_TICKS, 0, 1);
        boolean ribbon = !empty || open > 0;
        float w = sz.w, lid = sz.lid;
        // direcao "para longe do jogador que abriu", no espaco do modelo (o modelo esta girado pelo yaw do presente)
        double away = Math.toRadians(be.openToward + 180 - be.yaw() * 90.0);
        float ax = (float) -Math.sin(away), az = (float) Math.cos(away);

        ps.pushPose();
        ps.translate(0.5, 0, 0.5);
        ps.mulPose(Axis.YP.rotationDegrees(-be.yaw() * 90f));
        ps.scale(1 / 16f, 1 / 16f, 1 / 16f);

        ps.pushPose();
        if (be.vertical()) {   // em pe: a profundidade vira a altura
            ps.translate(0, sz.d / 2f, sz.h / 2f);
            ps.mulPose(Axis.XP.rotationDegrees(-90f));
        }
        ps.translate(-8, 0, -8);   // o BBModel desenha entidades no meio do bloco (8, 0, 8)
        BBModel.Bones bones = (group, p) -> {
            if (group.equals("tampa")) {
                if (empty && open == 0) {   // vazio: tampa em pe, encostada do lado da caixa (parte de dentro virada para ela)
                    float a = 75f, c = Mth.cos(a * Mth.DEG_TO_RAD), s = Mth.sin(a * Mth.DEG_TO_RAD);
                    p.translate(w / 2 + w / 2 * c + 0.3f, w / 2 * s, 0);
                    p.mulPose(Axis.ZP.rotationDegrees(-a));
                    p.translate(0, -lid, 0);
                } else if (open > 0) {      // abrindo: a tampa sobe e tomba para longe de quem abriu
                    float e = 1 - (1 - open) * (1 - open);
                    p.translate(ax * e * 7f, e * 12f, az * e * 7f);
                    p.mulPose(Axis.of(new Vector3f(az, 0, -ax)).rotationDegrees(e * 75f));
                }
            } else if (group.startsWith("la") && (!ribbon || open >= 0.25f)) {
                p.scale(0.0001f, 0.0001f, 0.0001f);   // "laço": some
            }
        };
        // papel e, por cima, a fita: mesma forma, a fita 0,04 px maior (com shaders a ordem do desenho muda; sem isso o papel
        // cobria a fita dos lados e sobrava so o laco)
        model.renderAs(ps, buf, light, overlay, layer(sz, "paper"), color(wrap.paper()), bones);
        if (ribbon) model.renderAs(ps, buf, light, overlay, layer(sz, "ribbon"), color(wrap.ribbon()), bones, 0.04f * Math.max(1f, sz.w / 10f));
        ps.popPose();

        // abrindo: o item sobe girando de dentro da caixa
        if (open > 0 && !empty) {
            ps.pushPose();
            float e = Mth.clamp(open * 1.3f, 0, 1);
            double tw = Math.toRadians(be.openToward - be.yaw() * 90.0);   // no espaco do modelo
            ps.translate(-Math.sin(tw) * e * 3f, lid * 0.5f + e * 14f, Math.cos(tw) * e * 3f);   // sobe indo para o jogador
            ps.scale(16f, 16f, 16f);
            ps.mulPose(Axis.YP.rotationDegrees((Minecraft.getInstance().level.getGameTime() + pt) * 12f));
            ps.scale(0.6f + e * 0.3f, 0.6f + e * 0.3f, 0.6f + e * 0.3f);
            Minecraft.getInstance().getItemRenderer().renderStatic(be.contents(), ItemDisplayContext.GROUND, light, overlay, ps, buf, be.getLevel(), 0);
            ps.popPose();
        }
        ps.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(PresentBlockEntity be) { return new AABB(be.getBlockPos()).inflate(1.2, 1.5, 1.2); }
}
