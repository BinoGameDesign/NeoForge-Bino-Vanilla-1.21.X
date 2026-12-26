package com.bino.binosambient.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// Um passaro. No ar ele segue o bando com um lugar so dele; pousado ele olha em volta, bica, ajeita as penas e pula.
final class Bird extends Critter {
    private final Flock flock;
    private final Species kind;
    private final int rank;
    private Vec3 slot;                                // lugar no bando, em blocos (x = lado, y = altura, z = atras)
    @Nullable private Ground.Perch perch;
    private boolean down;                             // pes no galho
    private int wait = -1, landing, rush;             // espera para sair; tempo tentando pousar; asas a toda depois do susto
    @Nullable private Vec3 threat;

    // animacao: cada valor tem o do tick anterior
    private float air = 1, airO = 1, beat, beatO, power = 1, powerO = 1, flare, flareO;
    private float look, lookO, nod, nodO, lookTo, nodTo, bow, bowO, hop, hopO;
    private int bows, preen, hopping, singing;
    private Vec3 hopFrom = Vec3.ZERO, hopTo = Vec3.ZERO;

    Bird(ClientLevel level, Flock flock, int rank, Vec3 at) {
        super(level, at.x, at.y, at.z);
        this.flock = flock;
        this.kind = flock.kind;
        this.rank = rank;
        beat = beatO = seed;
        slot = slot();
    }

    private Vec3 slot() {
        if (rank == 0) return Vec3.ZERO;
        double room = kind.scale * 3;
        return switch (kind.fly) {
            case WEDGE -> new Vec3((rank % 2 == 0 ? 1 : -1) * ((rank + 1) / 2) * room * 0.75, 0, ((rank + 1) / 2) * room * 0.8);
            case DART -> new Vec3(r.nextGaussian() * 7, r.nextGaussian() * 1.8, r.nextGaussian() * 7);
            case SOAR -> new Vec3(r.nextGaussian() * 9, r.nextGaussian() * 5, r.nextGaussian() * 9);
            default -> new Vec3(r.nextGaussian() * room, r.nextGaussian() * room * 0.4, (0.3 + r.nextDouble()) * room);
        };
    }

    boolean resting() { return down && wait < 0; }

    void land(Ground.Perch p, int delay) { perch = p; landing = -delay; }

    /** ja pousado, sem voo */
    void snap() {
        if (perch == null) return;
        put(perch.at().x, perch.at().y, perch.at().z);
        down = true;
        air = airO = 0;
        v = Vec3.ZERO;
        climb = climbO = bank = bankO = 0;
    }

    void takeOff(@Nullable Vec3 threat, int delay) {
        this.threat = threat;
        if (down) wait = delay;
        else perch = null;
    }

    /** vira a cabeca para quem chega perto */
    void watch(Vec3 who) {
        if (bow > 0.1f || preen > 0) return;
        lookTo = Mth.clamp(Mth.wrapDegrees((float) (Mth.atan2(-(who.x - x), who.z - z) * Mth.RAD_TO_DEG) - yaw), kind == Species.OWL ? -170 : -110, kind == Species.OWL ? 170 : 110);
        nodTo = -0.15f;
        bows = 0;
    }

    void sing() { singing = 24; }

    @Override
    void tick() {
        airO = air; beatO = beat; powerO = power; flareO = flare;
        lookO = look; nodO = nod; bowO = bow; hopO = hop;
        if (singing > 0) singing--;
        if (down) perched(); else flying();
        air += ((down ? 0 : 1) - air) * 0.3f;
        look += (lookTo - look) * 0.45f;   // passaro vira a cabeca de estalo
        nod += (nodTo - nod) * 0.4f;
    }

