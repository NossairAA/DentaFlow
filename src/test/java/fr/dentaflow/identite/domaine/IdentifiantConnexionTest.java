package fr.dentaflow.identite.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.commun.RegleMetierException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class IdentifiantConnexionTest {

    @Test
    void normaliseEnMinusculesSansEspacesAutour() {
        assertThat(IdentifiantConnexion.de("  Dentiste.Martin ").valeur()).isEqualTo("dentiste.martin");
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "a1_b-c.d", "0abc"})
    void accepteLesFormatsValides(String saisie) {
        assertThat(IdentifiantConnexion.de(saisie).valeur()).isEqualTo(saisie);
    }

    @Test
    void accepteCinquanteCaracteres() {
        String cinquante = "a".repeat(50);
        assertThat(IdentifiantConnexion.de(cinquante).valeur()).hasSize(50);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "ab", ".abc", "-abc", "élise", "nom prenom", "a@b.fr"})
    void refuseLesFormatsInvalides(String saisie) {
        assertThatThrownBy(() -> IdentifiantConnexion.de(saisie))
                .isInstanceOfSatisfying(
                        RegleMetierException.class,
                        erreur -> assertThat(erreur.code()).isEqualTo("IDENTITE_IDENTIFIANT_INVALIDE"));
    }

    @Test
    void refuseCinquanteEtUnCaracteres() {
        assertThatThrownBy(() -> IdentifiantConnexion.de("a".repeat(51))).isInstanceOf(RegleMetierException.class);
    }

    @Test
    void lireRenvoieVideSansErreurPourUneSaisieInvalide() {
        assertThat(IdentifiantConnexion.lire("x")).isEmpty();
        assertThat(IdentifiantConnexion.lire(null)).isEmpty();
        assertThat(IdentifiantConnexion.lire(" Admin.Demo ")).contains(new IdentifiantConnexion("admin.demo"));
    }
}
