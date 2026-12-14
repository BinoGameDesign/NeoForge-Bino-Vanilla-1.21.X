package com.bino.binoschristmas.client.reindeer;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.reindeer.ReindeerEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

// Modelo da rena (formato e animacoes vem do Blockbench: ReindeerModelData / ReindeerAnimations, gerados pelo
// bbmodel_to_java.py a partir de tools/blockbench/christmas/reindeer.bbmodel).
// Aqui so: cabeca olhando, qual animacao toca, tamanho da galhada, arreio quando atrelada ao treno.
public class ReindeerModel extends HierarchicalModel<ReindeerEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(BinosChristmas.id("reindeer"), "main");
    public static final ModelLayerLocation LAYER_MALE = new ModelLayerLocation(BinosChristmas.id("reindeer_male"), "main");   // macho: galhada maior
    private static final float DEG = Mth.DEG_TO_RAD;
    private static final float[] ANTLER = {0f, 0.45f, 0.75f, 1f};   // tamanho por idade (filhote, jovem, adulta, velha)

    private final ModelPart mesh, neck, head, antlerL, antlerR, harness;

    // base da galhada (onde ela encosta na cabeca), em pixels a partir do pivo do antler_r (o esquerdo e espelhado).
    // A galhada encolhe em volta do pivo; sem corrigir, ela "descolava" da cabeca quando o pivo fica longe da base
    // (no macho o pivo do Bino fica ~7 px acima). Medido no .bbmodel: femea (-0,18, 1,02, -0,75), macho (-2,42, 4,91, 4,45)
    private final float baseX, baseY, baseZ;

    public ReindeerModel(ModelPart mesh) { this(mesh, -0.18f, 1.02f, -0.75f); }

    public ReindeerModel(ModelPart mesh, float baseX, float baseY, float baseZ) {
        this.mesh = mesh;
        this.baseX = baseX; this.baseY = baseY; this.baseZ = baseZ;
        ModelPart root = mesh.getChild("root");
        ModelPart body = root.getChild("body");
        neck = body.getChild("neck");
        head = neck.getChild("head");
        antlerL = head.getChild("antler_l");
        antlerR = head.getChild("antler_r");
        harness = body.getChild("harness");
    }

    @Override
    public ModelPart root() { return mesh; }

    @Override
    public void setupAnim(ReindeerEntity e, float swing, float amount, float age, float headYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        int st = e.state();
        boolean headFree = st == ReindeerEntity.IDLE || st == ReindeerEntity.ALERT || st == ReindeerEntity.DISCOVERY;
        if (headFree) {   // olhar: o pescoco gira um pouco, a cabeca o resto
            float yaw = Mth.clamp(headYaw, -60, 60) * DEG;
            neck.yRot += yaw * 0.4f;
            head.yRot += yaw * 0.6f;
            head.xRot += Mth.clamp(headPitch, -30, 30) * DEG * 0.5f;
        }
        if (e.isPassenger()) {
            // atrelada: o jogo zera as pernas de quem esta "sentado" num veiculo; aqui elas andam com o treno
            float pt = age - e.tickCount;
            // (14/12) + defasagem propria: as renas da parelha nao andam/correm no mesmo passo
            swing = e.walkAnimation.position(pt) + e.phaseTicks() * 0.37f;
            amount = e.walkAnimation.speed(pt);
        }
        if (e.hitchFlying) { /* voando: so as animacoes de voo (takeoff / fly / hover) */ }
        else if (e.isInWater()) animateWalk(ReindeerAnimations.SWIM, swing, amount, 2f, 2.5f);
        else if (e.running() || e.hitchRunning) animateWalk(ReindeerAnimations.RUN, swing, amount, 1.4f, 2f);
        else animateWalk(ReindeerAnimations.WALK, swing, amount, 2f, 2.5f);

        animate(e.idleAnim, ReindeerAnimations.IDLE, age);
        animate(e.headDown, ReindeerAnimations.HEAD_DOWN, age);
        animate(e.headUp, ReindeerAnimations.HEAD_UP, age);
        animate(e.chew, ReindeerAnimations.CHEW, age);
        animate(e.paw, ReindeerAnimations.PAW, age);
        animate(e.lieDown, ReindeerAnimations.LIE_DOWN, age);
        animate(e.breathe, ReindeerAnimations.BREATHE, age);
        animate(e.standUp, ReindeerAnimations.STAND_UP, age);
        animate(e.alertIn, ReindeerAnimations.ALERT_IN, age);
        animate(e.alertLook, ReindeerAnimations.ALERT_LOOK, age);
        animate(e.alertOut, ReindeerAnimations.ALERT_OUT, age);
        animate(e.shake, ReindeerAnimations.SHAKE, age);
        animate(e.nuzzle, ReindeerAnimations.NUZZLE, age);
        animate(e.spar, ReindeerAnimations.SPAR, age);
        animate(e.discovery, ReindeerAnimations.DISCOVERY, age);
        // atrelada ao treno (ReindeerExtraAnimations, gerado por gen_reindeer_extra.py)
        animate(e.toss, ReindeerExtraAnimations.HEAD_TOSS, age);
        animate(e.stomp, ReindeerExtraAnimations.STOMP, age);
        animate(e.look, ReindeerExtraAnimations.LOOK, age);
        animate(e.takeoff, ReindeerExtraAnimations.TAKEOFF, age);
        animate(e.fly, ReindeerExtraAnimations.FLY, age);
        animate(e.hover, ReindeerExtraAnimations.HOVER, age);

        // galhada: cresce com a idade; femeas menores; cada rena tem o seu tamanho
        float s = ANTLER[Mth.clamp(e.antlerStage(), 0, 3)] * e.antlerScale() * (e.male() ? 1f : 0.7f);
        for (ModelPart a : new ModelPart[]{antlerL, antlerR}) {
            a.visible = s > 0.01f;
            float k = Math.max(0.01f, s);
            a.xScale = a.yScale = a.zScale = k;
            // mantem a base encostada na cabeca: move o pivo na direcao da base o quanto ela encolheu
            float bx = a == antlerL ? -baseX : baseX;
            a.x += (1 - k) * bx; a.y += (1 - k) * baseY; a.z += (1 - k) * baseZ;
        }
        harness.visible = e.hitched();
    }
}
