package io.geochem3d.chemistry;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Composto químico definido por fórmula (ex.: "Fe2O3", "Ca(OH)2").
 * Faz o parsing da fórmula e calcula a massa molar.
 */
public final class Compound {

    private final String formula;
    private final Map<Element, Integer> atoms;
    private final double molarMass;

    private Compound(String formula, Map<Element, Integer> atoms) {
        this.formula = formula;
        this.atoms = Collections.unmodifiableMap(atoms);
        double m = 0;
        for (var e : atoms.entrySet()) m += e.getKey().atomicMass * e.getValue();
        this.molarMass = m;
    }

    public static Compound of(String formula) {
        int[] pos = {0};
        Map<Element, Integer> atoms = parseGroup(formula, pos);
        if (pos[0] != formula.length()) throw new IllegalArgumentException("Fórmula inválida: " + formula);
        return new Compound(formula, atoms);
    }

    /** Parser recursivo descendente: Grupo := (Elemento Num? | '(' Grupo ')' Num?)* */
    private static Map<Element, Integer> parseGroup(String f, int[] pos) {
        Map<Element, Integer> acc = new EnumMap<>(Element.class);
        while (pos[0] < f.length()) {
            char ch = f.charAt(pos[0]);
            if (ch == '(') {
                pos[0]++;
                Map<Element, Integer> inner = parseGroup(f, pos);
                if (pos[0] >= f.length() || f.charAt(pos[0]) != ')')
                    throw new IllegalArgumentException("Parêntese não fechado em " + f);
                pos[0]++;
                int mult = readInt(f, pos);
                inner.forEach((e, n) -> acc.merge(e, n * mult, Integer::sum));
            } else if (ch == ')') {
                return acc;
            } else if (Character.isUpperCase(ch)) {
                int start = pos[0]++;
                while (pos[0] < f.length() && Character.isLowerCase(f.charAt(pos[0]))) pos[0]++;
                Element el = Element.of(f.substring(start, pos[0]));
                acc.merge(el, readInt(f, pos), Integer::sum);
            } else {
                throw new IllegalArgumentException("Caractere inesperado '" + ch + "' em " + f);
            }
        }
        return acc;
    }

    private static int readInt(String f, int[] pos) {
        int start = pos[0];
        while (pos[0] < f.length() && Character.isDigit(f.charAt(pos[0]))) pos[0]++;
        return start == pos[0] ? 1 : Integer.parseInt(f.substring(start, pos[0]));
    }

    public String formula()               { return formula; }
    public Map<Element, Integer> atoms()  { return atoms; }
    public double molarMass()             { return molarMass; }
    public int count(Element e)           { return atoms.getOrDefault(e, 0); }

    /** Fração mássica de um elemento no composto (ex.: Fe em Fe2O3 ≈ 0,699). */
    public double massFraction(Element e) {
        return count(e) * e.atomicMass / molarMass;
    }

    @Override public String toString() { return formula; }
    @Override public boolean equals(Object o) { return o instanceof Compound c && c.formula.equals(formula); }
    @Override public int hashCode() { return formula.hashCode(); }
}