    // ---------------------------------------------------------------- pousado
    private void perched() {
        if (wait >= 0 && wait-- == 0) { launch(); return; }
        if (perch == null || age % 20 == 0 && !perch.good(level)) { launch(); return; }
        flare *= 0.7f;
        climb *= 0.6f;
        bank *= 0.6f;
        if (hopping > 0) {   // pulinho
            float k = 1 - --hopping / 5f;
            Vec3 p = hopFrom.lerp(hopTo, k);
            x = p.x; y = p.y; z = p.z;
            hop = Mth.sin(k * Mth.PI);
            return;
        }
        hop = 0;
        if (preen > 0) preen--;
        // bicar o chao ou pescar: desce rapido, volta
        bow += ((bows > 0 && (age / 5) % 2 == 0 ? 1 : 0) - bow) * 0.5f;
        if (bows > 0 && age % 10 == 0) bows--;
        if (r.nextInt(38) != 0 || bows > 0 || preen > 0) return;
        float roll = r.nextFloat();
        boolean soil = level.getBlockState(perch.block()).is(net.minecraft.tags.BlockTags.DIRT);
        if (roll < (soil ? 0.35f : 0.06f) || kind == Species.EGRET && roll < 0.2f) { bows = kind == Species.EGRET ? 1 : 2 + r.nextInt(3); lookTo = 0; nodTo = 0; }
        else if (roll < 0.45f && !kind.longLegs() && kind != Species.OWL) hop();
        else if (roll < 0.55f) { preen = 40 + r.nextInt(40); lookTo = r.nextBoolean() ? 150 : -150; nodTo = 0.5f; }
        else { lookTo = (r.nextFloat() - 0.5f) * (kind == Species.OWL ? 300 : 140); nodTo = (r.nextFloat() - 0.5f) * 0.4f; }
    }

    private void hop() {
        if (!perch.good(level)) return;   // o galho pode ter sumido agora mesmo
        double a = r.nextDouble() * 6.28, d = 0.25 + r.nextDouble() * 0.3;
        Vec3 to = new Vec3(x + Math.cos(a) * d, y, z + Math.sin(a) * d);
        // so dentro do mesmo bloco: nao cai do galho nem entra na parede
        if (Mth.floor(to.x) != perch.block().getX() || Mth.floor(to.z) != perch.block().getZ() || level.getBlockState(perch.block()).getShape(level, perch.block()).bounds().getXsize() < 0.9) return;
        hopFrom = at();
        hopTo = to;
        hopping = 5;
        yaw = yawO + Mth.wrapDegrees((float) (Mth.atan2(-(to.x - x), to.z - z) * Mth.RAD_TO_DEG) - yawO);
        lookTo = 0;
    }

    private void launch() {
        if (perch != null) Motes.shake(level, perch.block(), kind.scale);
        down = false;
        perch = null;
        wait = -1;
        bows = preen = hopping = 0;
        bow = hop = lookTo = nodTo = 0;
        rush = 26;
        Vec3 away = threat == null ? Vec3.directionFromRotation(0, yaw) : at().subtract(threat).multiply(1, 0, 1).normalize();
        away = away.yRot((r.nextFloat() - 0.5f) * 1.1f);
        v = away.scale(kind.speed * 0.45).add(0, kind.speed * 0.55, 0);
        threat = null;
    }

    // ---------------------------------------------------------------- no ar
    private void flying() {
        Bird lead = flock.birds.get(0);
        if (perch == null && flock.mode == Flock.Mode.REST && age % 20 == 0) {   // perdeu o galho: procura outro perto do bando
            perch = Ground.perch(level, r, kind, flock.goal, 8);
            landing = 0;
        }
        if (perch != null && landing++ > 0) {
            approach();
            return;
        }
        Vec3 to;
        double speed = kind.speed;
        if (lead == this) to = flock.aim();
        else {
            if (kind.fly == Species.Fly.DART && age % 34 == rank % 34) slot = slot();
            Vec3 h = flock.heading;
            Vec3 place = lead.at().add(h.x * -slot.z - h.z * slot.x, slot.y + Mth.sin(age * 0.05f + seed) * 0.35, h.z * -slot.z + h.x * slot.x);
            double behind = place.subtract(x, y, z).dot(h);
            speed *= Mth.clamp(1 + behind * 0.07, 0.7, 1.45);   // acelera se ficou para tras
            to = place.add(h.scale(9));
        }
        if (rush > 0) { rush--; speed *= 1.25; }
        steer(to, speed, kind.fly == Species.Fly.DART ? 0.09 : kind.fly == Species.Fly.SOAR ? 0.03 : 0.055);
        avoid();
        flare *= 0.8f;
        wings(v.y > kind.speed * 0.18 || rush > 0);
        move();
        face(0.3f, kind.fly == Species.Fly.SOAR ? 14 : 6);
    }

