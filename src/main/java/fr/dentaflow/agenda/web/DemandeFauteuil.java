package fr.dentaflow.agenda.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Corps de {@code POST /api/v1/agenda/fauteuils} et de {@code PUT /api/v1/agenda/fauteuils/{id}}.
 * L'activité et la version sont exigées pour une modification seulement.
 */
record DemandeFauteuil(@NotBlank @Size(max = 40) String libelle, Boolean actif, Long version) {}
