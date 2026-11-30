/**
 * Plans de traitement et devis.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes.
 */
@ApplicationModule(
        displayName = "Traitements et devis",
        allowedDependencies = {"patients", "odontogramme", "catalogue", "audit", "commun"})
package fr.dentaflow.traitements;

import org.springframework.modulith.ApplicationModule;
