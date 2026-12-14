package io.geochem3d.chemistry;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Catálogo de processos de refino com dados termodinâmicos padrão (298 K, aproximados
 * a partir de ΔH°f e S° tabelados). Valores simplificados para fins de simulação.
 */
public final class ProcessCatalog {

    private static final Map<String, RefiningProcess> PROCESSES = new LinkedHashMap<>();

    static {
        // Alto-forno: Fe2O3 + 3CO → 2Fe + 3CO2   (ΔH ≈ −24,8 kJ; ΔS ≈ +15,2 J/K)
        register(new RefiningProcess("FE_BLAST", "Alto-forno (redução de hematita)", "Fe", "Fe2O3",
            new Reaction(java.util.List.of(Reaction.Term.of(1, "Fe2O3"), Reaction.Term.of(3, "CO")),
                         java.util.List.of(Reaction.Term.of(2, "Fe"), Reaction.Term.of(3, "CO2")), -24.8, 15.2),
            1800, false, 1.0, 0.96, 0.94, 0.80, 0.995, 450, 0.85));

        // Fundição de calcocita: Cu2S + O2 → 2Cu + SO2   (ΔH ≈ −217,3 kJ; ΔS ≈ −11,5 J/K)
        register(new RefiningProcess("CU_SMELT", "Fundição flash + eletrorrefino de cobre", "Cu", "Cu2S",
            new Reaction(java.util.List.of(Reaction.Term.of(1, "Cu2S"), Reaction.Term.of(1, "O2")),
                         java.util.List.of(Reaction.Term.of(2, "Cu"), Reaction.Term.of(1, "SO2")), -217.3, -11.5),
            1500, false, 1.0, 0.97, 0.985, 0.90, 0.998, 1100, 0.75));

        // Hall-Héroult: 2Al2O3 + 3C → 4Al + 3CO2   (ΔH ≈ +2171 kJ; ΔS ≈ +635,7 J/K) — ΔG>0, eletrolítico
        register(new RefiningProcess("AL_HALL", "Hall-Héroult (eletrólise de alumina)", "Al", "Al2O3",
            new Reaction(java.util.List.of(Reaction.Term.of(2, "Al2O3"), Reaction.Term.of(3, "C")),
                         java.util.List.of(Reaction.Term.of(4, "Al"), Reaction.Term.of(3, "CO2")), 2170.9, 635.7),
            1233, true, 0.45, 0.93, 0.997, 0.70, 0.99, 2500, 0.90));

        // Carbotermia de zinco: ZnO + C → Zn + CO   (ΔH ≈ +240 kJ; ΔS ≈ +189,9 J/K; T* ≈ 1264 K)
        register(new RefiningProcess("ZN_CARBO", "Redução carbotérmica de zinco", "Zn", "ZnO",
            new Reaction(java.util.List.of(Reaction.Term.of(1, "ZnO"), Reaction.Term.of(1, "C")),
                         java.util.List.of(Reaction.Term.of(1, "Zn"), Reaction.Term.of(1, "CO")), 240.0, 189.9),
            1373, false, 1.0, 0.92, 0.98, 0.85, 0.99, 800, 0.70));
    }

    private ProcessCatalog() {}

    private static void register(RefiningProcess p) { PROCESSES.put(p.id(), p); }

    public static RefiningProcess get(String id) {
        RefiningProcess p = PROCESSES.get(id);
        if (p == null) throw new IllegalArgumentException("Processo desconhecido: " + id);
        return p;
    }

    public static Collection<RefiningProcess> all() { return PROCESSES.values(); }
}
