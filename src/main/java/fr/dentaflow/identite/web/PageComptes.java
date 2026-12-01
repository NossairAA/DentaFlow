package fr.dentaflow.identite.web;

import java.util.List;

/** Page de comptes, triée par identifiant. */
record PageComptes(List<CompteResume> elements, int page, int taille, long total) {}
