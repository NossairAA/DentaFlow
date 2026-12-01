package fr.dentaflow.identite.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de {@code PUT /api/v1/session/mot-de-passe}. Les mots de passe ne sont jamais affichés. */
record DemandeChangementMotDePasse(
        @NotBlank @Size(max = 512) String motDePasseActuel,
        @NotBlank @Size(max = 512) String nouveauMotDePasse) {

    @Override
    public String toString() {
        return "DemandeChangementMotDePasse[***]";
    }
}
