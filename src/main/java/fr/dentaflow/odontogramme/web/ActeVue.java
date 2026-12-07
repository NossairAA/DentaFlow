package fr.dentaflow.odontogramme.web;

import fr.dentaflow.odontogramme.domaine.ActeRealise;
import fr.dentaflow.odontogramme.domaine.NatureActe;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Acte réalisé ou acte d'annulation, tel que l'API l'expose.
 *
 * @param motifAjout motif d'un acte oublié ajouté après la fin du rendez-vous, absent sinon
 * @param annule vrai pour un acte réalisé qu'une annulation neutralise
 */
record ActeVue(
        UUID id,
        NatureActe nature,
        UUID rendezVousId,
        Integer numeroDent,
        String faces,
        String code,
        String libelle,
        boolean invasif,
        BigDecimal montant,
        BigDecimal baseRemboursement,
        LocalDate dateActe,
        UUID acteAnnuleId,
        String motifAnnulation,
        String motifAjout,
        UUID auteurId,
        String auteurNom,
        Instant enregistreLe,
        boolean annule) {

    static ActeVue de(ActeRealise acte, boolean annule) {
        return new ActeVue(
                acte.id(),
                acte.nature(),
                acte.rendezVousId(),
                acte.dent() == null ? null : acte.dent().valeur(),
                acte.faces(),
                acte.code(),
                acte.libelle(),
                acte.invasif(),
                acte.montant().valeur(),
                acte.baseRemboursement().valeur(),
                acte.dateActe(),
                acte.acteAnnuleId(),
                acte.motifAnnulation(),
                acte.motifAjout(),
                acte.auteurId(),
                acte.auteurNom(),
                acte.enregistreLe(),
                annule);
    }
}
