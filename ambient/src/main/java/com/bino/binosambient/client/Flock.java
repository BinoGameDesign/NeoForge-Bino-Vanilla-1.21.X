package com.bino.binosambient.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

// Um bando: decide para onde ir, quando pousar e quando fugir. Cada passaro (Bird) voa e pousa por conta propria.
final class Flock {
    enum Mode { CRUISE, REST, LEAVE }

    final Species kind;
    /** so atravessa o ceu ou plana la no alto; nao conta nos bandos que pousam */
    final boolean sky;
    final List<Bird> birds = new ArrayList<>();
    private final ClientLevel level;
    private final RandomSource r;
    Mode mode = Mode.CRUISE;
    Vec3 goal;
    /** rumo do bando, suave: a formacao em V se apoia nele */
    Vec3 heading;
    private int timer, song, bout = 1, life;
    private double turn;   // SOAR: angulo no circulo

    Flock(ClientLevel level, Species kind, Vec3 from, Vec3 player, float amount, boolean sky) {
        this.sky = sky;
        this.level = level;
        this.kind = kind;
        r = level.random;
        song = r.nextInt(kind.songGap * 8 + 1);
        life = 2400 + r.nextInt(3600);
        turn = r.nextDouble() * 6.28;
        int n = kind.flock(r, amount);
        for (int i = 0; i < n; i++) birds.add(new Bird(level, this, i, from.add(r.nextGaussian() * 2, r.nextGaussian(), r.nextGaussian() * 2)));
        heading = player.subtract(from).multiply(1, 0, 1).normalize();
        if (sky && kind.fly != Species.Fly.SOAR) {   // atravessa o ceu, passando perto do jogador
            mode = Mode.LEAVE;
            goal = from.add(heading.yRot((r.nextFloat() - 0.5f) * 0.5f).scale(400));
        } else roam(player);
    }

    /** comeca ja pousado (longe dos olhos do jogador); false = nao achou onde */
    boolean settled() {
        if (!land(birds.get(0).at(), 14)) return false;
        for (Bird b : birds) b.snap();
        return true;
    }

    void tick(Vec3 player, long time, float rain) {
        birds.removeIf(b -> b.gone);
        if (birds.isEmpty()) return;
        Bird lead = birds.get(0);
        life--;
        timer--;
        if (mode != Mode.LEAVE && (life < 0 && mode == Mode.CRUISE || !kind.awake(time) || rain > 0.4f && mode == Mode.CRUISE)) leave(player);
        switch (mode) {
            case CRUISE -> {
                if (kind.fly == Species.Fly.SOAR) {
                    turn += kind.speed / 18;
                    if (timer < 0) roam(player);
                    break;
                }
                double near = kind.fly == Species.Fly.DART ? 4 : 9;
                if (timer < 0 || lead.at().subtract(goal).horizontalDistanceSqr() < near * near) {
                    if (kind.rest == Species.Rest.NONE || r.nextFloat() > 0.4f || !land(player, 38)) roam(player);
                }
            }
            case REST -> {
                if (timer < 0) { takeOff(null); break; }
                if (timer % 3 == 0) for (Bird b : birds) {
                    if (!b.resting()) continue;
                    Player p = level.getNearestPlayer(b.x, b.y, b.z, kind.alarm * 1.4, false);
                    if (p == null) continue;
                    double reach = kind.alarm * (p.isShiftKeyDown() ? 0.45 : p.isSprinting() ? 1.3 : 1);
                    if (p.distanceToSqr(b.x, b.y, b.z) < reach * reach) { takeOff(p.position()); break; }
                    b.watch(p.getEyePosition());   // ja percebeu, mas ainda fica
                }
            }
            case LEAVE -> { if (lead.at().subtract(goal).horizontalDistanceSqr() < 40 * 40) goal = goal.add(heading.scale(200)); }   // o jogador veio junto: segue em frente
        }
        Vec3 ahead = lead.v.multiply(1, 0, 1);
        if (ahead.lengthSqr() > 1e-4) heading = heading.lerp(ahead.normalize(), 0.04).normalize();
        sing(time);
    }

