package fr.dentaflow.facturation.application;

import fr.dentaflow.facturation.domaine.Avoir;
import fr.dentaflow.facturation.domaine.Facture;
import fr.dentaflow.facturation.domaine.LigneFacture;
import fr.dentaflow.facturation.domaine.Paiement;
import fr.dentaflow.facturation.domaine.Reglement;
import java.util.List;

/**
 * Facture avec ses lignes, ses paiements, ses avoirs et sa situation de règlement calculée.
 *
 * @param lignes lignes de la facture, chargées dans la transaction de lecture
 * @param paiements du plus ancien au plus récent
 * @param avoirs du plus ancien au plus récent
 */
public record FactureDetaillee(
        Facture facture,
        List<LigneFacture> lignes,
        List<Paiement> paiements,
        List<Avoir> avoirs,
        Reglement reglement) {}
