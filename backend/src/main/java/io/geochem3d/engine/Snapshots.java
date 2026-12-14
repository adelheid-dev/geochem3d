package io.geochem3d.engine;

import java.util.List;
import java.util.Map;

/**
 * DTOs imutáveis serializados em JSON pela API. Coordenadas 3D estão no globo
 * unitário (raio 1), convenção Y-up compatível com Three.js.
 */
public final class Snapshots {

    private Snapshots() {}

    // ---------- Topologia (estática; GET /api/world) ----------

    public record Topology(List<NationDto> nations, List<FacilityDto> facilities,
                           List<RouteDto> routes, List<ChokepointDto> chokepoints) {}

    public record NationDto(String code, String name, double lat, double lon, double[] pos) {}

    public record FacilityDto(String id, String name, String type, String nation, String processId,
                              double lat, double lon, double[] pos, double targetPurity) {}

    public record RouteDto(String id, String mine, String refinery, double lengthKm, double[][] arc) {}

    public record ChokepointDto(String name, double lat, double lon, double[] pos) {}

    // ---------- Estado dinâmico (GET /api/state, WS /ws/state) ----------

    public record WorldState(long tick, boolean running, long seed,
                             List<ShipDto> ships, List<RouteStateDto> routes,
                             List<BlockadeDto> blockades, List<NationStateDto> nations,
                             List<RelationDto> relations, List<FacilityStateDto> facilities,
                             List<MarketDto> markets, Stats stats, List<SimEvent> recentEvents) {}

    public record ShipDto(String id, String route, double progress, String status,
                          double cargoKt, double[] pos) {}

    public record RouteStateDto(String id, String status, String reason, double tariff) {}

    public record BlockadeDto(String id, String name, double lat, double lon, double radiusKm,
                              double radiusUnit, double[] pos, int ttl, boolean manual) {}

    public record NationStateDto(String code, double stability) {}

    public record RelationDto(String from, String to, double relation, double tariff,
                              boolean embargo, boolean pinned) {}

    public record FacilityStateDto(String id, double stockpileKt, double outputKt,
                                   double energyMWh, double co2Kt) {}

    public record MarketDto(String metal, double price, double basePrice, double supplyIndex,
                            List<Double> history) {}

    public record Stats(int shipsAtSea, int shipsHeld, int activeEmbargoes, int activeBlockades,
                        long shipsDelivered, Map<String, Double> metalProducedKt,
                        double totalEnergyMWh, double totalCo2Kt, double stepMicros) {}
}
