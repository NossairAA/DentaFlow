/**
 * Schéma dentaire en notation FDI, constats d'état et actes réalisés à tarif figé.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes. Un acte ne
 * s'enregistre que pendant un rendez-vous EN_COURS, lu par l'API de l'agenda (ADR-0019).
 */
@ApplicationModule(
        displayName = "Schéma dentaire et actes",
        allowedDependencies = {"patients", "agenda", "catalogue", "identite", "audit", "commun"})
package fr.dentaflow.odontogramme;

import org.springframework.modulith.ApplicationModule;
