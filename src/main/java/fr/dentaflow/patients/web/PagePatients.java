package fr.dentaflow.patients.web;

import java.util.List;

/** Page de patients, triée par nom puis prénom. */
record PagePatients(List<LignePatient> elements, int page, int taille, long total) {}
