/**
 * Comptes, rôles, authentification et double authentification.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes.
 */
@ApplicationModule(
        displayName = "Identité",
        allowedDependencies = {"audit", "commun"})
package fr.dentaflow.identite;

import org.springframework.modulith.ApplicationModule;
