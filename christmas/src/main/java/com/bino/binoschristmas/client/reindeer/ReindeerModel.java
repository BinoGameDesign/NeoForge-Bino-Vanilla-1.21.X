package com.bino.binoschristmas.client.reindeer;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.reindeer.ReindeerEntity;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AnimationState;
import org.joml.Vector3f;

// Modelo da rena (formato e animacoes vem do Blockbench: ReindeerModelData / ReindeerAnimations, gerados pelo
// bbmodel_to_java.py a partir de tools/blockbench/christmas/reindeer.bbmodel).
// Aqui so: cabeca olhando, qual animacao toca, tamanho da galhada, arreio quando atrelada ao treno.
public class ReindeerModel extends HierarchicalModel<ReindeerEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(BinosChristmas.id("reindeer"), "main");
    public static final ModelLayerLocation LAYER_MALE = new ModelLayerLocation(BinosChristmas.id("reindeer_male"), "main");   // macho: galhada maior
    private static final float DEG = Mth.DEG_TO_RAD;
    private static final float[] ANTLER = {0f, 0.45f, 0.75f, 1f};   // tamanho por idade (filhote, jovem, adulta, velha)

    private final Vector3f tmp = new Vector3f();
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
        float pt = age - e.tickCount;
        // passo, trote, galope e nado: o tempo da animacao e a distancia andada, entao o casco no chao nao escorrega.
        // (14/12) + defasagem propria: as renas da parelha nao andam no mesmo passo
        float px = (Mth.lerp(pt, e.walkedO, e.walked)) * 16 + e.phaseTicks();
        float speed = e.isPassenger() ? e.walkAnimation.speed(pt) : amount;   // o jogo zera as pernas de quem esta "sentado" num veiculo
        float moving = Math.min(1f, speed * 6f), gait = Mth.lerp(pt, e.gaitO, e.gait), air = Mth.lerp(pt, e.airO, e.air);
        if (e.isInWater() && !e.isPassenger()) stride(ReindeerAnimations.SWIM, 22, px, moving);
        else {
            stride(ReindeerAnimations.WALK, 24, px, moving * Math.max(0, 1 - gait));
            stride(ReindeerAnimations.TROT, 38, px, moving * (1 - Math.abs(gait - 1)));
            stride(ReindeerAnimations.RUN, 58, px, moving * Math.max(0, gait - 1));
        }

        play(e.idleAnim, ReindeerAnimations.IDLE, age, 1 - moving);
        animate(e.headDown, ReindeerAnimations.HEAD_DOWN, age);
        animate(e.headUp, ReindeerAnimations.HEAD_UP, age);
        animate(e.chew, ReindeerAnimations.CHEW, age);
        animate(e.paw, ReindeerAnimations.PAW, age);
        animate(e.lieDown, ReindeerAnimations.LIE_DOWN, age);
        animate(e.breathe, ReindeerAnimations.BREATHE, age);
        animate(e.standUp, ReindeerAnimations.STAND_UP, age, e.running() ? 2.2f : 1f);   // assustada levanta num pulo
        animate(e.alertIn, ReindeerAnimations.ALERT_IN, age);
        animate(e.alertLook, ReindeerAnimations.ALERT_LOOK, age);
        animate(e.alertOut, ReindeerAnimations.ALERT_OUT, age);
        animate(e.shake, ReindeerAnimations.SHAKE, age);
        animate(e.nuzzle, ReindeerAnimations.NUZZLE, age);
        animate(e.spar, ReindeerAnimations.SPAR, age);
        animate(e.discovery, ReindeerAnimations.DISCOVERY, age);
        // atrelada ao treno
        animate(e.toss, ReindeerAnimations.HEAD_TOSS, age);
        animate(e.stomp, ReindeerAnimations.STOMP, age);
        animate(e.look, ReindeerAnimations.LOOK, age);
        float hovering = Mth.lerp(pt, e.hoveringO, e.hovering);
        play(e.takeoff, ReindeerAnimations.TAKEOFF, age, 1 - air);
        play(e.fly, ReindeerAnimations.FLY, age, air * (1 - hovering));
        play(e.hover, ReindeerAnimations.HOVER, age, air * hovering);

        RudolphCinematic.pose(e, this, pt);   // cena de descoberta: movimento do Blender por cima de tudo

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

    // um passo: a animacao inteira cobre "length" pixels de chao (os mesmos numeros de STRIDE em reindeer_anims.py)
    private void stride(AnimationDefinition a, float length, float px, float weight) {
        if (weight > 0.001f) KeyframeAnimations.animate(this, a, (long) (px / length * a.lengthInSeconds() * 1000), weight, tmp);
    }

    // como animate(), mas com peso (para entrar e sair aos poucos)
    private void play(AnimationState st, AnimationDefinition a, float age, float weight) {
        st.updateTime(age, 1f);
        if (weight > 0.001f) st.ifStarted(x -> KeyframeAnimations.animate(this, a, x.getAccumulatedTime(), weight, tmp));
    }
}
