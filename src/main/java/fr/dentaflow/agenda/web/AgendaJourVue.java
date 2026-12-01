package fr.dentaflow.agenda.web;

import java.time.LocalDate;
import java.util.List;

/** Rendez-vous d'un jour du cabinet, triés par heure de début. */
record AgendaJourVue(LocalDate jour, List<RendezVousVue> rendezVous) {}
