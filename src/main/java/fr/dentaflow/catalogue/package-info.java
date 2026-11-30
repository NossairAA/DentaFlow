/**
 * Nomenclature fictive des actes, tarifs datés et bases de remboursement.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes.
 */
@ApplicationModule(
        displayName = "Catalogue des actes",
        allowedDependencies = {"audit", "commun"})
package fr.dentaflow.catalogue;

import org.springframework.modulith.ApplicationModule;
