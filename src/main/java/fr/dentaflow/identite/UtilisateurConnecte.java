package fr.dentaflow.identite;

import fr.dentaflow.audit.Acteur;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * Utilisateur authentifié, conservé dans la session côté serveur.
 *
 * <p>Ne contient ni mot de passe ni empreinte. La version de sécurité permet de révoquer la session
 * quand le compte change : mot de passe, rôle ou désactivation.
 *
 * @param id identifiant du compte
 * @param identifiant identifiant de connexion
 * @param nomAffiche nom affiché, figé dans les entrées d'audit
 * @param role rôle unique du compte
 * @param motDePasseProvisoire vrai tant que l'utilisateur n'a pas choisi son mot de passe
 * @param mfaActive vrai si le compte a activé la double authentification
 * @param versionSecurite version de sécurité du compte au moment de la connexion
 */
public record UtilisateurConnecte(
        UUID id,
        String identifiant,
        String nomAffiche,
        Role role,
        boolean motDePasseProvisoire,
        boolean mfaActive,
        int versionSecurite)
        implements Serializable {

    public UtilisateurConnecte {
        Objects.requireNonNull(id, "L'identifiant du compte est obligatoire");
        Objects.requireNonNull(identifiant, "L'identifiant de connexion est obligatoire");
        Objects.requireNonNull(nomAffiche, "Le nom affiché est obligatoire");
        Objects.requireNonNull(role, "Le rôle est obligatoire");
    }

    /** Vrai si le rôle impose la double authentification et qu'elle n'est pas encore active. */
    public boolean mfaAConfigurer() {
        return role.doubleAuthentificationObligatoire() && !mfaActive;
    }

    /** Auteur d'une action, tel qu'il est figé dans le journal d'audit. */
    public Acteur commeActeur() {
        return new Acteur(id, nomAffiche, role.name());
    }
}
