package io.geochem3d.chemistry;

import java.util.Map;

/**
 * Resultado de um lote de refino.
 *
 * @param energyMWh        energia total (aquecimento + reação + eletrólise + passes)
 * @param electricMWh      parcela elétrica (eletrólise)
 * @param byproductsTonnes subprodutos estequiométricos (ex.: CO2, SO2)
 * @param feasible         false se ΔG ≥ 0 e o processo não é eletrolítico
 */
public record RefiningResult(
        String processId, double oreTonnes, double oreGrade, double targetPurity,
        int passes, double purity, double theoreticalMetalTonnes, double containedMetalTonnes,
        double productTonnes, double gibbs_kJ, double energyMWh, double electricMWh,
        Map<String, Double> byproductsTonnes, boolean feasible) {

    public double co2Tonnes() { return byproductsTonnes.getOrDefault("CO2", 0.0); }

    public double energyPerTonneMWh() {
        return productTonnes > 0 ? energyMWh / productTonnes : Double.POSITIVE_INFINITY;
    }
}
