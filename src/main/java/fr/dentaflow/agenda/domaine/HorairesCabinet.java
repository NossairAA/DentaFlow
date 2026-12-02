package fr.dentaflow.agenda.domaine;

import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.Temps;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Plages d'ouverture du cabinet, en heure de Paris. Un jour sans plage est fermé.
 *
 * <p>Un rendez-vous tient entièrement dans une plage, le même jour. Les jours fériés et les fermetures
 * exceptionnelles ne sont pas gérés.
 */
public final class HorairesCabinet {

    private final Map<DayOfWeek, List<Plage>> plages;

    public HorairesCabinet(Map<DayOfWeek, List<Plage>> plages) {
        Objects.requireNonNull(plages, "Les plages sont obligatoires");
        EnumMap<DayOfWeek, List<Plage>> copie = new EnumMap<>(DayOfWeek.class);
        plages.forEach((jour, liste) -> copie.put(jour, List.copyOf(liste)));
        this.plages = copie;
    }

    /** Horaires par défaut : du lundi au vendredi de 8 h 30 à 19 h, le samedi de 9 h à 13 h. */
    public static HorairesCabinet parDefaut() {
        Map<DayOfWeek, List<Plage>> plages = new EnumMap<>(DayOfWeek.class);
        Plage semaine = new Plage(LocalTime.of(8, 30), LocalTime.of(19, 0));
        for (DayOfWeek jour : List.of(
                DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)) {
            plages.put(jour, List.of(semaine));
        }
        plages.put(DayOfWeek.SATURDAY, List.of(new Plage(LocalTime.of(9, 0), LocalTime.of(13, 0))));
        return new HorairesCabinet(plages);
    }

    /** Toutes les plages, par jour de la semaine. Un jour absent est fermé. */
    public Map<DayOfWeek, List<Plage>> parJour() {
        return Collections.unmodifiableMap(plages);
    }

    /** Plages du jour, vides si le cabinet est fermé. */
    public List<Plage> plages(DayOfWeek jour) {
        return plages.getOrDefault(jour, List.of());
    }

    /**
     * Vérifie que le créneau tient dans une plage d'ouverture, le même jour.
     *
     * @throws RegleMetierException si le créneau déborde des horaires du cabinet
     */
    public void verifier(Creneau creneau) {
        LocalDateTime debut = LocalDateTime.ofInstant(creneau.debut(), Temps.FUSEAU_METIER);
        LocalDateTime fin = LocalDateTime.ofInstant(creneau.fin(), Temps.FUSEAU_METIER);
        boolean dansUnePlage = debut.toLocalDate().equals(fin.toLocalDate())
                && plages(debut.getDayOfWeek()).stream()
                        .anyMatch(plage -> plage.contient(debut.toLocalTime(), fin.toLocalTime()));
        if (!dansUnePlage) {
            throw new RegleMetierException(
                    "AGENDA_HORS_HORAIRES", "Le rendez-vous doit tenir dans les horaires d'ouverture du cabinet.");
        }
    }

    /**
     * Plage d'ouverture d'un jour.
     *
     * @param debut heure d'ouverture
     * @param fin heure de fermeture, après l'ouverture
     */
    public record Plage(LocalTime debut, LocalTime fin) {

        public Plage {
            Objects.requireNonNull(debut, "L'ouverture est obligatoire");
            Objects.requireNonNull(fin, "La fermeture est obligatoire");
            if (!fin.isAfter(debut)) {
                throw new IllegalArgumentException("La fermeture doit suivre l'ouverture");
            }
        }

        /** Lit une plage écrite {@code HH:mm-HH:mm}, par exemple {@code 08:30-19:00}. */
        public static Plage lire(String texte) {
            String[] bornes =
                    Objects.requireNonNull(texte, "La plage est obligatoire").split("-");
            if (bornes.length != 2) {
                throw new IllegalArgumentException("Plage d'ouverture invalide : " + texte);
            }
            return new Plage(LocalTime.parse(bornes[0].strip()), LocalTime.parse(bornes[1].strip()));
        }

        boolean contient(LocalTime heureDebut, LocalTime heureFin) {
            return !heureDebut.isBefore(debut) && !heureFin.isAfter(fin);
        }
    }
}
