/**
 * Schéma dentaire en notation FDI, constats d'état et actes réalisés à tarif figé.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes.
 */
@ApplicationModule(
        displayName = "Schéma dentaire et actes",
        allowedDependencies = {"patients", "catalogue", "audit", "commun"})
package fr.dentaflow.odontogramme;

import org.springframework.modulith.ApplicationModule;
