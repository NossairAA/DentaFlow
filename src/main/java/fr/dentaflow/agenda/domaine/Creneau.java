package fr.dentaflow.agenda.domaine;

import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.Temps;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.Objects;

/**
 * Intervalle semi-ouvert {@code [debut, fin)} d'un rendez-vous. Deux créneaux qui se touchent ne se
 * chevauchent pas.
 *
 * <p>Le début est aligné sur un quart d'heure. La durée va de 15 minutes à 4 heures, par pas de 15
 * minutes.
 *
 * @param debut instant de début
 * @param fin instant de fin, exclu
 */
public record Creneau(Instant debut, Instant fin) {

    public static final int PAS_MINUTES = 15;
    public static final int DUREE_MAXIMALE_MINUTES = 240;
    public static final int HORIZON_MOIS = 12;

    public Creneau {
        Objects.requireNonNull(debut, "Le début est obligatoire");
        Objects.requireNonNull(fin, "La fin est obligatoire");
        if (!fin.isAfter(debut)) {
            throw new IllegalArgumentException("La fin doit suivre le début");
        }
    }

    /**
     * Créneau saisi en heure du cabinet.
     *
     * @param debutLocal début en heure de Paris
     * @param dureeMinutes durée en minutes
     * @throws RegleMetierException si le début n'est pas aligné ou si la durée est invalide
     */
    public static Creneau de(LocalDateTime debutLocal, int dureeMinutes) {
        if (debutLocal == null
                || debutLocal.getMinute() % PAS_MINUTES != 0
                || debutLocal.getSecond() != 0
                || debutLocal.getNano() != 0) {
            throw new RegleMetierException(
                    "AGENDA_DEBUT_INVALIDE", "Le début est obligatoire et tombe sur un quart d'heure.");
        }
        if (dureeMinutes < PAS_MINUTES || dureeMinutes > DUREE_MAXIMALE_MINUTES || dureeMinutes % PAS_MINUTES != 0) {
            throw new RegleMetierException(
                    "AGENDA_DUREE_INVALIDE", "La durée va de 15 minutes à 4 heures, par pas de 15 minutes.");
        }
        Instant debut = debutLocal.atZone(Temps.FUSEAU_METIER).toInstant();
        return new Creneau(debut, debut.plus(Duration.ofMinutes(dureeMinutes)));
    }

    /**
     * Refuse un créneau passé ou trop lointain, pour une prise ou un déplacement.
     *
     * @throws RegleMetierException si le créneau commence avant {@code maintenant} ou au-delà de
     *     {@value #HORIZON_MOIS} mois
     */
    public void verifierOuvertALaReservation(Instant maintenant) {
        ZonedDateTime limite = maintenant.atZone(Temps.FUSEAU_METIER).plusMonths(HORIZON_MOIS);
        if (debut.isBefore(maintenant) || debut.isAfter(limite.toInstant())) {
            throw new RegleMetierException(
                    "AGENDA_DATE_INVALIDE",
                    "Un rendez-vous se prend à partir de maintenant et jusqu'à " + HORIZON_MOIS + " mois.");
        }
    }

    public long dureeMinutes() {
        return Duration.between(debut, fin).toMinutes();
    }

    /** Jour du cabinet, en heure de Paris, où commence le créneau. */
    public LocalDate jour() {
        return LocalDate.ofInstant(debut, Temps.FUSEAU_METIER);
    }
}
