package fr.dentaflow.odontogramme.application;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.identite.UtilisateurConnecte;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Journalise chaque accès au schéma dentaire et aux actes, qui sont des données de santé (ADR-0005).
 *
 * <p>Une lecture est écrite et validée dans une transaction propre avant que la réponse parte : si
 * l'écriture échoue, la lecture est refusée. Une modification est écrite dans sa propre transaction.
 */
@Component
class AuditOdontogramme {

    static final String RESSOURCE_PATIENT = "PATIENT";
    static final String RESSOURCE_CONSTAT = "CONSTAT_DENT";
    static final String RESSOURCE_ACTE = "ACTE_REALISE";

    private final JournalAudit journal;

    AuditOdontogramme(JournalAudit journal) {
        this.journal = journal;
    }

    void lecture(UtilisateurConnecte auteur, UUID patient) {
        journal.enregistrer(evenement("SCHEMA_DENTAIRE_CONSULTE", auteur, RESSOURCE_PATIENT, patient, patient));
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
