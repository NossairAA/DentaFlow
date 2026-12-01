package fr.dentaflow.identite.web;

import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.identite.infrastructure.EtapeConnexion;
import java.util.UUID;

/**
 * Réponse de {@code /api/v1/session} : anonyme, second facteur attendu, ou utilisateur connecté.
 *
 * <p>Tant que le second facteur n'est pas vérifié, aucune donnée du compte n'est renvoyée.
 *
 * @param authentifie vrai si le mot de passe et, s'il est actif, le second facteur sont vérifiés
 * @param etape étape de la connexion, absente pour une session anonyme
 * @param utilisateur utilisateur connecté, absent sinon
 */
record EtatSession(boolean authentifie, EtapeConnexion etape, Utilisateur utilisateur) {

    record Utilisateur(
            UUID id,
            String identifiant,
            String nomAffiche,
            Role role,
            boolean motDePasseProvisoire,
            boolean mfaActive) {}

    static EtatSession anonyme() {
        return new EtatSession(false, null, null);
    }

    static EtatSession secondFacteurAttendu() {
        return new EtatSession(false, EtapeConnexion.MFA_A_VERIFIER, null);
    }

    static EtatSession de(UtilisateurConnecte connecte) {
        return new EtatSession(
                true,
                EtapeConnexion.pour(connecte),
                new Utilisateur(
                        connecte.id(),
                        connecte.identifiant(),
                        connecte.nomAffiche(),
                        connecte.role(),
                        connecte.motDePasseProvisoire(),
                        connecte.mfaActive()));
    }
}
