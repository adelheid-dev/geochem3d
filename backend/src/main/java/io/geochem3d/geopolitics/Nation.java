package io.geochem3d.geopolitics;

/**
 * Nação participante. A estabilidade (0..1) evolui estocasticamente e influencia
 * a produção das minas e a probabilidade de bloqueios próximos.
 */
public final class Nation {

    private final String code;
    private final String name;
    private final double lat, lon;
    private final double baseStability;
    private double stability;

    public Nation(String code, String name, double lat, double lon, double stability) {
        this.code = code;
        this.name = name;
        this.lat = lat;
        this.lon = lon;
        this.baseStability = stability;
        this.stability = stability;
    }

    public String code()          { return code; }
    public String name()          { return name; }
    public double lat()           { return lat; }
    public double lon()           { return lon; }
    public double baseStability() { return baseStability; }
    public double stability()     { return stability; }

    public void setStability(double s) { this.stability = Math.max(0, Math.min(1, s)); }

    public void reset() { this.stability = baseStability; }
}
