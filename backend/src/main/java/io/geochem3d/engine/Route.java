package io.geochem3d.engine;

import io.geochem3d.math.GeoMath;
import io.geochem3d.math.Vec3;

import java.util.List;

/**
 * Rota marítima mina → refinaria ao longo do grande círculo.
 * {@code surfaceArc} (altitude 0) é usado para colisão; {@code renderArc} (elevado) para desenho.
 */
public final class Route {

    public enum Status { OPEN, EMBARGO, BLOCKADE }

    public static final int ARC_SEGMENTS = 64;

    private final String id;
    private final Facility mine, refinery;
    private final double lengthKm;
    private final List<Vec3> surfaceArc, renderArc;
    private Status status = Status.OPEN;
    private String blockedBy;

    public Route(Facility mine, Facility refinery) {
        this.id = mine.id() + "->" + refinery.id();
        this.mine = mine;
        this.refinery = refinery;
        this.lengthKm = GeoMath.greatCircleKm(mine.lat(), mine.lon(), refinery.lat(), refinery.lon());
        this.surfaceArc = List.copyOf(GeoMath.greatCircleArc(mine.position(), refinery.position(), ARC_SEGMENTS, 0));
        double alt = Math.min(0.15, 0.03 + lengthKm / GeoMath.EARTH_RADIUS_KM * 0.05);
        this.renderArc = List.copyOf(GeoMath.greatCircleArc(mine.position(), refinery.position(), ARC_SEGMENTS, alt));
    }

    public String id()              { return id; }
    public Facility mine()          { return mine; }
    public Facility refinery()      { return refinery; }
    public double lengthKm()        { return lengthKm; }
    public List<Vec3> surfaceArc()  { return surfaceArc; }
    public List<Vec3> renderArc()   { return renderArc; }
    public Status status()          { return status; }
    public String blockedBy()       { return blockedBy; }

    void setStatus(Status s, String reason) { status = s; blockedBy = reason; }

    /** Posição na superfície para a fração t do trajeto. */
    public Vec3 pointAt(double t) {
        return GeoMath.slerpPoint(mine.position(), refinery.position(), Math.max(0, Math.min(1, t)));
    }
}
