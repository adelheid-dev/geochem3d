package io.geochem3d.chemistry;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reação química balanceada com dados termodinâmicos padrão.
 *
 * @param deltaH_kJ  entalpia de reação ΔH° (kJ por mol de reação, conforme os coeficientes)
 * @param deltaS_JK  entropia de reação ΔS° (J/K por mol de reação)
 */
public record Reaction(List<Term> reactants, List<Term> products, double deltaH_kJ, double deltaS_JK) {

    public record Term(int coefficient, Compound compound) {
        public static Term of(int coef, String formula) { return new Term(coef, Compound.of(formula)); }
    }

    public Reaction {
        reactants = List.copyOf(reactants);
        products = List.copyOf(products);
        if (!isBalanced(reactants, products))
            throw new IllegalArgumentException("Reação não balanceada: " + format(reactants, products));
    }

    private static boolean isBalanced(List<Term> r, List<Term> p) {
        return count(r).equals(count(p));
    }

    private static Map<Element, Integer> count(List<Term> terms) {
        Map<Element, Integer> m = new EnumMap<>(Element.class);
        for (Term t : terms)
            t.compound().atoms().forEach((e, n) -> m.merge(e, n * t.coefficient(), Integer::sum));
        return m;
    }

    /** ΔG(T) = ΔH − TΔS, em kJ por mol de reação. */
    public double gibbs_kJ(double temperatureK) {
        return deltaH_kJ - temperatureK * deltaS_JK / 1000.0;
    }

    /** Temperatura em que ΔG = 0 (inversão de espontaneidade); NaN se ΔS = 0. */
    public double crossoverTemperatureK() {
        return deltaS_JK == 0 ? Double.NaN : deltaH_kJ * 1000.0 / deltaS_JK;
    }

    /** Constante de equilíbrio K = exp(−ΔG / RT). */
    public double equilibriumConstant(double temperatureK) {
        return Math.exp(-gibbs_kJ(temperatureK) * 1000.0 / (8.314462618 * temperatureK));
    }

    public Term reactant(String formula) { return find(reactants, formula); }
    public Term product(String formula)  { return find(products, formula); }

    private static Term find(List<Term> terms, String formula) {
        return terms.stream().filter(t -> t.compound().formula().equals(formula)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Composto ausente: " + formula));
    }

    /**
     * Fator estequiométrico mássico: toneladas de {@code to} geradas/consumidas
     * por tonelada de {@code from}.
     */
    public double massRatio(String from, String to) {
        Term a = findAny(from), b = findAny(to);
        return (b.coefficient() * b.compound().molarMass()) / (a.coefficient() * a.compound().molarMass());
    }

    private Term findAny(String formula) {
        for (Term t : reactants) if (t.compound().formula().equals(formula)) return t;
        for (Term t : products)  if (t.compound().formula().equals(formula)) return t;
        throw new IllegalArgumentException("Composto ausente: " + formula);
    }

    /** Massa de cada produto (t) por tonelada do reagente-chave. */
    public Map<String, Double> productMassesPerTonne(String keyReactant) {
        Map<String, Double> out = new LinkedHashMap<>();
        for (Term p : products) out.put(p.compound().formula(), massRatio(keyReactant, p.compound().formula()));
        return out;
    }

    @Override public String toString() { return format(reactants, products); }

    private static String format(List<Term> r, List<Term> p) {
        return join(r) + " → " + join(p);
    }

    private static String join(List<Term> ts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ts.size(); i++) {
            if (i > 0) sb.append(" + ");
            if (ts.get(i).coefficient() != 1) sb.append(ts.get(i).coefficient());
            sb.append(ts.get(i).compound().formula());
        }
        return sb.toString();
    }
}
