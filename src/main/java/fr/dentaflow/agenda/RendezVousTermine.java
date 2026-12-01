package fr.dentaflow.agenda;

import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.PraticienId;
import fr.dentaflow.commun.RendezVousId;
import java.time.Instant;
import java.util.Objects;

/**
 * Un rendez-vous est terminé. Version 1. Consommateur prévu : {@code facturation} (F-007), qui crée
 * la facture à partir des actes réalisés pendant ce rendez-vous.
 *
 * @param rendezVousId rendez-vous terminé
 * @param patientId patient reçu
 * @param praticienId praticien qui a reçu
 * @param termineLe instant de fin du soin
 */
public record RendezVousTermine(
        RendezVousId rendezVousId, PatientId patientId, PraticienId praticienId, Instant termineLe) {

    public RendezVousTermine {
        Objects.requireNonNull(rendezVousId, "Le rendez-vous est obligatoire");
        Objects.requireNonNull(patientId, "Le patient est obligatoire");
        Objects.requireNonNull(praticienId, "Le praticien est obligatoire");
        Objects.requireNonNull(termineLe, "L'instant de fin est obligatoire");
    }
}
