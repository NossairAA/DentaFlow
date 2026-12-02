package fr.dentaflow.catalogue.application;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.identite.UtilisateurConnecte;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Journalise chaque modification du catalogue (ADR-0005) : un tarif détermine ce que le patient
 * paiera. La lecture du catalogue ne contient aucune donnée de patient et n'est pas journalisée.
 */
@Component
class AuditCatalogue {

    static final String RESSOURCE_ACTE = "ACTE_CATALOGUE";

    private final JournalAudit journal;

    AuditCatalogue(JournalAudit journal) {
        this.journal = journal;
    }

    void acte(String action, UtilisateurConnecte auteur, UUID acte) {
        journal.enregistrerDansLaTransaction(
                EvenementAudit.succes(action).par(auteur.commeActeur()).sur(RESSOURCE_ACTE, acte));
    }
}
