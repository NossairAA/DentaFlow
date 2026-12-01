package fr.dentaflow.patients.application;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.identite.UtilisateurConnecte;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Journalise chaque accès au dossier patient (ADR-0005).
 *
 * <p>Une lecture est écrite et validée dans une transaction propre avant que la réponse parte : si
 * l'écriture échoue, l'exception remonte et la lecture est refusée. Une modification est écrite dans
 * sa propre transaction : les deux réussissent ou échouent ensemble.
 */
@Component
class AuditPatients {

    static final String RESSOURCE_PATIENT = "PATIENT";

    private final JournalAudit journal;

    AuditPatients(JournalAudit journal) {
        this.journal = journal;
    }

    void lecture(String action, UtilisateurConnecte auteur, UUID patient) {
        journal.enregistrer(evenement(action, auteur, RESSOURCE_PATIENT, patient, patient));
    }

    /** Recherche : journalisée sans le critère saisi, pour ne copier aucun nom dans le journal. */
    void recherche(UtilisateurConnecte auteur) {
        journal.enregistrer(EvenementAudit.succes("PATIENTS_RECHERCHES").par(auteur.commeActeur()));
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
