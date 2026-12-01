package fr.dentaflow.agenda.application;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.identite.UtilisateurConnecte;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Journalise chaque accès à l'agenda (ADR-0005). Un rendez-vous révèle qu'une personne est patiente du
 * cabinet : il est traité comme une donnée de santé.
 *
 * <p>Une lecture est écrite et validée dans une transaction propre avant que la réponse parte : si
 * l'écriture échoue, la lecture est refusée. Une modification est écrite dans sa propre transaction.
 */
@Component
class AuditAgenda {

    static final String RESSOURCE_RENDEZ_VOUS = "RENDEZ_VOUS";
    static final String RESSOURCE_PRATICIEN = "PRATICIEN";
    static final String RESSOURCE_FAUTEUIL = "FAUTEUIL";

    private final JournalAudit journal;

    AuditAgenda(JournalAudit journal) {
        this.journal = journal;
    }

    /** Agenda d'un jour : journalisé sans patient ni jour, pour ne recopier aucun nom dans le journal. */
    void agendaConsulte(UtilisateurConnecte auteur) {
        journal.enregistrer(EvenementAudit.succes("AGENDA_CONSULTE").par(auteur.commeActeur()));
    }

    void rendezVousDuPatientConsultes(UtilisateurConnecte auteur, UUID patient) {
        journal.enregistrer(EvenementAudit.succes("RENDEZ_VOUS_PATIENT_CONSULTES")
                .par(auteur.commeActeur())
                .concernant(patient));
    }

    void rendezVous(String action, UtilisateurConnecte auteur, UUID rendezVous, UUID patient) {
        journal.enregistrerDansLaTransaction(EvenementAudit.succes(action)
                .par(auteur.commeActeur())
                .sur(RESSOURCE_RENDEZ_VOUS, rendezVous)
                .concernant(patient));
    }

    void ressource(String action, UtilisateurConnecte auteur, String type, UUID ressource) {
        journal.enregistrerDansLaTransaction(
                EvenementAudit.succes(action).par(auteur.commeActeur()).sur(type, ressource));
    }
}