    /** sobe antes de bater num morro ou numa arvore */
    private void avoid() {
        double lift = 0;
        for (int k = 0; k <= 24; k += 8) {
            double px = x + v.x * k, pz = z + v.z * k;
            if (Ground.loaded(level, px, pz)) lift = Math.max(lift, Ground.top(level, px, pz) + (kind.fly == Species.Fly.DART ? 1 : 2.5) - y);
        }
        if (lift > 0) v = v.add(0, Math.min(0.06, lift * 0.015), 0);
    }

    private void approach() {
        Vec3 to = perch.at();
        double flat = to.subtract(x, y, z).horizontalDistance(), dist = to.distanceTo(at());
        if (!perch.good(level) || landing > 400) { perch = null; return; }
        if (dist < 0.22) {
            put3(to);
            down = true;
            v = Vec3.ZERO;
            nodTo = lookTo = 0;
            Motes.shake(level, perch.block(), kind.scale * 0.4f);
            return;
        }
        // chega por cima, freia no fim com o corpo em pe e as asas abertas
        if (flat > 5) avoid();
        steer(flat > 3 ? to.add(0, 1.2 + flat * 0.12, 0) : to, Mth.clamp(dist * 0.085, 0.07, kind.speed), flat > 6 ? 0.08 : 0.3);
        flare += ((dist < 3 ? 1 : 0) - flare) * 0.2f;
        wings(dist < 5);
        move();
        face(0.35f, 5);
        climb *= 1 - flare * 0.6f;
    }

    private void put3(Vec3 p) { x = p.x; y = p.y; z = p.z; }

    /** hard = precisa de forca (subir, fugir, frear). power: 1 = batendo, 0 = planando */
    private void wings(boolean hard) {
        float t = age + seed * 10;
        float want = hard ? 1 : switch (kind.fly) {
            case BURST -> Mth.sin(t * 0.33f) > -0.35f ? 1 : 0;       // rajada, asas fechadas, rajada
            case FLAP -> 0.9f;
            case GLIDE -> Mth.sin(t * 0.045f) > 0 ? 0.8f : 0;
            case DART -> Mth.sin(t * 0.12f) > 0.1f ? 1 : 0.05f;
            case SOAR -> Mth.sin(t * 0.013f) > 0.93f ? 0.7f : 0;
            case WEDGE -> Mth.sin(t * 0.03f + rank) > -0.7f ? 0.8f : 0.1f;
        };
        power += (want - power) * (kind.beat > 1 ? 0.4f : 0.12f);
        beat += kind.beat * (0.55f + 0.45f * power) * (rush > 0 ? 1.25f : 1);
        if (kind.fly == Species.Fly.BURST && !hard) y += (power - 0.62) * 0.05;   // o voo ondulado dos passarinhos
    }

    // ---------------------------------------------------------------- desenho
    @Override Models.Model model() { return Models.get(kind.model); }
    @Override ResourceLocation texture() { return kind.texture; }
    @Override float size(float pt) { return kind.scale; }
    @Override float middle() { return kind.scale * (kind.longLegs() ? 0.65f : 0.26f); }
    @Override double range() { return kind.scale > 0.9f ? 200 : 128; }

