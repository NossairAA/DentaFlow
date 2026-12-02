package fr.dentaflow.odontogramme.domaine;

import java.util.Objects;
import java.util.UUID;

/**
 * Auteur d'un constat, d'une validation ou d'un acte. Son nom affiché est figé, comme dans le
 * journal d'audit, pour que l'historique reste lisible sans lire le module {@code identite}.
 *
 * @param id compte de l'auteur
 * @param nom nom affiché au moment de l'action
 */
public record Auteur(UUID id, String nom) {

    static final int LONGUEUR_MAXIMALE_NOM = 100;

    public Auteur {
        Objects.requireNonNull(id, "Le compte de l'auteur est obligatoire");
        Objects.requireNonNull(nom, "Le nom de l'auteur est obligatoire");
        if (nom.isBlank() || nom.length() > LONGUEUR_MAXIMALE_NOM) {
            throw new IllegalArgumentException("Nom d'auteur invalide");
        }
    }
}
