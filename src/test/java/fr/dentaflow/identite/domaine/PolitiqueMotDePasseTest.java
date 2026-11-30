package fr.dentaflow.identite.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.commun.RegleMetierException;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class PolitiqueMotDePasseTest {

    private static final IdentifiantConnexion IDENTIFIANT = new IdentifiantConnexion("claire.martin");
    private final PolitiqueMotDePasse politique =
            new PolitiqueMotDePasse(Set.of("azerty", " MotDePasse ", "123456789012", "", "   "));

    private static void refuse(Runnable verification, String code) {
        assertThatThrownBy(verification::run)
                .isInstanceOfSatisfying(
                        RegleMetierException.class,
                        erreur -> assertThat(erreur.code()).isEqualTo(code));
    }

    @Test
    void accepteUnePhraseDePasse() {
        assertThatCode(() -> politique.verifier("cheval agrafe pile correcte", IDENTIFIANT))
                .doesNotThrowAnyException();
    }

    @Test
    void accepteExactementDouzeCaracteres() {
        assertThatCode(() -> politique.verifier("Tr3s-Fict1f!", IDENTIFIANT)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "Tr3s-Fict1f"})
    void refuseMoinsDeDouzeCaracteres(String motDePasse) {
        refuse(() -> politique.verifier(motDePasse, IDENTIFIANT), "IDENTITE_MOT_DE_PASSE_TROP_COURT");
    }

    @Test
    void compteLesCaracteresUnicodeEtNonLesUnitesUtf16() {
        // Six émojis valent douze unités UTF-16 mais six caractères.
        refuse(() -> politique.verifier("🦷🦷🦷🦷🦷🦷", IDENTIFIANT), "IDENTITE_MOT_DE_PASSE_TROP_COURT");
    }

    @Test
    void accepteCentVingtHuitCaracteresEtRefuseAuDela() {
        String base = "abcdefghij-klmnopqrst-";
        String centVingtHuit = (base.repeat(6) + "uvwxyz").substring(0, 128);
        assertThatCode(() -> politique.verifier(centVingtHuit, IDENTIFIANT)).doesNotThrowAnyException();
        refuse(() -> politique.verifier(centVingtHuit + "z", IDENTIFIANT), "IDENTITE_MOT_DE_PASSE_TROP_LONG");
    }

    @ParameterizedTest
    @ValueSource(strings = {"123456789012", "Azerty123456!", "MOTDEPASSE-2026", "mot.de.passe.99"})
    void refuseLesMotsDePasseCourantsEtLeursVariantes(String motDePasse) {
        refuse(() -> politique.verifier(motDePasse, IDENTIFIANT), "IDENTITE_MOT_DE_PASSE_COURANT");
    }

    @ParameterizedTest
    @ValueSource(strings = {"aaaaaaaaaaaa", "abababababab", "abcdabcdabcd"})
    void refuseLesMotsDePasseRepetitifs(String motDePasse) {
        refuse(() -> politique.verifier(motDePasse, IDENTIFIANT), "IDENTITE_MOT_DE_PASSE_COURANT");
    }

    @Test
    void accepteUnMotDePasseSansLettreMalgreLesLignesVidesDeLaListe() {
        assertThatCode(() -> politique.verifier("2026/11-30 #47!", IDENTIFIANT)).doesNotThrowAnyException();
    }

    @Test
    void accepteCinqCaracteresDifferents() {
        assertThatCode(() -> politique.verifier("abcdeabcdeab", IDENTIFIANT)).doesNotThrowAnyException();
    }

    @Test
    void refuseUnMotDePasseQuiContientLIdentifiant() {
        refuse(
                () -> politique.verifier("Mon-Claire.Martin-2026", IDENTIFIANT),
                "IDENTITE_MOT_DE_PASSE_CONTIENT_IDENTIFIANT");
    }
}
