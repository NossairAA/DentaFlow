/**
 * Dossier patient, antécédents, allergies, consentements et archivage.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes.
 */
@ApplicationModule(
        displayName = "Patients",
        allowedDependencies = {"audit", "commun"})
package fr.dentaflow.patients;

import org.springframework.modulith.ApplicationModule;
