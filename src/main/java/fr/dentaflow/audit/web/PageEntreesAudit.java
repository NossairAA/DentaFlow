package fr.dentaflow.audit.web;

import java.util.List;

/** Page du journal, de l'entrée la plus récente à la plus ancienne. */
record PageEntreesAudit(List<EntreeAuditVue> elements, int page, int taille, long total) {}
