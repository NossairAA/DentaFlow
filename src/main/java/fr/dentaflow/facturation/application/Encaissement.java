package fr.dentaflow.facturation.application;

import fr.dentaflow.facturation.domaine.Paiement;

/**
 * Résultat d'un paiement.
 *
 * @param rejoue vrai si la clé d'idempotence était déjà connue : aucun nouveau paiement n'a été créé
 */
public record Encaissement(FactureDetaillee facture, Paiement paiement, boolean rejoue) {}
