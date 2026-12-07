package fr.dentaflow.facturation.application;

import fr.dentaflow.facturation.domaine.Avoir;
import fr.dentaflow.facturation.domaine.Facture;
import fr.dentaflow.facturation.domaine.LigneFacture;
import fr.dentaflow.facturation.domaine.Paiement;
import fr.dentaflow.facturation.domaine.Reglement;
import java.util.List;
import java.util.UUID;

/**
 * Facture avec ses lignes, ses paiements, ses avoirs et sa situation de règlement calculée.
 *
 * @param lignes lignes de la facture, chargées dans la transaction de lecture
 * @param paiements du plus ancien au plus récent
 * @param avoirs du plus ancien au plus récent
 * @param origine facture initiale complétée par celle-ci, absente pour une facture initiale
 * @param complements factures complémentaires d'une facture initiale, de la plus ancienne à la plus
 *     récente, vide pour une facture complémentaire (ADR-0021)
 */
public record FactureDetaillee(
        Facture facture,
        List<LigneFacture> lignes,
        List<Paiement> paiements,
        List<Avoir> avoirs,
        Reglement reglement,
        Reference origine,
        List<Reference> complements) {

    /** Autre facture du même rendez-vous, citée par son numéro. */
    public record Reference(UUID id, String numero) {

        static Reference de(Facture facture) {
            return new Reference(facture.id(), facture.numero());
        }
    }
}
