package io.geochem3d.math;

import java.util.List;

/**
 * Testes de colisão usados para detectar se uma rota atravessa uma zona de bloqueio.
 */
public final class Collision {

    private Collision() {}

    /**
     * Interseção segmento-esfera.
     *
     * <p>Parametriza P(t) = A + t·d, d = B − A, t ∈ [0,1], e resolve |P(t) − C|² = r²:
     * <pre>  (d·d) t² + 2 (d·m) t + (m·m − r²) = 0,   m = A − C</pre>
     * Há colisão se alguma raiz cair em [0,1] ou se o segmento estiver inteiramente dentro.
     */
    public static boolean segmentIntersectsSphere(Vec3 a, Vec3 b, Vec3 center, double radius) {
        Vec3 d = b.sub(a);
        Vec3 m = a.sub(center);
        double r2 = radius * radius;
        double c = m.dot(m) - r2;
        if (c <= 0) return true;                 // A está dentro da esfera

        double aa = d.dot(d);
        if (aa < 1e-18) return false;            // segmento degenerado fora da esfera
        double bb = m.dot(d);
        if (bb > 0) return false;                // A fora e segmento se afastando
        double disc = bb * bb - aa * c;
        if (disc < 0) return false;              // reta não toca a esfera
        double t = (-bb - Math.sqrt(disc)) / aa; // primeira raiz
        return t <= 1.0;
    }

    /** Distância mínima entre um ponto e um segmento — útil para medir "proximidade" de bloqueios. */
    public static double pointSegmentDistance(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.sub(a);
        double len2 = ab.lengthSq();
        if (len2 < 1e-18) return p.distance(a);
        double t = Math.max(0, Math.min(1, p.sub(a).dot(ab) / len2));
        return p.distance(a.add(ab.scale(t)));
    }

    /** Verifica uma polilinha (ex.: arco de grande círculo amostrado) contra uma esfera. */
    public static boolean polylineIntersectsSphere(List<Vec3> pts, Vec3 center, double radius) {
        for (int i = 0; i + 1 < pts.size(); i++) {
            if (segmentIntersectsSphere(pts.get(i), pts.get(i + 1), center, radius)) return true;
        }
        return false;
    }
}
