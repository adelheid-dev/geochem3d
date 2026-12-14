package io.geochem3d.math;

/**
 * Quaternion unitário q = w + xi + yj + zk para rotações 3D sem gimbal lock.
 * Usado para girar o globo, orientar navios ao longo das rotas e interpolar (SLERP).
 */
public record Quaternion(double w, double x, double y, double z) {

    public static final Quaternion IDENTITY = new Quaternion(1, 0, 0, 0);

    /** Rotação de {@code angleRad} em torno de {@code axis} (regra da mão direita). */
    public static Quaternion fromAxisAngle(Vec3 axis, double angleRad) {
        Vec3 n = axis.normalize();
        double h = angleRad / 2.0;
        double s = Math.sin(h);
        return new Quaternion(Math.cos(h), n.x() * s, n.y() * s, n.z() * s);
    }

    /** Menor rotação que leva a direção {@code from} até {@code to}. */
    public static Quaternion fromTo(Vec3 from, Vec3 to) {
        Vec3 a = from.normalize(), b = to.normalize();
        double d = a.dot(b);
        if (d > 1 - 1e-12) return IDENTITY;
        if (d < -1 + 1e-12) {
            // 180°: qualquer eixo ortogonal serve
            Vec3 ortho = Math.abs(a.x()) < 0.9 ? Vec3.UNIT_X : Vec3.UNIT_Y;
            return fromAxisAngle(a.cross(ortho), Math.PI);
        }
        Vec3 c = a.cross(b);
        return new Quaternion(1 + d, c.x(), c.y(), c.z()).normalize();
    }

    /** Produto de Hamilton: (this * o) aplica primeiro o, depois this. */
    public Quaternion multiply(Quaternion o) {
        return new Quaternion(
            w * o.w - x * o.x - y * o.y - z * o.z,
            w * o.x + x * o.w + y * o.z - z * o.y,
            w * o.y - x * o.z + y * o.w + z * o.x,
            w * o.z + x * o.y - y * o.x + z * o.w);
    }

    public Quaternion conjugate() { return new Quaternion(w, -x, -y, -z); }

    public double norm() { return Math.sqrt(w * w + x * x + y * y + z * z); }

    public Quaternion normalize() {
        double n = norm();
        return new Quaternion(w / n, x / n, y / n, z / n);
    }

    /** Rotaciona v: v' = q v q*. Implementação otimizada (sem montar quaternions). */
    public Vec3 rotate(Vec3 v) {
        Vec3 u = new Vec3(x, y, z);
        Vec3 t = u.cross(v).scale(2);
        return v.add(t.scale(w)).add(u.cross(t));
    }

    /** Interpolação esférica — rotação de velocidade angular constante. */
    public Quaternion slerp(Quaternion o, double t) {
        double cos = w * o.w + x * o.x + y * o.y + z * o.z;
        Quaternion target = o;
        if (cos < 0) { // caminho mais curto
            cos = -cos;
            target = new Quaternion(-o.w, -o.x, -o.y, -o.z);
        }
        if (cos > 0.9995) { // quase colineares: lerp normalizado
            return new Quaternion(
                w + t * (target.w - w), x + t * (target.x - x),
                y + t * (target.y - y), z + t * (target.z - z)).normalize();
        }
        double theta = Math.acos(cos);
        double s = Math.sin(theta);
        double a = Math.sin((1 - t) * theta) / s;
        double b = Math.sin(t * theta) / s;
        return new Quaternion(
            a * w + b * target.w, a * x + b * target.x,
            a * y + b * target.y, a * z + b * target.z);
    }
}
