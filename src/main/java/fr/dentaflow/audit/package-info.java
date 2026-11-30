/**
 * Journal des accès et des actions sensibles, en ajout seul et chaîné. Module feuille.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes.
 */
@ApplicationModule(
        displayName = "Audit",
        allowedDependencies = {"commun"})
package fr.dentaflow.audit;

import org.springframework.modulith.ApplicationModule;
