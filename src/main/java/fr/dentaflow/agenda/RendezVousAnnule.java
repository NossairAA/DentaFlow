package fr.dentaflow.agenda;

import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.RendezVousId;
import java.util.Objects;

/**
 * Un rendez-vous a été annulé, son créneau est libéré. Version 1. Consommateur prévu : {@code
 * rappels} (F-008).
 *
 * @param rendezVousId rendez-vous annulé
 * @param patientId patient concerné
 */
public record RendezVousAnnule(RendezVousId rendezVousId, PatientId patientId) {

    public RendezVousAnnule {
        Objects.requireNonNull(rendezVousId, "Le rendez-vous est obligatoire");
        Objects.requireNonNull(patientId, "Le patient est obligatoire");
    }
}
