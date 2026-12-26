package com.bino.binosambient.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Gafanhoto: parado no capim ate alguem chegar perto, ai salta para longe.
final class Grasshopper extends Critter {
    private static final int AIR = 9;   // ticks de um salto

    private final ResourceLocation look;
    private final int life;
    private Vec3 from, to;
    private int jump;
    private float leap, leapO;

    Grasshopper(ClientLevel level, Vec3 at, boolean dry) {
        super(level, at.x, at.y, at.z);
        look = Models.texture(dry ? "grasshopper_brown" : "grasshopper_green");
        life = 900 + r.nextInt(1200);
        from = to = at;
    }

    @Override
    void tick() {
        leapO = leap;
        if (age > life) { gone = true; return; }
        if (jump > 0) {
            float k = 1 - --jump / (float) AIR;
            Vec3 p = from.lerp(to, k);
            x = p.x; z = p.z;
            y = p.y + 4 * k * (1 - k) * 0.8;
            leap = 1 - k * k;
            climb = (0.5f - k) * 70;
            if (jump == 0) climb = leap = 0;
            return;
        }
        if (age % 20 == 0 && !stands(BlockPos.containing(at()))) { age = Math.max(age, life - 20); return; }
        var p = age % 3 == 0 ? level.getNearestPlayer(x, y, z, 2.5, false) : null;
        if (p == null && r.nextInt(220) != 0) return;
        Vec3 away = p == null ? new Vec3(r.nextGaussian(), 0, r.nextGaussian()) : at().subtract(p.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1e-3) return;
        away = away.normalize().yRot((r.nextFloat() - 0.5f) * 1.4f).scale(1.2 + r.nextDouble() * 1.6);
        double gx = x + away.x, gz = z + away.z;
        int gy = Ground.floor(level, gx, gz);
        if (Math.abs(gy - y) > 1.1 || !stands(BlockPos.containing(gx, gy, gz))) return;
        from = at();
        to = new Vec3(gx, gy, gz);
        jump = AIR;
        yaw = yawO + Mth.wrapDegrees((float) (Mth.atan2(-away.x, away.z) * Mth.RAD_TO_DEG) - yawO);
    }

    private boolean stands(BlockPos p) { return Crawler.free(level, p) && Crawler.solid(level, p.below()); }

    @Override Models.Model model() { return Models.get("grasshopper"); }
    @Override ResourceLocation texture() { return look; }
    @Override float size(float pt) { return 0.34f * Mth.clamp(Math.min(age + pt, life - age - pt) / 20f, 0, 1); }
    @Override float middle() { return 0.05f; }
    @Override double range() { return 26; }
    @Override boolean thin() { return true; }

    @Override
    void pose(Models.Model m, float pt) {
        float k = Mth.lerp(pt, leapO, leap);   // no salto as pernas de tras esticam
        for (String s : new String[]{"L", "R"}) {
            m.part("thigh" + s).xRot = Mth.lerp(k, 0.7f, -0.5f);
            m.part("shin" + s).xRot = Mth.lerp(k, -1.9f, 0.1f);
        }
    }
}
