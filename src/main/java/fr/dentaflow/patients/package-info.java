/**
 * Dossier patient, antécédents, allergies, consentements et archivage.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes. Le module lit
 * l'utilisateur connecté par l'API publique d'{@code identite} (ADR-0016).
 */
@ApplicationModule(
        displayName = "Patients",
        allowedDependencies = {"identite", "audit", "commun"})
package fr.dentaflow.patients;

import org.springframework.modulith.ApplicationModule;
