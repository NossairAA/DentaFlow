package fr.dentaflow.facturation.web;

import java.util.List;

/** Page de factures, de la plus récente à la plus ancienne. */
record PageFactures(List<ResumeFactureVue> elements, int page, int taille, long total) {}
