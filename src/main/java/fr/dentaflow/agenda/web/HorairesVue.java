package fr.dentaflow.agenda.web;

import fr.dentaflow.agenda.domaine.Creneau;
import fr.dentaflow.agenda.domaine.HorairesCabinet;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/**
 * Horaires d'ouverture du cabinet et règles de durée, pour que l'écran de l'agenda montre les
 * créneaux possibles. Le serveur reste seul juge à la réservation.
 *
 * @param jours jours ouverts, du lundi au dimanche, avec leurs plages en heure de Paris
 * @param pasMinutes pas des débuts et des durées
 * @param dureeMaximaleMinutes durée maximale d'un rendez-vous
 */
record HorairesVue(List<JourOuvert> jours, int pasMinutes, int dureeMaximaleMinutes) {

    static HorairesVue de(HorairesCabinet horaires) {
        List<JourOuvert> jours = horaires.parJour().entrySet().stream()
                .filter(entree -> !entree.getValue().isEmpty())
                .sorted(Map.Entry.comparingByKey())
                .map(entree -> new JourOuvert(
                        entree.getKey(),
                        entree.getValue().stream()
                                .map(plage -> new Plage(plage.debut(), plage.fin()))
                                .toList()))
                .toList();
        return new HorairesVue(jours, Creneau.PAS_MINUTES, Creneau.DUREE_MAXIMALE_MINUTES);
    }

    /** Jour ouvert et ses plages. */
    record JourOuvert(DayOfWeek jour, List<Plage> plages) {}

    /** Plage d'ouverture, de {@code debut} à {@code fin}. */
    record Plage(LocalTime debut, LocalTime fin) {}
}
