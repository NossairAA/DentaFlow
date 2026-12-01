package fr.dentaflow.patients.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

class NormalisationTest {

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Élodie|elodie",
                "  D’Arc   Lefèvre |d'arc lefevre",
                "ÇA-VA|ca-va",
                "Zoë 2|zoe 2",
                "50%_de\\joker|50 de joker",
            })
    void retireAccentsMajusculesEtJokers(String saisie, String attendu) {
        assertThat(Normalisation.normaliser(saisie)).isEqualTo(attendu);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void renvoieUneChaineVideSansSaisie(String saisie) {
        assertThat(Normalisation.normaliser(saisie)).isEmpty();
        assertThat(Normalisation.nettoyer(saisie)).isNull();
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {"  Jean   Paul |Jean Paul", "   |"})
    void nettoieLesEspacesSuperflus(String saisie, String attendu) {
        assertThat(Normalisation.nettoyer(saisie)).isEqualTo(attendu);
    }
}
