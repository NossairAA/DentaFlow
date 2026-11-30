package fr.dentaflow.identite.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de {@code POST /api/v1/session}. Le mot de passe n'apparaît jamais dans {@link #toString()}. */
record DemandeConnexion(
        @NotBlank @Size(max = 100) String identifiant,
        @NotBlank @Size(max = 512) String motDePasse) {

    @Override
    public String toString() {
        return "DemandeConnexion[identifiant=" + identifiant + ", motDePasse=***]";
    }
}
