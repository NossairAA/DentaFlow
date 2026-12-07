package fr.dentaflow.odontogramme;

import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.RendezVousId;
import java.util.Objects;
import java.util.UUID;

/**
 * Un acte oublié a été ajouté à un rendez-vous terminé. Version 1. Consommateur : {@code facturation},
 * qui émet une facture complémentaire pour les actes du rendez-vous pas encore facturés (ADR-0021).
 *
 * @param acteRealiseId acte ajouté
 * @param rendezVousId rendez-vous terminé auquel l'acte est rattaché
 * @param patientId patient soigné
 */
public record ActeAjouteApresSeance(UUID acteRealiseId, RendezVousId rendezVousId, PatientId patientId) {

    public ActeAjouteApresSeance {
        Objects.requireNonNull(acteRealiseId, "L'acte est obligatoire");
        Objects.requireNonNull(rendezVousId, "Le rendez-vous est obligatoire");
        Objects.requireNonNull(patientId, "Le patient est obligatoire");
    }
}
