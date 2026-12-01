package fr.dentaflow.patients.web;

import fr.dentaflow.patients.domaine.Severite;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corps de l'ajout d'une allergie. {@link #toString()} masque la substance. */
record DemandeAllergie(
        @NotBlank @Size(max = 100) String substance,
        @NotNull Severite severite) {

    @Override
    public String toString() {
        return "DemandeAllergie[substance=***, severite=" + severite + "]";
    }
}
