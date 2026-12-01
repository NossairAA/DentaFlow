package fr.dentaflow.agenda.web;

import fr.dentaflow.agenda.domaine.Specialite;
import jakarta.validation.constraints.NotNull;

/** Corps de {@code PUT /api/v1/agenda/praticiens/{id}}, avec la version lue. */
record DemandeModificationPraticien(
        @NotNull Specialite specialite,
        @NotNull Boolean actif,
        @NotNull Long version) {}
