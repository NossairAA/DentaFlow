package fr.dentaflow.audit.web;

import fr.dentaflow.audit.ResultatAudit;
import fr.dentaflow.audit.domaine.EntreeAudit;
import java.time.Instant;
import java.util.UUID;

/** Entrée du journal vue par l'administrateur. */
record EntreeAuditVue(
        long numero,
        Instant horodatage,
        UUID utilisateurId,
        String nomAffiche,
        String role,
        String action,
        String typeRessource,
        UUID ressourceId,
        UUID patientId,
        ResultatAudit resultat,
        String motif,
        String adresseIp,
        String empreinte) {

    static EntreeAuditVue de(EntreeAudit entree) {
        return new EntreeAuditVue(
                entree.numero(),
                entree.horodatage(),
                entree.utilisateurId(),
                entree.nomAffiche(),
                entree.role(),
                entree.action(),
                entree.typeRessource(),
                entree.ressourceId(),
                entree.patientId(),
                entree.resultat(),
                entree.motif(),
                entree.adresseIp(),
                entree.empreinte());
    }
}
