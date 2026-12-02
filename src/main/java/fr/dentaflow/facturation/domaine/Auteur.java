package fr.dentaflow.facturation.domaine;

import java.util.Objects;
import java.util.UUID;

/**
 * Utilisateur qui enregistre un paiement ou émet un avoir, figé dans l'enregistrement.
 *
 * @param id compte de l'utilisateur
 * @param nom nom affiché au moment de l'action
 */
public record Auteur(UUID id, String nom) {

    public Auteur {
        Objects.requireNonNull(id, "L'auteur est obligatoire");
        Objects.requireNonNull(nom, "Le nom de l'auteur est obligatoire");
    }
}
