package fr.dentaflow.identite.web;

import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.UtilisateurConnecte;
import java.util.UUID;

/**
 * Réponse de {@code /api/v1/session} : anonyme, ou utilisateur connecté.
 *
 * @param authentifie vrai si une session valide est ouverte
 * @param utilisateur utilisateur connecté, absent sinon
 */
record EtatSession(boolean authentifie, Utilisateur utilisateur) {

    record Utilisateur(UUID id, String identifiant, String nomAffiche, Role role, boolean motDePasseProvisoire) {}

    static EtatSession anonyme() {
        return new EtatSession(false, null);
    }

    static EtatSession de(UtilisateurConnecte connecte) {
        return new EtatSession(
                true,
                new Utilisateur(
                        connecte.id(),
                        connecte.identifiant(),
                        connecte.nomAffiche(),
                        connecte.role(),
                        connecte.motDePasseProvisoire()));
    }
}
