package com.bino.binosambient.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// Arbusto seco que rola com o vento, quica no terreno e sai voando quando alguem esbarra. y = centro da bola.
final class Tumbleweed extends Critter {
    private final float scale = 0.75f + r.nextFloat() * 0.55f, radius = scale * 0.40f;
    private int stuck, dying = -1;

    Tumbleweed(ClientLevel level, double x, double z) {
        super(level, x, 0, z);
        put(x, Ground.top(level, x, z) + radius + 0.4, z);
    }

    @Override
    void tick() {
        if (dying >= 0 && dying-- == 0 || age > 2400) { gone = true; return; }
        double push = 0.05 + Wind.strength * 0.45;
        v = v.add((Wind.dir.x * push - v.x) * 0.02, -0.03, (Wind.dir.z * push - v.z) * 0.02);
        Player p = level.getNearestPlayer(x, y, z, 1.0 + radius, false);
        if (p != null) v = v.add(at().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.05 + p.getDeltaMovement().horizontalDistance() * 0.4)).add(0, 0.03, 0);
        double floor = Ground.top(level, x, z) + radius;
        double next = Ground.top(level, x + Math.signum(v.x) * radius + v.x, z + Math.signum(v.z) * radius + v.z) + radius;
        if (next - y > 1.1) v = new Vec3(-v.x * 0.4, Math.max(v.y, 0.12), -v.z * 0.4);   // parede
        else if (next - y > 0.05) v = new Vec3(v.x * 0.9, Math.max(v.y, 0.16 + (next - y) * 0.22), v.z * 0.9);   // degrau: sobe aos pulos
        if (v.y < -0.9) v = new Vec3(v.x, -0.9, v.z);   // mais rapido que isso atravessaria o chao
        move();
        if (y < floor && floor - y < 1.2) {
            y = floor;
            if (v.y < -0.12) level.playLocalSound(x, y, z, SoundEvents.AZALEA_LEAVES_STEP, Soundscape.SOURCE, 0.25f, 0.7f + r.nextFloat() * 0.3f, false);
            boolean lively = Wind.strength > 0.15f && r.nextInt(14) == 0;   // rajada: da um salto
            v = new Vec3(v.x, lively ? 0.14 + r.nextDouble() * 0.12 : v.y < -0.12 ? -v.y * 0.45 : 0, v.z);
        }
        double flat = v.horizontalDistance();
        if (flat > 0.01) yaw += Mth.wrapDegrees((float) (Mth.atan2(-v.x, v.z) * Mth.RAD_TO_DEG) - yaw) * 0.08f;
        climb -= (float) (flat / radius) * Mth.RAD_TO_DEG;   // rola exatamente o que anda
        stuck = flat < 0.015 ? stuck + 1 : 0;
        if (dying < 0 && (stuck > 160 || !level.getFluidState(net.minecraft.core.BlockPos.containing(x, y - radius - 0.1, z)).isEmpty())) dying = 20;
    }

    @Override Models.Model model() { return Models.get("tumbleweed"); }
    @Override ResourceLocation texture() { return Models.texture("tumbleweed"); }
    @Override float size(float pt) { return scale * Mth.clamp(Math.min(age + pt, dying < 0 ? 20 : dying - pt) / 20f, 0, 1); }
    @Override double range() { return 80; }
    @Override boolean thin() { return true; }
    @Override void pose(Models.Model m, float pt) {}
}
