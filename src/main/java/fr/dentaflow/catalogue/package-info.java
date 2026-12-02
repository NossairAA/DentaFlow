/**
 * Nomenclature fictive des actes, tarifs datés et bases de remboursement (ADR-0006).
 *
 * <p>Le package racine est l'API publique du module : {@link fr.dentaflow.catalogue.CatalogueActes}.
 * Ses sous-packages sont internes. Le module lit l'utilisateur connecté par l'API publique
 * d'{@code identite} (ADR-0016).
 */
@ApplicationModule(
        displayName = "Catalogue des actes",
        allowedDependencies = {"identite", "audit", "commun"})
package fr.dentaflow.catalogue;

import org.springframework.modulith.ApplicationModule;
