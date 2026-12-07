package fr.dentaflow.facturation.application;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.identite.UtilisateurConnecte;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Journalise chaque accès aux factures, qui décrivent les soins reçus (ADR-0005).
 *
 * <p>Une lecture est écrite et validée dans une transaction propre avant que la réponse parte : si
 * l'écriture échoue, la lecture est refusée. Une écriture est journalisée dans sa propre transaction.
 */
@Component
class AuditFacturation {

    static final String RESSOURCE_FACTURE = "FACTURE";
    static final String RESSOURCE_PATIENT = "PATIENT";
    static final String RESSOURCE_PAIEMENT = "PAIEMENT";
    static final String RESSOURCE_AVOIR = "AVOIR";

    private final JournalAudit journal;

    AuditFacturation(JournalAudit journal) {
        this.journal = journal;
    }

    /**
     * Facture émise par le système, à la fin d'un rendez-vous ou après l'ajout d'un acte oublié, sans
     * utilisateur connecté.
     */
    void emission(UUID facture, UUID patient, boolean complementaire) {
        journal.enregistrerDansLaTransaction(
                EvenementAudit.succes(complementaire ? "FACTURE_COMPLEMENTAIRE_EMISE" : "FACTURE_EMISE")
                        .sur(RESSOURCE_FACTURE, facture)
                        .concernant(patient));
    }

    void recherche(UtilisateurConnecte auteur) {
        journal.enregistrer(EvenementAudit.succes("FACTURES_CONSULTEES").par(auteur.commeActeur()));
    }

    void lecture(String action, UtilisateurConnecte auteur, String typeRessource, UUID ressource, UUID patient) {
        journal.enregistrer(evenement(action, auteur, typeRessource, ressource, patient));
    }

    void modification(String action, UtilisateurConnecte auteur, String typeRessource, UUID ressource, UUID patient) {
        journal.enregistrerDansLaTransaction(evenement(action, auteur, typeRessource, ressource, patient));
    }

    private static EvenementAudit evenement(
            String action, UtilisateurConnecte auteur, String typeRessource, UUID ressource, UUID patient) {
        return EvenementAudit.succes(action)
                .par(auteur.commeActeur())
                .sur(typeRessource, ressource)
                .concernant(patient);
    }
}
