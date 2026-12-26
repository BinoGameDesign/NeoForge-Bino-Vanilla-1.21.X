package com.bino.binosambient.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

import java.util.function.Predicate;

// Aranha, besouro e centopeia: andam em qualquer face de bloco cheio e viram a quina sozinhos. Correm de quem chega perto.
final class Crawler extends Critter {
    /** ponto na superficie, para onde a face olha e o rumo ao longo dela */
    record Spot(Vec3 p, Direction n, Vec3 d) {}

    /** nasceu em caverna: a conta e' separada da dos bichos de fora */
    final boolean cave;
    private final String model;
    private final ResourceLocation look;
    private final float scale, speed;
    private final int life;
    private final Predicate<BlockPos> solid, free;
    private Spot spot;
    private Vec3 up, upO, ahead, aheadO;
    private boolean going;
    private int timer, scared;
    private float legs, legsO;

    Crawler(ClientLevel level, Spot spot, String model, String look, float scale, float speed, boolean cave) {
        super(level, spot.p.x, spot.p.y, spot.p.z);
        this.spot = spot;
        this.model = model;
        this.cave = cave;
        this.look = Models.texture(look);
        this.scale = scale * (0.8f + r.nextFloat() * 0.4f);
        this.speed = speed;
        life = 900 + r.nextInt(1500);
        solid = p -> solid(level, p);
        free = p -> free(level, p);
        up = upO = normal(spot.n);
        ahead = aheadO = spot.d;
    }

    static boolean solid(ClientLevel level, BlockPos p) { return level.getBlockState(p).isCollisionShapeFullBlock(level, p); }
    static boolean free(ClientLevel level, BlockPos p) { return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty(); }

    static Vec3 normal(Direction d) { return Vec3.atLowerCornerOf(d.getNormal()); }

    /** o bloco de ar em que o bicho esta */
    private static BlockPos cell(Vec3 p, Direction n) { return BlockPos.containing(p.add(normal(n).scale(0.05))); }

    /** o rumo girado sobre a face; a = angulo */
    static Vec3 turned(Vec3 d, Direction n, double a) { return d.scale(Math.cos(a)).add(normal(n).cross(d).scale(Math.sin(a))); }

    /** um passo pela superficie. Parede na frente: sobe nela. Fim do bloco: passa para o lado dele. Sem saida: meia-volta */
    static Spot walk(Spot s, double step, Predicate<BlockPos> solid, Predicate<BlockPos> free) {
        Vec3 next = s.p.add(s.d.scale(step)), n = normal(s.n);
        BlockPos a = cell(s.p, s.n), b = cell(next, s.n);
        if (a.equals(b)) return new Spot(next, s.n, s.d);
        Spot back = new Spot(s.p, s.n, s.d.scale(-1));
        if (a.distManhattan(b) != 1) return back;   // bem no canto do bloco
        Direction side = Direction.fromDelta(b.getX() - a.getX(), b.getY() - a.getY(), b.getZ() - a.getZ());
        boolean wall = solid.test(b);
        if (!wall && !free.test(b)) return back;
        if (!wall && solid.test(b.relative(s.n.getOpposite()))) return new Spot(next, s.n, s.d);
        BlockPos air = wall ? a : b.relative(s.n.getOpposite());
        if (!wall && !free.test(air)) return back;
        // encosta na quina e troca de face
        Vec3 out = normal(side);
        double run = s.d.dot(out);
        Direction.Axis axis = side.getAxis();
        double edge = a.get(axis) + (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0);
        Vec3 p = s.p.with(axis, edge).add(n.scale(wall ? 0.06 : -0.06));
        return new Spot(p, wall ? side.getOpposite() : side, s.d.subtract(out.scale(run)).add(n.scale(wall ? run : -run)).normalize());
    }

    @Override
    void tick() {
        upO = up; aheadO = ahead; legsO = legs;
        if (age > life) { gone = true; return; }
        BlockPos on = cell(spot.p, spot.n);
        if (age % 20 == 0 && (!free.test(on) || !solid.test(on.relative(spot.n.getOpposite())))) { age = Math.max(age, life - 20); return; }   // o bloco sumiu
        if (scared > 0) scared--;
        if (age % 4 == 0 && scared < 8) {
            Player p = level.getNearestPlayer(x, y, z, 2.6, false);
            if (p != null) {
                Vec3 away = at().subtract(p.position()), n = normal(spot.n), flat = away.subtract(n.scale(away.dot(n)));
                if (flat.lengthSqr() > 0.01) spot = new Spot(spot.p, spot.n, turned(flat.normalize(), spot.n, r.nextGaussian() * 0.4));
                scared = 20;
            }
        }
        if (--timer < 0) {   // corre um pouco, para, muda de ideia
            going = !going;
            timer = going ? 15 + r.nextInt(50) : 10 + r.nextInt(model.equals("spider") ? 120 : 40);
            if (going) spot = new Spot(spot.p, spot.n, turned(spot.d, spot.n, r.nextGaussian() * 0.9));
        }
        if (going || scared > 0) {
            double step = speed * (scared > 0 ? 2.2 : 1);
            spot = walk(new Spot(spot.p, spot.n, turned(spot.d, spot.n, r.nextGaussian() * 0.05)), step, solid, free);
            legs += (float) (step / scale) * 5;   // a passada acompanha o chao: o pe nao desliza
        }
        x = spot.p.x; y = spot.p.y; z = spot.p.z;
        up = up.lerp(normal(spot.n), 0.35);
        ahead = ahead.lerp(spot.d, 0.35);
    }

    @Override
    void turn(PoseStack ps, float pt) {
        Vec3 u = upO.lerp(up, pt), f = aheadO.lerp(ahead, pt);
        u = u.lengthSqr() < 1e-3 ? normal(spot.n) : u.normalize();
        f = f.subtract(u.scale(f.dot(u)));
        if (f.lengthSqr() < 1e-3) f = u.cross(Math.abs(u.y) > 0.7 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0));   // no meio de uma meia-volta
        f = f.normalize();
        Vec3 side = f.cross(u);
        ps.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(side.toVector3f(), u.toVector3f(), f.scale(-1).toVector3f())));
    }

    @Override BlockPos lit() { return cell(at(), spot.n); }
    @Override Models.Model model() { return Models.get(model); }
    @Override ResourceLocation texture() { return look; }
    @Override float size(float pt) { return scale * Mth.clamp(Math.min(age + pt, life - age - pt) / 20f, 0, 1); }
    @Override double range() { return 26; }
    @Override boolean thin() { return true; }

    @Override
    void pose(Models.Model m, float pt) {
        float w = Mth.lerp(pt, legsO, legs);
        if (model.equals("centipede")) { for (int i = 0; i < 7; i++) m.part("seg" + i).yRot = Mth.sin(w * 0.35f - i * 0.9f) * 0.2f; return; }
        if (model.equals("spider")) m.part("thread").visible = false;
        step(m, w, model.equals("spider") ? 4 : 3);
    }

    /** pernas em dois grupos alternados, como nos bichos de verdade */
    static void step(Models.Model m, float w, int pairs) {
        for (int i = 0; i < pairs; i++) for (int side = 0; side < 2; side++) {
            float t = w + ((i + side) % 2) * Mth.PI, s = side == 0 ? 1 : -1;
            var leg = m.part((side == 0 ? "legL" : "legR") + i);
            leg.yRot += Mth.sin(t) * 0.3f * s;
            leg.zRot -= Math.max(0, Mth.cos(t)) * 0.25f * s;
        }
    }
}
