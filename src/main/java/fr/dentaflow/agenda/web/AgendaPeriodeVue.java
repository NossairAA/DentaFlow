package fr.dentaflow.agenda.web;

import java.time.LocalDate;
import java.util.List;

/** Rendez-vous d'une période du cabinet, du premier au dernier jour inclus, triés par heure de début. */
record AgendaPeriodeVue(LocalDate du, LocalDate au, List<RendezVousVue> rendezVous) {}
