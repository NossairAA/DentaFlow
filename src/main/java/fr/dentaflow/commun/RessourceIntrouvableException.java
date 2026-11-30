package fr.dentaflow.commun;

/** La ressource demandée n'existe pas ou n'est pas accessible. Réponse HTTP 404. */
public final class RessourceIntrouvableException extends ErreurMetier {

    public RessourceIntrouvableException(String code, String message) {
        super(code, message);
    }
}
