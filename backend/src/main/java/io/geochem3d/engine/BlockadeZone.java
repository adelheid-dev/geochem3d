package io.geochem3d.engine;

import io.geochem3d.math.GeoMath;
import io.geochem3d.math.Vec3;

/**
 * Zona de bloqueio modelada como esfera centrada na superfície do globo unitário.
 * O raio em km é convertido para unidades do globo (r/R_terra ≈ corda para raios pequenos).
 */
public final class BlockadeZone {

    private final String id, name;
    private final double lat, lon, radiusKm;
    private final Vec3 center;
    private final double radiusUnit;
    private final boolean manual;
    private int ttl;

    public BlockadeZone(String id, String name, double lat, double lon, double radiusKm, int ttl, boolean manual) {
        this.id = id; this.name = name; this.lat = lat; this.lon = lon;
        this.radiusKm = radiusKm; this.ttl = ttl; this.manual = manual;
        this.center = GeoMath.toUnitSphere(lat, lon);
        this.radiusUnit = radiusKm / GeoMath.EARTH_RADIUS_KM;
    }

    public String id()         { return id; }
    public String name()       { return name; }
    public double lat()        { return lat; }
    public double lon()        { return lon; }
    public double radiusKm()   { return radiusKm; }
    public Vec3 center()       { return center; }
    public double radiusUnit() { return radiusUnit; }
    public boolean manual()    { return manual; }
    public int ttl()           { return ttl; }

    /** Decrementa o tempo de vida; ttl &lt; 0 significa permanente. Retorna true se expirou. */
    boolean tick() {
        if (ttl < 0) return false;
        return --ttl <= 0;
    }
}
