package io.geochem3d.geopolitics;

/**
 * Aresta dirigida do grafo comercial: como {@code from} trata importações vindas de {@code to}.
 *
 * <ul>
 *   <li>{@code relation} ∈ [−1, 1]: hostilidade (−1) a aliança (+1)</li>
 *   <li>{@code tariff} ∈ [0, 1]: tarifa ad valorem aplicada</li>
 *   <li>{@code embargo}: bloqueio total de comércio</li>
 *   <li>{@code pinned}: definido manualmente via API; a simulação não altera</li>
 * </ul>
 */
public final class TradeRelation {

    private final String from, to;
    private final double baseRelation, baseTariff;
    private double relation, tariff;
    private boolean embargo, pinned;

    public TradeRelation(String from, String to, double relation, double tariff) {
        this.from = from;
        this.to = to;
        this.baseRelation = relation;
        this.baseTariff = tariff;
        this.relation = relation;
        this.tariff = tariff;
    }

    public String from()            { return from; }
    public String to()              { return to; }
    public double relation()        { return relation; }
    public double tariff()          { return tariff; }
    public boolean embargo()        { return embargo; }
    public boolean pinned()         { return pinned; }
    public double baseRelation()    { return baseRelation; }
    public double baseTariff()      { return baseTariff; }

    public void setRelation(double r) { relation = Math.max(-1, Math.min(1, r)); }
    public void setTariff(double t)   { tariff = Math.max(0, Math.min(1, t)); }
    public void setEmbargo(boolean e) { embargo = e; }
    public void setPinned(boolean p)  { pinned = p; }

    public void reset() {
        relation = baseRelation;
        tariff = baseTariff;
        embargo = false;
        pinned = false;
    }

    /** Custo de atravessar esta aresta (∞ se embargada). */
    public double cost() {
        return embargo ? Double.POSITIVE_INFINITY : 1.0 + tariff + 0.5 * Math.max(0, -relation);
    }
}
