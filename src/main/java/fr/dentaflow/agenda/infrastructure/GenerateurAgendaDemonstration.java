package fr.dentaflow.agenda.infrastructure;

import fr.dentaflow.agenda.domaine.MotifRendezVous;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Génère un agenda fictif reproductible : graine fixe, quatorze jours à partir du jour donné, un
 * praticien. Les rendez-vous ne se chevauchent pas et un patient vient au plus une fois par jour.
 *
 * <p>Ne connaît ni la base ni les patients : il renvoie des indices dans les listes fournies par
 * l'appelant.
 */
final class GenerateurAgendaDemonstration {

    static final long GRAINE = 20_261_201L;
    static final int NOMBRE_JOURS = 14;

    private static final List<LocalTime[]> DEMI_JOURNEES_SEMAINE = List.of(
            new LocalTime[] {LocalTime.of(9, 0), LocalTime.of(12, 30)},
            new LocalTime[] {LocalTime.of(14, 0), LocalTime.of(18, 30)});
    private static final List<LocalTime[]> MATINEE_SAMEDI =
            List.<LocalTime[]>of(new LocalTime[] {LocalTime.of(9, 0), LocalTime.of(12, 30)});

    /**
     * Rendez-vous généré.
     *
     * @param debut début en heure de Paris
     * @param dureeMinutes durée, multiple de 15
     * @param motif motif dans la liste fermée
     * @param indicePatient indice dans la liste des patients de l'appelant
     * @param indiceFauteuil indice dans la liste des fauteuils de l'appelant
     */
    record RendezVousGenere(
            LocalDateTime debut, int dureeMinutes, MotifRendezVous motif, int indicePatient, int indiceFauteuil) {}

    private GenerateurAgendaDemonstration() {}

    static List<RendezVousGenere> generer(LocalDate premierJour, int nombrePatients, int nombreFauteuils) {
        if (nombrePatients < 1 || nombreFauteuils < 1) {
            throw new IllegalArgumentException("Il faut au moins un patient et un fauteuil");
        }
        Random hasard = new Random(GRAINE);
        List<RendezVousGenere> jeu = new ArrayList<>();
        for (int decalage = 0; decalage < NOMBRE_JOURS; decalage++) {
            LocalDate jour = premierJour.plusDays(decalage);
            List<LocalTime[]> plages = switch (jour.getDayOfWeek()) {
                case SUNDAY -> List.of();
                case SATURDAY -> MATINEE_SAMEDI;
                default -> DEMI_JOURNEES_SEMAINE;
            };
            Set<Integer> patientsDuJour = new HashSet<>();
            for (LocalTime[] plage : plages) {
                LocalTime heure = plage[0];
                while (heure.isBefore(plage[1])) {
                    int duree = duree(hasard);
                    LocalTime fin = heure.plusMinutes(duree);
                    if (fin.isAfter(plage[1])) {
                        break;
                    }
                    if (hasard.nextInt(100) < 70 && patientsDuJour.size() < nombrePatients) {
                        int patient = patientLibre(hasard, nombrePatients, patientsDuJour);
                        MotifRendezVous motif = motif(hasard, duree);
                        int fauteuil = motif == MotifRendezVous.CHIRURGIE ? nombreFauteuils - 1 : 0;
                        jeu.add(new RendezVousGenere(LocalDateTime.of(jour, heure), duree, motif, patient, fauteuil));
                    }
                    heure = fin;
                }
            }
        }
        return List.copyOf(jeu);
    }

    private static int duree(Random hasard) {
        int tirage = hasard.nextInt(10);
        if (tirage < 6) {
            return 30;
        }
        return tirage < 9 ? 45 : 60;
    }

    private static MotifRendezVous motif(Random hasard, int duree) {
        if (duree == 60) {
            return hasard.nextBoolean() ? MotifRendezVous.CHIRURGIE : MotifRendezVous.SOIN;
        }
        MotifRendezVous[] courants = {
            MotifRendezVous.CONSULTATION,
            MotifRendezVous.CONTROLE,
            MotifRendezVous.DETARTRAGE,
            MotifRendezVous.SOIN,
            MotifRendezVous.URGENCE
        };
        return courants[hasard.nextInt(courants.length)];
    }

    private static int patientLibre(Random hasard, int nombrePatients, Set<Integer> dejaPris) {
        int patient = hasard.nextInt(nombrePatients);
        while (!dejaPris.add(patient)) {
            patient = (patient + 1) % nombrePatients;
        }
        return patient;
    }
}
