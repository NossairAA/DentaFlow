package fr.dentaflow.identite;

import java.util.Objects;
import java.util.UUID;

/**
 * Vue publique d'un compte, pour les autres modules. Aucune donnée de sécurité.
 *
 * @param id identifiant du compte
 * @param nomAffiche nom affiché
 * @param role rôle unique du compte
 * @param actif faux si le compte est désactivé
 */
public record FicheCompte(UUID id, String nomAffiche, Role role, boolean actif) {

    public FicheCompte {
        Objects.requireNonNull(id, "L'identifiant du compte est obligatoire");
        Objects.requireNonNull(nomAffiche, "Le nom affiché est obligatoire");
        Objects.requireNonNull(role, "Le rôle est obligatoire");
    }
}
