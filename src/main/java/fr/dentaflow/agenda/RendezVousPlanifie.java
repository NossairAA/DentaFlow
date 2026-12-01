package fr.dentaflow.agenda;

import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.PraticienId;
import fr.dentaflow.commun.RendezVousId;
import java.time.Instant;
import java.util.Objects;

/**
 * Un rendez-vous vient d'être pris. Version 1. Consommateur prévu : {@code rappels} (F-008).
 *
 * @param rendezVousId rendez-vous pris
 * @param patientId patient reçu
 * @param praticienId praticien qui reçoit
 * @param debut début du rendez-vous
 * @param fin fin du rendez-vous, exclue
 */
public record RendezVousPlanifie(
        RendezVousId rendezVousId, PatientId patientId, PraticienId praticienId, Instant debut, Instant fin) {

    public RendezVousPlanifie {
        Objects.requireNonNull(rendezVousId, "Le rendez-vous est obligatoire");
        Objects.requireNonNull(patientId, "Le patient est obligatoire");
        Objects.requireNonNull(praticienId, "Le praticien est obligatoire");
        Objects.requireNonNull(debut, "Le début est obligatoire");
        Objects.requireNonNull(fin, "La fin est obligatoire");
    }
}
