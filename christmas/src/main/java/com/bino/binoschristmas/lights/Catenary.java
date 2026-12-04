package com.bino.binoschristmas.lights;

import net.minecraft.world.phys.Vec3;

// Curva de um cabo pendurado entre dois pontos (catenaria: y = a*cosh((x - x0)/a) + c).
// O cabo e um pouco maior que a distancia reta (SLACK), entao ele "barriga" para baixo como um fio de verdade.
// A curva e guardada em pontos com o comprimento acumulado, para andar por ela em blocos (lampadas, tirolesa).
public final class Catenary {
    public static final double SLACK = 1.035;   // 3,5% mais comprido que a reta: ~1 bloco de barriga num vao de 10

    public final Vec3 a, b;
    public final Vec3[] pts;
    public final double[] len;   // comprimento acumulado ate cada ponto
    public final double total;

    public Catenary(Vec3 a, Vec3 b) { this(a, b, SLACK); }

    public Catenary(Vec3 a, Vec3 b, double slack) {
        this.a = a; this.b = b;
        double dx = b.x - a.x, dz = b.z - a.z, h = b.y - a.y;
        double d = Math.sqrt(dx * dx + dz * dz);
        int n = Math.max(4, (int) Math.ceil(d * 3) + 2);
        pts = new Vec3[n + 1];
        if (d < 0.05) {   // na vertical: linha reta
            for (int i = 0; i <= n; i++) pts[i] = a.lerp(b, i / (double) n);
        } else {
            double chord = Math.sqrt(d * d + h * h);
            double L = chord * slack;
            double r = Math.sqrt(Math.max(L * L - h * h, d * d * 1.0001)) / d;   // sinh(x)/x = r
            double x = solve(r);
            double ca = d / (2 * x);   // parametro "a" da catenaria
            double x0 = d / 2 - ca * atanh(Math.max(-0.999999, Math.min(0.999999, h / L)));
            double c = -ca * Math.cosh(-x0 / ca);
            for (int i = 0; i <= n; i++) {
                double t = i / (double) n, u = t * d;
                double y = ca * Math.cosh((u - x0) / ca) + c;
                pts[i] = new Vec3(a.x + dx * t, a.y + y, a.z + dz * t);
            }
            pts[n] = b;   // fecha certinho no ponto final
        }
        len = new double[n + 1];
        for (int i = 1; i <= n; i++) len[i] = len[i - 1] + pts[i].distanceTo(pts[i - 1]);
        total = len[n];
    }

    private static double atanh(double v) { return 0.5 * Math.log((1 + v) / (1 - v)); }

    // resolve sinh(x)/x = r (r > 1) pelo metodo de Newton
    private static double solve(double r) {
        double x = r < 3 ? Math.sqrt(6 * (r - 1)) : Math.log(2 * r) + Math.log(Math.log(2 * r));
        for (int i = 0; i < 30; i++) {
            double s = Math.sinh(x), c = Math.cosh(x);
            double f = s / x - r, df = (c * x - s) / (x * x);
            double nx = x - f / df;
            if (nx <= 0) nx = x / 2;
            if (Math.abs(nx - x) < 1e-9) return nx;
            x = nx;
        }
        return x;
    }

    // ponto a uma distancia s (em blocos) do comeco, andando pelo cabo
    public Vec3 at(double s) {
        if (s <= 0) return pts[0];
        if (s >= total) return pts[pts.length - 1];
        int i = index(s);
        double seg = len[i + 1] - len[i];
        return pts[i].lerp(pts[i + 1], seg < 1e-9 ? 0 : (s - len[i]) / seg);
    }

    // direcao do cabo (unitaria, do comeco para o fim) na distancia s
    public Vec3 tangent(double s) {
        int i = index(Math.max(0, Math.min(total - 1e-6, s)));
        Vec3 t = pts[i + 1].subtract(pts[i]);
        double l = t.length();
        return l < 1e-9 ? new Vec3(0, -1, 0) : t.scale(1 / l);
    }

    private int index(double s) {
        int lo = 0, hi = len.length - 2;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (len[mid] <= s) lo = mid; else hi = mid - 1;
        }
        return lo;
    }

    // ponto do cabo mais perto de um raio (olho -> olho + dir * reach). Devolve {distancia ate o raio, s} ou null
    public double[] closestToRay(Vec3 eye, Vec3 dir, double reach) {
        double best = Double.MAX_VALUE, bestS = 0;
        for (int i = 0; i < pts.length - 1; i++) {
            Vec3 p = pts[i], q = pts[i + 1];
            for (int k = 0; k < 4; k++) {   // 4 amostras por pedaco
                double f = k / 4.0;
                Vec3 m = p.lerp(q, f);
                Vec3 rel = m.subtract(eye);
                double along = rel.dot(dir);
                if (along < 0 || along > reach) continue;
                double dist = rel.subtract(dir.scale(along)).length();
                if (dist < best) { best = dist; bestS = len[i] + (len[i + 1] - len[i]) * f; }
            }
        }
        return best == Double.MAX_VALUE ? null : new double[]{best, bestS};
    }
}
