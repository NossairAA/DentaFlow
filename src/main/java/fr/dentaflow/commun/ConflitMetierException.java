package fr.dentaflow.commun;

/** L'action entre en conflit avec l'état courant, par exemple un créneau déjà pris. Réponse HTTP 409. */
public final class ConflitMetierException extends ErreurMetier {

    public ConflitMetierException(String code, String message) {
        super(code, message);
    }
}