    @Override
    void pose(Models.Model m, float pt) {
        float a = Mth.lerp(pt, airO, air), p = Mth.lerp(pt, powerO, power), b = Mth.lerp(pt, beatO, beat), f = Mth.lerp(pt, flareO, flare);
        float t = age + pt;
        boolean open = a > 0.35f, tucked = open && kind.fly == Species.Fly.BURST && p < 0.25f;   // passarinho fecha as asas entre as rajadas
        for (String s : new String[]{"foldL", "foldR"}) m.part(s).visible = !open || tucked;
        ModelPart wl = m.part("wingL"), wr = m.part("wingR"), tl = m.part("tipL"), tr = m.part("tipR");
        wl.visible = wr.visible = open && !tucked;

        // asa: o ombro bate e a ponta vem atrasada; planando, fica um V aberto
        float glide = kind.fly == Species.Fly.SOAR ? 0.22f : kind == Species.GULL ? 0.10f : 0.04f;
        float swing = Mth.sin(b) * (kind.beat > 1 ? 1.05f : 0.75f) * p, lag = -Mth.cos(b) * 0.55f * p;
        float shoulder = swing + glide + f * 0.35f, tip = lag + (kind == Species.GULL ? -0.16f : 0.05f) * (1 - p);
        wl.zRot = -shoulder; wr.zRot = shoulder;
        tl.zRot = -tip; tr.zRot = tip;
        wl.yRot = -0.12f * p - (1 - a) * 0.8f; wr.yRot = -wl.yRot;

        ModelPart body = m.part("body"), neck = m.part("neck"), head = m.part("head"), tail = m.part("tail");
        float bend = Mth.lerp(pt, bowO, bow);
        float up = Mth.lerp(a, kind.upright, 0.02f) + f * 0.75f - bend * (kind.upright + 0.75f);
        body.xRot = -up;
        body.y += Mth.sin(t * 0.09f + seed) * 0.08f * (1 - a) - Mth.sin(b) * 0.5f * p * a - Mth.lerp(pt, hopO, hop) * 3;
        // pescoco: em pe no galho, esticado para a frente no voo
        float reach = kind == Species.CRANE ? 1.4f : kind == Species.EGRET ? 0.9f : 0;
        float song = singing > 0 ? Mth.sin(t * 1.7f) * 0.08f - 0.35f : 0;
        neck.xRot = up + a * reach + bend * (kind.longLegs() ? 2.2f : 0.9f);
        head.xRot = Mth.lerp(pt, nodO, nod) * (1 - a) + song * (1 - a) - a * reach + (kind.longLegs() ? bend * -0.5f : 0);
        head.yRot = Mth.lerp(pt, lookO, look) * Mth.DEG_TO_RAD * (1 - a);
        tail.xRot = up * 0.55f + f * -0.5f + (singing > 0 && kind.beat > 1 ? Mth.sin(t * 0.9f) * 0.12f : 0);
        tail.xScale = 1 + f * 0.8f + (kind.fly == Species.Fly.SOAR ? a * 0.5f : 0);   // cauda aberta para frear

        // pernas: passarinho recolhe, garca e grou esticam para tras; todos poem os pes na frente ao pousar
        ModelPart ll = m.part("legL"), lr = m.part("legR");
        ll.visible = lr.visible = kind.longLegs() || a < 0.6f || f > 0.3f;
        ll.xRot = lr.xRot = a * (kind.longLegs() ? Mth.lerp(f, 1.45f, -0.35f) : -0.5f * f);
        float lift = Mth.lerp(pt, hopO, hop) * 3;
        ll.y -= lift; lr.y -= lift;
        if (kind.longLegs() && !open && ((int) (seed * 7) & 1) == 0 && bend < 0.05f) { lr.xRot = 0.9f; lr.y -= 1.5f; }   // descansa numa perna so
    }
}
