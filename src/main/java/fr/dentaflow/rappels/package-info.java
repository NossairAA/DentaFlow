/**
 * Planification et suivi des rappels de rendez-vous, simulés et journalisés.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes.
 */
@ApplicationModule(
        displayName = "Rappels",
        allowedDependencies = {"agenda", "commun"})
package fr.dentaflow.rappels;

import org.springframework.modulith.ApplicationModule;
