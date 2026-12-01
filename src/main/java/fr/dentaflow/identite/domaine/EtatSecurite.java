package fr.dentaflow.identite.domaine;

/**
 * État d'un compte lu à chaque requête authentifiée, pour révoquer une session devenue invalide.
 *
 * @param actif faux si le compte a été désactivé
 * @param versionSecurite version courante, comparée à celle de la session
 */
public record EtatSecurite(boolean actif, int versionSecurite) {

    /** Vrai si une session ouverte avec cette version de sécurité reste valide. */
    public boolean autorise(int versionDeLaSession) {
        return actif && versionSecurite == versionDeLaSession;
    }
}
