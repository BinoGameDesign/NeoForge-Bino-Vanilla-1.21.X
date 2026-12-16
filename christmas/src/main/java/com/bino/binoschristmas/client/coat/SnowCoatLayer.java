package com.bino.binoschristmas.client.coat;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.HashMap;
import java.util.Map;

// Desenho da neve grudada no jogador (16/12). Uma "casca" do corpo um pouquinho maior que o jogador, pintada com
// as texturas snow_coat_1..4 (cada estagio com mais neve). Parte com armadura: a neve vai por cima da propria
// armadura (SnowArmor + ArmorSnowMixin), qualquer tamanho, inclusive de outros mods. Pernas: botas OU calca.
// Texturas 64x32 no formato da armadura do jogo (cabeca, tronco, braco, perna) para o Bino editar.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class SnowCoatLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    static final ModelLayerLocation SKIN = new ModelLayerLocation(BinosChristmas.id("snow_coat"), "skin");
    static final ModelLayerLocation SLIM = new ModelLayerLocation(BinosChristmas.id("snow_coat"), "slim");
    static final ResourceLocation[] TEX = new ResourceLocation[4];
    static { for (int i = 0; i < 4; i++) TEX[i] = BinosChristmas.id("textures/entity/snow_coat_" + (i + 1) + ".png"); }

    // estagios recebidos do servidor: id do jogador -> 3 bits por parte (cabeca, tronco, pernas)
    private static final Map<Integer, Integer> STAGES = new HashMap<>();
    public static void sync(int id, int stages) { if (stages == 0) STAGES.remove(id); else STAGES.put(id, stages); }
    static Integer stage(int id) { return STAGES.get(id); }

    private final HumanoidModel<AbstractClientPlayer> skin, slim;

    public SnowCoatLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityModelSet models) {
        super(parent);
        skin = new HumanoidModel<>(models.bakeLayer(SKIN));
        slim = new HumanoidModel<>(models.bakeLayer(SLIM));
    }

    // pele: por cima da segunda camada da skin (0,5); armadura: por cima da armadura de fora (1,0)
    static LayerDefinition mesh(float d, boolean thinArms) {
        CubeDeformation def = new CubeDeformation(d);
        MeshDefinition m = HumanoidModel.createMesh(def, 0);
        if (thinArms) {
            PartDefinition root = m.getRoot();
            root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(40, 16).mirror().addBox(-1, -2, -2, 3, 12, 4, def), PartPose.offset(5, 2.5f, 0));
            root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(40, 16).addBox(-2, -2, -2, 3, 12, 4, def), PartPose.offset(-5, 2.5f, 0));
        }
        return LayerDefinition.create(m, 64, 32);
    }

    @SubscribeEvent
    public static void defs(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(SKIN, () -> mesh(0.58f, false));
        e.registerLayerDefinition(SLIM, () -> mesh(0.58f, true));
    }

    // (16/12) primeira pessoa: neve grudada so na beira da visao, mais forte quanto mais neve na cabeca
    static final ResourceLocation VISION = BinosChristmas.id("textures/misc/snow_vision.png");
    private static float vision;

    @SubscribeEvent
    public static void gui(net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) {
        e.registerBelow(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR, BinosChristmas.id("snow_vision"), SnowCoatLayer::drawVision);
    }

    static void drawVision(net.minecraft.client.gui.GuiGraphics gg, net.minecraft.client.DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.getCameraType().isFirstPerson()) { vision = 0; return; }
        Integer st = STAGES.get(mc.player.getId());
        float target = st == null ? 0 : (st & 7) * 0.16f;
        vision += (target - vision) * 0.05f;   // aparece e some devagar
        if (vision < 0.01f) return;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        gg.setColor(1, 1, 1, vision);
        gg.blit(VISION, 0, 0, 0, 0, gg.guiWidth(), gg.guiHeight(), gg.guiWidth(), gg.guiHeight());
        gg.setColor(1, 1, 1, 1);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }

    @SubscribeEvent
    public static void add(EntityRenderersEvent.AddLayers e) {
        for (PlayerSkin.Model m : e.getSkins())
            if (e.getSkin(m) instanceof PlayerRenderer pr) pr.addLayer(new SnowCoatLayer(pr, e.getEntityModels()));
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, float limbSwing, float limbAmount,
                       float partial, float age, float headYaw, float headPitch) {
        Integer st = STAGES.get(p.getId());
        if (st == null || p.isInvisible()) return;
        HumanoidModel<AbstractClientPlayer> bare = p.getSkin().model() == PlayerSkin.Model.SLIM ? slim : skin;
        getParentModel().copyPropertiesTo(bare);
        // (16/12) parte com armadura: a neve vai por cima da propria armadura (SnowArmor), nao mais numa casca
        boolean helmet = !p.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), chest = !p.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
        boolean legs = !p.getItemBySlot(EquipmentSlot.LEGS).isEmpty() || !p.getItemBySlot(EquipmentSlot.FEET).isEmpty();
        // primeira pessoa (shaders que desenham o proprio corpo): nada de neve na cabeca, em volta do olho
        boolean firstPerson = p == Minecraft.getInstance().getCameraEntity() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        int head = st & 7, upper = st >> 3 & 7, low = st >> 6 & 7;
        if (!helmet && !firstPerson) part(ps, buf, light, bare.head, head);
        if (!chest) {
            part(ps, buf, light, bare.body, upper);
            part(ps, buf, light, bare.rightArm, upper);
            part(ps, buf, light, bare.leftArm, upper);
        }
        if (!legs) {
            part(ps, buf, light, bare.rightLeg, low);
            part(ps, buf, light, bare.leftLeg, low);
        }
    }

    private static void part(PoseStack ps, MultiBufferSource buf, int light, ModelPart part, int stage) {
        if (stage <= 0) return;
        part.render(ps, buf.getBuffer(RenderType.entityTranslucentCull(TEX[Math.min(4, stage) - 1])), light, OverlayTexture.NO_OVERLAY);
    }

    public static void clear() { STAGES.clear(); MobSnowLayer.Masks.clear(); }
}
