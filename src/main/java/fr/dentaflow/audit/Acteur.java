package fr.dentaflow.audit;

import java.util.Objects;
import java.util.UUID;

/**
 * Utilisateur à l'origine d'une action journalisée.
 *
 * <p>Le nom affiché et le rôle sont figés dans l'entrée : le module {@code audit} n'a jamais besoin
 * de lire le module {@code identite}, ce qui évite un cycle (ADR-0005).
 *
 * @param id identifiant du compte
 * @param nomAffiche nom affiché au moment de l'action
 * @param role rôle au moment de l'action
 */
public record Acteur(UUID id, String nomAffiche, String role) {

    static final int LONGUEUR_MAXIMALE_NOM = 100;
    static final int LONGUEUR_MAXIMALE_ROLE = 20;

    public Acteur {
        Objects.requireNonNull(id, "L'identifiant de l'acteur est obligatoire");
        Objects.requireNonNull(nomAffiche, "Le nom affiché de l'acteur est obligatoire");
        Objects.requireNonNull(role, "Le rôle de l'acteur est obligatoire");
        if (nomAffiche.isBlank() || nomAffiche.length() > LONGUEUR_MAXIMALE_NOM) {
            throw new IllegalArgumentException("Nom affiché invalide pour l'audit");
        }
        if (!role.matches("[A-Z_]{1," + LONGUEUR_MAXIMALE_ROLE + "}")) {
            throw new IllegalArgumentException("Rôle invalide pour l'audit : " + role);
        }
    }
}
