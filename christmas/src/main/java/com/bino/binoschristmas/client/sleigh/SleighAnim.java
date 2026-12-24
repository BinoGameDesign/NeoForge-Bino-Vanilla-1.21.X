package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

import java.util.Map;

// (18/12) Toca as animacoes do treno feitas no Blockbench (sleigh.bbmodel, osso "body") e guarda o resultado em
// SleighEntity.anim: altura (blocos), nariz e lado (graus, no jeito do SleighRenderer). Assim o modelo, as redeas e quem
// esta sentado se mexem juntos. Usa: altura (posicao y), nariz (rotacao x) e lado (rotacao z) do osso "body".
public final class SleighAnim {
    private SleighAnim() {}
    static final Map<String, AnimationDefinition> ONCE = Map.of(
            "bump", SleighAnimations.BUMP, "land", SleighAnimations.LAND, "takeoff", SleighAnimations.TAKEOFF);
    private static final ModelPart BODY = BoneAnim.dummy();

    public static void tick(SleighEntity s) {
        BoneAnim.zero(BODY);
        long now = s.level().getGameTime();
        s.played.entrySet().removeIf(e -> {
            AnimationDefinition def = ONCE.get(e.getKey());
            float sec = (now - e.getValue()) / 20f;
            if (def == null || sec > def.lengthInSeconds()) return true;
            BoneAnim.apply(def, sec, n -> n.equals("body") ? BODY : null, 1f);
            return false;
        });
        BoneAnim.apply(SleighAnimations.FLY, s.tickCount / 20f, n -> n.equals("body") ? BODY : null, s.flyK());
        // peca do modelo -> mundo: o modelo e desenhado de cabeca para baixo (scale -1, -1) e 1,6x maior
        s.anim[0] = -BODY.y / 16f * SleighEntity.SCALE;
        s.anim[1] = BODY.xRot * Mth.RAD_TO_DEG;
        s.anim[2] = -BODY.zRot * Mth.RAD_TO_DEG;
        SleighSounds.tick(s);   // (24/12) arrasto e vento
    }
}
