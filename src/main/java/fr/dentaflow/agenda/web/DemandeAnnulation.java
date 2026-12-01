package fr.dentaflow.agenda.web;

import fr.dentaflow.agenda.domaine.CauseAnnulation;
import jakarta.validation.constraints.NotNull;

/** Corps de l'annulation d'un rendez-vous, avec la version lue. */
record DemandeAnnulation(
        @NotNull CauseAnnulation cause, @NotNull Long version) {}
