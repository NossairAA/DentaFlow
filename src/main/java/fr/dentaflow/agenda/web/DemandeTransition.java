package fr.dentaflow.agenda.web;

import jakarta.validation.constraints.NotNull;

/** Corps d'une transition de rendez-vous : arrivée, absence, début ou fin, avec la version lue. */
record DemandeTransition(@NotNull Long version) {}
