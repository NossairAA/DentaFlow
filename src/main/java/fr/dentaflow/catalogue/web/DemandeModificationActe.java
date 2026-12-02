package fr.dentaflow.catalogue.web;

import fr.dentaflow.catalogue.domaine.ActeCatalogue.Caracteristiques;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corps de {@code PUT /api/v1/catalogue/actes/{id}}. Le code et les tarifs ne changent pas ici. */
record DemandeModificationActe(
        @NotBlank @Size(max = 120) String libelle,
        @NotNull Boolean porteSurDent,
        @NotNull Boolean invasif,
        @NotNull Boolean actif,
        @NotNull Long version) {

    Caracteristiques caracteristiques() {
        return new Caracteristiques(libelle, porteSurDent, invasif);
    }
}
