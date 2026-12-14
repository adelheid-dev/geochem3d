package io.geochem3d.engine;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Mercado de um metal. O log-preço segue um processo de Ornstein-Uhlenbeck com
 * termo de escassez:
 * <pre>  ln P' = ln P + κ(ln P₀ − ln P) + β·escassez + σ·ε,   ε ~ N(0,1)</pre>
 * onde escassez = 1 − (oferta suavizada / oferta nominal).
 */
public final class Market {

    public static final int HISTORY = 240;
    private static final double KAPPA = 0.05, BETA = 0.04, EMA = 0.08;

    private final String metal;
    private final double basePrice;
    private double nominalSupplyKt;
    private double price, smoothedSupply, lastSupply;
    private boolean primed; // só considera escassez após a primeira entrega (aquecimento)
    private final Deque<Double> history = new ArrayDeque<>();

    public Market(String metal, double basePriceUsdPerTonne) {
        this.metal = metal;
        this.basePrice = basePriceUsdPerTonne;
        reset();
    }

    void setNominalSupply(double kt) { nominalSupplyKt = kt; smoothedSupply = kt; }

    /** Avança um tick; retorna a variação relativa do preço. */
    double tick(double supplyKt, double sigma, RandomGenerator rng) {
        lastSupply = supplyKt;
        if (supplyKt > 0) primed = true;
        if (primed) smoothedSupply = (1 - EMA) * smoothedSupply + EMA * supplyKt;
        double scarcity = primed && nominalSupplyKt > 0 ? 1 - smoothedSupply / nominalSupplyKt : 0;
        scarcity = Math.max(-1, Math.min(1, scarcity));
        double lnP = Math.log(price);
        double lnP2 = lnP + KAPPA * (Math.log(basePrice) - lnP) + BETA * scarcity + sigma * rng.nextGaussian();
        double old = price;
        price = Math.exp(lnP2);
        history.addLast(price);
        if (history.size() > HISTORY) history.removeFirst();
        return price / old - 1;
    }

    void reset() {
        price = basePrice;
        smoothedSupply = nominalSupplyKt;
        lastSupply = 0;
        primed = false;
        history.clear();
        history.add(price);
    }

    public String metal()            { return metal; }
    public double price()            { return price; }
    public double basePrice()        { return basePrice; }
    public double smoothedSupplyKt() { return smoothedSupply; }
    public double nominalSupplyKt()  { return nominalSupplyKt; }
    public double lastSupplyKt()     { return lastSupply; }
    public List<Double> history()    { return List.copyOf(history); }
}
