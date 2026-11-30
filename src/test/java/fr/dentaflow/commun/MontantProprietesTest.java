package fr.dentaflow.commun;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Propriétés de {@link Montant} vérifiées sur des milliers de valeurs générées par jqwik.
 *
 * <p>Ces lois garantissent que les calculs de reste à charge ne perdent ni ne créent de centime.
 */
@Label("Montant : propriétés arithmétiques")
class MontantProprietesTest {

    @Property
    @Label("l'addition est commutative")
    void additionCommutative(@ForAll("montants") Montant a, @ForAll("montants") Montant b) {
        assertThat(a.plus(b)).isEqualTo(b.plus(a));
    }

    @Property
    @Label("l'addition est associative")
    void additionAssociative(
            @ForAll("montants") Montant a, @ForAll("montants") Montant b, @ForAll("montants") Montant c) {
        assertThat(a.plus(b).plus(c)).isEqualTo(a.plus(b.plus(c)));
    }

    @Property
    @Label("soustraire puis rajouter rend le montant d'origine")
    void soustractionInverseDeLAddition(@ForAll("montants") Montant a, @ForAll("montants") Montant b) {
        assertThat(a.moins(b).plus(b)).isEqualTo(a);
    }

    @Property
    @Label("zéro est neutre")
    void zeroNeutre(@ForAll("montants") Montant a) {
        assertThat(a.plus(Montant.ZERO)).isEqualTo(a);
        assertThat(a.moins(a).estNul()).isTrue();
    }

    @Property
    @Label("un taux entre 0 et 1 donne une part comprise entre zéro et le montant")
    void partBornee(@ForAll("positifs") Montant montant, @ForAll("taux") BigDecimal taux) {
        Montant part = montant.multiplierPar(taux);

        assertThat(part.estNegatif()).isFalse();
        assertThat(part.depasse(montant)).isFalse();
    }

    @Property
    @Label("l'arrondi d'un taux ne s'écarte jamais de plus d'un demi-centime")
    void arrondiAuDemiCentime(@ForAll("positifs") Montant montant, @ForAll("taux") BigDecimal taux) {
        BigDecimal exact = montant.valeur().multiply(taux);
        BigDecimal ecart = montant.multiplierPar(taux).valeur().subtract(exact).abs();

        assertThat(ecart).isLessThanOrEqualTo(new BigDecimal("0.005"));
    }

    @Property
    @Label("le résultat garde toujours deux décimales")
    void toujoursDeuxDecimales(@ForAll("montants") Montant a, @ForAll("taux") BigDecimal taux) {
        assertThat(a.multiplierPar(taux).valeur().scale()).isEqualTo(2);
        assertThat(a.plus(a).valeur().scale()).isEqualTo(2);
    }

    @Provide
    Arbitrary<Montant> montants() {
        return Arbitraries.bigDecimals()
                .between(new BigDecimal("-100000.00"), new BigDecimal("100000.00"))
                .ofScale(2)
                .map(Montant::de);
    }

    @Provide
    Arbitrary<Montant> positifs() {
        return Arbitraries.bigDecimals()
                .between(BigDecimal.ZERO, new BigDecimal("100000.00"))
                .ofScale(2)
                .map(Montant::de);
    }

    @Provide
    Arbitrary<BigDecimal> taux() {
        return Arbitraries.bigDecimals()
                .between(BigDecimal.ZERO, BigDecimal.ONE)
                .ofScale(4);
    }
}
