package fr.dentaflow.patients;

import fr.dentaflow.commun.PatientId;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Identité courte d'un patient, exposée aux autres modules. Ne contient aucune donnée médicale.
 *
 * @param id identifiant du patient
 * @param nom nom de famille
 * @param prenom prénom
 * @param dateNaissance date de naissance
 * @param archive vrai si le dossier est archivé, donc en lecture seule
 */
public record ResumePatient(PatientId id, String nom, String prenom, LocalDate dateNaissance, boolean archive) {

    public ResumePatient {
        Objects.requireNonNull(id, "L'identifiant est obligatoire");
        Objects.requireNonNull(nom, "Le nom est obligatoire");
        Objects.requireNonNull(prenom, "Le prénom est obligatoire");
        Objects.requireNonNull(dateNaissance, "La date de naissance est obligatoire");
    }
}
