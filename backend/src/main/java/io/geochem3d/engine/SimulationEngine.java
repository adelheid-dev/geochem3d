package io.geochem3d.engine;

import io.geochem3d.chemistry.ProcessCatalog;
import io.geochem3d.chemistry.RefiningProcess;
import io.geochem3d.chemistry.RefiningResult;
import io.geochem3d.engine.Snapshots.*;
import io.geochem3d.geopolitics.Nation;
import io.geochem3d.geopolitics.TradeGraph;
import io.geochem3d.geopolitics.TradeRelation;
import io.geochem3d.math.Collision;
import io.geochem3d.math.Vec3;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

/**
 * Motor da simulação. Cada {@link #step()} avança o mundo em um tick (1 dia):
 * <ol>
 *   <li>Dinâmica geopolítica estocástica (estabilidade, relações, tarifas, embargos)</li>
 *   <li>Ciclo de vida das zonas de bloqueio (expiração e surgimento aleatório)</li>
 *   <li>Status das rotas (embargo / colisão arco × esfera de bloqueio)</li>
 *   <li>Movimento dos navios (colisão segmento × esfera ⇒ navio retido)</li>
 *   <li>Chegada às refinarias ⇒ refino estequiométrico + termodinâmico</li>
 *   <li>Produção das minas e despacho de navios pela rota de menor custo</li>
 *   <li>Formação de preços dos metais</li>
 * </ol>
 * Todos os métodos públicos são thread-safe (sincronizados no próprio motor).
 */
public final class SimulationEngine {

    private static final int EVENT_BUFFER = 500;

    private SimConfig config;
    private Scenario scenario;
    private RandomGenerator rng;

    private long tick;
    private long shipSeq, blockadeSeq, shipsDelivered;
    private double lastStepMicros;
    private final List<Ship> ships = new ArrayList<>();
    private final Map<String, BlockadeZone> blockades = new LinkedHashMap<>();
    private final Deque<SimEvent> events = new ArrayDeque<>();
    private final Map<String, Double> supplyThisTick = new LinkedHashMap<>();

    private final List<Consumer<WorldState>> listeners = new CopyOnWriteArrayList<>();
    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> loop;

    public SimulationEngine(SimConfig config) {
        reset(config);
    }

    // =====================================================================
    // Controle
    // =====================================================================

    public synchronized void reset(SimConfig cfg) {
        this.config = cfg;
        this.scenario = Scenario.standard();
        this.rng = new SplittableRandom(cfg.seed());
        this.tick = 0;
        this.shipSeq = 0;
        this.blockadeSeq = 0;
        this.shipsDelivered = 0;
        ships.clear();
        blockades.clear();
        events.clear();
        log(SimEvent.Type.INFO, "Simulação iniciada com seed " + cfg.seed());
    }

