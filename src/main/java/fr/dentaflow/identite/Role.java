package fr.dentaflow.identite;

/**
 * Rôle d'un compte. Un compte porte un seul rôle.
 *
 * <p>L'administrateur gère les comptes, le catalogue et l'audit, sans accès aux données de santé.
 * Les droits de chaque rôle sont détaillés dans la matrice des autorisations (ADR-0009).
 */
public enum Role {
    DENTISTE,
    ASSISTANT,
    SECRETAIRE,
    ADMIN;

    /** Autorité Spring Security correspondante, utilisée par {@code hasRole}. */
    public String autorite() {
        return "ROLE_" + name();
    }
}
