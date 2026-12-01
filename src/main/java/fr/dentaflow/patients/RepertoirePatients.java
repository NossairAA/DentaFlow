package fr.dentaflow.patients;

import fr.dentaflow.commun.PatientId;
import java.util.Optional;

/**
 * API publique du module {@code patients} pour les autres modules, par exemple l'agenda.
 *
 * <p>Elle ne renvoie que l'identité courte, jamais de donnée médicale. Elle n'écrit pas dans le
 * journal d'audit : le module appelant journalise l'accès qu'il expose à ses utilisateurs.
 */
public interface RepertoirePatients {

    /** Identité courte du patient, vide s'il n'existe pas. */
    Optional<ResumePatient> resume(PatientId id);

    /**
     * Vérifie que le patient existe et que son dossier n'est pas archivé, avant de lui rattacher une
     * nouvelle donnée.
     *
     * @throws fr.dentaflow.commun.RessourceIntrouvableException si le patient n'existe pas
     * @throws fr.dentaflow.commun.ConflitMetierException si le dossier est archivé
     */
    void verifierActif(PatientId id);
}
