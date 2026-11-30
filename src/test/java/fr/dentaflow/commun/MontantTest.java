package fr.dentaflow.commun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MontantTest {

    @Test
    void normaliseADeuxDecimales() {
        assertThat(Montant.de("12").valeur()).isEqualByComparingTo("12.00");
        assertThat(Montant.de("12").valeur().scale()).isEqualTo(2);
        assertThat(Montant.de("12.5")).isEqualTo(Montant.de("12.50"));
    }

    @Test
    void refusePlusDeDeuxDecimales() {
        assertThatIllegalArgumentException().isThrownBy(() -> Montant.de("12.345"));
    }

    @Test
    void refuseUneValeurAbsente() {
        assertThatNullPointerException().isThrownBy(() -> Montant.de((BigDecimal) null));
    }

    @Test
    void additionneEtSoustrait() {
        assertThat(Montant.de("10.10").plus(Montant.de("0.90"))).isEqualTo(Montant.de("11.00"));
        assertThat(Montant.de("10.00").moins(Montant.de("12.50"))).isEqualTo(Montant.de("-2.50"));
    }

    @Test
    void appliqueUnTauxAvecArrondiAuCentime() {
        assertThat(Montant.de("23.00").multiplierPar(new BigDecimal("0.70"))).isEqualTo(Montant.de("16.10"));
        assertThat(Montant.de("10.05").multiplierPar(new BigDecimal("0.5"))).isEqualTo(Montant.de("5.03"));
    }

    @Test
    void compareEtQualifieLeSigne() {
        assertThat(Montant.de("5.00").depasse(Montant.de("4.99"))).isTrue();
        assertThat(Montant.de("5.00").depasse(Montant.de("5.00"))).isFalse();
        assertThat(Montant.ZERO.estNul()).isTrue();
        assertThat(Montant.de("0.01").estNul()).isFalse();
        assertThat(Montant.de("0.01").estNegatif()).isFalse();
        assertThat(Montant.de("-0.01").estNegatif()).isTrue();
        assertThat(Montant.de("12.5")).hasToString("12.50 EUR");
    }
}
