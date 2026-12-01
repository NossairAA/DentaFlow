package fr.dentaflow.patients;

import fr.dentaflow.commun.PatientId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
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
     * Identités courtes de plusieurs patients en une seule lecture, par exemple pour afficher une
     * journée d'agenda. Un identifiant inconnu est absent du résultat.
     */
    Map<PatientId, ResumePatient> resumes(Collection<PatientId> ids);

    /**
     * Premiers dossiers actifs par ordre alphabétique, par exemple pour composer l'agenda de
     * démonstration.
     *
     * @param nombre nombre maximal de dossiers, de 1 à 200
     */
    List<ResumePatient> premiersActifs(int nombre);

    /**
     * Vérifie que le patient existe et que son dossier n'est pas archivé, avant de lui rattacher une
     * nouvelle donnée.
     *
     * @throws fr.dentaflow.commun.RessourceIntrouvableException si le patient n'existe pas
     * @throws fr.dentaflow.commun.ConflitMetierException si le dossier est archivé
     */
    void verifierActif(PatientId id);
}
