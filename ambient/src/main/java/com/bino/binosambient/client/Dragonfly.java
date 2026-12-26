package com.bino.binosambient.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Libelula: para no ar em cima da agua, dispara para outro ponto e as vezes encosta na superficie.
final class Dragonfly extends Critter {
    private static final String[] KINDS = {"blue", "red", "green"};

    private final ResourceLocation look;
    private final int life;
    private Vec3 goal;
    private double surface;
    private int hover;
    private boolean dip;
    private float beat, beatO;

    Dragonfly(ClientLevel level, Vec3 at, double surface) {
        super(level, at.x, at.y, at.z);
        look = Models.texture("dragonfly_" + KINDS[r.nextInt(KINDS.length)]);
        life = 900 + r.nextInt(1200);
        goal = at;
        this.surface = surface;
    }

    @Override
    void tick() {
        beatO = beat;
        beat += 2.4f;
        if (age > life) { gone = true; return; }
        double left = goal.distanceTo(at());
        if (dip && y < surface + 0.12) {
            dip = false;
            Motes.ring(level, x, surface, z, 0.25f);
            goal = at().add(0, 0.6, 0);
        } else if (left < 0.25 && --hover < 0 || level.getNearestPlayer(x, y, z, 2.5, false) != null && hover > 0) next();
        steer(goal, Math.min(0.42, left * 0.25), 0.22);
        v = v.add(0, Mth.sin(age * 0.3f + seed) * 0.002, 0);
        move();
        if (left > 0.4) face(0.4f, 1.5f); else { climb *= 0.8f; bank *= 0.8f; }
    }

    private void next() {
        hover = 12 + r.nextInt(45);
        for (int i = 0; i < 6; i++) {
            double gx = x + (r.nextDouble() - 0.5) * 11, gz = z + (r.nextDouble() - 0.5) * 11, w = Ground.water(level, gx, gz, 1);
            if (Double.isNaN(w) || Math.abs(w - surface) > 1.2) continue;
            surface = w;
            dip = r.nextInt(6) == 0;
            goal = new Vec3(gx, w + (dip ? 0.05 : 0.35 + r.nextDouble() * 1.1), gz);
            return;
        }
    }

    @Override Models.Model model() { return Models.get("dragonfly"); }
    @Override ResourceLocation texture() { return look; }
    @Override float size(float pt) { return 0.40f * Mth.clamp(Math.min(age + pt, life - age - pt) / 20f, 0, 1); }
    @Override double range() { return 36; }

    @Override
    void pose(Models.Model m, float pt) {
        float b = Mth.lerp(pt, beatO, beat), front = Mth.sin(b) * 0.45f, back = -front;   // os dois pares batem ao contrario
        m.part("wingL_front").zRot = -front; m.part("wingR_front").zRot = front;
        m.part("wingL_back").zRot = -back;   m.part("wingR_back").zRot = back;
    }
}
