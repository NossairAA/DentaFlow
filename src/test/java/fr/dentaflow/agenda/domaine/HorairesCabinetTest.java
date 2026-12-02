package fr.dentaflow.agenda.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.agenda.domaine.HorairesCabinet.Plage;
import fr.dentaflow.commun.RegleMetierException;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HorairesCabinetTest {

    private static final HorairesCabinet HORAIRES = HorairesCabinet.parDefaut();

    private static void ouvert(LocalDateTime debut, int duree) {
        assertThatCode(() -> HORAIRES.verifier(Creneau.de(debut, duree))).doesNotThrowAnyException();
    }

    private static void ferme(HorairesCabinet horaires, LocalDateTime debut, int duree) {
        assertThatThrownBy(() -> horaires.verifier(Creneau.de(debut, duree)))
                .isInstanceOf(RegleMetierException.class)
                .extracting(erreur -> ((RegleMetierException) erreur).code())
                .isEqualTo("AGENDA_HORS_HORAIRES");
    }

    @Test
    void ouvreDuLundiAuVendrediEtLeSamediMatin() {
        assertThat(HORAIRES.plages(DayOfWeek.MONDAY))
                .containsExactly(new Plage(LocalTime.of(8, 30), LocalTime.of(19, 0)));
        assertThat(HORAIRES.plages(DayOfWeek.FRIDAY)).hasSize(1);
        assertThat(HORAIRES.plages(DayOfWeek.SATURDAY))
                .containsExactly(new Plage(LocalTime.of(9, 0), LocalTime.of(13, 0)));
        assertThat(HORAIRES.plages(DayOfWeek.SUNDAY)).isEmpty();
    }

    @Test
    void accepteUnRendezVousQuiTientDansUnePlage() {
        ouvert(LocalDateTime.of(2027, 3, 1, 8, 30), 30);
        ouvert(LocalDateTime.of(2027, 3, 1, 18, 30), 30);
        ouvert(LocalDateTime.of(2027, 3, 6, 12, 0), 60);
        // Heure d'été : les plages restent en heure locale.
        ouvert(LocalDateTime.of(2027, 7, 5, 8, 30), 15);
    }

    @Test
    void refuseUnRendezVousQuiDebordeOuUnJourFerme() {
        ferme(HORAIRES, LocalDateTime.of(2027, 3, 1, 8, 15), 30);
        ferme(HORAIRES, LocalDateTime.of(2027, 3, 1, 18, 45), 30);
        ferme(HORAIRES, LocalDateTime.of(2027, 3, 6, 12, 30), 45);
        ferme(HORAIRES, LocalDateTime.of(2027, 3, 7, 10, 0), 30);
    }

    @Test
    void refuseUnRendezVousAChevalSurDeuxJoursOuSurUnePause() {
        HorairesCabinet avecPause = new HorairesCabinet(Map.of(
                DayOfWeek.MONDAY,
                List.of(Plage.lire("08:00-12:00"), Plage.lire(" 14:00 - 18:00 ")),
                DayOfWeek.TUESDAY,
                List.of(Plage.lire("00:00-23:59"))));
        assertThatCode(() -> avecPause.verifier(Creneau.de(LocalDateTime.of(2027, 3, 1, 14, 0), 60)))
                .doesNotThrowAnyException();
        ferme(avecPause, LocalDateTime.of(2027, 3, 1, 11, 30), 60);
        ferme(avecPause, LocalDateTime.of(2027, 3, 2, 23, 45), 30);
    }

    @Test
    void litEtValideUnePlage() {
        assertThat(Plage.lire("09:15-12:45")).isEqualTo(new Plage(LocalTime.of(9, 15), LocalTime.of(12, 45)));
        assertThatThrownBy(() -> Plage.lire("09:00")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Plage.lire("09:00-10:00-11:00")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Plage.lire("12:00-09:00")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Plage.lire("12:00-12:00")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void copieLesPlagesRecues() {
        Map<DayOfWeek, List<Plage>> plages = new EnumMap<>(DayOfWeek.class);
        plages.put(DayOfWeek.MONDAY, new ArrayList<>(List.of(Plage.lire("08:00-12:00"))));
        HorairesCabinet horaires = new HorairesCabinet(plages);
        plages.get(DayOfWeek.MONDAY).clear();
        plages.put(DayOfWeek.SUNDAY, List.of(Plage.lire("08:00-12:00")));
        assertThat(horaires.plages(DayOfWeek.MONDAY)).hasSize(1);
        assertThat(horaires.plages(DayOfWeek.SUNDAY)).isEmpty();
    }

    @Test
    void exposeSesPlagesSansPermettreDeLesModifier() {
        Map<DayOfWeek, List<Plage>> parJour = HORAIRES.parJour();
        assertThat(parJour)
                .containsOnlyKeys(
                        DayOfWeek.MONDAY,
                        DayOfWeek.TUESDAY,
                        DayOfWeek.WEDNESDAY,
                        DayOfWeek.THURSDAY,
                        DayOfWeek.FRIDAY,
                        DayOfWeek.SATURDAY);
        assertThatThrownBy(() -> parJour.put(DayOfWeek.SUNDAY, List.of()))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
