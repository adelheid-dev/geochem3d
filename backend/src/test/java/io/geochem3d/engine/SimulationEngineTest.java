package io.geochem3d.engine;

import io.geochem3d.engine.Snapshots.WorldState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SimulationEngineTest {

    @Test
    void sameSeedSameTrajectory() {
        SimulationEngine a = new SimulationEngine(SimConfig.defaults(123));
        SimulationEngine b = new SimulationEngine(SimConfig.defaults(123));
        for (int i = 0; i < 300; i++) { a.step(); b.step(); }
        WorldState sa = a.snapshot(), sb = b.snapshot();
        assertEquals(sa.ships().size(), sb.ships().size());
        assertEquals(sa.stats().shipsDelivered(), sb.stats().shipsDelivered());
        assertEquals(sa.stats().metalProducedKt(), sb.stats().metalProducedKt());
        for (int i = 0; i < sa.markets().size(); i++)
            assertEquals(sa.markets().get(i).price(), sb.markets().get(i).price(), 0.0);
        assertEquals(sa.recentEvents(), sb.recentEvents());
    }

    @Test
    void differentSeedsDiverge() {
        SimulationEngine a = new SimulationEngine(SimConfig.defaults(1));
        SimulationEngine b = new SimulationEngine(SimConfig.defaults(2));
        for (int i = 0; i < 200; i++) { a.step(); b.step(); }
        assertNotEquals(a.snapshot().markets().get(0).price(), b.snapshot().markets().get(0).price());
    }

    @Test
    void shipsAreDispatchedAndDelivered() {
        SimulationEngine e = new SimulationEngine(SimConfig.defaults(42).withBlockadeRate(0));
        for (int i = 0; i < 120; i++) e.step();
        WorldState s = e.snapshot();
        assertTrue(s.ships().size() > 0);
        assertTrue(s.stats().shipsDelivered() > 0);
        s.stats().metalProducedKt().forEach((metal, kt) -> assertTrue(kt > 0, metal));
        for (var ship : s.ships()) {
            double r = Math.sqrt(ship.pos()[0] * ship.pos()[0] + ship.pos()[1] * ship.pos()[1] + ship.pos()[2] * ship.pos()[2]);
            assertEquals(1.0, r, 1e-3, "navio fora da superfície do globo");
        }
    }

    @Test
    void manualBlockadeClosesRoutesAndHoldsShips() {
        SimulationEngine e = new SimulationEngine(SimConfig.defaults(7).withBlockadeRate(0));
        for (int i = 0; i < 40; i++) e.step();
        // Bloqueio gigante centrado na mina de Carajás: toda rota que sai dela fica bloqueada
        e.addBlockade("Teste", -6.07, -50.17, 1500, -1);
        WorldState s = e.snapshot();
        long blocked = s.routes().stream()
            .filter(r -> r.id().startsWith("CARAJAS->")).filter(r -> r.status().equals("BLOCKADE")).count();
        assertEquals(2, blocked);
        e.step();
        long held = e.snapshot().ships().stream()
            .filter(sh -> sh.route().startsWith("CARAJAS->") && sh.status().equals("HELD")).count();
        long carajasShips = e.snapshot().ships().stream().filter(sh -> sh.route().startsWith("CARAJAS->")).count();
        assertTrue(held > 0 && held <= carajasShips);
    }

    @Test
    void manualEmbargoClosesRoute() {
        SimulationEngine e = new SimulationEngine(SimConfig.defaults(9).withBlockadeRate(0));
        e.setRelation("BRA", "CHN", -1.0, 1.0, true, true);
        e.step();
        var st = e.snapshot().routes().stream().filter(r -> r.id().equals("CARAJAS->BAOSHAN")).findFirst().orElseThrow();
        assertEquals("EMBARGO", st.status());
        for (int i = 0; i < 50; i++) e.step();
        // Relação fixada (pinned) não deve ser alterada pela dinâmica estocástica
        var rel = e.snapshot().relations().stream()
            .filter(r -> r.from().equals("CHN") && r.to().equals("BRA")).findFirst().orElseThrow();
        assertTrue(rel.embargo());
        assertEquals(-1.0, rel.relation(), 1e-12);
    }

    @Test
    void resetRestartsTrajectory() {
        SimulationEngine e = new SimulationEngine(SimConfig.defaults(5));
        for (int i = 0; i < 100; i++) e.step();
        double p100 = e.snapshot().markets().get(1).price();
        e.reset(SimConfig.defaults(5));
        assertEquals(0, e.tick());
        for (int i = 0; i < 100; i++) e.step();
        assertEquals(p100, e.snapshot().markets().get(1).price(), 0.0);
    }

    @Test
    void topologyHasArcsForEveryRoute() {
        var topo = new SimulationEngine(SimConfig.defaults(1)).topology();
        assertEquals(8, topo.nations().size());
        assertFalse(topo.routes().isEmpty());
        topo.routes().forEach(r -> assertEquals(Route.ARC_SEGMENTS + 1, r.arc().length));
    }
}
