package fr.dentaflow.odontogramme.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps du rejet d'un constat ou de l'annulation d'un acte : le motif est obligatoire. */
record DemandeMotif(@NotBlank @Size(max = 300) String motif) {}
