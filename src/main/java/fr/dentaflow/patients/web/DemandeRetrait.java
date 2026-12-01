package fr.dentaflow.patients.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps du retrait d'un antécédent ou d'une allergie : le motif est obligatoire. */
record DemandeRetrait(@NotBlank @Size(max = 200) String motif) {}
