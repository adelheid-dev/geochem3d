package io.geochem3d.engine;

import io.geochem3d.engine.Snapshots.WorldState;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Fase 5 — testes de stress. Excluídos do build padrão; rode com {@code mvn test -Pstress}.
 */
@Tag("stress")
class StressTest {

    /** 10 anos simulados com taxa de bloqueios alta: invariantes devem se manter. */
    @Test
    void tenYearsHighTurbulence() {
        SimConfig cfg = SimConfig.defaults(2026).withBlockadeRate(0.25);
        SimulationEngine e = new SimulationEngine(cfg);
        long t0 = System.nanoTime();
        int maxShips = 0;
        for (int i = 0; i < 3650; i++) {
            e.step();
            maxShips = Math.max(maxShips, e.shipCount());
            if (i % 365 == 0) assertInvariants(e.snapshot());
        }
        double secs = (System.nanoTime() - t0) / 1e9;
        WorldState s = e.snapshot();
        assertInvariants(s);
        System.out.printf("[stress] 3650 ticks em %.2fs (%.0f ticks/s), pico de navios=%d, entregas=%d%n",
            secs, 3650 / secs, maxShips, s.stats().shipsDelivered());
        assertTrue(secs < 30, "simulação lenta demais: " + secs + "s");
        assertTrue(maxShips < 5000, "frota cresceu sem limite: " + maxShips);
    }

    /** Muitas seeds: nenhuma deve lançar exceção ou gerar NaN. */
    @Test
    void manySeedsNoNaN() {
        for (long seed = 0; seed < 50; seed++) {
            SimulationEngine e = new SimulationEngine(SimConfig.defaults(seed).withBlockadeRate(0.1));
            for (int i = 0; i < 400; i++) e.step();
            assertInvariants(e.snapshot());
        }
    }

    /** Leitores concorrentes (como a API) enquanto o loop roda. */
    @Test
    void concurrentSnapshotsWhileRunning() throws Exception {
        SimulationEngine e = new SimulationEngine(SimConfig.defaults(77).withTickMillis(10));
        AtomicInteger published = new AtomicInteger();
        e.addListener(s -> published.incrementAndGet());
        e.start();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<Integer>> fs = new ArrayList<>();
        for (int t = 0; t < 8; t++) {
            final int id = t;
            fs.add(pool.submit(() -> {
                int n = 0;
                for (int i = 0; i < 300; i++) {
                    WorldState s = e.snapshot();
                    assertInvariants(s);
                    if (i % 50 == 0) {
                        var b = e.addBlockade("stress-" + id + "-" + i, -10 + id * 5, 60 + i % 40, 400, 5);
                        e.removeBlockade(b.id());
                    }
                    n++;
                }
                return n;
            }));
        }
        for (Future<Integer> f : fs) assertEquals(300, f.get(60, TimeUnit.SECONDS));
        e.shutdown();
        pool.shutdown();
        assertTrue(published.get() > 0, "o loop deveria ter publicado estados");
    }

    private static void assertInvariants(WorldState s) {
        for (var m : s.markets()) {
            assertTrue(Double.isFinite(m.price()) && m.price() > 0, "preço inválido " + m);
            assertTrue(m.price() < m.basePrice() * 20 && m.price() > m.basePrice() / 20, "preço explodiu " + m);
        }
        for (var sh : s.ships()) {
            assertTrue(sh.progress() >= 0 && sh.progress() <= 1);
            for (double c : sh.pos()) assertTrue(Double.isFinite(c));
        }
        for (var r : s.relations()) {
            assertTrue(r.relation() >= -1 && r.relation() <= 1);
            assertTrue(r.tariff() >= 0 && r.tariff() <= 1);
        }
        for (var n : s.nations()) assertTrue(n.stability() >= 0 && n.stability() <= 1);
        for (var f : s.facilities()) assertTrue(f.stockpileKt() >= 0 && Double.isFinite(f.outputKt()));
        assertTrue(Double.isFinite(s.stats().totalEnergyMWh()));
    }
}
