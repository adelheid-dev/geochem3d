package io.geochem3d.math;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GeometryTest {

    private static final double EPS = 1e-9;

    @Test
    void geographicToCartesianRoundTrip() {
        double[][] pts = { {0, 0}, {45, 90}, {-33.9, 18.4}, {89.9, -179.9}, {-12.5, 141.87} };
        for (double[] p : pts) {
            Vec3 v = GeoMath.toUnitSphere(p[0], p[1]);
            assertEquals(1.0, v.length(), EPS);
            double[] back = GeoMath.toGeographic(v);
            assertEquals(p[0], back[0], 1e-7);
            assertEquals(p[1], back[1], 1e-7);
        }
    }

    @Test
    void axesConventionIsYUp() {
        assertTrue(GeoMath.toUnitSphere(90, 0).approxEquals(Vec3.UNIT_Y, EPS));
        assertTrue(GeoMath.toUnitSphere(0, 0).approxEquals(Vec3.UNIT_X, EPS));
        assertTrue(GeoMath.toUnitSphere(0, 90).approxEquals(new Vec3(0, 0, -1), EPS));
    }

    @Test
    void greatCircleDistanceSaoPauloLisbon() {
        double km = GeoMath.greatCircleKm(-23.55, -46.63, 38.72, -9.14);
        assertEquals(7930, km, 40); // ~7.93 mil km
    }

    @Test
    void quaternionRotates90DegreesAroundY() {
        Quaternion q = Quaternion.fromAxisAngle(Vec3.UNIT_Y, Math.PI / 2);
        Vec3 r = q.rotate(Vec3.UNIT_X);
        assertTrue(r.approxEquals(new Vec3(0, 0, -1), EPS), r.toString());
    }

    @Test
    void quaternionCompositionAndInverse() {
        Quaternion a = Quaternion.fromAxisAngle(new Vec3(1, 2, 3), 0.7);
        Quaternion b = Quaternion.fromAxisAngle(new Vec3(-2, 0.5, 1), 1.3);
        Vec3 v = new Vec3(0.3, -1.2, 2.0);
        Vec3 seq = a.rotate(b.rotate(v));
        Vec3 comp = a.multiply(b).rotate(v);
        assertTrue(seq.approxEquals(comp, 1e-12));
        assertTrue(a.conjugate().rotate(a.rotate(v)).approxEquals(v, 1e-12));
        assertEquals(v.length(), a.rotate(v).length(), 1e-12);
    }

    @Test
    void fromToAlignsVectors() {
        Vec3 from = new Vec3(1, 1, 0).normalize();
        Vec3 to = new Vec3(0, -1, 1).normalize();
        assertTrue(Quaternion.fromTo(from, to).rotate(from).approxEquals(to, 1e-12));
        assertTrue(Quaternion.fromTo(Vec3.UNIT_X, Vec3.UNIT_X.scale(-1)).rotate(Vec3.UNIT_X)
            .approxEquals(Vec3.UNIT_X.scale(-1), 1e-12));
    }

    @Test
    void slerpHalfwayIsHalfAngle() {
        Quaternion q0 = Quaternion.IDENTITY;
        Quaternion q1 = Quaternion.fromAxisAngle(Vec3.UNIT_Z, Math.PI / 2);
        Vec3 mid = q0.slerp(q1, 0.5).rotate(Vec3.UNIT_X);
        assertEquals(Math.PI / 4, Vec3.UNIT_X.angleTo(mid), 1e-12);
    }

    @Test
    void greatCircleArcStaysOnSphereAndHitsEndpoints() {
        Vec3 a = GeoMath.toUnitSphere(-6.07, -50.17);
        Vec3 b = GeoMath.toUnitSphere(31.4, 121.5);
        List<Vec3> arc = GeoMath.greatCircleArc(a, b, 64, 0);
        assertEquals(65, arc.size());
        assertTrue(arc.get(0).approxEquals(a, 1e-12));
        assertTrue(arc.get(64).approxEquals(b, 1e-9));
        for (Vec3 p : arc) assertEquals(1.0, p.length(), 1e-12);
        assertTrue(GeoMath.slerpPoint(a, b, 0.5).approxEquals(arc.get(32), 1e-9));
    }

    @Test
    void segmentSphereCollisionCases() {
        Vec3 c = new Vec3(0, 0, 0);
        // atravessa
        assertTrue(Collision.segmentIntersectsSphere(new Vec3(-2, 0, 0), new Vec3(2, 0, 0), c, 1));
        // passa ao lado
        assertFalse(Collision.segmentIntersectsSphere(new Vec3(-2, 1.5, 0), new Vec3(2, 1.5, 0), c, 1));
        // tangente (raio exato)
        assertTrue(Collision.segmentIntersectsSphere(new Vec3(-2, 1, 0), new Vec3(2, 1, 0), c, 1));
        // inteiramente dentro
        assertTrue(Collision.segmentIntersectsSphere(new Vec3(-0.1, 0, 0), new Vec3(0.1, 0, 0), c, 1));
        // termina antes de alcançar
        assertFalse(Collision.segmentIntersectsSphere(new Vec3(-3, 0, 0), new Vec3(-1.5, 0, 0), c, 1));
        // começa depois / afastando-se
        assertFalse(Collision.segmentIntersectsSphere(new Vec3(1.5, 0, 0), new Vec3(3, 0, 0), c, 1));
        // termina dentro
        assertTrue(Collision.segmentIntersectsSphere(new Vec3(-3, 0, 0), new Vec3(-0.5, 0, 0), c, 1));
    }

    @Test
    void routeArcVsBlockadeOnGlobe() {
        Vec3 a = GeoMath.toUnitSphere(0, -30);
        Vec3 b = GeoMath.toUnitSphere(0, 30);
        List<Vec3> arc = GeoMath.greatCircleArc(a, b, 32, 0);
        Vec3 onPath = GeoMath.toUnitSphere(0, 0);
        Vec3 offPath = GeoMath.toUnitSphere(40, 0);
        double r = 500 / GeoMath.EARTH_RADIUS_KM;
        assertTrue(Collision.polylineIntersectsSphere(arc, onPath, r));
        assertFalse(Collision.polylineIntersectsSphere(arc, offPath, r));
    }
}
