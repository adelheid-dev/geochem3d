package io.geochem3d.engine;

import io.geochem3d.chemistry.ProcessCatalog;
import io.geochem3d.chemistry.RefiningProcess;
import io.geochem3d.geopolitics.Nation;
import io.geochem3d.geopolitics.TradeGraph;

import java.util.*;

/**
 * Topologia do mundo: nações, grafo comercial, instalações, rotas, mercados e
 * pontos de estrangulamento (chokepoints) candidatos a bloqueio.
 */
public final class Scenario {

    public record Chokepoint(String name, double lat, double lon) {}

    final TradeGraph graph = new TradeGraph();
    final Map<String, Facility> facilities = new LinkedHashMap<>();
    final List<Route> routes = new ArrayList<>();
    final Map<String, Market> markets = new LinkedHashMap<>();
    final List<Chokepoint> chokepoints = new ArrayList<>();

    public TradeGraph graph()                   { return graph; }
    public Collection<Facility> facilities()    { return facilities.values(); }
    public Facility facility(String id)         { return facilities.get(id); }
    public List<Route> routes()                 { return routes; }
    public Collection<Market> markets()         { return markets.values(); }
    public List<Chokepoint> chokepoints()       { return chokepoints; }

    private void add(Facility f) { facilities.put(f.id(), f); }

    /** Cria todas as rotas mina→refinaria que compartilham o mesmo processo. */
    private void buildRoutes() {
        for (Facility m : facilities.values()) {
            if (m.type() != Facility.Type.MINE) continue;
            for (Facility r : facilities.values())
                if (r.type() == Facility.Type.REFINERY && r.processId().equals(m.processId()))
                    routes.add(new Route(m, r));
        }
    }

    /** Oferta nominal de metal por tick (kt), usada como referência pelos mercados. */
    private void calibrateMarkets() {
        Map<String, Double> nominal = new HashMap<>();
        for (Facility m : facilities.values()) {
            if (m.type() != Facility.Type.MINE) continue;
            RefiningProcess p = ProcessCatalog.get(m.processId());
            double metal = m.baseRateKt() * m.oreGrade() * p.stoichiometricFactor() * p.primaryRecovery();
            nominal.merge(p.metal(), metal * graphStability(m.nationCode()), Double::sum);
        }
        markets.values().forEach(mk -> mk.setNominalSupply(nominal.getOrDefault(mk.metal(), 0.0)));
    }

    private double graphStability(String nation) {
        return 0.5 + 0.5 * graph.nation(nation).baseStability();
    }

    void reset() {
        graph.reset();
        facilities.values().forEach(Facility::reset);
        routes.forEach(r -> r.setStatus(Route.Status.OPEN, null));
        calibrateMarkets();
        markets.values().forEach(Market::reset);
    }

