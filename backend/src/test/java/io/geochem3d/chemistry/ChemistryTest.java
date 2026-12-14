package io.geochem3d.chemistry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChemistryTest {

    @Test
    void molarMasses() {
        assertEquals(159.687, Compound.of("Fe2O3").molarMass(), 0.01);
        assertEquals(101.961, Compound.of("Al2O3").molarMass(), 0.01);
        assertEquals(74.092, Compound.of("Ca(OH)2").molarMass(), 0.01);
        assertEquals(159.15, Compound.of("Cu2S").molarMass(), 0.01);
        assertEquals(0.6994, Compound.of("Fe2O3").massFraction(Element.Fe), 1e-3);
    }

    @Test
    void parserRejectsGarbage() {
        assertThrows(IllegalArgumentException.class, () -> Compound.of("Xx2"));
        assertThrows(IllegalArgumentException.class, () -> Compound.of("Ca(OH2"));
        assertThrows(IllegalArgumentException.class, () -> Compound.of("fe2o3"));
    }

    @Test
    void unbalancedReactionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Reaction(
            List.of(Reaction.Term.of(1, "Fe2O3"), Reaction.Term.of(1, "CO")),
            List.of(Reaction.Term.of(2, "Fe"), Reaction.Term.of(1, "CO2")), 0, 0));
    }

    @Test
    void stoichiometricFactors() {
        // 2·55.845 / 159.687 = 0.6994 t Fe por t Fe2O3
        assertEquals(0.6994, ProcessCatalog.get("FE_BLAST").stoichiometricFactor(), 1e-3);
        // 4·26.982 / (2·101.961) = 0.5293 t Al por t Al2O3
        assertEquals(0.5293, ProcessCatalog.get("AL_HALL").stoichiometricFactor(), 1e-3);
        // 2·63.546 / 159.15 = 0.7986
        assertEquals(0.7986, ProcessCatalog.get("CU_SMELT").stoichiometricFactor(), 1e-3);
        // CO2 do alto-forno: 3·44.009 / 159.687 = 0.8268 t por t Fe2O3
        assertEquals(0.8268, ProcessCatalog.get("FE_BLAST").reaction().massRatio("Fe2O3", "CO2"), 1e-3);
    }

    @Test
    void massIsConservedAcrossReaction() {
        for (RefiningProcess p : ProcessCatalog.all()) {
            Reaction r = p.reaction();
            double in = r.reactants().stream().mapToDouble(t -> t.coefficient() * t.compound().molarMass()).sum();
            double out = r.products().stream().mapToDouble(t -> t.coefficient() * t.compound().molarMass()).sum();
            assertEquals(in, out, 1e-6, p.id());
        }
    }

    @Test
    void thermodynamics() {
        RefiningProcess fe = ProcessCatalog.get("FE_BLAST");
        RefiningProcess al = ProcessCatalog.get("AL_HALL");
        RefiningProcess zn = ProcessCatalog.get("ZN_CARBO");
        assertTrue(fe.thermodynamicallySpontaneous());
        assertFalse(al.thermodynamicallySpontaneous(), "Hall-Héroult precisa de eletrólise");
        // ZnO + C: ΔG muda de sinal ~1264 K
        assertEquals(1263.8, zn.reaction().crossoverTemperatureK(), 1.0);
        assertTrue(zn.reaction().gibbs_kJ(1000) > 0);
        assertTrue(zn.reaction().gibbs_kJ(1400) < 0);
        assertTrue(zn.reaction().equilibriumConstant(1400) > 1);
    }

    @Test
    void graduatedPurity() {
        RefiningProcess cu = ProcessCatalog.get("CU_SMELT");
        assertEquals(0, cu.passesFor(0.98));
        assertEquals(3, cu.passesFor(0.9999));
        assertTrue(cu.purityAfter(3) >= 0.9999);
        assertTrue(cu.purityAfter(2) < 0.9999);
        assertThrows(IllegalArgumentException.class, () -> cu.passesFor(1.0));

        RefiningResult low = cu.refine(1000, 0.4, 0.99);
        RefiningResult high = cu.refine(1000, 0.4, 0.9999);
        assertTrue(high.purity() > low.purity());
        assertTrue(high.containedMetalTonnes() < low.containedMetalTonnes(), "mais passes ⇒ mais perdas");
        assertTrue(high.energyMWh() > low.energyMWh(), "mais passes ⇒ mais energia");
    }

    @Test
    void refineBatchBlastFurnace() {
        RefiningResult r = ProcessCatalog.get("FE_BLAST").refine(1000, 0.94, 0.97);
        assertTrue(r.feasible());
        assertEquals(1000 * 0.94 * 0.6994, r.theoreticalMetalTonnes(), 1.0);
        assertTrue(r.productTonnes() > 600 && r.productTonnes() < 660, String.valueOf(r.productTonnes()));
        assertEquals(1000 * 0.94 * 0.8268 * 0.96, r.co2Tonnes(), 1.0);
        assertEquals(1, r.passes());
    }

    @Test
    void electrolyticEnergyDominatesAluminium() {
        RefiningResult r = ProcessCatalog.get("AL_HALL").refine(1000, 1.0, 0.999);
        assertTrue(r.electricMWh() > 0);
        // ordem de grandeza: ~13–18 MWh/t Al (indústria ~13–15 MWh/t)
        assertTrue(r.energyPerTonneMWh() > 8 && r.energyPerTonneMWh() < 25, String.valueOf(r.energyPerTonneMWh()));
    }
}
