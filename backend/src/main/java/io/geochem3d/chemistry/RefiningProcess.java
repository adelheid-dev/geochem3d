package io.geochem3d.chemistry;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Processo de refino: redução primária (estequiometria + termodinâmica) seguida de
 * N passes de purificação (pureza graduável).
 *
 * <h3>Modelo de pureza</h3>
 * Cada passe remove uma fração η das impurezas restantes:
 * <pre>  p_n = 1 − (1 − p_0)(1 − η)^n   ⇒   n = ⌈ ln((1−p*)/(1−p_0)) / ln(1−η) ⌉</pre>
 * e cada passe perde (1 − r) do metal contido.
 *
 * @param id                   identificador estável (usado na API)
 * @param metal                fórmula do metal produzido (ex.: "Fe")
 * @param feedMineral          fórmula do mineral de alimentação (ex.: "Fe2O3")
 * @param operatingTempK       temperatura de operação do reator
 * @param electrolytic         se true, ΔG>0 é suprido por eletrólise (ex.: Hall-Héroult)
 * @param electricEfficiency   eficiência faradaica/energética da eletrólise (0..1]
 * @param primaryRecovery      fração do metal recuperada na redução primária
 * @param basePurity           pureza após a redução primária (p_0)
 * @param passEfficiency       η — fração de impurezas removidas por passe
 * @param passRecovery         r — fração do metal retida por passe
 * @param passEnergyMJPerTonne energia por passe de refino, por tonelada de metal
 * @param feedHeatCapacity     cp médio da carga (kJ/kg·K) para aquecimento sensível
 */
public record RefiningProcess(
        String id, String name, String metal, String feedMineral, Reaction reaction,
        double operatingTempK, boolean electrolytic, double electricEfficiency,
        double primaryRecovery, double basePurity, double passEfficiency, double passRecovery,
        double passEnergyMJPerTonne, double feedHeatCapacity) {

    public static final double AMBIENT_K = 298.15;
    public static final int MAX_PASSES = 12;

    /** Fator estequiométrico: t de metal por t de mineral (teórico, 100% de conversão). */
    public double stoichiometricFactor() {
        return reaction.massRatio(feedMineral, metal);
    }

    public double gibbs_kJ() { return reaction.gibbs_kJ(operatingTempK); }

    public boolean thermodynamicallySpontaneous() { return gibbs_kJ() < 0; }

    public int passesFor(double targetPurity) {
        if (targetPurity >= 1.0 || targetPurity <= 0)
            throw new IllegalArgumentException("Pureza alvo deve estar em (0,1): " + targetPurity);
        if (targetPurity <= basePurity) return 0;
        double n = Math.log((1 - targetPurity) / (1 - basePurity)) / Math.log(1 - passEfficiency);
        int passes = (int) Math.ceil(n - 1e-9);
        if (passes > MAX_PASSES)
            throw new IllegalArgumentException(String.format(
                "Pureza %.6f exige %d passes (> %d) no processo %s", targetPurity, passes, MAX_PASSES, id));
        return passes;
    }

    public double purityAfter(int passes) {
        return 1 - (1 - basePurity) * Math.pow(1 - passEfficiency, passes);
    }

    /**
     * Executa o refino de um lote.
     *
     * @param oreTonnes    massa de minério/concentrado (t)
     * @param oreGrade     fração mássica do mineral de alimentação no minério (0..1]
     * @param targetPurity pureza desejada do produto
     */
    public RefiningResult refine(double oreTonnes, double oreGrade, double targetPurity) {
        if (oreTonnes < 0) throw new IllegalArgumentException("Massa negativa");
        if (oreGrade <= 0 || oreGrade > 1) throw new IllegalArgumentException("Teor deve estar em (0,1]");

        int passes = passesFor(targetPurity);
        double purity = purityAfter(passes);

        double mineralT = oreTonnes * oreGrade;
        double theoreticalMetalT = mineralT * stoichiometricFactor();
        double containedMetalT = theoreticalMetalT * primaryRecovery * Math.pow(passRecovery, passes);
        double productT = purity > 0 ? containedMetalT / purity : 0;

        // --- Termodinâmica aplicada ---
        Reaction.Term feed = reaction.reactant(feedMineral);
        double molReaction = mineralT * 1e6 / (feed.coefficient() * feed.compound().molarMass());
        double dG = reaction.gibbs_kJ(operatingTempK);
        double heatingMJ = oreTonnes * 1000 * feedHeatCapacity * (operatingTempK - AMBIENT_K) / 1000.0;
        double reactionMJ = Math.max(0, reaction.deltaH_kJ()) * molReaction / 1000.0;
        double electricMJ = electrolytic ? Math.max(0, dG) * molReaction / 1000.0 / electricEfficiency : 0;
        double passesMJ = passes * passEnergyMJPerTonne * containedMetalT;
        double totalMJ = heatingMJ + reactionMJ + electricMJ + passesMJ;

        Map<String, Double> byproducts = new LinkedHashMap<>();
        for (Reaction.Term p : reaction.products()) {
            String f = p.compound().formula();
            if (!f.equals(metal)) byproducts.put(f, mineralT * reaction.massRatio(feedMineral, f) * primaryRecovery);
        }

        boolean feasible = electrolytic || dG < 0;
        return new RefiningResult(id, oreTonnes, oreGrade, targetPurity, passes, purity,
            theoreticalMetalT, containedMetalT, feasible ? productT : 0, dG,
            totalMJ / 3600.0, electricMJ / 3600.0, byproducts, feasible);
    }
}
