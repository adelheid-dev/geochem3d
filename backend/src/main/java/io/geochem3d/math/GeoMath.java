package io.geochem3d.math;

import java.util.ArrayList;
import java.util.List;

/**
 * Conversões geográficas ↔ R^3 e geometria de grandes círculos.
 *
 * <p>Convenção (compatível com Three.js, Y para cima):
 * <pre>
 *   x =  R cos(lat) cos(lon)
 *   y =  R sin(lat)
 *   z = -R cos(lat) sin(lon)
 * </pre>
 * Assim lon=0/lat=0 aponta para +X e o polo norte para +Y.
 */
public final class GeoMath {

    public static final double EARTH_RADIUS_KM = 6371.0;

    private GeoMath() {}

    public static Vec3 toCartesian(double latDeg, double lonDeg, double radius) {
        double lat = Math.toRadians(latDeg);
        double lon = Math.toRadians(lonDeg);
        double c = Math.cos(lat);
        return new Vec3(radius * c * Math.cos(lon), radius * Math.sin(lat), -radius * c * Math.sin(lon));
    }

    /** Posição no globo unitário (raio 1) — a unidade usada no protocolo da API. */
    public static Vec3 toUnitSphere(double latDeg, double lonDeg) {
        return toCartesian(latDeg, lonDeg, 1.0);
    }

    /** Retorna {lat, lon} em graus. */
    public static double[] toGeographic(Vec3 p) {
        double r = p.length();
        double lat = Math.toDegrees(Math.asin(p.y() / r));
        double lon = Math.toDegrees(Math.atan2(-p.z(), p.x()));
        return new double[] { lat, lon };
    }

    /** Distância de grande círculo em km entre dois pontos geográficos. */
    public static double greatCircleKm(double lat1, double lon1, double lat2, double lon2) {
        Vec3 a = toUnitSphere(lat1, lon1);
        Vec3 b = toUnitSphere(lat2, lon2);
        return a.angleTo(b) * EARTH_RADIUS_KM;
    }

    /**
     * Amostra o arco de grande círculo entre a e b (pontos na esfera unitária) usando
     * quaternions: gira-se a em torno de (a × b) por frações do ângulo total.
     *
     * @param altitude elevação do arco acima da superfície (0 = rente), aplicada em forma de seno
     */
    public static List<Vec3> greatCircleArc(Vec3 a, Vec3 b, int segments, double altitude) {
        Vec3 ua = a.normalize(), ub = b.normalize();
        double angle = ua.angleTo(ub);
        Vec3 axis = ua.cross(ub);
        List<Vec3> pts = new ArrayList<>(segments + 1);
        if (axis.length() < 1e-9) { // pontos coincidentes ou antipodais
            axis = Math.abs(ua.y()) < 0.9 ? ua.cross(Vec3.UNIT_Y) : ua.cross(Vec3.UNIT_X);
        }
        for (int i = 0; i <= segments; i++) {
            double t = (double) i / segments;
            Vec3 p = Quaternion.fromAxisAngle(axis, angle * t).rotate(ua);
            double h = 1.0 + altitude * Math.sin(Math.PI * t);
            pts.add(p.scale(h));
        }
        return pts;
    }

    /** Ponto na fração t ∈ [0,1] do grande círculo a→b (SLERP vetorial). */
    public static Vec3 slerpPoint(Vec3 a, Vec3 b, double t) {
        Vec3 ua = a.normalize(), ub = b.normalize();
        double angle = ua.angleTo(ub);
        if (angle < 1e-9) return ua;
        double s = Math.sin(angle);
        return ua.scale(Math.sin((1 - t) * angle) / s).add(ub.scale(Math.sin(t * angle) / s));
    }
}
