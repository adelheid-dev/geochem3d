package io.geochem3d.engine;

import io.geochem3d.math.GeoMath;
import io.geochem3d.math.Vec3;

/**
 * Instalação física: mina (produz minério) ou refinaria (converte minério em metal).
 * Quantidades em quilotoneladas (kt).
 */
public final class Facility {

    public enum Type { MINE, REFINERY }

    private final String id, name, nationCode, processId;
    private final Type type;
    private final double lat, lon;
    private final Vec3 position;

    // mina
    private final double baseRateKt, oreGrade, shipCapacityKt;
    // refinaria
    private final double targetPurity;

    // estado dinâmico
    private double stockpileKt;
    private double outputKt, energyMWh, co2Kt;

    private Facility(String id, String name, Type type, String nationCode, double lat, double lon,
                     String processId, double baseRateKt, double oreGrade, double shipCapacityKt,
                     double targetPurity) {
        this.id = id; this.name = name; this.type = type; this.nationCode = nationCode;
        this.lat = lat; this.lon = lon; this.processId = processId;
        this.baseRateKt = baseRateKt; this.oreGrade = oreGrade; this.shipCapacityKt = shipCapacityKt;
        this.targetPurity = targetPurity;
        this.position = GeoMath.toUnitSphere(lat, lon);
    }

    public static Facility mine(String id, String name, String nation, double lat, double lon,
                                String processId, double rateKtPerTick, double oreGrade, double shipKt) {
        return new Facility(id, name, Type.MINE, nation, lat, lon, processId, rateKtPerTick, oreGrade, shipKt, 0);
    }

    public static Facility refinery(String id, String name, String nation, double lat, double lon,
                                    String processId, double targetPurity) {
        return new Facility(id, name, Type.REFINERY, nation, lat, lon, processId, 0, 0, 0, targetPurity);
    }

    public String id()             { return id; }
    public String name()           { return name; }
    public Type type()             { return type; }
    public String nationCode()     { return nationCode; }
    public double lat()            { return lat; }
    public double lon()            { return lon; }
    public Vec3 position()         { return position; }
    public String processId()      { return processId; }
    public double baseRateKt()     { return baseRateKt; }
    public double oreGrade()       { return oreGrade; }
    public double shipCapacityKt() { return shipCapacityKt; }
    public double targetPurity()   { return targetPurity; }
    public double stockpileKt()    { return stockpileKt; }
    public double outputKt()       { return outputKt; }
    public double energyMWh()      { return energyMWh; }
    public double co2Kt()          { return co2Kt; }

    void addStockpile(double kt)   { stockpileKt += kt; }
    void takeStockpile(double kt)  { stockpileKt -= kt; }
    void recordRefining(double metalKt, double mwh, double co2) {
        outputKt += metalKt; energyMWh += mwh; co2Kt += co2;
    }

    void reset() { stockpileKt = 0; outputKt = 0; energyMWh = 0; co2Kt = 0; }
}
