package fr.dentaflow.facturation.domaine;

/**
 * État de règlement d'une facture, toujours calculé à partir des paiements et des avoirs, jamais
 * saisi ni stocké (ADR-0007).
 */
public enum EtatReglement {
    /** Aucun paiement reçu et un reste dû. */
    EMISE,
    /** Au moins un paiement reçu et un reste dû. */
    PARTIELLEMENT_PAYEE,
    /** Reste dû nul. */
    SOLDEE
}
