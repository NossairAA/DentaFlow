package fr.dentaflow.facturation.web;

import fr.dentaflow.facturation.application.FactureResumee;
import fr.dentaflow.facturation.domaine.EtatReglement;
import fr.dentaflow.facturation.domaine.Facture;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Facture dans une liste, avec son reste dû et son état de règlement calculés. */
record ResumeFactureVue(
        UUID id,
        String numero,
        UUID patientId,
        String patientNom,
        String patientPrenom,
        String praticienNom,
        UUID rendezVousId,
        LocalDate dateSoin,
        Instant emiseLe,
        BigDecimal montantTotal,
        BigDecimal partPatient,
        BigDecimal resteDu,
        EtatReglement etat) {

    static ResumeFactureVue de(FactureResumee resumee) {
        Facture facture = resumee.facture();
        return new ResumeFactureVue(
                facture.id(),
                facture.numero(),
                facture.patientId(),
                facture.patientNom(),
                facture.patientPrenom(),
                facture.praticienNom(),
                facture.rendezVousId(),
                facture.dateSoin(),
                facture.emiseLe(),
                facture.montantTotal().valeur(),
                facture.partPatient().valeur(),
                resumee.reglement().resteDu().valeur(),
                resumee.reglement().etat());
    }
}
