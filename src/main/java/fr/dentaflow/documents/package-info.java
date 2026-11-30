/**
 * Radios importées et génération PDF des ordonnances et des devis.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes.
 */
@ApplicationModule(
        displayName = "Documents",
        allowedDependencies = {"patients", "facturation", "audit", "commun"})
package fr.dentaflow.documents;

import org.springframework.modulith.ApplicationModule;
