package com.bino.binosambient.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Aranha pendurada: desce do teto por um fio, balanca e sobe depressa quando alguem chega perto.
final class Dangler extends Critter {
    private final double roof, deep;
    private final float scale;
    private final int life;
    private double hang = 0.15, want = 0.15;
    private float legs, legsO;

    /** roof = ponto no teto; deep = ate onde da para descer */
    Dangler(ClientLevel level, Vec3 roof, double deep) {
        super(level, roof.x, roof.y - 0.15, roof.z);
        this.roof = roof.y;
        this.deep = deep;
        scale = 0.26f * (0.8f + r.nextFloat() * 0.4f);
        life = 1200 + r.nextInt(1500);
        climb = climbO = -90;   // de cabeca para baixo
    }

    @Override
    void tick() {
        legsO = legs;
        if (age > life) { gone = true; return; }
        if (age % 20 == 0 && !Crawler.solid(level, BlockPos.containing(x, roof + 0.1, z))) age = Math.max(age, life - 20);
        boolean fear = level.getNearestPlayer(x, y, z, 3, false) != null;
        if (fear) want = 0.15;
        else if (r.nextInt(90) == 0) want = 0.3 + r.nextDouble() * (deep - 0.3);
        double go = Mth.clamp(want - hang, fear ? -0.12 : -0.03, 0.035);
        hang += go;
        legs += (float) Math.abs(go) * 25;
        y = roof - hang;
        yaw += Mth.sin(age * 0.03f + seed) * 1.6f;   // gira devagar no fio
    }

    @Override Models.Model model() { return Models.get("spider"); }
    @Override ResourceLocation texture() { return Models.texture("spider_black"); }
    @Override float size(float pt) { return scale * Mth.clamp(Math.min(age + pt, life - age - pt) / 20f, 0, 1); }
    @Override float middle() { return scale * 3 / 16; }
    @Override double above() { return hang; }
    @Override double range() { return 26; }
    @Override boolean thin() { return true; }

    @Override
    void pose(Models.Model m, float pt) {
        // o fio sai da ponta do corpo (4 pixels atras do centro) e vai ate o teto; a peca tem 16 pixels
        m.part("thread").visible = true;   // a que anda no chao esconde o fio, e o modelo e' o mesmo
        m.part("thread").zScale = Math.max(0.01f, (float) ((roof - Mth.lerp(pt, yo, y) - middle()) / Math.max(0.01f, size(pt)) * 16 - 4) / 16);
        Crawler.step(m, Mth.lerp(pt, legsO, legs), 4);
    }
}
