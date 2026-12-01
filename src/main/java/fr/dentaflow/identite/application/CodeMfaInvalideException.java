package fr.dentaflow.identite.application;

/**
 * Code faux, rejoué ou mal formé au second facteur de la connexion.
 *
 * <p>Si cet échec a verrouillé le compte, la session intermédiaire est déjà révoquée : l'utilisateur
 * doit recommencer depuis le mot de passe.
 */
public final class CodeMfaInvalideException extends RuntimeException {

    public static final String CODE = "IDENTITE_CODE_MFA_INVALIDE";
    public static final String MESSAGE = "Code de vérification incorrect ou déjà utilisé.";

    private final boolean compteVerrouille;

    public CodeMfaInvalideException(boolean compteVerrouille) {
        super(MESSAGE, null, false, false);
        this.compteVerrouille = compteVerrouille;
    }

    public boolean compteVerrouille() {
        return compteVerrouille;
    }
}
