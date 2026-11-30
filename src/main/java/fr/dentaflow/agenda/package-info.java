/**
 * Praticiens, fauteuils, horaires et rendez-vous, avec anti double-réservation.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes.
 */
@ApplicationModule(
        displayName = "Agenda",
        allowedDependencies = {"patients", "traitements", "commun"})
package fr.dentaflow.agenda;

import org.springframework.modulith.ApplicationModule;
