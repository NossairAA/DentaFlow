package fr.dentaflow.patients.web;

import fr.dentaflow.patients.domaine.DonneesPatient;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Corps de {@code POST /api/v1/patients} et de {@code PUT /api/v1/patients/{id}}. La version est
 * exigée pour une modification seulement. {@link #toString()} masque les données personnelles.
 */
record DemandePatient(
        @NotBlank @Size(max = 100) String nom,
        @NotBlank @Size(max = 100) String prenom,
        @NotNull LocalDate dateNaissance,
        @Size(max = 20) @Pattern(regexp = "[0-9 +().-]*") String telephone,
        @Email @Size(max = 254) String courriel,
        @Size(max = 300) String adresse,
        Long version) {

    DonneesPatient donnees() {
        return new DonneesPatient(nom, prenom, dateNaissance, telephone, courriel, adresse);
    }

    @Override
    public String toString() {
        return "DemandePatient[***, version=" + version + "]";
    }
}
