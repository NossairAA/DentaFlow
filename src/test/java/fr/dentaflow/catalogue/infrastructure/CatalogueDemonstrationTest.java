package fr.dentaflow.catalogue.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import fr.dentaflow.catalogue.domaine.ActeCatalogue;
import fr.dentaflow.catalogue.domaine.PeriodeTarif;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Le catalogue de démonstration respecte les règles du domaine et montre des tarifs à venir. */
class CatalogueDemonstrationTest {

    private static final LocalDate AUJOURDHUI = LocalDate.parse("2027-03-14");
    private static final LocalDate MOIS_SUIVANT = LocalDate.parse("2027-04-01");
    private static final Instant MAINTENANT = Instant.parse("2027-03-14T08:00:00Z");

    @Test
    void creeDesActesValidesAuxCodesUniques() {
        List<ActeCatalogue> actes = CatalogueDemonstration.ACTES.stream()
                .map(fictif -> CatalogueDemonstration.creer(fictif, AUJOURDHUI, MOIS_SUIVANT, MAINTENANT))
                .toList();

        assertThat(actes).hasSizeGreaterThanOrEqualTo(12);
        assertThat(actes)
                .extracting(ActeCatalogue::code)
                .doesNotHaveDuplicates()
                .allMatch(code -> code.startsWith("DF"));
        assertThat(actes)
                .allSatisfy(acte -> assertThat(acte.tarifValableLe(AUJOURDHUI)).isPresent());
        assertThat(actes).anyMatch(acte -> !acte.porteSurDent()).anyMatch(ActeCatalogue::invasif);
        assertThat(actes)
                .filteredOn(acte -> acte.tarifs().size() == 2)
                .isNotEmpty()
                .allSatisfy(acte -> {
                    assertThat(acte.tarifs().getLast().debutValidite()).isEqualTo(MOIS_SUIVANT);
                    assertThat(acte.tarifs().getLast().periodeAu(AUJOURDHUI)).isEqualTo(PeriodeTarif.A_VENIR);
                });
    }
}
