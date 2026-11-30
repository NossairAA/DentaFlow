package fr.dentaflow.commun;

/** L'action enfreint une règle métier, par exemple un paiement supérieur au reste dû. Réponse HTTP 422. */
public final class RegleMetierException extends ErreurMetier {

    public RegleMetierException(String code, String message) {
        super(code, message);
    }
}
