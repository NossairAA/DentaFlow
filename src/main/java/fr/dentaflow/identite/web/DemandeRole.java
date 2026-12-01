package fr.dentaflow.identite.web;

import fr.dentaflow.identite.Role;
import jakarta.validation.constraints.NotNull;

/** Corps de {@code PUT /api/v1/comptes/{id}/role}. */
record DemandeRole(@NotNull Role role) {}
