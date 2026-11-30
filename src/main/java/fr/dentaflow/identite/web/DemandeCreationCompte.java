package fr.dentaflow.identite.web;

import fr.dentaflow.identite.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corps de {@code POST /api/v1/comptes}. Le mot de passe provisoire n'est jamais affiché. */
record DemandeCreationCompte(
        @NotBlank @Size(max = 50) String identifiant,
        @NotBlank @Size(max = 100) String nomAffiche,
        @NotNull Role role,
        @NotBlank @Size(max = 512) String motDePasseProvisoire) {

    @Override
    public String toString() {
        return "DemandeCreationCompte[identifiant=" + identifiant + ", role=" + role + ", motDePasseProvisoire=***]";
    }
}