    public synchronized void start() {
        if (loop != null && !loop.isDone()) return;
        if (scheduler == null) {
            scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "geochem3d-sim");
                t.setDaemon(true);
                return t;
            });
        }
        loop = scheduler.scheduleAtFixedRate(this::stepAndPublish, 0, config.tickMillis(), TimeUnit.MILLISECONDS);
    }

    public synchronized void pause() {
        if (loop != null) loop.cancel(false);
        loop = null;
    }

    public synchronized boolean isRunning() { return loop != null && !loop.isDone(); }

    public synchronized void setTickMillis(long ms) {
        boolean wasRunning = isRunning();
        pause();
        config = config.withTickMillis(Math.max(10, ms));
        if (wasRunning) start();
    }

    public void shutdown() {
        pause();
        if (scheduler != null) scheduler.shutdownNow();
    }

    public void addListener(Consumer<WorldState> l)    { listeners.add(l); }
    public void removeListener(Consumer<WorldState> l) { listeners.remove(l); }

    private void stepAndPublish() {
        WorldState s;
        try {
            synchronized (this) {
                step();
                s = snapshot();
            }
            for (Consumer<WorldState> l : listeners) l.accept(s);
        } catch (RuntimeException e) {
            // Nunca deixar uma exceção matar o agendador silenciosamente
            System.err.println("[geochem3d] erro no tick " + tick + ": " + e);
            e.printStackTrace();
        }
    }

    /** Avança N ticks e publica o estado final aos listeners. */
    public WorldState stepN(int n) {
        WorldState s;
        synchronized (this) {
            for (int i = 0; i < n; i++) step();
            s = snapshot();
        }
        for (Consumer<WorldState> l : listeners) l.accept(s);
        return s;
    }

    // =====================================================================
    // Tick
    // =====================================================================

    public synchronized void step() {
        long t0 = System.nanoTime();
        tick++;
        supplyThisTick.clear();

        evolveGeopolitics();
        evolveBlockades();
        updateRouteStatus();
        moveShips();
        produceAndDispatch();
        updateMarkets();

        lastStepMicros = (System.nanoTime() - t0) / 1000.0;
    }

    private void evolveGeopolitics() {
        TradeGraph g = scenario.graph();
        for (Nation n : g.nations()) {
            double s = n.stability();
            s += 0.03 * (n.baseStability() - s) + config.stabilityVolatility() * rng.nextGaussian();
            n.setStability(s);
        }

        // Choque compartilhado por par (a,b) e (b,a) + componente idiossincrático
        List<Nation> ns = new ArrayList<>(g.nations());
        for (int i = 0; i < ns.size(); i++) {
            for (int j = i + 1; j < ns.size(); j++) {
                String a = ns.get(i).code(), b = ns.get(j).code();
                double shared = rng.nextGaussian();
                double instability = (2 - ns.get(i).stability() - ns.get(j).stability()) / 2;
                for (String[] pair : new String[][] { {a, b}, {b, a} }) {
                    TradeRelation e = g.edge(pair[0], pair[1]).orElse(null);
                    if (e == null || e.pinned()) continue;
                    double eps = 0.8 * shared + 0.6 * rng.nextGaussian();
                    double drift = config.relationReversion() * (e.baseRelation() - e.relation());
                    double r = e.relation() + drift + config.relationVolatility() * (0.6 + instability) * eps;
                    e.setRelation(r);
                    e.setTariff(e.baseTariff() + 0.4 * Math.max(0, -e.relation()));
                    if (!e.embargo() && e.relation() < config.embargoOn()) {
                        e.setEmbargo(true);
                        log(SimEvent.Type.EMBARGO, String.format("%s impõe embargo a %s (relação %.2f)",
                            e.from(), e.to(), e.relation()));
                    } else if (e.embargo() && e.relation() > config.embargoOff()) {
                        e.setEmbargo(false);
                        log(SimEvent.Type.EMBARGO_LIFTED, e.from() + " suspende embargo a " + e.to());
                    }
                }
            }
        }
    }

    private void evolveBlockades() {
        Iterator<BlockadeZone> it = blockades.values().iterator();
        while (it.hasNext()) {
            BlockadeZone z = it.next();
            if (z.tick()) {
                it.remove();
                log(SimEvent.Type.BLOCKADE_CLEARED, "Bloqueio encerrado: " + z.name());
            }
        }

        double meanInstability = scenario.graph().nations().stream()
            .mapToDouble(n -> 1 - n.stability()).average().orElse(0);
        double p = config.blockadeRate() * (0.5 + 2 * meanInstability);
        if (rng.nextDouble() < p) {
            List<Scenario.Chokepoint> cps = scenario.chokepoints();
            Scenario.Chokepoint cp = cps.get(rng.nextInt(cps.size()));
            boolean exists = blockades.values().stream().anyMatch(b -> b.name().equals(cp.name()));
            if (!exists) {
                double radius = 300 + rng.nextDouble() * 900;
                int ttl = 10 + rng.nextInt(50);
                addBlockadeInternal(cp.name(), cp.lat(), cp.lon(), radius, ttl, false);
            }
        }
    }

    private BlockadeZone addBlockadeInternal(String name, double lat, double lon, double radiusKm,
                                             int ttl, boolean manual) {
        BlockadeZone z = new BlockadeZone("B" + (++blockadeSeq), name, lat, lon, radiusKm, ttl, manual);
        blockades.put(z.id(), z);
        log(SimEvent.Type.BLOCKADE, String.format("Bloqueio em %s (raio %.0f km, %s)", name, radiusKm,
            ttl < 0 ? "permanente" : ttl + " dias"));
        return z;
    }

    private void updateRouteStatus() {
        TradeGraph g = scenario.graph();
        for (Route r : scenario.routes()) {
            String exp = r.mine().nationCode(), imp = r.refinery().nationCode();
            if (!g.canTrade(exp, imp)) {
                r.setStatus(Route.Status.EMBARGO, exp + "↔" + imp);
                continue;
            }
            BlockadeZone hit = null;
            for (BlockadeZone z : blockades.values()) {
                if (Collision.polylineIntersectsSphere(r.surfaceArc(), z.center(), z.radiusUnit())) { hit = z; break; }
            }
            if (hit != null) r.setStatus(Route.Status.BLOCKADE, hit.name());
            else r.setStatus(Route.Status.OPEN, null);
        }
    }

    private void moveShips() {
        Iterator<Ship> it = ships.iterator();
        while (it.hasNext()) {
            Ship s = it.next();
            Route r = s.route();
            double dt = config.shipSpeedKmPerTick() / Math.max(1, r.lengthKm());
            Vec3 cur = r.pointAt(s.progress());
            Vec3 next = r.pointAt(s.progress() + dt);
            BlockadeZone hit = null;
            for (BlockadeZone z : blockades.values()) {
                if (Collision.segmentIntersectsSphere(cur, next, z.center(), z.radiusUnit())) { hit = z; break; }
            }
            if (hit != null) {
                if (s.status() == Ship.Status.SAILING)
                    log(SimEvent.Type.SHIP_HELD, "Navio " + s.id() + " retido por bloqueio em " + hit.name());
                s.hold();
                continue;
            }
            s.advance(dt);
            if (s.arrived()) {
                deliver(s);
                it.remove();
            }
        }
    }

    private void deliver(Ship s) {
        Facility mine = s.route().mine();
        Facility ref = s.route().refinery();
        RefiningProcess p = ProcessCatalog.get(ref.processId());
        RefiningResult res = p.refine(s.cargoKt(), mine.oreGrade(), ref.targetPurity());
        ref.recordRefining(res.productTonnes(), res.energyMWh() * 1000, res.co2Tonnes());
        supplyThisTick.merge(p.metal(), res.containedMetalTonnes(), Double::sum);
        shipsDelivered++;
    }

    private void produceAndDispatch() {
        TradeGraph g = scenario.graph();
        for (Facility m : scenario.facilities()) {
            if (m.type() != Facility.Type.MINE) continue;
            double stab = g.nation(m.nationCode()).stability();
            double produced = m.baseRateKt() * Math.max(0, 1 + 0.15 * rng.nextGaussian()) * (0.5 + 0.5 * stab);
            m.addStockpile(produced);

            while (m.stockpileKt() >= m.shipCapacityKt()) {
                Route best = null;
                double bestCost = Double.POSITIVE_INFINITY;
                for (Route r : scenario.routes()) {
                    if (r.mine() != m || r.status() != Route.Status.OPEN) continue;
                    double tariff = g.tariff(m.nationCode(), r.refinery().nationCode());
                    double cost = r.lengthKm() * (1 + tariff) * (1 + 0.1 * rng.nextDouble());
                    if (cost < bestCost) { bestCost = cost; best = r; }
                }
                if (best == null) break; // sem rota aberta: minério acumula no pátio
                m.takeStockpile(m.shipCapacityKt());
                ships.add(new Ship("S" + (++shipSeq), best, m.shipCapacityKt(), tick));
            }
        }
    }

    private void updateMarkets() {
        for (Market mk : scenario.markets()) {
            double change = mk.tick(supplyThisTick.getOrDefault(mk.metal(), 0.0), config.priceVolatility(), rng);
            if (Math.abs(change) > 0.04)
                log(SimEvent.Type.PRICE_SHOCK, String.format("Choque de preço em %s: %+.1f%% (US$ %.0f/t)",
                    mk.metal(), change * 100, mk.price()));
        }
    }

    private void log(SimEvent.Type type, String msg) {
        events.addLast(new SimEvent(tick, type, msg));
        if (events.size() > EVENT_BUFFER) events.removeFirst();
    }

    // =====================================================================
    // Comandos externos (API)
    // =====================================================================

    public synchronized BlockadeDto addBlockade(String name, double lat, double lon, double radiusKm, int ttl) {
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) throw new IllegalArgumentException("Coordenadas inválidas");
        if (radiusKm <= 0 || radiusKm > 5000) throw new IllegalArgumentException("Raio deve estar em (0, 5000] km");
        BlockadeZone z = addBlockadeInternal(name == null || name.isBlank() ? "Bloqueio manual" : name,
            lat, lon, radiusKm, ttl, true);
        updateRouteStatus();
        return toDto(z);
    }

    public synchronized boolean removeBlockade(String id) {
        BlockadeZone z = blockades.remove(id);
        if (z == null) return false;
        log(SimEvent.Type.BLOCKADE_CLEARED, "Bloqueio removido manualmente: " + z.name());
        updateRouteStatus();
        return true;
    }

    /** Define manualmente uma relação bilateral (ambos os sentidos) e a fixa ("pinned"). */
    public synchronized void setRelation(String a, String b, Double relation, Double tariff, Boolean embargo, boolean pin) {
        TradeGraph g = scenario.graph();
        for (String[] pair : new String[][] { {a, b}, {b, a} }) {
            TradeRelation e = g.edge(pair[0], pair[1])
                .orElseThrow(() -> new IllegalArgumentException("Relação inexistente: " + pair[0] + "→" + pair[1]));
            if (relation != null) e.setRelation(relation);
            if (tariff != null) e.setTariff(tariff);
            if (embargo != null) e.setEmbargo(embargo);
            e.setPinned(pin);
        }
        log(SimEvent.Type.INFO, "Relação " + a + "↔" + b + " ajustada manualmente");
        updateRouteStatus();
    }

    public synchronized List<String> tradePath(String from, String to) {
        return scenario.graph().cheapestTradePath(from, to);
    }

    public synchronized List<SimEvent> eventsSince(long sinceTick) {
        return events.stream().filter(e -> e.tick() > sinceTick).toList();
    }

    // =====================================================================
    // Snapshots
    // =====================================================================

    public synchronized long tick()        { return tick; }
    public synchronized SimConfig config() { return config; }
    public synchronized int shipCount()    { return ships.size(); }

    public synchronized Topology topology() {
        var nations = scenario.graph().nations().stream()
            .map(n -> new NationDto(n.code(), n.name(), n.lat(), n.lon(),
                arr(io.geochem3d.math.GeoMath.toUnitSphere(n.lat(), n.lon())))).toList();
        var facs = scenario.facilities().stream()
            .map(f -> new FacilityDto(f.id(), f.name(), f.type().name(), f.nationCode(), f.processId(),
                f.lat(), f.lon(), arr(f.position()), f.targetPurity())).toList();
        var routes = scenario.routes().stream()
            .map(r -> new RouteDto(r.id(), r.mine().id(), r.refinery().id(), round(r.lengthKm(), 1),
                r.renderArc().stream().map(SimulationEngine::arr).toArray(double[][]::new))).toList();
        var cps = scenario.chokepoints().stream()
            .map(c -> new ChokepointDto(c.name(), c.lat(), c.lon(),
                arr(io.geochem3d.math.GeoMath.toUnitSphere(c.lat(), c.lon())))).toList();
        return new Topology(nations, facs, routes, cps);
    }

    public synchronized WorldState snapshot() {
        TradeGraph g = scenario.graph();

        List<ShipDto> shipDtos = new ArrayList<>(ships.size());
        int held = 0;
        for (Ship s : ships) {
            if (s.status() == Ship.Status.HELD) held++;
            shipDtos.add(new ShipDto(s.id(), s.route().id(), round(s.progress(), 4), s.status().name(),
                s.cargoKt(), arr(s.route().pointAt(s.progress()))));
        }

        var routeDtos = scenario.routes().stream()
            .map(r -> new RouteStateDto(r.id(), r.status().name(), r.blockedBy(),
                round(g.tariff(r.mine().nationCode(), r.refinery().nationCode()), 4))).toList();

        var blockDtos = blockades.values().stream().map(SimulationEngine::toDto).toList();

        var nationDtos = g.nations().stream()
            .map(n -> new NationStateDto(n.code(), round(n.stability(), 4))).toList();

        int embargoes = 0;
        List<RelationDto> rels = new ArrayList<>();
        for (TradeRelation e : g.edges()) {
            if (e.embargo()) embargoes++;
            rels.add(new RelationDto(e.from(), e.to(), round(e.relation(), 4), round(e.tariff(), 4),
                e.embargo(), e.pinned()));
        }

        Map<String, Double> produced = new LinkedHashMap<>();
        double energy = 0, co2 = 0;
        List<FacilityStateDto> facDtos = new ArrayList<>();
        for (Facility f : scenario.facilities()) {
            facDtos.add(new FacilityStateDto(f.id(), round(f.stockpileKt(), 2), round(f.outputKt(), 2),
                round(f.energyMWh(), 1), round(f.co2Kt(), 2)));
            if (f.type() == Facility.Type.REFINERY) {
                produced.merge(ProcessCatalog.get(f.processId()).metal(), f.outputKt(), Double::sum);
                energy += f.energyMWh();
                co2 += f.co2Kt();
            }
        }
        produced.replaceAll((k, v) -> round(v, 2));

        var marketDtos = scenario.markets().stream()
            .map(m -> new MarketDto(m.metal(), round(m.price(), 2), m.basePrice(),
                round(m.nominalSupplyKt() > 0 ? m.smoothedSupplyKt() / m.nominalSupplyKt() : 0, 4),
                m.history().stream().map(v -> round(v, 2)).toList())).toList();

        var stats = new Stats(ships.size() - held, held, embargoes, blockades.size(), shipsDelivered,
            produced, round(energy, 1), round(co2, 2), round(lastStepMicros, 1));

        List<SimEvent> recent = new ArrayList<>(events);
        recent = recent.subList(Math.max(0, recent.size() - 25), recent.size());

        return new WorldState(tick, isRunning(), config.seed(), shipDtos, routeDtos, blockDtos, nationDtos,
            rels, facDtos, marketDtos, stats, List.copyOf(recent));
    }

    private static BlockadeDto toDto(BlockadeZone z) {
        return new BlockadeDto(z.id(), z.name(), z.lat(), z.lon(), z.radiusKm(), round(z.radiusUnit(), 6),
            arr(z.center()), z.ttl(), z.manual());
    }

    private static double[] arr(Vec3 v) {
        return new double[] { round(v.x(), 5), round(v.y(), 5), round(v.z(), 5) };
    }

    private static double round(double v, int digits) {
        double f = Math.pow(10, digits);
        return Math.round(v * f) / f;
    }
}
