package fr.dentaflow.identite.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class LimiteurTentativesTest {

    private static final Instant T0 = Instant.parse("2026-11-30T08:00:00Z");
    private static final Duration FENETRE = Duration.ofMinutes(15);

    private final LimiteurTentatives limiteur = new LimiteurTentatives(3, FENETRE);

    @Test
    void laisserPasserTantQueLeMaximumNEstPasAtteint() {
        limiteur.enregistrerEchec("10.0.0.1", T0);
        limiteur.enregistrerEchec("10.0.0.1", T0.plusSeconds(1));

        assertThat(limiteur.attenteAvantNouvelEssai("10.0.0.1", T0.plusSeconds(2)))
                .isEmpty();
    }

    @Test
    void bloqueAuMaximumJusquALaSortieDuPlusAncienEchec() {
        limiteur.enregistrerEchec("10.0.0.1", T0);
        limiteur.enregistrerEchec("10.0.0.1", T0.plusSeconds(60));
        limiteur.enregistrerEchec("10.0.0.1", T0.plusSeconds(120));

        assertThat(limiteur.attenteAvantNouvelEssai("10.0.0.1", T0.plusSeconds(180)))
                .contains(FENETRE.minusSeconds(180));
        assertThat(limiteur.attenteAvantNouvelEssai("10.0.0.1", T0.plus(FENETRE)))
                .isEmpty();
    }

    @Test
    void lesClesSontIndependantes() {
        for (int i = 0; i < 3; i++) {
            limiteur.enregistrerEchec("10.0.0.1", T0);
        }

        assertThat(limiteur.attenteAvantNouvelEssai("10.0.0.2", T0)).isEmpty();
        assertThat(limiteur.attenteAvantNouvelEssai("inconnue", T0)).isEmpty();
    }

    @Test
    void neGardePasPlusQueLeMaximumDEchecsParCle() {
        for (int i = 0; i < 10; i++) {
            limiteur.enregistrerEchec("10.0.0.1", T0.plusSeconds(i));
        }

        // Seuls les trois derniers échecs comptent : le plus ancien gardé date de T0 + 7 s.
        assertThat(limiteur.attenteAvantNouvelEssai("10.0.0.1", T0.plusSeconds(10)))
                .contains(FENETRE.minusSeconds(3));
    }

    @Test
    void oublieLesClesDontLesEchecsSontExpires() {
        limiteur.enregistrerEchec("10.0.0.1", T0);

        assertThat(limiteur.attenteAvantNouvelEssai("10.0.0.1", T0.plus(FENETRE)))
                .isEmpty();
        assertThat(limiteur.clesSuivies()).isZero();
    }

    @Test
    void purgeLesClesExpireesQuandLaLimiteDeMemoireEstAtteinte() {
        for (int i = 0; i < LimiteurTentatives.CLES_MAXIMUM; i++) {
            limiteur.enregistrerEchec("ip-" + i, T0);
        }
        assertThat(limiteur.clesSuivies()).isEqualTo(LimiteurTentatives.CLES_MAXIMUM);

        limiteur.enregistrerEchec("nouvelle", T0.plus(FENETRE));

        assertThat(limiteur.clesSuivies()).isEqualTo(1);
    }

    @Test
    void accepteUnMaximumDeUn() {
        LimiteurTentatives strict = new LimiteurTentatives(1, FENETRE);
        strict.enregistrerEchec("10.0.0.1", T0);

        assertThat(strict.attenteAvantNouvelEssai("10.0.0.1", T0)).contains(FENETRE);
    }

    @Test
    void refuseUnReglageInvalide() {
        assertThatThrownBy(() -> new LimiteurTentatives(0, FENETRE)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LimiteurTentatives(1, Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LimiteurTentatives(1, Duration.ofSeconds(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
