package fr.dentaflow.patients.web;

import fr.dentaflow.patients.domaine.TypeAntecedent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Corps de l'ajout d'un antécédent. {@link #toString()} masque la description médicale. */
record DemandeAntecedent(
        @NotNull TypeAntecedent type,
        @NotBlank @Size(max = 500) String description,
        LocalDate dateSurvenue) {

    @Override
    public String toString() {
        return "DemandeAntecedent[type=" + type + ", description=***]";
    }
}
