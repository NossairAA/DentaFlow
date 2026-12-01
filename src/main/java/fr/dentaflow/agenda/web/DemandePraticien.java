package fr.dentaflow.agenda.web;

import fr.dentaflow.agenda.domaine.Specialite;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Corps de {@code POST /api/v1/agenda/praticiens}. */
record DemandePraticien(
        @NotNull UUID utilisateurId, @NotNull Specialite specialite) {}
