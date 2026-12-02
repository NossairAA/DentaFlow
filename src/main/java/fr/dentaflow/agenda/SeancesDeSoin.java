package fr.dentaflow.agenda;

import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.RendezVousId;
import java.util.Optional;

/**
 * API publique de l'agenda pour le schéma dentaire, qui n'enregistre un acte que pendant un
 * rendez-vous EN_COURS (ADR-0006, ADR-0019), et pour la facturation, qui recopie le praticien et la
 * date du soin dans la facture (ADR-0020).
 *
 * <p>Elle n'écrit pas dans le journal d'audit : le module appelant journalise l'accès qu'il expose.
 */
public interface SeancesDeSoin {

    /** Rendez-vous EN_COURS du patient, le plus récent, sans verrou. Vide s'il n'y en a pas. */
    Optional<SeanceDeSoin> enCoursPour(PatientId patientId);

    /** Rendez-vous lu sans verrou, quel que soit son état. Vide s'il n'existe pas. */
    Optional<SeanceDeSoin> lire(RendezVousId rendezVousId);

    /**
     * Lit le rendez-vous en posant un verrou partagé ({@code FOR SHARE}) jusqu'à la fin de la
     * transaction de l'appelant, qui doit exister.
     *
     * <p>Le passage à TERMINE attend donc que l'acte en cours d'enregistrement soit validé, et la
     * facture créée sur {@code RendezVousTermine} le voit. À l'inverse, si le rendez-vous vient d'être
     * terminé, l'appelant lit TERMINE et refuse l'acte.
     *
     * @return vide si le rendez-vous n'existe pas
     */
    Optional<SeanceDeSoin> verrouiller(RendezVousId rendezVousId);
}
