/**
 * Factures immuables, avoirs, paiements partiels et reste à charge.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes.
 */
@ApplicationModule(
        displayName = "Facturation",
        allowedDependencies = {"agenda", "odontogramme", "audit", "commun"})
package fr.dentaflow.facturation;

import org.springframework.modulith.ApplicationModule;
