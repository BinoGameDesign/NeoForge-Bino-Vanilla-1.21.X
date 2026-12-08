package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.LivingEntity;

// Biscoito de gengibre (modelo do Bino). Formato e animacoes vem do Blockbench: tools/blockbench/christmas/gingerbread.bbmodel
//   -> python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/gingerbread.bbmodel com.bino.binoschristmas.client Gingerbread christmas/src/main/java/com/bino/binoschristmas/client
// Animacoes (nomes fixos): idle (parado), run (correndo, bracos para cima), jump (pulo), fall (caindo). Quem escolhe qual
// toca e o GingerClient (Anim), por entidade.
public class GingerbreadModel extends HierarchicalModel<LivingEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(BinosChristmas.id("gingerbread"), "main");

    private final ModelPart mesh, head;

    // estado das animacoes de um biscoito
    public static final class Anim {
        public final AnimationState idle = new AnimationState(), run = new AnimationState(), jump = new AnimationState(), fall = new AnimationState();
        public float runSpeed = 1f;
        public long jumpEnd;
        public int air, stepIn, talkIn = 40;   // sons: ticks no ar, proximo passo, proxima fala
        public boolean screamed, knocked;
        public int talk = (int) (Math.random() * 2);   // qual fala vem agora (alterna)
    }

    public GingerbreadModel(ModelPart mesh) {
        super(RenderType::entityCutoutNoCull);
        this.mesh = mesh;
        head = mesh.getChild("root").getChild("body").getChild("head");
    }

    @Override public ModelPart root() { return mesh; }

    @Override
    public void setupAnim(LivingEntity e, float swing, float amount, float age, float headYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
    }

    public void pose(Anim a, float age, float headYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        animate(a.idle, GingerbreadAnimations.IDLE, age);
        animate(a.run, GingerbreadAnimations.RUN, age, a.runSpeed);
        animate(a.jump, GingerbreadAnimations.JUMP, age);
        animate(a.fall, GingerbreadAnimations.FALL, age);
        head.yRot += Mth.clamp(headYaw, -40, 40) * Mth.DEG_TO_RAD * 0.5f;   // olha um pouco para onde vira
        head.xRot += Mth.clamp(headPitch, -30, 30) * Mth.DEG_TO_RAD * 0.4f;
    }
}
