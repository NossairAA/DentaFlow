package fr.dentaflow.odontogramme.web;

import fr.dentaflow.odontogramme.domaine.Constat;
import fr.dentaflow.odontogramme.domaine.EtatDentaire;
import fr.dentaflow.odontogramme.domaine.StatutConstat;
import java.time.Instant;
import java.util.UUID;

/** Constat tel que l'API l'expose. Les champs du traitement sont absents tant qu'il est à valider. */
record ConstatVue(
        UUID id,
        int numeroDent,
        EtatDentaire etat,
        String commentaire,
        StatutConstat statut,
        String auteurNom,
        Instant saisiLe,
        String traiteParNom,
        Instant traiteLe,
        String motifRejet) {

    static ConstatVue de(Constat constat) {
        return new ConstatVue(
                constat.id(),
                constat.dent().valeur(),
                constat.etat(),
                constat.commentaire(),
                constat.statut(),
                constat.auteurNom(),
                constat.saisiLe(),
                constat.traiteParNom(),
                constat.traiteLe(),
                constat.motifRejet());
    }
}
