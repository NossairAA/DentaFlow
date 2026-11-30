/**
 * Module partagé : objets valeur sans logique métier, utilisables par tous les modules (ADR-0008).
 *
 * <p>Le package racine ne contient que des objets valeur et les erreurs de base. Les sous-packages
 * {@code web} et {@code infrastructure} portent la configuration technique transverse.
 */
@ApplicationModule(
        displayName = "Commun",
        allowedDependencies = {})
package fr.dentaflow.commun;

import org.springframework.modulith.ApplicationModule;
