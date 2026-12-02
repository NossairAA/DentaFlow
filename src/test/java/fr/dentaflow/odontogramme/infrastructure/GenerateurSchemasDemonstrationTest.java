package fr.dentaflow.odontogramme.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import fr.dentaflow.odontogramme.domaine.EtatDentaire;
import fr.dentaflow.odontogramme.domaine.NumeroDent;
import fr.dentaflow.odontogramme.infrastructure.GenerateurSchemasDemonstration.ConstatGenere;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Constats de démonstration reproductibles, en notation FDI et adaptés à l'âge. */
class GenerateurSchemasDemonstrationTest {

    private static final LocalDate AUJOURDHUI = LocalDate.parse("2027-03-01");

    @Test
    void estReproductible() {
        LocalDate naissance = LocalDate.parse("1975-05-20");
        assertThat(GenerateurSchemasDemonstration.generer(3, naissance, AUJOURDHUI))
                .isEqualTo(GenerateurSchemasDemonstration.generer(3, naissance, AUJOURDHUI))
                .isNotEmpty();
    }

    @Test
    void unEnfantNARecuQueDesConstatsDeDentsTemporaires() {
        IntStream.range(0, 20)
                .forEach(rang -> assertThat(
                                GenerateurSchemasDemonstration.generer(rang, LocalDate.parse("2020-01-01"), AUJOURDHUI))
                        .isNotEmpty()
                        .allSatisfy(constat -> {
                            assertThat(new NumeroDent(constat.numeroDent()).temporaire())
                                    .isTrue();
                            assertThat(constat.aValider()).isFalse();
                        }));
    }

    @Test
    void unAdulteARecuDesDentsPermanentesSansDoublonEtParfoisUnConstatAValider() {
        List<ConstatGenere> constats = IntStream.range(0, 40)
                .boxed()
                .flatMap(rang ->
                        GenerateurSchemasDemonstration.generer(rang, LocalDate.parse("1960-02-10"), AUJOURDHUI)
                                .stream())
                .toList();

        assertThat(constats)
                .allSatisfy(constat -> assertThat(new NumeroDent(constat.numeroDent()).temporaire())
                        .isFalse());
        assertThat(constats).anyMatch(ConstatGenere::aValider);
        assertThat(constats).extracting(ConstatGenere::etat).contains(EtatDentaire.IMPLANT, EtatDentaire.ABSENTE);
        IntStream.range(0, 40).forEach(rang -> {
            List<Integer> dents =
                    GenerateurSchemasDemonstration.generer(rang, LocalDate.parse("1990-01-01"), AUJOURDHUI).stream()
                            .filter(constat -> !constat.aValider())
                            .map(ConstatGenere::numeroDent)
                            .toList();
            assertThat(dents).doesNotHaveDuplicates();
        });
    }
}
