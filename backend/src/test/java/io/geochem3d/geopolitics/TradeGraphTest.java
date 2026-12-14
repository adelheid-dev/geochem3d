package io.geochem3d.geopolitics;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TradeGraphTest {

    private TradeGraph sample() {
        TradeGraph g = new TradeGraph();
        g.addNation(new Nation("A", "A", 0, 0, 0.9));
        g.addNation(new Nation("B", "B", 0, 10, 0.9));
        g.addNation(new Nation("C", "C", 0, 20, 0.9));
        g.connect("A", "B", 0.5, 0.05);
        g.connect("B", "C", 0.5, 0.05);
        g.connect("A", "C", 0.0, 0.30);
        return g;
    }

    @Test
    void directPathWhenCheap() {
        TradeGraph g = sample();
        g.edge("A", "C").orElseThrow().setTariff(0.0);
        g.edge("C", "A").orElseThrow().setTariff(0.0);
        assertEquals(List.of("A", "C"), g.cheapestTradePath("A", "C"));
    }

    @Test
    void embargoForcesTriangulation() {
        TradeGraph g = sample();
        g.edge("C", "A").orElseThrow().setEmbargo(true);
        assertFalse(g.canTrade("A", "C"));
        assertEquals(List.of("A", "B", "C"), g.cheapestTradePath("A", "C"));
    }

    @Test
    void unreachableWhenIsolated() {
        TradeGraph g = sample();
        g.edge("C", "A").orElseThrow().setEmbargo(true);
        g.edge("C", "B").orElseThrow().setEmbargo(true);
        assertTrue(g.cheapestTradePath("A", "C").isEmpty());
    }

    @Test
    void tariffIsImporterSide() {
        TradeGraph g = sample();
        g.edge("C", "A").orElseThrow().setTariff(0.5);
        assertEquals(0.5, g.tariff("A", "C"), 1e-12);
        assertEquals(0.30, g.tariff("C", "A"), 1e-12);
    }

    @Test
    void resetRestoresBaseline() {
        TradeGraph g = sample();
        TradeRelation e = g.edge("A", "B").orElseThrow();
        e.setRelation(-0.9); e.setEmbargo(true);
        g.reset();
        assertEquals(0.5, e.relation(), 1e-12);
        assertFalse(e.embargo());
    }
}
