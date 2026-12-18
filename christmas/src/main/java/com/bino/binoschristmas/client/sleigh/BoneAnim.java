package com.bino.binoschristmas.client.sleigh;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

// (18/12) Toca uma animacao do Blockbench (gerada pelo bbmodel_to_java.py) em pecas achadas pelo nome. E a mesma conta do
// KeyframeAnimations.animate do jogo, que so aceita HierarchicalModel: o PlayerModel nao e, e o treno precisa dos numeros
// (para levar junto quem esta sentado), entao aqui a peca pode ser de qualquer modelo ou uma peca solta (dummy()).
public final class BoneAnim {
    private BoneAnim() {}
    private static final Vector3f CACHE = new Vector3f();

    /** soma a animacao no tempo sec (segundos; em loop da a volta) nas pecas; weight multiplica os valores */
    public static void apply(AnimationDefinition def, float sec, Function<String, ModelPart> parts, float weight) {
        if (weight <= 0.0001f) return;
        float t = def.looping() ? sec % def.lengthInSeconds() : Math.min(sec, def.lengthInSeconds());
        for (Map.Entry<String, List<AnimationChannel>> e : def.boneAnimations().entrySet()) {
            ModelPart part = parts.apply(e.getKey());
            if (part == null) continue;
            for (AnimationChannel ch : e.getValue()) {
                Keyframe[] k = ch.keyframes();
                int i = Math.max(0, Mth.binarySearch(0, k.length, n -> t <= k[n].timestamp()) - 1);
                int j = Math.min(k.length - 1, i + 1);
                float a = j != i ? Mth.clamp((t - k[i].timestamp()) / (k[j].timestamp() - k[i].timestamp()), 0, 1) : 0;
                k[j].interpolation().apply(CACHE, a, k, i, j, weight);
                ch.target().apply(part, CACHE);
            }
        }
    }

    /** peca solta, so para ler os numeros */
    public static ModelPart dummy() { return new ModelPart(List.of(), Map.of()); }

    public static void zero(ModelPart p) { p.x = p.y = p.z = 0; p.xRot = p.yRot = p.zRot = 0; }
}
