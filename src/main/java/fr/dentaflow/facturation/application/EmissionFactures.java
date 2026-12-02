package fr.dentaflow.facturation.application;

import fr.dentaflow.agenda.RendezVousTermine;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Émet la facture d'un rendez-vous terminé, après la validation de la transaction de l'agenda, dans
 * un fil séparé et dans sa propre transaction. En cas d'échec, la publication reste incomplète dans
 * le registre Spring Modulith et sera rejouée : l'émission est idempotente (ADR-0020).
 */
@Component
class EmissionFactures {

    private final ServiceFacturation facturation;

    EmissionFactures(ServiceFacturation facturation) {
        this.facturation = facturation;
    }

    @ApplicationModuleListener
    void rendezVousTermine(RendezVousTermine evenement) {
        facturation.emettre(evenement);
    }
}
