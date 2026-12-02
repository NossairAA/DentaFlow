package fr.dentaflow.odontogramme.web;

import fr.dentaflow.odontogramme.domaine.EtatDentaire;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Corps de la saisie d'un constat.
 *
 * @param numeroDent dent en notation FDI, contrôlée par le domaine
 * @param commentaire précision facultative
 */
record DemandeConstat(
        @NotNull Integer numeroDent,
        @NotNull EtatDentaire etat,
        @Size(max = 300) String commentaire) {}