    /** onde o lider do bando mira agora */
    Vec3 aim() {
        return kind.fly == Species.Fly.SOAR && mode == Mode.CRUISE ? goal.add(Math.cos(turn) * 18, Math.sin(turn * 0.31) * 3, Math.sin(turn) * 18) : goal;
    }

    private void roam(Vec3 player) {
        double a = r.nextDouble() * Math.PI * 2, d = kind.fly == Species.Fly.DART ? 6 + r.nextDouble() * 22 : 14 + r.nextDouble() * 34;
        double x = player.x + Math.cos(a) * d, z = player.z + Math.sin(a) * d;
        if (!Ground.loaded(level, x, z)) { x = player.x; z = player.z; }
        goal = new Vec3(x, Ground.top(level, x, z) + kind.height * (0.6 + r.nextDouble() * 0.7), z);
        timer = kind.fly == Species.Fly.SOAR ? 900 + r.nextInt(900) : kind.fly == Species.Fly.DART ? 60 + r.nextInt(60) : 200 + r.nextInt(200);
        mode = Mode.CRUISE;
    }

    /** acha um lugar e um galho para cada um; sem galho, o passaro divide o lugar do primeiro */
    private boolean land(Vec3 near, double radius) {
        Ground.Perch first = Ground.perch(level, r, kind, near, radius);
        if (first == null) return false;
        for (int i = 0; i < birds.size(); i++) {
            Ground.Perch p = i == 0 ? first : Ground.perch(level, r, kind, first.at(), 5);
            birds.get(i).land(p == null ? first : p, i * 6);
        }
        goal = first.at();
        mode = Mode.REST;
        timer = 400 + r.nextInt(900);
        return true;
    }

    /** o susto corre pelo bando: quem esta mais perto do perigo sai primeiro */
    void takeOff(@org.jetbrains.annotations.Nullable Vec3 threat) {
        for (Bird b : birds) b.takeOff(threat, threat == null ? r.nextInt(30) : (int) Math.min(16, b.at().distanceTo(threat) * 0.7) + r.nextInt(4));
        Vec3 from = birds.get(0).at();
        Vec3 away = threat == null ? new Vec3(r.nextDouble() - 0.5, 0, r.nextDouble() - 0.5).normalize() : from.subtract(threat).multiply(1, 0, 1).normalize();
        goal = from.add(away.scale(28)).add(0, kind.height, 0);
        mode = Mode.CRUISE;
        timer = 160;
        if (threat == null) return;
        Soundscape.play(level, SoundEvents.PARROT_FLY, from.x, from.y, from.z, 0.35f + 0.05f * birds.size(), (0.9f + kind.beat * 0.2f) * (0.85f + r.nextFloat() * 0.3f));
        if (kind.callsInFlight) song = 4;   // avisa os outros
    }

    private void leave(Vec3 player) {
        if (mode == Mode.REST) takeOff(null);
        Vec3 from = birds.get(0).at();
        Vec3 away = from.subtract(player).multiply(1, 0, 1);
        goal = from.add((away.lengthSqr() < 1 ? heading : away.normalize()).scale(300)).add(0, 30, 0);
        mode = Mode.LEAVE;
    }

    private void sing(long time) {
        if (kind.song == null || --song > 0) return;
        boolean dawn = time > 22800 || time < 1600;
        // canta algumas vezes seguidas, em intervalos tortos, e depois se cala por um bom tempo
        if (--bout > 0) song = (int) (kind.songGap * (0.4 + r.nextDouble()));
        else {
            bout = 1 + r.nextInt(4);
            song = (int) (kind.songGap * (5 + r.nextDouble() * 9) * (dawn ? 0.5 : 1));
        }
        Bird b = birds.get(r.nextInt(birds.size()));
        if (!b.resting() && !kind.callsInFlight) return;
        Soundscape.play(level, kind.song, b.x, b.y, b.z, 1, kind.songPitch * (0.88f + r.nextFloat() * 0.24f));
        b.sing();
    }

    BlockPos where() { return BlockPos.containing(birds.get(0).at()); }
}