    /** Cenário padrão: cadeias globais de Fe, Cu, Al e Zn. */
    public static Scenario standard() {
        Scenario s = new Scenario();
        TradeGraph g = s.graph;

        g.addNation(new Nation("BRA", "Brasil",          -14.2, -51.9, 0.70));
        g.addNation(new Nation("CHL", "Chile",           -35.7, -71.5, 0.75));
        g.addNation(new Nation("AUS", "Austrália",       -25.3, 133.8, 0.90));
        g.addNation(new Nation("CHN", "China",            35.9, 104.2, 0.80));
        g.addNation(new Nation("USA", "Estados Unidos",   38.0, -97.0, 0.80));
        g.addNation(new Nation("DEU", "Alemanha",         51.2,  10.4, 0.90));
        g.addNation(new Nation("SAU", "Arábia Saudita",   23.9,  45.1, 0.65));
        g.addNation(new Nation("KOR", "Coreia do Sul",    35.9, 127.8, 0.85));

        g.connect("CHN", "USA", -0.35, 0.25);
        g.connect("CHN", "AUS", -0.15, 0.08);
        g.connect("USA", "DEU",  0.60, 0.03);
        g.connect("USA", "KOR",  0.65, 0.02);
        g.connect("USA", "AUS",  0.70, 0.02);
        g.connect("BRA", "CHN",  0.40, 0.04);
        g.connect("CHL", "CHN",  0.45, 0.03);
        g.connect("SAU", "USA",  0.30, 0.05);
        g.connect("SAU", "CHN",  0.35, 0.04);
        g.connect("DEU", "CHN",  0.10, 0.06);
        g.connectAllRemaining(0.20, 0.05);

        // Minas (kt/tick, teor do mineral, capacidade do navio em kt)
        s.add(Facility.mine("CARAJAS",   "Carajás (Fe)",        "BRA",  -6.07,  -50.17, "FE_BLAST", 60, 0.94, 180));
        s.add(Facility.mine("PILBARA",   "Pilbara / Port Hedland (Fe)", "AUS", -20.31, 118.58, "FE_BLAST", 70, 0.90, 180));
        s.add(Facility.mine("ESCONDIDA", "Escondida (Cu)",      "CHL", -24.27,  -69.07, "CU_SMELT",  6, 0.40,  40));
        s.add(Facility.mine("WEIPA",     "Weipa (bauxita)",     "AUS", -12.63,  141.87, "AL_HALL",  40, 0.50, 120));
        s.add(Facility.mine("TROMBETAS", "Trombetas (bauxita)", "BRA",  -1.47,  -56.38, "AL_HALL",  30, 0.50, 120));
        s.add(Facility.mine("REDDOG",    "Red Dog (Zn)",        "USA",  68.07, -162.87, "ZN_CARBO",  5, 0.55,  40));

        // Refinarias (pureza-alvo graduável)
        s.add(Facility.refinery("BAOSHAN",     "Baoshan (aço)",          "CHN", 31.40, 121.50, "FE_BLAST", 0.970));
        s.add(Facility.refinery("DUISBURG",    "Duisburg (aço)",         "DEU", 51.43,   6.76, "FE_BLAST", 0.985));
        s.add(Facility.refinery("GUIXI",       "Guixi (cobre catódico)", "CHN", 28.25, 117.20, "CU_SMELT", 0.9999));
        s.add(Facility.refinery("HAMBURG",     "Hamburgo (cobre)",       "DEU", 53.53,  10.00, "CU_SMELT", 0.9995));
        s.add(Facility.refinery("BAOTOU",      "Baotou (alumínio)",      "CHN", 40.65, 109.84, "AL_HALL",  0.999));
        s.add(Facility.refinery("RASALKHAIR",  "Ras Al Khair (alumínio)","SAU", 27.50,  49.20, "AL_HALL",  0.998));
        s.add(Facility.refinery("ONSAN",       "Onsan (zinco)",          "KOR", 35.43, 129.35, "ZN_CARBO", 0.995));
        s.add(Facility.refinery("CLARKSVILLE", "Clarksville (zinco)",    "USA", 36.53, -87.36, "ZN_CARBO", 0.990));

        s.markets.put("Fe", new Market("Fe", 450));
        s.markets.put("Cu", new Market("Cu", 9500));
        s.markets.put("Al", new Market("Al", 2400));
        s.markets.put("Zn", new Market("Zn", 2800));

        s.chokepoints.addAll(List.of(
            new Chokepoint("Estreito de Malaca",     2.5,  101.5),
            new Chokepoint("Estreito de Ormuz",     26.6,   56.3),
            new Chokepoint("Canal de Suez",         30.5,   32.3),
            new Chokepoint("Bab-el-Mandeb",         12.6,   43.3),
            new Chokepoint("Canal do Panamá",        9.1,  -79.7),
            new Chokepoint("Cabo da Boa Esperança", -34.4,   18.5),
            new Chokepoint("Estreito de Taiwan",    24.5,  119.5),
            new Chokepoint("Mar da China Meridional", 12.0, 114.0),
            new Chokepoint("Atlântico Equatorial",   0.0,  -25.0),
            new Chokepoint("Pacífico Norte",        40.0, -150.0)));

        s.buildRoutes();
        s.calibrateMarkets();
        s.markets.values().forEach(Market::reset);
        return s;
    }
}
