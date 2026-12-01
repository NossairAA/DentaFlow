package fr.dentaflow.audit;

/**
 * API publique du journal d'audit, appelée de façon synchrone par les autres modules (ADR-0005).
 *
 * <p>Deux façons d'écrire, selon la nature de l'action :
 *
 * <ul>
 *   <li>{@link #enregistrerDansLaTransaction} pour une modification : l'entrée est écrite dans la
 *       transaction de la modification, les deux réussissent ou échouent ensemble.
 *   <li>{@link #enregistrer} pour une lecture ou un événement de connexion : l'entrée est écrite et
 *       validée dans une transaction propre, avant que l'appelant continue. Si l'écriture échoue,
 *       l'exception remonte et l'appelant refuse l'accès (fermeture en cas d'échec).
 * </ul>
 */
public interface JournalAudit {

    /**
     * Écrit et valide l'entrée dans une transaction propre, indépendante de celle de l'appelant.
     *
     * @throws RuntimeException si l'entrée n'a pas pu être écrite : l'action doit alors être refusée
     */
    void enregistrer(EvenementAudit evenement);

    /**
     * Écrit l'entrée dans la transaction en cours, qui doit exister.
     *
     * @throws org.springframework.transaction.IllegalTransactionStateException sans transaction
     */
    void enregistrerDansLaTransaction(EvenementAudit evenement);
}
