package fr.dentaflow.catalogue.web;

import fr.dentaflow.catalogue.domaine.ActeCatalogue.Caracteristiques;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corps de {@code POST /api/v1/catalogue/actes} : l'acte et son premier tarif. */
record DemandeActe(
        @NotBlank @Size(max = 7) String code,
        @NotBlank @Size(max = 120) String libelle,
        @NotNull Boolean porteSurDent,
        @NotNull Boolean invasif,
        @NotNull @Valid DemandeTarif tarif) {

    Caracteristiques caracteristiques() {
        return new Caracteristiques(libelle, porteSurDent, invasif);
    }
}
