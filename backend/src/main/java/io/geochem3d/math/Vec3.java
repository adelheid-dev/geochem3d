package io.geochem3d.math;

/**
 * Vetor imutável em R^3. Usado para posições no globo, normais e eixos de rotação.
 */
public record Vec3(double x, double y, double z) {

    public static final Vec3 ZERO = new Vec3(0, 0, 0);
    public static final Vec3 UNIT_X = new Vec3(1, 0, 0);
    public static final Vec3 UNIT_Y = new Vec3(0, 1, 0);
    public static final Vec3 UNIT_Z = new Vec3(0, 0, 1);

    public Vec3 add(Vec3 o)        { return new Vec3(x + o.x, y + o.y, z + o.z); }
    public Vec3 sub(Vec3 o)        { return new Vec3(x - o.x, y - o.y, z - o.z); }
    public Vec3 scale(double s)    { return new Vec3(x * s, y * s, z * s); }
    public double dot(Vec3 o)      { return x * o.x + y * o.y + z * o.z; }

    public Vec3 cross(Vec3 o) {
        return new Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x);
    }

    public double lengthSq()       { return dot(this); }
    public double length()         { return Math.sqrt(lengthSq()); }

    public Vec3 normalize() {
        double len = length();
        if (len < 1e-12) throw new ArithmeticException("Não é possível normalizar o vetor nulo");
        return scale(1.0 / len);
    }

    public double distance(Vec3 o) { return sub(o).length(); }

    /** Interpolação linear: t=0 → this, t=1 → o. */
    public Vec3 lerp(Vec3 o, double t) { return add(o.sub(this).scale(t)); }

    /** Ângulo (rad) entre dois vetores, numericamente estável via atan2. */
    public double angleTo(Vec3 o) {
        return Math.atan2(cross(o).length(), dot(o));
    }

    public boolean approxEquals(Vec3 o, double eps) {
        return Math.abs(x - o.x) < eps && Math.abs(y - o.y) < eps && Math.abs(z - o.z) < eps;
    }
}
