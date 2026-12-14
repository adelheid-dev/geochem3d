package io.geochem3d.chemistry;

/** Elementos usados nos processos de refino, com massa atômica padrão (g/mol, IUPAC). */
public enum Element {
    H(1.008), C(12.011), N(14.007), O(15.999), Na(22.990), Mg(24.305),
    Al(26.982), Si(28.085), S(32.06), Cl(35.45), Ca(40.078), Fe(55.845),
    Ni(58.693), Cu(63.546), Zn(65.38), Li(6.94);

    public final double atomicMass;

    Element(double atomicMass) { this.atomicMass = atomicMass; }

    public static Element of(String symbol) {
        for (Element e : values()) if (e.name().equals(symbol)) return e;
        throw new IllegalArgumentException("Elemento desconhecido: " + symbol);
    }
}
