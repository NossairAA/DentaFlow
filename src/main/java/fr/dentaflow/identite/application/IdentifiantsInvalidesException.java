package fr.dentaflow.identite.application;

/**
 * Échec de connexion. Le message est identique que le compte existe ou non, qu'il soit verrouillé
 * ou désactivé : il ne révèle rien sur les comptes existants (ADR-0009).
 */
public final class IdentifiantsInvalidesException extends RuntimeException {

    public static final String CODE = "IDENTITE_IDENTIFIANTS_INVALIDES";
    public static final String MESSAGE = "Identifiant ou mot de passe incorrect, ou compte temporairement verrouillé.";

    public IdentifiantsInvalidesException() {
        super(MESSAGE, null, false, false);
    }
}
