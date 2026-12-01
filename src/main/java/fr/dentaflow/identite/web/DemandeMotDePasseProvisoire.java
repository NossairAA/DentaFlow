package fr.dentaflow.identite.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de {@code PUT /api/v1/comptes/{id}/mot-de-passe-provisoire}. */
record DemandeMotDePasseProvisoire(
        @NotBlank @Size(max = 512) String motDePasseProvisoire) {

    @Override
    public String toString() {
        return "DemandeMotDePasseProvisoire[***]";
    }
}
