package fr.dentaflow.facturation.web;

import fr.dentaflow.facturation.application.FactureDetaillee;
import fr.dentaflow.facturation.domaine.Avoir;
import fr.dentaflow.facturation.domaine.EtatReglement;
import fr.dentaflow.facturation.domaine.Facture;
import fr.dentaflow.facturation.domaine.LigneFacture;
import fr.dentaflow.facturation.domaine.ModePaiement;
import fr.dentaflow.facturation.domaine.Paiement;
import fr.dentaflow.facturation.domaine.Reglement;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Facture complète : lignes figées, paiements, avoirs et situation de règlement calculée.
 *
 * @param factureOrigine facture initiale, pour une facture complémentaire, absente sinon
 * @param complements factures complémentaires d'une facture initiale
 */
record FactureVue(
        UUID id,
        String numero,
        UUID patientId,
        String patientNom,
        String patientPrenom,
        String praticienNom,
        UUID rendezVousId,
        Reference factureOrigine,
        List<Reference> complements,
        LocalDate dateSoin,
        Instant emiseLe,
        BigDecimal tauxPriseEnCharge,
        BigDecimal montantTotal,
        BigDecimal partPriseEnCharge,
        BigDecimal partPatient,
        BigDecimal totalPaiements,
        BigDecimal totalAvoirs,
        BigDecimal resteDu,
        EtatReglement etat,
        List<Ligne> lignes,
        List<PaiementVue> paiements,
        List<AvoirVue> avoirs) {

    static FactureVue de(FactureDetaillee detail) {
        Facture facture = detail.facture();
        Reglement reglement = detail.reglement();
        return new FactureVue(
                facture.id(),
                facture.numero(),
                facture.patientId(),
                facture.patientNom(),
                facture.patientPrenom(),
                facture.praticienNom(),
                facture.rendezVousId(),
                detail.origine() == null ? null : Reference.de(detail.origine()),
                detail.complements().stream().map(Reference::de).toList(),
                facture.dateSoin(),
                facture.emiseLe(),
                facture.tauxPriseEnCharge(),
                facture.montantTotal().valeur(),
                facture.partPriseEnCharge().valeur(),
                facture.partPatient().valeur(),
                reglement.paiements().valeur(),
                reglement.avoirs().valeur(),
                reglement.resteDu().valeur(),
                reglement.etat(),
                detail.lignes().stream().map(Ligne::de).toList(),
                detail.paiements().stream().map(PaiementVue::de).toList(),
                detail.avoirs().stream().map(AvoirVue::de).toList());
    }

    /** Autre facture du même rendez-vous : facture initiale ou facture complémentaire. */
    record Reference(UUID id, String numero) {

        static Reference de(FactureDetaillee.Reference reference) {
            return new Reference(reference.id(), reference.numero());
        }
    }

    record Ligne(
            String code,
            String libelle,
            Integer numeroDent,
            LocalDate dateActe,
            BigDecimal montant,
            BigDecimal baseRemboursement,
            BigDecimal partPriseEnCharge) {

        static Ligne de(LigneFacture ligne) {
            return new Ligne(
                    ligne.code(),
                    ligne.libelle(),
                    ligne.numeroDent(),
                    ligne.dateActe(),
                    ligne.montant().valeur(),
                    ligne.baseRemboursement().valeur(),
                    ligne.partPriseEnCharge().valeur());
        }
    }

    record PaiementVue(UUID id, BigDecimal montant, ModePaiement mode, String auteurNom, Instant recuLe) {

        static PaiementVue de(Paiement paiement) {
            return new PaiementVue(
                    paiement.id(),
                    paiement.montant().valeur(),
                    paiement.mode(),
                    paiement.auteurNom(),
                    paiement.recuLe());
        }
    }

    record AvoirVue(UUID id, String numero, BigDecimal montant, String motif, String auteurNom, Instant emisLe) {

        static AvoirVue de(Avoir avoir) {
            return new AvoirVue(
                    avoir.id(),
                    avoir.numero(),
                    avoir.montant().valeur(),
                    avoir.motif(),
                    avoir.auteurNom(),
                    avoir.emisLe());
        }
    }
}
