package fr.dentaflow.agenda.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.commun.RegleMetierException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CreneauTest {

    private static final LocalDateTime MARDI_10H = LocalDateTime.of(2027, 3, 2, 10, 0);

    private static void refuse(Runnable action, String code) {
        assertThatThrownBy(action::run)
                .isInstanceOf(RegleMetierException.class)
                .extracting(erreur -> ((RegleMetierException) erreur).code())
                .isEqualTo(code);
    }

    @Test
    void convertitLHeureDuCabinetEnInstant() {
        Creneau hiver = Creneau.de(MARDI_10H, 30);
        assertThat(hiver.debut()).isEqualTo(Instant.parse("2027-03-02T09:00:00Z"));
        assertThat(hiver.fin()).isEqualTo(Instant.parse("2027-03-02T09:30:00Z"));
        assertThat(hiver.dureeMinutes()).isEqualTo(30);
        assertThat(hiver.jour()).isEqualTo(LocalDate.of(2027, 3, 2));

        Creneau ete = Creneau.de(LocalDateTime.of(2027, 7, 6, 10, 0), 15);
        assertThat(ete.debut()).isEqualTo(Instant.parse("2027-07-06T08:00:00Z"));
    }

    @ParameterizedTest
    @ValueSource(ints = {15, 30, 45, 240})
    void accepteLesDureesParPasDeQuinzeMinutes(int duree) {
        assertThat(Creneau.de(MARDI_10H, duree).dureeMinutes()).isEqualTo(duree);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 14, 20, 255, -15, 241})
    void refuseUneDureeInvalide(int duree) {
        refuse(() -> Creneau.de(MARDI_10H, duree), "AGENDA_DUREE_INVALIDE");
    }

    @Test
    void refuseUnDebutHorsDuQuartDHeure() {
        refuse(() -> Creneau.de(MARDI_10H.withMinute(10), 30), "AGENDA_DEBUT_INVALIDE");
        refuse(() -> Creneau.de(MARDI_10H.withSecond(1), 30), "AGENDA_DEBUT_INVALIDE");
        refuse(() -> Creneau.de(MARDI_10H.withNano(1), 30), "AGENDA_DEBUT_INVALIDE");
        refuse(() -> Creneau.de(null, 30), "AGENDA_DEBUT_INVALIDE");
        assertThat(Creneau.de(MARDI_10H.withMinute(45), 15).dureeMinutes()).isEqualTo(15);
    }

    @Test
    void exigeUneFinApresLeDebut() {
        Instant instant = Instant.parse("2027-03-02T09:00:00Z");
        assertThatThrownBy(() -> new Creneau(instant, instant)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Creneau(null, instant)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Creneau(instant, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void neSeReserveNiDansLePasseNiAuDelaDeDouzeMois() {
        Creneau creneau = Creneau.de(MARDI_10H, 30);
        Instant debut = creneau.debut();

        assertThatCode(() -> creneau.verifierOuvertALaReservation(debut)).doesNotThrowAnyException();
        refuse(() -> creneau.verifierOuvertALaReservation(debut.plusSeconds(1)), "AGENDA_DATE_INVALIDE");

        Instant douzeMoisAvant = Instant.parse("2026-03-02T09:00:00Z");
        assertThatCode(() -> creneau.verifierOuvertALaReservation(douzeMoisAvant))
                .doesNotThrowAnyException();
        refuse(() -> creneau.verifierOuvertALaReservation(douzeMoisAvant.minusSeconds(1)), "AGENDA_DATE_INVALIDE");
    }
}
